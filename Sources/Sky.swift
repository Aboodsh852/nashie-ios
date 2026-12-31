import SwiftUI

// «سماءٌ وصفحة»: the frame of the four homes. The sky is one field of the logo's blue with one drawing, one sentence and one
// button; the sheet rises over it along a single wide hill, and the button sits on the seam, half on each.

/* ——— Colours and measures ——— */
extension Brand {
    /// The logo's blue with a little white: where the day's sky ends.
    static let skyEnd = Color(hex: 0x2569B3)
}
extension Palette {
    /// The page of a home, and the slim bar over it.
    var sheet: Color { dark ? Brand.nightPaper : .white }
    /// Hairlines, and the thread of the week.
    var thread: Color { dark ? Brand.nightLine : Color(hex: 0xE8EEF6) }
    /// The first of the two tiles; the other is `greenSoft`.
    var tile: Color { dark ? Brand.nightTint : Brand.blue100 }
    /// What lies on the sheet and can be picked up.
    var lifted: Color { dark ? Brand.nightTint : .white }
    var skyStops: [Gradient.Stop] {
        if dark { return [.init(color: Brand.night, location: 0), .init(color: Brand.blueDeep, location: 0.56), .init(color: Brand.blueStrong, location: 1)] }
        return [.init(color: Brand.blueStrong, location: 0), .init(color: Brand.blue, location: 0.52), .init(color: Brand.skyEnd, location: 1)]
    }
    var skyTop: Color { dark ? Brand.night : Brand.blueStrong }
    var skyFoot: Color { dark ? Brand.blueStrong : Brand.skyEnd }
}

/// How wide a line will stand, known before it is laid.
func lineWidth(_ text: String, _ size: CGFloat, _ weight: Font.Weight) -> CGFloat {
    let name: String
    switch weight { case .bold: name = "IBMPlexSansArabic-Bold"; case .semibold: name = "IBMPlexSansArabic-SemiBold"; case .medium: name = "IBMPlexSansArabic-Medium"; default: name = "IBMPlexSansArabic-Regular" }
    let font: UIFont = UIFont(name: name, size: size) ?? UIFont.systemFont(ofSize: size)
    let measured: CGSize = (text as NSString).size(withAttributes: [NSAttributedString.Key.font: font])
    return ceil(measured.width)
}
func between(_ value: CGFloat, _ low: CGFloat, _ high: CGFloat) -> CGFloat { min(high, max(low, value)) }

/// Words with the size of their letters and the height of their line. The face's own line is half as high again as its
/// letters; what is wanted more or less than that is given above and below.
struct Said: View {
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let text: String
    let size: CGFloat
    let line: CGFloat
    let weight: Font.Weight
    init(_ text: String, _ size: CGFloat, _ line: CGFloat, _ weight: Font.Weight = .regular) { self.text = text; self.size = size; self.line = line; self.weight = weight }
    var body: some View {
        let spare: CGFloat = (line - size * 1.5) * unit / 100
        // Inside a frame that has a least height the system squeezes words into that very height, and cuts their last line:
        // they take the height they need, whatever they are offered.
        Text(text).font(.plex(size, weight)).lineSpacing(max(0, spare)).fixedSize(horizontal: false, vertical: true).padding(.vertical, spare / 2)
    }
}

/// The room a sky has, and how it is divided.
struct SkyRoom {
    /// The height of the clock's own strip; nothing when the strip of «بلا اتصال» stands there.
    var top: CGFloat = 47
    var width: CGFloat = 390
    var height: CGFloat = 844
    /// Brings a part of the page before the eye.
    var jump: (String) -> Void = { _ in }
    /// The depth of a low sky's hill; the homes have their own.
    var hill: CGFloat? = nil
    /// On a wide screen what is in the sky keeps to a box in its middle.
    var box: CGFloat { min(width, 520) }
    var small: Bool { width < 380 || height < 700 }
    var twoColumns: Bool { width >= 840 }
    var fall: CGFloat { hill ?? (width > 480 ? 56 : 42) }
}
/// What makes a sky low: the shape of its foot, how much of the home's sky is seen in it, and the way back.
struct LowCut {
    var fall: CGFloat = 36
    /// Only the upper part of the home's sky: squeezed whole into so little, its foot would grow pale under white words.
    var part: CGFloat = 0.7
    /// Where something stands on the hill, the button sits under its feet and not over them.
    var drop: CGFloat = 0
    var back: (() -> Void)? = nil
    /// Its scene is a land, and does not fade as words do.
    var whole = false
}

