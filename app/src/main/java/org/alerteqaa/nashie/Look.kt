package org.alerteqaa.nashie

import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick as onTap
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * What a page is made of: the server's blocks, drawn on the page itself. No cards: a heading, rows with a hair between them,
 * figures over their words, and a soft box only for what must be seen. A block no one drew comes out right by itself, and one
 * the phone does not know is not drawn. What moves says something, and is still when the phone's animations are off.
 */

@Composable fun rememberStill(): Boolean {
    val context = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

private val DIGITS = "٠١٢٣٤٥٦٧٨٩"
/** «٩٤» or «94» as a number; null for anything that is not one. */
fun numberIn(text: String?): Int? = text?.trim()?.map { c -> val at = DIGITS.indexOf(c); if (at >= 0) '0' + at else c }?.joinToString("")?.toIntOrNull()
/** A mark, a price or a count, but not a telephone. */
private fun figureIn(text: String?) = numberIn(text)?.takeIf { text!!.trim().length <= 4 }
/** «٠» alone reads as a dot. */
private fun Int.said() = if (this == 0) "صفر" else ar()
private val SWITCH = setOf("مفعّل", "موقوف")
/** A command that carries the whole of what it changes a part of: all the settings, or all of a list. */
internal fun whole(action: JsonObject?): Boolean = action?.s("name")?.startsWith("set") == true && action.getAsJsonArray("args")?.firstOrNull()?.let { it.isJsonObject || it.isJsonArray } == true
/** Screens whose lists are of students. */
private val PEOPLE = setOf("halaqa", "admin-halaqa", "activity", "students", "section")

/** What he may spend, so that a reward says how much is still missing; and which screen this page is of. */
val LocalWallet = compositionLocalOf<Int?> { null }
internal val LocalPlace = compositionLocalOf { "" }
/** The day it is, when it is not to be asked of the phone. */
internal val LocalDay = compositionLocalOf<LocalDate?> { null }

@Composable fun IconTile(icon: String?, tone: String?, size: Dp = 46.dp) {
    val p = LocalPalette.current; val air = airs(p); val green = tone == "green"
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.35f)).background(if (green) air.greenSoft else air.soft2), Alignment.Center) { Icon(iconOf(icon), null, tint = if (green) p.head else if (tone == "muted") p.muted else p.accent, modifier = Modifier.size(size * 0.48f)) }
}
@Composable fun CountBadge(count: Int) { Words(count.ar(), Modifier.clip(CircleShape).background(Brand.green).padding(horizontal = 8.dp), color = Brand.navy, style = plex(13, 21, FontWeight.Bold), softWrap = false) }

/* ——— The page ——— */
/** The blocks that are left for a page, one under another, and the quiet words at its end. */
@Composable internal fun PageBlocks(place: String, low: Low) {
    val blocks = low.page; val rows = blocks.count { it.s("type") == "rows" }; val purse = low.wallet
    CompositionLocalProvider(LocalPlace provides place) {
        blocks.forEachIndexed { i, b ->
            val before = blocks.getOrNull(i - 1)?.s("type"); val type = b.s("type")
            key(i, type) {
                // Only the first list of the market is what may be bought; the others tell what is on its way.
                val buys = purse != null && type == "rows" && blocks.indexOfFirst { it.s("type") == "rows" } == i && (i == 0 || before != "section")
                CompositionLocalProvider(LocalWallet provides if (buys) purse else null) {
                    val top = if (i == 0) 0.dp else if (before == "section") 4.dp else if (type == "rows" && before == "rows") 0.dp else if (type == "buttons") 18.dp else if (type == "rows") 14.dp else 28.dp
                    if (type == "section") Block(b, top) else Column(Modifier.fillMaxWidth().padding(top = top)) { if (type == "empty" && b.b("alone")) Alone(b, place) else if (type == "empty") QuietEmpty(b) else Block(b, last = rows == 1 || blocks.getOrNull(i + 1)?.s("type") != "rows") }
                }
            }
        }
        Ends(low.ends, Modifier.padding(top = 26.dp))
    }
}

/** One block as a page draws it. [top]: the air over a heading; [last]: nothing of the same list follows it. */
@Composable internal fun Block(b: JsonObject, top: Dp = 28.dp, last: Boolean = true) {
    when (b.s("type")) {
        "section" -> { val run = LocalRunner.current; val way = b.o("action"); Head(b.s("title") ?: "", b.s("sub"), top, way?.s("label")) { run.perform(way?.o("action")) } }
        "rows" -> Rows(b, last); "stats" -> Nums(b.a("items")); "meter" -> Meter(b); "note" -> Note(b); "filter" -> PageSwitch(b); "buttons" -> Buttons(b); "phone" -> PhoneRows(); "text" -> TextLines(b)
        "trend" -> Trend(b); "stages" -> StageRows(b.a("items")); "empty" -> QuietEmpty(b); "chest" -> Rows(rowsOf(b.deepCopy().apply { addProperty("sub", b.s("text")); addProperty("icon", "chest"); addProperty("tone", "green") }), last)
        "mates" -> Rows(rowsOf(*b.a("items").map { m -> JsonObject().apply { addProperty("title", m.s("name")); m.s("star")?.let { addProperty("sub", it) }; add("avatar", JsonObject().apply { addProperty("letter", m.s("name")?.take(1)); addProperty("girl", m.b("girl")) }) } }.toTypedArray()), last)
        "kids" -> Rows(rowsOf(*b.a("items").map { k -> JsonObject().apply { addProperty("title", k.s("name")); addProperty("sub", k.s("status")); k.o("action")?.let { add("action", it) }; add("avatar", JsonObject().apply { addProperty("letter", k.s("name")?.take(1)); addProperty("girl", k.b("girl")) }) } }.toTypedArray()), last)
        "verdict" -> Verdict(b); "steps" -> Steps(b); "hero" -> Hero(b); "garden" -> Unit
        else -> android.util.Log.w("nashie", "a block not known here: ${b.s("type")}")
    }
}
private fun rowsOf(vararg rows: JsonObject): JsonObject = JsonObject().apply { addProperty("type", "rows"); add("rows", com.google.gson.JsonArray().apply { rows.forEach { add(it) } }) }

