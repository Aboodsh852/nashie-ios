package org.alerteqaa.nashie

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick as onTouch
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.random.Random

/*
 * «تحدّي الوِرد»: five questions from his own portion, on the phone alone. An ayah is always whole, in its order and in its
 * page's own letters, with its number at its end; the place that is open in it is a dotted box and never a cut. A wrong
 * touch shakes and says nothing harsh. No marks, no stars, no clock and no sound.
 */

/** Where a challenge may come from: today's portion, the review, or a passage he picks. */
class Source(val kind: String, val name: String, val passage: IntRange)
fun sourcesIn(asked: JsonObject?): List<Source> = asked?.a("list")?.mapNotNull { s -> val from = s.i("from"); val to = s.i("to"); if (from == null || to == null) null else Source(s.s("kind") ?: "", s.s("name") ?: passageName(from, to), from..to) } ?: emptyList()
/** With what the day requires, as the sky says it; a matn is no passage of the mushaf, and is left out. */
fun challengeRoute(steps: JsonObject?): Route {
    val main = steps?.o("primary")?.o("action"); val list = JsonArray()
    fun add(kind: String, name: String?, passage: IntRange) = list.add(JsonObject().apply { addProperty("kind", kind); if (name != null) addProperty("name", name); addProperty("from", passage.first); addProperty("to", passage.last) })
    steps?.a("items")?.forEach { item -> passageIn(item.s("title"))?.let { add(item.s("kind") ?: "", item.s("title"), it) } }
    if (list.size() == 0) { val from = main?.i("from"); val to = main?.i("to"); if (from != null && to != null) add("", main?.s("label"), from..to) else passageIn(steps?.s("title"))?.let { add("", steps?.s("title"), it) } }
    return Route("challenge", "تحدّي الوِرد", native = JsonObject().apply { add("list", list) }, kind = "challenge")
}

