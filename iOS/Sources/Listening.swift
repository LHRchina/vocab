import SwiftUI
import AVFoundation

struct Listening: View {
    @EnvironmentObject var s: Store
    @EnvironmentObject var p: Player
    @ViewState var remove: Lesson?
    var body: some View {
        List {
            ForEach(s.db.lessons) { item in
                Button { s.path.append(.lesson(item.id,nil)) } label: {
                    HStack(spacing: 14) {
                        Image(systemName: p.key == item.id && p.playing ? "waveform" : "headphones")
                            .font(.title2).frame(width: 54,height: 54).background(Color.bar.opacity(0.12),in: RoundedRectangle(cornerRadius: 12)).foregroundStyle(Color.fab)
                        VStack(alignment:.leading,spacing:6) {
                            Text(item.episode.title).font(.headline).lineLimit(2)
                            if !item.episode.series.isEmpty { Text(item.episode.series).font(.subheadline).lineLimit(1).foregroundStyle(.secondary) }
                            let time = p.key == item.id ? p.position : UserDefaults.standard.double(forKey: "time." + item.id)
                            let total = p.key == item.id ? p.length : item.episode.cues.last?.end ?? 0
                            HStack {
                                Text("\(item.episode.cues.count) 句")
                                if total > 0 { Text(clock(total)) }
                                if time > 0 { Text("听至 \(clock(time))").foregroundStyle(Color.fab) }
                            }.font(.caption).foregroundStyle(.secondary)
                            if time > 0 && total > 0 { ProgressView(value: min(time / total,1)) }
                        }
                        Spacer(minLength: 0)
                    }.padding(.vertical,7).contentShape(Rectangle())
                }.buttonStyle(.plain)
                    .swipeActions { Button("删除",role:.destructive) { remove = item } }
                    .contextMenu { Button("删除",role:.destructive) { remove = item } }
            }
            Color.clear.frame(height: 72).listRowSeparator(.hidden)
        }.listStyle(.plain).fab { s.imported = true }
            .toolbar {
                Button("同步") { s.sync = true }
                Menu {
                    Button("导入音频") { s.imported = true }
                    Button("恢复内置节目") {
                        do {
                            for item in try Library.seed().lessons where !s.db.lessons.contains(where: { $0.id == item.id }) { s.db.lessons.append(item) }
                            s.save()
                        } catch { s.warning = error.localizedDescription }
                    }
                } label: { Image(systemName: "ellipsis.circle") }
            }
            .sheet(isPresented: $s.imported) { LocalImport() }
            .alert("删除节目",isPresented: Binding(get:{remove != nil},set:{if !$0 { remove = nil }}),presenting:remove) { item in
                Button("取消",role:.cancel) {}
                Button("删除",role:.destructive) {
                    if p.key == item.id { p.clear() }
                    var next = s.db
                    next.lessons.removeAll { $0.id == item.id }
                    do {
                        try s.commit(next)
                        if !bundledKeys.contains(item.id) && !next.lessons.contains(where: { $0.url == item.url }) {
                            try? FileManager.default.removeItem(at:item.url)
                        }
                        UserDefaults.standard.removeObject(forKey: "time." + item.id)
                    } catch { s.warning = error.localizedDescription }
                }
            } message: { item in Text(item.episode.title) }
    }
}

