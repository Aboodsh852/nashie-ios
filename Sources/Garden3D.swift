import SwiftUI
import WebKit

// «بستاني» in three dimensions, the same scene as Android's (garden-scene/scene.js, packed as garden.html): it is drawn on
// the phone and needs no network; everything written or pressed around it is native. The flat garden stays behind it.

private let speciesNames = ["زيتون", "تين", "رمّان", "نخلة", "عنب"]
/// Juz 30 is an olive, 29 a fig, and so on round the five, as on the site.
func speciesName(_ juz: Int) -> String { speciesNames[(30 - juz) % speciesNames.count] }
/// Where a juz stands: held, growing now, or still to be planted.
func juzStanding(_ juz: Int, held: Int, part: Double, girl: Bool) -> String {
    if juz > 30 - held { return girl ? "حفظتِه، وهذه ثمرته" : "حفظتَه، وهذه ثمرته" }
    if juz == 30 - held { return "ينمو الآن، \(ar(Int((part * 100).rounded())))٪ منه محفوظ" }
    return girl ? "بذرةٌ تنتظر حفظكِ" : "بذرةٌ تنتظر حفظك"
}

@MainActor final class GardenBridge: NSObject, ObservableObject, WKScriptMessageHandler, WKNavigationDelegate {
    @Published var drawn = false
    @Published var failed = false
    @Published var picked = 0
    private(set) var view: WKWebView?
    private var ready = false
    private var told: String?
    func make() -> WKWebView {
        if let view { return view }
        let configuration = WKWebViewConfiguration()
        configuration.userContentController.add(WeakHandler(self), name: "garden")
        let made = WKWebView(frame: .zero, configuration: configuration)
        made.isOpaque = false; made.backgroundColor = .clear
        made.scrollView.isScrollEnabled = false; made.scrollView.contentInsetAdjustmentBehavior = .never
        made.navigationDelegate = self
        if let page = Bundle.main.url(forResource: "garden", withExtension: "html") { made.loadFileURL(page, allowingReadAccessTo: page.deletingLastPathComponent()) } else { failed = true }
        view = made
        return made
    }
    func tell(_ scene: String) { told = scene; if ready { view?.evaluateJavaScript("window.gardenSet(\(scene))", completionHandler: nil) } }
    func pick(_ juz: Int) { picked = juz; view?.evaluateJavaScript("window.gardenPick && window.gardenPick(\(juz))", completionHandler: nil) }
    func pause(_ value: Bool) { view?.evaluateJavaScript("window.gardenPause && window.gardenPause(\(value))", completionHandler: nil) }
    nonisolated func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
        MainActor.assumeIsolated {
            guard let text = message.body as? String, let data = text.data(using: .utf8), let event = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return }
            switch event["type"] as? String {
            case "ready": ready = true; if let told { tell(told) }
            case "drawn": withAnimation(.easeOut(duration: 0.7)) { drawn = true }
            case "select": UISelectionFeedbackGenerator().selectionChanged(); withAnimation(.spring(response: 0.35, dampingFraction: 0.85)) { picked = event["juz"] as? Int ?? 0 }
            case "failed": failed = true
            default: break
            }
        }
    }
    nonisolated func webViewWebContentProcessDidTerminate(_ webView: WKWebView) { MainActor.assumeIsolated { failed = true } }
}
/// The page's controller keeps its handler alive; this one lets the garden go with its screen.
private final class WeakHandler: NSObject, WKScriptMessageHandler {
    weak var target: GardenBridge?
    init(_ target: GardenBridge) { self.target = target }
    func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) { target?.userContentController(controller, didReceive: message) }
}
private struct GardenPage: UIViewRepresentable {
    let bridge: GardenBridge
    func makeUIView(context: Context) -> WKWebView { bridge.make() }
    func updateUIView(_ view: WKWebView, context: Context) {}
}

