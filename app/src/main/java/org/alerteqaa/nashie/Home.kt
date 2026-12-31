package org.alerteqaa.nashie

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The four homes: the student's, the family's, the teacher's (and the supervisor's), and the administration's. Each is one
 * sky and one page (Sky.kt), drawn from the very blocks the server sends to every screen. A block that a home does not know
 * is drawn at the foot of its page in the usual manner, so that nothing the server adds is ever lost.
 */

/** The first screen of whoever is signed in, and no screen over it. */
fun atHome(nav: Nav, shell: JsonObject?): Boolean = nav.stack.size == 1 && nav.stack.last().kind == "screen" && nav.stack.last().id == nav.tab && nav.tab == shell?.s("home")

/** [screen] null: nothing has come yet, and [error] says why when it cannot. */
@Composable internal fun HomeHost(route: Route, screen: JsonObject?, rev: Int?, blocks: List<JsonObject>, error: String?, refreshing: Boolean, onRefresh: () -> Unit, retry: () -> Unit) {
    val runner = rememberRunner(); val shell = LocalShell.current; val role = roleOf(shell)
    CompositionLocalProvider(LocalRunner provides runner) {
        SkyHost { room ->
            if (error != null || screen == null) Unready(room, shell, role, error, retry)
            else when (role) {
                "student" -> StudentHome(room, route.id, blocks, refreshing, onRefresh)
                "parent" -> ParentHome(room, route, rev, blocks, refreshing, onRefresh)
                "admin" -> AdminHome(room, route.id, blocks, refreshing, onRefresh)
                else -> StaffHome(room, route, blocks, refreshing, onRefresh)
            }
        }
    }
}
/** Before the first answer: the sky with its greeting, an empty rug, the button's place and the tiles' places, all of them still. Without one: what went wrong, and the way to ask again. */
@Composable private fun Unready(room: Room, shell: JsonObject?, role: String, error: String?, retry: () -> Unit) {
    val air = airs(LocalPalette.current); val ruler = rememberRuler(); val full = shell?.s("name") ?: ""
    val greet = when (role) { "student" -> "السلام عليكم يا"; "admin" -> "إدارة"; else -> "السلام عليكم،" }
    val name = when (role) { "student" -> full; "admin" -> "ناشئ وناشئة"; else -> calledBy(full.substringBefore(' '), full) ?: "" }
    val said = ruler.greeted(room, greet, name, together = room.small); val top = room.top + 7.dp + said.high + 14.dp
    val words = if (error == null) 0.dp else ruler.high(error, plex(20, 32, FontWeight.SemiBold), room.box - 48.dp)
    val crest = maxOf(room.top + (if (room.small) 299.dp else 363.dp), top + words + 100.dp); val middle = room.box / 2; val girl = shell?.b("girl") == true; val lift = room.lift
    SkyPage("waiting", room, crest, if (error != null) Act(if (girl) "حاولي مرّةً أخرى" else "حاول مرّةً أخرى", "again", go = retry) else null, waits = error == null, sky = { entrance ->
        Rings(middle, crest - 56.dp - lift); Light(middle, crest - 120.dp - lift, 150.dp, 0.5f, entrance); Rug(188.dp, at(middle - 94.dp, crest - 78.dp - lift), alone = false)
        Greeting(room, said, entrance); AccountPill(room)
        if (error != null) Words(error, Modifier.align(Alignment.TopStart).padding(top = top, start = 24.dp, end = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Color.White, style = plex(20, 32, FontWeight.SemiBold))
    }) {
        if (error == null) Row(Modifier.fillMaxWidth().padding(top = 32.dp).clearAndSetSemantics { contentDescription = "لحظة…" }, horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf(air.tileA, air.tileB).forEach { Box(Modifier.weight(1f).height(156.dp).clip(RoundedCornerShape(26.dp)).background(it)) } }
    }
}

/* ——— Pieces the four pages share ——— */
/** Whatever a home does not know, as every other screen draws it. */
@Composable private fun Others(rest: List<JsonObject>) {
    if (rest.isEmpty()) return
    Column(Modifier.padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { rest.forEach { if (it.s("type") == "empty") QuietEmpty(it) else Block(it) } }
}
/** The page's parts: one under another, or in two columns where the screen has room for them. */
@Composable private fun Parts(room: Room, first: @Composable ColumnScope.() -> Unit, second: @Composable ColumnScope.() -> Unit) {
    if (room.two) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(48.dp)) { Column(Modifier.weight(1f), content = first); Column(Modifier.weight(1f), content = second) }
    else { Column(Modifier.fillMaxWidth(), content = first); Column(Modifier.fillMaxWidth(), content = second) }
}
/** A heading as the server writes it, with whatever way it offers beside it. */
@Composable private fun HeadOf(head: JsonObject, sub: String? = head.s("sub"), top: Dp = 32.dp) {
    val run = LocalRunner.current; val way = head.o("action")
    Head(head.s("title") ?: "", sub, top, way?.s("label")) { run.perform(way?.o("action")) }
}
/** «اعرض الباقي (٣)», as it is said to a boy and to a girl. */
/** Without a network the greeting's own line says so, as the sky of every screen does. */
@Composable private fun greeting(room: Room, usual: String): String { val online by Api.online.collectAsState(); val ruler = rememberRuler(); return if (online) usual else if (ruler.wide(AWAY, plex(15, 24, FontWeight.Medium)) <= room.beside()) AWAY else "بلا اتصال" }
@Composable internal fun restSaid(count: Int): String = (if (LocalShell.current?.b("girl") == true) "اعرضي الباقي (" else "اعرض الباقي (") + count.ar() + ")"
@Composable internal fun Onward() { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = LocalPalette.current.muted, modifier = Modifier.padding(start = 6.dp).size(22.dp)) }
@Composable internal fun Letter(letter: String, girl: Boolean) { val p = LocalPalette.current; val air = airs(p); Box(Modifier.size(46.dp).clip(CircleShape).background(if (girl) air.greenSoft else air.soft2), Alignment.Center) { Words(letter, color = if (girl) p.head else p.accent, style = plex(18, 28, FontWeight.Bold)) } }

/** The choices of a row on one quiet track; the chosen one is filled, and what it is filled with says which it is. */
@Composable internal fun Track(choices: List<JsonObject>, beside: Boolean, modifier: Modifier, onChoose: (JsonObject) -> Unit) {
    val p = LocalPalette.current; val air = airs(p)
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(air.soft).padding(horizontal = 3.dp)) {
        choices.forEachIndexed { i, choice ->
            val on = choice.b("selected"); val tone = choice.s("tone")
            val fill by animateColorAsState(if (!on) Color.Transparent else if (tone == "green") Brand.green else if (tone == "warn") (if (p.dark) Brand.skyEnd else Brand.navy) else Brand.blue, tween(180), label = "choice")
            val ink = if (on) (if (tone == "green") Brand.navy else Color.White) else if (!beside && i == 0) p.accent else p.muted
            Box((if (beside) Modifier else Modifier.weight(1f)).semantics { selected = on; role = Role.Button }.pressable { onChoose(choice) }.padding(vertical = 3.dp)) {
                Box(Modifier.then(if (beside) Modifier else Modifier.fillMaxWidth()).clip(RoundedCornerShape(13.dp)).background(fill).heightIn(min = 40.dp).padding(horizontal = 9.dp), Alignment.Center) { Words(choice.s("label") ?: "", color = ink, style = if (beside) plex(13, 20, FontWeight.SemiBold) else plex(14, 22, if (i == 0) FontWeight.Bold else FontWeight.SemiBold), maxLines = 1) }
            }
        }
    }
}
private val AWAY_WORDS = setOf("إلغاء", "ألغِ", "احذف", "حذف")
/** A row of a page, with no card round it: a line under it parts it from the next. [reasons]: its second words are reasons, two at most, each on a line of its own. */
@Composable internal fun HomeRow(row: JsonObject, last: Boolean, sub: String? = row.s("sub"), reasons: Boolean = false, onChoose: ((JsonObject) -> Unit)? = null) {
    val p = LocalPalette.current; val air = airs(p); val run = LocalRunner.current; val screen = LocalConfiguration.current
    val action = row.o("action"); val choices = row.a("segments"); val lone = choices.singleOrNull(); val face = row.o("avatar")
    val choose: (JsonObject) -> Unit = onChoose ?: { choice -> run.perform(choice.o("action")) }
    // Three short words fit beside a name; anything longer goes under it.
    val beside = choices.size in 2..3 && face != null && choices.sumOf { (it.s("label") ?: "").length } <= 16 && screen.fontScale <= 1.15f && screen.screenWidthDp >= 360
    Column(Modifier.fillMaxWidth().then(if (action != null) Modifier.pressable { run.perform(action) } else Modifier).drawBehind { if (!last) drawRect(air.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.heightIn(min = 68.dp).padding(vertical = 10.dp), verticalArrangement = Arrangement.Center) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (face != null) { Letter(letterOf(row.s("title") ?: "").ifEmpty { face.s("letter") ?: "" }, face.b("girl")); Spacer(Modifier.width(14.dp)) }
            else if (row.s("icon") != null) { val green = row.s("tone") == "green"; Box(Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(if (green) air.greenSoft else air.soft2), Alignment.Center) { Icon(iconOf(row.s("icon")), null, tint = if (green) p.head else p.accent, modifier = Modifier.size(22.dp)) }; Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                Words(row.s("title") ?: "", color = p.head, style = plex(16, 25, FontWeight.Bold))
                if (!sub.isNullOrBlank()) { if (reasons) sub.split("، ").take(2).forEach { Words(it, color = p.muted, style = plex(14, 22)) } else Words(sub, color = p.muted, style = plex(14, 22), maxLines = 3, overflow = TextOverflow.Ellipsis) }
            }
            (row.i("badge") ?: 0).takeIf { it > 0 }?.let { Spacer(Modifier.width(8.dp)); CountBadge(it) }
            row.s("trailing")?.let { mark -> val figure = numberIn(mark) != null; Spacer(Modifier.width(8.dp)); Words(mark, color = if (figure) p.accent else p.muted, style = if (figure) plex(18, 26, FontWeight.Bold) else plex(14, 22, FontWeight.SemiBold)) }
            if (beside) { Spacer(Modifier.width(8.dp)); Track(choices, true, Modifier, choose) }
            if (lone != null) { Spacer(Modifier.width(8.dp)); val quiet = lone.s("label") in AWAY_WORDS; Box(Modifier.semantics { role = Role.Button }.pressable { choose(lone) }.padding(vertical = 2.dp).clip(CircleShape).background(if (quiet) air.soft else air.soft2).heightIn(min = 40.dp).padding(horizontal = 16.dp), Alignment.Center) { Words(lone.s("label") ?: "", color = if (quiet) p.muted else p.accent, style = plex(14, 22, FontWeight.Bold)) } }
            if (action != null && choices.isEmpty() && action.s("type") != "command" && action.s("type") != "api") Onward()
        }
        if (choices.size > 1 && !beside) Track(choices, false, Modifier.padding(start = if (screen.fontScale > 1.3f) 0.dp else 60.dp, top = 6.dp).fillMaxWidth(), choose)
    }
}
/** Rows under a heading; past [most] the rest wait for a touch. */
@Composable private fun HomeRows(rows: List<JsonObject>, most: Int = Int.MAX_VALUE, reasons: Boolean = false) {
    var all by remember { mutableStateOf(false) }
    val shown = if (all || rows.size <= most) rows else rows.take(most)
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        shown.forEachIndexed { i, row -> key(row.s("id") ?: i) { HomeRow(row, i == shown.lastIndex, reasons = reasons) } }
        if (shown.size < rows.size) SoftButton(restSaid(rows.size - shown.size), Modifier.padding(top = 14.dp)) { all = true }
    }
}

