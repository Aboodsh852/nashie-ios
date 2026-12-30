import AudioToolbox
import SwiftUI

// «القرعة» and «المؤقّت»: the teacher's two tools for an open sitting. Both live on this phone alone; nothing is sent until
// he begins the recitation itself.

/* ——— The draw ——— */
/// Everyone once before anyone twice.
func nextDrawn<D: RandomNumberGenerator>(_ pool: [String], already: [String], but last: String?, using dice: inout D) -> String? {
    let fresh: [String] = pool.filter { !already.contains($0) }
    if let one = fresh.randomElement(using: &dice) { return one }
    let others: [String] = pool.count > 1 ? pool.filter { $0 != last } : pool
    return others.randomElement(using: &dice)
}
/// Whoever is there, has something to recite, and has not been heard yet.
func drawPool(_ sitters: [Sitter], _ subs: [String: String]) -> [Sitter] {
    sitters.filter { one in (one.standing == .came || one.standing == .late) && one.mark == nil && (subs[one.id] ?? "") != "لا مقرّر" }
}
/// The places the ring passes over before it rests: nine of them, never the same twice together, the last one his.
func ringPath(_ pool: [String], to chosen: String) -> [String] {
    guard pool.count > 1, let end = pool.firstIndex(of: chosen) else { return [] }
    var out: [String] = []
    for step in 0..<9 { out.append(pool[((end - 8 + step) % pool.count + pool.count) % pool.count]) }
    return out
}
/// Who has been drawn today, in each halaqa.
@MainActor @Observable final class DrawBook {
    static let shared = DrawBook()
    /// The one drawn last, for the timer to name his turn.
    private(set) var last: String?
    private var shelf: UserDefaults { .standard }
    private func kept() -> [String: [String]] {
        guard shelf.integer(forKey: "draw-day") == dayStamp() else { return [:] }
        return shelf.dictionary(forKey: "drawn") as? [String: [String]] ?? [:]
    }
    func already(_ halaqa: String) -> [String] { kept()[halaqa] ?? [] }
    func note(_ halaqa: String, _ one: Sitter, pool: [String]) {
        var all = kept()
        let before: [String] = all[halaqa] ?? []
        // When everyone has had his turn, a new round begins with him.
        all[halaqa] = pool.allSatisfy { before.contains($0) } ? [one.id] : before + [one.id]
        shelf.set(dayStamp(), forKey: "draw-day"); shelf.set(all, forKey: "drawn")
        last = one.name
    }
    func clear() { last = nil; for key in ["draw-day", "drawn"] { shelf.removeObject(forKey: key) } }
}

