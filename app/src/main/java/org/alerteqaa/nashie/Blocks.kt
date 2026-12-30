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
        "green" -> Brand.greenStrong to Color.White; "soft" -> p.accentSoft to p.accent; "ghost" -> p.card to p.accent; "danger" -> Color.Transparent to p.muted; "light" -> Color.White to Brand.blue; else -> Brand.blue to Color.White
    }
    Row(modifier.alpha(if (enabled) 1f else 0.45f).clip(RoundedCornerShape(18.dp)).background(bg).then(if (style == "ghost") Modifier.border(1.dp, p.line, RoundedCornerShape(18.dp)) else Modifier).pressable(enabled) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(iconOf(it), null, tint = fg, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)) }
        Text(label, color = fg, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2)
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
    val runCommand: (JsonObject) -> Unit = { action ->
        hush(); val at = desk.value; at?.let { it.sent++ }
        scope.launch { try { attempt(action) { Api.command(action.s("name")!!, action.getAsJsonArray("args")) }?.let { toast(it); at?.let { d -> d.refused++ }; reload() } } finally { at?.let { it.sent++ } } }
    }
    // One touch that stands for many: it goes on by itself if the screen is left meanwhile.
    val offer = LocalOffer.current
    val runMany: (JsonObject) -> Unit = { action -> Api.background.launch { sendAll(action, desk.value, toast, offer) } }
    val runApi: (JsonObject, JsonObject) -> Unit = { action, body -> hush(); scope.launch { attempt(action) { Api.rest(action.s("method")!!, action.s("path")!!, body) }?.let(toast) } }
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
            confirmButton = { TextButton({ confirmOpen.value = null; when (action.s("type")) { "api" -> runApi(action, action.o("body") ?: JsonObject()); "everyone", "approveAll" -> runMany(action); else -> runCommand(action) } }) { Text(confirm.s("yes") ?: "نعم", color = if (confirm.b("destructive")) LocalPalette.current.warn else LocalPalette.current.accent) } },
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

/* ——— The list of blocks ——— */
@Composable fun Blocks(blocks: List<JsonObject>, key: String) {
    val runner = rememberRunner()
    val list = rememberLazyListState()
    val appeared = remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { appeared.value = true }
    CompositionLocalProvider(LocalRunner provides runner) {
        // A conversation fills the screen; the «read» command that comes with unread messages is sent by opening it, as on the site.
        val chat = blocks.firstOrNull { it.s("type") == "chat" }
        if (chat != null) { Box(Modifier.padding(bottom = LocalDock.current)) { ChatBlock(chat, blocks.flatMap { it.a("items") }.mapNotNull { it.o("action") }.firstOrNull { it.s("name") == "readMessages" }) }; return@CompositionLocalProvider }
        // The market's balance, for its rewards to say how much is missing.
        val wallet = if (key == "market") blocks.firstOrNull { it.s("type") == "stats" }?.a("items")?.singleOrNull()?.s("value")?.let(::numberIn) else null
        val still = rememberStill()
        CompositionLocalProvider(LocalWallet provides wallet) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 24.dp + LocalDock.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(blocks, key = { index, _ -> index }) { index, block ->
                val shown = remember { Animatable(if (appeared.value || still) 1f else 0f) }
                LaunchedEffect(Unit) { if (shown.value < 1f) { kotlinx.coroutines.delay(minOf(index, 8) * 45L); shown.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) } }
                Box(Modifier.graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 26.dp.toPx() }) { if (block.s("type") == "empty" && blocks.size > 2) QuietEmpty(block) else Block(block) }
            }
        }
        }
    }
}

/** «أ. خالد الزعبي» is greeted «أ. خالد», not by the title alone that the first word gives. */
fun calledBy(first: String?, full: String?): String? = if (first != null && full != null && first in TITLES && full.startsWith(first)) full.split(' ').filter { it.isNotBlank() }.take(2).joinToString(" ") else first
private val TITLES = setOf("أ.", "أ", "د.", "د", "الشيخ", "الشيخة", "الأستاذ", "الأستاذة", "المعلّم", "المعلّمة")

