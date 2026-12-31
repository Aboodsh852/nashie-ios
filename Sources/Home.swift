import SwiftUI

// The four homes: the student's, the parent's, the teacher's and the administration's. Each is read from the very blocks the
// server sends; the sky says what is now, and the sheet holds the rest in a few quiet parts. A block that a home does not
// know is drawn at its foot by the present component, so that nothing the server adds is ever lost.

enum HomeKind { case student, parent, teacher, admin }
/// Which home this screen is; nil for every other screen.
func homeKind(_ id: String, _ shell: J?) -> HomeKind? {
    guard let shell, id == shell.s("home") else { return nil }
    switch whoOf(shell) {
    case .student: return .student
    case .parent: return .parent
    case .staff: return shell.a("tabs").contains { $0.s("id") == "applications" } ? .admin : .teacher
    }
}
/// What a home may ask of the screen that holds it.
struct Reach {
    let perform: (J?) -> Void
    let setParam: (String, String) -> Void
    let reload: () async -> Void
    let account: () -> Void
    func tab(_ id: String) { perform(J(["type": "tab", "id": id])) }
}

/* ——— The blocks, taken one by one ——— */
/// A heading, and the list right under it.
struct Chapter { let head: J; let block: J?; var rows: [J] { block?.a("rows") ?? [] } }
struct Parts {
    private(set) var left: [J]
    init(_ blocks: [J]) { left = blocks }
    mutating func take(_ type: String, _ fits: (J) -> Bool = { _ in true }) -> J? {
        guard let at = left.firstIndex(where: { $0.type == type && fits($0) }) else { return nil }
        return left.remove(at: at)
    }
    mutating func all(_ type: String) -> [J] {
        let found: [J] = left.filter { $0.type == type }
        left.removeAll { $0.type == type }
        return found
    }
    mutating func chapter(_ fits: (String) -> Bool) -> Chapter? {
        guard let at = left.firstIndex(where: { $0.type == "section" && fits($0.s("title") ?? "") }) else { return nil }
        let head: J = left.remove(at: at)
        guard left.indices.contains(at), left[at].type == "rows" else { return Chapter(head: head, block: nil) }
        return Chapter(head: head, block: left.remove(at: at))
    }
    mutating func chapter(_ title: String) -> Chapter? { chapter { $0 == title } }
    /// One row out of whichever list holds it; its neighbours stay where they are.
    mutating func row(_ id: String) -> J? {
        for at in left.indices where left[at].type == "rows" {
            guard let found = left[at].a("rows").first(where: { $0.s("id") == id }) else { continue }
            var raw = left[at].raw
            let others: [[String: Any]] = (raw["rows"] as? [[String: Any]] ?? []).filter { $0["id"] as? String != id }
            raw["rows"] = others
            if others.isEmpty { left.remove(at: at) } else { left[at] = J(raw) }
            return found
        }
        return nil
    }
}

/* ——— The day of the answer ——— */
let weekdayNames = ["الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"]
private let weekdayShort = ["أح", "اث", "ثل", "أر", "خم", "جم", "سب"]
private let monthNames = ["كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران", "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"]
/// The day the answer speaks of, read from «الأحد ٢٧ كانون الأول ٢٠٢٦»; the phone's own day where it is not written.
struct ServerDay: Equatable {
    let date: Date
    /// Sunday is nothing, Saturday six.
    let weekday: Int
    /// «الأحد ٢٧ كانون الأول»: without the year.
    let line: String
    init(_ eyebrow: String?, now: Date = Date()) {
        let calendar = Calendar(identifier: .gregorian)
        var found: Date = now
        let words: [String] = (eyebrow ?? "").split(separator: " ").map(String.init)
        if words.count >= 4, let day = numberIn(words[1]), let year = numberIn(words.last) {
            let month: String = words[2..<(words.count - 1)].joined(separator: " ")
            if let at = monthNames.firstIndex(of: month), let made = calendar.date(from: DateComponents(year: year, month: at + 1, day: day, hour: 12)) { found = made }
        }
        date = found
        let part = calendar.dateComponents([.weekday, .day, .month], from: found)
        weekday = (part.weekday ?? 1) - 1
        line = weekdayNames[weekday] + " " + ar(part.day ?? 1) + " " + monthNames[(part.month ?? 1) - 1]
    }
    func stamp(_ offset: Int = 0) -> Int { dayStamp(Calendar(identifier: .gregorian).date(byAdding: .day, value: offset, to: date) ?? date) }
    /// «2026-12-27», as the server names its days.
    var iso: String { let n = stamp(); return String(format: "%04d-%02d-%02d", n / 10_000, n / 100 % 100, n % 100) }
    /// How many days ahead a weekday is; nil when it is not one.
    func ahead(_ name: String) -> Int? {
        if name == "اليوم" { return 0 }
        guard let at = weekdayNames.firstIndex(of: name) else { return nil }
        // The day's own name, written instead of «اليوم», is that day of next week.
        let days: Int = (at - weekday + 7) % 7
        return days == 0 ? 7 : days
    }
}
/// The days he read on, kept on this phone alone. A day that is not here says nothing of him.
@MainActor @Observable final class ReadDays {
    static let shared = ReadDays()
    private(set) var list: Set<Int> = Set(UserDefaults.standard.array(forKey: "read-days") as? [Int] ?? [])
    func add(_ stamp: Int = dayStamp()) {
        guard !list.contains(stamp) else { return }
        list = Set(list.union([stamp]).sorted().suffix(40))
        UserDefaults.standard.set(list.sorted(), forKey: "read-days")
    }
    func clear() { list = []; UserDefaults.standard.removeObject(forKey: "read-days") }
}

/// «الفتح ١–٥»، «سورة الناس»، «نوح ٢٨ – الجن ٢»: the verses that a portion's name means; nil for a matn.
func versesNamed(_ said: String) -> (from: Int, to: Int)? {
    func end(_ text: String) -> (surah: Int, first: Int?, last: Int?)? {
        let name: String = text.hasPrefix("سورة ") ? String(text.dropFirst(5)) : text
        if let whole = surahNames.firstIndex(of: name) { return (whole + 1, nil, nil) }
        guard let space = name.lastIndex(of: " "), let at = surahNames.firstIndex(of: String(name[..<space])) else { return nil }
        let numbers: [Int] = name[name.index(after: space)...].split(separator: "–").compactMap { numberIn(String($0)) }
        guard let first = numbers.first, let last = numbers.last, first >= 1, last >= first, last <= ayahCounts[at] else { return nil }
        return (at + 1, first, last)
    }
    let sides: [String] = said.trimmingCharacters(in: .whitespaces).components(separatedBy: " – ")
    guard let a = end(sides[0]), let b = end(sides[sides.count - 1]), sides.count <= 2 else { return nil }
    let from: Int = a.surah * 1000 + (a.first ?? 1), to: Int = b.surah * 1000 + (b.last ?? ayahCounts[b.surah - 1])
    return to >= from ? (from, to) : nil
}

/* ——— All four ——— */
struct HomeView: View {
    let kind: HomeKind; let answer: J?; let failure: String?; let reach: Reach
    var body: some View {
        if let answer, let screen = answer.o("screen") {
            let blocks: [J] = screen.a("blocks"), rev: Int = answer.i("rev") ?? 0
            switch kind {
            case .student: StudentHome(day: StudentDay(blocks), rev: rev, reach: reach)
            case .parent: ParentHome(day: ParentDay(blocks), rev: rev, reach: reach)
            case .teacher: TeacherHome(day: TeacherDay(blocks), reach: reach)
            case .admin: AdminHome(day: AdminDay(blocks), title: screen.s("title") ?? "", reach: reach)
            }
        } else { BlankHome(kind: kind, failure: failure, reach: reach) }
    }
}
/// What the home does not know, below everything else, as it was always drawn.
private struct Leftover: View {
    let blocks: [J]; let reach: Reach
    var body: some View {
        if !blocks.isEmpty {
            VStack(spacing: 12) { ForEach(Array(blocks.enumerated()), id: \.offset) { _, block in BlockView(block: block, perform: reach.perform, setParam: reach.setParam) } }.padding(.top, 32)
        }
    }
}
/// Before the first answer: the sky, the greeting that is already known, and a rug nobody sits on yet. If the answer cannot
/// come, that is said here, with the way to ask again.
private struct BlankHome: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let kind: HomeKind; let failure: String?; let reach: Reach
    private var name: String { session.shell?.s("name") ?? "" }
    private var greeting: String { switch kind { case .student: return "السلام عليكم يا"; case .admin: return "إدارة"; default: return "السلام عليكم،" } }
    private var called: String {
        let first: String = name.split(separator: " ").first.map(String.init) ?? ""
        switch kind { case .student: return name; case .admin: return "ناشئ وناشئة"; case .parent: return first; case .teacher: return calledBy(first, name) ?? first }
    }
    private var go: Go? { failure == nil ? nil : Go(label: speak("حاول مرّةً أخرى", "حاولي مرّةً أخرى"), icon: "arrow.clockwise", short: speak("حاول", "حاولي"), run: { Task { await reach.reload() } }) }
    var body: some View {
        SkyPage(id: "blank", title: called, go: go, enters: false, refresh: reach.reload) { room in
            VStack(alignment: .leading, spacing: 0) {
                SkyTop(greeting: greeting, top: room.top, spoken: greeting + " " + called, kept: false, account: reach.account) { NameLine(name: called, room: room.box - 135) }
                if let failure { Said(failure, 17, 28, .medium).foregroundStyle(.white).padding(.horizontal, 24).padding(.top, 6) }
            }
            .padding(.bottom, 130)
            .frame(maxWidth: room.box, minHeight: room.top + 337, alignment: .topLeading)
            .background { GreenRug(width: 188, shaded: false).modifier(FromFoot(left: room.box / 2 - 94, foot: 44)) }
        } sheet: { _ in
            HStack(spacing: 12) { ForEach(0..<2, id: \.self) { n in RoundedRectangle(cornerRadius: 26, style: .continuous).fill(n == 0 ? p.tile : p.greenSoft).frame(height: 156).opacity(0.6) } }
                .frame(maxWidth: 560).padding(.horizontal, 24).padding(.top, 92).accessibilityHidden(true)
        }
    }
}

/* ——————————————————— The student ——————————————————— */
struct StudentDay {
    let hero, verdict, steps, empty, halaqa, mates, meter: J?
    let quests, lessons, activities: Chapter?
    let rest: [J]
    init(_ blocks: [J]) {
        var parts = Parts(blocks)
        hero = parts.take("hero"); verdict = parts.take("verdict"); steps = parts.take("steps")
        // Beside a portion or a report the sky has no place for it, and it stays with what is drawn at the foot.
        empty = verdict == nil && steps == nil ? parts.take("empty") : nil
        quests = parts.chapter("مهامّ اليوم"); lessons = parts.chapter("دروس الحلقة"); activities = parts.chapter("أنشطة الأسبوع")
        mates = parts.take("mates") { !$0.a("items").isEmpty }
        halaqa = mates == nil ? nil : parts.take("section", { $0.s("title") == "حلقتي" })
        meter = mates == nil ? nil : parts.take("meter")
        rest = parts.left
    }
    /// Nothing is open to him yet: not even a greeting was sent.
    var waiting: Bool { hero == nil && verdict == nil && steps == nil && empty != nil }
    /// What is required, each with its kind: «حفظ / الفتح ١–٥».
    var portions: [(kind: String, title: String)] {
        guard let steps else { return [] }
        var items: [(kind: String, title: String)] = []
        for one in steps.a("items") { items.append((kind: one.s("kind") ?? "", title: one.s("title") ?? "")) }
        if items.isEmpty { return [(kind: "", title: steps.s("title") ?? "")] }
        return items
    }
    var now: J? { steps?.a("steps").first { $0.s("state") == "now" } }
    /// The passages of today the challenge may be made from: his own names for them, and their verses.
    var passages: [Passed] {
        var out: [Passed] = []
        for one in portions { if let span = versesNamed(one.title) { out.append(Passed(kind: one.kind, title: one.title, from: span.from, to: span.to)) } }
        return out
    }
}
/// A passage that can be asked about.
struct Passed: Identifiable, Equatable { let kind: String; let title: String; let from: Int; let to: Int; var id: String { "\(from)-\(to)" } }

