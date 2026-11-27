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
    private val canonicalCacheRoot: File by lazy { cacheRoot.canonicalFile }
    private val manifestFile = File(cacheRoot, MANIFEST_FILE_NAME)
    private val entries = linkedMapOf<String, CachedResourceEntry>()
    private val inFlightTransfers = mutableMapOf<String, CompletableDeferred<CachedResourceEntry>>()
    private val inFlightResourceRefCounts = mutableMapOf<String, Int>()
    private val revocationGenerations = mutableMapOf<String, Long>()
    private val reservedBytesByAttempt = mutableMapOf<String, Long>()

    init {
        cacheRoot.mkdirs()
        cleanupStaleTmpFiles(cacheRoot)
        loadAndReconcileManifest()
    }

    suspend fun getCachedFile(scope: CacheScopeKey, resourceId: String): File? = mutex.withLock {
        val key = entryKey(scope, resourceId)
        val entry = entries[key] ?: return@withLock null
        if (entry.revoked) return@withLock null
        val file = resolveSafeCacheFile(entry.relativePath)
        if (file == null || !file.exists() || !file.isFile || file.length() <= 0L) {
            entries.remove(key)
            persistManifestOnIo()
            if (entry.isPdf) onPdfInvalidated(resourceId)
            return@withLock null
        }
        val now = clock.nowMillis()
        entries[key] = entry.copy(lastAccessedAtMillis = now)
        persistManifestOnIo()
        file
    }

    suspend fun touch(scope: CacheScopeKey, resourceId: String): Boolean = mutex.withLock {
        val key = entryKey(scope, resourceId)
        val existing = entries[key] ?: return@withLock false
        if (existing.revoked) return@withLock false
        entries[key] = existing.copy(lastAccessedAtMillis = clock.nowMillis())
        persistManifestOnIo()
        true
    }

    suspend fun getOrFetch(request: ResourceTransferRequest): CachedResourceEntry {
        val dedupeKey = request.dedupeKey()
        val scopeKey = entryKey(request.scope, request.resourceId)
        val settings = settingsProvider()

        val (immediate, deferred, isOwner, startRevGen) = mutex.withLock {
            val existing = entries[scopeKey]
            if (existing != null && !existing.revoked && existing.versionToken == request.versionToken) {
                val file = resolveSafeCacheFile(existing.relativePath)
                if (file != null && file.exists() && file.isFile && file.length() > 0L) {
                    val touched = existing.copy(lastAccessedAtMillis = clock.nowMillis())
                    entries[scopeKey] = touched
                    persistManifestOnIo()
                    return@withLock Quad(touched, null, false, 0L)
                } else {
                    entries.remove(scopeKey)
                    persistManifestOnIo()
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
                return@withLock Quad(null, existingInFlight, false, 0L)
            }

            val created = CompletableDeferred<CachedResourceEntry>()
            inFlightTransfers[dedupeKey] = created
            inFlightResourceRefCounts[request.resourceId] = (inFlightResourceRefCounts[request.resourceId] ?: 0) + 1
            val revGen = revocationGenerations[scopeKey] ?: 0L
            Quad(null, created, true, revGen)
        }

        if (immediate != null) return immediate
        val activeDeferred = deferred!!
        if (!isOwner) {
            return activeDeferred.await()
        }

        return try {
            val committed = executeWithRetries(request, startRevGen)
            activeDeferred.complete(committed)
            committed
        } catch (t: Throwable) {
            activeDeferred.completeExceptionally(t)
            throw t
        } finally {
            mutex.withLock {
                reservedBytesByAttempt.remove(dedupeKey)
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

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private suspend fun executeWithRetries(
        request: ResourceTransferRequest,
        startRevocationGen: Long
    ): CachedResourceEntry {
        var attempt = 0
        while (true) {
            try {
                return executeSingleAttempt(request, startRevocationGen)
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

    private suspend fun reserveBudgetOrThrow(reserveKey: String, neededBytes: Long) {
        val invalidatedPdfs = mutableListOf<String>()
        mutex.withLock {
            val settings = settingsProvider()
            var avail = diskSpaceProvider.availableBytes()
            var currentCommitted = entries.values.sumOf { it.actualBytes }
            val otherReserved = reservedBytesByAttempt.entries.sumOf { (k, v) -> if (k == reserveKey) 0L else v }
            var effectiveMax = CachePolicyEvaluator.effectiveMaxCacheBytes(
                tier = settings.maxCacheTier,
                availableDiskBytes = avail,
                currentCacheBytes = currentCommitted,
                minHeadroomBytes = minFreeHeadroomBytes
            )

            val needsEviction = (currentCommitted + otherReserved + neededBytes > effectiveMax) ||
                (neededBytes > 0L && (avail - otherReserved - neededBytes) < minFreeHeadroomBytes)

            if (needsEviction) {
                val requiredAdditional = otherReserved + neededBytes
                val evicted = evictToFitLocked(
                    requiredAdditionalBytes = requiredAdditional,
                    effectiveMaxBytes = effectiveMax,
                    otherReservedBytes = otherReserved,
                    neededBytesForAttempt = neededBytes,
                    invalidatedPdfsOut = invalidatedPdfs
                )
                if (evicted > 0) {
                    persistManifestOnIo()
                }
                avail = diskSpaceProvider.availableBytes()
                currentCommitted = entries.values.sumOf { it.actualBytes }
                effectiveMax = CachePolicyEvaluator.effectiveMaxCacheBytes(
                    tier = settings.maxCacheTier,
                    availableDiskBytes = avail,
                    currentCacheBytes = currentCommitted,
                    minHeadroomBytes = minFreeHeadroomBytes
                )
            }

            if (currentCommitted + otherReserved + neededBytes > effectiveMax ||
                (neededBytes > 0L && (avail - otherReserved - neededBytes) < minFreeHeadroomBytes)
            ) {
                throw ResourceTransferException(
                    TransferFailureReason.INSUFFICIENT_SPACE,
                    "Insufficient cache budget or disk headroom for transfer."
                )
            }
            reservedBytesByAttempt[reserveKey] = neededBytes
        }
        invalidatedPdfs.forEach(onPdfInvalidated)
    }

    private suspend fun executeSingleAttempt(
        request: ResourceTransferRequest,
        startRevocationGen: Long
    ): CachedResourceEntry {
        val dedupeKey = request.dedupeKey()
        val scopeKey = entryKey(request.scope, request.resourceId)

        // Pre-flight revocation check
        mutex.withLock {
            if ((revocationGenerations[scopeKey] ?: 0L) != startRevocationGen || entries[scopeKey]?.revoked == true) {
                throw ResourceTransferException(
                    TransferFailureReason.ACCESS_REVOKED,
                    "Access revoked before transfer started."
                )
            }
        }

        val neededEstimate = request.expectedBytes ?: 1L
        reserveBudgetOrThrow(dedupeKey, neededEstimate)

        val relativeFinal = buildRelativePath(request)
        val finalFile = resolveSafeCacheFile(relativeFinal)
            ?: throw ResourceTransferException(TransferFailureReason.CANCELLED, "Invalid cache path.")
        val tmpFile = File(finalFile.parentFile, "${finalFile.name}.tmp")
        finalFile.parentFile?.mkdirs()

        try {
            return coroutineScope {
                val job = coroutineContext[Job]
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

                    // Update reservation with exact writtenBytes and enforce budget/headroom before commit
                    reserveBudgetOrThrow(dedupeKey, writtenBytes)

                    // Check revocation BEFORE moving tmp -> final
                    mutex.withLock {
                        if ((revocationGenerations[scopeKey] ?: 0L) != startRevocationGen ||
                            entries[scopeKey]?.revoked == true
                        ) {
                            throw ResourceTransferException(
                                TransferFailureReason.ACCESS_REVOKED,
                                "Access revoked before commit."
                            )
                        }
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
                        if ((revocationGenerations[scopeKey] ?: 0L) != startRevocationGen ||
                            entries[scopeKey]?.revoked == true
                        ) {
                            // Revocation raced between moveAtomically and commit lock!
                            val existingPath = entries[scopeKey]?.relativePath
                            if (existingPath != relativeFinal) {
                                withContext(ioDispatcher) { runCatching { finalFile.delete() } }
                            }
                            throw ResourceTransferException(
                                TransferFailureReason.ACCESS_REVOKED,
                                "Access revoked inside commit critical section."
                            )
                        }
                        reservedBytesByAttempt.remove(dedupeKey)
                        val prev = entries[scopeKey]
                        entries[scopeKey] = newEntry
                        persistManifestOnIo()
                        prev
                    }

                    // Delete old version file only AFTER new version is committed and only if not active in viewer
                    if (previousEntry != null && previousEntry.relativePath != relativeFinal) {
                        val isProtected = previousEntry.resourceId in protectedResourceIdsProvider()
                        if (!isProtected) {
                            val oldFile = resolveSafeCacheFile(previousEntry.relativePath)
                            withContext(ioDispatcher) { runCatching { oldFile?.delete() } }
                        }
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
        } finally {
            mutex.withLock {
                reservedBytesByAttempt.remove(dedupeKey)
            }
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
     * Validates source existence, non-empty size, optional byte/SHA-256 integrity, budget/headroom,
     * and atomic .tmp -> final replacement. Never creates a manifest entry on failure.
     */
    suspend fun registerExistingFile(
        request: ResourceTransferRequest,
        sourceFile: File
    ): CachedResourceEntry {
        val relativeFinal = buildRelativePath(request)
        val finalFile = resolveSafeCacheFile(relativeFinal)
            ?: throw ResourceTransferException(TransferFailureReason.CANCELLED, "Invalid cache path.")
        val key = entryKey(request.scope, request.resourceId)

        // Validate source file before touching cache
        val sourceSize = withContext(ioDispatcher) {
            if (!sourceFile.exists() || !sourceFile.isFile) {
                throw ResourceTransferException(
                    TransferFailureReason.INTEGRITY_MISMATCH,
                    "Source file does not exist: ${sourceFile.name}"
                )
            }
            val len = sourceFile.length()
            if (len <= 0L) {
                throw ResourceTransferException(
                    TransferFailureReason.INTEGRITY_MISMATCH,
                    "Source file is empty: ${sourceFile.name}"
                )
            }
            len
        }

        if (request.expectedBytes != null && sourceSize != request.expectedBytes) {
            throw ResourceTransferException(
                TransferFailureReason.INTEGRITY_MISMATCH,
                "Source size $sourceSize does not match expected ${request.expectedBytes}."
            )
        }

        val reserveKey = "register::${request.dedupeKey()}"
        reserveBudgetOrThrow(reserveKey, sourceSize)

        val tmpFile = File(finalFile.parentFile, "${finalFile.name}.tmp")
        return try {
            val (actualSize, sha) = withContext(ioDispatcher) {
                if (sourceFile.canonicalPath != finalFile.canonicalPath) {
                    finalFile.parentFile?.mkdirs()
                    try {
                        sourceFile.inputStream().use { input ->
                            FileOutputStream(tmpFile, false).use { output ->
                                input.copyTo(output)
                                output.fd.sync()
                            }
                        }
                    } catch (t: Throwable) {
                        runCatching { tmpFile.delete() }
                        throw ResourceTransferException(
                            TransferFailureReason.TRANSIENT,
                            "Failed copying local file into cache: ${t.message}",
                            t
                        )
                    }
                    val copiedLen = tmpFile.length()
                    if (copiedLen <= 0L || copiedLen != sourceSize) {
                        runCatching { tmpFile.delete() }
                        throw ResourceTransferException(
                            TransferFailureReason.INTEGRITY_MISMATCH,
                            "Copied file size mismatch: expected $sourceSize, got $copiedLen."
                        )
                    }
                    val computedSha = computeSha256(tmpFile)
                    if (request.expectedSha256Hex != null &&
                        !computedSha.equals(request.expectedSha256Hex, ignoreCase = true)
                    ) {
                        runCatching { tmpFile.delete() }
                        throw ResourceTransferException(
                            TransferFailureReason.INTEGRITY_MISMATCH,
                            "SHA-256 mismatch on local file registration."
                        )
                    }
                    copiedLen to computedSha
                } else {
                    val computedSha = computeSha256(finalFile)
                    if (request.expectedSha256Hex != null &&
                        !computedSha.equals(request.expectedSha256Hex, ignoreCase = true)
                    ) {
                        throw ResourceTransferException(
                            TransferFailureReason.INTEGRITY_MISMATCH,
                            "SHA-256 mismatch on local file registration."
                        )
                    }
                    sourceSize to computedSha
                }
            }

            val previousEntry = mutex.withLock {
                val existing = entries[key]
                if (existing?.revoked == true) {
                    if (tmpFile.exists()) runCatching { tmpFile.delete() }
                    throw ResourceTransferException(
                        TransferFailureReason.ACCESS_REVOKED,
                        "Cannot register revoked resource."
                    )
                }
                if (tmpFile.exists()) {
                    withContext(ioDispatcher) { moveAtomically(tmpFile, finalFile) }
                }
                reservedBytesByAttempt.remove(reserveKey)
                val now = clock.nowMillis()
                val entry = CachedResourceEntry(
                    resourceId = request.resourceId,
                    scope = request.scope,
                    category = request.category,
                    versionToken = request.versionToken,
                    expectedBytes = request.expectedBytes ?: actualSize,
                    actualBytes = actualSize,
                    sha256Hex = sha,
                    relativePath = relativeFinal,
                    createdAtMillis = now,
                    lastAccessedAtMillis = now,
                    isPdf = request.isPdf,
                    revoked = false
                )
                entries[key] = entry
                persistManifestOnIo()
                existing to entry
            }

            val (prev, entry) = previousEntry
            if (prev != null && prev.relativePath != relativeFinal) {
                if (prev.resourceId !in protectedResourceIdsProvider()) {
                    val oldFile = resolveSafeCacheFile(prev.relativePath)
                    withContext(ioDispatcher) { runCatching { oldFile?.delete() } }
                }
                if (prev.isPdf) onPdfInvalidated(prev.resourceId)
            }
            if (entry.isPdf) {
                onPdfCommitted(entry.resourceId, finalFile)
            }
            enforceLruBudget()
            entry
        } catch (t: Throwable) {
            withContext(ioDispatcher) { runCatching { tmpFile.delete() } }
            throw t
        } finally {
            mutex.withLock {
                reservedBytesByAttempt.remove(reserveKey)
            }
        }
    }

    suspend fun revokeAccess(scope: CacheScopeKey, resourceId: String) {
        val protectedIds = protectedResourceIdsProvider()
        val key = entryKey(scope, resourceId)
        var shouldNotifyPdf = false
        mutex.withLock {
            revocationGenerations[key] = (revocationGenerations[key] ?: 0L) + 1L
            val entry = entries[key]
            if (entry == null) {
                shouldNotifyPdf = true
            } else {
                shouldNotifyPdf = entry.isPdf
                val isProtected = resourceId in protectedIds || (inFlightResourceRefCounts[resourceId] ?: 0) > 0
                if (isProtected) {
                    entries[key] = entry.copy(revoked = true)
                } else {
                    entries.remove(key)
                    val fileToDelete = resolveSafeCacheFile(entry.relativePath)
                    withContext(ioDispatcher) { runCatching { fileToDelete?.delete() } }
                }
                persistManifestOnIo()
            }
        }
        if (shouldNotifyPdf) {
            onPdfInvalidated(resourceId)
        }
    }

    suspend fun cleanupRevokedIfUnprotected() {
        val protectedIds = protectedResourceIdsProvider()
        val invalidatedPdfs = mutableListOf<String>()
        mutex.withLock {
            val toDelete = entries.entries.filter { (_, entry) ->
                entry.revoked &&
                    entry.resourceId !in protectedIds &&
                    (inFlightResourceRefCounts[entry.resourceId] ?: 0) == 0
            }
            if (toDelete.isEmpty()) return@withLock
            for ((k, entry) in toDelete) {
                entries.remove(k)
                val fileToDelete = resolveSafeCacheFile(entry.relativePath)
                withContext(ioDispatcher) { runCatching { fileToDelete?.delete() } }
                if (entry.isPdf) invalidatedPdfs.add(entry.resourceId)
            }
            persistManifestOnIo()
        }
        invalidatedPdfs.forEach(onPdfInvalidated)
    }

    suspend fun enforceLruBudget(): Int {
        val invalidatedPdfs = mutableListOf<String>()
        val evictedCount = mutex.withLock {
            val settings = settingsProvider()
            val avail = diskSpaceProvider.availableBytes()
            val currentTotal = entries.values.sumOf { it.actualBytes }
            val otherReserved = reservedBytesByAttempt.values.sum()
            val effectiveMax = CachePolicyEvaluator.effectiveMaxCacheBytes(
                tier = settings.maxCacheTier,
                availableDiskBytes = avail,
                currentCacheBytes = currentTotal,
                minHeadroomBytes = minFreeHeadroomBytes
            )
            val count = evictToFitLocked(
                requiredAdditionalBytes = otherReserved,
                effectiveMaxBytes = effectiveMax,
                otherReservedBytes = otherReserved,
                neededBytesForAttempt = 0L,
                invalidatedPdfsOut = invalidatedPdfs
            )
            if (count > 0) {
                persistManifestOnIo()
            }
            count
        }
        invalidatedPdfs.forEach(onPdfInvalidated)
        return evictedCount
    }

    private suspend fun evictToFitLocked(
        requiredAdditionalBytes: Long,
        effectiveMaxBytes: Long,
        otherReservedBytes: Long,
        neededBytesForAttempt: Long,
        invalidatedPdfsOut: MutableList<String>
    ): Int {
        val protectedIds = protectedResourceIdsProvider()
        var evictedCount = 0
        var totalBytes = entries.values.sumOf { it.actualBytes }
        var avail = diskSpaceProvider.availableBytes()
        val needsBudgetEviction = { (totalBytes + otherReservedBytes + neededBytesForAttempt) > effectiveMaxBytes }
        val needsHeadroomEviction = { requiredAdditionalBytes > 0L && (avail - requiredAdditionalBytes) < minFreeHeadroomBytes }

        if (!needsBudgetEviction() && !needsHeadroomEviction()) {
            return 0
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
            val fileToDelete = resolveSafeCacheFile(entry.relativePath)
            withContext(ioDispatcher) { runCatching { fileToDelete?.delete() } }
            totalBytes = max(0L, totalBytes - entry.actualBytes)
            avail += entry.actualBytes
            evictedCount++
            if (entry.isPdf) invalidatedPdfsOut.add(entry.resourceId)
        }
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
                    val fileToDelete = resolveSafeCacheFile(entry.relativePath)
                    withContext(ioDispatcher) { runCatching { fileToDelete?.delete() } }
                    deletedBytes += entry.actualBytes
                    deletedCount++
                    if (entry.isPdf) invalidatedPdfs.add(entry.resourceId)
                }
            }
            if (deletedCount > 0) {
                persistManifestOnIo()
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
        "${scope.relativeDirectory()}::${CacheScopeKey.sanitizeSegment(resourceId)}"

    private fun buildRelativePath(request: ResourceTransferRequest): String {
        val safeId = CacheScopeKey.sanitizeSegment(request.resourceId)
        val safeVer = CacheScopeKey.sanitizeSegment(request.versionToken)
        val ext = CacheScopeKey.sanitizeExtension(request.fileExtension)
        return "${request.scope.relativeDirectory()}/${request.category.dirName}/${safeId}_${safeVer}.$ext"
    }

    private fun resolveSafeCacheFile(relativePath: String): File? {
        if (relativePath.isBlank() || relativePath.startsWith("/") || relativePath.startsWith("\\")) return null
        val candidate = File(cacheRoot, relativePath).canonicalFile
        val rootPath = canonicalCacheRoot.path
        val candidatePath = candidate.path
        if (candidatePath == rootPath || !candidatePath.startsWith(rootPath + File.separator)) {
            return null
        }
        return candidate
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
        val referencedCanonicalPaths = hashSetOf<String>()
        if (manifestFile.exists() && manifestFile.isFile) {
            val raw = runCatching { manifestFile.readText() }.getOrNull()
            val root = raw?.let { JsonCodec.parseObjectOrNull(it) }
            val arr = root?.arrayOrNull("entries")
            if (arr == null) {
                // Manifest is corrupted; remove it and clean orphaned files below
                runCatching { manifestFile.delete() }
            } else {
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

                    val diskFile = resolveSafeCacheFile(relativePath)
                    if (diskFile == null) {
                        dirty = true
                        continue
                    }
                    if (revoked || !diskFile.exists() || !diskFile.isFile || diskFile.length() <= 0L) {
                        runCatching { diskFile.delete() }
                        dirty = true
                        continue
                    }
                    val scope = CacheScopeKey(accountId, institutionId, courseId)
                    referencedCanonicalPaths.add(diskFile.canonicalPath)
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
                    persistManifestSync()
                }
            }
        }
        cleanupOrphanedFiles(cacheRoot, referencedCanonicalPaths)
    }

    private fun cleanupOrphanedFiles(dir: File, referencedCanonicalPaths: Set<String>) {
        if (!dir.exists()) return
        val manifestCanonical = runCatching { manifestFile.canonicalPath }.getOrNull()
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                cleanupOrphanedFiles(child, referencedCanonicalPaths)
                if (child.listFiles()?.isEmpty() == true) {
                    runCatching { child.delete() }
                }
            } else {
                val path = runCatching { child.canonicalPath }.getOrNull() ?: return@forEach
                if (path != manifestCanonical && path !in referencedCanonicalPaths) {
                    runCatching { child.delete() }
                }
            }
        }
    }

    private suspend fun persistManifestOnIo() {
        withContext(ioDispatcher) {
            persistManifestSync()
        }
    }

    private fun persistManifestSync() {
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
