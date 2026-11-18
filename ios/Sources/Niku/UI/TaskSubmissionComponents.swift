#if canImport(SwiftUI)
import SwiftUI

#if canImport(SafariServices) && os(iOS)
import SafariServices

public struct SafariView: UIViewControllerRepresentable {
    public let url: URL

    public init(url: URL) {
        self.url = url
    }

    public func makeUIViewController(context: Context) -> SFSafariViewController {
        let config = SFSafariViewController.Configuration()
        config.entersReaderIfAvailable = false
        let vc = SFSafariViewController(url: url, configuration: config)
        vc.dismissButtonStyle = .done
        return vc
    }

    public func updateUIViewController(_ uiViewController: SFSafariViewController, context: Context) {}
}
#endif

#if canImport(UIKit) && os(iOS)
import UIKit
import AVFoundation

public struct CameraCaptureView: UIViewControllerRepresentable {
    @Binding public var isPresented: Bool
    public let onImageCaptured: (UIImage) -> Void

    public init(isPresented: Binding<Bool>, onImageCaptured: @escaping (UIImage) -> Void) {
        self._isPresented = isPresented
        self.onImageCaptured = onImageCaptured
    }

    public func makeCoordinator() -> Coordinator {
        Coordinator(isPresented: $isPresented, onImageCaptured: onImageCaptured)
    }

    public func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.delegate = context.coordinator
        if UIImagePickerController.isSourceTypeAvailable(.camera) {
            picker.sourceType = .camera
        } else {
            picker.sourceType = .photoLibrary
        }
        return picker
    }

    public func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    public final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        @Binding var isPresented: Bool
        let onImageCaptured: (UIImage) -> Void

        init(isPresented: Binding<Bool>, onImageCaptured: @escaping (UIImage) -> Void) {
            self._isPresented = isPresented
            self.onImageCaptured = onImageCaptured
        }

        public func imagePickerController(
            _ picker: UIImagePickerController,
            didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
        ) {
            if let image = info[.originalImage] as? UIImage {
                let normalized = image.normalizedOrientation()
                onImageCaptured(normalized)
            }
            isPresented = false
        }

        public func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            isPresented = false
        }
    }
}

#if canImport(UIKit)
public extension UIImage {
    func normalizedOrientation(maxDimension: CGFloat = 2048) -> UIImage {
        if imageOrientation == .up && size.width <= maxDimension && size.height <= maxDimension {
            return self
        }
        var newSize = size
        let maxSide = max(size.width, size.height)
        if maxSide > maxDimension {
            let scale = maxDimension / maxSide
            newSize = CGSize(width: size.width * scale, height: size.height * scale)
        }
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        let renderer = UIGraphicsImageRenderer(size: newSize, format: format)
        return renderer.image { _ in
            self.draw(in: CGRect(origin: .zero, size: newSize))
        }
    }
}
#endif
#endif

// MARK: - QuickLook & Share Sheet

#if canImport(QuickLook) && os(iOS)
import QuickLook

public struct QuickLookPreviewView: UIViewControllerRepresentable {
    public let url: URL

    public init(url: URL) {
        self.url = url
    }

    public func makeCoordinator() -> Coordinator {
        Coordinator(url: url)
    }

    public func makeUIViewController(context: Context) -> UINavigationController {
        let preview = QLPreviewController()
        preview.dataSource = context.coordinator
        let nav = UINavigationController(rootViewController: preview)
        return nav
    }

    public func updateUIViewController(_ uiViewController: UINavigationController, context: Context) {}

    public final class Coordinator: NSObject, QLPreviewControllerDataSource {
        let url: URL

        init(url: URL) {
            self.url = url
        }

        public func numberOfPreviewItems(in controller: QLPreviewController) -> Int {
            1
        }

        public func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
            url as NSURL
        }
    }
}
#endif

#if canImport(UIKit) && os(iOS)
import UIKit
import PDFKit

public struct ActivityShareSheetView: UIViewControllerRepresentable {
    public let items: [Any]

    public init(items: [Any]) {
        self.items = items
    }

    public func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    public func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

// MARK: - Submission File High-Fidelity Preview Sheet

public struct SubmissionFilePreviewSheet: View {
    public let file: SelectedSubmissionFile

    @Environment(\.dismiss) private var dismiss
    @State private var showingShareSheet = false
    @State private var shareItems: [Any] = []

    public init(file: SelectedSubmissionFile) {
        self.file = file
    }

