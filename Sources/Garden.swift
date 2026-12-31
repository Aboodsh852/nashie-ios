import SwiftUI

// «بستاني»: a tree for every juz kept, the oldest far off and the newest before him; the one that grows among them, and the
// next three waiting as seeds. The pictures and their places are Orchard.swift's; the garden one walks in is Garden3D.swift's.

/* ——— The land and what is on it ——— */
struct GardenScene: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    @Environment(\.displayScale) private var points
    let garden: J; let height: CGFloat
    /// The strip of the clock, and where the words over the sky end.
    var down: CGFloat = 0
    var words: CGFloat = 0
    /// Behind something else: nothing is touched in it, and nothing moves.
    var quiet = false
    @State private var land: Painted?
    @State private var cast: [GroveSprite] = []
    @State private var whole: Painted?
    /// The scene that is seen now.
    @State private var shown = ""
    @State private var here = false
    @State private var chosen: Int?
    /// How many trees stood here when he last looked: only what has grown since then grows before his eyes.
    @State private var seen = 0
    @State private var letting: Task<Void, Never>?

    private func spec(_ wide: CGFloat) -> GroveSpec {
        // On a wide screen no more points are painted than can be told apart.
        let fine: CGFloat = max(1, min(points, 2200 / max(1, wide)))
        return GroveSpec(juz: min(30, max(0, garden.i("juz") ?? 0)), part: min(1, max(0, garden.d("part") ?? 0)), decor: Set(garden.strings("decor")).sorted(), dark: p.dark, name: garden.s("name") ?? "",
                         wide: wide, crest: height, down: down, words: words, scale: fine)
    }
    var body: some View {
        GeometryReader { geo in
            let own: GroveSpec = spec(geo.size.width), places: [GrovePlace] = own.places
            ZStack(alignment: .topLeading) {
                FarLand(dark: own.dark).frame(width: own.wide, height: own.full)
                if let land { picture(land, own).transition(.opacity) }
                ForEach(cast) { one in sprite(one, own) }
                if let whole { picture(whole, own).transition(.opacity) }
                ForEach(places) { one in touched(one, own) }
                ForEach(places) { one in tag(one, own) }
            }
            .frame(width: own.wide, height: height, alignment: .topLeading)
            .task(id: own.key) { await open(own) }
        }
        .frame(height: height).environment(\.layoutDirection, .leftToRight)
        .accessibilityElement(children: .contain).accessibilityLabel(said).accessibilityIdentifier(whole == nil ? "garden" : "garden-drawn")
        .onAppear { letting?.cancel(); letting = nil }
        .onDisappear(perform: leave)
    }
    private func picture(_ one: Painted, _ own: GroveSpec) -> some View {
        Image(decorative: one.image, scale: own.scale).resizable().frame(width: own.wide, height: own.full).allowsHitTesting(false)
    }

    /* The ground first, then all that stands on it, and then one picture in the place of them all. */
    private func open(_ own: GroveSpec) async {
        if own.wide < 60 || own.crest < 60 || (shown == own.key && whole != nil) { return }
        if let kept = Grove.shared.kept(own.key) { land = nil; cast = []; whole = kept; shown = own.key; here = true; note(own); return }
        let first: Bool = whole == nil
        let ground: Painted? = await Task.detached(priority: .userInitiated) { GrovePainter.land(own) }.value
        if Task.isCancelled { return }
        guard let ground else { here = true; return }
        if first { withAnimation(still || quiet ? nil : .easeOut(duration: 0.2)) { land = ground } }
        let all: [GroveSprite] = await Task.detached(priority: .userInitiated) { GrovePainter.cast(own) }.value
        if Task.isCancelled { return }
        read()
        let fresh: Bool = seen > 0 && own.juz > seen, moves: Bool = !still && !quiet && (first || fresh)
        if moves {
            here = false; land = ground; cast = all; whole = nil
            // They are laid small, and grow in the next breath.
            try? await Task.sleep(nanoseconds: 30_000_000)
            here = true
            if fresh { UIImpactFeedbackGenerator(style: .light).impactOccurred() }
        }
        note(own)
        let painted: Painted? = await Task.detached(priority: .userInitiated) { GrovePainter.bake(own, ground, all) }.value
        guard let painted else { land = ground; cast = all; here = true; return }
        Grove.shared.keep(own.key, painted)
        if moves { try? await Task.sleep(nanoseconds: 1_900_000_000) }
        if Task.isCancelled { return }
        withAnimation(still || quiet ? nil : .easeOut(duration: 0.25)) { whole = painted }
        shown = own.key; here = true
        try? await Task.sleep(nanoseconds: 400_000_000)
        if !Task.isCancelled { land = nil; cast = [] }
    }
    /// Left for long, the pictures are let go of: they are the heaviest thing the app holds.
    private func leave() {
        letting?.cancel()
        letting = Task {
            try? await Task.sleep(nanoseconds: 90_000_000_000)
            if Task.isCancelled { return }
            whole = nil; land = nil; cast = []; shown = ""
            Grove.shared.clear()
        }
    }
    private var key: String { String((garden.s("name") ?? "").hashValueStable) }
    private func read() {
        let kept: [Substring] = (UserDefaults.standard.string(forKey: "grove-seen") ?? "").split(separator: "|")
        seen = kept.count == 2 && String(kept[0]) == key ? Int(kept[1]) ?? 0 : 0
    }
    private func note(_ own: GroveSpec) { if !quiet { UserDefaults.standard.set(key + "|" + String(own.juz), forKey: "grove-seen") } }

    /* What moves: each grows out of the ground about its own foot. */
    /// The back row first; or, where something has grown since he last looked, that alone and slowly.
    private func grows(_ one: GroveSprite, _ own: GroveSpec) -> Animation? {
        let fresh: Bool = seen > 0 && own.juz > seen
        if let tree = one.tree {
            if fresh { return tree >= seen && tree < own.juz ? .easeOut(duration: 1.2).delay(0.4) : nil }
            return .spring(response: 0.55, dampingFraction: 0.74).delay(min(0.9, Double(tree) * 0.04) + 0.05)
        }
        return fresh ? nil : .easeOut(duration: 0.35).delay(0.1)
    }
    @ViewBuilder private func sprite(_ one: GroveSprite, _ own: GroveSpec) -> some View {
        let small: CGFloat = one.tree == nil ? 0.86 : 0.02
        // What was here when he last looked stands already; only what is new comes up.
        let fresh: Bool = seen > 0 && own.juz > seen, new: Bool = (one.tree ?? -1) >= seen && (one.tree ?? 99) < own.juz, up: Bool = here || (fresh && !new)
        Image(decorative: one.image, scale: own.scale).resizable().frame(width: one.rect.width, height: one.rect.height)
            .scaleEffect(up ? 1 : small, anchor: one.foot).opacity(up || one.tree != nil ? 1 : 0).animation(grows(one, own), value: up)
            .offset(x: one.rect.minX, y: one.rect.minY).allowsHitTesting(false)
    }

    /* What is touched, and what it says. */
    private func label(_ one: GrovePlace, _ own: GroveSpec) -> String {
        let juz: Int = 30 - one.id, what: String = one.id < own.juz ? speciesName(juz) : leftPercent(ar(Int((own.part * 100).rounded())) + "٪")
        return "الجزء " + ar(juz) + " · " + what
    }
    /// The tree without its shadow; the nearer one is touched before the one behind it.
    private func touched(_ one: GrovePlace, _ own: GroveSpec) -> some View {
        let tall: CGFloat = own.tall(one), wide: CGFloat = max(40, tall * 0.8), high: CGFloat = max(40, tall)
        let heard: String = label(one, own).replacingOccurrences(of: " · ", with: "، ") + (one.id < own.juz ? "" : "، تنمو الآن")
        return Button { UISelectionFeedbackGenerator().selectionChanged(); withAnimation(still ? nil : .spring(response: 0.35, dampingFraction: 0.8)) { chosen = chosen == one.id ? nil : one.id } } label: {
            Color.clear.frame(width: wide, height: high).contentShape(Rectangle())
        }.buttonStyle(Plain()).disabled(quiet).accessibilityLabel(heard).position(x: one.x, y: own.down + one.foot - high / 2)
    }
    /// Its share over the one that grows; over any other, once touched, its juz and its kind.
    @ViewBuilder private func tag(_ one: GrovePlace, _ own: GroveSpec) -> some View {
        let on: Bool = chosen == one.id, growing: Bool = one.id >= own.juz
        if on || growing {
            let text: String = on ? label(one, own) : leftPercent(ar(Int((own.part * 100).rounded())) + "٪")
            let half: CGFloat = max(23, (lineWidth(text, 13.5, .bold) + 24) / 2), up: CGFloat = own.down + one.foot - own.tall(one) - (on ? 14 : 18)
            Text(text).font(.custom("IBMPlexSansArabic-Bold", fixedSize: 13.5)).foregroundStyle(Brand.navy).lineLimit(1).frame(width: half * 2, height: on ? 30 : 24)
                .background(Color.white, in: Capsule()).shadow(color: Brand.navy.opacity(0.22), radius: 5, y: 2)
                .environment(\.layoutDirection, .rightToLeft).opacity(here ? 1 : 0).animation(still || quiet ? nil : .easeOut(duration: 0.3).delay(0.9), value: here)
                .position(x: between(one.x, half + 6, max(half + 6, own.wide - half - 6)), y: max(24, up))
                .transition(.scale(scale: 0.6, anchor: .bottom).combined(with: .opacity)).allowsHitTesting(false).accessibilityHidden(true)
        }
    }
    /// Everything he bought, by the shop's own names, for who hears the garden and does not see it: as Android says it.
    private static let shop: [(String, String)] = [("flowers", "أحواض الورد"), ("lantern", "فانوسٌ مضيء"), ("bench", "مقعدٌ للمراجعة"), ("birds", "سربُ عصافير"), ("palm", "نخلةٌ باسقة"), ("fountain", "نافورة"), ("stream", "ساقية ماء"), ("arch", "قوسُ الياسمين"), ("well", "بئرٌ عذبة"), ("kite", "طائرةٌ ورقية"), ("moon", "هلالٌ في السماء"), ("stars", "سماءٌ مرصّعة")]
    private var bought: String? {
        let girl: Bool = garden.b("girl"), night: Bool = p.dark, decor: Set<String> = Set(garden.strings("decor"))
        var names: [String] = Self.shop.filter { one in decor.contains(one.0) && (night || (one.0 != "moon" && one.0 != "stars")) }.map { one in one.1 }
        if decor.contains("sign") { names.append(girl ? "لوحةٌ باسمكِ" : "لوحةٌ باسمك") }
        return names.isEmpty ? nil : (girl ? "وفي بستانكِ: " : "وفي بستانك: ") + names.joined(separator: "، و")
    }
    /// The garden in words, as Android says it.
    private var said: String {
        let juz: Int = min(30, max(0, garden.i("juz") ?? 0)), part: Int = Int((min(1, max(0, garden.d("part") ?? 0)) * 100).rounded())
        var out: [String] = []
        if juz > 0 { out.append(manyOf(juz, Noun(one: "شجرةٌ واحدة", two: "شجرتان", few: "أشجار", joined: "أشجارٍ", many: "شجرةً", her: true)) + "، لكلّ جزءٍ شجرة") }
        if juz < 30 && part > 0 { out.append((juz > 0 ? "و" : "") + "شجرةٌ تنمو، " + ar(part) + "٪ من جزئها") }
        if juz < 30 { out.append("وما بعدها بذورٌ تنتظر") }
        if let bought { out.append(bought) }
        return out.isEmpty ? "بستاني" : out.joined(separator: "، ")
    }
}
private struct Plain: ButtonStyle { func makeBody(configuration: Configuration) -> some View { configuration.label } }
/// For the moment before the ground itself is there: its own colours, and no white between.
private struct FarLand: View {
    let dark: Bool
    private var stops: [Gradient.Stop] {
        if dark { return [.init(color: Color(hex: 0x05183A), location: 0), .init(color: Color(hex: 0x0F3A73), location: 0.24), .init(color: Color(hex: 0x274269), location: 0.36), .init(color: Color(hex: 0x233C4C), location: 0.42), .init(color: Color(hex: 0x1B303D), location: 1)] }
        return [.init(color: Color(hex: 0x02489D), location: 0), .init(color: Color(hex: 0x1F62AF), location: 0.2), .init(color: Color(hex: 0x88ABC1), location: 0.36), .init(color: Color(hex: 0x738D4B), location: 0.41), .init(color: Color(hex: 0x5B7A2A), location: 1)]
    }
    var body: some View { LinearGradient(stops: stops, startPoint: .top, endPoint: .bottom).allowsHitTesting(false).accessibilityHidden(true) }
}

