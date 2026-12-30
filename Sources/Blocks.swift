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

/// A screen: what was last seen at once, what is new as soon as it arrives.
struct ScreenView: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    /// Handed to the sheets, which take their size of text from the phone.
    @Environment(\.dynamicTypeSize) private var letters
    let route: Route
    var isRoot = false
    var selectTab: (String) -> Void = { _ in }
    @State private var params: [String: String] = [:]
    @State private var data: J?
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

    private var merged: [String: String] {
        var all = route.params.merging(params) { $1 }
        if isRoot { for (key, tabs) in Session.sharedParams where tabs.contains(route.id) { if let value = session.chosen[key] { all[key] = value } } }
        return all
    }
    private var screen: J? { data?.o("screen") }

    var body: some View {
        // The bar stands above the screen, not over it: what scrolls ends under it and never runs through its words.
        VStack(spacing: 0) {
            if isRoot && screen?.s("native") != "mushaf" { RootBar(title: screen?.s("title") ?? "", hero: screen?.a("blocks").first { $0.type == "hero" }) { account = true } }
            inside.frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .modifier(AboveDock())
        .background(BrandPage())
        .navigationTitle(screen?.s("title") ?? route.title ?? "")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar(isRoot ? .hidden : .automatic, for: .navigationBar)
        .onChange(of: session.online) { _, online in if online { reload() } }
        .navigationDestination(item: $pushed) { next in destination(next) }
        .navigationDestination(isPresented: $account) { ScreenView(route: Route(id: "account", title: "الحساب")) }
        .sheet(item: $form) { action in FormSheet(action: action) { values in await submit(action, values) }.dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationDetents(formParts(action.a("fields")).count > 1 ? [.large] : [.medium, .large]).presentationCornerRadius(26) }
        .sheet(item: $revealed) { RevealSheet(reveal: $0).dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft) }
        .sheet(item: $spanning) { action in SpanSheet(action: action) { kind, surah, from, to in spanning = nil; take(action, kind, surah, from, to) }.dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationCornerRadius(26) }
        .alert(confirm?.o("confirm")?.s("title") ?? "", isPresented: Binding(get: { confirm != nil }, set: { if !$0 { confirm = nil } }), presenting: confirm) { action in
            Button(action.o("confirm")?.s("yes") ?? "نعم", role: action.o("confirm")?.b("destructive") == true ? .destructive : nil) { execute(action) }
            Button("تراجع", role: .cancel) {}
        } message: { action in if let text = action.o("confirm")?.s("text") { Text(text) } }
        .fullScreenCover(item: $harvest) { book in HarvestBook(harvest: book).dynamicTypeSize(letters).environmentObject(session).environment(\.palette, p) }
        .task(id: Session.key(route.id, merged)) { fresh = false; data = session.cached(Session.key(route.id, merged)) ?? data; await load(); await follow() }
    }
    @ViewBuilder private var inside: some View {
        Group {
            if let screen, screen.s("native") == "mushaf", let ctx = screen.o("mushaf") { MushafTab(ctx: ctx, perform: perform) { account = true } }
            else if let screen {
                let blocks = dressed(screen)
                // A conversation fills the screen; the «read» command that comes with unread messages is sent by opening it.
                if let chat = blocks.first(where: { $0.type == "chat" }) { ChatView(block: chat, read: readCommand(blocks), run: reload, perform: perform) }
                else if blocks.contains(where: { $0.type == "garden" }) { GardenHost(blocks: blocks, perform: perform, setParam: setParam) }
                else {
                    ScrollView { LazyVStack(spacing: 12) { ForEach(Array(blocks.enumerated()), id: \.offset) { index, block in Group { if block.type == "empty" && blocks.count > 2 { QuietEmpty(b: block, perform: perform) } else { BlockView(block: block, perform: perform, setParam: setParam) } }.modifier(Arrive(index: index)) } }.padding(.horizontal, 18).padding(.top, 6).padding(.bottom, 30).frame(maxWidth: 720).frame(maxWidth: .infinity) }
                        .environment(\.wallet, wallet(blocks))
                        .refreshable { await load() }
                }
            }
            else if let failure { VStack(spacing: 12) { Image(systemName: "icloud.slash").font(.system(size: 38)).foregroundStyle(p.muted); Text(failure).font(.plex(15)).foregroundStyle(p.muted).multilineTextAlignment(.center); BrandButton(label: "حاول مرّة أخرى") { Task { await load() } }.frame(width: 200) }.padding(32) }
            else { Skeleton() }
        }
    }

    @ViewBuilder private func destination(_ next: Route) -> some View {
        switch next.kind {
        case "wird": WirdScreen(action: next.native!.value).onAppear { session.alone = true }.onDisappear { session.alone = false }
        case "recite": ReciteScreen(target: next.native!.value).onAppear { session.alone = true }.onDisappear { session.alone = false }
        case "page": PageScreen(page: next.native!.value.i("page") ?? 1).modifier(AboveDock())
        case "voice": VoiceScreen(action: next.native!.value).onAppear { session.alone = true }.onDisappear { session.alone = false }
        case "find": FindScreen().modifier(AboveDock())
        case "remind": RemindScreen().modifier(AboveDock())
        case "video": VideoScreen(action: next.native!.value).modifier(AboveDock())
        default: ScreenView(route: next)
        }
    }

    private func load() async {
        do { if let answer = try await session.screen(route.id, params: merged) { withAnimation(.easeOut(duration: 0.25)) { data = answer } }; fresh = true; failure = nil }
        catch { failure = error.localizedDescription }
    }
    private func follow() async {
        while !Task.isCancelled {
            guard let every = screen?.i("refresh") else { return }
            try? await Task.sleep(nanoseconds: UInt64(every) * 1_000_000_000)
            if Task.isCancelled { return }
            if let answer = try? await session.screen(route.id, params: merged, rev: fresh ? data?.i("rev") : nil) { data = answer; fresh = true }
        }
    }
    /// The market's balance, for its rewards to say how much is missing.
    private func wallet(_ blocks: [J]) -> Int? { guard route.id == "market", let items = blocks.first(where: { $0.type == "stats" })?.a("items"), items.count == 1 else { return nil }; return numberIn(items[0].s("value")) }
    /// What the app adds of its own to the server's screen.
    private func dressed(_ screen: J) -> [J] {
        let blocks = screen.a("blocks")
        switch route.id {
        case "account": return withPhone(blocks)
        case "garden", "file": return withHarvest(screen, blocks)
        case "plan": return withApproval(route.id, blocks)
        // The circle is drawn first: it stands in the place of the counts, and the button over the list it is read from.
        default: return withEveryone(route.id, withCircle(route.id, blocks))
        }
    }
    /// The account also holds what belongs to this phone alone.
    private func withPhone(_ blocks: [J]) -> [J] { let at = blocks.firstIndex { $0.type == "buttons" } ?? blocks.count; return Array(blocks[..<at]) + [J(["type": "phone"])] + Array(blocks[at...]) }
    private func reload() { Task { await load() } }
    private func setParam(_ key: String, _ value: String) { if isRoot, Session.sharedParams[key]?.contains(route.id) == true { session.chosen[key] = value } else { params[key] = value } }
    private func readCommand(_ blocks: [J]) -> J? {
        for block in blocks { for item in block.a("items") { if let action = item.o("action"), action.s("name") == "readMessages" { return action } } }
        return nil
    }

    private func perform(_ action: J?) {
        guard let action else { return }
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
        sending = true
        Task {
            let out = await inTurn(list) { one in if let now = data { data = shownPresent(now, one.id) } }
            await load()
            sending = false
            if !out.why.isEmpty { session.say(stoppedSaid(out.done.isEmpty ? "" : cameSaid(out.done), out), seconds: 7); return }
            // The way back is the server's own; where it does not give one for all of them, none is offered.
            let back = unmarking(screen?.a("blocks") ?? [], out.done.map(\.id))
            if back.count == out.done.count { session.say(cameSaid(out.done), seconds: 6, undo: { takeBack(back) }) } else { session.say(cameSaid(out.done)) }
        }
    }
    private func takeBack(_ list: [Due]) {
        if sending { return }
        sending = true
        Task {
            let out = await inTurn(list)
            await load()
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
    private func execute(_ action: J) {
        // Something else is done since: taking back what was before it could undo this one too.
        if session.undo != nil { session.hushToast() }
        if action.type == "approveAll" { approveEveryone(); return }
        Task {
            do {
                if action.type == "api" { try await session.rest(action.s("method") ?? "POST", action.s("path") ?? "", body: action.raw["body"] as? [String: Any] ?? [:]) }
                else { try await session.command(action.s("name") ?? "", action.raw["args"] as? [Any] ?? []) }
                if let done = action.s("done") { session.say(done); if Self.cheered.contains(action.s("name") ?? "") { session.cheers += 1 } }
                await load()
            } catch { session.say(error.localizedDescription); await load() }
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
            if let done = action.s("done") { session.say(done); if Self.cheered.contains(action.s("name") ?? "") { session.cheers += 1 } }
            reload()
            return nil
        } catch {
            guard (error as? ApiError)?.code == "queued" else { return error.localizedDescription }
            session.say(error.localizedDescription)
            return nil
        }
    }
}

struct Skeleton: View {
    @Environment(\.palette) private var p
    @State private var on = false
    var body: some View { VStack(spacing: 14) { ForEach(0..<5, id: \.self) { n in RoundedRectangle(cornerRadius: n == 0 ? 28 : 22, style: .continuous).fill(n == 0 ? p.accentSoft : p.card).frame(height: n == 0 ? 210 : 74).opacity(on ? 0.95 : 0.45) }; Spacer() }.padding(18).onAppear { withAnimation(.easeInOut(duration: 0.8).repeatForever()) { on = true } } }
}

/* ——— The blocks ——— */
/// A row that slides sideways runs to the screen's own edges, not to the page's margins, where it would look cut.
private struct Bleed: ViewModifier { func body(content: Content) -> some View { content.contentMargins(.horizontal, 18, for: .scrollContent).padding(.horizontal, -18) } }

struct Fact { let label: String; let value: String; var icon: String? = nil; var sub: String? = nil; var strong = true }
/// A label and what stands against it, from a count's tile; a report that has not come is said so.
private func fact(_ item: J) -> Fact { let value = item.s("value") ?? "—"; return value == "—" ? Fact(label: "تقرير اليوم", value: "لم يصل بعد", strong: false) : Fact(label: item.s("label") ?? "", value: value) }
/// Facts to be read, not touched: one card, a line for each.
struct Facts: View {
    @Environment(\.palette) private var p
    let facts: [Fact]
    var body: some View {
        WhiteCard(padding: 0) {
            ForEach(Array(facts.enumerated()), id: \.offset) { index, item in
                if index > 0 { Rectangle().fill(p.line.opacity(0.6)).frame(height: 1).padding(.horizontal, 18) }
                line(item)
            }
        }
    }
    private func line(_ f: Fact) -> some View {
        // A line with words of its own under it is a title; one with only a value is that value's label.
        let title = f.value.isEmpty || f.sub != nil, strong = f.strong && !title
        return HStack(spacing: 12) {
            if let icon = f.icon { Image(systemName: symbol(icon)).font(.system(size: 17, weight: .medium)).foregroundStyle(p.accent).frame(width: 24) }
            VStack(alignment: .leading, spacing: 1) {
                Text(f.label).font(title ? .titleM : .body2).foregroundStyle(title ? p.head : p.muted)
                if let sub = f.sub { Text(sub).font(.small).foregroundStyle(p.muted) }
            }.multilineTextAlignment(.leading)
            Spacer(minLength: 0)
            if !f.value.isEmpty { Text(rtl(f.value)).font(strong ? .titleM : .titleS).foregroundStyle(strong ? p.head : p.muted).multilineTextAlignment(.trailing) }
        }.padding(.horizontal, 18).padding(.vertical, 13).accessibilityElement(children: .combine)
    }
}
/// Neighbouring rows that only tell something go together as one card; whatever can be touched keeps its own.
func runsOf(_ rows: [J]) -> [[J]] {
    func told(_ r: J) -> Bool { r.o("action") == nil && r.a("segments").isEmpty && r.o("avatar") == nil && (r.i("badge") ?? 0) == 0 && figureIn(r.s("trailing")) == nil && !["muted", "warn"].contains(r.s("tone") ?? "") && r.s("icon") != "medal" }
    var out: [[J]] = []
    for row in rows { if told(row), let last = out.last?.last, told(last) { out[out.count - 1].append(row) } else { out.append([row]) } }
    return out
}
/// Something still to come, on a page that has more to say: written quietly, in a line of its own.
struct QuietEmpty: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var type
    let b: J; let perform: (J?) -> Void
    var body: some View {
        WhiteCard(padding: 18) {
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(b.s("title") ?? "").font(.titleS).foregroundStyle(p.greenInk)
                    if let text = b.s("text") { Text(text).font(.title2b).foregroundStyle(p.head) }
                }.frame(maxWidth: .infinity, alignment: .leading)
                // The words come first: with large letters they take the whole card.
                if type <= .xxLarge, let art = artOf(icon: b.s("icon"), girl: session.girl) { ArtGround(name: art, height: 64, round: 20).frame(maxWidth: 104) }
            }
            if let action = b.o("action") { BrandButton(label: action.s("label") ?? "", style: "soft") { perform(action.o("action")) }.padding(.top, 14) }
        }
    }
}
struct BlockView: View {
    let block: J; let perform: (J?) -> Void; let setParam: (String, String) -> Void
    var body: some View {
        switch block.type {
        case "hero": Hero(b: block)
        case "kids": Kids(b: block, perform: perform)
        case "steps": Steps(b: block, perform: perform)
        case "verdict": Verdict(b: block, perform: perform)
        case "section": SectionHead(b: block, perform: perform)
        case "rows": Rows(b: block, perform: perform)
        case "stats": Stats(b: block)
        case "meter": Meter(b: block)
        case "note": Note(b: block, perform: perform)
        case "filter": FilterBar(b: block, setParam: setParam)
        case "buttons": Buttons(b: block, perform: perform)
        case "garden": GardenView(b: block).frame(height: 260).clipShape(RoundedRectangle(cornerRadius: 28, style: .continuous))
        case "phone": PhoneCard(perform: perform)
        case "circle": if let seats = seatsOf(block.a("rows")) { HalaqaCircle(seats: seats, line: block.s("line"), perform: perform) }
        case "text": TextLines(lines: block.strings("lines"))
        case "chest": ChestCard(b: block, perform: perform)
        case "mates": Mates(b: block)
        case "trend": Trend(b: block)
        case "stages": Stages(b: block)
        case "empty": EmptyBlock(b: block, perform: perform)
        default: EmptyView()
        }
    }
}

