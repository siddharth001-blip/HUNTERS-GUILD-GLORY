package com.example.bot

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

object UdpMatchRunner {
    private val FIELD_SIZES = intArrayOf(1, 2, 2, 1, 2) // 0=sendOption, 1=cmd, 2=orderId, 3=flags, 4=length
    private val AUTO_MOVE_MSG_KEYS = intArrayOf(100, 101, 102, 103, 104, 105, 106, 107, 108, 109)
    private val PING_KEYS = intArrayOf(0x66, 0x6D, 0x69, 0x6C, 0x6B, 0x6E, 0x6F, 0x70)
    private val PROC_T0_MS = System.currentTimeMillis()

    private data class DecodedUdpFrame(
        val kind: String,
        val msgKey: Int,
        val cmd: Int,
        val flags: Int,
        val sendOption: Int,
        val orderId: Int?,
        val content: ByteArray,
    )

    private class MoveState {
        val sessionStartMs = System.currentTimeMillis()

        @Volatile var slot: Long? = null
        @Volatile var serverPos: Triple<Long, Long, Long>? = null
        @Volatile var serverPhysxState: Long? = null
        @Volatile var serverVelY: Long = 0L
        @Volatile var serverUpdateSeq: Int = 0
        @Volatile var pendingAck: Int? = null
        @Volatile var rttMs: Int? = null
        val pingSent = ConcurrentHashMap<Long, Long>()

        fun onServerFrame(frame: DecodedUdpFrame) {
            if (frame.kind == "RUDP" && frame.orderId != null) {
                val oid = frame.orderId
                val cur = pendingAck
                if (cur == null || ((oid - cur) and 0xFFFF) < 0x8000) {
                    pendingAck = oid
                }
            }
            if (frame.cmd == 2001) {
                val v = ProtoAndCrypto.readAllVarints(frame.content) ?: return
                if (v.size < 16 || v[0] != 0L || v[1] != 2L) return
                slot = v[2]
                serverPos = Triple(
                    ProtoAndCrypto.zigzagDecode(v[3]),
                    ProtoAndCrypto.zigzagDecode(v[4]),
                    ProtoAndCrypto.zigzagDecode(v[5]),
                )
                serverVelY = ProtoAndCrypto.zigzagDecode(v[12])
                serverPhysxState = v[14]
                serverUpdateSeq++
            } else if (frame.cmd == 3 && frame.content.size >= 4) {
                val c = frame.content
                val counter = (c[0].toLong() and 0xFFL) or
                    ((c[1].toLong() and 0xFFL) shl 8) or
                    ((c[2].toLong() and 0xFFL) shl 16) or
                    ((c[3].toLong() and 0xFFL) shl 24)
                val sentAt = pingSent.remove(counter)
                if (sentAt != null) {
                    rttMs = (System.currentTimeMillis() - sentAt).toInt().coerceIn(10, 1000)
                }
            }
        }
    }

    private fun layoutsFromMask(mask: String): Pair<IntArray, IntArray> {
        val ru = mask.trim().filter { it.isDigit() }.map { it.digitToInt() }.ifEmpty { listOf(3, 0, 1, 4, 2) }
        val nr = ru.filter { it != 2 }
        return ru.toIntArray() to nr.toIntArray()
    }

