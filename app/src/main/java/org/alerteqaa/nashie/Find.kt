package org.alerteqaa.nashie

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/* ——— «ابحث في القرآن»: a word of an ayah found on the phone itself, with no network (assets/words.txt) ——— */

/** [code]: the ayah. [from]..[to]: its words that were asked for, counted from one as the page prints them. [exact]: written the very same way; [near]: only like it. */
class Found(val code: Int, val from: Int, val to: Int, val exact: Boolean, val near: Boolean)
/** A place written instead of a word; [verse] is its ayah, or zero when it is a page, a juz or a whole surah. */
class Spot(val label: String, val page: Int, val verse: Int)

object Finder {
    /** What was last asked, so that going back from a page finds it as it was left. */
    var asked = ""
    private var book: List<List<String>>? = null
    /** The ayahs in the order of the file's lines. */
    private val verses: List<Int> by lazy { codesOf(1001, 114006) }
    fun read(lines: List<String>): List<List<String>> = lines.filter { it.isNotBlank() }.map { it.trim().split(' ') }
    @Synchronized fun book(context: Context): List<List<String>> = book ?: context.assets.open("words.txt").bufferedReader().use { read(it.readLines()) }.also { book = it }

    /** What is typed, folded as the words of the file were: no marks, one alif, one ya, one ha. */
    fun fold(text: String): String {
        val out = StringBuilder()
        for (x in text) when (x) {
            'ٱ', 'أ', 'إ', 'آ', 'ا' -> out.append('ا')
            'ى', 'ئ' -> out.append('ي')
            'ؤ' -> out.append('و')
            'ة' -> out.append('ه')
            'ء', 'ـ' -> Unit
            in 'ب'..'ي' -> out.append(x)
            in '\u064B'..'\u065F', '\u0670', in '\u06D6'..'\u06ED' -> Unit
            else -> if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
        }
        return out.toString().trim()
    }
    /** A word without its long vowels, which are the letters most often written differently. */
    private fun bone(word: String) = word.filter { it !in "اوي" }
    private val LONE = Regex("(^| )(يا|ها) (?=\\S)")
    private val HAMZA = Regex("(?<=[\\u0621-\\u065F])[أئؤ]")
    /** As the mushaf prints it: «يا» and «ها» joined to what follows, one lam in «الّيل» and «الّذان». */
    private fun printed(text: String) = LONE.replace(fold(text), "$1$2").replace("الليل", "اليل").replace("اللذ", "الذ").replace("اللاتي", "الاتي").replace("اللايي", "الاي").replace("داوود", "داود")
    /** Four words that the page prints as one stand as two in the file: what follows them is counted one less. */
    private val JOINED = mapOf(2181 to 3, 8006 to 4, 13037 to 8, 37130 to 3)

    fun search(book: List<List<String>>, text: String, most: Int = 300): List<Found> {
        val asked = printed(text).split(' ').filter { it.isNotEmpty() }
        if (asked.isEmpty() || asked.sumOf { it.length } < 2) return emptyList()
        val n = asked.size; val bones = asked.map(::bone)
        // «شيئا» is printed without the seat of its hamza: each word is also looked for that way.
        val seatless = printed(HAMZA.replace(text, "")).split(' ').filter { it.isNotEmpty() }.takeIf { it.size == n } ?: asked
        val ways = List(n) { i -> listOfNotNull(asked[i], seatless[i].takeIf { it != asked[i] && it.length > 3 }) }
        val out = ArrayList<Found>(); val like = ArrayList<Found>()
        // 2: the word itself; 1: the word begun or ended, at either end of what was typed; 0: its letters without the long vowels; -1: another word.
        fun one(word: String, i: Int): Int {
            val forms = if ('|' in word) word.split('|') else listOf(word)
            if (asked[i] in forms || seatless[i] in forms) return 2
            val first = i == 0; val last = i == n - 1
            if (forms.any { form -> ways[i].any { way -> if (first && last) way.length > 2 && way in form else if (first) way.length > 1 && form.endsWith(way) else last && form.startsWith(way) } }) return 1
            return if (bones[i].length > 2 && forms.any { bone(it) == bones[i] }) 0 else -1
        }
        for (v in book.indices) {
            val words = book[v]
            for (at in 0..words.size - n) {
                var score = 2
                for (i in 0 until n) { score = minOf(score, one(words[at + i], i)); if (score < 0) break }
                if (score < 0) continue
                val code = verses[v]; val joined = JOINED[code] ?: Int.MAX_VALUE
                val from = at + 1; val to = at + n
                (if (score > 0) out else like).add(Found(code, if (from > joined) from - 1 else from, if (to > joined) to - 1 else to, score == 2, score == 0))
            }
            if (out.size >= most * 4) break
        }
        return (if (out.isNotEmpty()) out.sortedBy { !it.exact } else like).take(most)
    }

