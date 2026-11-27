#if os(iOS)
import SwiftUI
import UIKit
import AVFoundation
import WebKit
import Observation

@MainActor
@Observable
public final class ViewerManager {
    public private(set) var stack = ViewerStackState()
    public var closeConfirmationTarget: (session: ViewerSession, message: String)?
    public var showSwitcherSheet: Bool = false

    public let cacheDirectoryURL: URL
    private(set) weak var store: NikuStore?

    private var webViews: [String: WKWebView] = [:]
    private var webCoordinators: [String: RetainedWebCoordinator] = [:]
    private var avPlayers: [String: AVPlayer] = [:]
    private var videoTimeObservers: [String: (player: AVPlayer, token: Any)] = [:]
    // Rendering engines are bounded independently of the unlimited logical dock sessions.
    private let maximumRetainedWebViews = 2
    private var webViewRecency: [String] = []

    public var retainedWebViewsCount: Int {
        webViews.count
    }

    public var retainedAVPlayersCount: Int {
        avPlayers.count
    }

    public var activeVideoTimeObserversCount: Int {
        videoTimeObservers.count
    }

    public func hasRetainedWebView(for sessionId: String) -> Bool {
        webViews[sessionId] != nil
    }

    public func hasRetainedVideoPlayer(for sessionId: String) -> Bool {
        avPlayers[sessionId] != nil
    }

    public func hasVideoTimeObserver(for sessionId: String) -> Bool {
        videoTimeObservers[sessionId] != nil
    }

    public init(
        store: NikuStore? = nil,
        cacheDirectoryURL: URL = DiskCacheManager.defaultViewerCacheDirectoryURL()
    ) {
        self.store = store
        self.cacheDirectoryURL = cacheDirectoryURL
    }

    public func open(
        _ resource: ViewerResource,
        initialPdfPageIndex: Int? = nil,
        initialPdfSearchQuery: String? = nil
    ) {
        if let active = stack.activeSession, active.id != resource.id {
            releaseInactiveVideo(for: active.id)
        }
        let result = stack.open(
            resource,
            at: Date(),
            initialPdfPageIndex: initialPdfPageIndex,
            initialPdfSearchQuery: initialPdfSearchQuery
        )
        for evictedId in result.evictedSessionIds {
            destroyRetainedResources(for: evictedId)
        }
        syncProtectedResourceIds()
    }

    private func syncProtectedResourceIds() {
        let protected = Set(stack.sessions.filter { $0.resource.kind != .discussionDraft }.map(\.id))
        store?.syncProtectedViewerResourceIds(protected)
    }

    public func openContentItem(
        _ item: ContentItem,
        course: Course?,
        color: CourseColorToken?,
        initialPdfPageIndex: Int? = nil,
        initialPdfSearchQuery: String? = nil
    ) {
        let resource = ViewerResource.from(contentItem: item, course: course, color: color)
        open(
            resource,
            initialPdfPageIndex: initialPdfPageIndex,
            initialPdfSearchQuery: initialPdfSearchQuery
        )
    }

    public func openAttachment(_ attachment: ReferenceAttachment, course: Course?, color: CourseColorToken?) {
        let resource = ViewerResource.from(attachment: attachment, course: course, color: color)
        open(resource)
    }

    public func openAnnouncementAttachment(_ attachment: AnnouncementAttachment, course: Course?, color: CourseColorToken?) {
        let resource = ViewerResource.from(announcementAttachment: attachment, course: course, color: color)
        open(resource)
    }

    public func openQuizWeb(for activity: Activity, course: Course?, color: CourseColorToken?) {
        let resource = ViewerResource.quizSession(for: activity, course: course, color: color)
        open(resource)
    }

    public func minimizeActive() {
        guard stack.activeSession?.resource.requiresLockDownBrowser != true else {
            return
        }
        // An active form has unsaved DOM state. Do not discard its WebKit engine
        // merely to satisfy a memory target.
        if let active = stack.activeSession, active.resource.kind == .web {
            markWebViewRecentlyUsed(active.id)
            webViews[active.id]?.stopLoading()
        }
        if let active = stack.activeSession, active.resource.kind == .video {
            if let player = avPlayers[active.id] {
                let seconds = player.currentTime().seconds
                if seconds.isFinite && seconds >= 0 {
                    stack.updateState(for: active.id) { state in
                        state.videoPlaybackSeconds = seconds
                    }
                }
                player.pause()
            }
            releaseInactiveVideo(for: active.id)
        }
        stack.minimizeActive(at: Date())
        enforceWebViewLimit(excluding: "")
    }

    public var onRestoreDiscussionDraft: ((DiscussionDraftItem) -> Void)?

    public func restore(sessionId: String) {
        showSwitcherSheet = false
        if let session = stack.sessions.first(where: { $0.id == sessionId }),
           session.resource.kind == .discussionDraft,
           let topicId = session.resource.topicId,
           let threadId = session.resource.threadId,
           let courseId = session.resource.courseId {
            let key = session.resource.id.components(separatedBy: "draft:").last ?? session.resource.id
            let draft = DiscussionDraftItem(
                key: key,
                courseId: courseId,
                topicId: topicId,
                threadId: threadId,
                replyTargetId: session.resource.replyTargetId,
                text: session.resource.draftText ?? session.resource.summary,
                replyTargetAuthor: session.resource.replyTargetAuthor
            )
            onRestoreDiscussionDraft?(draft)
            return
        }
        if let active = stack.activeSession, active.id != sessionId {
            releaseInactiveVideo(for: active.id)
        }
        stack.restore(sessionId: sessionId, at: Date())
    }

