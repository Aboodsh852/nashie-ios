import SwiftUI
import AVFoundation
import CoreText
import Compression

/* ——— A page of the mushaf: its lines and the page's own font, kept on the phone after the first time ——— */
struct Word: Identifiable { let id = UUID(); let glyph: String; let key: String?; let text: String?; var isWord: Bool { key?.filter { $0 == ":" }.count == 2 } }
enum Line { case surah(Int), basmala, words([Word], Int) }
struct Page { let number, juz, width: Int; let lines: [Line]; let fontName: String; var words: [Word] { lines.flatMap { (line: Line) -> [Word] in if case .words(let w, _) = line { return w.filter(\.isWord) }; return [] } } }

/// Takes the WOFF wrapper off a font: each table is inflated and the whole written back as TrueType.
func woffToTtf(_ woff: Data) -> Data {
    let u32 = { (at: Int) -> UInt32 in woff.subdata(in: at..<at + 4).withUnsafeBytes { $0.loadUnaligned(as: UInt32.self).bigEndian } }
    let count = Int(woff[woff.startIndex + 12]) << 8 | Int(woff[woff.startIndex + 13])
    var tables: [(tag: UInt32, data: Data, checksum: UInt32)] = []
    for index in 0..<count {
        let at = 44 + index * 20, offset = Int(u32(at + 4)), compressed = Int(u32(at + 8)), original = Int(u32(at + 12))
        let raw = woff.subdata(in: offset..<offset + compressed)
        var data = raw
        if compressed != original {
            var out = Data(count: original)
            // zlib stream: two header bytes, then raw deflate.
            let body = raw.dropFirst(2)
            _ = out.withUnsafeMutableBytes { dst in body.withUnsafeBytes { src in compression_decode_buffer(dst.bindMemory(to: UInt8.self).baseAddress!, original, src.bindMemory(to: UInt8.self).baseAddress!, body.count, nil, COMPRESSION_ZLIB) } }
            data = out
        }
        tables.append((u32(at), data, u32(at + 16)))
    }
    tables.sort { $0.tag < $1.tag }
    var out = Data()
    let be32 = { (v: UInt32) in out.append(contentsOf: withUnsafeBytes(of: v.bigEndian, Array.init)) }
    let be16 = { (v: UInt16) in out.append(contentsOf: withUnsafeBytes(of: v.bigEndian, Array.init)) }
    var log = 0; while (1 << (log + 1)) <= count { log += 1 }
    let range = (1 << log) * 16
    be32(u32(4)); be16(UInt16(count)); be16(UInt16(range)); be16(UInt16(log)); be16(UInt16(count * 16 - range))
    var offset = 12 + count * 16
    for t in tables { be32(t.tag); be32(t.checksum); be32(UInt32(offset)); be32(UInt32(t.data.count)); offset += (t.data.count + 3) & ~3 }
    for t in tables { out.append(t.data); out.append(Data(count: ((t.data.count + 3) & ~3) - t.data.count)) }
    return out
}

@MainActor final class MushafStore {
    static let shared = MushafStore()
    private var pages: [Int: Page] = [:]
    private var names: [String: String] = [:]
    private var dir: URL { let url = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("mushaf"); try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true); return url }
    private func pad(_ n: Int) -> String { String(format: "%03d", n) }
    private func fetch(_ path: String, to file: URL) async throws {
        if FileManager.default.fileExists(atPath: file.path) { return }
        #if DEBUG
        if Tour.on { guard let saved = Tour.page(path) else { throw URLError(.fileDoesNotExist) }; try FileManager.default.copyItem(at: saved, to: file); return }
        #endif
        let (data, response) = try await URLSession.shared.data(from: URL(string: Session.shared.base + path)!); guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }; try data.write(to: file, options: .atomic) }
    private var comingFonts: [String: Task<String, Error>] = [:]
    func font(_ name: String) async throws -> String {
        if let known = names[name] { return known }
        if let task = comingFonts[name] { return try await task.value }
        let task = Task { try await fetchFont(name) }
        comingFonts[name] = task
        defer { comingFonts[name] = nil }
        return try await task.value
    }
    private func fetchFont(_ name: String) async throws -> String {
        let ttf = dir.appendingPathComponent(name + ".ttf")
        if !FileManager.default.fileExists(atPath: ttf.path) { let woff = dir.appendingPathComponent(name + ".woff"); try await fetch("/fonts/nashie/mushaf/\(name).woff", to: woff); try woffToTtf(Data(contentsOf: woff)).write(to: ttf, options: .atomic); try? FileManager.default.removeItem(at: woff) }
        guard let descriptors = CTFontManagerCreateFontDescriptorsFromURL(ttf as CFURL) as? [CTFontDescriptor], let first = descriptors.first, let postscript = CTFontDescriptorCopyAttribute(first, kCTFontNameAttribute) as? String else { throw URLError(.cannotDecodeContentData) }
        CTFontManagerRegisterFontsForURL(ttf as CFURL, .process, nil)
        names[name] = postscript
        return postscript
    }
    /// The page, its neighbours and the bar may ask for one page at once: it is fetched once, and all of them wait for it.
    private var coming: [Int: Task<Page, Error>] = [:]
    func load(_ number: Int) async throws -> Page {
        if let page = pages[number] { return page }
        if let task = coming[number] { return try await task.value }
        let task = Task { try await fetchPage(number) }
        coming[number] = task
        defer { coming[number] = nil }
        return try await task.value
    }
    private func written(_ number: Int) async throws -> [String: Any] {
        let file = dir.appendingPathComponent(pad(number) + ".json")
        try await fetch("/data/nashie/mushaf/\(pad(number)).json", to: file)
        return try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as? [String: Any] ?? [:]
    }
    /// The page's words; where its own letters cannot be fetched they are given in the face kept in the app.
    func readable(_ number: Int) async throws -> (words: [Word], font: String) {
        var out: [Word] = []
        if let page = try? await load(number) {
            for line in page.lines { if case .words(let list, _) = line { out += list } }
            return (out, page.fontName)
        }
        let root = try await written(number)
        for line in root["lines"] as? [[String: Any]] ?? [] {
            for t in line["t"] as? [[Any]] ?? [] {
                guard t.count > 1, let key = t[1] as? String else { continue }
                let text: String = t.count > 2 ? t[2] as? String ?? "" : ""
                // The sign that closes a verse has no text of its own: here its number is written.
                out.append(Word(glyph: text.isEmpty ? ar(codeOf(key) % 1000) : text, key: key, text: text.isEmpty ? nil : text))
            }
        }
        return (out, MushafStore.plainFace)
    }
    static let plainFace = "KFGQPCHAFSUthmanicScript-Regula"
    private func fetchPage(_ number: Int) async throws -> Page {
        let root = try await written(number)
        let lines: [Line] = (root["lines"] as? [[String: Any]] ?? []).map { line in
            if let s = line["s"] as? Int { return .surah(s) }
            if line["b"] != nil { return .basmala }
            return .words((line["t"] as? [[Any]] ?? []).map { t in Word(glyph: t[0] as? String ?? "", key: t.count > 1 ? t[1] as? String : nil, text: t.count > 2 ? t[2] as? String : nil) }, line["w"] as? Int ?? 0)
        }
        let page = Page(number: number, juz: root["juz"] as? Int ?? 1, width: root["width"] as? Int ?? 1000, lines: lines, fontName: try await font("p" + pad(number)))
        pages[number] = page
        return page
    }
    func cached(_ number: Int) -> Page? { pages[number] }
}

