package org.alerteqaa.nashie

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick as onTap
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * «بستاني»: his garden, as it is (RealGarden.kt): a tree for every juz he keeps, the oldest far off and the newest near; the one
 * that is growing says how much of it is held, and what comes next waits as seeds. Here is where each of them stands, and the
 * page under them. The garden in three dimensions opens from «تجوّل في البستان» (Garden3d.kt).
 */

/** One tree in its place: the [i]-th juz kept, its foot at [x] and [y], how high a whole one is there, and in which row, the farthest first. */
internal class Stand(val i: Int, val x: Float, val y: Float, val high: Float, val row: Int)
/** How many stand in each row, the farthest first; the front one is thinned as they grow in number, for the trees there are large. */
internal fun gardenRows(n: Int): List<Int> {
    if (n <= 3) return listOf(n)
    if (n <= 7) { val front = minOf(3, n - n / 2); return listOf(n - front, front) }
    if (n <= 14) { val a = (n * 0.4f).roundToInt(); val b = (n * 0.33f).roundToInt(); return listOf(a, b, n - a - b) }
    val a = (n * 0.36f).roundToInt(); val b = (n * 0.29f).roundToInt(); val front = minOf(4, n - a - b - (n * 0.21f).roundToInt()); return listOf(a, b, n - a - b - front, front)
}
private val FEET = listOf(listOf(0.80f), listOf(0.545f, 0.86f), listOf(0.52f, 0.67f, 0.87f), listOf(0.47f, 0.57f, 0.70f, 0.88f))
/** Against the design's own scene: how large everything in one of this size is. */
internal fun gardenScale(w: Float, h: Float): Float = minOf(h / 548f, w / 390f)
/** Where each tree stands in a scene of [w] by [h]: always the same for the same number, none cut by an edge. */
internal fun gardenPlaces(n: Int, w: Float, h: Float): List<Stand> {
    if (n <= 0) return emptyList()
    val rows = gardenRows(n); val m = rows.size; val feet = FEET[m - 1]; val k = gardenScale(w, h); val front = (if (n <= 2) 196f else if (n == 3) 150f else if (n <= 7) 166f else if (n <= 14) 136f else 112f) * k; val out = mutableListOf<Stand>(); var i = 0
    rows.forEachIndexed { r, count ->
        val far = if (m == 1) 1f else if (m == 2) 0.68f + 0.32f * r else 0.5f + 0.5f * r / (m - 1); val pad = front * far * 0.5f / w + 0.012f; val left = if (r == m - 1) maxOf(pad, 0.17f) else pad; val span = 1f - left - pad
        repeat(count) { q ->
            val edge = q == 0 || q == count - 1; val x = w * (1f - pad - span * if (count == 1) 0.5f else q / (count - 1f)) + ((i * 37) % 11 - 5) * (if (edge) 0.3f else 1.2f) * k
            out += Stand(i, x, h * feet[r] + ((i * 53) % 9 - 4) * 2.2f * far * k, front * far * (1f - ((i * 29) % 5) * 0.025f), r); i++
        }
    }
    return out
}
/** «الجزء ٢٧ · نخلة»; the one that grows: «الجزء ٢٦ · ٤٧٪». */
internal fun treeTag(i: Int, juz: Int, part: Float): String = "الجزء ${(30 - i).ar()} · ${if (i < juz) speciesName(30 - i) else "${(part * 100).roundToInt().ar()}٪"}"

