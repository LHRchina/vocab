import Foundation
import Combine

@main struct PodcastChecks {
    @MainActor static func main() async throws {
        precondition(PodcastLink("https://www.bilibili.com/video/BV1LcU7zjE8L/?trackid=example") == .bilibili)
        precondition(PodcastLink("BV1LcU7zjE8L") == .bilibili)
        precondition(PodcastLink("https://b23.tv/example") == .shortLink)
        precondition(PodcastLink("https://www.bilibili.com.example/video/BV1LcU7zjE8L") == .unsupported)
        precondition(PodcastLink("https://podcasts.apple.com/us/podcast/id123") == .appleChannel)
        precondition(PodcastLink("https://podcasts.apple.com/us/podcast/id123?i=34") == .appleEpisode)
        let lines = try (0..<7).map { i in
            try Cue(start: Double(i), end: Double(i + 1), speaker: "", text: String(i))
        }
        let first = SubtitleContext(cues: lines, index: 0)
        let middle = SubtitleContext(cues: lines, index: 3)
        let last = SubtitleContext(cues: lines, index: 6)
        precondition(first.before.isEmpty && first.after == ["1", "2"])
        precondition(middle.line == "3" && middle.before == ["1", "2"] && middle.after == ["4", "5"])
        precondition(last.before == ["4", "5"] && last.after.isEmpty)
        await checkCredentials()
        if CommandLine.arguments.dropFirst().first == "--offline-only" {
            print("Podcast links, subtitle context and credentials OK")
            return
        }
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: root) }
        let store = Store(preview: true)
        let player = ListeningPlayer(storage: root)
        let oldCount = player.episodes.count
        let unknown = ImportUpdate(stage: .download, detail: "下载", done: 123, unit: .bytes)
        precondition(unknown.fraction == nil && unknown.amount != nil)
        let sample = ImportUpdate(stage: .captions, detail: "转写", done: 83.24, total: 134, unit: .seconds)
        precondition(sample.percent == "62%" && sample.amount == "01:23 / 02:14")
        precondition(ImportUpdate.clock(7205) == "2:00:05")
        var cloud = PodcastOptions()
        cloud.useGLM = true
        cloud.translate = true
        precondition(ImportStage.plan(cloud, existing: false) == [.lookup,.download,.convert,.captions,.save,.words,.translate,.deck,.illustrate])
        precondition(ImportStage.plan(cloud, existing: true) == [.words,.translate,.deck,.illustrate])
        cloud.illustrate = false
        precondition(ImportStage.plan(cloud, existing: true) == [.words,.translate,.deck])
        precondition(ImportUpdate(stage: .illustrate, detail: "图", done: 3, total: 14, unit: .images).amount == "已完成 3 / 14 张")
        var checked = player.episodes
        if CommandLine.arguments.count > 3 {
            let data = try Data(contentsOf: URL(fileURLWithPath: CommandLine.arguments[3]))
            checked.append(try JSONDecoder().decode(Episode.self, from: data))
        }
        for bundled in checked {
            let practice = PracticeSet.build(bundled, bundled.terms())
            precondition(practice.before.count == 3 && practice.after.count == 5)
            precondition(practice.after.allSatisfy { $0.cue != nil }, "Unmatched cue in \(bundled.key)")
        }
        print("Practice:", checked.count * 8, "questions with all listening anchors")
        var updates: [ImportUpdate] = []
        let watcher = player.job.$step.compactMap { $0 }.sink { updates.append($0) }
        defer { watcher.cancel() }
        var options = PodcastOptions()
        options.local = URL(fileURLWithPath: CommandLine.arguments[1])
        options.model = CommandLine.arguments[2]
        player.job.start(options, current: nil, player: player, store: store)
        await player.job.task?.value
        guard let item = player.episode, item.key.hasPrefix("local-") else {
            print("FAIL:", player.job.notice ?? "no result")
            exit(1)
        }
        precondition(!player.job.busy && player.job.outcome == .saved)
        precondition(updates.first?.stage == .read && updates.last?.stage == .save)
        precondition(updates.contains { $0.stage == .captions })
        let frames = updates.filter { $0.stage == .captions }.compactMap { $0.fraction }
        print("Observed stages:", updates.map { $0.stage.rawValue }, "frame progress:", frames)
        if player.duration > 90 {
            precondition(frames.contains { $0 > 0 && $0 < 1 })
            precondition(frames == frames.sorted())
        }
        let generated = PracticeSet.build(item, player.terms)
        precondition(generated.before.count == 3 && generated.after.count == 5)
        print(item.cues.count, "cues,", player.terms.count, "local terms,", player.duration, "seconds")
        guard let term = player.terms.first(where: { $0.word == "hustle" }) else {
            print(item.cues.map(\.text))
            exit(1)
        }
        let index = term.index
        precondition(item.cues[index].text.lowercased().contains("side hustle"))
        let translations = item.cues.map { _ in "中文" }
        try player.saveTranslation(translations, for: item)
        for vtt in [false, true] {
            let output = item.captions(vtt: vtt, translations: translations)
            let parsed = try Cue.subtitles(output)
            precondition(parsed.count == item.cues.count && parsed[index].text.contains("中文"))
            precondition(abs(parsed[index].start - item.cues[index].start) < 0.001)
        }
        var collection = CollectionData()
        let word = WorkerResult.Word(word: "side hustle", level: "C1", meaning: "副业", phonetic: "",
                                     pos: "phr.", tip: "", exampleZh: "", index: index)
        let first = collection.addPodcastWords([word, word], episode: item, level: "C1")
        let second = collection.addPodcastWords([word], episode: item, level: "C1")
        precondition(first.count == 1 && second.isEmpty && first[0].illustration.isEmpty && collection.decks.count == 1)
        let file = root.appendingPathComponent("test-collection.json")
        try collection.write(to: file)
        let card = try JSONDecoder().decode(CollectionData.self, from: Data(contentsOf: file)).cards[0]
        let reopened = ListeningPlayer(storage: root)
        precondition(reopened.episodes.count == oldCount + 1)
        reopened.job.start(options, current: nil, player: reopened, store: store)
        await reopened.job.task?.value
        precondition(reopened.episodes.count == oldCount + 1 && reopened.episode?.key == card.episodeKey)
        precondition(reopened.translations == translations && reopened.duration > 24)
        reopened.seek(item.cues[card.cueIndex!].start)
        precondition(reopened.current == index)
        print("Reopened and located", card.word, "at", reopened.position, "s")
        var invalid = PodcastOptions()
        invalid.source = "https://podcasts.apple.com/us/podcast/id123"
        reopened.job.start(invalid, current: nil, player: reopened, store: store)
        await reopened.job.task?.value
        precondition(reopened.job.notice?.contains("分享单集") == true)
        precondition(reopened.job.outcome == .failed && !reopened.job.busy)
        let cancelled = ListeningPlayer(storage: root.appendingPathComponent("cancel-check"))
        cancelled.job.start(options, current: nil, player: cancelled, store: store)
        try await Task.sleep(nanoseconds: 550_000_000)
        cancelled.job.cancel()
        await cancelled.job.task?.value
        precondition(cancelled.job.outcome == .cancelled && !cancelled.job.busy)
        let remaining = try FileManager.default.contentsOfDirectory(atPath: cancelled.storage.path)
        precondition(remaining.isEmpty)
        print("Cancellation and cleanup OK")
        let folders = try FileManager.default.contentsOfDirectory(atPath: root.path)
        precondition(!folders.contains { $0.hasPrefix(".import-") })
        print("Podcast import, export, deduplication, persistence, validation and seek OK")
    }
}

