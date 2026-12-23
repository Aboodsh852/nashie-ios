import SwiftUI

@main struct NashieApp: App {
    @StateObject private var session = Session.shared
    var body: some Scene { WindowGroup { Root().environmentObject(session) } }
}

struct Root: View {
    @EnvironmentObject fileprivate var session: Session
    @Environment(\.colorScheme) private var scheme
    @AppStorage("look") private var look = "auto"
    var body: some View {
        let dark = look == "dark" || (look != "light" && scheme == .dark)
        let palette = dark ? Palette.night : Palette.day
        ZStack(alignment: .bottom) {
            palette.paper.ignoresSafeArea()
            Group { inside }.transition(.opacity)
            StarBurst(count: session.cheers).ignoresSafeArea().allowsHitTesting(false)
            if let toast = session.toast {
                Text(toast).font(.titleS).foregroundStyle(.white).padding(.horizontal, 18).padding(.vertical, 12).background(Brand.navy, in: RoundedRectangle(cornerRadius: 16, style: .continuous)).padding(.bottom, 92).transition(.move(edge: .bottom).combined(with: .opacity))
            }
            if !session.online {
                VStack { Label("بلا اتصال؛ تعمل على آخر ما حُفظ", systemImage: "icloud.slash").font(.labelM).foregroundStyle(.white).padding(.horizontal, 14).padding(.vertical, 7).background(Brand.navy, in: Capsule()); Spacer() }.padding(.top, 6).transition(.move(edge: .top))
            }
        }
        .animation(.spring(response: 0.35, dampingFraction: 0.82), value: session.toast)
        .animation(.easeInOut(duration: 0.3), value: session.signedIn)
        .animation(.easeInOut, value: session.online)
        .environment(\.palette, palette)
        .preferredColorScheme(look == "dark" ? .dark : look == "light" ? .light : nil)
        .environment(\.layoutDirection, .rightToLeft)
        .environment(\.locale, Locale(identifier: "ar"))
        .tint(palette.accent)
        .onChange(of: session.online) { _, online in if online { Task { await session.flushOutbox() } } }
    }
}

extension Root {
    @ViewBuilder fileprivate var inside: some View {
        #if DEBUG
        if Tour.on { TourView() } else if session.signedIn, ProcessInfo.processInfo.environment["NASHIE_DOOR"] == nil { Shell() } else { SignIn() }
        #else
        if session.signedIn { Shell() } else { SignIn() }
        #endif
    }
}

