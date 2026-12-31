import AVFoundation
import SwiftUI

// «سجّل واسمع نفسك»: his own voice beside the reciter's. It is kept in the app's private folder, out of every backup, and
// nothing listens to it: no speech is recognised and nothing is sent.

/// The phone's sound is taken by one of us at a time, and given back to whatever played before as soon as we are silent.
@MainActor enum Sound {
    private static var users = 0
    static func take(recording: Bool = false) throws {
        let session = AVAudioSession.sharedInstance()
        if recording { try session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, .allowBluetooth]) } else { try session.setCategory(.playback, mode: .default) }
        try session.setActive(true)
        users += 1
    }
    static func leave() {
        users = max(0, users - 1)
        if users > 0 { return }
        Task {
            // A moment of patience: the next page's recitation may already be on its way.
            try? await Task.sleep(nanoseconds: 1_200_000_000)
            if users == 0 { try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation) }
        }
    }
}

/// One recording: what was read, when, and how long. All of it is in the file's own name.
struct Take: Identifiable, Equatable {
    let file: URL, from: Int, to: Int, at: Date, seconds: Int
    var id: String { file.lastPathComponent }
    init(file: URL, from: Int, to: Int, at: Date, seconds: Int) { self.file = file; self.from = from; self.to = to; self.at = at; self.seconds = seconds }
    init?(_ file: URL) {
        let n = file.deletingPathExtension().lastPathComponent.split(separator: "-").compactMap { Int($0) }
        guard n.count == 4, file.pathExtension == "m4a", (1001...114_006).contains(n[0]), (n[0]...114_006).contains(n[1]) else { return nil }
        self.init(file: file, from: n[0], to: n[1], at: Date(timeIntervalSince1970: Double(n[2])), seconds: n[3])
    }
}
@MainActor @Observable final class Takes: NSObject, AVAudioPlayerDelegate {
    static let shared = Takes()
    private(set) var on = false
    private(set) var playing = ""
    private(set) var list: [Take] = []
    /// The phone does not let the app hear.
    var refused = false
    /// Only while its screen is open may the microphone be.
    @ObservationIgnored var open = false
    @ObservationIgnored private var recorder: AVAudioRecorder?
    @ObservationIgnored private var player: AVAudioPlayer?
    @ObservationIgnored private var span = (from: 0, to: 0)
    @ObservationIgnored private var since = Date()
    /// The loudest he has been since he began, so that a recording of silence is not taken for a recitation.
    @ObservationIgnored private var peak = 0.0
    @ObservationIgnored private var minder: Task<Void, Never>?
    @ObservationIgnored private var hook: NSObjectProtocol?
    private override init() {
        super.init()
        // A call comes in: what was recorded until then is kept.
        hook = NotificationCenter.default.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { note in
            let began = (note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt) == AVAudioSession.InterruptionType.began.rawValue
            MainActor.assumeIsolated { if began { Takes.shared.end(); Takes.shared.hush() } }
        }
    }
    private var folder: URL {
        var url = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("takes")
        if !FileManager.default.fileExists(atPath: url.path) {
            try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
            var values = URLResourceValues()
            values.isExcludedFromBackup = true
            try? url.setResourceValues(values)
        }
        return url
    }
    private var draft: URL { folder.appendingPathComponent("now.m4a") }
    func load() {
        #if DEBUG
        if Tour.on { list = Tour.takes; return }
        #endif
        // The app was closed in the middle of a recording: what is left of it cannot be played.
        if recorder == nil { try? FileManager.default.removeItem(at: draft) }
        list = ((try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? []).compactMap { Take($0) }.sorted { $0.at > $1.at }
    }
    /// The microphone is asked for here, at the first touch of the button, and nowhere else.
    func begin(_ from: Int, _ to: Int) async {
        if on { return }
        guard await AVAudioApplication.requestRecordPermission() else { refused = true; return }
        refused = false
        guard open, !on else { return }
        hush()
        do {
            try Sound.take(recording: true)
        } catch { failed(); return }
        do {
            let settings: [String: Any] = [AVFormatIDKey: Int(kAudioFormatMPEG4AAC), AVSampleRateKey: 44_100, AVNumberOfChannelsKey: 1, AVEncoderBitRateKey: 96_000]
            let made = try AVAudioRecorder(url: draft, settings: settings)
            made.isMeteringEnabled = true
            guard made.record() else { Sound.leave(); failed(); return }
            recorder = made; since = Date(); span = (from, to); peak = 0; on = true
            // Nobody touches the screen while he recites: left to itself the phone would lock, and cut him short.
            UIApplication.shared.isIdleTimerDisabled = true
        } catch { Sound.leave(); failed(); return }
        // Ten minutes, and it is forgotten open no longer.
        minder = Task {
            for _ in 0..<3000 {
                try? await Task.sleep(nanoseconds: 200_000_000)
                if Task.isCancelled { return }
                peak = max(peak, level())
            }
            Session.shared.say("بلغ التسجيل عشر دقائق فتوقّف، وهو محفوظ.", seconds: 4)
            end()
        }
    }
    private func failed() { Session.shared.say(speak("تعذّر فتح الميكروفون. أغلق ما يستعمله ثم أعد.", "تعذّر فتح الميكروفون. أغلقي ما يستعمله ثم أعيدي."), seconds: 4) }
    /// How loud he is now, from nothing to one.
    func level() -> Double {
        guard let recorder else { return 0 }
        recorder.updateMeters()
        return max(0, min(1, (Double(recorder.averagePower(forChannel: 0)) + 48) / 42))
    }
    func seconds() -> Int { on ? Int(Date().timeIntervalSince(since)) : 0 }
    /// Kept, with its place in its name. Less than a second is a slip of the finger.
    func end() {
        guard let made = recorder else { return }
        minder?.cancel(); minder = nil
        peak = max(peak, level())
        let ran = made.currentTime, long = Int((ran > 0 ? ran : Date().timeIntervalSince(since)).rounded())
        made.stop(); recorder = nil; on = false
        UIApplication.shared.isIdleTimerDisabled = false
        Sound.leave()
        if long >= 1 && peak < 0.1 {
            try? FileManager.default.removeItem(at: draft)
            Session.shared.say(speak("لم يصل صوتٌ إلى الميكروفون. اقترب منه وأعد.", "لم يصل صوتٌ إلى الميكروفون. اقتربي منه وأعيدي."), seconds: 4)
        } else if long >= 1 {
            let name = "\(span.from)-\(span.to)-\(Int(Date().timeIntervalSince1970))-\(long).m4a"
            do { try FileManager.default.moveItem(at: draft, to: folder.appendingPathComponent(name)) } catch { Session.shared.say(speak("تعذّر حفظ التسجيل. تأكّد من مساحة الهاتف.", "تعذّر حفظ التسجيل. تأكّدي من مساحة الهاتف."), seconds: 4) }
        }
        load()
        for old in list.dropFirst(12) { try? FileManager.default.removeItem(at: old.file) }
        list = Array(list.prefix(12))
    }
    func play(_ take: Take) {
        if playing == take.id { hush(); return }
        hush()
        guard (try? Sound.take()) != nil else { Session.shared.say("تعذّر تشغيل التسجيل."); return }
        guard let made = try? AVAudioPlayer(contentsOf: take.file) else { Sound.leave(); Session.shared.say("تعذّر تشغيل التسجيل."); return }
        made.delegate = self
        player = made; playing = take.id
        made.play()
    }
    func hush() {
        guard let player else { return }
        player.stop(); self.player = nil; playing = ""
        Sound.leave()
    }
    func drop(_ take: Take) { if playing == take.id { hush() }; try? FileManager.default.removeItem(at: take.file); load() }
    func forget() {
        if let recorder { minder?.cancel(); minder = nil; recorder.stop(); self.recorder = nil; on = false; UIApplication.shared.isIdleTimerDisabled = false; Sound.leave() }
        hush()
        try? FileManager.default.removeItem(at: folder)
        list = []; refused = false
    }
    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) { Task { @MainActor in Takes.shared.hush() } }
}