/* ——— What stands behind a figure ——— */
/// A drawing is put by its distance from the left edge and from the foot of the sky, whichever way the words run.
struct FromFoot: ViewModifier {
    let left: CGFloat; let foot: CGFloat
    func body(content: Content) -> some View {
        content.padding(.leading, left).padding(.bottom, foot)
            // Never wider than the sky itself. Without the least width the rings, which run past its edges, made this frame as
            // wide as they are; whatever stood beside them was then counted from their edge, and not from the sky's.
            .frame(minWidth: 0, maxWidth: .infinity, minHeight: 0, maxHeight: .infinity, alignment: .bottomLeading)
            .environment(\.layoutDirection, .leftToRight)
    }
}
/// The light behind a figure: it fades to nothing, for a disc with an edge reads as a moon.
struct Glow: View {
    let radius: CGFloat; let strength: Double
    var body: some View {
        let stops: [Gradient.Stop] = [.init(color: Brand.blue200.opacity(strength), location: 0), .init(color: Brand.blue300.opacity(strength * 0.42), location: 0.46), .init(color: Brand.blue300.opacity(0), location: 1)]
        RadialGradient(stops: stops, center: .center, startRadius: 0, endRadius: radius)
            .frame(width: radius * 2, height: radius * 2).allowsHitTesting(false).accessibilityHidden(true)
    }
}
/// Four quiet rings that spread from a rug.
struct Rings: View {
    static let width: CGFloat = 732
    static let height: CGFloat = 220
    private let reach: [CGFloat] = [128, 196, 276, 366]
    private let shade: [Double] = [0.055, 0.04, 0.035, 0.03]
    var body: some View {
        ZStack { ForEach(0..<4, id: \.self) { n in Ellipse().fill(Color.white.opacity(shade[n])).frame(width: reach[n] * 2, height: reach[n] * 0.6) } }
            .frame(width: Self.width, height: Self.height).allowsHitTesting(false).accessibilityHidden(true)
    }
}
/// The green rug under one or two figures.
struct GreenRug: View {
    let width: CGFloat
    /// One figure alone leaves its shadow on it.
    var shaded = true
    var body: some View {
        Canvas { g, size in
            let k: CGFloat = size.width / 320
            func oval(_ y: CGFloat, _ rx: CGFloat, _ ry: CGFloat) -> Path { Path(ellipseIn: CGRect(x: (160 - rx) * k, y: (y - ry) * k, width: rx * 2 * k, height: ry * 2 * k)) }
            g.fill(oval(39, 160, 31.5), with: .color(Brand.green))
            g.fill(oval(31.5, 160, 31.5), with: .color(Brand.green200))
            g.stroke(oval(31.5, 143, 26), with: .color(Brand.green), lineWidth: 2.4 * k)
            if shaded { g.fill(oval(37, 99, 17), with: .color(Brand.blueDeep.opacity(0.2))) }
        }
        .frame(width: width, height: width * 71 / 320).allowsHitTesting(false).accessibilityHidden(true)
    }
}

/* ——— How it enters: once for each tab in a run of the app ——— */
@MainActor enum Entrance { static var seen = Set<String>() }
struct EnteredKey: EnvironmentKey { static let defaultValue = true }
extension EnvironmentValues { var entered: Bool { get { self[EnteredKey.self] } set { self[EnteredKey.self] = newValue } } }
enum Coming { case words, scene, light, page }
private struct Comes: ViewModifier {
    @Environment(\.entered) private var here
    let part: Coming
    private var rise: CGFloat { switch part { case .words: return 8; case .scene: return 16; case .light: return 0; case .page: return 24 } }
    private var faint: Double { switch part { case .words, .scene: return 0; case .light: return 0.7; case .page: return 1 } }
    private var curve: Animation {
        switch part {
        case .words: return .timingCurve(0.2, 0, 0, 1, duration: 0.26)
        case .scene, .light: return .timingCurve(0.2, 0.8, 0.2, 1, duration: 0.42).delay(0.06)
        case .page: return .spring(response: 0.5, dampingFraction: 0.86).delay(0.12)
        }
    }
    func body(content: Content) -> some View { content.opacity(here ? 1 : faint).offset(y: here ? 0 : rise).animation(curve, value: here) }
}
extension View { func comes(_ part: Coming) -> some View { modifier(Comes(part: part)) } }

