package org.alerteqaa.nashie

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class NashieApp : Application(), androidx.work.Configuration.Provider {
    override fun onCreate() {
        super.onCreate()
        Api.init(this); AppLook.init(this); Mine.start(this)
        Api.onLeave = { Mine.forget(this) }
        Api.background.launch(Dispatchers.Default) { Arts.warm(this@NashieApp) }
    }
    /** The quarter-hourly look is set up only when someone asks for it, not at every opening (see the manifest). */
    override val workManagerConfiguration: androidx.work.Configuration get() = androidx.work.Configuration.Builder().build()
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLook.enlarged(newBase))
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A reminder touched while the app is open brings it to its first tab.
        addOnNewIntentListener { intent -> if (intent.action == Notices.FIRST) Door.first++ }
        if (Api.signedIn.value) { runCatching { Remind.arm(this) }; if (!AppLook.met) AppLook.meet(this) }
        setContent {
            NashieTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val signedIn by Api.signedIn.collectAsState()
                    Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) {
                        AnimatedContent(signedIn, label = "door", transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(200)) }) { inside -> if (inside) AppRoot() else Crossfade(AppLook.met, label = "welcome") { met -> if (met) SignIn() else Welcome { AppLook.meet(this@MainActivity) } } }
                    }
                }
            }
        }
    }
    /** What was done with no network, or could not be taken then, goes out each time the app is opened. */
    override fun onStart() { super.onStart(); if (Api.signedIn.value) Api.background.launch { runCatching { Api.flushOutbox() } } }
}

/* ——— One door for everyone ——— */
@Composable internal fun SignIn() {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    var number by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val submit = {
        if (!busy && number.isNotBlank() && password.isNotBlank()) {
            focus.clearFocus(); busy = true; error = null
            scope.launch { try { Api.login(number.trim(), password) } catch (e: ApiError) { error = e.message; haptic.performHapticFeedback(HapticFeedbackType.LongPress) } finally { busy = false } }
        }
        Unit
    }
    val still = rememberStill()
    val rise = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 70f)) }
    val context = LocalContext.current
    val join = remember { mutableStateOf<JsonObject?>(null) }
    // As the site opens: the name in the logo's two colours, its line drawn in ink, its promise between two leaves; then the form.
    Box(Modifier.fillMaxSize().brandPage(p), Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 22.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            // The mark's own blue is lost on the night's paper: there it stands on white, as in the bar of every screen.
            Image(painterResource(R.drawable.nashie_mark), null, Modifier.size(84.dp).graphicsLayer { alpha = rise.value.coerceIn(0f, 1f); scaleX = 0.8f + 0.2f * rise.value; scaleY = scaleX }.then(if (p.dark) Modifier.clip(CircleShape).background(Color.White).padding(15.dp) else Modifier))
            Spacer(Modifier.height(10.dp))
            BrandName(rise.value)
            Spacer(Modifier.height(24.dp))
            Column(Modifier.graphicsLayer { translationY = (1f - rise.value) * 40.dp.toPx(); alpha = rise.value.coerceIn(0f, 1f) }.fillMaxWidth().shadow(if (p.dark) 0.dp else 16.dp, RoundedCornerShape(28.dp), spotColor = Brand.navy.copy(alpha = 0.25f)).clip(RoundedCornerShape(28.dp)).background(p.card).padding(20.dp)) {
                Text("الدخول إلى حسابك", style = MaterialTheme.typography.headlineSmall, color = p.head)
                Spacer(Modifier.height(14.dp))
                Field(number, { number = it; error = null }, "رقم الدخول", KeyboardType.Number, ImeAction.Next)
                Text("للأهل والطلاب: رقم الطالب الأكاديمي", Modifier.padding(start = 6.dp, top = 5.dp), style = MaterialTheme.typography.bodySmall, color = p.muted)
                Spacer(Modifier.height(12.dp))
                Field(password, { password = it; error = null }, "كلمة المرور أو الرمز", KeyboardType.Password, ImeAction.Done, onDone = submit, secret = !shown, trailing = {
                    IconButton({ shown = !shown }) { Icon(if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (shown) "إخفاء" else "إظهار", tint = p.muted) }
                })
                AnimatedVisibility(error != null) { Text(error ?: "", Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(p.accentSoft).padding(12.dp), style = MaterialTheme.typography.titleSmall, color = p.accent) }
                Spacer(Modifier.height(18.dp))
                BrandButton(if (busy) "لحظة…" else "دخول", Modifier.fillMaxWidth(), enabled = !busy && number.isNotBlank() && password.isNotBlank(), onClick = submit)
            }
            Spacer(Modifier.height(14.dp))
            // A server that does not offer the form to apps yet has it on its site.
            BrandButton("طلب انضمامٍ جديد", Modifier.fillMaxWidth(), style = "ghost", enabled = !busy) {
                scope.launch { busy = true; try { join.value = Api.joinForm(); if (join.value == null) runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Api.base + "/register"))) } } catch (e: ApiError) { error = e.message } finally { busy = false } }
            }
            Text("نسيت كلمة المرور؟ تعيدها لك الإدارة، ورمز الطالب يضعه وليّ أمره.", Modifier.padding(top = 14.dp, start = 12.dp, end = 12.dp), style = MaterialTheme.typography.bodySmall, color = p.muted, textAlign = TextAlign.Center)
        }
    }
    // The application makes the family's account; they are signed in with the number it is given.
    FormSheet(join) { action, values ->
        try {
            val answer = Api.rest(action.s("method") ?: "POST", action.s("path") ?: "", substitute(action.o("body") ?: JsonObject(), values).asJsonObject)
            answer.o("result")?.s("number")?.let { Api.login(it, values["password"] as? String ?: "") }; null
        } catch (e: ApiError) { e.message ?: "تعذّر إرسال الطلب الآن" }
    }
}

