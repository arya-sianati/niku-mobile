package com.niku.app.ui.viewers

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.niku.app.model.ViewerItem

/**
 * Pure-Kotlin session & eviction policy tracker.
 * Enforces LRU bounding, protects active quizzes and candidate assessments from silent eviction,
 * handles capacity overflow safely, and guarantees stale recompositions cannot re-enable submitted quiz protection.
 * Isolated from Android UI toolkit classes for direct, fast, and mock-free JVM unit testing.
 */
class WebViewSessionTracker(val maxSessions: Int = WebViewPool.MAX_WEB_SESSIONS) {
    private val entries = LinkedHashMap<String, ViewerItem>(maxSessions, 0.75f, true)
    private val submittedQuizIds = mutableSetOf<String>()

    @Synchronized
    fun isProtected(item: ViewerItem): Boolean {
        if (submittedQuizIds.contains(item.id)) {
            return false
        }
        return item.hasActiveQuizOrForm || !item.quizHtmlPayload.isNullOrBlank()
    }

    @Synchronized
    fun isQuizSubmitted(sessionId: String): Boolean = submittedQuizIds.contains(sessionId)

    @Synchronized
    fun markQuizSubmitted(sessionId: String) {
        submittedQuizIds.add(sessionId)
        val existing = entries[sessionId]
        if (existing != null) {
            entries[sessionId] = existing.copy(hasActiveQuizOrForm = false)
        }
    }

    @Synchronized
    fun onSessionReloaded(sessionId: String) {
        submittedQuizIds.remove(sessionId)
        val existing = entries[sessionId]
        if (existing != null && (!existing.quizHtmlPayload.isNullOrBlank() || existing.hasActiveQuizOrForm)) {
            entries[sessionId] = existing.copy(hasActiveQuizOrForm = true)
        }
    }

    @Synchronized
    fun updateItem(item: ViewerItem) {
        val existing = entries[item.id] ?: return
        val effectiveItem = if (submittedQuizIds.contains(item.id)) {
            // Once submitted, stale Compose captures or delayed callbacks cannot re-enable protection
            item.copy(hasActiveQuizOrForm = false)
        } else {
            item
        }
        entries[item.id] = effectiveItem
    }

    /**
     * Requests entry into the pool for [item].
     * Returns the session ID of an evicted item if capacity was exceeded and an unprotected session was evicted,
     * or null if no session was evicted (e.g., existing re-access or all sessions are protected).
     */
    @Synchronized
    fun onSessionRequested(item: ViewerItem): String? {
        val effectiveItem = if (submittedQuizIds.contains(item.id)) {
            item.copy(hasActiveQuizOrForm = false)
        } else {
            item
        }

        if (entries.containsKey(item.id)) {
            // Re-accessing promotes to MRU in LinkedHashMap (accessOrder = true)
            entries[item.id] = effectiveItem
            return null
        }

        var victimKey: String? = null
        while (entries.size >= maxSessions) {
            val candidate = entries.entries.firstOrNull { (_, entryItem) ->
                !isProtected(entryItem)
            }?.key ?: break // All sessions are protected assessments; safely expand capacity!
            victimKey = candidate
            entries.remove(candidate)
            submittedQuizIds.remove(candidate)
            break
        }

        entries[item.id] = effectiveItem
        return victimKey
    }

    @Synchronized
    fun onSessionReleased(sessionId: String) {
        entries.remove(sessionId)
        submittedQuizIds.remove(sessionId)
    }

    @Synchronized
    fun clearAll() {
        entries.clear()
        submittedQuizIds.clear()
    }

    val activeSessionCount: Int
        @Synchronized get() = entries.size

    @Synchronized
    fun hasSession(sessionId: String): Boolean = entries.containsKey(sessionId)

    @Synchronized
    fun isSessionProtected(sessionId: String): Boolean {
        val item = entries[sessionId] ?: return false
        return isProtected(item)
    }

    @Synchronized
    fun retainedSessionIds(): List<String> = entries.keys.toList()

    @Synchronized
    fun getItem(sessionId: String): ViewerItem? = entries[sessionId]
}