/// «أ. خالد الزعبي» is greeted «أ. خالد», not by the title alone that the first word gives.
func calledBy(_ first: String?, _ full: String?) -> String? {
    let titles: Set<String> = ["أ.", "أ", "د.", "د", "الشيخ", "الشيخة", "الأستاذ", "الأستاذة", "المعلّم", "المعلّمة"]
    guard let first, let full, titles.contains(first), full.hasPrefix(first) else { return first }
    return full.split(separator: " ").prefix(2).joined(separator: " ")
}

/// A quality is kept as ٠ excellent, ١ good, ٢ needs care; an older server offers ١–٥, where ٥ would take the most off the day.
func fairRating(_ segments: [J]) -> [J] {
    guard segments.count == 5, segments.allSatisfy({ $0.o("action")?.s("name") == "rate" }) else { return segments }
    let kept = (segments.firstIndex { $0.b("selected") } ?? -1) + 1
    let scale: [(String, String)] = [("ممتاز", "green"), ("حسن", "blue"), ("يحتاج عناية", "warn")]
    return scale.enumerated().map { value, item in
        var raw = segments[0].raw
        var action = raw["action"] as? [String: Any] ?? [:]
        var args = action["args"] as? [Any] ?? []
        if args.count > 3 { args[3] = value }
        action["args"] = args
        raw["action"] = action; raw["label"] = item.0; raw["tone"] = item.1; raw["selected"] = kept == value
        return J(raw)
    }
}

