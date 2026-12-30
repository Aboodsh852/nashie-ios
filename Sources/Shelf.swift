import AVFoundation
import Network
import SwiftUI

// Today's portion kept on the phone by itself, so that it is heard with no network. Only its own verses are fetched out of
// the surah's file, only when the network costs nothing; and what was not heard for three weeks makes room.

/// A surah as a reciter reads it: where its sound is, and when each verse and each word is said, in milliseconds.
func surahSound(_ reciter: Int, _ surah: Int) async throws -> (URL, [Int: Timing]) {
    guard let address = URL(string: "https://api.qurancdn.com/api/qdc/audio/reciters/\(reciter)/audio_files?chapter=\(surah)&segments=true") else { throw URLError(.badURL) }
    let (data, _) = try await URLSession.shared.data(from: address)
    guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any], let file = (root["audio_files"] as? [[String: Any]])?.first, let url = URL(string: file["audio_url"] as? String ?? "") else { throw URLError(.badServerResponse) }
    var verses: [Int: Timing] = [:]
    for t in file["verse_timings"] as? [[String: Any]] ?? [] {
        guard let key = t["verse_key"] as? String, let ayah = Int(key.split(separator: ":").last ?? "") else { continue }
        let segments = (t["segments"] as? [[NSNumber]] ?? []).filter { $0.count >= 3 }.map { ($0[0].intValue, $0[1].doubleValue, $0[2].doubleValue) }
        verses[ayah] = Timing(from: (t["timestamp_from"] as? NSNumber)?.doubleValue ?? 0, to: (t["timestamp_to"] as? NSNumber)?.doubleValue ?? 0, words: segments)
    }
    return (url, verses)
}

@MainActor enum Shelf {
    /// Verses of one surah by one reciter; its name is also its file's.
    private struct Part {
        let reciter: Int, surah: Int, first: Int, last: Int
        var name: String { "\(reciter)-\(surah)-\(first)-\(last)" }
        init(_ reciter: Int, _ surah: Int, _ first: Int, _ last: Int) { self.reciter = reciter; self.surah = surah; self.first = first; self.last = last }
        init?(name: String) {
            let n = name.split(separator: "-").compactMap { Int($0) }
            guard n.count == 4 else { return nil }
            self.init(n[0], n[1], n[2], n[3])
        }
    }
    private static var known: [String: [Int: Timing]] = [:]
    private static var busy = false
    private static var tried: [String: Date] = [:]
    private static var root: URL { FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("recite") }
    private static func sound(_ name: String) -> URL { root.appendingPathComponent(name + ".mp3") }
    private static func times(_ name: String) -> URL { root.appendingPathComponent(name + ".json") }

    /// The sound on the phone that holds this verse, if there is one.
    static func find(_ reciter: Int, _ code: Int) -> (URL, [Int: Timing])? {
        for file in (try? FileManager.default.contentsOfDirectory(atPath: root.path)) ?? [] where file.hasSuffix(".mp3") {
            guard let part = Part(name: String(file.dropLast(4))), part.reciter == reciter, part.surah == code / 1000, part.first <= code % 1000, code % 1000 <= part.last else { continue }
            guard let verses = known[part.name] ?? read(times(part.name)), verses[code % 1000] != nil else { continue }
            known[part.name] = verses
            // Heard now: it stays another three weeks.
            try? FileManager.default.setAttributes([.modificationDate: Date()], ofItemAtPath: sound(part.name).path)
            return (sound(part.name), verses)
        }
        return nil
    }
    static func keep(_ portion: Portion) {
        if busy || Leave.studio { return }
        let missing = parts(portion).filter { !FileManager.default.fileExists(atPath: sound($0.name).path) && Date().timeIntervalSince(tried[$0.name] ?? .distantPast) > 900 }
        if missing.isEmpty { return }
        busy = true
        Task {
            defer { busy = false }
            guard await free() else { return }
            for part in missing { tried[part.name] = Date() }
            // Its pages as well, and the letters they are written in.
            for page in Array(pageOf(portion.from)...pageOf(portion.to)).prefix(8) { _ = try? await MushafStore.shared.load(page) }
            for part in missing { try? await bring(part) }
            tidy()
        }
    }
    private static func parts(_ portion: Portion) -> [Part] {
        let low = portion.from / 1000, high = portion.to / 1000
        guard (1...114).contains(low), (low...114).contains(high) else { return [] }
        return Array(low...high).prefix(6).map { surah in Part(portion.reciter, surah, surah == low ? max(1, portion.from % 1000) : 1, surah == high ? portion.to % 1000 : ayahCounts[surah - 1]) }
    }
    /// A network that costs nothing and is not asked to spare.
    private static func free() async -> Bool {
        let monitor = NWPathMonitor()
        defer { monitor.cancel() }
        return await withCheckedContinuation { answer in
            nonisolated(unsafe) var said = false
            monitor.pathUpdateHandler = { path in
                if said { return }
                said = true
                answer.resume(returning: path.status == .satisfied && !path.isExpensive && !path.isConstrained)
            }
            monitor.start(queue: DispatchQueue(label: "shelf"))
        }
    }

