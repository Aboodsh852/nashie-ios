import SwiftUI

// What the white page shows: every block the server knows, drawn as on the homes. Rows have no card round them, a hairline
// parts them; one soft pill, one track, one box. A block nobody drew says nothing rather than something wrong.

/* ——— All of a page ——— */
struct PageBlocks: View {
    let blocks: [J]
    /// Soft pills under the button of the seam, and the quiet words at the very end.
    var under: [J] = []
    var end: [J] = []
    var wallet: Int? = nil
    /// The screen's own name, for what is said where a list is empty.
    var place = ""
    let perform: (J?) -> Void
    var setParam: (String, String) -> Void = { _, _ in }
    /// Lists that follow one another with nothing between them are one list.
    private var joined: [J] {
        var out: [J] = []
        for block in blocks {
            if block.type == "rows", block.s("searchable") == nil, let last = out.last, last.type == "rows", last.s("searchable") == nil, block.s("shape") == nil, last.s("shape") == nil {
                var raw = last.raw
                raw["rows"] = (last.a("rows") + block.a("rows")).map(\.raw)
                out[out.count - 1] = J(raw)
            } else { out.append(block) }
        }
        return out
    }
    var body: some View {
        // What is not there is alone on its page though a button stands under it.
        let list: [J] = joined, alone: Bool = list.filter { !["add", "pills"].contains($0.type) }.count == 1
        VStack(alignment: .leading, spacing: 0) {
            if !under.isEmpty { Pills(items: under, perform: perform) }
            ForEach(Array(list.enumerated()), id: \.offset) { at, block in
                BlockView(block: block, before: at > 0 ? list[at - 1].type : under.isEmpty ? "" : "pills", alone: alone, perform: perform, setParam: setParam)
            }
            if !end.isEmpty { LastWords(items: end, perform: perform) }
        }.environment(\.wallet, wallet).environment(\.place, place)
    }
}
struct BlockView: View {
    let block: J
    /// What stands over it, for the air between; nothing where it is the first.
    var before = ""
    var alone = false
    let perform: (J?) -> Void
    let setParam: (String, String) -> Void
    /// Away from the garden it is a row like any other.
    private var chest: J {
        var raw: [String: Any] = ["title": block.s("title") ?? "", "sub": block.s("text") ?? "", "icon": "chest", "tone": "green"]
        raw["action"] = block.o("action")?.raw
        return J(raw)
    }
    private var air: CGFloat { before.isEmpty ? 0 : before == "section" ? 4 : 18 }
    var body: some View {
        switch block.type {
        case "section": SheetHead(block, gap: before.isEmpty ? 0 : 30, perform: perform)
        case "rows":
            switch block.s("shape") {
            case "tools": ToolRing(rows: block.a("rows"), perform: perform).padding(.top, air + 6)
            case "meets": LastMeetings(rows: block.a("rows"), perform: perform).padding(.top, air + 6)
            default: PageRows(block: block, perform: perform).padding(.top, air)
            }
        case "stats": NumLine(items: block.a("items")).padding(.top, air)
        case "meter": ThinMeter(b: block).padding(.top, air)
        case "note": SoftNote(icon: block.s("icon"), title: block.s("title"), text: block.s("text"), way: block.o("action"), perform: perform).padding(.top, air)
        case "buttons", "pills": Pills(items: block.a("items"), perform: perform).padding(.top, air + 4)
        case "add": VStack(spacing: 10) { ForEach(block.a("items")) { one in SoftButton(label: one.s("label") ?? "", icon: symbol(one.s("icon") ?? "plus")) { perform(one.o("action")) } } }.padding(.top, 16)
        case "filter", "kids": LateChoice(block: block, perform: perform, setParam: setParam).padding(.top, air)
        case "garden": GardenScene(garden: block, height: 300).clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous)).padding(.top, air)
        case "phone": PhoneCard(perform: perform).padding(.top, air)
        case "text": MatnLines(lines: block.strings("lines")).padding(.top, air)
        case "lines": ReportLines(lines: block.a("rows")).padding(.top, air)
        case "chest": PageRow(row: chest, last: true, perform: perform).padding(.top, air)
        case "mates": MatesScene(b: block).padding(.top, air)
        case "trend": MarksLine(b: block).padding(.top, before.isEmpty ? 0 : 28)
        case "stages": RoadWords(b: block).padding(.top, air)
        case "empty": EmptyPage(b: block, alone: alone, perform: perform).padding(.top, alone ? 26 : air)
        case "hero": PageHero(b: block).padding(.top, air)
        case "steps": StepsPage(b: block, perform: perform).padding(.top, air)
        case "verdict": VerdictPage(b: block, perform: perform).padding(.top, air)
        default: EmptyView()
        }
    }
}

struct PlaceKey: EnvironmentKey { static let defaultValue = "" }
extension EnvironmentValues { var place: String { get { self[PlaceKey.self] } set { self[PlaceKey.self] = newValue } } }

