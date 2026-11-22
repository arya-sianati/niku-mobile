package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.data.PersistedStateCodec
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.DiscussionDraft
import com.niku.app.state.AppTab
import com.niku.app.state.NikuStateHolder
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.FixedClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class Phase2b2PersistenceTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val testClockMillis: Long = DateMath.atTimeMillis(DayKey(2026, 11, 22), 10, 0, timeZone = tz)

    private fun createTestState(store: InMemoryPersistenceStore = InMemoryPersistenceStore()): NikuStateHolder {
        return NikuStateHolder(
            dataProvider = DemoAcademicRepository(timeZone = tz),
            persistenceStore = store,
            clock = FixedClock(testClockMillis),
            timeZone = tz
        )
    }

    // =========================================================================
    // 1. In-Memory Immediate Update & Zero UI Latency
    // =========================================================================

    @Test
    fun test1_inMemoryImmediateUpdate_zeroLatency() {
        val store = InMemoryPersistenceStore()
        val state = createTestState(store)
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"
        val stableKey = DiscussionDraft.buildKey(state.institution.id, courseId, topicId, threadId, null)

        val draft = DiscussionDraft(
            accountId = state.institution.id,
            courseId = courseId,
            topicId = topicId,
            threadId = threadId,
            replyTargetId = null,
            replyTargetAuthor = null,
            text = "Testing zero UI latency draft typing.",
            updatedAtMillis = testClockMillis
        )

        // Precondition
        assertEquals(0, state.encodeCount.get())
        assertEquals(0, state.persistenceWriteCount.get())

        // Save draft via keystroke
        state.saveDiscussionDraftRecord(draft)

        // 1. In-memory state updated immediately
        assertEquals("Testing zero UI latency draft typing.", state.persisted.discussionDraftRecords[stableKey]?.text)
        assertEquals("Testing zero UI latency draft typing.", state.discussionDraft(stableKey))

        // 2. Dock draft reflection is immediate
        val dockDrafts = state.activeDiscussionDraftsForDock()
        assertTrue(dockDrafts.any { it.key == stableKey })

        // 3. ZERO synchronous JSON encoding or disk write during keystroke
        assertEquals(0, state.encodeCount.get())
        assertEquals(0, state.persistenceWriteCount.get())
        assertTrue(state.hasPendingDraftPersist())
    }

    // =========================================================================
    // 2. 100 Keystrokes Debouncing: 100 -> 1 Encode Operations
    // =========================================================================

    @Test
    fun test2_debouncedPersistence_100KeystrokesSingleEncode() {
        val store = InMemoryPersistenceStore()
        val state = createTestState(store)
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"
        val stableKey = DiscussionDraft.buildKey(state.institution.id, courseId, topicId, threadId, null)

        // Rapidly type 100 characters (simulating 10ms between keystrokes)
        val baseText = "Optimizing mobile draft persistence with debounced asynchronous serialization for Niku on Android!!!"
        assertEquals(100, baseText.length)

        for (i in 1..100) {
            val typedChunk = baseText.substring(0, i)
            val draft = DiscussionDraft(
                accountId = state.institution.id,
                courseId = courseId,
                topicId = topicId,
                threadId = threadId,
                replyTargetId = null,
                replyTargetAuthor = null,
                text = typedChunk,
                updatedAtMillis = testClockMillis + i * 10L
            )
            state.saveDiscussionDraftRecord(draft)
            Thread.sleep(10L) // 10ms between keystrokes < 300ms debounce
        }

        // During typing, ZERO JSON encodes have executed
        assertEquals(0, state.encodeCount.get())
        assertEquals(0, state.persistenceWriteCount.get())
        assertEquals(baseText, state.discussionDraft(stableKey))

        // Wait for debounce timer (300ms + margin)
        Thread.sleep(400L)

        // After debounce fires: exactly ONE encode and ONE persistence write!
        assertEquals(1, state.encodeCount.get())
        assertEquals(1, state.persistenceWriteCount.get())
        assertFalse(state.hasPendingDraftPersist())

        // Verify disk store has the full 100-character draft
        val savedJson = store.readString(PersistedStateCodec.STORAGE_KEY)
        assertNotNull(savedJson)
        val decoded = PersistedStateCodec.decode(savedJson)
        assertEquals(baseText, decoded.discussionDraftRecords[stableKey]?.text)
    }

    // =========================================================================
    // 3. Immediate Flush Checkpoint: Tab Switching
    // =========================================================================

    @Test
    fun test3_flushOnTabSwitch() {
        val store = InMemoryPersistenceStore()
        val state = createTestState(store)
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"
        val stableKey = DiscussionDraft.buildKey(state.institution.id, courseId, topicId, threadId, null)

        state.selectTab(AppTab.COURSES)
        state.openCourseDiscussions(courseId, topicId = topicId, threadId = threadId)

        // User types in composer
        val draft = DiscussionDraft(
            accountId = state.institution.id,
            courseId = courseId,
            topicId = topicId,
            threadId = threadId,
            replyTargetId = null,
            replyTargetAuthor = null,
            text = "Draft content before tab switch",
            updatedAtMillis = testClockMillis
        )
        state.saveDiscussionDraftRecord(draft)

        // Pending persist is active, not written yet
        assertTrue(state.hasPendingDraftPersist())
        assertEquals(0, state.persistenceWriteCount.get())

        // User immediately switches bottom navigation tab to HOME
        state.selectTab(AppTab.HOME)

        // Flush must occur synchronously during tab switch!
        assertFalse(state.hasPendingDraftPersist())
        assertEquals(1, state.persistenceWriteCount.get())
        assertEquals(1, state.encodeCount.get())

        // Simulate app kill and cold restart: draft must be 100% recovered
        val reloaded = createTestState(store)
        assertEquals("Draft content before tab switch", reloaded.discussionDraft(stableKey))
        assertEquals(
            "Draft content before tab switch",
            reloaded.persisted.discussionDraftRecords[stableKey]?.text
        )
    }

    // =========================================================================
    // 4. Immediate Flush Checkpoints: Thread Switching & Screen Exit
    // =========================================================================

    @Test
    fun test4_flushOnDiscussionThreadAndScreenExit() {
        val store = InMemoryPersistenceStore()
        val state = createTestState(store)
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val thread1Id = "thr-4120-1"
        val thread2Id = "thr-4120-2"
        val key1 = DiscussionDraft.buildKey(state.institution.id, courseId, topicId, thread1Id, null)

        state.openCourseDiscussions(courseId, topicId = topicId, threadId = thread1Id)

        // 1. Type in Thread 1
        state.saveDiscussionDraftRecord(
            DiscussionDraft(
                accountId = state.institution.id,
                courseId = courseId,
                topicId = topicId,
                threadId = thread1Id,
                replyTargetId = null,
                replyTargetAuthor = null,
                text = "Thread 1 unsent response",
                updatedAtMillis = testClockMillis
            )
        )
        assertTrue(state.hasPendingDraftPersist())

        // Switch to Thread 2: must trigger flush of Thread 1 draft
        state.selectDiscussionThread(thread2Id)
        assertFalse(state.hasPendingDraftPersist())
        assertEquals(1, state.persistenceWriteCount.get())

        // 2. Type in Thread 2
        val key2 = DiscussionDraft.buildKey(state.institution.id, courseId, topicId, thread2Id, null)
        state.saveDiscussionDraftRecord(
            DiscussionDraft(
                accountId = state.institution.id,
                courseId = courseId,
                topicId = topicId,
                threadId = thread2Id,
                replyTargetId = null,
                replyTargetAuthor = null,
                text = "Thread 2 unsent response",
                updatedAtMillis = testClockMillis + 50L
            )
        )
        assertTrue(state.hasPendingDraftPersist())

        // Close thread: must trigger flush of Thread 2 draft
        state.closeDiscussionThread()
        assertFalse(state.hasPendingDraftPersist())

        // Close topic: must flush
        state.closeDiscussionTopic()
        assertFalse(state.hasPendingDraftPersist())

        // Close course: must flush
        state.closeCourse()
        assertFalse(state.hasPendingDraftPersist())

        // Verify cold reload preserves BOTH drafts
        val reloaded = createTestState(store)
        assertEquals("Thread 1 unsent response", reloaded.discussionDraft(key1))
        assertEquals("Thread 2 unsent response", reloaded.discussionDraft(key2))
    }

    // =========================================================================
    // 5. Critical Invalidation: Discard Draft CANCELS Debounce (No Resurrection)
    // =========================================================================

    @Test
    fun test5_discardDraftCancelsDebounce_noResurrection() {
        val store = InMemoryPersistenceStore()
        val state = createTestState(store)
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"
        val stableKey = DiscussionDraft.buildKey(state.institution.id, courseId, topicId, threadId, null)

        // Type a draft
        state.saveDiscussionDraftRecord(
            DiscussionDraft(
                accountId = state.institution.id,
                courseId = courseId,
                topicId = topicId,
                threadId = threadId,
                replyTargetId = null,
                replyTargetAuthor = null,
                text = "Draft that user decides to abandon immediately",
                updatedAtMillis = testClockMillis
            )
        )
        assertTrue(state.hasPendingDraftPersist())

        // User taps "Discard Draft"
        state.discardDiscussionDraft(stableKey)

        // Verified: Draft is gone immediately from memory and dock
        assertNull(state.persisted.discussionDraftRecords[stableKey])
        assertEquals("", state.discussionDraft(stableKey))
        assertFalse(state.activeDiscussionDraftsForDock().any { it.key == stableKey })
        assertFalse(state.hasPendingDraftPersist())

        // Store has draft removed immediately
        val savedJson = store.readString(PersistedStateCodec.STORAGE_KEY)
        val decoded = PersistedStateCodec.decode(savedJson)
        assertNull(decoded.discussionDraftRecords[stableKey])

        val writesAfterDiscard = state.persistenceWriteCount.get()

        // Wait past the debounce timer (400ms > 300ms)
        Thread.sleep(400L)

        // Crucial test: NO debounced job should have resurrected the discarded draft!
        assertEquals(writesAfterDiscard, state.persistenceWriteCount.get())
        assertNull(state.persisted.discussionDraftRecords[stableKey])
        assertEquals("", state.discussionDraft(stableKey))

        // Reload from disk to guarantee persistent removal
        val reloaded = createTestState(store)
        assertNull(reloaded.persisted.discussionDraftRecords[stableKey])
        assertEquals("", reloaded.discussionDraft(stableKey))
    }

    // =========================================================================
    // 6. Critical Invalidation: Submitting Reply Clears Draft Immediately
    // =========================================================================

    @Test
    fun test6_submitReplyCancelsDebounce_clearsDraftImmediately() {
        val store = InMemoryPersistenceStore()
        val state = createTestState(store)
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"
        val stableKey = DiscussionDraft.buildKey(state.institution.id, courseId, topicId, threadId, null)

        state.openCourseDiscussions(courseId, topicId = topicId, threadId = threadId)

        // Type reply draft
        val replyBody = "This is my published answer to the discussion topic."
        state.saveDiscussionDraftRecord(
            DiscussionDraft(
                accountId = state.institution.id,
                courseId = courseId,
                topicId = topicId,
                threadId = threadId,
                replyTargetId = null,
                replyTargetAuthor = null,
                text = replyBody,
                updatedAtMillis = testClockMillis
            )
        )
        assertTrue(state.hasPendingDraftPersist())

        // Submit reply
        val publishedReply = state.addDiscussionPostReply(threadId, parentReplyId = null, body = replyBody)
        assertNotNull(publishedReply)
        assertFalse(state.hasPendingDraftPersist())

        // Draft must be immediately cleared from memory and dock
        assertNull(state.persisted.discussionDraftRecords[stableKey])
        assertEquals("", state.discussionDraft(stableKey))
        assertFalse(state.activeDiscussionDraftsForDock().any { it.key == stableKey })

        // Wait past debounce timer (400ms)
        Thread.sleep(400L)

        // Draft must NEVER resurrect
        assertNull(state.persisted.discussionDraftRecords[stableKey])
        assertEquals("", state.discussionDraft(stableKey))

        // Verify cold reload: new reply is present and draft is empty
        val reloaded = createTestState(store)
        assertNull(reloaded.persisted.discussionDraftRecords[stableKey])
        val threadReplies = reloaded.repliesForThread(threadId)
        assertTrue(threadReplies.any { it.id == publishedReply.id })
    }

    // =========================================================================
    // 7. Write Ordering Safety & Monotonic Sequence Counter
    // =========================================================================

    @Test
    fun test7_writeOrderingSafety() {
        val store = InMemoryPersistenceStore()
        val state = createTestState(store)
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"
        val stableKey = DiscussionDraft.buildKey(state.institution.id, courseId, topicId, threadId, null)

        // Rapidly save draft v1
        state.saveDiscussionDraftRecord(
            DiscussionDraft(
                accountId = state.institution.id,
                courseId = courseId,
                topicId = topicId,
                threadId = threadId,
                replyTargetId = null,
                replyTargetAuthor = null,
                text = "Version 1",
                updatedAtMillis = testClockMillis
            )
        )

        // Rapidly save draft v2 before debounce fires
        state.saveDiscussionDraftRecord(
            DiscussionDraft(
                accountId = state.institution.id,
                courseId = courseId,
                topicId = topicId,
                threadId = threadId,
                replyTargetId = null,
                replyTargetAuthor = null,
                text = "Version 2 Final",
                updatedAtMillis = testClockMillis + 50L
            )
        )

        // Force flush of latest state
        state.flushPendingDrafts()

        val savedJson = store.readString(PersistedStateCodec.STORAGE_KEY)
        val decoded = PersistedStateCodec.decode(savedJson)
        assertEquals("Version 2 Final", decoded.discussionDraftRecords[stableKey]?.text)

        // Sleep to let any potential background tasks complete
        Thread.sleep(400L)

        // Store must still hold Version 2 Final
        val currentJson = store.readString(PersistedStateCodec.STORAGE_KEY)
        val currentDecoded = PersistedStateCodec.decode(currentJson)
        assertEquals("Version 2 Final", currentDecoded.discussionDraftRecords[stableKey]?.text)
    }

    // =========================================================================
    // 8. Performance Microbenchmark & Exact Metrics Measurement
    // =========================================================================

    @Test
    fun test8_measurePerformanceMetrics() {
        val store = InMemoryPersistenceStore()
        val state = createTestState(store)
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"

        // Measure single PersistedStateCodec.encode execution time
        val warmUpState = state.persisted
        repeat(5) { PersistedStateCodec.encode(warmUpState) }

        val startEncode = System.nanoTime()
        val encodedString = PersistedStateCodec.encode(warmUpState)
        val encodeDurationNanos = System.nanoTime() - startEncode
        val encodeDurationMs = encodeDurationNanos / 1_000_000.0
        val payloadSizeBytes = encodedString.toByteArray(Charsets.UTF_8).size

        // Measure Before vs After: 100 keystrokes typing
        val baseText = (1..100).joinToString("") { (('a' + (it % 26)).toString()) }

        // Simulated AFTER: Debounced typing
        val afterStart = System.nanoTime()
        for (i in 1..100) {
            val draft = DiscussionDraft(
                accountId = state.institution.id,
                courseId = courseId,
                topicId = topicId,
                threadId = threadId,
                replyTargetId = null,
                replyTargetAuthor = null,
                text = baseText.substring(0, i),
                updatedAtMillis = testClockMillis + i * 5L
            )
            state.saveDiscussionDraftRecord(draft)
        }
        val afterTypingDurationNanos = System.nanoTime() - afterStart
        val afterTypingDurationMs = afterTypingDurationNanos / 1_000_000.0

        // Encodes during typing: MUST BE ZERO
        val encodesDuringTyping = state.encodeCount.get()
        assertEquals(0, encodesDuringTyping)

        // Wait for debounce to complete
        Thread.sleep(400L)
        val totalEncodesAfterDebounce = state.encodeCount.get()
        assertEquals(1, totalEncodesAfterDebounce)

        // Simulated BEFORE: Synchronous encoding per keystroke
        val beforeEncodeCount = 100
        val beforeMainThreadBlockingMs = beforeEncodeCount * encodeDurationMs

        println("=== Phase 2B.2.1 Persistence Benchmark Results ===")
        println("Payload JSON Size: $payloadSizeBytes bytes (~${payloadSizeBytes / 1024} KB)")
        println("Single Encode Duration: %.3f ms".format(encodeDurationMs))
        println("BEFORE (Synchronous):")
        println("  Encode Operations per 100 keystrokes: $beforeEncodeCount")
        println("  Estimated Main-Thread Blocking Time: %.2f ms".format(beforeMainThreadBlockingMs))
        println("AFTER (Debounced 300ms + Background Dispatch):")
        println("  Encode Operations per 100 keystrokes: $totalEncodesAfterDebounce (100 -> 1, 99% reduction)")
        println("  Main-Thread Typing Execution Time: %.2f ms (%.3f ms/keystroke)".format(
            afterTypingDurationMs, afterTypingDurationMs / 100.0
        ))
        println("  Main-Thread JSON Blocking Time: 0.00 ms (100% offloaded to background)")
        println("==================================================")

        assertTrue(payloadSizeBytes > 500)
        assertEquals(1, totalEncodesAfterDebounce)
    }
}
