import Foundation

extension String {
    var clean: String { trimmingCharacters(in: .whitespacesAndNewlines) }
    var plain: String { replacingOccurrences(of: "<b>", with: "").replacingOccurrences(of: "</b>", with: "") }
}

enum Grade: Int, CaseIterable, Codable {
    case again = 1, hard, good, easy
    var label: String { ["重来", "困难", "良好", "简单"][rawValue - 1] }
}

struct Progress: Codable, Equatable {
    enum Phase: String, Codable, CaseIterable { case fresh = "新词", learning = "学习中", review = "复习", relearn = "重新学习" }
    var phase = Phase.fresh
    var step = 0, days = 0, reps = 0, lapses = 0
    var ease = 2.5
    var due = Date.distantPast

    static func day(_ now: Date, offset: Int = 0, calendar c: Calendar = .current) -> Date {
        let today = c.startOfDay(for: now)
        let delta = c.component(.hour, from: now) < 4 ? -1 : 0
        let date = c.date(byAdding: .day, value: offset + delta, to: today)!
        return c.date(bySettingHour: 4, minute: 0, second: 0, of: date)!
    }

    func next(_ grade: Grade, at now: Date) -> (progress: Progress, label: String) {
        var p = self
        p.reps += 1
        var minutes = 0.0
        switch phase {
        case .fresh, .learning:
            p.phase = .learning
            switch grade {
            case .again: p.step = 0; minutes = 1
            case .hard: minutes = step == 0 ? 1 : 5.5
            case .good where step == 0: p.step = 1; minutes = 10
            case .good: p.phase = .review; p.days = 1
            case .easy: p.phase = .review; p.days = 4; p.ease += 0.15
            }
        case .review:
            switch grade {
            case .again:
                p.lapses += 1; p.ease -= 0.2; p.phase = .relearn
                p.days = 1; p.step = 0; minutes = 10
            case .hard: p.days = Int((Double(days) * 1.2).rounded()); p.ease -= 0.15
            case .good: p.days = Int((Double(days) * ease).rounded())
            case .easy: p.days = Int((Double(days) * ease * 1.3).rounded()); p.ease += 0.15
            }
        case .relearn:
            switch grade {
            case .again, .hard: minutes = 10
            case .good: p.phase = .review
            case .easy: p.phase = .review; p.ease += 0.15; p.days = Int((Double(days) * 1.3).rounded())
            }
        }
        p.ease = max(1.3, p.ease)
        if minutes > 0 {
            p.due = now.addingTimeInterval(minutes * 60)
            return (p, minutes == 5.5 ? "5 分 30 秒" : "\(Int(minutes)) 分钟")
        }
        p.days = min(365, max(1, p.days))
        p.due = Self.day(now, offset: p.days)
        return (p, "\(p.days) 天")
    }
}

struct Card: Identifiable, Codable {
    var id = UUID()
    var deck: String
    var word = "", phonetic = "", level = "", pos = "", meaning = ""
    var example = "", exampleZh = "", tip = "", illustration = ""
    var starred = false
    var progress = Progress()
    var episodeKey: String?
    var cueIndex: Int?
}

struct Review: Codable {
    var id: UUID
    var date: Date
    var grade: Grade
    var before: Progress
}

struct CollectionData: Codable {
    var decks: [String] = []
    var cards: [Card] = []
    var history: [Review] = []
    var newLimit = 20, reviewLimit = 200
    var readWord = false, readExample = false, showArt = true
    var voice = "en-US"

    func today(_ now: Date) -> [Review] {
        let start = Progress.day(now)
        return history.filter { $0.date >= start && $0.date <= now }
    }

    func queue(_ now: Date, deck: String? = nil) -> [Card] {
        let log = today(now)
        let fresh = max(0, newLimit - log.filter { $0.before.phase == .fresh }.count)
        let due = max(0, reviewLimit - log.filter { $0.before.phase == .review }.count)
        let pool = cards.filter { (deck == nil || $0.deck == deck) && $0.progress.due <= now }
        let steps = pool.filter { [.learning, .relearn].contains($0.progress.phase) }.sorted { $0.progress.due < $1.progress.due }
        let reviews = pool.filter { $0.progress.phase == .review }.sorted { $0.progress.due < $1.progress.due }
        return steps + Array(reviews.prefix(due)) + Array(pool.filter { $0.progress.phase == .fresh }.prefix(fresh))
    }