/* ——— Rows ——— */
struct PageRows: View {
    @Environment(\.palette) private var p
    @Environment(\.wallet) private var wallet
    @Environment(\.place) private var place
    let block: J; let perform: (J?) -> Void
    @State private var query = ""; @State private var all = false
    private var today: Int { let c = Calendar(identifier: .gregorian).dateComponents([.year, .month, .day], from: Date()); return (c.year ?? 0) * 10_000 + (c.month ?? 0) * 100 + (c.day ?? 0) }
    private var found: [J] {
        let rows: [J] = block.a("rows"), wanted: String = plainArabic(query.trimmingCharacters(in: .whitespaces))
        return wanted.isEmpty ? rows : rows.filter { plainArabic(($0.s("title") ?? "") + " " + ($0.s("sub") ?? "")).contains(wanted) }
    }
    var body: some View {
        let rows: [J] = found, every: Int = block.a("rows").count
        // A long list opens in parts, so that the page under it is within reach; but no one is asked to approve what is not on the page.
        let whole: Bool = all || !query.isEmpty || rows.count <= 24 || !unapproved([block]).isEmpty
        let shown: [J] = whole ? rows : Array(rows.prefix(20))
        VStack(alignment: .leading, spacing: 0) {
            if let hint = block.s("searchable"), every > 0 { SearchBox(hint: hint, text: $query).padding(.bottom, 8) }
            if !rows.isEmpty && rows.allSatisfy({ $0.s("icon") == "medal" && $0.o("action") == nil }) { MedalPage(rows: rows) }
            else if let weeks = weeksOf(shown, today: today) {
                ForEach(Array(weeks.enumerated()), id: \.offset) { at, week in
                    SheetHead(title: week.title, gap: at == 0 ? 0 : 28).padding(.bottom, 4)
                    list(week.rows)
                }
            } else { list(shown) }
            if shown.count < rows.count { SoftButton(label: "اعرض الباقي (\(ar(rows.count - shown.count)))") { all = true }.padding(.top, 14) }
            if rows.isEmpty { Said(every > 0 ? "لا نتائج" : ["halaqa", "admin-halaqa", "activity", "students", "section"].contains(place) ? "لا طلاب بعد" : "لا شيء هنا بعد", 15, 24).foregroundStyle(p.muted).padding(.vertical, 18) }
        }
    }
    private func list(_ rows: [J]) -> some View {
        // Forty of them at most are built at once; a longer list was already cut above.
        VStack(alignment: .leading, spacing: 0) { ForEach(Array(rows.enumerated()), id: \.element.id) { at, row in line(row, at == rows.count - 1) } }
    }
    @ViewBuilder private func line(_ row: J, _ last: Bool) -> some View {
        if row.s("icon") == "heart" && row.s("tone") == "warn" { SoftNote(icon: "heart", title: row.s("title"), text: row.s("sub") ?? row.s("trailing"), way: nil, perform: perform).padding(.vertical, 10) }
        else if let wallet, let price = figureIn(row.s("trailing")) { PriceRow(row: row, price: price, wallet: wallet, last: last, perform: perform) }
        else { PageRow(row: row, last: last, today: today, perform: perform) }
    }
}
struct SearchBox: View {
    @Environment(\.palette) private var p
    let hint: String; @Binding var text: String
    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").font(.system(size: 17, weight: .semibold)).foregroundStyle(p.accent).accessibilityHidden(true)
            TextField(hint, text: $text, prompt: Text(hint).foregroundStyle(p.muted)).font(.plex(16)).foregroundStyle(p.head).textInputAutocapitalization(.never).autocorrectionDisabled().submitLabel(.search)
            if !text.isEmpty { Button { text = "" } label: { Image(systemName: "xmark.circle.fill").font(.system(size: 17)).foregroundStyle(p.muted).frame(width: 36, height: 44).contentShape(Rectangle()) }.accessibilityLabel("امسح") }
        }.padding(.horizontal, 18).frame(minHeight: 50).background(p.tint, in: Capsule())
    }
}
/// A number on the green, round: a mark, or the day of one.
struct MarkDisc: View {
    @Environment(\.palette) private var p
    let text: String; let size: CGFloat
    var body: some View { Text(text).font(.custom("IBMPlexSansArabic-Bold", fixedSize: size * 0.37)).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.6).padding(3).frame(width: size, height: size).background(p.greenSoft, in: Circle()) }
}
struct PageRow: View {
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var type
    let row: J; let last: Bool
    var today = 0
    let perform: (J?) -> Void
    /// A touch shows at once; the server's answer replaces it, and a refusal takes it back.
    @State private var touched: String?
    @State private var touchedAt = Date.distantPast
    private func isOn(_ s: J) -> Bool { guard let touched else { return s.b("selected") }; return touched == s.s("label") && !s.b("selected") }
    private func touch(_ s: J) {
        // A setting is sent with all the others beside it as this page knows them: a second one, before the answer to the first, would undo it.
        if Flight.whole && Flight.isWhole(s.o("action")) { return }
        // Two quick touches are one deed, and what was done is not undone by the second.
        let now = Date()
        guard now.timeIntervalSince(touchedAt) > 0.5 else { return }
        touchedAt = now
        if s.o("action")?.o("confirm") == nil { touched = s.s("label"); Task { try? await Task.sleep(nanoseconds: 4_000_000_000); touched = nil } }
        perform(s.o("action"))
    }
    private var state: String { row.a("segments").map { $0.b("selected") ? "1" : "0" }.joined() }
    private var parts: [J] { fairRating(row.a("segments")) }
    private var look: RowLook {
        var look = lookOf(row)
        if let stamp = dateId(row.s("id")), today > 0, case .day(let day, _) = look.lead {
            if look.lines.isEmpty && look.circle.isEmpty && look.told.isEmpty { look.lines = ["لا شيء بعد"] }
            // A day of another month says which: «الأربعاء ٢٣» alone could be of any of them.
            if stamp / 100 == today / 100 { look.lead = .day(day, "") }
        }
        return look
    }
    private var isSwitch: Bool { ["مفعّل", "موقوف"].contains(parts.first?.s("label") ?? "") }
    /// A few short words fit beside a name; anything longer goes under it.
    private var beside: Bool {
        let letters: Int = parts.reduce(0) { $0 + ($1.s("label") ?? "").count }, most: Int = row.o("avatar") == nil ? 19 : 16
        return (2...3).contains(parts.count) && letters <= most && (row.s("sub") ?? "").isEmpty && type <= .xLarge && UIScreen.main.bounds.width >= 360
    }
    /// What takes something away is offered quietly, not in the green of what is good to do.
    private static let undoing: Set<String> = ["إلغاء", "ألغِ", "أغلقه", "أخرِجه", "أخرِجها", "احذف", "حذف"]

