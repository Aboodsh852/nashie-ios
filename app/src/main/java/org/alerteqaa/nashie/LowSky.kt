package org.alerteqaa.nashie

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick as onTap
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject

/*
 * «سماءٌ خفيضة»: the frame of every screen but the homes and the mushaf. The page's white hill is the ground; what the screen
 * is about stands on it or is counted in beads above it, as LowRules.kt has read it in the server's blocks. Its measures are
 * the design's (inner/SPEC.md §1): never over 35% of the screen, and when the words are large or the phone is small what
 * gives way is, in this order, the labels, the beads, the size of what stands, what stands, and last the line, which goes to
 * the page. No word is ever cut.
 */

/** Said on every sky while there is no network. */
internal const val AWAY = "بلا اتصال، وهذا آخر ما حُفظ"
/** An empty bead's own blue on the sky, and its edge. */
internal val BeadBlue = Color(0xFF2C6CB5)

/** What is where in a low sky, reckoned from the words themselves before any is drawn. */
internal class LowPlan(
    /** Where the large line or the switch begins, and in which letters; where the line under it does, unless it went to the page ([aside]); and the beads. */
    val top: Dp, val say: TextStyle, val sayHigh: Dp, val lineAt: Dp, val aside: Boolean, val beadsAt: Dp, val beadsHigh: Dp, val labels: Boolean,
    /** How high what stands on the hill is, and its size against the design's own. */
    val stands: Dp, val size: Float, val ways: List<Way>, val crest: Dp, val depth: Dp,
)
private class Give(val labels: Boolean, val beads: Boolean, val size: Float, val stands: Boolean, val aside: Boolean, val less: Boolean)
private val GIVES = listOf(Give(true, true, 1f, true, false, false), Give(false, true, 1f, true, false, false), Give(false, false, 1f, true, false, false), Give(false, false, 0.913f, true, false, false), Give(false, false, 1f, false, false, false), Give(false, false, 1f, false, true, false), Give(false, false, 1f, false, true, true))
/** How high the trees are, by how many they are. */
internal fun treesHigh(n: Int): Dp = if (n <= 6) 78.dp else if (n <= 12) 52.dp else if (n <= 18) 42.dp else 34.dp
private fun matesScale(n: Int): Float = if (n <= 4) 0.46f else if (n <= 6) 0.40f else 0.32f
private fun Room.held(): Float = minOf(letters, 1.25f) / letters

internal fun Ruler.planLow(room: Room, low: Low, root: Boolean, gone: Boolean, waits: Boolean = false): LowPlan {
    val t = room.top; val cap = room.held(); val most = room.height * 0.35f; val full = room.box - 48.dp; val broad = if (root) room.beside() else full
    val life = low.life; val told = if (gone) AWAY else low.line
    if (life is Life.Self) {
        // Whoever the account is of stands on the crest; where there is no height for them, the name of the screen is alone.
        val crest = minOf(t + 189.dp, most); val there = crest - t >= 150.dp
        return LowPlan(t + 57.dp, plex(26, 36, FontWeight.Bold), 0.dp, 0.dp, gone, 0.dp, 0.dp, false, if (there) 122.dp else 0.dp, 1f, emptyList(), if (there) crest else t + 65.dp, if (there) 36.dp else 24.dp)
    }
    if (low.form == Form.QUIET && !waits) return LowPlan(t + 57.dp, plex(26, 36, FontWeight.Bold), 0.dp, 0.dp, gone, 0.dp, 0.dp, false, 0.dp, 1f, emptyList(), t + 65.dp, 24.dp)
    val stations = life as? Life.Stations
    fun plan(give: Give, ways: List<Way>): LowPlan {
        val from = if (root) t + 7.dp + line(15, 24) else t + 57.dp; val say = low.say ?: ""
        val sizes = if (low.great) listOf(plex(72 * cap, 86 * cap, FontWeight.Bold)) else if (give.less) listOf(plex(22, 30, FontWeight.Bold)) else listOf(plex(26, 36, FontWeight.Bold), plex(22, 30, FontWeight.Bold))
        val lines = if (room.large) 3 else 2; val style = sizes.firstOrNull { high(say, it, broad) <= line(it.fontSize.value, it.lineHeight.value) * lines + 1.dp } ?: sizes.last()
        val large = if (waits) 36.dp else if (ways.isNotEmpty()) maxOf(46.dp, line(30 * cap, 46 * cap)) else if (say.isEmpty()) 0.dp else high(say, style, broad) + if (root) 4.dp else 0.dp
        var y = from + large; val under = if (ways.isNotEmpty() && stations != null) listOfNotNull(low.say, told).joinToString("، ") else told; val lineAt = y + 2.dp
        if (!waits && !under.isNullOrEmpty() && !give.aside) y = lineAt + high(under, plex(15, 24, FontWeight.Medium), full - if (gone) 24.dp else 0.dp)
        val labels = give.labels && room.letters < 1.5f
        val beads = if (!give.beads || waits) 0.dp else when (life) { is Life.Beads -> 28.dp; is Life.Steps -> 28.dp; is Life.Prices -> if (labels) 30.dp + line(14, 20) else 28.dp; is Life.Stations -> if (ways.isNotEmpty()) 0.dp else 46.dp + line(13.5f, 22); else -> 0.dp }
        val beadsAt = y + 12.dp; if (beads > 0.dp) y = beadsAt + beads
        // With large letters the words need the room that what stands had.
        val stands = if (!give.stands || waits || room.large) 0.dp else when (life) { is Life.Trees -> (treesHigh(life.whole + if (life.part > 0f) 1 else 0) - 2.dp) * give.size; is Life.Mates -> 156.dp * (matesScale(life.list.size) * give.size); else -> 0.dp }
        val seat = low.seam != null && stands == 0.dp; val crest = y + if (stands > 0.dp) stands + 8.dp else if (seat) (if (room.large) 48.dp else 42.dp) else 16.dp
        val deep = crest - t > 153.dp || stands > 0.dp || low.seam != null
        return LowPlan(from, style, large, lineAt, give.aside && !under.isNullOrEmpty(), beadsAt, beads, labels, stands, give.size, ways, crest, if (deep) (if (room.width <= 480.dp) 36.dp else 48.dp) else 26.dp)
    }
    // The stations are a way through the list, and are never left out: where they have no room they are words, as every other switch.
    if (stations != null) { val first = plan(GIVES[0], emptyList()); if (room.letters < 1.5f && first.crest <= most || waits) return first; val words = stations.words(); return GIVES.map { plan(it, words) }.let { all -> all.firstOrNull { it.crest <= most } ?: all.last() } }
    return GIVES.map { plan(it, low.switch) }.let { all -> all.firstOrNull { it.crest <= most } ?: all.last() }
}
private fun wayTo(key: String, value: String): JsonObject = JsonObject().apply { addProperty("type", "param"); addProperty("key", key); addProperty("value", value) }
/** The stations as the choices of a switch, the first of them all of them. */
private fun Life.Stations.words(): List<Way> = listOfNotNull(all?.let { Way(it, "الكلّ", 0, chosen == it, wayTo(key, it)) }) + list.map { o -> val v = o.s("value") ?: ""; Way(v, o.s("label") ?: "", o.i("badge") ?: 0, v == chosen, wayTo(key, v)) }

