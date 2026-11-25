package com.niku.app.ui.viewers

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.niku.app.model.ViewerItem
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun DocumentViewerContent(
    item: ViewerItem,
    onUpdateItem: ((ViewerItem) -> ViewerItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState(initial = item.scrollOffsetPx)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val accent = item.courseColorToken.accessibleInk(isDark)

    LaunchedEffect(item.id) {
        if (scrollState.value != item.scrollOffsetPx) {
            scrollState.scrollTo(item.scrollOffsetPx)
        }
        snapshotFlow { scrollState.value }
            .distinctUntilChanged()
            .collect { offset ->
                onUpdateItem { current ->
                    if (current.scrollOffsetPx == offset) current else current.copy(scrollOffsetPx = offset)
                }
            }
    }

    val rawBody = item.documentBody.ifBlank { item.summary }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 88.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Source: ${item.sourceReference}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (item.simulateUnsupportedFormat || rawBody.isBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Document Preview Unavailable Offline",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "This file format cannot be rendered offline. You can try opening the reference externally if supported by an installed app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val lines = rawBody.split("\n")
            lines.forEach { rawLine ->
                val line = rawLine.trimEnd()
                when {
                    line.startsWith("## ") -> {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = line.removePrefix("## ").trim(),
                            style = MaterialTheme.typography.titleMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    line.startsWith("### ") -> {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = line.removePrefix("### ").trim(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    line.startsWith("# ") -> {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = line.removePrefix("# ").trim(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    line.startsWith("- ") || line.startsWith("• ") -> {
                        Row(
                            modifier = Modifier.padding(start = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodyMedium,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = line.removePrefix("- ").removePrefix("• ").trim(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    line.isBlank() -> {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    else -> {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (item.sourceReference.startsWith("http")) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.sourceReference)))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = NikuIcons.OpenExternal,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Original Link Externally")
            }
        }
    }
}
