import SwiftUI

// The halaqa itself: the teacher at the head of the rug, the students round it, each place saying how its student's day
// stands. Whose turn it is sits in front, facing the teacher. Every figure is a drawing of its own (Resources/art.json) whose
// (0,0) is the place it sits on; the places are told in the drawing's units, from the middle of the rug.

/* ——— Who sits, and how his day stands ——— */
enum Standing { case waiting, came, late, absent, excused, heard }
struct Sitter: Identifiable {
    let id: String; let name: String; let letter: String; let girl: Bool; let standing: Standing
    var mark: String? = nil
    var me = false
    var action: J? = nil
    /// There, and so drawn; the others are a cushion or the dotted ring alone.
    var here: Bool { standing == .came || standing == .late || standing == .heard }
    /// «بشر، حاضر»، «سالم، سُمّع له، ٩٥».
    var said: String {
        if me { return name }
        let how: String
        switch standing {
        case .came: how = girl ? "حاضرة" : "حاضر"
        case .late: how = girl ? "متأخّرة" : "متأخّر"
        case .absent: how = girl ? "غائبة" : "غائب"
        case .excused: how = girl ? "مستأذنة" : "مستأذن"
        case .heard: how = girl ? "سُمّع لها" : "سُمّع له"
        case .waiting: how = girl ? "لم تحضر بعد" : "لم يحضر بعد"
        }
        return name + "، " + how + (mark.map { "، " + $0 } ?? "")
    }
}
/// The places read from the sitting's own list: attendance from the choice on the row, a recitation from its mark. Where the
/// sitting is closed, or is not today, nothing says who came: only who was heard is known.
func sittersOf(_ rows: [J], away: Set<String> = []) -> [Sitter] {
    var out: [Sitter] = []
    for row in rows {
        guard let avatar = row.o("avatar") else { continue }
        let id: String = row.s("id") ?? row.id, name: String = row.s("title") ?? "", girl: Bool = avatar.b("girl")
        let word: String? = row.a("segments").first { $0.b("selected") }?.s("label")
        let mark: String? = row.s("trailing")
        let standing: Standing
        if mark != nil { standing = .heard }
        else {
            switch word {
            case "حاضر": standing = .came
            case "متأخّر": standing = .late
            case "غائب": standing = .absent
            default: standing = away.contains(id) ? .excused : .waiting
            }
        }
        out.append(Sitter(id: id, name: name, letter: name.isEmpty ? avatar.s("letter") ?? "" : letterOf(name), girl: girl, standing: standing, mark: mark, action: row.o("action")))
    }
    return out
}
/// The student's own halaqa: everyone is seated, for nothing is said here of who came.
func matesOf(_ items: [J]) -> [Sitter] {
    var out: [Sitter] = []
    for (at, one) in items.enumerated() {
        let name: String = one.s("name") ?? ""
        out.append(Sitter(id: "mate-\(at)", name: name, letter: String(name.prefix(1)), girl: one.b("girl"), standing: .came, me: one.b("me")))
    }
    return out
}
func mostlyGirls(_ all: [Sitter]) -> Bool { all.filter(\.girl).count * 2 > all.count }