struct StudentHome: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var letters
    let day: StudentDay; let rev: Int; let reach: Reach
    @State private var game: Challenge.Start?
    private var girl: Bool { session.girl }
    private var today: ServerDay { ServerDay(day.hero?.s("eyebrow")) }

    var body: some View {
        SkyPage(id: "student", title: title, go: go, refresh: reach.reload) { room in
            StudentSky(day: day, room: room, girl: girl, name: day.hero?.s("name") ?? session.shell?.s("name") ?? "", account: reach.account)
        } sheet: { room in page(room) }
        .fullScreenCover(item: $game) { start in
            Challenge(start: start).modifier(Covering()).dynamicTypeSize(letters).environmentObject(session).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft)
        }
        .onChange(of: rev, initial: true) { _, _ in
            // He said that he read it, or he was heard: the day is filled.
            if day.verdict != nil || day.steps?.o("secondary")?.b("done") == true { ReadDays.shared.add(today.stamp()) }
        }
        .modifier(Announces(sentence: day.portions.first?.title ?? day.verdict?.s("title") ?? ""))
    }
    private var title: String {
        if let verdict = day.verdict { return verdict.s("eyebrow") ?? "" }
        return day.portions.first?.title ?? day.empty?.s("title") ?? "اليوم"
    }

    /* The one button, the first that applies. */
    private var go: Go? {
        if day.waiting { return nil }
        if let action = day.verdict?.o("action") {
            return Go(label: speak("انظر إلى بستانك", "انظري إلى بستانكِ"), icon: symbol("garden"), short: speak("انظر", "انظري"), run: { reach.perform(action) })
        }
        if let main = day.steps?.o("primary") {
            let label: String = main.s("label") ?? ""
            let short: String = day.now?.s("label") ?? String(label.split(separator: " ").first ?? "")
            return Go(label: label, icon: symbol(main.s("icon")), short: short, hint: day.steps?.s("say"), run: { reach.perform(main.o("action")) })
        }
        if day.steps?.s("ready") != nil && !day.passages.isEmpty { return Go(label: "تحدّي الوِرد", icon: "shuffle", short: "تحدّي", run: play) }
        if let second = second { return Go(label: second.s("label") ?? "", icon: symbol(second.s("icon")), short: "قرأتُه", run: { reach.perform(second.o("action")) }) }
        return Go(label: speak("افتح مصحفك", "افتحي مصحفكِ"), icon: symbol("mushaf"), short: speak("افتح", "افتحي"), run: { reach.tab("mushaf") })
    }
    /// A portion of a matn has no steps: that it was read is then the one thing to say.
    private var second: J? {
        guard let steps = day.steps, steps.o("primary") == nil, steps.s("ready") == nil, day.verdict == nil, let second = steps.o("secondary"), !second.b("done") else { return nil }
        return second
    }
    /// A second quick touch does not begin another game over the first.
    private func play() { if game == nil { game = Challenge.Start(passages: day.passages) } }
    private func record() {
        var action: [String: Any] = ["type": "voice"]
        if let first = day.passages.first { action["from"] = first.from; action["to"] = first.to }
        reach.perform(J(action))
    }

    /* The page. */
    @ViewBuilder private var quiet: some View {
        if let ready = day.steps?.s("ready") { QuietLine(label: ready, ticked: true) }
        else if let extra = day.steps?.o("secondary"), second == nil {
            if extra.b("done") { QuietLine(label: extra.s("label") ?? "", ticked: true) }
            else { QuietLine(label: extra.s("label") ?? "", act: { reach.perform(extra.o("action")) }) }
        } else { Color.clear.frame(height: 14) }
    }
    private func page(_ room: SkyRoom) -> some View {
        VStack(spacing: 0) {
            quiet.frame(maxWidth: .infinity).padding(.top, 34).accessibilitySortPriority(1.5)
            SheetColumns(room: room) {
                if day.verdict != nil { heard }
                if !day.waiting { tools }
                if let quests = day.quests { QuestList(chapter: quests, perform: reach.perform) }
                if !day.waiting { week }
            } second: {
                if let mates = day.mates { halaqa(mates) }
                Leftover(blocks: day.rest, reach: reach)
            }
        }
    }
    @ViewBuilder private var heard: some View {
        let lines: [J] = day.verdict?.a("lines") ?? []
        VStack(alignment: .leading, spacing: 0) {
            if !lines.isEmpty || day.steps != nil { SheetHead(title: speak("ما سمّعتَه", "ما سمّعتِه")).padding(.top, -22) }
            ForEach(Array(lines.enumerated()), id: \.offset) { at, line in HeardLine(line: line, last: at == lines.count - 1 && day.steps == nil) }
            if day.steps != nil { ForEach(Array(day.portions.enumerated()), id: \.offset) { at, one in coming(at, one.kind, one.title) } }
        }.padding(.bottom, 18)
    }
    /// What comes after the report: the first step of its first portion is a touch away; once all of them are done, the challenge.
    @ViewBuilder private func coming(_ at: Int, _ kind: String, _ title: String) -> some View {
        let way: J? = at == 0 ? day.steps?.o("primary")?.o("action") : nil
        let ready: Bool = at == 0 && day.steps?.s("ready") != nil && !day.passages.isEmpty
        let when: String = at == 0 ? day.steps?.s("eyebrow") ?? "" : ""
        let sub: String = [when, kind].filter { !$0.isEmpty }.joined(separator: " · ")
        let row = PlainRow(icon: "book", green: false, title: title, sub: sub, chevron: way != nil || ready, last: at == day.portions.count - 1)
        if let way { Button { reach.perform(way) } label: { row }.buttonStyle(Press()) }
        else if ready { Button(action: play) { row }.buttonStyle(Press()) }
        else { row.accessibilityElement(children: .combine) }
    }
    private var tools: some View {
        TilePair {
            ToolTile(title: "تحدّي الوِرد", sub: speak("رتّب الآيات وأكملها", "رتّبي الآيات وأكمليها"), green: false, act: play) { OrderArt() }.accessibilityIdentifier("challenge")
            ToolTile(title: speak("سجّل صوتك", "سجّلي صوتكِ"), sub: speak("واسمع نفسك", "واسمعي نفسكِ"), green: true, act: record) { VoiceArt() }.accessibilityIdentifier("record-tile")
        }.padding(.top, 14)
    }
    private var week: some View {
        VStack(alignment: .leading, spacing: 0) {
            SheetHead(title: "هذا الأسبوع", sub: today.line)
            WeekBeads(days: weekOf(day, today, ReadDays.shared.list)).padding(.top, 14)
            Agenda(lines: agendaOf(day, today, girl: girl), all: day.lessons?.head.o("action") ?? day.activities?.head.o("action"), perform: reach.perform).padding(.top, 14)
        }
    }
    private func halaqa(_ mates: J) -> some View {
        let parts: [String] = (day.halaqa?.s("sub") ?? "").components(separatedBy: " · ")
        let line: String = parts.count > 2 ? [parts[0], parts[parts.count - 1]].joined(separator: " · ") : parts.joined(separator: " · ")
        let way: J? = day.halaqa?.o("action")
        return VStack(alignment: .leading, spacing: 0) {
            SheetHead(title: day.halaqa?.s("title") ?? "حلقتي", sub: line, pill: way?.s("label"), act: { reach.perform(way?.o("action")) })
            MatesScene(b: mates)
            if let meter = day.meter { ThinMeter(b: meter).padding(.top, 18) }
        }
    }
}
/// Politely, once, and only when what is said has changed.
struct Announces: ViewModifier {
    let sentence: String
    func body(content: Content) -> some View {
        content.onChange(of: sentence) { old, new in
            guard UIAccessibility.isVoiceOverRunning, !old.isEmpty, !new.isEmpty else { return }
            UIAccessibility.post(notification: .announcement, argument: NSAttributedString(string: new, attributes: [NSAttributedString.Key.accessibilitySpeechQueueAnnouncement: true]))
        }
    }
}

/* His sky. */
private struct StudentSky: View {
    let day: StudentDay; let room: SkyRoom; let girl: Bool; let name: String; let account: () -> Void
    var body: some View { SkyWords(day: day, room: room, girl: girl, name: name, account: account).dynamicTypeSize(...DynamicTypeSize.accessibility1) }
}
private struct SkyWords: View {
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let day: StudentDay; let room: SkyRoom; let girl: Bool; let name: String; let account: () -> Void
    private var f: CGFloat { unit / 100 }
    private var steps: [J] { day.verdict == nil ? day.steps?.a("steps") ?? [] : [] }
    /// A figure beside the words, the mushaf on its stand when nothing is set yet.
    private var reading: Bool { day.verdict != nil || day.steps != nil || day.waiting }
    private var drawn: String { reading ? (girl ? "student-girl" : "student-boy") : "mushaf-stand" }
    /// With the largest letters, or no room at all, the words and the thread stand alone.
    private var alone: Bool { f >= 1.6 || room.width < 340 }

    /* Beside the figure, or over it. */
    private var down: Bool {
        if f >= 1.2 { return true }
        if day.verdict != nil || day.steps == nil { return false }
        if day.portions.count > 3 || StepThread.width(steps, f, 27) + StepThread.lean(steps, f) > column { return true }
        for (at, one) in day.portions.enumerated() {
            let wide: CGFloat = at == 0 ? lineWidth(one.title, 30 * f, .bold) : lineWidth(one.kind, 14 * f, .regular) + 8 + lineWidth(one.title, 15 * f, .semibold)
            if wide > column { return true }
        }
        return lineWidth(eyebrow, 14 * f, .semibold) > column
    }
    private var figure: CGFloat { down ? (f >= 1.2 ? 104 : 110) : room.small ? 112 : 134 }
    private var middle: CGFloat { down ? 77 : room.small ? 82 : 102 }
    /// How far over the sky's foot the rug's own line stands.
    private var base: CGFloat { !down && room.small ? 42 : 50 }
    /// The words' column ends twelve points before the widest edge of what stands beside it.
    private var column: CGFloat {
        let half: CGFloat = reading ? (room.small ? 56 : 67) : (room.small ? 66 : 79), at: CGFloat = room.small ? 82 : 102
        return room.box - 24 - at - half - 12
    }
    private var full: CGFloat { room.box - 48 }
    private var rise: CGFloat { room.small ? 299 : reading ? 363 : 337 }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            top
            VStack(alignment: .leading, spacing: 0) { words }.frame(maxWidth: down ? full : column, alignment: .leading)
                .padding(.leading, 24).padding(.top, lead).accessibilityElement(children: .combine).accessibilitySortPriority(3).comes(.words)
            if down { under } else if !steps.isEmpty { StepThread(steps: steps, reach: 27).padding(.leading, 24).padding(.top, room.small ? 14 : day.portions.count > 2 ? 20 : 30).comes(.words) }
        }
        .padding(.bottom, down ? base : 46)
        .frame(maxWidth: room.box, minHeight: down ? 0 : room.top + rise, alignment: .topLeading)
        .background { scene }
    }
    /// The thread, and the figure at the other end of its row.
    private var under: some View {
        ZStack(alignment: .topLeading) {
            Color.clear.frame(height: alone ? 1 : 8 + figureHeight)
            if !steps.isEmpty { StepThread(steps: steps, reach: 31).padding(.leading, 24).padding(.top, 18).padding(.bottom, 14).comes(.words) }
        }.frame(maxWidth: .infinity, alignment: .topLeading)
    }
    private var figureHeight: CGFloat { reading ? figure * 234 / 169.2 : figure * 1.18 * 95.6 / 118.6 }

    private var greeting: String { day.hero?.s("title") ?? "السلام عليكم يا" }
    /// On a small phone the greeting and the name share one line, where they fit.
    private var oneLine: Bool {
        guard room.small, f < 1.2, day.hero?.s("pill") == nil else { return false }
        let hello: CGFloat = lineWidth(greeting, 15 * f, .medium), called: CGFloat = lineWidth(name, 21 * f, .bold)
        return hello + 7 + called <= room.box - 135
    }
    @ViewBuilder private var top: some View {
        if oneLine {
            SkyTop(greeting: "", top: room.top, spoken: greeting + " " + name, account: account) {
                HStack(alignment: .firstTextBaseline, spacing: 7) { Said(greeting, 15, 44, .medium).foregroundStyle(Brand.blue100); Said(name, 21, 44, .bold).foregroundStyle(.white) }
            }
        } else {
            SkyTop(greeting: greeting, top: room.top, spoken: greeting + " " + name + (day.hero?.s("pill").map { "، " + $0 } ?? ""), account: account) {
                if let pill = day.hero?.s("pill") {
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 10) { NameLine(name: name, room: room.box - 135).fixedSize(); Pill(text: pill) }
                        VStack(alignment: .leading, spacing: 2) { NameLine(name: name, room: room.box - 135); Pill(text: pill) }
                    }
                } else { NameLine(name: name, room: room.box - 135) }
            }
        }
    }
    /// From the names' foot to the first word.
    private var lead: CGFloat {
        // With no thread under them the words stand level with the figure.
        if day.steps != nil && day.verdict == nil && steps.isEmpty && !down { return (room.small ? 50 : 90) - 13 * CGFloat(day.portions.count - 1) }
        if room.small { return 8 }
        if day.verdict != nil { return 10 }
        if day.steps == nil { return day.waiting ? 14 : 24 }
        return down || day.portions.count > 2 ? 6 : 16
    }

    /* What is said. */
    private var eyebrow: String { [day.steps?.s("eyebrow") ?? "", day.portions.first?.kind ?? ""].filter { !$0.isEmpty }.joined(separator: " · ") }
    @ViewBuilder private var words: some View {
        if let verdict = day.verdict { report(verdict) }
        else if day.steps != nil { portion }
        else if day.waiting { Said(day.empty?.s("title") ?? "", 30, 42, .bold).foregroundStyle(.white); Said(day.empty?.s("text") ?? "", 16, 26, .medium).foregroundStyle(Brand.blue100).padding(.top, 4) }
        else { nothingYet }
    }
    @ViewBuilder private var portion: some View {
        let list: [(kind: String, title: String)] = day.portions
        let sizes: [CGFloat] = [30, 28, 26]
        let fits: CGFloat = sizes.first(where: { lineWidth(list[0].title, $0 * f, .bold) <= full }) ?? 26
        let size: CGFloat = down ? fits : 30
        Said(eyebrow, 14, 22, .semibold).foregroundStyle(Brand.green200)
        Said(list[0].title, size, 42, .bold).foregroundStyle(.white)
        ForEach(1..<max(1, list.count), id: \.self) { n in other(list[n]) }
    }
    /// The kind before the title on one line, or over it where the title is long.
    private func other(_ one: (kind: String, title: String)) -> some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .firstTextBaseline, spacing: 8) { Said(one.kind, 14, 26).foregroundStyle(Brand.blue100); Said(one.title, 15, 26, .semibold).foregroundStyle(.white) }.fixedSize()
            VStack(alignment: .leading, spacing: 0) { Said(one.kind, 14, 22).foregroundStyle(Brand.blue100); Said(one.title, 15, 24, .semibold).foregroundStyle(.white) }
        }
    }
    @ViewBuilder private var nothingYet: some View {
        let told: String = day.hero?.s("text") ?? "", note: String = [day.empty?.s("title") ?? "", day.empty?.s("text") ?? ""].filter { !$0.isEmpty }.joined(separator: " ")
        if told.isEmpty { Said(day.empty?.s("text") ?? note, 22, 34, .bold).foregroundStyle(.white) }
        else {
            if let cut = told.range(of: "اليوم") {
                Said(String(told[..<cut.upperBound]), 30, 42, .bold).foregroundStyle(.white)
                Said(told[cut.upperBound...].trimmingCharacters(in: .whitespaces), 16, 26, .medium).foregroundStyle(.white).padding(.top, 2)
            } else { Said(told, 20, 32, .semibold).foregroundStyle(.white) }
            if !note.isEmpty { Said(note, 14.5, 23).foregroundStyle(Brand.blue100).padding(.top, 12) }
        }
    }
    @ViewBuilder private func report(_ verdict: J) -> some View {
        let parts: [String] = (verdict.s("title") ?? "").components(separatedBy: " · ")
        Said(verdict.s("eyebrow") ?? "", 14, 22, .semibold).foregroundStyle(Brand.green200)
        if let big = verdict.s("big") {
            Said(big, 72, 84, .bold).foregroundStyle(.white)
            Said(parts[0], 20, 30, .bold).foregroundStyle(.white)
        } else {
            Said(parts[0], 28, 40, .bold).foregroundStyle(.white)
            if let stars = verdict.i("stars") { FiveBeads(on: stars).padding(.vertical, 8) }
        }
        if parts.count > 1 { Said(parts.dropFirst().joined(separator: "، "), 15, 24, .medium).foregroundStyle(Brand.blue100) }
        if let fruits = verdict.s("fruits") { Text(fruits).font(.plex(15, .bold)).foregroundStyle(Brand.navy).padding(.horizontal, 16).frame(minHeight: 36).background(Brand.green200, in: Capsule()).padding(.top, 14) }
    }

    /* The drawing. */
    @ViewBuilder private var scene: some View {
        if !alone {
            let glow: CGFloat = down ? 130 : room.small ? 132 : 156
            let light: CGFloat = down ? base + 70 : base + figure * 234 / 169.2 * 0.55
            let rug: CGFloat = down ? figure * 1.36 : room.small ? 156 : 188
            let wide: CGFloat = reading ? figure : figure * 1.18
            let shift: CGFloat = down ? 0 : 2
            Rings().modifier(FromFoot(left: middle + shift - Rings.width / 2, foot: base + 6 - Rings.height / 2)).comes(.light)
            Glow(radius: glow, strength: 0.62).modifier(FromFoot(left: middle + shift * 2 - glow, foot: light - glow)).comes(.light)
            ZStack {
                GreenRug(width: rug).modifier(FromFoot(left: middle - rug / 2, foot: base + 28 - rug * 71 / 320))
                Art(drawn).frame(width: wide).modifier(FromFoot(left: middle - wide / 2, foot: reading && !down ? base + 4 : base + 2))
            }.comes(.scene)
        }
    }
}
private struct Pill: View {
    let text: String
    var body: some View { Text(text).font(.plex(13, .semibold)).foregroundStyle(.white).padding(.horizontal, 12).frame(minHeight: 26).background(Color.white.opacity(0.16), in: Capsule()) }
}
/// How well it went, where the administration keeps the marks to itself.
private struct FiveBeads: View {
    let on: Int
    var body: some View {
        HStack(spacing: 8) { ForEach(0..<5, id: \.self) { n in Circle().fill(n < on ? Brand.green : Color.white.opacity(0.25)).frame(width: 12, height: 12) } }
            .accessibilityElement(children: .ignore).accessibilityLabel(ar(on) + " من ٥")
    }
}
/// The steps of the wird as beads on one thread; what is done is green.
struct StepThread: View {
    @Environment(\.entered) private var here
    @Environment(\.accessibilityReduceMotion) private var still
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let steps: [J]; let reach: CGFloat
    static let bead: CGFloat = 36
    /// The line between two beads: longer where the words under them need it.
    static func line(_ steps: [J], _ f: CGFloat, _ reach: CGFloat) -> CGFloat {
        let widest: CGFloat = steps.map { lineWidth($0.s("label") ?? "", 14 * f, .bold) }.max() ?? 0
        return max(reach * f, widest + 10 - bead)
    }
    static func width(_ steps: [J], _ f: CGFloat, _ reach: CGFloat) -> CGFloat {
        steps.isEmpty ? 0 : CGFloat(steps.count) * bead + CGFloat(steps.count - 1) * line(steps, f, reach)
    }
    /// How far the first bead draws in from the margin, so that the word under it does not pass it.
    static func lean(_ steps: [J], _ f: CGFloat) -> CGFloat {
        let wide: CGFloat = lineWidth(steps.first?.s("label") ?? "", 14 * f, .bold)
        return max(0, (wide - bead) / 2)
    }
    var body: some View {
        let f: CGFloat = unit / 100, long: CGFloat = Self.line(steps, f, reach)
        HStack(spacing: 0) {
            ForEach(Array(steps.enumerated()), id: \.offset) { at, step in
                face(step)
                if at < steps.count - 1 { thread(step.s("state") == "done", long) }
            }
        }
        .padding(.bottom, 7 + 22 * f).padding(.leading, Self.lean(steps, f))
        .accessibilityElement(children: .ignore).accessibilityLabel(said).accessibilitySortPriority(3)
    }
    private func thread(_ done: Bool, _ long: CGFloat) -> some View {
        ZStack(alignment: .leading) {
            Capsule().fill(Color.white.opacity(0.34)).frame(width: here ? long : 0, height: 2.5).animation(still ? nil : .linear(duration: 0.32).delay(0.3), value: here)
            Capsule().fill(Brand.green).frame(width: here && done ? long : 0, height: 2.5).animation(still ? nil : .easeOut(duration: 0.32).delay(0.3), value: here && done)
        }.frame(width: long, alignment: .leading)
    }
    private func face(_ step: J) -> some View {
        let state: String = step.s("state") ?? "next", now: Bool = state == "now", done: Bool = state == "done"
        return ZStack {
            Circle().fill(done ? Brand.green : now ? .white : Color.white.opacity(0.13))
            Circle().strokeBorder(Color.white.opacity(done || now ? 0 : 0.42), lineWidth: 1.5)
            Image(systemName: done ? "checkmark" : symbol(step.s("icon"))).font(.system(size: 15, weight: done ? .bold : .medium)).foregroundStyle(done ? Brand.navy : now ? Brand.blue : .white)
        }
        .frame(width: Self.bead, height: Self.bead)
        // Behind the bead and not beside it in the stack: there it would make the bead itself as large as its halo.
        .background { if now { Circle().fill(Color.white.opacity(0.2)).padding(-5) } }
        .overlay(alignment: .top) { Text(step.s("label") ?? "").font(.plex(14, now ? .bold : .medium)).foregroundStyle(.white).fixedSize().padding(.top, Self.bead + 7) }
        .animation(still ? nil : .easeOut(duration: 0.24), value: state)
    }
    /// «الخطوات: استمع، تمّت. كرّر، الآن. سمّع، بعدها.»
    private var said: String {
        let list: [String] = steps.map { step in
            let how: String
            switch step.s("state") { case "done": how = "تمّت"; case "now": how = "الآن"; default: how = "بعدها" }
            return (step.s("label") ?? "") + "، " + how + "."
        }
        return "الخطوات: " + list.joined(separator: " ")
    }
}