/**
 * Bounded pool (max 2) retaining live WebView instances across minimize/restore
 * so form inputs, scroll position, and quiz selections stay intact until closed or evicted,
 * strictly protecting active quiz/form state from premature eviction.
 */
object WebViewPool {
    const val MAX_WEB_SESSIONS = 2
    private const val DEMO_BASE_URL = "https://ucmo.brightspace.demo/"

    data class WebSessionState(
        val progressPercent: Int = 100,
        val isLoading: Boolean = false,
        val currentUrl: String? = null,
        val pageTitle: String? = null,
        val canGoBack: Boolean = false,
        val canGoForward: Boolean = false,
        val offlineErrorMessage: String? = null
    )

    private class PooledEntry(
        val webView: WebView,
        var itemRef: ViewerItem,
        var state: WebSessionState,
        var isDark: Boolean = false,
        var isLocalContent: Boolean = false,
        var localHtmlContent: String? = null,
        var listener: ((WebSessionState) -> Unit)? = null,
        var onQuizSubmitted: (() -> Unit)? = null
    )

    private class QuizJsBridge(
        private val onSubmitted: () -> Unit
    ) {
        @JavascriptInterface
        fun onQuizSubmitted() {
            onSubmitted()
        }
    }

    private val tracker = WebViewSessionTracker(MAX_WEB_SESSIONS)
    private val entries = mutableMapOf<String, PooledEntry>()

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    @Synchronized
    fun obtainWebView(
        context: Context,
        item: ViewerItem,
        isDark: Boolean = false,
        onQuizSubmitted: () -> Unit = {},
        onStateChanged: (WebSessionState) -> Unit
    ): WebView {
        val existing = entries[item.id]
        if (existing != null) {
            // Detach cleanly from any prior AndroidView wrapper before re-attaching
            (existing.webView.parent as? ViewGroup)?.removeView(existing.webView)
            tracker.onSessionRequested(item)
            if (!tracker.isQuizSubmitted(item.id)) {
                existing.itemRef = item
            }
            existing.isDark = isDark
            existing.listener = onStateChanged
            existing.onQuizSubmitted = onQuizSubmitted
            existing.webView.post {
                syncThemeIfLocal(existing.webView, item.id, isDark)
                existing.listener?.invoke(existing.state)
            }
            return existing.webView
        }

        val victimKey = tracker.onSessionRequested(item)
        if (victimKey != null) {
            releaseSessionInternal(victimKey)
        }

        val initialState = WebSessionState(
            progressPercent = 100,
            isLoading = false,
            currentUrl = item.webCurrentUrl ?: item.sourceReference,
            pageTitle = item.webTitle ?: item.title
        )

        val webView = WebView(context.applicationContext)
        val entry = PooledEntry(
            webView = webView,
            itemRef = item,
            state = initialState,
            isDark = isDark,
            listener = onStateChanged,
            onQuizSubmitted = onQuizSubmitted
        )
        entries[item.id] = entry

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            builtInZoomControls = true
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
        }