@Stable internal class Game(val quests: List<Quest>, val loaded: Loaded, val again: Boolean = false) {
    var at by mutableIntStateOf(0)
    val hard = mutableStateListOf<Quest>()
    val over: Boolean get() = at >= quests.size
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ChallengeScreen(asked: JsonObject?) {
    val nav = LocalNav.current; val context = LocalContext.current; val scope = rememberCoroutineScope(); val p = LocalPalette.current
    val girl = LocalShell.current?.b("girl") == true
    val sources = remember(asked) { sourcesIn(asked) }
    val random = remember(asked) { asked?.i("seed")?.let { Random(it) } ?: Random.Default }
    var passage by remember { mutableStateOf(sources.firstOrNull()?.passage) }
    var picking by remember { mutableStateOf(passage == null) }
    var choosing by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var game by remember { mutableStateOf<Game?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(passage, round) {
        val span = passage ?: return@LaunchedEffect
        game = null; failed = false
        try {
            val book = withContext(Dispatchers.IO) { Finder.book(context) }; val twins = withContext(Dispatchers.IO) { Twins.of(context) }
            val loaded = loadPassage(context, span, book, random)
            game = Game(withContext(Dispatchers.Default) { Games(loaded.verses, book, twins, random).five() }, loaded)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true }
    }
    val close: () -> Unit = { nav.pop() }
    val now = game; val span = passage
    val name = sources.firstOrNull { it.passage == span }?.name ?: span?.let { passageName(it.first, it.last) } ?: ""
    // All five finished are a reading of the portion, for the week's bead.
    LaunchedEffect(now, now?.over) { if (now != null && now.over && !now.again && now.quests.size >= 5) ReadDays.add(context) }
    SkyHost { room ->
        when {
            failed -> Bare(room, "تعذّر فتح الصفحة", "يلزمها اتصالٌ بالشبكة في المرّة الأولى.", Act(if (girl) "حاولي مرّةً أخرى" else "حاول مرّةً أخرى", "again") { round++ }, null, close)
            now == null -> Waiting(room, close)
            now.quests.isEmpty() -> Bare(room, "هذا المقطع قصير", if (girl) "اختاري مقطعاً أطول منه." else "اختر مقطعاً أطول منه.", Act(if (girl) "اختاري المقطع" else "اختر المقطع", "passage") { picking = true }, null, close)
            now.over -> Ended(room, girl, now, name, close, other = { choosing = true }) {
                if (now.hard.isEmpty()) round++
                else scope.launch { val book = Finder.book(context); val twins = Twins.of(context); val hard = now.hard.toList(); game = Game(withContext(Dispatchers.Default) { Games(now.loaded.verses, book, twins, random).again(hard) }, now.loaded, again = true) }
            }
            else -> Playing(room, girl, now, close) { choosing = true }
        }
    }
    if (choosing) ModalBottomSheet({ choosing = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 26.dp)) {
            Words(if (girl) "من أين تريدين التحدّي؟" else "من أين تريد التحدّي؟", color = p.head, style = plex(20, 30, FontWeight.Bold))
            sources.forEach { source -> OpenLine("book", source.name, source.kind.ifBlank { "مقرّر اليوم" }) { choosing = false; if (passage == source.passage) round++ else passage = source.passage } }
            OpenLine("search", "مقطعٌ آخر", if (girl) "تختارين سورته وآياته" else "تختار سورته وآياته") { choosing = false; picking = true }
        }
    }
    if (picking) SpanSheet(remember { JsonParser.parseString(if (girl) """{"title":"اختاري المقطع","submitLabel":"ابدئي التحدّي"}""" else """{"title":"اختر المقطع","submitLabel":"ابدأ التحدّي"}""").asJsonObject }, { picking = false; if (passage == null) nav.pop() }) { _, surah, ayahs ->
        picking = false; val next = surah * 1000 + ayahs.first..surah * 1000 + ayahs.last
        if (passage == next) round++ else passage = next
    }
}

/** A sky with a few words on it: what went wrong, and the way on. */
@Composable private fun Bare(room: Room, title: String, line: String, act: Act, quiet: Quiet?, close: () -> Unit) {
    val crest = maxOf(room.top + 337.dp, room.height * 0.5f); val floor = crest - room.lift
    SkyPage("challenge-bare", room, crest, act, quiet, sky = { entrance ->
        ToolTop(room, "تحدّي الوِرد", close)
        Rings(room.box / 2, floor - 58.dp); Light(room.box / 2, floor - 130.dp, 150.dp, 0.5f, entrance)
        Rug(188.dp, at(room.box / 2 - 94.dp, floor - 78.dp)); Cut("mushaf-stand", at(room.box / 2 - 70.dp, floor - 165.dp).size(140.dp, 113.dp))
        Column(Modifier.align(Alignment.TopCenter).padding(top = room.top + 72.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) { Words(title, color = Color.White, style = plex(26, 38, FontWeight.Bold), textAlign = TextAlign.Center); Words(line, color = SkySecond, style = plex(16, 26, FontWeight.Medium), textAlign = TextAlign.Center) }
    }) { }
}
@Composable private fun Waiting(room: Room, close: () -> Unit) {
    SkyOver(room, room.top + 159.dp, room.depth, { ToolTop(room, "تحدّي الوِرد", close) }) { CircularProgressIndicator(Modifier.align(Alignment.Center).size(30.dp), color = LocalPalette.current.accent, strokeWidth = 2.dp) }
}

/* ——— A question ——— */
@Composable private fun Playing(room: Room, girl: Boolean, game: Game, close: () -> Unit, other: () -> Unit) {
    val ruler = rememberRuler(); val quest = game.quests[game.at.coerceAtMost(game.quests.lastIndex)]
    val title = when (quest.kind) { Kind.ORDER -> if (girl) "رتّبي الآية" else "رتّب الآية"; Kind.FILL -> if (girl) "أكملي الآية" else "أكمل الآية"; Kind.NEXT -> "ما التالية؟" }
    // What is said to whoever listens to the screen; what is seen needs no words.
    var heard by remember { mutableStateOf("") }
    // On a small phone the sky gives the ayah some of its height.
    val over = room.top + if (room.small) 56.dp else 65.dp
    SkyOver(room, over + ruler.line(30, 42) + ruler.line(15, 24) + if (room.small) 18.dp else 28.dp, room.depth, {
        SkyTool("close", "إغلاق", Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp, start = 18.dp), close)
        Five(game.at, game.quests.size, Modifier.align(Alignment.TopCenter).padding(top = room.top + 7.dp).height(44.dp))
        if (!game.again) SkyTool("passage", if (girl) "اختاري مقطعاً آخر" else "اختر مقطعاً آخر", Modifier.align(Alignment.TopEnd).padding(top = room.top + 7.dp, end = 18.dp), other)
        Column(Modifier.align(Alignment.TopCenter).padding(top = over).semantics(mergeDescendants = true) { heading(); liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Words(title, color = Color.White, style = plex(30, 42, FontWeight.Bold)); Words(quest.verse.place, color = SkySecond, style = plex(15, 24, FontWeight.Medium))
        }
    }) {
        Crossfade(game.at, Modifier.fillMaxSize(), tween(200), label = "question") { at ->
            val here = game.quests.getOrNull(at) ?: return@Crossfade
            val done: (Boolean) -> Unit = { hard -> if (game.at == at) { if (hard) game.hard.add(here); game.at = at + 1 } }
            when (here) { is OrderQuest -> OrderPlay(here, room, game.loaded, girl, { heard = it }, done); is FillQuest -> FillPlay(here, room, game.loaded, girl, { heard = it }, done); is NextQuest -> NextPlay(here, room, game.loaded, girl, { heard = it }, done) }
        }
        Box(Modifier.align(Alignment.BottomCenter).size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = heard })
    }
}
/** Five beads: done, now, and still to come. */
@Composable private fun Five(at: Int, of: Int, modifier: Modifier) {
    Row(modifier.clearAndSetSemantics { contentDescription = if (at < of) "السؤال ${(at + 1).ar()} من ${of.ar()}" else "تمّت الأسئلة" }.drawBehind { drawLine(Color.White.copy(alpha = 0.3f), Offset(6.dp.toPx(), size.height / 2), Offset(size.width - 6.dp.toPx(), size.height / 2), 2.dp.toPx()) }, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(of) { i -> Box(Modifier.size(14.dp).drawBehind { if (i == at) drawCircle(Color.White.copy(alpha = 0.22f), 12.dp.toPx()); drawCircle(if (i < at) Brand.green else if (i == at) Color.White else Brand.blue300) }) }
    }
}

/** What stands in the line of an ayah: a word in its place, the place that is open for one, or the ayah's number. */
private class Bit(val token: Token?, val place: Int, val now: Boolean = false, val ringed: Boolean = false, val unseen: Boolean = false)
private const val END = -1
/** The size of the letters, the line they stand in, and how many lines are still pleasant at that size. */
private val SIZES = listOf(Triple(40, 84, 2), Triple(36, 77, 3), Triple(31, 68, 5), Triple(27, 57, Int.MAX_VALUE), Triple(27, 51, Int.MAX_VALUE), Triple(24, 45, Int.MAX_VALUE), Triple(22, 41, Int.MAX_VALUE))
private fun shown(token: Token, page: Page): String = if (page.own) token.glyph else token.text
private fun quran(page: Page, size: TextUnit): TextStyle = TextStyle(fontFamily = page.font, fontSize = size, textDirection = TextDirection.Rtl)
/** What is played with is as large as the room lets it be, whatever the phone's letters are: a size of so many points, and no more. */
private fun Ruler.quran(page: Page, size: Number): TextStyle = quran(page, exact(size))
/** The ayah's number never stands on a line of its own: it goes with the last word, whichever line that is on. */
private fun paired(widths: List<Float>, gap: Float): List<Float> = if (widths.size < 2) widths else widths.dropLast(2) + (widths[widths.size - 2] + gap + widths.last())
/** Whoever listens to the screen hears the ayah to its end before the next question comes. */
@Composable private fun rememberPause(): Long { val context = LocalContext.current; return if (remember { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }) 3L else 1L }

/**
 * An ayah, whole. Its letters are as large as the room lets them be; when they are at their least and it is still too long,
 * it scrolls, with the open place in view. [box]: an open place, at letters of 40.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Ayah(verse: Verse, page: Page, bits: List<Bit>, box: Pair<Float, Float>, modifier: Modifier = Modifier, onPlace: (Int, Rect) -> Unit = { _, _ -> }) {
    val p = LocalPalette.current; val ruler = rememberRuler()
    val widths = remember(verse, page, ruler) { verse.words.map { ruler.wide(shown(it, page), ruler.quran(page, 40)).value } + (if (page.own) ruler.wide(verse.end, ruler.quran(page, 40)).value else 40f) }
    // Of the open places only the one that is asked for is said.
    val said = bits.mapNotNull { bit -> if (bit.place == END) "، آية ${(verse.code % 1000).ar()}" else bit.token?.text ?: if (bit.now) "مكانٌ مفتوح" else null }.joinToString(" ")
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said }, Alignment.Center) {
        val high = if (constraints.hasBoundedHeight) maxHeight else 460.dp
        // Reckoned with every word in its place, so that the letters never change their size under his finger.
        val taken = bits.filter { it.token == null || it.unseen }.map { it.place }.toSet()
        val full = paired(widths.mapIndexed { i, w -> if (i in taken) maxOf(w, box.first) else w }, 8f)
        // Each word is drawn on whole points of the glass, a hair wider than it is reckoned: without this air a line that just fits here would break there, and the ayah's last words fall out of sight.
        val across = maxWidth.value - 8f
        val way = SIZES.firstOrNull { (size, line, most) -> val k = size / 40f; val lines = Games.linesOf(full.map { it * k }, 8 * k, across).last() + 1; lines <= most && line.dp * lines <= high } ?: SIZES.last()
        val k = way.first / 40f; val line = way.second.dp
        val rows = remember(full, k, maxWidth) { Games.linesOf(full.map { it * k }, 8 * k, across) }
        val scroll = rememberScrollState(); val open = bits.firstOrNull { it.now }?.place; val density = LocalDensity.current
        LaunchedEffect(open, rows) { val row = if (open == null) 0 else rows.getOrElse(open) { 0 }; val to = with(density) { (line * (row + 0.5f) - high / 2).roundToPx() }; if (to > 0) scroll.animateScrollTo(to) else if (scroll.value > 0) scroll.animateScrollTo(0) }
        val ground = airs(p).page; val piece: @Composable (Bit) -> Unit = { bit ->
            Box(Modifier.height(line), Alignment.Center) {
                when {
                    bit.place == END -> if (page.own) Text(verse.end, Modifier.wrapContentHeight(unbounded = true), color = p.head, style = ruler.quran(page, way.first), maxLines = 1, softWrap = false) else AyahNumber(verse.code % 1000, (34 * k).dp)
                    bit.token == null || bit.unseen -> OpenPlace(Modifier.size((box.first * k).dp, (box.second * k).dp).onGloballyPositioned { onPlace(bit.place, it.boundsInRoot()) }, bit.now)
                    else -> Text(shown(bit.token, page), Modifier.then(if (bit.ringed) Modifier.border(2.dp, Brand.green, RoundedCornerShape(15.dp)).padding(horizontal = 6.dp) else Modifier).wrapContentHeight(unbounded = true), color = p.head, style = ruler.quran(page, way.first), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                }
            }
        }
        // Too long even so, it slides, and fades where it goes on: half a line is always seen there, for an ayah must never look as if it ended where it does not.
        val long = constraints.hasBoundedHeight && line * (rows.last() + 1) > high; val seen = line * ((high / line - 0.5f).toInt().coerceAtLeast(1) + 0.5f)
        FlowRow(Modifier.fillMaxWidth().then(if (long) Modifier.height(minOf(seen, high)).fading(scroll, ground).verticalScroll(scroll) else Modifier), horizontalArrangement = Arrangement.spacedBy((8 * k).dp, Alignment.CenterHorizontally)) {
            bits.dropLast(2).forEach { piece(it) }
            Row(horizontalArrangement = Arrangement.spacedBy((8 * k).dp)) { bits.takeLast(2).forEach { piece(it) } }
        }
    }
}
private fun Modifier.fading(scroll: ScrollState, ground: Color): Modifier = drawWithContent {
    drawContent(); val high = 26.dp.toPx(); val clear = ground.copy(alpha = 0f)
    if (scroll.canScrollBackward) drawRect(Brush.verticalGradient(listOf(ground, clear), 0f, high), size = Size(size.width, high))
    if (scroll.canScrollForward) drawRect(Brush.verticalGradient(listOf(clear, ground), size.height - high, size.height), Offset(0f, size.height - high), Size(size.width, high))
}
/** A dotted place: the one that waits now in green, the others in blue. */
@Composable private fun OpenPlace(modifier: Modifier, now: Boolean) {
    val soft = airs(LocalPalette.current).greenSoft
    Box(modifier.drawBehind {
        val w = 2.dp.toPx(); val round = CornerRadius(size.height * 0.32f)
        if (now) drawRoundRect(soft, cornerRadius = round)
        drawRoundRect(if (now) Brand.green else Brand.blue300, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), round, Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
    })
}
/** The number that ends an ayah, where the page's own sign could not be had. */
@Composable private fun AyahNumber(number: Int, size: Dp) { val p = LocalPalette.current; val letters = LocalDensity.current.fontScale; Box(Modifier.size(size).border(1.6.dp, p.head, CircleShape), Alignment.Center) { Words(number.ar(), color = p.head, style = plex(13 / letters, 18 / letters, FontWeight.SemiBold)) } }

/** A word on its way from the tray to its place. */
private class Flight(val text: String, val page: Page, val place: Int, val from: Rect, val to: Rect)
@Composable private fun BoxScope.Flying(flight: Flight, origin: Offset, onEnd: () -> Unit) {
    val go = remember(flight) { Animatable(0f) }; val ink = LocalPalette.current.head
    LaunchedEffect(flight) { go.animateTo(1f, tween(280, easing = FastOutSlowInEasing)); onEnd() }
    Text(flight.text, Modifier.align(AbsoluteAlignment.TopLeft).layout { measurable, _ ->
        val word = measurable.measure(Constraints())
        layout(0, 0) { val t = go.value; val a = flight.from.center; val b = flight.to.center; word.place((a.x + (b.x - a.x) * t - origin.x - word.width / 2).roundToInt(), (a.y + (b.y - a.y) * t - origin.y - word.height / 2).roundToInt()) }
    }.clearAndSetSemantics { }, color = ink, style = rememberRuler().quran(flight.page, 38), maxLines = 1, softWrap = false)
}
/**
 * The page of a question: the ayah in the middle of what is left, what is asked, and the choices at the foot where the thumb
 * is. [kept]: the height of all that is offered at first; as it grows less the ayah does not move, and what is asked stands
 * right over what is left.
 */
@Composable private fun Table(ask: String, flight: Flight?, landed: () -> Unit, kept: Dp, ayah: @Composable (Modifier) -> Unit, tray: @Composable () -> Unit) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.boundsInRoot().topLeft }) {
        val tight = maxHeight < 480.dp; val flat = maxHeight < 380.dp
        Column(Modifier.fillMaxSize().then(if (flat) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(start = 20.dp, end = 20.dp, top = if (tight) 40.dp else 56.dp, bottom = (if (tight) 18.dp else 56.dp) + foot), horizontalAlignment = Alignment.CenterHorizontally) {
            // On a phone laid on its side the whole page scrolls instead.
            ayah(if (flat) Modifier.padding(vertical = 14.dp) else Modifier.weight(1f))
            Box(Modifier.widthIn(max = 520.dp).fillMaxWidth(), Alignment.BottomCenter) {
                if (kept > 0.dp) Column(Modifier.fillMaxWidth().clearAndSetSemantics { }.graphicsLayer { alpha = 0f }) { Asked(ask, tight); Spacer(Modifier.height(kept)) }
                Column(Modifier.fillMaxWidth()) { Asked(ask, tight); tray() }
            }
        }
        if (flight != null) Flying(flight, origin, landed)
    }
}
@Composable private fun Asked(ask: String, tight: Boolean) { Words(ask, Modifier.fillMaxWidth().padding(top = if (tight) 4.dp else 8.dp, bottom = if (tight) 8.dp else 18.dp), color = LocalPalette.current.muted, style = plex(16, 26, FontWeight.Medium), textAlign = TextAlign.Center) }
private val GAP = 12.dp
private fun across(count: Int): Int = if (count == 4) 2 else count.coerceIn(1, 3)
/** The height of so many words to choose from, each [high]. */
private fun trayHigh(count: Int, high: Dp): Dp = ((count + across(count) - 1) / across(count)).coerceAtLeast(1).let { rows -> high * rows + GAP * (rows - 1) }
/** The words still to choose from, by their numbers: three in a row at most, all of one width, the last row in the middle. As they go the others close up, and leave no holes. */
@Composable private fun Tray(left: List<Int>, high: Dp, tile: @Composable (Int, Modifier) -> Unit) {
    val still = rememberStill(); val move: AnimationSpec<Dp> = if (still) snap() else tween(240, easing = FastOutSlowInEasing)
    BoxWithConstraints(Modifier.fillMaxWidth().height(trayHigh(left.size, high))) {
        val each = across(left.size); val rows = (left.size + each - 1) / each; val wide = minOf(170.dp, (maxWidth - GAP * (each - 1)) / each); val whole = maxWidth
        left.forEachIndexed { at, i ->
            key(i) {
                val row = at / each; val here = minOf(each, left.size - row * each); val from = (whole - wide * here - GAP * (here - 1)) / 2
                val x by animateDpAsState(from + (wide + GAP) * (at % each), move, label = "x"); val y by animateDpAsState((high + GAP) * (row - rows + 1), move, label = "y"); val w by animateDpAsState(wide, move, label = "wide")
                // Counted from the foot, which does not move.
                tile(i, Modifier.align(Alignment.BottomStart).offset(x = x, y = y).width(w))
            }
        }
    }
}
/** Three small shakes of the head. */
@Composable private fun rememberShake(times: Int): State<Float> {
    val still = rememberStill(); val x = remember { Animatable(0f) }
    LaunchedEffect(times) { if (times > 0 && !still) x.animateTo(0f, keyframes { durationMillis = 320; 0f at 0; -6f at 50; 6f at 105; -6f at 160; 6f at 215; -4f at 265; 0f at 320 }) }
    return x.asState()
}
/** A word to touch, in the letters of its page. [hint]: it is the one, shown quietly after two that were not. */
@Composable private fun WordTile(token: Token, page: Page, high: Dp, modifier: Modifier, misses: Int, hint: Boolean, gone: Boolean, onPlace: (Rect) -> Unit, onClick: () -> Unit) {
    val p = LocalPalette.current; val air = airs(p); val shake by rememberShake(misses); val ruler = rememberRuler(); val text = shown(token, page)
    BoxWithConstraints(modifier.height(high).onGloballyPositioned { onPlace(it.boundsInRoot()) }.graphicsLayer { translationX = shake * density; alpha = if (gone) 0f else 1f }
        .then(if (gone) Modifier.clearAndSetSemantics { } else Modifier.clearAndSetSemantics { contentDescription = token.text; role = Role.Button; onTouch { onClick(); true } })
        .then(if (p.dark) Modifier else Modifier.glowing(26.dp, *LIFT_DAY)).clip(RoundedCornerShape(26.dp)).background(air.dock).then(if (hint) Modifier.border(2.dp, Brand.green, RoundedCornerShape(26.dp)) else if (p.dark) Modifier.border(1.dp, air.line, RoundedCornerShape(26.dp)) else Modifier).pressable(!gone, onClick), Alignment.Center) {
        val need = remember(text, page, ruler) { ruler.wide(text, ruler.quran(page, 36)) }; val room = maxWidth - 14.dp
        Text(text, Modifier.wrapContentHeight(unbounded = true), color = p.head, style = ruler.quran(page, if (need > room) 36 * (room / need) else 36f), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

/* ——— «رتّب الآية» ——— */
@Composable private fun OrderPlay(quest: OrderQuest, room: Room, loaded: Loaded, girl: Boolean, say: (String) -> Unit, done: (Boolean) -> Unit) {
    val page = loaded.pages.getValue(quest.verse.page); val words = quest.verse.words; val haptic = LocalHapticFeedback.current; val still = rememberStill()
    var placed by remember(quest) { mutableIntStateOf(0) }
    val gone = remember(quest) { mutableStateListOf<Int>() }
    val shakes = remember(quest) { mutableStateMapOf<Int, Int>() }
    var misses by remember(quest) { mutableIntStateOf(0) }
    var hard by remember(quest) { mutableStateOf(false) }
    var flight by remember(quest) { mutableStateOf<Flight?>(null) }
    val slots = remember(quest) { HashMap<Int, Rect>() }; val tiles = remember(quest) { HashMap<Int, Rect>() }
    val want = quest.first + placed; val full = want > words.lastIndex; val pause = rememberPause()
    LaunchedEffect(full) { if (full) { delay(1300 * pause); done(hard) } }
    // Two quick touches are one: the words are still on their way to their places.
    var busy by remember(quest) { mutableStateOf(false) }
    LaunchedEffect(placed) { if (busy) { delay(300); busy = false } }
    val touch: (Int) -> Unit = { i ->
        val word = words[quest.tiles[i]]; val next = words.getOrNull(quest.first + placed)
        if (next != null && !busy && i !in gone) {
            // The same word twice in one ayah is right in either place.
            if (word.plain == next.plain) {
                val from = tiles[i]; val to = slots[quest.first + placed]
                flight = if (still || from == null || to == null) null else Flight(shown(next, page), page, quest.first + placed, from, to)
                gone.add(i); placed++; misses = 0; busy = true
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); say(next.text)
            } else { misses++; shakes[i] = (shakes[i] ?: 0) + 1; if (misses >= 2) hard = true; say(notIt(girl, misses)) }
        }
    }
    val bits = words.mapIndexed { i, word -> if (i < quest.first + placed) Bit(word, i, unseen = flight?.place == i) else Bit(null, i, now = i == want) } + Bit(null, END)
    val ask = if (want == 0) (if (girl) "المسي أوّل كلمة" else "المس أوّل كلمة") else if (girl) "المسي الكلمة التي تليها" else "المس الكلمة التي تليها"
    val high = if (room.height < 700.dp && quest.tiles.size > 3) 72.dp else 92.dp; val left = quest.tiles.indices.filter { it !in gone }
    Table(ask, flight, { flight = null }, trayHigh(quest.tiles.size, high), { modifier -> Ayah(quest.verse, page, bits, 52f to 54f, modifier) { place, rect -> slots[place] = rect } }) {
        val hint = if (misses >= 2 && !full) left.firstOrNull { words[quest.tiles[it]].plain == words[want].plain } else null
        Tray(left, high) { i, modifier -> WordTile(words[quest.tiles[i]], page, high, modifier, shakes[i] ?: 0, hint == i, false, { tiles[i] = it }) { touch(i) } }
    }
}
/** Nothing harsh; and a zero-width sign makes the same words a new saying to a screen reader. */
private fun notIt(girl: Boolean, times: Int): String = (if (girl) "ليست هي، جرّبي غيرها" else "ليست هي، جرّب غيرها") + "\u200B".repeat(times % 2)

/* ——— «أكمل الآية» ——— */
@Composable private fun FillPlay(quest: FillQuest, room: Room, loaded: Loaded, girl: Boolean, say: (String) -> Unit, done: (Boolean) -> Unit) {
    val page = loaded.pages.getValue(quest.verse.page); val haptic = LocalHapticFeedback.current; val still = rememberStill(); val right = quest.verse.words[quest.gap]
    var filled by remember(quest) { mutableStateOf(false) }
    val tried = remember(quest) { mutableStateMapOf<Int, Int>() }
    var misses by remember(quest) { mutableIntStateOf(0) }
    var flight by remember(quest) { mutableStateOf<Flight?>(null) }
    val slot = remember(quest) { arrayOfNulls<Rect>(1) }; val tiles = remember(quest) { HashMap<Int, Rect>() }
    val hard = misses >= 2; val pause = rememberPause()
    LaunchedEffect(filled) { if (filled) { delay((if (hard) 2200 else 1300) * pause); done(hard) } }
    val touch: (Int) -> Unit = { i ->
        if (!filled) {
            if (i == quest.right) {
                val from = tiles[i]; val to = slot[0]
                flight = if (still || from == null || to == null) null else Flight(shown(right, page), page, quest.gap, from, to)
                filled = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); say(right.text)
            } else { misses++; tried[i] = (tried[i] ?: 0) + 1; if (misses >= 2) { filled = true; say("هي: ${right.text}") } else say(notIt(girl, misses)) }
        }
    }
    val bits = quest.verse.words.mapIndexed { i, word -> if (i != quest.gap) Bit(word, i) else if (filled) Bit(word, i, ringed = hard, unseen = flight != null) else Bit(null, i, now = true) } + Bit(null, END)
    Table("أيّ كلمةٍ مكانها؟", flight, { flight = null }, 0.dp, { modifier -> Ayah(quest.verse, page, bits, 108f to 57f, modifier) { _, rect -> slot[0] = rect } }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            quest.choices.forEachIndexed { i, choice -> WordTile(choice.token, loaded.pages.getValue(choice.page), 92.dp, Modifier.weight(1f), tried[i] ?: 0, hard && i == quest.right, filled && !hard && i == quest.right, { tiles[i] = it }) { touch(i) } }
        }
    }
}