/// The day and where the halaqa is, under the greeting that stands in the bar; on the account's page, whose it is.
private struct Hero: View {
    @Environment(\.palette) private var p
    let b: J
    private var line: String { [b.s("eyebrow"), b.s("pill")].compactMap { $0 }.joined(separator: " · ") }
    var body: some View {
        if b.s("name") == nil {
            HeroCard {
                Text(b.s("title") ?? "").font(.headline2).foregroundStyle(.white)
                if let text = b.s("text") { Text(text).font(.titleS).foregroundStyle(Brand.green) }
            }
        } else {
            VStack(alignment: .leading, spacing: 0) {
                Text(line).font(.small).foregroundStyle(p.muted)
                if let text = b.s("text") { Text(text).font(.body2).foregroundStyle(p.ink) }
            }.frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 6)
        }
    }
}

private struct Kids: View {
    let b: J; let perform: (J?) -> Void
    var body: some View { ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 10) { ForEach(b.a("items")) { kid in KidCard(kid: kid) { perform(kid.o("action")) } } } }.modifier(Bleed()) }
}
private struct KidCard: View {
    @Environment(\.palette) private var p
    let kid: J; let pick: () -> Void
    var body: some View {
        let on = kid.b("selected")
        Button(action: pick) {
            HStack(spacing: 10) {
                Avatar(letter: String((kid.s("name") ?? "").prefix(1)), girl: kid.b("girl"), size: 40)
                VStack(alignment: .leading, spacing: 0) {
                    Text(kid.s("name") ?? "").font(.titleM).foregroundStyle(on ? .white : p.head)
                    if let status = kid.s("status"), !status.isEmpty { Text(status).font(.small).foregroundStyle(on ? Brand.green200 : p.muted).lineLimit(1) }
                }
            }
            .padding(.leading, 10).padding(.trailing, 18).padding(.vertical, 9)
            .background(on ? Brand.blue : p.card, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(on ? Brand.blue : p.line))
        }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// What is required, written out line by line on the deep card, the steps as bars that fill, and one white button.
private struct Steps: View {
    let b: J; let perform: (J?) -> Void
    var body: some View {
        HeroCard {
            Text(b.s("eyebrow") ?? "").font(.titleS).foregroundStyle(Brand.green)
            required
            if let say = b.s("say") { Text(say).font(.body2).foregroundStyle(Brand.blue100).padding(.top, 6) }
            stepsLine
            if let ready = b.s("ready") { Label(ready, systemImage: "checkmark").font(.titleM).foregroundStyle(.white).padding(.top, 14) }
            if let primary = b.o("primary") { mainButton(primary).padding(.top, 16) }
            quietLinks
        }
    }
    @ViewBuilder private var required: some View {
        let items = b.a("items")
        if items.isEmpty { Text(b.s("title") ?? "").font(.display).foregroundStyle(.white) }
        ForEach(Array(items.enumerated()), id: \.offset) { index, item in PortionLine(kind: item.s("kind") ?? "", title: item.s("title") ?? "", first: index == 0) }
    }
    @ViewBuilder private var stepsLine: some View {
        let steps = b.a("steps")
        if !steps.isEmpty { HStack(alignment: .top, spacing: 8) { ForEach(steps) { StepBar(step: $0) } }.padding(.top, 16) }
    }
    private func mainButton(_ main: J) -> some View {
        Button { UIImpactFeedbackGenerator(style: .light).impactOccurred(); perform(main.o("action")) } label: {
            HStack(spacing: 10) {
                if let icon = main.s("icon") { Image(systemName: symbol(icon)).foregroundStyle(Brand.greenStrong) }
                Text(main.s("label") ?? "").font(.titleM)
                Spacer()
                Image(systemName: "chevron.left").font(.system(size: 14, weight: .bold))
            }.foregroundStyle(Brand.blue).padding(.horizontal, 18).frame(minHeight: 54).background(.white, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        }.buttonStyle(Press()).accessibilityIdentifier("primary")
    }
    @ViewBuilder private var quietLinks: some View {
        if b.o("secondary") != nil || b.o("link") != nil {
            HStack {
                if let s = b.o("secondary") {
                    Button { perform(s.o("action")) } label: {
                        HStack(spacing: 4) { if s.b("done") { Image(systemName: "checkmark").font(.system(size: 12, weight: .bold)) }; Text(s.s("label") ?? "").font(.titleS) }
                            .foregroundStyle(s.b("done") ? Brand.green : .white).frame(minHeight: 44)
                    }.buttonStyle(Press())
                }
                Spacer()
                if let l = b.o("link") { Button { perform(l.o("action")) } label: { Text(l.s("label") ?? "").font(.titleS).foregroundStyle(.white).frame(minHeight: 44) }.buttonStyle(Press()) }
            }.padding(.horizontal, 6).padding(.top, 6)
        }
    }
}
private struct StepBar: View {
    let step: J
    var body: some View {
        let state = step.s("state") ?? "next"
        VStack(alignment: .leading, spacing: 6) {
            FillBar(share: state == "done" ? 1 : state == "now" ? 0.5 : 0, color: Brand.green, track: .white.opacity(0.2))
            Text(step.s("label") ?? "").font(state == "now" ? .plex(14, .bold) : .small).foregroundStyle(state == "next" ? Brand.blue200 : .white)
        }.frame(maxWidth: .infinity, alignment: .leading)
    }
}
private struct PortionLine: View {
    let kind: String; let title: String; let first: Bool
    var body: some View {
        HStack {
            Text(title).font(first ? .headline2 : .titleM).foregroundStyle(.white).frame(maxWidth: .infinity, alignment: .leading)
            Text(kind).font(.labelM).foregroundStyle(.white).padding(.horizontal, 12).padding(.vertical, 3).background(.white.opacity(0.14), in: Capsule())
        }.padding(.top, first ? 4 : 8)
    }
}

private struct Verdict: View {
    @Environment(\.palette) private var p
    let b: J; let perform: (J?) -> Void
    var body: some View {
        WhiteCard {
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 1) {
                    Text(b.s("eyebrow") ?? "").font(.titleS).foregroundStyle(p.greenInk)
                    Text(b.s("title") ?? "").font(.title2b).foregroundStyle(p.head)
                    if b.s("big") == nil, let stars = b.i("stars") { HStack(spacing: 2) { ForEach(0..<5, id: \.self) { n in Image(systemName: "star.fill").font(.system(size: 18)).foregroundStyle(n < stars ? p.green : p.line) } }.padding(.top, 4) }
                    if let fruits = b.s("fruits") {
                        Button { perform(b.o("action")) } label: { Label(fruits, systemImage: "leaf.fill").font(.plex(14, .bold)).foregroundStyle(p.greenInk).padding(.horizontal, 12).padding(.vertical, 6).background(p.greenSoft, in: Capsule()) }.buttonStyle(Press()).padding(.top, 6)
                    }
                }
                Spacer()
                if let big = b.s("big") { if let n = numberIn(big) { Ring(share: Double(n) / 100, label: big) } else { Text(big).font(.headline2).foregroundStyle(p.green) } }
            }
            ForEach(b.a("lines")) { VerdictLine(line: $0).padding(.top, 8) }
        }
    }
}
private struct VerdictLine: View {
    @Environment(\.palette) private var p
    let line: J
    var body: some View {
        let clean = line.s("tone") == "green"
        HStack { Text(line.s("label") ?? "").font(.titleS).foregroundStyle(p.head); Spacer(); Text(line.s("text") ?? "").font(.body2).foregroundStyle(clean ? p.greenInk : p.muted) }
            .padding(.horizontal, 14).padding(.vertical, 10).background(clean ? p.greenSoft : p.tint, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}

private struct SectionHead: View {
    @Environment(\.palette) private var p
    let b: J; let perform: (J?) -> Void
    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 0) { Text(b.s("title") ?? "").font(.title2b).foregroundStyle(p.head); if let sub = b.s("sub") { Text(sub).font(.small).foregroundStyle(p.muted) } }
            Spacer()
            if let a = b.o("action") { Button { perform(a.o("action")) } label: { Text(a.s("label") ?? "").font(.plex(14, .bold)).foregroundStyle(p.accent).padding(.horizontal, 16).frame(minHeight: 44).background(p.card, in: Capsule()).overlay(Capsule().stroke(p.line)) }.buttonStyle(Press()) }
        }.padding(.top, 12).padding(.leading, 6)
    }
}