/* ——— Where they sit ——— */
struct Settled: Identifiable {
    /// Where the name stands: over the head, at the feet, or on the side of the rug's middle, with a small point towards him.
    enum Tag { case above, under, inward }
    let sitter: Sitter
    /// The figure's letter in the drawings: «mate-a» or «mate-girl-a».
    let figure: String
    let x: CGFloat; let y: CGFloat; let size: CGFloat; let tall: CGFloat
    let front: Bool; let tag: Tag
    /// How near the middle of the rug his name may come: past that it would lie on his neighbour, or on the teacher.
    var clear: CGFloat = 0
    var id: String { sitter.id }
}
/// The angles of one side, from the teacher down. Two and four are parted a little unevenly, so that no name and no head lies
/// on the one behind it.
func sideAngles(_ n: Int) -> [Double] {
    if n <= 0 { return [] }
    if n == 1 { return [96] }
    if n == 2 { return [54, 132] }
    if n == 4 { return [34, 67, 111, 143] }
    var out: [Double] = []
    for i in 0..<n { out.append(34 + Double(i) * 109 / Double(n - 1)) }
    return out
}
private struct Pose { let angle: Double; let left: String; let right: String; let tall: CGFloat }
private let poses: [Pose] = [Pose(angle: 34, left: "a", right: "b", tall: 134), Pose(angle: 68, left: "c", right: "d", tall: 141), Pose(angle: 105, left: "e", right: "f", tall: 148), Pose(angle: 143, left: "g", right: "h", tall: 148)]
private func pose(_ angle: Double) -> Pose {
    var best: Pose = poses[0]
    for one in poses where abs(one.angle - angle) < abs(best.angle - angle) { best = one }
    return best
}
let frontPlace = CGPoint(x: 0, y: 149)
/// One to the right, one to the left, in the order of the list. Each keeps his own side whoever comes to the front, so that
/// the halaqa does not change places at every turn: one alone crosses over, and only where a side would be left the shorter.
func sidesOf(_ all: [Sitter], front: String?) -> [[Sitter]] {
    var right: [(at: Int, one: Sitter)] = [], left: [(at: Int, one: Sitter)] = []
    for (at, one) in all.enumerated() where one.id != front { if at % 2 == 0 { right.append((at, one)) } else { left.append((at, one)) } }
    let wanted: Int = (right.count + left.count + 1) / 2
    while right.count > wanted, let last = right.popLast() { left.append(last) }
    while right.count < wanted, let last = left.popLast() { right.append(last) }
    right.sort { $0.at < $1.at }; left.sort { $0.at < $1.at }
    return [right.map { $0.one }, left.map { $0.one }]
}
func settle(_ all: [Sitter], front: String?) -> [Settled] {
    let sides: [[Sitter]] = sidesOf(all, front: front)
    let crowd: Int = max(sides[0].count, sides[1].count)
    let size: CGFloat = crowd < 2 ? 1 : crowd <= 3 ? 0.88 : crowd == 4 ? 0.76 : 0.66
    var out: [Settled] = []
    for side in 0..<2 {
        let list: [Sitter] = sides[side], angles: [Double] = sideAngles(list.count)
        for (at, one) in list.enumerated() {
            let turn: Double = angles[at] * Double.pi / 180, sits: Pose = pose(angles[at])
            let reach: CGFloat = 236 * CGFloat(sin(turn))
            let x: CGFloat = side == 0 ? 6.5 + reach : 6.5 - reach
            let y: CGFloat = -1 - 148 * CGFloat(cos(turn))
            var tag: Settled.Tag = .under, clear: CGFloat = 0
            if list.count > 3 {
                // The two by the teacher over their heads, the two at the foot under their feet; a fifth between them beside him.
                if at < 2 { tag = .above; clear = at == 0 ? 92 : 190 }
                else if at < list.count - 2 { tag = .inward }
                else if at == list.count - 2 { clear = 188 }
            } else if list.count == 3 && at == 0 { clear = 104 }
            out.append(Settled(sitter: one, figure: side == 0 ? sits.right : sits.left, x: x, y: y, size: size, tall: sits.tall, front: false, tag: tag, clear: clear))
        }
    }
    if let front, let one = all.first(where: { $0.id == front }) {
        out.append(Settled(sitter: one, figure: "m", x: frontPlace.x, y: frontPlace.y, size: 0.92, tall: 155, front: true, tag: .under))
    }
    return out
}
/// Twelve and more are beads on the rug's rim, at even steps along the rim itself and not of the angle.
func rimPlaces(_ n: Int) -> [CGPoint] {
    guard n > 0 else { return [] }
    var walk: [(at: CGPoint, sum: CGFloat)] = []
    var sum: CGFloat = 0
    for half in 64...656 {
        let turn: Double = Double(half) / 2 * Double.pi / 180
        let here = CGPoint(x: 306 * CGFloat(sin(turn)), y: -186 * CGFloat(cos(turn)))
        if let last = walk.last?.at { sum += hypot(here.x - last.x, here.y - last.y) }
        walk.append((here, sum))
    }
    var out: [CGPoint] = []
    for i in 0..<n {
        let want: CGFloat = sum * (CGFloat(i) + 0.5) / CGFloat(n)
        out.append(walk.first { $0.sum >= want }?.at ?? frontPlace)
    }
    return out
}
/// The most who are drawn as figures round the one in front.
let mostSeated = 10

