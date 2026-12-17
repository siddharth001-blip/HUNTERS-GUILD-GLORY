package com.example.bot

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

sealed interface ProtoVal {
    data class Varint(val value: Long) : ProtoVal
    data class Bytes(val value: ByteArray) : ProtoVal
}

object ProtoAndCrypto {
    private const val TEA_DELTA = 0x9E3779B9L
    private const val TEA_ROUNDS = 16
    private const val MASK_32 = 0xFFFFFFFFL

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.isEmpty()) return ByteArray(0)
        val even = if (clean.length % 2 != 0) "0$clean" else clean
        val out = ByteArray(even.length / 2)
        for (i in out.indices) {
            val idx = i * 2
            out[i] = even.substring(idx, idx + 2).toInt(16).toByte()
        }
        return out
    }

    fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v < 16) sb.append('0')
            sb.append(v.toString(16))
        }
        return sb.toString()
    }

    fun encodeVarint(value: Long): ByteArray {
        if (value < 0L) return ByteArray(0)
        val out = ByteArrayOutputStream(10)
        var v = value
        while (true) {
            val b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v != 0L) {
                out.write(b or 0x80)
            } else {
                out.write(b)
                break
            }
        }
        return out.toByteArray()
    }

    fun encodeVarint(value: Int): ByteArray = encodeVarint(value.toLong())

    fun ulebEncode(value: Long): ByteArray {
        val out = ByteArrayOutputStream(10)
        var v = value
        while (true) {
            val b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v != 0L) {
                out.write(b or 0x80)
            } else {
                out.write(b)
                break
            }
        }
        return out.toByteArray()
    }

    fun hasSsanZig(n: Long): ByteArray {
        var z = n shl 1
        val out = ByteArrayOutputStream(10)
        while ((z and 0x7FL.inv()) != 0L) {
            out.write(((z and 0x7FL).toInt()) or 0x80)
            z = z ushr 7
        }
        out.write((z and 0x7FL).toInt())
        return out.toByteArray()
    }

    fun zigzagEncode(n: Long): ByteArray {
        val z = (n shl 1) xor (n shr 63)
        return ulebEncode(z)
    }

    fun zigzagDecode(n: Long): Long = (n ushr 1) xor -(n and 1L)

    fun floatToU32(f: Float): Long {
        return java.lang.Float.floatToRawIntBits(f + 0.0f).toLong() and 0xFFFFFFFFL
    }

    fun decodeVarint(data: ByteArray, startOffset: Int): Pair<Long?, Int> {
        var offset = startOffset
        var result = 0L
        var shift = 0
        while (offset < data.size) {
            val b = data[offset].toInt() and 0xFF
            offset++
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) {
                return result to offset
            }
            shift += 7
            if (shift > 64) {
                return null to offset
            }
        }
        return null to offset
    }

    fun readAllVarints(buf: ByteArray): List<Long>? {
        val out = ArrayList<Long>()
        var off = 0
        while (off < buf.size) {
            val (v, next) = decodeVarint(buf, off)
            if (v == null) return null
            out.add(v)
            off = next
        }
        return out
    }

    @Suppress("UNCHECKED_CAST")
    fun createProto(fields: Map<Int, Any?>): ByteArray {
        val out = ByteArrayOutputStream()
        for (fn in fields.keys.sorted()) {
            val value = fields[fn] ?: continue
            writeProtoField(out, fn, value)
        }
        return out.toByteArray()
    }

    @Suppress("UNCHECKED_CAST")
    private fun writeProtoField(out: ByteArrayOutputStream, fn: Int, value: Any) {
        when (value) {
            is Boolean -> {
                out.write(encodeVarint(((fn shl 3) or 0).toLong()))
                out.write(encodeVarint(if (value) 1L else 0L))
            }
            is Int -> {
                out.write(encodeVarint(((fn shl 3) or 0).toLong()))
                out.write(encodeVarint(value.toLong()))
            }
            is Long -> {
                out.write(encodeVarint(((fn shl 3) or 0).toLong()))
                out.write(encodeVarint(value))
            }
            is String -> {
                val enc = value.toByteArray(Charsets.UTF_8)
                out.write(encodeVarint(((fn shl 3) or 2).toLong()))
                out.write(encodeVarint(enc.size.toLong()))
                out.write(enc)
            }
            is ByteArray -> {
                out.write(encodeVarint(((fn shl 3) or 2).toLong()))
                out.write(encodeVarint(value.size.toLong()))
                out.write(value)
            }
            is Map<*, *> -> {
                val sub = createProto(value as Map<Int, Any?>)
                out.write(encodeVarint(((fn shl 3) or 2).toLong()))
                out.write(encodeVarint(sub.size.toLong()))
                out.write(sub)
            }
            is List<*> -> {
                for (item in value) {
                    if (item != null) writeProtoField(out, fn, item)
                }
            }
        }
    }

    fun decodeProtoMulti(data: ByteArray): Map<Int, List<ProtoVal>> {
        val out = LinkedHashMap<Int, MutableList<ProtoVal>>()
        var offset = 0
        while (offset < data.size) {
            val (tag, afterTag) = decodeVarint(data, offset)
            if (tag == null || tag <= 0L) break
            offset = afterTag
            val wireType = (tag and 0x07L).toInt()
            val fieldNum = (tag ushr 3).toInt()
            if (fieldNum <= 0) break
            when (wireType) {
                0 -> {
                    val (v, next) = decodeVarint(data, offset)
                    if (v == null) return out
                    offset = next
                    out.getOrPut(fieldNum) { ArrayList() }.add(ProtoVal.Varint(v))
                }
                1 -> {
                    if (offset + 8 > data.size) return out
                    out.getOrPut(fieldNum) { ArrayList() }
                        .add(ProtoVal.Bytes(data.copyOfRange(offset, offset + 8)))
                    offset += 8
                }
                2 -> {
                    val (lenLong, afterLen) = decodeVarint(data, offset)
                    if (lenLong == null || lenLong < 0 || afterLen + lenLong > data.size) return out
                    val len = lenLong.toInt()
                    val slice = data.copyOfRange(afterLen, afterLen + len)
                    offset = afterLen + len
                    out.getOrPut(fieldNum) { ArrayList() }.add(ProtoVal.Bytes(slice))
                }
                5 -> {
                    if (offset + 4 > data.size) return out
                    out.getOrPut(fieldNum) { ArrayList() }
                        .add(ProtoVal.Bytes(data.copyOfRange(offset, offset + 4)))
                    offset += 4
                }
                else -> return out
            }
        }
        return out
    }

    fun ProtoVal?.asLong(): Long? = (this as? ProtoVal.Varint)?.value
    fun ProtoVal?.asBytes(): ByteArray? = (this as? ProtoVal.Bytes)?.value
    fun ProtoVal?.asString(): String? {
        val b = (this as? ProtoVal.Bytes)?.value ?: return null
        return try {
            val s = b.toString(Charsets.UTF_8)
            if (s.toByteArray(Charsets.UTF_8).contentEquals(b)) s else null
        } catch (_: Exception) {
            null
        }
    }

    fun aesCbcEncrypt(
        plain: ByteArray,
        key: ByteArray = FreeFireConstants.AES_KEY,
        iv: ByteArray = FreeFireConstants.AES_IV,
    ): ByteArray {
        val safeKey = if (key.size == 16) key else FreeFireConstants.AES_KEY
        val safeIv = if (iv.size == 16) iv else FreeFireConstants.AES_IV
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(safeKey, "AES"), IvParameterSpec(safeIv))
        return cipher.doFinal(plain)
    }

    fun hmacSha256Hex(secret: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return bytesToHex(mac.doFinal(data.toByteArray(Charsets.UTF_8)))
    }

    private fun teaEnc(v0In: Long, v1In: Long, k0: Long, k1: Long, k2: Long, k3: Long): Pair<Long, Long> {
        var v0 = v0In and MASK_32
        var v1 = v1In and MASK_32
        var s = 0L
        for (i in 0 until TEA_ROUNDS) {
            s = (s + TEA_DELTA) and MASK_32
            val a0 = (((v1 shl 4) and MASK_32) + k0) and MASK_32
            val b0 = (v1 + s) and MASK_32
            val c0 = ((v1 ushr 5) + k1) and MASK_32
            v0 = (v0 + (a0 xor b0 xor c0)) and MASK_32

            val a1 = (((v0 shl 4) and MASK_32) + k2) and MASK_32
            val b1 = (v0 + s) and MASK_32
            val c1 = ((v0 ushr 5) + k3) and MASK_32
            v1 = (v1 + (a1 xor b1 xor c1)) and MASK_32
        }
        return v0 to v1
    }

    private fun teaDec(v0In: Long, v1In: Long, k0: Long, k1: Long, k2: Long, k3: Long): Pair<Long, Long> {
        var v0 = v0In and MASK_32
        var v1 = v1In and MASK_32
        var s = (TEA_DELTA * TEA_ROUNDS) and MASK_32
        for (i in 0 until TEA_ROUNDS) {
            val a1 = (((v0 shl 4) and MASK_32) + k2) and MASK_32
            val b1 = (v0 + s) and MASK_32
            val c1 = ((v0 ushr 5) + k3) and MASK_32
            v1 = (v1 - (a1 xor b1 xor c1)) and MASK_32

            val a0 = (((v1 shl 4) and MASK_32) + k0) and MASK_32
            val b0 = (v1 + s) and MASK_32
            val c0 = ((v1 ushr 5) + k1) and MASK_32
            v0 = (v0 - (a0 xor b0 xor c0)) and MASK_32

            s = (s - TEA_DELTA) and MASK_32
        }
        return v0 to v1
    }

    private fun readU32LE(buf: ByteArray, offset: Int): Long {
        return (buf[offset].toLong() and 0xFFL) or
            ((buf[offset + 1].toLong() and 0xFFL) shl 8) or
            ((buf[offset + 2].toLong() and 0xFFL) shl 16) or
            ((buf[offset + 3].toLong() and 0xFFL) shl 24)
    }

    private fun writeU32LE(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = (value and 0xFFL).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFFL).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFFL).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFFL).toByte()
    }

    fun teaCbcEncrypt(padded: ByteArray, keyBytes: ByteArray): ByteArray {
        val k0 = readU32LE(keyBytes, 0)
        val k1 = readU32LE(keyBytes, 4)
        val k2 = readU32LE(keyBytes, 8)
        val k3 = readU32LE(keyBytes, 12)
        val out = ByteArray(padded.size)
        val pc = ByteArray(8)
        val pi = ByteArray(8)
        val x = ByteArray(8)
        val enc = ByteArray(8)
        var i = 0
        while (i < padded.size) {
            for (j in 0 until 8) {
                x[j] = (padded[i + j].toInt() xor pc[j].toInt()).toByte()
            }
            val (e0, e1) = teaEnc(readU32LE(x, 0), readU32LE(x, 4), k0, k1, k2, k3)
            writeU32LE(enc, 0, e0)
            writeU32LE(enc, 4, e1)
            for (j in 0 until 8) {
                out[i + j] = (enc[j].toInt() xor pi[j].toInt()).toByte()
                pc[j] = out[i + j]
                pi[j] = x[j]
            }
            i += 8
        }
        return out
    }

    fun teaCbcDecrypt(body: ByteArray, keyBytes: ByteArray): ByteArray {
        val k0 = readU32LE(keyBytes, 0)
        val k1 = readU32LE(keyBytes, 4)
        val k2 = readU32LE(keyBytes, 8)
        val k3 = readU32LE(keyBytes, 12)
        val out = ByteArray(body.size)
        val pi = ByteArray(8)
        val pc = ByteArray(8)
        val x = ByteArray(8)
        val dec = ByteArray(8)
        var i = 0
        while (i < body.size) {
            for (j in 0 until 8) {
                x[j] = (body[i + j].toInt() xor pi[j].toInt()).toByte()
            }
            val (d0, d1) = teaDec(readU32LE(x, 0), readU32LE(x, 4), k0, k1, k2, k3)
            writeU32LE(dec, 0, d0)
            writeU32LE(dec, 4, d1)
            for (j in 0 until 8) {
                out[i + j] = (dec[j].toInt() xor pc[j].toInt()).toByte()
                pc[j] = body[i + j]
                pi[j] = dec[j]
            }
            i += 8
        }
        return out
    }

    fun oicqPad(content: ByteArray): ByteArray {
        val padLen = (8 - (content.size + 10) % 8) % 8
        val out = ByteArray(3 + padLen + content.size + 7)
        out[0] = padLen.toByte()
        System.arraycopy(content, 0, out, 3 + padLen, content.size)
        return out
    }

    fun oicqUnpad(padded: ByteArray): ByteArray? {
        if (padded.size < 8) return null
        for (i in 0 until 7) {
            if (padded[padded.size - 1 - i].toInt() != 0) return null
        }
        val padLen = padded[0].toInt() and 0x07
        val start = 3 + padLen
        val end = padded.size - 7
        return if (start <= end) padded.copyOfRange(start, end) else null
    }

    fun crc7Buff(buf: ByteArray, initialCrc: Int = 0): Int {
        var c = initialCrc and 0x7F
        val table = FreeFireConstants.CRC7_TABLE
        for (b in buf) {
            val idx = ((2 * (c and 0xFF)) xor (b.toInt() and 0xFF)) and 0xFF
            c = table[idx] and 0x7F
        }
        return c and 0x7F
    }
}
