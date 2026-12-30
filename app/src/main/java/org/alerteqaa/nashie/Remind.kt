package org.alerteqaa.nashie

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/* ——— «التذكير»: rung by the phone itself, with no network and no server ——— */

/** What a notice of this app looks like, and whether the phone lets it be shown. */
object Notices {
    const val DAILY = "daily"; const val NEWS = "news"
    fun allowed(context: Context): Boolean = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled()
    private fun channels(context: Context) = NotificationManagerCompat.from(context).createNotificationChannels(listOf(
        NotificationChannel(DAILY, "التذكير", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "في الأيّام والساعة التي تختارها" },
        NotificationChannel(NEWS, "الجديد", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "حين يصل جديدٌ إلى حسابك" }))
    /** A touch opens the app on its first tab, over whatever was open in it. */
    private fun touch(context: Context): PendingIntent = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java).setAction(FIRST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    /** One recites, is recorded, or listens: what comes now is shown without a sound. */
    private fun hushed(): Boolean = Takes.on || AyahPlayer.speaking || Door.alone > 0 && ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    fun show(context: Context, channel: String, title: String, text: String) {
        if (!allowed(context)) return
        channels(context)
        val notice = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.nashie_mark).setColor(Brand.blue.toArgb()).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(touch(context)).setAutoCancel(true).setSilent(hushed()).setCategory(if (channel == DAILY) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_MESSAGE).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        try { NotificationManagerCompat.from(context).notify(channel, 1, notice) } catch (_: SecurityException) { }
    }
    fun clear(context: Context) = NotificationManagerCompat.from(context).cancelAll()
    const val FIRST = "org.alerteqaa.nashie.FIRST"
}