    /** «الكهف», «سورة ق», «البقرة ٢٥٥», «البقرة آية ٢٥٥», «٢:٢٥٥», «صفحة ٣٠٠», «جزء ٥». A number too long to be one is passed over. */
    fun place(text: String): List<Spot> {
        val latin = latinDigits(text)
        val numbers = Regex("\\d+").findAll(latin).mapNotNull { it.value.toIntOrNull() }.toList()
        val words = fold(latin.filter { !it.isDigit() }).removePrefix("سوره ").replace(Regex(" (ال)?ايه$"), "").trim()
        val out = ArrayList<Spot>()
        fun page(n: Int) { if (n in 1..604) out += Spot("صفحة ${n.ar()}", n, 0) }
        fun juz(n: Int) { if (n in 1..30) out += Spot("الجزء ${n.ar()}", JUZ_PAGES[n - 1], 0) }
        fun ayah(surah: Int, n: Int) { if (surah in 1..114 && n in 1..AYAH_COUNTS[surah - 1]) out += Spot("${SURAHS[surah - 1]}، الآية ${n.ar()}", pageOf(surah * 1000 + n), surah * 1000 + n) }
        when {
            words.isEmpty() -> if (numbers.size == 2) ayah(numbers[0], numbers[1]) else numbers.singleOrNull()?.let { page(it); juz(it) }
            words == "صفحه" -> numbers.firstOrNull()?.let { page(it) }
            words == "جز" || words == "الجز" -> numbers.firstOrNull()?.let { juz(it) }
            else -> SURAHS.forEachIndexed { i, name ->
                val plain = fold(name)
                if (plain == words || words.length > 1 && plain == "ال$words" || numbers.isEmpty() && words.length > 2 && plain.startsWith(words)) { if (numbers.isEmpty()) out += Spot("سورة $name", SURAH_PAGES[i], 0) else ayah(i + 1, numbers[0]) }
            }
        }
        return out.take(4)
    }

    /** «بحثت عنه من قبل»: the last eight, kept on the phone. */
    fun before(context: Context): List<String> = (Mine.prefs(context).getString("asked", "") ?: "").split('\n').filter { it.isNotBlank() }
    fun remember(context: Context, text: String) { val x = text.trim().replace('\n', ' '); if (x.isNotEmpty()) Mine.prefs(context).edit().putString("asked", (listOf(x) + before(context).filter { it != x }).take(8).joinToString("\n")).apply() }
}

/** The search, as a screen of its own over whatever is open. */
fun Nav.find() { Finder.asked = ""; push(Route("find", kind = "find")) }
/** A place of the mushaf: in his own mushaf for whoever has one, on a page alone for the others. */
fun Nav.toPage(shell: JsonObject?, page: Int, verse: Int) {
    if (shell?.a("tabs")?.any { it.s("id") == "mushaf" } == true) { Reading.open(page, verse); home("mushaf") }
    else push(Route("page", if (verse != 0) "${SURAHS[verse / 1000 - 1]} ${(verse % 1000).ar()}" else "المصحف", native = JsonObject().apply { addProperty("page", page); addProperty("verse", verse) }, kind = "page"))
}

