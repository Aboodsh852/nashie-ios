package org.alerteqaa.nashie

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * The real garden: pictures taken by one camera under one sun (assets/garden, laid by garden.json as its PLACING says). The
 * ground is on the screen first; the trees come out of it when they are ready; then the whole of it is one picture, kept while
 * he comes and goes, and let go when he has been away for long. Every length here is in points of a scene [w] by [h]; a
 * picture is measured in its own pixels, and its name is read from garden.json, so that one taken again only takes its place.
 */

/* ——— What garden.json says, in plain reckoning ——— */
/** One picture: its size, where it touches the ground, how many of its pixels are a metre, how tall what is in it is, and its height against a whole tree's. */
internal class Picture(val name: String, val wide: Float, val high: Float, val foot: Pair<Float, Float>?, val metre: Float, val tall: Float, val share: Float, val at: Pair<Float, Float>, val board: List<Pair<Float, Float>>) { val file: String get() = "garden/$name.webp" }
/** Where something he bought stands: shares of the scene, and its height in it, or its width when it is in the sky. */
internal class Thing(val name: String, val xs: List<Float>, val y: Float, val high: Float, val wide: Float)
/** A picture in its place: its foot at [x] and [y], [scale] points to each of its pixels, [veil] of air before it. [tree]: which juz it is, or less than nothing. [lit]: it is a picture of the night already. */
internal class Laid(val picture: Picture, val x: Float, val y: Float, val scale: Float, val veil: Float, val tree: Int, val row: Int, val lit: Boolean)
/** By the server's names; a thing not named here has the picture's own. */
private val BOUGHT = mapOf("flowers" to "roses", "palm" to "palm-pot")
private val SKY = setOf("moon", "stars"); private const val HORIZON = 0.335f; private const val WIDE = 390f; private const val HIGH = 548f
private val LUMA = floatArrayOf(0.2126f, 0.7152f, 0.0722f)

internal class GardenBook(json: JsonObject) {
    private fun numbers(o: JsonObject, key: String): List<Float> = o.get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.filter { it.isJsonPrimitive }?.map { it.asFloat } ?: o.d(key)?.let { listOf(it.toFloat()) } ?: emptyList()
    private fun pair(of: List<Float>): Pair<Float, Float>? = if (of.size < 2) null else of[0] to of[1]
    /** How many metres a whole tree is. */
    val whole: Float = (json.d("whole") ?: 4.2).toFloat()
    private val faded: Float = (json.o("night")?.d("saturation") ?: 0.44).toFloat()
    private val dark: List<Float> = json.o("night")?.let { numbers(it, "multiply") }?.takeIf { it.size == 3 } ?: listOf(0.33f, 0.5f, 0.83f)
    private val haze: List<Float> = numbers(json, "haze").takeIf { it.size == 3 } ?: listOf(0.7f, 0.82f, 0.93f)
    val pictures: Map<String, Picture> = json.o("pictures")?.let { all -> all.keySet().mapNotNull { name -> all.o(name)?.let { p ->
        val size = numbers(p, "size"); val board = p.get("board")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { c -> c.takeIf { it.isJsonArray }?.asJsonArray?.takeIf { it.size() == 2 }?.let { it[0].asFloat to it[1].asFloat } } ?: emptyList()
        if (size.size < 2) null else name to Picture(name, size[0], size[1], pair(numbers(p, "foot")), (p.d("ppm") ?: 1.0).toFloat(), (p.d("tall") ?: 1.0).toFloat(), (p.d("high") ?: 0.0).toFloat(), pair(numbers(p, "at")) ?: (0f to 0f), board)
    } }.toMap() } ?: emptyMap()
    val things: Map<String, Thing> = json.o("things")?.let { all -> all.keySet().mapNotNull { name -> all.o(name)?.let { t -> name to Thing(name, numbers(t, "x"), (t.d("y") ?: 0.0).toFloat(), (t.d("high") ?: 0.0).toFloat(), (t.d("wide") ?: 0.0).toFloat()) } }.toMap() } ?: emptyMap()

