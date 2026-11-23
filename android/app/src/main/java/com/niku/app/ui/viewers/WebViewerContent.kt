package com.niku.app.ui.viewers

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.niku.app.model.ViewerItem
import com.niku.app.ui.theme.NikuIcons

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebViewerContent(
    item: ViewerItem,
    isDark: Boolean = false,
    onUpdateItem: ((ViewerItem) -> ViewerItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (item.requiresLockDownBrowser) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Respondus LockDown Browser Required",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Respondus LockDown Browser Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "\"${item.title}\" is restricted to desktop Respondus LockDown Browser and cannot be taken inside mobile WebView.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "Open Brightspace from a computer with LockDown Browser installed to complete this proctored exam.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }
        return
    }

    val context = LocalContext.current
    val currentItem by rememberUpdatedState(item)
    val currentOnUpdateItem by rememberUpdatedState(onUpdateItem)
    var webState by remember(item.id) { mutableStateOf(WebViewPool.WebSessionState()) }
    var attachedWebView by remember(item.id) { mutableStateOf<WebView?>(null) }
    val currentUrl = webState.currentUrl ?: item.webCurrentUrl ?: item.sourceReference
    val canOpenSystemBrowser = (currentUrl.startsWith("http://") ||
        currentUrl.startsWith("https://")) && !currentUrl.contains("ucmo.brightspace.demo")

    Column(modifier = modifier.fillMaxSize()) {
        // Integrated browser toolbar
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { attachedWebView?.goBack() },
                    enabled = webState.canGoBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Web Back"
                    )
                }
                IconButton(
                    onClick = { attachedWebView?.goForward() },
                    enabled = webState.canGoForward,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Web Forward"
                    )
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = NikuIcons.Globe,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (item.quizHtmlPayload != null) {
                                "Brightspace Demo Quiz Session"
                            } else {
                                currentUrl
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = {
                        WebViewPool.reloadSession(currentItem.id)
                        if (!currentItem.quizHtmlPayload.isNullOrBlank()) {
                            currentOnUpdateItem { current -> current.copy(hasActiveQuizOrForm = true) }
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Reload page"
                    )
                }
                if (canOpenSystemBrowser) {
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl))
                                )
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = NikuIcons.OpenExternal,
                            contentDescription = "Open in System Browser"
                        )
                    }
                }
            }
        }

        if (webState.isLoading) {
            LinearProgressIndicator(
                progress = { (webState.progressPercent / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
            )
        } else {
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(
                factory = { ctx ->
                    val pooled = WebViewPool.obtainWebView(
                        context = ctx,
                        item = currentItem,
                        isDark = isDark,
                        onQuizSubmitted = {
                            WebViewPool.markQuizSubmitted(currentItem.id)
                            currentOnUpdateItem { current -> current.copy(hasActiveQuizOrForm = false) }
                        }
                    ) { nextState ->
                        webState = nextState
                        currentOnUpdateItem { current ->
                            current.copy(
                                webCurrentUrl = nextState.currentUrl,
                                webTitle = nextState.pageTitle,
                                webCanGoBack = nextState.canGoBack,
                                webCanGoForward = nextState.canGoForward
                            )
                        }
                    }
                    (pooled.parent as? ViewGroup)?.removeView(pooled)
                    attachedWebView = pooled
                    pooled
                },
                update = { view ->
                    WebViewPool.updateItem(currentItem)
                    WebViewPool.syncThemeIfLocal(view, currentItem.id, isDark)
                },
                modifier = Modifier.fillMaxSize()
            )

            val offlineError = webState.offlineErrorMessage
            if (offlineError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = NikuIcons.Globe,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "Page Unavailable Offline",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Could not load $currentUrl ($offlineError). Load the cached offline summary or retry once connected.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(onClick = { WebViewPool.loadOfflineFallback(item.id) }) {
                                        Text("Load Offline Preview")
                                    }
                                    OutlinedButton(onClick = {
                                        WebViewPool.reloadSession(currentItem.id)
                                        if (!currentItem.quizHtmlPayload.isNullOrBlank()) {
                                            currentOnUpdateItem { current -> current.copy(hasActiveQuizOrForm = true) }
                                        }
                                    }) {
                                        Text("Retry")
                                    }
                                    if (canOpenSystemBrowser) {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl))
                                                    )
                                                }
                                            }
                                        ) {
                                            Text("Open Externally")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
