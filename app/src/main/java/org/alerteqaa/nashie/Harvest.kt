package org.alerteqaa.nashie

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/* ——— «حصادي»: what was gathered, one thing at a time, turned by hand; then a picture of it to share ——— */

/** One page: what it is about, its figure with its noun, what the figure means, and how full its ring is. */
class Gathered(val top: String, val big: String, val unit: String, val sub: String, val icon: String, val share: Float) { val said: String get() = if (unit.isEmpty()) big else "$big $unit" }

/** A count written by the server as «١٤٦ ثمرة», «ثمرتان» or «ثمرةٌ واحدة»; null when it is not one. */
private fun countIn(text: String?, one: String, two: String): Int? = text?.trim()?.let { numberIn(it.substringBefore(' ')) ?: if (it.startsWith(two)) 2 else if (it.startsWith(one)) 1 else null }
/** The figure of a page: for one and two the noun says the number by itself. */
private fun figured(top: String, n: Int, one: String, two: String, few: String, many: String, sub: String, icon: String, share: Float) = if (n <= 2) Gathered(top, nounOf(n, one, two, few, many), "", sub, icon, share) else Gathered(top, n.ar(), nounOf(n, one, two, few, many), sub, icon, share)

/** The pages read from what the server says: the student's garden, or the child's file. What is not found, or is still nothing, has no page. */
fun gatheredIn(blocks: List<JsonObject>): List<Gathered> {
    val garden = blocks.firstOrNull { it.s("type") == "garden" }
    if (garden != null) {
        val girl = garden.b("girl"); val juz = (garden.i("juz") ?: 0).coerceIn(0, 30); val part = ((garden.d("part") ?: 0.0) * 100).roundToInt().coerceIn(0, 100)
        val fruits = countIn(garden.s("wallet"), "ثمرة", "ثمرتان") ?: 0
        val medals = countIn(blocks.flatMap { it.a("rows") }.firstOrNull { it.s("id") == "medals" }?.s("sub"), "وسام", "وسامان") ?: 0
        val rank = garden.s("rank")?.takeIf { it.isNotBlank() }
        return listOfNotNull(
            if (juz > 0) figured(if (girl) "حفظتِ من كتاب الله" else "حفظت من كتاب الله", juz, "جزءٌ واحد", "جزءان", "أجزاء", "جزءاً", if (juz == 30) "القرآن كلّه، والحمد لله" else if (part > 0) "و${part.ar()}٪ من الجزء الذي بعده" else "", "mushaf", juz / 30f)
            else if (part > 0) Gathered(if (girl) "حفظتِ من جزئكِ الأوّل" else "حفظت من جزئك الأوّل", "${part.ar()}٪", "", "وأوّل الغيث قطرة", "mushaf", part / 100f) else null,
            if (fruits > 0) figured(if (girl) "في سلّتكِ الآن" else "في سلّتك الآن", fruits, "ثمرةٌ واحدة", "ثمرتان", "ثمرات", "ثمرةً", if (girl) "كلّ ثمرةٍ من عملٍ أتممتِه" else "كلّ ثمرةٍ من عملٍ أتممته", "fruit", 1f) else null,
            if (medals > 0) figured(if (girl) "نلتِ من الأوسمة" else "نلت من الأوسمة", medals, "وسامٌ واحد", "وسامان", "أوسمة", "وساماً", if (girl) "على ما أتقنتِ وثابرتِ" else "على ما أتقنت وثابرت", "medal", 1f) else null,
            if (rank != null) Gathered(if (girl) "منزلتكِ في البستان" else "منزلتك في البستان", rank, "", garden.s("toNext") ?: garden.s("rankLine") ?: "", "garden", (garden.d("share") ?: 0.0).toFloat().coerceIn(0f, 1f)) else null,
        )
    }
    val stats = blocks.filter { it.s("type") == "stats" }.flatMap { it.a("items") }
    fun stat(label: String): Int? = stats.firstOrNull { it.s("label") == label }?.s("value")?.let { numberIn(it.trim().removeSuffix("٪").removeSuffix("%")) }?.takeIf { it > 0 }
    val meter = blocks.firstOrNull { it.s("type") == "meter" }
    val next = meter?.let { m -> val percent = ((m.d("value") ?: 0.0) * 100 / (m.d("max") ?: 100.0).coerceAtLeast(1.0)).roundToInt(); if (percent > 0) "و${percent.coerceAtMost(100).ar()}٪ " + (m.s("label") ?: "").replace("نحو", "من") else null } ?: ""
    return listOfNotNull(
        stat("الأجزاء")?.let { figured("المحفوظ من كتاب الله", it, "جزءٌ واحد", "جزءان", "أجزاء", "جزءاً", if (it >= 30) "القرآن كلّه، والحمد لله" else next, "mushaf", it / 30f) },
        stat("الحضور")?.let { Gathered("حضور اللقاءات", "${it.ar()}٪", "", "من لقاءات الحلقة", "halaqa", it / 100f) },
        stat("المتوسط")?.let { Gathered("متوسط الدرجات", it.ar(), "من ١٠٠", "في لقاءات الحلقة", "star", it / 100f) },
        stat("السلسلة")?.let { figured("بلا انقطاع", it, "لقاءٌ واحد", "لقاءان", "لقاءات", "لقاءً", "لقاءاتٌ متتاليةٌ في الحلقة", "calendar", 1f) },
    )
}
/** A daughter's file is written in the feminine, and nowhere else says so. */
private fun daughterIn(blocks: List<JsonObject>): Boolean {
    blocks.firstOrNull { it.s("type") == "kids" }?.a("items")?.firstOrNull { it.b("selected") }?.let { return it.b("girl") }
    return blocks.flatMap { it.a("rows") }.any { row -> listOfNotNull(row.s("title"), row.s("sub")).any { "تراجعها" in it || "تطلبها" in it || "تدخل به" in it } }
}
/** What the book is opened with; null when there is too little for a book. */
fun harvestOf(title: String?, blocks: List<JsonObject>): JsonObject? {
    if (gatheredIn(blocks).size < 2) return null
    val garden = blocks.firstOrNull { it.s("type") == "garden" }
    return JsonObject().apply {
        addProperty("name", garden?.s("name") ?: title?.removePrefix("ملف ") ?: ""); addProperty("parent", garden == null); addProperty("girl", garden?.b("girl") ?: daughterIn(blocks))
        add("blocks", JsonArray().apply { blocks.filter { it.s("type") in setOf("garden", "stats", "meter", "rows") }.forEach { add(it) } })
    }
}
/** The line that opens it, at the foot of the garden's sheet and of the child's file. */
fun harvestLine(title: String?, blocks: List<JsonObject>): JsonObject? {
    val book = harvestOf(title, blocks) ?: return null
    val parent = book.b("parent"); val name = if (parent) "حصاد ${book.s("name")}" else "حصادي"
    val row = JsonObject().apply {
        addProperty("id", "harvest"); addProperty("title", name); addProperty("sub", if (parent) "ما جُمع حتى اليوم، صفحةً صفحة" else if (book.b("girl")) "ما جمعتِه، صفحةً صفحة" else "ما جمعته، صفحةً صفحة"); addProperty("icon", "sprout"); addProperty("tone", "green")
        add("action", JsonObject().apply { addProperty("type", "harvest"); addProperty("title", name); add("harvest", book) })
    }
    return JsonObject().apply { addProperty("type", "rows"); add("rows", JsonArray().apply { add(row) }) }
}

