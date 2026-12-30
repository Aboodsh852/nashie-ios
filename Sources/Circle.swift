import SwiftUI

// The circle that opens the site, at work: the teacher at its head, the students round the carpet (blue for the boys'
// halaqa, green for the girls'), and each place saying how its student's day stands. When one has been heard, their voice
// crosses to the teacher and the place stays lit.

enum Place { case waiting, present, late, absent, heard }
struct Seat: Identifiable { let id: String; let name: String; let letter: String; let girl: Bool; let place: Place; var me = false; var star = false; var action: J? = nil }

/// The seats of a sitting read from its own list: attendance from the choice on the row, a recitation from its mark.
func seatsOf(_ rows: [J]) -> [Seat]? {
    guard (2...14).contains(rows.count) else { return nil }
    var seats: [Seat] = []
    for row in rows {
        let segments = row.a("segments")
        guard let avatar = row.o("avatar"), segments.contains(where: { $0.o("action")?.s("name") == "setAttendance" }) else { return nil }
        let word = segments.first { $0.b("selected") }?.s("label")
        let place: Place
        if row.s("trailing") != nil { place = .heard } else { switch word { case "حاضر": place = .present; case "متأخّر": place = .late; case "غائب": place = .absent; default: place = .waiting } }
        seats.append(Seat(id: row.s("id") ?? "", name: row.s("title") ?? "", letter: avatar.s("letter") ?? "", girl: avatar.b("girl"), place: place, action: row.o("action")))
    }
    return seats
}
/// The sitting's screen with its circle in the place of the two counts, which it says better.
func withCircle(_ id: String, _ blocks: [J]) -> [J] {
    guard id == "today" || id == "home", let list = blocks.first(where: { $0.type == "rows" && seatsOf($0.a("rows")) != nil }), let seats = seatsOf(list.a("rows")), let at = blocks.firstIndex(where: { $0.type == "stats" }), seats.contains(where: { $0.place != .waiting }) else { return blocks }
    let came = seats.filter { $0.place != .absent && $0.place != .waiting }.count, heard = seats.filter { $0.place == .heard }.count
    let present: String = came == 0 ? "لم يحضر أحدٌ بعد" : "حضر \(ar(came)) من \(ar(seats.count))"
    let line: String = heard > 0 ? present + "، وسُمّع \(ar(heard))" : present
    var out = blocks
    out[at] = J(["type": "circle", "rows": list.raw["rows"] ?? [Any](), "line": line])
    // Whose turn it is comes first, then the circle.
    if out.indices.contains(at + 1), out[at + 1].type == "steps" { out.swapAt(at, at + 1) }
    return out
}
/// Both sides of the ring fill alike, the front last.
func seatAngles(_ count: Int) -> [Double] {
    guard count > 1 else { return [180] }
    // Few of them sit to the sides, clear of the teacher and of the carpet.
    let open = 38 + 7.5 * Double(max(0, 8 - count)), step = (360 - 2 * open) / Double(count - 1)
    return (0..<count).map { open + Double($0) * step }
}