/* ——— Its screen ——— */
struct VoiceScreen: View {
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.scenePhase) private var phase
    @Environment(\.dynamicTypeSize) private var letters
    @Environment(\.dismiss) private var dismiss
    /// «from», «to» and the reciter; what is missing is read from the kept screens.
    let action: J
    @State private var portion = Portion(from: 1001, to: 1007)
    @State private var ready = false; @State private var picking = false; @State private var doomed: Take?
    @StateObject private var reciter = AyahPlayer()
    private var takes: Takes { Takes.shared }
    private var girl: Bool { session.girl }
    /// The last time he read these very verses.
    private var mine: Take? { takes.list.first { $0.from == portion.from && $0.to == portion.to } }
    private var hers: String { girl ? "سجّلي واسمعي نفسكِ" : "سجّل واسمع نفسك" }
    var body: some View {
        LowPage(low: .quiet(hers), back: { dismiss() }) { _ in
            VStack(alignment: .leading, spacing: 0) {
                if takes.refused { Refusal(text: speak("الميكروفون مغلقٌ لهذا التطبيق. افتح الإعدادات، ثم فعّل «الميكروفون».", "الميكروفون مغلقٌ لهذا التطبيق. افتحي الإعدادات، ثم فعّلي «الميكروفون»."), address: UIApplication.openSettingsURLString).padding(.bottom, 14) }
                passage
                if !takes.list.isEmpty { shelf }
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) { desk }
        .toolbar(.hidden, for: .navigationBar).background { SwipeBack() }
        .onAppear(perform: enter)
        .onDisappear { takes.open = false; takes.end(); takes.hush(); reciter.stop() }
        .onChange(of: phase) { _, now in if now == .background { takes.end(); takes.hush() } }
        .sheet(isPresented: $picking) { PassageSheet { from, to in picking = false; portion.from = from; portion.to = to }.dynamicTypeSize(letters).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationCornerRadius(26) }
        .alert("حذف هذا التسجيل؟", isPresented: Binding(get: { doomed != nil }, set: { if !$0 { doomed = nil } }), presenting: doomed) { take in
            Button(speak("احذفه", "احذفيه"), role: .destructive) { withAnimation { takes.drop(take) } }
            Button("تراجع", role: .cancel) {}
        } message: { _ in Text("لا يمكن استرجاعه.") }
    }
    private func enter() {
        takes.open = true; takes.load()
        if ready { return }
        ready = true
        let known = plannedIn(session.cached("mushaf")) ?? plannedIn(session.cached("today"))
        let voice = action.i("reciter") ?? session.cached("mushaf")?.o("screen")?.o("mushaf")?.i("reciter") ?? 6
        if let from = action.i("from"), let to = action.i("to"), to >= from { portion = Portion(from: from, to: to, reciter: voice) }
        else if let known { portion = Portion(from: known.from, to: known.to, reciter: voice) }
        else { portion.reciter = voice }
    }

    private var passage: some View {
        // With the largest letters the button stands under the name, and neither is broken.
        let line: AnyLayout = letters.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 8)) : AnyLayout(HStackLayout(spacing: 10))
        return VStack(alignment: .leading, spacing: 0) {
            line {
                Text(spanSaid(portion.from, portion.to)).font(.plex(20, .bold)).foregroundStyle(p.head).frame(maxWidth: .infinity, alignment: .leading)
                Button { reciter.stop(); takes.hush(); picking = true } label: { Text("مقطعٌ آخر").font(.titleS).foregroundStyle(p.accent).padding(.horizontal, 14).frame(minHeight: 44).background(p.accentSoft, in: Capsule()) }.buttonStyle(Press()).disabled(takes.on).opacity(takes.on ? 0.4 : 1)
            }
            Passage(from: portion.from, to: portion.to, heard: reciter.active).id("\(portion.from)-\(portion.to)").padding(.top, 12)
        }
    }

    /// The microphone between the two voices, always within reach of the thumb.
    private var desk: some View {
        VStack(spacing: 10) {
            if takes.on { VoiceWave().transition(.opacity) }
            Text(says).font(.titleM).foregroundStyle(.white).multilineTextAlignment(.center)
            HStack(alignment: .center, spacing: 14) {
                voice(girl ? "صوتكِ" : "صوتك", on: mine != nil && takes.playing == mine?.id, can: mine != nil && !takes.on) { if let mine { reciter.stop(); takes.play(mine) } }
                microphone
                voice("القارئ", on: reciter.playing, can: !takes.on) { hear() }
            }
            Text((girl ? "تسجيلكِ يبقى على هاتفكِ" : "تسجيلك يبقى على هاتفك") + "، ولا يسمعه أحد.").font(.small).foregroundStyle(Brand.blue100).multilineTextAlignment(.center)
        }
        .padding(.horizontal, 18).padding(.vertical, 16).frame(maxWidth: 620)
        .background(p.dark ? Brand.blueDeep : Brand.blue, in: RoundedRectangle(cornerRadius: 28, style: .continuous))
        .padding(.horizontal, 14).padding(.top, 6).padding(.bottom, 8).frame(maxWidth: .infinity)
        // However large the letters, the verses keep the greater part of the screen.
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .animation(.easeOut(duration: 0.2), value: takes.on)
    }
    private var says: String {
        if takes.on { return girl ? "اقرئي، ثم المسي الزرّ لتنهي" : "اقرأ، ثم المس الزرّ لتنهي" }
        if reciter.failed { return speak("تعذّر صوت القارئ. تأكّد من الشبكة ثم أعد.", "تعذّر صوت القارئ. تأكّدي من الشبكة ثم أعيدي.") }
        if mine != nil { return girl ? "والآن قارني بين الصوتين" : "والآن قارن بين الصوتين" }
        return girl ? "المسي الميكروفون واقرئي" : "المس الميكروفون واقرأ"
    }
    private var microphone: some View {
        Button {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            if takes.on { takes.end() } else { reciter.stop(); let asked = portion; Task { await takes.begin(asked.from, asked.to) } }
        } label: {
            Image(systemName: takes.on ? "stop.fill" : "mic.fill").font(.system(size: 30, weight: .semibold)).foregroundStyle(takes.on ? Brand.blue : .white)
                .frame(width: 80, height: 80).background(takes.on ? Color.white : Brand.greenStrong, in: Circle()).overlay(Circle().stroke(.white.opacity(0.35), lineWidth: 3).padding(-5))
        }.buttonStyle(Press()).accessibilityLabel(takes.on ? speak("أوقف التسجيل", "أوقفي التسجيل") : speak("ابدأ التسجيل", "ابدئي التسجيل")).accessibilityIdentifier("record")
    }
    private func voice(_ label: String, on: Bool, can: Bool, act: @escaping () -> Void) -> some View {
        let verb: String = on ? speak("أوقف ", "أوقفي ") : speak("اسمع ", "اسمعي ")
        return Button { UISelectionFeedbackGenerator().selectionChanged(); act() } label: {
            VStack(spacing: 5) {
                Image(systemName: on ? "stop.fill" : "play.fill").font(.system(size: 17, weight: .semibold))
                Text(label).font(.titleS).lineLimit(1).minimumScaleFactor(0.7)
            }.foregroundStyle(on ? Brand.blue : .white).frame(maxWidth: .infinity, minHeight: 62).background(on ? Color.white : Color.white.opacity(0.14), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        }.buttonStyle(Press()).disabled(!can).opacity(can ? 1 : 0.4).accessibilityLabel(verb + label)
    }
    private func hear() {
        if reciter.playing { reciter.stop(); return }
        takes.hush()
        let asked = portion
        Task { await reciter.play(reciter: asked.reciter, codes: versesFrom(asked.from, asked.to), rounds: 1) }
    }

    private var shelf: some View {
        VStack(alignment: .leading, spacing: 0) {
            SheetHead(title: girl ? "تسجيلاتكِ" : "تسجيلاتك", sub: "آخر اثني عشر").padding(.bottom, 6)
            ForEach(takes.list) { take in row(take) }
        }
    }
    private func row(_ take: Take) -> some View {
        let on = takes.playing == take.id
        let verb: String = on ? speak("أوقف ", "أوقفي ") : speak("شغّل ", "شغّلي ")
        return HStack(spacing: 4) {
            Button { reciter.stop(); takes.play(take) } label: {
                HStack(spacing: 12) {
                    Image(systemName: on ? "stop.fill" : "play.fill").font(.system(size: 15)).foregroundStyle(on ? .white : p.accent).frame(width: 44, height: 44).background(on ? Brand.blue : p.accentSoft, in: Circle())
                    VStack(alignment: .leading, spacing: 0) { Text(spanSaid(take.from, take.to)).font(.titleS).foregroundStyle(p.head); Text(daySaid(take.at) + " · " + length(take.seconds)).font(.small).foregroundStyle(p.muted) }
                    Spacer(minLength: 0)
                }.contentShape(Rectangle())
            }.buttonStyle(Press()).accessibilityLabel(verb + spanSaid(take.from, take.to) + "، " + daySaid(take.at))
            Button { doomed = take } label: { Image(systemName: "trash").font(.system(size: 15)).foregroundStyle(p.muted).frame(width: 44, height: 44).contentShape(Rectangle()) }.buttonStyle(Press()).accessibilityLabel(speak("احذف هذا التسجيل", "احذفي هذا التسجيل"))
        }.padding(.vertical, 4).disabled(takes.on)
    }
    private func length(_ seconds: Int) -> String {
        seconds < 60 ? counted(seconds, "ثانية", "ثانيتان", "ثوانٍ", "ثانيةً") : counted(seconds / 60, "دقيقة", "دقيقتان", "دقائق", "دقيقةً")
    }
}

