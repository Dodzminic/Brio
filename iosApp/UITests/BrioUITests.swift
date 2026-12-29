import XCTest

/// Uses the app as a listener would, in the simulator, and keeps a picture of every page. A setting is given as an
/// argument, -brio_<name> <value>, which Apple puts before the saved ones for that start only.
final class BrioUITests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .portrait
    }

    private func open(_ settings: [String: String] = [:], server: Bool = false) {
        app.launchArguments = ["-brio-test-tones", "-brio_online_lyrics", "false"] + (server ? ["-brio-test-server"] : []) + settings.flatMap { ["-brio_" + $0.key, $0.value] }
        app.launch()
        XCTAssertTrue(at("account").waitForExistence(timeout: 30), "the first page does not come")
    }

    private func picture(_ name: String) {
        let kept = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        kept.name = name
        kept.lifetime = .keepAlways
        add(kept)
    }

    private func at(_ tag: String) -> XCUIElement { app.descendants(matching: .any).matching(identifier: tag).firstMatch }
    private func said(_ words: String) -> XCUIElement { app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch }
    private func key(_ name: String) -> XCUIElement { app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", name)).firstMatch }
    /// The small player says the song and the artist in one.
    private func plays(_ title: String, within seconds: TimeInterval) -> Bool {
        let foot = at("open-player")
        let there = XCTNSPredicateExpectation(predicate: NSPredicate(format: "label CONTAINS %@", title), object: foot)
        return XCTWaiter().wait(for: [there], timeout: seconds) == .completed
    }

    /// Something of [words] that a finger can reach.
    private func press(_ words: String, _ file: StaticString = #filePath, _ line: UInt = #line) {
        _ = said(words).waitForExistence(timeout: 8)
        let found = key(words).exists ? key(words) : said(words)
        XCTAssertTrue(found.exists, "no \(words) to press", file: file, line: line)
        if !found.isHittable, !found.frame.isEmpty {
            // Beyond the edge of a row that moves sideways.
            let row = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: app.frame.width * 0.8, dy: found.frame.midY))
            row.press(forDuration: 0.05, thenDragTo: row.withOffset(CGVector(dx: -app.frame.width * 0.5, dy: 0)))
        }
        found.tap()
    }

    /** The row that [words] stands in, moved on by half a screen: what is beyond its edge is not there yet. */
    private func slide(_ words: String) {
        let y = key(words).frame.midY
        let row = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: app.frame.width * 0.85, dy: y))
        row.press(forDuration: 0.05, thenDragTo: row.withOffset(CGVector(dx: -app.frame.width * 0.6, dy: 0)))
        sleep(1)
    }

    /// Beside the lyrics the keys go after five seconds; a tap on the lower half brings them back. Keys that are still there
    /// may go at any moment, so they are waited out first. Without lyrics they stay, and nothing is tapped.
    private func wake(_ name: String) {
        let gone = XCTNSPredicateExpectation(predicate: NSPredicate(format: "exists == false"), object: key(name))
        if XCTWaiter().wait(for: [gone], timeout: 7) == .completed { app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.75)).tap() }
        XCTAssertTrue(key(name).waitForExistence(timeout: 4), "the keys do not come back")
    }

    /** What the open player says of the time gone by. */
    private func seconds() -> Int? {
        let clock = app.staticTexts.matching(NSPredicate(format: "label MATCHES %@", "[0-9]:[0-9][0-9]")).firstMatch
        guard clock.waitForExistence(timeout: 5) else { return nil }
        let parts = clock.label.split(separator: ":").compactMap { Int($0) }
        return parts.count == 2 ? parts[0] * 60 + parts[1] : nil
    }

    private func song(_ title: String) -> XCUIElement { app.descendants(matching: .any).matching(NSPredicate(format: "identifier != 'open-player' AND label CONTAINS %@", title)).firstMatch }

    private func play(_ title: String) {
        press("Local Music")
        press("Songs")
        XCTAssertTrue(song(title).waitForExistence(timeout: 20))
        song(title).tap()
        XCTAssertTrue(plays(title, within: 8), "\(title) is not on")
    }

    func testMusicPlaysPausesAndMovesOn() {
        open()
        picture("home")
        press("Library")
        picture("library")
        press("Local Music")
        picture("local-music")
        press("Songs")
        XCTAssertTrue(said("1 file could not be read and is left out.").waitForExistence(timeout: 20))
        song("Tone B").tap()
        XCTAssertTrue(plays("Tone B", within: 8))
        at("mini-play").tap()
        let still = at("open-player").label
        // Four seconds long: were it not paused, the next one would be on by now.
        sleep(7)
        XCTAssertEqual(at("open-player").label, still, "a paused song goes on")
        XCTAssertEqual(at("mini-play").label, "Play")
        picture("songs")
        at("mini-play").tap()
        XCTAssertTrue(plays("Tone C", within: 12), "the queue does not go on by itself")
    }

    func testMusicGoesOnInTheBackground() {
        open()
        play("Tone B")
        XCUIDevice.shared.press(.home)
        sleep(8)
        app.activate()
        XCTAssertTrue(plays("Tone C", within: 4), "the music stood still in the background")
    }

    /// The server of TestServer.swift sends the first song in about seventeen seconds and drops it once after a third.
    func testServerSongPlaysWhileItComes() {
        open(["server_address": "https://music.example", "server_user": "test", "server_label": "Test"], server: true)
        press("Library")
        press("Private server")
        press("Slow Evening")
        XCTAssertTrue(song("Far Tone").waitForExistence(timeout: 10), "the server's record does not open")
        song("Far Tone").tap()
        let sounds = XCTNSPredicateExpectation(predicate: NSPredicate(format: "label CONTAINS 'Far Tone' AND NOT label CONTAINS 'Loading'"), object: at("open-player"))
        XCTAssertEqual(XCTWaiter().wait(for: [sounds], timeout: 10), .completed, "it is not heard before all of it is here")
        at("open-player").tap()
        XCTAssertTrue(at("close-player").waitForExistence(timeout: 8))
        let before = seconds(), looked = Date()
        XCTAssertNotNil(before, "the player does not say the time")
        sleep(14)
        let after = seconds(), gone = Date().timeIntervalSince(looked)
        picture("server-song")
        XCTAssertGreaterThan(Double(after ?? 0), Double(before ?? 0) + gone - 5, "it stands still after the connection was lost")
        at("close-player").tap()
        // The rest of it and the way to the next one, with the app out of sight.
        XCUIDevice.shared.press(.home)
        sleep(20)
        app.activate()
        XCTAssertTrue(plays("Near Tone", within: 4), "the server's next song does not follow in the background")
        XCTAssertEqual(at("mini-play").label, "Pause", "the server's next song is not heard")
    }

    func testQueueComesBack() {
        open()
        play("Tone C")
        sleep(2)
        app.terminate()
        open()
        XCTAssertTrue(plays("Tone C", within: 20), "the song that was on is not there again")
        XCTAssertEqual(at("mini-play").label, "Play", "it has to wait for its listener")
    }

    func testPlayerIsChangedWhileMusicPlays() {
        open()
        play("Tone A")
        at("open-player").tap()
        XCTAssertTrue(at("close-player").waitForExistence(timeout: 8))
        sleep(1)
        wake("Up next")
        let before = seconds(), looked = Date()
        XCTAssertNotNil(before, "the player does not say the time")
        picture("player-classic")
        press("Quick controls")
        sleep(1)
        picture("quick-controls")
        press("Vinyl")
        sleep(1)
        press("Poster")
        sleep(1)
        if !key("Modern").exists { slide("Poster") }
        press("Modern")
        sleep(1)
        picture("quick-controls-modern")
        press("Close")
        sleep(1)
        wake("Up next")
        let after = seconds()
        picture("player-changed")
        let gone = Date().timeIntervalSince(looked)
        XCTAssertNotNil(after, "the player does not say the time")
        XCTAssertGreaterThan(Double(after ?? 0), Double(before ?? 0) + gone - 4, "the song was begun again or stood still")
        XCTAssertTrue(said("Tone A").exists)
    }

    func testLyricsQueueAndPipeline() {
        open(["layout": "DEFAULT", "now_playing_style": "CLASSIC"])
        play("Tone A")
        at("open-player").tap()
        XCTAssertTrue(at("close-player").waitForExistence(timeout: 8))
        XCTAssertFalse(at("open-player").exists, "the page under the player is still there for a screen reader")
        press("Lyrics")
        XCTAssertTrue(said("evening").waitForExistence(timeout: 8) || said("The").exists, "the words beside the file are not shown")
        sleep(4)
        picture("lyrics")
        wake("Up next")
        press("Up next")
        sleep(2)
        picture("queue")
        press("Quick controls")
        press("Audio Pipeline")
        sleep(2)
        picture("pipeline")
    }

    func testAlbum() {
        open()
        press("Local Music")
        press("Albums")
        press("Evening Tones")
        XCTAssertTrue(song("Tone A").waitForExistence(timeout: 8), "the record does not hold its song")
        sleep(1)
        picture("album")
    }

    private func player(_ name: String, _ settings: [String: String], machine: Bool = false, turns: Int = 1) {
        open(settings)
        play("Tone A")
        at("open-player").tap()
        // The first pictures of a machine are read and drawn one after another.
        sleep(machine ? 9 : 3)
        picture("\(name)-upright")
        XCUIDevice.shared.orientation = .landscapeLeft
        sleep(3)
        // A turn measures all the words again while the page is laid out.
        if turns > 1 { for way in 1..<turns { XCUIDevice.shared.orientation = way % 2 == 1 ? .portrait : .landscapeLeft; sleep(1) } }
        picture("\(name)-sideways")
        XCUIDevice.shared.orientation = .portrait
        XCTAssertEqual(app.state, .runningForeground, "\(name) stopped the app")
    }

    func testDigitalPlayers() {
        player("classic", ["layout": "DEFAULT", "now_playing_style": "CLASSIC"])
        player("modern", ["layout": "DEFAULT", "now_playing_style": "MODERN"])
        player("poster", ["layout": "POSTER", "now_playing_style": "CLASSIC"], turns: 9)
        player("vinyl", ["layout": "VINYL", "now_playing_style": "CLASSIC"])
    }

    func testAnalogPlayers() {
        player("cassette", ["now_playing_style": "CASSETTE"], machine: true)
        player("reel", ["now_playing_style": "REEL_TO_REEL"], machine: true)
        player("turntable", ["now_playing_style": "TURNTABLE"], machine: true)
    }

    func testMachines() {
        let seen = ["hardware_tutorial_CASSETTE": "seen", "hardware_tutorial_REEL_TO_REEL": "seen", "hardware_tutorial_TURNTABLE": "seen", "hardware_tutorial_BOOMBOX": "seen"]
        for (name, more) in [
            ("deck", ["now_playing_style": "CASSETTE", "display_mode_CASSETTE": "HARDWARE"]), ("reels", ["now_playing_style": "REEL_TO_REEL", "display_mode_REEL_TO_REEL": "HARDWARE"]),
            ("record-player", ["now_playing_style": "TURNTABLE", "display_mode_TURNTABLE": "HARDWARE"]), ("boombox", ["now_playing_style": "CASSETTE", "display_mode_CASSETTE": "HARDWARE", "hardware_boombox": "on"]),
        ] { player("machine-\(name)", seen.merging(more) { $1 }, machine: true) }
    }

    func testStudioAndAppearances() {
        open()
        play("Tone A")
        at("open-player").tap()
        sleep(1)
        press("Quick controls")
        press("Brio Studio")
        sleep(3)
        picture("studio-players")
        for room in ["Machines", "Atmosphere", "Lyrics", "Sound", "Appearance"] {
            press(room)
            sleep(3)
            picture("studio-\(room.lowercased())")
        }
        for look in ["ORIGINAL", "LIQUID_GLASS", "WALLPAPER", "ATMOSPHERE", "GRAPHITE", "PORCELAIN"] {
            open(["app_look": look])
            picture("look-\(look.lowercased())")
        }
        open(["theme": "LIGHT"])
        picture("look-light")
    }

    func testAtmosphere() {
        open()
        play("Tone A")
        at("open-player").tap()
        sleep(1)
        press("Quick controls")
        press("Atmosphere")
        press("Open Atmosphere")
        sleep(5)
        picture("atmosphere-1")
        sleep(2)
        picture("atmosphere-2")
    }

    func testPagesOfSettings() {
        open()
        at("account").tap()
        XCTAssertTrue(said("Add account").waitForExistence(timeout: 8))
        picture("account")
        at("settings").tap()
        XCTAssertTrue(said("Private server").waitForExistence(timeout: 8) || said("Equalizer").exists)
        picture("settings")
        press("Equalizer")
        press("Tone")
        press("Warm")
        XCTAssertTrue(key("Warm").isSelected, "the tone does not take a preset")
        picture("tone")
        press("Parametric")
        sleep(1)
        picture("parametric")
        press("Off")
        press("Library")
        press("Listen together")
        XCTAssertTrue(said("Start a party").waitForExistence(timeout: 6))
        picture("party")
        press("Library")
        press("Private server")
        XCTAssertTrue(said("Connect").waitForExistence(timeout: 6))
        picture("server")
        press("Library")
        press("YouTube")
        press("Sign in")
        // The tests are built without a Google app number: Brio has to say so and not open an empty page.
        XCTAssertTrue(said("Google sign-in is not set up").waitForExistence(timeout: 6))
        picture("youtube")
        press("Close")
        press("Search")
        sleep(1)
        picture("search")
    }
}
