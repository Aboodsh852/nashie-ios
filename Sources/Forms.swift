import SwiftUI

// A form as the server describes it: short ones on one sheet, long ones a part at a time.

/// The parts of a form, in their order; one unnamed part when it has none.
func formParts(_ fields: [J]) -> [(name: String?, fields: [J])] {
    var parts: [(name: String?, fields: [J])] = []
    for f in fields {
        if let at = parts.firstIndex(where: { $0.name == f.s("step") }) { parts[at].fields.append(f) } else { parts.append((f.s("step"), [f])) }
    }
    return parts
}
/// Whether a field is asked for, given what was answered so far.
func asked(_ f: J, _ values: [String: Any]) -> Bool {
    guard let rule = f.o("when"), let key = rule.s("key") else { return true }
    if let flag = values[key] as? Bool { return flag == rule.b("value") }
    return (values[key] as? String) == rule.s("value")
}
/// What still keeps a part from being finished; nil when nothing does.
func lacking(_ fields: [J], _ values: [String: Any]) -> String? {
    for f in fields where asked(f, values) {
        let value = values[f.s("key") ?? ""]
        if f.b("required") {
            if let text = value as? String, text.trimmingCharacters(in: .whitespaces).isEmpty { return f.s("label") }
            if let list = value as? [String], list.isEmpty { return f.s("label") }
            if let flag = value as? Bool, !flag { return f.s("label") }
            if value == nil { return f.s("label") }
        }
        guard let text = value as? String, !text.isEmpty else { continue }
        let plain = latin(text).trimmingCharacters(in: .whitespaces)
        if f.s("kind") == "phone", plain.range(of: "^07[789]\\d{7}$", options: .regularExpression) == nil { return f.s("label") }
        if f.s("kind") == "number" { guard let n = Double(plain), n <= (f.d("max") ?? .infinity) else { return f.s("label") } }
    }
    return nil
}
/// What was entered, as the server takes it: numbers as numbers, telephones in Latin digits.
func formValues(_ fields: [J], _ values: [String: Any]) -> [String: Any] {
    var out: [String: Any] = [:]
    for f in fields {
        guard let key = f.s("key"), let value = values[key] else { continue }
        if !asked(f, values) { out[key] = value is Bool ? false : value is [String] ? [String]() : ""; continue }
        guard let text = value as? String else { out[key] = value; continue }
        let plain = latin(text).trimmingCharacters(in: .whitespaces)
        if f.s("kind") == "number" || f.b("number") {
            if let n = Int(plain) { out[key] = n } else if let n = Double(plain) { out[key] = n } else { out[key] = text }
        } else { out[key] = f.s("kind") == "phone" ? plain : text.trimmingCharacters(in: .whitespacesAndNewlines) }
    }
    return out
}

