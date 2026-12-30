package org.alerteqaa.nashie

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The look of the app, one family with Al-Irtiqa's: one deep card for the thing to do now, white cards for the rest,
 * square tinted tiles for icons, rings and bars that fill. The colours are the logo's blue and green and their tints.
 * What moves says something: a card dips under the finger, a bar fills to what was done, a screen's parts arrive in
 * order once. Everything is still when the phone's animations are off.
 */

val heroBrush = Brush.linearGradient(listOf(Brand.blueDeep, Brand.blue, Brand.blueMid))
private val CardShape = RoundedCornerShape(22.dp)

@Composable fun rememberStill(): Boolean {
    val context = LocalContext.current
    return remember { runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
}

/** The eight-pointed star of the identity. */
fun star(center: Offset, radius: Float, inner: Float = 0.76f, points: Int = 8) = Path().apply {
    repeat(points * 2) { i -> val r = if (i % 2 == 0) radius else radius * inner; val a = i * PI / points - PI / 2; val x = center.x + (r * cos(a)).toFloat(); val y = center.y + (r * sin(a)).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }
    close()
}
private fun DrawScope.lattice(color: Color, step: Float) {
    var row = 0; var y = step * 0.4f
    while (y < size.height + step) { var x = if (row % 2 == 0) 0f else step / 2; while (x < size.width + step) { drawPath(star(Offset(x, y), step * 0.24f), color, style = Stroke(1.2f)); x += step }; y += step * 0.72f; row++ }
}

/** The faint lattice of stars on the deep surfaces. */
fun Modifier.latticed() = drawBehind { lattice(Color.White.copy(alpha = 0.05f), 62.dp.toPx()) }

/** The soft light of the site's opening behind every screen: blue from one side, green from the other. */
fun Modifier.brandPage(p: Palette) = this.background(p.paper).drawBehind {
    val a = if (p.dark) 0.16f else 0.1f
    val blue = Offset(size.width * 0.12f, size.height * 0.16f); val green = Offset(size.width * 0.96f, size.height * 0.92f)
    drawCircle(Brush.radialGradient(listOf(Brand.blue.copy(alpha = a), Color.Transparent), blue, size.minDimension * 0.95f), size.minDimension * 0.95f, blue)
    drawCircle(Brush.radialGradient(listOf(Brand.green.copy(alpha = a * 1.5f), Color.Transparent), green, size.minDimension * 0.85f), size.minDimension * 0.85f, green)
}

@Composable fun WhiteCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(modifier.fillMaxWidth().clip(CardShape).background(p.card).border(1.dp, p.line.copy(alpha = 0.7f), CardShape).padding(padding), content = content)
}
/** The one deep card of a screen: what to do now. */
@Composable fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(heroBrush).drawBehind { lattice(Color.White.copy(alpha = 0.05f), 62.dp.toPx()) }.padding(20.dp), content = content)
}
private val MARGIN = 18.dp
/** A row that slides sideways runs to the screen's own edges, not to the page's margins, where it would look cut. */
private fun Modifier.bleed() = layout { measurable, limits ->
    val more = MARGIN.roundToPx() * 2; val placed = measurable.measure(limits.copy(minWidth = limits.maxWidth + more, maxWidth = limits.maxWidth + more))
    layout(limits.maxWidth, placed.height) { placed.place(-more / 2, 0) }
}
@Composable fun IconTile(icon: String?, tone: String?, size: Dp = 48.dp) {
    val (fg, soft) = toneColor(LocalPalette.current, tone)
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(soft), Alignment.Center) { Icon(iconOf(icon), null, tint = fg, modifier = Modifier.size(size / 2)) }
}
@Composable fun CountBadge(count: Int) { Box(Modifier.clip(CircleShape).background(Brand.greenStrong).padding(horizontal = 8.dp, vertical = 1.dp)) { Text(count.ar(), color = Color.White, style = MaterialTheme.typography.labelMedium) } }

/** A ring that fills to its share, a word or a number within it. */
@Composable fun Ring(share: Float, label: String, size: Dp = 76.dp, onHero: Boolean = false) {
    val p = LocalPalette.current; val still = rememberStill()
    val value = remember { Animatable(if (still) share else 0f) }
    LaunchedEffect(share) { value.animateTo(share.coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing)) }
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 7.dp.toPx(); val box = Size(this.size.width - w, this.size.height - w); val at = Offset(w / 2, w / 2)
            drawArc(if (onHero) Color.White.copy(alpha = 0.18f) else p.tint, -90f, 360f, false, at, box, style = Stroke(w))
            drawArc(if (onHero) Brand.green else p.green, -90f, -360f * value.value, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(label, color = if (onHero) Color.White else p.head, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}
@Composable private fun Bar(share: Float, color: Color, track: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val still = rememberStill(); val value = remember { Animatable(if (still) share else 0f) }
    LaunchedEffect(share) { value.animateTo(share.coerceIn(0f, 1f), tween(800, easing = FastOutSlowInEasing)) }
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) { Box(Modifier.fillMaxWidth(value.value).fillMaxHeight().clip(CircleShape).background(color)) }
}

private val DIGITS = "٠١٢٣٤٥٦٧٨٩"
/** «٩٤» or «94» as a number; null for anything that is not one. */
fun numberIn(text: String?): Int? = text?.trim()?.map { c -> val at = DIGITS.indexOf(c); if (at >= 0) '0' + at else c }?.joinToString("")?.toIntOrNull()

