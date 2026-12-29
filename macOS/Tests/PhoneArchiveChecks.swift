import Foundation

@main struct PhoneArchiveChecks {
    @MainActor static func main() throws {
        let fm = FileManager.default
        let dir = URL(fileURLWithPath: CommandLine.arguments[1], isDirectory: true)
        try fm.createDirectory(at: dir, withIntermediateDirectories: true, attributes: [.posixPermissions: 0o700])
        let app = Store(preview: false)
        let player = ListeningPlayer()
        precondition(app.loadFailure == nil)
        let output = try PhoneArchive.build(in: dir, cards: app.data.cards, episodes: player.episodes, storage: player.storage)
        print("Exported", player.episodes.count, "episodes and", app.data.cards.count, "cards to", output.lastPathComponent)
    }
}