/* ——— «ما التالية؟» ——— */
@Composable private fun NextPlay(quest: NextQuest, room: Room, loaded: Loaded, girl: Boolean, say: (String) -> Unit, done: (Boolean) -> Unit) {
    val page = loaded.pages.getValue(quest.verse.page); val haptic = LocalHapticFeedback.current
    var found by remember(quest) { mutableStateOf(false) }
    val tried = remember(quest) { mutableStateMapOf<Int, Int>() }
    var misses by remember(quest) { mutableIntStateOf(0) }
    val hard = misses >= 2; val pause = rememberPause()
    LaunchedEffect(found) { if (found) { delay((if (hard) 2200 else 1300) * pause); done(hard) } }
    Table("أيّ آيةٍ بعدها؟", null, { }, 0.dp, { modifier -> Ayah(quest.verse, page, quest.verse.words.mapIndexed { i, word -> Bit(word, i) } + Bit(null, END), 52f to 54f, modifier) }) {
        val small = room.height < 700.dp
        Column(verticalArrangement = Arrangement.spacedBy(if (small) 8.dp else GAP)) { quest.choices.forEachIndexed { i, verse ->
            Beginning(verse, loaded.pages.getValue(verse.page), if (small) 56.dp else 64.dp, tried[i] ?: 0, found && i == quest.right) {
                if (!found) {
                    if (i == quest.right) { found = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); say("نعم، هي") }
                    else { misses++; tried[i] = (tried[i] ?: 0) + 1; if (misses >= 2) { found = true; say("هي: ${quest.choices[quest.right].words.take(4).joinToString(" ") { it.text }}") } else say(notIt(girl, misses)) }
                }
            }
        } }
    }
}
/** The beginning of an ayah, with the dots that say it goes on; a short one is written whole, with its number. */
@Composable private fun Beginning(verse: Verse, page: Page, high: Dp, misses: Int, right: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current; val air = airs(p); val shake by rememberShake(misses); val ruler = rememberRuler()
    val whole = verse.words.size <= 5; val words = if (whole) verse.words else verse.words.take(4)
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = high).graphicsLayer { translationX = shake * density }
        .clearAndSetSemantics { contentDescription = words.joinToString(" ") { it.text } + if (whole) "" else "…"; role = Role.Button; onTouch { onClick(); true } }
        .then(if (p.dark) Modifier else Modifier.glowing(22.dp, *LIFT_DAY)).clip(RoundedCornerShape(22.dp)).background(if (right) air.greenSoft else air.dock).then(if (right) Modifier.border(2.dp, Brand.green, RoundedCornerShape(22.dp)) else if (p.dark) Modifier.border(1.dp, air.line, RoundedCornerShape(22.dp)) else Modifier).pressable(onClick = onClick).padding(horizontal = 14.dp), Alignment.Center) {
        val need = remember(verse, page, ruler) { words.fold(0.dp) { sum, w -> sum + ruler.wide(shown(w, page), ruler.quran(page, 27)) + 6.dp } + 34.dp }
        val size = if (need > maxWidth) 27 * (maxWidth / need) else 27f
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            words.forEach { Text(shown(it, page), Modifier.wrapContentHeight(unbounded = true), color = p.head, style = ruler.quran(page, size), maxLines = 1, softWrap = false) }
            if (!whole) Words("…", color = p.muted, style = plex(18, 26, FontWeight.Medium)) else if (page.own) Text(verse.end, Modifier.wrapContentHeight(unbounded = true), color = p.head, style = ruler.quran(page, size), maxLines = 1, softWrap = false) else AyahNumber(verse.code % 1000, 26.dp)
        }
    }
}

