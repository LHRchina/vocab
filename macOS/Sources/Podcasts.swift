import Foundation
import AVFoundation

enum PodcastLink {
    case empty, appleChannel, appleEpisode, bilibili, shortLink, unsupported

    init(_ value: String) {
        let text = value.clean
        if text.isEmpty { self = .empty; return }
        if text.hasPrefix("BV") { self = .bilibili; return }
        guard let parts = URLComponents(string: text), parts.scheme?.lowercased() == "https",
              parts.user == nil, parts.password == nil, parts.port == nil else {
            self = .unsupported
            return
        }
        switch parts.host?.lowercased() {
        case "podcasts.apple.com":
            let single = (parts.queryItems ?? []).contains { $0.name == "i" && !($0.value ?? "").isEmpty }
            self = single ? .appleEpisode : .appleChannel
        case "bilibili.com", "www.bilibili.com", "m.bilibili.com": self = .bilibili
        case "b23.tv", "bili2233.cn": self = .shortLink
        default: self = .unsupported
        }
    }
}

enum GLMEndpoint: String, CaseIterable, Identifiable {
    case coding, standard
    var id: String { rawValue }
    var title: String { self == .coding ? "Coding Plan" : "标准 API" }
    static let preferenceKey = "glm.endpoint"
    static var preferred: Self {
        UserDefaults.standard.string(forKey: preferenceKey).flatMap(Self.init(rawValue:)) ?? .coding
    }
}

struct PodcastOptions {
    var source = ""
    var local: URL?
    var subtitle: URL?
    var model = "large-v3-turbo"
    var force = false
    var useGLM = false
    var level = "C1"
    var endpoint = GLMEndpoint.preferred
    var glm = "glm-5.4"
    var illustrate = true
    var imageModel = "cogview-3-flash"
    var token = ""
    var translate = false
}

struct WorkerResult: Decodable {
    struct Entry: Decodable, Identifiable {
        let id, title, date, url: String
    }
    let episodes: [Entry]?
    struct Word: Decodable {
        let word, level, meaning, phonetic, pos, tip, exampleZh: String
        let index: Int
    }
    struct Scene: Decodable {
        let word, scene, background: String
    }
    let key, title, series, origin, error: String?
    let duplicate: Bool?
    let words: [Word]?
    let translations: [String]?
    let scenes: [Scene]?
    let image: String?
    let explanation: String?
}

extension CollectionData {
    /// Adds the words that are new to the library and returns the cards it created.
    mutating func addPodcastWords(_ words: [WorkerResult.Word], episode: Episode, level: String) -> [Card] {
        var known = Set(cards.map { $0.word.clean.lowercased() })
        let base = episode.title + " · " + level + "+词汇"
        var deck = cards.first(where: { $0.episodeKey == episode.key && $0.deck.hasPrefix(base) })?.deck
        if deck == nil {
            var name = base, n = 2
            while decks.contains(name) { name = "\(base) \(n)"; n += 1 }
            deck = name
        }
        guard let name = deck else { return [] }
        var added: [Card] = []
        for w in words where episode.cues.indices.contains(w.index) && known.insert(w.word.clean.lowercased()).inserted {
            let cue = episode.cues[w.index]
            let pos = w.pos.trimmingCharacters(in: CharacterSet(charactersIn: "."))
            if !decks.contains(name) { decks.append(name) }
            added.append(Card(deck: name, word: w.word, phonetic: w.phonetic, level: w.level,
                              pos: pos, meaning: w.meaning, example: cue.text, exampleZh: w.exampleZh,
                              tip: w.tip, episodeKey: episode.key, cueIndex: w.index))
        }
        cards += added
        return added
    }
}

@MainActor final class PodcastJob: ObservableObject {
    @Published private(set) var step: ImportUpdate?
    @Published private(set) var cancelling = false
    private(set) var title = ""
    private(set) var plan: [ImportStage] = []
    private(set) var started = Date()
    private(set) var lastUpdate = Date()
    private(set) var outcome: ImportOutcome = .saved
    private(set) var illustrated = 0

