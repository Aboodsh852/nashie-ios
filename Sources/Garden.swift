import SwiftUI

// «بستاني»: a tree for every juz kept, the oldest far off and the newest before him; the one that grows among them, and the
// next three waiting as seeds. The garden one walks in (Garden3D.swift) opens from here.

/* ——— Where each tree stands ——— */
struct GrovePlace: Identifiable { let id: Int; let row: Int; let x: CGFloat; let foot: CGFloat; let high: CGFloat; let grown: Bool }
/// The rows from the back to the front. When there are many the front one is thinned: what has no room there goes behind.
/// The first third on the left of the front is his. `ground` is where the land begins, as a share of the height.
func groveOf(_ juz: Int, _ part: Double, wide: CGFloat, high: CGFloat, ground: CGFloat = 0.34) -> [GrovePlace] {
    let grows: Bool = juz < 30 && (part > 0 || juz == 0), all: Int = min(30, juz + (grows ? 1 : 0))
    // Before a screen is laid out its room is nothing, and nothing can be divided by it.
    if all == 0 || wide < 60 || high < 60 { return [] }
    let k: CGFloat = min(1, high / 548) * between(wide / 390, 1, 1.25)
    let front: CGFloat = (all <= 2 ? 196 : all <= 7 ? 166 : all <= 14 ? 136 : 112) * k
    func share(_ part: Double) -> Int { Int((Double(all) * part).rounded()) }
    var rows: [Int]
    if all <= 2 { rows = [all] } else if all <= 7 { rows = [all / 2, all - all / 2] }
    else if all <= 14 { rows = [share(0.4), share(0.33)] } else { rows = [share(0.32), share(0.27), share(0.23)] }
    if all > 7 { rows.append(all - rows.reduce(0, +)) }
    let last: Int = rows.count - 1
    let feet: [CGFloat] = [[0.80], [0.545, 0.86], [0.52, 0.67, 0.87], [0.47, 0.57, 0.70, 0.88]][last]
    let back: CGFloat = last == 1 ? 0.68 : 0.5
    let tall: [CGFloat] = rows.indices.map { last == 0 ? front : front * (back + (1 - back) * CGFloat($0) / CGFloat(last)) }
    func span(_ row: Int) -> (CGFloat, CGFloat) { let edge: CGFloat = tall[row] * 0.48; return (row == last ? max(0.36 * wide, edge) : edge, wide - edge) }
    for row in stride(from: last, to: 0, by: -1) {
        let (a, b) = span(row), step: CGFloat = tall[row] * (row == last ? (last == 1 ? 0.5 : 0.62) : 0.56)
        let fits: Int = max(1, Int(((b - a) / step).rounded(.down)) + 1)
        if rows[row] > fits { rows[row - 1] += rows[row] - fits; rows[row] = fits }
    }
    var out: [GrovePlace] = [], i: Int = 0
    for row in rows.indices {
        let count: Int = rows[row]
        var (a, b) = span(row)
        // Between the first row and the last they stand a little inwards, so that no column is seen.
        if row > 0 && row < last && count > 1 && count < 6 { let inward: CGFloat = (b - a) / CGFloat(count) * 0.24; a += inward; b -= inward }
        let step: CGFloat = count > 1 ? (b - a) / CGFloat(count - 1) : 0, stray: CGFloat = min(6, step * 0.15)
        for at in 0..<max(0, count) {
            // The same tree is always in the same place and of the same size.
            let seed: Int = (i * 37 + 11) % 23
            var x: CGFloat = count == 1 ? (a + b) / 2 : b - step * CGFloat(at)
            if at > 0 && at < count - 1 { x += CGFloat(seed % 13 - 6) / 6 * stray }
            let place: CGFloat = ground + (feet[row] - 0.34) / 0.66 * (1 - ground)
            out.append(GrovePlace(id: i, row: row, x: x, foot: place * high + CGFloat(seed % 5 - 2) * 1.5, high: tall[row] * (1 - CGFloat(seed % 11) / 100), grown: i < juz))
            i += 1
        }
    }
    return out
}

