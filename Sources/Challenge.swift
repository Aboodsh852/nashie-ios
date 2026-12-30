import SwiftUI

// «تحدّي الوِرد»: five questions from what he is reading today, or from any passage. Words are put in their order, a word is
// found for its place, a verse for the one before it. The verse stands whole and in its own letters; a part of one is never
// shown as if it were a verse. No points, no clock, no sounds; nothing is sent, and what was hard is offered once more.

/* ——— The verses ——— */
struct Ayah: Identifiable {
    /// surah * 1000 + ayah
    let code: Int
    let words: [Word]
    /// The sign that closes it, with its number.
    let sign: Word?
    /// The page's own face, or the app's where that could not be fetched.
    let font: String
    var id: Int { code }
    var place: String { surahNames[code / 1000 - 1] + " " + ar(code % 1000) }
    var said: String { words.compactMap(\.text).joined(separator: " ") }
}
func ayahsIn(_ words: [Word], font: String) -> [Ayah] {
    var out: [Ayah] = []
    var code = 0, held: [Word] = []
    func close(_ sign: Word?) { if code > 0 && !held.isEmpty { out.append(Ayah(code: code, words: held, sign: sign, font: font)) }; held = [] }
    for word in words {
        guard let key = word.key else { continue }
        let own: Int = codeOf(key)
        if own != code { close(nil); code = own }
        if word.isWord { held.append(word) } else { close(word) }
    }
    close(nil)
    return out
}
/// The verses asked about; fewer than three are widened by their neighbours of the same surah on the same page.
func passageOf(_ all: [Ayah], _ from: Int, _ to: Int) -> [Ayah] {
    var low: Int = all.firstIndex { $0.code >= from } ?? 0
    var high: Int = all.lastIndex { $0.code <= to } ?? all.count - 1
    guard low <= high, all.indices.contains(low), all.indices.contains(high) else { return [] }
    while high - low < 2 {
        if high + 1 < all.count && all[high + 1].code / 1000 == all[high].code / 1000 { high += 1 }
        else if low > 0 && all[low - 1].code / 1000 == all[low].code / 1000 { low -= 1 }
        else { break }
    }
    return Array(all[low...high])
}

