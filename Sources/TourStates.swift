#if DEBUG
import SwiftUI

/// For the picture test only: the states of the four homes that the saved answers do not hold, made by editing those very
/// answers in the shape the server gives them. Every name and number is made up.
enum TourStates {
    /// The states of a role, in the order they are pictured. A word after «@» is how the phone itself stands.
    static func list(_ role: String) -> [String] {
        switch role {
        case "student": return ["portion", "ready", "heard", "heard-bare", "matn", "quests", "waiting", "blank", "fail", "crowd", "portion@big", "portion@huge", "portion@small", "portion@wide"]
        case "student-girl": return ["long", "heard", "portion@small"]
        case "parent": return ["reported", "homework", "absent", "excused", "bare", "off", "two", "three", "stages", "nobody", "reported@big", "homework@wide"]
        case "teacher": return ["one", "nine", "ten", "twelve", "twenty", "girls", "all", "noturn", "closed", "off", "nobody", "empty", "nine@big", "nine@small", "nine@wide"]
        case "admin": return ["off", "many", "calm", "off@big"]
        default: return []
        }
    }
    /// The state without how the phone stands.
    static func plain(_ name: String) -> String { String(name.split(separator: "@").first ?? "") }
    static func edit(_ state: String, _ key: String, _ raw: [String: Any]) -> [String: Any] {
        guard var screen = raw["screen"] as? [String: Any], let blocks = screen["blocks"] as? [[String: Any]] else { return raw }
        // The first screen alone, whichever name it is asked for by.
        guard ["home", "today", "overview"].contains(key) else { return raw }
        var out = raw
        switch Tour.role {
        case "student": screen["blocks"] = student(state, blocks, girl: false)
        case "student-girl": screen["blocks"] = student(state, blocks, girl: true)
        case "parent": screen["blocks"] = parent(state, blocks)
        case "admin": screen["blocks"] = admin(state, blocks)
        default: screen["blocks"] = teacher(state, blocks)
        }
        out["screen"] = screen
        if state == "calm", var shell = raw["shell"] as? [String: Any], var tabs = shell["tabs"] as? [[String: Any]] {
            for at in tabs.indices { tabs[at]["badge"] = 0 }
            shell["tabs"] = tabs; out["shell"] = shell
        }
        return out
    }
    private static func kind(_ block: [String: Any]) -> String { block["type"] as? String ?? "" }
    private static func without(_ blocks: [[String: Any]], _ gone: Set<String>) -> [[String: Any]] { blocks.filter { !gone.contains(kind($0)) } }
    private static func rows(_ list: [[String: Any]]) -> [String: Any] { ["type": "rows", "rows": list] }
    private static func section(_ title: String, _ sub: String? = nil) -> [String: Any] { var out: [String: Any] = ["type": "section", "title": title]; if let sub { out["sub"] = sub }; return out }