    var body: some View {
        let look: RowLook = self.look, one: J? = parts.count == 1 ? parts[0] : nil, under: Bool = type.isAccessibilitySize && !isSwitch
        Group {
            if look.fact { FactLine(label: look.title, value: look.told, last: last) }
            else {
                VStack(alignment: .leading, spacing: 8) {
                    // A choice of its own is not part of the row's touch: each stays within reach, by hand and by VoiceOver.
                    HStack(spacing: 12) {
                        if let action = row.o("action") { Button { perform(action) } label: { face(look, action) }.buttonStyle(Press()).accessibilityIdentifier("row-" + (row.s("id") ?? "")) } else { face(look, nil).accessibilityElement(children: .combine) }
                        if let one, !under { single(one) }
                        if beside { ChoiceTrack(parts: parts, wide: false, isOn: isOn, touch: touch).fixedSize().layoutPriority(1) }
                    }
                    // With the largest letters a word beside the row would break it: it stands under it.
                    if let one, under { single(one) }
                    if parts.count > 1 && !beside { ChoiceTrack(parts: parts, wide: true, isOn: isOn, touch: touch) }
                }.padding(.vertical, 10).frame(minHeight: 68).modifier(RowLine(last: last))
            }
        }.onChange(of: state) { _, _ in touched = nil }
    }
    private func face(_ look: RowLook, _ action: J?) -> some View {
        let muted: Bool = row.s("tone") == "muted", goes: Bool = action != nil && !["command", "api"].contains(action?.type ?? "")
        return HStack(spacing: 14) {
            lead(look.lead)
            VStack(alignment: .leading, spacing: 0) {
                Said(look.title, 16, 25, .bold).foregroundStyle(muted ? p.muted : p.head)
                ForEach(Array(look.lines.enumerated()), id: \.offset) { _, line in Said(line, 14, 22).foregroundStyle(p.muted) }
            }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            if let badge = row.i("badge"), badge > 0 { Text(ar(badge)).font(.plex(13, .bold)).foregroundStyle(Brand.navy).padding(.horizontal, 9).frame(minHeight: 22).background(Brand.green, in: Capsule()) }
            if !look.mark.isEmpty { Text(look.mark).font(.plex(19, .bold)).foregroundStyle(p.head) }
            if !look.circle.isEmpty { MarkDisc(text: look.circle, size: 42) }
            if !look.told.isEmpty { Text(look.told).font(.plex(14, .semibold)).foregroundStyle(p.muted).multilineTextAlignment(.trailing) }
            if goes && look.told.isEmpty && parts.isEmpty { Chevron() }
        }.contentShape(Rectangle())
    }
    @ViewBuilder private func lead(_ kind: RowLead) -> some View {
        switch kind {
        case .none: EmptyView()
        case .icon(let icon): RowIcon(icon: icon, green: row.s("tone") == "green")
        case .letter(let letter, let girl): RowLetter(letter: letter, girl: girl)
        case .mark(let mark): MarkDisc(text: mark, size: 46)
        case .day(let day, let month):
            VStack(spacing: 0) {
                Text(day).font(.custom("IBMPlexSansArabic-Bold", fixedSize: month.isEmpty ? 21 : 23)).foregroundStyle(p.head)
                if !month.isEmpty { Text(month).font(.custom("IBMPlexSansArabic-Medium", fixedSize: 12.5)).foregroundStyle(p.muted).lineLimit(1).minimumScaleFactor(0.7) }
            }.frame(width: 48)
        case .rug(let taken, let of): SmallRug(taken: taken, of: of)
        }
    }
    @ViewBuilder private func single(_ s: J) -> some View {
        let on: Bool = isOn(s), label: String = s.s("label") ?? ""
        let undo: Bool = Self.undoing.contains(label) || s.o("action")?.o("confirm")?.b("destructive") == true
        if isSwitch { Toggle(row.s("title") ?? "", isOn: Binding(get: { on }, set: { _ in touch(s) })).labelsHidden().tint(Brand.green) }
        else {
            Button { touch(s) } label: {
                HStack(spacing: 5) { if on { TickLine().stroke(Brand.navy, style: StrokeStyle(lineWidth: 2.2, lineCap: .round, lineJoin: .round)).frame(width: 12, height: 9).environment(\.layoutDirection, .leftToRight) }; Text(label).font(.plex(14, .bold)).lineLimit(1) }
                    .foregroundStyle(on ? Brand.navy : undo ? p.muted : p.accent).padding(.horizontal, 16).frame(minHeight: 40).background(on ? Brand.green : undo ? p.tint : p.accentSoft, in: Capsule()).frame(minHeight: 44).contentShape(Rectangle())
            }.buttonStyle(Press()).fixedSize().accessibilityLabel(label).accessibilityAddTraits(on ? .isSelected : [])
        }
    }
}
/// The halaqa's own rug, small, with its places round it.
struct SmallRug: View {
    @Environment(\.palette) private var p
    let taken: Int; let of: Int
    var body: some View {
        ZStack {
            RugArt(taken: taken, of: of > 14 ? 0 : of, page: p.sheet).scaleEffect(0.686)
            Text((taken == 0 ? "صفر" : ar(taken)) + " من " + ar(of)).font(.custom("IBMPlexSansArabic-SemiBold", fixedSize: 12)).foregroundStyle(.white).offset(y: -1)
        }.frame(width: 96, height: 50).accessibilityElement(children: .ignore).accessibilityLabel(ar(taken) + " من " + ar(of))
    }
}
/// It only tells: what, and what stands against it.
struct FactLine: View {
    @Environment(\.palette) private var p
    let label: String; let value: String; let last: Bool
    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 16) {
            Said(label, 15, 24).foregroundStyle(p.muted)
            Said(leftPercent(value), 15.5, 24, .bold).foregroundStyle(p.head).multilineTextAlignment(.trailing).frame(maxWidth: .infinity, alignment: .trailing)
        }.padding(.vertical, 10).frame(minHeight: 44).modifier(RowLine(last: last)).accessibilityElement(children: .combine)
    }
}
/// A reward: asked for, or how much is still missing.
private struct PriceRow: View {
    @Environment(\.palette) private var p
    let row: J; let price: Int; let wallet: Int; let last: Bool; let perform: (J?) -> Void
    var body: some View {
        let can: Bool = row.o("action") != nil
        HStack(spacing: 14) {
            RowIcon(icon: row.s("icon"), green: can || row.s("tone") == "green")
            VStack(alignment: .leading, spacing: 0) {
                Said(row.s("title") ?? "", 16, 25, .bold).foregroundStyle(p.head)
                if let sub = row.s("sub"), !sub.isEmpty { Said(sub, 14, 22).foregroundStyle(p.muted) }
            }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            VStack(spacing: 3) {
                if let action = row.o("action") {
                    Button { UIImpactFeedbackGenerator(style: .light).impactOccurred(); perform(action) } label: {
                        Text(speak("اطلبها", "اطلبيها")).font(.plex(14, .bold)).foregroundStyle(p.accent).padding(.horizontal, 15).frame(minHeight: 38).background(p.accentSoft, in: Capsule()).frame(minHeight: 44).contentShape(Rectangle())
                    }.buttonStyle(Press()).accessibilityLabel(speak("اطلبها", "اطلبيها") + ": " + (row.s("title") ?? ""))
                    Said(fruitsSaid(price), 13, 19, .medium).foregroundStyle(p.muted)
                } else {
                    Said(ar(price), 16, 23, .bold).foregroundStyle(p.head)
                    if wallet < price {
                        FillBar(share: Double(wallet) / Double(max(1, price)), color: Brand.green, track: p.accentSoft, height: 5)
                        Said(speak("ينقصك ", "ينقصكِ ") + ar(price - wallet), 13, 19).foregroundStyle(p.muted)
                    } else { Said(countedWord(price, "ثمرة", "ثمرتان", "ثمرات", "ثمرة"), 13, 19).foregroundStyle(p.muted) }
                }
            }.frame(width: 84).dynamicTypeSize(...DynamicTypeSize.xxLarge)
        }.padding(.vertical, 12).frame(minHeight: 82).modifier(RowLine(last: last))
    }
}