/* ——— The questions ——— */
struct Riddle: Identifiable {
    enum Kind { case order, fill, next }
    /// A word of the passage; or a whole verse, when `word` is less than nothing.
    struct Offer: Identifiable, Equatable { let id: Int; let verse: Int; let word: Int }
    let id: Int
    let kind: Kind
    /// Its verse, by its place in the passage.
    let verse: Int
    /// The words taken out of it, in their order.
    let out: [Int]
    /// What is offered, shuffled; and which of it is the answer (of words to be ordered, each has its turn).
    let offers: [Offer]
    let answer: Int
}
/// Chance, the same each time for the same seed.
struct Dice: RandomNumberGenerator {
    var state: UInt64
    mutating func next() -> UInt64 {
        state = state &+ 0x9E37_79B9_7F4A_7C15
        var z: UInt64 = state
        z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
        z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
        return z ^ (z >> 31)
    }
}
/// Verses that resemble each other (Resources/twins.json): they never stand as answers against one another.
enum Twins {
    private static let table: [String: [String]] = {
        guard let url = Bundle.main.url(forResource: "twins", withExtension: "json"), let data = try? Data(contentsOf: url) else { return [:] }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: [String]] ?? [:]
    }()
    private static func name(_ code: Int) -> String { "\(code / 1000):\(code % 1000)" }
    static func alike(_ a: Int, _ b: Int) -> Bool {
        let one: String = name(a), other: String = name(b)
        return table[one]?.contains(other) == true || table[other]?.contains(one) == true
    }
}
/// The maker of the questions. All of it is counted on words without their vowels.
struct Asker {
    let verses: [Ayah]
    /// The words of each verse, folded as the search folds them.
    let bare: [[String]]
    var dice: Dice
    init(_ verses: [Ayah], seed: UInt64) {
        self.verses = verses
        bare = verses.map { verse in verse.words.map { Seeker.fold($0.text ?? "") } }
        dice = Dice(state: seed)
    }
    /// Five, in this order of kinds; a verse that cannot be asked in one way is asked in another.
    mutating func five() -> [Riddle] {
        let wanted: [Riddle.Kind] = [.order, .fill, .next, .fill, .order]
        var out: [Riddle] = []
        var used = Set<Int>()
        for kind in wanted {
            var made: Riddle? = make(kind, out.count, used)
            if made == nil { made = make(.order, out.count, used) }
            if made == nil { made = make(.fill, out.count, used) }
            // Fewer verses than questions: one of them comes back, asked in another way.
            for other in [kind, .fill, .order, .next] where made == nil {
                let asked: Set<Int> = Set(out.filter { $0.kind == other }.map { $0.verse })
                made = make(other, out.count, asked)
            }
            if let made { out.append(made); used.insert(made.verse) }
        }
        return out
    }
    private mutating func make(_ kind: Riddle.Kind, _ id: Int, _ used: Set<Int>) -> Riddle? {
        for at in verses.indices.shuffled(using: &dice) where !used.contains(at) {
            let made: Riddle?
            switch kind { case .order: made = order(at, id); case .fill: made = fill(at, id); case .next: made = next(at, id) }
            if let made { return made }
        }
        return nil
    }
    /// Three words at least. Six at most are open at once, and in a long verse its last five.
    private mutating func order(_ at: Int, _ id: Int) -> Riddle? {
        let count: Int = verses[at].words.count
        guard count >= 3 else { return nil }
        let open: Int = count <= 8 ? min(count, 6) : 5
        let out: [Int] = Array((count - open)..<count)
        var mixed: [Int] = out.shuffled(using: &dice)
        if mixed == out { mixed.reverse() }
        var offers: [Riddle.Offer] = []
        for (n, word) in mixed.enumerated() { offers.append(Riddle.Offer(id: n, verse: at, word: word)) }
        return Riddle(id: id, kind: .order, verse: at, out: out, offers: offers, answer: 0)
    }
    /// «السكينة», «والسكينة» and «سكينة» are one word to the ear.
    private func stem(_ word: String) -> String {
        let bare: String = word.count > 3 && (word.hasPrefix("و") || word.hasPrefix("ف")) ? String(word.dropFirst()) : word
        return bare.count > 4 && bare.hasPrefix("ال") ? String(bare.dropFirst(2)) : bare
    }
    private mutating func fill(_ at: Int, _ id: Int) -> Riddle? {
        let mine: [String] = bare[at]
        // Not the first, and not a particle.
        let places: [Int] = Array(mine.indices.filter { $0 > 0 && mine[$0].count > 2 }.shuffled(using: &dice).prefix(4))
        for place in places {
            let right: String = mine[place]
            let before: [String] = Array(mine[..<place].suffix(2)), after: [String] = Array(mine[(place + 1)...].prefix(2))
            let fits: Set<String> = Seeker.fitting(before: before, after: after)
            var taken: Set<String> = [stem(right)], wrong: [(verse: Int, word: Int)] = []
            // From the other verses of the passage first, then from this one.
            let others: [Int] = verses.indices.filter { $0 != at && !Twins.alike(verses[$0].code, verses[at].code) }.shuffled(using: &dice) + [at]
            search: for verse in others {
                for word in bare[verse].indices.shuffled(using: &dice) {
                    let one: String = bare[verse][word]
                    if one.count < 3 || taken.contains(stem(one)) || fits.contains(one) { continue }
                    taken.insert(stem(one)); wrong.append((verse, word))
                    if wrong.count == 2 { break search }
                    if verse != at { break }
                }
            }
            if wrong.count < 2 {
                // A short passage: two from one verse.
                again: for verse in others {
                    for word in bare[verse].indices {
                        let one: String = bare[verse][word]
                        if one.count < 3 || taken.contains(stem(one)) || fits.contains(one) { continue }
                        taken.insert(stem(one)); wrong.append((verse, word))
                        if wrong.count == 2 { break again }
                    }
                }
            }
            guard wrong.count == 2 else { continue }
            var all: [(verse: Int, word: Int)] = wrong + [(verse: at, word: place)]
            all.shuffle(using: &dice)
            var offers: [Riddle.Offer] = []
            for (n, one) in all.enumerated() { offers.append(Riddle.Offer(id: n, verse: one.verse, word: one.word)) }
            let answer: Int = all.firstIndex { $0.verse == at && $0.word == place } ?? 0
            return Riddle(id: id, kind: .fill, verse: at, out: [place], offers: offers, answer: answer)
        }
        return nil
    }
    private mutating func next(_ at: Int, _ id: Int) -> Riddle? {
        let right: Int = at + 1
        guard right < verses.count, verses[right].code == verses[at].code + 1, !Seeker.repeated(verses[at].code) else { return nil }
        var wrong: [Int] = []
        for one in verses.indices.shuffled(using: &dice) where one != at && one != right && !resembles(one, right) {
            if wrong.contains(where: { opening($0) == opening(one) }) { continue }
            wrong.append(one)
            if wrong.count == 2 { break }
        }
        guard wrong.count == 2 else { return nil }
        let all: [Int] = (wrong + [right]).shuffled(using: &dice)
        var offers: [Riddle.Offer] = []
        for (n, one) in all.enumerated() { offers.append(Riddle.Offer(id: n, verse: one, word: -1)) }
        return Riddle(id: id, kind: .next, verse: at, out: [], offers: offers, answer: all.firstIndex(of: right) ?? 0)
    }
    /// The words that are shown of a verse when it is offered.
    private func opening(_ at: Int) -> [String] { Array(bare[at].prefix(4)) }
    private func resembles(_ a: Int, _ b: Int) -> Bool {
        if Twins.alike(verses[a].code, verses[b].code) || Array(bare[a].prefix(3)) == Array(bare[b].prefix(3)) { return true }
        let one = Set(bare[a]), other = Set(bare[b])
        let shared: Double = Double(one.intersection(other).count)
        return shared >= 0.6 * Double(one.count) || shared >= 0.6 * Double(other.count)
    }
}

/* ——— A game ——— */
@MainActor @Observable final class Contest {
    enum Phase { case choosing, loading, failed, short, asking, ended }
    private(set) var phase = Phase.choosing
    private(set) var verses: [Ayah] = []
    private(set) var riddles: [Riddle] = []
    private(set) var at = 0
    /// How many of the open places are filled, and by which of what was offered.
    private(set) var filled = 0
    private(set) var placed: [Int: Int] = [:]
    private(set) var misses = 0
    private(set) var solved = false
    /// It was shown to him: his answer stands with a green ring.
    private(set) var shown = false
    /// How often each was touched in vain: it shakes once for each.
    private(set) var shakes: [Int: Int] = [:]
    private(set) var hard: [Int] = []
    private(set) var span = Portion(from: 0, to: 0)
    private var busy = false
    private var turn = 0

