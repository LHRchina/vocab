import SwiftUI
import UniformTypeIdentifiers

enum PodcastMode: String, Identifiable {
    case add, analyze, illustrate
    var id: String { rawValue }
}

struct PodcastSheet: View {
    let mode: PodcastMode
    /// The words without a picture that 补绘插图 will draw; the sheet only shows how many.
    let targets: [Card]
    @State private var input: PodcastOptions
    @State private var local = false
    @State private var entries: [WorkerResult.Entry] = []
    @State private var chosen = ""
    @State private var lookupError: String?
    @State private var lookup: Task<Void, Never>?

    @StateObject private var credential = GLMCredential()
    @State private var confirmRemoval = false

    private var source: PodcastLink {
        mode == .add && !local ? PodcastLink(input.source) : .empty
    }

    private var channel: Bool { source == .appleChannel }

    private func listEpisodes() {
        let link = input.source.clean
        lookupError = nil
        lookup = Task { @MainActor in
            defer { lookup = nil }
            let fm = FileManager.default
            let folder = fm.temporaryDirectory.appendingPathComponent(UUID().uuidString)
            defer { try? fm.removeItem(at: folder) }
            do {
                try fm.createDirectory(at: folder, withIntermediateDirectories: false)
                let result = try await PodcastJob().call(["task": "channel", "source": link], in: folder)
                entries = result.episodes ?? []
                chosen = entries.first?.url ?? ""
            } catch is CancellationError {
                return
            } catch { lookupError = error.localizedDescription }
        }
    }
    @Environment(\.dismiss) private var dismiss
    let start: (PodcastOptions) -> Void

    init(mode: PodcastMode, initial: PodcastOptions, targets: [Card] = [], start: @escaping (PodcastOptions) -> Void) {
        self.mode = mode
        self.targets = targets
        var options = initial
        options.useGLM = mode != .add
        if mode == .illustrate { options.illustrate = true }
        _input = State(initialValue: options)
        self.start = start
    }

    private func pick(_ audio: Bool) {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = audio ? [.audio, .movie] : ["srt", "vtt"].compactMap { UTType(filenameExtension: $0) }
        guard panel.runModal() == .OK, let url = panel.url else { return }
        if audio { input.local = url; input.subtitle = nil }
        else { input.subtitle = url }
    }

    private var disabled: Bool {
        if lookup != nil || credential.writing || source == .unsupported || source == .shortLink { return true }
        if channel && chosen.isEmpty { return false }
        if input.useGLM && (!credential.ready || input.glm.clean.isEmpty) { return true }
        if mode == .illustrate { return targets.isEmpty }
        return mode == .add && (local ? input.local == nil : input.source.clean.isEmpty)
    }

    private var disclosure: String {
        if mode == .illustrate {
            return "只为当前列表中 \(targets.count) 个没有插图的单词各绘制一张插图，已有插图不变。单词、释义和例句将发送至 open.bigmodel.cn，可能产生费用。"
        }
        return "通过\(input.endpoint.title)接口分段发送英文字幕至 open.bigmodel.cn，可能产生费用。音频和已有词书不会上传。自动跳过词库中已有的词条。"
            + (input.illustrate ? " 新词会用 \(input.imageModel) 各绘制一张插图。" : "")
    }

    @ViewBuilder private var keyControls: some View {
        if !credential.loaded {
            HStack {
                ProgressView().controlSize(.small)
                Text("正在读取本机钥匙串…")
            }
        } else {
            VStack(alignment: .leading, spacing: 8) {
                if credential.usingSaved {
                    HStack {
                        Label("使用本机已保存的智谱密钥", systemImage: "key.fill")
                        Spacer()
                        Button("更换") { credential.edit(true) }
                        Button("删除", role: .destructive) { confirmRemoval = true }
                            .alert("从本机钥匙串删除智谱密钥？", isPresented: $confirmRemoval) {
                                Button("取消", role: .cancel) {}
                                Button("删除", role: .destructive) { Task { await credential.remove() } }
                            } message: {
                                Text("下次使用 GLM 时需要重新输入。已导入的播客和词书不受影响。")
                            }
                    }
                } else {
                    HStack {
                        SecureField("智谱 API Key", text: $credential.draft)
                        if credential.hasSaved {
                            Button("用原密钥") { credential.edit(false) }
                        }
                    }
                    Toggle(credential.hasSaved ? "提交时替换钥匙串中的密钥" : "提交时存入本机钥匙串，下次自动使用",
                           isOn: $credential.remember)
                }
                if let message = credential.message {
                    HStack {
                        Text(message).font(.callout).foregroundStyle(.red)
                        if !credential.hasSaved {
                            Button("重试读取") { Task { await credential.retry() } }
                        }
                    }
                }
            }
        }
    }

