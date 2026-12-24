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
    private func fetchPage(_ number: Int) async throws -> Page {
        let file = dir.appendingPathComponent(pad(number) + ".json")
        try await fetch("/data/nashie/mushaf/\(pad(number)).json", to: file)
        let root = try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as? [String: Any] ?? [:]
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
func marksSaid(_ n: Int) -> String { n == 1 ? "علامة واحدة" : n == 2 ? "علامتان" : (3...10).contains(n % 100) ? "\(ar(n)) علامات" : "\(ar(n)) علامة" }

/// Where a word that carries a wash stands. All of them are painted under the whole page before any letter, so that a wash never pales the tails of the line above.
struct WashSpot { let line: Int; let focus: Bool; let color: Color?; let at: Anchor<CGRect> }
struct WashKey: PreferenceKey {
    static let defaultValue: [WashSpot] = []
    static func reduce(value: inout [WashSpot], nextValue: () -> [WashSpot]) { value += nextValue() }
}

struct WordMark { var tone: String? = nil; var hidden = false; var active = false; var focus = false }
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
    @State private var page: Page?; @State private var failed = false; @State private var bsml: String?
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
                                    else { Text("سورة \(surahNames[n - 1])").font(.plex(min(17, rowHeight * 0.5), .bold)).foregroundStyle(p.ink).frame(maxWidth: .infinity, maxHeight: rowHeight * 0.86).overlay(RoundedRectangle(cornerRadius: 8, style: .continuous).stroke(p.accent, lineWidth: 1.4)) }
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
                } else if failed { Text("تعذّر تحميل الصفحة؛ تأكّد من الاتصال.").foregroundStyle(p.muted).frame(maxWidth: .infinity, maxHeight: .infinity) }
                else { ProgressView().tint(p.accent).frame(maxWidth: .infinity, maxHeight: .infinity) }
            }
        }
        .padding(.horizontal, 10).padding(.vertical, 6)
        .background(p.dark ? p.card : Color(hex: 0xFFFBF2))
        .task(id: number) { do { page = try await MushafStore.shared.load(number); bsml = try await MushafStore.shared.font("bsml") } catch { failed = true } }
    }
    private func inkOf(_ state: WordMark?) -> Color {
        guard let state else { return p.ink }
        if state.hidden { return .clear }
        if state.active { return .white }
        if state.tone != nil { return toneColor(state.tone, p.dark) }
        return p.ink
    }
    private func washOf(_ state: WordMark?) -> Color? {
        guard let state else { return nil }
        if state.hidden { return p.accentSoft }
        if state.active { return Brand.blue }
        if state.tone != nil { return toneColor(state.tone, p.dark).opacity(0.16) }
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
                guard let color = spot.color else { continue }
                context.fill(Path(roundedRect: CGRect(x: box.minX + 0.5, y: box.midY - row / 2 + 1, width: box.width - 1, height: row - 2), cornerRadius: 6), with: .color(color))
            }
        }.allowsHitTesting(false).accessibilityHidden(true)
    }
    @ViewBuilder private func wordView(_ word: Word, line: Int, page: Page, size: CGFloat) -> some View {
        let state = word.key.flatMap(mark)
        Text(word.glyph).font(.custom(page.fontName, fixedSize: size)).fixedSize()
            .foregroundStyle(inkOf(state))
            .anchorPreference(key: WashKey.self, value: .bounds) { at in let color = washOf(state), focus = state?.focus == true; return color == nil && !focus ? [] : [WashSpot(line: line, focus: focus, color: color, at: at)] }
            .contentShape(Rectangle())
            .onTapGesture { onWord?(word, page) }
            .environment(\.layoutDirection, .leftToRight)
    }
}