/* ——— Unfolding: once for each time it is opened, never when it is read again ——— */
@Stable internal class Unfolding(still: Boolean) {
    private val time = Animatable(if (still) LONG else 0f)
    /** From 0 to 1, begun [from] milliseconds after the opening and [lasts] long. */
    fun share(from: Int, lasts: Int): Float = LinearOutSlowInEasing.transform(((time.value - from) / lasts).coerceIn(0f, 1f))
    suspend fun run() { if (time.value < LONG) time.animateTo(LONG, tween(LONG.toInt(), easing = LinearEasing)) }
    private companion object { const val LONG = 1800f }
}
@Composable internal fun rememberOpening(waits: Boolean = false): Unfolding { val still = rememberStill(); val opening = remember(waits) { Unfolding(still) }; LaunchedEffect(opening) { opening.run() }; return opening }

/* ——— The hill's own height ——— */
/** How far under its crest the hill is at [x] of its [width]. */
internal fun hillAt(x: Float, width: Float, depth: Float): Float {
    if (width <= 0f) return 0f
    fun curve(t: Float, a: Float, b: Float, c: Float, d: Float): Float { val s = 1 - t; return s * s * s * a + 3 * s * s * t * b + 3 * s * t * t * c + t * t * t * d }
    val u = (x / width).coerceIn(0f, 1f); val m = if (u > 0.5f) 1 - u else u; var lo = 0f; var hi = 1f
    repeat(20) { val t = (lo + hi) / 2; if (curve(t, 0f, 0.1641f, 0.3282f, 0.5f) < m) lo = t else hi = t }
    return depth * curve(lo, 1f, 0.3571f, 0f, 0f)
}
/** Only the upper part of a home's sky, deep to its foot: white words are read on all of it. */
internal fun Modifier.lowSky(air: Airs): Modifier = drawWithCache {
    val far = maxOf(size.height / 0.6f, 1f); val brush = Brush.linearGradient(0f to air.sky[0], air.middle to air.sky[1], 1f to air.sky[2], start = Offset(size.width * 0.46f, 0f), end = Offset(size.width * 0.54f, far))
    onDrawBehind { drawRect(brush) }
}
/** What stands behind while one screen passes into the next, so that the sky does not blink. */
@Composable internal fun SkyGhost() { val air = airs(LocalPalette.current); Box(Modifier.fillMaxSize().background(air.page)) { Box(Modifier.fillMaxWidth().height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 65.dp).lowSky(air)) } }