/* ——— The tiles ——— */
/// Two tiles side by side; one under the other with large letters.
struct TilePair<Content: View>: View {
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    @ViewBuilder let content: () -> Content
    var body: some View {
        let line: AnyLayout = unit >= 120 ? AnyLayout(VStackLayout(spacing: 12)) : AnyLayout(HStackLayout(spacing: 12))
        line { content() }.fixedSize(horizontal: false, vertical: true)
    }
}
struct ToolTile<Drawing: View>: View {
    @Environment(\.palette) private var p
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let title: String; let sub: String; let green: Bool
    var height: CGFloat = 156
    let act: () -> Void
    @ViewBuilder let drawing: () -> Drawing
    var body: some View {
        Button { UIImpactFeedbackGenerator(style: .light).impactOccurred(); act() } label: {
            Group { if unit >= 120 { flat } else { tall } }
                .background(green ? p.greenSoft : p.tile, in: RoundedRectangle(cornerRadius: 26, style: .continuous)).contentShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
        }.buttonStyle(Press()).accessibilityLabel(title + "، " + sub)
    }
    private var words: some View {
        VStack(alignment: .leading, spacing: 0) { Said(title, 16.5, 24, .bold).foregroundStyle(p.head); Said(sub, 14, 20).foregroundStyle(p.muted) }.multilineTextAlignment(.leading)
    }
    private var tall: some View {
        VStack(alignment: .leading, spacing: 0) {
            drawing().padding(.top, 16).padding(.horizontal, 12)
            Spacer(minLength: 0)
            words.padding(.leading, 16).padding(.trailing, 8).padding(.bottom, 13)
        }.frame(maxWidth: .infinity, minHeight: height, maxHeight: .infinity, alignment: .leading)
    }
    private var flat: some View {
        HStack(spacing: 14) { words.frame(maxWidth: .infinity, alignment: .leading); drawing().frame(width: 104) }.padding(.horizontal, 20).padding(.vertical, 18).frame(maxWidth: .infinity, minHeight: 104)
    }
}
/// Two words in their places, the place of a third, and the word that goes there.
struct OrderArt: View {
    var body: some View {
        Canvas { g, size in
            let k: CGFloat = size.width / 144
            var c = g
            c.scaleBy(x: k, y: k)
            let pen = StrokeStyle(lineWidth: 4, lineCap: .round)
            func word(_ x: CGFloat, _ y: CGFloat, _ wide: CGFloat, _ fill: Color, _ ink: Color, _ on: GraphicsContext) {
                on.fill(Path(roundedRect: CGRect(x: x, y: y, width: wide, height: 32), cornerRadius: 11, style: .continuous), with: .color(fill))
                var line = Path(); line.move(to: CGPoint(x: x + wide / 2 - 10, y: y + 16)); line.addLine(to: CGPoint(x: x + wide / 2 + 10, y: y + 16))
                on.stroke(line, with: .color(ink), style: pen)
            }
            word(100, 4, 42, Brand.blue, .white, c)
            word(2, 4, 42, Brand.blue, .white, c)
            c.stroke(Path(roundedRect: CGRect(x: 51.5, y: 5, width: 41, height: 30), cornerRadius: 10.5, style: .continuous), with: .color(Brand.blue300), style: StrokeStyle(lineWidth: 2, dash: [5, 5]))
            var turned = c
            turned.translateBy(x: 74, y: 62)
            turned.rotate(by: .degrees(-9))
            word(-23, -16, 44, Brand.green, Brand.navy, turned)
        }.aspectRatio(144 / 84, contentMode: .fit).frame(maxWidth: 144).accessibilityHidden(true)
    }
}
/// The microphone, and a voice that comes from it.
struct VoiceArt: View {
    private let tall: [CGFloat] = [14, 26, 40, 24, 34, 18, 28, 12]
    var body: some View {
        Canvas { g, size in
            let k: CGFloat = size.width / 150
            var c = g
            c.scaleBy(x: k, y: k)
            for (at, h) in tall.enumerated() {
                let bar = CGRect(x: 8 + CGFloat(at) * 11, y: 38 - h / 2, width: 5, height: h)
                c.fill(Path(roundedRect: bar, cornerRadius: 2.5), with: .color(at < 4 ? Brand.blue300 : Brand.green))
            }
            c.fill(Path(ellipseIn: CGRect(x: 99, y: 15, width: 46, height: 46)), with: .color(Brand.green))
            c.translateBy(x: 110, y: 26)
            var mic = Path(roundedRect: CGRect(x: 9, y: 2, width: 6, height: 13), cornerRadius: 3)
            mic.move(to: CGPoint(x: 19, y: 10)); mic.addLine(to: CGPoint(x: 19, y: 12))
            mic.addArc(center: CGPoint(x: 12, y: 12), radius: 7, startAngle: .degrees(0), endAngle: .degrees(180), clockwise: false)
            mic.addLine(to: CGPoint(x: 5, y: 10))
            mic.move(to: CGPoint(x: 12, y: 19)); mic.addLine(to: CGPoint(x: 12, y: 22))
            c.stroke(mic, with: .color(Brand.navy), style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
        }.aspectRatio(150 / 78, contentMode: .fit).frame(maxWidth: 150).accessibilityHidden(true)
    }
}

/* ——— This week ——— */
struct WeekDay: Identifiable { let id: Int; let name: String; let short: String; let filled: Bool; let icon: String?; let said: String }
/// Three days behind, today in the middle, three ahead.
func weekOf(_ day: StudentDay, _ today: ServerDay, _ read: Set<Int>) -> [WeekDay] {
    let girlish: Bool = day.hero?.b("girl") ?? false
    let parts: [String] = (day.halaqa?.s("sub") ?? "").components(separatedBy: " · ")
    let meets: Int? = day.hero?.s("text") != nil ? 0 : parts.count > 2 ? today.ahead(parts[1]) : nil
    let events: Set<Int> = Set((day.activities?.rows ?? []).compactMap { today.ahead($0.s("trailing") ?? "") })
    var out: [WeekDay] = []
    for offset in -3...3 {
        let at: Int = (today.weekday + offset + 7) % 7, filled: Bool = offset <= 0 && read.contains(today.stamp(offset))
        let name: String = offset == 0 ? "اليوم" : weekdayNames[at]
        var icon: String?
        if offset >= 0 && meets == offset { icon = "halaqa" } else if offset >= 0 && events.contains(offset) { icon = "flag" }
        var said: String = name
        if filled { said += girlish ? "، قرأتِ" : "، قرأتَ" }
        if icon == "halaqa" { said += "، لقاء الحلقة" } else if icon == "flag" { said += "، نشاط" }
        out.append(WeekDay(id: offset, name: name, short: offset == 0 ? "اليوم" : weekdayShort[at], filled: filled, icon: icon, said: said))
    }
    return out
}
struct WeekBeads: View {
    let days: [WeekDay]
    var body: some View {
        // The names stop growing where seven of them would not stand on one line.
        WeekRow(days: days).dynamicTypeSize(...DynamicTypeSize.xxLarge)
    }
}
private struct WeekRow: View {
    @Environment(\.palette) private var p
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let days: [WeekDay]
    var body: some View {
        let widest: CGFloat = days.map { lineWidth($0.name, 12.5 * unit / 100, .bold) }.max() ?? 0
        HStack(alignment: .top, spacing: 0) { ForEach(days) { one in bead(one, short: widest > 48) } }
            .background(alignment: .top) { Capsule().fill(p.thread).frame(height: 2.5).padding(.horizontal, 26).padding(.top, 18) }
    }
    private func bead(_ one: WeekDay, short: Bool) -> some View {
        let now: Bool = one.id == 0
        return VStack(spacing: 6) {
            ZStack {
                Circle().fill(one.filled ? Brand.green : p.sheet)
                Circle().strokeBorder(now ? p.accent : one.filled ? Brand.green : p.thread, lineWidth: 2)
                if one.filled { Image(systemName: "checkmark").font(.system(size: 15, weight: .bold)).foregroundStyle(Brand.navy) }
                else if let icon = one.icon { Image(systemName: icon == "halaqa" ? "person.2" : symbol(icon)).font(.system(size: 14, weight: .medium)).foregroundStyle(p.accent) }
            }.frame(width: 38, height: 38).background { if now { Circle().fill(p.accentSoft).padding(-4) } }
            Text(short ? one.short : one.name).font(.plex(12.5, now ? .bold : .medium)).foregroundStyle(now ? p.head : p.muted).lineLimit(1).minimumScaleFactor(0.8).frame(height: 18 * unit / 100)
        }.frame(maxWidth: .infinity).accessibilityElement(children: .ignore).accessibilityLabel(one.said)
    }
}

/* ——— What the days hold, a line each ——— */
struct AgendaLine: Identifiable { let id: String; let day: String; let what: String; let place: String; var action: J? = nil }
/// The halaqa first, then its lessons and the week's activities, the nearest day first.
func agendaOf(_ day: StudentDay, _ today: ServerDay, girl: Bool) -> [AgendaLine] {
    var out: [AgendaLine] = []
    let own: String = girl ? "حلقتكِ" : "حلقتك"
    if let told = day.hero?.s("text") {
        // Where nothing is set yet the sky itself says it, in large letters.
        if day.steps != nil || day.verdict != nil { out.append(meetingLine(told)) }
    } else {
        let parts: [String] = (day.halaqa?.s("sub") ?? "").components(separatedBy: " · ")
        if parts.count > 2 { out.append(AgendaLine(id: "halaqa", day: parts[1], what: own, place: "مع " + parts[parts.count - 1])) }
    }
    return out + linesOf([day.lessons, day.activities], today)
}
/// «حلقتك اليوم في القاعة ١، مع الشيخ فارس» on two lines, or whole where it is written otherwise.
private func meetingLine(_ told: String) -> AgendaLine {
    if let cut = told.range(of: "، مع "), let now = told.range(of: " اليوم "), now.upperBound <= cut.lowerBound {
        return AgendaLine(id: "halaqa", day: "اليوم", what: String(told[..<now.lowerBound]) + " " + String(told[now.upperBound..<cut.lowerBound]), place: "مع " + String(told[cut.upperBound...]))
    }
    return AgendaLine(id: "halaqa", day: "اليوم", what: told, place: "")
}
func linesOf(_ chapters: [Chapter?], _ today: ServerDay) -> [AgendaLine] {
    var out: [(ahead: Int, line: AgendaLine)] = []
    for chapter in chapters {
        for row in chapter?.rows ?? [] {
            let when: String = row.s("trailing") ?? ""
            out.append((today.ahead(when) ?? 99, AgendaLine(id: row.id, day: when, what: row.s("title") ?? "", place: row.s("sub") ?? "", action: row.o("action"))))
        }
    }
    let ordered = out.enumerated().sorted { a, b in a.element.ahead == b.element.ahead ? a.offset < b.offset : a.element.ahead < b.element.ahead }
    return ordered.map { $0.element.line }
}
struct Agenda: View {
    @Environment(\.palette) private var p
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let lines: [AgendaLine]
    /// «كلّ الدروس», where the server offers it.
    var all: J? = nil
    let perform: (J?) -> Void
    @State private var open = false
    var body: some View {
        let shown: [AgendaLine] = open || lines.count <= 4 ? lines : Array(lines.prefix(4))
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(shown.enumerated()), id: \.offset) { at, line in one(line, again: at > 0 && shown[at - 1].day == line.day) }
            if shown.count < lines.count { SoftButton(label: speak("اعرض الباقي (", "اعرضي الباقي (") + ar(lines.count - shown.count) + ")") { withAnimation(.easeOut(duration: 0.2)) { open = true } }.padding(.top, 8) }
            if let all { QuietLine(label: all.s("label") ?? "", act: { perform(all.o("action")) }).frame(maxWidth: .infinity) }
        }
    }
    @ViewBuilder private func one(_ line: AgendaLine, again: Bool) -> some View {
        if let action = line.action { Button { perform(action) } label: { face(line, again, true) }.buttonStyle(Press()) } else { face(line, again, false) }
    }
    private func face(_ line: AgendaLine, _ again: Bool, _ chevron: Bool) -> some View {
        let large: Bool = unit >= 160
        let heard: String = [line.day, line.what, line.place].filter { !$0.isEmpty }.joined(separator: "، ")
        let stack: AnyLayout = large ? AnyLayout(VStackLayout(alignment: .leading, spacing: 0)) : AnyLayout(HStackLayout(alignment: .top, spacing: 14))
        return HStack(spacing: 10) {
            stack {
                Said(again ? " " : line.day, 14, 24, .bold).foregroundStyle(p.accent).frame(width: large ? nil : 58 * unit / 100, alignment: .leading)
                VStack(alignment: .leading, spacing: 0) {
                    Said(line.what, 15.5, 24, .semibold).foregroundStyle(p.head)
                    if !line.place.isEmpty { Said(line.place, 14, 22).foregroundStyle(p.muted) }
                }.multilineTextAlignment(.leading)
            }.frame(maxWidth: .infinity, alignment: .leading)
            if chevron { Chevron() }
        }
        .padding(.vertical, 9).contentShape(Rectangle())
        // A day that is not written again is still heard.
        .accessibilityElement(children: .ignore).accessibilityLabel(heard).accessibilityAddTraits(chevron ? .isButton : [])
    }
}
struct Chevron: View {
    @Environment(\.palette) private var p
    var body: some View { Image(systemName: "chevron.left").font(.system(size: 14, weight: .semibold)).foregroundStyle(p.muted.opacity(0.8)).accessibilityHidden(true) }
}