    /* ——— The student ——— */
    private static func step(_ label: String, _ icon: String, _ state: String) -> [String: Any] { ["label": label, "icon": icon, "state": state] }
    /// His portion of today: «الفتح ١–٥», the first of its steps behind him.
    static func portion(_ items: [(String, String)], done: Int, from: Int, to: Int, page: Int, girl: Bool) -> [String: Any] {
        let names: [String] = girl ? ["استمعي", "كرّري", "سمّعي"] : ["استمع", "كرّر", "سمّع"], icons: [String] = ["listen", "repeat", "mic"]
        let ways: [String] = girl ? ["ابدئي: استمعي", "تابعي: كرّري مع الإخفاء", "تابعي: سمّعي من حفظكِ"] : ["ابدأ: استمع", "تابع: كرّر مع الإخفاء", "تابع: سمّع من حفظك"]
        var steps: [[String: Any]] = [], lines: [[String: Any]] = []
        for n in 0..<3 { steps.append(step(names[n], icons[n], n < done ? "done" : n == done ? "now" : "next")) }
        for one in items { lines.append(["kind": one.0, "title": one.1]) }
        var out: [String: Any] = ["type": "steps", "eyebrow": "مقرّر اليوم", "title": items[0].1, "items": lines, "steps": steps]
        out["link"] = ["label": girl ? "افتحي مصحفكِ" : "افتح مصحفك", "action": ["type": "tab", "id": "mushaf"]] as [String: Any]
        if done < 3 {
            let wird: [String: Any] = ["type": "wird", "studentId": "NSH-1004", "from": from, "to": to, "page": page, "lastPage": page, "step": done, "label": items[0].1, "reciter": 6, "girl": girl]
            out["say"] = girl ? "اقرئي الآيات بصوتكِ، والكلمات تختفي شيئاً فشيئاً." : "اقرأ الآيات بصوتك، والكلمات تختفي شيئاً فشيئاً."
            out["primary"] = ["label": ways[done], "icon": icons[done], "action": wird] as [String: Any]
            out["secondary"] = ["label": "قرأتُه بلا خطوات", "icon": "check", "done": false, "action": ["type": "command", "name": "markHome", "args": ["NSH-1004"], "done": "أحسنت! قرأت وِردك"] as [String: Any]] as [String: Any]
        } else { out["ready"] = girl ? "أنتِ مستعدّة، بارك الله فيكِ" : "أنت مستعدّ، بارك الله فيك" }
        return out
    }
    private static let three: [(String, String)] = [("حفظ", "الفتح ١–٥"), ("مراجعة", "الواقعة ٧٩ – الحديد ٣"), ("متن", "تحفة الأطفال ٢٤–٢٥")]
    private static func verdict(_ bare: Bool, girl: Bool) -> [String: Any] {
        let lines: [[String: Any]] = [["label": "الفتح ١–٥", "text": "بلا علامةٍ واحدة", "tone": "green"], ["label": "الواقعة ٧٩ – الحديد ٣", "text": "بـ٤ علامات", "tone": "muted"]]
        var out: [String: Any] = ["type": "verdict", "eyebrow": girl ? "تقريركِ اليوم" : "تقريرك اليوم", "title": "ممتاز مرتفع · ٥ علامات", "stars": 5, "lines": lines]
        if !bare { out["big"] = "٩٥"; out["fruits"] = "+١٢ ثمرة"; out["action"] = ["type": "tab", "id": "garden"] }
        return out
    }
    private static func student(_ state: String, _ blocks: [[String: Any]], girl: Bool) -> [[String: Any]] {
        var hero: [String: Any] = blocks.first ?? [:]
        let rest: [[String: Any]] = without(blocks, ["hero", "empty", "steps"])
        let main: [String: Any] = girl ? portion([("حفظ", "الكهف ٥٤–٦١"), ("مراجعة", "الكهف ١٠٩ – مريم ١٦")], done: 0, from: 18054, to: 18061, page: 300, girl: true) : portion(three, done: 1, from: 48001, to: 48005, page: 511, girl: false)
        switch state {
        case "portion":
            let first: [[String: Any]] = [hero, main]
            return first + rest
        case "use":
            let first: [[String: Any]] = [hero, portion([("حفظ", "الأحقاف ١–٥")], done: 1, from: 46001, to: 46005, page: 502, girl: girl)]
            return first + rest
        case "ready":
            let first: [[String: Any]] = [hero, portion(three, done: 3, from: 48001, to: 48005, page: 511, girl: girl)]
            return first + rest
        case "heard", "heard-bare":
            hero["text"] = nil
            var coming: [String: Any] = portion([("حفظ", "الفتح ٦–١٠")], done: 0, from: 48006, to: 48010, page: 511, girl: girl)
            coming["eyebrow"] = girl ? "استعدّي للقاء الاثنين" : "استعدّ للقاء الاثنين"; coming["secondary"] = nil
            let first: [[String: Any]] = [hero, verdict(state == "heard-bare", girl: girl), coming]
            return first + rest
        case "matn":
            var alone: [String: Any] = portion([("متن", "تحفة الأطفال ٢٤–٢٥")], done: 1, from: 0, to: 0, page: 1, girl: girl)
            alone["steps"] = [Any](); alone["primary"] = nil; alone["say"] = nil
            let first: [[String: Any]] = [hero, alone]
            return first + rest
        case "quests":
            let quests: [[String: Any]] = [["id": "q1", "title": "اقرأ وِردك", "sub": "الخطوات الثلاث كلّها", "icon": "check", "tone": "green", "trailing": "+٣"], ["id": "q2", "title": "راجع مع أهلك", "sub": "خمس دقائق تكفي", "icon": "flag", "tone": "blue", "trailing": "+٢"]]
            let lessons: [[String: Any]] = [["id": "l1", "title": "أحكام النون الساكنة", "sub": "في اللقاء", "icon": "lesson", "tone": "blue", "trailing": "الاثنين"], ["id": "l2", "title": "شاهد: المدود", "sub": "درسٌ مصوّر", "icon": "play", "tone": "green", "action": ["type": "link", "url": "https://nashie.example"] as [String: Any]]]
            var heading: [String: Any] = section("دروس الحلقة")
            heading["action"] = ["label": "كلّ الدروس", "action": ["type": "open", "screen": "lessons", "title": "دروس الحلقة"] as [String: Any]] as [String: Any]
            let garden: [String: Any] = ["type": "meter", "label": "بستان الحلقة هذا الشهر", "value": 64, "max": 100, "text": "٦٤٪", "tone": "green"]
            hero["pill"] = "حافظٌ مثابر"
            let first: [[String: Any]] = [hero, main, section("مهامّ اليوم"), rows(quests), heading, rows(lessons)], last: [[String: Any]] = [garden]
            return first + rest + last
        case "long":
            hero["name"] = "فاطمة الزهراء"
            let names: [(String, String)] = [("حفظ", "آل عمران ١٩٥ – النساء ٦"), ("مراجعة بعيدة", "الأعراف ١٨٨ – الأنفال ٢٥"), ("متن", "تحفة الأطفال ٢٤–٢٥")]
            let first: [[String: Any]] = [hero, portion(names, done: 0, from: 3195, to: 4006, page: 76, girl: true)]
            return first + rest
        case "waiting": return [["type": "empty", "icon": "sprout", "title": "لا طالب مقبول بعد", "text": "تظهر واجهتك بعد القبول النهائي في البرنامج."]]
        case "crowd":
            var mates: [[String: Any]] = [["name": girl ? "أنتِ" : "أنت", "girl": girl, "me": true]]
            for name in twenty.prefix(15) { mates.append(["name": name.0, "girl": girl, "me": false]) }
            var out: [[String: Any]] = [hero, main]
            for one in rest { if kind(one) == "mates" { out.append(["type": "mates", "items": mates]) } else { out.append(one) } }
            return out
        default: return blocks
        }
    }

