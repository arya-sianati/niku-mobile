package com.niku.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.niku.app.model.CourseColorToken
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.state.ViewerSessionManager
import com.niku.app.ui.viewers.BoundedPdfPageCache
import com.niku.app.ui.viewers.WebViewPool
import com.niku.app.ui.viewers.WebViewSessionTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 2B.2.2: Viewer Lifecycle Hygiene & Process Bounding Tests (Android)
 *
 * Verifies bounded PDF page bitmap LRU caching, reference safety without unsafe recycling,
 * long-document traversal, concurrency safety, session position restoration,
 * and bounded WebView retention with active quiz/form protection.
 */
class Phase2b2ViewerLifecycleTest {

    private fun mockImageBitmap(id: Int): ImageBitmap {
        return object : ImageBitmap {
            override val width: Int = 100
            override val height: Int = 100
            override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888
            override val colorSpace = ColorSpaces.Srgb
            override val hasAlpha: Boolean = true
            override fun readPixels(
                buffer: IntArray,
                startX: Int,
                startY: Int,
                width: Int,
                height: Int,
                bufferOffset: Int,
                stride: Int
            ) {}
            override fun prepareToDraw() {}
            override fun toString(): String = "MockImageBitmap($id)"
        }
    }

    private fun sampleViewerItem(
        id: String,
        kind: ViewerKind = ViewerKind.PDF,
        activeQuiz: Boolean = false,
        quizPayload: String? = null
    ): ViewerItem {
        return ViewerItem(
            id = id,
            title = "Item $id",
            subtitle = "CS 4120",
            kind = kind,
            courseColorToken = CourseColorToken.COBALT,
            sourceReference = "https://ucmo.brightspace.demo/$id",
            pdfPages = listOf("Page 1", "Page 2", "Page 3"),
            quizHtmlPayload = quizPayload,
            hasActiveQuizOrForm = activeQuiz
        )
    }

    @Test
    fun testCacheCapacityAndEvictionOrdering() {
        val cache = BoundedPdfPageCache(maxPages = 4)

        // Put 4 initial pages (0, 1, 2, 3)
        for (i in 0 until 4) {
            cache.put(i, mockImageBitmap(i))
        }

        assertEquals(4, cache.size)
        assertEquals(listOf(0, 1, 2, 3), cache.cachedPages())

        // Access page 0 (moves page 0 to most recently used: recency becomes [1, 2, 3, 0])
        val page0 = cache[0]
        assertNotNull(page0)
        assertEquals(listOf(1, 2, 3, 0), cache.cachedPages())

        // Add 5th page (index 4) -> oldest entry (page 1) must be evicted!
        cache.put(4, mockImageBitmap(4))
        assertEquals(4, cache.size)
        assertFalse("Page 1 should have been evicted as LRU", cache.contains(1))
        assertTrue("Page 0 should still be retained because it was accessed recently", cache.contains(0))
        assertTrue(cache.contains(2))
        assertTrue(cache.contains(3))
        assertTrue(cache.contains(4))
        assertEquals(listOf(2, 3, 0, 4), cache.cachedPages())
    }

    @Test
    fun testBitmapReferenceSafety() {
        val cache = BoundedPdfPageCache(maxPages = 4)
        val bitmap0 = mockImageBitmap(0)
        cache.put(0, bitmap0)

        // Evict page 0 by adding 4 newer pages
        for (i in 1..4) {
            cache.put(i, mockImageBitmap(i))
        }

        assertEquals(4, cache.size)
        assertFalse(cache.contains(0))
        assertNull(cache[0])

        // The external reference to bitmap0 remains valid; no destructive Bitmap.recycle()
        // was invoked on it, ensuring Compose rendering trees holding old references don't crash.
        assertEquals(100, bitmap0.width)
        assertEquals(100, bitmap0.height)
    }

    @Test
    fun testCacheInvalidationWhenPdfChanges() {
        val cacheA = BoundedPdfPageCache(maxPages = 4)
        cacheA.put(0, mockImageBitmap(0))
        cacheA.put(1, mockImageBitmap(1))
        assertEquals(2, cacheA.size)

        // Clearing or creating a new cache on PDF handle change isolates state
        val cacheB = BoundedPdfPageCache(maxPages = 4)
        assertEquals(0, cacheB.size)
        assertFalse(cacheB.contains(0))

        cacheA.clear()
        assertEquals(0, cacheA.size)
        assertNull(cacheA[0])
    }

