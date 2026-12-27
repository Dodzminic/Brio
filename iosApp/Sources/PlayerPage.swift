import AVKit
import BrioKit
import SwiftUI

private struct Key: View {
    let icon: String, says: String
    var size: CGFloat = 20, on = false
    let act: () -> Void
    var body: some View {
        Button(action: act) {
            Image(systemName: icon).font(.system(size: size)).foregroundColor(on ? Tokens.room : Tokens.ink)
                .frame(width: Tokens.control, height: Tokens.control)
                .background(RoundedRectangle(cornerRadius: Tokens.corner).fill(on ? Tokens.ink : .clear))
        }
        .accessibilityLabel(says)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// The player at the foot of a narrow screen.
struct PlayerFoot: View {
    @EnvironmentObject private var store: Store
    let open: () -> Void
    var body: some View {
        if let player = store.player, let track = player.track {
            HStack(spacing: 14) {
                Button(action: open) {
                    HStack(spacing: 14) {
                        Cover(path: track.cover).frame(width: 48)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(track.title).font(.brio("body", medium: true)).foregroundColor(Tokens.ink).lineLimit(1)
                            Text(player.problem ?? track.artist).font(.brio("small")).foregroundColor(player.problem == nil ? Tokens.quiet : Tokens.alert).lineLimit(1)
                        }
                        Spacer(minLength: 0)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain).accessibilityIdentifier("open-player")
                Key(icon: player.playing ? "pause.fill" : "play.fill", says: player.playing ? "Pause" : "Play", size: 24) { BrioApp.shared.toggle() }
            }
            .padding(.leading, 14).padding(.vertical, 8)
            .background(Tokens.panel.ignoresSafeArea(edges: .bottom))
            .overlay(alignment: .top) { Rectangle().fill(Tokens.line).frame(height: 1) }
        }
    }
}

struct PlayerPage: View {
    private enum Panel: String, Identifiable { case tone, queue; var id: String { rawValue } }
    @EnvironmentObject private var store: Store
    @State private var panel: Panel?
    @State private var deck = false

    var body: some View {
        if let player = store.player, let track = player.track {
            ScrollView {
                VStack(spacing: 20) {
                    Cover(path: track.cover).frame(maxWidth: 340)
                    VStack(spacing: 4) {
                        Text(track.title).font(.brio("title-short", medium: true)).foregroundColor(Tokens.ink).lineLimit(2).multilineTextAlignment(.center).accessibilityIdentifier("now-title")
                        Text([track.artist, track.album].filter { !$0.isEmpty }.joined(separator: ", ")).font(.brio("body")).foregroundColor(Tokens.quiet).lineLimit(1)
                    }
                    if let problem = player.problem { Text(problem).font(.brio("small")).foregroundColor(Tokens.alert).multilineTextAlignment(.center) }
                    SeekBar(length: track.seconds, playing: player.playing)
                    HStack {
                        Key(icon: "backward.fill", says: "Previous", size: 26) { BrioApp.shared.previous() }
                        Spacer()
                        Key(icon: player.playing ? "pause.fill" : "play.fill", says: player.playing ? "Pause" : "Play", size: 40) { BrioApp.shared.toggle() }
                        Spacer()
                        Key(icon: "forward.fill", says: "Next", size: 26) { BrioApp.shared.next() }.disabled(!player.hasNext).opacity(player.hasNext ? 1 : 0.35)
                    }
                    .frame(maxWidth: 300)
                    Button("Open the cassette deck") { deck = true }.buttonStyle(BrioButton(main: true))
                    HStack(spacing: 0) {
                        Key(icon: "shuffle", says: "Shuffle", on: player.shuffle) { BrioApp.shared.setShuffle(on: !player.shuffle) }
                        Spacer(minLength: 0)
                        Key(icon: player.repeatMode == 1 ? "repeat.1" : "repeat", says: ["Repeat is off", "Repeating this song", "Repeating everything"][Int(player.repeatMode)], on: player.repeatMode != 0) {
                            BrioApp.shared.setRepeat(mode: [2, 0, 1][Int(player.repeatMode)])
                        }
                        Spacer(minLength: 0)
                        Key(icon: player.liked ? "heart.fill" : "heart", says: player.liked ? "Remove from favorites" : "Add to favorites") { BrioApp.shared.like() }
                        Spacer(minLength: 0)
                        Key(icon: "slider.vertical.3", says: "Tone", on: player.bass != 0 || player.mid != 0 || player.treble != 0) { panel = .tone }
                        Spacer(minLength: 0)
                        Key(icon: "list.bullet", says: "Queue") { panel = .queue }
                    }
                }
                .frame(maxWidth: Tokens.column)
                .padding(Tokens.gutter)
                .frame(maxWidth: .infinity)
            }
            .sheet(item: $panel) { if $0 == .tone { TonePage() } else { QueuePage() } }
            .fullScreenCover(isPresented: $deck) { CassettePage { deck = false } }
        }
    }
}

/// Asks where the song is while it plays, four times a second as the engine itself reports it.
private struct SeekBar: View {
    let length: Double, playing: Bool
    @State private var held: Double? = nil
    var body: some View {
        TimelineView(.periodic(from: .now, by: playing ? 0.25 : 1)) { _ in
            let at = held ?? BrioApp.shared.seconds()
            VStack(spacing: 2) {
                Slider(value: Binding(get: { min(at, length) }, set: { held = $0 }), in: 0...max(length, 1)) { editing in
                    if !editing, let to = held { BrioApp.shared.seekSeconds(seconds: to); held = nil }
                }
                .accessibilityLabel("Position").accessibilityValue("\(clock(at)) of \(clock(length))")
                HStack {
                    Text(clock(at)).accessibilityIdentifier("elapsed")
                    Spacer()
                    Text(clock(length))
                }
                .font(.brio("small").monospacedDigit()).foregroundColor(Tokens.quiet)
            }
        }
    }
}

struct TonePage: View {
    @EnvironmentObject private var store: Store
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                Text("Tone").font(.brio("title-short", medium: true)).foregroundColor(Tokens.ink).accessibilityAddTraits(.isHeader)
                if let now = store.player {
                    knob("Bass", now.bass) { BrioApp.shared.setTone(bass: $0, mid: now.mid, treble: now.treble) }
                    knob("Mid", now.mid) { BrioApp.shared.setTone(bass: now.bass, mid: $0, treble: now.treble) }
                    knob("Treble", now.treble) { BrioApp.shared.setTone(bass: now.bass, mid: now.mid, treble: $0) }
                }
                Text("A boost turns the whole song down by as much, so that it stays clean.").font(.brio("small")).foregroundColor(Tokens.quiet)
                ForEach(Array(BrioApp.shared.tonePresets.enumerated()), id: \.offset) { at, name in
                    Button(name) { BrioApp.shared.tonePreset(at: Int32(at)) }.buttonStyle(BrioButton())
                }
            }
            .frame(maxWidth: Tokens.column).padding(Tokens.gutter).frame(maxWidth: .infinity)
        }
        .background(Tokens.panel.ignoresSafeArea())
        .presentationDetents([.medium, .large])
    }

    private func knob(_ name: String, _ db: Float, set: @escaping (Float) -> Void) -> some View {
        let reach = BrioApp.shared.toneRange
        let said = (db > 0 ? "+" : "") + String(format: "%.1f dB", db)
        return VStack(spacing: 4) {
            HStack { Text(name); Spacer(); Text(said).monospacedDigit() }.font(.brio("body")).foregroundColor(Tokens.ink)
            Slider(value: Binding(get: { db }, set: set), in: -reach...reach, step: BrioApp.shared.toneStep).accessibilityLabel(name).accessibilityValue(said)
        }
    }
}