    var riddle: Riddle? { riddles.indices.contains(at) ? riddles[at] : nil }
    var ayah: Ayah? { riddle.map { verses[$0.verse] } }
    /// The verses that were hard, each once.
    var hardVerses: [Ayah] {
        var seen = Set<Int>(), out: [Ayah] = []
        for one in riddles where hard.contains(one.id) && seen.insert(one.verse).inserted { out.append(verses[one.verse]) }
        return out
    }
    var hardCount: Int { hard.count }

    func start(_ from: Int, _ to: Int) async {
        phase = .loading; span = Portion(from: from, to: to); turn += 1
        let mine: Int = turn
        do {
            // Of a long passage three pages, other ones each time.
            let whole: [Int] = Array(pageOf(from)...max(pageOf(from), pageOf(to)))
            let begin: Int = whole.count > 3 ? Int.random(in: 0...(whole.count - 3)) : 0
            var all: [Ayah] = [], missing: Error?
            for number in whole[begin..<min(whole.count, begin + 3)] {
                // With no network the pages that the phone holds are enough; it fails only where it holds none of them.
                do {
                    let page = try await MushafStore.shared.readable(number)
                    all += ayahsIn(page.words, font: page.font)
                } catch { missing = error }
            }
            guard mine == turn else { return }
            if all.isEmpty, let missing { throw missing }
            verses = passageOf(all, from, to)
            await ask()
        } catch { if mine == turn { phase = .failed } }
    }
    /// Five others of the same passage.
    func ask() async {
        let mine: Int = turn, own: [Ayah] = verses, seed: UInt64 = Contest.seed
        let made: [Riddle] = await Task.detached(priority: .userInitiated) { () -> [Riddle] in
            var asker = Asker(own, seed: seed)
            return asker.five()
        }.value
        guard mine == turn else { return }
        riddles = made; hard = []; at = 0
        settle()
        phase = made.isEmpty ? .short : .asking
    }
    private static var seed: UInt64 {
        #if DEBUG
        if Tour.on || Tour.use { return 5 }
        #endif
        return UInt64.random(in: 1...UInt64.max)
    }
    /// The hard ones once more.
    func again() {
        riddles = riddles.filter { hard.contains($0.id) }
        hard = []; at = 0
        settle()
        phase = .asking
    }
    private func settle() { filled = 0; placed = [:]; misses = 0; solved = false; shown = false; shakes = [:]; busy = false }

    /// Whether it is what is asked for now. Two of the same words in one verse may take each other's place.
    func isRight(_ offer: Riddle.Offer) -> Bool {
        guard let riddle else { return false }
        if riddle.kind != .order { return offer.id == riddle.answer }
        guard riddle.out.indices.contains(filled) else { return false }
        let words: [Word] = verses[riddle.verse].words, due: Int = riddle.out[filled]
        return offer.word == due || Seeker.fold(words[offer.word].text ?? "") == Seeker.fold(words[due].text ?? "")
    }
    /// What is still offered.
    var left: [Riddle.Offer] {
        guard let riddle else { return [] }
        let gone: Set<Int> = Set(placed.values)
        return riddle.kind == .next ? riddle.offers : riddle.offers.filter { !gone.contains($0.id) }
    }
    func touch(_ offer: Riddle.Offer, still: Bool) {
        guard !busy, !solved, let riddle else { return }
        if isRight(offer) {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            fill(offer, riddle, still, wait: 1_300_000_000)
        } else {
            misses += 1
            withAnimation(still ? nil : .linear(duration: 0.32)) { shakes[offer.id, default: 0] += 1 }
            UIImpactFeedbackGenerator(style: .soft).impactOccurred()
            if misses == 2 && !hard.contains(riddle.id) { hard.append(riddle.id) }
            if misses >= 2 && riddle.kind != .order, let right = riddle.offers.first(where: { $0.id == riddle.answer }) {
                shown = true
                UIAccessibility.post(notification: .announcement, argument: "هي: " + offerSaid(right))
                fill(right, riddle, still, wait: 2_600_000_000)
            } else { UIAccessibility.post(notification: .announcement, argument: speak("ليست هي، جرّب غيرها", "ليست هي، جرّبي غيرها")) }
        }
    }
    private func fill(_ offer: Riddle.Offer, _ riddle: Riddle, _ still: Bool, wait: UInt64) {
        busy = true
        withAnimation(still ? nil : .easeInOut(duration: 0.28)) { placed[filled] = offer.id; filled += 1 }
        let done: Bool = riddle.kind != .order || filled == riddle.out.count, mine: Int = turn, asked: Int = at
        if done { solved = true } else { misses = 0 }
        Task {
            // Two quick touches are one: the words are still on their way to their places.
            try? await Task.sleep(nanoseconds: 300_000_000)
            guard mine == turn, asked == at else { return }
            if !done { busy = false; return }
            UIAccessibility.post(notification: .announcement, argument: verses[riddle.verse].said)
            try? await Task.sleep(nanoseconds: UIAccessibility.isVoiceOverRunning ? wait * 3 : wait)
            guard mine == turn, asked == at, phase == .asking else { return }
            withAnimation(still ? nil : .easeInOut(duration: 0.3)) { onward() }
        }
    }
    private func onward() {
        if at + 1 < riddles.count { at += 1; settle(); return }
        // All of them are finished: he read today.
        ReadDays.shared.add()
        phase = .ended
    }
    func offerSaid(_ offer: Riddle.Offer) -> String {
        let verse: Ayah = verses[offer.verse]
        if offer.word >= 0 { return verse.words[offer.word].text ?? "" }
        return verse.words.count <= 5 ? verse.said : verse.words.prefix(4).compactMap(\.text).joined(separator: " ")
    }
    /// The screen is closed: nothing of it goes on.
    func leave() { turn += 1 }

