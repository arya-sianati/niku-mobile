#if os(iOS)
import SwiftUI
import UIKit
import PDFKit
import AVKit
import AVFoundation
import WebKit

// MARK: - PDFKit Viewer

struct NativePDFViewer: View {
    let session: ViewerSession
    let viewerManager: ViewerManager
    let store: NikuStore
    @Binding var isChromeVisible: Bool
    @Binding var isSearchBarPresented: Bool

    @State private var fileURL: URL?
    @State private var loadError: String?
    @State private var activeSearchQuery: String = ""
    @State private var draftSearchQuery: String = ""
    @State private var currentMatchIndex: Int = 0
    @State private var totalMatches: Int = 0
    @State private var pdfHasNoExtractableText: Bool = false
    @State private var pdfIsEncrypted: Bool = false

    var body: some View {
        Group {
            if session.resource.simulateUnsupportedFormat {
                ViewerFallbackView(
                    icon: "exclamationmark.triangle.fill",
                    title: "Unsupported or Unavailable PDF",
                    message: "This sample file demonstrates safe fallback handling when a Brightspace PDF cannot be decoded.",
                    externalURLString: session.resource.urlString
                )
            } else if let loadError {
                ViewerFallbackView(
                    icon: "wifi.slash",
                    title: "Could Not Open PDF",
                    message: loadError,
                    externalURLString: session.resource.urlString
                )
            } else if let fileURL {
                ZStack(alignment: .bottom) {
                    PDFKitRepresentableView(
                        url: fileURL,
                        initialPageIndex: session.state.pdfPageIndex,
                        searchQuery: activeSearchQuery,
                        activeMatchIndex: currentMatchIndex,
                        onPageChange: { pageIndex, totalPages in
                            viewerManager.updateState(for: session.id) { state in
                                state.pdfPageIndex = pageIndex
                                state.pdfTotalPages = max(1, totalPages)
                            }
                        },
                        onSearchResultsChange: { total, isEncrypted, hasNoText in
                            totalMatches = total
                            pdfIsEncrypted = isEncrypted
                            pdfHasNoExtractableText = hasNoText
                            if currentMatchIndex >= max(1, total) {
                                currentMatchIndex = 0
                            }
                        },
                        onScrollDirectionChange: { isScrollingDown in
                            withAnimation(.easeInOut(duration: 0.22)) {
                                isChromeVisible = !isScrollingDown
                            }
                        },
                        onTap: {
                            withAnimation(.easeInOut(duration: 0.22)) {
                                isChromeVisible.toggle()
                            }
                        }
                    )
                    .ignoresSafeArea(edges: .bottom)

                    floatingBottomControls
                }
            } else {
                ProgressView("Preparing sample PDF…")
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .task(id: "\(session.id)|\(session.state.pdfSearchQuery ?? "")") {
            loadError = nil
            activeSearchQuery = session.state.pdfSearchQuery ?? ""
            draftSearchQuery = activeSearchQuery
            currentMatchIndex = 0
            do {
                let url = try DemoMediaCacheService.demoPDFURL(
                    for: session.resource,
                    cacheDirectory: viewerManager.cacheDirectoryURL
                )
                fileURL = url
                if session.resource.id.hasPrefix("content:") {
                    let contentId = String(session.resource.id.dropFirst("content:".count))
                    store.handlePdfCached(contentItemId: contentId, courseId: session.resource.courseId, fileURL: url)
                } else {
                    store.refreshDiskCacheSize()
                }
            } catch {
                loadError = error.localizedDescription
            }
        }
    }

    private var floatingBottomControls: some View {
        NikuGlassContainer(spacing: 8) {
            VStack(spacing: 8) {
                if isSearchBarPresented {
                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)

                        TextField("Find in PDF…", text: $draftSearchQuery)
                            .textFieldStyle(.plain)
                            .font(.subheadline)
                            .submitLabel(.search)
                            .onSubmit {
                                applyDraftPdfSearch()
                            }
                            .onChange(of: draftSearchQuery) { _, newValue in
                                activeSearchQuery = newValue
                                currentMatchIndex = 0
                            }

                        Button("Done") {
                            withAnimation(.easeInOut(duration: 0.2)) {
                                isSearchBarPresented = false
                            }
                        }
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(NikuTheme.accentBlue)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)
                    .nikuGlassCapsule(interactive: true)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                }

                if !activeSearchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    HStack(spacing: 10) {
                        Image(systemName: "magnifyingglass")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)

                        Text(activeSearchQuery)
                            .font(.caption.weight(.semibold))
                            .lineLimit(1)

                        Spacer()

                        if pdfIsEncrypted {
                            Text("Encrypted PDF")
                                .font(.caption2.weight(.medium))
                                .foregroundStyle(.secondary)
                        } else if pdfHasNoExtractableText {
                            Text("No extractable text")
                                .font(.caption2.weight(.medium))
                                .foregroundStyle(.secondary)
                        } else if totalMatches == 0 {
                            Text("0 / 0")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(.secondary)
                        } else {
                            Text("\(min(currentMatchIndex + 1, totalMatches)) / \(totalMatches)")
                                .font(.caption2.weight(.bold))
                                .monospacedDigit()
                        }

                        Button {
                            guard totalMatches > 0 else { return }
                            currentMatchIndex = (currentMatchIndex - 1 + totalMatches) % totalMatches
                        } label: {
                            Image(systemName: "chevron.up")
                                .font(.caption.weight(.bold))
                                .frame(width: 28, height: 28)
                        }
                        .disabled(totalMatches == 0)
                        .accessibilityLabel("Previous match")

                        Button {
                            guard totalMatches > 0 else { return }
                            currentMatchIndex = (currentMatchIndex + 1) % totalMatches
                        } label: {
                            Image(systemName: "chevron.down")
                                .font(.caption.weight(.bold))
                                .frame(width: 28, height: 28)
                        }
                        .disabled(totalMatches == 0)
                        .accessibilityLabel("Next match")

                        Button("Clear") {
                            activeSearchQuery = ""
                            draftSearchQuery = ""
                            totalMatches = 0
                            currentMatchIndex = 0
                            isSearchBarPresented = false
                            viewerManager.updateState(for: session.id) { state in
                                state.pdfSearchQuery = nil
                            }
                        }
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(NikuTheme.accentBlue)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .nikuGlassCapsule(interactive: true)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                }

                if isChromeVisible {
                    HStack(spacing: 10) {
                        Label(
                            "Page \(min(session.state.pdfPageIndex + 1, session.state.pdfTotalPages)) of \(session.state.pdfTotalPages)",
                            systemImage: "doc.richtext"
                        )
                        .font(.caption.weight(.semibold))
                        .monospacedDigit()
                        .foregroundStyle(.primary)

                        Text("•")
                            .font(.caption2)
                            .foregroundStyle(.tertiary)

                        Text("Cached offline")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .nikuGlassCapsule(interactive: true)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 12)
    }

    private func applyDraftPdfSearch() {
        activeSearchQuery = draftSearchQuery
        currentMatchIndex = 0
        viewerManager.updateState(for: session.id) { state in
            let trimmed = draftSearchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
            state.pdfSearchQuery = trimmed.isEmpty ? nil : trimmed
        }
    }
}

struct PDFKitRepresentableView: UIViewRepresentable {
    let url: URL
    var initialPageIndex: Int = 0
    var searchQuery: String = ""
    var activeMatchIndex: Int = 0
    var onPageChange: @MainActor (Int, Int) -> Void = { _, _ in }
    var onSearchResultsChange: @MainActor (Int, Bool, Bool) -> Void = { _, _, _ in }
    var onScrollDirectionChange: @MainActor (Bool) -> Void = { _ in }
    var onTap: @MainActor () -> Void = {}

    func makeCoordinator() -> Coordinator {
        Coordinator(
            onPageChange: onPageChange,
            onSearchResultsChange: onSearchResultsChange,
            onScrollDirectionChange: onScrollDirectionChange,
            onTap: onTap
        )
    }

    func makeUIView(context: Context) -> PDFView {
        let pdfView = PDFView()
        pdfView.autoScales = true
        pdfView.displayMode = .singlePageContinuous
        pdfView.displayDirection = .vertical
        pdfView.backgroundColor = .systemGroupedBackground
        pdfView.pageBreakMargins = UIEdgeInsets(top: 12, left: 0, bottom: 12, right: 0)

        if let internalScrollView = pdfView.subviews.compactMap({ $0 as? UIScrollView }).first {
            internalScrollView.contentInset = UIEdgeInsets(top: 64, left: 0, bottom: 72, right: 0)
            internalScrollView.verticalScrollIndicatorInsets = UIEdgeInsets(top: 64, left: 0, bottom: 72, right: 0)
        }

        if let document = PDFDocument(url: url) {
            pdfView.document = document
            let clamped = min(max(0, initialPageIndex), max(0, document.pageCount - 1))
            if let page = document.page(at: clamped) {
                pdfView.go(to: page)
            }
            let total = document.pageCount
            Task { @MainActor in
                onPageChange(clamped, total)
            }
        }

        context.coordinator.attach(to: pdfView)
        context.coordinator.applySearch(query: searchQuery, activeIndex: activeMatchIndex, preferredPageIndex: initialPageIndex, in: pdfView)
        return pdfView
    }

    func updateUIView(_ uiView: PDFView, context: Context) {
        context.coordinator.onPageChange = onPageChange
        context.coordinator.onSearchResultsChange = onSearchResultsChange
        context.coordinator.onScrollDirectionChange = onScrollDirectionChange
        context.coordinator.onTap = onTap
        context.coordinator.applySearch(query: searchQuery, activeIndex: activeMatchIndex, preferredPageIndex: initialPageIndex, in: uiView)
    }

    @MainActor
    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        var onPageChange: @MainActor (Int, Int) -> Void
        var onSearchResultsChange: @MainActor (Int, Bool, Bool) -> Void
        var onScrollDirectionChange: @MainActor (Bool) -> Void
        var onTap: @MainActor () -> Void
        private weak var pdfView: PDFView?
        private var offsetObserver: NSKeyValueObservation?
        nonisolated(unsafe) private var observer: NSObjectProtocol?
        private var lastQuery: String = ""
        private var lastActiveIndex: Int = -1
        private var cachedMatches: [PDFSelection] = []

        init(
            onPageChange: @MainActor @escaping (Int, Int) -> Void,
            onSearchResultsChange: @MainActor @escaping (Int, Bool, Bool) -> Void,
            onScrollDirectionChange: @MainActor @escaping (Bool) -> Void,
            onTap: @MainActor @escaping () -> Void
        ) {
            self.onPageChange = onPageChange
            self.onSearchResultsChange = onSearchResultsChange
            self.onScrollDirectionChange = onScrollDirectionChange
            self.onTap = onTap
        }

        func applySearch(query: String, activeIndex: Int, preferredPageIndex: Int, in pdfView: PDFView) {
            let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
            guard let document = pdfView.document else { return }

            if trimmed.isEmpty {
                if !lastQuery.isEmpty || pdfView.highlightedSelections != nil {
                    lastQuery = ""
                    lastActiveIndex = -1
                    cachedMatches = []
                    pdfView.highlightedSelections = nil
                    pdfView.setCurrentSelection(nil, animate: false)
                    Task { @MainActor in
                        onSearchResultsChange(0, false, false)
                    }
                }
                return
            }

            if trimmed != lastQuery {
                lastQuery = trimmed
                lastActiveIndex = -1

                let isEncrypted = document.isEncrypted && document.isLocked
                var hasAnyText = false
                for i in 0..<document.pageCount {
                    if let s = document.page(at: i)?.string, !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                        hasAnyText = true
                        break
                    }
                }

                var matches = document.findString(trimmed, withOptions: [.caseInsensitive, .diacriticInsensitive])
                if matches.isEmpty {
                    let tokens = trimmed.split(separator: " ").map(String.init).filter { $0.count >= 2 }
                    for token in tokens {
                        matches.append(contentsOf: document.findString(token, withOptions: [.caseInsensitive, .diacriticInsensitive]))
                    }
                }

                for selection in matches {
                    selection.color = UIColor.systemYellow.withAlphaComponent(0.45)
                }
                cachedMatches = matches
                pdfView.highlightedSelections = matches.isEmpty ? nil : matches

                let count = matches.count
                Task { @MainActor in
                    onSearchResultsChange(count, isEncrypted, !isEncrypted && !hasAnyText)
                }

                if let firstTarget = matches.first(where: { sel in
                    guard let page = sel.pages.first else { return false }
                    return document.index(for: page) == preferredPageIndex
                }) ?? matches.first {
                    pdfView.go(to: firstTarget)
                }
                return
            }

            if activeIndex != lastActiveIndex, !cachedMatches.isEmpty {
                lastActiveIndex = activeIndex
                let clamped = min(max(0, activeIndex), cachedMatches.count - 1)
                let sel = cachedMatches[clamped]
                pdfView.setCurrentSelection(sel, animate: true)
                pdfView.go(to: sel)
            }
        }

        func attach(to pdfView: PDFView) {
            self.pdfView = pdfView
            if let observer {
                NotificationCenter.default.removeObserver(observer)
            }
            observer = NotificationCenter.default.addObserver(
                forName: Notification.Name.PDFViewPageChanged,
                object: pdfView,
                queue: .main
            ) { [weak self] _ in
                Task { @MainActor in
                    guard let self, let pdfView = self.pdfView,
                          let doc = pdfView.document,
                          let currentPage = pdfView.currentPage else { return }
                    let idx = doc.index(for: currentPage)
                    if idx != NSNotFound {
                        self.onPageChange(idx, doc.pageCount)
                    }
                }
            }

            let tap = UITapGestureRecognizer(target: self, action: #selector(handleTap))
            tap.cancelsTouchesInView = false
            tap.delegate = self
            pdfView.addGestureRecognizer(tap)

            if let scrollView = findScrollView(in: pdfView) {
                offsetObserver = scrollView.observe(\.contentOffset, options: [.old, .new]) { [weak self] _, change in
                    guard let self, let old = change.oldValue?.y, let new = change.newValue?.y else { return }
                    let diff = new - old
                    if diff > 10 {
                        Task { @MainActor in
                            self.onScrollDirectionChange(true)
                        }
                    } else if diff < -10 {
                        Task { @MainActor in
                            self.onScrollDirectionChange(false)
                        }
                    }
                }
            }
        }

        private func findScrollView(in view: UIView) -> UIScrollView? {
            if let sv = view as? UIScrollView { return sv }
            for sub in view.subviews {
                if let found = findScrollView(in: sub) { return found }
            }
            return nil
        }

        @objc func handleTap() {
            onTap()
        }

        func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool {
            true
        }

        deinit {
            if let observer {
                NotificationCenter.default.removeObserver(observer)
            }
            offsetObserver?.invalidate()
        }
    }
}

// MARK: - Rich Document / Notes Reader

struct NativeDocumentViewer: View {
    let session: ViewerSession
    let viewerManager: ViewerManager
    @Binding var isChromeVisible: Bool