/** «ناشئ» in blue, «وناشئة» in green with two strokes of ink under it, and the promise between two leaves. */
@Composable fun BrandName(drawn: Float) {
    val p = LocalPalette.current
    val blue = if (p.dark) Brand.blue200 else Brand.blue
    val size = MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp, lineHeight = 58.sp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("ناشئ", style = size, color = blue); Spacer(Modifier.width(10.dp))
        Text("وناشئة", Modifier.drawBehind {
            val w = this.size.width; val y = this.size.height * 0.93f; val shown = ((drawn - 0.3f) / 0.7f).coerceIn(0f, 1f)
            clipRect(left = w * (1 - shown)) {
                drawPath(Path().apply { moveTo(w * 1.02f, y); cubicTo(w * 0.72f, y - 7.dp.toPx(), w * 0.34f, y - 7.dp.toPx(), -w * 0.02f, y) }, Brand.green, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                drawPath(Path().apply { moveTo(w * 0.92f, y + 5.dp.toPx()); cubicTo(w * 0.65f, y, w * 0.4f, y, w * 0.13f, y + 5.dp.toPx()) }, Brand.green.copy(alpha = 0.55f), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
            }
        }, style = size, color = Brand.green)
    }
    Spacer(Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(topStartPercent = 0, topEndPercent = 78, bottomEndPercent = 0, bottomStartPercent = 78)).background(Brand.green))
        Text("بناء الشخصية", style = MaterialTheme.typography.titleMedium, color = blue)
        Text("المسلمة", style = MaterialTheme.typography.titleMedium, color = if (p.dark) Brand.green else Brand.greenStrong)
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(topStartPercent = 78, topEndPercent = 0, bottomEndPercent = 78, bottomStartPercent = 0)).background(blue))
    }
}

@Composable fun Field(value: String, onChange: (String) -> Unit, label: String, type: KeyboardType = KeyboardType.Text, ime: ImeAction = ImeAction.Next, onDone: (() -> Unit)? = null, secret: Boolean = false, singleLine: Boolean = true, placeholder: String? = null, trailing: (@Composable () -> Unit)? = null, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, placeholder = placeholder?.let { { Text(it) } }, singleLine = singleLine, minLines = if (singleLine) 1 else 3, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ime), keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }), visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None, trailingIcon = trailing,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedContainerColor = p.card, unfocusedContainerColor = p.card, cursorColor = p.accent, focusedLabelColor = p.accent, unfocusedLabelColor = p.muted, focusedTextColor = p.ink, unfocusedTextColor = p.ink))
}

