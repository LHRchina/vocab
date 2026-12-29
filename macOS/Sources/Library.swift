import SwiftUI

struct Browser: View {
    @EnvironmentObject private var s: Store
    @FocusState private var searching: Bool

    var body: some View {
        let cards = s.visible
        let current = cards.first { $0.id == s.selection } ?? cards.first
        VStack(spacing: 0) {
            HStack(spacing: 14) {
                HStack(spacing: 8) {
                    Image(systemName: "magnifyingglass").foregroundStyle(Color.muted)
                    TextField("搜索单词、释义、例句或提示", text: $s.query)
                        .textFieldStyle(.plain).focused($searching)
                        .onSubmit { s.selection = cards.first?.id }
                    if !s.query.isEmpty {
                        Button {
                            s.query = ""
                            searching = true
                        } label: {
                            Image(systemName: "xmark.circle.fill").foregroundStyle(Color.muted)
                        }.buttonStyle(.plain).accessibilityLabel("清除搜索")
                    }
                }
                .padding(.horizontal, 12).frame(height: 35)
                .background(Color.paper, in: RoundedRectangle(cornerRadius: 10))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(searching ? Color.brand : Color.line))
                Picker("学习阶段", selection: $s.phase) {
                    Text("全部阶段").tag(nil as Progress.Phase?)
                    ForEach(Progress.Phase.allCases, id: \.self) { phase in
                        Text(phase.rawValue).tag(Optional(phase))
                    }
                }.labelsHidden().frame(width: 118)
                Text("\(cards.count) 个单词").monospacedDigit().foregroundStyle(Color.muted)
            }.padding(.horizontal, 26).padding(.vertical, 17)
            Divider()
            if let current {
                HStack(spacing: 0) {
                    ScrollViewReader { proxy in
                        List(cards, selection: $s.selection) { card in
                            VStack(alignment: .leading, spacing: 5) {
                                HStack(spacing: 6) {
                                    Text(card.word).font(.system(size: 16, weight: .semibold, design: .rounded))
                                    if card.starred {
                                        Image(systemName: "star.fill").font(.caption).foregroundStyle(.orange)
                                            .accessibilityLabel("已收藏")
                                    }
                                }
                                Text(card.meaning).font(.system(size: 13)).foregroundStyle(.secondary)
                            }
                            .lineLimit(1).padding(.vertical, 7)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .contentShape(Rectangle()).tag(card.id)
                            .contextMenu {
                                Button(card.starred ? "取消收藏" : "收藏") { s.star(card) }
                                Button("编辑单词") { s.modal = .edit(card) }
                            }
                        }
                        .listStyle(.inset).scrollContentBackground(.hidden)
                        .onChange(of: current.id, initial: true) { _, id in
                            proxy.scrollTo(id)
                        }
                    }.frame(minWidth: 200, idealWidth: 245, maxWidth: 285)
                    Divider()
                    detail(current).frame(minWidth: 390, maxWidth: .infinity)
                }
            } else {
                emptyState.frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .onChange(of: s.searchRequest, initial: true) { _, request in
            if request != nil {
                searching = true
                s.searchRequest = nil
            }
        }
        .onChange(of: current?.id, initial: true) { _, id in
            if s.selection != id { s.selection = id }
        }
        .onChange(of: s.selection) { _, id in
            if id == nil { s.selection = cards.first?.id }
        }
    }

    private func detail(_ card: Card) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Tag(text: card.progress.phase.rawValue)
                if !card.level.isEmpty { Tag(text: card.level, tint: .muted).lineLimit(1) }
                Text(card.deck).lineLimit(1).foregroundStyle(Color.muted).help(card.deck)
                Spacer(minLength: 0)
                CardTools(card: card)
            }.padding(.horizontal, 22).padding(.top, 16)
            ScrollView {
                VStack(spacing: 20) {
                    HStack(spacing: 16) {
                        Artwork(card: card, size: 100)
                        Phrase(card: card).frame(maxWidth: .infinity)
                    }
                    Divider()
                    Meaning(card: card)
                    if card.progress.reps > 0 {
                        Divider()
                        HStack {
                            Text("已学 \(card.progress.reps) 次")
                            Spacer()
                            Text("下次复习 \(card.progress.due.formatted(date: .abbreviated, time: .shortened))")
                        }.font(.callout).foregroundStyle(Color.muted)
                    }
                }.padding(24)
            }.id(card.id)
        }.background(Color.paper)
    }

    @ViewBuilder private var emptyState: some View {
        if !s.query.clean.isEmpty || s.phase != nil {
            ContentUnavailableView {
                Label("没有匹配的单词", systemImage: "magnifyingglass")
            } actions: {
                Button("清除搜索和筛选") { s.query = ""; s.phase = nil }
            }
        } else if s.page == .stars {
            ContentUnavailableView {
                Label("还没有收藏", systemImage: "star")
            } description: {
                Text("点击单词旁的星标，就可以在这里找到它。")
            } actions: {
                Button("浏览全部单词") { s.navigate(.library) }
            }
        } else {
            ContentUnavailableView {
                Label(s.book == nil ? "词库里还没有单词" : "这本词书还没有单词", systemImage: "book.closed")
            } actions: {
                Button("添加单词") { s.add() }
            }
        }
    }
}

