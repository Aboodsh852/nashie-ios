import SwiftUI

// «حصادي»: what was gathered, a number at a time inside a slow ring, turned by touch, and a last page that is shared as a
// picture. Every number is read from the blocks the server already sent; one that is not there has no page.

struct HarvestPage: Identifiable {
    let id: String
    /// What it is about, over the ring.
    let title: String
    /// The number, or the rank's name.
    let big: String
    /// The counted word under it.
    var unit: String = ""
    var sub: String = ""
    var icon: String
    /// How much of the ring is filled.
    var share: Double = 1
}
struct Harvest: Identifiable {
    let id = UUID()
    let name: String, girl: Bool
    /// The student's own, or a child's opened by a parent.
    let own: Bool
    let pages: [HarvestPage]
}

/// «١٤٦ ثمرة» is 146, and «وسامان», said without a digit, is two.
func countIn(_ text: String?) -> Int? {
    guard let text, !text.isEmpty else { return nil }
    let digits = latin(text).filter { $0.isASCII && $0.isNumber }
    if let n = Int(digits) { return n }
    if text.contains("واحد") { return 1 }
    return text.split(separator: " ").first?.hasSuffix("ان") == true ? 2 : nil
}
/// The harvest that a screen holds: the student's garden, or a child's file. Nil when it has fewer than two numbers.
func harvestOf(_ screen: J?) -> Harvest? {
    guard let screen else { return nil }
    let blocks = screen.a("blocks")
    if let garden = blocks.first(where: { $0.type == "garden" }) { return gardenHarvest(garden, blocks) }
    if screen.s("id") == "file" { return fileHarvest(screen.s("title") ?? "", blocks) }
    return nil
}
private func whole(_ pages: [HarvestPage], _ name: String, _ girl: Bool, own: Bool) -> Harvest? { pages.count < 2 ? nil : Harvest(name: name, girl: girl, own: own, pages: pages) }
/// «٤ أجزاء», and what is held of the one after them.
private func juzPage(_ juz: Int, _ part: Double, _ title: String) -> HarvestPage? {
    let more = Int((min(1, max(0, part)) * 100).rounded())
    if juz <= 0 { return more > 0 ? HarvestPage(id: "juz", title: title, big: rtl(ar(more) + "٪"), unit: "من الجزء الأوّل", icon: "mushaf", share: part) : nil }
    let next = juz < 30 && more > 0 ? rtl("و\(ar(more))٪ من الجزء الذي بعده") : ""
    return HarvestPage(id: "juz", title: title, big: ar(min(30, juz)), unit: countedWord(juz, "جزء", "جزآن", "أجزاء", "جزءاً"), sub: next, icon: "mushaf", share: (Double(juz) + part) / 30)
}
private func gardenHarvest(_ garden: J, _ blocks: [J]) -> Harvest? {
    let girl = garden.b("girl")
    var pages: [HarvestPage] = []
    if let juz = garden.i("juz"), let page = juzPage(juz, garden.d("part") ?? 0, girl ? "حفظتِ من القرآن" : "حفظتَ من القرآن") { pages.append(page) }
    if let fruits = countIn(garden.s("wallet")), fruits > 0 { pages.append(HarvestPage(id: "fruits", title: girl ? "ثماركِ" : "ثمارك", big: ar(fruits), unit: countedWord(fruits, "ثمرة", "ثمرتان", "ثمرات", "ثمرةً"), sub: girl ? "في رصيدكِ الآن" : "في رصيدك الآن", icon: "fruit")) }
    let medals = blocks.flatMap { $0.a("rows") }.first { $0.s("id") == "medals" }
    if let n = countIn(medals?.s("sub")), n > 0 { pages.append(HarvestPage(id: "medals", title: girl ? "أوسمتكِ" : "أوسمتك", big: ar(n), unit: countedWord(n, "وسام", "وسامان", "أوسمة", "وساماً"), sub: girl ? "نلتِها بعملكِ" : "نلتَها بعملك", icon: "medal")) }
    if let rank = garden.s("rank"), !rank.isEmpty { pages.append(HarvestPage(id: "rank", title: girl ? "رتبتكِ" : "رتبتك", big: rank, sub: garden.s("toNext").map { "بقي " + $0 } ?? garden.s("rankLine") ?? "", icon: "garden", share: garden.d("share") ?? 1)) }
    return whole(pages, garden.s("name") ?? "", girl, own: true)
}
private func fileHarvest(_ title: String, _ blocks: [J]) -> Harvest? {
    let rows = blocks.flatMap { $0.a("rows") }, items = blocks.filter { $0.type == "stats" }.flatMap { $0.a("items") }
    let kid = blocks.first { $0.type == "kids" }?.a("items").first { $0.b("selected") }
    let name = title.hasPrefix("ملف ") ? String(title.dropFirst(4)) : kid?.s("name") ?? ""
    let girl = kid?.b("girl") ?? rows.contains { ($0.s("sub") ?? "").contains("تدخل به") }
    func stat(_ label: String) -> Int? { countIn(items.first { $0.s("label") == label }?.s("value")) }
    var pages: [HarvestPage] = []
    let meter = blocks.first { $0.type == "meter" && ($0.s("label") ?? "").hasPrefix("نحو الجزء") }
    let part = (meter?.d("value") ?? 0) / max(1, meter?.d("max") ?? 100)
    if let juz = stat("الأجزاء"), let page = juzPage(juz, part, girl ? "حفظت من القرآن" : "حفظ من القرآن") { pages.append(page) }
    if let came = stat("الحضور"), came > 0 { pages.append(HarvestPage(id: "came", title: girl ? "حضورها" : "حضوره", big: rtl(ar(came) + "٪"), sub: "من لقاءات الحلقة", icon: "calendar", share: Double(came) / 100)) }
    if let mean = stat("المتوسط"), mean > 0 { pages.append(HarvestPage(id: "mean", title: girl ? "متوسّط درجاتها" : "متوسّط درجاته", big: ar(mean), sub: "من ١٠٠", icon: "notebook", share: Double(mean) / 100)) }
    if let run = stat("السلسلة"), run > 0 { pages.append(HarvestPage(id: "run", title: "بلا انقطاع", big: ar(run), unit: countedWord(run, "لقاءٌ واحد", "لقاءان متتاليان", "لقاءاتٍ متتالية", "لقاءً متتالياً"), icon: "check")) }
    return whole(pages, name, girl, own: false)
}
/// The row that opens it, at the end of the garden's sheet or of the child's file.
func withHarvest(_ screen: J, _ blocks: [J]) -> [J] {
    guard let harvest = harvestOf(screen) else { return blocks }
    let sub: String
    if harvest.own { sub = harvest.girl ? "ما جمعتِه، صفحةً صفحة" : "ما جمعتَه، صفحةً صفحة" } else { sub = harvest.girl ? "أجزاؤها وحضورها، صفحةً صفحة" : "أجزاؤه وحضوره، صفحةً صفحة" }
    let row: [String: Any] = ["id": "harvest", "title": harvestTitle(harvest), "sub": sub, "icon": "harvest", "tone": "green", "action": ["type": "harvest"] as [String: Any]]
    return blocks + [J(["type": "rows", "rows": [row]])]
}
func harvestTitle(_ harvest: Harvest) -> String { harvest.own ? "حصادي" : harvest.name.isEmpty ? "حصاده" : "حصاد " + harvest.name }
/// For whoever asks for it from the account: the kept screen, or one fetched now.
@MainActor func harvestNow() async -> Harvest? {
    let session = Session.shared, who = session.who
    if who == .staff { return nil }
    let id = who == .student ? "garden" : "file"
    var params: [String: String] = [:]
    if who == .parent, let child = session.chosen["student"] { params["student"] = child }
    if let kept = session.cached(Session.key(id, params)) { return harvestOf(kept.o("screen")) }
    let answer = try? await session.screen(id, params: params)
    return harvestOf(answer?.o("screen"))
}