/* ——— The frame ——— */
/** A screen under a low sky. [plan] is made from [low] by [planLow]; [page] stands on the hill, and [back] is null on a tab's own screen. [onAct]: what the green button does when it is not the server's own deed; [stale]: the sentence and the page are of a choice left already, and are not to be read as this one's. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun LowPage(room: Room, low: Low, plan: LowPlan, back: (() -> Unit)?, gone: Boolean = false, waits: Boolean = false, refreshing: Boolean = false, onRefresh: (() -> Unit)? = null, onAct: (() -> Unit)? = null, stale: Boolean = false, page: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current; val air = airs(p); val still = rememberStill(); val density = LocalDensity.current; val run = LocalRunner.current; val opening = rememberOpening(waits); val scroll = rememberScrollState()
    val seam = low.seam; val act = seam?.let { d -> Act(d.label, d.icon) { if (onAct != null) onAct() else run.perform(d.action) } }; val left by rememberUpdatedState(stale); val tap = once { if (!left) act?.go?.invoke() }; val stands = plan.stands
    val crest by animateDpAsState(plan.crest, if (still) snap() else tween(240), label = "crest"); val t = room.top; val bar = t + 57.dp; val high = if (room.large) 64.dp else 56.dp
    // Over what stands on the hill the button would hide their feet: then it is under them, the first thing on the page.
    val seat = if (stands > 0.dp) crest + plan.depth + 10.dp + high / 2 else crest
    val meets = with(density) { ((if (act != null) seat - high / 2 else crest) - bar).coerceAtLeast(8.dp).toPx() }; val ramp = with(density) { minOf(36.dp.toPx(), meets) }
    val shown: (Int) -> Float = { s -> if (still) (if (s >= meets) 1f else 0f) else ((s - meets) / ramp + 1f).coerceIn(0f, 1f) }
    val docked: (Int) -> Float = { s -> if (act == null) 0f else if (still) (if (s >= meets) 1f else 0f) else with(density) { ((s - meets) / 24.dp.toPx()).coerceIn(0f, 1f) } }
    val seen by remember(meets, ramp, still) { derivedStateOf { shown(scroll.value) > 0f } }; val over by remember(meets, ramp, still) { derivedStateOf { shown(scroll.value) >= 0.5f } }
    val solid by remember(meets, ramp, still) { derivedStateOf { shown(scroll.value) >= 1f } }; val inBar by remember(meets, act == null, still) { derivedStateOf { docked(scroll.value) >= 0.5f } }
    SkySigns(dark = over && !p.dark)
    val foot = maxOf(LocalDock.current.let { if (it > 0.dp) it else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() }, WindowInsets.ime.asPaddingValues().calculateBottomPadding())
    val fades = with(density) { 70.dp.toPx() }; val gap = with(density) { (crest - bar).toPx() }
    val body: @Composable () -> Unit = {
        Layout({
            Box(Modifier.graphicsLayer { translationY = if (still) 0f else scroll.value * 0.5f; clip = true }.lowSky(air), Alignment.TopCenter) { Light(room.width / 2, crest - 20.dp, 230.dp, if (stands > 0.dp) 0.26f else 0.15f, flat = 0.65f) }
            // The words go at half the page's speed and are gone before the bar would touch them; once gone they are nowhere, and no finger finds them under the page.
            Box(Modifier.layout { m, c -> val q = m.measure(c); layout(q.width, q.height) { if (scroll.value < fades) q.place(0, 0) } }.graphicsLayer { val s = scroll.value; alpha = (1f - s / fades).coerceIn(0f, 1f); translationY = if (still) 0f else s * 0.5f; compositingStrategy = CompositingStrategy.ModulateAlpha }.drawWithContent { val s = scroll.value; if (back == null || s == 0) drawContent() else clipRect(top = (t + 53.dp).toPx() + s * if (still) 1f else 0.5f, bottom = size.height * 2) { this@drawWithContent.drawContent() } }, Alignment.TopCenter) {
                Box(Modifier.width(room.box).fillMaxHeight()) { LowWords(room, low, plan, back == null, gone, waits, stale, opening) }
            }
            Box(Modifier.hilled(air.page, plan.depth))
            Box(Modifier.layout { m, c -> val q = m.measure(c); layout(q.width, q.height) { if (scroll.value < gap) q.place(0, 0) } }.graphicsLayer { if (stands > 0.dp) alpha = ((gap - scroll.value) / stands.toPx()).coerceIn(0f, 1f) }) {
                if (stands > 0.dp) when (val life = low.life) {
                    is Life.Trees -> StandingTrees(life, room.width, stands, plan, opening); is Life.Mates -> StandingMates(life, room.width, stands, plan, opening); is Life.Self -> StandingSelf(life, room.width, stands, opening); else -> Unit
                }
            }
            Column(Modifier.padding(horizontal = 24.dp).semantics { isTraversalGroup = true; traversalIndex = 4f }) {
                Spacer(Modifier.height(if (act != null) (if (low.under.isNotEmpty()) 12.dp else 20.dp) else if (stands > 0.dp && low.life is Life.Mates) 44.dp else if (stands > 0.dp && low.life is Life.Trees) 34.dp else if (stands > 0.dp) 46.dp else 30.dp))
                if (low.under.isNotEmpty()) Beneath(low.under)
                if (plan.aside) { if (gone) Away(p.muted, Modifier.padding(bottom = 14.dp)) else low.line?.let { Words(it, Modifier.fillMaxWidth().padding(bottom = 14.dp), color = p.muted, style = plex(15, 24, FontWeight.Medium)) }
                    // Where large letters left the stages' beads no room, their names are written here: they open nowhere else.
                    val steps = low.life as? Life.Steps; if (steps != null) { StageRows(steps.items); Spacer(Modifier.height(22.dp)) } }
                Column(Modifier.fillMaxWidth().graphicsLayer { alpha = if (stale) 0.45f else 1f }.then(if (stale) Modifier.untouched() else Modifier), content = page); Spacer(Modifier.height(24.dp + foot))
            }
            if (act != null) Go(act, !inBar, room, Modifier.graphicsLayer { alpha = 1f - docked(scroll.value); compositingStrategy = CompositingStrategy.ModulateAlpha }, high, tap) else Spacer(Modifier)
        }, Modifier.fillMaxSize().verticalScroll(scroll)) { parts, limits ->
            val wide = limits.maxWidth; val top = crest.roundToPx(); val sit = seat.roundToPx(); val side = 24.dp.roundToPx()
            val go = parts[5].measure(Constraints(maxWidth = (wide - 2 * side).coerceAtLeast(0))); val text = parts[4].measure(Constraints.fixedWidth(minOf(wide, 608.dp.roundToPx())))
            val from = if (act != null) sit + go.height / 2 else top; val whole = maxOf(from + text.height, room.height.roundToPx()); val lift = HILL_LIFT.roundToPx(); val stood = (stands + 12.dp).roundToPx()
            val above = parts[0].measure(Constraints.fixed(wide, top + (plan.depth + 8.dp).roundToPx())); val words = parts[1].measure(Constraints.fixed(wide, top + (plan.depth + 8.dp).roundToPx()))
            val ground = parts[2].measure(Constraints.fixed(wide, whole - top + lift)); val stand = parts[3].measure(Constraints.fixed(wide, stood + (plan.depth + 64.dp).roundToPx()))
            layout(wide, whole) { above.place(0, 0); words.place(0, 0); ground.place(0, top - lift); stand.place(0, top - stood); text.place((wide - text.width) / 2, from); go.place((wide - go.width) / 2, sit - go.height / 2) }
        }
    }
    Box(Modifier.fillMaxSize().background(air.page)) {
        if (onRefresh == null) body() else {
            val pull = rememberPullToRefreshState()
            PullToRefreshBox(refreshing, onRefresh, Modifier.fillMaxSize(), state = pull, indicator = { PullToRefreshDefaults.Indicator(pull, refreshing, Modifier.align(Alignment.TopCenter).padding(top = t), containerColor = air.sky[0], color = Color.White) }) { body() }
        }
        // The way back, the name and the account stay where they are; the page's own bar takes their place.
        if (!solid) Box(Modifier.fillMaxWidth().graphicsLayer { alpha = 1f - shown(scroll.value) }) {
            if (back != null) BarRow(room, low.name, Color.White, back, Color.White.copy(alpha = 0.15f), low.pill)
            else { if (low.form == Form.QUIET && !waits) Words(low.name, Modifier.padding(top = t + 7.dp, start = 24.dp, end = 124.dp).semantics { heading() }, color = Color.White, style = barStyle(room, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis); Box(Modifier.fillMaxWidth(), Alignment.TopEnd) { low.pill?.let { Purse(it, Modifier.padding(top = t + 7.dp, end = 129.dp)) } }; Box(Modifier.fillMaxWidth()) { AccountPill(room) } }
        }
        if (seen) Box(Modifier.fillMaxWidth().graphicsLayer { alpha = shown(scroll.value) }.background(air.page).drawBehind { drawRect(air.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.pointerInput(Unit) { detectTapGestures { } }) {
            BarRow(room, low.name, p.head, back, Color.Transparent, if (act == null) low.pill else null, foot = 6.dp) {
                if (act != null) Row(Modifier.graphicsLayer { alpha = docked(scroll.value) }.then(if (inBar) Modifier.semantics { role = Role.Button; contentDescription = act.label } else Modifier.clearAndSetSemantics { }).clip(CircleShape).background(Brand.green).pressable(inBar, tap).heightIn(min = 44.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    act.icon?.let { Icon(iconOf(it), null, tint = Brand.navy, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(7.dp)) }
                    Words(act.short, color = Brand.navy, style = plex(15, 26, FontWeight.Bold), softWrap = false)
                }
            }
        }
    }
}
/** What is still of the choice that was left is seen, and scrolled, but a touch on it does nothing: it would be done to the one that was left. */
private fun Modifier.untouched(): Modifier = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { if (it.changedToUp()) it.consume() } } }.clearAndSetSemantics { }
private fun barStyle(room: Room, weight: FontWeight): TextStyle { val cap = minOf(room.letters, 1.3f) / room.letters; return plex(18 * cap, 44 * cap, weight) }
/** The way back, the name beside it, and what stands at the end of the bar. */
@Composable internal fun BarRow(room: Room, name: String, ink: Color, back: (() -> Unit)?, ground: Color, pill: Deed?, foot: Dp = 0.dp, more: @Composable () -> Unit = {}) {
    val go = once { back?.invoke() }
    Row(Modifier.fillMaxWidth().padding(top = room.top + 7.dp, start = if (back != null) 18.dp else 24.dp, end = 18.dp, bottom = foot).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) { Box(Modifier.semantics { role = Role.Button; traversalIndex = -1f }.clip(CircleShape).background(ground).pressable(onClick = go).size(44.dp), Alignment.Center) { BackSign(ink) }; Spacer(Modifier.width(12.dp)) }
        Words(name, Modifier.weight(1f).semantics { heading() }, color = ink, style = barStyle(room, if (ink == Color.White && ground != Color.Transparent) FontWeight.SemiBold else FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        pill?.let { Spacer(Modifier.width(10.dp)); Purse(it, Modifier) }; more()
    }
}
/** The way back points to the right, where one came from. */
@Composable internal fun BackSign(ink: Color) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "رجوع", tint = ink, modifier = Modifier.size(28.dp)) }
/** His fruits, at the bar's end. */
@Composable internal fun Purse(pill: Deed, modifier: Modifier) {
    val run = LocalRunner.current; val touch = once { run.perform(pill.action) }
    Row(modifier.clip(CircleShape).background(Brand.green200).then(if (pill.action != null) Modifier.semantics { role = Role.Button }.pressable(onClick = touch) else Modifier).heightIn(min = 44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Words(pill.label, color = Brand.navy, style = plex(16, 24, FontWeight.Bold), softWrap = false) }
}
/** No network: what is on the screen is the last that was kept. */
@Composable internal fun Away(ink: Color, modifier: Modifier = Modifier) { Row(modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.CloudOff, null, tint = ink, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)); Words(AWAY, color = ink, style = plex(15, 24, FontWeight.Medium)) } }

