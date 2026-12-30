import SwiftUI
import AVFoundation
import UniformTypeIdentifiers

@MainActor final class ListeningPlayer: ObservableObject {
    private struct Track {
        let episode: Episode
        let url: URL
    }

    @Published private var tracks: [Track] = []
    @Published private(set) var selection: Int?
    @Published private(set) var duration: TimeInterval = 0
    @Published private(set) var position: TimeInterval = 0
    @Published private(set) var playing = false
    @Published private(set) var loop: Int?
    @Published private(set) var warning: String?
    @Published var speed: Float = 1 {
        didSet { audio?.rate = speed }
    }
    @Published var follows = true

    private var audio: AVAudioPlayer?
    private var timer: Timer?
    var episodes: [Episode] { tracks.map(\.episode) }
    var episode: Episode? { selection.map { tracks[$0].episode } }
    var current: Int? { episode?.cueIndex(at: position) }

    let job = PodcastJob()
    let storage: URL
    @Published private(set) var translations: [String] = []
    @Published private(set) var terms: [LocalTerm] = []

    init(storage: URL? = nil) {
        self.storage = storage ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("com.picwords.vocabulary.mac/Podcasts")
        let urls = Bundle.main.urls(forResourcesWithExtension: "json", subdirectory: "episodes") ?? []
        for url in urls.sorted(by: { $0.lastPathComponent < $1.lastPathComponent }) {
            guard let item = try? JSONDecoder().decode(Episode.self, from: Data(contentsOf: url)),
                  !item.cues.isEmpty else { continue }
            tracks.append(Track(episode: item, url: url.deletingPathExtension().appendingPathExtension("mp3")))
        }
        let folders = (try? FileManager.default.contentsOfDirectory(at: self.storage,
            includingPropertiesForKeys: nil, options: .skipsHiddenFiles)) ?? []
        for folder in folders.sorted(by: { $0.path < $1.path }) {
            guard let bytes = try? Data(contentsOf: folder.appendingPathComponent("episode.json")),
                  let item = try? JSONDecoder().decode(Episode.self, from: bytes),
                  item.key == folder.lastPathComponent, !item.cues.isEmpty else { continue }
            tracks.append(Track(episode: item, url: folder.appendingPathComponent("audio.mp3")))
        }
    }

    func install(_ item: Episode, ready: URL) throws {
        _ = try load(ready.appendingPathComponent("audio.mp3"))
        let folder = storage.appendingPathComponent(item.key)
        try FileManager.default.moveItem(at: ready, to: folder)
        tracks.append(Track(episode: item, url: folder.appendingPathComponent("audio.mp3")))
        select(tracks.count - 1)
    }

    func saveTranslation(_ lines: [String], for item: Episode) throws {
        guard lines.count == item.cues.count else { throw TranscriptError.invalidCue }
        let url = storage.appendingPathComponent(item.key + ".zh.json")
        try JSONEncoder().encode(lines).write(to: url, options: .atomic)
        if episode?.key == item.key { translations = lines }
    }

    func prepare() {
        if selection == nil && !tracks.isEmpty { select(0) }
    }

    private func load(_ url: URL) throws -> AVAudioPlayer {
        let player = try AVAudioPlayer(contentsOf: url)
        player.enableRate = true
        player.rate = speed
        // Device availability is checked by play(). Import and reading work without an audio output.
        guard player.duration.isFinite, player.duration > 0 else {
            throw CocoaError(.fileReadCorruptFile)
        }
        return player
    }

    func select(_ index: Int) {
        guard tracks.indices.contains(index) else { return }
        activate(index, audio: try? load(tracks[index].url))
    }

    private func activate(_ index: Int, audio: AVAudioPlayer?) {
        pause()
        selection = index
        let item = tracks[index].episode
        let url = storage.appendingPathComponent(item.key + ".zh.json")
        translations = (try? JSONDecoder().decode([String].self, from: Data(contentsOf: url))) ?? []
        terms = item.terms()
        loop = nil
        self.audio = audio
        duration = audio?.duration ?? 0
        position = 0
        warning = audio == nil ? "音频不可用，仍可阅读字幕和添加单词。" : nil
    }

    func pause() {
        timer?.invalidate()
        timer = nil
        audio?.pause()
        playing = false
    }

    /// Stops playback and rewinds to the start, which also hides the mini player on the other pages.
    func stop() {
        pause()
        loop = nil
        seek(0)
    }