/* ——— The tabs, each with its own road ——— */
data class Route(val id: String, val title: String? = null, val params: Map<String, String> = emptyMap(), val native: JsonObject? = null, val kind: String = "screen")
class Nav(start: String) {
    val stacks = mutableStateMapOf<String, List<Route>>()
    var tab by mutableStateOf(start)
    var forward by mutableStateOf(true)
    /** The child or the halaqa chosen on one tab is the one the others open on. */
    private val chosen = mutableStateMapOf<String, String>()
    private fun root(id: String) = Route(id, params = SHARED.filter { (key, tabs) -> id in tabs && key in chosen }.keys.associateWith { chosen.getValue(it) })
    val stack: List<Route> get() = stacks[tab] ?: listOf(root(tab))
    /** Two quick touches open a place once. */
    fun push(route: Route) { if (stack.last() == route) return; forward = true; stacks[tab] = stack + route }
    fun pop(): Boolean { if (stack.size <= 1) return false; forward = false; stacks[tab] = stack.dropLast(1); return true }
    fun replaceParam(key: String, value: String) {
        val top = stack.last(); stacks[tab] = stack.dropLast(1) + top.copy(params = top.params + (key to value))
        if (key in SHARED) { chosen[key] = value; SHARED.getValue(key).filter { it != tab }.forEach { stacks.remove(it) } }
    }
    fun select(id: String) { forward = true; if (tab == id) stacks[id] = listOf(root(id)) else tab = id }
    /** To a tab as it opens, whatever was open over it. */
    fun home(id: String) { forward = false; stacks[id] = listOf(root(id)); tab = id }
    /** The page reached on the full screen is the one found beneath it. */
    fun beneath(page: Int) {
        val at = stack.size - 2; val under = stack.getOrNull(at) ?: return
        if (under.kind == "page" && under.native?.i("page") != page) stacks[tab] = stack.toMutableList().also { it[at] = under.copy(native = JsonObject().apply { addProperty("page", page) }) }
    }
    private companion object { val SHARED = mapOf("student" to setOf("home", "file", "notebook"), "halaqa" to setOf("today", "halaqa")) }
}
val LocalNav = compositionLocalOf<Nav> { error("no nav") }
val LocalToast = compositionLocalOf<(String) -> Unit> { {} }
val LocalShell = compositionLocalOf<JsonObject?> { null }
/** Something was finished: a moment of joy over whatever is open. */
val LocalCheer = compositionLocalOf<() -> Unit> { {} }

