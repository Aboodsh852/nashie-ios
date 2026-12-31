#if DEBUG
import SwiftUI

/// For the picture test only (Tests/ShotsTests.swift): the screens are drawn from the server's saved answers, one after
/// another, and nothing leaves the phone. It exists in debug builds alone.
enum Tour {
    static let folder: URL? = ProcessInfo.processInfo.environment["NASHIE_SCREENS"].map { URL(fileURLWithPath: $0) }
    static let role = ProcessInfo.processInfo.environment["NASHIE_ROLE"] ?? "student"
    /// The whole app, with its real network code, against the saved answers (UseTests).
    static let use = ProcessInfo.processInfo.environment["NASHIE_USE"] != nil
    static var on: Bool { folder != nil && !use }
    /// Opened at its door, or at the pages before the door as if for the first time.
    static let door = ProcessInfo.processInfo.environment["NASHIE_DOOR"] != nil
    static let welcome = ProcessInfo.processInfo.environment["NASHIE_WELCOME"] != nil
    /// The screens the app makes by itself, instead of the server's.
    static let more = ProcessInfo.processInfo.environment["NASHIE_MORE"] != nil
    /// The states of the homes that the saved answers do not hold (TourStates.swift).
    static let states = ProcessInfo.processInfo.environment["NASHIE_STATES"] != nil
    /// The inner screens in states the saved answers do not hold, or on a phone that stands otherwise.
    static let inner = ProcessInfo.processInfo.environment["NASHIE_INNER"] != nil
    /// Nothing is pictured: what the sky of every saved screen says is written, for the test to compare it with Android's.
    static let table = ProcessInfo.processInfo.environment["NASHIE_TABLE"] != nil
    nonisolated(unsafe) static var twist = inner ? TourInner.twist(TourInner.list(role).first ?? "") : ""
    /// The state pictured now.
    nonisolated(unsafe) static var state = states ? TourStates.plain(TourStates.list(role).first ?? "") : ""
    /// A page of the mushaf put beside the saved screens for the pictures.
    static func page(_ path: String) -> URL? {
        guard let folder, let name = path.split(separator: "/").last else { return nil }
        let file = folder.deletingLastPathComponent().appendingPathComponent("Mushaf").appendingPathComponent(String(name))
        return FileManager.default.fileExists(atPath: file.path) ? file : nil
    }
    private static func read(_ path: String) -> [String: Any]? {
        guard let folder, let data = try? Data(contentsOf: folder.appendingPathComponent(path)) else { return nil }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
    }
    static let index: [String: String] = (read("\(role)/index.json") as? [String: String]) ?? [:]
    static func answer(_ key: String) -> J? {
        guard let raw = index[key].flatMap({ read("\(role)/\($0)") }) else { return nil }
        if !twist.isEmpty { return twist == "fail" && !["home", "today", "overview"].contains(key) ? nil : J(TourInner.edit(twist, key, raw)) }
        if state.isEmpty { return J(raw) }
        // Before the first answer: the home has nothing yet, and nothing is kept.
        return state == "blank" || state == "fail" ? nil : J(TourStates.edit(state, key, raw))
    }
    /// The tabs first, in the dock's order, then every other screen.
    static var keys: [String] {
        if inner { return TourInner.list(role).map { "=" + $0 } }
        if more { return extras.map { "+" + $0 } }
        if states { return TourStates.list(role).map { "~" + $0 } }
        let tabs = answer("home")?.o("shell")?.a("tabs").compactMap { $0.s("id") } ?? []
        // «home|…» is the first tab again, under another name.
        return tabs + index.keys.filter { $0 != "home" && !$0.hasPrefix("home|") && !tabs.contains($0) }.sorted()
    }
    /// With large letters fewer of the challenge's questions are enough.
    private static let large = ProcessInfo.processInfo.environment["NASHIE_LARGE"] != nil
    private static var extras: [String] {
        switch role {
        case "student":
            let usual: [String] = ["walk", "wird", "wird-2", "wird-3", "listen", "listen-sheet", "index", "marks", "full", "find", "found", "voice", "remind", "harvest", "harvest-end", "widget"]
            return usual + (large ? ["game-fill", "game-next", "game-end2"] : ["game-order", "game-hint", "game-fill", "game-shown", "game-next", "game-end0", "game-end2"])
        case "student-girl": return ["wird", "listen", "found", "voice", "harvest-end", "game-order", "game-next", "game-end2"]
        case "parent": return ["remind", "harvest", "harvest-end", "widget"]
        case "teacher": return ["recite", "recite-matn", "remind", "widget", "draw", "draw-one", "draw-none", "draw-crowd", "timer-new", "timer", "timer-over"]
        default: return ["remind", "widget"]
        }
    }
    /// Recordings that were never made: their names alone are drawn.
    static var takes: [Take] {
        let page = role == "student-girl" ? (18_054, 18_061) : (46_001, 46_005)
        return [
            Take(file: URL(fileURLWithPath: "/a.m4a"), from: page.0, to: page.1, at: Date(), seconds: 74),
            Take(file: URL(fileURLWithPath: "/b.m4a"), from: page.0, to: page.1, at: Date(timeIntervalSinceNow: -86_400), seconds: 131),
            Take(file: URL(fileURLWithPath: "/c.m4a"), from: 1001, to: 1007, at: Date(timeIntervalSinceNow: -3 * 86_400), seconds: 38),
        ]
    }
}

