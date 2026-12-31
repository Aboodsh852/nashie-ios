import SwiftUI
import AVKit
import AVFoundation

/// Replaces every «$key» in a command's arguments with what was entered in the form.
func substitute(_ value: Any, _ values: [String: Any]) -> Any {
    if let list = value as? [Any] { return list.map { substitute($0, values) } }
    if let map = value as? [String: Any] { return map.mapValues { substitute($0, values) } }
    if let text = value as? String, text.hasPrefix("$") { return values[String(text.dropFirst())] ?? "" }
    return value
}

/// What the app adds of its own to the server's screen: on the account what belongs to this phone alone, and the harvest.
func dressing(_ id: String, _ screen: J) -> [J] {
    let blocks: [J] = screen.a("blocks")
    switch id {
    case "account": let at: Int = blocks.firstIndex { $0.type == "buttons" } ?? blocks.count; return Array(blocks[..<at]) + [J(["type": "phone"])] + Array(blocks[at...])
    case "garden", "file": return withHarvest(screen, blocks)
    default: return blocks
    }
}

/// A screen: what was last seen at once, what is new as soon as it arrives.
struct ScreenView: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    /// Handed to the sheets, which take their size of text from the phone.
    @Environment(\.dynamicTypeSize) private var letters
    let route: Route
    var isRoot = false
    /// Closes it where it was opened: surer than asking the system to find what to close.
    var leave: (() -> Void)? = nil
    var selectTab: (String) -> Void = { _ in }
    @State private var params: [String: String] = [:]
    @State private var data: J?
    /// For which choices it is the answer: another halaqa may have been chosen since, and what is still seen is the old one's.
    @State private var shown = ""
    @State private var failure: String?
    /// Whether what is shown is the server's answer for these very parameters.
    @State private var fresh = false
    @State private var form: J?
    @State private var confirm: J?
    @State private var spanning: J?
    @State private var revealed: Reveal?
    @State private var pushed: Route?
    @State private var account = false
    @State private var harvest: Harvest?
    /// Several commands are on their way, one after another.
    @State private var sending = false
    /// Counts what is sent, when it goes and when it is done: an answer asked for in between knows nothing of it.
    @State private var sent = 0

    private var merged: [String: String] {
        var all = route.params.merging(params) { $1 }
        if isRoot { for (key, tabs) in Session.sharedParams where tabs.contains(route.id) { if let value = session.chosen[key] { all[key] = value } } }
        return all
    }
    private var screen: J? { data?.o("screen") }
    private var key: String { Session.key(route.id, merged) }
    private var stale: Bool { data != nil && shown != key }
    /// What is done to someone, or changes something: never from a page that is still of another choice.
    private static let deeds: Set<String> = ["command", "api", "form", "apiForm", "span", "recite", "everyone", "approveAll"]
    /// While the bar of the system is hidden its title is still what the page is called.
    private var named: String { screen?.s("title") ?? route.title ?? session.shell?.a("tabs").first { $0.s("id") == route.id }?.s("label") ?? "" }
    /// The first tab of each account is drawn as a sky and a sheet (Home.swift), and carries its own bar.
    private var home: HomeKind? { isRoot ? homeKind(route.id, session.shell) : nil }
    private var reach: Reach { Reach(perform: perform, setParam: setParam, reload: { await load() }, account: { account = true }) }

    var body: some View {
        inside.frame(maxWidth: .infinity, maxHeight: .infinity)
        .modifier(AboveDock())
        .background { (screen?.s("native") == nil ? p.sheet : p.paper).ignoresSafeArea() }
        .background { SwipeBack() }
        .navigationTitle(named)
        .toolbar(.hidden, for: .navigationBar)
        // What was kept is there at once, before anything is asked for.
        .onAppear { if data == nil, let kept = session.cached(key) { data = kept; shown = key } }
        // What was done with no network goes first: an answer that does not know of it would take it off the screen again.
        .onChange(of: session.online) { _, online in if online { Task { await session.settled(); await load() } } }
        .navigationDestination(item: $pushed) { next in destination(next) }
        .navigationDestination(isPresented: $account) { ScreenView(route: Route(id: "account", title: "الحساب"), leave: { account = false }) }
        .sheet(item: $form) { action in FormSheet(action: action) { values in await submit(action, values) }.dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationDetents(formParts(action.a("fields")).count > 1 ? [.large] : [.medium, .large]).presentationCornerRadius(26) }
        .sheet(item: $revealed) { RevealSheet(reveal: $0).dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft) }
        .sheet(item: $spanning) { action in SpanSheet(action: action) { kind, surah, from, to in spanning = nil; take(action, kind, surah, from, to) }.dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationCornerRadius(26) }
        .alert(confirm?.o("confirm")?.s("title") ?? "", isPresented: Binding(get: { confirm != nil }, set: { if !$0 { confirm = nil } }), presenting: confirm) { action in
            Button(action.o("confirm")?.s("yes") ?? "نعم", role: action.o("confirm")?.b("destructive") == true ? .destructive : nil) { execute(action) }
            Button("تراجع", role: .cancel) {}
        } message: { action in if let text = action.o("confirm")?.s("text") { Text(text) } }
        .fullScreenCover(item: $harvest) { book in HarvestBook(harvest: book).dynamicTypeSize(letters).environmentObject(session).environment(\.palette, p) }
        .task(id: key) { fresh = false; if let kept = session.cached(key) { data = kept; shown = key }; await load(); await follow() }
    }
    @ViewBuilder private var inside: some View {
        Group {
            if let home { HomeView(kind: home, answer: data, failure: failure, reach: reach) }
            else if let screen, screen.s("native") == "mushaf", let ctx = screen.o("mushaf") { MushafTab(ctx: ctx, perform: perform) { account = true } }
            else { drawn(LowWalk.of(route.id, screen ?? J([:]), session.shell, blocks: dressed(screen))) }
        }
    }
    /// One of the screens under a low sky. Before the first answer it is the same page, still, with nothing in it yet.
    @ViewBuilder private func drawn(_ low: Low) -> some View {
        let back: (() -> Void)? = isRoot ? nil : { if let leave { leave() } else { dismiss() } }, door: (() -> Void)? = isRoot ? { account = true } : nil
        if let chat = low.page.first(where: { $0.type == "chat" }) {
            // A conversation fills the screen; the «read» command that comes with unread messages is sent by opening it.
            QuietTop(name: low.name, back: back) { ChatView(block: chat, read: readCommand(screen?.a("blocks") ?? []), run: reload, perform: perform) }
        } else if low.garden != nil {
            GardenHome(low: low, root: isRoot, go: go(low.seam), back: back, account: door, perform: perform, setParam: setParam, refresh: { await load() })
        } else if case .himself = low.living {
            LowPage(low: low, root: isRoot, kept: screen != nil, go: screen == nil ? again : nil, back: back, account: door, act: perform, refresh: { await load() }) { _ in AccountPage(low: low, perform: perform) }
        } else {
            let asking: Bool = screen == nil && failure == nil, sky: Low = screen == nil ? blank : low
            LowPage(low: sky, root: isRoot, waiting: asking, kept: screen != nil, go: screen == nil ? again : go(low.seam), back: back, account: door, choose: choose, act: perform, refresh: { await load() }) { _ in
                PageBlocks(blocks: sky.page, under: sky.under, end: sky.end, wallet: sky.wallet, place: String(route.id.split(separator: "/").first ?? ""), perform: perform, setParam: setParam).opacity(stale ? 0.45 : 1).allowsHitTesting(!stale)
            }
        }
    }
    private var blank: Low {
        var low = Low()
        low.name = named
        if let failure { low.big = "تعذّر الاتصال"; low.line = failure }
        return low
    }
    /// With nothing kept, the one thing to do is to ask again.
    private var again: Go? { failure == nil ? nil : Go(label: speak("حاول مرّةً أخرى", "حاولي مرّةً أخرى"), icon: "arrow.clockwise", short: speak("حاول", "حاولي"), run: reload) }
    private func go(_ seam: Seam?) -> Go? {
        guard let seam else { return nil }
        let words: [String] = seam.label.components(separatedBy: " "), short: String = seam.label.count <= 12 ? seam.label : (words.first ?? seam.label).replacingOccurrences(of: ":", with: "")
        return Go(label: seam.label, icon: symbol(seam.icon), short: short, hint: seam.hint, run: { perform(seam.every ? approval(screen?.a("blocks") ?? []) : seam.action) })
    }
    private func choose(_ block: J, _ one: J) {
        if block.type == "kids" { perform(one.o("action")) } else { setParam(block.s("key") ?? "", one.s("value") ?? "") }
    }

    @ViewBuilder private func destination(_ next: Route) -> some View {
        switch next.kind {
        case "walk": GardenWalk(garden: next.native!.value).modifier(AboveDock())
        case "wird": WirdScreen(action: next.native!.value).onAppear { session.alone = true }.onDisappear { session.alone = false }
        case "recite": ReciteScreen(target: next.native!.value).onAppear { session.alone = true }.onDisappear { session.alone = false }
        case "page": PageScreen(page: next.native!.value.i("page") ?? 1).modifier(AboveDock())
        case "voice": VoiceScreen(action: next.native!.value).onAppear { session.alone = true }.onDisappear { session.alone = false }
        case "find": FindScreen().modifier(AboveDock())
        case "remind": RemindScreen().modifier(AboveDock())
        case "video": VideoScreen(action: next.native!.value).modifier(AboveDock())
        default: ScreenView(route: next, leave: { pushed = nil })
        }
    }

    private func load() async {
        let asked: String = key
        do {
            let answer: J? = try await session.screen(route.id, params: merged)
            // It came after another choice was made: it is not what is asked for now.
            if asked != key { return }
            if let answer { withAnimation(.easeOut(duration: 0.25)) { data = answer; shown = asked } }
            fresh = true; failure = nil
        }
        catch { failure = error.localizedDescription }
    }
    private func follow() async {
        while !Task.isCancelled {
            guard let every = screen?.i("refresh") else { return }
            try? await Task.sleep(nanoseconds: UInt64(every) * 1_000_000_000)
            if Task.isCancelled { return }
            let asked = sent, wanted: String = key
            if let answer = try? await session.screen(route.id, params: merged, rev: fresh ? data?.i("rev") : nil), asked == sent, wanted == key { data = answer; shown = wanted; fresh = true }
        }
    }
    private func dressed(_ screen: J?) -> [J] { screen.map { dressing(route.id, $0) } ?? [] }
    private func reload() { Task { await load() } }
    private func setParam(_ key: String, _ value: String) { if isRoot, Session.sharedParams[key]?.contains(route.id) == true { session.chosen[key] = value } else { params[key] = value } }
    private func readCommand(_ blocks: [J]) -> J? {
        for block in blocks { for item in block.a("items") { if let action = item.o("action"), action.s("name") == "readMessages" { return action } } }
        return nil
    }

    private func perform(_ action: J?) {
        guard let action else { return }
        if stale && Self.deeds.contains(action.type) { return }
        switch action.type {
        case "open":
            let raw = action.s("screen") ?? ""; let parts = raw.split(separator: "?", maxSplits: 1).map(String.init)
            var params: [String: String] = [:]
            if parts.count > 1 { for pair in parts[1].split(separator: "&") { let kv = pair.split(separator: "=", maxSplits: 1).map(String.init); if kv.count == 2 { params[kv[0]] = kv[1] } } }
            pushed = Route(id: parts[0], title: action.s("title"), params: params)
        case "tab": selectTab(action.s("id") ?? "")
        case "param": setParam(action.s("key") ?? "", action.s("value") ?? "")
        case "command", "api": if action.o("confirm") != nil { confirm = action } else { execute(action) }
        case "form", "apiForm": form = action
        case "span": spanning = action
        case "signOut": Task { await session.signOut() }
        case "mushaf":
            // Only the student has the mushaf as a tab; whoever else is sent to a page sees that page.
            let hasTab = session.shell?.a("tabs").contains { $0.s("id") == "mushaf" } ?? false
            if action.i("page") == nil && hasTab { selectTab("mushaf") }
            else { pushed = Route(id: "page", title: "صفحة \(ar(action.i("page") ?? 1))", kind: "page", native: NativeBox(action)) }
        case "wird": pushed = Route(id: "wird", title: action.s("label"), kind: "wird", native: NativeBox(action))
        case "recite": if let target = action.o("target") { pushed = Route(id: "recite", title: target.s("label"), kind: "recite", native: NativeBox(target)) }
        case "video": pushed = Route(id: "video", title: action.s("title"), kind: "video", native: NativeBox(action))
        case "voice", "find", "remind": pushed = Route(id: action.type, kind: action.type, native: NativeBox(action))
        case "walk": if let garden = screen?.a("blocks").first(where: { $0.type == "garden" }) { pushed = Route(id: "walk", title: "البستان", kind: "walk", native: NativeBox(garden)) }
        case "harvest": if let here = harvestOf(screen) { harvest = here } else { Task { harvest = await harvestNow() } }
        case "everyone": markEveryone()
        case "approveAll": confirm = action
        case "link": if let url = URL(string: action.s("url") ?? "") { UIApplication.shared.open(url) }
        default: break
        }
    }
    /// The ayahs chosen: opened to be recited, or sent with the command.
    private func take(_ action: J, _ kind: String, _ surah: Int, _ from: Int, _ to: Int) {
        let low = surah * 1000 + from, high = surah * 1000 + to
        let span: [String: Any] = ["kind": "quran", "from": low, "to": high]
        if action.s("then") == "recite" {
            var target = action.o("target")?.raw ?? [:]
            let name = spanName(surah, from, to)
            target["portionType"] = kind; target["label"] = name; target["span"] = span; target["page"] = pageOf(low); target["lastPage"] = pageOf(high)
            pushed = Route(id: "recite", title: name, kind: "recite", native: NativeBox(J(target)))
        } else {
            var raw = action.raw
            raw["type"] = "command"
            raw["args"] = substitute(action.raw["args"] ?? [Any](), ["portion": ["type": kind, "span": span] as [String: Any]])
            execute(J(raw))
        }
    }
    private static let cheered: Set<String> = ["openChest", "markHome", "submit", "closeSitting", "completeEnrollment", "signPledge"]
    /// «حضر الكلّ»: each place lights as its mark goes out, and for six seconds all of it can be taken back.
    private func markEveryone() {
        let list = unmarked(screen?.a("blocks") ?? [])
        if sending || list.isEmpty { return }
        sending = true; sent += 1
        Task {
            let out = await inTurn(list) { one in if let now = data { data = shownPresent(now, one.id) } }
            await load(); sent += 1
            sending = false
            if !out.why.isEmpty { session.say(stoppedSaid(out.done.isEmpty ? "" : cameSaid(out.done), out), seconds: 7); return }
            // The way back is the server's own; where it does not give one for all of them, none is offered.
            let back = unmarking(screen?.a("blocks") ?? [], out.done.map(\.id))
            if back.count == out.done.count { session.say(cameSaid(out.done), seconds: 6, undo: { takeBack(back) }) } else { session.say(cameSaid(out.done)) }
        }
    }
    private func takeBack(_ list: [Due]) {
        if sending { return }
        sending = true; sent += 1
        Task {
            let out = await inTurn(list)
            await load(); sent += 1
            sending = false
            if out.why.isEmpty { session.say("أُعيد الحضور كما كان") } else { session.say(stoppedSaid("", out), seconds: 7) }
        }
    }
    private func approveEveryone() {
        let list = unapproved(screen?.a("blocks") ?? [])
        if sending || list.isEmpty { return }
        sending = true
        Task {
            let out = await inTurn(list)
            await load()
            sending = false
            let said = out.done.isEmpty ? "" : "اعتُمد مقرّر " + studentsSaid(out.done)
            if out.why.isEmpty { session.say(said) } else { session.say(stoppedSaid(said, out), seconds: 7) }
        }
    }
    /// Over a home nothing bursts: the bead that fills there is joy enough.
    private func told(_ done: String, _ action: J) {
        session.say(done)
        guard Self.cheered.contains(action.s("name") ?? "") else { return }
        if home == nil { session.cheers += 1 } else { UINotificationFeedbackGenerator().notificationOccurred(.success) }
    }
    private func execute(_ action: J) {
        // Something else is done since: taking back what was before it could undo this one too.
        if session.undo != nil { session.hushToast() }
        if action.type == "approveAll" { approveEveryone(); return }
        let args: [Any] = action.raw["args"] as? [Any] ?? [], deed: String = Flight.name(action), whole: Bool = Flight.isWhole(action)
        if action.type == "command" && session.waits(action.s("name") ?? "", args) { session.say("محفوظٌ على هاتفك، ويُرسل حين يعود الاتصال."); return }
        if Flight.deeds.contains(deed) || (whole && Flight.whole) { return }
        Flight.deeds.insert(deed)
        if whole { Flight.whole = true }
        sent += 1
        // Attendance shows at the touch, in the list and on the rug; the answer replaces it, and a refusal takes it back.
        let before: J? = data, marks: Bool = action.s("name") == "setAttendance"
        if marks, let now = data { data = shownMarked(now, action.raw["args"] as? [Any] ?? []) }
        Task {
            defer {
                sent += 1
                if whole { Flight.whole = false }
                Task { try? await Task.sleep(nanoseconds: 1_200_000_000); Flight.deeds.remove(deed) }
            }
            do {
                if action.type == "api" { try await session.rest(action.s("method") ?? "POST", action.s("path") ?? "", body: action.raw["body"] as? [String: Any] ?? [:]) }
                else { try await session.command(action.s("name") ?? "", action.raw["args"] as? [Any] ?? []) }
                if let done = action.s("done") { told(done, action) }
                await load()
            } catch {
                // What waits for the network stays where he put it.
                if marks && (error as? ApiError)?.code != "queued" { data = before }
                session.say(error.localizedDescription); await load()
            }
        }
    }
    /// What went wrong, or nil once it is done (or kept to be sent when the connection is back).
    private func submit(_ action: J, _ values: [String: Any]) async -> String? {
        do {
            if action.type == "apiForm" {
                let body = substitute(action.raw["body"] ?? [String: Any](), values) as? [String: Any] ?? [:]
                let answer = try await session.rest(action.s("method") ?? "POST", action.s("path") ?? "", body: body)
                if let what = action.o("reveal") { revealed = Reveal(what: what, answer: J(answer)) }
                if action.b("signOutAfter") { await session.signOut(); return nil }
            } else {
                let args = substitute(action.raw["args"] ?? [Any](), values) as? [Any] ?? []
                try await session.command(action.s("name") ?? "", args)
            }
            if let done = action.s("done") { told(done, action) }
            reload()
            return nil
        } catch {
            guard (error as? ApiError)?.code == "queued" else { return error.localizedDescription }
            session.say(error.localizedDescription)
            return nil
        }
    }
}

