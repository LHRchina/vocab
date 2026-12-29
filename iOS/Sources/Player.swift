import Foundation
import AVFoundation
import MediaPlayer
import SwiftUI

func clock(_ t: Double) -> String {
    let n = t.isFinite ? Int(max(0, min(t, 604800))) : 0
    return String(format: "%02d:%02d",n/60,n%60)
}

@MainActor final class Player: NSObject, ObservableObject, AVAudioPlayerDelegate {
    @Published var key = ""
    @Published var position = 0.0
    @Published var length = 0.0
    @Published var active: Int?
    @Published var playing = false
    @Published var loop = false
    @Published var hidden = false
    @Published var error: String?
    @Published var speed: Float = UserDefaults.standard.float(forKey: "speed") > 0 ? UserDefaults.standard.float(forKey: "speed") : 1 {
        didSet {
            audio?.rate = speed
            UserDefaults.standard.set(speed, forKey: "speed")
            nowPlaying()
        }
    }
    var audio: AVAudioPlayer?
    private var timer: Timer?
    private var episode: Episode?
    private var lastSaved = -1
    private var loopIndex: Int?
    private var lastLine: Int?
    override init() {
        super.init()
        let controls = MPRemoteCommandCenter.shared()
        controls.playCommand.addTarget { [weak self] _ in Task { @MainActor in self?.play() }; return .success }
        controls.pauseCommand.addTarget { [weak self] _ in Task { @MainActor in self?.pause() }; return .success }
        controls.nextTrackCommand.addTarget { [weak self] _ in Task { @MainActor in self?.step(1) }; return .success }
        controls.previousTrackCommand.addTarget { [weak self] _ in Task { @MainActor in self?.step(-1) }; return .success }
        controls.changePlaybackPositionCommand.addTarget { [weak self] event in
            guard let seek = event as? MPChangePlaybackPositionCommandEvent else { return .commandFailed }
            let t = seek.positionTime
            Task { @MainActor in self?.seek(t) }
            return .success
        }
        NotificationCenter.default.addObserver(self, selector: #selector(interrupt), name: AVAudioSession.interruptionNotification, object: nil)
        NotificationCenter.default.addObserver(self, selector: #selector(routeChanged), name: AVAudioSession.routeChangeNotification, object: nil)
    }
    @objc private func interrupt(_ note: Notification) {
        if note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt == AVAudioSession.InterruptionType.began.rawValue { pause() }
    }
    @objc private func routeChanged(_ note: Notification) {
        if note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue { pause() }
    }
    func load(_ item: Lesson, at cue: Int?) {
        if key != item.id || audio == nil || audio?.url != item.url {
            pause()
            audio = nil
            episode = item.episode
            key = item.id
            loop = false
            active = nil
            loopIndex = nil
            lastSaved = -1
            lastLine = nil
            length = 0
            position = 0
            error = nil
            do {
                let next = try AVAudioPlayer(contentsOf: item.url)
                next.delegate = self
                next.enableRate = true
                next.rate = speed
                next.prepareToPlay()
                audio = next
                length = next.duration
                seek(UserDefaults.standard.double(forKey: "time." + key))
            } catch { self.error = "这段音频无法播放"; return }
        } else { episode = item.episode }
        if let cue { jump(cue) }
    }
    func remember() {
        guard audio != nil, !key.isEmpty else { return }
        UserDefaults.standard.set(position, forKey: "time." + key)
    }
    func play() {
        guard let audio else { return }
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .spokenAudio)
            try session.setActive(true)
            if position >= length - 0.05 { seek(0) }
            guard audio.play() else { throw ReadingError(message: "这段音频无法播放") }
            playing = true
            timer?.invalidate()
            let t = Timer(timeInterval: 0.12, repeats: true) { [weak self] _ in
                Task { @MainActor in self?.tick() }
            }
            RunLoop.main.add(t, forMode: .common)
            timer = t
            nowPlaying()
        } catch { self.error = error.localizedDescription }
    }
    func pause() {
        timer?.invalidate()
        timer = nil
        audio?.pause()
        playing = false
        remember()
        nowPlaying()
    }
    func clear() {
        pause()
        audio = nil
        key = ""
        episode = nil
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
    }
    private func nowPlaying() {
        guard let episode, audio != nil else { return }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: episode.title,
            MPMediaItemPropertyArtist: episode.series,
            MPMediaItemPropertyPlaybackDuration: length,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: position,
            MPNowPlayingInfoPropertyPlaybackRate: playing ? speed : 0
        ]
        if UserDefaults.standard.bool(forKey: "liveLine"), let i = active, episode.cues.indices.contains(i) {
            info[MPMediaItemPropertyArtist] = episode.cues[i].text
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
    private func tick() {
        guard let audio, let episode, playing else { return }
        if loop, let i = loopIndex, episode.cues.indices.contains(i), audio.currentTime >= episode.cues[i].end {
            audio.currentTime = episode.cues[i].start
            nowPlaying()
        }
        position = audio.currentTime
        let next = episode.cueIndex(at: position)
        if next != active {
            active = next
            if let next { lastLine = next }
            if UserDefaults.standard.bool(forKey: "liveLine") { nowPlaying() }
        }
        if Int(position)/4 != lastSaved { lastSaved = Int(position)/4; remember() }
    }
    func seek(_ time: Double) {
        let value = min(length, max(0,time))
        audio?.currentTime = value
        position = value
        active = episode?.cueIndex(at: value)
        lastLine = active ?? episode?.cues.lastIndex(where: { $0.start <= value })
        loopIndex = active ?? lastLine
        nowPlaying()
        remember()
    }
    func jump(_ index: Int, start: Bool = true) {
        guard let e = episode, e.cues.indices.contains(index) else { return }
        seek(e.cues[index].start)
        if start && !playing { play() }
    }
    func step(_ delta: Int) {
        guard let e = episode, !e.cues.isEmpty else { seek(position + Double(delta) * 15); return }
        let i = active ?? lastLine ?? 0
        jump(min(max(0,i + delta),e.cues.count - 1),start: playing)
    }
    func toggleLoop() {
        loop.toggle()
        if loop { loopIndex = active ?? lastLine ?? 0; jump(loopIndex ?? 0) }
    }
    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor in
            guard player === self.audio else { return }
            if self.loop, let i = self.loopIndex { self.jump(i, start:false); self.play() }
            else { self.position = self.length; self.pause() }
        }
    }
}