/** A mark, a price or a count, but not a telephone. */
private fun figureIn(text: String?) = numberIn(text)?.takeIf { text!!.trim().length <= 4 }
/** «٠» alone reads as a dot. */
private fun Int.said() = if (this == 0) "صفر" else ar()
private val UNDO = setOf("إلغاء", "ألغِ", "أغلقه", "أخرِجه", "أخرِجها", "احذف", "حذف")
private val SWITCH = setOf("مفعّل", "موقوف")

/** The wallet of the market's screen, so that a reward says how much is still missing. */
val LocalWallet = compositionLocalOf<Int?> { null }

@Composable fun Block(b: JsonObject) {
    when (b.s("type")) {
        "hero" -> Greeting(b); "kids" -> Kids(b); "steps" -> Steps(b); "verdict" -> Verdict(b); "section" -> Section(b); "rows" -> Rows(b); "stats" -> Stats(b); "meter" -> Meter(b)
        "note" -> Note(b); "filter" -> Filter(b); "buttons" -> Buttons(b); "garden" -> FlatGarden(b, Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(28.dp))); "phone" -> PhoneCard(); "circle" -> seatsOf(b.a("rows"))?.let { HalaqaCircle(it, b.s("line")) }; "text" -> TextLines(b); "chest" -> Chest(b); "mates" -> Mates(b); "trend" -> Trend(b); "stages" -> Stages(b); "empty" -> Empty(b)
    }
}

