import Foundation
import CryptoKit

// Whitelist learning content. In particular, no preferences, API keys, reviews or private answers.
struct PhoneArchive: Encodable {
    struct Word: Encodable {
        let id: UUID
        let deck, word, phonetic, level, pos, meaning, example, exampleZh, tip: String
        let episodeKey: String?
        let cueIndex: Int?

        init(_ c: Card) {
            id = c.id
            deck = c.deck
            word = c.word
            phonetic = c.phonetic
            level = c.level
            pos = c.pos
            meaning = c.meaning
            example = c.example
            exampleZh = c.exampleZh
            tip = c.tip
            episodeKey = c.episodeKey
            cueIndex = c.cueIndex
        }
    }
    struct Recording: Encodable {
        let key, title, series: String
        let cues: [Cue]
        let translations: [String]
        let terms: [LocalTerm]
        let practice: PracticeSet
        let audioSHA256: String?
    }
    let format = "picwords-sync"
    let version = 1
    let cards: [Word]
    let episodes: [Recording]

    static func build(in directory: URL, cards: [Card], episodes: [Episode], storage: URL) throws -> URL {
        let fm = FileManager.default
        var files = ["manifest.json"]
        var recordings = [Recording]()
        var size = 0
        for (index, item) in episodes.enumerated() {
            try Task.checkCancellation()
            guard item.key.range(of: #"^[A-Za-z0-9_-]{1,128}$"#, options: .regularExpression) != nil else {
                throw ReadingError(message: "节目编号无效。")
            }
            var digest: String?
            // Android already bundles the same three immutable recordings.
            if item.audio == "audio.mp3" {
                let source = storage.appendingPathComponent(item.key).appendingPathComponent("audio.mp3")
                let name = "audio-\(index).mp3"
                let copy = directory.appendingPathComponent(name)
                try fm.copyItem(at: source, to: copy)
                let handle = try FileHandle(forReadingFrom: copy)
                defer { try? handle.close() }
                var hash = SHA256()
                while let bytes = try handle.read(upToCount: 1024 * 1024), !bytes.isEmpty {
                    try Task.checkCancellation()
                    size += bytes.count
                    guard size <= 1_900_000_000 else { throw ReadingError(message: "音频总量较大，请分批选择节目。") }
                    hash.update(data: bytes)
                }
                digest = hash.finalize().map { String(format: "%02x", $0) }.joined()
                files.append(name)
            }
            let zh = storage.appendingPathComponent(item.key + ".zh.json")
            let translations = fm.fileExists(atPath: zh.path) ? try JSONDecoder().decode([String].self, from: Data(contentsOf: zh)) : []
            guard translations.isEmpty || translations.count == item.cues.count else {
                throw ReadingError(message: "《\(item.title)》的翻译与字幕行数不一致。")
            }
            let terms = item.terms()
            recordings.append(Recording(key: item.key, title: item.title, series: item.series, cues: item.cues,
                translations: translations, terms: terms, practice: PracticeSet.build(item, terms), audioSHA256: digest))
        }
        let data = try JSONEncoder().encode(PhoneArchive(cards: cards.map(Word.init), episodes: recordings))
        guard data.count <= 16 * 1024 * 1024 else { throw ReadingError(message: "字幕或词书较大，请分批同步。") }
        try data.write(to: directory.appendingPathComponent(files[0]))
        let process = Process()
        process.executableURL = URL(fileURLWithPath: "/usr/bin/zip")
        process.currentDirectoryURL = directory
        process.arguments = ["-0", "-q", "-X", "Vocabulary.zip"] + files
        try process.run()
        process.waitUntilExit()
        guard process.terminationStatus == 0 else { throw ReadingError(message: "无法创建同步包，请检查剩余磁盘空间。") }
        for name in files { try? fm.removeItem(at: directory.appendingPathComponent(name)) }
        return directory.appendingPathComponent("Vocabulary.zip")
    }
}