    @Test
    fun testLongDocumentBehavior() {
        val cache = BoundedPdfPageCache(maxPages = 4)

        // Simulate scrolling sequentially through a 25-page lecture slide deck
        for (pageIndex in 0 until 25) {
            cache.put(pageIndex, mockImageBitmap(pageIndex))
            assertTrue(
                "Cache size (${cache.size}) must never exceed max capacity (4) during long document scrolling",
                cache.size <= 4
            )
        }

        assertEquals(4, cache.size)
        // Only the last 4 pages (21, 22, 23, 24) should remain resident
        assertEquals(listOf(21, 22, 23, 24), cache.cachedPages())
        for (oldPage in 0..20) {
            assertFalse("Old page $oldPage must not be retained", cache.contains(oldPage))
        }
    }

    @Test
    fun testRapidScrollingAndSessionSwitchingConcurrency() = runBlocking {
        val cache = BoundedPdfPageCache(maxPages = 4)

        // Launch 20 concurrent tasks performing interleaved reads and writes
        val jobs = (0 until 20).map { threadId ->
            async(Dispatchers.Default) {
                for (page in 0 until 15) {
                    val pageIndex = (threadId + page) % 10
                    cache.put(pageIndex, mockImageBitmap(pageIndex))
                    cache[pageIndex]
                }
            }
        }
        jobs.awaitAll()

        // Cache size must remain bounded at 4 and have no data corruption
        assertEquals(4, cache.size)
        assertEquals(4, cache.cachedPages().size)
        for (page in cache.cachedPages()) {
            assertNotNull(cache[page])
        }
    }

    @Test
    fun testPdfReadingPositionRestoration() {
        val manager = ViewerSessionManager()
        val pdfItem = sampleViewerItem("lecture-slides-pdf", ViewerKind.PDF)

        manager.open(pdfItem)
        assertEquals("lecture-slides-pdf", manager.activeViewerId)

        // Student reads up to page 7 with scroll offset 450px and zoom scale 1.75f
        manager.updateSession("lecture-slides-pdf") { item ->
            item.copy(
                pdfPageIndex = 7,
                scrollOffsetPx = 450,
                pdfZoomScale = 1.75f
            )
        }

        // Student minimizes viewer to dock
        manager.minimizeActive()
        assertNull(manager.activeViewerId)
        assertEquals(1, manager.minimizedSessions.size)
        assertEquals(7, manager.topMinimizedSession?.pdfPageIndex)
        assertEquals(450, manager.topMinimizedSession?.scrollOffsetPx)

        // Student opens another document, then restores PDF
        manager.open(sampleViewerItem("notes-doc", ViewerKind.DOCUMENT))
        assertEquals("notes-doc", manager.activeViewerId)

        manager.restore("lecture-slides-pdf")
        val restored = manager.activeViewer
        assertNotNull(restored)
        assertEquals(7, restored?.pdfPageIndex)
        assertEquals(450, restored?.scrollOffsetPx)
        assertEquals(1.75f, restored?.pdfZoomScale)
    }

    @Test
    fun testRepeatedOpenMinimizeRestoreCycles() {
        val manager = ViewerSessionManager()
        val videoItem = sampleViewerItem("lecture-video", ViewerKind.VIDEO)

        // Cycle 1: Open, play, minimize
        manager.open(videoItem)
        manager.updateSession("lecture-video") { it.copy(videoPositionMs = 120_000, videoWasPlaying = true) }
        manager.minimizeActive()
        assertEquals(120_000, manager.topMinimizedSession?.videoPositionMs)

        // Cycle 2: Restore, seek further, minimize
        manager.restore("lecture-video")
        manager.updateSession("lecture-video") { it.copy(videoPositionMs = 350_000, videoWasPlaying = false) }
        manager.minimizeActive()
        assertEquals(350_000, manager.topMinimizedSession?.videoPositionMs)

        // Cycle 3: Restore and verify state integrity
        manager.restore("lecture-video")
        assertEquals(350_000, manager.activeViewer?.videoPositionMs)
        assertEquals(false, manager.activeViewer?.videoWasPlaying)
    }

