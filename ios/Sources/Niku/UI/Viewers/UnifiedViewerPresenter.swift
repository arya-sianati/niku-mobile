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
    private weak var store: NikuStore?

    private var webViews: [String: WKWebView] = [:]
    private var webCoordinators: [String: RetainedWebCoordinator] = [:]
    private var avPlayers: [String: AVPlayer] = [:]
    private var videoTimeObservers: [String: (player: AVPlayer, token: Any)] = [:]

    public init(
        store: NikuStore? = nil,
        cacheDirectoryURL: URL = DiskCacheManager.defaultViewerCacheDirectoryURL()
    ) {
        self.store = store
        self.cacheDirectoryURL = cacheDirectoryURL
    }

    public func open(_ resource: ViewerResource) {
        let result = stack.open(resource, at: Date())
        for evictedId in result.evictedSessionIds {
            destroyRetainedResources(for: evictedId)
        }
    }

    public func openContentItem(_ item: ContentItem, course: Course?, color: CourseColorToken?) {
        let resource = ViewerResource.from(contentItem: item, course: course, color: color)
        open(resource)
    }

    public func openAttachment(_ attachment: ReferenceAttachment, course: Course?, color: CourseColorToken?) {
        let resource = ViewerResource.from(attachment: attachment, course: course, color: color)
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
        if let active = stack.activeSession, active.resource.kind == .video, let player = avPlayers[active.id] {
            let seconds = player.currentTime().seconds
            if seconds.isFinite && seconds >= 0 {
                stack.updateState(for: active.id) { state in
                    state.videoPlaybackSeconds = seconds
                }
            }
            player.pause()
        }
        stack.minimizeActive(at: Date())
    }

    public func restore(sessionId: String) {
        showSwitcherSheet = false
        stack.restore(sessionId: sessionId, at: Date())
    }

    public func updateState(for sessionId: String, _ mutate: (inout ViewerStatePayload) -> Void) {
        stack.updateState(for: sessionId, mutate)
    }

    public func requestClose(sessionId: String) {
        switch stack.requestClose(sessionId: sessionId) {
        case .closed(let evictedId):
            destroyRetainedResources(for: evictedId)
        case .requiresConfirmation(let session, let message):
            closeConfirmationTarget = (session, message)
        }
    }

    public func confirmForceClose() {
        guard let target = closeConfirmationTarget else { return }
        closeConfirmationTarget = nil
        stack.confirmForceClose(sessionId: target.session.id)
        destroyRetainedResources(for: target.session.id)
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

        loadInitialContent(for: session.resource, into: webView)
        return webView
    }

    func bindNavigationSnapshotCallback(
        for sessionId: String,
        onSnapshotChange: @escaping @MainActor (WebNavigationSnapshot) -> Void
    ) {
        webCoordinators[sessionId]?.onSnapshotChange = onSnapshotChange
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

    private func destroyRetainedResources(for sessionId: String) {
        if let webView = webViews.removeValue(forKey: sessionId) {
            webView.stopLoading()
            webView.navigationDelegate = nil
            webView.configuration.userContentController.removeScriptMessageHandler(forName: "nikuFormState")
        }
        webCoordinators.removeValue(forKey: sessionId)

        if let observerRecord = videoTimeObservers.removeValue(forKey: sessionId) {
            observerRecord.player.pause()
            observerRecord.player.removeTimeObserver(observerRecord.token)
        }
        if let player = avPlayers.removeValue(forKey: sessionId) {
            player.pause()
            player.replaceCurrentItem(with: nil)
        }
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
            }
        ]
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

    @State private var dragOffsetY: CGFloat = 0

    private var canMinimize: Bool {
        !session.resource.requiresLockDownBrowser
    }

    var body: some View {
        VStack(spacing: 0) {
            viewerChromeHeader

            Divider()

            Group {
                switch session.resource.kind {
                case .pdf:
                    NativePDFViewer(session: session, viewerManager: viewerManager, store: store)
                case .document:
                    NativeDocumentViewer(session: session, viewerManager: viewerManager)
                case .video:
                    NativeVideoViewer(session: session, viewerManager: viewerManager, store: store)
                case .web:
                    NativeWebViewer(session: session, viewerManager: viewerManager)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .background(Color(.systemBackground))
        .offset(y: dragOffsetY)
        .activeQuizCloseAlert(viewerManager: viewerManager, isActiveContext: true)
    }

    private var viewerChromeHeader: some View {
        VStack(spacing: 6) {
            if canMinimize {
                Capsule()
                    .fill(Color.secondary.opacity(0.4))
                    .frame(width: 38, height: 5)
                    .padding(.top, 8)
            } else {
                Spacer().frame(height: 8)
            }

            HStack(spacing: 8) {
                if canMinimize {
                    Button {
                        viewerManager.minimizeActive()
                    } label: {
                        Image(systemName: "chevron.down.circle.fill")
                            .font(.title3)
                            .symbolRenderingMode(.hierarchical)
                            .frame(minWidth: 44, minHeight: 44)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel("Minimize viewer")
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text(session.resource.title)
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(1)
                    Text(session.resource.subtitle)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }

                Spacer()

                Button {
                    viewerManager.requestClose(sessionId: session.id)
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.title3)
                        .symbolRenderingMode(.hierarchical)
                        .foregroundStyle(.secondary)
                        .frame(minWidth: 44, minHeight: 44)
                        .contentShape(Rectangle())
                }
                .accessibilityLabel("Close viewer")
            }
            .padding(.horizontal, 12)
            .padding(.bottom, 6)
        }
        .background(.bar)
        .contentShape(Rectangle())
        .gesture(
            DragGesture(minimumDistance: 12)
                .onChanged { value in
                    guard canMinimize, value.translation.height > 0 else { return }
                    dragOffsetY = value.translation.height
                }
                .onEnded { value in
                    guard canMinimize else {
                        dragOffsetY = 0
                        return
                    }
                    if value.translation.height > 75 || value.predictedEndTranslation.height > 140 {
                        dragOffsetY = 0
                        viewerManager.minimizeActive()
                    } else {
                        withAnimation(.spring(response: 0.25, dampingFraction: 0.85)) {
                            dragOffsetY = 0
                        }
                    }
                }
        )
    }
}

// MARK: - Telegram-Style Minimized Viewer Bar & Switcher Sheet

struct MinimizedViewerBar: View {
    let viewerManager: ViewerManager

    var body: some View {
        let minimized = viewerManager.stack.minimizedSessions
        if let recent = minimized.first {
            HStack(spacing: 10) {
                Button {
                    viewerManager.restore(sessionId: recent.id)
                } label: {
                    HStack(spacing: 10) {
                        RoundedRectangle(cornerRadius: 2, style: .continuous)
                            .fill((recent.resource.courseColor ?? .cobalt).color)
                            .frame(width: 4, height: 28)

                        Image(systemName: recent.resource.kind.systemImageName)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle((recent.resource.courseColor ?? .cobalt).textColor)

                        VStack(alignment: .leading, spacing: 1) {
                            Text(recent.resource.title)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.primary)
                                .lineLimit(1)
                            Text(recent.state.progressSummary(for: recent.resource.kind) ?? recent.resource.subtitle)
                                .font(.caption2)
                                .foregroundStyle(recent.state.hasActiveQuizOrForm ? CourseColorToken.amber.textColor : .secondary)
                                .lineLimit(1)
                        }
                        Spacer(minLength: 4)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Restore \(recent.resource.title)")

                if minimized.count > 1 {
                    Button {
                        viewerManager.showSwitcherSheet = true
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "square.stack.fill")
                            Text("\(minimized.count) open")
                        }
                        .font(.caption2.weight(.semibold))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 5)
                        .background(Color.accentColor.opacity(0.14))
                        .foregroundStyle(Color.accentColor)
                        .clipShape(Capsule())
                    }
                    .accessibilityLabel("Show all \(minimized.count) minimized viewers")
                }

                Button {
                    viewerManager.requestClose(sessionId: recent.id)
                } label: {
                    Image(systemName: "xmark")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.secondary)
                        .frame(width: 28, height: 28)
                        .background(Color(.tertiarySystemFill))
                        .clipShape(Circle())
                        .frame(minWidth: 44, minHeight: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Close \(recent.resource.title)")
            }
            .padding(.leading, 12)
            .padding(.trailing, 4)
            .padding(.vertical, 2)
            .background(.ultraThinMaterial)
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(Color.primary.opacity(0.08), lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .shadow(color: Color.black.opacity(0.08), radius: 8, y: 2)
            .padding(.horizontal, 12)
            .padding(.bottom, 6)
        }
    }
}

struct MinimizedViewersSwitcherSheet: View {
    let viewerManager: ViewerManager
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                if viewerManager.stack.minimizedSessions.isEmpty {
                    Text("No minimized viewers.")
                        .foregroundStyle(.secondary)
                } else {
                    Section {
                        ForEach(viewerManager.stack.minimizedSessions) { session in
                            HStack(spacing: 12) {
                                Button {
                                    viewerManager.restore(sessionId: session.id)
                                    dismiss()
                                } label: {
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

                                Button {
                                    viewerManager.requestClose(sessionId: session.id)
                                } label: {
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
                    } footer: {
                        Text("Minimized viewers preserve PDF page positions, reading offsets, video playback time, and active WebView sessions (up to \(ViewerStackState.maxSessions) open simultaneously). Unsaved quiz responses do not survive app termination.")
                    }
                }
            }
            .navigationTitle("Minimized Viewers")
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

struct ActiveQuizCloseAlertModifier: ViewModifier {
    let viewerManager: ViewerManager
    let isActiveContext: Bool

    func body(content: Content) -> some View {
        content.alert(
            "Active Quiz or Form",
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
            Button("Discard & Close", role: .destructive) {
                viewerManager.confirmForceClose()
            }
            Button("Keep Open", role: .cancel) {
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
#endif
