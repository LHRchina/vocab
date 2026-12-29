import SwiftUI
import PhotosUI
import Charts

struct Art: View {
    let card: Card
    var body: some View {
        let art = card.illustration
        let path = art.hasPrefix("custom-") ? storage.appendingPathComponent(art) : resources.appendingPathComponent("Art/\(art).png")
        if !art.isEmpty, let img = UIImage(contentsOfFile: path.path) {
            Image(uiImage: img).resizable().scaledToFill()
        } else {
            ZStack {
                Color.bar.opacity(0.14)
                Text(String(card.word.prefix(1)).uppercased()).font(.title2.bold()).foregroundStyle(Color.fab)
            }
        }
    }
}

struct Decks: View {
    @EnvironmentObject var s: Store
    @ViewState var name = ""
    @ViewState var target = ""
    @ViewState var action = ""
    @ViewState var ask = false
    func prompt(_ op: String, _ deck: String = "") { action = op; target = deck; name = deck; ask = true }
    var body: some View {
        List {
            let queue = s.db.words.queue(Date())
            ForEach(s.db.words.decks, id: \.self) { deck in
                let cards = s.db.words.cards.filter { $0.deck == deck }
                let due = queue.filter { $0.deck == deck }
                HStack(spacing: 12) {
                    Button { s.path.append(.learn(deck)) } label: {
                        HStack(spacing: 12) {
                            LazyVGrid(columns: [.init(.fixed(30), spacing: 0), .init(.fixed(30), spacing: 0)], spacing: 0) {
                                ForEach(0..<4, id: \.self) { i in
                                    if i < cards.count { Art(card: cards[i]).frame(width: 30, height: 30).clipped() }
                                    else { Color.bar.opacity(0.12).frame(width: 30, height: 30) }
                                }
                            }.frame(width: 60, height: 60).clipShape(RoundedRectangle(cornerRadius: 9))
                            VStack(alignment: .leading, spacing: 8) {
                                Text(deck).font(.headline).lineLimit(2)
                                HStack(spacing: 9) {
                                    Text("\(cards.count) 张").foregroundStyle(.secondary)
                                    count(due.filter { $0.progress.phase == .fresh }.count, "新", .blue)
                                    count(due.filter { [.learning,.relearn].contains($0.progress.phase) }.count, "学习", .red)
                                    count(due.filter { $0.progress.phase == .review }.count, "到期", .green)
                                    if due.isEmpty { Image(systemName: "checkmark.circle").foregroundStyle(.green) }
                                }.font(.caption)
                            }
                            Spacer(minLength: 0)
                        }.contentShape(Rectangle())
                    }.buttonStyle(.plain)
                    Menu {
                        Button("浏览器") { s.path.append(.browse(deck)) }
                        Button("添加单词") { s.edit = Card(deck: deck) }
                        Button("重命名") { prompt("重命名", deck) }
                        Button("重置学习进度") { prompt("重置学习进度", deck) }
                        Button("删除牌组", role: .destructive) { prompt("删除牌组", deck) }
                    } label: { Image(systemName:"ellipsis").frame(width: 30, height: 44) }
                }.padding(.vertical, 6)
            }
            let today = s.db.words.today(Date())
            Text("今日已复习 \(today.count) 次 · 待学 \(queue.count) 张").font(.subheadline)
                .foregroundStyle(.secondary).listRowSeparator(.hidden)
            Color.clear.frame(height: 78).listRowSeparator(.hidden)
        }.listStyle(.plain)
            .fab { s.edit = Card(deck: s.db.words.decks.first ?? "我的单词") }
            .toolbar {
                Button("搜索", systemImage: "magnifyingglass") { s.show(.browse) }
                Menu {
                    Button("新建牌组") { prompt("新建牌组") }
                    Button("导入内置词库") {
                        do { s.db.restore(try Library.seed()); s.save() } catch { s.warning = error.localizedDescription }
                    }
                } label: { Image(systemName: "ellipsis.circle") }
            }
            .alert(LocalizedStringKey(action), isPresented: $ask) {
                if action == "重命名" || action == "新建牌组" { TextField("牌组名称", text: $name) }
                Button("取消", role: .cancel) {}
                Button("确定", role: action == "删除牌组" ? .destructive : nil) {
                    switch action {
                    case "删除牌组":
                        s.db.words.decks.removeAll { $0 == target }
                        s.db.words.cards.removeAll { $0.deck == target }
                        s.db.deckLinks = s.db.deckLinks.filter { $0.value != target }
                    case "重置学习进度": s.db.reset(deck: target)
                    case "重命名": s.db.rename(target, name.clean)
                    default:
                        if !name.clean.isEmpty, !s.db.words.decks.contains(name.clean) { s.db.words.decks.append(name.clean) }
                    }
                    s.save()
                }
            } message: {
                if action == "删除牌组" { Text("将删除「\(target)」的全部卡片，无法撤销。") }
                else if action == "重置学习进度" { Text("将「\(target)」的全部卡片恢复为新卡？") }
            }
    }
    @ViewBuilder func count(_ n: Int, _ label: LocalizedStringKey, _ color: Color) -> some View {
        if n > 0 { HStack(spacing: 2) { Text("\(n)").bold().foregroundStyle(color); Text(label) } }
    }
}