    #if DEBUG
    /// For the pictures: a question of this kind, some way into it; or the end, with this many hard ones.
    func rehearse(_ what: String) {
        let kinds: [String: Riddle.Kind] = ["order": .order, "hint": .order, "fill": .fill, "shown": .fill, "next": .next]
        if let count = Int(what.replacingOccurrences(of: "end", with: "")) { hard = Array(riddles.map(\.id).prefix(count)); phase = .ended; return }
        guard let kind = kinds[what] else { return }
        let wanted: [Int] = riddles.indices.filter { riddles[$0].kind == kind }
        guard let first = wanted.min(by: { riddles[$0].out.count < riddles[$1].out.count }) else { return }
        at = first; settle()
        let riddle: Riddle = riddles[first]
        if kind == .order {
            for _ in 0..<min(2, riddle.out.count - 1) { if let one = left.first(where: { isRight($0) }) { placed[filled] = one.id; filled += 1 } }
            if what == "hint" { misses = 2 }
        }
        if what == "shown" { shown = true; solved = true; placed[0] = riddle.answer; filled = 1 }
    }
    #endif
}

/* ——— Its screen ——— */
struct Challenge: View {
    struct Start: Identifiable { let id = UUID(); let passages: [Passed] }
    @EnvironmentObject private var session: Session
    @Environment(\.palette) private var p
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var still
    @Environment(\.dynamicTypeSize) private var letters
    let start: Start
    #if DEBUG
    var rehearsal: String? = nil
    #endif
    @State private var game = Contest()
    @State private var asking = false
    @State private var picking = false
    private var passage: String { game.span.from > 1000 ? spanSaid(game.span.from, game.span.to) : "" }

    var body: some View {
        // One thing for all of the game: what appears and leaves is the page itself, not its question.
        ZStack {
            if game.phase == .ended { ChallengeEnd(game: game, girl: session.girl, passage: passage, close: { dismiss() }, other: { asking = true }) }
            else { question }
        }
        .onAppear(perform: begin)
        .onDisappear { game.leave(); StatusLight.set("challenge", false) }
        // The end is a page of its own, and says for itself what stands under the clock.
        .onChange(of: game.phase == .ended) { _, over in StatusLight.set("challenge", !over) }
        .confirmationDialog(speak("من أين تريد التحدّي؟", "من أين تريدين التحدّي؟"), isPresented: $asking, titleVisibility: .visible) {
            ForEach(start.passages) { one in Button(named(one)) { play(one.from, one.to) } }
            Button("مقطعٌ آخر") { picking = true }
            Button("تراجع", role: .cancel) {}
        }
        .sheet(isPresented: $picking, onDismiss: { if game.phase == .choosing { dismiss() } }) {
            PassageSheet { from, to in play(from, to); picking = false }
                .dynamicTypeSize(letters).environmentObject(session).environment(\.palette, p).environment(\.layoutDirection, .rightToLeft).presentationCornerRadius(26)
        }
    }
    private func named(_ one: Passed) -> String { one.kind.isEmpty ? one.title : one.kind + ": " + one.title }
    private func begin() {
        StatusLight.set("challenge", true)
        guard game.phase == .choosing else { return }
        if let first = start.passages.first { play(first.from, first.to) } else { picking = true }
    }
    private func play(_ from: Int, _ to: Int) {
        Task {
            await game.start(from, to)
            #if DEBUG
            if let rehearsal { game.rehearse(rehearsal) }
            #endif
        }
    }