    /** The [i]-th juz kept is a tree of its own kind, of two of them in turn; the one that grows is younger, by how much of it is held. */
    fun nameOf(i: Int, juz: Int, part: Float): String { val kind = KINDS[i % KINDS.size]; return if (i < juz) "$kind-5" + (if (i / KINDS.size % 2 == 0) "a" else "b") else "$kind-" + if (part < 0.15f) 1 else if (part < 0.45f) 2 else if (part < 0.75f) 3 else 4 }
    /** How high the tree of [s] stands, in points: a palm is above an olive, and a pergola under both. */
    fun highOf(s: Stand, juz: Int, part: Float): Float = if (s.i < juz) s.high * (pictures[nameOf(s.i, juz, part)]?.share ?: 1f) else s.high * (pictures["${KINDS[s.i % KINDS.size]}-4"]?.share ?: 1f) * grownBy(part)
    /** Everything that stands in a scene, the farthest first, and the seeds that wait before all of it. */
    fun laid(juz: Int, part: Float, has: Set<String>, night: Boolean, w: Float, h: Float): List<Laid> {
        val k = gardenScale(w, h); val n = juz + if (part > 0f) 1 else 0; val names = has.map { BOUGHT[it] ?: it }.toSet()
        val trees = gardenPlaces(n, w, h).mapNotNull { s -> pictures[nameOf(s.i, juz, part)]?.let { p -> Laid(p, s.x, s.y, if (s.i < juz) s.high / whole / p.metre else highOf(s, juz, part) / (p.tall * p.metre), airAt(s.y / h), s.i, s.row, false) } }
        val bought = things.values.filter { it.name in names && it.name !in SKY && it.high > 0f }.flatMap { t ->
            val lit = night && "${t.name}-lit" in pictures; val p = pictures[if (lit) "${t.name}-lit" else t.name]
            if (p == null) emptyList() else t.xs.map { x -> Laid(p, x * w, t.y * h, t.high * k / (p.tall * p.metre), if (t.y < HORIZON) 0f else airAt(t.y), -1, 0, lit) }
        }
        val seed = pictures["seed"]; val seeds = if (seed == null) emptyList() else List(minOf(3, 30 - n).coerceAtLeast(0)) { j -> Laid(seed, w * (0.9f - 0.17f * j), h * 0.952f - (j % 2) * 6 * k, 22 * k / (seed.tall * seed.metre), 0f, -1, 0, false) }
        return (trees + bought).sortedBy { it.y } + seeds
    }
    /** The air between us and what is far, and the night over all of it, as one matrix of colours; null when neither changes anything. */
    fun tone(veil: Float, night: Boolean): FloatArray? {
        if (veil <= 0f && !night) return null
        val s = if (night) faded else 1f; val grey = haze[0] * LUMA[0] + haze[1] * LUMA[1] + haze[2] * LUMA[2]; val m = FloatArray(20)
        for (c in 0..2) { val k = if (night) dark[c] else 1f; for (o in 0..2) m[c * 5 + o] = k * (1f - veil) * ((if (o == c) s else 0f) + (1f - s) * LUMA[o]); m[c * 5 + 4] = k * veil * (s * haze[c] + (1f - s) * grey) * 255f }
        m[18] = 1f; return m
    }
}
internal fun grownBy(part: Float): Float = 0.18f + 0.78f * part.coerceIn(0f, 1f)
/** How much of the sky's colour lies over what stands at this share of the scene. */
internal fun airAt(y: Float): Float = 0.15f * ((0.74f - y) / 0.27f).coerceIn(0f, 1f).pow(1.2f)
/** The ground's picture against its own 390 points: it covers the scene both ways. */
internal fun groundScale(w: Float, h: Float): Float = maxOf(w / WIDE, h / HIGH)
/** Which share of the ground's picture is at [y] of the scene; its horizon is at the scene's own on every screen. */
internal fun groundShare(y: Float, w: Float, h: Float): Float { val all = HIGH * groundScale(w, h); return (y + HORIZON * (all - h)) / all }