/** The crescent and the stars are in the garden's sky by night alone: by day it is said that he has them. */
internal fun byNight(decor: Set<String>, girl: Boolean, night: Boolean): String? {
    val names = listOfNotNull(if ("moon" in decor) "هلالٌ في السماء" else null, if ("stars" in decor) "سماءٌ مرصّعة" else null)
    if (night || names.isEmpty()) return null
    val see = if (names.size == 2) (if (girl) "ترينهما" else "تراهما") else if ("moon" in decor) (if (girl) "ترينه" else "تراه") else if (girl) "ترينها" else "تراها"
    return names.joinToString("، و") + "، " + see + (if (girl) " في بستانكِ ليلاً" else " في بستانك ليلاً")
}
/** Everything he bought, by the shop's own names, for who hears the garden and does not see it. */
private val SHOP = listOf("flowers" to "أحواض الورد", "lantern" to "فانوسٌ مضيء", "bench" to "مقعدٌ للمراجعة", "birds" to "سربُ عصافير", "palm" to "نخلةٌ باسقة", "fountain" to "نافورة", "stream" to "ساقية ماء", "arch" to "قوسُ الياسمين", "well" to "بئرٌ عذبة", "kite" to "طائرةٌ ورقية", "moon" to "هلالٌ في السماء", "stars" to "سماءٌ مرصّعة")
internal fun boughtSaid(decor: Set<String>, girl: Boolean, night: Boolean): String? {
    val names = SHOP.filter { it.first in decor && (night || it.first != "moon" && it.first != "stars") }.map { it.second } + listOfNotNull(if ("sign" !in decor) null else if (girl) "لوحةٌ باسمكِ" else "لوحةٌ باسمك")
    return if (names.isEmpty()) null else (if (girl) "وفي بستانكِ: " else "وفي بستانك: ") + names.joinToString("، و")
}
/** How many juz this phone last saw in the garden: only what has grown since then comes out of the ground slowly. */
private object SeenGarden {
    fun last(context: Context, who: String): Int = Mine.prefs(context).getInt("garden:$who", -1)
    fun keep(context: Context, who: String, juz: Int) { if (last(context, who) != juz) Mine.prefs(context).edit().putInt("garden:$who", juz).apply() }
}

