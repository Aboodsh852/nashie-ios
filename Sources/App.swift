import SwiftUI

@main struct NashieApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @StateObject private var session = Session.shared
    #if DEBUG
    init() {
        if Tour.use || Tour.on { Drafts.forget() }
        if Tour.use { URLProtocol.registerClass(StudioServer.self) }
        if Tour.welcome { UserDefaults.standard.removeObject(forKey: "welcomed") }
    }
    #endif
    var body: some Scene { WindowGroup { Root().environmentObject(session) } }
}

struct Root: View {
    @EnvironmentObject fileprivate var session: Session
    @Environment(\.colorScheme) private var scheme
    @Environment(\.scenePhase) private var phase
    @Environment(\.dynamicTypeSize) private var type
    @AppStorage("look") private var look = "auto"
    /// «الخطّ الأكبر»: one step of the phone's own ladder over what its owner chose, never under it.
    @AppStorage("larger") private var larger = false
    @AppStorage("welcomed") fileprivate var welcomed = false
    var body: some View {
        let dark = look == "dark" || (look != "light" && scheme == .dark)
        let palette = dark ? Palette.night : Palette.day
        ZStack(alignment: .bottom) {
            palette.paper.ignoresSafeArea()
            // Without a network it is said in a strip of its own, over nothing one is reading.
            // It stands above the screen: an inset given from outside does not reach into a navigation stack, and would cover its greeting.
            VStack(spacing: 0) {
                // Every screen says it where one reads; at the door there is no screen yet.
                if !session.online && session.shell == nil {
                    Label("بلا اتصال؛ تعمل على آخر ما حُفظ", systemImage: "icloud.slash").font(.labelM).foregroundStyle(palette.accent).padding(.vertical, 8).frame(maxWidth: .infinity).background(palette.accentSoft, ignoresSafeAreaEdges: .top).accessibilityIdentifier("offline").transition(.move(edge: .top).combined(with: .opacity))
                }
                Group { inside }.transition(.opacity).frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            LeafBurst(count: session.cheers).ignoresSafeArea().allowsHitTesting(false)
            ToastView().padding(.bottom, 104)
        }
        .animation(.easeInOut(duration: 0.3), value: session.signedIn)
        .animation(.easeInOut, value: session.online)
        .environment(\.palette, palette)
        .preferredColorScheme(look == "dark" ? .dark : look == "light" ? .light : nil)
        .environment(\.layoutDirection, .rightToLeft)
        // «ar» alone writes the hour in Latin digits; this one has Arabic digits, and the months as they are named here.
        .environment(\.locale, Locale(identifier: "ar_JO@numbers=arab"))
        .dynamicTypeSize(larger ? stepUp(type) : type)
        .tint(palette.accent)
        // What was done with no network, before the app was closed, goes out as soon as it is opened.
        .task { session.watchNetwork(); Remind.shared.plan(); await session.flushOutbox() }
        .onChange(of: session.online) { _, online in if online { Task { await session.flushOutbox() } } }
        .onChange(of: phase) { _, now in if now == .background { News.schedule() } else if now == .active { Remind.shared.plan(); Task { await session.flushOutbox() } } }
    }
}
/// The next of the phone's own sizes of text, about an eighth larger; the largest stays as it is.
func stepUp(_ size: DynamicTypeSize) -> DynamicTypeSize {
    let all = DynamicTypeSize.allCases
    guard let at = all.firstIndex(of: size), at + 1 < all.count else { return size }
    return all[at + 1]
}

extension Root {
    @ViewBuilder fileprivate var inside: some View {
        #if DEBUG
        if Tour.use { Group { if session.signedIn { Shell() } else { SignIn() } }.overlay(alignment: .trailing) { StudioKnobs() } /* at the far edge, halfway down: at the top it lay over the way back and took its touch */ } else if Tour.table { TourTable() } else if Tour.on { TourView() } else if Tour.door { SignIn() } else { opened }
        #else
        opened
        #endif
    }
    @ViewBuilder private var opened: some View {
        if session.signedIn { Shell().onAppear { welcomed = true } }
        else if welcomed { SignIn() }
        else { Welcome { withAnimation(.easeInOut(duration: 0.3)) { welcomed = true } } }
    }
}

struct SignIn: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    /// A sheet takes its size of text from the phone, as it does its direction: «الخطّ الأكبر» is handed to it.
    @Environment(\.dynamicTypeSize) private var letters
    @State private var number = ""; @State private var password = ""; @State private var busy = false; @State private var error: String?; @State private var risen = false; @State private var joining: J?
    var body: some View {
        // As the site opens: the name in the logo's two colours, its line drawn in ink, its promise between two leaves; then the form.
        GeometryReader { geo in
            ScrollView {
                VStack(spacing: 0) {
                    NashieMark(size: 84).scaleEffect(risen ? 1 : 0.8).opacity(risen ? 1 : 0).padding(.bottom, 10)
                    BrandName(drawn: risen)
                    form.padding(.top, 24).offset(y: risen ? 0 : 40).opacity(risen ? 1 : 0)
                    BrandButton(label: "طلب انضمامٍ جديد", style: "ghost", enabled: !busy) { join() }.padding(.top, 14)
                    Text("نسيت كلمة المرور؟ تعيدها لك الإدارة، ورمز الطالب يضعه وليّ أمره.").font(.small).foregroundStyle(p.muted).multilineTextAlignment(.center).padding(.top, 14).padding(.horizontal, 12)
                }
                .frame(maxWidth: 460).padding(.horizontal, 22).padding(.vertical, 24).frame(maxWidth: .infinity, minHeight: geo.size.height)
            }.scrollBounceBehavior(.basedOnSize)
        }
        .background(BrandPage())
        .sheet(item: $joining) { action in FormSheet(action: action) { values in await apply(action, values) }.dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationCornerRadius(26) }
        .onAppear { withAnimation(.spring(response: 0.7, dampingFraction: 0.78)) { risen = true } }
    }
    private var form: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("الدخول إلى حسابك").font(.headline2).foregroundStyle(p.head).padding(.bottom, 14)
            InputField(label: "رقم الدخول", text: $number, keyboard: .numberPad).accessibilityIdentifier("number")
            Text("للأهل والطلاب: رقم الطالب الأكاديمي").font(.small).foregroundStyle(p.muted).padding(.leading, 6).padding(.top, 5).padding(.bottom, 12)
            InputField(label: "كلمة المرور أو الرمز", text: $password, secret: true).accessibilityIdentifier("password")
            if let error { Text(error).font(.titleS).foregroundStyle(p.accent).frame(maxWidth: .infinity, alignment: .leading).padding(12).background(p.accentSoft, in: RoundedRectangle(cornerRadius: 14, style: .continuous)).padding(.top, 12) }
            BrandButton(label: busy ? "لحظة…" : "دخول", enabled: !busy && !number.isEmpty && !password.isEmpty) { submit() }.padding(.top, 18)
        }
        .padding(20).background(p.card, in: RoundedRectangle(cornerRadius: 28, style: .continuous)).shadow(color: Brand.navy.opacity(p.dark ? 0 : 0.12), radius: 18, y: 9)
    }
    /// A server that does not offer the form to apps yet has it on its site.
    private func join() {
        busy = true; error = nil
        Task {
            do { if let action = try await session.joinForm() { joining = action } else if let url = URL(string: session.base + "/register") { await UIApplication.shared.open(url) } } catch { self.error = error.localizedDescription }
            busy = false
        }
    }
    /// The application makes the family's account; they are signed in with the number it is given.
    private func apply(_ action: J, _ values: [String: Any]) async -> String? {
        do {
            let body = substitute(action.raw["body"] ?? [String: Any](), values) as? [String: Any] ?? [:]
            let answer = J(try await session.rest(action.s("method") ?? "POST", action.s("path") ?? "", body: body))
            if let given = answer.o("result")?.s("number") { try await session.login(number: given, password: values["password"] as? String ?? "") }
            return nil
        } catch { return error.localizedDescription }
    }
    private func submit() {
        busy = true; error = nil
        Task { do { try await session.login(number: number.trimmingCharacters(in: .whitespaces), password: password) } catch { self.error = error.localizedDescription; UINotificationFeedbackGenerator().notificationOccurred(.error) }; busy = false }
    }
}

