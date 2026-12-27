import XCTest

/// Uses the app as a listener would, in the simulator, and keeps a picture of every page.
final class BrioUITests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() {
        continueAfterFailure = false
        app.launchArguments = ["-brio-test-tones"]
        app.launch()
    }

    private func picture(_ name: String) {
        let kept = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        kept.name = name
        kept.lifetime = .keepAlways
        add(kept)
    }

    private func elapsed() -> String { app.staticTexts["elapsed"].label }
    private func song(_ name: String) -> XCUIElement { app.buttons.matching(NSPredicate(format: "label CONTAINS %@", name)).firstMatch }

    /// The key in sight. The small player lies hidden under the page with a Pause of its own.
    private func press(_ name: String) {
        let key = app.buttons.matching(identifier: name).allElementsBoundByIndex.last { $0.isHittable }
        XCTAssertNotNil(key, "no \(name) to press")
        key?.tap()
    }

    private func now(is title: String, within seconds: TimeInterval) {
        let there = expectation(for: NSPredicate(format: "label == %@", title), evaluatedWith: app.staticTexts["now-title"])
        wait(for: [there], timeout: seconds)
    }

    private func openPlayer() {
        XCTAssertTrue(song("Tone A").waitForExistence(timeout: 20))
        song("Tone A").tap()
        let foot = app.buttons["open-player"]
        if foot.waitForExistence(timeout: 4) { foot.tap() }
        XCTAssertTrue(app.staticTexts["elapsed"].waitForExistence(timeout: 5))
    }

    func testMusicPlaysPausesAndMovesOn() {
        XCTAssertTrue(song("Tone A").waitForExistence(timeout: 20))
        XCTAssertTrue(app.staticTexts["1 file could not be read and is left out."].exists)
        picture("library")
        openPlayer()
        let first = elapsed()
        sleep(3)
        XCTAssertNotEqual(first, elapsed(), "the song does not move")
        picture("player")
        press("Pause")
        sleep(1)
        let held = elapsed()
        sleep(2)
        XCTAssertEqual(held, elapsed(), "a paused song moves")
        press("Next")
        now(is: "Tone B", within: 5)
        press("Play")
        // Tone B lasts four seconds: the queue has to go on by itself.
        now(is: "Tone C", within: 12)
        press("Queue")
        sleep(1)
        picture("queue")
    }

    func testMusicGoesOnInTheBackground() {
        openPlayer()
        let before = elapsed()
        XCUIDevice.shared.press(.home)
        sleep(5)
        app.activate()
        XCTAssertTrue(app.staticTexts["elapsed"].waitForExistence(timeout: 5))
        XCTAssertNotEqual(before, elapsed(), "the song stood still in the background")
        XCTAssertTrue(app.buttons["Pause"].firstMatch.exists)
    }

    func testTone() {
        openPlayer()
        app.buttons["Tone"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Warm"].waitForExistence(timeout: 5))
        app.buttons["Warm"].tap()
        XCTAssertTrue(app.staticTexts["+3.0 dB"].waitForExistence(timeout: 3))
        picture("tone")
        app.buttons["Neutral"].tap()
        XCTAssertTrue(app.staticTexts["0.0 dB"].firstMatch.waitForExistence(timeout: 3))
    }

    func testCassetteDeck() {
        openPlayer()
        app.buttons["Open the cassette deck"].tap()
        let close = app.buttons["Close the cassette deck"]
        XCTAssertTrue(close.waitForExistence(timeout: 10))
        // Its pictures are read and drawn one after another.
        sleep(8)
        let card = app.buttons["Got it"]
        if card.exists { card.tap(); sleep(1) }
        picture("cassette-1")
        sleep(2)
        picture("cassette-2")
        close.tap()
        XCTAssertTrue(app.buttons["Open the cassette deck"].waitForExistence(timeout: 5))
        picture("after-cassette")
    }
}
