import SwiftUI
import WidgetKit

@main struct Outdoors: WidgetBundle {
    var body: some Widget { DayWidget() }
}

struct DayEntry: TimelineEntry { let date: Date; let card: GlanceCard? }

/// It asks nothing of the network: the app leaves the card here and says when it has changed.
struct DayReader: TimelineProvider {
    /// For the gallery, before anyone has signed in.
    private static let sample = GlanceCard(role: "student", girl: false, day: dayStamp(), eyebrow: "مقرّر اليوم", title: "الكهف ١–١٠", say: "", portion: "", done: 2, all: 3, came: "", report: "")
    func placeholder(in context: Context) -> DayEntry { DayEntry(date: Date(), card: Self.sample) }
    func getSnapshot(in context: Context, completion: @escaping (DayEntry) -> Void) {
        let card = GlanceStore.read()
        completion(DayEntry(date: Date(), card: card == nil && context.isPreview ? Self.sample : card))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<DayEntry>) -> Void) {
        let now = Date(), card = GlanceStore.read()
        var entries = [DayEntry(date: now, card: card)]
        // When the day turns, what was said of it is no longer said.
        if let next = Calendar.current.date(byAdding: .day, value: 1, to: Calendar.current.startOfDay(for: now)) { entries.append(DayEntry(date: next, card: card)) }
        completion(Timeline(entries: entries, policy: .never))
    }
}

struct DayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "day", provider: DayReader()) { entry in DayFace(entry: entry) }
            .configurationDisplayName("ناشئ وناشئة")
            .description("مقرّر اليوم، أو يوم ابنك في الحلقة، أو من حضر منها.")
            .supportedFamilies([.systemSmall, .systemMedium])
    }
}

private struct DayFace: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var scheme
    @Environment(\.widgetRenderingMode) private var mode
    @Environment(\.showsWidgetContainerBackground) private var backed
    let entry: DayEntry
    /// White on the deep navy when the phone is dark, and wherever the phone takes the paper away.
    private var night: Bool { scheme == .dark || mode != .fullColor || !backed }
    var body: some View {
        GlanceFace(card: entry.card, today: dayStamp(entry.date), wide: family == .systemMedium, night: night)
            .containerBackground(for: .widget) { scheme == .dark ? Brand.nightSurface : Color.white }
    }
}