let surahNames = ["الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس","هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه","الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم","لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر","فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق","الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة","الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج","نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس","التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد","الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات","القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر","المسد","الإخلاص","الفلق","الناس"]

func surahGlyph(_ n: Int) -> String { String(UnicodeScalar(UInt32(n <= 37 ? 0xFB8D + n - 1 : 0xFBD3 + n - 38))!) }

/// A count of marks as Arabic says it.
/// «سُمّع بعلامتين».
func withMarks(_ n: Int) -> String { n <= 0 ? "بلا علامة" : n == 1 ? "بعلامةٍ واحدة" : n == 2 ? "بعلامتين" : (3...10).contains(n % 100) ? "بـ\(ar(n)) علامات" : "بـ\(ar(n)) علامة" }
func marksSaid(_ n: Int) -> String { n == 1 ? "علامة واحدة" : n == 2 ? "علامتان" : (3...10).contains(n % 100) ? "\(ar(n)) علامات" : "\(ar(n)) علامة" }

/// Where a word that carries a wash stands. All of them are painted under the whole page before any letter, so that a wash never pales the tails of the line above.
struct WashSpot { let line: Int; let focus: Bool; let color: Color?; var rule: Color? = nil; let at: Anchor<CGRect> }
struct WashKey: PreferenceKey {
    static let defaultValue: [WashSpot] = []
    static func reduce(value: inout [WashSpot], nextValue: () -> [WashSpot]) { value += nextValue() }
}

/// `lined`: its mark is a line under it, and the letters keep their own colour.
struct WordMark { var tone: String? = nil; var hidden = false; var active = false; var focus = false; var lined = false }
/// The same four tones as the site's marks: each stays distinct by day and by night.
func toneColor(_ tone: String?, _ dark: Bool) -> Color {
    switch tone {
    case "green": return dark ? Brand.green : Brand.greenDeep
    case "navy": return dark ? Brand.blue100 : Brand.navy
    case "blue": return dark ? Brand.blue300 : Brand.blueMid
    default: return dark ? Brand.blue200 : Brand.blueDeep
    }
}
func codeOf(_ key: String) -> Int { let parts = key.split(separator: ":"); return Int(parts[0])! * 1000 + Int(parts[1])! }
func veiled(_ key: String, _ level: Int) -> Bool { let h = abs(key.hashValueStable); switch level { case 1: return h % 3 == 0; case 2: return h % 3 != 0; default: return true } }

/// One page, measured to the phone: each word is its own view, laid right to left, so that a touch knows its word.
struct PageView: View {
    @Environment(\.palette) private var p
    let number: Int; let mark: (String) -> WordMark?; var onWord: ((Word, Page) -> Void)? = nil
    /// The room left at the two sides.
    var margin: CGFloat = 10
    /// Where the page is the screen itself, it has the screen's own colour.
    var plain = false
    @State private var page: Page?; @State private var failed = false; @State private var bsml: String?; @State private var tries = 0
    var body: some View {
        GeometryReader { geo in
            Group {
                if let page {
                    // On a short screen (a small phone, a phone on its side) the lines keep their distance and the page scrolls: they never run into each other.
                    let rows = CGFloat(max(15, page.lines.count)), rowHeight = max(geo.size.height / rows, geo.size.width * 0.084), tall = rowHeight * rows > geo.size.height + 1
                    let size = min(geo.size.width * 2048 / CGFloat(page.width), rowHeight * 2.2)
                    let lines = VStack(spacing: 0) {
                        ForEach(Array(page.lines.enumerated()), id: \.offset) { index, line in
                            Group {
                                switch line {
                                case .surah(let n):
                                    if let bsml { ZStack { Text("\u{FC20}").font(.custom(bsml, fixedSize: geo.size.width / 8.4)).foregroundStyle(p.accent).fixedSize().scaleEffect(x: 1, y: min(1, rowHeight * 0.94 / (geo.size.width * 0.118))); Text("\u{FB8C}" + surahGlyph(n)).font(.custom(bsml, fixedSize: geo.size.width / 15.5)).foregroundStyle(p.ink).fixedSize() }.accessibilityLabel("سورة \(surahNames[n - 1])") }
                                    // Its own face has not come yet: a new surah and its basmala are never passed over in silence.
                                    else { Text("سورة \(surahNames[n - 1])").font(.custom("IBMPlexSansArabic-Bold", fixedSize: min(17, rowHeight * 0.5))).lineLimit(1).foregroundStyle(p.ink).frame(maxWidth: .infinity, maxHeight: rowHeight * 0.86).overlay(RoundedRectangle(cornerRadius: 8, style: .continuous).stroke(p.accent, lineWidth: 1.4)) }
                                case .basmala: if let bsml { Text("\u{FB51}\u{FB52}\u{FB53}").font(.custom(bsml, fixedSize: geo.size.width * 0.066)).foregroundStyle(p.ink).fixedSize().accessibilityLabel("بسم الله الرحمن الرحيم") }
                                    else { Text("بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ").font(.custom("KFGQPCHAFSUthmanicScript-Regula", fixedSize: min(24, rowHeight * 0.72))).foregroundStyle(p.ink).fixedSize() }
                                case .words(let words, let width): HStack(spacing: 0) { ForEach(words) { word in wordView(word, line: index, page: page, size: CGFloat(width) > CGFloat(page.width) * 1.004 ? size * CGFloat(page.width) / CGFloat(width) : size) } }.environment(\.layoutDirection, .rightToLeft)
                                }
                            }.frame(height: rowHeight)
                        }
                    }
                    .backgroundPreferenceValue(WashKey.self) { spots in GeometryReader { box in washes(spots.map { ($0, box[$0.at]) }, rowHeight) } }
                    .environment(\.layoutDirection, .leftToRight)
                    if tall { ScrollView(.vertical, showsIndicators: false) { lines.frame(maxWidth: .infinity) } } else { lines.frame(maxWidth: .infinity, maxHeight: .infinity) }
                } else if failed { unread }
                else { ProgressView().tint(p.accent).frame(maxWidth: .infinity, maxHeight: .infinity) }
            }
        }
        .padding(.horizontal, margin).padding(.vertical, 6)
        .background(plain ? p.sheet : p.dark ? p.card : Color(hex: 0xFFFBF2))
        .task(id: "\(number)-\(tries)") { failed = false; do { page = try await MushafStore.shared.load(number); bsml = try await MushafStore.shared.font("bsml") } catch { if !Task.isCancelled { failed = true } } }
    }
    private var unread: some View {
        VStack(spacing: 14) {
            Text(speak("تعذّر تحميل الصفحة؛ تأكّد من الاتصال.", "تعذّر تحميل الصفحة؛ تأكّدي من الاتصال.")).font(.plex(15)).foregroundStyle(p.muted).multilineTextAlignment(.center)
            BrandButton(label: speak("حمّل الصفحة من جديد", "حمّلي الصفحة من جديد"), style: "soft") { tries += 1 }.frame(width: 220)
        }.padding(24).frame(maxWidth: .infinity, maxHeight: .infinity)
    }
    private func inkOf(_ state: WordMark?) -> Color {
        guard let state else { return p.ink }
        if state.hidden { return .clear }
        if state.active { return .white }
        if state.tone != nil && !state.lined { return toneColor(state.tone, p.dark) }
        return p.ink
    }
    private func washOf(_ state: WordMark?) -> Color? {
        guard let state else { return nil }
        if state.hidden { return p.accentSoft }
        if state.active { return Brand.blue }
        if state.tone != nil && !state.lined { return toneColor(state.tone, p.dark).opacity(0.16) }
        return nil
    }
    /// What is to be recited is one quiet band on each line, as high as the line's own row; a marked word is a tile of its own.
    private func washes(_ spots: [(WashSpot, CGRect)], _ row: CGFloat) -> some View {
        Canvas { context, _ in
            // One shape for all the lines, so that no seam shows between two of them.
            var band = Path()
            for (_, group) in Dictionary(grouping: spots.filter { $0.0.focus }, by: { $0.0.line }) {
                guard let left = group.map({ $0.1.minX }).min(), let right = group.map({ $0.1.maxX }).max(), let middle = group.first?.1.midY else { continue }
                band.addRect(CGRect(x: left - 3, y: middle - row / 2 - 0.25, width: right - left + 6, height: row + 0.5))
            }
            context.fill(band, with: .color(Brand.green100.opacity(p.dark ? 0.14 : 0.8)))
            for (spot, box) in spots {
                if let rule = spot.rule { context.fill(Path(roundedRect: CGRect(x: box.minX, y: box.midY + row / 2 - 4, width: box.width, height: 4), cornerRadius: 2), with: .color(rule)) }
                guard let color = spot.color else { continue }
                context.fill(Path(roundedRect: CGRect(x: box.minX + 0.5, y: box.midY - row / 2 + 1, width: box.width - 1, height: row - 2), cornerRadius: 6), with: .color(color))
            }
        }.allowsHitTesting(false).accessibilityHidden(true)
    }
    @ViewBuilder private func wordView(_ word: Word, line: Int, page: Page, size: CGFloat) -> some View {
        let state = word.key.flatMap(mark)
        Text(word.glyph).font(.custom(page.fontName, fixedSize: size)).fixedSize()
            .foregroundStyle(inkOf(state))
            .anchorPreference(key: WashKey.self, value: .bounds) { at in let color = washOf(state), focus = state?.focus == true, rule: Color? = state?.lined == true && state?.tone != nil ? toneColor(state?.tone, p.dark) : nil; return color == nil && !focus && rule == nil ? [] : [WashSpot(line: line, focus: focus, color: color, rule: rule, at: at)] }
            .contentShape(Rectangle())
            .onTapGesture { onWord?(word, page) }
            .environment(\.layoutDirection, .leftToRight)
    }
}