/** The days (Monday is 1) and the minute of the day he chose. */
class Reminder(val on: Boolean, val days: Set<Int>, val minute: Int)
object Remind {
    /** The picker opens at five. */
    const val FIVE = 17 * 60
    private const val LATE_HOURS = 2L
    fun plan(context: Context): Reminder = Mine.prefs(context).run { Reminder(getBoolean("remind", false), (getString("remindDays", null)?.split(',')?.mapNotNull { it.toIntOrNull() } ?: (1..7).toList()).toSet(), getInt("remindAt", FIVE)) }
    fun set(context: Context, next: Reminder) {
        // What was due before this moment is not rung for: it was not asked for then.
        Mine.prefs(context).edit().putBoolean("remind", next.on).putString("remindDays", next.days.sorted().joinToString(",")).putInt("remindAt", next.minute).putLong("rung", System.currentTimeMillis()).apply()
        arm(context)
    }
    /** The next time it rings after [now]. */
    fun next(now: ZonedDateTime, days: Set<Int>, minute: Int): ZonedDateTime? = (0L..7L).map { now.toLocalDate().plusDays(it) }.filter { it.dayOfWeek.value in days }.map { it.atTime(minute / 60, minute % 60).atZone(now.zone) }.firstOrNull { it.isAfter(now) }
    /** The last time it was due, [now] included. */
    fun last(now: ZonedDateTime, days: Set<Int>, minute: Int): ZonedDateTime? = (0L..7L).map { now.toLocalDate().minusDays(it) }.filter { it.dayOfWeek.value in days }.map { it.atTime(minute / 60, minute % 60).atZone(now.zone) }.firstOrNull { !it.isAfter(now) }
    /** Whether it is to ring now: it is due, it is not long past, and it has not rung for it yet. */
    fun due(now: ZonedDateTime, plan: Reminder, rung: Long): Long? {
        if (!plan.on) return null
        val at = last(now, plan.days, plan.minute) ?: return null
        return at.toInstant().toEpochMilli().takeIf { it > rung && Duration.between(at, now).toMinutes() <= LATE_HOURS * 60 }
    }
    private fun touch(context: Context): PendingIntent = PendingIntent.getBroadcast(context, 7, Intent(context, RemindReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    /** One alarm at a time: the nearest. Ringing sets the next. */
    fun arm(context: Context) {
        val clock = context.getSystemService(AlarmManager::class.java) ?: return
        val set = plan(context); val now = ZonedDateTime.now()
        // A clock put back must not silence it until that hour comes round again.
        if (Mine.prefs(context).getLong("rung", 0) > System.currentTimeMillis()) Mine.prefs(context).edit().putLong("rung", System.currentTimeMillis()).apply()
        val at = if (set.on) next(now, set.days, set.minute)?.toInstant()?.toEpochMilli() else null
        val ring = touch(context)
        if (at == null) { clock.cancel(ring); return }
        // In its own minute where the phone allows that, a little later where it does not.
        val exact = Build.VERSION.SDK_INT < 31 || clock.canScheduleExactAlarms()
        try { if (exact) clock.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring) else clock.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring) } catch (_: SecurityException) { clock.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring) }
    }
    fun ring(context: Context) {
        val kept = Mine.prefs(context)
        val time = due(ZonedDateTime.now(), plan(context), kept.getLong("rung", 0))
        // Written down before it is shown, so that it never rings twice for one time.
        if (time != null && Api.signedIn.value) {
            kept.edit().putLong("rung", time).commit()
            val face = Outside.face(context)
            if (!finished(face, kept.getLong("faceAt", 0), time)) { val (title, text) = words(face); Notices.show(context, Notices.DAILY, title, text) }
        }
        arm(context)
    }
    /** The wird of the day it is due on is finished already, by the first screen as it was last kept on that same day: it keeps quiet. */
    fun finished(face: JsonObject?, keptAt: Long, due: Long): Boolean = face?.b("finished") == true && Outside.dayOf(keptAt) == Outside.dayOf(due)
    /** What it says: the portion the phone last knew of, or that a few minutes are enough; a portion already finished is not named again. */
    fun words(face: JsonObject?): Pair<String, String> {
        val portion = face?.s("portion")?.takeIf { it.isNotBlank() && face?.b("finished") != true } ?: "دقائق قليلة تكفي."
        return when (face?.s("role")) {
            "parent" -> "وِرد اليوم ينتظركم" to portion
            "staff", "admin" -> "حلقتك تنتظرك" to "راجع المقرّر قبل اللقاء."
            else -> (if (face?.b("girl") == true) "وِردكِ ينتظركِ" else "وِردك ينتظرك") to portion
        }
    }
    /** What the switch is called, for whoever is signed in. */
    fun ask(shell: JsonObject?): String = when (roleOf(shell)) { "student" -> if (shell?.b("girl") == true) "ذكّريني بوِردي" else "ذكّرني بوِردي"; "parent" -> "ذكّرني بوِرد ابني"; else -> "ذكّرني بالحلقة" }
    fun forget(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(touch(context))
        News.stop(context); runCatching { Notices.clear(context) }
    }
}
class RemindReceiver : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { runCatching { Remind.ring(context) } } }
/** The phone was turned on again, the app was updated, or the clock was changed: the alarm is set anew. */
class BootReceiver : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { if (Api.signedIn.value) runCatching { Remind.ring(context); if (News.on(context)) News.start(context); Outside.refresh(context) } } }

