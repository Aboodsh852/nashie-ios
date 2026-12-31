package org.alerteqaa.nashie

import android.graphics.BlurMaskFilter
import android.view.View
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * «سماءٌ وصفحة»: what every home is made of. The sky, one field of the logo's blue behind the phone's own bar, with the
 * greeting, one drawn scene, one sentence; the page, white, that rises over it with one wide hill for an edge; and one
 * button on the hill's crest. Scrolled, the sky goes at half the page's speed and fades, and the button passes into a
 * slim bar. The numbers are the design's own (docs/design-1.5/SPEC.md).
 */

/* ——— Colours and letters ——— */
/** A home's colours, by day and by night: all of them the logo's blue and green, and their tints. */
@Immutable internal class Airs(val sky: List<Color>, val middle: Float, val page: Color, val soft: Color, val soft2: Color, val greenSoft: Color, val tileA: Color, val tileB: Color, val dock: Color, val line: Color)
private val DAY_AIR = Airs(listOf(Brand.blueStrong, Brand.blue, Brand.skyEnd), 0.52f, Color.White, Brand.blue50, Brand.blue100, Brand.green100, Brand.blue100, Brand.green100, Color.White, Brand.lineSoft)
private val NIGHT_AIR = Airs(listOf(Brand.night, Brand.blueDeep, Brand.blueStrong), 0.56f, Brand.nightPaper, Brand.nightTint, Brand.nightRaised, Brand.nightRaised, Brand.nightTint, Brand.nightRaised, Brand.nightTint, Brand.nightLine)
internal fun airs(p: Palette): Airs = if (p.dark) NIGHT_AIR else DAY_AIR
/** On the sky: second words, and the small green word over the portion. */
internal val SkySecond = Brand.blue100
internal val SkyGreen = Brand.green200

private val WholeLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
/** Plex at a size and in a line of a height: a line is always as high as it says, so that a page can be reckoned before it is drawn. */
internal fun plex(size: Number, line: Number, weight: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Plex, fontSize = size.toFloat().sp, lineHeight = line.toFloat().sp, fontWeight = weight, lineHeightStyle = WholeLine)

/** How high a line of these letters is on this phone, in pixels. A phone set to larger letters does not enlarge every size alike: the line goes with its own letters, and not by a reckoning of its own. */
internal fun Density.lineOf(style: TextStyle): Float = style.fontSize.toPx() * (style.lineHeight.value / style.fontSize.value)
/** How far under the middle of their line the letters of Plex stand, for a size of one: they ask for 1.085 over their foot and 0.415 under it. */
private const val BASE = 0.335f
/**
 * Every line takes the height it is given, and no more. Left to itself the phone gives this alphabet one and a half times its
 * size whatever its line says, and pushes down all that stands under large words. The letters stand where the design has them,
 * by their own foot, and nothing of them is cut.
 */
internal fun Modifier.snug(style: TextStyle): Modifier = layout { measurable, limits ->
    val words = measurable.measure(limits.copy(minHeight = 0)); val line = lineOf(style)
    val own = (words.height / line).toInt().coerceAtLeast(1) * line; val high = maxOf(own.roundToInt(), limits.minHeight); val foot = words[FirstBaseline]
    val top = if (foot == AlignmentLine.Unspecified) (high - words.height) / 2 else ((high - own) / 2 + line / 2 + BASE * style.fontSize.toPx()).roundToInt() - foot
    layout(words.width, high) { words.place(0, top) }
}
/** Words of a home and of the new tools: [style] is made by [plex], and its lines are as high as it says. */
@Composable internal fun Words(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, style: TextStyle, textAlign: TextAlign? = null, softWrap: Boolean = true, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip) {
    Text(text, modifier.snug(style), color = color, style = style, textAlign = textAlign, softWrap = softWrap, maxLines = maxLines, overflow = overflow)
}
@Composable internal fun Words(text: AnnotatedString, modifier: Modifier = Modifier, color: Color = Color.Unspecified, style: TextStyle, textAlign: TextAlign? = null) {
    Text(text, modifier.snug(style), color = color, style = style, textAlign = textAlign)
}