/* ——— Listening ——— */
struct Timing { let from, to: Double; let words: [(Int, Double, Double)] }
@MainActor final class AyahPlayer: ObservableObject {
    @Published var active: String?; @Published var playing = false; @Published var loading = false; @Published var failed = false
    /// It fell silent by itself, because its time was up.
    @Published private(set) var rested = false
    /// How fast he reads: kept on the phone, and the same wherever he is heard.
    @Published private(set) var rate: Double
    /// After how many minutes he stops by himself; none when it is not asked for.
    @Published private(set) var minutes = 0
    /// The verse heard last, to go on from after a pause.
    private(set) var at: Int?
    private var until: Date?
    private var turn = 0
    private let player = AVPlayer()
    private var cache: [String: (URL, [Int: Timing])] = [:]
    init() { let kept = UserDefaults.standard.double(forKey: "listen-rate"); rate = kept == 0 ? 1 : kept }
    func pace(_ value: Double) { rate = value; UserDefaults.standard.set(value, forKey: "listen-rate"); if playing && player.rate > 0 { player.rate = Float(value) } }
    func rest(after value: Int) { minutes = value; rested = false; until = value > 0 && playing ? Date().addingTimeInterval(Double(value) * 60) : nil }

    /// What is kept on the phone first; otherwise the surah's own file on the network.
    private func source(_ reciter: Int, _ code: Int) async throws -> (URL, [Int: Timing]) {
        if let kept = Shelf.find(reciter, code) { return kept }
        let name = "\(reciter):\(code / 1000)"
        if let hit = cache[name] { return hit }
        let found = try await surahSound(reciter, code / 1000)
        cache[name] = found
        return found
    }
    private func item(_ url: URL) -> AVPlayerItem {
        let made = AVPlayerItem(asset: AVURLAsset(url: url, options: [AVURLAssetPreferPreciseDurationAndTimingKey: url.isFileURL]))
        made.audioTimePitchAlgorithm = .timeDomain
        return made
    }
    /// The verses in order, each as many times as asked. With `again`, those are then recited over and over until he is stopped.
    func play(reciter: Int, codes: [Int], rounds: Int, again: [Int] = [], done: @escaping () -> Void = {}) async {
        turn += 1; let mine = turn
        let held = (try? Sound.take()) != nil
        playing = true; failed = false; rested = false
        if minutes > 0 && until == nil { until = Date().addingTimeInterval(Double(minutes) * 60) }
        defer {
            if held { Sound.leave() }
            if turn == mine { loading = false; playing = false; active = nil; player.pause() }
        }
        do {
            var list = codes
            while goes(mine) {
                var heard = false
                for code in list where goes(mine) { if try await verse(code, reciter, rounds, mine) { heard = true } }
                if again.isEmpty || !heard { break }
                list = again
            }
            if goes(mine) { done() }
        } catch { if turn == mine && !(error is CancellationError) { failed = true } }
    }
    private func goes(_ mine: Int) -> Bool { playing && turn == mine }
    /// False when he does not have this verse.
    private func verse(_ code: Int, _ reciter: Int, _ rounds: Int, _ mine: Int) async throws -> Bool {
        // His time is up: he ends with a verse, not in the middle of one.
        if let limit = until, Date() >= limit { until = nil; minutes = 0; rested = true; playing = false; return false }
        loading = true
        let (url, verses) = try await source(reciter, code)
        guard goes(mine) else { return false }
        loading = false
        guard let timing = verses[code % 1000] else { return false }
        if (player.currentItem?.asset as? AVURLAsset)?.url != url || player.currentItem?.status == .failed { player.replaceCurrentItem(with: item(url)) }
        at = code
        for _ in 0..<max(1, rounds) where goes(mine) {
            await player.seek(to: CMTime(seconds: timing.from / 1000, preferredTimescale: 1000), toleranceBefore: .zero, toleranceAfter: .zero)
            guard goes(mine) else { return true }
            player.play(); player.rate = Float(rate)
            try await follow(code, timing, mine)
            if turn == mine { player.pause() }
            if goes(mine) && rounds > 1 { try await Task.sleep(nanoseconds: 700_000_000) }
        }
        return true
    }
    private func follow(_ code: Int, _ timing: Timing, _ mine: Int) async throws {
        var silent = 0
        while goes(mine) {
            let now = player.currentTime().seconds * 1000
            if now >= timing.to { return }
            if player.currentItem?.status == .failed { throw URLError(.cannotLoadFromNetwork) }
            silent = player.timeControlStatus == .paused ? silent + 1 : 0
            if silent > 8 {
                // His file has come to its end; otherwise something outside hushed him: a call, or the headphones pulled out.
                let whole = player.currentItem?.duration.seconds ?? 0
                if whole.isFinite && whole > 0 && now / 1000 >= whole - 0.6 { return }
                playing = false; return
            }
            if let word = timing.words.first(where: { now >= $0.1 && now < $0.2 }) {
                let key = "\(code / 1000):\(code % 1000):\(word.0)"
                if active != key { active = key }
            }
            try await Task.sleep(nanoseconds: 40_000_000)
        }
    }
    /// Stopped by hand: the time he was given begins anew when he is started again.
    func stop() { playing = false; until = nil; player.pause() }
}

