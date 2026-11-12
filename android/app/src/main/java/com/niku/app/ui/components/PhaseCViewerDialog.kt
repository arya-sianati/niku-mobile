package com.niku.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.state.NikuStateHolder

/**
 * Interim Phase C preview modal used before Phase D replaces the viewer layer
 * with full native PDF/Document/Video/Web viewers and Telegram-style minimized bar.
 */
@Composable
fun PhaseCViewerDialog(
    viewer: ViewerItem,
    state: NikuStateHolder
) {
    AlertDialog(
        onDismissRequest = { state.viewerManager.forceClose(viewer.id) },
        title = {
            Column {
                Text(
                    text = viewer.title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${viewer.kind.label} • ${viewer.subtitle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (viewer.requiresLockDownBrowser) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = "Respondus LockDown Browser Required — Cannot launch this assessment in mobile WebView.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    when (viewer.kind) {
                        ViewerKind.PDF -> {
                            viewer.pdfPages.forEachIndexed { idx, pageText ->
                                Text(
                                    text = "Page ${idx + 1}: $pageText",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        ViewerKind.DOCUMENT -> {
                            Text(
                                text = viewer.documentBody.ifBlank { viewer.summary },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        ViewerKind.VIDEO -> {
                            Text(
                                text = "Video Reference: ${viewer.sourceReference}\n\n${viewer.summary}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        ViewerKind.WEB -> {
                            Text(
                                text = if (viewer.quizHtmlPayload != null) {
                                    "Interactive Brightspace Demo Quiz Preview ready for Phase D native WebView.\n\n${viewer.summary}"
                                } else {
                                    "Web Resource: ${viewer.webCurrentUrl ?: viewer.sourceReference}\n\n${viewer.summary}"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { state.viewerManager.forceClose(viewer.id) }) {
                Text("Close")
            }
        },
        dismissButton = {
            TextButton(onClick = { state.viewerManager.minimizeActive() }) {
                Text("Minimize")
            }
        }
    )
}