@Composable internal fun FindScreen() {
    val p = LocalPalette.current; val nav = LocalNav.current; val shell = LocalShell.current; val context = LocalContext.current; val focus = LocalFocusManager.current
    val girl = shell?.b("girl") == true
    var text by remember { mutableStateOf(Finder.asked) }
    var shown by remember(text) { mutableIntStateOf(12) }
    val before = remember { Finder.before(context) }
    val places = remember(text) { Finder.place(text) }
    // Null until the first answer; while more is typed, the last answer stays on the screen.
    val found by produceState<List<Found>?>(null, text) {
        Finder.asked = text
        if (text.isBlank()) { value = null; return@produceState }
        delay(220)
        value = withContext(Dispatchers.Default) { runCatching { Finder.search(Finder.book(context), text) }.getOrDefault(emptyList()) }
    }
    val open: (Int, Int) -> Unit = { page, verse -> focus.clearFocus(); Finder.remember(context, text); nav.toPage(shell, page, verse) }
    Column(Modifier.fillMaxSize().brandPage(p).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(if (girl) "ابحثي في القرآن" else "ابحث في القرآن") { nav.pop() }
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            Field(text, { text = it }, "كلمةٌ من آية، أو سورةٌ ورقم", ime = ImeAction.Done, onDone = { focus.clearFocus() }, trailing = {
                if (text.isEmpty()) Icon(Icons.Outlined.Search, null, tint = p.accent) else IconButton({ text = "" }) { Icon(Icons.Outlined.Close, "مسح ما كُتب", tint = p.muted) }
            }, modifier = Modifier.padding(horizontal = 18.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val list = found
                if (text.isBlank()) {
                    if (before.isNotEmpty()) item { Suggestions(if (girl) "بحثتِ عنه من قبل" else "بحثت عنه من قبل", before.map { it to null }) { text = it } }
                    item { Suggestions(if (girl) "جرّبي مثلاً" else "جرّب مثلاً", EXAMPLES) { text = it } }
                    return@LazyColumn
                }
                if (places.isNotEmpty()) item { WhiteCard(padding = 0.dp) { places.forEach { spot -> SpotLine(spot) { open(spot.page, spot.verse) } } } }
                if (list == null) { item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = p.accent, strokeWidth = 2.dp) } }; return@LazyColumn }
                // One letter alone has not been looked for yet: it is not said that it was not found.
                if (list.isEmpty()) { if (places.isEmpty() && text.trim().length > 1 && Finder.fold(text).length != 1) item { NotFound(girl) }; return@LazyColumn }
                val verses = list.groupBy { it.code }.toList()
                item { Text(if (!list[0].near) ayahsSaid(verses.size, list.size >= 300) else "أقرب ما وجدنا", Modifier.padding(start = 6.dp, top = 4.dp), color = p.greenInk, style = MaterialTheme.typography.titleSmall) }
                items(verses.take(shown), key = { it.first }) { (code, places) -> FoundCard(code, places) { open(pageOf(code), code) } }
                if (verses.size > shown) item { BrandButton("المزيد", Modifier.fillMaxWidth(), style = "soft") { shown += 20 } }
            }
        }
    }
}
private val EXAMPLES = listOf("فبأي آلاء ربكما" to "كلماتٌ من آية، بلا تشكيل", "الكهف ١٠" to "سورةٌ ورقم آية", "صفحة ٣٠٠" to "صفحةٌ أو جزءٌ برقمه")
/** «في آيةٍ واحدة», «في آيتين», «في ٣ آيات», «في ١٢ آيةً». */
fun ayahsSaid(n: Int, more: Boolean): String = "في " + counted(n, "آيةٍ واحدة", "آيتين", "آيات", "آيةً") + if (more) " أو أكثر" else ""

