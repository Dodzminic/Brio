import BrioKit
import UIKit

/// All of Brio is drawn by Kotlin in one screen; this only starts it, turns it and dims Apple's own bars.
@main
final class BrioPhoneApp: UIResponder, UIApplicationDelegate {
    static var allowed: UIInterfaceOrientationMask = .allButUpsideDown

    func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        #if DEBUG
        if ProcessInfo.processInfo.arguments.contains("-brio-test-tones") { TestTones.write() }
        if ProcessInfo.processInfo.arguments.contains("-brio-test-server") { TestServer.start() }
        #endif
        BrioApp.shared.start()
        return true
    }

    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        UIDevice.current.userInterfaceIdiom == .pad ? .all : BrioPhoneApp.allowed
    }

    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let made = UISceneConfiguration(name: nil, sessionRole: session.role)
        made.delegateClass = Room.self
        return made
    }
}

final class Room: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let screen = Screen(BrioApp.shared.screen())
        BrioApp.shared.onScreen(turn: { [weak self] in self?.turn($0) }, changed: { screen.setNeedsStatusBarAppearanceUpdate(); screen.setNeedsUpdateOfHomeIndicatorAutoHidden() })
        window = UIWindow(windowScene: scene)
        window?.rootViewController = screen
        window?.makeKeyAndVisible()
    }

    /// "sideways", "upright" or "free". An iPad is never turned against its owner's hand.
    private func turn(_ way: String) {
        guard UIDevice.current.userInterfaceIdiom == .phone else { return }
        BrioPhoneApp.allowed = way == "sideways" ? .landscape : way == "upright" ? .portrait : .allButUpsideDown
        window?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
        window?.windowScene?.requestGeometryUpdate(.iOS(interfaceOrientations: way == "sideways" ? .landscape : .portrait)) { _ in }
    }
}

/// Holds Kotlin's screen and answers for the clock and the bar at the foot.
final class Screen: UIViewController {
    private let inside: UIViewController
    init(_ inside: UIViewController) { self.inside = inside; super.init(nibName: nil, bundle: nil) }
    required init?(coder: NSCoder) { fatalError("not made from a file") }

    override func viewDidLoad() {
        super.viewDidLoad()
        addChild(inside)
        inside.view.frame = view.bounds
        inside.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(inside.view)
        inside.didMove(toParent: self)
    }
    override var preferredStatusBarStyle: UIStatusBarStyle { BrioApp.shared.darkIcons ? .darkContent : .lightContent }
    override var prefersStatusBarHidden: Bool { BrioApp.shared.barsHidden }
    override var prefersHomeIndicatorAutoHidden: Bool { BrioApp.shared.barsHidden }
}