/* ——— «مصحفي» ——— */
struct MushafTab: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    @Environment(\.dynamicTypeSize) private var letters
    let ctx: J
    /// Which tool it opens with: none, listening, or his own test.
    var opening = "none"
    let perform: (J?) -> Void; let account: () -> Void
    @State private var page = 1; @State private var ready = false; @State private var past = true; @State private var tool = "none"; @State private var level = 1; @State private var rounds = 3; @State private var peeks: Set<String> = []; @State private var picking = false; @State private var started = Date()
    @State private var peekPage = 0; @State private var choosing = false; @State private var picked: Int?
    @State private var carry = false
    /// The passage is recited over and over.
    @State private var again = false
    /// A verse that was looked for: it stands under the soft wash until its page is left.
    @State private var spot: Int?
    @State private var full = false
    /// The bar follows the page: what it says of the surah and the juz is read once the page itself is here.
    @State private var here: Page?
    private var open: Page? { here?.number == page ? here : MushafStore.shared.cached(page) }
    private var surahHere: Int { open?.words.first?.key.map { codeOf($0) / 1000 - 1 } ?? surahAt(page) }
    private var pageLine: String { "صفحة \(ar(page))" + (open.map { " · الجزء \(ar($0.juz))" } ?? "") + (session.online ? "" : " · بلا اتصال") }
    private var reciter: Int { picked ?? ctx.i("reciter") ?? 6 }
    private var reciterName: String? { ctx.a("reciters").first { $0.i("id") == reciter }?.s("name") }
    private var girl: Bool { ctx.b("girl") }
    private var planned: Portion? {
        guard let portion = ctx.o("planned"), let from = portion.i("from"), let to = portion.i("to"), from >= 1001, to >= from else { return nil }
        return Portion(from: from, to: to, reciter: reciter)
    }
    private var listenHint: String {
        if player.failed { return girl ? "لا صوت الآن. المسي زرّ التشغيل لتعيدي" : "لا صوت الآن. المس زرّ التشغيل لتعيد" }
        if player.loading { return "لحظة…" }
        if player.rested { return girl ? "توقّف كما طلبتِ" : "توقّف كما طلبت" }
        return girl ? "اضغطي آيةً لتسمعيها" : "اضغط آيةً لتسمعها"
    }
    private func choose(_ id: Int) {
        player.stop(); picked = id
        guard let student = ctx.s("studentId") else { return }
        Task { do { try await session.command("chooseReciter", [student, id]) } catch { session.say(error.localizedDescription) } }
    }
    @StateObject private var player = AyahPlayer()
    var body: some View {
        let tone: [String: String] = Dictionary(ctx.a("marked").map { ($0.s("key") ?? "", $0.s("tone") ?? "error") }, uniquingKeysWith: { a, _ in a })
        let own = Set(ctx.strings("self"))
        let flagged = Set(Marks.shared.list.map(\.page))
        VStack(spacing: 0) {
            bar(flagged.contains(page))
            if ready {
                TabView(selection: $page) { ForEach(1...604, id: \.self) { n in leaf(n, tone, own, flagged.contains(n)).tag(n) } }.tabViewStyle(.page(indexDisplayMode: .never))
            } else { Color.clear }
            // However large the letters, the tools stay on the screen and the page keeps its place.
            VStack(spacing: 0) {
                if tool == "listen" { listening } else if tool == "test" { testing }
                foot
            }.dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        }
        .task(id: page) { if ready, let loaded = try? await MushafStore.shared.load(page), !Task.isCancelled { here = loaded } }
        .onAppear { if !ready { page = ctx.i("page") ?? 1; tool = opening; ready = true } }
        .onChange(of: page) { _, value in turned(to: value) }
        .onChange(of: player.active) { _, key in follow(key) }
        .onChange(of: again) { _, _ in if player.playing { Task { await resume() } } }
        .onDisappear { flush(); player.stop() }
        .sheet(isPresented: $choosing) { listenSheet }
        .sheet(isPresented: $picking) { index }
        .fullScreenCover(isPresented: $full) { whole }
    }
    private var listenSheet: some View {
        ListenSheet(player: player, reciters: ctx.a("reciters"), reciter: reciter, hasPortion: planned != nil, choose: choose, rounds: $rounds, again: $again)
            .dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationDetents([.medium, .large]).presentationCornerRadius(26)
    }
    private var index: some View {
        MushafIndex { chosen, verse in picking = false; go(chosen, verse) }
            .dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationCornerRadius(26)
    }
    private var whole: some View {
        FullMushaf(page: page, spot: spot) { left in page = left }
            .dynamicTypeSize(letters).environmentObject(session).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft)
    }
    private func go(_ to: Int, _ verse: Int?) { withAnimation { page = min(604, max(1, to)) }; spot = verse }
    /// One page: what was marked on it, what he uncovered himself, and the verse he looked for.
    private func leaf(_ n: Int, _ tone: [String: String], _ own: Set<String>, _ flagged: Bool) -> some View {
        PageView(number: n, mark: { key in wordMark(key, tone, own) }, onWord: handler)
            .overlay(alignment: .topTrailing) { if flagged { Ribbon().padding(.trailing, 1).transition(.move(edge: .top).combined(with: .opacity)) } }
    }
    private func wordMark(_ key: String, _ tone: [String: String], _ own: Set<String>) -> WordMark {
        if tool == "test" { return WordMark(hidden: veiled(key, level) && !peeks.contains(key), active: player.active == key) }
        let sought = spot != nil && codeOf(key) == spot
        return WordMark(tone: past ? tone[key] : nil, active: player.active == key, focus: sought || (past && own.contains(key)))
    }
    /// The surah itself is the screen's title: one bar, and the rest is the page's.
    private func bar(_ flagged: Bool) -> some View {
        let roomy = letters <= .xLarge
        let ribbon: String = flagged ? speak("على هذه الصفحة علامة، ارفعها", "على هذه الصفحة علامة، ارفعيها") : speak("ضع علامةً على الصفحة", "ضعي علامةً على الصفحة")
        return VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 8) {
                Button { picking = true } label: { heading }.buttonStyle(Press()).accessibilityHint("يفتح الفهرس والبحث وعلاماتك").accessibilityIdentifier("index")
                Spacer(minLength: 0)
                if roomy { homeward }
                RoundTool(icon: flagged ? "bookmark.fill" : "bookmark", label: ribbon, lit: flagged) { mark() }.accessibilityIdentifier("bookmark")
                Menu {
                    Button { full = true } label: { Label("ملء الشاشة", systemImage: "arrow.up.left.and.arrow.down.right") }
                    Toggle(isOn: $past) { Label("المواضع", systemImage: "highlighter") }
                } label: { RoundFace(icon: "ellipsis", lit: false) }.accessibilityLabel("المزيد").accessibilityIdentifier("more")
                RoundTool(icon: "person", label: "الحساب", lit: false, act: account).accessibilityIdentifier("account")
            }
            // With larger letters the way back has a line of its own, and the surah keeps its name.
            if !roomy { homeward }
        }.padding(.leading, 20).padding(.trailing, 14).padding(.vertical, 8).dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }
    /// The way back to today's portion, from any page outside it.
    @ViewBuilder private var homeward: some View {
        if let planned, !(pageOf(planned.from)...pageOf(planned.to)).contains(page) { Chip(label: "وِرد اليوم", selected: false, tone: "green") { go(pageOf(planned.from), nil) }.fixedSize() }
    }
    private var heading: some View {
        VStack(alignment: .leading, spacing: 0) {
            Label("سورة \(surahNames[surahHere])", systemImage: "chevron.down").labelStyle(TrailingIcon()).font(.headline2).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.5)
            Text(pageLine).font(.small).foregroundStyle(p.muted).lineLimit(1).minimumScaleFactor(0.7).accessibilityIdentifier(session.online ? "page-line" : "offline")
        }
    }
    private func mark() {
        let put = withAnimation(still ? nil : .spring(response: 0.35, dampingFraction: 0.7)) { Marks.shared.touch(page) }
        session.say(put ? "وُضعت العلامة" : "رُفعت العلامة")
    }
    private var listening: some View {
        let verb: String = player.playing ? speak("أوقف القارئ", "أوقفي القارئ") : speak("شغّل القارئ", "شغّلي القارئ")
        return HStack(spacing: 6) {
            Button { toggleListen() } label: { Image(systemName: player.playing ? "pause.fill" : "play.fill").font(.system(size: 19)).foregroundStyle(p.accent).frame(width: 44, height: 44) }.accessibilityLabel(verb)
            Button { choosing = true } label: {
                VStack(alignment: .leading, spacing: 1) {
                    Label(reciterName ?? "الاستماع", systemImage: "slider.horizontal.3").labelStyle(TrailingIcon()).font(.titleS).foregroundStyle(p.accent).lineLimit(1).minimumScaleFactor(0.7)
                    Text(listenHint).font(.small).foregroundStyle(p.muted).lineLimit(2).multilineTextAlignment(.leading)
                }.frame(minHeight: 44).contentShape(Rectangle())
            }.accessibilityHint("القارئ والسرعة والتكرار").accessibilityIdentifier("listen-more")
            Spacer(minLength: 0)
            ForEach([1, 3, 5], id: \.self) { n in Chip(label: "×\(ar(n))", selected: rounds == n) { rounds = n }.fixedSize() }
        }.padding(.horizontal, 10).padding(.vertical, 3).background(p.tint)
    }
    private var testing: some View {
        HStack {
            Text(girl ? "اقرئي من حفظكِ" : "اقرأ من حفظك").font(.small).foregroundStyle(p.muted)
            Spacer()
            ForEach([(1, "قليل"), (2, "كثير"), (3, "الكلّ")], id: \.0) { n, l in Chip(label: l, selected: level == n) { level = n } }
        }.padding(.horizontal, 10).padding(.vertical, 6).background(p.tint)
    }
    private var foot: some View {
        HStack(spacing: 8) {
            BrandButton(label: girl ? "استمعي" : "استمع", icon: "listen", style: tool == "listen" ? "primary" : "soft") { flush(); player.stop(); tool = tool == "listen" ? "none" : "listen" }
            BrandButton(label: girl ? "اختبري نفسكِ" : "اختبر نفسك", icon: "mic", style: tool == "test" ? "primary" : "soft") { flush(); player.stop(); tool = tool == "test" ? "none" : "test" }
            Button { flush(); player.stop(); record() } label: {
                Image(systemName: symbol("voice")).font(.system(size: 19, weight: .semibold)).foregroundStyle(p.accent).frame(width: 56, height: 52).background(p.accentSoft, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            }.buttonStyle(Press()).accessibilityLabel(girl ? "سجّلي واسمعي نفسكِ" : "سجّل واسمع نفسك").accessibilityIdentifier("voice")
        }.padding(.horizontal, 12).padding(.vertical, 6)
    }
    /// His portion of today; without one, the page he is on is his to choose there.
    private func record() {
        var action: [String: Any] = ["type": "voice", "reciter": reciter]
        if let planned { action["from"] = planned.from; action["to"] = planned.to }
        perform(J(action))
    }
    private func turned(to value: Int) {
        flush()
        if let verse = spot, pageOf(verse) != value { spot = nil }
        if carry { carry = false } else { player.stop() }
        Task { for near in [value + 1, value - 1, value + 2] where (1...604).contains(near) { _ = try? await MushafStore.shared.load(near) } }
    }
    /// While a passage of several pages is repeated, the page turns with him.
    private func follow(_ key: String?) {
        guard again, tool == "listen", let key else { return }
        let due = pageOf(codeOf(key))
        if due != page { carry = true; withAnimation { page = due } }
    }
    private var handler: ((Word, Page) -> Void)? {
        if tool == "listen" { return { word, page in guard word.isWord, let key = word.key else { return }; Task { await listen(page, from: codeOf(key)) } } }
        if tool == "test" { return { word, page in if let key = word.key, veiled(key, level) { peekPage = page.number; peeks.insert(key) } } }
        return nil
    }
    /// What he recites over and over: today's portion when this page holds some of it, otherwise the page.
    private func passage(_ codes: [Int]) -> [Int] {
        guard let planned, codes.contains(where: { (planned.from...planned.to).contains($0) }) else { return codes }
        return versesFrom(planned.from, planned.to)
    }
    /// The reciter goes on to the next page by himself; a page turned by hand stops him.
    private func listen(_ loaded: Page, from verse: Int? = nil) async {
        let codes = orderedCodes(loaded), all = again ? passage(codes) : codes
        var first = all
        if let verse { first = Array((all.contains(verse) ? all : codes).drop { $0 != verse }) }
        var finished = false
        await player.play(reciter: reciter, codes: first, rounds: rounds, again: again ? all : []) { finished = true }
        guard finished, tool == "listen", page == loaded.number, page < 604 else { rested(); return }
        carry = true
        withAnimation { page += 1 }
        if let next = try? await MushafStore.shared.load(loaded.number + 1), tool == "listen", page == next.number { await listen(next) } else { rested() }
    }
    /// He fell silent without being asked to: a call, no network, the last page. The time given to him is counted anew when he
    /// is started again; otherwise it would run out in the silence, and the next touch would play nothing.
    private func rested() { if !player.playing { player.stop() } }
    private func orderedCodes(_ page: Page) -> [Int] { var seen = Set<Int>(); return page.words.compactMap { $0.key.map(codeOf) }.filter { seen.insert($0).inserted } }
    /// He goes on from the verse he stopped at.
    private func toggleListen() { if player.playing { player.stop() } else { Task { await resume() } } }
    private func resume() async {
        guard let loaded = try? await MushafStore.shared.load(page) else { session.say(speak("تعذّر تحميل الصفحة؛ تأكّد من الاتصال.", "تعذّر تحميل الصفحة؛ تأكّدي من الاتصال.")); return }
        let codes = orderedCodes(loaded), last = player.at
        // With no network he begins from the portion, which is on the phone, and not from what stands before it on the page.
        var start = codes.first
        if !session.online, let planned { start = codes.first { $0 >= planned.from && $0 <= planned.to } ?? start }
        if let last, codes.contains(last) { start = last }
        await listen(loaded, from: start)
    }
    private func flush() {
        defer { peeks = []; started = Date() }
        guard let student = ctx.s("studentId"), !peeks.isEmpty, let cached = MushafStore.shared.cached(peekPage) else { return }  // The page they were uncovered on, which may already have been turned.
        let marks: [[String: Any]] = cached.words.filter { $0.key != nil && peeks.contains($0.key!) }.map { ["key": $0.key!, "kind": "peek", "text": $0.text ?? "", "page": peekPage] }
        let codes = cached.words.compactMap { $0.key.map(codeOf) }
        guard !marks.isEmpty, let low = codes.min(), let high = codes.max() else { return }
        let seconds = Int(Date().timeIntervalSince(started))
        let draft: [String: Any] = ["studentId": student, "kind": "test", "span": ["kind": "quran", "from": low, "to": high] as [String: Any], "listens": 0, "level": level, "marks": marks, "seconds": seconds]
        let said = "حُفظ للمراجعة " + counted(marks.count, "موضعٌ واحد", "موضعان", "مواضع", "موضعاً")
        Task { do { try await session.command("savePractice", [draft]); session.say(said) } catch { session.say(error.localizedDescription) } }
    }
}