private struct SheetActions: View {
    @EnvironmentObject private var s: Store
    var title = "保存"
    let enabled: Bool
    let save: () -> Void

    var body: some View {
        HStack {
            Spacer()
            Button("取消") { s.modal = nil }.keyboardShortcut(.cancelAction)
            Button(title, action: save).keyboardShortcut(.defaultAction).disabled(!enabled)
        }
    }
}

struct Editor: View {
    @EnvironmentObject private var s: Store
    @State private var draft: Card
    @State private var confirming = false
    @FocusState private var editingWord: Bool

    init(card: Card) {
        _draft = State(initialValue: card)
    }

    private var exists: Bool { s.data.cards.contains { $0.id == draft.id } }
    private var decks: [String] {
        s.data.decks.contains(draft.deck) ? s.data.decks : s.data.decks + [draft.deck]
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            HStack {
                Text(exists ? "编辑单词" : "添加单词").font(.title2.bold())
                Spacer()
                Toggle("收藏", isOn: $draft.starred)
            }
            ScrollView {
                Grid(alignment: .leading, horizontalSpacing: 14, verticalSpacing: 13) {
                    GridRow {
                        Text("词书")
                        Picker("词书", selection: $draft.deck) {
                            ForEach(decks, id: \.self) { Text($0) }
                        }.labelsHidden()
                    }
                    GridRow {
                        Text("单词")
                        TextField("单词或短语（必填）", text: $draft.word).focused($editingWord)
                    }
                    GridRow {
                        Text("释义")
                        TextField("中文释义（必填）", text: $draft.meaning, axis: .vertical).lineLimit(1...4)
                    }
                    GridRow {
                        Text("音标")
                        HStack {
                            TextField("/…/", text: $draft.phonetic)
                            Text("词性")
                            TextField("如 n", text: $draft.pos).frame(width: 74)
                            Text("等级")
                            TextField("如 B1", text: $draft.level).frame(width: 74)
                        }
                    }
                    Divider()
                    GridRow(alignment: .firstTextBaseline) {
                        Text("例句")
                        TextField("英文例句", text: $draft.example, axis: .vertical).lineLimit(2...6)
                    }
                    GridRow(alignment: .firstTextBaseline) {
                        Text("译文")
                        TextField("例句翻译", text: $draft.exampleZh, axis: .vertical).lineLimit(2...5)
                    }
                    GridRow(alignment: .firstTextBaseline) {
                        Text("记忆提示")
                        TextField("联想、用法或易错点", text: $draft.tip, axis: .vertical).lineLimit(2...5)
                    }
                }.textFieldStyle(.roundedBorder).padding(5)
            }
            Divider()
            HStack {
                if exists {
                    Button("删除单词", role: .destructive) { confirming = true }.foregroundStyle(.red)
                }
                SheetActions(enabled: !draft.word.clean.isEmpty && !draft.meaning.clean.isEmpty, save: save)
            }
        }
        .padding(24).frame(width: 556, height: 520)
        .onAppear {
            editingWord = true
            if !exists && s.page == .stars { draft.starred = true }
        }
        .alert("删除“\(draft.word)”？", isPresented: $confirming) {
            Button("取消", role: .cancel) {}
            Button("删除", role: .destructive, action: delete)
        } message: {
            Text("这个单词和它的复习记录都将被删除，无法撤销。")
        }
    }

    private func save() {
        var card = draft
        card.word = card.word.clean
        card.meaning = card.meaning.clean
        card.phonetic = card.phonetic.clean
        card.pos = card.pos.clean
        card.level = card.level.clean
        card.example = card.example.clean
        card.exampleZh = card.exampleZh.clean
        card.tip = card.tip.clean
        guard !card.word.isEmpty, !card.meaning.isEmpty else { return }
        let adding = !exists
        guard s.change({ data in
            if !data.decks.contains(card.deck) { data.decks.append(card.deck) }
            if let i = data.cards.firstIndex(where: { $0.id == card.id }) {
                card.progress = data.cards[i].progress
                data.cards[i] = card
            } else {
                data.cards.append(card)
            }
        }) else { return }
        if s.page == .library || s.page == .stars {
            if adding && !s.visible.contains(where: { $0.id == card.id }) {
                s.navigate(.library, card.deck)
            }
            if s.visible.contains(where: { $0.id == card.id }) { s.selection = card.id }
        }
        if s.focus == card.id && s.book != nil && s.book != card.deck {
            s.focus = nil
            s.revealed = false
        }
        s.modal = nil
    }

    private func delete() {
        guard s.change({ data in
            data.cards.removeAll { $0.id == draft.id }
            data.history.removeAll { $0.id == draft.id }
        }) else { return }
        IllustrationStore.delete(draft.illustration)
        if s.focus == draft.id { s.focus = nil; s.revealed = false }
        if s.selection == draft.id { s.selection = nil }
        s.modal = nil
    }
}