/* ——— Buttons of the page ——— */
/// Side by side where they fit, one under another where they do not.
struct Pills: View {
    let items: [J]; let perform: (J?) -> Void
    var body: some View {
        ViewThatFits(in: .horizontal) {
            if items.count == 2 { HStack(spacing: 10) { ForEach(Array(items.enumerated()), id: \.offset) { _, one in pill(one).fixedSize(horizontal: false, vertical: true).frame(minWidth: need(one)) } } }
            VStack(spacing: 10) { ForEach(Array(items.enumerated()), id: \.offset) { _, one in pill(one) } }
        }
    }
    private func need(_ item: J) -> CGFloat { lineWidth(item.s("label") ?? "", 17, .bold) + (item.s("icon") == nil ? 34 : 58) }
    private func pill(_ item: J) -> some View {
        SoftButton(label: item.s("label") ?? "", icon: item.s("icon").map { symbol($0) }, green: item.s("style") == "green") { perform(item.o("action")) }
    }
}
/// What cannot be undone, and what is said last: quiet words, each with its question as before.
struct LastWords: View {
    @Environment(\.palette) private var p
    let items: [J]; let perform: (J?) -> Void
    var body: some View {
        VStack(spacing: 2) {
            ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                Button { perform(item.o("action")) } label: {
                    HStack(spacing: 7) {
                        if let icon = item.s("icon") { Image(systemName: symbol(icon)).font(.system(size: 14, weight: .medium)).accessibilityHidden(true) }
                        Text(item.s("label") ?? "").font(.plex(15, .semibold))
                    }.foregroundStyle(p.muted).padding(.horizontal, 20).frame(minHeight: 44).contentShape(Rectangle())
                }.buttonStyle(Press())
            }
        }.frame(maxWidth: .infinity).padding(.top, 24)
    }
}
/// A choice that came lower than the sky could take it.
private struct LateChoice: View {
    let block: J; let perform: (J?) -> Void; let setParam: (String, String) -> Void
    var body: some View {
        Flow(spacing: 8) {
            if block.type == "kids" { ForEach(block.a("items")) { kid in Chip(label: kid.s("name") ?? "", selected: kid.b("selected")) { perform(kid.o("action")) } } }
            else { ForEach(block.a("options")) { one in Chip(label: one.s("label") ?? "", selected: one.s("value") == block.s("value")) { setParam(block.s("key") ?? "", one.s("value") ?? "") } } }
        }
    }
}

