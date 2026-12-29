import SwiftUI

struct Artwork: View {
    let card: Card
    var size: CGFloat
    var body: some View {
        Group {
            if !card.illustration.isEmpty,
               let url = Bundle.main.url(forResource: card.illustration, withExtension: "svg", subdirectory: "illustrations"),
               let image = NSImage(contentsOf: url) {
                Image(nsImage: image).resizable().scaledToFit()
            } else {
                ZStack {
                    Color.brand.opacity(0.09)
                    Text(String(card.word.prefix(1)).uppercased()).font(.system(size: size * 0.52, weight: .bold, design: .serif)).foregroundStyle(Color.brand)
                }
            }
        }.frame(width: size, height: size).clipShape(RoundedRectangle(cornerRadius: size * 0.13))
    }
}

struct Tag: View {
    let text: String
    var tint = Color.brand
    var body: some View {
        Text(text).font(.system(size: 12, weight: .semibold)).foregroundStyle(tint)
            .padding(.horizontal, 9).padding(.vertical, 5).background(tint.opacity(0.1), in: RoundedRectangle(cornerRadius: 6))
    }
}

struct Phrase: View {
    let card: Card
    var large = false
    @EnvironmentObject var s: Store
    var body: some View {
        VStack(spacing: 11) {
            Text(card.word).font(.system(size: large ? 46 : 32, weight: .bold, design: .rounded)).tracking(-0.8)
                .lineLimit(3).minimumScaleFactor(0.65).multilineTextAlignment(.center).textSelection(.enabled)
            HStack(spacing: 10) {
                if !card.phonetic.isEmpty { Text(card.phonetic).font(.system(size: 18)).foregroundStyle(Color.muted) }
                Button { s.speak(card.word) } label: {
                    Image(systemName: "speaker.wave.2.fill").font(.system(size: 15))
                        .foregroundStyle(Color.brand).frame(width: 34, height: 34).background(Color.brand.opacity(0.1), in: Circle())
                }.buttonStyle(.plain).help("朗读单词").accessibilityLabel("朗读单词")
            }
        }
    }
}

struct CardTools: View {
    let card: Card
    @EnvironmentObject var s: Store
    var body: some View {
        HStack(spacing: 4) {
            Tool(symbol: card.starred ? "star.fill" : "star", title: card.starred ? "取消收藏" : "收藏", color: card.starred ? .orange : .muted) { s.star(card) }
            Tool(symbol: "square.and.pencil", title: "编辑单词") { s.modal = .edit(card) }
        }
    }
}

