package com.example.bot

import com.example.bot.ProtoAndCrypto.asBytes
import com.example.bot.ProtoAndCrypto.asLong
import com.example.bot.ProtoAndCrypto.asString
import java.util.Locale

data class TeamInviteParsed(
    val teamCode: String?,
    val confirmedUids: Set<String>,
    val groupId: String?,
    val inviterUid: String?,
)

data class MatchFoundData(
    val matchCode: String,
    val serverIpPort: String,
    val udpKey: String,
    val token: String,
    val blockVal: Long,
    val accountId: String,
)

object SquadPackets {
    private fun sqPrefix(base: String, region: String): String {
        val reg = region.uppercase(Locale.US)
        return when {
            reg == "ID" || reg == "BD" -> "${base}19"
            reg == "IND" -> "${base}14"
            else -> "${base}15"
        }
    }

    private fun createPacket(protoBytes: ByteArray, prefix: String, key: ByteArray, iv: ByteArray): ByteArray {
        val encHex = ProtoAndCrypto.bytesToHex(ProtoAndCrypto.aesCbcEncrypt(protoBytes, key, iv))
        val byteLen = encHex.length / 2
        var hexLen = byteLen.toString(16)
        if (hexLen.length % 2 != 0) hexLen = "0$hexLen"
        val padLen = (12 - prefix.length - hexLen.length).coerceAtLeast(0)
        val fullHex = prefix + "0".repeat(padLen) + hexLen + encHex
        return ProtoAndCrypto.hexToBytes(fullHex)
    }

    fun buildTcpStartupPacket(
        accountId: Long,
        token: String,
        serverTime: Long,
        key: ByteArray,
        iv: ByteArray,
        region: String,
        type: String = "OnLine",
    ): ByteArray {
        val uidHex = "%016x".format(accountId)
        val tsHex = "%08x".format(serverTime and 0xFFFFFFFFL)
        val enc = ProtoAndCrypto.bytesToHex(
            ProtoAndCrypto.aesCbcEncrypt(token.toByteArray(Charsets.UTF_8), key, iv),
        )
        val encLen = "%08x".format(enc.length / 2)
        val reg = region.uppercase(Locale.US)
        val hex = if (type == "OnLine") {
            val pfx = when {
                reg == "BD" || reg == "ID" -> "7219"
                reg == "IND" -> "7214"
                else -> "7215"
            }
            "$pfx$uidHex$tsHex" + "00000000$encLen$enc"
        } else {
            val pfx = when {
                reg == "BD" || reg == "ID" -> "9219"
                reg == "IND" -> "9214"
                else -> "9215"
            }
            "$pfx$uidHex$tsHex$encLen$enc"
        }
        return ProtoAndCrypto.hexToBytes(hex)
    }

    fun keepAliveBytes(region: String): ByteArray {
        val reg = region.uppercase(Locale.US)
        val hex = when {
            reg == "BD" || reg == "ID" -> "0219"
            reg == "IND" -> "0214"
            else -> "0215"
        }
        return ProtoAndCrypto.hexToBytes(hex)
    }

    private val mapResources = listOf(
        mapOf(1 to 3, 2 to 394),
        mapOf(1 to 4, 2 to 391),
        mapOf(1 to 5, 2 to 192),
        mapOf(1 to 29, 2 to 204),
        mapOf(1 to 22, 2 to 120),
        mapOf(1 to 14, 2 to 175),
        mapOf(1 to 21),
    )