    private var question: some View {
        GeometryReader { geo in
            let top: CGFloat = geo.safeAreaInsets.top, foot: CGFloat = max(22, 56 - geo.safeAreaInsets.bottom), fall: CGFloat = geo.size.width > 480 ? 56 : 42
            VStack(spacing: 0) {
                head(top).background(alignment: .top) { SkyGround().padding(.bottom, -90) }
                board.padding(.top, fall + 14).padding(.bottom, foot).padding(.horizontal, 20).frame(maxWidth: 600).frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(alignment: .top) { SheetGround(fall: fall) }
            }.padding(.top, -top)
        }.background(p.sheet.ignoresSafeArea())
    }
    private var title: String {
        guard game.phase == .asking, let riddle = game.riddle else { return "تحدّي الوِرد" }
        switch riddle.kind {
        case .order: return speak("رتّب الآية", "رتّبي الآية")
        case .fill: return speak("أكمل الآية", "أكملي الآية")
        case .next: return "ما التالية؟"
        }
    }
    /// Where the verse is; before the first question, the passage.
    private var place: String {
        if game.phase == .asking { return game.ayah?.place ?? " " }
        return passage.isEmpty ? " " : passage
    }
    private func head(_ top: CGFloat) -> some View {
        VStack(spacing: 0) {
            HStack {
                SkyButton(icon: "xmark", label: "إغلاق", id: "challenge-close") { dismiss() }
                Spacer(minLength: 0)
                FiveSteps(at: game.phase == .asking ? game.at : 0, of: max(1, game.phase == .asking ? game.riddles.count : 5))
                Spacer(minLength: 0)
                SkyButton(icon: "text.book.closed", label: speak("اختر مقطعاً آخر", "اختاري مقطعاً آخر"), id: "challenge-source") { asking = true }
            }.padding(.horizontal, 18)
            Said(title, 30, 42, .bold).foregroundStyle(.white).multilineTextAlignment(.center).accessibilityAddTraits(.isHeader).padding(.top, 14)
            Said(place, 15, 24, .medium).foregroundStyle(Brand.blue100)
        }
        .padding(.top, top + 7).padding(.bottom, 28).frame(maxWidth: .infinity).dynamicTypeSize(...DynamicTypeSize.accessibility1)
    }
    @ViewBuilder private var board: some View {
        switch game.phase {
        case .asking: if let riddle = game.riddle, let ayah = game.ayah { RiddleBoard(game: game, riddle: riddle, ayah: ayah).id(riddle.id).transition(.opacity) }
        case .failed: trouble("تعذّر فتح الصفحة", "يلزمها اتصالٌ بالشبكة في المرّة الأولى.", speak("حاول مرّةً أخرى", "حاولي مرّةً أخرى")) { play(game.span.from, game.span.to) }
        case .short: trouble("هذا المقطع قصير", speak("اختر مقطعاً أطول منه.", "اختاري مقطعاً أطول منه."), speak("اختر المقطع", "اختاري المقطع")) { picking = true }
        case .loading: ProgressView().tint(p.accent).controlSize(.large).frame(maxWidth: .infinity, maxHeight: .infinity)
        case .choosing, .ended: Color.clear
        }
    }
    private func trouble(_ what: String, _ why: String, _ way: String, _ act: @escaping () -> Void) -> some View {
        VStack(spacing: 18) {
            VStack(spacing: 0) {
                Said(what, 20, 30, .bold).foregroundStyle(p.head)
                Said(why, 16, 26, .medium).foregroundStyle(p.muted)
            }.multilineTextAlignment(.center)
            SoftButton(label: way, act: act).frame(maxWidth: 280)
        }.frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
/// A round button on the sky.
struct SkyButton: View {
    let icon: String; let label: String; let id: String; let act: () -> Void
    var body: some View {
        Button(action: act) { Image(systemName: icon).font(.system(size: 17, weight: .semibold)).foregroundStyle(.white).frame(width: 44, height: 44).background(Color.white.opacity(0.15), in: Circle()).contentShape(Circle()) }
            .buttonStyle(Press()).accessibilityLabel(label).accessibilityIdentifier(id)
    }
}
/// Where he is of the five.
struct FiveSteps: View {
    let at: Int; let of: Int
    var body: some View {
        HStack(spacing: 14) { ForEach(0..<of, id: \.self) { n in bead(n) } }
            .background { Capsule().fill(Color.white.opacity(0.3)).frame(height: 2).padding(.horizontal, 6) }
            .accessibilityElement(children: .ignore).accessibilityLabel(said)
    }
    private var said: String { at < of ? "السؤال " + ar(at + 1) + " من " + ar(of) : "تمّت كلّها" }
    private func bead(_ n: Int) -> some View {
        Circle().fill(n < at ? Brand.green : n == at ? .white : Brand.blue300).frame(width: 14, height: 14)
            .background { if n == at { Circle().fill(Color.white.opacity(0.22)).padding(-5) } }.animation(.easeOut(duration: 0.24), value: at)
    }
}

/// Which words stand on which line, and how wide each line is. The number of a verse never stands on a line of its own: it goes
/// with the last word, whichever line that is on.
func verseLines(_ wide: [CGFloat], gap: CGFloat, room: CGFloat, numbered: Bool) -> [(items: [Int], width: CGFloat)] {
    var out: [(items: [Int], width: CGFloat)] = [(items: [], width: 0)]
    var index = 0
    while index < wide.count {
        let paired: Bool = numbered && index == wide.count - 2
        let group: [Int] = paired ? [index, index + 1] : [index]
        let own: CGFloat = paired ? wide[index] + gap + wide[index + 1] : wide[index]
        let last: Int = out.count - 1
        let grown: CGFloat = out[last].items.isEmpty ? own : out[last].width + gap + own
        if grown > room && !out[last].items.isEmpty { out.append((items: group, width: own)) } else { out[last].items += group; out[last].width = grown }
        index += group.count
    }
    return out
}
/// Words that run from the right, line after line, each line in the middle of its row.
struct CentredLines: Layout {
    var gap: CGFloat; var line: CGFloat
    /// Its last piece is the verse's number.
    var numbered = false
    private func rows(_ width: CGFloat, _ subviews: Subviews) -> [(items: [Int], width: CGFloat)] {
        let wide: [CGFloat] = subviews.map { $0.sizeThatFits(.unspecified).width }
        return verseLines(wide, gap: gap, room: width, numbered: numbered)
    }
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let list = rows(proposal.width ?? .infinity, subviews)
        return CGSize(width: proposal.width ?? list.map { $0.width }.max() ?? 0, height: CGFloat(list.count) * line)
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var y: CGFloat = bounds.minY + line / 2
        for row in rows(bounds.width, subviews) {
            var x: CGFloat = bounds.minX + (bounds.width - row.width) / 2
            for index in row.items {
                subviews[index].place(at: CGPoint(x: x, y: y), anchor: .leading, proposal: .unspecified)
                x += subviews[index].sizeThatFits(.unspecified).width + gap
            }
            y += line
        }
    }
}
/// What is offered: three in a row at most, all of one width, the last row in the middle.
private struct Tray: Layout {
    var gap: CGFloat = 12
    var tall: CGFloat = 92
    private func columns(_ count: Int) -> Int { count == 4 ? 2 : min(3, max(1, count)) }
    private func wide(_ width: CGFloat, _ count: Int) -> CGFloat { let n = CGFloat(columns(count)); return min(170, (width - gap * (n - 1)) / n) }
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width: CGFloat = proposal.width ?? 350, each: Int = columns(subviews.count), rows: Int = max(1, (subviews.count + each - 1) / each)
        return CGSize(width: width, height: CGFloat(rows) * tall + CGFloat(rows - 1) * gap)
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let each: Int = columns(subviews.count), size: CGFloat = wide(bounds.width, subviews.count)
        for index in subviews.indices {
            let row: Int = index / each, inRow: Int = min(each, subviews.count - row * each)
            let whole: CGFloat = CGFloat(inRow) * size + CGFloat(inRow - 1) * gap
            let x: CGFloat = bounds.minX + (bounds.width - whole) / 2 + CGFloat(index % each) * (size + gap)
            subviews[index].place(at: CGPoint(x: x, y: bounds.minY + CGFloat(row) * (tall + gap)), proposal: ProposedViewSize(width: size, height: tall))
        }
    }
}
/// Six points aside, three times, and back.
private struct Shake: GeometryEffect {
    var turns: CGFloat
    var animatableData: CGFloat { get { turns } set { turns = newValue } }
    func effectValue(size: CGSize) -> ProjectionTransform { ProjectionTransform(CGAffineTransform(translationX: 6 * sin(turns * .pi * 6), y: 0)) }
}