/* ——— The scene ——— */
/// The middle of the rug: whose turn it is, and what he recites; or what the day is.
struct Middle: Equatable { let title: String; var sub: String = "" }

struct HalaqaScene: View {
    @Environment(\.accessibilityReduceMotion) private var still
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let sitters: [Sitter]
    let front: String?
    let girls: Bool
    let width: CGFloat
    /// The draw's box stands a little higher over the teacher.
    var tall = false
    /// When it is nobody's turn an empty cushion waits in front.
    var vacant = true
    /// The one in front carries his own name: the student, on his own page.
    var named = false
    /// The dotted ring of the draw, where it is now.
    var lit: String? = nil
    var middle: Middle? = nil
    /// With beads the whole scene is one touch, which goes to the list.
    var jump: (() -> Void)? = nil
    var perform: ((J?) -> Void)? = nil
    @State private var speaking: CGPoint?
    @State private var crossed = false

    private var box: CGRect { tall ? CGRect(x: -326, y: -342, width: 652, height: 564) : CGRect(x: -326, y: -334, width: 652, height: 548) }
    /// Units of the drawing in one point.
    private var k: CGFloat { box.width / width }
    private func spot(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: (x - box.minX) / k, y: (y - box.minY) / k) }
    /// The names grow with the phone's letters, but only a little: there are figures between them.
    private var letters: CGFloat { 12.5 * between(unit / 100, 1, 1.12) }
    private var crowded: Bool { sitters.filter { $0.id != front }.count > mostSeated }
    private var heard: Set<String> { Set(sitters.filter { $0.standing == .heard }.map(\.id)) }

    var body: some View {
        ZStack {
            piece(girls ? "halaqa-rug-girls" : "halaqa-rug", 0, 0)
            // Nobody yet says whether they are boys or girls: the mushaf waits in the teacher's place.
            piece(sitters.isEmpty ? "mushaf-stand" : girls ? "halaqa-teacher-woman" : "halaqa-teacher", 0, sitters.isEmpty ? -118 : -141, sitters.isEmpty ? 1.5 : 1)
            words
            if crowded { rim } else { places }
            if let speaking { ForEach(0..<4, id: \.self) { n in drop(n, speaking) } }
        }
        .frame(width: width, height: box.height / k)
        // Another comes to the front: the one before goes back to his own place in a straight line.
        .animation(still ? nil : .easeInOut(duration: 0.36), value: front)
        .environment(\.layoutDirection, .leftToRight)
        .dynamicTypeSize(...DynamicTypeSize.xLarge)
        .accessibilityElement(children: .contain)
        .onChange(of: heard) { old, new in if !still, let id = new.subtracting(old).first { speak(id) } }
    }

    /// A drawing put with its own (0,0) on a place of the rug.
    private func piece(_ name: String, _ x: CGFloat, _ y: CGFloat, _ size: CGFloat = 1) -> some View {
        let b: CGRect = artBox(name), s: CGFloat = size / k, at: CGPoint = spot(x, y)
        return Art(name).frame(width: b.width * s, height: b.height * s).position(x: at.x + b.midX * s, y: at.y + b.midY * s)
    }

    @ViewBuilder private var places: some View {
        let list: [Settled] = settle(sitters, front: front)
        if vacant && !list.contains(where: \.front) && !sitters.isEmpty {
            Cushion(girls: girls, faint: false, size: 0.92 * 0.9 / k).position(spot(frontPlace.x, frontPlace.y - 16)).accessibilityHidden(true)
        }
        ForEach(Array(list.enumerated()), id: \.element.id) { order, one in
            SeatView(place: one, girls: girls, k: k, lit: lit == one.id, perform: perform)
                .position(spot(one.x, one.y)).zIndex(Double(one.y) + 400).accessibilitySortPriority(-Double(order))
        }
        ForEach(list) { one in
            if named || !one.front { tag(one).zIndex(1000) }
        }
    }
    /// Where a name lies, in the drawing's units: its middle from side to side, its upper edge, and its width.
    private struct Plate { let x: CGFloat; let top: CGFloat; let wide: CGFloat }
    /// A name is written in points and the rug is drawn in units: how wide it is among the figures changes with the rug.
    private func plate(_ one: Settled) -> Plate {
        let wide: CGFloat = NameTag.width(one.sitter.name, letters) * k, side: CGFloat = one.x < 0 ? -1 : 1, here: Bool = one.sitter.here
        var away: CGFloat = abs(one.x), top: CGFloat = one.front ? one.y + 6 : one.y
        switch one.tag {
        case .above:
            // With nobody on it yet, the name stands right over the cushion, and not where his head would be.
            top = here ? one.y - one.tall * one.size - 42 : one.y - 18 - 24 * one.size - 20 * k
        case .inward:
            away -= (here ? 58 : 70) * one.size + 5 * k + wide / 2
            top = here ? one.y - 60 : one.y - 16 - 10 * k
            return Plate(x: side * away, top: top, wide: wide)
        case .under: break
        }
        if one.clear > 0 { away = max(away, one.clear + wide / 2) }
        // Nor past the screen's edge, which is a little further out than the rug's.
        away = max(0, min(away, 342 - wide / 2))
        return Plate(x: one.front ? one.x : side * away, top: top, wide: wide)
    }
    private func tag(_ one: Settled) -> some View {
        let at: Plate = plate(one), owner: HorizontalEdge = one.x > 0 ? .trailing : .leading
        let act: (() -> Void)? = one.sitter.action == nil || perform == nil ? nil : { perform?(one.sitter.action) }
        return Color.clear.frame(width: 0, height: 0)
            .overlay(alignment: .top) { NameTag(name: one.sitter.name, size: letters, here: one.sitter.here, me: one.sitter.me && named, girls: girls, point: one.tag == .inward ? owner : nil).fixedSize().onTapGesture { act?() } }
            .position(spot(at.x, at.top)).accessibilityHidden(true)
    }

    /// How wide the words in the middle may stand between these heights: up to the names beside them, and no further.
    private func room(_ low: CGFloat, _ high: CGFloat) -> CGFloat {
        var free: CGFloat = width * 0.54
        if crowded { return free }
        for one in settle(sitters, front: front) where !one.front {
            let at: Plate = plate(one)
            if at.top + 20 * k <= low || at.top >= high { continue }
            free = min(free, 2 * ((abs(at.x) - at.wide / 2) / k - 7))
        }
        return max(60, free)
    }
    @ViewBuilder private var words: some View {
        if let middle {
            let ink: Color = girls ? Brand.navy : .white, soft: Color = girls ? Brand.navy : Brand.blue100
            // The first line of the letters themselves, under the space above them.
            let top: CGFloat = 120 * width / 336, from: CGFloat = box.minY + (top + 9) * k
            VStack(spacing: 0) {
                Text(middle.title).font(.plex(26, .bold)).foregroundStyle(ink).lineLimit(1).minimumScaleFactor(0.5).frame(width: room(from, from + 19 * k), height: 30)
                if !middle.sub.isEmpty { Text(middle.sub).font(.plex(13.5, .medium)).foregroundStyle(soft).lineLimit(1).minimumScaleFactor(0.7).frame(width: room(from + 21 * k, from + 38 * k), height: 17) }
            }
            .environment(\.layoutDirection, .rightToLeft)
            .frame(maxHeight: .infinity, alignment: .top).padding(.top, top)
            .accessibilityElement(children: .combine).accessibilitySortPriority(1)
        }
    }

    /* Twelve and more. */
    @ViewBuilder private var rim: some View {
        let others: [Sitter] = sitters.filter { $0.id != front }
        if let mine = settle(sitters, front: front).first(where: \.front) {
            SeatView(place: mine, girls: girls, k: k, lit: lit == mine.id, perform: perform).position(spot(0, 133)).accessibilityHidden(jump != nil)
        }
        if others.count <= 28 {
            let at: [CGPoint] = rimPlaces(others.count), size: CGFloat = others.count > 21 ? 22 : 28
            ForEach(Array(others.enumerated()), id: \.element.id) { n, one in
                RimBead(sitter: one, girls: girls, size: size, lit: lit == one.id).position(spot(at[n].x, at[n].y)).accessibilityHidden(jump != nil)
            }
        }
        if let jump {
            Color.clear.contentShape(Rectangle()).onTapGesture(perform: jump)
                .accessibilityElement().accessibilityAddTraits(.isButton).accessibilityLabel("الحلقة: " + counts).accessibilityHint("تنزل إلى الأسماء").accessibilityAction { jump() }
        }
    }
    private var counts: String {
        let came: Int = sitters.filter(\.here).count, done: Int = heard.count
        return (girls ? "حضرت " : "حضر ") + (came == 0 ? "صفر" : ar(came)) + " من " + ar(sitters.count) + (done > 0 ? "، وسُمّع " + ar(done) : "")
    }

    /* When one has been heard, four drops of green go from his place to the teacher, and then his tick grows. */
    private func speak(_ id: String) {
        guard !crowded, let one = settle(sitters, front: front).first(where: { $0.id == id }) else { return }
        crossed = false
        speaking = CGPoint(x: one.x, y: one.y - one.tall * one.size * 0.55)
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 40_000_000)
            crossed = true
            try? await Task.sleep(nanoseconds: 1_150_000_000)
            speaking = nil
        }
    }
    private func drop(_ n: Int, _ from: CGPoint) -> some View {
        let start: CGPoint = spot(from.x, from.y), end: CGPoint = spot(0, -200)
        return Circle().fill(Brand.green200).frame(width: 11 - CGFloat(n) * 1.6, height: 11 - CGFloat(n) * 1.6)
            .position(crossed ? end : start).animation(.easeInOut(duration: 0.72).delay(Double(n) * 0.12), value: crossed)
            .zIndex(1001).allowsHitTesting(false).accessibilityHidden(true)
    }
}

