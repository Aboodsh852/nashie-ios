package org.alerteqaa.nashie

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonArray
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.launch

/* ——— «أسرع للمعلّم»: what is done to each row one by one, done to all of them with one touch ——— */

/** A touch that stands for many needs its screen: [ahead] is what it shows as done before the server says so, [again] reads the screen anew. */
class Desk(val ahead: MutableState<Set<String>>, val again: suspend () -> JsonObject?) {
    var busy = false
    /** Counts what is sent, when it goes and when it is done: an answer asked for in between knows nothing of it. */
    var sent = 0
    /** Counts what the server refused: what was shown as done before its answer is taken back at once. */
    var refused by mutableIntStateOf(0)
    /** A mark that waits on the phone for the network is given here, to stay where it was put. */
    var keep: (JsonArray) -> Unit = {}
}
val LocalDesk = compositionLocalOf<Desk?> { null }
/** Something said for six seconds with a way to take it back. */
val LocalOffer = compositionLocalOf<(String, () -> Unit) -> Unit> { { _, _ -> } }
/** Something else is done since: what is offered to be taken back goes, for it could undo this one too. */
val LocalHush = compositionLocalOf<() -> Unit> { {} }

private fun JsonObject.command(): JsonObject? = o("action")?.takeIf { it.s("type") == "command" }
private fun JsonObject.attends(): Boolean = command()?.s("name") == "setAttendance"
/** What the command sets the student to: «present», or null when it takes away what was chosen. */
private fun JsonObject.sets(): String? = command()?.getAsJsonArray("args")?.takeIf { it.size() > 2 }?.get(2)?.takeIf { it.isJsonPrimitive }?.asString
private fun JsonObject.presents(): Boolean = attends() && sets() == "present"
private fun JsonObject.approves(): Boolean = command()?.let { it.s("name") == "approvePlans" && it.o("confirm") == null } == true && s("label") == "اعتمد"

/** One row's own command, sent on its behalf. */
class Errand(val id: String, val name: String, val girl: Boolean, val command: JsonObject)
private fun errands(rows: List<JsonObject>, pick: (JsonObject) -> JsonObject?): List<Errand> = rows.mapNotNull { row -> pick(row)?.let { Errand(row.s("id") ?: "", row.s("title") ?: "", row.o("avatar")?.b("girl") == true, it.command()!!) } }
/** Whoever asked leave for today: the server names them among what waits. */
fun onLeave(blocks: List<JsonObject>): Set<String> = blocks.flatMap { it.a("rows") }.filter { it.s("id")?.startsWith("leave-") == true && it.s("trailing")?.contains("اليوم") == true }.mapNotNull { it.o("action")?.s("screen")?.substringAfterLast('/') }.toSet()
/** Whoever has no mark yet, each with the command their own «حاضر» would send. Whoever was marked late or absent, was heard, or is on leave ([away]) is left as they are. */
fun unmarked(rows: List<JsonObject>, away: Set<String> = emptySet()): List<Errand> = errands(rows) { row -> val choices = row.a("segments"); if (row.s("id") !in away && row.s("trailing") == null && choices.any { it.attends() } && choices.none { it.b("selected") }) choices.firstOrNull { it.presents() } else null }
/** The plans ready to be approved. */
fun approvable(rows: List<JsonObject>): List<Errand> = errands(rows) { row -> row.a("segments").firstOrNull { !it.b("selected") && it.approves() } }
/** What puts these students back as they were, read from the screen that came after them; null when the server does not offer it for every one of them, or when one was marked anew since. */
fun takenBack(blocks: List<JsonObject>, ids: List<String>): List<Errand>? {
    val rows = blocks.filter { it.s("type") == "rows" }.flatMap { it.a("rows") }
    val back = errands(ids.mapNotNull { id -> rows.firstOrNull { row -> row.s("id") == id && row.a("segments").any { it.attends() } } }) { row -> row.a("segments").firstOrNull { it.b("selected") && it.attends() && it.sets() == null && it.s("label") == "حاضر" } }
    return back.takeIf { it.isNotEmpty() && it.size == ids.size }
}

