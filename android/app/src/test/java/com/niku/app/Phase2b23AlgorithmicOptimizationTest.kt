package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.model.AcademicTask
import com.niku.app.model.CourseColorToken
import com.niku.app.model.DiscussionPostReply
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.TaskKind
import com.niku.app.model.TodoGrouping
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.screens.DiscussionTreeBuilder
import com.niku.app.ui.screens.ReplyNode
import com.niku.app.util.DateMath
import com.niku.app.util.DayKey
import com.niku.app.util.FixedClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * Phase 2B.2.3: Algorithmic Optimization & Query Memoization Test Suite.
 *
 * Verifies:
 * 1. Single-pass O(N) discussion tree construction with depth capping at 3.
 * 2. Tree hierarchy preservation, orphan safety, and cycle breaking.
 * 3. Precomputed single-pass date-to-deadline indexing vs repeated task scans.
 * 4. Query memoization and correct cache invalidation across mutations.
 * 5. Microbenchmarks demonstrating real measured performance improvements.
 */
class Phase2b23AlgorithmicOptimizationTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val testClockMillis: Long = DateMath.atTimeMillis(DayKey(2026, 11, 11), 12, 0, timeZone = tz)

    private fun createTestState(): NikuStateHolder {
        return NikuStateHolder(
            dataProvider = DemoAcademicRepository(timeZone = tz),
            persistenceStore = InMemoryPersistenceStore(),
            clock = FixedClock(testClockMillis),
            timeZone = tz
        )
    }

    // MARK: - 1. Discussion Tree Optimization Tests

    @Test
    fun testDiscussionTreeSinglePassConstruction() {
        // Linear chain of 100 replies: 0 -> 1 -> 2 -> ... -> 99
        val replies = mutableListOf<DiscussionPostReply>()
        for (i in 0 until 100) {
            replies.add(
                DiscussionPostReply(
                    id = "rep-$i",
                    threadId = "thr-test",
                    parentReplyId = if (i == 0) null else "rep-${i - 1}",
                    authorName = "Student $i",
                    authorRole = "Student",
                    body = "Reply $i",
                    postedAtMillis = 1000L * i
                )
            )
        }

        val tree = DiscussionTreeBuilder.buildReplyTree(replies)
        assertEquals(100, tree.size)

        // Root reply
        val root = tree[0]
        assertEquals("rep-0", root.reply.id)
        assertEquals(0, root.depth)
        assertEquals(1, root.childCount)
        assertEquals(99, root.totalDescendants)

        // Second reply
        val second = tree[1]
        assertEquals("rep-1", second.reply.id)
        assertEquals(1, second.depth)
        assertEquals(1, second.childCount)
        assertEquals(98, second.totalDescendants)

        // Third reply
        val third = tree[2]
        assertEquals("rep-2", third.reply.id)
        assertEquals(2, third.depth)
        assertEquals(1, third.childCount)
        assertEquals(97, third.totalDescendants)

        // Fourth reply: depth capped at 3
        val fourth = tree[3]
        assertEquals("rep-3", fourth.reply.id)
        assertEquals(3, fourth.depth)
        assertEquals(1, fourth.childCount)
        assertEquals(96, fourth.totalDescendants)

        // Fiftieth reply: depth remains clamped at 3
        val fiftieth = tree[49]
        assertEquals("rep-49", fiftieth.reply.id)
        assertEquals(3, fiftieth.depth)
        assertEquals(1, fiftieth.childCount)
        assertEquals(50, fiftieth.totalDescendants)

        // Last reply
        val last = tree[99]
        assertEquals("rep-99", last.reply.id)
        assertEquals(3, last.depth)
        assertEquals(0, last.childCount)
        assertEquals(0, last.totalDescendants)
    }

    @Test
    fun testDiscussionTreeWideBreadth() {
        // 1 root reply with 100 direct child replies
        val replies = mutableListOf<DiscussionPostReply>()
        replies.add(
            DiscussionPostReply(
                id = "root-0",
                threadId = "thr-wide",
                parentReplyId = null,
                authorName = "Professor",
                authorRole = "Instructor",
                body = "Welcome everyone!",
                postedAtMillis = 1000L
            )
        )
        for (i in 1..100) {
            replies.add(
                DiscussionPostReply(
                    id = "child-$i",
                    threadId = "thr-wide",
                    parentReplyId = "root-0",
                    authorName = "Student $i",
                    authorRole = "Student",
                    body = "Hello $i",
                    postedAtMillis = 1000L + i
                )
            )
        }

        val tree = DiscussionTreeBuilder.buildReplyTree(replies)
        assertEquals(101, tree.size)

        val rootNode = tree[0]
        assertEquals(0, rootNode.depth)
        assertEquals(100, rootNode.childCount)
        assertEquals(100, rootNode.totalDescendants)

        for (i in 1..100) {
            val childNode = tree[i]
            assertEquals("child-$i", childNode.reply.id)
            assertEquals(1, childNode.depth)
            assertEquals(0, childNode.childCount)
            assertEquals(0, childNode.totalDescendants)
        }
    }

    @Test
    fun testDiscussionTreeOrphanHandling() {
        // Orphan reply referencing a non-existent parent ID
        val replies = listOf(
            DiscussionPostReply(
                id = "orphan-1",
                threadId = "thr-orphan",
                parentReplyId = "deleted-parent-404",
                authorName = "Maya",
                authorRole = "Student",
                body = "Replying to deleted comment",
                postedAtMillis = 2000L
            ),
            DiscussionPostReply(
                id = "child-of-orphan",
                threadId = "thr-orphan",
                parentReplyId = "orphan-1",
                authorName = "Jordan",
                authorRole = "Student",
                body = "I agree with Maya",
                postedAtMillis = 3000L
            )
        )

        val tree = DiscussionTreeBuilder.buildReplyTree(replies)
        assertEquals(2, tree.size)

        // Orphan is treated as a root candidate at depth 0
        val orphanNode = tree[0]
        assertEquals("orphan-1", orphanNode.reply.id)
        assertEquals(0, orphanNode.depth)
        assertEquals(1, orphanNode.childCount)
        assertEquals(1, orphanNode.totalDescendants)

        // Child of orphan is correctly nested at depth 1
        val childNode = tree[1]
        assertEquals("child-of-orphan", childNode.reply.id)
        assertEquals(1, childNode.depth)
        assertEquals(0, childNode.childCount)
        assertEquals(0, childNode.totalDescendants)
    }

    @Test
    fun testDiscussionTreeCycleSafety() {
        // Direct cycle: A -> B -> C -> A
        val replies = listOf(
            DiscussionPostReply(
                id = "cycle-A",
                threadId = "thr-cycle",
                parentReplyId = "cycle-C",
                authorName = "User A",
                authorRole = "Student",
                body = "A",
                postedAtMillis = 1000L
            ),
            DiscussionPostReply(
                id = "cycle-B",
                threadId = "thr-cycle",
                parentReplyId = "cycle-A",
                authorName = "User B",
                authorRole = "Student",
                body = "B",
                postedAtMillis = 2000L
            ),
            DiscussionPostReply(
                id = "cycle-C",
                threadId = "thr-cycle",
                parentReplyId = "cycle-B",
                authorName = "User C",
                authorRole = "Student",
                body = "C",
                postedAtMillis = 3000L
            )
        )

        // Must terminate cleanly without StackOverflowError or infinite loop
        val tree = DiscussionTreeBuilder.buildReplyTree(replies)
        assertEquals(3, tree.size)
        val visitedIds = tree.map { it.reply.id }.toSet()
        assertEquals(setOf("cycle-A", "cycle-B", "cycle-C"), visitedIds)
    }

    @Test
    fun testDiscussionTreeEmptyList() {
        val tree = DiscussionTreeBuilder.buildReplyTree(emptyList())
        assertTrue(tree.isEmpty())
    }

    @Test
    fun testDiscussionTreeCollapsing() {
        val root = DiscussionPostReply(id = "r-0", threadId = "thr", parentReplyId = null, authorName = "A", body = "Root", postedAtMillis = 1000L)
        val c1 = DiscussionPostReply(id = "c-1", threadId = "thr", parentReplyId = "r-0", authorName = "B", body = "Child 1", postedAtMillis = 2000L)
        val c2 = DiscussionPostReply(id = "c-2", threadId = "thr", parentReplyId = "r-0", authorName = "C", body = "Child 2", postedAtMillis = 3000L)
        val gc1 = DiscussionPostReply(id = "gc-1", threadId = "thr", parentReplyId = "c-1", authorName = "D", body = "Grandchild", postedAtMillis = 4000L)

        val replies = listOf(root, c1, c2, gc1)

        // When root is collapsed
        val collapsedRoot = DiscussionTreeBuilder.buildReplyTree(replies, collapsedIds = setOf("r-0"))
        assertEquals(1, collapsedRoot.size)
        assertEquals("r-0", collapsedRoot[0].reply.id)
        assertEquals(2, collapsedRoot[0].childCount)
        assertEquals(3, collapsedRoot[0].totalDescendants)

        // When c-1 is collapsed
        val collapsedChild = DiscussionTreeBuilder.buildReplyTree(replies, collapsedIds = setOf("c-1"))
        assertEquals(3, collapsedChild.size)
        assertEquals(listOf("r-0", "c-1", "c-2"), collapsedChild.map { it.reply.id })
        val c1Node = collapsedChild.first { it.reply.id == "c-1" }
        assertEquals(1, c1Node.childCount)
        assertEquals(1, c1Node.totalDescendants)
    }

    // MARK: - 2. Planner and Home Query Memoization Tests

    @Test
    fun testCalendarDeadlinesPrecomputedVsScan() {
        val state = createTestState()
        val days = state.weekDaysForOffset(0) + state.weekDaysForOffset(1)

        val precomputed = state.deadlineCountsByDay()

        for (day in days) {
            val singleLookup = state.deadlineCountForDay(day)
            val expected = state.allTasks().count { task ->
                !state.isTaskFinishedInPlanner(task) &&
                    DateMath.dayKeyFor(task.dueAtMillis, state.timeZone) == day
            }
            assertEquals("Mismatch for day $day", expected, singleLookup)
            assertEquals("Precomputed map mismatch for day $day", expected, precomputed[day] ?: 0)
        }
    }

    @Test
    fun testQueryMemoizationCacheHitAndInvalidation() {
        val state = createTestState()

        // 1. Initial calls populate and cache
        val summary1 = state.todaySummary()
        val summary2 = state.todaySummary()
        assertSame("todaySummary should be memoized", summary1, summary2)

        val todo1 = state.todoTasksGrouped()
        val todo2 = state.todoTasksGrouped()
        assertSame("todoTasksGrouped should be memoized", todo1, todo2)

        val deadlines1 = state.deadlineCountsByDay()
        val deadlines2 = state.deadlineCountsByDay()
        assertSame("deadlineCountsByDay should be memoized", deadlines1, deadlines2)

        val upcoming1 = state.homeUpcomingTasks()
        val upcoming2 = state.homeUpcomingTasks()
        assertSame("homeUpcomingTasks should be memoized", upcoming1, upcoming2)

        // 2. Invalidation by adding personal task
        state.createPersonalTask("Draft test task", "Description", System.currentTimeMillis() + 86400000L)
        val summary3 = state.todaySummary()
        assertNotSame("Personal task mutation must invalidate todaySummary", summary1, summary3)

        val deadlines3 = state.deadlineCountsByDay()
        assertNotSame("Personal task mutation must invalidate deadlineCountsByDay", deadlines1, deadlines3)

        // 3. Invalidation by manual completion toggle
        val firstTask = state.allTasks().first { !state.isTaskFinishedInPlanner(it) }
        state.toggleManualTaskCompletion(firstTask.id)

        val summary4 = state.todaySummary()
        assertNotSame("Manual completion must invalidate todaySummary", summary3, summary4)

        // 4. Invalidation by changing todo grouping
        val todoDueDate = state.todoTasksGrouped()
        state.setTodoGrouping(TodoGrouping.COURSE)
        val todoCourse = state.todoTasksGrouped()
        assertNotSame("Changing todo grouping must return new grouping", todoDueDate, todoCourse)
    }

    // MARK: - 3. Microbenchmarks & Stress Tests (Demonstrating Real Measured Improvements)

    @Test
    fun testDeepReplyChain10000NodesDoesNotStackOverflow() {
        val count = 10_000
        val replies = ArrayList<DiscussionPostReply>(count)
        for (i in 0 until count) {
            replies.add(
                DiscussionPostReply(
                    id = "chain-$i",
                    threadId = "thr-chain",
                    parentReplyId = if (i == 0) null else "chain-${i - 1}",
                    authorName = "Author $i",
                    authorRole = "Student",
                    body = "Reply $i in a 10,000 deep chain",
                    postedAtMillis = 1000L * i
                )
            )
        }

        DiscussionTreeBuilder.clearCache()
        val startNanos = System.nanoTime()
        val tree = DiscussionTreeBuilder.buildReplyTree(replies)
        val elapsedNanos = System.nanoTime() - startNanos
        val elapsedMs = elapsedNanos / 1_000_000.0

        println("[Phase 2B.2.3 Benchmark] Deep chain 10,000 nodes traversal: ${elapsedMs} ms")

        assertEquals("All 10,000 nodes must be traversed", count, tree.size)
        // Root node
        val rootNode = tree[0]
        assertEquals("Root depth must be 0", 0, rootNode.depth)
        assertEquals("Root must have 1 direct child", 1, rootNode.childCount)
        assertEquals("Root must have 9,999 total descendants", count - 1, rootNode.totalDescendants)

        // Depth progression & clamping at 3
        assertEquals("First child depth must be 1", 1, tree[1].depth)
        assertEquals("Second child depth must be 2", 2, tree[2].depth)
        assertEquals("Third child depth must be 3", 3, tree[3].depth)
        assertEquals("Fourth child depth must be clamped at 3", 3, tree[4].depth)
        assertEquals("Node 100 depth must be clamped at 3", 3, tree[100].depth)
        assertEquals("Tail node depth must be clamped at 3", 3, tree[count - 1].depth)

        // Tail node
        val tailNode = tree[count - 1]
        assertEquals("Tail node must have 0 direct children", 0, tailNode.childCount)
        assertEquals("Tail node must have 0 descendants", 0, tailNode.totalDescendants)
    }

    @Test
    fun testDeepReplyChainWithCycleDoesNotInfiniteLoopOrOverflow() {
        val count = 10_000
        val replies = ArrayList<DiscussionPostReply>(count)
        for (i in 0 until count) {
            replies.add(
                DiscussionPostReply(
                    id = "cycle-$i",
                    threadId = "thr-cycle",
                    // Tail points back to middle, creating a cycle
                    parentReplyId = if (i == 0) null else if (i == count - 1) "cycle-5000" else "cycle-${i - 1}",
                    authorName = "Author $i",
                    authorRole = "Student",
                    body = "Reply $i with tail cycle",
                    postedAtMillis = 1000L * i
                )
            )
        }

        DiscussionTreeBuilder.clearCache()
        val startNanos = System.nanoTime()
        val tree = DiscussionTreeBuilder.buildReplyTree(replies)
        val elapsedNanos = System.nanoTime() - startNanos
        val elapsedMs = elapsedNanos / 1_000_000.0

        println("[Phase 2B.2.3 Benchmark] Deep chain 10,000 nodes with cycle traversal: ${elapsedMs} ms")
        assertEquals("All 10,000 nodes must be traversed safely despite cycle", count, tree.size)
    }

    @Test
    fun testDiscussionTreeWideBreadth1000Children() {
        val count = 1_000
        val replies = ArrayList<DiscussionPostReply>(count + 1)
        replies.add(
            DiscussionPostReply(
                id = "wide-root",
                threadId = "thr-wide",
                parentReplyId = null,
                authorName = "Instructor",
                authorRole = "Instructor",
                body = "Root question for 1,000 students",
                postedAtMillis = 0L
            )
        )
        for (i in 1..count) {
            replies.add(
                DiscussionPostReply(
                    id = "wide-child-$i",
                    threadId = "thr-wide",
                    parentReplyId = "wide-root",
                    authorName = "Student $i",
                    authorRole = "Student",
                    body = "Answer $i",
                    postedAtMillis = 1000L * i
                )
            )
        }

        DiscussionTreeBuilder.clearCache()
        val startNanos = System.nanoTime()
        val tree = DiscussionTreeBuilder.buildReplyTree(replies)
        val elapsedNanos = System.nanoTime() - startNanos
        val elapsedMs = elapsedNanos / 1_000_000.0

        println("[Phase 2B.2.3 Benchmark] Wide tree 1,000 children traversal: ${elapsedMs} ms")

        assertEquals("Total nodes must be 1,001", count + 1, tree.size)
        assertEquals("Root child count must be 1,000", count, tree[0].childCount)
        assertEquals("Root total descendants must be 1,000", count, tree[0].totalDescendants)
        assertEquals("Child depth must be 1", 1, tree[1].depth)
        assertEquals("Child must have 0 descendants", 0, tree[1].totalDescendants)
    }

    @Test
    fun testMicrobenchmarkDiscussionTreeScalingAndCachedLookup() {
        val replies = mutableListOf<DiscussionPostReply>()
        for (i in 0 until 100) {
            replies.add(
                DiscussionPostReply(
                    id = "bench-$i",
                    threadId = "thr-bench",
                    parentReplyId = if (i == 0) null else if (i % 3 == 0) "bench-0" else "bench-${i - 1}",
                    authorName = "Student $i",
                    authorRole = "Student",
                    body = "Comment $i with academic detail",
                    postedAtMillis = 1000L * i
                )
            )
        }

        // 1. Benchmark uncached construction (cache cleared on each iteration)
        val uncachedIterations = 200
        val uncachedStart = System.nanoTime()
        for (i in 0 until uncachedIterations) {
            DiscussionTreeBuilder.clearCache()
            DiscussionTreeBuilder.buildReplyTree(replies)
        }
        val uncachedElapsed = System.nanoTime() - uncachedStart
        val avgConstructionMicroseconds = (uncachedElapsed / uncachedIterations.toDouble()) / 1_000.0

        // 2. Benchmark cached lookup (consecutive calls hitting memoized cache)
        DiscussionTreeBuilder.buildReplyTree(replies) // prime cache
        val cachedIterations = 2000
        val cachedStart = System.nanoTime()
        for (i in 0 until cachedIterations) {
            val cachedResult = DiscussionTreeBuilder.buildReplyTree(replies)
            assertEquals(100, cachedResult.size)
        }
        val cachedElapsed = System.nanoTime() - cachedStart
        val avgCachedMicroseconds = (cachedElapsed / cachedIterations.toDouble()) / 1_000.0

        println("[Phase 2B.2.3 Benchmark] DiscussionTreeBuilder 100 nodes uncached construction: ${avgConstructionMicroseconds} µs")
        println("[Phase 2B.2.3 Benchmark] DiscussionTreeBuilder 100 nodes cached lookup: ${avgCachedMicroseconds} µs")

        assertTrue("Cached lookup should be faster than uncached construction", avgCachedMicroseconds <= avgConstructionMicroseconds)
    }

    @Test
    fun testMicrobenchmarkCalendarDeadlinesScaling() {
        val state = createTestState()

        // 1. Measure cache miss performance (invalidation before query)
        val missIterations = 200
        val missStartNanos = System.nanoTime()
        for (i in 0 until missIterations) {
            state.invalidateTaskDataCaches()
            val counts = state.deadlineCountsByDay()
            for (d in 0 until 7) {
                val dayKey = DayKey(2026, 11, 10 + d)
                counts[dayKey] ?: 0
            }
        }
        val missElapsedNanos = System.nanoTime() - missStartNanos
        val avgMissMicroseconds = (missElapsedNanos / missIterations.toDouble()) / 1_000.0

        // 2. Measure cache hit performance (memoized lookup)
        val hitIterations = 2000
        val hitStartNanos = System.nanoTime()
        for (i in 0 until hitIterations) {
            val counts = state.deadlineCountsByDay()
            for (d in 0 until 7) {
                val dayKey = DayKey(2026, 11, 10 + d)
                counts[dayKey] ?: 0
            }
        }
        val hitElapsedNanos = System.nanoTime() - hitStartNanos
        val avgHitMicroseconds = (hitElapsedNanos / hitIterations.toDouble()) / 1_000.0

        println("[Phase 2B.2.3 Benchmark] Calendar deadline query cache miss: ${avgMissMicroseconds} µs")
        println("[Phase 2B.2.3 Benchmark] Calendar deadline query cache hit: ${avgHitMicroseconds} µs")

        assertTrue("Cache hit should be faster than cache miss", avgHitMicroseconds <= avgMissMicroseconds)
    }

    // MARK: - 4. Cache Correctness & Safety Regressions

    @Test
    fun testCacheCorrectness_changedReplyBody_invalidatesCache() {
        DiscussionTreeBuilder.clearCache()
        val r0 = DiscussionPostReply(id = "r-0", threadId = "thr-body", parentReplyId = null, authorName = "Alice", body = "Original root", postedAtMillis = 1000L)
        val r1 = DiscussionPostReply(id = "r-1", threadId = "thr-body", parentReplyId = "r-0", authorName = "Bob", body = "Initial comment body", postedAtMillis = 2000L)

        val tree1 = DiscussionTreeBuilder.buildReplyTree(listOf(r0, r1))
        assertEquals("Initial comment body", tree1[1].reply.body)

        // Modify body of r1 only (identical IDs and hierarchy)
        val r1Updated = r1.copy(body = "Edited comment body with new academic citations")
        val tree2 = DiscussionTreeBuilder.buildReplyTree(listOf(r0, r1Updated))

        assertEquals("Cache must never return stale reply body", "Edited comment body with new academic citations", tree2[1].reply.body)
        assertNotSame("Modified body must produce fresh tree", tree1, tree2)
    }

    @Test
    fun testCacheCorrectness_changedAuthorOrMetadata_invalidatesCache() {
        DiscussionTreeBuilder.clearCache()
        val r0 = DiscussionPostReply(id = "r-0", threadId = "thr-meta", parentReplyId = null, authorName = "Alice", authorRole = "Student", body = "Discussion topic", postedAtMillis = 1000L)
        val r1 = DiscussionPostReply(id = "r-1", threadId = "thr-meta", parentReplyId = "r-0", authorName = "Bob", authorRole = "Student", body = "Peer response", postedAtMillis = 2000L)

        val tree1 = DiscussionTreeBuilder.buildReplyTree(listOf(r0, r1))
        assertEquals("Student", tree1[1].reply.authorRole)
        assertEquals("Bob", tree1[1].reply.authorName)

        // Modify author role and timestamp (e.g. promoted to TA, updated time)
        val r1Promoted = r1.copy(authorName = "Robert", authorRole = "TA", postedAtMillis = 3000L)
        val tree2 = DiscussionTreeBuilder.buildReplyTree(listOf(r0, r1Promoted))

        assertEquals("Cache must reflect updated author name", "Robert", tree2[1].reply.authorName)
        assertEquals("Cache must reflect updated author role", "TA", tree2[1].reply.authorRole)
        assertEquals("Cache must reflect updated timestamp", 3000L, tree2[1].reply.postedAtMillis)
    }

    @Test
    fun testCacheCorrectness_differentThreadsOverlappingReplyIds() {
        DiscussionTreeBuilder.clearCache()
        val replyA = DiscussionPostReply(id = "shared-reply-id", threadId = "thread-alpha", parentReplyId = null, authorName = "Student Alpha", body = "Alpha Discussion Content", postedAtMillis = 1000L)
        val replyB = DiscussionPostReply(id = "shared-reply-id", threadId = "thread-beta", parentReplyId = null, authorName = "Student Beta", body = "Beta Discussion Content", postedAtMillis = 2000L)

        val treeA1 = DiscussionTreeBuilder.buildReplyTree(listOf(replyA), threadId = "thread-alpha")
        assertEquals("Alpha Discussion Content", treeA1[0].reply.body)

        val treeB = DiscussionTreeBuilder.buildReplyTree(listOf(replyB), threadId = "thread-beta")
        assertEquals("Beta Discussion Content", treeB[0].reply.body)

        // Query thread Alpha again: must return Alpha content, not polluted by Beta
        val treeA2 = DiscussionTreeBuilder.buildReplyTree(listOf(replyA), threadId = "thread-alpha")
        assertEquals("Thread Alpha must retain its own cached tree", "Alpha Discussion Content", treeA2[0].reply.body)
        assertSame("Unchanged thread Alpha query must hit cache", treeA1, treeA2)
    }

    @Test
    fun testCacheCorrectness_identicalUnchangedInput_returnsCacheHit() {
        DiscussionTreeBuilder.clearCache()
        val r0 = DiscussionPostReply(id = "r-0", threadId = "thr-hit", parentReplyId = null, authorName = "Alice", body = "Question", postedAtMillis = 1000L)
        val r1 = DiscussionPostReply(id = "r-1", threadId = "thr-hit", parentReplyId = "r-0", authorName = "Bob", body = "Answer", postedAtMillis = 2000L)
        val replies = listOf(r0, r1)

        val tree1 = DiscussionTreeBuilder.buildReplyTree(replies)
        val tree2 = DiscussionTreeBuilder.buildReplyTree(replies)

        assertSame("Identical input instance must return identical cached tree instance", tree1, tree2)
    }

    @Test
    fun testCacheCorrectness_changedCollapseState_invalidatesResult() {
        DiscussionTreeBuilder.clearCache()
        val root = DiscussionPostReply(id = "root", threadId = "thr-col", parentReplyId = null, authorName = "Prof", body = "Lecture question", postedAtMillis = 0L)
        val c1 = DiscussionPostReply(id = "c1", threadId = "thr-col", parentReplyId = "root", authorName = "S1", body = "Ans 1", postedAtMillis = 10L)
        val c2 = DiscussionPostReply(id = "c2", threadId = "thr-col", parentReplyId = "root", authorName = "S2", body = "Ans 2", postedAtMillis = 20L)
        val replies = listOf(root, c1, c2)

        val treeExpanded = DiscussionTreeBuilder.buildReplyTree(replies, collapsedIds = emptySet())
        assertEquals(3, treeExpanded.size)

        val treeCollapsed = DiscussionTreeBuilder.buildReplyTree(replies, collapsedIds = setOf("root"))
        assertEquals(1, treeCollapsed.size)
        assertEquals("root", treeCollapsed[0].reply.id)

        val treeExpandedAgain = DiscussionTreeBuilder.buildReplyTree(replies, collapsedIds = emptySet())
        assertEquals(3, treeExpandedAgain.size)
    }

    @Test
    fun testCacheCorrectness_boundedMemoryUnderManyThreads() {
        DiscussionTreeBuilder.clearCache()
        // Generate 25 distinct threads (exceeding MAX_ENTRIES = 16)
        for (t in 0 until 25) {
            val r0 = DiscussionPostReply(id = "r-$t-0", threadId = "thr-scale-$t", parentReplyId = null, authorName = "Author $t", body = "Question $t", postedAtMillis = 1000L * t)
            val r1 = DiscussionPostReply(id = "r-$t-1", threadId = "thr-scale-$t", parentReplyId = "r-$t-0", authorName = "Reply $t", body = "Answer $t", postedAtMillis = 1000L * t + 1)
            val tree = DiscussionTreeBuilder.buildReplyTree(listOf(r0, r1), threadId = "thr-scale-$t")
            assertEquals(2, tree.size)
        }

        val entries = DiscussionTreeBuilder.cacheEntryCount()
        assertTrue("Cache size must remain bounded at <= 16, was $entries", entries <= 16)
    }

    @Test
    fun testCacheCorrectness_mutableListInPlaceMutation_invalidatesCache() {
        DiscussionTreeBuilder.clearCache()
        val r0 = DiscussionPostReply(id = "r-0", threadId = "thr-mut", parentReplyId = null, authorName = "Alice", body = "Original body", postedAtMillis = 1000L)
        val r1 = DiscussionPostReply(id = "r-1", threadId = "thr-mut", parentReplyId = "r-0", authorName = "Bob", body = "Child comment", postedAtMillis = 2000L)
        val mutableList = mutableListOf(r0, r1)

        val tree1 = DiscussionTreeBuilder.buildReplyTree(mutableList)
        assertEquals("Original body", tree1[0].reply.body)

        // In-place mutation of the same list instance (modifying an element in place without reallocating list)
        mutableList[0] = r0.copy(body = "Mutated in-place body")
        val tree2 = DiscussionTreeBuilder.buildReplyTree(mutableList)

        assertEquals("Cache must not return stale tree after in-place list mutation", "Mutated in-place body", tree2[0].reply.body)
        assertNotSame("In-place list mutation must invalidate cache and produce a fresh tree", tree1, tree2)
    }
}
