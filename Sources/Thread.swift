import SwiftUI

// «التواصل»: a conversation under a quiet sky. Theirs on the pale blue, ours on the logo's; the name once over a run of
// messages, and what has just come under a line that says so.

/// What was written and not sent: left and come back to, it is still there, until its account is left.
@MainActor enum Unsent { static var words: [String: String] = [:] }

struct ChatView: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    let block: J; let read: J?; let run: () -> Void; let perform: (J?) -> Void
    @State private var text = ""
    /// The first that had not been read when the page was opened; once read, the server no longer says which it was.
    @State private var fresh: String?
    /// Said, and not arrived yet: seen in its place at once, with a word that says so.
    @State private var going: [String] = []
    @FocusState private var writing: Bool
    /// The line these words are for.
    private var line: String {
        guard let args = block.o("send")?.raw["args"], let data = try? JSONSerialization.data(withJSONObject: args, options: .sortedKeys) else { return "" }
        return String(data: data, encoding: .utf8) ?? ""
    }
    private var held: [String] {
        let send: J? = block.o("send"), whose = (send?.raw["args"] as? [Any])?.first as? [String: Any]
        let kept: [String] = whose == nil ? [] : session.waitingWords(send?.s("name") ?? "", student: whose?["studentId"] as? String, from: whose?["from"] as? String)
        let come: Set<String> = Set(messages.filter { $0.b("mine") }.compactMap { $0.s("text") })
        var seen = Set<String>()
        return (kept + going).filter { !come.contains($0) && seen.insert($0).inserted }
    }
    private var messages: [J] { block.a("messages") }
    private var written: String { text.trimmingCharacters(in: .whitespacesAndNewlines) }
    var body: some View {
        VStack(spacing: 0) {
            ScrollViewReader { reader in
                ScrollView { list.padding(.horizontal, 20).padding(.top, 8).padding(.bottom, 14).frame(maxWidth: 640).frame(maxWidth: .infinity) }
                    .scrollDismissesKeyboard(.interactively)
                    .onChange(of: messages.count) { _, _ in withAnimation { reader.scrollTo(messages.last?.s("id"), anchor: .bottom) } }
                    .onChange(of: writing) { _, now in if now { Task { try? await Task.sleep(nanoseconds: 350_000_000); withAnimation { reader.scrollTo(messages.last?.s("id"), anchor: .bottom) } } } }
                    .onChange(of: going.count) { _, now in if now > 0 { withAnimation { reader.scrollTo("held", anchor: .bottom) } } }
                    .onAppear { if text.isEmpty { text = Unsent.words[line] ?? "" }; if fresh == nil { fresh = unreadList.first }; reader.scrollTo(messages.last?.s("id"), anchor: .bottom) }
                    .task(id: unread) { await markRead() }
            }
            if let send = block.o("send") { foot(send) }
        }.onChange(of: text) { _, now in Unsent.words[line] = now.isEmpty ? nil : now }
    }
    private var list: some View {
        let all: [J] = messages, held: [String] = self.held
        return LazyVStack(spacing: 0) {
            ForEach(Array(all.enumerated()), id: \.element.id) { at, one in
                let before: J? = at > 0 ? all[at - 1] : nil
                let run: Bool = before != nil && before?.b("mine") == one.b("mine") && before?.s("by") == one.s("by") && one.s("id") != fresh
                VStack(spacing: 0) {
                    if one.s("id") == fresh && fresh != nil { newLine }
                    message(one, headed: !run)
                }.padding(.top, at == 0 ? 0 : run ? 6 : 16).id(one.s("id"))
            }
            waiting(held)
            if all.isEmpty && held.isEmpty { EmptyPage(b: J(["title": "لا رسائل بعد", "text": speak("اكتب ما تحبّ أن يصل.", "اكتبي ما تحبّين أن يصل.")]), alone: true, perform: { _ in }).padding(.top, 26) }
        }
    }
    @ViewBuilder private func waiting(_ said: [String]) -> some View {
        if !said.isEmpty {
            VStack(alignment: .trailing, spacing: 6) {
                ForEach(said, id: \.self) { one in
                    VStack(alignment: .trailing, spacing: 3) {
                        Said(one, 16, 27).foregroundStyle(.white).multilineTextAlignment(.leading).padding(.horizontal, 17).padding(.vertical, 9)
                            .background(Brand.blue.opacity(0.8), in: UnevenRoundedRectangle(topLeadingRadius: 24, bottomLeadingRadius: 24, bottomTrailingRadius: 24, topTrailingRadius: 6, style: .continuous))
                        Said(session.online ? "في الطريق…" : "تنتظر الاتصال", 14, 22, .medium).foregroundStyle(p.muted).padding(.horizontal, 4)
                    }.accessibilityElement(children: .combine)
                }
            }.padding(.leading, 44).padding(.top, 14).frame(maxWidth: .infinity, alignment: .trailing).id("held")
        }
    }
    /// The first way to a page that is written in it.
    private func address(_ text: String) -> URL? {
        guard let at = text.range(of: "https?://\\S+", options: .regularExpression) else { return nil }
        return URL(string: String(text[at]).trimmingCharacters(in: CharacterSet(charactersIn: ".،,)؟!")))
    }
    private var newLine: some View {
        HStack(spacing: 12) { rule; Text("جديد").font(.plex(14, .semibold)).foregroundStyle(p.accent).fixedSize(); rule }.padding(.bottom, 12).accessibilityElement(children: .combine)
    }
    private var rule: some View { Rectangle().fill(p.thread).frame(height: 1) }
    private func message(_ one: J, headed: Bool) -> some View {
        let mine: Bool = one.b("mine"), by: String = one.s("by") ?? ""
        let corner = UnevenRoundedRectangle(topLeadingRadius: mine ? 24 : 6, bottomLeadingRadius: 24, bottomTrailingRadius: 24, topTrailingRadius: mine ? 6 : 24, style: .continuous)
        return VStack(alignment: mine ? .trailing : .leading, spacing: 3) {
            if headed && !mine && !by.isEmpty { Said(by, 14, 22, .semibold).foregroundStyle(p.accent).padding(.horizontal, 4) }
            Said(one.s("text") ?? "", 16, 27).foregroundStyle(mine ? .white : p.head).multilineTextAlignment(.leading).padding(.horizontal, 17).padding(.vertical, 9)
                .background(mine ? Brand.blue : p.tint, in: corner)
            HStack(spacing: 12) {
                Text(one.s("when") ?? "").font(.plex(14)).foregroundStyle(p.muted)
                if let way = address(one.s("text") ?? "") { Button { UIApplication.shared.open(way) } label: { Text("افتح الرابط").font(.plex(14, .semibold)).foregroundStyle(p.accent).frame(minWidth: 44, minHeight: 36).contentShape(Rectangle()) }.buttonStyle(Press()) }
                if let report = one.o("report") { Button { perform(report) } label: { Text("إبلاغ").font(.plex(14, .medium)).foregroundStyle(p.muted).frame(minWidth: 44, minHeight: 36).contentShape(Rectangle()) }.buttonStyle(Press()) }
            }.padding(.horizontal, 4)
        }.padding(mine ? .leading : .trailing, 44).frame(maxWidth: .infinity, alignment: mine ? .trailing : .leading)
    }
    private func foot(_ send: J) -> some View {
        let can: Bool = !written.isEmpty, hint: String = send.s("placeholder") ?? ""
        return HStack(alignment: .bottom, spacing: 10) {
            TextField(hint, text: $text, prompt: Text(hint).foregroundStyle(p.muted), axis: .vertical).lineLimit(1...5).font(.plex(16)).foregroundStyle(p.head).focused($writing)
                .padding(.horizontal, 20).padding(.vertical, 13).frame(minHeight: 54).background(p.tint, in: RoundedRectangle(cornerRadius: 27, style: .continuous)).accessibilityIdentifier("message")
            Button { submit(send) } label: {
                Image(systemName: "paperplane.fill").font(.system(size: 20, weight: .medium)).foregroundStyle(can ? Brand.navy : p.muted).frame(width: 54, height: 54).background(can ? Brand.green : p.accentSoft, in: Circle()).contentShape(Circle())
            }.buttonStyle(Press()).disabled(!can).accessibilityLabel("إرسال")
        }.padding(.horizontal, 16).padding(.vertical, 10).frame(maxWidth: 640).frame(maxWidth: .infinity).background(p.sheet)
    }
    private var unreadList: [String] { (read?.raw["args"] as? [Any])?.first as? [String] ?? [] }
    private var unread: String { unreadList.joined(separator: "|") }
    private func markRead() async {
        guard let read else { return }
        try? await Task.sleep(nanoseconds: 1_500_000_000)
        if Task.isCancelled || session.waits("readMessages", read.raw["args"] as? [Any] ?? []) { return }
        if (try? await session.command("readMessages", read.raw["args"] as? [Any] ?? [])) != nil { run() }
    }
    private func submit(_ send: J) {
        let body: String = written, place: String = line
        if body.isEmpty { return }
        text = ""; fresh = nil; Unsent.words[place] = nil
        going.append(body)
        let args = substitute(send.raw["args"] ?? [Any](), ["text": body]) as? [Any] ?? []
        Task {
            do {
                try await session.command(send.s("name") ?? "", args); run()
                try? await Task.sleep(nanoseconds: 8_000_000_000)
                going.removeAll { $0 == body }
            } catch {
                session.say(error.localizedDescription)
                going.removeAll { $0 == body }
                // Refused, it goes back to the field, even when its screen was left meanwhile.
                if (error as? ApiError)?.code != "queued" { if (Unsent.words[place] ?? "").isEmpty { Unsent.words[place] = body }; if text.isEmpty { text = body } }
            }
        }
    }
}
