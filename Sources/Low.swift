import SwiftUI

// The frame of every inner screen: a low sky of the same blue as the homes', and the same white page rising over it. What the
// sky says comes from Rules.swift; what the page shows is in Page.swift.

/* ——— How tall it may be ——— */
/// The words of a sky and what lives in it, fitted into the third of the screen it may take. The words stay; what gives way,
/// in this order, is the line under the great one, the labels under the beads, the size of what stands, and then all of it.
struct LowPlan {
    var big: CGFloat = 26
    var bigLine: CGFloat = 36
    var lined = true
    var labelled = true
    var small = false
    var lives = true
    /// The height it will have, known before it is laid.
    var s: CGFloat = 0
    var foot: CGFloat = 16

    private static func rows(_ text: String, _ size: CGFloat, _ weight: Font.Weight, _ room: CGFloat) -> CGFloat {
        text.isEmpty ? 0 : max(1, ceil(lineWidth(text, size, weight) * 1.04 / max(80, room)))
    }
    private static func high(_ living: Living, _ plan: LowPlan, _ u: CGFloat) -> CGFloat {
        switch living {
        case .nothing, .himself: return 0
        case .trees(let n, let share): return 8 + treeHigh(n + (share > 0 ? 1 : 0)) * 1.06
        case .seats(let rows, _, _): return 8 + 154 * seatSize(rows.count, plan.small)
        case .beads(_, let of): return of > 20 ? 42 : 34
        case .stages: return 38
        case .stations: return 56 + 20 * min(u, 1.2)
        case .prices: return plan.labelled ? 40 + 22 * u : 38
        }
    }
    static func stands(_ living: Living) -> Bool { switch living { case .trees, .seats: return true; default: return false } }
    /// The stations are what one chooses by: they are never let go.
    private static func fixed(_ living: Living) -> Bool { if case .stations = living { return true }; return false }

    static func of(_ low: Low, _ room: SkyRoom, _ unit: CGFloat, root: Bool, offline: Bool, seam: Bool) -> LowPlan {
        var plan = LowPlan()
        let u: CGFloat = unit / 100, wide: CGFloat = min(room.width, 608), text: CGFloat = wide - 48
        if low.form == .quiet { plan.lined = false; plan.s = room.top + max(65, 41 + 24 * u); return plan }
        let bigRoom: CGFloat = root ? wide - 147 : text, most: CGFloat = room.height * 0.35, lines: CGFloat = u >= 1.2 ? 3 : 2
        let sizes: [(CGFloat, CGFloat)] = figureIn(low.big) == nil ? [(26, 36), (22, 30), (20, 28)] : [(72, 78), (48, 56), (32, 42)]
        var at: Int = 0
        while at < 1, rows(low.big, sizes[at].0 * u, .bold, bigRoom) > lines { at += 1 }
        func total() -> CGFloat {
            var sum: CGFloat = room.top + (root ? 7 + 24 * u : 57)
            sum += low.choices != nil ? max(46, 46 * u) : rows(low.big, sizes[at].0 * u, .bold, bigRoom) * sizes[at].1 * u
            if offline { sum += 2 + 24 * u } else if plan.lined { sum += rows(low.line, 15 * u, .medium, text) * 24 * u + 2 }
            let lives: Bool = plan.lives && !(low.living.isNothing)
            if lives { sum += high(low.living, plan, u) }
            plan.foot = lives && stands(low.living) ? 0 : seam && !stands(low.living) ? 42 : 16
            return sum + plan.foot
        }
        plan.s = total()
        if plan.s > most && !low.line.isEmpty { plan.lined = false; plan.s = total() }
        if plan.s > most { plan.labelled = false; plan.s = total() }
        if plan.s > most { plan.small = true; plan.s = total() }
        if plan.s > most && !fixed(low.living) { plan.lives = false; plan.s = total() }
        while plan.s > most && at < 2 && low.choices == nil { at += 1; plan.s = total() }
        plan.big = sizes[at].0; plan.bigLine = sizes[at].1
        plan.s = max(plan.s, room.top + 113)
        return plan
    }
}
extension Living { var isNothing: Bool { if case .nothing = self { return true }; return false } }
/// How deep the hill is under its crest, at this share of its width: its own curve, solved for the place.
func hillFall(_ share: CGFloat) -> CGFloat {
    let x: CGFloat = min(share, 1 - share)
    if x <= 0 { return 1 }
    var low: CGFloat = 0, high: CGFloat = 1
    for _ in 0..<18 {
        let t: CGFloat = (low + high) / 2, r: CGFloat = 1 - t
        let at: CGFloat = 3 * r * r * t * 0.1641 + 3 * r * t * t * 0.3282 + t * t * t * 0.5
        if at < x { low = t } else { high = t }
    }
    let t: CGFloat = (low + high) / 2, r: CGFloat = 1 - t
    return r * r * r + 3 * r * r * t * 0.3571
}

