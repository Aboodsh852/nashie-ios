import SwiftUI

// «ابحث في القرآن»: a word of a verse, or a place, found on the phone itself with no network (Resources/words.txt).

/// `from`...`to`: the words of the verse that were asked for, counted from one. `exact`: written the very same way; `near`: only like it.
struct Found: Identifiable { let code: Int, from: Int, to: Int, exact: Bool, near: Bool; var id: String { "\(code)-\(from)" } }
enum Seeker {
    /// Every verse in the mushaf's order, as surah * 1000 + ayah: the lines of the file are in that order.
    private static let codes: [Int] = ayahCounts.enumerated().flatMap { at, count in (1...count).map { (at + 1) * 1000 + $0 } }
    private static let book: [[[Substring]]] = {
        guard let url = Bundle.main.url(forResource: "words", withExtension: "txt"), let text = try? String(contentsOf: url, encoding: .utf8) else { return [] }
        return text.split(whereSeparator: \.isNewline).map { line in line.split(separator: " ").map { $0.split(separator: "|") } }
    }()
    /// How many words there are from one ayah to another, in the phone's own book of all the ayahs.
    static func words(from: Int, to: Int) -> Int {
        var sum: Int = 0
        for (at, code) in codes.enumerated() where code >= from && code <= to && at < book.count { sum += book[at].count }
        return sum
    }
    /// What is typed, folded as the words of the file were.
    static func fold(_ text: String) -> String {
        var out = ""
        for u in text.unicodeScalars {
            switch u.value {
            case 0x671, 0x623, 0x625, 0x622, 0x627: out.append("ا")
            case 0x649, 0x626: out.append("ي")
            case 0x624: out.append("و")
            case 0x629: out.append("ه")
            case 0x621, 0x640, 0x64B...0x65F, 0x670, 0x6D6...0x6ED: break
            case 0x628...0x64A: out.unicodeScalars.append(u)
            default: if let last = out.last, last != " " { out.append(" ") }
            }
        }
        return out.trimmingCharacters(in: .whitespaces)
    }
    private static func bone(_ text: String) -> String { text.filter { !"اوي".contains($0) } }
    /// As the mushaf prints it: «يا» and «ها» joined to what follows, one lam in «الّيل» and «الّذان».
    private static func printed(_ text: String) -> String {
        var out = fold(text).replacingOccurrences(of: "(^| )(يا|ها) (?=\\S)", with: "$1$2", options: .regularExpression)
        for (a, b) in [("الليل", "اليل"), ("اللذ", "الذ"), ("اللاتي", "الاتي"), ("اللايي", "الاي"), ("داوود", "داود")] { out = out.replacingOccurrences(of: a, with: b) }
        return out
    }
    /// Four words that the page prints as one stand as two in the file: what follows them is counted one less.
    private static let joined: [Int: Int] = [2181: 3, 8006: 4, 13037: 8, 37130: 3]
    /// `alts`: the word as typed, and without the seat of a hamza that the mushaf leaves out («شيئا»).
    private struct Asked { let text: String, alts: [String], bone: String, first: Bool, last: Bool }
    /// 2 the very word, 1 a part of it at the edge of what was asked, 0 the same letters spelled otherwise, -1 not it.
    private static func rank(_ word: [Substring], _ q: Asked) -> Int {
        for f in word { for z in q.alts where f == z { return 2 } }
        for f in word { for z in q.alts where z == q.text || z.count > 3 {
            if q.first && q.last { if z.count > 2 && f.contains(z) { return 1 } }
            else if q.first { if z.count > 1 && f.hasSuffix(z) { return 1 } }
            else if q.last { if f.hasPrefix(z) { return 1 } }
        } }
        if q.bone.count > 2 { for f in word where bone(String(f)) == q.bone { return 0 } }
        return -1
    }
    static func search(_ text: String, most: Int = 300) -> [Found] {
        let parts: [String] = printed(text).split(separator: " ").map(String.init), n = parts.count
        if n == 0 || parts.joined().count < 2 { return [] }
        let bare: String = text.replacingOccurrences(of: "(?<=[\\u0621-\\u065F])[أئؤ]", with: "", options: .regularExpression)
        var other: [String] = printed(bare).split(separator: " ").map(String.init)
        if other.count != n { other = parts }
        var q: [Asked] = [] // one step at a time: as one expression the compiler gives up on it
        for i in 0..<n {
            let mine: String = parts[i], bared: String = other[i]
            let alts: [String] = mine == bared ? [mine] : [mine, bared]
            q.append(Asked(text: mine, alts: alts, bone: bone(mine), first: i == 0, last: i == n - 1))
        }
        var out: [Found] = [], near: [Found] = []
        for (verse, words) in book.enumerated() where words.count >= n && verse < codes.count {
            for at in 0...(words.count - n) {
                var s = 2
                for i in 0..<n { s = min(s, rank(words[at + i], q[i])); if s < 0 { break } }
                if s < 0 { continue }
                let code = codes[verse], two = joined[code] ?? 999, a = at + 1, b = at + n
                let found = Found(code: code, from: a > two ? a - 1 : a, to: b > two ? b - 1 : b, exact: s == 2, near: s == 0)
                if s > 0 { out.append(found) } else { near.append(found) }
            }
            if out.count >= most * 4 { break }
        }
        let list: [Found] = out.isEmpty ? near : out.filter { $0.exact } + out.filter { !$0.exact }
        return Array(list.prefix(most))
    }
    /// Where each verse stands in the file.
    private static let rows: [Int: Int] = Dictionary(uniqueKeysWithValues: codes.enumerated().map { at, code in (code, at) })
    private static func holds(_ word: [Substring], _ asked: String?) -> Bool { guard let asked else { return false }; return word.contains { $0 == asked } }
    /// Every word that stands anywhere in the Quran where one was taken out, between the very same neighbours: two before it,
    /// one on each side, or two after it. None of them may be offered as a wrong answer.
    static func fitting(before: [String], after: [String]) -> Set<String> {
        let b1: String? = before.last, b2: String? = before.count > 1 ? before[before.count - 2] : nil
        let a1: String? = after.first, a2: String? = after.count > 1 ? after[1] : nil
        var out = Set<String>()
        func keep(_ word: [Substring]) { for form in word { out.insert(String(form)) } }
        for words in book {
            for at in words.indices {
                if holds(words[at], b1) {
                    if at > 0 && at + 1 < words.count && holds(words[at - 1], b2) { keep(words[at + 1]) }
                    if at + 2 < words.count && holds(words[at + 2], a1) { keep(words[at + 1]) }
                }
                if at > 0 && at + 1 < words.count && holds(words[at], a1) && holds(words[at + 1], a2) { keep(words[at - 1]) }
            }
        }
        return out
    }
    /// Whether the very same words are a verse in another place too: then what follows them is not one answer.
    static func repeated(_ code: Int) -> Bool {
        guard let at = rows[code], book.indices.contains(at) else { return true }
        let mine = book[at]
        return book.indices.contains { $0 != at && book[$0].count == mine.count && book[$0] == mine }
    }
    struct Place: Identifiable { let id: String, page: Int; var verse: Int? = nil }
    /// A place written instead of a word: «الكهف», «البقرة ٢٥٥», «٢:٢٥٥», «صفحة ٣٠٠», «جزء ٥».
    static func place(_ text: String) -> [Place] {
        var nums: [Int] = [], now = "", rest = ""
        for c in text + " " { if let d = c.wholeNumberValue, d < 10 { now += "\(d)" } else { if let n = Int(now) { nums.append(n) }; now = ""; rest.append(c) } }
        var w = fold(rest), out: [Place] = []
        if w.hasPrefix("سوره ") { w = String(w.dropFirst(5)) }
        for tail in [" الايه", " ايه"] where w.hasSuffix(tail) { w = String(w.dropLast(tail.count)) }
        func verse(_ s: Int, _ a: Int) { if (1...114).contains(s), a >= 1, a <= ayahCounts[s - 1] { out.append(Place(id: surahNames[s - 1] + "، الآية " + ar(a), page: pageOf(s * 1000 + a), verse: s * 1000 + a)) } }
        func page(_ n: Int?) { if let n, (1...604).contains(n) { out.append(Place(id: "صفحة " + ar(n), page: n)) } }
        func juz(_ n: Int?) { if let n, (1...30).contains(n) { out.append(Place(id: "الجزء " + ar(n), page: juzPages[n - 1])) } }
        if w.isEmpty { if nums.count == 2 { verse(nums[0], nums[1]) } else if nums.count == 1 { page(nums[0]); juz(nums[0]) } }
        else if w == "صفحه" { page(nums.first) } else if w == "جز" || w == "الجز" { juz(nums.first) }
        else {
            for (i, name) in surahNames.enumerated() {
                let f = fold(name), begun: Bool = nums.isEmpty && w.count > 2 && f.hasPrefix(w)
                if f == w || (w.count > 1 && f == "ال" + w) || begun { if let a = nums.first { verse(i + 1, a) } else { out.append(Place(id: "سورة " + name, page: surahPages[i])) } }
            }
        }
        return Array(out.prefix(4))
    }
}