/* ——— Listening ——— */
struct Timing { let from, to: Double; let words: [(Int, Double, Double)] }
@MainActor final class AyahPlayer: ObservableObject {
    @Published var active: String?; @Published var playing = false; @Published var loading = false; @Published var failed = false
    private let player = AVPlayer()
    private var cache: [String: (URL, [Int: Timing])] = [:]
    private func source(_ reciter: Int, _ surah: Int) async throws -> (URL, [Int: Timing]) {
        if let hit = cache["\(reciter):\(surah)"] { return hit }
        let (data, _) = try await URLSession.shared.data(from: URL(string: "https://api.qurancdn.com/api/qdc/audio/reciters/\(reciter)/audio_files?chapter=\(surah)&segments=true")!)
        guard let root = try JSONSerialization.jsonObject(with: data) as? [String: Any], let file = (root["audio_files"] as? [[String: Any]])?.first, let url = URL(string: file["audio_url"] as? String ?? "") else { throw URLError(.badServerResponse) }
        var ayahs: [Int: Timing] = [:]
        for t in file["verse_timings"] as? [[String: Any]] ?? [] {
            guard let key = t["verse_key"] as? String, let ayah = Int(key.split(separator: ":")[1]) else { continue }
            let segments = (t["segments"] as? [[NSNumber]] ?? []).filter { $0.count >= 3 }.map { ($0[0].intValue, $0[1].doubleValue, $0[2].doubleValue) }
            ayahs[ayah] = Timing(from: (t["timestamp_from"] as? NSNumber)?.doubleValue ?? 0, to: (t["timestamp_to"] as? NSNumber)?.doubleValue ?? 0, words: segments)
        }
        cache["\(reciter):\(surah)"] = (url, ayahs)
        return (url, ayahs)
    }
    func play(reciter: Int, codes: [Int], rounds: Int, done: @escaping () -> Void = {}) async {
        try? AVAudioSession.sharedInstance().setCategory(.playback); try? AVAudioSession.sharedInstance().setActive(true)
        playing = true; failed = false
        defer { loading = false; playing = false; active = nil; player.pause() }
        do {
            for code in codes where playing {
                let surah = code / 1000, ayah = code % 1000
                loading = true
                let (url, ayahs) = try await source(reciter, surah)
                guard let timing = ayahs[ayah] else { continue }
                if (player.currentItem?.asset as? AVURLAsset)?.url != url { player.replaceCurrentItem(with: AVPlayerItem(url: url)) }
                loading = false
                for _ in 0..<rounds where playing {
                    await player.seek(to: CMTime(seconds: timing.from / 1000, preferredTimescale: 1000), toleranceBefore: .zero, toleranceAfter: .zero)
                    player.play()
                    while playing && player.currentTime().seconds * 1000 < timing.to {
                        let now = player.currentTime().seconds * 1000
                        if let word = timing.words.first(where: { now >= $0.1 && now < $0.2 }) { active = "\(surah):\(ayah):\(word.0)" }
                        try await Task.sleep(nanoseconds: 40_000_000)
                    }
                    player.pause()
                    if playing && rounds > 1 { try await Task.sleep(nanoseconds: 700_000_000) }
                }
            }
            if playing { done() }
        } catch { failed = true }
    }
    func stop() { playing = false; player.pause() }
}

