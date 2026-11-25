import Foundation

/// Pure-Foundation universal search engine across all 17 authorized academic types.
/// Enforces NL query parsing, course/term/completion filters, post-first gating,
/// locked exam & class-stats exclusions, PDF 1-result merging, and tier ranking.
public final class SearchEngine: @unchecked Sendable {

    public let pdfIndex: PdfTextIndex

    public init(pdfIndex: PdfTextIndex = PdfTextIndex()) {
        self.pdfIndex = pdfIndex
    }

    // MARK: - Main Search Entry Point

    /// Executes a search against the provided academic data & preferences.
    public func search(
        filter: SearchFilter,
        snapshot: AcademicSnapshot,
        persistedState: NikuPersistedState,
        topicsByCourseId: [String: [DiscussionTopic]],
        hasUserPostedInTopic: (String) -> Bool,
        referenceDate: Date,
        calendar: Calendar
    ) -> [SearchResult] {
        let rawQuery = filter.query.trimmingCharacters(in: .whitespacesAndNewlines)
        let parsedNL = NaturalLanguageParser.parse(rawQuery)
        let hasTextQuery = !rawQuery.isEmpty
        let allCourseIds = Set(snapshot.courses.map(\.id))

        // When query is blank and all filters are default, return [] (UI shows Recent Searches / Recently Opened).
        if !hasTextQuery && filter.isDefault(allCourseIds: allCourseIds) {
            return []
        }

        let queryTokens = parsedNL.remainingTokens
        let expandedQueryTokens = TextNormalizer.expandCourseCodeTokens(queryTokens)
        let normalizedRemainder = queryTokens.joined(separator: " ")

        let currentTermIds = Set(snapshot.terms.filter(\.isCurrent).map(\.id))
        let courseById = Dictionary(uniqueKeysWithValues: snapshot.courses.map { ($0.id, $0) })

        var results: [SearchResult] = []
        let activeCompletionFilter = effectiveCompletionFilter(filter: filter, parsedNL: parsedNL)

        func matchesTerm(termId: String?) -> Bool {
            switch filter.termFilter {
            case .all:
                return true
            case .current:
                guard let termId else { return true } // global items match All & Current
                return currentTermIds.contains(termId)
            case .archived:
                guard let termId else { return false } // global items excluded under Archived
                return !currentTermIds.contains(termId)
            }
        }

        func matchesCourseScope(_ courseId: String?) -> Bool {
            guard let courseId else {
                return true // global items (PersonalTask, ExternalEvent, Settings)
            }
            // Empty selectedCourseIds = 0 courses selected (never falls back to all)
            return filter.selectedCourseIds.contains(courseId)
        }

        // 1. Courses & CourseInfo / Syllabus overview (.courses)
        if filter.category == .all || filter.category == .courses {
            if activeCompletionFilter == .all && parsedNL.deadlineModifier == nil && !parsedNL.statusModifiers.contains(.unread) {
                for course in snapshot.courses {
                    guard matchesCourseScope(course.id), matchesTerm(termId: course.termId) else { continue }
                    let isCurrent = currentTermIds.contains(course.termId)

                    let eval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [course.code, course.title, course.brightspaceCourseCode],
                        metadataFields: [course.instructorName, course.section, course.location, course.meetingSummary],
                        bodyFields: [course.courseDescription, course.syllabusSummary]
                    )
                    guard eval.quality != .none else { continue }

                    let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                    let snippetSource = !course.courseDescription.isEmpty ? course.courseDescription : course.instructorName
                    let snippet = SnippetBuilder.buildSnippet(from: snippetSource, queryTokens: queryTokens)

                    let score = SearchRanking.score(
                        entityKind: .course,
                        matchQuality: eval.quality,
                        extraFieldMatches: eval.extraMatches,
                        category: filter.category,
                        queryTokens: expandedQueryTokens,
                        isCurrentTerm: isCurrent
                    )

                    results.append(SearchResult(
                        id: "search:course:\(course.id)",
                        entityKind: .course,
                        canonicalId: course.id,
                        title: "\(course.code) — \(course.title)",
                        subtitle: "\(course.instructorName) • \(isCurrent ? "Current" : "Archived")",
                        snippet: snippet,
                        courseId: course.id,
                        courseCode: course.code,
                        courseColorToken: colorToken,
                        systemImage: "books.vertical",
                        score: score,
                        navigationTarget: .route(.course(courseId: course.id, initialCategory: .overview)),
                        isCurrentTerm: isCurrent
                    ))
                }
            }
        }

