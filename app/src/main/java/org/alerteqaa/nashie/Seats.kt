package org.alerteqaa.nashie

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The halaqa as one sits in it: the site's own rug, teacher and students, each a figure by itself (assets/art.json), put
 * where Circle.kt says. A figure is painted once and then only moved, so that the sky scrolls without drawing it again.
 * Everything is measured in the drawing's own units, from the middle of the rug.
 */
private const val SIDE = -326f
private const val SPAN = 652f
/** The part of the drawing that is shown: from the teacher's head to the rug's foot. */
internal class SceneBox(val top: Float, val high: Float)
internal val HomeScene = SceneBox(-334f, 548f)
internal val WholeScene = SceneBox(-342f, 564f)
internal fun SceneBox.highAt(wide: Dp): Dp = wide * (high / SPAN)
/** On a small rug, as on a phone laid on its side, nine names would lie on each other: the beads come sooner. */
private fun mostOn(wide: Dp): Int = if (wide < 280.dp) 8 else MOST_FIGURES

// One frame holds every one of a kind, its own place at the same point of it.
private val MATE = Rect(-70f, -160f, 70f, 16f)
private val TEACHER = Rect(-78f, -194f, 90f, 36f)
private val STAND = Rect(-59.3f, -86.3f, 59.3f, 9.3f)

/**
 * The scene, [wide] across. [front] is who faces the teacher; [cushion] keeps that place when no one does; [named] puts his
 * name on the one in front too. [ring] is the seat the draw's ring is on now. Past ten round the rug the others are beads on
 * its rim, and the scene is one thing to touch ([onAll]). [girls] null: nothing tells whose halaqa it is, and no one is drawn.
 */
@Composable internal fun HalaqaScene(seats: List<Seat>, front: String?, girls: Boolean?, wide: Dp, modifier: Modifier = Modifier, part: SceneBox = HomeScene, cushion: Boolean = false, named: Boolean = false, ring: String? = null, open: Boolean = true, about: String? = null, onAll: (() -> Unit)? = null, onSeat: ((Seat) -> Unit)? = null) {
    val still = rememberStill(); val u = wide / SPAN
    val female = girls == true
    val before = seats.firstOrNull { it.id == front }
    val others = if (before == null) seats.size else seats.size - 1
    val beads = others > mostOn(wide)
    val sat = remember(seats, front, beads) { if (beads) emptyList() else seated(seats, front) }
    Box(modifier.size(wide, part.highAt(wide)).then(if (about != null) Modifier.semantics { contentDescription = about } else Modifier)) {
        fun place(x: Float, y: Float): Modifier = Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(u * (x - SIDE), u * (y - part.top))
        Cut(if (female) "halaqa-rug-girls" else "halaqa-rug", place(-314f, -194f).size(u * 628f, u * 404f))
        if (girls == null) { Cut("mushaf-stand", place(-92f, -252f).size(u * 184f, u * 148.3f), STAND); return@Box }
        Cut(if (female) "halaqa-teacher-woman" else "halaqa-teacher", place(TEACHER.left, TEACHER.top - 141f).size(u * TEACHER.width, u * TEACHER.height), TEACHER)
        val frontY = if (beads) 135f else FRONT_Y
        if (before == null && cushion) Cushion(u, 0.92f * 0.9f, female, false, place(0f, frontY - 16f))
        if (before?.came == true) Dotted(u, 80f, 24f, 3f, place(0f, frontY - 2f))
        if (ring != null && !beads) sat.firstOrNull { it.seat.id == ring }?.let { Dotted(u, 80f * it.scale, 24f * it.scale, 4f, place(it.x, it.y - 2f)) }
        if (beads) { Beads(seats.filter { it !== before }, u, female, ring) { x, y -> place(x, y) }; if (before != null) key(before.id) { Sitter(Sat(before, 'm', 0f, frontY, 0.86f, Tag.NONE, front = true), female, u, part, still) } }
        else sat.forEach { s -> key(s.seat.id) { Sitter(s, female, u, part, still) } }
        if (!still) Voice(seats, sat, u, part)
        sat.forEach { s -> if (s.tag != Tag.NONE && (named || !s.front)) key(s.seat.id) { NameTag(s, female, u, part, still) } }
        // What is touched: a figure and its name together, never smaller than a finger.
        if (beads) { if (onAll != null) Box(Modifier.matchParentSize().semantics { contentDescription = "الحلقة. ${rollSaid(seats)}"; traversalIndex = 3.5f }.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "عرض الحضور", role = Role.Button, onClick = onAll)) }
        else if (onSeat != null) seats.forEach { seat -> sat.firstOrNull { it.seat.id == seat.id }?.let { s -> key(seat.id) { Touch(s, u, open, named, { x, y -> place(x, y) }) { onSeat(seat) } } } }
    }
}