    func cancel() {
        guard busy, !cancelling else { return }
        cancelling = true
        task?.cancel()
    }

    private func report(_ update: ImportUpdate) {
        guard step != update else { return }
        if let name = update.title, !name.isEmpty { title = name }
        lastUpdate = Date()
        step = update
    }
    @Published var notice: String?
    var task: Task<Void, Never>?
    var busy: Bool { step != nil }

    // The API key and transcript are passed by pipe, never in command arguments or preferences.
    func call(_ input: [String: Any], in folder: URL) async throws -> WorkerResult {
        try Task.checkCancellation()
        guard let script = Bundle.main.url(forResource: "podcast", withExtension: "py") else {
            throw ReadingError(message: "应用缺少播客处理程序，请重新构建。")
        }
        let bytes = try JSONSerialization.data(withJSONObject: input)
        let process = Process(), pipe = Pipe()
        process.currentDirectoryURL = folder
        process.executableURL = URL(fileURLWithPath: "/usr/bin/python3")
        process.arguments = ["-B", "-u", script.path]
        process.environment = ["HOME": NSHomeDirectory(), "PATH": "/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin",
                               "LANG": "en_US.UTF-8", "TMPDIR": NSTemporaryDirectory()]
        process.standardInput = pipe
        process.standardOutput = FileHandle.nullDevice
        process.standardError = FileHandle.nullDevice
        let status = folder.appendingPathComponent("step")
        let output = folder.appendingPathComponent("result.json")
        // Retry and GLM passes reuse the staging folder, never their predecessors' status.
        for file in [status, output] where FileManager.default.fileExists(atPath: file.path) {
            try FileManager.default.removeItem(at: file)
        }
        try process.run()
        let writer = pipe.fileHandleForWriting
        let writing = Task.detached {
            defer { try? writer.close() }
            try writer.write(contentsOf: bytes)
        }
        func poll() {
            if let data = try? Data(contentsOf: status),
               let update = try? JSONDecoder().decode(ImportUpdate.self, from: data) {
                report(update)
            }
        }
        do {
            while process.isRunning {
                poll()
                try await Task.sleep(nanoseconds: 220_000_000)
            }
            try Task.checkCancellation()
            poll()
        } catch {
            if process.isRunning { process.terminate() }
            await Task.detached { process.waitUntilExit() }.value
            throw error
        }
        try await writing.value
        guard process.terminationStatus == 0 else {
            throw ReadingError(message: "处理程序意外退出，请检查 Python、Whisper 和磁盘空间。")
        }
        let data = try Data(contentsOf: output)
        let result = try JSONDecoder().decode(WorkerResult.self, from: data)
        if let error = result.error { throw ReadingError(message: error) }
        return result
    }