struct DrawScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var still
    let sitters: [Sitter]
    /// What each one recites, by his id.
    let subs: [String: String]
    let halaqa: String
    /// Closes this page and then does what is asked.
    let begin: (J?) -> Void
    @State private var chosen: String?
    @State private var lit: String?
    @State private var round = 0
    @State private var opening = false
    /// The first thing he has left to recite, once his page has said it.
    @State private var due: J?
    private var girls: Bool { mostlyGirls(sitters) }
    private var pool: [Sitter] { drawPool(sitters, subs) }
    private var who: Sitter? { chosen.flatMap { id in sitters.first { $0.id == id } } }
    private var nobody: String {
        let came: String = girls ? "حضرت" : "حضر"
        if sitters.contains(where: { $0.standing == .heard }) { return "سُمّع لكلّ من " + came }
        return sitters.contains(where: \.here) ? "لا مقرّر لمن " + came : "لم يُسجَّل حضور أحدٍ بعد"
    }
    private var go: Go {
        if pool.isEmpty && who == nil { return Go(label: "عُد إلى الحلقة", icon: "arrow.uturn.backward", short: "عُد", run: { dismiss() }) }
        if opening { return Go(label: "لحظة…", icon: "mic", short: "لحظة…", run: {}) }
        return Go(label: girls ? "ابدأ معها" : "ابدأ معه", icon: "mic", short: "ابدأ", run: start)
    }
    var body: some View {
        SkyPage(id: "draw", title: who?.name ?? "القرعة", go: go, rooted: false, refresh: nil) { room in sky(room) } sheet: { _ in
            VStack(spacing: 0) {
                if pool.count > 1 && who != nil { QuietLine(label: girls ? "اختر غيرها" : "اختر غيره", act: { if lit == nil && !opening { round += 1 } }).accessibilityIdentifier("draw-again").padding(.top, 34) } else { Color.clear.frame(height: 44).padding(.top, 34) }
                if !pool.isEmpty { Said(listed, 15, 25).foregroundStyle(p.muted).multilineTextAlignment(.center).padding(.top, 14) }
            }.frame(maxWidth: 560).padding(.horizontal, 24)
        }
        .task(id: round) { await draw() }
    }
    /// «يُختار ممّن حضر ولم يُسمَّع له بعد: كريم، ووائل، وأنس.»
    private var listed: String { (girls ? "تُختار ممّن حضرن ولم يُسمَّع لهنّ بعد:\n" : "يُختار ممّن حضر ولم يُسمَّع له بعد:\n") + pool.map(\.name).joined(separator: "، و") + "." }
    private func sky(_ room: SkyRoom) -> some View {
        let tall: CGFloat = room.height * 0.66, spare: CGFloat = tall - room.top - 177
        let wide: CGFloat = min(372, room.box - 18, max(240, spare * 652 / 564))
        return VStack(spacing: 0) {
            ToolTop(title: "القرعة", top: room.top, close: { dismiss() })
            HalaqaScene(sitters: sitters, front: chosen, girls: girls, width: wide, tall: true, lit: lit).padding(.top, 14).comes(.scene)
            Spacer(minLength: 0)
            VStack(spacing: 0) {
                if let who {
                    Said(who.name, 34, 46, .bold).foregroundStyle(.white)
                    Said(subs[who.id] ?? "", 15, 24, .medium).foregroundStyle(Brand.blue100)
                } else if pool.isEmpty { Said(nobody, 28, 40, .bold).foregroundStyle(.white) }
            }
            .multilineTextAlignment(.center).padding(.horizontal, 24).frame(minHeight: 70).dynamicTypeSize(...DynamicTypeSize.accessibility1).accessibilityElement(children: .combine).accessibilitySortPriority(3)
        }
        .padding(.bottom, 38).frame(maxWidth: room.box, minHeight: tall, alignment: .top)
        .background { Glow(radius: 210, strength: 0.4).modifier(FromFoot(left: room.box / 2 - 210, foot: tall / 2 - 230)) }
    }
    /// The ring passes over their places, slower and slower, rests, and the one it rests on comes to the front.
    private func draw() async {
        let names: [String] = pool.map(\.id)
        var dice = SystemRandomNumberGenerator()
        guard let next = nextDrawn(names, already: DrawBook.shared.already(halaqa), but: chosen, using: &dice), let one = sitters.first(where: { $0.id == next }) else { return }
        let path: [String] = still ? [] : ringPath(names, to: next)
        if !path.isEmpty {
            chosen = nil
            for (at, place) in path.enumerated() {
                lit = place
                try? await Task.sleep(nanoseconds: UInt64(90 + 170 * at / 8) * 1_000_000)
                if Task.isCancelled { lit = nil; return }
            }
            try? await Task.sleep(nanoseconds: 260_000_000)
            if Task.isCancelled { lit = nil; return }
        }
        lit = nil; chosen = next
        DrawBook.shared.note(halaqa, one, pool: names)
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        UIAccessibility.post(notification: .announcement, argument: one.name + "، " + (subs[next] ?? ""))
    }
    /// His own page is asked for quietly: the first thing left to recite in it begins at once. Where there is none, or no
    /// network, that page itself is opened.
    private func start() {
        guard let one = who, !opening else { return }
        opening = true; due = nil
        let screen: String = one.action?.s("screen") ?? ""
        let ask = Task {
            guard !screen.isEmpty, let answer = try? await session.screen(screen, params: [:], aside: true) else { return }
            let rows: [J] = (answer.o("screen")?.a("blocks") ?? []).flatMap { $0.a("rows") }
            due = rows.first { $0.o("action")?.type == "recite" }?.o("action")
        }
        // A slow network does not hold him: after six seconds the page is opened as it is.
        let limit = Task { try? await Task.sleep(nanoseconds: 6_000_000_000); if !Task.isCancelled { ask.cancel() } }
        Task { await ask.value; limit.cancel(); begin(due ?? one.action) }
    }
}
/// The first row of a tool's sky: the way out, and its name in the middle.
private struct ToolTop: View {
    let title: String; let top: CGFloat; let close: () -> Void
    var body: some View {
        HStack {
            SkyButton(icon: "xmark", label: "إغلاق", id: "tool-close", act: close)
            Spacer(minLength: 0)
            Said(title, 19, 44, .bold).foregroundStyle(.white).accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            Color.clear.frame(width: 44, height: 44)
        }.padding(.horizontal, 18).padding(.top, top + 7).dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }
}

