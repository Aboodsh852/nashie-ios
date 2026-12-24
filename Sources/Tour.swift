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
    static func answer(_ key: String) -> J? { index[key].flatMap { read("\(role)/\($0)") }.map(J.init) }
    /// The tabs first, in the dock's order, then every other screen.
    static var keys: [String] {
        let tabs = answer("home")?.o("shell")?.a("tabs").compactMap { $0.s("id") } ?? []
        return tabs + index.keys.filter { $0 != "home" && !tabs.contains($0) }.sorted()
    }
}

/// The studio's server inside the app: it answers what the real one would, keeps what was sent, and can lose the network.
final class StudioServer: URLProtocol {
    static let lock = NSLock()
    nonisolated(unsafe) static var down = false
    nonisolated(unsafe) static var writes: [String] = []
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
            answer(200, Self.heard(saved.raw) as? [String: Any] ?? [:])
        default:
            if request.httpMethod != "GET" { let said = "\(sent["name"] as? String ?? url.path)#\(((sent["args"] as? [Any])?.first as? [String: Any]).flatMap { $0["marks"] as? [Any] }?.count ?? 0)"; Self.lock.withLock { Self.writes.append(said) }; answer(200, ["ok": true]); return }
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
        let isTab = tabs.contains { $0.s("id") == key }
        NavigationStack { ScreenView(route: route(key), isRoot: isTab) }.id(at)
            .safeAreaInset(edge: .bottom, spacing: 0) { Dock(tabs: tabs, active: isTab ? key : (tabs.first?.s("id") ?? "")) { _ in } }
        .overlay(alignment: .bottomLeading) {
            Button { at += 1 } label: { Color.white.opacity(0.01).frame(width: 30, height: 30) }.accessibilityIdentifier("next").accessibilityLabel("\(at + 1)/\(keys.count)")
        }
        .onAppear { if session.shell == nil { session.shell = Tour.answer("home")?.o("shell") } }
    }
    private func route(_ key: String) -> Route {
        let parts = key.split(separator: "|").map(String.init)
        var params: [String: String] = [:]
        for part in parts.dropFirst() { let pair = part.split(separator: "=", maxSplits: 1).map(String.init); if pair.count == 2 { params[pair[0]] = pair[1] } }
        return Route(id: parts.first ?? "", params: params)
    }
}
#endif