struct Browser: View {
    @EnvironmentObject var s: Store
    @ViewState var deck: String = ""
    @ViewState var query = ""
    @ViewState var filter = "全部"
    var body: some View {
        let list = s.db.words.cards.filter { c in
            (deck.isEmpty || c.deck == deck) &&
            (filter == "全部" || (filter == "已加星" && c.starred) || c.progress.phase.rawValue == filter) &&
            (query.isEmpty || (c.word + " " + c.meaning + " " + c.example).localizedCaseInsensitiveContains(query))
        }
        List {
            HStack {
                Picker("牌组", selection: $deck) {
                    Text("所有牌组").tag("")
                    ForEach(s.db.words.decks, id: \.self) { Text($0).tag($0) }
                }
                Spacer()
                Picker("状态", selection: $filter) {
                    ForEach(["全部","已加星"] + Progress.Phase.allCases.map(\.rawValue), id: \.self) { Text(LocalizedStringKey($0)).tag($0) }
                }
            }.labelsHidden().pickerStyle(.menu)
            ForEach(list) { c in
                HStack {
                    Button { s.path.append(.detail(c.id)) } label: {
                        HStack {
                            Art(card: c).frame(width: 46, height: 46).clipShape(RoundedRectangle(cornerRadius: 8))
                            VStack(alignment: .leading, spacing: 4) {
                                Text(c.word).font(.headline)
                                Text(c.meaning.plain).font(.subheadline).foregroundStyle(.secondary).lineLimit(2)
                            }
                            Spacer()
                            Text(c.level).font(.caption).foregroundStyle(Color.fab)
                        }.contentShape(Rectangle())
                    }.buttonStyle(.plain)
                    Star(card: c)
                }.padding(.vertical, 3)
            }
            if list.isEmpty { Text("没有符合条件的卡片").foregroundStyle(.secondary) }
            Color.clear.frame(height: 72)
        }.listStyle(.plain).searchable(text: $query, prompt: "搜索单词或释义")
            .navigationTitle("浏览器").fab { s.edit = Card(deck: deck.isEmpty ? (s.db.words.decks.first ?? "我的单词") : deck, word: query) }
    }
}

struct Star: View {
    @EnvironmentObject var s: Store
    let card: Card
    var body: some View {
        Button { s.favorite(card.id) } label: {
            Image(systemName: card.starred ? "star.fill" : "star").foregroundStyle(.orange).frame(width: 32, height: 36)
        }.buttonStyle(.borderless).accessibilityLabel(card.starred ? "取消加星" : "加星")
    }
}

struct Flash: View {
    @EnvironmentObject var s: Store
    let card: Card
    let reveal: Bool
    var body: some View {
        VStack(spacing: 15) {
            if reveal || s.db.words.showArt {
                Art(card: card).frame(width: 176, height: 176).clipShape(RoundedRectangle(cornerRadius: 18))
            }
            HStack {
                Text(card.word).font(.largeTitle.bold()).minimumScaleFactor(0.7).multilineTextAlignment(.center)
                Button("朗读", systemImage: "speaker.wave.2.fill") { s.speak(card.word) }.labelStyle(.iconOnly)
            }
            Text([card.phonetic,card.pos,card.level].filter { !$0.isEmpty }.joined(separator: "    ")).foregroundStyle(.secondary)
            if reveal {
                Divider()
                Text(card.meaning.plain).font(.title3.bold())
                if !card.example.isEmpty {
                    Button { s.speak(card.example) } label: {
                        Label(card.example.plain, systemImage: "speaker.wave.2").multilineTextAlignment(.leading)
                    }.frame(maxWidth: .infinity, alignment: .leading)
                    Text(card.exampleZh.plain).foregroundStyle(.secondary).frame(maxWidth: .infinity, alignment: .leading)
                }
                if !card.tip.isEmpty {
                    Label(card.tip.plain, systemImage: "lightbulb").frame(maxWidth: .infinity, alignment: .leading)
                        .padding().background(.orange.opacity(0.11), in: RoundedRectangle(cornerRadius: 12))
                }
                if let key = card.episodeKey, let cue = card.cueIndex, s.db.lessons.contains(where: { $0.id == key && $0.episode.cues.indices.contains(cue) }) {
                    Button("回听原句", systemImage: "headphones") { s.path.append(.lesson(key,cue)) }
                }
            }
        }.padding(20).frame(maxWidth: .infinity).textSelection(.enabled)
    }
}

