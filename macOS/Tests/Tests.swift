import Foundation

@main
final class Tests {
    private var checks = 0
    private var failures = 0

    private func check(_ ok: Bool, _ message: String, line: Int = #line) {
        checks += 1
        if !ok {
            failures += 1
            print("FAIL Tests.swift:\(line) \(message)")
        }
    }

    static func main() {
        guard CommandLine.arguments.count == 2 else {
            print("Usage: tests <directory containing vocab.json>")
            exit(2)
        }
        let tests = Tests()
        tests.scheduling()
        tests.rollover()
        tests.queue()
        tests.undo()
        do { try tests.tsv() } catch { tests.check(false, "TSV: \(error)") }
        do { try tests.persistence() } catch { tests.check(false, "Save/load: \(error)") }
        let resources = URL(fileURLWithPath: CommandLine.arguments[1], isDirectory: true)
        do { try tests.seed(resources.appendingPathComponent("vocab.json")) }
        catch { tests.check(false, "Seed: \(error)") }
        print("\(tests.checks) checks, \(tests.failures) failures")
        if tests.failures != 0 { exit(1) }
    }

    // Use local wall time just like next(), without consulting Progress.day for expectations.
    private let now = Calendar.current.date(from: DateComponents(year: 2025, month: 1, day: 14, hour: 12))!

    private func scheduling() {
        func expect(_ before: Progress, _ grade: Grade, _ phase: Progress.Phase,
                    step: Int = 0, seconds: Int = 0, days: Int = 0,
                    ease: Double = 2.5, lapses: Int = 0, _ label: String) {
            let (p, text) = before.next(grade, at: now)
            let name = "\(before.phase) step \(before.step) \(grade)"
            let morning = Calendar.current.date(bySettingHour: 4, minute: 0, second: 0, of: now)!
            let due = seconds > 0 ? now.addingTimeInterval(Double(seconds))
                : Calendar.current.date(byAdding: .day, value: days, to: morning)!
            check(p.phase == phase && p.step == step, "\(name) phase/step")
            check(p.days == days && p.due == due && text == label, "\(name) interval/due/label")
            check(p.reps == before.reps + 1 && p.lapses == lapses, "\(name) counters")
            check(abs(p.ease - ease) < 1e-9, "\(name) ease")
        }
        let fresh = Progress()
        expect(fresh, .again, .learning, seconds: 60, "1 分钟")
        expect(fresh, .hard, .learning, seconds: 60, "1 分钟")
        expect(fresh, .good, .learning, step: 1, seconds: 600, "10 分钟")
        expect(fresh, .easy, .review, days: 4, ease: 2.65, "4 天")

        let learning = Progress(phase: .learning, step: 1, reps: 1)
        expect(learning, .again, .learning, seconds: 60, "1 分钟")
        expect(learning, .hard, .learning, step: 1, seconds: 330, "5 分 30 秒")
        expect(learning, .good, .review, step: 1, days: 1, "1 天")
        expect(learning, .easy, .review, step: 1, days: 4, ease: 2.65, "4 天")

        let review = Progress(phase: .review, days: 7, reps: 3)
        expect(review, .again, .relearn, seconds: 600, days: 1, ease: 2.3, lapses: 1, "10 分钟")
        expect(review, .hard, .review, days: 8, ease: 2.35, "8 天")
        expect(review, .good, .review, days: 18, "18 天")
        expect(review, .easy, .review, days: 23, ease: 2.65, "23 天")
        expect(Progress(phase: .review, days: 1, ease: 1.3), .hard, .review, days: 1, ease: 1.3, "1 天")
        expect(Progress(phase: .review, days: 200), .good, .review, days: 365, "365 天")

        let relearn = Progress(phase: .relearn, days: 1, reps: 4, lapses: 1, ease: 2.3)
        expect(relearn, .again, .relearn, seconds: 600, days: 1, ease: 2.3, lapses: 1, "10 分钟")
        expect(relearn, .hard, .relearn, seconds: 600, days: 1, ease: 2.3, lapses: 1, "10 分钟")
        expect(relearn, .good, .review, days: 1, ease: 2.3, lapses: 1, "1 天")
        expect(relearn, .easy, .review, days: 1, ease: 2.45, lapses: 1, "1 天")
    }

