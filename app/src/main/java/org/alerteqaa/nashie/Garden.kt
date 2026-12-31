package org.alerteqaa.nashie

import android.content.Context
import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * «بستاني»: his garden, drawn. A tree for every juz he keeps, the oldest far off and the newest before him, and he among them
 * on his rug; the one that is growing says how much of it is held, and what comes next waits as seeds. No sun and no moon, for
 * the garden has no hour. The garden in three dimensions opens from «تجوّل في البستان» (Garden3d.kt).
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
/** Where each tree stands in a scene of [w] by [h]: always the same for the same number, none cut by an edge, and the front row leaves him the first third on the left. */
internal fun gardenPlaces(n: Int, w: Float, h: Float): List<Stand> {
    if (n <= 0) return emptyList()
    val rows = gardenRows(n); val m = rows.size; val feet = FEET[m - 1]; val k = gardenScale(w, h); val front = (if (n <= 2) 196f else if (n == 3) 150f else if (n <= 7) 166f else if (n <= 14) 136f else 112f) * k; val out = mutableListOf<Stand>(); var i = 0
    rows.forEachIndexed { r, count ->
        val far = if (m == 1) 1f else if (m == 2) 0.68f + 0.32f * r else 0.5f + 0.5f * r / (m - 1); val pad = front * far * 0.4f / w + 0.012f; val left = if (r == m - 1) 0.35f else pad; val span = 1f - left - pad
        repeat(count) { q ->
            val edge = q == 0 || q == count - 1; val x = w * (1f - pad - span * if (count == 1) 0.5f else q / (count - 1f)) + ((i * 37) % 11 - 5) * (if (edge) 0.3f else 1.2f) * k
            out += Stand(i, x, h * feet[r] + ((i * 53) % 9 - 4) * 2.2f * far * k, front * far * (1f - ((i * 29) % 5) * 0.025f), r); i++
        }
    }
    return out
}
/** «الجزء ٢٧ · نخلة»; the one that grows: «الجزء ٢٦ · ٤٧٪». */
internal fun treeTag(i: Int, juz: Int, part: Float): String = "الجزء ${(30 - i).ar()} · ${if (i < juz) speciesName(30 - i) else "${(part * 100).roundToInt().ar()}٪"}"

private val GREENS = listOf(Color(0xFFE4F1D4), Color(0xFFD5EABC), Color(0xFFC6E2A4), Color(0xFFB4D98A)); private val DARKS = listOf(Color(0xFFADD480), Brand.green, Brand.green, Brand.greenLeaf)
private val RIDGES = listOf(0.34f, 0.46f, 0.60f, 0.76f); private val VEILS = listOf(0.66f, 0.634f, 0.603f, 0.568f)
private val WAVES = listOf(listOf(0.02f, -0.05f, 0.05f, -0.02f), listOf(-0.05f, 0.04f, -0.03f, 0.03f), listOf(0.03f, -0.04f, 0.04f, -0.01f), listOf(-0.02f, 0.05f, -0.03f, 0.02f))
private fun ridgeOf(at: Int, h: Float, size: Size): Path {
    val y = RIDGES[at]; val v = WAVES[at]; val w = size.width
    return Path().apply { moveTo(0f, h * (y + v[0])); cubicTo(w * 0.3f, h * (y + v[1]), w * 0.66f, h * (y + v[2]), w, h * (y + v[3])); lineTo(w, size.height); lineTo(0f, size.height); close() }
}