    var body: some View {
        let rawText = session.resource.bodyNotes.isEmpty
            ? session.resource.summary
            : session.resource.bodyNotes

        if session.resource.simulateUnsupportedFormat || rawText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            ViewerFallbackView(
                icon: "doc.questionmark.fill",
                title: "Document Preview Unavailable",
                message: "This document format cannot be rendered offline. You can open the original resource link in the system browser.",
                externalURLString: session.resource.urlString
            )
        } else {
            ZStack(alignment: .bottom) {
                RichDocumentTextView(
                    title: session.resource.title,
                    subtitle: session.resource.subtitle,
                    markdownBody: rawText,
                    initialOffsetY: session.state.documentScrollOffset,
                    onScrollOffsetChange: { newY in
                        viewerManager.updateState(for: session.id) { state in
                            state.documentScrollOffset = newY
                        }
                    },
                    onScrollDirectionChange: { isScrollingDown in
                        withAnimation(.easeInOut(duration: 0.22)) {
                            isChromeVisible = !isScrollingDown
                        }
                    },
                    onTap: {
                        withAnimation(.easeInOut(duration: 0.22)) {
                            isChromeVisible.toggle()
                        }
                    }
                )
                .ignoresSafeArea(edges: .bottom)

                if isChromeVisible {
                    NikuGlassContainer {
                        HStack(spacing: 10) {
                            Label("Document Reader", systemImage: "doc.text")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.primary)

                            if session.state.documentScrollOffset > 10 {
                                Text("•")
                                    .font(.caption2)
                                    .foregroundStyle(.tertiary)
                                Text("Position saved")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .nikuGlassCapsule(interactive: true)
                    }
                    .padding(.bottom, 12)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }
        }
    }
}

private struct RichDocumentTextView: UIViewRepresentable {
    let title: String
    let subtitle: String
    let markdownBody: String
    let initialOffsetY: Double
    let onScrollOffsetChange: @MainActor (Double) -> Void
    let onScrollDirectionChange: @MainActor (Bool) -> Void
    let onTap: @MainActor () -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(
            initialOffsetY: initialOffsetY,
            onScrollOffsetChange: onScrollOffsetChange,
            onScrollDirectionChange: onScrollDirectionChange,
            onTap: onTap
        )
    }

