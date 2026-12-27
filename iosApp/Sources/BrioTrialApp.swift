import BrioKit
import SwiftUI

@main
struct BrioTrialApp: App {
    @UIApplicationDelegateAdaptor(Orientation.self) private var orientation
    @StateObject private var store = Store()

    var body: some Scene {
        WindowGroup { RootPage().environmentObject(store).tint(Tokens.ink) }
    }
}

/// A phone lies on its side while the cassette deck is shown; everything else turns as the owner holds it.
final class Orientation: NSObject, UIApplicationDelegate {
    static var allowed: UIInterfaceOrientationMask = .allButUpsideDown

    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        UIDevice.current.userInterfaceIdiom == .pad ? .all : Orientation.allowed
    }

    @MainActor static func lie(_ down: Bool) {
        UIApplication.shared.isIdleTimerDisabled = down
        guard UIDevice.current.userInterfaceIdiom == .phone else { return }
        allowed = down ? .landscape : .allButUpsideDown
        for case let scene as UIWindowScene in UIApplication.shared.connectedScenes {
            scene.windows.first?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
            scene.requestGeometryUpdate(.iOS(interfaceOrientations: down ? .landscape : .portrait)) { _ in }
        }
    }
}

/// What the Kotlin side last said, for the screens. It speaks on the main thread only.
final class Store: ObservableObject {
    @Published private(set) var player: PlayerView?
    @Published private(set) var library: LibraryView?

    init() {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("-brio-test-tones") { TestTones.write() }
        #endif
        BrioApp.shared.start(
            onPlayer: { [weak self] in self?.player = $0 },
            onLibrary: { [weak self] in self?.library = $0 }
        )
    }
}

/// A wide screen shows music and player side by side; a narrow one keeps the player at the foot of the list.
struct RootPage: View {
    @EnvironmentObject private var store: Store
    @State private var open = false

    var body: some View {
        GeometryReader { room in
            // A phone on its side is wide too, but changing pages there would close the cassette deck that turned it.
            if UIDevice.current.userInterfaceIdiom == .pad, room.size.width > 700 {
                HStack(spacing: 0) {
                    LibraryPage().frame(width: min(Tokens.column, room.size.width * 0.45))
                    Rectangle().fill(Tokens.line).frame(width: 1).ignoresSafeArea()
                    if store.player?.track != nil { PlayerPage() } else {
                        Text("Choose a song to begin.").font(.brio("body")).foregroundColor(Tokens.quiet).frame(maxWidth: .infinity, maxHeight: .infinity)
                    }
                }
            } else {
                VStack(spacing: 0) {
                    LibraryPage()
                    if store.player?.track != nil { PlayerFoot { open = true } }
                }
                .sheet(isPresented: $open) { PlayerPage().background(Tokens.room.ignoresSafeArea()).presentationDragIndicator(.visible) }
            }
        }
        .background(Tokens.room.ignoresSafeArea())
    }
}
