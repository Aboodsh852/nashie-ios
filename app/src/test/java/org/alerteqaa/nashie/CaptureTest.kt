package org.alerteqaa.nashie

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Every screen of every role, drawn with no device: the answers are the ones the real server gave (saved under
 * test/resources/screens), the mushaf's pages and fonts are the site's own files. Each screen is saved to
 * build/capture-studio/ for review, and a failed screen fails the test.
 */
object Studio : Dispatcher() {
    var role = "student"
    /** The network is gone: every connection is dropped before an answer. */
    @Volatile var down = false
    val writes = CopyOnWriteArrayList<String>()
    // The site's own files, beside this repository or above the worktree the test runs in; on GitHub the pages' words stand in the same place, and their fonts come from where they are published.
    private val public = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "nashie/public") }.firstOrNull { it.isDirectory }
    private fun siteFile(path: String): ByteArray? = public?.let { File(it, path) }?.takeIf { it.exists() }?.readBytes()
        ?: Regex("/p(\\d{3})\\.woff$").find(path)?.let { m -> runCatching { java.net.URL("https://verses.quran.foundation/fonts/quran/hafs/v1/woff/p${m.groupValues[1].toInt()}.woff").readBytes() }.getOrNull() }
    fun resource(path: String): String = Studio::class.java.classLoader!!.getResource("screens/$path")!!.readText()
    fun index(): JsonObject = JsonParser.parseString(resource("$role/index.json")).asJsonObject
    fun screen(key: String): JsonObject = JsonParser.parseString(resource("$role/${index().get(key).asString}")).asJsonObject
    override fun dispatch(request: RecordedRequest): MockResponse {
        if (down) return MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AFTER_REQUEST)
        val url = request.requestUrl!!
        val path = url.encodedPath
        if (path == "/api/app/screen") {
            if (url.queryParameter("rev") != null) return MockResponse().setResponseCode(204)
            val names = url.queryParameterNames.filter { it != "id" && it != "rev" }.sorted()
            val key = url.queryParameter("id") + names.joinToString("") { "|$it=${url.queryParameter(it)}" }
            val file = index().get(key)?.asString ?: return MockResponse().setResponseCode(404).setBody("""{"error":"no saved screen: $key"}""")
            return MockResponse().setBody(resource("$role/$file"))
        }
        if (path.startsWith("/data/") || path.startsWith("/fonts/")) {
            val bytes = siteFile(path)
            return if (bytes != null) MockResponse().setBody(Buffer().write(bytes)) else MockResponse().setResponseCode(404)
        }
        if (path == "/api/auth/login" && request.body.peek().readUtf8().contains("\"wrong\"")) return MockResponse().setResponseCode(401).setBody("""{"error":"الرقم أو كلمة المرور غير صحيحة."}""")
        if (path == "/api/auth/login") return MockResponse().setBody("""{"token":"studio-token-0123456789abcdefghijklmnop","me":{"id":"u1"}}""")
        if (request.method != "GET") { writes += "${request.method} $path ${request.body.readUtf8()}"; return MockResponse().setBody("""{"ok":true,"result":null}""") }
        return MockResponse().setResponseCode(404)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptureTest {
    /** The whole app as a person opens it, against the studio's server. */
    private fun openApp(role: String): JsonObject {
        RuntimeEnvironment.setQualifiers(phone); Studio.role = role
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { AppRoot() } } }
        val home = Studio.screen("home").o("shell")!!.s("home")!!
        settle("$role opens") { Api.cached(home) != null }
        return Studio.screen(home).o("screen")!!
    }
    private fun press(text: String) { compose.onAllNodesWithText(text)[0].performSemanticsAction(SemanticsActions.OnClick); repeat(24) { tick() } }
    private fun sent(name: String): JsonObject? = Studio.writes.firstOrNull { it.startsWith("POST /api/command") && it.contains("\"$name\"") }?.let { JsonParser.parseString(it.substringAfter("/api/command ")).asJsonObject }

    /** The teacher hears whoever is next: a word is marked by a touch on the page itself, and the mark reaches the server with it. */
    @Test fun teacherHearsAndTheMarkIsSent() {
        val steps = openApp("teacher").a("blocks").first { it.s("type") == "steps" }
        val target = steps.o("primary")!!.o("action")!!.o("target")!!
        val number = target.i("page")!!
        press("ابدأ التسميع")
        settle("the page of the recitation") { MushafStore.cached(number) != null }
        repeat(30) { tick() }
        val from = target.o("span")!!.i("from")!!; val to = target.o("span")!!.i("to")!!
        val inside = MushafStore.cached(number)!!.lines.filterIsInstance<Line.Words>().first { line -> line.words.all { w -> w.key?.let { k -> k.split(":").let { it[0].toInt() * 1000 + it[1].toInt() } in from..to } == true } }
        compose.onNodeWithText(inside.words.joinToString("") { it.glyph }).performTouchInput { click(center) }
        repeat(20) { tick() }
        assertTrue("the touch marked nothing", visible("احفظ (علامة واحدة)"))
        shot("use", "1-marked")
        compose.onNodeWithText("ملاحظة (اختياري)").performTextInput("قراءة طيّبة"); repeat(4) { tick() }
        press("احفظ (علامة واحدة)")
        settle("the recitation is sent") { sent("recite") != null }
        val draft = sent("recite")!!.getAsJsonArray("args")[0].asJsonObject
        assertTrue(draft.toString(), draft.s("studentId") == target.s("studentId") && draft.a("marks").size == 1 && draft.s("note") == "قراءة طيّبة" && draft.i("words")!! > 0)
        finish()
    }

    /** A family asks for leave: nothing goes out until it is complete, and then it goes out whole. */
    @Test fun parentSendsARequest() {
        RuntimeEnvironment.setQualifiers(phone); Studio.role = "parent"
        val form = find(Studio.screen("home").o("screen"), "form", "bookSlot")!!
        openApp("parent")
        press("احجزوا لقاءً مع الحلقة")
        press(form.s("submitLabel")!!)
        assertTrue("an empty request went out", visible("أكمل:") && sent("bookSlot") == null)
        val option = form.a("fields")[0].a("options")[0]
        press(option.s("label")!!)
        press(form.s("submitLabel")!!)
        settle("the family is told") { visible(form.s("done")!!) }
        assertTrue(sent("bookSlot").toString(), sent("bookSlot")!!.getAsJsonArray("args")[0].asString == option.s("value"))
        shot("use", "2-requested")
        finish()
    }

    /** The network goes in the middle of the sitting: the app says so, keeps what was done, and sends it once when it is back. */
    @Test fun whatIsDoneOfflineIsSentWhenTheNetworkIsBack() {
        openApp("teacher")
        Studio.down = true
        press("غائب")
        settle("the app says it is offline") { visible("بلا اتصال") }
        assertTrue("the screen was lost with the network", visible("التالي في الدور") && Studio.writes.isEmpty())
        shot("use", "3-offline")
        Studio.down = false
        compose.runOnUiThread { Api.back() }
        settle("what waited is sent") { sent("setAttendance") != null }
        repeat(40) { tick() }
        val times = Studio.writes.count { it.contains("setAttendance") }
        assertTrue("sent $times times", times == 1 && !visible("بلا اتصال"))
        shot("use", "4-back")
        finish()
    }

    /** Another account on the same phone finds nothing of the one before it. */
    @Test fun anotherAccountFindsNothingOfTheLast() {
        openApp("teacher")
        assertTrue(Api.cached("shell") != null)
        kotlinx.coroutines.runBlocking { Api.login("260001", "studio") }
        assertTrue("the last account's screens are still on the phone", Api.cached("shell") == null && Api.cached("home") == null && Api.cached("today") == null)
    }

    /** A wrong password is said beside the form, and what was written stays. */
    @Test fun wrongPasswordIsSaid() {
        RuntimeEnvironment.setQualifiers(phone)
        val empty = app.getSharedPreferences("studio-empty", 0); empty.edit().clear().commit(); Api.initWith(app, empty)
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { SignIn() } } } }
        repeat(30) { tick() }
        compose.onNodeWithText("رقم الدخول").performTextInput("260001"); compose.onNodeWithText("كلمة المرور أو الرمز").performTextInput("wrong"); repeat(4) { tick() }
        press("دخول")
        settle("the refusal") { visible("غير صحيحة") }
        assertTrue(!Api.signedIn.value && visible("260001"))
        shot("use", "0-refused")
        finish()
    }

    @get:Rule val compose = createComposeRule()
    private lateinit var server: MockWebServer
    private lateinit var view: android.view.View
    private val app get() = RuntimeEnvironment.getApplication()
    private val phone = "w393dp-h851dp-xhdpi"
    private val failures = mutableListOf<String>()

    @Before fun start() {
        Studio.writes.clear(); Studio.down = false
        // Nothing the phone kept for the test before this one.
        Reading.forget(); Finder.asked = ""; Door.nav = null; Door.first = 0; app.getSharedPreferences("mine", 0).edit().clear().commit(); Mine.start(app); Takes.load(app)
        server = MockWebServer().apply { dispatcher = Studio; start() }
        Api.baseOverride = server.url("/").toString().removeSuffix("/")
        val prefs = app.getSharedPreferences("studio", 0)
        prefs.edit().clear().putString("token", "studio-token-0123456789abcdefghijklmnop").putString("account", "u1").commit()
        Api.initWith(app, prefs)
    }
    @After fun stop() { server.shutdown(); Api.baseOverride = null }

    private fun tick(ms: Long = 64) { compose.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(6) }
    private fun settle(what: String, timeout: Long = 25_000, ready: () -> Boolean) {
        val end = System.currentTimeMillis() + timeout
        while (!ready()) { tick(); if (System.currentTimeMillis() > end) { failures += "timeout: $what"; return } }
        repeat(26) { tick() }
    }
    private fun shot(set: String, name: String) {
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(image))
        val file = File("build/capture-studio/$set/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 92, it)) }
    }
    private fun clean(name: String) = name.replace(Regex("[^A-Za-z0-9-]+"), "_").take(60)
    private fun visible(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun stage(nav: Nav, shell: JsonObject?) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val current = LocalView.current
            SideEffect { view = current }
            NashieTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav, LocalShell provides shell) {
                    val p = LocalPalette.current
                    Surface(Modifier.fillMaxSize(), color = p.paper) {
                        DockFrame(nav, shell) {
                            val route = nav.stack.last()
                            key(nav.tab, route) { RouteView(route) {} }
                        }
                    }
                }
            }
        }
    }

    private fun routeOf(key: String): Route {
        val parts = key.split("|")
        return Route(parts[0], params = parts.drop(1).associate { it.substringBefore("=") to it.substringAfter("=") })
    }
    private fun find(element: JsonElement?, type: String, name: String): JsonObject? = when {
        element == null -> null
        element.isJsonArray -> element.asJsonArray.firstNotNullOfOrNull { find(it, type, name) }
        !element.isJsonObject -> null
        element.asJsonObject.let { it.s("type") == type && it.s("name") == name } -> element.asJsonObject
        else -> element.asJsonObject.entrySet().firstNotNullOfOrNull { find(it.value, type, name) }
    }
    private fun find(element: JsonElement?, type: String): JsonObject? {
        if (element == null) return null
        if (element.isJsonArray) return element.asJsonArray.firstNotNullOfOrNull { find(it, type) }
        if (!element.isJsonObject) return null
        val item = element.asJsonObject
        return if (item.s("type") == type) item else item.entrySet().firstNotNullOfOrNull { find(it.value, type) }
    }

    /** Each tab, then every other screen the server gave this role. */
    private fun walk(role: String, set: String = role, qualifiers: String = phone, only: Int = Int.MAX_VALUE) {
        Studio.role = role
        RuntimeEnvironment.setQualifiers(qualifiers)
        val keys = Studio.index().keySet().toList()
        val shell = Studio.screen("home").o("shell")!!
        val tabs = shell.a("tabs").map { it.s("id")!! }
        val nav = Nav(tabs.first())
        stage(nav, shell)
        var number = 0
        fun open(key: String, title: String) {
            val before = Studio.screen(key).o("screen")
            settle("$role $key") { Api.cached(key) != null || visible("حاول مرّة أخرى") }
            if (before?.s("native") == "mushaf") {
                val page = before.o("mushaf")?.i("page") ?: 1
                settle("$role mushaf page $page") { MushafStore.cached(page) != null }
                repeat(30) { tick() }
                if (!visible("الجزء")) failures += "$role mushaf: the bar does not say the juz of its page"
            }
            if (visible("حاول مرّة أخرى")) failures += "$role $key: failure screen"
            number++
            shot(set, "%02d-%s".format(number, clean(title)))
        }
        for (tab in tabs) { if (number >= only) return; compose.runOnUiThread { nav.tab = tab; nav.stacks[tab] = listOf(Route(tab)) }; open(tab, tab) }
        for (key in keys) {
            if (number >= only) return
            if (key == "home" || key in tabs) continue
            compose.runOnUiThread { nav.stacks[nav.tab] = listOf(Route(nav.tab), routeOf(key)) }
            open(key, key)
        }
    }
    private fun finish() = assertTrue("screens that failed: $failures", failures.isEmpty())

    @Test fun student() { walk("student"); finish() }
    @Test fun studentGirl() { walk("student-girl", only = 4); finish() }
    @Test fun parent() { walk("parent"); finish() }
    @Test fun teacher() { walk("teacher"); finish() }
    @Test fun supervisor() { walk("supervisor"); finish() }
    @Test fun admin() { walk("admin"); finish() }
    @Test fun nightStudent() { walk("student", "night-student", "w393dp-h851dp-night-xhdpi", only = 4); finish() }
    @Test fun nightAdmin() { walk("admin", "night-admin", "w393dp-h851dp-night-xhdpi", only = 3); finish() }
    @Test fun nightTeacher() { walk("teacher", "night-teacher", "w393dp-h851dp-night-xhdpi", only = 6); finish() }
    @Test fun bigFontStaff() { RuntimeEnvironment.setFontScale(1.3f); walk("supervisor", "bigfont-staff", "w360dp-h740dp-xhdpi", only = 9); finish() }
    @Test fun smallBigFont() { RuntimeEnvironment.setFontScale(1.3f); walk("student", "small-bigfont", "w320dp-h640dp-hdpi", only = 3); finish() }
    @Test fun tablet() { walk("teacher", "tablet", "w820dp-h1180dp-mdpi", only = 2); finish() }

    /** The student's home in each state of the day, from the real screen with only that state changed. */
    @Test fun todayStates() {
        RuntimeEnvironment.setQualifiers(phone)
        // Which of the two has a portion today depends on the day the answers were saved.
        Studio.role = listOf("student", "student-girl").first { Studio.role = it; Studio.screen("today").o("screen")!!.a("blocks").any { b -> b.s("type") == "steps" } }
        val real = Studio.screen("today").o("screen")!!.a("blocks")
        val shell = Studio.screen("home").o("shell")!!
        fun stepped(n: Int, ready: Boolean = false) = real.map { it.deepCopy() }.onEach { block ->
            if (block.s("type") != "steps") return@onEach
            block.a("steps").forEachIndexed { index, step -> step.addProperty("state", if (index < n) "done" else if (index == n) "now" else "next") }
            if (ready) { block.remove("primary"); block.remove("say"); block.remove("secondary"); block.addProperty("ready", "أنت مستعدّ، بارك الله فيك") }
        }
        val verdict = JsonParser.parseString("""{"type":"verdict","eyebrow":"تقريرك اليوم","big":"٩٤","title":"أحسنت، حفظٌ متقن","fruits":"+٣ ثمرات","lines":[{"label":"الحاقة ١٣–٣٠","text":"بلا خطأ","tone":"green"}]}""").asJsonObject
        val states = listOf(
            "1-listen" to stepped(0), "2-repeat" to stepped(1), "3-recite" to stepped(2), "4-ready" to stepped(3, true),
            "5-heard" to stepped(0).toMutableList().apply { add(1, verdict) },
        )
        var shown by mutableStateOf(states[0].second)
        val nav = Nav("today")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val current = LocalView.current
            SideEffect { view = current }
            NashieTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav, LocalShell provides shell) {
                    val p = LocalPalette.current
                    Surface(Modifier.fillMaxSize(), color = p.paper) {
                        DockFrame(nav, shell) { key(shown) { Blocks(shown, "today") } }
                    }
                }
            }
        }
        for ((name, state) in states) {
            compose.runOnUiThread { shown = state }
            repeat(50) { tick() }
            shot("today", name)
        }
        finish()
    }

    @Test fun mushafPages() {
        RuntimeEnvironment.setQualifiers(phone)
        compose.mainClock.autoAdvance = false
        var page by mutableStateOf(1)
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { key(page) { PageView(page, { null }, null) } } } }
        for (number in listOf(1, 2, 3, 187, 293, 502, 604)) {
            compose.runOnUiThread { page = number }
            settle("page $number") { MushafStore.cached(number) != null }
            repeat(40) { tick() }
            shot("mushaf", "%03d".format(number))
            // No basmala loses its lower half to the line under it.
            val basmalas = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("بسم الله الرحمن الرحيم")).fetchSemanticsNodes()
            if (number in listOf(2, 293, 502, 604)) assertTrue("page $number has no basmala", basmalas.isNotEmpty() || compose.onAllNodes(androidx.compose.ui.test.hasText("ٱللَّهِ", substring = true)).fetchSemanticsNodes().isNotEmpty()) // without its own face it is written in the app's letters
            basmalas.forEach { node -> val laid = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(laid); assertTrue("the basmala of page $number is cut: " + laid.map { "${it.size} for ${it.multiParagraph.width} x ${it.multiParagraph.height}" }, laid.isNotEmpty() && laid.none { it.didOverflowHeight }) }
        }
        finish()
    }

    @Test fun guidedAndRecite() {
        RuntimeEnvironment.setQualifiers(phone)
        // Which of the two has a portion today depends on the day the answers were saved.
        val wird = listOf("student", "student-girl").firstNotNullOfOrNull { Studio.role = it; find(Studio.screen("today").o("screen"), "wird") }
        Studio.role = "admin"
        val recite = Studio.index().keySet().firstNotNullOfOrNull { find(Studio.screen(it).o("screen"), "recite") }?.o("target")
        val nav = Nav("today")
        stage(nav, Studio.screen("home").o("shell"))
        if (wird != null) {
            compose.runOnUiThread { nav.stacks["today"] = listOf(Route("today"), Route("wird", wird.s("label"), native = wird, kind = "wird")) }
            settle("wird") { MushafStore.cached(wird.i("page") ?: 1) != null }
            repeat(40) { tick() }
            shot("native", "wird")
        } else failures += "no wird in the saved screens"
        if (recite != null) {
            compose.runOnUiThread { nav.stacks["today"] = listOf(Route("today"), Route("recite", recite.s("label"), native = recite, kind = "recite")) }
            settle("recite") { recite.i("page") == null || MushafStore.cached(recite.i("page")!!) != null }
            repeat(40) { tick() }
            shot("native", "recite")
        } else failures += "no recite in the saved screens"
        finish()
    }

    @Test fun signInReachesTheServer() {
        RuntimeEnvironment.setQualifiers(phone)
        val empty = app.getSharedPreferences("studio-empty", 0)
        empty.edit().clear().commit()
        Api.initWith(app, empty)
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { SignIn() } } } }
        repeat(30) { tick() }
        shot("door", "signin")
        compose.onNodeWithText("رقم الدخول").performTextInput("260001")
        compose.onNodeWithText("كلمة المرور أو الرمز").performTextInput("studio")
        repeat(4) { tick() }
        compose.onNodeWithText("دخول").performClick()
        settle("login") { Api.signedIn.value }
        assertTrue(Api.signedIn.value)
        finish()
    }

    /** By night the mark stands on white, where its blue is seen. */
    @Test fun doorByNight() {
        RuntimeEnvironment.setQualifiers(night)
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { SignIn() } } } }
        repeat(30) { tick() }
        assertTrue(visible("رقم الدخول")); shot("door", "signin-night")
    }

    @Test fun reportReachesItsRoute() {
        RuntimeEnvironment.setQualifiers(phone)
        Studio.role = "supervisor"
        val key = Studio.index().keySet().first { it.startsWith("staff-thread/") && find(Studio.screen(it).o("screen"), "api") != null }
        val nav = Nav("today")
        nav.stacks["today"] = listOf(Route("today"), routeOf(key))
        stage(nav, Studio.screen("home").o("shell"))
        settle("thread") { Api.cached(key) != null }
        shot("native", "thread")
        compose.onAllNodesWithText("إبلاغ")[0].performClick()
        repeat(12) { tick() }
        compose.onNodeWithText("أبلغ").performClick()
        settle("report") { Studio.writes.any { it.startsWith("POST /api/app/report") } }
        assertTrue(Studio.writes.toString(), Studio.writes.any { it.startsWith("POST /api/app/report") && it.contains("messageId") })
        finish()
    }

    /** A conversation with unread messages comes with a second block; it must still show the messages, and mark them read. */
    @Test fun unreadThreadShowsItsMessages() {
        RuntimeEnvironment.setQualifiers(phone)
        val blocks = JsonParser.parseString("""[{"type":"chat","messages":[{"id":"m1","mine":false,"by":"المعلّم","text":"أحسن راشد اليوم","when":"قبل ساعة"}],"send":{"placeholder":"اكتب رسالتك…","name":"sendMessage","args":[{"text":"${'$'}text"}]}},{"type":"buttons","items":[{"label":"علّمها مقروءة","style":"ghost","action":{"type":"command","name":"readMessages","args":[["m1"]]}}]}]""").asJsonArray.map { it.asJsonObject }
        val nav = Nav("home")
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { Blocks(blocks, "thread") } } } }
        repeat(10) { tick() }
        assertTrue("the message is not on the screen", visible("أحسن راشد اليوم"))
        shot("native", "thread-unread")
        settle("read") { Studio.writes.any { it.contains("readMessages") } }
        finish()
    }

    /** The application is asked for a part at a time, and no part is left unfinished. */
    @Test fun longFormGoesPartByPart() {
        RuntimeEnvironment.setQualifiers(phone)
        Studio.role = "parent"
        val form = find(Studio.screen("home").o("screen"), "form", "submit")!!
        val fields = form.a("fields"); val parts = formParts(fields)
        assertTrue(parts.map { it.first }.toString(), parts.size == 5)
        val open = mutableStateOf<JsonObject?>(form); var sent: Map<String, Any?>? = null
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { FormSheet(open) { _, values -> sent = values; null } } } } }
        repeat(30) { tick() }
        compose.onNodeWithText("التالي").performSemanticsAction(SemanticsActions.OnClick); repeat(10) { tick() }   // not performScrollTo: with the clock held still it never ends
        assertTrue("an empty name let the form go on", visible("أكمل: الاسم الأول") && visible("١ من ٥"))
        assertTrue(sent == null)
    }

    /** Free recitation: a surah and its ayahs are chosen, and the mushaf opens on them. */
    @Test fun freeRecitationOpensOnItsAyahs() {
        RuntimeEnvironment.setQualifiers(phone)
        val rows = JsonParser.parseString("""[{"type":"rows","rows":[{"id":"free","title":"تسميعٌ حرّ","icon":"mic","tone":"green","action":{"type":"span","title":"تسميعٌ حرّ: قصي","kinds":[{"value":"hifz","label":"حفظ"},{"value":"review","label":"مراجعة"}],"then":"recite","target":{"studentId":"NSH-1004","studentName":"قصي","girl":false,"by":"أ. خالد","home":false}}}]}]""").asJsonArray.map { it.asJsonObject }
        val nav = Nav("today")
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { Blocks(rows, "student") } } } }
        repeat(12) { tick() }
        compose.onNodeWithText("تسميعٌ حرّ").performClick(); repeat(30) { tick() }
        compose.onNodeWithText("ابحث عن السورة").performTextInput("الناس"); repeat(6) { tick() }
        compose.onNodeWithText("٦ آية").performClick(); repeat(6) { tick() }
        compose.onNodeWithText("مراجعة").performClick(); repeat(4) { tick() }
        compose.onNodeWithText("افتح المصحف").performClick(); repeat(6) { tick() }
        val target = nav.stack.last()
        assertTrue(target.toString(), target.kind == "recite" && target.title == "سورة الناس" && target.native!!.i("page") == 604 && target.native!!.s("portionType") == "review" && target.native!!.o("span")!!.i("to") == 114006)
    }

    /* ——— 1.4.0 ——— */
    /** One place of the app, opened over a tab, for whoever [role] is. */
    private fun place(role: String, route: Route, qualifiers: String = phone, before: () -> Unit = {}): Nav {
        Studio.role = role
        RuntimeEnvironment.setQualifiers(qualifiers)
        before()
        val shell = Studio.screen("home").o("shell")!!
        val nav = Nav(shell.s("home")!!)
        nav.push(route)
        stage(nav, shell)
        repeat(20) { tick() }
        return nav
    }
    private fun mushafOf(role: String): JsonObject { Studio.role = role; return Studio.screen("mushaf").o("screen")!!.o("mushaf")!! }
    private fun touch(about: String) { compose.onAllNodesWithContentDescription(about)[0].performSemanticsAction(SemanticsActions.OnClick); repeat(16) { tick() } }
    private fun described(about: String) = compose.onAllNodesWithContentDescription(about, substring = true).fetchSemanticsNodes().isNotEmpty()
    private val night = "w393dp-h851dp-night-xhdpi"
    private val little = "w360dp-h640dp-xhdpi"

    /** A word is searched for: its ayah is drawn with a line under the words found, and a touch opens its page. */
    @Test fun findAWord() {
        val nav = place("parent", Route("find", kind = "find")) { Finder.asked = "ألم يروا إلى الطير" }
        settle("the ayah is found") { visible("في آيةٍ واحدة") && MushafStore.cached(275) != null }
        assertTrue("its place is not said", visible("النحل ٧٩ · صفحة ٢٧٥"))
        shot("find", "1-parent")
        press("النحل ٧٩ · صفحة ٢٧٥")
        assertTrue(nav.stack.last().toString(), nav.stack.last().kind == "page" && nav.stack.last().native!!.i("page") == 275 && nav.stack.last().native!!.i("verse") == 16079)
        settle("its page") { visible("سورة النحل") }
        shot("find", "2-page")
        assertTrue(Finder.before(app).toString(), Finder.before(app) == listOf("ألم يروا إلى الطير"))
        finish()
    }
    @Test fun findBeforeTyping() {
        place("teacher", Route("find", kind = "find")) { Finder.asked = ""; Finder.remember(app, "الرحمن"); Finder.remember(app, "الكهف ٥") }
        assertTrue(visible("بحثت عنه من قبل") && visible("الرحمن") && visible("صفحة ٣٠٠")); shot("find", "3-before"); finish()
    }
    @Test fun findNothing() {
        place("student-girl", Route("find", kind = "find"), night) { Finder.asked = "ظظظظ" }
        settle("it says so") { visible("لم نجدها. جرّبي كلمةً واحدة من الآية.") }; shot("find", "4-nothing-night"); finish()
    }
    /** For whoever has a mushaf, the ayah opens in it, on its wash; and its page is marked for later. */
    @Test fun findOpensHisOwnMushaf() {
        val nav = place("student", Route("find", kind = "find")) { Finder.asked = "النحل ٧٩" }
        settle("the place") { visible("النحل، الآية ٧٩") }
        press("النحل، الآية ٧٩")
        assertTrue(nav.stack.toString(), nav.tab == "mushaf" && nav.stack.size == 1 && Reading.verse == 16079)
        settle("the page") { MushafStore.cached(275) != null && visible("صفحة ٢٧٥") }
        shot("find", "5-his-mushaf")
        touch("وضع علامةٍ على هذه الصفحة")
        assertTrue(Marks.list.map { it.page }.toString(), Marks.has(275) && Marks.list.size == 1 && described("على هذه الصفحة علامة"))
        shot("mushaf-tools", "1-marked")
        finish()
    }

    private fun full(role: String, name: String, qualifiers: String = phone) {
        val ctx = mushafOf(role)
        place(role, Route("full", native = ctx, kind = "full"), qualifiers)
        val page = ctx.i("page")!!
        settle("$role full page $page") { MushafStore.cached(page) != null }
        repeat(30) { tick() }
        // The tools hide by themselves after five seconds, which a slow page may take: a touch brings them back.
        if (!described("الخروج من ملء الشاشة")) { compose.onAllNodes(androidx.compose.ui.test.hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick); repeat(16) { tick() } }
        assertTrue("no way out of the full screen", described("الخروج من ملء الشاشة"))
        shot("mushaf-tools", name); finish()
    }
    @Test fun fullMushaf() = full("student", "2-full")
    @Test fun fullMushafGirlNight() = full("student-girl", "3-full-girl-night", night)
    @Test fun fullMushafLittle() = full("student", "4-full-little", little)

    /** What stands in sheets is drawn here on the page itself: the index's three parts, and all that is said of the sound. */
    @Test fun mushafSheets() {
        RuntimeEnvironment.setQualifiers(phone)
        val ctx = mushafOf("student-girl"); val shell = Studio.screen("home").o("shell"); val nav = Nav("mushaf")
        listOf(300, 5, 604).forEach { Marks.turn(app, it) }
        var part by mutableStateOf("index")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val c = LocalView.current; SideEffect { view = c }
            NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalShell provides shell, LocalNav provides nav) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) {
                if (part == "index") Box(Modifier.padding(top = 20.dp)) { MushafIndex(true, "الكهف ٥٤–٦١", {}, {}) } else Box(Modifier.padding(18.dp)) { SoundChoices(ctx.a("reciters"), 6) {} }
            } } }
        }
        repeat(20) { tick() }
        assertTrue(visible("ابحثي في الآيات") && visible("وِردكِ اليوم")); shot("mushaf-tools", "5-index")
        press("علاماتي"); assertTrue(visible("سورة الكهف") && visible("صفحة ٣٠٠ · اليوم")); shot("mushaf-tools", "6-marks")
        compose.runOnUiThread { part = "sound" }; repeat(20) { tick() }
        assertTrue(visible("السرعة") && visible("يتوقّف وحده")); press("٠٫٧٥"); assertTrue(Sound.speed == 0.75f); shot("mushaf-tools", "7-sound")
        finish()
    }

    private fun voice(role: String, name: String, qualifiers: String, portion: IntRange?, takes: Boolean) {
        place(role, voiceRoute(portion, 6), qualifiers) {
            val dir = File(app.filesDir, "takes").apply { mkdirs() }; val now = System.currentTimeMillis()
            if (takes) { File(dir, "18054-18061-$now-42.m4a").writeText("x"); File(dir, "1001-1007-${now - 86_400_000L}-75.m4a").writeText("x") }
        }
        val page = pageOf((portion ?: 1001..1007).first)
        settle("$role voice") { MushafStore.cached(page) != null }
        repeat(24) { tick() }
        shot("voice", name)
    }
    @Test fun voiceGirl() { voice("student-girl", "1-girl", phone, 18054..18061, true); assertTrue(visible("صوتكِ") && visible("القارئ") && visible("تسجيلكِ يبقى على هاتفكِ، ولا يسمعه أحد.") && visible("والآن قارني بين الصوتين")); finish() }
    @Test fun voiceBoyNight() { voice("student", "2-boy-night", night, null, false); assertTrue(visible("سورة الفاتحة") && visible("المس الميكروفون واقرأ") && !visible("القارئ")); finish() }
    @Test fun voiceLittle() { voice("student", "3-little", little, 71028..72002, true); assertTrue(visible("نوح ٢٨ – الجن ٢")); finish() }

    private fun remind(role: String, name: String, qualifiers: String = phone, allowed: Boolean = true) {
        place(role, Route("remind", kind = "remind"), qualifiers) {
            if (allowed) shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            Remind.set(app, Reminder(true, setOf(7, 1, 2, 3), 17 * 60))
        }
        assertTrue(visible("٥:٠٠ م") && visible("الأربعاء")); shot("remind", name)
    }
    @Test fun remindStudent() { remind("student", "1-student"); assertTrue(visible("ذكّرني بوِردي") && !visible("أخبرني بالجديد")); finish() }
    @Test fun remindParent() { remind("parent", "2-parent"); assertTrue(visible("ذكّرني بوِرد ابني") && visible("أخبرني بالجديد")); finish() }
    @Test fun remindTeacherNight() { remind("teacher", "3-teacher-night", night, allowed = false); assertTrue(visible("ذكّرني بالحلقة") && visible("افتح الإعدادات")); finish() }

    /** The book of what was gathered, turned to its end by its own button, and the very picture that is shared. */
    private fun harvest(role: String, key: String, name: String, qualifiers: String, pages: Int) {
        Studio.role = role
        val screen = Studio.screen(key).o("screen")!!; val book = harvestOf(screen.s("title"), screen.a("blocks"))!!
        place(role, Route("harvest", native = book, kind = "harvest"), qualifiers)
        repeat(30) { tick() }; shot("harvest", "$name-1")
        repeat(pages - 1) { press("التالي") }; repeat(20) { tick() }; shot("harvest", "$name-last-figure")
        press("التالي")
        settle("the picture") { described("صورة الحصاد") }
        assertTrue("the end has no way to share", !visible("التالي") && visible("صورةً")); shot("harvest", "$name-end")
        val file = File("build/capture-studio/harvest/$name-shared.png")
        file.outputStream().use { check(harvestPicture(app, book, gatheredIn(book.a("blocks"))).compress(Bitmap.CompressFormat.PNG, 92, it)) }
        finish()
    }
    @Test fun harvestBoy() = harvest("student", "garden", "boy", phone, 4)
    @Test fun harvestGirl() = harvest("student-girl", "garden", "girl", night, 4)
    @Test fun harvestParent() = harvest("parent", "file", "parent", little, 4)

    private fun welcome(set: String, qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        compose.mainClock.autoAdvance = false
        var over = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { Welcome { over = true } } } } }
        repeat(40) { tick() }
        assertTrue(visible("حلقةٌ وصحبة") && visible("تخطَّ")); shot(set, "1")
        press("التالي"); repeat(20) { tick() }; assertTrue(visible("مصحفٌ يعرف وِردك")); shot(set, "2")
        press("التالي"); repeat(20) { tick() }; assertTrue(visible("والأهل معك خطوةً خطوة")); shot(set, "3")
        press("إلى الدخول"); assertTrue("the door did not open", over)
        finish()
    }
    @Test fun welcomeByDay() = welcome("welcome", phone)
    @Test fun welcomeByNightOnALittlePhone() = welcome("welcome-night", "w360dp-h640dp-night-xhdpi")

    /** The account holds what is the phone's own, and its answer, which does not say who is a girl, does not make her a boy. */
    @Test fun phoneCard() {
        Studio.role = "student-girl"; RuntimeEnvironment.setQualifiers("w393dp-h1300dp-xhdpi")
        val nav = Nav("today"); nav.push(Route("account"))
        kotlinx.coroutines.runBlocking { Api.screen("today", emptyMap(), null); Api.screen("account", emptyMap(), null) }
        assertTrue("the account took the place of the shell", Api.cached("shell")!!.o("shell")!!.b("girl"))
        stage(nav, Studio.screen("home").o("shell"))
        settle("the account") { visible("حصادي") }
        assertTrue(visible("من هاتفك") && visible("سجّلي واسمعي نفسكِ") && visible("ابحثي في القرآن") && visible("الخطّ الأكبر") && visible("مظهر التطبيق")); shot("native", "phone-card")
        finish()
    }

    /** The drawings are all there, girls for a girl, and one that is missing draws nothing and breaks nothing. */
    @Test fun drawings() {
        for (name in listOf("halaqa", "welcome-quran", "welcome-family", "student-boy", "student-girl", "teacher-man", "teacher-woman", "mushaf-stand", "seat", "growing", "calendar", "letters")) assertTrue(name, Arts.of(app, name)?.curves?.isNotEmpty() == true)
        assertTrue(Arts.of(app, "nothing") == null && Arts.shown(app, "nothing") == null)
        for (name in listOf("halaqa", "seat", "growing", "welcome-quran", "welcome-family", "letters")) assertTrue(name, Arts.named(name, true) != name && Arts.shown(app, Arts.named(name, true)) != null)
    }

    /** The widgets, as they stand on the home screen by day and by night. */
    @Test fun widgets() {
        fun told(role: String, key: String): Told { Studio.role = role; return Outside.told(Outside.faceOf(Studio.screen(key)), true) }
        val done = Told("مقرّر اليوم", "الكهف ٥٤–٦١", note = Outside.stepsSaid(2, 3, true), share = 2 / 3f)
        val all = listOf("girl" to told("student-girl", "today"), "girl-two" to done, "boy" to told("student", "today"), "parent" to told("parent", "home"), "teacher" to told("teacher", "today"), "none" to Outside.told(null, true), "yesterday" to Outside.told(Outside.faceOf(Studio.screen("today")), false))
        for ((name, told) in all) for (dark in listOf(false, true)) for ((size, wide) in listOf("small" to 155, "wide" to 330)) {
            val picture = widgetPicture(app, told, wide * 2, 155 * 2, 2f, dark)
            val file = File("build/capture-studio/widget/$name-$size${if (dark) "-night" else ""}.png"); file.parentFile?.mkdirs()
            file.outputStream().use { check(picture.compress(Bitmap.CompressFormat.PNG, 92, it)) }
            assertTrue("$name $size is empty", picture.getPixel(wide, 155) != 0 && told.spoken.isNotBlank())
        }
    }

    /** «حضر الكلّ»: only whoever has no mark is sent, each with his own command, and nothing is offered that the server does not. */
    @Test fun everyonePresentWithOneTouch() {
        openApp("teacher")
        press("حضر الكلّ")
        settle("it is said") { visible("حضر واحد") }
        val roll = Studio.writes.filter { it.contains("setAttendance") }
        assertTrue(roll.toString(), roll.size == 1 && roll[0].contains("NSH-1016") && roll[0].contains("\"present\"") && Studio.writes.none { it.contains("markAllPresent") })
        assertTrue("a way back was offered that the server does not give", !visible("تراجع"))
        shot("use", "5-everyone")
        finish()
    }
    /** «اعتمد الكلّ»: one question, then one command for each plan. */
    @Test fun plansApprovedWithOneTouch() {
        Studio.role = "teacher"; RuntimeEnvironment.setQualifiers(phone)
        stage(Nav("plan"), Studio.screen("home").o("shell"))
        settle("the plan") { visible("اعتمد الكلّ (٤)") }
        shot("use", "6-plans")
        press("اعتمد الكلّ (٤)"); assertTrue("it was not asked", visible("اعتماد مقرّر ٤ طلاب؟") && Studio.writes.isEmpty())
        press("اعتمد الكلّ")
        settle("they are sent") { Studio.writes.count { it.contains("approvePlans") } == 4 }
        assertTrue(Studio.writes.toString(), listOf("NSH-1001", "NSH-1016", "NSH-1010", "NSH-1008").all { id -> Studio.writes.count { it.contains(id) } == 1 })
        finish()
    }

    /** Whoever leaves takes with them all that the phone kept for them. */
    @Test fun leavingForgetsEverything() {
        Marks.turn(app, 300); Finder.remember(app, "الرحمن"); Remind.set(app, Reminder(true, setOf(1), 600)); Studio.role = "student"; Outside.keep(app, Studio.screen("today"))
        File(app.filesDir, "takes").apply { mkdirs() }.let { File(it, "1001-1007-1-5.m4a").writeText("x") }; Takes.load(app)
        assertTrue(Marks.has(300) && Takes.list.size == 1 && Outside.face(app) != null)
        Api.onLeave = { Mine.forget(app) }
        try { kotlinx.coroutines.runBlocking { Api.signOut() } } finally { Api.onLeave = {} }
        assertTrue(!Api.signedIn.value && Marks.list.isEmpty() && Takes.list.isEmpty() && File(app.filesDir, "takes").listFiles().orEmpty().isEmpty() && Finder.before(app).isEmpty() && !Remind.plan(app).on && Outside.face(app) == null)
    }

    private val unused = mutableIntStateOf(0)
}
