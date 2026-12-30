package org.alerteqaa.nashie

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/* ——— «سجّل واسمع نفسك»: his own voice beside the reciter's. It never leaves the phone, and nothing listens to it but him ——— */

/** A recording: its file's name says which passage it is, when it was made, and how long it is. */
class Take(val file: File) {
    private val part = file.nameWithoutExtension.split('-')
    val from = part[0].toInt(); val to = part[1].toInt(); val at = part[2].toLong(); val seconds = part[3].toInt()
}
object Takes {
    private const val MOST = 12
    private const val LONGEST = 600_000
    /** Below this it is a closed microphone or an empty room, not a voice. */
    private const val HEARD = 260
    /** The last recording held no voice: it was not kept, and that is said. */
    var silent by mutableStateOf(false)
    var on by mutableStateOf(false); private set
    /** How strong the voice is now, 0 to 1. */
    var level by mutableFloatStateOf(0f); private set
    var since by mutableLongStateOf(0L); private set
    /** The name of the recording that is playing, or empty. */
    var playing by mutableStateOf(""); private set
    var list by mutableStateOf(listOf<Take>()); private set
    /** The strongest the microphone has heard since it was opened. */
    private var loudest = 0
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var passage: IntRange = 1001..1007
    private fun dir(context: Context) = File(context.filesDir, "takes").apply { mkdirs() }
    private fun now(context: Context) = File(dir(context), "now.part")
    fun load(context: Context) { list = dir(context).listFiles().orEmpty().filter { it.name.endsWith(".m4a") }.mapNotNull { runCatching { Take(it) }.getOrNull() }.sortedByDescending { it.at } }

    /** False when the microphone could not be opened. */
    fun begin(context: Context, of: IntRange): Boolean {
        hush(); if (on) return true
        @Suppress("DEPRECATION") val made = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        return try {
            made.setAudioSource(MediaRecorder.AudioSource.MIC)
            made.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            made.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            made.setAudioEncodingBitRate(96_000); made.setAudioSamplingRate(44_100)
            made.setMaxDuration(LONGEST)
            made.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) end(context) }
            made.setOutputFile(now(context).path)
            made.prepare(); made.start()
            recorder = made; passage = of; since = System.currentTimeMillis(); loudest = 0; silent = false; on = true
            true
        } catch (e: Exception) { made.release(); now(context).delete(); false }
    }
    fun hear() { val now = recorder?.let { runCatching { it.maxAmplitude }.getOrDefault(0) } ?: 0; loudest = maxOf(loudest, now); level = (now / 12_000f).coerceIn(0f, 1f) }
    /** Ends it cleanly wherever it is ended from: what was recorded is kept, and what is too short to be a recitation is not. */
    fun end(context: Context) {
        val made = recorder ?: return
        hear()
        recorder = null; on = false; level = 0f
        val whole = runCatching { made.stop() }.isSuccess
        made.release()
        val seconds = (System.currentTimeMillis() - since) / 1000
        val file = now(context)
        silent = whole && seconds >= 1 && loudest < HEARD
        if (whole && seconds >= 1 && !silent) file.renameTo(File(dir(context), "${passage.first}-${passage.last}-${System.currentTimeMillis()}-$seconds.m4a")) else file.delete()
        load(context)
        if (list.size > MOST) { list.drop(MOST).forEach { it.file.delete() }; load(context) }
    }
    /** False when it could not be played. */
    fun play(take: Take): Boolean {
        if (playing == take.file.name) { hush(); return true }
        hush()
        val made = MediaPlayer()
        return try {
            made.setDataSource(take.file.path); made.setOnCompletionListener { hush() }; made.prepare(); made.start()
            player = made; playing = take.file.name
            true
        } catch (e: Exception) { made.release(); false }
    }
    fun hush() { player?.release(); player = null; playing = "" }
    fun drop(context: Context, take: Take) { if (playing == take.file.name) hush(); take.file.delete(); load(context) }
    fun forget(context: Context) { recorder?.let { runCatching { it.stop() }; it.release() }; recorder = null; on = false; silent = false; level = 0f; hush(); dir(context).listFiles().orEmpty().forEach { it.delete() }; list = emptyList() }
}

