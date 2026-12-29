import SwiftUI
import AVFoundation
import UniformTypeIdentifiers

// Use the iOS 17-compatible property wrapper on both Xcode 16 and 27.
typealias ViewState<Value> = SwiftUI.State<Value>

extension Color {
    static let bar = Color(red: 3/255, green: 169/255, blue: 244/255)
    static let fab = Color(red: 2/255, green: 136/255, blue: 209/255)
    static let tealInk = Color(red: 0, green: 137/255, blue: 123/255)
}

enum SectionID: String, CaseIterable {
    case decks = "牌组", listen = "听力", browse = "浏览器", stats = "统计", settings = "设置"
    var icon: String {
        switch self {
        case .decks: return "square.3.layers.3d"
        case .listen: return "headphones"
        case .browse: return "magnifyingglass"
        case .stats: return "chart.pie"
        case .settings: return "gearshape"
        }
    }
}

enum Route: Hashable {
    case learn(String), detail(UUID), lesson(String, Int?), browse(String)
}

@MainActor final class Store: ObservableObject {
    @Published var db: Library
    @Published var page: SectionID = .decks
    @Published var path = [Route]()
    @Published var drawer = false
    @Published var edit: Card?
    @Published var sync = false
    @Published var invitation = ""
    @Published var warning: String?
    @Published var imported = false
    let player = Player()
    private let voice = AVSpeechSynthesizer()
    private let file = storage.appendingPathComponent("Library.json")
    private var readOnly = false

    init() {
        do {
            try FileManager.default.createDirectory(at: storage, withIntermediateDirectories: true)
            if FileManager.default.fileExists(atPath: file.path) {
                db = try JSONDecoder().decode(Library.self, from: Data(contentsOf: file))
            } else {
                db = try Library.seed()
                save()
            }
        } catch {
            db = Library(words: CollectionData(), lessons: [])
            readOnly = true
            warning = "读取学习资料失败，已暂停写入以保护原数据。请重新打开应用。"
        }
    }
    func commit(_ next: Library) throws {
        guard !readOnly else { throw ReadingError(message: "资料暂时只读") }
        try JSONEncoder().encode(next).write(to: file, options: .atomic)
        db = next
    }
    func save() {
        do { try commit(db) }
        catch { warning = "本次更改未保存，请检查存储空间。" }
    }
    func show(_ section: SectionID) {
        path.removeAll()
        page = section
        withAnimation(.easeOut(duration: 0.2)) { drawer = false }
    }
    func speak(_ text: String) {
        guard !text.isEmpty else { return }
        player.pause()
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
        voice.stopSpeaking(at: .immediate)
        let speech = AVSpeechUtterance(string: text.plain)
        speech.voice = .init(language: db.words.voice)
        speech.rate = 0.46
        voice.speak(speech)
    }
    func favorite(_ id: UUID) {
        guard let i = db.words.cards.firstIndex(where: { $0.id == id }) else { return }
        db.words.cards[i].starred.toggle()
        save()
    }
    func importFile(_ url: URL) async throws -> String {
        let fm = FileManager.default
        let stage = fm.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try fm.createDirectory(at: stage, withIntermediateDirectories: true)
        defer { try? fm.removeItem(at: stage) }
        let pack = try await Task.detached(priority: .userInitiated) {
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let pack = try TransferPackage.unpack(url, to: stage)
            for file in try fm.contentsOfDirectory(at: stage, includingPropertiesForKeys: nil) {
                let audio = try AVAudioPlayer(contentsOf: file)
                guard audio.duration > 0 else { throw TransferPackage.invalid }
            }
            return pack
        }.value
        var next = db
        let added = next.merge(pack)
        var created = [URL]()
        do {
            for file in try fm.contentsOfDirectory(at: stage, includingPropertiesForKeys: nil) {
                let dest = storage.appendingPathComponent(file.lastPathComponent)
                if !fm.fileExists(atPath: dest.path) {
                    try fm.moveItem(at: file, to: dest)
                    created.append(dest)
                }
            }
            let obsolete = Set(db.lessons.map(\.url)).subtracting(next.lessons.map(\.url))
            try commit(next)
            for url in obsolete where url.deletingLastPathComponent().standardizedFileURL.path == storage.path {
                try? fm.removeItem(at: url)
            }
        } catch {
            for file in created { try? fm.removeItem(at: file) }
            throw error
        }
        return "已同步 \(pack.episodes.count) 期节目、\(pack.cards.count) 张词卡，新增 \(added) 张。"
    }
}

@main struct PicWords: App {
    @StateObject var store = Store()
    @AppStorage("language") var language = "system"
    @Environment(\.scenePhase) private var phase
    var body: some Scene {
        WindowGroup {
            Root().environmentObject(store).environmentObject(store.player)
                .environment(\.locale, language == "system" ? Locale.current : Locale(identifier: language))
                .onChange(of: phase) { _, next in if next != .active { store.player.remember() } }
                .onOpenURL { url in
                    guard Pairing(url.absoluteString) != nil, !store.sync else { return }
                    store.edit = nil
                    store.imported = false
                    store.invitation = url.absoluteString
                    store.show(.listen)
                    store.sync = true
                }
        }
    }
}