private struct RiddleBoard: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    @Namespace private var flight
    let game: Contest; let riddle: Riddle; let ayah: Ayah
    var body: some View {
        VStack(spacing: 18) {
            VerseBoard(game: game, riddle: riddle, ayah: ayah, flight: flight)
            // The verse does not move while its last words are on their way: the room of all of them is kept, and what is
            // still offered stands at its foot with its question right over it.
            ZStack(alignment: .bottom) {
                VStack(spacing: 18) { question; Color.clear.frame(height: most) }.hidden()
                VStack(spacing: 18) { question; choices }
            }
        }.dynamicTypeSize(...DynamicTypeSize.accessibility1)
    }
    private var question: some View { Said(ask, 16, 26, .medium).foregroundStyle(p.muted).multilineTextAlignment(.center) }
    /// The height of all that is offered at first.
    private var most: CGFloat { riddle.kind == .next ? 212 : riddle.offers.count > 3 ? 196 : 92 }
    @ViewBuilder private var choices: some View {
        switch riddle.kind {
        case .next: VStack(spacing: 10) { ForEach(riddle.offers) { one in VerseTile(game: game, riddle: riddle, offer: one) } }
        case .order: Tray { ForEach(game.left) { one in WordTile(game: game, riddle: riddle, offer: one, flight: flight).transition(.opacity) } }
        // The two that are left stay where they were, and as wide as they were.
        case .fill: Tray { ForEach(riddle.offers) { one in fillTile(one) } }
        }
    }
    @ViewBuilder private func fillTile(_ one: Riddle.Offer) -> some View {
        if game.placed.values.contains(one.id) { Color.clear } else { WordTile(game: game, riddle: riddle, offer: one, flight: flight).transition(.opacity) }
    }
    private var ask: String {
        switch riddle.kind {
        case .order:
            // With all of its words taken out there is nothing yet for the first to follow.
            if game.filled == 0 && riddle.out.first == 0 { return speak("المس أوّل كلمة", "المسي أوّل كلمة") }
            return speak("المس الكلمة التي تليها", "المسي الكلمة التي تليها")
        case .fill: return "أيّ كلمةٍ مكانها؟"
        case .next: return "أيّ آيةٍ بعدها؟"
        }
    }
}