/* ——— «أخبرني بالجديد»: until instant notices come, the phone itself looks every quarter of an hour ——— */
object News {
    private const val WORK = "news"
    fun on(context: Context): Boolean = Mine.prefs(context).getBoolean("news", false)
    /** Stopped before it is written down as off: [stop] does nothing for whoever never asked for it. What was counted before is old, and is not told as new. */
    fun set(context: Context, next: Boolean) { if (!next) stop(context); Mine.prefs(context).edit().putBoolean("news", next).remove("seen").apply(); if (next) start(context) }
    fun start(context: Context) { runCatching { WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<NewsWork>(15, TimeUnit.MINUTES).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()) } }
    fun stop(context: Context) { if (on(context)) runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK) } }

    /** The hours of rest: what comes in them is told after them. */
    fun quiet(minute: Int): Boolean = minute >= 22 * 60 + 30 || minute < 6 * 60 + 30
    /**
     * What a screen says there is, by name: each tab's badge, and what waits in the parts that hold only new things
     * («بانتظارك» on the staff's own screen, whose tabs carry no number, and «الجديد» in the family's notices).
     */
    fun counts(data: JsonObject): Map<String, Int> {
        val shell = data.o("shell"); val screen = data.o("screen"); val id = screen?.s("id") ?: ""; val blocks = screen?.a("blocks") ?: emptyList(); val out = HashMap<String, Int>()
        shell?.a("tabs")?.forEach { tab -> val name = tab.s("id"); if (name != null) out["tab:$name"] = tab.i("badge") ?: 0 }
        val named = blocks.withIndex().firstOrNull { (_, block) -> block.s("type") == "section" && block.s("title") in setOf("بانتظارك", "الجديد") }?.let { blocks.getOrNull(it.index + 1) }
        // When every one of them is new, the server gives them no part of their own, only the button that says they were seen.
        val allNew = id == "alerts" && named == null && blocks.any { block -> block.a("items").any { it.o("action")?.s("name") == "markSeen" } }
        val rows = if (allNew) blocks.flatMap { it.a("rows") } else named?.a("rows") ?: emptyList()
        if (id == "alerts" || id == shell?.s("home") && roleOf(shell) == "staff") out["wait:$id" + (blocks.firstOrNull { it.s("type") == "filter" }?.s("value")?.let { ":$it" } ?: "")] = rows.sumOf { maxOf(1, it.i("badge") ?: 1) }
        return out
    }
    /** Whether anything grew since it was last seen. A thing never looked at before is not news. */
    fun grew(seen: Map<String, Int>, now: Map<String, Int>): Boolean = now.any { (key, count) -> count > (seen[key] ?: count) }
    private fun read(context: Context): Map<String, Int> = runCatching { JsonParser.parseString(Mine.prefs(context).getString("seen", "{}")).asJsonObject.entrySet().associate { it.key to it.value.asInt } }.getOrDefault(emptyMap())
    private fun write(context: Context, seen: Map<String, Int>) = Mine.prefs(context).edit().putString("seen", JsonObject().apply { seen.forEach { (key, count) -> addProperty(key, count) } }.toString()).apply()
    /** The app itself shows this now: it is no longer new. */
    fun seen(context: Context, data: JsonObject) { val before = read(context); val now = before + counts(data); if (now != before) write(context, now) }

    suspend fun look(context: Context) {
        if (!Api.signedIn.value || !on(context)) return
        val shell = Api.cached("shell")?.o("shell") ?: return
        val role = roleOf(shell)
        val id = if (role == "parent") "alerts" else shell.s("home") ?: "today"
        suspend fun ask(params: Map<String, String>): JsonObject? {
            val had = Api.cached(Api.keyOf(id, params))
            return Api.screen(id, params, had?.i("rev")) ?: had
        }
        val first = ask(emptyMap()) ?: return
        val now = HashMap(counts(first))
        // A teacher of two halaqat is told of both.
        val halaqat = first.o("screen")?.a("blocks")?.firstOrNull { it.s("type") == "filter" && it.s("key") == "halaqa" }
        if (role == "staff" && halaqat != null) for (other in halaqat.a("options").mapNotNull { it.s("value") }.filter { it != halaqat.s("value") }.take(3)) ask(mapOf("halaqa" to other))?.let { now.putAll(counts(it)) }
        // It may have been turned off, or the account left, while the answers were on their way.
        if (!Api.signedIn.value || !on(context)) return
        val seen = read(context); val clock = ZonedDateTime.now()
        // Kept for later: only what became less is written down, so that what grew is still new when the rest is over.
        if (quiet(clock.hour * 60 + clock.minute)) { write(context, seen.mapValues { (key, count) -> minOf(count, now[key] ?: count) }); return }
        write(context, seen + now)
        // While the app itself is open its own badges say it.
        val open = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (grew(seen, now) && !open) Notices.show(context, Notices.NEWS, "في ناشئ وناشئة جديد", "افتح التطبيق لتراه")
    }
}
class NewsWork(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result { try { News.look(applicationContext) } catch (_: ApiError) { }; return Result.success() }
}

