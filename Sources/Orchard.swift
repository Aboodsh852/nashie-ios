import SwiftUI
import Accelerate
import ImageIO

// «بستاني» as it would be seen: pictures of real trees, all taken by one camera under one sun, laid by garden.json. Where each
// tree stands is Android's own reckoning, number for number. A scene is painted once, away from the screen's own work, into one
// picture, and kept; nothing here is ever mirrored, whichever way the words run.

/* ——— What the pictures are ——— */
struct GardenPicture { let size: CGSize; let foot: CGPoint; let ppm: CGFloat; let tall: CGFloat; let high: CGFloat; let at: CGPoint; let board: CGRect? }
struct GardenThing { let xs: [CGFloat]; let y: CGFloat; let high: CGFloat; let wide: CGFloat }
enum GardenBook {
    static let folder: URL? = Bundle.main.resourceURL?.appendingPathComponent("garden", isDirectory: true)
    private static let raw: [String: Any] = {
        guard let url = folder?.appendingPathComponent("garden.json"), let data = try? Data(contentsOf: url) else { return [:] }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:]
    }()
    private static func number(_ value: Any?, _ other: CGFloat = 0) -> CGFloat { (value as? NSNumber).map { CGFloat($0.doubleValue) } ?? other }
    private static func numbers(_ value: Any?) -> [CGFloat] { (value as? [NSNumber] ?? []).map { CGFloat($0.doubleValue) } }
    static let whole: CGFloat = number(raw["whole"], 4.2)
    static let haze: [Double] = filled(numbers(raw["haze"]), [0.7, 0.82, 0.93])
    private static let night: [String: Any] = raw["night"] as? [String: Any] ?? [:]
    static let saturation: Double = Double(number(night["saturation"], 0.44))
    static let multiply: [Double] = filled(numbers(night["multiply"]), [0.33, 0.5, 0.83])
    private static func filled(_ given: [CGFloat], _ other: [Double]) -> [Double] { given.count == 3 ? given.map { Double($0) } : other }
    static let pictures: [String: GardenPicture] = {
        var out: [String: GardenPicture] = [:]
        for (name, value) in raw["pictures"] as? [String: Any] ?? [:] {
            guard let one = value as? [String: Any] else { continue }
            let size: [CGFloat] = numbers(one["size"]), foot: [CGFloat] = numbers(one["foot"]), at: [CGFloat] = numbers(one["at"])
            guard size.count == 2, size[0] > 0, size[1] > 0 else { continue }
            let corners: [[CGFloat]] = (one["board"] as? [Any] ?? []).map { numbers($0) }.filter { $0.count == 2 }
            var board: CGRect?
            if corners.count == 4 { board = CGRect(x: corners[0][0], y: corners[0][1], width: corners[2][0] - corners[0][0], height: corners[2][1] - corners[0][1]) }
            out[name] = GardenPicture(
                size: CGSize(width: size[0], height: size[1]), foot: foot.count == 2 ? CGPoint(x: foot[0], y: foot[1]) : .zero,
                ppm: max(1, number(one["ppm"], 100)), tall: max(0.01, number(one["tall"], 1)), high: number(one["high"], 1),
                at: at.count == 2 ? CGPoint(x: at[0], y: at[1]) : .zero, board: board)
        }
        return out
    }()
    static let things: [String: GardenThing] = {
        var out: [String: GardenThing] = [:]
        for (name, value) in raw["things"] as? [String: Any] ?? [:] {
            guard let one = value as? [String: Any] else { continue }
            let many: [CGFloat] = numbers(one["x"]), xs: [CGFloat] = many.isEmpty ? [number(one["x"], 0.5)] : many
            out[name] = GardenThing(xs: xs, y: number(one["y"]), high: number(one["high"]), wide: number(one["wide"]))
        }
        return out
    }()
    /// Two things have another name in the market than in the pictures.
    static func picture(of decor: String) -> String { decor == "flowers" ? "roses" : decor == "palm" ? "palm-pot" : decor }
}

