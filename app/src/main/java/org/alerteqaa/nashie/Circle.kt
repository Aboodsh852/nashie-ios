package org.alerteqaa.nashie

import com.google.gson.JsonObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * Who sits in the halaqa and where: read from the sitting's own list, and placed round the rug. Nothing here is drawn;
 * the drawing is in Seats.kt.
 */
/** AWAY: asked leave for today, and no mark was put on them yet. */
enum class Place { WAITING, PRESENT, LATE, ABSENT, AWAY, HEARD }
data class Seat(val id: String, val name: String, val letter: String, val girl: Boolean, val place: Place, val me: Boolean = false, val mark: String? = null, val action: JsonObject? = null) {
    /** Sitting there now: a figure and not a cushion. */
    val came: Boolean get() = place == Place.PRESENT || place == Place.LATE || place == Place.HEARD
}

/** Whether a row carries the three choices of the attendance. */
fun attends(row: JsonObject): Boolean = row.a("segments").any { it.o("action")?.s("name") == "setAttendance" }
/**
 * The seats of a sitting read from its own list: attendance from the choice on the row, a recitation from its mark, and
 * whoever is on leave today from [away]. A closed sitting, or the next one, has no choices: only a mark says something then.
 * Null when the rows are not of students.
 */
fun seatsOf(rows: List<JsonObject>, away: Set<String> = emptySet()): List<Seat>? {
    if (rows.isEmpty() || rows.any { it.o("avatar") == null }) return null
    return rows.map { row ->
        val id = row.s("id") ?: ""; val mark = row.s("trailing")
        val word = if (attends(row)) row.a("segments").firstOrNull { it.b("selected") }?.s("label") else null
        val place = when { mark != null -> Place.HEARD; word == "حاضر" -> Place.PRESENT; word == "متأخّر" -> Place.LATE; word == "غائب" -> Place.ABSENT; id in away -> Place.AWAY; else -> Place.WAITING }
        Seat(id, row.s("title") ?: "", letterOf(row.s("title") ?: "").ifEmpty { row.o("avatar")!!.s("letter") ?: "" }, row.o("avatar")!!.b("girl"), place, mark = mark, action = row.o("action"))
    }
}
/** Girls or boys, by most of them; null when there is no one to tell: it is never guessed. */
fun girlsIn(seats: List<Seat>): Boolean? = if (seats.isEmpty()) null else seats.count { it.girl } * 2 > seats.size

/** Where a name stands by its figure: under it, over its head, on the side of the rug's middle with a small point towards its owner, or nowhere. */
enum class Tag { UNDER, OVER, INNER, NONE }
/** A seat on the rug, in the units of the drawing from the rug's middle: which figure sits there and how large. [clear]: how near the middle its name may come; past that it would lie on a neighbour or on the teacher. */
class Sat(val seat: Seat, val piece: Char, val x: Float, val y: Float, val scale: Float, val tag: Tag, val front: Boolean = false, val clear: Float = 0f) { val tall: Float get() = (TALL[piece] ?: 148f) * scale }
private val TALL = mapOf('a' to 134f, 'b' to 134f, 'c' to 141f, 'd' to 141f, 'e' to 148f, 'f' to 148f, 'g' to 148f, 'h' to 148f, 'm' to 155f)
/** The angle each figure was drawn for, on the left side and on the right. */
private val DRAWN = listOf(Triple(34.0, 'a', 'b'), Triple(68.0, 'c', 'd'), Triple(105.0, 'e', 'f'), Triple(143.0, 'g', 'h'))
/** Past five on a side the figures would be too small to be anyone: they become beads on the rug's rim. */
const val MOST_FIGURES = 10
/** The place before the teacher. */
const val FRONT_Y = 149f