/* ——— The whole tab ——— */
struct GardenHome: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let low: Low; let root: Bool
    var go: Go? = nil
    var back: (() -> Void)? = nil
    let account: (() -> Void)?; let perform: (J?) -> Void; let setParam: (String, String) -> Void; let refresh: () async -> Void
    @State private var own = UUID().uuidString
    private var garden: J { low.garden ?? J([:]) }
    /// The words alone: here the trees have a land of their own.
    private func plan(_ room: SkyRoom) -> LowPlan { var words = low; words.living = .nothing; return LowPlan.of(words, room, unit, root: root, offline: !session.online, seam: false) }
    /// Two thirds of the screen; lower only where large words need the room.
    private func crest(_ room: SkyRoom, _ words: CGFloat) -> CGFloat { min(room.height * 0.85, max(room.height * 0.66, words / 0.4)) }
    var body: some View {
        SkyPage(id: own, title: low.name, go: go, cut: LowCut(fall: 36, part: 0.9, back: back, whole: true), refresh: refresh) { room in
            let own: LowPlan = plan(room), words: CGFloat = own.s - own.foot + 4, high: CGFloat = crest(room, words)
            ZStack(alignment: .top) {
                GardenScene(garden: garden, height: high, down: room.top * 0.75, words: words)
                LowSky(low: low, plan: own, room: room, root: root, waiting: false, himself: false, offline: !session.online, account: account, choose: { _, _ in }, act: perform)
            }.frame(width: room.width, height: high, alignment: .top)
        } sheet: { room in
            VStack(alignment: .leading, spacing: 0) {
                if !low.line.isEmpty && (!session.online || !plan(room).lined) { Said(low.line, 15, 24, .medium).foregroundStyle(p.muted).padding(.bottom, 10) }
                rank
                tiles
                PageBlocks(blocks: others, end: low.end, perform: perform, setParam: setParam).padding(.top, 14)
            }.frame(maxWidth: 560, alignment: .leading).padding(.horizontal, 24).padding(.top, go == nil ? 28 : 50).frame(maxWidth: .infinity)
        }
    }

    /* Where he stands among the ranks. */
    @ViewBuilder private var rank: some View {
        if let rank = garden.s("rank"), !rank.isEmpty {
            let share: Double = min(1, max(0, garden.d("share") ?? 0)), next: String = garden.s("toNext") ?? "", line: String = garden.s("rankLine") ?? ""
            VStack(alignment: .leading, spacing: 0) {
                ViewThatFits(in: .horizontal) {
                    HStack(alignment: .firstTextBaseline, spacing: 12) { Said(rank, 26, 36, .bold).foregroundStyle(p.head).fixedSize(); Spacer(minLength: 8); Said(next, 15, 24, .medium).foregroundStyle(p.muted).fixedSize() }
                    VStack(alignment: .leading, spacing: 0) { Said(rank, 26, 36, .bold).foregroundStyle(p.head); if !next.isEmpty { Said(next, 15, 24, .medium).foregroundStyle(p.muted) } }.frame(maxWidth: .infinity, alignment: .leading)
                }
                FillBar(share: share, color: Brand.green, track: p.accentSoft, height: 8).padding(.top, 8)
                if !line.isEmpty { RankLine(line: line).padding(.top, 10) }
            }.accessibilityElement(children: .combine)
        }
    }
    private func row(_ id: String) -> J? { low.page.flatMap { $0.a("rows") }.first { $0.s("id") == id && $0.o("action") != nil } }
    /// The fruits keep their way to the market even where the server sends no row for it.
    private var purse: J? { garden.o("walletAction").map { J(["title": $0.s("title") ?? "سوق الثمار", "action": $0.raw]) } }
    private var tiles: some View {
        let medals: J? = row("medals"), market: J? = row("market") ?? purse
        return Group {
            if medals != nil || market != nil {
                TilePair {
                    if let medals { ToolTile(title: medals.s("title") ?? "", sub: medals.s("sub") ?? "", green: false, height: 128, act: { perform(medals.o("action")) }) { MedalTrio() }.accessibilityIdentifier("medals-tile") }
                    if let market { ToolTile(title: market.s("title") ?? "", sub: garden.s("wallet") ?? market.s("sub") ?? "", green: true, height: 128, act: { perform(market.o("action")) }) { FruitBranch() }.accessibilityIdentifier("market-tile") }
                }.padding(.top, 24)
            }
        }
    }
    /// The crescent and the stars are seen by night alone: by day it is said where they are.
    private var byNight: String? {
        let own = Set(garden.strings("decor")), her: Bool = garden.b("girl"), moon: Bool = own.contains("moon"), stars: Bool = own.contains("stars")
        if p.dark || (!moon && !stars) { return nil }
        let names: String = [moon ? "هلالٌ في السماء" : "", stars ? "سماءٌ مرصّعة" : ""].filter { !$0.isEmpty }.joined(separator: "، و")
        let see: String = moon && stars ? (her ? "ترينهما" : "تراهما") : moon ? (her ? "ترينه" : "تراه") : (her ? "ترينها" : "تراها")
        return names + "، " + see + (her ? " في بستانكِ ليلًا" : " في بستانك ليلًا")
    }
    /// The rows that have no tile, and after them the garden one walks in.
    private var others: [J] {
        let way: [String: Any] = ["type": "walk"]
        let walk: [String: Any] = ["id": "walk", "title": speak("تجوّل في البستان", "تجوّلي في البستان"), "sub": byNight ?? "يُدار ويُقرَّب، ولكلّ شجرةٍ جزؤها", "icon": "garden", "tone": "green", "action": way]
        var out: [J] = []
        for block in low.page {
            guard block.type == "rows" else { out.append(block); continue }
            let rows: [J] = block.a("rows").filter { !["medals", "market"].contains($0.s("id") ?? "") || $0.o("action") == nil }
            if !rows.isEmpty { out.append(J(["type": "rows", "rows": rows.map(\.raw)])) }
        }
        out.append(J(["type": "rows", "rows": [walk]]))
        return out
    }
}
/// What the rank says of him; the words of a verse in it are in the mushaf's own face.
private struct RankLine: View {
    @Environment(\.palette) private var p
    let line: String
    private var parts: (before: String, verse: String, after: String)? {
        guard let open = line.firstIndex(of: "﴿"), let close = line.lastIndex(of: "﴾"), open < close else { return nil }
        return (String(line[..<open]).trimmingCharacters(in: .whitespaces), String(line[open...close]), String(line[line.index(after: close)...]).trimmingCharacters(in: .whitespaces))
    }
    var body: some View {
        if let parts {
            VStack(alignment: .leading, spacing: 2) {
                if !parts.before.isEmpty { Said(parts.before, 15, 24).foregroundStyle(p.muted) }
                Text(parts.verse).font(.custom("KFGQPCHAFSUthmanicScript-Regula", size: 20)).lineSpacing(6).foregroundStyle(p.head).fixedSize(horizontal: false, vertical: true)
                if !parts.after.isEmpty { Said(parts.after, 15, 24).foregroundStyle(p.muted) }
            }.multilineTextAlignment(.leading)
        } else { Said(line, 15, 24).foregroundStyle(p.muted).multilineTextAlignment(.leading) }
    }
}
/// Three fruits on a branch.
private struct FruitBranch: View {
    var body: some View {
        Canvas { g, size in
            let k: CGFloat = size.width / 96
            var c = g
            c.scaleBy(x: k, y: k)
            var branch = Path(); branch.move(to: CGPoint(x: 4, y: 11)); branch.addCurve(to: CGPoint(x: 92, y: 12), control1: CGPoint(x: 34, y: 2), control2: CGPoint(x: 66, y: 4))
            c.stroke(branch, with: .color(Color(hex: 0xCF9A72)), style: StrokeStyle(lineWidth: 4, lineCap: .round))
            let fruits: [(CGFloat, CGFloat, CGFloat, Color)] = [(20, 7, 25, Brand.green), (47, 5, 27, Brand.blue), (74, 6, 28, Brand.green)]
            for (x, from, y, ink) in fruits {
                var stem = Path(); stem.move(to: CGPoint(x: x, y: from)); stem.addLine(to: CGPoint(x: x, y: y - 9))
                c.stroke(stem, with: .color(Color(hex: 0xC08A62)), lineWidth: 2)
                c.fill(Path(ellipseIn: CGRect(x: x - 11, y: y - 11, width: 22, height: 22)), with: .color(ink))
                var shine = Path(); shine.addArc(center: CGPoint(x: x, y: y), radius: 7, startAngle: .degrees(200), endAngle: .degrees(255), clockwise: false)
                c.stroke(shine, with: .color(.white.opacity(0.75)), style: StrokeStyle(lineWidth: 2, lineCap: .round))
            }
        }.aspectRatio(96 / 40, contentMode: .fit).frame(maxWidth: 104).environment(\.layoutDirection, .leftToRight).accessibilityHidden(true)
    }
}