struct GardenHost: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    @Environment(\.scenePhase) private var phase
    let blocks: [J]; let perform: (J?) -> Void; let setParam: (String, String) -> Void
    @StateObject private var bridge = GardenBridge()
    @State private var open = false
    private var garden: J { blocks.first { $0.type == "garden" } ?? J([:]) }
    private var held: Int { min(30, max(0, garden.i("juz") ?? 0)) }
    private var scene: String {
        let told: [String: Any] = ["held": held, "part": min(1, max(0, garden.d("part") ?? 0)), "decor": garden.strings("decor"), "dark": p.dark, "quiet": still]
        guard let data = try? JSONSerialization.data(withJSONObject: told, options: .sortedKeys) else { return "{}" }
        return String(data: data, encoding: .utf8) ?? "{}"
    }
    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .bottom) {
                stage.frame(width: geo.size.width, height: max(120, geo.size.height - 132)).frame(maxHeight: .infinity, alignment: .top)
                panel.frame(height: open ? min(560, geo.size.height * 0.82) : 168)
            }
        }
        .onAppear { bridge.tell(scene); bridge.pause(false) }
        .onDisappear { bridge.pause(true) }
        .onChange(of: scene) { _, value in bridge.tell(value) }
        .onChange(of: phase) { _, value in bridge.pause(value != .active) }
    }
    private var stage: some View {
        ZStack {
            LinearGradient(colors: p.dark ? [Brand.navy, Brand.blueStrong] : [Color(hex: 0x7DB4F0), Color(hex: 0xD3E6FB)], startPoint: .top, endPoint: .bottom)
            if !bridge.failed { GardenPage(bridge: bridge).environment(\.layoutDirection, .leftToRight).accessibilityElement().accessibilityLabel("بستانٌ ثلاثيّ الأبعاد فيه \(ar(held)) من ٣٠ شجرة. اضغط شجرةً لتعرف جزءها.").accessibilityIdentifier(bridge.drawn ? "garden3d-drawn" : "garden3d") }
            // Until the first frame is drawn, and on a phone that cannot draw it, the flat garden.
            if !bridge.drawn || bridge.failed { GardenView(b: garden).transition(.opacity) }
        }
        .overlay(alignment: .top) { chips }
        .overlay(alignment: .bottom) { if bridge.picked > 0 { treeCard.padding(.horizontal, 14).padding(.bottom, 48).transition(.move(edge: .bottom).combined(with: .opacity)) } }
        .clipShape(UnevenRoundedRectangle(topLeadingRadius: 30, topTrailingRadius: 30, style: .continuous))
    }
    private var chips: some View {
        HStack {
            Text(held == 0 ? "أوّل الغرس" : "\(ar(held)) من ٣٠ جزءاً").font(.plex(14, .bold)).foregroundStyle(p.accent).padding(.horizontal, 14).padding(.vertical, 9).background(p.card, in: Capsule())
            Spacer()
            if let wallet = garden.s("wallet"), !wallet.isEmpty {
                Button { perform(garden.o("walletAction")) } label: { Label(wallet, systemImage: "leaf.fill").font(.plex(14, .bold)).foregroundStyle(p.greenInk).padding(.horizontal, 14).padding(.vertical, 9).background(p.card, in: Capsule()) }.buttonStyle(Press())
            }
        }.padding(14)
    }
    private var treeCard: some View {
        HStack(spacing: 13) {
            IconTile(icon: "garden", tone: bridge.picked > 30 - held ? "green" : "blue")
            VStack(alignment: .leading, spacing: 1) {
                Text("الجزء \(ar(bridge.picked)) · \(speciesName(max(1, bridge.picked)))").font(.titleM).foregroundStyle(p.head)
                Text(juzStanding(bridge.picked, held: held, part: garden.d("part") ?? 0, girl: garden.b("girl"))).font(.small).foregroundStyle(p.muted)
            }
            Spacer(minLength: 0)
            Button { withAnimation { bridge.pick(0) } } label: { Image(systemName: "xmark").foregroundStyle(p.muted).frame(width: 44, height: 44) }.accessibilityLabel("اعرض البستان كلّه")
        }.padding(14).background(p.card, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
    }
    private var panel: some View {
        VStack(spacing: 0) {
            Button { withAnimation(.spring(response: 0.4, dampingFraction: 0.85)) { open.toggle() } } label: { Capsule().fill(p.line).frame(width: 42, height: 5).padding(.vertical, 10).frame(maxWidth: .infinity).contentShape(Rectangle()) }.accessibilityLabel(open ? "أنزل اللوحة" : "ارفع اللوحة")
            ScrollView {
                VStack(spacing: 12) {
                    rankLine
                    ForEach(Array(blocks.filter { $0.type != "garden" }.enumerated()), id: \.offset) { _, block in BlockView(block: block, perform: perform, setParam: setParam) }
                }.padding(.horizontal, 18).padding(.bottom, 20)
            }.scrollDisabled(!open)
        }
        .frame(maxWidth: .infinity).background(p.card, in: UnevenRoundedRectangle(topLeadingRadius: 30, topTrailingRadius: 30, style: .continuous))
        .shadow(color: Brand.navy.opacity(p.dark ? 0 : 0.16), radius: 14, y: -4)
        .gesture(DragGesture(minimumDistance: 14).onEnded { value in withAnimation(.spring(response: 0.4, dampingFraction: 0.85)) { if value.translation.height < -30 { open = true } else if value.translation.height > 30 { open = false } } })
    }
    @ViewBuilder private var rankLine: some View {
        if let rank = garden.s("rank"), !rank.isEmpty {
            let share = min(1, max(0, garden.d("share") ?? 0))
            HStack(spacing: 14) {
                Ring(share: share, label: rtl("\(ar(Int((share * 100).rounded())))٪"), size: 70)
                VStack(alignment: .leading, spacing: 1) { Text(rank).font(.headline2).foregroundStyle(p.head); Text(garden.s("toNext") ?? garden.s("rankLine") ?? "").font(.titleS).foregroundStyle(p.greenInk).lineLimit(2) }
                Spacer(minLength: 0)
            }
        }
    }
}