    private func rollover() {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(secondsFromGMT: 0)!
        let start = utc.date(from: DateComponents(year: 2025, month: 1, day: 1, hour: 4))!
        let justBefore = start.addingTimeInterval(-1)
        check(Progress.day(justBefore, calendar: utc) == start.addingTimeInterval(-86400), "03:59:59")
        check(Progress.day(justBefore, offset: 1, calendar: utc) == start, "offset before 04:00")
        check(Progress.day(start, calendar: utc) == start, "04:00:00")

        let local = Calendar.current.date(bySettingHour: 4, minute: 0, second: 0, of: now)!
        let yesterday = local.addingTimeInterval(-1)
        let a = Card(deck: "A"), b = Card(deck: "B")
        var data = CollectionData(cards: [a, b], newLimit: 1)
        data.answer(a.id, .good, at: yesterday)
        check(data.queue(yesterday).isEmpty, "limit applies across decks")
        check(data.queue(local).map(\.id) == [b.id], "daily reset")
        data.answer(b.id, .again, at: local)
        data.answer(a.id, .hard, at: now.addingTimeInterval(1))
        check(data.today(now).map(\.id) == [b.id], "include start, exclude yesterday and future")
    }

    private func queue() {
        func card(_ word: String, _ phase: Progress.Phase, _ offset: Double, deck: String = "A") -> Card {
            Card(deck: deck, word: word, progress: Progress(phase: phase, due: now.addingTimeInterval(offset)))
        }
        var data = CollectionData(cards: [
            card("new", .fresh, -1), card("later", .review, -30), card("learn", .learning, 0),
            card("future", .learning, 1), card("other", .fresh, -2, deck: "B"),
            card("first", .review, -60), card("redo", .relearn, -10),
            card("tomorrow", .review, 3600)
        ])
        check(data.queue(now).map(\.word) == ["redo", "learn", "first", "later", "new", "other"], "queue order")
        check(data.queue(now, deck: "B").map(\.word) == ["other"], "deck filter")
        data.newLimit = 1
        data.reviewLimit = 1
        check(data.queue(now).map(\.word) == ["redo", "learn", "first", "new"], "separate limits")
        data.answer(data.cards[2].id, .again, at: now)
        check(data.queue(now).map(\.word) == ["redo", "first", "new"], "learning uses no quota")
        data.answer(data.cards[5].id, .good, at: now)
        check(data.queue(now).map(\.word) == ["redo", "new"], "review quota exhausted")
        data.answer(data.cards[0].id, .again, at: now)
        check(data.queue(now).map(\.word) == ["redo"], "steps survive both limits")
        data.newLimit = 0
        data.reviewLimit = 0
        check(data.queue(now.addingTimeInterval(60)).count == 4, "over quota, steps still available")
    }

    private func undo() {
        let a = Card(deck: "A"), b = Card(deck: "B", progress: Progress(phase: .review, days: 8, reps: 4))
        var data = CollectionData(cards: [a, b])
        data.answer(a.id, .good, at: now)
        let first = data.cards[0].progress
        check(first.phase == .learning && first.step == 1, "answer updates card")
        data.answer(b.id, .again, at: now)
        check(data.history.count == 2 && data.history.last?.id == b.id && data.history.last?.before == b.progress
              && data.history.last?.grade == .again && data.history.last?.date == now, "answer history")
        data.undo()
        check(data.cards.map(\.progress) == [first, b.progress] && data.history.count == 1, "undo last")
        data.undo()
        data.undo()
        check(data.cards.map(\.progress) == [a.progress, b.progress] && data.history.isEmpty, "undo to empty")
    }

