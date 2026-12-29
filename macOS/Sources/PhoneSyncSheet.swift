import SwiftUI
import CoreImage.CIFilterBuiltins
import UniformTypeIdentifiers

struct PhoneSyncSheet: View {
    @EnvironmentObject private var store: Store
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var player: ListeningPlayer
    @State private var selected = Set<String>()
    @State private var includeWords = true
    @State private var busy = false
    @State private var message = ""
    @State private var link: String?
    @State private var task: Task<Void, Never>?

    var body: some View {
        VStack(alignment: .leading, spacing: 15) {
            Label("同步到 iPhone 或 Android 手机", systemImage: "iphone").font(.title2.bold())
            if let link {
                HStack(spacing: 18) {
                    if let code = qr(link) {
                        Image(nsImage: code).interpolation(.none).resizable().frame(width: 204, height: 204)
                            .padding(16).background(.white, in: RoundedRectangle(cornerRadius: 12))
                    }
                    VStack(alignment: .leading, spacing: 12) {
                        Text("用手机相机扫码").font(.headline)
                        Text("两台设备接入同一局域网，Mac 可用网线。扫描后用「图记单词」打开，确认接收。")
                        Text("也可以复制链接，在手机的「听力 → 同步」中粘贴。")
                        Button("复制同步链接") {
                            NSPasteboard.general.clearContents()
                            NSPasteboard.general.setString(link, forType: .string)
                        }
                    }.fixedSize(horizontal: false, vertical: true)
                }
                Text("仅供自己的设备使用。链接可用一次，5 分钟内有效。关闭窗口即停止分享。")
                    .font(.callout).foregroundStyle(Color.muted)
            } else {
                Text("手机可离线听音频、看字幕、查词频和做听前听后练习。两端各自保留收藏、答题和学习进度。")
                    .foregroundStyle(Color.muted).fixedSize(horizontal: false, vertical: true)
                HStack {
                    Text("节目 · 已选 \(selected.count) / \(player.episodes.count)").font(.headline)
                    Spacer()
                    Button("全选") { selected = Set(player.episodes.map(\.key)) }
                    Button("清空") { selected.removeAll() }
                }.disabled(busy)
                ScrollView {
                    VStack(alignment: .leading, spacing: 11) {
                        ForEach(player.episodes, id: \.key) { item in
                            Toggle(item.title, isOn: Binding(get: { selected.contains(item.key) }, set: { yes in
                                if yes { selected.insert(item.key) } else { selected.remove(item.key) }
                            })).lineLimit(1).help(item.title).frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }.padding(12)
                }.frame(height: 185).background(Color.brand.opacity(0.05), in: RoundedRectangle(cornerRadius: 12)).disabled(busy)
                Toggle("附带全部词书 · \(store.data.cards.count) 张卡片", isOn: $includeWords).disabled(busy)
                Text("同步包包含所选学习资料，不包含密钥。仅向自己的手机传送。").font(.callout).foregroundStyle(Color.muted)
            }
            if !message.isEmpty {
                HStack {
                    if busy { ProgressView().controlSize(.small) }
                    Text(message).font(.callout).fixedSize(horizontal: false, vertical: true)
                }
            }
            Divider()
            HStack {
                Button(busy ? "停止并关闭" : "关闭") { task?.cancel(); dismiss() }.keyboardShortcut(.cancelAction)
                Spacer()
                if !busy {
                    Group {
                        Button("导出同步包…") { begin(wireless: false) }.buttonStyle(ActionStyle(primary: false))
                        Button("生成同步二维码") { begin(wireless: true) }.buttonStyle(ActionStyle())
                    }.disabled(selected.isEmpty && (!includeWords || store.data.cards.isEmpty))
                }
            }
        }.padding(25).frame(width: 562)
        .onAppear { selected = Set(player.episodes.map(\.key)) }
        .onDisappear { task?.cancel() }
    }

    private func qr(_ text: String) -> NSImage? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(text.utf8)
        filter.correctionLevel = "M"
        guard let output = filter.outputImage?.transformed(by: CGAffineTransform(scaleX: 6, y: 6)),
              let image = CIContext().createCGImage(output, from: output.extent) else { return nil }
        return NSImage(cgImage: image, size: .zero)
    }

    private struct Status: Decodable {
        var link: String?
        var sent: Bool?
        var percent: Int?
        var error: Bool?
    }

    private func begin(wireless: Bool) {
        var destination: URL?
        if !wireless {
            let panel = NSSavePanel()
            panel.nameFieldStringValue = "Vocabulary.zip"
            panel.allowedContentTypes = [.zip]
            guard panel.runModal() == .OK, let url = panel.url else { return }
            destination = url
        }
        let cards = includeWords ? store.data.cards : []
        let episodes = player.episodes.filter { selected.contains($0.key) }
        let storage = player.storage
        busy = true
        message = "正在准备学习资料…"
        task = Task { @MainActor in
            let fm = FileManager.default
            let dir = fm.temporaryDirectory.appendingPathComponent(UUID().uuidString)
            defer {
                try? fm.removeItem(at: dir)
                busy = false
                link = nil
                task = nil
            }
            do {
                try fm.createDirectory(at: dir, withIntermediateDirectories: false, attributes: [.posixPermissions: 0o700])
                let build = Task.detached(priority: .userInitiated) {
                    try PhoneArchive.build(in: dir, cards: cards, episodes: episodes, storage: storage)
                }
                let file = try await withTaskCancellationHandler(operation: { try await build.value },
                                                                  onCancel: { build.cancel() })
                try Task.checkCancellation()
                if let destination {
                    try await Task.detached {
                        let temp = destination.deletingLastPathComponent().appendingPathComponent(UUID().uuidString)
                        defer { try? fm.removeItem(at: temp) }
                        try fm.copyItem(at: file, to: temp)
                        if fm.fileExists(atPath: destination.path) {
                            _ = try fm.replaceItemAt(destination, withItemAt: temp)
                        } else { try fm.moveItem(at: temp, to: destination) }
                    }.value
                    message = "已导出 \(destination.lastPathComponent)。在手机「听力 → 同步」中选择该文件。"
                    NSWorkspace.shared.activateFileViewerSelecting([destination])
                    return
                }
                guard let script = Bundle.main.url(forResource: "phone_sync", withExtension: "py") else {
                    throw ReadingError(message: "缺少同步组件，请使用文件同步。")
                }
                let process = Process()
                process.executableURL = URL(fileURLWithPath: "/usr/bin/python3")
                process.arguments = ["-I", "-B", script.path]
                process.currentDirectoryURL = dir
                process.standardOutput = FileHandle.nullDevice
                process.standardError = FileHandle.nullDevice
                try process.run()
                defer { if process.isRunning { process.terminate() } }
                let state = dir.appendingPathComponent("state.json")
                while true {
                    try await Task.sleep(nanoseconds: 350_000_000)
                    if let bytes = try? Data(contentsOf: state) {
                        let result = try JSONDecoder().decode(Status.self, from: bytes)
                        if let sent = result.sent {
                            message = sent ? "已发送，请在手机上查看导入结果。" : "二维码已过期，请重新生成。"
                            return
                        }
                        if let url = result.link {
                            if link != url { link = url }
                            message = result.percent.map { "正在发送 · \($0)%" } ?? "等待手机连接…"
                        }
                    }
                    if !process.isRunning {
                        message = "无法启动局域网同步。请检查局域网连接和本地网络权限，或导出同步包。"
                        return
                    }
                }
            } catch is CancellationError { return }
            catch { message = "同步失败 · " + error.localizedDescription }
        }
    }
}