private actor TestKeys: GLMKeyStore {
    var value: String?
    var locked = false
    var reads = 0
    struct Unavailable: Error {}
    func setLocked(_ state: Bool) { locked = state }
    func read() throws -> String? {
        reads += 1
        if locked { throw Unavailable() }
        return value
    }
    func save(_ token: String) throws {
        if locked { throw Unavailable() }
        value = token
    }
    func remove() throws {
        if locked { throw Unavailable() }
        value = nil
    }
}

@MainActor private func checkCredentials() async {
    let store = TestKeys()
    let first = GLMCredential(keychain: store)
    var local = PodcastOptions()
    local.token = "unused"
    let request = await first.prepare(local)
    let reads = await store.reads
    precondition(request?.token == "" && reads == 0)
    var glm = PodcastOptions()
    glm.useGLM = true
    await first.load()
    first.draft = "   "
    precondition(!first.ready)
    first.draft = "  demo  "
    let created = await first.prepare(glm)
    precondition(created?.token == "demo" && first.usingSaved && first.draft.isEmpty)
    let next = GLMCredential(keychain: store)
    await next.load()
    let reused = await next.prepare(glm)
    precondition(next.usingSaved && reused?.token == "demo")
    next.edit(true)
    next.draft = "once"
    next.remember = false
    let transient = await next.prepare(glm)
    let retained = await store.value
    precondition(transient?.token == "once" && retained == "demo")
    next.remember = true
    next.draft = "new"
    await store.setLocked(true)
    let failed = await next.prepare(glm)
    precondition(failed == nil && next.message != nil)
    let denied = GLMCredential(keychain: store)
    await denied.load()
    precondition(!denied.remember && denied.message != nil)
    denied.draft = "temporary"
    let once = await denied.prepare(glm)
    precondition(once?.token == "temporary")
    await store.setLocked(false)
    let updated = await next.prepare(glm)
    precondition(updated?.token == "new" && next.usingSaved)
    await denied.retry()
    precondition(denied.usingSaved)
    await next.remove()
    let removed = await store.value
    precondition(removed == nil && !next.ready && !next.hasSaved)
    print("Local without key, save, reuse, one-time use, recovery, replacement and removal OK")
}
