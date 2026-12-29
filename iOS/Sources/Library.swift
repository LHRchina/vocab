import Foundation
import CryptoKit

let bundledKeys = ["bbc_news_20261203", "ft_cognition", "podcast_p01"]
let resources = Bundle.main.bundleURL.appendingPathComponent("Resources")
let storage = URL.applicationSupportDirectory.appendingPathComponent("PicWords")

struct Lesson: Identifiable, Codable {
    var episode: Episode
    var translations: [String]
    var terms: [LocalTerm]
    var practice: PracticeSet
    var id: String { episode.key }
    var url: URL {
        if bundledKeys.contains(id) { return resources.appendingPathComponent("episodes/\(id).mp3") }
        return storage.appendingPathComponent(episode.audio)
    }
    init(_ e: Episode) {
        episode = e
        translations = []
        terms = e.terms()
        practice = PracticeSet.build(e, terms)
    }
}

struct Library: Codable {
    var words: CollectionData
    var lessons: [Lesson]
    var mapped = [UUID: UUID]()
    var deckLinks = [String: String]()
    var durations = [Date: Double]()

    static func seed(_ root: URL = resources) throws -> Library {
        var data = try CollectionData.seed(root.appendingPathComponent("vocab.json"))
        data.readWord = true
        let lessons = try bundledKeys.map { key in
            Lesson(try JSONDecoder().decode(Episode.self, from: Data(contentsOf: root.appendingPathComponent("episodes/\(key).json"))))
        }
        var library = Library(words: data, lessons: lessons)
        for item in lessons {
            if let key = item.episode.deckKey, let name = data.decks.first(where: {
                $0.lowercased().contains(key.replacingOccurrences(of: "podcast_", with: "")) ||
                (key == "ft_cognition" && $0.contains("金融时报"))
            }) { library.deckLinks[item.id] = name }
        }
        return library
    }

    mutating func restore(_ bundled: Library) {
        for c in bundled.words.cards where !words.cards.contains(where: { $0.deck == c.deck && $0.word.lowercased() == c.word.lowercased() }) {
            saveCard(c)
        }
        for item in bundled.lessons where !lessons.contains(where: { $0.id == item.id }) {
            lessons.append(item)
        }
        deckLinks.merge(bundled.deckLinks) { current, _ in current }
    }

    mutating func saveCard(_ c: Card) {
        if !words.decks.contains(c.deck) { words.decks.append(c.deck) }
        if let i = words.cards.firstIndex(where: { $0.id == c.id }) {
            words.cards[i] = c
        } else { words.cards.append(c) }
    }

    mutating func reset(deck: String? = nil, id: UUID? = nil) {
        for i in words.cards.indices where (deck == nil || words.cards[i].deck == deck) && (id == nil || words.cards[i].id == id) {
            words.cards[i].progress = Progress()
        }
    }

    mutating func rename(_ old: String, _ new: String) {
        guard !new.isEmpty, !words.decks.contains(new), let at = words.decks.firstIndex(of: old) else { return }
        words.decks[at] = new
        for i in words.cards.indices where words.cards[i].deck == old { words.cards[i].deck = new }
        deckLinks = deckLinks.mapValues { $0 == old ? new : $0 }
    }

    mutating func merge(_ pack: TransferPackage) -> Int {
        var added = 0
        for w in pack.cards {
            let local = mapped[w.id] ?? w.id
            let prior = words.cards.first { $0.id == local } ?? words.cards.first {
                $0.deck == w.deck && $0.word.clean.lowercased() == w.word.clean.lowercased()
            }
            var c = prior ?? Card(id: w.id, deck: w.deck)
            if prior == nil { added += 1 }
            mapped[w.id] = c.id
            c.word = w.word
            c.phonetic = w.phonetic
            c.level = w.level
            c.pos = w.pos
            c.meaning = w.meaning
            c.tip = w.tip
            c.example = w.example
            c.exampleZh = w.exampleZh
            c.episodeKey = w.episodeKey
            c.cueIndex = w.cueIndex
            if let key = w.episodeKey { deckLinks[key] = c.deck }
            saveCard(c)
        }
        for item in pack.episodes {
            let e = Episode(key: item.key, title: item.title, series: item.series,
                            audio: item.audioSHA256.map { $0 + ".mp3" } ?? "", deckKey: nil, cues: item.cues)
            var lesson = Lesson(e)
            lesson.terms = item.terms
            lesson.practice = item.practice
            lesson.translations = item.translations
            if let i = lessons.firstIndex(where: { $0.id == item.key }) {
                let prior = lessons[i]
                if prior.translations.count == prior.episode.cues.count {
                    if lesson.translations.isEmpty { lesson.translations = Array(repeating: "", count: e.cues.count) }
                    for n in e.cues.indices where lesson.translations[n].isEmpty && prior.episode.cues.indices.contains(n) &&
                        prior.episode.cues[n].text == e.cues[n].text { lesson.translations[n] = prior.translations[n] }
                }
                lessons[i] = lesson
            } else { lessons.insert(lesson, at: 0) }
        }
        return added
    }
}

struct TransferPackage: Decodable {
    struct Word: Decodable {
        let id: UUID
        let deck, word, phonetic, level, pos, meaning, example, exampleZh, tip: String
        let episodeKey: String?
        let cueIndex: Int?
    }
    struct Item: Decodable {
        let key, title, series: String
        let cues: [Cue]
        let translations: [String]
        let terms: [LocalTerm]
        let practice: PracticeSet
        let audioSHA256: String?
    }
    let format: String
    let version: Int
    let cards: [Word]
    let episodes: [Item]

