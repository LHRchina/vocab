import Foundation
import AppKit
import AVFoundation

@main struct MediaChecks {
    static func main() async throws {
        let resources = URL(fileURLWithPath: CommandLine.arguments[1], isDirectory: true)
        let model = try CollectionData.seed(resources.appendingPathComponent("vocab.json"))
        let art = model.cards.filter { !$0.illustration.isEmpty }
        for card in art {
            let url = resources.appendingPathComponent("illustrations/\(card.illustration).svg")
            guard let image = NSImage(contentsOf: url), image.size.width > 0 else { fatalError("Invalid SVG for \(card.word)") }
        }
        print("Read \(art.count) illustrations")
        let files = try FileManager.default.contentsOfDirectory(at: resources.appendingPathComponent("episodes"), includingPropertiesForKeys: nil)
        let audio = files.filter { $0.pathExtension == "mp3" }
        precondition(!audio.isEmpty)
        for url in audio {
            let track = AVURLAsset(url: url)
            let seconds = try await track.load(.duration).seconds
            let episode = try JSONDecoder().decode(Episode.self, from: Data(contentsOf: url.deletingPathExtension().appendingPathExtension("json")))
            for (index, cue) in episode.cues.enumerated() {
                precondition(episode.cueIndex(at: cue.start) == index)
                precondition(episode.cueIndex(at: cue.end) != index)
            }
            let subtitles = url.deletingPathExtension().appendingPathExtension("json")
            let json = try JSONSerialization.jsonObject(with: Data(contentsOf: subtitles)) as! [String: Any]
            let cues = json["cues"] as! [[Any]]
            precondition(!cues.isEmpty)
            var previous = -1
            for line in cues {
                let start = line[0] as! Int
                let end = line[1] as! Int
                precondition(start >= previous && start < end && !(line[3] as! String).clean.isEmpty)
                previous = start
            }
            let end = Double(cues.last![1] as! Int) / 1000
            precondition(abs(seconds - end) < 30, "Audio differs from subtitles by more than 30 seconds")
            print(url.lastPathComponent, Int(seconds), "seconds,", cues.count, "cues")
        }
    }
}