struct InputField: View {
    @Environment(\.palette) private var p
    let label: String; @Binding var text: String; var keyboard: UIKeyboardType = .default; var secret = false; var multiline = false
    @State private var shown = false
    /// The system's own grey is too faint to read on the dark paper.
    private var hint: Text { Text(label).foregroundStyle(p.muted) }
    var body: some View {
        HStack {
            Group {
                if secret && !shown { SecureField(label, text: $text, prompt: hint) }
                else if multiline { TextField(label, text: $text, prompt: hint, axis: .vertical).lineLimit(3...6) }
                else { TextField(label, text: $text, prompt: hint).keyboardType(keyboard) }
            }.font(.plex(15)).foregroundStyle(p.ink).textInputAutocapitalization(.never).autocorrectionDisabled()
            if secret { Button { shown.toggle() } label: { Image(systemName: shown ? "eye.slash" : "eye").foregroundStyle(p.muted) }.accessibilityLabel(shown ? "إخفاء" : "إظهار") }
        }.padding(16).background(p.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(p.line))
    }
}

/// The tabs, each with its own navigation stack.
struct Shell: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    /// The first opening needs the network once; without it, it says so and offers to try again.
    @State private var failure: String?
    private var opening: some View {
        VStack(spacing: 14) {
            if let failure { Image(systemName: "icloud.slash").font(.system(size: 38)).foregroundStyle(p.muted); Text(failure).font(.plex(15)).foregroundStyle(p.muted).multilineTextAlignment(.center); BrandButton(label: "حاول مرّة أخرى") { Task { await begin() } }.frame(width: 200) }
            else { ProgressView().tint(p.accent) }
        }.padding(32).frame(maxWidth: .infinity, maxHeight: .infinity).background(BrandPage()).task(id: session.online) { await begin() }
    }
    private func begin() async {
        failure = nil; session.restoreShell()
        if session.shell != nil { return }
        do { _ = try await session.screen("home", params: [:]) } catch { failure = error.localizedDescription }
    }
    @State private var tab = ""
    @State private var loaded = false
    var body: some View {
        Group {
            if let shell = session.shell, !shell.a("tabs").isEmpty {
                let tabs = shell.a("tabs")
                let current = tab.isEmpty ? (shell.s("home") ?? "") : tab
                DockFrame(tabs: tabs, active: current, hidden: session.alone, pick: { tab = $0 }) {
                    TabView(selection: Binding(get: { current }, set: { tab = $0 })) {
                        ForEach(tabs) { item in
                            NavigationStack { ScreenView(route: Route(id: item.s("id") ?? ""), isRoot: true, selectTab: { tab = $0 }) }
                                .toolbar(.hidden, for: .tabBar)
                                .tag(item.s("id") ?? "")
                        }
                    }
                }
                .animation(.easeInOut(duration: 0.25), value: session.alone)
            } else { opening }
        }
        // A notice was touched: the first tab, unless he is in the middle of a wird or a recitation.
        .onChange(of: session.homeward) { _, _ in if !session.alone { tab = session.shell?.s("home") ?? "" } }
    }
}