fun voiceRoute(portion: IntRange?, reciter: Int): Route = Route("voice", native = JsonObject().apply { if (portion != null) { addProperty("from", portion.first); addProperty("to", portion.last) }; addProperty("reciter", reciter) }, kind = "voice")

@Composable internal fun VoiceScreen(asked: JsonObject?) {
    val p = LocalPalette.current; val nav = LocalNav.current; val context = LocalContext.current; val toast = LocalToast.current; val view = LocalView.current
    val scope = rememberCoroutineScope(); val girl = LocalShell.current?.b("girl") == true
    // The passage it was opened on, or today's as the phone last kept it, or al-Fatiha.
    val kept = remember { (Api.cached("mushaf") ?: Api.cached("today"))?.let(Shelf::portionIn) }
    val reciter = asked?.i("reciter") ?: kept?.third ?: 6
    var passage by remember { mutableStateOf(asked?.i("from")?.let { from -> asked?.i("to")?.let { from..it } } ?: kept?.let { it.first..it.second } ?: 1001..1007) }
    var picking by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf<Take?>(null) }
    var refused by remember { mutableStateOf(false) }
    val player = remember { AyahPlayer(context) }
    val mine = Takes.list.firstOrNull { it.from == passage.first && it.to == passage.last }
    LaunchedEffect(Unit) { Takes.silent = false; Takes.load(context) }
    LaunchedEffect(Takes.on) { view.keepScreenOn = Takes.on; while (Takes.on) { Takes.hear(); delay(90) } }
    // Leaving the screen or the app ends the recording, and what was recorded is kept.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) { Takes.end(context); Takes.hush(); player.stop() } }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); Takes.end(context); Takes.hush(); player.release(); view.keepScreenOn = false }
    }
    val begin = { refused = false; player.stop(); if (!Takes.begin(context, passage)) toast(if (girl) "تعذّر فتح الميكروفون. أغلقي ما يستعمله ثم أعيدي." else "تعذّر فتح الميكروفون. أغلق ما يستعمله ثم أعد.") }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) begin() else refused = true }
    Column(Modifier.fillMaxSize().brandPage(p), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(if (girl) "سجّلي واسمعي نفسكِ" else "سجّل واسمع نفسك") { nav.pop() }
        LazyColumn(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // A page is laid out only when it is reached: a whole surah may be asked for, and the longest has forty-eight of them.
            val numbers = (pageOf(passage.first)..pageOf(passage.last)).toList()
            items(numbers, key = { "page-$it" }) { number ->
                WhiteCard {
                    if (number == numbers[0]) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(passageName(passage.first, passage.last), Modifier.weight(1f), color = p.head, style = MaterialTheme.typography.titleLarge)
                            if (!Takes.on) Box(Modifier.clip(CircleShape).background(p.accentSoft).pressable { picking = true }.heightIn(min = 44.dp).padding(horizontal = 16.dp), Alignment.Center) { Text("مقطعٌ آخر", color = p.accent, style = MaterialTheme.typography.labelLarge) }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Passage(number, passage, player.active)
                }
            }
            if (Takes.list.isNotEmpty() && !Takes.on) {
                item { Column(Modifier.padding(start = 6.dp, top = 6.dp)) { Text(if (girl) "تسجيلاتكِ" else "تسجيلاتك", color = p.head, style = MaterialTheme.typography.titleLarge); Text("آخر اثني عشر", color = p.muted, style = MaterialTheme.typography.bodySmall) } }
                items(Takes.list, key = { it.file.name }) { take -> TakeRow(take, { player.stop(); if (!Takes.play(take)) toast("تعذّر تشغيل التسجيل.") }) { leaving = take } }
            }
        }
        // Said right over the panel, within sight however long the passage above it is.
        if (refused || Takes.silent && !Takes.on) Column(Modifier.widthIn(max = 720.dp).padding(horizontal = 18.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (refused) Said(if (girl) "لم تسمحي بالميكروفون. افتحي إعدادات الهاتف، ثم «الأذونات»، واسمحي به لتسجّلي." else "لم تسمح بالميكروفون. افتح إعدادات الهاتف، ثم «الأذونات»، واسمح به لتسجّل.", if (girl) "افتحي الإعدادات" else "افتح الإعدادات") { context.openAppSettings() }
            if (Takes.silent && !Takes.on) Said(if (girl) "لم يصل صوتٌ إلى الميكروفون، فلم يُحفظ شيء. اقتربي منه وأعيدي." else "لم يصل صوتٌ إلى الميكروفون، فلم يُحفظ شيء. اقترب منه وأعد.")
        }
        VoicePanel(girl, mine, player, record = {
            if (Takes.on) Takes.end(context)
            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
            else allow.launch(Manifest.permission.RECORD_AUDIO)
        }, his = { player.stop(); mine?.let { if (!Takes.play(it)) toast("تعذّر تشغيل التسجيل.") } }, theirs = { Takes.hush(); if (player.playing) player.stop() else scope.launch { player.play(reciter, codesOf(passage.first, passage.last), 1); if (player.failed) toast("تعذّر الاستماع؛ يلزمه اتصالٌ بالشبكة.") } })
    }
    leaving?.let { take ->
        AlertDialog({ leaving = null }, title = { Text("حذف هذا التسجيل؟", style = MaterialTheme.typography.titleMedium) }, text = { Text("${passageName(take.from, take.to)}، ${daySaid(take.at)}. لا يمكن استرجاعه.") },
            confirmButton = { TextButton({ leaving = null; Takes.drop(context, take) }) { Text(if (girl) "احذفيه" else "احذفه", color = p.warn) } }, dismissButton = { TextButton({ leaving = null }) { Text("تراجع") } })
    }
    if (picking) SpanSheet(remember { JsonParser.parseString(if (girl) """{"title":"اختاري المقطع","submitLabel":"هذا المقطع"}""" else """{"title":"اختر المقطع","submitLabel":"هذا المقطع"}""").asJsonObject }, { picking = false }) { _, surah, ayahs -> picking = false; Takes.hush(); player.stop(); passage = surah * 1000 + ayahs.first..surah * 1000 + ayahs.last }
}