    func play() {
        guard let audio, !playing else { return }
        if position >= duration { seek(0) }
        guard audio.play() else {
            warning = "播放失败，请检查音频输出设备和文件。"
            return
        }
        warning = nil
        playing = true
        let timer = Timer(timeInterval: 0.05, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.tick() }
        }
        self.timer = timer
        RunLoop.main.add(timer, forMode: .common)
    }

    private func tick() {
        guard let audio, playing else { return }
        if let loop, let cue = episode?.cues[loop], audio.currentTime >= cue.end || !audio.isPlaying {
            seek(cue.start)
            if !audio.isPlaying { pause(); play() }
        } else if !audio.isPlaying {
            pause()
            position = duration
        } else {
            position = audio.currentTime
        }
    }

    func seek(_ time: TimeInterval) {
        guard time.isFinite, let audio else { return }
        position = min(max(time, 0), duration)
        if let loop, let cue = episode?.cues[loop], position < cue.start || position >= cue.end {
            self.loop = nil
        }
        if position == duration { pause() }
        audio.currentTime = position
    }

    func jump(to index: Int) {
        guard let cues = episode?.cues, cues.indices.contains(index), cues[index].start < duration else { return }
        if loop != nil { loop = index }
        seek(cues[index].start)
        play()
    }

    func toggleLoop() {
        if loop != nil { loop = nil }
        else if let current, let cue = episode?.cues[current], cue.start < duration {
            loop = current
            seek(cue.start)
        }
    }
}

struct Listening: View {
    @EnvironmentObject var s: Store
    @ObservedObject var player: ListeningPlayer

    private enum Section: Hashable { case before, captions, words, after }
    @State private var section: Section = .captions
    @State private var showZh = true
    private var subtitles = SubtitleStyle()
    @State private var sheet: PodcastMode?
    @State private var explanation: SubtitleContext?
    @State private var options = PodcastOptions()

    private func clock(_ seconds: TimeInterval) -> String {
        let value = Int(min(max(seconds, 0), 999_999_999))
        return String(format: "%02d:%02d", value / 60, value % 60)
    }

    var body: some View {
        VStack(spacing: 16) {
            HStack(spacing: 16) {
                VStack(alignment: .leading, spacing: 5) {
                    Menu {
                        ForEach(Array(player.episodes.enumerated()), id: \.offset) { index, episode in
                            Button(episode.title) { player.select(index) }
                        }
                    } label: {
                        Text(player.episode?.title ?? "暂无内置节目").font(.headline).lineLimit(1)
                    }.menuStyle(.borderlessButton).fixedSize(horizontal: false, vertical: true)
                    Text(player.episode?.series ?? "请选择本地音频和字幕").font(.caption)
                        .foregroundStyle(Color.muted).lineLimit(1)
                }.frame(maxWidth: .infinity, alignment: .leading)
                Tool(symbol: "square.and.arrow.up", title: "导出字幕或本地词表") { export() }
                    .disabled(player.episode == nil)
                Button("生成词书") { open(.analyze) }
                    .buttonStyle(ActionStyle(primary: false)).disabled(player.episode == nil)
                Button { open(.add) } label: {
                    Label("导入播客", systemImage: "plus")
                }.buttonStyle(ActionStyle())
            }
            JobBanner(job: player.job)
            if let warning = player.warning { Text(warning).font(.callout).foregroundStyle(Color.muted) }
            if let episode = player.episode {
                HStack {
                    Picker("内容", selection: $section) {
                        Text("听前问题").tag(Section.before)
                        Text("字幕").tag(Section.captions)
                        Text("词汇").tag(Section.words)
                        Text("听后问题").tag(Section.after)
                    }.pickerStyle(.segmented).labelsHidden().frame(width: 324)
                    Spacer()
                    if section == .captions && !player.translations.isEmpty {
                        Toggle("双语字幕", isOn: $showZh).toggleStyle(.switch).controlSize(.small)
                    }
                }
                transport.disabled(player.duration <= 0)
                switch section {
                case .words: termList(episode)
                case .captions: transcript(episode).id(episode.key)
                case .before, .after:
                    PracticePane(episode: episode, terms: player.terms, after: section == .after,
                        jump: { index in
                            if player.loop != nil { player.toggleLoop() }
                            player.jump(to: index)
                        }, finish: {
                            let start = section == .before
                            section = .captions
                            if start {
                                if player.loop != nil { player.toggleLoop() }
                                player.seek(0)
                                player.play()
                            }
                        })
                        .id(episode.key + (section == .after ? "-post" : "-pre"))
                }
            } else {
                ContentUnavailableView("暂无播客", systemImage: "headphones",
                                       description: Text("从本地导入一段音频和对应的 SRT 或 VTT 字幕。"))
            }
        }.padding(.horizontal, 28).padding(.vertical, 20)
        .sheet(item: $explanation) { SubtitleExplanation(context: $0) }
        .sheet(item: $sheet) { mode in
            PodcastSheet(mode: mode, initial: options) { input in
                options = PodcastOptions(model: input.model, force: input.force,
                                         level: input.level, endpoint: input.endpoint, glm: input.glm,
                                         illustrate: input.illustrate, imageModel: input.imageModel, translate: input.translate)
                section = .captions
                player.job.start(input, current: mode == .analyze ? player.episode : nil, player: player, store: s)
            }
        }
        .onAppear { player.prepare() }
        .onChange(of: section) { _, value in
            if value == .before || value == .after { player.pause() }
        }
        .onChange(of: s.modal?.id) { _, id in if id != nil { player.pause() } }
    }

