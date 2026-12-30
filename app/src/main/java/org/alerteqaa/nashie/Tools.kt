package org.alerteqaa.nashie

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/* ——— The teacher's two tools for the sitting. They are his phone's own: nothing is sent until he begins the recitation itself ——— */

/* ——— «القرعة»: who recites now ——— */
private val HERE = setOf("حاضر", "متأخّر")
/** Who can be drawn: present or late, with something to recite, and not heard yet. */
fun drawable(rows: List<JsonObject>): List<JsonObject> = rows.filter { row -> attends(row) && row.s("trailing") == null && row.s("sub") != "لا مقرّر" && row.a("segments").any { it.b("selected") && it.s("label") in HERE } }
/** Everyone once before anyone twice: one of [pool] who is not in [drawn]; when all of them were, another round begins, and not with the last one. With him, who was drawn so far. */
fun lot(pool: List<String>, drawn: List<String>, random: Random): Pair<String, List<String>>? {
    if (pool.isEmpty()) return null
    val fresh = pool.filter { it !in drawn }
    val from = fresh.ifEmpty { pool.filter { it != drawn.lastOrNull() }.ifEmpty { pool } }
    val who = from[random.nextInt(from.size)]
    return who to (if (fresh.isEmpty()) listOf(who) else drawn + who)
}
/** The nine places the ring rests on, the last of them his. */
fun passes(pool: List<String>, end: String): List<String> { val n = pool.size; val at = pool.indexOf(end).coerceAtLeast(0); return if (n == 0) emptyList() else (8 downTo 0).map { back -> pool[((at - back) % n + n) % n] } }

/** Who was drawn today in each halaqa, kept on this phone until tomorrow. */
object Lots {
    private fun all(context: Context): JsonObject {
        val today = Outside.dayOf(System.currentTimeMillis()).toString()
        val kept = runCatching { JsonParser.parseString(Mine.prefs(context).getString("lots", "{}")).asJsonObject }.getOrNull()
        return if (kept != null && kept.s("day") == today) kept else JsonObject().apply { addProperty("day", today) }
    }
    fun drawn(context: Context, halaqa: String): List<String> = all(context).strings("of-$halaqa")
    fun next(context: Context, halaqa: String, pool: List<String>, random: Random): String? {
        val kept = all(context); val (who, drawn) = lot(pool, kept.strings("of-$halaqa"), random) ?: return null
        kept.add("of-$halaqa", JsonArray().apply { drawn.forEach { add(it) } })
        Mine.prefs(context).edit().putString("lots", kept.toString()).apply()
        return who
    }
}
/** What the draw is opened with: the roll as it is now, whose halaqa it is, and the portion of whoever is next, which needs no asking. */
fun drawRoute(rows: List<JsonObject>, away: Set<String>, halaqa: String, target: JsonObject?): Route = Route("draw", native = JsonObject().apply {
    add("rows", JsonArray().apply { rows.forEach { add(it) } }); add("away", JsonArray().apply { away.forEach { add(it) } }); addProperty("halaqa", halaqa)
    if (target != null) add("target", target)
}, kind = "draw")
/** The first thing left to recite on a student's own screen. */
fun firstRecite(screen: JsonObject?): JsonObject? = screen?.a("blocks")?.filter { it.s("type") == "rows" }?.flatMap { it.a("rows") }?.firstNotNullOfOrNull { row -> row.o("action")?.takeIf { it.s("type") == "recite" }?.o("target") }
/** «كريم، ووائل، وأنس». */
fun namesSaid(names: List<String>): String = names.mapIndexed { i, name -> if (i == 0) name else "و$name" }.joinToString("، ")

