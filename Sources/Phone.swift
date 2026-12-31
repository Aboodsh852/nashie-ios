import SwiftUI
import WidgetKit

// What this phone does for its owner by itself, from the answers it already has: the widget's card, the reminder, the
// news, and the portion kept for listening. Nothing here asks the server for anything new.

/// Who holds the phone, as the tabs they are given tell it.
enum Who: String { case student, parent, staff }
func whoOf(_ shell: J?) -> Who {
    let tabs = Set((shell?.a("tabs") ?? []).compactMap { $0.s("id") })
    return tabs.contains("mushaf") ? .student : tabs.contains("alerts") ? .parent : .staff
}
extension Session {
    var who: Who { whoOf(shell) }
    var girl: Bool { shell?.b("girl") ?? false }
}

/// What is said to a boy, and to whoever is not known to be a girl; and what is said to a girl.
@MainActor func speak(_ him: String, _ her: String) -> String { Session.shared.girl ? her : him }

/// Every answer passes here once, and everything kept from them goes when the account does.
@MainActor enum Keeper {
    static func saw(_ id: String, _ answer: J) {
        guard Session.shared.signedIn else { return }
        Glance.take(answer)
        News.note(answer)
        if let portion = plannedIn(answer) { Shelf.keep(portion) }
    }
    static func forget() {
        Glance.forget(); Remind.shared.forget(); News.forget()
        Marks.shared.clear(); Takes.shared.forget(); Shelf.forget(); Drafts.forget(); Unsent.words = [:]
        ReadDays.shared.clear(); DrawBook.shared.clear(); TurnClock.shared.clear()
        for key in ["found", "harvest-shared", "grove-seen"] { UserDefaults.standard.removeObject(forKey: key) }
        // The system may have kept the answers themselves.
        URLCache.shared.removeAllCachedResponses()
    }
}

/// Verses from one to another, as surah * 1000 + ayah, and who recites them.
struct Portion: Equatable { var from: Int; var to: Int; var reciter: Int = 6 }
/// The student's portion, read from «مصحفي» or from «اليوم».
func plannedIn(_ answer: J?) -> Portion? {
    guard let screen = answer?.o("screen") else { return nil }
    if let ctx = screen.o("mushaf") {
        guard let planned = ctx.o("planned"), let from = planned.i("from"), let to = planned.i("to"), from >= 1001, to >= from else { return nil }
        return Portion(from: from, to: to, reciter: ctx.i("reciter") ?? 6)
    }
    guard let action = screen.a("blocks").first(where: { $0.type == "steps" })?.o("primary")?.o("action"), action.type == "wird",
          let from = action.i("from"), let to = action.i("to"), from >= 1001, to >= from else { return nil }
    return Portion(from: from, to: to, reciter: action.i("reciter") ?? 6)
}

/* ——— The widget's card ——— */
@MainActor enum Glance {
    private static let shelf = "glance"
    /// The last card made. The reminder reads it too, so it is kept here even where the widget's own place is missing.
    static var last: GlanceCard? { UserDefaults.standard.data(forKey: shelf).flatMap { try? JSONDecoder().decode(GlanceCard.self, from: $0) } }
    static func take(_ answer: J) {
        guard let card = glanceCard(answer, day: dayStamp()), card != last else { return }
        UserDefaults.standard.set(try? JSONEncoder().encode(card), forKey: shelf)
        GlanceStore.write(card)
        WidgetCenter.shared.reloadAllTimelines()
        Remind.shared.plan()
    }
    static func forget() {
        UserDefaults.standard.removeObject(forKey: shelf)
        GlanceStore.write(nil)
        WidgetCenter.shared.reloadAllTimelines()
    }
}