/* ——— Words and numbers ——— */
/// The soft box: what must be seen, and is not a row among rows.
struct SoftNote: View {
    @Environment(\.palette) private var p
    let icon: String?; let title: String?; let text: String?; let way: J?; let perform: (J?) -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 12) {
                if let icon { Image(systemName: symbol(icon)).font(.system(size: 19, weight: .medium)).foregroundStyle(p.accent).frame(width: 24, height: 25).accessibilityHidden(true) }
                VStack(alignment: .leading, spacing: 2) {
                    if let title, !title.isEmpty { Said(title, 15.5, 25, .bold).foregroundStyle(p.head) }
                    if let text, !text.isEmpty { Said(text, 14.5, 24).foregroundStyle(p.dark ? p.muted : p.ink) }
                }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
            }.accessibilityElement(children: .combine)
            if let way {
                Button { perform(way.o("action")) } label: { Text(way.s("label") ?? "").font(.plex(14, .bold)).foregroundStyle(p.accent).padding(.horizontal, 18).frame(minHeight: 40).background(p.sheet, in: Capsule()).frame(minHeight: 44).contentShape(Rectangle()) }
                    .buttonStyle(Press()).padding(.leading, icon == nil ? 0 : 36)
            }
        }.padding(16).frame(maxWidth: .infinity, alignment: .leading).background(p.tint, in: RoundedRectangle(cornerRadius: 20, style: .continuous))
    }
}
private struct ReportLines: View {
    let lines: [J]
    var body: some View { VStack(spacing: 0) { ForEach(Array(lines.enumerated()), id: \.offset) { at, line in HeardLine(line: line, last: at == lines.count - 1) } } }
}
/// What is left of the counts: a column for each, the number over its name. Where they are words, a line for each.
private struct NumLine: View {
    @Environment(\.palette) private var p
    let items: [J]
    private var told: Bool { items.contains { !($0.s("value") ?? "").contains(where: \.isNumber) || ($0.s("value") ?? "").count > 6 } }
    private func name(_ item: J) -> String { item.s("label") == "السلسلة" ? "لقاءاتٌ متتالية" : item.s("label") ?? "" }
    private func value(_ item: J) -> String { leftPercent(item.s("value") ?? "") + (item.s("of").map { " من " + $0 } ?? "") }
    var body: some View {
        let shown: [J] = items.filter { ($0.s("value") ?? "—") != "—" }
        if told || shown.count > 4 { VStack(spacing: 0) { ForEach(Array(shown.enumerated()), id: \.offset) { at, one in FactLine(label: name(one), value: value(one), last: at == shown.count - 1) } } }
        else {
            HStack(alignment: .top, spacing: 8) {
                ForEach(shown) { one in
                    VStack(spacing: 0) {
                        Said(value(one), one.s("of") == nil ? 30 : 20, 40, .bold).foregroundStyle(p.head).lineLimit(1).minimumScaleFactor(0.6)
                        Said(name(one), 14, 20).foregroundStyle(p.muted).multilineTextAlignment(.center)
                    }.frame(minWidth: 0, maxWidth: .infinity).accessibilityElement(children: .ignore).accessibilityLabel(name(one) + "، " + (one.s("value") ?? ""))
                }
            }.dynamicTypeSize(...DynamicTypeSize.accessibility1)
        }
    }
}
/// The two halves of a couplet, each on its own line.
func halves(_ line: String) -> String { line.components(separatedBy: "۞").map { $0.trimmingCharacters(in: .whitespaces) }.joined(separator: "\n") }
/// A matn line by line, in the face kept for it.
private struct MatnLines: View {
    @Environment(\.palette) private var p
    let lines: [String]
    var body: some View {
        VStack(spacing: 0) {
            ForEach(Array(lines.enumerated()), id: \.offset) { at, line in
                Text(halves(line)).font(.custom("KFGQPCHAFSUthmanicScript-Regula", size: 22)).lineSpacing(6).foregroundStyle(p.head).multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity).padding(.vertical, 12).modifier(RowLine(last: at == lines.count - 1))
            }
        }
    }
}
/// What is not there: he waits for it on his rug; where it is not alone, a line says it.
struct EmptyPage: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let b: J; let alone: Bool; let perform: (J?) -> Void
    var body: some View {
        let title: String = b.b("told") ? "" : b.s("title") ?? "", text: String = b.s("text") ?? "", way: J? = b.o("action")
        if alone {
            VStack(spacing: 0) {
                if session.who == .student {
                    Art(session.girl ? "student-girl" : "student-boy").frame(width: 108, height: 149.4)
                        .background(alignment: .bottom) { GreenRug(width: 224).offset(y: 20) }.padding(.bottom, 44)
                } else { Art("mushaf-stand").frame(height: 118).background(alignment: .bottom) { GreenRug(width: 190, shaded: false).offset(y: 14) }.padding(.bottom, 38) }
                if !title.isEmpty { Said(title, 20, 30, .bold).foregroundStyle(p.head).padding(.bottom, 4) }
                if !text.isEmpty { Said(text, 17, 28).foregroundStyle(p.muted) }
                if let way { SoftButton(label: way.s("label") ?? "") { perform(way.o("action")) }.frame(maxWidth: 280).padding(.top, 22) }
            }.multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(.horizontal, 12)
        } else {
            VStack(alignment: .leading, spacing: 0) {
                if !title.isEmpty { Said(title, 16, 25, .bold).foregroundStyle(p.head) }
                if !text.isEmpty { Said(text, 15, 24).foregroundStyle(p.muted) }
                if let way { SoftButton(label: way.s("label") ?? "") { perform(way.o("action")) }.padding(.top, 14) }
            }.multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading).padding(.vertical, 8)
        }
    }
}