/* ——— The timer ——— */
/// One turn's time. Its end is kept as an hour of the clock, so that it is right after the screen, or the app, was left.
@MainActor @Observable final class TurnClock {
    static let shared = TurnClock()
    private(set) var minutes: Int
    private(set) var ends: Date?
    /// What was left when it was stopped for a while.
    private(set) var rest: TimeInterval?
    private(set) var over = false
    private(set) var name: String?
    @ObservationIgnored private var bell: Task<Void, Never>?
    private static let hour = "turn-ends", owner = "turn-name"
    private init() {
        let kept: Int = UserDefaults.standard.integer(forKey: "turn-minutes")
        minutes = [3, 5, 7].contains(kept) ? kept : 5
        #if DEBUG
        if Tour.on || Tour.use { return }
        #endif
        // The system may close an app that waits behind a locked phone: the turn is found again by its hour.
        let end: Double = UserDefaults.standard.double(forKey: Self.hour)
        guard end > 0 else { return }
        name = UserDefaults.standard.string(forKey: Self.owner)
        let left: TimeInterval = Date(timeIntervalSince1970: end).timeIntervalSinceNow
        if left > 0 { run(until: Date(timeIntervalSince1970: end)) } else { over = left > -1800; keep(nil) }
    }
    private func keep(_ end: Date?) {
        let shelf = UserDefaults.standard
        guard let end else { shelf.removeObject(forKey: Self.hour); shelf.removeObject(forKey: Self.owner); return }
        shelf.set(end.timeIntervalSince1970, forKey: Self.hour); shelf.set(name, forKey: Self.owner)
    }
    var running: Bool { ends != nil }
    var paused: Bool { rest != nil }
    var whole: TimeInterval { Double(minutes) * 60 }
    func left(_ now: Date = Date()) -> TimeInterval {
        if over { return 0 }
        if let rest { return rest }
        return ends.map { max(0, $0.timeIntervalSince(now)) } ?? whole
    }
    /// How much of it is gone, from nothing to one.
    func gone(_ now: Date = Date()) -> Double { min(1, max(0, 1 - left(now) / whole)) }
    /// «٢:٤٠»
    func said(_ now: Date = Date()) -> String {
        let seconds: Int = Int(left(now).rounded(.up)), part: Int = seconds % 60
        return ar(seconds / 60) + ":" + (part < 10 ? "٠" : "") + ar(part)
    }
    func begin(of name: String?) { self.name = name; run(for: whole) }
    func pause() { guard ends != nil else { return }; rest = left(); ends = nil; bell?.cancel(); keep(nil) }
    func resume() { if let rest { run(for: rest) } }
    func pick(_ value: Int) {
        minutes = value
        UserDefaults.standard.set(value, forKey: "turn-minutes")
        // Another length starts the turn again; before it began it only waits.
        if running { run(for: whole) } else { stop() }
    }
    func stop() { bell?.cancel(); ends = nil; rest = nil; over = false; keep(nil) }
    func clear() { stop(); name = nil }
    private func run(for seconds: TimeInterval) { run(until: Date().addingTimeInterval(seconds)) }
    private func run(until end: Date) {
        bell?.cancel()
        ends = end; rest = nil; over = false
        keep(end)
        bell = Task { [weak self] in
            // A second at a time: while the phone is locked a sleep stands still too, and a long one would go on after it is opened.
            while !Task.isCancelled && Date() < end { try? await Task.sleep(nanoseconds: UInt64(max(0.05, min(1, end.timeIntervalSinceNow)) * 1_000_000_000)) }
            guard !Task.isCancelled, let self, self.ends == end else { return }
            self.ends = nil; self.over = true; self.keep(nil)
            // Once, and only for one who is there: not for a turn that ended while the app was away.
            if Date().timeIntervalSince(end) < 3 {
                AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
                UIAccessibility.post(notification: .announcement, argument: "انتهى الدور")
            }
        }
    }
    #if DEBUG
    /// For the pictures.
    func rehearse(_ seconds: Double, over done: Bool = false) { clear(); minutes = 5; name = "سالم"; if done { over = true } else { run(for: seconds) } }
    #endif
}

