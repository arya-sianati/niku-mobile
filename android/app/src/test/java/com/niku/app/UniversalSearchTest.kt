package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.search.DeadlineIntent
import com.niku.app.search.DeepLinkValidationResult
import com.niku.app.search.DeviceSearchBackend
import com.niku.app.search.DeviceSearchSyncCoordinator
import com.niku.app.search.ExtractedPdfResult
import com.niku.app.search.NaturalLanguageParser
import com.niku.app.search.NikuSearchEngine
import com.niku.app.search.PdfDocumentIndexEntry
import com.niku.app.search.PdfPageTextRecord
import com.niku.app.search.PdfSearchIndexCoordinator
import com.niku.app.search.PdfTextExtractionStatus
import com.niku.app.search.PdfTextExtractor
import com.niku.app.search.PdfWordBox
import com.niku.app.search.SearchCategory
import com.niku.app.search.SearchCompletionFilter
import com.niku.app.search.SearchDeepLinkValidator
import com.niku.app.search.SearchEntityKind
import com.niku.app.search.SearchNormalizer
import com.niku.app.search.SearchOrigin
import com.niku.app.search.SearchRouteTarget
import com.niku.app.search.SearchSettingsDestination
import com.niku.app.search.SearchTermFilter
import com.niku.app.search.ShortcutBackend
import com.niku.app.search.SpotlightAllowlistRecord
import com.niku.app.search.StatusIntent
import com.niku.app.search.TokenMatchResult
import com.niku.app.search.TypoTolerance
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.util.DateMath
import com.niku.app.util.FixedClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger

class UniversalSearchTest {

    private val chicagoTz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val fixedClock = FixedClock(1_792_080_000_000L) // deterministic anchor

    private fun newHolder(store: InMemoryPersistenceStore = InMemoryPersistenceStore()): NikuStateHolder {
        return NikuStateHolder(
            dataProvider = DemoAcademicRepository(),
            persistenceStore = store,
            clock = fixedClock,
            timeZone = chicagoTz
        )
    }

    @Test
    fun normalizationFoldsDiacriticsAndExpandsCourseCodesBidirectionally() {
        assertEquals("resume cafe naive", SearchNormalizer.normalizeText("Résumé Café Naïve"))
        assertEquals("cs 4120 nav lab", SearchNormalizer.normalizeText("CS-4120_Nav/Lab"))

        val attachedTokens = SearchNormalizer.tokenize("cs4120 syllabus", expandForIndex = true)
        assertTrue(attachedTokens.contains("cs4120"))
        assertTrue(attachedTokens.contains("cs"))
        assertTrue(attachedTokens.contains("4120"))

        val spacedTokens = SearchNormalizer.tokenize("CS 4120 Syllabus", expandForIndex = true)
        assertTrue(spacedTokens.contains("cs4120"))
        assertTrue(spacedTokens.contains("cs"))
        assertTrue(spacedTokens.contains("4120"))
    }

    @Test
    fun typoToleranceRespectsStrictLengthBounds() {
        // <= 3 chars: strictly 0 edits (exact or >= 2-char prefix only; "cs" never fuzzy-matches "is")
        assertEquals(TokenMatchResult.None, TypoTolerance.matchToken("cs", "is"))
        assertEquals(TokenMatchResult.None, TypoTolerance.matchToken("cat", "bat"))
        assertEquals(TokenMatchResult.Prefix, TypoTolerance.matchToken("cs", "cs4120"))

        // 4..6 chars: max 1 edit
        assertTrue(TypoTolerance.matchToken("quz", "quiz") == TokenMatchResult.None)
        val len4Match = TypoTolerance.matchToken("quzi", "quiz")
        assertTrue(len4Match is TokenMatchResult.Typo && len4Match.edits == 1)
        assertEquals(TokenMatchResult.None, TypoTolerance.matchToken("qzxi", "quiz"))

        // >= 7 chars: max 2 edits with opening match/transposition rule
        val len8Match = TypoTolerance.matchToken("syllbus", "syllabus")
        assertTrue(len8Match is TokenMatchResult.Typo && len8Match.edits <= 2)
        val openingTransposition = TypoTolerance.matchToken("ysllabus", "syllabus")
        assertTrue(openingTransposition is TokenMatchResult.Typo && openingTransposition.edits == 1)
        assertEquals(TokenMatchResult.None, TypoTolerance.matchToken("xpllabus", "syllabus"))
    }

