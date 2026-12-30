package org.alerteqaa.nashie

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonObject
import java.time.LocalDate

/* What the homes read in the server's blocks, in plain functions. Nothing here is drawn, and nothing is guessed: what the blocks do not say is null. */

/** The blocks of a home, each taken once. Whatever no one asked for is left in [rest], to be drawn below as it always was. */
internal class Pack(private val blocks: List<JsonObject>) {
    private val used = BooleanArray(blocks.size)
    private fun take(at: Int): JsonObject? = if (at < 0) null else { used[at] = true; blocks[at] }
    fun one(type: String, where: (JsonObject) -> Boolean = { true }): JsonObject? = take(blocks.indices.firstOrNull { !used[it] && blocks[it].s("type") == type && where(blocks[it]) } ?: -1)
    fun all(type: String, where: (JsonObject) -> Boolean = { true }): List<JsonObject> = generateSequence { one(type, where) }.toList()
    /** A part by its heading, with the block of [type] right after it. */
    fun part(title: String, type: String = "rows"): Part? {
        val at = blocks.indices.firstOrNull { !used[it] && blocks[it].s("type") == "section" && blocks[it].s("title") == title } ?: return null
        val next = blocks.getOrNull(at + 1)?.takeIf { it.s("type") == type && !used[at + 1] } ?: return null
        used[at] = true; used[at + 1] = true
        return Part(blocks[at], next)
    }
    /** A heading that starts with these words, whatever follows it. */
    fun heading(start: String): JsonObject? = one("section") { it.s("title")?.startsWith(start) == true }
    fun rest(): List<JsonObject> = blocks.filterIndexed { i, _ -> !used[i] }
}
internal class Part(val head: JsonObject, val body: JsonObject) { val rows: List<JsonObject> get() = body.a("rows") }

/* ——— Days ——— */
/** «الأحد ٢٧ كانون الأول ٢٠٢٦»: the server's own today. */
fun dayNamed(eyebrow: String?): LocalDate? {
    val words = eyebrow?.trim()?.split(' ')?.filter { it.isNotBlank() } ?: return null
    if (words.size < 4) return null
    val day = numberIn(words[1]) ?: return null; val year = numberIn(words.last()) ?: return null
    val month = MONTHS.indexOf(words.subList(2, words.size - 1).joinToString(" ")) + 1
    return if (month < 1) null else runCatching { LocalDate.of(year, month, day) }.getOrNull()
}
/** The same day without its year, as it is written over the week. */
fun dayLine(eyebrow: String?): String? = eyebrow?.trim()?.let { text -> val last = text.substringAfterLast(' '); if (last.length == 4 && numberIn(last) != null) text.substringBeforeLast(' ') else text }?.takeIf { it.isNotBlank() }
/** How many days on a day is that the server names («اليوم», «الثلاثاء»); null when it names none. */
fun daysOn(name: String?, today: LocalDate): Int? {
    if (name == "اليوم") return 0
    val day = DAYS.entries.firstOrNull { it.value == name }?.key ?: return null
    val on = (day - today.dayOfWeek.value + 7) % 7
    return if (on == 0) 7 else on
}

/** The days he read on, as this phone saw it: a step finished here, «قرأتُه», a report that came, or a challenge to its end. A day without one says nothing. */
object ReadDays {
    var list by mutableStateOf(setOf<String>()); private set
    fun load(context: Context) { list = read(Mine.prefs(context).getString("readDays", null)) }
    fun read(text: String?): Set<String> = (text ?: "").split(',').filter { it.length == 10 }.toSet()
    fun add(context: Context, day: LocalDate = Outside.dayOf(System.currentTimeMillis())) {
        if (day.toString() in list) return
        list = (list + day.toString()).sorted().takeLast(30).toSet()
        Mine.prefs(context).edit().putString("readDays", list.joinToString(",")).apply()
    }
    /** What a student's first screen says of today. The steps already done when it opens are not read from: the server counts the practice of the last days in them. */
    fun saidBy(data: JsonObject): LocalDate? {
        val screen = data.o("screen") ?: return null
        if (roleOf(data.o("shell")) != "student" || screen.s("id") != data.o("shell")?.s("home")) return null
        val blocks = screen.a("blocks")
        val read = blocks.any { it.s("type") == "verdict" } || blocks.any { it.s("type") == "steps" && it.o("secondary")?.b("done") == true }
        return if (read) dayNamed(blocks.firstOrNull { it.s("type") == "hero" }?.s("eyebrow")) else null
    }
}

