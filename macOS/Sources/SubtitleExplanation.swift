import SwiftUI

struct SubtitleContext: Identifiable {
    let id = UUID()
    let line: String
    let before, after: [String]

    init(cues: [Cue], index: Int) {
        line = cues[index].text
        before = cues[..<index].suffix(2).map(\.text)
        after = cues[(index + 1)...].prefix(2).map(\.text)
    }

    @MainActor func explain(selection: String) async throws -> String {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: folder) }
        let result = try await PodcastJob().call([
            "task": "explain", "line": line, "before": before, "after": after, "selection": selection
        ], in: folder)
        guard let text = result.explanation, !text.isEmpty else {
            throw ReadingError(message: "没有收到解释，请重试。")
        }
        return text
    }
}

// NSTextView exposes native double-click and drag selection on macOS 14.
private struct SelectableSubtitle: NSViewRepresentable {
    let line: String
    @Binding var selection: String

    final class Coordinator: NSObject, NSTextViewDelegate {
        let selection: Binding<String>
        init(_ selection: Binding<String>) { self.selection = selection }

        func textViewDidChangeSelection(_ notification: Notification) {
            guard let view = notification.object as? NSTextView,
                  let range = Range(view.selectedRange(), in: view.string) else { return }
            selection.wrappedValue = String(view.string[range]).clean
        }
    }

    func makeCoordinator() -> Coordinator { Coordinator($selection) }

    func makeNSView(context: Context) -> NSScrollView {
        let scroll = NSTextView.scrollableTextView()
        let view = scroll.documentView as! NSTextView
        view.isEditable = false
        view.isSelectable = true
        view.isRichText = false
        view.drawsBackground = false
        scroll.drawsBackground = false
        scroll.autohidesScrollers = true
        view.textContainerInset = NSSize(width: 7, height: 9)
        view.string = line
        view.font = .systemFont(ofSize: 18, weight: .medium)
        view.textColor = .labelColor
        view.delegate = context.coordinator
        return scroll
    }

    func updateNSView(_ view: NSScrollView, context: Context) {}
}

struct SubtitleExplanation: View {
    let context: SubtitleContext
    @Environment(\.dismiss) private var dismiss
    @State private var selection = ""
    @State private var request: Request?
    @State private var answer = ""
    @State private var failure: String?
    @State private var target = ""

    private struct Request: Identifiable {
        let id = UUID()
        let selection: String
    }

    private func ask(_ text: String) {
        target = text
        answer = ""
        failure = nil
        request = Request(selection: text)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Label("语境解释", systemImage: "text.bubble").font(.title2.bold())
                Spacer()
                Button("关闭") { dismiss() }.keyboardShortcut(.cancelAction)
            }
            Text("双击选中单词，拖动选中短语，也可以直接解释整句。")
                .foregroundStyle(Color.muted)
            SelectableSubtitle(line: context.line, selection: $selection)
                .frame(height: 108).background(Color.paper, in: RoundedRectangle(cornerRadius: 10))
            HStack {
                Button("解释整句") { ask("") }
                    .buttonStyle(ActionStyle(primary: selection.isEmpty))
                Button("解释选中内容") { ask(selection) }
                    .buttonStyle(ActionStyle(primary: !selection.isEmpty))
                    .disabled(selection.isEmpty).opacity(selection.isEmpty ? 0.55 : 1)
                if !selection.isEmpty {
                    Text(selection).foregroundStyle(Color.brand).lineLimit(1).truncationMode(.middle)
                }
            }.disabled(request != nil)
            Divider()
            if request != nil || !answer.isEmpty || failure != nil {
                Text(target.isEmpty ? "整句解析" : "选词解析 · \(target)")
                    .font(.headline).lineLimit(2).foregroundStyle(Color.brand)
            }
            if request != nil {
                HStack {
                    ProgressView().controlSize(.small)
                    Text("正在结合上下文解释…")
                    Spacer()
                    Button("取消") { request = nil }
                }
            } else if let failure {
                HStack {
                    Text(failure).foregroundStyle(.red).fixedSize(horizontal: false, vertical: true)
                    Spacer()
                    Button("重试") { ask(target) }
                }
            } else if !answer.isEmpty {
                ScrollView {
                    Text(verbatim: answer).font(.system(size: 15)).lineSpacing(5)
                        .textSelection(.enabled).frame(maxWidth: .infinity, alignment: .leading)
                }.id(target)
            } else {
                Text("解释会结合前后文，说明词义、用法或句子结构。")
                    .foregroundStyle(Color.muted)
            }
            Spacer(minLength: 0)
            Text("DeepSeek Flash · 点击解释后发送本行、所选内容和前后各最多两行字幕，可能产生 API 费用。")
                .font(.callout).foregroundStyle(Color.muted).fixedSize(horizontal: false, vertical: true)
        }
        .padding(24).frame(width: 580, height: 530, alignment: .topLeading)
        .background(Color.canvas)
        .task(id: request?.id) {
            guard let pending = request else { return }
            do {
                let text = try await context.explain(selection: pending.selection)
                guard request?.id == pending.id, !Task.isCancelled else { return }
                answer = text
            } catch {
                guard request?.id == pending.id, !Task.isCancelled else { return }
                failure = error.localizedDescription
            }
            request = nil
        }
    }
}
