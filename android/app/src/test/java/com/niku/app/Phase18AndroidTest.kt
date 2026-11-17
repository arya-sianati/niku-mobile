package com.niku.app

import com.niku.app.data.DemoAcademicRepository
import com.niku.app.data.InMemoryPersistenceStore
import com.niku.app.model.Announcement
import com.niku.app.model.AnnouncementAttachment
import com.niku.app.model.ContentType
import com.niku.app.model.CourseColorToken
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.DiscussionDraft
import com.niku.app.model.MoreToolKind
import com.niku.app.model.ViewerItem
import com.niku.app.model.ViewerKind
import com.niku.app.state.AppTab
import com.niku.app.state.CourseSection
import com.niku.app.state.NikuStateHolder
import com.niku.app.ui.screens.VALENCE_NEWS_ATTACHMENT_ENDPOINT
import com.niku.app.ui.screens.VALENCE_NEWS_ENDPOINT
import com.niku.app.ui.viewers.extractYouTubeId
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

class Phase18AndroidTest {

    private val tz: TimeZone = TimeZone.getTimeZone("America/Chicago")
    private val testClockMillis: Long = DateMath.atTimeMillis(DayKey(2026, 11, 17), 10, 0, timeZone = tz)

    private fun createTestState(): NikuStateHolder {
        return NikuStateHolder(
            dataProvider = DemoAcademicRepository(timeZone = tz),
            persistenceStore = InMemoryPersistenceStore(),
            clock = FixedClock(testClockMillis),
            timeZone = tz
        )
    }

    // =========================================================================
    // 1. Full Announcements Experience: Data Models & Persistence
    // =========================================================================

    @Test
    fun test1_announcementModelExpansion() {
        val attachment = AnnouncementAttachment(
            id = "att-1",
            name = "Syllabus_Update.pdf",
            sizeBytes = 2048576L,
            type = "application/pdf",
            url = "https://demo.brightspace.test/files/att-1"
        )
        assertEquals("att-1", attachment.id)
        assertEquals("Syllabus_Update.pdf", attachment.name)
        assertEquals(2048576L, attachment.sizeBytes)
        assertEquals("application/pdf", attachment.type)
        assertEquals("https://demo.brightspace.test/files/att-1", attachment.url)

        val announcement = Announcement(
            id = "ann-1",
            courseId = "cs101",
            title = "Welcome to CS 101",
            body = "Welcome students! Please review the attached syllabus.",
            author = "Dr. Ada Lovelace",
            postedAtMillis = testClockMillis,
            bodyHtml = "<p>Welcome students! Please review the <strong>attached syllabus</strong>.</p>",
            attachments = listOf(attachment),
            authorRole = "Instructor",
            isRead = false,
            isPinned = true,
            isImportant = true
        )

        assertEquals("Welcome to CS 101", announcement.title)
        assertEquals("<p>Welcome students! Please review the <strong>attached syllabus</strong>.</p>", announcement.bodyHtml)
        assertEquals("Instructor", announcement.authorRole)
        assertFalse(announcement.isRead)
        assertTrue(announcement.isPinned)
        assertTrue(announcement.isImportant)
        assertEquals(1, announcement.attachments.size)
        assertEquals("Syllabus_Update.pdf", announcement.attachments.first().name)
    }

    @Test
    fun test2_moreToolKindAnnouncements() {
        // Verify CourseMoreToolKind.ANNOUNCEMENTS exists and MoreToolKind alias works
        val kind: MoreToolKind = CourseMoreToolKind.ANNOUNCEMENTS
        assertEquals(CourseMoreToolKind.ANNOUNCEMENTS, kind)
        assertEquals("ANNOUNCEMENTS", kind.name)
    }