    private func open(_ mode: PodcastMode) {
        guard !player.job.busy else {
            s.message = "已有节目正在处理，请等待完成或取消当前任务。"
            return
        }
        player.pause()
        sheet = mode
    }

    private func export() {
        guard let item = player.episode else { return }
        let panel = NSSavePanel()
        let picker = NSPopUpButton(frame: NSRect(x: 0, y: 0, width: 260, height: 30))
        picker.addItems(withTitles: ["SRT 字幕", "WebVTT 字幕", "TSV 本地词表"])
        picker.selectItem(at: section == .words ? 2 : 0)
        panel.accessoryView = picker
        panel.nameFieldStringValue = item.title.replacingOccurrences(of: "/", with: "-")
        guard panel.runModal() == .OK, let url = panel.url else { return }
        let format = picker.indexOfSelectedItem
        let ext = ["srt", "vtt", "tsv"][format]
        let output: String
        if format == 2 {
            output = (["Word\tCount\tTime\tExample"] + player.terms.map { term in
                let cue = item.cues[term.index]
                let line = cue.text.replacingOccurrences(of: #"[\t\r\n]+"#, with: " ", options: .regularExpression)
                return "\(term.word)\t\(term.count)\t\(clock(cue.start))\t\(line)"
            }).joined(separator: "\n")
        } else {
            output = item.captions(vtt: format == 1, translations: showZh ? player.translations : [])
        }
        do {
            let target = url.pathExtension.lowercased() == ext ? url : url.appendingPathExtension(ext)
            try Data(output.utf8).write(to: target, options: target == url ? .atomic : .withoutOverwriting)
        } catch { s.message = error.localizedDescription }
    }

    private func termList(_ item: Episode) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("本地词频 · \(player.terms.count) 个候选词  ·  点击回听首次出现的原句")
                .font(.callout).foregroundStyle(Color.muted)
            ScrollView {
                LazyVStack(spacing: 6) {
                    ForEach(player.terms) { term in
                        let cue = item.cues[term.index]
                        HStack {
                            Button {
                                section = .captions
                                player.jump(to: term.index)
                            } label: {
                                HStack {
                                    Text(clock(cue.start)).monospacedDigit().foregroundStyle(Color.brand)
                                    Text(term.word).bold().frame(width: 130, alignment: .leading).lineLimit(1)
                                    Text("×\(term.count)").foregroundStyle(Color.muted)
                                    Text(cue.text).lineLimit(1).frame(maxWidth: .infinity, alignment: .leading)
                                }.contentShape(Rectangle())
                            }.buttonStyle(.plain)
                            Tool(symbol: "plus.circle", title: "添加到词书") {
                                player.pause()
                                s.modal = .edit(Card(deck: "我的单词", word: term.word, example: cue.text,
                                                     episodeKey: item.key, cueIndex: term.index))
                            }
                        }
                    }
                }.padding(12)
            }.background(Color.paper, in: RoundedRectangle(cornerRadius: 14))
        }
    }

    private var transport: some View {
        HStack(spacing: 14) {
            Button {
                if player.playing { player.pause() } else { player.play() }
            } label: {
                Image(systemName: player.playing ? "pause.fill" : "play.fill")
                    .font(.title3).foregroundStyle(.white).frame(width: 42, height: 42)
                    .background(Color.action, in: Circle())
            }.buttonStyle(.plain).accessibilityLabel(player.playing ? "暂停" : "播放")
            VStack(spacing: 3) {
                Slider(value: Binding(get: { player.position }, set: { player.seek($0) }),
                       in: 0...max(player.duration, 0.001)).accessibilityLabel("播放进度")
                HStack {
                    Text(clock(player.position))
                    Spacer()
                    Text(clock(player.duration))
                }.font(.caption.monospacedDigit()).foregroundStyle(Color.muted)
            }
            Picker("速度", selection: $player.speed) {
                ForEach([0.5, 0.75, 1, 1.25, 1.5, 2] as [Float], id: \.self) { speed in
                    Text(String(format: "%g×", speed)).tag(speed)
                }
            }.labelsHidden().frame(width: 82)
            Button {
                player.toggleLoop()
            } label: {
                Label("单句循环", systemImage: "repeat.1")
            }.buttonStyle(ActionStyle(primary: player.loop != nil)).fixedSize()
                .disabled(player.current == nil && player.loop == nil)
        }.padding(16).background(Color.paper, in: RoundedRectangle(cornerRadius: 14))
    }

    private func transcript(_ episode: Episode) -> some View {
        let current = player.loop ?? player.current
        return VStack(spacing: 10) {
            HStack {
                Text("字幕 · \(episode.cues.count) 句").font(.headline)
                Spacer()
                SubtitleStyleButton().padding(.trailing, 8)
                Toggle("自动跟随", isOn: $player.follows).toggleStyle(.switch).controlSize(.small)
            }
            ScrollViewReader { proxy in
                ScrollView {
                    LazyVStack(spacing: 4) {
                        ForEach(episode.cues.indices, id: \.self) { index in
                            line(episode.cues[index], index: index, active: current == index).id(index)
                        }
                    }.padding(8)
                }.background(Color.paper, in: RoundedRectangle(cornerRadius: 14))
                    .onChange(of: [subtitles.currentSize, subtitles.otherSize]) { _, _ in
                        if player.follows, let current { proxy.scrollTo(current, anchor: .center) }
                    }
                    .onChange(of: player.follows ? current : nil, initial: true) { _, index in
                        if let index { proxy.scrollTo(index, anchor: .center) }
                    }
            }
        }
    }

    private func line(_ cue: Cue, index: Int, active: Bool) -> some View {
        let size = subtitles.size(active: active)
        let tint = subtitles.tint(active: active)
        return HStack(alignment: .top, spacing: 10) {
            Button { player.jump(to: index) } label: {
                HStack(alignment: .firstTextBaseline, spacing: 12) {
                    Text(clock(cue.start)).font(.caption.monospacedDigit())
                        .foregroundStyle(active ? tint : .muted)
                    if !cue.speaker.isEmpty {
                        Text(cue.speaker).font(.caption.bold()).foregroundStyle(Color.brand)
                    }
                    VStack(alignment: .leading, spacing: 5) {
                        Text(cue.text).font(.system(size: size)).lineSpacing(4)
                        if showZh && player.translations.indices.contains(index) {
                            Text(player.translations[index]).font(.system(size: max(12, size - 2)))
                                .foregroundStyle(tint.opacity(0.84))
                        }
                    }
                        .multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }.padding(.vertical, 7).contentShape(Rectangle())
            }.buttonStyle(.plain).foregroundStyle(tint)
                .disabled(cue.start >= player.duration).help("从这句开始播放")
            Tool(symbol: "text.bubble", title: "结合上下文解释单词、短语或整句") {
                guard let episode = player.episode, episode.cues.indices.contains(index) else { return }
                player.pause()
                explanation = SubtitleContext(cues: episode.cues, index: index)
            }
            Tool(symbol: "plus.circle", title: "以这句为例句添加单词") {
                player.pause()
                s.modal = .edit(Card(deck: "我的单词", example: cue.text,
                                     episodeKey: player.episode?.key, cueIndex: index))
            }
        }.padding(.horizontal, 10).padding(.vertical, 4)
            .background(tint.opacity(active ? 0.1 : 0), in: RoundedRectangle(cornerRadius: 10))
    }
}
