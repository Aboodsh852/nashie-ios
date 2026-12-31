package org.alerteqaa.nashie

import androidx.compose.ui.graphics.graphicsLayer
import android.content.Context
import android.graphics.Typeface
import androidx.annotation.OptIn as MediaOptIn
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.Inflater

/* ——— A page of the mushaf: its lines and the page's own font, kept on the phone after the first time ——— */
class Word(val glyph: String, val key: String?, val text: String?)
sealed class Line { class Surah(val number: Int) : Line(); object Basmala : Line(); class Words(val words: List<Word>, val width: Int) : Line() }
/** [own]: false when its own letters could not be had, and its words are written in the app's. */
class Page(val number: Int, val juz: Int, val width: Int, val lines: List<Line>, val font: FontFamily, val own: Boolean = true)

/** The WOFF wrapper around a font, taken off: each table is inflated and the whole written back as a TrueType file. */
fun woffToTtf(woff: ByteArray): ByteArray {
    val input = ByteBuffer.wrap(woff)
    val flavor = input.getInt(4); val count = input.getShort(12).toInt() and 0xFFFF
    class Table(val tag: Int, val data: ByteArray, val checksum: Int)
    val tables = (0 until count).map { index ->
        val at = 44 + index * 20
        val offset = input.getInt(at + 4); val compressed = input.getInt(at + 8); val original = input.getInt(at + 12)
        val data = if (compressed == original) woff.copyOfRange(offset, offset + original) else ByteArray(original).also { out -> Inflater().apply { setInput(woff, offset, compressed); inflate(out); end() } }
        Table(input.getInt(at), data, input.getInt(at + 16))
    }.sortedBy { it.tag.toUInt() }
    var size = 12 + count * 16
    tables.forEach { size += (it.data.size + 3) and -4 }
    val out = ByteBuffer.allocate(size)
    var log = 0; while ((1 shl (log + 1)) <= count) log++
    val range = (1 shl log) * 16
    out.putInt(flavor).putShort(count.toShort()).putShort(range.toShort()).putShort(log.toShort()).putShort((count * 16 - range).toShort())
    var offset = 12 + count * 16
    tables.forEach { out.putInt(it.tag).putInt(it.checksum).putInt(offset).putInt(it.data.size); offset += (it.data.size + 3) and -4 }
    tables.forEach { out.put(it.data); repeat(((it.data.size + 3) and -4) - it.data.size) { out.put(0) } }
    return out.array()
}

object MushafStore {
    private val pages = HashMap<Int, Page>()
    private var basmalaFont: FontFamily? = null
    private fun dir(context: Context) = File(context.filesDir, "mushaf").apply { mkdirs() }
    private fun pad(n: Int) = n.toString().padStart(3, '0')
    private suspend fun font(context: Context, name: String): FontFamily = withContext(Dispatchers.IO) {
        val ttf = File(dir(context), "$name.ttf")
        if (!ttf.exists()) { val woff = File(dir(context), "$name.woff"); Api.fetchFile("/fonts/nashie/mushaf/$name.woff", woff); val out = File(ttf.path + ".part"); out.writeBytes(woffToTtf(woff.readBytes())); out.renameTo(ttf); woff.delete() }
        FontFamily(ComposeTypeface(Typeface.createFromFile(ttf)))
    }
    // The page, its neighbours and the bar may ask for one file at once: each file is fetched by one of them, and the others wait for it.
    private val turns = java.util.concurrent.ConcurrentHashMap<Int, Mutex>()
    private suspend fun <T> inTurn(number: Int, work: suspend () -> T): T = turns.getOrPut(number) { Mutex() }.withLock { work() }
    suspend fun basmala(context: Context): FontFamily = basmalaFont ?: inTurn(0) { basmalaFont ?: font(context, "bsml").also { basmalaFont = it } }
    suspend fun load(context: Context, number: Int): Page = pages[number] ?: inTurn(number) { pages[number] ?: fetch(context, number) }
    private suspend fun fetch(context: Context, number: Int): Page = read(context, number, font(context, "p" + pad(number)), true).also { pages[number] = it }
    /** The page for its words alone: if its own letters cannot be brought now, the app's stand for them, and it is asked for again the next time. */
    suspend fun words(context: Context, number: Int): Page = try { load(context, number) } catch (e: CancellationException) { throw e } catch (e: Exception) { inTurn(number) { read(context, number, Hafs, false) } }
    private suspend fun read(context: Context, number: Int, font: FontFamily, own: Boolean): Page {
        val file = File(dir(context), "${pad(number)}.json")
        Api.fetchFile("/data/nashie/mushaf/${pad(number)}.json", file)
        val root = withContext(Dispatchers.IO) { JsonParser.parseString(file.readText()).asJsonObject }
        val lines = root.getAsJsonArray("lines").map { element ->
            val line = element.asJsonObject
            when {
                line.has("s") -> Line.Surah(line.get("s").asInt)
                line.has("b") -> Line.Basmala
                else -> Line.Words(line.getAsJsonArray("t").map { token -> val t = token.asJsonArray; Word(t[0].asString, t.takeIf { it.size() > 1 }?.get(1)?.asString, t.takeIf { it.size() > 2 }?.get(2)?.asString) }, line.get("w").asInt)
            }
        }
        return Page(number, root.get("juz").asInt, root.get("width").asInt, lines, font, own)
    }
    fun cached(number: Int) = pages[number]
    /** Whether its words can be read with no network. */
    fun onPhone(context: Context, number: Int): Boolean = number in pages || File(dir(context), "${pad(number)}.json").exists()
}

internal val SURAHS = listOf("الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس","هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه","الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم","لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر","فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق","الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة","الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج","نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس","التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد","الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات","القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر","المسد","الإخلاص","الفلق","الناس")

/** The page each surah and each juz opens on (the QCF Madani layout, as on the site). */
val SURAH_PAGES = intArrayOf(1,2,50,77,106,128,151,177,187,208,221,235,249,255,262,267,282,293,305,312,322,332,342,350,359,367,377,385,396,404,411,415,418,428,434,440,446,453,458,467,477,483,489,496,499,502,507,511,515,518,520,523,526,528,531,534,537,542,545,549,551,553,554,556,558,560,562,564,566,568,570,572,574,575,577,578,580,582,583,585,586,587,587,589,590,591,591,592,593,594,595,595,596,596,597,597,598,598,599,599,600,600,601,601,601,602,602,602,603,603,603,604,604,604)
val JUZ_PAGES = intArrayOf(1,22,42,62,82,102,121,142,162,182,201,222,242,262,282,302,322,342,362,382,402,422,442,462,482,502,522,542,562,582)
fun surahAt(page: Int) = SURAH_PAGES.indexOfLast { it <= page }.coerceAtLeast(0)

internal const val PAPER = 0xFFFFFBF2
// The QCF basmala font: the surah frame, the word «سورة», the 114 names, and the basmala.
private const val BSML_FRAME = "\uFC20"
private const val BSML_WORD = "\uFB8C"
private const val BSML_BASMALA = "\uFB51\uFB52\uFB53"
private fun surahGlyph(n: Int) = (if (n <= 37) 0xFB8D + n - 1 else 0xFBD3 + n - 38).toChar().toString()
private const val MUSHAF_ROW = 0.084f   // the least height of a line, out of the page's width
/** A count of marks as Arabic says it. */
fun marksSaid(n: Int) = when { n == 1 -> "علامة واحدة"; n == 2 -> "علامتان"; n % 100 in 3..10 -> "${n.ar()} علامات"; else -> "${n.ar()} علامة" }
data class WordMark(val tone: String?, val hidden: Boolean, val active: Boolean, val focus: Boolean)

