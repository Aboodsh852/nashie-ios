import SwiftUI

// «علاماتي»: pages he marked himself, with a ribbon. They stay on the phone. And the tools that stand around the mushaf.

struct PageMark: Codable, Identifiable, Equatable { let page: Int; let at: Date; var id: Int { page } }
@MainActor @Observable final class Marks {
    static let shared = Marks()
    private(set) var list: [PageMark] = UserDefaults.standard.data(forKey: "marks").flatMap { try? JSONDecoder().decode([PageMark].self, from: $0) } ?? []
    private func keep(_ now: [PageMark]) { list = now; UserDefaults.standard.set(try? JSONEncoder().encode(now), forKey: "marks") }
    /// Put on the page, or lifted if it was there. True when it stands.
    @discardableResult func touch(_ page: Int) -> Bool {
        if list.contains(where: { $0.page == page }) { lift(page); return false }
        keep(Array(([PageMark(page: page, at: Date())] + list).prefix(60)))
        return true
    }
    func lift(_ page: Int) { keep(list.filter { $0.page != page }) }
    func clear() { list = []; UserDefaults.standard.removeObject(forKey: "marks") }
}

/// «اليوم»، «أمس»، «قبل ٣ أيام»، ثم التاريخ: the day alone, never the hour.
func daySaid(_ date: Date) -> String {
    let calendar = Calendar(identifier: .gregorian)
    let days = calendar.dateComponents([.day], from: calendar.startOfDay(for: date), to: calendar.startOfDay(for: Date())).day ?? 0
    if days <= 0 { return "اليوم" }
    if days == 1 { return "أمس" }
    if days < 11 { return "قبل " + counted(days, "يوم", "يومين", "أيّام", "يوماً") }
    let months = ["كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران", "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"]
    let part = calendar.dateComponents([.day, .month], from: date)
    return ar(part.day ?? 1) + " " + months[max(1, min(12, part.month ?? 1)) - 1]
}

/// It hangs in the page's own margin, so that it covers no letter.
struct Ribbon: View {
    var body: some View {
        RibbonShape().fill(LinearGradient(colors: [Brand.greenStrong, Brand.greenMid], startPoint: .top, endPoint: .bottom)).frame(width: 8, height: 36)
            .accessibilityElement().accessibilityLabel("على هذه الصفحة علامة")
    }
}
private struct RibbonShape: Shape {
    func path(in rect: CGRect) -> Path {
        var path = Path()
        path.move(to: CGPoint(x: rect.minX, y: rect.minY))
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY))
        path.addLine(to: CGPoint(x: rect.midX, y: rect.maxY - rect.width * 0.7))
        path.addLine(to: CGPoint(x: rect.minX, y: rect.maxY))
        path.closeSubpath()
        return path
    }
}
struct RoundFace: View {
    @Environment(\.palette) private var p
    let icon: String; let lit: Bool
    var body: some View {
        Image(systemName: icon).font(.system(size: 18, weight: .medium)).foregroundStyle(lit ? p.greenInk : p.accent).frame(width: 44, height: 44)
            .background(lit ? p.greenSoft : p.card, in: Circle()).overlay(Circle().stroke(p.line.opacity(0.7))).contentShape(Circle())
    }
}
struct RoundTool: View {
    let icon: String; let label: String; let lit: Bool; let act: () -> Void
    var body: some View { Button(action: act) { RoundFace(icon: icon, lit: lit) }.buttonStyle(Press()).accessibilityLabel(label) }
}