/* ——— «مصحفي» ——— */
struct MushafTab: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let ctx: J; let account: () -> Void
    @State private var page = 1; @State private var ready = false; @State private var past = true; @State private var tool = "none"; @State private var level = 1; @State private var rounds = 3; @State private var peeks: Set<String> = []; @State private var picking = false; @State private var started = Date()
    @State private var peekPage = 0; @State private var choosing = false; @State private var picked: Int?
    @State private var carry = false
    /// The bar follows the page: what it says of the surah and the juz is read once the page itself is here.
    @State private var here: Page?
    private var open: Page? { here?.number == page ? here : MushafStore.shared.cached(page) }
    private var surahHere: Int { open?.words.first?.key.map { codeOf($0) / 1000 - 1 } ?? surahAt(page) }
    private var pageLine: String { "صفحة \(ar(page))" + (open.map { " · الجزء \(ar($0.juz))" } ?? "") }
    private var reciter: Int { picked ?? ctx.i("reciter") ?? 6 }
    private var reciterName: String? { ctx.a("reciters").first { $0.i("id") == reciter }?.s("name") }
    private var listenHint: String { if player.failed { return "تعذّر الاستماع" }; if player.loading { return "لحظة…" }; return ctx.b("girl") ? "اضغطي آيةً لتسمعيها" : "اضغط آيةً لتسمعها" }
    private func choose(_ id: Int) {
        player.stop(); picked = id
        guard let student = ctx.s("studentId") else { return }
        Task { do { try await session.command("chooseReciter", [student, id]) } catch { session.say(error.localizedDescription) } }
    }
    @StateObject private var player = AyahPlayer()
    var body: some View {
        let girl = ctx.b("girl")
        let tone = Dictionary(ctx.a("marked").compactMap { m in m.s("key").map { ($0, m.s("tone")) } }, uniquingKeysWith: { a, _ in a })
        let own = Set(ctx.strings("self"))
        VStack(spacing: 0) {
            // The surah itself is the screen's title: one bar, and the rest is the page's.
            HStack(spacing: 8) {
                Button { picking = true } label: { VStack(alignment: .leading, spacing: 0) { Label("سورة \(surahNames[surahHere])", systemImage: "chevron.down").labelStyle(TrailingIcon()).font(.headline2).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.7); Text(pageLine).font(.small).foregroundStyle(p.muted) } }.buttonStyle(Press())
                Spacer()
                if let planned = ctx.o("planned"), let target = planned.i("page") { Chip(label: "وِرد اليوم", selected: false, tone: "green") { withAnimation { page = target } } }
                Chip(label: "المواضع", selected: past) { past.toggle() }
                Button(action: account) { Image(systemName: "person").font(.system(size: 18, weight: .medium)).foregroundStyle(p.accent).frame(width: 44, height: 44).background(p.card, in: Circle()).overlay(Circle().stroke(p.line.opacity(0.7))) }.buttonStyle(Press()).accessibilityLabel("الحساب").accessibilityIdentifier("account")
            }.padding(.leading, 20).padding(.trailing, 14).padding(.vertical, 8)
            if ready {
                TabView(selection: $page) { ForEach(1...604, id: \.self) { n in PageView(number: n, mark: { key in WordMark(tone: past && tool != "test" ? tone[key] ?? nil : nil, hidden: tool == "test" && veiled(key, level) && !peeks.contains(key), active: player.active == key, focus: past && tool != "test" && own.contains(key)) }, onWord: handler).tag(n) } }.tabViewStyle(.page(indexDisplayMode: .never))
            } else { Color.clear }
            if tool == "listen" {
                HStack { Button { toggleListen() } label: { Image(systemName: player.playing ? "pause.fill" : "play.fill").foregroundStyle(p.accent).frame(width: 40, height: 40) }; Button { choosing = true } label: { VStack(alignment: .leading, spacing: 1) { if let name = reciterName { Text(name).font(.titleS).foregroundStyle(p.accent).lineLimit(1) }; Text(listenHint).font(.small).foregroundStyle(p.muted) } }.disabled(ctx.a("reciters").count < 2); Spacer(); ForEach([1, 3, 5], id: \.self) { n in Chip(label: "×\(ar(n))", selected: rounds == n) { rounds = n } } }.padding(.horizontal, 10).padding(.vertical, 3).background(p.tint)
            } else if tool == "test" {
                HStack { Text(girl ? "اقرئي من حفظكِ" : "اقرأ من حفظك").font(.small).foregroundStyle(p.muted); Spacer(); ForEach([(1, "قليل"), (2, "كثير"), (3, "الكلّ")], id: \.0) { n, l in Chip(label: l, selected: level == n) { level = n } } }.padding(.horizontal, 10).padding(.vertical, 6).background(p.tint)
            }
            HStack(spacing: 8) {
                BrandButton(label: girl ? "استمعي" : "استمع", icon: "listen", style: tool == "listen" ? "primary" : "soft") { flush(); player.stop(); tool = tool == "listen" ? "none" : "listen" }
                BrandButton(label: girl ? "اختبري نفسكِ" : "اختبر نفسك", icon: "mic", style: tool == "test" ? "primary" : "soft") { flush(); player.stop(); tool = tool == "test" ? "none" : "test" }
            }.padding(.horizontal, 12).padding(.vertical, 6)
        }
        .task(id: page) { if ready, let loaded = try? await MushafStore.shared.load(page), !Task.isCancelled { here = loaded } }
        .onAppear { if !ready { page = ctx.i("page") ?? 1; ready = true } }
        .onChange(of: page) { _, value in flush(); if carry { carry = false; Task { if let loaded = try? await MushafStore.shared.load(value) { await listen(orderedCodes(loaded)) } } } else { player.stop() }; Task { for near in [value + 1, value - 1, value + 2] where (1...604).contains(near) { _ = try? await MushafStore.shared.load(near) } } }
        .onDisappear { flush(); player.stop() }
        .confirmationDialog("القارئ", isPresented: $choosing, titleVisibility: .visible) { ForEach(ctx.a("reciters")) { r in Button([r.s("name"), r.s("style")].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · ")) { if let id = r.i("id") { choose(id) } } } }
        .sheet(isPresented: $picking) { MushafIndex { chosen in picking = false; page = chosen }.environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationCornerRadius(26) }
    }
    private var handler: ((Word, Page) -> Void)? {
        if tool == "listen" { return { word, page in guard word.isWord, let key = word.key else { return }; let codes = orderedCodes(page); let start = codes.firstIndex(of: codeOf(key)) ?? 0; player.stop(); Task { try? await Task.sleep(nanoseconds: 60_000_000); await listen(Array(codes[start...])) } } }
        if tool == "test" { return { word, page in if let key = word.key, veiled(key, level) { peekPage = page.number; peeks.insert(key) } } }
        return nil
    }
    /// The reciter goes on to the next page by himself; a page turned by hand stops him.
    private func listen(_ codes: [Int]) async {
        var finished = false
        await player.play(reciter: reciter, codes: codes, rounds: rounds) { finished = true }
        if finished && page < 604 && tool == "listen" { carry = true; withAnimation { page += 1 } }
    }
    private func orderedCodes(_ page: Page) -> [Int] { var seen = Set<Int>(); return page.words.compactMap { $0.key.map(codeOf) }.filter { seen.insert($0).inserted } }
    private func toggleListen() { if player.playing { player.stop() } else if let cached = MushafStore.shared.cached(page) { Task { await listen(orderedCodes(cached)) } } }
    private func flush() {
        defer { peeks = []; started = Date() }
        guard let student = ctx.s("studentId"), !peeks.isEmpty, let cached = MushafStore.shared.cached(peekPage) else { return }  // The page they were uncovered on, which may already have been turned.
        let marks: [[String: Any]] = cached.words.filter { $0.key != nil && peeks.contains($0.key!) }.map { ["key": $0.key!, "kind": "peek", "text": $0.text ?? "", "page": peekPage] }
        let codes = cached.words.compactMap { $0.key.map(codeOf) }
        guard !marks.isEmpty, let low = codes.min(), let high = codes.max() else { return }
        let seconds = Int(Date().timeIntervalSince(started))
        let draft: [String: Any] = ["studentId": student, "kind": "test", "span": ["kind": "quran", "from": low, "to": high] as [String: Any], "listens": 0, "level": level, "marks": marks, "seconds": seconds]
        Task { try? await session.command("savePractice", [draft]); session.say("حُفظت \(ar(marks.count)) مواضع للمراجعة") }
    }
}

/// One page and its neighbours, only to be read.
struct PageScreen: View {
    @Environment(\.palette) private var p
    let page: Int
    @State private var shown = 0
    var body: some View {
        Group { if shown > 0 { TabView(selection: $shown) { ForEach(1...604, id: \.self) { n in PageView(number: n, mark: { _ in nil }).tag(n) } }.tabViewStyle(.page(indexDisplayMode: .never)) } else { Color.clear } }
            .background(p.paper).navigationTitle("صفحة \(ar(max(1, shown)))").navigationBarTitleDisplayMode(.inline)
            .onAppear { if shown == 0 { shown = min(604, max(1, page)) } }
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
        let from = action.i("from") ?? 0, to = action.i("to") ?? 0, first = action.i("page") ?? 1, last = action.i("lastPage") ?? first, girl = action.b("girl")
        let span: [String: Any] = ["kind": "quran", "from": from, "to": to]
        let titles = [girl ? "استمعي إلى القارئ" : "استمع إلى القارئ", girl ? "كرّري، والكلمات تختفي" : "كرّر، والكلمات تختفي", girl ? "سمّعي، ثم اكشفي كلّ آية" : "سمّع، ثم اكشف كلّ آية"]
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 6) { ForEach(0..<3, id: \.self) { i in Chip(label: ["استمع", "كرّر", "سمّع"][i], selected: step == i, tone: i < step ? "green" : nil) { if i <= step { step = i } } } }.padding(.horizontal, 14)
            Text(titles[step]).font(.titleS).foregroundStyle(p.ink).padding(.horizontal, 18).padding(.vertical, 6)
            TabView(selection: $page) { ForEach(first...last, id: \.self) { n in PageView(number: n, mark: { key in let code = codeOf(key), inside = (from...to).contains(code); return WordMark(hidden: inside && ((step == 1 && veiled(key, veil)) || (step == 2 && !revealed.contains(code))), active: player.active == key, focus: inside) }, onWord: { word, _ in if step == 2, word.isWord, let key = word.key { let code = codeOf(key); if (from...to).contains(code) { revealed.insert(code) } } }).tag(n) } }.tabViewStyle(.page(indexDisplayMode: .never))
            VStack(spacing: 8) {
                if step == 0 {
                    BrandButton(label: player.playing ? "إيقاف" : girl ? "شغّلي بصوت القارئ ثلاث مرّات" : "شغّل بصوت القارئ ثلاث مرّات", icon: "listen") { if player.playing { player.stop() } else { Task { await player.play(reciter: action.i("reciter") ?? 6, codes: codes, rounds: 3) { listens += 3 } } } }
                    BrandButton(label: "التالي: كرّر", style: "soft") { player.stop(); advance(1, span) }
                } else if step == 1 {
                    HStack(spacing: 8) { BrandButton(label: veil < 3 ? "أخفِ أكثر" : "مخفيّةٌ كلّها", style: "soft", enabled: veil < 3) { veil += 1 }; BrandButton(label: "التالي: سمّع") { advance(2, span) } }
                } else {
                    let complete = !codes.isEmpty && revealed.count >= codes.count
                    BrandButton(label: complete ? (girl ? "أتممتِ، بارك الله فيكِ" : "أتممت، بارك الله فيك") : "اكشف الآيات: \(ar(revealed.count))/\(ar(codes.count))", style: "green", enabled: complete) { finish(span, girl) }
                }
            }.padding(14)
        }
        .background(p.paper).navigationTitle(action.s("label") ?? "").navigationBarTitleDisplayMode(.inline)
        .task { step = action.i("step") ?? 0; page = first; var all: [Int] = []; for n in first...last { if let loaded = try? await MushafStore.shared.load(n) { all += loaded.words.compactMap { $0.key.map(codeOf) } } }; var seen = Set<Int>(); codes = all.filter { (from...to).contains($0) && seen.insert($0).inserted } }
        .onChange(of: player.active) { _, key in follow(key, first, last) }
        .onDisappear { player.stop() }
    }
    /// The page turns with the reciter.
    private func follow(_ key: String?, _ first: Int, _ last: Int) {
        guard let key else { return }
        for n in first...last where n != page { if MushafStore.shared.cached(n)?.words.contains(where: { $0.key == key }) == true { withAnimation { page = n } } }
    }
    private func advance(_ value: Int, _ span: [String: Any]) { step = value; Task { try? await session.command("setPracticeStep", [action.s("studentId") ?? "", span, value]) } }
    private func finish(_ span: [String: Any], _ girl: Bool) {
        let draft: [String: Any] = ["studentId": action.s("studentId") ?? "", "kind": "guided", "span": span, "listens": listens, "level": 3, "marks": [Any](), "seconds": Int(Date().timeIntervalSince(began))]
        Task { do { try await session.command("savePractice", [draft]); session.say(girl ? "أنتِ مستعدّة للحلقة" : "أنت مستعدّ للحلقة"); session.cheers += 1 } catch { session.say(error.localizedDescription) }; dismiss() }
    }
}