    func start(_ options: PodcastOptions, current: Episode?, player: ListeningPlayer, store: Store) {
        guard !busy else { return }
        player.pause()
        started = Date()
        cancelling = false
        outcome = .saved
        let onlineTitle = PodcastLink(options.source) == .bilibili ? "导入 B 站音轨" : "导入 Apple Podcasts 单集"
        title = current?.title ?? options.local?.lastPathComponent ?? onlineTitle
        plan = ImportStage.plan(options, existing: current != nil)
        report(ImportUpdate(stage: plan.first ?? .lookup, detail: "正在准备…"))
        notice = nil
        task = Task {
            defer { step = nil; cancelling = false; task = nil }
            let fm = FileManager.default
            let work = player.storage.appendingPathComponent(".import-" + UUID().uuidString)
            defer { try? fm.removeItem(at: work) }
            do {
                try fm.createDirectory(at: work, withIntermediateDirectories: true, attributes: [.posixPermissions: 0o700])
                let episode: Episode
                if let current { episode = current }
                else {
                    episode = try await prepare(options, work, player)
                    title = episode.title
                    if notice == nil { notice = "导入完成 · \(episode.cues.count) 句字幕，\(player.terms.count) 个候选词。" }
                }
                guard options.useGLM else { return }
                report(ImportUpdate(stage: .words, detail: "正在准备词汇分析 · \(options.endpoint.title)"))
                let result = try await call(["task": "analyze", "lines": episode.cues.map(\.text),
                                             "endpoint": options.endpoint.rawValue, "token": options.token.clean,
                                             "glm": options.glm.clean,
                                             "level": options.level, "translate": options.translate], in: work)
                try Task.checkCancellation()
                report(ImportUpdate(stage: .deck, detail: "保存词书"))
                if let zh = result.translations, !zh.isEmpty {
                    try player.saveTranslation(zh, for: episode)
                }
                var added: [Card] = []
                if store.change({ added = $0.addPodcastWords(result.words ?? [], episode: episode, level: options.level) }) {
                    notice = (notice ?? "") + (options.translate ? "已保存双语字幕。 " : "") +
                        (added.isEmpty ? "去重后没有符合难度的新词。" : "已加入 \(added.count) 张新卡片，可在「我的词书」中复习。")
                } else {
                    outcome = .failed
                    notice = (notice ?? "") + "词书未能保存。"
                    return
                }
                guard options.illustrate, !added.isEmpty else { return }
                let drawn = try await draw(added, options, store, work)
                notice = (notice ?? "") + " 已为 \(drawn) 个新词绘制插图。"
            } catch is CancellationError {
                outcome = .cancelled
                let message = current == nil && notice == nil ? "已取消导入。" : "已取消后续处理，原节目仍可使用。"
                notice = (notice ?? "") + message
            } catch {
                outcome = .failed
                notice = (notice ?? "") + "\(step?.stage.label ?? "处理")失败 · " + error.localizedDescription
            }
        }
    }

    /// Draws a picture for words that have none. Each one is saved as it arrives, so cancelling keeps the finished ones.
    func illustrate(_ targets: [Card], options: PodcastOptions, player: ListeningPlayer, store: Store) {
        guard !busy, !targets.isEmpty else { return }
        player.pause()
        started = Date()
        cancelling = false
        outcome = .saved
        illustrated = 0
        title = "\(targets.count) 个单词的插图"
        plan = [.illustrate]
        report(ImportUpdate(stage: .illustrate, detail: "正在准备…"))
        notice = nil
        task = Task {
            defer { step = nil; cancelling = false; task = nil }
            let fm = FileManager.default
            let work = player.storage.appendingPathComponent(".import-" + UUID().uuidString)
            defer { try? fm.removeItem(at: work) }
            do {
                try fm.createDirectory(at: work, withIntermediateDirectories: true, attributes: [.posixPermissions: 0o700])
                let drawn = try await draw(targets, options, store, work)
                notice = "已为 \(drawn) 个单词绘制插图" + (drawn == targets.count ? "。" : "，其余 \(targets.count - drawn) 个保留字母块。")
            } catch is CancellationError {
                outcome = .cancelled
                notice = "已取消，已为 \(illustrated) 个单词绘制插图。"
            } catch {
                outcome = .failed
                notice = (illustrated > 0 ? "已为 \(illustrated) 个单词绘制插图。 " : "") + "插图失败 · " + error.localizedDescription
            }
        }
    }

