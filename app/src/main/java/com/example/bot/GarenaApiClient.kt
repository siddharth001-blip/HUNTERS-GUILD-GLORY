package com.example.bot

import android.util.Base64
import com.example.bot.ProtoAndCrypto.asBytes
import com.example.bot.ProtoAndCrypto.asLong
import com.example.bot.ProtoAndCrypto.asString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetAddress
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class VersionConfig(
    val releaseVersion: String,
    val remoteVersion: String,
    val loginUrl: String,
    val gopUrl: String,
    val appVersion: String,
    val vercfgSign: String,
)

sealed interface LoginOutcome {
    data class Success(val account: BotAccount) : LoginOutcome
    data class Banned(val reason: String) : LoginOutcome
    data class Failed(val reason: String) : LoginOutcome
}

sealed interface GuestCreateOutcome {
    data class Success(val account: BotAccount) : GuestCreateOutcome
    data class Failed(val stage: String, val reason: String) : GuestCreateOutcome
}

class GarenaApiClient {
    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()
    private val dynamicAllowedHosts = ConcurrentHashMap.newKeySet<String>()

    private val sessionCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isEmpty()) return
            val host = url.host.lowercase(Locale.US)
            val list = cookieStore.getOrPut(host) { mutableListOf() }
            synchronized(list) {
                for (c in cookies) {
                    list.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
                    if (c.expiresAt >= System.currentTimeMillis()) {
                        list.add(c)
                    }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val host = url.host.lowercase(Locale.US)
            val list = cookieStore[host] ?: return emptyList()
            val now = System.currentTimeMillis()
            return synchronized(list) {
                list.removeAll { it.expiresAt < now }
                list.filter { it.matches(url) }
            }
        }
    }

    private val strictClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(sessionCookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val gameHostFallbackClient: OkHttpClient by lazy {
        val trustAll = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            },
        )
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, trustAll, SecureRandom())
        OkHttpClient.Builder()
            .cookieJar(sessionCookieJar)
            .sslSocketFactory(ctx.socketFactory, trustAll[0] as X509TrustManager)
            .hostnameVerifier { hostname, _ ->
                val h = hostname.lowercase(Locale.US)
                h in dynamicAllowedHosts ||
                    h.endsWith("ggwhitehawk.com") ||
                    h.endsWith("garena.com") ||
                    h.endsWith("ppmainecoonghj.com") ||
                    h.endsWith("freefiremobile.com") ||
                    h.endsWith("freefireind.in") ||
                    h.endsWith("ggpolarbear.com")
            }
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val versionCache = ConcurrentHashMap<String, Pair<VersionConfig, Long>>()
    private val vercfgSignCache = ConcurrentHashMap<String, String>()
    private val dnsCache = ConcurrentHashMap<String, Pair<String, Long>>()

    private fun registerHostFromUrl(url: String) {
        val host = url.removePrefix("https://").removePrefix("http://")
            .substringBefore("/").substringBefore(":").trim().lowercase(Locale.US)
        if (host.isNotBlank()) dynamicAllowedHosts.add(host)
    }

    private fun executeRequest(request: Request): Pair<Int, ByteArray> {
        return try {
            strictClient.newCall(request).execute().use { resp ->
                resp.code to (resp.body?.bytes() ?: ByteArray(0))
            }
        } catch (_: SSLException) {
            gameHostFallbackClient.newCall(request).execute().use { resp ->
                resp.code to (resp.body?.bytes() ?: ByteArray(0))
            }
        }
    }

    suspend fun resolveHost(hostname: String): String = withContext(Dispatchers.IO) {
        if (hostname.isBlank()) return@withContext "202.81.106.94"
        val parts = hostname.split(".")
        if (parts.size == 4 && parts.all { it.toIntOrNull() != null }) return@withContext hostname

        val now = System.currentTimeMillis()
        dnsCache[hostname]?.let { (ip, exp) ->
            if (now < exp) return@withContext ip
        }

        try {
            val req = Request.Builder()
                .url("https://cloudflare-dns.com/dns-query?name=$hostname&type=A")
                .header("accept", "application/dns-json")
                .get()
                .build()
            val (code, bytes) = executeRequest(req)
            if (code == 200) {
                val json = JSONObject(bytes.toString(Charsets.UTF_8))
                val answers = json.optJSONArray("Answer")
                if (answers != null) {
                    val ips = ArrayList<String>()
                    for (i in 0 until answers.length()) {
                        val obj = answers.optJSONObject(i) ?: continue
                        if (obj.optInt("type") == 1) {
                            val d = obj.optString("data")
                            if (d.isNotBlank()) ips.add(d)
                        }
                    }
                    if (ips.isNotEmpty()) {
                        val chosen = ips.random()
                        dnsCache[hostname] = chosen to (now + 300_000L)
                        return@withContext chosen
                    }
                }
            }
        } catch (_: Exception) {
        }

        return@withContext try {
            val addr = InetAddress.getByName(hostname).hostAddress
            if (!addr.isNullOrBlank()) {
                dnsCache[hostname] = addr to (now + 300_000L)
                addr
            } else {
                "202.81.106.94"
            }
        } catch (_: Exception) {
            "202.81.106.94"
        }
    }

    suspend fun fetchVersionConfig(
        region: String,
        gamePackage: GamePackage,
        forceRefresh: Boolean = false,
    ): VersionConfig = withContext(Dispatchers.IO) {
        val reg = region.uppercase(Locale.US)
        val cacheKey = "${reg}_${gamePackage.packageId}"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            versionCache[cacheKey]?.let { (cfg, ts) ->
                if (now - ts < 3_600_000L) return@withContext cfg
            }
        }

        val appVer = FreeFireConstants.DEFAULT_GAME_VERSION
        var result = VersionConfig(
            releaseVersion = FreeFireConstants.RELEASE_VER,
            remoteVersion = appVer,
            loginUrl = FreeFireConstants.DEFAULT_LOGIN_URL,
            gopUrl = "https://100067.connect.garena.com",
            appVersion = appVer,
            vercfgSign = FreeFireConstants.DEFAULT_VERCFG_SIGN,
        )

        val regTries = when (reg) {
            "IND" -> listOf("IND", "IN", "ID")
            "BD" -> listOf("BD", "ID")
            else -> listOf(reg, "ID")
        }

        for (rTry in regTries) {
            val lang = FreeFireConstants.REGION_LANG[rTry] ?: "en"
            val url = "${FreeFireConstants.URL_VERSION_CHECK}?version=$appVer" +
                "&lang=$lang&device=android&channel=android&appstore=googleplay" +
                "&region=$rTry&whitelist_version=1.3.0&whitelist_sp_version=1.0.0"
            try {
                val req = Request.Builder().url(url).get().build()
                val (code, bytes) = executeRequest(req)
                if (code == 200 && bytes.isNotEmpty()) {
                    val json = JSONObject(bytes.toString(Charsets.UTF_8))
                    val serverUrl = json.optString("server_url").trim().trimEnd('/')
                    if (serverUrl.isNotBlank()) {
                        val gopRaw = json.optString("gop_url")
                        val gop1 = gopRaw.split(";").map { it.trim().trimEnd('/') }.firstOrNull { it.isNotEmpty() }
                            ?: "https://100067.connect.garena.com"
                        val sign = json.optString("vercfg_sign").ifBlank { FreeFireConstants.DEFAULT_VERCFG_SIGN }
                        vercfgSignCache[reg] = sign
                        registerHostFromUrl(serverUrl)
                        registerHostFromUrl(gop1)
                        // Pin OB55 / 1.132.21 to match embedded OB55 GGRE blobs & MajorLogin profile
                        result = VersionConfig(
                            releaseVersion = FreeFireConstants.RELEASE_VER,
                            remoteVersion = FreeFireConstants.DEFAULT_GAME_VERSION,
                            loginUrl = serverUrl,
                            gopUrl = gop1,
                            appVersion = appVer,
                            vercfgSign = sign,
                        )
                        break
                    }
                }
            } catch (_: Exception) {
            }
        }

        versionCache[cacheKey] = result to now
        result
    }

    fun clearSessionCookies() {
        cookieStore.clear()
    }

    fun generatePassword(shortRxStyle: Boolean = false): String {
        if (shortRxStyle) {
            val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
            return "RX11_" + buildString(8) { repeat(8) { append(chars.random()) } }
        }
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return buildString(64) {
            repeat(64) { append(chars.random()) }
        }
    }

    private fun buildMsdkUa(region: String, appVer: String, variant: Int = 0): String {
        val reg = region.uppercase(Locale.US)
        val lang = FreeFireConstants.REGION_LANG[reg] ?: "en"
        val models = listOf(
            "HONOR LGN-LX2 ;Android 14",
            "SM-A155F ;Android 14",
            "SM-S918B ;Android 14",
            "OnePlus 11 ;Android 13",
            "Xiaomi 13 Pro ;Android 14",
        )
        val model = models[variant % models.size]
        return "GarenaMSDK/4.0.44($model;$lang;$reg;app $appVer 2019121269;)"
    }

    suspend fun registerGuest(
        password: String,
        region: String = "BD",
        appVersion: String = "1.132.21",
        gopUrl: String = "https://100067.connect.garena.com",
        routeOffset: Int = 0,
        onRoute: (String) -> Unit = {},
    ): Pair<String?, String> = withContext(Dispatchers.IO) {
        val jsonBody = """{"app_id":100067,"client_type":2,"password":"$password","source":2}"""
        val sig = ProtoAndCrypto.hmacSha256Hex(FreeFireConstants.HEX_KEY, jsonBody)
        val media = "application/json; charset=utf-8".toMediaType()
        val bases = buildList {
            add("https://100067.connect.garena.com" to "Route A (Connect)")
            val cleanGop = gopUrl.trimEnd('/')
            if (cleanGop.startsWith("http") && cleanGop != "https://100067.connect.garena.com") {
                add(cleanGop to "Route B (GOP Mirror)")
            }
            add("https://ffmconnect.ppmainecoonghj.com" to "Route C (FFM Mirror)")
            add("https://100067.connect.garena.com" to "Route D (Alt Cookie/UA)")
        }
        var lastError = "No response from Garena register"
        val cookies = FreeFireConstants.DATADOME_COOKIES

        for (step in 0 until 4) {
            val idx = (step + routeOffset) % bases.size
            val (base, routeLabel) = bases[idx]
            val host = base.removePrefix("https://").removePrefix("http://").substringBefore("/")
            val cookie = cookies[(step + routeOffset) % cookies.size]
            val effectiveRegion = if (idx == 3 && region != "ID") "ID" else region
            onRoute(routeLabel)
            if (step > 0) clearSessionCookies()
            try {
                val req = Request.Builder()
                    .url("$base/api/v2/oauth/guest:register")
                    .header("Host", host)
                    .header("Connection", "Keep-Alive")
                    .header("Accept", "application/json")
                    .header("User-Agent", buildMsdkUa(effectiveRegion, appVersion, step + routeOffset))
                    .header("Cookie", cookie)
                    .header("Authorization", "Signature $sig")
                    .post(jsonBody.toRequestBody(media))
                    .build()
                val (code, bytes) = executeRequest(req)
                val raw = bytes.toString(Charsets.UTF_8).trim()
                if (code == 200 && raw.isNotEmpty()) {
                    val obj = JSONObject(raw)
                    val data = obj.optJSONObject("data")
                    val uid = data?.optString("uid")?.ifBlank { null }
                        ?: obj.optString("uid").ifBlank { null }
                    if (uid != null && uid != "0") return@withContext uid to ""
                    val errDesc = obj.optString("error").ifBlank { obj.optString("message").ifBlank { raw.take(90) } }
                    lastError = "code=${obj.optInt("code", -1)}: $errDesc"
                } else {
                    lastError = "HTTP $code: ${raw.take(90).ifBlank { "empty body" }}"
                    if (code == 429 || code == 503) {
                        delay(1500L * (step + 1))
                        continue
                    }
                }
            } catch (e: Exception) {
                lastError = "${e.javaClass.simpleName}: ${e.message ?: "network error"}"
            }
            if (step < 3) delay(350)
        }
        null to lastError
    }

    sealed interface TokenGrantOutcome {
        data class Ok(val openId: String, val accessToken: String, val platform: String) : TokenGrantOutcome
        data object Banned : TokenGrantOutcome
        data class Failed(val error: String) : TokenGrantOutcome
    }

    private suspend fun tryGrantTokenV2(
        uid: String,
        password: String,
        region: String,
        appVersion: String,
        apiBaseUrl: String,
    ): TokenGrantOutcome {
        val banCodes = setOf(1013, 1014, 1015, 10013, 10014, 10015)
        val banWords = listOf("ban", "suspend", "frozen", "freeze", "terminated", "blocked", "disabled", "restricted")
        val jsonMedia = "application/json; charset=utf-8".toMediaType()
        val uidJson = uid.toLongOrNull()?.toString() ?: "\"$uid\""
        val base = apiBaseUrl.trimEnd('/').ifBlank { "https://100067.connect.garena.com" }
        val host = base.removePrefix("https://").removePrefix("http://").substringBefore("/")
        val deviceId = "02-${UUID.randomUUID()}"
        val payloads = listOf(
            """{"client_id":100067,"client_secret":"${FreeFireConstants.HEX_KEY}","client_type":2,"device_id":"$deviceId","password":"$password","response_type":"token","uid":$uidJson}""",
            """{"client_id":100067,"client_secret":"${FreeFireConstants.HEX_KEY}","client_type":2,"device_id":"","password":"$password","response_type":"token","uid":$uidJson}""",
        )

        var lastError = "V2 token grant failed"
        for (attempt in 0 until 2) {
            val payload = payloads[attempt % payloads.size]
            val sig = ProtoAndCrypto.hmacSha256Hex(FreeFireConstants.HEX_KEY, payload)
            val cookie = FreeFireConstants.DATADOME_COOKIES[attempt % FreeFireConstants.DATADOME_COOKIES.size]
            try {
                val req = Request.Builder()
                    .url("$base/api/v2/oauth/guest/token:grant")
                    .header("Host", host)
                    .header("Connection", "Keep-Alive")
                    .header("Accept", "application/json")
                    .header("User-Agent", buildMsdkUa(region, appVersion))
                    .header("Cookie", cookie)
                    .header("Authorization", "Signature $sig")
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                val (code, bytes) = executeRequest(req)
                val raw = bytes.toString(Charsets.UTF_8).trim()
                if (code == 403 && !raw.contains("datadome", ignoreCase = true) && !raw.contains("captcha", ignoreCase = true)) {
                    return TokenGrantOutcome.Banned
                }
                if (code == 200 && raw.isNotEmpty()) {
                    val j = JSONObject(raw)
                    val data = j.optJSONObject("data")
                    val oid = data?.optString("open_id")?.ifBlank { null } ?: j.optString("open_id")
                    val at = data?.optString("access_token")?.ifBlank { null } ?: j.optString("access_token")
                    val pf = data?.optString("platform")?.ifBlank { "4" } ?: j.optString("platform").ifBlank { "4" }
                    if (oid.isNotBlank() && at.isNotBlank()) {
                        return TokenGrantOutcome.Ok(oid, at, pf)
                    }
                    val ec = j.optInt("error_code", j.optInt("code", 0))
                    val em = (j.optString("error_message") + " " + j.optString("error")).lowercase(Locale.US)
                    if (ec in banCodes || banWords.any { em.contains(it) }) {
                        return TokenGrantOutcome.Banned
                    }
                    lastError = "V2 code=$ec: ${raw.take(90)}"
                } else {
                    lastError = "V2 HTTP $code: ${raw.take(90).ifBlank { "empty" }}"
                }
            } catch (e: Exception) {
                lastError = "V2 ${e.javaClass.simpleName}: ${e.message ?: "error"}"
            }
            delay(250)
        }
        return TokenGrantOutcome.Failed(lastError)
    }

    private suspend fun tryGrantTokenForm(uid: String, password: String): TokenGrantOutcome {
        val banCodes = setOf(1013, 1014, 1015, 10013, 10014, 10015)
        val banWords = listOf("ban", "suspend", "frozen", "freeze", "terminated", "blocked", "disabled", "restricted")
        var lastError = "Form token grant failed"

        repeat(2) { attempt ->
            try {
                val formBody = FormBody.Builder()
                    .add("uid", uid)
                    .add("password", password)
                    .add("response_type", "token")
                    .add("client_type", "2")
                    .add("client_secret", FreeFireConstants.HEX_KEY)
                    .add("client_id", "100067")
                    .build()
                val req = Request.Builder()
                    .url(FreeFireConstants.URL_TOKEN_GRANT_FORM)
                    .header("Host", "100067.connect.garena.com")
                    .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 12; SM-G998B Build/SP1A.210812.016)")
                    .header("Cookie", FreeFireConstants.DATADOME_COOKIES[attempt % FreeFireConstants.DATADOME_COOKIES.size])
                    .header("Connection", "Keep-Alive")
                    .post(formBody)
                    .build()
                val (code, bytes) = executeRequest(req)
                val raw = bytes.toString(Charsets.UTF_8).trim()
                if (code == 403 && !raw.contains("datadome", ignoreCase = true) && !raw.contains("captcha", ignoreCase = true)) {
                    return TokenGrantOutcome.Banned
                }
                if (code == 200 && raw.isNotEmpty()) {
                    val j = JSONObject(raw)
                    val data = j.optJSONObject("data")
                    val oid = j.optString("open_id").ifBlank { data?.optString("open_id") ?: "" }
                    val at = j.optString("access_token").ifBlank { data?.optString("access_token") ?: "" }
                    val pf = j.optString("platform").ifBlank { data?.optString("platform") ?: "4" }
                    if (oid.isNotBlank() && at.isNotBlank()) {
                        return TokenGrantOutcome.Ok(oid, at, pf)
                    }
                    val ec = j.optInt("error_code", j.optInt("code", 0))
                    val em = (j.optString("error_message") + " " + j.optString("error")).lowercase(Locale.US)
                    if (ec in banCodes || banWords.any { em.contains(it) }) {
                        return TokenGrantOutcome.Banned
                    }
                    lastError = "Form code=$ec: ${raw.take(90)}"
                } else {
                    lastError = "Form HTTP $code: ${raw.take(90).ifBlank { "empty" }}"
                }
                if (code == 429) delay(1200L * (attempt + 1))
            } catch (e: Exception) {
                lastError = "Form ${e.javaClass.simpleName}: ${e.message ?: "error"}"
            }
            delay(250)
        }
        return TokenGrantOutcome.Failed(lastError)
    }

    suspend fun grantToken(
        uid: String,
        password: String,
        preferV2: Boolean = false,
        region: String = "BD",
        appVersion: String = "1.132.21",
        apiBaseUrl: String = "https://100067.connect.garena.com",
    ): TokenGrantOutcome = withContext(Dispatchers.IO) {
        if (preferV2) {
            val v2 = tryGrantTokenV2(uid, password, region, appVersion, apiBaseUrl)
            if (v2 is TokenGrantOutcome.Ok || v2 is TokenGrantOutcome.Banned) return@withContext v2
            val form = tryGrantTokenForm(uid, password)
            if (form is TokenGrantOutcome.Ok || form is TokenGrantOutcome.Banned) return@withContext form
            val v2Msg = (v2 as? TokenGrantOutcome.Failed)?.error.orEmpty()
            val fMsg = (form as? TokenGrantOutcome.Failed)?.error.orEmpty()
            TokenGrantOutcome.Failed("$v2Msg | $fMsg")
        } else {
            val form = tryGrantTokenForm(uid, password)
            if (form is TokenGrantOutcome.Ok || form is TokenGrantOutcome.Banned) return@withContext form
            val v2 = tryGrantTokenV2(uid, password, region, appVersion, apiBaseUrl)
            if (v2 is TokenGrantOutcome.Ok || v2 is TokenGrantOutcome.Banned) return@withContext v2
            val fMsg = (form as? TokenGrantOutcome.Failed)?.error.orEmpty()
            val v2Msg = (v2 as? TokenGrantOutcome.Failed)?.error.orEmpty()
            TokenGrantOutcome.Failed("$fMsg | $v2Msg")
        }
    }

    suspend fun majorRegister(
        releaseVersion: String,
        accessToken: String,
        openId: String,
        nickname: String,
        gameVersion: String,
        loginUrl: String,
        lang: String,
        region: String = "BD",
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val url = "${loginUrl.trimEnd('/')}/MajorRegister"
        val host = loginUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
            .ifBlank { "loginbp.ppmainecoonghj.com" }
        val field14 = ByteArray(openId.length) { i ->
            (openId[i].code xor (FreeFireConstants.KEYSTREAM[i % 32].toInt() and 0xFF)).toByte()
        }

        // Profile A matches main.py (OB55 MINI_FIELD_22 + Bearer accessToken + field 16=1)
        val fieldsA = linkedMapOf<Int, Any?>(
            1 to nickname,
            2 to accessToken,
            3 to openId,
            5 to 102000007,
            6 to 4,
            7 to 1,
            13 to 1,
            14 to field14,
            15 to lang,
            16 to 1,
            22 to FreeFireConstants.MINI_FIELD_22_BYTES,
        )
        // Profile B matches br_engine.py (FIELD_22_BYTES + Bearer + field 16=2 + 20/21)
        val protoGameVer = FreeFireConstants.DEFAULT_GAME_VERSION
        val fieldsB = linkedMapOf<Int, Any?>(
            1 to nickname,
            2 to accessToken,
            3 to openId,
            5 to 102000007,
            6 to 4,
            7 to 1,
            13 to 1,
            14 to field14,
            15 to lang,
            16 to 2,
            20 to protoGameVer,
            21 to 1,
            22 to FreeFireConstants.FIELD_22_BYTES,
        )

        val profiles = listOf(
            Triple(fieldsA, "Bearer $accessToken", "application/octet-stream".toMediaType()),
            Triple(fieldsB, "Bearer ", "application/x-www-form-urlencoded".toMediaType()),
        )
        val unityUa = "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)"
        val effectiveRel = FreeFireConstants.RELEASE_VER

        var lastError = "MajorRegister rejected"
        for ((fields, authHeader, media) in profiles) {
            try {
                val encPayload = ProtoAndCrypto.aesCbcEncrypt(ProtoAndCrypto.createProto(fields))
                val req = Request.Builder()
                    .url(url)
                    .header("Host", host)
                    .header("Connection", "Keep-Alive")
                    .header("Accept", "*/*")
                    .header("Authorization", authHeader)
                    .header("ReleaseVersion", effectiveRel)
                    .header("User-Agent", unityUa)
                    .header("X-GA", "v1 1")
                    .header("X-GA-SV", (System.currentTimeMillis() / 1000L).toString())
                    .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                    .post(encPayload.toRequestBody(media))
                    .build()
                val (code, bytes) = executeRequest(req)
                if (code == 200) {
                    val map = ProtoAndCrypto.decodeProtoMulti(bytes)
                    val statusFlag = map[1]?.firstOrNull().asLong()
                    val hasAccountId = map.containsKey(3)
                    if (statusFlag == 1L || hasAccountId) {
                        return@withContext true to ""
                    }
                    // Field 9 means Garena rejected the requested nickname and suggested another
                    val suggested = map[9]?.firstOrNull().asString()
                    if (!suggested.isNullOrBlank()) {
                        return@withContext false to "NAME_TAKEN ($suggested)"
                    }
                    if (bytes.isEmpty()) {
                        return@withContext true to ""
                    }
                    lastError = "MajorRegister unconfirmed (${bytes.size}B)"
                    continue
                }
                val errText = bytes.toString(Charsets.UTF_8).trim().take(100)
                if (errText.contains("ACCOUNT_EXIST", ignoreCase = true)) {
                    return@withContext true to ""
                }
                lastError = "HTTP $code: ${errText.ifBlank { "rejected" }}"
                if (errText.contains("DIRTY_NAME", ignoreCase = true) || errText.contains("NAME", ignoreCase = true)) {
                    return@withContext false to lastError
                }
            } catch (e: Exception) {
                lastError = "${e.javaClass.simpleName}: ${e.message ?: "error"}"
            }
            delay(150)
        }
        false to lastError
    }

    fun buildLoginAndDataPayloads(
        accessToken: String,
        openId: String,
        platform: String,
        gameVersion: String,
        langCode: String,
        region: String,
        gamePackage: GamePackage,
        device: DeviceProfile,
    ): Pair<ByteArray, ByteArray> {
        val regUpper = region.uppercase(Locale.US)
        val isIndia = regUpper in setOf("IND", "IN") || gamePackage == GamePackage.FREE_FIRE_INDIA
        val pkgName = gamePackage.packageId
        val verCode = gamePackage.defaultVersionCode
        val nowUtc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val platInt = platform.toIntOrNull() ?: 4
        val area = (FreeFireConstants.REGIONAL_AREAS[regUpper]
            ?: FreeFireConstants.REGIONAL_AREAS.getValue("BD")).random()

        val baseFields = linkedMapOf<Int, Any?>(
            3 to nowUtc,
            4 to "free fire",
            5 to (if (platform == "1" || platform == "4") 1 else platInt),
            7 to FreeFireConstants.DEFAULT_GAME_VERSION,
            8 to device.systemSoftware,
            9 to "Handheld",
            10 to "airtel",
            11 to "CarrierDataNetwork",
            12 to maxOf(device.screenWidth, device.screenHeight),
            13 to minOf(device.screenWidth, device.screenHeight),
            14 to device.screenDpi,
            15 to device.processorDetails,
            16 to device.memory,
            17 to device.gpuRenderer,
            18 to device.gpuVersion,
            19 to device.uniqueDeviceId,
            20 to device.clientIp,
            21 to "en",
            22 to openId,
            23 to platform,
            24 to "Handheld",
            25 to "${device.brand} ${device.model}".trim(),
            26 to regUpper,
            29 to accessToken,
            30 to 1,
            41 to "airtel",
            42 to if (isIndia) "4G" else "WIFI",
            57 to "7428b253defc164018c604a1ebbfebdf",
            60 to if (isIndia) 108009 else 105308,
            61 to if (isIndia) 3859 else 77339,
            62 to if (isIndia) 5023 else 2425,
            64 to if (isIndia) 3987 else 77467,
            65 to if (isIndia) 108009 else 105308,
            66 to if (isIndia) 3987 else 77467,
            67 to if (isIndia) 108009 else 105308,
            73 to if (isIndia) 3 else 2,
            74 to if (isIndia) {
                "/data/app/~~OlJmIW-Yzl-44x2WnJP4Nw==/com.garena.game.ffi-_eDk_pQQMiFk1YUeqwJBvQ==/lib/arm64"
            } else {
                "/data/app/~~vedwAbbHwtiShSYZg7WYSg==/com.dts.freefireth-wUl0d9zHDdl9ByuesHW2xQ==/lib/arm64"
            },
            76 to if (isIndia) 3 else 1,
            77 to if (isIndia) {
                "dd9d4c174e0472d34b7fd34bd5924bc9|/data/app/~~OlJmIW-Yzl-44x2WnJP4Nw==/com.garena.game.ffi-_eDk_pQQMiFk1YUeqwJBvQ==/base.apk"
            } else {
                "b8e0cd5e295eee42f5860d3c86e483dd|/data/app/~~vedwAbbHwtiShSYZg7WYSg==/com.dts.freefireth-wUl0d9zHDdl9ByuesHW2xQ==/base.apk"
            },
            78 to 3,
            79 to 2,
            81 to "64",
            83 to if (isIndia) "2019121269" else "2019121229",
            85 to 3,
            86 to "OpenGLES2",
            87 to if (isIndia) 8191 else 4095,
            88 to platInt,
            90 to area.first,
            91 to area.second,
            92 to (5000..15000).random(),
            93 to "android",
            94 to if (isIndia) {
                "KqsHT54jON6bxITmlrRyOrXWBqKqZ4BoqPzT/mhtriAfRt2dt7gC8pnAJfj11alcEUA5sD8BshSYQhxXT9RFmU6YzcI1FKK4MwxJcF4+kvelPD1H"
            } else {
                "KqsHTykz1XBsfccARJSxYfdKw6dK6AInm/WiC1b9HlKGY07MKTY1Ox4IlqPSh0HL7zhh8rOXQaA5iQO8RQnaFYqWqVMogItwQCHAtpYtwIyhWJzQ"
            },
            95 to 111207,
            96 to if (isIndia) {
                """{"cur_rate":null,"support_etc2":false}"""
            } else {
                """{"cur_rate":[60,90,120],"support_etc2":false}"""
            },
            97 to 1,
            99 to platform,
            100 to platform,
            104 to if (isIndia) 11921 else 44246,
            105 to 1,
            106 to if (isIndia) {
                "https://dl-tata.freefireind.in/live/ABHotUpdates/|https://core-tata.freefireind.in/live/ABHotUpdates/|dff941d41e6e3a9e76f05ed71fdc8d87"
            } else {
                "https://dl-bs.ggpolarbear.com/live/ABHotUpdates/|https://core-bs.ggpolarbear.com/live/ABHotUpdates/|ac2c27398b1d5d95a4b6b6e04fa94066"
            },
            107 to if (isIndia) {
                FreeFireConstants.OB55_VERCFG_SIGN_IND
            } else {
                FreeFireConstants.OB55_VERCFG_SIGN_GLOBAL
            },
        )
        if (isIndia) {
            baseFields[70] = 4
        } else {
            baseFields[102] = ProtoAndCrypto.hexToBytes("4a00124f025c0f0231")
            baseFields[103] = 1
        }

        val loginDataFields = LinkedHashMap(baseFields)
        loginDataFields[99] = "0"
        loginDataFields[103] = 1

        val encMajor = ProtoAndCrypto.aesCbcEncrypt(ProtoAndCrypto.createProto(baseFields))
        val encLoginData = ProtoAndCrypto.aesCbcEncrypt(ProtoAndCrypto.createProto(loginDataFields))
        return encMajor to encLoginData
    }

    data class MajorLoginDecoded(
        val accountId: String,
        val region: String,
        val jwtToken: String,
        val serverUrl: String,
        val serverTime: Long,
        val aesAk: ByteArray,
        val ivI: ByteArray,
    )

    suspend fun majorLogin(
        payload: ByteArray,
        loginUrl: String,
        releaseVersion: String,
    ): Pair<MajorLoginDecoded?, Boolean> = withContext(Dispatchers.IO) {
        val url = "${loginUrl.trimEnd('/')}/MajorLogin"
        val host = loginUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
            .ifBlank { "loginbp.ppmainecoonghj.com" }
        val media = "application/x-www-form-urlencoded".toMediaType()
        val offsets = listOf(0, 64, 48, 32, 80, 16, 128, 8, 96, 60, 56, 40, 24, 20, 12, 4)

        repeat(3) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Host", host)
                    .header("Accept", "*/*")
                    .header("Authorization", "Bearer ")
                    .header("ReleaseVersion", releaseVersion)
                    .header("User-Agent", "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)")
                    .header("X-GA", "v1 1")
                    .header("X-GA-SV", (System.currentTimeMillis() / 1000L).toString())
                    .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                    .post(payload.toRequestBody(media))
                    .build()
                val (code, bytes) = executeRequest(req)
                val rawStr = bytes.toString(Charsets.ISO_8859_1).lowercase(Locale.US)
                if (rawStr.contains("protection bypass") || rawStr.contains("account banned") || rawStr.contains("suspended")) {
                    return@withContext null to true
                }
                if (code != 200 || bytes.size < 40) return@repeat

                var bestMap: Map<Int, List<ProtoVal>>? = null
                var bestScore = -1
                for (off in offsets) {
                    if (off >= bytes.size) continue
                    val slice = bytes.copyOfRange(off, bytes.size)
                    val cand = ProtoAndCrypto.decodeProtoMulti(slice)
                    if (cand.isEmpty()) continue
                    val hasJwt = cand.containsKey(8)
                    val hasUrl = cand.containsKey(10)
                    val score = cand.size + (if (hasJwt) 100 else 0) + (if (hasUrl) 50 else 0)
                    if (score > bestScore) {
                        bestScore = score
                        bestMap = cand
                    }
                    if (hasJwt && hasUrl) break
                }

                if (bestMap != null && bestMap.containsKey(8)) {
                    val statusVal = bestMap[2]?.firstOrNull().asLong()
                    if (statusVal in setOf(2L, 3L, 8L, 9L, 10L, 14L, 15L)) {
                        return@withContext null to true
                    }
                    val jwt = bestMap[8]?.firstOrNull().asString() ?: ""
                    if (jwt.isBlank()) return@repeat
                    val srvUrl = bestMap[10]?.firstOrNull().asString() ?: ""
                    val accId = bestMap[1]?.firstOrNull().asLong()?.toString() ?: ""
                    val reg = bestMap[2]?.firstOrNull().asString() ?: ""
                    val srvTime = bestMap[21]?.firstOrNull().asLong() ?: (System.currentTimeMillis() / 1000L)
                    val ak = bestMap[22]?.firstOrNull().asBytes()?.takeIf { it.size == 16 } ?: FreeFireConstants.AES_KEY
                    val iv = bestMap[23]?.firstOrNull().asBytes()?.takeIf { it.size == 16 } ?: FreeFireConstants.AES_IV
                    return@withContext MajorLoginDecoded(
                        accountId = accId,
                        region = reg,
                        jwtToken = jwt,
                        serverUrl = srvUrl,
                        serverTime = srvTime,
                        aesAk = ak,
                        ivI = iv,
                    ) to false
                }
            } catch (_: Exception) {
            }
            delay(100)
        }
        null to false
    }

    fun createDeviceProfile(region: String): DeviceProfile {
        val spec = FreeFireConstants.DEVICES.random()
        val ipPool = FreeFireConstants.REGIONAL_IPS[region.uppercase(Locale.US)]
            ?: FreeFireConstants.REGIONAL_IPS.getValue("BD")
        return DeviceProfile(
            uniqueDeviceId = "Google|${UUID.randomUUID()}",
            clientIp = ipPool.random(),
            brand = spec.brand,
            model = spec.model,
            gpuRenderer = spec.gpuRenderer,
            gpuVersion = spec.gpuVersion,
            systemSoftware = spec.systemSoftware,
            screenWidth = spec.screenW,
            screenHeight = spec.screenH,
            screenDpi = spec.dpi,
            memory = spec.memory,
            processorDetails = spec.processor,
        )
    }

    suspend fun chooseRegion(
        region: String,
        jwtToken: String,
        loginUrl: String,
        releaseVersion: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val url = "${loginUrl.trimEnd('/')}/ChooseRegion"
        val host = loginUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
            .ifBlank { "loginbp.ppmainecoonghj.com" }
        val regUpper = region.uppercase(Locale.US)
        val aliases = if (regUpper == "IND") listOf("IND", "IN") else listOf(regUpper)
        val media = "application/x-www-form-urlencoded".toMediaType()
        for (alias in aliases) {
            val enc = ProtoAndCrypto.aesCbcEncrypt(ProtoAndCrypto.createProto(mapOf(1 to alias)))
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Host", host)
                    .header("Connection", "Keep-Alive")
                    .header("Authorization", "Bearer $jwtToken")
                    .header("ReleaseVersion", releaseVersion)
                    .header("User-Agent", "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)")
                    .header("X-GA", "v1 1")
                    .header("X-GA-SV", (System.currentTimeMillis() / 1000L).toString())
                    .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                    .post(enc.toRequestBody(media))
                    .build()
                val (code, _) = executeRequest(req)
                if (code == 200) return@withContext true
            } catch (_: Exception) {
            }
        }
        false
    }

    suspend fun chooseNewbieChoice(
        jwtToken: String,
        loginUrl: String,
        releaseVersion: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val url = "${loginUrl.trimEnd('/')}/ChooseNewbieChoice"
        val enc = ProtoAndCrypto.aesCbcEncrypt(ProtoAndCrypto.createProto(mapOf(1 to 1, 2 to 1, 3 to 1)))
        val media = "application/x-www-form-urlencoded".toMediaType()
        try {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $jwtToken")
                .header("ReleaseVersion", releaseVersion)
                .header("User-Agent", "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)")
                .header("X-GA", "v1 1")
                .header("X-GA-SV", (System.currentTimeMillis() / 1000L).toString())
                .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                .post(enc.toRequestBody(media))
                .build()
            val (code, _) = executeRequest(req)
            code == 200
        } catch (_: Exception) {
            false
        }
    }

    data class LoginDataDecoded(
        val accountId: String?,
        val region: String?,
        val nickname: String?,
        val level: Int?,
        val exp: Long?,
        val likes: Int?,
        val functionalAddrs: String?,
        val informationalAddrs: String?,
    )

    suspend fun getLoginData(
        payload: ByteArray,
        jwtToken: String,
        serverUrl: String,
        releaseVersion: String,
    ): LoginDataDecoded? = withContext(Dispatchers.IO) {
        val url = "${serverUrl.trimEnd('/')}/GetLoginData"
        val host = serverUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
            .ifBlank { "clientbp.ppmainecoonghj.com" }
        val media = "application/x-www-form-urlencoded".toMediaType()
        try {
            val req = Request.Builder()
                .url(url)
                .header("Host", host)
                .header("Accept", "*/*")
                .header("Authorization", "Bearer $jwtToken")
                .header("ReleaseVersion", releaseVersion)
                .header("User-Agent", "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)")
                .header("X-GA", "v1 1")
                .header("X-GA-SV", (System.currentTimeMillis() / 1000L).toString())
                .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                .header("X-EP-Counter", "1")
                .post(payload.toRequestBody(media))
                .build()
            val (code, bytes) = executeRequest(req)
            if (code != 200 || bytes.size < 40) return@withContext null

            for (off in listOf(0, 64, 48, 32, 80, 16, 128, 8, 96, 4)) {
                if (off >= bytes.size) continue
                val map = ProtoAndCrypto.decodeProtoMulti(bytes.copyOfRange(off, bytes.size))
                if (map.size >= 3 && (map.containsKey(6) || map.containsKey(7) || map.containsKey(14))) {
                    return@withContext LoginDataDecoded(
                        accountId = map[1]?.firstOrNull().asLong()?.toString(),
                        region = map[3]?.firstOrNull().asString(),
                        nickname = map[4]?.firstOrNull().asString(),
                        level = map[6]?.firstOrNull().asLong()?.toInt(),
                        exp = map[7]?.firstOrNull().asLong(),
                        likes = map[8]?.firstOrNull().asLong()?.toInt(),
                        functionalAddrs = map[14]?.firstOrNull().asString(),
                        informationalAddrs = map[32]?.firstOrNull().asString(),
                    )
                }
            }
        } catch (_: Exception) {
        }
        null
    }

    suspend fun createGuestAccount(
        region: String,
        botNumber: Int,
        gamePackage: GamePackage,
        device: DeviceProfile,
        routeOffset: Int = 0,
        onRoute: (String) -> Unit = {},
        onStage: (String) -> Unit,
    ): GuestCreateOutcome {
        val reg = region.uppercase(Locale.US)
        val lang = FreeFireConstants.REGION_LANG[reg] ?: "en"
        val vc = fetchVersionConfig(reg, gamePackage)
        onStage("Guest register (${vc.releaseVersion})")

        // Try up to 2 distinct password/route strategies if first fails at register/token
        var uid: String? = null
        var regErr = "Register failed"
        var usedPassword = ""
        var tok: TokenGrantOutcome.Ok? = null
        var tokErr = ""

        for (strategyTry in 0 until 2) {
            val pwd = generatePassword(shortRxStyle = (strategyTry + routeOffset) % 2 == 1)
            val (rUid, rErr) = registerGuest(
                password = pwd,
                region = reg,
                appVersion = vc.remoteVersion,
                gopUrl = vc.gopUrl,
                routeOffset = routeOffset + strategyTry,
                onRoute = onRoute,
            )
            if (rUid == null) {
                regErr = rErr
                clearSessionCookies()
                delay(300)
                continue
            }
            onStage("Token grant ($rUid)")
            val tRes = grantToken(
                uid = rUid,
                password = pwd,
                preferV2 = (strategyTry == 0),
                region = reg,
                appVersion = vc.remoteVersion,
                apiBaseUrl = vc.gopUrl,
            )
            when (tRes) {
                is TokenGrantOutcome.Ok -> {
                    uid = rUid
                    usedPassword = pwd
                    tok = tRes
                    break
                }
                is TokenGrantOutcome.Banned -> {
                    tokErr = "UID $rUid banned/blocked"
                    clearSessionCookies()
                }
                is TokenGrantOutcome.Failed -> {
                    tokErr = tRes.error
                    clearSessionCookies()
                }
            }
            delay(300)
        }

        val finalUid = uid ?: return GuestCreateOutcome.Failed(
            stage = if (tokErr.isNotBlank()) "token:grant" else "guest:register",
            reason = tokErr.ifBlank { regErr },
        )
        val finalTok = tok ?: return GuestCreateOutcome.Failed("token:grant", tokErr.ifBlank { regErr })
        val password = usedPassword

        val candidates = HunterNaming.candidateNames(botNumber)
        var nick = candidates.first()
        var registered = false
        var lastRegErr = "MajorRegister rejected"
        for (cand in candidates) {
            onStage("MajorRegister '$cand'")
            val (ok, err) = majorRegister(
                releaseVersion = vc.releaseVersion,
                accessToken = finalTok.accessToken,
                openId = finalTok.openId,
                nickname = cand,
                gameVersion = vc.remoteVersion,
                loginUrl = vc.loginUrl,
                lang = lang,
                region = reg,
            )
            if (ok) {
                nick = cand
                registered = true
                break
            } else {
                lastRegErr = err
            }
        }
        if (!registered) {
            return GuestCreateOutcome.Failed("MajorRegister", lastRegErr)
        }

        onStage("MajorLogin ($reg)")
        val (mlPayload, ldPayload) = buildLoginAndDataPayloads(
            accessToken = finalTok.accessToken,
            openId = finalTok.openId,
            platform = finalTok.platform,
            gameVersion = vc.remoteVersion,
            langCode = lang,
            region = reg,
            gamePackage = gamePackage,
            device = device,
        )
        var (loginRes, isBanned) = majorLogin(mlPayload, vc.loginUrl, vc.releaseVersion)
        if (isBanned) {
            return GuestCreateOutcome.Failed("MajorLogin", "Account banned during login")
        }

        if (loginRes != null && loginRes.serverUrl.isBlank()) {
            chooseRegion(reg, loginRes.jwtToken, vc.loginUrl, vc.releaseVersion)
            delay(200)
            val (retryRes, retryBanned) = majorLogin(mlPayload, vc.loginUrl, vc.releaseVersion)
            if (retryBanned) {
                return GuestCreateOutcome.Failed("MajorLogin", "Banned after ChooseRegion")
            }
            if (retryRes != null) loginRes = retryRes
        }

        val finalLogin = loginRes
            ?: return GuestCreateOutcome.Failed("MajorLogin", "No JWT / Login rejected on ${vc.loginUrl}")
        val serverUrl = finalLogin.serverUrl.ifBlank { FreeFireConstants.regionBaseUrl(reg) }
        registerHostFromUrl(serverUrl)
        onStage("GetLoginData & Newbie Choice")
        val ld = getLoginData(ldPayload, finalLogin.jwtToken, serverUrl, vc.releaseVersion)
        chooseNewbieChoice(finalLogin.jwtToken, vc.loginUrl, vc.releaseVersion)

        val dateCreated = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return GuestCreateOutcome.Success(
            BotAccount(
                uid = uid,
                password = password,
                accountId = ld?.accountId?.ifBlank { null } ?: finalLogin.accountId.ifBlank { uid },
                nickname = ld?.nickname?.ifBlank { null } ?: nick,
                region = finalLogin.region.ifBlank { reg },
                level = ld?.level ?: 2,
                exp = ld?.exp ?: 48L,
                likes = ld?.likes ?: 0,
                jwtToken = finalLogin.jwtToken,
                serverUrl = serverUrl,
                loginHost = vc.loginUrl,
                functionalAddrs = ld?.functionalAddrs?.ifBlank { null } ?: "202.81.106.94:39699",
                informationalAddrs = ld?.informationalAddrs?.ifBlank { null } ?: "202.81.106.13:39801",
                accessToken = tok.accessToken,
                openId = tok.openId,
                platform = tok.platform,
                serverTime = finalLogin.serverTime,
                aesAkHex = ProtoAndCrypto.bytesToHex(finalLogin.aesAk),
                ivIHex = ProtoAndCrypto.bytesToHex(finalLogin.ivI),
                releaseVersion = vc.releaseVersion,
                clientVersion = vc.remoteVersion,
                status = BotRuntimeStatus.AUTHENTICATED,
                statusDetail = "Ready",
                dateCreated = dateCreated,
            ),
        )
    }

    suspend fun loginExistingAccount(
        existing: BotAccount,
        regionOverride: String,
        gamePackage: GamePackage,
        device: DeviceProfile,
    ): LoginOutcome {
        val reg = regionOverride.ifBlank { existing.region }.uppercase(Locale.US)
        val lang = FreeFireConstants.REGION_LANG[reg] ?: "en"
        val vc = fetchVersionConfig(reg, gamePackage)
        val tok = when (
            val t = grantToken(
                uid = existing.uid,
                password = existing.password,
                preferV2 = false,
                region = reg,
                appVersion = vc.remoteVersion,
                apiBaseUrl = vc.gopUrl,
            )
        ) {
            is TokenGrantOutcome.Ok -> t
            is TokenGrantOutcome.Banned -> return LoginOutcome.Banned("Account ${existing.uid} banned")
            is TokenGrantOutcome.Failed -> return LoginOutcome.Failed(t.error)
        }

        val (mlPayload, ldPayload) = buildLoginAndDataPayloads(
            accessToken = tok.accessToken,
            openId = tok.openId,
            platform = tok.platform,
            gameVersion = vc.remoteVersion,
            langCode = lang,
            region = reg,
            gamePackage = gamePackage,
            device = device,
        )
        var (loginRes, isBanned) = majorLogin(mlPayload, vc.loginUrl, vc.releaseVersion)
        if (isBanned) return LoginOutcome.Banned("MajorLogin rejected (banned)")

        if (loginRes != null && loginRes.serverUrl.isBlank()) {
            chooseRegion(reg, loginRes.jwtToken, vc.loginUrl, vc.releaseVersion)
            delay(150)
            val (retryRes, retryBan) = majorLogin(mlPayload, vc.loginUrl, vc.releaseVersion)
            if (retryBan) return LoginOutcome.Banned("Account banned")
            if (retryRes != null) loginRes = retryRes
        }

        val finalLogin = loginRes ?: return LoginOutcome.Failed("MajorLogin failed for ${existing.uid}")
        val serverUrl = finalLogin.serverUrl.ifBlank { FreeFireConstants.regionBaseUrl(reg) }
        val ld = getLoginData(ldPayload, finalLogin.jwtToken, serverUrl, vc.releaseVersion)
            ?: return LoginOutcome.Failed("GetLoginData failed for ${existing.uid}")

        return LoginOutcome.Success(
            existing.copy(
                accountId = ld.accountId?.ifBlank { null } ?: finalLogin.accountId.ifBlank { existing.uid },
                nickname = ld.nickname?.ifBlank { null }
                    ?: existing.nickname.ifBlank { "HUNTERS${HunterNaming.toSuperscript(existing.uid.takeLast(2).toIntOrNull() ?: 1)}" },
                region = finalLogin.region.ifBlank { reg },
                level = ld.level ?: existing.level.coerceAtLeast(1),
                exp = ld.exp ?: existing.exp,
                likes = ld.likes ?: existing.likes,
                jwtToken = finalLogin.jwtToken,
                serverUrl = serverUrl,
                loginHost = vc.loginUrl,
                functionalAddrs = ld.functionalAddrs?.ifBlank { null } ?: existing.functionalAddrs,
                informationalAddrs = ld.informationalAddrs?.ifBlank { null } ?: existing.informationalAddrs,
                accessToken = tok.accessToken,
                openId = tok.openId,
                platform = tok.platform,
                serverTime = finalLogin.serverTime,
                aesAkHex = ProtoAndCrypto.bytesToHex(finalLogin.aesAk),
                ivIHex = ProtoAndCrypto.bytesToHex(finalLogin.ivI),
                releaseVersion = vc.releaseVersion,
                clientVersion = vc.remoteVersion,
                status = BotRuntimeStatus.AUTHENTICATED,
            ),
        )
    }

    private fun extractRegionFromJwt(jwtToken: String, fallbackRegion: String): String {
        return try {
            val parts = jwtToken.split(".")
            if (parts.size < 2) return fallbackRegion
            val decoded = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val json = JSONObject(decoded.toString(Charsets.UTF_8))
            val r = json.optString("lock_region").ifBlank { json.optString("noti_region") }
            r.ifBlank { fallbackRegion }.uppercase(Locale.US)
        } catch (_: Exception) {
            fallbackRegion.uppercase(Locale.US)
        }
    }

    suspend fun joinClan(
        jwtToken: String,
        clanId: String,
        region: String,
        preferredServerUrl: String = "",
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cidNum = clanId.trim().toLongOrNull() ?: return@withContext false to "Invalid Clan UID"
        val effectiveRegion = extractRegionFromJwt(jwtToken, region)
        val raw = ProtoAndCrypto.encodeVarint(0x08L) + ProtoAndCrypto.encodeVarint(cidNum)
        val enc = ProtoAndCrypto.aesCbcEncrypt(raw)
        val media = "application/octet-stream".toMediaType()
        val bases = buildList {
            val pref = preferredServerUrl.trim().trimEnd('/')
            if (pref.startsWith("http")) add(pref)
            val fallback = FreeFireConstants.regionBaseUrl(effectiveRegion).trimEnd('/')
            if (fallback !in this) add(fallback)
        }
        var lastMsg = "Join clan error"
        for (baseUrl in bases) {
            registerHostFromUrl(baseUrl)
            val host = baseUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
            try {
                val req = Request.Builder()
                    .url("$baseUrl/RequestJoinClan")
                    .header("Expect", "100-continue")
                    .header("Authorization", "Bearer $jwtToken")
                    .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                    .header("X-GA", "v1 1")
                    .header("ReleaseVersion", FreeFireConstants.RELEASE_VER)
                    .header("User-Agent", "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)")
                    .header("Connection", "Keep-Alive")
                    .header("Host", host)
                    .post(enc.toRequestBody(media))
                    .build()
                val (code, bytes) = executeRequest(req)
                if (code == 200) return@withContext true to ""
                val msg = bytes.toString(Charsets.UTF_8).trim().take(120)
                if (msg.contains("ALREADY_IN", ignoreCase = true)) {
                    return@withContext true to "ALREADY_IN"
                }
                lastMsg = "HTTP $code: $msg"
            } catch (e: Exception) {
                lastMsg = e.message ?: "Join clan error"
            }
        }
        false to lastMsg
    }

    suspend fun fetchClanInfoLive(
        jwtToken: String,
        region: String,
        clanId: String,
        previous: ClanInfo?,
        preferredServerUrl: String = "",
    ): ClanInfo? = withContext(Dispatchers.IO) {
        val cidNum = clanId.trim().toLongOrNull() ?: return@withContext null
        val reqProto = ProtoAndCrypto.createProto(mapOf(1 to cidNum, 2 to 1))
        val payload = ProtoAndCrypto.aesCbcEncrypt(reqProto)
        val media = "application/x-www-form-urlencoded".toMediaType()
        val bases = buildList {
            val pref = preferredServerUrl.trim().trimEnd('/')
            if (pref.startsWith("http")) add(pref)
            val fallback = FreeFireConstants.regionBaseUrl(region).trimEnd('/')
            if (fallback !in this) add(fallback)
        }

        for (baseUrl in bases) {
            registerHostFromUrl(baseUrl)
            val host = baseUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
            try {
                val req = Request.Builder()
                    .url("$baseUrl/GetClanMainPageInfo")
                    .header("User-Agent", "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)")
                    .header("Accept", "*/*")
                    .header("Authorization", "Bearer $jwtToken")
                    .header("X-GA", "v1 1")
                    .header("X-GA-SV", (System.currentTimeMillis() / 1000L).toString())
                    .header("ReleaseVersion", FreeFireConstants.RELEASE_VER)
                    .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                    .header("Host", host)
                    .post(payload.toRequestBody(media))
                    .build()
                val (code, bytes) = executeRequest(req)
                if (code != 200 || bytes.size < 10) continue
                val root = ProtoAndCrypto.decodeProtoMulti(bytes)
                val guildBytes = root[1]?.firstOrNull().asBytes() ?: continue
                val gi = ProtoAndCrypto.decodeProtoMulti(guildBytes)
                val clanName = gi[2]?.firstOrNull().asString() ?: ""
                val decodedCid = gi[1]?.firstOrNull().asLong()?.toString() ?: clanId
                if (clanName.isBlank() && gi[1] == null) continue

                val totalAct = gi[36]?.firstOrNull().asLong() ?: 0L
                val weeklyAct = gi[37]?.firstOrNull().asLong() ?: 0L
                val prevTotal = previous?.totalGlory?.takeIf { it > 0L && it <= totalAct } ?: totalAct
                val prevWeekly = previous?.weeklyGlory?.takeIf { it > 0L && it <= weeklyAct } ?: weeklyAct

                return@withContext ClanInfo(
                    clanId = decodedCid,
                    clanName = clanName.ifBlank { "Guild $decodedCid" },
                    captainUid = gi[4]?.firstOrNull().asLong() ?: 0L,
                    level = (gi[5]?.firstOrNull().asLong() ?: 1L).toInt(),
                    capacity = (gi[6]?.firstOrNull().asLong() ?: 55L).toInt(),
                    memberCount = (gi[7]?.firstOrNull().asLong() ?: 0L).toInt(),
                    slogan = gi[12]?.firstOrNull().asString()
                        ?: gi[11]?.firstOrNull().asString()
                        ?: "",
                    region = gi[13]?.firstOrNull().asString() ?: region,
                    honorPoints = gi[39]?.firstOrNull().asLong() ?: 0L,
                    totalGlory = totalAct,
                    weeklyGlory = weeklyAct,
                    totalGained = (previous?.totalGained ?: 0L) + maxOf(0L, totalAct - prevTotal),
                    weeklyGained = (previous?.weeklyGained ?: 0L) + maxOf(0L, weeklyAct - prevWeekly),
                    updatedAtMs = System.currentTimeMillis(),
                    isLive = true,
                )
            } catch (_: Exception) {
            }
        }
        null
    }

    suspend fun confirmFriendRequest(
        jwtToken: String,
        serverUrl: String,
        releaseVersion: String,
        targetUid: Long,
        ownAccountId: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        val base = serverUrl.trimEnd('/')
        if (base.isBlank() || jwtToken.isBlank()) return@withContext false
        val host = base.removePrefix("https://").removePrefix("http://").substringBefore("/")
        val enc = ProtoAndCrypto.aesCbcEncrypt(ProtoAndCrypto.createProto(mapOf(1 to targetUid, 2 to ownAccountId)))
        val media = "application/x-www-form-urlencoded".toMediaType()
        try {
            val req = Request.Builder()
                .url("$base/ConfirmFriendRequest")
                .header("Authorization", "Bearer $jwtToken")
                .header("Host", host)
                .header("X-GA", "v1 1")
                .header("ReleaseVersion", releaseVersion)
                .header("User-Agent", "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)")
                .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                .post(enc.toRequestBody(media))
                .build()
            val (code, bytes) = executeRequest(req)
            code == 200 && bytes.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun sendHttpPing(
        pingUrl: String,
        accountId: Long,
        jwtToken: String,
        releaseVersion: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val payload = ByteArray(16)
        for (i in 0 until 8) {
            payload[i] = ((accountId ushr (i * 8)) and 0xFFL).toByte()
            payload[8 + i] = ((nowMs ushr (i * 8)) and 0xFFL).toByte()
        }
        val media = "application/x-www-form-urlencoded".toMediaType()
        try {
            val req = Request.Builder()
                .url(pingUrl)
                .header("Accept", "*/*")
                .header("Authorization", "Bearer $jwtToken")
                .header("ReleaseVersion", releaseVersion)
                .header("User-Agent", "UnityPlayer/${FreeFireConstants.UNITY_VERSION} (UnityWebRequest/1.0, libcurl/8.5.0-DEV)")
                .header("X-GA", "v1 1")
                .header("X-Unity-Version", FreeFireConstants.UNITY_VERSION)
                .post(payload.toRequestBody(media))
                .build()
            val (code, _) = executeRequest(req)
            code == 200
        } catch (_: Exception) {
            false
        }
    }
}