    @Test
    fun test3_demoAnnouncementsRichVariety() {
        val repo = DemoAcademicRepository(timeZone = tz)
        val snapshot = repo.loadSnapshot(referenceNowMillis = testClockMillis)
        val announcements = snapshot.announcements

        assertTrue("Demo announcements must not be empty", announcements.isNotEmpty())

        // Check for plain text, HTML formatted, PDF attachment, image attachment, web resource, video links
        var hasHtml = false
        var hasPdf = false
        var hasImage = false
        var hasWebOrVideo = false

        announcements.forEach { ann ->
            if (!ann.bodyHtml.isNullOrBlank()) {
                hasHtml = true
            }
            ann.attachments.forEach { att ->
                val t = att.type.lowercase()
                if (t.contains("pdf")) hasPdf = true
                if (t.contains("image")) hasImage = true
                if (t.contains("video") || t.contains("youtube") || t.contains("html") || t.contains("web")) {
                    hasWebOrVideo = true
                }
            }
        }

        assertTrue("Must include rich HTML announcements", hasHtml)
        assertTrue("Must include PDF attachments", hasPdf)
        assertTrue("Must include image attachments", hasImage)
        assertTrue("Must include web resource or video link attachments", hasWebOrVideo)

        // Verify all courses have ANNOUNCEMENTS tool available in CourseMoreToolsBundle
        val state = createTestState()
        snapshot.courses.forEach { course ->
            val bundle = state.moreToolsForCourse(course.id)
            assertNotNull(bundle)
            assertTrue(
                "Course ${course.code} must have ANNOUNCEMENTS in more tools",
                bundle!!.enabledTools.contains(CourseMoreToolKind.ANNOUNCEMENTS)
            )
        }
    }

    @Test
    fun test4_announcementReadUnreadState() {
        val state = createTestState()
        val announcements = state.announcementsForCourse("cs-4120")
        assertTrue(announcements.isNotEmpty())
        val firstAnn = announcements.first()

        // Initially check read state
        state.markAnnouncementAsRead(firstAnn.id)
        assertTrue(state.isAnnouncementRead(firstAnn))

        // Open announcement marks it read automatically
        state.openCourseAnnouncementDetail("cs-4120", firstAnn.id)
        assertEquals(firstAnn.id, state.activeAnnouncementId)
        assertTrue(state.isAnnouncementRead(firstAnn))

        // Close announcement detail
        state.closeAnnouncementDetail()
        assertNull(state.activeAnnouncementId)
    }

    @Test
    fun test5_valenceApiComplianceReference() {
        assertEquals("/d2l/api/le/{version}/{orgUnitId}/news/", VALENCE_NEWS_ENDPOINT)
        assertEquals("/d2l/api/le/{version}/{orgUnitId}/news/{newsItemId}/attachments/{fileId}", VALENCE_NEWS_ATTACHMENT_ENDPOINT)
    }

    // =========================================================================
    // 2. Persistent Discussion Reply Composer & Telegram-style Dock
    // =========================================================================

    @Test
    fun test6_discussionDraftStableKeyAndPersistence() {
        val state = createTestState()
        val accountId = state.institution.id
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"
        val replyTargetId = "reply-target-42"

        val stableKey = DiscussionDraft.buildKey(accountId, courseId, topicId, threadId, replyTargetId)
        assertEquals("draft:$accountId:$courseId:$topicId:$threadId:$replyTargetId", stableKey)

        val draft = DiscussionDraft(
            accountId = accountId,
            courseId = courseId,
            topicId = topicId,
            threadId = threadId,
            replyTargetId = replyTargetId,
            replyTargetAuthor = "Alex Chen",
            text = "Here is my detailed analysis of the lock-free queue algorithm.",
            updatedAtMillis = testClockMillis
        )
        assertEquals(stableKey, draft.key)

        // Save draft
        state.saveDiscussionDraftRecord(draft)
        assertEquals(
            "Here is my detailed analysis of the lock-free queue algorithm.",
            state.persisted.discussionDraftRecords[stableKey]?.text
        )

        // Verify draft dock entries
        val dockDrafts = state.activeDiscussionDraftsForDock()
        assertTrue(dockDrafts.any { it.key == stableKey })

        // When viewing the exact thread, it is hidden from the dock
        state.selectTab(AppTab.COURSES)
        state.openCourseDiscussions(courseId, topicId = topicId, threadId = threadId)
        val dockDraftsWhileViewing = state.activeDiscussionDraftsForDock()
        assertFalse(dockDraftsWhileViewing.any { it.key == stableKey })

        // When navigating to another course or tab, it reappears in dock
        state.selectTab(AppTab.HOME)
        val dockDraftsAfterNavAway = state.activeDiscussionDraftsForDock()
        assertTrue(dockDraftsAfterNavAway.any { it.key == stableKey })

        // Restore draft
        state.restoreDiscussionDraft(draft)
        assertEquals(AppTab.COURSES, state.selectedTab)
        assertEquals(courseId, state.selectedCourseId)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)
        assertEquals(topicId, state.activeDiscussionTopicId)
        assertEquals(threadId, state.activeDiscussionThreadId)
        assertEquals(replyTargetId, state.activeDiscussionReplyTargetId)

