import SwiftUI

// «الأوسمة»: beads on a thread, each with a sign of its own. What is not earned yet is a ring of dots, and not a lock.

private let medalSigns: [String: String] = [
    "أول الغيث": "drop", "الإتقان": "checkmark", "سلسلة الهمة": "link", "يوم الكمال": "circle.fill", "حارس المراجعة": "repeat",
    "رفيق المتن": "text.book.closed", "البكور": "figure.mind.and.body", "جزء جديد": "book", "صاحب التحدي": "flag", "نجم الحلقة": "person.3",
    "رحلة الموسم": "map", "شريك البيت": "house", "اليد العليا": "heart", "المستعد": "headphones", "النهضة": "chart.line.uptrend.xyaxis",
]
/// The sign is known by the medal's title, its marks of reading aside; any other has the general one.
func medalSign(_ title: String) -> String {
    let bare: String = String(String.UnicodeScalarView(title.unicodeScalars.filter { !(0x064B...0x0652).contains($0.value) }))
    return medalSigns[bare] ?? "rosette"
}
struct MedalDisc: View {
    @Environment(\.palette) private var p
    let title: String; let earned: Bool
    var size: CGFloat = 66
    var edge: Color? = nil
    var body: some View {
        let k: CGFloat = size / 66
        ZStack {
            Circle().fill(edge ?? p.sheet)
            if earned {
                Circle().fill(Brand.blue).frame(width: 60 * k, height: 60 * k)
                    .overlay { Circle().trim(from: 0.25, to: 0.75).fill(Brand.blueStrong).environment(\.layoutDirection, .leftToRight).rotationEffect(.degrees(180)) }
                Circle().strokeBorder(Brand.green, lineWidth: 2.4 * k).frame(width: 48 * k, height: 48 * k)
            } else {
                Circle().strokeBorder(Brand.blue300, style: StrokeStyle(lineWidth: 2.4 * k, lineCap: .round, dash: [0.5, 5.6 * k])).frame(width: 56 * k, height: 56 * k)
            }
            Image(systemName: medalSign(title)).font(.system(size: 20 * k, weight: .medium)).foregroundStyle(earned ? .white : Brand.blue300)
        }.frame(width: size, height: size).environment(\.layoutDirection, .leftToRight).accessibilityHidden(true)
    }
}
/// The earned ones first, and then those on their way; three on each thread.
struct MedalPage: View {
    let rows: [J]
    var body: some View {
        let got: [J] = rows.filter { $0.s("tone") != "muted" }, rest: [J] = rows.filter { $0.s("tone") == "muted" }
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(threes(got).enumerated()), id: \.offset) { at, line in MedalThread(line: line, earned: true).padding(.top, at == 0 ? 0 : 22) }
            if !rest.isEmpty {
                if !got.isEmpty { SheetHead(title: "في الطريق").padding(.bottom, 14) }
                ForEach(Array(threes(rest).enumerated()), id: \.offset) { at, line in MedalThread(line: line, earned: false).padding(.top, at == 0 ? 0 : 22) }
            }
        }
    }
    private func threes(_ all: [J]) -> [[J]] { stride(from: 0, to: all.count, by: 3).map { Array(all[$0..<min(all.count, $0 + 3)]) } }
}
private struct MedalThread: View {
    @Environment(\.palette) private var p
    let line: [J]; let earned: Bool
    var body: some View {
        HStack(alignment: .top, spacing: 8) { ForEach(0..<3, id: \.self) { at in if line.indices.contains(at) { medal(line[at]) } else { Color.clear.frame(maxWidth: .infinity, maxHeight: 1) } } }
            .background(alignment: .top) { Rectangle().fill(earned ? p.greenSoft : p.thread).frame(height: 3).padding(.top, 31.5).padding(.horizontal, -24) }
    }
    private func medal(_ one: J) -> some View {
        let title: String = one.s("title") ?? "", sub: String = one.s("sub") ?? "", tier: String = one.s("trailing") ?? ""
        return VStack(spacing: 0) {
            MedalDisc(title: title, earned: earned).padding(.bottom, 8)
            Said(title, 14.5, 21, .bold).foregroundStyle(earned ? p.head : p.muted)
            Said(sub, 12.5, 18).foregroundStyle(p.muted)
            // The first rank goes without saying to the eye; it is heard.
            if !tier.isEmpty && tier != "المرتبة ١" { Said(tier, 13, 20, .semibold).foregroundStyle(p.accent) }
        }.multilineTextAlignment(.center).frame(minWidth: 0, maxWidth: .infinity).accessibilityElement(children: .ignore)
            .accessibilityLabel([title, earned ? tier : "في الطريق", sub].filter { !$0.isEmpty }.joined(separator: "، "))
    }
}
/// Three of them, one over the edge of another, on the garden's tile.
struct MedalTrio: View {
    @Environment(\.palette) private var p
    var body: some View {
        HStack(spacing: -10) { ForEach(["أول الغيث", "الإتقان", "سلسلة الهمة"], id: \.self) { MedalDisc(title: $0, earned: true, size: 46, edge: p.tile) } }.accessibilityHidden(true)
    }
}