/* ——— The land and what is on it ——— */
struct GardenScene: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let garden: J; let height: CGFloat
    var ground: CGFloat = 0.34
    /// It may be drawn before anything is touched in it, or behind something else.
    var quiet = false
    @State private var here = false
    @State private var phase: CGFloat = 0
    @State private var chosen: Int?
    /// How many trees stood here when he last looked: only what has grown since then grows before his eyes.
    @State private var seen = 0
    private var juz: Int { min(30, max(0, garden.i("juz") ?? 0)) }
    private var part: Double { min(1, max(0, garden.d("part") ?? 0)) }
    private var girl: Bool { garden.b("girl") }
    private var key: String { String((garden.s("name") ?? "").hashValueStable) }

    var body: some View {
        GeometryReader { geo in
            let wide: CGFloat = geo.size.width, trees: [GrovePlace] = groveOf(juz, part, wide: wide, high: height, ground: ground)
            ZStack(alignment: .topLeading) {
                Land(height: height, ground: ground).frame(width: wide, height: height + 60)
                ForEach(trees) { one in tree(one, wide) }
                seeds(wide)
                gifts(wide)
                himself(wide)
                ForEach(trees) { one in tag(one, wide) }
            }.frame(width: wide, height: height, alignment: .topLeading)
        }
        .frame(height: height).environment(\.layoutDirection, .leftToRight)
        .accessibilityElement(children: .contain).accessibilityLabel(said).accessibilityIdentifier("garden")
        .onAppear(perform: enter)
        .task { await sway() }
    }
    private var said: String { juz == 0 ? "بستانٌ أوّل ما يُغرس" : "بستانٌ فيه " + manyOf(juz, Noun(one: "شجرةٌ واحدة", two: "شجرتان", few: "أشجار", joined: "أشجارٍ", many: "شجرةً", her: true)) + "، لكلّ جزءٍ شجرة" }
    private func enter() {
        if here { return }
        let kept: [Substring] = (UserDefaults.standard.string(forKey: "grove-seen") ?? "").split(separator: "|")
        seen = kept.count == 2 && String(kept[0]) == key ? Int(kept[1]) ?? 0 : 0
        if still || quiet { here = true } else { DispatchQueue.main.async { here = true } }
        if quiet { return }
        if seen > 0 && juz > seen { UIImpactFeedbackGenerator(style: .light).impactOccurred() }
        UserDefaults.standard.set(key + "|" + String(juz), forKey: "grove-seen")
    }
    private func sway() async {
        if still || quiet { return }
        try? await Task.sleep(nanoseconds: 1_600_000_000)
        if Task.isCancelled { return }
        withAnimation(.linear(duration: 9)) { phase = 1 }
    }
    /// The back row first; or, where something has grown since he last looked, that alone and slowly.
    private func grows(_ one: GrovePlace) -> Animation? {
        if still || quiet { return nil }
        let fresh: Bool = seen > 0 && juz > seen
        if fresh { return one.id >= seen ? .easeOut(duration: 1.2).delay(0.4) : nil }
        return .spring(response: 0.55, dampingFraction: 0.72).delay(min(0.9, Double(one.id) * 0.04) + 0.1)
    }
    private func size(_ one: GrovePlace) -> CGFloat { one.grown ? one.high : one.high * CGFloat(0.34 + 0.62 * part) }
    private func number(_ one: GrovePlace) -> Int { 30 - one.id }

    private func tree(_ one: GrovePlace, _ wide: CGFloat) -> some View {
        let high: CGFloat = size(one), k: CGFloat = high / 100
        return ZStack(alignment: .topLeading) {
            Ellipse().fill(Brand.blueDeep.opacity(p.dark ? 0.34 : 0.16)).frame(width: 66 * k, height: 14 * k).position(x: one.x, y: one.foot)
            Button { UISelectionFeedbackGenerator().selectionChanged(); withAnimation(still ? nil : .spring(response: 0.35, dampingFraction: 0.8)) { chosen = chosen == one.id ? nil : one.id } } label: {
                TreeArt(kind: one.id, bare: !one.grown, high: high).contentShape(Rectangle())
            }
            .buttonStyle(Plain()).allowsHitTesting(!quiet)
            .modifier(Sway(phase: phase, lag: Double(one.id) * 0.7))
            .scaleEffect(here ? 1 : 0.02, anchor: UnitPoint(x: 0.5, y: 0.964)).animation(grows(one), value: here)
            .position(x: one.x, y: one.foot - 52 * k)
            .accessibilityLabel("الجزء " + ar(number(one)) + "، " + speciesName(number(one)) + "، " + juzStanding(number(one), held: juz, part: part, girl: girl))
        }
    }
    /// Its share over the one that grows; over any other, once touched, its juz and its kind.
    @ViewBuilder private func tag(_ one: GrovePlace, _ wide: CGFloat) -> some View {
        let on: Bool = chosen == one.id, percent: String = leftPercent(ar(Int((part * 100).rounded())) + "٪")
        let kept: String = "الجزء " + ar(number(one)) + " · " + speciesName(number(one)), next: String = "الجزء " + juzOrdinal(juz + 1) + " · " + percent
        let text: String = one.grown ? kept : on ? next : percent
        if on || (!one.grown && part > 0) {
            let half: CGFloat = max(23, (lineWidth(text, 13.5, .bold) + 24) / 2)
            Text(text).font(.custom("IBMPlexSansArabic-Bold", fixedSize: 13.5)).foregroundStyle(Brand.navy).lineLimit(1).frame(width: half * 2, height: on ? 30 : 24)
                .background(Color.white, in: Capsule()).shadow(color: Brand.navy.opacity(on ? 0.18 : 0), radius: 5, y: 2)
                .environment(\.layoutDirection, .rightToLeft).opacity(here ? 1 : 0).animation(still || quiet ? nil : .easeOut(duration: 0.3).delay(0.9), value: here)
                .position(x: between(one.x, half + 6, max(half + 6, wide - half - 6)), y: max(24, one.foot - size(one) - (on ? 14 : 18)))
                .transition(.scale(scale: 0.6, anchor: .bottom).combined(with: .opacity)).allowsHitTesting(false).accessibilityHidden(true)
        }
    }
    /// The next three juz: two leaves in a ring of dots.
    private func seeds(_ wide: CGFloat) -> some View {
        let count: Int = max(0, min(3, 29 - juz)), spots: [(CGFloat, CGFloat)] = [(0.58, 0.968), (0.75, 0.956), (0.91, 0.974)]
        return ForEach(0..<count, id: \.self) { n in
            SeedArt().frame(width: 40, height: 24).position(x: spots[n].0 * wide, y: spots[n].1 * height)
        }.accessibilityHidden(true)
    }
    private func himself(_ wide: CGFloat) -> some View {
        let k: CGFloat = min(1, height / 548), x: CGFloat = 0.17 * wide, foot: CGFloat = 0.9 * height, size: CGFloat = 74 * k
        return ZStack(alignment: .topLeading) {
            GreenRug(width: 110 * k).position(x: x, y: foot)
            Art(girl ? "student-girl" : "student-boy").frame(width: size, height: size * 234 / 169.2).position(x: x, y: foot + 3 - size * 0.63)
        }.allowsHitTesting(false).accessibilityHidden(true)
    }
    /// What he bought for it, each once: the roses along the front, the lantern and the bench beside him.
    @ViewBuilder private func gifts(_ wide: CGFloat) -> some View {
        let own = Set(garden.strings("decor"))
        if !own.isEmpty {
            Canvas { g, size in
                func dot(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat) -> Path { Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)) }
                if own.contains("lantern") {
                    let x: CGFloat = wide * 0.045 + 6, y: CGFloat = height * 0.77
                    g.fill(Path(roundedRect: CGRect(x: x - 1.5, y: y, width: 3, height: height * 0.12), cornerRadius: 1.5), with: .color(Brand.navy))
                    g.fill(dot(x, y - 6, 17), with: .color(.white.opacity(0.36)))
                    g.fill(Path(roundedRect: CGRect(x: x - 6, y: y - 15, width: 12, height: 17), cornerRadius: 4), with: .color(Brand.blue))
                    g.fill(Path(roundedRect: CGRect(x: x - 3.5, y: y - 12, width: 7, height: 11), cornerRadius: 3), with: .color(.white))
                }
                if own.contains("bench") {
                    let x: CGFloat = wide * 0.37, y: CGFloat = height * 0.925
                    for (dy, tall) in [(-19.0, 5.0), (-11.0, 5.0)] as [(CGFloat, CGFloat)] { g.fill(Path(roundedRect: CGRect(x: x - 25, y: y + dy, width: 50, height: tall), cornerRadius: 2), with: .color(Color(hex: 0xCF9A72))) }
                    for dx in [-19.0, 16.0] as [CGFloat] { g.fill(Path(CGRect(x: x + dx, y: y - 19, width: 3, height: 22)), with: .color(Color(hex: 0xC08A62))) }
                }
                if own.contains("flowers") {
                    for n in 0..<9 {
                        let x: CGFloat = wide * (CGFloat(n) + 0.5) / 9, y: CGFloat = height * 0.985 + 34 * hillFall(x / wide) - 9 - CGFloat(n % 2) * 6
                        for k in 0..<5 { let a: Double = Double(k) * 2 * Double.pi / 5; g.fill(dot(x + CGFloat(cos(a)) * 3.4, y + CGFloat(sin(a)) * 3.4, 3), with: .color(.white)) }
                        g.fill(dot(x, y, 2.4), with: .color(Brand.blue))
                    }
                }
            }.frame(width: wide, height: height + 40).allowsHitTesting(false).accessibilityHidden(true)
        }
    }
}
private struct Plain: ButtonStyle { func makeBody(configuration: Configuration) -> some View { configuration.label } }
/// Three slow breaths of wind, a degree to each side, and then it stands.
private struct Sway: GeometryEffect {
    var phase: CGFloat
    let lag: Double
    var animatableData: CGFloat { get { phase } set { phase = newValue } }
    func effectValue(size: CGSize) -> ProjectionTransform {
        if phase <= 0 || phase >= 1 { return ProjectionTransform(.identity) }
        let calm: Double = min(1, Double(min(phase, 1 - phase)) * 8), angle: Double = sin(Double(phase) * 6 * Double.pi + lag) * calm * Double.pi / 180
        let foot = CGPoint(x: size.width / 2, y: size.height * 0.964)
        return ProjectionTransform(CGAffineTransform(translationX: foot.x, y: foot.y).rotated(by: CGFloat(angle)).translatedBy(x: -foot.x, y: -foot.y))
    }
}
/// Four hills over each other, in tints of the logo's green; by night the same under its navy.
private struct Land: View {
    @Environment(\.palette) private var p
    let height: CGFloat; let ground: CGFloat
    var body: some View {
        let dark: Bool = p.dark
        Canvas { g, size in
            let starts: [CGFloat] = [0.34, 0.46, 0.60, 0.76], shade: [Double] = [0.66, 0.62, 0.57, 0.53]
            let day: [UInt32] = [0xE4F1D4, 0xD5EABC, 0xC6E2A4, 0xB4D98A], night: [UInt32] = [0xADD480, 0x93C55B, 0x93C55B, 0x79B547]
            let waves: [[CGFloat]] = [[0.03, -0.02, 0.02, -0.01], [-0.02, 0.03, -0.01, 0.015], [0.015, -0.02, 0.02, -0.012], [0, 0.03, -0.02, 0.02]]
            for n in 0..<4 {
                let base: CGFloat = ground + (starts[n] - 0.34) / 0.66 * (1 - ground), w: [CGFloat] = waves[n]
                func y(_ at: Int) -> CGFloat { (base + w[at]) * height }
                var hill = Path()
                hill.move(to: CGPoint(x: 0, y: y(0)))
                hill.addCurve(to: CGPoint(x: size.width, y: y(3)), control1: CGPoint(x: size.width * 0.3, y: y(1)), control2: CGPoint(x: size.width * 0.66, y: y(2)))
                hill.addLine(to: CGPoint(x: size.width, y: size.height)); hill.addLine(to: CGPoint(x: 0, y: size.height)); hill.closeSubpath()
                g.fill(hill, with: .color(Color(hex: dark ? night[n] : day[n])))
                if dark { g.fill(hill, with: .color(Brand.blueDeep.opacity(shade[n]))) }
            }
        }.allowsHitTesting(false).accessibilityHidden(true)
    }
}
private struct SeedArt: View {
    var body: some View {
        Canvas { g, size in
            let c = CGPoint(x: size.width / 2, y: size.height * 0.62)
            g.stroke(Path(ellipseIn: CGRect(x: c.x - 17, y: c.y - 6.5, width: 34, height: 13)), with: .color(.white), style: StrokeStyle(lineWidth: 2, lineCap: .round, dash: [0.5, 5]))
            for side in [-1.0, 1.0] as [CGFloat] {
                var leaf = Path()
                leaf.move(to: c)
                leaf.addCurve(to: CGPoint(x: c.x + side * 12, y: c.y - 7), control1: CGPoint(x: c.x + side * 2, y: c.y - 7), control2: CGPoint(x: c.x + side * 8, y: c.y - 8))
                leaf.addCurve(to: c, control1: CGPoint(x: c.x + side * 10, y: c.y - 1), control2: CGPoint(x: c.x + side * 5, y: c.y + 1))
                leaf.closeSubpath()
                g.fill(leaf, with: .color(Brand.greenStrong))
            }
        }
    }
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
    var body: some View {
        SkyPage(id: own, title: low.name, go: go, cut: LowCut(fall: 36, part: 0.9, back: back, whole: true), refresh: refresh) { room in
            let high: CGFloat = room.height * 0.65, own: LowPlan = plan(room), ground: CGFloat = max(0.34, (own.s + 4) / high)
            ZStack(alignment: .top) {
                GardenScene(garden: garden, height: high, ground: min(0.6, ground))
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
    /// What he has that this scene does not show, for it has no sky and no gate: it is in the garden one walks in, and that is said.
    private var onlyThere: String? {
        let own = Set(garden.strings("decor")), her: Bool = garden.b("girl")
        var names: [String] = []
        if own.contains("sign") { names.append(her ? "لوحةٌ باسمكِ" : "لوحةٌ باسمك") }
        if own.contains("moon") { names.append("هلالٌ في السماء") }
        if own.contains("stars") { names.append("سماءٌ مرصّعة") }
        if names.isEmpty { return nil }
        let him: Bool = names.count == 1 && own.contains("moon"), see: String = her ? (him ? "ترينه" : "ترينها") : (him ? "تراه" : "تراها")
        return names.joined(separator: "، و") + "، " + see + (her ? " في بستانكِ المجسّم" : " في بستانك المجسّم")
    }
    /// The rows that have no tile, and after them the garden one walks in.
    private var others: [J] {
        let way: [String: Any] = ["type": "walk"]
        let walk: [String: Any] = ["id": "walk", "title": speak("تجوّل في البستان", "تجوّلي في البستان"), "sub": onlyThere ?? "يُدار ويُقرَّب، ولكلّ شجرةٍ جزؤها", "icon": "garden", "tone": "green", "action": way]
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