struct FormSheet: View {
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    let action: J; let submit: ([String: Any]) async -> String?
    @State private var values: [String: Any] = [:]
    @State private var part = 0; @State private var forward = true; @State private var told = false
    @State private var busy = false; @State private var refused: String?
    private var fields: [J] { action.a("fields") }
    var body: some View {
        let parts = formParts(fields)
        let now = min(part, max(0, parts.count - 1))
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text(action.s("title") ?? "").font(.headline2).foregroundStyle(p.head)
                if parts.count > 1 { road(parts, now) }
                if now == 0, let sub = action.s("sub") { Text(sub).font(.body2).foregroundStyle(p.muted) }
                if parts.indices.contains(now) {
                    VStack(alignment: .leading, spacing: 14) { ForEach(parts[now].fields) { f in if asked(f, values) { FormField(f: f, value: binding(f)) } } }
                        .id(now).transition(.asymmetric(insertion: .move(edge: forward ? .leading : .trailing), removal: .move(edge: forward ? .trailing : .leading)).combined(with: .opacity))
                    if told, let missing = lacking(parts[now].fields, values) { notice("أكمل: \(missing)") }
                }
                if let refused { notice(refused) }
                buttons(parts, now)
            }.padding(20)
        }
        .background(p.sheet).scrollDismissesKeyboard(.interactively).interactiveDismissDisabled(now > 0 || busy)
        .onAppear(perform: prepare)
    }
    private func road(_ parts: [(name: String?, fields: [J])], _ now: Int) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) { ForEach(parts.indices, id: \.self) { n in Capsule().fill(n < now ? p.green : n == now ? p.accent : p.accentSoft).frame(height: 6) } }
            Text("\(ar(now + 1)) من \(ar(parts.count)) · \(parts[now].name ?? "")").font(.titleS).foregroundStyle(p.greenInk)
        }
    }
    private func notice(_ text: String) -> some View { Text(text).font(.titleS).foregroundStyle(p.accent).frame(maxWidth: .infinity, alignment: .leading).padding(12).background(p.accentSoft, in: RoundedRectangle(cornerRadius: 14, style: .continuous)) }
    private func buttons(_ parts: [(name: String?, fields: [J])], _ now: Int) -> some View {
        let last = now == parts.count - 1
        return HStack(spacing: 10) {
            if now > 0 { BrandButton(label: "السابق", style: "ghost", enabled: !busy) { go(now - 1) }.frame(width: 120) }
            BrandButton(label: busy ? "لحظة…" : last ? action.s("submitLabel") ?? "احفظ" : "التالي", style: "green", enabled: !busy) {
                if lacking(parts[now].fields, values) != nil { told = true } else if last { finish() } else { go(now + 1) }
            }
        }
    }
    private func go(_ to: Int) { forward = to > part; told = false; withAnimation(.easeInOut(duration: 0.24)) { part = to } }
    private func prepare() {
        guard values.isEmpty else { return }
        for f in fields { guard let key = f.s("key") else { continue }
            switch f.s("kind") { case "multi": values[key] = f.strings("value"); case "toggle": values[key] = f.b("value"); default: values[key] = f.s("value") ?? "" } }
    }
    private func binding(_ f: J) -> Binding<Any> { let key = f.s("key") ?? ""; return Binding(get: { values[key] ?? "" }, set: { values[key] = $0 }) }
    private func finish() {
        // The sheet stays, with everything written in it, until the server has accepted it.
        busy = true; refused = nil
        let sent = formValues(fields, values)
        Task { let answer = await submit(sent); busy = false; refused = answer; if answer == nil { dismiss() } }
    }
}

private struct FormField: View {
    @Environment(\.palette) private var p
    let f: J; @Binding var value: Any
    private static let day: DateFormatter = { let f = DateFormatter(); f.calendar = Calendar(identifier: .gregorian); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"; return f }()
    private static let hour: DateFormatter = { let f = DateFormatter(); f.calendar = Calendar(identifier: .gregorian); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "HH:mm"; return f }()
    private var text: Binding<String> { Binding(get: { value as? String ?? "" }, set: { value = $0 }) }
    private var chosen: Set<String> { if let list = value as? [String] { return Set(list) }; return [value as? String ?? ""] }
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            control
            if let hint = f.s("hint") { Text(hint).font(.small).foregroundStyle(p.muted).padding(.horizontal, 4) }
        }
    }
    @ViewBuilder private var control: some View {
        let label = f.s("label") ?? "", options = f.a("options"), kind = f.s("kind") ?? "text"
        switch kind {
        case "choice", "multi":
            // A few are seen at once; many are a list to search.
            if options.count > 8 { PickField(label: label, options: options, chosen: chosen, many: kind == "multi", pick: pick) }
            else { Text(label).font(.titleS).foregroundStyle(p.head); Flow { ForEach(options) { o in Chip(label: o.s("label") ?? "", selected: chosen.contains(o.s("value") ?? "")) { pick(o.s("value") ?? "") } } } }
        case "toggle":
            Toggle(label, isOn: Binding(get: { value as? Bool ?? false }, set: { value = $0 })).font(.titleS).foregroundStyle(p.head).tint(Brand.greenStrong).padding(.horizontal, 14).padding(.vertical, 10).background(p.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        case "date": moment(label, Self.day, .date)
        case "time": moment(label, Self.hour, .hourAndMinute)
        default: InputField(label: label, text: text, keyboard: kind == "number" ? .numberPad : kind == "phone" ? .phonePad : .default, secret: kind == "password", multiline: kind == "multiline")
        }
    }
    private func pick(_ one: String) {
        UISelectionFeedbackGenerator().selectionChanged()
        if let list = value as? [String] { value = list.contains(one) ? list.filter { $0 != one } : list + [one] } else { value = one }
    }
    /// A day or an hour: nothing is chosen for them until they choose.
    @ViewBuilder private func moment(_ label: String, _ format: DateFormatter, _ parts: DatePickerComponents) -> some View {
        HStack {
            Text(label).font(.body2).foregroundStyle(p.muted)
            Spacer()
            if format.date(from: text.wrappedValue) == nil { Button("اختر") { text.wrappedValue = format.string(from: Date()) }.font(.titleS).foregroundStyle(p.accent).frame(minHeight: 34) }
            else { DatePicker("", selection: Binding(get: { format.date(from: text.wrappedValue) ?? Date() }, set: { text.wrappedValue = format.string(from: $0) }), displayedComponents: parts).labelsHidden() }
        }.padding(.horizontal, 16).padding(.vertical, 9).background(p.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(p.line))
    }
}

