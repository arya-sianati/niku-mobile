package com.niku.app.search

import com.niku.app.data.AcademicSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

interface DeviceSearchBackend {
    suspend fun queryExistingIds(namespace: String): Set<String>
    suspend fun removeIds(namespace: String, ids: Set<String>)
    suspend fun upsertRecords(namespace: String, records: List<SpotlightAllowlistRecord>)
    suspend fun purgeAll(namespace: String)
}

interface ShortcutBackend {
    suspend fun publishShortcuts(records: List<SpotlightAllowlistRecord>)
    suspend fun clearAllShortcuts()
}

/**
 * Serializes all local AppSearch, platform AppSearch, and dynamic shortcut updates behind a
 * single [Mutex] while tracking a monotonic [AtomicLong] generation counter and latest target state.
 *
 * Ensures:
 * - Superseded in-flight rebuilds abort before publishing stale records or shortcuts.
 * - `purgeAll` / `enabled = false` waits for any already-executing backend I/O to settle before
 *   clearing all stores, so older rebuilds never resurrect cleared entries.
 * - Stale document IDs (`existingIds - targetIds`) are explicitly removed from every backend,
 *   including when the target record list is empty.
 */
class DeviceSearchSyncCoordinator(
    private val localBackend: DeviceSearchBackend,
    private val platformBackend: DeviceSearchBackend? = null,
    private val shortcutBackend: ShortcutBackend,
    private val namespace: String = DEFAULT_NAMESPACE
) {
    companion object {
        const val DEFAULT_NAMESPACE = "niku"
    }

    private data class TargetState(
        val generation: Long,
        val enabled: Boolean,
        val records: List<SpotlightAllowlistRecord>
    )

    private val mutex = Mutex()
    private val generationCounter = AtomicLong(0L)
    private val stateLock = Any()

    @Volatile
    private var pendingTarget = TargetState(
        generation = 0L,
        enabled = false,
        records = emptyList()
    )

    @Volatile
    private var lastCompletedGeneration = 0L

    val currentGeneration: Long
        get() = generationCounter.get()

    val completedGeneration: Long
        get() = lastCompletedGeneration

    suspend fun sync(snapshot: AcademicSnapshot, enabled: Boolean) {
        val records = if (enabled) {
            NikuSearchEngine.buildSpotlightAllowlist(snapshot)
        } else {
            emptyList()
        }
        syncRecords(records = records, enabled = enabled)
    }

    suspend fun syncRecords(records: List<SpotlightAllowlistRecord>, enabled: Boolean) {
        val normalizedRecords = if (enabled) records.toList() else emptyList()
        synchronized(stateLock) {
            val gen = generationCounter.incrementAndGet()
            pendingTarget = TargetState(
                generation = gen,
                enabled = enabled,
                records = normalizedRecords
            )
        }
        drainPendingTargets()
    }

    suspend fun purgeAll() {
        syncRecords(records = emptyList(), enabled = false)
    }

    private suspend fun drainPendingTargets() {
        mutex.withLock {
            while (true) {
                currentCoroutineContext().ensureActive()
                val target = synchronized(stateLock) {
                    if (lastCompletedGeneration >= pendingTarget.generation) {
                        return
                    }
                    pendingTarget
                }
                val completed = executeTarget(target)
                if (completed) {
                    synchronized(stateLock) {
                        if (target.generation > lastCompletedGeneration) {
                            lastCompletedGeneration = target.generation
                        }
                        if (lastCompletedGeneration >= pendingTarget.generation) {
                            return
                        }
                    }
                }
            }
        }
    }

    private fun isTargetCurrent(target: TargetState): Boolean {
        val latest = pendingTarget
        return latest.generation == target.generation && latest.enabled == target.enabled
    }

    private suspend fun checkActiveAndCurrent(target: TargetState): Boolean {
        currentCoroutineContext().ensureActive()
        return isTargetCurrent(target)
    }

    private suspend fun executeTarget(target: TargetState): Boolean {
        if (!checkActiveAndCurrent(target)) return false

        if (!target.enabled) {
            if (!purgeBackend(localBackend, target)) return false
            if (platformBackend != null && !purgeBackend(platformBackend, target)) return false
            if (!clearShortcuts(target)) return false
            return checkActiveAndCurrent(target)
        }

        if (!syncBackend(localBackend, target)) return false
        if (platformBackend != null && !syncBackend(platformBackend, target)) return false
        if (!syncShortcuts(target)) return false
        return checkActiveAndCurrent(target)
    }

    private suspend fun syncBackend(
        backend: DeviceSearchBackend,
        target: TargetState
    ): Boolean {
        val targetIds = target.records.mapTo(LinkedHashSet(target.records.size)) { it.uniqueId }
        try {
            if (!checkActiveAndCurrent(target)) return false
            val existingIds = backend.queryExistingIds(namespace)
            if (!checkActiveAndCurrent(target)) return false

            val staleIds = existingIds.filterTo(LinkedHashSet()) { it !in targetIds }
            if (staleIds.isNotEmpty()) {
                backend.removeIds(namespace, staleIds)
                if (!checkActiveAndCurrent(target)) return false
            }

            if (target.records.isNotEmpty()) {
                backend.upsertRecords(namespace, target.records)
                if (!checkActiveAndCurrent(target)) return false
            }
            return true
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            return checkActiveAndCurrent(target)
        }
    }

    private suspend fun purgeBackend(
        backend: DeviceSearchBackend,
        target: TargetState
    ): Boolean {
        return try {
            if (!checkActiveAndCurrent(target)) return false
            backend.purgeAll(namespace)
            checkActiveAndCurrent(target)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            checkActiveAndCurrent(target)
        }
    }

    private suspend fun syncShortcuts(target: TargetState): Boolean {
        return try {
            if (!checkActiveAndCurrent(target)) return false
            if (target.records.isEmpty()) {
                shortcutBackend.clearAllShortcuts()
            } else {
                shortcutBackend.publishShortcuts(target.records)
            }
            checkActiveAndCurrent(target)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            checkActiveAndCurrent(target)
        }
    }

    private suspend fun clearShortcuts(target: TargetState): Boolean {
        return try {
            if (!checkActiveAndCurrent(target)) return false
            shortcutBackend.clearAllShortcuts()
            checkActiveAndCurrent(target)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            checkActiveAndCurrent(target)
        }
    }
}