/** The day and where the halaqa is, under the greeting that stands in the bar. */
@Composable private fun Greeting(b: JsonObject) {
    val p = LocalPalette.current
    if (b.s("name") == null) { // The account: whose it is.
        HeroCard { Text(b.s("title") ?: "", color = Color.White, style = MaterialTheme.typography.headlineSmall); b.s("text")?.let { Text(it, color = Brand.green, style = MaterialTheme.typography.titleSmall) } }
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Text(listOfNotNull(b.s("eyebrow"), b.s("pill")).joinToString(" · "), color = p.muted, style = MaterialTheme.typography.bodySmall)
        b.s("text")?.let { Text(it, color = p.ink, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable private fun Kids(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current
    LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = MARGIN), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(b.a("items")) { kid ->
            val on = kid.b("selected")
            val bg by animateColorAsState(if (on) Brand.blue else p.card, label = "kid")
            Row(Modifier.clip(CardShape).background(bg).border(1.dp, if (on) Brand.blue else p.line, CardShape).pressable { run.perform(kid.o("action")) }.padding(start = 10.dp, end = 18.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(kid.s("name")?.take(1) ?: "", kid.b("girl"), 40); Spacer(Modifier.width(10.dp))
                Column { Text(kid.s("name") ?: "", color = if (on) Color.White else p.head, style = MaterialTheme.typography.titleMedium)
                    kid.s("status")?.takeIf { it.isNotEmpty() }?.let { Text(it, color = if (on) Brand.green200 else p.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1) } }
            }
        }
    }
}

/* What is required, written out line by line on the deep card, the steps as bars that fill, and one white button. */
@Composable private fun Steps(b: JsonObject) {
    val run = LocalRunner.current
    HeroCard {
        Text(b.s("eyebrow") ?: "", color = Brand.green, style = MaterialTheme.typography.titleSmall)
        val items = b.a("items")
        if (items.isEmpty()) Text(b.s("title") ?: "", color = Color.White, style = MaterialTheme.typography.displaySmall)
        items.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth().padding(top = if (index == 0) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.s("title") ?: "", Modifier.weight(1f), color = Color.White, style = if (index == 0) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium)
                Text(item.s("kind") ?: "", Modifier.padding(start = 10.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 3.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
        b.s("say")?.let { Text(it, Modifier.padding(top = 6.dp), color = Brand.blue100, style = MaterialTheme.typography.bodyMedium) }
        val steps = b.a("steps")
        if (steps.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            steps.forEach { step ->
                val state = step.s("state")
                Column(Modifier.weight(1f)) {
                    Bar(if (state == "done") 1f else if (state == "now") 0.5f else 0f, Brand.green, Color.White.copy(alpha = 0.2f))
                    Text(step.s("label") ?: "", Modifier.padding(top = 6.dp), color = if (state == "next") Brand.blue200 else Color.White, style = if (state == "now") MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall)
                }
            }
        }
        b.s("ready")?.let { Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Check, null, tint = Brand.green, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text(it, color = Color.White, style = MaterialTheme.typography.titleMedium) } }
        b.o("primary")?.let { main ->
            Row(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).pressable { run.perform(main.o("action")) }.heightIn(min = 54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                main.s("icon")?.let { Icon(iconOf(it), null, tint = Brand.greenStrong, modifier = Modifier.size(21.dp)); Spacer(Modifier.width(10.dp)) }
                Text(main.s("label") ?: "", Modifier.weight(1f), color = Brand.blue, style = MaterialTheme.typography.titleMedium)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Brand.blue)
            }
        }
        val quiet = b.o("secondary"); val link = b.o("link")
        if (quiet != null || link != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (quiet != null) Row(Modifier.clip(CircleShape).pressable { run.perform(quiet.o("action")) }.heightIn(min = 44.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (quiet.b("done")) { Icon(Icons.Filled.Check, null, tint = Brand.green, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
                Text(quiet.s("label") ?: "", color = if (quiet.b("done")) Brand.green else Color.White, style = MaterialTheme.typography.titleSmall)
            } else Spacer(Modifier.width(1.dp))
            link?.let { l -> Box(Modifier.clip(CircleShape).pressable { run.perform(l.o("action")) }.heightIn(min = 44.dp).padding(horizontal = 6.dp), Alignment.Center) { Text(l.s("label") ?: "", color = Color.White, style = MaterialTheme.typography.titleSmall) } }
        }
    }
}

@Composable private fun Verdict(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(b.s("eyebrow") ?: "", color = p.greenInk, style = MaterialTheme.typography.titleSmall)
                Text(b.s("title") ?: "", color = p.head, style = MaterialTheme.typography.titleLarge)
                if (b.s("big") == null) b.i("stars")?.let { stars -> Row(Modifier.padding(top = 4.dp)) { repeat(5) { Icon(Icons.Filled.Star, null, tint = if (it < stars) p.green else p.line, modifier = Modifier.size(22.dp)) } } }
                b.s("fruits")?.let { fruits -> Row(Modifier.padding(top = 6.dp).clip(CircleShape).background(p.greenSoft).pressable { run.perform(b.o("action")) }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(iconOf("fruit"), null, tint = p.greenInk, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text(fruits, color = p.greenInk, style = MaterialTheme.typography.labelLarge) } }
            }
            b.s("big")?.let { big -> numberIn(big)?.let { Ring(it / 100f, big) } ?: Text(big, color = p.green, style = MaterialTheme.typography.headlineSmall) }
        }
        b.a("lines").forEachIndexed { index, line -> Row(Modifier.fillMaxWidth().padding(top = if (index == 0) 14.dp else 8.dp).clip(RoundedCornerShape(14.dp)).background(if (line.s("tone") == "green") p.greenSoft else p.tint).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(line.s("label") ?: "", Modifier.weight(1f), color = p.head, style = MaterialTheme.typography.titleSmall); Text(line.s("text") ?: "", color = if (line.s("tone") == "green") p.greenInk else p.muted, style = MaterialTheme.typography.bodyMedium) } }
    }
}

@Composable private fun Section(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(b.s("title") ?: "", color = p.head, style = MaterialTheme.typography.titleLarge); b.s("sub")?.let { Text(it, color = p.muted, style = MaterialTheme.typography.bodySmall) } }
        b.o("action")?.let { a -> Box(Modifier.clip(CircleShape).background(p.card).border(1.dp, p.line, CircleShape).pressable { run.perform(a.o("action")) }.heightIn(min = 44.dp).padding(horizontal = 16.dp), Alignment.Center) { Text(a.s("label") ?: "", color = p.accent, style = MaterialTheme.typography.labelLarge) } }
    }
}

@Composable private fun Rows(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current; val wallet = LocalWallet.current
    var query by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(false) }
    val hint = b.s("searchable")
    // A touch shows at once; the server's answer replaces it, and a refusal takes it back.
    val touched = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(b, touched.toMap()) { if (touched.isNotEmpty()) { kotlinx.coroutines.delay(4000); touched.clear() } }
    var answered by remember { mutableStateOf(b) }
    LaunchedEffect(b) { if (answered !== b) { answered = b; touched.clear() } }
    val found = b.a("rows").let { rows -> if (query.isBlank()) rows else rows.filter { (it.s("title") + " " + it.s("sub")).contains(query.trim()) } }
    val medals = found.isNotEmpty() && found.all { it.s("icon") == "medal" && it.o("action") == null }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (hint != null) Field(query, { query = it }, hint, trailing = { Icon(Icons.Outlined.Search, null, tint = p.accent) })
        if (medals) { Medals(found); return@Column }
        // The long lists open in parts, so that the page under them is within reach.
        val shown = if (all || query.isNotBlank() || found.size <= 24) found else found.take(20)
        runsOf(shown).forEach { group -> if (group.size > 1) { Facts(group.map { Fact(it.s("title") ?: "", it.s("trailing") ?: "", it.s("icon"), it.s("sub")?.takeIf { s -> s.isNotBlank() }, true) }); return@forEach }
            val row = group[0]
            val price = if (wallet != null) figureIn(row.s("trailing")) else null
            if (price != null) StoreRow(row, price, wallet!!) else {
                val id = row.s("id") ?: ""
                PlainRow(row, touched[id]) { segment -> if (segment.o("action")?.o("confirm") == null) touched[id] = segment.s("label") ?: ""; run.perform(segment.o("action")) }
            }
        }
        if (shown.size < found.size) BrandButton("اعرض الباقي (${(found.size - shown.size).ar()})", Modifier.fillMaxWidth(), style = "soft") { all = true }
        if (found.isEmpty()) Text("لا نتائج", Modifier.fillMaxWidth().padding(20.dp), color = p.muted, textAlign = TextAlign.Center)
    }
}