    private fun encodeHeader(
        layout: IntArray,
        so: Int,
        cmd: Int,
        oid: Int,
        flags: Int,
        length: Int,
        k: Int,
        v80: Int,
    ): ByteArray {
        val out = ByteArrayOutputStream(10)
        for (code in layout) {
            val value = when (code) {
                0 -> so
                1 -> cmd
                2 -> oid
                3 -> flags
                else -> length
            }
            if (FIELD_SIZES[code] == 1) {
                out.write((value and 0xFF) xor k)
            } else {
                val v = ((value and 0xFFFF) xor v80) and 0xFFFF
                out.write(v and 0xFF)
                out.write((v ushr 8) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    private fun buildPacket(
        msgKey: Int,
        layout: IntArray,
        so: Int,
        cmd: Int,
        oid: Int,
        flags: Int,
        content: ByteArray,
        key: ByteArray,
        encrypted: Boolean = true,
    ): ByteArray {
        val k = key[0].toInt() and 0xFF
        val v80 = ((k shl 8) or k) and 0xFFFF
        val body = if (encrypted) ProtoAndCrypto.teaCbcEncrypt(ProtoAndCrypto.oicqPad(content), key) else content
        val hdr = encodeHeader(layout, so, cmd, oid, flags, body.size, k, v80)
        val pkt = ByteArray(2 + hdr.size + body.size)
        pkt[0] = (msgKey and 0xFF).toByte()
        pkt[1] = 0
        System.arraycopy(hdr, 0, pkt, 2, hdr.size)
        System.arraycopy(body, 0, pkt, 2 + hdr.size, body.size)
        pkt[1] = (ProtoAndCrypto.crc7Buff(pkt.copyOfRange(2, pkt.size)) and 0x7F).toByte()
        return pkt
    }

    private fun buildHelloPacket(tag: String, key: ByteArray, mask: String): ByteArray {
        val data = tag.toByteArray(Charsets.UTF_8)
        val content = ByteArray(29)
        content[0] = 0x10
        System.arraycopy(data, 0, content, 4, minOf(data.size, 25))
        val (ru, _) = layoutsFromMask(mask)
        val k = key[0].toInt() and 0xFF
        val v80 = ((k shl 8) or k) and 0xFFFF
        val encBody = ProtoAndCrypto.teaCbcEncrypt(ProtoAndCrypto.oicqPad(content), key)
        val hdr = encodeHeader(ru, 1, 1, 0, 1, encBody.size, k, v80)
        val pkt = ByteArray(2 + hdr.size + encBody.size)
        pkt[0] = 0x63
        pkt[1] = 0x00
        System.arraycopy(hdr, 0, pkt, 2, hdr.size)
        System.arraycopy(encBody, 0, pkt, 2 + hdr.size, encBody.size)
        pkt[1] = (ProtoAndCrypto.crc7Buff(pkt.copyOfRange(2, pkt.size)) and 0x7F).toByte()
        return pkt
    }

    private fun buildMatchStartupPackets(
        match: MatchFoundData,
        region: String,
        clientVersion: String,
        accessToken: String,
    ): Pair<ByteArray, ByteArray> {
        val token = match.token.trim()
        val udpKey = ProtoAndCrypto.hexToBytes(match.udpKey)
        val (ru, _) = layoutsFromMask(match.matchCode)
        val thunderJwt = if (token.length > 660) token.substring(0, 660) else token
        val sharmaJwt = if (token.length > 660) token.substring(660) else ""
        val eth = thunderJwt.toByteArray(Charsets.UTF_8)
        val esh = sharmaJwt.toByteArray(Charsets.UTF_8)
        val garena420 = ProtoAndCrypto.hasSsanZig(eth.size.toLong()) + eth

        val reg = region.uppercase(Locale.US).ifBlank { "BD" }.toByteArray(Charsets.UTF_8)
        val ticks = ((System.currentTimeMillis() - Random.nextLong(25_000, 90_000)) * 10_000L) + 621355968000000000L
        val csoversea = ProtoAndCrypto.hexToBytes(
            "ca0163736f7665727365612e7374726f6e67686f6c642e66726565666972656d6f62696c652e636f6d" +
                "3b302e302e302e303b33342e3132362e37362e34353b33342e38372e3137372e31343b33342e38372e" +
                "3137302e3233303b33352e3138352e3138332e35370000000000000100000000000000000000000001" +
                "00000000000100000000030200",
        ) + ProtoAndCrypto.hasSsanZig(ticks) + byteArrayOf(0x02, 0x00)

        val mid = ByteArrayOutputStream()
        mid.write(ProtoAndCrypto.hexToBytes("0000000001010101030101"))
        mid.write(ProtoAndCrypto.hasSsanZig(reg.size.toLong()))
        mid.write(reg)
        mid.write(ProtoAndCrypto.hexToBytes("0001030001000004"))
        val cvBytes = clientVersion.toByteArray(Charsets.UTF_8)
        mid.write(ProtoAndCrypto.hasSsanZig(cvBytes.size.toLong()))
        mid.write(cvBytes)
        val cvcBytes = FreeFireConstants.DEFAULT_VERSION_CODE.toByteArray(Charsets.UTF_8)
        mid.write(ProtoAndCrypto.hasSsanZig(cvcBytes.size.toLong()))
        mid.write(cvcBytes)
        mid.write(csoversea)
        val cleanIp = match.serverIpPort.substringBefore(":").ifBlank { "0.0.0.0" }.toByteArray(Charsets.UTF_8)
        mid.write(ProtoAndCrypto.hasSsanZig(cleanIp.size.toLong()))
        mid.write(cleanIp)
        if (accessToken.isNotBlank()) {
            val accBytes = accessToken.trim().toByteArray(Charsets.UTF_8)
            mid.write(ProtoAndCrypto.hasSsanZig(accBytes.size.toLong()))
            mid.write(accBytes)
        }
        mid.write(ProtoAndCrypto.hasSsanZig(esh.size.toLong()))
        mid.write(esh)

        val accIdNum = match.accountId.toLongOrNull() ?: 0L
        val tgOut = ByteArrayOutputStream()
        tgOut.write(ProtoAndCrypto.ulebEncode(accIdNum))
        tgOut.write(ProtoAndCrypto.ulebEncode(match.blockVal))
        tgOut.write(ProtoAndCrypto.ulebEncode(1L))
        tgOut.write(ProtoAndCrypto.ulebEncode(1L)) // BR_MODE_ID = 1
        tgOut.write(ProtoAndCrypto.ulebEncode(match.blockVal))
        tgOut.write(ProtoAndCrypto.ulebEncode(1L)) // BR_MAP_ID = 1
        tgOut.write(mid.toByteArray())

        val thunderPkt = buildPacket(0x5E, ru, 2, 447, 0, 1, garena420, udpKey, encrypted = true)
        val sharmaPkt = buildPacket(0x5A, ru, 2, 448, 1, 1, tgOut.toByteArray(), udpKey, encrypted = true)
        return thunderPkt to sharmaPkt
    }

    private fun decodePacket(data: ByteArray, key: ByteArray, mask: String): DecodedUdpFrame? {
        if (data.size < 8) return null
        val k = key[0].toInt() and 0xFF
        val v80 = ((k shl 8) or k) and 0xFFFF
        val crcOk = (data[1].toInt() and 0x7F) == ProtoAndCrypto.crc7Buff(data.copyOfRange(2, data.size))
        val (ru, nr) = layoutsFromMask(mask)
        val candidates = ArrayList<Pair<Int, DecodedUdpFrame>>()

        for ((kind, layout) in listOf("RUDP" to ru, "nonRUDP" to nr)) {
            var off = 2
            var so = 0
            var cmd = 0
            var oid: Int? = null
            var flags = 0
            var length = 0
            var validHeader = true

            for (code in layout) {
                val sz = FIELD_SIZES[code]
                if (off + sz > data.size) {
                    validHeader = false
                    break
                }
                val valDecoded = if (sz == 1) {
                    (data[off].toInt() and 0xFF) xor k
                } else {
                    (((data[off].toInt() and 0xFF) or ((data[off + 1].toInt() and 0xFF) shl 8)) xor v80) and 0xFFFF
                }
                when (code) {
                    0 -> so = valDecoded
                    1 -> cmd = valDecoded
                    2 -> oid = valDecoded
                    3 -> flags = valDecoded
                    4 -> length = valDecoded
                }
                off += sz
            }
            if (!validHeader || flags > 7 || so > 7) continue
            val ackExt = if ((flags and 4) != 0) {
                if (off + 3 > data.size) continue
                3 + ((data[off + 2].toInt() and 0xFF) xor k)
            } else {
                0
            }
            val hdrLen = off + ackExt
            if (hdrLen + length != data.size) continue

            val body = data.copyOfRange(hdrLen, data.size)
            val content: ByteArray = if ((flags and 1) != 0) {
                if (body.size < 8 || body.size % 8 != 0) continue
                val dec = ProtoAndCrypto.teaCbcDecrypt(body, key)
                ProtoAndCrypto.oicqUnpad(dec) ?: continue
            } else {
                body
            }
            val score = (if (crcOk) 1 else 0) + 1
            candidates.add(
                score to DecodedUdpFrame(
                    kind = kind,
                    msgKey = data[0].toInt() and 0xFF,
                    cmd = cmd,
                    flags = flags,
                    sendOption = so,
                    orderId = oid,
                    content = content,
                ),
            )
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    private fun buildPlayerStateSync2001(
        keyBytes: ByteArray,
        mask: String,
        msgKey: Int,
        slot: Long,
        pos: Triple<Double, Double, Double>,
        stick: Triple<Double, Double, Double>,
        moveInput: Pair<Double, Double>,
        vel: Triple<Double, Double, Double>,
        physxState: Long,
        physxPose: Long,
        facing: Triple<Float, Float, Float>,
        netTick: Long,
        counterMs: Long,
        ackOrder: Int?,
    ): ByteArray {
        val bodyOut = ByteArrayOutputStream()
        bodyOut.write(ProtoAndCrypto.ulebEncode((5L shl 24) or slot))
        val values = doubleArrayOf(
            pos.first, pos.second, pos.third,
            stick.first, stick.second, stick.third,
            moveInput.first, moveInput.second,
            vel.first, vel.second, vel.third,
        )
        for (v in values) {
            bodyOut.write(ProtoAndCrypto.zigzagEncode(kotlin.math.round(v).toLong()))
        }
        bodyOut.write(ProtoAndCrypto.ulebEncode(physxState))
        bodyOut.write(ProtoAndCrypto.ulebEncode(physxPose))
        bodyOut.write(ProtoAndCrypto.ulebEncode(ProtoAndCrypto.floatToU32(facing.first)))
        bodyOut.write(ProtoAndCrypto.ulebEncode(ProtoAndCrypto.floatToU32(facing.second)))
        bodyOut.write(ProtoAndCrypto.ulebEncode(ProtoAndCrypto.floatToU32(facing.third)))
        bodyOut.write(byteArrayOf(0x00, 0x00))
        bodyOut.write(ProtoAndCrypto.ulebEncode(netTick))
        bodyOut.write(byteArrayOf(0x00, 0x00, 0x00))
        bodyOut.write(ProtoAndCrypto.ulebEncode(counterMs))
        val body = bodyOut.toByteArray()

        val k = keyBytes[0].toInt() and 0xFF
        val v80 = ((k shl 8) or k) and 0xFFFF
        val flags = if (ackOrder != null) 4 else 0
        val (_, nr) = layoutsFromMask(mask)
        val hdr = encodeHeader(nr, 0, 2001, 0, flags, body.size, k, v80)
        val ackBytes = if (ackOrder != null) {
            val a = ((ackOrder and 0xFFFF) xor v80) and 0xFFFF
            byteArrayOf((a and 0xFF).toByte(), ((a ushr 8) and 0xFF).toByte(), k.toByte())
        } else {
            ByteArray(0)
        }
        val pkt = ByteArray(2 + hdr.size + ackBytes.size + body.size)
        pkt[0] = (msgKey and 0xFF).toByte()
        pkt[1] = 0
        System.arraycopy(hdr, 0, pkt, 2, hdr.size)
        if (ackBytes.isNotEmpty()) System.arraycopy(ackBytes, 0, pkt, 2 + hdr.size, ackBytes.size)
        System.arraycopy(body, 0, pkt, 2 + hdr.size + ackBytes.size, body.size)
        pkt[1] = (ProtoAndCrypto.crc7Buff(pkt.copyOfRange(2, pkt.size)) and 0x7F).toByte()
        return pkt
    }

    suspend fun playMatch(
        scope: CoroutineScope,
        apiClient: GarenaApiClient,
        match: MatchFoundData,
        region: String,
        clientVersion: String,
        accessToken: String,
        matchIndex: Int,
        isPausedCheck: () -> Boolean,
        onLog: (String, LogLevel) -> Unit,
        onMatchCompleted: suspend () -> Unit,
        onMatchFinishedCleanup: suspend () -> Unit,
    ) {
        val t0 = System.currentTimeMillis()
        var socket: DatagramSocket? = null
        val stopFlag = AtomicBoolean(false)
        var completed = false
        val workerJobs = ArrayList<Job>()
        val moveState = MoveState()

        try {
            val host = match.serverIpPort.substringBefore(":")
            val port = match.serverIpPort.substringAfter(":", "10000").toIntOrNull() ?: 10000
            val resolvedIp = apiClient.resolveHost(host)
            val serverAddr = withContext(Dispatchers.IO) { InetAddress.getByName(resolvedIp) }
            val udpKeyBytes = ProtoAndCrypto.hexToBytes(match.udpKey)
            val (_, nr) = layoutsFromMask(match.matchCode)
            val (thunderPkt, sharmaPkt) = buildMatchStartupPackets(match, region, clientVersion, accessToken)

            val sock = withContext(Dispatchers.IO) {
                DatagramSocket().apply {
                    soTimeout = 1500
                    receiveBufferSize = 131_072
                    sendBufferSize = 131_072
                }
            }
            socket = sock

            suspend fun sendUdp(bytes: ByteArray) {
                withContext(Dispatchers.IO) {
                    if (!sock.isClosed) {
                        sock.send(DatagramPacket(bytes, bytes.size, serverAddr, port))
                    }
                }
            }

            val helloTag = "${match.accountId}_${(1000..9999).random()}"
            val helloPkt = buildHelloPacket(helloTag, udpKeyBytes, match.matchCode)
            sendUdp(helloPkt)
            onLog("🚀 [MATCH #$matchIndex] UDP Handshake -> ${match.serverIpPort}", LogLevel.MATCH)

            // Keepalive ping job
            workerJobs += scope.launch(Dispatchers.IO) {
                var i = 0
                while (isActive && !stopFlag.get()) {
                    val pk = PING_KEYS[i % PING_KEYS.size]
                    val counter = ((System.currentTimeMillis() - PROC_T0_MS) + 120_000L) and 0xFFFFFFFFL
                    val body = byteArrayOf(
                        (counter and 0xFF).toByte(),
                        ((counter ushr 8) and 0xFF).toByte(),
                        ((counter ushr 16) and 0xFF).toByte(),
                        ((counter ushr 24) and 0xFF).toByte(),
                        0x00, 0x00,
                    )
                    moveState.pingSent[counter] = System.currentTimeMillis()
                    try {
                        sendUdp(buildPacket(pk, nr, 0, 3, 0, 0, body, udpKeyBytes, encrypted = false))
                    } catch (_: Exception) {
                    }
                    i++
                    delay((2600L..3400L).random())
                }
            }

            fun startMovementAndTickWorkers() {
                // Phase tick 2000 worker
                workerJobs += scope.launch(Dispatchers.IO) {
                    var tickVal = 60L
                    var prevPhysx: Long? = null
                    while (isActive && !stopFlag.get()) {
                        if (moveState.slot != null) {
                            val curPx = moveState.serverPhysxState
                            if (prevPhysx != null && prevPhysx != curPx && (curPx == 3L || curPx == 4L)) {
                                tickVal = 60L
                            }
                            prevPhysx = curPx
                            tickVal += 60L
                            val body = ProtoAndCrypto.ulebEncode(tickVal)
                            val ackOrd = moveState.pendingAck
                            if (ackOrd != null) moveState.pendingAck = null
                            val flags = if (ackOrd != null) 4 else 0
                            val k = udpKeyBytes[0].toInt() and 0xFF
                            val v80 = ((k shl 8) or k) and 0xFFFF
                            val hdr = encodeHeader(nr, 0, 2000, 0, flags, body.size, k, v80)
                            val ackBytes = if (ackOrd != null) {
                                val a = ((ackOrd and 0xFFFF) xor v80) and 0xFFFF
                                byteArrayOf((a and 0xFF).toByte(), ((a ushr 8) and 0xFF).toByte(), k.toByte())
                            } else {
                                ByteArray(0)
                            }
                            val pkt = ByteArray(2 + hdr.size + ackBytes.size + body.size)
                            pkt[0] = AUTO_MOVE_MSG_KEYS.random().toByte()
                            pkt[1] = 0
                            System.arraycopy(hdr, 0, pkt, 2, hdr.size)
                            if (ackBytes.isNotEmpty()) System.arraycopy(ackBytes, 0, pkt, 2 + hdr.size, ackBytes.size)
                            System.arraycopy(body, 0, pkt, 2 + hdr.size + ackBytes.size, body.size)
                            pkt[1] = (ProtoAndCrypto.crc7Buff(pkt.copyOfRange(2, pkt.size)) and 0x7F).toByte()
                            try {
                                sendUdp(pkt)
                            } catch (_: Exception) {
                            }
                        }
                        delay((1600L..2100L).random())
                    }
                }

                // Auto move 2001 loop
                workerJobs += scope.launch(Dispatchers.IO) {
                    while (isActive && !stopFlag.get() && (moveState.slot == null || moveState.serverPos == null)) {
                        delay(150)
                    }
                    val sp = moveState.serverPos ?: return@launch
                    var posX = sp.first.toDouble()
                    var posY = sp.second.toDouble()
                    var posZ = sp.third.toDouble()
                    var anchorX = posX
                    var anchorZ = posZ
                    var seenSeq = moveState.serverUpdateSeq
                    var heading = Random.nextDouble(-Math.PI, Math.PI)
                    var targetX: Double? = null
                    var targetZ: Double? = null
                    var targetSetAt = 0L
                    var lastSendMs = System.currentTimeMillis()

                    while (isActive && !stopFlag.get()) {
                        val now = System.currentTimeMillis()
                        val dtMs = (now - lastSendMs).coerceAtLeast(10L).toDouble()
                        lastSendMs = now

                        val curServerPos = moveState.serverPos
                        if (moveState.serverUpdateSeq != seenSeq && curServerPos != null) {
                            seenSeq = moveState.serverUpdateSeq
                            val sx = curServerPos.first.toDouble()
                            val sy = curServerPos.second.toDouble()
                            val sz = curServerPos.third.toDouble()
                            if ((moveState.serverPhysxState ?: 0L) != 0L ||
                                hypot(sx - posX, sz - posZ) > 800.0 ||
                                kotlin.math.abs(sy - posY) > 300.0
                            ) {
                                posX = sx
                                posY = sy
                                posZ = sz
                                if ((moveState.serverPhysxState ?: 0L) == 0L) {
                                    anchorX = sx
                                    anchorZ = sz
                                }
                            }
                        }

                        val pxState = moveState.serverPhysxState ?: 0L
                        var ux = sin(heading)
                        var uz = cos(heading)
                        var stick = Triple(ux * 100.0, 0.0, uz * 100.0)
                        val moveInput: Pair<Double, Double>
                        val vel: Triple<Double, Double, Double>
                        val pose: Long

                        if (pxState != 0L) {
                            moveInput = if (pxState == 2L || pxState == 4L) -71.0 to 71.0 else 0.0 to 0.0
                            vel = Triple(0.0, moveState.serverVelY.toDouble(), 0.0)
                            pose = if (pxState == 4L) 5L else 0L
                            heading += Random.nextDouble(-0.08, 0.08)
                        } else {
                            if (targetX == null || (now - targetSetAt) > 8000L) {
                                val ang = Random.nextDouble(-Math.PI, Math.PI)
                                val dist = Random.nextDouble(400.0, 2500.0)
                                targetX = anchorX + sin(ang) * dist
                                targetZ = anchorZ + cos(ang) * dist
                                targetSetAt = now
                            }
                            val dx = (targetX ?: posX) - posX
                            val dz = (targetZ ?: posZ) - posZ
                            if (hypot(dx, dz) < 120.0) {
                                targetX = null
                                targetZ = null
                                moveInput = 0.0 to 0.0
                                vel = Triple(0.0, 0.0, 0.0)
                                pose = 0L
                            } else {
                                val want = atan2(dx, dz)
                                val diff = ((want - heading + Math.PI) % (2.0 * Math.PI)) - Math.PI
                                val maxTurn = Math.toRadians(18.0)
                                heading += diff.coerceIn(-maxTurn, maxTurn)
                                ux = sin(heading)
                                uz = cos(heading)
                                stick = Triple(ux * 100.0, 0.0, uz * 100.0)
                                moveInput = stick.first to stick.third
                                val speed = 450.0 * Random.nextDouble(0.85, 1.05)
                                val step = speed * dtMs / 100.0
                                vel = Triple(ux * speed, 0.0, uz * speed)
                                pose = 2L
                                posX += ux * step
                                posZ += uz * step
                            }
                        }

                        val facing = Triple(sin(heading).toFloat(), 0f, cos(heading).toFloat())
                        val rtt = (moveState.rttMs ?: 45).coerceIn(10, 1000).toLong()
                        val ack = moveState.pendingAck
                        if (ack != null) moveState.pendingAck = null

                        val slotId = moveState.slot ?: 0L
                        val pkt = buildPlayerStateSync2001(
                            keyBytes = udpKeyBytes,
                            mask = match.matchCode,
                            msgKey = AUTO_MOVE_MSG_KEYS.random(),
                            slot = slotId,
                            pos = Triple(posX, posY, posZ),
                            stick = stick,
                            moveInput = moveInput,
                            vel = vel,
                            physxState = pxState,
                            physxPose = pose,
                            facing = facing,
                            netTick = rtt,
                            counterMs = now - moveState.sessionStartMs,
                            ackOrder = ack,
                        )
                        try {
                            sendUdp(pkt)
                        } catch (_: Exception) {
                        }
                        delay((130L..195L).random())
                    }
                }
            }

            var ackState = "waiting_for_hello_reply"
            var thunderSent = false
            var joinMatchRcv = false
            var workersStarted = false
            var lastActivityMs = System.currentTimeMillis()
            val recvBuf = ByteArray(65_535)

            suspend fun sendStartup() {
                if (thunderSent) return
                thunderSent = true
                sendUdp(thunderPkt)
                delay(100)
                sendUdp(buildPacket(0x68, nr, 0, 2, 0, 1, byteArrayOf(0x01, 0x00), udpKeyBytes, encrypted = true))
                delay(180)
                sendUdp(sharmaPkt)
                ackState = "thunder_sharma_sent"
                onLog("⚔️ [MATCH #$matchIndex] Startup delivered — live in BR match", LogLevel.MATCH)
                if (!workersStarted) {
                    workersStarted = true
                    startMovementAndTickWorkers()
                }
            }

            while (scope.isActive && !stopFlag.get() && !isPausedCheck()) {
                val now = System.currentTimeMillis()
                if (now - t0 > 1_500_000L) break // 25m safety cap

                val packet = DatagramPacket(recvBuf, recvBuf.size)
                val received = withContext(Dispatchers.IO) {
                    try {
                        sock.receive(packet)
                        recvBuf.copyOfRange(0, packet.length)
                    } catch (_: SocketTimeoutException) {
                        null
                    }
                }

                if (received != null) {
                    lastActivityMs = System.currentTimeMillis()
                    val frame = decodePacket(received, udpKeyBytes, match.matchCode)
                    if (frame != null) {
                        moveState.onServerFrame(frame)
                        if (frame.cmd == 103 || frame.cmd == 107) {
                            onLog("🏆 [MATCH #$matchIndex] Match END cmd=${frame.cmd} — Glory +1!", LogLevel.GLORY)
                            completed = true
                            break
                        }
                        if (frame.cmd == 101) {
                            sendUdp(buildPacket(0x68, nr, 0, 2, 0, 1, byteArrayOf(0x01, 0x00), udpKeyBytes))
                            continue
                        }
                        when (frame.cmd) {
                            1 -> { // UDP_HELLO
                                if (ackState == "waiting_for_hello_reply") {
                                    sendUdp(buildPacket(0x68, nr, 0, 2, 0, 1, byteArrayOf(0x01, 0x00), udpKeyBytes))
                                    ackState = "ack_sent_waiting"
                                }
                            }
                            2 -> { // UDP_ACK
                                when (ackState) {
                                    "waiting_for_hello_reply" -> {
                                        sendUdp(buildPacket(0x68, nr, 0, 2, 0, 1, byteArrayOf(0x01, 0x00), udpKeyBytes))
                                        ackState = "ready_to_send_thunder"
                                    }
                                    "ack_sent_waiting" -> {
                                        ackState = "ready_to_send_thunder"
                                    }
                                    else -> {
                                        val content = if (frame.content.isNotEmpty()) frame.content else byteArrayOf(0x01, 0x00)
                                        sendUdp(buildPacket(0x68, nr, 0, 2, 0, 1, content, udpKeyBytes))
                                    }
                                }
                            }
                            3 -> { // UDP_PING
                                val counter = if (frame.content.size >= 4) {
                                    frame.content.copyOfRange(0, 4)
                                } else {
                                    frame.content
                                }
                                sendUdp(buildPacket(0x6D, nr, 0, 3, 0, 0, counter + byteArrayOf(0, 0, 0), udpKeyBytes, encrypted = false))
                            }
                            100 -> { // RUDP_JOIN_MATCH
                                if (!joinMatchRcv) {
                                    sendUdp(buildPacket(0x68, nr, 0, 2, 0, 1, byteArrayOf(0x02, 0x00), udpKeyBytes))
                                    joinMatchRcv = true
                                }
                            }
                        }
                    }
                    if (ackState == "ready_to_send_thunder" && !thunderSent) {
                        sendStartup()
                    }
                } else {
                    if (ackState == "ready_to_send_thunder" && !thunderSent) {
                        sendStartup()
                    } else if (ackState == "waiting_for_hello_reply") {
                        if (now - lastActivityMs > 5000L) {
                            sendUdp(buildHelloPacket(helloTag, udpKeyBytes, match.matchCode))
                            lastActivityMs = now
                        }
                        if (now - t0 > 25_000L) {
                            onLog("⏱️ [MATCH #$matchIndex] UDP handshake timeout", LogLevel.WARNING)
                            break
                        }
                    } else if (ackState == "thunder_sharma_sent") {
                        if (now - lastActivityMs > 120_000L) {
                            onLog("🏆 [MATCH #$matchIndex] Finished naturally (UDP idle) — Glory +1!", LogLevel.GLORY)
                            completed = true
                            break
                        }
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            onLog("❌ [MATCH #$matchIndex] UDP error: ${e.message}", LogLevel.ERROR)
        } finally {
            stopFlag.set(true)
            workerJobs.forEach { it.cancel() }
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            if (completed) {
                onMatchCompleted()
            }
            onMatchFinishedCleanup()
        }
    }
}