@Composable internal fun DrawScreen(asked: JsonObject) {
    val nav = LocalNav.current; val context = LocalContext.current; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val still = rememberStill(); val p = LocalPalette.current; val ruler = rememberRuler()
    val seats = remember(asked) { seatsOf(asked.a("rows"), asked.strings("away").toSet()) ?: emptyList() }
    val pool = remember(asked) { drawable(asked.a("rows")) }
    val random = remember(asked) { asked.i("seed")?.let { Random(it) } ?: Random.Default }
    var who by remember { mutableStateOf<String?>(null) }
    var ring by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(round) {
        val ids = pool.map { it.s("id") ?: "" }
        val next = Lots.next(context, asked.s("halaqa") ?: "", ids, random) ?: return@LaunchedEffect
        who = null
        // With one left there is nothing to draw: his name is said at once.
        if (!still && ids.size > 1) { passes(ids, next).forEachIndexed { i, id -> ring = id; delay(90L + 170L * i / 8) }; delay(260); ring = null }
        who = next; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val row = pool.firstOrNull { it.s("id") == who }; val name = row?.s("title") ?: ""; val portion = row?.s("sub") ?: ""
    val girls = girlsIn(seats) == true; val girl = row?.o("avatar")?.b("girl") ?: girls
    val begin: () -> Unit = {
        if (!busy && row != null) {
            busy = true
            scope.launch {
                val id = row.s("id") ?: ""; val place = row.o("action")?.s("screen") ?: "student/$id"
                val target = asked.o("target")?.takeIf { it.s("studentId") == id } ?: firstRecite(runCatching { Api.screen(place, emptyMap(), null) }.getOrNull()?.o("screen"))
                // Whoever went back meanwhile is not taken anywhere.
                if (isActive && nav.stack.last().kind == "draw") {
                    nav.pop()
                    nav.push(if (target != null) Route("recite", target.s("label"), native = target, kind = "recite") else Route(place, row.o("action")?.s("title") ?: name))
                }
            }
        }
    }
    SkyHost { room ->
        val none = pool.isEmpty(); val within = room.box - 48.dp
        val came = if (girls) "حضرت" else "حضر"
        val words = when { !none -> name; seats.none { it.came } -> "لم يُسجَّل حضور أحدٍ بعد"; seats.none { it.place == Place.HEARD } -> "لا مقرّر لمن $came"; else -> "سُمّع لكلّ من $came" }
        val named = remember(words, ruler, within) { ruler.named(words.ifEmpty { " " }, within, room.letters, if (none) listOf(24 to 34, 21 to 30) else listOf(34 to 46, 28 to 40, 24 to 34)) }
        val said = named.high + if (none) 0.dp else ruler.high(portion.ifEmpty { " " }, plex(15, 24, FontWeight.Medium), within)
        // The scene gives way before the name does, on a short screen.
        val above = 38.dp + room.lift; val under = 65.dp + room.top + 18.dp + said + above; val wish = minOf(372.dp, room.box - 18.dp)
        val high = WholeScene.highAt(wish).let { whole -> if (under + whole <= room.height * 0.72f) whole else (room.height * 0.72f - under).coerceIn(minOf(200.dp, whole), whole) }
        val crest = maxOf(room.height * 0.66f, under + high)
        val act = when { none -> Act("عُد إلى الحلقة", "halaqa") { nav.pop() }; row == null || busy -> Act("لحظة…", "shuffle") { }; else -> Act(if (girl) "ابدأ معها" else "ابدأ معه", "mic", say = "$name. $portion", go = begin) }
        SkyPage("draw", room, crest, act, if (row != null && pool.size > 1 && !busy) Quiet(if (girl) "اختر غيرها" else "اختر غيره") { round++ } else null, sky = { entrance ->
            ToolTop(room, "القرعة") { nav.pop() }
            HalaqaScene(seats, who, girlsIn(seats), wish * (high / WholeScene.highAt(wish)), Modifier.align(Alignment.TopCenter).padding(top = room.top + 65.dp).risen({ entrance.scene.value }, 16.dp), WholeScene, cushion = true, ring = ring, about = rollSaid(seats))
            Column(Modifier.align(Alignment.TopCenter).padding(top = crest - above - said).width(within).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                Words(words, color = Color.White, style = named.style, textAlign = TextAlign.Center)
                if (!none) Words(portion, color = SkySecond, style = plex(15, 24, FontWeight.Medium), textAlign = TextAlign.Center)
            }
        }) {
            if (pool.size > 1) Words((if (girls) "تُختار ممّن حضرن ولم يُسمَّع لهنّ بعد:\n" else "يُختار ممّن حضر ولم يُسمَّع له بعد:\n") + namesSaid(pool.map { it.s("title") ?: "" }) + ".", Modifier.fillMaxWidth().padding(top = 14.dp), color = p.muted, style = plex(15, 25), textAlign = TextAlign.Center)
        }
    }
}
/** The way out of a tool, and its name in the middle of the sky's top line. */
@Composable internal fun BoxScope.ToolTop(room: Room, title: String, close: () -> Unit) {
    SkyTool("close", "إغلاق", Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp, start = 18.dp), close)
    Words(title, Modifier.align(Alignment.TopCenter).padding(top = room.top + 7.dp).semantics { heading() }, color = Color.White, style = plex(19, 44, FontWeight.Bold))
}

