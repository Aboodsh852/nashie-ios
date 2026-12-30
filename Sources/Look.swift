import SwiftUI

// The look of the app, the same as Android's Look.kt and one family with Al-Irtiqa's: one deep card for the thing to do
// now, white cards for the rest, square tinted tiles for icons, rings and bars that fill. What moves says something, and
// nothing moves when the phone asks for less motion.

let heroFill = LinearGradient(colors: [Brand.blueDeep, Brand.blue, Brand.blueMid], startPoint: .topLeading, endPoint: .bottomTrailing)

/// The eight-pointed star of the identity.
struct StarShape: Shape {
    var inner: CGFloat = 0.76
    func path(in rect: CGRect) -> Path {
        let c = CGPoint(x: rect.midX, y: rect.midY), r = min(rect.width, rect.height) / 2
        var path = Path()
        for i in 0..<16 {
            let radius = i % 2 == 0 ? r : r * inner
            let angle = Double(i) * .pi / 8 - .pi / 2
            let at = CGPoint(x: c.x + radius * CGFloat(cos(angle)), y: c.y + radius * CGFloat(sin(angle)))
            if i == 0 { path.move(to: at) } else { path.addLine(to: at) }
        }
        path.closeSubpath()
        return path
    }
}

/// The faint lattice of stars on the deep surfaces.
struct Lattice: View {
    var step: CGFloat = 62
    var body: some View {
        Canvas { context, size in
            var row = 0
            var y = step * 0.4
            while y < size.height + step {
                var x: CGFloat = row % 2 == 0 ? 0 : step / 2
                while x < size.width + step {
                    let box = CGRect(x: x - step * 0.24, y: y - step * 0.24, width: step * 0.48, height: step * 0.48)
                    context.stroke(StarShape().path(in: box), with: .color(.white.opacity(0.06)), lineWidth: 0.6)
                    x += step
                }
                y += step * 0.72
                row += 1
            }
        }.allowsHitTesting(false).accessibilityHidden(true)
    }
}

/// The soft light of the site's opening behind every screen: blue from one side, green from the other.
struct BrandPage: View {
    @Environment(\.palette) private var p
    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            let strength = p.dark ? 0.16 : 0.1
            ZStack {
                p.paper
                RadialGradient(colors: [Brand.blue.opacity(strength), .clear], center: UnitPoint(x: 0.12, y: 0.16), startRadius: 0, endRadius: side * 0.95)
                RadialGradient(colors: [Brand.green.opacity(strength * 1.5), .clear], center: UnitPoint(x: 0.96, y: 0.92), startRadius: 0, endRadius: side * 0.85)
            }
        }.ignoresSafeArea().environment(\.layoutDirection, .leftToRight).accessibilityHidden(true)
    }
}

struct WhiteCard<Content: View>: View {
    @Environment(\.palette) private var p
    var padding: CGFloat = 16
    @ViewBuilder var content: Content
    var body: some View {
        VStack(alignment: .leading, spacing: 0) { content }
            .frame(maxWidth: .infinity, alignment: .leading).padding(padding)
            .background(p.card, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(p.line.opacity(0.7)))
    }
}

/// The one deep card of a screen: what to do now.
struct HeroCard<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        VStack(alignment: .leading, spacing: 0) { content }
            .frame(maxWidth: .infinity, alignment: .leading).padding(20)
            .background { ZStack { heroFill; Lattice() } }
            .clipShape(RoundedRectangle(cornerRadius: 28, style: .continuous))
    }
}

struct IconTile: View {
    @Environment(\.palette) private var p
    let icon: String?; let tone: String?; var size: CGFloat = 48
    var body: some View {
        let colors = p.tone(tone)
        Image(systemName: symbol(icon)).font(.system(size: size * 0.42, weight: .medium)).foregroundStyle(colors.0)
            .frame(width: size, height: size).background(colors.1, in: RoundedRectangle(cornerRadius: size / 3, style: .continuous))
    }
}

/// A bar that fills to its share once, when it is first seen.
struct FillBar: View {
    @Environment(\.accessibilityReduceMotion) private var still
    let share: Double; let color: Color; let track: Color; var height: CGFloat = 6
    @State private var shown: Double = 0
    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) { Capsule().fill(track); Capsule().fill(color).frame(width: geo.size.width * CGFloat(min(1, max(0, shown)))) }
        }
        .frame(height: height)
        .onAppear { fill(share) }
        .onChange(of: share) { _, value in fill(value) }
    }
    private func fill(_ value: Double) { if still { shown = value } else { withAnimation(.easeOut(duration: 0.8)) { shown = value } } }
}

