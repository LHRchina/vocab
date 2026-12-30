import SwiftUI

enum SubtitleColor: String, CaseIterable {
    case ink, violet, blue, teal, amber, red, rose

    var name: String {
        switch self {
        case .ink: return "正文色"
        case .violet: return "紫色"
        case .blue: return "蓝色"
        case .teal: return "青绿"
        case .amber: return "琥珀"
        case .red: return "红色"
        case .rose: return "玫红"
        }
    }

    var color: Color {
        switch self {
        case .ink: return .ink
        case .violet: return .brand
        case .blue: return .adaptive(0x1855ad, 0x92c5ff)
        case .teal: return .adaptive(0x006653, 0x6edfc4)
        case .amber: return .adaptive(0x934600, 0xffc270)
        case .red: return .adaptive(0xb22c27, 0xff9a90)
        case .rose: return .adaptive(0xa62362, 0xffa3cf)
        }
    }
}

struct SubtitleStyle: DynamicProperty {
    static let sizes = 12.0...36.0
    static let defaultSize = 15.0
    @AppStorage("subtitles.current.size") var currentSize = defaultSize
    @AppStorage("subtitles.other.size") var otherSize = defaultSize
    @AppStorage("subtitles.current.color") var currentColor = SubtitleColor.violet
    @AppStorage("subtitles.other.color") var otherColor = SubtitleColor.ink

    func size(active: Bool) -> Double { active ? currentSize : otherSize }
    func tint(active: Bool) -> Color { (active ? currentColor : otherColor).color }

    func reset() {
        currentSize = Self.defaultSize
        otherSize = Self.defaultSize
        currentColor = .violet
        otherColor = .ink
    }
}

struct SubtitleStyleButton: View {
    @State private var showing = false
    private var style = SubtitleStyle()

    var body: some View {
        Button {
            showing.toggle()
        } label: {
            Label("字幕样式", systemImage: "textformat.size")
                .foregroundStyle(Color.brand)
        }
        .buttonStyle(.plain)
        .help("调整当前播放句和其他字幕的字号与颜色")
        .popover(isPresented: $showing, arrowEdge: .bottom) {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    Text("字幕样式").font(.headline)
                    Spacer()
                    Button("恢复默认") { style.reset() }.controlSize(.small)
                }
                controls("当前播放句", size: style.$currentSize, tint: style.$currentColor)
                Divider()
                controls("其他字幕", size: style.$otherSize, tint: style.$otherColor)
            }.padding(18).frame(width: 310)
        }
    }

    private func controls(_ title: String, size: Binding<Double>, tint: Binding<SubtitleColor>) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                Text(title).fontWeight(.medium).fixedSize()
                Slider(value: size, in: SubtitleStyle.sizes, step: 1)
                    .accessibilityLabel("\(title)字号")
                Text("\(Int(size.wrappedValue)) pt").monospacedDigit().fixedSize()
                Stepper("\(title)字号", value: size, in: SubtitleStyle.sizes, step: 1)
                    .labelsHidden()
            }
            HStack(spacing: 0) {
                ForEach(SubtitleColor.allCases, id: \.self) { choice in
                    let selected = choice == tint.wrappedValue
                    Button {
                        tint.wrappedValue = choice
                    } label: {
                        Circle().fill(choice.color).frame(width: 22, height: 22)
                            .overlay {
                                if selected {
                                    Circle().stroke(choice.color, lineWidth: 2).padding(-3)
                                }
                            }
                            .frame(maxWidth: .infinity, minHeight: 30)
                            .contentShape(Rectangle())
                    }.buttonStyle(.plain).help(choice.name)
                        .accessibilityLabel("\(title)·\(choice.name)")
                        .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }
        }
    }
}