/* ——— Where each tree stands: gardenPlaces of Android, number for number ——— */
struct GrovePlace: Identifiable { let id: Int; let row: Int; let x: CGFloat; let foot: CGFloat; let high: CGFloat }
private func half(_ value: Double) -> Int { Int((value + 0.5).rounded(.down)) }
func groveRows(_ n: Int) -> [Int] {
    let all = Double(n)
    if n <= 3 { return [n] }
    if n <= 7 { let front: Int = min(3, n - n / 2); return [n - front, front] }
    if n <= 14 { let a: Int = half(all * 0.4), b: Int = half(all * 0.33); return [a, b, n - a - b] }
    let a: Int = half(all * 0.36), b: Int = half(all * 0.29), front: Int = min(4, n - a - b - half(all * 0.21))
    return [a, b, n - a - b - front, front]
}
/// Against the design's own scene: how large everything in one of this size is.
func groveScale(_ wide: CGFloat, _ high: CGFloat) -> CGFloat { min(high / 548, wide / 390) }
func groveOf(_ n: Int, wide: CGFloat, high: CGFloat) -> [GrovePlace] {
    // Before a screen is laid out its room is nothing, and nothing can be divided by it.
    if n <= 0 || wide < 60 || high < 60 { return [] }
    let rows: [Int] = groveRows(n), m: Int = rows.count, k: CGFloat = groveScale(wide, high)
    let feet: [CGFloat] = [[0.80], [0.545, 0.86], [0.52, 0.67, 0.87], [0.47, 0.57, 0.70, 0.88]][m - 1]
    let front: CGFloat = (n <= 2 ? 196 : n == 3 ? 150 : n <= 7 ? 166 : n <= 14 ? 136 : 112) * k
    var out: [GrovePlace] = [], i: Int = 0
    for r in 0..<m {
        let count: Int = rows[r], far: CGFloat = m == 1 ? 1 : m == 2 ? 0.68 + 0.32 * CGFloat(r) : 0.5 + 0.5 * CGFloat(r) / CGFloat(m - 1)
        // Real crowns are wide: half a tree's height is kept clear at each edge.
        let pad: CGFloat = front * far * 0.5 / wide + 0.012, left: CGFloat = r == m - 1 ? max(pad, 0.17) : pad, span: CGFloat = 1 - left - pad
        for q in 0..<max(0, count) {
            let edge: Bool = q == 0 || q == count - 1, along: CGFloat = count == 1 ? 0.5 : CGFloat(q) / CGFloat(count - 1)
            let stray: CGFloat = CGFloat((i * 37) % 11 - 5) * (edge ? 0.3 : 1.2) * k
            let x: CGFloat = wide * (1 - pad - span * along) + stray
            let foot: CGFloat = high * feet[r] + CGFloat((i * 53) % 9 - 4) * 2.2 * far * k
            out.append(GrovePlace(id: i, row: r, x: x, foot: foot, high: front * far * (1 - CGFloat((i * 29) % 5) * 0.025)))
            i += 1
        }
    }
    return out
}

/* ——— One scene ——— */
struct GroveSpec: Equatable, Sendable {
    let juz: Int; let part: Double; let decor: [String]; let dark: Bool; let name: String
    let wide: CGFloat
    /// The crest of the page's hill, which cuts the scene.
    let crest: CGFloat
    /// The strip of the clock over the picture, and where the words over the sky end.
    let down: CGFloat; let words: CGFloat
    let scale: CGFloat
    var grows: Bool { juz < 30 && part > 0 }
    var count: Int { juz + (grows ? 1 : 0) }
    /// The scene the numbers are told for ends a little under the crest; what is painted goes on beneath the hill's two sides.
    var high: CGFloat { max(0, crest + 10 - down) }
    var full: CGFloat { crest + 40 }
    var k: CGFloat { groveScale(wide, high) }
    var places: [GrovePlace] { groveOf(count, wide: wide, high: high) }
    func has(_ thing: String) -> Bool { decor.contains(thing) }
    var key: String {
        let sizes: [CGFloat] = [wide, crest, down, words, scale]
        let figures: String = sizes.map { String(Int(($0 * 10).rounded())) }.joined(separator: ",")
        return [String(juz), String(Int((part * 100).rounded())), decor.joined(separator: ","), dark ? "night" : "day", has("sign") ? name : "", figures].joined(separator: "|")
    }

