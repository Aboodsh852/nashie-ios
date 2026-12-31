package org.alerteqaa.nashie

import android.content.Context
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/*
 * The site's own drawings (assets/art.json) and the little trees of a child's file (assets/trees.json), drawn as curves: sharp at any size. A name that is not in the file draws
 * nothing. They stand on a pale ground by day and by night, for white caps and dark clothes are both in them.
 */
class Curve(val path: Path, val fill: Color?, val ink: Color?, val width: Float, val fade: Float, val clip: Path?, val dash: FloatArray?)
class Drawing(val x: Float, val y: Float, val w: Float, val h: Float, val curves: List<Curve>)

object Arts {
    private var book: JsonObject? = null
    private val made = ConcurrentHashMap<String, Drawing>()
    @Synchronized private fun all(context: Context): JsonObject = book ?: read(context, "art.json").also { all -> read(context, "trees.json").entrySet().forEach { (name, drawing) -> all.add(name, drawing) }; book = all }
    private fun read(context: Context, file: String): JsonObject = context.assets.open(file).bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
    private fun path(d: String): Path = PathParser().parsePathString(d).toPath()
    private fun colour(hex: String?): Color? = hex?.takeIf { it.length == 7 }?.let { Color(0xFF000000 or it.drop(1).toLong(16)) }
    private fun numbers(of: JsonObject, key: String): List<Float> = of.get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.map { it.asFloat } ?: emptyList()
    fun of(context: Context, name: String): Drawing? = made[name] ?: runCatching {
        val root = all(context).o(name)!!
        val box = numbers(root, "b")
        Drawing(box[0], box[1], box[2], box[3], root.a("l").map { line ->
            Curve(path(line.s("d")!!), colour(line.s("f")), colour(line.s("s")), (line.d("w") ?: 0.0).toFloat(), (line.d("o") ?: 1.0).toFloat(), line.s("c")?.let(::path), numbers(line, "h").takeIf { it.size > 1 }?.let { floatArrayOf(it[0].coerceAtLeast(0.1f), it[1]) })
        }).also { made[name] = it }
    }.getOrNull()

    private val GIRLS = mapOf("halaqa" to "halaqa-girls", "seat" to "seat-girls", "growing" to "growing-girl", "welcome-quran" to "welcome-quran-girl", "welcome-family" to "welcome-family-girl", "letters" to "student-girl", "student-boy" to "student-girl", "teacher-man" to "teacher-woman")
    /** The drawing for whoever looks at it: a girl is shown girls, never a scene of boys. */
    fun named(name: String, girl: Boolean): String = if (girl) GIRLS[name] ?: name else name
    /** The drawing by its name; where a girls' form is missing, one girl or the mushaf alone, and never the boys. */
    fun shown(context: Context, name: String): Drawing? = of(context, name) ?: if (name in GIRLS.values) of(context, "student-girl") ?: of(context, "mushaf-stand") else null
    /** Read before it is asked for, off the main thread: what stands on the first screen of whoever is signed in. */
    fun warm(context: Context) {
        of(context, "mushaf-stand")
        val shell = Api.cached("shell")?.o("shell") ?: return
        val role = roleOf(shell)
        if (role == "student") of(context, named("student-boy", shell.b("girl")))
        if (role == "parent") { of(context, "welcome-family"); of(context, "welcome-family-girl") }
        if (role == "student") runCatching { Gardens.book(context) }
        if (role == "parent") runCatching { all(context).keySet().filter { it.startsWith("tree-") }.forEach { of(context, it) } }
        if (role == "student" || role == "staff") runCatching { all(context).keySet().filter { it.startsWith("mate-") || it.startsWith("halaqa-") && it != "halaqa-girls" }.forEach { of(context, it) } }
    }
    /** The drawing if it was read already: it is on the screen from the first frame. */
    fun ready(name: String): Drawing? = made[name]
    /** What an empty screen shows, by the icon the server gave it; null for an icon that has no drawing. */
    fun forIcon(icon: String?): String? = when (icon) {
        "book", "mushaf", "lesson", "play", "listen" -> "mushaf-stand"
        "calendar", "leave", "clock", "plan", "notebook", "activity", "interview", "today" -> "calendar"
        "halaqa", "people", "students", "child", "seat", "inbox" -> "seat"
        "gift", "market", "sprout", "fruit", "garden", "chest", "medal", "star" -> "growing"
        "message", "bell" -> "letters"
        else -> null
    }
}