    func makeUIView(context: Context) -> UITextView {
        let textView = UITextView()
        textView.isEditable = false
        textView.isSelectable = true
        textView.backgroundColor = .systemBackground
        textView.contentInsetAdjustmentBehavior = .always
        textView.textContainerInset = UIEdgeInsets(top: 76, left: 18, bottom: 84, right: 18)
        textView.attributedText = buildAttributedContent()
        textView.delegate = context.coordinator

        let tap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleTap))
        tap.cancelsTouchesInView = false
        tap.delegate = context.coordinator
        textView.addGestureRecognizer(tap)

        let targetY = max(0, initialOffsetY)
        if targetY > 0 {
            DispatchQueue.main.async {
                textView.setContentOffset(CGPoint(x: 0, y: targetY), animated: false)
                context.coordinator.didApplyInitialOffset = true
            }
        } else {
            context.coordinator.didApplyInitialOffset = true
        }

        return textView
    }

    func updateUIView(_ uiView: UITextView, context: Context) {
        context.coordinator.onScrollOffsetChange = onScrollOffsetChange
        context.coordinator.onScrollDirectionChange = onScrollDirectionChange
        context.coordinator.onTap = onTap
    }

    private func buildAttributedContent() -> NSAttributedString {
        let result = NSMutableAttributedString()

        let titleFont = UIFont.preferredFont(forTextStyle: .title2)
        let boldTitle = UIFont.systemFont(ofSize: titleFont.pointSize, weight: .bold)
        result.append(NSAttributedString(string: "\(title)\n", attributes: [
            .font: boldTitle,
            .foregroundColor: UIColor.label
        ]))

        result.append(NSAttributedString(string: "\(subtitle)\n\n", attributes: [
            .font: UIFont.preferredFont(forTextStyle: .subheadline),
            .foregroundColor: UIColor.secondaryLabel
        ]))

        let lines = markdownBody.components(separatedBy: .newlines)
        let bodyFont = UIFont.preferredFont(forTextStyle: .body)
        let headingFont = UIFont.systemFont(ofSize: bodyFont.pointSize + 2, weight: .semibold)
        let majorHeadingFont = UIFont.systemFont(ofSize: bodyFont.pointSize + 4, weight: .bold)

        for line in lines {
            let trimmed = line.trimmingCharacters(in: .whitespaces)
            if trimmed.hasPrefix("## ") {
                let heading = String(trimmed.dropFirst(3))
                result.append(NSAttributedString(string: "\n\(heading)\n", attributes: [
                    .font: headingFont,
                    .foregroundColor: UIColor.label
                ]))
            } else if trimmed.hasPrefix("# ") {
                let heading = String(trimmed.dropFirst(2))
                result.append(NSAttributedString(string: "\n\(heading)\n", attributes: [
                    .font: majorHeadingFont,
                    .foregroundColor: UIColor.label
                ]))
            } else {
                let paragraphStyle = NSMutableParagraphStyle()
                paragraphStyle.lineSpacing = 4
                paragraphStyle.paragraphSpacing = 6

                if let parsed = try? AttributedString(markdown: trimmed) {
                    let mutable = NSMutableAttributedString(parsed)
                    let fullRange = NSRange(location: 0, length: mutable.length)
                    mutable.addAttribute(.foregroundColor, value: UIColor.label, range: fullRange)
                    mutable.addAttribute(.paragraphStyle, value: paragraphStyle, range: fullRange)
                    mutable.enumerateAttribute(.font, in: fullRange) { value, range, _ in
                        if value == nil {
                            mutable.addAttribute(.font, value: bodyFont, range: range)
                        }
                    }
                    result.append(mutable)
                    result.append(NSAttributedString(string: "\n"))
                } else {
                    result.append(NSAttributedString(string: "\(trimmed)\n", attributes: [
                        .font: bodyFont,
                        .foregroundColor: UIColor.label,
                        .paragraphStyle: paragraphStyle
                    ]))
                }
            }
        }
        return result
    }

    @MainActor
    final class Coordinator: NSObject, UITextViewDelegate, UIGestureRecognizerDelegate {
        var didApplyInitialOffset = false
        let initialOffsetY: Double
        var onScrollOffsetChange: @MainActor (Double) -> Void
        var onScrollDirectionChange: @MainActor (Bool) -> Void
        var onTap: @MainActor () -> Void
        private var lastOffsetY: CGFloat = 0

        init(
            initialOffsetY: Double,
            onScrollOffsetChange: @MainActor @escaping (Double) -> Void,
            onScrollDirectionChange: @MainActor @escaping (Bool) -> Void,
            onTap: @MainActor @escaping () -> Void
        ) {
            self.initialOffsetY = initialOffsetY
            self.onScrollOffsetChange = onScrollOffsetChange
            self.onScrollDirectionChange = onScrollDirectionChange
            self.onTap = onTap
        }

        func scrollViewDidScroll(_ scrollView: UIScrollView) {
            guard didApplyInitialOffset else { return }
            let currentY = scrollView.contentOffset.y
            let y = max(0, Double(currentY))
            onScrollOffsetChange(y)

            let diff = currentY - lastOffsetY
            if diff > 12 && currentY > 24 {
                onScrollDirectionChange(true)
                lastOffsetY = currentY
            } else if diff < -12 {
                onScrollDirectionChange(false)
                lastOffsetY = currentY
            }
        }

        @objc func handleTap() {
            onTap()
        }

        func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool {
            true
        }
    }
}

