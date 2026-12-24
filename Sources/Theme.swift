import SwiftUI

/// The logo's colours and nothing else.
enum Brand {
    static let blue = Color(hex: 0x0150A7), blueStrong = Color(hex: 0x003E85), blueDeep = Color(hex: 0x062F66), navy = Color(hex: 0x0B2148), blueMid = Color(hex: 0x2F78D0)
    static let blue50 = Color(hex: 0xF1F6FD), blue100 = Color(hex: 0xE1ECFA), blue200 = Color(hex: 0xBFD4F2), blue300 = Color(hex: 0x8FB3E3)
    static let green = Color(hex: 0x93C55B), greenStrong = Color(hex: 0x4F9628), greenDeep = Color(hex: 0x3E7A1F), greenMid = Color(hex: 0x6FAE3F), greenLeaf = Color(hex: 0x79B547), green100 = Color(hex: 0xE4F1D4), green200 = Color(hex: 0xC6E2A4)
    static let ink = Color(hex: 0x2B3A55), muted = Color(hex: 0x56657C), line = Color(hex: 0xDDE5F0), paper = Color(hex: 0xF8FBFF)
    static let night = Color(hex: 0x06152F), nightPaper = Color(hex: 0x091A38), nightSurface = Color(hex: 0x0B1F40), nightTint = Color(hex: 0x112B52), nightRaised = Color(hex: 0x17335D), nightLine = Color(hex: 0x1C3760)
}

extension Color { init(hex: UInt32) { self.init(.sRGB, red: Double((hex >> 16) & 255) / 255, green: Double((hex >> 8) & 255) / 255, blue: Double(hex & 255) / 255) } }

struct Palette {
    let paper, card, tint, ink, muted, line, accent, accentSoft, green, greenSoft, warn, warnSoft: Color
    let dark: Bool
    let head: Color
    /// Day: white cards on the logo's palest blue, headings in its navy.
    static let day = Palette(paper: Brand.blue50, card: .white, tint: Brand.blue50, ink: Brand.ink, muted: Brand.muted, line: Brand.line, accent: Brand.blue, accentSoft: Brand.blue100, green: Brand.greenStrong, greenSoft: Brand.green100, warn: Brand.navy, warnSoft: Brand.blue100, dark: false, head: Brand.navy)
    static let night = Palette(paper: Brand.night, card: Brand.nightSurface, tint: Brand.nightTint, ink: Brand.blue100, muted: Brand.blue200, line: Brand.nightLine, accent: Brand.blue300, accentSoft: Brand.nightRaised, green: Brand.green, greenSoft: Brand.nightRaised, warn: Brand.blue200, warnSoft: Brand.nightRaised, dark: true, head: .white)
    /// Green text that stays readable on its own pale chip.
    var greenInk: Color { dark ? green : Brand.greenDeep }
    func tone(_ name: String?) -> (Color, Color) {
        switch name { case "green": return (green, greenSoft); case "warn": return (warn, warnSoft); case "muted": return (muted, tint); case "navy": return (ink, tint); default: return (accent, accentSoft) }
    }
}
struct PaletteKey: EnvironmentKey { static let defaultValue = Palette.day }
extension EnvironmentValues { var palette: Palette { get { self[PaletteKey.self] } set { self[PaletteKey.self] = newValue } } }

