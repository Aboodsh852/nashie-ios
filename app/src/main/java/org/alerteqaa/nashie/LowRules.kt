package org.alerteqaa.nashie

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/*
 * «سماءٌ خفيضة»: how the sky of an inner screen is made from the server's own blocks (docs: inner/SPEC.md §3). Plain
 * reckoning, nothing drawn. The rules are walked once, in their order; what a rule takes for the sky is not drawn again on the
 * page, and everything else is left on it. A number is never said that is not in the answer, and a noun that is not known
 * here says nothing: a wrong sentence is worse than none. The iPhone keeps these rules word for word (inner/TABLE.md).
 */

/** How high the sky is, by what it holds: the garden's own scene; something that lives; words; the name alone; none at all. */
internal enum class Form { GARDEN, LIVING, SAID, QUIET, NONE }

/** What stands on the hill or is counted over it: one kind only, and every part of it stands for something in the answer. */
internal sealed class Life {
    /** A tree for each juz kept, and the next one growing with the [part] of it that is held. */
    class Trees(val whole: Int, val part: Float) : Life()
    class Mates(val list: List<Mate>, val girls: Boolean) : Life()
    class Beads(val of: Int, val on: Int) : Life()
    /** The stages of an application, each done, now or next. */
    class Steps(val items: List<JsonObject>) : Life()
    /** Where the applications stand, how many at each. [all]: the choice that shows every one of them. */
    class Stations(val key: String, val list: List<JsonObject>, val chosen: String?, val all: String?) : Life()
    /** The prices, the lowest first, and how far the fruits reach among them. */
    class Prices(val list: List<Int>, val wallet: Int) : Life()
    /** Whoever the account is of. */
    class Self(val name: String, val text: String?) : Life()
}
internal class Mate(val name: String, val needs: Boolean, val action: JsonObject?)
/** One deed, by its word: on the seam, under it, or among the quiet words at the end. [faint]: it refuses or takes away. */
internal class Deed(val label: String, val icon: String?, val action: JsonObject?, val faint: Boolean = false)

/**
 * [say]: the one large line, or [switch] in its place; [line]: under it. [great]: the large line is a mark, and is written larger.
 * [pill]: at the bar's end. [seam]: the green button; [under]: what goes with it, under it. [page]: the blocks that are left;
 * [ends]: the quiet words at the page's very end.
 */
internal class Low(
    val form: Form, val name: String, val say: String? = null, val line: String? = null, val switch: List<Way> = emptyList(), val great: Boolean = false,
    val life: Life? = null, val pill: Deed? = null, val seam: Deed? = null, val under: List<Deed> = emptyList(), val page: List<JsonObject> = emptyList(), val ends: List<Deed> = emptyList(),
    /** What he may spend, on the market. */
    val wallet: Int? = null,
)
/** One choice of a switch. */
internal class Way(val id: String, val label: String, val badge: Int, val on: Boolean, val action: JsonObject)