    private func tsv() throws {
        let header = "Front\tBack\tMemoryTip\tExample"
        let rows = "run /rʌn/ [A1]\tv. 跑\t提示\tI <b>run</b>.<br>我跑步。\nhello\t你好\t\t"
        let cards = try TSV.parse("\u{FEFF}" + header + "\r\n\n" + rows, deck: "A")
        check(cards.count == 2 && cards.allSatisfy { $0.deck == "A" }, "BOM, header, blank lines")
        let c = cards.first
        check(c?.word == "run" && c?.phonetic == "/rʌn/" && c?.level == "A1", "front fields")
        check(c?.pos == "v" && c?.meaning == "跑" && c?.tip == "提示", "back fields")
        check(c?.example == "I <b>run</b>." && c?.exampleZh == "我跑步。", "examples")
        let exported = TSV.export(cards)
        check(exported == header + "\n" + rows, "canonical export")
        let imported = try TSV.parse(exported, deck: "B")
        check(TSV.export(imported) == exported && imported.count == 2, "round trip")
        let messy = Card(deck: "A", word: "a\tb", meaning: "c\r\nd")
        check(TSV.export([messy]) == header + "\na b\tc d\t\t", "escape separators")
        for bad in ["", header, "ok\t好\nbad", "\t释义", "word\t"] {
            do {
                _ = try TSV.parse(bad, deck: "A")
                check(false, "accepted malformed TSV: \(bad)")
            } catch is ReadingError { check(true, "invalid TSV rejected") }
        }
    }

    private func persistence() throws {
        guard let temp = ProcessInfo.processInfo.environment["TMPDIR"], temp.hasPrefix("/") else {
            check(false, "set TMPDIR to an absolute path")
            return
        }
        let url = URL(fileURLWithPath: temp, isDirectory: true)
            .appendingPathComponent(UUID().uuidString).appendingPathComponent("collection.json")
        let c = Card(deck: "A", word: "test", meaning: "测试", illustration: "test", starred: true)
        var data = CollectionData(decks: ["A", "B"], cards: [c], newLimit: 2, reviewLimit: 3,
                                  readWord: true, readExample: true, showArt: false, voice: "en-GB")
        data.answer(c.id, .easy, at: now)
        try data.write(to: url)
        var loaded = try JSONDecoder().decode(CollectionData.self, from: Data(contentsOf: url))
        check(loaded.decks == data.decks && loaded.cards.first?.id == c.id && loaded.cards.first?.starred == true
              && loaded.cards.first?.meaning == c.meaning && loaded.cards.first?.illustration == c.illustration, "saved card")
        check(loaded.newLimit == 2 && loaded.reviewLimit == 3 && loaded.readWord && loaded.readExample
              && !loaded.showArt && loaded.voice == "en-GB", "saved preferences")
        check(loaded.cards.first?.progress == data.cards.first?.progress && loaded.history.count == 1, "saved review")
        loaded.undo()
        check(loaded.cards.first?.progress == c.progress && loaded.history.isEmpty, "undo after reload")
    }

    private func seed(_ url: URL) throws {
        // Compare each group to the supplied resource, including any optional decks.
        struct Source: Decodable {
            struct Deck: Decodable {
                struct Word: Decodable { let word, meaning: String }
                let name: String
                let words: [Word]
            }
            let decks: [Deck]
        }
        let source = try JSONDecoder().decode(Source.self, from: Data(contentsOf: url))
        let data = try CollectionData.seed(url)
        check(data.decks == source.decks.map(\.name) && Set(data.decks).count == data.decks.count, "deck names")
        check(data.cards.count == source.decks.reduce(0) { $0 + $1.words.count }, "seed total")
        check(Set(data.cards.map(\.id)).count == data.cards.count, "unique card IDs")
        check(data.cards.allSatisfy { $0.progress == Progress() } && data.history.isEmpty, "initial state")
        let groups = Dictionary(grouping: data.cards, by: \.deck)
        for (name, minimum) in [("英语播客 p01 · B2+词汇", 34), ("金融时报·高认知家庭 C1+词汇", 33)] {
            check((groups[name]?.count ?? 0) >= minimum, "baseline \(name)")
        }
        for deck in source.decks {
            let group = groups[deck.name] ?? []
            check(group.count == deck.words.count, "\(deck.name) count")
            check(group.map(\.word) == deck.words.map(\.word) && group.map(\.meaning) == deck.words.map(\.meaning),
                  "\(deck.name) entries")
            print("\(deck.name): \(group.count)")
        }
        print("\(data.decks.count) decks, \(data.cards.count) cards")
    }
}