/** The dotted ring, about the point its place begins at. */
@Composable private fun Dotted(u: Dp, rx: Float, ry: Float, width: Float, place: Modifier) {
    Canvas(place.size(1.dp)) { val k = u.toPx(); drawOval(Color.White, Offset(-rx * k, -ry * k), Size(rx * 2 * k, ry * 2 * k), style = Stroke(width * k, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f + k * 0.9f, 7.5f * k)))) }
}
/** An empty place: the cushion waits, and of whoever is away only its ring is left. */
private fun DrawScope.cushion(at: Offset, k: Float, girls: Boolean, away: Boolean) {
    drawOval(Color.White.copy(alpha = if (away) 0.45f else 0.95f), Offset(at.x - 70 * k, at.y - 25 * k), Size(140 * k, 50 * k), style = Stroke(2.6f * k, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(k, 7 * k))))
    if (away) return
    drawOval(if (girls) Brand.blueStrong else Brand.greenLeaf, Offset(at.x - 52 * k, at.y - 13 * k), Size(104 * k, 34 * k))
    drawOval(if (girls) CushionBlue else CushionGreen, Offset(at.x - 52 * k, at.y - 17 * k), Size(104 * k, 34 * k))
}
// The two tints the drawings themselves use for a cushion's face.
private val CushionBlue = Color(0xFF1865BC)
private val CushionGreen = Color(0xFFADD480)
@Composable private fun Cushion(u: Dp, scale: Float, girls: Boolean, away: Boolean, place: Modifier) { Canvas(place.size(1.dp)) { cushion(Offset.Zero, u.toPx() * scale, girls, away) } }

/** One place: whoever sits down comes from the cushion, and whoever was heard has a tick by them. */
@Composable private fun BoxScope.Sitter(s: Sat, girls: Boolean, u: Dp, part: SceneBox, still: Boolean) {
    val move: AnimationSpec<Float> = if (still) snap() else tween(360, easing = FastOutSlowInEasing)
    val x by animateFloatAsState(s.x, move, label = "x"); val y by animateFloatAsState(s.y, move, label = "y")
    val sit by animateFloatAsState(if (s.seat.came) 1f else 0f, if (still) snap() else spring(dampingRatio = 0.8f, stiffness = 246f), label = "sit")
    val done by animateFloatAsState(if (s.seat.place == Place.HEARD) 1f else 0f, if (still) snap() else tween(240, 900), label = "done")
    val z = s.scale; val away = s.seat.place == Place.ABSENT || s.seat.place == Place.AWAY
    val figure by remember(s.seat.came) { derivedStateOf { s.seat.came || sit > 0.01f } }
    Box(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { val k = u.toPx(); IntOffset((k * (x - SIDE + MATE.left * z)).roundToInt(), (k * (y - part.top + MATE.top * z)).roundToInt()) }.size(u * (MATE.width * z), u * (MATE.height * z))) {
        Canvas(Modifier.matchParentSize().graphicsLayer { alpha = 1f - sit.coerceIn(0f, 1f) }) { val k = u.toPx(); cushion(Offset(-MATE.left * z * k, (-MATE.top * z - 16f) * k), 0.9f * z * k, girls, away) }
        if (figure) Cut((if (girls) "mate-girl-" else "mate-") + s.piece, Modifier.matchParentSize().graphicsLayer { val e = sit.coerceIn(0f, 1f); alpha = e; translationY = (1f - e) * 10f * u.toPx(); val grow = 0.96f + 0.04f * e; scaleX = grow; scaleY = grow }, MATE)
        // On the outer side: there their back is, and neither a face nor a book is covered. A small figure has it a little further out.
        val out = if (s.front) 36f * z else (if (s.x < 0f) -1f else 1f) * (34f * z + 10f * (1f - z))
        if (s.seat.place == Place.HEARD) Canvas(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(u * (-MATE.left * z + out) - 11.dp, u * (-MATE.top * z - s.tall + 16f) - 11.dp).size(22.dp).graphicsLayer { scaleX = done; scaleY = done }) {
            drawCircle(Color.White); drawCircle(Brand.green, 8.8.dp.toPx()); tick(size.width / 2, size.height / 2, 9.dp.toPx(), Brand.navy, 2.2.dp.toPx())
        }
    }
}