/** How high the scene is and how far it is let down, so that the words stand over the deep of the sky: [words] is where they end, [most] the height a scene has when they are short. */
internal fun gardenRoom(words: Float, most: Float, w: Float, top: (Float) -> Float): Pair<Float, Float> {
    fun deep(h: Float): Float { val all = HIGH * groundScale(w, h); return DEEP * all - HORIZON * (all - h) }
    val over = (words - deep(most)).coerceIn(0f, 0.18f * most); val h = most - 0.65f * over
    return h to maxOf(0f, minOf(words - deep(h), 0.18f * most), words + 8f - top(h))
}
private const val DEEP = 0.195f
/** How much of the logo's deep blue is laid over the sky for white words that end at this share of the ground's picture: nothing where it is deep already, and more as the clouds come near. 4.5 to 1 at the least, by the lightest of every row. */
internal fun skyShade(share: Float): Float { val at = SHADES.indexOfFirst { share <= it.first }; if (at == 0) return 0f; if (at < 0) return SHADES.last().second; val (a, from) = SHADES[at - 1]; val (b, to) = SHADES[at]; return from + (to - from) * (share - a) / (b - a) }
private val SHADES = listOf(0.14f to 0f, 0.17f to 0.28f, 0.195f to 0.53f, 0.22f to 0.68f, 0.26f to 0.72f)

/* ——— The pictures, and the one they become ——— */
/** What a scene is of: the same of these is the same picture. [down]: how much sky is over it; [more]: how much ground under it, where the page's hill falls away; [dense]: its pixels to a point. */
internal data class SceneOf(val juz: Int, val part: Float, val decor: Set<String>, val night: Boolean, val name: String, val wide: Float, val high: Float, val down: Float, val more: Float, val dense: Float) { val all: Float get() = down + high + more }
/** As sharp as the screen, but never so large that a small phone has no room for it: the whole is one picture of some eleven megabytes at the most, and seven where memory is short. */
internal fun denseOf(context: Context, density: Float, wide: Float, all: Float): Float {
    val phone = context.getSystemService(ActivityManager::class.java); val poor = phone == null || phone.isLowRamDevice || phone.memoryClass <= 192
    return minOf(density, sqrt((if (poor) 1_750_000f else 2_800_000f) / (wide * all).coerceAtLeast(1f)))
}
/** A picture as it was read, and smaller ones made of it by halves, so that a leaf far off does not glitter. */
internal class Held(val full: Bitmap) {
    init { full.setHasMipMap(true) }
    val image: ImageBitmap = full.asImageBitmap(); private val halves = mutableListOf(full)
    fun by(ratio: Float): Bitmap { var at = 0; var r = ratio; while (r < 0.5f && at < 4) { at++; r *= 2 }; while (halves.size <= at) halves += halves.last().let { Bitmap.createScaledBitmap(it, (it.width / 2).coerceAtLeast(1), (it.height / 2).coerceAtLeast(1), true) }; return halves[at] }
}
/** One picture that stands in the scene, ready to be drawn. */
internal class Stood(val laid: Laid, val held: Held, tone: FloatArray?) { val plain = tone?.let { ColorMatrixColorFilter(it) }; val filter = tone?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }

internal object Gardens {
    private var book: GardenBook? = null
    @Volatile private var kept: Pair<SceneOf, ImageBitmap>? = null
    private var open = 0; private var going: Job? = null
    private val works = AtomicInteger(0)
    /** Nothing is being read, laid or growing. */
    val resting: Boolean get() = works.get() == 0
    fun working(on: Boolean) { if (on) works.incrementAndGet() else works.decrementAndGet() }
    @Synchronized fun book(context: Context): GardenBook = book ?: GardenBook(context.assets.open("garden/garden.json").bufferedReader().use { JsonParser.parseReader(it).asJsonObject }).also { book = it }
    fun kept(of: SceneOf): ImageBitmap? = kept?.takeIf { it.first == of }?.second
    /** The garden as it was last seen, whatever its size. */
    fun last(): ImageBitmap? = kept?.second
    fun keep(of: SceneOf, image: ImageBitmap) { kept = of to image }
    /** He is in his garden: it stays. Three minutes after he has left it, it is let go. */
    fun enter() { open++; going?.cancel(); going = null }
    fun leave() { open = (open - 1).coerceAtLeast(0); if (open == 0) { going?.cancel(); going = Api.background.launch { delay(180_000); if (open == 0) kept = null } } }
    /** The phone asks for memory: a garden no one looks at is given back. */
    fun trim() { if (open == 0) kept = null }
    fun forget() { kept = null }