    @Test
    fun testSessionTracker_unprotectedLRUEviction() {
        val tracker = WebViewSessionTracker(maxSessions = 2)

        val w1 = sampleViewerItem("web-1", ViewerKind.WEB, activeQuiz = false)
        val w2 = sampleViewerItem("web-2", ViewerKind.WEB, activeQuiz = false)
        assertNull(tracker.onSessionRequested(w1))
        assertNull(tracker.onSessionRequested(w2))
        assertEquals(2, tracker.activeSessionCount)
        assertEquals(listOf("web-1", "web-2"), tracker.retainedSessionIds())

        // Adding 3rd unprotected session evicts LRU (web-1)
        val w3 = sampleViewerItem("web-3", ViewerKind.WEB, activeQuiz = false)
        val evicted = tracker.onSessionRequested(w3)
        assertEquals("web-1", evicted)
        assertEquals(2, tracker.activeSessionCount)
        assertFalse(tracker.hasSession("web-1"))
        assertTrue(tracker.hasSession("web-2"))
        assertTrue(tracker.hasSession("web-3"))
        assertEquals(listOf("web-2", "web-3"), tracker.retainedSessionIds())
    }

    @Test
    fun testSessionTracker_neverEvictsProtectedActiveQuizWhenCapacityExceeded() {
        val tracker = WebViewSessionTracker(maxSessions = 2)

        // Open 2 sessions, BOTH with active quizzes / forms
        val q1 = sampleViewerItem("quiz-1", ViewerKind.WEB, activeQuiz = true)
        val q2 = sampleViewerItem("quiz-2", ViewerKind.WEB, activeQuiz = true)
        assertNull(tracker.onSessionRequested(q1))
        assertNull(tracker.onSessionRequested(q2))
        assertEquals(2, tracker.activeSessionCount)
        assertTrue(tracker.isSessionProtected("quiz-1"))
        assertTrue(tracker.isSessionProtected("quiz-2"))

        // Open 3rd session (unprotected): eviction must NOT silently destroy either active quiz!
        // Tracker safely handles capacity conflict by expanding retention rather than losing unsaved answers.
        val w3 = sampleViewerItem("web-3", ViewerKind.WEB, activeQuiz = false)
        val evictedFor3 = tracker.onSessionRequested(w3)
        assertNull("Zero protected sessions should be evicted", evictedFor3)
        assertEquals(3, tracker.activeSessionCount)
        assertTrue("quiz-1 must remain retained and protected", tracker.hasSession("quiz-1"))
        assertTrue("quiz-2 must remain retained and protected", tracker.hasSession("quiz-2"))
        assertTrue("web-3 must be retained and usable", tracker.hasSession("web-3"))
        assertEquals(listOf("quiz-1", "quiz-2", "web-3"), tracker.retainedSessionIds())

        // Open 4th session (unprotected): only the unprotected web-3 is evicted; BOTH quizzes remain untouched!
        val w4 = sampleViewerItem("web-4", ViewerKind.WEB, activeQuiz = false)
        val evictedFor4 = tracker.onSessionRequested(w4)
        assertEquals("web-3 was unprotected and should be evicted", "web-3", evictedFor4)
        assertEquals(3, tracker.activeSessionCount)
        assertTrue("quiz-1 must remain retained", tracker.hasSession("quiz-1"))
        assertTrue("quiz-2 must remain retained", tracker.hasSession("quiz-2"))
        assertFalse("web-3 should be gone", tracker.hasSession("web-3"))
        assertTrue("web-4 must be retained", tracker.hasSession("web-4"))
        assertEquals(listOf("quiz-1", "quiz-2", "web-4"), tracker.retainedSessionIds())
    }

    @Test
    fun testSessionTracker_mixedSessionsEvictsUnprotectedOnly() {
        val tracker = WebViewSessionTracker(maxSessions = 2)

        // 1 protected quiz + 1 regular web view
        val q1 = sampleViewerItem("quiz-1", ViewerKind.WEB, activeQuiz = true)
        val w2 = sampleViewerItem("web-2", ViewerKind.WEB, activeQuiz = false)
        assertNull(tracker.onSessionRequested(q1))
        assertNull(tracker.onSessionRequested(w2))
        assertEquals(2, tracker.activeSessionCount)

        // Adding 3rd session: web-2 (unprotected) must be evicted instead of quiz-1!
        val w3 = sampleViewerItem("web-3", ViewerKind.WEB, activeQuiz = false)
        val evicted = tracker.onSessionRequested(w3)
        assertEquals("web-2", evicted)
        assertEquals(2, tracker.activeSessionCount)
        assertTrue("Protected quiz must NOT be evicted", tracker.hasSession("quiz-1"))
        assertFalse("Unprotected web-2 must be evicted", tracker.hasSession("web-2"))
        assertTrue("New session web-3 must be active", tracker.hasSession("web-3"))
        assertEquals(listOf("quiz-1", "web-3"), tracker.retainedSessionIds())
    }

