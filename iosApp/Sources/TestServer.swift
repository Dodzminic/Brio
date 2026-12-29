#if DEBUG
import Foundation
import Security

/// A private server that exists only inside the simulator: it answers https://music.example from here, slower than a song
/// takes to download anywhere, and drops the first connection for a song on the way. Not part of the app that goes on a phone.
final class TestServer: URLProtocol {
    private static let bytesPerTick = 32_000, tick = 0.1
    private static var dropped = false
    private static let songs = ["one": TestTones.wave(220, 30), "two": TestTones.wave(440, 40)]
    private var timer: Timer?

    /// The address and the name come as arguments, as every setting of a test does.
    static func start() {
        let item: [CFString: Any] = [kSecClass: kSecClassGenericPassword, kSecAttrAccount: "server", kSecAttrService: "io.github.dodzminic.brio"]
        SecItemDelete(item as CFDictionary)
        var whole = item
        whole[kSecValueData] = Data("salt:token".utf8)
        whole[kSecAttrAccessible] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        let kept = SecItemAdd(whole as CFDictionary, nil)
        if kept != errSecSuccess { NSLog("Brio test: the keychain said \(kept)") }
        if let apple = class_getClassMethod(URLSessionConfiguration.self, NSSelectorFromString("ephemeralSessionConfiguration")),
           let ours = class_getClassMethod(URLSessionConfiguration.self, NSSelectorFromString("brioTestConfiguration")) {
            method_exchangeImplementations(apple, ours)
        }
    }

    override class func canInit(with request: URLRequest) -> Bool { request.url?.host == "music.example" }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() { timer?.invalidate(); timer = nil }

    override func startLoading() {
        guard let url = request.url else { return }
        let id = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first { $0.name == "id" }?.value ?? ""
        if url.path.hasSuffix("/stream.view"), let song = Self.songs[id] { return send(song, id, url) }
        let track = { (id: String, title: String, seconds: Int) in "{\"id\":\"\(id)\",\"title\":\"\(title)\",\"artist\":\"Brio Test\",\"album\":\"Slow Evening\",\"duration\":\(seconds),\"suffix\":\"wav\"}" }
        let inside = url.path.hasSuffix("/getAlbumList2.view") ? "\"albumList2\":{\"album\":[{\"id\":\"a\",\"name\":\"Slow Evening\",\"artist\":\"Brio Test\"}]}"
            : url.path.hasSuffix("/getAlbum.view") ? "\"album\":{\"song\":[\(track("one", "Far Tone", 30)),\(track("two", "Near Tone", 40))]}"
            : "\"type\":\"test\""
        let body = Data("{\"subsonic-response\":{\"status\":\"ok\",\(inside)}}".utf8)
        answer(url, 200, ["Content-Type": "application/json", "Content-Length": "\(body.count)"])
        client?.urlProtocol(self, didLoad: body)
        client?.urlProtocolDidFinishLoading(self)
    }

    private func answer(_ url: URL, _ status: Int, _ headers: [String: String]) {
        client?.urlProtocol(self, didReceive: HTTPURLResponse(url: url, statusCode: status, httpVersion: "HTTP/1.1", headerFields: headers)!, cacheStoragePolicy: .notAllowed)
    }

    private func send(_ song: Data, _ id: String, _ url: URL) {
        let from = request.value(forHTTPHeaderField: "Range").flatMap { Int($0.dropFirst("bytes=".count).dropLast()) } ?? 0
        var headers = ["Content-Type": "audio/wav", "Accept-Ranges": "bytes", "Content-Length": "\(song.count - from)"]
        if from > 0 { headers["Content-Range"] = "bytes \(from)-\(song.count - 1)/\(song.count)" }
        answer(url, from > 0 ? 206 : 200, headers)
        var at = from
        let timer = Timer(timeInterval: Self.tick, repeats: true) { [weak self] timer in
            guard let self else { return timer.invalidate() }
            if at > song.count / 3, !Self.dropped {
                Self.dropped = true
                timer.invalidate()
                self.client?.urlProtocol(self, didFailWithError: URLError(.networkConnectionLost))
                return
            }
            let next = min(at + Self.bytesPerTick, song.count)
            self.client?.urlProtocol(self, didLoad: song.subdata(in: at..<next))
            at = next
            if at == song.count { timer.invalidate(); self.client?.urlProtocolDidFinishLoading(self) }
        }
        self.timer = timer
        RunLoop.current.add(timer, forMode: .common)
    }
}

extension URLSessionConfiguration {
    /// Changes places with Apple's own, so what it calls here is Apple's.
    @objc dynamic class func brioTestConfiguration() -> URLSessionConfiguration {
        let made = brioTestConfiguration()
        made.protocolClasses = [TestServer.self] + (made.protocolClasses ?? [])
        return made
    }
}
#endif
