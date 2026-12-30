import SwiftUI

/// The widget's face, small and wide. The app draws the same face for the picture test.
struct GlanceFace: View {
    let card: GlanceCard?
    /// The day it is looked at.
    let today: Int
    let wide: Bool
    let night: Bool
    private var ink: Color { night ? .white : Brand.navy }
    private var soft: Color { night ? Brand.blue200 : Brand.muted }
    private var leaf: Color { night ? Brand.green : Brand.greenDeep }
    private var stale: Bool { (card?.day ?? 0) != today }
    var body: some View {
        content
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            .environment(\.layoutDirection, .rightToLeft)
            .dynamicTypeSize(...DynamicTypeSize.xLarge)
    }
    @ViewBuilder private var content: some View {
        if let card, !card.role.isEmpty {
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 0) { known(card) }.frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                if wide { NashieMark(size: 62).padding(10).background(night ? Color.white : Brand.blue50, in: RoundedRectangle(cornerRadius: 22, style: .continuous)) }
            }
        } else { nobody }
    }
    private var nobody: some View {
        VStack(spacing: 10) {
            NashieMark(size: wide ? 58 : 50).padding(8).background(night ? Color.white : .clear, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            Text("ادخل من التطبيق").font(.titleS).foregroundStyle(ink).multilineTextAlignment(.center)
        }.frame(maxWidth: .infinity, maxHeight: .infinity)
    }
    @ViewBuilder private func known(_ card: GlanceCard) -> some View {
        switch card.role {
        case "student": student(card)
        case "parent": parent(card)
        default: staff(card)
        }
    }

    @ViewBuilder private func student(_ card: GlanceCard) -> some View {
        head(stale && !card.title.isEmpty ? "آخر مقرّر" : card.eyebrow)
        if card.title.isEmpty { big(card.girl ? "افتحي مصحفكِ" : "افتح مصحفك"); line("لم يوضع المقرّر بعد") } else { big(card.title) }
        Spacer(minLength: 4)
        if !stale && card.all > 0 && !card.title.isEmpty {
            line(steps(card))
            bar(Double(card.done) / Double(card.all)).padding(.top, 5)
        } else if stale { line(card.girl ? "افتحي التطبيق لتري الجديد" : "افتح التطبيق لترى الجديد") }
    }
    private func steps(_ card: GlanceCard) -> String {
        if card.done >= card.all { return card.girl ? "أتممتِ الخطوات" : "أتممت الخطوات" }
        if card.done == 0 { return card.girl ? "ابدئي خطوتكِ الأولى" : "ابدأ خطوتك الأولى" }
        return (card.done == 1 ? "خطوةٌ" : card.done == 2 ? "خطوتان" : counted(card.done, "", "", "خطوات", "خطوةً")) + " من " + ar(card.all)
    }

    @ViewBuilder private func parent(_ card: GlanceCard) -> some View {
        head("ناشئ وناشئة")
        if !card.title.isEmpty { big(card.title) }
        Spacer(minLength: 4)
        if stale { line("افتح التطبيق لترى اليوم") }
        else if card.came.isEmpty && card.report.isEmpty { line(card.say) }
        else { pair("الحضور", card.came); pair("تقرير اليوم", card.report).padding(.top, 4) }
    }
    private func pair(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(label).font(.labelS).foregroundStyle(soft)
            Text(value).font(.titleS).foregroundStyle(leaf).lineLimit(1).minimumScaleFactor(0.7)
        }.accessibilityElement(children: .combine)
    }

    @ViewBuilder private func staff(_ card: GlanceCard) -> some View {
        head(stale || card.title.isEmpty ? "الحلقة" : card.eyebrow)
        if stale { big("افتح التطبيق لترى اليوم") }
        else {
            // With no one next in turn, what there is to say takes his place: «اللقاء القادم الأحد».
            if !card.title.isEmpty { big(card.title); line(card.say) } else if !card.say.isEmpty { big(card.say) }
            Spacer(minLength: 4)
            if card.all > 0 {
                line(card.done == 0 ? "لم يحضر أحدٌ بعد" : "حضر \(ar(card.done)) من \(ar(card.all))")
                bar(Double(card.done) / Double(card.all)).padding(.top, 5)
            }
        }
    }

    private func head(_ text: String) -> some View {
        HStack(spacing: 6) {
            if !wide { NashieMark(size: 20).padding(2).background(night ? Color.white : .clear, in: Circle()) }
            Text(text).font(.labelM).foregroundStyle(leaf).lineLimit(1).minimumScaleFactor(0.7)
        }.padding(.bottom, 4)
    }
    private func big(_ text: String) -> some View { Text(text).font(.plex(wide ? 22 : 18, .bold)).foregroundStyle(ink).lineLimit(wide ? 2 : 3).minimumScaleFactor(0.65).multilineTextAlignment(.leading) }
    @ViewBuilder private func line(_ text: String) -> some View { if !text.isEmpty { Text(text).font(.small).foregroundStyle(soft).lineLimit(2).minimumScaleFactor(0.75).multilineTextAlignment(.leading) } }
    private func bar(_ share: Double) -> some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(night ? Color.white.opacity(0.2) : Brand.blue100)
                Capsule().fill(night ? Brand.green : Brand.greenStrong).frame(width: geo.size.width * CGFloat(min(1, max(0, share))))
            }
        }.frame(height: 7).accessibilityHidden(true)
    }
}