/* ——— Blocks that stand on a page only where no sky has taken them ——— */
@Composable private fun Hero(b: JsonObject) {
    val p = LocalPalette.current; val words = listOfNotNull(b.s("title"), b.s("name")).joinToString(" ")
    if (words.isNotBlank()) Words(words, Modifier.fillMaxWidth(), color = p.head, style = plex(20, 30, FontWeight.Bold)); (b.s("text") ?: b.s("eyebrow"))?.let { Words(it, Modifier.fillMaxWidth(), color = p.muted, style = plex(15, 24)) }
}
@Composable private fun Steps(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current
    Column(Modifier.fillMaxWidth()) {
        b.s("eyebrow")?.let { Words(it, color = p.muted, style = plex(14, 22)) }; Words(b.s("title") ?: "", color = p.head, style = plex(20, 30, FontWeight.Bold)); b.s("say")?.let { Words(it, color = p.muted, style = plex(15, 24)) }
        b.o("primary")?.let { m -> SoftButton(m.s("label") ?: "", Modifier.padding(top = 12.dp), m.s("icon"), green = true) { run.perform(m.o("action")) } }
        listOfNotNull(b.o("secondary"), b.o("link")).forEach { m -> QuietTouch(m.s("label") ?: "") { run.perform(m.o("action")) } }
    }
}
@Composable private fun Verdict(b: JsonObject) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { b.s("eyebrow")?.let { Words(it, color = p.muted, style = plex(14, 22)) }; Words(b.s("title") ?: "", color = p.head, style = plex(20, 30, FontWeight.Bold)) }; b.s("big")?.let { Words(it, Modifier.padding(start = 12.dp), color = p.head, style = plex(30, 40, FontWeight.Bold), softWrap = false) } }
        if (b.s("big") == null) b.i("stars")?.let { stars -> Row(Modifier.padding(top = 8.dp).clearAndSetSemantics { contentDescription = "${stars.ar()} من ٥" }, horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(5) { Box(Modifier.size(12.dp).clip(CircleShape).background(if (it < stars) Brand.green else airs(p).soft2)) } } }
        val lines = b.a("lines"); lines.forEachIndexed { i, l -> FactLine(l.s("label") ?: "", l.s("text") ?: "", i == lines.lastIndex) }
    }
}
/** A filter far down a page: its choices as words, the chosen one in ink. */
@Composable private fun PageSwitch(b: JsonObject) {
    val p = LocalPalette.current; val nav = LocalNav.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        b.a("options").forEach { o -> val on = o.s("value") == b.s("value")
            Box(Modifier.semantics { selected = on; role = Role.Tab }.pressable { nav.replaceParam(b.s("key") ?: "", o.s("value") ?: "") }.heightIn(min = 44.dp), Alignment.Center) { Row(verticalAlignment = Alignment.CenterVertically) { Words(o.s("label") ?: "", color = if (on) p.head else p.muted, style = if (on) plex(20, 30, FontWeight.Bold) else plex(16, 26, FontWeight.SemiBold), softWrap = false); (o.i("badge") ?: 0).takeIf { it > 0 }?.let { Spacer(Modifier.width(6.dp)); CountBadge(it) } } } }
    }
}

/* ——— Rows ——— */
private val DATED = Regex("\\d{4}-\\d{2}-\\d{2}")
private val SCORED = Regex("^([٠-٩]{1,3}) · (.+)$")
/** «٢٧ كانون الأول»: its day and its month; null for anything else. */
internal fun dayIn(text: String?): Pair<Int, Int>? { val words = text?.trim() ?: return null; val at = words.indexOf(' '); if (at < 1) return null; val day = numberIn(words.substring(0, at)) ?: return null; val month = MONTHS.indexOf(words.substring(at + 1)) + 1; return if (month < 1 || day !in 1..31) null else day to month }
/** «كانون ١»: a month narrow enough to stand under its day. */
internal fun monthShort(month: Int): String = MONTHS[month - 1].let { if (it.endsWith(" الأول")) it.removeSuffix(" الأول") + " ١" else if (it.endsWith(" الثاني")) it.removeSuffix(" الثاني") + " ٢" else it }
/** Under which words a day of the notebook stands. The week begins on Sunday, as the programme's does. */
internal fun weekOf(day: LocalDate, today: LocalDate): String { fun start(d: LocalDate): LocalDate { return d.minusDays((d.dayOfWeek.value % 7).toLong()) }; val a = start(day); val b = start(today); return if (!a.isBefore(b)) "هذا الأسبوع" else if (a == b.minusDays(7)) "الأسبوع الماضي" else "قبله" }
/** Reasons and portions, a line for each, two at most; and how many more there are. */
internal fun partsOf(sub: String): List<String> { val all = sub.split("، ").filter { it.isNotBlank() }; return if (all.size <= 2) all else all.take(2) + "و${(all.size - 2).ar()} غيرها" }
/** A row that only tells: a word against its label. */
internal fun tells(row: JsonObject): Boolean = row.o("action") == null && row.a("segments").isEmpty() && row.o("avatar") == null && (row.i("badge") ?: 0) == 0 && !row.s("trailing").isNullOrBlank() && row.s("sub").isNullOrBlank() && row.s("icon") !in setOf("medal", "mic") && row.s("id")?.matches(DATED) != true && placesIn(row.s("trailing")) == null