/** What records and what compares, always within reach while the passage is read above it. */
@Composable internal fun VoicePanel(girl: Boolean, mine: Take?, player: AyahPlayer, record: () -> Unit, his: () -> Unit, theirs: () -> Unit) {
    val on = Takes.on
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(heroBrush).padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp).clip(CircleShape).background(if (on) Color.White else Brand.greenStrong).pressable(onClick = record), Alignment.Center) { Icon(if (on) Icons.Filled.Stop else Icons.Outlined.Mic, if (on) "إنهاء التسجيل" else "بدء التسجيل", tint = if (on) Brand.blue else Color.White, modifier = Modifier.size(36.dp)) }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                var seconds by remember { mutableIntStateOf(0) }
                LaunchedEffect(on) { while (Takes.on) { seconds = ((System.currentTimeMillis() - Takes.since) / 1000).toInt(); delay(500) } }
                val say = when {
                    on -> if (girl) "اقرئي، ثم المسي الزرّ لتنهي" else "اقرأ، ثم المس الزرّ لتنهي"
                    mine != null -> if (girl) "والآن قارني بين الصوتين" else "والآن قارن بين الصوتين"
                    else -> if (girl) "المسي الميكروفون واقرئي" else "المس الميكروفون واقرأ"
                }
                Text(say, color = Color.White, style = MaterialTheme.typography.titleMedium)
                Waves({ Takes.level }, on, Modifier.padding(top = 6.dp).fillMaxWidth().height(34.dp))
                if (on) Text(secondsSaid(seconds), color = Brand.blue100, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (mine != null && !on) Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BrandButton(if (Takes.playing == mine.file.name) "إيقاف" else if (girl) "صوتكِ" else "صوتك", Modifier.weight(1f), if (Takes.playing == mine.file.name) "stop" else "play", "light", onClick = his)
            BrandButton(if (player.playing) "إيقاف" else "القارئ", Modifier.weight(1f), if (player.playing) "stop" else "listen", "light", onClick = theirs)
        }
        Text(if (girl) "تسجيلكِ يبقى على هاتفكِ، ولا يسمعه أحد." else "تسجيلك يبقى على هاتفك، ولا يسمعه أحد.", color = Brand.green200, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
fun secondsSaid(n: Int): String = if (n < 60) (if (n == 0) "لحظة…" else counted(n, "ثانيةٌ واحدة", "ثانيتان", "ثوانٍ", "ثانيةً")) else counted(n / 60, "دقيقةٌ واحدة", "دقيقتان", "دقائق", "دقيقةً") + (n % 60).let { if (it == 0) "" else " و" + counted(it, "ثانية", "ثانيتان", "ثوانٍ", "ثانيةً") }

@Composable private fun TakeRow(take: Take, play: () -> Unit, remove: () -> Unit) {
    val p = LocalPalette.current; val on = Takes.playing == take.file.name; val name = passageName(take.from, take.to)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.card).pressable(onClick = play).heightIn(min = 64.dp).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (on) Brand.greenStrong else p.greenSoft), Alignment.Center) { Icon(if (on) Icons.Filled.Stop else Icons.Filled.PlayArrow, if (on) "إيقاف تسجيل $name" else "سماع تسجيل $name", tint = if (on) Color.White else p.greenInk, modifier = Modifier.size(24.dp)) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(name, color = p.head, style = MaterialTheme.typography.titleMedium); Text("${daySaid(take.at)} · ${secondsSaid(take.seconds)}", color = p.muted, style = MaterialTheme.typography.bodySmall) }
        Box(Modifier.size(48.dp).pressable(onClick = remove), Alignment.Center) { Icon(Icons.Outlined.DeleteOutline, "حذف تسجيل $name", tint = p.muted, modifier = Modifier.size(22.dp)) }
    }
}