@Composable internal fun AppRoot() {
    val p = LocalPalette.current
    var shell by remember { mutableStateOf(Api.cached("shell")?.o("shell")) }
    // Drawn again in another size of letters, it stays where it was.
    var nav by remember { mutableStateOf<Nav?>(Door.nav.also { Door.nav = null } ?: shell?.s("home")?.let(::Nav)) }
    var toast by remember { mutableStateOf<Toast?>(null) }
    var toasted by remember { mutableStateOf(Toast("")) }
    var cheers by remember { mutableIntStateOf(0) }
    val online by Api.online.collectAsState()
    val onShell: (JsonObject) -> Unit = { next -> shell = next; if (nav == null) nav = Nav(next.s("home") ?: "today") }
    LaunchedEffect(toast) { toast?.let { said -> toasted = said; delay(if (said.undo != null) 6000L else if (said.text.length > 40) 5000L else 2600L); toast = null } }
    LaunchedEffect(Door.first, nav) { val here = nav; if (Door.first > 0 && here != null) { Door.first = 0; shell?.s("home")?.let(here::home) } }
    LaunchedEffect(online) { if (online) Api.flushOutbox() }
    // The first opening needs the network once; without it, it says so and offers to try again.
    var first by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(first, online) { if (nav == null) { failed = null; try { Api.screen("home", emptyMap(), null)?.o("shell")?.let(onShell) } catch (e: ApiError) { failed = e.message } } }
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
        val watch = object : android.net.ConnectivityManager.NetworkCallback() { override fun onAvailable(network: android.net.Network) { if (!Api.online.value) Api.back() } }
        runCatching { manager?.registerDefaultNetworkCallback(watch) }
        onDispose { runCatching { manager?.unregisterNetworkCallback(watch) } }
    }
    val current = nav
    if (current == null) { Box(Modifier.fillMaxSize().brandPage(p), Alignment.Center) { val why = failed; if (why == null) CircularProgressIndicator(color = p.accent) else Column(horizontalAlignment = Alignment.CenterHorizontally) { Failure(why) { first++ } } }; return }
    // Drawn anew for the phone's own reasons (its letters made larger, two apps side by side), it stays where it was.
    DisposableEffect(current) { onDispose { if (context.activity()?.isChangingConfigurations == true) Door.nav = current } }
    val haptic = LocalHapticFeedback.current
    val offer: (String, () -> Unit) -> Unit = { message, undo -> toast = Toast(message, undo); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    CompositionLocalProvider(LocalNav provides current, LocalToast provides { message: String -> toast = Toast(message); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }, LocalOffer provides offer, LocalHush provides { if (toast?.undo != null) toast = null }, LocalShell provides shell, LocalCheer provides { if (current.tab != shell?.s("home")) cheers++; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }) {
        // On a home what is finished is seen in its own beads and seats, and no stars are thrown over it.
        BackHandler(current.stack.size > 1) { current.pop() }
        TurnRings()
        Column(Modifier.fillMaxSize().background(p.paper)) {
        // Without a network it is said in a strip of its own, over nothing one is reading.
        AnimatedVisibility(!online, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.fillMaxWidth().background(p.accentSoft).statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CloudOff, null, tint = p.accent, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(7.dp)); Text("بلا اتصال؛ تعمل على آخر ما حُفظ", color = p.accent, style = MaterialTheme.typography.labelMedium)
            }
        }
        Box(Modifier.weight(1f).then(if (online) Modifier else Modifier.consumeWindowInsets(WindowInsets.statusBars))) { DockFrame(current, shell) {
                val top = current.tab to current.stack.last()
                // A filter changes what a screen shows, not the screen: only a new place slides in.
                AnimatedContent(top, label = "route", contentKey = { (tab, route) -> "$tab/${current.stacks[tab]?.size ?: 1}/${route.kind}/${route.id}/${route.title}" }, transitionSpec = {
                    val sameTab = initialState.first == targetState.first
                    val sign = if (current.forward) -1 else 1
                    if (!sameTab) {
                        // The tabs lie beside each other in the dock's own order, and a screen comes from the side its tab is on.
                        val order = shell?.a("tabs")?.map { it.s("id") } ?: emptyList()
                        val side = if (order.indexOf(targetState.first) > order.indexOf(initialState.first)) -1 else 1
                        (slideInHorizontally(tween(260)) { side * it / 10 } + fadeIn(tween(220))) togetherWith (slideOutHorizontally(tween(180)) { -side * it / 14 } + fadeOut(tween(120)))
                    }
                    else (slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 500f)) { sign * it / 3 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(180)) { -sign * it / 5 } + fadeOut(tween(140)))
                }) { (_, route) ->
                    RouteView(route, onShell)
                }
                StarBurst(cheers, Modifier.fillMaxSize())
                androidx.compose.animation.AnimatedVisibility(toast != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp + LocalDock.current, start = 24.dp, end = 24.dp), enter = slideInVertically(spring(dampingRatio = 0.7f)) { it } + fadeIn(), exit = fadeOut() + slideOutVertically { it / 2 }) {
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (p.dark) Brand.blueStrong else Brand.navy).then(if (p.dark) Modifier.border(1.dp, Brand.blue300.copy(alpha = 0.5f), RoundedCornerShape(16.dp)) else Modifier).padding(horizontal = 18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text((toast ?: toasted).text, Modifier.weight(1f, fill = false).padding(vertical = 12.dp), color = Color.White, style = MaterialTheme.typography.titleSmall)
                            // What can be taken back is taken back from here, while it is still said.
                            toast?.undo?.let { undo -> Box(Modifier.padding(start = 14.dp).pressable { toast = null; undo() }.heightIn(min = 48.dp).padding(horizontal = 10.dp), Alignment.Center) { Text("تراجع", color = Brand.green, style = MaterialTheme.typography.labelLarge) } }
                        }
                    }
                }
        } }
        }
    }
}