extension Page {
    /// The words of these verses, each with the sign that closes its verse.
    func words(from: Int, to: Int) -> [Word] {
        let all: [Word] = lines.flatMap { (line: Line) -> [Word] in if case .words(let list, _) = line { return list }; return [] }
        return all.filter { word in guard let key = word.key else { return false }; let code = codeOf(key); return code >= from && code <= to }
    }
}
/// Words of the mushaf in its own letters, flowing line after line. A green line stands under those that were looked for, never on them.
struct VerseWords: View {
    @Environment(\.palette) private var p
    let words: [Word]; let font: String; var size: CGFloat = 26; var lit: Set<String> = []
    var body: some View {
        Flow(spacing: 5) { ForEach(words) { word in one(word) } }
            .environment(\.layoutDirection, .rightToLeft).frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityElement(children: .ignore).accessibilityLabel(words.compactMap(\.text).joined(separator: " "))
    }
    private func one(_ word: Word) -> some View {
        Text(word.glyph).font(.custom(font, fixedSize: size)).foregroundStyle(p.ink).fixedSize()
            .overlay(alignment: .bottom) { if lit.contains(word.key ?? "") { Capsule().fill(p.green).frame(height: 3).offset(y: 2) } }
    }
}

/// The field, what was found under it, and what was looked for before. It opens a page, and the verse on it.
struct FindView: View {
    @Environment(\.palette) private var p
    @State var text = ""
    let open: (Int, Int?) -> Void
    @State private var most = 12
    @State private var found: [Found]?
    @State private var past: [String] = (UserDefaults.standard.string(forKey: "found") ?? "").split(separator: "\n").map(String.init)
    private var clean: String { text.trimmingCharacters(in: .whitespacesAndNewlines) }
    var body: some View {
        ScrollView {
            LazyVStack(spacing: 12) {
                SearchBox(hint: "كلمةٌ من آية، أو سورةٌ ورقم", text: $text).accessibilityIdentifier("find-field")
                if clean.isEmpty { before } else { places(Seeker.place(text)); results }
            }.padding(.horizontal, 24).padding(.top, 8).padding(.bottom, 30).frame(maxWidth: 608).frame(maxWidth: .infinity)
        }
        .scrollDismissesKeyboard(.immediately)
        .task(id: text) { await look() }
    }
    private func look() async {
        most = 12
        if clean.isEmpty { found = nil; return }
        try? await Task.sleep(nanoseconds: 220_000_000)
        if Task.isCancelled { return }
        let asked = text
        let list = await Task.detached(priority: .userInitiated) { Seeker.search(asked) }.value
        if !Task.isCancelled { found = list }
    }
    @ViewBuilder private var before: some View {
        if !past.isEmpty {
            VStack(alignment: .leading, spacing: 0) {
                SheetHead(title: "بحثت عنه من قبل", gap: 12).padding(.bottom, 10)
                Flow(spacing: 8) { ForEach(past, id: \.self) { one in again(one) } }
            }.frame(maxWidth: .infinity, alignment: .leading)
        }
        VStack(spacing: 0) {
            example("فبأي آلاء ربكما", "جزءٌ من آية، بلا تشكيل", false)
            example("الكهف ١٠", "سورةٌ ورقم آية", false)
            example("صفحة ٣٠٠", "أو جزءٌ برقمه", true)
        }
    }
    private func again(_ one: String) -> some View {
        Button { text = one } label: { Text(one).font(.titleS).foregroundStyle(p.accent).lineLimit(1).padding(.horizontal, 16).frame(minHeight: 44).background(p.accentSoft, in: Capsule()) }.buttonStyle(Press())
    }
    private func example(_ what: String, _ about: String, _ last: Bool) -> some View {
        Button { text = what } label: {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 0) { Said(what, 16, 25, .bold).foregroundStyle(p.head); Said(about, 14, 22).foregroundStyle(p.muted) }
                Spacer(minLength: 0)
                Image(systemName: "magnifyingglass").font(.system(size: 15, weight: .medium)).foregroundStyle(p.accent)
            }.padding(.vertical, 10).frame(minHeight: 68).contentShape(Rectangle()).modifier(RowLine(last: last))
        }.buttonStyle(Press())
    }
    @ViewBuilder private func places(_ list: [Seeker.Place]) -> some View {
        ForEach(list) { place in
            Button { go(place.page, place.verse) } label: {
                HStack(spacing: 12) {
                    RowIcon(icon: "mushaf", green: true)
                    Said(place.id, 16, 25, .bold).foregroundStyle(p.head)
                    Spacer(minLength: 0)
                    Text("صفحة " + ar(place.page)).font(.small).foregroundStyle(p.muted)
                }.padding(.vertical, 8).frame(minHeight: 64).contentShape(Rectangle())
            }.buttonStyle(Press())
        }
    }
    @ViewBuilder private var results: some View {
        if let found {
            let verses = once(found)
            // One letter alone has not been looked for yet: it is not said that it was not found.
            if verses.isEmpty { if clean.count > 1 && Seeker.place(text).isEmpty { nothing } }
            else {
                Text(found[0].near ? "أقرب ما وجدنا" : said(verses.count) + (found.count >= 300 ? " أو أكثر" : "")).font(.plex(15, .semibold)).foregroundStyle(p.muted).frame(maxWidth: .infinity, alignment: .leading)
                ForEach(verses.prefix(most)) { one in FoundCard(code: one.code, hits: found.filter { $0.code == one.code }) { go(pageOf(one.code), one.code) } }
                if verses.count > most { SoftButton(label: "المزيد") { most += 20 } }
            }
        } else if Seeker.place(text).isEmpty { ProgressView().tint(p.accent).padding(24) }
    }
    private func said(_ n: Int) -> String { "في " + counted(n, "آيةٍ واحدة", "آيتين", "آيات", "آيةً") }
    private var nothing: some View {
        VStack(spacing: 12) {
            Art("mushaf-stand").frame(height: 96)
            Text(speak("لم نجدها. جرّب كلمةً واحدة من الآية.", "لم نجدها. جرّبي كلمةً واحدة من الآية.")).font(.titleM).foregroundStyle(p.head).multilineTextAlignment(.center)
        }.padding(.vertical, 24)
    }
    /// A verse once, though the word comes in it more than once.
    private func once(_ list: [Found]) -> [Found] { var seen = Set<Int>(); return list.filter { seen.insert($0.code).inserted } }
    private func go(_ page: Int, _ verse: Int?) {
        past = Array(([clean] + past.filter { $0 != clean }).prefix(8))
        UserDefaults.standard.set(past.joined(separator: "\n"), forKey: "found")
        open(page, verse)
    }
}
private struct FoundCard: View {
    @Environment(\.palette) private var p
    let code: Int; let hits: [Found]; let open: () -> Void
    @State private var words: [Word] = []; @State private var font = ""; @State private var missing = false
    /// A long verse is shown from a little before the word itself.
    private var part: [Word] { let start = words.count <= 26 ? 0 : max(0, (hits.first?.from ?? 1) - 9); return Array(words.dropFirst(start).prefix(26)) }
    private var lit: Set<String> { Set(hits.flatMap { hit in (hit.from...hit.to).map { "\(code / 1000):\(code % 1000):\($0)" } }) }
    private var place: String { "\(surahNames[code / 1000 - 1]) \(ar(code % 1000)) · صفحة \(ar(pageOf(code)))" }
    var body: some View {
        Button(action: open) {
            VStack(alignment: .leading, spacing: 0) {
                HStack { Text(place).font(.titleS).foregroundStyle(p.greenInk); Spacer(minLength: 0); Image(systemName: "chevron.left").font(.system(size: 13, weight: .semibold)).foregroundStyle(p.muted) }
                // Where the page's letters cannot be fetched, the place is still said, and why the verse is not here.
                if !words.isEmpty { VerseWords(words: part, font: font, lit: lit).padding(.top, 6) }
                else if missing { Text("لم يصل خطّ هذه الصفحة؛ يلزمه الاتصال أوّل مرّة.").font(.small).foregroundStyle(p.muted).padding(.top, 4) }
                else { ProgressView().tint(p.accent).frame(maxWidth: .infinity, minHeight: 46) }
            }.padding(.vertical, 12).frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle()).modifier(RowLine(last: false))
        }.buttonStyle(Press())
        .task { await fetch() }
    }
    /// The page's letters; where they do not come, they are asked for again, quietly, for as long as the card is on the screen.
    private func fetch() async {
        while words.isEmpty && !Task.isCancelled {
            if let page = try? await MushafStore.shared.load(pageOf(code)) { font = page.fontName; words = page.words(from: code, to: code); return }
            if Task.isCancelled { return }
            missing = true
            try? await Task.sleep(nanoseconds: 6_000_000_000)
        }
    }
}

/// The search as a screen of its own, for whoever comes to it from the account.
struct FindScreen: View {
    @Environment(\.dismiss) private var dismiss
    @State private var opened: Route?
    var body: some View {
        QuietTop(name: speak("ابحث في القرآن", "ابحثي في القرآن"), back: { dismiss() }) {
            FindView { page, verse in opened = Route(id: "page", kind: "page", native: NativeBox(J(["page": page, "spot": verse ?? 0]))) }
        }
            .toolbar(.hidden, for: .navigationBar).background { SwipeBack() }
            .navigationDestination(item: $opened) { next in PageScreen(page: next.native?.value.i("page") ?? 1, spot: next.native?.value.i("spot").flatMap { $0 > 0 ? $0 : nil }).modifier(AboveDock()) }
    }
}