/* ——— Numbers and nouns, as a sentence says them ——— */
private val HIS = listOf("ثلاثة", "أربعة", "خمسة", "ستّة", "سبعة", "ثمانية", "تسعة", "عشرة")
private val HERS = listOf("ثلاث", "أربع", "خمس", "ستّ", "سبع", "ثماني", "تسع", "عشر")
private val TEENS = listOf("أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستّة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر")
private val UNITS = listOf("الأوّل", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر")
/** «الخامس», «الحادي عشر», «الثاني والعشرون»: the juz of that place, up to the thirtieth. */
internal fun placeOf(n: Int): String = when {
    n in 1..10 -> UNITS[n - 1]; n == 11 -> "الحادي عشر"; n in 12..19 -> UNITS[n - 11] + " عشر"; n == 20 -> "العشرون"; n == 21 -> "الحادي والعشرون"; n in 22..29 -> UNITS[n - 21] + " والعشرون"; n == 30 -> "الثلاثون"; else -> n.ar()
}
/** «السادسة» of stages; and how many there are of them, «من سبع». */
private fun stageOf(n: Int): String = when (n) { 1 -> "الأولى"; in 2..10 -> UNITS[n - 1] + "ة"; else -> n.ar() }
private fun ofHers(n: Int): String = when (n) { 1 -> "واحدة"; 2 -> "اثنتين"; 8 -> "ثمانٍ"; in 3..10 -> HERS[n - 3]; else -> n.ar() }
/** «تكفي ثلاثاً». */
private fun reaches(n: Int): String = when (n) { 1 -> "واحدةً"; 2 -> "اثنتين"; 8 -> "ثمانياً"; in 3..10 -> HERS[n - 3] + "اً"; else -> n.ar() }
/** «ثلاثةٌ يحتاجون», «وأربعةٌ في الطريق»: the number itself is who. */
private fun these(n: Int, her: Boolean): String = when (n) { 1 -> if (her) "واحدةٌ" else "واحدٌ"; 2 -> if (her) "اثنتان" else "اثنان"; 8 -> if (her) "ثمانٍ" else "ثمانيةٌ"; in 3..10 -> (if (her) HERS else HIS)[n - 3] + "ٌ"; else -> n.ar() }

/** A noun as it is counted. [few]: three to ten, with nothing after it; [fewOn]: when the sentence goes on; [many]: eleven and above; [bare]: after a whole hundred. */
internal class Noun(val one: String, val two: String, val few: String, val fewOn: String, val many: String, val bare: String, val her: Boolean)
private val JUZ = Noun("جزءٌ واحد", "جزءان", "أجزاء", "أجزاءٍ", "جزءاً", "جزء", false)
private val MEDAL = Noun("وسامٌ واحد", "وسامان", "أوسمة", "أوسمةٍ", "وساماً", "وسام", false)
private val REQUEST = Noun("طلبٌ واحد", "طلبان", "طلبات", "طلباتٍ", "طلباً", "طلب", false)
private val PLAN = Noun("مقرّرٌ واحد", "مقرّران", "مقرّرات", "مقرّراتٍ", "مقرّراً", "مقرّر", false)
private val ACTIVITY = Noun("نشاطٌ واحد", "نشاطان", "أنشطة", "أنشطةٍ", "نشاطاً", "نشاط", false)
private val HALAQA = Noun("حلقةٌ واحدة", "حلقتان", "حلقات", "حلقاتٍ", "حلقةً", "حلقة", true)
private val ACCOUNT = Noun("حسابٌ واحد", "حسابان", "حسابات", "حساباتٍ", "حساباً", "حساب", false)
private val BOY = Noun("طالبٌ واحد", "طالبان", "طلاب", "طلابٍ", "طالباً", "طالب", false)
private val GIRL = Noun("طالبةٌ واحدة", "طالبتان", "طالبات", "طالباتٍ", "طالبةً", "طالبة", true)
private val INTERVIEW = Noun("مقابلةٌ واحدة", "مقابلتان", "مقابلات", "مقابلاتٍ", "مقابلةً", "مقابلة", true)
private val DATE = Noun("موعدٌ واحد", "موعدان", "مواعيد", "مواعيد", "موعداً", "موعد", false)
private val LESSON = Noun("درسٌ واحد", "درسان", "دروس", "دروسٍ", "درساً", "درس", false)
private val WORD = Noun("كلمةٌ واحدة", "كلمتان", "كلمات", "كلماتٍ", "كلمةً", "كلمة", true)
/** «أربعة أجزاءٍ», «٢٤ طلباً»: up to ten in words, above it in figures. [on]: the sentence goes on after it. */
internal fun said(n: Int, noun: Noun, on: Boolean = false): String = when {
    n == 1 -> if (on) noun.one + "ٌ" else noun.one; n == 2 -> noun.two
    n in 3..10 -> "${(if (noun.her) HERS else HIS)[n - 3]} ${if (on) noun.fewOn else noun.few}"
    n % 100 in 3..10 -> "${n.ar()} ${if (on) noun.fewOn else noun.few}"
    n % 100 in 0..2 -> "${n.ar()} ${noun.bare}"
    else -> "${n.ar()} ${noun.many}"
}
/** What agrees with it: of one, of two, of three to ten, of eleven and above. */
private fun agree(n: Int, one: String, two: String, few: String, many: String) = nounOf(n, one, two, few, many)

/* ——— What a list is of ——— */
/** The server cuts its long lists at these: as many as that may be more, and are not counted. */
private val CUT = setOf(40, 60, 100, 400)
private const val NEEDS_CUT = 5
private fun List<JsonObject>.faces() = isNotEmpty() && all { it.o("avatar") != null }
private fun List<JsonObject>.ladies() = faces() && all { it.o("avatar")!!.b("girl") }
private fun List<JsonObject>.icons(vararg names: String) = isNotEmpty() && all { it.s("icon") in names }
private fun listed(root: String, rows: List<JsonObject>): Noun? = when {
    rows.size in CUT -> null
    root == "students" || root == "section" -> if (!rows.faces()) null else if (rows.ladies()) GIRL else BOY
    root == "slots" -> if (rows.icons("calendar")) DATE else null
    root == "words" -> WORD
    rows.icons("activity") -> ACTIVITY
    rows.icons("lesson", "play") -> LESSON
    rows.icons("halaqa") -> HALAQA
    else -> null
}
private val COUNTED = mapOf("الحسابات" to ACCOUNT, "الطلاب" to BOY, "الطلبات" to REQUEST, "طلبات" to REQUEST, "الحلقات" to HALAQA)

/* ——— Small readings of the blocks ——— */
private fun type(b: JsonObject?) = b?.s("type")
private fun block(type: String, fill: JsonObject.() -> Unit) = JsonObject().apply { addProperty("type", type); fill() }
private fun rowsBlock(rows: List<JsonObject>) = block("rows") { add("rows", array(rows)) }
private fun array(of: List<JsonObject>) = JsonArray().apply { of.forEach { add(it) } }
private fun fact(title: String, value: String, green: Boolean = false) = JsonObject().apply { addProperty("id", title); addProperty("title", title); addProperty("trailing", value); if (green) addProperty("tone", "green") }
private fun param(key: String, value: String) = JsonObject().apply { addProperty("type", "param"); addProperty("key", key); addProperty("value", value) }
private fun JsonObject.deed(faint: Boolean = false) = Deed(s("label") ?: "", s("icon"), o("action"), faint)
/** As the server rounds it, so that the garden and the file say the same. */
private fun hundredth(share: Double): Int = Math.round(share * 100).toInt().coerceIn(0, 100)
private fun percent(share: Double) = "${hundredth(share).ar()}٪"
/** What takes something back or away: it is offered quietly. */
internal val TAKES_AWAY = setOf("إلغاء", "ألغِ", "أغلقه", "أخرِجه", "أخرِجها", "احذف", "حذف")
internal fun refuses(item: JsonObject) = item.s("style") == "danger" || (item.s("label") ?: "").substringBefore(' ') in TAKES_AWAY || item.o("action")?.o("confirm")?.b("destructive") == true
/** «أجزاء»، «لقاءاتٌ متتالية»: how the figures of a list are said under a name. */
internal fun standingSaid(sub: String?): String? {
    val parts = sub?.split(" · ") ?: return null
    val juz = parts.getOrNull(0)?.takeIf { it.endsWith(" جزء") }?.let { numberIn(it.removeSuffix(" جزء")) }; val run = parts.getOrNull(1)?.takeIf { it.startsWith("السلسلة ") }?.let { numberIn(it.removePrefix("السلسلة ")) }
    if (parts.size != 2 || juz == null || run == null) return sub
    return (if (juz == 0) "لا جزء بعد" else counted(juz, "جزءٌ واحد", "جزءان", "أجزاء", "جزءاً")) + if (run == 0) "" else " · " + if (run == 1) "لقاءٌ واحدٌ متّصل" else counted(run, "", "لقاءان متتاليان", "لقاءاتٍ متتالية", "لقاءً متتالياً")
}
/** The label under a figure, where the server's own is a word of the trade. */
internal fun labelSaid(label: String, value: Int?): String = when (label) { "المتوسط" -> "المتوسّط"; "السلسلة" -> agree(value ?: 3, "لقاءٌ متّصل", "لقاءان متتاليان", "لقاءاتٌ متتالية", "لقاءً متتالياً"); else -> label }

private val JOINED = setOf("عبد", "أبو", "أم", "ابن")
private val JOINS = setOf("الدين", "الله", "الرحمن", "الإسلام", "الحق", "الهدى", "الزهراء")
/** The name one is called by, whole: «عبد الرحمن» and «سيف الدين» are one name each, and «عبد» alone is no one's. */
internal fun calledName(full: String): String { val words = full.split(' ').filter { it.isNotBlank() }; return if (words.size > 1 && (words[0] in JOINED || words[1] in JOINS)) "${words[0]} ${words[1]}" else words.firstOrNull() ?: "" }

/** A choice just touched is the chosen one at once, before the answer that goes with it has come. */
internal fun chosenBy(blocks: List<JsonObject>, params: Map<String, String>): List<JsonObject> = if (params.isEmpty()) blocks else blocks.map { b ->
    val key = b.s("key"); val want = if (type(b) == "filter") params[key ?: ""] else if (type(b) == "kids") params["student"] else null
    if (want == null) b else if (type(b) == "filter") { if (b.s("value") == want || b.a("options").none { it.s("value") == want }) b else b.deepCopy().apply { addProperty("value", want) } }
    else if (b.a("items").none { it.s("id") == want } || b.a("items").any { it.s("id") == want && it.b("selected") }) b else b.deepCopy().also { copy -> copy.a("items").forEach { it.addProperty("selected", it.s("id") == want) } }
}

/* ——— The rules, in their order ——— */
/** A row of the page is kept or taken as the walk goes. */
private class Walk(blocks: List<JsonObject>) {
    val left = blocks.toMutableList()
    fun first(type: String): JsonObject? = left.firstOrNull { type(it) == type }
    fun take(b: JsonObject?) { if (b != null) { val at = left.indexOfFirst { it === b }; if (at >= 0) left.removeAt(at) } }
    fun put(old: JsonObject, new: JsonObject) { val at = left.indexOfFirst { it === old }; if (at >= 0) left[at] = new }
    fun after(b: JsonObject?): JsonObject? = left.indexOfFirst { it === b }.let { if (it < 0) null else left.getOrNull(it + 1) }
    fun before(b: JsonObject?): JsonObject? = left.indexOfFirst { it === b }.let { if (it < 1) null else left[it - 1] }
}
private val STILL = setOf("settings", "more", "reports", "titles")

/** The sky of a screen, and what is left for its page. [id] is the route's own, with whatever follows its stroke; [blocks] are as [drawn] gives them. */
internal fun lowOf(id: String, title: String, blocks: List<JsonObject>, shell: JsonObject?, native: Boolean = false): Low {
    val root = id.substringBefore('/'); val girl = shell?.b("girl") == true
    // 1. The mushaf is its own screen; a conversation and what is set once say their name alone.
    if (native) return Low(Form.NONE, title)
    if (blocks.any { type(it) == "chat" }) return Low(Form.QUIET, title, page = blocks.filter { type(it) != "buttons" })
    // Nothing was sent for this screen: it is said, for a bare page would look broken.
    if (blocks.isEmpty()) return Low(Form.SAID, title, "لا شيء هنا بعد")
    if (blocks.any { type(it) == "garden" }) return gardenLow(title, blocks)
    if (root == "account") return accountLow(title, blocks)

    val walk = Walk(blocks); val left = walk.left
    var say: String? = null; var line: String? = null; var great = false; var life: Life? = null; var pill: Deed? = null; var seam: Deed? = null; var name = title
    val under = mutableListOf<Deed>(); val ends = mutableListOf<Deed>(); var switch = emptyList<Way>()

    // The fruits of the market stand in its bar.
    val purse = walk.first("stats")?.takeIf { b -> b.a("items").singleOrNull()?.s("label")?.startsWith("ثمار") == true }
    val wallet = purse?.a("items")?.get(0)?.s("value")?.let(::numberIn)
    if (wallet != null) { pill = Deed(if (wallet == 0) "لا ثمار بعد" else counted(wallet, "ثمرةٌ واحدة", "ثمرتان", "ثمرات", "ثمرة"), null, null); walk.take(purse) }

    // 2 and 4. The children, or a filter among the first two: the switch; with a number on three of its choices or more, the stations.
    val kids = left.take(2).firstOrNull { type(it) == "kids" }
    if (kids != null) { switch = kids.a("items").map { Way(it.s("id") ?: "", it.s("name") ?: "", 0, it.b("selected"), it.o("action") ?: JsonObject()) }; walk.take(kids) }
    val filter = if (kids == null) left.take(2).firstOrNull { type(it) == "filter" } else null
    if (filter != null) {
        val options = filter.a("options"); val key = filter.s("key") ?: ""; val at = filter.s("value")
        if (options.count { it.has("badge") } >= 3) {
            val all = options.firstOrNull { it.s("value") == "all" }; val stand = options.filter { it.has("badge") && it !== all }; val rest = options.filter { !it.has("badge") && it !== all }
            life = Life.Stations(key, stand, at, all?.s("value"))
            val shut = rest.firstOrNull { it.s("value") == at }; val total = all?.i("badge")
            say = when { shut != null -> if (shut.s("label") == "مغلقة") "طلباتٌ مغلقة" else shut.s("label"); root != "applications" || total == null -> null; total == 0 -> "لا طلبات في الطريق"; else -> "${said(total, REQUEST, true)} في الطريق" }
            rest.filter { it !== shut }.forEach { ends += Deed(if (it.s("label") == "مغلقة") "الطلبات المغلقة" else it.s("label") ?: "", null, param(key, it.s("value") ?: "")) }
            if (shut != null && all != null) ends += Deed("كلّ ما في الطريق", null, param(key, all.s("value") ?: ""))
        } else switch = options.map { o -> Way(o.s("value") ?: "", o.s("label") ?: "", o.i("badge") ?: 0, o.s("value") == at, param(key, o.s("value") ?: "")) }
        walk.take(filter)
    }
    val stationed = life is Life.Stations
    /** The sentence goes to the large line, or under it when the large line is a switch or the stations' own. */
    fun tell(large: String, small: String? = null, tie: String = "، ") { if (switch.isEmpty() && !stationed) { say = large; line = small } else if (switch.isNotEmpty()) line = listOfNotNull(large, small).joinToString(tie) }

    val stages = walk.first("stages"); val head = left.firstOrNull(); val stats = walk.first("stats")
    val lone = left.singleOrNull { type(it) != "buttons" }?.takeIf { type(it) == "empty" }
    when {
        // Nothing yet: what there is not is the sentence, and what is said of it stays on the page.
        lone != null -> { if (stationed) { if (say == null) say = lone.s("title") else line = lone.s("title") } else tell(lone.s("title") ?: ""); walk.put(lone, lone.deepCopy().apply { remove("title"); addProperty("alone", true) }) }
        root in STILL -> Unit
        // 3. Where an application stands.
        stages != null -> {
            val items = stages.a("items"); val at = items.indexOfFirst { it.s("state") == "now" }; val here = items.getOrNull(if (at < 0) items.lastIndex else at)
            tell(here?.s("label") ?: title, if (items.isEmpty()) null else "المرحلة ${stageOf((if (at < 0) items.lastIndex else at) + 1)} من ${ofHers(items.size)}")
            life = Life.Steps(items); val more = here?.s("text")
            if (more.isNullOrBlank()) walk.take(stages) else walk.put(stages, block("note") { addProperty("text", more) })
        }
        // 5. A word of the server's own that stands first; the market keeps its own on the page.
        type(head) == "note" && root != "market" && !head!!.s("title").isNullOrBlank() -> {
            tell(head.s("title") ?: "", head.s("text")?.takeIf { it.isNotBlank() }, ": "); head.o("action")?.let { seam = Deed(it.s("label") ?: "", head.s("icon"), it.o("action")) }; walk.take(head)
        }
        // 6. The report of a day.
        type(head) == "verdict" -> {
            val big = head!!.s("big"); val words = head.s("title"); if (big != null) { tell(big, words); great = switch.isEmpty() } else words?.let { tell(it) }
            head.s("eyebrow")?.takeIf { title in it }?.let { name = it }
            head.s("fruits")?.let { pill = Deed(it, "fruit", head.o("action")) }
            // Where the family sees the band and not the mark, it comes in five beads, as on the first screen.
            val stars = if (big == null) head.i("stars") else null
            if (stars != null && words != null) { tell(words.substringBefore(" · "), words.substringAfter(" · ", "").ifBlank { null }); if (switch.isEmpty()) life = Life.Beads(5, stars.coerceIn(0, 5)) }
            val lines = head.a("lines").map { fact(it.s("label") ?: "", it.s("text") ?: "", it.s("tone") == "green") }
            if (lines.isEmpty()) walk.take(head) else walk.put(head, rowsBlock(lines))
        }
        // 7. What is counted.
        stats != null && stats === head -> {
            // A dash is no figure: what has not come is not said.
            val items = stats.a("items").filter { it.s("value") != "—" }; val juz = items.firstOrNull { it.s("label") == "الأجزاء" && it.has("of") }; val seats = items.firstOrNull { it.s("label") == "المقاعد" && it.has("of") }
            val one = juz ?: seats ?: items.firstOrNull(); val value = numberIn(one?.s("value")); val of = numberIn(one?.s("of")); var rest = items.filter { it !== one }
            if (juz != null && value != null) {
                val meter = walk.after(stats)?.takeIf { type(it) == "meter" && it.s("label")?.startsWith("نحو الجزء") == true }
                val part = meter?.let { m -> (m.d("value") ?: 0.0) / (m.d("max") ?: 100.0).coerceAtLeast(1.0) } ?: 0.0; walk.take(meter)
                val whole = if (of == 30) "ثلاثين" else (of ?: 30).ar(); val grows = hundredth(part) > 0 && value < 30
                val large = if (value == 0) (if (grows) "الجزء الأوّل ينمو" else "لا جزء بعد") else if (value == 30) "ثلاثون جزءاً، القرآن كلّه" else "${said(value, JUZ, true)} من $whole"
                // «متوسّطه ٨٥، وحضوره ٩٤٪»: whose, by the letter beside the name on this very screen; when nothing tells, no one's.
                val her = left.flatMap { it.a("rows") }.firstNotNullOfOrNull { it.o("avatar") }?.takeIf { it.has("girl") }?.b("girl")
                val his = if (her == null) null else if (her) "ها" else "ه"; val mean = rest.firstOrNull { it.s("label") == "المتوسط" }?.s("value"); val came = rest.firstOrNull { it.s("label") == "الحضور" }?.s("value")
                val small = if (meter != null) (if (!grows) null else if (value == 0) "${percent(part)} منه" else "و${placeOf(value + 1)} ينمو: ${percent(part)} منه")
                    else if (mean == null && came == null) null
                    else { rest = rest.filter { it.s("label") != "المتوسط" && it.s("label") != "الحضور" }; listOfNotNull(mean?.let { if (his != null) "متوسّط$his $it" else "المتوسّط $it" }, came?.let { c -> (if (mean != null) "و" else "") + if (his != null) "حضور$his $c" else "الحضور $c" }).joinToString("، ") }
                tell(large, small); if (value > 0 || grows) life = Life.Trees(value, if (grows) part.toFloat() else 0f)
            } else if (seats != null && value != null && of != null) {
                tell("${if (value == 0) "صفر" else value.ar()} من ${of.ar()} ${agree(of, "مقعد", "مقعدين", "مقاعد", "مقعداً")}", rest.takeIf { it.size in 1..2 }?.joinToString("، ") { "${it.s("label")}: ${it.s("value")}" })
                if (rest.size <= 2) rest = emptyList(); if (of in 1..40) life = Life.Beads(of, value.coerceAtMost(of))
            } else if (one != null) {
                val label = one.s("label") ?: ""; val girls = rest.any { it.s("value") == "الناشئات" }; val noun = COUNTED[label]?.let { if (it === BOY && girls) GIRL else it }
                if (of != null && value != null) { tell("${if (value == 0) "صفر" else value.ar()} من ${of.ar()}", label); if (of in 1..40 && switch.isEmpty()) life = Life.Beads(of, value.coerceAtMost(of)) }
                else {
                    val large = if (value == 0 && noun != null) "لا ${noun.few}" else if (value != null && noun != null) said(value, noun) else "$label: ${one.s("value")}"
                    val small = rest.takeIf { it.size in 1..2 }?.joinToString("، ") { "${it.s("label")}: ${it.s("value")}" }
                    if (items.size > 3 || stationed) rest = items else { tell(large, small); rest = emptyList() }
                }
            }
            if (rest.isEmpty()) walk.take(stats) else walk.put(stats, block("stats") { add("items", array(rest)) })
        }
    }

    // 8. Lists.
    val sections = left.mapNotNull { h -> if (type(h) != "section") null else walk.after(h)?.takeIf { type(it) == "rows" }?.let { h to it } }
    val list = walk.first("rows"); val rows = list?.a("rows") ?: emptyList()
    val quiet = lone != null || root in STILL || stages != null
    if (!quiet && rows.isNotEmpty()) when {
        // (a) The medals: those he has, then those on their way.
        rows.all { it.s("icon") == "medal" && it.o("action") == null } -> {
            val (has, waits) = rows.partition { it.s("tone") != "muted" }; val n = has.size; val his = if (girl) "نلتِ" else "نلتَ"
            tell(if (n == 0) "أوّل وسامٍ ينتظر${if (girl) "كِ" else "ك"}" else if (n in 11..19) "${TEENS[n - 11]} وساماً ${his}ها" else "${said(n, MEDAL, true)} $his${if (n == 1) "ه" else if (n == 2) "هما" else "ها"}", if (n == 0 || waits.isEmpty()) null else "و${these(waits.size, false)} في الطريق")
            life = Life.Beads(rows.size, n)
        }
        // The market: how many of its rewards the fruits reach, and how far they go among the prices.
        wallet != null -> {
            val open = rows.filter { it.s("tone") != "muted" }.mapNotNull { numberIn(it.s("trailing")) }.sorted(); val n = open.count { it <= wallet }; val your = if (girl) "ثماركِ" else "ثمارك"
            if (open.isNotEmpty()) line = if (n == 0) (open[0] - wallet).let { gap -> "ينقص${if (girl) "كِ" else "ك"} ${counted(gap, "ثمرةٌ واحدة", "ثمرتان", "ثمراتٍ", "ثمرةً")} ل${if (open.size == 1) "ها" else "أقربها"}" } else if (n == open.size) "$your ${if (n == 1) "تكفيها" else "تكفي أيّاً منها"}" else "$your تكفي ${reaches(n)} من ${ofHers(open.size)}"
            if (open.size in 2..8) life = Life.Prices(open, wallet)
        }
        root == "alerts" -> {
            val first = rows[0]; val what = first.s("title") ?: ""; val known = what.startsWith("رسالة ") || what.startsWith("تقرير ")
            tell(if (left.any { b -> b.a("items").any { it.o("action")?.s("name") == "markSeen" } }) "وصل جديد" else "لا جديد", "آخره${if (known) " " else ": "}${if (what.startsWith("رسالة ")) "رسالةٌ " + what.removePrefix("رسالة ") else what}${first.s("trailing")?.let { "، $it" } ?: ""}")
        }
        root == "interviews" -> {
            val mine = sections.firstOrNull { it.first.s("title") == "مقابلاتي" }?.second?.a("rows")?.size ?: 0; val wait = sections.firstOrNull { it.first.s("title") == "بانتظار موعد" }; val m = wait?.second?.a("rows")?.size ?: 0
            val waits = if (m == 0) null else if (m == 1) "طلبٌ ينتظر موعداً" else if (m == 2) "طلبان ينتظران موعداً" else "${said(m, REQUEST, true)} تنتظر موعداً"
            if (mine + m > 0) { if (mine == 0) tell(waits!!) else tell(said(mine, INTERVIEW) + if (waits != null) "، و$waits" else "", if (waits == null) "لا أحد ينتظر موعداً" else null) }
            if (mine + m == 0) left.firstOrNull { type(it) == "empty" }?.let { none -> tell(none.s("title") ?: ""); walk.put(none, none.deepCopy().apply { remove("title"); addProperty("alone", true) }) }
            wait?.let { (h, _) -> h.o("action")?.let { a -> seam = Deed(a.s("label") ?: "", "calendar", a.o("action")); walk.put(h, h.deepCopy().apply { remove("action") }) } }
            // What is opened for the families stands last.
            left.firstOrNull { b -> type(b) == "rows" && b.a("rows").all { it.s("id") == "slots" } }?.let { slots -> walk.take(slots); left += slots }
        }
        else -> {
            // (b) What waits to be approved.
            val waiting = sections.firstOrNull { (_, body) -> approvable(body.a("rows")).isNotEmpty() && body.a("rows").all { r -> r.a("segments").singleOrNull()?.s("label") == "اعتمد" } }
            // (c) Who needs to be looked after.
            val needs = sections.firstOrNull { it.first.s("title")?.startsWith("يحتاجون ") == true }
            if (waiting != null) {
                val (h, body) = waiting; val n = approvable(body.a("rows")).size; val made = if (h.s("sub") == "أعدّها المساعد") (if (n == 1) "أعدّه المساعد" else if (n == 2) "أعدّهما المساعد" else "أعدّها المساعد") else null
                tell(if (n == 1) "${said(1, PLAN, true)} ينتظر اعتمادك" else if (n == 2) "مقرّران ينتظران اعتمادك" else "${said(n, PLAN, true)} تنتظر اعتمادك", made)
                val all = h.o("action")?.takeIf { it.o("action")?.s("type") == "approveAll" }
                if (all != null) seam = Deed("اعتمد الكلّ", "check", all.o("action"))
                // One «اعتمد» is for all the days the assistant prepared, and a row writes the first of them alone.
                val more = body.a("rows").any { r -> r.a("segments").any { sittingsIn(it.o("action")) > 1 } }
                walk.put(h, h.deepCopy().apply { if (all != null) remove("action"); if (made != null) remove("sub"); if (more) addProperty("sub", "المكتوب مقرّر أوّل لقاء، والاعتماد له ولما بعده") })
            } else if (needs != null) {
                val who = needs.second.a("rows"); val n = who.size; val her = who.ladies(); val what = needs.first.s("title")!!.removePrefix("يحتاجون ")
                tell(if (n == 1) "${who[0].s("title")} ${if (her) "تحتاج" else "يحتاج"} $what" else if (n == 2) (if (her) "اثنتان تحتاجان $what" else "اثنان يحتاجان $what") else if (n == NEEDS_CUT) "في الحلقة من يحتاج $what" else "${these(n, her)} ${if (her) "يحتجن" else "يحتاجون"} $what")
            } else if (say == null && line == null) {
                // (e) How many there are, where it is known of what.
                val noun = listed(root, rows); val n = rows.size; val h = walk.before(list)?.takeIf { type(it) == "section" }; val coming = noun === ACTIVITY && h?.s("title")?.endsWith("القادمة") == true
                val places = rows.map { placesIn(it.s("trailing")) }
                if (noun === HALAQA && places.all { it != null }) {
                    val taken = places.sumOf { it!!.first }; val of = places.sumOf { it!!.second }
                    tell(said(n, HALAQA), "${if (n == 1) "فيها" else if (n == 2) "فيهما" else "فيها"} ${if (taken == 0) "صفر" else taken.ar()} من ${of.ar()} ${agree(of, "مقعد", "مقعدين", "مقاعد", "مقعداً")}"); if (of in 1..40) life = Life.Beads(of, taken.coerceAtMost(of))
                } else if (coming) {
                    val first = rows[0]; val when_ = first.s("trailing"); val near = if (when_ == null) null else "${if (n == 1) "موعده" else if (n == 2) "أقربهما" else "أقربها"} $when_: ${first.s("title")}"
                    tell(if (n == 1) "نشاطٌ واحدٌ قادم" else if (n == 2) "نشاطان قادمان" else "${said(n, ACTIVITY, true)} ${if (n % 100 in 3..10) "قادمة" else "قادماً"}", near)
                } else if (noun != null) tell(said(n, noun))
            }
        }
    }
    // (d) A halaqa of eight or fewer sits on the hill.
    if (root == "halaqa" || root == "admin-halaqa") {
        val body = left.lastOrNull { type(it) == "rows" && it.a("rows").faces() && it.a("rows").none { r -> r.s("id")?.startsWith("risk-") == true } }; val all = body?.a("rows") ?: emptyList(); val h = walk.before(body)?.takeIf { type(it) == "section" }
        val risk = left.flatMap { it.a("rows") }.mapNotNull { it.s("id") }.filter { it.startsWith("risk-") }.map { it.removePrefix("risk-") }.toSet()
        if (all.size in 1..8) life = Life.Mates(all.map { r -> Mate(calledName(r.s("title") ?: ""), r.s("id") in risk, r.o("action")) }, all.ladies())
        else if (root == "halaqa") life = null
        if (h != null && root == "halaqa") {
            // Its name is the switch's already, or the screen's when it is the only one; its line is the sentence when no one needs anything.
            val alone = switch.isEmpty(); val own = h.s("title") ?: ""
            val spare = if (alone) { val need = say; say = own; line = need ?: h.s("sub"); need == null } else if (line == null) { line = h.s("sub"); true } else false
            walk.put(h, h.deepCopy().apply { if (alone || switch.any { it.on && it.label == own }) addProperty("title", if (all.ladies()) "طالبات الحلقة" else "طلاب الحلقة"); if (spare) remove("sub") })
        }
    }
    if (root == "student") seam = studentPage(walk) ?: seam

    // The buttons: one deed on the seam, what goes with it under it, what adds to a list at the list's foot, what refuses at the end.
    val groups = left.filter { type(it) == "buttons" }; val items = groups.flatMap { it.a("items") }
    val main = if (seam != null) null else items.firstOrNull { it.s("style") == "green" } ?: items.singleOrNull { it.s("style") == "primary" && it.s("icon") != "plus" }
    groups.forEach { group ->
        val all = group.a("items"); val at = if (main == null) -1 else all.indexOfFirst { it === main }; val kept = mutableListOf<JsonObject>()
        all.forEachIndexed { i, b ->
            when {
                i == at -> seam = b.deed()
                b.o("action")?.s("name") == "markSeen" -> ends += b.deed()
                refuses(b) -> ends += b.deed(faint = true)
                at >= 0 && i < at -> under += b.deed()
                at >= 0 -> ends += b.deed()
                else -> kept += b
            }
        }
        if (kept.size == all.size) {
            // «درسٌ جديد» stands at the foot of the lessons, not over them.
            val next = walk.after(group); if (kept.all { it.s("icon") == "plus" } && (type(next) == "rows" || type(next) == "empty")) { val from = left.indexOfFirst { it === group }; left.removeAt(from); left.add(from + 1, group) }
        } else {
            val over = walk.before(group)
            if (kept.isNotEmpty()) walk.put(group, block("buttons") { add("items", array(kept)) }) else { walk.take(group); if (type(over) == "section" && over?.o("action") == null) walk.take(over) }
        }
    }
    val form = if (life != null) Form.LIVING else if (say != null || line != null || switch.isNotEmpty() || seam != null) Form.SAID else Form.QUIET
    return Low(form, name, say, line, switch, great, life, pill, seam, under, left.toList(), ends.sortedBy { it.faint }, wallet)
}

/** His garden: the scene is the sky, and says how many he keeps. */
private fun gardenLow(title: String, blocks: List<JsonObject>): Low {
    val garden = blocks.first { type(it) == "garden" }; val juz = (garden.i("juz") ?: 0).coerceIn(0, 30); val part = (garden.d("part") ?: 0.0).coerceIn(0.0, 1.0); val girl = garden.b("girl"); val his = if (girl) "حفظتِ" else "حفظتَ"
    val chest = blocks.firstOrNull { type(it) == "chest" }
    val say = when (juz) { 0 -> if (girl) "بذرتكِ الأولى تنمو" else "بذرتك الأولى تنمو"; 1 -> "${said(1, JUZ, true)} ${his}ه"; 2 -> "جزءان ${his}هما"; 30 -> "ثلاثون جزءاً"; else -> "${said(juz, JUZ, true)} ${his}ها" }
    val line = if (juz == 30) (if (girl) "بارك الله لكِ فيها" else "بارك الله لك فيها") else if (hundredth(part) == 0) null else if (juz == 0) "${percent(part)} من الجزء الأوّل" else "و${placeOf(juz + 1)} ينمو: ${percent(part)} منه"
    return Low(Form.GARDEN, title, say, line, life = Life.Trees(juz, if (juz < 30) part.toFloat() else 0f), seam = chest?.let { Deed(if (girl) "افتحي الصندوق" else "افتح الصندوق", "chest", it.o("action")) }, page = blocks.filter { it !== chest })
}

/** The account: its owner stands on the hill, and what the law asks for is the last line of the page. */
private fun accountLow(title: String, blocks: List<JsonObject>): Low {
    val hero = blocks.firstOrNull { type(it) == "hero" }; val ends = mutableListOf<Deed>(); val page = mutableListOf<JsonObject>(); val leave = mutableListOf<JsonObject>()
    blocks.forEach { b ->
        when (type(b)) {
            "hero" -> Unit
            "rows" -> { val (law, rows) = b.a("rows").partition { it.s("id") == "privacy" || it.s("id") == "terms" }; law.forEach { ends += Deed(if (it.s("id") == "privacy") "الخصوصية" else "الشروط", null, it.o("action")) }; if (rows.isNotEmpty()) page += if (law.isEmpty()) b else rowsBlock(rows) }
            "buttons" -> { val (away, kept) = b.a("items").partition(::refuses); away.forEach { ends += it.deed(faint = true) }; if (kept.isNotEmpty()) leave += if (away.isEmpty()) b else block("buttons") { add("items", array(kept)) } }
            else -> page += b
        }
    }
    return Low(Form.LIVING, title, life = Life.Self(hero?.s("title") ?: "", hero?.s("text")), page = page + leave, ends = ends)
}

/** A student's file, for whoever teaches him: what is left to hear first, then today in one part, his tools, his last meetings. Returns the first portion left, for the seam. */
private fun studentPage(walk: Walk): Deed? {
    val left = walk.left; var seam: Deed? = null
    val rest = left.firstOrNull { type(it) == "section" && it.s("title") == "بقي للتسميع" }; val portions = walk.after(rest)?.takeIf { type(it) == "rows" }
    var hear = emptyList<JsonObject>()
    if (rest != null && portions != null) {
        val rows = portions.a("rows"); val first = rows.firstOrNull { it.o("action")?.s("type") == "recite" }
        walk.take(rest); walk.take(portions); if (first != null) seam = Deed("سمّع: ${first.s("title")}", first.s("icon") ?: "mic", first.o("action"))
        val others = rows.filter { it !== first }; if (others.isNotEmpty()) hear = listOf(rest, rowsBlock(others))
    }
    // Attendance and the qualities come each in a list of its own: they are one part, «اليوم».
    val here = left.firstOrNull { type(it) == "section" && it.s("title") == "الحضور اليوم" }; val roll = walk.after(here)?.takeIf { type(it) == "rows" }
    val rated = left.filter { b -> type(b) == "rows" && b !== roll && b.a("rows").let { r -> r.isNotEmpty() && r.all { it.a("segments").size > 1 && it.o("avatar") == null } } && type(walk.before(b)) != "section" || type(b) == "rows" && b !== roll && b.a("rows").let { r -> r.isNotEmpty() && r.all { it.a("segments").firstOrNull()?.o("action")?.s("name") == "rate" } } }
    val today = (roll?.a("rows") ?: emptyList()).map { r -> r.deepCopy().apply { remove("avatar"); addProperty("title", "الحضور") } } + rated.flatMap { it.a("rows") }
    val at = left.indexOfFirst { it === here || it in rated }
    if (today.isNotEmpty() && at >= 0) {
        val put = listOf(block("section") { addProperty("title", "اليوم") }, block("rows") { addProperty("shape", "tracks"); add("rows", array(today)) })
        val gone = listOfNotNull(here, roll) + rated; val kept = left.filter { b -> gone.none { it === b } }; val from = left.take(at).count { b -> gone.none { it === b } }
        left.clear(); left += kept.take(from) + put + kept.drop(from)
    }
    val from = left.indexOfFirst { type(it) == "section" }.let { if (it < 0) left.size else it }; left.addAll(from, hear)
    // The tools are round, and the last meetings are beads: the page is told so, for the lists look like any other.
    left.toList().forEach { h -> if (type(h) == "section") { val body = walk.after(h)?.takeIf { type(it) == "rows" }; val shape = when (h.s("title")) { "الأدوات" -> "tools"; "آخر اللقاءات" -> "meets"; else -> null }; if (body != null && shape != null) walk.put(body, body.deepCopy().apply { addProperty("shape", shape) }) } }
    return seam
}

/** Where the sky of a screen may not say the noun of the servers' own title, the bar still does: one line of the table the test prints. */
internal fun Low.told(): String {
    val lives = when (val l = life) {
        null -> "—"; is Life.Trees -> "أشجار ${l.whole.ar()}" + if (l.part > 0f) " والنامية ${percent(l.part.toDouble())}" else ""; is Life.Mates -> "شخوص: " + l.list.joinToString("، ") { it.name + if (it.needs) "*" else "" } + if (l.girls) " (بنات)" else ""
        is Life.Beads -> "خرزات ${l.on.ar()} من ${l.of.ar()}"; is Life.Steps -> "مراحل ${l.items.size.ar()}"; is Life.Stations -> "محطّات ${l.list.joinToString(" ") { "${it.s("label")} ${(it.i("badge") ?: 0).ar()}" }}، المختار: ${l.chosen}"
        is Life.Prices -> "أسعار ${l.list.joinToString(" ") { it.ar() }}، وعنده ${l.wallet.ar()}"; is Life.Self -> "صاحبه: ${l.name}"
    }
    val big = if (switch.isNotEmpty()) "[" + switch.joinToString(" | ") { if (it.on) "*${it.label}" else it.label } + "]" else say ?: "—"
    val page = page.joinToString(" · ") { b -> when (type(b)) { "section" -> "«${b.s("title")}»" + if (b.o("action") != null) "(${b.o("action")!!.s("label")})" else ""; "rows" -> "صفوف ${b.a("rows").size.ar()}" + (b.s("shape")?.let { "/$it" } ?: ""); "buttons" -> "أزرار: " + b.a("items").joinToString("، ") { it.s("label") ?: "" }; else -> b.s("type") ?: "" } }
    return listOf(form.name.lowercase(), name, big, line ?: "—", lives, (pill?.label ?: "—"), (seam?.label ?: "—") + if (under.isEmpty()) "" else " + " + under.joinToString("، ") { it.label }, page.ifEmpty { "—" }, ends.joinToString("، ") { it.label }.ifEmpty { "—" }).joinToString(" | ") { it.replace("|", "/") }
}