/* ——— The clock and the battery ——— */
/// They stand light over the sky by day too. The system asks the window in front how they should look: this one is in front of
/// nothing but them, lets every touch through, and is there only while a sky is.
private final class ClearWindow: UIWindow { override func hitTest(_ point: CGPoint, with event: UIEvent?) -> UIView? { nil } }
private final class LightClock: UIViewController { override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent } }
@MainActor enum StatusLight {
    private static var window: UIWindow?
    /// The skies that ask for it: one may open over another.
    private static var skies = Set<String>()
    static func set(_ id: String, _ on: Bool) {
        #if DEBUG
        if Tour.use { return }
        #endif
        if on { skies.insert(id) } else { skies.remove(id) }
        if skies.isEmpty { window?.isHidden = true; window = nil; return }
        // One whose scene the system has let go is of no use to the scene that came after it.
        if let own = window, let scene = own.windowScene, scene.activationState != .unattached { return }
        let scenes: [UIWindowScene] = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        guard let scene = scenes.first(where: { $0.activationState == .foregroundActive }) ?? scenes.first else { return }
        let front = ClearWindow(windowScene: scene), clock = LightClock()
        clock.view.backgroundColor = .clear
        clock.view.isUserInteractionEnabled = false
        clock.view.accessibilityElementsHidden = true
        front.rootViewController = clock
        front.windowLevel = .statusBar
        front.backgroundColor = .clear
        front.isUserInteractionEnabled = false
        front.accessibilityElementsHidden = true
        front.isHidden = false
        window = front
    }
}
/// What the parts of the app outside a screen must know of it.
@MainActor @Observable final class Stage {
    static let shared = Stage()
    /// The homes in front, each by a name of its own: where one takes the place of another, the new one comes before the old
    /// one is gone, and a single word for both would end by saying that there is none.
    private var homes = Set<UUID>()
    /// The dock then fades into the sheet, and not into the pale paper.
    var sheet: Bool { !homes.isEmpty }
    func stand(_ id: UUID, _ on: Bool) { if on { homes.insert(id) } else { homes.remove(id) } }
    /// Pages opened over the whole screen: what stands behind them is not read meanwhile.
    var covers = 0
}
struct Covering: ViewModifier {
    func body(content: Content) -> some View { content.onAppear { Stage.shared.covers += 1 }.onDisappear { Stage.shared.covers = max(0, Stage.shared.covers - 1) } }
}

/* ——— The one button ——— */
struct Go {
    let label: String
    /// The system's name of its picture.
    let icon: String
    /// The word it keeps when it has gone up into the bar.
    let short: String
    var hint: String? = nil
    let run: () -> Void
}
private struct Pressed: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(configuration.isPressed ? .easeOut(duration: 0.09) : .spring(response: 0.3, dampingFraction: 0.6), value: configuration.isPressed)
    }
}
struct GoButton: View {
    @Environment(\.palette) private var p
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let go: Go
    /// On a low sky it is a little lower too.
    var low = false
    @State private var last = Date.distantPast
    /// Two quick touches are one: what it does changes under the finger, and the second would undo the first.
    private func touch() {
        let now = Date()
        guard now.timeIntervalSince(last) > 0.5 else { return }
        last = now
        UIImpactFeedbackGenerator(style: .light).impactOccurred(); go.run()
    }
    var body: some View {
        let large = unit >= 120
        Button(action: touch) {
            HStack(spacing: 10) {
                Image(systemName: go.icon).font(.system(size: large ? 22 : 19, weight: .semibold)).accessibilityHidden(true)
                Text(go.label).font(.plex(18, .bold)).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
            }
            .foregroundStyle(Brand.navy).padding(.horizontal, 30).padding(.vertical, 6).frame(minWidth: low ? 230 : 264, minHeight: large ? 68 : low ? 56 : 60)
            .background { face(large ? 34 : low ? 28 : 30) }
            .contentShape(Rectangle())
        }
        .buttonStyle(Pressed()).accessibilityHint(go.hint ?? "").padding(.horizontal, 16).dynamicTypeSize(...DynamicTypeSize.accessibility2)
    }
    private func face(_ round: CGFloat) -> some View {
        RoundedRectangle(cornerRadius: round, style: .continuous).fill(Brand.green)
            .shadow(color: Brand.navy.opacity(0.14), radius: 2, y: 2)
            .shadow(color: Brand.greenDeep.opacity(p.dark ? 0 : 0.28), radius: 11, y: 10)
    }
}
/// The quiet line under the button: something else to do, or, with nothing to touch, something to know.
struct QuietLine: View {
    @Environment(\.palette) private var p
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let label: String
    var ticked = false
    var act: (() -> Void)? = nil
    var body: some View {
        if let act { Button(action: act) { words(p.accent) }.buttonStyle(Press()) } else { words(p.head) }
    }
    private func words(_ ink: Color) -> some View {
        HStack(spacing: 7) {
            if ticked { TickDisc(size: 20) }
            Text(label).font(.plex(15, .semibold)).foregroundStyle(ink).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
        }
        // With large letters the button above is higher, and the line keeps clear of it.
        .padding(.horizontal, 24).frame(minHeight: 44).padding(.top, unit >= 120 ? 8 : 0).contentShape(Rectangle())
    }
}
/// Navy on the logo's green, as every tick of these screens.
struct TickDisc: View {
    let size: CGFloat
    var body: some View {
        Circle().fill(Brand.green).frame(width: size, height: size)
            .overlay { TickLine().stroke(Brand.navy, style: StrokeStyle(lineWidth: size * 0.125, lineCap: .round, lineJoin: .round)).frame(width: size * 0.5, height: size * 0.36) }
            .environment(\.layoutDirection, .leftToRight).accessibilityHidden(true)
    }
}
struct TickLine: Shape {
    func path(in rect: CGRect) -> Path {
        var path = Path()
        path.move(to: CGPoint(x: rect.minX, y: rect.minY + rect.height * 0.55))
        path.addLine(to: CGPoint(x: rect.minX + rect.width * 0.36, y: rect.maxY))
        path.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
        return path
    }
}