    private func submit() {
        if channel && chosen.isEmpty { listEpisodes(); return }
        var request = input
        if channel { request.source = chosen }
        if !local { request.local = nil; request.subtitle = nil }
        Task { @MainActor in
            guard let options = await credential.prepare(request) else { return }
            start(options)
            dismiss()
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Label(mode == .add ? "导入播客" : mode == .analyze ? "从本期字幕生成词书" : "为缺少插图的单词绘制插图",
                  systemImage: mode == .add ? "headphones" : "books.vertical")
                .font(.title2.bold())
            if mode == .add {
                Picker("来源", selection: $local) {
                    Text("在线链接").tag(false)
                    Text("本地音频或视频").tag(true)
                }.labelsHidden().pickerStyle(.segmented)
                if local {
                    HStack {
                        Button("选择文件…") { pick(true) }
                        Text(input.local?.lastPathComponent ?? "MP3、M4A、MP4、MOV 等").lineLimit(1)
                    }
                    HStack {
                        Button("选择字幕…") { pick(false) }
                        Text(input.subtitle?.lastPathComponent ?? "可选 SRT / VTT，留空自动转写").lineLimit(1)
                        if input.subtitle != nil { Button("清除") { input.subtitle = nil } }
                    }
                } else {
                    TextField("粘贴 Apple Podcasts 链接、B 站视频链接或 BV 号", text: $input.source)
                        .disabled(lookup != nil)
                        .onChange(of: input.source) { _, _ in entries = []; chosen = ""; lookupError = nil }
                    if let lookupError { Text(lookupError).foregroundStyle(.red).font(.callout) }
                    if lookup != nil {
                        HStack { ProgressView().controlSize(.small); Text("正在读取频道…") }
                    } else if channel && !entries.isEmpty {
                        Picker("选择单集", selection: $chosen) {
                            ForEach(entries) { row in
                                Text(row.date + "  " + row.title).lineLimit(1).tag(row.url)
                            }
                        }
                    } else if channel {
                        Text("这是频道链接，点击「查看单集」选择一期。").foregroundStyle(Color.muted)
                    }
                    switch source {
                    case .bilibili:
                        Label("B 站 · 提取公开音轨，用 Whisper 转写英文。未指定分 P 时导入第 1 P。", systemImage: "waveform")
                            .font(.callout).foregroundStyle(Color.brand).fixedSize(horizontal: false, vertical: true)
                    case .shortLink:
                        Text("请在浏览器打开短链接，再复制视频页网址或 BV 号。").foregroundStyle(.orange)
                    case .unsupported:
                        Text("支持 Apple Podcasts 和 B 站普通视频，也可选择本地文件。").foregroundStyle(.orange)
                    case .appleEpisode, .appleChannel:
                        Toggle("跳过发布方字幕，直接用 Whisper 转写", isOn: $input.force)
                    case .empty:
                        Text("支持 Apple Podcasts 频道、单集和 B 站公开英语视频。").foregroundStyle(Color.muted)
                    }
                }
                if !local || input.subtitle == nil {
                    Picker("本地英文转写", selection: $input.model) {
                        Text("Turbo · 精度优先").tag("large-v3-turbo")
                        Text("Base · 速度优先").tag("base")
                    }
                }
                Text("导入音频、本地转写和生成英文词频表均无需密钥。")
                    .font(.callout).foregroundStyle(Color.muted)
                Divider()
                Toggle("同时用 GLM 生成中文释义和词书（可选，需密钥）", isOn: $input.useGLM)
            }
            if input.useGLM {
                HStack {
                    Picker("接口", selection: $input.endpoint) {
                        ForEach(GLMEndpoint.allCases) { Text($0.title).tag($0) }
                    }
                    Text(input.endpoint == .coding ? "调用 Coding Plan 接口，使用套餐专用密钥。" : "调用标准 API，使用标准密钥。")
                        .font(.callout).foregroundStyle(Color.muted)
                }
                HStack {
                    if mode != .illustrate {
                        Picker("最低难度", selection: $input.level) {
                            ForEach(["B2", "C1", "C2"], id: \.self) { Text($0) }
                        }.frame(width: 150)
                    }
                    Text(mode == .illustrate ? "文字模型" : "模型")
                    TextField("模型名称", text: $input.glm)
                }
                if mode != .illustrate { Toggle("为新词绘制插图", isOn: $input.illustrate) }
                if input.illustrate {
                    Picker("插图模型", selection: $input.imageModel) {
                        Text("cogview-3-flash · 免费").tag("cogview-3-flash")
                        Text("cogview-4 · 需余额").tag("cogview-4")
                    }
                }
                keyControls
                if mode != .illustrate { Toggle("同时翻译整期字幕（额外调用）", isOn: $input.translate) }
                Text(disclosure)
                    .font(.callout).foregroundStyle(Color.muted).fixedSize(horizontal: false, vertical: true)
            }
            HStack {
                Spacer()
                Button("取消") { dismiss() }.keyboardShortcut(.cancelAction)
                Button(channel && chosen.isEmpty ? "查看单集"
                       : (mode == .add ? "开始导入" : mode == .illustrate ? "开始绘制" : "生成词书")) {
                    submit()
                }.keyboardShortcut(.defaultAction).disabled(disabled)
            }
        }.textFieldStyle(.roundedBorder).padding(26).frame(width: 510)
            .disabled(credential.writing)
            .interactiveDismissDisabled(credential.writing)
            .task(id: input.useGLM) {
                if input.useGLM { await credential.load() }
            }
            .onDisappear { lookup?.cancel() }
    }
}

/// 补绘插图: the words without a picture are fixed when the sheet opens and the job draws exactly those.
struct IllustrateSheet: View {
    @EnvironmentObject private var s: Store
    let player: ListeningPlayer
    var body: some View {
        let missing = s.visible.filter { $0.illustration.isEmpty }
        return PodcastSheet(mode: .illustrate, initial: PodcastOptions(), targets: missing) { options in
            player.job.illustrate(missing, options: options, player: player, store: s)
        }
    }
}