/* ——— Rows on the sheet: no box round them, a hairline between ——— */
struct RowLine: ViewModifier {
    @Environment(\.palette) private var p
    let last: Bool
    func body(content: Content) -> some View { content.overlay(alignment: .bottom) { if !last { Rectangle().fill(p.thread).frame(height: 1) } } }
}
struct RowIcon: View {
    @Environment(\.palette) private var p
    let icon: String?; let green: Bool
    var body: some View { Image(systemName: symbol(icon)).font(.system(size: 19, weight: .medium)).foregroundStyle(green ? p.head : p.accent).frame(width: 46, height: 46).background(green ? p.greenSoft : p.accentSoft, in: RoundedRectangle(cornerRadius: 16, style: .continuous)).accessibilityHidden(true) }
}
struct RowLetter: View {
    @Environment(\.palette) private var p
    let letter: String; let girl: Bool
    var body: some View { Text(letter).font(.custom("IBMPlexSansArabic-Bold", fixedSize: 18)).foregroundStyle(girl ? p.head : p.accent).frame(width: 46, height: 46).background(girl ? p.greenSoft : p.accentSoft, in: Circle()).accessibilityHidden(true) }
}
private struct PlainRow: View {
    @Environment(\.palette) private var p
    let icon: String; let green: Bool; let title: String; let sub: String; let chevron: Bool; let last: Bool
    var body: some View {
        HStack(spacing: 14) {
            RowIcon(icon: icon, green: green)
            VStack(alignment: .leading, spacing: 0) { Said(title, 16, 25, .bold).foregroundStyle(p.head); if !sub.isEmpty { Said(sub, 14, 22).foregroundStyle(p.muted) } }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            if chevron { Chevron() }
        }.padding(.vertical, 10).frame(minHeight: 68).contentShape(Rectangle()).modifier(RowLine(last: last))
    }
}
/// What was heard and how it went.
struct HeardLine: View {
    @Environment(\.palette) private var p
    let line: J; let last: Bool
    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 12) {
            Said(line.s("label") ?? "", 16, 25, .bold).foregroundStyle(p.head).frame(maxWidth: .infinity, alignment: .leading)
            Said(line.s("text") ?? "", 14, 22, .medium).foregroundStyle(line.s("tone") == "green" ? p.head : p.muted).multilineTextAlignment(.trailing)
        }.padding(.vertical, 10).frame(minHeight: 52).modifier(RowLine(last: last)).accessibilityElement(children: .combine)
    }
}
private struct QuestList: View {
    @Environment(\.palette) private var p
    let chapter: Chapter; let perform: (J?) -> Void
    var body: some View {
        let rows: [J] = chapter.rows
        VStack(alignment: .leading, spacing: 0) {
            SheetHead(chapter.head, perform: perform)
            ForEach(Array(rows.enumerated()), id: \.offset) { at, row in quest(row, at == rows.count - 1) }
        }
    }
    @ViewBuilder private func quest(_ row: J, _ last: Bool) -> some View {
        if let action = row.o("action") { Button { perform(action) } label: { face(row, last) }.buttonStyle(Press()) } else { face(row, last) }
    }
    private func face(_ row: J, _ last: Bool) -> some View {
        let done: Bool = row.s("icon") == "check", parts: [String] = [row.s("title") ?? "", row.s("sub") ?? "", row.s("trailing") ?? ""]
        let heard: String = (done ? "تمّت: " : "") + parts.filter { !$0.isEmpty }.joined(separator: "، ")
        return HStack(spacing: 14) {
            if done { TickDisc(size: 26) } else { Circle().strokeBorder(Brand.blue300, lineWidth: 2).frame(width: 26, height: 26) }
            VStack(alignment: .leading, spacing: 0) { Said(row.s("title") ?? "", 16, 25, .bold).foregroundStyle(p.head); if let sub = row.s("sub"), !sub.isEmpty { Said(sub, 14, 22).foregroundStyle(p.muted) } }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            if let gain = row.s("trailing") { Text(gain).font(.plex(15, .bold)).foregroundStyle(p.accent) }
        }.padding(.vertical, 8).frame(minHeight: 52).contentShape(Rectangle()).modifier(RowLine(last: last)).accessibilityElement(children: .combine).accessibilityLabel(heard)
    }
}
/// The halaqa's garden: a thin bar with its name and what it says.
struct ThinMeter: View {
    @Environment(\.palette) private var p
    let b: J
    var body: some View {
        let share: Double = min(1, max(0, (b.d("value") ?? 0) / max(1, b.d("max") ?? 1)))
        VStack(spacing: 8) {
            HStack { Said(b.s("label") ?? "", 14, 22, .medium).foregroundStyle(p.muted); Spacer(minLength: 8); Text(rtl(b.s("text") ?? "")).font(.plex(14, .bold)).foregroundStyle(p.head) }
            FillBar(share: share, color: Brand.green, track: p.accentSoft, height: 8)
        }.accessibilityElement(children: .combine)
    }
}
/// A row as the server writes it, with whatever it offers: a touch, one quiet word at its end, or its choices under it.
struct SheetRow: View {
    @Environment(\.palette) private var p
    let row: J
    var title: String? = nil
    let last: Bool
    let perform: (J?) -> Void
    @State private var touched: String?
    private var segments: [J] { row.a("segments") }
    private var single: J? { segments.count == 1 ? segments[0] : nil }
    private func isOn(_ s: J) -> Bool { guard let touched else { return s.b("selected") }; return touched == s.s("label") && !s.b("selected") }
    private func touch(_ s: J) {
        if s.o("action")?.o("confirm") == nil { touched = s.s("label"); Task { try? await Task.sleep(nanoseconds: 4_000_000_000); touched = nil } }
        perform(s.o("action"))
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            // A word of its own at the end is not part of the row's touch.
            HStack(spacing: 12) {
                if let action = row.o("action") { Button { perform(action) } label: { line }.buttonStyle(Press()) } else { line }
                if let single { quiet(single) }
            }
            if segments.count > 1 { ChoiceTrack(parts: segments, wide: true, isOn: isOn, touch: touch).padding(.leading, 60) }
        }.padding(.vertical, 10).frame(minHeight: 68).modifier(RowLine(last: last))
    }
    private var line: some View {
        HStack(spacing: 14) {
            if let avatar = row.o("avatar") { RowLetter(letter: (row.s("title") ?? "").isEmpty ? avatar.s("letter") ?? "" : letterOf(row.s("title") ?? ""), girl: avatar.b("girl")) } else { RowIcon(icon: row.s("icon"), green: row.s("tone") == "green") }
            VStack(alignment: .leading, spacing: 0) {
                Said(title ?? row.s("title") ?? "", 16, 25, .bold).foregroundStyle(p.head)
                if let sub = row.s("sub"), !sub.isEmpty { Said(sub, 14, 22).foregroundStyle(p.muted).lineLimit(3) }
            }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            if let badge = row.i("badge"), badge > 0 { Text(ar(badge)).font(.plex(13, .bold)).foregroundStyle(Brand.navy).padding(.horizontal, 9).frame(minHeight: 22).background(Brand.green, in: Capsule()) }
            if let trailing = row.s("trailing"), !trailing.isEmpty { Text(trailing).font(.plex(14, .semibold)).foregroundStyle(p.muted) }
            else if row.o("action") != nil && single == nil { Chevron() }
        }.contentShape(Rectangle())
    }
    private func quiet(_ s: J) -> some View {
        Button { touch(s) } label: {
            Text(s.s("label") ?? "").font(.plex(14, .bold)).foregroundStyle(s.s("tone") == "green" ? p.head : p.muted).padding(.horizontal, 16).frame(minHeight: 40)
                .background(s.s("tone") == "green" ? p.greenSoft : p.tint, in: Capsule()).frame(minHeight: 44).contentShape(Rectangle())
        }.buttonStyle(Press()).fixedSize()
    }
}
/// One choice at a time on one quiet track. The chosen one is filled: the logo's green for what is good, its blue, or navy.
struct ChoiceTrack: View {
    @Environment(\.palette) private var p
    let parts: [J]; let wide: Bool; let isOn: (J) -> Bool; let touch: (J) -> Void
    var body: some View { HStack(spacing: 0) { ForEach(parts) { s in part(s) } }.padding(3).background(p.tint, in: RoundedRectangle(cornerRadius: 16, style: .continuous)) }
    private func fill(_ tone: String?) -> Color { switch tone { case "green": return Brand.green; case "warn": return p.dark ? Brand.skyEnd : Brand.navy; default: return Brand.blue } }
    private func part(_ s: J) -> some View {
        let on: Bool = isOn(s), green: Bool = s.s("tone") == "green"
        let ink: Color = on ? (green ? Brand.navy : .white) : wide && green ? p.accent : p.muted
        return Button { UISelectionFeedbackGenerator().selectionChanged(); touch(s) } label: {
            Text(s.s("label") ?? "").font(.plex(wide ? 14 : 13, wide && green ? .bold : .semibold)).lineLimit(1).minimumScaleFactor(0.7).foregroundStyle(ink)
                .padding(.horizontal, wide ? 4 : 9).frame(maxWidth: wide ? .infinity : nil, minHeight: 40).background(on ? fill(s.s("tone")) : .clear, in: RoundedRectangle(cornerRadius: 13, style: .continuous)).padding(.vertical, 2).contentShape(Rectangle())
        }.buttonStyle(Press()).animation(.easeOut(duration: 0.18), value: on).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/* ——————————————————— The parent ——————————————————— */
struct ParentDay {
    let hero, kids, came, verdict, stages, empty, line, leave, file, another, request: J?
    let notes, buttons: [J]
    let asks, lessons, activities, meets: Chapter?
    let rest: [J]
    init(_ blocks: [J]) {
        var parts = Parts(blocks)
        hero = parts.take("hero"); kids = parts.take("kids"); notes = parts.all("note")
        asks = parts.chapter("تحتاجكم"); came = parts.take("stats"); verdict = parts.take("verdict")
        lessons = parts.chapter("دروس الحلقة"); activities = parts.chapter("أنشطة الأسبوع"); meets = parts.chapter("مواعيدكم")
        stages = parts.take("stages"); request = stages == nil ? nil : parts.take("section", { ($0.s("title") ?? "").hasPrefix("طلب ") })
        line = parts.row("line"); leave = parts.row("leave"); file = parts.row("file"); another = parts.row("another")
        buttons = parts.all("buttons").flatMap { $0.a("items") }
        empty = parts.take("empty")
        rest = parts.left
    }
    var kid: J? { kids?.a("items").first { $0.b("selected") } ?? kids?.a("items").first }
    var name: String {
        if let name = kid?.s("name") { return name }
        if let file = file?.s("title") { return file.replacingOccurrences(of: "ملف ", with: "") }
        return (request?.s("title") ?? "").replacingOccurrences(of: "طلب ", with: "")
    }
    /// The absence that no one has explained, and what the child needs to be heard at home.
    var absence: J? { notes.first { $0.s("tone") == "warn" } }
    var homework: J? { notes.first { $0.s("icon") == "listen" } }
    /// Every other note: a second absence, or something the server says for the first time.
    var otherNotes: [J] { notes.filter { $0.id != absence?.id && $0.id != homework?.id } }
    /// Whether the child is a girl, from the first thing that tells; nil when nothing does.
    var girl: Bool? {
        if let kid { return kid.b("girl") }
        if let sub = leave?.s("sub") { return sub.contains("تحضر") }
        return homework?.o("action")?.o("action")?.o("target").map { $0.b("girl") }
    }
    var attended: String { came?.a("items").first?.s("value") ?? "" }
    var present: Bool { attended.hasPrefix("حضر") }
}
/// The one sentence of the day; what stands out in it is the mark alone.
struct Sentence: Equatable { var before = ""; var strong = ""; var after = ""; var whole: String { before + strong + after } }
func parentSentence(_ day: ParentDay) -> Sentence {
    let her: Bool = day.girl ?? false
    if day.stages != nil {
        if let closed = day.request?.s("sub"), !closed.isEmpty { return Sentence(before: closed + ".") }
        let now: J? = day.stages?.a("items").first { $0.s("state") == "now" }
        return Sentence(before: [now?.s("label") ?? "", now?.s("text") ?? ""].filter { !$0.isEmpty }.joined(separator: ": "))
    }
    if let empty = day.empty, day.came == nil { return Sentence(before: empty.s("text") ?? "") }
    if let absence = day.absence {
        let whole: String = [absence.s("title") ?? "", absence.s("text") ?? ""].filter { !$0.isEmpty }.joined(separator: ". ")
        // He came today, and another day waits for its reason: both are said.
        guard day.present else { return Sentence(before: whole) }
        var said: Sentence = daySentence(day, her)
        said.after += "\n" + (absence.s("title") ?? "") + "."
        return said
    }
    return day.came == nil ? Sentence(before: "لا لقاء اليوم.") : daySentence(day, her)
}
private func daySentence(_ day: ParentDay, _ her: Bool) -> Sentence {
    let items: [J] = day.came?.a("items") ?? [], mark: String = items.count > 1 ? items[1].s("value") ?? "—" : "—"
    let told: String = (day.verdict?.s("title") ?? "").replacingOccurrences(of: " · ", with: "، ")
    if day.attended.hasPrefix("غاب") { return Sentence(before: day.attended + " اليوم.") }
    if day.attended.hasPrefix("مستأذن") { return Sentence(before: her ? "مستأذنةٌ اليوم." : "مستأذنٌ اليوم.") }
    if mark != "—" {
        if numberIn(mark) != nil && day.verdict?.s("big") != nil {
            let whose: String = her ? "درجتها" : "درجته", rest: String = told.isEmpty ? "." : ": " + told + "."
            let start: String = day.present ? day.attended + " اليوم، و" + whose + " " : whose + " اليوم "
            return Sentence(before: start, strong: mark, after: rest)
        }
        let start: String = day.present ? day.attended + " اليوم. " : "", how: String = told.isEmpty ? mark : told
        return Sentence(before: start + how + ".")
    }
    if day.present { return Sentence(before: day.attended + (her ? " اليوم، وتقريرها لم يصل بعد." : " اليوم، وتقريره لم يصل بعد.")) }
    return Sentence(before: her ? "لم يُسجَّل حضورها اليوم بعد." : "لم يُسجَّل حضوره اليوم بعد.")
}
/// What the teacher last wrote of this child, among the notices.
struct TeacherWord: Equatable { let text: String; let when: String }
func teacherWord(_ alerts: J?, of name: String) -> TeacherWord? {
    let rows: [J] = (alerts?.o("screen")?.a("blocks") ?? []).flatMap { $0.a("rows") }
    guard !name.isEmpty, let row = rows.first(where: { ($0.s("id") ?? "").hasPrefix("msg-") && ($0.s("title") ?? "").hasSuffix(" " + name) }), let text = row.s("sub"), !text.isEmpty else { return nil }
    return TeacherWord(text: text, when: row.s("trailing") ?? "")
}
/// A day of the notebook: its name, its mark or how it went, and where a touch leads.
struct MeetingDay: Identifiable { enum How { case mark(String), came, absent, excused, none }; let id: String; let name: String; let how: How; let said: String; let action: J? }
/// The five last days, the oldest first, and today at their end.
func meetingsOf(_ notebook: J?, _ today: ServerDay, came: Bool) -> [MeetingDay] {
    let rows: [J] = (notebook?.o("screen")?.a("blocks") ?? []).first { $0.type == "rows" }?.a("rows") ?? []
    let past: [J] = Array(rows.filter { ($0.s("id") ?? "") < today.iso }.prefix(5).reversed())
    guard past.count > 1 else { return [] }
    var out: [MeetingDay] = []
    for row in past {
        let name: String = (row.s("title") ?? "").split(separator: " ").first.map(String.init) ?? "", sub: String = row.s("sub") ?? ""
        let how: MeetingDay.How
        if let mark = row.s("trailing") { how = .mark(mark) } else if sub.hasPrefix("غاب") { how = .absent } else if sub == "بعذر" { how = .excused } else { how = .came }
        out.append(MeetingDay(id: row.id, name: name, how: how, said: [row.s("title") ?? "", row.s("trailing") ?? "", sub].filter { !$0.isEmpty }.joined(separator: "، "), action: row.o("action")))
    }
    let own: J? = rows.first { $0.s("id") == today.iso }
    out.append(MeetingDay(id: "today", name: "اليوم", how: came ? .came : .none, said: came ? "اليوم، حضور" : "اليوم", action: own?.o("action")))
    return out
}

struct ParentHome: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let day: ParentDay; let rev: Int; let reach: Reach
    @State private var notebook: J?
    @State private var alerts: J?
    private var her: Bool { day.girl ?? false }
    private var today: ServerDay { ServerDay(day.hero?.s("eyebrow")) }
    private var word: TeacherWord? { day.line == nil ? nil : teacherWord(alerts, of: day.name) }
    private var teacher: String { (day.line?.s("title") ?? "").hasSuffix("المعلّمة") ? "المعلّمة" : "المعلّم" }

    var body: some View {
        SkyPage(id: "parent", title: day.name.isEmpty ? "الرئيسية" : day.name, go: go, refresh: { await reach.reload(); await more() }) { room in
            ParentSky(day: day, room: room, girl: day.girl, reach: reach)
        } sheet: { room in page(room) }
        .task(id: "\(session.chosen["student"] ?? "")|\(rev)") { await more() }
        .modifier(Announces(sentence: parentSentence(day).whole))
    }
    /// The notebook and the notices are asked for once the home itself is shown; if they do not come, their parts are not there.
    private func more() async {
        guard day.line != nil else { return }
        let params: [String: String] = session.chosen["student"].map { ["student": $0] } ?? [:]
        notebook = session.cached(Session.key("notebook", params))
        alerts = session.cached(Session.key("alerts", [:]))
        if let fresh = try? await session.screen("notebook", params: params, aside: true) { notebook = fresh }
        if Task.isCancelled { return }
        if let fresh = try? await session.screen("alerts", params: [:], aside: true) { alerts = fresh }
    }

    /* The button. */
    private enum Lead { case absence, homework, pledge, message, line, empty, news, nothing }
    private var lead: Lead {
        if day.absence?.o("action") != nil { return .absence }
        if day.homework?.o("action") != nil { return .homework }
        if !day.buttons.isEmpty { return .pledge }
        if let line = day.line { return (line.i("badge") ?? 0) > 0 ? .message : .line }
        if day.empty?.o("action") != nil { return .empty }
        // While an application goes from hand to hand, what is new of it comes among the notices.
        let told: Bool = session.shell?.a("tabs").contains { $0.s("id") == "alerts" } ?? false
        return day.stages != nil && told ? .news : .nothing
    }
    private var go: Go? {
        switch lead {
        case .absence: return made(day.absence?.o("action"), icon: "leave", label: nil)
        case .homework: return made(day.homework?.o("action"), icon: "mic", label: her ? "سمّعوا لها في البيت" : nil)
        case .pledge: return made(day.buttons.first, icon: day.buttons.first?.s("icon") ?? "edit", label: nil)
        case .message: return Go(label: "اقرأ رسالة " + teacher, icon: symbol("message"), short: "اقرأ رسالة", run: { reach.perform(day.line?.o("action")) })
        case .line: return Go(label: "تواصل مع " + teacher, icon: symbol("message"), short: "تواصل", run: { reach.perform(day.line?.o("action")) })
        case .empty: return made(day.empty?.o("action"), icon: "plus", label: nil)
        case .news: return Go(label: "اقرأ الإشعارات", icon: symbol("bell"), short: "الإشعارات", run: { reach.tab("alerts") })
        case .nothing: return nil
        }
    }
    private func made(_ part: J?, icon: String, label: String?) -> Go {
        let said: String = label ?? part?.s("label") ?? ""
        return Go(label: said, icon: symbol(icon), short: said.split(separator: " ").prefix(2).joined(separator: " "), run: { reach.perform(part?.o("action")) })
    }

    /* The page. */
    private func page(_ room: SkyRoom) -> some View {
        VStack(spacing: 0) {
            if lead == .homework, let text = day.homework?.s("text") { need(text).padding(.top, 42).padding(.bottom, -8).accessibilitySortPriority(1.5) } else { Color.clear.frame(height: 30) }
            SheetColumns(room: room) {
                asks
                if let word { WordBox(word: word, teacher: teacher, woman: her, fresh: (day.line?.i("badge") ?? 0) > 0) { reach.perform(day.line?.o("action")) }.padding(.top, 32) }
                meetings
                if day.stages != nil { road }
            } second: {
                appointments
                if !linesOf([day.lessons, day.activities], today).isEmpty {
                    SheetHead(title: day.activities?.head.s("title") ?? day.lessons?.head.s("title") ?? "")
                    Agenda(lines: linesOf([day.lessons, day.activities], today), all: day.lessons?.head.o("action") ?? day.activities?.head.o("action"), perform: reach.perform).padding(.top, 4)
                }
                Leftover(blocks: day.rest, reach: reach)
                foot
            }
        }
    }
    /// «يراجع الفتح ٦–١٠»: what he goes over, his verb quiet and the place in ink.
    private func need(_ text: String) -> some View {
        let words: [String] = text.split(separator: " ", maxSplits: 1).map(String.init)
        let place: String = words.count > 1 ? " " + words[1] : ""
        let verb: Text = Text(words.first ?? "").font(.plex(15, .medium)).foregroundStyle(p.muted)
        let what: Text = Text(place).font(.plex(15, .bold)).foregroundStyle(p.head)
        return (verb + what).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true).padding(.horizontal, 24).frame(minHeight: 26)
    }
    /// The notes that the button does not carry.
    private var notes: [J] {
        var out: [J] = []
        if lead != .homework, let homework = day.homework { out.append(homework) }
        if lead != .absence, let absence = day.absence { out.append(absence) }
        return out + day.otherNotes
    }
    /// What needs their hand: rewards asked for, and those notes.
    @ViewBuilder private var asks: some View {
        let rows: [J] = day.asks?.rows ?? []
        if !rows.isEmpty || !notes.isEmpty {
            if let head = day.asks?.head { SheetHead(head, perform: reach.perform) } else { SheetHead(title: "تحتاجكم") }
            ForEach(Array(notes.enumerated()), id: \.offset) { at, note in NoteRow(note: note, her: her, last: at == notes.count - 1 && rows.isEmpty, perform: reach.perform) }
            ForEach(Array(rows.enumerated()), id: \.offset) { at, row in SheetRow(row: row, last: at == rows.count - 1, perform: reach.perform) }
        }
    }
    @ViewBuilder private var meetings: some View {
        let list: [MeetingDay] = meetingsOf(notebook, today, came: day.present)
        if !list.isEmpty {
            SheetHead(title: "آخر اللقاءات")
            MeetingBeads(days: list, perform: reach.perform).padding(.top, 14)
        } else if let heard = day.verdict?.a("lines"), !heard.isEmpty {
            // Without the notebook what was heard today is written out here, for it is found nowhere else on this page.
            SheetHead(title: day.verdict?.s("eyebrow") ?? "تقرير اليوم")
            ForEach(Array(heard.enumerated()), id: \.offset) { at, line in HeardLine(line: line, last: at == heard.count - 1) }
        }
    }
    private struct Appointment { let row: J; let title: String? }
    private var dates: [Appointment] {
        var out: [Appointment] = []
        for row in day.meets?.rows ?? [] { out.append(Appointment(row: row, title: nil)) }
        // The line with the teacher stays here whenever neither the button nor his word leads to it.
        let speaks: Bool = lead == .message || lead == .line || word != nil
        if !speaks, let line = day.line { out.append(Appointment(row: line, title: nil)) }
        if let leave = day.leave { out.append(Appointment(row: leave, title: "استئذان جديد")) }
        if !hasFile, let file = day.file { out.append(Appointment(row: file, title: nil)) }
        return out
    }
    @ViewBuilder private var appointments: some View {
        let list: [Appointment] = dates
        if !list.isEmpty {
            if let head = day.meets?.head { SheetHead(head, perform: reach.perform) } else { SheetHead(title: "مواعيدكم") }
            VStack(spacing: 0) { ForEach(list.indices, id: \.self) { at in SheetRow(row: list[at].row, title: list[at].title, last: at == list.count - 1, perform: reach.perform) } }.padding(.top, 4)
        }
    }
    private var hasFile: Bool { session.shell?.a("tabs").contains { $0.s("id") == "file" } ?? false }
    /// The whole road of an application, stage after stage.
    private var road: some View {
        let items: [J] = day.stages?.a("items") ?? []
        return VStack(alignment: .leading, spacing: 0) {
            SheetHead(title: "مراحل الطلب", sub: day.request?.s("sub"))
            VStack(alignment: .leading, spacing: 0) { ForEach(Array(items.enumerated()), id: \.offset) { at, item in RoadStep(number: at + 1, item: item, last: at == items.count - 1) } }.padding(.top, 8)
        }
    }
    private var foot: some View {
        VStack(spacing: 0) {
            ForEach(Array(day.buttons.dropFirst(lead == .pledge ? 1 : 0).enumerated()), id: \.offset) { _, item in QuietLine(label: item.s("label") ?? "", act: { reach.perform(item.o("action")) }) }
            if let another = day.another { QuietLine(label: another.s("title") ?? "", act: { reach.perform(another.o("action")) }) }
        }.frame(maxWidth: .infinity).padding(.top, 24)
    }
}
private struct NoteRow: View {
    let note: J; let her: Bool; let last: Bool; let perform: (J?) -> Void
    private var listen: Bool { note.s("icon") == "listen" }
    private var title: String { listen ? (her ? "سمّعوا لها في البيت" : "سمّعوا له في البيت") : note.s("title") ?? "" }
    var body: some View {
        if let action = note.o("action") { Button { perform(action.o("action")) } label: { face(true) }.buttonStyle(Press()) } else { face(false) }
    }
    private func face(_ touched: Bool) -> some View { PlainRow(icon: listen ? "mic" : note.s("icon") ?? "info", green: listen || note.s("tone") == "green", title: title, sub: note.s("text") ?? "", chevron: touched, last: last) }
}
private struct RoadStep: View {
    @Environment(\.palette) private var p
    let number: Int; let item: J; let last: Bool
    var body: some View {
        let state: String = item.s("state") ?? "next", done: Bool = state == "done", now: Bool = state == "now"
        HStack(alignment: .top, spacing: 14) {
            VStack(spacing: 0) {
                ZStack {
                    Circle().fill(done ? Brand.green : p.sheet)
                    Circle().strokeBorder(done ? Brand.green : now ? p.accent : p.thread, lineWidth: 2)
                    if done { Image(systemName: "checkmark").font(.system(size: 11, weight: .bold)).foregroundStyle(Brand.navy) } else { Text(ar(number)).font(.custom("IBMPlexSansArabic-SemiBold", fixedSize: 12)).foregroundStyle(now ? p.accent : p.muted) }
                }.frame(width: 26, height: 26).background { if now { Circle().fill(p.accentSoft).padding(-4) } }
                if !last { Rectangle().fill(done ? Brand.green : p.thread).frame(width: 2.5).frame(minHeight: 18) }
            }
            VStack(alignment: .leading, spacing: 0) {
                Said(item.s("label") ?? "", 15.5, 26, now ? .bold : .medium).foregroundStyle(now || done ? p.head : p.muted)
                if now, let text = item.s("text") { Said(text, 14, 22).foregroundStyle(p.muted) }
            }.padding(.bottom, last ? 0 : 12)
        }.accessibilityElement(children: .combine).accessibilityLabel((item.s("label") ?? "") + (done ? "، تمّت" : now ? "، الآن" : "، بعدها"))
    }
}
/// The teacher's own words, and he beside them.
private struct WordBox: View {
    @Environment(\.palette) private var p
    let word: TeacherWord; let teacher: String; let woman: Bool; let fresh: Bool; let open: () -> Void
    var body: some View {
        Button(action: open) {
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 10) {
                    Said("كلمة " + teacher, 14, 22, .bold).foregroundStyle(p.accent)
                    Said(word.when, 13, 22).foregroundStyle(p.muted)
                    if fresh { Text("جديدة").font(.plex(12, .bold)).foregroundStyle(Brand.navy).padding(.horizontal, 9).frame(minHeight: 20).background(Brand.green, in: Capsule()) }
                }
                Said(word.text, 17, 28, .semibold).foregroundStyle(p.head).lineLimit(3).multilineTextAlignment(.leading)
            }
            .frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 18).padding(.trailing, 110).padding(.top, 16).padding(.bottom, 18).frame(minHeight: 112, alignment: .topLeading)
            .background(alignment: .bottomTrailing) { Art(woman ? "teacher-woman" : "teacher-man").frame(width: 88).padding(.trailing, 10).padding(.bottom, -4) }
            .background(p.tint).clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous)).contentShape(Rectangle())
        }.buttonStyle(Press()).accessibilityElement(children: .combine).accessibilityAddTraits(.isButton)
    }
}
private struct MeetingBeads: View {
    let days: [MeetingDay]; let perform: (J?) -> Void
    var body: some View { MeetingRow(days: days, perform: perform).dynamicTypeSize(...DynamicTypeSize.xxLarge) }
}
private struct MeetingRow: View {
    @Environment(\.palette) private var p
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 100
    let days: [MeetingDay]; let perform: (J?) -> Void
    var body: some View {
        HStack(alignment: .top, spacing: 0) { ForEach(days) { one in bead(one) } }
            .background(alignment: .top) { Capsule().fill(p.thread).frame(height: 2.5).padding(.horizontal, 30).padding(.top, 22) }
    }
    @ViewBuilder private func bead(_ one: MeetingDay) -> some View {
        if let action = one.action { Button { perform(action) } label: { face(one) }.buttonStyle(Press()).accessibilityLabel(one.said) } else { face(one).accessibilityElement(children: .ignore).accessibilityLabel(one.said) }
    }
    private func face(_ one: MeetingDay) -> some View {
        let now: Bool = one.id == "today"
        return VStack(spacing: 6) {
            ZStack { disc(one.how, now) }.frame(width: 46, height: 46).background { if now { Circle().fill(p.accentSoft).padding(-4) } }
            Text(one.name).font(.plex(12.5, now ? .bold : .medium)).foregroundStyle(now ? p.head : p.muted).lineLimit(1).minimumScaleFactor(0.75).frame(height: 18 * unit / 100)
        }.frame(maxWidth: .infinity).contentShape(Rectangle())
    }
    @ViewBuilder private func disc(_ how: MeetingDay.How, _ now: Bool) -> some View {
        if now { Circle().fill(p.sheet); Circle().strokeBorder(p.accent, lineWidth: 2) }
        switch how {
        case .mark(let mark): if !now { Circle().fill(p.greenSoft) }; Text(mark).font(.custom("IBMPlexSansArabic-Bold", fixedSize: 16)).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.6).padding(4)
        case .came: if !now { Circle().fill(p.greenSoft) }; Image(systemName: "checkmark").font(.system(size: 15, weight: .semibold)).foregroundStyle(now ? p.accent : p.head)
        case .absent: Circle().fill(p.sheet); Circle().strokeBorder(Brand.blue300, style: StrokeStyle(lineWidth: 2, dash: [5, 4]))
        case .excused: Circle().fill(p.sheet); Circle().strokeBorder(p.thread, lineWidth: 2); Image(systemName: symbol("leave")).font(.system(size: 16, weight: .medium)).foregroundStyle(p.accent)
        case .none: EmptyView()
        }
    }
}