    private fun pen() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    /** Read at the size it is shown, never whole: first by halves as it is unpacked, then the rest of the way. */
    private fun read(context: Context, picture: Picture, wide: Float): Bitmap? {
        val to = ceil(wide).toInt().coerceAtLeast(1); val whole = picture.wide.roundToInt(); val how = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inMutable = picture.board.isNotEmpty() }
        var by = 1; while (whole / (by * 2) >= to) by *= 2
        how.inSampleSize = by; if (whole / by > to) { how.inScaled = true; how.inDensity = whole; how.inTargetDensity = to * by }
        return runCatching { context.assets.open(picture.file).use { BitmapFactory.decodeStream(it, null, how) } }.getOrNull()
    }
    /** The meadow and its sky, with what lies in them: the stream, and by night the stars and the crescent he has. */
    suspend fun ground(context: Context, of: SceneOf): Bitmap? = withContext(Dispatchers.Default) {
        val laws = book(context); val d = of.dense; val z = groundScale(of.wide, of.high); val picture = laws.pictures[if (of.night) "ground-night" else "ground-day"]
        val across = WIDE * z; val left = (of.wide - across) / 2; val top = of.down - HORIZON * (HIGH * z - of.high); val base = picture?.let { read(context, it, across * d) }
        if (picture == null || base == null) return@withContext null
        val tall = across * picture.high / picture.wide; val foot = top + tall; val out = runCatching { Bitmap.createBitmap((of.wide * d).roundToInt().coerceAtLeast(1), (of.all * d).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888) }.getOrNull() ?: return@withContext null
        val on = android.graphics.Canvas(out); val pen = pen(); val l = left * d; val r = (left + across) * d; val t = (top * d).roundToInt().toFloat()
        // Over the picture's own sky, more of the same.
        if (t > 0f) on.drawBitmap(base, Rect(0, 0, base.width, 1), RectF(l, 0f, r, t + 1f), pen)
        if (foot >= of.all) on.drawBitmap(base, null, RectF(l, t, r, foot * d), pen)
        else {
            // The page's hill falls away at both sides, lower than the scene: the grass at our feet, under the stream, is drawn out as far.
            val row = (base.height * 0.78f).roundToInt(); val cut = (t + tall * d * row / base.height).roundToInt().toFloat()
            on.drawBitmap(base, Rect(0, 0, base.width, row), RectF(l, t, r, cut), pen); on.drawBitmap(base, Rect(0, row, base.width, base.height), RectF(l, cut, r, of.all * d), pen)
        }
        base.recycle()
        fun lay(name: String, x: Float, y: Float, wide: Float, tone: FloatArray?) {
            val one = laws.pictures[name] ?: return; val image = read(context, one, wide * d) ?: return
            pen.colorFilter = tone?.let { ColorMatrixColorFilter(it) }; on.drawBitmap(image, null, RectF(x * d, y * d, (x + wide) * d, (y + wide * one.high / one.wide) * d), pen); pen.colorFilter = null; image.recycle()
        }
        if (of.night && "stars" in of.decor) lay("stars", left, 0f, across, null)
        val moon = laws.things["moon"]
        if (of.night && "moon" in of.decor && moon != null) { val wide = moon.wide * z; lay("moon", of.wide * (moon.xs.firstOrNull() ?: 0.17f) - wide / 2, of.down + of.high * moon.y - wide / 2, wide, null) }
        if ("stream" in of.decor) laws.pictures["stream"]?.let { s -> val point = across / picture.wide; lay("stream", left + s.at.first * point, t / d + s.at.second * point, s.wide * point, laws.tone(0f, of.night)) }
        out
    }
    /** What stands in the scene, each picture read once, as large as it is anywhere in it. */
    suspend fun stood(context: Context, of: SceneOf): List<Stood> = withContext(Dispatchers.Default) {
        val laws = book(context); val all = laws.laid(of.juz, of.part, of.decor, of.night, of.wide, of.high); val held = HashMap<String, Held>()
        for ((name, same) in all.groupBy { it.picture.name }) { currentCoroutineContext().ensureActive(); val picture = same[0].picture; read(context, picture, picture.wide * same.maxOf { it.scale } * of.dense)?.let { image -> if (picture.board.isNotEmpty()) sign(context, picture, image, of.name); held[name] = Held(image) } }
        all.mapNotNull { l -> held[l.picture.name]?.let { Stood(l, it, if (l.lit) null else laws.tone(l.veil, of.night)) } }
    }
    /** His name on the board of the sign, in one line, as large as it holds. */
    private fun sign(context: Context, picture: Picture, on: Bitmap, name: String) {
        if (name.isBlank() || !on.isMutable) return
        val k = on.width / picture.wide; val xs = picture.board.map { it.first * k }; val ys = picture.board.map { it.second * k }; val wide = xs.max() - xs.min(); val high = ys.max() - ys.min()
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3B2A1C.toInt(); textAlign = Paint.Align.CENTER; typeface = runCatching { ResourcesCompat.getFont(context, R.font.plex_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD; textSize = high * 0.6f }
        val runs = pen.measureText(name); if (runs > wide * 0.88f) pen.textSize *= wide * 0.88f / runs
        android.graphics.Canvas(on).drawText(name, (xs.max() + xs.min()) / 2, (ys.max() + ys.min()) / 2 - (pen.ascent() + pen.descent()) / 2, pen)
    }
    /** All of it on the ground, as one picture. [alone]: the ground is on no screen, and may be drawn on itself. */
    suspend fun whole(of: SceneOf, ground: Bitmap, all: List<Stood>, alone: Boolean): ImageBitmap? = withContext(Dispatchers.Default) {
        val out = (if (alone) ground else runCatching { ground.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull()) ?: return@withContext null
        val on = android.graphics.Canvas(out); val pen = pen(); val d = of.dense
        for (s in all) {
            currentCoroutineContext().ensureActive()
            val l = s.laid; val z = l.scale * d; val x = l.x * d - (l.picture.foot?.first ?: 0f) * z; val y = (of.down + l.y) * d - (l.picture.foot?.second ?: 0f) * z; val wide = l.picture.wide * z
            pen.colorFilter = s.plain; on.drawBitmap(s.held.by(wide / s.held.full.width), null, RectF(x, y, x + wide, y + l.picture.high * z), pen)
        }
        out.asImageBitmap().also { keep(of, it) }
    }
}

/** One picture on the screen itself, while it grows out of the ground about its own foot. */
private fun DrawScope.stand(s: Stood, down: Float, unit: Float, grown: Float, seen: Float) {
    if (grown <= 0f || seen <= 0f) return
    val l = s.laid; val image = s.held.image; val r = image.width / l.picture.wide; val z = l.scale * unit * grown / r
    withTransform({ translate(l.x * unit, (down + l.y) * unit); scale(z, z, Offset.Zero); translate(-(l.picture.foot?.first ?: 0f) * r, -(l.picture.foot?.second ?: 0f) * r) }) { drawImage(image, Offset.Zero, seen, colorFilter = s.filter) }
}
/**
 * The garden on the screen. [from]: how many juz were here when it was last seen, when there are more now: then only the new
 * trees grow, slowly, and the phone says so with a tick; null: all of them do, the first time in this run of the app.
 * [rests]: it is only looked at. What was on the screen stays there until what comes after it is whole.
 */
@Composable internal fun RealGarden(of: SceneOf, modifier: Modifier = Modifier, from: Int? = null, rests: Boolean = false, done: () -> Unit = {}) {
    val context = LocalContext.current; val haptic = LocalHapticFeedback.current; val still = rememberStill() || rests; val since by rememberUpdatedState(from); val told by rememberUpdatedState(done)
    var whole by remember { mutableStateOf(Gardens.kept(of)) }; var ground by remember { mutableStateOf<ImageBitmap?>(null) }; var stands by remember { mutableStateOf<List<Stood>>(emptyList()) }; var fresh by remember { mutableStateOf<Int?>(null) }; var arrives by remember { mutableStateOf(true) }
    val time = remember { Animatable(1f) }; val fade = remember { Animatable(0f) }
    DisposableEffect(Unit) { Gardens.enter(); onDispose { Gardens.leave() } }
    LaunchedEffect(of) {
        Gardens.working(true)
        try {
            val seen = since; val before = whole; val ready = Gardens.kept(of); val grows = !still && (before == null || seen != null)
            if (ready != null) { whole = ready; ground = null; stands = emptyList() }
            else {
                val base = Gardens.ground(context, of) ?: return@LaunchedEffect
                // The ground alone is there at once; one garden that takes another's place comes only whole.
                if (before == null) { stands = emptyList(); ground = base.asImageBitmap(); if (still) fade.snapTo(1f) else launch { fade.animateTo(1f, tween(160)) } }
                val all = Gardens.stood(context, of)
                if (grows) {
                    val next = async { Gardens.whole(of, base, all, alone = false) }
                    time.snapTo(0f); fresh = seen; arrives = before == null; stands = all; ground = base.asImageBitmap(); if (before != null) fade.snapTo(1f)
                    time.animateTo(1f, tween(if (seen != null) 1700 else 1400, easing = LinearEasing)); if (seen != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    next.await()?.let { whole = it; ground = null; stands = emptyList() }
                } else Gardens.whole(of, base, all, alone = before != null)?.let { whole = it; ground = null; stands = emptyList() }
            }
            told()
        } finally { Gardens.working(false) }
    }
    Canvas(modifier) {
        val to = IntSize(size.width.roundToInt(), size.height.roundToInt()); val base = ground
        if (base == null) { whole?.let { drawImage(it, dstSize = to) }; return@Canvas }
        drawImage(base, dstSize = to, alpha = fade.value); val unit = size.width / of.wide; val now = time.value; val new = fresh
        stands.forEach { s ->
            val i = s.laid.tree; val from1 = (s.laid.row * 120 + (i * 40) % 360).coerceAtMost(900) / 1400f
            // What does not grow now is not there all of a sudden either: it comes softly, unless it was on the screen already.
            val rises = i >= 0 && (new == null || i in new until of.juz)
            val grown = if (!rises) 1f else if (new != null) EaseOutBack.transform(((now - 0.3f) / 0.7f).coerceIn(0f, 1f)) else EaseOutBack.transform(((now - from1) / 0.36f).coerceIn(0f, 1f))
            stand(s, of.down, unit, grown, if (rises || !arrives) 1f else (now * 4f).coerceIn(0f, 1f))
        }
    }
}
