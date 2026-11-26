#if canImport(SwiftUI)
import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

public extension CourseColorToken {
    var color: Color {
        switch self {
        case .cobalt: return Color(red: 0x25 / 255.0, green: 0x63 / 255.0, blue: 0xEB / 255.0)
        case .emerald: return Color(red: 0x05 / 255.0, green: 0x96 / 255.0, blue: 0x69 / 255.0)
        case .violet: return Color(red: 0x7C / 255.0, green: 0x3A / 255.0, blue: 0xED / 255.0)
        case .amber: return Color(red: 0xD9 / 255.0, green: 0x77 / 255.0, blue: 0x06 / 255.0)
        case .teal: return Color(red: 0x0D / 255.0, green: 0x94 / 255.0, blue: 0x88 / 255.0)
        case .rose: return Color(red: 0xE1 / 255.0, green: 0x1D / 255.0, blue: 0x48 / 255.0)
        case .indigo: return Color(red: 0x4F / 255.0, green: 0x46 / 255.0, blue: 0xE5 / 255.0)
        case .cyan: return Color(red: 0x08 / 255.0, green: 0x91 / 255.0, blue: 0xB2 / 255.0)
        }
    }

    /// Adaptive WCAG AA text/icon foreground color for light and dark surfaces.
    var textColor: Color {
        #if canImport(UIKit)
        return Color(uiColor: UIColor { traits in
            let dark = traits.userInterfaceStyle == .dark
            switch self {
            case .cobalt:
                return dark
                    ? UIColor(red: 0x60 / 255.0, green: 0xA5 / 255.0, blue: 0xFA / 255.0, alpha: 1)
                    : UIColor(red: 0x1D / 255.0, green: 0x4E / 255.0, blue: 0xD8 / 255.0, alpha: 1)
            case .emerald:
                return dark
                    ? UIColor(red: 0x34 / 255.0, green: 0xD3 / 255.0, blue: 0x99 / 255.0, alpha: 1)
                    : UIColor(red: 0x04 / 255.0, green: 0x78 / 255.0, blue: 0x57 / 255.0, alpha: 1)
            case .violet:
                return dark
                    ? UIColor(red: 0xA7 / 255.0, green: 0x8B / 255.0, blue: 0xFA / 255.0, alpha: 1)
                    : UIColor(red: 0x6D / 255.0, green: 0x28 / 255.0, blue: 0xD9 / 255.0, alpha: 1)
            case .amber:
                return dark
                    ? UIColor(red: 0xFB / 255.0, green: 0xBF / 255.0, blue: 0x24 / 255.0, alpha: 1)
                    : UIColor(red: 0xB4 / 255.0, green: 0x53 / 255.0, blue: 0x09 / 255.0, alpha: 1)
            case .teal:
                return dark
                    ? UIColor(red: 0x2D / 255.0, green: 0xD4 / 255.0, blue: 0xBF / 255.0, alpha: 1)
                    : UIColor(red: 0x0F / 255.0, green: 0x76 / 255.0, blue: 0x6E / 255.0, alpha: 1)
            case .rose:
                return dark
                    ? UIColor(red: 0xFB / 255.0, green: 0x71 / 255.0, blue: 0x85 / 255.0, alpha: 1)
                    : UIColor(red: 0xBE / 255.0, green: 0x12 / 255.0, blue: 0x3C / 255.0, alpha: 1)
            case .indigo:
                return dark
                    ? UIColor(red: 0x81 / 255.0, green: 0x8C / 255.0, blue: 0xF8 / 255.0, alpha: 1)
                    : UIColor(red: 0x43 / 255.0, green: 0x38 / 255.0, blue: 0xCA / 255.0, alpha: 1)
            case .cyan:
                return dark
                    ? UIColor(red: 0x22 / 255.0, green: 0xD3 / 255.0, blue: 0xEE / 255.0, alpha: 1)
                    : UIColor(red: 0x0E / 255.0, green: 0x74 / 255.0, blue: 0x90 / 255.0, alpha: 1)
            }
        })
        #else
        return color
        #endif
    }

    /// Filled pill/chip background guaranteeing >= 4.5:1 contrast with white foreground text.
    var pillBackgroundColor: Color {
        switch self {
        case .emerald: return Color(red: 0x04 / 255.0, green: 0x78 / 255.0, blue: 0x57 / 255.0)
        case .amber: return Color(red: 0xB4 / 255.0, green: 0x53 / 255.0, blue: 0x09 / 255.0)
        case .teal: return Color(red: 0x0F / 255.0, green: 0x76 / 255.0, blue: 0x6E / 255.0)
        case .cyan: return Color(red: 0x0E / 255.0, green: 0x74 / 255.0, blue: 0x90 / 255.0)
        case .cobalt, .violet, .rose, .indigo: return color
        }
    }

    /// Soft background tint (12% opacity) for 90% Apple / 10% course accent design.
    var softBackgroundColor: Color {
        color.opacity(0.12)
    }