    /// Shared by 生成词书 and 补绘插图: one turn for the scenes, then one picture per word, saved as each arrives.
    private func draw(_ targets: [Card], _ options: PodcastOptions, _ store: Store, _ work: URL) async throws -> Int {
        illustrated = 0
        let request: [String: Any] = ["endpoint": options.endpoint.rawValue, "token": options.token.clean]
        report(ImportUpdate(stage: .illustrate, detail: "GLM 描述画面 · \(targets.count) 个单词", title: title))
        let scenes = try await call(request.merging(["task": "scenes", "glm": options.glm.clean,
            "words": targets.map { ["word": $0.word, "meaning": $0.meaning, "pos": $0.pos, "example": $0.example] }
        ]) { _, new in new }, in: work).scenes ?? []
        var lookup: [String: WorkerResult.Scene] = [:]
        for scene in scenes where lookup[scene.word.lowercased()] == nil { lookup[scene.word.lowercased()] = scene }
        var failed = 0
        for card in targets {
            try Task.checkCancellation()
            guard store.data.cards.contains(where: { $0.id == card.id }) else { continue }
            report(ImportUpdate(stage: .illustrate, detail: "GLM 绘制插图 · \(card.word)",
                                done: Double(illustrated + failed), total: Double(targets.count), unit: .images))
            do {
                let scene = lookup[card.word.lowercased()]
                let result = try await call(request.merging(["task": "illustrate", "model": options.imageModel, "word": card.word,
                    "scene": scene?.scene ?? "", "background": scene?.background ?? ""]) { _, new in new }, in: work)
                guard let file = result.image else { throw ReadingError(message: "插图未能生成。") }
                let name = try IllustrationStore.install(work.appendingPathComponent(file))
                guard store.change({ data in
                    if let i = data.cards.firstIndex(where: { $0.id == card.id }) { data.cards[i].illustration = name }
                }) else {
                    IllustrationStore.delete(name)
                    throw ReadingError(message: "插图未能保存。")
                }
                illustrated += 1
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                failed += 1
                // A key or model that does not work fails every word the same way; do not keep the user waiting.
                if failed >= 3, illustrated == 0 { throw error }
            }
        }
        return illustrated
    }

    private func prepare(_ options: PodcastOptions, _ work: URL, _ player: ListeningPlayer) async throws -> Episode {
        var request: [String: Any] = ["task": "import", "source": options.local?.path ?? options.source.clean,
                                      "local": options.local != nil, "force": options.force, "model": options.model,
                                      "existing": player.episodes.map(\.key)]
        if let subtitle = options.subtitle { request["subtitle"] = subtitle.path }
        let result = try await call(request, in: work)
        guard let key = result.key else { throw TranscriptError.invalidCue }
        if let i = player.episodes.firstIndex(where: { $0.key == key }) {
            player.select(i)
            plan = ImportStage.plan(options, existing: true)
            notice = "已打开本地已有的节目，未重复导入。"
            return player.episodes[i]
        }
        guard let title = result.title, let series = result.series else { throw TranscriptError.invalidCue }
        report(ImportUpdate(stage: .captions, detail: "核对字幕时间轴", title: title))
        let audio = work.appendingPathComponent("audio.mp3")
        let duration = try await AVURLAsset(url: audio).load(.duration).seconds
        func readCaptions() throws -> [Cue] {
            let source = try String(contentsOf: work.appendingPathComponent("captions.txt"), encoding: .utf8)
            let cues = try Cue.subtitles(source)
            guard let first = cues.first, first.start < duration,
                  cues.allSatisfy({ $0.end <= duration + 30 }) else { throw TranscriptError.invalidCue }
            return cues
        }
        let cues: [Cue]
        do { cues = try readCaptions() }
        catch where result.origin == "RSS" {
            _ = try await call(["task": "retry", "model": options.model], in: work)
            cues = try readCaptions()
        }
        try Task.checkCancellation()
        report(ImportUpdate(stage: .save, detail: "保存节目、字幕和词频表"))
        await Task.yield()
        try Task.checkCancellation()
        let episode = Episode(key: key, title: title, series: series, audio: "audio.mp3", deckKey: nil, cues: cues)
        let ready = work.appendingPathComponent("ready")
        let fm = FileManager.default
        try fm.createDirectory(at: ready, withIntermediateDirectories: false)
        try fm.moveItem(at: audio, to: ready.appendingPathComponent("audio.mp3"))
        try JSONEncoder().encode(episode).write(to: ready.appendingPathComponent("episode.json"))
        try player.install(episode, ready: ready)
        return episode
    }
}
