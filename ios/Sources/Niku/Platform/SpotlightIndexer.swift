#if canImport(CoreSpotlight) && os(iOS)
import Foundation
@preconcurrency import CoreSpotlight
import UniformTypeIdentifiers

private struct CoreSpotlightIndexClient: SpotlightIndexClient {
    func deleteAllSearchableItems(completion: @escaping @Sendable ((any Error)?) -> Void) {
        CSSearchableIndex.default().deleteAllSearchableItems { error in
            completion(error)
        }
    }

    func indexSearchableItems(
        _ items: [SpotlightAllowlist.SpotlightItem],
        completion: @escaping @Sendable ((any Error)?) -> Void
    ) {
        let searchableItems: [CSSearchableItem] = items.map { item in
            let attributes = CSSearchableItemAttributeSet(contentType: .item)
            attributes.title = item.title
            attributes.contentDescription = item.contentDescription
            attributes.relatedUniqueIdentifier = item.deepLinkPath
            return CSSearchableItem(
                uniqueIdentifier: item.uniqueId,
                domainIdentifier: item.domainId,
                attributeSet: attributes
            )
        }
        CSSearchableIndex.default().indexSearchableItems(searchableItems) { error in
            completion(error)
        }
    }
}

/// Platform adapter syncing the conservative `SpotlightAllowlist` to `CSSearchableIndex`.
public enum SpotlightIndexer {
    public static let sharedCoordinator = SpotlightSyncCoordinator(client: CoreSpotlightIndexClient())

    public static func rebuildIndex(from snapshot: AcademicSnapshot, enabled: Bool) {
        sharedCoordinator.rebuildIndex(from: snapshot, enabled: enabled)
    }

    public static func purgeAll() {
        sharedCoordinator.purgeAll()
    }
}
#endif
