import Foundation
import Network
import Security
import SwiftUI

struct ApiError: LocalizedError { let status: Int; let code: String?; let message: String; var errorDescription: String? { message } }

/// The tree the server sends: read as it comes, drawn by each view.
struct J: Identifiable {
    let raw: [String: Any]
    let id: String
    init(_ raw: [String: Any]) { self.raw = raw; id = UUID().uuidString }
    private init(_ raw: [String: Any], id: String) { self.raw = raw; self.id = id }
    func s(_ key: String) -> String? { if let v = raw[key] as? String { return v }; if let v = raw[key] as? NSNumber { return v.stringValue }; return nil }
    func i(_ key: String) -> Int? { (raw[key] as? NSNumber)?.intValue }
    func d(_ key: String) -> Double? { (raw[key] as? NSNumber)?.doubleValue }
    func b(_ key: String) -> Bool { (raw[key] as? NSNumber)?.boolValue ?? false }
    func o(_ key: String) -> J? { (raw[key] as? [String: Any]).map(J.init) }
    func a(_ key: String) -> [J] { J.list(raw[key]) }
    /// The parts of a list keep the same name from one answer to the next. A new name each time would build every tab and
    /// screen again with each refresh: what was open would close, and a field would lose what is being typed in it.
    private static func list(_ value: Any?) -> [J] {
        var taken = Set<String>()
        return (value as? [[String: Any]] ?? []).enumerated().map { at, raw in
            let own = raw["id"] as? String ?? raw["key"] as? String ?? raw["value"] as? String ?? "#\(at)"
            let name = taken.insert(own).inserted ? own : "\(own)#\(at)"
            taken.insert(name)
            return J(raw, id: name)
        }
    }
    func strings(_ key: String) -> [String] { raw[key] as? [String] ?? [] }
    var type: String { s("type") ?? "" }
}

enum Keychain {
    private static let service = "org.alerteqaa.nashie"
    #if DEBUG
    /// The simulator's unsigned build has no keychain; the test in use keeps its own, and starts empty.
    nonisolated(unsafe) private static var studio: [String: String] = [:]
    #endif
    static func read(_ key: String) -> String? {
        #if DEBUG
        if Tour.use { return studio[key] }
        #endif
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: key, kSecReturnData as String: true]
        var out: AnyObject?
        guard SecItemCopyMatching(query as CFDictionary, &out) == errSecSuccess, let data = out as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }
    static func write(_ key: String, _ value: String?) {
        #if DEBUG
        if Tour.use { studio[key] = value; return }
        #endif
        let query: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: key]
        SecItemDelete(query as CFDictionary)
        guard let value else { return }
        var add = query
        add[kSecValueData as String] = Data(value.utf8)
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(add as CFDictionary, nil)
    }
}

@MainActor final class Session: ObservableObject {
    static let shared = Session()
    @Published var signedIn = Keychain.read("token") != nil
    @Published var online = true
    @Published var shell: J?
    @Published var toast: String?
    /// While the wird or a recitation is open the dock steps aside.
    @Published var alone = false
    /// Counts the moments of joy: something was finished.
    @Published var cheers = 0
    /// The child or the halaqa chosen on one tab is the one the others open on.
    @Published var chosen: [String: String] = [:]
    /// What the toast lets one take back, for as long as it stands.
    @Published var undo: (() -> Void)?
    /// Counts the notices touched outside the app: each opens the first tab.
    @Published var homeward = 0
    static let sharedParams: [String: Set<String>] = ["student": ["home", "file", "notebook"], "halaqa": ["today", "halaqa"]]

    /// The server: NASHIE_BASE in project.yml, or this computer's own while developing.
    let base: String = {
        #if DEBUG
        return "http://localhost:3031"
        #else
        return Bundle.main.object(forInfoDictionaryKey: "NashieBase") as? String ?? "https://nashie.example"
        #endif
    }()

