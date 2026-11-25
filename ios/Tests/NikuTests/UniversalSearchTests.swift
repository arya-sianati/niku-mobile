import Foundation
import Testing
@testable import Niku

@Suite("v0.2.1 Universal Search & Spotlight Tests")
struct UniversalSearchTests {

    private func makeRefDate(year: Int = 2026, month: Int = 11, day: Int = 11, hour: Int = 14, minute: Int = 0) -> Date {
        var comps = DateComponents()
        comps.year = year
        comps.month = month
        comps.day = day
        comps.hour = hour
        comps.minute = minute
        comps.second = 0
        return Calendar.current.date(from: comps) ?? Date()
    }

    @MainActor
    private func makeStore() -> NikuStore {
        let tempDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("NikuSearchTests-\(UUID().uuidString)", isDirectory: true)
        return NikuStore(
            persistence: InMemoryPersistenceBackend(),
            diskCacheDirectoryURL: tempDir,
            referenceDate: makeRefDate()
        )
    }

    // MARK: - 1. Normalization & Bidirectional Course-Code Tokenization

    @Test("1. TextNormalizer: NFD diacritics, punctuation, and bidirectional course codes")
    func testTextNormalizationAndCourseCodes() {
        #expect(TextNormalizer.normalize("Café—Résumé: CS-4120_v2/slides.pdf") == "cafe resume cs 4120 v2 slides pdf")

        let compactTokens = TextNormalizer.expandCourseCodeTokens(TextNormalizer.tokenize("cs4120"))
        #expect(compactTokens.contains("cs4120"))
        #expect(compactTokens.contains("cs"))
        #expect(compactTokens.contains("4120"))

        let spacedTokens = TextNormalizer.expandCourseCodeTokens(TextNormalizer.tokenize("CS-4120"))
        #expect(spacedTokens.contains("cs"))
        #expect(spacedTokens.contains("4120"))
        #expect(spacedTokens.contains("cs4120"))
    }

    // MARK: - 2. Bounded Typo Tolerance

    @Test("2. TypoTolerance enforces length thresholds (<=3: 0 edits, 4..6: 1 edit, >=7: 2 edits)")
    func testTypoToleranceThresholds() {
        // <= 3 chars: 0 edits, >= 2-char prefix only; "cs" must NOT match "is"
        #expect(TypoTolerance.maxEdits(forWordLength: 2) == 0)
        #expect(TypoTolerance.isFuzzyMatch(query: "cs", candidate: "is") == false)
        #expect(TypoTolerance.tokenMatches(queryToken: "cs", candidateToken: "cs4120") == .prefix)
        #expect(TypoTolerance.tokenMatches(queryToken: "c", candidateToken: "cs") == .none)

        // 4..6 chars: max 1 edit
        #expect(TypoTolerance.maxEdits(forWordLength: 5) == 1)
        #expect(TypoTolerance.isFuzzyMatch(query: "quizz", candidate: "quiz") == true)
        #expect(TypoTolerance.isFuzzyMatch(query: "qzxx", candidate: "quiz") == false)

        // >= 7 chars: max 2 edits (with first char or opening transposition)
        #expect(TypoTolerance.maxEdits(forWordLength: 9) == 2)
        #expect(TypoTolerance.isFuzzyMatch(query: "assigment", candidate: "assignment") == true)
        #expect(TypoTolerance.isFuzzyMatch(query: "sacssment", candidate: "assignment") == false)
    }

    // MARK: - 3. Deterministic Local-Timezone NL Parser

