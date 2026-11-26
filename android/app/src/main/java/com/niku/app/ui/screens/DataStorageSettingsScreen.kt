package com.niku.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.niku.app.data.NikuCacheManager
import com.niku.app.data.storage.ClearCacheResult
import com.niku.app.data.storage.StorageBreakdown
import com.niku.app.model.MaxCacheTier
import com.niku.app.model.ResourceCategory
import com.niku.app.platform.NikuHapticEvent
import com.niku.app.platform.rememberNikuHaptics
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.components.GroupedSectionCard
import com.niku.app.ui.components.SettingsDivider
import com.niku.app.ui.viewers.WebViewPool
import kotlinx.coroutines.launch

private data class LimitEditingTarget(
    val category: ResourceCategory,
    val onWifi: Boolean
)

private val PRESET_LIMITS_MB = listOf(0, 5, 10, 20, 50, 100, 250)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DataStorageSettingsDialog(
    state: NikuStateHolder,
    onCacheChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberNikuHaptics(state.persisted.hapticsEnabled)
    val settings = state.persisted.dataStorageSettings

    var refreshNonce by remember { mutableIntStateOf(0) }
    var breakdown by remember {
        mutableStateOf(
            StorageBreakdown(
                totalBytes = 0L,
                byCategoryBytes = ResourceCategory.entries.associateWith { 0L },
                byCourseBytes = emptyMap(),
                protectedBytes = 0L,
                protectedCount = 0
            )
        )
    }
    var lastClearResult by remember { mutableStateOf<ClearCacheResult?>(null) }
    var editingLimitTarget by remember { mutableStateOf<LimitEditingTarget?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(refreshNonce, state.persisted.cacheClearedAtMillis, state.viewerManager.sessions.size) {
        breakdown = state.computeStorageBreakdown()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = { Text("Data & Storage") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Back"
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // 1. Storage Usage Summary + Stacked Chart
                item(key = "storage-summary") {
                    StorageSectionBlock(title = "Storage Usage") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Total Cached Data",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = NikuCacheManager.formatByteCount(breakdown.totalBytes),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            CategoryStackedBar(breakdown = breakdown)

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ResourceCategory.entries.forEach { category ->
                                    val bytes = breakdown.byCategoryBytes[category] ?: 0L
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(categoryColor(category))
                                            )
                                            Text(
                                                text = category.label,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Text(
                                            text = NikuCacheManager.formatByteCount(bytes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (breakdown.protectedCount > 0) {
                                Text(
                                    text = "${breakdown.protectedCount} open or minimized viewer item(s) (${NikuCacheManager.formatByteCount(breakdown.protectedBytes)}) are protected from eviction.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            lastClearResult?.let { result ->
                                if (result.protectedCount > 0) {
                                    Text(
                                        text = "Cleared ${NikuCacheManager.formatByteCount(result.deletedBytes)}. Kept ${NikuCacheManager.formatByteCount(result.protectedBytes)} across ${result.protectedCount} active/minimized item(s).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Automatic Downloads (Wi-Fi & Mobile)
                item(key = "auto-downloads") {
                    StorageSectionBlock(title = "Automatic Downloads") {
                        StorageSwitchRow(
                            title = "Auto-Download on Wi-Fi",
                            subtitle = "Prefetch active course resources within Wi-Fi limits",
                            checked = settings.wifiAutoDownloadEnabled,
                            onCheckedChange = { enabled ->
                                haptics(NikuHapticEvent.LIGHT_INTERACTION)
                                state.setWifiAutoDownloadEnabled(enabled)
                            }
                        )
                        if (settings.wifiAutoDownloadEnabled) {
                            ResourceCategory.entries.forEach { category ->
                                SettingsDivider()
                                val limitMB = settings.limitMBFor(category, onWifi = true)
                                LimitValueRow(
                                    title = "Wi-Fi • ${category.label}",
                                    value = formatLimitLabel(limitMB),
                                    onClick = {
                                        haptics(NikuHapticEvent.SELECTION)
                                        editingLimitTarget = LimitEditingTarget(category, onWifi = true)
                                    }
                                )
                            }
                        }
                        SettingsDivider()
                        StorageSwitchRow(
                            title = "Auto-Download on Mobile Data",
                            subtitle = "Disabled by default to conserve cellular data",
                            checked = settings.mobileAutoDownloadEnabled,
                            onCheckedChange = { enabled ->
                                haptics(NikuHapticEvent.LIGHT_INTERACTION)
                                state.setMobileAutoDownloadEnabled(enabled)
                            }
                        )
                        if (settings.mobileAutoDownloadEnabled) {
                            ResourceCategory.entries.forEach { category ->
                                SettingsDivider()
                                val limitMB = settings.limitMBFor(category, onWifi = false)
                                LimitValueRow(
                                    title = "Mobile • ${category.label}",
                                    value = formatLimitLabel(limitMB),
                                    onClick = {
                                        haptics(NikuHapticEvent.SELECTION)
                                        editingLimitTarget = LimitEditingTarget(category, onWifi = false)
                                    }
                                )
                            }
                        }
                        SettingsDivider()
                        Text(
                            text = "Opening an item directly always retrieves it on demand, subject to available disk headroom. Archived courses are never auto-prefetched.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }

                // 3. Max Cache Size
                item(key = "max-cache-size") {
                    StorageSectionBlock(title = "Maximum Cache Size") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Least-recently-used items are evicted automatically when cached files exceed this limit. Open and minimized viewers are never evicted.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MaxCacheTier.entries.forEach { tier ->
                                    FilterChip(
                                        selected = settings.maxCacheTier == tier,
                                        onClick = {
                                            haptics(NikuHapticEvent.SELECTION)
                                            state.setMaxCacheTier(tier)
                                            refreshNonce++
                                        },
                                        label = { Text(tier.label) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Per-Course Storage
                if (breakdown.byCourseBytes.isNotEmpty()) {
                    item(key = "per-course-storage") {
                        StorageSectionBlock(title = "Storage by Course") {
                            val courseEntries = breakdown.byCourseBytes.entries.toList()
                            courseEntries.forEachIndexed { index, (courseId, bytes) ->
                                val course = state.courseById(courseId)
                                val label = course?.let { "${it.code} • ${it.title}" } ?: courseId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = NikuCacheManager.formatByteCount(bytes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                val res = state.clearCourseCache(courseId)
                                                lastClearResult = res
                                                haptics(NikuHapticEvent.SUCCESS)
                                                refreshNonce++
                                                onCacheChanged()
                                            }
                                        }
                                    ) {
                                        Text("Clear")
                                    }
                                }
                                if (index < courseEntries.lastIndex) {
                                    SettingsDivider()
                                }
                            }
                        }
                    }
                }

                // 5. Clear All Cache
                item(key = "clear-all-cache") {
                    StorageSectionBlock(title = "Reset Cache") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics(NikuHapticEvent.WARNING)
                                    showClearAllConfirm = true
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Clear All Cache",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "Keeps personal tasks, drafts, settings, and open viewers",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingLimitTarget?.let { target ->
        val currentMB = settings.limitMBFor(target.category, target.onWifi)
        AlertDialog(
            onDismissRequest = { editingLimitTarget = null },
            title = {
                val netLabel = if (target.onWifi) "Wi-Fi" else "Mobile Data"
                Text("$netLabel Limit • ${target.category.label}")
            },
            text = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PRESET_LIMITS_MB.forEach { presetMB ->
                        FilterChip(
                            selected = currentMB == presetMB,
                            onClick = {
                                haptics(NikuHapticEvent.SELECTION)
                                state.setCategoryLimitMB(target.category, target.onWifi, presetMB)
                                editingLimitTarget = null
                            },
                            label = { Text(formatLimitLabel(presetMB)) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingLimitTarget = null }) {
                    Text("Done")
                }
            }
        )
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text("Clear All Cached Resources?") },
            text = {
                Text("This removes cached documents, videos, and temporary files. Active or minimized viewer items, drafts, personal tasks, and settings are preserved.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllConfirm = false
                        scope.launch {
                            val res = state.clearAllManagedCache {
                                NikuCacheManager.clearLocalCache(context)
                                WebViewPool.clearHttpDiskCache(context)
                            }
                            lastClearResult = res
                            haptics(NikuHapticEvent.SUCCESS)
                            refreshNonce++
                            onCacheChanged()
                        }
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CategoryStackedBar(breakdown: StorageBreakdown) {
    val total = breakdown.totalBytes.coerceAtLeast(1L)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (breakdown.totalBytes > 0L) {
            ResourceCategory.entries.forEach { category ->
                val bytes = breakdown.byCategoryBytes[category] ?: 0L
                if (bytes > 0L) {
                    val fraction = (bytes.toFloat() / total.toFloat()).coerceAtLeast(0.03f)
                    Box(
                        modifier = Modifier
                            .weight(fraction)
                            .fillMaxHeight()
                            .background(categoryColor(category))
                    )
                }
            }
        }
    }
}

@Composable
private fun categoryColor(category: ResourceCategory): Color = when (category) {
    ResourceCategory.DOCUMENTS -> MaterialTheme.colorScheme.primary
    ResourceCategory.VIDEOS -> MaterialTheme.colorScheme.tertiary
    ResourceCategory.IMAGES -> MaterialTheme.colorScheme.secondary
    ResourceCategory.OTHER -> MaterialTheme.colorScheme.outline
}

@Composable
private fun StorageSectionBlock(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        GroupedSectionCard {
            content()
        }
    }
}

@Composable
private fun StorageSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LimitValueRow(
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatLimitLabel(limitMB: Int): String =
    if (limitMB <= 0) "Off" else "$limitMB MB"