struct SignIn: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @State private var number = ""; @State private var password = ""; @State private var busy = false; @State private var error: String?; @State private var risen = false
    var body: some View {
        // The deep field with the logo, and the form as a card that rises over its edge.
        ScrollView {
            VStack(spacing: 0) {
                VStack(spacing: 2) {
                    NashieMark(size: 82).frame(width: 118, height: 118).background(.white, in: RoundedRectangle(cornerRadius: 36, style: .continuous)).scaleEffect(risen ? 1 : 0.8).opacity(risen ? 1 : 0).padding(.bottom, 16)
                    Text("ناشئ وناشئة").font(.display).foregroundStyle(.white)
                    Text("بناء الشخصية المسلمة").font(.titleM).foregroundStyle(Brand.green)
                }
                .frame(maxWidth: .infinity).padding(.top, 110).padding(.bottom, 88)
                .background { ZStack { heroFill; Lattice() }.clipShape(UnevenRoundedRectangle(bottomLeadingRadius: 40, bottomTrailingRadius: 40, style: .continuous)) }
                form.offset(y: risen ? -56 : 4).opacity(risen ? 1 : 0)
                Text("نسيت كلمة المرور؟ تعيدها لك الإدارة، ويضع وليّ الأمر رمز ابنه من حسابه.").font(.small).foregroundStyle(p.muted).multilineTextAlignment(.center).padding(.horizontal, 34).offset(y: -36)
            }
        }
        .ignoresSafeArea(edges: .top).background(BrandPage()).scrollBounceBehavior(.basedOnSize)
        .onAppear { withAnimation(.spring(response: 0.7, dampingFraction: 0.78)) { risen = true } }
    }
    private var form: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("الدخول إلى حسابك").font(.headline2).foregroundStyle(p.head)
            Text("بابٌ واحد للأهل والطلاب وفريق البرنامج").font(.body2).foregroundStyle(p.muted).padding(.bottom, 16)
            InputField(label: "رقم الدخول", text: $number, keyboard: .numberPad).accessibilityIdentifier("number")
            Text("الأهل والطلاب: رقم الطالب الأكاديمي").font(.small).foregroundStyle(p.muted).padding(.leading, 6).padding(.top, 5).padding(.bottom, 12)
            InputField(label: "كلمة المرور أو الرمز", text: $password, secret: true).accessibilityIdentifier("password")
            if let error { Text(error).font(.titleS).foregroundStyle(p.accent).frame(maxWidth: .infinity, alignment: .leading).padding(12).background(p.accentSoft, in: RoundedRectangle(cornerRadius: 14, style: .continuous)).padding(.top, 12) }
            BrandButton(label: busy ? "لحظة…" : "دخول", enabled: !busy && !number.isEmpty && !password.isEmpty) { submit() }.padding(.top, 18)
        }
        .padding(20).background(p.card, in: RoundedRectangle(cornerRadius: 28, style: .continuous)).shadow(color: Brand.navy.opacity(p.dark ? 0 : 0.14), radius: 16, y: 8)
        .frame(maxWidth: 480).padding(.horizontal, 20)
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
    var body: some View {
        HStack {
            Group {
                if secret && !shown { SecureField(label, text: $text) }
                else if multiline { TextField(label, text: $text, axis: .vertical).lineLimit(3...6) }
                else { TextField(label, text: $text).keyboardType(keyboard) }
            }.font(.plex(15)).foregroundStyle(p.ink).textInputAutocapitalization(.never).autocorrectionDisabled()
            if secret { Button { shown.toggle() } label: { Image(systemName: shown ? "eye.slash" : "eye").foregroundStyle(p.muted) }.accessibilityLabel(shown ? "إخفاء" : "إظهار") }
        }.padding(16).background(p.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(p.line))
    }
}

/// The tabs, each with its own navigation stack.
struct Shell: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @State private var tab = ""
    @State private var loaded = false
    var body: some View {
        Group {
            if let shell = session.shell, !shell.a("tabs").isEmpty {
                let tabs = shell.a("tabs")
                let current = tab.isEmpty ? (shell.s("home") ?? "") : tab
                TabView(selection: Binding(get: { current }, set: { tab = $0 })) {
                    ForEach(tabs) { item in
                        NavigationStack { ScreenView(route: Route(id: item.s("id") ?? ""), isRoot: true, selectTab: { tab = $0 }) }
                            .toolbar(.hidden, for: .tabBar)
                            .tag(item.s("id") ?? "")
                    }
                }
                .safeAreaInset(edge: .bottom, spacing: 0) { if !session.alone { Dock(tabs: tabs, active: current) { tab = $0 }.transition(.move(edge: .bottom).combined(with: .opacity)) } }
                .animation(.easeInOut(duration: 0.25), value: session.alone)
            } else { ProgressView().tint(p.accent).task { session.restoreShell(); _ = try? await session.screen("home", params: [:]) } }
        }
    }
}

struct Route: Hashable {
    let id: String; var title: String? = nil; var params: [String: String] = [:]
    var kind = "screen"; var native: NativeBox? = nil
}
final class NativeBox: Hashable { let value: J; init(_ value: J) { self.value = value }; static func == (a: NativeBox, b: NativeBox) -> Bool { a === b }; func hash(into h: inout Hasher) { h.combine(ObjectIdentifier(self)) } }