/* ——— The first row of a sky ——— */
struct AccountPill: View {
    let open: () -> Void
    var body: some View {
        Button(action: open) {
            HStack(spacing: 8) {
                NashieMark(size: 23).frame(width: 36, height: 36).background(Color.white, in: Circle())
                Image(systemName: "person").font(.system(size: 18, weight: .medium)).foregroundStyle(.white)
            }.padding(.leading, 4).padding(.trailing, 13).frame(height: 44).background(Color.white.opacity(0.15), in: Capsule()).contentShape(Capsule())
        }.buttonStyle(Press()).accessibilityLabel("الحساب").accessibilityIdentifier("account").accessibilitySortPriority(1)
    }
}
/// The greeting and, under it, the name or the names; the account at the other end.
struct SkyTop<Names: View>: View {
    @EnvironmentObject private var session: Session
    let greeting: String; let top: CGFloat
    /// The greeting and the name heard as one sentence, where there is nothing in them to touch.
    var spoken: String? = nil
    /// Something is shown that was kept from before.
    var kept = true
    let account: () -> Void
    @ViewBuilder let names: () -> Names
    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 0) {
                if !session.online && kept { OfflineLine(ink: Brand.blue100) }
                else if !greeting.isEmpty { Said(greeting, 15, 24, .medium).foregroundStyle(Brand.blue100).accessibilityAddTraits(.isHeader).accessibilitySortPriority(3) }
                names()
            }.frame(maxWidth: .infinity, alignment: .leading).modifier(HeardAsOne(said: session.online || !kept ? spoken : nil))
            AccountPill(open: account)
        }.padding(.leading, 24).padding(.trailing, 18).padding(.top, top + 7)
    }
}
private struct HeardAsOne: ViewModifier {
    let said: String?
    func body(content: Content) -> some View {
        if let said { content.accessibilityElement(children: .ignore).accessibilityLabel(said).accessibilityAddTraits(.isHeader).accessibilitySortPriority(3) } else { content }
    }
}
/// A name as large as its room lets it be, and then on two lines: never cut.
struct NameLine: View {
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let name: String; let room: CGFloat
    var body: some View {
        let sizes: [CGFloat] = [32, 28, 24]
        let size: CGFloat = sizes.first { lineWidth(name, $0 * unit / 100, .bold) <= room } ?? 24
        Said(name, size, max(44, size * 1.4), .bold).foregroundStyle(.white)
    }
}
/// The one that is open, large; the others beside it, a touch away. Where they do not fit they slide, and fade at the edge.
struct NameSwitch: View {
    struct Choice: Identifiable { let id: String; let name: String; var status = "" }
    @Environment(\.accessibilityReduceMotion) private var still
    let choices: [Choice]; let chosen: String; let pick: (String) -> Void
    private var ordered: [Choice] { choices.filter { $0.id == chosen } + choices.filter { $0.id != chosen } }
    var body: some View {
        ViewThatFits(in: .horizontal) {
            row
            ScrollView(.horizontal, showsIndicators: false) { row.padding(.trailing, 28) }
                .mask { fade }
        }.animation(still ? nil : .easeInOut(duration: 0.26), value: chosen)
    }
    /// The names run from the right, so the far edge is the left one.
    private var fade: some View {
        HStack(spacing: 0) { LinearGradient(colors: [.clear, .black], startPoint: .leading, endPoint: .trailing).frame(width: 28); Color.black }.environment(\.layoutDirection, .leftToRight)
    }
    private var row: some View { HStack(spacing: 18) { ForEach(ordered) { one in if one.id == chosen { large(one) } else { small(one) } } }.frame(minHeight: 46) }
    private func large(_ one: Choice) -> some View {
        Said(one.name, 30, 46, .bold).foregroundStyle(.white).fixedSize().accessibilityAddTraits([.isHeader, .isSelected]).accessibilitySortPriority(3)
    }
    private func small(_ one: Choice) -> some View {
        Button { UISelectionFeedbackGenerator().selectionChanged(); pick(one.id) } label: {
            VStack(alignment: .leading, spacing: 0) {
                Said(one.name, 18, 22, .semibold)
                if !one.status.isEmpty { Said(one.status, 13, 18) }
            }.foregroundStyle(Brand.blue100).fixedSize().frame(minWidth: 44, minHeight: 44, alignment: .leading).contentShape(Rectangle())
        }.buttonStyle(Press()).accessibilityLabel(one.status.isEmpty ? one.name : one.name + "، " + one.status)
    }
}

