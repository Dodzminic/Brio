#if DEBUG
import AVFoundation
import UIKit

/// Three plain tones made here, so the tests need nobody's music. Not part of the app that goes on a phone.
/// The first is dressed as a listener's own songs are: a name, a record, a cover and words with their times.
enum TestTones {
    private static let folder = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]

    static func write() {
        if !FileManager.default.fileExists(atPath: folder.appendingPathComponent("Broken.mp3").path) {
            for (name, hz, seconds) in [("Brio Test - Tone B", 330, 4), ("Brio Test - Tone C", 440, 20)] {
                try? wave(hz, seconds).write(to: folder.appendingPathComponent(name + ".wav"))
            }
            do { try dressed() } catch { NSLog("Brio test: Tone A stays plain: \(error)"); try? wave(220, 90).write(to: folder.appendingPathComponent("Brio Test - Tone A.wav")) }
            try? Data(words.utf8).write(to: folder.appendingPathComponent("Brio Test - Tone A.lrc"))
            try? Data("not music".utf8).write(to: folder.appendingPathComponent("Broken.mp3"))
        }
    }

    private static func wave(_ hz: Int, _ seconds: Int) -> Data {
        let rate = 44_100
        var data = Data(), second = Data()
        func put<T: FixedWidthInteger>(_ value: T, _ into: inout Data) { withUnsafeBytes(of: value.littleEndian) { into.append(contentsOf: $0) } }
        data.append(contentsOf: "RIFF".utf8); put(UInt32(36 + rate * seconds * 4), &data); data.append(contentsOf: "WAVEfmt ".utf8)
        put(UInt32(16), &data); put(UInt16(1), &data); put(UInt16(2), &data); put(UInt32(rate), &data); put(UInt32(rate * 4), &data); put(UInt16(4), &data); put(UInt16(16), &data)
        data.append(contentsOf: "data".utf8); put(UInt32(rate * seconds * 4), &data)
        // Whole swings per second, so one second can stand after another.
        for i in 0..<rate { let s = Int16(6_000 * sin(2 * .pi * Double(hz * i) / Double(rate))); put(s, &second); put(s, &second) }
        for _ in 0..<seconds { data.append(second) }
        return data
    }

    private static func dressed() throws {
        let away = FileManager.default.temporaryDirectory
        let plain = away.appendingPathComponent("a.wav"), bare = away.appendingPathComponent("a.m4a"), whole = folder.appendingPathComponent("Brio Test - Tone A.m4a")
        try wave(220, 90).write(to: plain)
        try? FileManager.default.removeItem(at: bare)
        try autoreleasepool {
            let from = try AVAudioFile(forReading: plain)
            let to = try AVAudioFile(forWriting: bare, settings: [AVFormatIDKey: kAudioFormatAppleLossless, AVSampleRateKey: 44_100, AVNumberOfChannelsKey: 2, AVEncoderBitDepthHintKey: 16])
            let all = AVAudioPCMBuffer(pcmFormat: from.processingFormat, frameCapacity: AVAudioFrameCount(from.length))!
            try from.read(into: all)
            try to.write(from: all)
        }
        func tag(_ name: AVMetadataIdentifier, _ value: NSCopying & NSObjectProtocol) -> AVMetadataItem {
            let item = AVMutableMetadataItem()
            item.identifier = name
            item.value = value
            item.extendedLanguageTag = "und"
            return item
        }
        guard let export = AVAssetExportSession(asset: AVURLAsset(url: bare), presetName: AVAssetExportPresetPassthrough) else { throw CocoaError(.fileWriteUnknown) }
        export.outputURL = whole
        export.outputFileType = .m4a
        export.metadata = [tag(.commonIdentifierTitle, "Tone A" as NSString), tag(.commonIdentifierArtist, "Brio Test" as NSString), tag(.commonIdentifierAlbumName, "Evening Tones" as NSString), tag(.commonIdentifierArtwork, cover() as NSData)]
        let done = DispatchSemaphore(value: 0)
        export.exportAsynchronously { done.signal() }
        _ = done.wait(timeout: .now() + 15)
        if export.status != .completed { throw export.error ?? CocoaError(.fileWriteUnknown) }
    }

    /// A sun over hills.
    private static func cover() -> Data {
        let size = CGSize(width: 1000, height: 1000), format = UIGraphicsImageRendererFormat()
        format.scale = 1
        return UIGraphicsImageRenderer(size: size, format: format).jpegData(withCompressionQuality: 0.9) { page in
            let colors = [UIColor(red: 0.16, green: 0.29, blue: 0.42, alpha: 1).cgColor, UIColor(red: 0.89, green: 0.52, blue: 0.33, alpha: 1).cgColor]
            page.cgContext.drawLinearGradient(CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors as CFArray, locations: [0, 1])!, start: .zero, end: CGPoint(x: 0, y: 1000), options: [])
            UIColor(red: 0.98, green: 0.87, blue: 0.68, alpha: 1).setFill()
            UIBezierPath(ovalIn: CGRect(x: 330, y: 270, width: 400, height: 400)).fill()
            for (top, dark) in [(620.0, 0.5), (740.0, 0.7), (860.0, 0.85)] {
                UIColor(red: 0.35 * (1 - dark) + 0.06, green: 0.12, blue: 0.2, alpha: dark).setFill()
                let hill = UIBezierPath()
                hill.move(to: CGPoint(x: 0, y: 1000)); hill.addLine(to: CGPoint(x: 0, y: top))
                hill.addCurve(to: CGPoint(x: 1000, y: top + 40), controlPoint1: CGPoint(x: 330, y: top - 130), controlPoint2: CGPoint(x: 640, y: top + 150))
                hill.addLine(to: CGPoint(x: 1000, y: 1000)); hill.close(); hill.fill()
            }
        }
    }

    /// Six seconds a line, a time for every word of the first ones; written for Brio.
    private static let words = (0..<14).map { line -> String in
        func at(_ s: Double) -> String { String(format: "%02d:%05.2f", Int(s) / 60, s.truncatingRemainder(dividingBy: 60)) }
        let text = ["The evening hums a single tone", "It hangs above the hills alone", "The sun goes down behind the wire", "And every window is a fire"][line % 4], start = Double(line) * 6 + 1
        let sung = text.split(separator: " ").enumerated().map { "<\(at(start + Double($0.offset) * 0.7))>\($0.element)" }.joined(separator: " ")
        return "[\(at(start))]" + (line < 10 ? sung : text)
    }.joined(separator: "\n")
}
#endif