    /// Subtle border tint for accents.
    var subtleBorderColor: Color {
        color.opacity(0.24)
    }
}

public extension AppearanceMode {
    var preferredColorScheme: ColorScheme? {
        switch self {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}

public enum NikuTheme {
    public static var cardBackground: Color {
        #if canImport(UIKit)
        return Color(uiColor: .secondarySystemGroupedBackground)
        #else
        return Color.gray.opacity(0.12)
        #endif
    }

    public static var groupedBackground: Color {
        #if canImport(UIKit)
        return Color(uiColor: .systemGroupedBackground)
        #else
        return Color.gray.opacity(0.06)
        #endif
    }

    public static var subtleFill: Color {
        #if canImport(UIKit)
        return Color(uiColor: .tertiarySystemFill)
        #else
        return Color.gray.opacity(0.15)
        #endif
    }

    public static var accentBlue: Color {
        CourseColorToken.cobalt.color
    }
}

public enum NikuMotion {
    public static func standard(reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .snappy(duration: 0.24)
    }

    public static func gentle(reduceMotion: Bool) -> Animation? {
        reduceMotion ? nil : .easeInOut(duration: 0.2)
    }
}

public extension ActivityType {
    var systemImageName: String {
        switch self {
        case .assignment: return "doc.text"
        case .discussion: return "bubble.left.and.bubble.right"
        case .quiz: return "checklist"
        case .exam: return "pencil.and.ruler"
        case .project: return "folder.badge.gearshape"
        case .personal: return "person.crop.circle"
        }
    }

    var badgeToken: CourseColorToken {
        switch self {
        case .assignment: return .cobalt
        case .discussion: return .teal
        case .quiz: return .violet
        case .exam: return .rose
        case .project: return .indigo
        case .personal: return .amber
        }
    }

    var badgeTint: Color {
        badgeToken.color
    }

    var badgeTextTint: Color {
        badgeToken.textColor
    }
}

public extension NotificationCategory {
    var systemImageName: String {
        switch self {
        case .announcement: return "megaphone"
        case .content: return "doc.richtext"
        case .grade: return "graduationcap"
        case .deadline: return "clock.badge.exclamationmark"
        case .discussion: return "bubble.left.and.text.bubble.right"
        case .quiz: return "checklist"
        }
    }

    var tintColor: Color {
        switch self {
        case .announcement: return CourseColorToken.cobalt.color
        case .content: return CourseColorToken.teal.color
        case .grade: return CourseColorToken.emerald.color
        case .deadline: return CourseColorToken.amber.color
        case .discussion: return CourseColorToken.violet.color
        case .quiz: return CourseColorToken.indigo.color
        }
    }
}

public struct DemoModePill: View {
    public let label: String

    public init(label: String = InstitutionConfig.ucmDefault.demoIndicatorText) {
        self.label = label
    }

    public var body: some View {
        HStack(spacing: 4) {
            Image(systemName: "sparkles")
                .font(.caption2.weight(.semibold))
            Text(label)
                .font(.caption2.weight(.medium))
                .lineLimit(1)
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 4)
        .foregroundStyle(.secondary)
        .background(NikuTheme.subtleFill)
        .clipShape(Capsule())
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Demo mode active: \(label)")
    }
}

public struct CourseColorDot: View {
    public let color: Color
    public var size: CGFloat = 10

    public init(color: Color, size: CGFloat = 10) {
        self.color = color
        self.size = size
    }

    public var body: some View {
        Circle()
            .fill(color)
            .frame(width: size, height: size)
            .accessibilityHidden(true)
    }
}

public struct ActivityTypeBadge: View {
    public let type: ActivityType

    public init(type: ActivityType) {
        self.type = type
    }

    public var body: some View {
        Label(type.displayName, systemImage: type.systemImageName)
            .font(.caption2.weight(.semibold))
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(type.badgeTint.opacity(0.16))
            .foregroundStyle(type.badgeTextTint)
            .clipShape(Capsule())
            .accessibilityLabel("Type: \(type.displayName)")
    }
}

public struct NikuCardModifier: ViewModifier {
    public var padding: CGFloat
    public var cornerRadius: CGFloat

    public init(padding: CGFloat = 14, cornerRadius: CGFloat = 14) {
        self.padding = padding
        self.cornerRadius = cornerRadius
    }

    public func body(content: Content) -> some View {
        content
            .padding(padding)
            .background(NikuTheme.cardBackground)
            .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .strokeBorder(Color.primary.opacity(0.06), lineWidth: 0.5)
            )
            .shadow(color: Color.black.opacity(0.03), radius: 6, y: 2)
    }
}

public extension View {
    func nikuCard(padding: CGFloat = 14, cornerRadius: CGFloat = 14) -> some View {
        modifier(NikuCardModifier(padding: padding, cornerRadius: cornerRadius))
    }
}

public struct MetricCard: View {
    public let value: String
    public let label: String
    public let accentColor: Color
    public var systemImage: String?
    public let action: () -> Void

