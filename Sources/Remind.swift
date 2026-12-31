import BackgroundTasks
import SwiftUI
import UserNotifications

// «ذكّرني»: the phone itself rings on the days and at the hour its owner chose, open or closed, with no network.
// «أخبرني بالجديد»: whenever the system allows it, the phone looks for itself whether something new has come.

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        BGTaskScheduler.shared.register(forTaskWithIdentifier: News.task, using: DispatchQueue.main) { task in
            let work = Task { @MainActor in
                News.schedule()
                await News.look()
                task.setTaskCompleted(success: !Task.isCancelled)
            }
            task.expirationHandler = { work.cancel() }
        }
        return true
    }
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification, withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        // It neither rings nor hangs over the page while he recites or is recorded.
        DispatchQueue.main.async {
            let quiet = MainActor.assumeIsolated { Session.shared.alone }
            completionHandler(quiet ? [.list] : [.banner, .list, .sound])
        }
    }
    /// A notice touched opens the first tab.
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse, withCompletionHandler completionHandler: @escaping () -> Void) {
        DispatchQueue.main.async {
            MainActor.assumeIsolated { Session.shared.homeward += 1 }
            completionHandler()
        }
    }
}

/// Whether the phone lets the app speak outside itself.
@MainActor enum Leave {
    /// The picture test has no one to answer the system's question.
    static var studio: Bool {
        #if DEBUG
        return Tour.on || Tour.use
        #else
        return false
        #endif
    }
    static func given() async -> Bool {
        if studio { return true }
        let now = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        return now == .authorized || now == .provisional || now == .ephemeral
    }
    static func ask() async -> Bool {
        if studio { return true }
        let center = UNUserNotificationCenter.current()
        if await center.notificationSettings().authorizationStatus == .denied { return false }
        return (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }
}

@MainActor @Observable final class Remind {
    static let shared = Remind()
    /// Off until it is asked for.
    private(set) var on: Bool
    /// Sunday is 1, as the calendar counts.
    private(set) var days: Set<Int>
    /// The minute of the day.
    private(set) var minute: Int
    /// «أخبرني بالجديد», which News keeps: it stands here so that every screen that says it is told when it changes.
    fileprivate(set) var news: Bool
    /// The system keeps sixty-four at most; one is left for the news.
    @ObservationIgnored private let most = 60
    private init() {
        let kept = UserDefaults.standard
        on = kept.bool(forKey: "remind-on")
        days = Set(kept.array(forKey: "remind-days") as? [Int] ?? Array(1...7))
        minute = kept.object(forKey: "remind-at") as? Int ?? 17 * 60
        news = kept.bool(forKey: "news-on")
    }
    private func keep() {
        let kept = UserDefaults.standard
        kept.set(on, forKey: "remind-on"); kept.set(days.sorted(), forKey: "remind-days"); kept.set(minute, forKey: "remind-at")
        plan()
    }
    /// True once it stands as asked; false when the phone does not let the app ring.
    func turn(_ value: Bool) async -> Bool {
        if value { guard await Leave.ask() else { return false } }
        on = value; keep()
        return true
    }
    /// One day at least is left.
    func touch(day: Int) {
        if days.contains(day) { if days.count > 1 { days.remove(day) } } else { days.insert(day) }
        keep()
    }
    func set(minute value: Int) { if value != minute { minute = value; keep() } }