/** The name (on a tab's own screen), the large line or the switch, the sentence, and the beads. */
@Composable private fun BoxScope.LowWords(room: Room, low: Low, plan: LowPlan, root: Boolean, gone: Boolean, waits: Boolean, stale: Boolean, opening: Unfolding) {
    val run = LocalRunner.current; val quiet = low.form == Form.QUIET && !waits || low.life is Life.Self; val rises: Modifier = Modifier.risen({ opening.share(0, 260) })
    if (root && !quiet) Words(low.name, Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp, start = 24.dp).width(room.beside()).then(rises).semantics { heading() }, color = SkySecond, style = plex(15, 24, FontWeight.Medium))
    if (waits) { Box(Modifier.align(Alignment.TopStart).padding(top = plan.top + 5.dp, start = 24.dp).size(200.dp, 26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clearAndSetSemantics { contentDescription = "لحظة…" }); return }
    if (quiet) return
    if (plan.ways.isNotEmpty()) WaySwitch(plan.ways, room, Modifier.align(Alignment.TopStart).padding(top = plan.top, start = 24.dp).width(if (root) room.beside() else room.box - 24.dp).then(rises)) { run.perform(it.action) }
    else low.say?.let { Words(it, Modifier.align(Alignment.TopStart).padding(top = plan.top, start = 24.dp).width(if (root) room.beside() else room.box - 48.dp).then(rises).semantics { heading() }, color = Color.White, style = plan.say) }
    val steps = low.life as? Life.Steps; var open by remember { mutableStateOf(false) }
    // The stages' beads open the names of all of them, and so does the line that counts them.
    val touch: Modifier = if (steps != null) Modifier.semantics { role = Role.Button }.pressable { open = true } else Modifier
    val line = if (plan.ways.isNotEmpty() && low.life is Life.Stations) listOfNotNull(low.say, low.line).joinToString("، ") else low.line
    if (!plan.aside) Box(Modifier.align(Alignment.TopStart).padding(top = plan.lineAt, start = 24.dp).width(room.box - 48.dp).graphicsLayer { alpha = if (stale) 0f else 1f }.then(rises)) { if (gone) Away(SkySecond) else if (!line.isNullOrEmpty()) Words(line, touch, color = SkySecond, style = plex(15, 24, FontWeight.Medium)) }
    if (plan.beadsHigh > 0.dp) Box(Modifier.align(Alignment.TopStart).padding(top = plan.beadsAt, start = 24.dp).size(room.box - 48.dp, plan.beadsHigh).graphicsLayer { alpha = if (stale && low.life !is Life.Stations) 0f else 1f }) {
        when (val life = low.life) {
            is Life.Beads -> CountBeads(life, opening); is Life.Steps -> StepBeads(life, opening, touch); is Life.Prices -> PriceBeads(life, plan.labels, opening); is Life.Stations -> StationBeads(life, opening); else -> Unit
        }
    }
    if (open && steps != null) StagesSheet(steps.items) { open = false }
}