// The same four tones as the site's marks: each stays distinct by day and by night.
/** The line under a marked word: ink for a mistake, blue for a hesitation, and the server's own tone for any other. */
private fun markOf(p: Palette, tone: String?): Color = when (tone) { "error", "warn" -> p.head; "blue" -> if (p.dark) Brand.blue300 else Brand.blueMid; else -> toneOf(p, tone) }
private fun toneOf(p: Palette, tone: String?): Color = when (tone) {
    "green" -> if (p.dark) Brand.green else Brand.greenDeep
    "navy" -> if (p.dark) p.ink else Brand.navy
    "blue" -> if (p.dark) Brand.blue300 else Brand.blueMid
    else -> if (p.dark) Brand.blue200 else Brand.blueDeep
}

/* ——— One page, measured to the phone: the font's size comes from the width, one Text a line ——— */
@Composable fun PageView(number: Int, mark: (String) -> WordMark?, onWord: ((Word, Page) -> Unit)?, side: Dp = 10.dp) {
    val context = LocalContext.current
    val p = LocalPalette.current
    var page by remember(number) { mutableStateOf(MushafStore.cached(number)) }
    var failed by remember(number) { mutableStateOf(false) }
    var tries by remember(number) { mutableIntStateOf(0) }
    var basmala by remember { mutableStateOf<FontFamily?>(null) }
    LaunchedEffect(number, tries) { try { if (page == null) page = MushafStore.load(context, number); basmala = MushafStore.basmala(context) } catch (e: Exception) { failed = true } }
    BoxWithConstraints(Modifier.fillMaxSize().background(if (p.dark) p.card else Color(PAPER)).padding(horizontal = side, vertical = 6.dp), Alignment.Center) {
        val loaded = page
        if (loaded == null) { if (failed) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { Text("تعذّر تحميل الصفحة؛ يلزمها اتصالٌ بالشبكة.", color = p.muted, textAlign = TextAlign.Center); BrandButton("محاولةٌ أخرى", style = "soft") { failed = false; tries++ } } else CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp); return@BoxWithConstraints }
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val lineCount = loaded.lines.size.coerceAtLeast(8)
        // On a short screen (a small phone, large type, a phone on its side) the lines keep their distance and the page scrolls: they never run into each other.
        val rows = maxOf(15, lineCount)
        val rowHeight = maxOf(maxHeight / rows, maxWidth * MUSHAF_ROW)
        val tall = rowHeight * rows > maxHeight + 1.dp
        // A line is laid out at 2048 units to the em and `width` units wide: this size fills the phone's width.
        val widthSize = widthPx * 2048f / loaded.width
        val fitSize = with(density) { rowHeight.toPx() } / 1.06f * 1.0f
        val fontSize = with(density) { minOf(widthSize, fitSize * 2.2f).toSp() }
        // Every wash is painted under the whole page before any letter, so that it never pales the tails of the line above.
        val laid = remember(number) { mutableStateMapOf<Int, LaidLine>() }
        val sheet = remember(number) { arrayOfNulls<LayoutCoordinates>(1) }
        Column((if (tall) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()).onPlaced { sheet[0] = it }.drawBehind {
            // One shape for all the lines, so that no seam shows between two of them.
            val band = Path(); laid.values.forEach { focusOf(it, rowHeight.toPx(), mark)?.let(band::addRect) }
            drawPath(band, if (p.dark) Brand.nightRaised else Brand.green100)
            laid.values.forEach { washes(it, rowHeight.toPx(), p, mark) }
        }, verticalArrangement = if (loaded.lines.size < 10) Arrangement.Center else Arrangement.SpaceEvenly) {
            loaded.lines.forEachIndexed { index, line ->
                Box(Modifier.fillMaxWidth().height(rowHeight), Alignment.Center) {
                    when (line) {
                        is Line.Surah -> if (basmala != null) Box(Modifier.fillMaxWidth().wrapContentHeight(unbounded = true), Alignment.Center) {
                            // The frame is 0.118 of the width in height: in a lower line it is pressed to it, and never touches the ayahs around it.
                            Text(BSML_FRAME, Modifier.graphicsLayer { scaleY = (rowHeight.toPx() * 0.94f / (widthPx * 0.118f)).coerceAtMost(1f) }, fontFamily = basmala, fontSize = with(density) { (widthPx / 8.4f).toSp() }, color = p.accent, maxLines = 1, softWrap = false, style = TextStyle(textDirection = TextDirection.Rtl, lineHeight = with(density) { (widthPx / 8.4f).toSp() }))
                            Text(BSML_WORD + surahGlyph(line.number), fontFamily = basmala, fontSize = with(density) { (widthPx / 15.5f).toSp() }, color = p.ink, maxLines = 1, softWrap = false, style = TextStyle(textDirection = TextDirection.Rtl))
                        }
                        // Its own face has not come yet: a new surah and its basmala are never passed over in silence.
                        else Box(Modifier.fillMaxWidth().fillMaxHeight(0.86f).border(1.4.dp, p.accent, RoundedCornerShape(8.dp)), Alignment.Center) { Text("سورة ${SURAHS[line.number - 1]}", color = p.ink, fontWeight = FontWeight.Bold, fontSize = with(density) { minOf(17.dp.toPx(), rowHeight.toPx() * 0.5f).toSp() }, maxLines = 1) }
                        // Taller than its line: it is let out of it, never cut.
                        Line.Basmala -> if (basmala != null) Text(BSML_BASMALA, Modifier.wrapContentHeight(unbounded = true).semantics { contentDescription = "بسم الله الرحمن الرحيم" }, overflow = TextOverflow.Visible, fontFamily = basmala, fontSize = with(density) { (widthPx * 0.066f).toSp() }, color = p.ink, maxLines = 1, softWrap = false, style = TextStyle(textDirection = TextDirection.Rtl))
                        else Text("بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ", Modifier.wrapContentHeight(unbounded = true), overflow = TextOverflow.Visible, fontFamily = Hafs, fontSize = with(density) { minOf(24.dp.toPx(), rowHeight.toPx() * 0.72f).toSp() }, color = p.ink, maxLines = 1, softWrap = false)
                        is Line.Words -> LineText(line, loaded, if (line.width > loaded.width * 1.004f) fontSize * (loaded.width.toFloat() / line.width) else fontSize, mark, onWord) { text, at -> sheet[0]?.takeIf { it.isAttached }?.let { laid[index] = LaidLine(line, text, it.localPositionOf(at, Offset.Zero)) } }
                    }
                }
            }
        }
    }
}

