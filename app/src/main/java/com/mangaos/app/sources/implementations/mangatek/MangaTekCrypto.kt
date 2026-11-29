package com.mangaos.app.sources.implementations.mangatek

import android.util.Base64
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The site reader's crypto, ported from the site's own bundle behaviour.
 *
 * Three separate things live here:
 *  - the request proof and the unlock `esid`, both plain SHA-256 over the reader's rotating seeds;
 *  - the proof-of-work the reader answers when the site asks for a challenge;
 *  - the two overlay formats: the hex blob embedded in the page (`iv:ct:tag`, fixed key) and the
 *    versioned envelope of the unlock answer (XOR keystream + AES-GCM keyed with the seeds).
 *
 * Nothing here invents a key or an algorithm: every constant and step matches what the site's
 * reader script does, so a wrong assumption fails the GCM tag instead of showing wrong text.
 */
object MangaTekCrypto {

    /** Key of the overlay blob embedded in a reader page. */
    private const val EMBEDDED_KEY =
        "ff453871399fe268588a0936b45376022d85ed0fd1292001d5102f6a30291dc1"

    fun sha256(text: String): ByteArray = sha256(text.toByteArray(Charsets.UTF_8))

    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun sha256Hex(text: String): String = sha256(text).toHex()

    fun sha256Hex(bytes: ByteArray): String = sha256(bytes).toHex()

    fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    fun String.hexToBytes(): ByteArray {
        require(length % 2 == 0) { "Invalid hex string" }
        return ByteArray(length / 2) { index -> substring(index * 2, index * 2 + 2).toInt(16).toByte() }
    }

    /** `sha256("<proofSalt>|<token>|<chapterId>")`, as the reader computes it. */
    fun proof(proofSalt: String, token: String, chapterId: Long): String =
        sha256Hex("$proofSalt|$token|$chapterId")

    /** The eight hex characters the unlock call identifies the reader with. */
    fun esid(readerSeed: String): String = sha256Hex("esid|$readerSeed").take(8)

    /**
     * Smallest base-36 counter whose `sha256("<nonce>:<counter>")` starts with [bits] zero bits.
     * The reader gives up after five million tries, so this does too.
     */
    suspend fun pow(nonce: String, bits: Int): String? {
        if (bits <= 0) return null
        for (counter in 0L until 5_000_000L) {
            if (counter % 10_000 == 0L) currentCoroutineContext().ensureActive()
            val answer = counter.toString(36)
            if (leadingZeroBits(sha256("$nonce:$answer")) >= bits) return answer
        }
        return null
    }

    /** The overlay blob embedded in a page: `ivHex:ctHex:tagHex`, AES-GCM with a fixed key. */
    fun decryptEmbedded(blob: String, keyHex: String = EMBEDDED_KEY): String {
        val parts = blob.split(":")
        require(parts.size == 3) { "Unexpected overlay format" }
        val iv = parts[0].hexToBytes()
        val ciphertext = parts[1].hexToBytes()
        val tag = parts[2].hexToBytes()
        return aesGcmDecrypt(keyHex.hexToBytes(), iv, tag, ciphertext).toString(Charsets.UTF_8)
    }

    /** The unlock answer's overlay, in whichever of the two forms the site sent. */
    fun decryptOverlay(
        readerSeed: String,
        overlay: String,
        ks: String?,
        key: String?,
        token: String,
        chapterId: Long,
    ): String? = when {
        ks != null -> decryptEnvelope(readerSeed, overlay, ks, token, chapterId)
        key != null -> decryptEmbedded(overlay, key)
        else -> null
    }

    /**
     * Version byte, then `[tagLen u16][ivLen u16][tag][ct][iv]`, the whole body XORed with a
     * SHA-256 keystream keyed by the reader seed; the payload key is the seed, version, `ks`,
     * token and chapter id.
     */
    private fun decryptEnvelope(
        readerSeed: String,
        overlay: String,
        ks: String,
        token: String,
        chapterId: Long,
    ): String {
        val bytes = Base64.decode(overlay, Base64.URL_SAFE)
        val version = bytes[0].toInt() and 0xFF
        require(version == 3) { "Unsupported overlay version $version" }

        val data = bytes.copyOfRange(1, bytes.size)
        var start = 0
        while (start < data.size) {
            val block = sha256("$readerSeed|v$version|$ks|${start / 32}")
            var offset = 0
            while (offset < block.size && start + offset < data.size) {
                data[start + offset] = (data[start + offset].toInt() xor block[offset].toInt()).toByte()
                offset++
            }
            start += 32
        }

        val tagLength = readUShortBigEndian(data, 0)
        val ivLength = readUShortBigEndian(data, 2)
        require(4 + tagLength + ivLength <= data.size) { "Truncated overlay" }
        val tag = data.copyOfRange(4, 4 + tagLength)
        val ciphertext = data.copyOfRange(4 + tagLength, data.size - ivLength)
        val iv = data.copyOfRange(data.size - ivLength, data.size)

        val key = sha256("$readerSeed|v$version|$ks|$token|$chapterId")
        return aesGcmDecrypt(key, iv, tag, ciphertext).toString(Charsets.UTF_8)
    }

    /** JCE wants the tag handed over after the ciphertext, which is what this does. */
    fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, tag: ByteArray, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(tag.size * 8, iv),
        )
        cipher.update(ciphertext)
        return cipher.doFinal(tag)
    }

    private fun readUShortBigEndian(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    private fun leadingZeroBits(bytes: ByteArray): Int {
        val index = bytes.indexOfFirst { it.toInt() != 0 }
        if (index == -1) return bytes.size * 8
        return index * 8 + Integer.numberOfLeadingZeros(bytes[index].toInt() and 0xFF) - 24
    }
}