/** What is coming, a line for each, its day at the start; a day that comes again is left blank, and still spoken. */
@Composable private fun Agenda(dues: List<Due>, more: List<JsonObject>) {
    val run = LocalRunner.current; var all by remember { mutableStateOf(false) }
    val shown = if (all || dues.size <= 4) dues else dues.take(4)
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        shown.forEachIndexed { i, due -> DueLine(due, i > 0 && due.day.isNotEmpty() && shown[i - 1].day == due.day) }
        if (shown.size < dues.size) SoftButton(restSaid(dues.size - shown.size), Modifier.padding(top = 8.dp)) { all = true }
        // «كلّ الدروس», as the server offers it over them.
        more.forEach { m -> QuietTouch(m.s("label") ?: "") { run.perform(m.o("action")) } }
    }
}
@Composable private fun DueLine(due: Due, again: Boolean) {
    val p = LocalPalette.current; val run = LocalRunner.current; val wide = 58.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(Modifier.fillMaxWidth().then(if (due.action != null) Modifier.pressable { run.perform(due.action) } else Modifier.semantics(mergeDescendants = true) { }).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(wide).align(Alignment.Top)) {
            if (due.day.isEmpty()) Icon(iconOf(due.icon), null, tint = p.accent, modifier = Modifier.padding(top = 2.dp).size(20.dp))
            else Words(if (again) "" else due.day, Modifier.semantics { contentDescription = due.day }, color = p.accent, style = plex(14, 24, FontWeight.Bold))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Words(due.what, color = p.head, style = plex(15.5f, 24, FontWeight.SemiBold)); if (due.where.isNotBlank()) Words(due.where, color = p.muted, style = plex(14, 22)) }
        if (due.action != null) Onward()
    }
}

/* ——— The names over a sky: one large, the others a touch away ——— */
internal class NameTab(val id: String, val name: String, val status: String, val on: Boolean, val go: () -> Unit)
private fun Room.held(): Float = minOf(letters, 1.25f) / letters
internal fun Ruler.namesHigh(greet: String, names: List<NameTab>, room: Room): Dp {
    val hello = high(greet, plex(15, 24, FontWeight.Medium), room.beside()); if (names.size < 2) return hello + named(names.firstOrNull()?.name ?: "", room.beside(), room.letters).high
    val cap = room.held(); return hello + maxOf(46.dp, line(30 * cap, 46 * cap), line(18 * cap, 22 * cap) + line(13 * cap, 18 * cap))
}
/** The chosen name is a little smaller where that keeps all of them in sight; where nothing does, they slide. */
private fun Ruler.chosen(names: List<NameTab>, room: Room): TextStyle {
    val cap = room.held(); val others = names.filter { !it.on }.fold(0.dp) { sum, tab -> sum + 18.dp + maxOf(44.dp, wide(tab.name, plex(18 * cap, 22 * cap, FontWeight.SemiBold)), wide(tab.status, plex(13 * cap, 18 * cap))) }; val name = names.firstOrNull { it.on }?.name ?: ""
    return listOf(30, 28, 26).map { plex(it * cap, 46 * cap, FontWeight.Bold) }.let { all -> all.firstOrNull { wide(name, it) + others <= room.beside() } ?: all[0] }
}
@Composable private fun BoxScope.Names(room: Room, greet: String, names: List<NameTab>, entrance: Entrance) {
    val ruler = rememberRuler(); val cap = room.held(); val large = remember(names, room.width, room.letters, ruler) { ruler.chosen(names, room) }
    Column(Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp, start = 24.dp).width(room.beside()).risen({ entrance.words.value }).semantics { isTraversalGroup = true }) {
        Words(greet, color = SkySecond, style = plex(15, 24, FontWeight.Medium))
        if (names.size < 2) Words(names.firstOrNull()?.name ?: "", Modifier.semantics { heading() }, color = Color.White, style = ruler.named(names.firstOrNull()?.name ?: "", room.beside(), room.letters).style)
        else AnimatedContent(names, Modifier.fillMaxWidth(), label = "names", contentKey = { list -> list.firstOrNull { it.on }?.id }, transitionSpec = { (fadeIn(tween(220, 40)) + slideInHorizontally(tween(260)) { -it / 8 }) togetherWith (fadeOut(tween(120)) + slideOutHorizontally(tween(260)) { it / 8 }) using SizeTransform(clip = false) }) { list ->
            val scroll = rememberScrollState()
            // Names that do not fit slide sideways, and fade where they go on.
            Row(Modifier.fillMaxWidth().graphicsLayer { alpha = 0.99f; compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); if (scroll.canScrollForward) drawRect(Brush.horizontalGradient(0f to Color.Transparent, (28.dp.toPx() / size.width).coerceIn(0f, 1f) to Color.Black), blendMode = BlendMode.DstIn) }.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                list.sortedByDescending { it.on }.forEach { tab ->
                    if (tab.on) Words(tab.name, Modifier.heightIn(min = 46.dp).clearAndSetSemantics { heading(); selected = true; contentDescription = tab.name }, color = Color.White, style = large, softWrap = false)
                    else Column(Modifier.semantics(mergeDescendants = true) { role = Role.Button }.pressable(onClick = tab.go).heightIn(min = 44.dp).widthIn(min = 44.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Words(tab.name, color = SkySecond, style = plex(18 * cap, 22 * cap, FontWeight.SemiBold), softWrap = false)
                        if (tab.status.isNotBlank()) Words(tab.status, color = SkySecond, style = plex(13 * cap, 18 * cap), softWrap = false)
                    }
                }
            }
        }
    }
}

/* ——— The student ——— */
private class StudentRead(blocks: List<JsonObject>) {
    private val pack = Pack(blocks)
    val hero = pack.one("hero"); val verdict = pack.one("verdict"); val steps = pack.one("steps")
    /** Beside a portion or a report the sky has no place for it: it stays with what is drawn at the foot. */
    val empty = if (verdict == null && steps == null) pack.one("empty") else null
    val quests = pack.part("مهامّ اليوم"); val lessons = pack.part("دروس الحلقة"); val activities = pack.part("أنشطة الأسبوع")
    val circle = pack.part("حلقتي", "mates"); val meter = if (circle != null) pack.one("meter") else null
    val rest = pack.rest()
    val today: LocalDate = dayNamed(hero?.s("eyebrow")) ?: Outside.dayOf(System.currentTimeMillis())
    /** What is required, the first first: its kind and its name. */
    val portions: List<Pair<String, String>> = steps?.a("items")?.map { (it.s("kind") ?: "") to (it.s("title") ?: "") }?.takeIf { it.isNotEmpty() } ?: listOfNotNull(steps?.s("title")?.let { "" to it })
}
/** Where the words, the figure and the crest are, reckoned from the words themselves. [foot]: the middle of the rug, a little under the figure. */
internal class SkyPlan(val down: Boolean, val figure: Dp, val middle: Dp, val foot: Dp, val top: Dp, val wide: Dp, val gap: Dp, val size: Int, val pitch: Dp, val lean: Dp, val crest: Dp)
private const val TALL_FIGURE = 234f / 169.2f
/**
 * The portion beside the figure; or, when a line of it is too long, the letters are large or its lines are many, the words
 * take the whole width and the figure goes down beside the thread. With the largest letters, or on the narrowest phone, the
 * figure is left out. No line is ever cut, and none touches the figure.
 */
internal fun Ruler.planPortion(room: Room, greeted: Dp, eyebrow: String, portions: List<Pair<String, String>>, labels: List<String>): SkyPlan {
    val first = portions.firstOrNull()?.second ?: ""; val others = portions.drop(1); val lines = portions.size
    val figure = if (room.low) 104.dp else if (room.small) 112.dp else 134.dp; val middle = if (room.small) 86.dp else 102.dp
    val column = room.box - 24.dp - (middle + figure / 2 + 12.dp); val nameFoot = room.top + 7.dp + greeted
    val otherWide = others.map { wide(it.first, plex(14, 26)) + 8.dp + wide(it.second, plex(15, 26, FontWeight.SemiBold)) }
    val widest = (otherWide + wide(eyebrow, plex(14, 22, FontWeight.SemiBold)) + wide(first, plex(30, 42, FontWeight.Bold))).fold(0.dp) { a, b -> maxOf(a, b) }
    val thread = if (labels.isEmpty()) 0.dp else 43.dp + line(14, 22); val row = maxOf(line(14, 26), line(15, 26))
    // The first bead draws in from the margin as far as the word under it is wider than itself.
    val lean = if (labels.isEmpty()) 0.dp else ((wide(labels[0], plex(14, 22, FontWeight.Bold)) - 36.dp) / 2).coerceAtLeast(0.dp); val between = (labels.size - 1).coerceAtLeast(1)
    if (!room.low && (room.large || room.width < 340.dp || lines > 3 || widest + 1.dp > column || labels.isNotEmpty() && lean + 63.dp * between + 36.dp > column)) {
        val full = room.box - 48.dp
        val size = listOf(30, 28, 26).firstOrNull { wide(first, plex(it, 42, FontWeight.Bold)) + 1.dp <= full } ?: 26
        var textFoot = maxOf(room.top + 81.dp, nameFoot + 6.dp); val top = textFoot
        textFoot += line(14, 22) + high(first, plex(size, 42, FontWeight.Bold), full)
        others.forEachIndexed { i, other -> textFoot += if (otherWide[i] + 1.dp <= full) row else line(14, 26) + high(other.second, plex(15, 26, FontWeight.SemiBold), full) }
        val small = if (room.large) 104.dp else 110.dp; val at = small * 0.7f; val left = room.box - 24.dp - (at + small / 2 + 12.dp)
        val label = labels.fold(0.dp) { a, b -> maxOf(a, wide(b, plex(14, 22, FontWeight.Bold))) }
        val alone = room.width < 340.dp || room.letters >= 1.6f || lean + maxOf(label + 6.dp, 44.dp) * between + 36.dp > left
        val pitch = minOf(if (room.large) 77.dp else 67.dp, ((if (alone) full else left) - 36.dp - lean) / between)
        val wordsFoot = (if (labels.isEmpty()) textFoot else textFoot + 18.dp + thread) + 14.dp
        val foot = if (alone) wordsFoot else maxOf(wordsFoot, textFoot + 12.dp + small * TALL_FIGURE)
        return SkyPlan(true, if (alone) 0.dp else small, at, foot, top, full, 18.dp, size, pitch, lean, foot + 50.dp)
    }
    val text = line(14, 22) + line(30, 42) + row * others.size
    val from = maxOf(room.top + if (room.small) 59.dp else if (lines >= 3) 81.dp else 91.dp, nameFoot + 4.dp)
    val base = room.top + if (room.low) 300.dp else if (room.small) 299.dp else 363.dp
    val wish = if (room.small || room.low) 14.dp else if (lines >= 3) 20.dp else 30.dp
    val gap = listOf(wish, 20.dp, 14.dp).firstOrNull { it <= wish && from + text + it + thread + 46.dp <= base } ?: 14.dp
    val words = text + if (labels.isEmpty()) 0.dp else gap + thread
    val crest = maxOf(base, from + words + 46.dp); val foot = crest - if (room.small) 42.dp else 50.dp
    // A matn has no steps: its words stand against the middle of the figure.
    val top = if (labels.isEmpty()) maxOf(from, foot - 4.dp - figure * TALL_FIGURE / 2 - words / 2) else from
    return SkyPlan(false, figure, middle, foot, top, column, gap, 30, 63.dp, lean, crest)
}
/** The student's own figure on its rug, or the mushaf on its stand, with the light behind it. */
@Composable private fun BoxScope.Figure(art: String, stand: Boolean, figure: Dp, middle: Dp, foot: Dp, entrance: Entrance) {
    if (figure <= 0.dp) return
    val high = figure * TALL_FIGURE; val rug = figure * 1.4f
    Rings(middle + 2.dp, foot - 6.dp)
    // The mushaf is wider than he is, and the words stand nearer to it: its light is smaller, and drawn away from them.
    if (stand) Light(middle - 8.dp, foot - figure * 0.65f, figure * 1.05f, 0.55f, entrance) else Light(middle + 4.dp, foot - high * 0.55f, figure * 1.164f, 0.62f, entrance)
    Box(Modifier.fillMaxSize().risen({ entrance.scene.value }, 16.dp)) {
        Rug(rug, at(middle - rug / 2, foot - 28.dp))
        if (stand) { val w = figure * 1.18f; val h = w * (95.6f / 118.6f); Cut("mushaf-stand", at(middle - w / 2, foot - h - 2.dp).size(w, h)) } else Cut(art, at(middle - figure / 2, foot - high - 4.dp).size(figure, high))
    }
}
/** The steps on their thread: done, now, and next. A step that is done turns green, the thread runs on to the next, and that one turns white. */
@Composable private fun StepThread(steps: List<JsonObject>, pitch: Dp, lean: Dp, entrance: Entrance) {
    val still = rememberStill(); val states = steps.map { it.s("state") }; val high = 43.dp + rememberRuler().line(14, 22)
    val said = "الخطوات: " + steps.joinToString(". ") { "${it.s("label")}، " + when (it.s("state")) { "done" -> "تمّت"; "now" -> "الآن"; else -> "بعدها" } } + "."
    val runs = states.dropLast(1).map { state -> animateFloatAsState(if (state == "done") 1f else 0f, if (still) snap() else tween(320, 240), label = "run") }
    Box(Modifier.padding(start = lean).size(36.dp + pitch * (steps.size - 1), high).clearAndSetSemantics { contentDescription = said }) {
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val bead = 36.dp.toPx(); val step = pitch.toPx(); val y = size.height / 2
            runs.forEachIndexed { i, run ->
                // From the right: each run leaves the bead before it and reaches the one after.
                val from = size.width - step * i - bead; val to = size.width - step * (i + 1)
                val drawn = (entrance.thread.value * runs.size - i).coerceIn(0f, 1f)
                if (drawn > 0f) drawLine(Color.White.copy(alpha = 0.34f), Offset(from, y), Offset(from + (to - from) * drawn, y), 2.5.dp.toPx(), StrokeCap.Round)
                val done = run.value * drawn
                if (done > 0f) drawLine(Brand.green, Offset(from, y), Offset(from + (to - from) * done, y), 2.5.dp.toPx(), StrokeCap.Round)
            }
        }
        steps.forEachIndexed { i, step ->
            val state = states[i]; val now = state == "now"; val done = state == "done"
            val fill by animateColorAsState(if (done) Brand.green else if (now) Color.White else Color.White.copy(alpha = 0.13f), if (still) snap() else tween(240, if (now) 560 else 0), label = "bead")
            Box(Modifier.offset(x = pitch * i).size(36.dp).drawBehind { if (now) drawCircle(Color.White.copy(alpha = 0.2f), size.minDimension / 2 + 5.dp.toPx()) }.clip(CircleShape).background(fill).then(if (done || now) Modifier else Modifier.border(1.5.dp, Color.White.copy(alpha = 0.42f), CircleShape)), Alignment.Center) {
                if (done) Icon(Icons.Filled.Check, null, tint = Brand.navy, modifier = Modifier.size(20.dp)) else Icon(iconOf(step.s("icon")), null, tint = if (now) Brand.blue else Color.White, modifier = Modifier.size(20.dp))
            }
            Words(step.s("label") ?: "", Modifier.offset(x = pitch * i + 18.dp - pitch / 2, y = 43.dp).width(pitch), color = Color.White, style = plex(14, 22, if (now) FontWeight.Bold else FontWeight.Medium), textAlign = TextAlign.Center, softWrap = false, overflow = TextOverflow.Visible)
        }
    }
}