/// With no network, said where one reads: what is seen is what was kept.
struct OfflineLine: View {
    let ink: Color
    var body: some View {
        HStack(spacing: 7) {
            Image(systemName: "icloud.slash").font(.system(size: 15, weight: .medium)).accessibilityHidden(true)
            Said("بلا اتصال، وهذا آخر ما حُفظ", 15, 24, .medium)
        }.foregroundStyle(ink).accessibilityElement(children: .combine).accessibilityIdentifier("offline")
    }
}

/* ——— The page over the sky ——— */
/// What stands on a hill is given this much room over its crest, and under it.
let standHigh: CGFloat = 130
let standDeep: CGFloat = 90
/// How far the sheet has been drawn over the sky, and how low the sky's crest is. Only what moves with it reads it, so that
/// nothing else is drawn again.
@Observable final class Slide {
    var s: CGFloat = 0
    var crest: CGFloat = 0
    /// Half the height of the button on the seam; nothing where there is none.
    var half: CGFloat = 0
    static let bar: CGFloat = 57
    /// The bar comes at once and whole, and not before the sheet's shoulder, the low end of its hill, reaches it: by then the
    /// button on the seam has risen to the very row in which the bar has its own. Where the strip of the clock is narrow the
    /// button would run into it first, and the bar comes then.
    func up(_ top: CGFloat, _ fall: CGFloat) -> Bool {
        let shoulder: CGFloat = crest + fall - top - Slide.bar, clock: CGFloat = crest - half - top + (top >= 44 ? 15 : 0)
        return crest > 0 && s >= min(shoulder, clock)
    }
}

