import Foundation

struct Cue: Codable {
    // Both the player and imported subtitles use seconds. Only the bundled JSON uses ms.
    let start: TimeInterval
    let end: TimeInterval
    let speaker: String
    let text: String

    init(start: TimeInterval, end: TimeInterval, speaker: String, text: String) throws {
        let line = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard start >= 0, end.isFinite, end > start, !line.isEmpty else {
            throw TranscriptError.invalidCue
        }
        self.start = start
        self.end = end
        self.speaker = speaker
        self.text = line
    }

    init(from decoder: Decoder) throws {
        var row = try decoder.unkeyedContainer()
        try self.init(start: row.decode(Double.self) / 1000, end: row.decode(Double.self) / 1000,
                      speaker: row.decode(String.self), text: row.decode(String.self))
    }

    func encode(to encoder: Encoder) throws {
        var row = encoder.unkeyedContainer()
        try row.encode((start * 1000).rounded())
        try row.encode((end * 1000).rounded())
        try row.encode(speaker)
        try row.encode(text)
    }

    private static func timestamp(_ value: Substring) -> TimeInterval? {
        let halves = value.split(omittingEmptySubsequences: false, whereSeparator: { $0 == "," || $0 == "." })
        guard halves.count == 2, halves[1].count == 3 else { return nil }
        let parts = halves[0].split(separator: ":", omittingEmptySubsequences: false)
        guard parts.count == 2 || parts.count == 3,
              (parts + [halves[1]]).allSatisfy({ !$0.isEmpty && $0.allSatisfy { $0.isASCII && $0.isNumber } }),
              let milliseconds = Double(halves[1]),
              let seconds = Double(parts[parts.count - 1]), seconds < 60,
              let minutes = Double(parts[parts.count - 2]), minutes < 60,
              let hours = Double(parts.count == 3 ? parts[0] : "0") else { return nil }
        return hours * 3600 + minutes * 60 + seconds + milliseconds / 1000
    }

    static func subtitles(_ source: String) throws -> [Cue] {
        let lines = source.replacingOccurrences(of: "\r\n", with: "\n")
            .trimmingCharacters(in: CharacterSet(charactersIn: "\u{FEFF}"))
            .components(separatedBy: .newlines)
            .map { $0.trimmingCharacters(in: .whitespaces) }
        var cues: [Cue] = []
        for block in lines.split(whereSeparator: { $0.isEmpty }) {
            guard let first = block.first, !first.hasPrefix("NOTE"),
                  let timing = block.prefix(2).firstIndex(where: { $0.contains("-->") }) else { continue }
            let times = lines[timing].components(separatedBy: "-->")
            guard times.count == 2,
                  let start = timestamp(times[0].trimmingCharacters(in: .whitespaces)[...]),
                  let tail = times[1].split(whereSeparator: { $0.isWhitespace }).first,
                  let end = timestamp(tail) else { continue }
            let text = block.suffix(from: timing + 1).joined(separator: "\n")
                .replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
            if let cue = try? Cue(start: start, end: end, speaker: "", text: text) {
                cues.append(cue)
            }
        }
        guard !cues.isEmpty else { throw TranscriptError.invalidCue }
        return cues.sorted { $0.start < $1.start }
    }
}

enum TranscriptError: LocalizedError {
    case invalidCue
    var errorDescription: String? { "字幕无效，请选择含有效时间轴的 UTF-8 SRT 或 VTT 文件。" }
}

struct Episode: Codable {
    let key: String
    let title: String
    let series: String
    let audio: String
    let deckKey: String?
    let cues: [Cue]

    func cueIndex(at seconds: TimeInterval) -> Int? {
        guard seconds.isFinite, seconds >= 0 else { return nil }
        // Use half-open intervals. Overlaps prefer the last line that has started.
        return cues.lastIndex { $0.start <= seconds && seconds < $0.end }
    }
}
