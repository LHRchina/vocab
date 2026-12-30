import SwiftUI
import AVFoundation

@main struct Smoke {
    @MainActor static func main() throws {
        let app = NSApplication.shared
        app.setActivationPolicy(.accessory)
        app.finishLaunching()
        // Only write display preferences in the isolated smoke-test bundle.
        precondition(Bundle.main.bundleIdentifier == "com.picwords.vocabulary.mac.smoke")
        let style = SubtitleStyle()
        style.reset()
        defer { style.reset() }
        let resources = Bundle.main.resourceURL!
        let s = Store(preview: true)
        precondition(s.loadFailure == nil && s.data.cards.count >= 67)
        for card in s.data.cards where !card.illustration.isEmpty {
            let art = resources.appendingPathComponent("illustrations/\(card.illustration).svg")
            precondition(NSImage(contentsOf: art) != nil, "Missing illustration \(card.word)")
        }
        let files = try FileManager.default.contentsOfDirectory(at: resources.appendingPathComponent("episodes"), includingPropertiesForKeys: nil)
        let audio = files.filter { $0.pathExtension == "mp3" }
        precondition(audio.count == 3)
        for f in audio {
            let player = try AVAudioPlayer(contentsOf: f)
            precondition(player.duration > 60)
            print(f.lastPathComponent, Int(player.duration), "seconds")
        }
        let window = NSWindow(contentRect: NSRect(x: 0, y: 0, width: 1120, height: 780),
                              styleMask: [.borderless], backing: .buffered, defer: false)
        let view = NSHostingView(rootView: Root().environmentObject(s).frame(width: 1120, height: 780))
        window.contentView = view
        window.setContentSize(NSSize(width: 1120, height: 780))
        // A launch from Finder has no explicit output directory.
        let out = CommandLine.arguments.dropFirst().first.map { URL(fileURLWithPath: $0, isDirectory: true) }
            ?? Bundle.main.bundleURL.deletingLastPathComponent().appendingPathComponent("smoke", isDirectory: true)
        try FileManager.default.createDirectory(at: out, withIntermediateDirectories: true)
        for (name, page) in [("study", Page.study), ("answer", .study), ("library", .library), ("stats", .stats), ("listen", .listen), ("listen-large", .listen), ("listen-reset", .listen)] {
            if name == "listen-large" {
                style.currentSize = 36
                style.currentColor = .teal
                style.otherSize = 18
                style.otherColor = .blue
                let saved = SubtitleStyle()
                precondition(saved.size(active: true) == 36 && saved.size(active: false) == 18)
                precondition(saved.currentColor == .teal && saved.otherColor == .blue)
            } else if name == "listen-reset" {
                style.reset()
                let saved = SubtitleStyle()
                precondition(saved.currentSize == 15 && saved.otherSize == 15)
                precondition(saved.currentColor == .violet && saved.otherColor == .ink)
            }
            s.navigate(page)
            s.revealed = name == "answer"
            view.layoutSubtreeIfNeeded()
            RunLoop.main.run(until: Date().addingTimeInterval(0.2))
            view.displayIfNeeded()
            guard let rep = view.bitmapImageRepForCachingDisplay(in: view.bounds) else { fatalError("No display") }
            view.cacheDisplay(in: view.bounds, to: rep)
            try rep.representation(using: .png, properties: [:])!.write(to: out.appendingPathComponent(name + ".png"))
            print(name, view.bounds.size)
        }
        print("Native views and media OK")
    }
}