/* ——— The student ——— */
private val MEETING = Regex("^(حلقت\\S+) اليوم (.+)، مع (.+)$")
/** «حلقتك اليوم في القاعة ١، مع الشيخ فارس»: what it is, and with whom. */
fun meetingIn(text: String?): Pair<String, String>? = text?.let { MEETING.find(it.trim()) }?.let { m -> "${m.groupValues[1]} ${m.groupValues[2]}" to "مع ${m.groupValues[3]}" }
/** The same sentence in its two parts, large and small: «حلقتك اليوم», «في القاعة ١، مع الشيخ فارس». */
fun meetingSplit(text: String?): Pair<String, String>? = text?.trim()?.let { t -> val at = t.indexOf(" اليوم "); if (at < 0) null else t.substring(0, at + 6) to t.substring(at + 7) }
/** «حلقة عاصم · اليوم · الشيخ فارس»: the halaqa, its next day, its teacher. */
class Circle(val name: String, val day: String?, val teacher: String?) { val line: String get() = listOfNotNull(name, teacher).joinToString(" · ") }
fun circleIn(sub: String?): Circle? = sub?.split(" · ")?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }?.let { if (it.size >= 3) Circle(it[0], it[1], it.drop(2).joinToString(" · ")) else Circle(it.joinToString(" · "), null, null) }

/** One line of what is coming: its day, what it is, where it is. */
class Due(val day: String, val what: String, val where: String, val icon: String? = null, val action: JsonObject? = null)
/** The meeting first ([told]: the sky has said it), then the lessons and the activities by their days; what has no day of its own is last. */
fun agendaOf(text: String?, circle: Circle?, girl: Boolean, told: Boolean, rows: List<JsonObject>, today: LocalDate): List<Due> {
    val meeting = if (told) null else meetingIn(text)?.let { Due("اليوم", it.first, it.second) } ?: text?.takeIf { it.isNotBlank() }?.let { Due("اليوم", it, "") }
        ?: circle?.day?.let { Due(it, if (girl) "حلقتكِ" else "حلقتك", circle?.teacher?.let { t -> "مع $t" } ?: "") }
    return listOfNotNull(meeting) + rows.map { Due(it.s("trailing") ?: "", it.s("title") ?: "", it.s("sub") ?: "", it.s("icon"), it.o("action")) }.sortedBy { daysOn(it.day, today) ?: 99 }
}
/** What stands on each bead of the week, three days on: the halaqa on its day, a flag where there is an activity. */
fun weekMarks(meets: Set<String>, activities: List<JsonObject>, today: LocalDate): Map<Int, String> {
    val halaqa = meets.mapNotNull { daysOn(it, today) }; val flags = activities.mapNotNull { daysOn(it.s("trailing"), today) }
    return (0..3).mapNotNull { on -> if (on in halaqa) on to "halaqa" else if (on in flags) on to "flag" else null }.toMap()
}
/** The seven beads as one sentence. */
fun weekSaid(read: List<Int>, marks: Map<Int, String>, today: LocalDate, girl: Boolean): String {
    fun name(on: Int) = if (on == 0) "اليوم" else DAYS.getValue(today.plusDays(on.toLong()).dayOfWeek.value)
    fun all(list: List<Int>) = list.joinToString(" و") { name(it) }
    val meets = marks.filterValues { it == "halaqa" }.keys.sorted(); val flags = marks.filterValues { it == "flag" }.keys.sorted()
    return listOfNotNull(if (read.isEmpty()) null else (if (girl) "قرأتِ " else "قرأتَ ") + all(read.sorted()), if (meets.isEmpty()) null else (if (girl) "حلقتكِ " else "حلقتك ") + all(meets), if (flags.isEmpty()) null else "نشاطٌ " + all(flags)).joinToString(". ").ifEmpty { "هذا الأسبوع" }
}

/* ——— Passages by their names ——— */
/** «الكهف ٥٤–٦١», «نوح ٢٨ – الجن ٢», «سورة الناس»: the ayahs a portion's name stands for; null when it is no passage of the mushaf, as a matn is. */
fun passageIn(name: String?): IntRange? {
    fun surah(text: String): Int = SURAHS.indexOf(text.trim().removePrefix("سورة ").trim()) + 1
    fun end(text: String): Pair<Int, Int?>? {
        val t = text.trim(); val number = numberIn(t.substringAfterLast(' ', ""))
        val s = surah(if (number == null) t else t.substringBeforeLast(' '))
        return if (s == 0 || number != null && number !in 1..AYAH_COUNTS[s - 1]) null else s to number
    }
    val ends = (name ?: return null).split(" – ")
    if (ends.size > 2) return null
    val first = ends[0].trim(); val tail = first.substringAfterLast(' ', "")
    if (ends.size == 1 && '–' in tail) {
        val s = surah(first.substringBeforeLast(' ')); if (s == 0) return null
        return ayahsIn(s, numberIn(tail.substringBefore('–')), numberIn(tail.substringAfter('–')))?.let { s * 1000 + it.first..s * 1000 + it.last }
    }
    val a = end(first) ?: return null
    if (ends.size == 1) return if (a.second == null) a.first * 1000 + 1..a.first * 1000 + AYAH_COUNTS[a.first - 1] else a.first * 1000 + a.second!!..a.first * 1000 + a.second!!
    val b = end(ends[1]) ?: return null
    val from = a.first * 1000 + (a.second ?: 1); val to = b.first * 1000 + (b.second ?: AYAH_COUNTS[b.first - 1])
    return if (from <= to) from..to else null
}