struct HalaqaCircle: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let seats: [Seat]; let line: String?; let perform: (J?) -> Void
    @State private var open = false
    @State private var speaking: Int?
    @State private var voice: CGFloat = 0
    private var girls: Bool { seats.filter(\.girl).count * 2 > seats.count }
    private var heard: Set<String> { Set(seats.filter { $0.place == .heard }.map(\.id)) }
    var body: some View {
        WhiteCard(padding: 10) {
            GeometryReader { geo in
                ZStack {
                    carpet(geo.size)
                    teacher.position(x: geo.size.width / 2, y: 27)
                    ForEach(Array(seats.enumerated()), id: \.element.id) { index, seat in SeatFace(seat: seat) { perform(seat.action) }.position(spot(index, geo.size)) }
                    if let speaking { Circle().fill(Brand.green).frame(width: 14, height: 14).position(path(speaking, geo.size)).allowsHitTesting(false) }
                }
            }.frame(height: seats.count > 8 ? 330 : seats.count > 5 ? 290 : 262).frame(maxWidth: 440).frame(maxWidth: .infinity)
            if let line { Text(line).font(.titleS).foregroundStyle(p.greenInk).frame(maxWidth: .infinity).padding(.vertical, 4) }
        }
        .onAppear { withAnimation(still ? nil : .spring(response: 0.7, dampingFraction: 0.8)) { open = true } }
        .onChange(of: heard) { old, new in if !still, let id = new.subtracting(old).first, let index = seats.firstIndex(where: { $0.id == id }) { speak(index) } }
    }
    private func speak(_ index: Int) {
        voice = 0; speaking = index
        withAnimation(.easeInOut(duration: 1.1)) { voice = 1 }
        Task { try? await Task.sleep(nanoseconds: 1_150_000_000); speaking = nil }
    }
    private func spot(_ index: Int, _ size: CGSize) -> CGPoint {
        let angle = seatAngles(seats.count)[index] * .pi / 180, reach: CGFloat = open ? 1 : 0
        return CGPoint(x: size.width / 2 + size.width * 0.39 * CGFloat(sin(angle)) * reach, y: size.height * (0.47 - 0.36 * CGFloat(cos(angle)) * reach) + 8)
    }
    private func path(_ index: Int, _ size: CGSize) -> CGPoint { let from = spot(index, size); return CGPoint(x: from.x + (size.width / 2 - from.x) * voice, y: from.y + (30 - from.y) * voice) }
    private func carpet(_ size: CGSize) -> some View {
        let w = size.width * 0.5, h = size.height * 0.42
        return ZStack {
            Ellipse().fill(LinearGradient(colors: girls ? [Brand.greenStrong, Brand.greenMid] : [Brand.blue, Brand.blueMid], startPoint: .top, endPoint: .bottom)).frame(width: w, height: h)
            Ellipse().stroke(.white.opacity(0.55), lineWidth: 1.2).frame(width: w * 0.9, height: h * 0.9)
            Ellipse().stroke(.white.opacity(0.55), lineWidth: 1.2).frame(width: w * 0.82, height: h * 0.82)
            StarShape().fill(.white.opacity(0.16)).frame(width: h * 0.5, height: h * 0.5)
            StarShape().stroke(.white.opacity(0.3), lineWidth: 1.2).frame(width: h * 0.34, height: h * 0.34)
        }.scaleEffect(open ? 1 : 0.01).position(x: size.width / 2, y: size.height * 0.47)
    }
    private var teacher: some View {
        Image(systemName: "book").font(.system(size: 21, weight: .medium)).foregroundStyle(girls ? p.greenInk : p.accent).frame(width: 54, height: 54).background(p.card, in: Circle()).overlay(Circle().stroke(girls ? Brand.green : Brand.blue, lineWidth: 2)).accessibilityLabel("المعلّم")
    }
}

private struct SeatFace: View {
    @Environment(\.palette) private var p
    let seat: Seat; let tap: () -> Void
    private var said: String { switch seat.place { case .heard: return "سُمّع"; case .present: return "حاضر"; case .late: return "متأخّر"; case .absent: return "غائب"; case .waiting: return "" } }
    private var fill: Color { if seat.place == .heard { return Brand.greenStrong }; if seat.me { return Brand.blue }; return seat.place == .present || seat.place == .late ? p.accentSoft : p.card }
    private var empty: Bool { seat.place == .waiting || seat.place == .absent }
    var body: some View {
        Button(action: tap) {
            VStack(spacing: 2) {
                Text(seat.letter).font(.titleM).foregroundStyle(seat.place == .heard || seat.me ? .white : p.accent).frame(width: 46, height: 46).background(fill, in: Circle())
                    .overlay { Circle().stroke(empty ? p.muted.opacity(0.7) : seat.place == .heard ? Brand.green : Brand.blueMid, style: StrokeStyle(lineWidth: empty ? 1.6 : 2, dash: empty ? [5, 4] : [])) }
                    .opacity(seat.place == .absent ? 0.5 : 1)
                    .overlay(alignment: .bottomTrailing) { if seat.place == .heard { Image(systemName: "checkmark").font(.system(size: 9, weight: .bold)).foregroundStyle(Brand.greenStrong).frame(width: 18, height: 18).background(p.card, in: Circle()) } }
                    .overlay(alignment: .topTrailing) { if seat.star { StarShape().fill(Brand.green).frame(width: 14, height: 14).padding(2).background(p.card, in: Circle()) } }
                Text(seat.name).font(.labelS).foregroundStyle(seat.me ? p.accent : p.head).lineLimit(1)
            }.frame(width: 68)
        }.buttonStyle(Press()).disabled(seat.action == nil).accessibilityLabel("\(seat.name) \(said)")
    }
}
