package org.alerteqaa.nashie

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/* ——— The first opening ever, before the door: three pages, once ——— */
private class Opening(val art: String, val title: String, val line: String)
private val OPENINGS = listOf(
    Opening("halaqa", "حلقةٌ وصحبة", "معلّمٌ ورفاقٌ على كتاب الله، ولكلٍّ مكانه في الدائرة."),
    Opening("welcome-quran", "مصحفٌ يعرف وِردك", "يُفتح على مقرّر اليوم، بصوت القارئ، ويحفظ مواضع المراجعة."),
    Opening("welcome-family", "والأهل معك خطوةً خطوة", "الحضور والتقرير وكلمة المعلّم تصل البيت."),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun Welcome(start: Int = 0, done: () -> Unit) {
    val p = LocalPalette.current; val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = start) { OPENINGS.size }
    val last = pager.currentPage == OPENINGS.lastIndex
    Column(Modifier.fillMaxSize().background(airs(p).page).systemBarsPadding().padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
            Box(Modifier.clip(CircleShape).pressable(onClick = done).heightIn(min = 48.dp).padding(horizontal = 18.dp), Alignment.Center) { Text("تخطَّ", color = p.muted, style = MaterialTheme.typography.labelLarge) }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { it }) { index ->
            val page = OPENINGS[index]
            BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
                Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ArtCard(page.art, Modifier.fillMaxWidth().height((this@BoxWithConstraints.maxHeight * 0.56f).coerceIn(180.dp, 400.dp)), 36.dp, 20.dp)
                    Text(page.title, Modifier.padding(top = 26.dp), color = p.head, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                    Text(page.line, Modifier.padding(top = 6.dp), color = p.muted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
        }
        Row(Modifier.padding(vertical = 18.dp).clearAndSetSemantics { contentDescription = "صفحة ${(pager.currentPage + 1).ar()} من ${OPENINGS.size.ar()}" }, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OPENINGS.indices.forEach { index ->
                val here = index == pager.currentPage
                val wide by animateDpAsState(if (here) 26.dp else 9.dp, tween(240), label = "dot"); val fill by animateColorAsState(if (here) Brand.greenStrong else p.accentSoft, tween(240), label = "dot")
                Box(Modifier.size(wide, 9.dp).clip(CircleShape).background(fill))
            }
        }
        BrandButton(if (last) "إلى الدخول" else "التالي", Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 24.dp)) { if (last) done() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
    }
}