/// The studio's server inside the app: it answers what the real one would, keeps what was sent, and can lose the network.
final class StudioServer: URLProtocol {
    static let lock = NSLock()
    nonisolated(unsafe) static var down = false
    nonisolated(unsafe) static var writes: [String] = []
    /// The attendance sent here, by the student's name in the lists; an empty word for a mark taken away.
    nonisolated(unsafe) static var came: [String: String] = [:]
    override class func canInit(with request: URLRequest) -> Bool { Tour.use }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    override func stopLoading() {}
    override func startLoading() {
        if Self.lock.withLock({ Self.down }) { client?.urlProtocol(self, didFailWithError: URLError(.notConnectedToInternet)); return }
        guard let url = request.url else { return }
        let sent = body()
        switch url.path {
        case "/api/auth/login":
            if sent["password"] as? String == "wrong" { answer(401, ["error": "الرقم أو كلمة المرور غير صحيحة."]) } else { answer(200, ["token": "studio-token", "me": ["id": "u1"]]) }
        case "/api/app/screen":
            let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
            if items.contains(where: { $0.name == "rev" }) { answer(204, [:]); return }
            var params: [String: String] = [:]
            for item in items where item.name != "id" { params[item.name] = item.value ?? "" }
            guard let saved = Tour.answer(Session.key(items.first { $0.name == "id" }?.value ?? "", params)) else { answer(404, ["error": "no saved screen"]); return }
            let marks = Self.lock.withLock { Self.came }
            // The student in use has a portion of today, from the page kept beside the tests.
            let whole: [String: Any] = Tour.role == "student" && items.contains(where: { $0.name == "id" && $0.value == "today" }) ? TourStates.edit("use", "today", saved.raw) : saved.raw
            answer(200, Self.attended(Self.heard(whole), marks) as? [String: Any] ?? [:])
        default:
            if request.httpMethod != "GET" { let said = "\(sent["name"] as? String ?? url.path)#\(((sent["args"] as? [Any])?.first as? [String: Any]).flatMap { $0["marks"] as? [Any] }?.count ?? 0)"; Self.lock.withLock { Self.writes.append(said); if sent["name"] as? String == "setAttendance", let args = sent["args"] as? [Any], args.count > 2, let who = args[0] as? String { Self.came[who] = args[2] as? String ?? "" } }; answer(200, ["ok": true]); return }
            if let file = Tour.page(url.path), let data = try? Data(contentsOf: file) { send(200, data) } else { answer(404, [:]) }
        }
    }
    /// The page kept beside the tests is the one recited from.
    private static func heard(_ value: Any) -> Any {
        if let list = value as? [Any] { return list.map(heard) }
        guard var map = value as? [String: Any] else { return value }
        if map["type"] as? String == "recite", var target = map["target"] as? [String: Any], (target["span"] as? [String: Any])?["kind"] as? String == "quran" {
            target["page"] = 502; target["lastPage"] = 502; target["label"] = "الأحقاف ١–٥"; target["span"] = ["kind": "quran", "from": 46001, "to": 46005] as [String: Any]
            map["target"] = target; return map
        }
        return map.mapValues(heard)
    }
    /// What was marked is in the next answer, and the choice that is on offers to take itself away, as on the real server.
    private static func attended(_ value: Any, _ marks: [String: String]) -> Any {
        if let list = value as? [Any] { return list.map { attended($0, marks) } }
        guard var map = value as? [String: Any] else { return value }
        guard let id = map["id"] as? String, let mark = marks[id], let parts = map["segments"] as? [[String: Any]] else { return map.mapValues { attended($0, marks) } }
        let kinds = ["حاضر": "present", "متأخّر": "late", "غائب": "absent"]
        map["segments"] = parts.map { (part: [String: Any]) -> [String: Any] in
            guard let kind = kinds[part["label"] as? String ?? ""], var action = part["action"] as? [String: Any], var args = action["args"] as? [Any], args.count > 2 else { return part }
            var out = part
            let own: Any = kind == mark ? NSNull() as Any : kind as Any
            args[2] = own
            action["args"] = args
            out["action"] = action; out["selected"] = kind == mark
            return out
        }
        return map
    }
    private func body() -> [String: Any] {
        var data = request.httpBody ?? Data()
        if data.isEmpty, let stream = request.httpBodyStream {
            stream.open(); defer { stream.close() }
            var part = [UInt8](repeating: 0, count: 4096)
            while stream.hasBytesAvailable { let n = stream.read(&part, maxLength: part.count); if n <= 0 { break }; data.append(contentsOf: part[0..<n]) }
        }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
    }
    private func answer(_ status: Int, _ map: [String: Any]) { send(status, (try? JSONSerialization.data(withJSONObject: map)) ?? Data()) }
    private func send(_ status: Int, _ data: Data) {
        guard let url = request.url, let response = HTTPURLResponse(url: url, statusCode: status, httpVersion: "HTTP/1.1", headerFields: ["Content-Type": "application/json"]) else { return }
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        if status != 204 { client?.urlProtocol(self, didLoad: data) }
        client?.urlProtocolDidFinishLoading(self)
    }
}
/// What the test reads and turns: what reached the server, and the network itself.
struct StudioKnobs: View {
    @State private var said = ""; @State private var down = false
    var body: some View {
        HStack(spacing: 0) {
            Color.white.opacity(0.01).frame(width: 12, height: 12).accessibilityElement().accessibilityIdentifier("writes").accessibilityLabel(said.isEmpty ? "none" : said)
            Button { down.toggle(); StudioServer.lock.withLock { StudioServer.down = down }; if !down { Session.shared.online = true } } label: { Color.white.opacity(0.01).frame(width: 30, height: 30) }.accessibilityIdentifier("net").accessibilityLabel(down ? "down" : "up")
        }
        .task { while !Task.isCancelled { said = StudioServer.lock.withLock { StudioServer.writes.joined(separator: " ") }; try? await Task.sleep(nanoseconds: 300_000_000) } }
    }
}

