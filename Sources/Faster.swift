import SwiftUI

// What a teacher does twelve times is done once: the whole halaqa present, and every plan that is ready approved. Each is
// the server's own command, sent one after another; a failure stops there and says who was left.

/// One row's command, and whose row it is.
struct Due: Identifiable { let id: String; let name: String; let girl: Bool; let action: J }

private func presentPart(_ row: J) -> J? { row.a("segments").first { $0.s("label") == "حاضر" && $0.o("action")?.s("name") == "setAttendance" } }
private func due(_ row: J, _ action: J) -> Due { Due(id: row.s("id") ?? "", name: row.s("title") ?? "", girl: row.o("avatar")?.b("girl") ?? false, action: action) }
/// Where the list of the attendance is among the blocks.
private func attendance(_ blocks: [J]) -> Int? { blocks.firstIndex { block in block.type == "rows" && block.a("rows").contains { $0.o("avatar") != nil && presentPart($0) != nil } } }

/// Whoever has leave for today: the server names him among what waits.
func awayToday(_ blocks: [J]) -> Set<String> {
    let leaves = blocks.flatMap { $0.a("rows") }.filter { ($0.s("id") ?? "").hasPrefix("leave-") && ($0.s("trailing") ?? "").contains("اليوم") }
    return Set(leaves.compactMap { $0.o("action")?.s("screen")?.components(separatedBy: "/").last })
}
/// Whoever has no mark yet. One who asked leave for today is not made present.
func unmarked(_ blocks: [J]) -> [Due] {
    guard let at = attendance(blocks) else { return [] }
    let away: Set<String> = awayToday(blocks)
    return blocks[at].a("rows").compactMap { (row: J) -> Due? in
        guard let action = presentPart(row)?.o("action"), row.s("trailing") == nil, !away.contains(row.s("id") ?? "") else { return nil }
        if row.a("segments").contains(where: { $0.b("selected") }) { return nil }
        return due(row, action)
    }
}
/// What puts them back as they were: once marked, the server gives the same choice a command that takes the mark away.
func unmarking(_ blocks: [J], _ ids: [String]) -> [Due] {
    guard let at = attendance(blocks) else { return [] }
    return blocks[at].a("rows").compactMap { (row: J) -> Due? in
        guard ids.contains(row.s("id") ?? ""), let part = presentPart(row), part.b("selected"), let action = part.o("action") else { return nil }
        guard let args = action.raw["args"] as? [Any], args.count > 2, args[2] is NSNull else { return nil }
        return due(row, action)
    }
}
private func approvePart(_ row: J) -> J? { row.a("segments").first { $0.o("action")?.s("name") == "approvePlans" && !$0.b("selected") } }
/// The plans the assistant has made ready, each waiting for the same word.
func unapproved(_ blocks: [J]) -> [Due] {
    blocks.flatMap { $0.a("rows") }.compactMap { (row: J) -> Due? in approvePart(row)?.o("action").map { due(row, $0) } }
}

/// The section's own button, or a section of its own where there is none.
private func headed(_ blocks: [J], _ at: Int, _ title: String, _ button: [String: Any]?) -> [J] {
    var out = blocks
    if at > 0, blocks[at - 1].type == "section" {
        var head = blocks[at - 1].raw
        if let button { head["action"] = button } else { head.removeValue(forKey: "action") }
        out[at - 1] = J(head)
    } else if let button { out.insert(J(["type": "section", "title": title, "action": button]), at: at) }
    return out
}
/// «اعتمد الكلّ (٥)» over the plans, when two or more are waiting.
func withApproval(_ id: String, _ blocks: [J]) -> [J] {
    let list = unapproved(blocks)
    guard id == "plan", list.count > 1, let at = blocks.firstIndex(where: { block in block.a("rows").contains { approvePart($0) != nil } }) else { return blocks }
    let question: [String: Any] = ["title": "اعتماد مقرّر \(studentsSaid(list))؟", "text": "يُعتمد كما أعدّه المساعد.", "yes": "اعتمد الكلّ"]
    let action: [String: Any] = ["type": "approveAll", "confirm": question]
    return headed(blocks, at, "ينتظر اعتمادك", ["label": "اعتمد الكلّ (\(ar(list.count)))", "action": action])
}
func studentsSaid(_ list: [Due]) -> String {
    if list.allSatisfy({ $0.girl }) { return counted(list.count, "طالبة", "طالبتين", "طالبات", "طالبةً") }
    return counted(list.count, "طالب", "طالبين", "طلاب", "طالباً")
}

