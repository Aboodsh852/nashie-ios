package org.alerteqaa.nashie

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.abs
import kotlin.random.Random

/*
 * «تحدّي الوِرد» as it is thought of before it is drawn: the ayahs of a passage as their pages print them, and the three
 * kinds of question made from them. No wrong answer may ever mislead: whatever could also be right, whatever the mushaf
 * itself says somewhere in that place, and whatever resembles the right one is never offered.
 */

/** A word as its page prints it, as it is read, and the ways it is written without its marks. */
class Token(val glyph: String, val text: String, val forms: List<String>) { val plain: String get() = forms.firstOrNull() ?: "" }
/** An ayah, whole: its words in their order, and the sign that ends it. No ayah is parted between two pages. */
class Verse(val code: Int, val page: Int, val words: List<Token>, val end: String) {
    val plain: List<String> = words.map { it.plain }
    val place: String get() = "${SURAHS[code / 1000 - 1]} ${(code % 1000).ar()}"
}
/** ORDER: its words put in their order. FILL: one word missing. NEXT: the ayah that follows it. */
enum class Kind { ORDER, FILL, NEXT }
sealed class Quest(val kind: Kind, val verse: Verse)
/** The words from [first] on are taken out, and [tiles] are their places in the ayah, out of order. */
class OrderQuest(verse: Verse, val first: Int, val tiles: List<Int>) : Quest(Kind.ORDER, verse)
/** A word to choose, in the letters of the page it stands on. */
class Choice(val token: Token, val page: Int)
class FillQuest(verse: Verse, val gap: Int, val choices: List<Choice>, val right: Int) : Quest(Kind.FILL, verse)
class NextQuest(verse: Verse, val choices: List<Verse>, val right: Int) : Quest(Kind.NEXT, verse)

/** The ayahs that resemble each other (assets/twins.json, the maqraa's table), asked both ways: each is written under the other or not at all. */
class Twins(private val table: JsonObject) {
    private fun key(code: Int) = "${code / 1000}:${code % 1000}"
    fun alike(a: Int, b: Int): Boolean = key(b) in table.strings(key(a)) || key(a) in table.strings(key(b))
    companion object {
        private var kept: Twins? = null
        @Synchronized fun of(context: Context): Twins = kept ?: Twins(JsonParser.parseString(context.assets.open("twins.json").bufferedReader().use { it.readText() }).asJsonObject).also { kept = it }
    }
}

class Games(private val verses: List<Verse>, private val book: List<List<String>>, private val twins: Twins, private val random: Random) {
    companion object {
        val FIVE = listOf(Kind.ORDER, Kind.FILL, Kind.NEXT, Kind.FILL, Kind.ORDER)
        /** The line of an ayah in words.txt, which holds them all in their order. */
        fun lineOf(code: Int): Int = (0 until code / 1000 - 1).sumOf { AYAH_COUNTS[it] } + code % 1000 - 1
        /** How the words of an ayah are written without marks; the four ayahs whose words the page joins are folded from the page itself. */
        fun formsOf(book: List<List<String>>, code: Int, texts: List<String>): List<List<String>> {
            val line = book.getOrNull(lineOf(code))
            return if (line != null && line.size == texts.size) line.map { it.split('|') } else texts.map { listOf(Finder.fold(it)) }
        }
        /** Every word the mushaf holds, in any ayah, where word [gap] stands: between the same neighbours, in a run of three. */
        fun fitting(book: List<List<String>>, words: List<List<String>>, gap: Int): Set<String> {
            val out = HashSet<String>()
            fun same(word: String, forms: List<String>): Boolean = word in forms || '|' in word && word.split('|').any { it in forms }
            val runs = (0..2).filter { gap - it >= 0 && gap - it + 2 <= words.lastIndex }
            for (line in book) for (run in runs) for (at in 0..line.size - 3) {
                if ((0..2).all { i -> i == run || same(line[at + i], words[gap - run + i]) }) out += line[at + run].split('|')
            }
            return out
        }
        /** «السكينة», «والسكينة» and «سكينة» are one word to the ear. */
        private fun bare(word: String): String { val w = if (word.length > 3 && (word[0] == 'و' || word[0] == 'ف')) word.substring(1) else word; return if (w.length > 4 && w.startsWith("ال")) w.substring(2) else w }
        fun resembles(a: Token, b: Token): Boolean = a.forms.any { x -> b.forms.any { y -> x == y || bare(x) == bare(y) } }
        /** The words of a line of the page, broken as they run out of room: the line each of them falls on. */
        fun linesOf(widths: List<Float>, gap: Float, room: Float): List<Int> { var line = 0; var used = 0f; return widths.map { w -> if (used > 0f && used + gap + w > room) { line++; used = w } else used += (if (used > 0f) gap else 0f) + w; line } }
    }
    /** One is never offered against the other: they resemble each other, begin alike, or share most of their words. */
    fun mistaken(a: Verse, b: Verse): Boolean {
        if (twins.alike(a.code, b.code) || a.plain.take(3) == b.plain.take(3)) return true
        val (short, long) = if (a.plain.size <= b.plain.size) a.plain to b.plain.toSet() else b.plain to a.plain.toSet()
        return short.isEmpty() || short.count { it in long } >= short.size * 0.6
    }