    public func registerDiscussionDraft(_ draft: DiscussionDraftItem, course: Course?, color: CourseColorToken?) {
        let resource = ViewerResource.discussionDraft(draft: draft, course: course, color: color)
        let session = ViewerSession(resource: resource, openedAt: Date(), lastAccessedAt: Date())
        stack.registerOrUpdateSession(session)
    }

    public func removeDiscussionDraft(forKey key: String) {
        let targetId = "draft:\(key)"
        stack.removeSessions { $0.id == targetId || $0.id.hasSuffix(key) }
        if stack.activeSessionId == targetId {
            stack.minimizeActive()
        }
    }

    public func syncDiscussionDrafts(from store: NikuStore) {
        let drafts = store.activeDiscussionDrafts
        let activeKeys = Set(drafts.map { $0.key.hasPrefix("draft:") ? $0.key : "draft:\($0.key)" })
        stack.removeSessions { session in
            if session.resource.kind == .discussionDraft {
                return !activeKeys.contains(session.id)
            }
            return false
        }
        for draft in drafts {
            let course = store.course(id: draft.courseId)
            let color = store.courseColor(for: draft.courseId)
            registerDiscussionDraft(draft, course: course, color: color)
        }
    }

    public func updateState(for sessionId: String, _ mutate: (inout ViewerStatePayload) -> Void) {
        stack.updateState(for: sessionId, mutate)
    }

    public func requestClose(sessionId: String) {
        switch stack.requestClose(sessionId: sessionId) {
        case .closed(let evictedId):
            destroyRetainedResources(for: evictedId)
            syncProtectedResourceIds()
        case .requiresConfirmation(let session, let message):
            closeConfirmationTarget = (session, message)
        }
    }

    public func confirmForceClose() {
        guard let target = closeConfirmationTarget else { return }
        closeConfirmationTarget = nil
        let sessionId = target.session.id
        stack.confirmForceClose(sessionId: sessionId)
        destroyRetainedResources(for: sessionId)
        syncProtectedResourceIds()

        if target.session.resource.kind == .discussionDraft {
            let key = target.session.resource.id.components(separatedBy: "draft:").last ?? target.session.resource.id
            store?.clearDiscussionDraft(forKey: key)
            if let threadId = target.session.resource.threadId {
                store?.clearDiscussionDraft(forKey: "reply-\(threadId)")
                if let targetId = target.session.resource.replyTargetId {
                    store?.clearDiscussionDraft(forKey: "reply-\(threadId)-\(targetId)")
                }
            }
        }
    }

    public func cancelForceClose() {
        closeConfirmationTarget = nil
    }

    // MARK: - Retained AVPlayer Pool

