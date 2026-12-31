package org.alerteqaa.nashie

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

class ApiError(val status: Int, val code: String?, message: String) : Exception(message) {
    /** It was not refused, only not taken now: it is kept and sent again. */
    val passing: Boolean get() = status == 0 || status >= 500 || code == "later"
}

/* Reading the tree the server sends. */
fun JsonObject.s(key: String): String? = get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString
fun JsonObject.i(key: String): Int? = get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asDouble?.toInt()
fun JsonObject.d(key: String): Double? = get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asDouble
fun JsonObject.b(key: String): Boolean = get(key)?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asBoolean ?: false
fun JsonObject.o(key: String): JsonObject? = get(key)?.takeIf { it.isJsonObject }?.asJsonObject
fun JsonObject.a(key: String): List<JsonObject> = get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.filter { it.isJsonObject }?.map { it.asJsonObject } ?: emptyList()
fun JsonObject.strings(key: String): List<String> = get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.filter { it.isJsonPrimitive }?.map { it.asString } ?: emptyList()

object Api {
    private val json = "application/json".toMediaType()
    private val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    private lateinit var secure: SharedPreferences
    private lateinit var cacheDir: File
    private val outboxLock = Mutex()
    /** For what must still be saved after its screen has closed. */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _signedIn = MutableStateFlow(false)
    val signedIn = _signedIn.asStateFlow()
    private val _online = MutableStateFlow(true)
    val online = _online.asStateFlow()

    internal var baseOverride: String? = null
    /** The public build names no server: the address is put into its package afterwards, in this one file (scripts/android-trial.py). */
    private fun served(context: Context): String? = runCatching { context.assets.open("server.txt").bufferedReader().use { it.readText().trim() } }.getOrNull()?.takeIf { it.startsWith("https://") }
    /** What else this phone kept for the account is forgotten with it (Mine.forget). */
    @Volatile var onLeave: () -> Unit = {}
    private var address: String? = null
    val base: String get() = baseOverride ?: address ?: BuildConfig.BASE_URL
    val token: String? get() = secure.getString("token", null)
    private val accountId: String? get() = secure.getString("account", null)

    fun init(context: Context) {
        secure = EncryptedSharedPreferences.create("nashie.session", MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC), context, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        cacheDir = File(context.filesDir, "screens").apply { mkdirs() }
        address = served(context)
        _signedIn.value = token != null
    }

    /** For the capture tests, where the device's key store does not exist. */
    internal fun initWith(context: Context, prefs: SharedPreferences) {
        secure = prefs
        cacheDir = File(context.filesDir, "screens").apply { deleteRecursively(); mkdirs() }
        _signedIn.value = token != null
    }

    private fun request(path: String) = Request.Builder().url(if (path.startsWith("http")) path else base + path).header("X-Nashie-Client", "app").header("Accept", "application/json").apply { token?.let { header("Authorization", "Bearer $it") } }

    private suspend fun call(builder: Request.Builder): Pair<Int, String> = withContext(Dispatchers.IO) {
        try {
            http.newCall(builder.build()).execute().use { response -> _online.value = true; response.code to (response.body?.string() ?: "") }
        } catch (error: IOException) {
            _online.value = false
            throw ApiError(0, "offline", "لا يوجد اتصال؛ تأكّد من الشبكة ثم حاول.")
        }
    }

    private fun parse(status: Int, text: String): JsonObject {
        val body = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
        if (status in 200..299) return body ?: JsonObject()
        if (status == 401) expire()
        throw ApiError(status, body?.s("code"), body?.s("error") ?: "تعذّر إتمام الطلب الآن؛ حاول بعد قليل.")
    }

    private fun expire() {
        secure.edit().clear().apply()
        cacheDir.listFiles()?.forEach { it.delete() }
        runCatching { onLeave() }
        _signedIn.value = false
    }

    suspend fun login(identifier: String, password: String) {
        val payload = JsonObject().apply { addProperty("identifier", identifier); addProperty("password", password) }
        val (status, text) = call(request("/api/auth/login").post(payload.toString().toRequestBody(json)))
        if (status == 401) throw ApiError(401, null, runCatching { JsonParser.parseString(text).asJsonObject.s("error") }.getOrNull() ?: "الرقم أو كلمة المرور غير صحيحة.")
        val data = parse(status, text)
        // Whoever comes in finds nothing of who was here before: an answer on its way when they signed out may have been kept after the phone was cleared.
        cacheDir.listFiles()?.forEach { it.delete() }
        runCatching { onLeave() }
        secure.edit().clear().putString("token", data.s("token")).putString("account", data.o("me")?.s("id")).apply()
        _signedIn.value = true
    }

    suspend fun signOut() {
        runCatching { call(request("/api/auth/logout").post("{}".toRequestBody(json))) }
        expire()
    }

    private fun cacheFile(key: String) = File(cacheDir, key.hashCode().toUInt().toString(16) + ".json")
    fun cached(key: String): JsonObject? = runCatching { JsonParser.parseString(cacheFile(key).readText()).asJsonObject }.getOrNull()