/// The pages he marked: each opens, or is lifted.
struct MarkList: View {
    @Environment(\.palette) private var p
    let open: (Int) -> Void
    var body: some View {
        if Marks.shared.list.isEmpty {
            VStack(spacing: 12) {
                ArtGround(name: "mushaf-stand", height: 96)
                Text("لا علامات بعد").font(.title2b).foregroundStyle(p.head)
                Label(speak("المس هذا الرمز فوق الصفحة، فتجدها هنا.", "المسي هذا الرمز فوق الصفحة، فتجديها هنا."), systemImage: "bookmark").font(.body2).foregroundStyle(p.muted).multilineTextAlignment(.center)
            }.frame(maxWidth: .infinity).padding(.vertical, 28)
        }
        ForEach(Marks.shared.list) { mark in row(mark) }
    }
    private func row(_ mark: PageMark) -> some View {
        HStack(spacing: 4) {
            Button { open(mark.page) } label: {
                HStack(spacing: 12) {
                    Image(systemName: "bookmark.fill").font(.system(size: 16)).foregroundStyle(p.greenInk).frame(width: 38, height: 38).background(p.greenSoft, in: RoundedRectangle(cornerRadius: 13, style: .continuous))
                    VStack(alignment: .leading, spacing: 0) {
                        Text("سورة " + surahNames[surahAt(mark.page)]).font(.titleM).foregroundStyle(p.head)
                        Text("صفحة \(ar(mark.page)) · \(daySaid(mark.at))").font(.small).foregroundStyle(p.muted)
                    }
                    Spacer(minLength: 0)
                }.contentShape(Rectangle())
            }.buttonStyle(Press())
            Button { withAnimation(.easeOut(duration: 0.2)) { Marks.shared.lift(mark.page) } } label: { Image(systemName: "xmark").font(.system(size: 14, weight: .semibold)).foregroundStyle(p.muted).frame(width: 44, height: 44).contentShape(Rectangle()) }
                .buttonStyle(Press()).accessibilityLabel(speak("ارفع", "ارفعي") + " علامة صفحة \(ar(mark.page))")
        }.padding(.leading, 14).padding(.trailing, 4).padding(.vertical, 8).background(p.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}

/* ——— «ملء الشاشة» ——— */
/// The page alone, in the largest letters that fit, and the screen kept awake. It is turned by a swipe; a touch shows the
/// tools, which have a place of their own under the page and never cover it.
struct FullMushaf: View {
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var still
    let spot: Int?; let leave: (Int) -> Void
    @State private var page: Int
    @State private var tools = true
    @State private var left = false
    init(page: Int, spot: Int?, leave: @escaping (Int) -> Void) { self.spot = spot; self.leave = leave; _page = State(initialValue: min(604, max(1, page))) }
    private var sought: Int? { left ? nil : spot }
    private var paper: Color { p.dark ? p.card : Color(hex: 0xFFFBF2) }
    private var flagged: Bool { Marks.shared.list.contains { $0.page == page } }
    var body: some View {
        VStack(spacing: 0) {
            TabView(selection: $page) {
                ForEach(1...604, id: \.self) { n in
                    PageView(number: n, mark: { key in sought != nil && codeOf(key) == sought ? WordMark(focus: true) : nil }, onWord: { _, _ in show() }, margin: 5).tag(n)
                }
            }.tabViewStyle(.page(indexDisplayMode: .never)).contentShape(Rectangle()).onTapGesture { show() }
            bar.opacity(tools ? 1 : 0).allowsHitTesting(tools).frame(minHeight: 56)
        }
        .background(paper.ignoresSafeArea())
        .statusBarHidden().persistentSystemOverlays(.hidden)
        .task(id: "\(page)-\(tools)") { await rest() }
        .onChange(of: page) { _, _ in left = true }
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .accessibilityAction(.escape) { close() }
    }
    private func show() { withAnimation(still ? nil : .easeOut(duration: 0.2)) { tools.toggle() } }
    /// The tools leave by themselves, but not from under one who hears the screen instead of seeing it.
    private func rest() async {
        guard tools, !UIAccessibility.isVoiceOverRunning else { return }
        try? await Task.sleep(nanoseconds: 5_000_000_000)
        if !Task.isCancelled { withAnimation(still ? nil : .easeOut(duration: 0.3)) { tools = false } }
    }
    private func close() { leave(page); dismiss() }
    private var bar: some View {
        let ribbon: String = flagged ? speak("ارفع العلامة عن الصفحة", "ارفعي العلامة عن الصفحة") : speak("ضع علامةً على الصفحة", "ضعي علامةً على الصفحة")
        return HStack(spacing: 8) {
            RoundTool(icon: "arrow.down.right.and.arrow.up.left", label: speak("أغلق ملء الشاشة", "أغلقي ملء الشاشة"), lit: false) { close() }.accessibilityIdentifier("full-close")
            VStack(alignment: .leading, spacing: 0) {
                Text("سورة " + surahNames[surahAt(page)]).font(.titleS).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.7)
                Text("صفحة \(ar(page))").font(.small).foregroundStyle(p.muted).lineLimit(1)
            }.frame(maxWidth: .infinity, alignment: .leading)
            RoundTool(icon: flagged ? "bookmark.fill" : "bookmark", label: ribbon, lit: flagged) { UIImpactFeedbackGenerator(style: .light).impactOccurred(); Marks.shared.touch(page) }
            RoundTool(icon: "chevron.right", label: "الصفحة السابقة", lit: false) { turn(-1) }.disabled(page <= 1)
            RoundTool(icon: "chevron.left", label: "الصفحة التالية", lit: false) { turn(1) }.disabled(page >= 604)
        }.padding(.horizontal, 14).padding(.vertical, 4).dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }
    private func turn(_ by: Int) { withAnimation(still ? nil : .easeInOut(duration: 0.3)) { page = min(604, max(1, page + by)) } }
}

/* ——— How he is listened to ——— */
/// One choice of a few, on one quiet track.
struct ChoiceBar<Value: Hashable>: View {
    @Environment(\.palette) private var p
    let options: [(Value, String)]; let value: Value; let pick: (Value) -> Void
    var body: some View {
        HStack(spacing: 0) { ForEach(options, id: \.0) { option in part(option.0, option.1) } }
            .padding(3).background(p.tint, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .dynamicTypeSize(...DynamicTypeSize.accessibility1)
    }
    private func part(_ one: Value, _ label: String) -> some View {
        let on = one == value
        return Button { UISelectionFeedbackGenerator().selectionChanged(); withAnimation(.easeOut(duration: 0.2)) { pick(one) } } label: {
            Text(label).font(.plex(14, .bold)).lineLimit(1).minimumScaleFactor(0.7).foregroundStyle(on ? .white : p.muted).padding(.horizontal, 4).frame(maxWidth: .infinity, minHeight: 44)
                .background(on ? Brand.blue : .clear, in: RoundedRectangle(cornerRadius: 13, style: .continuous)).contentShape(Rectangle())
        }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
}
struct ListenSheet: View {
    @Environment(\.palette) private var p
    @ObservedObject var player: AyahPlayer
    let reciters: [J]; let reciter: Int; let hasPortion: Bool; let choose: (Int) -> Void
    @Binding var rounds: Int
    @Binding var again: Bool
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("الاستماع").font(.headline2).foregroundStyle(p.head)
                WhiteCard {
                    title("السرعة")
                    ChoiceBar(options: [(0.75, "٠٫٧٥"), (1.0, "١"), (1.25, "١٫٢٥")], value: player.rate) { player.pace($0) }
                    title("تكرار كلّ آية").padding(.top, 14)
                    ChoiceBar(options: [(1, "مرّة"), (3, "٣ مرّات"), (5, "٥ مرّات")], value: rounds) { rounds = $0 }
                    Toggle(isOn: $again) {
                        VStack(alignment: .leading, spacing: 1) {
                            Text(speak("كرّر المقطع", "كرّري المقطع")).font(.titleM).foregroundStyle(p.head)
                            Text(hasPortion ? speak("وِرد اليوم من أوّله، حتى توقفه", "وِرد اليوم من أوّله، حتى توقفيه") : speak("هذه الصفحة من أوّلها، حتى توقفها", "هذه الصفحة من أوّلها، حتى توقفيها")).font(.small).foregroundStyle(p.muted)
                        }
                    }.tint(Brand.greenStrong).padding(.top, 14)
                    title("يتوقّف وحده").padding(.top, 14)
                    ChoiceBar(options: [(0, "لا"), (10, "بعد ١٠ د"), (20, "بعد ٢٠ د")], value: player.minutes) { player.rest(after: $0) }
                }
                if reciters.count > 1 { voices }
            }.padding(20)
        }.background(p.paper)
    }
    private func title(_ text: String) -> some View { Text(text).font(.titleM).foregroundStyle(p.head).padding(.bottom, 8) }
    private var voices: some View {
        WhiteCard {
            title("القارئ")
            ForEach(reciters) { r in voice(r) }
        }
    }
    private func voice(_ r: J) -> some View {
        let on = r.i("id") == reciter
        return Button { UISelectionFeedbackGenerator().selectionChanged(); if let id = r.i("id") { choose(id) } } label: {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(r.s("name") ?? "").font(.titleS).foregroundStyle(on ? p.greenInk : p.head)
                    if let style = r.s("style"), !style.isEmpty { Text(style).font(.small).foregroundStyle(p.muted) }
                }
                Spacer(minLength: 0)
                if on { Image(systemName: "checkmark").font(.system(size: 15, weight: .bold)).foregroundStyle(p.greenInk) }
            }.frame(minHeight: 52).contentShape(Rectangle())
        }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
}