/** Where [n] sit on one side, from the head of the circle to its foot. Two and four are parted a little unevenly, so that no name and no head lies on the one behind it. */
fun spread(n: Int): List<Double> = when (n) { 0 -> emptyList(); 1 -> listOf(96.0); 2 -> listOf(54.0, 132.0); 4 -> listOf(34.0, 67.0, 111.0, 143.0); else -> List(n) { 34.0 + it * 109.0 / (n - 1) } }
/**
 * One to the right and one to the left, in the order of the rows. Each keeps their own side whoever comes to the front, so that
 * the halaqa does not change places at every turn: one alone crosses over, and only where a side would be left the shorter.
 */
fun sidesOf(seats: List<Seat>, front: String?): List<List<Seat>> {
    val all = seats.withIndex().filter { it.value.id != front }
    val right = all.filter { it.index % 2 == 0 }.toMutableList(); val left = all.filter { it.index % 2 == 1 }.toMutableList(); val wanted = (all.size + 1) / 2
    while (right.size > wanted) left += right.removeAt(right.lastIndex)
    while (right.size < wanted && left.isNotEmpty()) right += left.removeAt(left.lastIndex)
    return listOf(right, left).map { side -> side.sortedBy { it.index }.map { it.value } }
}
/** Everyone in their places; whoever is in [front] faces the teacher. The farthest is first, as they are drawn. */
fun seated(seats: List<Seat>, front: String?): List<Sat> {
    val before = seats.firstOrNull { it.id == front }; val sides = sidesOf(seats, front)
    val scale = when (maxOf(sides[0].size, sides[1].size)) { 0, 1 -> 1f; 2, 3 -> 0.88f; 4 -> 0.76f; else -> 0.66f }
    val out = ArrayList<Sat>()
    sides.forEachIndexed { side, list ->
        val right = side == 0; val angles = spread(list.size)
        list.forEachIndexed { i, seat ->
            val t = angles[i] * PI / 180; val near = DRAWN.minByOrNull { abs(it.first - angles[i]) }!!
            // With four and more on a side a name under every head would cover the one below: the two by the teacher have theirs over their heads, the two at the foot under their feet, and a fifth between them beside him.
            val tag = if (list.size <= 3 || i >= list.size - 2) Tag.UNDER else if (i < 2) Tag.OVER else Tag.INNER
            val clear = if (tag == Tag.OVER) (if (i == 0) 92f else 190f) else if (list.size > 3 && i == list.size - 2) 188f else if (list.size == 3 && i == 0) 104f else 0f
            out += Sat(seat, if (right) near.third else near.second, 6.5f + (if (right) 1 else -1) * (236 * sin(t)).toFloat(), -1f - (148 * cos(t)).toFloat(), scale, tag, clear = clear)
        }
    }
    if (before != null) out += Sat(before, 'm', 0f, FRONT_Y, 0.92f, Tag.UNDER, front = true)
    return out.sortedBy { it.y }
}
/** Where a name lies among the figures: its middle from side to side, its upper edge, and how wide it is, all in the drawing's units. */
class Plate(val x: Float, val top: Float, val wide: Float)
/** A name is written in points and the rug is drawn in units, [k] of them to a point: how wide a name of [points] is among the figures changes with the rug. */
fun plateOf(s: Sat, points: Float, k: Float): Plate {
    val wide = points * k; val side = if (s.x < 0f) -1f else 1f; val here = s.seat.came
    if (s.front) return Plate(s.x, s.y + 6f, wide)
    if (s.tag == Tag.INNER) return Plate(side * (abs(s.x) - (if (here) 58f else 70f) * s.scale - 5f * k - wide / 2), if (here) s.y - 60f else s.y - 16f - 10f * k, wide)
    // With no one on it yet the name stands right over the cushion, and not where a head would be.
    val top = if (s.tag != Tag.OVER) s.y else if (here) s.y - s.tall - 3f - NAME_HIGH * k else s.y - 18f - 24f * s.scale - NAME_HIGH * k
    val away = if (s.clear > 0f) maxOf(abs(s.x), s.clear + wide / 2) else abs(s.x)
    // Nor past the screen's edge, which is a little further out than the rug's.
    return Plate(side * away.coerceIn(0f, (342f - wide / 2).coerceAtLeast(0f)), top, wide)
}
/** How high a name's plate is, in points, whatever the size of the letters. */
const val NAME_HIGH = 20f
/** How wide the words in the middle may be between these two heights, in points: up to the names beside them and no further. */
fun middleRoom(plates: List<Plate>, low: Float, high: Float, k: Float, most: Float): Float =
    plates.filter { it.top + NAME_HIGH * k > low && it.top < high }.fold(most) { free, plate -> minOf(free, 2 * ((abs(plate.x) - plate.wide / 2) / k - 7f)) }.coerceAtLeast(60f)

