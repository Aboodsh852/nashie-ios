package org.alerteqaa.nashie

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun toneColor(p: Palette, tone: String?): Pair<Color, Color> = when (tone) {
    "green" -> p.green to p.greenSoft; "warn" -> p.warn to p.warnSoft; "muted" -> p.muted to p.tint; "navy" -> p.ink to p.tint; else -> p.accent to p.accentSoft
}

@Composable fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "press")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }.clickable(source, null, enabled, onClick = onClick)
}

@Composable fun BrandButton(label: String, modifier: Modifier = Modifier, icon: String? = null, style: String = "primary", enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val (bg, fg) = when (style) {
        "green" -> Brand.green to Brand.navy; "soft" -> airs(p).soft2 to p.accent; "ghost" -> airs(p).soft to p.accent; "danger" -> Color.Transparent to p.muted; "light" -> Color.White to Brand.blue; else -> Brand.blue to Color.White
    }
    Row(modifier.alpha(if (enabled) 1f else 0.45f).clip(RoundedCornerShape(26.dp)).background(bg).pressable(enabled) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(iconOf(it), null, tint = fg, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)) }
        Words(label, color = fg, style = plex(16, 24, FontWeight.Bold), textAlign = TextAlign.Center)
    }
}
private fun Modifier.alpha(value: Float) = this.graphicsLayer { alpha = value }

/* ——— What a touch does ——— */
/** What deserves a moment of joy when it is done. */
private val CHEERED = setOf("openChest", "markHome", "submit", "closeSitting", "completeEnrollment", "signPledge")
class Runner(val perform: (JsonObject?) -> Unit, val formOpen: MutableState<JsonObject?>, val confirmOpen: MutableState<JsonObject?>)
val LocalRunner = compositionLocalOf<Runner> { error("no runner") }

fun substitute(element: com.google.gson.JsonElement, values: Map<String, Any?>): com.google.gson.JsonElement = when {
    element.isJsonArray -> com.google.gson.JsonArray().also { out -> element.asJsonArray.forEach { out.add(substitute(it, values)) } }
    element.isJsonObject -> JsonObject().also { out -> element.asJsonObject.entrySet().forEach { (k, v) -> out.add(k, substitute(v, values)) } }
    element.isJsonPrimitive && element.asJsonPrimitive.isString && element.asString.startsWith("$") -> {
        when (val value = values[element.asString.drop(1)]) {
            is com.google.gson.JsonElement -> value
            is Number -> com.google.gson.JsonPrimitive(value)
            is Boolean -> com.google.gson.JsonPrimitive(value)
            is Collection<*> -> com.google.gson.JsonArray().also { a -> value.forEach { a.add(it.toString()) } }
            null -> com.google.gson.JsonPrimitive("")
            else -> com.google.gson.JsonPrimitive(value.toString())
        }
    }
    else -> element
}

/** The very same thing waits on this phone already to be sent, and nothing was done to the same one since: once is enough. */
internal fun alreadyWaits(name: String?, args: com.google.gson.JsonArray?, waiting: List<JsonObject>): Boolean = args != null && waiting.lastOrNull { it.s("name") == name && it.getAsJsonArray("args")?.firstOrNull() == args.firstOrNull() }?.getAsJsonArray("args") == args