/** Something said in passing, and how to take it back when it can be. */
private class Toast(val text: String, val undo: (() -> Unit)? = null)

/** Where one recites, is recorded, or reads the page alone: a reminder makes no sound over it. */
private val RECITED = setOf("wird", "recite", "full", "voice", "challenge")
/** Every place of the app, by its kind: the server's screens, and what the phone draws by itself. */
@Composable internal fun RouteView(route: Route, onShell: (JsonObject) -> Unit) {
    if (route.kind in RECITED) DisposableEffect(Unit) { Door.alone++; onDispose { Door.alone-- } }
    when (route.kind) {
        "wird", "recite", "page" -> MushafRoute(route, onShell)
        "full" -> FullMushaf(route.native ?: JsonObject())
        "video" -> VideoRoute(route)
        "find" -> FindScreen()
        "voice" -> VoiceScreen(route.native)
        "remind" -> RemindScreen()
        "harvest" -> HarvestScreen(route.native ?: JsonObject())
        "challenge" -> ChallengeScreen(route.native)
        "draw" -> DrawScreen(route.native ?: JsonObject())
        "timer" -> TimerScreen(route.native)
        else -> ScreenHost(route, onShell)
    }
}

/** How much of the screen's foot the dock covers: lists run on beneath it, and end above it. */
val LocalDock = compositionLocalOf { 0.dp }
/** What has a sky of its own reaches the screen's foot, and keeps clear of the phone's bar there by itself. */
private val SKIES = setOf("screen", "challenge", "draw", "timer")
/** A screen with the dock floating over its foot; over a home it fades into the home's own page. */
@Composable internal fun DockFrame(nav: Nav, shell: JsonObject?, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPalette.current
    val ground by animateColorAsState(if (atHome(nav, shell)) airs(p).page else p.paper, tween(240), label = "ground")
    Scaffold(containerColor = ground, contentWindowInsets = WindowInsets(0), bottomBar = { if (nav.stack.last().kind == "screen") Tabs(nav, shell, ground, fades = !(atHome(nav, shell) && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480)) }) { padding ->
        CompositionLocalProvider(LocalDock provides padding.calculateBottomPadding()) { Box(Modifier.fillMaxSize().then(if (nav.stack.last().kind in SKIES) Modifier else Modifier.navigationBarsPadding()), content = content) }
    }
}