private struct Rows: View {
    @Environment(\.palette) private var p
    @Environment(\.wallet) private var wallet
    let b: J; let perform: (J?) -> Void
    @State private var query = ""; @State private var all = false
    private var found: [J] { let rows = b.a("rows"); return query.isEmpty ? rows : rows.filter { (($0.s("title") ?? "") + " " + ($0.s("sub") ?? "")).contains(query) } }
    var body: some View {
        let rows = found
        let medals = !rows.isEmpty && rows.allSatisfy { $0.s("icon") == "medal" && $0.o("action") == nil }
        let shown = all || !query.isEmpty || rows.count <= 24 ? rows : Array(rows.prefix(20))
        VStack(spacing: 10) {
            if let hint = b.s("searchable") { InputField(label: hint, text: $query).overlay(alignment: .trailing) { Image(systemName: "magnifyingglass").font(.system(size: 17, weight: .semibold)).foregroundStyle(p.accent).padding(.trailing, 16).allowsHitTesting(false).accessibilityHidden(true) } }
            if medals { Medals(rows: rows) }
            else {
                ForEach(Array(runsOf(shown).enumerated()), id: \.offset) { _, group in if group.count > 1 { Facts(facts: group.map { r in Fact(label: r.s("title") ?? "", value: r.s("trailing") ?? "", icon: r.s("icon"), sub: r.s("sub").flatMap { $0.isEmpty ? nil : $0 }) }) } else if let row = group.first { line(row) } }
                if shown.count < rows.count { BrandButton(label: "اعرض الباقي (\(ar(rows.count - shown.count)))", style: "soft") { all = true } }
            }
            if rows.isEmpty { Text("لا نتائج").font(.body2).foregroundStyle(p.muted).padding(20) }
        }
    }
    @ViewBuilder private func line(_ row: J) -> some View {
        if let wallet, let price = figureIn(row.s("trailing")) { StoreRow(row: row, price: price, wallet: wallet, perform: perform) } else { RowView(row: row, perform: perform) }
    }
}

