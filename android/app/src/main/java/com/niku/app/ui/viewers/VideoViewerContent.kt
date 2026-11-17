package com.niku.app.ui.viewers

import android.content.Intent
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.niku.app.model.ViewerItem
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.onSolidColor
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import kotlinx.coroutines.delay
import java.util.Locale

private const val DEMO_VIDEO_DURATION_MS = 18 * 60 * 1000

private data class VideoChapter(
    val title: String,
    val startMs: Int
)

private val DEMO_CHAPTERS = listOf(
    VideoChapter("Lecture Overview & Goals", 0),
    VideoChapter("Core Concepts & Walkthrough", 4 * 60 * 1000 + 30_000),
    VideoChapter("Implementation & Edge Cases", 10 * 60 * 1000 + 15_000),
    VideoChapter("Recap & Practice Checklist", 15 * 60 * 1000)
)

/**
 * Extracts YouTube video ID from various YouTube URL formats:
 * - youtube.com/watch?v=VIDEO_ID
 * - youtu.be/VIDEO_ID
 * - youtube.com/embed/VIDEO_ID
 * - youtube.com/shorts/VIDEO_ID
 */
fun extractYouTubeId(url: String): String? {
    if (url.isBlank()) return null
    val trimmed = url.trim()
    val youtuBeRegex = Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""")
    youtuBeRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }

    val watchRegex = Regex("""(?:v=|/v/|embed/|shorts/)([a-zA-Z0-9_-]{11})""")
    watchRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }

    return null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoViewerContent(
    item: ViewerItem,
    onUpdateItem: ((ViewerItem) -> ViewerItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val accent = item.courseColorToken.toColor()
    val accentInk = item.courseColorToken.accessibleInk(isDark)
    val onAccent = item.courseColorToken.onSolidColor()

    val youTubeId = remember(item.sourceReference) {
        extractYouTubeId(item.sourceReference)
    }

    val isHttpStream = item.sourceReference.startsWith("http://") ||
        item.sourceReference.startsWith("https://")

    var useOfflineDemoPlayer by remember(item.id) {
        mutableStateOf(!isHttpStream && youTubeId == null)
    }
    var streamErrorMessage by remember(item.id) { mutableStateOf<String?>(null) }
    var nativeVideoView by remember(item.id) { mutableStateOf<VideoView?>(null) }
    var youTubeWebView by remember(item.id) { mutableStateOf<WebView?>(null) }
    var isBuffering by remember(item.id) { mutableStateOf(false) }

    // Position tracking preserved across minimize and restore
    var positionMs by remember(item.id) { mutableIntStateOf(item.videoPositionMs) }
    var isPlaying by remember(item.id) { mutableStateOf(item.videoWasPlaying) }
    var playbackSpeed by remember(item.id) { mutableFloatStateOf(1.0f) }

    LaunchedEffect(item.id, useOfflineDemoPlayer, isPlaying, playbackSpeed) {
        if (!item.simulateUnsupportedFormat && useOfflineDemoPlayer && isPlaying) {
            val stepDelayMs = (1000L / playbackSpeed).toLong().coerceAtLeast(250L)
            while (true) {
                delay(stepDelayMs)
                val next = (positionMs + 1000).coerceAtMost(DEMO_VIDEO_DURATION_MS)
                positionMs = next
                val reachedEnd = next >= DEMO_VIDEO_DURATION_MS
                if (reachedEnd) isPlaying = false
                onUpdateItem { it.copy(videoPositionMs = next, videoWasPlaying = !reachedEnd) }
                if (reachedEnd) break
            }
        }
    }

    // When minimized or disposed: Pause audio immediately so it doesn't play in background!
    DisposableEffect(item.id) {
        onDispose {
            val view = nativeVideoView
            if (view != null && !useOfflineDemoPlayer) {
                val pos = runCatching { view.currentPosition }.getOrDefault(positionMs)
                // Stop playback and save position
                runCatching { view.stopPlayback() }
                onUpdateItem { it.copy(videoPositionMs = pos, videoWasPlaying = false) }
            } else {
                // Preserve positionMs, pause playback state
                onUpdateItem { it.copy(videoPositionMs = positionMs, videoWasPlaying = false) }
            }

            // Stop WebView audio on dispose/minimize
            val web = youTubeWebView
            if (web != null) {
                runCatching {
                    web.loadUrl("about:blank")
                    web.destroy()
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (item.simulateUnsupportedFormat) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Video Stream Unavailable Offline",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "This recording uses an external media codec or stream (${item.sourceReference}) that is not cached for offline playback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (youTubeId != null) {
            // YouTube IFrame Player in Android WebView
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            webChromeClient = WebChromeClient()

                            val embedUrl = "https://www.youtube.com/embed/$youTubeId?enablejsapi=1&origin=https://localhost"
                            val html = """
                                <!DOCTYPE html>
                                <html>
                                <head>
                                  <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
                                  <style>
                                    html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; display: flex; align-items: center; justify-content: center; }
                                    iframe { width: 100%; height: 100%; border: none; }
                                  </style>
                                </head>
                                <body>
                                  <iframe src="$embedUrl" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture" allowfullscreen></iframe>
                                </body>
                                </html>
                            """.trimIndent()
                            loadDataWithBaseURL("https://localhost", html, "text/html", "UTF-8", null)
                            youTubeWebView = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // YouTube fallback action button
            Button(
                onClick = {
                    runCatching {
                        val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$youTubeId"))
                        ytIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(ytIntent)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open in YouTube / External App")
            }
        } else if (!useOfflineDemoPlayer) {
            // Direct video files / streams: Native PlayerView / VideoView with full controls
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.parse(item.sourceReference))
                                isBuffering = true

                                setOnPreparedListener { mp ->
                                    isBuffering = false
                                    if (item.videoPositionMs > 0) {
                                        seekTo(item.videoPositionMs)
                                    }
                                    if (item.videoWasPlaying) {
                                        start()
                                        isPlaying = true
                                    }
                                }
                                setOnErrorListener { _, what, extra ->
                                    isBuffering = false
                                    streamErrorMessage = "Direct video stream unavailable ($what/$extra); switched to local Demo Player."
                                    useOfflineDemoPlayer = true
                                    true
                                }
                                nativeVideoView = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }
        } else {
            // Safe interactive Offline / Demo Video Player card with full controls
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(145.dp)
                            .background(
                                color = accent.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accent,
                                modifier = Modifier.size(56.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val nextPlay = !isPlaying
                                        isPlaying = nextPlay
                                        onUpdateItem {
                                            it.copy(videoPositionMs = positionMs, videoWasPlaying = nextPlay)
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) NikuIcons.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause lecture video" else "Play lecture video",
                                        tint = onAccent,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isPlaying) "Playing Lecture Recording (${playbackSpeed}×)" else "Paused • Interactive Lecture Player",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }

                    // Seek slider
                    Slider(
                        value = positionMs.toFloat(),
                        onValueChange = { newValue ->
                            val snapped = newValue.toInt()
                            positionMs = snapped
                            onUpdateItem { it.copy(videoPositionMs = snapped, videoWasPlaying = isPlaying) }
                        },
                        valueRange = 0f..DEMO_VIDEO_DURATION_MS.toFloat()
                    )

                    // Duration timeline
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatDurationMs(positionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = formatDurationMs(DEMO_VIDEO_DURATION_MS),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCBD5E1)
                            )
                            Icon(
                                imageVector = NikuIcons.Layers,
                                contentDescription = "Fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Seek buttons and playback speed chips
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val next = (positionMs - 10_000).coerceAtLeast(0)
                                positionMs = next
                                onUpdateItem { it.copy(videoPositionMs = next) }
                            },
                            border = BorderStroke(1.dp, Color(0xFF475569))
                        ) {
                            Text("-10s", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = {
                                val next = (positionMs + 10_000).coerceAtMost(DEMO_VIDEO_DURATION_MS)
                                positionMs = next
                                onUpdateItem { it.copy(videoPositionMs = next) }
                            },
                            border = BorderStroke(1.dp, Color(0xFF475569))
                        ) {
                            Text("+10s", color = Color.White)
                        }
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            val selected = playbackSpeed == speed
                            FilterChip(
                                selected = selected,
                                onClick = { playbackSpeed = speed },
                                label = {
                                    Text(
                                        text = if (speed == 1.0f) "1×" else "${speed}×",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) onAccent else Color.White
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    containerColor = Color(0xFF1E293B)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = Color(0xFF475569)
                                )
                            )
                        }
                    }
                }
            }

            // Interactive Lecture Chapters
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Lecture Chapters",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    DEMO_CHAPTERS.forEachIndexed { index, chapter ->
                        val nextStart = DEMO_CHAPTERS.getOrNull(index + 1)?.startMs ?: Int.MAX_VALUE
                        val isCurrentChapter = positionMs in chapter.startMs until nextStart
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isCurrentChapter) {
                                        item.courseColorToken.softTint(isDark)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .clickable {
                                    positionMs = chapter.startMs
                                    onUpdateItem { it.copy(videoPositionMs = chapter.startMs) }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = chapter.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isCurrentChapter) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrentChapter) accentInk else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatDurationMs(chapter.startMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrentChapter) accentInk else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (index < DEMO_CHAPTERS.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }

        if (streamErrorMessage != null) {
            Text(
                text = streamErrorMessage!!,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentInk
                )
                if (item.summary.isNotBlank()) {
                    Text(
                        text = item.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Source: ${item.sourceReference}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (isHttpStream && youTubeId == null) {
            Button(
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
                Text("Open in External Browser")
            }
        }
    }
}

private fun formatDurationMs(ms: Int): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
