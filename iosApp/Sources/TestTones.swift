#if DEBUG
import Foundation

/// Three plain tones made here, so the tests need nobody's music. Not part of the app that goes on a phone.
enum TestTones {
    static func write() {
        let folder = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        for (name, hz, seconds) in [("Brio Test - Tone A", 220.0, 20), ("Brio Test - Tone B", 330.0, 4), ("Brio Test - Tone C", 440.0, 20)] {
            let rate = 44_100, count = rate * seconds
            var data = Data()
            func put<T: FixedWidthInteger>(_ value: T) { withUnsafeBytes(of: value.littleEndian) { data.append(contentsOf: $0) } }
            data.append(contentsOf: "RIFF".utf8); put(UInt32(36 + count * 4)); data.append(contentsOf: "WAVEfmt ".utf8)
            put(UInt32(16)); put(UInt16(1)); put(UInt16(2)); put(UInt32(rate)); put(UInt32(rate * 4)); put(UInt16(4)); put(UInt16(16))
            data.append(contentsOf: "data".utf8); put(UInt32(count * 4))
            for i in 0..<count { let s = Int16(6_000 * sin(2 * .pi * hz * Double(i) / Double(rate))); put(s); put(s) }
            try? data.write(to: folder.appendingPathComponent(name + ".wav"))
        }
        try? Data("not music".utf8).write(to: folder.appendingPathComponent("Broken.mp3"))
    }
}
#endif