    func retainedVideoPlayer(for sessionId: String, url: URL) -> AVPlayer {
        if let existing = avPlayers[sessionId] {
            return existing
        }
        let player = AVPlayer(url: url)
        avPlayers[sessionId] = player

        if let oldObserver = videoTimeObservers.removeValue(forKey: sessionId) {
            oldObserver.player.removeTimeObserver(oldObserver.token)
        }
        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        let observer = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            let secs = time.seconds
            Task { @MainActor in
                guard let self, secs.isFinite && secs >= 0 else { return }
                self.stack.updateState(for: sessionId) { state in
                    state.videoPlaybackSeconds = secs
                }
            }
        }
        videoTimeObservers[sessionId] = (player, observer)
        return player
    }

    // MARK: - Retained WKWebView Pool

    func webView(for sessionId: String) -> WKWebView? {
        webViews[sessionId]
    }

    func acquireWebView(
        for session: ViewerSession,
        onSnapshotChange: @escaping @MainActor (WebNavigationSnapshot) -> Void
    ) -> WKWebView {
        if let existing = webViews[session.id], let coordinator = webCoordinators[session.id] {
            markWebViewRecentlyUsed(session.id)
            coordinator.onSnapshotChange = onSnapshotChange
            Task { @MainActor in
                coordinator.emitCurrentSnapshot()
            }
            return existing
        }

        let config = WKWebViewConfiguration()
        let userContentController = WKUserContentController()
        let coordinator = RetainedWebCoordinator(
            sessionId: session.id,
            manager: self,
            onSnapshotChange: onSnapshotChange
        )
        userContentController.add(WeakScriptMessageHandler(delegate: coordinator), name: "nikuFormState")
        config.userContentController = userContentController

        let webView = WKWebView(frame: .zero, configuration: config)
        webView.allowsBackForwardNavigationGestures = true
        webView.navigationDelegate = coordinator
        coordinator.attach(to: webView)

        webViews[session.id] = webView
        webCoordinators[session.id] = coordinator
        markWebViewRecentlyUsed(session.id)
        enforceWebViewLimit(excluding: session.id)

        // Restore the last navigated page rather than always reopening the original link.
        if let saved = session.state.webCurrentURLString,
           !session.resource.isQuizOrFormCandidate,
           !saved.contains("brightspace.ucm.demo"),
           let url = URL(string: saved),
           ["http", "https"].contains(url.scheme?.lowercased() ?? "") {
            webView.load(URLRequest(url: url))
        } else {
            loadInitialContent(for: session.resource, into: webView)
        }
        return webView
    }

    func bindNavigationSnapshotCallback(
        for sessionId: String,
        onSnapshotChange: @escaping @MainActor (WebNavigationSnapshot) -> Void,
        onScrollDirectionChange: (@MainActor (Bool) -> Void)? = nil
    ) {
        webCoordinators[sessionId]?.onSnapshotChange = onSnapshotChange
        if let onScrollDirectionChange {
            webCoordinators[sessionId]?.onScrollDirectionChange = onScrollDirectionChange
        }
    }

    func reloadWebView(for session: ViewerSession) {
        guard let webView = webViews[session.id] else { return }
        if webView.url != nil && !session.resource.isQuizOrFormCandidate && !session.resource.urlString.contains("brightspace.ucm.demo") {
            webView.reload()
        } else {
            loadInitialContent(for: session.resource, into: webView)
        }
    }

    func loadOfflineFallbackHTML(for session: ViewerSession) {
        guard let webView = webViews[session.id] else { return }
        let html = DemoMediaCacheService.demoHTML(for: session.resource)
        webView.loadHTMLString(html, baseURL: URL(string: "https://brightspace.ucm.demo/"))
    }

    private func loadInitialContent(for resource: ViewerResource, into webView: WKWebView) {
        let isLocalDemoPage = resource.isQuizOrFormCandidate || resource.urlString.contains("brightspace.ucm.demo") || resource.urlString.contains("example.edu")
        if isLocalDemoPage {
            let html = DemoMediaCacheService.demoHTML(for: resource)
            webView.loadHTMLString(html, baseURL: URL(string: "https://brightspace.ucm.demo/"))
        } else if let url = URL(string: resource.urlString) {
            webView.load(URLRequest(url: url))
        } else {
            let html = DemoMediaCacheService.demoHTML(for: resource)
            webView.loadHTMLString(html, baseURL: nil)
        }
    }

    private func markWebViewRecentlyUsed(_ sessionId: String) {
        webViewRecency.removeAll { $0 == sessionId }
        webViewRecency.append(sessionId)
    }

    private func enforceWebViewLimit(excluding sessionId: String) {
        while webViews.count > maximumRetainedWebViews {
            // Never discard unsaved input from an active form or quiz candidate. Such a session
            // requires explicit user action before its engine can be torn down.
            guard let victim = webViewRecency.first(where: { id in
                id != sessionId &&
                id != stack.activeSessionId &&
                !(stack.sessions.first(where: { $0.id == id })?.state.hasActiveQuizOrForm ?? false) &&
                !(stack.sessions.first(where: { $0.id == id })?.resource.isQuizOrFormCandidate ?? false)
            }) else { break }
            releaseWebView(for: victim)
        }
    }

    private func releaseWebView(for sessionId: String) {
        webViewRecency.removeAll { $0 == sessionId }
        if let webView = webViews.removeValue(forKey: sessionId) {
            if let currentURL = webView.url?.absoluteString,
               !currentURL.isEmpty, currentURL != "about:blank" {
                stack.updateState(for: sessionId) { state in
                    state.webCurrentURLString = currentURL
                }
            }
            let scrollY = Double(webView.scrollView.contentOffset.y)
            if scrollY > 0 {
                stack.updateState(for: sessionId) { state in
                    state.documentScrollOffset = scrollY
                }
            }
            webView.stopLoading()
            webView.navigationDelegate = nil
            webView.configuration.userContentController.removeScriptMessageHandler(forName: "nikuFormState")
        }
        if let coordinator = webCoordinators.removeValue(forKey: sessionId) {
            coordinator.cleanup()
        }
    }

    func releaseVideoIfInactive(sessionId: String) {
        guard stack.activeSessionId != sessionId else { return }
        releaseInactiveVideo(for: sessionId)
    }

    private func releaseInactiveVideo(for sessionId: String) {
        if let observer = videoTimeObservers.removeValue(forKey: sessionId) {
            observer.player.pause()
            observer.player.removeTimeObserver(observer.token)
        }
        if let player = avPlayers.removeValue(forKey: sessionId) {
            let seconds = player.currentTime().seconds
            if seconds.isFinite && seconds >= 0 {
                stack.updateState(for: sessionId) { $0.videoPlaybackSeconds = seconds }
            }
            player.pause()
            player.replaceCurrentItem(with: nil)
        }
    }

    private func destroyRetainedResources(for sessionId: String) {
        releaseWebView(for: sessionId)
        releaseInactiveVideo(for: sessionId)
        store?.refreshDiskCacheSize()
    }
}

// MARK: - Weak WKScriptMessageHandler & Coordinator

@MainActor
private final class WeakScriptMessageHandler: NSObject, WKScriptMessageHandler {
    weak var delegate: RetainedWebCoordinator?

    init(delegate: RetainedWebCoordinator) {
        self.delegate = delegate
    }

    func userContentController(
        _ userContentController: WKUserContentController,
        didReceive message: WKScriptMessage
    ) {
        let isActiveFlag = (message.body as? Bool) ?? false
        delegate?.didReceiveFormState(isActiveFlag)
    }
}