/** A line as it stands on the page: where it begins, and how its words were laid. */
private class LaidLine(val line: Line.Words, val text: TextLayoutResult, val at: Offset)
private fun LaidLine.boxOf(from: Int, to: Int, row: Float): Rect? { val middle = at.y + text.size.height / 2f; val box = text.getPathForRange(from, to).getBounds(); return if (box.width > 0f) Rect(at.x + box.left, middle - row / 2, at.x + box.right, middle + row / 2) else null }
/** What is to be recited of a line, as one quiet band as high as the line's own row. */
private fun DrawScope.focusOf(laid: LaidLine, row: Float, mark: (String) -> WordMark?): Rect? {
    var band: Rect? = null; var from = 0
    for (word in laid.line.words) {
        val to = from + word.glyph.length
        if (word.key?.let(mark)?.focus == true) laid.boxOf(from, to, row)?.let { box -> band = band?.let { Rect(minOf(it.left, box.left), it.top, maxOf(it.right, box.right), it.bottom) } ?: box }
        from = to
    }
    val side = 3.dp.toPx()
    return band?.let { Rect(it.left - side, it.top - 0.5f, it.right + side, it.bottom + 0.5f) }
}
/** What lies under one line's words: a tile where one is hidden or being read, a line where one is marked. */
private fun DrawScope.washes(laid: LaidLine, row: Float, p: Palette, mark: (String) -> WordMark?) {
    var from = 0
    val edge = 1.dp.toPx(); val round = CornerRadius(6.dp.toPx())
    for (word in laid.line.words) {
        val to = from + word.glyph.length
        val state = word.key?.let(mark)
        val color = when { state == null -> null; state.hidden -> p.accentSoft; state.active -> Brand.blue; else -> null }
        if (color != null) laid.boxOf(from, to, row)?.let { box -> drawRoundRect(color, Offset(box.left + edge / 2, box.top + edge), Size(box.width - edge, box.height - 2 * edge), round) }
        // A mark is a line under its word: nothing of the mushaf is coloured by it, and nothing covered.
        else if (state?.tone != null) laid.boxOf(from, to, row)?.let { box -> drawRoundRect(markOf(p, state.tone), Offset(box.left + edge, box.bottom - 4 * edge), Size(box.width - 2 * edge, 4 * edge), CornerRadius(2 * edge)) }
        from = to
    }
}