/// The verse whole, in its own order, with its number at its end; the places still open are dashed, and all of one width.
private struct VerseBoard: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let game: Contest; let riddle: Riddle; let ayah: Ayah; let flight: Namespace.ID
    private static let sizes: [CGFloat] = [40, 36, 31, 27]
    private func place(_ size: CGFloat) -> CGSize { riddle.kind == .fill ? CGSize(width: size * 2.6, height: size * 1.4) : CGSize(width: size * 1.3, height: size * 1.35) }
    private func gap(_ size: CGFloat) -> CGFloat { size * 0.2 }
    private func line(_ size: CGFloat) -> CGFloat { size * 1.95 }
    /// The largest letters in which all of it is seen at once; a verse longer than that scrolls.
    private func fit(_ room: CGSize) -> CGFloat {
        let all: [Word] = ayah.words + (ayah.sign.map { [$0] } ?? [])
        for size in Self.sizes {
            let font: UIFont = UIFont(name: ayah.font, size: size) ?? UIFont.systemFont(ofSize: size)
            var wide: [CGFloat] = []
            for (at, word) in all.enumerated() {
                let glyph: CGFloat = (word.glyph as NSString).size(withAttributes: [NSAttributedString.Key.font: font]).width
                wide.append(riddle.out.contains(at) ? max(glyph, place(size).width) : glyph)
            }
            let rows: Int = verseLines(wide, gap: gap(size), room: room.width, numbered: ayah.sign != nil).count
            if CGFloat(rows) * line(size) <= room.height { return size }
        }
        return Self.sizes[Self.sizes.count - 1]
    }
    var body: some View {
        GeometryReader { geo in
            let size: CGFloat = fit(geo.size)
            ScrollViewReader { reader in
                ScrollView(.vertical, showsIndicators: false) {
                    CentredLines(gap: gap(size), line: line(size), numbered: ayah.sign != nil) {
                        ForEach(Array(ayah.words.enumerated()), id: \.offset) { at, word in piece(at, word, size) }
                        if let sign = ayah.sign { VerseSign(sign: sign, font: ayah.font, size: size) }
                    }
                    .environment(\.layoutDirection, .rightToLeft).frame(maxWidth: .infinity, minHeight: geo.size.height)
                }
                .scrollBounceBehavior(.basedOnSize).scrollClipDisabled()
                .onChange(of: game.filled, initial: true) { _, _ in withAnimation(still ? nil : .easeOut(duration: 0.25)) { reader.scrollTo("open", anchor: .center) } }
            }
        }
        .accessibilityElement(children: .ignore).accessibilityLabel(said).accessibilityIdentifier("verse")
    }
    @ViewBuilder private func piece(_ at: Int, _ word: Word, _ size: CGFloat) -> some View {
        if let turn = riddle.out.firstIndex(of: at) {
            if let offer = game.placed[turn] {
                letters(word, size).matchedGeometryEffect(id: offer, in: flight)
                    .padding(.horizontal, game.shown ? 8 : 0).overlay { if game.shown { RoundedRectangle(cornerRadius: 15, style: .continuous).stroke(Brand.green, lineWidth: 2).padding(.vertical, -4) } }
            } else { slot(turn == game.filled, size) }
        } else { letters(word, size) }
    }
    private func letters(_ word: Word, _ size: CGFloat) -> some View { Text(word.glyph).font(.custom(ayah.font, fixedSize: size)).foregroundStyle(p.head).fixedSize() }
    @ViewBuilder private func slot(_ now: Bool, _ size: CGFloat) -> some View {
        let shape = RoundedRectangle(cornerRadius: size * 0.42, style: .continuous)
        if now { shape.fill(p.greenSoft).overlay { shape.strokeBorder(Brand.green, style: StrokeStyle(lineWidth: 2, dash: [5, 4])) }.frame(width: place(size).width, height: place(size).height).id("open") }
        else { shape.strokeBorder(Brand.blue300, style: StrokeStyle(lineWidth: 2, dash: [5, 4])).frame(width: place(size).width, height: place(size).height) }
    }
    private var said: String {
        var out: [String] = []
        for (at, word) in ayah.words.enumerated() {
            if let turn = riddle.out.firstIndex(of: at), game.placed[turn] == nil { if turn == game.filled { out.append("، المكان المفتوح، ") } } else { out.append(word.text ?? "") }
        }
        return out.joined(separator: " ")
    }
}
/// The sign that closes a verse: the page's own, or its number in a ring where the page's letters are not here.
struct VerseSign: View {
    @Environment(\.palette) private var p
    let sign: Word; let font: String; let size: CGFloat
    var body: some View {
        if font == MushafStore.plainFace { Text(sign.glyph).font(.custom("IBMPlexSansArabic-SemiBold", fixedSize: size * 0.42)).foregroundStyle(p.head).frame(minWidth: size * 0.9, minHeight: size * 0.9).overlay { Circle().stroke(p.head, lineWidth: 1.2) } }
        else { Text(sign.glyph).font(.custom(font, fixedSize: size)).foregroundStyle(p.head).fixedSize() }
    }
}
private struct Lifted: ViewModifier {
    @Environment(\.palette) private var p
    let round: CGFloat; let ringed: Bool
    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: round, style: .continuous)
        content.background { shape.fill(p.lifted).shadow(color: Brand.navy.opacity(p.dark ? 0 : 0.1), radius: 9, y: 6).shadow(color: Brand.navy.opacity(p.dark ? 0 : 0.06), radius: 1, y: 1) }
            .overlay { shape.stroke(ringed ? Brand.green : p.dark ? p.thread : .clear, lineWidth: ringed ? 2 : 1) }.contentShape(shape)
    }
}
private struct WordTile: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let game: Contest; let riddle: Riddle; let offer: Riddle.Offer; let flight: Namespace.ID
    var body: some View {
        let verse: Ayah = game.verses[offer.verse]
        // After two touches in vain the right one is pointed out, quietly.
        let hinted: Bool = riddle.kind == .order && game.misses >= 2 && game.isRight(offer)
        Button { game.touch(offer, still: still) } label: {
            Text(verse.words[offer.word].glyph).font(.custom(verse.font, fixedSize: 36)).lineLimit(1).minimumScaleFactor(0.4).foregroundStyle(p.head)
                .matchedGeometryEffect(id: offer.id, in: flight)
                .padding(.horizontal, 6).frame(maxWidth: .infinity, maxHeight: .infinity).modifier(Lifted(round: 26, ringed: hinted))
        }
        .buttonStyle(Press()).modifier(Shake(turns: CGFloat(game.shakes[offer.id] ?? 0)))
        .accessibilityLabel(game.offerSaid(offer)).accessibilityIdentifier("offer-\(offer.id)").accessibilityValue(hinted ? "هي هذه" : "")
    }
}
/// A verse that may be the next: its first four words and «…», or the whole of a short one with its number.
private struct VerseTile: View {
    @Environment(\.palette) private var p
    @Environment(\.accessibilityReduceMotion) private var still
    let game: Contest; let riddle: Riddle; let offer: Riddle.Offer
    var body: some View {
        let ringed: Bool = game.solved && offer.id == riddle.answer
        Button { game.touch(offer, still: still) } label: {
            ViewThatFits(in: .horizontal) { row(28); row(24); row(20); row(16) }
                .frame(maxWidth: .infinity, minHeight: 64, maxHeight: 64).modifier(Lifted(round: 22, ringed: ringed))
        }
        .buttonStyle(Press()).modifier(Shake(turns: CGFloat(game.shakes[offer.id] ?? 0)))
        .accessibilityLabel(game.offerSaid(offer)).accessibilityIdentifier("offer-\(offer.id)")
    }
    private func row(_ size: CGFloat) -> some View {
        let verse: Ayah = game.verses[offer.verse], whole: Bool = verse.words.count <= 5
        let words: [Word] = whole ? verse.words : Array(verse.words.prefix(4))
        return HStack(spacing: size * 0.2) {
            ForEach(words) { word in Text(word.glyph).font(.custom(verse.font, fixedSize: size)).foregroundStyle(p.head).fixedSize() }
            if !whole { Text("…").font(.plex(18, .semibold)).foregroundStyle(p.muted) } else if let sign = verse.sign { VerseSign(sign: sign, font: verse.font, size: size) }
        }.environment(\.layoutDirection, .rightToLeft).padding(.horizontal, 14)
    }
}

