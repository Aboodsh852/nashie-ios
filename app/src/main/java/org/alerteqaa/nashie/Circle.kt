package org.alerteqaa.nashie

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The circle that opens the site, at work: the teacher at its head, the students round the carpet (blue for the boys'
 * halaqa, green for the girls'), and each place saying how its student's day stands. When one has been heard, their
 * voice crosses to the teacher and the place stays lit.
 */
enum class Place { WAITING, PRESENT, LATE, ABSENT, HEARD }
data class Seat(val id: String, val name: String, val letter: String, val girl: Boolean, val place: Place, val me: Boolean = false, val star: Boolean = false, val action: JsonObject? = null)

/** The seats of a sitting read from its own list: attendance from the choice on the row, a recitation from its mark. */
fun seatsOf(rows: List<JsonObject>): List<Seat>? {
    if (rows.size !in 2..14 || rows.any { row -> row.o("avatar") == null || row.a("segments").none { it.o("action")?.s("name") == "setAttendance" } }) return null
    return rows.map { row ->
        val word = row.a("segments").firstOrNull { it.b("selected") }?.s("label")
        val place = when { row.s("trailing") != null -> Place.HEARD; word == "حاضر" -> Place.PRESENT; word == "متأخّر" -> Place.LATE; word == "غائب" -> Place.ABSENT; else -> Place.WAITING }
        Seat(row.s("id") ?: "", row.s("title") ?: "", row.o("avatar")!!.s("letter") ?: "", row.o("avatar")!!.b("girl"), place, action = row.o("action"))
    }
}
/** Where each place is on the ring, by its share of the width and the height: both sides fill alike, the front last; a few sit to the sides, clear of the teacher. */
fun seatAngles(count: Int): List<Double> { val open = 38 + 7.5 * (8 - count).coerceAtLeast(0); val step = (360 - 2 * open) / (count - 1).coerceAtLeast(1); return if (count == 1) listOf(180.0) else (0 until count).map { open + it * step } }

@Composable fun HalaqaCircle(seats: List<Seat>, line: String?) {
    val p = LocalPalette.current; val run = LocalRunner.current; val still = rememberStill()
    val girls = seats.count { it.girl } * 2 > seats.size
    val angles = remember(seats.size) { seatAngles(seats.size) }
    val heard = seats.filter { it.place == Place.HEARD }.map { it.id }.toSet()
    var before by remember { mutableStateOf(heard) }
    var speaking by remember { mutableIntStateOf(-1) }
    val voice = remember { Animatable(0f) }
    LaunchedEffect(heard) { val new = (heard - before).firstOrNull(); before = heard; if (new != null && !still) { speaking = seats.indexOfFirst { it.id == new }; voice.snapTo(0f); voice.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)); speaking = -1 } }
    val spread = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { spread.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 90f)) }
    WhiteCard(padding = 10.dp) {
        // On a tablet it stays a circle one sits in, not a long table.
        BoxWithConstraints(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 440.dp).fillMaxWidth().height(if (seats.size > 8) 330.dp else if (seats.size > 5) 290.dp else 262.dp)) {
            val w = maxWidth; val h = maxHeight; val rx = 0.39f; val ry = 0.36f; val cy = 0.47f
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height * cy); val a = size.width * 0.25f * spread.value; val b = size.height * 0.21f * spread.value
                val carpet = if (girls) listOf(Brand.greenStrong, Brand.greenMid) else listOf(Brand.blue, Brand.blueMid)
                drawOval(Brush.verticalGradient(carpet), Offset(c.x - a, c.y - b), Size(a * 2, b * 2))
                for (k in listOf(0.9f, 0.82f)) drawOval(Color.White.copy(alpha = 0.55f), Offset(c.x - a * k, c.y - b * k), Size(a * 2 * k, b * 2 * k), style = Stroke(1.2.dp.toPx()))
                drawPath(star(c, b * 0.5f), Color.White.copy(alpha = 0.16f)); drawPath(star(c, b * 0.34f), Color.White.copy(alpha = 0.3f), style = Stroke(1.2.dp.toPx()))
                if (speaking >= 0) { val t = Math.toRadians(angles[speaking]); val from = Offset(size.width / 2 + size.width * rx * sin(t).toFloat(), size.height * (cy - ry * cos(t).toFloat())); val to = Offset(size.width / 2, size.height * 0.12f); for (i in 0..3) { val k = (voice.value * 1.3f - i * 0.1f).coerceIn(0f, 1f); if (k > 0f && k < 1f) drawCircle(Brand.green, (7 - i).dp.toPx(), Offset(from.x + (to.x - from.x) * k, from.y + (to.y - from.y) * k - sin(k * PI).toFloat() * 26.dp.toPx())) } }
            }
            // The teacher's stand at the head of the circle.
            Box(Modifier.offset(x = w / 2 - 27.dp, y = 0.dp).size(54.dp).clip(CircleShape).background(p.card).border(2.dp, if (girls) Brand.green else Brand.blue, CircleShape), Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.MenuBook, "المعلّم", tint = if (girls) p.greenInk else p.accent, modifier = Modifier.size(26.dp)) }
            seats.forEachIndexed { index, seat ->
                val t = angles[index] * PI / 180
                Box(Modifier.offset(x = w / 2 + w * (rx * sin(t).toFloat() * spread.value) - 34.dp, y = h * (cy - ry * cos(t).toFloat() * spread.value) - 24.dp)) { SeatFace(seat) { seat.action?.let(run.perform) } }
            }
        }
        line?.let { Text(it, Modifier.fillMaxWidth().padding(vertical = 4.dp), color = p.greenInk, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) }
    }
}