/// The first screen of each role in a few words; nil for every other screen.
func glanceCard(_ answer: J, day: Int) -> GlanceCard? {
    guard let shell = answer.o("shell"), let screen = answer.o("screen"), screen.s("id") == shell.s("home") else { return nil }
    let blocks = screen.a("blocks"), who = whoOf(shell)
    var card = GlanceCard()
    card.role = who.rawValue; card.day = day
    switch who {
    case .student: studentCard(&card, blocks); card.girl = shell.b("girl")
    case .parent: parentCard(&card, blocks)
    case .staff: staffCard(&card, blocks)
    }
    return card
}
private func studentCard(_ card: inout GlanceCard, _ blocks: [J]) {
    guard let steps = blocks.first(where: { $0.type == "steps" }) else {
        card.eyebrow = "مقرّر اليوم"
        // He was heard today, and nothing is set after it.
        card.finished = blocks.contains { $0.type == "verdict" }
        return
    }
    let list = steps.a("steps"), ready = steps.s("ready") != nil
    card.eyebrow = steps.s("eyebrow") ?? "مقرّر اليوم"
    card.title = steps.s("title") ?? ""; card.portion = card.title
    card.all = list.count
    card.done = ready ? list.count : list.filter { $0.s("state") == "done" }.count
    // Every step is behind him, or he said that he read it at home.
    let read = steps.o("secondary")?.b("done") ?? false
    card.finished = ready || read || (card.all > 0 && card.done == card.all)
}
private func parentCard(_ card: inout GlanceCard, _ blocks: [J]) {
    let kids = blocks.first { $0.type == "kids" }?.a("items") ?? [], kid = kids.first { $0.b("selected") }
    let rows = blocks.flatMap { $0.a("rows") }
    let file = rows.first { $0.s("id") == "file" }?.s("title")
    let request = blocks.first { $0.type == "section" && ($0.s("title") ?? "").hasPrefix("طلب ") }?.s("title")
    card.title = kid?.s("name") ?? file?.replacingOccurrences(of: "ملف ", with: "") ?? request?.replacingOccurrences(of: "طلب ", with: "") ?? ""
    card.girl = kid?.b("girl") ?? (rows.first { $0.s("id") == "leave" }?.s("sub") ?? "").contains("تحضر")
    let items = blocks.filter { $0.type == "stats" }.flatMap { $0.a("items") }
    if let came = items.first(where: { $0.s("label") == "الحضور" })?.s("value") {
        let report = items.first { $0.s("label") == "اليوم" }?.s("value") ?? "—"
        card.came = came; card.report = report == "—" ? "لم يصل بعد" : report
    } else if let stage = blocks.first(where: { $0.type == "stages" })?.a("items").first(where: { $0.s("state") == "now" })?.s("label") { card.say = stage }
    else if file != nil { card.say = "لا لقاء اليوم" }
    else { card.say = blocks.first { $0.type == "empty" }?.s("title") ?? "" }
    // One child's portion is named; of several, whichever happens to be open would mislead.
    if kids.count < 2 {
        card.portion = blocks.compactMap { $0.o("action")?.o("action") }.first { $0.type == "recite" }?.o("target")?.s("label") ?? ""
        // The day's report is here, and nothing is left to be heard at home. Of several children one screen speaks for one alone.
        card.finished = card.portion.isEmpty && blocks.contains { $0.type == "verdict" }
    }
}
private func staffCard(_ card: inout GlanceCard, _ blocks: [J]) {
    // On a day with no sitting the counts are already the next one's: nobody is late for it.
    let note = blocks.first { $0.type == "note" }?.s("title") ?? ""
    if note.hasPrefix("اللقاء القادم") { card.say = note; return }
    if let next = blocks.first(where: { $0.type == "steps" }) {
        card.eyebrow = next.s("eyebrow") ?? ""; card.title = next.s("title") ?? ""; card.say = next.s("say") ?? ""
    } else {
        let empty = blocks.first { $0.type == "empty" }?.s("title") ?? ""
        card.say = note.isEmpty ? empty : note
    }
    let items = blocks.filter { $0.type == "stats" }.flatMap { $0.a("items") }
    if let came = items.first(where: { ["حضر", "حضر اليوم"].contains($0.s("label") ?? "") }), let all = numberIn(came.s("of")) {
        card.all = all; card.done = numberIn(came.s("value")) ?? 0
    } else if card.title.isEmpty && card.say.isEmpty { card.say = "لا لقاء اليوم" }
}