    private static func ranged(_ url: URL, _ from: Int, _ to: Int) async throws -> Data {
        var request = URLRequest(url: url)
        request.setValue("bytes=\(from)-\(to)", forHTTPHeaderField: "Range")
        let (data, response) = try await URLSession.shared.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 206 else { throw URLError(.badServerResponse) }
        return data
    }
    /// The reciters' files run at one steady pace, so that a moment of the surah is a place in its file. One that does not is left alone.
    private static func bring(_ part: Part) async throws {
        let (url, verses) = try await surahSound(part.reciter, part.surah)
        guard let first = verses[part.first], let last = verses[part.last], last.to > first.from else { return }
        guard let pace = Pace(Array(try await ranged(url, 0, 8191))) else { return }
        let from = pace.start + Int(max(0, first.from - 500) * pace.bytes), to = pace.start + Int((last.to + 500) * pace.bytes)
        guard to - from < 30_000_000 else { return }
        let raw = Array(try await ranged(url, from, to))
        guard let skip = Pace.frame(raw, kbps: pace.kbps) else { return }
        // The moment of the surah at which what is kept begins.
        let zero = Double(from + skip - pace.start) / pace.bytes
        var kept: [Int: Timing] = [:]
        for ayah in part.first...max(part.first, part.last) {
            guard let t = verses[ayah] else { continue }
            kept[ayah] = Timing(from: max(0, t.from - zero), to: t.to - zero, words: t.words.map { ($0.0, $0.1 - zero, $0.2 - zero) })
        }
        guard Session.shared.signedIn else { return }
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        try write(kept, to: times(part.name))
        try Data(raw.dropFirst(skip)).write(to: sound(part.name), options: .atomic)
    }
    private static func write(_ verses: [Int: Timing], to file: URL) throws {
        let list: [[String: Any]] = verses.map { (ayah, t) -> [String: Any] in ["n": ayah, "f": t.from, "t": t.to, "w": t.words.map { [Double($0.0), $0.1, $0.2] }] }
        try JSONSerialization.data(withJSONObject: list).write(to: file, options: .atomic)
    }
    private static func read(_ file: URL) -> [Int: Timing]? {
        guard let data = try? Data(contentsOf: file), let list = (try? JSONSerialization.jsonObject(with: data)) as? [[String: Any]] else { return nil }
        var out: [Int: Timing] = [:]
        for one in list {
            guard let ayah = (one["n"] as? NSNumber)?.intValue, let from = (one["f"] as? NSNumber)?.doubleValue, let to = (one["t"] as? NSNumber)?.doubleValue else { continue }
            let words = (one["w"] as? [[NSNumber]] ?? []).filter { $0.count == 3 }.map { ($0[0].intValue, $0[1].doubleValue, $0[2].doubleValue) }
            out[ayah] = Timing(from: from, to: to, words: words)
        }
        return out
    }
    /// What was not heard for three weeks goes; and none of it is sent to a backup, for it can be fetched again.
    private static func tidy() {
        var folder = root, values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? folder.setResourceValues(values)
        let old = Date(timeIntervalSinceNow: -21 * 86_400)
        let files: [String] = (try? FileManager.default.contentsOfDirectory(atPath: root.path)) ?? []
        // Times whose sound never came, because the phone was full or the app was closed between the two.
        for file in files where file.hasSuffix(".json") {
            let twin: String = String(file.dropLast(5)) + ".mp3"
            if !files.contains(twin) { try? FileManager.default.removeItem(at: root.appendingPathComponent(file)) }
        }
        for file in files where file.hasSuffix(".mp3") {
            let name = String(file.dropLast(4)), at = (try? FileManager.default.attributesOfItem(atPath: sound(name).path))?[.modificationDate] as? Date
            if let at, at < old { try? FileManager.default.removeItem(at: sound(name)); try? FileManager.default.removeItem(at: times(name)); known[name] = nil }
        }
    }
    static func forget() { try? FileManager.default.removeItem(at: root); known = [:]; tried = [:] }
}

/// How an MP3 of a steady pace is laid out: where its sound begins, and how many bytes a millisecond takes.
private struct Pace {
    let start: Int, kbps: Int
    var bytes: Double { Double(kbps) / 8 }
    init?(_ b: [UInt8]) {
        var at = 0
        // A tag may stand before the sound; its length is written in sevens of bits.
        if b.count > 10, b[0] == 0x49, b[1] == 0x44, b[2] == 0x33 {
            var size = 0
            for i in 6...9 { size = size * 128 + Int(b[i] & 127) }
            at = 10 + size
        }
        guard let first = Pace.head(b, at), let second = Pace.head(b, at + first.length) else { return nil }
        // The first frame says of itself «Info» when the pace is steady, «Xing» when it is not.
        guard String(decoding: b[at..<min(b.count, at + 200)], as: UTF8.self).contains("Info") else { return nil }
        start = at + first.length; kbps = second.kbps
    }
    /// Where the first whole frame of this pace begins: three in a row, so that no chance byte is taken for one.
    static func frame(_ b: [UInt8], kbps: Int) -> Int? {
        for at in 0..<min(b.count, 6000) {
            guard let one = head(b, at), one.kbps == kbps, let two = head(b, at + one.length), two.kbps == kbps, let three = head(b, at + one.length + two.length), three.kbps == kbps else { continue }
            return at
        }
        return nil
    }
    private static func head(_ b: [UInt8], _ i: Int) -> (kbps: Int, length: Int)? {
        guard i >= 0, i + 3 < b.count, b[i] == 0xFF, b[i + 1] & 0xE0 == 0xE0 else { return nil }
        let version = Int(b[i + 1] >> 3) & 3, layer = Int(b[i + 1] >> 1) & 3
        guard layer == 1, version != 1 else { return nil }
        let full = version == 3
        let rates: [Int] = full ? [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0] : [0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0]
        let speeds: [Int] = [44_100, 48_000, 32_000, 0]
        let kbps = rates[Int(b[i + 2] >> 4)], hertz = speeds[Int(b[i + 2] >> 2) & 3] / (full ? 1 : version == 2 ? 2 : 4)
        guard kbps > 0, hertz > 0 else { return nil }
        let padding = Int(b[i + 2] >> 1) & 1
        return (kbps, (full ? 144 : 72) * kbps * 1000 / hertz + padding)
    }
}