        if (!item.quizHtmlPayload.isNullOrBlank()) {
            webView.addJavascriptInterface(
                QuizJsBridge {
                    markQuizSubmitted(item.id)
                    webView.post { entry.onQuizSubmitted?.invoke() }
                },
                "NikuDemoBridge"
            )
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme?.lowercase()
                return scheme != "http" && scheme != "https"
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                entry.state = entry.state.copy(
                    isLoading = true,
                    offlineErrorMessage = null,
                    currentUrl = url ?: entry.state.currentUrl,
                    canGoBack = view.canGoBack(),
                    canGoForward = view.canGoForward()
                )
                entry.listener?.invoke(entry.state)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    val reason = error.description?.toString()?.takeIf { it.isNotBlank() }
                        ?: "Network unavailable"
                    entry.state = entry.state.copy(
                        isLoading = false,
                        progressPercent = 100,
                        offlineErrorMessage = reason
                    )
                    entry.listener?.invoke(entry.state)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (url?.startsWith(DEMO_BASE_URL) == true) {
                    applyDarkThemeClass(view, entry.isDark)
                }
                entry.state = entry.state.copy(
                    isLoading = false,
                    progressPercent = 100,
                    currentUrl = url ?: entry.state.currentUrl,
                    pageTitle = view.title ?: entry.state.pageTitle,
                    canGoBack = view.canGoBack(),
                    canGoForward = view.canGoForward()
                )
                entry.listener?.invoke(entry.state)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                entry.state = entry.state.copy(
                    progressPercent = newProgress,
                    isLoading = newProgress in 1..99,
                    canGoBack = view?.canGoBack() == true,
                    canGoForward = view?.canGoForward() == true
                )
                entry.listener?.invoke(entry.state)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    entry.state = entry.state.copy(pageTitle = title)
                    entry.listener?.invoke(entry.state)
                }
            }
        }

        val htmlPayload = item.quizHtmlPayload
        if (!htmlPayload.isNullOrBlank()) {
            entry.isLocalContent = true
            entry.localHtmlContent = htmlPayload
            webView.loadDataWithBaseURL(
                DEMO_BASE_URL,
                htmlPayload,
                "text/html",
                "UTF-8",
                null
            )
        } else {
            val targetUrl = item.webCurrentUrl ?: item.sourceReference
            val isRealRemoteUrl = (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) &&
                !targetUrl.contains("ucmo.brightspace.demo")
            if (isRealRemoteUrl) {
                entry.isLocalContent = false
                webView.loadUrl(targetUrl)
            } else {
                val safeHtml = buildOfflineHtml(item)
                entry.isLocalContent = true
                entry.localHtmlContent = safeHtml
                webView.loadDataWithBaseURL(
                    DEMO_BASE_URL,
                    safeHtml,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }

        webView.post { entry.listener?.invoke(entry.state) }
        return webView
    }

    @Synchronized
    fun goBack(sessionId: String) {
        val entry = entries[sessionId] ?: return
        if (entry.webView.canGoBack()) {
            entry.webView.goBack()
        }
    }

    @Synchronized
    fun goForward(sessionId: String) {
        val entry = entries[sessionId] ?: return
        if (entry.webView.canGoForward()) {
            entry.webView.goForward()
        }
    }

    @Synchronized
    fun reloadSession(sessionId: String) {
        val entry = entries[sessionId] ?: return
        tracker.onSessionReloaded(sessionId)
        if (!entry.itemRef.quizHtmlPayload.isNullOrBlank()) {
            entry.itemRef = entry.itemRef.copy(hasActiveQuizOrForm = true)
        }
        entry.state = entry.state.copy(offlineErrorMessage = null, isLoading = true)
        entry.listener?.invoke(entry.state)
        val localHtml = entry.localHtmlContent
        if (entry.isLocalContent && !localHtml.isNullOrBlank()) {
            entry.webView.loadDataWithBaseURL(
                DEMO_BASE_URL,
                localHtml,
                "text/html",
                "UTF-8",
                null
            )
        } else {
            val targetUrl = entry.state.currentUrl ?: entry.itemRef.webCurrentUrl ?: entry.itemRef.sourceReference
            if ((targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) &&
                !targetUrl.contains("ucmo.brightspace.demo")
            ) {
                entry.webView.loadUrl(targetUrl)
            } else {
                loadOfflineFallback(sessionId)
            }
        }
    }

    @Synchronized
    fun onSessionReloaded(sessionId: String) {
        tracker.onSessionReloaded(sessionId)
        val entry = entries[sessionId] ?: return
        if (!entry.itemRef.quizHtmlPayload.isNullOrBlank()) {
            entry.itemRef = entry.itemRef.copy(hasActiveQuizOrForm = true)
        }
    }

    fun loadOfflineFallback(sessionId: String) {
        val entry = entries[sessionId] ?: return
        val fallbackHtml = entry.localHtmlContent ?: buildOfflineHtml(entry.itemRef)
        entry.isLocalContent = true
        entry.localHtmlContent = fallbackHtml
        entry.state = entry.state.copy(offlineErrorMessage = null, isLoading = false, progressPercent = 100)
        entry.listener?.invoke(entry.state)
        entry.webView.loadDataWithBaseURL(
            DEMO_BASE_URL,
            fallbackHtml,
            "text/html",
            "UTF-8",
            null
        )
    }

    private fun buildOfflineHtml(item: ViewerItem): String {
        val targetUrl = item.webCurrentUrl ?: item.sourceReference
        val safeTitle = escapeHtml(item.title)
        val safeSummary = escapeHtml(item.summary)
        val safeRef = escapeHtml(targetUrl)
        return """
            <!doctype html><html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0" />
            <style>
              :root { color-scheme: light dark; }
              body { font-family: -apple-system, Roboto, sans-serif; margin: 0; padding: 20px; background: #f8fafc; color: #0f172a; line-height: 1.5; }
              .ref { color: #64748b; font-size: 13px; }
              @media (prefers-color-scheme: dark) {
                body { background: #0f172a; color: #f1f5f9; }
                .ref { color: #94a3b8; }
              }
              html.dark body { background: #0f172a; color: #f1f5f9; }
              html.dark .ref { color: #94a3b8; }
            </style></head>
            <body>
            <h3>$safeTitle</h3>
            <p>$safeSummary</p>
            <p class="ref">Reference: $safeRef</p>
            </body></html>
        """.trimIndent()
    }

    fun syncThemeIfLocal(webView: WebView, sessionId: String, isDark: Boolean) {
        val entry = entries[sessionId] ?: return
        entry.isDark = isDark
        val url = entry.state.currentUrl ?: return
        if (url.startsWith(DEMO_BASE_URL) || !url.startsWith("http")) {
            applyDarkThemeClass(webView, isDark)
        }
    }

    private fun applyDarkThemeClass(webView: WebView, isDark: Boolean) {
        val flag = if (isDark) "true" else "false"
        webView.evaluateJavascript(
            "(function(){if(document.documentElement){document.documentElement.classList.toggle('dark',$flag);}})();",
            null
        )
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    @Synchronized
    private fun releaseSessionInternal(sessionId: String) {
        val removed = entries.remove(sessionId) ?: return
        removed.listener = null
        (removed.webView.parent as? ViewGroup)?.removeView(removed.webView)
        runCatching {
            removed.webView.stopLoading()
            removed.webView.destroy()
        }
    }

    @Synchronized
    fun releaseSession(sessionId: String) {
        tracker.onSessionReleased(sessionId)
        releaseSessionInternal(sessionId)
    }

    fun clearHttpDiskCache(context: Context) {
        entries.values.firstOrNull()?.webView?.clearCache(true)
            ?: runCatching {
                val temp = WebView(context.applicationContext)
                temp.clearCache(true)
                temp.destroy()
            }
    }

    @Synchronized
    fun clearAll() {
        tracker.clearAll()
        val keys = entries.keys.toList()
        keys.forEach(::releaseSessionInternal)
    }

    val activeSessionCount: Int
        @Synchronized get() = tracker.activeSessionCount

    @Synchronized
    fun hasSession(sessionId: String): Boolean = tracker.hasSession(sessionId)

    @Synchronized
    fun isSessionProtected(sessionId: String): Boolean = tracker.isSessionProtected(sessionId)

    @Synchronized
    fun retainedSessionIds(): List<String> = tracker.retainedSessionIds()

    @Synchronized
    fun isQuizSubmitted(sessionId: String): Boolean = tracker.isQuizSubmitted(sessionId)

    @Synchronized
    fun markQuizSubmitted(sessionId: String) {
        tracker.markQuizSubmitted(sessionId)
        val entry = entries[sessionId] ?: return
        entry.itemRef = entry.itemRef.copy(hasActiveQuizOrForm = false)
    }

    @Synchronized
    fun updateItem(item: ViewerItem) {
        tracker.updateItem(item)
        val entry = entries[item.id] ?: return
        if (tracker.isQuizSubmitted(item.id)) {
            entry.itemRef = item.copy(hasActiveQuizOrForm = false)
        } else {
            entry.itemRef = item
        }
    }

    val sessionTracker: WebViewSessionTracker
        @Synchronized get() = tracker
}