/* ——— The switch ——— */
/** The chosen one large and first, the others beside it; what does not fit slides sideways, and fades where it goes on. */
@Composable internal fun WaySwitch(ways: List<Way>, room: Room, modifier: Modifier, onPick: (Way) -> Unit) {
    val ruler = rememberRuler(); val cap = room.held(); val side = plex(18 * cap, 22 * cap, FontWeight.SemiBold); val large = plex(30 * cap, 46 * cap, FontWeight.Bold); val small = plex(24 * cap, 46 * cap, FontWeight.Bold)
    BoxWithConstraints(modifier) {
        val style = remember(ways, maxWidth, ruler, room.letters) { val others = ways.filter { !it.on }.fold(0.dp) { sum, w -> sum + 18.dp + maxOf(44.dp, ruler.wide(w.label, side)) + if (w.badge > 0) 24.dp else 0.dp }; val name = ways.firstOrNull { it.on }?.label ?: ""; if (room.small && ruler.wide(name, large) + others > maxWidth) small else large }
        AnimatedContent(ways, Modifier.fillMaxWidth(), label = "switch", contentKey = { list -> list.firstOrNull { it.on }?.id }, transitionSpec = { (fadeIn(tween(220, 40)) + slideInHorizontally(tween(260)) { -it / 8 }) togetherWith (fadeOut(tween(120)) + slideOutHorizontally(tween(260)) { it / 8 }) using SizeTransform(clip = false) }) { list ->
            val scroll = rememberScrollState()
            Row(Modifier.fillMaxWidth().graphicsLayer { alpha = 0.99f; compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); if (scroll.canScrollForward) drawRect(Brush.horizontalGradient(0f to Color.Transparent, (36.dp.toPx() / size.width).coerceIn(0f, 1f) to Color.Black), blendMode = BlendMode.DstIn) }.horizontalScroll(scroll).padding(end = 24.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                list.sortedByDescending { it.on }.forEach { way ->
                    val said = way.label + if (way.badge > 0) "، ${way.badge.ar()}" else ""
                    if (way.on) Row(Modifier.heightIn(min = 46.dp).clearAndSetSemantics { heading(); selected = true; role = Role.Tab; contentDescription = said }, verticalAlignment = Alignment.CenterVertically) { Words(way.label, color = Color.White, style = style, softWrap = false); if (way.badge > 0) Badge(way.badge, cap) }
                    else Row(Modifier.clearAndSetSemantics { selected = false; role = Role.Tab; contentDescription = said; onTap { onPick(way); true } }.pressable { onPick(way) }.heightIn(min = 46.dp).widthIn(min = 44.dp), Arrangement.Center, Alignment.CenterVertically) { Words(way.label, color = SkySecond, style = side, softWrap = false); if (way.badge > 0) Badge(way.badge, cap) }
                }
            }
        }
    }
}
@Composable private fun Badge(n: Int, cap: Float) { Words(n.ar(), Modifier.padding(start = 6.dp), color = SkySecond, style = plex(13 * cap, 22 * cap, FontWeight.SemiBold), softWrap = false) }

