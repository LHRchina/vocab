import SwiftUI

/// Playback that continues while the user reads elsewhere. Shown under every page but the player's own.
struct MiniPlayer: View {
    @ObservedObject var player: ListeningPlayer
    @EnvironmentObject var s: Store
    @State private var dragging = false
    @State private var scrub = 0.0

    private var fraction: Double { player.duration > 0 ? min(1, max(0, player.position / player.duration)) : 0 }

    var body: some View {
        HStack(spacing: 12) {
            Button { if player.playing { player.pause() } else { player.play() } } label: {
                Image(systemName: player.playing ? "pause.fill" : "play.fill").font(.system(size: 13, weight: .bold))
                    .foregroundStyle(Color.brand).frame(width: 30, height: 30).background(Color.brand.opacity(0.12), in: Circle())
                    .contentShape(Circle())
            }.buttonStyle(.plain).help(player.playing ? "暂停" : "继续播放").accessibilityLabel(player.playing ? "暂停" : "继续播放")
            Tool(symbol: "stop.fill", title: "停止并回到开头") { player.stop() }
            VStack(alignment: .leading, spacing: 2) {
                Text(player.episode?.title ?? "").font(.system(size: 13, weight: .semibold)).lineLimit(1)
                if let current = player.current, let cue = player.episode?.cues[current] {
                    Text(cue.text).font(.system(size: 12)).foregroundStyle(Color.muted).lineLimit(1)
                }
            }.frame(minWidth: 120, maxWidth: 340, alignment: .leading)
            Text(ImportUpdate.clock(player.position)).monospacedDigit().font(.system(size: 12)).foregroundStyle(Color.muted)
            Slider(value: Binding(get: { dragging ? scrub : fraction }, set: { scrub = $0 }), in: 0...1) { editing in
                dragging = editing
                if !editing { player.seek(scrub * player.duration) }
            }.controlSize(.small).disabled(player.duration <= 0).accessibilityLabel("播放进度")
            Text(ImportUpdate.clock(player.duration)).monospacedDigit().font(.system(size: 12)).foregroundStyle(Color.muted)
            Tool(symbol: "waveform", title: "回到播客精听") { s.navigate(.listen) }
        }.padding(.horizontal, 24).padding(.vertical, 9).background(Color.rail)
    }
}