    /* ——— The parent ——— */
    private static func kid(_ id: String, _ name: String, _ girl: Bool, _ status: String, _ on: Bool) -> [String: Any] { ["id": id, "name": name, "girl": girl, "status": status, "selected": on, "action": ["type": "param", "key": "student", "value": id] as [String: Any]] }
    private static func parent(_ state: String, _ blocks: [[String: Any]]) -> [[String: Any]] {
        let hero: [String: Any] = blocks.first ?? [:], rest: [[String: Any]] = without(blocks, ["hero", "stats"])
        func day(_ came: String, _ mark: String = "—") -> [String: Any] { ["type": "stats", "items": [["label": "الحضور", "value": came, "tone": "blue"], ["label": "اليوم", "value": mark, "tone": "green"]]] }
        func note(_ title: String, _ text: String, _ tone: String, _ icon: String, _ way: String) -> [String: Any] { ["type": "note", "tone": tone, "icon": icon, "title": title, "text": text, "action": ["label": way, "action": ["type": "tab", "id": "notebook"]] as [String: Any]] }
        let homework: [String: Any] = note("ما يحتاجه في البيت", "يراجع الفتح ٦–١٠", "blue", "listen", "سمّعوا له في البيت")
        switch state {
        case "reported":
            let first: [[String: Any]] = [hero, day("حضر", "٩٥"), verdict(false, girl: false), homework]
            return first + rest
        case "bare":
            let first: [[String: Any]] = [hero, day("حضر", "٥"), verdict(true, girl: false)]
            return first + rest
        case "homework":
            let ways: [[String: Any]] = [["label": "وفّيتُ بها", "selected": false, "tone": "green", "action": ["type": "tab", "id": "home"]], ["label": "اعتذار", "selected": false, "action": ["type": "tab", "id": "home"]]]
            let ask: [String: Any] = ["id": "red-9", "title": "بشر يطلب «نزهةٌ عائلية»", "sub": "٤٠ ثمرة · أمس", "icon": "gift", "tone": "green", "segments": ways]
            let first: [[String: Any]] = [hero, section("تحتاجكم"), rows([ask]), day("لم يُسجّل الحضور بعد"), homework]
            return first + rest
        case "absent":
            let first: [[String: Any]] = [hero, note("غاب بشر الأحد", "أخبروا المعلّم بالسبب بضغطتين.", "warn", "leave", "اذكر السبب"), day("غاب"), homework]
            return first + rest
        case "excused":
            let first: [[String: Any]] = [hero, day("مستأذن")]
            return first + rest
        case "off":
            let first: [[String: Any]] = [hero]
            return first + rest
        case "two":
            let kids: [String: Any] = ["type": "kids", "items": [kid("NSH-1003", "لينا", true, "", true), kid("NSH-1004", "بشر", false, "في الحلقة", false)]]
            let first: [[String: Any]] = [hero, kids, day("حضرت"), note("ما يحتاجه في البيت", "تراجع الكهف ٥٤–٦١", "blue", "listen", "سمّعوا له في البيت")]
            return first + rest
        case "three":
            let kids: [String: Any] = ["type": "kids", "items": [kid("NSH-1004", "عبد الرحمن", false, "٩٥", true), kid("NSH-1003", "فاطمة الزهراء", true, "مستأذنة", false), kid("NSH-1005", "سالم", false, "في الحلقة", false)]]
            let first: [[String: Any]] = [hero, kids, day("حضر", "٩٥"), verdict(false, girl: false)]
            return first + rest
        case "stages":
            let names: [String] = ["استلام الطلب", "التدقيق الأولي", "لقاء التعارف والاختبار", "تحديد المستوى والحلقة", "قرار لجنة القبول", "استكمال الإجراءات", "القبول النهائي"]
            var items: [[String: Any]] = []
            for (at, name) in names.enumerated() {
                var one: [String: Any] = ["label": name, "state": at < 2 ? "done" : at == 2 ? "now" : "next"]
                if at == 2 { one["text"] = "نتّصل بكم لتحديد موعد اللقاء." }
                items.append(one)
            }
            let another: [[String: Any]] = rest.filter { ($0["rows"] as? [[String: Any]])?.first?["id"] as? String == "another" }
            let road: [String: Any] = ["type": "stages", "items": items], first: [[String: Any]] = [hero, section("طلب بشر"), road]
            return first + another
        case "nobody":
            let way: [String: Any] = ["label": "قدّم طلباً", "action": ["type": "tab", "id": "home"]]
            let none: [String: Any] = ["type": "empty", "icon": "inbox", "title": "لا طلبات بعد", "text": "يظهر هنا طلب انضمام ابنك أو ابنتك بعد إرساله، وتتابعه مرحلةً مرحلة.", "action": way]
            return [none]
        default: return blocks
        }
    }