    var token: String? { Keychain.read("token") }
    private var cacheDir: URL { let url = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("screens"); try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true); return url }

    private var saying = 0
    func say(_ message: String, seconds: Double = 2.6, undo back: (() -> Void)? = nil) {
        if message.isEmpty { return }
        saying += 1; let mine = saying
        // Whoever hears the screen needs longer to reach the way back.
        let stay: Double = back != nil && UIAccessibility.isVoiceOverRunning ? max(15, seconds) : seconds
        toast = message; undo = back
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        UIAccessibility.post(notification: .announcement, argument: message)
        Task { try? await Task.sleep(nanoseconds: UInt64(stay * 1_000_000_000)); if saying == mine { hushToast() } }
    }
    func hushToast() { toast = nil; undo = nil }

    private func request(_ path: String, method: String = "GET", body: Any? = nil) -> URLRequest {
        var req = URLRequest(url: URL(string: path.hasPrefix("http") ? path : base + path)!)
        req.httpMethod = method
        req.setValue("app", forHTTPHeaderField: "X-Nashie-Client")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        if let token { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        if let body { req.setValue("application/json", forHTTPHeaderField: "Content-Type"); req.httpBody = try? JSONSerialization.data(withJSONObject: body) }
        return req
    }

    private func call(_ req: URLRequest) async throws -> (Int, Data) {
        do {
            let (data, response) = try await URLSession.shared.data(for: req)
            online = true
            return ((response as? HTTPURLResponse)?.statusCode ?? 0, data)
        } catch {
            // A screen left before its answer came says nothing about the network.
            if (error as? URLError)?.code != .cancelled { online = false }
            throw ApiError(status: 0, code: "offline", message: "لا يوجد اتصال؛ تأكّد من الشبكة ثم حاول.")
        }
    }

    private func parse(_ status: Int, _ data: Data) throws -> [String: Any] {
        let body = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        if (200...299).contains(status) { return body ?? [:] }
        if status == 401 { expire() }
        throw ApiError(status: status, code: body?["code"] as? String, message: body?["error"] as? String ?? "تعذّر إتمام الطلب الآن؛ حاول بعد قليل.")
    }

    private func expire() {
        Keychain.write("token", nil); Keychain.write("account", nil); Keychain.write("outbox", nil)
        try? FileManager.default.removeItem(at: cacheDir)
        // What could still be taken back belonged to that account, and the next one finds the dock in its place.
        shell = nil; chosen = [:]; signedIn = false; alone = false
        hushToast()
        Keeper.forget()
    }

    func login(number: String, password: String) async throws {
        let (status, data) = try await call(request("/api/auth/login", method: "POST", body: ["identifier": number, "password": password]))
        if status == 401 { let body = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]; throw ApiError(status: 401, code: nil, message: body?["error"] as? String ?? "الرقم أو كلمة المرور غير صحيحة.") }
        let body = try parse(status, data)
        // Whoever comes in finds nothing of who was here before: an answer on its way when they signed out may have been kept after the phone was cleared.
        expire()
        Keychain.write("token", body["token"] as? String)
        Keychain.write("account", (body["me"] as? [String: Any])?["id"] as? String)
        signedIn = true
    }

    func signOut() async { _ = try? await call(request("/api/auth/logout", method: "POST", body: [String: String]())); expire() }

    nonisolated static func key(_ id: String, _ params: [String: String]) -> String { id + params.sorted { $0.key < $1.key }.map { "|\($0.key)=\($0.value)" }.joined() }
    private func cacheURL(_ key: String) -> URL { cacheDir.appendingPathComponent(String(UInt(bitPattern: key.hashValueStable)) + ".json") }
    func restoreShell() { if shell == nil { shell = cached("shell")?.o("shell") } }
    func cached(_ key: String) -> J? {
        #if DEBUG
        if Tour.on { return Tour.answer(key) }
        #endif
        guard let data = try? Data(contentsOf: cacheURL(key)), let raw = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return nil }; return J(raw) }

    /// `aside`: asked for beside the screen in front, for one of its parts; it is not taken for something its owner has seen.
    func screen(_ id: String, params: [String: String], rev: Int? = nil, aside: Bool = false) async throws -> J? {
        #if DEBUG
        if Tour.on && (Tour.state == "fail" || Tour.twist == "fail") { throw ApiError(status: 0, code: "offline", message: "لا يوجد اتصال؛ تأكّد من الشبكة ثم حاول.") }
        if Tour.on { return rev == nil ? Tour.answer(Self.key(id, params)) : nil }
        #endif
        var parts = URLComponents(string: base + "/api/app/screen")!
        var items = [URLQueryItem(name: "id", value: id)] + params.map { URLQueryItem(name: $0.key, value: $0.value) }
        if let rev { items.append(URLQueryItem(name: "rev", value: String(rev))) }
        parts.queryItems = items
        let asked = token
        let (status, data) = try await call(request(parts.url!.absoluteString))
        guard asked == token else { throw ApiError(status: 0, code: "left", message: "") }
        if status == 204 { return nil }
        let body = try parse(status, data)
        try? data.write(to: cacheURL(Self.key(id, params)))
        let result = J(body)
        // The account's own answer names fewer tabs and does not say who is a girl: it never takes the place of a shell that does.
        if let shell = result.o("shell"), id != "account" || self.shell == nil { self.shell = shell; try? data.write(to: cacheURL("shell")) }
        if !aside { Keeper.saw(id, result) }
        return result
    }

    /// One change, as the site sends it; the same id on every retry, so that it is applied once.
    @discardableResult func command(_ name: String, _ args: [Any]) async throws -> Any? {
        #if DEBUG
        if Tour.on { return nil }
        #endif
        let payload: [String: Any] = ["name": name, "args": args, "ids": [String](), "requestId": "ios-" + UUID().uuidString]
        // What was done before it goes before it: an older mark that waited here, sent after this one, would undo it.
        if !readOutbox().isEmpty {
            await settled()
            let left: [[String: Any]] = readOutbox()
            if !left.isEmpty && (!online || left.contains { Self.sameThing($0, name, args) }) { enqueue(payload); throw ApiError(status: 0, code: "queued", message: "سيُرسل حين يعود الاتصال.") }
        }
        do { return try await send(payload) }
        catch let error as ApiError where error.status == 0 || error.status >= 500 || error.code == "later" { enqueue(payload); throw ApiError(status: 0, code: "queued", message: "سيُرسل حين يعود الاتصال.") }
    }

    private func send(_ payload: [String: Any]) async throws -> Any? {
        var wait: UInt64 = 400_000_000
        for attempt in 0..<3 {
            var req = request("/api/command", method: "POST", body: payload)
            req.setValue(Keychain.read("account") ?? "", forHTTPHeaderField: "X-Nashie-Account")
            let (status, data) = try await call(req)
            let code = ((try? JSONSerialization.jsonObject(with: data)) as? [String: Any])?["code"] as? String
            if status < 500 && status != 429 && !(status == 409 && code == "conflict") { return try parse(status, data)["result"] }
            if attempt < 2 { try? await Task.sleep(nanoseconds: wait); wait *= 3 } else { throw ApiError(status: status, code: "later", message: "تعذّر الحفظ الآن؛ سنعيد المحاولة.") }
        }
        return nil
    }

    /// The same deed on the same one: its name, and the first thing it is done to.
    private static func sameThing(_ one: [String: Any], _ name: String, _ args: [Any]) -> Bool {
        guard one["name"] as? String == name else { return false }
        let first: [Any] = Array((one["args"] as? [Any] ?? []).prefix(1))
        return (first as NSArray).isEqual(to: Array(args.prefix(1)))
    }
    /// The very same waits on this phone already to be sent, and nothing was done to the same one since: once is enough.
    func waits(_ name: String, _ args: [Any]) -> Bool {
        guard let last = readOutbox().last(where: { Self.sameThing($0, name, args) }) else { return false }
        return ((last["args"] as? [Any] ?? []) as NSArray).isEqual(to: args)
    }
    /// What was said on a line and waits here for the network.
    func waitingWords(_ name: String, student: String?, from: String?) -> [String] {
        readOutbox().compactMap { one -> String? in
            guard one["name"] as? String == name, let said = (one["args"] as? [Any])?.first as? [String: Any], said["studentId"] as? String == student, said["from"] as? String == from else { return nil }
            return said["text"] as? String
        }
    }

    private func readOutbox() -> [[String: Any]] { guard let text = Keychain.read("outbox"), let data = text.data(using: .utf8) else { return [] }; return ((try? JSONSerialization.jsonObject(with: data)) as? [[String: Any]]) ?? [] }
    private func writeOutbox(_ list: [[String: Any]]) { Keychain.write("outbox", list.isEmpty ? nil : (try? JSONSerialization.data(withJSONObject: list)).flatMap { String(data: $0, encoding: .utf8) }) }
    private func enqueue(_ payload: [String: Any]) { writeOutbox(readOutbox() + [payload]) }

    private var emptying = false
    /// What was done offline goes out in order; a refused change is dropped, as on the site.
    func flushOutbox() async {
        if emptying { return }
        emptying = true
        defer { emptying = false }
        while let first = readOutbox().first {
            do { _ = try await send(first) } catch let error as ApiError where error.status == 0 || error.status >= 500 || error.code == "later" { return } catch {}
            // Read again: something else may have been kept while this one was on its way.
            let gone = first["requestId"] as? String
            writeOutbox(readOutbox().filter { $0["requestId"] as? String != gone })
        }
    }

    /// Once nothing of what was kept is on its way any more: a screen asked for before that does not know of it.
    func settled() async {
        await flushOutbox()
        while emptying && !Task.isCancelled { try? await Task.sleep(nanoseconds: 120_000_000) }
    }

    @discardableResult func rest(_ method: String, _ path: String, body: [String: Any]) async throws -> [String: Any] {
        #if DEBUG
        if Tour.on { return [:] }
        #endif
        let (status, data) = try await call(request(path, method: method, body: body))
        return try parse(status, data)
    }
    /// The application form for a family with no account yet; nil when this server does not offer it to apps.
    func joinForm() async throws -> J? {
        let (status, data) = try await call(request("/api/app/join"))
        return status == 200 ? J((try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]).o("action") : nil
    }
    private let network = NWPathMonitor()
    /// The network came back by itself: what waited is sent, and the open screen asks again.
    func watchNetwork() {
        network.pathUpdateHandler = { [weak self] path in
            guard path.status == .satisfied else { return }
            Task { @MainActor [weak self] in guard let self else { return }; if !self.online { self.online = true } }
        }
        network.start(queue: DispatchQueue(label: "network"))
    }
}

/// One deed is one command: the same is not sent again while the first is on its way, nor before its answer can be on the
/// screen; a request moved on twice would skip a stage.
@MainActor enum Flight {
    static var deeds = Set<String>()
    /// A command that carries the whole of what it changes a part of is on its way: all the settings, or all of a list.
    static var whole = false
    static func isWhole(_ action: J?) -> Bool {
        guard let action, action.s("name")?.hasPrefix("set") == true, let first = (action.raw["args"] as? [Any])?.first else { return false }
        return first is [String: Any] || first is [Any]
    }
    static func name(_ action: J) -> String {
        let what: [String: Any] = ["name": action.s("name") ?? "", "method": action.s("method") ?? "", "path": action.s("path") ?? "", "args": action.raw["args"] ?? [Any](), "body": action.raw["body"] ?? [String: Any]()]
        guard let data = try? JSONSerialization.data(withJSONObject: what, options: .sortedKeys) else { return UUID().uuidString }
        return String(data: data, encoding: .utf8) ?? ""
    }
}

extension String { var hashValueStable: Int { var h = 5381; for b in utf8 { h = (h &* 33) &+ Int(b) }; return h } }
