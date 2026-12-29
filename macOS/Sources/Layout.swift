import SwiftUI

extension Color {
    static func adaptive(_ day: Int, _ night: Int) -> Color {
        Color(nsColor: NSColor(name: nil) { a in
            let rgb = a.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua ? night : day
            return NSColor(srgbRed: CGFloat(rgb >> 16) / 255, green: CGFloat((rgb >> 8) & 255) / 255, blue: CGFloat(rgb & 255) / 255, alpha: 1)
        })
    }
    static let brand = adaptive(0x554ed1, 0xb3aeff)
    static let ink = adaptive(0x23263c, 0xf2f2fa)
    static let muted = adaptive(0x686d83, 0xb1b4ca)
    static let canvas = adaptive(0xf7f8fc, 0x171822)
    static let paper = adaptive(0xffffff, 0x242535)
    static let rail = adaptive(0xeff0f8, 0x1c1d29)
    static let action = Color(red: 0.335, green: 0.30, blue: 0.82)
    static let line = Color.muted.opacity(0.15)
}

struct ActionStyle: ButtonStyle {
    var primary = true
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.font(.system(size: 13, weight: .semibold))
            .padding(.horizontal, 15).frame(height: 35)
            .foregroundStyle(primary ? Color.white : Color.brand)
            .background(primary ? Color.action : Color.brand.opacity(0.1), in: RoundedRectangle(cornerRadius: 10))
            .opacity(configuration.isPressed ? 0.65 : 1).contentShape(Rectangle())
    }
}

struct Tool: View {
    var symbol: String
    var title: String
    var color = Color.muted
    let action: () -> Void
    @State private var hover = false
    var body: some View {
        Button(action: action) {
            Image(systemName: symbol).font(.system(size: 16, weight: .medium))
                .frame(width: 32, height: 32)
                .foregroundStyle(hover ? .brand : color)
                .background(hover ? Color.brand.opacity(0.1) : .clear, in: Circle())
                .contentShape(Rectangle())
        }.buttonStyle(.plain).help(title).accessibilityLabel(title).onHover { hover = $0 }
    }
}

struct SideRow: View {
    var icon: String, name: String, selected: Bool
    var count: Int? = nil
    var tint: Color? = nil
    var action: () -> Void
    @State private var hover = false
    var body: some View {
        Button(action: action) {
            HStack(spacing: 11) {
                Image(systemName: icon).font(.system(size: 15, weight: .medium)).frame(width: 19).foregroundStyle(tint ?? (selected ? Color.brand : .muted))
                Text(name).font(.system(size: 14, weight: selected ? .semibold : .regular)).lineLimit(1)
                Spacer(minLength: 2)
                if let n = count { Text("\(n)").monospacedDigit().font(.system(size: 12, weight: .medium)).foregroundStyle(selected ? Color.brand : .muted) }
            }
            .foregroundStyle(selected ? Color.brand : .ink)
            .padding(.horizontal, 12).frame(height: 39)
            .background(Color.brand.opacity(selected ? 0.115 : hover ? 0.05 : 0), in: RoundedRectangle(cornerRadius: 10))
            .contentShape(Rectangle())
        }.buttonStyle(.plain).onHover { hover = $0 }.help(name)
    }
}

struct Sidebar: View {
    @EnvironmentObject var s: Store
    let palette: [Color] = [.indigo, .teal, .orange, .pink, .blue]
    func count(_ page: Page) -> Int? {
        switch page {
        case .study: return s.data.queue(s.now).count
        case .library: return s.data.cards.count
        case .stars: return s.data.cards.filter(\.starred).count
        default: return nil
        }
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 8) {
                Image(nsImage: NSApplication.shared.applicationIconImage).resizable().frame(width: 42, height: 42)
                Text("Vocabulary").font(.system(size: 21, weight: .bold, design: .rounded))
            }.padding(.leading, 5).padding(.top, 41).padding(.bottom, 23)
            ForEach(Page.allCases.dropLast(), id: \.self) { p in
                SideRow(icon: p.icon, name: p.rawValue, selected: s.page == p && s.book == nil, count: count(p)) { s.navigate(p) }
            }
            Divider().padding(.vertical, 13)
            HStack {
                Text("我的词书").font(.system(size: 12, weight: .semibold)).foregroundStyle(Color.muted)
                Spacer()
                Tool(symbol: "plus", title: "新建词书") { s.modal = .deck(nil) }
            }.padding(.leading, 12).padding(.trailing, 4)
            ScrollView {
                VStack(spacing: 3) {
                    ForEach(Array(s.data.decks.enumerated()), id: \.element) { i, book in
                        SideRow(icon: "book.closed.fill", name: book, selected: s.book == book,
                                count: s.data.cards.filter { $0.deck == book }.count, tint: palette[i % palette.count]) { s.navigate(.library, book) }
                        .contextMenu {
                            Button("学习这本词书") { s.navigate(.study, book) }
                            Button("重命名") { s.modal = .deck(book) }
                        }
                    }
                }
            }
            SideRow(icon: "iphone.and.arrow.forward", name: "同步到手机", selected: false) { s.modal = .phoneSync }
            SideRow(icon: "square.and.arrow.down", name: "导入词书", selected: false) { s.importWords() }
            SideRow(icon: Page.settings.icon, name: "设置", selected: false) { s.modal = .settings }
        }.padding(.horizontal, 14).padding(.bottom, 18).frame(width: 223).background(Color.rail)
    }
}