// MARK: - YouTube Helper & Player

struct YouTubeEmbeddedPlayerView: View {
    let videoId: String
    let title: String
    let externalURLString: String

    var body: some View {
        VStack(spacing: 0) {
            YouTubeWebViewRepresentable(videoId: videoId)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color.black)

            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .center, spacing: 8) {
                    Image(systemName: "play.rectangle.fill")
                        .foregroundStyle(Color.red)
                    Text(title)
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(1)
                    Spacer()
                    if let url = URL(string: externalURLString) {
                        Button {
                            if let appURL = URL(string: "youtube://watch?v=\(videoId)"), UIApplication.shared.canOpenURL(appURL) {
                                UIApplication.shared.open(appURL)
                            } else {
                                UIApplication.shared.open(url)
                            }
                        } label: {
                            HStack(spacing: 4) {
                                Image(systemName: "arrow.up.right.video.fill")
                                Text("Open in YouTube / Safari")
                            }
                            .font(.caption.weight(.medium))
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5)
                            .background(Color.secondary.opacity(0.14))
                            .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }

                Text("Official YouTube IFrame Player (embed/\(videoId)?enablejsapi=1&origin=https://localhost) • If playback is restricted by the content owner, tap 'Open in YouTube / Safari'.")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .padding(14)
            .background(Color(.secondarySystemGroupedBackground))
        }
    }
}

