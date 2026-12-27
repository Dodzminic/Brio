import BrioKit
import SwiftUI
import UniformTypeIdentifiers

extension Track: Identifiable {}

func clock(_ seconds: Double) -> String {
    let whole = Int(max(0, seconds))
    return "\(whole / 60):" + String(format: "%02d", whole % 60)
}

struct Cover: View {
    let path: String?
    var body: some View {
        RoundedRectangle(cornerRadius: Tokens.corner).fill(Tokens.panel)
            .overlay {
                if let path, let image = UIImage(contentsOfFile: path) { Image(uiImage: image).resizable().scaledToFill() }
                else { Image(systemName: "music.note").foregroundColor(Tokens.quiet) }
            }
            .aspectRatio(1, contentMode: .fit)
            .clipShape(RoundedRectangle(cornerRadius: Tokens.corner))
            .accessibilityHidden(true)
    }
}

struct TrackRow: View {
    let track: Track
    var current = false
    var body: some View {
        HStack(spacing: 14) {
            Cover(path: track.cover).frame(width: 48)
            VStack(alignment: .leading, spacing: 2) {
                Text(track.title).font(.brio("body", medium: current)).foregroundColor(Tokens.ink).lineLimit(1)
                if !track.artist.isEmpty { Text(track.artist).font(.brio("small")).foregroundColor(Tokens.quiet).lineLimit(1) }
            }
            Spacer(minLength: 8)
            if current { Image(systemName: "speaker.wave.2.fill").foregroundColor(Tokens.ink).accessibilityLabel("Current song") }
            Text(clock(track.seconds)).font(.brio("small").monospacedDigit()).foregroundColor(Tokens.quiet)
        }
        .padding(.vertical, 6)
        .contentShape(Rectangle())
    }
}

struct LibraryPage: View {
    @EnvironmentObject private var store: Store
    @State private var choosing = false
    @State private var about = false

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .firstTextBaseline) {
                    Text("Your music").font(.brio("title-short", medium: true)).foregroundColor(Tokens.ink).accessibilityAddTraits(.isHeader)
                    Spacer()
                    Button { about = true } label: { Image(systemName: "info.circle").frame(width: 44, height: 44) }.accessibilityLabel("About Brio")
                }
                .padding(.top, Tokens.gutter)
                Button("Add music") { choosing = true }.buttonStyle(BrioButton(main: tracks.isEmpty)).padding(.vertical, 18)
                if tracks.isEmpty {
                    Text(store.library?.reading == true ? "Reading your music…" : "Brio plays music files that are on this device. Add some here, or put them in Brio's folder in the Files app.")
                        .font(.brio("body")).foregroundColor(Tokens.quiet)
                }
                ForEach(Array(tracks.enumerated()), id: \.element.id) { at, track in
                    Button { BrioApp.shared.playLibrary(at: Int32(at)) } label: { TrackRow(track: track) }
                        .buttonStyle(.plain)
                        .contextMenu {
                            Button("Play next") { BrioApp.shared.playNext(id: track.id) }
                            Button("Add to queue") { BrioApp.shared.playLast(id: track.id) }
                        }
                }
                if let unread = store.library?.unread, unread > 0 {
                    Text(unread == 1 ? "1 file could not be read and is left out." : "\(unread) files could not be read and are left out.").font(.brio("small")).foregroundColor(Tokens.alert).padding(.top, 14)
                }
            }
            .padding(.horizontal, Tokens.gutter)
            .padding(.bottom, Tokens.gutter)
        }
        .refreshable { BrioApp.shared.rescan() }
        .fileImporter(isPresented: $choosing, allowedContentTypes: [.audio], allowsMultipleSelection: true) { chosen in
            if case .success(let urls) = chosen { BrioApp.shared.add(urls: urls) }
        }
        .sheet(isPresented: $about) { AboutPage() }
    }

    private var tracks: [Track] { store.library?.tracks ?? [] }
}

struct AboutPage: View {
    private func text(_ name: String) -> String {
        Bundle.main.url(forResource: name, withExtension: nil).flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? ""
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text("Brio for iPhone and iPad, an early trial that plays your own files.")
                    Link("Source code", destination: URL(string: "https://github.com/Dodzminic/Brio")!)
                    Text("Brio is free software under the GNU GPL 3.0. It is made from ReChord by dabestakoh, which is made from BitChord by Kushagra Singh and contributors. How sound sessions behave on iPhones was learned from the BitChord app for Apple devices by bagumamartin.")
                }
                Section {
                    ForEach(["LICENSE", "NOTICE", "Inter-OFL.txt"], id: \.self) { name in
                        NavigationLink(name) { ScrollView { Text(text(name)).font(.footnote.monospaced()).padding() } }
                    }
                }
            }
            .navigationTitle("About Brio")
        }
    }
}