    @Test
    fun naturalLanguageParserStripsModifiersAndResolvesLocalTimezoneDeadlines() {
        val parsed = NaturalLanguageParser.parse("unfinished cs 4120 assignments due this week")
        assertEquals(StatusIntent.UNFINISHED, parsed.statusIntent)
        assertEquals(DeadlineIntent.THIS_WEEK, parsed.deadlineIntent)
        assertEquals(listOf("cs", "4120", "assignments"), parsed.remainingTokens)

        val today = DateMath.dayKeyFor(fixedClock.nowMillis(), chicagoTz)
        val tomorrowMillis = DateMath.atTimeMillis(DateMath.addDays(today, 1, chicagoTz), 23, 59, timeZone = chicagoTz)
        val yesterdayMillis = DateMath.atTimeMillis(DateMath.addDays(today, -1, chicagoTz), 12, 0, timeZone = chicagoTz)

        assertTrue(
            NaturalLanguageParser.matchesDeadline(
                DeadlineIntent.TOMORROW, tomorrowMillis, false, fixedClock.nowMillis(), chicagoTz
            )
        )
        assertFalse(
            NaturalLanguageParser.matchesDeadline(
                DeadlineIntent.TOMORROW, yesterdayMillis, false, fixedClock.nowMillis(), chicagoTz
            )
        )
        assertTrue(
            NaturalLanguageParser.matchesDeadline(
                DeadlineIntent.OVERDUE, yesterdayMillis, false, fixedClock.nowMillis(), chicagoTz
            )
        )
        assertFalse(
            NaturalLanguageParser.matchesDeadline(
                DeadlineIntent.OVERDUE, yesterdayMillis, true, fixedClock.nowMillis(), chicagoTz
            )
        )
    }

    @Test
    fun discussionPenaltyAppliesUnderAllAndLiftsUnderDiscussionsOrKeyword() {
        val holder = newHolder()
        val snapshot = holder.snapshot

        // Thread thr-4120-3 in unlocked topic top-4120-2 has "adaptive" / "Compose Navigation"
        val resultsAll = NikuSearchEngine.search(
            snapshot = snapshot,
            persisted = holder.persisted,
            pdfIndexCoordinator = holder.pdfSearchIndexCoordinator,
            query = "Compose",
            category = SearchCategory.ALL,
            selectedCourseIds = snapshot.courses.map { it.id }.toSet(),
            coursesInitialized = true,
            termFilter = SearchTermFilter.ALL,
            completionFilter = SearchCompletionFilter.ALL,
            referenceMillis = holder.nowMillis(),
            timeZone = holder.timeZone
        )
        val resultsDiscussions = NikuSearchEngine.search(
            snapshot = snapshot,
            persisted = holder.persisted,
            pdfIndexCoordinator = holder.pdfSearchIndexCoordinator,
            query = "Compose",
            category = SearchCategory.DISCUSSIONS,
            selectedCourseIds = snapshot.courses.map { it.id }.toSet(),
            coursesInitialized = true,
            termFilter = SearchTermFilter.ALL,
            completionFilter = SearchCompletionFilter.ALL,
            referenceMillis = holder.nowMillis(),
            timeZone = holder.timeZone
        )
        val resultsKeyword = NikuSearchEngine.search(
            snapshot = snapshot,
            persisted = holder.persisted,
            pdfIndexCoordinator = holder.pdfSearchIndexCoordinator,
            query = "Compose thread",
            category = SearchCategory.ALL,
            selectedCourseIds = snapshot.courses.map { it.id }.toSet(),
            coursesInitialized = true,
            termFilter = SearchTermFilter.ALL,
            completionFilter = SearchCompletionFilter.ALL,
            referenceMillis = holder.nowMillis(),
            timeZone = holder.timeZone
        )

        val threadInAll = resultsAll.firstOrNull { it.entityKind == SearchEntityKind.DISCUSSION_THREAD }
        val threadInDiscussions = resultsDiscussions.firstOrNull { it.entityKind == SearchEntityKind.DISCUSSION_THREAD }
        assertNotNull(threadInAll)
        assertNotNull(threadInDiscussions)
        assertTrue(threadInDiscussions!!.score > threadInAll!!.score + 30.0)
        assertTrue(resultsKeyword.any { it.entityKind == SearchEntityKind.DISCUSSION_THREAD })
    }

    @Test
    fun emptyCourseSelectionReturnsZeroCourseResultsWithoutFallback() {
        val holder = newHolder()
        holder.openSearch(SearchOrigin.HOME)
        holder.updateSearchQuery("CS 4120")
        assertTrue(holder.searchSession.results.any { it.courseId == "cs-4120" })

        holder.clearAllSearchCourses()
        assertTrue(holder.searchSession.zeroCoursesSelected)
        assertTrue(holder.searchSession.results.none { it.courseId != null })

        holder.selectAllSearchCourses()
        assertFalse(holder.searchSession.zeroCoursesSelected)
        assertTrue(holder.searchSession.results.any { it.courseId == "cs-4120" })
    }