/* ——— A student's file ——— */
/// What his teacher can do for him: round, four in a row, a word under each.
private struct ToolRing: View {
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var type
    let rows: [J]; let perform: (J?) -> Void
    var body: some View {
        let each: Int = type > .xLarge ? 3 : 4, told: [J] = rows.filter { $0.o("action") == nil }, plan: J? = rows.first { $0.o("action")?.s("name") == "approvePlans" }
        VStack(spacing: 14) {
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 4, alignment: .top), count: each), spacing: 16) { ForEach(rows.filter { $0.o("action") != nil && $0.o("action")?.s("name") != "approvePlans" }) { row in tool(row) } }
            if let plan { PageRow(row: asked(plan), last: true, perform: perform) }
            // What is there to be known, and not to be touched, is never lost.
            if !told.isEmpty { VStack(spacing: 0) { ForEach(Array(told.enumerated()), id: \.offset) { at, row in FactLine(label: row.s("title") ?? "", value: row.s("trailing") ?? row.s("sub") ?? "", last: at == told.count - 1) } } }
        }
    }
    /// The plan made ready for him is read before it is approved: a row with its portions, and the word at its end.
    private func asked(_ row: J) -> J {
        var raw = row.raw
        let part: [String: Any] = ["label": "اعتمد", "selected": false, "action": row.o("action")?.raw ?? [String: Any]()]
        raw["segments"] = [part]; raw["action"] = nil
        if sittingsIn(row.o("action")) > 1 { raw["sub"] = [row.s("sub") ?? "", moreDays].filter { !$0.isEmpty }.joined(separator: "، ") }
        return J(raw)
    }
    private func tool(_ row: J) -> some View {

                Button { perform(row.o("action")) } label: {
                    VStack(spacing: 7) {
                        Image(systemName: symbol(row.s("icon"))).font(.system(size: 21, weight: .medium)).foregroundStyle(p.accent).frame(width: 54, height: 54).background(p.accentSoft, in: Circle())
                        Said(row.s("title") ?? "", 13, 19, .medium).foregroundStyle(p.head).multilineTextAlignment(.center)
                    }.frame(maxWidth: .infinity).contentShape(Rectangle())
                }.buttonStyle(Press()).accessibilityLabel([row.s("title") ?? "", row.s("sub") ?? ""].filter { !$0.isEmpty }.joined(separator: "، "))
    }
}
/// The last days he was heard, the newest first: each with its mark; a touch tells how the day went.
private struct LastMeetings: View {
    @Environment(\.palette) private var p
    let rows: [J]; let perform: (J?) -> Void
    @State private var open = 0
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 6) { ForEach(Array(rows.enumerated()), id: \.offset) { at, row in bead(at, row) } }
                    .padding(.horizontal, 24).padding(.vertical, 5)
                    .background(alignment: .top) { Capsule().fill(p.thread).frame(height: 2.5).padding(.horizontal, 46).padding(.top, 27) }
            }.padding(.horizontal, -24).dynamicTypeSize(...DynamicTypeSize.xLarge)
            if rows.indices.contains(open), !line(rows[open]).isEmpty { Said(line(rows[open]), 15, 24).foregroundStyle(p.muted).multilineTextAlignment(.leading) }
        }
    }
    private func line(_ row: J) -> String { [row.s("title") ?? "", row.s("sub") ?? ""].filter { !$0.isEmpty }.joined(separator: ": ") }
    private func bead(_ at: Int, _ row: J) -> some View {
        let words: [String] = (row.s("title") ?? "").split(separator: " ").map(String.init), day = dayAndMonth(words.dropFirst().joined(separator: " "))
        let said: String = [row.s("title") ?? "", row.s("trailing") ?? "", row.s("sub") ?? ""].filter { !$0.isEmpty }.joined(separator: "، ")
        return Button { UISelectionFeedbackGenerator().selectionChanged(); if let action = row.o("action") { perform(action) } else { open = at } } label: {
            VStack(spacing: 5) {
                disc(row).frame(width: 46, height: 46).background { if at == open { Circle().fill(p.accentSoft).padding(-4) } }
                Text(day.map { $0.day + " " + $0.month } ?? words.first ?? "").font(.plex(12, at == open ? .bold : .medium)).foregroundStyle(at == open ? p.head : p.muted).lineLimit(1).minimumScaleFactor(0.7)
            }.frame(width: 58).contentShape(Rectangle())
        }.buttonStyle(Press()).accessibilityLabel(said)
    }
    @ViewBuilder private func disc(_ row: J) -> some View {
        let sub: String = row.s("sub") ?? ""
        if let mark = row.s("trailing"), !mark.isEmpty { MarkDisc(text: mark, size: 46) }
        else if sub.hasPrefix("غاب") { ZStack { Circle().fill(p.sheet); Circle().strokeBorder(Brand.blue300, style: StrokeStyle(lineWidth: 2, dash: [5, 4])) } }
        else if sub.hasPrefix("بعذر") { ZStack { Circle().fill(p.sheet); Circle().strokeBorder(p.thread, lineWidth: 2); Image(systemName: symbol("leave")).font(.system(size: 16, weight: .medium)).foregroundStyle(p.accent) } }
        else { ZStack { Circle().fill(p.greenSoft); Image(systemName: "checkmark").font(.system(size: 15, weight: .semibold)).foregroundStyle(p.head) } }
    }
}
/// The marks from the oldest on the right to the newest on the left. A zero is a mark like any other, for the server's day can
/// come to nothing; the line breaks only where no mark was sent at all.
private struct MarksLine: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let b: J
    @State private var drawn: CGFloat = 0
    private var points: [Double?] { (b.raw["points"] as? [Any] ?? []).map { ($0 as? NSNumber)?.doubleValue } }
    var body: some View {
        let marks: [Double?] = points, real: [Double] = marks.compactMap { $0 }
        VStack(alignment: .leading, spacing: 10) {
            SheetHead(title: b.s("label") ?? "", sub: real.last.map { "آخرها " + ar(Int($0)) }, gap: 0)
            if real.count > 1 {
                ZStack {
                    MarksShape(marks: marks).trim(from: 0, to: drawn).stroke(Brand.green, style: StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round))
                    MarksDots(marks: marks, sheet: p.sheet, ring: p.dark ? Brand.green200 : Brand.greenStrong).opacity(drawn == 1 ? 1 : 0)
                }.frame(height: 104).environment(\.layoutDirection, .leftToRight)
                    .accessibilityElement(children: .ignore).accessibilityLabel("من " + ar(Int(real.first ?? 0)) + " إلى " + ar(Int(real.last ?? 0)))
            }
        }.onAppear { if still { drawn = 1 } else { withAnimation(.easeOut(duration: 1)) { drawn = 1 } } }
    }
}
/// Where each mark stands, from the lowest that was given to a hundred.
private func markPlaces(_ marks: [Double?], _ rect: CGRect) -> [CGPoint?] {
    let real: [Double] = marks.compactMap { $0 }
    let low: Double = max(0, (real.min() ?? 0) - 5), high: Double = max(low + 1, max(100, real.max() ?? 100))
    let box: CGRect = rect.insetBy(dx: 9, dy: 9), step: CGFloat = box.width / CGFloat(max(1, marks.count - 1))
    var out: [CGPoint?] = []
    for (at, mark) in marks.enumerated() {
        guard let mark else { out.append(nil); continue }
        let up = CGFloat((mark - low) / (high - low))
        out.append(CGPoint(x: box.maxX - CGFloat(at) * step, y: box.maxY - up * box.height))
    }
    return out
}
private struct MarksShape: Shape {
    let marks: [Double?]
    func path(in rect: CGRect) -> Path {
        var path = Path(), before: CGPoint?
        for place in markPlaces(marks, rect) {
            guard let place else { before = nil; continue }
            if let from = before {
                let middle: CGFloat = (from.x + place.x) / 2
                path.addCurve(to: place, control1: CGPoint(x: middle, y: from.y), control2: CGPoint(x: middle, y: place.y))
            } else { path.move(to: place) }
            before = place
        }
        return path
    }
}
private struct MarksDots: View {
    let marks: [Double?]; let sheet: Color; let ring: Color
    var body: some View {
        Canvas { g, size in
            let places: [CGPoint?] = markPlaces(marks, CGRect(origin: .zero, size: size)), last: Int = places.lastIndex { $0 != nil } ?? -1
            for (at, place) in places.enumerated() {
                let centre: CGPoint = place ?? CGPoint(x: size.width - 9 - CGFloat(at) * (size.width - 18) / CGFloat(max(1, places.count - 1)), y: size.height - 9)
                let r: CGFloat = at == last ? 7 : 4
                let dot = Path(ellipseIn: CGRect(x: centre.x - r, y: centre.y - r, width: r * 2, height: r * 2))
                g.fill(dot, with: .color(at == last ? ring : sheet))
                g.stroke(dot, with: .color(place == nil ? Brand.blue300 : ring), lineWidth: at == last ? 0 : 2)
            }
        }
    }
}