/* ——— What he bought, each once, in the garden's own colours ——— */
private fun DrawScope.farThings(has: Set<String>, h: Float, k: Float) {
    val w = size.width
    if ("arch" in has) { val x = w * 0.44f; val y = h * 0.47f; drawArc(Brand.greenStrong, 180f, 180f, false, Offset(x - 20 * k, y - 52 * k), Size(40 * k, 52 * k), style = Stroke(6 * k, cap = StrokeCap.Round)); listOf(-20f, 20f).forEach { drawLine(Brand.greenStrong, Offset(x + it * k, y - 26 * k), Offset(x + it * k, y), 6 * k, StrokeCap.Round) }; repeat(7) { i -> val a = PI + PI * i / 6; drawCircle(Color.White, 2.4f * k, Offset(x + (20 * k * cos(a)).toFloat(), y - 26 * k + (26 * k * sin(a)).toFloat())) } }
    if ("well" in has) { val x = w * 0.08f; val y = h * 0.60f; drawLine(WOOD, Offset(x - 12 * k, y), Offset(x - 12 * k, y - 34 * k), 3 * k, StrokeCap.Round); drawLine(WOOD, Offset(x + 12 * k, y), Offset(x + 12 * k, y - 34 * k), 3 * k, StrokeCap.Round); drawLine(BARK, Offset(x - 17 * k, y - 35 * k), Offset(x + 17 * k, y - 35 * k), 5 * k, StrokeCap.Round); drawRect(Brand.blue300, Offset(x - 16 * k, y - 14 * k), Size(32 * k, 14 * k)); drawOval(Brand.blue300, Offset(x - 16 * k, y - 5 * k), Size(32 * k, 10 * k)); drawOval(Brand.blue, Offset(x - 16 * k, y - 19 * k), Size(32 * k, 10 * k)) }
    if ("stream" in has) drawPath(Path().apply { moveTo(w * 1.02f, h * 0.60f); cubicTo(w * 0.72f, h * 0.60f, w * 0.60f, h * 0.665f, w * 0.38f, h * 0.65f); cubicTo(w * 0.22f, h * 0.64f, w * 0.14f, h * 0.70f, -w * 0.02f, h * 0.69f) }, Brand.blue200, style = Stroke(9 * k, cap = StrokeCap.Round))
}
private fun DrawScope.nearThings(has: Set<String>, h: Float, k: Float) {
    val w = size.width
    if ("flowers" in has) repeat(9) { i -> val u = (i + 0.5f) / 9; flower(Offset(w * u, h * (0.79f + 0.012f * (i % 3))), k) }
    if ("fountain" in has) { val x = w * 0.30f; val y = h * 0.735f; drawOval(TreeShade, Offset(x - 26 * k, y - 5 * k), Size(52 * k, 14 * k)); drawOval(Brand.blue300, Offset(x - 24 * k, y - 9 * k), Size(48 * k, 15 * k)); drawOval(Brand.blue100, Offset(x - 20 * k, y - 9 * k), Size(40 * k, 10 * k)); listOf(-13f, 0f, 13f).forEach { d -> drawPath(Path().apply { moveTo(x, y - 6 * k); quadraticTo(x + d * 0.6f * k, y - 34 * k, x + d * k, y - 6 * k) }, Color.White, style = Stroke(2.2f * k, cap = StrokeCap.Round)) } }
    if ("lantern" in has) { val x = w * 0.05f; val y = h * 0.86f; drawLine(Brand.navy, Offset(x, y), Offset(x, y - 58 * k), 3 * k, StrokeCap.Round); drawCircle(Color.White.copy(alpha = 0.35f), 15 * k, Offset(x, y - 64 * k)); drawRoundRect(Color.White, Offset(x - 6 * k, y - 73 * k), Size(12 * k, 17 * k), androidx.compose.ui.geometry.CornerRadius(4 * k)); drawLine(Brand.navy, Offset(x - 8 * k, y - 74 * k), Offset(x + 8 * k, y - 74 * k), 3 * k, StrokeCap.Round) }
    if ("palm" in has) { val x = w * 0.955f; val y = h * 0.735f; drawPath(Path().apply { moveTo(x - 10 * k, y - 16 * k); lineTo(x + 10 * k, y - 16 * k); lineTo(x + 7 * k, y); lineTo(x - 7 * k, y); close() }, Brand.blue); listOf(-20f, -11f, 0f, 11f, 20f).forEachIndexed { i, d -> drawPath(Path().apply { moveTo(x, y - 14 * k); quadraticTo(x + d * 0.5f * k, y - 52 * k, x + d * k, y - (if (i == 2) 50 else 34) * k) }, if (i % 2 == 0) Brand.greenStrong else Brand.greenLeaf, style = Stroke(5 * k, cap = StrokeCap.Round)) } }
}
/** Before all the trees: the bench, the birds that came down beside it, and the kite. */
private fun DrawScope.lastThings(has: Set<String>, h: Float, k: Float) {
    val w = size.width
    if ("bench" in has) { val x = w * 0.42f; val y = h * 0.952f; drawLine(BARK, Offset(x - 22 * k, y - 22 * k), Offset(x + 22 * k, y - 22 * k), 5 * k, StrokeCap.Round); drawLine(WOOD, Offset(x - 24 * k, y - 11 * k), Offset(x + 24 * k, y - 11 * k), 6 * k, StrokeCap.Round); listOf(-18f, 18f).forEach { drawLine(BARK, Offset(x + it * k, y - 22 * k), Offset(x + it * k, y), 3.5f * k, StrokeCap.Round) } }
    if ("birds" in has) listOf(0.505f to 0.945f, 0.545f to 0.957f, 0.60f to 0.94f).forEachIndexed { i, (u, v) -> val c = Offset(w * u, h * v); drawOval(if (i == 1) Brand.blue else Brand.blue300, Offset(c.x - 6 * k, c.y - 9 * k), Size(12 * k, 8 * k)); drawCircle(if (i == 1) Brand.blue else Brand.blue300, 3.4f * k, Offset(c.x - 5.5f * k, c.y - 10 * k)); drawLine(Brand.navy, Offset(c.x, c.y - 1.5f * k), Offset(c.x, c.y + 2 * k), 1.4f * k) }
    if ("kite" in has) { val c = Offset(w * 0.30f, h * 0.30f); drawPath(Path().apply { moveTo(c.x, c.y - 16 * k); lineTo(c.x + 11 * k, c.y); lineTo(c.x, c.y + 18 * k); lineTo(c.x - 11 * k, c.y); close() }, Brand.green); drawPath(Path().apply { moveTo(c.x, c.y + 18 * k); cubicTo(c.x - 8 * k, c.y + 30 * k, c.x + 8 * k, c.y + 40 * k, c.x - 3 * k, c.y + 54 * k) }, Brand.blue200, style = Stroke(1.8f * k, cap = StrokeCap.Round)) }
}
private val WOOD = Color(0xFFCF9A72); private val BARK = Color(0xFFC08A62)
private fun DrawScope.flower(at: Offset, k: Float) { drawLine(Brand.greenStrong, at, Offset(at.x, at.y - 9 * k), 1.6f * k, StrokeCap.Round); val c = Offset(at.x, at.y - 11 * k); repeat(5) { i -> val a = i * 2 * PI / 5; drawCircle(Color.White, 2.7f * k, Offset(c.x + (3.1f * k * cos(a)).toFloat(), c.y + (3.1f * k * sin(a)).toFloat())) }; drawCircle(Brand.blueMid, 2.1f * k, c) }

