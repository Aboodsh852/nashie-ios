package org.alerteqaa.nashie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import java.util.concurrent.ConcurrentHashMap

/*
 * A medal of the programme's own: a bead of the logo's blue on a thread, with a sign for what earned it. No star, and no
 * lock: one still on its way is the same bead, drawn in dots.
 */
private val SIGNS = mapOf(
    "drop" to "M 12 22 a 7 7 0 0 0 7 -7 c 0 -5 -7 -13 -7 -13 S 5 10 5 15 a 7 7 0 0 0 7 7 Z", "tick" to "M 20 6 L 9 17 l -5 -5", "links" to "M 9 17 H 7 A 5 5 0 0 1 7 7 h 2 M 15 7 h 2 a 5 5 0 1 1 0 10 h -2 M 8 12 h 8",
    "full" to "M 12 21 a 9 9 0 1 0 0 -18 a 9 9 0 0 0 0 18 Z M 12 16 a 4 4 0 1 0 0 -8 a 4 4 0 0 0 0 8 Z", "repeat" to "M 17 2 l 4 4 l -4 4 M 3 11 v -1 a 4 4 0 0 1 4 -4 h 14 M 7 22 l -4 -4 l 4 -4 M 21 13 v 1 a 4 4 0 0 1 -4 4 H 3",
    "book" to "M 4 19.5 A 2.5 2.5 0 0 1 6.5 17 H 20 V 2 H 6.5 A 2.5 2.5 0 0 0 4 4.5 z M 4 19.5 A 2.5 2.5 0 0 0 6.5 22 H 20 v -5", "seat" to "M 3 15 a 9 4 0 1 0 18 0 a 9 4 0 1 0 -18 0 M 12 11 a 3.5 3.5 0 1 0 0 -7 a 3.5 3.5 0 0 0 0 7",
    "mushaf" to "M 12 7 v 14 M 3 18 a 1 1 0 0 1 -1 -1 V 4 a 1 1 0 0 1 1 -1 h 5 a 4 4 0 0 1 4 4 a 4 4 0 0 1 4 -4 h 5 a 1 1 0 0 1 1 1 v 13 a 1 1 0 0 1 -1 1 h -6 a 3 3 0 0 0 -3 3 a 3 3 0 0 0 -3 -3 z", "flag" to "M 4 22 V 4 M 4 15 s 1 -1 4 -1 s 5 2 8 2 s 4 -1 4 -1 V 3 s -1 1 -4 1 s -5 -2 -8 -2 s -4 1 -4 1",
    "halaqa" to "M 16 21 v -2 a 4 4 0 0 0 -4 -4 H 6 a 4 4 0 0 0 -4 4 v 2 M 9 11 a 4 4 0 1 0 0 -8 a 4 4 0 0 0 0 8 Z M 22 21 v -2 a 4 4 0 0 0 -3 -3.87 M 16 3.13 a 4 4 0 0 1 0 7.75", "road" to "M 6 21 a 2 2 0 1 0 0 -4 a 2 2 0 0 0 0 4 Z M 18 7 a 2 2 0 1 0 0 -4 a 2 2 0 0 0 0 4 Z M 8 19 h 7 a 4 4 0 0 0 0 -8 H 9 a 4 4 0 0 1 0 -8 h 7",
    "house" to "M 3 10 a 2 2 0 0 1 0.7 -1.5 l 7 -6 a 2 2 0 0 1 2.6 0 l 7 6 A 2 2 0 0 1 21 10 v 9 a 2 2 0 0 1 -2 2 H 5 a 2 2 0 0 1 -2 -2 z M 9 21 v -8 h 6 v 8", "heart" to "M 19 14 c 1.5 -1.5 3 -3.2 3 -5.5 A 5.5 5.5 0 0 0 16.5 3 c -1.8 0 -3 0.5 -4.5 2 c -1.5 -1.5 -2.7 -2 -4.5 -2 A 5.5 5.5 0 0 0 2 8.5 c 0 2.3 1.5 4 3 5.5 l 7 7 Z",
    "headphones" to "M 3 14 h 3 a 2 2 0 0 1 2 2 v 3 a 2 2 0 0 1 -2 2 H 5 a 2 2 0 0 1 -2 -2 v -7 a 9 9 0 0 1 18 0 v 7 a 2 2 0 0 1 -2 2 h -1 a 2 2 0 0 1 -2 -2 v -3 a 2 2 0 0 1 2 -2 h 3", "up" to "M 4 17 l 6 -6 l 4 4 l 6 -8 M 14 7 h 6 v 6",
    "ribbon" to "M 12 15 a 6 6 0 1 0 0 -12 a 6 6 0 0 0 0 12 Z M 8.5 14 L 7 22 l 5 -3 l 5 3 l -1.5 -8",
)
private val OF = mapOf("أوّل الغيث" to "drop", "الإتقان" to "tick", "سلسلة الهمّة" to "links", "يوم الكمال" to "full", "حارس المراجعة" to "repeat", "رفيق المتن" to "book", "البكور" to "seat", "جزءٌ جديد" to "mushaf", "صاحب التحدّي" to "flag", "نجم الحلقة" to "halaqa", "رحلة الموسم" to "road", "شريك البيت" to "house", "اليد العليا" to "heart", "المستعدّ" to "headphones", "النهضة" to "up")
/** The sign a medal bears, by its title; one that is not known bears a ribbon. */
internal fun signOf(title: String?): String = OF[title?.trim()] ?: "ribbon"
private val made = ConcurrentHashMap<String, Path>()
private fun sign(name: String): Path = made.getOrPut(name) { PathParser().parsePathString(SIGNS[name] ?: SIGNS.getValue("ribbon")).toPath() }

