package com.niku.app.ui.viewers

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.niku.app.model.ViewerItem

/**
 * Bounded pool (max 5) retaining live WebView instances across minimize/restore
 * so form inputs, scroll position, and quiz selections stay intact until closed or evicted.
 */
object WebViewPool {
    private const val MAX_WEB_SESSIONS = 5

    data class WebSessionState(
        val progressPercent: Int = 100,
        val isLoading: Boolean = false,
        val currentUrl: String? = null,
        val pageTitle: String? = null,
        val canGoBack: Boolean = false,
        val canGoForward: Boolean = false
    )

    private class PooledEntry(
        val webView: WebView,
        var state: WebSessionState,
        var listener: ((WebSessionState) -> Unit)? = null
    )

    private val entries = LinkedHashMap<String, PooledEntry>(MAX_WEB_SESSIONS, 0.75f, true)

    @SuppressLint("SetJavaScriptEnabled")
    fun obtainWebView(
        context: Context,
        item: ViewerItem,
        onStateChanged: (WebSessionState) -> Unit
    ): WebView {
        val existing = entries[item.id]
        if (existing != null) {
            // Detach cleanly from any prior AndroidView wrapper before re-attaching
            (existing.webView.parent as? ViewGroup)?.removeView(existing.webView)
            existing.listener = onStateChanged
            existing.webView.post { existing.listener?.invoke(existing.state) }
            return existing.webView
        }

        while (entries.size >= MAX_WEB_SESSIONS) {
            val eldestKey = entries.keys.firstOrNull() ?: break
            releaseSession(eldestKey)
        }

        val initialState = WebSessionState(
            progressPercent = 100,
            isLoading = false,
            currentUrl = item.webCurrentUrl ?: item.sourceReference,
            pageTitle = item.webTitle ?: item.title
        )

        val webView = WebView(context.applicationContext)
        val entry = PooledEntry(webView = webView, state = initialState, listener = onStateChanged)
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

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val scheme = request.url.scheme?.lowercase()
                return scheme != "http" && scheme != "https"
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                entry.state = entry.state.copy(
                    isLoading = true,
                    currentUrl = url ?: entry.state.currentUrl,
                    canGoBack = view.canGoBack(),
                    canGoForward = view.canGoForward()
                )
                entry.listener?.invoke(entry.state)
            }

            override fun onPageFinished(view: WebView, url: String?) {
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
            webView.loadDataWithBaseURL(
                "https://ucmo.brightspace.demo/",
                htmlPayload,
                "text/html",
                "UTF-8",
                null
            )
        } else {
            val targetUrl = item.webCurrentUrl ?: item.sourceReference
            if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
                webView.loadUrl(targetUrl)
            } else {
                val safeHtml = """
                    <!doctype html><html><body style="font-family:sans-serif;padding:20px;">
                    <h3>${item.title}</h3>
                    <p>${item.summary}</p>
                    <p style="color:#64748b;font-size:13px;">Reference: $targetUrl</p>
                    </body></html>
                """.trimIndent()
                webView.loadDataWithBaseURL(
                    "https://ucmo.brightspace.demo/",
                    safeHtml,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }

        onStateChanged(entry.state)
        return webView
    }

    fun releaseSession(sessionId: String) {
        val removed = entries.remove(sessionId) ?: return
        removed.listener = null
        (removed.webView.parent as? ViewGroup)?.removeView(removed.webView)
        runCatching {
            removed.webView.stopLoading()
            removed.webView.destroy()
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

    fun clearAll() {
        val keys = entries.keys.toList()
        keys.forEach(::releaseSession)
    }
}