/** Measures words before they are drawn: how wide they run, and how high they stand in a width. */
@Stable internal class Ruler(private val measurer: TextMeasurer, private val density: Density) {
    fun wide(text: String, style: TextStyle): Dp = with(density) { measurer.measure(text, style, softWrap = false, maxLines = 1).size.width.toDp() }
    fun high(text: String, style: TextStyle, within: Dp): Dp = with(density) { measurer.measure(text, style, constraints = Constraints(maxWidth = within.roundToPx().coerceAtLeast(1))).lineCount.let { count -> (count * lineOf(style)).toDp() } }
    /** A size of so many points exactly, whatever the phone does to its letters. */
    fun exact(size: Number): TextUnit = with(density) { size.toFloat().dp.toSp() }
    /** The height of one line of letters of a [size], on this phone and with its own size of letters. */
    fun line(size: Number, height: Number): Dp = with(density) { lineOf(plex(size, height)).toDp() }
}
@Composable internal fun rememberRuler(): Ruler { val measurer = rememberTextMeasurer(24); val density = LocalDensity.current; return remember(measurer, density) { Ruler(measurer, density) } }

/* ——— The room a home has ——— */
/** The screen, the phone's bar over it, and how much larger than usual its letters are. */
@Immutable internal class Room(val width: Dp, val height: Dp, val top: Dp, val letters: Float) {
    val wide: Boolean get() = width >= 600.dp
    /** Room for the page in two columns. */
    val two: Boolean get() = width >= 840.dp
    /** A phone on its side. */
    val low: Boolean get() = height < 480.dp
    val small: Boolean get() = !wide && (width < 380.dp || height < 700.dp)
    val large: Boolean get() = letters >= 1.2f
    /** On a wide screen what is in the sky keeps to its middle. */
    val box: Dp get() = if (wide) 520.dp else width
    /** How deep the hill falls from its crest to the edges. */
    val depth: Dp get() = if (width <= 480.dp) 42.dp else 56.dp
    /** With large letters the button is higher: a rug keeps the distance from it that the design gives. */
    val lift: Dp get() = if (large) 6.dp else 0.dp
}
@Composable internal fun SkyHost(content: @Composable (Room) -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val letters = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxSize().background(airs(LocalPalette.current).page)) { content(Room(maxWidth, maxHeight, top, letters)) }
}

/** The phone's clock and signs stand white over a sky, in both looks. Whoever was last to ask decides, and when no sky is left the look does. */
internal object Signs {
    private val asked = LinkedHashMap<Any, Boolean>()
    /** Whether they are to be dark; null when no sky is on the screen. */
    val dark: Boolean? get() = asked.values.lastOrNull()
    private fun show(view: View, night: Boolean) { view.context.activity()?.window?.let { WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = dark ?: !night } }
    fun ask(who: Any, dark: Boolean, view: View, night: Boolean) { asked[who] = dark; show(view, night) }
    fun leave(who: Any, view: View, night: Boolean) { asked.remove(who); show(view, night) }
}
/** [dark]: the bar of the page has covered the sky by day, and the signs are read on white. */
@Composable internal fun SkySigns(dark: Boolean) {
    val view = LocalView.current; val night = LocalPalette.current.dark
    val who = remember { Any() }; val nightNow by rememberUpdatedState(night)
    DisposableEffect(dark, night) { Signs.ask(who, dark, view, night); onDispose { } }
    DisposableEffect(who) { onDispose { Signs.leave(who, view, nightNow) } }
}

/* ——— Entering ——— */
/** What rises once when a home is first seen in this run of the app: its words, its scene, the page with its button, the thread of steps. */
@Stable internal class Entrance(seen: Boolean) {
    private val from = if (seen) 1f else 0f
    val words = Animatable(from); val scene = Animatable(from); val page = Animatable(from); val thread = Animatable(from)
    suspend fun run() = coroutineScope {
        launch { words.animateTo(1f, tween(260, 0, CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
        launch { scene.animateTo(1f, tween(420, 60, CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))) }
        launch { delay(120); page.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 160f)) }
        launch { thread.animateTo(1f, tween(320, 300, LinearOutSlowInEasing)) }
    }
}
private val entered = HashSet<String>()
@Composable internal fun rememberEntrance(place: String): Entrance {
    val still = rememberStill()
    val entrance = remember(place) { val first = entered.add(place); Entrance(still || !first) }
    LaunchedEffect(entrance) { entrance.run() }
    return entrance
}
/** Words fade in and rise a little; a scene, which rises further, fades as one picture. */
internal fun Modifier.risen(share: () -> Float, by: Dp = 8.dp): Modifier = graphicsLayer { val s = share(); alpha = s.coerceIn(0f, 1f); translationY = (1f - s) * by.toPx(); if (by <= 8.dp) compositingStrategy = CompositingStrategy.ModulateAlpha }