    @Test("3. NaturalLanguageParser parses deadlines, statuses, and strips NL modifier tokens")
    func testNaturalLanguageParser() {
        let parsed = NaturalLanguageParser.parse("unfinished cs 4120 assignments due this week")
        #expect(parsed.deadlineModifier == .thisWeek)
        #expect(parsed.statusModifiers.contains(.incomplete))
        #expect(parsed.remainingTokens == ["cs", "4120", "assignments"])
        #expect(parsed.isPureNaturalLanguage == false)

        let pureOverdue = NaturalLanguageParser.parse("overdue")
        #expect(pureOverdue.deadlineModifier == .overdue)
        #expect(pureOverdue.isPureNaturalLanguage == true)
        #expect(pureOverdue.remainingTokens.isEmpty)

        let ref = makeRefDate(year: 2026, month: 11, day: 11, hour: 14, minute: 0) // Wed Nov 11
        let cal = Calendar.current
        let yesterday = cal.date(byAdding: .day, value: -1, to: ref)!
        let tomorrow = cal.date(byAdding: .day, value: 1, to: ref)!
        let nextWeek = cal.date(byAdding: .day, value: 8, to: ref)!

        #expect(NaturalLanguageParser.matchesDeadline(yesterday, isCompleted: false, modifier: .overdue, referenceDate: ref, calendar: cal) == true)
        #expect(NaturalLanguageParser.matchesDeadline(yesterday, isCompleted: true, modifier: .overdue, referenceDate: ref, calendar: cal) == false)
        #expect(NaturalLanguageParser.matchesDeadline(ref, isCompleted: false, modifier: .today, referenceDate: ref, calendar: cal) == true)
        #expect(NaturalLanguageParser.matchesDeadline(tomorrow, isCompleted: false, modifier: .tomorrow, referenceDate: ref, calendar: cal) == true)
        #expect(NaturalLanguageParser.matchesDeadline(nextWeek, isCompleted: false, modifier: .nextWeek, referenceDate: ref, calendar: cal) == true)
    }

    // MARK: - 4. SearchEngine: Ranking & Discussion -35 Penalty / Lift