@Composable private fun LineText(line: Line.Words, page: Page, size: TextUnit, mark: (String) -> WordMark?, onWord: ((Word, Page) -> Unit)?, onLaid: (TextLayoutResult, LayoutCoordinates) -> Unit) {
    val p = LocalPalette.current
    // The glyphs are Arabic presentation forms, so in reading order they lay out from the right by themselves, as on the site.
    val ordered = line.words
    val text = buildAnnotatedString {
        ordered.forEach { word ->
            val state = word.key?.let(mark)
            val style = when {
                state?.hidden == true -> SpanStyle(color = Color.Transparent)
                state?.active == true -> SpanStyle(color = Color.White)
                else -> SpanStyle(color = p.ink)
            }
            pushStyle(style); append(word.glyph); pop()
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(text, Modifier.wrapContentHeight(unbounded = true).onPlaced { at -> layout?.let { onLaid(it, at) } }.pointerInput(line, onWord) { if (onWord != null) detectTapGestures { at -> layout?.let { result -> val index = result.getOffsetForPosition(Offset(at.x, at.y)).coerceIn(0, ordered.lastIndex); onWord(ordered.indexAtChar(index), page) } } }, fontFamily = page.font, fontSize = size, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, style = TextStyle(textDirection = TextDirection.Rtl), onTextLayout = { layout = it })
}
private fun List<Word>.indexAtChar(char: Int): Word { var seen = 0; for (word in this) { seen += word.glyph.length; if (char < seen) return word }; return last() }

/* ——— Listening: the reciter's surah files, an ayah at a time, as often as asked (whose they are and where they are kept: Listen.kt) ——— */
@MediaOptIn(UnstableApi::class)
class AyahPlayer(private val context: Context) {
    companion object {
        private var voice: AyahPlayer? = null
        /** A reciter is heard now, on whichever screen it is. */
        val speaking: Boolean get() = voice?.playing == true
    }
    private val exo = ExoPlayer.Builder(context).build()
    /** Each time he is asked to read, or to stop, is a turn of its own: what is left of the turn before it does nothing. */
    private var turn = 0
    /** The ayah he was in when he was stopped: he goes on from it. Zero once he has finished what was asked. */
    var last = 0; private set
    var active by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    /** True when every ayah asked for was heard to its end, false when he was stopped or could not be reached. [before]: what is done as each ayah begins. */
    suspend fun play(reciter: Int, codes: List<Int>, repeat: Int, before: suspend (Int) -> Unit = {}): Boolean {
        val mine = ++turn
        voice = this; playing = true; failed = false
        try {
            for (code in codes) {
                val surah = code / 1000; val ayah = code % 1000
                loading = true
                val source = loadReciter(context, reciter, surah)
                if (mine != turn) return false
                val timing = source.ayahs[ayah] ?: continue
                if (exo.currentMediaItem?.localConfiguration?.uri?.toString() != source.url) { exo.setMediaItem(MediaItem.fromUri(source.url)); exo.prepare() }
                else if (exo.playbackState == Player.STATE_IDLE) exo.prepare()
                last = code
                before(code)
                for (round in 1..repeat) {
                    if (mine != turn) return false
                    exo.seekTo(timing.from); exo.play()
                    while (mine == turn && exo.currentPosition < timing.to && exo.playbackState != Player.STATE_ENDED) {
                        // The network went: it is said, instead of waiting for a voice that will not come.
                        exo.playerError?.let { throw it }
                        if (exo.playbackParameters.speed != Sound.speed) exo.playbackParameters = PlaybackParameters(Sound.speed)
                        val waits = exo.playbackState == Player.STATE_BUFFERING
                        if (loading != waits) loading = waits
                        val now = exo.currentPosition
                        active = timing.words.firstOrNull { now >= it.second && now < it.third }?.let { "$surah:$ayah:${it.first}" } ?: active
                        delay(40)
                    }
                    if (mine != turn) return false
                    exo.pause()
                    if (repeat > 1) delay(700)
                }
            }
            if (mine != turn) return false
            last = 0
            return true
        } catch (e: CancellationException) { throw e } catch (e: Exception) { if (mine == turn) failed = true; return false } finally { if (mine == turn) { loading = false; playing = false; active = null; exo.pause() } }
    }
    fun stop() { turn++; playing = false; loading = false; active = null; exo.pause() }
    fun release() { turn++; playing = false; if (voice === this) voice = null; exo.release() }
}

private fun veiled(key: String, level: Int): Boolean { val h = key.hashCode() and 0x7fffffff; return when (level) { 1 -> h % 3 == 0; 2 -> h % 3 != 0; else -> true } }
internal fun codeOf(key: String): Int { val (s, a) = key.split(":"); return s.toInt() * 1000 + a.toInt() }

/* ——— «مصحفي»: reading, listening, testing oneself ——— */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable fun MushafTab(ctx: JsonObject) {
    val nav = LocalNav.current
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val studentId = ctx.s("studentId")
    val girl = ctx.b("girl")
    val planned = ctx.o("planned")
    val portion = remember(ctx) { plannedIn(ctx) }
    val pager = rememberPagerState(initialPage = (Reading.from(portion?.first ?: 0) ?: ctx.i("page") ?: 1).coerceIn(1, 604) - 1) { 604 }
    val tone = remember(ctx) { ctx.a("marked").associate { it.s("key")!! to it.s("tone") } }
    val self = remember(ctx) { ctx.strings("self").toSet() }
    var past by remember { mutableStateOf(true) }
    var tool by remember { mutableStateOf("none") }
    var picking by remember { mutableStateOf(false) }
    var level by remember { mutableIntStateOf(1) }
    val peeks = remember { mutableStateListOf<String>() }
    var peekPage by remember { mutableIntStateOf(0) }
    val reciters = remember(ctx) { ctx.a("reciters") }
    var choosing by remember { mutableStateOf(false) }
    val player = remember { AyahPlayer(context) }
    val recital = remember(portion) { Recital(player, pager, scope, portion, ctx.i("reciter") ?: 6) }
    val started = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val current = pager.currentPage + 1
    LaunchedEffect(current) { for (near in listOf(current + 1, current - 1, current + 2)) if (near in 1..604) runCatching { MushafStore.load(context, near) } }
    // Words uncovered in a self-test stay as places to review.
    val flush = {
        // The words belong to the page they were uncovered on, which may already have been turned.
        val page = MushafStore.cached(peekPage)
        if (studentId != null && peeks.isNotEmpty() && page != null) {
            val words = page.lines.filterIsInstance<Line.Words>().flatMap { it.words }.filter { it.key != null && it.text != null }.filter { it.key!!.count { c -> c == ':' } == 2 }
            val marks = JsonArray().apply { peeks.forEach { key -> words.find { it.key == key }?.let { w -> add(JsonObject().apply { addProperty("key", key); addProperty("kind", "peek"); addProperty("text", w.text); addProperty("page", page.number) }) } } }
            val codes = words.map { codeOf(it.key!!) }
            if (marks.size() > 0 && codes.isNotEmpty()) Api.background.launch { runCatching { Api.command("savePractice", JsonArray().apply { add(JsonObject().apply { addProperty("studentId", studentId); addProperty("kind", "test"); add("span", JsonObject().apply { addProperty("kind", "quran"); addProperty("from", codes.min()); addProperty("to", codes.max()) }); addProperty("listens", 0); addProperty("level", level); add("marks", marks); addProperty("seconds", ((System.currentTimeMillis() - started.longValue) / 1000).toInt()) }) }) } }
            if (marks.size() > 0) toast("حُفظ ${counted(marks.size(), "موضعٌ واحد", "موضعان", "مواضع", "موضعاً")} للمراجعة")
        }
        peeks.clear(); started.longValue = System.currentTimeMillis()
    }
    LaunchedEffect(current) {
        Reading.at(current, portion?.first ?: 0)
        if (tool == "test") flush()
        recital.turned(current)
    }
    // A page asked for from the search or from the full screen, while this one was still open.
    LaunchedEffect(Reading.ask) { val page = Reading.ask; if (page != 0) { if (page != pager.currentPage + 1) pager.scrollToPage(page - 1); Reading.ask = 0 } }
    val leave = rememberUpdatedState(flush)
    DisposableEffect(Unit) { onDispose { leave.value(); player.release() } }
    val mark: (String) -> WordMark? = { key ->
        val hidden = tool == "test" && veiled(key, level) && key !in peeks
        WordMark(if (past && tool != "test") tone[key] else null, hidden, player.active == key, tool != "test" && (past && key in self || Reading.verse != 0 && codeOf(key) == Reading.verse))
    }
    val onWord: ((Word, Page) -> Unit)? = when (tool) {
        "listen" -> { word, _ -> word.key?.takeIf { it.count { c -> c == ':' } == 2 }?.let { recital.start(codeOf(it)) } }
        "test" -> { word, page -> word.key?.let { if (veiled(it, level) && it !in peeks) { peekPage = page.number; peeks.add(it) } } }
        else -> null
    }
    Column(Modifier.fillMaxSize()) {
        // The bar follows the page: what it says of the surah and the juz is read once the page itself is here.
        var first by remember(current) { mutableStateOf(MushafStore.cached(current)) }
        LaunchedEffect(current) { if (first == null) first = runCatching { MushafStore.load(context, current) }.getOrNull() }
        val away = portion != null && current !in pageOf(portion.first)..pageOf(portion.last)
        val roomy = !away && LocalConfiguration.current.let { it.screenWidthDp >= 390 && it.fontScale <= 1.15f }
        val hasPlaces = tone.isNotEmpty() || self.isNotEmpty()
        val widen = { if (tool == "test") flush(); nav.push(Route("full", native = ctx.deepCopy().apply { addProperty("start", current) }, kind = "full")) }
        val account = { nav.push(Route("account", "الحساب")) }
        // The surah itself is the screen's title: one bar, and the rest is the page's.
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).pressable { picking = true }.heightIn(min = 44.dp).padding(horizontal = 6.dp, vertical = 2.dp), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text("سورة ${SURAHS[surahOf(current)]}", Modifier.weight(1f, fill = false), color = p.head, style = if (away) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis); Icon(Icons.Filled.ArrowDropDown, "الفهرس", tint = p.accent) }
                Text("صفحة ${current.ar()}" + (first?.let { " · الجزء ${it.juz.ar()}" } ?: ""), color = p.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // Away from it, one touch goes back to today's portion.
            if (away && portion != null) Box(Modifier.clip(CircleShape).background(p.greenSoft).pressable { scope.launch { pager.scrollToPage(pageOf(portion.first) - 1) } }.heightIn(min = 44.dp).padding(horizontal = 12.dp), Alignment.Center) { Text(if (girl) "وِردكِ" else "وِردك", color = p.greenInk, style = MaterialTheme.typography.labelLarge) }
            if (roomy && hasPlaces) RoundTool(Icons.Outlined.Flag, if (past) "إخفاء مواضع المراجعة" else "إظهار مواضع المراجعة", past) { past = !past }
            val marked = Marks.has(current)
            RoundTool(if (marked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, if (marked) "رفع العلامة عن هذه الصفحة" else "وضع علامةٍ على هذه الصفحة", marked) { toast(if (Marks.turn(context, current)) "وُضعت العلامة" else "رُفعت العلامة") }
            if (roomy) { RoundTool(Icons.Outlined.Fullscreen, "ملء الشاشة") { widen() }; AccountDot { account() } }
            // Where the bar has no room for them all, the rest are one touch further.
            else Box {
                var more by remember { mutableStateOf(false) }
                RoundTool(Icons.Outlined.MoreHoriz, "المزيد") { more = true }
                DropdownMenu(more, { more = false }, containerColor = p.card) {
                    DropdownMenuItem({ Text("ملء الشاشة", color = p.ink, style = MaterialTheme.typography.titleSmall) }, { more = false; widen() }, leadingIcon = { Icon(Icons.Outlined.Fullscreen, null, tint = p.accent) })
                    if (hasPlaces) DropdownMenuItem({ Text("المواضع", color = p.ink, style = MaterialTheme.typography.titleSmall) }, { more = false; past = !past }, leadingIcon = { Icon(Icons.Outlined.Flag, null, tint = p.accent) }, trailingIcon = { if (past) Icon(Icons.Filled.Check, "ظاهرة", tint = p.greenInk) })
                    DropdownMenuItem({ Text("الحساب", color = p.ink, style = MaterialTheme.typography.titleSmall) }, { more = false; account() }, leadingIcon = { Icon(Icons.Outlined.PersonOutline, null, tint = p.accent) })
                }
            }
        }
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 1, key = { it }) { index -> Box(Modifier.fillMaxSize()) { PageView(index + 1, mark, onWord); Ribbon(index + 1, 7.dp) } }
        AnimatedContent(tool, label = "tool") { active ->
            when (active) {
                "listen" -> ToolBar {
                    IconButton({ if (recital.going) recital.stop() else recital.start() }) { Icon(if (recital.going) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (recital.going) "إيقاف القارئ" else "تشغيل القارئ", tint = p.accent, modifier = Modifier.size(28.dp)) }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).pressable { choosing = true }.heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Text(reciters.find { it.i("id") == recital.reciter }?.s("name") ?: "الصوت", Modifier.weight(1f, fill = false), color = p.accent, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis); Icon(Icons.Filled.ArrowDropDown, "القارئ والسرعة والتكرار", tint = p.accent) }
                        Text(if (player.failed) "تعذّر الاستماع؛ يلزمه اتصالٌ بالشبكة" else if (player.loading) "لحظة…" else soundSaid() ?: if (girl) "اضغطي آيةً لتسمعيها" else "اضغط آيةً لتسمعها", color = p.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    listOf(1, 3, 5).forEach { n -> Chip("×${n.ar()}", recital.times == n) { recital.times = n }; Spacer(Modifier.width(4.dp)) }
                }
                "test" -> ToolBar {
                    Text(if (girl) "اقرئي من حفظكِ" else "اقرأ من حفظك", Modifier.weight(1f), color = p.muted, style = MaterialTheme.typography.bodySmall)
                    listOf(1 to "قليل", 2 to "كثير", 3 to "الكلّ").forEach { (n, l) -> Chip(l, level == n) { level = n }; Spacer(Modifier.width(4.dp)) }
                }
                else -> Spacer(Modifier.height(0.dp))
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton(if (girl) "استمعي" else "استمع", Modifier.weight(1f).fillMaxHeight(), "listen", if (tool == "listen") "primary" else "soft") { if (tool == "test") flush(); recital.stop(); tool = if (tool == "listen") "none" else "listen" }
            BrandButton(if (girl) "اختبري نفسكِ" else "اختبر نفسك", Modifier.weight(1.25f).fillMaxHeight(), "veil", if (tool == "test") "primary" else "soft") { if (tool == "test") flush(); recital.stop(); tool = if (tool == "test") "none" else "test" }
            // His own voice, on a screen of its own: the same passage, recorded and heard beside the reciter's.
            Box(Modifier.width(54.dp).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(p.greenSoft).pressable { if (tool == "test") flush(); recital.stop(); nav.push(voiceRoute(portion, recital.reciter)) }.heightIn(min = 52.dp), Alignment.Center) { Icon(Icons.Outlined.Mic, if (girl) "سجّلي واسمعي نفسكِ" else "سجّل واسمع نفسك", tint = p.greenInk, modifier = Modifier.size(24.dp)) }
        }
    }
    if (choosing) ModalBottomSheet({ choosing = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 30.dp)) {
            SoundChoices(reciters, recital.reciter) { id ->
                recital.stop(); recital.reciter = id
                if (studentId != null) scope.launch { try { Api.command("chooseReciter", JsonArray().apply { add(studentId); add(id) }) } catch (e: ApiError) { toast(e.message ?: "") } }
            }
        }
    }
    if (picking) ModalBottomSheet({ picking = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.paper) {
        MushafIndex(girl, planned?.s("label"), { picking = false; nav.find() }) { page -> picking = false; scope.launch { pager.scrollToPage((page ?: portion?.first?.let(::pageOf) ?: current) - 1) } }
    }
}
/** Today's portion of the mushaf, as the ayahs it runs between. */
fun plannedIn(ctx: JsonObject): IntRange? { val planned = ctx.o("planned") ?: return null; val from = planned.i("from") ?: return null; val to = planned.i("to") ?: return null; return from..to }
/** What was changed of the sound, said in the bar: nothing when it is as it comes. */
private fun soundSaid(): String? = listOfNotNull(SPEEDS.firstOrNull { it.first == Sound.speed && it.first != 1f }?.let { "السرعة ${it.second}" }, if (Sound.again) "يُعاد المقطع" else null, if (Sound.minutes > 0) "يتوقّف وحده" else null).takeIf { it.isNotEmpty() }?.joinToString(" · ")