@Composable private fun Rows(b: JsonObject, last: Boolean) {
    val p = LocalPalette.current; val run = LocalRunner.current; val wallet = LocalWallet.current; val place = LocalPlace.current
    var query by remember { mutableStateOf("") }; var all by remember { mutableStateOf(false) }
    val rows = b.a("rows").let { list -> if (place == "application") list.sortedBy { if (tells(it)) 0 else if (it.s("icon") == "heart") 1 else 2 } else list }
    // A touch shows at once; the server's answer replaces it, and a refusal takes it back.
    val touched = remember { mutableStateMapOf<String, String>() }; val desk = LocalDesk.current
    LaunchedEffect(b, touched.toMap()) { if (touched.isNotEmpty()) { kotlinx.coroutines.delay(4000); touched.clear() } }
    LaunchedEffect(desk?.refused) { touched.clear() }
    var answered by remember { mutableStateOf(b) }
    LaunchedEffect(b) { if (answered !== b) { answered = b; touched.clear() } }
    // A setting is sent with all the others beside it as this page knows them: a second one touched before the answer to the first would undo it.
    val choose: (JsonObject, JsonObject) -> Unit = { row, choice -> if (touched.isNotEmpty() && whole(choice.o("action"))) Unit else { if (choice.o("action")?.o("confirm") == null) touched[row.s("id") ?: ""] = choice.s("label") ?: ""; run.perform(choice.o("action")) } }
    when (b.s("shape")) { "tracks" -> { Tracks(rows, touched, choose); return }; "tools" -> { Tools(rows); return }; "meets" -> { MeetBeads(rows); return } }
    if (rows.isNotEmpty() && rows.all { it.s("icon") == "medal" && it.o("action") == null }) { MedalRows(rows); return }
    // Whatever the server lets be searched is searched, however few they are: a name is found by its number too.
    val hint = b.s("searchable")?.takeIf { rows.isNotEmpty() }
    val found = if (query.isBlank()) rows else rows.filter { (it.s("title") + " " + it.s("sub")).contains(query.trim()) }
    // The long lists open in parts, so that the page under them is within reach; but no one is asked to approve what is not on the page.
    val shown = if (all || query.isNotBlank() || found.size <= 24 || approvable(found).isNotEmpty()) found else found.take(20)
    Column(Modifier.fillMaxWidth()) {
        if (hint != null) SearchField(query, hint, Modifier.padding(bottom = 6.dp)) { query = it }
        val dated = place == "notebook" && shown.isNotEmpty() && shown.all { it.s("id")?.matches(DATED) == true }
        val today = LocalDay.current ?: remember { Outside.dayOf(System.currentTimeMillis()) }; var week = ""
        shown.forEachIndexed { i, row ->
            val id = row.s("id") ?: "$i"; val day = if (dated) runCatching { LocalDate.parse(id) }.getOrNull() else null; val under = day?.let { weekOf(it, today) }; val next = shown.getOrNull(i + 1)
            if (under != null && under != week) { Head(under, top = if (i == 0) 0.dp else 28.dp); Spacer(Modifier.height(4.dp)); week = under }
            val ends = i == shown.lastIndex && last || under != null && next != null && runCatching { weekOf(LocalDate.parse(next.s("id")), today) }.getOrNull() != under
            key(id) {
                val price = if (wallet != null) figureIn(row.s("trailing")) else null
                if (price != null) StoreRow(row, price, wallet!!, ends) else if (row.s("tone") == "warn" && row.s("icon") == "heart") SoftBox("heart", row.s("title"), row.s("sub"), Modifier.padding(vertical = 12.dp))
                else if (tells(row)) FactLine(row.s("title") ?: "", row.s("trailing") ?: "", ends || next != null && !tells(next)) else PageRow(row, ends, place, today, touched[row.s("id") ?: ""]) { choose(row, it) }
            }
        }
        if (shown.size < found.size) SoftButton(restSaid(found.size - shown.size), Modifier.padding(top = 14.dp)) { all = true }
        if (found.isEmpty()) Words(if (rows.isNotEmpty()) "لا نتائج" else if (place in PEOPLE) "لا طلاب بعد" else "لا شيء هنا بعد", Modifier.fillMaxWidth().padding(20.dp), color = p.muted, style = plex(15, 26), textAlign = TextAlign.Center)
    }
}

/** What is looked for, first on the page. */
@Composable internal fun SearchField(text: String, hint: String, modifier: Modifier = Modifier, onDone: () -> Unit = {}, set: (String) -> Unit) {
    val p = LocalPalette.current; val focus = LocalFocusManager.current; val style = plex(15.5f, 24)
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp)).background(airs(p).soft).heightIn(min = 50.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(iconOf("search"), null, tint = p.accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
        BasicTextField(text, { if (it.length <= 120) set(it) }, Modifier.weight(1f).semantics { contentDescription = hint }, textStyle = style.copy(color = p.head, textAlign = TextAlign.Start), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onDone() }), cursorBrush = SolidColor(p.accent)) { field ->
            Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) { if (text.isEmpty()) Words(hint, Modifier.clearAndSetSemantics { }, color = p.muted, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis); field() }
        }
        if (text.isNotEmpty()) Box(Modifier.semantics { role = Role.Button }.pressable { set("") }.size(44.dp), Alignment.Center) { Icon(iconOf("close"), "مسح ما كُتب", tint = p.muted, modifier = Modifier.size(20.dp)) }
    }
}