/**
 * The scene: four hills one behind another, the trees from the farthest row to the nearest, and the seeds. [grown]: how far each
 * tree has come out of the ground; [wind]: how far their crowns lean, in degrees.
 */
@Composable private fun Scene(trees: Trees?, juz: Int, part: Float, decor: Set<String>, night: Boolean, high: Dp, modifier: Modifier, grown: (Int, Int, Int) -> Float, wind: () -> Float) {
    // Where everything stands is reckoned once for a size: while the trees grow and lean, only they are asked anew at each frame.
    Spacer(modifier.drawWithCache {
        val h = high.toPx(); val n = juz + if (part > 0f) 1 else 0; val places = gardenPlaces(n, size.width, h); val k = gardenScale(size.width, h); val rows = (places.maxOfOrNull { it.row } ?: 0) + 1
        val ranks = List(rows) { r -> places.filter { it.row == r }.sortedBy { it.y } }; val hills = List(4) { ridgeOf(it, h, size) }; val inks = List(4) { if (night) lerp(DARKS[it], Brand.blueDeep, VEILS[it]) else GREENS[it] }
        onDrawBehind {
            val turn = wind(); drawPath(hills[0], inks[0]); drawPath(hills[1], inks[1]); farThings(decor, h, k); var middle = false
            // A hill lies before the feet of the row behind it, and under the feet of its own.
            if (rows == 1) { drawPath(hills[2], inks[2]); drawPath(hills[3], inks[3]); nearThings(decor, h, k); middle = true }
            for (r in 0 until rows) {
                if (!middle && r == maxOf(1, rows - 2)) { drawPath(hills[2], inks[2]); middle = true }
                if (rows > 1 && r == rows - 1) { drawPath(hills[3], inks[3]); nearThings(decor, h, k) }
                if (trees != null) ranks[r].forEach { s -> tree(trees, s.i, if (s.i < juz) 1f else part, Offset(s.x, s.y), s.high, grown(s.i, r, rows), turn * (0.6f + 0.4f * (s.i % 3))) }
            }
            lastThings(decor, h, k)
            repeat(minOf(3, 30 - n)) { s -> seed(Offset(size.width * (0.9f - 0.17f * s), h * 0.965f - (s % 2) * 6 * k), 0.8f * k) }
        }
    })
}