/* ——— «المؤقّت»: a turn, as long for one as for another ——— */
/** The end is kept as a clock time, so that it is right whatever was opened meanwhile, and after the app itself was left. */
object Turn {
    val LENGTHS = listOf(3, 5, 7)
    var minutes by mutableIntStateOf(5); private set
    /** The clock time it ends at; zero while it stands still. */
    var ends by mutableLongStateOf(0L); private set
    private var left by mutableLongStateOf(5 * 60_000L)
    /** The end that was told already: the phone shakes once for it. */
    private var told = 0L
    /** Whose turn it is, from its beginning to its end, whoever is next meanwhile. */
    var who by mutableStateOf<String?>(null); private set
    private fun whole(): Long = minutes * 60_000L
    fun rest(now: Long): Long = if (ends != 0L) (ends - now).coerceIn(0L, whole()) else left
    fun begun(): Boolean = ends != 0L || left < whole()
    fun goes(now: Long): Boolean = ends != 0L && rest(now) > 0L
    fun over(now: Long): Boolean = ends != 0L && rest(now) == 0L
    /** An end of long ago says nothing of the turn that is on now. */
    fun old(now: Long): Boolean = ends != 0L && now - ends > 10 * 60_000L
    fun load(context: Context) { val kept = Mine.prefs(context); minutes = kept.getInt("turnMinutes", 5); ends = kept.getLong("turnEnds", 0L); left = kept.getLong("turnLeft", whole()).coerceIn(0L, whole()); told = kept.getLong("turnTold", 0L); who = kept.getString("turnWho", null) }
    private fun keep(context: Context) { Mine.prefs(context).edit().putInt("turnMinutes", minutes).putLong("turnEnds", ends).putLong("turnLeft", left).putLong("turnTold", told).putString("turnWho", who).apply() }
    /** It begins, or goes on from where it was stopped. */
    fun start(context: Context, now: Long, of: String? = who) { if (!begun()) who = of; ends = now + left; keep(context) }
    fun pause(context: Context, now: Long) { left = rest(now); ends = 0L; keep(context) }
    fun again(context: Context, now: Long, of: String? = who) { who = of; left = whole(); ends = now + left; keep(context) }
    /** A new turn that waits for its touch. */
    fun renew(context: Context) { left = whole(); ends = 0L; who = null; keep(context) }
    /** Another length begins it anew, and it goes on running if it was. */
    fun choose(context: Context, count: Int, now: Long) { val went = goes(now); minutes = count; left = whole(); ends = if (went) now + left else 0L; keep(context) }
    /** True the first time only, and only at the end itself: what ended while the app was away is seen, not felt. */
    fun tells(context: Context, end: Long, now: Long): Boolean { if (end == 0L || told == end || now < end) return false; told = end; keep(context); return now - end < 15_000L }
}
/** «٢:٤٠». */
fun clockSaid(rest: Long): String { val s = ((rest + 999) / 1000).toInt(); return "${(s / 60).ar()}:${(s % 60).ar().padStart(2, '٠')}" }
private fun shake(context: Context) { runCatching { val vibrator = context.getSystemService(Vibrator::class.java); vibrator?.vibrate(VibrationEffect.createOneShot(220, 90)) } }
/** It ends wherever in the app he is: one soft vibration, no sound and no notice. */
@Composable internal fun TurnRings() {
    val context = LocalContext.current; val end = Turn.ends
    // A second at a time: while the phone is locked a wait stands still too, and a long one would go on after it is opened.
    LaunchedEffect(end) { if (end != 0L) { while (System.currentTimeMillis() < end) delay((end - System.currentTimeMillis()).coerceIn(50L, 1000L)); if (Turn.tells(context, end, System.currentTimeMillis())) shake(context) } }
}
/** The clock now, read again and again while a turn goes on. */
@Composable private fun turnClock(every: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Turn.ends) { now = System.currentTimeMillis(); while (Turn.goes(System.currentTimeMillis())) { delay(every); now = System.currentTimeMillis() } }
    return now
}
/** What the teacher's tile says under «المؤقّت»: while a turn goes on, what is left of it. */
@Composable internal fun turnLine(): String { val now = turnClock(500); return if (!Turn.begun() || Turn.old(now)) "وقتٌ عادلٌ لكلّ دور" else if (Turn.over(now)) "انتهى الدور" else "بقي ${clockSaid(Turn.rest(now))}" }