/** The places of [n] beads on the rug's rim, at even steps along the rim itself and not of the angle, from its head round to its head again. */
fun rim(n: Int): List<Pair<Float, Float>> {
    val steps = (64..656).map { it / 2.0 * PI / 180 }.map { a -> 306 * sin(a) to -186 * cos(a) }
    val far = DoubleArray(steps.size); for (i in 1 until steps.size) far[i] = far[i - 1] + hypot(steps[i].first - steps[i - 1].first, steps[i].second - steps[i - 1].second)
    return (0 until n).map { i -> val want = far.last() * (i + 0.5) / n; steps[far.indexOfFirst { it >= want }].let { it.first.toFloat() to it.second.toFloat() } }
}

/* ——— The roll in words ——— */
private val MEN = listOf("واحد", "اثنين", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة", "عشرة")
private val WOMEN = listOf("واحدة", "اثنتين", "ثلاث", "أربع", "خمس", "ستّ", "سبع", "ثمانٍ", "تسع", "عشر")
/** «حضر اثنان من ٣، ولم يُسمَّع لأحدٍ بعد», «حضر ٧ من ٩، وسُمّع لثلاثة». */
fun rollSaid(seats: List<Seat>): String {
    val girls = girlsIn(seats) == true; val of = seats.size.ar()
    if (seats.all { it.place == Place.WAITING || it.place == Place.AWAY }) return "لم يُسجَّل الحضور بعد"
    val came = seats.count { it.came }; val heard = seats.count { it.place == Place.HEARD }
    val first = when (came) {
        0 -> if (girls) "لم تحضر واحدةٌ بعد" else "لم يحضر أحدٌ بعد"
        1 -> if (girls) "حضرت واحدةٌ من $of" else "حضر واحدٌ من $of"
        2 -> if (girls) "حضرت اثنتان من $of" else "حضر اثنان من $of"
        else -> (if (girls) "حضرت " else "حضر ") + came.ar() + " من $of"
    }
    if (came == 0) return first
    val then = if (heard == 0) (if (girls) "ولم يُسمَّع لواحدةٍ بعد" else "ولم يُسمَّع لأحدٍ بعد") else "وسُمّع ل" + ((if (girls) WOMEN else MEN).getOrNull(heard - 1) ?: ("ـ" + heard.ar()))
    return "$first، $then"
}
/** A place as it is said aloud: «بشر، حاضر», «كريم، لم يحضر بعد», «سالم، سُمّع له، ٩٥». */
fun Seat.said(open: Boolean): String = name + when (place) {
    Place.HEARD -> (if (girl) "، سُمّع لها" else "، سُمّع له") + (mark?.let { "، $it" } ?: "")
    Place.PRESENT -> if (girl) "، حاضرة" else "، حاضر"
    Place.LATE -> if (girl) "، متأخّرة" else "، متأخّر"
    Place.ABSENT -> if (girl) "، غائبة" else "، غائب"
    Place.AWAY -> if (girl) "، مستأذنة" else "، مستأذن"
    Place.WAITING -> if (!open) "" else if (girl) "، لم تحضر بعد" else "، لم يحضر بعد"
}