    /// Every ring has its own date, so that the portion of today is not named again next month. The first ones name it, the
    /// rest say what is always true, and the last asks for the app to be opened, for they are laid out anew each time it is.
    func plan() {
        if Leave.studio { return }
        let center = UNUserNotificationCenter.current()
        let list = on ? rings(after: Date()) : []
        for (at, ring) in list.enumerated() {
            let content = UNMutableNotificationContent()
            content.title = title; content.body = ring.body; content.sound = .default
            // A ring of the same name takes the place of the one before it: none is heard twice.
            center.add(UNNotificationRequest(identifier: "ring-\(at)", content: content, trigger: UNCalendarNotificationTrigger(dateMatching: ring.at, repeats: false)))
        }
        center.removePendingNotificationRequests(withIdentifiers: (list.count..<most).map { "ring-\($0)" })
    }
    private struct Bell { let at: DateComponents; let body: String }
    private func rings(after now: Date) -> [Bell] {
        let calendar = Calendar(identifier: .gregorian), start = calendar.startOfDay(for: now), card = Glance.last
        let finished: Bool = card?.finished == true, portion: String = card?.portion ?? "", told: Int = card?.day ?? 0
        var out: [Bell] = []
        for offset in 0..<430 where out.count < most {
            guard let day = calendar.date(byAdding: .day, value: offset, to: start), days.contains(calendar.component(.weekday, from: day)),
                  let at = calendar.date(bySettingHour: minute / 60 % 24, minute: minute % 60, second: 0, of: day), at > now.addingTimeInterval(5) else { continue }
            // That day's wird is finished: it keeps quiet, and the days after it ring, without naming what was already read.
            let stamp: Int = dayStamp(day)
            if finished && stamp == told { continue }
            let named: Bool = !finished && !portion.isEmpty && offset < 3 && stamp - told < 3
            out.append(Bell(at: calendar.dateComponents([.calendar, .year, .month, .day, .hour, .minute], from: at), body: named ? portion : usual))
        }
        if out.count == most, let last = out.popLast() { out.append(Bell(at: last.at, body: card?.girl == true && who == .student ? "افتحي التطبيق ليستمرّ التذكير." : "افتح التطبيق ليستمرّ التذكير.")) }
        return out
    }
    private var who: Who { Glance.last.flatMap { Who(rawValue: $0.role) } ?? Session.shared.who }
    private var title: String {
        switch who {
        case .student: return Glance.last?.girl == true ? "وِردكِ ينتظركِ" : "وِردك ينتظرك"
        case .parent: return "وِرد اليوم ينتظركم"
        case .staff: return "حلقتك تنتظرك"
        }
    }
    private var usual: String { who == .staff ? "راجع المقرّر قبل اللقاء." : "دقائق قليلة تكفي." }
    func forget() {
        on = false; days = Set(1...7); minute = 17 * 60
        for key in ["remind-on", "remind-days", "remind-at"] { UserDefaults.standard.removeObject(forKey: key) }
        plan()
        if !Leave.studio { UNUserNotificationCenter.current().removeAllDeliveredNotifications() }
    }
}

/// Something new since it was last seen: told once, with no name and no word of it.
@MainActor enum News {
    nonisolated static let task = "org.alerteqaa.nashie.look"
    private static var kept: UserDefaults { .standard }
    static var on: Bool { Remind.shared.news }
    static func turn(_ value: Bool) async -> Bool {
        if value { guard await Leave.ask() else { return false } }
        Remind.shared.news = value
        kept.set(value, forKey: "news-on"); kept.set(Session.shared.who.rawValue, forKey: "news-who")
        // What was counted before it was turned off is old: it would be told as new.
        kept.removeObject(forKey: "news-seen")
        if value { schedule() } else { BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: task) }
        return true
    }
    static func schedule() {
        guard on, Session.shared.signedIn, !Leave.studio else { return }
        let request = BGAppRefreshTaskRequest(identifier: task)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 15 * 60)
        try? BGTaskScheduler.shared.submit(request)
    }
    /// The numbers on the tabs, and what waits in the parts that hold only new things: the staff's tabs carry no number of their own.
    static func figures(_ answer: J) -> [String: Int] {
        var out: [String: Int] = [:]
        // The account's own answer does not count what waits: its zero would make old things new again.
        if answer.o("screen")?.s("id") == "account" { return out }
        for tab in answer.o("shell")?.a("tabs") ?? [] { if let badge = tab.i("badge") { out[tab.s("id") ?? ""] = badge } }
        guard let screen = answer.o("screen") else { return out }
        let blocks = screen.a("blocks"), id = screen.s("id") ?? ""
        // Two halaqat are counted apart: what waits in one is not news of the other.
        let halaqa = blocks.first { $0.type == "filter" }?.s("value") ?? ""
        let name = "waiting-" + id + halaqa
        if id == "today" || id == "alerts" { out[name] = 0 }
        for (at, block) in blocks.enumerated() where block.type == "section" && blocks.indices.contains(at + 1) {
            guard ["بانتظارك", "الجديد"].contains(block.s("title") ?? "") else { continue }
            out[name] = blocks[at + 1].a("rows").reduce(0) { $0 + max(1, $1.i("badge") ?? 1) }
        }
        // When every one of them is new, the server gives them no part of their own, only the button that says they were seen.
        let unseen = blocks.contains { $0.a("items").contains { $0.o("action")?.s("name") == "markSeen" } }
        if id == "alerts" && unseen && out[name] == 0 { out[name] = blocks.reduce(0) { $0 + $1.a("rows").count } }
        return out
    }
    private static func remember(_ now: [String: Int]) { kept.set((kept.dictionary(forKey: "news-seen") as? [String: Int] ?? [:]).merging(now) { $1 }, forKey: "news-seen") }
    /// What is on the screen has been seen.
    static func note(_ answer: J) { if on, UIApplication.shared.applicationState == .active { remember(figures(answer)) } }
    static func look() async {
        guard on, Session.shared.signedIn else { return }
        let id = kept.string(forKey: "news-who") == Who.parent.rawValue ? "alerts" : "today"
        guard let answer = try? await Session.shared.screen(id, params: [:]), Session.shared.signedIn else { return }
        var now = figures(answer)
        // A teacher of two halaqat is told of both.
        let halaqat = answer.o("screen")?.a("blocks").first { $0.type == "filter" && $0.s("key") == "halaqa" }
        let names: [String] = (halaqat?.a("options") ?? []).compactMap { $0.s("value") }
        let others: [String] = names.filter { $0 != halaqat?.s("value") }
        for other in others.prefix(3) {
            guard let more = try? await Session.shared.screen(id, params: ["halaqa": other]) else { continue }
            now.merge(figures(more)) { $1 }
        }
        // It may have been turned off, or the account left, while the answers were on their way.
        guard on, Session.shared.signedIn else { return }
        if !others.isEmpty { Glance.take(answer) } // The widget stays on the first of them.
        guard let seen = kept.dictionary(forKey: "news-seen") as? [String: Int] else { remember(now); return }
        // A part not looked at before is not news: it is only remembered.
        if now.contains(where: { $0.value > seen[$0.key] ?? $0.value }) {
            let clock = Calendar.current.dateComponents([.hour, .minute], from: Date()), minute = (clock.hour ?? 12) * 60 + (clock.minute ?? 0)
            if minute >= 22 * 60 + 30 || minute < 6 * 60 + 30 { return } // Kept for a later look, when no one is asleep.
            let content = UNMutableNotificationContent()
            content.title = "في ناشئ وناشئة جديد"; content.body = "افتح التطبيق لتراه"; content.sound = .default
            try? await UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: "news", content: content, trigger: nil))
        }
        remember(now)
    }
    static func forget() {
        Remind.shared.news = false
        for key in ["news-on", "news-who", "news-seen"] { kept.removeObject(forKey: key) }
        if !Leave.studio { BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: task) }
    }
}

