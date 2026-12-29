import SwiftUI

enum ImportStage: String, Codable {
    case lookup, read, download, convert, captions, save, words, translate, deck, illustrate

    var label: String {
        switch self {
        case .lookup: return "查找"
        case .read: return "读取"
        case .download: return "下载"
        case .convert: return "转码"
        case .captions: return "字幕"
        case .save: return "保存"
        case .words: return "提词"
        case .translate: return "翻译"
        case .deck: return "词书"
        case .illustrate: return "插图"
        }
    }

    static func plan(_ options: PodcastOptions, existing: Bool) -> [Self] {
        var steps: [Self] = existing ? [] : (options.local == nil ? [.lookup, .download] : [.read])
        if !existing { steps += [.convert, .captions, .save] }
        if options.useGLM {
            steps.append(.words)
            if options.translate { steps.append(.translate) }
            steps.append(.deck)
            if options.illustrate { steps.append(.illustrate) }
        }
        return steps
    }
}

struct ImportUpdate: Decodable, Equatable {
    enum Unit: String, Decodable { case bytes, seconds, batches, images }
    let stage: ImportStage
    let detail: String
    var done: Double?
    var total: Double?
    var unit: Unit?
    var title: String?

    var fraction: Double? {
        guard let done, let total, total > 0, total.isFinite, done.isFinite else { return nil }
        return min(1, max(0, done / total))
    }
    var percent: String? { fraction.map { "\(Int($0 * 100))%" } }

    static func clock(_ seconds: Double) -> String {
        let t = Int(min(max(0, seconds), 999_999_999))
        return t >= 3600 ? String(format: "%d:%02d:%02d", t/3600, t/60%60, t%60)
                         : String(format: "%02d:%02d", t/60, t%60)
    }

    var amount: String? {
        guard let unit, let done else { return nil }
        func display(_ value: Double) -> String {
            switch unit {
            case .bytes: return String(format: "%.1f MB", value / 1_048_576)
            case .seconds: return Self.clock(value)
            case .batches, .images: return String(format: "%.0f", value)
            }
        }
        let measured = display(done)
        guard let total, total > 0 else { return (unit == .bytes ? "已下载 " : "已处理 ") + measured }
        let pair = measured + " / " + display(total)
        if unit == .batches { return "已完成 " + pair + " 批" }
        return unit == .images ? "已完成 " + pair + " 张" : pair
    }
}

struct JobBanner: View {
    @ObservedObject var job: PodcastJob

    var body: some View {
        if let update = job.step {
            VStack(alignment: .leading, spacing: 9) {
                HStack(spacing: 8) {
                    Image(systemName: "waveform").foregroundStyle(Color.brand)
                    Text(job.title).font(.headline).lineLimit(1).help(job.title)
                    Spacer(minLength: 6)
                    TimelineView(.periodic(from: job.started, by: 1)) { tick in
                        let quiet = tick.date.timeIntervalSince(job.lastUpdate)
                        let elapsed = ImportUpdate.clock(tick.date.timeIntervalSince(job.started))
                        Text(quiet >= 45 ? "已用 \(elapsed) · \(Int(quiet)) 秒未更新" : "已用 \(elapsed)")
                            .foregroundStyle(quiet >= 45 ? Color.orange : Color.muted)
                            .font(.caption.monospacedDigit())
                    }.fixedSize()
                    Button(job.cancelling ? "取消中…" : "取消") { job.cancel() }
                        .disabled(job.cancelling).controlSize(.small)
                }
                HStack(spacing: 6) {
                    ForEach(job.plan, id: \.self) { stage in
                        let current = stage == update.stage
                        let finished = job.plan.prefix(while: { $0 != update.stage }).contains(stage)
                        HStack(spacing: 4) {
                            Image(systemName: finished ? "checkmark.circle.fill" : current ? "circle.inset.filled" : "circle")
                            Text(stage.label).fontWeight(current ? .semibold : .regular)
                        }.font(.caption).foregroundStyle(current || finished ? Color.brand : Color.muted)
                            .frame(maxWidth: .infinity)
                            .accessibilityLabel("\(stage.label)，\(finished ? "已完成" : current ? "进行中" : "等待中")")
                    }
                }
                if let value = update.fraction, value > 0 {
                    ProgressView(value: value).progressViewStyle(.linear)
                        .accessibilityLabel(update.detail)
                } else {
                    ProgressView().progressViewStyle(.linear).accessibilityLabel(update.detail)
                }
                HStack {
                    Text(update.detail).lineLimit(1)
                    Spacer(minLength: 4)
                    if let amount = update.amount { Text(amount).monospacedDigit() }
                    if let percent = update.percent {
                        Text(percent).bold().monospacedDigit().foregroundStyle(Color.brand)
                    }
                }.font(.callout).foregroundStyle(Color.muted)
            }.padding(.horizontal, 15).padding(.vertical, 12)
                .background(Color.brand.opacity(0.065), in: RoundedRectangle(cornerRadius: 14))
        } else if let notice = job.notice {
            HStack(spacing: 9) {
                Image(systemName: job.outcome.icon).foregroundStyle(job.outcome.color)
                Text(notice).font(.callout).textSelection(.enabled)
                Spacer()
                Tool(symbol: "xmark", title: "关闭") { job.notice = nil }
            }.padding(.leading, 10).background(job.outcome.color.opacity(0.07), in: RoundedRectangle(cornerRadius: 9))
        }
    }
}

enum ImportOutcome {
    case saved, cancelled, failed
    var icon: String {
        switch self {
        case .saved: return "checkmark.circle.fill"
        case .cancelled: return "minus.circle"
        case .failed: return "exclamationmark.triangle.fill"
        }
    }
    var color: Color {
        switch self {
        case .saved: return .green
        case .cancelled: return .muted
        case .failed: return .orange
        }
    }
}

struct BackgroundImport: View {
    @ObservedObject var job: PodcastJob
    let open: () -> Void

    var body: some View {
        if let step = job.step {
            Button(action: open) {
                HStack(spacing: 6) {
                    ProgressView().controlSize(.small)
                    Text(step.stage == .illustrate ? "插图 \(step.percent ?? "")" : "播客 · \(step.stage.label) \(step.percent ?? "")")
                        .monospacedDigit().lineLimit(1)
                }
            }.buttonStyle(.plain).foregroundStyle(Color.brand).help("查看播客处理进度")
        } else if job.notice != nil {
            Button(action: open) {
                Label(job.outcome == .saved ? "播客已就绪" : "查看播客任务", systemImage: job.outcome.icon)
            }.buttonStyle(.plain).foregroundStyle(Color.brand)
        }
    }
}
