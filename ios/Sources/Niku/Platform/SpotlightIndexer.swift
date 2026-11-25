#if canImport(CoreSpotlight) && os(iOS)
import Foundation
@preconcurrency import CoreSpotlight
import UniformTypeIdentifiers

/// Platform adapter syncing the conservative `SpotlightAllowlist` to `CSSearchableIndex`.
public enum SpotlightIndexer {

    public static func rebuildIndex(from snapshot: AcademicSnapshot, enabled: Bool) {
        guard enabled else {
            purgeAll()
            return
        }

        let allowlist = SpotlightAllowlist.buildAllowlist(snapshot: snapshot)
        CSSearchableIndex.default().deleteAllSearchableItems { _ in
            guard !allowlist.isEmpty else { return }
            let searchableItems: [CSSearchableItem] = allowlist.map { item in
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
            CSSearchableIndex.default().indexSearchableItems(searchableItems) { _ in }
        }
    }

    public static func purgeAll() {
        CSSearchableIndex.default().deleteAllSearchableItems { _ in }
    }
}
#endif