    @MainActor
    @Test("4. SearchEngine applies -35 discussion penalty under All and 0 penalty under Discussions or explicit keyword")
    func testDiscussionPenaltyAndLift() {
        let store = makeStore()
        // Query matching both an assignment/content and discussion thread/post without discussion keyword
        // "Executive Summary" matches ContentItem `cnt-engl2100-guide` AND DiscussionThread `thread-engl-1`
        _ = store.addThreadReply(
            topicId: "act-engl2100-peer",
            threadId: "thread-engl-1",
            parentPostId: nil,
            replyingToAuthor: nil,
            body: "Here is my executive summary draft"
        ) // unlocks post-first on engl2100 topic!

        var filterAll = SearchFilter(
            query: "executive summary",
            category: .all,
            selectedCourseIds: Set(store.snapshot.courses.map(\.id))
        )
        let resultsAll = store.searchEngine.search(
            filter: filterAll,
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        let docScoreAll = resultsAll.first(where: { $0.canonicalId == "cnt-engl2100-guide" })?.score ?? 0
        let threadScoreAll = resultsAll.first(where: { $0.canonicalId == "thread-engl-1" })?.score ?? 0
        #expect(docScoreAll > threadScoreAll)

        // Now compare exact thread score under All vs Discussions (35-point difference!)
        filterAll.category = .discussions
        let resultsDisc = store.searchEngine.search(
            filter: filterAll,
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        let threadScoreDisc = resultsDisc.first(where: { $0.canonicalId == "thread-engl-1" })?.score ?? 0
        #expect(abs((threadScoreDisc - threadScoreAll) - 35.0) < 0.01)

        // Explicit keyword lifts penalty even under All
        let filterKeyword = SearchFilter(
            query: "executive summary thread",
            category: .all,
            selectedCourseIds: Set(store.snapshot.courses.map(\.id))
        )
        let resultsKeyword = store.searchEngine.search(
            filter: filterKeyword,
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        let threadScoreKeyword = resultsKeyword.first(where: { $0.canonicalId == "thread-engl-1" })?.score ?? 0
        #expect(threadScoreKeyword >= threadScoreAll)
    }

    // MARK: - 5. Multi-Select Course Filter & Term/Completion Semantics

    @MainActor
    @Test("5. Empty course selection returns 0 course-scoped hits and NEVER falls back to all courses")
    func testEmptyCourseSelectionNeverFallsBack() {
        let store = makeStore()
        // Query for a course-scoped term with empty selectedCourseIds
        let emptyFilter = SearchFilter(
            query: "cs4120",
            category: .all,
            selectedCourseIds: []
        )
        let results = store.searchEngine.search(
            filter: emptyFilter,
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        let courseScopedHits = results.filter { $0.courseId != nil }
        #expect(courseScopedHits.isEmpty)

        // Global PersonalTask / Settings still obey term filter (present under .current, excluded under .archived)
        _ = store.addPersonalTask(title: "Buy lab notebook", description: "Global personal errand", dueDate: store.referenceDate)
        let currentGlobal = store.searchEngine.search(
            filter: SearchFilter(query: "notebook", category: .activities, selectedCourseIds: [], termFilter: .current),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(currentGlobal.count == 1)

        let archivedGlobal = store.searchEngine.search(
            filter: SearchFilter(query: "notebook", category: .activities, selectedCourseIds: [], termFilter: .archived),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(archivedGlobal.isEmpty)
    }

    @MainActor
    @Test("6. Completion filter applies strictly to completable tasks and hides non-completable items")
    func testCompletionFilterSemantics() {
        let store = makeStore()
        let allCourses = Set(store.snapshot.courses.map(\.id))

        let incompleteResults = store.searchEngine.search(
            filter: SearchFilter(query: "", category: .all, selectedCourseIds: allCourses, completionFilter: .incomplete),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(!incompleteResults.isEmpty)
        #expect(incompleteResults.allSatisfy { $0.entityKind == .activity || $0.entityKind == .personalTask })
        // Completed Lab 3 (`act-cs4120-lab3`) must NOT be in incomplete results
        #expect(!incompleteResults.contains(where: { $0.canonicalId == "act-cs4120-lab3" }))

        let completedResults = store.searchEngine.search(
            filter: SearchFilter(query: "", category: .all, selectedCourseIds: allCourses, completionFilter: .completed),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(completedResults.contains(where: { $0.canonicalId == "act-cs4120-lab3" }))
        #expect(completedResults.allSatisfy { $0.entityKind == .activity || $0.entityKind == .personalTask })
    }

    // MARK: - 7. Strict Security & Gating Exclusions

    @MainActor
    @Test("7. Post-first gated discussions hide classmate replies until student posts, then unlock immediately")
    func testPostFirstDiscussionExclusionAndUnlock() {
        let store = makeStore()
        let allCourses = Set(store.snapshot.courses.map(\.id))

        // `engl2100` has `requiresPostFirst == true` and classmate Maya Lin mentioning "GraphQL gateway" & "blast radius"
        let gatedFilter = SearchFilter(query: "blast radius", category: .discussions, selectedCourseIds: allCourses)
        let beforePost = store.searchEngine.search(
            filter: gatedFilter,
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(beforePost.isEmpty)

        // Student posts -> unlocks immediately!
        _ = store.addThreadReply(
            topicId: "act-engl2100-peer",
            threadId: "thread-engl-1",
            parentPostId: nil,
            replyingToAuthor: nil,
            body: "My peer review thoughts"
        )
        let afterPost = store.searchEngine.search(
            filter: gatedFilter,
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(afterPost.contains(where: { $0.canonicalId == "post-engl-rep2" }))
    }

    @MainActor
    @Test("8. Locked exam instructions & restricted MATH 3010 class stats are excluded from Search")
    func testLockedExamAndRestrictedClassStatsExclusions() {
        let store = makeStore()
        let allCourses = Set(store.snapshot.courses.map(\.id))

        // Locked exam `act-math3010-exam2` has "Respondus" in instructions & title/location,
        // and "proctoring settings" ONLY inside instructions -> instructions must NOT be indexed!
        let lockedBodyResults = store.searchEngine.search(
            filter: SearchFilter(query: "proctoring settings", category: .activities, selectedCourseIds: allCourses),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(!lockedBodyResults.contains(where: { $0.canonicalId == "act-math3010-exam2" }))

        // Visible title metadata remains searchable
        let visibleExamTitle = store.searchEngine.search(
            filter: SearchFilter(query: "Midterm Exam 2", category: .activities, selectedCourseIds: allCourses),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(visibleExamTitle.contains(where: { $0.canonicalId == "act-math3010-exam2" }))

        // MATH 3010 has `classStatsPermitted == false` -> searching "class average" must NEVER surface MATH 3010 grade items
        let statsResults = store.searchEngine.search(
            filter: SearchFilter(query: "class average", category: .courses, selectedCourseIds: allCourses),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(!statsResults.contains(where: { $0.courseId == "math3010" }))
        #expect(statsResults.contains(where: { $0.courseId == "cs4120" }))
    }

    // MARK: - 9. PDF Full-Text Index: Multi-Page Occurrence Counts & Cache Clear

    @MainActor
    @Test("9. PdfTextIndex returns 1 result per PDF with total occurrences across pages and purges on clearCache")
    func testPdfMultiPageIndexAndClearCacheLifecycle() {
        let store = makeStore()
        // Verify NikuStore.init does NOT write demo PDFs into diskCacheDirectoryURL
        #expect(store.diskCacheBytes == 0)

        let fakeFileURL = FileManager.default.temporaryDirectory.appendingPathComponent("test-syllabus.pdf")
        store.searchEngine.pdfIndex.addEntry(
            contentItemId: "cnt-cs4120-slides9",
            courseId: "cs4120",
            pageTexts: [
                "Page one introduces NavigationStack.",
                "Page two explains presentationDetents and presentationDetents sizing.",
                "Page three compares TabView badges."
            ],
            fileURL: fakeFileURL,
            fileSize: 1024,
            modifiedTimestamp: 1000,
            status: .indexed
        )

        let allCourses = Set(store.snapshot.courses.map(\.id))
        let pdfResults = store.searchEngine.search(
            filter: SearchFilter(query: "presentationDetents", category: .content, selectedCourseIds: allCourses),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        let matchingSlides = pdfResults.filter { $0.canonicalId == "cnt-cs4120-slides9" }
        // Must merge 1:1 with ContentItem -> exactly 1 result!
        #expect(matchingSlides.count == 1)
        #expect(matchingSlides.first?.pdfOccurrenceCount == 2) // 2 occurrences on page 2 (1-based: Page 2)
        #expect(matchingSlides.first?.pdfTargetPageIndex == 1)
        #expect(matchingSlides.first?.subtitle.contains("Page 2") == true)

        // Encrypted / noExtractableText must produce 0 fake body hits
        store.searchEngine.pdfIndex.addEntry(
            contentItemId: "cnt-cs4300-btree",
            courseId: "cs4300",
            pageTexts: ["", ""],
            fileURL: fakeFileURL,
            fileSize: 512,
            modifiedTimestamp: 1000,
            status: .encrypted
        )
        let encryptedBodyHits = store.searchEngine.pdfIndex.search(query: "btree")
        #expect(!encryptedBodyHits.contains(where: { $0.contentItemId == "cnt-cs4300-btree" }))

        // clearCache() must immediately purge PDF body/page text index while retaining title metadata!
        store.clearCache()
        #expect(store.persistedState.cacheClearedAt != nil)
        #expect(store.searchEngine.pdfIndex.count == 0)

        let metadataStillSearchable = store.searchEngine.search(
            filter: SearchFilter(query: "Lecture 9 Slides", category: .content, selectedCourseIds: allCourses),
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(metadataStillSearchable.contains(where: { $0.canonicalId == "cnt-cs4120-slides9" }))
    }

    // MARK: - 10. Spotlight Allowlist & Deep-Link Validation

    @MainActor
    @Test("10. SpotlightAllowlist excludes sensitive bodies/grades/locked exams and DeepLinkValidator enforces post-first gate")
    func testSpotlightAllowlistAndDeepLinkValidator() {
        let store = makeStore()
        let allowlist = SpotlightAllowlist.buildAllowlist(snapshot: store.snapshot)

        #expect(allowlist.contains(where: { $0.uniqueId == "course:cs4120" }))
        #expect(allowlist.contains(where: { $0.uniqueId == "activity:act-cs4120-poc" }))
        #expect(allowlist.contains(where: { $0.uniqueId == "content:cnt-cs4120-syllabus" }))
        #expect(allowlist.contains(where: { $0.uniqueId == "discussion:act-cs4120-disc4" }))
        #expect(allowlist.contains(where: { $0.uniqueId == "tool:cs4120:groups" }))

        // Excludes locked exams & never exports grades or reply bodies
        #expect(!allowlist.contains(where: { $0.uniqueId == "activity:act-math3010-exam2" }))
        #expect(!allowlist.contains(where: { $0.uniqueId.contains("grd-") }))
        #expect(!allowlist.contains(where: { $0.title.contains("94.2") || $0.contentDescription.contains("94.2") }))
        #expect(!allowlist.contains(where: { $0.contentDescription.contains("GraphQL") }))

        // Deep-link validation: valid course link
        let courseRes = store.resolveDeepLink("niku://course/cs4120")
        #expect(courseRes == .route(tab: .courses, route: .course(courseId: "cs4120", initialCategory: .overview)))

        // Deep-link validation: post-first gated discussion returns .gatedPostFirst before user posts
        let gatedDiscRes = store.resolveDeepLink("niku://discussion/engl2100/act-engl2100-peer")
        #expect(gatedDiscRes == .gatedPostFirst(courseId: "engl2100", topicId: "act-engl2100-peer"))

        // Deep-link validation: deleted/malformed item returns .unavailable
        let missingRes = store.resolveDeepLink("niku://task/does-not-exist")
        if case .unavailable = missingRes {
            // expected
        } else {
            Issue.record("Expected unavailable resolution for nonexistent task")
        }
    }

    // MARK: - 11. Snippets, More Badges, Session Lifecycle & Recently Opened Sanitization

    @MainActor
    @Test("11. SnippetBuilder highlight ranges, More badges, and Search session lifecycle (in-session vs cold reset)")
    func testSnippetsMoreBadgesAndSessionLifecycle() {
        let text = "This specification details Application Support JSON storage and deterministic unit testing across Linux."
        let snippet = SnippetBuilder.buildSnippet(from: text, queryTokens: ["json", "testing"])
        #expect(!snippet.highlights.isEmpty)
        for hl in snippet.highlights {
            #expect(hl.location >= 0 && hl.location + hl.length <= snippet.text.count)
        }

        let store = makeStore()
        // More category clearly badges Course Tool vs Settings
        let moreFilter = SearchFilter(
            query: "device",
            category: .more,
            selectedCourseIds: Set(store.snapshot.courses.map(\.id))
        )
        let moreResults = store.searchEngine.search(
            filter: moreFilter,
            snapshot: store.snapshot,
            persistedState: store.persistedState,
            topicsByCourseId: store.allTopicsByCourseId(),
            hasUserPostedInTopic: { store.hasUserPosted(inTopic: $0) },
            referenceDate: store.referenceDate,
            calendar: store.calendar
        )
        #expect(moreResults.contains(where: { $0.moreBadge == .courseTool }))
        #expect(moreResults.contains(where: { $0.moreBadge == .settings }))

        // Session lifecycle: filters persist in-session across Close/Reopen, query clears on Close
        store.openSearch(from: .courses)
        store.updateSearchFilter {
            $0.category = .activities
            $0.termFilter = .current
            $0.query = "prototype"
        }
        store.closeSearch()
        #expect(store.searchSession.isActive == false)
        #expect(store.searchSession.filter.query == "")
        #expect(store.searchSession.filter.category == .activities)
        #expect(store.searchSession.filter.termFilter == .current)

        store.openSearch(from: .home)
        #expect(store.searchSession.isActive == true)
        #expect(store.searchSession.filter.category == .activities)
        #expect(store.searchSession.filter.termFilter == .current)

        // Regression test: 0 courses selected must persist across Close -> Reopen in the same session!
        store.updateSearchFilter {
            $0.category = .all
            $0.termFilter = .all
            $0.completionFilter = .all
            $0.selectedCourseIds = []
        }
        store.closeSearch()
        store.openSearch(from: .courses)
        #expect(store.searchSession.filter.selectedCourseIds.isEmpty)

        // Fresh cold launch resets ALL filters + query to defaults
        let coldLaunchStore = makeStore()
        #expect(coldLaunchStore.searchSession.filter.category == .all)
        #expect(coldLaunchStore.searchSession.filter.termFilter == .all)
        #expect(coldLaunchStore.searchSession.filter.completionFilter == .all)
        #expect(coldLaunchStore.searchSession.filter.selectedCourseIds == Set(coldLaunchStore.snapshot.courses.map(\.id)))
    }

    // MARK: - 12. SpotlightSyncCoordinator Serialization & Generation-Guard Race Tests

    private final class MockSpotlightIndexClient: SpotlightIndexClient, @unchecked Sendable {
        enum Operation: Equatable {
            case deleteAll
            case index([String])
        }

        private let lock = NSLock()
        private(set) var storedItemsById: [String: SpotlightAllowlist.SpotlightItem] = [:]
        private(set) var operations: [Operation] = []
        private(set) var deleteCallCount: Int = 0
        private(set) var indexCallCount: Int = 0
        private(set) var activeInFlightCount: Int = 0
        private(set) var maxConcurrentInFlightCount: Int = 0

        private var pendingDeletes: [@Sendable ((any Error)?) -> Void] = []
        private var pendingIndexes: [([SpotlightAllowlist.SpotlightItem], @Sendable ((any Error)?) -> Void)] = []

        var pendingDeleteCount: Int {
            lock.lock()
            defer { lock.unlock() }
            return pendingDeletes.count
        }

        var pendingIndexCount: Int {
            lock.lock()
            defer { lock.unlock() }
            return pendingIndexes.count
        }

        var storedUniqueIds: Set<String> {
            lock.lock()
            defer { lock.unlock() }
            return Set(storedItemsById.keys)
        }

        var recordedOperations: [Operation] {
            lock.lock()
            defer { lock.unlock() }
            return operations
        }

        func deleteAllSearchableItems(completion: @escaping @Sendable ((any Error)?) -> Void) {
            lock.lock()
            deleteCallCount += 1
            activeInFlightCount += 1
            maxConcurrentInFlightCount = max(maxConcurrentInFlightCount, activeInFlightCount)
            operations.append(.deleteAll)
            pendingDeletes.append(completion)
            lock.unlock()
        }

        func indexSearchableItems(
            _ items: [SpotlightAllowlist.SpotlightItem],
            completion: @escaping @Sendable ((any Error)?) -> Void
        ) {
            lock.lock()
            indexCallCount += 1
            activeInFlightCount += 1
            maxConcurrentInFlightCount = max(maxConcurrentInFlightCount, activeInFlightCount)
            operations.append(.index(items.map(\.uniqueId)))
            pendingIndexes.append((items, completion))
            lock.unlock()
        }

        @discardableResult
        func completeNextDelete(error: (any Error)? = nil) -> Bool {
            lock.lock()
            guard !pendingDeletes.isEmpty else {
                lock.unlock()
                return false
            }
            let completion = pendingDeletes.removeFirst()
            if error == nil {
                storedItemsById.removeAll()
            }
            activeInFlightCount -= 1
            lock.unlock()

            completion(error)
            return true
        }

        @discardableResult
        func completeNextIndex(error: (any Error)? = nil) -> Bool {
            lock.lock()
            guard !pendingIndexes.isEmpty else {
                lock.unlock()
                return false
            }
            let (items, completion) = pendingIndexes.removeFirst()
            if error == nil {
                for item in items {
                    storedItemsById[item.uniqueId] = item
                }
            }
            activeInFlightCount -= 1
            lock.unlock()

            completion(error)
            return true
        }

        func drainAll() {
            while completeNextDelete() || completeNextIndex() {}
        }
    }

    private final class MutableAcademicDataProvider: AcademicDataProvider, @unchecked Sendable {
        let institutionConfig: InstitutionConfig = .ucmDefault
        private let lock = NSLock()
        private var currentSnapshot: AcademicSnapshot

        init(snapshot: AcademicSnapshot) {
            self.currentSnapshot = snapshot
        }

        func setSnapshot(_ snapshot: AcademicSnapshot) {
            lock.lock()
            currentSnapshot = snapshot
            lock.unlock()
        }

        func fetchSnapshot(referenceDate: Date) async throws -> AcademicSnapshot {
            lock.withLock { currentSnapshot }
        }
    }

    private func makeSpotlightItem(id: String, title: String) -> SpotlightAllowlist.SpotlightItem {
        SpotlightAllowlist.SpotlightItem(
            uniqueId: id,
            title: title,
            contentDescription: "TEST",
            domainId: "niku.test",
            deepLinkPath: "niku://course/\(id)"
        )
    }

    @Test("12. SpotlightSyncCoordinator skips indexing if purgeAll arrives while deleteAll is in-flight")
    func testSpotlightPurgeDuringInFlightDeleteSkipsIndexing() {
        let mock = MockSpotlightIndexClient()
        let coordinator = SpotlightSyncCoordinator(client: mock)
        let snap1 = [makeSpotlightItem(id: "course:a", title: "Course A")]

        // 1. Start rebuild while deleteAll is held in-flight
        coordinator.rebuildIndex(items: snap1, enabled: true)
        #expect(mock.deleteCallCount == 1)
        #expect(mock.pendingDeleteCount == 1)
        #expect(mock.indexCallCount == 0)
        #expect(coordinator.isOperationInFlight == true)

        // 2. Disable / purge while deleteAll #1 is still in-flight
        coordinator.purgeAll()
        // Serialized: no overlapping deleteAll started yet
        #expect(mock.deleteCallCount == 1)
        #expect(mock.indexCallCount == 0)

        // 3. Complete deleteAll #1 -> older rebuild MUST NOT call indexSearchableItems; purge runs next
        #expect(mock.completeNextDelete() == true)
        #expect(mock.indexCallCount == 0)
        #expect(mock.deleteCallCount == 2)
        #expect(mock.pendingDeleteCount == 1)

        // 4. Complete purge deleteAll #2 -> index stays completely empty and serialized
        #expect(mock.completeNextDelete() == true)
        #expect(mock.indexCallCount == 0)
        #expect(mock.storedUniqueIds.isEmpty)
        #expect(mock.maxConcurrentInFlightCount == 1)
        #expect(coordinator.isOperationInFlight == false)
    }

    @Test("13. SpotlightSyncCoordinator serializes purgeAll behind an in-flight indexSearchableItems call")
    func testSpotlightPurgeWaitsForInFlightIndexThenDeletes() {
        let mock = MockSpotlightIndexClient()
        let coordinator = SpotlightSyncCoordinator(client: mock)
        let snap1 = [
            makeSpotlightItem(id: "course:a", title: "Course A"),
            makeSpotlightItem(id: "course:b", title: "Course B"),
        ]

        // 1. Start rebuild and complete deleteAll so indexSearchableItems is now in-flight
        coordinator.rebuildIndex(items: snap1, enabled: true)
        #expect(mock.completeNextDelete() == true)
        #expect(mock.indexCallCount == 1)
        #expect(mock.pendingIndexCount == 1)
        #expect(mock.deleteCallCount == 1)

        // 2. Disable / purge while indexSearchableItems is executing
        coordinator.purgeAll()
        // Purge MUST wait for in-flight indexSearchableItems to finish before calling deleteAllSearchableItems
        #expect(mock.deleteCallCount == 1)
        #expect(mock.pendingDeleteCount == 0)

        // 3. Complete indexSearchableItems -> purge's deleteAllSearchableItems now starts
        #expect(mock.completeNextIndex() == true)
        #expect(mock.deleteCallCount == 2)
        #expect(mock.pendingDeleteCount == 1)

        // 4. Complete purge deleteAll -> final stored items are strictly empty
        #expect(mock.completeNextDelete() == true)
        #expect(mock.storedUniqueIds.isEmpty)
        #expect(mock.recordedOperations == [
            .deleteAll,
            .index(["course:a", "course:b"]),
            .deleteAll,
        ])
        #expect(mock.maxConcurrentInFlightCount == 1)
        #expect(coordinator.isOperationInFlight == false)
    }

    @MainActor
    @Test("14. SpotlightSyncCoordinator converges on latest snapshot across rapid toggles and catalog removals")
    func testSpotlightRapidToggleAndCatalogItemRemoval() async {
        // Part A: Rapid toggle enable(snap1) -> disable -> enable(snap2) while deleteAll #1 is in-flight
        let mockA = MockSpotlightIndexClient()
        let coordinatorA = SpotlightSyncCoordinator(client: mockA)
        let snap1 = [makeSpotlightItem(id: "course:old", title: "Old Course")]
        let snap2 = [makeSpotlightItem(id: "course:new", title: "New Course")]

        coordinatorA.rebuildIndex(items: snap1, enabled: true)
        #expect(mockA.pendingDeleteCount == 1)

        coordinatorA.purgeAll()
        coordinatorA.rebuildIndex(items: snap2, enabled: true)
        #expect(mockA.deleteCallCount == 1)

        mockA.drainAll()
        // snap1 was superseded before indexing, so ONLY snap2 was ever indexed
        #expect(mockA.indexCallCount == 1)
        #expect(mockA.storedUniqueIds == ["course:new"])
        #expect(mockA.maxConcurrentInFlightCount == 1)

        // Part B: Rapid toggle while index(snap1) is already in-flight
        let mockB = MockSpotlightIndexClient()
        let coordinatorB = SpotlightSyncCoordinator(client: mockB)
        coordinatorB.rebuildIndex(items: snap1, enabled: true)
        #expect(mockB.completeNextDelete() == true)
        #expect(mockB.pendingIndexCount == 1)

        coordinatorB.purgeAll()
        coordinatorB.rebuildIndex(items: snap2, enabled: true)
        #expect(mockB.deleteCallCount == 1)

        mockB.drainAll()
        #expect(mockB.storedUniqueIds == ["course:new"])
        #expect(mockB.maxConcurrentInFlightCount == 1)

        // Part C: Catalog item removal (with B -> without B) + NikuStore lifecycle wiring
        let baseSnapshot = DemoAcademicRepository().buildSnapshot(referenceDate: makeRefDate())
        let snapshotWithB = baseSnapshot
        let snapshotWithoutB = AcademicSnapshot(
            config: baseSnapshot.config,
            terms: baseSnapshot.terms,
            courses: baseSnapshot.courses.filter { $0.id != "cs4300" },
            announcements: baseSnapshot.announcements.filter { $0.courseId != "cs4300" },
            modules: baseSnapshot.modules.filter { $0.courseId != "cs4300" },
            contentItems: baseSnapshot.contentItems.filter { $0.courseId != "cs4300" },
            activities: baseSnapshot.activities.filter { $0.courseId != "cs4300" },
            gradeCategoryWeights: baseSnapshot.gradeCategoryWeights.filter { $0.courseId != "cs4300" },
            gradeItems: baseSnapshot.gradeItems.filter { $0.courseId != "cs4300" },
            classSessions: baseSnapshot.classSessions.filter { $0.courseId != "cs4300" },
            externalEvents: baseSnapshot.externalEvents,
            notifications: baseSnapshot.notifications.filter { $0.courseId != "cs4300" },
            moreDataByCourseId: baseSnapshot.moreDataByCourseId.filter { $0.key != "cs4300" }
        )

        let storeMock = MockSpotlightIndexClient()
        let storeCoordinator = SpotlightSyncCoordinator(client: storeMock)
        let provider = MutableAcademicDataProvider(snapshot: snapshotWithB)
        let tempDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("NikuSpotlightStoreTests-\(UUID().uuidString)", isDirectory: true)
        let store = NikuStore(
            dataProvider: provider,
            persistence: InMemoryPersistenceBackend(),
            diskCacheDirectoryURL: tempDir,
            referenceDate: makeRefDate(),
            preloadedSnapshot: snapshotWithB,
            spotlightSyncCoordinator: storeCoordinator
        )

        // NikuStore.init must remain side-effect-free
        #expect(storeMock.deleteCallCount == 0)
        #expect(storeMock.indexCallCount == 0)

        // Initial launch sync indexes snapshotWithB (includes cs4300)
        await store.seedDemoLocalPdfsIfNeeded()
        storeMock.drainAll()
        #expect(storeMock.storedUniqueIds.contains("course:cs4120"))
        #expect(storeMock.storedUniqueIds.contains("course:cs4300"))

        // Refresh after catalog drops cs4300 -> final index matches ONLY without B
        provider.setSnapshot(snapshotWithoutB)
        await store.refresh(at: makeRefDate())
        storeMock.drainAll()
        #expect(storeMock.storedUniqueIds.contains("course:cs4120"))
        #expect(!storeMock.storedUniqueIds.contains("course:cs4300"))
        #expect(!storeMock.storedUniqueIds.contains(where: { $0.contains("cs4300") }))

        // Toggling Spotlight off purges everything cleanly
        store.setSpotlightIndexingEnabled(false)
        storeMock.drainAll()
        #expect(storeMock.storedUniqueIds.isEmpty)
        #expect(storeMock.maxConcurrentInFlightCount == 1)
    }
}