/* ——— A recording ——— */
struct VideoScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    let action: J
    @State private var player: AVPlayer?
    var body: some View {
        VStack(spacing: 0) {
            SlimTop(title: action.s("title") ?? "", back: { dismiss() }) { EmptyView() }
            if let player { VideoPlayer(player: player).aspectRatio(16 / 9, contentMode: .fit) }
            Spacer(minLength: 0)
        }.background(p.sheet).toolbar(.hidden, for: .navigationBar).background { SwipeBack() }
            .onAppear {
                guard let url = URL(string: session.base + (action.s("url") ?? "")) else { return }
                let asset = AVURLAsset(url: url, options: ["AVURLAssetHTTPHeaderFieldsKey": ["Authorization": "Bearer \(session.token ?? "")", "X-Nashie-Client": "app"]])
                let item = AVPlayerItem(asset: asset); let made = AVPlayer(playerItem: item); player = made; made.play()
            }
            .onDisappear {
                guard let player, let lesson = action.s("lessonId"), let student = action.s("studentId") else { player?.pause(); return }
                let now = player.currentTime().seconds, seconds = now.isFinite ? Int(now) : 0, total = player.currentItem?.duration.seconds ?? 0
                player.pause()
                Task { try? await session.command("watchLesson", [lesson, student, seconds, total > 0 && Double(seconds) >= total * 0.9]) }
            }
    }
}
