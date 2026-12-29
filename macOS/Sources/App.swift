import SwiftUI
import AVFoundation
import UniformTypeIdentifiers

enum Page: String, CaseIterable {
    case study = "今日学习", library = "全部单词", stars = "我的收藏", listen = "播客精听", stats = "学习统计", settings = "设置"
    var icon: String {
        switch self {
        case .study: return "square.stack.3d.up"
        case .library: return "books.vertical"
        case .stars: return "star"
        case .listen: return "headphones"
        case .stats: return "chart.bar"
        case .settings: return "gearshape"
        }
    }
}

enum Modal: Identifiable {
    case edit(Card), deck(String?), settings, phoneSync, illustrate
    var id: String {
        switch self {
        case .edit(let c): return c.id.uuidString
        case .deck(let name): return "deck" + (name ?? "")
        case .phoneSync: return "phoneSync"
        case .settings: return "settings"
        case .illustrate: return "illustrate"
        }
    }
}

@MainActor final class Store: ObservableObject {
    @Published var data = CollectionData()
    @Published var page = Page.study
    @Published var book: String?
    @Published var modal: Modal?
    @Published var message: String?
    @Published var selection: UUID?
    @Published var now = Date()
    @Published var focus: UUID?
    @Published var revealed = false
    @Published var query = ""
    @Published var phase: Progress.Phase?
    @Published var replay: Card?
    @Published var searchRequest: UUID?
    let speaker = AVSpeechSynthesizer()
    let saveURL: URL
    var loadFailure: String?

    init(preview: Bool = false) {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        saveURL = base.appendingPathComponent("com.picwords.vocabulary.mac/collection.json")
        do {
            if !preview && FileManager.default.fileExists(atPath: saveURL.path) {
                data = try JSONDecoder().decode(CollectionData.self, from: Data(contentsOf: saveURL))
            } else {
                data = try CollectionData.seed(Bundle.main.resourceURL!.appendingPathComponent("vocab.json"))
            }
        } catch {
            loadFailure = "词库无法载入，原文件已保留。\n\(error.localizedDescription)\n\(saveURL.path)"
        }
    }

    @discardableResult func change(_ update: (inout CollectionData) -> Void) -> Bool {
        guard loadFailure == nil else { return false }
        var copy = data
        update(&copy)
        do {
            try copy.write(to: saveURL)
            data = copy
            return true
        } catch {
            message = "保存失败，未应用修改。\n\(error.localizedDescription)"
            return false
        }
    }

    var queue: [Card] { data.queue(now, deck: book) }
    var current: Card? {
        let values = queue
        return values.first { $0.id == focus } ?? values.first
    }
    var visible: [Card] {
        data.cards.filter { c in
            (book == nil || c.deck == book) && (page != .stars || c.starred) &&
            (phase == nil || c.progress.phase == phase) &&
            (query.clean.isEmpty || [c.word, c.meaning, c.example.plain, c.tip].contains { $0.localizedCaseInsensitiveContains(query.clean) })
        }
    }

    func navigate(_ to: Page, _ deck: String? = nil) {
        speaker.stopSpeaking(at: .immediate)
        page = to; book = deck; query = ""; phase = nil; selection = nil
        now = Date(); focus = nil; revealed = false
    }
    func speak(_ text: String) {
        speaker.stopSpeaking(at: .immediate)
        let request = AVSpeechUtterance(string: text.plain)
        request.voice = AVSpeechSynthesisVoice(language: data.voice)
        request.rate = 0.46
        speaker.speak(request)
    }
    func star(_ c: Card) {
        change { d in
            if let i = d.cards.firstIndex(where: { $0.id == c.id }) { d.cards[i].starred.toggle() }
        }
    }
    func grade(_ c: Card, _ grade: Grade) {
        guard revealed, current?.id == c.id, modal == nil else { return }
        let time = Date()
        if change({ $0.answer(c.id, grade, at: time) }) {
            speaker.stopSpeaking(at: .immediate)
            now = time; focus = nil; revealed = false
        }
    }
    var canUndo: Bool {
        guard let last = data.history.last, last.date >= Progress.day(now),
              let c = data.cards.first(where: { $0.id == last.id }) else { return false }
        return book == nil || book == c.deck
    }
    func undo() {
        guard canUndo, let last = data.history.last else { return }
        if change({ $0.undo() }) { focus = last.id; revealed = true; now = Date() }
    }
    func add(example: String = "") {
        modal = .edit(Card(deck: book ?? "我的单词", example: example))
    }
    func importWords() {
        let panel = NSOpenPanel()
        panel.allowedContentTypes = [.tabSeparatedText, .plainText]
        panel.message = "导入为新词书，每行用制表符分隔单词、释义、记忆提示和例句。"
        guard panel.runModal() == .OK, let url = panel.url else { return }
        do {
            let base = url.deletingPathExtension().lastPathComponent
            var name = base, index = 2
            while data.decks.contains(name) { name = "\(base) \(index)"; index += 1 }
            let cards = try TSV.parse(String(contentsOf: url, encoding: .utf8), deck: name)
            if change({ $0.decks.append(name); $0.cards += cards }) { navigate(.library, name) }
        } catch { message = error.localizedDescription }
    }
    func exportWords() {
        let panel = NSSavePanel()
        panel.nameFieldStringValue = (book ?? page.rawValue).replacingOccurrences(of: "/", with: "-") + ".tsv"
        guard panel.runModal() == .OK, let url = panel.url else { return }
        do { try TSV.export(visible).write(to: url, atomically: true, encoding: .utf8) }
        catch { message = error.localizedDescription }
    }
}

#if !SMOKE
@main struct VocabularyApp: App {
    @StateObject private var store = Store()
    var body: some Scene {
        Window("Vocabulary", id: "main") {
            Root().environmentObject(store)
                .frame(minWidth: 930, minHeight: 660)
                .onAppear { NSApp.activate(ignoringOtherApps: true) }
        }
        .defaultSize(width: 1120, height: 780)
        .windowStyle(.hiddenTitleBar)
        .commands {
            CommandGroup(replacing: .newItem) {
                Button("添加单词") { store.add() }.keyboardShortcut("n")
                Button("新建词书") { store.modal = .deck(nil) }.keyboardShortcut("n", modifiers: [.command,.shift])
                Divider()
                Button("导入词书…") { store.importWords() }.keyboardShortcut("i")
            }
            CommandGroup(replacing: .appSettings) {
                Button("设置…") { store.modal = .settings }.keyboardShortcut(",")
            }
            CommandMenu("学习") {
                Button("今日学习") { store.navigate(.study) }.keyboardShortcut("1")
                Button("全部单词") { store.navigate(.library) }.keyboardShortcut("2")
                Button("播客精听") { store.navigate(.listen) }.keyboardShortcut("3")
                Button("搜索单词") { store.navigate(.library); store.searchRequest = UUID() }.keyboardShortcut("f")
            }
        }
    }
}
#endif