/// One page and its neighbours, only to be read; a verse that was looked for stands under the soft wash until its page is left.
struct PageScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var letters
    let page: Int
    var spot: Int? = nil
    @Environment(\.dismiss) private var dismiss
    @State private var shown = 0; @State private var left = false; @State private var full = false
    private var sought: Int? { left ? nil : spot }
    var body: some View {
        VStack(spacing: 0) {
            SlimTop(title: "صفحة \(ar(max(1, shown)))", back: { dismiss() }) { RoundTool(icon: "arrow.up.left.and.arrow.down.right", label: "ملء الشاشة", lit: false) { full = true } }
            pages
        }
            .background(p.paper).toolbar(.hidden, for: .navigationBar).background { SwipeBack() }
            .onAppear { if shown == 0 { shown = min(604, max(1, page)) } }
            .onChange(of: shown) { _, value in if value != page { left = true } }
            .fullScreenCover(isPresented: $full) { FullMushaf(page: max(1, shown), spot: sought) { last in shown = last }.dynamicTypeSize(letters).environmentObject(session).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft) }
    }
    private var pages: some View {
        Group { if shown > 0 { TabView(selection: $shown) { ForEach(1...604, id: \.self) { n in PageView(number: n, mark: { key in sought != nil && codeOf(key) == sought ? WordMark(focus: true) : nil }).tag(n) } }.tabViewStyle(.page(indexDisplayMode: .never)) } else { Color.clear } }
    }
}