/* ——— What the homes draw, where it comes on another page ——— */
private struct PageHero: View {
    @Environment(\.palette) private var p
    let b: J
    var body: some View {
        let title: String = b.s("title") ?? "", line: String = [b.s("eyebrow"), b.s("pill"), b.s("text")].compactMap { $0 }.joined(separator: " · ")
        VStack(alignment: .leading, spacing: 0) { Said(title, 20, 30, .bold).foregroundStyle(p.head); if !line.isEmpty { Said(line, 15, 24).foregroundStyle(p.muted) } }.frame(maxWidth: .infinity, alignment: .leading)
    }
}
private struct StepsPage: View {
    @Environment(\.palette) private var p
    let b: J; let perform: (J?) -> Void
    private var ways: [J] { [b.o("primary"), b.o("secondary"), b.o("link")].compactMap { $0 } }
    var body: some View {
        let items: [J] = b.a("items")
        VStack(alignment: .leading, spacing: 0) {
            Said(b.s("title") ?? b.s("eyebrow") ?? "", 20, 30, .bold).foregroundStyle(p.head)
            if let say = b.s("say") { Said(say, 15, 24).foregroundStyle(p.muted) }
            ForEach(Array(items.enumerated()), id: \.offset) { at, item in FactLine(label: item.s("kind") ?? "", value: item.s("title") ?? "", last: at == items.count - 1) }
            ForEach(Array(ways.enumerated()), id: \.offset) { at, way in SoftButton(label: way.s("label") ?? "", icon: way.s("icon").map { symbol($0) }, green: at == 0) { perform(way.o("action")) }.padding(.top, 10) }
        }
    }
}
private struct VerdictPage: View {
    @Environment(\.palette) private var p
    let b: J; let perform: (J?) -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if let over = b.s("eyebrow") { Said(over, 14, 22, .medium).foregroundStyle(p.muted) }
            HStack(alignment: .center, spacing: 14) { Said(b.s("title") ?? "", 20, 30, .bold).foregroundStyle(p.head).frame(maxWidth: .infinity, alignment: .leading); if let big = b.s("big") { MarkDisc(text: big, size: 54) } }
            ReportLines(lines: b.a("lines"))
            if let fruits = b.s("fruits") { SoftButton(label: fruits, icon: symbol("fruit"), green: true) { perform(b.o("action")) }.padding(.top, 12) }
        }
    }
}
private struct RoadWords: View {
    @Environment(\.palette) private var p
    let b: J
    var body: some View {
        let items: [J] = b.a("items"), now: Int = items.firstIndex { $0.s("state") == "now" } ?? items.count
        VStack(spacing: 0) {
            ForEach(Array(items.enumerated()), id: \.offset) { at, item in
                HStack(spacing: 14) {
                    if at < now { TickDisc(size: 26) } else { Circle().strokeBorder(at == now ? p.accent : Brand.blue300, lineWidth: 2).frame(width: 26, height: 26) }
                    Said(item.s("label") ?? "", 16, 25, at == now ? .bold : .medium).foregroundStyle(at > now ? p.muted : p.head).frame(maxWidth: .infinity, alignment: .leading)
                }.padding(.vertical, 9).modifier(RowLine(last: at == items.count - 1)).accessibilityElement(children: .combine)
            }
        }
    }
}