private struct RowView: View {
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var type
    let row: J; let perform: (J?) -> Void
    /// A touch shows at once; the server's answer replaces it, and a refusal takes it back.
    @State private var touched: String?
    private func isOn(_ s: J) -> Bool { guard let touched else { return s.b("selected") }; return touched == s.s("label") && !s.b("selected") }
    private func touch(_ s: J) {
        if s.o("action")?.o("confirm") == nil { touched = s.s("label"); Task { try? await Task.sleep(nanoseconds: 4_000_000_000); touched = nil } }
        perform(s.o("action"))
    }
    private var state: String { row.a("segments").map { $0.b("selected") ? "1" : "0" }.joined() }
    private var segments: [J] { fairRating(row.a("segments")) }
    /// Three short words fit beside a name; anything longer goes under it.
    private var beside: Bool { let s = segments; return (2...3).contains(s.count) && row.o("avatar") != nil && s.reduce(0) { $0 + ($1.s("label") ?? "").count } <= 16 && type <= .xLarge && UIScreen.main.bounds.width >= 360 }
    /// What takes something away is offered quietly, not in the green of what is good to do.
    private static let undoing: Set<String> = ["إلغاء", "ألغِ", "أغلقه", "أخرِجه", "أخرِجها", "احذف", "حذف"]
    var body: some View {
        let action = row.o("action")
        // A row with choices of its own is not one button: each choice stays within reach, by touch and by VoiceOver.
        Group {
            if action == nil { card }
            else if segments.isEmpty { Button { perform(action) } label: { card }.buttonStyle(Press()) }
            else { card.onTapGesture { perform(action) } }
        }
            .onChange(of: state) { _, _ in touched = nil }
    }
    private var card: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                lead
                if row.o("action") != nil && !segments.isEmpty { words.accessibilityElement(children: .combine).accessibilityAddTraits(.isButton).accessibilityAction { perform(row.o("action")) } } else { words }
                Spacer(minLength: 0)
                if let badge = row.i("badge"), badge > 0 { Text(ar(badge)).font(.labelM).foregroundStyle(.white).padding(.horizontal, 8).padding(.vertical, 1).background(Brand.greenStrong, in: Capsule()) }
                if let trailing = row.s("trailing") { Text(trailing).font(figureIn(trailing) != nil ? .title2b : .labelM).foregroundStyle(figureIn(trailing) != nil ? p.accent : p.muted) }
                if beside { SegmentBar(segments: segments, compact: true, isOn: isOn, touch: touch).fixedSize().layoutPriority(1) }
                if let only { single(only) }
                if segments.isEmpty, let type = row.o("action")?.type, type != "command", type != "api" { Image(systemName: "chevron.left").font(.system(size: 13, weight: .semibold)).foregroundStyle(p.muted) }
            }
            if !segments.isEmpty && !beside && only == nil { under }
        }
        .padding(13).background(p.card, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(p.line.opacity(0.7))).contentShape(Rectangle())
    }
    /// A switch, or one short word: it stands at the end of the row itself.
    private var isSwitch: Bool { ["مفعّل", "موقوف"].contains(segments.first?.s("label") ?? "") }
    private var only: J? { let s = segments; return s.count == 1 && (isSwitch || (s[0].s("label") ?? "").count <= 8) ? s[0] : nil }
    @ViewBuilder private func single(_ s: J) -> some View {
        let on = isOn(s), undo = Self.undoing.contains(s.s("label") ?? "") || s.o("action")?.o("confirm")?.b("destructive") == true
        if isSwitch { Toggle(row.s("title") ?? "", isOn: Binding(get: { on }, set: { _ in touch(s) })).labelsHidden().tint(Brand.greenStrong) }
        else {
            Button { touch(s) } label: {
                HStack(spacing: 4) { if on { Image(systemName: "checkmark").font(.system(size: 12, weight: .bold)) }; Text(s.s("label") ?? "").font(.plex(14, .bold)) }
                    .foregroundStyle(on ? .white : undo ? p.muted : p.greenInk).padding(.horizontal, 16).frame(minHeight: 42).background(on ? Brand.greenStrong : undo ? p.tint : p.greenSoft, in: RoundedRectangle(cornerRadius: 15, style: .continuous))
            }.buttonStyle(Press())
        }
    }
    @ViewBuilder private var lead: some View {
        if let avatar = row.o("avatar") { Avatar(letter: avatar.s("letter") ?? "", girl: avatar.b("girl"), size: 44) }
        else if row.s("icon") != nil { IconTile(icon: row.s("icon"), tone: row.s("tone")) }
    }
    private var words: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(row.s("title") ?? "").font(.titleM).foregroundStyle(row.s("tone") == "muted" ? p.muted : p.head).multilineTextAlignment(.leading)
            if let sub = row.s("sub"), !sub.isEmpty { Text(sub).font(.small).foregroundStyle(row.s("tone") == "warn" ? p.accent : p.muted).lineLimit(2).multilineTextAlignment(.leading) }
        }
    }
    @ViewBuilder private var under: some View {
        if segments.count == 1, let only = segments.first { BrandButton(label: only.s("label") ?? "", style: only.s("tone") == "green" && (only.b("selected") || touched != nil) ? "green" : "soft") { touch(only) } }
        else { SegmentBar(segments: segments, compact: false, isOn: isOn, touch: touch) }
    }
}

