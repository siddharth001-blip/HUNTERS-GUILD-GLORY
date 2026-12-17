package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.bot.BotAccount
import com.example.bot.BotConfig
import com.example.bot.ClanInfo
import com.example.bot.DeviceProfile
import com.example.bot.GamePackage
import com.example.bot.HunterNaming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.gloryDataStore: DataStore<Preferences> by preferencesDataStore(name = "glory_bot_prefs")

data class PersistedHeaderState(
    val config: BotConfig,
    val totalGlory: Long,
    val totalMatches: Int,
    val nextBotSeq: Int,
)

class BotStorage(private val context: Context) {

    private val fileMutex = Mutex()

    private object Keys {
        val CLAN_UID = stringPreferencesKey("clan_uid")
        val REGION = stringPreferencesKey("region")
        val GAME_PACKAGE = stringPreferencesKey("game_package")
        val BOT_COUNT = intPreferencesKey("bot_count")
        val SQUAD_COUNT = intPreferencesKey("squad_count")
        val TARGET_GLORY = longPreferencesKey("target_glory")
        val CAPTAIN_UID = stringPreferencesKey("captain_uid")
        val AUTO_JOIN_CLAN = booleanPreferencesKey("auto_join_clan")
        val FLOATING_ENABLED = booleanPreferencesKey("floating_enabled")
        val MUSIC_ENABLED = booleanPreferencesKey("music_enabled_v2")
        val TOTAL_GLORY = longPreferencesKey("total_glory")
        val TOTAL_MATCHES = intPreferencesKey("total_matches")
        val NEXT_BOT_SEQ = intPreferencesKey("next_bot_seq")
    }

    private val accountsFile: File get() = File(context.filesDir, "accounts.json")
    private val devicesFile: File get() = File(context.filesDir, "devices.json")
    private val clanJoinedFile: File get() = File(context.filesDir, "clan_joined.json")
    private val clanHistoryFile: File get() = File(context.filesDir, "clan_history.json")

    suspend fun loadHeaderState(): PersistedHeaderState {
        val prefs = context.gloryDataStore.data.first()
        val botsCount = (prefs[Keys.BOT_COUNT] ?: 4).coerceIn(1, HunterNaming.MAX_BOT_LIMIT)
        val squadsCount = (prefs[Keys.SQUAD_COUNT] ?: ((botsCount + 3) / 4)).coerceIn(1, 8)
        val cfg = BotConfig(
            clanUid = prefs[Keys.CLAN_UID] ?: "",
            region = prefs[Keys.REGION] ?: "BD",
            gamePackage = GamePackage.fromPackageId(prefs[Keys.GAME_PACKAGE]),
            botCount = botsCount,
            squadCount = squadsCount,
            targetGlory = (prefs[Keys.TARGET_GLORY] ?: HunterNaming.DEFAULT_TARGET_GLORY).coerceIn(100L, 100_000_000L),
            captainUid = prefs[Keys.CAPTAIN_UID] ?: "",
            autoJoinClan = prefs[Keys.AUTO_JOIN_CLAN] ?: true,
            floatingEnabled = prefs[Keys.FLOATING_ENABLED] ?: false,
            musicEnabled = prefs[Keys.MUSIC_ENABLED] ?: false,
        )
        return PersistedHeaderState(
            config = cfg,
            totalGlory = prefs[Keys.TOTAL_GLORY] ?: 0L,
            totalMatches = prefs[Keys.TOTAL_MATCHES] ?: 0,
            nextBotSeq = (prefs[Keys.NEXT_BOT_SEQ] ?: 1).coerceAtLeast(1),
        )
    }

