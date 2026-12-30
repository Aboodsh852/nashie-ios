package org.alerteqaa.nashie

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/* ——— «الودجة»: what the phone last knew, on its home screen ——— */

/** What the widget says: a small word, the thing itself, what stands against what, and how much of it is done. */
class Told(val head: String, val line: String, val pairs: List<Pair<String, String>> = emptyList(), val note: String = "", val share: Float? = null) {
    val spoken: String get() = (listOf(head, line) + pairs.map { "${it.first}: ${it.second}" } + note).filter { it.isNotBlank() }.joinToString("، ")
}

/** The little that the widget and the reminder need of the first screen, kept from the last time it came. */
object Outside {
    private const val NAME = "ناشئ وناشئة"
    /** Read from whoever's first screen; null for every other screen. */
    fun faceOf(data: JsonObject): JsonObject? {
        val shell = data.o("shell") ?: return null; val screen = data.o("screen") ?: return null; val role = roleOf(shell)
        if (screen.s("id") != shell.s("home")) return null
        val blocks = screen.a("blocks"); val steps = blocks.firstOrNull { it.s("type") == "steps" }; val stats = blocks.filter { it.s("type") == "stats" }.flatMap { it.a("items") }
        val face = JsonObject()
        face.addProperty("role", role); face.addProperty("girl", shell.b("girl"))
        when (role) {
            "student" -> if (steps != null) {
                val parts = steps.a("steps")
                // Made ready step by step, or read at home with no steps. What is still to be prepared for the next sitting is not finished.
                face.addProperty("finished", steps.s("ready") != null || parts.isNotEmpty() && parts.all { it.s("state") == "done" } || steps.o("secondary")?.b("done") == true)
                face.addProperty("head", steps.s("eyebrow")); face.addProperty("line", steps.s("title")); face.addProperty("portion", steps.s("title"))
                face.addProperty("of", parts.size); face.addProperty("done", if (steps.s("ready") != null) parts.size else parts.count { it.s("state") == "done" })
            } else face.addProperty("finished", blocks.any { it.s("type") == "verdict" })
            "parent" -> {
                val need = blocks.firstOrNull { it.s("type") == "note" && it.s("icon") == "listen" }
                face.addProperty("head", childIn(screen) ?: ""); face.addProperty("need", need?.s("text") ?: "")
                // One child's portion is named by the reminder; of several, whichever was open last would mislead.
                if ((blocks.firstOrNull { it.s("type") == "kids" }?.a("items")?.size ?: 1) < 2) {
                    face.addProperty("portion", need?.o("action")?.o("action")?.o("target")?.s("label") ?: "")
                    // Heard today, with nothing left to hear at home.
                    face.addProperty("finished", need == null && blocks.any { it.s("type") == "verdict" })
                }
                face.addProperty("came", stats.firstOrNull { it.s("label") == "الحضور" }?.s("value") ?: ""); face.addProperty("report", stats.firstOrNull { it.s("label") == "اليوم" }?.s("value") ?: "")
                // An application still on its way has a stage instead of a day.
                blocks.firstOrNull { it.s("type") == "stages" }?.a("items")?.firstOrNull { it.s("state") == "now" }?.let { face.addProperty("line", it.s("label")) }
            }
            else -> {
                val came = stats.firstOrNull { it.s("label") == "حضر" || it.s("label") == "حضر اليوم" }
                // On a day with no sitting the screen is that of the next one: it is named, and no one is counted as missing from it.
                val next = blocks.firstOrNull { it.s("type") == "note" && it.s("title")?.startsWith("اللقاء القادم ") == true }?.s("title")?.removePrefix("اللقاء القادم ")
                face.addProperty("head", steps?.s("eyebrow") ?: if (next != null) "اللقاء القادم" else "الحلقة"); face.addProperty("line", steps?.s("title") ?: next ?: "")
                face.addProperty("done", numberIn(came?.s("value")) ?: 0); face.addProperty("of", if (next != null) 0 else numberIn(came?.s("of")) ?: 0)
            }
        }
        return face
    }
    /** The first name of the child a parent's screen is about. */
    fun childIn(screen: JsonObject): String? {
        val blocks = screen.a("blocks")
        blocks.firstOrNull { it.s("type") == "kids" }?.a("items")?.firstOrNull { it.b("selected") }?.s("name")?.let { return it }
        blocks.flatMap { it.a("rows") }.firstOrNull { it.s("id") == "file" }?.s("title")?.takeIf { it.startsWith("ملف ") }?.let { return it.removePrefix("ملف ") }
        return blocks.firstOrNull { it.s("type") == "section" && it.s("title")?.startsWith("طلب ") == true }?.s("title")?.removePrefix("طلب ")
    }
    /** What is kept, turned into words. Yesterday's attendance is not said as if it were today's ([today]). */
    fun told(face: JsonObject?, today: Boolean): Told {
        if (face == null) return Told(NAME, "ادخل من التطبيق")
        if (face.s("role") == null) return Told(NAME, "اليوم في التطبيق")
        val girl = face.b("girl"); val of = face.i("of") ?: 0; val done = (face.i("done") ?: 0).coerceIn(0, of.coerceAtLeast(0)); val line = face.s("line") ?: ""; val head = face.s("head") ?: ""
        val share = if (of <= 0) null else done / of.toFloat()
        return when (face.s("role")) {
            "student" -> when {
                line.isBlank() -> Told("المقرّر", if (girl) "تضعه معلّمتكِ قبل اللقاء" else "يضعه معلّمك قبل اللقاء")
                !today -> Told("آخر مقرّرٍ وصل", line, note = if (girl) "افتحي التطبيق لتري اليوم" else "افتح التطبيق لترى اليوم")
                else -> Told(head, line, note = stepsSaid(done, of, girl), share = share)
            }
            "parent" -> {
                val name = head.ifBlank { NAME }; val came = face.s("came") ?: ""; val report = face.s("report") ?: ""
                when {
                    line.isNotBlank() -> Told("طلب الانضمام", name, listOf("المرحلة" to line))
                    !today -> Told("آخر ما وصل", name, note = "افتحوا التطبيق لترَوا اليوم")
                    came.isBlank() -> Told("اليوم", name, note = (face.s("need") ?: "").ifBlank { "لا لقاء اليوم" })
                    else -> Told("اليوم", name, listOf("الحضور" to came, "تقرير اليوم" to if (report.isBlank() || report == "—") "لم يصل بعد" else report))
                }
            }
            else -> if (!today) Told("الحلقة", "اليوم", note = "افتح التطبيق لتراه")
                else Told(head, line.ifBlank { if (of > 0) "لقاء اليوم" else "لا لقاء اليوم" }, note = if (of <= 0) "" else if (done == 0) "لم يُسجَّل حضورٌ بعد" else "حضر ${done.ar()} من ${of.ar()}", share = share)
        }
    }
    /** «خطوتان من ٣»; before the first one, what lies ahead, and after the last, that it is done. */
    fun stepsSaid(done: Int, of: Int, girl: Boolean): String = when {
        of <= 0 -> ""
        done >= of -> if (girl) "أتممتِ خطواتكِ" else "أتممت خطواتك"
        done == 0 -> (if (girl) "أمامكِ " else "أمامك ") + counted(of, "خطوةٌ واحدة", "خطوتان", "خطوات", "خطوةً")
        else -> nounOf(done, "خطوةٌ", "خطوتان", "${done.ar()} خطوات", "${done.ar()} خطوةً") + " من ${of.ar()}"
    }

