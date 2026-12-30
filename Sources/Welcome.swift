import SwiftUI

/// The first opening ever, before the door: three pages, a drawing and one short line on each. Once only.
struct Welcome: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let done: () -> Void
    @State private var at = 0
    private struct Leaflet: Identifiable { let id: Int; let art: String; let title: String; let text: String }
    // Nobody has said yet whether a boy or a girl holds the phone.
    private let pages: [Leaflet] = [
        Leaflet(id: 0, art: "halaqa", title: "حلقةٌ وصحبة", text: "معلّمٌ ورفاقٌ يجتمعون على كتاب الله."),
        Leaflet(id: 1, art: "welcome-quran", title: "مصحفٌ يعرف وِردك", text: "يفتح على مقرّرك، وتسمعه وتختبر نفسك فيه."),
        Leaflet(id: 2, art: "welcome-family", title: "والأهل معك خطوةً خطوة", text: "يرون تقدّمك، ويسمعون لك في البيت."),
    ]
    private var last: Bool { at >= pages.count - 1 }
    var body: some View {
        VStack(spacing: 0) {
            HStack {
                // The mark's own blue is lost on the night's paper: there it stands on white, as in the bar of every screen.
                NashieMark(size: p.dark ? 28 : 36).frame(width: 42, height: 42).background(p.dark ? Color.white : .clear, in: Circle())
                Spacer()
                if !last { Button(action: done) { Text("تخطَّ").font(.titleS).foregroundStyle(p.muted).padding(.horizontal, 14).frame(minHeight: 44).contentShape(Rectangle()) }.buttonStyle(Press()) }
            }.frame(minHeight: 48).padding(.horizontal, 22).padding(.top, 8)
            TabView(selection: $at) { ForEach(pages) { one in leaf(one).tag(one.id) } }.tabViewStyle(.page(indexDisplayMode: .never))
            dots.padding(.bottom, 20)
            BrandButton(label: last ? "ابدأ" : "التالي") { if last { done() } else { withAnimation(still ? nil : .easeInOut(duration: 0.3)) { at += 1 } } }
                .accessibilityIdentifier("welcome-next").frame(maxWidth: 460).padding(.horizontal, 22).padding(.bottom, 14)
        }
        .background(BrandPage())
    }
    /// The page scrolls when the letters are large; the drawing never pushes the words out.
    private func leaf(_ one: Leaflet) -> some View {
        GeometryReader { geo in
            ScrollView {
                VStack(spacing: 0) {
                    ArtGround(name: one.art, height: min(330, max(120, geo.size.height * 0.52)), round: 34)
                    Text(one.title).font(.display).foregroundStyle(p.head).padding(.top, 26).accessibilityAddTraits(.isHeader)
                    Text(one.text).font(.plex(17)).foregroundStyle(p.muted).padding(.top, 6)
                }
                .multilineTextAlignment(.center).padding(.horizontal, 26).padding(.vertical, 12).frame(maxWidth: .infinity, minHeight: geo.size.height)
            }.scrollBounceBehavior(.basedOnSize)
        }
    }
    private var dots: some View {
        HStack(spacing: 7) { ForEach(pages) { one in Capsule().fill(one.id == at ? Brand.greenStrong : p.line).frame(width: one.id == at ? 24 : 8, height: 8) } }
            .animation(.easeOut(duration: 0.25), value: at).accessibilityElement(children: .ignore).accessibilityLabel("الصفحة \(ar(at + 1)) من \(ar(pages.count))")
    }
}
