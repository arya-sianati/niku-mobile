package com.niku.app.data

import com.niku.app.model.AcademicNotification
import com.niku.app.model.AcademicTask
import com.niku.app.model.Announcement
import com.niku.app.model.ClassSession
import com.niku.app.model.Course
import com.niku.app.model.CourseModule
import com.niku.app.model.CourseMoreToolsBundle
import com.niku.app.model.DiscussionPostReply
import com.niku.app.model.DiscussionThread
import com.niku.app.model.DiscussionTopic
import com.niku.app.model.ExternalEvent
import com.niku.app.model.GradeCategoryWeight
import com.niku.app.model.GradeItem
import com.niku.app.model.InstitutionConfig
import com.niku.app.model.Term

data class AcademicSnapshot(
    val institution: InstitutionConfig,
    val terms: List<Term>,
    val courses: List<Course>,
    val classSessions: List<ClassSession> = emptyList(),
    val announcements: List<Announcement>,
    val modules: List<CourseModule>,
    val tasks: List<AcademicTask>,
    val gradeWeights: List<GradeCategoryWeight>,
    val gradeItems: List<GradeItem>,
    val externalEvents: List<ExternalEvent>,
    val notifications: List<AcademicNotification>,
    val moreTools: List<CourseMoreToolsBundle>,
    val discussionTopics: List<DiscussionTopic> = emptyList(),
    val discussionThreads: List<DiscussionThread> = emptyList(),
    val discussionPostReplies: List<DiscussionPostReply> = emptyList()
)

/**
 * Repository boundary separating demo data from a future live UCM Brightspace REST client.
 */
interface AcademicDataProvider {
    fun loadSnapshot(referenceNowMillis: Long): AcademicSnapshot
}