/// The page's upper edge: one wide hill, and the page under it.
struct Hill: Shape {
    let fall: CGFloat
    func path(in rect: CGRect) -> Path {
        let w = rect.width, x = rect.minX, y = rect.minY
        var path = Path()
        path.move(to: CGPoint(x: x, y: y + fall))
        path.addCurve(to: CGPoint(x: x + w * 0.5, y: y), control1: CGPoint(x: x + w * 0.1641, y: y + fall * 0.3571), control2: CGPoint(x: x + w * 0.3282, y: y))
        path.addCurve(to: CGPoint(x: x + w, y: y + fall), control1: CGPoint(x: x + w * 0.6718, y: y), control2: CGPoint(x: x + w * 0.8359, y: y + fall * 0.3571))
        path.addLine(to: CGPoint(x: x + w, y: rect.maxY))
        path.addLine(to: CGPoint(x: x, y: rect.maxY))
        path.closeSubpath()
        return path
    }
}
/// The hill with its shadow on the sky, drawn once, and the sheet's colour as far down as one can pull.
struct SheetGround: View {
    @Environment(\.palette) private var p
    let fall: CGFloat
    private let over: CGFloat = 50
    var body: some View {
        VStack(spacing: 0) {
            Canvas { g, size in
                var c = g
                c.addFilter(.shadow(color: Brand.night.opacity(0.3), radius: 13, x: 0, y: -6))
                var hill = Hill(fall: fall).path(in: CGRect(x: 0, y: over, width: size.width, height: size.height))
                // It runs on past both edges, so that its shadow does not thin out at the corners.
                hill.addRect(CGRect(x: -60, y: over + fall, width: 60, height: size.height))
                hill.addRect(CGRect(x: size.width, y: over + fall, width: 60, height: size.height))
                c.fill(hill, with: .color(p.sheet))
            }.frame(height: over + fall + 20)
            p.sheet.padding(.top, -1)
        }.padding(.top, -over).padding(.bottom, -1400).allowsHitTesting(false).accessibilityHidden(true)
    }
}
struct SkyGround: View {
    @Environment(\.palette) private var p
    /// How much of it is seen, from the top.
    var part: CGFloat = 1
    var body: some View {
        VStack(spacing: 0) {
            LinearGradient(stops: p.skyStops, startPoint: UnitPoint(x: 0.46, y: 0), endPoint: UnitPoint(x: 0.54, y: 1 / part))
            if part == 1 { p.skyFoot.frame(height: 40) }
        }.environment(\.layoutDirection, .leftToRight).allowsHitTesting(false).accessibilityHidden(true)
    }
}
/// The sky moves at half the finger's speed, and what is in it fades.
private struct SkyMoves: ViewModifier {
    let slide: Slide; let still: Bool; let top: CGFloat; let cut: LowCut?
    /// What the page has risen over is not touched through it.
    private var open: Bool { cut == nil || cut?.whole == true ? slide.crest - slide.s > top + 51 : slide.s < 60 }
    private var fade: CGFloat { cut == nil ? 260 : 70 }
    func body(content: Content) -> some View {
        content.opacity(still || cut?.whole == true ? 1 : Double(between(1 - slide.s / fade, 0.02, 1))).allowsHitTesting(slide.crest == 0 || open)
            .background(alignment: .top) { SkyGround(part: cut?.part ?? 1).padding(.bottom, -90) }
            .offset(y: still ? 0 : slide.s / 2)
    }
}
private struct SeamButton: View {
    @Environment(\.entered) private var here
    let go: Go; let slide: Slide; let top: CGFloat; let fall: CGFloat; let still: Bool; let cut: LowCut?
    var body: some View {
        let up: Bool = slide.up(top, fall), drop: CGFloat = cut?.drop ?? 0
        GoButton(go: go, low: cut != nil).accessibilityIdentifier("primary").scaleEffect(here ? 1 : 0.94).accessibilitySortPriority(2)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { slide.half = $0 / 2 - drop }
            .opacity(up ? 0 : 1).animation(still ? nil : .easeOut(duration: 0.12), value: up)
            .allowsHitTesting(!up).accessibilityHidden(up)
    }
}
/// Before its time it is not there at all: neither seen, nor touched, nor read.
private struct SlimBar: View {
    @Environment(\.palette) private var p
    let id: String; let slide: Slide; let top: CGFloat; let fall: CGFloat; let still: Bool; let title: String; let go: Go?; let backed: Bool
    @State private var last = Date.distantPast
    var body: some View {
        let up: Bool = slide.up(top, fall), light: Bool = !up && top > 0
        ZStack(alignment: .top) {
            Color.clear.frame(height: 0)
            if up { bar.transition(.opacity) }
        }
        .animation(still ? nil : .easeOut(duration: 0.12), value: up)
        .onAppear { StatusLight.set(id, light) }
        .onDisappear { StatusLight.set(id, false) }
        .onChange(of: light) { _, now in StatusLight.set(id, now) }
    }
    private var bar: some View {
        HStack(spacing: 12) {
            Text(title).font(.plex(18, .bold)).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.7).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            if let go { button(go) }
        }
        .padding(.leading, backed ? 74 : 24).padding(.trailing, 14).frame(height: 44).padding(.top, 5).padding(.bottom, 8)
        .dynamicTypeSize(...DynamicTypeSize.xxLarge)
        .background(p.sheet, ignoresSafeAreaEdges: .top)
        .overlay(alignment: .bottom) { Rectangle().fill(p.thread).frame(height: 1) }
    }
    private func touch(_ go: Go) {
        let now = Date()
        guard now.timeIntervalSince(last) > 0.5 else { return }
        last = now
        UIImpactFeedbackGenerator(style: .light).impactOccurred(); go.run()
    }
    private func button(_ go: Go) -> some View {
        Button { touch(go) } label: {
            HStack(spacing: 7) { Image(systemName: go.icon).font(.system(size: 16, weight: .semibold)).accessibilityHidden(true); Text(go.short).font(.plex(15, .bold)).lineLimit(1) }
                .foregroundStyle(Brand.navy).padding(.horizontal, 18).frame(height: 44).background(Brand.green, in: Capsule()).contentShape(Capsule())
        }.buttonStyle(Press()).fixedSize().accessibilityLabel(go.label).accessibilityIdentifier("primary-bar")
    }
}

