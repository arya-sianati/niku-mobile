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
                onImageCaptured(image)
            }
            isPresented = false
        }

        public func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            isPresented = false
        }
    }
}
#endif

#endif