    /** Up to eight words, as many as two rows of three can hold are taken out; of a longer ayah only its last five. */
    fun order(verse: Verse): OrderQuest? {
        val n = verse.words.size; if (n < 3) return null
        val first = n - if (n <= 8) minOf(n, 6) else 5; val places = (first until n).toList()
        if (places.map { verse.plain[it] }.toSet().size < 3) return null
        val mixed = places.shuffled(random)
        return OrderQuest(verse, first, if (mixed.map { verse.plain[it] } == places.map { verse.plain[it] }) places.drop(1) + places[0] else mixed)
    }
    /** One word out, never the first nor a particle; the others come from the passage itself. */
    fun fill(verse: Verse): FillQuest? {
        if (verse.words.size < 3) return null
        val others = verses.filter { it.code != verse.code && !twins.alike(it.code, verse.code) }
        for (gap in (1..verse.words.lastIndex).filter { verse.plain[it].length > 2 }.shuffled(random).take(4)) {
            val right = verse.words[gap]; val fits = fitting(book, verse.words.map { it.forms }, gap)
            fun fair(from: List<Verse>) = from.flatMap { v -> v.words.map { Choice(it, v.page) } }.filter { c -> c.token.plain.length > 2 && !resembles(c.token, right) && c.token.forms.none { it in fits } }
            // Of an ayah alone on its page the others are its own words.
            val pool = fair(others).let { own -> if (own.distinctBy { it.token.plain }.size < 2) own + fair(listOf(verse)) else own }
                // The nearest in length, so that length alone does not tell.
                .shuffled(random).distinctBy { it.token.plain }.sortedBy { abs(it.token.plain.length - right.plain.length) }.take(8).shuffled(random)
            val wrong = ArrayList<Choice>()
            for (c in pool) if (wrong.size < 2 && wrong.none { resembles(it.token, c.token) }) wrong += c
            if (wrong.size < 2) continue
            val choices = (wrong + Choice(right, verse.page)).shuffled(random)
            return FillQuest(verse, gap, choices, choices.indexOfFirst { it.token === right })
        }
        return null
    }
    /** What follows it in its own surah. An ayah said again and again in the passage has no one ayah after it, and is not asked about. */
    fun next(verse: Verse): NextQuest? {
        val right = verses.firstOrNull { it.code == verse.code + 1 } ?: return null
        if (verse.words.size < 2 || right.words.size < 2 || verses.any { it.code != verse.code && it.plain == verse.plain }) return null
        val wrong = ArrayList<Verse>()
        for (v in verses.shuffled(random)) if (wrong.size < 2 && v.words.size > 1 && v.code != verse.code && v.code != right.code && !mistaken(v, right) && !twins.alike(v.code, verse.code) && wrong.none { mistaken(it, v) }) wrong += v
        if (wrong.size < 2) return null
        val choices = (wrong + right).shuffled(random)
        return NextQuest(verse, choices, choices.indexOf(right))
    }
    private fun make(kind: Kind, verse: Verse): Quest? = when (kind) { Kind.ORDER -> order(verse); Kind.FILL -> fill(verse); Kind.NEXT -> next(verse) }
    /** Five questions, each on an ayah of its own as long as there are enough; a kind that cannot be made gives its place to another. */
    fun five(): List<Quest> {
        val out = ArrayList<Quest>(); val left = verses.shuffled(random).toMutableList()
        for (kind in FIVE) {
            val quest = (listOf(kind) + Kind.values().filter { it != kind }).firstNotNullOfOrNull { k ->
                // A short ayah is put in order whole, and a long one leaves little room to look for a word in it.
                fun suited(v: Verse) = if (k == Kind.ORDER) v.words.size !in 3..8 else v.words.size > 30
                left.sortedBy(::suited).firstNotNullOfOrNull { make(k, it) } ?: verses.shuffled(random).sortedBy(::suited).filter { v -> out.none { it.kind == k && it.verse.code == v.code } }.firstNotNullOfOrNull { make(k, it) }
            } ?: break
            out += quest; left.removeAll { it.code == quest.verse.code }
        }
        return out
    }
    /** The hard ones once more, asked anew on the same ayahs. */
    fun again(hard: List<Quest>): List<Quest> = hard.map { make(it.kind, it.verse) ?: it }
}