    @Test
    fun mustPostFirstGateHidesClassmatePostsUntilStudentPostsAndUnlocksDynamically() {
        val holder = newHolder()
        holder.openSearch(SearchOrigin.COURSES)

        // Topic top-4120-1 has mustPostFirst = true and classmate thread thr-4120-1 ("Atomic JSON vs Room")
        holder.updateSearchQuery("Atomic JSON vs Room")
        assertTrue(
            "Gated classmate thread must never appear before student posts",
            holder.searchSession.results.none { it.canonicalId == "thr-4120-1" }
        )

        // Validate direct URI to gated thread returns Restricted with topic fallback
        val gatedUri = SearchDeepLinkValidator.buildUri(SearchEntityKind.DISCUSSION_THREAD, "thr-4120-1")
        val gatedCheck = SearchDeepLinkValidator.validateUri(gatedUri, holder.snapshot, holder.persisted)
        assertTrue(gatedCheck is DeepLinkValidationResult.Restricted)

        // Student posts a thread -> topic unlocks dynamically
        holder.createDiscussionThread(
            topicId = "top-4120-1",
            courseId = "cs-4120",
            title = "My State Analysis",
            body = "Testing dynamic post-first unlock."
        )

        assertTrue(
            "Classmate thread should appear immediately after student posts",
            holder.searchSession.results.any { it.canonicalId == "thr-4120-1" }
        )
        val unlockedCheck = SearchDeepLinkValidator.validateUri(gatedUri, holder.snapshot, holder.persisted)
        assertTrue(unlockedCheck is DeepLinkValidationResult.Valid)
    }

    @Test
    fun restrictedClassStatsAndLockdownExamBodiesAreExcludedFromSearchAndSpotlight() {
        val holder = newHolder()
        val spotlight = NikuSearchEngine.buildSpotlightAllowlist(holder.snapshot)

        // Check math-3010 has classStatsPermitted == false -> restriction copy / stats not indexed
        val mathCourse = holder.courseById("math-3010")!!
        assertFalse(mathCourse.classStatsPermitted)
        val statsQuery = NikuSearchEngine.search(
            snapshot = holder.snapshot,
            persisted = holder.persisted,
            pdfIndexCoordinator = holder.pdfSearchIndexCoordinator,
            query = "restricted not reported",
            category = SearchCategory.ALL,
            selectedCourseIds = holder.snapshot.courses.map { it.id }.toSet(),
            coursesInitialized = true,
            termFilter = SearchTermFilter.ALL,
            completionFilter = SearchCompletionFilter.ALL,
            referenceMillis = holder.nowMillis(),
            timeZone = holder.timeZone
        )
        assertTrue(statsQuery.none { it.courseId == "math-3010" })

        // Spotlight allowlist contains ZERO grades, replies, announcements, personal tasks, OR LockDown exams!
        assertTrue(spotlight.none {
            it.entityKind == SearchEntityKind.GRADE_ITEM ||
                it.entityKind == SearchEntityKind.DISCUSSION_THREAD ||
                it.entityKind == SearchEntityKind.DISCUSSION_POST ||
                it.entityKind == SearchEntityKind.ANNOUNCEMENT ||
                it.entityKind == SearchEntityKind.PERSONAL_TASK ||
                it.uniqueId == "activity:task-math3010-exam2"
        })
        assertTrue(spotlight.any { it.entityKind == SearchEntityKind.COURSE && it.uniqueId == "course:cs-4120" })
    }