/** What he has that this scene does not show, for it has no sky and no gate: it is in the garden in three dimensions, and the page says so. */
internal fun onlyThere(decor: Set<String>, girl: Boolean): String? {
    val names = listOfNotNull(if ("sign" in decor) (if (girl) "لوحةٌ باسمكِ" else "لوحةٌ باسمك") else null, if ("moon" in decor) "هلالٌ في السماء" else null, if ("stars" in decor) "سماءٌ مرصّعة" else null)
    if (names.isEmpty()) return null
    val him = names.size == 1 && "moon" in decor
    return names.joinToString("، و") + "، " + (if (girl) (if (him) "ترينه" else "ترينها") else if (him) "تراه" else "تراها") + if (girl) " في بستانكِ المجسّم" else " في بستانك المجسّم"
}
/** How many juz this phone last saw in the garden: only what has grown since then comes out of the ground slowly. */
private object SeenGarden {
    fun last(context: Context, who: String): Int = Mine.prefs(context).getInt("garden:$who", -1)
    fun keep(context: Context, who: String, juz: Int) { if (last(context, who) != juz) Mine.prefs(context).edit().putInt("garden:$who", juz).apply() }
}

/** His garden as a screen: the scene is the sky, his rank and his tiles are the page. */
@Composable internal fun GardenPage(room: Room, low: Low, garden: JsonObject, gone: Boolean, refreshing: Boolean, onRefresh: () -> Unit, back: (() -> Unit)?) {
    val nav = LocalNav.current; val run = LocalRunner.current; val p = LocalPalette.current; val air = airs(p); val context = LocalContext.current; val haptic = LocalHapticFeedback.current; val still = rememberStill(); val ruler = rememberRuler()
    val life = low.life as? Life.Trees; val juz = life?.whole ?: 0; val part = life?.part ?: 0f; val girl = garden.b("girl"); val decor = remember(garden) { garden.strings("decor").toSet() }; val trees = rememberTrees(); val name = garden.s("name") ?: ""
    // The words, then the scene under them: 65% of the screen, and lower only when large words need the room.
    val h = minOf(room.height * 0.65f, if (room.wide) 900.dp else 560.dp); val say = plex(26, 36, FontWeight.Bold); val second = plex(15, 24, FontWeight.Medium); val under = if (gone) AWAY else low.line
    val wordsFoot = room.top + 7.dp + ruler.line(15, 24) + ruler.high(low.say ?: "", say, room.beside()) + 6.dp + if (under != null) ruler.high(under, second, room.width - 48.dp - if (gone) 24.dp else 0.dp) else 0.dp
    val n = juz + if (part > 0f) 1 else 0; val density = LocalDensity.current; val wide = with(density) { room.width.toPx() }; val high = with(density) { h.toPx() }; val places = remember(n, wide, high) { gardenPlaces(n, wide, high) }
    val top = with(density) { minOf(places.minOfOrNull { it.y - it.high * (if (it.i < juz) 1.04f else treeSize(part) * 1.04f + 0.24f) } ?: (high * 0.3f), high * 0.29f).toDp() }; val down = (wordsFoot + 8.dp - top).coerceAtLeast(0.dp); val crest = h + down; val k = gardenScale(wide, high)
    // The whole garden comes up once when it is opened; later only what is new since it was last seen, slowly, and the phone says so with a tick.
    val before = remember(name) { SeenGarden.last(context, name) }; val fresh = before in 0 until juz
    val rise = remember { Animatable(if (still) 1f else 0f) }; val slow = remember(juz) { Animatable(if (still || !fresh) 1f else 0f) }; val wind = remember { Animatable(0f) }
    LaunchedEffect(trees != null) { if (trees != null) { if (!still) rise.animateTo(1f, tween(1400, easing = LinearEasing)); if (!still && !fresh) { repeat(3) { wind.animateTo(1f, tween(900, easing = FastOutSlowInEasing)); wind.animateTo(-1f, tween(900, easing = FastOutSlowInEasing)) }; wind.animateTo(0f, tween(700)) } } }
    LaunchedEffect(juz, trees != null) { if (trees != null) { if (fresh && !still) { delay(500); slow.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; SeenGarden.keep(context, name, juz) } }
    var picked by remember(juz) { mutableIntStateOf(-1) }
    val act = low.seam?.let { d -> Act(d.label, d.icon) { run.perform(d.action) } }
    SkyPage("garden", room, crest, act, null, low.name, refreshing = refreshing, onRefresh = onRefresh, full = true, sky = { entrance ->
        Scene(trees, juz, part, decor, p.dark, h, Modifier.fillMaxSize().padding(top = down).clearAndSetSemantics { contentDescription = listOfNotNull(treesSaid(juz, part).ifEmpty { null }, if (n < 30) "وما بعدها بذورٌ تنتظر" else null).joinToString("، ") }, { i, row, rows ->
            if (fresh) (if (i in before until juz) EaseOutBack.transform(slow.value) else 1f) else { val from = (row * 120 + (i * 40) % 360).coerceAtMost(900) / 1400f; EaseOutBack.transform(((rise.value - from) / 0.36f).coerceIn(0f, 1f)) }
        }) { wind.value }
        // He sits before his trees, the newest beside him.
        val body = with(density) { (74 * k).toDp() }; val rug = with(density) { (110 * k).toDp() }; val tall = body * (234f / 169.2f); val spot = room.width * 0.17f; val seat = down + h * 0.9f
        Rug(rug, at(spot - rug / 2, seat - rug * 0.09f)); Cut(Arts.named("student-boy", girl), at(spot - body / 2, seat + rug * 0.05f - tall).size(body, tall))
        // Each tree is touched, and says which juz it is.
        places.forEach { s ->
            val size = treeSize(if (s.i < juz) 1f else part) * s.high; val box = with(density) { maxOf((size * 0.8f).toDp(), 40.dp) }; val tag = treeTag(s.i, juz, part); val said = if (s.i < juz) tag.replace(" · ", "، ") else "$tag، تنمو الآن"
            val pick = { picked = if (picked == s.i) -1 else s.i }
            key(s.i) { Box(with(density) { at(s.x.toDp() - box / 2, down + (s.y - size).toDp()).size(box, size.toDp().coerceAtLeast(40.dp)) }.clearAndSetSemantics { contentDescription = said; role = Role.Button; onTap { pick(); true } }.pressable(onClick = pick)) }
        }
        places.firstOrNull { it.i == juz }?.let { s -> if (picked != s.i) SceneTag("${(part * 100).roundToInt().ar()}٪", with(density) { s.x.toDp() }, down + with(density) { (s.y - s.high * treeSize(part)).toDp() } - 6.dp, room) }
        places.firstOrNull { it.i == picked }?.let { s -> SceneTag(treeTag(s.i, juz, part), with(density) { s.x.toDp() }, down + with(density) { (s.y - s.high * treeSize(if (s.i < juz) 1f else part)).toDp() } - 4.dp, room, spoken = true) }
        Column(Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp, start = 24.dp).risen({ entrance.words.value })) {
            Words(low.name, color = SkySecond, style = second); low.say?.let { Words(it, Modifier.width(room.beside()).semantics { heading() }, color = Color.White, style = say) }
            Spacer(Modifier.height(6.dp)); if (gone) Away(SkySecond) else under?.let { Words(it, Modifier.width(room.width - 48.dp), color = SkySecond, style = second) }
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
        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            // Where the market is shut his fruits are still his, and are told here.
            if (market == null) garden.s("wallet")?.takeIf { it.isNotBlank() }?.let { FactLine(if (girl) "ثماركِ" else "ثمارك", it, false) }
            rows.filter { it !== medals && it !== market }.forEach { PageRow(it, false) }
            remember(low.page) { harvestLine(null, low.page) }?.a("rows")?.forEach { PageRow(it, false) }
            OpenLine("garden", if (girl) "تجوّلي في البستان" else "تجوّل في البستان", onlyThere(decor, girl) ?: "يُدار ويُقرَّب، ولكلّ شجرةٍ جزؤها", "green") { nav.push(Route("walk", native = garden, kind = "walk")) }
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
/** Three fruits on a branch, and how many he has. */
@Composable private fun MarketTile(row: JsonObject, wallet: String?, modifier: Modifier) {
    ShortTile(row, wallet?.takeIf { it.isNotBlank() } ?: row.s("sub") ?: "", airs(LocalPalette.current).tileB, modifier) {
        Canvas(Modifier.size(96.dp, 50.dp)) {
            val k = size.width / 96f; drawPath(Path().apply { moveTo(4 * k, 12 * k); cubicTo(30 * k, 4 * k, 62 * k, 6 * k, 92 * k, 14 * k) }, WOOD, style = Stroke(3.5f * k, cap = StrokeCap.Round))
            listOf(Triple(20f, 26f, Brand.green), Triple(46f, 28f, Brand.blue), Triple(72f, 29f, Brand.green)).forEach { (x, y, ink) -> drawLine(WOOD, Offset(x * k, (y - 19) * k), Offset(x * k, (y - 9) * k), 2 * k); drawCircle(ink, 11 * k, Offset(x * k, y * k)); drawArc(Color.White.copy(alpha = 0.8f), 200f, 60f, false, Offset((x - 7) * k, (y - 7) * k), Size(14 * k, 14 * k), style = Stroke(2 * k, cap = StrokeCap.Round)) }
        }
    }
}
/** While the garden in three dimensions is on its way, or on a phone that cannot draw it: the same garden, at rest. */
@Composable internal fun StillGarden(b: JsonObject, modifier: Modifier = Modifier) {
    val trees = rememberTrees(); val juz = (b.i("juz") ?: 0).coerceIn(0, 30); val night = LocalPalette.current.dark
    BoxWithConstraints(modifier.skyed(airs(LocalPalette.current))) { Scene(trees, juz, if (juz < 30) (b.d("part") ?: 0.0).toFloat().coerceIn(0f, 1f) else 0f, b.strings("decor").toSet(), night, maxHeight, Modifier.fillMaxSize(), { _, _, _ -> 1f }) { 0f } }
}