        // Discard draft
        state.discardDiscussionDraft(stableKey)
        assertNull(state.persisted.discussionDraftRecords[stableKey])
        assertFalse(state.activeDiscussionDraftsForDock().any { it.key == stableKey })
    }

    @Test
    fun test7_multipleDiscussionDraftsWithoutArbitraryLimit() {
        val state = createTestState()
        val accountId = state.institution.id

        // Create 8 drafts across different threads and courses (exceeds old 5-session limit)
        for (i in 1..8) {
            val draft = DiscussionDraft(
                accountId = accountId,
                courseId = "course-$i",
                topicId = "topic-$i",
                threadId = "thread-$i",
                replyTargetId = null,
                replyTargetAuthor = null,
                text = "Unsent draft content $i",
                updatedAtMillis = testClockMillis + i * 1000L
            )
            state.saveDiscussionDraftRecord(draft)
        }

        val allDrafts = state.allDiscussionDrafts()
        assertEquals(8, allDrafts.size)

        // Discard one draft; remaining 7 drafts must stay intact
        val keyToRemove = DiscussionDraft.buildKey(accountId, "course-3", "topic-3", "thread-3", null)
        state.discardDiscussionDraft(keyToRemove)
        assertEquals(7, state.allDiscussionDrafts().size)
        assertNull(state.persisted.discussionDraftRecords[keyToRemove])
    }

    // =========================================================================
    // 3. Hierarchical Course vs Discussion Back Navigation
    // =========================================================================

    @Test
    fun test8_hierarchicalDiscussionBackNavigation() {
        val state = createTestState()
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"

        state.openCourseDiscussions(courseId, topicId = topicId, threadId = threadId)
        assertEquals(courseId, state.selectedCourseId)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)
        assertEquals(topicId, state.activeDiscussionTopicId)
        assertEquals(threadId, state.activeDiscussionThreadId)

        // Back 1: Thread -> Topic
        val handled1 = state.navigateCourseBack()
        assertTrue(handled1)
        assertNull(state.activeDiscussionThreadId)
        assertEquals(topicId, state.activeDiscussionTopicId)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)

        // Back 2: Topic -> Discussions List
        val handled2 = state.navigateCourseBack()
        assertTrue(handled2)
        assertNull(state.activeDiscussionTopicId)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)

        // Back 3: Discussions List -> More Tools Hub
        val handled3 = state.navigateCourseBack()
        assertTrue(handled3)
        assertNull(state.activeMoreToolKind)

        // Back 4: Course Screen -> Exits Course to Courses Tab
        val handled4 = state.navigateCourseBack()
        assertTrue(handled4)
        assertNull(state.selectedCourseId)
    }

    @Test
    fun test9_courseHeaderBackDirectlyExitsCourse() {
        val state = createTestState()
        val courseId = "cs-4120"

        state.openCourse(courseId)
        state.openCourseDiscussions(courseId, topicId = "top-4120-1", threadId = "thr-4120-1")
        assertEquals(courseId, state.selectedCourseId)

        // Course Header Back explicitly exits the entire course to Courses list
        state.closeCourse()
        assertNull(state.selectedCourseId)
        assertNull(state.activeMoreToolKind)
        assertNull(state.activeDiscussionTopicId)
        assertNull(state.activeDiscussionThreadId)
        assertNull(state.activeAnnouncementId)
    }

    @Test
    fun test10_hierarchicalAnnouncementBackNavigation() {
        val state = createTestState()
        val courseId = "cs-4120"

        state.openCourseAnnouncements(courseId, announcementId = "ann-cs4120-1")
        assertEquals(courseId, state.selectedCourseId)
        assertEquals(CourseMoreToolKind.ANNOUNCEMENTS, state.activeMoreToolKind)
        assertEquals("ann-cs4120-1", state.activeAnnouncementId)

        // Back 1: Detail -> Announcement List
        val handled1 = state.navigateCourseBack()
        assertTrue(handled1)
        assertNull(state.activeAnnouncementId)
        assertEquals(CourseMoreToolKind.ANNOUNCEMENTS, state.activeMoreToolKind)

        // Back 2: Announcement List -> More Tools
        val handled2 = state.navigateCourseBack()
        assertTrue(handled2)
        assertNull(state.activeMoreToolKind)

        // Back 3: Course -> Courses List
        val handled3 = state.navigateCourseBack()
        assertTrue(handled3)
        assertNull(state.selectedCourseId)
    }

    // =========================================================================
    // 4. Native Video Playback: YouTube URL Detection
    // =========================================================================

    @Test
    fun test11_extractYouTubeId() {
        // Standard watch URL
        assertEquals("dQw4w9WgXcQ", extractYouTubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        // Watch URL with extra params
        assertEquals("dQw4w9WgXcQ", extractYouTubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s&feature=shared"))
        // Short URL youtu.be
        assertEquals("dQw4w9WgXcQ", extractYouTubeId("https://youtu.be/dQw4w9WgXcQ"))
        // Embed URL
        assertEquals("dQw4w9WgXcQ", extractYouTubeId("https://www.youtube.com/embed/dQw4w9WgXcQ"))
        // Shorts URL
        assertEquals("dQw4w9WgXcQ", extractYouTubeId("https://youtube.com/shorts/dQw4w9WgXcQ?si=abcdef12345"))
        // Direct MP4 or non-YouTube
        assertNull(extractYouTubeId("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"))
        assertNull(extractYouTubeId("https://instructure.brightspace.test/lecture1.pdf"))
        assertNull(extractYouTubeId(""))
    }

    // =========================================================================
    // 5. Phase 1.8.1 Fixes Verification
    // =========================================================================

    @Test
    fun test12_announcementCourseHeaderHierarchy() {
        val state = createTestState()
        val courseId = "cs-4120"

        // Open Announcements list
        state.openCourseAnnouncements(courseId)
        assertEquals(courseId, state.selectedCourseId)
        assertEquals(CourseMoreToolKind.ANNOUNCEMENTS, state.activeMoreToolKind)
        assertNull(state.activeDiscussionThreadId)
        assertNull(state.activeDiscussionTopicId)

        // Course header back exits course
        state.closeCourse()
        assertNull(state.selectedCourseId)

        // Open Announcement detail
        val announcement = state.announcementsForCourse(courseId).first()
        state.openCourseAnnouncementDetail(courseId, announcement.id)
        assertEquals(announcement.id, state.activeAnnouncementId)
        assertNull(state.activeDiscussionThreadId)
        assertNull(state.activeDiscussionTopicId)

        // Local back returns to Announcement list
        state.closeAnnouncementDetail()
        assertNull(state.activeAnnouncementId)
        assertEquals(CourseMoreToolKind.ANNOUNCEMENTS, state.activeMoreToolKind)
    }

    @Test
    fun test13_videoPlaybackRealSourcesAndYouTubeId() {
        val repo = DemoAcademicRepository(timeZone = tz)
        val snapshot = repo.loadSnapshot(referenceNowMillis = testClockMillis)

        // Verify item-cs4120-video has real MP4 URL
        val videoItem = snapshot.modules.flatMap { it.submodules }.flatMap { it.items }.firstOrNull { it.id == "item-cs4120-video" }
        assertNotNull(videoItem)
        assertEquals(ContentType.VIDEO, videoItem?.type)
        assertEquals("https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4", videoItem?.urlOrReference)

        // Verify announcement YouTube attachment has verified embed-enabled URL
        val announcement = snapshot.announcements.firstOrNull { it.id == "ann-cs4120-2" }
        assertNotNull(announcement)
        val ytAttachment = announcement?.attachments?.firstOrNull { it.type == "video/youtube" }
        assertNotNull(ytAttachment)
        assertEquals("https://www.youtube.com/watch?v=kJQP7kiw5Fk", ytAttachment?.url)
        assertEquals("kJQP7kiw5Fk", extractYouTubeId(ytAttachment!!.url))
    }

    @Test
    fun test14_discussionDraftViewerSessionsNativeIntegration() {
        val state = createTestState()
        val accountId = state.institution.id
        val courseId = "cs-4120"
        val topicId = "top-4120-1"
        val threadId = "thr-4120-1"

        // 1. Verify ViewerKind.DISCUSSION_DRAFT
        assertEquals("Discussion Draft", ViewerKind.DISCUSSION_DRAFT.label)

        // 2. Save discussion draft
        val stableKey = DiscussionDraft.buildKey(accountId, courseId, topicId, threadId, null)
        val draft = DiscussionDraft(
            accountId = accountId,
            courseId = courseId,
            topicId = topicId,
            threadId = threadId,
            replyTargetId = null,
            replyTargetAuthor = null,
            text = "Testing discussion draft session persistence",
            updatedAtMillis = testClockMillis
        )
        state.saveDiscussionDraftRecord(draft)

        // 3. Verify session was registered in ViewerSessionManager
        val draftSession = state.viewerManager.sessions.firstOrNull { it.id == stableKey }
        assertNotNull("Draft must be registered in viewerManager.sessions", draftSession)
        assertEquals(ViewerKind.DISCUSSION_DRAFT, draftSession?.kind)
        assertEquals("Testing discussion draft session persistence", draftSession?.draftText)
        assertEquals("Reply draft · CS 4120", draftSession?.title)

        // 4. When viewing this thread, activeDiscussionDraftId excludes it from minimizedSessions
        state.viewerManager.activeDiscussionDraftId = stableKey
        assertFalse(state.viewerManager.minimizedSessions.any { it.id == stableKey })

        // 5. When user navigates away, activeDiscussionDraftId is cleared -> it appears in minimizedSessions
        state.viewerManager.activeDiscussionDraftId = null
        assertTrue(state.viewerManager.minimizedSessions.any { it.id == stableKey })

        // 6. Open a PDF viewer: both PDF and discussion draft coexist in viewerManager
        val pdfItem = ViewerItem(
            id = "test-pdf-1",
            title = "Lecture 1 Notes",
            subtitle = "CS 4120",
            kind = ViewerKind.PDF,
            courseColorToken = CourseColorToken.COBALT,
            sourceReference = "https://demo.test/lecture1.pdf"
        )
        state.viewerManager.open(pdfItem)
        assertEquals("test-pdf-1", state.viewerManager.activeViewerId)
        // Minimized sessions still contains the discussion draft!
        assertTrue(state.viewerManager.minimizedSessions.any { it.id == stableKey })

        // Minimize PDF: both coexist in minimizedSessions
        state.viewerManager.minimizeActive()
        assertEquals(2, state.viewerManager.minimizedSessions.size)
        assertTrue(state.viewerManager.minimizedSessions.any { it.id == "test-pdf-1" })
        assertTrue(state.viewerManager.minimizedSessions.any { it.id == stableKey })

        // 7. Restore discussion draft session
        state.restoreDiscussionViewerSession(draftSession!!)
        assertEquals(AppTab.COURSES, state.selectedTab)
        assertEquals(courseId, state.selectedCourseId)
        assertEquals(CourseMoreToolKind.DISCUSSIONS, state.activeMoreToolKind)
        assertEquals(topicId, state.activeDiscussionTopicId)
        assertEquals(threadId, state.activeDiscussionThreadId)
        assertEquals(stableKey, state.viewerManager.activeDiscussionDraftId)

        // 8. Close / discard confirmation behavior
        val closeSuccessImmediately = state.viewerManager.requestClose(stableKey)
        // Since draft text is non-blank, it should require confirmation
        assertFalse("Closing non-empty draft must require confirmation", closeSuccessImmediately)
        assertEquals(stableKey, state.viewerManager.pendingCloseConfirmationSession?.id)

        // Confirm discard
        state.discardDiscussionDraft(stableKey)
        assertNull(state.persisted.discussionDraftRecords[stableKey])
        assertFalse(state.viewerManager.sessions.any { it.id == stableKey })
    }

    @Test
    fun test15_postingReplyClearsOnlyThatDraftSession() {
        val state = createTestState()
        val accountId = state.institution.id

        // Create two separate drafts on actual demo threads
        val key1 = DiscussionDraft.buildKey(accountId, "cs-4120", "top-4120-1", "thr-4120-1", null)
        val key2 = DiscussionDraft.buildKey(accountId, "cs-4120", "top-4120-1", "thr-4120-2", null)

        state.saveDiscussionDraftRecord(
            DiscussionDraft(
                accountId = accountId,
                courseId = "cs-4120",
                topicId = "top-4120-1",
                threadId = "thr-4120-1",
                replyTargetId = null,
                replyTargetAuthor = null,
                text = "CS draft on thr-1",
                updatedAtMillis = testClockMillis
            )
        )
        state.saveDiscussionDraftRecord(
            DiscussionDraft(
                accountId = accountId,
                courseId = "cs-4120",
                topicId = "top-4120-1",
                threadId = "thr-4120-2",
                replyTargetId = null,
                replyTargetAuthor = null,
                text = "CS draft on thr-2",
                updatedAtMillis = testClockMillis
            )
        )

        assertEquals(2, state.viewerManager.sessions.size)

        // Post reply to thr-4120-1
        state.addDiscussionPostReply(
            threadId = "thr-4120-1",
            parentReplyId = null,
            body = "CS draft posted"
        )

        // Key1 session should be cleared, Key2 session must remain!
        assertFalse(state.viewerManager.sessions.any { it.id == key1 })
        assertTrue(state.viewerManager.sessions.any { it.id == key2 })
        assertEquals(1, state.viewerManager.sessions.size)
    }
}