@Composable private fun Suggestions(title: String, lines: List<Pair<String, String?>>, pick: (String) -> Unit) {
    val p = LocalPalette.current
    WhiteCard(padding = 0.dp) {
        Text(title, Modifier.padding(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 4.dp), color = p.greenInk, style = MaterialTheme.typography.titleSmall)
        lines.forEach { (text, sub) ->
            Row(Modifier.fillMaxWidth().pressable { pick(text) }.heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(text, color = p.head, style = MaterialTheme.typography.titleMedium); if (sub != null) Text(sub, color = p.muted, style = MaterialTheme.typography.bodySmall) }
                Icon(Icons.Outlined.Search, null, tint = p.accent, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}
@Composable private fun SpotLine(spot: Spot, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().pressable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile("mushaf", "green", 42.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(spot.label, color = p.head, style = MaterialTheme.typography.titleMedium); Text("صفحة ${spot.page.ar()}", color = p.muted, style = MaterialTheme.typography.bodySmall) }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.muted, modifier = Modifier.size(22.dp))
    }
}
@Composable private fun NotFound(girl: Boolean) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ArtCard("mushaf-stand", Modifier.size(170.dp, 126.dp))
        Text(if (girl) "لم نجدها. جرّبي كلمةً واحدة من الآية." else "لم نجدها. جرّب كلمةً واحدة من الآية.", Modifier.padding(top = 16.dp), color = p.head, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

/** An ayah that holds what was asked for: its place, and its words in the mushaf's own letters with a line under the ones found. */
@Composable private fun FoundCard(code: Int, places: List<Found>, onClick: () -> Unit) {
    val p = LocalPalette.current; val context = LocalContext.current
    val number = pageOf(code)
    var page by remember(code) { mutableStateOf(MushafStore.cached(number)) }
    var missing by remember(code) { mutableStateOf(false) }
    // With no network it is asked for again by itself while the card is seen, as the card says.
    LaunchedEffect(code) { while (page == null) { page = runCatching { MushafStore.load(context, number) }.getOrNull(); missing = page == null; if (missing) delay(6000) } }
    WhiteCard(Modifier.pressable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${SURAHS[code / 1000 - 1]} ${(code % 1000).ar()} · صفحة ${number.ar()}", Modifier.weight(1f), color = p.accent, style = MaterialTheme.typography.titleSmall)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.muted, modifier = Modifier.size(20.dp))
        }
        val here = page
        if (here != null) {
            val words = remember(here, code) { wordsOf(here).filter { codeOf(it.key!!) == code } }
            // A long ayah is shown from a little before the words found.
            val from = if (words.size <= 26) 0 else (places.minOf { it.from } - 9).coerceIn(0, words.size - 10)
            Spacer(Modifier.height(8.dp))
            Glyphs(words.drop(from).take(26), here.font, 24f) { word -> val at = word.key!!.substringAfterLast(':').toIntOrNull() ?: 0; places.any { at in it.from..it.to } }
        } else if (missing) Text("تظهر كلماتها حين تعود الشبكة.", Modifier.padding(top = 6.dp), color = p.muted, style = MaterialTheme.typography.bodySmall)
        else Spacer(Modifier.height(52.dp))
    }
}

/** Words of the mushaf in their page's own letters, over as many lines as they need. [under]: a line is drawn beneath these words, never on them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Glyphs(words: List<Word>, font: FontFamily, size: Float, modifier: Modifier = Modifier, under: (Word) -> Boolean = { false }) {
    val p = LocalPalette.current
    val said = words.mapNotNull { it.text }.joinToString(" ")
    FlowRow(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        words.forEach { word ->
            Text(word.glyph, if (under(word)) Modifier.drawBehind { drawLine(Brand.greenStrong, Offset(this.size.width * 0.06f, this.size.height + 1.dp.toPx()), Offset(this.size.width * 0.94f, this.size.height + 1.dp.toPx()), 3.dp.toPx(), StrokeCap.Round) } else Modifier,
                color = p.ink, fontFamily = font, fontSize = size.sp, maxLines = 1, softWrap = false, style = TextStyle(textDirection = TextDirection.Rtl))
        }
    }
}