/** How many sittings one «اعتمد» approves; its row writes the portions of the first alone, so where they are more the page says it. */
fun sittingsIn(command: JsonObject?): Int = if (command?.s("name") != "approvePlans") 1 else command?.getAsJsonArray("args")?.takeIf { it.size() > 1 }?.get(1)?.takeIf { it.isJsonArray }?.asJsonArray?.size() ?: 1
internal const val MORE_DAYS = "ومعه مقرّر ما بعده من لقاءات"

/** The screen as it will be once what was touched is done. */
fun marked(blocks: List<JsonObject>, ahead: Set<String>): List<JsonObject> {
    if (ahead.isEmpty()) return blocks
    fun touched(row: JsonObject) = row.s("id") in ahead && row.a("segments").any { it.presents() || it.approves() }
    return blocks.map { block ->
        if (block.s("type") != "rows" || block.a("rows").none(::touched)) block
        else block.deepCopy().also { copy -> copy.a("rows").filter(::touched).forEach { row -> row.a("segments").forEach { choice -> choice.addProperty("selected", choice.presents() || choice.approves()) } } }
    }
}
private val MARKS = mapOf("حاضر" to "present", "متأخّر" to "late", "غائب" to "absent")
/** One mark that waits for the network stays as it was put, in the list and on the rug; the choice that is on then offers to take itself away, as the server's own answer would have it. */
fun keptMark(answer: JsonObject, args: JsonArray): JsonObject {
    if (args.size() < 3) return answer
    val who = args[0].asString; val mark = args[2].takeIf { it.isJsonPrimitive }?.asString
    return answer.deepCopy().also { copy ->
        (copy.o("screen")?.a("blocks") ?: emptyList()).flatMap { it.a("rows") }.flatMap { it.a("segments") }.filter { it.attends() }.forEach { choice ->
            val own = choice.command()?.getAsJsonArray("args"); val kind = MARKS[choice.s("label") ?: ""]
            if (own != null && kind != null && own.size() > 2 && own[0].asString == who && own[1] == args[1]) { val on = kind == mark; choice.addProperty("selected", on); own.set(2, if (on) JsonNull.INSTANCE else JsonPrimitive(kind)) }
        }
    }
}
/** What the phone kept, with the marks that still wait on it to be sent: opened again without a network, the sitting is as it was left. */
fun withWaiting(answer: JsonObject, waiting: List<JsonObject>): JsonObject = waiting.filter { it.s("name") == "setAttendance" }.fold(answer) { now, one -> one.getAsJsonArray("args")?.let { keptMark(now, it) } ?: now }
/** «حضر الكلّ» over the roll, in the place of the server's own, and «اعتمد الكلّ» over the plans that wait. */
fun faster(blocks: List<JsonObject>): List<JsonObject> {
    val out = blocks.toMutableList(); val away = onLeave(blocks)
    for (at in 1 until blocks.size) {
        if (blocks[at].s("type") != "rows" || blocks[at - 1].s("type") != "section") continue
        val rows = blocks[at].a("rows")
        val roll = rows.count { row -> row.a("segments").any { it.attends() } } >= 2
        val plans = approvable(rows)
        if (!roll && plans.size < 2) continue
        val head = blocks[at - 1].deepCopy()
        // Everyone has their mark: there is nothing left for the button to do.
        if (roll && head.o("action")?.o("action")?.s("name") == "markAllPresent") head.remove("action")
        val waiting = if (roll) unmarked(rows, away) else plans
        if (waiting.isNotEmpty()) head.add("action", JsonObject().apply {
            addProperty("label", if (roll) "حضر الكلّ" else "اعتمد الكلّ (${plans.size.ar()})")
            add("action", JsonObject().apply {
                addProperty("type", if (roll) "everyone" else "approveAll")
                if (!roll) add("confirm", JsonObject().apply { addProperty("title", "اعتماد مقرّر ${studentsSaid(plans)}؟"); addProperty("text", if (plans.any { sittingsIn(it.command) > 1 }) "يُعتمد كما أعدّه المساعد، للقاء القادم وما بعده." else "يُعتمد كما أعدّه المساعد."); addProperty("yes", "اعتمد الكلّ") })
                add("items", JsonArray().apply { waiting.forEach { errand -> add(JsonObject().apply { addProperty("id", errand.id); addProperty("title", errand.name); addProperty("girl", errand.girl); add("command", errand.command) }) } })
            })
        })
        out[at - 1] = head
    }
    return out
}
private fun List<Errand>.girls() = isNotEmpty() && all { it.girl }
fun studentsSaid(list: List<Errand>): String = if (list.girls()) counted(list.size, "طالبة", "طالبتين", "طالبات", "طالبةً") else counted(list.size, "طالب", "طالبين", "طلاب", "طالباً")
/** «حضر واحد», «حضر اثنان», «حضر ٨»; and of girls, «حضرت ٨». */
fun cameSaid(list: List<Errand>): String = list.girls().let { girls -> when (list.size) { 1 -> if (girls) "حضرت واحدة" else "حضر واحد"; 2 -> if (girls) "حضرت اثنتان" else "حضر اثنان"; else -> (if (girls) "حضرت " else "حضر ") + list.size.ar() } }

