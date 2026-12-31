package org.alerteqaa.nashie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* Every screen of the server's that is no home and no mushaf: its blocks are read once by the rules (LowRules.kt), the sky says what they found, and the rest is the page. */

/** [screen] null: nothing has come yet, and [error] says why when it cannot. [stale]: another choice was touched, and what is here is still of the one before. */
@Composable internal fun LowHost(route: Route, screen: JsonObject?, blocks: List<JsonObject>, stale: Boolean, error: String?, refreshing: Boolean, onRefresh: () -> Unit, retry: () -> Unit) {
    val nav = LocalNav.current; val shell = LocalShell.current; val runner = rememberRunner(); val online by Api.online.collectAsState(); val girl = shell?.b("girl") == true
    // Whether it stands over another screen is settled when it opens, and holds while it slides away.
    val pushed = remember(route.id) { nav.stack.size > 1 || nav.tab != route.id }; val back: (() -> Unit)? = if (pushed) { { nav.pop() } } else null
    val title = screen?.s("title")?.takeIf { it.isNotBlank() } ?: route.title ?: shell?.a("tabs")?.firstOrNull { it.s("id") == route.id }?.s("label") ?: ""
    val waits = screen == null && error == null; val gone = !online && screen != null && error == null
    CompositionLocalProvider(LocalRunner provides runner) {
        SkyHost { room ->
            val low = remember(blocks, title, shell, error, waits) { if (error != null) Low(Form.SAID, title, if (online) "تعذّر فتح هذه الصفحة" else "تعذّر الاتصال", error, seam = Deed(if (girl) "حاولي مرّةً أخرى" else "حاول مرّةً أخرى", "again", null)) else if (waits) Low(Form.SAID, title) else lowOf(route.id, title, blocks, shell) }
            val chat = if (error == null) blocks.firstOrNull { it.s("type") == "chat" } else null; val garden = if (error == null) blocks.firstOrNull { it.s("type") == "garden" } else null
            if (chat != null) ThreadPage(room, title, chat, blocks, gone, back)
            else if (garden != null) GardenPage(room, low, garden, gone, refreshing, onRefresh, back)
            else {
                val ruler = rememberRuler(); val plan = remember(low, room.width, room.height, room.top, room.letters, gone, waits, pushed, ruler) { ruler.planLow(room, low, !pushed, gone, waits) }
                LowPage(room, low, plan, back, gone, waits, refreshing, onRefresh, if (error != null) retry else null, stale && screen != null) {
                    if (waits) Pale() else if (error == null) {
                        (low.life as? Life.Self)?.let { me -> Column(Modifier.fillMaxWidth().padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) { Words(me.name, color = LocalPalette.current.head, style = plex(28, 40, FontWeight.Bold), textAlign = TextAlign.Center); me.text?.let { Words(it, color = LocalPalette.current.muted, style = plex(15, 24, FontWeight.Medium), textAlign = TextAlign.Center) } } }
                        PageBlocks(route.id.substringBefore('/'), low)
                        // The sky has said all there is: the page is not left bare.
                        if (low.page.isEmpty()) Box(Modifier.fillMaxWidth().padding(top = 34.dp), Alignment.Center) { Cut("mushaf-stand", Modifier.size(150.dp, 121.dp)) }
                    }
                }
            }
        }
    }
}
/** Before the first answer: three pale rows, and all of it still. */
@Composable internal fun Pale() {
    val air = airs(LocalPalette.current)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "لحظة…" }, verticalArrangement = Arrangement.spacedBy(22.dp)) { repeat(3) { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(air.soft)); Spacer(Modifier.width(14.dp)); Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(150.dp, 15.dp).clip(CircleShape).background(air.soft)); Box(Modifier.size(210.dp, 12.dp).clip(CircleShape).background(air.soft)) } } } }
}

/** A tool of the phone's own under the quiet sky: its name, the way back, and its page. [scrolls]: the page does it by itself when not. */
@Composable internal fun QuietPage(title: String, back: () -> Unit, scrolls: Boolean = true, page: @Composable ColumnScope.() -> Unit) {
    SkyHost { room ->
        val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        SkyOver(room, room.top + 65.dp, QUIET_DEPTH, { BackTo(room, title, back) }) {
            Column(Modifier.fillMaxSize().padding(top = QUIET_DEPTH).then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = 24.dp)) { if (scrolls) Spacer(Modifier.height(8.dp)); page(); if (scrolls) Spacer(Modifier.height(24.dp + foot)) }
        }
    }
}
internal val QUIET_DEPTH: Dp = 24.dp
/** The round way back and the name beside it, on a quiet sky. */
@Composable internal fun BoxScope.BackTo(room: Room, title: String, back: () -> Unit) { Box(Modifier.align(Alignment.TopStart).fillMaxWidth()) { BarRow(room, title, Color.White, back, Color.White.copy(alpha = 0.15f), null) } }