struct TimerScreen: View {
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    /// Whose turn it is, where that is known.
    let of: String?
    private var clock: TurnClock { TurnClock.shared }
    private var go: Go {
        if clock.over { return Go(label: "دورٌ جديد", icon: "arrow.clockwise", short: "دورٌ جديد", run: { clock.stop() }) }
        if clock.running { return Go(label: "أوقفه قليلاً", icon: "pause", short: "أوقفه", run: { clock.pause() }) }
        if clock.paused { return Go(label: "تابع", icon: "play", short: "تابع", run: { clock.resume() }) }
        return Go(label: "ابدأ", icon: "play", short: "ابدأ", run: { clock.begin(of: of) })
    }
    var body: some View {
        SkyPage(id: "timer", title: "المؤقّت", go: go, rooted: false, refresh: nil) { room in sky(room) } sheet: { _ in
            VStack(spacing: 0) {
                if clock.running || clock.paused { QuietLine(label: "ابدأ من أوّله", act: { clock.begin(of: clock.name) }).padding(.top, 34) } else { Color.clear.frame(height: 44).padding(.top, 34) }
                Said("يهتزّ الهاتف مرّةً واحدةً حين ينتهي الدور.", 15, 25).foregroundStyle(p.muted).multilineTextAlignment(.center).padding(.top, 14)
            }.frame(maxWidth: 560).padding(.horizontal, 24)
        }
        // The screen stays on while a turn runs.
        .onChange(of: clock.running, initial: true) { _, on in UIApplication.shared.isIdleTimerDisabled = on }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }
    private func sky(_ room: SkyRoom) -> some View {
        let size: CGFloat = room.small ? 214 : 248
        return VStack(spacing: 0) {
            ToolTop(title: "المؤقّت", top: room.top, close: { dismiss() })
            Spacer(minLength: 16)
            TurnRing(size: size).padding(.bottom, 32)
            HStack(spacing: 10) { ForEach([3, 5, 7], id: \.self) { n in length(n) } }.dynamicTypeSize(...DynamicTypeSize.xxLarge)
        }
        .padding(.bottom, 60).frame(maxWidth: room.box, minHeight: room.height * 0.66, alignment: .top)
        .background { Glow(radius: 200, strength: 0.24).modifier(FromFoot(left: room.box / 2 - 200, foot: room.height * 0.66 - room.top - 243 - 200)) }
    }
    private func length(_ n: Int) -> some View {
        let on: Bool = clock.minutes == n
        return Button { UISelectionFeedbackGenerator().selectionChanged(); clock.pick(n) } label: {
            Text(ar(n) + " دقائق").font(.plex(15, .semibold)).lineLimit(1).foregroundStyle(on ? Brand.blue : .white).padding(.horizontal, 18).frame(height: 44).background(on ? Color.white : Color.white.opacity(0.14), in: Capsule()).contentShape(Capsule())
        }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : []).accessibilityIdentifier("minutes-\(n)")
    }
}
private struct TurnRing: View {
    @Environment(\.accessibilityReduceMotion) private var still
    let size: CGFloat
    private var clock: TurnClock { TurnClock.shared }
    var body: some View {
        TimelineView(.animation(minimumInterval: still ? 1 : 0.1, paused: !clock.running)) { line in
            ZStack {
                Circle().stroke(Color.white.opacity(0.16), lineWidth: 14)
                Circle().trim(from: 0, to: CGFloat(clock.gone(line.date))).stroke(Brand.green, style: StrokeStyle(lineWidth: 14, lineCap: .round)).modifier(FromTheTop())
                VStack(spacing: 0) {
                    if clock.over {
                        Said("انتهى الدور", 34, 48, .bold).foregroundStyle(.white)
                        if let name = clock.name { Said("دور " + name, 16, 26, .medium).foregroundStyle(Brand.blue100).multilineTextAlignment(.center) }
                    }
                    else {
                        Said(clock.said(line.date), 64, 80, .bold).foregroundStyle(.white).lineLimit(1)
                        Said(under, 16, 26, .medium).foregroundStyle(Brand.blue100).multilineTextAlignment(.center)
                    }
                }.padding(.horizontal, 26).dynamicTypeSize(...DynamicTypeSize.large)
            }.frame(width: size, height: size).padding(7)
        }
        .accessibilityElement(children: .ignore).accessibilityLabel(clock.over ? "انتهى الدور" : clock.said() + " " + under).accessibilityAddTraits(.updatesFrequently).accessibilityIdentifier("turn")
    }
    private var under: String {
        let whose: String? = clock.name
        if !clock.running && !clock.paused { return whose.map { "دور " + $0 } ?? "وقت الدور" }
        return whose.map { "بقيت من دور " + $0 } ?? "بقيت من الدور"
    }
}
/// The tile that opens it; while a turn runs it says what is left of it.
struct TimerTile: View {
    let open: () -> Void
    private var clock: TurnClock { TurnClock.shared }
    var body: some View {
        if clock.running { TimelineView(.periodic(from: .now, by: 1)) { line in tile("بقي " + clock.said(line.date), clock.gone(line.date)) } }
        else if clock.paused { tile("متوقّف، بقي " + clock.said(), clock.gone()) }
        else { tile(clock.over ? "انتهى الدور" : "وقتٌ عادلٌ لكلّ دور", nil) }
    }
    private func tile(_ sub: String, _ gone: Double?) -> some View { ToolTile(title: "المؤقّت", sub: sub, green: true, height: 142, act: open) { TurnArt(gone: gone) } }
}
private struct TurnArt: View {
    @Environment(\.palette) private var p
    /// How much is gone; a part of a ring where nothing runs.
    let gone: Double?
    var body: some View {
        ZStack {
            Circle().stroke(p.sheet, lineWidth: 8)
            if let gone { Circle().trim(from: 0, to: CGFloat(gone)).stroke(Brand.green, style: StrokeStyle(lineWidth: 8, lineCap: .round)).modifier(FromTheTop()) }
            else { Circle().trim(from: 0, to: 0.75).stroke(Brand.green, style: StrokeStyle(lineWidth: 8, lineCap: .round)).rotationEffect(.degrees(-90)).environment(\.layoutDirection, .leftToRight) }
        }.frame(width: 58, height: 58).padding(5).accessibilityHidden(true)
    }
}