/* Their sky. */
private struct ParentSky: View {
    let day: ParentDay; let room: SkyRoom; let girl: Bool?; let reach: Reach
    /// The curves of the bubble's heart: on an absence it is left out.
    private var hidden: Set<Int> {
        var out: Set<Int> = [0, 1, 2]
        if day.absence != nil || day.attended.hasPrefix("غاب") { out.formUnion(girl == true ? [39, 40] : [47, 48]) }
        return out
    }
    private var greeting: String { [day.hero?.s("title") ?? "السلام عليكم،", day.hero?.s("name") ?? ""].joined(separator: " ").trimmingCharacters(in: .whitespaces) }
    var body: some View {
        let told: Sentence = parentSentence(day), kids: [J] = day.kids?.a("items") ?? []
        VStack(alignment: .leading, spacing: 0) {
            SkyTop(greeting: greeting, top: room.top, spoken: kids.count > 1 ? nil : greeting + " " + (day.name.isEmpty ? day.empty?.s("title") ?? "" : day.name), account: reach.account) {
                if kids.count > 1 { NameSwitch(choices: kids.map { NameSwitch.Choice(id: $0.id, name: $0.s("name") ?? "", status: $0.s("status") ?? "") }, chosen: day.kid?.id ?? "") { id in reach.perform(kids.first { $0.id == id }?.o("action")) } }
                else if !day.name.isEmpty { NameLine(name: day.name, room: room.box - 135) }
                else if let empty = day.empty { Said(empty.s("title") ?? "", 30, 42, .bold).foregroundStyle(.white) }
            }
            sentence(told).padding(.horizontal, 24).padding(.top, 4).accessibilitySortPriority(3).comes(.words)
            if let stages = day.stages { StageBeads(items: stages.a("items")).padding(.horizontal, 24).padding(.top, 12) }
            Spacer(minLength: 6)
            scene
        }
        .padding(.bottom, 44)
        .frame(maxWidth: room.box, minHeight: room.top + 385, alignment: .topLeading)
        .background { ground }
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
    }
    private func sentence(_ told: Sentence) -> some View {
        let words: Text = Text(told.before) + Text(told.strong).font(.plex(17, .bold)) + Text(told.after)
        return words.font(.plex(17, .medium)).lineSpacing(2.5).foregroundStyle(.white).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
    }
    private var middle: CGFloat { room.box / 2 }
    /// The two of them on our rug; where nothing says whether it is a boy or a girl, the mushaf alone, and no guess.
    @ViewBuilder private var scene: some View {
        ZStack {
            if let girl { Art(girl ? "welcome-family-girl" : "welcome-family", part: CGRect(x: 88, y: 22, width: 276, height: 218), without: hidden).frame(width: 260, height: 260 * 218 / 276).offset(x: -4) }
            else { Art("mushaf-stand").frame(width: 176).frame(height: 205, alignment: .bottom).offset(y: -14) }
        }.environment(\.layoutDirection, .leftToRight).frame(maxWidth: .infinity).comes(.scene)
    }
    private var ground: some View {
        ZStack {
            Rings().modifier(FromFoot(left: middle - Rings.width / 2, foot: 62 - Rings.height / 2)).comes(.light)
            Glow(radius: 190, strength: 0.6).modifier(FromFoot(left: middle - 190, foot: 150 - 190)).comes(.light)
            GreenRug(width: 308, shaded: girl == nil).modifier(FromFoot(left: middle - 154, foot: 102 - 308 * 71 / 320)).comes(.scene)
        }
    }
}
/// Where the application stands: a small bead for each stage, on one thread.
private struct StageBeads: View {
    let items: [J]
    var body: some View {
        HStack(spacing: 14) { ForEach(Array(items.enumerated()), id: \.offset) { _, item in bead(item.s("state") ?? "next") } }
            .background { Capsule().fill(Color.white.opacity(0.3)).frame(height: 2).padding(.horizontal, 6) }.accessibilityHidden(true)
    }
    private func bead(_ state: String) -> some View {
        let now: Bool = state == "now"
        return Circle().fill(state == "done" ? Brand.green : now ? .white : Brand.blue300).frame(width: 14, height: 14).background { if now { Circle().fill(Color.white.opacity(0.22)).padding(-5) } }
    }
}