@Composable private fun StudentHome(room: Room, place: String, blocks: List<JsonObject>, refreshing: Boolean, onRefresh: () -> Unit) {
    val nav = LocalNav.current; val run = LocalRunner.current; val shell = LocalShell.current; val ruler = rememberRuler()
    val read = remember(blocks) { StudentRead(blocks) }; val hero = read.hero; val steps = read.steps; val verdict = read.verdict; val empty = read.empty
    val girl = shell?.b("girl") == true || hero?.b("girl") == true
    // Nothing is open to whoever is not accepted yet: the only sky with no button.
    val closed = hero == null && empty != null
    val known = shell?.has("girl") == true || hero?.has("girl") == true; val art = Arts.named("student-boy", girl)
    val usual = hero?.s("title") ?: "السلام عليكم يا"; val greet = greeting(room, usual); val said = ruler.greeted(room, greet, hero?.s("name") ?: shell?.s("name") ?: "", hero?.s("pill")?.takeIf { it.isNotBlank() }, together = room.small && greet == usual)
    val nameFoot = room.top + 7.dp + said.high
    val primary = steps?.o("primary"); val second = steps?.o("secondary"); val prize = verdict?.o("action"); val ready = steps?.s("ready")
    val challenge = { nav.push(challengeRoute(steps)) }
    val act = when {
        closed -> empty?.o("action")?.let { a -> Act(a.s("label") ?: "", null) { run.perform(a.o("action")) } }
        prize != null -> Act(if (girl) "انظري إلى بستانكِ" else "انظر إلى بستانك", "garden") { run.perform(prize) }
        primary != null -> { val now = steps?.a("steps")?.firstOrNull { it.s("state") == "now" }?.s("label"); val label = primary.s("label") ?: ""; Act(label, primary.s("icon"), now ?: label.substringBefore(' '), steps?.s("say")) { run.perform(primary.o("action")) } }
        ready != null -> Act("تحدّي الوِرد", "shuffle", go = challenge)
        second != null && !second.b("done") -> Act(second.s("label") ?: "", second.s("icon")) { run.perform(second.o("action")) }
        else -> Act(if (girl) "افتحي مصحفكِ" else "افتح مصحفك", "mushaf") { nav.select("mushaf") }
    }
    val quiet = when {
        closed || prize != null -> null
        primary == null && ready != null -> Quiet(ready, done = true)
        second != null && second.b("done") -> Quiet(second.s("label") ?: "", done = true)
        primary != null && second != null -> Quiet(second.s("label") ?: "") { run.perform(second.o("action")) }
        else -> null
    }
    val page: @Composable ColumnScope.() -> Unit = { StudentPage(room, read, girl, quiet != null, closed, challenge) }
    val alone = room.letters >= 1.6f || room.width < 340.dp
    val figure = if (alone) 0.dp else if (room.low || room.large) 104.dp else if (room.small) 112.dp else 134.dp
    val middle = if (room.small || room.large) 86.dp else 102.dp; val down = (if (room.small) 42.dp else 50.dp) + room.lift
    if (verdict != null) {
        // Heard today: the mark, large; with the marks hidden, the words and five small beads.
        val big = verdict.s("big"); val parts = (verdict.s("title") ?: "").split(" · "); val stars = verdict.i("stars")
        val wide = room.box - 24.dp - if (alone) 24.dp else middle + figure / 2 + 12.dp; val top = maxOf(room.top + if (room.small) 62.dp else 85.dp, nameFoot + 6.dp)
        val after = parts.drop(1).joinToString(" · "); val name = if (big != null) plex(20, 30, FontWeight.Bold) else plex(28, 40, FontWeight.Bold)
        val words = ruler.line(14, 22) + (if (big != null) ruler.line(72, 84) else 0.dp) + ruler.high(parts[0], name, wide) + (if (after.isNotBlank()) ruler.high(after, plex(15, 24, FontWeight.Medium), wide) else 0.dp) + (if (big == null && stars != null) 26.dp else 0.dp) + if (verdict.s("fruits") != null) 14.dp + maxOf(36.dp, ruler.line(15, 26) + 10.dp) else 0.dp
        val crest = maxOf(room.top + if (room.low) 300.dp else if (room.small) 299.dp else 363.dp, top + words + 46.dp + room.lift)
        SkyPage(place, room, crest, act, quiet, verdict.s("eyebrow") ?: "اليوم", refreshing = refreshing, onRefresh = onRefresh, sky = { entrance ->
            Figure(art, !known, figure, middle, crest - down, entrance); Greeting(room, said, entrance); AccountPill(room)
            Column(Modifier.align(Alignment.TopStart).padding(top = top, start = 24.dp).width(wide).risen({ entrance.words.value }).semantics(mergeDescendants = true) { isTraversalGroup = true; liveRegion = LiveRegionMode.Polite }) {
                Words(verdict.s("eyebrow") ?: "", color = SkyGreen, style = plex(14, 22, FontWeight.SemiBold))
                if (big != null) Words(big, color = Color.White, style = plex(72, 84, FontWeight.Bold), softWrap = false)
                Words(parts[0], color = Color.White, style = name)
                if (after.isNotBlank()) Words(after, color = SkySecond, style = plex(15, 24, FontWeight.Medium))
                if (big == null && stars != null) Row(Modifier.padding(top = 14.dp).clearAndSetSemantics { contentDescription = "${stars.ar()} من ٥" }, horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(5) { Box(Modifier.size(12.dp).clip(CircleShape).background(if (it < stars) Brand.green else Color.White.copy(alpha = 0.24f))) } }
                verdict.s("fruits")?.let { Words(it, Modifier.padding(top = 14.dp).clip(CircleShape).background(Brand.green200).heightIn(min = 36.dp).padding(horizontal = 16.dp, vertical = 5.dp), color = Brand.navy, style = plex(15, 26, FontWeight.Bold)) }
            }
        }, page = page)
    } else if (steps != null) {
        val portions = read.portions; val thread = steps.a("steps"); val eyebrow = listOfNotNull(steps.s("eyebrow"), portions.firstOrNull()?.first?.takeIf { it.isNotBlank() }).joinToString(" · ")
        val plan = remember(read, room.width, room.height, room.top, room.letters, ruler) { ruler.planPortion(room, said.high, eyebrow, portions, thread.map { it.s("label") ?: "" }) }
        SkyPage(place, room, plan.crest, act, quiet, portions.firstOrNull()?.second ?: "اليوم", refreshing = refreshing, onRefresh = onRefresh, sky = { entrance ->
            Figure(art, !known, plan.figure, plan.middle, plan.foot, entrance); Greeting(room, said, entrance); AccountPill(room)
            Column(Modifier.align(Alignment.TopStart).padding(top = plan.top, start = 24.dp).width(plan.wide).risen({ entrance.words.value }).semantics { isTraversalGroup = true }) {
                Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Words(eyebrow, color = SkyGreen, style = plex(14, 22, FontWeight.SemiBold))
                    Words(portions.firstOrNull()?.second ?: "", color = Color.White, style = plex(plan.size, 42, FontWeight.Bold))
                    portions.drop(1).forEach { (kind, title) -> Portion(kind, title, plan.wide, ruler) }
                }
                if (thread.isNotEmpty()) { Spacer(Modifier.height(plan.gap)); StepThread(thread, plan.pitch, plan.lean, entrance) }
            }
        }, page = page)
    } else {
        // No portion yet: the mushaf waits on its stand, and the day is said in its place. All of it is white: it stands in the light of the mushaf.
        val split = meetingSplit(hero?.s("text")); val note = listOfNotNull(empty?.s("title"), empty?.s("text")).filter { it.isNotBlank() }
        val lines: List<Triple<String, TextStyle, Color>> = when {
            closed -> listOf(Triple(empty?.s("title") ?: "", plex(30, 42, FontWeight.Bold), Color.White), Triple(empty?.s("text") ?: "", plex(16, 26, FontWeight.Medium), Color.White))
            split != null -> listOf(Triple(split.first, plex(30, 42, FontWeight.Bold), Color.White), Triple(split.second, plex(16, 26, FontWeight.Medium), Color.White), Triple(note.joinToString(" "), plex(14.5f, 23), Color.White))
            !hero?.s("text").isNullOrBlank() -> listOf(Triple(hero?.s("text") ?: "", plex(20, 32, FontWeight.SemiBold), Color.White), Triple(note.joinToString(" "), plex(14.5f, 23), Color.White))
            else -> listOf(Triple(empty?.s("text") ?: "", plex(22, 34, FontWeight.Bold), Color.White))
        }.filter { it.first.isNotBlank() }
        val stand = !closed || !known; val half = if (stand) figure * 0.59f else figure / 2
        val wide = room.box - 24.dp - if (alone) 24.dp else middle + half + 12.dp; val top = maxOf(room.top + if (room.small) 66.dp else 99.dp, nameFoot + 10.dp)
        val words = lines.fold(0.dp) { sum, line -> sum + ruler.high(line.first, line.second, wide) } + 14.dp
        val crest = maxOf(room.top + if (room.low) 300.dp else if (room.small) 287.dp else 337.dp, top + words + 46.dp + room.lift)
        SkyPage(place, room, crest, act, quiet, if (closed) null else "اليوم", refreshing = refreshing, onRefresh = onRefresh, sky = { entrance ->
            Figure(art, stand, figure, middle, crest - down, entrance); Greeting(room, said, entrance); AccountPill(room)
            Column(Modifier.align(Alignment.TopStart).padding(top = top, start = 24.dp).width(wide).risen({ entrance.words.value }).semantics(mergeDescendants = true) { isTraversalGroup = true; liveRegion = LiveRegionMode.Polite }) {
                lines.forEachIndexed { i, (text, style, color) -> Words(text, Modifier.padding(top = if (i == 2) 12.dp else if (i == 1) 2.dp else 0.dp), color = color, style = style) }
            }
        }, page = page)
    }
}
/** Another portion of the day: its kind, then its name; the name goes under its kind when they do not fit one line. */
@Composable private fun Portion(kind: String, title: String, within: Dp, ruler: Ruler) {
    val quiet = plex(14, 26); val strong = plex(15, 26, FontWeight.SemiBold)
    if (ruler.wide(kind, quiet) + 9.dp + ruler.wide(title, strong) <= within) Row(verticalAlignment = Alignment.CenterVertically) { if (kind.isNotBlank()) { Words(kind, color = SkySecond, style = quiet, softWrap = false); Spacer(Modifier.width(8.dp)) }; Words(title, color = Color.White, style = strong, softWrap = false) }
    else Column { Words(kind, color = SkySecond, style = quiet); Words(title, color = Color.White, style = strong) }
}

