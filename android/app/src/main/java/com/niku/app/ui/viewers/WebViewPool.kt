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
        val webView: WebView?,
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

    private val entries = LinkedHashMap<String, PooledEntry>(MAX_WEB_SESSIONS, 0.75f, true)

    @Synchronized
    private fun evictUnprotectedIfOverCapacity() {
        while (entries.size >= MAX_WEB_SESSIONS) {
            val victimKey = entries.entries.firstOrNull { (_, entry) ->
                !entry.itemRef.hasActiveQuizOrForm
            }?.key ?: break
            releaseSession(victimKey)
        }
    }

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
            existing.webView?.let { (it.parent as? ViewGroup)?.removeView(it) }
            existing.itemRef = item
            existing.isDark = isDark
            existing.listener = onStateChanged
            existing.onQuizSubmitted = onQuizSubmitted
            existing.webView?.post {
                existing.webView?.let { syncThemeIfLocal(it, item.id, isDark) }
                existing.listener?.invoke(existing.state)
            }
            return existing.webView ?: WebView(context.applicationContext)
        }

        evictUnprotectedIfOverCapacity()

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

    fun reloadSession(sessionId: String) {
        val entry = entries[sessionId] ?: return
        entry.state = entry.state.copy(offlineErrorMessage = null, isLoading = true)
        entry.listener?.invoke(entry.state)
        val localHtml = entry.localHtmlContent
        if (entry.isLocalContent && !localHtml.isNullOrBlank()) {
            entry.webView?.loadDataWithBaseURL(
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
                entry.webView?.loadUrl(targetUrl)
            } else {
                loadOfflineFallback(sessionId)
            }
        }
    }

    fun loadOfflineFallback(sessionId: String) {
        val entry = entries[sessionId] ?: return
        val fallbackHtml = entry.localHtmlContent ?: buildOfflineHtml(entry.itemRef)
        entry.isLocalContent = true
        entry.localHtmlContent = fallbackHtml
        entry.state = entry.state.copy(offlineErrorMessage = null, isLoading = false, progressPercent = 100)
        entry.listener?.invoke(entry.state)
        entry.webView?.loadDataWithBaseURL(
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
    fun releaseSession(sessionId: String) {
        val removed = entries.remove(sessionId) ?: return
        removed.listener = null
        removed.webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            runCatching {
                wv.stopLoading()
                wv.destroy()
            }
        }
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
        val keys = entries.keys.toList()
        keys.forEach(::releaseSession)
    }

    val activeSessionCount: Int
        @Synchronized get() = entries.size

    @Synchronized
    fun hasSession(sessionId: String): Boolean = entries.containsKey(sessionId)

    @Synchronized
    fun isSessionProtected(sessionId: String): Boolean =
        entries[sessionId]?.itemRef?.hasActiveQuizOrForm == true

    @Synchronized
    fun retainedSessionIds(): List<String> = entries.keys.toList()

    @Synchronized
    fun updateItem(item: ViewerItem) {
        val entry = entries[item.id] ?: return
        entry.itemRef = item
    }

    /**
     * Testing hook to verify eviction ordering and active quiz protection on JVM host
     * without instantiating platform Android WebView widgets.
     */
    @Synchronized
    internal fun registerSessionForTesting(item: ViewerItem) {
        val existing = entries[item.id]
        if (existing != null) {
            existing.itemRef = item
            return
        }

        evictUnprotectedIfOverCapacity()

        val initialState = WebSessionState(
            progressPercent = 100,
            isLoading = false,
            currentUrl = item.webCurrentUrl ?: item.sourceReference,
            pageTitle = item.webTitle ?: item.title
        )

        entries[item.id] = PooledEntry(
            webView = null,
            itemRef = item,
            state = initialState
        )
    }
}
