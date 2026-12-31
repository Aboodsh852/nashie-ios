#if DEBUG
import SwiftUI

/// For the picture test only: the inner screens where the saved answers do not reach, «which~state@how the phone stands».
enum TourInner {
    static func list(_ role: String) -> [String] {
        switch role {
        case "student":
            return ["garden~0", "garden~1", "garden~4", "garden~7", "garden~15", "garden~22", "garden~30", "garden~all", "garden@small", "garden@big", "garden@wide", "market|student=NSH-1004@small", "market|student=NSH-1004@big", "medals|student=NSH-1004@small", "medals|student=NSH-1004~none", "account@small", "garden~fail"]
        case "student-girl": return ["garden~chest", "medals|student=NSH-1003@huge"]
        case "parent": return ["file@small", "file@big", "file~ten", "notebook~signed", "notebook@offline", "alerts@offline", "alerts~old", "words|student=NSH-1004@huge", "thread|student=NSH-1004@big", "file@wide", "day|date=2026-12-23|student=NSH-1004@small"]
        case "teacher": return ["halaqa@small", "halaqa@big", "halaqa~eight", "halaqa~girls", "halaqa~alone", "student/NSH-1001@small", "student/NSH-1001@big", "student/NSH-1001~thirty", "plan@huge", "plan@wide", "staff-thread/NSH-1001~fresh", "students@offline"]
        case "admin": return ["application/NSH-1017@small", "application/NSH-1017@big", "applications@small", "applications~closed", "halaqas@big", "admin-halaqa/h-asim@small", "settings@offline"]
        default: return []
        }
    }
    static func twist(_ name: String) -> String { name.split(separator: "@")[0].split(separator: "~").dropFirst().first.map(String.init) ?? "as-is" }
    /// A name a picture can bear.
    static func said(_ name: String) -> String {
        let bare: String = name.replacingOccurrences(of: "|student=NSH-1004", with: "").replacingOccurrences(of: "|student=NSH-1003", with: "")
        return String(bare.map { $0.isLetter || $0.isNumber ? $0 : "-" })
    }
    private static func kind(_ block: [String: Any]) -> String { block["type"] as? String ?? "" }
    private static func remade(_ blocks: [[String: Any]], _ type: String, _ change: (inout [String: Any]) -> Void) -> [[String: Any]] {
        blocks.map { block in guard kind(block) == type else { return block }; var out = block; change(&out); return out }
    }
    static func edit(_ twist: String, _ key: String, _ raw: [String: Any]) -> [String: Any] {
        guard twist != "as-is", !["home", "today", "overview"].contains(key), var screen = raw["screen"] as? [String: Any], var blocks = screen["blocks"] as? [[String: Any]] else { return raw }
        switch twist {
        case "0", "1", "4", "7", "15", "22", "30":
            let juz: Int = Int(twist) ?? 0, part: Double = juz == 30 ? 0 : juz == 15 ? 0.9 : 0.4
            blocks = remade(blocks, "garden") { $0["juz"] = juz; $0["part"] = part }
        case "all": blocks = remade(blocks, "garden") { $0["decor"] = ["flowers", "lantern", "bench", "birds", "palm", "fountain", "stream", "arch", "well", "moon", "stars", "kite", "sign"] }
        case "chest": blocks.insert(["type": "chest", "title": "صندوق الكرم", "text": "افتحيه لتري ما فيه", "action": ["type": "command", "name": "openChest", "args": [Any]()] as [String: Any]], at: 1)
        case "none": blocks = remade(blocks, "rows") { block in block["rows"] = (block["rows"] as? [[String: Any]] ?? []).map { row in var out = row; out["tone"] = "muted"; out["trailing"] = nil; return out } }
        case "ten", "thirty":
            let n: String = twist == "ten" ? "١٠" : "٣٠"
            blocks = remade(blocks, "stats") { block in block["items"] = (block["items"] as? [[String: Any]] ?? []).enumerated().map { at, item in var out = item; if at == 0 { out["value"] = n }; return out } }
        case "signed": blocks = remade(blocks, "note") { $0["title"] = "وُقّع دفتر هذا الأسبوع"; $0["text"] = "جزاكم الله خيراً على المتابعة."; $0["action"] = nil }
        case "old": blocks = blocks.filter { kind($0) != "buttons" }
        case "eight", "girls":
            let many: [[String: Any]] = TourStates.crowd(twist == "eight" ? 8 : 5).map { one in
                var row: [String: Any] = ["id": one["id"] ?? "", "title": one["title"] ?? "", "sub": "٣ جزء · السلسلة ٤", "trailing": "٨٨", "action": ["type": "open", "screen": "student/x"]]
                var avatar: [String: Any] = one["avatar"] as? [String: Any] ?? [:]
                avatar["girl"] = twist == "girls"; row["avatar"] = avatar
                return row
            }
            if let last = blocks.lastIndex(where: { kind($0) == "rows" }) { blocks[last]["rows"] = many }
        case "alone": blocks = blocks.filter { kind($0) != "filter" }
        case "fresh":
            blocks = remade(blocks, "chat") { block in
                var list: [[String: Any]] = block["messages"] as? [[String: Any]] ?? []
                list.append(["id": "x1", "by": "وليّ أمر سالم", "text": "السلام عليكم، كيف كان تسميع سالم هذا الأسبوع؟", "when": "أمس", "mine": false])
                list.append(["id": "x2", "by": "وليّ أمر سالم", "text": "وهل نعيد المراجعة في البيت؟", "when": "أمس", "mine": false])
                block["messages"] = list
            }
            blocks.append(["type": "buttons", "items": [["label": "قرأتُها", "style": "ghost", "action": ["type": "command", "name": "readMessages", "args": [["x1", "x2"]]] as [String: Any]] as [String: Any]]])
        case "closed":
            blocks = remade(blocks, "filter") { $0["value"] = "closed" }
            blocks = blocks.filter { kind($0) != "rows" } + [["type": "empty", "icon": "inbox", "title": "لا طلبات هنا"]]
        default: break
        }
        screen["blocks"] = blocks
        var out = raw
        out["screen"] = screen
        return out
    }
}
#endif