/** The medal itself, in a box of sixty-six. */
internal fun DrawScope.medal(what: String, has: Boolean, page: Color, at: Offset, wide: Float) {
    val k = wide / 66f; val c = Offset(at.x + 33 * k, at.y + 33 * k); drawCircle(page, 32 * k, c)
    if (has) {
        drawCircle(Brand.blue, 29 * k, c)
        withTransform({ translate(at.x, at.y); scale(k, k, Offset.Zero) }) { drawPath(SHADE, Brand.blueStrong) }
        drawCircle(Brand.green, 23 * k, c, style = Stroke(2.4f * k))
    } else drawCircle(Brand.blue300, 28 * k, c, style = Stroke(2.4f * k, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f * k, 6.2f * k))))
    val z = 25f / 24f
    withTransform({ translate(at.x + 20.5f * k, at.y + 20.5f * k); scale(k * z, k * z, Offset.Zero) }) { drawPath(sign(what), if (has) Color.White else Brand.blue300, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}
private val SHADE by lazy { PathParser().parsePathString("M 33 4 A 29 29 0 0 1 33 62 C 44 50 44 16 33 4 Z").toPath() }
@Composable internal fun MedalDisc(title: String?, has: Boolean, size: Dp = 66.dp, modifier: Modifier = Modifier) { val page = airs(LocalPalette.current).page; Canvas(modifier.size(size)) { medal(signOf(title), has, page, Offset.Zero, this.size.width) } }

/** Those he has, three on a thread; then, under a heading of their own, those on their way. */
@Composable internal fun MedalRows(rows: List<JsonObject>) {
    val (has, waits) = rows.partition { it.s("tone") != "muted" }
    Column(Modifier.fillMaxWidth()) {
        if (has.isNotEmpty()) MedalThread(has, true)
        if (waits.isNotEmpty()) { if (has.isNotEmpty()) { Head("في الطريق", top = 28.dp); Spacer(Modifier.height(10.dp)) }; MedalThread(waits, false) }
    }
}
@Composable private fun MedalThread(rows: List<JsonObject>, has: Boolean) {
    val p = LocalPalette.current; val air = airs(p); val letters = LocalDensity.current.fontScale; val most = if (letters >= 1.5f) 2 else 3; val thread = if (has) air.greenSoft else air.line
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(24.dp)) { rows.chunked(most).forEach { line ->
        Row(Modifier.fillMaxWidth().drawBehind { drawRect(thread, Offset(0f, 31.5f.dp.toPx()), Size(size.width, 3.dp.toPx())) }) {
            line.forEach { m -> val rank = m.s("trailing")
                Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = listOfNotNull(m.s("title"), m.s("sub"), if (has) rank else "في الطريق").joinToString("، ") }.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    MedalDisc(m.s("title"), has)
                    Words(m.s("title") ?: "", Modifier.padding(top = 8.dp), color = if (has) p.head else p.muted, style = plex(14.5f, 21, FontWeight.Bold), textAlign = TextAlign.Center); Words(m.s("sub") ?: "", color = p.muted, style = plex(12.5f, 18), textAlign = TextAlign.Center)
                    // The first rank is what earning it means: only from the second up is it written.
                    if (has && rank != null && rank != "المرتبة ١") Words(rank, color = p.accent, style = plex(13, 20, FontWeight.SemiBold), textAlign = TextAlign.Center)
                } }
            repeat(most - line.size) { Spacer(Modifier.weight(1f)) }
        }
    } }
}