/* ——— «التذكير» ——— */
struct RemindScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.scenePhase) private var phase
    @Environment(\.dismiss) private var dismiss
    @State private var refused = false
    private var remind: Remind { Remind.shared }
    private let names: [(Int, String)] = [(1, "الأحد"), (2, "الاثنين"), (3, "الثلاثاء"), (4, "الأربعاء"), (5, "الخميس"), (6, "الجمعة"), (7, "السبت")]
    private var asked: String {
        switch session.who { case .student: return "ذكّرني بوِردي"; case .parent: return Glance.last?.girl == true ? "ذكّرني بوِرد ابنتي" : "ذكّرني بوِرد ابني"; case .staff: return "ذكّرني بالحلقة" }
    }
    var body: some View {
        LowPage(low: .quiet("التذكير"), back: { dismiss() }) { _ in
            VStack(alignment: .leading, spacing: 0) {
                if refused { closed.padding(.bottom, 10) }
                choice("bell", asked, "يرنّ هاتفك في وقته، ولو بلا إنترنت", Binding(get: { remind.on }, set: { turn($0) }), "remind", last: session.who == .student || remind.on)
                if remind.on { when.padding(.top, 6).padding(.bottom, 14).transition(.opacity) }
                if session.who != .student { choice("message", "أخبرني بالجديد", "ينظر هاتفك من حينٍ إلى حين، ويخبرك مرّةً إن وصل شيء", Binding(get: { remind.news }, set: { tell($0) }), "news", last: true) }
            }
        }
        .animation(.easeOut(duration: 0.25), value: remind.on)
        .toolbar(.hidden, for: .navigationBar).background { SwipeBack() }
        .task(id: phase) { if phase == .active, refused || remind.on || remind.news { refused = !(await Leave.given()) } }
    }
    private func turn(_ value: Bool) { Task { refused = !(await remind.turn(value)) } }
    private func tell(_ value: Bool) { Task { refused = !(await News.turn(value)) } }
    private func choice(_ icon: String, _ title: String, _ sub: String, _ value: Binding<Bool>, _ id: String, last: Bool) -> some View {
        Toggle(isOn: value) {
            HStack(spacing: 14) {
                RowIcon(icon: icon, green: true)
                VStack(alignment: .leading, spacing: 0) { Said(title, 16, 25, .bold).foregroundStyle(p.head); Said(sub, 14, 22).foregroundStyle(p.muted) }
            }
        }.tint(Brand.green).padding(.vertical, 10).frame(minHeight: 68).modifier(RowLine(last: last)).accessibilityIdentifier(id)
    }
    private var when: some View {
        VStack(alignment: .leading, spacing: 0) {
            Said("في أيّ الأيّام؟", 16, 25, .bold).foregroundStyle(p.head)
            Flow(spacing: 8) { ForEach(names, id: \.0) { day, name in dayChip(day, name) } }.padding(.top, 10)
            DatePicker(selection: hour, displayedComponents: .hourAndMinute) { Said("في أيّ ساعة؟", 16, 25, .bold).foregroundStyle(p.head) }.frame(minHeight: 44).padding(.top, 16)
        }.padding(16).background(p.tint.opacity(p.dark ? 0.5 : 1), in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }
    private func dayChip(_ day: Int, _ name: String) -> some View {
        let on = remind.days.contains(day)
        return Button { UISelectionFeedbackGenerator().selectionChanged(); remind.touch(day: day) } label: {
            Text(name).font(.plex(14, .bold)).foregroundStyle(on ? .white : p.muted).padding(.horizontal, 16).frame(minHeight: 44).background(on ? Brand.blue : p.sheet, in: Capsule())
        }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
    private var hour: Binding<Date> {
        Binding(
            get: { Calendar.current.date(bySettingHour: remind.minute / 60 % 24, minute: remind.minute % 60, second: 0, of: Date()) ?? Date() },
            set: { value in let part = Calendar.current.dateComponents([.hour, .minute], from: value); remind.set(minute: (part.hour ?? 17) * 60 + (part.minute ?? 0)) }
        )
    }
    private var closed: some View {
        Refusal(text: speak("الإشعارات مغلقةٌ لهذا التطبيق، فلن يرنّ. افتحها من إعدادات الهاتف.", "الإشعارات مغلقةٌ لهذا التطبيق، فلن يرنّ. افتحيها من إعدادات الهاتف."), address: UIApplication.openNotificationSettingsURLString)
    }
}
/// The phone was told not to allow it: why, and the way to change it.
struct Refusal: View {
    @Environment(\.palette) private var p
    let text: String; let address: String
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(text).font(.titleS).foregroundStyle(p.accent).frame(maxWidth: .infinity, alignment: .leading)
            BrandButton(label: speak("افتح الإعدادات", "افتحي الإعدادات"), icon: "settings", style: "ghost") { if let url = URL(string: address) { UIApplication.shared.open(url) } }
        }.padding(16).background(p.accentSoft, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }
}