/// His voice as it is heard now, and for how long.
private struct VoiceWave: View {
    @Environment(\.accessibilityReduceMotion) private var still
    var body: some View {
        TimelineView(.periodic(from: .now, by: still ? 0.5 : 0.07)) { line in
            let time = line.date.timeIntervalSinceReferenceDate, loud = Takes.shared.level()
            HStack(spacing: 4) {
                ForEach(0..<19, id: \.self) { n in bar(n, time, loud) }
                Text(ar(Takes.shared.seconds()) + " ث").font(.titleS).monospacedDigit().foregroundStyle(.white).frame(minWidth: 44).padding(.leading, 6)
            }
        }.frame(height: 34).accessibilityElement(children: .ignore).accessibilityLabel("يُسجَّل صوتك الآن")
    }
    private func bar(_ n: Int, _ time: Double, _ loud: Double) -> some View {
        let swing: Double = still ? 0.7 : 0.6 + 0.4 * sin(time * 7 + Double(n) * 0.9)
        return Capsule().fill(Brand.green).frame(width: 4, height: 5 + 27 * CGFloat(loud * swing))
    }
}

/// The verses written out in the mushaf's own letters, a part for each surah and page.
struct Passage: View {
    @Environment(\.palette) private var p
    let from: Int; let to: Int
    /// The word the reciter is saying.
    var heard: String? = nil
    private struct Part: Identifiable { let id: String; let surah: Int; let opens: Bool; let font: String; let words: [Word] }
    @State private var parts: [Part] = []; @State private var missing = false; @State private var tries = 0
    var body: some View {
        // Only what is seen is laid out: a whole surah may be asked for, and the longest has six thousand words.
        LazyVStack(alignment: .leading, spacing: 10) {
            ForEach(parts) { part in
                if part.opens { Text("سورة " + surahNames[part.surah - 1]).font(.labelM).foregroundStyle(p.greenInk).frame(maxWidth: .infinity).padding(.vertical, 5).background(p.greenSoft, in: Capsule()) }
                VerseWords(words: part.words, font: part.font, size: 29, lit: heard.map { Set([$0]) } ?? Set<String>())
            }
            if parts.isEmpty || missing { waiting }
        }.task(id: tries) { await load() }
    }
    @ViewBuilder private var waiting: some View {
        if missing {
            Text(parts.isEmpty ? speak("تعذّر تحميل الآيات؛ تأكّد من الاتصال.", "تعذّر تحميل الآيات؛ تأكّدي من الاتصال.") : speak("لم تصل بقيّة الآيات؛ تأكّد من الاتصال.", "لم تصل بقيّة الآيات؛ تأكّدي من الاتصال.")).font(.body2).foregroundStyle(p.muted)
            BrandButton(label: speak("حمّلها من جديد", "حمّليها من جديد"), style: "soft") { tries += 1 }
        } else { ProgressView().tint(p.accent).frame(maxWidth: .infinity, minHeight: 90) }
    }
    private func load() async {
        missing = false
        var out: [Part] = []
        for number in pageOf(from)...max(pageOf(from), pageOf(to)) {
            guard let page = try? await MushafStore.shared.load(number) else { if !Task.isCancelled { missing = true; parts = out }; return }
            let words = page.words(from: from, to: to)
            for surah in max(1, from / 1000)...max(1, to / 1000) {
                let own = words.filter { $0.key.map { codeOf($0) / 1000 } == surah }
                guard let first = own.first?.key else { continue }
                out.append(Part(id: "\(number)-\(surah)", surah: surah, opens: codeOf(first) % 1000 == 1 || (surah != out.last?.surah && !out.isEmpty), font: page.fontName, words: own))
            }
            // Read as it comes, a page at a time.
            parts = out
        }
    }
}