/* ——————————————————— The teacher and the supervisor ——————————————————— */
struct TeacherDay {
    let hero, filter, stats, steps, note, empty, list: J?
    let presence, waiting: Chapter?
    let buttons: [J]
    let rest: [J]
    /// Whoever is away with leave today.
    let away: Set<String>
    /// Whoever has no mark yet, and may be made present at once.
    let unmarkedCount: Int
    init(_ blocks: [J]) {
        away = awayToday(blocks); unmarkedCount = unmarked(blocks).count
        var parts = Parts(blocks)
        hero = parts.take("hero"); filter = parts.take("filter"); stats = parts.take("stats"); steps = parts.take("steps"); note = parts.take("note"); empty = parts.take("empty")
        waiting = parts.chapter("بانتظارك")
        presence = parts.chapter("الحضور")
        // Once it is closed, or before its day, the same list comes with no heading of its own.
        if let own = presence?.block { list = own }
        else { list = parts.take("rows", { block in block.a("rows").isEmpty || block.a("rows").contains { $0.o("avatar") != nil } }) }
        buttons = parts.all("buttons").flatMap { $0.a("items") }
        rest = parts.left
    }
    var rows: [J] { list?.a("rows") ?? [] }
    var sitters: [Sitter] { sittersOf(rows, away: away) }
    /// The sitting is open: each row still offers its choices.
    var open: Bool { rows.contains { !$0.a("segments").isEmpty } }
    /// Nobody has a mark yet, neither present nor absent.
    var untouched: Bool { open && unmarkedCount > 0 && !rows.contains { row in row.s("trailing") != nil || row.a("segments").contains { $0.b("selected") } } }
    var close: J? { buttons.first { $0.o("action")?.s("name") == "closeSitting" } }
    var others: [J] { buttons.filter { $0.id != close?.id || $0.s("label") != close?.s("label") } }
}
enum SittingState { case nobody, off, closed, before, turn, allHeard, noTurn }
func sittingState(_ day: TeacherDay) -> SittingState {
    if day.empty != nil && day.rows.isEmpty { return .nobody }
    if let note = day.note, !day.open { return note.s("tone") == "green" ? .closed : .off }
    if day.untouched { return .before }
    if day.steps != nil { return .turn }
    let all: [Sitter] = day.sitters, came: Int = all.filter(\.here).count, heard: Int = all.filter { $0.standing == .heard }.count
    return came > 0 && heard >= came ? .allHeard : .noTurn
}
/// «حضر اثنان من ٣، ولم يُسمَّع لأحدٍ بعد»، «حضر ٧ من ٩، وسُمّع لثلاثة».
func presenceLine(_ all: [Sitter]) -> String {
    let her: Bool = !all.isEmpty && all.allSatisfy(\.girl), came: Int = all.filter(\.here).count, heard: Int = all.filter { $0.standing == .heard }.count
    let of: String = " من " + ar(all.count)
    var line: String
    switch came {
    case 0: return her ? "لم تحضر واحدةٌ بعد" : "لم يحضر أحدٌ بعد"
    case 1: line = (her ? "حضرت واحدةٌ" : "حضر واحدٌ") + of
    case 2: line = (her ? "حضرت اثنتان" : "حضر اثنان") + of
    default: line = (her ? "حضرت " : "حضر ") + ar(came) + of
    }
    let his: [String] = ["", "واحد", "اثنين", "ثلاثة", "أربعة", "خمسة", "ستّة", "سبعة", "ثمانية", "تسعة", "عشرة"]
    let hers: [String] = ["", "واحدة", "اثنتين", "ثلاث", "أربع", "خمس", "ستّ", "سبع", "ثمانٍ", "تسع", "عشر"]
    if heard == 0 { line += her ? "، ولم يُسمَّع لواحدةٍ بعد" : "، ولم يُسمَّع لأحدٍ بعد" }
    else if heard <= 10 { line += "، وسُمّع ل" + (her ? hers : his)[heard] }
    else { line += "، وسُمّع لـ" + ar(heard) }
    return line
}