/// The answer as it will read once the server has the mark: the place lights at the touch.
func shownPresent(_ answer: J, _ id: String) -> J {
    var raw = answer.raw
    guard var screen = raw["screen"] as? [String: Any], var blocks = screen["blocks"] as? [[String: Any]] else { return answer }
    for b in blocks.indices {
        guard var rows = blocks[b]["rows"] as? [[String: Any]] else { continue }
        for r in rows.indices where (rows[r]["id"] as? String) == id {
            guard var parts = rows[r]["segments"] as? [[String: Any]] else { continue }
            for s in parts.indices { parts[s]["selected"] = (parts[s]["label"] as? String) == "حاضر" }
            rows[r]["segments"] = parts
        }
        blocks[b]["rows"] = rows
    }
    screen["blocks"] = blocks
    raw["screen"] = screen
    return J(raw)
}

/// The answer as it will read once the server has one mark, whichever it is. The choice that is on then offers to take itself
/// away, as the server's own would.
func shownMarked(_ answer: J, _ args: [Any]) -> J {
    guard args.count > 2, let who = args[0] as? String else { return answer }
    let mark: String? = args[2] as? String
    var raw = answer.raw
    guard var screen = raw["screen"] as? [String: Any], var blocks = screen["blocks"] as? [[String: Any]] else { return answer }
    for b in blocks.indices {
        guard var rows = blocks[b]["rows"] as? [[String: Any]] else { continue }
        for r in rows.indices {
            guard let parts = rows[r]["segments"] as? [[String: Any]] else { continue }
            rows[r]["segments"] = parts.map { (part: [String: Any]) -> [String: Any] in markedPart(part, who, mark) }
        }
        blocks[b]["rows"] = rows
    }
    screen["blocks"] = blocks
    raw["screen"] = screen
    return J(raw)
}
private func markedPart(_ part: [String: Any], _ who: String, _ mark: String?) -> [String: Any] {
    let kinds: [String: String] = ["حاضر": "present", "متأخّر": "late", "غائب": "absent"]
    guard let kind = kinds[part["label"] as? String ?? ""], var action = part["action"] as? [String: Any], action["name"] as? String == "setAttendance" else { return part }
    guard var args = action["args"] as? [Any], args.count > 2, args[0] as? String == who else { return part }
    var out = part
    let on: Bool = kind == mark
    if on { args[2] = NSNull() } else { args[2] = kind }
    action["args"] = args
    out["action"] = action; out["selected"] = on
    return out
}

struct Outcome { var done: [Due] = []; var left: [Due] = []; var why = "" }
/// One after another; a failure stops there. What the phone kept to send later is done, as far as he is concerned.
@MainActor func inTurn(_ list: [Due], each: (Due) -> Void = { _ in }) async -> Outcome {
    var out = Outcome()
    for (at, one) in list.enumerated() {
        do {
            try await Session.shared.command(one.action.s("name") ?? "", one.action.raw["args"] as? [Any] ?? [])
            out.done.append(one); each(one)
        } catch {
            let kept = (error as? ApiError)?.code == "queued"
            if kept { out.done.append(one); each(one) }
            out.left = Array(list.dropFirst(kept ? at + 1 : at))
            out.why = kept ? "انقطع الاتصال، وما سُجّل يُرسل حين يعود." : error.localizedDescription
            return out
        }
    }
    return out
}
/// «بقي: سالم، كريم و٣ آخرون».
func leftSaid(_ left: [Due]) -> String {
    if left.isEmpty { return "" }
    let names = left.prefix(4).map(\.name).joined(separator: "، "), more = left.count - 4
    return " بقي: " + names + (more > 0 ? " و" + counted(more, "آخر", "اثنان", "آخرون", "آخرون") : "") + "."
}
/// «حضر واحد»، «حضر اثنان»، «حضر ٨».
func cameSaid(_ done: [Due]) -> String {
    let girls = !done.isEmpty && done.allSatisfy { $0.girl }, n = done.count
    if n == 1 { return girls ? "حضرت واحدة" : "حضر واحد" }
    if n == 2 { return girls ? "حضرت اثنتان" : "حضر اثنان" }
    return (girls ? "حضرت " : "حضر ") + ar(n)
}
/// What was done before it stopped, why it stopped, and who was left.
func stoppedSaid(_ begun: String, _ out: Outcome) -> String {
    let rest = out.why + leftSaid(out.left)
    return begun.isEmpty ? rest : begun + ". " + rest
}