/// One place: its student, or his cushion; the dotted ring of whose turn it is; and the tick once he has been heard.
private struct SeatView: View {
    @Environment(\.accessibilityReduceMotion) private var still
    let place: Settled; let girls: Bool; let k: CGFloat; let lit: Bool
    let perform: ((J?) -> Void)?
    private var name: String { (girls ? "mate-girl-" : "mate-") + place.figure }
    private var s: CGFloat { place.size / k }
    var body: some View {
        if let perform, let action = place.sitter.action {
            Button { perform(action) } label: { face }.buttonStyle(Press()).accessibilityLabel(place.sitter.said)
        } else {
            face.accessibilityElement().accessibilityLabel(place.sitter.said)
        }
    }
    /// The frame is centred on the place itself, so that the figure stands in its upper half.
    private var face: some View {
        ZStack {
            if place.front || lit { DottedRing(rx: 80 * (place.front ? 1 : place.size) / k, ry: 24 * (place.front ? 1 : place.size) / k, line: 3 / k).offset(y: -2 / k).transition(.opacity) }
            if place.sitter.here { figure.transition(sits) }
            else { Cushion(girls: girls, faint: place.sitter.standing != .waiting, size: 0.9 * s).offset(y: -16 / k).transition(.opacity) }
            // On the outer side: there his back is, and neither his face nor his book is covered.
            Tick(on: place.sitter.standing == .heard).offset(x: (place.front ? 36 : place.x < 0 ? -34 : 34) * s, y: -place.tall * s + 16 / k)
        }
        .frame(width: max(44, 120 * s), height: max(60, 300 * s))
        .contentShape(Rectangle().size(width: max(44, 120 * s), height: max(60, 300 * s) * 0.6))
        .animation(still ? nil : .spring(response: 0.4, dampingFraction: 0.8), value: place.sitter.here)
    }
    private var figure: some View {
        let b: CGRect = artBox(name)
        return Art(name).frame(width: b.width * s, height: b.height * s).offset(x: b.midX * s, y: b.midY * s)
    }
    private var sits: AnyTransition { AnyTransition.opacity.combined(with: .offset(y: 10 / k)).combined(with: .scale(scale: 0.96)) }
}
private struct DottedRing: View {
    let rx: CGFloat; let ry: CGFloat; let line: CGFloat
    var strength: Double = 1
    var body: some View {
        Ellipse().stroke(Color.white.opacity(strength), style: StrokeStyle(lineWidth: line, lineCap: .round, dash: [line * 0.33, line * 2.5])).frame(width: rx * 2, height: ry * 2).allowsHitTesting(false).accessibilityHidden(true)
    }
}
/// Nobody is on it yet; `faint` when he will not come: then the ring alone says it was his.
private struct Cushion: View {
    let girls: Bool; let faint: Bool
    /// Points in one unit of the drawing.
    let size: CGFloat
    var body: some View {
        ZStack {
            DottedRing(rx: 70 * size, ry: 25 * size, line: 2.6 * size, strength: faint ? 0.45 : 0.95)
            if !faint {
                Ellipse().fill(girls ? Brand.blueStrong : Brand.greenLeaf).frame(width: 104 * size, height: 34 * size).offset(y: 4 * size)
                Ellipse().fill(girls ? Color(hex: 0x1865BC) : Color(hex: 0xADD480)).frame(width: 104 * size, height: 34 * size)
            }
        }
    }
}
private struct Tick: View {
    @Environment(\.accessibilityReduceMotion) private var still
    let on: Bool
    var body: some View {
        TickDisc(size: 17.6).padding(2.2).background(Color.white, in: Circle())
            .scaleEffect(on ? 1 : 0.01).opacity(on ? 1 : 0).animation(still ? nil : .easeOut(duration: 0.24).delay(1.1), value: on).allowsHitTesting(false).accessibilityHidden(true)
    }
}
private struct NameTag: View {
    let name: String; let size: CGFloat; let here: Bool; let me: Bool; let girls: Bool
    /// The side of its owner, where it stands beside him: it has a small point towards him then, so that it is nobody else's.
    let point: HorizontalEdge?
    /// A long name keeps its first word here; the whole of it is in the list, and is what is heard.
    static func short(_ name: String) -> String {
        if lineWidth(name, 12.5, .semibold) <= 70 { return name }
        guard let first = name.split(separator: " ").first, first.count < name.count else { return name }
        return String(first) + "…"
    }
    static func width(_ name: String, _ size: CGFloat) -> CGFloat { lineWidth(short(name), size, .semibold) + 18 }
    var body: some View {
        let ink: Color = here || me || girls ? Brand.navy : .white
        let ground: Color = me ? Brand.green : here ? .white : Color.white.opacity(girls ? 0.45 : 0.2)
        Text(Self.short(name)).font(.custom("IBMPlexSansArabic-SemiBold", fixedSize: size)).lineLimit(1).foregroundStyle(ink).frame(height: 20).padding(.horizontal, 9)
            .background {
                ZStack {
                    RoundedRectangle(cornerRadius: 10, style: .continuous).fill(ground)
                    if let point { Pointer(side: point).fill(ground) }
                }
            }
            .shadow(color: Brand.night.opacity(here || me ? 0.25 : 0), radius: 1.5, y: 1)
    }
}
private struct Pointer: Shape {
    let side: HorizontalEdge
    func path(in rect: CGRect) -> Path {
        let edge: CGFloat = side == .trailing ? rect.maxX : rect.minX, out: CGFloat = side == .trailing ? 5 : -5
        var path = Path()
        path.move(to: CGPoint(x: edge, y: rect.midY - 5))
        path.addLine(to: CGPoint(x: edge + out, y: rect.midY))
        path.addLine(to: CGPoint(x: edge, y: rect.midY + 5))
        path.closeSubpath()
        return path
    }
}
private struct RimBead: View {
    let sitter: Sitter; let girls: Bool; let size: CGFloat; let lit: Bool
    var body: some View {
        let edge: Color = sitter.here ? (girls ? Brand.blue : Brand.blueStrong) : Brand.blue300
        let fill: Color = sitter.standing == .heard ? Brand.green : sitter.here ? .white : Brand.blue
        ZStack {
            Circle().fill(fill)
            Circle().strokeBorder(edge, style: StrokeStyle(lineWidth: 1.6, dash: sitter.here ? [] : [4, 3]))
            if sitter.standing == .heard { TickLine().stroke(Brand.navy, style: StrokeStyle(lineWidth: 2.4, lineCap: .round, lineJoin: .round)).frame(width: size * 0.36, height: size * 0.26) }
            else { Text(sitter.letter).font(.custom("IBMPlexSansArabic-Bold", fixedSize: size / 2)).foregroundStyle(sitter.here ? Brand.blue : .white) }
        }
        .frame(width: size, height: size).background { if lit { Circle().fill(Color.white.opacity(0.4)).padding(-6) } }
        .opacity(sitter.standing == .absent || sitter.standing == .excused ? 0.75 : 1)
        .accessibilityElement().accessibilityLabel(sitter.said)
    }
}

