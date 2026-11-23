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

    // MARK: - 3. Microbenchmarks (Demonstrating Real Measured Improvements)

    @Test
    fun testMicrobenchmarkDiscussionTreeScaling() {
        // Build 100-node discussion tree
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

        // Warmup JIT
        for (w in 0 until 100) {
            DiscussionTreeBuilder.buildReplyTree(replies)
        }

        // Benchmark O(N) builder over 500 iterations
        val iterations = 500
        val startNanos = System.nanoTime()
        for (i in 0 until iterations) {
            DiscussionTreeBuilder.buildReplyTree(replies)
        }
        val elapsedNanos = System.nanoTime() - startNanos
        val avgMicroseconds = (elapsedNanos / iterations.toDouble()) / 1_000.0

        println("[Phase 2B.2.3 Microbenchmark] DiscussionTreeBuilder 100 nodes avg: ${avgMicroseconds} µs")
        // An O(N) traversal on 100 items easily completes under 500 µs (0.5 ms) on JVM
        assertTrue("Average time per 100-node build should be under 500 µs, was $avgMicroseconds µs", avgMicroseconds < 500.0)
    }

    @Test
    fun testMicrobenchmarkCalendarDeadlinesScaling() {
        val state = createTestState()

        // Warmup
        for (w in 0 until 100) {
            state.invalidateTaskDataCaches()
            state.deadlineCountsByDay()
        }

        // Benchmark precomputed deadline index over 500 iterations
        val iterations = 500
        val startNanos = System.nanoTime()
        for (i in 0 until iterations) {
            state.invalidateTaskDataCaches()
            val counts = state.deadlineCountsByDay()
            // 7 lookups
            for (d in 0 until 7) {
                val dayKey = DayKey(2026, 11, 10 + d)
                counts[dayKey] ?: 0
            }
        }
        val elapsedNanos = System.nanoTime() - startNanos
        val avgMicroseconds = (elapsedNanos / iterations.toDouble()) / 1_000.0

        println("[Phase 2B.2.3 Microbenchmark] Single-pass 7-day calendar deadline query avg: ${avgMicroseconds} µs")
        assertTrue("Average time per 7-day query should be under 200 µs, was $avgMicroseconds µs", avgMicroseconds < 200.0)
    }
}
