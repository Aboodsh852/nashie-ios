package org.alerteqaa.nashie

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/* ——— How he listens: his speed, whether the passage comes again, and when the voice stops by itself ——— */
object Sound {
    var speed by mutableFloatStateOf(1f); private set
    var again by mutableStateOf(false); private set
    var minutes by mutableIntStateOf(0); private set
    private var until = 0L
    fun load(context: Context) { val kept = Mine.prefs(context); speed = kept.getFloat("speed", 1f); again = kept.getBoolean("again", false); stopAfter(0) }
    fun pace(context: Context, value: Float) { speed = value; Mine.prefs(context).edit().putFloat("speed", value).apply() }
    fun repeats(context: Context, on: Boolean) { again = on; Mine.prefs(context).edit().putBoolean("again", on).apply() }
    fun stopAfter(count: Int) { minutes = count; until = if (count == 0) 0L else System.currentTimeMillis() + count * 60_000L }
    /** His time is up. It is asked between one ayah and the next, so that no ayah is ever cut. */
    fun over(): Boolean { if (until == 0L || System.currentTimeMillis() < until) return false; stopAfter(0); return true }
}

/** Where he stands in the mushaf while the app is open: the page he left it on, a page asked for from elsewhere, and the ayah found on it. */
object Reading {
    var page = 0; private set
    private var portion = 0
    var ask by mutableIntStateOf(0)
    var verse by mutableIntStateOf(0)
    /** Kept with the portion of the day it was left on: a new portion opens the mushaf on itself. */
    fun at(number: Int, planned: Int) { page = number; portion = planned; if (verse != 0 && pageOf(verse) != number) verse = 0 }
    fun from(planned: Int): Int? = page.takeIf { it in 1..604 && (portion == planned || ask != 0) }
    fun open(number: Int, code: Int) { page = number; ask = number; verse = code }
    fun forget() { page = 0; portion = 0; ask = 0; verse = 0 }
}

/** The reciter over the pages: he turns them himself, the passage comes again when that was asked for, and a page turned by hand stops him. */
@Stable class Recital(val player: AyahPlayer, private val pager: PagerState, private val scope: CoroutineScope, private val planned: IntRange?, first: Int) {
    var reciter by mutableIntStateOf(first)
    var times by mutableIntStateOf(3)
    /** From the touch that began him until he stops, the short rests between his pages included. */
    var going by mutableStateOf(false); private set
    private var job: Job? = null
    private var turns = 0
    /** The page his voice is on. */
    private var at = 0
    /** Today's portion when the page is one of its own, otherwise the page itself. */
    private fun passage(page: Int): List<Int> = planned?.takeIf { page in pageOf(it.first)..pageOf(it.last) }?.let { codesOf(it.first, it.last) } ?: codesOn(page)
    fun stop() { turns++; going = false; job?.cancel(); job = null; player.stop() }
    /** From the ayah touched; or from the one he was stopped in, while its page is still open; or from the top of the page. */
    fun start(from: Int? = null) {
        stop()
        val mine = turns
        // His time is counted from when he begins, not from when it was chosen.
        Sound.stopAfter(Sound.minutes)
        var page = pager.currentPage + 1
        var touched = from ?: player.last.takeIf { it != 0 && pageOf(it) == page }
        at = page; going = true
        job = scope.launch {
            try {
                while (true) {
                    val whole = if (Sound.again) passage(page) else codesOn(page)
                    // From the ayah touched, or from the first that stands on this page.
                    val first = whole.indexOfFirst { code -> if (touched != null) code == touched else pageOf(code) >= page }.coerceAtLeast(0)
                    val asked = touched != null; touched = null
                    val read = whole.drop(first); var begun = 0
                    val each: suspend (Int) -> Unit = { code -> begun++; if (Sound.over()) stop() else turn(pageOf(code)) }
                    var ended = player.play(reciter, read, times, each)
                    // With no network he begins from the portion, whose voice is on the phone, and not from what stands before it on the page.
                    val kept = read.dropWhile { planned == null || it < planned.first }
                    if (!ended && !asked && begun < 2 && player.failed && mine == turns && kept.isNotEmpty() && kept.size < read.size) ended = player.play(reciter, kept, times, each)
                    if (!ended) break
                    if (Sound.again) { page = pageOf(whole.first()); delay(700) } else if (page < 604) page++ else break
                    turn(page)
                }
            } finally { if (mine == turns) going = false }
        }
    }
    private suspend fun turn(page: Int) {
        at = page
        val now = pager.currentPage + 1
        if (page != now) { if (abs(page - now) == 1) pager.animateScrollToPage(page - 1) else pager.scrollToPage(page - 1) }
    }
    /** The page on the screen changed: if it was not he who turned it, he stops. */
    fun turned(page: Int) { if (going && page != at) stop() }
}

