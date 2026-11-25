package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.search.DeadlineIntent
import com.niku.app.search.DeepLinkValidationResult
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
import com.niku.app.search.StatusIntent
import com.niku.app.search.TokenMatchResult
import com.niku.app.search.TypoTolerance
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.util.DateMath
import com.niku.app.util.FixedClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.TimeZone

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
}