private struct YouTubeWebViewRepresentable: UIViewRepresentable {
    let videoId: String

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.backgroundColor = .black
        webView.isOpaque = false
        webView.scrollView.isScrollEnabled = false

        let embedURLString = "https://www.youtube.com/embed/\(videoId)?enablejsapi=1&playsinline=1&rel=0&origin=https://localhost"
        let html = """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
                body, html { margin: 0; padding: 0; width: 100%; height: 100%; background-color: #000; overflow: hidden; }
                iframe { border: 0; width: 100%; height: 100%; }
            </style>
        </head>
        <body>
            <iframe id="player" type="text/html" width="100%" height="100%"
                src="\(embedURLString)"
                frameborder="0"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
                allowfullscreen>
            </iframe>
        </body>
        </html>
        """
        webView.loadHTMLString(html, baseURL: URL(string: "https://localhost"))
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}
}

// MARK: - AVKit Video Viewer

struct NativeVideoViewer: View {
    let session: ViewerSession
    let viewerManager: ViewerManager
    let store: NikuStore

    @State private var player: AVPlayer?
    @State private var loadError: String?
    @State private var isLoading = true
    @State private var isPlaying = true
    @State private var currentSeconds: Double = 0
    @State private var totalDurationSeconds: Double = 0
    @State private var timeObserverToken: Any?

