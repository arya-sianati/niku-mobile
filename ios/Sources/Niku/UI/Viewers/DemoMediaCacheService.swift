#if os(iOS)
import Foundation
import UIKit
import AVFoundation
import CoreGraphics
import CoreMedia
import CoreVideo

public enum DemoMediaCacheService {
    private static func sanitizedFilename(_ raw: String) -> String {
        let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-_"))
        return raw.unicodeScalars.map { allowed.contains($0) ? Character($0) : "_" }.map(String.init).joined()
    }

    /// Generates a genuine multi-page UCM demo PDF into `cacheDirectory/NikuViewerCache` if not already cached.
    public static func demoPDFURL(
        for resource: ViewerResource,
        cacheDirectory: URL = DiskCacheManager.defaultViewerCacheDirectoryURL()
    ) throws -> URL {
        DiskCacheManager.ensureDirectoryExists(at: cacheDirectory)
        let filename = "\(sanitizedFilename(resource.id))-v2.pdf"
        let fileURL = cacheDirectory.appendingPathComponent(filename)

        if FileManager.default.fileExists(atPath: fileURL.path) {
            return fileURL
        }

        let pageBounds = CGRect(x: 0, y: 0, width: 612, height: 792) // US Letter
        let renderer = UIGraphicsPDFRenderer(bounds: pageBounds)

        let notes = resource.bodyNotes.isEmpty
            ? "Sample lecture slides and course notes curated for University of Central Missouri (UCM) Demo Mode."
            : resource.bodyNotes
        let paragraphs = notes.components(separatedBy: "\n\n").filter { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

        let totalPages = max(3, min(4, 2 + (paragraphs.count / 3)))
        let data = renderer.pdfData { context in
            let margin: CGFloat = 48
            let contentWidth = pageBounds.width - (margin * 2)

            // PDF pages use an explicit white paper canvas regardless of device Light/Dark mode.
            let darkInk = UIColor(red: 0.08, green: 0.10, blue: 0.14, alpha: 1.0)
            let secondaryInk = UIColor(red: 0.34, green: 0.38, blue: 0.45, alpha: 1.0)
            let bodyInk = UIColor(red: 0.20, green: 0.23, blue: 0.28, alpha: 1.0)
            let footerInk = UIColor(red: 0.42, green: 0.46, blue: 0.52, alpha: 1.0)

            let titleAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 22, weight: .bold),
                .foregroundColor: darkInk
            ]
            let headerAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 11, weight: .semibold),
                .foregroundColor: UIColor(red: 0.145, green: 0.388, blue: 0.922, alpha: 1.0)
            ]
            let subtitleAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 13, weight: .medium),
                .foregroundColor: secondaryInk
            ]
            let sectionAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 16, weight: .bold),
                .foregroundColor: darkInk
            ]
            let bodyAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 12.5, weight: .regular),
                .foregroundColor: bodyInk
            ]
            let footerAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: 10, weight: .regular),
                .foregroundColor: footerInk
            ]

            for pageIndex in 0..<totalPages {
                context.beginPage()
                let cg = context.cgContext

                // Explicit white page background for crisp contrast in both Light and Dark modes
                cg.setFillColor(UIColor.white.cgColor)
                cg.fill(pageBounds)

                // Subtle top accent bar
                cg.setFillColor(UIColor(red: 0.145, green: 0.388, blue: 0.922, alpha: 1.0).cgColor)
                cg.fill(CGRect(x: 0, y: 0, width: pageBounds.width, height: 8))

                let instHeader = "UNIVERSITY OF CENTRAL MISSOURI • NIKU DEMO COURSE PDF"
                instHeader.draw(in: CGRect(x: margin, y: 30, width: contentWidth, height: 18), withAttributes: headerAttrs)

                var yOffset: CGFloat = 58
                if pageIndex == 0 {
                    resource.title.draw(in: CGRect(x: margin, y: yOffset, width: contentWidth, height: 64), withAttributes: titleAttrs)
                    yOffset += 68
                    resource.subtitle.draw(in: CGRect(x: margin, y: yOffset, width: contentWidth, height: 22), withAttributes: subtitleAttrs)
                    yOffset += 34

                    // Summary box
                    let summaryRect = CGRect(x: margin, y: yOffset, width: contentWidth, height: 92)
                    cg.setFillColor(UIColor(red: 0.95, green: 0.96, blue: 0.99, alpha: 1.0).cgColor)
                    cg.fill(summaryRect)
                    cg.setStrokeColor(UIColor(red: 0.80, green: 0.86, blue: 0.96, alpha: 1.0).cgColor)
                    cg.setLineWidth(1)
                    cg.stroke(summaryRect)

                    let summaryText = resource.summary.isEmpty
                        ? "Offline-generated Brightspace academic PDF preview for Niku Demo Mode."
                        : resource.summary
                    summaryText.draw(in: summaryRect.insetBy(dx: 14, dy: 12), withAttributes: bodyAttrs)
                    yOffset += 116

                    "1. Lecture Overview & Learning Objectives".draw(
                        in: CGRect(x: margin, y: yOffset, width: contentWidth, height: 24),
                        withAttributes: sectionAttrs
                    )
                    yOffset += 30
                    let overviewBody = """
                    • Architecture highlights and guided UCM course objectives for \(resource.title).
                    • Works cleanly offline inside the native PDFKit reader without network calls.
                    • Your current page position is preserved automatically when you minimize this viewer to the Telegram-style bar.
                    """
                    overviewBody.draw(in: CGRect(x: margin, y: yOffset, width: contentWidth, height: 140), withAttributes: bodyAttrs)
                } else if pageIndex == 1 {
                    "2. Detailed Course Notes & Examples".draw(
                        in: CGRect(x: margin, y: yOffset, width: contentWidth, height: 24),
                        withAttributes: sectionAttrs
                    )
                    yOffset += 34
                    let combinedNotes = paragraphs.isEmpty
                        ? notes
                        : paragraphs.prefix(4).joined(separator: "\n\n")
                    combinedNotes.draw(in: CGRect(x: margin, y: yOffset, width: contentWidth, height: 580), withAttributes: bodyAttrs)
                } else {
                    "3. Review Checklist & Practice Prompts (Part \(pageIndex))".draw(
                        in: CGRect(x: margin, y: yOffset, width: contentWidth, height: 24),
                        withAttributes: sectionAttrs
                    )
                    yOffset += 34
                    let practiceBody = """
                    Review Prompts for \(resource.title):

                    1. Trace how state flows cleanly between pure Foundation models and SwiftUI presentation containers.
                    2. Verify that local completion checkboxes remain distinct from Brightspace LMS submission records.
                    3. Explain how offline cached materials inside Caches/NikuViewerCache can be reclaimed via Settings -> Clear Cache.
                    4. Key Study Topics: \(resource.summary) — \(resource.bodyNotes)

                    Sample Reference Source: \(resource.urlString)
                    """
                    practiceBody.draw(in: CGRect(x: margin, y: yOffset, width: contentWidth, height: 500), withAttributes: bodyAttrs)
                }

                // Footer
                let footer = "Page \(pageIndex + 1) of \(totalPages) • UCM Brightspace Demo Mode (Sample Data)"
                footer.draw(in: CGRect(x: margin, y: pageBounds.height - 40, width: contentWidth, height: 16), withAttributes: footerAttrs)
            }
        }

        try data.write(to: fileURL, options: .atomic)
        return fileURL
    }

    /// Generates a small valid playable H.264 `.mp4` clip into `cacheDirectory/NikuViewerCache` if needed.
    public static func demoVideoURL(
        for resource: ViewerResource,
        cacheDirectory: URL = DiskCacheManager.defaultViewerCacheDirectoryURL()
    ) async throws -> URL {
        DiskCacheManager.ensureDirectoryExists(at: cacheDirectory)
        let filename = "\(sanitizedFilename(resource.id)).mp4"
        let fileURL = cacheDirectory.appendingPathComponent(filename)

        if FileManager.default.fileExists(atPath: fileURL.path) {
            return fileURL
        }

        try await generateSampleMP4(
            outputURL: fileURL,
            title: resource.title,
            subtitle: resource.subtitle
        )
        return fileURL
    }

    private static func generateSampleMP4(
        outputURL: URL,
        title: String,
        subtitle: String
    ) async throws {
        if FileManager.default.fileExists(atPath: outputURL.path) {
            try? FileManager.default.removeItem(at: outputURL)
        }

        let width = 640
        let height = 360
        let fps: Int32 = 15
        let durationSeconds = 4
        let totalFrames = Int(fps) * durationSeconds

        let writer = try AVAssetWriter(outputURL: outputURL, fileType: .mp4)
        let videoSettings: [String: Any] = [
            AVVideoCodecKey: AVVideoCodecType.h264,
            AVVideoWidthKey: width,
            AVVideoHeightKey: height
        ]
        let writerInput = AVAssetWriterInput(mediaType: .video, outputSettings: videoSettings)
        writerInput.expectsMediaDataInRealTime = false

        let pixelAttributes: [String: Any] = [
            kCVPixelBufferPixelFormatTypeKey as String: Int(kCVPixelFormatType_32ARGB),
            kCVPixelBufferWidthKey as String: width,
            kCVPixelBufferHeightKey as String: height
        ]
        let adaptor = AVAssetWriterInputPixelBufferAdaptor(
            assetWriterInput: writerInput,
            sourcePixelBufferAttributes: pixelAttributes
        )

        guard writer.canAdd(writerInput) else {
            throw NSError(domain: "NikuDemoMedia", code: 1, userInfo: [NSLocalizedDescriptionKey: "Cannot attach H.264 writer input."])
        }
        writer.add(writerInput)

        guard writer.startWriting() else {
            throw writer.error ?? NSError(domain: "NikuDemoMedia", code: 2, userInfo: [NSLocalizedDescriptionKey: "Failed starting video writer."])
        }
        writer.startSession(atSourceTime: .zero)

        for frameIndex in 0..<totalFrames {
            while !writerInput.isReadyForMoreMediaData {
                try await Task.sleep(for: .milliseconds(10))
            }

            guard let pool = adaptor.pixelBufferPool else {
                throw NSError(domain: "NikuDemoMedia", code: 3, userInfo: [NSLocalizedDescriptionKey: "Missing CVPixelBufferPool."])
            }
            var bufferOut: CVPixelBuffer?
            let status = CVPixelBufferPoolCreatePixelBuffer(kCFAllocatorDefault, pool, &bufferOut)
            guard status == kCVReturnSuccess, let pixelBuffer = bufferOut else {
                throw NSError(domain: "NikuDemoMedia", code: 4, userInfo: [NSLocalizedDescriptionKey: "Failed allocating frame buffer."])
            }

            drawDemoVideoFrame(
                into: pixelBuffer,
                width: width,
                height: height,
                frameIndex: frameIndex,
                totalFrames: totalFrames,
                fps: Int(fps),
                title: title,
                subtitle: subtitle
            )

            let presentationTime = CMTime(value: CMTimeValue(frameIndex), timescale: fps)
            if !adaptor.append(pixelBuffer, withPresentationTime: presentationTime) {
                throw writer.error ?? NSError(domain: "NikuDemoMedia", code: 5, userInfo: [NSLocalizedDescriptionKey: "Failed appending frame \(frameIndex)."])
            }
        }

        writerInput.markAsFinished()
        await writer.finishWriting()
        if let error = writer.error {
            throw error
        }
    }

    private static func drawDemoVideoFrame(
        into pixelBuffer: CVPixelBuffer,
        width: Int,
        height: Int,
        frameIndex: Int,
        totalFrames: Int,
        fps: Int,
        title: String,
        subtitle: String
    ) {
        CVPixelBufferLockBaseAddress(pixelBuffer, [])
        defer { CVPixelBufferUnlockBaseAddress(pixelBuffer, []) }

        guard let baseAddress = CVPixelBufferGetBaseAddress(pixelBuffer) else { return }
        let bytesPerRow = CVPixelBufferGetBytesPerRow(pixelBuffer)
        let colorSpace = CGColorSpaceCreateDeviceRGB()

        guard let context = CGContext(
            data: baseAddress,
            width: width,
            height: height,
            bitsPerComponent: 8,
            bytesPerRow: bytesPerRow,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.noneSkipFirst.rawValue
        ) else { return }

        // Flip to UIKit coordinates so NSString draws right-side up
        context.translateBy(x: 0, y: CGFloat(height))
        context.scaleBy(x: 1, y: -1)

        // Navy UCM classroom gradient background
        context.setFillColor(UIColor(red: 0.08, green: 0.13, blue: 0.24, alpha: 1.0).cgColor)
        context.fill(CGRect(x: 0, y: 0, width: width, height: height))

        // Cobalt header band
        context.setFillColor(UIColor(red: 0.145, green: 0.388, blue: 0.922, alpha: 1.0).cgColor)
        context.fill(CGRect(x: 0, y: 0, width: width, height: 10))

        UIGraphicsPushContext(context)
        defer { UIGraphicsPopContext() }

        let badge = "UCM BRIGHTSPACE • DEMO LECTURE CLIP"
        badge.draw(
            in: CGRect(x: 36, y: 36, width: width - 72, height: 22),
            withAttributes: [
                .font: UIFont.systemFont(ofSize: 13, weight: .bold),
                .foregroundColor: UIColor(red: 0.56, green: 0.74, blue: 1.0, alpha: 1.0)
            ]
        )

        title.draw(
            in: CGRect(x: 36, y: 74, width: width - 72, height: 80),
            withAttributes: [
                .font: UIFont.systemFont(ofSize: 26, weight: .bold),
                .foregroundColor: UIColor.white
            ]
        )

        subtitle.draw(
            in: CGRect(x: 36, y: 164, width: width - 72, height: 30),
            withAttributes: [
                .font: UIFont.systemFont(ofSize: 15, weight: .medium),
                .foregroundColor: UIColor(white: 0.85, alpha: 1.0)
            ]
        )

        let elapsedSec = frameIndex / max(1, fps)
        let totalSec = totalFrames / max(1, fps)
        let timerLabel = String(format: "0:%02d / 0:%02d  •  Playback position saved when minimized", elapsedSec, totalSec)
        timerLabel.draw(
            in: CGRect(x: 36, y: 274, width: width - 72, height: 22),
            withAttributes: [
                .font: UIFont.monospacedDigitSystemFont(ofSize: 13, weight: .semibold),
                .foregroundColor: UIColor(white: 0.78, alpha: 1.0)
            ]
        )

        // Animated progress track
        let barRect = CGRect(x: 36, y: 306, width: width - 72, height: 10)
        context.setFillColor(UIColor(white: 1.0, alpha: 0.2).cgColor)
        context.fill(barRect)

        let progress = CGFloat(frameIndex + 1) / CGFloat(max(1, totalFrames))
        context.setFillColor(UIColor(red: 0.22, green: 0.65, blue: 1.0, alpha: 1.0).cgColor)
        context.fill(CGRect(x: barRect.minX, y: barRect.minY, width: barRect.width * progress, height: barRect.height))
    }

    private struct QuizPromptContent {
        let q1Title: String
        let q1Prompt: String
        let q1Options: [String]
        let q2Title: String
        let q2Prompt: String
        let q2Placeholder: String
    }

    private static func quizPromptContent(for resource: ViewerResource) -> QuizPromptContent {
        let fingerprint = "\(resource.id) \(resource.title) \(resource.subtitle) \(resource.urlString)".lowercased()

        if fingerprint.contains("math3010") || fingerprint.contains("linear") || fingerprint.contains("eigen") {
            return QuizPromptContent(
                q1Title: "Question 1 — Rank-Nullity & Subspaces",
                q1Prompt: "For an m × n matrix A, which identity relates rank(A) and nullity(A)?",
                q1Options: [
                    "rank(A) + nullity(A) = n",
                    "rank(A) × nullity(A) = m",
                    "rank(A) − nullity(A) = n"
                ],
                q2Title: "Question 2 — Eigenvalues & Diagonalization",
                q2Prompt: "State the sufficient condition for an n × n matrix to be diagonalizable over ℝ:",
                q2Placeholder: "Explain linear independence of eigenvectors or algebraic/geometric multiplicity..."
            )
        }

        if fingerprint.contains("cs4120") || fingerprint.contains("mobile") || fingerprint.contains("swift") {
            return QuizPromptContent(
                q1Title: "Question 1 — Offline-First State Safety",
                q1Prompt: "In Niku's architecture, which distinction prevents accidental academic misrepresentation?",
                q1Options: [
                    "Separating local Planner completion from Brightspace LMS submission status",
                    "Syncing unsubmitted local drafts directly as graded submissions",
                    "Caching course grades on remote web endpoints before authentication"
                ],
                q2Title: "Question 2 — Responsive Layout & Dynamic Type",
                q2Prompt: "Describe how ViewThatFits and @ScaledMetric prevent clipping at Accessibility text sizes:",
                q2Placeholder: "Describe adaptive HStack/VStack switching and minimum tap targets..."
            )
        }

        if fingerprint.contains("engl2100") || fingerprint.contains("technical") || fingerprint.contains("proposal") {
            return QuizPromptContent(
                q1Title: "Question 1 — API Documentation Clarity",
                q1Prompt: "What makes a technical API reference section immediately actionable for integrators?",
                q1Options: [
                    "Runnable request/response schemas alongside explicit error codes",
                    "Omitting authentication headers to shorten the page",
                    "Placing all error definitions in a separate unlinked appendix"
                ],
                q2Title: "Question 2 — Executive Summary Framing",
                q2Prompt: "Identify the three key elements decision makers expect on page 1 of a migration proposal:",
                q2Placeholder: "Summarize scope, timeline/risk trade-offs, and measurable outcome..."
            )
        }

        if fingerprint.contains("cs4300") || fingerprint.contains("sql") || fingerprint.contains("mvcc") || fingerprint.contains("isolation") {
            return QuizPromptContent(
                q1Title: "Question 1 — Isolation Levels",
                q1Prompt: "Which SQL isolation phenomenon occurs when a transaction re-reads data modified and committed by another transaction?",
                q1Options: [
                    "Non-repeatable read",
                    "Dirty write only",
                    "Deadlock starvation"
                ],
                q2Title: "Question 2 — MVCC Design Note",
                q2Prompt: "Briefly summarize how snapshot isolation avoids blocking readers:",
                q2Placeholder: "Type your response here..."
            )
        }

        return QuizPromptContent(
            q1Title: "Question 1 — Core Concept Check",
            q1Prompt: "Which study strategy best prepares for \(resource.title) (\(resource.subtitle))?",
            q1Options: [
                "Verify key definitions, edge cases, and worked examples before submission",
                "Skip review notes and rely only on untimed drafts",
                "Ignore instructor rubric weights when checking accuracy"
            ],
            q2Title: "Question 2 — Key Takeaway",
            q2Prompt: "Summarize the primary concept you are verifying in \(resource.title):",
            q2Placeholder: "Type your response here..."
        )
    }

    /// Generates rich HTML5 interactive demo content for Brightspace quizzes or offline fallback web pages.
    public static func demoHTML(for resource: ViewerResource) -> String {
        let escapedTitle = htmlEscape(resource.title)
        let escapedSubtitle = htmlEscape(resource.subtitle)
        let escapedSummary = htmlEscape(resource.summary.isEmpty ? resource.bodyNotes : resource.summary)
        let escapedURL = htmlEscape(resource.urlString)

        if resource.isQuizOrFormCandidate {
            let prompt = quizPromptContent(for: resource)
            let optionValues = ["a", "b", "c"]
            let optionsHTML = zip(optionValues, prompt.q1Options).map { value, label in
                "<label><input type=\"radio\" name=\"q1\" value=\"\(value)\" /> \(htmlEscape(label))</label>"
            }.joined(separator: "\n                  ")

            return """
            <!doctype html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>\(escapedTitle)</title>
              <style>
                :root { color-scheme: light dark; }
                body {
                  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Text", sans-serif;
                  margin: 0; padding: 20px; line-height: 1.5;
                  background: Canvas; color: CanvasText;
                }
                .pill {
                  display: inline-block; padding: 4px 10px; border-radius: 999px;
                  font-size: 12px; font-weight: 600;
                  background: rgba(37,99,235,0.14); color: #1D4ED8;
                }
                .card {
                  border: 1px solid rgba(128,128,128,0.28);
                  border-radius: 14px; padding: 16px; margin-top: 14px;
                }
                h1 { font-size: 20px; margin: 10px 0 4px; }
                h2 { font-size: 15px; margin: 0 0 10px; }
                label { display: block; padding: 10px 12px; border-radius: 8px; margin: 6px 0; border: 1px solid rgba(128,128,128,0.28); }
                textarea { width: 100%; box-sizing: border-box; min-height: 76px; padding: 10px; border-radius: 8px; border: 1px solid rgba(128,128,128,0.35); background: Field; color: FieldText; }
                button {
                  margin-top: 16px; width: 100%; min-height: 44px; padding: 12px 16px;
                  border: none; border-radius: 10px; font-size: 15px; font-weight: 600;
                  background: #1D4ED8; color: white; cursor: pointer;
                }
                .notice {
                  margin-top: 14px; padding: 12px; border-radius: 10px;
                  background: rgba(217,119,6,0.14); font-size: 13px;
                }
                .done {
                  display: none; margin-top: 14px; padding: 12px; border-radius: 10px;
                  background: rgba(5,150,105,0.16); font-weight: 600;
                }
                @media (prefers-color-scheme: dark) {
                  .pill {
                    background: rgba(96,165,250,0.22); color: #93C5FD;
                  }
                  button {
                    background: #2563EB; color: #FFFFFF;
                  }
                  .notice {
                    background: rgba(251,191,36,0.16);
                  }
                  .done {
                    background: rgba(52,211,153,0.18);
                  }
                }
              </style>
            </head>
            <body>
              <span class="pill">UCM Brightspace Quiz Session (Demo HTML)</span>
              <h1>\(escapedTitle)</h1>
              <p style="opacity:0.78; margin:0;">\(escapedSubtitle)</p>
              <div class="notice">
                Interactive demo assessment: selecting answers below keeps your form active even if you swipe down to minimize this viewer. Unsaved responses do not survive app termination.
              </div>
              <form id="quizForm">
                <div class="card">
                  <h2>\(htmlEscape(prompt.q1Title))</h2>
                  <p>\(htmlEscape(prompt.q1Prompt))</p>
                  \(optionsHTML)
                </div>
                <div class="card">
                  <h2>\(htmlEscape(prompt.q2Title))</h2>
                  <p>\(htmlEscape(prompt.q2Prompt))</p>
                  <textarea id="q2" placeholder="\(htmlEscape(prompt.q2Placeholder))"></textarea>
                </div>
                <button type="submit">Submit Demo Quiz Attempt</button>
              </form>
              <div id="doneBanner" class="done">
                Demo quiz responses recorded locally in this viewer session (no Brightspace API call made).
              </div>
              <script>
                function notifyActive(flag) {
                  try {
                    window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.nikuFormState && window.webkit.messageHandlers.nikuFormState.postMessage(flag);
                  } catch (e) {}
                }
                document.getElementById('quizForm').addEventListener('input', function() { notifyActive(true); });
                document.getElementById('quizForm').addEventListener('change', function() { notifyActive(true); });
                document.getElementById('quizForm').addEventListener('submit', function(e) {
                  e.preventDefault();
                  notifyActive(false);
                  document.getElementById('doneBanner').style.display = 'block';
                });
              </script>
            </body>
            </html>
            """
        }

        return """
        <!doctype html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <title>\(escapedTitle)</title>
          <style>
            :root { color-scheme: light dark; }
            body {
              font-family: -apple-system, BlinkMacSystemFont, "SF Pro Text", sans-serif;
              margin: 0; padding: 20px; line-height: 1.55;
              background: Canvas; color: CanvasText;
            }
            .pill {
              display: inline-block; padding: 4px 10px; border-radius: 999px;
              font-size: 12px; font-weight: 600;
              background: rgba(37,99,235,0.14); color: #1D4ED8;
            }
            @media (prefers-color-scheme: dark) {
              .pill {
                background: rgba(96,165,250,0.22); color: #93C5FD;
              }
            }
            .card {
              border: 1px solid rgba(128,128,128,0.28);
              border-radius: 14px; padding: 16px; margin-top: 16px;
            }
            code { font-size: 12px; word-break: break-all; }
          </style>
        </head>
        <body>
          <span class="pill">UCM Brightspace Web Reference (Offline Preview)</span>
          <h1 style="font-size:20px; margin-top:12px;">\(escapedTitle)</h1>
          <p style="opacity:0.78;">\(escapedSubtitle)</p>
          <div class="card">
            <p>\(escapedSummary)</p>
            <p style="font-size:13px; opacity:0.78;">Target URL: <code>\(escapedURL)</code></p>
          </div>
        </body>
        </html>
        """
    }

    private static func htmlEscape(_ string: String) -> String {
        string
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
            .replacingOccurrences(of: "\"", with: "&quot;")
    }
}
#endif
