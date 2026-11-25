package com.niku.app.search

import com.niku.app.data.AcademicSnapshot
import com.niku.app.model.ContentType
import com.niku.app.model.CourseMoreToolKind
import com.niku.app.model.PersistedAppState
import com.niku.app.model.TaskKind
import com.niku.app.util.DateMath
import java.util.TimeZone

/**
 * Pure-Kotlin Universal Search engine indexing strictly the 17 authorized types
 * with dynamic enforcement of post-first discussions, classStatsPermitted,
 * LockDown Browser exam protections, disk-backed PDF full-text lifecycle,
 * NL temporal/status queries, multi-select 0-course semantics, and SpotLight allowlisting.
 */
object NikuSearchEngine {

    private data class IndexedEntry(
        val entityKind: SearchEntityKind,
        val canonicalId: String,
        val title: String,
        val subtitle: String,
        val badgeLabel: String?,
        val courseId: String?,
        val courseCode: String?,
        val termId: String?,
        val isCurrentTerm: Boolean,
        val category: SearchCategory,
        val metadataText: String,
        val bodyText: String,
        val fallbackSnippetText: String,
        val pdfDocumentId: String? = null,
        val routeTarget: SearchRouteTarget,
        val isCompleted: Boolean? = null,
        val isUnread: Boolean? = null,
        val dueAtMillis: Long? = null,
        val activityTimestampMillis: Long? = null
    ) {
        val canonicalKey: String get() = "${entityKind.name}:$canonicalId"
    }