    var body: some View {
        Group {
            if session.resource.simulateUnsupportedFormat {
                ViewerFallbackView(
                    icon: "film.stack",
                    title: "Video Playback Unavailable",
                    message: "Simulated unsupported or offline video stream. Open externally or retry once network access is restored.",
                    externalURLString: session.resource.urlString
                )
            } else if let youtubeId = YouTubeVideoHelper.extractId(from: session.resource.urlString) {
                YouTubeEmbeddedPlayerView(
                    videoId: youtubeId,
                    title: session.resource.title,
                    externalURLString: session.resource.urlString
                )
            } else if let loadError {
                ViewerFallbackView(
                    icon: "exclamationmark.triangle",
                    title: "Video Could Not Be Loaded",
                    message: loadError,
                    externalURLString: session.resource.urlString
                )
            } else if let player {
                VStack(spacing: 0) {
                    VideoPlayer(player: player)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .background(Color.black)

                    // Modern playback control bar (play/pause, seek scrubber, duration, fullscreen)
                    videoControlsBar(player: player)

                    VStack(alignment: .leading, spacing: 6) {
                        Text(session.resource.title)
                            .font(.subheadline.weight(.semibold))
                        if !session.resource.summary.isEmpty {
                            Text(session.resource.summary)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Text("Playback position (\(session.state.videoPositionMs) ms) is preserved across minimize/restore. Audio pauses on minimize.")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(14)
                    .background(Color(.secondarySystemGroupedBackground))
                }
            } else {
                VStack(spacing: 12) {
                    ProgressView()
                    Text("Generating offline demo video clip…")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .task(id: session.id) {
            if YouTubeVideoHelper.extractId(from: session.resource.urlString) == nil {
                await preparePlayer()
            }
        }
        .onDisappear {
            if let player {
                let current = player.currentTime().seconds
                if current.isFinite && current >= 0 {
                    viewerManager.updateState(for: session.id) { state in
                        state.videoPlaybackSeconds = current
                    }
                }
                player.pause()
            }
            if let token = timeObserverToken, let player {
                player.removeTimeObserver(token)
                timeObserverToken = nil
            }
            viewerManager.releaseVideoIfInactive(sessionId: session.id)
        }
    }

    private func videoControlsBar(player: AVPlayer) -> some View {
        HStack(spacing: 12) {
            Button {
                if isPlaying {
                    player.pause()
                    isPlaying = false
                } else {
                    player.play()
                    isPlaying = true
                }
            } label: {
                Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                    .font(.title3)
                    .foregroundStyle(Color.primary)
                    .frame(width: 32, height: 32)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(isPlaying ? "Pause video" : "Play video")

            Text(formatTime(currentSeconds))
                .font(.caption.monospacedDigit())
                .foregroundStyle(.secondary)

            Slider(
                value: Binding(
                    get: { currentSeconds },
                    set: { newSecs in
                        currentSeconds = newSecs
                        let target = CMTime(seconds: newSecs, preferredTimescale: 600)
                        player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
                        viewerManager.updateState(for: session.id) { state in
                            state.videoPlaybackSeconds = newSecs
                        }
                    }
                ),
                in: 0...max(1, totalDurationSeconds > 0 ? totalDurationSeconds : 120)
            )

            Text(formatTime(totalDurationSeconds > 0 ? totalDurationSeconds : 120))
                .font(.caption.monospacedDigit())
                .foregroundStyle(.secondary)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(Color(.tertiarySystemGroupedBackground))
    }

    private func formatTime(_ seconds: Double) -> String {
        guard seconds.isFinite && seconds >= 0 else { return "0:00" }
        let total = Int(seconds)
        let mins = total / 60
        let secs = total % 60
        return String(format: "%d:%02d", mins, secs)
    }

    @MainActor
    private func preparePlayer() async {
        isLoading = true
        loadError = nil
        do {
            let url: URL
            let rawURL = session.resource.urlString
            if let parsedURL = URL(string: rawURL),
               (parsedURL.scheme == "http" || parsedURL.scheme == "https" || parsedURL.isFileURL),
               !rawURL.contains("example.edu") {
                url = parsedURL
            } else {
                url = try await DemoMediaCacheService.demoVideoURL(
                    for: session.resource,
                    cacheDirectory: viewerManager.cacheDirectoryURL
                )
                store.refreshDiskCacheSize()
            }
            // A suspended media preparation can finish after the viewer was
            // minimized or replaced. Never revive a hidden decoder.
            guard !Task.isCancelled, viewerManager.stack.activeSessionId == session.id else {
                isLoading = false
                return
            }
            let acquiredPlayer = viewerManager.retainedVideoPlayer(for: session.id, url: url)

            // Check if player item failed
            if let item = acquiredPlayer.currentItem, item.status == .failed {
                self.loadError = item.error?.localizedDescription ?? "Video stream playback failed"
                self.isLoading = false
                return
            }

            let savedSeconds = session.state.videoPlaybackSeconds
            if savedSeconds > 0.2 {
                let targetTime = CMTime(seconds: savedSeconds, preferredTimescale: 600)
                await acquiredPlayer.seek(to: targetTime, toleranceBefore: .zero, toleranceAfter: .zero)
                self.currentSeconds = savedSeconds
            }

            // Duration and time observer
            if let item = acquiredPlayer.currentItem {
                let dur = try? await item.asset.load(.duration)
                if let dur, dur.seconds.isFinite && dur.seconds > 0 {
                    self.totalDurationSeconds = dur.seconds
                }
            }

            let interval = CMTime(seconds: 0.5, preferredTimescale: 600)
            self.timeObserverToken = acquiredPlayer.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak acquiredPlayer] time in
                Task { @MainActor in
                    let secs = time.seconds
                    if secs.isFinite && secs >= 0 {
                        self.currentSeconds = secs
                        if let dur = acquiredPlayer?.currentItem?.duration.seconds, dur.isFinite && dur > 0 {
                            self.totalDurationSeconds = dur
                        }
                    }
                }
            }

            guard !Task.isCancelled, viewerManager.stack.activeSessionId == session.id else {
                if let token = self.timeObserverToken {
                    acquiredPlayer.removeTimeObserver(token)
                    self.timeObserverToken = nil
                }
                viewerManager.releaseVideoIfInactive(sessionId: session.id)
                isLoading = false
                return
            }
            self.player = acquiredPlayer
            self.isLoading = false
            acquiredPlayer.play()
            self.isPlaying = true
        } catch {
            self.loadError = error.localizedDescription
            self.isLoading = false
        }
    }
}

// MARK: - WKWebView Retained Pool Viewer + LockDown Browser Block Screen

struct NativeWebViewer: View {
    let session: ViewerSession
    let viewerManager: ViewerManager
    @Binding var isChromeVisible: Bool

    @State private var webSnapshotState = WebNavigationSnapshot()

    var body: some View {
        if session.resource.requiresLockDownBrowser {
            LockDownBrowserRestrictedView(resource: session.resource)
                .padding(.top, 56)
        } else {
            ZStack(alignment: .bottom) {
                VStack(spacing: 0) {
                    if webSnapshotState.isLoading {
                        ProgressView(value: webSnapshotState.estimatedProgress)
                            .progressViewStyle(.linear)
                            .padding(.top, isChromeVisible ? 56 : 0)
                    }

                    if let errorDescription = webSnapshotState.offlineErrorMessage {
                        ViewerFallbackView(
                            icon: "wifi.slash",
                            title: "Page Unavailable Offline",
                            message: "\(errorDescription)\n\nYou can load a local Brightspace offline preview or open the link in the system browser.",
                            externalURLString: session.resource.urlString,
                            secondaryButtonTitle: "Load Offline Preview",
                            onSecondaryAction: {
                                viewerManager.loadOfflineFallbackHTML(for: session)
                                webSnapshotState.offlineErrorMessage = nil
                            }
                        )
                    } else {
                        RetainedWKWebViewRepresentable(
                            session: session,
                            viewerManager: viewerManager,
                            navigationSnapshot: $webSnapshotState,
                            onScrollDirectionChange: { isScrollingDown in
                                withAnimation(.easeInOut(duration: 0.22)) {
                                    isChromeVisible = !isScrollingDown
                                }
                            }
                        )
                        .ignoresSafeArea(edges: .bottom)
                    }
                }

                if isChromeVisible || session.state.hasActiveQuizOrForm {
                    floatingBottomToolbar
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }
        }
    }

    private var floatingBottomToolbar: some View {
        NikuGlassContainer(spacing: 8) {
            HStack(spacing: 10) {
                webNavButtons

                if session.state.hasActiveQuizOrForm {
                    Label("Form Active", systemImage: "exclamationmark.circle.fill")
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(CourseColorToken.amber.textColor)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(CourseColorToken.amber.softBackgroundColor, in: Capsule())
                }

                if let externalURL = systemBrowserURL(for: session) {
                    Button {
                        UIApplication.shared.open(externalURL)
                    } label: {
                        Image(systemName: "safari")
                            .font(.subheadline.weight(.medium))
                            .frame(width: 36, height: 36)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel("Open in Safari")
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 4)
            .nikuGlassCapsule(interactive: true)
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 12)
    }

    @ViewBuilder
    private var webNavButtons: some View {
        HStack(spacing: 2) {
            Button {
                viewerManager.webView(for: session.id)?.goBack()
            } label: {
                Image(systemName: "chevron.backward")
                    .frame(width: 36, height: 36)
                    .contentShape(Rectangle())
            }
            .disabled(!webSnapshotState.canGoBack)
            .accessibilityLabel("Back")

            Button {
                viewerManager.webView(for: session.id)?.goForward()
            } label: {
                Image(systemName: "chevron.forward")
                    .frame(width: 36, height: 36)
                    .contentShape(Rectangle())
            }
            .disabled(!webSnapshotState.canGoForward)
            .accessibilityLabel("Forward")

            Button {
                viewerManager.reloadWebView(for: session)
                webSnapshotState.offlineErrorMessage = nil
            } label: {
                Image(systemName: "arrow.clockwise")
                    .frame(width: 36, height: 36)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Reload")
        }
    }

    private func systemBrowserURL(for session: ViewerSession) -> URL? {
        let raw = session.state.webCurrentURLString ?? session.resource.urlString
        guard let url = URL(string: raw),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else {
            return nil
        }
        return url
    }
}

struct WebNavigationSnapshot: Equatable {
    var isLoading: Bool = false
    var estimatedProgress: Double = 0
    var canGoBack: Bool = false
    var canGoForward: Bool = false
    var offlineErrorMessage: String?
}

private struct RetainedWKWebViewRepresentable: UIViewRepresentable {
    let session: ViewerSession
    let viewerManager: ViewerManager
    @Binding var navigationSnapshot: WebNavigationSnapshot
    var onScrollDirectionChange: (@MainActor (Bool) -> Void)? = nil

    func makeUIView(context: Context) -> WKWebView {
        let webView = viewerManager.acquireWebView(for: session) { updatedSnapshot in
            navigationSnapshot = updatedSnapshot
        }
        let bottomInset: CGFloat = session.resource.requiresLockDownBrowser ? 24 : 76
        webView.scrollView.contentInset = UIEdgeInsets(top: 64, left: 0, bottom: bottomInset, right: 0)
        webView.scrollView.verticalScrollIndicatorInsets = UIEdgeInsets(top: 64, left: 0, bottom: bottomInset, right: 0)
        viewerManager.bindNavigationSnapshotCallback(
            for: session.id,
            onSnapshotChange: { updatedSnapshot in
                navigationSnapshot = updatedSnapshot
            },
            onScrollDirectionChange: onScrollDirectionChange
        )
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        let bottomInset: CGFloat = session.resource.requiresLockDownBrowser ? 24 : 76
        let targetInset = UIEdgeInsets(top: 64, left: 0, bottom: bottomInset, right: 0)
        if uiView.scrollView.contentInset != targetInset {
            uiView.scrollView.contentInset = targetInset
            uiView.scrollView.verticalScrollIndicatorInsets = targetInset
        }
        viewerManager.bindNavigationSnapshotCallback(
            for: session.id,
            onSnapshotChange: { updatedSnapshot in
                navigationSnapshot = updatedSnapshot
            },
            onScrollDirectionChange: onScrollDirectionChange
        )
    }
}

private struct LockDownBrowserRestrictedView: View {
    let resource: ViewerResource

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack(spacing: 12) {
                    Image(systemName: "lock.shield.fill")
                        .font(.largeTitle)
                        .foregroundStyle(CourseColorToken.rose.color)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Respondus LockDown Browser Required")
                            .font(.headline)
                        Text(resource.title)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }

                Text("Proctored UCM assessments configured with Respondus LockDown Browser cannot be launched inside Niku's in-app WebView, cannot be minimized to the floating bar, and do not bypass exam security controls.")
                    .font(.body)

                VStack(alignment: .leading, spacing: 8) {
                    Text("What you can do:")
                        .font(.subheadline.weight(.semibold))
                    Label("Open Brightspace on your managed Windows/macOS computer or iPad with Respondus LockDown Browser installed.", systemImage: "desktopcomputer")
                    Label("Review your syllabus, formula sheet, and checklist items here beforehand.", systemImage: "checklist")
                }
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .padding()
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color(.secondarySystemGroupedBackground))
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))

                Text("Demo Mode Notice: Brightspace LMS proctoring APIs are not connected.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .padding(20)
        }
    }
}

private struct ViewerFallbackView: View {
    let icon: String
    let title: String
    let message: String
    let externalURLString: String
    var secondaryButtonTitle: String? = nil
    var onSecondaryAction: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 14) {
            Image(systemName: icon)
                .font(.system(size: 42))
                .foregroundStyle(.secondary)
            Text(title)
                .font(.headline)
                .multilineTextAlignment(.center)
            Text(message)
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 24)

            if let secondaryButtonTitle, let onSecondaryAction {
                Button(secondaryButtonTitle) {
                    onSecondaryAction()
                }
                .buttonStyle(.borderedProminent)
            }

            if let url = URL(string: externalURLString),
               let scheme = url.scheme?.lowercased(),
               scheme == "http" || scheme == "https" {
                Button("Open in System Browser") {
                    UIApplication.shared.open(url)
                }
                .buttonStyle(.bordered)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .padding()
    }
}
#endif
