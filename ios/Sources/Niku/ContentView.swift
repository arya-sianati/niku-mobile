#if canImport(SwiftUI)
import SwiftUI

public struct ContentView: View {
    private let store: NikuStore

    public init(store: NikuStore = NikuStore()) {
        self.store = store
    }

    public var body: some View {
        MainTabView(store: store)
    }
}
#endif