    @Test
    fun pdfIndexCountsTotalOccurrencesAcrossAllPagesAndPurgesOnClearCache() {
        val holder = newHolder()
        val tempDir = Files.createTempDirectory("niku_pdf_test").toFile()
        try {
            val pdfFile = File(tempDir, "slides.pdf").apply { writeText("stub-pdf-bytes") }
            val extractor = object : PdfTextExtractor {
                override fun extract(filePath: String): ExtractedPdfResult {
                    return ExtractedPdfResult(
                        status = PdfTextExtractionStatus.READY,
                        pages = listOf(
                            PdfPageTextRecord(
                                pageIndex = 0,
                                text = "Compose navigation overview",
                                wordBoxes = listOf(PdfWordBox(0, 7, 0.1f, 0.1f, 0.3f, 0.14f))
                            ),
                            PdfPageTextRecord(
                                pageIndex = 1,
                                text = "Compose UDF and Compose state management and Compose recomposition",
                                wordBoxes = listOf(PdfWordBox(0, 7, 0.1f, 0.2f, 0.3f, 0.24f))
                            )
                        )
                    )
                }
            }

            holder.onPdfFileCached("content:item-cs4120-slides", pdfFile, extractor)
            holder.openSearch(SearchOrigin.HOME)
            holder.updateSearchQuery("recomposition")

            val pdfHit = holder.searchSession.results.firstOrNull {
                it.canonicalId == "content:item-cs4120-slides" && it.entityKind == SearchEntityKind.PDF_DOCUMENT
            }
            assertNotNull(pdfHit)
            assertEquals(1, pdfHit!!.pdfPageIndex) // 0-based page index 1 ("Page 2")
            assertEquals(1, pdfHit.pdfOccurrenceCount)
            assertTrue(pdfHit.subtitle.contains("Page 2"))

            // Multi-occurrence query across multiple pages counts ALL occurrences across ALL pages
            holder.updateSearchQuery("compose")
            val multiPageHit = holder.searchSession.results.firstOrNull {
                it.canonicalId == "content:item-cs4120-slides"
            }
            assertNotNull(multiPageHit)
            assertEquals(4, multiPageHit!!.pdfOccurrenceCount) // 1 on page 0 + 3 on page 1 = 4 total occurrences!
            assertEquals(1, multiPageHit.pdfPageIndex) // page index 1 has more occurrences (3 vs 1)

            // Deleting file on disk invalidates body index
            pdfFile.delete()
            holder.pdfSearchIndexCoordinator.syncWithDiskFiles(emptyMap(), extractor)
            holder.updateSearchQuery("recomposition")
            assertNull(holder.pdfSearchIndexCoordinator.getEntry("content:item-cs4120-slides"))

            // Exact token match vs typo-singular across pages: search card totalOccurrences MUST ALWAYS equal viewer match count!
            val eigenFile = File(tempDir, "eigen.pdf").apply { writeText("eigen") }
            val eigenPages = listOf(
                PdfPageTextRecord(
                    pageIndex = 0,
                    text = "Find all eigenvalues of matrix A.\nWorked problems on eigenvalues and SVD.",
                    wordBoxes = listOf(
                        PdfWordBox(9, 20, 0.22f, 0.15f, 0.35f, 0.17f),
                        PdfWordBox(53, 64, 0.38f, 0.22f, 0.51f, 0.24f)
                    )
                ),
                PdfPageTextRecord(
                    pageIndex = 1,
                    text = "For every eigenvalue, symmetric matrices have real eigenvalues.",
                    wordBoxes = listOf(
                        PdfWordBox(10, 20, 0.20f, 0.15f, 0.32f, 0.17f),
                        PdfWordBox(51, 62, 0.62f, 0.15f, 0.75f, 0.17f)
                    )
                )
            )
            holder.onPdfFileCached("content:item-math3010-review", eigenFile, object : PdfTextExtractor {
                override fun extract(filePath: String) = ExtractedPdfResult(PdfTextExtractionStatus.READY, eigenPages)
            })
            holder.updateSearchQuery("eigenvalues")
            val eigenResult = holder.searchSession.results.first { it.canonicalId == "content:item-math3010-review" }
            val viewerMatches = PdfSearchIndexCoordinator.findVisualMatches(eigenPages, "eigenvalues")
            assertEquals(3, viewerMatches.size)
            assertEquals(viewerMatches.size, eigenResult.pdfOccurrenceCount)
            assertEquals(0, eigenResult.pdfPageIndex) // Page 1 has 2 exact matches vs Page 2's 1 exact match

            // Re-index then trigger Settings -> Clear Cache -> immediately purges PDF body entries while retaining metadata
            pdfFile.writeText("stub-pdf-bytes-v2")
            holder.onPdfFileCached("content:item-cs4120-slides", pdfFile, extractor)
            assertTrue(holder.pdfSearchIndexCoordinator.hasIndexedBody("content:item-cs4120-slides"))

            holder.clearCachedState()
            assertFalse(holder.pdfSearchIndexCoordinator.hasIndexedBody("content:item-cs4120-slides"))
            holder.updateSearchQuery("recomposition")
            assertTrue(holder.searchSession.results.none { it.canonicalId == "content:item-cs4120-slides" })

            // Title metadata stays searchable even when PDF cache is cleared!
            holder.updateSearchQuery("Week 9 Slides")
            assertTrue(holder.searchSession.results.any { it.canonicalId == "content:item-cs4120-slides" })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun encryptedAndNoTextPdfsAreDetectedHonestlyAndVisualCoordinatesMatch() {
        val tempDir = Files.createTempDirectory("niku_pdf_enc").toFile()
        try {
            val coord = PdfSearchIndexCoordinator()
            val encFile = File(tempDir, "encrypted.pdf").apply { writeText("enc") }
            val blankFile = File(tempDir, "scan.pdf").apply { writeText("scan") }

            coord.indexFileIfNeeded("doc:enc", encFile, object : PdfTextExtractor {
                override fun extract(filePath: String) = ExtractedPdfResult(PdfTextExtractionStatus.ENCRYPTED, emptyList())
            })
            coord.indexFileIfNeeded("doc:scan", blankFile, object : PdfTextExtractor {
                override fun extract(filePath: String) = ExtractedPdfResult(PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT, emptyList())
            })

            assertEquals(PdfTextExtractionStatus.ENCRYPTED, coord.getEntry("doc:enc")?.status)
            assertEquals(PdfTextExtractionStatus.NO_EXTRACTABLE_TEXT, coord.getEntry("doc:scan")?.status)
            assertFalse(coord.hasIndexedBody("doc:enc"))
            assertFalse(coord.hasIndexedBody("doc:scan"))

            val visual = PdfSearchIndexCoordinator.findVisualMatches(
                pages = listOf(
                    PdfPageTextRecord(
                        pageIndex = 0,
                        text = "SQL Indexing Benchmark SQL",
                        wordBoxes = listOf(
                            PdfWordBox(0, 3, 0.1f, 0.1f, 0.2f, 0.13f),
                            PdfWordBox(23, 26, 0.6f, 0.1f, 0.7f, 0.13f)
                        )
                    )
                ),
                query = "SQL"
            )
            assertEquals(2, visual.size)
            assertEquals(0.1f, visual[0].boxes.first().left, 0.001f)
            assertEquals(0.6f, visual[1].boxes.first().left, 0.001f)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun searchSessionRestoresExactStateOnBackResetsOnColdLaunchAndUpdatesMinimizedPdfViewer() {
        val store = InMemoryPersistenceStore()
        val holder = newHolder(store)

        holder.openSearch(SearchOrigin.COURSES)
        holder.selectSearchCategory(SearchCategory.CONTENT)
        holder.selectSearchTermFilter(SearchTermFilter.CURRENT)
        holder.updateSearchQuery("Syllabus")
        holder.updateSearchScrollPosition(index = 2, offsetPx = 48)

        val syllabusHit = holder.searchSession.results.first { it.canonicalId == "content:item-cs4120-syllabus" }
        holder.openSearchResult(syllabusHit)

        assertFalse(holder.searchSession.isOpen)
        assertNotNull(holder.viewerManager.activeViewer)

        // Minimize viewer -> restores straight back to Search with query/filters/scroll intact!
        holder.viewerManager.minimizeActive()
        holder.notifySearchViewerDismissed(syllabusHit.canonicalId)
        assertTrue(holder.searchSession.isOpen)
        assertEquals("Syllabus", holder.searchSession.query)
        assertEquals(SearchCategory.CONTENT, holder.searchSession.selectedCategory)
        assertEquals(2, holder.searchSession.scrollIndex)
        assertEquals(48, holder.searchSession.scrollOffsetPx)

        // Re-opening ALREADY minimized PDF from Search updates page + search query + jumpTrigger!
        val targeted = ViewerItem(
            id = "content:item-cs4120-syllabus",
            title = "CS 4120 Syllabus",
            subtitle = "CS 4120",
            kind = ViewerKind.PDF,
            courseColorToken = CourseColorToken.COBALT,
            sourceReference = "ref",
            pdfPageIndex = 2,
            pdfSearchQuery = "Policies",
            pdfSearchJumpTrigger = 1
        )
        holder.viewerManager.open(targeted)
        val activeAfterSearchOpen = holder.viewerManager.activeViewer!!
        assertEquals(2, activeAfterSearchOpen.pdfPageIndex)
        assertEquals("Policies", activeAfterSearchOpen.pdfSearchQuery)
        assertTrue(activeAfterSearchOpen.pdfSearchJumpTrigger >= 1)

        // Ordinary non-search open preserves existing reading position
        holder.viewerManager.updateSession(targeted.id) { it.copy(pdfPageIndex = 1) }
        holder.viewerManager.minimizeActive()
        holder.viewerManager.open(targeted.copy(pdfPageIndex = 0, pdfSearchQuery = null, pdfSearchJumpTrigger = 0))
        assertEquals(1, holder.viewerManager.activeViewer!!.pdfPageIndex)

        // Explicit Close preserves in-memory filters within session, clears active query, returns to origin tab
        holder.closeSearch()
        assertEquals(AppTab.COURSES, holder.selectedTab)
        assertEquals("", holder.searchSession.query)
        assertEquals(SearchCategory.CONTENT, holder.searchSession.selectedCategory)

        // Recent searches & recently opened persisted; cold launch resets ALL search filters to default!
        val relaunched = newHolder(store)
        assertEquals(SearchCategory.ALL, relaunched.searchSession.selectedCategory)
        assertEquals(SearchTermFilter.ALL, relaunched.searchSession.termFilter)
        assertEquals(SearchCompletionFilter.ALL, relaunched.searchSession.completionFilter)
        assertTrue(relaunched.persisted.recentSearchQueries.any { it.query == "Syllabus" })
        assertTrue(relaunched.sanitizedRecentlyOpened().any { it.canonicalId == "content:item-cs4120-syllabus" })

        // Toggling Settings -> Device Search Indexing persists cleanly
        assertTrue(relaunched.persisted.spotlightIndexingEnabled)
        relaunched.setSpotlightIndexingEnabled(false)
        assertFalse(newHolder(store).persisted.spotlightIndexingEnabled)
    }

    @Test
    fun moreResultsDistinguishCourseToolVsSettingsBadgesAndBackFromSettingsReturnsToSearch() {
        val holder = newHolder()
        holder.openSearch(SearchOrigin.HOME)
        holder.selectSearchCategory(SearchCategory.MORE)
        holder.updateSearchQuery("Cache")

        val cacheSetting = holder.searchSession.results.firstOrNull {
            it.entityKind == SearchEntityKind.SETTINGS_DESTINATION &&
                it.canonicalId == SearchSettingsDestination.CLEAR_CACHE.id
        }
        assertNotNull(cacheSetting)
        assertEquals("Settings", cacheSetting!!.badgeLabel)

        holder.openSearchResult(cacheSetting)
        assertEquals(AppTab.SETTINGS, holder.selectedTab)
        assertEquals(SearchSettingsDestination.CLEAR_CACHE, holder.activeSettingsDestination)

        // Back from Settings destination returns straight back to Search
        holder.closeSettingsDestination()
        assertTrue(holder.searchSession.isOpen)
        assertEquals(AppTab.HOME, holder.selectedTab)
        assertNull(holder.activeSettingsDestination)

        // Course Tool results carry "Course Tool" badge
        holder.updateSearchQuery("Awards")
        val courseTool = holder.searchSession.results.firstOrNull { it.entityKind == SearchEntityKind.COURSE_MORE_TOOL }
        assertNotNull(courseTool)
        assertEquals("Course Tool", courseTool!!.badgeLabel)
    }

    private class FakeDeviceSearchBackend : DeviceSearchBackend {
        val docsByNamespace = linkedMapOf<String, LinkedHashMap<String, SpotlightAllowlistRecord>>()
        val removedIdHistory = mutableListOf<Set<String>>()
        val upsertCalls = AtomicInteger(0)
        val purgeCalls = AtomicInteger(0)
        val activeOperations = AtomicInteger(0)
        val maxConcurrentOperations = AtomicInteger(0)

        var queryStartedGate: CompletableDeferred<Unit>? = null
        var queryReleaseGate: CompletableDeferred<Unit>? = null
        var upsertStartedGate: CompletableDeferred<Unit>? = null
        var upsertReleaseGate: CompletableDeferred<Unit>? = null

        private fun recordConcurrencyStart() {
            val current = activeOperations.incrementAndGet()
            while (true) {
                val max = maxConcurrentOperations.get()
                if (current <= max || maxConcurrentOperations.compareAndSet(max, current)) break
            }
        }

        private fun recordConcurrencyEnd() {
            activeOperations.decrementAndGet()
        }

        fun storedIds(namespace: String = DeviceSearchSyncCoordinator.DEFAULT_NAMESPACE): Set<String> =
            docsByNamespace[namespace]?.keys?.toSet() ?: emptySet()

        override suspend fun queryExistingIds(namespace: String): Set<String> {
            recordConcurrencyStart()
            try {
                queryStartedGate?.complete(Unit)
                queryReleaseGate?.await()
                return docsByNamespace[namespace]?.keys?.toSet() ?: emptySet()
            } finally {
                recordConcurrencyEnd()
            }
        }

        override suspend fun removeIds(namespace: String, ids: Set<String>) {
            recordConcurrencyStart()
            try {
                removedIdHistory.add(ids.toSet())
                val map = docsByNamespace[namespace] ?: return
                ids.forEach { map.remove(it) }
            } finally {
                recordConcurrencyEnd()
            }
        }

        override suspend fun upsertRecords(namespace: String, records: List<SpotlightAllowlistRecord>) {
            recordConcurrencyStart()
            try {
                upsertCalls.incrementAndGet()
                upsertStartedGate?.complete(Unit)
                upsertReleaseGate?.await()
                val map = docsByNamespace.getOrPut(namespace) { linkedMapOf() }
                for (rec in records) {
                    map[rec.uniqueId] = rec
                }
            } finally {
                recordConcurrencyEnd()
            }
        }

        override suspend fun purgeAll(namespace: String) {
            recordConcurrencyStart()
            try {
                purgeCalls.incrementAndGet()
                docsByNamespace.remove(namespace)
            } finally {
                recordConcurrencyEnd()
            }
        }
    }

    private class FakeShortcutBackend : ShortcutBackend {
        var publishedRecords: List<SpotlightAllowlistRecord> = emptyList()
        val publishCalls = AtomicInteger(0)
        val clearCalls = AtomicInteger(0)

        override suspend fun publishShortcuts(records: List<SpotlightAllowlistRecord>) {
            publishCalls.incrementAndGet()
            publishedRecords = records.toList()
        }

        override suspend fun clearAllShortcuts() {
            clearCalls.incrementAndGet()
            publishedRecords = emptyList()
        }
    }

    private fun sampleRecord(id: String, title: String = "Item $id"): SpotlightAllowlistRecord {
        return SpotlightAllowlistRecord(
            uniqueId = id,
            entityKind = SearchEntityKind.COURSE,
            title = title,
            subtitle = "CS",
            keywords = listOf("CS", title),
            deepLinkUri = "niku://course/$id"
        )
    }

    @Test
    fun coordinatorRemovesStaleRecordsFromBothLocalAndPlatformAndClearsWhenEmpty() = runBlocking {
        val local = FakeDeviceSearchBackend()
        val platform = FakeDeviceSearchBackend()
        val shortcuts = FakeShortcutBackend()
        val coordinator = DeviceSearchSyncCoordinator(
            localBackend = local,
            platformBackend = platform,
            shortcutBackend = shortcuts
        )

        // Seed >10 documents across local, platform, and shortcuts
        val initialRecords = (1..15).map { sampleRecord("course:c$it", "Course $it") }
        coordinator.syncRecords(initialRecords, enabled = true)
        assertEquals(15, local.storedIds().size)
        assertEquals(15, platform.storedIds().size)
        assertEquals(15, shortcuts.publishedRecords.size)

        // Shrink catalog to 3 items -> stale 12 items MUST be removed from BOTH local and platform + shortcuts updated
        val shrunkRecords = (1..3).map { sampleRecord("course:c$it", "Course $it") }
        coordinator.syncRecords(shrunkRecords, enabled = true)
        val expectedRemaining = setOf("course:c1", "course:c2", "course:c3")
        assertEquals(expectedRemaining, local.storedIds())
        assertEquals(expectedRemaining, platform.storedIds())
        assertEquals(expectedRemaining, shortcuts.publishedRecords.map { it.uniqueId }.toSet())
        assertTrue(local.removedIdHistory.last().contains("course:c15"))
        assertTrue(platform.removedIdHistory.last().contains("course:c15"))

        // Sync with empty catalog while enabled=true -> NEVER early-return before removing all stale docs & clearing shortcuts
        coordinator.syncRecords(emptyList(), enabled = true)
        assertTrue(local.storedIds().isEmpty())
        assertTrue(platform.storedIds().isEmpty())
        assertTrue(shortcuts.publishedRecords.isEmpty())
        assertEquals(expectedRemaining, local.removedIdHistory.last())
        assertEquals(expectedRemaining, platform.removedIdHistory.last())
        assertTrue(shortcuts.clearCalls.get() >= 1)
    }

    @Test
    fun disableWhileSlowRebuildInFlightAbortsBeforePublishingAndPurgesAfterActiveIoSettles() = runBlocking {
        // Case A: purgeAll arrives while queryExistingIds is in-flight -> older rebuild aborts BEFORE upsert or shortcuts
        run {
            val local = FakeDeviceSearchBackend()
            val platform = FakeDeviceSearchBackend()
            val shortcuts = FakeShortcutBackend()
            val coordinator = DeviceSearchSyncCoordinator(local, platform, shortcuts)

            val queryStarted = CompletableDeferred<Unit>()
            val queryRelease = CompletableDeferred<Unit>()
            local.queryStartedGate = queryStarted
            local.queryReleaseGate = queryRelease

            val records = listOf(sampleRecord("course:cs-4120", "CS 4120"))
            val rebuildJob = async(Dispatchers.Default) {
                coordinator.syncRecords(records, enabled = true)
            }
            queryStarted.await()

            val purgeJob = async(Dispatchers.Default) {
                coordinator.purgeAll()
            }
            // Allow purge call to register its generation before unblocking query
            while (coordinator.currentGeneration < 2L) {
                kotlinx.coroutines.yield()
            }
            queryRelease.complete(Unit)

            rebuildJob.await()
            purgeJob.await()

            assertEquals(0, local.upsertCalls.get())
            assertEquals(0, platform.upsertCalls.get())
            assertEquals(0, shortcuts.publishCalls.get())
            assertTrue(local.storedIds().isEmpty())
            assertTrue(platform.storedIds().isEmpty())
            assertTrue(shortcuts.publishedRecords.isEmpty())
            assertTrue(local.purgeCalls.get() >= 1)
            assertTrue(platform.purgeCalls.get() >= 1)
            assertTrue(shortcuts.clearCalls.get() >= 1)
        }

        // Case B: purgeAll arrives while local.upsertRecords is ALREADY executing -> purge waits until upsert settles,
        // older rebuild never touches platform/shortcuts, and final state is strictly empty!
        run {
            val local = FakeDeviceSearchBackend()
            val platform = FakeDeviceSearchBackend()
            val shortcuts = FakeShortcutBackend()
            val coordinator = DeviceSearchSyncCoordinator(local, platform, shortcuts)

            val upsertStarted = CompletableDeferred<Unit>()
            val upsertRelease = CompletableDeferred<Unit>()
            local.upsertStartedGate = upsertStarted
            local.upsertReleaseGate = upsertRelease

            val records = listOf(sampleRecord("course:cs-4120", "CS 4120"))
            val rebuildJob = async(Dispatchers.Default) {
                coordinator.syncRecords(records, enabled = true)
            }
            upsertStarted.await()

            val purgeJob = async(Dispatchers.Default) {
                coordinator.purgeAll()
            }
            while (coordinator.currentGeneration < 2L) {
                kotlinx.coroutines.yield()
            }
            // Purge MUST remain serialized and NOT run while upsert is still in flight
            assertEquals(0, local.purgeCalls.get())

            upsertRelease.complete(Unit)
            rebuildJob.await()
            purgeJob.await()

            assertEquals(1, local.maxConcurrentOperations.get())
            assertEquals(0, platform.upsertCalls.get())
            assertEquals(0, shortcuts.publishCalls.get())
            assertTrue(local.storedIds().isEmpty())
            assertTrue(platform.storedIds().isEmpty())
            assertTrue(shortcuts.publishedRecords.isEmpty())
            assertEquals(1, local.purgeCalls.get())
            assertEquals(1, platform.purgeCalls.get())
            assertEquals(1, shortcuts.clearCalls.get())
        }
    }

    @Test
    fun rapidToggleTrueFalseTrueConvergesStrictlyToLatestSnapshot() = runBlocking {
        val local = FakeDeviceSearchBackend()
        val platform = FakeDeviceSearchBackend()
        val shortcuts = FakeShortcutBackend()
        val coordinator = DeviceSearchSyncCoordinator(local, platform, shortcuts)

        val queryStarted = CompletableDeferred<Unit>()
        val queryRelease = CompletableDeferred<Unit>()
        local.queryStartedGate = queryStarted
        local.queryReleaseGate = queryRelease

        val snap1 = listOf(sampleRecord("course:old-1"), sampleRecord("course:old-2"))
        val snap2 = listOf(sampleRecord("course:new-1"), sampleRecord("course:new-2"))

        val job1 = async(Dispatchers.Default) { coordinator.syncRecords(snap1, enabled = true) }
        queryStarted.await()
        // Clear gates for subsequent iterations
        local.queryStartedGate = null
        local.queryReleaseGate = null

        val job2 = async(Dispatchers.Default) { coordinator.syncRecords(snap1, enabled = false) }
        while (coordinator.currentGeneration < 2L) kotlinx.coroutines.yield()
        val job3 = async(Dispatchers.Default) { coordinator.syncRecords(snap2, enabled = true) }
        while (coordinator.currentGeneration < 3L) kotlinx.coroutines.yield()

        queryRelease.complete(Unit)
        job1.await()
        job2.await()
        job3.await()

        val expectedIds = setOf("course:new-1", "course:new-2")
        assertEquals(expectedIds, local.storedIds())
        assertEquals(expectedIds, platform.storedIds())
        assertEquals(expectedIds, shortcuts.publishedRecords.map { it.uniqueId }.toSet())
        assertEquals(3L, coordinator.completedGeneration)
    }

    @Test
    fun stateHolderCatalogDeletionAndSettingsToggleTriggerCoordinatorSync() = runBlocking {
        val local = FakeDeviceSearchBackend()
        val platform = FakeDeviceSearchBackend()
        val shortcuts = FakeShortcutBackend()
        val coordinator = DeviceSearchSyncCoordinator(local, platform, shortcuts)
        val syncRequests = mutableListOf<Pair<Int, Boolean>>()

        val store = InMemoryPersistenceStore()
        val holder = NikuStateHolder(
            dataProvider = DemoAcademicRepository(),
            persistenceStore = store,
            clock = fixedClock,
            timeZone = chicagoTz,
            onSpotlightSyncRequested = { snap, enabled ->
                val allowlist = NikuSearchEngine.buildSpotlightAllowlist(snap)
                syncRequests.add(allowlist.size to enabled)
                runBlocking {
                    coordinator.sync(snap, enabled)
                }
            }
        )

        val initialVersion = holder.spotlightSyncVersion
        // Initial sync
        coordinator.sync(holder.snapshot, holder.persisted.spotlightIndexingEnabled)
        assertTrue(local.storedIds().contains("course:cs-4120"))
        assertTrue(platform.storedIds().contains("course:cs-4120"))

        // Remove cs-4120 from catalog snapshot -> bumps spotlightSyncVersion and removes stale records
        val deletedCourseId = "cs-4120"
        val reducedSnapshot = holder.snapshot.copy(
            courses = holder.snapshot.courses.filterNot { it.id == deletedCourseId },
            tasks = holder.snapshot.tasks.filterNot { it.courseId == deletedCourseId },
            modules = holder.snapshot.modules.filterNot { it.courseId == deletedCourseId },
            discussionTopics = holder.snapshot.discussionTopics.filterNot { it.courseId == deletedCourseId },
            moreTools = holder.snapshot.moreTools.filterNot { it.courseId == deletedCourseId }
        )
        holder.updateSnapshot(reducedSnapshot)
        assertTrue(holder.spotlightSyncVersion > initialVersion)
        assertFalse(local.storedIds().any { it.contains(deletedCourseId) })
        assertFalse(platform.storedIds().any { it.contains(deletedCourseId) })
        assertFalse(shortcuts.publishedRecords.any { it.uniqueId.contains(deletedCourseId) })
        assertTrue(local.storedIds().contains("course:math-3010"))

        // Disable Device Search Indexing -> purges both backends and shortcuts
        val versionBeforeDisable = holder.spotlightSyncVersion
        holder.setSpotlightIndexingEnabled(false)
        assertTrue(holder.spotlightSyncVersion > versionBeforeDisable)
        assertTrue(local.storedIds().isEmpty())
        assertTrue(platform.storedIds().isEmpty())
        assertTrue(shortcuts.publishedRecords.isEmpty())

        // Re-enable -> restores only the reduced catalog (no deleted cs-4120 resurrection!)
        holder.setSpotlightIndexingEnabled(true)
        assertTrue(local.storedIds().contains("course:math-3010"))
        assertFalse(local.storedIds().any { it.contains(deletedCourseId) })
        assertFalse(platform.storedIds().any { it.contains(deletedCourseId) })

        // Verify due date simulator & clear cache also bump spotlightSyncVersion
        val versionBeforeDueEdit = holder.spotlightSyncVersion
        val survivingTask = holder.snapshot.tasks.first()
        holder.simulateDueDateChange(survivingTask.id, survivingTask.dueAtMillis + 3_600_000L)
        assertTrue(holder.spotlightSyncVersion > versionBeforeDueEdit)

        val versionBeforeCacheClear = holder.spotlightSyncVersion
        holder.clearCachedState()
        assertTrue(holder.spotlightSyncVersion > versionBeforeCacheClear)
        assertTrue(syncRequests.isNotEmpty())
    }
}