@Composable internal fun HarvestScreen(book: JsonObject) {
    val nav = LocalNav.current; val p = LocalPalette.current; val still = rememberStill()
    val pages = remember(book) { gatheredIn(book.a("blocks")) }
    var at by remember { mutableIntStateOf(0) }
    val last = at >= pages.size
    Column(Modifier.fillMaxSize().background(airs(p).page).systemBarsPadding().padding(horizontal = 14.dp).padding(top = 10.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundTool(Icons.Outlined.Close, "إغلاق الحصاد") { nav.pop() }
            Row(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "صفحة ${(at + 1).ar()} من ${(pages.size + 1).ar()}" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (i in 0..pages.size) Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(if (i <= at) Brand.green else airs(p).soft2)) }
        }
        Spacer(Modifier.height(10.dp))
        // A touch on the page turns it: forward, or back from its right edge. A finger that rests on it holds it, and turns nothing when it is lifted.
        Box(Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(DeepBlue).then(if (last) Modifier else Modifier.pointerInput(pages.size) { detectTapGestures(onLongPress = { }, onTap = { spot -> if (spot.x > size.width * 0.7f) { if (at > 0) at-- } else if (at < pages.size) at++ }) })) {
            AnimatedContent(at, Modifier.fillMaxSize(), label = "harvest", transitionSpec = { val side = if (targetState > initialState) -1 else 1; if (still) fadeIn(snap()) togetherWith fadeOut(snap()) else (slideInHorizontally(tween(320)) { side * it / 5 } + fadeIn(tween(320))) togetherWith (slideOutHorizontally(tween(220)) { -side * it / 7 } + fadeOut(tween(160))) }) { index ->
                val page = pages.getOrNull(index)
                if (page != null) HarvestPage(page) else HarvestEnd(book, pages)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (at > 0) BrandButton(if (last) "من أوّله" else "السابق", Modifier.weight(0.7f), style = "ghost") { if (last) at = 0 else at-- }
            if (!last) BrandButton("التالي", Modifier.weight(1f)) { at++ } else ShareButton(book, pages, Modifier.weight(1f))
        }
    }
}