/* ——— The page ——— */
struct LowPage<Content: View>: View {
    @EnvironmentObject private var session: Session
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let low: Low
    var root = false
    /// Nothing is here yet; what is awaited has a place, and nothing moves.
    var waiting = false
    /// Something is shown that was kept; otherwise nothing is said of it when there is no network.
    var kept = true
    var go: Go? = nil
    var back: (() -> Void)? = nil
    var account: (() -> Void)? = nil
    /// An option of the switch or a station was touched, or a child's name.
    var choose: (J, J) -> Void = { _, _ in }
    var act: (J?) -> Void = { _ in }
    var refresh: (() async -> Void)? = nil
    @ViewBuilder let content: (SkyRoom) -> Content
    @State private var own = UUID().uuidString

    private var away: Bool { !session.online && kept && !waiting }
    private var stood: Bool { LowPlan.stands(low.living) }
    private var himself: Bool { if case .himself = low.living { return true }; return false }
    private var cut: LowCut {
        let deep: Bool = low.form == .living || go != nil
        return LowCut(fall: low.form == .quiet ? 24 : deep ? 36 : 26, part: low.form == .quiet ? 0.55 : 0.68, drop: stood && go != nil ? 52 : 0, back: back)
    }
    private func plan(_ room: SkyRoom) -> LowPlan { LowPlan.of(low, room, unit, root: root, offline: away, seam: go != nil) }
    private var standing: ((SkyRoom) -> AnyView)? {
        switch low.living {
        case .trees(let n, let share): return { room in AnyView(Group { if plan(room).lives { TreesStand(n: n, share: share, room: room) } }) }
        case .seats(let rows, let girls, let needs): return { room in AnyView(Group { let own = plan(room); if own.lives { SeatsStand(rows: rows, girls: girls, needs: needs, size: seatSize(rows.count, own.small), room: room, act: act) } }) }
        case .himself(let name): return { room in AnyView(HimselfStand(name: name, room: room)) }
        default: return nil
        }
    }
    var body: some View {
        SkyPage(id: own, title: low.name, go: go, enters: !waiting, cut: cut, stand: standing, refresh: refresh) { room in
            LowSky(low: low, plan: plan(room), room: room, root: root, waiting: waiting, himself: himself, offline: away, account: account, choose: choose, act: act)
        } sheet: { room in
            VStack(alignment: .leading, spacing: 0) {
                said(plan(room))
                if waiting { PaleRows() } else { content(room) }
            }
            .frame(maxWidth: 560, alignment: .leading).padding(.horizontal, 24).padding(.top, air(plan(room))).frame(maxWidth: .infinity)
            .frame(minHeight: 200, alignment: .top)
        }
    }
    /// The air over the first line of the page.
    private func air(_ plan: LowPlan) -> CGFloat {
        if himself { return 42 }
        if go != nil { return cut.drop + 50 }
        // The names under the outer ones of a larger halaqa stand lower on the hill.
        if case .seats(let rows, _, _) = low.living, plan.lives { return rows.count > 4 ? 58 : 48 }
        return stood && plan.lives ? 44 : low.form == .quiet ? 22 : 30
    }
    /// What the sky had no room for begins the page: nothing that was to be read is let go.
    @ViewBuilder private func said(_ plan: LowPlan) -> some View {
        if low.form == .quiet || himself { if away { PageLine(offline: true).padding(.bottom, 10) } }
        else if !low.line.isEmpty && !waiting && (away || !plan.lined) { PageLine(text: low.line).padding(.bottom, 10) }
    }
}
private struct PageLine: View {
    @Environment(\.palette) private var p
    var text = ""
    var offline = false
    var body: some View { if offline { OfflineLine(ink: p.muted) } else { Said(text, 15, 24, .medium).foregroundStyle(p.muted) } }
}
/// Three rows with nothing in them yet, still.
private struct PaleRows: View {
    @Environment(\.palette) private var p
    var body: some View {
        VStack(spacing: 22) {
            ForEach(0..<3, id: \.self) { _ in
                HStack(spacing: 14) {
                    RoundedRectangle(cornerRadius: 16, style: .continuous).fill(p.accentSoft).frame(width: 46, height: 46)
                    Capsule().fill(p.accentSoft).frame(height: 14)
                }
            }
        }.opacity(0.7).padding(.top, 4).accessibilityHidden(true)
    }
}