@Composable private fun ColumnScope.StudentPage(room: Room, read: StudentRead, girl: Boolean, quiet: Boolean, closed: Boolean, challenge: () -> Unit) {
    val nav = LocalNav.current; val run = LocalRunner.current; val p = LocalPalette.current; val air = airs(p); val steps = read.steps
    if (closed) { Others(read.rest); return }
    if (read.verdict != null) {
        val lines = read.verdict.a("lines")
        if (lines.isNotEmpty()) {
            Head(if (girl) "ما سمّعتِه" else "ما سمّعتَه", top = if (quiet) 14.dp else 28.dp)
            lines.forEachIndexed { i, line -> Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.drawBehind { if (i < lines.lastIndex || steps != null) drawRect(air.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Words(line.s("label") ?: "", Modifier.weight(1f), color = p.head, style = plex(16, 25, FontWeight.Bold)); Spacer(Modifier.width(12.dp)); Words(line.s("text") ?: "", color = if (line.s("tone") == "green") p.head else p.muted, style = plex(14, 22, FontWeight.Medium)) } }
        }
        // The next portion follows what was heard, and its first step is a touch away.
        if (steps != null) read.portions.forEachIndexed { i, (kind, title) ->
            val go = if (i > 0) null else steps.o("primary")?.o("action")
            Row(Modifier.fillMaxWidth().then(if (go != null) Modifier.pressable { run.perform(go) } else if (i == 0 && steps.s("ready") != null) Modifier.pressable(onClick = challenge) else Modifier.semantics(mergeDescendants = true) { }).heightIn(min = 68.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(air.soft2), Alignment.Center) { Icon(iconOf("mushaf"), null, tint = p.accent, modifier = Modifier.size(22.dp)) }; Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) { Words(title, color = p.head, style = plex(16, 25, FontWeight.Bold)); Words(if (i == 0) listOfNotNull(steps.s("eyebrow"), kind.takeIf { it.isNotBlank() }).joinToString(" · ") else kind, color = p.muted, style = plex(14, 22)) }
                if (go != null) Onward()
            }
        }
    }
    Parts(room, {
        StudentTiles(room, girl, if (read.verdict != null) 26.dp else if (quiet) 14.dp else 32.dp, challenge) { nav.push(voiceRoute(passageIn(read.portions.firstOrNull()?.second), steps?.o("primary")?.o("action")?.i("reciter") ?: 6)) }
        read.quests?.let { part ->
            HeadOf(part.head)
            part.rows.forEachIndexed { i, row -> val done = row.s("icon") == "check"
                Row(Modifier.fillMaxWidth().then(row.o("action")?.let { a -> Modifier.pressable { run.perform(a) } } ?: Modifier.semantics(mergeDescendants = true) { }).drawBehind { if (i < part.rows.lastIndex) drawRect(air.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (done) Ticked(24.dp, Modifier.semantics { contentDescription = "تمّت" }) else Box(Modifier.size(24.dp).border(2.dp, Brand.blue300, CircleShape)); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Words(row.s("title") ?: "", color = p.head, style = plex(15.5f, 24, FontWeight.SemiBold)); row.s("sub")?.takeIf { it.isNotBlank() }?.let { Words(it, color = p.muted, style = plex(14, 22)) } }
                    row.s("trailing")?.let { Words(it, Modifier.padding(start = 10.dp), color = p.accent, style = plex(14, 22, FontWeight.Bold)) }
                } }
        }
        val circle = circleIn(read.circle?.head?.s("sub")); val text = read.hero?.s("text"); val activities = read.activities?.rows ?: emptyList()
        Head("هذا الأسبوع", dayLine(read.hero?.s("eyebrow")))
        Week(read.today, ReadDays.list, weekMarks(setOfNotNull(if (!text.isNullOrBlank()) "اليوم" else null, circle?.day), activities, read.today), girl)
        // The sky with no portion has said the meeting already.
        val told = read.steps == null && read.verdict == null && !text.isNullOrBlank()
        Agenda(agendaOf(text, circle, girl, told, (read.lessons?.rows ?: emptyList()) + activities, read.today), listOfNotNull(read.lessons?.head?.o("action"), read.activities?.head?.o("action")))
    }, {
        read.circle?.let { part ->
            val mates = part.body.a("items"); val seats = mates.mapIndexed { i, m -> Seat("mate-$i", m.s("name") ?: "", (m.s("name") ?: "").take(1), m.b("girl"), Place.PRESENT, me = m.b("me")) }
            if (mates.isNotEmpty()) {
                HeadOf(part.head, circleIn(part.head.s("sub"))?.line)
                BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp), Alignment.TopCenter) {
                    val wide = minOf(290.dp, maxWidth)
                    // A soft light on the page, for a white head-dress to be seen on white.
                    Box(Modifier.matchParentSize().drawBehind { val r = 150.dp.toPx(); val c = Offset(size.width / 2, 80.dp.toPx()); scale(1f, 0.64f, c) { drawCircle(Brush.radialGradient(0f to air.soft2, 0.3f to air.soft2, 1f to air.soft2.copy(alpha = 0f), center = c, radius = r), r, c) } })
                    HalaqaScene(seats, seats.firstOrNull { it.me }?.id, girlsIn(seats), wide, part = WholeScene, named = true, about = "حلقتك: " + namesSaid(seats.filter { !it.me }.map { it.name }).ifEmpty { "أنت وحدك فيها" })
                }
                mates.firstOrNull { it.b("me") }?.s("star")?.let { Words((if (girl) "نجمكِ هذا الأسبوع: " else "نجمك هذا الأسبوع: ") + it, Modifier.fillMaxWidth().padding(top = 6.dp), color = p.accent, style = plex(15, 24, FontWeight.SemiBold), textAlign = TextAlign.Center) }
                read.meter?.let { m -> val share = ((m.d("value") ?: 0.0) / (m.d("max") ?: 1.0).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp)) { Words(m.s("label") ?: "", Modifier.weight(1f), color = p.head, style = plex(15, 24, FontWeight.SemiBold)); Words(m.s("text") ?: "${(share * 100).roundToInt().ar()}٪", color = p.accent, style = plex(15, 24, FontWeight.Bold)) }
                    ThinBar(share)
                }
            }
        }
    })
    Others(read.rest)
}
/** Seven beads: three days back, today in the middle, three ahead. A bead is filled for a day he read on; an empty one says nothing. */
@Composable private fun Week(today: LocalDate, read: Set<String>, marks: Map<Int, String>, girl: Boolean) {
    val p = LocalPalette.current; val air = airs(p); val ruler = rememberRuler()
    val did = (-3..3).filter { today.plusDays(it.toLong()).toString() in read }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp).clearAndSetSemantics { contentDescription = weekSaid(did, marks, today, girl) }) {
        val column = maxWidth / 7; val bead = minOf(38.dp, column - 5.dp); val days = (-3..3).map { today.plusDays(it.toLong()).dayOfWeek.value }
        val short = days.any { ruler.wide(DAYS.getValue(it), plex(12.5f, 18, FontWeight.Medium)) > column }
        Canvas(Modifier.fillMaxWidth().height(bead)) { val half = column.toPx() / 2; drawLine(air.line, Offset(half, size.height / 2), Offset(size.width - half, size.height / 2), 2.5.dp.toPx()) }
        Row(Modifier.fillMaxWidth()) {
            (-3..3).forEach { on ->
                val now = on == 0; val done = on in did; val mark = marks[on]
                Column(Modifier.width(column), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(bead).drawBehind { if (now) drawCircle(air.soft2, size.minDimension / 2 + 4.dp.toPx()) }.clip(CircleShape).background(if (done) Brand.green else air.page).then(if (now) Modifier.border(2.dp, p.accent, CircleShape) else if (done) Modifier else Modifier.border(2.dp, air.line, CircleShape)), Alignment.Center) {
                        if (done) Icon(Icons.Filled.Check, null, tint = Brand.navy, modifier = Modifier.size(20.dp)) else if (mark != null) Icon(iconOf(mark), null, tint = p.accent, modifier = Modifier.size(19.dp))
                    }
                    val day = days[on + 3]
                    Words(if (now && !short) "اليوم" else if (short) SHORT.getValue(day) else DAYS.getValue(day), Modifier.padding(top = 6.dp), color = if (now) p.head else p.muted, style = plex(12.5f, 18, if (now) FontWeight.Bold else FontWeight.Medium), softWrap = false, overflow = TextOverflow.Visible)
                }
            }
        }
    }
}
private val SHORT = mapOf(7 to "أح", 1 to "اث", 2 to "ثل", 3 to "أر", 4 to "خم", 5 to "جم", 6 to "سب")

