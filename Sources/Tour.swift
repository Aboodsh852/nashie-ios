#if DEBUG
import SwiftUI

/// For the picture test only (Tests/ShotsTests.swift): the screens are drawn from the server's saved answers, one after
/// another, and nothing leaves the phone. It exists in debug builds alone.
enum Tour {
    static let folder: URL? = ProcessInfo.processInfo.environment["NASHIE_SCREENS"].map { URL(fileURLWithPath: $0) }
    static let role = ProcessInfo.processInfo.environment["NASHIE_ROLE"] ?? "student"
    static var on: Bool { folder != nil }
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

struct TourView: View {
    @EnvironmentObject private var session: Session
    @State private var at = 0
    var body: some View {
        let keys = Tour.keys
        let tabs = session.shell?.a("tabs") ?? []
        let key = keys.indices.contains(at) ? keys[at] : ""
        let isTab = tabs.contains { $0.s("id") == key }
        VStack(spacing: 0) {
            NavigationStack { ScreenView(route: route(key), isRoot: isTab) }.id(at)
            Dock(tabs: tabs, active: isTab ? key : (tabs.first?.s("id") ?? "")) { _ in }
        }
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
