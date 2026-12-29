import SwiftUI
import Charts

struct Statistics: View {
    @EnvironmentObject var s: Store
    var body: some View {
        let now = Date()
        let today = s.db.words.today(now)
        let again = today.filter { $0.grade == .again }.count
        let seconds = today.reduce(0.0) { $0 + (s.db.durations[$1.date] ?? 0) }
        List {
            Section("今天") {
                LabeledContent("复习次数",value:"\(today.count)")
                LabeledContent("重来",value:"\(again)")
                LabeledContent("记忆率",value:today.isEmpty ? "—" : "\(100 * (today.count - again) / today.count)%")
                LabeledContent("学习用时",value:clock(seconds))
            }
            Section("最近 14 天") {
                Chart(-13...0,id:\.self) { delta in
                    let day = Progress.day(now,offset:delta)
                    let end = Progress.day(now,offset:delta+1)
                    let count = s.db.words.history.filter { $0.date >= day && $0.date < end }.count
                    BarMark(x:.value("日期", day, unit:.day), y:.value("复习次数",count)).foregroundStyle(Color.fab).cornerRadius(3)
                }.frame(height:175).padding(.vertical)
            }
            Section("牌组进度") {
                ForEach(s.db.words.decks,id:\.self) { deck in
                    let list = s.db.words.cards.filter { $0.deck == deck }
                    let learned = list.filter { $0.progress.phase == .review }.count
                    VStack(alignment:.leading,spacing:9) {
                        Text(deck).font(.headline)
                        ProgressView(value:Double(learned),total:Double(max(1,list.count))).tint(.tealInk)
                        Text("已毕业 \(learned) / \(list.count)").font(.caption)
                    }.padding(.vertical,5)
                }
            }
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject var s: Store
    @AppStorage("language") var language = "system"
    @AppStorage("liveLine") var liveLine = false
    @AppStorage("textModel") var model = "glm-5.4"
    @AppStorage("effort") var effort = "high"
    @AppStorage("imageModel") var imageModel = "cogview-4"
    @AppStorage("useImage") var useImage = false
    @ViewState var apiKey = ""
    @ViewState var configured = false
    @ViewState var message = ""
    @ViewState var reset = false
    @ViewState var checking = false
    var body: some View {
        Form {
            Section("学习") {
                Stepper("每日新词 \(s.db.words.newLimit)",value:$s.db.words.newLimit,in:1...500)
                Stepper("每日复习 \(s.db.words.reviewLimit)",value:$s.db.words.reviewLimit,in:1...5000)
            }
            Section("发音") {
                Toggle("自动朗读单词",isOn:$s.db.words.readWord)
                Toggle("自动朗读例句",isOn:$s.db.words.readExample)
                Picker("口音",selection:$s.db.words.voice) {
                    Text("美式英语").tag("en-US")
                    Text("英式英语").tag("en-GB")
                }
            }
            Section("插图") { Toggle("卡片正面显示插图",isOn:$s.db.words.showArt) }
            Section("听力") {
                Toggle("锁屏播放信息显示当前句",isOn:$liveLine)
                Button("从 Mac 同步") { s.sync = true }
            }
            Section("界面语言") {
                Picker("界面语言",selection:$language) {
                    Text("跟随系统").tag("system")
                    Text("中文").tag("zh-Hans")
                    Text("English").tag("en")
                }.pickerStyle(.segmented)
            }
            aiControls
            Section("数据") {
                Button("重置全部学习进度",role:.destructive) { reset = true }
            }
            Section("关于") { LabeledContent("图记单词",value:"1.3.0") }
        }
        .onAppear { configured = AI.key() != nil }
        .onDisappear { s.save() }
        .onChange(of:s.db.words.newLimit) { _,_ in s.save() }
        .onChange(of:s.db.words.reviewLimit) { _,_ in s.save() }
        .onChange(of:s.db.words.readWord) { _,_ in s.save() }
        .onChange(of:s.db.words.readExample) { _,_ in s.save() }
        .onChange(of:s.db.words.showArt) { _,_ in s.save() }
        .onChange(of:s.db.words.voice) { _,_ in s.save() }
        .alert("将所有卡片恢复为新卡？",isPresented:$reset) {
            Button("取消",role:.cancel) {}
            Button("确定",role:.destructive) { s.db.reset(); s.save() }
        }
    }
    var aiControls: some View {
        Section {
            SecureField(configured ? "已保存，输入新密钥可替换" : "标准 API Key",text:$apiKey).textInputAutocapitalization(.never).autocorrectionDisabled()
            HStack {
                Button("保存密钥") { update(apiKey) }.disabled(apiKey.clean.isEmpty)
                Spacer()
                if configured { Button("删除密钥",role:.destructive) { update("") } }
            }.buttonStyle(.borderless)
            TextField("文本模型",text:$model).textInputAutocapitalization(.never).autocorrectionDisabled()
            Picker("思考强度",selection:$effort) {
                Text("低").tag("low")
                Text("高").tag("high")
                Text("最高").tag("max")
            }
            Toggle("生成卡片时生成插图",isOn:$useImage)
            if useImage {
                Picker("插图模型",selection:$imageModel) {
                    Text("cogview-4").tag("cogview-4")
                    Text("cogview-3-flash").tag("cogview-3-flash")
                }
            }
            Button("测试连接") {
                checking = true
                message = "正在测试…"
                Task {
                    defer { checking = false }
                    do { _ = try await AI.chat("Return a JSON object with one field ok.","ping"); message = "连接成功" }
                    catch { message = error.localizedDescription }
                }
            }.disabled(!configured || checking)
            if !message.isEmpty { Text(message).font(.footnote) }
        } header: { Text("AI 生成 · 智谱") } footer: {
            Text("密钥仅存于本机钥匙串。主动使用 AI 时才会将词语或字幕发给智谱，服务可能收费。同步和复习无需密钥。")
        }
    }
    func update(_ key:String) {
        do { try AI.store(key); apiKey = ""; configured = !key.clean.isEmpty; message = configured ? "密钥已保存" : "已删除" }
        catch { message = error.localizedDescription }
    }
}
