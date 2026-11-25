#if canImport(SwiftUI)
import SwiftUI

/// Flat relevance-ranked search result card with highlighted context snippet and badges.
/// Zero section headers, zero carousels, zero long-press menus.
public struct SearchResultRow: View {
    public let result: SearchResult
    public let onTap: () -> Void

    public init(result: SearchResult, onTap: @escaping () -> Void) {
        self.result = result
        self.onTap = onTap
    }

    private var accentColor: Color {
        result.courseColorToken?.color ?? NikuTheme.accentBlue
    }

    private var accentTextColor: Color {
        result.courseColorToken?.textColor ?? NikuTheme.accentBlue
    }

    public var body: some View {
        Button(action: onTap) {
            HStack(alignment: .top, spacing: 12) {
                Image(systemName: result.systemImage)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(accentTextColor)
                    .frame(width: 32, height: 32)
                    .background(accentColor.opacity(0.14))
                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))

                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        if let courseCode = result.courseCode {
                            Text(courseCode)
                                .font(.caption2.weight(.bold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(accentColor.opacity(0.14))
                                .foregroundStyle(accentTextColor)
                                .clipShape(Capsule())
                        }

                        if let badge = result.moreBadge {
                            Text(badge.displayName)
                                .font(.caption2.weight(.semibold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(badge == .settings ? NikuTheme.subtleFill : accentColor.opacity(0.12))
                                .foregroundStyle(badge == .settings ? Color.secondary : accentTextColor)
                                .clipShape(Capsule())
                        }

                        if let occ = result.pdfOccurrenceCount {
                            Text("\(occ) \(occ == 1 ? "match" : "matches")")
                                .font(.caption2.weight(.bold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(CourseColorToken.amber.softBackgroundColor)
                                .foregroundStyle(CourseColorToken.amber.textColor)
                                .clipShape(Capsule())
                        }

                        Spacer(minLength: 4)

                        Image(systemName: "chevron.right")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(.tertiary)
                    }

                    Text(result.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)

                    if !result.subtitle.isEmpty {
                        Text(result.subtitle)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }

                    if !result.snippet.text.isEmpty {
                        Text(highlightedAttributedString(from: result.snippet))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .nikuCard(padding: 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func highlightedAttributedString(from snippet: SearchSnippet) -> AttributedString {
        var attributed = AttributedString(snippet.text)
        let textCount = snippet.text.count
        for hl in snippet.highlights {
            guard hl.location >= 0, hl.length > 0, hl.location + hl.length <= textCount else { continue }
            let startStrIdx = snippet.text.index(snippet.text.startIndex, offsetBy: hl.location)
            let endStrIdx = snippet.text.index(startStrIdx, offsetBy: hl.length)
            if let attrStart = AttributedString.Index(startStrIdx, within: attributed),
               let attrEnd = AttributedString.Index(endStrIdx, within: attributed) {
                attributed[attrStart..<attrEnd].foregroundColor = .primary
                attributed[attrStart..<attrEnd].backgroundColor = accentColor.opacity(0.22)
                attributed[attrStart..<attrEnd].inlinePresentationIntent = .stronglyEmphasized
            }
        }
        return attributed
    }
}
#endif
