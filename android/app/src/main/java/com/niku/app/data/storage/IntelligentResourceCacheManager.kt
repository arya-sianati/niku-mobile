package com.niku.app.data.storage

import com.niku.app.model.DataStorageSettings
import com.niku.app.model.ResourceCategory
import com.niku.app.util.JsonArray
import com.niku.app.util.JsonBool
import com.niku.app.util.JsonCodec
import com.niku.app.util.JsonNull
import com.niku.app.util.JsonNumber
import com.niku.app.util.JsonObject
import com.niku.app.util.JsonString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.math.max

/**
 * Pure-Kotlin intelligent resource cache manager with category/scope isolation,
 * atomic .tmp -> final writes, SHA-256 & byte verification, true LRU eviction,
 * active/minimized viewer & in-flight protection, network-aware auto-download limits,
 * and PDF search index sync callbacks.
 */
class IntelligentResourceCacheManager(
    private val cacheRoot: File,
    private val transport: ResourceTransport,
    private val networkMonitor: NetworkMonitor,
    private val diskSpaceProvider: DiskSpaceProvider,
    private val clock: CacheClock = SystemCacheClock,
    private val settingsProvider: () -> DataStorageSettings = { DataStorageSettings() },
    private val protectedResourceIdsProvider: () -> Set<String> = { emptySet() },
    private val onPdfInvalidated: (String) -> Unit = {},
    private val onPdfCommitted: (String, File) -> Unit = { _, _ -> },
    private val minFreeHeadroomBytes: Long = CachePolicyEvaluator.DEFAULT_MIN_FREE_HEADROOM_BYTES,
    private val maxTransientRetries: Int = 2,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val mutex = Mutex()
    private val manifestFile = File(cacheRoot, MANIFEST_FILE_NAME)
    private val entries = linkedMapOf<String, CachedResourceEntry>()
    private val inFlightTransfers = mutableMapOf<String, CompletableDeferred<CachedResourceEntry>>()
    private val inFlightResourceRefCounts = mutableMapOf<String, Int>()

    init {
        cacheRoot.mkdirs()
        cleanupStaleTmpFiles(cacheRoot)
        loadAndReconcileManifest()
    }

    suspend fun getCachedFile(scope: CacheScopeKey, resourceId: String): File? = mutex.withLock {
        val key = entryKey(scope, resourceId)
        val entry = entries[key] ?: return@withLock null
        if (entry.revoked) return@withLock null
        val file = File(cacheRoot, entry.relativePath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            entries.remove(key)
            persistManifest()
            if (entry.isPdf) onPdfInvalidated(resourceId)
            return@withLock null
        }
        val now = clock.nowMillis()
        entries[key] = entry.copy(lastAccessedAtMillis = now)
        persistManifest()
        file
    }

    suspend fun touch(scope: CacheScopeKey, resourceId: String): Boolean = mutex.withLock {
        val key = entryKey(scope, resourceId)
        val existing = entries[key] ?: return@withLock false
        if (existing.revoked) return@withLock false
        entries[key] = existing.copy(lastAccessedAtMillis = clock.nowMillis())
        persistManifest()
        true
    }

    suspend fun getOrFetch(request: ResourceTransferRequest): CachedResourceEntry {
        val dedupeKey = request.dedupeKey()
        val scopeKey = entryKey(request.scope, request.resourceId)
        val settings = settingsProvider()

        val (immediate, deferred, isOwner) = mutex.withLock {
            val existing = entries[scopeKey]
            if (existing != null && !existing.revoked && existing.versionToken == request.versionToken) {
                val file = File(cacheRoot, existing.relativePath)
                if (file.exists() && file.isFile && file.length() > 0L) {
                    val touched = existing.copy(lastAccessedAtMillis = clock.nowMillis())
                    entries[scopeKey] = touched
                    persistManifest()
                    return@withLock Triple(touched, null, false)
                } else {
                    entries.remove(scopeKey)
                    persistManifest()
                    if (existing.isPdf) onPdfInvalidated(existing.resourceId)
                }
            }

            if (request.isAutoDownload) {
                if (!CachePolicyEvaluator.canProceedAutoDownload(request, settings, networkMonitor.currentState)) {
                    throw ResourceTransferException(
                        TransferFailureReason.DISABLED_BY_POLICY,
                        "Auto-download blocked by policy or archived course."
                    )
                }
            }

            val existingInFlight = inFlightTransfers[dedupeKey]
            if (existingInFlight != null) {
                return@withLock Triple(null, existingInFlight, false)
            }

            val created = CompletableDeferred<CachedResourceEntry>()
            inFlightTransfers[dedupeKey] = created
            inFlightResourceRefCounts[request.resourceId] = (inFlightResourceRefCounts[request.resourceId] ?: 0) + 1
            Triple(null, created, true)
        }

        if (immediate != null) return immediate
        val activeDeferred = deferred!!
        if (!isOwner) {
            return activeDeferred.await()
        }

        return try {
            val committed = executeWithRetries(request)
            activeDeferred.complete(committed)
            committed
        } catch (t: Throwable) {
            activeDeferred.completeExceptionally(t)
            throw t
        } finally {
            mutex.withLock {
                if (inFlightTransfers[dedupeKey] === activeDeferred) {
                    inFlightTransfers.remove(dedupeKey)
                }
                val count = (inFlightResourceRefCounts[request.resourceId] ?: 1) - 1
                if (count <= 0) {
                    inFlightResourceRefCounts.remove(request.resourceId)
                } else {
                    inFlightResourceRefCounts[request.resourceId] = count
                }
            }
        }
    }

    private suspend fun executeWithRetries(request: ResourceTransferRequest): CachedResourceEntry {
        var attempt = 0
        while (true) {
            try {
                return executeSingleAttempt(request)
            } catch (e: ResourceTransferException) {
                if (e.reason == TransferFailureReason.ACCESS_REVOKED) {
                    revokeAccess(request.scope, request.resourceId)
                }
                val shouldRetry = e.reason == TransferFailureReason.TRANSIENT && attempt < maxTransientRetries
                if (!shouldRetry) throw e
                attempt++
            }
        }
    }

    private suspend fun executeSingleAttempt(request: ResourceTransferRequest): CachedResourceEntry {
        val settings = settingsProvider()
        val currentTotal = mutex.withLock { entries.values.sumOf { it.actualBytes } }
        val avail = diskSpaceProvider.availableBytes()
        val effectiveMax = CachePolicyEvaluator.effectiveMaxCacheBytes(
            tier = settings.maxCacheTier,
            availableDiskBytes = avail,
            currentCacheBytes = currentTotal,
            minHeadroomBytes = minFreeHeadroomBytes
        )

        val neededEstimate = request.expectedBytes ?: 1L
        if (avail - neededEstimate < minFreeHeadroomBytes && neededEstimate > 0L) {
            // Try evicting unprotected entries first
            evictToFit(requiredAdditionalBytes = neededEstimate, effectiveMaxBytes = effectiveMax)
            val availAfter = diskSpaceProvider.availableBytes()
            if (availAfter - neededEstimate < minFreeHeadroomBytes) {
                throw ResourceTransferException(
                    TransferFailureReason.INSUFFICIENT_SPACE,
                    "Insufficient disk headroom for transfer."
                )
            }
        }

        val relativeFinal = buildRelativePath(request)
        val finalFile = File(cacheRoot, relativeFinal)
        val tmpFile = File(finalFile.parentFile, "${finalFile.name}.tmp")
        finalFile.parentFile?.mkdirs()

        var transferJob: Job? = null
        try {
            return coroutineScope {
                val job = coroutineContext[Job]
                transferJob = job
                val monitorJob = if (request.isAutoDownload) {
                    launch {
                        networkMonitor.stateFlow.collect { netState ->
                            val latestSettings = settingsProvider()
                            if (!CachePolicyEvaluator.canProceedAutoDownload(request, latestSettings, netState)) {
                                job?.cancel(CancellationException("Network changed or auto-download disabled"))
                            }
                        }
                    }
                } else null

                try {
                    val payload = withContext(ioDispatcher) {
                        transport.openStream(request)
                    }
                    val expectedBytes = payload.expectedBytes ?: request.expectedBytes
                    val expectedSha = payload.sha256Hex ?: request.expectedSha256Hex
                    val autoCap = if (request.isAutoDownload) {
                        CachePolicyEvaluator.activeAutoDownloadLimitBytes(
                            settingsProvider(),
                            request.category,
                            networkMonitor.currentState
                        ) ?: throw ResourceTransferException(
                            TransferFailureReason.CANCELLED,
                            "Auto-download disabled on current network."
                        )
                    } else null

                    if (autoCap != null && expectedBytes != null && expectedBytes > autoCap) {
                        runCatching { payload.inputStream.close() }
                        throw ResourceTransferException(
                            TransferFailureReason.SIZE_LIMIT_EXCEEDED,
                            "Expected size $expectedBytes exceeds auto-download cap $autoCap."
                        )
                    }

                    val (writtenBytes, shaHex) = withContext(ioDispatcher) {
                        streamToTempFile(
                            payload = payload,
                            tmpFile = tmpFile,
                            autoCapBytes = autoCap,
                            isAutoDownload = request.isAutoDownload,
                            request = request
                        )
                    }

                    if (writtenBytes <= 0L) {
                        throw ResourceTransferException(
                            TransferFailureReason.INTEGRITY_MISMATCH,
                            "Downloaded payload is empty."
                        )
                    }
                    if (expectedBytes != null && writtenBytes != expectedBytes) {
                        throw ResourceTransferException(
                            TransferFailureReason.INTEGRITY_MISMATCH,
                            "Byte count mismatch: expected $expectedBytes, got $writtenBytes."
                        )
                    }
                    if (expectedSha != null && !shaHex.equals(expectedSha, ignoreCase = true)) {
                        throw ResourceTransferException(
                            TransferFailureReason.INTEGRITY_MISMATCH,
                            "SHA-256 mismatch."
                        )
                    }

                    // Re-check disk headroom before commit
                    val availBeforeCommit = diskSpaceProvider.availableBytes()
                    if (availBeforeCommit < minFreeHeadroomBytes) {
                        throw ResourceTransferException(
                            TransferFailureReason.INSUFFICIENT_SPACE,
                            "Insufficient disk headroom before commit."
                        )
                    }

                    withContext(ioDispatcher) {
                        moveAtomically(tmpFile, finalFile)
                    }

                    val now = clock.nowMillis()
                    val newEntry = CachedResourceEntry(
                        resourceId = request.resourceId,
                        scope = request.scope,
                        category = request.category,
                        versionToken = request.versionToken,
                        expectedBytes = expectedBytes,
                        actualBytes = writtenBytes,
                        sha256Hex = shaHex,
                        relativePath = relativeFinal,
                        createdAtMillis = now,
                        lastAccessedAtMillis = now,
                        isPdf = request.isPdf,
                        revoked = false
                    )

                    val previousEntry = mutex.withLock {
                        val key = entryKey(request.scope, request.resourceId)
                        val prev = entries[key]
                        entries[key] = newEntry
                        persistManifest()
                        prev
                    }

                    // Delete old version file only AFTER new version is committed
                    if (previousEntry != null && previousEntry.relativePath != relativeFinal) {
                        val oldFile = File(cacheRoot, previousEntry.relativePath)
                        withContext(ioDispatcher) { runCatching { oldFile.delete() } }
                        if (previousEntry.isPdf) {
                            onPdfInvalidated(previousEntry.resourceId)
                        }
                    }
                    if (newEntry.isPdf) {
                        onPdfCommitted(newEntry.resourceId, finalFile)
                    }

                    enforceLruBudget()
                    newEntry
                } finally {
                    monitorJob?.cancel()
                }
            }
        } catch (ce: CancellationException) {
            withContext(ioDispatcher) { runCatching { tmpFile.delete() } }
            throw ResourceTransferException(TransferFailureReason.CANCELLED, ce.message ?: "Transfer cancelled", ce)
        } catch (t: Throwable) {
            withContext(ioDispatcher) { runCatching { tmpFile.delete() } }
            throw t
        }
    }

    private fun streamToTempFile(
        payload: ResourceStreamPayload,
        tmpFile: File,
        autoCapBytes: Long?,
        isAutoDownload: Boolean,
        request: ResourceTransferRequest
    ): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val buffer = ByteArray(16 * 1024)
        payload.inputStream.use { input ->
            FileOutputStream(tmpFile, false).use { output ->
                while (true) {
                    if (isAutoDownload && !CachePolicyEvaluator.canProceedAutoDownload(
                            request,
                            settingsProvider(),
                            networkMonitor.currentState
                        )
                    ) {
                        throw ResourceTransferException(
                            TransferFailureReason.CANCELLED,
                            "Network no longer permits auto-download."
                        )
                    }
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (autoCapBytes != null && total > autoCapBytes) {
                        throw ResourceTransferException(
                            TransferFailureReason.SIZE_LIMIT_EXCEEDED,
                            "Stream exceeded unknown-size auto-download cap of $autoCapBytes bytes."
                        )
                    }
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
                output.fd.sync()
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return total to hex
    }

    /**
     * Registers or updates an already-generated local file (e.g., demo PDF) into the managed cache.
     */
    suspend fun registerExistingFile(
        request: ResourceTransferRequest,
        sourceFile: File
    ): CachedResourceEntry = mutex.withLock {
        val relativeFinal = buildRelativePath(request)
        val finalFile = File(cacheRoot, relativeFinal)
        if (sourceFile.absolutePath != finalFile.absolutePath) {
            finalFile.parentFile?.mkdirs()
            val tmpFile = File(finalFile.parentFile, "${finalFile.name}.tmp")
            withContext(ioDispatcher) {
                sourceFile.inputStream().use { input ->
                    FileOutputStream(tmpFile, false).use { output ->
                        input.copyTo(output)
                        output.fd.sync()
                    }
                }
                moveAtomically(tmpFile, finalFile)
            }
        }
        val size = finalFile.length()
        val sha = withContext(ioDispatcher) { computeSha256(finalFile) }
        val now = clock.nowMillis()
        val entry = CachedResourceEntry(
            resourceId = request.resourceId,
            scope = request.scope,
            category = request.category,
            versionToken = request.versionToken,
            expectedBytes = size,
            actualBytes = size,
            sha256Hex = sha,
            relativePath = relativeFinal,
            createdAtMillis = now,
            lastAccessedAtMillis = now,
            isPdf = request.isPdf,
            revoked = false
        )
        val key = entryKey(request.scope, request.resourceId)
        val prev = entries[key]
        entries[key] = entry
        persistManifest()
        if (prev != null && prev.relativePath != relativeFinal) {
            withContext(ioDispatcher) { runCatching { File(cacheRoot, prev.relativePath).delete() } }
            if (prev.isPdf) onPdfInvalidated(prev.resourceId)
        }
        if (entry.isPdf) {
            onPdfCommitted(entry.resourceId, finalFile)
        }
        entry
    }

    suspend fun revokeAccess(scope: CacheScopeKey, resourceId: String) {
        val protectedIds = protectedResourceIdsProvider()
        val key = entryKey(scope, resourceId)
        var shouldNotifyPdf = false
        mutex.withLock {
            val entry = entries[key] ?: run {
                onPdfInvalidated(resourceId)
                return
            }
            shouldNotifyPdf = entry.isPdf
            val isProtected = resourceId in protectedIds || (inFlightResourceRefCounts[resourceId] ?: 0) > 0
            if (isProtected) {
                entries[key] = entry.copy(revoked = true)
            } else {
                entries.remove(key)
                withContext(ioDispatcher) { runCatching { File(cacheRoot, entry.relativePath).delete() } }
            }
            persistManifest()
        }
        if (shouldNotifyPdf) {
            onPdfInvalidated(resourceId)
        }
    }

    suspend fun cleanupRevokedIfUnprotected() {
        val protectedIds = protectedResourceIdsProvider()
        mutex.withLock {
            val toDelete = entries.entries.filter { (_, entry) ->
                entry.revoked &&
                    entry.resourceId !in protectedIds &&
                    (inFlightResourceRefCounts[entry.resourceId] ?: 0) == 0
            }
            if (toDelete.isEmpty()) return@withLock
            for ((k, entry) in toDelete) {
                entries.remove(k)
                withContext(ioDispatcher) { runCatching { File(cacheRoot, entry.relativePath).delete() } }
                if (entry.isPdf) onPdfInvalidated(entry.resourceId)
            }
            persistManifest()
        }
    }

    suspend fun enforceLruBudget(): Int {
        val settings = settingsProvider()
        val avail = diskSpaceProvider.availableBytes()
        val currentTotal = mutex.withLock { entries.values.sumOf { it.actualBytes } }
        val effectiveMax = CachePolicyEvaluator.effectiveMaxCacheBytes(
            tier = settings.maxCacheTier,
            availableDiskBytes = avail,
            currentCacheBytes = currentTotal,
            minHeadroomBytes = minFreeHeadroomBytes
        )
        return evictToFit(requiredAdditionalBytes = 0L, effectiveMaxBytes = effectiveMax)
    }

    private suspend fun evictToFit(requiredAdditionalBytes: Long, effectiveMaxBytes: Long): Int {
        val protectedIds = protectedResourceIdsProvider()
        val invalidatedPdfs = mutableListOf<String>()
        var evictedCount = 0

        mutex.withLock {
            var totalBytes = entries.values.sumOf { it.actualBytes }
            var avail = diskSpaceProvider.availableBytes()
            val needsBudgetEviction = { totalBytes > effectiveMaxBytes }
            val needsHeadroomEviction = { requiredAdditionalBytes > 0L && (avail - requiredAdditionalBytes) < minFreeHeadroomBytes }

            if (!needsBudgetEviction() && !needsHeadroomEviction()) {
                return@withLock
            }

            val candidates = entries.entries
                .filter { (_, e) ->
                    e.resourceId !in protectedIds &&
                        (inFlightResourceRefCounts[e.resourceId] ?: 0) == 0
                }
                .sortedWith(
                    compareBy<Map.Entry<String, CachedResourceEntry>> { it.value.lastAccessedAtMillis }
                        .thenBy { it.value.createdAtMillis }
                        .thenBy { it.value.resourceId }
                )

            for ((k, entry) in candidates) {
                if (!needsBudgetEviction() && !needsHeadroomEviction()) break
                entries.remove(k)
                withContext(ioDispatcher) { runCatching { File(cacheRoot, entry.relativePath).delete() } }
                totalBytes = max(0L, totalBytes - entry.actualBytes)
                avail += entry.actualBytes
                evictedCount++
                if (entry.isPdf) invalidatedPdfs.add(entry.resourceId)
            }
            if (evictedCount > 0) {
                persistManifest()
            }
        }

        invalidatedPdfs.forEach(onPdfInvalidated)
        return evictedCount
    }

    suspend fun clearCourse(courseId: String): ClearCacheResult =
        clearMatching { it.scope.courseId == courseId }

    suspend fun clearAll(): ClearCacheResult =
        clearMatching { true }

    private suspend fun clearMatching(predicate: (CachedResourceEntry) -> Boolean): ClearCacheResult {
        val protectedIds = protectedResourceIdsProvider()
        var deletedBytes = 0L
        var deletedCount = 0
        var protectedBytes = 0L
        var protectedCount = 0
        val invalidatedPdfs = mutableListOf<String>()

        mutex.withLock {
            val matching = entries.entries.filter { predicate(it.value) }
            for ((k, entry) in matching) {
                val isProtected = entry.resourceId in protectedIds ||
                    (inFlightResourceRefCounts[entry.resourceId] ?: 0) > 0
                if (isProtected) {
                    protectedBytes += entry.actualBytes
                    protectedCount++
                } else {
                    entries.remove(k)
                    withContext(ioDispatcher) { runCatching { File(cacheRoot, entry.relativePath).delete() } }
                    deletedBytes += entry.actualBytes
                    deletedCount++
                    if (entry.isPdf) invalidatedPdfs.add(entry.resourceId)
                }
            }
            if (deletedCount > 0) {
                persistManifest()
            }
        }

        invalidatedPdfs.forEach(onPdfInvalidated)
        return ClearCacheResult(
            deletedBytes = deletedBytes,
            deletedCount = deletedCount,
            protectedBytes = protectedBytes,
            protectedCount = protectedCount
        )
    }

    suspend fun getBreakdown(): StorageBreakdown = mutex.withLock {
        val protectedIds = protectedResourceIdsProvider()
        val byCategory = ResourceCategory.entries.associateWith { 0L }.toMutableMap()
        val byCourse = linkedMapOf<String, Long>()
        var total = 0L
        var protectedBytes = 0L
        var protectedCount = 0

        for (entry in entries.values) {
            total += entry.actualBytes
            byCategory[entry.category] = (byCategory[entry.category] ?: 0L) + entry.actualBytes
            byCourse[entry.scope.courseId] = (byCourse[entry.scope.courseId] ?: 0L) + entry.actualBytes
            if (entry.resourceId in protectedIds || (inFlightResourceRefCounts[entry.resourceId] ?: 0) > 0) {
                protectedBytes += entry.actualBytes
                protectedCount++
            }
        }

        StorageBreakdown(
            totalBytes = total,
            byCategoryBytes = byCategory,
            byCourseBytes = byCourse,
            protectedBytes = protectedBytes,
            protectedCount = protectedCount
        )
    }

    suspend fun snapshotEntries(): List<CachedResourceEntry> = mutex.withLock {
        entries.values.toList()
    }

    private fun entryKey(scope: CacheScopeKey, resourceId: String): String =
        "${scope.relativeDirectory()}::$resourceId"

    private fun buildRelativePath(request: ResourceTransferRequest): String {
        val safeId = CacheScopeKey.sanitizeSegment(request.resourceId)
        val safeVer = CacheScopeKey.sanitizeSegment(request.versionToken)
        val ext = request.fileExtension.trim().trimStart('.').ifEmpty { "bin" }
        return "${request.scope.relativeDirectory()}/${request.category.dirName}/${safeId}_${safeVer}.$ext"
    }

    private fun moveAtomically(tmpFile: File, finalFile: File) {
        try {
            Files.move(
                tmpFile.toPath(),
                finalFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (_: Throwable) {
            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val r = input.read(buf)
                if (r < 0) break
                digest.update(buf, 0, r)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun cleanupStaleTmpFiles(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                cleanupStaleTmpFiles(child)
            } else if (child.name.endsWith(".tmp")) {
                runCatching { child.delete() }
            }
        }
    }

    private fun loadAndReconcileManifest() {
        if (!manifestFile.exists() || !manifestFile.isFile) return
        val raw = runCatching { manifestFile.readText() }.getOrNull() ?: return
        val root = JsonCodec.parseObjectOrNull(raw) ?: return
        val arr = root.arrayOrNull("entries") ?: return
        var dirty = false
        for (item in arr.items) {
            val obj = item as? JsonObject ?: continue
            val resourceId = obj.stringOrNull("resourceId") ?: continue
            val accountId = obj.stringOrNull("accountId") ?: CacheScopeKey.DEFAULT_ACCOUNT_ID
            val institutionId = obj.stringOrNull("institutionId") ?: CacheScopeKey.DEFAULT_INSTITUTION_ID
            val courseId = obj.stringOrNull("courseId") ?: continue
            val catStr = obj.stringOrNull("category") ?: ResourceCategory.OTHER.name
            val category = ResourceCategory.entries.firstOrNull { it.name == catStr } ?: ResourceCategory.OTHER
            val versionToken = obj.stringOrNull("versionToken") ?: "v1"
            val expectedBytes = obj.longOrNull("expectedBytes")
            val actualBytes = obj.longOrNull("actualBytes") ?: continue
            val sha256Hex = obj.stringOrNull("sha256Hex")
            val relativePath = obj.stringOrNull("relativePath") ?: continue
            val createdAt = obj.longOrNull("createdAtMillis") ?: 0L
            val lastAccessedAt = obj.longOrNull("lastAccessedAtMillis") ?: createdAt
            val isPdf = obj.boolOrNull("isPdf") ?: false
            val revoked = obj.boolOrNull("revoked") ?: false

            val diskFile = File(cacheRoot, relativePath)
            if (revoked || !diskFile.exists() || !diskFile.isFile || diskFile.length() <= 0L) {
                runCatching { diskFile.delete() }
                dirty = true
                continue
            }
            val scope = CacheScopeKey(accountId, institutionId, courseId)
            entries[entryKey(scope, resourceId)] = CachedResourceEntry(
                resourceId = resourceId,
                scope = scope,
                category = category,
                versionToken = versionToken,
                expectedBytes = expectedBytes,
                actualBytes = diskFile.length().takeIf { it > 0L } ?: actualBytes,
                sha256Hex = sha256Hex,
                relativePath = relativePath,
                createdAtMillis = createdAt,
                lastAccessedAtMillis = lastAccessedAt,
                isPdf = isPdf,
                revoked = false
            )
        }
        if (dirty) {
            persistManifest()
        }
    }

    private fun persistManifest() {
        runCatching {
            cacheRoot.mkdirs()
            val tmp = File(cacheRoot, "$MANIFEST_FILE_NAME.tmp")
            val json = JsonObject(
                linkedMapOf(
                    "schemaVersion" to JsonNumber(MANIFEST_SCHEMA_VERSION),
                    "entries" to JsonArray(
                        entries.values.map { e ->
                            JsonObject(
                                linkedMapOf(
                                    "resourceId" to JsonString(e.resourceId),
                                    "accountId" to JsonString(e.scope.accountId),
                                    "institutionId" to JsonString(e.scope.institutionId),
                                    "courseId" to JsonString(e.scope.courseId),
                                    "category" to JsonString(e.category.name),
                                    "versionToken" to JsonString(e.versionToken),
                                    "expectedBytes" to (e.expectedBytes?.let { JsonNumber(it) } ?: JsonNull),
                                    "actualBytes" to JsonNumber(e.actualBytes),
                                    "sha256Hex" to (e.sha256Hex?.let { JsonString(it) } ?: JsonNull),
                                    "relativePath" to JsonString(e.relativePath),
                                    "createdAtMillis" to JsonNumber(e.createdAtMillis),
                                    "lastAccessedAtMillis" to JsonNumber(e.lastAccessedAtMillis),
                                    "isPdf" to JsonBool(e.isPdf),
                                    "revoked" to JsonBool(e.revoked)
                                )
                            )
                        }
                    )
                )
            )
            tmp.writeText(json.toJsonString())
            moveAtomically(tmp, manifestFile)
        }
    }

    companion object {
        private const val MANIFEST_FILE_NAME = "manifest_v1.json"
        private const val MANIFEST_SCHEMA_VERSION = 1
    }
}