    static let invalid = ReadingError(message: "同步包不完整或格式不匹配，请从 Mac 重新导出。")

    // The Mac exporter uses ZIP STORE. Read only named files, never paths from ZIP headers.
    static func unpack(_ file: URL, to folder: URL) throws -> Self {
        let handle = try FileHandle(forReadingFrom: file)
        defer { try? handle.close() }
        func read(_ count: Int) throws -> Data {
            guard let d = try handle.read(upToCount: count), d.count == count else { throw invalid }
            return d
        }
        func header(_ name: String, _ limit: Int) throws -> (Int, UInt32) {
            let h = try read(30)
            func u16(_ i: Int) -> Int { Int(h[i]) + Int(h[i+1]) * 256 }
            func u32(_ i: Int) -> Int { u16(i) + 65536 * u16(i+2) }
            let size = u32(18)
            guard u32(0) == 0x04034b50, u16(6) & 9 == 0, u16(8) == 0, size > 0, size <= limit,
                  u32(22) == size, u16(26) == name.utf8.count, try read(u16(26)) == Data(name.utf8) else { throw invalid }
            if u16(28) > 0 { _ = try read(u16(28)) }
            return (size, UInt32(u32(14)))
        }
        let (length, crc) = try header("manifest.json", 16 * 1024 * 1024)
        let bytes = try read(length)
        guard bytes.withUnsafeBytes({ buffer in
            UInt32(crc32(0, buffer.bindMemory(to: UInt8.self).baseAddress, UInt32(length)))
        }) == crc else { throw invalid }
        let pack = try JSONDecoder().decode(Self.self, from: bytes)
        guard pack.version == 1, pack.format == "picwords-sync", !pack.cards.isEmpty || !pack.episodes.isEmpty,
              Set(pack.episodes.map(\.key)).count == pack.episodes.count, Set(pack.cards.map(\.id)).count == pack.cards.count,
              pack.cards.allSatisfy({ !$0.word.clean.isEmpty && !$0.deck.clean.isEmpty }) else { throw invalid }
        var available = 1_900_000_000
        var entries = 1
        for (i, e) in pack.episodes.enumerated() {
            try Task.checkCancellation()
            let ix = e.cues.indices
            guard e.key.wholeMatch(of: /[a-zA-Z0-9_-]{1,128}/) != nil, !e.title.clean.isEmpty, !ix.isEmpty,
                  zip(e.cues, e.cues.dropFirst()).allSatisfy({ $0.start <= $1.start }),
                  e.cues.allSatisfy({ $0.end < 604800 }),
                  e.translations.isEmpty || e.translations.count == e.cues.count,
                  e.terms.allSatisfy({ ix.contains($0.index) && $0.count > 0 }),
                  (e.practice.before + e.practice.after).allSatisfy({ $0.cue.map(ix.contains) ?? true })
            else { throw invalid }
            guard let digest = e.audioSHA256 else {
                guard bundledKeys.contains(e.key) else { throw invalid }
                continue
            }
            guard !bundledKeys.contains(e.key), digest.wholeMatch(of: /[a-f0-9]{64}/) != nil else { throw invalid }
            let (size, _) = try header("audio-\(i).mp3", available)
            available -= size
            entries += 1
            let dest = folder.appendingPathComponent(digest + ".mp3")
            var hash = SHA256()
            var left = size
            let needed = !FileManager.default.fileExists(atPath: dest.path)
            if needed { try Data().write(to: dest) }
            let output = needed ? try FileHandle(forWritingTo: dest) : nil
            defer { try? output?.close() }
            while left > 0 {
                try Task.checkCancellation()
                let part = try read(min(left, 512 * 1024))
                hash.update(data: part)
                try output?.write(contentsOf: part)
                left -= part.count
            }
            guard hex(hash.finalize()) == digest else { throw invalid }
        }
        let offset = try handle.offset()
        let end = try handle.seekToEnd()
        guard end >= offset + 46 + 22 else { throw invalid }
        try handle.seek(toOffset: end - 22)
        let footer = try read(22)
        guard footer.prefix(4) == Data([80,75,5,6]), Int(footer[10]) + Int(footer[11]) * 256 == entries else { throw invalid }
        return pack
    }
}
import zlib
func hex(_ data: SHA256.Digest) -> String { data.map { String(format: "%02x", $0) }.joined() }


extension Cue {
    static func parse(_ raw: String, duration: Double) throws -> [Cue] {
        if let timed = try? subtitles(raw) { return timed }
        var lines = [(Double, String)]()
        for line in raw.components(separatedBy: .newlines) {
            let times = line.matches(of: /(?:^|\[|\()(?:(\d{1,2}):)?(\d{1,3}):(\d{2})(?:[.,](\d{1,3}))?[\]\)]?/)
            guard let last = times.last else { continue }
            let text = String(line[last.range.upperBound...]).clean
            if text.isEmpty { continue }
            for m in times {
                let hours = Double(m.1 ?? "0") ?? 0
                let minutes = Double(m.2) ?? 0
                let seconds = Double(m.3) ?? 0
                let fraction = Double("0." + String(m.4 ?? "0")) ?? 0
                let start = hours*3600 + minutes*60 + seconds + fraction
                if start < duration && seconds < 60 { lines.append((start,text)) }
            }
        }
        lines.sort { $0.0 < $1.0 }
        let cues = lines.indices.compactMap { i -> Cue? in
            let end = i+1 < lines.count ? lines[i+1].0 : duration
            return try? Cue(start: lines[i].0,end: end,speaker: "",text: lines[i].1)
        }
        guard !cues.isEmpty else { throw TranscriptError.invalidCue }
        return cues
    }
}