    fun face(context: Context): JsonObject? = Mine.prefs(context).getString("face", null)?.let { text -> runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull() }
    /** The first screen has just come: its few words are kept, and the widget says them. */
    fun keep(context: Context, data: JsonObject) {
        val text = faceOf(data)?.toString() ?: return
        val kept = Mine.prefs(context)
        // The screen comes again every few seconds: nothing is drawn anew unless its words changed, or the day.
        if (text == kept.getString("face", null) && isToday(kept.getLong("faceAt", 0))) return
        kept.edit().putString("face", text).putLong("faceAt", System.currentTimeMillis()).apply()
        refresh(context)
    }
    private val AMMAN: ZoneId = ZoneId.of("Asia/Amman")
    /** The programme's own day, wherever the phone is: what the server calls today. */
    fun dayOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(AMMAN).toLocalDate()
    private fun isToday(at: Long): Boolean = dayOf(at) == dayOf(System.currentTimeMillis())
    fun now(context: Context): Told = told(if (Api.signedIn.value) face(context) ?: JsonObject() else null, isToday(Mine.prefs(context).getLong("faceAt", 0)))
    fun refresh(context: Context) {
        val all = AppWidgetManager.getInstance(context) ?: return
        for (kind in listOf(SmallWidget::class.java, WideWidget::class.java)) runCatching {
            val ids = all.getAppWidgetIds(ComponentName(context, kind))
            if (ids != null && ids.isNotEmpty()) context.sendBroadcast(Intent(context, kind).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }
}

/** Writes and draws on a picture in the app's own letters and colours, for what is seen outside its window: [k] is how many dots go to a unit. */
class Pen(private val context: Context, wide: Int, high: Int, k: Float) {
    val picture: Bitmap = Bitmap.createBitmap(wide.coerceAtLeast(1), high.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val on: Canvas = Canvas(picture).apply { scale(k, k) }
    val w: Float = wide / k
    val h: Float = high / k
    private val bold = face(R.font.plex_bold)
    private val semi = face(R.font.plex_semibold)
    private val plain = face(R.font.plex_regular)
    private fun face(id: Int): Typeface = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT
    private fun laid(text: String, wide: Float, size: Float, colour: Int, weight: Int, lines: Int, centred: Boolean): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = if (weight == 2) bold else if (weight == 1) semi else plain; textSize = size; color = colour }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, wide.toInt().coerceAtLeast(1)).setAlignment(if (centred) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL).setTextDirection(TextDirectionHeuristics.RTL).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
    }
    /** Written from the right edge [right] over [wide]; returns where the next line may begin. */
    fun say(text: String, right: Float, top: Float, wide: Float, size: Float, colour: Int, weight: Int = 1, lines: Int = 1, centred: Boolean = false): Float {
        val layout = laid(text, wide, size, colour, weight, lines, centred)
        on.save(); on.translate(right - layout.width, top); layout.draw(on); on.restore()
        return top + layout.height
    }
    fun high(text: String, wide: Float, size: Float, weight: Int = 1, lines: Int = 1): Float = laid(text, wide, size, 0, weight, lines, false).height.toFloat()
    fun box(left: Float, top: Float, right: Float, bottom: Float, round: Float, colour: Int) { on.drawRoundRect(RectF(left, top, right, bottom), round, round, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour }) }
    /** Filled from the right, as Arabic reads. */
    fun bar(left: Float, top: Float, right: Float, thick: Float, share: Float, colour: Int, track: Int) {
        box(left, top, right, top + thick, thick / 2, track)
        if (share > 0f) box(right - (right - left) * share.coerceIn(0.06f, 1f), top, right, top + thick, thick / 2, colour)
    }
    /** The programme's mark, [size] units wide. */
    fun mark(left: Float, top: Float, size: Float) {
        val drawing = ContextCompat.getDrawable(context, R.drawable.nashie_mark)?.mutate() ?: return
        on.save(); on.translate(left, top); on.scale(size / 1000f, size / 1000f); drawing.setBounds(0, 0, 1000, 1051); drawing.draw(on); on.restore()
    }
}