    suspend fun saveConfig(config: BotConfig) {
        context.gloryDataStore.edit { prefs ->
            prefs[Keys.CLAN_UID] = config.clanUid
            prefs[Keys.REGION] = config.region
            prefs[Keys.GAME_PACKAGE] = config.gamePackage.packageId
            prefs[Keys.BOT_COUNT] = config.botCount.coerceIn(1, HunterNaming.MAX_BOT_LIMIT)
            prefs[Keys.SQUAD_COUNT] = config.squadCount.coerceIn(1, 8)
            prefs[Keys.TARGET_GLORY] = config.targetGlory.coerceIn(100L, 100_000_000L)
            prefs[Keys.CAPTAIN_UID] = config.captainUid
            prefs[Keys.AUTO_JOIN_CLAN] = config.autoJoinClan
            prefs[Keys.FLOATING_ENABLED] = config.floatingEnabled
            prefs[Keys.MUSIC_ENABLED] = config.musicEnabled
        }
    }

    suspend fun saveStats(totalGlory: Long, totalMatches: Int) {
        context.gloryDataStore.edit { prefs ->
            prefs[Keys.TOTAL_GLORY] = totalGlory
            prefs[Keys.TOTAL_MATCHES] = totalMatches
        }
    }

    suspend fun saveNextBotSeq(seq: Int) {
        context.gloryDataStore.edit { prefs ->
            prefs[Keys.NEXT_BOT_SEQ] = seq.coerceAtLeast(1)
        }
    }

    suspend fun loadAccounts(): List<BotAccount> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            if (!accountsFile.exists()) return@withLock emptyList()
            return@withLock try {
                parseAccountsJson(accountsFile.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    suspend fun saveAccounts(accounts: List<BotAccount>) = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            atomicWrite(accountsFile, serializeAccountsJson(accounts))
        }
    }