/** The floating dock: the tab one is on stands filled, its icon in the logo's green. */
/** [fades]: what runs on beneath the dock fades out before it; not over a sky, on a phone laid on its side, where it would be a white mist on the blue. */
@Composable internal fun Tabs(nav: Nav, shell: JsonObject?, ground: Color = LocalPalette.current.paper, fades: Boolean = true) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val tabs = shell?.a("tabs") ?: emptyList()
    Box(Modifier.fillMaxWidth().then(if (fades) Modifier.background(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.25f to ground.copy(alpha = 0.9f), 0.55f to ground, 1f to ground)) else Modifier).navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 8.dp), Alignment.Center) {
        BoxWithConstraints(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
            // With large text only the chosen tab keeps its word, so that no word is ever cut.
            val roomy = maxWidth / tabs.size.coerceAtLeast(1) >= 64.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
            Row(Modifier.fillMaxWidth().floating(p.dark).clip(RoundedCornerShape(26.dp)).background(airs(p).dock).border(1.dp, Brand.blue300.copy(alpha = 0.18f), RoundedCornerShape(26.dp)).padding(5.dp)) {
                tabs.forEach { tab ->
                    val id = tab.s("id") ?: return@forEach
                    val active = nav.tab == id
                    val fill by animateColorAsState(if (active) Brand.blue else Color.Transparent, tween(240), label = "fill")
                    val grow by animateFloatAsState(if (active) 1.08f else 1f, spring(dampingRatio = 0.5f), label = "grow")
                    val badge = tab.i("badge") ?: 0
                    Column(Modifier.weight(if (active && !roomy) 1.7f else 1f).clip(RoundedCornerShape(21.dp)).background(fill).selectable(active, role = Role.Tab) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); nav.select(id) }.semantics { contentDescription = (tab.s("label") ?: "") + if (badge > 0) "، ${badge.ar()}" else "" }.heightIn(min = 60.dp).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                        Box {
                            Icon(iconOf(tab.s("icon")), null, tint = if (active) Brand.green else p.muted, modifier = Modifier.size(25.dp).graphicsLayer { scaleX = grow; scaleY = grow })
                            if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-5).dp).clip(CircleShape).background(if (active) Color.White else Brand.green).padding(horizontal = 5.dp)) { Text(badge.ar(), color = if (active) Brand.blue else Brand.navy, style = MaterialTheme.typography.labelSmall) }
                        }
                        if (active || roomy) Text(tab.s("label") ?: "", style = MaterialTheme.typography.labelSmall, color = if (active) Color.White else p.muted, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/* ——— A screen: what was last seen at once, what is new as soon as it arrives ——— */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ScreenHost(route: Route, onShell: (JsonObject) -> Unit) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val key = remember(route) { Api.keyOf(route.id, route.params) }
    var data by remember { mutableStateOf<JsonObject?>(null) }
    var dataKey by remember { mutableStateOf<String?>(null) }
    // Under a new filter the last list stays until its own arrives, unless the phone already has it.
    remember(key) { Api.cached(key)?.let { data = withWaiting(it, Api.waiting()); dataKey = key }; key }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val reload: () -> Unit = { tick++ }
    // What one touch does to many rows is shown at once, and stands until the server's own answer.
    val ahead = remember(key) { mutableStateOf<Set<String>>(emptySet()) }
    val open by rememberUpdatedState(key)
    val desk = remember(key) { arrayOfNulls<Desk>(1) }
    val take: (JsonObject) -> Unit = { fresh -> if (open == key) { data = fresh; dataKey = key; error = null; if (desk[0]?.busy != true) ahead.value = emptySet(); if (route.id != "account") { fresh.o("shell")?.let(onShell); Mine.arrived(context, fresh) } } }
    if (desk[0] == null) desk[0] = Desk(ahead) { runCatching { Api.screen(route.id, route.params, null) }.getOrNull()?.also(take) }.also { it.keep = { args -> data = data?.let { answer -> keptMark(answer, args) } } }
    // An answer asked for while something was on its way to the server does not know of it, and would take it off the screen again.
    val ask: suspend (Int?) -> Unit = { rev -> val asked = desk[0]?.sent; Api.screen(route.id, route.params, rev)?.let { if (desk[0]?.sent == asked || dataKey != key) take(it) } }
    val online by Api.online.collectAsState()
    LaunchedEffect(key, tick, online) {
        if (!online && tick == 0 && dataKey == key) return@LaunchedEffect
        try {
            // What was done with no network goes first, for the same reason.
            if (online) Api.flushOutbox()
            ask(null)
            error = null
        } catch (e: ApiError) { error = e.message } finally { refreshing = false }
    }
    // The screen follows the server by itself while it is open.
    val every = data?.o("screen")?.i("refresh")
    LaunchedEffect(key, every) {
        if (every != null) while (true) {
            delay(every * 1000L)
            runCatching { ask(if (dataKey == key) data?.i("rev") else null) }
        }
    }
    val screen = data?.o("screen")
    val blocks = remember(data, ahead.value) { screen?.let { drawn(route.id, it, ahead.value) } ?: emptyList() }
    // The first screen of whoever is signed in is a home, and stays one while it slides away.
    val shell = LocalShell.current; val home = remember(route.id) { atHome(nav, shell) && nav.tab == route.id }
    CompositionLocalProvider(LocalReload provides reload, LocalDesk provides desk[0]) {
        if (home) { HomeHost(route, screen, data?.i("rev"), blocks, if (dataKey != key) error else null, refreshing, { refreshing = true; tick++ }) { error = null; tick++ }; return@CompositionLocalProvider }
        Box(Modifier.fillMaxSize().brandPage(p), Alignment.TopCenter) { Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            if (screen?.s("native") == "mushaf") Unit else if (nav.stack.size > 1 || route.id != nav.tab) TopBar(screen?.s("title") ?: route.title ?: "") { nav.pop() } else RootBar(screen?.s("title") ?: "", screen?.a("blocks")?.firstOrNull { it.s("type") == "hero" })
            Box(Modifier.weight(1f)) {
                when {
                    error != null && dataKey != key -> Box(Modifier.padding(bottom = LocalDock.current)) { Failure(error!!) { error = null; tick++ } }
                    screen != null && screen.s("native") == "mushaf" -> Box(Modifier.padding(bottom = LocalDock.current)) { MushafTab(screen.o("mushaf")!!) }
                    screen != null && screen.a("blocks").any { it.s("type") == "garden" } -> Box(Modifier.padding(bottom = LocalDock.current)) { GardenHost(screen.a("blocks")) }
                    screen != null -> PullToRefreshBox(refreshing, { refreshing = true; tick++ }) { Blocks(blocks, route.id) }
                    else -> Skeleton()
                }
            }
        } }
    }
}
/** The server's blocks as this phone draws them: what was just done, the touches that stand for many, and what belongs to the phone alone. */
internal fun drawn(id: String, screen: JsonObject, ahead: Set<String>): List<JsonObject> {
    val blocks = faster(marked(screen.a("blocks"), ahead))
    return when (id) {
        "account" -> { val at = blocks.indexOfFirst { it.s("type") == "buttons" }.let { if (it < 0) blocks.size else it }; blocks.take(at) + JsonObject().apply { addProperty("type", "phone") } + blocks.drop(at) }
        "file" -> blocks + listOfNotNull(harvestLine(screen.s("title"), blocks))
        else -> blocks
    }
}
val LocalReload = compositionLocalOf<() -> Unit> { {} }