    static let kinds: [String] = ["olive", "fig", "pomegranate", "palm", "vine"]
    func kind(_ i: Int) -> String { Self.kinds[i % 5] }
    func picture(_ i: Int) -> String {
        if i < juz { return kind(i) + ((i / 5) % 2 == 0 ? "-5a" : "-5b") }
        return kind(i) + (part < 0.15 ? "-1" : part < 0.45 ? "-2" : part < 0.75 ? "-3" : "-4")
    }
    /// How high it stands on the screen: the kinds keep their true heights, and the one that grows has its share.
    func tall(_ place: GrovePlace) -> CGFloat {
        if place.id < juz { return place.high * (GardenBook.pictures[picture(place.id)]?.high ?? 1) }
        return place.high * (GardenBook.pictures[kind(place.id) + "-4"]?.high ?? 1) * CGFloat(0.18 + 0.78 * part)
    }
}
/// One picture and where it goes: `size` is points to a pixel of the picture.
private struct GroveItem { let name: String; let x: CGFloat; let y: CGFloat; let order: CGFloat; let size: CGFloat; let haze: Double; let night: Bool; var tree: Int? = nil; var written = "" }
struct GroveSprite: Identifiable, @unchecked Sendable { let id: Int; let image: CGImage; let rect: CGRect; let foot: UnitPoint; let tree: Int? }
struct Painted: @unchecked Sendable { let image: CGImage }