    fun parseAccountsJson(rawJson: String): List<BotAccount> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("accounts") ?: JSONArray().apply { put(obj) }
        }
        val list = ArrayList<BotAccount>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val uid = o.optString("uid").trim()
            val password = o.optString("password").trim()
            if (uid.isBlank() || password.isBlank()) continue
            list.add(
                BotAccount(
                    uid = uid,
                    password = password,
                    accountId = o.optString("account_id").ifBlank { o.optString("accountId", "") },
                    nickname = o.optString("name").ifBlank { o.optString("nickname", "") },
                    region = o.optString("region", "BD").ifBlank { "BD" },
                    level = o.optInt("level", 1).coerceAtLeast(1),
                    exp = o.optLong("exp", 0L),
                    likes = o.optInt("likes", 0),
                    matchesPlayed = o.optInt("matches_played", 0),
                    gainedExp = o.optLong("gained_exp", 0L),
                    isPaused = o.optBoolean("is_paused", false),
                    clanJoined = o.optBoolean("clan_joined", false),
                    clanId = o.optString("clan_id", ""),
                    dateCreated = o.optString("date_created", ""),
                ),
            )
        }
        return list
    }

    fun serializeAccountsJson(accounts: List<BotAccount>): String {
        val arr = JSONArray()
        for (b in accounts) {
            val obj = JSONObject().apply {
                put("uid", b.uid)
                put("password", b.password)
                put("account_id", b.accountId)
                put("name", b.nickname)
                put("region", b.region)
                put("level", b.level)
                put("exp", b.exp)
                put("likes", b.likes)
                put("matches_played", b.matchesPlayed)
                put("gained_exp", b.gainedExp)
                put("is_paused", b.isPaused)
                put("clan_joined", b.clanJoined)
                put("clan_id", b.clanId)
                put("date_created", b.dateCreated)
            }
            arr.put(obj)
        }
        return arr.toString(2)
    }

    suspend fun loadDevices(): MutableMap<String, DeviceProfile> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val map = LinkedHashMap<String, DeviceProfile>()
            if (!devicesFile.exists()) return@withLock map
            try {
                val root = JSONObject(devicesFile.readText(Charsets.UTF_8))
                val keys = root.keys()
                while (keys.hasNext()) {
                    val uid = keys.next()
                    val o = root.optJSONObject(uid) ?: continue
                    map[uid] = DeviceProfile(
                        uniqueDeviceId = o.optString("unique_device_id"),
                        clientIp = o.optString("client_ip"),
                        brand = o.optString("brand"),
                        model = o.optString("model"),
                        gpuRenderer = o.optString("gpu_renderer"),
                        gpuVersion = o.optString("gpu_version"),
                        systemSoftware = o.optString("system_software"),
                        screenWidth = o.optInt("screen_width", 1672),
                        screenHeight = o.optInt("screen_height", 750),
                        screenDpi = o.optString("screen_dpi", "338"),
                        memory = o.optInt("memory", 5602),
                        processorDetails = o.optString("processor_details", "ARM64 FP ASIMD AES | 2304 | 8"),
                    )
                }
            } catch (_: Exception) {
            }
            map
        }
    }

    suspend fun saveDevices(devices: Map<String, DeviceProfile>) = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val root = JSONObject()
            for ((uid, d) in devices) {
                root.put(
                    uid,
                    JSONObject().apply {
                        put("unique_device_id", d.uniqueDeviceId)
                        put("client_ip", d.clientIp)
                        put("brand", d.brand)
                        put("model", d.model)
                        put("gpu_renderer", d.gpuRenderer)
                        put("gpu_version", d.gpuVersion)
                        put("system_software", d.systemSoftware)
                        put("screen_width", d.screenWidth)
                        put("screen_height", d.screenHeight)
                        put("screen_dpi", d.screenDpi)
                        put("memory", d.memory)
                        put("processor_details", d.processorDetails)
                    },
                )
            }
            atomicWrite(devicesFile, root.toString(2))
        }
    }

    suspend fun loadJoinedClans(): Set<String> = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val set = LinkedHashSet<String>()
            if (!clanJoinedFile.exists()) return@withLock set
            try {
                val arr = JSONArray(clanJoinedFile.readText(Charsets.UTF_8))
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) set.add(v)
                }
            } catch (_: Exception) {
            }
            set
        }
    }

    suspend fun saveJoinedClans(pairs: Set<String>) = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val arr = JSONArray()
            pairs.forEach { arr.put(it) }
            atomicWrite(clanJoinedFile, arr.toString())
        }
    }

    suspend fun loadClanInfo(): ClanInfo? = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            if (!clanHistoryFile.exists()) return@withLock null
            try {
                val o = JSONObject(clanHistoryFile.readText(Charsets.UTF_8))
                val cid = o.optString("clan_id")
                if (cid.isBlank()) return@withLock null
                ClanInfo(
                    clanId = cid,
                    clanName = o.optString("clan_name"),
                    captainUid = o.optLong("captain_uid", 0L),
                    level = o.optInt("level", 1),
                    capacity = o.optInt("capacity", 55),
                    memberCount = o.optInt("member_count", 0),
                    slogan = o.optString("slogan"),
                    region = o.optString("region", "BD"),
                    honorPoints = o.optLong("honor_points", 0L),
                    totalGlory = o.optLong("total_glory", 0L),
                    weeklyGlory = o.optLong("weekly_glory", 0L),
                    totalGained = o.optLong("total_gained", 0L),
                    weeklyGained = o.optLong("weekly_gained", 0L),
                    updatedAtMs = o.optLong("updated_at_ms", 0L),
                    isLive = false,
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun saveClanInfo(info: ClanInfo) = withContext(Dispatchers.IO) {
        fileMutex.withLock {
            val o = JSONObject().apply {
                put("clan_id", info.clanId)
                put("clan_name", info.clanName)
                put("captain_uid", info.captainUid)
                put("level", info.level)
                put("capacity", info.capacity)
                put("member_count", info.memberCount)
                put("slogan", info.slogan)
                put("region", info.region)
                put("honor_points", info.honorPoints)
                put("total_glory", info.totalGlory)
                put("weekly_glory", info.weeklyGlory)
                put("total_gained", info.totalGained)
                put("weekly_gained", info.weeklyGained)
                put("updated_at_ms", info.updatedAtMs)
            }
            atomicWrite(clanHistoryFile, o.toString(2))
        }
    }

    private fun atomicWrite(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
