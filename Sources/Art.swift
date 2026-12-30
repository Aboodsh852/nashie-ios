import SwiftUI

// The site's own drawings (Resources/art.json), drawn here as curves: sharp at any size, with no network.
// A name that is not in the file draws nothing.

private struct ArtCurve { let path: Path; let fill: Color?; let ink: Color?; let pen: StrokeStyle; let clip: Path? }
private struct ArtPiece { let box: CGRect; let curves: [ArtCurve] }

@MainActor private enum Arts {
    private static var made: [String: ArtPiece] = [:]
    private static let raw: [String: Any] = {
        guard let url = Bundle.main.url(forResource: "art", withExtension: "json"), let data = try? Data(contentsOf: url) else { return [:] }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
    }()
    static func has(_ name: String) -> Bool { raw[name] != nil }
    static func of(_ name: String) -> ArtPiece? {
        if let piece = made[name] { return piece }
        guard let one = raw[name] as? [String: Any], let list = one["l"] as? [[String: Any]] else { return nil }
        let b: [CGFloat] = (one["b"] as? [NSNumber] ?? []).map { CGFloat($0.doubleValue) }
        guard b.count == 4, b[2] > 0, b[3] > 0 else { return nil }
        let piece = ArtPiece(box: CGRect(x: b[0], y: b[1], width: b[2], height: b[3]), curves: list.map { curve($0) })
        made[name] = piece
        return piece
    }
    private static func curve(_ q: [String: Any]) -> ArtCurve {
        let shade: Double = (q["o"] as? NSNumber)?.doubleValue ?? 1
        let width: CGFloat = CGFloat((q["w"] as? NSNumber)?.doubleValue ?? 0)
        let dash: [CGFloat] = (q["h"] as? [NSNumber] ?? []).map { CGFloat($0.doubleValue) }
        let pen = StrokeStyle(lineWidth: width, lineCap: .round, lineJoin: .round, dash: dash)
        let clip: Path? = (q["c"] as? String).flatMap { $0.isEmpty ? nil : path($0) }
        return ArtCurve(path: path(q["d"] as? String ?? ""), fill: colour(q["f"], shade), ink: colour(q["s"], shade), pen: pen, clip: clip)
    }
    private static func colour(_ value: Any?, _ shade: Double) -> Color? {
        guard let text = value as? String, text.count == 7, let number = UInt32(text.dropFirst(), radix: 16) else { return nil }
        return Color(hex: number).opacity(shade)
    }
    /// M, L, C and Z, with one space between everything.
    private static func path(_ text: String) -> Path {
        var out = Path()
        var n: [CGFloat] = []
        var op: Character = " "
        func run() {
            switch op {
            case "M": if n.count >= 2 { out.move(to: CGPoint(x: n[0], y: n[1])) }
            case "L": if n.count >= 2 { out.addLine(to: CGPoint(x: n[0], y: n[1])) }
            case "C": if n.count >= 6 { out.addCurve(to: CGPoint(x: n[4], y: n[5]), control1: CGPoint(x: n[0], y: n[1]), control2: CGPoint(x: n[2], y: n[3])) }
            case "Z": out.closeSubpath()
            default: break
            }
            n = []
        }
        for part in text.split(separator: " ") {
            if let value = Double(String(part)) { n.append(CGFloat(value)) } else if let letter = part.first { run(); op = letter }
        }
        run()
        return out
    }
}

/// One drawing. It keeps its proportions inside the frame it is given.
struct Art: View {
    let name: String
    /// Only this part of it, and without some of its curves: a scene whose own ground is not wanted where it stands.
    var part: CGRect?
    var without: Set<Int>
    init(_ name: String, part: CGRect? = nil, without: Set<Int> = []) { self.name = name; self.part = part; self.without = without }
    var body: some View { if let piece = Arts.of(name) { ArtCanvas(piece: piece, box: part ?? piece.box, without: without) } }
}
/// How large a drawing is in its own units, and where its (0,0) is in it.
@MainActor func artBox(_ name: String) -> CGRect { Arts.of(name)?.box ?? .zero }
private struct ArtCanvas: View {
    let piece: ArtPiece
    let box: CGRect
    let without: Set<Int>
    var body: some View {
        Canvas { context, size in
            var page = context
            let scale: CGFloat = min(size.width / box.width, size.height / box.height)
            page.scaleBy(x: scale, y: scale)
            page.translateBy(x: -box.minX, y: -box.minY)
            for at in piece.curves.indices where !without.contains(at) { draw(piece.curves[at], page) }
        }
        .environment(\.layoutDirection, .leftToRight)
        .aspectRatio(box.width / box.height, contentMode: .fit)
        .allowsHitTesting(false).accessibilityHidden(true)
    }
    private func draw(_ curve: ArtCurve, _ page: GraphicsContext) {
        var g = page
        if let clip = curve.clip { g.clip(to: clip) }
        if let fill = curve.fill { g.fill(curve.path, with: .color(fill)) }
        if let ink = curve.ink { g.stroke(curve.path, with: .color(ink), style: curve.pen) }
    }
}

/// A drawing on a pale ground of its own, by day and by night, so that white clothes and dark ones are both seen.
struct ArtGround: View {
    @Environment(\.palette) private var p
    let name: String
    var height: CGFloat = 150
    var round: CGFloat = 26
    var body: some View {
        if Arts.has(name) {
            Art(name).frame(height: height).padding(height > 100 ? 14 : 8)
                .background(p.dark ? Brand.blue100 : Brand.blue50, in: RoundedRectangle(cornerRadius: round, style: .continuous))
        }
    }
}

/// The girls' form of a scene for a girl. Where there is none, a girl reading or the mushaf alone: never a scene of boys.
@MainActor func artFor(_ name: String, girl: Bool) -> String {
    guard girl else { return name }
    let hers: [String: String] = ["halaqa": "halaqa-girls", "seat": "seat-girls", "growing": "growing-girl", "welcome-quran": "welcome-quran-girl", "welcome-family": "welcome-family-girl", "student-boy": "student-girl", "letters": "teacher-woman", "teacher-man": "teacher-woman"]
    guard let own = hers[name] else { return name }
    if Arts.has(own) { return own }
    return name == "growing" || name == "welcome-quran" ? "student-girl" : "mushaf-stand"
}
/// The drawing of an empty screen, told by the icon the server gives it; nil when none suits it.
@MainActor func artOf(icon: String?, girl: Bool) -> String? {
    let name: String
    switch icon {
    case "book", "mushaf", "plan": name = "mushaf-stand"
    case "calendar", "clock", "leave", "activity", "interview": name = "calendar"
    case "halaqa", "students", "child", "people": name = "seat"
    case "garden", "sprout", "gift", "market", "medal", "chest", "star": name = "growing"
    case "message", "bell", "inbox", "lesson", "notebook": name = "letters"
    default: return nil
    }
    let own = artFor(name, girl: girl)
    return Arts.has(own) ? own : nil
}