/* ——— The sky itself ——— */
struct LowSky: View {
    let low: Low; let plan: LowPlan; let room: SkyRoom; let root: Bool; let waiting: Bool; let himself: Bool; let offline: Bool
    let account: (() -> Void)?; let choose: (J, J) -> Void; let act: (J?) -> Void
    @State private var picked: String?
    private var wide: CGFloat { min(room.width, 608) }
    private var quiet: Bool { low.form == .quiet || himself }
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if root { rootTop } else { pushedTop; if !quiet { great.padding(.horizontal, 24).padding(.top, 6) } }
            if !quiet {
                under.padding(.horizontal, 24)
                if plan.lives { beads.padding(.horizontal, 24).padding(.top, 12) }
            }
        }
        .padding(.bottom, quiet ? 0 : plan.foot)
        .frame(width: wide, alignment: .leading)
        .frame(minHeight: himself ? min(room.top + 189, room.height * 0.35) : plan.s, alignment: .top)
        .background(alignment: .bottom) { if low.form == .living && low.garden == nil { LowLight().offset(y: 130) } }
        .onChange(of: (low.choices ?? low.stations)?.s("value")) { _, _ in picked = nil }
    }
    private var name: some View { Said(low.name, 15, 24, .medium).foregroundStyle(Brand.blue100).accessibilityAddTraits(.isHeader).accessibilitySortPriority(3) }
    private var rootTop: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 0) { name; if !quiet { great } }.frame(maxWidth: .infinity, alignment: .leading)
            if let wallet = low.wallet { FruitPill(wallet: wallet) }
            if let account { AccountPill(open: account) }
        }.padding(.leading, 24).padding(.trailing, 18).padding(.top, room.top + 7)
    }
    /// The way back is over the page, not in it: here its place is kept.
    private var pushedTop: some View {
        HStack(spacing: 12) {
            Text(low.name).font(.plex(18, .semibold)).foregroundStyle(.white).lineLimit(1).minimumScaleFactor(0.65).accessibilityAddTraits(.isHeader).accessibilitySortPriority(3)
                .frame(maxWidth: .infinity, alignment: .leading)
            if let wallet = low.wallet { FruitPill(wallet: wallet) }
        }.dynamicTypeSize(...DynamicTypeSize.accessibility1).frame(height: 44).padding(.leading, 74).padding(.trailing, 18).padding(.top, room.top + 7)
    }

    @ViewBuilder private var great: some View {
        if waiting { Capsule().fill(Color.white.opacity(0.16)).frame(width: 200, height: 26).padding(.vertical, 5).accessibilityElement().accessibilityLabel("لحظة…") }
        else {
            if let choices = low.choices { switcher(choices) }
            else if let all = low.stations, let first = all.a("options").first, (picked ?? all.s("value")) != first.s("value") {
                Button { pick(all, first) } label: { sentence }.buttonStyle(Press()).accessibilityHint("اعرض الكلّ")
            } else { sentence }
        }
    }
    private var sentence: some View { Said(low.big, plan.big, plan.bigLine, .bold).foregroundStyle(.white).multilineTextAlignment(.leading).accessibilityAddTraits(.isHeader).accessibilitySortPriority(2) }
    @ViewBuilder private var under: some View {
        if offline { OfflineLine(ink: Brand.blue100).padding(.top, 2) }
        else if plan.lined && !low.line.isEmpty && !waiting { Said(low.line, 15, 24, .medium).foregroundStyle(Brand.blue100).multilineTextAlignment(.leading).padding(.top, 2) }
    }

    /* What is chosen between: the names of the children, or the parts of the screen. */
    private func options(_ block: J) -> [J] { block.type == "kids" ? block.a("items") : block.a("options") }
    private func key(_ block: J, _ one: J) -> String { block.type == "kids" ? one.id : one.s("value") ?? "" }
    private func now(_ block: J) -> String {
        if block.type == "kids" { return block.a("items").first { $0.b("selected") }?.id ?? block.a("items").first?.id ?? "" }
        return block.s("value") ?? ""
    }
    private func pick(_ block: J, _ one: J) { UISelectionFeedbackGenerator().selectionChanged(); picked = key(block, one); choose(block, one) }
    private func switcher(_ block: J) -> some View {
        let all: [NameSwitch.Choice] = options(block).map { one in
            let badge: Int = one.i("badge") ?? 0
            return NameSwitch.Choice(id: key(block, one), name: one.s("name") ?? one.s("label") ?? "", status: one.s("status") ?? (badge > 0 ? ar(badge) : ""))
        }
        return NameSwitch(choices: all, chosen: picked ?? now(block)) { id in if let one = options(block).first(where: { key(block, $0) == id }) { picked = id; choose(block, one) } }
    }

    @ViewBuilder private var beads: some View {
        switch low.living {
        case .beads(let lit, let of): BeadRow(lit: lit, of: of, wide: wide - 48)
        case .stages(let items): RoadBeads(items: items)
        case .prices(let costs, let wallet): PriceBeads(costs: costs, wallet: wallet, labelled: plan.labelled)
        case .stations: if let all = low.stations { StationRow(options: Array(all.a("options").dropFirst().filter { $0.i("badge") != nil }), value: picked ?? all.s("value") ?? "") { pick(all, $0) } }
        default: EmptyView()
        }
    }
}
/// The light behind what stands on the hill: it fades to nothing, for a disc with an edge reads as a moon.
private struct LowLight: View {
    var body: some View {
        EllipticalGradient(stops: [.init(color: Brand.blue300.opacity(0.24), location: 0), .init(color: Brand.blue300.opacity(0.1), location: 0.5), .init(color: Brand.blue300.opacity(0), location: 1)], center: .center, startRadiusFraction: 0, endRadiusFraction: 0.5)
            .frame(width: 460, height: 300).allowsHitTesting(false).accessibilityHidden(true)
    }
}
/// What he has gathered, at the bar's end.
private struct FruitPill: View {
    let wallet: Int
    var body: some View {
        Text(fruitsSaid(wallet)).font(.plex(15, .bold)).foregroundStyle(Brand.navy).lineLimit(1).padding(.horizontal, 14).frame(height: 44)
            .background(Brand.green200, in: Capsule()).fixedSize().dynamicTypeSize(...DynamicTypeSize.xLarge)
    }
}

