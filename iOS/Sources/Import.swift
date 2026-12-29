import SwiftUI
import AVFoundation
import UniformTypeIdentifiers

struct LocalImport: View {
    @EnvironmentObject var s: Store
    @Environment(\.dismiss) var dismiss
    @ViewState var picker = false
    @ViewState var audio = true
    @ViewState private var temp: URL?
    @ViewState var audioName = ""
    @ViewState var subtitleName = ""
    @ViewState var title = ""
    @ViewState var series = ""
    @ViewState var duration = 0.0
    @ViewState var text = ""
    @ViewState var error = ""
    @ViewState var busy = false
    @ViewState var ask = false
    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("标题", text: $title)
                    TextField("来源（选填）", text: $series)
                }
                Section {
                    Button("选择音频", systemImage:"waveform") { audio = true; picker = true }
                    if temp != nil { Text(audioName + " · " + clock(duration)) }
                    Button("选择字幕", systemImage:"captions.bubble") { audio = false; picker = true }
                    if !text.isEmpty {
                        HStack {
                            Text(subtitleName)
                            Spacer()
                            Button("移除") { text = "" }
                        }
                    }
                } footer: { Text("支持 SRT、VTT、LRC 和带时间戳的文稿。没有字幕也可以只听音频。") }
                if busy { ProgressView() }
                if !error.isEmpty { Text(error).foregroundStyle(.red) }
            }.navigationTitle("导入音频").barStyle()
                .disabled(busy)
                .interactiveDismissDisabled(busy)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() }.disabled(busy) }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("导入") { if text.isEmpty { ask = true } else { finish() } }
                            .disabled(title.clean.isEmpty || temp == nil || busy)
                    }
                }
                .alert("没有选择字幕", isPresented: $ask) {
                    Button("取消",role:.cancel) {}
                    Button("仅导入音频") { finish() }
                }
                .fileImporter(isPresented: $picker, allowedContentTypes: audio ? [.audio,.mpeg4Movie,.quickTimeMovie] : [.data]) { result in
                    if case .success(let url) = result { select(url) }
                }.onDisappear { if let temp { try? FileManager.default.removeItem(at: temp) } }
        }
    }
    func select(_ url: URL) {
        busy = true
        error = ""
        Task {
            defer { busy = false }
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            do {
                if audio {
                    let dest = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString).appendingPathExtension(url.pathExtension)
                    let seconds = try await Task.detached {
                        do {
                            try FileManager.default.copyItem(at: url, to: dest)
                            let seconds = try AVAudioPlayer(contentsOf: dest).duration
                            guard seconds.isFinite && seconds > 0 else { throw ReadingError(message: "无法读取音频") }
                            return seconds
                        } catch { try? FileManager.default.removeItem(at: dest); throw error }
                    }.value
                    if let temp { try? FileManager.default.removeItem(at: temp) }
                    temp = dest
                    duration = seconds
                    audioName = url.lastPathComponent
                    if title.isEmpty { title = url.deletingPathExtension().lastPathComponent }
                } else {
                    guard try url.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? 0 < 16_777_216 else { throw TranscriptError.invalidCue }
                    text = try String(contentsOf: url, encoding: .utf8)
                    subtitleName = url.lastPathComponent
                }
            } catch { self.error = error.localizedDescription }
        }
    }
    func finish() {
        guard let temp else { return }
        do {
            let cues = text.isEmpty ? [] : try Cue.parse(text, duration: duration)
            let e = Episode(key: UUID().uuidString, title: title.clean, series: series.clean,
                            audio: temp.lastPathComponent, deckKey: nil, cues: cues)
            var next = s.db
            next.lessons.insert(Lesson(e), at: 0)
            let output = storage.appendingPathComponent(e.audio)
            try FileManager.default.copyItem(at: temp, to: output)
            do { try s.commit(next) }
            catch { try? FileManager.default.removeItem(at: output); throw error }
            dismiss()
        } catch { self.error = error.localizedDescription }
    }
}