struct Detail: View {
    @EnvironmentObject var s: Store
    let id: UUID
    @ViewState var op = ""
    @ViewState var confirm = false
    var body: some View {
        if let c = s.db.words.cards.first(where: { $0.id == id }) {
            ScrollView {
                Flash(card: c, reveal: true)
                VStack(spacing: 12) {
                    LabeledContent("状态", value: c.progress.phase.rawValue)
                    LabeledContent("复习次数", value: "\(c.progress.reps)")
                    LabeledContent("遗忘次数", value: "\(c.progress.lapses)")
                    LabeledContent("当前间隔", value: "\(c.progress.days) 天")
                    LabeledContent("熟练度", value: c.progress.ease.formatted(.percent.precision(.fractionLength(0))))
                    LabeledContent("下次复习", value: c.progress.due <= Date() ? "现在可以复习" : c.progress.due.formatted())
                }.padding().background(Color(uiColor: .secondarySystemBackground), in: RoundedRectangle(cornerRadius: 12)).padding()
            }.navigationTitle(c.deck)
                .toolbar {
                    Star(card: c)
                    Button("编辑单词", systemImage: "pencil") { s.edit = c }
                    Menu {
                        Button("重置进度") { op = "重置进度"; confirm = true }
                        Button("删除", role: .destructive) { op = "删除"; confirm = true }
                    } label: { Image(systemName: "ellipsis.circle") }
                }
                .alert(LocalizedStringKey(op), isPresented: $confirm) {
                    Button("取消", role: .cancel) {}
                    Button("确定", role: .destructive) {
                        if op == "删除" { s.db.words.cards.removeAll { $0.id == id }; s.path.removeLast() }
                        else { s.db.reset(id: id) }
                        s.save()
                    }
                } message: { Text(c.word) }
        }
    }
}

struct Study: View {
    @EnvironmentObject var s: Store
    let deck: String
    @ViewState var revealed = false
    @ViewState var now = Date()
    @ViewState var start = Date()
    @ViewState var undoID: UUID?
    @ViewState var current: UUID?
    var body: some View {
        let queue = s.db.words.queue(now, deck: deck)
        let card = queue.first { $0.id == current } ?? queue.first
        VStack {
            if let card {
                HStack {
                    Text("待学 \(queue.count) 张").font(.subheadline).foregroundStyle(.secondary)
                    Spacer()
                    Star(card: card)
                    Button("编辑单词", systemImage: "pencil") { s.edit = card }.labelStyle(.iconOnly)
                }.padding(.horizontal)
                ScrollView { Flash(card: card, reveal: revealed) }.id(card.id)
                if revealed {
                    HStack(spacing: 7) {
                        ForEach(Grade.allCases, id: \.rawValue) { g in
                            Button {
                                let t = Date()
                                s.db.words.answer(card.id,g,at:t)
                                s.db.durations[t] = min(600, t.timeIntervalSince(start))
                                s.save()
                                undoID = card.id
                                current = nil
                                revealed = false
                                now = t
                            } label: {
                                VStack {
                                    Text(card.progress.next(g, at: now).label).font(.caption2).minimumScaleFactor(0.65).lineLimit(1)
                                    Text(LocalizedStringKey(g.label)).bold()
                                }.frame(maxWidth: .infinity).padding(.vertical, 11)
                                    .background([Color.red,.orange,.green,.blue][g.rawValue-1].opacity(0.15), in: RoundedRectangle(cornerRadius: 11))
                            }.foregroundStyle([Color.red,.orange,.green,.blue][g.rawValue-1])
                        }
                    }.padding(.horizontal)
                } else {
                    Button { revealed = true; if s.db.words.readExample { s.speak(card.example) } } label: {
                        Text("显示答案").frame(maxWidth: .infinity).padding(.vertical, 9)
                    }.buttonStyle(.borderedProminent).padding(.horizontal)
                }
            } else {
                ContentUnavailableView("今天的任务完成了", systemImage: "checkmark.circle", description: Text("可以到浏览器里提前学习。"))
                if let due = s.db.words.cards.filter({ $0.deck == deck && [.learning,.relearn].contains($0.progress.phase) && $0.progress.due > now }).map(\.progress.due).min() {
                    Text("下一张学习卡片").foregroundStyle(.secondary)
                    Text(due, style: .timer).monospacedDigit()
                }
                Button("返回牌组") { s.show(.decks) }
            }
        }.navigationTitle(deck)
            .toolbar {
                Button("撤销上一步", systemImage: "arrow.uturn.backward") {
                    guard let last = s.db.words.history.last, last.id == undoID else { return }
                    s.db.durations.removeValue(forKey: last.date)
                    s.db.words.undo()
                    s.save()
                    current = undoID
                    undoID = nil
                    revealed = false
                    now = Date()
                }.disabled(undoID == nil)
            }
            .task(id: card?.id) {
                start = Date()
                if let card {
                    current = card.id
                    if s.db.words.readWord { s.speak(card.word) }
                } else {
                    while !Task.isCancelled {
                        try? await Task.sleep(for: .seconds(1))
                        now = Date()
                    }
                }
            }
    }
}