/* ——— Shadows, the sky and the hill ——— */
/** A shadow painted on a small picture of its own; where it is laid, and how large. */
private class Cast(val image: ImageBitmap, val at: IntOffset, val whole: IntSize)
/**
 * A soft shadow is painted once, and then only laid down: nothing is blurred again while the page moves. It is painted small,
 * for a blur has no edge to lose. [shape] is given how many times smaller it is.
 */
private fun cast(blur: Float, color: Color, left: Float, top: Float, wide: Float, high: Float, shape: (android.graphics.Canvas, android.graphics.Paint, Float) -> Unit): Cast? {
    if (wide < 1f || high < 1f) return null
    val sigma = blur / 2; val z = (sigma / 3f).coerceIn(1f, 6f); val w = ceil(wide / z).toInt(); val h = ceil(high / z).toInt()
    val image = ImageBitmap(w, h); val canvas = android.graphics.Canvas(image.asAndroidBitmap()); canvas.translate(-left / z, -top / z)
    val pen = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); pen.color = color.toArgb(); pen.maskFilter = BlurMaskFilter(((sigma / z - 0.5f) / 0.57735f).coerceAtLeast(0.2f), BlurMaskFilter.Blur.NORMAL)
    shape(canvas, pen, z)
    return Cast(image, IntOffset(left.roundToInt(), top.roundToInt()), IntSize((w * z).roundToInt(), (h * z).roundToInt()))
}
internal class Glow(val down: Dp, val blur: Dp, val color: Color)
/** Shadows under something round. [round]: its corner, half its height when null. */
internal fun Modifier.glowing(round: Dp?, vararg glows: Glow): Modifier = drawWithCache {
    val wide = size.width; val high = size.height; val corner = round?.toPx() ?: (high / 2)
    val casts = glows.mapNotNull { g ->
        val blur = g.blur.toPx(); val down = g.down.toPx(); val more = blur * 1.5f
        if (wide < 1f || high < 1f) null else cast(blur, g.color, -more, down - more, wide + 2 * more, high + 2 * more) { canvas, pen, z -> canvas.drawRoundRect(0f, down / z, wide / z, (down + high) / z, corner / z, corner / z, pen) }
    }
    onDrawBehind { casts.forEach { drawImage(it.image, dstOffset = it.at, dstSize = it.whole) } }
}
internal val LIFT_DAY = arrayOf(Glow(6.dp, 18.dp, Brand.navy.copy(alpha = 0.10f)), Glow(1.dp, 2.dp, Brand.navy.copy(alpha = 0.06f)))
private val DOCK_DAY = Glow(10.dp, 30.dp, Brand.navy.copy(alpha = 0.16f))
private val DOCK_NIGHT = Glow(10.dp, 30.dp, Color.Black.copy(alpha = 0.4f))
/** The dock floats over what runs on beneath it. */
internal fun Modifier.floating(night: Boolean): Modifier = glowing(26.dp, if (night) DOCK_NIGHT else DOCK_DAY)

internal fun Modifier.skyed(air: Airs): Modifier = drawWithCache {
    val brush = Brush.linearGradient(0f to air.sky[0], air.middle to air.sky[1], 1f to air.sky[2], start = Offset(size.width * 0.46f, 0f), end = Offset(size.width * 0.54f, size.height))
    onDrawBehind { drawRect(brush) }
}
/** Over the crest, the room its shadow needs. */
internal val HILL_LIFT = 32.dp
private val HillShade = Color(0xFF041A3E)
/** The page's own ground: one calm hill from edge to edge, its crest [HILL_LIFT] under the top of what this is laid on, and its shadow on the sky. */
internal fun Modifier.hilled(page: Color, depth: Dp): Modifier = drawWithCache {
    val w = size.width; val d = depth.toPx(); val crest = HILL_LIFT.toPx()
    // [z]: how many times smaller it is drawn.
    val hill = { y: Float, z: Float -> val a = w / z; val b = d / z; val t = y / z; Path().apply { moveTo(0f, t + b); cubicTo(a * 0.1641f, t + b * 0.3571f, a * 0.3282f, t, a * 0.5f, t); cubicTo(a * 0.6718f, t, a * 0.8359f, t + b * 0.3571f, a, t + b); lineTo(a, t + b + crest / z); lineTo(0f, t + b + crest / z); close() } }
    val shade = cast(20.dp.toPx(), HillShade.copy(alpha = 0.30f), 0f, 0f, w, crest + d) { canvas, pen, z -> canvas.drawPath(hill(crest - 6.dp.toPx(), z).asAndroidPath(), pen) }
    val edge = hill(crest, 1f)
    onDrawBehind {
        shade?.let { drawImage(it.image, dstOffset = it.at, dstSize = it.whole) }
        drawPath(edge, page)
        drawRect(page, Offset(0f, crest + d), Size(w, (size.height - crest - d).coerceAtLeast(0f)))
    }
}