    public init(
        value: String,
        label: String,
        accentColor: Color,
        systemImage: String? = nil,
        action: @escaping () -> Void
    ) {
        self.value = value
        self.label = label
        self.accentColor = accentColor
        self.systemImage = systemImage
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 6) {
                HStack(alignment: .center) {
                    Text(value)
                        .font(.system(size: 26, weight: .bold, design: .rounded))
                        .foregroundStyle(accentColor)
                    Spacer()
                    if let systemImage {
                        Image(systemName: systemImage)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(accentColor.opacity(0.85))
                    } else {
                        Image(systemName: "chevron.right")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(Color.secondary.opacity(0.4))
                    }
                }

                Text(label)
                    .font(.caption.weight(.medium))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(NikuTheme.cardBackground)
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .strokeBorder(Color.primary.opacity(0.06), lineWidth: 0.5)
            )
            .shadow(color: Color.black.opacity(0.03), radius: 6, y: 2)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(label): \(value)")
        .accessibilityHint("Opens \(label)")
    }
}

public enum NikuDateFormatter {
    public static func mediumDate(_ date: Date) -> String {
        date.formatted(.dateTime.weekday(.wide).month(.abbreviated).day())
    }

    public static func shortDateTime(_ date: Date) -> String {
        date.formatted(.dateTime.month(.abbreviated).day().hour().minute())
    }

    public static func timeOnly(_ date: Date) -> String {
        date.formatted(.dateTime.hour().minute())
    }

    public static func timeRange(start: Date, end: Date) -> String {
        let startText = start.formatted(.dateTime.hour().minute())
        let endText = end.formatted(.dateTime.hour().minute())
        return "\(startText) – \(endText)"
    }

    public static func deadlineLabel(for dueDate: Date, relativeTo now: Date, isCompleted: Bool, calendar: Calendar = .current) -> String {
        let timeStr = dueDate.formatted(.dateTime.hour().minute())
        if !isCompleted && dueDate < now {
            if calendar.isDate(dueDate, inSameDayAs: now) {
                return "Overdue • Today, \(timeStr)"
            }
            return "Overdue • \(dueDate.formatted(.dateTime.month(.abbreviated).day()))"
        }
        if calendar.isDate(dueDate, inSameDayAs: now) {
            return "Today, \(timeStr)"
        }
        if let tomorrow = calendar.date(byAdding: .day, value: 1, to: now),
           calendar.isDate(dueDate, inSameDayAs: tomorrow) {
            return "Tomorrow, \(timeStr)"
        }
        return dueDate.formatted(.dateTime.weekday(.abbreviated).month(.abbreviated).day().hour().minute())
    }
}

// MARK: - Native Liquid Glass Helpers (iOS 26+ with iOS 17-25 Material Fallback)

public struct NikuGlassContainer<Content: View>: View {
    public let spacing: CGFloat?
    @ViewBuilder public let content: () -> Content

    public init(spacing: CGFloat? = nil, @ViewBuilder content: @escaping () -> Content) {
        self.spacing = spacing
        self.content = content
    }

    public var body: some View {
        #if os(iOS)
        if #available(iOS 26.0, *) {
            GlassEffectContainer(spacing: spacing) {
                content()
            }
        } else {
            content()
        }
        #else
        content()
        #endif
    }
}

public extension View {
    @ViewBuilder
    func nikuGlassCapsule(interactive: Bool = true, tint: Color? = nil) -> some View {
        #if os(iOS)
        if #available(iOS 26.0, *) {
            if let tint {
                self.glassEffect(
                    interactive ? .regular.tint(tint).interactive() : .regular.tint(tint),
                    in: Capsule()
                )
            } else {
                self.glassEffect(
                    interactive ? .regular.interactive() : .regular,
                    in: Capsule()
                )
            }
        } else {
            if let tint {
                self.background(tint, in: Capsule())
            } else {
                self.background(.regularMaterial, in: Capsule())
            }
        }
        #else
        self.background(tint ?? Color.gray.opacity(0.15), in: Capsule())
        #endif
    }

    @ViewBuilder
    func nikuGlassCircle(interactive: Bool = true) -> some View {
        #if os(iOS)
        if #available(iOS 26.0, *) {
            self.glassEffect(interactive ? .regular.interactive() : .regular, in: Circle())
        } else {
            self.background(.regularMaterial, in: Circle())
        }
        #else
        self.background(Color.gray.opacity(0.15), in: Circle())
        #endif
    }

    @ViewBuilder
    func nikuGlassButtonStyle() -> some View {
        #if os(iOS)
        if #available(iOS 26.0, *) {
            self.buttonStyle(.glass)
        } else {
            self.buttonStyle(.plain)
        }
        #else
        self.buttonStyle(.plain)
        #endif
    }
}
#endif