struct EditCard: View {
    @EnvironmentObject var s: Store
    @Environment(\.dismiss) private var dismiss
    @ViewState var card: Card
    @ViewState private var image: PhotosPickerItem?
    @ViewState private var picture: Data?
    @ViewState private var busy = false
    @ViewState private var message = ""
    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("牌组", selection: $card.deck) {
                        ForEach(s.db.words.decks + (s.db.words.decks.contains(card.deck) ? [] : [card.deck]), id: \.self) { Text($0).tag($0) }
                    }
                    TextField("单词", text: $card.word).autocorrectionDisabled().textInputAutocapitalization(.never)
                    Button("AI 生成卡片", systemImage: "sparkles") { generate() }.disabled(busy || card.word.clean.isEmpty)
                    if busy { ProgressView() }
                    if !message.isEmpty { Text(message).font(.footnote) }
                } footer: { Text("只填写空白项，不覆盖已有内容。AI 使用智谱服务，可能收费。") }
                Section {
                    TextField("音标", text: $card.phonetic)
                    TextField("等级", text: $card.level)
                    TextField("词性", text: $card.pos)
                    TextField("释义", text: $card.meaning, axis: .vertical)
                    TextField("记忆技巧", text: $card.tip, axis: .vertical)
                    TextField("英文例句", text: $card.example, axis: .vertical)
                    TextField("例句翻译", text: $card.exampleZh, axis: .vertical)
                }
                Section {
                    if let picture, let img = UIImage(data: picture) { Image(uiImage: img).resizable().scaledToFit() }
                    else if !card.illustration.isEmpty { Art(card: card).frame(width: 160, height: 160).clipped() }
                    PhotosPicker("选择图片", selection: $image, matching: .images)
                    Button("移除插图", role: .destructive) { picture = nil; image = nil; card.illustration = "" }
                }
            }.navigationTitle(s.db.words.cards.contains(where: { $0.id == card.id }) ? "编辑单词" : "添加单词").barStyle()
                .onChange(of: image) { _, value in
                    Task { if let bytes = try? await value?.loadTransferable(type: Data.self) { picture = bytes } }
                }
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("保存") {
                            do {
                                card.word = card.word.clean
                                if let picture, let jpg = UIImage(data: picture)?.preparingThumbnail(of: CGSize(width: 1000, height: 1000))?.jpegData(compressionQuality: 0.87) {
                                    card.illustration = "custom-\(UUID().uuidString).jpg"
                                    try jpg.write(to: storage.appendingPathComponent(card.illustration), options: .atomic)
                                }
                                var next = s.db
                                next.saveCard(card)
                                try s.commit(next)
                                dismiss()
                            } catch { message = error.localizedDescription }
                        }.disabled(card.word.clean.isEmpty || busy)
                    }
                }
        }
    }
    func generate() {
        busy = true
        message = ""
        Task {
            defer { busy = false }
            do {
                let result = try await AI.words(card.word, level: nil)
                guard let first = result.first else { throw AI.invalid }
                first.fill(&card)
                if AI.useImage && picture == nil && card.illustration.isEmpty { picture = try await AI.image(card.word) }
            } catch { message = error.localizedDescription }
        }
    }
}