/* ——— The end: calm, and what was hard once more if he wishes ——— */
private struct ChallengeEnd: View {
    @Environment(\.palette) private var p
    let game: Contest; let girl: Bool; let passage: String; let close: () -> Void; let other: () -> Void
    private var go: Go {
        switch game.hardCount {
        case 0: return Go(label: "تحدٍّ آخر", icon: "shuffle", short: "تحدٍّ آخر", run: { Task { await game.ask() } })
        case 2: return Go(label: girl ? "أعيديهما مرّةً" : "أعدهما مرّةً", icon: "repeat", short: girl ? "أعيديهما" : "أعدهما", run: { game.again() })
        default: return Go(label: girl ? "أعيديها مرّةً" : "أعدها مرّةً", icon: "repeat", short: girl ? "أعيديها" : "أعدها", run: { game.again() })
        }
    }
    private var many: String {
        let names: [String] = ["", "سؤالاً واحداً", "سؤالين", "ثلاثة", "أربعة", "خمسة"]
        return names.indices.contains(game.riddles.count) ? names[game.riddles.count] : ar(game.riddles.count)
    }
    private var need: String {
        let list: [Ayah] = game.hardVerses
        switch list.count { case 1: return "آيةٌ تحتاج مرّةً أخرى"; case 2: return "آيتان تحتاجان مرّةً أخرى"; default: return ar(list.count) + " آياتٍ تحتاج مرّةً أخرى" }
    }
    var body: some View {
        SkyPage(id: "challenge-end", title: "تحدّي الوِرد", go: go, rooted: false, refresh: nil) { room in sky(room) } sheet: { _ in
            VStack(spacing: 0) {
                QuietLine(label: speak("انتهيت", "انتهيتِ"), act: close).padding(.top, 34).accessibilityIdentifier("challenge-done")
                if !game.hardVerses.isEmpty {
                    Said(need, 18, 28, .bold).foregroundStyle(p.head).multilineTextAlignment(.center).accessibilityAddTraits(.isHeader).padding(.top, 16)
                    ForEach(game.hardVerses) { one in HardVerse(ayah: one).padding(.top, 12) }
                }
                QuietLine(label: "مقطعٌ آخر", act: other).padding(.top, 14)
            }.frame(maxWidth: 560).padding(.horizontal, 24)
        }
    }
    private func sky(_ room: SkyRoom) -> some View {
        let wide: CGFloat = room.small ? 120 : 160, rug: CGFloat = wide * 1.4, middle: CGFloat = room.box / 2
        return VStack(spacing: 0) {
            HStack {
                SkyButton(icon: "xmark", label: "إغلاق", id: "challenge-close", act: close)
                Spacer(minLength: 0)
                FiveSteps(at: game.riddles.count, of: max(1, game.riddles.count))
                Spacer(minLength: 0)
                Color.clear.frame(width: 44, height: 44)
            }.padding(.horizontal, 18).padding(.top, room.top + 7)
            VStack(spacing: 0) {
                Said((girl ? "أتممتِ " : "أتممتَ ") + many, 34, 48, .bold).foregroundStyle(.white).accessibilityAddTraits(.isHeader)
                Said("من " + passage, 16, 26, .medium).foregroundStyle(Brand.blue100)
            }.multilineTextAlignment(.center).padding(.top, room.small ? 8 : 30).padding(.horizontal, 24).comes(.words)
            Color.clear.frame(height: wide * 234 / 169.2 + 12)
        }
        .padding(.bottom, 69).dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .frame(maxWidth: room.box, minHeight: room.height * 0.59, alignment: .top)
        .background {
            Rings().modifier(FromFoot(left: middle - Rings.width / 2, foot: 70 - Rings.height / 2)).comes(.light)
            Glow(radius: 190, strength: 0.62).modifier(FromFoot(left: middle - 190, foot: 150 - 190)).comes(.light)
            ZStack {
                GreenRug(width: rug).modifier(FromFoot(left: middle - rug / 2, foot: 92 - rug * 71 / 320))
                Art(girl ? "student-girl" : "student-boy").frame(width: wide).modifier(FromFoot(left: middle - wide / 2, foot: 69))
            }.comes(.scene)
        }
    }
}
private struct HardVerse: View {
    @Environment(\.palette) private var p
    let ayah: Ayah
    var body: some View {
        VStack(spacing: 0) {
            Said(ayah.place, 14, 22, .medium).foregroundStyle(p.muted)
            CentredLines(gap: 5.5, line: 52, numbered: ayah.sign != nil) {
                ForEach(ayah.words) { word in Text(word.glyph).font(.custom(ayah.font, fixedSize: 28)).foregroundStyle(p.head).fixedSize() }
                if let sign = ayah.sign { VerseSign(sign: sign, font: ayah.font, size: 28) }
            }.environment(\.layoutDirection, .rightToLeft)
        }.accessibilityElement(children: .ignore).accessibilityLabel(ayah.place + ". " + ayah.said)
    }
}