/* ——— Its screen: a switch, the days, and the hour ——— */
/** «٥:٠٠ م»: the hour he set for himself. */
fun hourSaid(minute: Int): String { val hour = minute / 60; return "${(if (hour % 12 == 0) 12 else hour % 12).ar()}:${(minute % 60).ar().padStart(2, '٠')} ${if (hour < 12) "ص" else "م"}" }
/** On which day it rings next. */
fun ringsSaid(now: ZonedDateTime, at: ZonedDateTime?): String = if (at == null) "" else when (at.toLocalDate().toEpochDay() - now.toLocalDate().toEpochDay()) { 0L -> "يرنّ اليوم"; 1L -> "يرنّ غداً"; else -> "يرنّ يوم ${DAYS[at.dayOfWeek.value]}" }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable internal fun RemindScreen() {
    val p = LocalPalette.current; val nav = LocalNav.current; val shell = LocalShell.current; val context = LocalContext.current; val toast = LocalToast.current
    val girl = shell?.b("girl") == true; val student = roleOf(shell) == "student"
    var plan by remember { mutableStateOf(Remind.plan(context)) }
    var news by remember { mutableStateOf(News.on(context)) }
    var allowed by remember { mutableStateOf(Notices.allowed(context)) }
    var choosing by remember { mutableStateOf(false) }
    val keep: (Reminder) -> Unit = { next -> plan = next; Remind.set(context, next) }
    // Back from the phone's settings, what was allowed there is seen at once.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) allowed = Notices.allowed(context) }
        owner.lifecycle.addObserver(watch); onDispose { owner.lifecycle.removeObserver(watch) }
    }
    val asker = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = Notices.allowed(context) }
    val permit = { if (!Notices.allowed(context) && Build.VERSION.SDK_INT >= 33) asker.launch(Manifest.permission.POST_NOTIFICATIONS); allowed = Notices.allowed(context) }
    Column(Modifier.fillMaxSize().brandPage(p), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar("التذكير") { nav.pop() }
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WhiteCard {
                SwitchLine(Remind.ask(shell), if (plan.on) ringsSaid(ZonedDateTime.now(), Remind.next(ZonedDateTime.now(), plan.days, plan.minute)) else "يرنّ على هذا الهاتف، ولو بلا شبكة", plan.on, "bell") { on -> keep(Reminder(on, plan.days, plan.minute)); if (on) permit() }
                AnimatedVisibility(plan.on) {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.tint).pressable { choosing = true }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("الساعة", Modifier.weight(1f), color = p.muted, style = MaterialTheme.typography.titleSmall); Text(hourSaid(plan.minute), color = p.accent, style = MaterialTheme.typography.titleLarge)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DAYS.forEach { (day, name) ->
                                val on = day in plan.days
                                Box(Modifier.clip(CircleShape).background(if (on) Brand.blue else p.card).border(1.dp, if (on) Brand.blue else p.line, CircleShape).toggleable(on, role = Role.Checkbox) { if (on && plan.days.size == 1) toast(if (girl) "اختاري يوماً واحداً على الأقل" else "اختر يوماً واحداً على الأقل") else keep(Reminder(plan.on, if (on) plan.days - day else plan.days + day, plan.minute)) }.heightIn(min = 44.dp).padding(horizontal = 15.dp), Alignment.Center) { Text(name, color = if (on) Color.White else p.ink, style = MaterialTheme.typography.labelLarge) }
                            }
                        }
                    }
                }
            }
            if (!student) WhiteCard { SwitchLine("أخبرني بالجديد", "إشعارٌ حين يصل جديد، بلا أسماءٍ ولا رسائل", news, "news") { on -> news = on; News.set(context, on); if (on) permit() } }
            if ((plan.on || news) && !allowed) Said(if (girl) "الإشعارات مقفلةٌ لهذا التطبيق، فلن يصلكِ التذكير. افتحيها من إعدادات الهاتف." else "الإشعارات مقفلةٌ لهذا التطبيق، فلن يصلك التذكير. افتحها من إعدادات الهاتف.", if (girl) "افتحي الإعدادات" else "افتح الإعدادات") { context.openAppSettings() }
            Text(if (student) "التذكير على هذا الهاتف وحده، ولا يعرف به أحد." else "هذا على هاتفك وحده، ولا يرنّ الجديد في ساعات النوم.", Modifier.fillMaxWidth().padding(horizontal = 12.dp), color = p.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
    if (choosing) {
        val state = rememberTimePickerState(plan.minute / 60, plan.minute % 60, is24Hour = false)
        AlertDialog({ choosing = false }, text = { TimePicker(state) }, confirmButton = { TextButton({ choosing = false; keep(Reminder(plan.on, plan.days, state.hour * 60 + state.minute)) }) { Text(if (girl) "اختاري" else "اختر") } }, dismissButton = { TextButton({ choosing = false }) { Text("تراجع") } })
    }
}
