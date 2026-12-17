package com.example.bot

enum class GamePackage(
    val displayName: String,
    val shortName: String,
    val packageId: String,
    val defaultVersion: String,
    val defaultVersionCode: String,
) {
    FREE_FIRE(
        displayName = "Free Fire",
        shortName = "FF Normal",
        packageId = "com.dts.freefireth",
        defaultVersion = "1.132.21",
        defaultVersionCode = "2019121229",
    ),
    FREE_FIRE_MAX(
        displayName = "Free Fire MAX",
        shortName = "FF MAX",
        packageId = "com.dts.freefiremax",
        defaultVersion = "2.112.1",
        defaultVersionCode = "2019118829",
    ),
    FREE_FIRE_INDIA(
        displayName = "Free Fire India",
        shortName = "FF India",
        packageId = "com.garena.game.ffi",
        defaultVersion = "1.132.21",
        defaultVersionCode = "2019121269",
    );

    companion object {
        fun fromPackageId(id: String?): GamePackage =
            entries.firstOrNull { it.packageId == id } ?: FREE_FIRE
    }
}

enum class BotRuntimeStatus(val label: String) {
    IDLE("OFFLINE"),
    CONNECTING("LOGIN"),
    AUTHENTICATED("AUTH OK"),
    JOINING_CLAN("JOIN GUILD"),
    ONLINE("LOBBY"),
    IN_TEAM("IN SQUAD"),
    SEARCHING("MATCHING"),
    IN_MATCH("IN GAME"),
    PAUSED("PAUSED"),
    ERROR("ERROR"),
}

enum class GuildJoinState(val label: String) {
    NOT_SET("NO GUILD UID"),
    PENDING("WAITING"),
    JOINING("JOINING..."),
    JOINED("JOINED"),
    FAILED("JOIN FAILED"),
}

object HunterNaming {
    private val SUPERSCRIPTS = charArrayOf(
        '\u2070', // ⁰
        '\u00B9', // ¹
        '\u00B2', // ²
        '\u00B3', // ³
        '\u2074', // ⁴
        '\u2075', // ⁵
        '\u2076', // ⁶
        '\u2077', // ⁷
        '\u2078', // ⁸
        '\u2079', // ⁹
    )

    const val LOCKED_DISPLAY_TAG = "HUNTERS¹²³⁴⁵⁶⁷⁸⁹⁰"
    const val MAX_BOT_LIMIT = 30
    const val DEFAULT_TARGET_GLORY = 100_000L

    fun toSuperscript(number: Int): String {
        val digits = number.coerceAtLeast(1).toString()
        return buildString(digits.length) {
            for (ch in digits) {
                val idx = ch - '0'
                append(if (idx in 0..9) SUPERSCRIPTS[idx] else ch)
            }
        }
    }

    fun formatBotName(botNumber: Int): String = "HUNTERS${toSuperscript(botNumber)}"

    fun extractBotNumber(nickname: String): Int? {
        if (!nickname.contains("HUNTERS", ignoreCase = true) &&
            !nickname.contains("\u029C\u1D1C", ignoreCase = true)
        ) {
            return null
        }
        val digits = buildString {
            for (ch in nickname) {
                val supIdx = SUPERSCRIPTS.indexOf(ch)
                if (supIdx >= 0) {
                    append(('0'.code + supIdx).toChar())
                } else if (ch.isDigit()) {
                    append(ch)
                }
            }
        }
        return digits.toIntOrNull()?.takeIf { it > 0 }
    }

    fun candidateNames(botNumber: Int): List<String> {
        val sup = toSuperscript(botNumber)
        val primary = formatBotName(botNumber) // HUNTERS¹
        val letters = "abcdefghijklmnopqrstuvwxyz"
        fun randLetters(len: Int): String = buildString(len) {
            repeat(len) { append(letters.random()) }
        }
        val supTailLen = (12 - primary.length).coerceIn(2, 3)
        return listOf(
            primary,
            "HUNTERS\u30E1$sup".take(12),          // HUNTERSメ¹ (verified 200 OK)
            "HUNTERS\u30FB$sup".take(12),          // HUNTERS・¹ (verified 200 OK)
            "HUNTERS\u30C3$sup".take(12),          // HUNTERSッ¹
            "$primary${randLetters(supTailLen)}".take(12),
            "$primary${randLetters(supTailLen)}".take(12),
            "$primary${randLetters(supTailLen)}".take(12),
            "\u029C\u1D1C\u0274\u1D1B\u1D07\u0280\uA731\u30FB$sup${randLetters(1)}".take(12),
        ).distinct()
    }
}