    fun search(
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        pdfIndexCoordinator: PdfSearchIndexCoordinator,
        query: String,
        category: SearchCategory,
        selectedCourseIds: Set<String>,
        coursesInitialized: Boolean,
        termFilter: SearchTermFilter,
        completionFilter: SearchCompletionFilter,
        referenceMillis: Long,
        timeZone: TimeZone
    ): List<SearchResult> {
        val trimmed = query.trim()
        val parsed = NaturalLanguageParser.parse(trimmed)
        val hasQueryOrNl = trimmed.isNotEmpty()
        val hasNonDefaultFilters = category != SearchCategory.ALL ||
            termFilter != SearchTermFilter.ALL ||
            completionFilter != SearchCompletionFilter.ALL

        if (!hasQueryOrNl && !hasNonDefaultFilters) {
            return emptyList()
        }

        val effectiveCourseIds = if (coursesInitialized) {
            selectedCourseIds
        } else {
            snapshot.courses.map { it.id }.toSet()
        }
        val zeroCourses = coursesInitialized && selectedCourseIds.isEmpty()

        val corpus = buildCorpus(snapshot, persisted, referenceMillis, timeZone)
        val deduped = linkedMapOf<String, SearchResult>()

        for (entry in corpus) {
            // 1. Category filter
            if (category != SearchCategory.ALL && entry.category != category) continue

            // 2. Multi-select courses (empty = 0 course-scoped hits, never falls back to all)
            if (entry.courseId != null) {
                if (zeroCourses || entry.courseId !in effectiveCourseIds) continue
            }

            // 3. Term filter
            when (termFilter) {
                SearchTermFilter.ALL -> Unit
                SearchTermFilter.CURRENT -> {
                    // Global items (courseId == null) match ALL and CURRENT
                    if (entry.courseId != null && !entry.isCurrentTerm) continue
                }
                SearchTermFilter.ARCHIVED -> {
                    // Global items (termId == null) are excluded under ARCHIVED
                    if (entry.courseId == null || entry.isCurrentTerm) continue
                }
            }

            // 4. Completion filter (strictly completable items: Activity + PersonalTask; non-completable appear only under ALL)
            when (completionFilter) {
                SearchCompletionFilter.ALL -> Unit
                SearchCompletionFilter.UNFINISHED -> {
                    if (entry.isCompleted != false) continue
                }
                SearchCompletionFilter.COMPLETED -> {
                    if (entry.isCompleted != true) continue
                }
            }

            // 5. NL Status intent filter
            when (parsed.statusIntent) {
                null -> Unit
                StatusIntent.UNFINISHED -> if (entry.isCompleted != false) continue
                StatusIntent.COMPLETED -> if (entry.isCompleted != true) continue
                StatusIntent.UNREAD -> if (entry.isUnread != true) continue
            }

            // 6. NL Deadline intent filter
            if (parsed.deadlineIntent != null) {
                if (!NaturalLanguageParser.matchesDeadline(
                        intent = parsed.deadlineIntent,
                        dueAtMillis = entry.dueAtMillis,
                        isCompleted = entry.isCompleted,
                        referenceMillis = referenceMillis,
                        timeZone = timeZone
                    )
                ) {
                    continue
                }
            }

            // 7. PDF full-text search (STRICT: only from disk-backed PdfSearchIndexCoordinator when non-empty query)
            val pdfSummary = if (entry.pdfDocumentId != null && parsed.remainingTokens.isNotEmpty()) {
                pdfIndexCoordinator.searchDocument(
                    documentId = entry.pdfDocumentId,
                    queryTokens = parsed.remainingTokens,
                    normalizedQuery = parsed.remainingNormalizedQuery
                )
            } else {
                null
            }

            // 8. Scoring & full-text matching
            val score = SearchRanker.scoreCandidate(
                entityKind = entry.entityKind,
                title = entry.title,
                subtitle = entry.subtitle,
                courseCode = entry.courseCode,
                metadataText = entry.metadataText,
                bodyText = entry.bodyText,
                pdfSummary = pdfSummary,
                parsedQuery = parsed,
                selectedCategory = category,
                isCurrentTerm = entry.isCurrentTerm,
                referenceMillis = referenceMillis,
                dueAtMillis = entry.dueAtMillis
            ) ?: continue

            val snippet = if (pdfSummary != null && pdfSummary.bestPageSnippet.isNotBlank()) {
                val ranges = SearchRanker.computeHighlightRanges(
                    pdfSummary.bestPageSnippet,
                    parsed.remainingTokens,
                    parsed.remainingNormalizedQuery
                )
                SearchSnippet(pdfSummary.bestPageSnippet, ranges)
            } else {
                val candidateText = chooseBestSnippetSource(entry, parsed)
                SearchRanker.buildSnippet(
                    candidateText,
                    parsed.remainingTokens,
                    parsed.remainingNormalizedQuery
                )
            }

            val resolvedRoute = if (pdfSummary != null && entry.routeTarget is SearchRouteTarget.PdfDocument) {
                entry.routeTarget.copy(
                    pageIndex = pdfSummary.bestPageIndex,
                    searchQuery = parsed.remainingNormalizedQuery.ifBlank { trimmed }
                )
            } else {
                entry.routeTarget
            }

            val result = SearchResult(
                entityKind = entry.entityKind,
                canonicalId = entry.canonicalId,
                title = entry.title,
                subtitle = if (pdfSummary != null) {
                    val occLabel = if (pdfSummary.totalOccurrences == 1) "1 match" else "${pdfSummary.totalOccurrences} matches"
                    "${entry.subtitle} • Page ${pdfSummary.bestPageIndex + 1} ($occLabel)"
                } else {
                    entry.subtitle
                },
                badgeLabel = entry.badgeLabel,
                courseId = entry.courseId,
                courseCode = entry.courseCode,
                termId = entry.termId,
                isCurrentTerm = entry.isCurrentTerm,
                snippet = snippet,
                score = score,
                category = entry.category,
                routeTarget = resolvedRoute,
                isCompleted = entry.isCompleted,
                isUnread = entry.isUnread,
                dueAtMillis = entry.dueAtMillis,
                activityTimestampMillis = entry.activityTimestampMillis,
                pdfPageIndex = pdfSummary?.bestPageIndex,
                pdfOccurrenceCount = pdfSummary?.totalOccurrences
            )

            val existing = deduped[entry.canonicalKey]
            if (existing == null || result.score > existing.score) {
                deduped[entry.canonicalKey] = result
            }
        }

        return deduped.values.sortedWith(SearchRanker.compareResults(referenceMillis))
    }

    private fun chooseBestSnippetSource(entry: IndexedEntry, parsed: ParsedNaturalLanguageQuery): String {
        val qTokens = parsed.remainingTokens
        val qPhrase = parsed.remainingNormalizedQuery
        if (qTokens.isEmpty()) return entry.fallbackSnippetText

        val bodyNorm = SearchNormalizer.normalizeText(entry.bodyText)
        val metaNorm = SearchNormalizer.normalizeText(entry.metadataText)
        if (qPhrase.length >= 2 && bodyNorm.contains(qPhrase)) return entry.bodyText
        if (qPhrase.length >= 2 && metaNorm.contains(qPhrase)) return entry.metadataText

        val bodyTokens = SearchNormalizer.tokenize(entry.bodyText, expandForIndex = true)
        if (qTokens.any { qt -> TypoTolerance.bestMatchAgainstTokens(qt, bodyTokens).isMatch }) {
            return entry.bodyText.ifBlank { entry.fallbackSnippetText }
        }
        return entry.fallbackSnippetText
    }

