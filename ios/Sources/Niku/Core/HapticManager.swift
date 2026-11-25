import Foundation
#if canImport(UIKit) && os(iOS)
import UIKit
#endif

/// Semantic haptic feedback categories across NIKU.
public enum HapticEvent: String, CaseIterable, Sendable {
    case selection
    case lightInteraction
    case success
    case warning
    case error
}

@MainActor
public protocol HapticFeedbackDriver: AnyObject {
    func perform(_ event: HapticEvent)
}

@MainActor
public final class NoOpHapticDriver: HapticFeedbackDriver {
    public init() {}
    public func perform(_ event: HapticEvent) {}
}

#if canImport(UIKit) && os(iOS)
@MainActor
public final class UIKitHapticDriver: HapticFeedbackDriver {
    private let selectionGenerator = UISelectionFeedbackGenerator()
    private let lightImpactGenerator = UIImpactFeedbackGenerator(style: .light)
    private let notificationGenerator = UINotificationFeedbackGenerator()

    public init() {}

    public func perform(_ event: HapticEvent) {
        switch event {
        case .selection:
            selectionGenerator.prepare()
            selectionGenerator.selectionChanged()
        case .lightInteraction:
            lightImpactGenerator.prepare()
            lightImpactGenerator.impactOccurred()
        case .success:
            notificationGenerator.prepare()
            notificationGenerator.notificationOccurred(.success)
        case .warning:
            notificationGenerator.prepare()
            notificationGenerator.notificationOccurred(.warning)
        case .error:
            notificationGenerator.prepare()
            notificationGenerator.notificationOccurred(.error)
        }
    }
}
#endif

/// Central haptic policy coordinator that gates feedback on `hapticsEnabled` and delegates to the platform driver.
@MainActor
public final class HapticService {
    private let driver: any HapticFeedbackDriver
    public var isEnabledProvider: () -> Bool

    public init(
        driver: (any HapticFeedbackDriver)? = nil,
        isEnabledProvider: @escaping () -> Bool = { true }
    ) {
        if let driver {
            self.driver = driver
        } else {
            #if canImport(UIKit) && os(iOS)
            self.driver = UIKitHapticDriver()
            #else
            self.driver = NoOpHapticDriver()
            #endif
        }
        self.isEnabledProvider = isEnabledProvider
    }

    @discardableResult
    public func trigger(_ event: HapticEvent) -> Bool {
        guard isEnabledProvider() else { return false }
        driver.perform(event)
        return true
    }
}
