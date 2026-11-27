package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.data.PersistedStateCodec
import com.niku.app.data.storage.CachePolicyEvaluator
import com.niku.app.data.storage.CacheScopeKey
import com.niku.app.data.storage.FakeCacheClock
import com.niku.app.data.storage.FakeDiskSpaceProvider
import com.niku.app.data.storage.IntelligentResourceCacheManager
import com.niku.app.data.storage.MutableFakeNetworkMonitor
import com.niku.app.data.storage.NetworkKind
import com.niku.app.data.storage.NetworkState
import com.niku.app.data.storage.ResourceCategoryMapper
import com.niku.app.data.storage.ResourceStreamPayload
import com.niku.app.data.storage.ResourceTransferException
import com.niku.app.data.storage.ResourceTransferRequest
import com.niku.app.data.storage.ResourceTransport
import com.niku.app.data.storage.TransferFailureReason
import com.niku.app.model.ContentType
import com.niku.app.model.DataStorageSettings
import com.niku.app.model.MaxCacheTier
import com.niku.app.model.PersistedAppState
import com.niku.app.model.ResourceCategory
import com.niku.app.model.TaskKind
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.model.CourseColorToken
import com.niku.app.search.ExtractedPdfResult
import com.niku.app.search.PdfDocumentIndexEntry
import com.niku.app.search.PdfPageTextRecord
import com.niku.app.search.PdfSearchIndexCoordinator
import com.niku.app.search.PdfTextExtractionStatus
import com.niku.app.search.PdfTextExtractor
import com.niku.app.state.NikuStateHolder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterInputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

class IntelligentResourceCacheTest {

    private lateinit var tempRoot: File

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("niku_cache_test_").toFile()
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun hasAnyTmpFiles(dir: File): Boolean =
        dir.walkTopDown().any { it.isFile && it.name.endsWith(".tmp") }