/** A greeting in green over the screen's large title, the logo and the account beside it. */
@Composable private fun RootBar(title: String, hero: JsonObject?) {
    val p = LocalPalette.current; val nav = LocalNav.current
    val name = hero?.s("name")?.let { calledBy(it, LocalShell.current?.s("name")) }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (name != null) Text(hero.s("title") ?: "", color = p.greenInk, style = MaterialTheme.typography.titleSmall)
            Text(name ?: title, style = MaterialTheme.typography.headlineLarge, color = p.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.clip(CircleShape).background(p.card).border(1.dp, p.line.copy(alpha = 0.7f), CircleShape).pressable { nav.push(Route("account", "الحساب")) }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(if (p.dark) Color.White else p.tint), Alignment.Center) { Image(painterResource(R.drawable.nashie_mark), null, Modifier.size(28.dp)) }
            Icon(Icons.Outlined.PersonOutline, "الحساب", tint = p.accent, modifier = Modifier.padding(horizontal = 9.dp).size(24.dp))
        }
    }
}
/** The account, where the bar has no room for the logo beside it. */
@Composable fun AccountDot(onClick: () -> Unit) { val p = LocalPalette.current; Box(Modifier.size(44.dp).clip(CircleShape).background(p.card).border(1.dp, p.line.copy(alpha = 0.7f), CircleShape).pressable(onClick = onClick), Alignment.Center) { Icon(Icons.Outlined.PersonOutline, "الحساب", tint = p.accent, modifier = Modifier.size(24.dp)) } }
@Composable fun TopBar(title: String, onBack: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack, Modifier.background(p.card, CircleShape)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع", tint = p.head) }
        Text(title, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleLarge, color = p.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable private fun Failure(message: String, retry: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Outlined.CloudOff, null, tint = p.muted, modifier = Modifier.size(44.dp)); Spacer(Modifier.height(10.dp))
        Text(message, color = p.muted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center); Spacer(Modifier.height(14.dp))
        BrandButton(if (LocalShell.current?.b("girl") == true) "حاولي مرّة أخرى" else "حاول مرّة أخرى", onClick = retry)
    }
}

@Composable private fun Skeleton() {
    val p = LocalPalette.current
    val shimmer by rememberInfiniteTransition(label = "skeleton").animateFloat(0.45f, 0.95f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha")
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        listOf(210, 74, 74, 74, 74).forEachIndexed { index, h -> Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(if (index == 0) 28.dp else 22.dp)).background((if (index == 0) p.accentSoft else p.card).copy(alpha = shimmer))) }
    }
}
