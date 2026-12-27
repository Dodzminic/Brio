import SwiftUI

/// Brio's design values, read from design/brio-tokens.json, the same file Android's copy is tested against.
enum Tokens {
    private static let file: [String: [String: [String: Any]]] = {
        guard let url = Bundle.main.url(forResource: "brio-tokens", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let all = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        else { fatalError("brio-tokens.json is not in the app") }
        return all.compactMapValues { $0 as? [String: [String: Any]] }
    }()

    private static func value(_ group: String, _ name: String) -> Any {
        guard let value = file[group]?[name]?["$value"] else { fatalError("brio-tokens.json has no \(group).\(name)") }
        return value
    }

    static func number(_ group: String, _ name: String) -> CGFloat { CGFloat((value(group, name) as? NSNumber)?.doubleValue ?? 0) }

    static func color(_ name: String) -> Color {
        let hex = UInt32((value("color", name) as? String ?? "").dropFirst(), radix: 16) ?? 0
        return Color(red: Double(hex >> 16 & 255) / 255, green: Double(hex >> 8 & 255) / 255, blue: Double(hex & 255) / 255)
    }

    static let room = color("room"), panel = color("panel"), line = color("line")
    static let ink = color("ink"), quiet = color("ink-quiet"), alert = color("alert")
    static let gutter = number("size", "gutter"), control = number("size", "control")
    static let corner = number("size", "corner"), column = number("size", "column")
}

extension Font {
    /// Inter at a size from the tokens; it grows with the reader's own text size.
    static func brio(_ size: String, medium: Bool = false) -> Font {
        let style: Font.TextStyle = size.hasPrefix("title") ? .largeTitle : size == "body" ? .body : .footnote
        return .custom(medium ? "Inter-Medium" : "Inter-Regular", size: Tokens.number("type", size), relativeTo: style)
    }
}

/// A button as wide as its column: ink for the one thing to do, an outline for the rest.
struct BrioButton: ButtonStyle {
    var main = false
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.brio("body", medium: true))
            .frame(maxWidth: .infinity, minHeight: Tokens.control)
            .foregroundColor(main ? Tokens.room : Tokens.ink)
            .background(RoundedRectangle(cornerRadius: Tokens.corner).fill(main ? Tokens.ink : Tokens.panel))
            .overlay(RoundedRectangle(cornerRadius: Tokens.corner).stroke(main ? .clear : Tokens.line))
            .opacity(configuration.isPressed ? 0.7 : 1)
            .contentShape(Rectangle())
    }
}
