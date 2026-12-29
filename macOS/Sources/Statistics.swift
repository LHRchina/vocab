import SwiftUI

struct Statistics: View {
    @EnvironmentObject var s: Store

    private func metric(_ name: String, _ number: Int, _ symbol: String, _ hue: Color) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Label(name, systemImage: symbol).font(.system(size: 14, weight: .medium)).foregroundStyle(hue)
            Text("\(number)").font(.system(size: 32, weight: .bold, design: .rounded))
        }.frame(maxWidth: .infinity, alignment: .leading).padding(21)
            .background(Color.paper, in: RoundedRectangle(cornerRadius: 16))
    }

    var week: [Int] {
        let start = Progress.day(s.now, offset: -6)
        let days = Dictionary(grouping: s.data.history.filter { $0.date >= start }) { Progress.day($0.date) }
        return (-6...0).map { days[Progress.day(s.now, offset: $0)]?.count ?? 0 }
    }

    var activity: some View {
        let counts = week
        let peak = max(counts.max() ?? 0, 1)
        return VStack(alignment: .leading, spacing: 20) {
            HStack {
                Text("近七天学习记录").font(.headline)
                Spacer()
                Text("共 \(counts.reduce(0, +)) 次作答").foregroundStyle(Color.muted)
            }
            HStack(alignment: .bottom, spacing: 12) {
                ForEach(0..<7, id: \.self) { i in
                    let date = Progress.day(s.now, offset: i - 6)
                    VStack(spacing: 9) {
                        Text("\(counts[i])").fontWeight(.semibold).monospacedDigit()
                        RoundedRectangle(cornerRadius: 5)
                            .fill(counts[i] == 0 ? Color.line : Color.brand.opacity(i == 6 ? 1 : 0.46))
                            .frame(width: 32, height: max(3, CGFloat(counts[i]) / CGFloat(peak) * 105))
                        Text(i == 6 ? "今天" : date.formatted(.dateTime.month(.twoDigits).day())).foregroundStyle(i == 6 ? Color.brand : .muted)
                    }.frame(maxWidth: .infinity)
                }
            }.frame(height: 165, alignment: .bottom)
        }.padding(23).background(Color.paper, in: RoundedRectangle(cornerRadius: 16))
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                let today = s.data.today(s.now)
                HStack(spacing: 16) {
                    metric("今日新词", today.filter { $0.before.phase == .fresh }.count, "sparkles", .brand)
                    metric("今日作答", today.count, "rectangle.stack", .teal)
                    metric("累计已学单词", s.data.cards.filter { $0.progress.reps > 0 }.count, "checkmark.seal", .orange)
                }
                activity
                VStack(alignment: .leading, spacing: 18) {
                    Text("词书进度").font(.headline)
                    ForEach(s.data.decks, id: \.self) { book in
                        let cards = s.data.cards.filter { $0.deck == book }
                        let learned = cards.filter { $0.progress.reps > 0 }.count
                        VStack(spacing: 8) {
                            HStack {
                                Text(book).lineLimit(1)
                                Spacer()
                                Text("\(learned) / \(cards.count)").foregroundStyle(Color.muted).monospacedDigit()
                            }
                            ProgressView(value: Double(learned), total: Double(max(cards.count, 1)))
                        }
                    }
                }.padding(23).background(Color.paper, in: RoundedRectangle(cornerRadius: 16))
                Text("按本地时间凌晨 4 点换日。同一张卡片多次作答会分别计入学习记录。").font(.caption).foregroundStyle(Color.muted)
            }.padding(30)
        }
    }
}
