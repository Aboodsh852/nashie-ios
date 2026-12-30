package org.alerteqaa.nashie

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/* ——— What belongs to this phone alone ——— */

/** Kept for this account on this phone, and forgotten when they sign out: marks, recordings, the reminder, what the widget shows. */
object Mine {
    fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("mine", 0)
    fun start(context: Context) { Marks.load(context); Sound.load(context); ReadDays.load(context); Turn.load(context) }
    fun forget(context: Context) {
        Remind.forget(context); Takes.forget(context); Reading.forget()
        prefs(context).edit().clear().apply()
        start(context)
        File(context.cacheDir, "share").deleteRecursively()
        Outside.refresh(context)
    }
    /** A screen has just come from the server: the widget, the news, the portion's sound and the week's beads live on what it says. */
    fun arrived(context: Context, data: JsonObject) { Outside.keep(context, data); News.seen(context, data); Shelf.notice(context, data); ReadDays.saidBy(data)?.let { ReadDays.add(context, it) } }
}

/** What waits for the app to be opened, or to be drawn again in another size of letters. */
object Door { var nav: Nav? = null; var first by mutableIntStateOf(0); /** How many screens of recitation are open. */ var alone = 0 }

/** Who is signed in, by the tabs the server gave them. */
fun roleOf(shell: JsonObject?): String { val tabs = shell?.a("tabs")?.mapNotNull { it.s("id") } ?: emptyList(); return when { "mushaf" in tabs -> "student"; "alerts" in tabs -> "parent"; "overview" in tabs -> "admin"; else -> "staff" } }

fun Context.activity(): Activity? { var at: Context? = this; while (at is ContextWrapper) { if (at is Activity) return at; at = at.baseContext }; return null }
/** The phone's own page for this app, where a refused permission is given back. */
fun Context.openAppSettings() { runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

/* ——— Counting and dates, as Arabic says them ——— */
/** The noun that goes with a count: one, two, three to ten, eleven and above. */
fun nounOf(n: Int, one: String, two: String, few: String, many: String): String = when { n == 1 -> one; n == 2 -> two; n % 100 in 3..10 -> few; else -> many }
/** «آيةٌ واحدة», «آيتان», «٣ آيات», «١٢ آيةً». */
fun counted(n: Int, one: String, two: String, few: String, many: String): String = nounOf(n, one, two, few, many).let { if (n == 1 || n == 2) it else "${n.ar()} $it" }

internal val MONTHS = listOf("كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران", "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول")
/** Monday is 1, as the phone numbers them. */
val DAYS = mapOf(7 to "الأحد", 1 to "الاثنين", 2 to "الثلاثاء", 3 to "الأربعاء", 4 to "الخميس", 5 to "الجمعة", 6 to "السبت")
fun daySaid(at: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val ago = ChronoUnit.DAYS.between(day, today).toInt()
    return when { ago <= 0 -> "اليوم"; ago == 1 -> "أمس"; ago == 2 -> "قبل يومين"; ago <= 10 -> "قبل ${ago.ar()} أيام"; else -> "${day.dayOfMonth.ar()} ${MONTHS[day.monthValue - 1]}" }
}

/* ——— Passages ——— */
/** «الكهف ٥٤–٦١», «نوح ٢٨ – الجن ٢»: a passage that may run into the next surah, named as the server names it. */
fun passageName(from: Int, to: Int): String {
    val s1 = from / 1000; val a1 = from % 1000; val s2 = to / 1000; val a2 = to % 1000
    if (s1 == s2) return spanName(s1, a1, a2)
    return if (a1 == 1 && a2 == AYAH_COUNTS[s2 - 1]) "${SURAHS[s1 - 1]} – ${SURAHS[s2 - 1]}" else "${SURAHS[s1 - 1]} ${a1.ar()} – ${SURAHS[s2 - 1]} ${a2.ar()}"
}
/** The ayahs of a passage, each as surah * 1000 + ayah. */
fun codesOf(from: Int, to: Int): List<Int> = (from / 1000..to / 1000).flatMap { s ->
    val first = if (s == from / 1000) from % 1000 else 1
    val last = if (s == to / 1000) to % 1000 else AYAH_COUNTS[s - 1]
    (first..last).map { s * 1000 + it }
}
/** The ayahs of one page. */
fun codesOn(page: Int): List<Int> {
    val next = PAGE_START.getOrNull(page) ?: return codesOf(PAGE_START[603], 114006)
    val last = if (next % 1000 > 1) next - 1 else (next / 1000 - 1) * 1000 + AYAH_COUNTS[next / 1000 - 2]
    return codesOf(PAGE_START[page - 1], last)
}
/** The surah a page begins in, counted from zero. */
fun surahOf(page: Int): Int = PAGE_START[(page - 1).coerceIn(0, 603)] / 1000 - 1

/* ——— Pieces the new screens share ——— */
/** The deep card of a new screen: the look's own blue, with nothing drawn behind the words. */
@Composable fun DeepCard(modifier: Modifier = Modifier, round: Int = 28, across: Alignment.Horizontal = Alignment.Start, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(round.dp)).background(heroBrush).padding(20.dp), horizontalAlignment = across, content = content)
}
/** A round tool in a bar; filled while what it stands for is on. */
@Composable fun RoundTool(icon: ImageVector, about: String, on: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val fill by animateColorAsState(if (on) Brand.blue else p.card, tween(180), label = "tool")
    Box(Modifier.size(44.dp).clip(CircleShape).background(fill).border(1.dp, if (on) Brand.blue else p.line.copy(alpha = 0.7f), CircleShape).pressable(onClick = onClick), Alignment.Center) { Icon(icon, about, tint = if (on) Color.White else p.accent, modifier = Modifier.size(23.dp)) }
}
/** One choice of a few, on one quiet track. */
@Composable fun <T> Choices(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, track: Color = LocalPalette.current.tint, onPick: (T) -> Unit) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(track).padding(3.dp)) {
        options.forEach { (value, label) ->
            val on = value == chosen
            val fill by animateColorAsState(if (on) Brand.blue else Color.Transparent, tween(220), label = "choice")
            Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(fill).semantics { selected = on }.pressable { onPick(value) }.heightIn(min = 44.dp).padding(horizontal = 4.dp), Alignment.Center) { Text(label, color = if (on) Color.White else p.muted, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
        }
    }
}
/** A line that is on or off: the whole line is touched, not only its switch. */
@Composable fun SwitchLine(title: String, sub: String?, on: Boolean, icon: String? = null, modifier: Modifier = Modifier, onTurn: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onTurn).heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { IconTile(icon, "blue", 44.dp); Spacer(Modifier.width(13.dp)) }
        Column(Modifier.weight(1f)) { Text(title, color = p.head, style = MaterialTheme.typography.titleMedium); if (sub != null) Text(sub, color = p.muted, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.width(12.dp))
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Brand.greenStrong, checkedThumbColor = Color.White, uncheckedTrackColor = p.tint, uncheckedBorderColor = p.line))
    }
}
/** A line that opens something. */
@Composable fun OpenLine(icon: String, title: String, sub: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().pressable(onClick = onClick).heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, "blue", 44.dp); Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) { Text(title, color = p.head, style = MaterialTheme.typography.titleMedium); Text(sub, color = p.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.muted, modifier = Modifier.padding(start = 6.dp).size(22.dp))
    }
}
/** Something said to whoever is on the screen, with the way out of it when there is one. */
@Composable fun Said(text: String, button: String? = null, onClick: () -> Unit = {}) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.accentSoft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text, color = p.accent, style = MaterialTheme.typography.titleSmall)
        if (button != null) BrandButton(button, Modifier.fillMaxWidth(), style = "ghost", onClick = onClick)
    }
}