struct Root: View {
    @EnvironmentObject var s: Store
    var body: some View {
        ZStack(alignment: .leading) {
            NavigationStack(path: $s.path) {
                Group {
                    switch s.page {
                    case .decks: Decks()
                    case .listen: Listening()
                    case .browse: Browser()
                    case .stats: Statistics()
                    case .settings: SettingsView()
                    }
                }
                .navigationTitle(LocalizedStringKey(s.page == .decks ? "图记单词" : s.page.rawValue))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .topBarLeading) {
                        Button("菜单", systemImage: "line.3.horizontal") { withAnimation(.easeOut(duration: 0.2)) { s.drawer = true } }
                    }
                }
                .navigationDestination(for: Route.self) { route in
                    Group {
                        switch route {
                        case .learn(let deck): Study(deck: deck)
                        case .detail(let id): Detail(id: id)
                        case .lesson(let key, let cue): LessonScreen(key: key, startAt: cue)
                        case .browse(let deck): Browser(deck: deck)
                        }
                    }.barStyle()
                }.barStyle()
            }.disabled(s.drawer)
            if s.drawer {
                Color.black.opacity(0.35).ignoresSafeArea().onTapGesture { withAnimation { s.drawer = false } }
                    .transition(.opacity)
                VStack(alignment: .leading, spacing: 6) {
                    VStack(alignment: .leading, spacing: 7) {
                        Text("图记单词").font(.title2.bold())
                        Text("今日待学 \(s.db.words.queue(Date()).count) 张").font(.subheadline)
                    }.padding(24).frame(maxWidth: .infinity, alignment: .leading)
                        .foregroundStyle(.white).background(Color.bar.ignoresSafeArea(edges: .top))
                    ForEach(SectionID.allCases, id: \.self) { tab in
                        Button { s.show(tab) } label: {
                            Label(LocalizedStringKey(tab.rawValue), systemImage: tab.icon)
                                .padding(.horizontal, 20).frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
                                .background(s.page == tab ? Color.bar.opacity(0.16) : .clear, in: Capsule())
                        }.buttonStyle(.plain).padding(.horizontal, 12)
                    }
                    Spacer()
                }.frame(maxWidth: 300).background(Color(uiColor: .systemBackground).ignoresSafeArea())
                    .transition(.move(edge: .leading))
            }
        }
        .tint(.fab)
        .sheet(item: $s.edit) { card in EditCard(card: card) }
        .sheet(isPresented: $s.sync, onDismiss: { s.invitation = "" }) { SyncView() }
        .alert("图记单词", isPresented: Binding(get: { s.warning != nil }, set: { if !$0 { s.warning = nil } })) {
            Button("好") { s.warning = nil }
        } message: { Text(s.warning ?? "") }
    }
}
extension View {
    func barStyle() -> some View {
        navigationBarTitleDisplayMode(.inline).toolbarBackground(Color.bar, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar).toolbarColorScheme(.dark, for: .navigationBar)
    }
    func fab(_ action: @escaping () -> Void) -> some View {
        overlay(alignment: .bottomTrailing) {
            Button(action: action) {
                Image(systemName: "plus").font(.title2).foregroundStyle(.white)
                    .frame(width: 58, height: 58).background(Color.fab, in: Circle()).shadow(color: .black.opacity(0.22), radius: 5, y: 3)
            }.accessibilityLabel("添加").padding(20)
        }
    }
}

struct SyncView: View {
    @EnvironmentObject var s: Store
    @Environment(\.dismiss) var dismiss
    @ViewState private var picker = false
    @ViewState private var busy = false
    @ViewState private var progress: Double?
    @ViewState private var message = ""
    @ViewState private var done = false
    var body: some View {
        NavigationStack {
            Form {
                if !done && !busy {
                    Section("局域网同步") {
                        Text("Mac 点「同步到手机」生成二维码。两端接入同一局域网，用 iPhone 相机扫码，或粘贴同步链接。")
                        SecureField("同步链接", text: $s.invitation).textInputAutocapitalization(.never).autocorrectionDisabled()
                        if let pairing = Pairing(s.invitation) { Text(verbatim: "Mac · " + pairing.host).foregroundStyle(.secondary) }
                        Button("确认接收") { receive(nil) }.disabled(Pairing(s.invitation) == nil)
                    }
                    Section {
                        Button("选择同步包", systemImage: "doc.zipper") { picker = true }
                    } footer: { Text("仅接收自己 Mac 的资料。保留 iPhone 上的学习记录、收藏和播放位置。") }
                }
                if busy {
                    if let progress { ProgressView(value: progress) } else { ProgressView() }
                }
                if !message.isEmpty {
                    Label(message, systemImage: done ? "checkmark.circle.fill" : busy ? "arrow.down.circle" : "exclamationmark.triangle")
                }
            }.navigationTitle("从 Mac 同步").barStyle()
                .toolbar { Button("关闭") { dismiss() }.disabled(busy) }
                .interactiveDismissDisabled(busy)
                .fileImporter(isPresented: $picker, allowedContentTypes: [.zip]) { result in
                    if case .success(let url) = result { receive(url) }
                }
        }
    }
    func receive(_ file: URL?) {
        guard !busy else { return }
        busy = true
        Task {
            defer { busy = false; progress = nil }
            var temporary: URL?
            defer { if let temporary { try? FileManager.default.removeItem(at: temporary) } }
            do {
                if file == nil, let pairing = Pairing(s.invitation) {
                    message = "正在连接 Mac…"
                    temporary = try await Transfer(pairing) { value in
                        Task { @MainActor in
                            if busy && progress != 1 {
                                progress = value
                                message = "正在接收 · \(Int(value * 100))%"
                            }
                        }
                    }.fetch()
                }
                guard let source = file ?? temporary else { throw TransferPackage.invalid }
                progress = 1
                message = "正在核对并保存…"
                message = try await s.importFile(source)
                done = true
            } catch { message = error.localizedDescription }
        }
    }
}