struct DeckEditor: View {
    @EnvironmentObject private var s: Store
    let original: String?
    @State private var name: String
    @FocusState private var editingName: Bool

    init(original: String?) {
        self.original = original
        _name = State(initialValue: original ?? "")
    }

    private var duplicate: Bool {
        s.data.decks.contains { $0 != original && $0.clean.localizedCaseInsensitiveCompare(name.clean) == .orderedSame }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(original == nil ? "新建词书" : "重命名词书").font(.title2.bold())
            TextField("词书名称", text: $name).textFieldStyle(.roundedBorder).focused($editingName)
            if duplicate { Text("已有同名词书，请换个名称。").foregroundStyle(.red) }
            SheetActions(title: original == nil ? "创建" : "保存",
                         enabled: !name.clean.isEmpty && name.clean != original && !duplicate, save: save)
        }
        .padding(24).frame(width: 386)
        .onAppear { editingName = true }
    }

    private func save() {
        let value = name.clean
        guard !value.isEmpty, value != original, !duplicate else { return }
        guard s.change({ data in
            if let original, let index = data.decks.firstIndex(of: original) {
                data.decks[index] = value
                for i in data.cards.indices where data.cards[i].deck == original {
                    data.cards[i].deck = value
                }
            } else {
                data.decks.append(value)
            }
        }) else { return }
        if original == nil { s.navigate(.library, value) }
        else if s.book == original { s.book = value }
        s.modal = nil
    }
}

struct Preferences: View {
    @EnvironmentObject private var s: Store
    @State private var newLimit = ""
    @State private var reviewLimit = ""
    @State private var readWord = false
    @State private var readExample = false
    @State private var showArt = true
    @State private var voice = "en-US"

    private var limits: (new: Int, review: Int)? {
        guard let fresh = Int(newLimit.clean), let due = Int(reviewLimit.clean),
              fresh >= 0, due >= 0 else { return nil }
        return (fresh, due)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("设置").font(.title2.bold()).padding(.horizontal, 22).padding(.top, 20)
            Form {
                Section {
                    TextField("每日新词上限", text: $newLimit).multilineTextAlignment(.trailing)
                    TextField("每日复习上限", text: $reviewLimit).multilineTextAlignment(.trailing)
                } header: {
                    Text("学习计划")
                } footer: {
                    if limits == nil {
                        Text("请输入大于或等于 0 的整数。").foregroundStyle(.red)
                    } else {
                        Text("所有词书共用每日额度，凌晨 4 点重置。")
                    }
                }
                Section("朗读") {
                    Toggle("显示单词时自动朗读", isOn: $readWord)
                    Toggle("显示答案时自动朗读例句", isOn: $readExample)
                    Picker("英语口音", selection: $voice) {
                        Text("美式").tag("en-US")
                        Text("英式").tag("en-GB")
                        Text("澳式").tag("en-AU")
                    }
                }
                Section("学习卡片") {
                    Toggle("在卡片正面显示插图", isOn: $showArt)
                }
            }.formStyle(.grouped)
            Divider()
            SheetActions(enabled: limits != nil, save: save).padding(18)
        }
        .frame(width: 438, height: 508)
        .onAppear {
            newLimit = String(s.data.newLimit)
            reviewLimit = String(s.data.reviewLimit)
            readWord = s.data.readWord
            readExample = s.data.readExample
            showArt = s.data.showArt
            voice = s.data.voice
        }
    }

    private func save() {
        guard let limits else { return }
        let old = s.current?.id
        guard s.change({ data in
            data.newLimit = limits.new
            data.reviewLimit = limits.review
            data.readWord = readWord
            data.readExample = readExample
            data.showArt = showArt
            data.voice = voice
        }) else { return }
        if s.current?.id != old { s.focus = nil; s.revealed = false }
        s.modal = nil
    }
}