@Composable private fun StudentTiles(room: Room, girl: Boolean, top: Dp, challenge: () -> Unit, voice: () -> Unit) {
    val air = airs(LocalPalette.current)
    TwoTiles(room, top, { modifier -> Tile("تحدّي الوِرد", if (girl) "رتّبي الآيات وأكمليها" else "رتّب الآيات وأكملها", air.tileA, 156.dp, room.large, modifier, challenge) { orderArt() } }, { modifier -> Tile(if (girl) "سجّلي صوتكِ" else "سجّل صوتك", if (girl) "واسمعي نفسكِ" else "واسمع نفسك", air.tileB, 156.dp, room.large, modifier, voice) { voiceArt() } })
}
/** Two tools side by side, or one under the other with large letters. */
@Composable private fun TwoTiles(room: Room, top: Dp, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (room.large) Column(Modifier.fillMaxWidth().padding(top = top), verticalArrangement = Arrangement.spacedBy(12.dp)) { first(Modifier.fillMaxWidth()); second(Modifier.fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth().padding(top = top), horizontalArrangement = Arrangement.spacedBy(12.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }
}
private fun DrawScope.line(from: Offset, to: Offset, color: Color, width: Float) = drawLine(color, from, to, width, StrokeCap.Round)
/** Two words in their places, a place open between them, and the word that goes there. */
private fun DrawScope.orderArt() {
    val round = CornerRadius(11f)
    drawRoundRect(Brand.blue, Offset(100f, 4f), Size(42f, 32f), round); line(Offset(111f, 20f), Offset(131f, 20f), Color.White, 4f)
    drawRoundRect(Brand.blue300, Offset(51.5f, 5f), Size(41f, 30f), CornerRadius(10.5f), Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
    drawRoundRect(Brand.blue, Offset(2f, 4f), Size(42f, 32f), round); line(Offset(13f, 20f), Offset(33f, 20f), Color.White, 4f)
    rotate(-9f, Offset(74f, 62f)) { drawRoundRect(Brand.green, Offset(51f, 46f), Size(44f, 32f), round); line(Offset(63f, 62f), Offset(83f, 62f), Brand.navy, 4f) }
}
private val BARS = floatArrayOf(14f, 26f, 40f, 24f, 34f, 18f, 28f, 12f)
private val MicPath by lazy { PathParser().parsePathString("M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3ZM19 10v2a7 7 0 0 1-14 0v-2M12 19v3").toPath() }
/** A voice as standing bars, half of them his and half the reciter's. */
private fun DrawScope.voiceArt() {
    BARS.forEachIndexed { i, high -> drawRoundRect(if (i < 4) Brand.blue300 else Brand.green, Offset(5f + i * 11f, 36f - high / 2), Size(5f, high), CornerRadius(2.5f)) }
    drawCircle(Brand.green, 23f, Offset(119f, 36f)); translate(107f, 24f) { drawPath(MicPath, Brand.navy, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

/* ——— The family ——— */
private val FAMILY_ROWS = setOf("line", "leave", "file", "another")
private class ParentRead(blocks: List<JsonObject>) {
    private val pack = Pack(blocks)
    val hero = pack.one("hero"); val kids = pack.one("kids")?.a("items") ?: emptyList(); val empty = pack.one("empty")
    val request = pack.heading("طلب "); val stages = pack.one("stages"); val buttons = pack.one("buttons")?.a("items") ?: emptyList()
    val absences = pack.all("note") { it.s("tone") == "warn" }; val need = pack.one("note") { it.s("icon") == "listen" }; val asks = pack.part("تحتاجكم")
    val stats = pack.one("stats") { s -> s.a("items").any { it.s("label") == "الحضور" } }; val verdict = pack.one("verdict")
    val lessons = pack.part("دروس الحلقة"); val activities = pack.part("أنشطة الأسبوع"); val dates = pack.part("مواعيدكم")
    private val loose = pack.all("rows") { b -> b.a("rows").any { it.s("id") in FAMILY_ROWS } }.flatMap { it.a("rows") }
    val line = loose.firstOrNull { it.s("id") == "line" }; val leave = loose.firstOrNull { it.s("id") == "leave" }; val file = loose.firstOrNull { it.s("id") == "file" }; val another = loose.firstOrNull { it.s("id") == "another" }
    val others = loose.filter { it.s("id") !in FAMILY_ROWS }; val rest = pack.rest()
    val today: LocalDate? = dayNamed(hero?.s("eyebrow"))
    val chosen = kids.firstOrNull { it.b("selected") } ?: kids.firstOrNull()
    val name: String = chosen?.s("name") ?: file?.s("title")?.takeIf { it.startsWith("ملف ") }?.removePrefix("ملف ") ?: request?.s("title")?.removePrefix("طلب ") ?: ""
    /** Null when nothing tells whether it is a son or a daughter: then no one is drawn, and it is never guessed. */
    val daughter: Boolean? = daughterIn(chosen, leave, need)
}
/** A row made here from something the server says in another block, so that it is touched like the others. */
private fun rowOf(id: String, title: String, sub: String?, icon: String, tone: String, action: JsonObject?): JsonObject = JsonObject().apply { addProperty("id", id); addProperty("title", title); if (sub != null) addProperty("sub", sub); addProperty("icon", icon); addProperty("tone", tone); if (action != null) add("action", action) }

/** What else the family's home tells, asked for once the home itself is on the screen: the last meetings and the teacher's word. If it does not come, its part is simply not there. */
@Composable private fun besides(id: String, params: Map<String, String>, rev: Int?, wanted: Boolean): JsonObject? {
    val key = remember(id, params) { Api.keyOf(id, params) }
    var data by remember(key) { mutableStateOf(if (wanted) Api.cached(key) else null) }
    LaunchedEffect(key, rev, wanted) { if (wanted) { delay(250); runCatching { Api.screen(id, params, null) }.getOrNull()?.let { data = it } } }
    return data?.o("screen")
}

@Composable private fun ParentHome(room: Room, route: Route, rev: Int?, blocks: List<JsonObject>, refreshing: Boolean, onRefresh: () -> Unit) {
    val nav = LocalNav.current; val run = LocalRunner.current; val shell = LocalShell.current; val ruler = rememberRuler()
    val read = remember(blocks) { ParentRead(blocks) }; val girl = read.daughter == true; val hero = read.hero
    val full = shell?.s("name") ?: ""; val greet = greeting(room, "${hero?.s("title") ?: "السلام عليكم،"} ${hero?.s("name") ?: full.substringBefore(' ')}")
    val accepted = read.stages == null && read.empty == null
    val tabs = shell?.a("tabs")?.mapNotNull { it.s("id") } ?: emptyList()
    val params = remember(route.params) { route.params.filterKeys { it == "student" } }
    val notebook = besides("notebook", params, rev, accepted && "notebook" in tabs); val alerts = besides("alerts", emptyMap(), rev, accepted && "alerts" in tabs)
    val sentence = when { read.stages != null -> stageSaid(read.stages, read.request?.s("sub")); read.empty != null -> Sentence(read.empty.s("text") ?: ""); else -> sentenceOf(read.stats, read.verdict, read.absences.firstOrNull(), girl) }
    val names = remember(read, run) { if (read.empty != null) listOf(NameTab("", read.empty.s("title") ?: "", "", true) { }) else if (read.kids.size > 1) read.kids.map { k -> NameTab(k.s("id") ?: k.s("name") ?: "", k.s("name") ?: "", k.s("status") ?: "", k === read.chosen) { run.perform(k.o("action")) } } else listOf(NameTab("", read.name, "", true) { }) }
    val absence = read.absences.firstOrNull(); val teacher = if (read.line?.s("title")?.contains("المعلّمة") == true) "المعلّمة" else "المعلّم"; val fresh = (read.line?.i("badge") ?: 0) > 0
    val needed = read.need?.o("action"); val needLabel = if (girl) "سمّعوا لها في البيت" else needed?.s("label") ?: "سمّعوا له في البيت"
    fun two(label: String) = label.split(' ').take(2).joinToString(" ")
    val act: Act? = when {
        absence?.o("action") != null -> absence.o("action")!!.let { a -> val l = a.s("label") ?: "اذكر السبب"; Act(l, "leave", two(l)) { run.perform(a.o("action")) } }
        needed != null -> Act(needLabel, "mic", two(needLabel)) { run.perform(needed.o("action")) }
        read.buttons.isNotEmpty() -> read.buttons[0].let { b -> val l = b.s("label") ?: ""; Act(l, b.s("icon"), two(l)) { run.perform(b.o("action")) } }
        read.line != null -> { val l = if (fresh) "اقرأ رسالة $teacher" else "تواصل مع $teacher"; Act(l, "message", two(l)) { run.perform(read.line.o("action")) } }
        read.empty?.o("action") != null -> read.empty.o("action")!!.let { a -> val l = a.s("label") ?: ""; Act(l, null, two(l)) { run.perform(a.o("action")) } }
        "alerts" in tabs && read.stages != null -> Act("اقرأ الإشعارات", "bell", "الإشعارات") { nav.select("alerts") }
        else -> null
    }
    val asksReason = absence?.o("action") != null; val asksHearing = !asksReason && needed != null; val asksLine = !asksReason && !asksHearing && read.buttons.isEmpty()
    // An absence of another day is named under its button when the sentence speaks of today.
    val quiet = if (asksReason) (if (sentence.ofAbsence) null else absence?.s("title")?.let { Quiet(it, it) }) else if (asksHearing) read.need?.s("text")?.let { Quiet(it, it.substringAfter(' ', "").ifBlank { null }) } else null
    val stages = read.stages?.a("items") ?: emptyList(); val say = plex(17, 28, FontWeight.Medium); val top = room.top + 81.dp; val within = room.box - 48.dp
    val saidTop = maxOf(top, room.top + 7.dp + ruler.namesHigh(greet, names, room) + 4.dp)
    val saidFoot = saidTop + (if (sentence.text.isBlank()) 0.dp else ruler.high(sentence.text, say, within)) + if (stages.isNotEmpty()) 34.dp else 0.dp
    // The two on their rug, as large as the sky has room for.
    val wide = if (room.low) 200.dp else if (room.letters >= 1.6f) 0.dp else 260.dp; val high = wide * (218f / 276f); val crest = maxOf(room.top + if (room.low) 300.dp else 385.dp, saidFoot + 8.dp + if (wide > 0.dp) high + 44.dp + room.lift else 50.dp); val floor = crest - room.lift
    SkyPage(route.id, room, crest, act, quiet, if (read.empty != null) null else read.name.ifBlank { "الرئيسية" }, refreshing = refreshing, onRefresh = onRefresh, sky = { entrance ->
        val middle = room.box / 2
        if (wide > 0.dp) {
            Rings(middle, floor - 62.dp); Light(middle, floor - 48.dp - high * 0.5f, 190.dp, 0.6f, entrance)
            Crossfade(read.daughter, Modifier.fillMaxSize(), tween(200), label = "family") { hers ->
                Box(Modifier.fillMaxSize().risen({ entrance.scene.value }, 16.dp)) {
                    if (hers == null) { Rug(188.dp, at(middle - 94.dp, floor - 82.dp)); Cut("mushaf-stand", at(middle - 79.dp, floor - 183.dp).size(158.dp, 127.dp)) }
                    else {
                        val rug = wide * (308f / 260f); Rug(rug, at(middle - rug / 2, floor - 102.dp * (wide / 260.dp)), alone = false)
                        // The drawing's own disc and rug are left out, and on a day of absence the heart with them.
                        Cut(if (hers) "welcome-family-girl" else "welcome-family", at(middle - wide / 2 - 4.dp, floor - 44.dp - high).size(wide, high), FAMILY, if (sentence.ofAbsence) (if (hers) setOf(0, 1, 2, 39, 40) else setOf(0, 1, 2, 47, 48)) else setOf(0, 1, 2))
                    }
                }
            }
        }
        Names(room, greet, names, entrance); AccountPill(room)
        Column(Modifier.align(Alignment.TopStart).padding(top = saidTop, start = 24.dp).width(within).risen({ entrance.words.value }).semantics(mergeDescendants = true) { isTraversalGroup = true; liveRegion = LiveRegionMode.Polite }) {
            Words(buildAnnotatedString { append(sentence.text); sentence.bold?.let { b -> val from = sentence.text.indexOf(b); if (from >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), from, from + b.length) } }, color = Color.White, style = say)
            if (stages.isNotEmpty()) StageBeads(stages)
        }
    }) { ParentPage(room, read, girl, teacher, fresh, notebook, alerts, asksReason, asksHearing, asksLine, needLabel, quiet != null, "file" in tabs, stages) }
}
private val FAMILY = Rect(88f, 22f, 364f, 240f)
/** Where the application stands, a small bead for each of its stages. */
@Composable private fun StageBeads(stages: List<JsonObject>) {
    val at = stages.indexOfFirst { it.s("state") == "now" }.let { if (it < 0) stages.lastIndex else it }
    Row(Modifier.padding(top = 14.dp).clearAndSetSemantics { contentDescription = "المرحلة ${(at + 1).ar()} من ${stages.size.ar()}" }.drawBehind { drawLine(Color.White.copy(alpha = 0.3f), Offset(7.dp.toPx(), size.height / 2), Offset(size.width - 7.dp.toPx(), size.height / 2), 2.dp.toPx()) }, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        stages.forEach { s -> val state = s.s("state"); Box(Modifier.size(14.dp).drawBehind { if (state == "now") drawCircle(Color.White.copy(alpha = 0.22f), 12.dp.toPx()); drawCircle(if (state == "done") Brand.green else if (state == "now") Color.White else Brand.blue300) }) }
    }
}
@Composable private fun ColumnScope.ParentPage(room: Room, read: ParentRead, girl: Boolean, teacher: String, fresh: Boolean, notebook: JsonObject?, alerts: JsonObject?, asksReason: Boolean, asksHearing: Boolean, asksLine: Boolean, needLabel: String, quiet: Boolean, hasFile: Boolean, stages: List<JsonObject>) {
    val run = LocalRunner.current; val p = LocalPalette.current
    val word = remember(alerts, read) { wordIn(alerts, read.name) }; val space = if (quiet) 24.dp else 32.dp; val headTop = if (quiet) 20.dp else 28.dp
    // What waits for the family and is not the button already.
    val asks = (read.asks?.rows ?: emptyList()) + read.absences.drop(if (asksReason) 1 else 0).mapIndexed { i, n -> rowOf("absence-$i", n.s("title") ?: "", n.s("text"), "leave", "blue", n.o("action")?.o("action")) } + (if (read.need != null && !asksHearing) listOf(rowOf("need", needLabel, read.need.s("text"), "mic", "green", read.need.o("action")?.o("action"))) else emptyList<JsonObject>())
    if (asks.isNotEmpty()) { val head = read.asks?.head; if (head != null) HeadOf(head, top = headTop) else Head("تحتاجكم", top = headTop); HomeRows(asks) }
    if (stages.isNotEmpty()) {
        Head("مراحل الطلب", read.request?.s("sub"), top = headTop)
        stages.forEachIndexed { i, s -> val state = s.s("state")
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.heightIn(min = 48.dp).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state == "done") Ticked(28.dp) else Box(Modifier.size(28.dp).clip(CircleShape).background(if (state == "now") Brand.blue else airs(p).soft2), Alignment.Center) { Words((i + 1).ar(), color = if (state == "now") Color.White else p.muted, style = plex(13, 18, FontWeight.Bold)) }
                Spacer(Modifier.width(14.dp)); Words(s.s("label") ?: "", color = if (state == "next") p.muted else p.head, style = plex(15.5f, 24, if (state == "now") FontWeight.Bold else FontWeight.SemiBold))
            } }
        read.buttons.drop(1).forEach { b -> SoftButton(b.s("label") ?: "", Modifier.padding(top = 14.dp), b.s("icon")) { run.perform(b.o("action")) } }
    }
    // What parts of the page there are decides how far the first of them stands from the button.
    val opened = asks.isNotEmpty() || stages.isNotEmpty()
    Parts(room, {
        if (word != null) WordBox(word.first, word.second, teacher, girl, fresh && !asksLine, Modifier.padding(top = if (opened) 26.dp else space), read.line?.o("action"))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val ruler = rememberRuler(); val column = maxOf(54.dp, ruler.wide("الثلاثاء", plex(12.5f, 18, FontWeight.Medium)) + 4.dp).let { if (maxWidth < 324.dp) maxOf(it - 4.dp, 50.dp) else it }
            val most = ((maxWidth / column).toInt() - 1).coerceIn(1, 5); val days = remember(notebook, read, most) { meetingsIn(notebook, read.today, most) }
            Column {
                if (days.before.size >= 2) { Head("آخر اللقاءات", top = if (word == null && !opened) headTop else 32.dp); Meets(days, read.stats?.a("items")?.firstOrNull { it.s("label") == "الحضور" }?.s("value") in CAME) }
                // Without the notebook what was heard today is written out here, for it is found nowhere else on this page.
                else read.verdict?.a("lines")?.takeIf { it.isNotEmpty() }?.let { lines -> Head(read.verdict?.s("eyebrow") ?: "تقرير اليوم", top = if (word == null && !opened) headTop else 32.dp); lines.forEach { l -> Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Words(l.s("label") ?: "", Modifier.weight(1f), color = p.head, style = plex(16, 25, FontWeight.Bold)); Words(l.s("text") ?: "", color = p.muted, style = plex(14, 22, FontWeight.Medium)) } } }
            }
        }
    }, {
        val leave = read.leave?.deepCopy()?.apply { addProperty("title", "استئذان جديد") }
        val rows = (read.dates?.rows ?: emptyList()) + listOfNotNull(leave, read.line?.takeIf { word == null && !asksLine }, read.file?.takeIf { !hasFile }) + read.others
        if (rows.isNotEmpty()) { val head = read.dates?.head; val over = if (word == null && notebook == null && !opened && !room.two) headTop else 32.dp; if (head != null) HeadOf(head, top = over) else Head("مواعيدكم", top = over); HomeRows(rows) }
        val today = read.today ?: Outside.dayOf(System.currentTimeMillis()); val dues = agendaOf(null, null, girl, true, (read.lessons?.rows ?: emptyList()) + (read.activities?.rows ?: emptyList()), today)
        if (dues.isNotEmpty()) { Head(if (read.activities != null) read.activities.head.s("title") ?: "أنشطة الأسبوع" else read.lessons?.head?.s("title") ?: ""); Agenda(dues, listOfNotNull(read.lessons?.head?.o("action"), read.activities?.head?.o("action"))) }
    })
    read.another?.let { row -> QuietTouch(row.s("title") ?: "", Modifier.padding(top = 24.dp)) { run.perform(row.o("action")) } }
    Others(read.rest)
}
private val CAME = setOf("حضر", "حضرت")
/** The teacher's last word, with the teacher beside it; touched, it opens the line with the halaqa. */
@Composable private fun WordBox(text: String, since: String, teacher: String, girl: Boolean, fresh: Boolean, modifier: Modifier, action: JsonObject?) {
    val p = LocalPalette.current; val air = airs(p); val run = LocalRunner.current; val figure = LocalDensity.current.fontScale < 1.6f && LocalConfiguration.current.screenWidthDp >= 340
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(air.soft).then(if (action != null) Modifier.pressable { run.perform(action) } else Modifier.semantics(mergeDescendants = true) { }).heightIn(min = 112.dp)) {
        if (figure) Box(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp).size(88.dp, 104.dp)) { Cut(if (teacher == "المعلّمة") "teacher-woman" else "teacher-man", Modifier.size(88.dp, 104.dp), if (teacher == "المعلّمة") Rect(-84.6f, -223.5f, 105.3f, 0.9f) else Rect(-84.6f, -225.6f, 105.4f, -1.1f)) }
        Column(Modifier.padding(start = 18.dp, top = 16.dp, bottom = 18.dp, end = if (figure) 104.dp else 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Words("كلمة $teacher", color = p.accent, style = plex(14, 22, FontWeight.Bold)); Spacer(Modifier.width(10.dp)); Words(since, color = p.muted, style = plex(13, 22), softWrap = false)
                if (fresh) { Spacer(Modifier.width(8.dp)); Words("جديدة", Modifier.clip(CircleShape).background(Brand.green).padding(horizontal = 9.dp), color = Brand.navy, style = plex(12, 20, FontWeight.Bold), softWrap = false) }
            }
            Words(text, Modifier.padding(top = 2.dp), color = p.head, style = plex(17, 28, FontWeight.SemiBold), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}
/** The last days on their thread, the newest beside today: the mark of each, or that they were away. */
@Composable private fun Meets(days: Meetings, came: Boolean) {
    val p = LocalPalette.current; val air = airs(p); val run = LocalRunner.current
    val all: List<Pair<JsonObject?, Boolean>> = days.before.map { Pair<JsonObject?, Boolean>(it, false) } + Pair<JsonObject?, Boolean>(days.today, true)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        val column = maxWidth / all.size; val bead = minOf(46.dp, column - 4.dp)
        Canvas(Modifier.fillMaxWidth().height(bead)) { val half = column.toPx() / 2; drawLine(air.line, Offset(half, size.height / 2), Offset(size.width - half, size.height / 2), 2.5.dp.toPx()) }
        Row(Modifier.fillMaxWidth()) {
            all.forEach { (row, now) ->
                val mark = row?.s("trailing"); val sub = row?.s("sub") ?: ""; val gone = sub.startsWith("غاب"); val excused = sub == "بعذر"; val action = row?.o("action")
                val said = if (now) (if (came) "اليوم، حضر" else "اليوم") else listOfNotNull(row?.s("title"), mark, sub.takeIf { it.isNotBlank() }).joinToString("، ")
                Column(Modifier.width(column).clearAndSetSemantics { contentDescription = said; if (action != null) { role = Role.Button; onTap { run.perform(action); true } } }.then(if (action != null) Modifier.pressable { run.perform(action) } else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(bead).drawBehind { if (now) drawCircle(air.soft2, size.minDimension / 2 + 4.dp.toPx()) }.clip(CircleShape).background(if (now || gone) air.page else air.greenSoft).then(if (now) Modifier.border(2.dp, p.accent, CircleShape) else if (gone) Modifier.drawBehind { drawCircle(Brand.blue300, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))) } else Modifier), Alignment.Center) {
                        when {
                            now -> if (came) Icon(Icons.Filled.Check, null, tint = p.accent, modifier = Modifier.size(20.dp)) else Unit
                            mark != null -> Words(mark, color = p.head, style = plex(16 / LocalDensity.current.fontScale.coerceAtLeast(1.2f) * 1.2f, 20, FontWeight.Bold), softWrap = false)
                            gone -> Unit
                            excused -> Icon(iconOf("leave"), null, tint = p.accent, modifier = Modifier.size(20.dp))
                            else -> Icon(Icons.Filled.Check, null, tint = p.head, modifier = Modifier.size(20.dp))
                        }
                    }
                    Words(if (now) "اليوم" else (row?.s("title") ?: "").substringBefore(' '), Modifier.padding(top = 6.dp), color = if (now) p.head else p.muted, style = plex(12.5f, 18, if (now) FontWeight.Bold else FontWeight.Medium), softWrap = false, overflow = TextOverflow.Visible)
                }
            }
        }
    }
}