/** A voice as a row of standing lines: as tall as it is loud, and lying flat when no one speaks. */
@Composable private fun Waves(level: () -> Float, on: Boolean, modifier: Modifier) {
    val still = rememberStill()
    val turn = remember { Animatable(0f) }
    LaunchedEffect(on) { if (on && !still) turn.animateTo(turn.value + 10_000f, tween(10_000 * 160, easing = LinearEasing)) }
    Canvas(modifier) {
        val n = 27; val step = size.width / n; val loud = if (on) level() else 0f
        for (i in 0 until n) {
            val middle = 1f - abs((i + 0.5f) / n - 0.5f) * 2f
            val high = (0.1f + loud * middle * (0.55f + 0.45f * abs(sin(i * 1.7f + turn.value * PI.toFloat() * 0.6f)))).coerceIn(0.1f, 1f) * size.height
            val x = step * (i + 0.5f)
            drawLine(if (on) Brand.green else Color.White.copy(alpha = 0.28f), Offset(x, (size.height - high) / 2), Offset(x, (size.height + high) / 2), step * 0.44f, StrokeCap.Round)
        }
    }
}

/** One page of a passage in the mushaf's own letters, to be read from; [active] is the word the reciter is on, with a line beneath it. */
@Composable internal fun Passage(number: Int, of: IntRange, active: String?) {
    val p = LocalPalette.current; val context = LocalContext.current
    var page by remember(number) { mutableStateOf(MushafStore.cached(number)) }
    var failed by remember(number) { mutableStateOf(false) }
    var tries by remember(number) { mutableIntStateOf(0) }
    LaunchedEffect(number, tries) {
        if (page == null) { try { page = MushafStore.load(context, number) } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true } }
    }
    val here = page
    if (here == null) {
        if (failed) Said("تعذّر تحميل الصفحة؛ يلزمها اتصالٌ بالشبكة.", "محاولةٌ أخرى") { failed = false; tries++ }
        else Box(Modifier.fillMaxWidth().height(150.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = p.accent, strokeWidth = 2.dp) }
        return
    }
    // A surah that begins inside the passage says its name before its first word.
    val parts = remember(here, of) { wordsOf(here).filter { codeOf(it.key!!) in of }.groupBy { it.key!!.substringBefore(':').toInt() }.toList() }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        parts.forEach { (surah, inside) ->
            if (inside.first().key == "$surah:1:1" && surah != of.first / 1000) Text("سورة ${SURAHS[surah - 1]}", Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.tint).padding(6.dp), color = p.accent, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            if (inside.first().key == "$surah:1:1" && surah != 1 && surah != 9) Text("بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ", Modifier.fillMaxWidth(), color = p.ink, fontFamily = Hafs, fontSize = 22.sp, lineHeight = 40.sp, textAlign = TextAlign.Center)
            Glyphs(inside, here.font, 27f) { it.key == active }
        }
    }
}