/* ——— The book ——— */
struct HarvestBook: View {
    @EnvironmentObject private var session: Session
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var still
    let harvest: Harvest
    @State var at = 0
    @State private var asking = false
    private var last: Bool { at >= harvest.pages.count }
    private var arriving: AnyTransition { still ? AnyTransition.opacity : AnyTransition.asymmetric(insertion: AnyTransition.opacity.combined(with: .offset(y: 34)), removal: .opacity) }
    var body: some View {
        ZStack {
            heroFill.ignoresSafeArea()
            VStack(spacing: 0) {
                head
                ZStack {
                    if last { end } else { turning(HarvestFace(page: harvest.pages[at], hint: at > 0 ? "" : harvest.own && harvest.girl ? "المسي لتقلبي الصفحة" : "المس لتقلب الصفحة")) }
                }
                .id(at).transition(arriving)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .frame(maxWidth: 620)
        }
        .overlay(alignment: .bottom) { ToastView().padding(.bottom, 24) }
        .foregroundStyle(.white).environment(\.layoutDirection, .rightToLeft)
        .alert("مشاركة الصورة", isPresented: $asking) {
            Button(hers ? "شاركيها" : "شاركها") { UserDefaults.standard.set(true, forKey: "harvest-shared"); share() }
            Button("تراجع", role: .cancel) {}
        } message: { Text(question) }
    }
    /// A girl who opened her own.
    private var hers: Bool { harvest.own && harvest.girl }
    /// Before the first picture leaves the phone, what is on it is said.
    private var question: String {
        if harvest.own { return hers ? "الصورة فيها اسمكِ الأوّل وأرقامكِ. شاركيها مع أهلكِ." : "الصورة فيها اسمك الأوّل وأرقامك. شاركها مع أهلك." }
        return harvest.girl ? "الصورة فيها اسم ابنتك الأوّل وأرقامها. أشاركها؟" : "الصورة فيها اسم ابنك الأوّل وأرقامه. أشاركها؟"
    }
    private var head: some View {
        HStack(spacing: 10) {
            HStack(spacing: 6) { ForEach(0...harvest.pages.count, id: \.self) { n in Capsule().fill(n <= at ? Brand.green : Color.white.opacity(0.22)).frame(height: 5) } }.accessibilityHidden(true)
            Button { dismiss() } label: { Image(systemName: "xmark").font(.system(size: 16, weight: .semibold)).frame(width: 44, height: 44).background(Color.white.opacity(0.14), in: Circle()) }.buttonStyle(Press()).accessibilityLabel(hers ? "أغلقي" : "أغلق").accessibilityIdentifier("harvest-close")
        }.padding(.horizontal, 20).padding(.top, 8)
    }
    /// The right third goes back, the rest goes on. A finger that only rested on the page does not turn it when it is lifted.
    private var touch: some View {
        GeometryReader { geo in
            Color.clear.contentShape(Rectangle())
                .onTapGesture { spot in move(spot.x > geo.size.width * 0.68 && at > 0 ? -1 : 1) }
                .onLongPressGesture(minimumDuration: 0.5) {}
        }.environment(\.layoutDirection, .leftToRight).accessibilityHidden(true)
    }
    private func turning(_ face: HarvestFace) -> some View {
        face.contentShape(Rectangle())
            .overlay { touch }
            .accessibilityElement(children: .combine).accessibilityAddTraits(.isButton).accessibilityHint("لمستان للصفحة التالية")
            .accessibilityAction { move(1) }.accessibilityAction(named: "الصفحة السابقة") { move(-1) }.accessibilityIdentifier("harvest-page")
    }
    private func move(_ by: Int) {
        let next = min(harvest.pages.count, max(0, at + by))
        if next == at { return }
        UISelectionFeedbackGenerator().selectionChanged()
        withAnimation(.easeOut(duration: still ? 0.15 : 0.4)) { at = next }
    }
    private var end: some View {
        ScrollView {
            VStack(spacing: 14) {
                HarvestPaper(harvest: harvest, round: 30)
                BrandButton(label: hers ? "شاركيها صورةً" : "شاركها صورةً", icon: "send", style: "light") { if UserDefaults.standard.bool(forKey: "harvest-shared") { share() } else { asking = true } }
                Button { withAnimation { at = 0 } } label: { Text("من أوّلها").font(.titleM).foregroundStyle(.white).frame(maxWidth: .infinity, minHeight: 48) }.buttonStyle(Press())
            }.padding(.horizontal, 24).padding(.vertical, 18)
        }.scrollBounceBehavior(.basedOnSize)
    }
    private func share() {
        let drawing = ImageRenderer(content: HarvestPaper(harvest: harvest, round: 0).frame(width: 380).environment(\.layoutDirection, .rightToLeft).dynamicTypeSize(.large))
        drawing.scale = 3
        guard let picture = drawing.uiImage, let front = frontController() else { session.say(hers ? "تعذّر رسم الصورة. أعيدي المحاولة." : "تعذّر رسم الصورة. أعد المحاولة."); return }
        let sheet = UIActivityViewController(activityItems: [picture], applicationActivities: nil)
        // On an iPad it hangs from a point; here, the middle of the page.
        sheet.popoverPresentationController?.sourceView = front.view
        sheet.popoverPresentationController?.sourceRect = CGRect(x: front.view.bounds.midX, y: front.view.bounds.midY, width: 1, height: 1)
        front.present(sheet, animated: true)
    }
}
/// Whatever is in front now: the sheet above, if one is open.
@MainActor func frontController() -> UIViewController? {
    let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
    var front = scenes.compactMap { $0.keyWindow }.first?.rootViewController
    while let next = front?.presentedViewController { front = next }
    return front
}

private struct HarvestFace: View {
    @Environment(\.accessibilityReduceMotion) private var still
    let page: HarvestPage
    let hint: String
    @State private var shown: Double = 0
    var body: some View {
        VStack(spacing: 18) {
            Spacer(minLength: 0)
            Image(systemName: symbol(page.icon)).font(.system(size: 30, weight: .medium)).foregroundStyle(Brand.green).frame(width: 68, height: 68).background(Color.white.opacity(0.12), in: RoundedRectangle(cornerRadius: 23, style: .continuous))
            Text(page.title).font(.headline2)
            ring
            Text(page.sub.isEmpty ? " " : page.sub).font(.title2b).foregroundStyle(Brand.blue100)
            Spacer(minLength: 0)
            Text(hint.isEmpty ? " " : hint).font(.titleS).foregroundStyle(Brand.blue200).padding(.bottom, 18)
        }
        .multilineTextAlignment(.center).padding(.horizontal, 24).frame(maxWidth: .infinity, maxHeight: .infinity)
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .onAppear { if still { shown = page.share } else { withAnimation(.easeInOut(duration: 1.8)) { shown = page.share } } }
    }
    /// It fills slowly, as the hand writes: from the top towards the left.
    private var ring: some View {
        ZStack {
            Circle().stroke(Color.white.opacity(0.16), lineWidth: 13)
            Circle().trim(from: 0, to: CGFloat(min(1, max(0, shown)))).stroke(Brand.green, style: StrokeStyle(lineWidth: 13, lineCap: .round)).modifier(FromTheTop())
            VStack(spacing: 0) {
                Text(page.big).font(.custom("IBMPlexSansArabic-Bold", fixedSize: page.big.count > 4 ? 46 : 78)).lineLimit(1).minimumScaleFactor(0.5)
                if !page.unit.isEmpty { Text(page.unit).font(.custom("IBMPlexSansArabic-Bold", fixedSize: 20)).foregroundStyle(Brand.green200).lineLimit(2).minimumScaleFactor(0.7) }
            }.padding(34)
        }.frame(width: 256, height: 256)
    }
}
/// The picture itself: the first name, the programme's name and the numbers, and nothing else.
private struct HarvestPaper: View {
    let harvest: Harvest; let round: CGFloat
    var body: some View {
        VStack(spacing: 12) {
            HStack(spacing: 10) {
                NashieMark(size: 34).padding(7).background(.white, in: Circle())
                Text("ناشئ وناشئة").font(.title2b).foregroundStyle(.white)
                Spacer(minLength: 0)
            }
            Art(artFor("student-boy", girl: harvest.girl)).frame(height: 128).padding(.horizontal, 26).padding(.top, 12).frame(maxWidth: .infinity)
                .background(Brand.blue50, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
            Text(harvest.name.isEmpty ? "الحصاد" : "حصاد " + harvest.name).font(.display).foregroundStyle(.white).lineLimit(1).minimumScaleFactor(0.6)
            ForEach(harvest.pages) { page in line(page) }
            Text("بناء الشخصية المسلمة").font(.titleS).foregroundStyle(Brand.green).padding(.top, 2)
        }
        .padding(20).frame(maxWidth: .infinity)
        .background(LinearGradient(colors: [Brand.blueDeep, Brand.blueStrong], startPoint: .top, endPoint: .bottom), in: RoundedRectangle(cornerRadius: round, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: round, style: .continuous).stroke(.white.opacity(round > 0 ? 0.18 : 0)))
    }
    private func line(_ page: HarvestPage) -> some View {
        HStack(spacing: 10) {
            Image(systemName: symbol(page.icon)).font(.system(size: 16, weight: .medium)).foregroundStyle(Brand.green).frame(width: 24)
            Text(named(page)).font(.titleS).foregroundStyle(Brand.blue100).frame(maxWidth: .infinity, alignment: .leading)
            Text(page.big).font(.title2b).foregroundStyle(.white).lineLimit(1).minimumScaleFactor(0.6)
        }.padding(.horizontal, 14).padding(.vertical, 10).background(Color.white.opacity(0.1), in: RoundedRectangle(cornerRadius: 16, style: .continuous)).accessibilityElement(children: .combine)
    }
    /// Read by others, so it is said of him, not to him.
    private func named(_ page: HarvestPage) -> String {
        switch page.id {
        case "juz": return page.unit.hasPrefix("من") ? "محفوظ الجزء الأوّل" : "الأجزاء المحفوظة"
        case "fruits": return "الثمار"
        case "medals": return "الأوسمة"
        case "rank": return "الرتبة"
        case "came": return "الحضور"
        case "mean": return "المتوسّط"
        default: return "لقاءاتٌ متتالية"
        }
    }
}