/** His garden as a screen: the scene is the sky, his rank and his tiles are the page. */
@Composable internal fun GardenPage(room: Room, low: Low, garden: JsonObject, gone: Boolean, refreshing: Boolean, onRefresh: () -> Unit, back: (() -> Unit)?) {
    val nav = LocalNav.current; val run = LocalRunner.current; val p = LocalPalette.current; val context = LocalContext.current; val ruler = rememberRuler(); val book = remember { Gardens.book(context) }
    val life = low.life as? Life.Trees; val juz = life?.whole ?: 0; val part = life?.part ?: 0f; val girl = garden.b("girl"); val decor = remember(garden) { garden.strings("decor").toSet() }; val name = garden.s("name") ?: ""
    val say = plex(26, 36, FontWeight.Bold); val second = plex(15, 24, FontWeight.Medium); val under = if (gone) AWAY else low.line
    val wordsFoot = maxOf(room.top + 7.dp + ruler.line(15, 24) + ruler.high(low.say ?: "", say, room.beside()) + 6.dp + if (under != null) ruler.high(under, second, room.width - 48.dp - if (gone) 24.dp else 0.dp) else 0.dp, room.top + 90.dp)
    // 65% of the screen, words and all; the scene is let down as far as the words need the deep of the sky, and lower only when they are large.
    val n = juz + if (part > 0f) 1 else 0; val wide = room.width.value
    val (high, down) = remember(wordsFoot, room.height, wide, n, part, juz, book) { gardenRoom(wordsFoot.value, minOf(room.height.value * 0.65f, if (room.wide) 900f else 560f), wide) { h -> minOf(gardenPlaces(n, wide, h).minOfOrNull { it.y - book.highOf(it, juz, part) - if (it.i < juz) 0f else 32f } ?: h, h * 0.29f) } }
    val places = remember(n, wide, high) { gardenPlaces(n, wide, high) }; val crest = (high + down).dp; val more = room.depth.value + 8f; val density = LocalDensity.current.density
    val scene = remember(juz, part, decor, p.dark, name, wide, high, down, more, density) { SceneOf(juz, part, decor, p.dark, name, wide, high, down, more, denseOf(context, density, wide, high + down + more)) }
    // The whole garden comes up once; later only what is new since it was last seen, slowly.
    var before by remember(name) { mutableIntStateOf(SeenGarden.last(context, name)) }; val fresh = if (before in 0 until juz) before else null
    val shade = if (p.dark) 0f else skyShade(groundShare(wordsFoot.value - down, wide, high))
    var picked by remember(juz) { mutableIntStateOf(-1) }; var there by remember { mutableStateOf(Gardens.kept(scene) != null) }
    val act = low.seam?.let { d -> Act(d.label, d.icon) { run.perform(d.action) } }
    SkyPage("garden", room, crest, act, null, low.name, refreshing = refreshing, onRefresh = onRefresh, full = true, sky = { entrance ->
        RealGarden(scene, Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = listOfNotNull(treesSaid(juz, part).ifEmpty { null }, if (n < 30) "وما بعدها بذورٌ تنتظر" else null, boughtSaid(decor, girl, p.dark)).joinToString("، ") }, fresh) { before = juz; there = true; SeenGarden.keep(context, name, juz) }
        // Behind the words the sky is deeper, and grows light again under them: they are read, and no box is seen.
        if (shade > 0f) Box(Modifier.fillMaxWidth().height(wordsFoot + 60.dp).drawWithCache {
            val foot = wordsFoot.toPx() / size.height; val brush = Brush.verticalGradient(0f to Brand.blueStrong.copy(alpha = shade), foot to Brand.blueStrong.copy(alpha = shade), foot + (1f - foot) * 0.5f to Brand.blueStrong.copy(alpha = shade * 0.4f), 1f to Brand.blueStrong.copy(alpha = 0f))
            onDrawBehind { drawRect(brush) }
        })
        // Each tree is touched, without its shadow, and says which juz it is.
        places.forEach { s ->
            val tall = book.highOf(s, juz, part); val box = maxOf(tall * 0.8f, 40f); val tag = treeTag(s.i, juz, part); val said = if (s.i < juz) tag.replace(" · ", "، ") else "$tag، تنمو الآن"
            val pick = { picked = if (picked == s.i) -1 else s.i }
            key(s.i) { Box(at((s.x - box / 2).dp, (down + s.y - tall).dp).size(box.dp, maxOf(tall, 40f).dp).clearAndSetSemantics { contentDescription = said; role = Role.Button; onTap { pick(); true } }.pressable(onClick = pick)) }
        }
        places.firstOrNull { it.i == juz }?.let { s -> if (there && picked != s.i) SceneTag("${(part * 100).roundToInt().ar()}٪", s.x.dp, (down + s.y - book.highOf(s, juz, part)).dp - 4.dp, room) }
        places.firstOrNull { it.i == picked }?.let { s -> SceneTag(treeTag(s.i, juz, part), s.x.dp, (down + s.y - book.highOf(s, juz, part)).dp - 4.dp, room, spoken = true) }
        Column(Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp, start = 24.dp).risen({ entrance.words.value })) {
            Words(low.name, color = Color.White, style = second); low.say?.let { Words(it, Modifier.width(room.beside()).semantics { heading() }, color = Color.White, style = say) }
            Spacer(Modifier.height(6.dp)); if (gone) Away(Color.White) else under?.let { Words(it, Modifier.width(room.width - 48.dp), color = Color.White, style = second) }
        }
        AccountPill(room)
    }) {
        Spacer(Modifier.height(if (act != null) 20.dp else 26.dp)); Ranked(garden)
        val rows = low.page.filter { it.s("type") == "rows" }.flatMap { it.a("rows") }; val medals = rows.firstOrNull { it.s("id") == "medals" }; val market = rows.firstOrNull { it.s("id") == "market" }
        val tiles = listOfNotNull(medals, market)
        if (tiles.isNotEmpty()) { val lying = room.large
            val tile: @Composable (JsonObject, Modifier) -> Unit = { row, m -> if (row === medals) MedalTile(row, girl, m) else MarketTile(row, garden.s("wallet"), m) }
            if (lying) Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { tiles.forEach { tile(it, Modifier.fillMaxWidth()) } } else Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { tiles.forEach { tile(it, Modifier.weight(1f)) } } }
        // The season and the challenge, and whatever else the server says, before what the phone opens by itself.
        low.page.filter { it.s("type") !in setOf("garden", "rows") }.forEach { b -> Column(Modifier.fillMaxWidth().padding(top = 24.dp)) { Block(b, 0.dp) } }
        byNight(decor, girl, p.dark)?.let { Words(it, Modifier.fillMaxWidth().padding(top = 20.dp), color = p.muted, style = plex(15, 24)) }
        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            // Where the market is shut his fruits are still his, and are told here.
            if (market == null) garden.s("wallet")?.takeIf { it.isNotBlank() }?.let { FactLine(if (girl) "ثماركِ" else "ثمارك", it, false) }
            rows.filter { it !== medals && it !== market }.forEach { PageRow(it, false) }
            remember(low.page) { harvestLine(null, low.page) }?.a("rows")?.forEach { PageRow(it, false) }
            OpenLine("garden", if (girl) "تجوّلي في البستان" else "تجوّل في البستان", "يُدار ويُقرَّب، ولكلّ شجرةٍ جزؤها", "green") { nav.push(Route("walk", native = garden, kind = "walk")) }
        }
    }
}
/** A white word over a tree: how much of the growing one is held, or which one was touched. */
@Composable private fun BoxScope.SceneTag(text: String, x: Dp, y: Dp, room: Room, spoken: Boolean = false) {
    val ruler = rememberRuler(); val scale = LocalDensity.current.fontScale; val cap = minOf(scale, 1.2f) / scale; val style = plex((if (spoken) 15f else 13.5f) * cap, 24 * cap, FontWeight.Bold); val wide = ruler.wide(text, style) + if (spoken) 26.dp else 18.dp; val high = if (spoken) 34.dp else 26.dp
    Box(at((x - wide / 2).coerceIn(8.dp, (room.width - wide - 8.dp).coerceAtLeast(8.dp)), (y - high).coerceAtLeast(room.top + 8.dp)).size(wide, high).glowing(null, Glow(3.dp, 8.dp, Brand.navy.copy(alpha = 0.16f))).clip(CircleShape).background(Color.White).then(if (spoken) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier.clearAndSetSemantics { }), Alignment.Center) { Words(text, color = Brand.navy, style = style, softWrap = false) }
}
/** The station reached, how far the next is, and its word: a verse in it is written whole, in the mushaf's letters. */
@Composable private fun Ranked(b: JsonObject) {
    val p = LocalPalette.current; val rank = b.s("rank")?.takeIf { it.isNotBlank() } ?: return; val share = (b.d("share") ?: 0.0).toFloat().coerceIn(0f, 1f); val ruler = rememberRuler(); val next = b.s("toNext")
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fits = next == null || ruler.wide(rank, plex(26, 36, FontWeight.Bold)) + 14.dp + ruler.wide(next, plex(14, 22, FontWeight.Medium)) <= maxWidth
            if (fits) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Words(rank, Modifier.weight(1f), color = p.head, style = plex(26, 36, FontWeight.Bold)); next?.let { Words(it, color = p.muted, style = plex(14, 22, FontWeight.Medium), softWrap = false) } }
            else Column { Words(rank, color = p.head, style = plex(26, 36, FontWeight.Bold)); next?.let { Words(it, color = p.muted, style = plex(14, 22, FontWeight.Medium)) } }
        }
        Spacer(Modifier.height(8.dp)); ThinBar(share)
        b.s("rankLine")?.takeIf { it.isNotBlank() }?.let { line -> Column(Modifier.padding(top = 10.dp)) { versesIn(line).forEach { (text, verse) -> if (verse) androidx.compose.material3.Text(text, color = p.head, fontFamily = Hafs, fontSize = 20.sp, lineHeight = 36.sp) else Words(text, color = p.muted, style = plex(15, 24)) } } }
    }
}
/** A line with a verse in it, parted into what is the verse and what is not. */
internal fun versesIn(line: String): List<Pair<String, Boolean>> {
    val out = mutableListOf<Pair<String, Boolean>>(); var at = 0
    while (at < line.length) { val open = line.indexOf('﴿', at); val shut = if (open < 0) -1 else line.indexOf('﴾', open); if (open < 0 || shut < 0) { out += line.substring(at) to false; break }; if (open > at) out += line.substring(at, open) to false; out += line.substring(open, shut + 1) to true; at = shut + 1 }
    return out.map { (text, verse) -> text.trim() to verse }.filter { it.first.isNotEmpty() }
}
@Composable private fun ShortTile(row: JsonObject, line: String, ground: Color, modifier: Modifier, art: @Composable () -> Unit) {
    val p = LocalPalette.current; val run = LocalRunner.current; val touch = once { run.perform(row.o("action")) }
    Column(modifier.semantics(mergeDescendants = true) { role = Role.Button }.clip(RoundedCornerShape(26.dp)).background(ground).pressable(onClick = touch).heightIn(min = 120.dp).padding(horizontal = 16.dp, vertical = 13.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.height(50.dp), Alignment.CenterStart) { art() }; Column { Words(row.s("title") ?: "", color = p.head, style = plex(16.5f, 24, FontWeight.Bold)); Words(line, color = p.muted, style = plex(14, 20)) }
    }
}
/** Three of the medals he has, by their own signs once the phone knows which they are; before the first, one that waits. */
@Composable private fun MedalTile(row: JsonObject, girl: Boolean, modifier: Modifier) {
    val screen = row.o("action")?.s("screen") ?: "medals"; val params = remember(screen) { screen.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') } }; val key = remember(params) { Api.keyOf("medals", params) }
    var kept by remember(key) { mutableStateOf(Api.cached(key)) }; val none = row.s("sub").orEmpty().let { it.isBlank() || it.startsWith("٠") }
    LaunchedEffect(key) { delay(400); runCatching { Api.screen("medals", params, null) }.getOrNull()?.let { kept = it } }
    val has = remember(kept) { kept?.o("screen")?.a("blocks")?.flatMap { it.a("rows") }?.filter { it.s("icon") == "medal" && it.s("tone") != "muted" }?.mapNotNull { it.s("title") }?.take(3) ?: emptyList() }; val air = airs(LocalPalette.current)
    ShortTile(row, if (none) (if (girl) "أوّلها ينتظركِ" else "أوّلها ينتظرك") else row.s("sub") ?: "", air.tileA, modifier) { Row { if (none) MedalDisc(null, false, 46.dp) else (if (has.isEmpty()) listOf(null) else has).forEachIndexed { i, title -> MedalDisc(title, true, 46.dp, Modifier.offset(x = (-10 * i).dp)) } } }
}
private val WOOD = Color(0xFFCF9A72)
/** Three fruits on a branch, and how many he has. */
@Composable private fun MarketTile(row: JsonObject, wallet: String?, modifier: Modifier) {
    ShortTile(row, wallet?.takeIf { it.isNotBlank() } ?: row.s("sub") ?: "", airs(LocalPalette.current).tileB, modifier) {
        Canvas(Modifier.size(96.dp, 50.dp)) {
            val k = size.width / 96f; drawPath(Path().apply { moveTo(4 * k, 12 * k); cubicTo(30 * k, 4 * k, 62 * k, 6 * k, 92 * k, 14 * k) }, WOOD, style = Stroke(3.5f * k, cap = StrokeCap.Round))
            listOf(Triple(20f, 26f, Brand.green), Triple(46f, 28f, Brand.blue), Triple(72f, 29f, Brand.green)).forEach { (x, y, ink) -> drawLine(WOOD, Offset(x * k, (y - 19) * k), Offset(x * k, (y - 9) * k), 2 * k); drawCircle(ink, 11 * k, Offset(x * k, y * k)); drawArc(Color.White.copy(alpha = 0.8f), 200f, 60f, false, Offset((x - 7) * k, (y - 7) * k), Size(14 * k, 14 * k), style = Stroke(2 * k, cap = StrokeCap.Round)) }
        }
    }
}
/** While the garden in three dimensions is on its way, the real one as it was last seen, with nothing read anew; and on a phone that cannot draw it ([failed]), the real one in its place. */
@Composable internal fun StillGarden(b: JsonObject, failed: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current; val density = LocalDensity.current.density; val night = LocalPalette.current.dark; val last = remember { Gardens.last() }
    if (!failed && last != null) { Canvas(modifier) { val k = maxOf(size.width / last.width, size.height / last.height); val w = (last.width * k).roundToInt(); val h = (last.height * k).roundToInt(); drawImage(last, dstOffset = IntOffset((size.width.roundToInt() - w) / 2, size.height.roundToInt() - h), dstSize = IntSize(w, h)) }; return }
    val juz = (b.i("juz") ?: 0).coerceIn(0, 30); val part = if (juz < 30) (b.d("part") ?: 0.0).toFloat().coerceIn(0f, 1f) else 0f
    BoxWithConstraints(modifier) { val w = maxWidth.value; val h = maxHeight.value; RealGarden(remember(b, w, h, night, density) { SceneOf(juz, part, b.strings("decor").toSet(), night, b.s("name") ?: "", w, h, 0f, 0f, denseOf(context, density, w, h)) }, Modifier.fillMaxSize(), rests = true) }
}