struct LessonScreen: View {
    @EnvironmentObject var s: Store
    @EnvironmentObject var p: Player
    let key: String
    let startAt: Int?
    @ViewState var tab = 1
    @ViewState var translating = false
    @ViewState var extracting = false
    @ViewState var shown: Int?
    @ViewState var lookup: String?
    @ViewState var index = 0
    @ViewState var follow = true
    @ViewState var filter = ""
    @ViewState var status = ""
    @ViewState var loaded = false
    var body: some View {
        if let item = s.db.lessons.first(where: { $0.id == key }) {
            let lines = item.episode.cues
            VStack(spacing: 0) {
                if !lines.isEmpty {
                    Picker("学习内容", selection: $tab) {
                        Text("听前问题").tag(0)
                        Text("字幕").tag(1)
                        Text("词频表").tag(2)
                        Text("听后问题").tag(3)
                    }.pickerStyle(.segmented).padding(.horizontal,10).padding(.vertical,8)
                        .onChange(of:tab) { _, t in if t != 1 { p.pause() } }
                }
                if !status.isEmpty { Text(status).font(.caption).foregroundStyle(.secondary).padding(5) }
                if let msg = p.error { Text(msg).foregroundStyle(.red) }
                if lines.isEmpty {
                    ContentUnavailableView(item.episode.title, systemImage: "waveform", description: Text("本期没有字幕"))
                } else if tab == 1 { captions(item) }
                else if tab == 2 { terms(item) }
                else {
                    List {
                        let questions = tab == 0 ? item.practice.before : item.practice.after
                        ForEach(questions.indices,id:\.self) { i in
                            QuestionView(question: questions[i], id: key + ".\(tab).\(i)", number: i+1) { replay($0) }
                        }
                    }.listStyle(.plain).id(tab)
                }
                Transport()
            }.navigationTitle(item.episode.title)
                .toolbar {
                    if !lines.isEmpty {
                        Button("隐藏字幕",systemImage: p.hidden ? "eye.slash" : "eye") { p.hidden.toggle(); shown = nil }
                        Menu {
                            Button("提取单词") { p.pause(); extracting = true }
                            Button("翻译字幕") { translate(item) }.disabled(translating)
                            if let name = s.db.deckLinks[key] { Button("查看牌组") { s.path.append(.browse(name)) } }
                            Toggle("自动跟随",isOn:$follow)
                        } label: { Image(systemName: "ellipsis.circle") }
                    }
                }
                .onAppear {
                    p.load(item, at: loaded ? nil : startAt)
                    loaded = true
                }
                .sheet(isPresented: $extracting) { Extract(item: item) }
                .confirmationDialog(lookup ?? "",isPresented:Binding(get:{lookup != nil},set:{ if !$0 { lookup = nil } }), titleVisibility:.visible,presenting: lookup) { word in
                    if let card = s.db.words.cards.first(where: { $0.word.lowercased() == word.lowercased() }) {
                        Button("查看卡片 · \(card.meaning.plain)") { s.path.append(.detail(card.id)) }
                    } else {
                        Button("添加单词") {
                            let deck = s.db.deckLinks[key] ?? item.episode.title
                            s.edit = Card(deck: deck, word: word, example:lines[index].text, episodeKey:key,cueIndex:index)
                        }
                    }
                    Button("朗读") { s.speak(word) }
                    Button("取消",role:.cancel) {}
                }
        }
    }
    func replay(_ i: Int) { tab = 1; follow = true; p.jump(i) }
    func terms(_ item: Lesson) -> some View {
        VStack {
            TextField("搜索单词", text: $filter).textFieldStyle(.roundedBorder).padding(.horizontal)
            List(item.terms.filter { filter.isEmpty || $0.word.localizedCaseInsensitiveContains(filter) }, id:\.word) { term in
                HStack {
                    Button { replay(term.index) } label: {
                        HStack {
                            Text(term.word).foregroundStyle(.primary)
                            Spacer()
                            Text("× \(term.count)").foregroundStyle(.secondary)
                            Image(systemName: "play.circle")
                        }
                    }
                    Button("查看卡片",systemImage:"plus.circle") { lookup = term.word; index = term.index }.labelStyle(.iconOnly)
                }.buttonStyle(.borderless)
            }.listStyle(.plain)
        }
    }
    func captions(_ item: Lesson) -> some View {
        ScrollViewReader { reader in
            let rows = item.episode.cues
            ScrollView {
                LazyVStack(spacing: 3) {
                    ForEach(rows.indices, id: \.self) { i in
                        let row = rows[i]
                        let current = p.active == i
                        HStack(alignment:.top,spacing: 10) {
                            Button { p.jump(i) } label: {
                                VStack(spacing:6) {
                                    Text(clock(row.start)).font(.caption.monospacedDigit())
                                    Image(systemName:current && p.playing ? "waveform" : "play.circle")
                                }.frame(width: 43, height: 46)
                            }.buttonStyle(.plain).foregroundStyle(Color.fab)
                            VStack(alignment:.leading,spacing:5) {
                                if p.hidden && shown != i {
                                    Button("点这里显示这一句") { shown = i }.font(.subheadline)
                                } else {
                                    Text(interactive(row.text)).font(.body).lineSpacing(4)
                                        .tint(current ? Color.fab : Color.primary)
                                        .environment(\.openURL, OpenURLAction { url in
                                            p.pause()
                                            index = i
                                            lookup = url.lastPathComponent
                                            return .handled
                                        })
                                    if item.translations.indices.contains(i), !item.translations[i].isEmpty {
                                        Text(item.translations[i]).font(.subheadline).foregroundStyle(.secondary)
                                    }
                                }
                            }.frame(maxWidth:.infinity, alignment:.leading)
                        }.padding(10).background(current ? Color.bar.opacity(0.13) : Color.clear,in:RoundedRectangle(cornerRadius:12))
                            .id(i).contentShape(Rectangle()).onTapGesture { if !p.hidden && lookup == nil { p.jump(i) } }
                    }
                }.padding(.horizontal, 6)
            }
            .simultaneousGesture(DragGesture(minimumDistance:16).onChanged { _ in follow = false })
            .onChange(of: p.active,initial:true) { _, i in if let i, follow { reader.scrollTo(i,anchor:.center) } }
            .overlay(alignment:.bottomTrailing) {
                if !follow { Button("回到当前句") { follow = true; reader.scrollTo(p.active ?? 0,anchor:.center) }.buttonStyle(.borderedProminent).padding() }
            }
        }
    }
    func interactive(_ text: String) -> AttributedString {
        var a = AttributedString(text)
        for word in text.matches(of: /[A-Za-z]+(?:['’-][A-Za-z]+)*/) {
            guard let r = Range(word.range,in:a) else { continue }
            a[r].link = URL(string:"picwords-word://lookup")?.appendingPathComponent(String(word.output))
            a[r].underlineStyle = nil
        }
        return a
    }
    func translate(_ item:Lesson) {
        translating = true
        Task {
            defer { translating = false }
            do {
                let lines = item.episode.cues
                var values = item.translations.isEmpty ? Array(repeating:"",count:lines.count) : item.translations
                for i in stride(from:0,to:lines.count,by:20) {
                    let end = min(i+20,lines.count)
                    let indexes = (i..<end).filter { values[$0].isEmpty }
                    if indexes.isEmpty { continue }
                    status = "翻译中 \(i) / \(lines.count)"
                    let output = try await AI.translate(indexes.map { lines[$0].text })
                    guard let at = s.db.lessons.firstIndex(where: { $0.id == key && $0.episode.cues.count == lines.count }) else { break }
                    for (j,k) in indexes.enumerated() { values[k] = output[j] }
                    s.db.lessons[at].translations = values
                    s.save()
                }
                status = "字幕翻译完成"
            } catch { status = error.localizedDescription }
        }
    }
}

struct QuestionView: View {
    let question: PracticeItem
    let id: String
    let number: Int
    var replay: (Int) -> Void
    @ViewState var answer = ""
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("\(number). " + question.question).font(.headline)
            TextField("用英语回答",text:$answer,axis:.vertical).lineLimit(2...6).textFieldStyle(.roundedBorder)
                .onAppear { answer = UserDefaults.standard.string(forKey: "answer."+id) ?? "" }
                .onChange(of:answer) { _, text in UserDefaults.standard.set(text,forKey:"answer."+id) }
            DisclosureGroup("提示与参考") {
                VStack(alignment:.leading,spacing:6) {
                    Text(question.chinese).foregroundStyle(.secondary)
                    Text(question.hint).textSelection(.enabled)
                }.frame(maxWidth:.infinity,alignment:.leading)
            }
            if let cue = question.cue { Button("回听原句",systemImage:"headphones") { replay(cue) }.buttonStyle(.borderless) }
        }.padding(.vertical,8)
    }
}
