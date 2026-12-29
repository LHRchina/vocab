import AppKit

/// Pictures drawn for the user's own words live next to the collection; bundled SVGs stay inside the app bundle.
enum IllustrationStore {
    static let directory = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        .appendingPathComponent("com.picwords.vocabulary.mac/Illustrations", isDirectory: true)
    private static let cache = NSCache<NSURL, NSImage>()

    static func isStored(_ name: String) -> Bool { name.hasPrefix("img-") && name.hasSuffix(".jpg") }

    /// Where a card's picture is: the store first, then a bundled illustration.
    static func url(for name: String) -> URL? {
        guard !name.isEmpty else { return nil }
        if isStored(name) {
            let own = directory.appendingPathComponent(name)
            return FileManager.default.fileExists(atPath: own.path) ? own : nil
        }
        return Bundle.main.url(forResource: name, withExtension: "svg", subdirectory: "illustrations")
    }

    /// Moves a finished picture into the store and returns the name saved on the card.
    static func install(_ file: URL) throws -> String {
        guard let data = try? Data(contentsOf: file), 1024...12_000_000 ~= data.count,
              let image = NSImage(contentsOf: file), image.size.width >= 64, image.size.height >= 64 else {
            throw ReadingError(message: "生成的插图无法识别，请重试。")
        }
        let name = "img-" + UUID().uuidString + ".jpg"
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try FileManager.default.moveItem(at: file, to: directory.appendingPathComponent(name))
        return name
    }

    /// Removes a stored picture; bundled illustrations are left alone.
    static func delete(_ name: String) {
        guard isStored(name) else { return }
        try? FileManager.default.removeItem(at: directory.appendingPathComponent(name))
    }

    static func image(at url: URL) -> NSImage? {
        if let hit = cache.object(forKey: url as NSURL) { return hit }
        guard let image = NSImage(contentsOf: url) else { return nil }
        cache.setObject(image, forKey: url as NSURL)
        return image
    }
}