/* ——— The guided wird ——— */
struct WirdScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    let action: J
    @State private var step = 0; @State private var veil = 1; @State private var listens = 0; @State private var revealed: Set<Int> = []; @State private var codes: [Int] = []; @State private var page = 0; @State private var began = Date()
    @StateObject private var player = AyahPlayer()
    var body: some View {
        let from = action.i("from") ?? 0, to = action.i("to") ?? 0, first = action.i("page") ?? 1, last = action.i("lastPage") ?? first
        let span: [String: Any] = ["kind": "quran", "from": from, "to": to]
        let titles: [String] = [girl ? "استمعي إلى القارئ، وردّدي معه." : "استمع إلى القارئ، وردّد معه.", girl ? "كرّري، والكلمات تختفي." : "كرّر، والكلمات تختفي.", girl ? "سمّعي، ثم اكشفي كلّ آيةٍ بلمسة." : "سمّع، ثم اكشف كلّ آيةٍ بلمسة."]
        VStack(spacing: 0) {
            SlimTop(title: action.s("label") ?? "", back: { dismiss() }) { StepDots(now: step, names: names) { step = $0 } }
            TabView(selection: $page) { ForEach(first...last, id: \.self) { n in leaf(n, from, to) } }.tabViewStyle(.page(indexDisplayMode: .never))
            FootSheet {
                Said(player.failed && step == 0 ? (girl ? "تعذّر الاستماع. تأكّدي من الشبكة ثم أعيدي." : "تعذّر الاستماع. تأكّد من الشبكة ثم أعد.") : titles[step], 15, 24, .medium).foregroundStyle(p.muted).multilineTextAlignment(.center).padding(.bottom, 10)
                deed(span)
            }
        }
        .background(p.sheet).toolbar(.hidden, for: .navigationBar).background { SwipeBack() }
        .task { step = action.i("step") ?? 0; page = first; await gather(first, last, from, to) }
        .onChange(of: player.active) { _, key in follow(key, first, last) }
        .onDisappear { player.stop() }
    }
    /// Without its ayahs no step can be finished: they are asked for again until they come, and it is said once.
    private func gather(_ first: Int, _ last: Int, _ from: Int, _ to: Int) async {
        for turn in 0..<60 {
            var all: [Int] = [], missing = false
            for n in first...last { if let loaded = try? await MushafStore.shared.load(n) { all += loaded.words.compactMap { $0.key.map(codeOf) } } else { missing = true } }
            if Task.isCancelled { return }
            if !missing { var seen = Set<Int>(); codes = all.filter { (from...to).contains($0) && seen.insert($0).inserted }; return }
            if turn == 0 { session.say(speak("تعذّر تحميل الصفحة؛ تأكّد من الاتصال.", "تعذّر تحميل الصفحة؛ تأكّدي من الاتصال.")) }
            try? await Task.sleep(nanoseconds: 4_000_000_000)
            if Task.isCancelled { return }
        }
    }
    private var girl: Bool { action.b("girl") }
    private var names: [String] { girl ? ["استمعي", "كرّري", "سمّعي"] : ["استمع", "كرّر", "سمّع"] }
    private func leaf(_ n: Int, _ from: Int, _ to: Int) -> some View {
        PageView(number: n, mark: { key in
            let code = codeOf(key), inside = (from...to).contains(code)
            let hidden: Bool = inside && ((step == 1 && veiled(key, veil)) || (step == 2 && !revealed.contains(code)))
            return WordMark(hidden: hidden, active: player.active == key, focus: inside)
        }, onWord: { word, _ in
            guard step == 2, word.isWord, let key = word.key else { return }
            let code = codeOf(key)
            if (from...to).contains(code) { revealed.insert(code) }
        }, plain: true).tag(n)
    }
    /// The one deed of the step, and under it the way to the next.
    @ViewBuilder private func deed(_ span: [String: Any]) -> some View {
        switch step {
        case 0:
            WideGo(label: player.playing ? (girl ? "أوقفي القارئ" : "أوقف القارئ") : girl ? "شغّلي بصوت القارئ ثلاث مرّات" : "شغّل بصوت القارئ ثلاث مرّات", icon: player.playing ? "stop.fill" : symbol("listen")) { listen() }
            QuietLine(label: "التالي: " + names[1]) { player.stop(); advance(1, span) }
        case 1:
            // Once all of it is hidden there is only the next step to do.
            if veil < 3 { WideGo(label: girl ? "أخفي أكثر" : "أخفِ أكثر", icon: "eye.slash") { veil += 1 }; QuietLine(label: "التالي: " + names[2]) { advance(2, span) } }
            else { WideGo(label: "التالي: " + names[2], icon: symbol("mic")) { advance(2, span) }; QuietLine(label: girl ? "أظهري بعضها" : "أظهر بعضها") { veil = 1 } }
        default:
            let complete: Bool = !codes.isEmpty && revealed.count >= codes.count, reveal: String = girl ? "اكشفي الآيات" : "اكشف الآيات"
            WideGo(label: complete ? (girl ? "أتممتِ، بارك الله فيكِ" : "أتممت، بارك الله فيك") : "\(reveal): \(ar(revealed.count)) من \(ar(codes.count))", icon: complete ? "checkmark" : nil, enabled: complete) { finish(span, girl) }.padding(.bottom, 10)
        }
    }
    private func listen() {
        if player.playing { player.stop() } else if codes.isEmpty { session.say("لم تصل الآيات بعد؛ يلزمها اتصالٌ بالشبكة.") }
        else { Task { await player.play(reciter: action.i("reciter") ?? 6, codes: codes, rounds: 3) { listens += 3 } } }
    }
    /// The page turns with the reciter.
    private func follow(_ key: String?, _ first: Int, _ last: Int) {
        guard let key else { return }
        for n in first...last where n != page { if MushafStore.shared.cached(n)?.words.contains(where: { $0.key == key }) == true { withAnimation { page = n } } }
    }
    private func advance(_ value: Int, _ span: [String: Any]) { step = value; ReadDays.shared.add(); Task { try? await session.command("setPracticeStep", [action.s("studentId") ?? "", span, value]) } }
    private func finish(_ span: [String: Any], _ girl: Bool) {
        let draft: [String: Any] = ["studentId": action.s("studentId") ?? "", "kind": "guided", "span": span, "listens": listens, "level": 3, "marks": [Any](), "seconds": Int(Date().timeIntervalSince(began))]
        Task { do { try await session.command("savePractice", [draft]); session.say(girl ? "أنتِ مستعدّة للحلقة" : "أنت مستعدّ للحلقة"); ReadDays.shared.add(); UINotificationFeedbackGenerator().notificationOccurred(.success) } catch { session.say(error.localizedDescription) }; dismiss() }
    }
}

