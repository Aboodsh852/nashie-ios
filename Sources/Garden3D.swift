import SwiftUI
import WebKit

// «بستاني» in three dimensions, the same scene as Android's (garden-scene/scene.js, packed as garden.html): it is drawn on
// the phone and needs no network; everything written or pressed around it is native. The painted garden stays behind it.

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

/// «تجوّل في البستان»: the garden in three dimensions, the whole screen to itself.
struct GardenWalk: View {
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var still
    @Environment(\.scenePhase) private var phase
    let garden: J
    @StateObject private var bridge = GardenBridge()
    @State private var own = UUID().uuidString
    /// The crescent and the stars are over the first sight of the garden: how they are found is said for a while.
    @State private var telling = true
    private var hint: String? {
        let has = Set(garden.strings("decor")), her: Bool = garden.b("girl")
        if has.contains("moon") { return her ? "ارفعي البستان بإصبعكِ وأديريه، ترَي الهلال" : "ارفع البستان بإصبعك وأدِره، ترَ الهلال" }
        if has.contains("stars") { return her ? "ارفعي البستان بإصبعكِ، ترَي النجوم" : "ارفع البستان بإصبعك، ترَ النجوم" }
        return nil
    }
    private var held: Int { min(30, max(0, garden.i("juz") ?? 0)) }
    private var scene: String {
        let told: [String: Any] = ["held": held, "part": min(1, max(0, garden.d("part") ?? 0)), "decor": garden.strings("decor"), "dark": p.dark, "quiet": still]
        guard let data = try? JSONSerialization.data(withJSONObject: told, options: .sortedKeys) else { return "{}" }
        return String(data: data, encoding: .utf8) ?? "{}"
    }
    var body: some View {
        GeometryReader { geo in
            ZStack {
                LinearGradient(colors: p.dark ? [Brand.navy, Brand.blueStrong] : [Brand.blue, Color(hex: 0x7DB4F0), Color(hex: 0xD3E6FB)], startPoint: .top, endPoint: .bottom).ignoresSafeArea()
                if !bridge.failed { GardenPage(bridge: bridge).environment(\.layoutDirection, .leftToRight).ignoresSafeArea(edges: .bottom).accessibilityElement().accessibilityLabel("بستانٌ ثلاثيّ الأبعاد فيه \(ar(held)) من ٣٠ شجرة. اضغط شجرةً لتعرف جزءها.").accessibilityIdentifier(bridge.drawn ? "garden3d-drawn" : "garden3d") }
                // Until the first frame is drawn, and on a phone that cannot draw it, the drawn garden.
                if !bridge.drawn || bridge.failed { GardenScene(garden: garden, height: geo.size.height + geo.safeAreaInsets.top + geo.safeAreaInsets.bottom, quiet: true).ignoresSafeArea().transition(.opacity) }
            }
            .overlay(alignment: .topLeading) { BackFace(on: true) { dismiss() }.background(Brand.blueStrong.opacity(0.55), in: Circle()).padding(.leading, 18).padding(.top, 5) }
            .overlay(alignment: .bottom) { if bridge.picked > 0 { card.padding(.horizontal, 14).padding(.bottom, 18).frame(maxWidth: 560).transition(.move(edge: .bottom).combined(with: .opacity)) } }
        }
        .overlay(alignment: .bottom) {
            if let hint, telling, bridge.picked == 0 { Said(hint, 15, 24, .medium).foregroundStyle(p.head).multilineTextAlignment(.center).padding(.horizontal, 18).padding(.vertical, 10).background(p.sheet, in: RoundedRectangle(cornerRadius: 24, style: .continuous)).padding(.horizontal, 18).padding(.bottom, 18).transition(.opacity).allowsHitTesting(false) }
        }
        .task { try? await Task.sleep(nanoseconds: 12_000_000_000); if !Task.isCancelled { withAnimation { telling = false } } }
        .onAppear { bridge.tell(scene); bridge.pause(false); StatusLight.set(own, true) }
        .onDisappear { bridge.pause(true); StatusLight.set(own, false) }
        .onChange(of: scene) { _, value in bridge.tell(value) }
        .onChange(of: phase) { _, value in bridge.pause(value != .active) }
    }
    private var card: some View {
        HStack(spacing: 14) {
            RowIcon(icon: "garden", green: bridge.picked > 30 - held)
            VStack(alignment: .leading, spacing: 0) {
                Said("الجزء \(ar(bridge.picked)) · \(speciesName(max(1, bridge.picked)))", 16, 25, .bold).foregroundStyle(p.head)
                Said(juzStanding(bridge.picked, held: held, part: garden.d("part") ?? 0, girl: garden.b("girl")), 14, 22).foregroundStyle(p.muted)
            }.frame(maxWidth: .infinity, alignment: .leading)
            Button { withAnimation { bridge.pick(0) } } label: { Image(systemName: "xmark").foregroundStyle(p.muted).frame(width: 44, height: 44).contentShape(Rectangle()) }.accessibilityLabel("اعرض البستان كلّه")
        }.padding(14).background(p.sheet, in: RoundedRectangle(cornerRadius: 24, style: .continuous)).shadow(color: Brand.navy.opacity(0.16), radius: 12, y: 4)
    }
}
