#if canImport(SwiftUI)
import SwiftUI

/// PreferenceKey for iOS 17 scroll-offset tracking measuring SearchEntryBar's bottom edge (`maxY`).
public struct SearchScrollOffsetPreferenceKey: PreferenceKey {
    public static let defaultValue: CGFloat = .greatestFiniteMagnitude
    public static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = nextValue()
    }
}

/// Invisible probe attached to `SearchEntryBar` to measure its bottom edge (`maxY`) in the `ScrollView` coordinate space.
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
                    value: geo.frame(in: .named(coordinateSpaceName)).maxY
                )
        }
    }
}

/// Coordinates collapsing the inline `SearchEntryBar` into the toolbar `CompactSearchToolbarButton`
/// once the inline bar has scrolled out of view above the navigation bar.
public struct SearchScrollCollapseModifier: ViewModifier {
    public let coordinateSpaceName: String
    @Binding public var isCompactVisible: Bool
    public let reduceMotion: Bool

    @State private var scrollSafeAreaTop: CGFloat = 0

    public init(
        coordinateSpaceName: String,
        isCompactVisible: Binding<Bool>,
        reduceMotion: Bool
    ) {
        self.coordinateSpaceName = coordinateSpaceName
        self._isCompactVisible = isCompactVisible
        self.reduceMotion = reduceMotion
    }

    public func body(content: Content) -> some View {
        #if os(iOS)
        if #available(iOS 18.0, *) {
            content
                .onScrollGeometryChange(for: Bool.self) { geometry in
                    (geometry.contentOffset.y + geometry.contentInsets.top) > 48
                } action: { _, shouldShowCompact in
                    updateCompactVisibility(shouldShowCompact)
                }
        } else {
            content
                .coordinateSpace(name: coordinateSpaceName)
                .background(
                    GeometryReader { proxy in
                        Color.clear
                            .onAppear {
                                scrollSafeAreaTop = proxy.safeAreaInsets.top
                            }
                            .onChange(of: proxy.safeAreaInsets.top) { _, newTop in
                                scrollSafeAreaTop = newTop
                            }
                    }
                )
                .onPreferenceChange(SearchScrollOffsetPreferenceKey.self) { barMaxY in
                    guard barMaxY.isFinite else { return }
                    let threshold = scrollSafeAreaTop + 4
                    let shouldShowCompact = isCompactVisible
                        ? (barMaxY <= threshold + 8)
                        : (barMaxY <= threshold)
                    updateCompactVisibility(shouldShowCompact)
                }
        }
        #else
        content
        #endif
    }

    private func updateCompactVisibility(_ shouldShowCompact: Bool) {
        if shouldShowCompact != isCompactVisible {
            withAnimation(NikuMotion.gentle(reduceMotion: reduceMotion)) {
                isCompactVisible = shouldShowCompact
            }
        }
    }
}

public extension View {
    func searchScrollCollapse(
        coordinateSpaceName: String,
        isCompactVisible: Binding<Bool>,
        reduceMotion: Bool
    ) -> some View {
        modifier(
            SearchScrollCollapseModifier(
                coordinateSpaceName: coordinateSpaceName,
                isCompactVisible: isCompactVisible,
                reduceMotion: reduceMotion
            )
        )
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
                .font(.body.weight(.semibold))
                .foregroundStyle(.primary)
                .frame(width: 34, height: 34)
                .contentShape(Circle())
        }
        .accessibilityLabel("Search")
    }
}
#endif