struct TeacherHome: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var letters
    let day: TeacherDay; let reach: Reach
    @State private var picked: String?
    @State private var tool: Tool?
    /// What waits for the draw's page to close before it is done.
    @State private var after: J?
    private enum Tool: String, Identifiable { case draw, timer; var id: String { rawValue } }
    private var state: SittingState { sittingState(day) }
    private var halaqa: String { picked ?? day.filter?.s("value") ?? "" }
    private var options: [J] { day.filter?.a("options") ?? [] }
    private var called: String { calledBy(day.hero?.s("name"), session.shell?.s("name")) ?? "" }
    private var halaqaName: String { options.first { $0.s("value") == halaqa }?.s("label") ?? "" }
    private var main: J? { day.steps?.o("primary") }

    var body: some View {
        SkyPage(id: "teacher", title: halaqaName.isEmpty ? called : halaqaName, go: go, refresh: reach.reload) { room in
            TeacherSky(day: day, state: state, room: room, greeting: greeting, choices: choices, chosen: halaqa, own: called, middle: middle, pick: pick, perform: reach.perform, account: reach.account)
        } sheet: { room in page(room) }
        .onChange(of: day.filter?.s("value")) { _, _ in picked = nil }
        .fullScreenCover(item: $tool, onDismiss: { if let next = after { after = nil; reach.perform(next) } }) { one in
            Group {
                if one == .draw { DrawScreen(sitters: day.sitters, subs: subs, halaqa: day.filter?.s("value") ?? "one") { next in after = next; tool = nil } }
                else { TimerScreen(of: turn) }
            }.modifier(Covering()).dynamicTypeSize(letters).environmentObject(session).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft)
        }
        .modifier(Announces(sentence: middle.title + "، " + middle.sub))
    }
    /// Whose turn the timer counts: the one drawn, until he has been heard; otherwise the next.
    private var turn: String? {
        if let drawn = DrawBook.shared.last, day.sitters.contains(where: { $0.name == drawn && $0.standing != .heard }) { return drawn }
        return day.steps?.s("title")
    }
    /// With one halaqa nothing sends its name: the line is his own.
    private var greeting: String { options.count > 1 ? (day.hero?.s("title") ?? "السلام عليكم،") + " " + called : day.hero?.s("title") ?? "السلام عليكم،" }
    private var choices: [NameSwitch.Choice] { options.map { NameSwitch.Choice(id: $0.s("value") ?? "", name: $0.s("label") ?? "") } }
    private func pick(_ id: String) { picked = id; reach.setParam(day.filter?.s("key") ?? "halaqa", id) }
    /// What each one recites, as his row says it.
    private var subs: [String: String] {
        var out: [String: String] = [:]
        for row in day.rows { out[row.s("id") ?? row.id] = row.s("sub") ?? "" }
        return out
    }

    /* The middle of the rug, the button and the line under it. */
    private var middle: Middle {
        let heard: Int = day.sitters.filter { $0.standing == .heard }.count, came: Int = day.sitters.filter(\.here).count
        if day.rows.isEmpty && state != .nobody { return Middle(title: "لا طلاب بعد") }
        switch state {
        case .nobody: return Middle(title: day.empty?.s("title") ?? "", sub: day.empty?.s("text") ?? "")
        case .turn: return Middle(title: day.steps?.s("title") ?? "", sub: sayFits ? day.steps?.s("say") ?? "" : "")
        case .before: return Middle(title: "اللقاء اليوم", sub: "لم يُسجَّل الحضور بعد")
        case .allHeard: return Middle(title: "سُمّع للجميع", sub: ar(heard) + " من " + ar(came))
        case .noTurn:
            let none: String = day.open ? "لم يُسمَّع لأحدٍ بعد" : ""
            return Middle(title: "لا أحد في الدور", sub: heard == 0 ? none : "سُمّع " + ar(heard) + " من " + ar(day.sitters.count))
        case .closed: return Middle(title: "خُتم اللقاء", sub: day.note?.s("text") ?? "")
        case .off:
            let words: [String] = (day.note?.s("title") ?? "").split(separator: " ").map(String.init)
            return words.count > 2 ? Middle(title: words.dropLast().joined(separator: " "), sub: words[words.count - 1]) : Middle(title: day.note?.s("title") ?? "")
        }
    }
    private var sayFits: Bool { lineWidth(day.steps?.s("say") ?? "", 13.5, .medium) <= 150 }
    private var plan: Go { Go(label: "جهّز المقرّر", icon: symbol("plan"), short: "جهّز", run: { reach.tab("plan") }) }
    private var go: Go? {
        switch state {
        case .nobody: return nil
        case .off, .closed: return plan
        case .before: return Go(label: "حضر الكلّ", icon: "checkmark", short: "حضر الكلّ", run: everyone)
        case .turn: return Go(label: main?.s("label") ?? "", icon: symbol(main?.s("icon")), short: "سمّع", hint: [middle.title, day.steps?.s("say") ?? ""].joined(separator: "، "), run: { reach.perform(main?.o("action")) })
        case .allHeard, .noTurn:
            guard let close = day.close else { return plan }
            return Go(label: close.s("label") ?? "", icon: symbol(close.s("icon")), short: "اختم", run: { reach.perform(close.o("action")) })
        }
    }
    private func everyone() { reach.perform(J(["type": "everyone"])) }
    @ViewBuilder private var quiet: some View {
        if state == .before, let main { QuietLine(label: (main.s("label") ?? "") + " مع " + (day.steps?.s("title") ?? ""), act: { reach.perform(main.o("action")) }) }
        else if state == .turn && !sayFits { QuietLine(label: day.steps?.s("say") ?? "") }
        else if state == .closed || state == .off, let back = day.note?.o("action") { QuietLine(label: back.s("label") ?? "", act: { reach.perform(back.o("action")) }) }
        else { Color.clear.frame(height: 0) }
    }

    /* The page. */
    private func page(_ room: SkyRoom) -> some View {
        let silent: Bool = !(state == .before && main != nil) && !(state == .turn && !sayFits) && day.note?.o("action") == nil
        return VStack(spacing: 0) {
            quiet.frame(maxWidth: .infinity).padding(.top, silent ? 24 : 34).accessibilitySortPriority(1.5)
            SheetColumns(room: room) {
                if !day.rows.isEmpty { PresenceList(block: day.list ?? J([:]), away: day.away, title: day.open ? "الحضور" : mostlyGirls(day.sitters) ? "طالبات الحلقة" : "طلاب الحلقة", line: listLine, everyone: offered, perform: reach.perform) }
                if day.note != nil && day.open { Leftover(blocks: [day.note].compactMap { $0 }, reach: reach) }
            } second: {
                if day.open { tools }
                waiting
                Leftover(blocks: day.rest, reach: reach)
                foot
            }
        }
    }
    private var listLine: String? {
        if day.open { return presenceLine(day.sitters) }
        return state == .closed ? day.note?.s("text") : nil
    }
    /// «حضر الكلّ» over the list, unless it is the screen's own button or nobody is left without a mark.
    private var offered: (() -> Void)? {
        guard day.unmarkedCount > 0, state != .before else { return nil }
        return everyone
    }
    private var tools: some View {
        TilePair {
            ToolTile(title: "القرعة", sub: "من يُسمّع الآن؟", green: false, height: 142, act: { tool = .draw }) { DrawArt() }.accessibilityIdentifier("draw")
            TimerTile { tool = .timer }.accessibilityIdentifier("timer")
        }.padding(.top, 24)
    }
    @ViewBuilder private var waiting: some View {
        if let waiting = day.waiting, !waiting.rows.isEmpty { WaitingList(head: waiting.head, rows: waiting.rows, perform: reach.perform) }
    }
    private var foot: some View {
        VStack(spacing: 6) {
            if let close = day.close, state != .allHeard && state != .noTurn { SoftButton(label: close.s("label") ?? "", icon: symbol(close.s("icon")), green: true) { reach.perform(close.o("action")) } }
            ForEach(Array(day.others.enumerated()), id: \.offset) { _, item in QuietLine(label: item.s("label") ?? "", act: { reach.perform(item.o("action")) }) }
        }.frame(maxWidth: .infinity).padding(.top, 34)
    }
}
/// Three first, and the rest at a touch.
private struct WaitingList: View {
    let head: J; let rows: [J]; let perform: (J?) -> Void
    @State private var all = false
    var body: some View {
        let shown: [J] = all || rows.count <= 3 ? rows : Array(rows.prefix(3))
        VStack(alignment: .leading, spacing: 0) {
            SheetHead(head, perform: perform)
            VStack(spacing: 0) { ForEach(shown) { row in SheetRow(row: row, last: row.id == shown.last?.id, perform: perform) } }.padding(.top, 4)
            if shown.count < rows.count { SoftButton(label: "اعرض الباقي (" + ar(rows.count - shown.count) + ")") { withAnimation(.easeOut(duration: 0.2)) { all = true } }.padding(.top, 14) }
        }
    }
}
/// The halaqa's list: attendance on the row itself, and a search when they are many.
private struct PresenceList: View {
    let block: J; let away: Set<String>; let title: String; let line: String?; let everyone: (() -> Void)?; let perform: (J?) -> Void
    @State private var query = ""
    @State private var all = false
    var body: some View {
        let every: [J] = block.a("rows"), wanted: String = plainArabic(query.trimmingCharacters(in: .whitespaces))
        let found: [J] = wanted.isEmpty ? every : every.filter { plainArabic(($0.s("title") ?? "") + " " + ($0.s("sub") ?? "")).contains(wanted) }
        let shown: [J] = all || !wanted.isEmpty || found.count <= 12 ? found : Array(found.prefix(12))
        VStack(alignment: .leading, spacing: 0) {
            SheetHead(title: title, sub: line, pill: everyone == nil ? nil : "حضر الكلّ", act: { everyone?() }).id("attendance")
            if every.count > 8 { InputField(label: block.s("searchable") ?? "ابحث عن طالب", text: $query).padding(.top, 12) }
            VStack(spacing: 0) { ForEach(shown) { row in PresenceRow(row: row, excused: away.contains(row.s("id") ?? ""), last: row.id == shown.last?.id, perform: perform) } }.padding(.top, 6)
            if shown.isEmpty { Text("لا نتائج").font(.plex(14)).frame(maxWidth: .infinity).padding(20) }
            if shown.count < found.count { SoftButton(label: "اعرض الباقي (" + ar(found.count - shown.count) + ")") { withAnimation(.easeOut(duration: 0.2)) { all = true } }.padding(.top, 14) }
        }
    }
}
private struct PresenceRow: View {
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var type
    let row: J; let excused: Bool; let last: Bool; let perform: (J?) -> Void
    /// A touch shows at once; the server's answer replaces it, and a refusal takes it back.
    @State private var touched: String?
    private var segments: [J] { row.a("segments") }
    private func isOn(_ s: J) -> Bool { guard let touched else { return s.b("selected") }; return touched == s.s("label") && !s.b("selected") }
    private func touch(_ s: J) {
        if s.o("action")?.o("confirm") == nil { touched = s.s("label"); Task { try? await Task.sleep(nanoseconds: 4_000_000_000); touched = nil } }
        perform(s.o("action"))
    }
    private var state: String { segments.map { $0.b("selected") ? "1" : "0" }.joined() }
    /// Three short words fit beside a name; with large letters, or on a narrow phone, they go under it.
    private var beside: Bool { segments.count <= 3 && type <= .xLarge && UIScreen.main.bounds.width >= 360 }
    private var waits: Bool { excused && !segments.contains { $0.b("selected") } && row.s("trailing") == nil }
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                if let action = row.o("action") { Button { perform(action) } label: { who }.buttonStyle(Press()) } else { who }
                if let mark = row.s("trailing") { Text(mark).font(.plex(17, .bold)).foregroundStyle(p.head).fixedSize() }
                if !segments.isEmpty && beside { ChoiceTrack(parts: segments, wide: false, isOn: isOn, touch: touch).fixedSize() }
            }
            if !segments.isEmpty && !beside { ChoiceTrack(parts: segments, wide: true, isOn: isOn, touch: touch) }
        }
        .padding(.vertical, 10).frame(minHeight: 68).modifier(RowLine(last: last)).onChange(of: state) { _, _ in touched = nil }
    }
    private var who: some View {
        HStack(spacing: 14) {
            RowLetter(letter: row.o("avatar")?.s("letter") ?? "", girl: row.o("avatar")?.b("girl") ?? false)
            VStack(alignment: .leading, spacing: 0) {
                Said(row.s("title") ?? "", 16, 25, .bold).foregroundStyle(p.head)
                let sub: String = waits ? (row.o("avatar")?.b("girl") == true ? "مستأذنة" : "مستأذن") : row.s("sub") ?? ""
                if !sub.isEmpty { Said(sub, 14, 22).foregroundStyle(p.muted) }
            }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
        }.contentShape(Rectangle()).opacity(waits ? 0.7 : 1)
    }
}
struct DrawArt: View {
    var body: some View {
        Canvas { g, size in
            let k: CGFloat = size.width / 126
            var c = g
            c.scaleBy(x: k, y: k)
            func dot(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat, _ ink: Color) { c.fill(Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)), with: .color(ink)) }
            c.stroke(Path(ellipseIn: CGRect(x: 9, y: 14, width: 108, height: 48)), with: .color(Brand.blue300), style: StrokeStyle(lineWidth: 2, lineCap: .round, dash: [1, 7]))
            let seats: [CGPoint] = [CGPoint(x: 9, y: 38), CGPoint(x: 27, y: 19), CGPoint(x: 99, y: 19), CGPoint(x: 117, y: 38), CGPoint(x: 31, y: 57), CGPoint(x: 95, y: 57)]
            for one in seats { dot(one.x, one.y, 8, Brand.blue300) }
            dot(63, 55, 13, Brand.green)
            var tick = Path(); tick.move(to: CGPoint(x: 57.5, y: 55)); tick.addLine(to: CGPoint(x: 61.5, y: 59)); tick.addLine(to: CGPoint(x: 69, y: 51))
            c.stroke(tick, with: .color(Brand.navy), style: StrokeStyle(lineWidth: 2.6, lineCap: .round, lineJoin: .round))
            dot(63, 13, 8, Brand.blue)
        }.aspectRatio(126 / 70, contentMode: .fit).frame(maxWidth: 126).padding(.horizontal, 2).accessibilityHidden(true)
    }
}

/* Its sky. */
private struct TeacherSky: View {
    let day: TeacherDay; let state: SittingState; let room: SkyRoom
    let greeting: String; let choices: [NameSwitch.Choice]; let chosen: String; let own: String; let middle: Middle
    let pick: (String) -> Void; let perform: (J?) -> Void; let account: () -> Void
    private var wide: CGFloat { min(336, room.box - 20) }
    private var tall: CGFloat { wide * 548 / 652 }
    /// Whose turn it is, by his own row: from the recitation the button would begin, or by his name.
    private var front: String? {
        guard state == .turn else { return nil }
        let id: String? = day.steps?.o("primary")?.o("action")?.o("target")?.s("studentId")
        if let id, day.rows.contains(where: { $0.s("id") == id }) { return id }
        return day.sitters.first { $0.name == day.steps?.s("title") }?.id
    }
    var body: some View {
        let all: [Sitter] = day.sitters, crowded: Bool = all.filter { $0.id != front }.count > mostSeated
        VStack(alignment: .leading, spacing: 0) {
            SkyTop(greeting: greeting, top: room.top, spoken: choices.count > 1 ? nil : greeting + " " + own, account: account) {
                if choices.count > 1 { NameSwitch(choices: choices, chosen: chosen, pick: pick) } else { NameLine(name: own, room: room.box - 135) }
            }.dynamicTypeSize(...DynamicTypeSize.accessibility1)
            Spacer(minLength: 0)
            if state == .nobody { nobody } else {
                HalaqaScene(sitters: all, front: front, girls: mostlyGirls(all), width: wide, middle: middle, jump: crowded ? { room.jump("attendance") } : nil, perform: perform)
                    .frame(maxWidth: .infinity).comes(.scene)
            }
        }
        .padding(.bottom, 34)
        .frame(maxWidth: room.box, minHeight: room.top + 399, alignment: .topLeading)
        .background { light }
    }
    private var nobody: some View {
        VStack(alignment: .leading, spacing: 4) {
            Said(day.empty?.s("title") ?? "", 30, 42, .bold).foregroundStyle(.white)
            if let text = day.empty?.s("text") { Said(text, 16, 26, .medium).foregroundStyle(Brand.blue100) }
            ZStack(alignment: .bottom) { GreenRug(width: 220); Art("mushaf-stand").frame(width: 158).padding(.bottom, 24) }.frame(maxWidth: .infinity).padding(.top, 16).padding(.bottom, 34)
        }.padding(.horizontal, 24).padding(.top, 12).dynamicTypeSize(...DynamicTypeSize.accessibility1)
    }
    private var light: some View {
        EllipticalGradient(stops: [.init(color: Brand.blue300.opacity(0.55), location: 0), .init(color: Brand.blue300.opacity(0), location: 1)], center: .center, startRadiusFraction: 0, endRadiusFraction: 0.5)
            .frame(width: wide * 1.24, height: tall).modifier(FromFoot(left: room.box / 2 - wide * 0.62, foot: 34 - 40)).allowsHitTesting(false).accessibilityHidden(true).comes(.light)
    }
}