/* ——— The line with the halaqa ——— */
/** What was written and not sent: left and come back to, it is still there, until its account is left (Mine.forget). */
internal object Unsent {
    val words = mutableStateMapOf<String, String>()
    fun lineOf(send: JsonObject?): String = send?.getAsJsonArray("args")?.toString() ?: ""
    /** What was said on this line and waits on the phone for the network. */
    fun waiting(all: List<JsonObject>, send: JsonObject?): List<String> {
        fun whose(one: JsonObject?): JsonObject? = one?.getAsJsonArray("args")?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
        val here = whose(send) ?: return emptyList()
        return all.filter { it.s("name") == send?.s("name") }.mapNotNull(::whose).filter { it.s("studentId") == here.s("studentId") && it.s("from") == here.s("from") }.mapNotNull { it.s("text") }
    }
}
private val LINK = Regex("https?://\\S+")
/** What is said between the family and whoever teaches: theirs on the palest blue, one's own on the logo's; the new after a word that says so. Unfolding it is what reads it, as on the site. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ThreadPage(room: Room, title: String, b: JsonObject, blocks: List<JsonObject>, gone: Boolean, back: (() -> Unit)?) {
    val p = LocalPalette.current; val air = airs(p); val run = LocalRunner.current; val toast = LocalToast.current; val reload = LocalReload.current; val girl = LocalShell.current?.b("girl") == true
    val messages = b.a("messages"); val list = rememberLazyListState(); val send = b.o("send"); val line = remember(send) { Unsent.lineOf(send) }; val text = Unsent.words[line] ?: ""
    // Said, and not arrived yet: it is seen in its place at once, with a word that says so, and waits on the phone when there is no network.
    val going = remember { mutableStateListOf<String>() }; val held = (remember(b, going.size, gone) { Unsent.waiting(Api.waiting(), send) } + going).distinct().filter { said -> messages.none { it.b("mine") && it.s("text") == said } }
    // Whatever else the server puts on this screen stands over the messages.
    val more = blocks.mapNotNull { other -> if (other.s("type") == "chat") null else if (other.s("type") != "buttons") other else { val left = other.a("items").filter { it.o("action")?.s("name") != "readMessages" }; if (left.isEmpty()) null else other.deepCopy().apply { add("items", com.google.gson.JsonArray().apply { left.forEach { add(it) } }) } } }
    val lastly = (if (gone) 1 else 0) + (if (more.isNotEmpty()) 1 else 0) + messages.size + held.size - 1; val typing = WindowInsets.isImeVisible
    val read = blocks.flatMap { it.a("items") }.mapNotNull { it.o("action") }.firstOrNull { it.s("name") == "readMessages" }
    // Which of them were not read when it was opened: the line stands before the first of them, and stays while the screen does.
    var fresh by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(read?.toString()) { if (read != null) { fresh = fresh + (read.getAsJsonArray("args")?.firstOrNull()?.takeIf { it.isJsonArray }?.asJsonArray?.map { it.asString } ?: emptyList()); delay(1500); if (!alreadyWaits("readMessages", read.getAsJsonArray("args"), Api.waiting())) runCatching { Api.command("readMessages", read.getAsJsonArray("args")) }.onSuccess { reload() } } }
    LaunchedEffect(messages.size, held.size, typing) { if (messages.size + held.size > 0) list.animateScrollToItem(lastly) }
    val first = messages.indexOfFirst { it.s("id") in fresh }
    SkyOver(room, room.top + 65.dp, QUIET_DEPTH, { if (back != null) BackTo(room, title, back) else Box(Modifier.align(Alignment.TopStart).fillMaxWidth()) { BarRow(room, title, Color.White, null, Color.Transparent, null) } }) {
        Column(Modifier.fillMaxSize().padding(top = QUIET_DEPTH).then(if (LocalDock.current > 0.dp) Modifier.padding(bottom = LocalDock.current) else Modifier.navigationBarsPadding()).imePadding()) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp)) {
                if (gone) item { Away(p.muted, Modifier.padding(bottom = 12.dp)) }
                if (more.isNotEmpty()) item { Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) { more.forEach { Block(it, 0.dp) } } }
                itemsIndexed(messages, key = { i, m -> m.s("id") ?: "$i" }) { i, m ->
                    val mine = m.b("mine"); val by = m.s("by") ?: ""; val runs = i > 0 && messages[i - 1].b("mine") == mine && messages[i - 1].s("by") == by && i != first
                    Column(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else if (runs) 4.dp else 14.dp), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                        if (i == first) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f).height(1.dp).background(air.line)); Words("جديد", Modifier.padding(horizontal = 12.dp), color = p.accent, style = plex(14, 22, FontWeight.SemiBold)); Box(Modifier.weight(1f).height(1.dp).background(air.line)) }
                        if (!mine && !runs) Words(by, Modifier.padding(start = 6.dp, bottom = 4.dp), color = p.accent, style = plex(14, 22, FontWeight.SemiBold))
                        Words(m.s("text") ?: "", Modifier.widthIn(max = 300.dp).clip(if (mine) RoundedCornerShape(24.dp, 6.dp, 24.dp, 24.dp) else RoundedCornerShape(6.dp, 24.dp, 24.dp, 24.dp)).background(if (mine) Brand.blue else air.soft).padding(horizontal = 18.dp, vertical = 12.dp), color = if (mine) Color.White else p.head, style = plex(16, 27, FontWeight.Medium))
                        val report = m.o("report"); val when_ = m.s("when") ?: ""
                        Row(Modifier.padding(horizontal = 6.dp).heightIn(min = if (report != null) 44.dp else 26.dp), verticalAlignment = Alignment.CenterVertically) {
                            Words(when_, color = p.muted, style = plex(14, 22, FontWeight.Medium))
                            LINK.find(m.s("text") ?: "")?.value?.trimEnd('.', '،', ',', ')', '؟', '!')?.let { url -> Words(" · ", color = p.muted, style = plex(14, 22)); val touch = once { run.perform(JsonObject().apply { addProperty("type", "link"); addProperty("url", url) }) }; Box(Modifier.semantics { role = Role.Button }.pressable(onClick = touch).heightIn(min = 44.dp), Alignment.CenterStart) { Words("افتح الرابط", color = p.accent, style = plex(14, 22, FontWeight.SemiBold)) } }
                            if (report != null) { Words(" · ", color = p.muted, style = plex(14, 22)); val touch = once { run.perform(report) }; Box(Modifier.semantics { role = Role.Button }.pressable(onClick = touch).heightIn(min = 44.dp).widthIn(min = 44.dp), Alignment.CenterStart) { Words("إبلاغ", color = p.muted, style = plex(14, 22, FontWeight.SemiBold)) } }
                        }
                    }
                }
                itemsIndexed(held, key = { i, _ -> "held-$i" }) { i, said ->
                    Column(Modifier.fillMaxWidth().padding(top = if (i == 0) 14.dp else 4.dp), horizontalAlignment = Alignment.End) {
                        Words(said, Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(24.dp, 6.dp, 24.dp, 24.dp)).background(Brand.blue).padding(horizontal = 18.dp, vertical = 12.dp), color = Color.White, style = plex(16, 27, FontWeight.Medium))
                        Words(if (gone) "تنتظر الاتصال" else "في الطريق…", Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = p.muted, style = plex(14, 22, FontWeight.Medium))
                    }
                }
                if (messages.isEmpty() && held.isEmpty()) item { Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) { Cut("mushaf-stand", Modifier.size(150.dp, 121.dp)); Words("لا رسائل بعد", Modifier.padding(top = 16.dp), color = p.head, style = plex(20, 30, FontWeight.Bold)); Words(if (girl) "اكتبي ما تحبّين أن يصل." else "اكتب ما تحبّ أن يصل.", color = p.muted, style = plex(16, 27), textAlign = TextAlign.Center) } }
            }
            if (send != null) {
                val hint = send.s("placeholder") ?: "اكتب رسالتك…"; val style = plex(16, 26); val ready = text.isNotBlank()
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.Bottom) {
                    BasicTextField(text, { Unsent.words[line] = it }, Modifier.weight(1f).semantics { contentDescription = hint }, textStyle = style.copy(color = p.head, textAlign = TextAlign.Start), maxLines = 5, cursorBrush = SolidColor(p.accent)) { field ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(27.dp)).background(air.soft).heightIn(min = 54.dp).padding(horizontal = 18.dp, vertical = 13.dp), Alignment.CenterStart) { if (text.isEmpty()) Words(hint, Modifier.clearAndSetSemantics { }, color = p.muted, style = style); field() }
                    }
                    Spacer(Modifier.width(10.dp))
                    // Refused, it goes back to the field, even when its screen was left meanwhile; and two quick touches say it once.
                    val say = once {
                        val body = (Unsent.words[line] ?: "").trim()
                        if (body.isNotEmpty()) { Unsent.words.remove(line); going += body
                            Api.background.launch { try { Api.command(send.s("name") ?: "", substitute(send.getAsJsonArray("args"), mapOf("text" to body)).asJsonArray); reload(); delay(8000); going -= body } catch (e: ApiError) { toast(e.message ?: ""); going -= body; if (e.code != "queued" && Unsent.words[line].isNullOrBlank()) Unsent.words[line] = body } } }
                    }
                    Box(Modifier.semantics { role = Role.Button }.clip(CircleShape).background(if (ready) Brand.green else air.soft2).pressable(ready, say).size(54.dp), Alignment.Center) { Icon(Icons.AutoMirrored.Filled.Send, "إرسال", tint = if (ready) Brand.navy else p.muted, modifier = Modifier.size(23.dp).graphicsLayer { scaleX = -1f }) }
                }
            }
        }
    }
}