/** The logo's blue where a panel or a page of the phone's own is deep, as a sky is. */
internal val DeepBlue = Brush.linearGradient(listOf(Brand.blueStrong, Brand.blue, Brand.skyEnd))

/* ——— What stands in a sky ——— */
/** From the left edge of the sky and from its top, as the design measures it. */
internal fun BoxScope.at(x: Dp, y: Dp): Modifier = Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(x, y)
/** The light behind a figure, with no edge of its own; [flat] presses it to an ellipse. */
@Composable internal fun BoxScope.Light(x: Dp, y: Dp, radius: Dp, strength: Float, entrance: Entrance? = null, flat: Float = 1f) {
    // Drawn from its own middle, for it may be wider than the screen.
    Box(at(x, y).size(1.dp).graphicsLayer { alpha = 0.7f + 0.3f * (entrance?.scene?.value ?: 1f).coerceIn(0f, 1f); compositingStrategy = CompositingStrategy.ModulateAlpha }.drawWithCache {
        val r = radius.toPx()
        val brush = Brush.radialGradient(0f to Brand.blue200.copy(alpha = strength), 0.46f to Brand.blue300.copy(alpha = strength * 0.42f), 1f to Brand.blue300.copy(alpha = 0f), center = Offset.Zero, radius = r)
        onDrawBehind { scale(1f, flat, Offset.Zero) { drawCircle(brush, r, Offset.Zero) } }
    })
}
/** The quiet rings that spread from a rug. */
@Composable internal fun BoxScope.Rings(x: Dp, y: Dp) {
    Canvas(at(0.dp, 0.dp).size(1.dp)) {
        RINGS.forEach { (radius, faint) -> val rx = radius.dp.toPx(); val ry = rx * 0.3f; drawOval(Color.White.copy(alpha = faint), Offset(x.toPx() - rx, y.toPx() - ry), Size(rx * 2, ry * 2)) }
    }
}
private val RINGS = listOf(128 to 0.055f, 196 to 0.04f, 276 to 0.035f, 366 to 0.03f)
/** The green rug under one figure or two; [alone]: the shadow of the one who sits on it. */
@Composable internal fun Rug(wide: Dp, modifier: Modifier = Modifier, alone: Boolean = true) {
    Canvas(modifier.size(wide, wide * 0.2156f)) {
        val k = size.width / 320f
        fun oval(cy: Float, rx: Float, ry: Float, color: Color, ring: Float = 0f) = drawOval(color, Offset((160 - rx) * k, (cy - ry) * k), Size(rx * 2 * k, ry * 2 * k), style = if (ring > 0f) Stroke(ring * k) else androidx.compose.ui.graphics.drawscope.Fill)
        oval(39f, 160f, 31.5f, Brand.green)
        oval(31.5f, 160f, 31.5f, Brand.green200)
        oval(31.5f, 143f, 26f, Brand.green, ring = 2.4f)
        if (alone) oval(37f, 99f, 17f, Brand.blueDeep.copy(alpha = 0.2f))
    }
}
/** The logo and the way to the account, one touch target. */
@Composable internal fun BoxScope.AccountPill(room: Room) {
    val nav = LocalNav.current
    Row(Modifier.align(Alignment.TopEnd).padding(top = room.top + 7.dp, end = 18.dp).semantics(mergeDescendants = true) { traversalIndex = 3f; role = Role.Button }.clip(RoundedCornerShape(26.dp)).background(Color.White.copy(alpha = 0.15f)).pressable { nav.push(Route("account", "الحساب")) }.height(44.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White), Alignment.Center) { Image(painterResource(R.drawable.nashie_mark), null, Modifier.size(24.dp)) }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Outlined.PersonOutline, "الحساب", tint = Color.White, modifier = Modifier.size(21.dp))
    }
}
/** What the pill and its margins leave of a line. */
internal fun Room.beside(): Dp = box - 24.dp - 18.dp - 81.dp - 12.dp