/* ——————————————————— The administration ——————————————————— */
struct AdminDay {
    let hero, counts, today: J?
    let follow, halaqat: Chapter?
    let rest: [J]
    init(_ blocks: [J]) {
        var parts = Parts(blocks)
        hero = parts.take("hero")
        today = parts.take("stats") { $0.a("items").contains { $0.s("label") == "حضر اليوم" } }
        counts = parts.take("stats")
        follow = parts.chapter("يحتاجون متابعة"); halaqat = parts.chapter("الحلقات")
        rest = parts.left
    }
    private func number(_ block: J?, _ label: String, _ key: String) -> Int? { numberIn(block?.a("items").first { $0.s("label") == label }?.s(key)) }
    var came: Int { number(today, "حضر اليوم", "value") ?? 0 }
    var all: Int { number(today, "حضر اليوم", "of") ?? number(counts, "الطلاب", "value") ?? 0 }
    var heard: Int { number(today, "سُمّع اليوم", "value") ?? 0 }
    var groups: Int { number(counts, "الحلقات", "value") ?? halaqat?.rows.count ?? 0 }
    var asking: Int { number(counts, "طلبات", "value") ?? 0 }
    /// Counts the ring and its sides do not say.
    var otherCounts: [J] {
        let known: Set<String> = ["الطلاب", "طلبات", "الحلقات", "حضر اليوم", "سُمّع اليوم"]
        return ((counts?.a("items") ?? []) + (today?.a("items") ?? [])).filter { !known.contains($0.s("label") ?? "") }
    }
}
/// «طلبٌ واحدٌ بانتظاركم»، «طلبان بانتظاركم»، «٣ طلباتٍ بانتظاركم»، «٢٤ طلباً بانتظاركم».
func askingSaid(_ n: Int) -> String {
    let what: String
    switch n { case 1: what = "طلبٌ واحدٌ"; case 2: what = "طلبان"; default: what = ar(n) + ((3...10).contains(n % 100) ? " طلباتٍ" : " طلباً") }
    return what + " بانتظاركم"
}
struct AdminHome: View {
    @EnvironmentObject private var session: Session
    let day: AdminDay; let title: String; let reach: Reach
    @State private var all = false
    private var asking: Int { session.shell?.a("tabs").first { $0.s("id") == "applications" }?.i("badge") ?? day.asking }
    private var go: Go {
        if asking > 0 { return Go(label: askingSaid(asking), icon: symbol("inbox"), short: "الطلبات", run: { reach.tab("applications") }) }
        return Go(label: "انظر في الحلقات", icon: "person.2", short: "الحلقات", run: { reach.tab("halaqas") })
    }
    var body: some View {
        SkyPage(id: "admin", title: title, go: go, refresh: reach.reload) { room in AdminSky(day: day, room: room, account: reach.account) } sheet: { room in
            SheetColumns(room: room) { follow } second: {
                if let halaqat = day.halaqat, !halaqat.rows.isEmpty {
                    SheetHead(halaqat.head, perform: reach.perform)
                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 14, alignment: .top), GridItem(.flexible(), spacing: 14, alignment: .top)], spacing: 22) { ForEach(halaqat.rows) { row in HalaqaMat(row: row, perform: reach.perform) } }.padding(.top, 16)
                }
                if !day.otherCounts.isEmpty { Leftover(blocks: [J(["type": "stats", "items": day.otherCounts.map(\.raw)])], reach: reach) }
                Leftover(blocks: day.rest, reach: reach)
            }.padding(.top, 30)
        }
    }
    @ViewBuilder private var follow: some View {
        let rows: [J] = day.follow?.rows ?? [], shown: [J] = all || rows.count <= 3 ? rows : Array(rows.prefix(3))
        if let head = day.follow?.head, !rows.isEmpty {
            SheetHead(head, perform: reach.perform)
            VStack(spacing: 0) { ForEach(shown) { row in FollowRow(row: row, last: row.id == shown.last?.id, perform: reach.perform) } }.padding(.top, 4)
            if shown.count < rows.count { SoftButton(label: "اعرض الباقي (" + ar(rows.count - shown.count) + ")") { withAnimation(.easeOut(duration: 0.2)) { all = true } }.padding(.top, 14) }
        }
    }
}
private struct FollowRow: View {
    @Environment(\.palette) private var p
    let row: J; let last: Bool; let perform: (J?) -> Void
    var body: some View {
        let reasons: [String] = (row.s("sub") ?? "").components(separatedBy: "، "), extra: Int = reasons.count - 2
        Button { perform(row.o("action")) } label: {
            HStack(spacing: 14) {
                RowLetter(letter: row.o("avatar")?.s("letter") ?? "", girl: row.o("avatar")?.b("girl") ?? false)
                VStack(alignment: .leading, spacing: 0) {
                    Said(row.s("title") ?? "", 16, 25, .bold).foregroundStyle(p.head)
                    ForEach(Array(reasons.prefix(2).enumerated()), id: \.offset) { at, reason in Said(at == 1 && extra > 0 ? reason + "، وغيره" : reason, 14, 22).foregroundStyle(p.muted) }
                }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                Chevron()
            }.padding(.vertical, 10).frame(minHeight: 68).contentShape(Rectangle()).modifier(RowLine(last: last))
        }.buttonStyle(Press()).disabled(row.o("action") == nil).accessibilityLabel((row.s("title") ?? "") + "، " + (row.s("sub") ?? ""))
    }
}
/// A halaqa in small: its rug, and its places round it, the taken ones filled.
private struct HalaqaMat: View {
    @Environment(\.palette) private var p
    let row: J; let perform: (J?) -> Void
    private var seats: (taken: Int, of: Int)? {
        let parts: [String] = (row.s("trailing") ?? "").components(separatedBy: "/")
        guard parts.count == 2, let taken = numberIn(parts[0]), let of = numberIn(parts[1]), of > 0 else { return nil }
        return (taken, of)
    }
    private var said: String {
        var words: [String] = [row.s("title") ?? "", row.s("sub") ?? ""]
        if let seats {
            let who: String = seats.taken == 0 ? "لا طلاب" : counted(seats.taken, "طالبٌ واحد", "طالبان", "طلاب", "طالباً")
            let places: String = ar(seats.of) + " " + countedWord(seats.of, "مقعد", "مقعدين", "مقاعد", "مقعداً")
            words.append(who + " من " + places)
        }
        return words.filter { !$0.isEmpty }.joined(separator: "، ")
    }
    /// «٣ من ١٠»: the places taken, not who came today.
    private var written: String {
        guard let seats else { return row.s("trailing") ?? "" }
        return (seats.taken == 0 ? "صفر" : ar(seats.taken)) + " من " + ar(seats.of)
    }
    /// A dot for each place, as long as they can be told apart.
    private var dots: Int { let of: Int = seats?.of ?? 0; return of > 14 ? 0 : of }
    var body: some View {
        Button { perform(row.o("action")) } label: {
            VStack(spacing: 0) {
                ZStack {
                    RugArt(taken: seats?.taken ?? 0, of: dots, page: p.sheet)
                    Text(written).font(.custom("IBMPlexSansArabic-SemiBold", fixedSize: 14)).foregroundStyle(.white).offset(y: -1)
                }
                Said(row.s("title") ?? "", 15.5, 24, .bold).foregroundStyle(p.head).padding(.top, 6)
                if let sub = row.s("sub"), !sub.isEmpty { Said(sub, 13, 20).foregroundStyle(p.muted) }
            }.multilineTextAlignment(.center).frame(maxWidth: .infinity).contentShape(Rectangle())
        }.buttonStyle(Press()).disabled(row.o("action") == nil).accessibilityLabel(said)
    }
}
struct RugArt: View {
    let taken: Int; let of: Int; let page: Color
    var body: some View {
        Canvas { g, _ in
            g.fill(Path(ellipseIn: CGRect(x: 12, y: 11.5, width: 116, height: 50)), with: .color(Brand.blueStrong))
            g.fill(Path(ellipseIn: CGRect(x: 12, y: 8, width: 116, height: 50)), with: .color(Brand.blue))
            for i in 0..<max(0, of) {
                let turn: Double = (-90 + (Double(i) + 0.5) * 360 / Double(of)) * Double.pi / 180
                let at = CGPoint(x: 70 + 58 * CGFloat(cos(turn)), y: 33 + 25 * CGFloat(sin(turn)))
                let full: Bool = i >= of - taken, r: CGFloat = full ? 6.5 : 5
                let dot = Path(ellipseIn: CGRect(x: at.x - r, y: at.y - r, width: r * 2, height: r * 2))
                g.fill(dot, with: .color(full ? Brand.green : page))
                g.stroke(dot, with: .color(full ? page : Brand.blue300), lineWidth: full ? 2 : 1.6)
            }
        }.frame(width: 140, height: 68).environment(\.layoutDirection, .leftToRight).accessibilityHidden(true)
    }
}
/* Its sky: one ring, a bead for each student. */
private struct AdminSky: View {
    let day: AdminDay; let room: SkyRoom; let account: () -> Void
    private var sitting: Bool { day.today != nil }
    private var narrow: Bool { room.width < 370 }
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            SkyTop(greeting: day.hero?.s("title") ?? "إدارة", top: room.top, spoken: (day.hero?.s("title") ?? "إدارة") + " " + (day.hero?.s("name") ?? ""), account: account) {
                NameLine(name: day.hero?.s("name") ?? "ناشئ وناشئة", room: room.box - 135)
                if !sitting { Said("لا لقاء اليوم", 17, 28, .medium).foregroundStyle(.white) }
            }.dynamicTypeSize(...DynamicTypeSize.accessibility1)
            Spacer(minLength: 14)
            ZStack {
                if !narrow { sides.padding(.horizontal, 8) }
                AttendanceRing(came: sitting ? day.came : 0, of: day.all, sitting: sitting)
            }.frame(maxWidth: .infinity).comes(.scene)
            if narrow { sides.padding(.horizontal, 40).padding(.top, 14) }
        }
        .padding(.bottom, narrow ? 44 : 63)
        .frame(maxWidth: room.box, minHeight: room.top + 367, alignment: .topLeading)
        .background { Glow(radius: 170, strength: 0.2).modifier(FromFoot(left: room.box / 2 - 170, foot: 164 - 170)) }
    }
    private var sides: some View {
        HStack {
            if sitting { side(day.heard, "سُمّع لهم") } else if day.asking > 0 { side(day.asking, countedWord(day.asking, "طلب", "طلبان", "طلبات", "طلباً")) }
            Spacer(minLength: 0)
            side(day.groups, countedWord(day.groups, "حلقة", "حلقتان", "حلقات", "حلقةً"))
        }.dynamicTypeSize(...DynamicTypeSize.xLarge)
    }
    private func side(_ n: Int, _ label: String) -> some View {
        VStack(spacing: 0) { Said(n == 0 ? "صفر" : ar(n), 27, 38, .bold).foregroundStyle(.white); Said(label, 13.5, 20, .medium).foregroundStyle(Brand.blue100) }.frame(width: 92).accessibilityElement(children: .combine)
    }
}
private struct AttendanceRing: View {
    @Environment(\.entered) private var here
    @Environment(\.accessibilityReduceMotion) private var still
    let came: Int; let of: Int; let sitting: Bool
    /// Past forty a bead for each would be dust: twelve of them fill by their share.
    private var beads: Int { of > 40 ? 12 : max(0, of) }
    private var lit: Int { of > 40 ? (came == 0 ? 0 : max(1, Int((Double(came) / Double(of) * 12).rounded()))) : came }
    private var size: CGFloat { beads > 24 ? 0.36 * 2 * CGFloat.pi * 92 / CGFloat(beads) : 8.5 }
    var body: some View {
        ZStack {
            Circle().stroke(Color.white.opacity(0.12), lineWidth: 2).frame(width: 184, height: 184)
            ForEach(0..<beads, id: \.self) { n in bead(n) }
            VStack(spacing: 0) {
                let n: Int = sitting ? came : of
                if n == 0 { Said("صفر", 48, 64, .bold) } else { CountUp(n: here ? Double(n) : 0).animation(.easeOut(duration: min(0.9, 0.04 * Double(max(1, lit)))).delay(0.2), value: here) }
                Said(under, 15, 22, .medium).foregroundStyle(Brand.blue100)
            }.foregroundStyle(.white).dynamicTypeSize(...DynamicTypeSize.large)
        }
        .frame(width: 201, height: 201).environment(\.layoutDirection, .leftToRight)
        .accessibilityElement(children: .ignore).accessibilityLabel(said).accessibilitySortPriority(3)
    }
    private var under: String {
        if of == 0 { return "لا طلاب بعد" }
        return sitting ? "من " + ar(of) + " حضروا اليوم" : countedWord(of, "طالبٌ", "طالبان", "طلاب", "طالباً") + " في البرنامج"
    }
    private var said: String {
        if of == 0 { return under }
        return sitting ? "حضر اليوم " + (came == 0 ? "لا أحد" : ar(came)) + " من " + ar(of) : ar(of) + " " + under
    }
    /// The first at the top, and on towards the left.
    private func bead(_ n: Int) -> some View {
        let turn: Double = (-90 - Double(n) * 360 / Double(beads)) * Double.pi / 180
        let on: Bool = n < lit && here, r: CGFloat = n < lit ? size : size - 1.5
        let each: Double = min(0.04, 0.9 / Double(max(1, lit)))
        return Circle().fill(on ? Brand.green : Color.white.opacity(0.24)).frame(width: r * 2, height: r * 2)
            .offset(x: 92 * CGFloat(cos(turn)), y: 92 * CGFloat(sin(turn))).animation(still ? nil : .easeOut(duration: 0.2).delay(0.2 + Double(n) * each), value: on)
    }
}
/// The number counts up with the beads.
private struct CountUp: View, Animatable {
    var n: Double
    var animatableData: Double { get { n } set { n = newValue } }
    var body: some View { Said(ar(Int(n.rounded())), 72, 84, .bold) }
}