/** The index: a search in the ayahs, today's portion, the surahs, the ajza', his own marks, or a page by its number. [go]: a page, or null for the portion. */
@Composable internal fun MushafIndex(girl: Boolean, portion: String?, search: () -> Unit, go: (Int?) -> Unit) {
    val p = LocalPalette.current
    var part by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxHeight(0.86f).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton(if (girl) "ابحثي في الآيات" else "ابحث في الآيات", Modifier.weight(1f), "search", "soft", onClick = search)
            if (portion != null) BrandButton(if (girl) "وِردكِ اليوم" else "وِردك اليوم", Modifier.weight(1f), "book", "soft") { go(null) }
        }
        Choices(listOf(0 to "السور", 1 to "الأجزاء", 2 to "علاماتي"), part, track = p.card) { part = it }
        if (part == 2) { MarkList(Modifier.weight(1f), girl) { go(it) }; return@Column }
        Field(query, { query = it }, "اسم السورة أو رقم الصفحة")
        val page = numberIn(query)?.takeIf { it in 1..604 }
        if (page != null) BrandButton(if (girl) "اذهبي إلى صفحة ${page.ar()}" else "اذهب إلى صفحة ${page.ar()}", Modifier.fillMaxWidth()) { go(page) }
        val rows = if (part == 0) SURAHS.indices.filter { page != null || plainArabic(SURAHS[it]).contains(plainArabic(query.trim())) }.map { Triple(it + 1, SURAHS[it], SURAH_PAGES[it]) } else JUZ_PAGES.indices.map { Triple(it + 1, "الجزء ${(it + 1).ar()}", JUZ_PAGES[it]) }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 30.dp)) {
            items(rows, key = { "$part-${it.first}" }) { (number, name, at) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.card).pressable { go(at) }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(p.accentSoft), Alignment.Center) { Text(number.ar(), color = p.accent, style = MaterialTheme.typography.labelLarge) }
                    Text(name, Modifier.weight(1f).padding(horizontal = 12.dp), color = p.head, style = MaterialTheme.typography.titleMedium); Text("صفحة ${at.ar()}", color = p.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/* ——— «ملء الشاشة»: the page alone ——— */
/** The page in the largest letters the phone can hold, awake, with the phone's own bars out of the way; a touch shows the tools and a swipe turns the page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun FullMushaf(ctx: JsonObject) {
    val nav = LocalNav.current; val p = LocalPalette.current; val context = LocalContext.current; val view = LocalView.current; val scope = rememberCoroutineScope()
    val portion = remember(ctx) { plannedIn(ctx) }
    val tone = remember(ctx) { ctx.a("marked").associate { it.s("key")!! to it.s("tone") } }
    val pager = rememberPagerState(initialPage = (ctx.i("start") ?: ctx.i("page") ?: 1).coerceIn(1, 604) - 1) { 604 }
    val player = remember { AyahPlayer(context) }
    val recital = remember { Recital(player, pager, scope, portion, ctx.i("reciter") ?: 6).apply { times = 1 } }
    val current = pager.currentPage + 1
    LaunchedEffect(current) { Reading.at(current, portion?.first ?: 0); nav.beneath(current); recital.turned(current); for (near in listOf(current + 1, current - 1)) if (near in 1..604) runCatching { MushafStore.load(context, near) } }
    DisposableEffect(Unit) {
        val bars = context.activity()?.window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose { player.release(); view.keepScreenOn = false; bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    // The tools show themselves once, then wait for a touch.
    var tools by remember { mutableStateOf(true) }
    LaunchedEffect(tools, current) { if (tools) { delay(5000); tools = false } }
    val mark: (String) -> WordMark? = { key -> WordMark(tone[key], false, player.active == key, Reading.verse != 0 && codeOf(key) == Reading.verse) }
    Box(Modifier.fillMaxSize().background(if (p.dark) p.card else Color(PAPER)).displayCutoutPadding().semantics { onClick(if (tools) "إخفاء الأدوات" else "إظهار الأدوات") { tools = !tools; true } }.pointerInput(Unit) { detectTapGestures { tools = !tools } }) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { index -> Box(Modifier.fillMaxSize()) { PageView(index + 1, mark, null, side = 7.dp); Ribbon(index + 1, 5.dp) } }
        AnimatedVisibility(tools, Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
            Row(Modifier.padding(12.dp).widthIn(max = 520.dp).fillMaxWidth().shadow(if (p.dark) 0.dp else 12.dp, RoundedCornerShape(26.dp), spotColor = Brand.navy.copy(alpha = 0.3f)).clip(RoundedCornerShape(26.dp)).background(if (p.dark) p.tint else p.card).border(1.dp, p.line, RoundedCornerShape(26.dp)).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundTool(Icons.Outlined.FullscreenExit, "الخروج من ملء الشاشة") { nav.pop() }
                Column(Modifier.weight(1f)) { Text("سورة ${SURAHS[surahOf(current)]}", color = p.head, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (player.failed) "تعذّر الاستماع؛ يلزمه اتصال" else "صفحة ${current.ar()}", color = p.muted, style = MaterialTheme.typography.bodySmall) }
                RoundTool(if (recital.going) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (recital.going) "إيقاف القارئ" else "تشغيل القارئ", recital.going) { if (recital.going) recital.stop() else recital.start() }
                val marked = Marks.has(current)
                RoundTool(if (marked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, if (marked) "رفع العلامة عن هذه الصفحة" else "وضع علامةٍ على هذه الصفحة", marked) { Marks.turn(context, current) }
            }
        }
    }
}

@Composable private fun ToolBar(content: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().background(p.tint).padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

/* ——— The guided wird and the recitation ——— */
@Composable fun MushafRoute(route: Route, onShell: (JsonObject) -> Unit) {
    val nav = LocalNav.current
    val data = route.native!!
    // The bar's arrow asks what the phone's own back asks: marks not yet saved are not dropped in silence.
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val onClose = { nav.pop(); Unit }
    val leave: () -> Unit = { if (back?.hasEnabledCallbacks() == true) back.onBackPressed() else onClose() }
    Column(Modifier.fillMaxSize().background(airs(LocalPalette.current).page)) {
        when (route.kind) {
            "wird" -> WirdScreen(data, route.title ?: data.s("label") ?: "", leave, onClose)
            "page" -> { TopBar(route.title ?: "", onBack = leave); PageScreen(data.i("page") ?: 1, data.i("verse") ?: 0) }
            else -> ReciteScreen(data, leave, onClose)
        }
    }
}

/** One page and its neighbours, only to be read; the ayah that was searched for stands on its wash. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun PageScreen(page: Int, verse: Int) {
    val pager = rememberPagerState(initialPage = (page - 1).coerceIn(0, 603)) { 604 }; val nav = LocalNav.current
    val mark: (String) -> WordMark? = { key -> if (verse != 0 && codeOf(key) == verse) WordMark(null, false, false, true) else null }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("سورة ${SURAHS[surahOf(pager.currentPage + 1)]} · صفحة ${(pager.currentPage + 1).ar()}", Modifier.weight(1f), color = LocalPalette.current.muted, style = MaterialTheme.typography.titleSmall)
            RoundTool(Icons.Outlined.Fullscreen, "ملء الشاشة") { nav.push(Route("full", native = JsonObject().apply { addProperty("start", pager.currentPage + 1) }, kind = "full")) }
        }
        HorizontalPager(pager, Modifier.weight(1f), key = { it }) { index -> PageView(index + 1, mark, null) }
    }
}

internal fun wordsOf(page: Page) = page.lines.filterIsInstance<Line.Words>().flatMap { it.words }.filter { w -> w.key != null && w.key.count { it == ':' } == 2 }

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun WirdScreen(a: JsonObject, title: String, leave: () -> Unit, close: () -> Unit) {
    val p = LocalPalette.current; val context = LocalContext.current; val scope = rememberCoroutineScope(); val toast = LocalToast.current
    val cheer = LocalCheer.current
    val from = a.i("from")!!; val to = a.i("to")!!; val studentId = a.s("studentId")!!; val girl = a.b("girl"); val reciter = a.i("reciter") ?: 6
    val firstPage = a.i("page")!!; val lastPage = a.i("lastPage") ?: firstPage
    val pager = rememberPagerState { lastPage - firstPage + 1 }
    var step by remember { mutableIntStateOf(a.i("step") ?: 0) }
    var veil by remember { mutableIntStateOf(1) }
    var listens by remember { mutableIntStateOf(0) }
    val revealed = remember { mutableStateListOf<Int>() }
    val player = remember { AyahPlayer(context) }
    val began = remember { System.currentTimeMillis() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    val span = remember { JsonObject().apply { addProperty("kind", "quran"); addProperty("from", from); addProperty("to", to) } }
    var codes by remember { mutableStateOf<List<Int>>(emptyList()) }
    // Without its ayahs no step can be finished: they are asked for again until they come, and it is said once.
    LaunchedEffect(Unit) {
        for (turn in 0 until 60) {
            runCatching { (firstPage..lastPage).flatMap { wordsOf(MushafStore.load(context, it)) }.map { codeOf(it.key!!) }.distinct().filter { it in from..to } }.onSuccess { codes = it }.onFailure { if (turn == 0 && it !is CancellationException) toast("تعذّر تحميل الصفحة؛ تأكّد من الاتصال.") }
            if (codes.isNotEmpty()) break
            delay(4000)
        }
    }
    // The page turns with the reciter.
    LaunchedEffect(player.active) { player.active?.let { key -> (firstPage..lastPage).firstOrNull { n -> MushafStore.cached(n)?.let(::wordsOf)?.any { it.key == key } == true }?.let { if (it - firstPage != pager.currentPage) pager.animateScrollToPage(it - firstPage) } } }
    // A step finished here is a day he read on, for the week on his first screen.
    val advance: (Int) -> Unit = { value -> step = value; ReadDays.add(context); scope.launch { runCatching { Api.command("setPracticeStep", JsonArray().apply { add(studentId); add(span); add(value) }) } } }
    val mark: (String) -> WordMark? = { key ->
        val code = codeOf(key)
        val inside = code in from..to
        WordMark(null, inside && ((step == 1 && veiled(key, veil)) || (step == 2 && code !in revealed)), player.active == key, inside)
    }
    // A step that was reached can be gone back to, and forward again.
    var reached by remember { mutableIntStateOf(step) }; LaunchedEffect(step) { reached = maxOf(reached, step) }
    val all = codes.isNotEmpty() && revealed.size >= codes.size; fun g(his: String, hers: String) = if (girl) hers else his
    Column(Modifier.fillMaxSize()) {
        TopBar(title, end = { WirdSteps(step, reached, girl) { player.stop(); step = it } }, onBack = leave)
        HorizontalPager(pager, Modifier.weight(1f), key = { it }) { index ->
            PageView(firstPage + index, mark, { word, _ -> word.key?.takeIf { it.count { c -> c == ':' } == 2 }?.let { val code = codeOf(it); if (step == 2 && code in from..to && code !in revealed) revealed.add(code) } })
        }
        Foot(when {
            step == 0 && player.failed -> "تعذّر الاستماع؛ يلزمه اتصالٌ بالشبكة."
            step == 0 -> g("استمع إلى القارئ، وردّد معه.", "استمعي إلى القارئ، وردّدي معه.")
            step == 1 -> if (veil < 3) g("كرّر بصوتك، والكلمات تختفي.", "كرّري بصوتكِ، والكلمات تختفي.") else g("اختفت كلّها: اقرأ من حفظك.", "اختفت كلّها: اقرئي من حفظكِ.")
            all -> g("كشفت الآيات كلّها.", "كشفتِ الآيات كلّها.")
            else -> g("سمّع من حفظك، ثم المس كلّ آيةٍ لتكشفها.", "سمّعي من حفظكِ، ثم المسي كلّ آيةٍ لتكشفيها.")
        }) {
            when (step) {
                0 -> { FootButton(if (player.playing) g("أوقفه", "أوقفيه") else g("شغّل بصوت القارئ ثلاث مرّات", "شغّلي بصوت القارئ ثلاث مرّات"), if (player.playing) "stop" else "listen") { if (player.playing) player.stop() else if (codes.isEmpty()) toast("لم تصل الآيات بعد؛ يلزمها اتصالٌ بالشبكة.") else scope.launch { if (player.play(reciter, codes.drop(codes.indexOf(player.last).coerceAtLeast(0)), 3)) listens += 3 } }
                    QuietTouch(g("التالي: كرّر", "التالي: كرّري")) { player.stop(); advance(1) } }
                1 -> if (veil < 3) { FootButton(g("أخفِ أكثر", "أخفي أكثر"), "veil") { veil++ }; QuietTouch(g("التالي: سمّع", "التالي: سمّعي")) { advance(2) } } else FootButton(g("التالي: سمّع", "التالي: سمّعي"), "mic") { advance(2) }
                else -> FootButton(if (all) g("أتممت، بارك الله فيك", "أتممتِ، بارك الله فيكِ") else "${revealed.size.let { if (it == 0) "صفر" else it.ar() }} من ${codes.size.ar()}", if (all) "check" else null, all) {
                    scope.launch {
                        val draft = JsonObject().apply { addProperty("studentId", studentId); addProperty("kind", "guided"); add("span", span); addProperty("listens", listens); addProperty("level", 3); add("marks", JsonArray()); addProperty("seconds", ((System.currentTimeMillis() - began) / 1000).toInt()) }
                        ReadDays.add(context)
                        try { Api.command("savePractice", JsonArray().apply { add(draft) }); toast(if (girl) "أنتِ مستعدّة للحلقة" else "أنت مستعدّ للحلقة"); cheer() } catch (e: ApiError) { toast(e.message ?: "") }
                        close()
                    }
                }
            }
        }
    }
}
/** The three steps of the wird as beads on a thread, at the bar's end: done, now, next. */
@Composable private fun WirdSteps(now: Int, reached: Int, girl: Boolean, go: (Int) -> Unit) {
    val p = LocalPalette.current; val air = airs(p); val names = if (girl) listOf("استمعي", "كرّري", "سمّعي") else listOf("استمع", "كرّر", "سمّع")
    Row(verticalAlignment = Alignment.CenterVertically) { listOf("listen", "repeat", "mic").forEachIndexed { i, icon ->
        if (i > 0) Box(Modifier.width(if (LocalConfiguration.current.screenWidthDp < 380) 10.dp else 18.dp).height(2.5.dp).clip(CircleShape).background(if (i <= now) Brand.green else air.soft2))
        val open = i <= reached && i != now
        Box(Modifier.clearAndSetSemantics { selected = i == now; role = Role.Button; contentDescription = names[i] + if (i == now) "، الآن" else if (i < now) "، تمّت" else "، بعدها"; if (open) onClick { go(i); true } }.pressable(open) { go(i) }.size(38.dp, 44.dp), Alignment.Center) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(if (i < now) Brand.green else if (i == now) Brand.blue else air.soft2), Alignment.Center) { Icon(iconOf(icon), null, tint = if (i < now) Brand.navy else if (i == now) Color.White else p.muted, modifier = Modifier.size(17.dp)) }
        }
    } }
}
/** What stands under a page of the mushaf, on the page's own colour with a soft shadow over it: a line that says what to do, and what does it. */
@Composable private fun Foot(say: String?, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current; val air = airs(p)
    Column(Modifier.fillMaxWidth().glowing(0.dp, Glow((-6).dp, 20.dp, if (p.dark) Color.Black.copy(alpha = 0.35f) else Brand.navy.copy(alpha = 0.08f))).background(air.page).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (say != null) Words(say, Modifier.padding(bottom = 10.dp), color = p.muted, style = plex(15, 24, FontWeight.Medium), textAlign = TextAlign.Center); content()
    }
}
/** The one green button of a foot; not yet, it is pale and says how far it is. */
@Composable private fun FootButton(label: String, icon: String?, on: Boolean = true, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val p = LocalPalette.current; val touch = once(onClick); val ink = if (on) Brand.navy else p.muted
    Row(modifier.widthIn(max = 520.dp).semantics { role = Role.Button }.clip(RoundedCornerShape(28.dp)).background(if (on) Brand.green else airs(p).soft2).pressable(on, touch).heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(iconOf(it), null, tint = ink, modifier = Modifier.size(21.dp)); Spacer(Modifier.width(10.dp)) }; Words(label, color = ink, style = plex(17, 26, FontWeight.Bold), textAlign = TextAlign.Center)
    }
}
/** «سُمّع بلا علامة», «سُمّع بعلامتين», «سُمّع بـ٣ علامات». */
internal fun heardWith(n: Int): String = "سُمّع " + when { n == 0 -> "بلا علامة"; n == 1 -> "بعلامةٍ واحدة"; n == 2 -> "بعلامتين"; n % 100 in 3..10 -> "بـ${n.ar()} علامات"; else -> "بـ${n.ar()} علامة" }