@Composable internal fun HarvestPage(page: Gathered) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val round = minOf(maxWidth - 48.dp, maxHeight * 0.56f, 280.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            // A medal is the programme's own wherever it is shown.
            if (page.icon == "medal") MedalDisc(null, true, 52.dp) else Icon(iconOf(page.icon), null, tint = Brand.green, modifier = Modifier.size(34.dp))
            Text(page.top, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Box(Modifier.size(round), Alignment.Center) {
                SlowRing(page.share, Modifier.fillMaxSize())
                // Its size is the ring's own, so that it never runs over it.
                val size = with(LocalDensity.current) { (round * if (page.big.length <= 3) 0.36f else if (page.big.length <= 6) 0.2f else 0.145f).toSp() }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(page.big, color = Color.White, style = MaterialTheme.typography.displaySmall.copy(fontSize = size, lineHeight = size * 1.3f), textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                    if (page.unit.isNotEmpty()) Text(page.unit, color = Brand.green, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                }
            }
            if (page.sub.isNotEmpty()) Text(page.sub, color = Brand.blue100, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}
/** A ring of beads that fills slowly, once, to the share of what is on it. */
@Composable private fun SlowRing(share: Float, modifier: Modifier) {
    val still = rememberStill()
    val filled = remember(share) { Animatable(if (still) share else 0f) }
    LaunchedEffect(share) { if (!still) filled.animateTo(share, tween(1900, easing = FastOutSlowInEasing)) }
    Canvas(modifier) {
        val n = 60; val r = size.minDimension / 2 - 7.dp.toPx()
        for (i in 0 until n) {
            // From the top, towards the left, as Arabic reads.
            val a = -PI / 2 - 2 * PI * i / n; val on = (i + 0.5f) / n <= filled.value
            drawCircle(if (on) Brand.green else Color.White.copy(alpha = 0.2f), (if (on) 4.6f else 3f).dp.toPx(), Offset(center.x + (r * cos(a)).toFloat(), center.y + (r * sin(a)).toFloat()))
        }
    }
}

/** The last page: the very picture that is shared, so that nothing goes out that was not seen. */
@Composable private fun HarvestEnd(book: JsonObject, pages: List<Gathered>) {
    val context = LocalContext.current
    val picture by produceState<Bitmap?>(null, book) { value = withContext(Dispatchers.Default) { runCatching { harvestPicture(context, book, pages) }.getOrNull() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        picture?.let { Image(it.asImageBitmap(), "صورة الحصاد: " + pages.joinToString("، ") { page -> "${page.top} ${page.said}" }, Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(SHEET_W / SHEET_H).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Fit) }
    }
}
/** Before the first picture leaves the phone, what is on it is said and allowed; then it goes where they choose. */
@Composable private fun ShareButton(book: JsonObject, pages: List<Gathered>, modifier: Modifier) {
    val context = LocalContext.current; val toast = LocalToast.current; val scope = rememberCoroutineScope()
    val girl = book.b("girl"); val parent = book.b("parent")
    var asking by remember { mutableStateOf(false) }
    val share: () -> Unit = { scope.launch { val gone = withContext(Dispatchers.Default) { runCatching { sharePicture(context, harvestPicture(context, book, pages)) }.isSuccess }; if (!gone) toast("تعذّرت المشاركة الآن.") } }
    BrandButton(if (!parent && girl) "شاركيها صورةً" else "شاركها صورةً", modifier, "share", "green") { if (Mine.prefs(context).getBoolean("shared", false)) share() else asking = true }
    if (asking) AlertDialog({ asking = false }, title = { Text(if (!parent && girl) "شاركيها صورةً" else "شاركها صورةً", style = MaterialTheme.typography.titleMedium) },
        text = { Text(if (parent) (if (girl) "الصورة فيها اسم ابنتك الأوّل وأرقامها. أشاركها؟" else "الصورة فيها اسم ابنك الأوّل وأرقامه. أشاركها؟") else if (girl) "الصورة فيها اسمكِ الأوّل وأرقامكِ. شاركيها مع أهلكِ." else "الصورة فيها اسمك الأوّل وأرقامك. شاركها مع أهلك.") },
        confirmButton = { TextButton({ asking = false; Mine.prefs(context).edit().putBoolean("shared", true).apply(); share() }) { Text("نعم") } }, dismissButton = { TextButton({ asking = false }) { Text("تراجع") } })
}

private const val SHEET_W = 360f
private const val SHEET_H = 450f
/** The first name, the programme's name and the figures: nothing else is on it. */
fun harvestPicture(context: Context, book: JsonObject, pages: List<Gathered>): Bitmap {
    val girl = book.b("girl"); val pen = Pen(context, (SHEET_W * 3).toInt(), (SHEET_H * 3).toInt(), 3f)
    pen.on.drawRect(RectF(0f, 0f, SHEET_W, SHEET_H), Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(SHEET_W, 0f, 0f, SHEET_H, intArrayOf(Brand.blueDeep.toArgb(), Brand.blue.toArgb(), Brand.blueMid.toArgb()), null, Shader.TileMode.CLAMP) })
    val white = Color.White.toArgb(); val leaf = Brand.green.toArgb(); val right = SHEET_W - 24f
    // The drawing on its pale ground at one side, the names at the other.
    pen.box(24f, 24f, 134f, 150f, 22f, Brand.blue50.toArgb())
    Arts.shown(context, Arts.named("growing", girl))?.let { pen.on.art(it, 34f, 32f, 90f, 110f) }
    pen.box(right - 46f, 24f, right, 72f, 14f, white); pen.mark(right - 39f, 31f, 32f)
    pen.say("ناشئ وناشئة", right - 56f, 36f, 120f, 14f, leaf, 2)
    pen.say(if (book.b("parent")) "حصاد" else "حصادي", right, 82f, 178f, 15f, leaf); pen.say(book.s("name") ?: "", right, 102f, 178f, 30f, white, 2)
    val rows = pages.take(5); val high = 48f; val gap = minOf(10f, (SHEET_H - 24f - 168f - rows.size * high) / (rows.size - 1).coerceAtLeast(1))
    rows.forEachIndexed { index, page ->
        val top = 168f + index * (high + gap)
        pen.box(24f, top, right, top + high, 16f, Color.White.copy(alpha = 0.12f).toArgb())
        pen.say(page.top, right - 16f, top + 15f, 168f, 13.5f, white)
        pen.say(page.said, 24f + 14f + 122f, top + 12f, 122f, 17f, leaf, 2, centred = true)
    }
    return pen.picture
}
fun sharePicture(context: Context, picture: Bitmap) {
    val file = File(File(context.cacheDir, "share").apply { mkdirs() }, "nashie-harvest.png")
    file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, null))
}