@Composable fun rememberRunner(): Runner {
    val nav = LocalNav.current
    val toast = LocalToast.current
    val reload = LocalReload.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val formOpen = remember { mutableStateOf<JsonObject?>(null) }
    val confirmOpen = remember { mutableStateOf<JsonObject?>(null) }
    val shell = rememberUpdatedState(LocalShell.current)
    // What went wrong, or null once it is done (or kept to be sent when the connection is back).
    val cheer by rememberUpdatedState(LocalCheer.current)
    val desk = rememberUpdatedState(LocalDesk.current)
    val attempt: suspend (JsonObject, suspend () -> Unit) -> String? = { action, work ->
        try { work(); action.s("done")?.let { toast(it); if (action.s("name") in CHEERED) cheer() }; if (action.b("signOutAfter")) Api.signOut() else reload(); null }
        catch (e: ApiError) { if (e.code == "queued") { if (action.s("name") == "setAttendance") desk.value?.keep?.invoke(action.getAsJsonArray("args")); toast(e.message ?: ""); reload(); null } else e.message ?: "تعذّر الحفظ الآن" }
    }
    val spanOpen = remember { mutableStateOf<JsonObject?>(null) }
    val hush = LocalHush.current
    // The same deed is not done again while the first is on its way, nor before its answer can be on the screen: a request moved on twice would skip a stage.
    val flying = remember { mutableSetOf<String>() }
    val runCommand: (JsonObject) -> Unit = { action ->
        val args = action.getAsJsonArray("args"); val deed = "${action.s("name")} $args"
        if (alreadyWaits(action.s("name"), args, Api.waiting())) { toast("محفوظٌ على هاتفك، ويُرسل حين يعود الاتصال."); reload() }
        else if (flying.add(deed)) {
            hush(); val at = desk.value; at?.let { it.sent++ }
            scope.launch { try { attempt(action) { Api.command(action.s("name")!!, args) }?.let { toast(it); at?.let { d -> d.refused++ }; reload() } } finally { at?.let { it.sent++ }; delay(1200); flying -= deed } }
        }
    }
    // One touch that stands for many: it goes on by itself if the screen is left meanwhile.
    val offer = LocalOffer.current
    val runMany: (JsonObject) -> Unit = { action -> Api.background.launch { sendAll(action, desk.value, toast, offer) } }
    val runApi: (JsonObject, JsonObject) -> Unit = { action, body -> val deed = "${action.s("method")} ${action.s("path")} $body"; if (flying.add(deed)) { hush(); scope.launch { try { attempt(action) { Api.rest(action.s("method")!!, action.s("path")!!, body) }?.let(toast) } finally { delay(1200); flying -= deed } } } }
    val perform: (JsonObject?) -> Unit = { action ->
        when (action?.s("type")) {
            "open" -> {
                val raw = action.s("screen")!!
                val params = raw.substringAfter('?', "").split('&').filter { it.contains('=') }.associate { it.substringBefore('=') to it.substringAfter('=') }
                nav.push(Route(raw.substringBefore('?'), action.s("title"), params))
            }
            "tab" -> nav.select(action.s("id")!!)
            "param" -> nav.replaceParam(action.s("key")!!, action.s("value")!!)
            "command" -> if (action.o("confirm") != null) confirmOpen.value = action else runCommand(action)
            "api" -> if (action.o("confirm") != null) confirmOpen.value = action else runApi(action, action.o("body") ?: JsonObject())
            "form", "apiForm" -> formOpen.value = action
            "everyone", "approveAll" -> if (action.o("confirm") != null) confirmOpen.value = action else runMany(action)
            "harvest" -> nav.push(Route("harvest", action.s("title"), native = action.o("harvest"), kind = "harvest"))
            "span" -> spanOpen.value = action
            "signOut" -> scope.launch { Api.signOut() }
            // Only the student has the mushaf as a tab; whoever else is sent to a page sees that page.
            "mushaf" -> if (action.i("page") == null && shell.value?.a("tabs")?.any { it.s("id") == "mushaf" } != false) nav.select("mushaf") else nav.push(Route("page", "صفحة ${(action.i("page") ?: 1).ar()}", native = action, kind = "page"))
            "wird" -> nav.push(Route("wird", action.s("label"), native = action, kind = "wird"))
            "recite" -> nav.push(Route("recite", action.o("target")?.s("label"), native = action.o("target"), kind = "recite"))
            "video" -> nav.push(Route("video", action.s("title"), native = action, kind = "video"))
            "link" -> runCatching { context.startActivity(Intent(if (action.s("url")!!.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_VIEW, Uri.parse(action.s("url")))) }
        }
    }
    var revealed by remember { mutableStateOf<Pair<JsonObject, JsonObject>?>(null) }
    revealed?.let { (what, answer) -> RevealDialog(what, answer) { revealed = null } }
    FormSheet(formOpen, onSubmit = { action, values ->
        hush()
        attempt(action) {
            if (action.s("type") == "apiForm") Api.rest(action.s("method")!!, action.s("path")!!, substitute(action.o("body") ?: JsonObject(), values).asJsonObject).also { answer -> action.o("reveal")?.let { revealed = it to answer } }
            else Api.command(action.s("name")!!, substitute(action.getAsJsonArray("args"), values).asJsonArray)
        }
    })
    spanOpen.value?.let { action -> SpanSheet(action, { spanOpen.value = null }) { kind, surah, ayahs ->
        spanOpen.value = null
        val from = surah * 1000 + ayahs.first; val to = surah * 1000 + ayahs.last
        val span = JsonObject().apply { addProperty("kind", "quran"); addProperty("from", from); addProperty("to", to) }
        if (action.s("then") == "recite") {
            val name = spanName(surah, ayahs.first, ayahs.last)
            nav.push(Route("recite", name, native = action.o("target")!!.deepCopy().apply { addProperty("portionType", kind); addProperty("label", name); add("span", span); addProperty("page", pageOf(from)); addProperty("lastPage", pageOf(to)) }, kind = "recite"))
        } else runCommand(JsonObject().apply { addProperty("name", action.s("name")); action.s("done")?.let { addProperty("done", it) }; add("args", substitute(action.getAsJsonArray("args"), mapOf("portion" to JsonObject().apply { addProperty("type", kind); add("span", span) }))) })
    } }
    confirmOpen.value?.let { action ->
        val confirm = action.o("confirm")!!
        AlertDialog(onDismissRequest = { confirmOpen.value = null }, title = { Text(confirm.s("title") ?: "", style = MaterialTheme.typography.titleMedium) }, text = confirm.s("text")?.let { { Text(it) } },
            confirmButton = { TextButton({ if (confirmOpen.value === action) { confirmOpen.value = null; when (action.s("type")) { "api" -> runApi(action, action.o("body") ?: JsonObject()); "everyone", "approveAll" -> runMany(action); else -> runCommand(action) } } }) { Text(confirm.s("yes") ?: "نعم", color = if (confirm.b("destructive")) LocalPalette.current.warn else LocalPalette.current.accent) } },
            dismissButton = { TextButton({ confirmOpen.value = null }) { Text("تراجع") } })
    }
    return remember { Runner(perform, formOpen, confirmOpen) }
}

@Composable fun Chip(label: String, selected: Boolean, tone: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val (fg, soft) = toneColor(p, tone ?: "blue")
    val bg by animateColorAsState(if (selected) fg else soft.copy(alpha = if (p.dark) 1f else 0.55f), tween(160), label = "chip")
    val ink by animateColorAsState(if (selected) (if (p.dark) Brand.navy else Color.White) else fg, tween(160), label = "ink")
    Box(Modifier.clip(CircleShape).background(bg).pressable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)) { Text(label, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
}

/** «أ. خالد الزعبي» is greeted «أ. خالد», not by the title alone that the first word gives. */
fun calledBy(first: String?, full: String?): String? = if (first != null && full != null && first in TITLES && full.startsWith(first)) full.split(' ').filter { it.isNotBlank() }.take(2).joinToString(" ") else first
private val TITLES = setOf("أ.", "أ", "د.", "د", "م.", "الشيخ", "الشيخة", "الأستاذ", "الأستاذة", "الدكتور", "الدكتورة", "المهندس", "المهندسة", "المعلّم", "المعلّمة")
/** A word that comes before a name and is no part of it. */
internal fun titled(word: String): Boolean = word in TITLES

/** A quality is kept as ٠ excellent, ١ good, ٢ needs care; an older server offers ١–٥, where ٥ would take the most off the day. */
fun fairRating(segments: List<JsonObject>): List<JsonObject> {
    if (segments.size != 5 || segments.any { it.o("action")?.s("name") != "rate" }) return segments
    val kept = segments.indexOfFirst { it.b("selected") } + 1
    return listOf("ممتاز" to "green", "حسن" to "blue", "يحتاج عناية" to "warn").mapIndexed { value, (label, tone) ->
        segments[0].deepCopy().apply { addProperty("label", label); addProperty("tone", tone); addProperty("selected", kept == value); o("action")!!.getAsJsonArray("args").set(3, com.google.gson.JsonPrimitive(value)) }
    }
}