    fun createTeamPacket(
        key: ByteArray,
        iv: ByteArray,
        region: String,
        gameVersion: String,
    ): ByteArray {
        val reg = region.uppercase(Locale.US)
        val fields = mapOf<Int, Any?>(
            1 to 1,
            2 to mapOf<Int, Any?>(
                2 to ProtoAndCrypto.hexToBytes("01"),
                3 to 1,
                4 to 3,
                5 to "en",
                8 to mapOf(1 to "IDC3", 2 to 123, 3 to reg),
                9 to 2,
                10 to ProtoAndCrypto.hexToBytes("01090a0b1219202729"),
                11 to 1,
                13 to 1,
                14 to mapOf(
                    1 to "08FBA33B4BABE2790205390333330000009700050092005F72697EB2134DCBB2467625142201040e38e848dc0e748c3f6aa04d81000000ff1113090dcacfa16d",
                    2 to 478,
                    3 to "7e585d55",
                    4 to "y[Z]",
                    6 to 12,
                    7 to "15686677735a7506101c",
                    8 to gameVersion,
                    9 to 3,
                    10 to 1,
                    11 to "03626253513637754174",
                ),
                19 to 329,
                21 to ProtoAndCrypto.hexToBytes("374f521955"),
                24 to mapResources,
                27 to "a_6534489873065906362",
            ),
        )
        return createPacket(ProtoAndCrypto.createProto(fields), sqPrefix("05", reg), key, iv)
    }

    fun teamFreshPacket(accountId: Long, key: ByteArray, iv: ByteArray, region: String): ByteArray {
        val fields = mapOf(1 to 72, 2 to mapOf(1 to accountId))
        return createPacket(ProtoAndCrypto.createProto(fields), sqPrefix("05", region), key, iv)
    }

    fun invitePlayerPacket(targetUid: Long, key: ByteArray, iv: ByteArray, region: String): ByteArray {
        val reg = region.uppercase(Locale.US)
        val fields = mapOf(1 to 2, 2 to mapOf(1 to targetUid, 2 to reg, 4 to 1))
        return createPacket(ProtoAndCrypto.createProto(fields), sqPrefix("05", reg), key, iv)
    }

    fun acceptTeamInvitePacket(
        targetUid: Long,
        groupId: String,
        key: ByteArray,
        iv: ByteArray,
        region: String,
        gameVersion: String,
    ): ByteArray {
        val reg = region.uppercase(Locale.US)
        val fields = mapOf<Int, Any?>(
            1 to 4,
            2 to mapOf<Int, Any?>(
                1 to targetUid,
                3 to targetUid,
                4 to ProtoAndCrypto.hexToBytes("0107090a0b120f19202729"),
                8 to 1,
                9 to mapOf(
                    1 to FreeFireConstants.BR_JOIN_14_1,
                    2 to 235,
                    3 to mapOf(14 to 80, 11 to 86),
                    4 to "{Y\\R",
                    6 to 13,
                    7 to mapOf(2 to 4),
                    8 to gameVersion.ifBlank { FreeFireConstants.DEFAULT_GAME_VERSION },
                    9 to 2,
                    10 to 1,
                    11 to "0362625351",
                ),
                10 to groupId,
                11 to mapOf(1 to "IDC3", 2 to 107, 3 to reg),
                13 to "en",
                16 to "374f5219",
                20 to mapOf(1 to 21),
                23 to "a_6534489873065906362",
                24 to "https://dl-sg-production.freefiremobile.com/",
                27 to mapOf(1 to 2, 2 to 4),
            ),
        )
        return createPacket(ProtoAndCrypto.createProto(fields), sqPrefix("05", reg), key, iv)
    }

    fun readyForGamePacket(uid: Long, key: ByteArray, iv: ByteArray, region: String): ByteArray {
        val fields = mapOf(1 to 15, 2 to mapOf(1 to uid, 2 to 1))
        return createPacket(ProtoAndCrypto.createProto(fields), sqPrefix("05", region), key, iv)
    }

    fun startMatchTeamPacket(accountId: Long, key: ByteArray, iv: ByteArray, region: String): ByteArray {
        val reg = region.uppercase(Locale.US)
        val fields = mapOf(
            1 to 9,
            2 to mapOf(
                1 to accountId,
                3 to 1,
                4 to 3,
                7 to mapOf(1 to "IDC3", 2 to 410, 3 to reg),
                8 to 1,
                13 to 1,
                14 to 1,
            ),
        )
        return createPacket(ProtoAndCrypto.createProto(fields), sqPrefix("05", reg), key, iv)
    }

