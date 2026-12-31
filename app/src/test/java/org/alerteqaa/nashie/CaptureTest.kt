package org.alerteqaa.nashie

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollAction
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
        assertTrue("the touch marked nothing", visible("سُمّع بعلامةٍ واحدة") && visible("علامة واحدة"))
        shot("use", "1-marked")
        touch("ملاحظة (اختياري)")
        settle("the note's own place") { described("نصّ الملاحظة") }
        compose.onAllNodesWithContentDescription("نصّ الملاحظة")[0].performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("قراءة طيّبة")) }; repeat(6) { tick() }
        press("تمّ"); repeat(20) { tick() }
        assertTrue("the note says nothing of itself", described("الملاحظة: قراءة طيّبة")); shot("use", "1b-noted")
        press("سُمّع بعلامةٍ واحدة")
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
        assertTrue("the screen was lost with the network", visible("ابدأ التسميع") && Studio.writes.isEmpty())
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
        Studio.writes.clear(); Studio.down = false; Api.back()
        // Nothing the phone kept for the test before this one.
        Reading.forget(); Finder.asked = ""; Door.nav = null; Door.first = 0; app.getSharedPreferences("mine", 0).edit().clear().commit(); Mine.start(app); Takes.load(app)
        // Read before the screens ask for them, so that no picture is taken of an empty rug.
        for (name in FIGURES) Arts.of(app, name)
        for (kind in listOf("olive", "fig", "pomegranate", "palm", "vine")) { Arts.of(app, "tree-$kind"); Arts.of(app, "tree-$kind-bare") }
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
    private fun picture(): Bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(android.graphics.Canvas(it)) }
    private fun shot(set: String, name: String) {
        val image = picture()
        val file = File("build/capture-studio/$set/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 92, it)) }
    }
    private fun clean(name: String) = name.replace(Regex("[^A-Za-z0-9-]+"), "_").take(60)
    /** A screen, or a home, that could not be had. */
    private fun broken() = listOf("حاول مرّة أخرى", "حاول مرّةً أخرى", "حاولي مرّة أخرى", "حاولي مرّةً أخرى").any { visible(it) }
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
            settle("$role $key") { Api.cached(key) != null || broken() }
            if (before?.s("native") == "mushaf") {
                val page = before.o("mushaf")?.i("page") ?: 1
                settle("$role mushaf page $page") { MushafStore.cached(page) != null }
                repeat(30) { tick() }
                if (!visible("الجزء")) failures += "$role mushaf: the bar does not say the juz of its page"
            }
            if (broken()) failures += "$role $key: failure screen"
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

    /* ——— The homes, in every state: the real answers with only that state changed ——— */
    private val FIGURES = listOf("student-boy", "student-girl", "welcome-family", "welcome-family-girl", "teacher-man", "teacher-woman", "mushaf-stand") + listOf("halaqa-rug", "halaqa-rug-girls", "halaqa-teacher", "halaqa-teacher-woman") + "abcdefghm".flatMap { listOf("mate-$it", "mate-girl-$it") }
    private fun json(text: String): JsonObject = JsonParser.parseString(text).asJsonObject
    private fun rows(vararg rows: JsonObject): JsonObject = JsonObject().apply { addProperty("type", "rows"); add("rows", com.google.gson.JsonArray().apply { rows.forEach { add(it) } }) }
    private fun section(title: String, sub: String? = null): JsonObject = JsonObject().apply { addProperty("type", "section"); addProperty("title", title); if (sub != null) addProperty("sub", sub) }
    /** Puts each of the [states] on the screen of whoever [role] is, one after the other. */
    private fun homes(role: String, set: String, states: List<Pair<String, List<JsonObject>>>, qualifiers: String = phone, letters: Float = 1f, edit: (JsonObject) -> Unit = {}, seen: (String) -> Unit = {}) {
        Studio.role = role; RuntimeEnvironment.setQualifiers(qualifiers); if (letters != 1f) RuntimeEnvironment.setFontScale(letters)
        val shell = Studio.screen("home").o("shell")!!.also(edit); val home = shell.s("home")!!; val screen = Studio.screen(home).o("screen")!!
        // The notebook and the notices stand beside the family's home from its first picture.
        if (role == "parent") kotlinx.coroutines.runBlocking { Api.screen("notebook", emptyMap(), null); Api.screen("alerts", emptyMap(), null) }
        var shown by mutableStateOf(states[0].second); val nav = Nav(home)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val current = LocalView.current; SideEffect { view = current }
            NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav, LocalShell provides shell) {
                Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { DockFrame(nav, shell) { key(shown) { HomeHost(Route(home), screen, 1, shown, null, false, {}) {} } } }
            } }
        }
        for ((name, state) in states) { compose.runOnUiThread { shown = state }; repeat(56) { tick() }; assertTrue("$set $name: it could not be shown", !broken()); shot(set, name); seen(name) }
        finish()
    }
    private fun home(role: String): List<JsonObject> { Studio.role = role; return Studio.screen("home").o("screen")!!.a("blocks").map { it.deepCopy() } }
    private val night = "w393dp-h851dp-night-xhdpi"
    private val little = "w360dp-h640dp-xhdpi"
    private val whole = "w390dp-h1640dp-xhdpi"

    private val PORTIONS = listOf("حفظ" to "الفتح ١–٥", "مراجعة" to "الواقعة ٧٩ – الحديد ٣", "متن" to "تحفة الأطفال ٢٤–٢٥")
    /** His portion with [done] of its three steps behind him. */
    private fun steps(done: Int, portions: List<Pair<String, String>> = PORTIONS): JsonObject = json("""{"type":"steps","eyebrow":"مقرّر اليوم","say":"اقرأ الآيات بصوتك، والكلمات تختفي شيئاً فشيئاً.","secondary":{"label":"قرأتُه بلا خطوات","icon":"check","done":false,"action":{"type":"command","name":"markHome","args":["NSH-1004"]}},"link":{"label":"افتح مصحفك","action":{"type":"tab","id":"mushaf"}}}""").apply {
        addProperty("title", portions[0].second)
        add("items", com.google.gson.JsonArray().apply { portions.forEach { (kind, title) -> add(JsonObject().apply { addProperty("kind", kind); addProperty("title", title) }) } })
        add("steps", com.google.gson.JsonArray().apply { listOf("استمع" to "listen", "كرّر" to "repeat", "سمّع" to "mic").forEachIndexed { i, (label, icon) -> add(JsonObject().apply { addProperty("label", label); addProperty("icon", icon); addProperty("state", if (i < done) "done" else if (i == done) "now" else "next") }) } })
        if (done < 3) add("primary", json("""{"label":"${listOf("ابدأ: استمع", "تابع: كرّر مع الإخفاء", "تابع: سمّع من حفظك")[done]}","icon":"${listOf("listen", "repeat", "mic")[done]}","action":{"type":"wird","studentId":"NSH-1004","from":48001,"to":48005,"page":511,"lastPage":511,"step":$done,"label":"الفتح ١–٥","reciter":6,"girl":false}}"""))
        else { addProperty("ready", "أنت مستعدّ، بارك الله فيك"); remove("secondary"); remove("say") }
    }
    private fun his(vararg middle: JsonObject): List<JsonObject> = home("student").let { all -> all.take(1) + middle + all.drop(2) }
    private val heard get() = json("""{"type":"verdict","eyebrow":"تقريرك اليوم","big":"٩٥","title":"ممتاز مرتفع · ٥ علامات","stars":5,"fruits":"+١٢ ثمرة","action":{"type":"tab","id":"garden"},"lines":[{"label":"الفتح ١–٥","text":"بلا علامةٍ واحدة","tone":"green"},{"label":"الواقعة ٧٩ – الحديد ٣","text":"بـ٤ علامات","tone":"muted"}]}""")
    private fun studentStates(): List<Pair<String, List<JsonObject>>> = listOf(
        "1-now" to his(steps(1)), "2-first" to his(steps(0)), "3-ready" to his(steps(3)), "4-heard" to his(heard).onEach { if (it.s("type") == "hero") it.remove("text") },
        "5-heard-no-mark" to his(heard.apply { remove("big"); remove("fruits"); remove("action"); addProperty("stars", 4) }, steps(0, listOf("حفظ" to "الفتح ٦–١٠")).apply { addProperty("eyebrow", "استعدّ للقاء الاثنين"); remove("secondary") }),
        "6-matn" to his(steps(0, listOf("متن" to "تحفة الأطفال ٢٤–٢٥")).apply { remove("primary"); add("steps", com.google.gson.JsonArray()) }),
        "7-none" to home("student"),
        "8-four" to his(steps(1, PORTIONS + ("مراجعة بعيدة" to "الأعراف ١٨٨ – الأنفال ٢٥"))),
        "9-everything" to (his(steps(2)) + listOf(section("مهامّ اليوم"), rows(json("""{"id":"q1","title":"استمع إلى وِردك","sub":"مرّةً واحدة تكفي","icon":"check","tone":"green","trailing":"+٢"}"""), json("""{"id":"q2","title":"راجع عشر آيات","icon":"flag","tone":"blue","trailing":"+٣"}""")),
            section("دروس الحلقة").apply { add("action", json("""{"label":"كلّ الدروس","action":{"type":"open","screen":"lessons?student=NSH-1004","title":"دروس الحلقة"}}""")) }, rows(json("""{"id":"l1","title":"شاهد: أحكام النون الساكنة","sub":"درسٌ مصوّر","icon":"play","tone":"green","action":{"type":"video","url":"/x","title":"درس"}}"""), json("""{"id":"l2","title":"مخارج الحروف","sub":"في اللقاء","icon":"lesson","trailing":"الثلاثاء"}""")),
            json("""{"type":"meter","label":"بستان الحلقة هذا الشهر","value":40,"max":100,"text":"٤٠٪","tone":"green"}"""), json("""{"type":"note","tone":"green","icon":"info","title":"خبرٌ لم يعرفه التطبيق","text":"يُرسم في آخر الصفحة كما هو."}"""))).onEach { if (it.s("type") == "hero") it.addProperty("pill", "صاحب القرآن") },
    )
    /** What the student's home must say in each of its states. */
    private fun studentSays(name: String) {
        val button = mapOf("1-now" to "تابع: كرّر مع الإخفاء", "2-first" to "ابدأ: استمع", "3-ready" to "تحدّي الوِرد", "4-heard" to "انظر إلى بستانك", "5-heard-no-mark" to "ابدأ: استمع", "6-matn" to "قرأتُه بلا خطوات", "7-none" to "افتح مصحفك", "8-four" to "تابع: كرّر مع الإخفاء", "9-everything" to "تابع: سمّع من حفظك").getValue(name)
        assertTrue("$name has no «$button»", visible(button)); assertTrue(name, visible("هذا الأسبوع") && visible("سجّل صوتك") && visible("حلقتي"))
        if (name == "1-now") assertTrue(visible("الفتح ١–٥") && visible("الواقعة ٧٩ – الحديد ٣") && visible("تحفة الأطفال ٢٤–٢٥") && described("كرّر، الآن"))
        if (name == "3-ready") assertTrue(visible("أنت مستعدّ، بارك الله فيك")); if (name == "4-heard") assertTrue(visible("٩٥") && visible("ما سمّعتَه") && visible("+١٢ ثمرة"))
        if (name == "5-heard-no-mark") assertTrue(!visible("٩٥") && visible("الفتح ٦–١٠") && described("٤ من ٥")); if (name == "7-none") assertTrue(visible("حلقتك اليوم") && visible("المقرّر يضعه معلّمك قبل اللقاء، فيظهر هنا."))
        if (name == "9-everything") assertTrue(visible("صاحب القرآن") && visible("راجع عشر آيات") && visible("كلّ الدروس") && visible("بستان الحلقة هذا الشهر") && visible("خبرٌ لم يعرفه التطبيق"))
    }
    /** He read on two of the days behind him. */
    private fun readTwice() { ReadDays.add(app, java.time.LocalDate.of(2026, 12, 24)); ReadDays.add(app, java.time.LocalDate.of(2026, 12, 26)) }
    @Test fun studentHome() { readTwice(); homes("student", "home-student", studentStates(), seen = ::studentSays) }
    @Test fun studentHomeByNight() { readTwice(); homes("student", "home-student-night", studentStates(), night, seen = ::studentSays) }
    @Test fun studentHomeLittle() { homes("student", "home-student-little", studentStates(), little, seen = ::studentSays) }
    @Test fun studentHomeNarrow() { homes("student", "home-student-narrow", studentStates().filter { it.first in setOf("1-now", "4-heard", "7-none") }, "w320dp-h640dp-hdpi", seen = ::studentSays) }
    @Test fun studentHomeInLargeLetters() { homes("student", "home-student-large", studentStates(), phone, 1.3f, seen = ::studentSays) }
    @Test fun studentHomeInTheLargest() { homes("student", "home-student-largest", studentStates(), phone, 1.6f, seen = ::studentSays) }
    @Test fun studentHomeOnATablet() { homes("student", "home-student-tablet", studentStates().take(4), "w768dp-h1024dp-mdpi", seen = ::studentSays) }
    @Test fun studentHomeOnItsSide() { homes("student", "home-student-side", studentStates().filter { it.first in setOf("1-now", "7-none") }, "w800dp-h360dp-land-xhdpi", seen = ::studentSays) }
    @Test fun studentHomeWhole() { readTwice(); homes("student", "home-student-whole", studentStates(), whole, seen = ::studentSays) }
    @Test fun girlHome() {
        val real = home("student-girl"); val long = real.map { it.deepCopy() }.onEach { b ->
            if (b.s("type") == "hero") b.addProperty("name", "فاطمة الزهراء")
            if (b.s("type") == "steps") { b.addProperty("title", "آل عمران ١٩٥ – النساء ٦"); b.a("items")[0].addProperty("title", "آل عمران ١٩٥ – النساء ٦"); b.a("items")[1].addProperty("kind", "مراجعة بعيدة"); b.a("items")[1].addProperty("title", "الأعراف ١٨٨ – الأنفال ٢٥") }
        }
        homes("student-girl", "home-girl", listOf("1-first" to real, "2-long-names" to long), whole) { name -> assertTrue(visible("ابدئي: استمعي") && visible("سجّلي صوتكِ") && visible("واسمعي نفسكِ") && visible("رتّبي الآيات وأكمليها")); if (name == "2-long-names") assertTrue(visible("فاطمة الزهراء") && visible("الأعراف ١٨٨ – الأنفال ٢٥")) }
    }
    @Test fun girlHomeOnAPhone() { homes("student-girl", "home-girl-phone", listOf("1-first" to home("student-girl"))) }
    /** Not accepted yet: the only sky with nothing to touch but the account. */
    @Test fun studentNotAccepted() = homes("student", "home-student-closed", listOf("1" to listOf(json("""{"type":"empty","icon":"sprout","title":"لا طالب مقبول بعد","text":"تظهر واجهتك بعد القبول النهائي في البرنامج."}"""))), edit = { it.remove("girl") }) { assertTrue(visible("لا طالب مقبول بعد") && !visible("تحدّي الوِرد") && described("الحساب")) }

    /** Scrolled, the button passes into a slim bar that says what the page is of. */
    @Test fun scrolledHome() {
        readTwice(); homes("student", "home-student-scrolled", listOf("0" to his(steps(1))))
        compose.onAllNodes(hasScrollAction())[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 600f) }; repeat(30) { tick() }
        assertTrue("the button did not go into the bar", compose.onAllNodesWithText("كرّر").fetchSemanticsNodes().isNotEmpty() && !visible("تابع: كرّر مع الإخفاء")); shot("home-student-scrolled", "300")
    }

    private val need get() = json("""{"type":"note","tone":"blue","icon":"listen","title":"ما يحتاجه في البيت","text":"يراجع الفتح ٦–١٠","action":{"label":"سمّعوا له في البيت","action":{"type":"recite","target":{"studentId":"NSH-1004","studentName":"بشر","girl":false,"by":"الأب","home":true,"portionType":"hifz","label":"الفتح ٦–١٠","span":{"kind":"quran","from":48006,"to":48010},"page":511,"lastPage":512}}}}""")
    private val absence get() = json("""{"type":"note","tone":"warn","icon":"leave","title":"غاب بشر الأحد","text":"أخبروا المعلّم بالسبب بضغطتين.","action":{"label":"اذكر السبب","action":{"type":"form","title":"سبب الغياب","fields":[],"submitLabel":"أرسل","name":"explainAbsence","args":[]}}}""")
    private fun family(came: String? = "حضر", vararg more: JsonObject): List<JsonObject> = home("parent").let { all -> all.take(1) + more.filter { it.s("type") != "verdict" && it.s("icon") != "listen" } + (if (came == null) emptyList() else listOf(all[1].apply { a("items")[0].addProperty("value", came) })) + more.filter { it.s("type") == "verdict" || it.s("icon") == "listen" } + all.drop(2) }
    private fun kids(vararg names: Triple<String, String, Boolean>): JsonObject = JsonObject().apply { addProperty("type", "kids"); add("items", com.google.gson.JsonArray().apply { names.forEachIndexed { i, (name, status, girl) -> add(json("""{"id":"k$i","name":"$name","girl":$girl,"status":"$status","selected":${i == 0},"action":{"type":"param","key":"student","value":"k$i"}}""")) } }) }
    private fun familyStates(): List<Pair<String, List<JsonObject>>> = listOf(
        "1-message" to family(), "2-need" to family("حضر", need), "3-report" to family("حضر", heard.apply { addProperty("eyebrow", "تقرير بشر اليوم"); remove("action"); remove("fruits") }, need), "4-absent" to family("غاب", absence, need), "5-excused" to family("مستأذن"), "6-not-yet" to family("لم يُسجّل الحضور بعد"), "7-no-meeting" to family(null),
        "8-two" to family("حضرت", kids(Triple("لينا", "", true), Triple("بشر", "في الحلقة", false)), need.apply { addProperty("text", "تراجع الكهف ٥٤–٦١"); o("action")!!.o("action")!!.o("target")!!.addProperty("girl", true) }),
        "9-four" to family("حضر", kids(Triple("عبد الرحمن", "٩٥", false), Triple("لينا", "في الحلقة", true), Triple("فاطمة الزهراء", "مستأذنة", true), Triple("يوسف", "", false))),
        "a-applying" to listOf(home("parent")[0], section("طلب يوسف"), json("""{"type":"stages","items":[{"label":"استلام الطلب","state":"done"},{"label":"التدقيق الأولي","state":"done"},{"label":"لقاء التعارف والاختبار","state":"now","text":"يقرأ الطالب ما يحفظه أمام المشرف، ونتعرّف إليه عن قرب."},{"label":"تحديد المستوى والحلقة","state":"next"},{"label":"قرار لجنة القبول","state":"next"},{"label":"استكمال الإجراءات","state":"next"},{"label":"القبول النهائي","state":"next"}]}""")),
        "b-none" to listOf(json("""{"type":"empty","icon":"inbox","title":"لا طلبات بعد","text":"يظهر هنا طلب انضمام ابنك أو ابنتك بعد إرساله، وتتابعه مرحلةً مرحلة."}""")),
    )
    private fun familySays(name: String) {
        when (name) {
            "1-message" -> assertTrue(visible("حضر اليوم، وتقريره لم يصل بعد.") && visible("اقرأ رسالة المعلّم") && visible("أحسن اليوم، ونوصي بإعادة المراجعة مرّتين.") && visible("آخر اللقاءات") && visible("استئذان جديد") && visible("طلب انضمامٍ لابنٍ آخر"))
            "2-need" -> assertTrue(visible("سمّعوا له في البيت") && visible("يراجع الفتح ٦–١٠") && visible("جديدة"))
            "3-report" -> assertTrue(visible("حضر اليوم، ودرجته ٩٥: ممتاز مرتفع، ٥ علامات."))
            // What he must hear at home is a line of the page when the absence has the button.
            "4-absent" -> assertTrue(visible("غاب بشر الأحد. أخبروا المعلّم بالسبب بضغطتين.") && visible("اذكر السبب") && visible("سمّعوا له في البيت"))
            "7-no-meeting" -> assertTrue(visible("لا لقاء اليوم.")); "8-two" -> assertTrue(visible("سمّعوا لها في البيت") && described("لينا") && visible("في الحلقة") && visible("حضرت اليوم، وتقريرها لم يصل بعد."))
            "a-applying" -> assertTrue(visible("لقاء التعارف والاختبار: يقرأ الطالب") && visible("القبول النهائي") && described("المرحلة ٣ من ٧")); "b-none" -> assertTrue(visible("لا طلبات بعد"))
        }
    }
    @Test fun familyHome() = homes("parent", "home-parent", familyStates(), seen = ::familySays)
    @Test fun familyHomeByNight() = homes("parent", "home-parent-night", familyStates().filter { it.first in setOf("1-message", "3-report", "4-absent", "8-two") }, night, seen = ::familySays)
    @Test fun familyHomeWhole() = homes("parent", "home-parent-whole", familyStates(), whole, seen = ::familySays)
    @Test fun familyHomeLittle() = homes("parent", "home-parent-little", familyStates(), little, seen = ::familySays)
    @Test fun familyHomeInLargeLetters() = homes("parent", "home-parent-large", familyStates(), phone, 1.3f, seen = ::familySays)
    @Test fun familyHomeInTheLargest() = homes("parent", "home-parent-largest", familyStates().take(4), phone, 1.6f, seen = ::familySays)

    private val NAMES = listOf("بشر", "سالم", "كريم", "وائل", "رامي", "أنس", "زيد", "نبيل", "هاني", "فارس", "عبد الرحمن", "يوسف", "ماجد", "طارق", "خليل", "نوح", "إياد", "حازم", "قيس", "لؤي")
    private val HERS = listOf("لينا", "سمر", "هالة", "وفاء", "نجاة", "رنا", "دانا")
    /** The roll with these names: h heard, p present, l late, a absent, and w for whoever has no mark yet. */
    private fun roll(marks: String, names: List<String> = NAMES, girls: Boolean = false, open: Boolean = true): JsonObject = rows(*marks.mapIndexed { i, mark ->
        val chosen = when (mark) { 'h', 'p' -> "حاضر"; 'l' -> "متأخّر"; 'a' -> "غائب"; else -> null }
        json("""{"id":"R$i","title":"${names[i]}","sub":"${if (mark == 'h') "ممتاز · علامتان" else "حفظ: القمر ٣–٩"}","avatar":{"letter":"${names[i].take(1)}","girl":$girls},"action":{"type":"open","screen":"student/R$i","title":"${names[i]}"}}""").apply {
            if (mark == 'h') addProperty("trailing", "٩٤")
            if (open) add("segments", com.google.gson.JsonArray().apply { listOf("حاضر" to "green", "متأخّر" to "blue", "غائب" to "warn").forEach { (label, tone) -> add(json("""{"label":"$label","selected":${label == chosen},"tone":"$tone","action":{"type":"command","name":"setAttendance","args":["R$i","2026-12-27","${mapOf("حاضر" to "present", "متأخّر" to "late", "غائب" to "absent")[label]}","الشيخ فارس"]}}""")) } })
        }
    }.toTypedArray())
    private fun turnOf(i: Int, names: List<String> = NAMES, say: String = "حفظ: القمر ٣–٩"): JsonObject = json("""{"type":"steps","eyebrow":"التالي في الدور","title":"${names[i]}","say":"$say","steps":[],"primary":{"label":"ابدأ التسميع","icon":"mic","action":{"type":"recite","target":{"studentId":"R$i","studentName":"${names[i]}","girl":false,"by":"الشيخ فارس","home":false,"portionType":"hifz","label":"القمر ٣–٩","span":{"kind":"quran","from":54003,"to":54009},"page":528,"lastPage":529}}}}""")
    private val closing get() = json("""{"type":"buttons","items":[{"label":"اختم اللقاء","icon":"check","style":"green","action":{"type":"form","title":"اختم اللقاء","fields":[],"submitLabel":"اختم","name":"closeSitting","args":[]}}]}""")
    /** The sitting with another roll in the place of the saved one; what waits for the teacher stays. */
    private fun sitting(roll: JsonObject, next: JsonObject?, vararg more: JsonObject): List<JsonObject> = faster(home("teacher").let { all -> all.take(3) + listOfNotNull(next) + all[4] + roll + all.drop(6).filter { it.s("type") != "buttons" } + more })
    private fun teacherStates(): List<Pair<String, List<JsonObject>>> = listOf(
        "1-real" to faster(home("teacher")), "2-nine" to sitting(roll("hhpphpawp"), turnOf(5), closing), "3-ten" to sitting(roll("hhpphpawpp"), turnOf(5), closing), "4-twelve" to sitting(roll("hhpphpawppwl"), turnOf(5), closing), "5-twenty" to sitting(roll("hhpphpawpplphpwaplpp"), turnOf(5), closing),
        "6-one" to sitting(roll("p"), turnOf(0), closing), "7-before" to sitting(roll("www"), turnOf(1)), "8-all-heard" to sitting(roll("hhh"), null, closing), "9-no-one-next" to sitting(roll("hhhpawp"), null, closing),
        "a-closed" to home("teacher").let { all -> all.take(3) + json("""{"type":"note","tone":"green","icon":"check","title":"خُتم لقاء اليوم","text":"سُمّع ٢ من ٣.","action":{"label":"أعد فتحه","action":{"type":"command","name":"reopenSitting","args":[]}}}""") + roll("hhp", open = false) },
        "b-no-meeting" to home("teacher").let { all -> all.take(3) + json("""{"type":"note","tone":"blue","icon":"calendar","title":"اللقاء القادم الأحد","text":"جهّز المقرّر وسجّل من الآن ما يلزم."}""") + roll("www", open = false) },
        "c-no-halaqa" to listOf(home("teacher")[0], json("""{"type":"empty","icon":"halaqa","title":"لا حلقة بعد","text":"تظهر هنا حلقتك حين تُسنَد إليك."}""")),
        "d-girls" to sitting(roll("hppplwp".replaceFirst('l', 'w'), HERS, true), turnOf(2, HERS, "حفظ: الكهف ٥٤–٦١"), closing),
        "e-long-portion" to sitting(roll("ppp"), turnOf(1, say = "مراجعة بعيدة: آل عمران ١٩٥ – النساء ٦"), closing),
    )
    private fun teacherSays(name: String) {
        when (name) {
            "1-real" -> assertTrue(visible("ابدأ التسميع") && described("حلقة عاصم") && visible("حلقة نافع") && visible("حضر اثنان من ٣، ولم يُسمَّع لأحدٍ بعد") && visible("حضر الكلّ") && visible("القرعة") && visible("المؤقّت") && visible("اعرض الباقي (٢)") && visible("اختم اللقاء") && visible("سجّل بديلاً اليوم") && described("كريم، لم يحضر بعد"))
            "2-nine" -> assertTrue(visible("حضر ٧ من ٩، وسُمّع لثلاثة") && described("بشر، سُمّع له، ٩٤") && described("زيد، غائب")); "4-twelve", "5-twenty" -> assertTrue(described("الحلقة. حضر"))
            "7-before" -> assertTrue(visible("حضر الكلّ") && visible("ابدأ التسميع مع سالم") && visible("اللقاء اليوم")); "8-all-heard" -> assertTrue(visible("سُمّع للجميع") && visible("٣ من ٣") && compose.onAllNodesWithText("اختم اللقاء").fetchSemanticsNodes().size == 1)
            "9-no-one-next" -> assertTrue(visible("لا أحد في الدور") && visible("سُمّع ٣ من ٧")); "a-closed" -> assertTrue(visible("خُتم اللقاء") && visible("أعد فتحه") && visible("جهّز المقرّر") && !visible("القرعة")); "b-no-meeting" -> assertTrue(visible("اللقاء القادم") && visible("الأحد") && visible("جهّز المقرّر"))
            "c-no-halaqa" -> assertTrue(visible("لا حلقة بعد") && !visible("ابدأ التسميع")); "d-girls" -> assertTrue(described("لينا، سُمّع لها، ٩٤")); "e-long-portion" -> assertTrue(visible("مراجعة بعيدة: آل عمران ١٩٥ – النساء ٦"))
        }
    }
    @Test fun teacherHome() = homes("teacher", "home-teacher", teacherStates(), seen = ::teacherSays)
    @Test fun teacherHomeByNight() = homes("teacher", "home-teacher-night", teacherStates().filter { it.first in setOf("1-real", "2-nine", "5-twenty", "8-all-heard", "d-girls") }, night, seen = ::teacherSays)
    @Test fun teacherHomeWhole() = homes("teacher", "home-teacher-whole", teacherStates().filter { it.first in setOf("1-real", "2-nine", "5-twenty", "a-closed", "d-girls") }, whole, seen = ::teacherSays)
    @Test fun teacherHomeLittle() = homes("teacher", "home-teacher-little", teacherStates(), little, seen = ::teacherSays)
    @Test fun teacherHomeInLargeLetters() = homes("teacher", "home-teacher-large", teacherStates().take(4), phone, 1.3f, seen = ::teacherSays)
    @Test fun teacherHomeInTheLargest() = homes("teacher", "home-teacher-largest", teacherStates().take(2), phone, 1.6f, seen = ::teacherSays)
    @Test fun teacherHomeOnATablet() = homes("teacher", "home-teacher-tablet", teacherStates().take(4), "w1024dp-h1100dp-mdpi", seen = ::teacherSays)

    private fun adminStates(): List<Pair<String, List<JsonObject>>> = listOf(
        "1-real" to home("admin"), "2-no-meeting" to home("admin").filter { b -> b.a("items").none { it.s("label") == "حضر اليوم" } },
        "3-many" to home("admin").onEach { b -> b.a("items").forEach { item -> if (item.s("label") == "حضر اليوم") { item.addProperty("value", "١٢٧"); item.addProperty("of", "١٥٠") }; if (item.s("label") == "سُمّع اليوم") item.addProperty("value", "٩٨") } },
        "4-none-came" to home("admin").onEach { b -> b.a("items").forEach { item -> if (item.s("label") == "حضر اليوم") { item.addProperty("value", "٠"); item.addProperty("of", "٣٢") } } },
    )
    private fun adminSays(name: String) {
        assertTrue(name, visible("٢٤ طلباً بانتظاركم") && visible("يحتاجون متابعة") && visible("لينا النموذجي") && visible("لم يُوقَّع الدفتر منذ أسبوعين") && described("حلقة عاصم، الشيخ فارس النموذجي، ٣ طلاب من ١٠ مقاعد"))
        when (name) { "1-real" -> assertTrue(described("حضر ٢ من ١٦ اليوم") && visible("سُمّع لهم") && visible("حلقات")); "2-no-meeting" -> assertTrue(visible("لا لقاء اليوم") && described("١٦ طالباً في البرنامج")); "3-many" -> assertTrue(described("حضر ١٢٧ من ١٥٠ اليوم")); "4-none-came" -> assertTrue(described("حضر صفر من ٣٢ اليوم")) }
    }
    @Test fun adminHome() = homes("admin", "home-admin", adminStates(), seen = ::adminSays)
    @Test fun adminHomeByNight() = homes("admin", "home-admin-night", adminStates().take(2), night, seen = ::adminSays)
    @Test fun adminHomeWhole() = homes("admin", "home-admin-whole", adminStates().take(1), whole, seen = ::adminSays)
    @Test fun adminHomeLittle() = homes("admin", "home-admin-little", adminStates(), little, seen = ::adminSays)
    @Test fun adminHomeInLargeLetters() = homes("admin", "home-admin-large", adminStates().take(2), phone, 1.3f, seen = ::adminSays)

    /** Before the first answer, and when it cannot be had: a sky all the same, with its greeting and what may be done. */
    @Test fun homeBeforeItsFirstAnswer() {
        RuntimeEnvironment.setQualifiers(phone); Studio.role = "student"; val shell = Studio.screen("home").o("shell")!!; val nav = Nav("today"); var error by mutableStateOf<String?>(null); var asked = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav, LocalShell provides shell) { DockFrame(nav, shell) { HomeHost(Route("today"), null, null, emptyList(), error, false, {}) { asked++ } } } } }
        repeat(40) { tick() }; assertTrue(visible("بشر") && !broken()); shot("home-student-waits", "1-waits")
        compose.runOnUiThread { error = "لا يوجد اتصال؛ تأكّد من الشبكة ثم حاول." }; repeat(20) { tick() }; assertTrue(visible("لا يوجد اتصال") && broken()); shot("home-student-waits", "2-failed")
        press("حاول مرّةً أخرى"); assertTrue("it was not asked again", asked == 1)
    }

    /* ——— The words of a sky are read: by day and by night, 4.5 to 1 at the least, against the lightest of what stands beside them ——— */
    private fun light(color: Int): Double { fun part(v: Int): Double { val c = v / 255.0; return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4) }; return 0.2126 * part(android.graphics.Color.red(color)) + 0.7152 * part(android.graphics.Color.green(color)) + 0.0722 * part(android.graphics.Color.blue(color)) }
    /** Null when the word is not on the sky: the page under it is white, and its words are dark. */
    private fun read(image: Bitmap, text: String, ink: Long): Double? {
        val at = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.firstOrNull { it.bottom < image.height * 0.5f } ?: return null
        val x = listOf(at.left - 4, at.right + 4).map { it.toInt().coerceIn(0, image.width - 1) }; val y = listOf(at.top + 3, at.center.y, at.bottom - 3).map { it.toInt().coerceIn(0, image.height - 1) }
        val behind = x.flatMap { px -> y.map { py -> light(image.getPixel(px, py)) } }.max(); val word = light(ink.toInt())
        return (maxOf(word, behind) + 0.05) / (minOf(word, behind) + 0.05)
    }
    private fun legible(role: String, states: List<Pair<String, List<JsonObject>>>, qualifiers: String, vararg words: Pair<String, Long>) {
        val told = mutableListOf<String>()
        homes(role, "legible-$role" + if ("night" in qualifiers) "-night" else "", states, qualifiers) { name -> val image = picture(); words.forEach { (text, ink) -> read(image, text, ink)?.let { ratio -> told += "$name «$text» %.2f".format(ratio); assertTrue("$name: «$text» is read at only %.2f".format(ratio), ratio >= 4.5) } } }
        assertTrue("none of the words was found: $told", told.size >= words.size / 2)
    }
    /** No words of a sky lie under its button, whatever the size of the letters. */
    private fun clear(set: String, name: String, button: String, vararg words: String) {
        val on = compose.onAllNodesWithText(button).fetchSemanticsNodes().map { it.boundsInRoot }.minByOrNull { it.top } ?: error("$set $name has no «$button»")
        // The steps are said as one: their words are found in that.
        fun said(text: String) = (compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes() + compose.onAllNodesWithContentDescription("$text، ", substring = true, useUnmergedTree = true).fetchSemanticsNodes()).map { it.boundsInRoot }.minByOrNull { it.top }
        words.forEach { text -> said(text)?.let { at -> assertTrue("$set $name: «$text» ends at ${at.bottom}, and the button begins at ${on.top}", at.bottom <= on.top + 2f || at.top > on.bottom) } }
    }
    private fun skyIsClear(set: String, qualifiers: String, letters: Float) = homes("student", set, studentStates().filter { it.first in setOf("1-now", "4-heard", "7-none", "8-four") }, qualifiers, letters) { name ->
        when (name) { "4-heard" -> clear(set, name, "انظر إلى بستانك", "+١٢ ثمرة", "٥ علامات", "ممتاز مرتفع"); "7-none" -> clear(set, name, "افتح مصحفك", "المقرّر يضعه معلّمك قبل اللقاء، فيظهر هنا."); else -> clear(set, name, "تابع: كرّر مع الإخفاء", "سمّع", "تحفة الأطفال ٢٤–٢٥") }
    }
    @Test fun nothingLiesUnderTheButton() = skyIsClear("clear", little, 1f)
    @Test fun nothingLiesUnderTheButtonInLargeLetters() = skyIsClear("clear-large", phone, 1.3f)
    @Test fun nothingLiesUnderTheButtonInTheLargest() = skyIsClear("clear-largest", phone, 1.6f)
    private val WHITE = 0xFFFFFFFF; private val PALE = 0xFFE1ECFA; private val GREEN = 0xFFC6E2A4
    private val onHis = arrayOf("السلام عليكم يا" to PALE, "بشر" to WHITE, "مقرّر اليوم · حفظ" to GREEN, "الفتح ١–٥" to WHITE, "الواقعة ٧٩ – الحديد ٣" to WHITE, "تحفة الأطفال ٢٤–٢٥" to WHITE, "مراجعة" to PALE, "حلقتك اليوم" to WHITE, "في القاعة ١، مع الشيخ فارس النموذجي" to WHITE, "المقرّر يضعه معلّمك قبل اللقاء، فيظهر هنا." to WHITE, "تقريرك اليوم" to GREEN, "ممتاز مرتفع" to WHITE)
    @Test fun hisSkyIsReadByDay() = legible("student", studentStates().filter { it.first in setOf("1-now", "4-heard", "7-none") }, phone, *onHis)
    @Test fun hisSkyIsReadByNight() = legible("student", studentStates().filter { it.first in setOf("1-now", "4-heard", "7-none") }, night, *onHis)
    @Test fun hisSkyIsReadOnALittlePhone() = legible("student", studentStates().filter { it.first in setOf("1-now", "4-heard", "7-none") }, little, *onHis)
    private val onTheirs = arrayOf("السلام عليكم، هاني" to PALE, "حضر اليوم، وتقريره لم يصل بعد." to WHITE, "حضر اليوم، ودرجته ٩٥: ممتاز مرتفع، ٥ علامات." to WHITE, "غاب بشر الأحد. أخبروا المعلّم بالسبب بضغطتين." to WHITE)
    @Test fun theFamilysSkyIsReadByDay() = legible("parent", familyStates().take(4), phone, *onTheirs)
    @Test fun theFamilysSkyIsReadByNight() = legible("parent", familyStates().take(4), night, *onTheirs)
    private val onTeachers = arrayOf("السلام عليكم، الشيخ فارس" to PALE, "حلقة نافع" to PALE, "سالم" to WHITE, "حفظ: الحاقة ١٣–٣٠" to PALE, "سُمّع للجميع" to WHITE, "٣ من ٣" to PALE)
    @Test fun theTeachersSkyIsReadByDay() = legible("teacher", teacherStates().filter { it.first in setOf("1-real", "8-all-heard") }, phone, *onTeachers)
    @Test fun theTeachersSkyIsReadByNight() = legible("teacher", teacherStates().filter { it.first in setOf("1-real", "8-all-heard") }, night, *onTeachers)
    private val onTheOffice = arrayOf("إدارة" to PALE, "ناشئ وناشئة" to WHITE, "سُمّع لهم" to PALE, "حلقات" to PALE)
    @Test fun theOfficesSkyIsReadByDay() = legible("admin", adminStates().take(2), phone, *onTheOffice)
    @Test fun theOfficesSkyIsReadByNight() = legible("admin", adminStates().take(2), night, *onTheOffice)

    /* ——— «تحدّي الوِرد» ——— */
    private val challenge get() = JsonParser.parseString("""{"seed":5,"list":[{"kind":"حفظ","name":"الفتح ١–٥","from":48001,"to":48005},{"kind":"مراجعة","name":"الواقعة ٧٩ – الحديد ٣","from":56079,"to":57003}]}""").asJsonObject
    private fun asked(): Verse { val all = versesOn(MushafStore.cached(511) ?: error("the page did not come"), Finder.book(app)); return all.first { visible(it.place) } }
    private fun touchWord(text: String) { compose.onAllNodesWithContentDescription(text).let { nodes -> nodes[nodes.fetchSemanticsNodes().indexOfFirst { SemanticsActions.OnClick in it.config }.coerceAtLeast(0)] }.performSemanticsAction(SemanticsActions.OnClick); repeat(6) { tick() } }
    /** The words that are touched to put the ayah in its order. */
    private fun taken(verse: Verse) = verse.words.takeLast(if (verse.words.size <= 8) minOf(verse.words.size, 6) else 5)
    /** The place that is open, read from what the ayah says of itself. */
    private fun missing(verse: Verse): Int = verse.words.indices.first { gap -> described(verse.words.mapIndexed { i, w -> if (i == gap) "مكانٌ مفتوح" else w.text }.joinToString(" ")) }
    private fun played(set: String, role: String, qualifiers: String, slips: Boolean) {
        place(role, Route("challenge", native = challenge, kind = "challenge"), qualifiers); val girl = role == "student-girl"
        settle("the challenge") { visible(if (girl) "رتّبي الآية" else "رتّب الآية") }
        var count = 0; val kinds = mutableListOf<String>()
        while (count < 5) {
            count++; val verse = asked()
            when {
                visible(if (girl) "رتّبي الآية" else "رتّب الآية") -> {
                    kinds += "order"; val words = taken(verse)
                    if (slips && count == 1) { val wrong = words.first { it.plain != words[0].plain }; touchWord(wrong.text); assertTrue("it was scolded", described("ليست هي")); touchWord(wrong.text); shot(set, "1-order-hint") }
                    // Two quick touches are one, and the words that are left close up with no hole between them.
                    words.forEachIndexed { i, word -> touchWord(word.text); if (i == 1) { repeat(8) { tick() }; shot(set, "$count-order") } }
                }
                visible("أيّ كلمةٍ مكانها؟") -> { kinds += "fill"; repeat(4) { tick() }; shot(set, "$count-fill"); touchWord(verse.words[missing(verse)].text) }
                else -> { kinds += "next"; assertTrue(visible("ما التالية؟")); shot(set, "$count-next"); val next = versesOn(MushafStore.cached(511)!!, Finder.book(app)).first { it.code == verse.code + 1 }; touchWord(next.words.take(if (next.words.size <= 5) 5 else 4).joinToString(" ") { it.text } + if (next.words.size <= 5) "" else "…") }
            }
            repeat(6) { tick() }; shot(set, "$count-done"); repeat(30) { tick() }
        }
        assertTrue(kinds.toString(), kinds == listOf("order", "fill", "next", "fill", "order"))
        settle("its end") { visible(if (girl) "أتممتِ خمسة" else "أتممتَ خمسة") }; shot(set, "6-ended"); assertTrue(visible(if (girl) "انتهيتِ" else "انتهيت"))
        assertTrue("the day was not counted as a day of reading", ReadDays.list.size == 1 && visible("انتهيت") && Studio.writes.isEmpty())
        // What was hard is asked for once more, and nothing else is said of it.
        if (slips) { assertTrue(visible("آيةٌ تحتاج مرّةً أخرى")); press(if (girl) "أعيديها مرّةً" else "أعدها مرّةً"); settle("the hard one again") { visible(if (girl) "رتّبي الآية" else "رتّب الآية") }; shot(set, "7-again") } else assertTrue(visible("تحدٍّ آخر"))
        finish()
    }
    @Test fun hePlaysTheChallenge() = played("challenge", "student", phone, slips = true)
    @Test fun shePlaysItByNight() = played("challenge-girl-night", "student-girl", night, slips = false)
    @Test fun hePlaysItOnALittlePhone() = played("challenge-little", "student", little, slips = false)
    @Test fun challengeWithNoPortionAsksForAPassage() { place("student", challengeRoute(null)); repeat(20) { tick() }; assertTrue("no passage was asked for", visible("اختر المقطع")) }
    @Test fun challengeWithoutANetworkSaysSo() { Studio.down = true; place("student", Route("challenge", native = JsonParser.parseString("""{"list":[{"name":"المجادلة ١–٦","from":58001,"to":58006}]}""").asJsonObject, kind = "challenge")); settle("it says so") { visible("تعذّر فتح الصفحة") }; shot("challenge", "8-no-network"); finish() }

    /* ——— «القرعة» and «المؤقّت» ——— */
    private fun draw(set: String, roll: JsonObject, qualifiers: String = phone): Nav {
        val route = drawRoute(roll.a("rows"), emptySet(), "h-test", null).let { it.copy(native = it.native!!.apply { addProperty("seed", 4) }) }
        return place("teacher", route, qualifiers).also { repeat(70) { tick() }; shot("draw", set) }
    }
    @Test fun theDrawFallsOnOneOfThoseWhoWait() {
        draw("1-nine", roll("hhpphpawp")); val waiting = listOf("كريم", "وائل", "أنس", "هاني")
        assertTrue(visible("ابدأ معه") && visible("يُختار ممّن حضر ولم يُسمَّع له بعد:") && visible("كريم، ووائل، وأنس، وهاني."))
        val first = Lots.drawn(app, "h-test").map { NAMES[it.drop(1).toInt()] }; assertTrue(first.toString(), first.single() in waiting && compose.onAllNodesWithText(first[0]).fetchSemanticsNodes().isNotEmpty())
        press("اختر غيره"); repeat(70) { tick() }; val two = Lots.drawn(app, "h-test"); assertTrue("the same one came twice: $two", two.toSet().size == 2); assertTrue(Studio.writes.isEmpty()); shot("draw", "2-another"); finish()
    }
    @Test fun theDrawByNightForGirls() { draw("3-girls-night", roll("hpppwpp", HERS, true), night); assertTrue(visible("ابدأ معها") && visible("اختر غيرها") && visible("تُختار ممّن حضرن")); finish() }
    @Test fun theDrawOfOneAndOfMany() { draw("4-one", roll("hhp"), little); assertTrue(visible("كريم") && visible("ابدأ معه") && !visible("اختر غيره")); finish() }
    @Test fun theDrawAmongTwenty() { draw("5-twenty", roll("hhpphpawpplphpwaplpp")); assertTrue(visible("ابدأ معه")); finish() }
    @Test fun theDrawWithNoOneLeft() { val nav = draw("6-none", roll("hha")); assertTrue(visible("سُمّع لكلّ من حضر")); press("عُد إلى الحلقة"); assertTrue(nav.stack.size == 1); finish() }
    /** «ابدأ معه» goes to what is left for him to recite, by asking his own screen for it. */
    @Test fun whoeverIsDrawnRecites() {
        val nav = draw("7-real", home("teacher").first { it.s("type") == "rows" && seatsOf(it.a("rows")) != null }); assertTrue(visible("سالم"))
        press("ابدأ معه"); settle("his recitation") { nav.stack.last().kind == "recite" }
        assertTrue(nav.stack.toString(), nav.stack.last().native!!.s("studentId") == "NSH-1001" && nav.stack.none { it.kind == "draw" })
    }
    @Test fun theTurnIsTimed() {
        place("teacher", Route("timer", native = json("""{"who":"سالم"}"""), kind = "timer")); assertTrue(visible("ابدأ") && described("٥ دقائق، بقيت من دور سالم") && !visible("ابدأ من أوّله")); shot("timer", "1-ready")
        press("ابدأ"); assertTrue(visible("أوقفه قليلاً") && visible("ابدأ من أوّله") && Turn.ends > System.currentTimeMillis()); shot("timer", "2-goes")
        press("٣ دقائق"); assertTrue("another length did not begin it anew", Turn.minutes == 3 && Turn.rest(System.currentTimeMillis()) > 170_000L && visible("أوقفه قليلاً"))
        press("أوقفه قليلاً"); val left = Turn.rest(System.currentTimeMillis()); assertTrue(visible("تابع") && Turn.ends == 0L && Turn.rest(System.currentTimeMillis() + 60_000L) == left)
        // Its end is a time of the clock: it is right after the app was left, and it is felt once.
        val now = System.currentTimeMillis(); compose.runOnUiThread { Turn.again(app, now - 179_000L) }; val end = Turn.ends; Turn.load(app); assertTrue(Turn.ends == end)
        settle("its end") { visible("دورٌ جديد") }; assertTrue(described("انتهى الدور")); shot("timer", "3-over")
        assertTrue("it shook before its end, or twice", !Turn.tells(app, end, end - 1) && Turn.tells(app, end, end) && !Turn.tells(app, end, end + 10)); assertTrue("an end of long ago was felt", !Turn.tells(app, end + 1, end + 600_000L))
        press("دورٌ جديد"); assertTrue(visible("ابدأ") && !Turn.begun()); finish()
    }
    @Test fun theTimerByNightOnALittlePhone() { Turn.start(app, System.currentTimeMillis() - 140_000L); place("teacher", Route("timer", kind = "timer"), "w360dp-h640dp-night-xhdpi"); assertTrue(described("بقيت من الدور")); shot("timer", "4-little-night"); finish() }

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
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { Inside("thread", blocks) } } } }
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
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav) { Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { Inside("student", rows) } } } }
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
        for (kind in listOf("olive", "fig", "pomegranate", "palm", "vine")) assertTrue(kind, (Arts.of(app, "tree-$kind")?.curves?.size ?: 0) > (Arts.of(app, "tree-$kind-bare")?.curves?.size ?: 99))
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
        settle("the plan") { visible("اعتمد الكلّ") }; assertTrue("how many wait is not said", visible("أربعة مقرّراتٍ تنتظر اعتمادك"))
        shot("use", "6-plans")
        press("اعتمد الكلّ"); assertTrue("it was not asked", visible("اعتماد مقرّر ٤ طلاب؟") && Studio.writes.isEmpty())
        compose.onAllNodesWithText("اعتمد الكلّ").let { all -> all[all.fetchSemanticsNodes().lastIndex] }.performSemanticsAction(SemanticsActions.OnClick); repeat(24) { tick() }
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

    /* ——— 1.6.0: the inner screens under their low sky ——— */
    /** Blocks as a screen of their own, with no server behind them. */
    @Composable private fun Inside(id: String, blocks: List<JsonObject>, title: String = "الاسم", error: String? = null) = LowHost(Route(id), if (error == null) JsonObject().apply { addProperty("title", title) } else null, blocks, false, error, false, {}) {}
    private class Seen(val name: String, val id: String, val title: String, val blocks: List<JsonObject>, val error: String? = null)
    private fun seen(role: String, name: String, key: String, edit: (List<JsonObject>) -> List<JsonObject> = { it }): Seen {
        Studio.role = role; val screen = Studio.screen(key).o("screen")!!; val id = key.substringBefore('|')
        return Seen(name, id, screen.s("title") ?: "", edit(drawn(id, screen, emptySet()).map { it.deepCopy() }))
    }
    /** Screens of one role, one after another, each over the tab it belongs to. */
    private fun inner(role: String, set: String, list: List<Seen>, qualifiers: String = phone, letters: Float = 1f, away: Boolean = false, rests: () -> Boolean = { true }, look: (String) -> Unit = {}) {
        Studio.role = role; RuntimeEnvironment.setQualifiers(qualifiers); if (letters != 1f) RuntimeEnvironment.setFontScale(letters)
        val shell = Studio.screen("home").o("shell")!!; val tabs = shell.a("tabs").mapNotNull { it.s("id") }; val nav = Nav(tabs.first()); var shown by mutableStateOf(list[0])
        fun open(s: Seen) { if (s.id in tabs) { nav.tab = s.id; nav.stacks[s.id] = listOf(Route(s.id)) } else { nav.tab = tabs.last(); nav.stacks[nav.tab] = listOf(Route(nav.tab), Route(s.id)) } }
        open(list[0]); compose.mainClock.autoAdvance = false; if (away) runCatching { Studio.down = true; kotlinx.coroutines.runBlocking { Api.screen("home", emptyMap(), null) } }
        compose.setContent {
            val current = LocalView.current; SideEffect { view = current }
            NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav, LocalShell provides shell, LocalDay provides java.time.LocalDate.of(2026, 12, 27)) {
                Surface(Modifier.fillMaxSize(), color = LocalPalette.current.paper) { DockFrame(nav, shell) { key(shown) { Inside(shown.id, shown.blocks, shown.title, shown.error) } } }
            } }
        }
        for (s in list) { compose.runOnUiThread { open(s); shown = s }; repeat(40) { tick() }; if (!rests()) settle("${s.name} comes to rest", ready = rests); if (away) assertTrue("${s.name}: no word that there is no network", visible("بلا اتصال") || s.error != null); shot(set, s.name); look(s.name) }
        Studio.down = false; Api.back(); finish()
    }
    private fun List<JsonObject>.with(type: String, edit: JsonObject.() -> Unit): List<JsonObject> = map { if (it.s("type") == type) it.apply(edit) else it }
    private fun gardenOf(role: String, juz: Int, part: Double, vararg decor: String, more: List<JsonObject> = emptyList()): Seen = seen(role, "garden-%02d".format(juz) + if (decor.isEmpty()) "" else "-bought", "garden") { all -> all.with("garden") { addProperty("juz", juz); addProperty("part", part); add("decor", com.google.gson.JsonArray().apply { decor.forEach { add(it) } }) } + more }
    private fun gardens(role: String): List<Seen> = listOf(gardenOf(role, 0, 0.3), gardenOf(role, 1, 0.12), gardenOf(role, 4, 0.47), gardenOf(role, 7, 0.6), gardenOf(role, 14, 0.8), gardenOf(role, 15, 0.9), gardenOf(role, 22, 0.35), gardenOf(role, 30, 0.0))
    private val everything = arrayOf("flowers", "lantern", "bench", "birds", "palm", "fountain", "stream", "arch", "well", "kite", "sign", "moon", "stars")
    /** The real garden is read, laid and grown before its picture is taken; its white words are read against the sky behind them, and nothing of it is left out. */
    private fun meadows(role: String, set: String, list: List<Seen>, qualifiers: String = phone, letters: Float = 1f, away: Boolean = false, look: (String) -> Unit = {}) = inner(role, set, list, qualifiers, letters, away, { Gardens.resting }) { name ->
        assertTrue("$name: the garden was not laid", Gardens.last() != null)
        val image = picture(); val words = listOf("بستاني", "منه", "الجزء الأوّل", "بارك الله", "بلا اتصال", "حفظت", "الأولى", "ثلاثون")
        for (word in words) compose.onAllNodesWithText(word, substring = true, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.bottom < image.height * 0.33f && it.height > 0f }.forEach { at ->
            // The lightest of what is round the word, a little off its letters.
            val y = listOf(at.top + 3, at.center.y, at.bottom - 3).map { it.toInt().coerceIn(0, image.height - 1) }; val x = listOf(at.left - 5, at.left - 12, at.right + 5).map { it.toInt().coerceIn(0, image.width - 1) }
            val behind = x.flatMap { px -> y.map { py -> light(image.getPixel(px, py)) } }.max(); val clear = 1.05 / (behind + 0.05)
            assertTrue("$set $name: «$word» is read at ${"%.2f".format(clear)}", clear >= 4.5)
        }
        look(name)
    }
    @Test fun gardensByDay() = meadows("student", "inner-garden", gardens("student") + gardenOf("student", 4, 0.47, *everything, more = listOf(json("""{"type":"chest","title":"صندوق الكرم ينتظرك","text":"أتممت يوماً بكلّ مهامّه؛ افتحه لترى ما فيه.","action":{"type":"command","name":"openChest","args":[]}}"""), json("""{"type":"meter","label":"موسم السقيا","value":40,"max":100,"text":"بقي ١٢ يوماً","tone":"blue"}""")))) { name ->
        assertTrue(name, visible(mapOf("garden-00" to "بذرتك الأولى تنمو", "garden-01" to "جزءٌ واحدٌ حفظتَه", "garden-04" to "أربعة أجزاءٍ حفظتَها", "garden-30" to "بارك الله لك فيها", "garden-04-bought" to "افتح الصندوق")[name] ?: "حفظتَها") && visible("البذرة"))
        assertTrue("$name: what is seen by night is not told", visible("تراهما في بستانك ليلاً") == (name == "garden-04-bought"))
        if (name == "garden-04") { assertTrue("a tree does not say its juz", described("الجزء ٢٧، نخلة") && described("الجزء ٢٦ · ٤٧٪، تنمو الآن")); touch("الجزء ٢٧، نخلة"); assertTrue(visible("الجزء ٢٧ · نخلة")); shot("inner-garden", "garden-04-touched") }
    }
    @Test fun gardensByNight() = meadows("student", "inner-garden-night", listOf(gardenOf("student", 0, 0.3), gardenOf("student", 1, 0.6), gardenOf("student", 4, 0.47), gardenOf("student", 15, 0.9), gardenOf("student", 30, 0.0), gardenOf("student", 4, 0.47, *everything)), night) { assertTrue(!visible("ليلاً")) }
    @Test fun gardensOfAGirl() = meadows("student-girl", "inner-garden-girl", listOf(gardenOf("student-girl", 4, 0.47), gardenOf("student-girl", 15, 0.9), gardenOf("student-girl", 30, 0.0), gardenOf("student-girl", 7, 0.6, *everything))) { name -> assertTrue(name, visible("حفظتِها") || visible("بارك الله لكِ فيها")); assertTrue(visible("تجوّلي في البستان")) }
    @Test fun gardensLittle() = meadows("student", "inner-garden-little", listOf(gardenOf("student", 0, 0.3), gardenOf("student", 1, 0.12), gardenOf("student", 4, 0.47), gardenOf("student", 30, 0.0), gardenOf("student", 4, 0.47, *everything)), little)
    @Test fun gardensInLargeLetters() = meadows("student", "inner-garden-large", listOf(gardenOf("student", 4, 0.47), gardenOf("student", 30, 0.0)), little, 1.3f)
    @Test fun gardensInTheLargest() = meadows("student", "inner-garden-largest", listOf(gardenOf("student", 4, 0.47)), phone, 1.6f)
    @Test fun gardenOnATablet() = meadows("student", "inner-garden-tablet", listOf(gardenOf("student", 4, 0.47), gardenOf("student", 30, 0.0), gardenOf("student", 4, 0.47, *everything)), "w768dp-h1024dp-mdpi")
    @Test fun gardenOnATabletOnItsSide() = meadows("student", "inner-garden-side", listOf(gardenOf("student", 15, 0.9)), "w1024dp-h768dp-land-mdpi")
    @Test fun gardenWithoutANetwork() = meadows("student", "inner-garden-away", listOf(gardenOf("student", 4, 0.47)), away = true)
    /** The ground is there before the trees; opened again, the garden is whole from its first frame, and nothing is read anew. */
    @Test fun gardenOpensWholeTheSecondTime() {
        val s = gardenOf("student", 4, 0.47); RuntimeEnvironment.setQualifiers(phone); Studio.role = "student"; val shell = Studio.screen("home").o("shell")!!; val nav = Nav("garden"); var here by mutableStateOf(true); Gardens.forget()
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav, LocalShell provides shell) { DockFrame(nav, shell) { if (here) Inside(s.id, s.blocks, s.title) } } } }
        repeat(8) { tick() }; shot("inner-garden", "first-1"); settle("the first garden", ready = { Gardens.resting && Gardens.last() != null }); val first = Gardens.last(); shot("inner-garden", "first-2")
        compose.runOnUiThread { here = false }; repeat(6) { tick() }; assertTrue("he only left it for a moment", Gardens.last() === first)
        compose.runOnUiThread { here = true }; repeat(3) { tick() }; assertTrue("it was made anew", Gardens.last() === first && Gardens.resting); shot("inner-garden", "second"); finish()
    }
    @Test fun gardenToWalkIn() { Studio.role = "student"; val garden = Studio.screen("garden").o("screen")!!.a("blocks").first { it.s("type") == "garden" }; place("student", Route("walk", native = garden, kind = "walk")); settle("the garden in its place") { Gardens.resting }; assertTrue(visible("٤ من ٣٠ جزءاً")); shot("inner-garden", "walk"); finish() }

    private fun studentScreens(role: String): List<Seen> { val id = if (role == "student") "NSH-1004" else "NSH-1003"
        return listOf(seen(role, "medals", "medals|student=$id"), seen(role, "medals-none", "medals|student=$id") { all -> all.with("rows") { a("rows").forEach { it.addProperty("tone", "muted"); it.remove("trailing") } } }, seen(role, "market", "market|student=$id"), seen(role, "market-empty", "market|corner=family"), seen(role, "market-poor", "market|student=$id") { all -> all.with("stats") { a("items")[0].addProperty("value", "٦") }.with("rows") { a("rows").forEach { it.remove("action") } } }, seen(role, "account", "account")) }
    @Test fun studentInner() = inner("student", "inner-student", studentScreens("student") + seen("student", "decor", "market|corner=decor")) { name -> when (name) { "medals" -> assertTrue(visible("أحد عشر وساماً نلتَها") && visible("وأربعةٌ في الطريق") && visible("في الطريق") && !visible("المرتبة ١")); "market" -> assertTrue(visible("ثمارك تكفي اثنتين من ستّ") && visible("١٤٦ ثمرة") && visible("اطلبها") && visible("ينقصك ٥٤")); "market-empty" -> assertTrue(visible("لا مكافآت من البيت بعد")); "market-poor" -> assertTrue(visible("ينقصك ٣٤ ثمرةً لأقربها")); "account" -> assertTrue(visible("تسجيل الخروج") && visible("الخصوصية") && visible("الشروط") && visible("حذف حسابي")) } }
    @Test fun studentInnerByNight() = inner("student", "inner-student-night", studentScreens("student"), night)
    @Test fun girlInner() = inner("student-girl", "inner-girl", studentScreens("student-girl")) { name -> if (name == "medals") assertTrue(visible("نلتِها")); if (name == "market") assertTrue(visible("ثماركِ تكفي")) }
    @Test fun studentInnerLittle() = inner("student", "inner-student-little", studentScreens("student"), little)
    @Test fun studentInnerLarge() = inner("student", "inner-student-large", studentScreens("student"), little, 1.3f)
    @Test fun studentInnerLargest() = inner("student", "inner-student-largest", studentScreens("student"), phone, 1.6f)

    private val twoChildren get() = kids(Triple("بشر", "", false), Triple("لينا", "", true))
    private fun familyScreens(): List<Seen> = listOf(seen("parent", "file", "file"), seen("parent", "file-two", "file") { listOf(twoChildren) + it }, seen("parent", "file-first-juz", "file") { all -> all.with("stats") { a("items")[0].addProperty("value", "٠") } }, seen("parent", "notebook", "notebook"), seen("parent", "notebook-two", "notebook") { listOf(twoChildren) + it }, seen("parent", "notebook-signed", "notebook") { all -> all.with("note") { addProperty("title", "وُقّع دفتر هذا الأسبوع"); addProperty("text", "جزاكم الله خيراً على المتابعة."); addProperty("icon", "check"); addProperty("tone", "green"); remove("action") } },
        seen("parent", "alerts", "alerts"), seen("parent", "alerts-old", "alerts") { all -> all.filter { it.s("type") != "buttons" } }, seen("parent", "words", "words|student=NSH-1004"), seen("parent", "lessons-none", "lessons|student=NSH-1004"), seen("parent", "rewards-none", "family-rewards"), seen("parent", "day-none", "day|date=2026-12-27|student=NSH-1004"), seen("parent", "day", "day|date=2026-12-23|student=NSH-1004"), seen("parent", "thread", "thread|student=NSH-1004"), seen("parent", "account", "account"))
    @Test fun familyInner() = inner("parent", "inner-parent", familyScreens()) { name -> when (name) { "file" -> assertTrue(visible("أربعة أجزاءٍ من ثلاثين") && visible("والخامس ينمو: ٤٧٪ منه") && visible("لقاءاتٌ متتالية") && described("أربع أشجار، لكلّ جزءٍ شجرة")); "notebook" -> assertTrue(visible("وقّعت") && visible("هذا الأسبوع") && visible("الأسبوع الماضي") && visible("لا شيء بعد")); "notebook-signed" -> assertTrue(visible("وُقّع دفتر هذا الأسبوع") && !visible("وقّعت")); "alerts" -> assertTrue(visible("وصل جديد") && visible("آخره رسالةٌ عن بشر، الآن") && visible("علّمها مقروءة")); "alerts-old" -> assertTrue(visible("لا جديد")); "day" -> assertTrue(visible("٩٥") && visible("بلا علامةٍ واحدة")); "thread" -> assertTrue(visible("إبلاغ") && visible("جديد")) } }
    @Test fun familyInnerByNight() = inner("parent", "inner-parent-night", familyScreens().filter { it.name in setOf("file", "notebook", "alerts", "day", "thread", "account") }, night)
    @Test fun familyInnerLittle() = inner("parent", "inner-parent-little", familyScreens(), little)
    @Test fun familyInnerLarge() = inner("parent", "inner-parent-large", familyScreens(), little, 1.3f)
    @Test fun familyInnerLargest() = inner("parent", "inner-parent-largest", familyScreens().filter { it.name in setOf("file", "notebook", "alerts", "day", "thread") }, phone, 1.6f)
    @Test fun familyInnerAway() = inner("parent", "inner-parent-away", familyScreens().filter { it.name in setOf("file", "notebook", "alerts", "thread", "account") } + Seen("nothing-kept", "file", "الملف", emptyList(), "لا يوجد اتصال؛ تأكّد من الشبكة ثم حاول."), away = true) { name -> if (name == "nothing-kept") assertTrue(visible("حاول مرّةً أخرى")) }

    private fun circle(n: Int, girls: Boolean = false, needs: Int = 1): List<JsonObject> { val names = if (girls) HERS else NAMES; fun one(i: Int, risk: Boolean) = json("""{"id":"${if (risk) "risk-" else ""}$i","title":"${names[i % names.size]}${if (risk) "" else " التجريبي"}","sub":"${if (risk) "تأخّر مرّتين في أسبوعين، لم يُوقَّع الدفتر منذ أسبوعين، نزل متوسّطه" else "٤ جزء · السلسلة ٧"}","avatar":{"letter":"${names[i % names.size].take(1)}","girl":$girls}${if (risk) ",\"tone\":\"warn\"" else ",\"trailing\":\"٨٥\""},"action":{"type":"open","screen":"student/$i"}}""")
        return listOf(json("""{"type":"filter","key":"halaqa","value":"a","options":[{"value":"a","label":"${if (girls) "حلقة عائشة" else "حلقة عاصم"}"},{"value":"b","label":"حلقة نافع"}]}""")) + (if (needs == 0) emptyList() else listOf(section("يحتاجون انتباهك"), rows(*(0 until needs).map { one(it, true) }.toTypedArray()))) + section(if (girls) "حلقة عائشة" else "حلقة عاصم", "الشيخ فارس النموذجي") + rows(*(0 until n).map { one(it, false) }.toTypedArray()) }
    private fun teacherScreens(): List<Seen> = listOf(seen("teacher", "halaqa", "halaqa"), seen("teacher", "halaqa-calm", "halaqa|halaqa=h-nafi"), Seen("halaqa-one", "halaqa", "الحلقة", circle(1)), Seen("halaqa-eight", "halaqa", "الحلقة", circle(8, needs = 2)), Seen("halaqa-nine", "halaqa", "الحلقة", circle(9)), Seen("halaqa-girls", "halaqa", "الحلقة", circle(6, true, 2)), seen("teacher", "plan", "plan"), seen("teacher", "lessons-none", "plan|view=lessons"), seen("teacher", "activities", "plan|view=activities"), seen("teacher", "students", "students"), seen("teacher", "student", "student/NSH-1004"), seen("teacher", "student-to-hear", "student/NSH-1001"), seen("teacher", "thread", "staff-thread/NSH-1001"), seen("teacher", "account", "account"))
    @Test fun teacherInner() = inner("teacher", "inner-teacher", teacherScreens()) { name -> when (name) { "halaqa" -> assertTrue(visible("كريم يحتاج انتباهك") && described("كريم، يحتاج انتباهك") && visible("طلاب الحلقة") && visible("٤ أجزاء · ٧ لقاءاتٍ متتالية")); "halaqa-eight" -> assertTrue(visible("اثنان يحتاجان انتباهك") && visible("و١ غيرها")); "halaqa-girls" -> assertTrue(visible("اثنتان تحتاجان انتباهك") && visible("طالبات الحلقة")); "plan" -> assertTrue(visible("أربعة مقرّراتٍ تنتظر اعتمادك، أعدّها المساعد") && visible("اعتمد الكلّ")); "students" -> assertTrue(visible("خمسة طلاب")); "student" -> assertTrue(visible("متوسّطه ٨٥، وحضوره ٩٤٪") && visible("الأدب والسلوك") && described("تسميعٌ حرّ")); "student-to-hear" -> assertTrue(visible("سمّع: الحاقة ١٣–٣٠") && visible("بقي للتسميع")) } }
    @Test fun teacherInnerByNight() = inner("teacher", "inner-teacher-night", teacherScreens().filter { it.name in setOf("halaqa", "halaqa-girls", "plan", "student-to-hear", "activities") }, night)
    @Test fun teacherInnerLittle() = inner("teacher", "inner-teacher-little", teacherScreens(), little)
    @Test fun teacherInnerLarge() = inner("teacher", "inner-teacher-large", teacherScreens(), little, 1.3f)
    @Test fun teacherInnerLargest() = inner("teacher", "inner-teacher-largest", teacherScreens().filter { it.name in setOf("halaqa", "plan", "student-to-hear", "students") }, phone, 1.6f)
    @Test fun teacherInnerOnATablet() = inner("teacher", "inner-teacher-tablet", teacherScreens().filter { it.name in setOf("halaqa", "plan", "student-to-hear", "activities") }, "w820dp-h1180dp-mdpi")

    private fun officeScreens(): List<Seen> = listOf(seen("admin", "applications", "applications"), seen("admin", "applications-one", "applications|stage=received"), seen("admin", "applications-shut", "applications") { all -> all.with("filter") { addProperty("value", "closed") } }, seen("admin", "applications-none", "applications") { all -> all.take(1).map { b -> b.apply { a("options").forEach { if (it.has("badge")) it.addProperty("badge", 0) } } } + json("""{"type":"empty","icon":"inbox","title":"لا طلبات هنا"}""") }, seen("admin", "application", "application/NSH-1017"), seen("admin", "halaqas", "halaqas"), seen("admin", "halaqas-girls", "halaqas|track=girls"), seen("admin", "program", "program"), seen("admin", "more", "more"), seen("admin", "seats", "admin-halaqa/h-asim"), seen("admin", "seats-none", "admin-halaqa/h-asim") { all -> all.with("stats") { a("items")[0].addProperty("value", "٠") }.map { if (it.s("type") == "rows") json("""{"type":"empty","icon":"students","title":"لا طلاب بعد"}""") else it } },
        seen("admin", "student-girl", "student/NSH-1013"), seen("admin", "student-many", "student/NSH-1015"), seen("admin", "activity", "activity/act-seed-6"), seen("admin", "section", "section/sec-boys-young"), seen("admin", "students", "students"), seen("admin", "people", "people"), seen("admin", "settings", "settings"), seen("admin", "week", "settings/week"), seen("admin", "rewards", "settings/rewards"), seen("admin", "listening", "settings/listening"), seen("admin", "mutun", "settings/mutun"), seen("admin", "matn", "matn/tuhfa"), seen("admin", "matn-none", "matn/ajurrumiyya"), seen("admin", "reports", "reports"))
    @Test fun officeInner() = inner("admin", "inner-admin", officeScreens()) { name -> when (name) { "applications" -> assertTrue(visible("٢٤ طلباً في الطريق") && described("مقابلة، ٦") && visible("الطلبات المغلقة")); "applications-shut" -> assertTrue(visible("طلباتٌ مغلقة") && visible("كلّ ما في الطريق")); "applications-none" -> assertTrue(visible("لا طلبات في الطريق")); "application" -> { assertTrue(visible("استكمال الإجراءات") && visible("المرحلة السادسة من سبع") && visible("أتمّ القبول") && visible("إعفاء") && visible("قائمة الانتظار") && visible("اعتذار") && !visible("القرار")); press("المرحلة السادسة من سبع"); repeat(20) { tick() }; assertTrue("the stages did not open", visible("القبول النهائي")) }; "halaqas" -> assertTrue(visible("أربع حلقات، فيها ١٣ من ٤٠ مقعداً")); "program" -> assertTrue(visible("ثلاثة أنشطةٍ قادمة") && visible("كانون ١")); "seats" -> assertTrue(visible("٣ من ١٠ مقاعد") && visible("المستوى: تأسيسي")); "student-girl" -> assertTrue(visible("متوسّطها ٨٨، وحضورها ١٠٠٪") && visible("سمّع: الحشر ٢٣–٢٤")); "activity" -> assertTrue(visible("أنجز النشاط") && visible("ألغِ النشاط") && visible("احذف النشاط")); "people" -> { assertTrue(visible("أربعة حسابات") && described("ابحث بالاسم أو الرقم")); assertTrue("a title's letter is on a face", compose.onAllNodesWithText("أ").fetchSemanticsNodes().isEmpty()) }; "matn" -> assertTrue(visible("اعتمِده")) } }
    @Test fun officeInnerByNight() = inner("admin", "inner-admin-night", officeScreens().filter { it.name in setOf("applications", "applications-one", "application", "halaqas", "program", "settings", "matn") }, night)
    @Test fun officeInnerLittle() = inner("admin", "inner-admin-little", officeScreens(), little)
    @Test fun officeInnerLarge() = inner("admin", "inner-admin-large", officeScreens(), little, 1.3f)
    @Test fun officeInnerLargest() = inner("admin", "inner-admin-largest", officeScreens().filter { it.name in setOf("applications", "application", "halaqas", "program", "settings", "week") }, phone, 1.6f)
    @Test fun supervisorInner() = inner("supervisor", "inner-supervisor", listOf(seen("supervisor", "interviews", "interviews"), seen("supervisor", "interviews-none-wait", "interviews") { all -> all.filterIndexed { i, _ -> i < 3 } }, seen("supervisor", "slots", "slots"), seen("supervisor", "application", "application/NSH-1032"))) { name -> when (name) { "interviews" -> assertTrue(visible("مقابلتان، وطلبٌ ينتظر موعداً") && visible("رتّبها تلقائياً")); "interviews-none-wait" -> assertTrue(visible("لا أحد ينتظر موعداً")); "slots" -> assertTrue(visible("موعدان") && visible("افتح موعداً")); "application" -> assertTrue(visible("سجّل نتيجة اللقاء") && visible("غيّر الموعد")) } }

    /** Scrolled, the name and the short word of the button are in the bar, the way back is still there, and nothing under the page is left to be touched. */
    @Test fun innerScrolled() {
        val s = seen("parent", "notebook", "notebook"); RuntimeEnvironment.setQualifiers(phone); Studio.role = "parent"; val shell = Studio.screen("home").o("shell")!!; val nav = Nav("notebook")
        compose.mainClock.autoAdvance = false
        compose.setContent { val c = LocalView.current; SideEffect { view = c }; NashieTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalNav provides nav, LocalShell provides shell, LocalDay provides java.time.LocalDate.of(2026, 12, 27)) { DockFrame(nav, shell) { Inside(s.id, s.blocks, s.title) } } } }
        repeat(40) { tick() }; assertTrue(visible("دفتر هذا الأسبوع"))
        for (far in listOf(60f, 300f)) { compose.onAllNodes(hasScrollAction())[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, far * 2) }; repeat(24) { tick() }; shot("inner-scrolled", "${far.toInt()}") }
        compose.onNodeWithText("دفتر هذا الأسبوع").assertIsNotDisplayed(); assertTrue(visible("الدفتر") && visible("وقّعت")); finish()
    }
    /** The sky of an inner screen is never higher than 35% of the screen, on a little phone with large letters too. */
    @Test fun noInnerSkyIsHigherThanAThird() {
        RuntimeEnvironment.setQualifiers(phone); val lows = listOf("student", "student-girl", "parent", "teacher", "supervisor", "admin").flatMap { role -> Studio.role = role; val shell = Studio.screen("home").o("shell"); val tabs = shell?.a("tabs")?.map { it.s("id") } ?: emptyList()
            Studio.index().keySet().filter { it.substringBefore('|') !in setOf("home", "today", "overview") }.map { key -> val screen = Studio.screen(key).o("screen")!!; val id = key.substringBefore('|'); Triple("$role $key", lowOf(id, screen.s("title") ?: "", drawn(id, screen, emptySet()), shell, screen.s("native") != null), id in tabs) } }.filter { it.second.form != Form.NONE && it.second.form != Form.GARDEN }
        val high = mutableListOf<String>(); val sizes = listOf(Triple(393, 851, 1f), Triple(393, 851, 1.3f), Triple(360, 640, 1f), Triple(360, 640, 1.15f), Triple(360, 640, 1.3f), Triple(820, 1180, 1f))
        compose.setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { for ((w, h, letters) in sizes) CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(2f, letters)) {
            val ruler = rememberRuler(); val room = Room(w.dp, h.dp, 24.dp, letters)
            for ((name, low, root) in lows) for (gone in listOf(false, true)) { val plan = ruler.planLow(room, low, root, gone); println("$w x $h x $letters $name: ${plan.crest}, ${if (plan.stands > 0.dp) "stands ${plan.stands}" else if (plan.beadsHigh > 0.dp) "beads" else "words"}${if (plan.aside) ", its line on the page" else ""}"); if (plan.crest > h.dp * 0.35f + 1.dp) high += "$w x $h x $letters $name: ${plan.crest}" }
        } } }
        compose.waitForIdle(); assertTrue(high.joinToString("\n"), high.isEmpty())
    }

    private val unused = mutableIntStateOf(0)
}