/// The way back stays where it is: on the sky a light disc, on the page a soft one.
private struct BackDisc: View {
    @Environment(\.palette) private var p
    let slide: Slide; let top: CGFloat; let fall: CGFloat; let back: () -> Void
    var body: some View {
        let up: Bool = slide.up(top, fall)
        BackFace(on: !up, act: back).padding(.leading, 18).padding(.top, 5).frame(maxWidth: 608, alignment: .leading).frame(maxWidth: .infinity)
    }
}
struct BackFace: View {
    @Environment(\.palette) private var p
    /// Over a sky, or over the page.
    let on: Bool; let act: () -> Void
    var body: some View {
        Button(action: act) {
            Image(systemName: "chevron.right").font(.system(size: 19, weight: .semibold)).foregroundStyle(on ? .white : p.accent)
                .frame(width: 44, height: 44).background(on ? Color.white.opacity(0.15) : p.accentSoft, in: Circle()).contentShape(Circle())
        }.buttonStyle(Press()).accessibilityLabel("رجوع").accessibilityIdentifier("back").accessibilitySortPriority(9)
    }
}
/// What stands on the hill goes up with it, and is gone before it reaches the bar.
private struct Stands: ViewModifier {
    let slide: Slide; let top: CGFloat
    func body(content: Content) -> some View {
        let room: CGFloat = slide.crest - slide.s - top - 77
        let seen: Double = slide.crest == 0 ? 1 : Double(between(room / 70, 0, 1))
        content.opacity(seen).allowsHitTesting(seen > 0.5).accessibilityHidden(seen == 0)
    }
}

private struct Pulled: ViewModifier {
    let refresh: (() async -> Void)?
    func body(content: Content) -> some View { if let refresh { content.refreshable { await refresh() } } else { content } }
}
struct SkyPage<Sky: View, Sheet: View>: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    /// The tab it is the home of.
    let id: String
    let title: String
    let go: Go?
    /// Nothing enters while there is nothing yet to show.
    var enters = true
    /// The first screen of a tab, with the dock over its foot; not a page opened over one.
    var rooted = true
    var cut: LowCut? = nil
    /// What stands on the hill: a strip as wide as the screen, `standHigh` over the crest and `standDeep` under it.
    var stand: ((SkyRoom) -> AnyView)? = nil
    let refresh: (() async -> Void)?
    @ViewBuilder let sky: (SkyRoom) -> Sky
    @ViewBuilder let sheet: (SkyRoom) -> Sheet
    @State private var slide = Slide()
    @State private var here = false
    /// Its own name among the skies, for one may come before the last is gone.
    @State private var own = UUID()
    var body: some View {
        GeometryReader { geo in
            let inset = geo.safeAreaInsets
            let origin = geo.frame(in: .global).minY
            ScrollViewReader { reader in
                let room = SkyRoom(top: inset.top, width: geo.size.width, height: geo.size.height + inset.top + inset.bottom, jump: { place in withAnimation(still ? nil : .easeInOut(duration: 0.4)) { reader.scrollTo(place, anchor: UnitPoint(x: 0.5, y: 0.14)) } }, hill: cut?.fall)
                ZStack(alignment: .top) {
                    scroll(room, origin)
                    SlimBar(id: own.uuidString, slide: slide, top: room.top, fall: room.fall, still: still, title: title, go: go, backed: cut?.back != nil)
                    if let back = cut?.back { BackDisc(slide: slide, top: room.top, fall: room.fall, back: back) }
                }
            }
        }
        .environment(\.entered, here || still || !enters)
        .accessibilityHidden(rooted && Stage.shared.covers > 0)
        .onAppear { if rooted { Stage.shared.stand(own, true); Stage.shared.covers = 0 }; enter() }
        .onDisappear { if rooted { Stage.shared.stand(own, false) } }
        // The first answer came while the screen was already open.
        .onChange(of: enters) { _, now in if now { enter() } }
    }
    private func enter() {
        guard enters, !here else { return }
        // Seen before in this run of the app: it is simply there.
        var quick = Transaction(); quick.disablesAnimations = Entrance.seen.contains(id)
        withTransaction(quick) { here = true }
        Entrance.seen.insert(id)
    }
    private func scroll(_ room: SkyRoom, _ origin: CGFloat) -> some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(spacing: 0) {
                sky(room).frame(maxWidth: .infinity)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { slide.crest = $0 }
                    .modifier(SkyMoves(slide: slide, still: still, top: room.top, cut: cut))
                page(room).comes(.page)
            }
            // The sky runs behind the clock; the wheel of a pull stays under it.
            .padding(.top, -room.top)
            .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).minY } action: { moved(to: origin - $0) }
        }
        .modifier(Pulled(refresh: refresh))
        // The wheel is light on the sky; every colour here is the palette's own and does not hear of it.
        .environment(\.colorScheme, .dark)
        .background { p.skyTop.ignoresSafeArea() }
    }
    private func page(_ room: SkyRoom) -> some View {
        // The night of the wheel is not the page's: a field in it opens the keyboard of the look that is on.
        sheet(room).environment(\.colorScheme, p.dark ? .dark : .light).frame(maxWidth: .infinity).padding(.bottom, 40)
            .background(alignment: .top) { SheetGround(fall: room.fall) }
            .overlay(alignment: .top) { standing(room) }
            .overlay(alignment: .top) { seam(room).alignmentGuide(.top) { $0[VerticalAlignment.center] - drop } }
    }
    private var drop: CGFloat { cut?.drop ?? 0 }
    @ViewBuilder private func standing(_ room: SkyRoom) -> some View {
        if let stand { stand(room).frame(width: room.width, height: standHigh + standDeep).offset(y: -standHigh).modifier(Stands(slide: slide, top: room.top)) }
    }
    @ViewBuilder private func seam(_ room: SkyRoom) -> some View {
        if let go { SeamButton(go: go, slide: slide, top: room.top, fall: room.fall, still: still, cut: cut) }
        else if !enters && cut == nil { Capsule().fill(p.dark ? Brand.blueDeep : Brand.green200).frame(width: 264, height: 60).accessibilityHidden(true) }
    }
    private func moved(to raw: CGFloat) {
        let now = between(raw, 0, slide.crest + 60)
        if now != slide.s { slide.s = now }
    }
}