/* ——— What the server's rows need put right ——— */
/// «أ. خالد الزعبي» is greeted «أ. خالد», not by the title alone that the first word gives.
func calledBy(_ first: String?, _ full: String?) -> String? {
    guard let first, let full, nameTitles.contains(first), full.hasPrefix(first) else { return first }
    return full.split(separator: " ").prefix(2).joined(separator: " ")
}
/// A quality is kept as ٠ excellent, ١ good, ٢ needs care; an older server offers ١–٥, where ٥ would take the most off the day.
func fairRating(_ segments: [J]) -> [J] {
    guard segments.count == 5, segments.allSatisfy({ $0.o("action")?.s("name") == "rate" }) else { return segments }
    let kept = (segments.firstIndex { $0.b("selected") } ?? -1) + 1
    let scale: [(String, String)] = [("ممتاز", "green"), ("حسن", "blue"), ("يحتاج عناية", "warn")]
    return scale.enumerated().map { value, item in
        var raw = segments[0].raw
        var action = raw["action"] as? [String: Any] ?? [:]
        var args = action["args"] as? [Any] ?? []
        if args.count > 3 { args[3] = value }
        action["args"] = args
        raw["action"] = action; raw["label"] = item.0; raw["tone"] = item.1; raw["selected"] = kept == value
        return J(raw)
    }
}