/** A name as large as its line allows: made smaller before it is given a second line, and never cut. The letters of a name stop growing at 1.25. */
@Immutable internal class Named(val style: TextStyle, val high: Dp)
internal fun Ruler.named(name: String, within: Dp, letters: Float, sizes: List<Pair<Int, Int>> = listOf(32 to 44, 28 to 40, 24 to 34)): Named {
    val cap = minOf(letters, 1.25f) / letters
    val styles = sizes.map { (size, line) -> plex(size * cap, line * cap, FontWeight.Bold) }
    val style = styles.firstOrNull { wide(name, it) <= within } ?: styles.last()
    return Named(style, high(name, style, within))
}
/** The greeting and the name under it; what stands after them follows from [high]. */
@Immutable internal class Greeted(val greet: String, val name: String, val pill: String?, val named: Named, val line: Boolean, val pillUnder: Boolean, val high: Dp)
internal fun Ruler.greeted(room: Room, greet: String, name: String, pill: String? = null, together: Boolean = false): Greeted {
    // On a small phone both stand on one line, when they fit it.
    if (together && wide(greet, plex(15, 24, FontWeight.Medium)) + 7.dp + wide(name, plex(21, 44, FontWeight.Bold)) <= room.beside()) {
        val under = pill != null
        return Greeted(greet, name, pill, Named(plex(21, 44, FontWeight.Bold), line(21, 44)), true, under, line(21, 44) + if (under) line(13, 26) + 2.dp else 0.dp)
    }
    val named = named(name, room.beside(), room.letters)
    val under = pill != null && wide(name, named.style) + 10.dp + wide(pill, plex(13, 26, FontWeight.SemiBold)) + 24.dp > room.beside()
    return Greeted(greet, name, pill, named, false, under, line(15, 24) + named.high + if (under) line(13, 26) + 2.dp else 0.dp)
}
@Composable internal fun BoxScope.Greeting(room: Room, said: Greeted, entrance: Entrance) {
    Column(Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp, start = 24.dp).width(room.beside()).risen({ entrance.words.value }).semantics(mergeDescendants = true) { heading() }) {
        if (said.line) Row(verticalAlignment = Alignment.CenterVertically) {
            Words(said.greet, color = SkySecond, style = plex(15, 24, FontWeight.Medium), softWrap = false); Spacer(Modifier.width(7.dp)); Words(said.name, color = Color.White, style = said.named.style, softWrap = false)
        } else {
            Words(said.greet, color = SkySecond, style = plex(15, 24, FontWeight.Medium))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Words(said.name, color = Color.White, style = said.named.style)
                if (said.pill != null && !said.pillUnder) { Spacer(Modifier.width(10.dp)); Pill(said.pill) }
            }
        }
        if (said.pill != null && said.pillUnder) { Spacer(Modifier.height(2.dp)); Pill(said.pill) }
    }
}
@Composable private fun Pill(text: String) { Words(text, Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 12.dp), color = Color.White, style = plex(13, 26, FontWeight.SemiBold)) }

/* ——— The one button, and the quiet line under it ——— */
/** What a home asks for now. [short]: its word in the slim bar; [say]: what a screen reader adds to it. */
internal class Act(val label: String, val icon: String?, val short: String = label.substringBefore(' ').removeSuffix(":"), val say: String? = null, val go: () -> Unit)
/** Under the button: something else to touch, or only something said ([go] null); [bold] is its part that matters, [done] puts a tick before it. */
internal class Quiet(val label: String, val bold: String? = null, val done: Boolean = false, val go: (() -> Unit)? = null)

