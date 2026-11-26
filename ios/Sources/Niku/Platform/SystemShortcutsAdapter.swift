#if canImport(UIKit) && os(iOS)
import Foundation
import UIKit

/// Coordinates cold & warm UIApplicationShortcutItem launches and dynamic quick action syncing.
@MainActor
public final class QuickActionCoordinator {
    public static let shared = QuickActionCoordinator()

    public var pendingDeepLink: String?
    public var onDeepLink: ((String) -> Void)? {
        didSet {
            if let onDeepLink, let pending = pendingDeepLink {
                pendingDeepLink = nil
                onDeepLink(pending)
            }
        }
    }

    private init() {}

    @discardableResult
    public func handle(_ shortcutItem: UIApplicationShortcutItem) -> Bool {
        guard let action = SystemShortcutQuickAction.from(shortcutType: shortcutItem.type) else {
            return false
        }
        let urlString = action.deepLinkURL
        if let onDeepLink {
            onDeepLink(urlString)
        } else {
            pendingDeepLink = urlString
        }
        return true
    }

    public static func syncDynamicShortcuts(enabled: Bool) {
        if enabled {
            UIApplication.shared.shortcutItems = SystemShortcutQuickAction.allCases.map { action in
                UIApplicationShortcutItem(
                    type: action.shortcutType,
                    localizedTitle: action.title,
                    localizedSubtitle: action.subtitle,
                    icon: UIApplicationShortcutIcon(systemImageName: action.systemImage),
                    userInfo: ["deepLink": action.deepLinkURL as NSSecureCoding]
                )
            }
        } else {
            UIApplication.shared.shortcutItems = []
        }
    }
}

public final class NikuSceneDelegate: NSObject, UIWindowSceneDelegate {
    public func scene(
        _ scene: UIScene,
        willConnectTo session: UISceneSession,
        options connectionOptions: UIScene.ConnectionOptions
    ) {
        if let shortcutItem = connectionOptions.shortcutItem {
            Task { @MainActor in
                QuickActionCoordinator.shared.handle(shortcutItem)
            }
        }
    }

    public func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        Task { @MainActor in
            let handled = QuickActionCoordinator.shared.handle(shortcutItem)
            completionHandler(handled)
        }
    }
}

public final class NikuAppDelegate: NSObject, UIApplicationDelegate {
    public func application(
        _ application: UIApplication,
        configurationForConnecting connectingSceneSession: UISceneSession,
        options: UIScene.ConnectionOptions
    ) -> UISceneConfiguration {
        if let shortcutItem = options.shortcutItem {
            Task { @MainActor in
                QuickActionCoordinator.shared.handle(shortcutItem)
            }
        }
        let config = UISceneConfiguration(
            name: nil,
            sessionRole: connectingSceneSession.role
        )
        config.delegateClass = NikuSceneDelegate.self
        return config
    }
}
#endif
