package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.data.NikuCacheManager
import com.niku.app.model.CourseColorToken
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.state.NikuStateHolder
import com.niku.app.state.ViewerSessionManager
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.FixedClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ViewerSessionAndCacheTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val wednesday1300: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 13, 0, timeZone = tz)

    private fun sampleItem(
        id: String,
        kind: ViewerKind = ViewerKind.PDF,
        activeQuiz: Boolean = false
    ): ViewerItem {
        return ViewerItem(
            id = id,
            title = "Item $id",
            subtitle = "CS 4120",
            kind = kind,
            courseColorToken = CourseColorToken.COBALT,
            sourceReference = "ucm-brightspace://demo/$id",
            pdfPages = listOf("Page 1", "Page 2"),
            hasActiveQuizOrForm = activeQuiz
        )
    }

    @Test
    fun minimizeAndRestorePreservePageScrollAndVideoPositionInOrder() {
        val manager = ViewerSessionManager(maxSessions = 5)
        val pdf = sampleItem("pdf-1", ViewerKind.PDF)
        val vid = sampleItem("vid-1", ViewerKind.VIDEO)

        manager.open(pdf)
        manager.updateSession("pdf-1") {
            it.copy(pdfPageIndex = 1, pdfZoomScale = 1.5f, scrollOffsetPx = 320)
        }
        manager.minimizeActive()
        assertNull(manager.activeViewer)
        assertEquals("pdf-1", manager.topMinimizedSession?.id)

        manager.open(vid)
        manager.updateSession("vid-1") {
            it.copy(videoPositionMs = 45_000, videoWasPlaying = true)
        }
        manager.minimizeActive()

        // Most recently minimized appears first
        assertEquals(listOf("vid-1", "pdf-1"), manager.minimizedSessions.map { it.id })

        // Restoring pdf-1 preserves saved page, zoom, and scroll offset
        manager.restore("pdf-1")
        val activePdf = manager.activeViewer
        assertNotNull(activePdf)
        assertEquals(1, activePdf!!.pdfPageIndex)
        assertEquals(1.5f, activePdf.pdfZoomScale)
        assertEquals(320, activePdf.scrollOffsetPx)

        // Minimized bar excludes active viewer and still holds vid-1 with preserved video position
        assertEquals(listOf("vid-1"), manager.minimizedSessions.map { it.id })
        assertEquals(45_000, manager.minimizedSessions.first().videoPositionMs)
    }

    @Test
    fun unlimitedViewerTabsPermittedWithoutSilentEviction() {
        val removedIds = mutableListOf<String>()
        val manager = ViewerSessionManager(
            onSessionRemoved = { removedIds.add(it) }
        )

        // Open 10 sessions (well beyond old 5 limit)
        for (i in 1..10) {
            manager.open(sampleItem("session-$i", if (i % 2 == 0) ViewerKind.PDF else ViewerKind.DOCUMENT))
            manager.minimizeActive()
        }

        // All 10 sessions remain open; zero were silently evicted
        assertEquals(10, manager.sessions.size)
        assertTrue(removedIds.isEmpty())

        // Individual close works cleanly
        manager.forceClose("session-4")
        assertEquals(9, manager.sessions.size)
        assertEquals(listOf("session-4"), removedIds)
        assertFalse(manager.sessions.any { it.id == "session-4" })

        // Can restore oldest session-1
        manager.restore("session-1")
        assertEquals("session-1", manager.activeViewer?.id)
    }

    @Test
    fun poolBoundsAtFiveSessionsAndPrioritizesNonQuizForEviction() {
        val removedIds = mutableListOf<String>()
        val manager = ViewerSessionManager(
            maxSessions = 5,
            onSessionRemoved = { removedIds.add(it) }
        )

        // Open active quiz first so it sits at oldest position, then 4 regular viewers
        manager.open(sampleItem("quiz-oldest", ViewerKind.WEB, activeQuiz = true))
        manager.minimizeActive()

        manager.open(sampleItem("doc-2", ViewerKind.DOCUMENT))
        manager.minimizeActive()
        manager.open(sampleItem("pdf-3", ViewerKind.PDF))
        manager.minimizeActive()
        manager.open(sampleItem("vid-4", ViewerKind.VIDEO))
        manager.minimizeActive()
        manager.open(sampleItem("pdf-5", ViewerKind.PDF))
        assertEquals(5, manager.sessions.size)

        // Opening 6th session must evict oldest NON-quiz ("doc-2") rather than killing "quiz-oldest"
        manager.open(sampleItem("doc-6", ViewerKind.DOCUMENT))
        assertEquals(5, manager.sessions.size)
        assertEquals(listOf("doc-2"), removedIds)
        assertTrue(manager.sessions.any { it.id == "quiz-oldest" })
    }

    @Test
    fun closingActiveQuizOrFormRequiresConfirmationBeforeDiscarding() {
        val closed = mutableListOf<String>()
        val manager = ViewerSessionManager(maxSessions = 5, onSessionRemoved = { closed.add(it) })
        manager.open(sampleItem("pdf-plain", ViewerKind.PDF, activeQuiz = false))
        manager.open(sampleItem("quiz-live", ViewerKind.WEB, activeQuiz = true))

        // Plain PDF closes immediately
        assertTrue(manager.requestClose("pdf-plain"))
        assertEquals(listOf("pdf-plain"), closed)
        assertNull(manager.pendingCloseConfirmationSession)

        // Active quiz stops and exposes pending confirmation dialog state
        assertFalse(manager.requestClose("quiz-live"))
        assertEquals("quiz-live", manager.pendingCloseConfirmationSession?.id)
        assertTrue(manager.sessions.any { it.id == "quiz-live" })

        // Dismiss keeps quiz intact
        manager.dismissClosePending()
        assertNull(manager.pendingCloseConfirmationSession)
        assertTrue(manager.sessions.any { it.id == "quiz-live" })

        // Confirm actually removes session and notifies listener
        assertFalse(manager.requestClose("quiz-live"))
        manager.confirmClosePending()
        assertNull(manager.pendingCloseConfirmationSession)
        assertFalse(manager.sessions.any { it.id == "quiz-live" })
        assertEquals(listOf("pdf-plain", "quiz-live"), closed)
    }

    @Test
    fun stateHolderOpensQuizContentAndClearsCacheCleanly() {
        val closedIds = mutableListOf<String>()
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(
            dataProvider = DemoAcademicRepository(timeZone = tz),
            persistenceStore = store,
            clock = FixedClock(wednesday1300),
            timeZone = tz,
            onViewerSessionRemoved = { closedIds.add(it) }
        )

        // Open Quiz 3 in Web Viewer -> active quiz warning enabled, no LockDown block
        val quiz = state.taskById("task-cs4300-today")!!
        state.openQuizWebInViewer(quiz)
        assertEquals("quiz-web:task-cs4300-today", state.viewerManager.activeViewer?.id)
        assertTrue(state.viewerManager.activeViewer?.hasActiveQuizOrForm == true)
        assertFalse(state.viewerManager.activeViewer?.requiresLockDownBrowser == true)

        // Clear cache reduces reported demo cache bytes to device extra bytes
        assertTrue(state.estimatedDemoCacheBytes() > 0L)
        var callbackRan = false
        state.clearCachedState { callbackRan = true }
        assertTrue(callbackRan)
        assertEquals(0L, state.estimatedDemoCacheBytes())
        assertEquals("1.5 MB", NikuCacheManager.formatByteCount(1_572_864L))
    }

    @Test
    fun lockdownBrowserViewerCannotBeMinimizedAndQuizSubmitClearsCloseWarning() {
        val store = InMemoryPersistenceStore()
        val state = NikuStateHolder(
            dataProvider = DemoAcademicRepository(timeZone = tz),
            persistenceStore = store,
            clock = FixedClock(wednesday1300),
            timeZone = tz
        )

        // LockDown Browser exam opens cleanly, refuses minimize, and closes without confirmation
        val lockdownExam = state.taskById("task-math3010-exam2")!!
        state.openQuizWebInViewer(lockdownExam)
        val activeLockdown = state.viewerManager.activeViewer!!
        assertTrue(activeLockdown.requiresLockDownBrowser)
        assertFalse(activeLockdown.hasActiveQuizOrForm)
        state.viewerManager.minimizeActive()
        assertEquals(activeLockdown.id, state.viewerManager.activeViewer?.id)
        assertTrue(state.viewerManager.minimizedSessions.isEmpty())
        assertTrue(state.viewerManager.requestClose(activeLockdown.id))

        // Regular quiz opens with active warning, and once submitted in JS bridge clears warning flag
        val regularQuiz = state.taskById("task-cs4300-today")!!
        state.openQuizWebInViewer(regularQuiz)
        val quizId = state.viewerManager.activeViewer!!.id
        assertFalse(state.viewerManager.requestClose(quizId))
        state.viewerManager.dismissClosePending()
        state.viewerManager.updateSession(quizId) { it.copy(hasActiveQuizOrForm = false) }
        assertTrue(state.viewerManager.requestClose(quizId))
    }
}