/// The three steps on their thread: what is done can be gone back to.
private struct StepDots: View {
    @Environment(\.palette) private var p
    let now: Int; let names: [String]; let pick: (Int) -> Void
    private let icons: [String] = ["listen", "repeat", "mic"]
    var body: some View {
        HStack(spacing: 0) {
            ForEach(0..<3, id: \.self) { n in
                if n > 0 { Capsule().fill(n <= now ? Brand.green : p.accentSoft).frame(width: 14, height: 3) }
                Button { UISelectionFeedbackGenerator().selectionChanged(); pick(n) } label: { dot(n).frame(width: 36, height: 44).contentShape(Rectangle()) }
                    .buttonStyle(Press()).disabled(n > now).accessibilityLabel(names[n] + (n < now ? "، تمّت" : n == now ? "، الآن" : "")).accessibilityIdentifier("step-\(n + 1)")
            }
        }
    }
    private func dot(_ n: Int) -> some View {
        let fill: Color = n < now ? Brand.green : n == now ? Brand.blue : p.accentSoft, ink: Color = n < now ? Brand.navy : n == now ? .white : p.muted
        return Image(systemName: n < now ? "checkmark" : symbol(icons[n])).font(.system(size: 14, weight: .semibold)).foregroundStyle(ink).frame(width: 32, height: 32).background(fill, in: Circle())
    }
}