/// One choice at a time on one quiet track; the chosen one is filled.
private struct SegmentBar: View {
    @Environment(\.palette) private var p
    let segments: [J]; let compact: Bool; let isOn: (J) -> Bool; let touch: (J) -> Void
    var body: some View { HStack(spacing: 0) { ForEach(segments) { s in part(s) } }.padding(3).background(p.tint, in: RoundedRectangle(cornerRadius: 16, style: .continuous)) }
    private func fill(_ tone: String?) -> Color { switch tone { case "green": return Brand.greenStrong; case "warn": return p.dark ? Brand.blueMid : Brand.navy; default: return Brand.blue } }
    private func part(_ s: J) -> some View {
        let on = isOn(s)
        return Button { UISelectionFeedbackGenerator().selectionChanged(); touch(s) } label: {
            Text(s.s("label") ?? "").font(compact ? .labelM : .plex(14, .bold)).lineLimit(1).foregroundStyle(on ? .white : p.muted)
                .padding(.horizontal, compact ? 9 : 4).frame(maxWidth: compact ? nil : .infinity, minHeight: 42)
                .background(on ? fill(s.s("tone")) : .clear, in: RoundedRectangle(cornerRadius: 13, style: .continuous)).contentShape(Rectangle())
        }.buttonStyle(Press()).animation(.easeOut(duration: 0.18), value: on).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// A reward: what it costs, and either the button that asks for it or how much is still missing.
private struct StoreRow: View {
    @Environment(\.palette) private var p
    let row: J; let price: Int; let wallet: Int; let perform: (J?) -> Void
    var body: some View {
        WhiteCard {
            HStack(spacing: 13) {
                IconTile(icon: row.s("icon"), tone: row.s("tone") == "muted" ? "muted" : "green", size: 50)
                VStack(alignment: .leading, spacing: 1) { Text(row.s("title") ?? "").font(.titleM).foregroundStyle(p.head); if let sub = row.s("sub"), !sub.isEmpty { Text(sub).font(.small).foregroundStyle(p.muted) } }
                Spacer(minLength: 0)
                VStack(spacing: 0) { Text(ar(price)).font(.title2b).foregroundStyle(p.accent); Text(countedWord(price, "ثمرة", "ثمرتان", "ثمرات", "ثمرة")).font(.small).foregroundStyle(p.muted) }
            }
            if let action = row.o("action") { BrandButton(label: speak("اطلبها", "اطلبيها"), icon: "gift") { perform(action) }.padding(.top, 12) }
            else if wallet < price {
                FillBar(share: Double(wallet) / Double(price), color: p.green, track: p.tint).padding(.top, 14)
                Text("ينقصك " + counted(price - wallet, "ثمرةٌ واحدة", "ثمرتان", "ثمرات", "ثمرة")).font(.small).foregroundStyle(p.muted).padding(.top, 6)
            }
        }
    }
}

/// The medals as insignia: earned ones in colour, the others waiting in outline.
private struct Medals: View {
    let rows: [J]
    var body: some View { LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10, alignment: .top), count: 3), spacing: 10) { ForEach(rows) { MedalCard(m: $0) } } }
}
private struct MedalCard: View {
    @Environment(\.palette) private var p
    let m: J
    var body: some View {
        let earned = m.s("tone") == "green"
        VStack(spacing: 2) {
            ZStack {
                if earned { StarShape().fill(LinearGradient(colors: [Brand.blueMid, Brand.blueDeep], startPoint: .topLeading, endPoint: .bottomTrailing)) } else { StarShape().fill(p.tint) }
                StarShape().stroke(earned ? Brand.green : p.line, style: StrokeStyle(lineWidth: 1.5, lineJoin: .round)).padding(6)
                Image(systemName: earned ? "rosette" : "lock").font(.system(size: 20, weight: .medium)).foregroundStyle(earned ? .white : p.muted)
            }.frame(width: 62, height: 62).padding(.bottom, 6)
            Text(m.s("title") ?? "").font(.titleS).foregroundStyle(earned ? p.head : p.muted)
            Text(m.s("sub") ?? "").font(.small).foregroundStyle(p.muted)
            if let tier = m.s("trailing") { Text(tier).font(.labelM).foregroundStyle(p.greenInk) }
        }
        .multilineTextAlignment(.center).padding(.horizontal, 8).padding(.vertical, 14).frame(maxWidth: .infinity, minHeight: 176, alignment: .top)
        .background(p.card, in: RoundedRectangle(cornerRadius: 22, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(p.line.opacity(0.7)))
    }
}

private struct Stats: View {
    @Environment(\.wallet) private var wallet
    let b: J
    var body: some View {
        let items = b.a("items")
        // How the day went is words, not figures: it is written out, line by line.
        if (items.count == 1 && wallet == nil) || !items.contains(where: { ($0.s("value") ?? "").contains(where: \.isNumber) }) { Facts(facts: items.map(fact)) }
        else if items.count == 1, let one = items.first {
            HeroCard { Text(one.s("label") ?? "").font(.titleS).foregroundStyle(Brand.green); Text(rtl(one.s("value") ?? "")).font(.display).foregroundStyle(.white) }
        } else {
            // Four are two and two, so that no figure is broken over lines.
            let width = items.count == 4 ? 2 : 3
            VStack(spacing: 10) {
                ForEach(Array(stride(from: 0, to: items.count, by: width)), id: \.self) { start in
                    HStack(alignment: .top, spacing: 10) { ForEach(Array(items[start..<min(items.count, start + width)])) { StatTile(item: $0) } }.fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }
}
private struct StatTile: View {
    @Environment(\.palette) private var p
    let item: J
    private var value: String { let v = item.s("value") ?? ""; return v == "—" ? "لا تقرير بعد" : v }
    private var pair: (Int, Int)? { guard let done = numberIn(value), let of = numberIn(item.s("of")), of > 0 else { return nil }; return (done, of) }
    /// «٠» alone reads as a dot, so nothing is said in words.
    private var said: String {
        guard let pair else { return numberIn(value) == 0 ? "صفر" : value }
        if pair.0 > 0 { return "\(ar(pair.0)) من \(ar(pair.1))" }
        let things = ["الأجزاء", "المقاعد"].contains(item.s("label") ?? "")
        return "\(things ? "صفر" : "لا أحد") من \(ar(pair.1))"
    }
    var body: some View {
        VStack(spacing: 2) {
            Text(rtl(said)).font(value.count > 7 ? .titleS : .headline2).foregroundStyle(item.s("tone") == "green" ? p.greenInk : p.accent).minimumScaleFactor(0.7)
            Text(item.s("label") ?? "").font(.small).foregroundStyle(p.muted)
            if let pair { FillBar(share: Double(pair.0) / Double(pair.1), color: p.green, track: p.tint, height: 5).padding(.top, 6) }
        }
        .multilineTextAlignment(.center).padding(.horizontal, 10).padding(.vertical, 14).frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(p.card, in: RoundedRectangle(cornerRadius: 22, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(p.line.opacity(0.7)))
    }
}

private struct Meter: View {
    @Environment(\.palette) private var p
    let b: J
    var body: some View {
        let share = min(1, max(0, (b.d("value") ?? 0) / max(1, b.d("max") ?? 1)))
        WhiteCard {
            HStack { Text(b.s("label") ?? "").font(.titleM).foregroundStyle(p.head); Spacer(); Text(rtl(b.s("text") ?? "\(ar(Int((share * 100).rounded())))٪")).font(.plex(14, .bold)).foregroundStyle(p.greenInk) }
            FillBar(share: share, color: b.s("tone") == "green" ? p.green : p.accent, track: p.tint, height: 8).padding(.top, 12)
        }
    }
}

private struct Note: View {
    @Environment(\.palette) private var p
    let b: J; let perform: (J?) -> Void
    var body: some View {
        let green = b.s("tone") == "green"
        let fg = green ? p.greenInk : p.accent
        let action = b.o("action")
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 9) { if let icon = b.s("icon") { Image(systemName: symbol(icon)).font(.system(size: 18, weight: .medium)) }; if let title = b.s("title") { Text(title).font(.titleS) } }.foregroundStyle(fg)
            if let text = b.s("text"), !text.isEmpty { Text(text).font(action != nil ? .titleM : .plex(16)).foregroundStyle(p.head).padding(.top, 4) }
            if let action {
                Button { perform(action.o("action")) } label: {
                    HStack { Text(action.s("label") ?? "").font(.plex(14, .bold)); Spacer(); Image(systemName: "chevron.left").font(.system(size: 13, weight: .bold)) }
                        .foregroundStyle(fg).padding(.horizontal, 16).frame(minHeight: 48).background(p.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                }.buttonStyle(Press()).padding(.top, 12)
            }
        }.frame(maxWidth: .infinity, alignment: .leading).padding(16).background(green ? p.greenSoft : p.accentSoft, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }
}

private struct FilterBar: View {
    @Environment(\.palette) private var p
    let b: J; let setParam: (String, String) -> Void
    @State private var picked: String?
    var body: some View {
        let options = b.a("options")
        Group {
            if options.count <= 3 { HStack(spacing: 0) { ForEach(options) { segment($0) } }.padding(4).background(p.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(p.line.opacity(0.7))) }
            else { ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 8) { ForEach(options) { chip($0) } } }.modifier(Bleed()) }
        }.onChange(of: b.s("value")) { _, _ in picked = nil }
    }
    private func isOn(_ o: J) -> Bool { o.s("value") == (picked ?? b.s("value")) }
    private func pick(_ o: J) { UISelectionFeedbackGenerator().selectionChanged(); picked = o.s("value"); setParam(b.s("key") ?? "", o.s("value") ?? "") }
    private func segment(_ o: J) -> some View {
        let on = isOn(o)
        return Button { pick(o) } label: { Text(o.s("label") ?? "").font(.plex(14, .bold)).lineLimit(1).foregroundStyle(on ? .white : p.muted).frame(maxWidth: .infinity, minHeight: 44).background(on ? Brand.blue : .clear, in: RoundedRectangle(cornerRadius: 15, style: .continuous)).contentShape(Rectangle()) }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
    private func chip(_ o: J) -> some View {
        let on = isOn(o), badge = o.i("badge") ?? 0
        let label = (o.s("label") ?? "") + (badge > 0 ? " (\(ar(badge)))" : "")
        return Button { pick(o) } label: { Text(label).font(.plex(14, .bold)).foregroundStyle(on ? .white : p.ink).padding(.horizontal, 16).frame(minHeight: 42).background(on ? Brand.blue : p.card, in: Capsule()).overlay(Capsule().stroke(on ? Brand.blue : p.line)) }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
}

private struct Buttons: View {
    @Environment(\.dynamicTypeSize) private var type
    let b: J; let perform: (J?) -> Void
    var body: some View {
        // What cannot be undone stands apart, under the others.
        let items = b.a("items")
        let usual = items.filter { $0.s("style") != "danger" }, grave = items.filter { $0.s("style") == "danger" }
        let single = usual.count == 1 || type > .xLarge || usual.contains { ($0.s("label") ?? "").count > 16 }
        VStack(spacing: 10) {
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: single ? 1 : 2), spacing: 10) { ForEach(usual) { button($0) } }
            ForEach(grave) { button($0).padding(.top, usual.isEmpty ? 0 : 10) }
        }
    }
    private func button(_ item: J) -> some View { BrandButton(label: item.s("label") ?? "", icon: item.s("icon"), style: item.s("style") ?? "primary") { perform(item.o("action")) } }
}

private struct ChestCard: View {
    @Environment(\.accessibilityReduceMotion) private var still
    let b: J; let perform: (J?) -> Void
    @State private var tilt: Double = 0
    var body: some View {
        Button { perform(b.o("action")) } label: {
            HStack(spacing: 13) {
                Image(systemName: "gift.fill").font(.system(size: 26)).rotationEffect(.degrees(tilt)).frame(width: 52, height: 52).background(.white.opacity(0.18), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                VStack(alignment: .leading, spacing: 1) { Text(b.s("title") ?? "").font(.titleM); Text(b.s("text") ?? "").font(.small).multilineTextAlignment(.leading) }
                Spacer(minLength: 0)
                Image(systemName: "chevron.left").font(.system(size: 14, weight: .bold))
            }.foregroundStyle(.white).padding(16)
            .background { ZStack { LinearGradient(colors: [Brand.greenDeep, Brand.greenStrong], startPoint: .topLeading, endPoint: .bottomTrailing); Lattice(step: 56) } }
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        }.buttonStyle(Press()).task { await knock() }
    }
    /// A few knocks to be noticed, then it waits quietly.
    private func knock() async {
        if still { return }
        for _ in 0..<3 {
            for angle in [-9.0, 9, -6, 4, 0] { withAnimation(.easeInOut(duration: 0.13)) { tilt = angle }; try? await Task.sleep(nanoseconds: 140_000_000) }
            try? await Task.sleep(nanoseconds: 1_400_000_000)
            if Task.isCancelled { return }
        }
    }
}

/// The student's own circle: the same ring as the teacher's, their place at its front.
private struct Mates: View {
    @Environment(\.dynamicTypeSize) private var type
    let b: J
    private var round: [Seat]? {
        let all = b.a("items")
        guard (3...12).contains(all.count), type <= .xLarge else { return nil }
        let me = all.filter { $0.b("me") }, others = all.filter { !$0.b("me") }, half = others.count / 2
        let ring = Array(others.prefix(half)) + me + Array(others.dropFirst(half))
        return ring.enumerated().map { at, m in Seat(id: "\(at)", name: m.s("name") ?? "", letter: String((m.s("name") ?? "").prefix(1)), girl: m.b("girl"), place: .present, me: m.b("me"), star: m.s("star") != nil) }
    }
    private var line: String? { b.a("items").first { $0.b("me") }?.s("star").map { "نجمك هذا الأسبوع: \($0)" } }
    var body: some View { if let round { HalaqaCircle(seats: round, line: line, perform: { _ in }) } else { faces } }
    private var faces: some View { WhiteCard(padding: 14) { ScrollView(.horizontal, showsIndicators: false) { HStack(alignment: .top, spacing: 16) { ForEach(b.a("items")) { MateFace(m: $0) } } } } }
}
private struct MateFace: View {
    @Environment(\.palette) private var p
    let m: J
    var body: some View {
        VStack(spacing: 1) {
            Avatar(letter: String((m.s("name") ?? "").prefix(1)), girl: m.b("girl"), size: 50).padding(3)
                .overlay(alignment: .topTrailing) { if m.s("star") != nil { StarShape().fill(Brand.green).frame(width: 15, height: 15).padding(2).background(p.card, in: Circle()) } }
            Text(m.s("name") ?? "").font(.titleS).foregroundStyle(m.b("me") ? p.accent : p.head)
            if let star = m.s("star") { Text(star).font(.small).foregroundStyle(p.greenInk).lineLimit(1) }
        }.frame(minWidth: 72)
    }
}

private struct Trend: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let b: J
    @State private var drawn: CGFloat = 0
    private var points: [Double] { (b.raw["points"] as? [NSNumber])?.map(\.doubleValue) ?? [] }
    var body: some View {
        let values = points
        WhiteCard {
            HStack { Text(b.s("label") ?? "").font(.titleM).foregroundStyle(p.head); Spacer(); if let last = values.last { Text("آخرها \(ar(Int(last)))").font(.plex(14, .bold)).foregroundStyle(p.greenInk) } }
            TrendLine(points: values).trim(from: 0, to: drawn).stroke(p.green, style: StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round)).frame(height: 104).padding(.top, 12).environment(\.layoutDirection, .leftToRight)
        }.onAppear { if still { drawn = 1 } else { withAnimation(.easeOut(duration: 1)) { drawn = 1 } } }
    }
}
/// The marks from the oldest on the right to the newest on the left.
private struct TrendLine: Shape {
    let points: [Double]
    func path(in rect: CGRect) -> Path {
        guard points.count > 1, let least = points.min(), let most = points.max() else { return Path() }
        let low = max(0, least - 6), high = max(low + 1, most), box = rect.insetBy(dx: 6, dy: 6)
        let at = { (i: Int) -> CGPoint in CGPoint(x: box.maxX - CGFloat(i) * box.width / CGFloat(points.count - 1), y: box.maxY - CGFloat((points[i] - low) / (high - low)) * box.height) }
        var path = Path(); path.move(to: at(0))
        for i in 1..<points.count { let a = at(i - 1), c = at(i), middle = (a.x + c.x) / 2; path.addCurve(to: c, control1: CGPoint(x: middle, y: a.y), control2: CGPoint(x: middle, y: c.y)) }
        return path
    }
}

/// Where the application stands: a bar for each stage and the one it is in; the whole road opens at a touch.
private struct Stages: View {
    let b: J
    @State private var open = false
    var body: some View {
        let items = b.a("items")
        let now = items.firstIndex { $0.s("state") == "now" } ?? max(0, items.count - 1)
        Button { withAnimation(.spring(response: 0.4, dampingFraction: 0.85)) { open.toggle() } } label: {
            HeroCard {
                HStack { Text("المرحلة \(ar(now + 1)) من \(ar(items.count))").font(.titleS).foregroundStyle(Brand.green); Spacer(); Image(systemName: "chevron.down").foregroundStyle(.white).rotationEffect(.degrees(open ? 180 : 0)) }
                if items.indices.contains(now) { Text(items[now].s("label") ?? "").font(.headline2).foregroundStyle(.white); if let text = items[now].s("text") { Text(text).font(.body2).foregroundStyle(Brand.blue100).multilineTextAlignment(.leading) } }
                HStack(spacing: 5) { ForEach(items) { item in FillBar(share: item.s("state") == "done" ? 1 : item.s("state") == "now" ? 0.5 : 0, color: Brand.green, track: .white.opacity(0.2)) } }.padding(.top, 14)
                if open { VStack(alignment: .leading, spacing: 10) { ForEach(Array(items.enumerated()), id: \.offset) { index, item in StageLine(index: index, item: item) } }.padding(.top, 16) }
            }
        }.buttonStyle(Press())
    }
}
private struct StageLine: View {
    let index: Int; let item: J
    var body: some View {
        let done = item.s("state") == "done"
        HStack(spacing: 12) {
            ZStack { Circle().fill(done ? Brand.greenStrong : Color.white.opacity(0.16)); if done { Image(systemName: "checkmark").font(.system(size: 13, weight: .bold)) } else { Text(ar(index + 1)).font(.labelM) } }.frame(width: 28, height: 28)
            Text(item.s("label") ?? "").font(.titleS)
        }.foregroundStyle(.white)
    }
}

/// The two halves of a couplet, each on its own line.
func halves(_ line: String) -> String { line.components(separatedBy: "۞").map { $0.trimmingCharacters(in: .whitespaces) }.joined(separator: "\n") }
/// A matn line by line, in the face kept for it.
private struct TextLines: View {
    @Environment(\.palette) private var p
    let lines: [String]
    var body: some View {
        WhiteCard {
            ForEach(Array(lines.enumerated()), id: \.offset) { index, line in
                if index > 0 { Divider().overlay(p.line.opacity(0.6)) }
                Text(halves(line)).font(.custom("KFGQPCHAFSUthmanicScript-Regula", size: 22)).lineSpacing(6).foregroundStyle(p.head).multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.vertical, 8)
            }
        }
    }
}

struct EmptyBlock: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let b: J; let perform: (J?) -> Void
    var body: some View {
        VStack(spacing: 4) {
            Group { if let art = artOf(icon: b.s("icon"), girl: session.girl) { ArtGround(name: art, height: 150) } else { IconTile(icon: b.s("icon"), tone: "green", size: 84) } }.padding(.bottom, 14)
            Text(b.s("title") ?? "").font(.title2b).foregroundStyle(p.head)
            if let text = b.s("text") { Text(text).font(.body2).foregroundStyle(p.muted) }
            if let a = b.o("action") { BrandButton(label: a.s("label") ?? "") { perform(a.o("action")) }.frame(width: 220).padding(.top, 12) }
        }.multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.vertical, 40).padding(.horizontal, 24)
    }
}