struct Transport: View {
    @EnvironmentObject var p: Player
    @ViewState private var seek: Double?
    var body: some View {
        VStack(spacing: 3) {
            HStack {
                Text(clock(seek ?? p.position))
                Slider(value: Binding(get: { seek ?? p.position }, set: { seek = $0 }), in: 0...max(p.length,1)) { editing in
                    if !editing, let t = seek { p.seek(t); seek = nil }
                }
                Text(clock(p.length))
            }.monospacedDigit().font(.caption).foregroundStyle(.secondary)
            HStack {
                Menu {
                    ForEach([0.5,0.75,0.9,1.0,1.1,1.25,1.5,1.75,2.0],id: \.self) { speed in
                        Button(String(format: "%g×", speed)) { p.speed = Float(speed) }
                    }
                } label: { Text(String(format: "%g×", p.speed)).bold().frame(width: 55) }
                Spacer()
                Button("上一句", systemImage: "backward.end.fill") { p.step(-1) }.frame(width: 42,height: 44)
                Spacer()
                Button(p.playing ? "暂停" : "播放", systemImage: p.playing ? "pause.circle.fill" : "play.circle.fill") {
                    p.playing ? p.pause() : p.play()
                }.font(.system(size: 50))
                Spacer()
                Button("下一句", systemImage: "forward.end.fill") { p.step(1) }.frame(width: 42,height: 44)
                Spacer()
                Button("单句循环", systemImage: "repeat.1") { p.toggleLoop() }
                    .foregroundStyle(p.loop ? Color.white : Color.fab).frame(width: 48,height: 36)
                    .background(p.loop ? Color.fab : Color.clear,in: Capsule())
            }.font(.title3).labelStyle(.iconOnly)
        }.padding(.horizontal).padding(.vertical, 7).background(.bar)
    }
}