/* ——— «من هاتفك» ——— */
/// What belongs to this phone alone, on the account's page: a line for each, and only what this account can use.
struct PhoneCard: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @AppStorage("larger") private var larger = false
    let perform: (J?) -> Void
    @State private var harvest: Harvest?
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            SheetHead(title: "من هاتفك", gap: 6).padding(.bottom, 4)
            link("bell", "التذكير", reminding, "remind")
            if session.who == .student { link("voice", session.girl ? "سجّلي واسمعي نفسكِ" : "سجّل واسمع نفسك", session.girl ? "تلاوتكِ بجانب صوت القارئ" : "تلاوتك بجانب صوت القارئ", "voice") }
            link("find", session.girl ? "ابحثي في القرآن" : "ابحث في القرآن", "كلمةٌ من آية، ولو بلا إنترنت", "find")
            if let harvest { link("harvest", harvestTitle(harvest), harvest.own ? "صفحةً صفحة، ثم صورةٌ تُشارَك" : "أرقامٌ قليلة، ثم صورةٌ تُشارَك", "harvest") }
            Toggle(isOn: $larger) { face("text", "الخطّ الأكبر", "") }.tint(Brand.green).padding(.vertical, 10).frame(minHeight: 68).modifier(RowLine(last: false)).accessibilityIdentifier("phone-larger")
            VStack(alignment: .leading, spacing: 10) { face("settings", "مظهر التطبيق", ""); LookBar() }.padding(.vertical, 12)
        }.task { harvest = await harvestNow() }
    }
    private var reminding: String {
        let on = Remind.shared.on, news = session.who != .student && News.on
        if on && news { return "مفعّل، ويخبرك بالجديد" }
        return on ? "مفعّل" : news ? "يخبرك بالجديد" : "موقوف"
    }
    private func face(_ icon: String, _ title: String, _ sub: String) -> some View {
        HStack(spacing: 14) {
            RowIcon(icon: icon, green: false)
            VStack(alignment: .leading, spacing: 0) { Said(title, 16, 25, .bold).foregroundStyle(p.head); if !sub.isEmpty { Said(sub, 14, 22).foregroundStyle(p.muted) } }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
        }
    }
    private func link(_ icon: String, _ title: String, _ sub: String, _ type: String) -> some View {
        Button { perform(J(["type": type])) } label: {
            HStack(spacing: 12) { face(icon, title, sub); Chevron() }.padding(.vertical, 10).frame(minHeight: 68).contentShape(Rectangle()).modifier(RowLine(last: false))
        }.buttonStyle(Press()).accessibilityIdentifier("phone-" + type)
    }
}

/* ——— «الحساب» ——— */
/// Whose it is, under his figure; what is his to change; and last, in small words, what binds and what cannot be undone.
struct AccountPage: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let low: Low; let perform: (J?) -> Void
    private var name: String { low.whose?.s("title") ?? session.shell?.s("name") ?? "" }
    private var line: String { [low.whose?.s("text"), low.whose?.s("pill"), low.whose?.s("eyebrow")].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · ") }
    var body: some View {
        VStack(spacing: 0) {
            VStack(spacing: 0) { Said(name, 28, 40, .bold).foregroundStyle(p.head); if !line.isEmpty { Said(line, 15, 24).foregroundStyle(p.muted) } }
                .multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.bottom, 14).accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
            PageBlocks(blocks: low.page, perform: perform)
            SmallWords(items: low.end, perform: perform).padding(.top, 22)
        }
    }
}
private struct SmallWords: View {
    @Environment(\.palette) private var p
    let items: [J]; let perform: (J?) -> Void
    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 0) { ForEach(Array(items.enumerated()), id: \.offset) { at, one in if at > 0 { Text("·").font(.plex(14)).foregroundStyle(p.muted).accessibilityHidden(true) }; word(one) } }
            VStack(spacing: 0) { ForEach(Array(items.enumerated()), id: \.offset) { _, one in word(one) } }
        }.frame(maxWidth: .infinity)
    }
    private func word(_ one: J) -> some View {
        Button { perform(one.o("action")) } label: { Text(one.s("label") ?? "").font(.plex(14, .medium)).foregroundStyle(p.muted).fixedSize().padding(.horizontal, 12).frame(minHeight: 44).contentShape(Rectangle()) }.buttonStyle(Press())
    }
}
