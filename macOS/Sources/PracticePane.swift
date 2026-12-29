import SwiftUI
import CryptoKit

struct PracticePane: View {
    let episode: Episode
    let terms: [LocalTerm]
    let after: Bool
    let jump: (Int) -> Void
    let finish: () -> Void
    @State private var items: [PracticeItem] = []
    @State private var cursor = 0

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if items.indices.contains(cursor) {
                HStack {
                    Text(after ? "听后理解与复述" : "听前预测").font(.headline)
                    Spacer()
                    Text("第 \(cursor + 1) 题 / 共 \(items.count) 题").foregroundStyle(Color.muted)
                }
                ProgressView(value: Double(cursor+1), total: Double(items.count))
                PracticeAnswer(item: items[cursor], episode: episode, after: after, jump: jump)
                    .id(cursor)
                HStack {
                    Button("上一题") { cursor -= 1 }.disabled(cursor == 0)
                    Spacer()
                    Button(cursor + 1 < items.count ? "下一题" : (after ? "返回字幕" : "开始精听")) {
                        if cursor + 1 < items.count { cursor += 1 } else { finish() }
                    }.buttonStyle(ActionStyle())
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .onAppear {
            let set = PracticeSet.build(episode, terms)
            items = after ? set.after : set.before
        }
    }
}

private struct PracticeAnswer: View {
    let item: PracticeItem
    let episode: Episode
    let after: Bool
    let jump: (Int) -> Void
    @State private var chinese = false
    @State private var revealed = false
    @AppStorage private var answer: String

    init(item: PracticeItem, episode: Episode, after: Bool, jump: @escaping (Int) -> Void) {
        self.item = item
        self.episode = episode
        self.after = after
        self.jump = jump
        let bytes = Data((episode.key + "\n" + item.question).utf8)
        let id = SHA256.hash(data: bytes).map { String(format: "%02x", $0) }.joined()
        _answer = AppStorage(wrappedValue: "", "listening.response." + id)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 13) {
                Text(item.question).font(.system(size: 18, weight: .medium))
                    .fixedSize(horizontal: false, vertical: true).textSelection(.enabled)
                HStack {
                    Button(chinese ? "收起中文" : "中文题意") { chinese.toggle() }
                    if let cue = item.cue, episode.cues.indices.contains(cue) {
                        let seconds = Int(episode.cues[cue].start)
                        Button(String(format: "回听 %02d:%02d", seconds/60, seconds%60)) { jump(cue) }
                    }
                }.buttonStyle(.link)
                if chinese { Text(item.chinese).foregroundStyle(Color.muted) }
                TextField("先开口说，再用英语写下你的回答…", text: $answer, axis: .vertical)
                    .lineLimit(2...6).textFieldStyle(.roundedBorder)
                HStack {
                    Button(revealed ? "收起提示" : (after && item.cue != nil ? "查看参考回答" : "开口提示")) {
                        revealed.toggle()
                    }
                    Spacer()
                    Text("回答自动保存在本机").font(.caption).foregroundStyle(Color.muted)
                }
                if revealed {
                    Text(item.hint).textSelection(.enabled)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12).background(Color.brand.opacity(0.08), in: RoundedRectangle(cornerRadius: 9))
                }
            }.padding(18).frame(maxWidth: .infinity, alignment: .leading)
        }.background(Color.paper, in: RoundedRectangle(cornerRadius: 14))
    }
}