    /**
     * Builds the conservative non-sensitive Spotlight / Android AppSearch allowlist.
     * STRICTLY indexes ONLY: Course (code+title), Activity title+code, ContentItem title+code,
     * DiscussionTopic title+code, CourseMoreTool title+code.
     * NEVER exports grades/scores, due-date pressure copy, personal task notes, announcement bodies,
     * discussion reply bodies, classStatsPermitted==false stats, or gated post-first threads.
     */
    fun buildSpotlightAllowlist(snapshot: AcademicSnapshot): List<SpotlightAllowlistRecord> {
        val courseMap = snapshot.courses.associateBy { it.id }
        val lockedTaskIds = snapshot.tasks
            .filter { it.requiresLockDownBrowser }
            .map { it.id }
            .toSet()
        val out = mutableListOf<SpotlightAllowlistRecord>()

        for (course in snapshot.courses) {
            out += SpotlightAllowlistRecord(
                uniqueId = "course:${course.id}",
                entityKind = SearchEntityKind.COURSE,
                title = "${course.code} — ${course.title}",
                subtitle = course.instructor,
                keywords = listOf(course.code, SearchNormalizer.compactCourseCode(course.code), course.title),
                deepLinkUri = SearchDeepLinkValidator.buildUri(SearchEntityKind.COURSE, course.id)
            )
        }

        for (task in snapshot.tasks) {
            if (task.isPersonal || task.courseId == null || task.requiresLockDownBrowser) continue
            val code = task.courseCode ?: courseMap[task.courseId]?.code ?: ""
            out += SpotlightAllowlistRecord(
                uniqueId = "activity:${task.id}",
                entityKind = SearchEntityKind.ACTIVITY,
                title = task.title,
                subtitle = "$code • ${task.kind.displayLabel}",
                keywords = listOfNotNull(code.ifBlank { null }, SearchNormalizer.compactCourseCode(code).ifBlank { null }, task.kind.displayLabel),
                deepLinkUri = SearchDeepLinkValidator.buildUri(SearchEntityKind.ACTIVITY, task.id)
            )
        }

        for (mod in snapshot.modules) {
            val code = courseMap[mod.courseId]?.code ?: ""
            for (item in mod.items) {
                if (item.linkedTaskId != null && item.linkedTaskId in lockedTaskIds) continue
                val kind = if (item.type == ContentType.PDF) SearchEntityKind.PDF_DOCUMENT else SearchEntityKind.CONTENT_ITEM
                val canonicalId = if (kind == SearchEntityKind.PDF_DOCUMENT) "content:${item.id}" else item.id
                out += SpotlightAllowlistRecord(
                    uniqueId = "content:${item.id}",
                    entityKind = kind,
                    title = item.title,
                    subtitle = "$code • ${item.type.label}",
                    keywords = listOfNotNull(code.ifBlank { null }, item.type.label, mod.title),
                    deepLinkUri = SearchDeepLinkValidator.buildUri(kind, canonicalId)
                )
            }
        }

        for (topic in snapshot.discussionTopics) {
            val code = courseMap[topic.courseId]?.code ?: ""
            out += SpotlightAllowlistRecord(
                uniqueId = "topic:${topic.id}",
                entityKind = SearchEntityKind.DISCUSSION_TOPIC,
                title = topic.title,
                subtitle = "$code • Discussion",
                keywords = listOfNotNull(code.ifBlank { null }, "Discussion"),
                deepLinkUri = SearchDeepLinkValidator.buildUri(SearchEntityKind.DISCUSSION_TOPIC, topic.id)
            )
        }

        for (bundle in snapshot.moreTools) {
            val code = courseMap[bundle.courseId]?.code ?: ""
            for (tool in bundle.enabledTools) {
                val label = moreToolTitle(tool, bundle.specificTool?.title)
                val canonicalId = "${bundle.courseId}:${tool.name}"
                out += SpotlightAllowlistRecord(
                    uniqueId = "more:$canonicalId",
                    entityKind = SearchEntityKind.COURSE_MORE_TOOL,
                    title = "$code $label",
                    subtitle = "$code • Course Tool",
                    keywords = listOfNotNull(code.ifBlank { null }, label, "More"),
                    deepLinkUri = SearchDeepLinkValidator.buildUri(SearchEntityKind.COURSE_MORE_TOOL, canonicalId)
                )
            }
        }

        return out
    }

    /**
     * Filters persisted Recently Opened items against live state so deleted personal tasks
     * or newly gated post-first threads never leak into Recent lists.
     */
    fun sanitizeRecentlyOpened(
        entries: List<RecentlyOpenedEntry>,
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState
    ): List<RecentlyOpenedEntry> {
        return entries.filter { entry ->
            SearchDeepLinkValidator.validateRecentlyOpened(entry, snapshot, persisted) is DeepLinkValidationResult.Valid
        }
    }