/** A word against its label. */
@Composable internal fun FactLine(label: String, value: String, last: Boolean) {
    val p = LocalPalette.current; val line = airs(p).line
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.drawBehind { if (!last) drawRect(line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.heightIn(min = 44.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(label, Modifier.weight(1f), color = p.muted, style = plex(15, 24)); Words(value, Modifier.padding(start = 14.dp).widthIn(max = 220.dp), color = p.head, style = plex(15.5f, 24, FontWeight.Bold), textAlign = TextAlign.End)
    }
}
/** What must be seen: an icon, its title and its words on the palest blue; and what it offers, at its foot. */
@Composable internal fun SoftBox(icon: String?, title: String?, text: String?, modifier: Modifier = Modifier, way: String? = null, green: Boolean = false, onWay: () -> Unit = {}) {
    val p = LocalPalette.current; val air = airs(p)
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (green) air.greenSoft else air.soft).then(if (way == null) Modifier.semantics(mergeDescendants = true) { } else Modifier).padding(horizontal = 16.dp, vertical = 13.dp)) {
        if (icon != null) { Icon(iconOf(icon), null, tint = if (green) p.head else p.accent, modifier = Modifier.padding(top = 1.dp).size(21.dp)); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            if (!title.isNullOrBlank()) Words(title, color = p.head, style = plex(15.5f, 23, FontWeight.Bold)); if (!text.isNullOrBlank()) Words(text, color = if (green) p.head else p.muted, style = plex(14, 22))
            if (way != null) { val touch = once(onWay); Box(Modifier.padding(top = 8.dp).semantics { role = Role.Button }.clip(CircleShape).background(if (green) air.page else air.soft2).pressable(onClick = touch).heightIn(min = 44.dp).padding(horizontal = 18.dp), Alignment.Center) { Words(way, color = p.accent, style = plex(14, 22, FontWeight.Bold)) } }
        }
    }
}
@Composable private fun Note(b: JsonObject) { val run = LocalRunner.current; val way = b.o("action"); SoftBox(b.s("icon"), b.s("title"), b.s("text"), way = way?.s("label"), green = b.s("tone") == "green") { run.perform(way?.o("action")) } }