/* ——— «من هاتفك»: in the account, what this phone does by itself ——— */
@Composable fun PhoneCard() {
    val p = LocalPalette.current; val nav = LocalNav.current; val context = LocalContext.current; val shell = LocalShell.current
    val student = roleOf(shell) == "student"; val girl = shell?.b("girl") == true
    // His harvest is read from his garden: asked for once if the phone has not seen it yet.
    var garden by remember { mutableStateOf(if (student) Api.cached("garden") else null) }
    LaunchedEffect(Unit) { if (student && garden == null) garden = runCatching { Api.screen("garden", emptyMap(), null) }.getOrNull() }
    val harvest = remember(garden) { garden?.o("screen")?.let { harvestOf(it.s("title"), it.a("blocks")) } }
    val reminded = remember { Remind.plan(context).on }
    WhiteCard {
        Text("من هاتفك", color = p.greenInk, style = MaterialTheme.typography.titleSmall)
        OpenLine("bell", "التذكير", if (reminded) "مفعّل على هذا الهاتف" else Remind.ask(shell)) { nav.push(Route("remind", "التذكير", kind = "remind")) }
        if (student) OpenLine("mic", if (girl) "سجّلي واسمعي نفسكِ" else "سجّل واسمع نفسك", if (girl) "قارني صوتكِ بصوت القارئ" else "قارن صوتك بصوت القارئ") { nav.push(Route("voice", kind = "voice")) }
        OpenLine("search", if (girl) "ابحثي في القرآن" else "ابحث في القرآن", "كلمةٌ من آية، أو سورةٌ ورقم") { nav.find() }
        if (harvest != null) OpenLine("sprout", "حصادي", if (girl) "ما جمعتِه، صفحةً صفحة" else "ما جمعته، صفحةً صفحة") { nav.push(Route("harvest", "حصادي", native = harvest, kind = "harvest")) }
        SwitchLine("الخطّ الأكبر", "يكبر الكلام في التطبيق كلّه", AppLook.big, "size") { on ->
            AppLook.enlarge(context, on)
            // Every window of the app takes the new size from the activity: it is drawn again, on the same screen.
            Door.nav = nav; context.activity()?.recreate()
        }
        Text("مظهر التطبيق", Modifier.padding(top = 8.dp, bottom = 8.dp), color = p.head, style = MaterialTheme.typography.titleMedium)
        Choices(listOf("auto" to "كالهاتف", "light" to "فاتح", "dark" to "داكن"), AppLook.mode) { AppLook.choose(context, it) }
    }
}