/* ——— The page's own parts ——— */
/// One column of 560 at most, and two of 400 where there is room for both.
struct SheetColumns<First: View, Second: View>: View {
    let room: SkyRoom
    @ViewBuilder let first: () -> First
    @ViewBuilder let second: () -> Second
    var body: some View {
        if room.twoColumns {
            let wide: CGFloat = min(400, (room.width - 96) / 2)
            HStack(alignment: .top, spacing: 48) {
                VStack(alignment: .leading, spacing: 0) { first() }.frame(width: wide, alignment: .topLeading)
                VStack(alignment: .leading, spacing: 0) { second() }.frame(width: wide, alignment: .topLeading)
            }
        } else {
            VStack(alignment: .leading, spacing: 0) { first(); second() }.frame(maxWidth: 560, alignment: .leading).padding(.horizontal, 24)
        }
    }
}
struct SheetHead: View {
    @Environment(\.palette) private var p
    let title: String
    var sub: String? = nil
    var pill: String? = nil
    var act: () -> Void = {}
    /// The air over it.
    var gap: CGFloat = 32
    init(title: String, sub: String? = nil, pill: String? = nil, gap: CGFloat = 32, act: @escaping () -> Void = {}) { self.title = title; self.sub = sub; self.pill = pill; self.gap = gap; self.act = act }
    /// A heading as the server writes it, with whatever way it offers beside it.
    init(_ head: J, gap: CGFloat = 32, perform: @escaping (J?) -> Void) {
        let way: J? = head.o("action")
        self.init(title: head.s("title") ?? "", sub: head.s("sub"), pill: way?.s("label"), gap: gap, act: { perform(way?.o("action")) })
    }
    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 0) {
                Said(title, 20, 30, .bold).foregroundStyle(p.head).accessibilityAddTraits(.isHeader)
                if let sub, !sub.isEmpty { Said(sub, 14, 22).foregroundStyle(p.muted) }
            }.frame(maxWidth: .infinity, alignment: .leading)
            if let pill {
                Button { UIImpactFeedbackGenerator(style: .light).impactOccurred(); act() } label: {
                    Text(pill).font(.plex(14, .bold)).foregroundStyle(p.accent).padding(.horizontal, 16).frame(minHeight: 40).background(p.accentSoft, in: Capsule()).frame(minHeight: 44).contentShape(Rectangle())
                }.buttonStyle(Press()).fixedSize()
            }
        }.padding(.top, gap)
    }
}
/// A wide soft button on the page.
struct SoftButton: View {
    @Environment(\.palette) private var p
    let label: String
    var icon: String? = nil
    var green = false
    let act: () -> Void
    @State private var last = Date.distantPast
    /// Two quick touches are one.
    private func touch() {
        let now = Date()
        guard now.timeIntervalSince(last) > 0.5 else { return }
        last = now
        UIImpactFeedbackGenerator(style: .light).impactOccurred(); act()
    }
    var body: some View {
        Button(action: touch) {
            HStack(spacing: 8) { if let icon { Image(systemName: icon).font(.system(size: 16, weight: .semibold)).accessibilityHidden(true) }; Text(label).font(.plex(16, .bold)).multilineTextAlignment(.center) }
                .foregroundStyle(green ? p.head : p.accent).padding(.horizontal, 16).padding(.vertical, 6).frame(maxWidth: .infinity, minHeight: 52)
                .background(green ? p.greenSoft : p.accentSoft, in: RoundedRectangle(cornerRadius: 26, style: .continuous)).contentShape(Rectangle())
        }.buttonStyle(Press())
    }
}
