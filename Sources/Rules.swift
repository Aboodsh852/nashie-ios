import Foundation

// «سماءٌ خفيضة»: how the sky of a screen is made out of the very blocks the server sends, so that a screen nobody drew comes
// out right by itself. Nothing of drawing is here, and nothing is guessed: a number is said only when it is in the answer or
// is counted from its rows, and an unknown noun says nothing. The same rules, word for word, are Android's.

/* ——— Counting as one speaks ——— */
/// What is counted: one, two, three to ten (alone, and where words follow it), eleven and more.
struct Noun { let one: String; let two: String; let few: String; let joined: String; let many: String; var her = false }
enum Nouns {
    static let juz = Noun(one: "جزءٌ واحد", two: "جزءان", few: "أجزاء", joined: "أجزاءٍ", many: "جزءاً")
    static let medal = Noun(one: "وسامٌ واحد", two: "وسامان", few: "أوسمة", joined: "أوسمةٍ", many: "وساماً")
    static let request = Noun(one: "طلبٌ واحد", two: "طلبان", few: "طلبات", joined: "طلباتٍ", many: "طلباً")
    static let plan = Noun(one: "مقرّرٌ واحد", two: "مقرّران", few: "مقرّرات", joined: "مقرّراتٍ", many: "مقرّراً")
    static let activity = Noun(one: "نشاطٌ واحد", two: "نشاطان", few: "أنشطة", joined: "أنشطةٍ", many: "نشاطاً")
    static let halaqa = Noun(one: "حلقةٌ واحدة", two: "حلقتان", few: "حلقات", joined: "حلقاتٍ", many: "حلقةً", her: true)
    static let account = Noun(one: "حسابٌ واحد", two: "حسابان", few: "حسابات", joined: "حساباتٍ", many: "حساباً")
    static let student = Noun(one: "طالبٌ واحد", two: "طالبان", few: "طلاب", joined: "طلابٍ", many: "طالباً")
    static let girl = Noun(one: "طالبةٌ واحدة", two: "طالبتان", few: "طالبات", joined: "طالباتٍ", many: "طالبةً", her: true)
    static let interview = Noun(one: "مقابلةٌ واحدة", two: "مقابلتان", few: "مقابلات", joined: "مقابلاتٍ", many: "مقابلةً", her: true)
    static let report = Noun(one: "بلاغٌ واحد", two: "بلاغان", few: "بلاغات", joined: "بلاغاتٍ", many: "بلاغاً")
    static let slot = Noun(one: "موعدٌ واحد", two: "موعدان", few: "مواعيد", joined: "مواعيد", many: "موعداً")
    static let lesson = Noun(one: "درسٌ واحد", two: "درسان", few: "دروس", joined: "دروسٍ", many: "درساً")
    static let word = Noun(one: "كلمةٌ واحدة", two: "كلمتان", few: "كلمات", joined: "كلماتٍ", many: "كلمةً", her: true)
    /// A heading names what is under it; one that is not here is not counted in words.
    private static let named: [String: Noun] = [
        "الأنشطة": activity, "أنشطة": activity, "الدروس": lesson, "دروس": lesson, "الأوسمة": medal, "الطلبات": request,
        "المقابلات": interview, "الحلقات": halaqa, "مواعيد": slot, "المواعيد": slot, "الحسابات": account,
        "الطلاب": student, "طلاب": student, "البلاغات": report,
    ]
    static func of(_ title: String?) -> Noun? {
        for word in (title ?? "").split(separator: " ") { if let found = named[String(word)] { return found } }
        return nil
    }
}
private let hisCount: [String] = ["", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستّة", "سبعة", "ثمانية", "تسعة", "عشرة"]
private let hersCount: [String] = ["", "واحدة", "اثنتان", "ثلاث", "أربع", "خمس", "ستّ", "سبع", "ثماني", "تسع", "عشر"]
private let teens: [String] = ["أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستّة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر"]
private let ofHers: [String] = ["", "واحدة", "اثنتين", "ثلاث", "أربع", "خمس", "ستّ", "سبع", "ثمانٍ", "تسع", "عشر"]
private let enoughFor: [String] = ["", "واحدةً", "اثنتين", "ثلاثاً", "أربعاً", "خمساً", "ستّاً", "سبعاً", "ثمانياً", "تسعاً", "عشراً"]
private let stagesNth: [String] = ["الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة", "التاسعة", "العاشرة"]
private let juzNth: [String] = ["الأوّل", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر", "الحادي عشر", "الثاني عشر", "الثالث عشر", "الرابع عشر", "الخامس عشر", "السادس عشر", "السابع عشر", "الثامن عشر", "التاسع عشر", "العشرون"]
private let overTwenty: [String] = ["الحادي", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع"]
/// «الخامس»، «السادس عشر»، «الثاني والعشرون»، «الثلاثون».
func juzOrdinal(_ n: Int) -> String { (1...20).contains(n) ? juzNth[n - 1] : (21...29).contains(n) ? overTwenty[n - 21] + " والعشرون" : n == 30 ? "الثلاثون" : ar(n) }
private func pick(_ list: [String], _ n: Int) -> String { list.indices.contains(n) && n > 0 ? list[n] : ar(n) }
private func isFew(_ n: Int) -> Bool { (3...10).contains(n % 100) }
/// «أربعة أجزاءٍ»: in words up to ten; up to nineteen where the line belongs to that number alone.
func manyOf(_ n: Int, _ noun: Noun, joined: Bool = false, most: Int = 10) -> String {
    if n <= 0 { return "" }
    // «جزءٌ واحدٌ من ثلاثين»: where words follow, the number is joined to them.
    if n == 1 { return joined ? noun.one + "ٌ" : noun.one }
    if n == 2 { return noun.two }
    // «١٠٠ جزء»: after a whole hundred the thing is said bare.
    let bare: String = noun.one.components(separatedBy: " ")[0].replacingOccurrences(of: "ٌ", with: "")
    let thing: String = isFew(n) ? (joined ? noun.joined : noun.few) : n % 100 < 3 ? bare : noun.many
    if n <= 10 { return (noun.her ? hersCount[n] : hisCount[n]) + " " + thing }
    if n <= 19 && most >= 19 && !noun.her { return teens[n - 11] + " " + thing }
    return ar(n) + " " + thing
}
/// «وأربعةٌ في الطريق»: the number itself is what is spoken of.
private func alone(_ n: Int) -> String { n == 1 ? "واحدٌ" : n == 2 ? "اثنان" : n <= 10 ? hisCount[n] + "ٌ" : ar(n) }
/// The percent sign stands on the left of its number, though no letter is beside it.
func leftPercent(_ text: String) -> String { text.contains("٪") ? "\u{200F}" + text : text }
func fruitsSaid(_ n: Int) -> String { n <= 0 ? "لا ثمار بعد" : counted(n, "ثمرةٌ واحدة", "ثمرتان", "ثمرات", "ثمرة") }
/// «ينقصك ٥٤ ثمرةً لأقربها».
func fruitsMissing(_ n: Int) -> String { counted(n, "ثمرةٌ واحدة", "ثمرتان", "ثمراتٍ", "ثمرةً") }

/* ——— What a sky holds ——— */
enum LowForm: String { case living, said, quiet, garden, none }
/// What stands on the hill, or is counted in beads over it. Never more than one kind.
enum Living {
    case nothing
    /// A tree for each juz kept, and the one that grows where its share is known.
    case trees(Int, Double)
    case seats([J], girls: Bool, needs: Set<String>)
    case beads(Int, of: Int)
    case stages([J])
    case stations
    case prices([Int], wallet: Int)
    /// The account: he on his rug, or the letter of whoever is grown.
    case himself(String)
}
/// The one deed that sits on the seam.
struct Seam { let label: String; let icon: String; var action: J? = nil; var hint: String? = nil; var every = false }
struct Low {
    var form: LowForm = .said
    /// The screen's own name, small in the bar.
    var name = ""
    var big = ""
    var line = ""
    /// The switch that stands in the great line's place: a filter's options, or the children.
    var choices: J? = nil
    /// The same, where most of them carry a count: circles on a thread.
    var stations: J? = nil
    var living: Living = .nothing
    var seam: Seam? = nil
    /// What the student has, a pill at the bar's end; none on every other screen.
    var wallet: Int? = nil
    /// Soft pills right under the seam's button.
    var under: [J] = []
    var page: [J] = []
    /// What refuses or removes, and what is said last: quiet words at the very end.
    var end: [J] = []
    /// The garden itself, or whose account it is.
    var garden: J? = nil
    var whose: J? = nil
    /// Only its name: the phone's own pages.
    static func quiet(_ name: String) -> Low { var low = Low(); low.form = .quiet; low.name = name; return low }
}

/* ——— The walk ——— */
/// A list of exactly so many may have been cut by the server: it is not counted.
private let cutAt: Set<Int> = [40, 60, 100, 400]
private let refusing: [String] = ["ألغِ", "إلغاء", "أغلقه", "أخرِجه", "احذف", "حذف", "اعتذار"]
/// «٤/١٠»: taken, and of how many.
func seatPair(_ text: String?) -> (taken: Int, of: Int)? {
    let parts: [String] = (text ?? "").components(separatedBy: "/")
    guard parts.count == 2, let taken = numberIn(parts[0]), let of = numberIn(parts[1]), of > 0 else { return nil }
    return (taken, of)
}
private func seatsWord(_ n: Int) -> String { isFew(n) ? "مقاعد" : "مقعداً" }
/// Boys or girls, by the first row that tells; nil when none does.
private func girlsIn(_ rows: [J]) -> Bool? { rows.first { $0.o("avatar") != nil }?.o("avatar")?.b("girl") }
private func remade(_ block: J, _ change: (inout [String: Any]) -> Void) -> J { var raw = block.raw; change(&raw); return J(raw) }
private func made(_ type: String, _ key: String, _ list: [J], shape: String? = nil) -> J {
    var raw: [String: Any] = ["type": type, key: list.map(\.raw)]
    if let shape { raw["shape"] = shape }
    return J(raw)
}
private func heading(_ title: String) -> J { J(["type": "section", "title": title]) }

/// A list, and the heading right over it.
private struct Listed { let head: J?; let rows: [J]; var title: String { head?.s("title") ?? "" } }

struct LowWalk {
    let kind: String
    let screen: J
    let shell: J?
    private(set) var low = Low()
    private var left: [J]
    private var girl: Bool { shell?.b("girl") ?? false }

    /// The sky of this screen, and what is left for its page. `blocks` are the server's, with what the phone adds of its own.
    static func of(_ id: String, _ screen: J, _ shell: J?, blocks: [J]? = nil) -> Low {
        var walk = LowWalk(id, screen, shell, blocks ?? screen.a("blocks"))
        walk.go()
        return walk.low
    }
    private init(_ id: String, _ screen: J, _ shell: J?, _ blocks: [J]) {
        kind = String(id.split(separator: "/").first ?? "")
        self.screen = screen; self.shell = shell
        left = blocks
        low.name = screen.s("title") ?? ""
    }
    private mutating func go() {
        // 1. The mushaf and the like have no sky; a conversation, the settings and what is only a list of ways have a quiet one.
        if screen.s("native") != nil { low.form = .none; return }
        if kind == "account" { account(); return }
        // Something that is not there, and nothing beside it, is said before every other rule.
        let told: [J] = left.filter { !["buttons", "filter", "kids"].contains($0.type) && !LowWalk.purse($0) }
        if told.count == 1 && told[0].type == "empty" { choose(); if let first = left.first, LowWalk.purse(first) { _ = stats(nil) }; missing(); finish(); return }
        // Nothing was sent for this screen: it is said, for a bare page would look broken.
        if left.isEmpty { low.big = "لا شيء هنا بعد"; return }
        if left.contains(where: { $0.type == "chat" }) || ["settings", "more", "reports", "titles"].contains(kind) { low.form = .quiet; finish(); return }
        if left.contains(where: { $0.type == "garden" }) { garden(); return }
        let track: String? = left.first { $0.type == "filter" && $0.s("key") == "track" }?.s("value")
        let known: Bool? = track.map { $0 == "girls" } ?? girlsIn(left.flatMap { $0.a("rows") })
        let her: Bool = known ?? girl
        choose()
        let staged: Bool = stages()
        note()
        verdict()
        let counted: Bool = stats(known)
        if let wallet = low.wallet { market(wallet) } else if !staged && !counted { rows(her) }
        if kind == "student" { pupil() }
        missing()
        if low.big.isEmpty && low.choices == nil { low.form = .quiet; low.line = "" }
        finish()
    }
    private static func purse(_ block: J) -> Bool { block.type == "stats" && block.a("items").count == 1 && (block.a("items")[0].s("label") ?? "").hasPrefix("ثمار") }
    /// The first thing worth saying takes the great line, and the next the line under it. Under a switch both are one line.
    private mutating func put(_ said: String) {
        if said.isEmpty { return }
        if low.big.isEmpty && low.choices == nil { low.big = said }
        else if low.line.isEmpty { low.line = said }
        else if low.choices != nil { low.line += "، " + said }
    }
    private mutating func take(_ type: String) -> J? {
        guard let at = left.firstIndex(where: { $0.type == type }) else { return nil }
        return left.remove(at: at)
    }

    /* 2 and 4: what is chosen between. */
    private mutating func choose() {
        guard let at = left.prefix(2).firstIndex(where: { $0.type == "filter" || $0.type == "kids" }) else { return }
        let found: J = left.remove(at: at), options: [J] = found.a("options"), badged: [J] = options.filter { $0.i("badge") != nil }
        guard found.type == "filter", badged.count >= 3, let first = options.first else { low.choices = found; return }
        low.stations = found
        low.form = .living; low.living = .stations
        let all: Int = first.i("badge") ?? 0, shut: J? = options.first { $0.i("badge") == nil }
        let there: Bool = shut != nil && shut?.s("value") == found.s("value")
        low.big = there ? "طلباتٌ " + (shut?.s("label") ?? "") : all == 0 ? "لا طلبات في الطريق" : manyOf(all, Nouns.request, joined: true) + " في الطريق"
        // What is no longer on the way has no station: its way is at the page's end.
        if let shut {
            let to: String = (there ? first : shut).s("value") ?? "", label: String = there ? "كلّ ما في الطريق" : "الطلبات ال" + (shut.s("label") ?? "")
            let way: [String: Any] = ["type": "param", "key": found.s("key") ?? "", "value": to]
            low.end.append(J(["label": label, "action": way]))
        }
    }
    /* 3: where an application stands. */
    private mutating func stages() -> Bool {
        guard let block = take("stages") else { return false }
        let items: [J] = block.a("items")
        guard !items.isEmpty else { return false }
        let now: Int? = items.firstIndex { $0.s("state") == "now" }
        let at: Int = now ?? items.count - 1
        low.big = items[at].s("label") ?? ""
        let nth: String = stagesNth.indices.contains(at) ? stagesNth[at] : ar(at + 1)
        low.line = now == nil ? "تمّت المراحل كلّها" : "المرحلة " + nth + " من " + pick(ofHers, items.count)
        low.form = .living; low.living = .stages(items)
        if let text = items[at].s("text"), !text.isEmpty { left.insert(J(["type": "note", "text": text, "told": true]), at: 0) }
        return true
    }
    /* 5 */
    private mutating func note() {
        guard let block = left.first, block.type == "note", !block.b("told") else { return }
        left.removeFirst()
        let title: String = block.s("title") ?? "", text: String = block.s("text") ?? ""
        if low.choices != nil { put([title, text].filter { !$0.isEmpty }.joined(separator: ": ")) } else { put(title); put(text) }
        if let deed = block.o("action") { low.seam = Seam(label: deed.s("label") ?? "", icon: block.s("icon") ?? "check", action: deed.o("action")) }
    }
    /* 6 */
    private mutating func verdict() {
        guard let block = left.first, block.type == "verdict" else { return }
        left.removeFirst()
        // «الأربعاء ٢٣ كانون الأول» holds the name of the screen, and more.
        if let over = block.s("eyebrow"), !over.isEmpty { low.name = over }
        let title: String = block.s("title") ?? "", halves: [String] = title.components(separatedBy: " · ")
        if let big = block.s("big") { put(big); put(title) }
        else if let stars = block.i("stars"), !title.isEmpty {
            // Where the family sees the band and not the mark, it comes in five beads, as on the first screen.
            put(halves[0]); put(halves.dropFirst().joined(separator: " · "))
            if low.choices == nil { low.form = .living; low.living = .beads(min(5, max(0, stars)), of: 5) }
        } else { put(title) }
        let lines: [J] = block.a("lines")
        if let fruits = block.s("fruits"), let way = block.o("action") { left.insert(made("pills", "items", [J(["label": fruits, "icon": "fruit", "style": "soft", "action": way.raw])]), at: 0) }
        if !lines.isEmpty { left.insert(made("lines", "rows", lines), at: 0) }
    }
    /* 7: the first counts. */
    private static func said(_ item: J, _ her: Bool?) -> String {
        let value: String = leftPercent(item.s("value") ?? "")
        switch item.s("label") {
        case "المتوسط": return (her == nil ? "المتوسّط " : her == true ? "متوسّطها " : "متوسّطه ") + value
        case "الحضور": return (her == nil ? "الحضور " : her == true ? "حضورها " : "حضوره ") + value
        default: return (item.s("label") ?? "") + ": " + value
        }
    }
    private mutating func stats(_ known: Bool?) -> Bool {
        guard let block = left.first, block.type == "stats" else { return false }
        left.removeFirst()
        // A dash is no figure: what has not come is not said.
        let items: [J] = block.a("items").filter { ($0.s("value") ?? "—") != "—" }
        guard let first = items.first else { return false }
        var rest: [J] = Array(items.dropFirst())
        let label: String = first.s("label") ?? "", value: Int? = numberIn(first.s("value")), of: Int = numberIn(first.s("of")) ?? 0
        func others() -> String { rest.map { LowWalk.said($0, known) }.joined(separator: "، و") }
        if label == "الأجزاء" && of > 0 {
            let kept: Int = value ?? 0, share: Double = meter(), hundred: Int = Int((share * 100).rounded()), grows: Bool = kept < 30 && hundred > 0
            let percent: String = leftPercent(ar(hundred) + "٪") + " منه"
            switch kept {
            case ...0: put(grows ? "الجزء الأوّل ينمو" : "لا جزء بعد"); if grows { put(percent) }
            case 30...: put("ثلاثون جزءاً، القرآن كلّه")
            default: put(manyOf(kept, Nouns.juz, joined: true) + " من ثلاثين"); if grows { put("و" + juzOrdinal(kept + 1) + " ينمو: " + percent) }
            }
            if !grows && (1...2).contains(rest.count) { put(others()); rest = [] }
            low.form = .living; low.living = .trees(kept, grows ? share : 0)
        } else if label == "المقاعد" && of > 0 {
            let taken: Int = value ?? 0, seated: [J] = left.filter { $0.type == "rows" }.flatMap { $0.a("rows") }.filter { $0.o("avatar") != nil }
            put((taken == 0 ? "صفر" : ar(taken)) + " من " + ar(of) + " " + seatsWord(of))
            low.form = .living
            low.living = (1...8).contains(seated.count) ? .seats(seated, girls: known ?? false, needs: []) : .beads(taken, of: of)
        } else if label.hasPrefix("ثمار") { low.wallet = value ?? 0 }
        else if (1...40).contains(of) {
            put(ar(value ?? 0) + " من " + ar(of) + " " + label)
            low.form = .living; low.living = .beads(value ?? 0, of: of)
        } else {
            let noun: Noun? = label == "الطلاب" && known == true ? Nouns.girl : Nouns.of(label)
            if let noun, let value { put(value == 0 ? "لا " + noun.few : manyOf(value, noun)) } else { put(label + ": " + (first.s("value") ?? "")) }
        }
        if (1...2).contains(rest.count) && low.line.isEmpty { low.line = others(); rest = [] }
        if !rest.isEmpty { left.insert(made("stats", "items", rest), at: 0) }
        return true
    }
    private mutating func meter() -> Double {
        guard let block = left.first, block.type == "meter" else { return 0 }
        left.removeFirst()
        return min(1, max(0, (block.d("value") ?? 0) / max(1, block.d("max") ?? 1)))
    }

    /* 8: lists alone. */
    private var lists: [Listed] {
        var out: [Listed] = []
        for at in left.indices where left[at].type == "rows" {
            let rows: [J] = left[at].a("rows"), head: J? = at > 0 && left[at - 1].type == "section" ? left[at - 1] : nil
            if !rows.isEmpty { out.append(Listed(head: head, rows: rows)) }
        }
        return out
    }
    private mutating func market(_ wallet: Int) {
        // What he has already is neither counted nor a bead.
        let rows: [J] = (lists.first?.rows ?? []).filter { $0.s("tone") != "muted" }, costs: [Int] = rows.compactMap { figureIn($0.s("trailing")) }
        guard !costs.isEmpty, costs.count == rows.count, let near = costs.min() else { return }
        let can: Int = costs.filter { $0 <= wallet }.count, whose: String = girl ? "ثماركِ " : "ثمارك "
        if can == 0 { low.line = "ينقصك " + fruitsMissing(near - wallet) + " لأقربها" }
        else if can == costs.count { low.line = whose + (can == 1 ? "تكفيها" : "تكفي أيّاً منها") }
        else { low.line = whose + "تكفي " + pick(enoughFor, can) + " من " + pick(ofHers, costs.count) }
        if costs.count <= 8 { low.form = .living; low.living = .prices(costs.sorted(), wallet: wallet) }
    }
    private mutating func rows(_ her: Bool) {
        let all: [Listed] = lists
        guard let first = all.first else { return }
        if all.count == 1 && first.rows.allSatisfy({ $0.s("icon") == "medal" && $0.o("action") == nil }) { medals(first.rows); return }
        if kind == "alerts" { alerts(first.rows); return }
        if kind == "interviews" { interviews(all); return }
        let need: Listed? = all.first { $0.title.hasPrefix("يحتاجون ") }, own: Listed? = all.first { !$0.title.hasPrefix("يحتاجون ") }
        let ringed: Bool = kind == "halaqa" && own?.head != nil
        // The halaqa whose teacher has no other is itself the great line.
        if ringed && low.choices == nil { put(own?.title ?? "") }
        if let wait = all.first(where: { $0.rows.allSatisfy(LowWalk.waitsApproval) }) { approval(wait) }
        else if let need { needing(need.rows) }
        if ringed, let own {
            let ring: [J] = own.rows.filter { $0.o("avatar") != nil }, sub: String = own.head?.s("sub") ?? "", said: Bool = low.line.isEmpty && !sub.isEmpty
            if said { put(sub) }
            // Its name is over it already: over the list stands who they are.
            left = left.map { (block: J) -> J in
                guard block.type == "section", block.id == own.head?.id else { return block }
                return remade(block) { $0["title"] = her ? "طالبات الحلقة" : "طلاب الحلقة"; if said { $0["sub"] = nil } }
            }
            if (1...8).contains(ring.count) {
                let names: [String] = (need?.rows ?? []).map { ($0.s("id") ?? "").replacingOccurrences(of: "risk-", with: "") }
                low.form = .living; low.living = .seats(ring, girls: girlsIn(ring) ?? false, needs: Set(names))
            }
        } else if low.line.isEmpty && low.stations == nil && low.big.isEmpty { listing(first, her) }
    }
    private static func waitsApproval(_ row: J) -> Bool {
        let parts: [J] = row.a("segments")
        return parts.count == 1 && parts[0].o("action")?.s("name") == "approvePlans" && !parts[0].b("selected")
    }
    private mutating func approval(_ wait: Listed) {
        let n: Int = wait.rows.count, by: String = wait.head?.s("sub") ?? ""
        put(manyOf(n, Nouns.plan, joined: true) + (n == 1 ? " ينتظر اعتمادك" : n == 2 ? " ينتظران اعتمادك" : " تنتظر اعتمادك"))
        put(n == 1 ? by.replacingOccurrences(of: "أعدّها", with: "أعدّه") : by)
        // One «اعتمد» is for all the days the assistant prepared, and a row writes the first of them alone.
        let more: Bool = wait.rows.contains { row in row.a("segments").contains { sittingsIn($0.o("action")) > 1 } }
        if let head = wait.head, let at = left.firstIndex(where: { $0.type == "section" && $0.id == head.id }) {
            left[at] = remade(head) { $0["sub"] = more ? "المكتوب مقرّر أوّل لقاء، والاعتماد له ولما بعده" : nil }
        }
        if n > 1 { low.seam = Seam(label: "اعتمد الكلّ", icon: "check", every: true) }
    }
    private mutating func needing(_ rows: [J]) {
        let n: Int = rows.count, hers: Bool = girlsIn(rows) ?? false
        switch n {
        case 1: put((rows[0].s("title") ?? "") + (hers ? " تحتاج انتباهك" : " يحتاج انتباهك"))
        case 2: put(hers ? "اثنتان تحتاجان انتباهك" : "اثنان يحتاجان انتباهك")
        case 3, 4: put((hers ? hersCount[n] : hisCount[n]) + "ٌ" + (hers ? " يحتجن انتباهك" : " يحتاجون انتباهك"))
        // The server stops at five: there may be more.
        default: put("في الحلقة من يحتاج انتباهك")
        }
    }
    private mutating func listing(_ list: Listed, _ her: Bool) {
        let n: Int = list.rows.count, seats = list.rows.compactMap { seatPair($0.s("trailing")) }
        if seats.count == n {
            let taken: Int = seats.reduce(0) { $0 + $1.taken }, of: Int = seats.reduce(0) { $0 + $1.of }
            put(manyOf(n, Nouns.halaqa) + "، فيها " + (taken == 0 ? "صفر" : ar(taken)) + " من " + ar(of) + " " + seatsWord(of))
            if of <= 40 { low.form = .living; low.living = .beads(taken, of: of) }
            return
        }
        if cutAt.contains(n) { return }
        let title: String = Nouns.of(list.title) != nil ? list.title : low.name
        var noun: Noun? = kind == "words" ? Nouns.word : Nouns.of(title)
        if noun == nil && list.rows.allSatisfy({ $0.s("icon") == "activity" }) { noun = Nouns.activity }
        let told: [J] = list.rows.filter { $0.o("avatar") != nil }
        if title.contains("طلاب") || title.contains("الطلاب"), !told.isEmpty, told.allSatisfy({ $0.o("avatar")?.b("girl") == true }) { noun = Nouns.girl }
        guard let noun else { return }
        let ahead: Bool = list.title.contains("القادمة")
        put(manyOf(n, noun, joined: ahead) + (ahead ? (n == 1 ? " قادم" : n == 2 ? " قادمان" : " قادمة") : ""))
        if ahead, let day = list.rows[0].s("trailing") { put("أقربها " + day + ": " + (list.rows[0].s("title") ?? "")) }
    }
    private mutating func medals(_ rows: [J]) {
        let got: Int = rows.filter { $0.s("tone") != "muted" }.count, all: Int = rows.count
        low.form = .living; low.living = .beads(got, of: all)
        if got == 0 { low.big = girl ? "أوّل وسامٍ ينتظركِ" : "أوّل وسامٍ ينتظرك"; return }
        low.big = manyOf(got, Nouns.medal, joined: true, most: 19) + LowWalk.earned(got, girl, "نلت")
        if got < all { low.line = "و" + alone(all - got) + " في الطريق" }
    }
    /// «نلتَه»، «نلتِهما»، «نلتَها».
    private static func earned(_ n: Int, _ her: Bool, _ verb: String) -> String { " " + verb + (her ? "ِ" : "َ") + (n == 1 ? "ه" : n == 2 ? "هما" : "ها") }
    private mutating func alerts(_ rows: [J]) {
        let fresh: Bool = left.contains { block in block.type == "buttons" && block.a("items").contains { $0.o("action")?.s("name") == "markSeen" } }
        low.big = fresh ? "وصل جديد" : "لا جديد"
        let title: String = rows[0].s("title") ?? "", what: String
        if title.hasPrefix("رسالة عن") { what = "آخره " + title.replacingOccurrences(of: "رسالة عن", with: "رسالةٌ عن") }
        else if title.hasPrefix("رسالة") || title.hasPrefix("تقرير") { what = "آخره " + title } else { what = "آخره: " + title }
        low.line = what + (rows[0].s("trailing").map { "، " + $0 } ?? "")
    }
    private mutating func interviews(_ all: [Listed]) {
        let mine: Int = all.first { $0.title.hasPrefix("مقابلات") }?.rows.count ?? 0
        let wait: Listed? = all.first { $0.title.hasPrefix("بانتظار") }
        let waiting: Int = wait?.rows.count ?? 0
        var said: [String] = []
        if mine > 0 { said.append(manyOf(mine, Nouns.interview)) }
        if waiting == 1 { said.append("طلبٌ ينتظر موعداً") } else if waiting == 2 { said.append("طلبان ينتظران موعداً") }
        else if waiting > 2 { said.append(manyOf(waiting, Nouns.request, joined: true) + " تنتظر موعداً") }
        low.big = said.joined(separator: "، و")
        if waiting == 0 && mine > 0 { low.line = "لا أحد ينتظر موعداً" }
        guard waiting > 0, let head = wait?.head, let way = head.o("action"), let at = left.firstIndex(where: { $0.id == head.id }) else { return }
        low.seam = Seam(label: way.s("label") ?? "", icon: "calendar", action: way.o("action"))
        left[at] = remade(head) { $0["action"] = nil }
    }

    /* A student's file, as his teacher needs it: what is left to hear, the day, the tools, the last meetings. */
    private mutating func part(_ title: String) -> [J] {
        guard let at = left.firstIndex(where: { $0.type == "section" && $0.s("title") == title }) else { return [] }
        var end: Int = at + 1
        while left.indices.contains(end) && left[end].type != "section" { end += 1 }
        let out: [J] = Array(left[at..<end])
        left.removeSubrange(at..<end)
        return out
    }
    private mutating func pupil() {
        let day: [J] = part("الحضور اليوم"), owed: [J] = part("بقي للتسميع"), tools: [J] = part("الأدوات"), last: [J] = part("آخر اللقاءات")
        var today: [J] = (day.dropFirst() + owed.dropFirst(2)).flatMap { $0.a("rows") }
        // On his own page the first line is not his name again, but what is asked of him.
        today = today.map { $0.s("id") == "att" ? remade($0) { $0["title"] = "الحضور"; $0["avatar"] = nil } : $0 }
        var page: [J] = []
        if owed.count > 1 {
            var rows: [J] = owed[1].a("rows")
            if let first = rows.first, let way = first.o("action"), way.type == "recite" {
                low.seam = Seam(label: "سمّع: " + (first.s("title") ?? ""), icon: "mic", action: way, hint: first.s("sub"))
                rows.removeFirst()
            }
            if !rows.isEmpty { page += [owed[0], made("rows", "rows", rows)] }
        }
        if !today.isEmpty { page += [heading("اليوم"), made("rows", "rows", today, shape: "tracks")] }
        if tools.count > 1 { page += [tools[0], made("rows", "rows", tools.dropFirst().flatMap { $0.a("rows") }, shape: "tools")] }
        page += left
        if last.count > 1 { page += [last[0], made("rows", "rows", last[1].a("rows"), shape: "meets")] }
        left = page
    }
    /* What is not there is said by the sky; the page then draws only why. */
    private mutating func missing() {
        guard let at = left.firstIndex(where: { $0.type == "empty" }), low.line.isEmpty, low.big.isEmpty || low.choices != nil || low.stations != nil else { return }
        put(left[at].s("title") ?? "")
        left[at] = remade(left[at]) { $0["told"] = true }
    }
    private mutating func garden() {
        guard let block = take("garden") else { return }
        let n: Int = min(30, max(0, block.i("juz") ?? 0)), share: Double = min(1, max(0, block.d("part") ?? 0)), her: Bool = block.b("girl"), hundred: Int = Int((share * 100).rounded())
        low.form = .garden; low.living = .trees(n, n < 30 && hundred > 0 ? share : 0); low.garden = block
        let percent: String = leftPercent(ar(hundred) + "٪")
        switch n {
        case 0: low.big = her ? "بذرتكِ الأولى تنمو" : "بذرتك الأولى تنمو"; if hundred > 0 { low.line = percent + " من الجزء الأوّل" }
        case 30: low.big = "ثلاثون جزءاً"; low.line = her ? "بارك الله لكِ فيها" : "بارك الله لك فيها"
        default:
            low.big = manyOf(n, Nouns.juz, joined: true) + LowWalk.earned(n, her, "حفظت")
            if hundred > 0 { low.line = "و" + juzOrdinal(n + 1) + " ينمو: " + percent + " منه" }
        }
        if let chest = take("chest") { low.seam = Seam(label: her ? "افتحي الصندوق" : "افتح الصندوق", icon: "chest", action: chest.o("action"), hint: chest.s("text")) }
        low.page = left
    }
    /* His page: who he is under his figure; what binds and what cannot be undone, in small words at its end. */
    private mutating func account() {
        low.form = .living
        low.whose = take("hero")
        low.living = .himself(low.whose?.s("title") ?? "")
        var small: [J] = []
        left = left.compactMap { (block: J) -> J? in
            guard block.type == "rows" else { return block }
            let own: [J] = block.a("rows").filter { row in
                let title: String = row.s("title") ?? ""
                guard row.o("action") != nil, title.contains("الخصوصية") || title.contains("شروط") else { return true }
                let way: [String: Any] = row.o("action")?.raw ?? [:], label: String = title.contains("الخصوصية") ? "الخصوصية" : "الشروط"
                small.append(J(["label": label, "action": way]))
                return false
            }
            if own.isEmpty { return nil }
            return remade(block) { $0["rows"] = own.map(\.raw) }
        }
        finish()
        low.end = small + low.end
    }

    /* The buttons go where they belong, and a heading with nothing left under it goes with them. */
    private static func refuses(_ item: J) -> Bool {
        let label: String = item.s("label") ?? "", way: J? = item.o("action")
        if way?.type == "signOut" { return false }
        return item.s("style") == "danger" || way?.o("confirm")?.b("destructive") == true || refusing.contains { label.hasPrefix($0) }
    }
    private mutating func finish() {
        var out: [J] = [], waiting: [J] = [], after: [J] = [], refused: [J] = []
        let anyGreen: Bool = left.contains { block in block.type == "buttons" && block.a("items").contains { $0.s("style") == "green" } }
        for (at, block) in left.enumerated() {
            guard block.type == "buttons" else {
                out.append(block)
                if !waiting.isEmpty && ["rows", "empty"].contains(block.type) { out.append(made("add", "items", waiting)); waiting = [] }
                continue
            }
            let items: [J] = block.a("items")
            let deeds: [Int] = items.indices.filter { items[$0].s("icon") != "plus" && !LowWalk.refuses(items[$0]) && items[$0].s("style") == (anyGreen ? "green" : "primary") }
            var deed: Int?
            if low.seam == nil && low.form != .quiet, let first = deeds.first, anyGreen || deeds.count == 1 { deed = first }
            var pills: [J] = [], adds: [J] = []
            for (n, item) in items.enumerated() {
                let name: String = item.o("action")?.s("name") ?? ""
                if name == "readMessages" { continue }
                if n == deed { low.seam = Seam(label: item.s("label") ?? "", icon: item.s("icon") ?? "check", action: item.o("action")) }
                else if LowWalk.refuses(item) { refused.append(item) }
                else if name == "markSeen" { after.append(item) }
                else if item.s("icon") == "plus" { adds.append(item) }
                else if let deed { if n < deed { low.under.append(item) } else { after.append(item) } }
                else { pills.append(item) }
            }
            if !adds.isEmpty {
                // What adds to a list stands at its foot, though the server sends it over it.
                let before: Bool = ["rows", "empty"].contains(out.last?.type ?? ""), next: String = left.indices.contains(at + 1) ? left[at + 1].type : ""
                if !before && ["rows", "empty"].contains(next) { waiting += adds } else { out.append(made("add", "items", adds)) }
            }
            if !pills.isEmpty { out.append(made("pills", "items", pills)) }
        }
        if !waiting.isEmpty { out.append(made("add", "items", waiting)) }
        low.end += after + refused
        // On the interviews' screen the parents' appointments are another matter, and come last.
        if kind == "interviews", let loose = out.indices.first(where: { out[$0].type == "rows" && ($0 == 0 || out[$0 - 1].type != "section") }) { out.append(out.remove(at: loose)) }
        low.page = []
        for at in out.indices {
            let bare: Bool = out[at].type == "section" && out[at].o("action") == nil && (at == out.count - 1 || out[at + 1].type == "section")
            if !bare { low.page.append(out[at]) }
        }
    }
}

/* ——— A row, and what of it is what ——— */
enum RowLead: Equatable { case none, icon(String), letter(String, Bool), mark(String), day(String, String), rug(Int, Int) }
struct RowLook {
    var lead: RowLead = .none
    var title = ""
    var lines: [String] = []
    /// A number that is a mark or a count, large at the end; the same in a circle, where the row is a day.
    var mark = ""
    var circle = ""
    /// Any other word at the end.
    var told = ""
    /// It only tells: a label, and what stands against it.
    var fact = false
}
private let monthsLong: [String] = ["كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران", "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"]
private let monthsShort: [String] = ["كانون ٢", "شباط", "آذار", "نيسان", "أيار", "حزيران", "تموز", "آب", "أيلول", "تشرين ١", "تشرين ٢", "كانون ١"]
private let weekNames: Set<String> = ["الأحد", "الاثنين", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"]
private let portionKinds: [String] = ["حفظ: ", "مراجعة: ", "مراجعة بعيدة: ", "متن: "]
/// «٢٧ كانون الأول»: its day and its month.
func dayAndMonth(_ text: String) -> (day: String, month: String)? {
    let words: [String] = text.split(separator: " ").map(String.init)
    guard words.count > 1, let day = numberIn(words[0]), let month = monthsLong.firstIndex(of: words.dropFirst().joined(separator: " ")) else { return nil }
    return (ar(day), monthsShort[month])
}
/// «2026-12-23» as a number to compare by; nil for any other id.
func dateId(_ id: String?) -> Int? {
    let parts: [Substring] = (id ?? "").split(separator: "-")
    guard parts.count == 3, parts[0].count == 4, let y = Int(parts[0]), let m = Int(parts[1]), let d = Int(parts[2]), (1...12).contains(m), (1...31).contains(d) else { return nil }
    return y * 10_000 + m * 100 + d
}
/// «٤ جزء · السلسلة ٧», as Arabic counts it: «٤ أجزاء · ٧ لقاءاتٍ متتالية».
func reworded(_ text: String) -> String {
    let parts: [String] = text.components(separatedBy: " · ").map { part in
        let words: [String] = part.components(separatedBy: " ")
        guard words.count == 2 else { return part }
        if words[1] == "جزء", let n = numberIn(words[0]) { return n == 0 ? "لا جزء بعد" : counted(n, "جزءٌ واحد", "جزءان", "أجزاء", "جزءاً") }
        if words[0] == "السلسلة", let n = numberIn(words[1]) { return n == 0 ? "" : counted(n, "لقاءٌ واحد", "لقاءان متتاليان", "لقاءاتٍ متتالية", "لقاءً متتالياً") }
        return part
    }
    return parts.filter { !$0.isEmpty }.joined(separator: " · ")
}
/// Words that come before a name and are no part of it.
let nameTitles: Set<String> = ["أ.", "أ", "د.", "د", "م.", "الشيخ", "الشيخة", "الأستاذ", "الأستاذة", "الدكتور", "الدكتورة", "المهندس", "المهندسة", "المعلّم", "المعلّمة"]
/// The letter of «أ. سالم» and of «أ.رنا» is the name's, not the title's.
func letterOf(_ name: String) -> String {
    let words: [String] = name.replacingOccurrences(of: ".", with: ". ").split(separator: " ").map(String.init)
    return String((words.first { !nameTitles.contains($0) } ?? words.first ?? "").prefix(1))
}
private let joinedNames: Set<String> = ["عبد", "أبو", "أم", "ابن"]
private let joiningNames: Set<String> = ["الدين", "الله", "الرحمن", "الإسلام", "الحق", "الهدى", "الزهراء"]
/// The name one is called by, whole: «عبد الرحمن» and «سيف الدين» are one name each, and «عبد» alone is no one's.
func calledName(_ full: String) -> String {
    let words: [String] = full.split(separator: " ").map(String.init)
    guard words.count > 1 else { return words.first ?? "" }
    return joinedNames.contains(words[0]) || joiningNames.contains(words[1]) ? words[0] + " " + words[1] : words[0]
}
func lookOf(_ row: J) -> RowLook {
    var look = RowLook()
    look.title = row.s("title") ?? ""
    var sub: String = row.s("sub") ?? ""
    let end: String = row.s("trailing") == "—" ? "" : row.s("trailing") ?? "", icon: String = row.s("icon") ?? "", parts: [J] = row.a("segments"), avatar: J? = row.o("avatar")
    let words: [String] = look.title.split(separator: " ").map(String.init)
    var day: (day: String, month: String)?
    if dateId(row.s("id")) != nil, let first = words.first, weekNames.contains(first) { day = dayAndMonth(words.dropFirst().joined(separator: " ")) }
    let event: (day: String, month: String)? = icon == "activity" ? dayAndMonth(end) : nil
    let seats = seatPair(end)
    let bits: [String] = sub.components(separatedBy: " · ")
    if avatar == nil, bits.count > 1, figureIn(bits[0]) != nil { look.lead = .mark(bits[0]); sub = bits.dropFirst().joined(separator: " · ") }
    else if let day { look.lead = .day(day.day, day.month); look.title = words[0] }
    else if let event { look.lead = .day(event.day, event.month) }
    else if let seats { look.lead = .rug(seats.taken, seats.of) }
    else if let avatar { let own: String = letterOf(look.title); look.lead = .letter(own.isEmpty ? avatar.s("letter") ?? "" : own, avatar.b("girl")) }
    else if !icon.isEmpty && icon != "seat" && !(icon == "settings" && !parts.isEmpty) { look.lead = .icon(icon) }
    if event == nil && seats == nil && !end.isEmpty {
        if figureIn(end) != nil || end.hasSuffix("٪") { if day == nil { look.mark = leftPercent(end) } else { look.circle = end } } else { look.told = reworded(end) }
    }
    let pieces: [String] = sub.components(separatedBy: "، ")
    let portions: Bool = pieces.contains { piece in portionKinds.contains { piece.hasPrefix($0) } }
    // What is approved is written whole; elsewhere two of its parts are enough, and the rest is a touch away.
    if parts.contains(where: { $0.o("action")?.s("name") == "approvePlans" }) { look.lines = pieces.filter { !$0.isEmpty } }
    else if pieces.count > 1 && icon != "heart" && (row.s("tone") == "warn" || portions) {
        look.lines = Array(pieces.prefix(2))
        if pieces.count > 2 { look.lines[1] += "، و" + ar(pieces.count - 2) + " غيرها" }
    } else if !sub.isEmpty { look.lines = [reworded(sub)] }
    let touched: Bool = row.o("action") != nil || !parts.isEmpty || avatar != nil || (row.i("badge") ?? 0) > 0
    look.fact = !touched && sub.isEmpty && !look.told.isEmpty && icon != "medal"
    return look
}

/* ——— Days, week by week ——— */
/// «هذا الأسبوع»، «الأسبوع الماضي»، «قبله»: the week begins on Sunday, as the programme's does.
struct WeekPart { let title: String; let rows: [J] }
func weeksOf(_ rows: [J], today: Int) -> [WeekPart]? {
    let stamps: [Int] = rows.compactMap { dateId($0.s("id")) }
    guard !rows.isEmpty, stamps.count == rows.count, rows.count > 1 else { return nil }
    let this: Int = weekNumber(today)
    var parts: [[J]] = [[], [], [], []]
    for (at, row) in rows.enumerated() {
        let back: Int = this - weekNumber(stamps[at])
        parts[back < 0 ? 0 : min(3, back + 1)].append(row)
    }
    let titles: [String] = ["ما يأتي", "هذا الأسبوع", "الأسبوع الماضي", "قبله"]
    var out: [WeekPart] = []
    for at in parts.indices where !parts[at].isEmpty { out.append(WeekPart(title: titles[at], rows: parts[at])) }
    return out
}
/// Weeks counted from a Sunday long ago.
func weekNumber(_ stamp: Int) -> Int {
    let calendar = Calendar(identifier: .gregorian)
    let made: Date? = calendar.date(from: DateComponents(year: stamp / 10_000, month: stamp / 100 % 100, day: stamp % 100, hour: 12))
    let start: Date? = calendar.date(from: DateComponents(year: 2000, month: 1, day: 2, hour: 12))
    guard let made, let start else { return 0 }
    let days: Int = calendar.dateComponents([.day], from: start, to: made).day ?? 0
    return Int((Double(days) / 7).rounded(.down))
}

/* ——— The table, for a human eye and for the test that compares it with Android's (Tests/low.txt) ——— */
extension Low {
    private var livingSaid: String {
        switch living {
        case .nothing: return "—"
        case .trees(let n, let share): return "أشجار " + ar(n) + (share > 0 ? " والنامية " + ar(Int((share * 100).rounded())) + "٪" : "")
        case .seats(let rows, let girls, let needs):
            let names: [String] = rows.map { row in calledName(row.s("title") ?? "") + (needs.contains(row.s("id") ?? "") ? "*" : "") }
            return "شخوص: " + names.joined(separator: "، ") + (girls ? " (بنات)" : "")
        case .beads(let on, let of): return "خرزات " + ar(on) + " من " + ar(of)
        case .stages(let items): return "مراحل " + ar(items.count)
        case .stations:
            let list: [String] = (stations?.a("options") ?? []).dropFirst().filter { $0.i("badge") != nil }.map { ($0.s("label") ?? "") + " " + ar($0.i("badge") ?? 0) }
            return "محطّات " + list.joined(separator: " ") + "، المختار: " + (stations?.s("value") ?? "")
        case .prices(let list, let wallet): return "أسعار " + list.map { ar($0) }.joined(separator: " ") + "، وعنده " + ar(wallet)
        case .himself(let name): return "صاحبه: " + name
        }
    }
    private static func brief(_ block: J) -> String {
        switch block.type {
        case "section": return "«" + (block.s("title") ?? "") + "»" + (block.o("action").map { "(" + ($0.s("label") ?? "") + ")" } ?? "")
        case "rows", "lines": return "صفوف " + ar(block.a("rows").count) + (block.s("shape").map { "/" + $0 } ?? "")
        case "buttons", "pills", "add": return "أزرار: " + block.a("items").map { $0.s("label") ?? "" }.joined(separator: "، ")
        default: return block.type
        }
    }
    private var switchSaid: String? {
        guard let choices else { return nil }
        let kids: Bool = choices.type == "kids", all: [J] = kids ? choices.a("items") : choices.a("options")
        let names: [String] = all.map { one in
            let on: Bool = kids ? one.b("selected") : one.s("value") == choices.s("value")
            return (on ? "*" : "") + (one.s("name") ?? one.s("label") ?? "")
        }
        return "[" + names.joined(separator: " / ") + "]"
    }
    var told: String {
        func or(_ text: String) -> String { text.isEmpty ? "—" : text }
        let more: String = under.isEmpty ? "" : " + " + under.map { $0.s("label") ?? "" }.joined(separator: "، ")
        let pages: [String] = (garden == nil ? [] : ["garden"]) + page.map { Low.brief($0) }
        let great: String = switchSaid ?? or(big), pill: String = wallet == nil ? "—" : fruitsSaid(wallet ?? 0), deed: String = (seam?.label ?? "—") + more
        let page: String = or(pages.joined(separator: " · ")), last: String = or(end.map { $0.s("label") ?? "" }.joined(separator: "، "))
        let parts: [String] = [form.rawValue, name, great, or(line), livingSaid, pill, deed, page, last]
        return parts.map { $0.replacingOccurrences(of: "|", with: "/").replacingOccurrences(of: "\u{200F}", with: "") }.joined(separator: " | ")
    }
}