    public var body: some View {
        NavigationStack {
            contentView
                .navigationTitle(file.name)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .topBarLeading) {
                        Button("Done") {
                            dismiss()
                        }
                    }
                    ToolbarItem(placement: .topBarTrailing) {
                        Button {
                            prepareShare()
                        } label: {
                            Image(systemName: "square.and.arrow.up")
                        }
                    }
                }
                .sheet(isPresented: $showingShareSheet) {
                    ActivityShareSheetView(items: shareItems)
                }
        }
    }

    @ViewBuilder
    private var contentView: some View {
        let lowerName = file.name.lowercased()
        let isImage = ["png", "jpg", "jpeg", "heic", "webp", "gif"].contains((file.name as NSString).pathExtension.lowercased()) || file.mimeType.lowercased().hasPrefix("image/")
        let isPDF = lowerName.hasSuffix(".pdf") || file.mimeType.lowercased().contains("pdf")

        if isImage, let image = resolveImage() {
            // High-fidelity image viewer with correct aspect ratio and orientation
            ZStack(alignment: .bottom) {
                Color.black.ignoresSafeArea()

                ScrollView([.horizontal, .vertical]) {
                    Image(uiImage: image)
                        .resizable()
                        .aspectRatio(contentMode: .fit)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }

                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(file.name)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(.white)
                            .lineLimit(1)
                        Text("\(file.formattedSize) • \(Int(image.size.width))×\(Int(image.size.height)) px")
                            .font(.caption2)
                            .foregroundStyle(.white.opacity(0.8))
                    }
                    Spacer()
                    Button("Share") {
                        prepareShare()
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(Color.white.opacity(0.2))
                    .clipShape(Capsule())
                }
                .padding(12)
                .background(.ultraThinMaterial)
            }
        } else if isPDF, let pdfURL = resolveURL() {
            // PDFKit continuous viewer
            VStack(spacing: 0) {
                PDFKitRepresentableView(url: pdfURL)

                HStack(spacing: 8) {
                    Image(systemName: "doc.richtext.fill")
                        .foregroundStyle(Color.accentColor)
                    Text(file.name)
                        .font(.caption.weight(.medium))
                        .lineLimit(1)
                    Spacer()
                    Text(file.formattedSize)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(Color(.secondarySystemGroupedBackground))
            }
        } else if let docURL = resolveURL() {
            // Documents/other files: Quick Look preview or file details with Open in...
            #if canImport(QuickLook)
            QuickLookPreviewView(url: docURL)
            #else
            fallbackFileDetailsView(docURL: docURL)
            #endif
        } else {
            // Unsupported files: show filename, size, and clear action. Never blank or fake.
            unsupportedFallbackView
        }
    }

    private var unsupportedFallbackView: some View {
        VStack(spacing: 16) {
            Image(systemName: "doc.questionmark.fill")
                .font(.system(size: 52))
                .foregroundStyle(.secondary)

            VStack(spacing: 4) {
                Text(file.name)
                    .font(.headline)
                    .multilineTextAlignment(.center)
                Text("Size: \(file.formattedSize) • Type: \(file.mimeType)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            Text("This file format cannot be rendered in the inline viewer. It is preserved and ready for submission to Brightspace.")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 24)

            Button {
                prepareShare()
            } label: {
                Label("Open in External App", systemImage: "arrow.up.right.square")
                    .font(.subheadline.weight(.semibold))
            }
            .buttonStyle(.borderedProminent)
            .padding(.top, 8)
        }
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private func resolveImage() -> UIImage? {
        if let data = file.data, let img = UIImage(data: data) {
            return img
        }
        if let url = file.localFileURL {
            let hasAccess = url.startAccessingSecurityScopedResource()
            defer { if hasAccess { url.stopAccessingSecurityScopedResource() } }
            if let data = try? Data(contentsOf: url), let img = UIImage(data: data) {
                return img
            }
        }
        return nil
    }

    private func resolveURL() -> URL? {
        if let url = file.localFileURL {
            return url
        }
        if let data = file.data {
            let tmpURL = FileManager.default.temporaryDirectory.appendingPathComponent(file.name)
            try? data.write(to: tmpURL)
            return tmpURL
        }
        return nil
    }

    private func prepareShare() {
        if let image = resolveImage() {
            shareItems = [image]
            showingShareSheet = true
        } else if let url = resolveURL() {
            shareItems = [url]
            showingShareSheet = true
        } else if let data = file.data {
            shareItems = [data]
            showingShareSheet = true
        }
    }
}
#endif

#endif