        // 2. GradeItems + Category Weights (+ ClassStatistics ONLY when classStatsPermitted == true) (.courses)
        if filter.category == .all || filter.category == .courses {
            if activeCompletionFilter == .all && parsedNL.deadlineModifier == nil && !parsedNL.statusModifiers.contains(.unread) {
                for gradeItem in snapshot.gradeItems {
                    guard let course = courseById[gradeItem.courseId],
                          matchesCourseScope(course.id),
                          matchesTerm(termId: course.termId) else { continue }
                    let isCurrent = currentTermIds.contains(course.termId)

                    // Strict exclusion: NEVER include class statistics text if restricted
                    let statsPermitted = course.classStatsPermitted && gradeItem.classStatsPermitted
                    var metadataFields = [course.code, course.title]
                    if statsPermitted, let stats = gradeItem.classStatistics {
                        metadataFields.append(String(format: "class average mean %.1f median %.1f", stats.meanPercent, stats.medianPercent))
                    }
                    let bodyFields = [gradeItem.instructorFeedback ?? ""]

                    let eval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [gradeItem.title],
                        metadataFields: metadataFields,
                        bodyFields: bodyFields
                    )
                    guard eval.quality != .none else { continue }

                    let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                    var subtitleParts = [course.code, "Grade"]
                    if let earned = gradeItem.pointsEarned {
                        subtitleParts.append("\(Int(earned))/\(Int(gradeItem.pointsPossible)) pts")
                    }
                    if statsPermitted, let stats = gradeItem.classStatistics {
                        subtitleParts.append(String(format: "Class Avg %.0f%%", stats.meanPercent))
                    }
                    let snippetText = gradeItem.instructorFeedback ?? "\(gradeItem.title) (\(Int(gradeItem.weightPercent))% weight)"
                    let snippet = SnippetBuilder.buildSnippet(from: snippetText, queryTokens: queryTokens)

                    let score = SearchRanking.score(
                        entityKind: .gradeItem,
                        matchQuality: eval.quality,
                        extraFieldMatches: eval.extraMatches,
                        category: filter.category,
                        queryTokens: expandedQueryTokens,
                        isCurrentTerm: isCurrent
                    )

                    results.append(SearchResult(
                        id: "search:grade:\(gradeItem.id)",
                        entityKind: .gradeItem,
                        canonicalId: gradeItem.id,
                        title: gradeItem.title,
                        subtitle: subtitleParts.joined(separator: " • "),
                        snippet: snippet,
                        courseId: course.id,
                        courseCode: course.code,
                        courseColorToken: colorToken,
                        systemImage: "chart.bar",
                        score: score,
                        navigationTarget: .route(.course(courseId: course.id, initialCategory: .grades)),
                        isCurrentTerm: isCurrent,
                        recencyDate: gradeItem.gradedAt
                    ))
                }
            }
        }

        // 3. Activities, PersonalTasks, ExternalEvents (.activities)
        if filter.category == .all || filter.category == .activities {
            // 3a. Academic Activities
            for activity in snapshot.activities {
                guard let course = courseById[activity.courseId],
                      matchesCourseScope(course.id),
                      matchesTerm(termId: course.termId) else { continue }

                let isCurrent = currentTermIds.contains(course.termId)
                let isSubmittedOrGraded = persistedState.taskSubmissions[activity.id] != nil || activity.brightspaceStatus.isSubmitted
                let isCompleted = persistedState.manualCompletionItemIds.contains(activity.id) || isSubmittedOrGraded

                if !matchesCompletionAndStatus(
                    isCompleted: isCompleted,
                    isSubmittedOrGraded: isSubmittedOrGraded,
                    completionFilter: activeCompletionFilter,
                    statusModifiers: parsedNL.statusModifiers
                ) {
                    continue
                }

                if let dlMod = parsedNL.deadlineModifier {
                    guard NaturalLanguageParser.matchesDeadline(
                        activity.dueDate,
                        isCompleted: isCompleted,
                        modifier: dlMod,
                        referenceDate: referenceDate,
                        calendar: calendar
                    ) else { continue }
                }

                // Strict exclusion: NEVER index protected/proctored quiz/exam question bodies or instructions;
                // only visible schedule/title metadata when requiresLockDownBrowser == true.
                let bodyFields: [String] = activity.requiresLockDownBrowser
                    ? []
                    : ([activity.instructions] + activity.rubricHighlights)

                let eval = evaluateMatch(
                    hasTextQuery: hasTextQuery,
                    parsedNL: parsedNL,
                    normalizedQuery: normalizedRemainder,
                    queryTokens: queryTokens,
                    expandedTokens: expandedQueryTokens,
                    titleFields: [activity.title],
                    metadataFields: [course.code, course.title, activity.type.displayName, activity.locationOrMode],
                    bodyFields: bodyFields
                )
                guard eval.quality != .none else { continue }

                let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                let snippetSource = activity.requiresLockDownBrowser
                    ? "\(activity.locationOrMode) • Proctored assessment"
                    : (activity.instructions.isEmpty ? activity.title : activity.instructions)
                let snippet = SnippetBuilder.buildSnippet(from: snippetSource, queryTokens: queryTokens)

                let score = SearchRanking.score(
                    entityKind: .activity,
                    matchQuality: eval.quality,
                    extraFieldMatches: eval.extraMatches,
                    category: filter.category,
                    queryTokens: expandedQueryTokens,
                    isCurrentTerm: isCurrent
                )

                // If discussion activity & requiresPostFirst gated, always route to topic gate
                let navTarget: SearchNavigationTarget
                if activity.type == .discussion,
                   let topics = topicsByCourseId[course.id],
                   let topic = topics.first(where: { $0.id == activity.id || $0.activityId == activity.id }) {
                    navTarget = .route(.discussionTopic(courseId: course.id, topicId: topic.id))
                } else {
                    navTarget = .route(.taskDetail(taskId: activity.id))
                }

                results.append(SearchResult(
                    id: "search:activity:\(activity.id)",
                    entityKind: .activity,
                    canonicalId: activity.id,
                    title: activity.title,
                    subtitle: "\(course.code) • \(activity.type.displayName)",
                    snippet: snippet,
                    courseId: course.id,
                    courseCode: course.code,
                    courseColorToken: colorToken,
                    systemImage: activitySystemImage(activity.type),
                    score: score,
                    navigationTarget: navTarget,
                    isCurrentTerm: isCurrent,
                    dueDate: activity.dueDate
                ))

                // 3a-ii. Reference Attachments (under .content or .all)
                if (filter.category == .all || filter.category == .content),
                   !activity.requiresLockDownBrowser,
                   activeCompletionFilter == .all,
                   parsedNL.deadlineModifier == nil,
                   !parsedNL.statusModifiers.contains(.unread) {
                    for att in activity.referenceAttachments {
                        let attEval = evaluateMatch(
                            hasTextQuery: hasTextQuery,
                            parsedNL: parsedNL,
                            normalizedQuery: normalizedRemainder,
                            queryTokens: queryTokens,
                            expandedTokens: expandedQueryTokens,
                            titleFields: [att.title],
                            metadataFields: [course.code, activity.title, att.kind.displayName],
                            bodyFields: [att.summary, att.bodyNotes]
                        )
                        guard attEval.quality != .none else { continue }

                        let attSnippet = SnippetBuilder.buildSnippet(
                            from: att.summary.isEmpty ? att.bodyNotes : att.summary,
                            queryTokens: queryTokens
                        )
                        let attScore = SearchRanking.score(
                            entityKind: .attachment,
                            matchQuality: attEval.quality,
                            extraFieldMatches: attEval.extraMatches,
                            category: filter.category,
                            queryTokens: expandedQueryTokens,
                            isCurrentTerm: isCurrent
                        )

                        results.append(SearchResult(
                            id: "search:refatt:\(att.id)",
                            entityKind: .attachment,
                            canonicalId: att.id,
                            title: att.title,
                            subtitle: "\(course.code) • \(activity.title) • \(att.kind.displayName)",
                            snippet: attSnippet,
                            courseId: course.id,
                            courseCode: course.code,
                            courseColorToken: colorToken,
                            systemImage: "paperclip",
                            score: attScore,
                            navigationTarget: .referenceAttachmentViewer(
                                courseId: course.id,
                                activityId: activity.id,
                                attachmentId: att.id
                            ),
                            isCurrentTerm: isCurrent
                        ))
                    }
                }
            }

            // 3b. Personal Tasks (global: termId == nil -> matches .all and .current, excluded under .archived)
            if matchesTerm(termId: nil), !parsedNL.statusModifiers.contains(.unread) {
                for task in persistedState.personalTasks {
                    let isCompleted = persistedState.manualCompletionItemIds.contains(task.id)
                    if !matchesCompletionAndStatus(
                        isCompleted: isCompleted,
                        isSubmittedOrGraded: false,
                        completionFilter: activeCompletionFilter,
                        statusModifiers: parsedNL.statusModifiers
                    ) {
                        continue
                    }

                    if let dlMod = parsedNL.deadlineModifier {
                        guard NaturalLanguageParser.matchesDeadline(
                            task.dueDate,
                            isCompleted: isCompleted,
                            modifier: dlMod,
                            referenceDate: referenceDate,
                            calendar: calendar
                        ) else { continue }
                    }

                    let eval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [task.title],
                        metadataFields: ["Personal Task"],
                        bodyFields: [task.description ?? ""]
                    )
                    guard eval.quality != .none else { continue }

                    let snippet = SnippetBuilder.buildSnippet(
                        from: task.description ?? task.title,
                        queryTokens: queryTokens
                    )
                    let score = SearchRanking.score(
                        entityKind: .personalTask,
                        matchQuality: eval.quality,
                        extraFieldMatches: eval.extraMatches,
                        category: filter.category,
                        queryTokens: expandedQueryTokens,
                        isCurrentTerm: true
                    )

                    results.append(SearchResult(
                        id: "search:personal:\(task.id)",
                        entityKind: .personalTask,
                        canonicalId: task.id,
                        title: task.title,
                        subtitle: "Personal Task",
                        snippet: snippet,
                        courseId: nil,
                        courseCode: "Personal",
                        courseColorToken: .amber,
                        systemImage: activitySystemImage(.personal),
                        score: score,
                        navigationTarget: .route(.taskDetail(taskId: task.id)),
                        isCurrentTerm: true,
                        dueDate: task.dueDate
                    ))
                }
            }

            // 3c. External Events (global: matches .all and .current, excluded under .archived; non-completable -> only under .all completion)
            if matchesTerm(termId: nil), activeCompletionFilter == .all, !parsedNL.statusModifiers.contains(.unread) {
                for event in snapshot.externalEvents {
                    if let dlMod = parsedNL.deadlineModifier {
                        guard NaturalLanguageParser.matchesDeadline(
                            event.startTime,
                            isCompleted: false,
                            modifier: dlMod,
                            referenceDate: referenceDate,
                            calendar: calendar
                        ) else { continue }
                    }

                    let eval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [event.title],
                        metadataFields: [event.category, event.organizer, event.location],
                        bodyFields: [event.description]
                    )
                    guard eval.quality != .none else { continue }

                    let snippet = SnippetBuilder.buildSnippet(from: event.description, queryTokens: queryTokens)
                    let score = SearchRanking.score(
                        entityKind: .externalEvent,
                        matchQuality: eval.quality,
                        extraFieldMatches: eval.extraMatches,
                        category: filter.category,
                        queryTokens: expandedQueryTokens,
                        isCurrentTerm: true
                    )

                    results.append(SearchResult(
                        id: "search:event:\(event.id)",
                        entityKind: .externalEvent,
                        canonicalId: event.id,
                        title: event.title,
                        subtitle: "\(event.category) • \(event.location)",
                        snippet: snippet,
                        courseId: nil,
                        courseCode: event.category,
                        courseColorToken: .teal,
                        systemImage: "calendar.badge.clock",
                        score: score,
                        navigationTarget: .route(.externalEvent(eventId: event.id)),
                        isCurrentTerm: true,
                        dueDate: event.startTime
                    ))
                }
            }
        }

        // 4. Content Modules, Content Items & Cached PDF Full-Text (.content)
        if filter.category == .all || filter.category == .content {
            if activeCompletionFilter == .all && parsedNL.deadlineModifier == nil && !parsedNL.statusModifiers.contains(.unread) {
                // Pre-run PDF full-text matches so we merge 1:1 with ContentItem metadata -> 1 canonical result per PDF!
                let pdfHitsByItemId: [String: PdfTextIndex.PdfQueryResult]
                if !queryTokens.isEmpty {
                    let hits = pdfIndex.search(query: normalizedRemainder)
                    pdfHitsByItemId = Dictionary(uniqueKeysWithValues: hits.map { ($0.contentItemId, $0) })
                } else {
                    pdfHitsByItemId = [:]
                }

                // 4a. Content Items (+ merged PDF full-text)
                for item in snapshot.contentItems {
                    guard let course = courseById[item.courseId],
                          matchesCourseScope(course.id),
                          matchesTerm(termId: course.termId) else { continue }
                    let isCurrent = currentTermIds.contains(course.termId)
                    let pdfHit = pdfHitsByItemId[item.id]

                    // Strict exclusion: do NOT expose bodyNotes for requiresLockDownBrowser items
                    let bodyFields: [String] = item.requiresLockDownBrowser
                        ? []
                        : [item.summary, item.bodyNotes]

                    let eval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [item.title],
                        metadataFields: [course.code, course.title, item.kind.displayName],
                        bodyFields: bodyFields
                    )

                    guard eval.quality != .none || pdfHit != nil else { continue }

                    let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                    let effectiveQuality: MatchQuality = eval.quality != .none ? eval.quality : .bodyOnly
                    let occCount = pdfHit?.totalOccurrences ?? 0

                    let score = SearchRanking.score(
                        entityKind: pdfHit != nil ? .pdfContent : .contentItem,
                        matchQuality: effectiveQuality,
                        extraFieldMatches: eval.extraMatches,
                        pdfOccurrences: occCount,
                        category: filter.category,
                        queryTokens: expandedQueryTokens,
                        isCurrentTerm: isCurrent
                    )

                    let subtitle: String
                    let snippet: SearchSnippet
                    let navTarget: SearchNavigationTarget

                    if let pdfHit {
                        let matchWord = pdfHit.totalOccurrences == 1 ? "1 match" : "\(pdfHit.totalOccurrences) matches"
                        let pageLabel = "Page \(pdfHit.topMatchingPageIndex + 1)"
                        subtitle = "\(course.code) • \(matchWord) • \(pageLabel)"
                        snippet = SnippetBuilder.buildSnippet(from: pdfHit.snippetText, queryTokens: queryTokens)
                        navTarget = .pdfViewer(
                            contentItemId: item.id,
                            courseId: item.courseId,
                            pageIndex: pdfHit.topMatchingPageIndex,
                            searchQuery: queryTokens.joined(separator: " ")
                        )
                    } else {
                        subtitle = "\(course.code) • \(item.kind.displayName)"
                        let snippetSource = item.requiresLockDownBrowser
                            ? "Proctored browser required"
                            : (!item.summary.isEmpty ? item.summary : (!item.bodyNotes.isEmpty ? item.bodyNotes : item.title))
                        snippet = SnippetBuilder.buildSnippet(from: snippetSource, queryTokens: queryTokens)
                        navTarget = .route(.contentPreview(courseId: item.courseId, contentId: item.id))
                    }

                    results.append(SearchResult(
                        id: "search:content:\(item.id)",
                        entityKind: .contentItem,
                        canonicalId: item.id,
                        title: item.title,
                        subtitle: subtitle,
                        snippet: snippet,
                        courseId: item.courseId,
                        courseCode: course.code,
                        courseColorToken: colorToken,
                        systemImage: contentItemSystemImage(item.kind),
                        score: score,
                        navigationTarget: navTarget,
                        isCurrentTerm: isCurrent,
                        recencyDate: item.updatedAt,
                        pdfOccurrenceCount: pdfHit?.totalOccurrences,
                        pdfTargetPageIndex: pdfHit?.topMatchingPageIndex
                    ))
                }

                // 4b. Content Modules
                for module in snapshot.modules {
                    guard let course = courseById[module.courseId],
                          matchesCourseScope(course.id),
                          matchesTerm(termId: course.termId) else { continue }
                    let isCurrent = currentTermIds.contains(course.termId)

                    let eval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [module.title],
                        metadataFields: [course.code, course.title, "Module"],
                        bodyFields: [module.summary]
                    )
                    guard eval.quality != .none else { continue }

                    let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                    let snippet = SnippetBuilder.buildSnippet(from: module.summary, queryTokens: queryTokens)
                    let score = SearchRanking.score(
                        entityKind: .contentModule,
                        matchQuality: eval.quality,
                        extraFieldMatches: eval.extraMatches,
                        category: filter.category,
                        queryTokens: expandedQueryTokens,
                        isCurrentTerm: isCurrent
                    )

                    results.append(SearchResult(
                        id: "search:module:\(module.id)",
                        entityKind: .contentModule,
                        canonicalId: module.id,
                        title: module.title,
                        subtitle: "\(course.code) • Module",
                        snippet: snippet,
                        courseId: module.courseId,
                        courseCode: course.code,
                        courseColorToken: colorToken,
                        systemImage: "folder",
                        score: score,
                        navigationTarget: .route(.courseModule(courseId: module.courseId, moduleId: module.id)),
                        isCurrentTerm: isCurrent
                    ))
                }
            }
        }

        // 5. Discussions (Topic, unlocked Thread, unlocked Post/Reply — strict requiresPostFirst enforcement) (.discussions)
        if filter.category == .all || filter.category == .discussions {
            let studentName = snapshot.config.studentProfile.fullName
            for course in snapshot.courses {
                guard matchesCourseScope(course.id), matchesTerm(termId: course.termId) else { continue }
                let isCurrent = currentTermIds.contains(course.termId)
                let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                let topics = topicsByCourseId[course.id] ?? []

                for topic in topics {
                    let hasPosted = hasUserPostedInTopic(topic.id)
                    let isGated = topic.requiresPostFirst && !hasPosted

                    // 5a. Discussion Topic (title + prompt always searchable; tap routes to topic gate if gated)
                    let topicEval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [topic.title],
                        metadataFields: [course.code, "Discussion Topic"],
                        bodyFields: [topic.prompt]
                    )

                    let topicCompletionMatches = activeCompletionFilter == .all && !parsedNL.statusModifiers.contains(.unread)
                    let topicDeadlineMatches: Bool
                    if let dlMod = parsedNL.deadlineModifier {
                        if let due = topic.dueDate {
                            topicDeadlineMatches = NaturalLanguageParser.matchesDeadline(
                                due,
                                isCompleted: hasPosted,
                                modifier: dlMod,
                                referenceDate: referenceDate,
                                calendar: calendar
                            )
                        } else {
                            topicDeadlineMatches = false
                        }
                    } else {
                        topicDeadlineMatches = true
                    }

                    if topicEval.quality != .none && topicCompletionMatches && topicDeadlineMatches {
                        let snippetSource = isGated
                            ? "Post-First required before viewing classmate replies"
                            : topic.prompt
                        let snippet = SnippetBuilder.buildSnippet(from: snippetSource, queryTokens: queryTokens)
                        let score = SearchRanking.score(
                            entityKind: .discussionTopic,
                            matchQuality: topicEval.quality,
                            extraFieldMatches: topicEval.extraMatches,
                            category: filter.category,
                            queryTokens: expandedQueryTokens,
                            isCurrentTerm: isCurrent
                        )

                        results.append(SearchResult(
                            id: "search:disctopic:\(topic.id)",
                            entityKind: .discussionTopic,
                            canonicalId: topic.id,
                            title: topic.title,
                            subtitle: "\(course.code) • Discussion\(isGated ? " • Must Post First" : "")",
                            snippet: snippet,
                            courseId: course.id,
                            courseCode: course.code,
                            courseColorToken: colorToken,
                            systemImage: "bubble.left.and.bubble.right",
                            score: score,
                            navigationTarget: .route(.discussionTopic(courseId: course.id, topicId: topic.id)),
                            isCurrentTerm: isCurrent,
                            dueDate: topic.dueDate,
                            isPostFirstGated: isGated
                        ))
                    }

                    // 5b. Threads & Posts (ONLY visible if NOT post-first gated, OR authored by the student!)
                    guard activeCompletionFilter == .all && parsedNL.deadlineModifier == nil && !parsedNL.statusModifiers.contains(.unread) else {
                        continue
                    }

                    for thread in topic.threads {
                        let isOwnThread = thread.starterPost.authorName == studentName
                        if isGated && !isOwnThread {
                            continue // NEVER leak classmate threads while gated!
                        }

                        let threadEval = evaluateMatch(
                            hasTextQuery: hasTextQuery,
                            parsedNL: parsedNL,
                            normalizedQuery: normalizedRemainder,
                            queryTokens: queryTokens,
                            expandedTokens: expandedQueryTokens,
                            titleFields: [thread.title],
                            metadataFields: [course.code, topic.title, thread.starterPost.authorName, "Thread"],
                            bodyFields: [thread.starterPost.body]
                        )

                        if threadEval.quality != .none {
                            let snippet = SnippetBuilder.buildSnippet(from: thread.starterPost.body, queryTokens: queryTokens)
                            let score = SearchRanking.score(
                                entityKind: .discussionThread,
                                matchQuality: threadEval.quality,
                                extraFieldMatches: threadEval.extraMatches,
                                category: filter.category,
                                queryTokens: expandedQueryTokens,
                                isCurrentTerm: isCurrent
                            )

                            let target: AppRoute = isGated
                                ? .discussionTopic(courseId: course.id, topicId: topic.id)
                                : .discussionThread(courseId: course.id, topicId: topic.id, threadId: thread.id)

                            results.append(SearchResult(
                                id: "search:discthread:\(thread.id)",
                                entityKind: .discussionThread,
                                canonicalId: thread.id,
                                title: thread.title,
                                subtitle: "\(course.code) • \(topic.title) • \(thread.starterPost.authorName)",
                                snippet: snippet,
                                courseId: course.id,
                                courseCode: course.code,
                                courseColorToken: colorToken,
                                systemImage: "text.bubble",
                                score: score,
                                navigationTarget: .route(target),
                                isCurrentTerm: isCurrent,
                                recencyDate: thread.starterPost.postedAt,
                                isPostFirstGated: isGated
                            ))
                        }

                        // Individual Replies
                        for reply in thread.replies {
                            let isOwnReply = reply.authorName == studentName
                            if isGated && !isOwnReply {
                                continue // NEVER leak classmate replies while gated!
                            }

                            let replyEval = evaluateMatch(
                                hasTextQuery: hasTextQuery,
                                parsedNL: parsedNL,
                                normalizedQuery: normalizedRemainder,
                                queryTokens: queryTokens,
                                expandedTokens: expandedQueryTokens,
                                titleFields: [],
                                metadataFields: [course.code, topic.title, thread.title, reply.authorName, "Reply"],
                                bodyFields: [reply.body]
                            )
                            guard replyEval.quality != .none else { continue }

                            let snippet = SnippetBuilder.buildSnippet(from: reply.body, queryTokens: queryTokens)
                            let score = SearchRanking.score(
                                entityKind: .discussionPost,
                                matchQuality: replyEval.quality,
                                extraFieldMatches: replyEval.extraMatches,
                                category: filter.category,
                                queryTokens: expandedQueryTokens,
                                isCurrentTerm: isCurrent
                            )

                            let target: AppRoute = isGated
                                ? .discussionTopic(courseId: course.id, topicId: topic.id)
                                : .discussionThreadHighlighted(
                                    courseId: course.id,
                                    topicId: topic.id,
                                    threadId: thread.id,
                                    highlightedPostId: reply.id
                                )

                            results.append(SearchResult(
                                id: "search:discpost:\(reply.id)",
                                entityKind: .discussionPost,
                                canonicalId: reply.id,
                                title: "\(reply.authorName) on \(thread.title)",
                                subtitle: "\(course.code) • Reply in \(topic.title)",
                                snippet: snippet,
                                courseId: course.id,
                                courseCode: course.code,
                                courseColorToken: colorToken,
                                systemImage: "arrowshape.turn.up.left",
                                score: score,
                                navigationTarget: .route(target),
                                isCurrentTerm: isCurrent,
                                recencyDate: reply.postedAt,
                                isPostFirstGated: isGated
                            ))
                        }
                    }
                }
            }
        }

        // 6. Updates: Announcements & Notifications (.updates)
        if filter.category == .all || filter.category == .updates {
            if activeCompletionFilter == .all && parsedNL.deadlineModifier == nil {
                // 6a. Announcements
                for ann in snapshot.announcements {
                    guard let course = courseById[ann.courseId],
                          matchesCourseScope(course.id),
                          matchesTerm(termId: course.termId) else { continue }
                    let isRead = ann.isRead || persistedState.readAnnouncementIds.contains(ann.id)
                    if parsedNL.statusModifiers.contains(.unread) && isRead { continue }

                    let isCurrent = currentTermIds.contains(course.termId)
                    let eval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [ann.title],
                        metadataFields: [course.code, course.title, ann.authorName, "Announcement"],
                        bodyFields: [ann.body]
                    )
                    guard eval.quality != .none else { continue }

                    let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                    let snippet = SnippetBuilder.buildSnippet(from: ann.body, queryTokens: queryTokens)
                    let score = SearchRanking.score(
                        entityKind: .announcement,
                        matchQuality: eval.quality,
                        extraFieldMatches: eval.extraMatches,
                        category: filter.category,
                        queryTokens: expandedQueryTokens,
                        isCurrentTerm: isCurrent
                    )

                    results.append(SearchResult(
                        id: "search:ann:\(ann.id)",
                        entityKind: .announcement,
                        canonicalId: ann.id,
                        title: ann.title,
                        subtitle: "\(course.code) • Announcement • \(ann.authorName)",
                        snippet: snippet,
                        courseId: ann.courseId,
                        courseCode: course.code,
                        courseColorToken: colorToken,
                        systemImage: "megaphone",
                        score: score,
                        navigationTarget: .route(.announcementDetail(courseId: ann.courseId, announcementId: ann.id)),
                        isCurrentTerm: isCurrent,
                        recencyDate: ann.publishedAt
                    ))

                    // Announcement attachments (under .content or .all)
                    if (filter.category == .all || filter.category == .content), !parsedNL.statusModifiers.contains(.unread) {
                        for att in ann.attachments {
                            let attEval = evaluateMatch(
                                hasTextQuery: hasTextQuery,
                                parsedNL: parsedNL,
                                normalizedQuery: normalizedRemainder,
                                queryTokens: queryTokens,
                                expandedTokens: expandedQueryTokens,
                                titleFields: [att.name],
                                metadataFields: [course.code, ann.title, att.kind.displayName],
                                bodyFields: []
                            )
                            guard attEval.quality != .none else { continue }
                            let attScore = SearchRanking.score(
                                entityKind: .attachment,
                                matchQuality: attEval.quality,
                                category: filter.category,
                                queryTokens: expandedQueryTokens,
                                isCurrentTerm: isCurrent
                            )
                            results.append(SearchResult(
                                id: "search:annatt:\(att.id)",
                                entityKind: .attachment,
                                canonicalId: att.id,
                                title: att.name,
                                subtitle: "\(course.code) • Attachment • \(att.formattedSize)",
                                snippet: SearchSnippet(text: "From announcement: \(ann.title)"),
                                courseId: ann.courseId,
                                courseCode: course.code,
                                courseColorToken: colorToken,
                                systemImage: "paperclip",
                                score: attScore,
                                navigationTarget: .announcementAttachmentViewer(
                                    courseId: ann.courseId,
                                    announcementId: ann.id,
                                    attachmentId: att.id
                                ),
                                isCurrentTerm: isCurrent,
                                recencyDate: ann.publishedAt
                            ))
                        }
                    }
                }

                // 6b. Notifications
                for notification in snapshot.notifications {
                    guard let course = courseById[notification.courseId],
                          matchesCourseScope(course.id),
                          matchesTerm(termId: course.termId) else { continue }
                    let isRead = persistedState.readNotificationIds.contains(notification.id)
                    if parsedNL.statusModifiers.contains(.unread) && isRead { continue }

                    let isCurrent = currentTermIds.contains(course.termId)
                    let eval = evaluateMatch(
                        hasTextQuery: hasTextQuery,
                        parsedNL: parsedNL,
                        normalizedQuery: normalizedRemainder,
                        queryTokens: queryTokens,
                        expandedTokens: expandedQueryTokens,
                        titleFields: [notification.title],
                        metadataFields: [course.code, course.title, notification.category.displayName, isRead ? "read" : "unread"],
                        bodyFields: [notification.message]
                    )
                    guard eval.quality != .none else { continue }

                    let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                    let snippet = SnippetBuilder.buildSnippet(from: notification.message, queryTokens: queryTokens)
                    let score = SearchRanking.score(
                        entityKind: .notification,
                        matchQuality: eval.quality,
                        extraFieldMatches: eval.extraMatches,
                        category: filter.category,
                        queryTokens: expandedQueryTokens,
                        isCurrentTerm: isCurrent
                    )

                    results.append(SearchResult(
                        id: "search:notification:\(notification.id)",
                        entityKind: .notification,
                        canonicalId: notification.id,
                        title: notification.title,
                        subtitle: "\(course.code) • \(notification.category.displayName)\(isRead ? "" : " • Unread")",
                        snippet: snippet,
                        courseId: notification.courseId,
                        courseCode: course.code,
                        courseColorToken: colorToken,
                        systemImage: notificationSystemImage(notification.category),
                        score: score,
                        navigationTarget: .notificationTarget(
                            courseId: notification.courseId,
                            notificationId: notification.id,
                            target: notification.target
                        ),
                        isCurrentTerm: isCurrent,
                        recencyDate: notification.timestamp
                    ))
                }
            }
        }

        // 7. More: CourseMoreTools + Settings Actions (.more) — clearly badged `Course Tool` vs `Settings`
        if filter.category == .all || filter.category == .more {
            if activeCompletionFilter == .all && parsedNL.deadlineModifier == nil && !parsedNL.statusModifiers.contains(.unread) {
                // 7a. CourseMoreTools
                for course in snapshot.courses {
                    guard matchesCourseScope(course.id), matchesTerm(termId: course.termId) else { continue }
                    let isCurrent = currentTermIds.contains(course.termId)
                    let colorToken = persistedState.coursePreferences[course.id]?.colorToken ?? course.defaultColor
                    let moreData = snapshot.moreDataByCourseId[course.id] ?? CourseMoreData()

                    for tool in course.enabledMoreTools {
                        var extraTexts = [tool.subtitle]
                        if tool == .groups {
                            extraTexts += moreData.groups.map { "\($0.groupName) \($0.topic)" }
                        } else if tool == .checklists {
                            extraTexts += moreData.checklistItems.map { "\($0.title) \($0.detail)" }
                        } else if tool == .surveys {
                            extraTexts += moreData.surveys.map { "\($0.title) \($0.prompt)" }
                        } else if tool == .awards {
                            extraTexts += moreData.awards.map { "\($0.title) \($0.criteria)" }
                        } else if tool == .people {
                            extraTexts += moreData.people.map { "\($0.name) \($0.role)" }
                        } else {
                            extraTexts += moreData.specialtyTools.filter { $0.tool == tool }.map { "\($0.headline) \($0.details)" }
                        }

                        let eval = evaluateMatch(
                            hasTextQuery: hasTextQuery,
                            parsedNL: parsedNL,
                            normalizedQuery: normalizedRemainder,
                            queryTokens: queryTokens,
                            expandedTokens: expandedQueryTokens,
                            titleFields: [tool.title],
                            metadataFields: [course.code, course.title, "Course Tool"],
                            bodyFields: extraTexts
                        )
                        guard eval.quality != .none else { continue }

                        let snippet = SnippetBuilder.buildSnippet(from: tool.subtitle, queryTokens: queryTokens)
                        let score = SearchRanking.score(
                            entityKind: .courseMoreTool,
                            matchQuality: eval.quality,
                            extraFieldMatches: eval.extraMatches,
                            category: filter.category,
                            queryTokens: expandedQueryTokens,
                            isCurrentTerm: isCurrent
                        )

                        results.append(SearchResult(
                            id: "search:tool:\(course.id):\(tool.rawValue)",
                            entityKind: .courseMoreTool,
                            canonicalId: "\(course.id):\(tool.rawValue)",
                            title: tool.title,
                            subtitle: "\(course.code) • \(tool.subtitle)",
                            snippet: snippet,
                            courseId: course.id,
                            courseCode: course.code,
                            courseColorToken: colorToken,
                            systemImage: "ellipsis.circle",
                            score: score,
                            navigationTarget: .route(.courseMoreTool(courseId: course.id, tool: tool)),
                            moreBadge: .courseTool,
                            isCurrentTerm: isCurrent
                        ))
                    }
                }

                // 7b. Settings Destinations & Actions (global: matches .all & .current, excluded under .archived)
                if matchesTerm(termId: nil) {
                    for dest in SettingsDestination.allCases {
                        let eval = evaluateMatch(
                            hasTextQuery: hasTextQuery,
                            parsedNL: parsedNL,
                            normalizedQuery: normalizedRemainder,
                            queryTokens: queryTokens,
                            expandedTokens: expandedQueryTokens,
                            titleFields: [dest.title],
                            metadataFields: ["Settings", dest.keywords],
                            bodyFields: [dest.subtitle]
                        )
                        guard eval.quality != .none else { continue }

                        let snippet = SnippetBuilder.buildSnippet(from: dest.subtitle, queryTokens: queryTokens)
                        let score = SearchRanking.score(
                            entityKind: .settingsAction,
                            matchQuality: eval.quality,
                            extraFieldMatches: eval.extraMatches,
                            category: filter.category,
                            queryTokens: expandedQueryTokens,
                            isCurrentTerm: true
                        )

                        results.append(SearchResult(
                            id: "search:settings:\(dest.rawValue)",
                            entityKind: .settingsAction,
                            canonicalId: dest.rawValue,
                            title: dest.title,
                            subtitle: dest.subtitle,
                            snippet: snippet,
                            courseId: nil,
                            courseCode: nil,
                            courseColorToken: nil,
                            systemImage: dest.systemImage,
                            score: score,
                            navigationTarget: .route(.settingsDestination(dest)),
                            moreBadge: .settings,
                            isCurrentTerm: true
                        ))
                    }
                }
            }
        }

        let deduped = SearchRanking.deduplicate(results)
        return SearchRanking.sort(deduped, prioritizeDueDateUrgency: parsedNL.isPureNaturalLanguage && parsedNL.deadlineModifier != nil)
    }

    // MARK: - Recently Opened Sanitization

    /// Sanitizes persisted recently opened items against current store state, post-first gating, and exclusions.
    public static func sanitizedRecentlyOpened(
        entries: [RecentlyOpenedEntry],
        snapshot: AcademicSnapshot,
        topicsByCourseId: [String: [DiscussionTopic]],
        hasUserPostedInTopic: (String) -> Bool
    ) -> [RecentlyOpenedEntry] {
        entries.filter { entry in
            switch entry.entityKind {
            case .course:
                return snapshot.courses.contains { $0.id == entry.canonicalId }
            case .activity:
                return snapshot.activities.contains { $0.id == entry.canonicalId }
            case .contentItem, .pdfContent:
                return snapshot.contentItems.contains { $0.id == entry.canonicalId }
            case .discussionTopic:
                let topics = entry.courseId.flatMap { topicsByCourseId[$0] } ?? topicsByCourseId.values.flatMap { $0 }
                return topics.contains { $0.id == entry.canonicalId }
            case .discussionThread, .discussionPost:
                guard let topicId = entry.topicId else { return false }
                let topics = entry.courseId.flatMap { topicsByCourseId[$0] } ?? topicsByCourseId.values.flatMap { $0 }
                guard let topic = topics.first(where: { $0.id == topicId }) else { return false }
                if topic.requiresPostFirst && !hasUserPostedInTopic(topic.id) {
                    return false
                }
                return true
            default:
                return true
            }
        }
    }

    // MARK: - Evaluation Helpers

    private struct MatchEvaluation {
        let quality: MatchQuality
        let extraMatches: Int
    }

    private func effectiveCompletionFilter(
        filter: SearchFilter,
        parsedNL: NaturalLanguageParser.ParsedQuery
    ) -> SearchCompletionFilter {
        if filter.completionFilter != .all {
            return filter.completionFilter
        }
        if parsedNL.statusModifiers.contains(.incomplete) {
            return .incomplete
        }
        if parsedNL.statusModifiers.contains(.completed) {
            return .completed
        }
        return .all
    }

    private func matchesCompletionAndStatus(
        isCompleted: Bool,
        isSubmittedOrGraded: Bool,
        completionFilter: SearchCompletionFilter,
        statusModifiers: Set<NaturalLanguageParser.StatusModifier>
    ) -> Bool {
        switch completionFilter {
        case .all:
            break
        case .incomplete:
            if isCompleted { return false }
        case .completed:
            if !isCompleted { return false }
        }

        if statusModifiers.contains(.unread) {
            return false // unread applies to announcements/notifications
        }
        return true
    }

    private func evaluateMatch(
        hasTextQuery: Bool,
        parsedNL: NaturalLanguageParser.ParsedQuery,
        normalizedQuery: String,
        queryTokens: [String],
        expandedTokens: [String],
        titleFields: [String],
        metadataFields: [String],
        bodyFields: [String]
    ) -> MatchEvaluation {
        // Pure NL query or blank query with active category/filter -> automatic metadata match
        if !hasTextQuery || parsedNL.isPureNaturalLanguage {
            return MatchEvaluation(quality: .metadata, extraMatches: 0)
        }
        guard !queryTokens.isEmpty else {
            return MatchEvaluation(quality: .metadata, extraMatches: 0)
        }

        // Tokenize fields with bidirectional course-code expansion
        let titleTokenSets = titleFields.map { TextNormalizer.expandCourseCodeTokens(TextNormalizer.tokenize($0)) }
        let allTitleTokens = titleTokenSets.flatMap { $0 }
        let metadataTokens = TextNormalizer.expandCourseCodeTokens(metadataFields.flatMap { TextNormalizer.tokenize($0) })
        let bodyTokens = TextNormalizer.expandCourseCodeTokens(bodyFields.flatMap { TextNormalizer.tokenize($0) })
        let combinedEntityTokens = allTitleTokens + metadataTokens + bodyTokens

        // Multi-token AND check across the entire entity + course context:
        // every query token must match at least once across title, metadata, or body!
        let allTokensPresent = queryTokens.allSatisfy { qToken in
            let variants = TextNormalizer.expandCourseCodeTokens([qToken])
            return variants.contains { variant in
                TypoTolerance.anyTokenMatches(queryToken: variant, candidateTokens: combinedEntityTokens)
            }
        }
        guard allTokensPresent else {
            return MatchEvaluation(quality: .none, extraMatches: 0)
        }

        // Determine highest MatchQuality tier across title -> metadata -> body.
        // If user included discussion/thread/reply qualifier tokens (which match metadata),
        // evaluate title quality against the remaining non-qualifier tokens when present so
        // adding "thread" lifts the -35 penalty instead of demoting title matches to metadata-only.
        var bestTitleQuality: MatchQuality = .none
        let titleEvalTokens: [String]
        let nonDiscTokens = queryTokens.filter { !SearchRanking.discussionKeywords.contains($0) }
        let qualifierMatchedMetadata = nonDiscTokens.count < queryTokens.count &&
            queryTokens.contains { token in
                SearchRanking.discussionKeywords.contains(token) &&
                TypoTolerance.anyTokenMatches(queryToken: token, candidateTokens: metadataTokens)
            }
        titleEvalTokens = (qualifierMatchedMetadata && !nonDiscTokens.isEmpty) ? nonDiscTokens : queryTokens
        let titleEvalQuery = titleEvalTokens.joined(separator: " ")

        let normalizedTitleStrings = titleFields.map { TextNormalizer.normalize($0) }
        let expandedQueryVariants = TextNormalizer.expandCourseCodeTokens(queryTokens)
        let compactQuery = titleEvalTokens.joined()

        for normTitle in normalizedTitleStrings where !normTitle.isEmpty {
            let compactTitle = normTitle.replacingOccurrences(of: " ", with: "")
            if normTitle == titleEvalQuery || (!compactQuery.isEmpty && compactTitle == compactQuery) {
                bestTitleQuality = max(bestTitleQuality, .exactCourseCodeOrTitle)
            } else if normTitle.hasPrefix(titleEvalQuery) || normTitle.contains(titleEvalQuery) {
                bestTitleQuality = max(bestTitleQuality, .titlePrefixOrPhrase)
            }
        }

        if bestTitleQuality < .multiTokenTitle && !allTitleTokens.isEmpty {
            let allInTitleExact = titleEvalTokens.allSatisfy { qToken in
                let variants = TextNormalizer.expandCourseCodeTokens([qToken])
                return variants.contains { v in
                    allTitleTokens.contains { $0 == v || (v.count >= 2 && $0.hasPrefix(v)) }
                }
            }
            if allInTitleExact {
                bestTitleQuality = max(bestTitleQuality, .multiTokenTitle)
            } else {
                let allInTitleFuzzy = titleEvalTokens.allSatisfy { qToken in
                    let variants = TextNormalizer.expandCourseCodeTokens([qToken])
                    return variants.contains { TypoTolerance.anyTokenMatches(queryToken: $0, candidateTokens: allTitleTokens) }
                }
                if allInTitleFuzzy {
                    bestTitleQuality = max(bestTitleQuality, .fuzzyTitle)
                }
            }
        }

        var extraMatches = 0
        if expandedQueryVariants.contains(where: { TypoTolerance.anyTokenMatches(queryToken: $0, candidateTokens: metadataTokens) }) {
            extraMatches += 1
            if bestTitleQuality == .none {
                bestTitleQuality = .metadata
            }
        }
        if expandedQueryVariants.contains(where: { TypoTolerance.anyTokenMatches(queryToken: $0, candidateTokens: bodyTokens) }) {
            extraMatches += 1
            if bestTitleQuality == .none {
                bestTitleQuality = .bodyOnly
            }
        }

        return MatchEvaluation(quality: bestTitleQuality, extraMatches: extraMatches)
    }

    private func activitySystemImage(_ type: ActivityType) -> String {
        switch type {
        case .assignment: return "doc.text"
        case .discussion: return "bubble.left.and.bubble.right"
        case .quiz: return "checklist"
        case .exam: return "pencil.and.ruler"
        case .project: return "folder.badge.gearshape"
        case .personal: return "person.crop.circle"
        }
    }

    private func notificationSystemImage(_ category: NotificationCategory) -> String {
        switch category {
        case .announcement: return "megaphone"
        case .content: return "doc.richtext"
        case .grade: return "graduationcap"
        case .deadline: return "clock.badge.exclamationmark"
        case .discussion: return "bubble.left.and.text.bubble.right"
        case .quiz: return "checklist"
        }
    }

    private func contentItemSystemImage(_ kind: ContentItemKind) -> String {
        switch kind {
        case .pdf: return "doc.richtext"
        case .document: return "doc.text"
        case .video: return "play.rectangle"
        case .webLink: return "globe"
        case .reading: return "book"
        case .quizLink: return "checklist"
        }
    }
}