    /** A screen as the server has it now; null when nothing changed since `rev`. */
    suspend fun screen(id: String, params: Map<String, String>, rev: Int?): JsonObject? {
        val query = (params + listOfNotNull(rev?.let { "rev" to it.toString() })).entries.joinToString("") { "&${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        val asked = token
        val (status, text) = call(request("/api/app/screen?id=${URLEncoder.encode(id, "UTF-8")}$query").get())
        if (asked != token) throw ApiError(0, "left", "")
        if (status == 204) return null
        val data = parse(status, text)
        val key = keyOf(id, params)
        // The account's own answer names fewer tabs and does not say who is a girl: it never takes the place of a shell that does.
        withContext(Dispatchers.IO) { runCatching { cacheFile(key).writeText(text); if (id != "account" || !cacheFile("shell").exists()) cacheFile("shell").writeText(text) } }
        return data
    }
    fun keyOf(id: String, params: Map<String, String>) = id + params.toSortedMap().entries.joinToString("") { "|${it.key}=${it.value}" }

    /** One change, as the site sends it. The same id on every retry, so that it is applied once. It is sent, or kept to be sent, even when its screen is left meanwhile. */
    suspend fun command(name: String, args: JsonArray): JsonElement? {
        val requestId = "and-" + UUID.randomUUID().toString()
        val payload = JsonObject().apply { addProperty("name", name); add("args", args); add("ids", JsonArray()); addProperty("requestId", requestId) }
        val asked = token
        return background.async {
            try {
                // What was done before it goes before it: an older mark that waited here, sent after this one, would undo it.
                if (waiting().isNotEmpty()) { flushOutbox(); val left = waiting(); if (left.isNotEmpty() && (!_online.value || left.any { it.s("name") == name && it.getAsJsonArray("args")?.firstOrNull() == args.firstOrNull() })) throw ApiError(0, "offline", "") }
                send(payload)
            } catch (error: ApiError) {
                // Whoever left meanwhile leaves nothing to be sent in the name of the next.
                if (error.passing && asked == token) { enqueue(payload); throw ApiError(0, "queued", if (error.status == 0) "سيُرسل حين يعود الاتصال." else error.message ?: "") }
                throw error
            }
        }.await()
    }

    private suspend fun send(payload: JsonObject): JsonElement? {
        var wait = 400L
        repeat(3) { attempt ->
            val (status, text) = call(request("/api/command").header("X-Nashie-Account", accountId ?: "").post(payload.toString().toRequestBody(json)))
            val conflict = status == 409 && runCatching { JsonParser.parseString(text).asJsonObject.s("code") }.getOrNull() == "conflict"
            if (status < 500 && status != 429 && !conflict) return parse(status, text).get("result")
            if (attempt < 2) { delay(wait); wait *= 3 } else throw ApiError(status, "later", "تعذّر الحفظ الآن؛ سنعيد المحاولة.")
        }
        return null
    }

    private fun readOutbox(): JsonArray = runCatching { JsonParser.parseString(secure.getString("outbox", "[]")).asJsonArray }.getOrDefault(JsonArray())
    /** What was done on this phone and has not reached the server yet. */
    fun waiting(): List<JsonObject> = readOutbox().filter { it.isJsonObject }.map { it.asJsonObject }
    private suspend fun enqueue(payload: JsonObject) = outboxLock.withLock { val list = readOutbox(); list.add(payload); secure.edit().putString("outbox", list.toString()).apply() }

    /** What was done offline goes out in the order it was done; a refused change is dropped, as on the site. */
    suspend fun flushOutbox() = outboxLock.withLock {
        var list = readOutbox()
        while (list.size() > 0) {
            try { send(list[0].asJsonObject) } catch (error: ApiError) { if (error.passing) return@withLock }
            list = JsonArray().apply { readOutbox().drop(1).forEach { add(it) } }
            secure.edit().putString("outbox", list.toString()).apply()
        }
    }

    suspend fun rest(method: String, path: String, body: JsonObject): JsonObject {
        val builder = request(path).method(method, body.toString().toRequestBody(json))
        val (status, text) = call(builder)
        return parse(status, text)
    }

    /** The application form for a family with no account yet; null when this server does not offer it to apps. */
    suspend fun joinForm(): JsonObject? { val (status, text) = call(request("/api/app/join").get()); return if (status == 200) runCatching { JsonParser.parseString(text).asJsonObject.o("action") }.getOrNull() else null }
    /** The network came back by itself: what waited is sent, and the open screen asks again. */
    fun back() { _online.value = true }

    /** A file the mushaf needs, kept on the phone after the first time; one longer than [most] is not brought. */
    suspend fun fetchFile(url: String, target: File, most: Long = Long.MAX_VALUE) = withContext(Dispatchers.IO) {
        if (target.exists() && target.length() > 0) return@withContext
        target.parentFile?.mkdirs()
        val temp = File(target.path + ".part")
        http.newCall(Request.Builder().url(if (url.startsWith("http")) url else base + url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            if ((response.body?.contentLength() ?: 0L) > most) throw IOException("too long")
            temp.outputStream().use { out -> response.body!!.byteStream().copyTo(out) }
        }
        temp.renameTo(target)
    }

    suspend fun getJson(url: String): JsonObject = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            JsonParser.parseString(response.body!!.string()).asJsonObject
        }
    }
}