val SPEEDS = listOf(0.75f to "٠٫٧٥", 1f to "١", 1.25f to "١٫٢٥")
/** Everything about the sound, in one place: the speed, the passage again, the time it stops, and whose voice it is. */
@Composable fun SoundChoices(reciters: List<JsonObject>, reciter: Int, onReciter: (Int) -> Unit) {
    val p = LocalPalette.current; val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("السرعة", color = p.head, style = MaterialTheme.typography.titleMedium)
        Choices(SPEEDS, Sound.speed) { Sound.pace(context, it) }
        SwitchLine("إعادة المقطع كلّما انتهى", "وِرد اليوم في صفحاته، والصفحة وحدها في غيرها", Sound.again) { Sound.repeats(context, it) }
        Text("يتوقّف وحده", color = p.head, style = MaterialTheme.typography.titleMedium)
        Choices(listOf(0 to "لا يتوقّف", 10 to "بعد ١٠ د", 20 to "بعد ٢٠ د"), Sound.minutes) { Sound.stopAfter(it) }
        if (reciters.size > 1) {
            Text("القارئ", Modifier.padding(top = 6.dp), color = p.head, style = MaterialTheme.typography.titleMedium)
            reciters.forEach { r ->
                val id = r.i("id") ?: return@forEach
                BrandButton(listOfNotNull(r.s("name"), r.s("style")?.takeIf { it.isNotBlank() }).joinToString(" · "), Modifier.fillMaxWidth(), if (id == reciter) "check" else null, if (id == reciter) "primary" else "soft") { onReciter(id) }
            }
        }
    }
}

/* ——— The reciter's voice: the timings of a surah, and its sound ——— */
class Timing(val from: Long, val to: Long, val words: List<Triple<Int, Long, Long>>)
class Reciter(val url: String, val ayahs: Map<Int, Timing>)
private val heard = ConcurrentHashMap<String, Reciter>()
private fun soundAddress(reciter: Int, surah: Int) = "https://api.qurancdn.com/api/qdc/audio/reciters/$reciter/audio_files?chapter=$surah&segments=true"
/** The timings of a surah, with the sound at [url]. */
fun reciterOf(file: JsonObject, url: String): Reciter = Reciter(url, file.a("verse_timings").associate { t ->
    t.s("verse_key")!!.substringAfter(':').toInt() to Timing(t.get("timestamp_from").asLong, t.get("timestamp_to").asLong, (t.get("segments")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()).filter { it.isJsonArray && it.asJsonArray.size() >= 3 }.map { s -> val a = s.asJsonArray; Triple(a[0].asInt, a[1].asLong, a[2].asLong) })
})
/** From the phone when the surah is kept on it, otherwise from the network. */
suspend fun loadReciter(context: Context, reciter: Int, surah: Int): Reciter {
    Shelf.find(context, reciter, surah)?.let { return it }
    val key = "$reciter:$surah"
    heard[key]?.let { return it }
    val file = Api.getJson(soundAddress(reciter, surah)).a("audio_files").first()
    return reciterOf(file, file.s("audio_url")!!).also { heard[key] = it }
}