/* ——— The parent ——— */
/** A son or a daughter, by the first thing that tells; null when nothing does. */
fun daughterIn(kid: JsonObject?, leave: JsonObject?, need: JsonObject?): Boolean? {
    if (kid?.has("girl") == true) return kid.b("girl")
    val words = leave?.s("sub") ?: ""
    if ("تحضر" in words) return true
    if ("يحضر" in words) return false
    val target = need?.o("action")?.o("action")?.o("target")
    return if (target?.has("girl") == true) target.b("girl") else null
}
/** The one sentence of the day; [bold] is the mark in it, and [ofAbsence] says that it is the absence that waits for its reason. */
class Sentence(val text: String, val bold: String? = null, val ofAbsence: Boolean = false)
fun sentenceOf(stats: JsonObject?, verdict: JsonObject?, absence: JsonObject?, girl: Boolean): Sentence {
    val items = stats?.a("items") ?: emptyList()
    val came = items.firstOrNull { it.s("label") == "الحضور" }?.s("value") ?: return Sentence("لا لقاء اليوم.")
    fun g(his: String, hers: String) = if (girl) hers else his
    return when (came) {
        "حضر", "حضرت" -> {
            val said = verdict?.s("title")?.split(" · ")?.joinToString("، ")?.takeIf { it.isNotBlank() }; val mark = verdict?.s("big")
            if (said == null) Sentence(g("حضر اليوم، وتقريره لم يصل بعد.", "حضرت اليوم، وتقريرها لم يصل بعد."))
            // Without the mark the second figure is a count of slips, and is never told as a mark.
            else if (mark != null) Sentence(g("حضر اليوم، ودرجته ", "حضرت اليوم، ودرجتها ") + "$mark: $said.", mark)
            else Sentence(g("حضر اليوم. ", "حضرت اليوم. ") + "$said.")
        }
        "غاب", "غابت" -> if (absence != null) Sentence("${absence.s("title") ?: ""}. ${absence.s("text") ?: ""}".trim(), ofAbsence = true) else Sentence(g("غاب اليوم.", "غابت اليوم."))
        "مستأذن" -> Sentence("مستأذنٌ اليوم.")
        "مستأذنة" -> Sentence("مستأذنةٌ اليوم.")
        "لم يُسجّل الحضور بعد" -> Sentence(g("لم يُسجَّل حضوره اليوم بعد.", "لم يُسجَّل حضورها اليوم بعد."))
        else -> Sentence(came.trim().removeSuffix(".") + ".")
    }
}
/** Where the application stands: the stage it is in, with its line. */
fun stageSaid(stages: JsonObject?, closed: String?): Sentence {
    val now = stages?.a("items")?.firstOrNull { it.s("state") == "now" }
    return Sentence(if (now == null) closed ?: "" else listOfNotNull(now.s("label"), now.s("text")).joinToString(": "))
}
/** The teacher's last word about this child, from the family's notices: what was said, and when. */
fun wordIn(alerts: JsonObject?, name: String?): Pair<String, String>? {
    if (name.isNullOrBlank()) return null
    val row = alerts?.a("blocks")?.filter { it.s("type") == "rows" }?.flatMap { it.a("rows") }?.firstOrNull { it.s("id")?.startsWith("msg-") == true && it.s("title")?.endsWith(" $name") == true } ?: return null
    return row.s("sub")?.takeIf { it.isNotBlank() }?.let { it to (row.s("trailing") ?: "") }
}
/** The last days of the notebook, the oldest first and the newest beside today; and today's own row when it has one. */
class Meetings(val before: List<JsonObject>, val today: JsonObject?)
fun meetingsIn(notebook: JsonObject?, today: LocalDate?, most: Int = 5): Meetings {
    val days = notebook?.a("blocks")?.filter { it.s("type") == "rows" }?.flatMap { it.a("rows") }?.filter { it.s("id")?.matches(DATE) == true }?.sortedByDescending { it.s("id") } ?: emptyList()
    return Meetings(days.filter { it.s("id") != today?.toString() }.take(most.coerceAtLeast(0)).reversed(), days.firstOrNull { it.s("id") == today?.toString() })
}
private val DATE = Regex("\\d{4}-\\d{2}-\\d{2}")

/* ——— The teacher and the administration ——— */
/** The roll as it will be once what was just touched is taken: shown at once, and the server's own answer replaces it. */
fun touchedRoll(rows: List<JsonObject>, touched: Map<String, String>): List<JsonObject> = if (touched.isEmpty()) rows else rows.map { row ->
    val word = touched[row.s("id") ?: ""] ?: return@map row
    row.deepCopy().also { copy -> copy.a("segments").forEach { choice -> choice.addProperty("selected", choice.s("label") == word && !choice.b("selected")) } }
}
fun waitingSaid(n: Int): String = counted(n, "طلبٌ واحدٌ", "طلبان", "طلباتٍ", "طلباً") + " بانتظاركم"
/** «٣/١٠»: how many places are taken, and of how many. */
fun placesIn(text: String?): Pair<Int, Int>? { val parts = text?.split('/') ?: return null; return if (parts.size != 2) null else (numberIn(parts[0]) ?: return null) to (numberIn(parts[1]) ?: return null) }