/** A quality is kept as ٠ excellent, ١ good, ٢ needs care; an older server offers ١–٥, where ٥ would take the most off the day. */
fun fairRating(segments: List<JsonObject>): List<JsonObject> {
    if (segments.size != 5 || segments.any { it.o("action")?.s("name") != "rate" }) return segments
    val kept = segments.indexOfFirst { it.b("selected") } + 1
    return listOf("ممتاز" to "green", "حسن" to "blue", "يحتاج عناية" to "warn").mapIndexed { value, (label, tone) ->
        segments[0].deepCopy().apply { addProperty("label", label); addProperty("tone", tone); addProperty("selected", kept == value); o("action")!!.getAsJsonArray("args").set(3, com.google.gson.JsonPrimitive(value)) }
    }
}

/** Whom a row is about: the letter on the tint of the programme they are in. */
@Composable fun Avatar(letter: String, girl: Boolean, size: Int) {
    val p = LocalPalette.current
    Box(Modifier.size(size.dp).clip(CircleShape).background(if (girl) p.greenSoft else p.accentSoft), Alignment.Center) { Text(letter, color = if (girl) p.green else p.accent, style = if (size > 34) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall) }
}

/* ——— The line with the halaqa ——— */
@Composable private fun ChatBlock(b: JsonObject, read: JsonObject?) {
    val p = LocalPalette.current; val run = LocalRunner.current
    val toast = LocalToast.current; val reload = LocalReload.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    val messages = b.a("messages")
    val list = rememberLazyListState()
    LaunchedEffect(read?.toString()) { if (read != null) { kotlinx.coroutines.delay(1500); runCatching { Api.command("readMessages", read.getAsJsonArray("args")) }.onSuccess { reload() } } }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.size - 1) }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages, key = { it.s("id") ?: "" }) { m ->
                val mine = m.b("mine")
                val bubble = if (mine) RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp) else RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomEnd = 20.dp, bottomStart = 20.dp)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.Start else Alignment.End) {
                    Column(Modifier.widthIn(max = 300.dp).clip(bubble).background(if (mine) Brand.blue else p.card).border(1.dp, if (mine) Brand.blue else p.line, bubble).padding(horizontal = 15.dp, vertical = 10.dp)) {
                        if (!mine) Text(m.s("by") ?: "", color = p.accent, style = MaterialTheme.typography.labelMedium)
                        Text(m.s("text") ?: "", color = if (mine) Color.White else p.ink, style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(m.s("when") ?: "", color = p.muted, style = MaterialTheme.typography.labelSmall)
                        m.o("report")?.let { report -> Text("إبلاغ", Modifier.clickable { run.perform(report) }, color = p.muted, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
            if (messages.isEmpty()) item { Block(JsonParser.parseString("""{"type":"empty","icon":"message","title":"لا رسائل بعد","text":"اكتب ما تحبّ أن يصل."}""").asJsonObject) }
        }
        b.o("send")?.let { send ->
            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(text, { text = it }, send.s("placeholder") ?: "", modifier = Modifier.weight(1f)); Spacer(Modifier.width(8.dp))
                Box(Modifier.size(50.dp).clip(CircleShape).background(if (text.isBlank()) p.tint else p.accent).pressable(text.isNotBlank()) {
                    val body = text.trim(); text = ""
                    scope.launch { try { Api.command(send.s("name")!!, substitute(send.getAsJsonArray("args"), mapOf("text" to body)).asJsonArray); reload() } catch (e: ApiError) { toast(e.message ?: ""); if (e.code != "queued" && text.isBlank()) text = body } }
                }, Alignment.Center) { Icon(Icons.AutoMirrored.Filled.Send, "إرسال", tint = if (text.isBlank()) p.muted else Color.White, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = -1f }) }
            }
        }
    }
}
