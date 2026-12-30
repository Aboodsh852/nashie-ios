package org.alerteqaa.nashie

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.roundToInt

/*
 * «بستاني» in three dimensions. The scene (garden-scene/scene.js, packed as assets/garden.html) is drawn on the phone and
 * needs no network; everything written or pressed around it is native. A phone that cannot draw it keeps the flat garden.
 */
private val SPECIES = listOf("زيتون", "تين", "رمّان", "نخلة", "عنب")
/** Juz 30 is an olive, 29 a fig, and so on round the five, as on the site. */
fun speciesName(juz: Int) = SPECIES[(30 - juz) % SPECIES.size]
/** What the scene is told of the garden. */
fun gardenScene(b: JsonObject, dark: Boolean, still: Boolean): JsonObject = JsonObject().apply {
    addProperty("held", (b.i("juz") ?: 0).coerceIn(0, 30)); addProperty("part", (b.d("part") ?: 0.0).coerceIn(0.0, 1.0))
    add("decor", JsonArray().apply { b.strings("decor").forEach { add(it) } }); addProperty("dark", dark); addProperty("quiet", still)
}
/** Where a juz stands: held, growing now, or still to be planted. */
fun juzStanding(juz: Int, held: Int, part: Double, girl: Boolean): String = when {
    juz > 30 - held -> if (girl) "حفظتِه، وهذه ثمرته" else "حفظتَه، وهذه ثمرته"
    juz == 30 - held -> "ينمو الآن، ${(part * 100).roundToInt().ar()}٪ منه محفوظ"
    else -> if (girl) "بذرةٌ تنتظر حفظكِ" else "بذرةٌ تنتظر حفظك"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun GardenHost(blocks: List<JsonObject>) {
    val p = LocalPalette.current
    val garden = blocks.first { it.s("type") == "garden" }
    val rest = blocks.filter { it !== garden }
    val harvest = remember(blocks) { harvestLine(null, blocks) }
    val runner = rememberRunner()
    var picked by remember { mutableIntStateOf(0) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val pick: (Int) -> Unit = { juz -> picked = juz; web?.evaluateJavascript("window.gardenPick && window.gardenPick($juz)", null) }
    BackHandler(picked > 0) { pick(0) }
    // The sheet runs on below its peek: clipped here, it does not show behind the dock.
    CompositionLocalProvider(LocalRunner provides runner) { Box(Modifier.fillMaxSize().clipToBounds()) {
        BottomSheetScaffold(
            sheetPeekHeight = 168.dp, containerColor = Color.Transparent, sheetContainerColor = p.card, sheetShadowElevation = 14.dp, sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            sheetDragHandle = { Box(Modifier.padding(vertical = 10.dp).size(42.dp, 5.dp).clip(CircleShape).background(p.line)) },
            sheetContent = {
                Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RankLine(garden); rest.forEach { Block(it) }; harvest?.let { Block(it) }
                }
            },
        ) { inner ->
            Box(Modifier.padding(top = 4.dp).fillMaxSize().padding(bottom = (inner.calculateBottomPadding() - 28.dp).coerceAtLeast(0.dp)).clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))) {
                GardenScene(garden, { web = it }, { picked = it })
                garden.s("wallet")?.takeIf { it.isNotEmpty() }?.let { wallet ->
                    Row(Modifier.align(Alignment.TopEnd).padding(14.dp).clip(CircleShape).background(p.card).pressable(garden.o("walletAction") != null) { runner.perform(garden.o("walletAction")) }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(iconOf("fruit"), null, tint = Brand.greenStrong, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(6.dp)); Text(wallet, color = p.greenInk, style = MaterialTheme.typography.labelLarge)
                    }
                }
                val held = garden.i("juz") ?: 0
                Row(Modifier.align(Alignment.TopStart).padding(14.dp).clip(CircleShape).background(p.card).padding(horizontal = 14.dp, vertical = 9.dp)) { Text(if (held == 0) "أوّل الغرس" else "${held.ar()} من ٣٠ جزءاً", color = p.accent, style = MaterialTheme.typography.labelLarge) }
                AnimatedVisibility(picked > 0, Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = 40.dp), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                    val juz = remember { mutableIntStateOf(picked) }; if (picked > 0) juz.intValue = picked
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile("garden", if (juz.intValue > 30 - held) "green" else "blue"); Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) { Text("الجزء ${juz.intValue.ar()} · ${speciesName(juz.intValue)}", color = p.head, style = MaterialTheme.typography.titleMedium); Text(juzStanding(juz.intValue, held, garden.d("part") ?: 0.0, garden.b("girl")), color = p.muted, style = MaterialTheme.typography.bodySmall) }
                        IconButton({ pick(0) }) { Icon(Icons.Outlined.Close, "اعرض البستان كلّه", tint = p.muted) }
                    }
                }
            }
        }
    } }
}

