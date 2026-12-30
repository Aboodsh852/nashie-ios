import Foundation

/// What the widget says, read from the last screen the server sent and left where the widget can find it.
/// The account, its key and its messages never leave the app.
struct GlanceCard: Codable, Equatable {
    /// «student», «parent» or «staff».
    var role: String = ""
    var girl: Bool = false
    /// The day it speaks of, as 20261230: what was true of that day is not said of the next.
    var day: Int = 0
    /// Over the title: «مقرّر اليوم», «التالي في الدور».
    var eyebrow: String = ""
    /// The student's portion; the child's first name; who is next to recite.
    var title: String = ""
    /// Under the title: what the next one will recite, or why there is nothing today.
    var say: String = ""
    /// The portion named in the reminder; empty when it is not known, or is one of several children's.
    var portion: String = ""
    /// The student's steps, or how many came of the halaqa.
    var done: Int = 0
    var all: Int = 0
    /// A parent's two lines; empty when there is no sitting.
    var came: String = ""
    var report: String = ""
    /// The wird of that day is finished, so that the reminder keeps quiet; nothing at all where the screen does not say.
    var finished: Bool? = nil
}

func dayStamp(_ date: Date = Date()) -> Int {
    let part = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: date)
    return (part.year ?? 0) * 10_000 + (part.month ?? 0) * 100 + (part.day ?? 0)
}

enum GlanceStore {
    static let group = "group.org.alerteqaa.nashie"
    /// Nowhere at all in a build signed without the group: then the widget shows the face of one who has not signed in.
    private static var file: URL? { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?.appendingPathComponent("card.json") }
    static func read() -> GlanceCard? {
        guard let file, let data = try? Data(contentsOf: file) else { return nil }
        return try? JSONDecoder().decode(GlanceCard.self, from: data)
    }
    static func write(_ card: GlanceCard?) {
        guard let file else { return }
        guard let card, let data = try? JSONEncoder().encode(card) else { try? FileManager.default.removeItem(at: file); return }
        try? data.write(to: file, options: .atomic)
    }
}