/* ——— The end: calm ——— */
fun finishedSaid(count: Int, girl: Boolean): String = (if (girl) "أتممتِ " else "أتممتَ ") + when (count) { 1 -> "سؤالاً واحداً"; 2 -> "سؤالين"; 3 -> "ثلاثة"; 4 -> "أربعة"; 5 -> "خمسة"; else -> count.ar() }
fun againSaid(count: Int, girl: Boolean): String = if (count == 2) (if (girl) "أعيديهما مرّةً" else "أعدهما مرّةً") else if (girl) "أعيديها مرّةً" else "أعدها مرّةً"
fun needSaid(count: Int): String = when (count) { 1 -> "آيةٌ تحتاج مرّةً أخرى"; 2 -> "آيتان تحتاجان مرّةً أخرى"; else -> "${count.ar()} آياتٍ تحتاج مرّةً أخرى" }

@Composable private fun Ended(room: Room, girl: Boolean, game: Game, name: String, close: () -> Unit, other: () -> Unit, more: () -> Unit) {
    val p = LocalPalette.current; val ruler = rememberRuler()
    val hard = game.hard.map { it.verse }.distinctBy { it.code }
    val words = ruler.line(34, 48) + ruler.high("من $name", plex(16, 26, FontWeight.Medium), room.box - 48.dp); val foot = room.top + 81.dp + words
    // His figure as large as the drawing has it, and smaller where the screen is short; with no room for it the words stand alone.
    val crest = maxOf(room.height * 0.59f, foot + 60.dp)
    val figure = minOf(160.dp, (crest - 69.dp - room.lift - foot - 8.dp) * (169.2f / 234f)).let { if (it < 76.dp) 0.dp else it }
    SkyPage("challenge-end", room, crest, if (hard.isEmpty()) Act("تحدٍّ آخر", "shuffle", go = more) else Act(againSaid(hard.size, girl), "repeat", go = more), Quiet(if (girl) "انتهيتِ" else "انتهيت", go = close), sky = { entrance ->
        val middle = room.box / 2; val floor = crest - room.lift
        SkyTool("close", "إغلاق", Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp, start = 18.dp), close)
        Five(game.quests.size, game.quests.size, Modifier.align(Alignment.TopCenter).padding(top = room.top + 7.dp).height(44.dp))
        if (figure > 0.dp) {
            Rings(middle, floor - 70.dp); Light(middle, floor - 150.dp, 190.dp, 0.62f, entrance)
            Box(Modifier.fillMaxSize().risen({ entrance.scene.value }, 16.dp)) { Rug(figure * 1.4f, at(middle - figure * 0.7f, floor - 70.dp - figure * 0.14f)); Cut(Arts.named("student-boy", girl), at(middle - figure / 2, floor - 69.dp - figure * (234f / 169.2f)).size(figure, figure * (234f / 169.2f))) }
        }
        Column(Modifier.align(Alignment.TopCenter).padding(top = room.top + 81.dp, start = 24.dp, end = 24.dp).semantics(mergeDescendants = true) { heading(); liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Words(finishedSaid(game.quests.size, girl), color = Color.White, style = plex(34, 48, FontWeight.Bold), textAlign = TextAlign.Center); Words("من $name", color = SkySecond, style = plex(16, 26, FontWeight.Medium), textAlign = TextAlign.Center)
        }
    }) {
        if (hard.isNotEmpty()) {
            Words(needSaid(hard.size), Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp).semantics { heading() }, color = p.head, style = plex(18, 28, FontWeight.Bold), textAlign = TextAlign.Center)
            hard.forEach { verse ->
                Words(verse.place, Modifier.fillMaxWidth().padding(top = 6.dp), color = p.muted, style = plex(14, 22, FontWeight.Medium), textAlign = TextAlign.Center)
                WholeAyah(verse, game.loaded.pages.getValue(verse.page))
            }
        }
        QuietTouch("مقطعٌ آخر", Modifier.padding(top = 18.dp), other)
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun WholeAyah(verse: Verse, page: Page) {
    val p = LocalPalette.current; val ruler = rememberRuler(); val line = 52.dp; val number: @Composable () -> Unit = { Box(Modifier.height(line), Alignment.Center) { if (page.own) Text(verse.end, Modifier.wrapContentHeight(unbounded = true), color = p.head, style = ruler.quran(page, 28), maxLines = 1, softWrap = false) else AyahNumber(verse.code % 1000, 26.dp) } }
    val word: @Composable (Token) -> Unit = { Box(Modifier.height(line), Alignment.Center) { Text(shown(it, page), Modifier.wrapContentHeight(unbounded = true), color = p.head, style = ruler.quran(page, 28), maxLines = 1, softWrap = false) } }
    FlowRow(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = verse.words.joinToString(" ") { it.text } }, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        verse.words.dropLast(1).forEach { word(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { word(verse.words.last()); number() }
    }
}