/// A ring that begins at the top and runs against the clock, as an Arabic page turns. In a right-to-left screen the turn
/// itself is mirrored, and the ring would begin at the bottom: its geometry is worked out from left to right.
struct FromTheTop: ViewModifier {
    func body(content: Content) -> some View { content.rotationEffect(.degrees(-90)).scaleEffect(x: -1, y: 1).environment(\.layoutDirection, .leftToRight) }
}
/// A ring that fills to its share, a number within it.
struct Ring: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let share: Double; let label: String; var size: CGFloat = 76
    @State private var shown: Double = 0
    var body: some View {
        ZStack {
            Circle().stroke(p.tint, lineWidth: 7)
            Circle().trim(from: 0, to: CGFloat(shown)).stroke(p.green, style: StrokeStyle(lineWidth: 7, lineCap: .round)).modifier(FromTheTop())
            Text(label).font(.title2b).foregroundStyle(p.head)
        }
        .padding(4).frame(width: size, height: size)
        .onAppear { if still { shown = share } else { withAnimation(.easeOut(duration: 0.9)) { shown = share } } }
    }
}

/// The parts of a screen arrive in order, once.
struct Arrive: ViewModifier {
    @Environment(\.accessibilityReduceMotion) private var still
    let index: Int
    @State private var here = false
    func body(content: Content) -> some View {
        content.opacity(here || still ? 1 : 0).offset(y: here || still ? 0 : 26)
            .onAppear { withAnimation(.easeOut(duration: 0.42).delay(Double(min(index, 8)) * 0.045)) { here = true } }
    }
}

/// «٩٤» or «94» as a number; nil for anything that is not one.
func numberIn(_ text: String?) -> Int? { text.flatMap { Int(latin($0.trimmingCharacters(in: .whitespaces))) } }

/// A mark, a price or a count, but not a telephone.
func figureIn(_ text: String?) -> Int? { guard let text, text.count <= 4 else { return nil }; return numberIn(text) }

/// The wallet of the market's screen, so that a reward says how much is still missing.
struct WalletKey: EnvironmentKey { static let defaultValue: Int? = nil }
extension EnvironmentValues { var wallet: Int? { get { self[WalletKey.self] } set { self[WalletKey.self] = newValue } } }

/// A greeting in green over the screen's large title, the logo and the account beside it.
struct RootBar: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let title: String; let hero: J?; let account: () -> Void
    var body: some View {
        let name = calledBy(hero?.s("name"), session.shell?.s("name"))
        HStack {
            VStack(alignment: .leading, spacing: 0) {
                if name != nil { Text(hero?.s("title") ?? "").font(.titleS).foregroundStyle(p.greenInk) }
                Text(name ?? title).font(.plex(27, .bold)).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.7).accessibilityAddTraits(.isHeader)
            }
            Spacer()
            Button(action: account) {
                HStack(spacing: 9) {
                    NashieMark(size: 28).frame(width: 42, height: 42).background(p.dark ? Color.white : p.tint, in: Circle())
                    Image(systemName: "person").font(.system(size: 18, weight: .medium)).foregroundStyle(p.accent).padding(.trailing, 11)
                }.padding(4).background(p.card, in: Capsule()).overlay(Capsule().stroke(p.line.opacity(0.7)))
            }.buttonStyle(Press()).accessibilityLabel("الحساب").accessibilityIdentifier("account")
        }.padding(.leading, 24).padding(.trailing, 16).padding(.vertical, 8)
    }
}