/* ——— The teacher and the supervisor ——— */
private class StaffRead(blocks: List<JsonObject>) {
    private val pack = Pack(blocks)
    val hero = pack.one("hero"); val filter = pack.one("filter"); val stats = pack.one("stats"); val steps = pack.one("steps"); val empty = pack.one("empty")
    /** That the sitting is closed, or that there is none today; any other word of the server's is drawn at the foot. */
    val note = pack.one("note") { it.s("tone") == "green" || it.s("title")?.startsWith("اللقاء القادم") == true }
    private val sitting = pack.part("الحضور")
    val head = sitting?.head; val roll: JsonObject? = sitting?.body ?: pack.one("rows") { b -> b.a("rows").isEmpty() || seatsOf(b.a("rows")) != null }
    val waiting = pack.part("بانتظارك"); val buttons = pack.all("buttons").flatMap { it.a("items") }; val rest = pack.rest()
    val away = onLeave(blocks)
    val closing = buttons.firstOrNull { b -> b.o("action")?.s("name") == "closeSitting" } ?: buttons.firstOrNull { it.s("style") == "green" }
    /** «اللقاء القادم الأحد»: there is no sitting today. */
    val next: String? = note?.s("title")?.takeIf { note?.s("tone") != "green" && it.startsWith("اللقاء القادم") }?.removePrefix("اللقاء القادم")?.trim()
    val closed = note != null && note.s("tone") == "green"
}
@Composable private fun StaffHome(room: Room, route: Route, blocks: List<JsonObject>, refreshing: Boolean, onRefresh: () -> Unit) {
    val nav = LocalNav.current; val run = LocalRunner.current; val shell = LocalShell.current; val ruler = rememberRuler(); val density = LocalDensity.current; val scope = rememberCoroutineScope(); val context = LocalContext.current
    val read = remember(blocks) { StaffRead(blocks) }; val steps = read.steps
    // A touch shows at once, in the list and in the circle; the server's answer replaces it, and a refusal takes it back.
    val touched = remember(blocks) { mutableStateMapOf<String, String>() }; val desk = LocalDesk.current
    LaunchedEffect(touched, desk?.refused) { touched.clear() }
    LaunchedEffect(touched, touched.toMap()) { if (touched.isNotEmpty()) { delay(4000); touched.clear() } }
    val rows = remember(read, touched.toMap()) { touchedRoll(read.roll?.a("rows") ?: emptyList(), touched) }
    val seats = remember(rows, read) { seatsOf(rows, read.away) ?: emptyList() }
    val open = rows.any(::attends); val girls = girlsIn(seats); val hers = girls == true
    val came = seats.count { it.came }; val heard = seats.count { it.place == Place.HEARD }
    val before = open && steps != null && seats.none { it.place != Place.WAITING && it.place != Place.AWAY }
    val everyone = read.head?.o("action"); val primary = steps?.o("primary"); val next = primary?.o("action")?.o("target")?.s("studentId")
    val tabs = shell?.a("tabs")?.mapNotNull { it.s("id") } ?: emptyList(); val none = read.roll == null && read.empty != null
    val prepare = if ("plan" in tabs) Act("جهّز المقرّر", "plan") { nav.select("plan") } else null
    val close = read.closing?.let { b -> Act(b.s("label") ?: "اختم اللقاء", b.s("icon") ?: "check") { run.perform(b.o("action")) } }
    val begin = primary?.let { b -> Act(b.s("label") ?: "ابدأ التسميع", b.s("icon"), "سمّع", steps?.s("say")) { run.perform(b.o("action")) } }
    // What the middle of the rug says, and the one button that goes with it.
    val name: String; val line: String; val act: Act?; var under: Quiet? = null
    when {
        none -> { name = ""; line = ""; act = null }
        rows.isEmpty() -> { name = "لا طلاب بعد"; line = ""; act = prepare }
        read.closed -> { name = "خُتم اللقاء"; line = read.note?.s("text") ?: ""; act = prepare; under = read.note?.o("action")?.let { a -> Quiet(a.s("label") ?: "") { run.perform(a.o("action")) } } }
        read.next != null -> { name = "اللقاء القادم"; line = read.next; act = prepare }
        before && everyone != null -> { name = "اللقاء اليوم"; line = "لم يُسجَّل الحضور بعد"; act = Act("حضر الكلّ", "check", "حضر الكلّ") { run.perform(everyone.o("action")) }; under = primary?.let { b -> Quiet("${b.s("label") ?: "ابدأ التسميع"} مع ${steps?.s("title") ?: ""}") { run.perform(b.o("action")) } } }
        steps != null -> { name = steps.s("title") ?: ""; line = steps.s("say") ?: ""; act = begin }
        came in 1..heard -> { name = "سُمّع للجميع"; line = "${heard.ar()} من ${came.ar()}"; act = close ?: prepare }
        else -> { name = "لا أحد في الدور"; line = if (heard == 0) (if (open) "لم يُسمَّع لأحدٍ بعد" else "") else "سُمّع ${heard.ar()} من ${seats.size.ar()}"; act = close ?: prepare }
    }
    val front = if (steps != null && !before && !read.closed && read.next == null) next else null
    // The halaqat: the one shown large, the others beside it. With one alone the line is the teacher's own name.
    val teacher = calledBy(read.hero?.s("name"), shell?.s("name")) ?: shell?.s("name") ?: ""; val options = read.filter?.a("options") ?: emptyList()
    val hello = read.hero?.s("title") ?: "السلام عليكم،"
    val names = remember(read, teacher, nav) { if (options.isEmpty()) listOf(NameTab("", teacher, "", true) { }) else options.map { o -> NameTab(o.s("value") ?: "", o.s("label") ?: "", (o.i("badge") ?: 0).let { if (it > 0) it.ar() else "" }, o.s("value") == read.filter?.s("value")) { nav.replaceParam(read.filter?.s("key") ?: "halaqa", o.s("value") ?: "") } } }
    val greet = greeting(room, if (options.isEmpty()) hello.trim().removeSuffix("،") else "$hello $teacher")
    val wide = if (room.low) 240.dp else minOf(336.dp, room.box - 24.dp); val u = wide / 652f; val high = HomeScene.highAt(wide)
    val emptyWords = if (none) ruler.high(read.empty?.s("title") ?: "", plex(26, 38, FontWeight.Bold), room.box - 48.dp) + ruler.high(read.empty?.s("text") ?: "", plex(16, 26, FontWeight.Medium), room.box - 48.dp) + 8.dp else 0.dp
    val crest = maxOf(room.top + if (room.low) 300.dp else 399.dp, room.top + 7.dp + ruler.namesHigh(greet, names, room) + 6.dp + emptyWords + high + 34.dp + room.lift); val top = crest - 34.dp - room.lift - high
    // The middle of the rug: his name as large as the names beside it leave room for, his portion under it; between the stand and his own head there is room for these two lines only, so they grow but a little.
    val fit = minOf(room.letters, 1.1f) / room.letters; val from = u * 232f
    val nameStyle = remember(name, seats, front, wide, fit, ruler) { val free = ruler.middle(seats, front, wide, room.letters, from, from + 30.dp); listOf(26 to 30, 22 to 26, 18 to 22, 15 to 19).map { (size, high) -> plex(size * fit, high * fit, FontWeight.Bold) }.let { all -> all.firstOrNull { ruler.wide(name, it) <= free } ?: all.last() } }
    val lineStyle = remember(line, seats, front, wide, fit, ruler) { val free = minOf(150.dp * (wide / 336.dp) * minOf(room.letters, 1.1f), ruler.middle(seats, front, wide, room.letters, from + 30.dp, from + 47.dp)); listOf(13.5f, 12.5f).map { plex(it * fit, 17 * fit, FontWeight.Medium) }.firstOrNull { ruler.wide(line, it) <= free } }
    // A portion that has no room there is said under the button.
    val small = lineStyle ?: plex(12.5f * fit, 17 * fit, FontWeight.Medium); val long = lineStyle == null
    val quiet = under ?: if (long) Quiet(line, line.substringAfter(": ", "").ifBlank { null }) else null
    val scroll = rememberScrollState()
    val title = names.firstOrNull { it.on }?.name ?: teacher
    SkyPage(route.id, room, crest, act, quiet, title, scroll = scroll, refreshing = refreshing, onRefresh = onRefresh, sky = { entrance ->
        Light(room.box / 2, top + 40.dp + high / 2, wide * 0.62f, 0.55f, entrance, flat = high / (wide * 1.24f))
        Box(Modifier.align(Alignment.TopCenter).padding(top = top).risen({ entrance.scene.value }, 16.dp)) {
            HalaqaScene(seats, front, if (none) null else girls, wide, cushion = front == null, open = open, onAll = { scope.launch { scroll.animateScrollTo(with(density) { (crest - room.top - 57.dp).roundToPx() }) } }) { seat -> seat.action?.let(run.perform) }
            if (!none) Column(Modifier.align(Alignment.TopCenter).padding(top = from).widthIn(max = u * 400f).semantics(mergeDescendants = true) { isTraversalGroup = true; traversalIndex = 0.5f; liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                val ink = if (hers) Brand.navy else Color.White
                Words(name, color = ink, style = nameStyle, textAlign = TextAlign.Center); if (!long && line.isNotBlank()) Words(line, Modifier.padding(top = 2.dp), color = if (hers) Brand.navy else SkySecond, style = small, textAlign = TextAlign.Center)
            }
        }
        Names(room, greet, names, entrance); AccountPill(room)
        if (none) Column(Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp + ruler.namesHigh(greet, names, room) + 6.dp, start = 24.dp).width(room.box - 48.dp).risen({ entrance.words.value }).semantics(mergeDescendants = true) { }) { Words(read.empty?.s("title") ?: "", color = Color.White, style = plex(26, 38, FontWeight.Bold)); Words(read.empty?.s("text") ?: "", color = SkySecond, style = plex(16, 26, FontWeight.Medium)) }
    }) {
        val halaqa = read.filter?.s("value") ?: title; val target = primary?.o("action")?.o("target")
        val drawn = remember(rows, halaqa) { Lots.drawn(context, halaqa).lastOrNull() }; val turn = seats.firstOrNull { it.id == drawn && it.came && it.place != Place.HEARD }?.name ?: steps?.s("title")
        Parts(room, {
            if (rows.isNotEmpty()) Roll(rows, seats, read, open && unmarked(rows, read.away).isNotEmpty(), act?.label == "حضر الكلّ", quiet != null, hers) { row, choice -> if (choice.o("action")?.o("confirm") == null) touched[row.s("id") ?: ""] = choice.s("label") ?: ""; run.perform(choice.o("action")) }
        }, {
            if (open) StaffTiles(room, { nav.push(drawRoute(rows, read.away, halaqa, target)) }) { nav.push(Route("timer", native = JsonObject().apply { if (turn != null) addProperty("who", turn) }, kind = "timer")) }
            read.waiting?.let { part -> HeadOf(part.head); HomeRows(part.rows, 3) }
            // What closes the sitting stands at the page's end, unless it is the button already.
            val main = act?.label; var first = true
            read.buttons.filter { it.s("label") != main || it !== read.closing }.forEach { b ->
                if (b.s("style") == "ghost") QuietTouch(b.s("label") ?: "", Modifier.padding(top = if (first) 24.dp else 6.dp)) { run.perform(b.o("action")) } else SoftButton(b.s("label") ?: "", Modifier.padding(top = if (first) 34.dp else 14.dp), b.s("icon"), green = b.s("style") == "green") { run.perform(b.o("action")) }
                first = false
            }
        })
        Others(read.rest)
    }
}
/** The roll: who came and who was heard, in one line over it, and the three choices beside each name. */
@Composable private fun ColumnScope.Roll(rows: List<JsonObject>, seats: List<Seat>, read: StaffRead, waits: Boolean, asked: Boolean, quiet: Boolean, girls: Boolean, onChoose: (JsonObject, JsonObject) -> Unit) {
    val run = LocalRunner.current; val p = LocalPalette.current; var query by remember { mutableStateOf("") }; var all by remember { mutableStateOf(false) }
    // Everyone has their mark, or the button of the sky says it already: then it is not offered here.
    val action = read.head?.o("action")?.takeIf { !asked && waits }; val open = rows.any(::attends)
    Head(read.head?.s("title") ?: if (girls) "طالبات الحلقة" else "طلاب الحلقة", if (open) rollSaid(seats) else if (read.closed) read.note?.s("text") else null, top = if (quiet) 14.dp else 26.dp, action = action?.s("label")) { run.perform(action?.o("action")) }
    val hint = read.roll?.s("searchable") ?: if (rows.size > 8) "ابحث عن طالب" else null
    if (hint != null) { Spacer(Modifier.height(12.dp)); SearchField(query, hint) { query = it } }
    val found = if (query.isBlank()) rows else rows.filter { (it.s("title") + " " + it.s("sub")).contains(query.trim()) }
    val shown = if (all || query.isNotBlank() || found.size <= 14) found else found.take(12)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        shown.forEachIndexed { i, row -> val seat = seats.firstOrNull { it.id == row.s("id") }
            key(row.s("id") ?: i) { HomeRow(row, i == shown.lastIndex, if (seat?.place == Place.AWAY) (if (seat.girl) "مستأذنة اليوم" else "مستأذن اليوم") else row.s("sub"), onChoose = { choice -> onChoose(row, choice) }) } }
        if (shown.size < found.size) SoftButton(restSaid(found.size - shown.size), Modifier.padding(top = 14.dp)) { all = true }
        if (found.isEmpty()) Words("لا نتائج", Modifier.fillMaxWidth().padding(20.dp), color = p.muted, style = plex(15, 26), textAlign = TextAlign.Center)
    }
}
@Composable private fun StaffTiles(room: Room, draw: () -> Unit, timer: () -> Unit) {
    val air = airs(LocalPalette.current); val line = turnLine()
    TwoTiles(room, 14.dp, { modifier -> Tile("القرعة", "من يُسمّع الآن؟", air.tileA, 142.dp, room.large, modifier, draw) { drawArt() } }, { modifier -> Tile("المؤقّت", line, air.tileB, 142.dp, room.large, modifier, timer) { timerArt(air.page) } })
}
private val AROUND = listOf(9f to 38f, 27f to 19f, 99f to 19f, 117f to 38f, 31f to 57f, 95f to 57f)
/** Places round a dotted ring, the teacher's at its head, and the one it fell on. */
private fun DrawScope.drawArt() = translate(16f, -2f) {
    drawOval(Brand.blue300, Offset(9f, 14f), Size(108f, 48f), style = Stroke(2f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 7f))))
    AROUND.forEach { (x, y) -> drawCircle(Brand.blue300, 8f, Offset(x, y)) }
    drawCircle(Brand.blue, 8f, Offset(63f, 13f)); drawCircle(Brand.green, 13f, Offset(63f, 55f)); tick(63f, 55f, 12f, Brand.navy, 2.6f)
}
/** A ring three quarters gone. */
private fun DrawScope.timerArt(track: Color) = translate(70f, -3f) {
    drawCircle(track, 29f, Offset(36f, 36f), style = Stroke(8f)); drawArc(Brand.green, -90f, 270f, false, Offset(7f, 7f), Size(58f, 58f), style = Stroke(8f, cap = StrokeCap.Round))
}