    @Test
    fun testSessionTracker_reAccessPromotesLRURecency() {
        val tracker = WebViewSessionTracker(maxSessions = 2)

        val w1 = sampleViewerItem("web-1", ViewerKind.WEB, activeQuiz = false)
        val w2 = sampleViewerItem("web-2", ViewerKind.WEB, activeQuiz = false)
        tracker.onSessionRequested(w1)
        tracker.onSessionRequested(w2)

        // Re-access web-1 to promote it in LRU order
        tracker.onSessionRequested(w1)

        // Adding web-3 should evict web-2 (the oldest accessed) rather than web-1
        val w3 = sampleViewerItem("web-3", ViewerKind.WEB, activeQuiz = false)
        val evicted = tracker.onSessionRequested(w3)
        assertEquals("web-2", evicted)
        assertEquals(2, tracker.activeSessionCount)
        assertTrue("web-1 was promoted and must be kept", tracker.hasSession("web-1"))
        assertFalse("web-2 was least-recently-used and must be evicted", tracker.hasSession("web-2"))
        assertTrue("web-3 must be present", tracker.hasSession("web-3"))
    }

    @Test
    fun testSessionTracker_candidateAssessmentProtectedUntilSafetyStateEstablished() {
        val tracker = WebViewSessionTracker(maxSessions = 2)

        // Candidate assessment: has quiz HTML payload but student hasn't entered answers yet (hasActiveQuizOrForm = false)
        val candidateQuiz = sampleViewerItem(
            id = "quiz-candidate",
            kind = ViewerKind.WEB,
            activeQuiz = false,
            quizPayload = "<html><body>Quiz Question 1</body></html>"
        )
        val regularWeb = sampleViewerItem("web-doc", ViewerKind.WEB, activeQuiz = false)

        tracker.onSessionRequested(candidateQuiz)
        tracker.onSessionRequested(regularWeb)
        assertEquals(2, tracker.activeSessionCount)
        assertTrue("Candidate assessment must be protected from eviction", tracker.isSessionProtected("quiz-candidate"))
        assertFalse("Regular web doc is unprotected", tracker.isSessionProtected("web-doc"))

        // Add 3rd session -> regular-doc must be evicted; candidate quiz must be preserved!
        val extraWeb = sampleViewerItem("web-extra", ViewerKind.WEB, activeQuiz = false)
        val evicted = tracker.onSessionRequested(extraWeb)
        assertEquals("web-doc", evicted)
        assertTrue("quiz-candidate was preserved", tracker.hasSession("quiz-candidate"))
        assertFalse("web-doc was evicted", tracker.hasSession("web-doc"))
        assertTrue(tracker.hasSession("web-extra"))
    }

    @Test
    fun testSessionTracker_staleRecompositionCannotReenableSubmittedQuizProtection() {
        val tracker = WebViewSessionTracker(maxSessions = 2)

        // 1. Active quiz becomes protected
        val quiz1 = sampleViewerItem("quiz-1", ViewerKind.WEB, activeQuiz = true, quizPayload = "<html>Quiz</html>")
        val quiz2 = sampleViewerItem("quiz-2", ViewerKind.WEB, activeQuiz = true, quizPayload = "<html>Quiz 2</html>")
        tracker.onSessionRequested(quiz1)
        tracker.onSessionRequested(quiz2)
        assertEquals(2, tracker.activeSessionCount)
        assertTrue(tracker.isSessionProtected("quiz-1"))
        assertTrue(tracker.isSessionProtected("quiz-2"))

        // 2. Quiz 1 is submitted
        tracker.markQuizSubmitted("quiz-1")
        assertTrue(tracker.isQuizSubmitted("quiz-1"))
        assertFalse("Protection must clear once submitted", tracker.isSessionProtected("quiz-1"))
        assertEquals(false, tracker.getItem("quiz-1")?.hasActiveQuizOrForm)

        // 3. Stale Compose recomposition passes stale ViewerItem with hasActiveQuizOrForm = true
        val staleRecompositionItem = sampleViewerItem("quiz-1", ViewerKind.WEB, activeQuiz = true, quizPayload = "<html>Quiz</html>")
        tracker.updateItem(staleRecompositionItem)

        // 4. Verification: Stale recomposition CANNOT re-enable protection!
        assertFalse("Stale recomposition must NOT re-enable quiz protection", tracker.isSessionProtected("quiz-1"))
        assertEquals(false, tracker.getItem("quiz-1")?.hasActiveQuizOrForm)

        // 5. Subsequent session addition now cleanly evicts the formerly-protected quiz-1 down to capacity
        val web3 = sampleViewerItem("web-3", ViewerKind.WEB, activeQuiz = false)
        val evicted = tracker.onSessionRequested(web3)
        assertEquals("quiz-1", evicted)
        assertFalse("quiz-1 was evicted", tracker.hasSession("quiz-1"))
        assertTrue("quiz-2 remains protected", tracker.hasSession("quiz-2"))
        assertTrue(tracker.hasSession("web-3"))
        assertEquals(2, tracker.activeSessionCount)
    }