/**
 * Today's portion in its reciter's voice, kept on the phone by itself for when there is no network: only over a network that
 * costs nothing, and what was not heard for three weeks goes. The voice comes a surah at a time, so the few longest are left out.
 */
object Shelf {
    private const val MOST = 90_000_000L
    private const val ROOM = 700_000_000L
    private const val WEEKS = 21L * 24 * 3600 * 1000
    private val kept = ConcurrentHashMap<String, Reciter>()
    private val asked = HashSet<String>()
    private val one = Mutex()
    private fun dir(context: Context) = File(context.filesDir, "listen")
    private fun sound(context: Context, reciter: Int, surah: Int) = File(dir(context), "$reciter-$surah.mp3")
    private fun times(context: Context, reciter: Int, surah: Int) = File(dir(context), "$reciter-$surah.json")
    suspend fun find(context: Context, reciter: Int, surah: Int): Reciter? = withContext(Dispatchers.IO) {
        val file = sound(context, reciter, surah)
        if (file.length() == 0L) return@withContext null
        val key = "$reciter:$surah"
        val found = kept[key] ?: runCatching { reciterOf(JsonParser.parseString(times(context, reciter, surah).readText()).asJsonObject, Uri.fromFile(file).toString()) }.getOrNull()?.also { kept[key] = it }
        if (found != null) file.setLastModified(System.currentTimeMillis())
        found
    }
    /** The portion a screen speaks of: from ayah, to ayah, and the reciter chosen for it. */
    fun portionIn(data: JsonObject): Triple<Int, Int, Int>? {
        val screen = data.o("screen") ?: return null
        val mushaf = screen.o("mushaf")
        val from = mushaf?.o("planned") ?: screen.a("blocks").firstOrNull { it.s("type") == "steps" }?.o("primary")?.o("action")?.takeIf { it.s("type") == "wird" } ?: return null
        return Triple(from.i("from") ?: return null, from.i("to") ?: return null, mushaf?.i("reciter") ?: from.i("reciter") ?: 6)
    }
    fun notice(context: Context, data: JsonObject) {
        val (from, to, reciter) = portionIn(data) ?: return
        val key = "$reciter:$from:$to"
        if (key in asked || !free(context)) return
        asked += key
        Api.background.launch {
            runCatching {
                // Its pages first: they are small, and he reads more than he listens.
                for (page in pageOf(from)..pageOf(to)) MushafStore.load(context, page)
                keep(context, reciter, from / 1000..to / 1000)
            }.onFailure { asked -= key }
        }
    }
    /** A network that costs nothing; and never from the tests, whose server is their own. */
    private fun free(context: Context): Boolean { if (Api.baseOverride != null) return false; val net = context.getSystemService(ConnectivityManager::class.java) ?: return false; return net.activeNetwork != null && !net.isActiveNetworkMetered }
    private suspend fun keep(context: Context, reciter: Int, surahs: IntRange) = one.withLock {
        withContext(Dispatchers.IO) {
            dir(context).mkdirs()
            dir(context).listFiles()?.filter { !it.name.endsWith(".json") && System.currentTimeMillis() - it.lastModified() > WEEKS }?.forEach { old -> kept.remove(old.nameWithoutExtension.replace('-', ':')); File(dir(context), old.nameWithoutExtension + ".json").delete(); old.delete() }
        }
        for (surah in surahs.take(3)) {
            val file = sound(context, reciter, surah)
            if (file.length() > 0 || dir(context).usableSpace < ROOM || !free(context)) continue
            val told = Api.getJson(soundAddress(reciter, surah)).a("audio_files").first()
            withContext(Dispatchers.IO) { times(context, reciter, surah).writeText(told.toString()) }
            // Too long for the phone, or refused: he hears it from the network as before.
            runCatching { Api.fetchFile(told.s("audio_url")!!, file, MOST) }
        }
    }
}