struct Root: View {
    @EnvironmentObject var s: Store
    @StateObject var player = ListeningPlayer()
    let timer = Timer.publish(every: 5, on: .main, in: .common).autoconnect()

    private var needsPictures: Bool { s.visible.contains { $0.illustration.isEmpty } }

    // Kept apart from the window body: together the two grow too large for the type checker.
    @ViewBuilder private func toolbar() -> some View {
        HStack(spacing: 14) {
            Text(s.book ?? s.page.rawValue).font(.system(size: 21, weight: .bold)).lineLimit(1)
            Spacer()
            if s.page != .listen {
                BackgroundImport(job: player.job) { s.navigate(.listen) }
            }
            if s.page == .study {
                Button { s.undo() } label: { Label("撤销", systemImage: "arrow.uturn.backward") }
                    .buttonStyle(.plain).foregroundStyle(Color.muted).disabled(!s.canUndo).opacity(s.canUndo ? 1 : 0.45)
                    .keyboardShortcut("z")
            } else if s.page == .library || s.page == .stars {
                Tool(symbol: "square.and.arrow.up", title: "导出当前列表为 TSV") { s.exportWords() }.disabled(s.visible.isEmpty)
                Tool(symbol: "photo.badge.plus", title: "为没有插图的单词绘制插图") { s.modal = .illustrate }.disabled(!needsPictures)
                if let deck = s.book {
                    Button("学习本书") { s.navigate(.study, deck) }.buttonStyle(ActionStyle(primary: false))
                }
            }
            Button { s.add() } label: { Label("添加单词", systemImage: "plus") }.buttonStyle(ActionStyle())
        }
    }

    var body: some View {
        Group {
            if let failure = s.loadFailure {
                ContentUnavailableView("无法打开词库", systemImage: "exclamationmark.triangle", description: Text(failure))
            } else {
                HStack(spacing: 0) {
                    Sidebar()
                    Divider()
                    VStack(spacing: 0) {
                        toolbar().padding(.horizontal, 32).frame(height: 77)
                        Divider()
                        Group {
                            switch s.page {
                            case .study: Study()
                            case .library, .stars: Browser()
                            case .listen: Listening(player: player)
                            case .stats: Statistics()
                            case .settings: EmptyView()
                            }
                        }.frame(maxWidth: .infinity, maxHeight: .infinity)
                        // Sound keeps going when the user reads elsewhere; the strip is the way back and the way to stop it.
                        if s.page != .listen, player.episode != nil, player.playing || player.position > 0 {
                            Divider()
                            MiniPlayer(player: player)
                        }
                    }
                }
            }
        }
        .foregroundStyle(Color.ink).background(Color.canvas).tint(.brand)
        .ignoresSafeArea(.container, edges: .top)
        .onReceive(timer) { time in
            if s.modal == nil { s.now = time }
        }
        .onChange(of: s.replay?.id) { _, _ in
            guard let card = s.replay, let i = card.cueIndex else { return }
            s.replay = nil
            guard let track = player.episodes.firstIndex(where: { $0.key == card.episodeKey }) else {
                s.message = "本地没有找到这期节目。"
                return
            }
            s.navigate(.listen)
            player.select(track)
            player.jump(to: i)
        }
        .sheet(item: $s.modal) { modal in
            Group {
                switch modal {
                case .edit(let c): Editor(card: c)
                case .deck(let name): DeckEditor(original: name)
                case .settings: Preferences()
                case .phoneSync: PhoneSyncSheet(player: player)
                case .illustrate: IllustrateSheet(player: player)
                }
            }.environmentObject(s).tint(.brand)
        }
        .alert("Vocabulary", isPresented: Binding(get: { s.message != nil }, set: { if !$0 { s.message = nil } })) {
            Button("好") { s.message = nil }
        } message: { Text(s.message ?? "") }
    }
}