/// Any passage he wishes: a surah, and from which verse to which.
struct PassageSheet: View {
    @Environment(\.palette) private var p
    let done: (Int, Int) -> Void
    @State private var surah = 0; @State private var query = ""; @State private var from = ""; @State private var to = ""
    private var verses: (Int, Int)? {
        guard surah > 0, let a = numberIn(from), let b = numberIn(to), a >= 1, a <= b, b <= ayahCounts[surah - 1] else { return nil }
        return (a, b)
    }
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(speak("اختر المقطع", "اختاري المقطع")).font(.title2b).foregroundStyle(p.head)
            if surah == 0 { list } else { chosen; Spacer() }
        }.padding(18).background(p.sheet)
    }
    private var list: some View {
        let wanted = plainArabic(query.trimmingCharacters(in: .whitespaces))
        let found = surahNames.indices.filter { wanted.isEmpty || plainArabic(surahNames[$0]).contains(wanted) }
        return VStack(spacing: 10) {
            InputField(label: speak("ابحث عن السورة", "ابحثي عن السورة"), text: $query)
            ScrollView { LazyVStack(spacing: 8) { ForEach(found, id: \.self) { n in IndexRow(number: n + 1, name: surahNames[n], note: counted(ayahCounts[n], "آية", "آيتان", "آيات", "آيةً")) { surah = n + 1; from = "١"; to = ar(ayahCounts[n]) } } } }
        }
    }
    @ViewBuilder private var chosen: some View {
        Button { surah = 0 } label: { HStack { Text("سورة " + surahNames[surah - 1]).font(.title2b).foregroundStyle(p.head); Spacer(); Text(speak("غيّرها", "غيّريها")).font(.plex(14, .bold)).foregroundStyle(p.accent) }.padding(14).background(p.card, in: RoundedRectangle(cornerRadius: 18, style: .continuous)) }.buttonStyle(Press())
        HStack(spacing: 10) { InputField(label: "من آية", text: $from, keyboard: .numberPad); InputField(label: "إلى آية", text: $to, keyboard: .numberPad) }
        Text(verses.map { spanName(surah, $0.0, $0.1) } ?? "آيات السورة من ١ إلى \(ar(ayahCounts[surah - 1]))").font(.titleS).foregroundStyle(verses == nil ? p.accent : p.greenInk)
        BrandButton(label: "هذا المقطع", style: "green", enabled: verses != nil) { if let verses { done(surah * 1000 + verses.0, surah * 1000 + verses.1) } }
    }
}