/// What was chosen from a long list, and the list itself to search.
private struct PickField: View {
    @Environment(\.palette) private var p
    @Environment(\.dynamicTypeSize) private var letters
    let label: String; let options: [J]; let chosen: Set<String>; let many: Bool; let pick: (String) -> Void
    @State private var open = false; @State private var query = ""
    private var said: String { options.filter { chosen.contains($0.s("value") ?? "") }.compactMap { $0.s("label") }.joined(separator: "، ") }
    var body: some View {
        Button { open = true } label: {
            HStack {
                VStack(alignment: .leading, spacing: 1) { Text(label).font(.small).foregroundStyle(p.muted); Text(said.isEmpty ? "اختر" : said).font(.titleS).foregroundStyle(said.isEmpty ? p.accent : p.head).lineLimit(2).multilineTextAlignment(.leading) }
                Spacer()
                Image(systemName: "chevron.down").foregroundStyle(p.accent)
            }.padding(.horizontal, 16).padding(.vertical, 11).background(p.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(p.line))
        }.buttonStyle(Press())
        .sheet(isPresented: $open) { list.dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationCornerRadius(26) }
    }
    private var list: some View {
        let wanted = plainArabic(query.trimmingCharacters(in: .whitespaces))
        let found = options.filter { wanted.isEmpty || plainArabic($0.s("label") ?? "").contains(wanted) }
        return VStack(alignment: .leading, spacing: 10) {
            Text(label).font(.title2b).foregroundStyle(p.head)
            InputField(label: "ابحث", text: $query)
            ScrollView { LazyVStack(spacing: 8) { ForEach(found) { row($0) } } }
            if many { BrandButton(label: "تمّ (\(ar(chosen.count)))", style: "green") { open = false } }
        }.padding(18).background(p.sheet)
    }
    private func row(_ o: J) -> some View {
        let value = o.s("value") ?? "", on = chosen.contains(value)
        return Button { pick(value); if !many { open = false } } label: {
            HStack { Text(o.s("label") ?? "").font(.titleS).foregroundStyle(p.head); Spacer(); if on { Image(systemName: "checkmark").foregroundStyle(p.accent) } }
                .padding(.horizontal, 16).padding(.vertical, 14).background(on ? p.accentSoft : p.card, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// What an answer holds that is shown once: a number, a PIN, a first password.
struct Reveal: Identifiable { let id = UUID(); let what: J; let answer: J }
struct RevealSheet: View {
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    let reveal: Reveal
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(reveal.what.s("title") ?? "").font(.headline2).foregroundStyle(p.head)
            if let text = reveal.what.s("text") { Text(text).font(.body2).foregroundStyle(p.muted) }
            ForEach(reveal.what.a("items")) { item in
                if let value = reveal.answer.s(item.s("key") ?? ""), !value.isEmpty {
                    HStack { Text(item.s("label") ?? "").font(.body2).foregroundStyle(p.muted); Spacer(); Text(value).font(.title2b).foregroundStyle(p.head).textSelection(.enabled) }.padding(14).background(p.card, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                }
            }
            BrandButton(label: "سلّمتُها", style: "green") { dismiss() }
            Spacer()
        }.padding(20).background(p.sheet).interactiveDismissDisabled()
    }
}