    mutating func answer(_ id: UUID, _ grade: Grade, at now: Date) {
        guard let i = cards.firstIndex(where: { $0.id == id }) else { return }
        let prior = cards[i].progress
        history.append(Review(id: id, date: now, grade: grade, before: prior))
        cards[i].progress = prior.next(grade, at: now).progress
    }

    mutating func undo() {
        guard let last = history.last, let i = cards.firstIndex(where: { $0.id == last.id }) else { return }
        cards[i].progress = last.before
        history.removeLast()
    }

    static func seed(_ url: URL) throws -> CollectionData {
        struct Seed: Decodable {
            struct Deck: Decodable {
                struct Word: Decodable {
                    let word, phonetic, level, pos, meaning, example, exampleZh, tip, illustration: String
                }
                let name: String
                let words: [Word]
            }
            let decks: [Deck]
        }
        let seed = try JSONDecoder().decode(Seed.self, from: Data(contentsOf: url))
        var data = CollectionData()
        for deck in seed.decks {
            data.decks.append(deck.name)
            for w in deck.words {
                data.cards.append(Card(deck: deck.name, word: w.word, phonetic: w.phonetic, level: w.level,
                                       pos: w.pos, meaning: w.meaning, example: w.example, exampleZh: w.exampleZh,
                                       tip: w.tip, illustration: w.illustration))
            }
        }
        return data
    }

    func write(to url: URL) throws {
        try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try JSONEncoder().encode(self).write(to: url, options: .atomic)
    }
}

struct ReadingError: LocalizedError {
    let message: String
    var errorDescription: String? { message }
}

enum TSV {
    static func parse(_ text: String, deck: String) throws -> [Card] {
        var cards = [Card]()
        for (index, line) in text.replacingOccurrences(of: "\u{FEFF}", with: "").components(separatedBy: .newlines).enumerated() where !line.clean.isEmpty {
            let fields = line.components(separatedBy: "\t").map { $0.clean }
            if cards.isEmpty && ["front", "word", "单词"].contains(fields[0].lowercased()) && fields.count > 1 && ["back","meaning","释义"].contains(fields[1].lowercased()) { continue }
            guard fields.count >= 2, !fields[0].isEmpty, !fields[1].isEmpty else {
                throw ReadingError(message: "第 \(index + 1) 行缺少单词或释义，请用制表符分隔。")
            }
            var c = Card(deck: deck, word: fields[0], meaning: fields[1])
            if let r = c.word.range(of: #"\s+\[[^\]]+\]$"#, options: .regularExpression) {
                c.level = String(c.word[r]).clean.trimmingCharacters(in: CharacterSet(charactersIn: "[]"))
                c.word.removeSubrange(r)
            }
            if let r = c.word.range(of: #"\s+/[^/]+/$"#, options: .regularExpression) {
                c.phonetic = String(c.word[r]).clean
                c.word.removeSubrange(r)
            }
            if let r = c.meaning.range(of: #"^(?:[a-z]+\.|idiom)\s*"#, options: .regularExpression), r.upperBound != c.meaning.endIndex {
                c.pos = String(c.meaning[r]).clean.trimmingCharacters(in: CharacterSet(charactersIn: "."))
                c.meaning.removeSubrange(r)
            }
            if fields.count > 2 { c.tip = fields[2] }
            if fields.count > 3 {
                let parts = fields[3].components(separatedBy: "<br>")
                c.example = parts[0]; c.exampleZh = parts.dropFirst().joined(separator: " ")
            }
            cards.append(c)
        }
        guard !cards.isEmpty else { throw ReadingError(message: "文件中没有可导入的词条。") }
        return cards
    }

    static func export(_ cards: [Card]) -> String {
        var lines = ["Front\tBack\tMemoryTip\tExample"]
        for c in cards {
            let front = [c.word, c.phonetic, c.level.isEmpty ? "" : "[\(c.level)]"].filter { !$0.isEmpty }.joined(separator: " ")
            let back = (c.pos.isEmpty ? "" : c.pos + ". ") + c.meaning
            let example = c.example + (c.exampleZh.isEmpty ? "" : "<br>" + c.exampleZh)
            lines.append([front, back, c.tip, example].map { $0.replacingOccurrences(of: #"[\t\r\n]+"#, with: " ", options: .regularExpression) }.joined(separator: "\t"))
        }
        return lines.joined(separator: "\n")
    }
}