data class BotAccount(
    val uid: String,
    val password: String,
    val accountId: String = "",
    val nickname: String = "",
    val region: String = "BD",
    val level: Int = 1,
    val exp: Long = 0L,
    val likes: Int = 0,
    val jwtToken: String = "",
    val serverUrl: String = "",
    val loginHost: String = "https://loginbp.ppmainecoonghj.com",
    val functionalAddrs: String = "202.81.106.94:39699",
    val informationalAddrs: String = "202.81.106.13:39801",
    val accessToken: String = "",
    val openId: String = "",
    val platform: String = "4",
    val serverTime: Long = 0L,
    val aesAkHex: String = "",
    val ivIHex: String = "",
    val releaseVersion: String = "OB55",
    val clientVersion: String = "1.132.21",
    val status: BotRuntimeStatus = BotRuntimeStatus.IDLE,
    val statusDetail: String = "Offline",
    val matchesPlayed: Int = 0,
    val activeMatches: Int = 0,
    val gainedExp: Long = 0L,
    val lastMatchTime: String = "Ready",
    val isPaused: Boolean = false,
    val clanJoined: Boolean = false,
    val clanId: String = "",
    val dateCreated: String = "",
)

data class DeviceProfile(
    val uniqueDeviceId: String,
    val clientIp: String,
    val brand: String,
    val model: String,
    val gpuRenderer: String,
    val gpuVersion: String,
    val systemSoftware: String,
    val screenWidth: Int = 1672,
    val screenHeight: Int = 750,
    val screenDpi: String = "338",
    val memory: Int = 5602,
    val processorDetails: String = "ARM64 FP ASIMD AES | 2304 | 8",
)

data class ClanInfo(
    val clanId: String = "",
    val clanName: String = "",
    val captainUid: Long = 0L,
    val level: Int = 1,
    val capacity: Int = 55,
    val memberCount: Int = 0,
    val slogan: String = "",
    val region: String = "BD",
    val honorPoints: Long = 0L,
    val totalGlory: Long = 0L,
    val weeklyGlory: Long = 0L,
    val totalGained: Long = 0L,
    val weeklyGained: Long = 0L,
    val updatedAtMs: Long = 0L,
    val isLive: Boolean = false,
)

enum class SquadStage(val label: String) {
    IDLE("IDLE"),
    INVITING("INVITING"),
    SQUAD_FULL("FULL • STARTING"),
    MATCHING("MATCHING"),
    IN_MATCH("IN MATCH"),
}

data class SquadTelemetry(
    val squadIndex: Int,
    val invitedCount: Int,
    val joinedCount: Int,
    val targetSize: Int,
    val stage: SquadStage,
    val detail: String,
)

enum class LogLevel(val tag: String) {
    INFO("INFO"),
    SUCCESS("OK"),
    WARNING("WARN"),
    ERROR("ERR"),
    MATCH("MATCH"),
    SQUAD("SQUAD"),
    GLORY("GLORY"),
}

data class BotLogEntry(
    val id: Long,
    val time: String,
    val message: String,
    val level: LogLevel,
)

data class BotConfig(
    val clanUid: String = "",
    val region: String = "BD",
    val gamePackage: GamePackage = GamePackage.FREE_FIRE,
    val botCount: Int = 4,
    val squadCount: Int = 1,
    val targetGlory: Long = HunterNaming.DEFAULT_TARGET_GLORY,
    val captainUid: String = "",
    val autoJoinClan: Boolean = true,
    val floatingEnabled: Boolean = false,
    val musicEnabled: Boolean = false,
)

data class BatchGenProgress(
    val active: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val stageText: String = "",
    val routeLabel: String = "",
)

data class EngineSnapshot(
    val isRunning: Boolean = false,
    val isStopping: Boolean = false,
    val totalGlory: Long = 0L,
    val sessionGlory: Long = 0L,
    val totalMatchesCompleted: Int = 0,
    val liveMatches: Int = 0,
    val config: BotConfig = BotConfig(),
    val bots: List<BotAccount> = emptyList(),
    val clanInfo: ClanInfo? = null,
    val guildJoinState: GuildJoinState = GuildJoinState.NOT_SET,
    val genProgress: BatchGenProgress = BatchGenProgress(),
    val squadTelemetries: List<SquadTelemetry> = emptyList(),
    val totalInvitedBots: Int = 0,
    val totalJoinedSquadBots: Int = 0,
    val totalSquadSlots: Int = 0,
    val logs: List<BotLogEntry> = emptyList(),
    val startedAtMs: Long = 0L,
    val floatingMinimized: Boolean = false,
    val hasOverlayPermission: Boolean = false,
)