/** The station reached, and how far the next one is. */
@Composable private fun RankLine(b: JsonObject) {
    val p = LocalPalette.current
    val rank = b.s("rank")?.takeIf { it.isNotEmpty() } ?: return
    val share = (b.d("share") ?: 0.0).toFloat().coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Ring(share, "${(share * 100).roundToInt().ar()}٪", 66.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(rank, color = p.head, style = MaterialTheme.typography.headlineSmall)
            Text(b.s("toNext") ?: b.s("rankLine") ?: "", color = p.greenInk, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable private fun GardenScene(b: JsonObject, onView: (WebView?) -> Unit, onPick: (Int) -> Unit) {
    val p = LocalPalette.current; val still = rememberStill()
    var ready by remember { mutableStateOf(false) }
    var drawn by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<WebView?>(null) }
    val told = gardenScene(b, p.dark, still).toString()
    val picked by rememberUpdatedState(onPick)
    LaunchedEffect(ready, told, view) { if (ready) view?.evaluateJavascript("window.gardenSet($told)", null) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        val watch = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) view?.onPause() else if (event == Lifecycle.Event.ON_RESUME) { view?.onResume(); view?.evaluateJavascript("window.gardenPause && window.gardenPause(false)", null) } }
        owner.lifecycle.addObserver(watch); onDispose { owner.lifecycle.removeObserver(watch) }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(if (p.dark) listOf(Brand.navy, Brand.blueStrong) else listOf(Color(0xFF7DB4F0), Color(0xFFD3E6FB))))) {
        if (!failed) AndroidView({ context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
                val main = Handler(Looper.getMainLooper())
                addJavascriptInterface(object {
                    @JavascriptInterface fun postMessage(text: String) { main.post {
                        val event = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull() ?: return@post
                        when (event.s("type")) { "ready" -> ready = true; "drawn" -> drawn = true; "select" -> picked(event.i("juz") ?: 0); "failed" -> failed = true }
                    } }
                }, "Garden")
                // The scene never leaves the app.
                webViewClient = object : WebViewClient() { override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true }
                // A finger on the garden turns it; the page around it does not take the gesture.
                setOnTouchListener { v, event -> v.parent?.requestDisallowInterceptTouchEvent(event.actionMasked != android.view.MotionEvent.ACTION_UP); false }
                loadUrl("file:///android_asset/garden.html")
                view = this; onView(this)
            }
        }, Modifier.fillMaxSize().semantics { contentDescription = "بستانٌ ثلاثيّ الأبعاد فيه ${(b.i("juz") ?: 0).ar()} من ٣٠ شجرة. اضغط شجرةً لتعرف جزءها." }, onRelease = { onView(null); it.removeJavascriptInterface("Garden"); it.destroy() })
        // Until the first frame is drawn, and on a phone that cannot draw it, the flat garden.
        AnimatedVisibility(!drawn || failed, enter = fadeIn(), exit = fadeOut(tween(700))) { FlatGarden(b, Modifier.fillMaxSize()) }
    }
}