/* ——— The administration ——— */
private class AdminRead(blocks: List<JsonObject>) {
    private val pack = Pack(blocks)
    val hero = pack.one("hero"); private val today = pack.one("stats") { s -> s.a("items").any { it.s("label") == "حضر اليوم" } }; private val whole = pack.one("stats") { s -> s.a("items").any { it.s("label") == "الطلاب" } }
    private fun of(block: JsonObject?, label: String) = block?.a("items")?.firstOrNull { it.s("label") == label }
    val came = of(today, "حضر اليوم"); val heard = of(today, "سُمّع اليوم"); val students = of(whole, "الطلاب"); val requests = of(whole, "طلبات"); val halaqat = of(whole, "الحلقات")
    /** A figure the server adds later to either of the two is not lost: it is told with the rest. */
    val more = listOf(today to setOf("حضر اليوم", "سُمّع اليوم"), whole to setOf("الطلاب", "طلبات", "الحلقات")).flatMap { (block, known) -> block?.a("items")?.filter { it.s("label") !in known } ?: emptyList() }
    val needs = pack.part("يحتاجون متابعة"); val circles = pack.part("الحلقات"); val rest = pack.rest()
}
@Composable private fun AdminHome(room: Room, place: String, blocks: List<JsonObject>, refreshing: Boolean, onRefresh: () -> Unit) {
    val nav = LocalNav.current; val shell = LocalShell.current; val ruler = rememberRuler()
    val read = remember(blocks) { AdminRead(blocks) }; val tabs = shell?.a("tabs") ?: emptyList()
    val said = ruler.greeted(room, greeting(room, read.hero?.s("title") ?: "إدارة"), read.hero?.s("name") ?: "ناشئ وناشئة", read.hero?.s("pill"))
    val waiting = tabs.firstOrNull { it.s("id") == "applications" }?.i("badge") ?: numberIn(read.requests?.s("value")) ?: 0
    val act = if (waiting > 0 && tabs.any { it.s("id") == "applications" }) Act(waitingSaid(waiting), "inbox", "الطلبات") { nav.select("applications") } else if (tabs.any { it.s("id") == "halaqas" }) Act("انظر في الحلقات", "halaqa", "الحلقات") { nav.select("halaqas") } else null
    val sitting = read.came != null; val on = numberIn(read.came?.s("value")) ?: 0; val of = numberIn(read.came?.s("of")) ?: numberIn(read.students?.s("value")) ?: 0
    val off = if (sitting) 0.dp else ruler.line(15, 24); val start = room.top + 7.dp + said.high + off
    // The two figures stand beside the ring, or under it where there is no room for them.
    val radius = if (room.low) 74.dp else 92.dp; val under = room.width < 370.dp || room.letters >= 1.3f
    val middle = maxOf(room.top + 203.dp - (92.dp - radius), start + 12.dp + radius + 9.dp); val sides = ruler.line(27, 38) + ruler.line(13.5f, 20)
    val crest = maxOf(room.top + if (room.low) 300.dp else 367.dp, middle + radius + 72.dp, if (under) middle + radius + 22.dp + sides + 44.dp + room.lift else 0.dp)
    val figures = listOf(if (sitting) read.heard?.let { figureSaid(it.s("value")) to "سُمّع لهم" } else read.requests?.let { figureSaid(it.s("value")) to nounOf(numberIn(it.s("value")) ?: 0, "طلب", "طلبان", "طلبات", "طلباً") }, read.halaqat?.let { figureSaid(it.s("value")) to nounOf(numberIn(it.s("value")) ?: 3, "حلقة", "حلقتان", "حلقات", "حلقةً") })
    SkyPage(place, room, crest, act, null, "نظرة عامة", refreshing = refreshing, onRefresh = onRefresh, sky = { entrance ->
        Light(room.box / 2, middle, 170.dp, 0.2f, entrance)
        Box(Modifier.align(Alignment.TopCenter).padding(top = middle - radius - 9.dp)) { DayRing(on, of, sitting, radius, entrance) }
        if (under) Row(Modifier.align(Alignment.TopCenter).padding(top = middle + radius + 22.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) { figures.filterNotNull().forEach { Side(it.first, it.second, Modifier.widthIn(min = 92.dp)) } }
        else { val y = middle - 34.dp; figures[0]?.let { Side(it.first, it.second, Modifier.align(Alignment.TopStart).padding(top = y, start = 8.dp).width(92.dp)) }; figures[1]?.let { Side(it.first, it.second, Modifier.align(Alignment.TopEnd).padding(top = y, end = 8.dp).width(92.dp)) } }
        Greeting(room, said, entrance); AccountPill(room)
        if (!sitting) Words("لا لقاء اليوم", Modifier.align(Alignment.TopStart).padding(top = room.top + 7.dp + said.high, start = 24.dp), color = SkySecond, style = plex(15, 24, FontWeight.Medium))
    }) {
        Parts(room, { read.needs?.let { part -> HeadOf(part.head); HomeRows(part.rows, 3, reasons = true) } }, { read.circles?.let { part -> HeadOf(part.head); Mats(part.rows) } })
        Others((if (read.more.isEmpty()) emptyList<JsonObject>() else listOf(JsonObject().apply { addProperty("type", "stats"); add("items", JsonArray().apply { read.more.forEach { add(it) } }) })) + read.rest)
    }
}
private fun figureSaid(value: String?): String = if (numberIn(value) == 0) "صفر" else value ?: ""
@Composable private fun Side(figure: String, label: String, modifier: Modifier) { Column(modifier.semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) { Words(figure, color = Color.White, style = plex(27, 38, FontWeight.Bold), textAlign = TextAlign.Center); Words(label, color = SkySecond, style = plex(13.5f, 20, FontWeight.Medium), textAlign = TextAlign.Center) } }
/** Everyone as a bead on one ring, lit as they come, from its head towards the left; past forty the ring fills instead. */
@Composable private fun DayRing(on: Int, of: Int, sitting: Boolean, radius: Dp, entrance: Entrance) {
    val still = rememberStill(); val lit = remember { Animatable(if (still || entrance.scene.value >= 1f) on.toFloat() else 0f) }
    LaunchedEffect(on) { if (still) lit.snapTo(on.toFloat()) else lit.animateTo(on.toFloat(), tween(min(900, 40 * on.coerceAtLeast(1)), easing = LinearEasing)) }
    val letters = LocalDensity.current.fontScale; val cap = minOf(letters, 1.25f) / letters; val tight = minOf(letters, 1.1f) / letters
    val count = if (!sitting) of else if (on == 0) 0 else lit.value.roundToInt().coerceAtLeast(1)
    val line = if (of == 0) "لا طلاب بعد" else if (sitting) (if (of > 0) "من ${of.ar()} حضروا اليوم" else "حضروا اليوم") else nounOf(of, "طالبٌ", "طالبان", "طلاب", "طالباً") + " في البرنامج"
    Box(Modifier.size(radius * 2 + 18.dp).clearAndSetSemantics { contentDescription = if (of == 0) line else if (sitting) "حضر ${if (on == 0) "صفر" else on.ar()} من ${of.ar()} اليوم" else "${of.ar()} $line"; liveRegion = LiveRegionMode.Polite }, Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r = radius.toPx(); val c = Offset(size.width / 2, size.height / 2)
            if (of in 1..40) {
                drawCircle(Color.White.copy(alpha = 0.12f), r, c, style = Stroke(2.dp.toPx()))
                val bead = if (of <= 24) 8.5.dp.toPx() else (0.36f * (2 * PI.toFloat() * r / of)); val now = if (sitting) lit.value else 0f
                repeat(of) { i ->
                    val a = -PI / 2 - i * 2 * PI / of; val at = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()); val share = (now - i).coerceIn(0f, 1f)
                    if (share < 1f) drawCircle(Color.White.copy(alpha = 0.24f), bead * 0.82f, at)
                    if (share > 0f) drawCircle(Brand.green, bead * share, at)
                }
            } else {
                val w = 12.dp.toPx(); val box = Size(2 * r, 2 * r); val at = Offset(c.x - r, c.y - r)
                drawArc(Color.White.copy(alpha = 0.16f), 0f, 360f, false, at, box, style = Stroke(w))
                if (sitting && of > 0 && lit.value > 0f) drawArc(Brand.green, -90f, -360f * (lit.value / of).coerceIn(0f, 1f), false, at, box, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        Column(Modifier.width(radius * 1.6f), horizontalAlignment = Alignment.CenterHorizontally) {
            if (count == 0) Words("صفر", color = Color.White, style = plex(48 * cap, 64 * cap, FontWeight.Bold), softWrap = false) else Words(count.ar(), color = Color.White, style = plex(72 * cap, 84 * cap, FontWeight.Bold), softWrap = false)
            Words(line, color = SkySecond, style = plex(15 * tight, 22 * tight, FontWeight.Medium), textAlign = TextAlign.Center)
        }
    }
}
/** The halaqat as small rugs, two on a line, with their places round them: those that are taken, and those still free. */
@Composable private fun Mats(rows: List<JsonObject>) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        val most = if (maxWidth < 270.dp || LocalDensity.current.fontScale >= 1.6f) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) { rows.chunked(most).forEach { pair -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) { pair.forEach { Mat(it, Modifier.weight(1f)) }; repeat(most - pair.size) { Spacer(Modifier.weight(1f)) } } } }
    }
}
@Composable private fun Mat(row: JsonObject, modifier: Modifier) {
    val p = LocalPalette.current; val page = airs(p).page; val run = LocalRunner.current; val action = row.o("action"); val places = placesIn(row.s("trailing"))
    val said = listOfNotNull(row.s("title"), row.s("sub"), places?.let { (n, of) -> "${studentsCounted(n)} من ${of.ar()} ${nounOf(of, "مقعد", "مقعدين", "مقاعد", "مقعداً")}" } ?: row.s("trailing")).joinToString("، ")
    val cap = minOf(LocalDensity.current.fontScale, 1.3f) / LocalDensity.current.fontScale
    Column(modifier.semantics { contentDescription = said }.then(if (action != null) Modifier.pressable { run.perform(action) } else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(140.dp, 68.dp), Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val k = size.width / 140f
                drawOval(Brand.blueStrong, Offset(12 * k, 11.5f * k), Size(116 * k, 50 * k)); drawOval(Brand.blue, Offset(12 * k, 8 * k), Size(116 * k, 50 * k))
                // Past fourteen the places would run into each other: the number alone says it.
                if (places != null && places.second in 1..14) repeat(places.second) { i ->
                    val a = (-90 + (i + 0.5) * 360 / places.second) * PI / 180; val at = Offset((70 + 58 * cos(a).toFloat()) * k, (33 + 25 * sin(a).toFloat()) * k)
                    if (i >= places.second - places.first) { drawCircle(page, 7.5f * k, at); drawCircle(Brand.green, 5.5f * k, at) } else { drawCircle(Brand.blue300, 5.8f * k, at); drawCircle(page, 4.2f * k, at) }
                }
            }
            Words(places?.let { "${it.first.ar()} من ${it.second.ar()}" } ?: row.s("trailing") ?: "", Modifier.clearAndSetSemantics { }, color = Color.White, style = plex(14 * cap, 22 * cap, FontWeight.SemiBold), softWrap = false)
        }
        Words(row.s("title") ?: "", Modifier.padding(top = 6.dp), color = p.head, style = plex(15.5f, 24, FontWeight.Bold), textAlign = TextAlign.Center)
        row.s("sub")?.takeIf { it.isNotBlank() }?.let { Words(it, color = p.muted, style = plex(13, 20), textAlign = TextAlign.Center) }
    }
}
private fun studentsCounted(n: Int): String = if (n == 0) "لا طلاب" else counted(n, "طالبٌ واحد", "طالبان", "طلاب", "طالباً")