struct TourView: View {
    @EnvironmentObject private var session: Session
    @State private var at = 0
    var body: some View {
        let keys = Tour.keys
        let tabs = session.shell?.a("tabs") ?? []
        let key = keys.indices.contains(at) ? keys[at] : ""
        // «today|halaqa=…» is the first tab too, with another halaqa chosen.
        let id = key.split(separator: "|").first.map(String.init) ?? ""
        let isTab = tabs.contains { $0.s("id") == id }
        Group {
            if key.hasPrefix("+") { TourExtra(name: String(key.dropFirst())).id(at) }
            else if key.hasPrefix("=") { TourInnerStand(name: String(key.dropFirst()), tabs: tabs).id(at) }
            else if key.hasPrefix("~") { TourStand(state: String(key.dropFirst()), tabs: tabs).id(at) }
            else { DockFrame(tabs: tabs, active: isTab ? id : (tabs.first?.s("id") ?? ""), hidden: false, pick: { _ in }) { NavigationStack { ScreenView(route: Self.route(key), isRoot: isTab) }.id(at) } }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .overlay(alignment: .bottomLeading) {
            Button { forward() } label: { Color.white.opacity(0.01).frame(width: 30, height: 30) }.accessibilityIdentifier("next").accessibilityLabel(Text(verbatim: "\(at + 1)/\(keys.count)")).accessibilityValue(key.hasPrefix("=") ? TourInner.said(String(key.dropFirst())) : key.trimmingCharacters(in: CharacterSet(charactersIn: "+~")))
        }
        .onAppear {
            if session.shell == nil { session.shell = Tour.answer("home")?.o("shell") }
            week()
        }
    }
    /// Two days on which he read, in the week of the saved answers, and nothing of what an earlier picture left.
    private func week() {
        guard Tour.role.hasPrefix("student") else { return }
        ReadDays.shared.clear(); ReadDays.shared.add(20_261_224); ReadDays.shared.add(20_261_226)
    }
    private func forward() {
        let keys = Tour.keys
        week()
        if Tour.inner && keys.indices.contains(at + 1) {
            Tour.twist = TourInner.twist(String(keys[at + 1].dropFirst()))
            session.online = !keys[at + 1].hasSuffix("@offline")
        }
        if Tour.states && keys.indices.contains(at + 1) {
            Tour.state = TourStates.plain(String(keys[at + 1].dropFirst()))
            if let shell = Tour.answer("home")?.o("shell") { session.shell = shell }
        }
        at += 1
    }
    fileprivate static func route(_ key: String) -> Route {
        let parts = key.split(separator: "|").map(String.init)
        var params: [String: String] = [:]
        for part in parts.dropFirst() { let pair = part.split(separator: "=", maxSplits: 1).map(String.init); if pair.count == 2 { params[pair[0]] = pair[1] } }
        return Route(id: parts.first ?? "", params: params)
    }
}

/// A state of a home, on a phone that stands so: large letters, a small phone, a wide screen drawn small.
private struct TourStand: View {
    @Environment(\.dynamicTypeSize) private var letters
    let state: String; let tabs: [J]
    private var how: String { state.split(separator: "@").dropFirst().first.map(String.init) ?? "" }
    private var home: String { tabs.first?.s("id") ?? "" }
    var body: some View {
        let size: DynamicTypeSize = how == "big" ? .xxxLarge : how == "huge" ? .accessibility3 : letters
        Group {
            if how == "small" { page.frame(width: 360, height: 640).border(Color.gray.opacity(0.4)) }
            else if how == "wide" { GeometryReader { geo in page.frame(width: 900, height: 1200).scaleEffect(geo.size.width / 900, anchor: .topLeading) }.environment(\.layoutDirection, .leftToRight) }
            else { page }
        }.dynamicTypeSize(size)
    }
    private var page: some View {
        DockFrame(tabs: tabs, active: home, hidden: false, pick: { _ in }) { NavigationStack { ScreenView(route: Route(id: home), isRoot: true) } }.environment(\.layoutDirection, .rightToLeft)
    }
}

/// An inner screen in a state of its own: «which~state@how».
private struct TourInnerStand: View {
    @Environment(\.dynamicTypeSize) private var letters
    let name: String; let tabs: [J]
    private var key: String { String(name.split(separator: "@")[0].split(separator: "~")[0]) }
    private var how: String { name.split(separator: "@").dropFirst().first.map(String.init) ?? "" }
    private var id: String { String(key.split(separator: "|")[0]) }
    private var root: Bool { tabs.contains { $0.s("id") == id } }
    var body: some View {
        let size: DynamicTypeSize = how == "big" ? .xxxLarge : how == "huge" ? .accessibility3 : letters
        Group {
            if how == "small" { page.frame(width: 360, height: 640).border(Color.gray.opacity(0.4)) }
            else if how == "wide" { GeometryReader { geo in page.frame(width: 1024, height: 1366).scaleEffect(geo.size.width / 1024, anchor: .topLeading) }.environment(\.layoutDirection, .leftToRight) }
            else { page }
        }.dynamicTypeSize(size)
        .onAppear { UserDefaults.standard.removeObject(forKey: "grove-seen") }
    }
    private var page: some View {
        DockFrame(tabs: tabs, active: root ? id : tabs.first?.s("id") ?? "", hidden: false, pick: { _ in }) { NavigationStack { ScreenView(route: TourView.route(key), isRoot: root) } }.environment(\.layoutDirection, .rightToLeft)
    }
}
/// What the sky of every saved screen says, role by role: the test reads it, prints it, and compares it with Tests/low.txt.
struct TourTable: View {
    static let roles: [String] = ["student", "student-girl", "parent", "teacher", "supervisor", "admin"]
    var body: some View { VStack { ForEach(Self.roles, id: \.self) { role in Text(role).accessibilityLabel(Tour.lines(role)).accessibilityIdentifier("table-" + role) }; Text("garden").accessibilityLabel(garden).accessibilityIdentifier("table-garden") } }
    /// The gardens the test asks for by their own headings: «# 30 0.0 - day 390 540».
    private var garden: String {
        let asked: [String] = (ProcessInfo.processInfo.environment["NASHIE_GARDENS"] ?? "").components(separatedBy: ";")
        return asked.map { head -> String in
            let words: [String] = head.split(separator: " ").map(String.init)
            guard words.count == 7, let juz = Int(words[1]), let part = Double(words[2]), let wide = Double(words[5]), let high = Double(words[6]) else { return "" }
            let decor: [String] = words[3] == "-" ? [] : words[3].split(separator: ",").map(String.init)
            let spec = GroveSpec(juz: juz, part: part, decor: decor, dark: words[4] == "night", name: "", wide: CGFloat(wide), crest: CGFloat(high) - 10, down: 0, words: 0, scale: 1)
            return ([head] + GrovePainter.told(spec)).joined(separator: "\n")
        }.joined(separator: "\n")
    }
}
extension Tour {
    fileprivate static func lines(_ role: String) -> String {
        guard let index = saved("\(role)/index.json") as? [String: String], let first = index["home"], let home = saved("\(role)/\(first)") else { return "none" }
        let shell: J? = J(home).o("shell")
        return index.keys.sorted().map { key -> String in
            let id: String = String(key.split(separator: "|")[0])
            guard !["home", "today", "overview"].contains(id) else { return "\(role) \(key) => home" }
            guard let screen = saved("\(role)/\(index[key] ?? "")").flatMap({ J($0).o("screen") }) else { return "\(role) \(key) => none" }
            // The harvest's row of the garden is the page's own there.
            let blocks: [J] = id == "garden" ? screen.a("blocks") : dressing(id, screen)
            return "\(role) \(key) => " + LowWalk.of(id, screen, shell, blocks: blocks).told
        }.joined(separator: "\n")
    }
    private static func saved(_ path: String) -> [String: Any]? {
        guard let folder, let data = try? Data(contentsOf: folder.appendingPathComponent(path)) else { return nil }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
    }
}

/// One of the screens the app makes by itself, as it stands when it is used.
private struct TourExtra: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let name: String
    private var girl: Bool { Tour.role == "student-girl" }
    private var ctx: J { Tour.answer("mushaf")?.o("screen")?.o("mushaf") ?? J([:]) }
    private var harvest: Harvest? { harvestOf(Tour.answer(Tour.role == "parent" ? "file" : "garden")?.o("screen")) }
    var body: some View { inside.onAppear(perform: prepare) }
    private func prepare() {
        for page in [585, 1, girl ? 300 : 502] where !Marks.shared.list.contains(where: { $0.page == page }) { Marks.shared.touch(page) }
        if name == "remind" { Task { _ = await Remind.shared.turn(true) } }
    }
    @ViewBuilder private var inside: some View {
        switch name {
        case "walk": NavigationStack { GardenWalk(garden: Tour.answer("garden")?.o("screen")?.a("blocks").first { $0.type == "garden" } ?? J([:])) }
        case "wird": NavigationStack { WirdScreen(action: wird(0)) }
        case "wird-2": NavigationStack { WirdScreen(action: wird(1)) }
        case "wird-3": NavigationStack { WirdScreen(action: wird(2)) }
        case "recite": NavigationStack { ReciteScreen(target: J(["studentName": "سالم", "label": "الأحقاف ١–٥", "span": ["kind": "quran", "from": 46_001, "to": 46_005] as [String: Any], "page": 502, "lastPage": 502])) }
        case "recite-matn": NavigationStack { ReciteScreen(target: matn) }
        case "listen": MushafTab(ctx: ctx, opening: "listen", perform: { _ in }) {}
        case "listen-sheet": ListenSheet(player: AyahPlayer(), reciters: ctx.a("reciters"), reciter: 6, hasPortion: girl, choose: { _ in }, rounds: .constant(3), again: .constant(true))
        case "index": MushafIndex { _, _ in }
        case "marks": MushafIndex(part: 2) { _, _ in }
        case "full": FullMushaf(page: 502, spot: 46_004) { _ in }
        case "find": NavigationStack { FindScreen() }
        case "found": FindView(text: girl ? "صرفنا في هذا القرآن" : "وبدا لهم سيئات") { _, _ in }.background(p.sheet)
        case "voice": NavigationStack { VoiceScreen(action: J([:])) }
        case "remind": NavigationStack { RemindScreen() }
        case "harvest": if let harvest { HarvestBook(harvest: harvest) } else { Text("no harvest") }
        case "harvest-end": if let harvest { HarvestBook(harvest: harvest, at: harvest.pages.count) } else { Text("no harvest") }
        case "widget": faces
        case "draw": DrawScreen(sitters: sitters(9), subs: subs, halaqa: "tour") { _ in }
        case "draw-one": DrawScreen(sitters: Array(sitters(9).prefix(3)), subs: subs, halaqa: "tour") { _ in }
        case "draw-none": DrawScreen(sitters: Array(sitters(9).prefix(2)), subs: subs, halaqa: "tour") { _ in }
        case "draw-crowd": DrawScreen(sitters: sitters(16), subs: subs, halaqa: "tour") { _ in }
        case "timer-new": TimerScreen(of: "سالم").onAppear { TurnClock.shared.clear() }
        case "timer": TimerScreen(of: "سالم").onAppear { TurnClock.shared.rehearse(160) }
        case "timer-over": TimerScreen(of: "سالم").onAppear { TurnClock.shared.rehearse(0, over: true) }
        default: if name.hasPrefix("game-") { Challenge(start: Challenge.Start(passages: [passage]), rehearsal: String(name.dropFirst(5))) }
        }
    }
    private func wird(_ step: Int) -> J { J(["from": passage.from, "to": passage.to, "page": pageOf(passage.from), "lastPage": pageOf(passage.from), "step": step, "label": passage.title, "reciter": 6, "girl": girl]) }
    private var matn: J {
        let words: [String] = ["يَقُولُ", "رَاجِي", "رَحْمَةِ", "الغَفُورِ", "دَوْماً", "سُلَيْمَانُ", "هُوَ", "الجَمْزُورِي"]
        let line: [String: Any] = ["words": words.enumerated().map { ["key": "1:\($0)", "text": $1] }]
        return J(["studentName": "لينا", "label": "تحفة الأطفال ١", "span": ["kind": "matn"] as [String: Any], "matn": [line]])
    }
    /// The page of «الفتح» where the public build has brought it; otherwise one that is always there.
    private var passage: Passed {
        if girl { return Passed(kind: "حفظ", title: "الكهف ٥٤–٦١", from: 18_054, to: 18_061) }
        if Tour.page("/511.json") != nil { return Passed(kind: "حفظ", title: "الفتح ١–٥", from: 48_001, to: 48_005) }
        return Passed(kind: "حفظ", title: "الأحقاف ١–٥", from: 46_001, to: 46_005)
    }
    private var subs: [String: String] {
        var out: [String: String] = [:]
        for raw in TourStates.crowd(20) { if let id = raw["id"] as? String { out[id] = raw["sub"] as? String ?? "" } }
        return out
    }
    /// «بشر» and «سالم» have been heard; «كريم» and others have not.
    private func sitters(_ n: Int) -> [Sitter] { sittersOf(TourStates.crowd(n).map { J($0) }) }
    private var faces: some View {
        let card = Tour.answer("home").flatMap { glanceCard($0, day: dayStamp()) }
        return VStack(spacing: 16) {
            HStack(spacing: 16) { face(card, dayStamp(), false); face(nil, dayStamp(), false) }
            face(card, dayStamp(), true)
            face(card, dayStamp() + 1, true)
        }.frame(maxWidth: .infinity, maxHeight: .infinity).background(p.paper)
    }
    private func face(_ card: GlanceCard?, _ day: Int, _ wide: Bool) -> some View {
        GlanceFace(card: card, today: day, wide: wide, night: p.dark).padding(16).frame(width: wide ? 344 : 164, height: 164).background(p.dark ? Brand.nightSurface : Color.white, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
    }
}
#endif