extension Font {
    static func plex(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font {
        let name: String
        switch weight { case .bold: name = "IBMPlexSansArabic-Bold"; case .semibold: name = "IBMPlexSansArabic-SemiBold"; case .medium: name = "IBMPlexSansArabic-Medium"; default: name = "IBMPlexSansArabic-Regular" }
        return .custom(name, size: size)
    }
    static let display = plex(30, .bold), headline2 = plex(23, .bold), title2b = plex(18, .bold), titleM = plex(16, .bold), titleS = plex(14, .semibold), body2 = plex(14), small = plex(13), labelM = plex(13, .semibold), labelS = plex(12, .semibold)
}

func symbol(_ name: String?) -> String {
    switch name {
    case "today": return "list.bullet.rectangle"; case "mushaf", "book": return "book"; case "garden": return "tree"; case "sprout": return "leaf"; case "home": return "house"; case "child": return "person"; case "notebook": return "square.and.pencil"; case "bell": return "bell"; case "halaqa": return "person.3"
    case "plan": return "calendar.day.timeline.right"; case "activity": return "party.popper"; case "interview": return "calendar.badge.checkmark"; case "students": return "graduationcap"; case "overview": return "square.grid.2x2"; case "inbox": return "tray"; case "program": return "square.3.layers.3d"; case "more": return "ellipsis"; case "people": return "person.text.rectangle"; case "settings": return "slider.horizontal.3"
    case "fruit": return "leaf.fill"; case "star": return "star"; case "medal": return "rosette"; case "chest": return "gift.fill"; case "market": return "storefront"; case "heart": return "heart"; case "crown": return "crown"; case "lesson": return "play.rectangle"; case "play": return "play.fill"; case "listen": return "headphones"; case "repeat": return "repeat"; case "mic": return "mic"
    case "check": return "checkmark"; case "clock": return "clock"; case "calendar": return "calendar"; case "leave": return "calendar.badge.exclamationmark"; case "message": return "bubble.left"; case "gift": return "gift"; case "lock": return "lock"; case "shield": return "hand.raised"; case "trash": return "trash"; case "logout": return "rectangle.portrait.and.arrow.right"; case "plus": return "plus"; case "edit": return "pencil"; case "send": return "paperplane.fill"; case "flag": return "flag"; case "info": return "info.circle"; case "seat": return "rectangle.grid.2x2"
    default: return "circle"
    }
}

/// A number with its percent sign has no letter to say which way it reads: this says it, so the sign stands on the left, as Arabic writes it.
func rtl(_ text: String) -> String { text.contains("٪") ? "\u{200F}" + text : text }
func ar(_ n: Int) -> String { String(n).map { c in c.wholeNumberValue.map { String("٠١٢٣٤٥٦٧٨٩"[String.Index(utf16Offset: $0, in: "٠١٢٣٤٥٦٧٨٩")]) } ?? String(c) }.joined() }
func latin(_ text: String) -> String { String(text.map { c in if let i = "٠١٢٣٤٥٦٧٨٩".firstIndex(of: c) { return Character(String("٠١٢٣٤٥٦٧٨٩".distance(from: "٠١٢٣٤٥٦٧٨٩".startIndex, to: i))) }; return c }) }

struct Press: ButtonStyle { func makeBody(configuration: Configuration) -> some View { configuration.label.scaleEffect(configuration.isPressed ? 0.97 : 1).animation(.spring(response: 0.28, dampingFraction: 0.55), value: configuration.isPressed) } }

struct BrandButton: View {
    @Environment(\.palette) private var p
    let label: String; var icon: String? = nil; var style = "primary"; var enabled = true; let action: () -> Void
    var body: some View {
        let (bg, fg): (Color, Color) = { switch style { case "green": return (Brand.greenStrong, .white); case "soft": return (p.accentSoft, p.accent); case "ghost": return (p.card, p.accent); case "danger": return (.clear, p.muted); case "light": return (.white, Brand.blue); default: return (Brand.blue, .white) } }()
        Button { UIImpactFeedbackGenerator(style: .light).impactOccurred(); action() } label: {
            HStack(spacing: 7) { if let icon { Image(systemName: symbol(icon)).font(.system(size: 16, weight: .semibold)) }; Text(label).font(.plex(14, .semibold)).lineLimit(2).multilineTextAlignment(.center) }
                .foregroundStyle(fg).padding(.horizontal, 16).padding(.vertical, 8).frame(maxWidth: .infinity, minHeight: 52).background(bg, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                .overlay { if style == "ghost" { RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(p.line) } }
        }.buttonStyle(Press()).disabled(!enabled).opacity(enabled ? 1 : 0.45)
    }
}

struct Chip: View {
    @Environment(\.palette) private var p
    let label: String; let selected: Bool; var tone: String? = nil; let action: () -> Void
    var body: some View {
        let (fg, soft) = p.tone(tone ?? "blue")
        Button(action: { UISelectionFeedbackGenerator().selectionChanged(); action() }) { Text(label).font(.labelM).lineLimit(1).foregroundStyle(selected ? (p.dark ? Brand.navy : .white) : fg).padding(.horizontal, 14).padding(.vertical, 8).background(selected ? fg : soft.opacity(p.dark ? 1 : 0.55), in: Capsule()) }.buttonStyle(Press()).animation(.easeOut(duration: 0.16), value: selected)
    }
}

struct Avatar: View {
    @Environment(\.palette) private var p
    let letter: String; let girl: Bool; let size: CGFloat
    var body: some View { Text(letter).font(.plex(size > 34 ? 16 : 14, .semibold)).foregroundStyle(girl ? p.green : p.accent).frame(width: size, height: size).background(girl ? p.greenSoft : p.accentSoft, in: Circle()) }
}

/// A row that wraps its chips, as many as fit on a line.
struct Flow: Layout {
    var spacing: CGFloat = 8
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize { let rows = arrange(proposal.width ?? .infinity, subviews); return CGSize(width: proposal.width ?? rows.map(\.width).max() ?? 0, height: rows.reduce(0) { $0 + $1.height } + spacing * CGFloat(max(0, rows.count - 1))) }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var y = bounds.minY
        for row in arrange(bounds.width, subviews) { var x = bounds.minX; for index in row.items { let size = subviews[index].sizeThatFits(.unspecified); subviews[index].place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size)); x += size.width + spacing }; y += row.height + spacing }
    }
    private struct Row { var items: [Int] = []; var width: CGFloat = 0; var height: CGFloat = 0 }
    private func arrange(_ width: CGFloat, _ subviews: Subviews) -> [Row] {
        var rows = [Row()]
        for (index, view) in subviews.enumerated() { let size = view.sizeThatFits(.unspecified); if rows[rows.count - 1].width + size.width > width, !rows[rows.count - 1].items.isEmpty { rows.append(Row()) }; rows[rows.count - 1].items.append(index); rows[rows.count - 1].width += size.width + spacing; rows[rows.count - 1].height = max(rows[rows.count - 1].height, size.height) }
        return rows
    }
}
