#if canImport(SwiftUI)
import SwiftUI

@main
struct NikuApp: App {
    @State private var store = NikuStore()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            MainTabView(store: store)
        }
        .onChange(of: scenePhase) { _, newPhase in
            if newPhase == .background {
                store.flushPendingDrafts()
            }
        }
    }
}
#endif