/** Neighbouring rows that only tell something go together as one card; whatever can be touched keeps its own. */
fun runsOf(rows: List<JsonObject>): List<List<JsonObject>> {
    val out = mutableListOf<MutableList<JsonObject>>()
    fun told(r: JsonObject) = r.o("action") == null && r.a("segments").isEmpty() && r.o("avatar") == null && (r.i("badge") ?: 0) == 0 && figureIn(r.s("trailing")) == null && r.s("tone") !in setOf("muted", "warn") && r.s("icon") != "medal"
    rows.forEach { row -> if (told(row) && out.lastOrNull()?.let { told(it.last()) } == true) out.last() += row else out += mutableListOf(row) }
    return out
}

@Composable private fun PlainRow(row: JsonObject, touched: String?, onSegment: (JsonObject) -> Unit) {
    val p = LocalPalette.current; val run = LocalRunner.current
    val action = row.o("action"); val segments = fairRating(row.a("segments"))
    val screen = LocalConfiguration.current
    // Three short words fit beside a name; anything longer goes under it.
    val beside = segments.size in 2..3 && row.o("avatar") != null && segments.sumOf { (it.s("label") ?: "").length } <= 16 && screen.fontScale <= 1.15f && screen.screenWidthDp >= 360
    val only = segments.singleOrNull()
    val isSwitch = only?.s("label") in SWITCH
    val short = only != null && !isSwitch && (only.s("label") ?: "").length <= 8
    // What takes something away is offered quietly, not in the green of what is good to do.
    val undo = only != null && (only.s("label") in UNDO || only.o("action")?.o("confirm")?.b("destructive") == true)
    fun on(s: JsonObject) = touched?.let { it == s.s("label") && !s.b("selected") } ?: s.b("selected")
    Column(Modifier.fillMaxWidth().clip(CardShape).background(p.card).border(1.dp, p.line.copy(alpha = 0.7f), CardShape).then(if (action != null) Modifier.pressable { run.perform(action) } else Modifier).padding(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val avatar = row.o("avatar")
            if (avatar != null) { Avatar(avatar.s("letter") ?: "", avatar.b("girl"), 44); Spacer(Modifier.width(12.dp)) }
            else if (row.s("icon") != null) { IconTile(row.s("icon"), row.s("tone")); Spacer(Modifier.width(13.dp)) }
            Column(Modifier.weight(1f)) {
                Text(row.s("title") ?: "", color = if (row.s("tone") == "muted") p.muted else p.head, style = MaterialTheme.typography.titleMedium)
                row.s("sub")?.takeIf { it.isNotBlank() }?.let { Text(it, color = if (row.s("tone") == "warn") p.accent else p.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            (row.i("badge") ?: 0).takeIf { it > 0 }?.let { Spacer(Modifier.width(8.dp)); CountBadge(it) }
            row.s("trailing")?.let { Spacer(Modifier.width(8.dp)); Text(it, color = if (figureIn(it) != null) p.accent else p.muted, style = if (figureIn(it) != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium, textAlign = TextAlign.End) }
            if (beside) { Spacer(Modifier.width(8.dp)); SegmentBar(segments, ::on, Modifier, compact = true, onSegment) }
            if (isSwitch) { Spacer(Modifier.width(8.dp)); Switch(on(only!!), { onSegment(only) }, colors = SwitchDefaults.colors(checkedTrackColor = Brand.greenStrong, checkedThumbColor = Color.White, uncheckedTrackColor = p.tint, uncheckedBorderColor = p.line)) }
            if (short) { Spacer(Modifier.width(8.dp)); val done = on(only!!); Row(Modifier.clip(RoundedCornerShape(15.dp)).background(if (done) Brand.greenStrong else if (undo) p.tint else p.greenSoft).pressable { onSegment(only) }.heightIn(min = 42.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { if (done) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }; Text(only.s("label") ?: "", color = if (done) Color.White else if (undo) p.muted else p.greenInk, style = MaterialTheme.typography.labelLarge) } }
            if (action != null && segments.isEmpty() && action.s("type") != "command" && action.s("type") != "api") Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = p.muted, modifier = Modifier.padding(start = 6.dp).size(22.dp))
        }
        if (segments.isNotEmpty() && !beside && !isSwitch && !short) { Spacer(Modifier.height(12.dp)); if (segments.size == 1) segments[0].let { s -> BrandButton(s.s("label") ?: "", Modifier.fillMaxWidth(), style = if (s.s("tone") == "green" && (s.b("selected") || touched != null)) "green" else "soft") { onSegment(s) } } else SegmentBar(segments, ::on, Modifier.fillMaxWidth(), compact = false, onSegment) }
    }
}

/** One choice at a time on one quiet track; the chosen one is filled. */
@Composable private fun SegmentBar(segments: List<JsonObject>, on: (JsonObject) -> Boolean, modifier: Modifier, compact: Boolean, onSegment: (JsonObject) -> Unit) {
    val p = LocalPalette.current
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(p.tint).padding(3.dp)) {
        segments.forEach { s ->
            val selected = on(s)
            val fill by animateColorAsState(if (!selected) Color.Transparent else if (s.s("tone") == "green") Brand.greenStrong else if (s.s("tone") == "warn") (if (p.dark) Brand.blueMid else Brand.navy) else Brand.blue, tween(180), label = "segment")
            Box((if (compact) Modifier else Modifier.weight(1f)).clip(RoundedCornerShape(13.dp)).background(fill).pressable { onSegment(s) }.heightIn(min = 42.dp).padding(horizontal = if (compact) 9.dp else 4.dp), Alignment.Center) {
                Text(s.s("label") ?: "", color = if (selected) Color.White else p.muted, style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

/** A reward: what it costs, and either the button that asks for it or how much is still missing. */
@Composable private fun StoreRow(row: JsonObject, price: Int, wallet: Int) {
    val p = LocalPalette.current; val run = LocalRunner.current; val action = row.o("action")
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(row.s("icon"), if (row.s("tone") == "muted") "muted" else "green", 50.dp); Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) { Text(row.s("title") ?: "", color = p.head, style = MaterialTheme.typography.titleMedium); row.s("sub")?.takeIf { it.isNotBlank() }?.let { Text(it, color = p.muted, style = MaterialTheme.typography.bodySmall) } }
            Column(Modifier.padding(start = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(price.ar(), color = p.accent, style = MaterialTheme.typography.titleLarge); Text("ثمرة", color = p.muted, style = MaterialTheme.typography.bodySmall) }
        }
        if (action != null) BrandButton("اطلبها", Modifier.padding(top = 12.dp).fillMaxWidth(), "gift") { run.perform(action) }
        else if (wallet < price) { Spacer(Modifier.height(14.dp)); Bar(wallet / price.toFloat(), p.green, p.tint); Text("ينقصك ${(price - wallet).ar()} ثمرة", Modifier.padding(top = 6.dp), color = p.muted, style = MaterialTheme.typography.bodySmall) }
    }
}

/** The medals as insignia: earned ones in colour, the others waiting in outline. */
@Composable private fun Medals(rows: List<JsonObject>) {
    val p = LocalPalette.current
    rows.chunked(3).forEach { line ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            line.forEach { m ->
                val earned = m.s("tone") == "green"
                Column(Modifier.weight(1f).fillMaxHeight().clip(CardShape).background(p.card).border(1.dp, p.line.copy(alpha = 0.7f), CardShape).padding(horizontal = 8.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(62.dp), Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val r = size.minDimension / 2; val c = Offset(r, r)
                            if (earned) { drawPath(star(c, r), Brush.linearGradient(listOf(Brand.blueMid, Brand.blueDeep))); drawPath(star(c, r * 0.8f), Brand.green, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round)) }
                            else { drawPath(star(c, r), p.tint); drawPath(star(c, r * 0.8f), p.line, style = Stroke(1.4.dp.toPx(), join = StrokeJoin.Round)) }
                        }
                        Icon(iconOf(if (earned) "medal" else "lock"), null, tint = if (earned) Color.White else p.muted, modifier = Modifier.size(24.dp))
                    }
                    Text(m.s("title") ?: "", Modifier.padding(top = 8.dp), color = if (earned) p.head else p.muted, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                    Text(m.s("sub") ?: "", color = p.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    m.s("trailing")?.let { Text(it, color = p.greenInk, style = MaterialTheme.typography.labelMedium) }
                }
            }
            repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable private fun Stats(b: JsonObject) {
    val p = LocalPalette.current; val items = b.a("items")
    if (items.size == 1 && LocalWallet.current == null) { Facts(items.map { fact(it) }); return }
    if (items.size == 1) { val one = items[0]
        HeroCard { Text(one.s("label") ?: "", color = Brand.green, style = MaterialTheme.typography.titleSmall); Text(one.s("value") ?: "", color = Color.White, style = MaterialTheme.typography.displaySmall) }
        return }
    // How the day went is words, not figures: it is written out, line by line.
    if (items.none { figure(it.s("value")) }) { Facts(items.map { fact(it) }); return }
    // Four are two and two, so that no figure is broken over lines.
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { items.chunked(if (items.size == 4) 2 else 3).forEach { line -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        line.forEach { item ->
            val value = item.s("value")?.takeIf { it != "—" } ?: "لا تقرير بعد"
            val of = numberIn(item.s("of")); val done = numberIn(value)
            Column(Modifier.weight(1f).fillMaxHeight().clip(CardShape).background(p.card).border(1.dp, p.line.copy(alpha = 0.7f), CardShape).padding(horizontal = 10.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                // A count out of a total is told with its total and its bar.
                Text(if (of != null && done != null) if (done == 0) "لا أحد من ${of.ar()}".takeIf { item.s("label") != "الأجزاء" && item.s("label") != "المقاعد" } ?: "صفر من ${of.ar()}" else "${done.ar()} من ${of.ar()}" else done?.said() ?: value, color = if (item.s("tone") == "green") p.greenInk else p.accent, style = if (value.length > 7) MaterialTheme.typography.titleSmall else MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(item.s("label") ?: "", color = p.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                if (of != null && done != null && of > 0) Bar(done / of.toFloat(), p.green, p.tint, Modifier.padding(top = 8.dp), 5.dp)
            }
        }
    } } }
}

private fun figure(text: String?) = text?.any { it.isDigit() } == true
/** A label and what stands against it, from a count's tile; a report that has not come is said so. */
private fun fact(item: JsonObject): Fact = item.s("value").let { value -> if (value == null || value == "—") Fact("تقرير اليوم", "لم يصل بعد", null, null, false) else Fact(item.s("label") ?: "", value, null, null, true) }
class Fact(val label: String, val value: String, val icon: String?, val sub: String?, val strong: Boolean)
/** Facts to be read, not touched: one card, a line for each. */
@Composable fun Facts(facts: List<Fact>) {
    val p = LocalPalette.current
    WhiteCard(padding = 0.dp) { facts.forEachIndexed { index, f ->
        // A line with words of its own under it is a title; one with only a value is that value's label.
        val title = f.value.isEmpty() || f.sub != null
        if (index > 0) Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(p.line.copy(alpha = 0.6f)))
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            f.icon?.let { Icon(iconOf(it), null, tint = p.accent, modifier = Modifier.size(21.dp)); Spacer(Modifier.width(13.dp)) }
            Column(Modifier.weight(1f)) {
                Text(f.label, color = if (title) p.head else p.muted, style = if (title) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                f.sub?.let { Text(it, color = p.muted, style = MaterialTheme.typography.bodySmall) }
            }
            if (f.value.isNotEmpty()) Text(f.value, Modifier.padding(start = 12.dp), color = if (f.strong && !title) p.head else p.muted, style = if (f.strong && !title) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
        }
    } }
}

@Composable private fun Meter(b: JsonObject) {
    val p = LocalPalette.current
    val share = ((b.d("value") ?: 0.0) / (b.d("max") ?: 1.0).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(b.s("label") ?: "", Modifier.weight(1f), color = p.head, style = MaterialTheme.typography.titleMedium); Text(b.s("text") ?: "${(share * 100).roundToInt().ar()}٪", color = p.greenInk, style = MaterialTheme.typography.labelLarge) }
        Spacer(Modifier.height(12.dp)); Bar(share, if (b.s("tone") == "green") p.green else p.accent, p.tint, height = 8.dp)
    }
}

@Composable private fun Note(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current
    val green = b.s("tone") == "green"; val fg = if (green) p.greenInk else p.accent; val action = b.o("action")
    Column(Modifier.fillMaxWidth().clip(CardShape).background(if (green) p.greenSoft else p.accentSoft).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { b.s("icon")?.let { Icon(iconOf(it), null, tint = fg, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(9.dp)) }; b.s("title")?.let { Text(it, color = fg, style = MaterialTheme.typography.titleSmall) } }
        b.s("text")?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(top = 4.dp), color = p.head, style = if (action != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge) }
        action?.let { a -> Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.card).pressable { run.perform(a.o("action")) }.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(a.s("label") ?: "", Modifier.weight(1f), color = fg, style = MaterialTheme.typography.labelLarge); Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = fg, modifier = Modifier.size(20.dp)) } }
    }
}

@Composable private fun Filter(b: JsonObject) {
    val p = LocalPalette.current; val nav = LocalNav.current; val options = b.a("options")
    var picked by remember(b.s("value")) { mutableStateOf(b.s("value")) }
    val pick: (JsonObject) -> Unit = { picked = it.s("value"); nav.replaceParam(b.s("key")!!, it.s("value")!!) }
    if (options.size <= 3) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.card).border(1.dp, p.line.copy(alpha = 0.7f), RoundedCornerShape(18.dp)).padding(4.dp)) {
        options.forEach { o ->
            val on = o.s("value") == picked
            val fill by animateColorAsState(if (on) Brand.blue else Color.Transparent, tween(220), label = "segment")
            Box(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(fill).pressable { pick(o) }.heightIn(min = 44.dp), Alignment.Center) { Text(o.s("label") ?: "", color = if (on) Color.White else p.muted, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    } else Row(Modifier.bleed().horizontalScroll(rememberScrollState()).padding(horizontal = MARGIN), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val on = o.s("value") == picked; val badge = o.i("badge") ?: 0
            val fill by animateColorAsState(if (on) Brand.blue else p.card, tween(220), label = "chip")
            Row(Modifier.clip(CircleShape).background(fill).border(1.dp, if (on) Brand.blue else p.line, CircleShape).pressable { pick(o) }.heightIn(min = 42.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text((o.s("label") ?: "") + if (badge > 0) " (${badge.ar()})" else "", color = if (on) Color.White else p.ink, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    }
}

@Composable private fun Buttons(b: JsonObject) {
    val run = LocalRunner.current; val items = b.a("items")
    // What cannot be undone stands apart, under the others.
    val (grave, usual) = items.partition { it.s("style") == "danger" }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val narrow = LocalConfiguration.current.fontScale > 1.15f || usual.any { (it.s("label") ?: "").length > 16 }
        usual.chunked(if (narrow) 1 else 2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { pair.forEach { BrandButton(it.s("label") ?: "", Modifier.weight(1f), it.s("icon"), it.s("style") ?: "primary") { run.perform(it.o("action")) } } } }
        grave.forEach { BrandButton(it.s("label") ?: "", Modifier.fillMaxWidth().padding(top = if (usual.isEmpty()) 0.dp else 10.dp), it.s("icon"), "danger") { run.perform(it.o("action")) } }
    }
}

@Composable private fun Chest(b: JsonObject) {
    val run = LocalRunner.current; val still = rememberStill()
    val tilt = remember { Animatable(0f) }
    // A few knocks to be noticed, then it waits quietly.
    LaunchedEffect(Unit) { if (!still) repeat(3) { tilt.animateTo(0f, keyframes { durationMillis = 700; -9f at 120; 9f at 280; -6f at 430; 4f at 560 }); kotlinx.coroutines.delay(1400) } }
    Row(Modifier.fillMaxWidth().clip(CardShape).background(Brush.linearGradient(listOf(Brand.greenDeep, Brand.greenStrong))).drawBehind { lattice(Color.White.copy(alpha = 0.08f), 56.dp.toPx()) }.pressable { run.perform(b.o("action")) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.18f)), Alignment.Center) { Icon(iconOf("chest"), null, tint = Color.White, modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = tilt.value }) }
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) { Text(b.s("title") ?: "", color = Color.White, style = MaterialTheme.typography.titleMedium); Text(b.s("text") ?: "", color = Color.White, style = MaterialTheme.typography.bodySmall) }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Color.White)
    }
}

/** The student's own circle: the same ring as the teacher's, their place at its front. */
@Composable private fun Mates(b: JsonObject) {
    val p = LocalPalette.current
    val all = b.a("items")
    if (all.size in 3..12 && LocalConfiguration.current.fontScale <= 1.15f) {
        val me = all.filter { it.b("me") }; val others = all.filter { !it.b("me") }; val half = others.size / 2
        val round = others.take(half) + me + others.drop(half)
        HalaqaCircle(round.map { Seat(it.s("name") ?: "", it.s("name") ?: "", it.s("name")?.take(1) ?: "", it.b("girl"), Place.PRESENT, it.b("me"), it.s("star") != null) }, all.firstOrNull { it.b("me") && it.s("star") != null }?.let { "نجمك هذا الأسبوع: ${it.s("star")}" })
        return
    }
    WhiteCard(padding = 14.dp) { LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(b.a("items")) { m ->
            Column(Modifier.widthIn(min = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(3.dp)) { Avatar(m.s("name")?.take(1) ?: "", m.b("girl"), 50); if (m.s("star") != null) Canvas(Modifier.align(Alignment.TopEnd).size(18.dp)) { val c = Offset(size.width / 2, size.height / 2); drawPath(star(c, size.width / 2), p.card); drawPath(star(c, size.width * 0.4f), Brand.green) } }
                Text(m.s("name") ?: "", color = if (m.b("me")) p.accent else p.head, style = MaterialTheme.typography.titleSmall)
                m.s("star")?.let { Text(it, color = p.greenInk, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
            }
        }
    } }
}

@Composable private fun Trend(b: JsonObject) {
    val p = LocalPalette.current; val still = rememberStill()
    val points = b.getAsJsonArray("points")?.map { it.asFloat } ?: emptyList()
    val share = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { share.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(b.s("label") ?: "", Modifier.weight(1f), color = p.head, style = MaterialTheme.typography.titleMedium); points.lastOrNull()?.let { Text("آخرها ${it.toInt().ar()}", color = p.greenInk, style = MaterialTheme.typography.labelLarge) } }
        Spacer(Modifier.height(12.dp))
        Canvas(Modifier.fillMaxWidth().height(104.dp).semantics { contentDescription = "من ${points.minOrNull()?.toInt()?.ar()} إلى ${points.maxOrNull()?.toInt()?.ar()}" }) {
            if (points.size < 2) return@Canvas
            val pad = 6.dp.toPx(); val low = (points.min() - 6).coerceAtLeast(0f); val high = points.max().coerceAtLeast(low + 1); val w = size.width - 2 * pad; val h = size.height - 2 * pad
            val at = { i: Int -> Offset(size.width - pad - i * w / (points.size - 1), size.height - pad - (points[i] - low) / (high - low) * h) }
            val line = Path().apply { moveTo(at(0).x, at(0).y); for (i in 1 until points.size) { val a = at(i - 1); val c = at(i); val m = (a.x + c.x) / 2; cubicTo(m, a.y, m, c.y, c.x, c.y) } }
            val area = Path().apply { addPath(line); lineTo(at(points.size - 1).x, size.height); lineTo(at(0).x, size.height); close() }
            drawContext.canvas.save(); drawContext.canvas.clipRect(size.width * (1 - share.value), 0f, size.width, size.height)
            drawPath(area, Brush.verticalGradient(listOf(Brand.green.copy(alpha = 0.32f), Brand.green.copy(alpha = 0f)))); drawPath(line, p.green, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            val last = at(points.size - 1); drawCircle(p.card, 6.dp.toPx(), last); drawCircle(p.green, 4.dp.toPx(), last)
            drawContext.canvas.restore()
        }
    }
}

/** Where the application stands: a bar for each stage and the one it is in; the whole road opens at a touch. */
@Composable private fun Stages(b: JsonObject) {
    val p = LocalPalette.current; val items = b.a("items"); var open by remember { mutableStateOf(false) }
    val now = items.indexOfFirst { it.s("state") == "now" }.let { if (it < 0) items.lastIndex else it }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "turn")
    HeroCard(Modifier.pressable { open = !open }.animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text("المرحلة ${(now + 1).ar()} من ${items.size.ar()}", Modifier.weight(1f), color = Brand.green, style = MaterialTheme.typography.titleSmall); Icon(Icons.Outlined.KeyboardArrowDown, if (open) "أخفِ المراحل" else "كلّ المراحل", tint = Color.White, modifier = Modifier.graphicsLayer { rotationZ = turn }) }
        items.getOrNull(now)?.let { Text(it.s("label") ?: "", color = Color.White, style = MaterialTheme.typography.headlineSmall); it.s("text")?.let { t -> Text(t, color = Brand.blue100, style = MaterialTheme.typography.bodyMedium) } }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) { items.forEach { Bar(when (it.s("state")) { "done" -> 1f; "now" -> 0.5f; else -> 0f }, Brand.green, Color.White.copy(alpha = 0.2f), Modifier.weight(1f)) } }
        if (open) items.forEachIndexed { index, item -> Row(Modifier.padding(top = if (index == 0) 16.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(if (item.s("state") == "done") Brand.greenStrong else Color.White.copy(alpha = 0.16f)), Alignment.Center) { if (item.s("state") == "done") Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) else Text((index + 1).ar(), color = Color.White, style = MaterialTheme.typography.labelMedium) }
            Text(item.s("label") ?: "", Modifier.padding(start = 12.dp), color = Color.White, style = MaterialTheme.typography.titleSmall) } }
    }
}

