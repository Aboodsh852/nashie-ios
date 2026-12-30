package org.alerteqaa.nashie

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/* ——— «علاماتي»: pages of the mushaf he marks for himself. They stay on the phone ——— */
class Mark(val page: Int, val at: Long)
object Marks {
    private const val MOST = 60
    var list by mutableStateOf(listOf<Mark>()); private set
    fun load(context: Context) { list = read(Mine.prefs(context).getString("marks", null)) }
    fun read(text: String?): List<Mark> = runCatching { JsonParser.parseString(text ?: "[]").asJsonArray.map { it.asJsonObject }.mapNotNull { m -> m.i("page")?.takeIf { it in 1..604 }?.let { Mark(it, m.get("at").asLong) } } }.getOrDefault(emptyList())
    fun written(marks: List<Mark>): String = JsonArray().apply { marks.forEach { m -> add(JsonObject().apply { addProperty("page", m.page); addProperty("at", m.at) }) } }.toString()
    /** The page marked if it was not, and lifted if it was: the newest first, and the oldest go when there are too many. */
    fun turned(marks: List<Mark>, page: Int, now: Long): List<Mark> = if (marks.any { it.page == page }) marks.filter { it.page != page } else (listOf(Mark(page, now)) + marks).take(MOST)
    fun has(page: Int): Boolean = list.any { it.page == page }
    /** Puts the mark on the page or lifts it; true when it now stands. */
    fun turn(context: Context, page: Int): Boolean { list = turned(list, page, System.currentTimeMillis()); Mine.prefs(context).edit().putString("marks", written(list)).apply(); return has(page) }
}

/** The ribbon of a marked page: it hangs in the margin at the page's upper corner, clear of every word. */
@Composable fun BoxScope.Ribbon(page: Int, wide: Dp) {
    val on = Marks.has(page); val still = rememberStill()
    val drop = remember(page) { Animatable(if (on) 1f else 0f) }
    LaunchedEffect(on) { val end = if (on) 1f else 0f; if (still) drop.snapTo(end) else drop.animateTo(end, spring(dampingRatio = 0.55f, stiffness = 320f)) }
    if (drop.value > 0.02f) Canvas(Modifier.align(Alignment.TopEnd).padding(end = 1.dp).size(wide, 34.dp).semantics { contentDescription = "على هذه الصفحة علامة" }) {
        val foot = size.height * drop.value.coerceIn(0f, 1f); val notch = size.width * 0.6f
        drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, foot); lineTo(size.width / 2, (foot - notch).coerceAtLeast(0f)); lineTo(0f, foot); close() }, Brand.greenStrong)
    }
}

/** The index's third part: each mark opens its page, or is lifted. */
@Composable fun MarkList(modifier: Modifier = Modifier, girl: Boolean, go: (Int) -> Unit) {
    val p = LocalPalette.current; val context = LocalContext.current; val marks = Marks.list
    if (marks.isEmpty()) {
        Column(modifier.fillMaxWidth().padding(top = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ArtCard("mushaf-stand", Modifier.size(150.dp, 112.dp))
            Text("لا علامات بعد", Modifier.padding(top = 14.dp), color = p.head, style = MaterialTheme.typography.titleLarge)
            Text(if (girl) "المسي الشريط أعلى المصحف، فتُحفظ الصفحة هنا." else "المس الشريط أعلى المصحف، فتُحفظ الصفحة هنا.", color = p.muted, style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 30.dp)) {
        items(marks, key = { it.page }) { mark ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.card).pressable { go(mark.page) }.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile("bookmark", "green", 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text("سورة ${SURAHS[surahOf(mark.page)]}", color = p.head, style = MaterialTheme.typography.titleMedium); Text("صفحة ${mark.page.ar()} · ${daySaid(mark.at)}", color = p.muted, style = MaterialTheme.typography.bodySmall) }
                Box(Modifier.size(48.dp).pressable { Marks.turn(context, mark.page) }, Alignment.Center) { Icon(Icons.Outlined.Close, "رفع علامة صفحة ${mark.page.ar()}", tint = p.muted, modifier = Modifier.size(21.dp)) }
            }
        }
    }
}