/** Two quick touches are one: what a button does changes under the finger, and the second would undo the first. */
@Composable internal fun once(act: () -> Unit): () -> Unit {
    var rests by remember { mutableStateOf(false) }; val now by rememberUpdatedState(act)
    LaunchedEffect(rests) { if (rests) { delay(500); rests = false } }
    return { if (!rests) { rests = true; now() } }
}
@Composable internal fun Go(act: Act, on: Boolean, room: Room, modifier: Modifier, high: Dp = if (room.large) 68.dp else 60.dp, tap: () -> Unit) {
    val p = LocalPalette.current; val haptic = LocalHapticFeedback.current
    val glows = if (p.dark) arrayOf(Glow(2.dp, 4.dp, Brand.navy.copy(alpha = 0.14f))) else arrayOf(Glow(10.dp, 22.dp, Brand.greenDeep.copy(alpha = 0.28f)), Glow(2.dp, 4.dp, Brand.navy.copy(alpha = 0.14f)))
    Row(modifier.then(if (on) Modifier.semantics { traversalIndex = 1f; role = Role.Button; act.say?.let { contentDescription = "${act.label}. $it" } } else Modifier.clearAndSetSemantics { }).pressable(on) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); tap() }.glowing(null, *glows).clip(RoundedCornerShape(34.dp)).background(Brand.green).widthIn(min = 264.dp).heightIn(min = high).padding(horizontal = 30.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        act.icon?.let { Icon(iconOf(it), null, tint = Brand.navy, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
        Words(act.label, Modifier.weight(1f, fill = false), color = Brand.navy, style = plex(18, 26, FontWeight.Bold), textAlign = TextAlign.Center)
    }
}
@Composable private fun QuietLine(quiet: Quiet, modifier: Modifier) {
    val p = LocalPalette.current; val touch = once { quiet.go?.invoke() }
    Box(modifier.fillMaxWidth(), Alignment.Center) {
        if (quiet.go != null) Box(Modifier.semantics { role = Role.Button }.pressable(onClick = touch).heightIn(min = 44.dp).padding(horizontal = 20.dp), Alignment.Center) { Words(quiet.label, color = p.accent, style = plex(15, 26, FontWeight.SemiBold), textAlign = TextAlign.Center) }
        else if (quiet.done) Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) { Ticked(20.dp); Spacer(Modifier.width(7.dp)); Words(quiet.label, color = p.head, style = plex(15, 26, FontWeight.SemiBold)) }
        else Words(buildAnnotatedString {
            val from = quiet.bold?.let { quiet.label.indexOf(it) } ?: -1
            append(quiet.label)
            if (from >= 0) addStyle(SpanStyle(color = p.head, fontWeight = FontWeight.Bold), from, from + quiet.bold!!.length)
        }, Modifier.padding(top = 8.dp), color = p.muted, style = plex(15, 26, FontWeight.Medium), textAlign = TextAlign.Center)
    }
}
/** A navy tick on the logo's green: done. */
@Composable internal fun Ticked(size: Dp, modifier: Modifier = Modifier) { Box(modifier.size(size).clip(CircleShape).background(Brand.green), Alignment.Center) { Icon(Icons.Filled.Check, null, tint = Brand.navy, modifier = Modifier.size(size * 0.7f)) } }