/** When one has been heard, four drops of their voice cross to the teacher. */
@Composable private fun BoxScope.Voice(seats: List<Seat>, sat: List<Sat>, u: Dp, part: SceneBox) {
    val heard = seats.filter { it.place == Place.HEARD }.map { it.id }.toSet()
    var before by remember { mutableStateOf(heard) }
    var speaking by remember { mutableStateOf<String?>(null) }
    val voice = remember { Animatable(0f) }
    LaunchedEffect(heard) { val new = (heard - before).firstOrNull(); before = heard; if (new != null) { speaking = new; voice.snapTo(0f); voice.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)); speaking = null } }
    val from = sat.firstOrNull { it.seat.id == speaking } ?: return
    Canvas(Modifier.matchParentSize()) {
        val k = u.toPx(); val start = Offset((from.x - SIDE) * k, (from.y - part.top - from.tall * 0.6f) * k); val end = Offset(-SIDE * k, (-141f - part.top - 90f) * k)
        for (i in 0..3) { val t = (voice.value * 1.3f - i * 0.1f).coerceIn(0f, 1f); if (t > 0f && t < 1f) drawCircle(Brand.green, (7 - i).dp.toPx(), Offset(start.x + (end.x - start.x) * t, start.y + (end.y - start.y) * t - sin(t * PI).toFloat() * 26.dp.toPx())) }
    }
}

/** The letters of a name on the rug: they grow with the phone's, but only a little, for there are figures between them. */
private fun nameStyle(letters: Float): TextStyle { val grown = letters.coerceIn(1f, 1.12f); return plex(12.5f * grown / letters, NAME_HIGH / letters, FontWeight.SemiBold) }
private val PAIRED = setOf("عبد", "أبو", "أم", "ابن", "بنت")
/** A long name keeps its first word here, or the two that are one name; the whole of it is in the list, and is what is heard. */
private fun Ruler.short(name: String, style: TextStyle): String = if (wide(name, style) <= 78.dp) name else name.split(' ').filter { it.isNotBlank() }.let { words -> words.take(if (words.firstOrNull() in PAIRED) 2 else 1).joinToString(" ") }
private val NAME_MOST = 96.dp
/** Where the name of [s] lies when the rug has [u] to a unit. */
private fun Ruler.plate(s: Sat, style: TextStyle, u: Dp): Plate = plateOf(s, minOf(wide(short(s.seat.name, style), style) + 18.dp, NAME_MOST).value, 1f / u.value)
/** How wide the words in the middle of a rug [wide] across may be between two heights of it, up to the names beside them. */
internal fun Ruler.middle(seats: List<Seat>, front: String?, wide: Dp, letters: Float, low: Dp, high: Dp): Dp {
    val u = wide / SPAN; val most = wide * 0.54f
    if (seats.size - (if (front == null) 0 else 1) > mostOn(wide)) return most
    val style = nameStyle(letters); val k = 1f / u.value
    return middleRoom(seated(seats, front).filter { !it.front }.map { plate(it, style, u) }, HomeScene.top + low.value * k, HomeScene.top + high.value * k, k, most.value).dp
}
/** A name by its figure: white while they sit there, faint while their place is empty, green for the one who looks at it. Beside its figure it has a small point towards it, so that it is no one else's. */
@Composable private fun BoxScope.NameTag(s: Sat, girls: Boolean, u: Dp, part: SceneBox, still: Boolean) {
    val ruler = rememberRuler(); val letters = LocalDensity.current.fontScale; val style = remember(letters) { nameStyle(letters) }
    val name = remember(s.seat.name, ruler, style) { ruler.short(s.seat.name, style) }; val plate = remember(s, ruler, style, u) { ruler.plate(s, style, u) }
    val move: AnimationSpec<Float> = if (still) snap() else tween(360, easing = FastOutSlowInEasing)
    val x by animateFloatAsState(plate.x, move, label = "x"); val y by animateFloatAsState(plate.top, move, label = "y")
    val here = s.seat.came; val side = if (s.x < 0f) -1f else 1f
    val ground = if (s.seat.me) Brand.green else if (here) Color.White else Color.White.copy(alpha = if (girls) 0.45f else 0.2f)
    Words(name, Modifier.align(AbsoluteAlignment.TopLeft).layout { measurable, _ ->
        val tag = measurable.measure(Constraints(maxWidth = NAME_MOST.roundToPx())); val k = u.toPx()
        layout(0, 0) { tag.place(((x - SIDE) * k - tag.width / 2f).roundToInt(), ((y - part.top) * k).roundToInt()) }
    }.clearAndSetSemantics { }.then(if (here) Modifier.glowing(null, TAG_SHADE) else Modifier).then(if (s.tag == Tag.INNER) Modifier.pointed(ground, side) else Modifier.background(ground, CircleShape)).padding(horizontal = 9.dp), color = if (here || s.seat.me || girls) Brand.navy else Color.White, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
/** A plate with a point on its right side (1) or its left (-1), all of it one shape: a faint one is as faint where they meet. */
private fun Modifier.pointed(ground: Color, side: Float): Modifier = drawWithCache {
    val edge = if (side > 0f) size.width else 0f; val mid = size.height / 2; val half = 5.dp.toPx()
    val pill = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, mid, mid)) }
    val point = Path().apply { moveTo(edge - side * mid, mid - half); lineTo(edge - side * 1.dp.toPx(), mid - half); lineTo(edge + side * half, mid); lineTo(edge - side * 1.dp.toPx(), mid + half); lineTo(edge - side * mid, mid + half); close() }
    val whole = Path.combine(PathOperation.Union, pill, point)
    onDrawBehind { drawPath(whole, ground) }
}
private val TAG_SHADE = Glow(1.dp, 3.dp, Brand.night.copy(alpha = 0.25f))