/// How much of the screen's foot the dock covers. Each screen keeps that much clear itself: an inset put on a navigation
/// stack from outside does not reach what is inside it.
struct DockKey: EnvironmentKey { static let defaultValue: CGFloat = 0 }
extension EnvironmentValues { var dock: CGFloat { get { self[DockKey.self] } set { self[DockKey.self] = newValue } } }
struct AboveDock: ViewModifier {
    @Environment(\.dock) private var dock
    @State private var typing = false
    func body(content: Content) -> some View {
        content.safeAreaInset(edge: .bottom, spacing: 0) { Color.clear.frame(height: typing ? 0 : dock).allowsHitTesting(false) }
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in typing = true }
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in typing = false }
    }
}
/// Screens with the dock floating over their foot; it stays where it is while one types.
struct DockFrame<Content: View>: View {
    let tabs: [J]; let active: String; let hidden: Bool; let pick: (String) -> Void
    @ViewBuilder var content: Content
    @State private var height: CGFloat = 88
    var body: some View {
        ZStack(alignment: .bottom) {
            content.environment(\.dock, hidden ? 0 : height)
            if !hidden {
                Dock(tabs: tabs, active: active, pick: pick)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
                    .frame(maxHeight: .infinity, alignment: .bottom).ignoresSafeArea(.keyboard, edges: .bottom)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
    }
}

/// The floating dock: the tab one is on stands filled, its icon in the logo's green.
struct Dock: View {
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var letters
    let tabs: [J]; let active: String; let pick: (String) -> Void
    var body: some View {
        HStack(spacing: 0) { ForEach(tabs) { tab in item(tab) } }
            .padding(5).background(p.card, in: RoundedRectangle(cornerRadius: 26, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 26, style: .continuous).stroke(p.line.opacity(0.7)))
            .shadow(color: Brand.navy.opacity(p.dark ? 0 : 0.12), radius: 12, y: 5)
            .frame(maxWidth: 560).padding(.horizontal, 14).padding(.top, 14).padding(.bottom, 6).frame(maxWidth: .infinity)
            // What runs on beneath the dock fades out before it.
            .background { fade.ignoresSafeArea(edges: .bottom).allowsHitTesting(false) }
            // A page opened over the whole screen: nothing behind it is read.
            .accessibilityHidden(Stage.shared.covers > 0)
    }
    /// Into the colour of what is behind it: a home's white sheet, or the pale paper of the others.
    private var fade: LinearGradient {
        let ground: Color = Stage.shared.sheet ? p.sheet : p.paper
        return LinearGradient(stops: [.init(color: ground.opacity(0), location: 0), .init(color: ground.opacity(0.9), location: 0.25), .init(color: ground, location: 0.55)], startPoint: .top, endPoint: .bottom)
    }
    private func item(_ tab: J) -> some View {
        let id = tab.s("id") ?? ""
        let on = id == active
        let badge = tab.i("badge") ?? 0
        // With large letters three or five words do not stand beside one another: the one in front keeps its own, the others
        // are known by their pictures, and are read by their names as before.
        let worded: Bool = on || letters < .xxxLarge
        let name: String = tab.s("label") ?? ""
        return Button { UISelectionFeedbackGenerator().selectionChanged(); pick(id) } label: {
            VStack(spacing: 4) {
                Image(systemName: symbol(tab.s("icon"))).font(.system(size: 20, weight: .medium)).foregroundStyle(on ? Brand.green : p.muted).scaleEffect(on ? 1.08 : 1).frame(height: 25)
                    .overlay(alignment: .topTrailing) { if badge > 0 { Text(ar(badge)).font(.labelS).foregroundStyle(on ? Brand.blue : Brand.navy).padding(.horizontal, 5).background(on ? .white : Brand.green, in: Capsule()).offset(x: 13, y: -6) } }
                if worded { Text(name).font(.labelS).foregroundStyle(on ? .white : p.muted).lineLimit(1).minimumScaleFactor(0.7) }
            }
            .frame(maxWidth: .infinity, minHeight: 58)
            .background(on ? Brand.blue : .clear, in: RoundedRectangle(cornerRadius: 21, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(Press()).animation(.spring(response: 0.3, dampingFraction: 0.75), value: on)
        .accessibilityLabel(badge > 0 ? name + "، " + ar(badge) : name)
        .accessibilityAddTraits(on ? .isSelected : []).accessibilityIdentifier("tab-" + id)
    }
}

/// Light, dark, or as the phone is: kept on this phone.
struct LookBar: View {
    @AppStorage("look") private var look = "auto"
    var body: some View { ChoiceBar(options: [("auto", "كالهاتف"), ("light", "فاتح"), ("dark", "داكن")], value: look) { look = $0 } }
}

/// What was just done, said over the screen for a moment; with the way back where there is one.
struct ToastView: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    var body: some View {
        ZStack {
            if let text = session.toast {
                HStack(spacing: 14) {
                    Text(text).font(.titleS).foregroundStyle(.white).padding(.vertical, 12)
                    if let undo = session.undo {
                        Button { session.hushToast(); undo() } label: { Text("تراجع").font(.plex(14, .bold)).foregroundStyle(Brand.green200).padding(.horizontal, 8).frame(minHeight: 44).contentShape(Rectangle()) }.buttonStyle(Press()).accessibilityIdentifier("undo")
                    }
                }
                .padding(.horizontal, 18).background(p.dark ? Brand.blueStrong : Brand.navy, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(p.dark ? Brand.blue300.opacity(0.5) : .clear))
                // It only speaks, unless there is something in it to touch: what stands under it stays within reach.
                .allowsHitTesting(session.undo != nil)
                .padding(.horizontal, 20).transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }.animation(.spring(response: 0.35, dampingFraction: 0.82), value: session.toast)
    }
}

/// Stars of the logo's colours for something finished: a chest opened, a wird prepared, a sitting closed. Once, then gone.
struct StarBurst: View {
    @Environment(\.accessibilityReduceMotion) private var still
    let count: Int
    @State private var began: Date?
    private let colours = [Brand.green, Brand.blueMid, Brand.green200, Brand.blue]
    var body: some View {
        Group {
            if let began {
                TimelineView(.animation) { line in
                    Canvas { context, size in
                        let passed = min(1, line.date.timeIntervalSince(began) / 1.9)
                        let t = 1 - (1 - passed) * (1 - passed)
                        for i in 0..<34 {
                            let angle = Double(i) * 2.39996
                            let reach = (0.35 + Double(i * 37 % 60) / 100) * Double(min(size.width, size.height)) * 0.62 * t
                            let r = (5 + Double(i % 4) * 2.4) * (1 - t * 0.4)
                            let x = Double(size.width) / 2 + cos(angle) * reach
                            let y = Double(size.height) * 0.42 + sin(angle) * reach + Double(size.height) * 0.34 * t * t
                            let star = StarShape(inner: 0.62).path(in: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2))
                            context.fill(star, with: .color(colours[i % 4].opacity(min(1, (1 - t) * 1.8))))
                        }
                    }
                }
            }
        }
        .accessibilityHidden(true)
        .onChange(of: count) { _, _ in
            if still { return }
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            began = Date()
            Task { try? await Task.sleep(nanoseconds: 2_000_000_000); began = nil }
        }
    }
}
