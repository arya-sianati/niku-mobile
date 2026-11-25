#if canImport(PDFKit) && os(iOS)
import Foundation
import PDFKit

/// Platform adapter extracting page text from cached local PDFs using PDFKit.
/// Detects encrypted and image-only (zero-extractable-text) PDFs honestly.
public enum PdfTextExtractor {

    /// Extracts text per page from a PDF on disk and registers it in `pdfIndex`.
    public static func extractAndIndex(
        contentItemId: String,
        courseId: String?,
        fileURL: URL,
        into pdfIndex: PdfTextIndex
    ) {
        guard let meta = PdfTextIndex.fileMetadata(at: fileURL) else {
            pdfIndex.removeEntry(contentItemId: contentItemId)
            return
        }

        // Skip extraction if index entry is already current on disk
        if pdfIndex.isUpToDate(contentItemId: contentItemId, fileURL: fileURL) {
            return
        }

        guard let document = PDFDocument(url: fileURL) else {
            pdfIndex.removeEntry(contentItemId: contentItemId)
            return
        }

        if document.isEncrypted && document.isLocked {
            pdfIndex.addEntry(
                contentItemId: contentItemId,
                courseId: courseId,
                pageTexts: [],
                fileURL: fileURL,
                fileSize: meta.fileSize,
                modifiedTimestamp: meta.modifiedTimestamp,
                status: .encrypted
            )
            return
        }

        var pageTexts: [String] = []
        pageTexts.reserveCapacity(document.pageCount)
        var hasText = false

        for pageIndex in 0..<document.pageCount {
            let text = document.page(at: pageIndex)?.string ?? ""
            if !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                hasText = true
            }
            pageTexts.append(text)
        }

        pdfIndex.addEntry(
            contentItemId: contentItemId,
            courseId: courseId,
            pageTexts: pageTexts,
            fileURL: fileURL,
            fileSize: meta.fileSize,
            modifiedTimestamp: meta.modifiedTimestamp,
            status: hasText ? .indexed : .noExtractableText
        )
    }
}
#endif