@MainActor
private final class RetainedWebCoordinator: NSObject, WKNavigationDelegate {
    let sessionId: String
    weak var manager: ViewerManager?
    var onSnapshotChange: @MainActor (WebNavigationSnapshot) -> Void

    private weak var webView: WKWebView?
    private var snapshot = WebNavigationSnapshot()
    private var observations: [NSKeyValueObservation] = []
    private var lastScrollY: CGFloat = 0
    var onScrollDirectionChange: (@MainActor (Bool) -> Void)?
    var onTap: (@MainActor () -> Void)?

    init(
        sessionId: String,
        manager: ViewerManager,
        onSnapshotChange: @escaping @MainActor (WebNavigationSnapshot) -> Void
    ) {
        self.sessionId = sessionId
        self.manager = manager
        self.onSnapshotChange = onSnapshotChange
    }

    func attach(to webView: WKWebView) {
        self.webView = webView
        observations = [
            webView.observe(\.estimatedProgress, options: [.new]) { [weak self] _, _ in
                Task { @MainActor in
                    guard let self, let wv = self.webView else { return }
                    self.snapshot.estimatedProgress = wv.estimatedProgress
                    self.emitCurrentSnapshot()
                }
            },
            webView.observe(\.isLoading, options: [.new]) { [weak self] _, _ in
                Task { @MainActor in
                    guard let self, let wv = self.webView else { return }
                    self.snapshot.isLoading = wv.isLoading
                    self.snapshot.canGoBack = wv.canGoBack
                    self.snapshot.canGoForward = wv.canGoForward
                    self.emitCurrentSnapshot()
                }
            },
            webView.observe(\.title, options: [.new]) { [weak self] _, _ in
                Task { @MainActor in
                    guard let self, let wv = self.webView else { return }
                    let title = wv.title
                    self.manager?.updateState(for: self.sessionId) { state in
                        state.webPageTitle = title
                    }
                }
            },
            webView.scrollView.observe(\.contentOffset, options: [.old, .new]) { [weak self] scrollView, change in
                guard let oldY = change.oldValue?.y, let newY = change.newValue?.y else { return }
                let diff = newY - oldY
                if diff > 12 && newY > 24 {
                    Task { @MainActor in
                        guard scrollView.isDragging || scrollView.isDecelerating else { return }
                        self?.onScrollDirectionChange?(true)
                    }
                } else if diff < -12 {
                    Task { @MainActor in
                        guard scrollView.isDragging || scrollView.isDecelerating else { return }
                        self?.onScrollDirectionChange?(false)
                    }
                }
            }
        ]
    }

    func cleanup() {
        observations.removeAll()
        webView?.navigationDelegate = nil
        webView = nil
    }

    func emitCurrentSnapshot() {
        onSnapshotChange(snapshot)
    }

    func didReceiveFormState(_ isActive: Bool) {
        manager?.updateState(for: sessionId) { state in
            state.hasActiveQuizOrForm = isActive
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        snapshot.offlineErrorMessage = nil
        snapshot.isLoading = false
        snapshot.canGoBack = webView.canGoBack
        snapshot.canGoForward = webView.canGoForward
        if let urlString = webView.url?.absoluteString, urlString != "about:blank" {
            manager?.updateState(for: sessionId) { state in
                state.webCurrentURLString = urlString
            }
        }
        if let session = manager?.stack.sessions.first(where: { $0.id == sessionId }),
           session.state.documentScrollOffset > 0 {
            let offset = session.state.documentScrollOffset
            webView.evaluateJavaScript("window.scrollTo(0, \(offset));") { _, _ in }
        }
        emitCurrentSnapshot()
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        let nsError = error as NSError
        if nsError.domain == NSURLErrorDomain && nsError.code == NSURLErrorCancelled {
            return
        }
        snapshot.isLoading = false
        snapshot.offlineErrorMessage = error.localizedDescription
        emitCurrentSnapshot()
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        let nsError = error as NSError
        if nsError.domain == NSURLErrorDomain && nsError.code == NSURLErrorCancelled {
            return
        }
        snapshot.isLoading = false
        snapshot.offlineErrorMessage = error.localizedDescription
        emitCurrentSnapshot()
    }
}

// MARK: - Full-Screen Viewer Presentation Container

struct UnifiedViewerOverlay: View {
    let session: ViewerSession
    let viewerManager: ViewerManager
    let store: NikuStore

    @State private var isChromeVisible: Bool = true
    @State private var isPdfSearchPresented: Bool = false
    @State private var shareItems: [Any]? = nil

    private var effectiveChromeVisible: Bool {
        session.resource.requiresLockDownBrowser ? true : isChromeVisible
    }

    private var headerTitle: String {
        if session.resource.kind == .web,
           let pageTitle = session.state.webPageTitle?.trimmingCharacters(in: .whitespacesAndNewlines),
           !pageTitle.isEmpty {
            return pageTitle
        }
        return session.resource.title
    }