/** The widget's picture, white or deep navy; with room enough, what stands against what is set side by side. */
fun widgetPicture(context: Context, told: Told, wide: Int, high: Int, k: Float, night: Boolean): Bitmap {
    val pen = Pen(context, wide, high, k)
    val ink = (if (night) Color.White else Brand.navy).toArgb(); val quiet = (if (night) Brand.blue200 else Brand.muted).toArgb(); val leaf = (if (night) Brand.green else Brand.greenDeep).toArgb()
    val track = (if (night) Brand.nightRaised else Brand.blue100).toArgb(); val green = Brand.greenStrong.toArgb()
    pen.box(0f, 0f, pen.w, pen.h, 24f, (if (night) Brand.nightSurface else Color.White).toArgb())
    val edge = 16f; val right = pen.w - edge; val room = pen.w - 2 * edge; val roomy = pen.w >= 210f
    val sign = if (roomy) 34f else 24f
    // The mark in the corner no word reaches, on white by night.
    if (night) pen.box(edge - 5f, edge - 5f, edge + sign + 5f, edge + sign + 6f, 12f, Color.White.toArgb())
    pen.mark(edge, edge, sign)
    val beside = room - sign - 12f
    var y = pen.say(told.head, right, edge, beside, 13f, leaf)
    if (roomy) y = pen.say(told.line, right, y + 2f, beside, 21f, ink, 2, if (told.pairs.isEmpty() && pen.h > 130f) 2 else 1)
    else { val lines = if (told.pairs.isEmpty()) 2 else 1; y = pen.say(told.line, right, y + 4f, if (lines == 2) room else beside, 17f, ink, 2, lines) }
    if (told.pairs.isNotEmpty()) {
        if (roomy) {
            val n = told.pairs.size; val each = (room - 10f * (n - 1)) / n; val top = maxOf(y + 8f, pen.h - edge - 54f)
            told.pairs.forEachIndexed { index, (label, value) ->
                val at = right - index * (each + 10f)
                pen.box(at - each, top, at, pen.h - edge, 14f, track)
                pen.say(label, at - 11f, top + 6f, each - 22f, 12f, quiet, 0); pen.say(value, at - 11f, top + 23f, each - 22f, 15f, ink, 2)
            }
        } else told.pairs.forEach { (label, value) -> if (y + 20f < pen.h - 6f) y = pen.say("$label: $value", right, y + 4f, room, 12.5f, quiet) }
        return pen.picture
    }
    if (told.share != null && pen.h - edge - 7f > y) pen.bar(edge, pen.h - edge - 7f, right, 7f, told.share, green, track)
    if (told.note.isNotBlank()) {
        val lines = if (told.share == null) 2 else 1
        val top = pen.h - edge - (if (told.share != null) 13f else 0f) - pen.high(told.note, room, 13f, 1, lines)
        if (top >= y) pen.say(told.note, right, top, room, 13f, quiet, 1, lines)
    }
    return pen.picture
}

/** Both pictures are given to the home screen, and it shows the one of its own look (layout and layout-night). */
abstract class TodayWidget(private val least: Int) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val told = Outside.now(context); val dots = context.resources.displayMetrics.density
        for (id in ids) runCatching {
            val given = manager.getAppWidgetOptions(id)
            val wide = (given.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, least).coerceIn(110, 420) * dots).toInt()
            val high = (given.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110).coerceIn(100, 220) * dots).toInt()
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setImageViewBitmap(R.id.day, widgetPicture(context, told, wide, high, dots, false)); views.setImageViewBitmap(R.id.night, widgetPicture(context, told, wide, high, dots, true))
            views.setContentDescription(R.id.day, told.spoken); views.setContentDescription(R.id.night, told.spoken)
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { views.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(context, 3, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)) }
            manager.updateAppWidget(id, views)
        }
    }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = onUpdate(context, manager, intArrayOf(id))
}
class SmallWidget : TodayWidget(110)
class WideWidget : TodayWidget(250)
