#if canImport(SwiftUI)
import SwiftUI

@main
struct NikuApp: App {
    @State private var store = NikuStore()

    var body: some Scene {
        WindowGroup {
            MainTabView(store: store)
        }
    }
}
#endif