    var body: some View {
        ZStack(alignment: .top) {
            Group {
                switch session.resource.kind {
                case .pdf:
                    NativePDFViewer(
                        session: session,
                        viewerManager: viewerManager,
                        store: store,
                        isChromeVisible: $isChromeVisible,
                        isSearchBarPresented: $isPdfSearchPresented
                    )
                case .document:
                    NativeDocumentViewer(
                        session: session,
                        viewerManager: viewerManager,
                        isChromeVisible: $isChromeVisible
                    )
                case .video:
                    NativeVideoViewer(session: session, viewerManager: viewerManager, store: store)
                        .padding(.top, 56)
                case .web:
                    NativeWebViewer(
                        session: session,
                        viewerManager: viewerManager,
                        isChromeVisible: $isChromeVisible
                    )
                case .discussionDraft:
                    EmptyView()
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            floatingTopBar
        }
        .background(Color(.systemBackground))
        .background(ViewerSheetTransitionBridge())
        .onAppear {
            isChromeVisible = true
        }
        .onChange(of: session.id) { _, _ in
            isChromeVisible = true
        }
        .activeQuizCloseAlert(viewerManager: viewerManager, isActiveContext: true)
        .sheet(isPresented: Binding(
            get: { shareItems != nil },
            set: { if !$0 { shareItems = nil } }
        )) {
            if let shareItems {
                ViewerActivityShareSheet(items: shareItems)
                    .presentationDetents([.medium, .large])
            }
        }
    }

    private var floatingTopBar: some View {
        NikuGlassContainer(spacing: 8) {
            ZStack {
                HStack(spacing: effectiveChromeVisible ? 8 : 6) {
                    Image(systemName: session.resource.kind.systemImageName)
                        .font(effectiveChromeVisible ? .subheadline.weight(.semibold) : .caption2.weight(.semibold))
                        .foregroundStyle((session.resource.courseColor ?? .cobalt).textColor)

                    Text(headerTitle)
                        .font(effectiveChromeVisible ? .headline.weight(.semibold) : .caption.weight(.semibold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                }
                .padding(.horizontal, effectiveChromeVisible ? 16 : 12)
                .padding(.vertical, effectiveChromeVisible ? 10 : 6)
                .nikuGlassCapsule(interactive: effectiveChromeVisible)
                .padding(.horizontal, effectiveChromeVisible ? 58 : 16)

                if effectiveChromeVisible {
                    HStack {
                        closeButton
                        Spacer(minLength: 0)
                        overflowMenuButton
                    }
                    .transition(.scale(scale: 0.85).combined(with: .opacity))
                }
            }
            .frame(maxWidth: .infinity)
            .animation(.spring(response: 0.3, dampingFraction: 0.86), value: effectiveChromeVisible)
        }
        .padding(.horizontal, 12)
        .padding(.top, effectiveChromeVisible ? 14 : 8)
        .animation(.spring(response: 0.3, dampingFraction: 0.86), value: effectiveChromeVisible)
    }

    private var closeButton: some View {
        Button {
            viewerManager.requestClose(sessionId: session.id)
        } label: {
            Image(systemName: "xmark")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.primary)
                .frame(width: 44, height: 44)
                .nikuGlassCircle(interactive: true)
                .contentShape(Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Close viewer")
    }

    @ViewBuilder
    private var overflowMenuButton: some View {
        Menu {
            if session.resource.kind == .pdf {
                Button {
                    withAnimation(.easeInOut(duration: 0.2)) {
                        isChromeVisible = true
                        isPdfSearchPresented.toggle()
                    }
                } label: {
                    Label(isPdfSearchPresented ? "Hide Find in PDF" : "Find in PDF", systemImage: "doc.text.magnifyingglass")
                }
            }

            if session.resource.kind == .web && !session.resource.requiresLockDownBrowser {
                let webView = viewerManager.webView(for: session.id)
                Button {
                    webView?.goBack()
                } label: {
                    Label("Back", systemImage: "chevron.backward")
                }
                .disabled(webView?.canGoBack != true)

                Button {
                    webView?.goForward()
                } label: {
                    Label("Forward", systemImage: "chevron.forward")
                }
                .disabled(webView?.canGoForward != true)

                Button {
                    viewerManager.reloadWebView(for: session)
                } label: {
                    Label("Reload Page", systemImage: "arrow.clockwise")
                }

                if let externalURL = currentExternalURL() {
                    Button {
                        UIApplication.shared.open(externalURL)
                    } label: {
                        Label("Open in Safari", systemImage: "safari")
                    }
                }
            }

            if !viewerManager.stack.minimizedSessions.isEmpty {
                Button {
                    viewerManager.showSwitcherSheet = true
                } label: {
                    Label("Switch Session (\(viewerManager.stack.minimizedSessions.count))", systemImage: "square.stack")
                }
            }

            if !session.resource.requiresLockDownBrowser {
                Button {
                    prepareShareItems()
                } label: {
                    Label("Share", systemImage: "square.and.arrow.up")
                }
            }
        } label: {
            Image(systemName: "ellipsis")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.primary)
                .frame(width: 44, height: 44)
                .nikuGlassCircle(interactive: true)
                .contentShape(Circle())
        }
        .accessibilityLabel("Viewer actions")
    }

    private func currentExternalURL() -> URL? {
        let raw = session.state.webCurrentURLString ?? session.resource.urlString
        guard let url = URL(string: raw),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else {
            return nil
        }
        return url
    }

    private func prepareShareItems() {
        switch session.resource.kind {
        case .pdf:
            Task { @MainActor in
                if let store = viewerManager.store,
                   let pdfURL = try? await store.resolveDemoPDFURL(for: session.resource) {
                    shareItems = [pdfURL]
                } else if let pdfURL = try? DemoMediaCacheService.demoPDFURL(
                    for: session.resource,
                    cacheDirectory: viewerManager.cacheDirectoryURL
                ) {
                    shareItems = [pdfURL]
                } else if let url = currentExternalURL() {
                    shareItems = [url]
                } else {
                    shareItems = [session.resource.title]
                }
            }
        case .web:
            if let url = currentExternalURL() {
                shareItems = [url]
            } else {
                shareItems = [session.resource.title]
            }
        case .document:
            let text = session.resource.bodyNotes.isEmpty ? session.resource.summary : session.resource.bodyNotes
            shareItems = ["\(session.resource.title)\n\n\(text)"]
        case .video, .discussionDraft:
            if let url = currentExternalURL() {
                shareItems = [url]
            } else {
                shareItems = [session.resource.title]
            }
        }
    }
}

private struct ViewerActivityShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

// MARK: - Telegram-Style Minimized Viewer Bar & Switcher Sheet

public struct TelegramMinimizedViewerDock: View {
    public let viewerManager: ViewerManager
    public var store: NikuStore? = nil
    public var onRestoreDraft: ((DiscussionDraftItem) -> Void)? = nil

    public init(
        viewerManager: ViewerManager,
        store: NikuStore? = nil,
        onRestoreDraft: ((DiscussionDraftItem) -> Void)? = nil
    ) {
        self.viewerManager = viewerManager
        self.store = store
        self.onRestoreDraft = onRestoreDraft
    }

    public var body: some View {
        let minimized = viewerManager.stack.minimizedSessions
        let totalCount = minimized.count

        if let recent = minimized.first {
            NikuGlassContainer(spacing: 10) {
                HStack(spacing: 12) {
                    Button {
                        viewerManager.restore(sessionId: recent.id)
                    } label: {
                        HStack(spacing: 10) {
                            RoundedRectangle(cornerRadius: 2, style: .continuous)
                                .fill((recent.resource.courseColor ?? .cobalt).color)
                                .frame(width: 4, height: 26)

                            Image(systemName: recent.resource.kind.systemImageName)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle((recent.resource.courseColor ?? .cobalt).textColor)

                            VStack(alignment: .leading, spacing: 1) {
                                Text(recent.resource.title)
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(.primary)
                                    .lineLimit(1)
                                Text(recent.resource.kind == .discussionDraft ? recent.resource.subtitle : (recent.state.progressSummary(for: recent.resource.kind) ?? recent.resource.subtitle))
                                    .font(.caption2)
                                    .foregroundStyle(recent.state.hasActiveQuizOrForm ? CourseColorToken.amber.textColor : .secondary)
                                    .lineLimit(1)
                            }

                            Spacer(minLength: 4)

                            if totalCount > 1 {
                                Button {
                                    viewerManager.showSwitcherSheet = true
                                } label: {
                                    HStack(spacing: 4) {
                                        Image(systemName: "square.stack.fill")
                                            .font(.caption2)
                                        Text("\(totalCount)")
                                            .font(.caption2.weight(.bold))
                                    }
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(Color.accentColor.opacity(0.14))
                                    .foregroundStyle(Color.accentColor)
                                    .clipShape(Capsule())
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("Open multi-session switcher (\(totalCount) sessions)")
                            }
                        }
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Dock item: \(recent.resource.title). Tap to restore.")

                    Button {
                        viewerManager.requestClose(sessionId: recent.id)
                    } label: {
                        Image(systemName: "xmark")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(.secondary)
                            .frame(width: 28, height: 28)
                            .background(Color(uiColor: .tertiarySystemFill))
                            .clipShape(Circle())
                            .frame(minWidth: 44, minHeight: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Close or discard \(recent.resource.title)")
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 6)
                .nikuGlassCapsule(interactive: true)
                .background {
                    if totalCount > 1 {
                        Capsule()
                            .fill(Color(uiColor: .secondarySystemGroupedBackground).opacity(0.65))
                            .padding(.horizontal, 10)
                            .offset(y: -4)
                    }
                }
            }
        }
    }
}

public typealias MinimizedViewerBar = TelegramMinimizedViewerDock

struct MinimizedViewersSwitcherSheet: View {
    let viewerManager: ViewerManager
    var store: NikuStore? = nil
    var onRestoreDraft: ((DiscussionDraftItem) -> Void)? = nil

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                if viewerManager.stack.minimizedSessions.isEmpty {
                    Text("No minimized viewers or drafts.")
                        .foregroundStyle(.secondary)
                } else {
                    Section {
                        ForEach(viewerManager.stack.minimizedSessions) { session in
                            MinimizedSessionSwitcherRow(
                                session: session,
                                onRestore: {
                                    viewerManager.restore(sessionId: session.id)
                                    dismiss()
                                },
                                onClose: {
                                    viewerManager.requestClose(sessionId: session.id)
                                }
                            )
                        }
                    } header: {
                        Text("Dock Sessions (\(viewerManager.stack.minimizedSessions.count))")
                    } footer: {
                        Text("Minimized viewers and discussion reply drafts are retained without limit until explicitly closed or discarded. Unsaved quiz responses do not survive app termination.")
                    }
                }
            }
            .navigationTitle("Dock Items")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
            .activeQuizCloseAlert(viewerManager: viewerManager, isActiveContext: viewerManager.showSwitcherSheet)
        }
    }
}

// MARK: - Minimized Draft Rows

private struct MinimizedDraftDockRow: View {
    let draft: DiscussionDraftItem
    let courseCode: String
    let color: CourseColorToken
    let totalCount: Int
    let onRestore: () -> Void
    let onOpenSwitcher: () -> Void
    let onDiscard: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Button {
                if totalCount > 1 {
                    onOpenSwitcher()
                } else {
                    onRestore()
                }
            } label: {
                HStack(spacing: 10) {
                    RoundedRectangle(cornerRadius: 2, style: .continuous)
                        .fill(color.color)
                        .frame(width: 4, height: 26)

                    Image(systemName: "bubble.left.and.pencil")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(color.textColor)

                    VStack(alignment: .leading, spacing: 1) {
                        Text("Reply draft - \(courseCode)")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                        Text(draft.text)
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }

                    Spacer(minLength: 4)

                    if totalCount > 1 {
                        HStack(spacing: 4) {
                            Image(systemName: "square.stack.fill")
                                .font(.caption2)
                            Text("\(totalCount)")
                                .font(.caption2.weight(.bold))
                        }
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(Color.accentColor.opacity(0.12))
                        .foregroundStyle(Color.accentColor)
                        .clipShape(Capsule())
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Reply draft for \(courseCode). Tap to restore thread.")

            Button(action: onDiscard) {
                Image(systemName: "xmark")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.secondary)
                    .frame(width: 26, height: 26)
                    .background(Color(uiColor: .tertiarySystemFill))
                    .clipShape(Circle())
                    .frame(minWidth: 44, minHeight: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Discard reply draft for \(courseCode)")
        }
    }
}

private struct MinimizedDraftSwitcherRow: View {
    let draft: DiscussionDraftItem
    let courseCode: String
    let color: CourseColorToken
    let onRestore: () -> Void
    let onDiscard: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Button(action: onRestore) {
                HStack(spacing: 10) {
                    RoundedRectangle(cornerRadius: 2, style: .continuous)
                        .fill(color.color)
                        .frame(width: 4, height: 34)

                    Image(systemName: "bubble.left.and.pencil")
                        .foregroundStyle(color.textColor)

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Reply draft - \(courseCode)")
                            .font(.subheadline.weight(.medium))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                        Text(draft.text)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    Spacer()
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Button(action: onDiscard) {
                Image(systemName: "xmark.circle.fill")
                    .font(.title3)
                    .foregroundStyle(.secondary)
                    .frame(minWidth: 44, minHeight: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Discard draft for \(courseCode)")
        }
    }
}

private struct MinimizedSessionSwitcherRow: View {
    let session: ViewerSession
    let onRestore: () -> Void
    let onClose: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Button(action: onRestore) {
                HStack(spacing: 10) {
                    RoundedRectangle(cornerRadius: 2, style: .continuous)
                        .fill((session.resource.courseColor ?? .cobalt).color)
                        .frame(width: 4, height: 34)

                    Image(systemName: session.resource.kind.systemImageName)
                        .foregroundStyle((session.resource.courseColor ?? .cobalt).textColor)

                    VStack(alignment: .leading, spacing: 2) {
                        Text(session.resource.title)
                            .font(.subheadline.weight(.medium))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                        Text(session.state.progressSummary(for: session.resource.kind) ?? session.resource.subtitle)
                            .font(.caption)
                            .foregroundStyle(session.state.hasActiveQuizOrForm ? CourseColorToken.amber.textColor : .secondary)
                    }
                    Spacer()
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            Button(action: onClose) {
                Image(systemName: "xmark.circle.fill")
                    .font(.title3)
                    .foregroundStyle(.secondary)
                    .frame(minWidth: 44, minHeight: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Close \(session.resource.title)")
        }
    }
}

struct ActiveQuizCloseAlertModifier: ViewModifier {
    let viewerManager: ViewerManager
    let isActiveContext: Bool

    func body(content: Content) -> some View {
        let isDraft = viewerManager.closeConfirmationTarget?.session.resource.kind == .discussionDraft
        let alertTitle = isDraft ? "Discard Draft?" : "Active Quiz or Form"
        let discardButton = isDraft ? "Discard Draft" : "Discard Responses"
        let keepButton = isDraft ? "Keep Draft" : "Keep Open"

        content.alert(
            alertTitle,
            isPresented: Binding(
                get: { isActiveContext && viewerManager.closeConfirmationTarget != nil },
                set: { presented in
                    if !presented && isActiveContext {
                        viewerManager.cancelForceClose()
                    }
                }
            ),
            presenting: isActiveContext ? viewerManager.closeConfirmationTarget : nil
        ) { _ in
            Button(discardButton, role: .destructive) {
                viewerManager.confirmForceClose()
            }
            Button(keepButton, role: .cancel) {
                viewerManager.cancelForceClose()
            }
        } message: { target in
            Text(target.message)
        }
    }
}

extension View {
    func activeQuizCloseAlert(viewerManager: ViewerManager, isActiveContext: Bool) -> some View {
        modifier(ActiveQuizCloseAlertModifier(viewerManager: viewerManager, isActiveContext: isActiveContext))
    }
}

/// Synchronizes the behind-sheet `UIWindow` backdrop and `presentingViewController` scale/corner radius
/// with UIKit's `.pageSheet` transition coordinator (including interactive swipe-down cancellation).
private struct ViewerSheetTransitionBridge: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> BridgeViewController {
        BridgeViewController()
    }

    func updateUIViewController(_ uiViewController: BridgeViewController, context: Context) {}

    final class BridgeViewController: UIViewController {
        private weak var trackedWindow: UIWindow?
        private var originalWindowBackgroundColor: UIColor?
        private var hasCapturedWindowColor = false

        private weak var trackedPresentingView: UIView?
        private var originalPresentingTransform: CGAffineTransform = .identity
        private var originalPresentingCornerRadius: CGFloat = 0
        private var originalPresentingCornerCurve: CALayerCornerCurve = .circular
        private var originalPresentingClipsToBounds = false
        private var originalPresentingAlpha: CGFloat = 1.0
        private var hasCapturedPresentingState = false
        private var didApplyManualScale = false

        override func loadView() {
            let passthroughView = UIView()
            passthroughView.backgroundColor = .clear
            passthroughView.isUserInteractionEnabled = false
            view = passthroughView
        }

        override func viewWillAppear(_ animated: Bool) {
            super.viewWillAppear(animated)

            let hostVC = parent ?? self
            _ = hostVC.sheetPresentationController
            let presentingVC = hostVC.presentingViewController ?? presentingViewController
            let window = view.window ?? hostVC.view.window ?? presentingVC?.view.window

            if let window {
                if !hasCapturedWindowColor {
                    trackedWindow = window
                    originalWindowBackgroundColor = window.backgroundColor
                    hasCapturedWindowColor = true
                }
                window.backgroundColor = .black
            }

            if let presentingView = presentingVC?.view, !hasCapturedPresentingState {
                trackedPresentingView = presentingView
                originalPresentingTransform = presentingView.transform
                originalPresentingCornerRadius = presentingView.layer.cornerRadius
                originalPresentingCornerCurve = presentingView.layer.cornerCurve
                originalPresentingClipsToBounds = presentingView.clipsToBounds
                originalPresentingAlpha = presentingView.alpha
                hasCapturedPresentingState = true
            }

            let coordinator = hostVC.transitionCoordinator ?? transitionCoordinator
            if let coordinator {
                coordinator.animate(alongsideTransition: { [weak self] _ in
                    self?.applyPresentedBackdropIfNeeded()
                }, completion: { [weak self] context in
                    if context.isCancelled {
                        self?.restoreAll()
                    }
                })
            } else {
                applyPresentedBackdropIfNeeded()
            }
        }

        override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            let hostVC = parent ?? self
            if !(hostVC.isBeingDismissed || isBeingDismissed) {
                (trackedWindow ?? view.window ?? hostVC.view.window)?.backgroundColor = .black
                if didApplyManualScale && !UIAccessibility.isReduceMotionEnabled {
                    applyManualScale()
                }
            }
        }

        override func viewWillDisappear(_ animated: Bool) {
            super.viewWillDisappear(animated)

            let hostVC = parent ?? self
            guard hostVC.isBeingDismissed || isBeingDismissed else { return }

            let coordinator = hostVC.transitionCoordinator ?? transitionCoordinator
            if let coordinator {
                coordinator.animate(alongsideTransition: { [weak self] _ in
                    self?.restorePresentingViewAnimatablePropertiesIfApplied()
                }, completion: { [weak self] context in
                    guard let self else { return }
                    if context.isCancelled {
                        self.trackedWindow?.backgroundColor = .black
                        if self.didApplyManualScale && !UIAccessibility.isReduceMotionEnabled {
                            self.applyManualScale()
                        }
                    } else {
                        self.restoreAll()
                    }
                })
            } else {
                restoreAll()
            }
        }

        private func applyPresentedBackdropIfNeeded() {
            trackedWindow?.backgroundColor = .black
            guard !UIAccessibility.isReduceMotionEnabled,
                  let presentingView = trackedPresentingView else {
                return
            }
            if didApplyManualScale || presentingView.transform.isIdentity {
                applyManualScale()
                didApplyManualScale = true
            }
        }

        private func applyManualScale() {
            guard let presentingView = trackedPresentingView else { return }
            presentingView.transform = CGAffineTransform(scaleX: 0.93, y: 0.93)
            presentingView.layer.cornerCurve = .continuous
            presentingView.layer.cornerRadius = 38
            presentingView.clipsToBounds = true
            presentingView.alpha = 0.88
        }

        private func restorePresentingViewAnimatablePropertiesIfApplied() {
            guard didApplyManualScale,
                  hasCapturedPresentingState,
                  let presentingView = trackedPresentingView else {
                return
            }
            presentingView.transform = originalPresentingTransform
            presentingView.layer.cornerRadius = originalPresentingCornerRadius
            presentingView.alpha = originalPresentingAlpha
        }

        private func restoreAll() {
            restorePresentingViewAnimatablePropertiesIfApplied()
            if didApplyManualScale,
               hasCapturedPresentingState,
               let presentingView = trackedPresentingView {
                presentingView.layer.cornerCurve = originalPresentingCornerCurve
                presentingView.clipsToBounds = originalPresentingClipsToBounds
            }
            didApplyManualScale = false
            if hasCapturedWindowColor {
                trackedWindow?.backgroundColor = originalWindowBackgroundColor
            }
        }
    }
}
#endif