/* ——— What is counted in beads ——— */
/// They light one after another, once.
private struct Lights: ViewModifier {
    @Environment(\.entered) private var here
    @Environment(\.accessibilityReduceMotion) private var still
    let order: Int
    func body(content: Content) -> some View {
        let late: Double = min(0.6, Double(order) * 0.03) + 0.12
        content.scaleEffect(here ? 1 : 0.4).opacity(here ? 1 : 0).animation(still ? nil : .easeOut(duration: 0.24).delay(late), value: here)
    }
}
struct LowThread: View {
    var body: some View { Capsule().fill(Color.white.opacity(0.26)).frame(height: 3).accessibilityHidden(true) }
}
/// So many of so many: one bead for each, the first ones lit.
private struct BeadRow: View {
    @Environment(\.palette) private var p
    let lit: Int; let of: Int; let wide: CGFloat
    var body: some View {
        let lines: Int = of > 20 ? 2 : 1, each: Int = max(1, (of + lines - 1) / lines)
        let size: CGFloat = min(lines == 1 ? 22 : 13, wide / CGFloat(each) * 0.72)
        VStack(spacing: 6) { ForEach(0..<lines, id: \.self) { line in row(line * each, min(of, (line + 1) * each), each, size) } }
            .frame(minHeight: 22).accessibilityElement(children: .ignore).accessibilityLabel(ar(lit) + " من " + ar(of))
    }
    private func row(_ from: Int, _ to: Int, _ each: Int, _ size: CGFloat) -> some View {
        HStack(spacing: 0) {
            ForEach(from..<from + each, id: \.self) { n in
                bead(n < lit).frame(width: size, height: size).modifier(Lights(order: n)).opacity(n < to ? 1 : 0).frame(maxWidth: .infinity)
            }
        }.background { LowThread() }
    }
    @ViewBuilder private func bead(_ on: Bool) -> some View {
        if on { Circle().fill(Brand.green) } else { ZStack { Circle().fill(p.dark ? Brand.blueDeep : Brand.blue); Circle().strokeBorder(Brand.blue300, lineWidth: 1.5) } }
    }
}
/// The road of an application; touched, its names open.
private struct RoadBeads: View {
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var letters
    let items: [J]
    @State private var open = false
    private var now: Int { items.firstIndex { $0.s("state") == "now" } ?? items.count }
    var body: some View {
        Button { open = true } label: {
            HStack(spacing: 0) { ForEach(Array(items.enumerated()), id: \.offset) { at, _ in bead(at).frame(width: 26, height: 26).modifier(Lights(order: at)).frame(maxWidth: .infinity) } }
                .background { LowThread() }.contentShape(Rectangle().inset(by: -10))
        }
        .buttonStyle(Press()).accessibilityLabel("مراحل الطلب").accessibilityHint("تفتح أسماء المراحل").accessibilityIdentifier("stages")
        .sheet(isPresented: $open) {
            RoadSheet(items: items, now: now).dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationDetents([.medium, .large]).presentationCornerRadius(26)
        }
    }
    @ViewBuilder private func bead(_ at: Int) -> some View {
        if at < now { TickDisc(size: 26) }
        else if at == now { Circle().fill(.white).overlay { Circle().fill(Brand.blue).frame(width: 10, height: 10) }.background { Circle().fill(Color.white.opacity(0.22)).padding(-5) } }
        else { ZStack { Circle().fill(p.dark ? Brand.blueDeep : Brand.blue); Circle().strokeBorder(Brand.blue300, lineWidth: 2) } }
    }
}
private struct RoadSheet: View {
    @Environment(\.palette) private var p
    let items: [J]; let now: Int
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Said("مراحل الطلب", 20, 30, .bold).foregroundStyle(p.head).padding(.bottom, 8).accessibilityAddTraits(.isHeader)
                ForEach(Array(items.enumerated()), id: \.offset) { at, item in line(at, item) }
            }.padding(24).frame(maxWidth: 560).frame(maxWidth: .infinity)
        }.background(p.sheet)
    }
    private func line(_ at: Int, _ item: J) -> some View {
        HStack(spacing: 14) {
            if at < now { TickDisc(size: 28) } else {
                Text(ar(at + 1)).font(.custom("IBMPlexSansArabic-Bold", fixedSize: 14)).foregroundStyle(at == now ? .white : p.muted).frame(width: 28, height: 28).background(at == now ? Brand.blue : p.tint, in: Circle())
            }
            Said(item.s("label") ?? "", 16, 25, at == now ? .bold : .medium).foregroundStyle(at > now ? p.muted : p.head).frame(maxWidth: .infinity, alignment: .leading)
        }.padding(.vertical, 10).frame(minHeight: 52).accessibilityElement(children: .combine).accessibilityLabel((item.s("label") ?? "") + (at < now ? "، تمّت" : at == now ? "، الآن" : ""))
    }
}
/// A reward for each bead, by its price; the green runs on past the last one reached, as far as the fruits go.
private struct PriceBeads: View {
    @Environment(\.palette) private var p
    let costs: [Int]; let wallet: Int; let labelled: Bool
    private var reached: Int { costs.filter { $0 <= wallet }.count }
    private var share: CGFloat {
        let n = CGFloat(costs.count), last: Int = reached
        if last == 0 { return CGFloat(wallet) / CGFloat(max(1, costs[0])) * 0.5 / n }
        if last == costs.count { return 1 }
        let from = CGFloat(costs[last - 1]), to = CGFloat(costs[last])
        return (CGFloat(last) - 0.5 + (CGFloat(wallet) - from) / max(1, to - from)) / n
    }
    var body: some View {
        VStack(spacing: 2) {
            HStack(spacing: 0) { ForEach(Array(costs.enumerated()), id: \.offset) { at, _ in bead(at < reached).frame(width: 26, height: 26).modifier(Lights(order: at)).frame(maxWidth: .infinity) } }
                .background {
                    GeometryReader { geo in
                        ZStack(alignment: .leading) { Capsule().fill(Color.white.opacity(0.26)); Capsule().fill(Brand.green).frame(width: geo.size.width * between(share, 0, 1)) }
                    }.frame(height: 4)
                }
            if labelled { HStack(spacing: 0) { ForEach(Array(costs.enumerated()), id: \.offset) { _, cost in Said(ar(cost), 14, 22, .semibold).foregroundStyle(.white).lineLimit(1).frame(maxWidth: .infinity) } } }
        }.accessibilityElement(children: .ignore).accessibilityLabel(fruitsSaid(wallet))
    }
    @ViewBuilder private func bead(_ on: Bool) -> some View {
        if on { TickDisc(size: 25) } else { ZStack { Circle().fill(p.dark ? Brand.blueDeep : Brand.blue); Circle().strokeBorder(Brand.blue300, lineWidth: 1.5) } }
    }
}
/// How many wait at each stage: a touch shows those alone, and the great line brings them all back.
private struct StationRow: View {
    let options: [J]; let value: String; let pick: (J) -> Void
    var body: some View {
        HStack(alignment: .top, spacing: 0) { ForEach(Array(options.enumerated()), id: \.offset) { at, one in station(one).modifier(Lights(order: at * 2)) } }
            .background(alignment: .top) { LowThread().padding(.top, 18.5).padding(.horizontal, 20) }
            .dynamicTypeSize(...DynamicTypeSize.xLarge)
    }
    private func station(_ one: J) -> some View {
        let on: Bool = one.s("value") == value, n: Int = one.i("badge") ?? 0, label: String = one.s("label") ?? ""
        return Button { pick(one) } label: {
            VStack(spacing: 4) {
                ZStack {
                    Circle().fill(Color(hex: 0x1A5CA8)); Circle().strokeBorder(Brand.blue300.opacity(on ? 0 : 0.8), lineWidth: 1.5)
                    if on { Circle().fill(Brand.green) }
                    if n > 0 { Text(ar(n)).font(.custom("IBMPlexSansArabic-Bold", fixedSize: 17)).foregroundStyle(on ? Brand.navy : .white) }
                }.frame(width: 40, height: 40)
                Text(label).font(.plex(13.5, on ? .bold : .medium)).foregroundStyle(.white).lineLimit(1).minimumScaleFactor(0.62)
            }.frame(maxWidth: .infinity).contentShape(Rectangle())
        }.buttonStyle(Press()).accessibilityLabel(label + "، " + (n == 0 ? "لا أحد" : manyOf(n, Nouns.request))).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/* ——— What stands on the hill ——— */
let treeKinds: [String] = ["olive", "fig", "pomegranate", "palm", "vine"]
func treeHigh(_ n: Int) -> CGFloat { n <= 6 ? 78 : n <= 12 ? 52 : n <= 18 ? 42 : 34 }
func seatSize(_ n: Int, _ small: Bool) -> CGFloat { min(small ? 0.42 : 0.46, n <= 4 ? 0.46 : n <= 6 ? 0.40 : 0.32) }
/// It rises out of the hill, one after the other.
private struct Rises: ViewModifier {
    @Environment(\.entered) private var here
    @Environment(\.accessibilityReduceMotion) private var still
    let order: Int
    func body(content: Content) -> some View {
        let late: Double = min(0.6, Double(order) * 0.06) + 0.1
        content.opacity(here ? 1 : 0).offset(y: here ? 0 : 14).animation(still ? nil : .timingCurve(0.2, 0.8, 0.2, 1, duration: 0.3).delay(late), value: here)
    }
}
/// A tree of the garden, its foot in the middle of its frame's lower edge.
struct TreeArt: View {
    let kind: Int; let bare: Bool; let high: CGFloat
    var body: some View {
        let k: CGFloat = high / 100
        Art("tree-" + treeKinds[kind % treeKinds.count] + (bare ? "-bare" : "")).frame(width: 92 * k, height: 112 * k)
    }
}
/// A tree for each juz kept, from the start side; the one that grows is smaller, and bears nothing yet.
private struct TreesStand: View {
    let n: Int; let share: Double; let room: SkyRoom
    private var grows: Bool { share > 0 && n < 30 }
    private var count: Int { n + (grows ? 1 : 0) }
    private var said: String {
        let trees: String = manyOf(n, Noun(one: "شجرةٌ واحدة", two: "شجرتان", few: "أشجار", joined: "أشجارٍ", many: "شجرةً", her: true))
        return n == 0 ? "شجرةٌ تنمو" : trees + "، لكلّ جزءٍ شجرة" + (grows ? "، وواحدةٌ تنمو" : "")
    }
    var body: some View {
        let high: CGFloat = treeHigh(count), wide: CGFloat = min(room.width, 608) - 40
        let step: CGFloat = count > 1 ? min(62, (wide - high * 0.92) / CGFloat(count - 1)) : 0
        ZStack(alignment: .topLeading) {
            ForEach(0..<max(0, count), id: \.self) { i in
                let x: CGFloat = room.width / 2 + step * CGFloat(count - 1) / 2 - step * CGFloat(i)
                tree(i, x, high)
            }
        }
        .frame(width: room.width, height: standHigh + standDeep, alignment: .topLeading).environment(\.layoutDirection, .leftToRight).allowsHitTesting(false)
        .accessibilityElement(children: .ignore).accessibilityLabel(said)
    }
    private func tree(_ i: Int, _ x: CGFloat, _ high: CGFloat) -> some View {
        let grown: Bool = i < n, size: CGFloat = grown ? (i % 2 == 0 ? 1 : 0.92) : CGFloat(0.34 + 0.62 * share)
        let k: CGFloat = high * size / 100, foot: CGFloat = standHigh + room.fall * hillFall(x / room.width) + 5
        return ZStack(alignment: .topLeading) {
            Ellipse().fill(Brand.blueDeep.opacity(0.16)).frame(width: 52 * k, height: 12 * k).position(x: x, y: foot)
            TreeArt(kind: i, bare: !grown, high: high * size).position(x: x, y: foot - 52 * k)
        }.modifier(Rises(order: i))
    }
}
/// A halaqa of eight at most, seated on the hill; each opens what his row opens.
private struct SeatsStand: View {
    @Environment(\.palette) private var p
    let rows: [J]; let girls: Bool; let needs: Set<String>; let size: CGFloat; let room: SkyRoom; let act: (J?) -> Void
    /// From the middle outwards: to the right b, d, f, h, to the left a, c, e, g; whoever is in the middle is m.
    private func figure(_ i: Int) -> String {
        let n: Int = rows.count, middle: Double = Double(n - 1) / 2, far: Double = Double(i) - middle
        if far == 0 { return "m" }
        let out: Int = Int(abs(far).rounded(.up)) - 1
        return far < 0 ? ["b", "d", "f", "h"][min(3, out)] : ["a", "c", "e", "g"][min(3, out)]
    }
    var body: some View {
        let n: Int = rows.count, step: CGFloat = min(84, (min(room.width, 608) - 36) / CGFloat(max(1, n)))
        ZStack(alignment: .topLeading) {
            ForEach(Array(rows.enumerated()), id: \.offset) { i, row in
                let x: CGFloat = room.width / 2 + step * (CGFloat(n - 1) / 2 - CGFloat(i))
                seat(i, row, x, step).modifier(Rises(order: i))
            }
        }.frame(width: room.width, height: standHigh + standDeep, alignment: .topLeading).environment(\.layoutDirection, .leftToRight)
    }
    private func seat(_ i: Int, _ row: J, _ x: CGFloat, _ step: CGFloat) -> some View {
        let art: String = (girls ? "mate-girl-" : "mate-") + figure(i), box: CGRect = artBox(art)
        let wide: CGFloat = box.width * size, high: CGFloat = box.height * size, foot: CGFloat = standHigh + room.fall * hillFall(x / room.width) + 7
        let name: String = (row.s("title") ?? "").split(separator: " ").first.map(String.init) ?? "", worry: Bool = needs.contains(row.s("id") ?? "")
        let centre: CGFloat = foot + box.minY * size + (high + 23) / 2
        return Button { act(row.o("action")) } label: {
            VStack(spacing: 1) {
                Art(art).frame(width: wide, height: high).background(alignment: .bottom) { Ellipse().fill(Brand.blueDeep.opacity(0.16)).frame(width: 118 * size, height: 20 * size).offset(y: 1) }
                Text(name).font(.plex(13, worry ? .bold : .medium)).foregroundStyle(worry ? Brand.navy : p.head).lineLimit(1).minimumScaleFactor(0.7)
                    .padding(.horizontal, worry ? 9 : 2).frame(height: 22).background(worry ? Brand.green : .clear, in: Capsule()).frame(maxWidth: step)
            }.frame(width: max(44, step)).contentShape(Rectangle())
        }
        .buttonStyle(Press()).disabled(row.o("action") == nil).dynamicTypeSize(...DynamicTypeSize.xLarge)
        .accessibilityLabel(name + (worry ? (girls ? "، تحتاج انتباهك" : "، يحتاج انتباهك") : ""))
        .position(x: x, y: centre)
    }
}
/// The account's page: he sits on the crest, on his rug; for whoever is grown, the first letter of the name.
private struct HimselfStand: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let name: String; let room: SkyRoom
    private var letter: String {
        let words: [String] = name.split(separator: " ").map(String.init)
        let own: String = words.count > 1 && ["أ.", "د.", "الشيخ", "الشيخة"].contains(words[0]) ? words[1] : words.first ?? ""
        return String(own.prefix(1))
    }
    var body: some View {
        let mid: CGFloat = room.width / 2
        ZStack(alignment: .topLeading) {
            if session.who == .student {
                GreenRug(width: 188).position(x: mid, y: standHigh + 2)
                Art(session.girl ? "student-girl" : "student-boy").frame(width: 90, height: 124.5).position(x: mid, y: standHigh + 6 - 57).modifier(Rises(order: 0))
            } else {
                Text(letter).font(.custom("IBMPlexSansArabic-Bold", fixedSize: 34)).foregroundStyle(Brand.blue).frame(width: 84, height: 84).background(Brand.blue100, in: Circle())
                    .overlay { Circle().stroke(p.sheet, lineWidth: 5) }.position(x: mid, y: standHigh).modifier(Rises(order: 0))
            }
        }
        .frame(width: room.width, height: standHigh + standDeep, alignment: .topLeading).environment(\.layoutDirection, .leftToRight).allowsHitTesting(false).accessibilityHidden(true)
    }
}

/* ——— A quiet sky over what does not scroll with it ——— */
/// A conversation, a search, a recording: the name in its low sky, and under it a page that fills the rest.
struct QuietTop<Content: View>: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let name: String; let back: (() -> Void)?
    @ViewBuilder let content: () -> Content
    @State private var own = UUID()
    var body: some View {
        GeometryReader { geo in
            let top: CGFloat = geo.safeAreaInsets.top
            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    if let back { BackFace(on: true, act: back) }
                    Text(name).font(.plex(18, .semibold)).foregroundStyle(.white).lineLimit(1).minimumScaleFactor(0.65).accessibilityAddTraits(.isHeader)
                    Spacer(minLength: 0)
                }.dynamicTypeSize(...DynamicTypeSize.accessibility1).padding(.horizontal, 18).padding(.top, 5).padding(.bottom, 16).frame(maxWidth: 608)
                VStack(spacing: 0) {
                    if !session.online { OfflineLine(ink: p.muted).frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 24).padding(.top, 14) }
                    content().frame(maxWidth: .infinity, maxHeight: .infinity)
                }
                .padding(.top, 18).background { Hill(fall: 24).fill(p.sheet).ignoresSafeArea(edges: .bottom) }
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .top)
            .background(alignment: .top) { SkyGround(part: 0.6).frame(height: top + 110).offset(y: -top) }
            .background { p.sheet.ignoresSafeArea() }
        }
        .onAppear { StatusLight.set(own.uuidString, true); Stage.shared.stand(own, true) }
        .onDisappear { StatusLight.set(own.uuidString, false); Stage.shared.stand(own, false) }
    }
}