@Composable private fun SeatFace(seat: Seat, onTap: () -> Unit) {
    val p = LocalPalette.current
    val said = when (seat.place) { Place.HEARD -> "سُمّع"; Place.PRESENT -> "حاضر"; Place.LATE -> "متأخّر"; Place.ABSENT -> "غائب"; Place.WAITING -> "" }
    val fill by animateColorAsState(when { seat.place == Place.HEARD -> Brand.greenStrong; seat.me -> Brand.blue; seat.place == Place.PRESENT || seat.place == Place.LATE -> p.accentSoft; else -> p.card }, tween(400), label = "seat")
    Column(Modifier.width(68.dp).semantics { contentDescription = "${seat.name} $said" }.pressable(seat.action != null, onTap), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(Modifier.size(46.dp).alpha(if (seat.place == Place.ABSENT) 0.5f else 1f).clip(CircleShape).background(fill).then(if (seat.place == Place.WAITING || seat.place == Place.ABSENT) Modifier.dashed(p.muted) else Modifier.border(2.dp, if (seat.place == Place.HEARD) Brand.green else Brand.blueMid, CircleShape)), Alignment.Center) {
                Text(seat.letter, color = if (seat.place == Place.HEARD || seat.me) Color.White else p.accent, style = MaterialTheme.typography.titleMedium)
            }
            if (seat.place == Place.HEARD) Box(Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape).background(p.card), Alignment.Center) { Icon(Icons.Filled.Check, null, tint = Brand.greenStrong, modifier = Modifier.size(14.dp)) }
            if (seat.star) Canvas(Modifier.align(Alignment.TopEnd).size(17.dp)) { val c = Offset(size.width / 2, size.height / 2); drawPath(star(c, size.width / 2), p.card); drawPath(star(c, size.width * 0.4f), Brand.green) }
        }
        Text(seat.name, color = if (seat.me) p.accent else p.head, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
private fun Modifier.dashed(color: Color): Modifier = drawBehind { drawCircle(color.copy(alpha = 0.7f), size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))) }

/** The sitting's screen with its circle in the place of the two counts, which it says better. */
fun withCircle(id: String, blocks: List<JsonObject>): List<JsonObject> {
    if (id != "today" && id != "home") return blocks
    val rows = blocks.firstOrNull { it.s("type") == "rows" && seatsOf(it.a("rows")) != null } ?: return blocks
    val seats = seatsOf(rows.a("rows"))!!
    if (seats.all { it.place == Place.WAITING }) return blocks
    val stats = blocks.indexOfFirst { it.s("type") == "stats" }; if (stats < 0) return blocks
    val came = seats.count { it.place != Place.ABSENT && it.place != Place.WAITING }; val heard = seats.count { it.place == Place.HEARD }
    val circle = JsonObject().apply { addProperty("type", "circle"); add("rows", rows.getAsJsonArray("rows")); addProperty("line", "حضر ${came.ar()} من ${seats.size.ar()}" + if (heard > 0) "، وسُمّع ${heard.ar()}" else "") }
    // Whose turn it is comes first, then the circle.
    val next = if (blocks.getOrNull(stats + 1)?.s("type") == "steps") listOf(blocks[stats + 1]) else emptyList()
    return blocks.take(stats) + next + circle + blocks.drop(stats + 1 + next.size)
}