    @Test
    fun testSessionTracker_reloadSubmittedQuizProtectsNewAttemptAnswers() {
        val tracker = WebViewSessionTracker(maxSessions = 2)

        // 1. Open and submit a quiz
        val quiz = sampleViewerItem("quiz-attempt-1", ViewerKind.WEB, activeQuiz = true, quizPayload = "<html>Quiz Attempt</html>")
        tracker.onSessionRequested(quiz)
        assertTrue(tracker.isSessionProtected("quiz-attempt-1"))
        tracker.markQuizSubmitted("quiz-attempt-1")

        // 2. Confirm protection clears
        assertFalse(tracker.isSessionProtected("quiz-attempt-1"))
        assertTrue(tracker.isQuizSubmitted("quiz-attempt-1"))
        assertEquals(false, tracker.getItem("quiz-attempt-1")?.hasActiveQuizOrForm)

        // Stale recomposition occurs before reload -> MUST NOT reactivate protection
        val staleItem = quiz.copy(hasActiveQuizOrForm = true)
        tracker.updateItem(staleItem)
        assertFalse("Stale recomposition before reload must not reactivate completed attempt", tracker.isSessionProtected("quiz-attempt-1"))

        // 3. Reload the same quiz
        tracker.onSessionReloaded("quiz-attempt-1")
        assertFalse("Reloading must clear submitted watermark", tracker.isQuizSubmitted("quiz-attempt-1"))

        // 4. Begin answering again (student inputs answers in the new attempt)
        val newAttemptItem = quiz.copy(hasActiveQuizOrForm = true)
        tracker.updateItem(newAttemptItem)

        // 5. Confirm that the new unsaved answers are protected against eviction
        assertTrue("New unsaved answers must be protected against eviction", tracker.isSessionProtected("quiz-attempt-1"))
        assertEquals(true, tracker.getItem("quiz-attempt-1")?.hasActiveQuizOrForm)

        // Adding 2 more sessions: reloaded quiz must NOT be evicted even under capacity pressure
        val doc2 = sampleViewerItem("doc-2", ViewerKind.WEB, activeQuiz = false)
        val doc3 = sampleViewerItem("doc-3", ViewerKind.WEB, activeQuiz = false)
        tracker.onSessionRequested(doc2)
        assertEquals(2, tracker.activeSessionCount)

        val evicted = tracker.onSessionRequested(doc3)
        assertEquals("doc-2", evicted) // Only the unprotected doc-2 was evicted
        assertTrue("Reloaded quiz with active answers must be preserved in pool", tracker.hasSession("quiz-attempt-1"))
        assertTrue(tracker.hasSession("doc-3"))
        assertEquals(2, tracker.activeSessionCount)
    }

    @Test
    fun testViewerSessionManager_boundedCapacityNeverEvictsProtectedQuiz() {
        val removed = mutableListOf<String>()
        val manager = ViewerSessionManager(
            maxSessions = 2,
            onSessionRemoved = { removed.add(it) }
        )

        val q1 = sampleViewerItem("quiz-1", ViewerKind.WEB, activeQuiz = true)
        val q2 = sampleViewerItem("quiz-2", ViewerKind.WEB, activeQuiz = true)
        val doc3 = sampleViewerItem("doc-3", ViewerKind.DOCUMENT, activeQuiz = false)

        manager.open(q1)
        manager.minimizeActive()
        manager.open(q2)
        manager.minimizeActive()

        // Open 3rd session when capacity is 2 and all existing sessions are protected quizzes
        manager.open(doc3)

        // Bounded session manager must NOT silently evict either protected quiz!
        assertEquals(3, manager.sessions.size)
        assertTrue(removed.isEmpty())
        assertTrue(manager.sessions.any { it.id == "quiz-1" })
        assertTrue(manager.sessions.any { it.id == "quiz-2" })
        assertTrue(manager.sessions.any { it.id == "doc-3" })
    }
}