    fun parseTeamInviteAndRoster(
        rawBytes: ByteArray,
        ownUid: String,
        ownAccountId: String,
        knownPeers: Set<String>,
        leaderUid: String?,
    ): TeamInviteParsed {
        var teamCode: String? = null
        val confirmedUids = LinkedHashSet<String>()

        // 1. Parse confirmed roster (offsets 5, 4, 3 bytes -> hex 10, 8, 6)
        for (byteOff in listOf(5, 4, 3)) {
            if (rawBytes.size <= byteOff + 4) continue
            val slice = rawBytes.copyOfRange(byteOff, rawBytes.size)
            val top = ProtoAndCrypto.decodeProtoMulti(slice)
            val subcmd = top[4]?.firstOrNull().asLong()
            val teamObjs = ArrayList<Map<Int, List<ProtoVal>>>()
            for (f5 in top[5].orEmpty()) {
                val f5Bytes = f5.asBytes() ?: continue
                val mf = ProtoAndCrypto.decodeProtoMulti(f5Bytes)
                teamObjs.add(mf)
                for (f1 in mf[1].orEmpty()) {
                    val f1Bytes = f1.asBytes() ?: continue
                    val subF1 = ProtoAndCrypto.decodeProtoMulti(f1Bytes)
                    if (subcmd == 12L) {
                        for (v in subF1[1].orEmpty()) {
                            val uidNum = v.asLong()
                            if (uidNum != null && uidNum > 100_000L) {
                                confirmedUids.add(uidNum.toString())
                            }
                        }
                    } else {
                        teamObjs.add(subF1)
                    }
                }
            }
            for (obj in teamObjs) {
                for (codeVal in obj[11].orEmpty()) {
                    val s = codeVal.asString()?.trim()
                    if (s != null && s.length == 7 && s.all { it.isDigit() }) {
                        teamCode = s
                    }
                }
                for (m in obj[6].orEmpty()) {
                    val mBytes = m.asBytes() ?: continue
                    val mm = ProtoAndCrypto.decodeProtoMulti(mBytes)
                    val uidNum = mm[1]?.firstOrNull().asLong()
                    if (uidNum != null && uidNum > 100_000L) {
                        confirmedUids.add(uidNum.toString())
                    }
                }
            }
            if (teamCode != null || confirmedUids.isNotEmpty()) break
        }

        // 2. Scan best decoded layer for invite groupId & inviter
        var bestRoot: Map<Int, List<ProtoVal>> = emptyMap()
        for (byteOff in listOf(5, 4, 3, 6, 7, 2, 8, 0, 10, 1)) {
            if (byteOff >= rawBytes.size - 2) continue
            val cand = ProtoAndCrypto.decodeProtoMulti(rawBytes.copyOfRange(byteOff, rawBytes.size))
            if (cand.size > bestRoot.size) {
                bestRoot = cand
            }
        }

        var targetMap = bestRoot
        for (k in listOf(5, 4, 6, 2, 1)) {
            val nestedBytes = bestRoot[k]?.firstOrNull().asBytes() ?: continue
            val nested = ProtoAndCrypto.decodeProtoMulti(nestedBytes)
            if (nested.size >= 3) {
                targetMap = nested
                break
            }
        }

        fun extractStringsAndNumbers(map: Map<Int, List<ProtoVal>>): Pair<List<String>, List<String>> {
            val strs = ArrayList<String>()
            val nums = ArrayList<String>()
            for ((_, vals) in map) {
                for (v in vals) {
                    when (v) {
                        is ProtoVal.Varint -> nums.add(v.value.toString())
                        is ProtoVal.Bytes -> {
                            v.asString()?.let { strs.add(it) }
                            val sub = ProtoAndCrypto.decodeProtoMulti(v.value)
                            for ((_, sVals) in sub) {
                                for (sv in sVals) {
                                    when (sv) {
                                        is ProtoVal.Varint -> nums.add(sv.value.toString())
                                        is ProtoVal.Bytes -> sv.asString()?.let { strs.add(it) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return strs to nums
        }

        val (targetStrs, targetNums) = extractStringsAndNumbers(targetMap)
        val (rootStrs, rootNums) = extractStringsAndNumbers(bestRoot)
        val allStrs = targetStrs + rootStrs
        val allNums = targetNums + rootNums

        fun isValidGroupId(s: String): Boolean {
            val t = s.trim()
            if (t.length !in 16..48) return false
            if (t.startsWith("a_") || t.startsWith("http") || t.startsWith("OB") ||
                t.startsWith("IDC") || t.startsWith("com.")
            ) {
                return false
            }
            return t.all { it.code in 33..126 }
        }

        val groupId = allStrs.firstOrNull { isValidGroupId(it) }
        if (teamCode == null) {
            teamCode = allStrs.firstOrNull { it.length == 7 && it.all(Char::isDigit) }
                ?: allNums.firstOrNull { it.length == 7 }
        }

        val candidateUids = allNums.filter { cs ->
            cs.length in 8..15 && cs != ownUid && cs != ownAccountId && cs != teamCode
        }
        val inviterUid = when {
            leaderUid != null && leaderUid in candidateUids -> leaderUid
            candidateUids.any { it in knownPeers } -> candidateUids.first { it in knownPeers }
            leaderUid != null && leaderUid != ownUid -> leaderUid
            else -> candidateUids.firstOrNull()
        }

        return TeamInviteParsed(
            teamCode = teamCode,
            confirmedUids = confirmedUids,
            groupId = groupId,
            inviterUid = inviterUid,
        )
    }

    fun parseMatchFound(rawBytes: ByteArray, fallbackAccountId: String): MatchFoundData? {
        for (byteOff in listOf(5, 4, 3, 6, 2, 0)) {
            if (byteOff >= rawBytes.size - 10) continue
            val root = ProtoAndCrypto.decodeProtoMulti(rawBytes.copyOfRange(byteOff, rawBytes.size))
            if (!root.containsKey(5) && !root.containsKey(42)) continue

            var matchCode = root[42]?.firstOrNull().asString()
                ?: root[42]?.firstOrNull().asLong()?.toString()
            val matchAccId = root[1]?.firstOrNull().asLong()?.toString() ?: fallbackAccountId

            val r5Bytes = root[5]?.firstOrNull().asBytes() ?: continue
            val r5 = ProtoAndCrypto.decodeProtoMulti(r5Bytes)
            val serverIpPort = r5[2]?.firstOrNull().asString()
            val udpKey = r5[3]?.firstOrNull().asString()
            val token = r5[4]?.firstOrNull().asString()
            val blockVal = r5[1]?.firstOrNull().asLong() ?: 0L
            if (matchCode.isNullOrBlank()) {
                matchCode = r5[42]?.firstOrNull().asString()
                    ?: r5[42]?.firstOrNull().asLong()?.toString()
            }

            if (!token.isNullOrBlank() && !udpKey.isNullOrBlank() &&
                !matchCode.isNullOrBlank() && !serverIpPort.isNullOrBlank()
            ) {
                return MatchFoundData(
                    matchCode = matchCode,
                    serverIpPort = serverIpPort,
                    udpKey = udpKey,
                    token = token,
                    blockVal = blockVal,
                    accountId = matchAccId,
                )
            }
        }
        return null
    }

    fun parseSocialFriendUid(rawBytes: ByteArray, ownAccountId: String): Long? {
        val offsets = ArrayList<Int>()
        if (rawBytes.size >= 6) offsets.add(5)
        offsets.addAll(listOf(4, 3, 6, 2, 0))
        for (off in offsets) {
            if (off >= rawBytes.size - 2) continue
            val root = ProtoAndCrypto.decodeProtoMulti(rawBytes.copyOfRange(off, rawBytes.size))
            val f5Bytes = root[5]?.firstOrNull().asBytes() ?: continue
            val f5 = ProtoAndCrypto.decodeProtoMulti(f5Bytes)
            for (fk in listOf(1, 2, 3, 4, 6)) {
                val cand = f5[fk]?.firstOrNull().asLong()?.toString()
                    ?: f5[fk]?.firstOrNull().asString()
                if (cand != null && cand.length in 6..15 && cand.all(Char::isDigit) && cand != ownAccountId) {
                    return cand.toLongOrNull()
                }
            }
        }
        return null
    }
}