struct Route: Hashable {
    let id: String; var title: String? = nil; var params: [String: String] = [:]
    var kind = "screen"; var native: NativeBox? = nil
}
final class NativeBox: Hashable { let value: J; init(_ value: J) { self.value = value }; static func == (a: NativeBox, b: NativeBox) -> Bool { a === b }; func hash(into h: inout Hasher) { h.combine(ObjectIdentifier(self)) } }

/// «ناشئ» in blue, «وناشئة» in green with two strokes of ink under it, and the promise between two leaves.
struct BrandName: View {
    @Environment(\.palette) private var p
    let drawn: Bool
    private var blue: Color { p.dark ? Brand.blue200 : Brand.blue }
    var body: some View {
        VStack(spacing: 16) {
            HStack(spacing: 10) {
                Text("ناشئ").foregroundStyle(blue)
                Text("وناشئة").foregroundStyle(Brand.green).overlay(alignment: .bottom) {
                    ZStack {
                        InkLine(lift: 7).trim(from: 0, to: drawn ? 1 : 0).stroke(Brand.green, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                        InkLine(lift: 5).trim(from: 0, to: drawn ? 1 : 0).stroke(Brand.green.opacity(0.55), style: StrokeStyle(lineWidth: 2.4, lineCap: .round)).padding(.horizontal, 14).offset(y: 5)
                    }.frame(height: 9).offset(y: 5).animation(.easeInOut(duration: 1).delay(0.35), value: drawn)
                }
            }.font(.plex(42, .bold)).accessibilityElement(children: .ignore).accessibilityLabel("ناشئ وناشئة")
            HStack(spacing: 8) {
                Leaf(turned: false).fill(Brand.green).frame(width: 9, height: 9)
                Text("بناء الشخصية").foregroundStyle(blue)
                Text("المسلمة").foregroundStyle(p.dark ? Brand.green : Brand.greenStrong)
                Leaf(turned: true).fill(blue).frame(width: 9, height: 9)
            }.font(.titleM)
        }
    }
}
/// Drawn from the right, as it is written.
private struct InkLine: Shape {
    let lift: CGFloat
    func path(in rect: CGRect) -> Path { var path = Path(); path.move(to: CGPoint(x: rect.maxX, y: rect.maxY)); path.addCurve(to: CGPoint(x: rect.minX, y: rect.maxY), control1: CGPoint(x: rect.minX + rect.width * 0.7, y: rect.maxY - lift), control2: CGPoint(x: rect.minX + rect.width * 0.34, y: rect.maxY - lift)); return path }
}
private struct Leaf: Shape {
    let turned: Bool
    func path(in rect: CGRect) -> Path {
        var path = Path(); let a = CGPoint(x: turned ? rect.minX : rect.maxX, y: rect.minY), b = CGPoint(x: turned ? rect.maxX : rect.minX, y: rect.maxY)
        path.move(to: a); path.addQuadCurve(to: b, control: CGPoint(x: a.x, y: b.y)); path.addQuadCurve(to: a, control: CGPoint(x: b.x, y: a.y)); path.closeSubpath()
        return path
    }
}