/* ——— Beads that count ——— */
/** So many of so many, from the right: lit in their order when the screen opens. */
@Composable private fun CountBeads(life: Life.Beads, opening: Unfolding) {
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val w = size.width; val y = size.height / 2; val n = life.of; val r = minOf((if (n > 10) 8.dp else 9.dp).toPx(), w / n * 0.38f); val each = minOf(30f, 600f / n)
        drawLine(Color.White.copy(alpha = 0.28f), Offset(r, y), Offset(w - r, y), 2.dp.toPx(), StrokeCap.Round)
        repeat(n) { i -> val x = if (n == 1) w - r else w - r - i * (w - 2 * r) / (n - 1); val lit = if (i < life.on) opening.share((i * each).toInt(), 220) else 0f; if (lit < 1f) drawCircle(Brand.blue300, r * 0.84f, Offset(x, y)); if (lit > 0f) drawCircle(Brand.green, r * lit, Offset(x, y)) }
    }
}
/** The stages of an application: done with a tick, now white in its halo, next still pale. */
@Composable private fun StepBeads(life: Life.Steps, opening: Unfolding, touch: Modifier) {
    val items = life.items; val said = "كلّ المراحل: " + items.joinToString(". ") { "${it.s("label")}، " + when (it.s("state")) { "done" -> "تمّت"; "now" -> "الآن"; else -> "بعدها" } }
    Canvas(Modifier.fillMaxSize().then(touch).semantics { contentDescription = said }) {
        val n = items.size.coerceAtLeast(1); val w = size.width; val y = size.height / 2; val r = minOf(13.dp.toPx(), w / n * 0.38f)
        drawLine(Color.White.copy(alpha = 0.28f), Offset(r, y), Offset(w - r, y), 2.dp.toPx(), StrokeCap.Round)
        items.forEachIndexed { i, item ->
            val at = Offset(if (n == 1) w - r else w - r - i * (w - 2 * r) / (n - 1), y); val lit = opening.share(i * 30, 220)
            when (item.s("state")) {
                "done" -> { drawCircle(Brand.blue300, r * 0.84f, at); drawCircle(Brand.green, r * lit, at); if (lit > 0.6f) tick(at.x, at.y, r * 1.05f, Brand.navy, r * 0.22f) }
                "now" -> { drawCircle(Color.White.copy(alpha = 0.22f), r + 4.dp.toPx(), at); drawCircle(Color.White, r, at) }
                else -> drawCircle(Brand.blue300, r * 0.84f, at)
            }
        }
    }
}
/** The prices, evenly set: those the fruits reach are green, and the green line goes on towards the next by its share of the way. */
@Composable private fun PriceBeads(life: Life.Prices, labels: Boolean, opening: Unfolding) {
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val n = life.list.size; val step = maxWidth / n; val reached = life.list.count { it <= life.wallet }
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val w = size.width; val s = w / n; val y = size.height / 2; val r = 12.dp.toPx(); val line = 4.dp.toPx(); fun x(i: Int): Float { return w - s * (i + 0.5f) }
            val before = life.list.getOrNull(reached - 1) ?: 0; val next = life.list.getOrNull(reached); val to = if (next == null) x(n - 1) else { val from = if (reached == 0) w else x(reached - 1); from - (from - x(reached)) * ((life.wallet - before).toFloat() / (next - before).coerceAtLeast(1)).coerceIn(0f, 1f) }
            drawLine(Color.White.copy(alpha = 0.28f), Offset(w - line, y), Offset(line, y), line, StrokeCap.Round); if (life.wallet > 0) drawLine(Brand.green, Offset(w - line, y), Offset(w - line - (w - line - to) * opening.share(0, 500), y), line, StrokeCap.Round)
            life.list.forEachIndexed { i, price ->
                val at = Offset(x(i), y)
                if (price <= life.wallet) { drawCircle(Brand.green, r, at); tick(at.x, at.y, r * 0.95f, Brand.navy, 2.5.dp.toPx()) } else { drawCircle(BeadBlue, r, at); drawCircle(Brand.blue300, r - 0.8.dp.toPx(), at, style = Stroke(1.6.dp.toPx())) }
            }
        }
        if (labels) Row(Modifier.fillMaxWidth().padding(top = 30.dp)) { life.list.forEach { price -> Words(price.ar(), Modifier.width(step), color = Color.White, style = plex(14, 20, FontWeight.SemiBold), textAlign = TextAlign.Center, softWrap = false, overflow = TextOverflow.Visible) } }
    }
}
/** Where the applications stand: a touch on one shows its own, and a touch on it again shows them all. */
@Composable private fun StationBeads(life: Life.Stations, opening: Unfolding) {
    val run = LocalRunner.current; val shares = life.list; val letters = LocalDensity.current.fontScale; val cap = minOf(letters, 1.1f) / letters
    Box(Modifier.fillMaxSize().risen({ opening.share(60, 300) })) {
        Canvas(Modifier.fillMaxWidth().height(40.dp)) { val s = size.width / shares.size.coerceAtLeast(1); drawLine(Color.White.copy(alpha = 0.3f), Offset(size.width - s / 2, size.height / 2), Offset(s / 2, size.height / 2), 2.5.dp.toPx()) }
        Row(Modifier.fillMaxSize()) {
            shares.forEach { o ->
                val value = o.s("value") ?: ""; val on = value == life.chosen; val n = o.i("badge") ?: 0; val fill by animateColorAsState(if (on) Color.White else BeadBlue, tween(200), label = "station")
                val pick = { run.perform(wayTo(life.key, if (on) life.all ?: value else value)) }
                Column(Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { role = Role.Tab; selected = on; contentDescription = "${o.s("label")}، ${if (n == 0) "لا أحد" else n.ar()}"; onTap { pick(); true } }.pressable(onClick = pick), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(40.dp).drawBehind { drawCircle(fill); if (!on) drawCircle(Brand.blue300, size.minDimension / 2 - 0.8.dp.toPx(), style = Stroke(1.6.dp.toPx())) }, Alignment.Center) { Words(n.ar(), color = if (on) Brand.blue else Color.White, style = plex(17 * cap, 24 * cap, FontWeight.Bold), softWrap = false) }
                    Spacer(Modifier.height(6.dp)); Words(o.s("label") ?: "", color = Color.White, style = plex(13.5f * cap, 22 * cap, if (on) FontWeight.Bold else FontWeight.Medium), softWrap = false, overflow = TextOverflow.Visible)
                }
            }
        }
    }
}
/** All the stages by their names. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun StagesSheet(items: List<JsonObject>, close: () -> Unit) {
    val p = LocalPalette.current
    ModalBottomSheet(close, containerColor = airs(p).page) { Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 30.dp)) { Head("المراحل", top = 0.dp); Spacer(Modifier.height(6.dp)); StageRows(items) } }
}
@Composable internal fun StageRows(items: List<JsonObject>) {
    val p = LocalPalette.current
    items.forEachIndexed { i, s -> val state = s.s("state")
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.heightIn(min = 48.dp).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state == "done") Ticked(28.dp) else Box(Modifier.size(28.dp).clip(CircleShape).background(if (state == "now") Brand.blue else airs(p).soft2), Alignment.Center) { Words((i + 1).ar(), color = if (state == "now") Color.White else p.muted, style = plex(13, 18, FontWeight.Bold)) }
            Spacer(Modifier.width(14.dp)); Words(s.s("label") ?: "", color = if (state == "next") p.muted else p.head, style = plex(15.5f, 24, if (state == "now") FontWeight.Bold else FontWeight.SemiBold))
        }
    }
}

/* ——— What stands on the hill ——— */
/** The part of the frame what stands is drawn in begins [stands] and 12 more over the crest. */
private fun foot(x: Float, wide: Float, stands: Float, depth: Float, over: Float): Float = over + stands + hillAt(x, wide, depth)
/** A tree for each juz, from the right, and the next one growing. */
@Composable private fun StandingTrees(life: Life.Trees, wide: Dp, stands: Dp, plan: LowPlan, opening: Unfolding) {
    val trees = rememberTrees() ?: return; val density = LocalDensity.current; val n = life.whole + if (life.part > 0f) 1 else 0; if (n == 0) return
    val high = treesHigh(n) * plan.size; val step = minOf(62.dp, (minOf(wide, 608.dp) - 70.dp) / n)
    Box(Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = treesSaid(life.whole, life.part) }) {
        repeat(n) { i ->
            val x = wide / 2 + step * ((n - 1) / 2f - i); val y = with(density) { foot(x.toPx(), wide.toPx(), stands.toPx(), plan.depth.toPx(), 15.dp.toPx()).toDp() }; val tall = high * if (i % 2 == 1) 0.92f else 1f
            Tree(trees, i, if (i < life.whole) 1f else life.part, tall, x, y) { opening.share(60 + minOf(i, 12) * 60, 300) }
        }
    }
}
private val RIGHT = listOf("b", "d", "f"); private val LEFT = listOf("a", "c", "e")
/** The halaqa on the crest: whoever sits right of the middle looks to the left, and the other way round; under each his name, and on green who needs attention. */
@Composable private fun StandingMates(life: Life.Mates, wide: Dp, stands: Dp, plan: LowPlan, opening: Unfolding) {
    val p = LocalPalette.current; val run = LocalRunner.current; val n = life.list.size; val scale = matesScale(n) * plan.size; val step = minOf(84.dp, (minOf(wide, 608.dp) - 60.dp) / n); val density = LocalDensity.current; val cap = minOf(density.fontScale, 1.15f) / density.fontScale
    Box(Modifier.fillMaxSize().semantics { isTraversalGroup = true; traversalIndex = 3f }) {
        life.list.forEachIndexed { i, mate ->
            val x = wide / 2 + step * ((n - 1) / 2f - i); val y = with(density) { foot(x.toPx(), wide.toPx(), stands.toPx(), plan.depth.toPx(), 14.dp.toPx()).toDp() }
            val middle = n % 2 == 1 && i == n / 2; val name = "mate-" + (if (life.girls) "girl-" else "") + if (middle) "m" else if (i < n / 2f) RIGHT[i % 3] else LEFT[i % 3]
            val column = minOf(step, 84.dp); val tall = 170.dp * scale; val touch = once { mate.action?.let(run.perform) }
            Column(at(x - column / 2, y - tall).width(column).risen({ opening.share(60 + i * 60, 300) }, 14.dp).clearAndSetSemantics { contentDescription = mate.name + if (mate.needs) (if (life.girls) "، تحتاج انتباهك" else "، يحتاج انتباهك") else ""; if (mate.action != null) { role = Role.Button; onTap { touch(); true } } }.then(if (mate.action != null) Modifier.pressable(onClick = touch) else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
                // Its own foot is at nothing: the box is as high as the tallest of them over it, and a little under it for what they sit on.
                Cut(name, Modifier.requiredSize(140.dp * scale, 184.dp * scale), androidx.compose.ui.geometry.Rect(-70f, -170f, 70f, 14f))
                Words(mate.name, Modifier.padding(top = (7.dp - 14.dp * scale).coerceAtLeast(0.dp)).then(if (mate.needs) Modifier.clip(CircleShape).background(Brand.green).padding(horizontal = if (n > 5) 5.dp else 11.dp) else Modifier), color = if (mate.needs) Brand.navy else p.head, style = plex((if (n > 6) 12 else 13) * cap, 22 * cap, FontWeight.SemiBold), softWrap = false, overflow = TextOverflow.Visible)
            }
        }
    }
}
/** Whoever the account is of: a student sits on his rug; the others are a letter. */
@Composable private fun StandingSelf(life: Life.Self, wide: Dp, stands: Dp, opening: Unfolding) {
    val shell = LocalShell.current; val student = roleOf(shell) == "student"; val rug = 188.dp; val crest = stands + 12.dp
    Box(Modifier.fillMaxSize().risen({ opening.share(60, 300) }, 14.dp).clearAndSetSemantics { }) {
        Rug(rug, at(wide / 2 - rug / 2, crest - 26.dp), alone = student)
        if (student) Cut(Arts.named("student-boy", shell?.b("girl") == true), at(wide / 2 - 45.dp, crest - 122.dp).size(90.dp, 90.dp * (234f / 169.2f)))
        else Box(at(wide / 2 - 42.dp, crest - 92.dp).size(84.dp).glowing(null, Glow(4.dp, 12.dp, Brand.navy.copy(alpha = 0.18f))).clip(CircleShape).background(Brand.blue100), Alignment.Center) { val scale = LocalDensity.current.fontScale; Words(letterOf(life.name), color = Brand.blue, style = plex(36 / scale, 54 / scale, FontWeight.Bold)) }
    }
}
/** The first letter of the name itself, and not of «أ.» or «الشيخ» before it. */
internal fun letterOf(name: String): String { val words = name.replace(".", ". ").split(' ').filter { it.isNotBlank() }; return (words.firstOrNull { !titled(it) } ?: words.firstOrNull() ?: "").take(1) }

/* ——— Under the seam, and at the page's end ——— */
/** What goes with the deed: the first of them wider, side by side when they fit. */
@Composable private fun Beneath(deeds: List<Deed>) {
    val run = LocalRunner.current; val p = LocalPalette.current; val air = airs(p); val ruler = rememberRuler(); val style = plex(16, 24, FontWeight.Bold)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        val fit = deeds.fold(0.dp) { sum, d -> sum + ruler.wide(d.label, style) + 40.dp + (if (d.icon != null && deeds.size == 1) 28.dp else 0.dp) + 10.dp } - 10.dp <= maxWidth
        if (fit) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { deeds.forEachIndexed { i, d -> SoftPill(d.label, if (deeds.size == 1) d.icon else null, if (i == 0) air.soft2 else air.soft, if (i == 0) Modifier.weight(1f) else Modifier) { run.perform(d.action) } } }
        else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { deeds.forEachIndexed { i, d -> SoftPill(d.label, d.icon, if (i == 0) air.soft2 else air.soft, Modifier.fillMaxWidth()) { run.perform(d.action) } } }
    }
}
@Composable internal fun SoftPill(label: String, icon: String?, ground: Color, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current; val touch = once(onClick)
    Row(modifier.semantics { role = Role.Button }.clip(RoundedCornerShape(26.dp)).background(ground).pressable(onClick = touch).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(iconOf(it), null, tint = p.accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Words(label, color = p.accent, style = plex(16, 24, FontWeight.Bold), textAlign = TextAlign.Center)
    }
}
/** The page's last words: what is seldom done, and what refuses, each with its own question as before. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Ends(deeds: List<Deed>, modifier: Modifier = Modifier) {
    if (deeds.isEmpty()) return
    val run = LocalRunner.current; val p = LocalPalette.current
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { deeds.forEach { d -> val touch = once { run.perform(d.action) }; Box(Modifier.semantics { role = Role.Button }.pressable(onClick = touch).heightIn(min = 44.dp).padding(horizontal = 12.dp), Alignment.Center) { Words(d.label, color = if (d.faint) p.muted else p.accent, style = plex(15, 26, FontWeight.SemiBold), textAlign = TextAlign.Center) } } }
}