/** What leads a row, its words, and what stands at its end; a hair under it parts it from the next. */
@Composable internal fun PageRow(row: JsonObject, last: Boolean, place: String = "", today: LocalDate? = null, touched: String? = null, onChoose: (JsonObject) -> Unit = {}) {
    val p = LocalPalette.current; val air = airs(p); val run = LocalRunner.current; val screen = LocalConfiguration.current
    val action = row.o("action"); val url = action?.s("url") ?: ""; val calls = url.startsWith("tel:"); val icon = row.s("icon"); val tone = row.s("tone"); val faint = tone == "muted"; val face = row.o("avatar"); val trailing = row.s("trailing")?.takeIf { it.isNotBlank() }
    val choices = fairRating(row.a("segments")).map { c -> if (touched == null) c else c.deepCopy().apply { addProperty("selected", touched == c.s("label") && !c.b("selected")) } }; val lone = choices.singleOrNull(); val turns = lone != null && lone.s("label") in SWITCH
    val date = row.s("id")?.takeIf { it.matches(DATED) }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }; val places = placesIn(trailing); val due = if (icon in setOf("activity", "lesson", "play") && date == null) dayIn(trailing) else null
    val scored = if (icon == "notebook" && face == null) SCORED.find(row.s("sub") ?: "") else null; val logged = icon == "edit" && action == null && choices.isEmpty()
    // Three short words fit beside a name; anything longer goes under it.
    val beside = choices.size in 2..3 && face != null && choices.sumOf { (it.s("label") ?: "").length } <= 16 && screen.fontScale <= 1.15f && screen.screenWidthDp >= 360
    val title = (row.s("title") ?: "").let { if (date != null) it.substringBefore(' ') else it }
    val sub = when { scored != null -> scored.groupValues[2]; logged -> listOfNotNull(row.s("sub")?.takeIf { it.isNotBlank() }, trailing).joinToString(" · "); date != null && date == today && row.s("sub").isNullOrBlank() -> "لا شيء بعد"; face != null -> standingSaid(row.s("sub")); else -> row.s("sub") }?.takeIf { it.isNotBlank() }
    // What is approved is written whole; elsewhere two of its parts are enough, and the rest is a touch away.
    val approves = choices.any { it.o("action")?.s("name") == "approvePlans" }
    val subs = if (sub == null) emptyList() else if (approves) sub.split("، ").filter { it.isNotBlank() } else if (tone == "warn" || place == "plan" || place == "file") partsOf(sub) else listOf(sub)
    val bare = logged || place == "words" || icon == "settings" && choices.isNotEmpty() || icon == null
    val open = once { run.perform(action) }
    Column(Modifier.fillMaxWidth().then(if (action != null) Modifier.pressable(onClick = open) else Modifier).drawBehind { if (!last) drawRect(air.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.heightIn(min = 68.dp).padding(vertical = 10.dp), verticalArrangement = Arrangement.Center) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val lead: (@Composable () -> Unit)? = when {
                face != null -> { { Letter(letterOf(row.s("title") ?: "").ifEmpty { face.s("letter") ?: "" }, face.b("girl")) } }
                // A day of another month says which: «الأربعاء ٢٣» alone could be of any of them.
                date != null -> { { Column(Modifier.widthIn(min = 46.dp), horizontalAlignment = Alignment.CenterHorizontally) { Words(date.dayOfMonth.ar(), color = p.head, style = plex(21, 26, FontWeight.Bold), softWrap = false); if (today != null && (date.month != today.month || date.year != today.year)) Words(monthShort(date.monthValue), color = p.muted, style = plex(13, 18), softWrap = false) } } }
                places != null -> { { SmallMat(places.first, places.second) } }
                due != null -> { { Column(Modifier.widthIn(min = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) { Words(due.first.ar(), color = if (faint) p.muted else p.head, style = plex(23, 27, FontWeight.Bold), softWrap = false); Words(monthShort(due.second), color = p.muted, style = plex(13, 18), softWrap = false) } } }
                scored != null -> { { Box(Modifier.size(46.dp).clip(CircleShape).background(air.greenSoft), Alignment.Center) { Words(scored.groupValues[1], color = p.head, style = plex(17, 24, FontWeight.Bold), softWrap = false) } } }
                bare -> null
                else -> { { IconTile(if (calls) "phone" else icon, tone) } }
            }
            if (lead != null) { lead(); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                // A word of the mushaf is written in the mushaf's own letters.
                if (place == "words") Text(title, color = p.head, fontFamily = Hafs, fontSize = 23.sp, lineHeight = 40.sp) else Words(title, color = if (faint) p.muted else p.head, style = plex(16, 25, FontWeight.Bold))
                subs.forEach { Words(it, color = p.muted, style = plex(14, 22), maxLines = 3, overflow = TextOverflow.Ellipsis) }
            }
            (row.i("badge") ?: 0).takeIf { it > 0 }?.let { Spacer(Modifier.width(8.dp)); CountBadge(it) }
            if (trailing != null && places == null && due == null && !logged) { Spacer(Modifier.width(8.dp)); val mark = figureIn(trailing)
                if (mark != null && date != null) Box(Modifier.size(42.dp).clip(CircleShape).background(air.greenSoft), Alignment.Center) { Words(trailing, color = p.head, style = plex(16, 24, FontWeight.Bold), softWrap = false) }
                else Words(trailing, Modifier.widthIn(max = 130.dp), color = if (mark != null) p.head else p.muted, style = if (mark != null) plex(19, 26, FontWeight.Bold) else plex(14, 22, FontWeight.Medium), textAlign = TextAlign.End) }
            if (beside) { Spacer(Modifier.width(8.dp)); Track(choices, true, Modifier, onChoose) }
            if (turns) { Spacer(Modifier.width(10.dp)); Knob(lone!!.b("selected"), title) { onChoose(lone) } }
            else if (lone != null) { Spacer(Modifier.width(8.dp)); val quiet = refuses(lone); val done = lone.b("selected"); Pill(lone.s("label") ?: "", quiet, done) { onChoose(lone) } }
            if (action != null && choices.isEmpty() && !calls && action.s("type") != "command" && action.s("type") != "api") Onward()
        }
        if (choices.size > 1 && !beside) Track(choices, false, Modifier.padding(start = if ((face != null || !bare) && screen.fontScale <= 1.3f) 60.dp else 0.dp, top = 8.dp).fillMaxWidth(), onChoose)
    }
}
/** One command on a row: a soft pill, quiet when it takes something away, ticked once it is done. */
@Composable private fun Pill(label: String, quiet: Boolean, done: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current; val air = airs(p); val touch = once(onClick)
    Row(Modifier.semantics { role = Role.Button }.pressable(onClick = touch).padding(vertical = 2.dp).clip(CircleShape).background(if (done) Brand.green else if (quiet) air.soft else air.soft2).heightIn(min = 40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (done) { Icon(iconOf("check"), null, tint = Brand.navy, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)) }; Words(label, color = if (done) Brand.navy else if (quiet) p.muted else p.accent, style = plex(14, 22, FontWeight.Bold), softWrap = false)
    }
}
/** What is on or off: the logo's green with a white knob. */
@Composable internal fun Knob(on: Boolean, about: String, onTurn: (() -> Unit)?) {
    val air = airs(LocalPalette.current)
    Switch(on, onTurn?.let { turn -> { _: Boolean -> turn() } }, Modifier.semantics { contentDescription = about }, colors = SwitchDefaults.colors(checkedTrackColor = Brand.green, checkedThumbColor = Color.White, checkedBorderColor = Brand.green, uncheckedTrackColor = air.soft2, uncheckedThumbColor = Color.White, uncheckedBorderColor = Brand.blue300))
}
/** A halaqa as a small rug with its places round it. */
@Composable private fun SmallMat(taken: Int, of: Int) {
    val page = airs(LocalPalette.current).page; val cap = minOf(LocalDensity.current.fontScale, 1.15f) / LocalDensity.current.fontScale
    Box(Modifier.size(96.dp, 50.dp), Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val k = size.width / 96f; drawOval(Brand.blueStrong, Offset(8 * k, 9.5f * k), Size(80 * k, 35 * k)); drawOval(Brand.blue, Offset(8 * k, 6.5f * k), Size(80 * k, 35 * k))
            if (of in 1..14) repeat(of) { i -> val a = (-90 + (i + 0.5) * 360 / of) * PI / 180; val at = Offset((48 + 40 * cos(a).toFloat()) * k, (24 + 17.5f * sin(a).toFloat()) * k); if (i >= of - taken) { drawCircle(page, 6.4f * k, at); drawCircle(Brand.green, 4.8f * k, at) } else { drawCircle(Brand.blue300, 4.7f * k, at); drawCircle(page, 3.3f * k, at) } }
        }
        Words("${if (taken == 0) "صفر" else taken.ar()} من ${of.ar()}", color = Color.White, style = plex(12.5f * cap, 18 * cap, FontWeight.SemiBold), softWrap = false)
    }
}