/* ——— The painter: all of it away from the main thread ——— */
enum GrovePainter {
    private static let space: CGColorSpace = CGColorSpace(name: CGColorSpace.sRGB) ?? CGColorSpaceCreateDeviceRGB()
    private static func canvas(_ wide: Int, _ high: Int) -> CGContext? {
        guard wide > 0, high > 0, wide < 8000, high < 8000 else { return nil }
        let made: CGContext? = CGContext(data: nil, width: wide, height: high, bitsPerComponent: 8, bytesPerRow: 0, space: space, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)
        made?.interpolationQuality = .high
        return made
    }
    /// The picture no larger than it will be shown.
    private static func open(_ name: String, _ pixels: CGFloat) -> CGImage? {
        guard let url = GardenBook.folder?.appendingPathComponent(name + ".webp"), let source = CGImageSourceCreateWithURL(url as CFURL, nil) else { return nil }
        let wanted: Int = max(8, Int(pixels.rounded(.up)))
        let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceShouldCacheImmediately: true, kCGImageSourceThumbnailMaxPixelSize: wanted]
        return CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
    }
    /// Told from the upper left, as everything here is; the canvas counts from below.
    private static func put(_ image: CGImage, _ rect: CGRect, _ on: CGContext) {
        on.draw(image, in: CGRect(x: rect.minX, y: CGFloat(on.height) - rect.maxY, width: rect.width, height: rect.height))
    }

    /* The colours of distance and of night. */
    /// How much of the sky's colour lies over a thing whose foot stands at this share of the scene.
    static func air(_ share: CGFloat) -> Double { 0.15 * pow(min(1, max(0, Double((0.74 - share) / 0.27))), 1.2) }
    /// One matrix for both, over colours that already carry their alpha: what is constant in it goes with the alpha.
    private static func matrix(_ haze: Double, _ night: Bool) -> [Int16] {
        let light: [Double] = [0.2126, 0.7152, 0.0722], s: Double = night ? GardenBook.saturation : 1
        let over: [Double] = GardenBook.haze, grey: Double = light[0] * over[0] + light[1] * over[1] + light[2] * over[2]
        var out = [Double](repeating: 0, count: 16)
        for c in 0..<3 {
            let m: Double = night ? GardenBook.multiply[c] : 1
            for from in 0..<3 {
                let own: Double = from == c ? s : 0
                out[from * 4 + c] = m * (1 - haze) * (own + (1 - s) * light[from])
            }
            out[12 + c] = m * haze * (s * over[c] + (1 - s) * grey)
        }
        out[15] = 1
        return out.map { Int16(($0 * 4096).rounded()) }
    }
    private static func toned(_ from: CGContext, _ haze: Double, _ night: Bool) -> CGContext {
        if !night && haze < 0.002 { return from }
        guard let to = canvas(from.width, from.height), let read = from.data, let write = to.data else { return from }
        var source = vImage_Buffer(data: read, height: vImagePixelCount(from.height), width: vImagePixelCount(from.width), rowBytes: from.bytesPerRow)
        var target = vImage_Buffer(data: write, height: vImagePixelCount(to.height), width: vImagePixelCount(to.width), rowBytes: to.bytesPerRow)
        let numbers: [Int16] = matrix(haze, night)
        let answer: vImage_Error = vImageMatrixMultiply_ARGB8888(&source, &target, numbers, 4096, nil, nil, vImage_Flags(kvImageNoFlags))
        return answer == kvImageNoError ? to : from
    }

    /* The ground, and what belongs to it. */
    /// How much of a deep blue must lie over the sky at this share of the ground, for pale words over it to be read (4.5:1, measured
    /// on the pictures themselves).
    private static func veil(_ share: CGFloat, _ night: Bool) -> CGFloat {
        let steps: [(CGFloat, CGFloat)] = night ? [(0.21, 0), (0.24, 0.12), (0.26, 0.16), (1, 0.16)] : [(0.12, 0), (0.14, 0.2), (0.16, 0.37), (0.18, 0.52), (0.20, 0.68), (0.22, 0.78), (1, 0.78)]
        var before: (CGFloat, CGFloat) = steps[0]
        for step in steps {
            if share <= step.0 { return step.0 == before.0 ? step.1 : before.1 + (step.1 - before.1) * (share - before.0) / (step.0 - before.0) }
            before = step
        }
        return before.1
    }
    static func land(_ spec: GroveSpec) -> Painted? {
        let scale: CGFloat = spec.scale, wide: CGFloat = spec.wide * scale, high: CGFloat = spec.high
        let name: String = spec.dark ? "ground-night" : "ground-day"
        guard let told = GardenBook.pictures[name], let on = canvas(Int(wide.rounded()), Int((spec.full * scale).rounded())) else { return nil }
        // As wide as the screen, as high as the scene, and never short under the two sides of the page's hill.
        let ratio: CGFloat = 390 * told.size.height / told.size.width
        let z: CGFloat = max(spec.wide / 390, high / 548, (spec.full - spec.down - 0.335 * high) / (ratio * 0.665))
        let tall: CGFloat = ratio * z, top: CGFloat = spec.down - 0.335 * (tall - high)
        guard let ground = open(name, max(390 * z, tall) * scale) else { return nil }
        // Over the picture, where the clock is, the sky goes on in the colour it begins with.
        if top > 0, let first = ground.cropping(to: CGRect(x: 0, y: 0, width: ground.width, height: 3)) { put(first, CGRect(x: 0, y: 0, width: wide, height: (top * scale).rounded(.up) + 1), on) }
        let left: CGFloat = (wide - 390 * z * scale) / 2
        put(ground, CGRect(x: left, y: (top * scale).rounded(), width: 390 * z * scale, height: tall * scale), on)
        if spec.words > 0 { shade(on, spec, veil((spec.words - top) / tall, spec.dark)) }
        if spec.dark {
            if spec.has("stars"), let stars = GardenBook.pictures["stars"], let image = open("stars", 390 * z * scale) {
                let across: CGFloat = (GardenBook.things["stars"]?.wide ?? 390) * z * scale
                put(image, CGRect(x: (wide - across) / 2, y: 0, width: across, height: across * stars.size.height / stars.size.width), on)
            }
            if spec.has("moon"), let place = GardenBook.things["moon"], let image = open("moon", place.wide * z * scale) {
                let across: CGFloat = place.wide * z * scale
                put(image, CGRect(x: place.xs[0] * wide - across / 2, y: (spec.down + place.y * high) * scale - across / 2, width: across, height: across), on)
            }
        }
        if spec.has("stream"), let stream = GardenBook.pictures["stream"] {
            let size: CGFloat = 390 * z * scale / told.size.width, w: CGFloat = stream.size.width * size, h: CGFloat = stream.size.height * size
            if let image = open("stream", max(w, h)), let own = canvas(Int(w.rounded()), Int(h.rounded())) {
                put(image, CGRect(x: 0, y: 0, width: own.width, height: own.height), own)
                if let done = toned(own, 0, spec.dark).makeImage() { put(done, CGRect(x: left + stream.at.x * size, y: top * scale + stream.at.y * size, width: w, height: h), on) }
            }
        }
        return on.makeImage().map { Painted(image: $0) }
    }
    /// A soft darkening of the sky behind the words, gone a little under them: never a box.
    private static func shade(_ on: CGContext, _ spec: GroveSpec, _ most: CGFloat) {
        if most <= 0.01 { return }
        let ink: [CGFloat] = spec.dark ? [6, 21, 47] : [0, 62, 133], reach: CGFloat = spec.high * 0.09, end: CGFloat = spec.words + reach
        var colours: [CGColor] = [], places: [CGFloat] = []
        for (at, share) in [(0, 1), (0.25, 0.844), (0.5, 0.5), (0.75, 0.156), (1, 0)] as [(CGFloat, CGFloat)] {
            guard let colour = CGColor(colorSpace: space, components: [ink[0] / 255, ink[1] / 255, ink[2] / 255, most * share]) else { continue }
            colours.append(colour); places.append((spec.words + reach * at) / end)
        }
        guard let fade = CGGradient(colorsSpace: space, colors: colours as CFArray, locations: places) else { return }
        let top = CGPoint(x: 0, y: CGFloat(on.height)), foot = CGPoint(x: 0, y: CGFloat(on.height) - end * spec.scale)
        on.drawLinearGradient(fade, start: top, end: foot, options: [.drawsBeforeStartLocation])
    }

    /* The trees and the things among them, from the far to the near. */
    private static func items(_ spec: GroveSpec) -> [GroveItem] {
        let high: CGFloat = spec.high, k: CGFloat = spec.k
        var out: [GroveItem] = []
        for place in spec.places {
            let name: String = spec.picture(place.id)
            guard let told = GardenBook.pictures[name] else { continue }
            let size: CGFloat = place.id < spec.juz ? place.high / GardenBook.whole / told.ppm : spec.tall(place) / (told.tall * told.ppm)
            out.append(GroveItem(name: name, x: place.x, y: place.foot, order: place.foot, size: size, haze: air(place.foot / high), night: spec.dark, tree: place.id))
        }
        for own in spec.decor where !["moon", "stars", "stream"].contains(own) {
            let thing: String = GardenBook.picture(of: own), name: String = thing == "lantern" && spec.dark ? "lantern-lit" : thing
            guard let place = GardenBook.things[thing], let told = GardenBook.pictures[name] else { continue }
            let far: Double = thing == "kite" ? 0 : air(place.y)
            for x in place.xs {
                out.append(GroveItem(name: name, x: x * spec.wide, y: place.y * high, order: place.y * high, size: place.high * k / (told.tall * told.ppm), haze: far, night: spec.dark && name != "lantern-lit", written: thing == "sign" ? spec.name : ""))
            }
        }
        out.sort { $0.order < $1.order }
        // The next three wait before all of them.
        if let seed = GardenBook.pictures["seed"] {
            for n in 0..<max(0, min(3, 30 - spec.count)) {
                let y: CGFloat = high * 0.952 - CGFloat(n % 2) * 6 * k
                out.append(GroveItem(name: "seed", x: spec.wide * (0.9 - 0.17 * CGFloat(n)), y: y, order: high * 2, size: 22 * k / (seed.tall * seed.ppm), haze: 0, night: spec.dark))
            }
        }
        return out
    }
    #if DEBUG
    /// Every picture and where it goes, for the test that compares it with the artist's own reckoning (Tests/garden.txt).
    static func told(_ spec: GroveSpec) -> [String] {
        items(spec).map { one in one.name + " " + [Double(one.x), Double(one.y), Double(one.size), one.haze].map { String(format: "%.6f", $0) }.joined(separator: " ") }
    }
    #endif
    static func cast(_ spec: GroveSpec) -> [GroveSprite] {
        let all: [GroveItem] = items(spec), scale: CGFloat = spec.scale
        // Each picture is opened once, as large as the largest place it is seen in.
        var most: [String: CGFloat] = [:], opened: [String: CGImage] = [:]
        for one in all { if let told = GardenBook.pictures[one.name] { most[one.name] = max(most[one.name] ?? 0, max(told.size.width, told.size.height) * one.size * scale) } }
        var out: [GroveSprite] = []
        for (at, one) in all.enumerated() {
            guard let told = GardenBook.pictures[one.name] else { continue }
            if opened[one.name] == nil { opened[one.name] = open(one.name, most[one.name] ?? 0) }
            let size: CGFloat = one.size * scale, wide: CGFloat = max(1, (told.size.width * size).rounded()), high: CGFloat = max(1, (told.size.height * size).rounded())
            guard let image = opened[one.name], let own = canvas(Int(wide), Int(high)) else { continue }
            put(image, CGRect(x: 0, y: 0, width: wide, height: high), own)
            let done: CGContext = toned(own, one.haze, one.night)
            if !one.written.isEmpty, let board = told.board { write(one.written, CGRect(x: board.minX * size, y: board.minY * size, width: board.width * size, height: board.height * size), done) }
            guard let sprite = done.makeImage() else { continue }
            // On whole pixels, so that the picture baked from them lies exactly over them.
            let x: CGFloat = (one.x * scale - told.foot.x * size).rounded(), y: CGFloat = ((spec.down + one.y) * scale - told.foot.y * size).rounded()
            let rect = CGRect(x: x / scale, y: y / scale, width: wide / scale, height: high / scale)
            out.append(GroveSprite(id: at, image: sprite, rect: rect, foot: UnitPoint(x: told.foot.x / told.size.width, y: told.foot.y / told.size.height), tree: one.tree))
        }
        return out
    }
    /// The child's name on the board at the gate: one line, shrunk until it fits.
    private static func write(_ name: String, _ board: CGRect, _ on: CGContext) {
        var size: CGFloat = board.height * 0.56
        func face(_ size: CGFloat) -> [NSAttributedString.Key: Any] {
            let font: UIFont = UIFont(name: "IBMPlexSansArabic-Bold", size: size) ?? UIFont.boldSystemFont(ofSize: size)
            return [.font: font, .foregroundColor: UIColor(red: 0x3B / 255, green: 0x2A / 255, blue: 0x1C / 255, alpha: 1)]
        }
        let words = name as NSString, first: CGSize = words.size(withAttributes: face(size))
        if first.width > board.width * 0.88 { size *= board.width * 0.88 / first.width }
        let look: [NSAttributedString.Key: Any] = face(size), room: CGSize = words.size(withAttributes: look)
        on.saveGState()
        on.translateBy(x: 0, y: CGFloat(on.height)); on.scaleBy(x: 1, y: -1)
        UIGraphicsPushContext(on)
        words.draw(at: CGPoint(x: board.midX - room.width / 2, y: board.midY - room.height / 2), withAttributes: look)
        UIGraphicsPopContext()
        on.restoreGState()
    }
    static func bake(_ spec: GroveSpec, _ land: Painted, _ cast: [GroveSprite]) -> Painted? {
        guard let on = canvas(land.image.width, land.image.height) else { return nil }
        put(land.image, CGRect(x: 0, y: 0, width: land.image.width, height: land.image.height), on)
        let s: CGFloat = spec.scale
        for one in cast { put(one.image, CGRect(x: one.rect.minX * s, y: one.rect.minY * s, width: one.rect.width * s, height: one.rect.height * s), on) }
        return on.makeImage().map { Painted(image: $0) }
    }
}
/// The scenes painted last: the garden opens on them at once the next time.
@MainActor final class Grove {
    static let shared = Grove()
    private var scenes: [(key: String, scene: Painted)] = []
    private init() {
        NotificationCenter.default.addObserver(forName: UIApplication.didReceiveMemoryWarningNotification, object: nil, queue: .main) { _ in MainActor.assumeIsolated { Grove.shared.clear() } }
    }
    func kept(_ key: String) -> Painted? { scenes.first { $0.key == key }?.scene }
    func keep(_ key: String, _ scene: Painted) {
        scenes.removeAll { $0.key == key }
        scenes.append((key: key, scene: scene))
        if scenes.count > 2 { scenes.removeFirst() }
    }
    func clear() { scenes = [] }
}