/** In the drawing's own units. */
internal fun DrawScope.curves(of: Drawing, without: Set<Int> = emptySet()) {
    of.curves.forEachIndexed { index, q ->
        if (index in without) return@forEachIndexed
        val draw: DrawScope.() -> Unit = {
            q.fill?.let { drawPath(q.path, it, q.fade) }
            q.ink?.let { drawPath(q.path, it, q.fade, Stroke(q.width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = q.dash?.let { d -> PathEffect.dashPathEffect(d) })) }
        }
        if (q.clip != null) clipPath(q.clip) { draw() } else draw()
    }
}

private class Brought(val drawing: Drawing?)
/** A drawing is read off the main thread: null until it was looked for. */
@Composable private fun bring(name: String): Brought? {
    val context = LocalContext.current
    // Another name is another drawing: the one before it is never shown in its place.
    return key(name) {
        val brought by produceState<Brought?>(Arts.ready(name)?.let { Brought(it) }, name) { value = withContext(Dispatchers.Default) { Brought(Arts.shown(context, name)) } }
        brought
    }
}
/** Whole, and in the middle of the room it is given. */
@Composable private fun Figure(drawing: Drawing?, modifier: Modifier) {
    Canvas(modifier) {
        val d = drawing ?: return@Canvas
        val k = minOf(size.width / d.w, size.height / d.h)
        withTransform({ translate((size.width - d.w * k) / 2, (size.height - d.h * k) / 2); scale(k, k, Offset.Zero); translate(-d.x, -d.y) }) { curves(d) }
    }
}
/**
 * A drawing with no ground of its own, to stand on a home's sky: [box] is the part of it that is shown, the whole when null,
 * and the curves [without] are left out. It is painted once, and then moved about as a picture.
 */
@Composable internal fun Cut(name: String, modifier: Modifier = Modifier, box: Rect? = null, without: Set<Int> = emptySet()) {
    val brought = bring(name)
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val d = brought?.drawing ?: return@Canvas
        val part = box ?: Rect(d.x, d.y, d.x + d.w, d.y + d.h)
        val k = minOf(size.width / part.width, size.height / part.height)
        withTransform({ translate((size.width - part.width * k) / 2, (size.height - part.height * k) / 2); scale(k, k, Offset.Zero); translate(-part.left, -part.top) }) { curves(d, without) }
    }
}
/** A drawing on its pale ground. Its place is kept while it is being read; a name that has no drawing leaves the place empty. */
@Composable fun ArtCard(name: String, modifier: Modifier = Modifier, round: Dp = 28.dp, margin: Dp = 14.dp) {
    val p = LocalPalette.current; val brought = bring(name)
    if (brought != null && brought.drawing == null) { Box(modifier); return }
    Box(modifier.clip(RoundedCornerShape(round)).background(if (p.dark) Brand.blue100 else Brand.blue50).border(1.dp, if (p.dark) Color.Transparent else p.line.copy(alpha = 0.5f), RoundedCornerShape(round)).padding(margin)) { Figure(brought?.drawing, Modifier.fillMaxSize()) }
}

/** For pictures made outside the screen: the widget and what is shared. It stands within the box given, in its middle. */
fun android.graphics.Canvas.art(of: Drawing, left: Float, top: Float, wide: Float, high: Float) {
    val k = minOf(wide / of.w, high / of.h)
    save(); translate(left + (wide - of.w * k) / 2, top + (high - of.h * k) / 2); scale(k, k); translate(-of.x, -of.y)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    for (q in of.curves) {
        save(); q.clip?.let { clipPath(it.asAndroidPath()) }
        q.fill?.let { paint.style = Paint.Style.FILL; paint.pathEffect = null; paint.color = it.toArgb(); paint.alpha = (q.fade * 255).toInt(); drawPath(q.path.asAndroidPath(), paint) }
        q.ink?.let { paint.style = Paint.Style.STROKE; paint.strokeWidth = q.width; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND; paint.pathEffect = q.dash?.let { d -> android.graphics.DashPathEffect(d, 0f) }; paint.color = it.toArgb(); paint.alpha = (q.fade * 255).toInt(); drawPath(q.path.asAndroidPath(), paint) }
        restore()
    }
    restore()
}