/** A reward: what it costs and the pill that asks for it, or how much is still missing. */
@Composable private fun StoreRow(row: JsonObject, price: Int, wallet: Int, last: Boolean) {
    val p = LocalPalette.current; val air = airs(p); val run = LocalRunner.current; val action = row.o("action"); val owned = row.s("tone") == "muted"; val touch = once { run.perform(action) }; val girl = LocalShell.current?.b("girl") == true
    Row(Modifier.fillMaxWidth().drawBehind { if (!last) drawRect(air.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.heightIn(min = 82.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(row.s("icon"), if (owned) "muted" else if (action != null) "green" else "blue"); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Words(row.s("title") ?: "", color = if (owned) p.muted else p.head, style = plex(16, 25, FontWeight.Bold)); row.s("sub")?.takeIf { it.isNotBlank() }?.let { Words(it, color = p.muted, style = plex(14, 22)) } }
        Spacer(Modifier.width(10.dp))
        if (action != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.semantics { role = Role.Button; contentDescription = "${if (girl) "اطلبي" else "اطلب"}: ${row.s("title")}" }.pressable(onClick = touch).padding(vertical = 2.dp).clip(CircleShape).background(air.soft2).heightIn(min = 40.dp).padding(horizontal = 16.dp), Alignment.Center) { Words(if (girl) "اطلبيها" else "اطلبها", color = p.accent, style = plex(14, 22, FontWeight.Bold), softWrap = false) }
            Words(counted(price, "ثمرةٌ واحدة", "ثمرتان", "ثمرات", "ثمرة"), color = p.muted, style = plex(13, 18, FontWeight.Medium), softWrap = false)
        } else if (!owned) Column(Modifier.width(78.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
            Words(price.ar(), color = p.head, style = plex(16, 22, FontWeight.Bold), softWrap = false)
            Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(5.dp).clip(CircleShape).background(air.soft2)) { Box(Modifier.fillMaxWidth((wallet / price.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Brand.green)) }
            Words("ينقص${if (girl) "كِ" else "ك"} ${(price - wallet).coerceAtLeast(0).ar()}", color = p.muted, style = plex(12.5f, 16), softWrap = false)
        } else Icon(iconOf("check"), null, tint = p.muted, modifier = Modifier.size(20.dp))
    }
}

/* ——— A student's file, for whoever teaches him ——— */
/** What is said of him today: a line for each, its choices beside it where they fit. */
@Composable private fun Tracks(rows: List<JsonObject>, touched: Map<String, String>, onChoose: (JsonObject, JsonObject) -> Unit) {
    val p = LocalPalette.current; val ruler = rememberRuler()
    Column(Modifier.fillMaxWidth()) { rows.forEach { row ->
        val word = touched[row.s("id") ?: ""]; val choices = fairRating(row.a("segments")).map { c -> if (word == null) c else c.deepCopy().apply { addProperty("selected", word == c.s("label") && !c.b("selected")) } }; val style = plex(15.5f, 24, FontWeight.SemiBold)
        key(row.s("id")) { BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            val fits = ruler.wide(row.s("title") ?: "", style) + 14.dp + choices.fold(6.dp) { sum, c -> sum + ruler.wide(c.s("label") ?: "", plex(13, 20, FontWeight.SemiBold)) + 18.dp } <= maxWidth
            if (fits) Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) { Words(row.s("title") ?: "", Modifier.weight(1f), color = p.head, style = style); Spacer(Modifier.width(10.dp)); Track(choices, true, Modifier) { onChoose(row, it) } }
            else Column { Words(row.s("title") ?: "", color = p.head, style = style); Track(choices, false, Modifier.padding(top = 6.dp).fillMaxWidth()) { onChoose(row, it) } }
        } }
    } }
}
private val TOOLS = mapOf("note" to "message", "line" to "send", "pace" to "settings", "call" to "phone")
/** The lines under the tools' names that say no more than what the tool is for; any other tells something, and is written. */
private val USES = setOf("ما ليس في مقرّر اليوم", "ضعه بنفسك بدل المقترح", "تصل الأهل مع التقرير", "التواصل مع الأسرة", "يضعه المساعد", "في اللقاء الواحد")
/** What may be done for him: round tools, four in a row; what one of them holds already, and what is coming, stand under them as lines. */
@Composable private fun Tools(rows: List<JsonObject>) {
    val p = LocalPalette.current; val air = airs(p); val run = LocalRunner.current; val letters = LocalDensity.current.fontScale
    val round = rows.filter { it.o("action") != null && it.s("id") != "plan" }; val most = if (letters >= 1.5f) 2 else if (letters >= 1.2f || LocalConfiguration.current.screenWidthDp < 340) 3 else 4
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        round.chunked(most).forEach { line -> Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            line.forEach { tool -> val touch = once { run.perform(tool.o("action")) }; val badge = tool.i("badge") ?: 0; val sub = tool.s("sub") ?: ""
                Column(Modifier.weight(1f).clearAndSetSemantics { role = Role.Button; contentDescription = listOfNotNull(tool.s("title"), sub.takeIf { it.isNotBlank() }, if (badge > 0) badge.ar() else null).joinToString("، "); onTap { touch(); true } }.pressable(onClick = touch), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box { Box(Modifier.size(54.dp).clip(CircleShape).background(air.soft2), Alignment.Center) { Icon(iconOf(TOOLS[tool.s("id")] ?: tool.s("icon")), null, tint = p.accent, modifier = Modifier.size(23.dp)) }; if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp)) { CountBadge(badge) } }
                    Words(tool.s("title") ?: "", Modifier.padding(top = 7.dp), color = p.head, style = plex(13, 18, FontWeight.SemiBold), textAlign = TextAlign.Center)
                } }
            repeat(most - line.size) { Spacer(Modifier.weight(1f)) }
        } }
        rows.firstOrNull { it.s("id") == "plan" }?.let { plan -> val way = plan.o("action"); PageRow(if (way == null) plan else plan.deepCopy().apply { remove("action"); add("segments", com.google.gson.JsonArray().apply { add(JsonObject().apply { addProperty("label", "اعتمد"); add("action", way) }) }); if (sittingsIn(way) > 1) addProperty("sub", plan.s("sub").orEmpty() + "، " + MORE_DAYS) }, true, "plan") { run.perform(it.o("action")) } }
        // The word written for today, and the name behind the telephone.
        val told = rows.filter { it.s("id") != "plan" && (it.o("action") == null || !it.s("sub").isNullOrBlank() && it.s("sub") !in USES) }
        told.forEachIndexed { i, row -> FactLine(if (row.s("id") == "call") "وليّ الأمر" else row.s("title") ?: "", row.s("sub") ?: row.s("trailing") ?: "", i == told.lastIndex) }
    }
}
/** His last meetings on their thread, the newest last: the mark of each. All of them slide, and a touch says the rest. */
@Composable private fun MeetBeads(rows: List<JsonObject>) {
    val p = LocalPalette.current; val air = airs(p); val toast = LocalToast.current; val letters = LocalDensity.current.fontScale; val cap = minOf(letters, 1.2f) / letters
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState(Int.MAX_VALUE))) {
        rows.reversed().forEachIndexed { i, row -> val mark = row.s("trailing"); val said = listOfNotNull(row.s("title"), mark, row.s("sub")?.takeIf { it.isNotBlank() }).joinToString("، "); val say = { toast(said) }
            Column(Modifier.width(58.dp).clearAndSetSemantics { contentDescription = said; role = Role.Button; onTap { say(); true } }.pressable(onClick = say).drawBehind { val y = 23.dp.toPx(); drawLine(air.line, Offset(if (i == rows.lastIndex) size.width / 2 else 0f, y), Offset(if (i == 0) size.width / 2 else size.width, y), 2.5.dp.toPx()) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(air.greenSoft), Alignment.Center) { if (mark != null) Words(mark, color = p.head, style = plex(16 * cap, 22 * cap, FontWeight.Bold), softWrap = false) else Icon(iconOf("check"), null, tint = p.head, modifier = Modifier.size(20.dp)) }
                Words((row.s("title") ?: "").substringBefore(' '), Modifier.padding(top = 6.dp), color = p.muted, style = plex(12.5f * cap, 18 * cap, FontWeight.Medium), softWrap = false, overflow = TextOverflow.Visible)
            } }
    }
}