@Composable internal fun TimerScreen(asked: JsonObject?) {
    val nav = LocalNav.current; val context = LocalContext.current; val view = LocalView.current; val p = LocalPalette.current
    LaunchedEffect(Unit) { if (Turn.old(System.currentTimeMillis())) Turn.renew(context) }
    // A turn that has begun keeps its owner, though another is next by now.
    val next = asked?.s("who")?.takeIf { it.isNotBlank() }; val who = if (Turn.begun()) Turn.who else next
    val now = turnClock(200); val over = Turn.over(now); val goes = Turn.goes(now); val rest = Turn.rest(now)
    // The screen stays lit while a turn goes on.
    DisposableEffect(goes) { view.keepScreenOn = goes; onDispose { view.keepScreenOn = false } }
    SkyHost { room ->
        val need = room.top + 513.dp + room.lift
        val radius = if (need <= room.height * 0.8f) 124.dp else (124.dp - (need - room.height * 0.8f) / 2).coerceAtLeast(92.dp)
        val middle = room.top + 119.dp + radius; val pills = middle + radius + 42.dp; val crest = maxOf(room.height * 0.66f, pills + 104.dp + room.lift)
        val cap = minOf(room.letters, 1.25f) / room.letters
        val act = when {
            over -> Act("دورٌ جديد", "again") { Turn.renew(context) }
            goes -> Act("أوقفه قليلاً", "pause") { Turn.pause(context, System.currentTimeMillis()) }
            Turn.begun() -> Act("تابع", "play") { Turn.start(context, System.currentTimeMillis()) }
            else -> Act("ابدأ", "play") { Turn.start(context, System.currentTimeMillis(), next) }
        }
        SkyPage("timer", room, crest, act, if (Turn.begun() && !over) Quiet("ابدأ من أوّله") { Turn.again(context, System.currentTimeMillis()) } else null, sky = { entrance ->
            ToolTop(room, "المؤقّت") { nav.pop() }
            Light(room.box / 2, middle, 200.dp, 0.24f, entrance)
            TurnRing(1f - rest / (Turn.minutes * 60_000f), radius, Modifier.align(Alignment.TopCenter).padding(top = middle - radius - 7.dp))
            Column(Modifier.align(Alignment.TopCenter).padding(top = middle - radius).size(radius * 1.72f, radius * 2).clearAndSetSemantics { if (over) { liveRegion = LiveRegionMode.Polite }; contentDescription = if (over) "انتهى الدور" else secondsSaid(((rest + 999) / 1000).toInt()) + (if (who != null) "، بقيت من دور $who" else "، بقيت من الدور") }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                // Where a name is long the words under the figures go to a second line, within the ring.
                if (over) Words("انتهى الدور", color = Color.White, style = plex(34 * cap, 46 * cap, FontWeight.Bold), textAlign = TextAlign.Center) else Words(clockSaid(rest), color = Color.White, style = plex(64 * cap, 80 * cap, FontWeight.Bold), softWrap = false)
                if (!over || who != null) Words(if (over) "دور $who" else if (who != null) "بقيت من دور $who" else "بقيت من الدور", color = SkySecond, style = plex(16 * cap, 26 * cap, FontWeight.Medium), textAlign = TextAlign.Center)
            }
            Row(Modifier.align(Alignment.TopCenter).padding(top = pills, start = 18.dp, end = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Turn.LENGTHS.forEach { n -> Minutes(n, n == Turn.minutes, Modifier.weight(1f, fill = false)) { Turn.choose(context, n, System.currentTimeMillis()) } }
            }
        }) { Words("يهتزّ الهاتف مرّةً واحدةً حين ينتهي الدور.", Modifier.fillMaxWidth().padding(top = 14.dp), color = p.muted, style = plex(15, 25), textAlign = TextAlign.Center) }
    }
}
@Composable private fun Minutes(count: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.semantics { selected = on; role = Role.RadioButton }.clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.14f)).pressable(onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 18.dp), Alignment.Center) { Words("${count.ar()} دقائق", color = if (on) Brand.blue else Color.White, style = plex(15, 26, FontWeight.SemiBold), textAlign = TextAlign.Center) }
}
/** The turn gone by, from the top towards the left. */
@Composable private fun TurnRing(share: Float, radius: Dp, modifier: Modifier) {
    val still = rememberStill(); val gone by animateFloatAsState(share.coerceIn(0f, 1f), if (still) snap() else tween(200, easing = LinearEasing), label = "turn")
    Canvas(modifier.size(radius * 2 + 14.dp)) {
        val w = 14.dp.toPx(); val box = Size(size.width - w, size.height - w); val at = Offset(w / 2, w / 2)
        drawArc(Color.White.copy(alpha = 0.16f), 0f, 360f, false, at, box, style = Stroke(w))
        if (gone > 0.001f) drawArc(Brand.green, -90f, -360f * gone, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
    }
}
