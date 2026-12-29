import Foundation
@main struct Checks {
 static func main() throws {
    let fm = FileManager.default
    let root=URL(fileURLWithPath:fm.currentDirectoryPath).appendingPathComponent("iOS/Resources")
    let dir=fm.temporaryDirectory.appendingPathComponent(UUID().uuidString)
    try fm.createDirectory(at:dir,withIntermediateDirectories:true)
    defer { try? fm.removeItem(at:dir) }
    var db=try Library.seed(root)
    precondition(db.words.cards.count == 67 && db.lessons.count == 3)
    precondition(db.lessons.allSatisfy { !$0.practice.before.isEmpty && !$0.practice.after.isEmpty && !$0.terms.isEmpty })
    let test="picwords://sync/192.168.0.2/52001/" + String(repeating:"a",count:64) + "/" + String(repeating:"b",count:48)
    precondition(Pairing(test) != nil)
    for bad in ["127.0.0.1","8.8.8.8","192.168.0.275","192.168..0.2","172.32.1.1","example.org"] {
        precondition(Pairing(test.replacingOccurrences(of:"192.168.0.2",with:bad)) == nil)
    }
    let timed=try Cue.parse("[00:01.50]Hello\n[00:04.00]World",duration:7)
    precondition(timed.count == 2 && timed[0].start==1.5 && timed[0].end == 4 && timed[1].end == 7)
    let raw=try Cue.parse("00:25 First sentence\n01:12 Second sentence",duration:90)
    precondition(raw.count == 2 && raw[1].start == 72)
    let vtt=try Cue.parse("WEBVTT\n\n00:00:01.000 --> 00:00:02.500\nHi",duration:5)
    precondition(vtt.count == 1 && vtt[0].end == 2.5)
    let now=Date()
    db.words.cards[0].starred=true
    db.words.answer(db.words.cards[0].id,.good,at:now)
    precondition(db.words.cards[0].progress.due == now.addingTimeInterval(600))
    if CommandLine.arguments.count>1 {
        let url=URL(fileURLWithPath:CommandLine.arguments[1])
        let pack=try TransferPackage.unpack(url,to:dir)
        let added=db.merge(pack)
        let count=db.words.cards.count
        print("initial and repeated sync",pack.episodes.count,pack.cards.count,pack.episodes.reduce(0){$0+$1.cues.count},added,count)
        precondition(db.merge(pack)==0 && db.words.cards.count==count && db.lessons.count == Set(bundledKeys + pack.episodes.map(\.key)).count)
        precondition(db.words.cards[0].starred && db.words.cards[0].progress.reps == 1)
        var corrupt=try Data(contentsOf:url)
        corrupt[100] ^= 1
        let file=dir.appendingPathComponent("invalid.zip")
        try corrupt.write(to:file)
        precondition((try? TransferPackage.unpack(file,to:dir)) == nil)
        corrupt[100] ^= 1
        if let i=corrupt.range(of:Data("audio-".utf8),options:[],in:500000..<corrupt.count)?.lowerBound, i+1000<corrupt.count {
            corrupt[i+1000] ^= 1
            try corrupt.write(to:file)
            precondition((try? TransferPackage.unpack(file,to:dir)) == nil)
        }
    }
    let saved=try JSONDecoder().decode(Library.self,from:JSONEncoder().encode(db))
    precondition(saved.words.cards[0].starred && saved.words.cards[0].progress.reps==1)
    print("PASS iOS seed, links, scheduling, persistence")
 }
}