/* ——— Figures ——— */
/** Large figures over their words, evenly set; what has not come is not said. */
@Composable internal fun Nums(items: List<JsonObject>) {
    val p = LocalPalette.current; val told = items.filter { !it.s("value").isNullOrBlank() && it.s("value") != "—" }; if (told.isEmpty()) return
    val ruler = rememberRuler(); val most = if (LocalDensity.current.fontScale >= 1.5f) 2 else 4
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) { told.chunked(if (told.size > most && told.size % 3 == 0) 3 else most).forEach { line ->
        BoxWithConstraints(Modifier.fillMaxWidth()) { val each = maxWidth / line.size - 8.dp
            Row(Modifier.fillMaxWidth()) { line.forEach { item ->
                val n = numberIn(item.s("value")); val of = numberIn(item.s("of")); val value = (if (n != null) n.said() else item.s("value") ?: "") + if (of != null) " من ${of.ar()}" else ""
                val style = listOf(30 to 40, 24 to 40, 19 to 40, 16 to 40).map { (size, high) -> plex(size, high, FontWeight.Bold) }.let { all -> all.firstOrNull { ruler.wide(value, it) <= each } ?: all.last() }
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) { Words(value, color = p.head, style = style, textAlign = TextAlign.Center); Words(labelSaid(item.s("label") ?: "", n), color = p.muted, style = plex(14, 20), textAlign = TextAlign.Center) }
            } } }
    } }
}
@Composable private fun Meter(b: JsonObject) {
    val p = LocalPalette.current; val share = ((b.d("value") ?: 0.0) / (b.d("max") ?: 1.0).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f); val text = b.s("text") ?: "${(share * 100).roundToInt().ar()}٪"; val long = text.length > 16
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
        Row(verticalAlignment = Alignment.CenterVertically) { Words(b.s("label") ?: "", Modifier.weight(1f), color = p.head, style = plex(16, 25, FontWeight.Bold)); if (!long) Words(text, color = p.muted, style = plex(14, 22, FontWeight.Medium)) }
        Spacer(Modifier.height(8.dp)); ThinBar(share); if (long) Words(text, Modifier.padding(top = 6.dp), color = p.muted, style = plex(14, 22))
    }
}
/** Where a mark stands between the foot of the chart and its head: the lowest above nothing is a little over the foot, a hundred is at the head, and a zero is at the foot itself. */
internal fun markAt(mark: Float, low: Float): Float = if (mark <= 0f) 0f else 0.18f + 0.82f * ((mark - low) / (100f - low).coerceAtLeast(1f)).coerceIn(0f, 1f)
/** The marks as one line, the last of them full. A zero is a mark, and the line goes down to it; it breaks only where none was sent. */
@Composable private fun Trend(b: JsonObject) {
    val p = LocalPalette.current; val air = airs(p); val still = rememberStill(); val points = remember(b) { b.getAsJsonArray("points")?.map { if (it.isJsonNull || !it.isJsonPrimitive) null else it.asFloat } ?: emptyList() }; val marks = points.filterNotNull()
    val drawn = remember { Animatable(if (still) 1f else 0f) }; LaunchedEffect(Unit) { drawn.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxWidth()) {
        Head(b.s("label") ?: "", marks.lastOrNull()?.let { "آخرها ${it.roundToInt().said()}" }, 0.dp)
        if (marks.size < 2) return@Column
        val low = ((marks.filter { it > 0f }.minOrNull() ?: 0f) - 5).coerceIn(0f, 95f); val least = marks.min().roundToInt(); val most = marks.max().roundToInt()
        Canvas(Modifier.padding(top = 10.dp).fillMaxWidth().height(104.dp).clearAndSetSemantics { contentDescription = if (least == most) "كلّها ${most.said()}" else "من ${least.said()} إلى ${most.said()}" }) {
            val side = 8.dp.toPx(); val base = size.height - 10.dp.toPx(); val head = 9.dp.toPx(); fun at(i: Int): Offset { return Offset(size.width - side - i * (size.width - 2 * side) / (points.size - 1), base - (base - head) * markAt(points[i] ?: 0f, low)) }
            drawLine(air.line, Offset(0f, base), Offset(size.width, base), 1.5.dp.toPx())
            val line = Path(); var pen = false; points.forEachIndexed { i, mark -> if (mark == null) pen = false else { val to = at(i); if (pen) line.lineTo(to.x, to.y) else line.moveTo(to.x, to.y); pen = true } }
            clipRect(left = size.width * (1 - drawn.value) - side) {
                drawPath(line, Brand.green, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val final = points.indexOfLast { it != null }
                points.forEachIndexed { i, mark -> if (mark != null) { val to = at(i); if (i == final) drawCircle(Brand.green, 7.dp.toPx(), to) else { drawCircle(air.page, 4.dp.toPx(), to); drawCircle(if (mark <= 0f) Brand.blue300 else Brand.green, 4.dp.toPx(), to, style = Stroke(2.dp.toPx())) } } }
            }
        }
        // What the point at the foot is, in words: a chart whose foot is far under its other marks would be misread.
        if (least == 0) Words("على الخطّ الأدنى: صفر", Modifier.fillMaxWidth(), color = p.muted, style = plex(13, 20))
    }
}

/* ——— Words, buttons, and nothing yet ——— */
@Composable private fun Buttons(b: JsonObject) {
    val run = LocalRunner.current; val p = LocalPalette.current; val air = airs(p); val ruler = rememberRuler(); val (away, items) = b.a("items").partition(::refuses); val style = plex(16, 24, FontWeight.Bold)
    if (items.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) {
        val each = (maxWidth - 10.dp * (items.size - 1)) / items.size; val fit = items.size in 2..3 && items.all { ruler.wide(it.s("label") ?: "", style) + 38.dp + (if (it.s("icon") != null) 28.dp else 0.dp) <= each }
        val ground: (JsonObject) -> Color = { if (it.s("style") == "ghost") air.soft else if (it.s("style") == "green") air.greenSoft else air.soft2 }
        if (fit) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { items.forEach { SoftPill(it.s("label") ?: "", it.s("icon"), ground(it), Modifier.weight(1f)) { run.perform(it.o("action")) } } }
        else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { items.forEach { SoftPill(it.s("label") ?: "", it.s("icon"), ground(it), Modifier.fillMaxWidth()) { run.perform(it.o("action")) } } }
    }
    Ends(away.map { Deed(it.s("label") ?: "", null, it.o("action"), true) })
}
/** The two halves of a couplet, each on its own line. */
fun halves(line: String) = line.split('۞').joinToString("\n") { it.trim() }
/** A matn line by line, in the face kept for it, on the page itself. */
@Composable private fun TextLines(b: JsonObject) {
    val p = LocalPalette.current; val air = airs(p); val lines = b.strings("lines")
    Column(Modifier.fillMaxWidth()) { lines.forEachIndexed { i, line -> Text(halves(line), Modifier.fillMaxWidth().padding(vertical = 8.dp), color = p.head, fontFamily = Hafs, fontSize = 22.sp, lineHeight = 40.sp, textAlign = TextAlign.Center); if (i < lines.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(air.line)) } }
}
/** Something still to come, on a page that has more to say: a line of its own, with no drawing. */
@Composable internal fun QuietEmpty(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        b.s("title")?.takeIf { it.isNotBlank() }?.let { Words(it, color = p.head, style = plex(16, 25, FontWeight.Bold)) }; b.s("text")?.takeIf { it.isNotBlank() }?.let { Words(it, color = p.muted, style = plex(15, 24)) }
        b.o("action")?.let { a -> SoftButton(a.s("label") ?: "", Modifier.padding(top = 12.dp)) { run.perform(a.o("action")) } }
    }
}
/** Nothing yet, and nothing else on the page: the sky has said what there is not. A student sees himself on his rug; the others, the mushaf on its stand. */
@Composable private fun Alone(b: JsonObject, place: String) {
    val p = LocalPalette.current; val run = LocalRunner.current; val shell = LocalShell.current; val student = roleOf(shell) == "student"
    Column(Modifier.fillMaxWidth().padding(top = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (student) Box(Modifier.size(240.dp, 190.dp)) { Rug(224.dp, at(8.dp, 140.dp)); Cut(Arts.named("student-boy", shell?.b("girl") == true), at(66.dp, 14.dp).size(108.dp, 108.dp * (234f / 169.2f))) } else Cut("mushaf-stand", Modifier.size(150.dp, 121.dp))
        b.s("text")?.takeIf { it.isNotBlank() }?.let { Words(it, Modifier.padding(top = 14.dp).widthIn(max = 420.dp), color = p.muted, style = plex(17, 28, FontWeight.Medium), textAlign = TextAlign.Center) }
        b.o("action")?.let { a -> SoftButton(a.s("label") ?: "", Modifier.padding(top = 18.dp)) { run.perform(a.o("action")) } }
    }
}

/** Beads of the logo's colours for something finished: a chest opened, a wird prepared, a sitting closed. Once, then gone. */
@Composable fun BeadBurst(count: Int, modifier: Modifier = Modifier) {
    if (count == 0 || rememberStill()) return
    val run = remember(count) { Animatable(0f) }
    LaunchedEffect(count) { run.animateTo(1f, tween(1900, easing = LinearOutSlowInEasing)) }
    if (run.value >= 1f) return
    Canvas(modifier) {
        val t = run.value
        repeat(34) { i ->
            val a = i * 2.39996f; val reach = (0.35f + (i * 37 % 60) / 100f) * size.minDimension * 0.62f
            val at = Offset(size.width / 2 + cos(a) * reach * t, size.height * 0.42f + sin(a) * reach * t + size.height * 0.34f * t * t)
            val ink = listOf(Brand.green, Brand.blueMid, Brand.green200, Brand.blue)[i % 4].copy(alpha = ((1f - t) * 1.8f).coerceIn(0f, 1f)); val r = (3 + i % 4 * 1.6f).dp.toPx() * (1f - t * 0.4f)
            if (i % 3 == 0) drawCircle(ink, r, at, style = Stroke(r * 0.45f)) else drawCircle(ink, r, at)
        }
    }
}