/* ——— The line with the halaqa ——— */
struct ChatView: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let block: J; let read: J?; let run: () -> Void; let perform: (J?) -> Void
    @State private var text = ""
    var body: some View {
        let messages = block.a("messages")
        VStack(spacing: 0) {
            ScrollViewReader { reader in
                ScrollView { LazyVStack(spacing: 8) {
                    ForEach(messages) { m in
                        let mine = m.b("mine")
                        VStack(alignment: mine ? .leading : .trailing, spacing: 2) {
                            VStack(alignment: .leading, spacing: 2) { if !mine { Text(m.s("by") ?? "").font(.labelM).foregroundStyle(p.accent) }; Text(m.s("text") ?? "").font(.body2).foregroundStyle(mine ? .white : p.ink) }.padding(.horizontal, 13).padding(.vertical, 8).background(mine ? p.accent : p.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(mine ? p.accent : p.line))
                            HStack(spacing: 10) { Text(m.s("when") ?? "").font(.labelS).foregroundStyle(p.muted); if let report = m.o("report") { Button("إبلاغ") { perform(report) }.font(.labelS).foregroundStyle(p.muted) } }.padding(.horizontal, 6)
                        }.frame(maxWidth: .infinity, alignment: mine ? .leading : .trailing).id(m.s("id"))
                    }
                    if messages.isEmpty { EmptyBlock(b: J(["icon": "message", "title": "لا رسائل بعد", "text": "اكتب ما تحبّ أن يصل."]), perform: { _ in }) }
                }.padding(14) }
                .onChange(of: messages.count) { _, _ in withAnimation { reader.scrollTo(messages.last?.s("id")) } }
                .onAppear { reader.scrollTo(messages.last?.s("id")) }
                .task(id: unread) { await markRead() }
            }
            if let send = block.o("send") {
                HStack(spacing: 8) {
                    InputField(label: send.s("placeholder") ?? "", text: $text)
                    Button { submit(send) } label: { Image(systemName: "paperplane.fill").foregroundStyle(text.isEmpty ? p.muted : .white).frame(width: 50, height: 50).background(text.isEmpty ? p.tint : p.accent, in: Circle()) }.buttonStyle(Press()).disabled(text.isEmpty).accessibilityLabel("إرسال")
                }.padding(10)
            }
        }
    }
    private var unread: String { ((read?.raw["args"] as? [Any])?.first as? [String])?.joined(separator: "|") ?? "" }
    private func markRead() async {
        guard let read else { return }
        try? await Task.sleep(nanoseconds: 1_500_000_000)
        if Task.isCancelled { return }
        if (try? await session.command("readMessages", read.raw["args"] as? [Any] ?? [])) != nil { run() }
    }
    private func submit(_ send: J) {
        let body = text.trimmingCharacters(in: .whitespacesAndNewlines); text = ""
        if body.isEmpty { return }
        let args = substitute(send.raw["args"] ?? [Any](), ["text": body]) as? [Any] ?? []
        Task {
            do { try await session.command(send.s("name") ?? "", args); run() }
            catch { session.say(error.localizedDescription); if (error as? ApiError)?.code != "queued", text.isEmpty { text = body } }
        }
    }
}

/* ——— A recording ——— */
struct VideoScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let action: J
    @State private var player: AVPlayer?
    var body: some View {
        VStack { if let player { VideoPlayer(player: player).aspectRatio(16 / 9, contentMode: .fit) }; Spacer() }.background(p.paper).navigationTitle(action.s("title") ?? "").navigationBarTitleDisplayMode(.inline)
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