/* ——— Hearing a recitation ——— */
/// A recitation that was marked and is not saved, as the phone keeps it: for half a day, and only for the same portion of the
/// same student. A call, or the phone closing the app, loses none of it.
@MainActor enum Drafts {
    private static let lasts: Double = 12 * 3600
    static func place(_ target: J) -> String {
        let span: Data? = try? JSONSerialization.data(withJSONObject: target.o("span")?.raw ?? [:], options: .sortedKeys)
        return "recite:" + [target.s("studentId") ?? "", target.s("portionType") ?? "", target.s("kind") ?? "", span.flatMap { String(data: $0, encoding: .utf8) } ?? ""].joined(separator: ":")
    }
    static func read(_ place: String) -> (marks: [[String: Any]], note: String)? {
        guard let data = UserDefaults.standard.data(forKey: place), let kept = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any], let at = kept["at"] as? Double else { return nil }
        let age: Double = Date().timeIntervalSince1970 - at
        guard age >= 0 && age <= lasts else { drop(place); return nil }
        return (kept["marks"] as? [[String: Any]] ?? [], kept["note"] as? String ?? "")
    }
    static func keep(_ place: String, _ marks: [[String: Any]], _ note: String) {
        if marks.isEmpty && note.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { drop(place); return }
        let draft: [String: Any] = ["marks": marks, "note": note, "at": Date().timeIntervalSince1970]
        if let data = try? JSONSerialization.data(withJSONObject: draft) { UserDefaults.standard.set(data, forKey: place) }
    }
    static func drop(_ place: String) { UserDefaults.standard.removeObject(forKey: place) }
    nonisolated static func forget() { for key in UserDefaults.standard.dictionaryRepresentation().keys where key.hasPrefix("recite:") { UserDefaults.standard.removeObject(forKey: key) } }
}
struct ReciteScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    let target: J
    @State private var marks: [String: [String: Any]] = [:]; @State private var note = ""; @State private var saving = false; @State private var page = 0; @State private var began = Date()
    @State private var leaving = false; @State private var noting = false; @State private var restored = false
    @FocusState private var writing: Bool
    private var unsaved: Bool { !marks.isEmpty || !note.isEmpty }
    var body: some View {
        let span = target.o("span")!, isMatn = span.s("kind") == "matn"
        let kinds = (session.shell?.a("marks") ?? []).filter { let s = $0.s("scope"); return s == nil || s == (isMatn ? "mutun" : "quran") }
        let tones = Dictionary(kinds.compactMap { k in k.s("id").map { ($0, k.s("tone")) } }, uniquingKeysWith: { a, _ in a })
        VStack(spacing: 0) {
            SlimTop(title: [target.s("studentName") ?? "", target.s("label") ?? ""].filter { !$0.isEmpty }.joined(separator: " · "), back: { if unsaved { leaving = true } else { dismiss() } }) { counted }
            if isMatn {
                ScrollView { VStack(alignment: .leading, spacing: 14) { ForEach(target.a("matn")) { line in Flow(spacing: 8) { ForEach(line.a("words")) { w in matnWord(w, tones, kinds) } } } }.padding(20) }
            } else {
                let first = target.i("page") ?? 1, last = target.i("lastPage") ?? first, from = span.i("from") ?? 0, to = span.i("to") ?? 0
                TabView(selection: $page) { ForEach(first...last, id: \.self) { n in PageView(number: n, mark: { key in WordMark(tone: (marks[key]?["kind"] as? String).flatMap { tones[$0] ?? nil }, focus: (from...to).contains(codeOf(key)), lined: true) }, onWord: { word, loaded in guard word.isWord, let key = word.key, (from...to).contains(codeOf(key)) else { return }; toggle(key, word.text ?? "", loaded.number, kinds) }, plain: true).tag(n) } }.tabViewStyle(.page(indexDisplayMode: .never)).onAppear { page = first }
            }
            FootSheet {
                Flow(spacing: 14) {
                    Said("المس الكلمة لتعليمها", 14, 22, .medium).foregroundStyle(p.muted).fixedSize()
                    ForEach(kinds) { k in HStack(spacing: 6) { Capsule().fill(toneColor(k.s("tone"), p.dark)).frame(width: 15, height: 4); Said(k.s("label") ?? "", 14, 22, .medium).foregroundStyle(p.head) }.fixedSize().accessibilityElement(children: .combine) }
                }.padding(.bottom, 10)
                if noting { noteField.padding(.bottom, 10) }
                HStack(spacing: 10) {
                    if !target.b("home") { noteButton }
                    WideGo(label: saving ? "لحظة…" : "سُمّع " + withMarks(marks.count), icon: saving ? nil : "checkmark", enabled: !saving) { save(span.raw) }
                }.padding(.bottom, 8)
            }
        }
        .background(p.sheet).toolbar(.hidden, for: .navigationBar)
        // Marks not yet saved are not dropped in silence.
        .background { SwipeBack(allowed: !unsaved) }
        .onAppear(perform: restore)
        .onChange(of: stamp) { _, _ in if restored { Drafts.keep(place, Array(marks.values), note) } }
        .alert("الخروج بلا حفظ؟", isPresented: $leaving) { Button("اخرج", role: .destructive) { restored = false; Drafts.drop(place); dismiss() }; Button("أكمل التسميع", role: .cancel) {} } message: { Text("ما علّمته على هذا التسميع لم يُحفظ بعد.") }
    }
    private var place: String { Drafts.place(target) }
    /// All that is marked and written, as one word: when it changes, it is kept.
    private var stamp: String { marks.map { $0.key + ($0.value["kind"] as? String ?? "") }.sorted().joined(separator: "|") + "#" + note }
    private func restore() {
        if restored { return }
        restored = true
        guard let kept = Drafts.read(place) else { return }
        for mark in kept.marks { if let key = mark["key"] as? String { marks[key] = mark } }
        note = kept.note
        session.say("أُعيد ما لم يُحفظ من هذا التسميع")
    }
    @ViewBuilder private var counted: some View {
        if !marks.isEmpty { Text(marksSaid(marks.count)).font(.plex(14, .semibold)).foregroundStyle(p.head).lineLimit(1).padding(.horizontal, 14).frame(height: 40).background(p.tint, in: Capsule()).fixedSize() }
    }
    private func matnWord(_ w: J, _ tones: [String: String?], _ kinds: [J]) -> some View {
        let key: String = w.s("key") ?? "", tone: String? = (marks[key]?["kind"] as? String).flatMap { tones[$0] ?? nil }, marked: Bool = marks[key] != nil
        return Text(w.s("text") ?? "").font(.custom("KFGQPCHAFSUthmanicScript-Regula", size: 24)).foregroundStyle(p.ink).padding(.horizontal, 3).padding(.bottom, 5)
            .overlay(alignment: .bottom) { if marked { Capsule().fill(toneColor(tone, p.dark)).frame(height: 4) } }.contentShape(Rectangle()).onTapGesture { toggle(key, w.s("text") ?? "", nil, kinds) }
    }
    private var noteButton: some View {
        Button {
            withAnimation(.easeOut(duration: 0.2)) { noting.toggle() }
            // The field takes the keyboard once it is there.
            if noting { Task { try? await Task.sleep(nanoseconds: 150_000_000); writing = true } } else { writing = false }
        } label: {
            Image(systemName: symbol("edit")).font(.system(size: 20, weight: .medium)).foregroundStyle(p.accent).frame(width: 56, height: 56).background(p.tint, in: Circle())
                .overlay(alignment: .topTrailing) { if !note.isEmpty { Circle().fill(Brand.green).frame(width: 12, height: 12).overlay { Circle().stroke(p.sheet, lineWidth: 2) }.padding(5) } }.contentShape(Circle())
        }.buttonStyle(Press()).accessibilityLabel(note.isEmpty ? "ملاحظة" : "ملاحظة، كُتبت").accessibilityIdentifier("note")
    }
    private var noteField: some View {
        TextField("ملاحظة (اختياري)", text: $note, prompt: Text("ملاحظة (اختياري)").foregroundStyle(p.muted), axis: .vertical).lineLimit(1...4).font(.plex(16)).foregroundStyle(p.head).focused($writing)
            .padding(.horizontal, 18).padding(.vertical, 13).background(p.tint, in: RoundedRectangle(cornerRadius: 25, style: .continuous))
    }
    private func toggle(_ key: String, _ text: String, _ page: Int?, _ kinds: [J]) {
        UISelectionFeedbackGenerator().selectionChanged()
        let at = kinds.firstIndex { $0.s("id") == marks[key]?["kind"] as? String }
        let next = at.map { $0 + 1 } ?? 0
        if next >= kinds.count { marks[key] = nil; return }
        var mark: [String: Any] = ["key": key, "kind": kinds[next].s("id") ?? "", "text": text]
        if let page { mark["page"] = page }
        marks[key] = mark
    }
    private func save(_ span: [String: Any]) {
        saving = true
        Task {
            var words = target.a("matn").reduce(0) { $0 + $1.a("words").count }
            if (span["kind"] as? String) == "quran", let from = span["from"] as? NSNumber, let to = span["to"] as? NSNumber {
                words = 0; let first = target.i("page") ?? 1
                var whole = true
                for n in first...(target.i("lastPage") ?? first) {
                    if let loaded = try? await MushafStore.shared.load(n) { words += loaded.words.filter { (from.intValue...to.intValue).contains(codeOf($0.key!)) }.count } else { whole = false }
                }
                // A page of it that was never opened, and no network to bring it: its words are counted in the book the phone has.
                if !whole { words = max(words, Seeker.words(from: from.intValue, to: to.intValue)) }
            }
            do {
                if target.b("home") {
                    var counts: [String: Int] = [:]; for m in marks.values { counts[m["kind"] as? String ?? "", default: 0] += 1 }
                    try await session.command("homeCheck", [["studentId": target.s("studentId") ?? "", "by": target.s("by") ?? "", "span": span, "marks": counts, "words": words] as [String: Any]])
                } else {
                    var draft: [String: Any] = ["studentId": target.s("studentId") ?? "", "type": target.s("portionType") ?? "hifz", "span": span, "marks": Array(marks.values), "words": words, "seconds": Int(Date().timeIntervalSince(began)), "by": target.s("by") ?? ""]
                    if let kind = target.s("kind") { draft["kind"] = kind }
                    if target.b("far") { draft["far"] = true }
                    if !note.isEmpty { draft["note"] = note }
                    try await session.command("recite", [draft])
                }
                restored = false; Drafts.drop(place)
                session.say(marks.isEmpty ? "حُفظ التسميع بلا علامة، ما شاء الله" : "حُفظ التسميع")
                dismiss()
            } catch { session.say(error.localizedDescription); saving = false; if (error as? ApiError)?.code == "queued" { restored = false; Drafts.drop(place); dismiss() } }
        }
    }
}

/// A label whose picture follows its words.
struct TrailingIcon: LabelStyle { func makeBody(configuration: Configuration) -> some View { HStack(spacing: 5) { configuration.title; configuration.icon.imageScale(.small) } } }
