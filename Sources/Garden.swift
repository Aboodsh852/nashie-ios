import SwiftUI

/// The flat garden: a tree for every juz held; the one in progress grows with the portion held of it.
struct GardenView: View {
    let b: J
    @State private var grow: CGFloat = 0
    @State private var resting = false
    var body: some View {
        let juz = b.i("juz") ?? 0, part = CGFloat(min(1, max(0, b.d("part") ?? 0))), decor = Set(b.strings("decor"))
        VStack(spacing: 0) {
            // The wind passes for a while, then the garden rests.
            TimelineView(.animation(minimumInterval: 1.0 / 20, paused: resting || UIAccessibility.isReduceMotionEnabled)) { timeline in
                let sway = sin(timeline.date.timeIntervalSinceReferenceDate * 1.2)
                Canvas { context, size in
                    var hill = Path(); hill.move(to: CGPoint(x: 0, y: size.height * 0.46)); hill.addCurve(to: CGPoint(x: size.width, y: size.height * 0.38), control1: CGPoint(x: size.width * 0.3, y: size.height * 0.3), control2: CGPoint(x: size.width * 0.7, y: size.height * 0.56)); hill.addLine(to: CGPoint(x: size.width, y: size.height)); hill.addLine(to: CGPoint(x: 0, y: size.height)); hill.closeSubpath()
                    context.fill(hill, with: .linearGradient(Gradient(colors: [Brand.greenLeaf, Brand.greenStrong]), startPoint: CGPoint(x: 0, y: size.height * 0.3), endPoint: CGPoint(x: 0, y: size.height)))
                    var near = Path(); near.move(to: CGPoint(x: 0, y: size.height * 0.78)); near.addCurve(to: CGPoint(x: size.width, y: size.height * 0.7), control1: CGPoint(x: size.width * 0.35, y: size.height * 0.62), control2: CGPoint(x: size.width * 0.65, y: size.height * 0.88)); near.addLine(to: CGPoint(x: size.width, y: size.height)); near.addLine(to: CGPoint(x: 0, y: size.height)); near.closeSubpath()
                    context.fill(near, with: .linearGradient(Gradient(colors: [Brand.greenMid, Brand.greenDeep]), startPoint: CGPoint(x: 0, y: size.height * 0.62), endPoint: CGPoint(x: 0, y: size.height)))
                    // A young garden has few places, and its trees stand near and tall; the places grow with it, up to the thirty.
                    let places = juz < 6 ? 6 : juz < 12 ? 12 : juz < 20 ? 20 : 30
                    let perRow = places == 6 ? 3 : places == 12 ? 4 : places == 20 ? 5 : 6
                    let tall: CGFloat = places == 6 ? 2.3 : places == 12 ? 1.6 : places == 20 ? 1.25 : 1
                    for index in 0..<places {
                        let row = index / perRow, col = index % perRow
                        let depth = CGFloat(row + 1) / CGFloat(places / perRow)
                        let x = size.width - (CGFloat(col) + 0.5 + (row % 2 == 1 ? 0.25 : -0.1)) * size.width / CGFloat(perRow)
                        let y = size.height * (0.42 + 0.55 * depth)
                        let scale = 0.55 + 0.5 * depth
                        if index <= juz {
                            let height = scale * tall * 34 * grow * (index == juz ? 0.25 + 0.75 * part : 1)
                            tree(&context, CGPoint(x: x, y: y), height, CGFloat(sway) * (1.5 + depth), index < juz && index % 3 == 2 ? Brand.green : Brand.greenStrong, fruited: index < juz && index % 2 == 0)
                        } else { context.fill(dot(CGPoint(x: x, y: y), 2.5 * scale), with: .color(Brand.greenDeep.opacity(0.5))) }
                    }
                    if decor.contains("flowers") { for i in 0..<9 { let at = CGPoint(x: size.width * (CGFloat(i) + 0.5) / 9, y: size.height - 14 - CGFloat(i % 2) * 6); for k in 0..<5 { let a = Double(k) * 2 * Double.pi / 5; let petal = CGPoint(x: at.x + CGFloat(cos(a)) * 3.3, y: at.y + CGFloat(sin(a)) * 3.3); context.fill(dot(petal, 3), with: .color(.white)) }; context.fill(dot(at, 2.4), with: .color(Brand.blue)) } }
                    if decor.contains("lantern") { let at = CGPoint(x: size.width * 0.14, y: size.height * 0.62); context.stroke(Path { $0.move(to: at); $0.addLine(to: CGPoint(x: at.x, y: at.y + 46)) }, with: .color(Brand.navy), lineWidth: 2.5); context.fill(dot(at, 15), with: .color(.white.opacity(0.3))); context.fill(dot(at, 6), with: .color(.white)) }
                    if decor.contains("bench") { let at = CGPoint(x: size.width * 0.8, y: size.height * 0.9); context.fill(Path(CGRect(x: at.x - 22, y: at.y - 14, width: 44, height: 4)), with: .color(Brand.navy)); context.fill(Path(CGRect(x: at.x - 22, y: at.y - 6, width: 44, height: 4)), with: .color(Brand.navy)); context.fill(Path(CGRect(x: at.x - 18, y: at.y - 6, width: 3, height: 12)), with: .color(Brand.navy)); context.fill(Path(CGRect(x: at.x + 15, y: at.y - 6, width: 3, height: 12)), with: .color(Brand.navy)) }
                }.environment(\.layoutDirection, .leftToRight)
            }
        }
        .background(LinearGradient(colors: [Brand.blueDeep, Brand.blue, Brand.blue300], startPoint: .top, endPoint: .bottom))
        .onAppear { withAnimation(.spring(response: 1.4, dampingFraction: 0.72)) { grow = 1 } }
        .task { try? await Task.sleep(nanoseconds: 20_000_000_000); resting = true }
    }

    private func dot(_ centre: CGPoint, _ radius: CGFloat) -> Path { Path(ellipseIn: CGRect(x: centre.x - radius, y: centre.y - radius, width: radius * 2, height: radius * 2)) }

    private func tree(_ context: inout GraphicsContext, _ base: CGPoint, _ height: CGFloat, _ lean: CGFloat, _ leaf: Color, fruited: Bool) {
        guard height > 0 else { return }
        let top = CGPoint(x: base.x + lean, y: base.y - height), r = height * 0.42
        context.stroke(Path { $0.move(to: base); $0.addLine(to: top) }, with: .color(Brand.greenDeep), style: StrokeStyle(lineWidth: height * 0.13, lineCap: .round))
        for (dx, dy, k) in [(0.0, 0.0, 1.0), (-0.7, 0.25, 0.78), (0.7, 0.25, 0.78)] as [(CGFloat, CGFloat, CGFloat)] { let centre = CGPoint(x: top.x + dx * r, y: top.y + dy * r); context.fill(dot(centre, r * k), with: .color(leaf)) }
        context.fill(dot(CGPoint(x: top.x - r * 0.28, y: top.y - r * 0.3), r * 0.42), with: .color(Brand.green200.opacity(0.55)))
        if fruited { for i in 0...3 { let a = Double(i) * 1.6 + 0.4; let at = CGPoint(x: top.x + CGFloat(cos(a)) * r * 0.7, y: top.y + CGFloat(sin(a)) * r * 0.6); context.fill(dot(at, height * 0.05), with: .color(.white)) } }
    }
}