/** Many students: a bead each on the rug's rim, lit as they come and ticked as they are heard. */
@Composable private fun BoxScope.Beads(others: List<Seat>, u: Dp, girls: Boolean, ring: String?, place: (Float, Float) -> Modifier) {
    // Past twenty-two, or on a small rug, they are smaller; past twenty-eight the counts alone are said.
    if (others.size > 28) return
    val size = minOf(if (others.size > 22) 22.dp else 28.dp, u * (1200f / others.size.coerceAtLeast(1))); val spots = remember(others.size) { rim(others.size) }
    val letters = LocalDensity.current.fontScale; val cap = minOf(letters, 1.2f) / letters
    others.forEachIndexed { i, seat ->
        val (x, y) = spots[i]; val empty = !seat.came; val heard = seat.place == Place.HEARD
        Box(place(x, y).absoluteOffset(-size / 2, -size / 2).size(size).graphicsLayer { alpha = if (seat.place == Place.ABSENT || seat.place == Place.AWAY) 0.75f else 1f }.clip(CircleShape).background(if (heard) Brand.green else if (empty) Brand.blue else Color.White)
            .then(if (ring == seat.id) Modifier.border(3.dp, Color.White, CircleShape) else if (empty) Modifier.drawBehind { drawCircle(Brand.blue300, this.size.minDimension / 2 - 0.8.dp.toPx(), style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))) } else Modifier.border(1.6.dp, if (girls) Brand.blue else Brand.blueStrong, CircleShape)).clearAndSetSemantics { }, Alignment.Center) {
            if (heard) Canvas(Modifier.matchParentSize()) { tick(this.size.width / 2, this.size.height / 2, 11.dp.toPx(), Brand.navy, 2.4.dp.toPx()) }
            else Words(seat.letter, color = if (empty) Color.White else Brand.blue, style = if (size < 25.dp) plex(12 * cap, 17 * cap, FontWeight.Bold) else plex(14 * cap, 20 * cap, FontWeight.Bold))
        }
    }
}

/** The figure with its name, as one thing to touch and to hear, never smaller than a finger. */
@Composable private fun BoxScope.Touch(s: Sat, u: Dp, open: Boolean, named: Boolean, place: (Float, Float) -> Modifier, onClick: () -> Unit) {
    val ruler = rememberRuler(); val letters = LocalDensity.current.fontScale; val k = 1f / u.value
    val box = remember(s, ruler, letters, u, named) {
        val half = maxOf(52f * s.scale, 24f * k); val foot = s.y + 2f * k; val top = minOf(s.y - (if (s.seat.came) s.tall * 0.92f else 40f * s.scale), foot - 48f * k)
        val plate = if (s.front && !named) null else ruler.plate(s, nameStyle(letters), u)
        if (plate == null) Rect(s.x - half, top, s.x + half, foot) else Rect(minOf(s.x - half, plate.x - plate.wide / 2), minOf(top, plate.top), maxOf(s.x + half, plate.x + plate.wide / 2), maxOf(foot, plate.top + NAME_HIGH * k))
    }
    Box(place(box.left, box.top).size(u * box.width, u * box.height).semantics { contentDescription = s.seat.said(open); traversalIndex = 3.5f }.clickable(remember { MutableInteractionSource() }, null, enabled = s.seat.action != null, role = Role.Button, onClick = onClick))
}