/** Stars of the logo's colours for something finished: a chest opened, a wird prepared, a sitting closed. Once, then gone. */
@Composable fun StarBurst(count: Int, modifier: Modifier = Modifier) {
    if (count == 0 || rememberStill()) return
    val run = remember(count) { Animatable(0f) }
    LaunchedEffect(count) { run.animateTo(1f, tween(1900, easing = LinearOutSlowInEasing)) }
    if (run.value >= 1f) return
    Canvas(modifier) {
        val t = run.value
        repeat(34) { i ->
            val a = i * 2.39996f; val reach = (0.35f + (i * 37 % 60) / 100f) * size.minDimension * 0.62f
            val at = Offset(size.width / 2 + cos(a) * reach * t, size.height * 0.42f + sin(a) * reach * t + size.height * 0.34f * t * t)
            drawPath(star(at, (5 + i % 4 * 2.4f).dp.toPx() * (1f - t * 0.4f), 0.62f), listOf(Brand.green, Brand.blueMid, Brand.green200, Brand.blue)[i % 4].copy(alpha = ((1f - t) * 1.8f).coerceIn(0f, 1f)))
        }
    }
}

/** The two halves of a couplet, each on its own line. */
fun halves(line: String) = line.split('۞').joinToString("\n") { it.trim() }
/** A matn line by line, in the face kept for it. */
@Composable private fun TextLines(b: JsonObject) {
    val p = LocalPalette.current
    WhiteCard { b.strings("lines").forEachIndexed { index, line -> Text(halves(line), Modifier.fillMaxWidth().padding(vertical = 6.dp), color = p.head, fontFamily = Hafs, fontSize = 22.sp, lineHeight = 40.sp, textAlign = TextAlign.Center); if (index < b.strings("lines").lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(p.line.copy(alpha = 0.6f))) } }
}

