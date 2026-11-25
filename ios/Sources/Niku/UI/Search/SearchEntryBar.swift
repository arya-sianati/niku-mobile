#if canImport(SwiftUI)
import SwiftUI

/// PreferenceKey for iOS 17+ scroll-offset tracking without using iOS 18+ `.onScrollGeometryChange`.
public struct SearchScrollOffsetPreferenceKey: PreferenceKey {
    public static let defaultValue: CGFloat = 0
    public static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = nextValue()
    }
}

/// Invisible top probe placed inside a `ScrollView` with a named `CoordinateSpace`.
public struct SearchScrollProbe: View {
    public let coordinateSpaceName: String

    public init(coordinateSpaceName: String) {
        self.coordinateSpaceName = coordinateSpaceName
    }

    public var body: some View {
        GeometryReader { geo in
            Color.clear
                .preference(
                    key: SearchScrollOffsetPreferenceKey.self,
                    value: geo.frame(in: .named(coordinateSpaceName)).minY
                )
        }
        .frame(height: 0)
    }
}

/// Full-width inline tap-to-open search trigger bar placed at the scroll top of Home and Courses.
public struct SearchEntryBar: View {
    public let placeholder: String
    public let onTap: () -> Void

    public init(
        placeholder: String = "Search courses, tasks, PDFs, discussions…",
        onTap: @escaping () -> Void
    ) {
        self.placeholder = placeholder
        self.onTap = onTap
    }

    public var body: some View {
        Button(action: onTap) {
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass")
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.secondary)

                Text(placeholder)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)

                Spacer()
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .frame(minHeight: 44)
            .modifier(SearchEntryCapsuleBackgroundModifier())
            .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Search")
        .accessibilityHint("Opens Universal Search")
    }
}

private struct SearchEntryCapsuleBackgroundModifier: ViewModifier {
    func body(content: Content) -> some View {
        #if os(iOS)
        if #available(iOS 26.0, *) {
            content.glassEffect(.regular.interactive(), in: Capsule())
        } else {
            content.background(NikuTheme.cardBackground, in: Capsule())
        }
        #else
        content.background(NikuTheme.cardBackground, in: Capsule())
        #endif
    }
}

/// Compact magnifying-glass button shown in the navigation bar ONLY after scrolling past collapse threshold.
public struct CompactSearchToolbarButton: View {
    public let onTap: () -> Void

    public init(onTap: @escaping () -> Void) {
        self.onTap = onTap
    }

    public var body: some View {
        Button(action: onTap) {
            Image(systemName: "magnifyingglass")
                .font(.body.weight(.medium))
                .foregroundStyle(.primary)
                .frame(width: 32, height: 32)
                .contentShape(Rectangle())
        }
        .accessibilityLabel("Search")
    }
}
#endif