    private fun buildCorpus(
        snapshot: AcademicSnapshot,
        persisted: PersistedAppState,
        referenceMillis: Long,
        timeZone: TimeZone
    ): List<IndexedEntry> {
        val termMap = snapshot.terms.associateBy { it.id }
        val courseMap = snapshot.courses.associateBy { it.id }
        val out = ArrayList<IndexedEntry>(128)

        fun isCurrent(termId: String?): Boolean {
            if (termId == null) return true
            return termMap[termId]?.isCurrent == true
        }

        // 1 & 2. Course + CourseInfo/Syllabus overview
        for (course in snapshot.courses) {
            val current = isCurrent(course.termId)
            val termName = termMap[course.termId]?.name ?: ""
            val permittedStatsMeta = if (course.classStatsPermitted && course.classStats != null) {
                "Class average ${course.classStats.classAveragePercent}% median ${course.classStats.classMedianPercent ?: ""}"
            } else {
                ""
            }
            out += IndexedEntry(
                entityKind = SearchEntityKind.COURSE,
                canonicalId = course.id,
                title = "${course.code} — ${course.title}",
                subtitle = "${course.instructor} • $termName",
                badgeLabel = "Course",
                courseId = course.id,
                courseCode = course.code,
                termId = course.termId,
                isCurrentTerm = current,
                category = SearchCategory.COURSES,
                metadataText = "${course.code} ${course.title} ${course.instructor} $termName ${course.room} ${course.meetingSummary}",
                bodyText = "${course.description} ${course.syllabusSummary} $permittedStatsMeta",
                fallbackSnippetText = course.description.ifBlank { "${course.instructor} • ${course.meetingSummary}" },
                routeTarget = SearchRouteTarget.CourseOverview(course.id),
                activityTimestampMillis = null
            )

            out += IndexedEntry(
                entityKind = SearchEntityKind.COURSE_INFO,
                canonicalId = course.id,
                title = "${course.code} Course Information & Syllabus Overview",
                subtitle = "${course.code} • ${course.instructor}",
                badgeLabel = "Course Info",
                courseId = course.id,
                courseCode = course.code,
                termId = course.termId,
                isCurrentTerm = current,
                category = SearchCategory.COURSES,
                metadataText = "${course.code} syllabus info instructor office hours ${course.officeLocation} ${course.officeHours} ${course.instructorEmail}",
                bodyText = "${course.syllabusSummary} ${course.gradingPolicyNote} $permittedStatsMeta",
                fallbackSnippetText = course.syllabusSummary.ifBlank { course.gradingPolicyNote },
                routeTarget = SearchRouteTarget.CourseInfo(course.id)
            )
        }

        // 3 & 4. Academic Tasks (Activities) & Personal Tasks + 9. Task Attachments
        val allTasks = snapshot.tasks + persisted.personalTasks
        for (task in allTasks) {
            val course = task.courseId?.let { courseMap[it] }
            val termId = course?.termId
            val current = isCurrent(termId)
            val isFinished = (task.id in persisted.manualCompletedTaskIds) ||
                ((persisted.taskSubmissions[task.id]?.status ?: task.brightspaceStatus).isSubmittedOrGraded)

            // Exam Lockdown Browser rule: NEVER index locked quiz question bodies/answers; metadata/title/dueDate ONLY
            val safeBody = if (task.requiresLockDownBrowser) {
                task.title
            } else {
                val attSummary = task.attachments.joinToString(" ") { "${it.title} ${it.summary}" }
                val rubricText = task.rubric.joinToString(" ") { "${it.title} ${it.comment}" }
                "${task.description} ${task.submissionHint.orEmpty()} $attSummary $rubricText"
            }

            val dueLabel = DateMath.formatShortDate(task.dueAtMillis, timeZone)
            val courseLabel = course?.code ?: "Personal"
            val kind = if (task.isPersonal) SearchEntityKind.PERSONAL_TASK else SearchEntityKind.ACTIVITY

            out += IndexedEntry(
                entityKind = kind,
                canonicalId = task.id,
                title = task.title,
                subtitle = "$courseLabel • ${task.kind.displayLabel} • Due $dueLabel",
                badgeLabel = task.kind.displayLabel,
                courseId = task.courseId,
                courseCode = course?.code,
                termId = termId,
                isCurrentTerm = current,
                category = SearchCategory.ACTIVITIES,
                metadataText = "$courseLabel ${task.kind.displayLabel} ${task.title} due $dueLabel ${if (task.requiresLockDownBrowser) "lockdown browser exam" else ""}",
                bodyText = safeBody,
                fallbackSnippetText = if (task.requiresLockDownBrowser) {
                    "Protected exam • Due $dueLabel"
                } else {
                    task.description.ifBlank { "${task.kind.displayLabel} due $dueLabel" }
                },
                routeTarget = SearchRouteTarget.TaskDetail(task.id),
                isCompleted = isFinished,
                dueAtMillis = task.dueAtMillis,
                activityTimestampMillis = task.createdAtMillis.takeIf { it > 0L } ?: task.dueAtMillis
            )

            // Attachments on non-locked tasks
            if (!task.requiresLockDownBrowser) {
                for (att in task.attachments) {
                    val isPdf = att.type == ContentType.PDF
                    val docId = "att:${att.id}"
                    out += IndexedEntry(
                        entityKind = if (isPdf) SearchEntityKind.PDF_DOCUMENT else SearchEntityKind.ATTACHMENT_RESOURCE,
                        canonicalId = if (isPdf) docId else att.id,
                        title = att.title,
                        subtitle = "$courseLabel • ${att.type.label} • ${task.title}",
                        badgeLabel = att.type.label,
                        courseId = task.courseId,
                        courseCode = course?.code,
                        termId = termId,
                        isCurrentTerm = current,
                        category = SearchCategory.CONTENT,
                        metadataText = "$courseLabel ${att.title} ${att.type.label} ${att.reference} ${task.title}",
                        // PDF body text is ONLY searched via PdfSearchIndexCoordinator when cached on disk!
                        bodyText = if (isPdf) att.summary else "${att.summary} ${att.bodyText}",
                        fallbackSnippetText = att.summary.ifBlank { "Attached to ${task.title}" },
                        pdfDocumentId = if (isPdf) docId else null,
                        routeTarget = if (isPdf) {
                            SearchRouteTarget.PdfDocument(
                                viewerItemId = docId,
                                courseId = task.courseId,
                                taskId = task.id,
                                attachmentId = att.id
                            )
                        } else {
                            SearchRouteTarget.TaskDetail(task.id)
                        },
                        activityTimestampMillis = task.createdAtMillis
                    )
                }
            }
        }

        // 5. External Events
        for (event in snapshot.externalEvents) {
            val dayLabel = DateMath.formatShortDate(event.startAtMillis, timeZone)
            out += IndexedEntry(
                entityKind = SearchEntityKind.EXTERNAL_EVENT,
                canonicalId = event.id,
                title = event.title,
                subtitle = "${event.category} • $dayLabel • ${event.location}",
                badgeLabel = "Event",
                courseId = null,
                courseCode = null,
                termId = null,
                isCurrentTerm = true,
                category = SearchCategory.ACTIVITIES,
                metadataText = "${event.title} ${event.category} ${event.location} ${event.organizer}",
                bodyText = event.description,
                fallbackSnippetText = event.description.ifBlank { "${event.organizer} • ${event.location}" },
                routeTarget = SearchRouteTarget.ExternalEvent(event.id),
                dueAtMillis = event.startAtMillis,
                activityTimestampMillis = event.startAtMillis
            )
        }

        // 6, 7, 8. ContentModules, ContentItems, PDF Documents (1 canonical result per PDF!)
        for (module in snapshot.modules) {
            val course = courseMap[module.courseId]
            val current = isCurrent(course?.termId)
            val code = course?.code ?: ""

            out += IndexedEntry(
                entityKind = SearchEntityKind.CONTENT_MODULE,
                canonicalId = module.id,
                title = module.title,
                subtitle = "$code • Module (${module.items.size} items)",
                badgeLabel = "Module",
                courseId = module.courseId,
                courseCode = course?.code,
                termId = course?.termId,
                isCurrentTerm = current,
                category = SearchCategory.CONTENT,
                metadataText = "$code ${module.title} module",
                bodyText = module.description,
                fallbackSnippetText = module.description.ifBlank { module.title },
                routeTarget = SearchRouteTarget.CourseContent(
                    module.courseId,
                    module.items.firstOrNull()?.id ?: module.id
                )
            )

            for (item in module.items) {
                val isPdf = item.type == ContentType.PDF
                val docId = "content:${item.id}"
                // Exam-linked QUIZ_LINK with LockDown Browser excludes quiz body
                val linkedTask = item.linkedTaskId?.let { tid -> snapshot.tasks.firstOrNull { it.id == tid } }
                val safeBody = when {
                    isPdf -> item.summary // Real PDF page text comes ONLY from PdfSearchIndexCoordinator!
                    linkedTask?.requiresLockDownBrowser == true -> item.summary
                    else -> "${item.summary} ${item.bodyText}"
                }
                out += IndexedEntry(
                    entityKind = if (isPdf) SearchEntityKind.PDF_DOCUMENT else SearchEntityKind.CONTENT_ITEM,
                    canonicalId = if (isPdf) docId else item.id,
                    title = item.title,
                    subtitle = "$code • ${item.type.label} • ${item.durationOrPages}",
                    badgeLabel = item.type.label,
                    courseId = item.courseId,
                    courseCode = course?.code,
                    termId = course?.termId,
                    isCurrentTerm = current,
                    category = SearchCategory.CONTENT,
                    metadataText = "$code ${item.title} ${item.type.label} ${module.title} ${item.submoduleTitle.orEmpty()} ${item.urlOrReference}",
                    bodyText = safeBody,
                    fallbackSnippetText = item.summary.ifBlank { item.durationOrPages },
                    pdfDocumentId = if (isPdf) docId else null,
                    routeTarget = if (isPdf) {
                        SearchRouteTarget.PdfDocument(
                            viewerItemId = docId,
                            courseId = item.courseId,
                            contentItemId = item.id
                        )
                    } else {
                        SearchRouteTarget.CourseContent(item.courseId, item.id)
                    },
                    activityTimestampMillis = item.updatedAtMillis
                )
            }
        }

        // 10. Announcements (+ Attachments metadata)
        for (ann in snapshot.announcements) {
            val course = courseMap[ann.courseId]
            val current = isCurrent(course?.termId)
            val code = course?.code ?: ""
            val isRead = ann.isRead || (ann.id in persisted.readAnnouncementIds)
            val attNames = ann.attachments.joinToString(" ") { it.name }

            out += IndexedEntry(
                entityKind = SearchEntityKind.ANNOUNCEMENT,
                canonicalId = ann.id,
                title = ann.title,
                subtitle = "$code • Announcement • ${ann.author}",
                badgeLabel = "Announcement",
                courseId = ann.courseId,
                courseCode = course?.code,
                termId = course?.termId,
                isCurrentTerm = current,
                category = SearchCategory.UPDATES,
                metadataText = "$code ${ann.title} ${ann.author} announcement $attNames",
                bodyText = "${ann.body} $attNames",
                fallbackSnippetText = ann.body,
                routeTarget = SearchRouteTarget.CourseAnnouncements(ann.courseId, ann.id),
                isUnread = !isRead,
                activityTimestampMillis = ann.postedAtMillis
            )
        }

        // 11, 12, 13. Discussion Topics, Unlocked Threads & Posts (STRICT mustPostFirst gate!)
        val topicMap = snapshot.discussionTopics.associateBy { it.id }
        val userPostedTopicIds = snapshot.discussionTopics
            .filter { SearchDeepLinkValidator.hasUserPostedInTopic(it.id, snapshot, persisted) }
            .map { it.id }
            .toSet()

        for (topic in snapshot.discussionTopics) {
            val course = courseMap[topic.courseId]
            val current = isCurrent(course?.termId)
            val code = course?.code ?: ""
            val isGated = topic.mustPostFirst && topic.id !in userPostedTopicIds
            val linkedTask = topic.linkedTaskId?.let { tid -> snapshot.tasks.firstOrNull { it.id == tid } }

            out += IndexedEntry(
                entityKind = SearchEntityKind.DISCUSSION_TOPIC,
                canonicalId = topic.id,
                title = topic.title,
                subtitle = buildString {
                    append("$code • Discussion Topic")
                    if (isGated) append(" • Post-First")
                    if (topic.isLocked) append(" • Locked")
                },
                badgeLabel = if (isGated) "Post-First" else "Topic",
                courseId = topic.courseId,
                courseCode = course?.code,
                termId = course?.termId,
                isCurrentTerm = current,
                category = SearchCategory.DISCUSSIONS,
                metadataText = "$code ${topic.title} discussion topic ${if (topic.mustPostFirst) "post first" else ""}",
                bodyText = topic.description,
                fallbackSnippetText = topic.description,
                routeTarget = SearchRouteTarget.CourseDiscussionTopic(topic.courseId, topic.id),
                dueAtMillis = linkedTask?.dueAtMillis
            )
        }

        val allThreads = persisted.userCreatedThreads + snapshot.discussionThreads
        val threadMap = allThreads.associateBy { it.id }

        for (thread in allThreads) {
            val topic = topicMap[thread.topicId]
            val isGated = topic != null && topic.mustPostFirst && topic.id !in userPostedTopicIds
            // Strictly exclude classmate threads if topic is post-first gated and user hasn't posted
            if (isGated && !thread.isOwnThread) continue

            val course = courseMap[thread.courseId]
            val current = isCurrent(course?.termId)
            val code = course?.code ?: ""

            out += IndexedEntry(
                entityKind = SearchEntityKind.DISCUSSION_THREAD,
                canonicalId = thread.id,
                title = thread.title,
                subtitle = "$code • Thread by ${thread.authorName}",
                badgeLabel = "Thread",
                courseId = thread.courseId,
                courseCode = course?.code,
                termId = course?.termId,
                isCurrentTerm = current,
                category = SearchCategory.DISCUSSIONS,
                metadataText = "$code ${thread.title} ${thread.authorName} ${topic?.title.orEmpty()} discussion thread ${thread.attachments.joinToString(" ")}",
                bodyText = thread.body,
                fallbackSnippetText = thread.body,
                routeTarget = SearchRouteTarget.CourseDiscussionThread(
                    courseId = thread.courseId,
                    topicId = thread.topicId,
                    threadId = thread.id
                ),
                activityTimestampMillis = thread.postedAtMillis
            )
        }

        val allReplies = snapshot.discussionPostReplies + persisted.userPostReplies
        for (reply in allReplies) {
            val thread = threadMap[reply.threadId] ?: continue
            val topic = topicMap[thread.topicId]
            val isGated = topic != null && topic.mustPostFirst && topic.id !in userPostedTopicIds
            if (isGated && !reply.isOwnReply && !thread.isOwnThread) continue

            val course = courseMap[thread.courseId]
            val current = isCurrent(course?.termId)
            val code = course?.code ?: ""

            out += IndexedEntry(
                entityKind = SearchEntityKind.DISCUSSION_POST,
                canonicalId = reply.id,
                title = "Reply in \"${thread.title}\"",
                subtitle = "$code • ${reply.authorName} • ${topic?.title ?: "Discussion"}",
                badgeLabel = "Reply",
                courseId = thread.courseId,
                courseCode = course?.code,
                termId = course?.termId,
                isCurrentTerm = current,
                category = SearchCategory.DISCUSSIONS,
                metadataText = "$code ${reply.authorName} ${thread.title} ${topic?.title.orEmpty()} discussion reply",
                bodyText = reply.body,
                fallbackSnippetText = reply.body,
                routeTarget = SearchRouteTarget.CourseDiscussionThread(
                    courseId = thread.courseId,
                    topicId = thread.topicId,
                    threadId = thread.id,
                    highlightedPostId = reply.id
                ),
                activityTimestampMillis = reply.postedAtMillis
            )
        }

        // 14. GradeItems (+ permitted ClassStatistics ONLY when classStatsPermitted == true!)
        for (grade in snapshot.gradeItems) {
            val course = courseMap[grade.courseId]
            val current = isCurrent(course?.termId)
            val code = course?.code ?: ""
            val scoreText = if (grade.pointsEarned != null) {
                "${grade.pointsEarned}/${grade.pointsPossible} pts"
            } else {
                "${grade.pointsPossible} pts possible"
            }
            val classStats = grade.classStats
            val permitted = (course?.classStatsPermitted != false) && grade.classStatsPermitted && classStats != null
            val statsMeta = if (permitted) {
                "class average ${classStats!!.classAveragePercent}% median ${classStats.classMedianPercent ?: ""}"
            } else {
                ""
            }

            out += IndexedEntry(
                entityKind = SearchEntityKind.GRADE_ITEM,
                canonicalId = grade.id,
                title = grade.title,
                subtitle = "$code • ${grade.categoryName} • $scoreText",
                badgeLabel = "Grade",
                courseId = grade.courseId,
                courseCode = course?.code,
                termId = course?.termId,
                isCurrentTerm = current,
                category = SearchCategory.COURSES,
                metadataText = "$code ${grade.title} ${grade.categoryName} grade $scoreText",
                bodyText = "${grade.feedback.orEmpty()} $statsMeta",
                fallbackSnippetText = grade.feedback?.ifBlank { scoreText } ?: scoreText,
                routeTarget = SearchRouteTarget.CourseGrades(grade.courseId, grade.taskId),
                activityTimestampMillis = grade.gradedAtMillis
            )
        }

        // 15. CourseMoreTools
        for (bundle in snapshot.moreTools) {
            val course = courseMap[bundle.courseId]
            val current = isCurrent(course?.termId)
            val code = course?.code ?: ""
            for (tool in bundle.enabledTools) {
                val toolLabel = moreToolTitle(tool, bundle.specificTool?.title)
                val extraDetails = when (tool) {
                    CourseMoreToolKind.GROUPS -> bundle.groups.joinToString(" ") { "${it.groupName} ${it.projectTopic} ${it.members.joinToString(" ")}" }
                    CourseMoreToolKind.CHECKLISTS -> bundle.checklistItems.joinToString(" ") { "${it.title} ${it.subtitle}" }
                    CourseMoreToolKind.SURVEYS -> bundle.surveys.joinToString(" ") { "${it.title} ${it.prompt}" }
                    CourseMoreToolKind.AWARDS -> bundle.awards.joinToString(" ") { "${it.title} ${it.criteria} ${it.earnedLabel}" }
                    CourseMoreToolKind.PEOPLE -> bundle.people.joinToString(" ") { "${it.name} ${it.role} ${it.email}" }
                    CourseMoreToolKind.COURSE_SPECIFIC -> bundle.specificTool?.let {
                        "${it.title} ${it.subtitle} ${it.entries.joinToString(" ") { e -> "${e.first} ${e.second}" }}"
                    } ?: ""
                    else -> ""
                }
                out += IndexedEntry(
                    entityKind = SearchEntityKind.COURSE_MORE_TOOL,
                    canonicalId = "${bundle.courseId}:${tool.name}",
                    title = "$code $toolLabel",
                    subtitle = "$code • Course Tool",
                    badgeLabel = "Course Tool",
                    courseId = bundle.courseId,
                    courseCode = course?.code,
                    termId = course?.termId,
                    isCurrentTerm = current,
                    category = SearchCategory.MORE,
                    metadataText = "$code $toolLabel more course tool",
                    bodyText = extraDetails,
                    fallbackSnippetText = extraDetails.ifBlank { "Open $toolLabel in $code" },
                    routeTarget = SearchRouteTarget.CourseMoreTool(bundle.courseId, tool)
                )
            }
        }

        // 16. Notifications (Updates)
        for (notif in snapshot.notifications) {
            val course = courseMap[notif.courseId]
            val current = isCurrent(course?.termId)
            val isRead = notif.id in persisted.readNotificationIds
            out += IndexedEntry(
                entityKind = SearchEntityKind.NOTIFICATION,
                canonicalId = notif.id,
                title = notif.title,
                subtitle = "${notif.courseCode} • ${notif.category.displayLabel}${if (!isRead) " • Unread" else ""}",
                badgeLabel = notif.category.displayLabel,
                courseId = notif.courseId,
                courseCode = notif.courseCode,
                termId = course?.termId,
                isCurrentTerm = current,
                category = SearchCategory.UPDATES,
                metadataText = "${notif.courseCode} ${notif.title} ${notif.category.displayLabel} notification update",
                bodyText = notif.message,
                fallbackSnippetText = notif.message,
                routeTarget = when (val dl = notif.deepLinkTarget) {
                    is com.niku.app.model.DeepLinkTarget.CourseOverview -> SearchRouteTarget.CourseOverview(dl.courseId)
                    is com.niku.app.model.DeepLinkTarget.CourseContent -> SearchRouteTarget.CourseContent(dl.courseId, dl.contentItemId ?: "")
                    is com.niku.app.model.DeepLinkTarget.CourseActivities -> SearchRouteTarget.CourseActivities(dl.courseId, dl.activityId)
                    is com.niku.app.model.DeepLinkTarget.CourseGrades -> SearchRouteTarget.CourseGrades(dl.courseId, dl.activityId)
                    is com.niku.app.model.DeepLinkTarget.CourseAnnouncements -> SearchRouteTarget.CourseAnnouncements(dl.courseId, dl.announcementId)
                    is com.niku.app.model.DeepLinkTarget.CourseDiscussion -> SearchRouteTarget.CourseDiscussionTopic(dl.courseId, dl.topicId)
                    is com.niku.app.model.DeepLinkTarget.TaskDetail -> SearchRouteTarget.TaskDetail(dl.taskId)
                    else -> SearchRouteTarget.CourseOverview(notif.courseId)
                },
                isUnread = !isRead,
                activityTimestampMillis = notif.createdAtMillis
            )
        }

        // 17. Settings Destinations (badged "Settings" under More)
        for (dest in SearchSettingsDestination.entries) {
            out += IndexedEntry(
                entityKind = SearchEntityKind.SETTINGS_DESTINATION,
                canonicalId = dest.id,
                title = dest.title,
                subtitle = dest.subtitle,
                badgeLabel = "Settings",
                courseId = null,
                courseCode = null,
                termId = null,
                isCurrentTerm = true,
                category = SearchCategory.MORE,
                metadataText = "${dest.title} ${dest.keywords} settings",
                bodyText = dest.subtitle,
                fallbackSnippetText = dest.subtitle,
                routeTarget = SearchRouteTarget.SettingsDestination(dest)
            )
        }

        return out
    }

    private fun moreToolTitle(kind: CourseMoreToolKind, specificTitle: String?): String = when (kind) {
        CourseMoreToolKind.ANNOUNCEMENTS -> "Announcements"
        CourseMoreToolKind.DISCUSSIONS -> "Discussions"
        CourseMoreToolKind.GROUPS -> "Groups"
        CourseMoreToolKind.CHECKLISTS -> "Checklists"
        CourseMoreToolKind.SURVEYS -> "Surveys"
        CourseMoreToolKind.AWARDS -> "Awards"
        CourseMoreToolKind.PEOPLE -> "Classlist & People"
        CourseMoreToolKind.COURSE_SPECIFIC -> specificTitle ?: "Course Tool"
    }
}