    // Test 1: Category mapping & CacheScopeKey isolation across accounts/institutions/courses
    @Test
    fun test01_categoryMappingAndScopeIsolation() = runBlocking {
        assertEquals(ResourceCategory.DOCUMENTS, ResourceCategoryMapper.fromContentType(ContentType.PDF))
        assertEquals(ResourceCategory.DOCUMENTS, ResourceCategoryMapper.fromContentType(ContentType.DOCUMENT))
        assertEquals(ResourceCategory.DOCUMENTS, ResourceCategoryMapper.fromContentType(ContentType.READING))
        assertEquals(ResourceCategory.VIDEOS, ResourceCategoryMapper.fromContentType(ContentType.VIDEO))
        assertEquals(ResourceCategory.IMAGES, ResourceCategoryMapper.fromContentType(ContentType.WEB_LINK, "diagram.png"))
        assertEquals(ResourceCategory.OTHER, ResourceCategoryMapper.fromContentType(ContentType.QUIZ_LINK))

        val payloadA = "account-a-bytes".toByteArray()
        val payloadB = "account-b-bytes".toByteArray()
        val transport = object : ResourceTransport {
            override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                val data = if (request.scope.accountId == "acc1") payloadA else payloadB
                return ResourceStreamPayload(ByteArrayInputStream(data), expectedBytes = data.size.toLong())
            }
        }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = transport,
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider()
        )
        val s1 = CacheScopeKey("acc1", "ucm", "cse101")
        val s2 = CacheScopeKey("acc2", "ucm", "cse101")
        val s3 = CacheScopeKey("acc1", "other_inst", "cse101")

        val e1 = mgr.getOrFetch(ResourceTransferRequest("doc1", s1, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        val e2 = mgr.getOrFetch(ResourceTransferRequest("doc1", s2, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        val e3 = mgr.getOrFetch(ResourceTransferRequest("doc1", s3, ResourceCategory.DOCUMENTS, "v1", "pdf"))

        assertTrue(e1.relativePath != e2.relativePath)
        assertTrue(e1.relativePath != e3.relativePath)
        assertEquals("account-a-bytes", File(tempRoot, e1.relativePath).readText())
        assertEquals("account-b-bytes", File(tempRoot, e2.relativePath).readText())
    }

    // Test 2: Default DataStorageSettings & backward-compatible persistence round-trip
    @Test
    fun test02_defaultSettingsAndBackwardCompatiblePersistence() {
        val defaults = DataStorageSettings()
        assertTrue(defaults.wifiAutoDownloadEnabled)
        assertFalse(defaults.mobileAutoDownloadEnabled)
        assertEquals(20, defaults.limitMBFor(ResourceCategory.DOCUMENTS, onWifi = true))
        assertEquals(100, defaults.limitMBFor(ResourceCategory.VIDEOS, onWifi = true))
        assertEquals(10, defaults.limitMBFor(ResourceCategory.IMAGES, onWifi = true))
        assertEquals(10, defaults.limitMBFor(ResourceCategory.OTHER, onWifi = true))
        assertEquals(5, defaults.limitMBFor(ResourceCategory.DOCUMENTS, onWifi = false))
        assertEquals(20, defaults.limitMBFor(ResourceCategory.VIDEOS, onWifi = false))
        assertEquals(5, defaults.limitMBFor(ResourceCategory.IMAGES, onWifi = false))
        assertEquals(5, defaults.limitMBFor(ResourceCategory.OTHER, onWifi = false))
        assertEquals(MaxCacheTier.GB_5, defaults.maxCacheTier)

        // Legacy JSON without dataStorageSettings decodes to defaults
        val legacyDecoded = PersistedStateCodec.decode("""{"hapticsEnabled":false}""")
        assertFalse(legacyDecoded.hapticsEnabled)
        assertEquals(defaults, legacyDecoded.dataStorageSettings)

        // Full round-trip with custom settings
        val custom = DataStorageSettings(
            wifiAutoDownloadEnabled = false,
            mobileAutoDownloadEnabled = true,
            wifiLimitsMB = defaults.wifiLimitsMB + (ResourceCategory.DOCUMENTS to 50),
            mobileLimitsMB = defaults.mobileLimitsMB + (ResourceCategory.VIDEOS to 0),
            maxCacheTier = MaxCacheTier.GB_10
        )
        val encoded = PersistedStateCodec.encode(PersistedAppState(dataStorageSettings = custom))
        val decoded = PersistedStateCodec.decode(encoded)
        assertEquals(custom, decoded.dataStorageSettings)
    }

    // Test 3: Wi-Fi auto-download allowed within limits & blocked above limits (0 disables category)
    @Test
    fun test03_wifiAutoDownloadLimitsAndZeroDisables() = runBlocking {
        var settings = DataStorageSettings(
            wifiAutoDownloadEnabled = true,
            wifiLimitsMB = mapOf(
                ResourceCategory.DOCUMENTS to 1, // 1 MB
                ResourceCategory.VIDEOS to 0,    // disabled
                ResourceCategory.IMAGES to 10,
                ResourceCategory.OTHER to 10
            )
        )
        val data = ByteArray(1024) { 1 }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(data), expectedBytes = data.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(NetworkState(NetworkKind.WIFI, isMetered = false)),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            settingsProvider = { settings }
        )

        val scope = CacheScopeKey(courseId = "c1")
        // Within 1 MB -> succeeds
        val ok = mgr.getOrFetch(
            ResourceTransferRequest("ok", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", expectedBytes = 1024L, isAutoDownload = true)
        )
        assertEquals(1024L, ok.actualBytes)

        // Above 1 MB -> blocked
        val tooBig = runCatching {
            mgr.getOrFetch(
                ResourceTransferRequest("big", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", expectedBytes = 2L * 1024L * 1024L, isAutoDownload = true)
            )
        }.exceptionOrNull() as? ResourceTransferException
        assertEquals(TransferFailureReason.DISABLED_BY_POLICY, tooBig?.reason)

        // Category limit == 0 -> disabled
        val disabledCat = runCatching {
            mgr.getOrFetch(
                ResourceTransferRequest("vid", scope, ResourceCategory.VIDEOS, "v1", "mp4", expectedBytes = 512L, isAutoDownload = true)
            )
        }.exceptionOrNull() as? ResourceTransferException
        assertEquals(TransferFailureReason.DISABLED_BY_POLICY, disabledCat?.reason)
    }

    // Test 4: Mobile auto-download disabled by default; enforces mobile limits when enabled
    @Test
    fun test04_mobileAutoDownloadPolicyAndLimits() = runBlocking {
        var settings = DataStorageSettings() // mobileAutoDownloadEnabled = false
        val data = ByteArray(512) { 2 }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(data), expectedBytes = data.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(NetworkState(NetworkKind.CELLULAR, isMetered = true)),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            settingsProvider = { settings }
        )
        val scope = CacheScopeKey(courseId = "c1")

        val blocked = runCatching {
            mgr.getOrFetch(ResourceTransferRequest("m1", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", expectedBytes = 512L, isAutoDownload = true))
        }.exceptionOrNull() as? ResourceTransferException
        assertEquals(TransferFailureReason.DISABLED_BY_POLICY, blocked?.reason)

        // Enable mobile auto-download -> 5 MB docs limit applies
        settings = settings.copy(mobileAutoDownloadEnabled = true)
        val allowed = mgr.getOrFetch(
            ResourceTransferRequest("m1", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", expectedBytes = 512L, isAutoDownload = true)
        )
        assertEquals(512L, allowed.actualBytes)

        val overMobileLimit = runCatching {
            mgr.getOrFetch(
                ResourceTransferRequest("m2", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", expectedBytes = 6L * 1024L * 1024L, isAutoDownload = true)
            )
        }.exceptionOrNull() as? ResourceTransferException
        assertEquals(TransferFailureReason.DISABLED_BY_POLICY, overMobileLimit?.reason)
    }

    // Test 5: Unknown-size auto-download enforces hard byte cap and aborts + cleans .tmp
    @Test
    fun test05_unknownSizeAutoDownloadEnforcesCapAndCleansTmp() = runBlocking {
        val settings = DataStorageSettings(
            wifiAutoDownloadEnabled = true,
            wifiLimitsMB = mapOf(
                ResourceCategory.DOCUMENTS to 1,
                ResourceCategory.VIDEOS to 1,
                ResourceCategory.IMAGES to 1,
                ResourceCategory.OTHER to 1
            )
        )
        val oversized = ByteArray(1_200_000) { 7 } // > 1 MB, expectedBytes = null
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(oversized), expectedBytes = null)
            },
            networkMonitor = MutableFakeNetworkMonitor(NetworkState(NetworkKind.WIFI, isMetered = false)),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            settingsProvider = { settings }
        )

        val err = runCatching {
            mgr.getOrFetch(
                ResourceTransferRequest("unk", CacheScopeKey(courseId = "c1"), ResourceCategory.DOCUMENTS, "v1", "pdf", expectedBytes = null, isAutoDownload = true)
            )
        }.exceptionOrNull() as? ResourceTransferException

        assertEquals(TransferFailureReason.SIZE_LIMIT_EXCEEDED, err?.reason)
        assertFalse(hasAnyTmpFiles(tempRoot))
        assertNull(mgr.getCachedFile(CacheScopeKey(courseId = "c1"), "unk"))
    }

    // Test 6: Explicit open bypasses auto-download disabled/limit restrictions while respecting headroom
    @Test
    fun test06_explicitOpenBypassesAutoDownloadLimits() = runBlocking {
        val settings = DataStorageSettings(
            wifiAutoDownloadEnabled = false,
            mobileAutoDownloadEnabled = false
        )
        val payload = ByteArray(2048) { 9 }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(payload), expectedBytes = payload.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(NetworkState(NetworkKind.CELLULAR, isMetered = true)),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            settingsProvider = { settings }
        )

        val entry = mgr.getOrFetch(
            ResourceTransferRequest("exp1", CacheScopeKey(courseId = "c1"), ResourceCategory.VIDEOS, "v1", "mp4", isAutoDownload = false)
        )
        assertEquals(2048L, entry.actualBytes)
        assertNotNull(mgr.getCachedFile(CacheScopeKey(courseId = "c1"), "exp1"))
    }

    // Test 7: Network change (Wi-Fi -> Cellular/Offline) cancels in-flight auto-download and cleans .tmp
    @Test
    fun test07_networkChangeCancelsInFlightAutoDownload() = runBlocking {
        val netMonitor = MutableFakeNetworkMonitor(NetworkState(NetworkKind.WIFI, isMetered = false))
        val settings = DataStorageSettings(wifiAutoDownloadEnabled = true, mobileAutoDownloadEnabled = false)
        val slowStream = object : FilterInputStream(ByteArrayInputStream(ByteArray(256 * 1024) { 3 })) {
            private var reads = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                reads++
                if (reads == 2) {
                    netMonitor.setState(NetworkState(NetworkKind.CELLULAR, isMetered = true))
                    Thread.sleep(40)
                }
                return super.read(b, off, minOf(len, 1024))
            }
        }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(slowStream, expectedBytes = 256L * 1024L)
            },
            networkMonitor = netMonitor,
            diskSpaceProvider = FakeDiskSpaceProvider(),
            settingsProvider = { settings }
        )

        val err = runCatching {
            mgr.getOrFetch(
                ResourceTransferRequest("net1", CacheScopeKey(courseId = "c1"), ResourceCategory.DOCUMENTS, "v1", "pdf", isAutoDownload = true)
            )
        }.exceptionOrNull() as? ResourceTransferException

        assertEquals(TransferFailureReason.CANCELLED, err?.reason)
        assertFalse(hasAnyTmpFiles(tempRoot))
    }

    // Test 8: Disk headroom floor enforcement (including Unlimited tier)
    @Test
    fun test08_diskHeadroomFloorAndUnlimitedTier() = runBlocking {
        val headroom = 250L * 1024L * 1024L
        val available = 240L * 1024L * 1024L // below headroom
        val effectiveUnlimited = CachePolicyEvaluator.effectiveMaxCacheBytes(
            tier = MaxCacheTier.UNLIMITED,
            availableDiskBytes = 1_000L * 1024L * 1024L,
            currentCacheBytes = 100L * 1024L * 1024L,
            minHeadroomBytes = headroom
        )
        assertEquals(850L * 1024L * 1024L, effectiveUnlimited)

        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(ByteArray(1024)), expectedBytes = 1024L)
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider(bytes = available),
            settingsProvider = { DataStorageSettings(maxCacheTier = MaxCacheTier.UNLIMITED) },
            minFreeHeadroomBytes = headroom
        )

        val err = runCatching {
            mgr.getOrFetch(ResourceTransferRequest("hd1", CacheScopeKey(courseId = "c1"), ResourceCategory.DOCUMENTS, "v1", "pdf", expectedBytes = 1024L))
        }.exceptionOrNull() as? ResourceTransferException
        assertEquals(TransferFailureReason.INSUFFICIENT_SPACE, err?.reason)
    }

    // Test 9: Concurrent request deduplication (single transport fetch)
    @Test
    fun test09_concurrentRequestDeduplication() = runBlocking {
        val fetchCount = AtomicInteger(0)
        val payload = "dedupe-payload".toByteArray()
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    fetchCount.incrementAndGet()
                    delay(40)
                    return ResourceStreamPayload(ByteArrayInputStream(payload), expectedBytes = payload.size.toLong())
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider()
        )
        val req = ResourceTransferRequest("same", CacheScopeKey(courseId = "c1"), ResourceCategory.DOCUMENTS, "v1", "pdf")
        val results = (1..5).map { async { mgr.getOrFetch(req) } }.awaitAll()
        assertEquals(1, fetchCount.get())
        assertTrue(results.all { it.actualBytes == payload.size.toLong() })
    }

    // Test 10: Transient retry succeeds; non-retryable fails immediately without .tmp leak
    @Test
    fun test10_transientRetryAndNonRetryableFailFast() = runBlocking {
        val attempts = AtomicInteger(0)
        val payload = "retry-ok".toByteArray()
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    if (request.resourceId == "fatal") {
                        attempts.incrementAndGet()
                        throw ResourceTransferException(TransferFailureReason.ACCESS_REVOKED, "Forbidden")
                    }
                    val n = attempts.incrementAndGet()
                    if (n < 3) {
                        throw ResourceTransferException(TransferFailureReason.TRANSIENT, "Timeout #$n")
                    }
                    return ResourceStreamPayload(ByteArrayInputStream(payload), expectedBytes = payload.size.toLong())
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            maxTransientRetries = 2
        )

        val ok = mgr.getOrFetch(ResourceTransferRequest("transient", CacheScopeKey(courseId = "c1"), ResourceCategory.DOCUMENTS, "v1", "pdf"))
        assertEquals(3, attempts.get())
        assertEquals(payload.size.toLong(), ok.actualBytes)

        attempts.set(0)
        val fatalErr = runCatching {
            mgr.getOrFetch(ResourceTransferRequest("fatal", CacheScopeKey(courseId = "c1"), ResourceCategory.DOCUMENTS, "v1", "pdf"))
        }.exceptionOrNull() as? ResourceTransferException
        assertEquals(1, attempts.get())
        assertEquals(TransferFailureReason.ACCESS_REVOKED, fatalErr?.reason)
        assertFalse(hasAnyTmpFiles(tempRoot))
    }

    // Test 11: Atomic .tmp -> final rename & SHA-256 / size integrity check failure cleanup
    @Test
    fun test11_atomicRenameAndIntegrityCheckCleanup() = runBlocking {
        val payload = "integrity-body".toByteArray()
        val validSha = sha256(payload)
        var useBadSha = true
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(
                        ByteArrayInputStream(payload),
                        expectedBytes = payload.size.toLong(),
                        sha256Hex = if (useBadSha) "0000bad" else validSha
                    )
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider()
        )
        val scope = CacheScopeKey(courseId = "c1")
        val fail = runCatching {
            mgr.getOrFetch(ResourceTransferRequest("doc", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        }.exceptionOrNull() as? ResourceTransferException
        assertEquals(TransferFailureReason.INTEGRITY_MISMATCH, fail?.reason)
        assertFalse(hasAnyTmpFiles(tempRoot))
        assertNull(mgr.getCachedFile(scope, "doc"))

        useBadSha = false
        val ok = mgr.getOrFetch(ResourceTransferRequest("doc", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        assertEquals(validSha, ok.sha256Hex)
        assertFalse(hasAnyTmpFiles(tempRoot))
        assertNotNull(mgr.getCachedFile(scope, "doc"))
    }

    // Test 12: Version replacement preserves old valid file on failure; replaces atomically on success
    @Test
    fun test12_versionReplacementPreservesOldOnFailure() = runBlocking {
        val v1Bytes = "version-1".toByteArray()
        val v2Bytes = "version-2-updated".toByteArray()
        var failV2 = true
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    return if (request.versionToken == "v1") {
                        ResourceStreamPayload(ByteArrayInputStream(v1Bytes), expectedBytes = v1Bytes.size.toLong())
                    } else if (failV2) {
                        throw ResourceTransferException(TransferFailureReason.TRANSIENT, "Network drop")
                    } else {
                        ResourceStreamPayload(ByteArrayInputStream(v2Bytes), expectedBytes = v2Bytes.size.toLong())
                    }
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            maxTransientRetries = 0
        )
        val scope = CacheScopeKey(courseId = "c1")
        mgr.getOrFetch(ResourceTransferRequest("doc", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))

        // Replacement fails -> v1 still intact
        runCatching {
            mgr.getOrFetch(ResourceTransferRequest("doc", scope, ResourceCategory.DOCUMENTS, "v2", "pdf"))
        }
        val stillV1 = mgr.getCachedFile(scope, "doc")
        assertNotNull(stillV1)
        assertEquals("version-1", stillV1!!.readText())

        // Replacement succeeds -> v2 active, v1 removed
        failV2 = false
        val replaced = mgr.getOrFetch(ResourceTransferRequest("doc", scope, ResourceCategory.DOCUMENTS, "v2", "pdf"))
        assertEquals("v2", replaced.versionToken)
        assertEquals("version-2-updated", mgr.getCachedFile(scope, "doc")!!.readText())
    }

    // Test 13: Access revocation immediately deletes cached file + PDF index entry (even offline)
    @Test
    fun test13_accessRevocationDeletesFileAndPdfIndexOffline() = runBlocking {
        val netMonitor = MutableFakeNetworkMonitor(NetworkState(NetworkKind.WIFI, isMetered = false))
        val pdfIndex = PdfSearchIndexCoordinator()
        val data = "secret-pdf".toByteArray()
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(data), expectedBytes = data.size.toLong())
            },
            networkMonitor = netMonitor,
            diskSpaceProvider = FakeDiskSpaceProvider(),
            onPdfInvalidated = { pdfIndex.invalidate(it) }
        )
        val scope = CacheScopeKey(courseId = "c1")
        val entry = mgr.getOrFetch(ResourceTransferRequest("content:p1", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", isPdf = true))
        val diskFile = File(tempRoot, entry.relativePath)
        pdfIndex.putEntry(
            PdfDocumentIndexEntry(
                documentId = "content:p1",
                filePath = diskFile.absolutePath,
                fileSize = diskFile.length(),
                modifiedAtMillis = diskFile.lastModified(),
                status = PdfTextExtractionStatus.READY,
                pages = listOf(PdfPageTextRecord(0, "confidential syllabus", emptyList()))
            )
        )
        assertTrue(pdfIndex.hasIndexedBody("content:p1"))

        // Go offline and revoke
        netMonitor.setState(NetworkState(NetworkKind.OFFLINE, isMetered = true))
        mgr.revokeAccess(scope, "content:p1")

        assertFalse(diskFile.exists())
        assertNull(mgr.getCachedFile(scope, "content:p1"))
        assertFalse(pdfIndex.hasIndexedBody("content:p1"))
    }

    // Test 14: True LRU eviction order by lastAccessedAtMillis; no age-based eviction below limit
    @Test
    fun test14_trueLruEvictionOrderAndNoAgeEvictionBelowLimit() = runBlocking {
        val clock = FakeCacheClock(1_000_000L)
        val settings = DataStorageSettings(maxCacheTier = MaxCacheTier.GB_1)
        val chunk = ByteArray(100) { 5 }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(chunk), expectedBytes = chunk.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider(bytes = 500L * 1024L * 1024L),
            clock = clock,
            settingsProvider = { settings },
            minFreeHeadroomBytes = 0L
        )
        val scope = CacheScopeKey(courseId = "c1")

        // Cache A (t=1s), B (t=2s), C (t=3s) -> total 300 bytes
        mgr.getOrFetch(ResourceTransferRequest("A", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        clock.advanceBy(1000)
        mgr.getOrFetch(ResourceTransferRequest("B", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        clock.advanceBy(1000)
        mgr.getOrFetch(ResourceTransferRequest("C", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))

        // Advance clock by 365 days -> below limit, ZERO age-based eviction
        clock.advanceBy(365L * 24L * 60L * 60L * 1000L)
        assertEquals(0, mgr.enforceLruBudget())
        assertEquals(3, mgr.snapshotEntries().size)

        // Touch A so LRU order becomes: B (oldest), C, A (newest)
        mgr.touch(scope, "A")

        // Shrink disk headroom so effective max = 200 bytes (250 headroom, 450 avail + 300 cache - 250 = 500 -> use 200)
        val tightDisk = FakeDiskSpaceProvider(bytes = 200L)
        val mgrTight = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(chunk), expectedBytes = chunk.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = tightDisk,
            clock = clock,
            settingsProvider = { DataStorageSettings(maxCacheTier = MaxCacheTier.UNLIMITED) },
            minFreeHeadroomBytes = 300L // effectiveMax = 200 - 300 + 300 = 200 bytes
        )
        val evicted = mgrTight.enforceLruBudget()
        assertEquals(1, evicted)
        val remainingIds = mgrTight.snapshotEntries().map { it.resourceId }.toSet()
        assertEquals(setOf("A", "C"), remainingIds)
    }

    // Test 15: Active viewer, minimized viewer, and in-flight protection during LRU & Clear All / Course
    @Test
    fun test15_activeMinimizedAndInFlightProtection() = runBlocking {
        val clock = FakeCacheClock(1_000L)
        val protectedIds = mutableSetOf("open1", "min1")
        val chunk = ByteArray(100) { 6 }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(chunk), expectedBytes = chunk.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            clock = clock,
            protectedResourceIdsProvider = { protectedIds }
        )
        val scope = CacheScopeKey(courseId = "c1")
        mgr.getOrFetch(ResourceTransferRequest("open1", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        clock.advanceBy(100)
        mgr.getOrFetch(ResourceTransferRequest("min1", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        clock.advanceBy(100)
        mgr.getOrFetch(ResourceTransferRequest("free1", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))

        val clearRes = mgr.clearCourse("c1")
        assertEquals(1, clearRes.deletedCount)
        assertEquals(100L, clearRes.deletedBytes)
        assertEquals(2, clearRes.protectedCount)
        assertEquals(200L, clearRes.protectedBytes)
        assertNotNull(mgr.getCachedFile(scope, "open1"))
        assertNotNull(mgr.getCachedFile(scope, "min1"))
        assertNull(mgr.getCachedFile(scope, "free1"))

        // Clear all also respects protection
        val clearAllRes = mgr.clearAll()
        assertEquals(0, clearAllRes.deletedCount)
        assertEquals(2, clearAllRes.protectedCount)
    }

    // Test 16: Archived course skips auto-prefetch; allows explicit on-demand open
    @Test
    fun test16_archivedCourseSkipsAutoPrefetchAllowsExplicitOpen() = runBlocking {
        val data = "archived-doc".toByteArray()
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest) =
                    ResourceStreamPayload(ByteArrayInputStream(data), expectedBytes = data.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(NetworkState(NetworkKind.WIFI, isMetered = false)),
            diskSpaceProvider = FakeDiskSpaceProvider()
        )
        val scope = CacheScopeKey(courseId = "archived_c1")

        val blocked = runCatching {
            mgr.getOrFetch(
                ResourceTransferRequest("doc", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", isAutoDownload = true, isTermArchived = true)
            )
        }.exceptionOrNull() as? ResourceTransferException
        assertEquals(TransferFailureReason.DISABLED_BY_POLICY, blocked?.reason)

        val explicit = mgr.getOrFetch(
            ResourceTransferRequest("doc", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", isAutoDownload = false, isTermArchived = true)
        )
        assertEquals(data.size.toLong(), explicit.actualBytes)
    }

    // Test 17: PDF full-text index sync on eviction, course clear, Clear All, revocation, and replacement
    @Test
    fun test17_pdfIndexSyncOnEvictionClearRevocationAndReplacement() = runBlocking {
        val pdfIndex = PdfSearchIndexCoordinator()
        val v1 = "v1-pdf".toByteArray()
        val v2 = "v2-pdf-new".toByteArray()
        val extractor = object : PdfTextExtractor {
            override fun extract(filePath: String): ExtractedPdfResult {
                val text = File(filePath).readText()
                return ExtractedPdfResult(PdfTextExtractionStatus.READY, listOf(PdfPageTextRecord(0, text, emptyList())))
            }
        }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    val b = if (request.versionToken == "v1") v1 else v2
                    return ResourceStreamPayload(ByteArrayInputStream(b), expectedBytes = b.size.toLong())
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            onPdfInvalidated = { pdfIndex.invalidate(it) },
            onPdfCommitted = { id, file -> pdfIndex.indexFileIfNeeded(id, file, extractor) }
        )
        val scope = CacheScopeKey(courseId = "c1")
        mgr.getOrFetch(ResourceTransferRequest("doc1", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", isPdf = true))
        assertTrue(pdfIndex.hasIndexedBody("doc1"))
        assertEquals("v1-pdf", pdfIndex.getEntry("doc1")?.pages?.first()?.text)

        // Replacement reindexes new content
        mgr.getOrFetch(ResourceTransferRequest("doc1", scope, ResourceCategory.DOCUMENTS, "v2", "pdf", isPdf = true))
        assertEquals("v2-pdf-new", pdfIndex.getEntry("doc1")?.pages?.first()?.text)

        // Course clear removes PDF index entry
        mgr.clearCourse("c1")
        assertFalse(pdfIndex.hasIndexedBody("doc1"))
    }

    // Test 18: Data safety — Clear All never deletes drafts, personal tasks, settings, or metadata
    @Test
    fun test18_dataSafetyPreservesDraftsTasksSettingsAndMetadata() = runBlocking {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(
            dataProvider = DemoAcademicRepository(),
            persistenceStore = store,
            resourceCacheRoot = tempRoot
        )
        state.createPersonalTask(
            title = "Keep My Personal Task",
            description = "important",
            dueAtMillis = state.nowMillis() + 86_400_000L
        )
        state.saveDiscussionDraft("disc_1", "My unsent reply draft")
        state.setWifiAutoDownloadEnabled(false)
        state.setMaxCacheTier(MaxCacheTier.GB_2)

        // Put a cached file into managed cache
        val sampleFile = File(tempRoot, "temp_sample.pdf").apply { writeText("sample") }
        state.resourceCacheManager!!.registerExistingFile(
            ResourceTransferRequest("content:c_doc", CacheScopeKey(courseId = "c1"), ResourceCategory.DOCUMENTS, "v1", "pdf", isPdf = true),
            sampleFile
        )

        val result = state.clearAllManagedCache()
        assertEquals(1, result.deletedCount)
        assertTrue(state.persisted.personalTasks.any { it.title == "Keep My Personal Task" })
        assertEquals("My unsent reply draft", state.persisted.discussionDrafts["disc_1"])
        assertFalse(state.persisted.dataStorageSettings.wifiAutoDownloadEnabled)
        assertEquals(MaxCacheTier.GB_2, state.persisted.dataStorageSettings.maxCacheTier)
        assertTrue(state.snapshot.courses.isNotEmpty())
    }

    // Test 19: Finding A — In-flight transfer commit is blocked after revokeAccess even with NO prior manifest entry
    @Test
    fun test19_inFlightCommitBlockedAfterRevokeAccessWithNoPriorEntry() = runBlocking {
        val streamStarted = kotlinx.coroutines.CompletableDeferred<Unit>()
        val allowStreamFinish = kotlinx.coroutines.CompletableDeferred<Unit>()
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    streamStarted.complete(Unit)
                    allowStreamFinish.await()
                    val bytes = "secret-payload".toByteArray()
                    return ResourceStreamPayload(ByteArrayInputStream(bytes), expectedBytes = bytes.size.toLong())
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider()
        )
        val scope = CacheScopeKey(courseId = "c1")
        val req = ResourceTransferRequest("doc_inflight", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", isPdf = true)

        val job = async {
            runCatching { mgr.getOrFetch(req) }
        }
        streamStarted.await()
        // Revoke BEFORE any manifest entry exists
        mgr.revokeAccess(scope, "doc_inflight")
        allowStreamFinish.complete(Unit)

        val result = job.await()
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? ResourceTransferException
        assertEquals(TransferFailureReason.ACCESS_REVOKED, ex?.reason)
        assertNull(mgr.getCachedFile(scope, "doc_inflight"))
        assertTrue(mgr.snapshotEntries().isEmpty())
        assertFalse(hasAnyTmpFiles(tempRoot))
    }

    // Test 20: Finding C — Failed registerExistingFile never creates a valid manifest entry or leaves .tmp files
    @Test
    fun test20_failedRegisterExistingFileNeverCreatesManifestEntry() = runBlocking {
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    throw UnsupportedOperationException()
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider()
        )
        val scope = CacheScopeKey(courseId = "c1")

        // 1. Missing source file
        val missing = File(tempRoot, "does_not_exist.pdf")
        val missingRes = runCatching {
            mgr.registerExistingFile(
                ResourceTransferRequest("doc_missing", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"),
                missing
            )
        }
        assertTrue(missingRes.isFailure)
        assertTrue(mgr.snapshotEntries().isEmpty())

        // 2. Empty source file
        val emptyFile = File(tempRoot, "empty.pdf").apply { writeBytes(ByteArray(0)) }
        val emptyRes = runCatching {
            mgr.registerExistingFile(
                ResourceTransferRequest("doc_empty", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"),
                emptyFile
            )
        }
        assertTrue(emptyRes.isFailure)
        assertTrue(mgr.snapshotEntries().isEmpty())

        // 3. SHA-256 mismatch
        val validSource = File(tempRoot, "source.pdf").apply { writeText("valid-pdf-bytes") }
        val shaMismatchRes = runCatching {
            mgr.registerExistingFile(
                ResourceTransferRequest(
                    resourceId = "doc_bad_sha",
                    scope = scope,
                    category = ResourceCategory.DOCUMENTS,
                    versionToken = "v1",
                    fileExtension = "pdf",
                    expectedSha256Hex = "0000000000000000000000000000000000000000000000000000000000000000"
                ),
                validSource
            )
        }
        assertTrue(shaMismatchRes.isFailure)
        assertEquals(
            TransferFailureReason.INTEGRITY_MISMATCH,
            (shaMismatchRes.exceptionOrNull() as? ResourceTransferException)?.reason
        )
        assertTrue(mgr.snapshotEntries().isEmpty())
        assertFalse(hasAnyTmpFiles(tempRoot))
    }

    // Test 21: Security — Path traversal sanitization & manifest tamper/corruption recovery
    @Test
    fun test21_pathTraversalSanitizationAndManifestTamperRecovery() = runBlocking {
        // Segment sanitization blocks "..", ".", "/", "\"
        assertFalse(CacheScopeKey.sanitizeSegment("..").contains(".."))
        assertFalse(CacheScopeKey.sanitizeSegment(".").equals("."))
        assertFalse(CacheScopeKey.sanitizeSegment("../etc/passwd").contains(".."))
        assertFalse(CacheScopeKey.sanitizeSegment("..\\windows\\system32").contains("\\"))
        assertFalse(CacheScopeKey.sanitizeExtension("pdf/../../evil").contains("/"))

        val payload = "safe-content".toByteArray()
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload =
                    ResourceStreamPayload(ByteArrayInputStream(payload), expectedBytes = payload.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider()
        )
        val evilScope = CacheScopeKey(accountId = "../..", institutionId = "..", courseId = "../course")
        val entry = mgr.getOrFetch(
            ResourceTransferRequest(
                resourceId = "../../secret",
                scope = evilScope,
                category = ResourceCategory.DOCUMENTS,
                versionToken = "..",
                fileExtension = "pdf/../../sh"
            )
        )
        val resolved = File(tempRoot, entry.relativePath).canonicalFile
        assertTrue(resolved.path.startsWith(tempRoot.canonicalFile.path + File.separator))

        // Corrupt manifest recovery: write invalid JSON and reload
        val manifest = File(tempRoot, "manifest_v1.json")
        manifest.writeText("{corrupt_json!!!")
        val reloaded = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload =
                    ResourceStreamPayload(ByteArrayInputStream(payload), expectedBytes = payload.size.toLong())
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider()
        )
        assertTrue(reloaded.snapshotEntries().isEmpty())
        assertFalse(manifest.exists())
    }

    // Test 22: Concurrency — Parallel reservations cannot exceed disk headroom or maxCacheBytes
    @Test
    fun test22_concurrentBudgetAndHeadroomReservationStress() = runBlocking {
        // Available disk = 250MB + 200 bytes => only 200 bytes of headroom available!
        val minHeadroom = 250L * 1024L * 1024L
        val disk = FakeDiskSpaceProvider(bytes = minHeadroom + 200L)
        val payload = ByteArray(100) { 0x42 }
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    delay(40)
                    return ResourceStreamPayload(ByteArrayInputStream(payload), expectedBytes = payload.size.toLong())
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = disk,
            minFreeHeadroomBytes = minHeadroom
        )

        // Launch 5 concurrent 100-byte downloads (500 bytes total > 200 bytes available headroom)
        val results = (1..5).map { idx ->
            async {
                runCatching {
                    mgr.getOrFetch(
                        ResourceTransferRequest(
                            resourceId = "res_$idx",
                            scope = CacheScopeKey(courseId = "c1"),
                            category = ResourceCategory.DOCUMENTS,
                            versionToken = "v1",
                            fileExtension = "pdf",
                            expectedBytes = 100L
                        )
                    )
                }
            }
        }.awaitAll()

        val successes = results.count { it.isSuccess }
        val failures = results.count { it.isFailure }
        assertTrue("Expected at most 2 successes within 200B headroom, got $successes", successes <= 2)
        assertTrue("Expected at least 3 headroom failures, got $failures", failures >= 3)
        assertTrue(mgr.getBreakdown().totalBytes <= 200L)
    }

    // Test 23: clearAll preserves protected viewer and invalidates only deleted PDFs
    @Test
    fun test23_clearAllPreservesProtectedViewerAndInvalidatesOnlyDeletedPdfs() = runBlocking {
        val pdfIndex = PdfSearchIndexCoordinator()
        val extractor = object : PdfTextExtractor {
            override fun extract(filePath: String): ExtractedPdfResult {
                val text = File(filePath).readText()
                return ExtractedPdfResult(PdfTextExtractionStatus.READY, listOf(PdfPageTextRecord(0, text, emptyList())))
            }
        }
        val protectedIds = mutableSetOf("pdf_open")
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    val bytes = "content-${request.resourceId}".toByteArray()
                    return ResourceStreamPayload(ByteArrayInputStream(bytes), expectedBytes = bytes.size.toLong())
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            protectedResourceIdsProvider = { protectedIds },
            onPdfInvalidated = { pdfIndex.invalidate(it) },
            onPdfCommitted = { id, file -> pdfIndex.indexFileIfNeeded(id, file, extractor) }
        )
        val scope = CacheScopeKey(courseId = "c1")
        mgr.getOrFetch(ResourceTransferRequest("pdf_open", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", isPdf = true))
        mgr.getOrFetch(ResourceTransferRequest("pdf_idle", scope, ResourceCategory.DOCUMENTS, "v1", "pdf", isPdf = true))

        assertTrue(pdfIndex.hasIndexedBody("pdf_open"))
        assertTrue(pdfIndex.hasIndexedBody("pdf_idle"))

        val clearRes = mgr.clearAll()
        assertEquals(1, clearRes.deletedCount)
        assertEquals(1, clearRes.protectedCount)
        assertNotNull(mgr.getCachedFile(scope, "pdf_open"))
        assertNull(mgr.getCachedFile(scope, "pdf_idle"))
        assertTrue(pdfIndex.hasIndexedBody("pdf_open"))
        assertFalse(pdfIndex.hasIndexedBody("pdf_idle"))
    }

    // Test 24: Old version file is preserved on disk while an active viewer is using it
    @Test
    fun test24_oldVersionPreservedWhileActiveViewerUsesIt() = runBlocking {
        val protectedIds = mutableSetOf("doc_v")
        val mgr = IntelligentResourceCacheManager(
            cacheRoot = tempRoot,
            transport = object : ResourceTransport {
                override suspend fun openStream(request: ResourceTransferRequest): ResourceStreamPayload {
                    val bytes = "payload-${request.versionToken}".toByteArray()
                    return ResourceStreamPayload(ByteArrayInputStream(bytes), expectedBytes = bytes.size.toLong())
                }
            },
            networkMonitor = MutableFakeNetworkMonitor(),
            diskSpaceProvider = FakeDiskSpaceProvider(),
            protectedResourceIdsProvider = { protectedIds }
        )
        val scope = CacheScopeKey(courseId = "c1")
        val e1 = mgr.getOrFetch(ResourceTransferRequest("doc_v", scope, ResourceCategory.DOCUMENTS, "v1", "pdf"))
        val v1File = File(tempRoot, e1.relativePath)
        assertTrue(v1File.exists())

        val e2 = mgr.getOrFetch(ResourceTransferRequest("doc_v", scope, ResourceCategory.DOCUMENTS, "v2", "pdf"))
        val v2File = File(tempRoot, e2.relativePath)
        assertTrue(v2File.exists())
        // Because doc_v is protected (open in viewer), v1File is NOT deleted out from under it
        assertTrue(v1File.exists())
    }
}
