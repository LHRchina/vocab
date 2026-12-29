import SwiftUI
@main struct LinkQA: App {
    @State var result = "Checking Mac to iPhone sync…"
    var body: some Scene {
        Window("PicWords link check", id:"link") {
            Text(result).padding(30).frame(width:500,height:180).task {
                do { result = try await Self.check() }
                catch { result = "Failed: \(error.localizedDescription)" }
            }
        }
    }
    static func check() async throws -> String {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at:dir,withIntermediateDirectories:true)
        defer { try? FileManager.default.removeItem(at:dir) }
        let db = try Library.seed(Bundle.main.resourceURL!.appendingPathComponent("Resources"))
        let empty = dir.appendingPathComponent("empty")
        _ = try PhoneArchive.build(in:dir,cards:db.words.cards,episodes:db.lessons.map(\.episode),storage:empty)
        let process = Process()
        process.currentDirectoryURL = dir
        process.executableURL = URL(fileURLWithPath:"/usr/bin/python3")
        process.arguments = ["-I","-B",Bundle.main.url(forResource:"phone_sync",withExtension:"py")!.path]
        try process.run()
        defer { if process.isRunning { process.terminate() } }
        for _ in 0..<180 {
            try await Task.sleep(for:.milliseconds(120))
            guard let bytes = try? Data(contentsOf:dir.appendingPathComponent("state.json")),
                  let dict = try? JSONSerialization.jsonObject(with:bytes) as? [String:Any],
                  let qr = dict["link"] as? String, let link = Pairing(qr) else { continue }
            let bad = Pairing(qr.replacingOccurrences(of:link.pin,with:String(repeating:"0",count:64)))!
            if (try? await Transfer(bad) { _ in }.fetch()) != nil { return "Wrong pin accepted" }
            let new = try await Transfer(link) { _ in }.fetch()
            defer { try? FileManager.default.removeItem(at:new) }
            let pack = try TransferPackage.unpack(new,to:dir)
            guard pack.episodes.count == 3, pack.cards.count == 67 else { return "Bad contents" }
            if (try? await Transfer(link) { _ in }.fetch()) != nil { return "Replay accepted" }
            return "PASS • iOS receiver + Mac transfer. Rejected wrong pin and replay. 3 episodes, 67 cards."
        }
        return "No pairing info"
    }
}