    /* ——— The teacher ——— */
    private static let twenty: [(String, String)] = [("بشر", "heard"), ("سالم", "heard"), ("كريم", "came"), ("وائل", "came"), ("رامي", "heard"), ("أنس", "came"), ("زيد", "absent"), ("نبيل", ""), ("هاني", "came"), ("فارس", "came"), ("ليث", "came"), ("عمر", ""), ("بلال", "came"), ("حمزة", "heard"), ("طارق", "came"), ("يزن", ""), ("سيف", "came"), ("آدم", "came"), ("إياد", "absent"), ("مجد", "came")]
    private static let seven: [(String, String)] = [("لينا", "heard"), ("سمر", "came"), ("هالة", "came"), ("وفاء", "came"), ("نجاة", ""), ("رنا", "came"), ("دانا", "heard")]
    static func row(_ name: String, _ state: String, girl: Bool, open: Bool = true) -> [String: Any] {
        let id: String = "t-" + name
        var segments: [[String: Any]] = []
        for (label, kind, tone) in [("حاضر", "present", "green"), ("متأخّر", "late", "blue"), ("غائب", "absent", "warn")] {
            let on: Bool = kind == "present" ? state == "came" || state == "heard" : kind == state
            let act: [String: Any] = ["type": "command", "name": "setAttendance", "args": [id, "2026-12-27", kind, "المعلّم"]]
            segments.append(["label": label, "selected": on, "tone": tone, "action": act])
        }
        let letter: String = String(name.prefix(1)), avatar: [String: Any] = ["letter": letter, "girl": girl], way: [String: Any] = ["type": "open", "screen": "student/" + id, "title": name]
        var out: [String: Any] = ["id": id, "title": name, "sub": state == "heard" ? "ممتاز · علامتان" : "حفظ: القمر ٣–٩", "avatar": avatar, "action": way]
        if state == "heard" { out["trailing"] = "٩٥" }
        if open { out["segments"] = segments }
        return out
    }
    /// The first so many of the halaqa, for the draw's own pictures.
    static func crowd(_ n: Int) -> [[String: Any]] {
        var out: [[String: Any]] = []
        for one in twenty.prefix(n) { out.append(row(one.0, one.1, girl: false)) }
        return out
    }
    private static func teacher(_ state: String, _ blocks: [[String: Any]]) -> [[String: Any]] {
        let girl: Bool = state == "girls"
        let head: [[String: Any]] = blocks.filter { kind($0) == "hero" || kind($0) == "filter" }
        let tail: [[String: Any]] = Array(blocks.drop(while: { $0["title"] as? String != "بانتظارك" })), buttons: [[String: Any]] = blocks.filter { kind($0) == "buttons" }
        func sitting(_ list: [(String, String)], next: String?, open: Bool = true) -> [[String: Any]] {
            let came: Int = list.filter { $0.1 == "came" || $0.1 == "heard" }.count, heard: Int = list.filter { $0.1 == "heard" }.count
            var all: [[String: Any]] = []
            for one in list { all.append(row(one.0, one.1, girl: girl, open: open)) }
            var names: [String: Any] = rows(all)
            if list.count > 8 { names["searchable"] = "ابحث عن طالب" }
            let counts: [[String: Any]] = [["label": "حضر", "value": ar(came), "of": ar(list.count), "tone": "blue"], ["label": "سُمّع", "value": ar(heard), "of": ar(list.count), "tone": "green"]]
            var out: [[String: Any]] = [["type": "stats", "items": counts]]
            if let next {
                let span: [String: Any] = ["kind": "quran", "from": 46001, "to": 46005]
                let target: [String: Any] = ["studentId": "t-" + next, "studentName": next, "girl": girl, "by": "المعلّم", "home": false, "portionType": "hifz", "label": "الأحقاف ١–٥", "span": span, "page": 502, "lastPage": 502]
                let act: [String: Any] = ["type": "recite", "target": target], main: [String: Any] = ["label": "ابدأ التسميع", "icon": "mic", "action": act]
                let turn: [String: Any] = ["type": "steps", "eyebrow": "التالي في الدور", "title": next, "say": girl ? "حفظ: الكهف ٥٤–٦١" : "حفظ: القمر ٣–٩", "steps": [Any](), "primary": main]
                out.append(turn)
            }
            if open { out.append(section("الحضور")) }
            out.append(names)
            return out
        }
        func note(_ title: String, _ text: String, _ tone: String, _ action: [String: Any]?) -> [String: Any] { var out: [String: Any] = ["type": "note", "tone": tone, "icon": tone == "green" ? "check" : "calendar", "title": title, "text": text]; out["action"] = action; return out }
        let three: [(String, String)] = [("بشر", "came"), ("سالم", "came"), ("كريم", "came")]
        switch state {
        case "one": return head + sitting([("سالم", "came")], next: "سالم") + tail
        case "nine": return head + sitting(Array(twenty.prefix(9)), next: "أنس") + tail
        case "ten": return head + sitting(Array(twenty.prefix(10)), next: "أنس") + tail
        case "twelve": return head + sitting(Array(twenty.prefix(12)), next: "أنس") + tail
        case "twenty": return head + sitting(twenty, next: "أنس") + tail
        case "girls": return blocks.filter { kind($0) == "hero" } + sitting(seven, next: "هالة") + buttons
        case "all": return head + sitting(three.map { ($0.0, "heard") }, next: nil) + tail
        case "noturn": return head + sitting(Array(twenty.prefix(7)), next: nil) + tail
        case "closed":
            let back: [String: Any] = ["label": "أعد فتحه", "action": ["type": "tab", "id": "today"]], told: [[String: Any]] = [note("خُتم لقاء اليوم", "سُمّع ٣ من ٣.", "green", back)]
            return head + told + sitting(three.map { ($0.0, "heard") }, next: nil, open: false)
        case "off":
            let told: [[String: Any]] = [note("اللقاء القادم الأحد", "جهّز المقرّر وسجّل من الآن ما يلزم.", "blue", nil)]
            return head + told + sitting(three.map { ($0.0, "") }, next: nil, open: false)
        case "nobody":
            let none: [[String: Any]] = [["type": "empty", "icon": "halaqa", "title": "لا حلقة بعد", "text": "تظهر هنا حلقتك حين تُسنَد إليك."]]
            return blocks.filter { kind($0) == "hero" } + none
        case "empty": return head + sitting([], next: nil) + buttons
        default: return blocks
        }
    }

    /* ——— The administration ——— */
    private static func admin(_ state: String, _ blocks: [[String: Any]]) -> [[String: Any]] {
        func isToday(_ b: [String: Any]) -> Bool { (b["items"] as? [[String: Any]])?.first?["label"] as? String == "حضر اليوم" }
        switch state {
        case "off": return blocks.filter { !isToday($0) }
        case "many":
            let counts: [[String: Any]] = [["label": "حضر اليوم", "value": "١١٢", "of": "١٥٠", "tone": "blue"], ["label": "سُمّع اليوم", "value": "٧٤", "of": "١٥٠", "tone": "green"]]
            var out: [[String: Any]] = []
            for one in blocks { if isToday(one) { out.append(["type": "stats", "items": counts]) } else { out.append(one) } }
            return out
        case "calm":
            var out: [[String: Any]] = []
            var skip = false
            for one in blocks {
                if skip { skip = false; continue }
                if one["title"] as? String == "يحتاجون متابعة" { skip = true; continue }
                out.append(one)
            }
            return out
        default: return blocks
        }
    }
}
#endif