/// The slim bar of a page with no sky: the way back, what is open, and what belongs to its end.
struct SlimTop<End: View>: View {
    @Environment(\.palette) private var p
    let title: String; let back: () -> Void
    @ViewBuilder let end: () -> End
    var body: some View {
        HStack(spacing: 12) {
            BackFace(on: false, act: back)
            Text(title).font(.plex(18, .semibold)).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.6).frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
            end()
        }.dynamicTypeSize(...DynamicTypeSize.xxxLarge).padding(.horizontal, 18).padding(.top, 3).padding(.bottom, 8)
    }
}
/// The one green button of a page with no sky, as wide as the page.
struct WideGo: View {
    @Environment(\.palette) private var p
    let label: String; var icon: String? = nil; var enabled = true; let act: () -> Void
    @State private var last = Date.distantPast
    var body: some View {
        Button {
            // Two quick touches are one.
            let now = Date()
            guard now.timeIntervalSince(last) > 0.5 else { return }
            last = now
            UIImpactFeedbackGenerator(style: .light).impactOccurred(); act()
        } label: {
            HStack(spacing: 10) {
                if let icon { Image(systemName: icon).font(.system(size: 19, weight: .semibold)).accessibilityHidden(true) }
                Text(label).font(.plex(17, .bold)).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
            }.foregroundStyle(enabled ? Brand.navy : p.muted).padding(.horizontal, 20).padding(.vertical, 6).frame(maxWidth: .infinity, minHeight: 56)
                .background(enabled ? Brand.green : p.greenSoft, in: RoundedRectangle(cornerRadius: 28, style: .continuous)).contentShape(Rectangle())
        }.buttonStyle(Press()).disabled(!enabled)
    }
}
/// What stands at the foot of such a page, over its own colour, with a soft shadow on what is above it.
struct FootSheet<Content: View>: View {
    @Environment(\.palette) private var p
    @ViewBuilder let content: () -> Content
    var body: some View {
        VStack(spacing: 0) { content() }.padding(.horizontal, 20).padding(.top, 14).padding(.bottom, 8).frame(maxWidth: 600).frame(maxWidth: .infinity)
            .background { p.sheet.shadow(color: Brand.navy.opacity(p.dark ? 0.5 : 0.12), radius: 14, y: -4).ignoresSafeArea(edges: .bottom) }
            .dynamicTypeSize(...DynamicTypeSize.accessibility1)
    }
}

/// With the phone's own bar hidden, its swipe from the edge falls asleep: this keeps it awake. Where something would be lost
/// by leaving, it waits for the question.
struct SwipeBack: UIViewControllerRepresentable {
    var allowed = true
    func makeUIViewController(context: Context) -> Finder { Finder() }
    func updateUIViewController(_ controller: Finder, context: Context) { controller.allowed = allowed }
    final class Finder: UIViewController, UIGestureRecognizerDelegate {
        var allowed = true
        override func viewWillAppear(_ animated: Bool) { super.viewWillAppear(animated); wake() }
        override func viewDidAppear(_ animated: Bool) { super.viewDidAppear(animated); wake() }
        private func wake() { guard let swipe = navigationController?.interactivePopGestureRecognizer else { return }; swipe.isEnabled = true; swipe.delegate = self }
        func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool { allowed && (navigationController?.viewControllers.count ?? 0) > 1 }
        func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldBeRequiredToFailBy otherGestureRecognizer: UIGestureRecognizer) -> Bool { otherGestureRecognizer is UIPanGestureRecognizer }
    }
}