/** Something still to come, on a page that has more to say: written quietly, in a line of its own. */
@Composable fun QuietEmpty(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current; val shell = LocalShell.current; val girl = shell?.b("girl") == true
    // Before the teacher has set the portion, a student like the one who reads this waits with their mushaf.
    val art = if (b.s("icon") == "book" && roleOf(shell) == "student") "student-boy" else Arts.forIcon(b.s("icon"))
    val beside = art != null && LocalConfiguration.current.let { it.screenWidthDp >= 340 && it.fontScale <= 1.3f }
    WhiteCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(b.s("title") ?: "", color = p.greenInk, style = MaterialTheme.typography.titleSmall)
                b.s("text")?.let { Text(it, Modifier.padding(top = 2.dp), color = p.head, style = MaterialTheme.typography.titleLarge) }
            }
            if (beside && art != null) ArtCard(Arts.named(art, girl), Modifier.padding(start = 14.dp).size(96.dp, 108.dp), 22.dp, 8.dp)
        }
        b.o("action")?.let { a -> BrandButton(a.s("label") ?: "", Modifier.padding(top = 14.dp).fillMaxWidth(), style = "soft") { run.perform(a.o("action")) } }
    }
}

@Composable private fun Empty(b: JsonObject) {
    val p = LocalPalette.current; val run = LocalRunner.current; val girl = LocalShell.current?.b("girl") == true
    val art = Arts.forIcon(b.s("icon"))
    Column(Modifier.fillMaxWidth().padding(vertical = if (art != null) 26.dp else 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (art != null) ArtCard(Arts.named(art, girl), Modifier.widthIn(max = 260.dp).fillMaxWidth().height(180.dp), 30.dp, 16.dp)
        else Box(Modifier.size(104.dp), Alignment.Center) { Canvas(Modifier.fillMaxSize()) { val c = Offset(size.width / 2, size.height / 2); drawPath(star(c, size.width / 2), p.greenSoft); drawPath(star(c, size.width * 0.41f), Brand.green, style = Stroke(1.4.dp.toPx())) }; Icon(iconOf(b.s("icon")), null, tint = p.greenInk, modifier = Modifier.size(38.dp)) }
        Text(b.s("title") ?: "", Modifier.padding(top = 16.dp), color = p.head, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        b.s("text")?.let { Text(it, Modifier.padding(top = 4.dp), color = p.muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
        b.o("action")?.let { a -> Spacer(Modifier.height(16.dp)); BrandButton(a.s("label") ?: "") { run.perform(a.o("action")) } }
    }
}