/* ——— Hearing a recitation ——— */
struct ReciteScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    let target: J
    @State private var marks: [String: [String: Any]] = [:]; @State private var note = ""; @State private var saving = false; @State private var page = 0; @State private var began = Date()
    @State private var leaving = false
    private var unsaved: Bool { !marks.isEmpty || !note.isEmpty }
    var body: some View {
        let span = target.o("span")!, isMatn = span.s("kind") == "matn"
        let kinds = (session.shell?.a("marks") ?? []).filter { let s = $0.s("scope"); return s == nil || s == (isMatn ? "mutun" : "quran") }
        let tones = Dictionary(kinds.compactMap { k in k.s("id").map { ($0, k.s("tone")) } }, uniquingKeysWith: { a, _ in a })
        VStack(spacing: 0) {
            Text("\(target.s("studentName") ?? ""): اضغط الكلمة لتعليمها").font(.small).foregroundStyle(p.muted).padding(.horizontal, 18)
            HStack(spacing: 10) { ForEach(kinds) { k in HStack(spacing: 4) { Circle().fill(toneColor(k.s("tone"), p.dark)).frame(width: 10, height: 10); Text(k.s("label") ?? "").font(.labelS).foregroundStyle(p.muted) } } }.padding(.vertical, 4)
            if isMatn {
                ScrollView { VStack(alignment: .leading, spacing: 14) { ForEach(target.a("matn")) { line in Flow(spacing: 8) { ForEach(line.a("words")) { w in
                    let key = w.s("key") ?? "", tone = (marks[key]?["kind"] as? String).flatMap { tones[$0] ?? nil }
                    Text(w.s("text") ?? "").font(.custom("KFGQPCHAFSUthmanicScript-Regula", size: 24)).foregroundStyle(tone != nil ? toneColor(tone, p.dark) : p.ink).padding(.horizontal, 4).background(tone != nil ? toneColor(tone, p.dark).opacity(0.16) : .clear, in: RoundedRectangle(cornerRadius: 8)).onTapGesture { toggle(key, w.s("text") ?? "", nil, kinds) }
                } } } }.padding(16) }
            } else {
                let first = target.i("page") ?? 1, last = target.i("lastPage") ?? first, from = span.i("from") ?? 0, to = span.i("to") ?? 0
                TabView(selection: $page) { ForEach(first...last, id: \.self) { n in PageView(number: n, mark: { key in WordMark(tone: (marks[key]?["kind"] as? String).flatMap { tones[$0] ?? nil }, focus: (from...to).contains(codeOf(key))) }, onWord: { word, loaded in guard word.isWord, let key = word.key, (from...to).contains(codeOf(key)) else { return }; toggle(key, word.text ?? "", loaded.number, kinds) }).tag(n) } }.tabViewStyle(.page(indexDisplayMode: .never)).onAppear { page = first }
            }
            VStack(spacing: 8) {
                if !target.b("home") { InputField(label: "ملاحظة (اختياري)", text: $note) }
                BrandButton(label: saving ? "لحظة…" : marks.isEmpty ? "سُمّع بلا علامة" : "احفظ (\(marksSaid(marks.count)))", style: "green", enabled: !saving) { save(span.raw) }
            }.padding(14)
        }.background(p.paper).navigationTitle(target.s("label") ?? "").navigationBarTitleDisplayMode(.inline)
        // Marks not yet saved are not dropped in silence.
        .navigationBarBackButtonHidden(unsaved)
        .toolbar { if unsaved { ToolbarItem(placement: .topBarLeading) { Button { leaving = true } label: { Image(systemName: "chevron.backward") }.accessibilityLabel("رجوع") } } }
        .alert("الخروج بلا حفظ؟", isPresented: $leaving) { Button("اخرج", role: .destructive) { dismiss() }; Button("أكمل التسميع", role: .cancel) {} } message: { Text("ما علّمته على هذا التسميع لم يُحفظ بعد.") }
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
                for n in first...(target.i("lastPage") ?? first) { if let loaded = try? await MushafStore.shared.load(n) { words += loaded.words.filter { (from.intValue...to.intValue).contains(codeOf($0.key!)) }.count } }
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
                session.say(marks.isEmpty ? "حُفظ التسميع بلا علامة، ما شاء الله" : "حُفظ التسميع")
                dismiss()
            } catch { session.say(error.localizedDescription); saving = false; if (error as? ApiError)?.code == "queued" { dismiss() } }
        }
    }
}

/// A label whose picture follows its words.
struct TrailingIcon: LabelStyle { func makeBody(configuration: Configuration) -> some View { HStack(spacing: 5) { configuration.title; configuration.icon.imageScale(.small) } } }