/* ——— The frame ——— */
/**
 * A sky with its page, which scrolls. [place] names it, so that it rises only the first time; [crest] is the top of the hill,
 * where the button's middle is; [title] is what the slim bar says, and with none there is no bar. [waits]: nothing has come
 * yet, and the button is only its place. [full]: what is in the sky is as wide as the screen, on a wide one too, and is a picture: it goes under the page as it is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SkyPage(
    place: String, room: Room, crest: Dp, act: Act?, quiet: Quiet? = null, title: String? = null, waits: Boolean = false,
    scroll: ScrollState = rememberScrollState(), refreshing: Boolean = false, onRefresh: (() -> Unit)? = null, full: Boolean = false,
    sky: @Composable BoxScope.(Entrance) -> Unit, page: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current; val air = airs(p); val still = rememberStill(); val density = LocalDensity.current; val unit = density.density
    val entrance = rememberEntrance(place); val tap = once { act?.go?.invoke() }
    val bar = room.top + 57.dp
    // Scrolled this far, the button comes under the bar and passes into it.
    val meets = with(density) { (crest - 30.dp - bar).toPx() }
    val barred = title != null; val acts = act != null
    val shown: (Int) -> Float = { s -> if (!barred) 0f else if (still) (if (s >= meets) 1f else 0f) else ((s - meets) / (36 * unit) + 1f).coerceIn(0f, 1f) }
    val docked: (Int) -> Float = { s -> if (!barred || !acts) 0f else if (still) (if (s >= meets) 1f else 0f) else ((s - meets) / (24 * unit)).coerceIn(0f, 1f) }
    val seen by remember(meets, barred, still) { derivedStateOf { shown(scroll.value) > 0f } }
    val over by remember(meets, barred, still) { derivedStateOf { shown(scroll.value) >= 0.5f } }
    val inBar by remember(meets, barred, acts, still) { derivedStateOf { docked(scroll.value) >= 0.5f } }
    SkySigns(dark = over && !p.dark)
    val foot = LocalDock.current.let { if (it > 0.dp) it else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() }
    val body: @Composable () -> Unit = {
        Layout({
            Box(Modifier.graphicsLayer { translationY = if (still) 0f else scroll.value * 0.5f; clip = true }.skyed(air)) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (still || full) 1f else (1f - scroll.value / (260 * unit)).coerceIn(0f, 1f) }, Alignment.TopCenter) { Box(Modifier.width(if (full) room.width else room.box).fillMaxHeight()) { sky(entrance) } }
            }
            Box(Modifier.graphicsLayer { translationY = (1f - entrance.page.value) * 24.dp.toPx() }.hilled(air.page, room.depth))
            Column(Modifier.graphicsLayer { translationY = (1f - entrance.page.value) * 24.dp.toPx() }.padding(horizontal = 24.dp)) {
                if (quiet != null) { Spacer(Modifier.height(4.dp)); QuietLine(quiet, Modifier.semantics { traversalIndex = 2f }) }
                Column(Modifier.fillMaxWidth().semantics { isTraversalGroup = true; traversalIndex = 4f }, content = page)
                Spacer(Modifier.height(24.dp + foot))
            }
            when {
                act != null -> Go(act, !inBar, room, Modifier.graphicsLayer { val e = entrance.page.value; val s = 0.94f + 0.06f * e; scaleX = s; scaleY = s; translationY = (1f - e) * 24.dp.toPx(); alpha = 1f - docked(scroll.value); compositingStrategy = CompositingStrategy.ModulateAlpha }, tap = tap)
                waits -> Box(Modifier.size(264.dp, 60.dp).clip(CircleShape).background(Brand.green200))
                else -> Spacer(Modifier)
            }
        }, Modifier.fillMaxSize().verticalScroll(scroll)) { parts, limits ->
            val wide = limits.maxWidth; val top = crest.roundToPx()
            val go = parts[3].measure(Constraints(maxWidth = (wide - 48.dp.roundToPx()).coerceAtLeast(0)))
            val text = parts[2].measure(Constraints.fixedWidth(minOf(wide, (if (room.two) 896.dp else 608.dp).roundToPx())))
            val from = top + go.height / 2
            val whole = maxOf(from + text.height, room.height.roundToPx()); val lift = HILL_LIFT.roundToPx()
            val above = parts[0].measure(Constraints.fixed(wide, top + (room.depth + 8.dp).roundToPx()))
            val ground = parts[1].measure(Constraints.fixed(wide, whole - top + lift))
            layout(wide, whole) { above.place(0, 0); ground.place(0, top - lift); text.place((wide - text.width) / 2, from); go.place((wide - go.width) / 2, top - go.height / 2) }
        }
    }
    Box(Modifier.fillMaxSize().background(air.page)) {
        if (onRefresh == null) body() else {
            val pull = rememberPullToRefreshState()
            PullToRefreshBox(refreshing, onRefresh, Modifier.fillMaxSize(), state = pull, indicator = { PullToRefreshDefaults.Indicator(pull, refreshing, Modifier.align(Alignment.TopCenter).padding(top = room.top), containerColor = air.sky[0], color = Color.White) }) { body() }
        }
        if (seen && title != null) Row(Modifier.fillMaxWidth().graphicsLayer { alpha = shown(scroll.value) }.background(air.page).drawBehind { drawRect(air.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.pointerInput(Unit) { detectTapGestures { } }.padding(top = room.top + 5.dp, bottom = 8.dp, start = 24.dp, end = 14.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(title, Modifier.weight(1f), color = p.head, style = plex(18, 44, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (act != null) Row(Modifier.graphicsLayer { alpha = docked(scroll.value) }.then(if (inBar) Modifier.semantics { role = Role.Button; contentDescription = act.label } else Modifier.clearAndSetSemantics { }).clip(CircleShape).background(Brand.green).pressable(inBar, tap).heightIn(min = 44.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                act.icon?.let { Icon(iconOf(it), null, tint = Brand.navy, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(7.dp)) }
                Words(act.short, color = Brand.navy, style = plex(15, 26, FontWeight.Bold), softWrap = false)
            }
        }
    }
}

/** A sky that stays where it is, for what is done on the page under it. */
@Composable internal fun SkyOver(room: Room, crest: Dp, depth: Dp, sky: @Composable BoxScope.() -> Unit, page: @Composable BoxScope.() -> Unit) {
    val air = airs(LocalPalette.current)
    SkySigns(dark = false)
    Box(Modifier.fillMaxSize().background(air.page)) {
        Box(Modifier.fillMaxWidth().height(crest + depth + 8.dp).then(if (depth < room.depth) Modifier.lowSky(air) else Modifier.skyed(air)), Alignment.TopCenter) { Box(Modifier.width(if (depth < room.depth) room.width else room.box).fillMaxHeight(), content = sky) }
        Box(Modifier.fillMaxSize().padding(top = (crest - HILL_LIFT).coerceAtLeast(0.dp)).hilled(air.page, depth))
        Box(Modifier.fillMaxSize().padding(top = crest), Alignment.TopCenter) { Box(Modifier.widthIn(max = 608.dp).fillMaxSize(), content = page) }
    }
}
/** The round way out at the start of a sky's top line, or another round tool at its end. */
@Composable internal fun SkyTool(icon: String, about: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.semantics { role = Role.Button }.clip(CircleShape).background(Color.White.copy(alpha = 0.15f)).pressable(onClick = onClick).size(44.dp), Alignment.Center) { Icon(iconOf(icon), about, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

/* ——— What a page is made of ——— */
/** A section's heading, its line, and what may be done to the whole of it. */
@Composable internal fun Head(title: String, sub: String? = null, top: Dp = 32.dp, action: String? = null, onAction: () -> Unit = {}) {
    val p = LocalPalette.current; val air = airs(p)
    Row(Modifier.fillMaxWidth().padding(top = top), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) { Words(title, color = p.head, style = plex(20, 30, FontWeight.Bold)); if (!sub.isNullOrBlank()) Words(sub, color = p.muted, style = plex(14, 22)) }
        if (action != null) Box(Modifier.padding(start = 12.dp).semantics { role = Role.Button }.pressable(onClick = onAction).padding(vertical = 2.dp).clip(CircleShape).background(air.soft2).heightIn(min = 40.dp).padding(horizontal = 16.dp), Alignment.Center) { Words(action, color = p.accent, style = plex(14, 22, FontWeight.Bold)) }
    }
}
/** A wide soft button in the page: the rest of a list, or something done once at its end. */
@Composable internal fun SoftButton(label: String, modifier: Modifier = Modifier, icon: String? = null, green: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current; val air = airs(p); val ink = if (green) p.head else p.accent
    Row(modifier.fillMaxWidth().semantics { role = Role.Button }.clip(RoundedCornerShape(26.dp)).background(if (green) air.greenSoft else air.soft2).pressable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(iconOf(it), null, tint = ink, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Words(label, color = ink, style = plex(16, 24, FontWeight.Bold), textAlign = TextAlign.Center)
    }
}
/** A line of words that can be touched, in the middle of the page. */
@Composable internal fun QuietTouch(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth(), Alignment.Center) { Box(Modifier.semantics { role = Role.Button }.pressable(onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 20.dp), Alignment.Center) { Words(label, color = LocalPalette.current.accent, style = plex(15, 26, FontWeight.SemiBold), textAlign = TextAlign.Center) } }
}
/** A tool as a picture with its two words; with large letters it lies down, its words at the start and its picture at the end. [art] is drawn in a box of 144 by 84. */
@Composable internal fun Tile(title: String, line: String, ground: Color, high: Dp, lying: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit, art: DrawScope.() -> Unit) {
    val p = LocalPalette.current
    val base = modifier.semantics(mergeDescendants = true) { role = Role.Button }.clip(RoundedCornerShape(26.dp)).background(ground).pressable(onClick = onClick)
    if (lying) Row(base.fillMaxWidth().heightIn(min = 104.dp).padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Words(title, color = p.head, style = plex(16.5f, 24, FontWeight.Bold)); Words(line, color = p.muted, style = plex(14, 20)) }
        Spacer(Modifier.width(14.dp)); Canvas(Modifier.size(104.dp, 61.dp)) { fitted(art) }
    } else Box(base.height(high)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 16.dp, start = 12.dp, end = 12.dp)) { val w = minOf(maxWidth, 144.dp); Canvas(Modifier.size(w, w * (84f / 144f))) { fitted(art) } }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 8.dp, bottom = 13.dp)) { Words(title, color = p.head, style = plex(16.5f, 24, FontWeight.Bold)); Words(line, color = p.muted, style = plex(14, 20)) }
    }
}
private fun DrawScope.fitted(art: DrawScope.() -> Unit) { val k = size.width / 144f; scale(k, k, Offset.Zero) { art() } }
/** A thin bar that fills to its share. */
@Composable internal fun ThinBar(share: Float) { val p = LocalPalette.current; Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(airs(p).soft2)) { Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Brand.green)) } }
internal fun DrawScope.tick(x: Float, y: Float, size: Float, color: Color, width: Float) {
    drawPath(Path().apply { moveTo(x - size * 0.45f, y + size * 0.02f); lineTo(x - size * 0.12f, y + size * 0.36f); lineTo(x + size * 0.48f, y - size * 0.32f) }, color, style = Stroke(width, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}