struct QueuePage: View {
    @EnvironmentObject private var store: Store
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                Text("Queue").font(.brio("title-short", medium: true)).foregroundColor(Tokens.ink).padding(.bottom, 14).accessibilityAddTraits(.isHeader)
                ForEach(Array((store.player?.queue ?? []).enumerated()), id: \.element.id) { at, track in
                    Button { BrioApp.shared.jump(to: Int32(at)); dismiss() } label: { TrackRow(track: track, current: at == Int(store.player?.index ?? -1)) }.buttonStyle(.plain)
                }
            }
            .padding(Tokens.gutter)
        }
        .background(Tokens.panel.ignoresSafeArea())
    }
}

/// Brio's Signature cassette deck, the same one as on Windows and Android.
struct CassettePage: View {
    let close: () -> Void
    @State private var tone = false
    var body: some View {
        Deck(close: close) { tone = true }
            .ignoresSafeArea()
            .background(Tokens.room.ignoresSafeArea())
            .overlay(alignment: .topTrailing) {
                Button(action: close) { Image(systemName: "xmark").frame(width: 44, height: 44) }.foregroundColor(Tokens.ink).accessibilityLabel("Close the cassette deck")
            }
            .statusBarHidden()
            .persistentSystemOverlays(.hidden)
            .sheet(isPresented: $tone) { TonePage() }
            .onAppear { Orientation.lie(true); BrioApp.shared.cassetteShown(shown: true) }
            .onDisappear { Orientation.lie(false); BrioApp.shared.cassetteShown(shown: false) }
    }

    private struct Deck: UIViewControllerRepresentable {
        let close: () -> Void, more: () -> Void
        func makeUIViewController(context: Context) -> UIViewController { BrioApp.shared.cassette(onClose: close, onMore: more, onOutput: { chooseOutput() }) }
        func updateUIViewController(_ controller: UIViewController, context: Context) {}
    }
}

/// Apple's own list of speakers and headphones. It has no other way to be opened than its button.
@MainActor private func chooseOutput() {
    let picker = AVRoutePickerView()
    for case let button as UIButton in picker.subviews { button.sendActions(for: .touchUpInside) }
}