/**
 * One command after another, in their order. The screen shows them done at once. A refusal stops there and says who was
 * left; with no network each is kept to be sent in its turn, as any other touch is.
 */
suspend fun sendAll(action: JsonObject, desk: Desk?, say: (String) -> Unit, offer: (String, () -> Unit) -> Unit) {
    if (desk?.busy == true) return
    val roll = action.s("type") == "everyone"
    val errands = action.a("items").mapNotNull { item -> item.o("command")?.let { Errand(item.s("id") ?: "", item.s("title") ?: "", item.b("girl"), it) } }
    if (errands.isEmpty()) return
    desk?.busy = true; desk?.let { it.sent++ }; desk?.ahead?.value = errands.map { it.id }.toSet()
    val sent = send(errands)
    val done = errands.take(sent.count)
    desk?.busy = false; desk?.let { it.sent++ }
    if (sent.why != null) {
        desk?.ahead?.value = done.map { it.id }.toSet()
        desk?.again?.invoke()
        val left = errands.drop(sent.count).joinToString("، ") { it.name }
        val so = if (done.isEmpty()) "بقي" else if (roll) "${cameSaid(done)}، وبقي" else "اعتُمد مقرّر ${studentsSaid(done)}، وبقي"
        say("$so: $left. ${sent.why}")
        return
    }
    val told = if (roll) cameSaid(done) else "اعتُمد مقرّر ${studentsSaid(done)}"
    // Kept to be sent when the connection is back: they stay as they are on the screen until the server answers.
    if (sent.later) { say("$told، ويُرسل حين يعود الاتصال"); return }
    val fresh = desk?.again?.invoke()
    val back = if (roll) fresh?.o("screen")?.a("blocks")?.let { takenBack(it, done.map { errand -> errand.id }) } else null
    if (back == null) say(told) else offer(told) { Api.background.launch { if (desk?.busy == true) return@launch; desk?.busy = true; val undone = send(back); desk?.busy = false; desk?.again?.invoke(); say(undone.why ?: if (undone.later) "يُرسل حين يعود الاتصال" else "أُعيد الحضور كما كان") } }
}
private class Sent(val count: Int, val later: Boolean, val why: String?)
private suspend fun send(errands: List<Errand>): Sent {
    var later = false
    for ((index, errand) in errands.withIndex()) {
        try {
            Api.command(errand.command.s("name") ?: "", errand.command.getAsJsonArray("args"))
        } catch (e: ApiError) {
            if (e.code != "queued") return Sent(index, later, e.message ?: "تعذّر الحفظ الآن.")
            later = true
        }
    }
    return Sent(errands.size, later, null)
}