/* ——— The ayahs themselves ——— */
/** The ayahs of a page, each with its words and its closing sign. */
internal fun versesOn(page: Page, book: List<List<String>>): List<Verse> =
    page.lines.filterIsInstance<Line.Words>().flatMap { it.words }.filter { it.key != null }.groupBy { codeOf(it.key!!) }.map { (code, all) ->
        val words = all.filter { w -> w.key!!.count { it == ':' } == 2 && w.text != null }; val forms = Games.formsOf(book, code, words.map { it.text!! })
        Verse(code, page.number, words.mapIndexed { i, w -> Token(w.glyph, w.text!!, forms[i]) }, all.firstOrNull { w -> w.key!!.count { it == ':' } == 1 }?.glyph ?: "")
    }.filter { it.words.isNotEmpty() }
/** What a challenge is played with: its ayahs, and the pages they stand on with their letters. */
class Loaded(val verses: List<Verse>, val pages: Map<Int, Page>)
/** More pages than these are too many to bring at once: three of them are taken from a long passage, others each time. */
private const val MOST_PAGES = 3
internal suspend fun loadPassage(context: Context, passage: IntRange, book: List<List<String>>, random: Random): Loaded {
    val first = pageOf(passage.first); val last = pageOf(passage.last)
    val start = if (last - first < MOST_PAGES) first else first + random.nextInt(last - first - MOST_PAGES + 2)
    suspend fun bring(numbers: List<Int>): List<Page> = numbers.mapNotNull { number -> try { MushafStore.words(context, number) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
    // With no network the pages of the passage that the phone holds are enough.
    val pages = bring((start..minOf(last, start + MOST_PAGES - 1)).toList()).ifEmpty { bring((first..last).filter { MushafStore.onPhone(context, it) }.shuffled(random).take(MOST_PAGES).sorted()) }
    if (pages.isEmpty()) throw IOException("no page of the passage")
    val here = withContext(Dispatchers.Default) { pages.flatMap { versesOn(it, book) } }
    return Loaded(widened(here, passage), pages.associateBy { it.number })
}
/** Fewer than three ayahs are no game: their neighbours on the same page come with them. */
internal fun widened(here: List<Verse>, passage: IntRange): List<Verse> {
    val inside = here.filter { it.code in passage }
    if (inside.size >= 3) return inside
    return here.sortedBy { v -> if (v.code < passage.first) passage.first - v.code else if (v.code > passage.last) v.code - passage.last else 0 }.take(5).sortedBy { it.code }
}