@OptIn(ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun ReciteScreen(t: JsonObject, leave: () -> Unit, close: () -> Unit) {
    val p = LocalPalette.current; val context = LocalContext.current; val scope = rememberCoroutineScope(); val toast = LocalToast.current
    val kinds = (LocalShell.current?.a("marks") ?: emptyList())
    val span = t.o("span")!!
    val isMatn = span.s("kind") == "matn"
    val scoped = kinds.filter { val s = it.s("scope"); s == null || s == (if (isMatn) "mutun" else "quran") }
    // What was marked and not saved yet is kept on the phone as it is made: a call, or the phone closing the app, loses none of it.
    val place = remember { Drafts.placeOf(t) }; val kept = remember { Drafts.read(Mine.prefs(context).getString(place, null), System.currentTimeMillis()) }
    val marks = remember { mutableStateMapOf<String, JsonObject>().apply { kept?.a("marks")?.forEach { m -> m.s("key")?.let { put(it, m) } } } }
    val began = remember { System.currentTimeMillis() }
    var note by remember { mutableStateOf(kept?.s("note") ?: "") }
    val drop: () -> Unit = { Mine.prefs(context).edit().remove(place).apply() }
    val keep: () -> Unit = { if (marks.isEmpty() && note.isBlank()) drop() else Mine.prefs(context).edit().putString(place, Drafts.write(marks.values, note, System.currentTimeMillis())).apply() }
    LaunchedEffect(Unit) { if (kept != null) toast("أُعيد ما لم يُحفظ من هذا التسميع") }
    LaunchedEffect(marks.toMap(), note) { keep() }
    var saving by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }; var writing by remember { mutableStateOf(false) }
    BackHandler((marks.isNotEmpty() || note.isNotBlank()) && !saving) { leaving = true }
    if (leaving) AlertDialog({ leaving = false }, title = { Text("الخروج بلا حفظ؟", style = MaterialTheme.typography.titleMedium) }, text = { Text("ما علّمته على هذا التسميع لم يُحفظ بعد.") },
        confirmButton = { TextButton({ leaving = false; drop(); close() }) { Text("اخرج", color = p.warn) } }, dismissButton = { TextButton({ leaving = false }) { Text("أكمل التسميع") } })
    val toggle: (String, String, Int?) -> Unit = { key, text, page ->
        val current = marks[key]?.s("kind")
        val at = scoped.indexOfFirst { it.s("id") == current }
        val next = scoped.getOrNull(at + 1)
        if (next == null) marks.remove(key) else marks[key] = JsonObject().apply { addProperty("key", key); addProperty("kind", next.s("id")); addProperty("text", text); page?.let { addProperty("page", it) } }
    }
    val toneOfKind = remember(scoped) { scoped.associate { it.s("id") to it.s("tone") } }
    val save: () -> Unit = {
        if (!saving) { saving = true
            scope.launch {
                val words = if (isMatn) t.a("matn").sumOf { it.a("words").size } else { val from = span.i("from")!!; val to = span.i("to")!!; // A page of it that was never opened, and no network to bring it: its words are counted in the book the phone has.
                    runCatching { ((t.i("page") ?: 1)..(t.i("lastPage") ?: t.i("page") ?: 1)).flatMap { wordsOf(MushafStore.load(context, it)) }.count { codeOf(it.key!!) in from..to } }.getOrElse { if (it is CancellationException) throw it; wordsBetween(withContext(Dispatchers.IO) { Finder.book(context) }, from, to) } }
                drop()
                val list = JsonArray().apply { marks.values.forEach { add(it) } }
                try {
                    if (t.b("home")) Api.command("homeCheck", JsonArray().apply { add(JsonObject().apply { addProperty("studentId", t.s("studentId")); addProperty("by", t.s("by")); add("span", span); add("marks", JsonObject().apply { marks.values.groupBy { it.s("kind") }.forEach { (k, v) -> addProperty(k, v.size) } }); addProperty("words", words) }) })
                    else Api.command("recite", JsonArray().apply { add(JsonObject().apply { addProperty("studentId", t.s("studentId")); addProperty("type", t.s("portionType")); t.s("kind")?.let { addProperty("kind", it) }; if (t.b("far")) addProperty("far", true); add("span", span); add("marks", list); addProperty("words", words); addProperty("seconds", ((System.currentTimeMillis() - began) / 1000).toInt()); if (note.isNotBlank()) addProperty("note", note); addProperty("by", t.s("by")) }) })
                    toast(if (marks.isEmpty()) "حُفظ التسميع بلا علامة، ما شاء الله" else "حُفظ التسميع")
                    close()
                } catch (e: ApiError) { toast(e.message ?: ""); saving = false; if (e.code == "queued") close() else keep() }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(listOfNotNull(t.s("studentName"), t.s("label")).joinToString(" · "), end = { if (marks.isNotEmpty()) Words(marksSaid(marks.size), Modifier.clip(CircleShape).background(airs(p).soft).heightIn(min = 44.dp).padding(horizontal = 13.dp, vertical = 11.dp), color = p.head, style = plex(14, 22, FontWeight.SemiBold), softWrap = false) }, onBack = leave)
        if (isMatn) {
            FlowRowMatn(t.a("matn"), marks, toneOfKind) { key, text -> toggle(key, text, null) }
        } else {
            val first = t.i("page") ?: 1; val last = t.i("lastPage") ?: first
            val pager = rememberPagerState { last - first + 1 }
            val from = span.i("from")!!; val to = span.i("to")!!
            val mark: (String) -> WordMark? = { key -> WordMark(toneOfKind[marks[key]?.s("kind")], false, false, codeOf(key) in from..to) }
            HorizontalPager(pager, Modifier.weight(1f), key = { it }) { index ->
                PageView(first + index, mark, { word, page -> val key = word.key; if (key != null && key.count { it == ':' } == 2 && codeOf(key) in from..to) toggle(key, word.text ?: "", page.number) })
            }
        }
        Foot(null) {
            if (scoped.isNotEmpty()) FlowRow(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)) {
                Words(if (girlHears(t)) "المسي الكلمة لتعليمها" else "المس الكلمة لتعليمها", color = p.muted, style = plex(14, 22, FontWeight.Medium))
                scoped.forEach { k -> Row(Modifier.semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(14.dp, 4.dp).clip(CircleShape).background(markOf(p, k.s("tone")))); Spacer(Modifier.width(6.dp)); Words(k.s("label") ?: "", color = p.head, style = plex(14, 22, FontWeight.Medium)) } }
            }
            Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // The note is a touch away, and a dot says that it was written.
                if (!t.b("home")) { Box(Modifier.semantics { role = Role.Button; contentDescription = if (note.isBlank()) "ملاحظة (اختياري)" else "الملاحظة: $note" }.clip(CircleShape).background(airs(p).soft).pressable { writing = true }.size(56.dp), Alignment.Center) { Icon(iconOf("edit"), null, tint = p.accent, modifier = Modifier.size(22.dp)); if (note.isNotBlank()) Box(Modifier.align(Alignment.TopEnd).padding(top = 13.dp, end = 13.dp).size(9.dp).clip(CircleShape).background(Brand.green)) }; Spacer(Modifier.width(10.dp)) }
                FootButton(if (saving) "لحظة…" else heardWith(marks.size), "check", !saving, Modifier.weight(1f), save)
            }
        }
    }
    if (writing) NoteSheet(note, { writing = false }) { note = it }
}
/** How many words there are from one ayah to another, in the book of all the ayahs. */
internal fun wordsBetween(book: List<List<String>>, from: Int, to: Int): Int { val a = Games.lineOf(from).coerceIn(0, book.size); return book.subList(a, (Games.lineOf(to) + 1).coerceIn(a, book.size)).sumOf { it.size } }
/** A recitation that was marked and is not saved, as the phone keeps it: for half a day, and only for the same portion of the same student. */
internal object Drafts {
    private const val LASTS = 12 * 3600_000L
    fun placeOf(t: JsonObject): String = "recite:${t.s("studentId")}:${t.s("portionType")}:${t.o("span")}"
    fun write(marks: Collection<JsonObject>, note: String, now: Long): String = JsonObject().apply { add("marks", JsonArray().apply { marks.forEach { add(it) } }); addProperty("note", note); addProperty("at", now) }.toString()
    fun read(text: String?, now: Long): JsonObject? = text?.let { runCatching { JsonParser.parseString(it).asJsonObject }.getOrNull() }?.takeIf { now - (it.d("at") ?: 0.0).toLong() in 0L..LASTS }
}
/** Whoever hears him in the house may be his mother; of the staff nothing tells, and they are spoken to as the site does. */
private fun girlHears(t: JsonObject) = t.b("home") && t.s("by") == "الأم"
/** A word on this recitation, for the report. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun NoteSheet(note: String, close: () -> Unit, set: (String) -> Unit) {
    val p = LocalPalette.current; val air = airs(p); val style = plex(16, 27); val focus = remember { FocusRequester() }
    ModalBottomSheet(close, containerColor = air.page) {
        Column(Modifier.fillMaxWidth().imePadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            Head("ملاحظةٌ على التسميع", "تصل مع التقرير، وليست لازمة", 0.dp)
            BasicTextField(note, { set(it.take(600)) }, Modifier.padding(top = 12.dp).fillMaxWidth().focusRequester(focus).semantics { contentDescription = "نصّ الملاحظة" }, textStyle = style.copy(color = p.head, textAlign = TextAlign.Start), minLines = 3, cursorBrush = SolidColor(p.accent)) { field -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(air.soft).padding(horizontal = 16.dp, vertical = 12.dp)) { if (note.isEmpty()) Words("اكتب ما تلاحظه…", Modifier.clearAndSetSemantics { }, color = p.muted, style = style); field() } }
            SoftButton("تمّ", Modifier.padding(top = 14.dp), "check") { close() }
        }
    }
    LaunchedEffect(Unit) { delay(300); runCatching { focus.requestFocus() } }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun ColumnScope.FlowRowMatn(lines: List<JsonObject>, marks: Map<String, JsonObject>, tones: Map<String?, String?>, onTap: (String, String) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        lines.forEach { line ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.a("words").forEach { w ->
                    val key = w.s("key")!!
                    val tone = marks[key]?.s("kind")?.let { tones[it] }
                    val line = markOf(p, tone); Text(w.s("text") ?: "", Modifier.pressable { onTap(key, w.s("text") ?: "") }.drawBehind { if (tone != null) drawRoundRect(line, Offset(2.dp.toPx(), size.height - 4.dp.toPx()), Size(size.width - 4.dp.toPx(), 4.dp.toPx()), CornerRadius(2.dp.toPx())) }.heightIn(min = 44.dp).padding(horizontal = 4.dp), fontFamily = Hafs, fontSize = 24.sp, lineHeight = 44.sp, color = p.head)
                }
            }
        }
    }
}