/// The student's halaqa on the white sheet: a soft light behind the teacher, so that a white head-dress is seen.
struct MatesScene: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let b: J
    var body: some View {
        let all: [Sitter] = matesOf(b.a("items"))
        let me: Sitter? = all.first(where: \.me)
        let star: String? = b.a("items").first { $0.b("me") }?.s("star")
        VStack(spacing: 6) {
            HalaqaScene(sitters: all, front: me?.id, girls: session.girl || mostlyGirls(all), width: min(290, UIScreen.main.bounds.width - 56), vacant: false, named: true)
                .background(alignment: .top) { light.offset(y: -34) }
            if all.count > mostSeated + 1 { Text(all.filter { !$0.me }.map(\.name).joined(separator: "، ")).font(.plex(14)).foregroundStyle(p.muted).multilineTextAlignment(.center) }
            if let star { Text((session.girl ? "نجمكِ" : "نجمك") + " هذا الأسبوع: " + star).font(.plex(15, .semibold)).foregroundStyle(p.accent).multilineTextAlignment(.center) }
        }.frame(maxWidth: .infinity).padding(.top, 6)
    }
    private var light: some View {
        EllipticalGradient(stops: [.init(color: p.accentSoft, location: 0), .init(color: p.accentSoft, location: 0.3), .init(color: p.accentSoft.opacity(0), location: 1)], center: .center, startRadiusFraction: 0, endRadiusFraction: 0.5)
            .frame(width: 300, height: 230).allowsHitTesting(false).accessibilityHidden(true)
    }
}