struct Meaning: View {
    let card: Card
    @EnvironmentObject var s: Store
    var example: Text {
        let parts = card.example.components(separatedBy: "<b>")
        var text = Text(parts[0])
        for piece in parts.dropFirst() {
            let segment = piece.components(separatedBy: "</b>")
            text = text + Text(segment[0]).bold().foregroundColor(.brand) + Text(segment.dropFirst().joined())
        }
        return text
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .firstTextBaseline, spacing: 10) {
                if !card.pos.isEmpty { Text(card.pos).italic().foregroundStyle(Color.muted).font(.system(size: 16)) }
                Text(card.meaning).font(.system(size: 19, weight: .semibold))
            }
            if !card.example.isEmpty || !card.exampleZh.isEmpty {
                Divider()
                HStack(alignment: .top, spacing: 8) {
                    VStack(alignment: .leading, spacing: 6) {
                        example.font(.system(size: 17)).lineSpacing(4)
                        if !card.exampleZh.isEmpty { Text(card.exampleZh).foregroundStyle(Color.muted).font(.system(size: 14)) }
                    }
                    Spacer(minLength: 0)
                    if !card.example.isEmpty {
                        Tool(symbol: "speaker.wave.2", title: "朗读例句", color: .brand) { s.speak(card.example) }
                    }
                }
            }
            if card.episodeKey != nil, card.cueIndex != nil {
                Button { s.replay = card } label: {
                    Label("回听播客原句", systemImage: "headphones")
                }.buttonStyle(.link)
            }
            if !card.tip.isEmpty {
                HStack(alignment: .top, spacing: 9) {
                    Image(systemName: "lightbulb.fill").foregroundStyle(.orange)
                    Text(card.tip).lineSpacing(4).font(.system(size: 14))
                }.frame(maxWidth: .infinity, alignment: .leading).padding(14)
                    .background(Color.orange.opacity(0.09), in: RoundedRectangle(cornerRadius: 11))
            }
        }.textSelection(.enabled).frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct Study: View {
    @EnvironmentObject var s: Store
    private let hues: [Color] = [.adaptive(0xb93755, 0xff98ab), .adaptive(0x9a5806, 0xffc47b), .adaptive(0x09785e, 0x65dfbc), .brand]
    var body: some View {
        VStack(spacing: 20) {
            let q = s.queue
            let done = s.data.today(s.now).filter { log in
                s.book == nil || s.data.cards.contains { $0.id == log.id && $0.deck == s.book }
            }.count
            HStack(spacing: 12) {
                Text("今日进度").fontWeight(.medium)
                ProgressView(value: Double(done), total: Double(max(1, done + q.count))).tint(.brand)
                Text("\(done) 次已学").monospacedDigit()
                Text("·").foregroundStyle(Color.muted)
                Text("\(q.count) 张待学").fontWeight(.semibold).foregroundStyle(Color.brand)
            }.font(.system(size: 13)).foregroundStyle(Color.muted)
            if let c = s.current {
                VStack(spacing: 0) {
                    HStack(spacing: 9) {
                        Tag(text: c.progress.phase.rawValue)
                        if !c.level.isEmpty { Tag(text: c.level, tint: .muted) }
                        Text(c.deck).lineLimit(1).foregroundStyle(Color.muted)
                        Spacer()
                        CardTools(card: c)
                    }.padding(.horizontal, 24).padding(.top, 18)
                    GeometryReader { geo in
                        ScrollView {
                            VStack(spacing: 21) {
                                if s.revealed {
                                    HStack(spacing: 26) {
                                        Artwork(card: c, size: 126)
                                        Phrase(card: c).frame(maxWidth: .infinity)
                                    }
                                    Divider()
                                    Meaning(card: c)
                                } else {
                                    if s.data.showArt {
                                        Artwork(card: c, size: min(224, max(145, geo.size.height - 198)))
                                    }
                                    Phrase(card: c, large: true)
                                }
                            }
                            .padding(.horizontal, 44).padding(.vertical, 22)
                            .frame(maxWidth: .infinity, minHeight: geo.size.height)
                        }.id(s.revealed)
                    }
                    Divider().padding(.horizontal, 25)
                    if s.revealed {
                        HStack(spacing: 12) {
                            ForEach(Grade.allCases, id: \.rawValue) { g in
                                let hue = hues[g.rawValue - 1]
                                Button { s.grade(c, g) } label: {
                                    VStack(spacing: 5) {
                                        Text("\(g.rawValue)   \(g.label)").font(.system(size: 15, weight: .semibold))
                                        Text(c.progress.next(g, at: s.now).label).font(.system(size: 12))
                                    }.frame(maxWidth: .infinity).frame(height: 63)
                                        .foregroundStyle(hue).background(hue.opacity(0.105), in: RoundedRectangle(cornerRadius: 12))
                                        .contentShape(Rectangle())
                                }.buttonStyle(.plain).keyboardShortcut(KeyEquivalent(Character(String(g.rawValue))), modifiers: [])
                            }
                        }.padding(.horizontal, 25).padding(.vertical, 19)
                    } else {
                        Button {
                            s.revealed = true
                            if s.data.readExample && !c.example.isEmpty { s.speak(c.example) }
                        } label: {
                            HStack(spacing: 14) {
                                Text("显示答案").font(.system(size: 16, weight: .semibold))
                                Text("Space").font(.system(size: 12, weight: .medium, design: .rounded)).padding(.horizontal, 7).padding(.vertical, 3)
                                    .background(Color.white.opacity(0.17), in: RoundedRectangle(cornerRadius: 5))
                            }.frame(width: 248, height: 48).foregroundStyle(.white).background(Color.action, in: RoundedRectangle(cornerRadius: 13))
                        }.buttonStyle(.plain).keyboardShortcut(.space, modifiers: []).padding(.vertical, 26)
                    }
                }.background(Color.paper, in: RoundedRectangle(cornerRadius: 22))
                    .overlay(RoundedRectangle(cornerRadius: 22).stroke(Color.line, lineWidth: 0.75))
                    .shadow(color: .black.opacity(0.04), radius: 16, y: 6)
                    .onChange(of: c.id, initial: true) { _, id in
                        s.focus = id
                        if s.data.readWord && !s.revealed { s.speak(c.word) }
                    }
                HStack(spacing: 24) {
                    Button("R   朗读") { s.speak(c.word) }.keyboardShortcut("r", modifiers: [])
                    Button(c.starred ? "S   取消收藏" : "S   收藏") { s.star(c) }.keyboardShortcut("s", modifiers: [])
                    Button("E   编辑") { s.modal = .edit(c) }.keyboardShortcut("e", modifiers: [])
                }.buttonStyle(.plain).foregroundStyle(Color.muted).font(.system(size: 12, weight: .medium))
            } else {
                Spacer()
                Image(systemName: "checkmark.circle.fill").font(.system(size: 55)).foregroundStyle(Color.brand)
                Text("当前任务已完成").font(.title.bold())
                let later = s.data.cards.filter { (s.book == nil || s.book == $0.deck) && $0.progress.due > s.now }.map(\.progress.due).min()
                if let later, later < Progress.day(s.now, offset: 1) {
                    Text("下一张卡片将在 \(later.formatted(date: .omitted, time: .standard)) 到期").foregroundStyle(Color.muted)
                } else { Text("可以浏览词书，或明天继续学习。").foregroundStyle(Color.muted) }
                Button("浏览单词") { s.navigate(.library, s.book) }.buttonStyle(ActionStyle())
                Spacer()
            }
        }.frame(maxWidth: 780).padding(.horizontal, 36).padding(.vertical, 26)
    }
}
