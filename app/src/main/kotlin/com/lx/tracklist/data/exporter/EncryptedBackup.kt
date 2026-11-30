package com.lx.tracklist.data.exporter

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * On-disk form of a backup encrypted with a profile passkey, as read back. [EncryptedBackup.encrypt] writes
 * `format` first so [EncryptedBackup.isEncryptedBackup] can recognise the file from its first few bytes.
 */
data class EncryptedBackupEnvelope(
    val format: String? = null,
    val formatVersion: Int? = null,
    val app: String? = null,
    val profileName: String? = null,
    val exportedAt: Long? = null,
    val kdf: String? = null,
    val kdfIterations: Int? = null,
    val salt: String? = null,
    val cipher: String? = null,
    val iv: String? = null,
    val compression: String? = null,
    val payload: String? = null
)

class WrongPasskeyException : Exception("Incorrect passkey for this backup")

/**
 * Encrypts backup JSON with a profile passkey: PBKDF2-HMAC-SHA256 derives an AES-256 key, the JSON is
 * gzipped and sealed with AES-GCM, and everything is stored in a small JSON envelope.
 *
 * Passkeys are 4-digit PINs, so this keeps a backup unreadable to anyone who simply opens the file; it
 * cannot stop someone who tries all 10,000 PINs offline. The slow key derivation only raises that cost.
 */
object EncryptedBackup {

    const val FORMAT = "lx-encrypted-backup"
    const val FORMAT_VERSION = 1
    const val DEFAULT_ITERATIONS = 600_000
    internal const val MAX_ITERATIONS = 5_000_000

    private const val APP_NAME = "LX Track List"
    private const val KDF = "PBKDF2WithHmacSHA256"
    private const val CIPHER_NAME = "AES-256-GCM"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val COMPRESSION_GZIP = "gzip"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val HEAD_PROBE_BYTES = 512

    // No HTML escaping, so Base64 padding is written as "=" rather than "=".
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    private val random = SecureRandom()

    fun encrypt(
        plainJson: String,
        passkey: String,
        profileName: String?,
        exportedAt: Long = System.currentTimeMillis(),
        iterations: Int = DEFAULT_ITERATIONS
    ): String {
        require(passkey.isNotEmpty()) { "Passkey must not be empty" }
        require(iterations in 1..MAX_ITERATIONS) { "Unsupported iteration count: $iterations" }

        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(passkey, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        val sealed = cipher.doFinal(gzip(plainJson.toByteArray(Charsets.UTF_8)))

        val encoder = Base64.getEncoder()
        // Built field by field: reflection-based serialization orders fields alphabetically on Android,
        // and "format" must come first for isEncryptedBackup's head check.
        val envelope = JsonObject().apply {
            addProperty("format", FORMAT)
            addProperty("formatVersion", FORMAT_VERSION)
            addProperty("app", APP_NAME)
            profileName?.let { addProperty("profileName", it) }
            addProperty("exportedAt", exportedAt)
            addProperty("kdf", KDF)
            addProperty("kdfIterations", iterations)
            addProperty("salt", encoder.encodeToString(salt))
            addProperty("cipher", CIPHER_NAME)
            addProperty("iv", encoder.encodeToString(iv))
            addProperty("compression", COMPRESSION_GZIP)
            addProperty("payload", encoder.encodeToString(sealed))
        }
        return gson.toJson(envelope)
    }

    /** True when [bytes] hold an encrypted LX backup envelope. Only files whose head names the format are parsed. */
    fun isEncryptedBackup(bytes: ByteArray): Boolean {
        if (!headNamesFormat(bytes)) return false
        return readEnvelope(bytes) != null
    }

    fun readEnvelope(bytes: ByteArray): EncryptedBackupEnvelope? {
        if (!headNamesFormat(bytes)) return null
        val envelope = runCatching {
            gson.fromJson(bytes.toString(Charsets.UTF_8).trimStart('﻿'), EncryptedBackupEnvelope::class.java)
        }.getOrNull() ?: return null
        if (envelope.format != FORMAT) return null
        if (envelope.payload.isNullOrBlank() || envelope.salt.isNullOrBlank() || envelope.iv.isNullOrBlank()) return null
        return envelope
    }

    /**
     * Returns the plain backup JSON. Throws [WrongPasskeyException] when [passkey] does not open the backup
     * and [IllegalArgumentException] when the envelope is damaged or from a newer, unsupported format.
     */
    fun decrypt(envelope: EncryptedBackupEnvelope, passkey: String): String {
        require(envelope.format == FORMAT) { "Not an encrypted LX Track List backup" }
        require((envelope.formatVersion ?: 0) <= FORMAT_VERSION) {
            "This backup was made by a newer version of LX Track List"
        }
        require(envelope.kdf == null || envelope.kdf == KDF) { "Unsupported key derivation: ${envelope.kdf}" }
        require(envelope.cipher == null || envelope.cipher == CIPHER_NAME) { "Unsupported cipher: ${envelope.cipher}" }
        val iterations = envelope.kdfIterations
        require(iterations != null && iterations in 1..MAX_ITERATIONS) { "Damaged backup: bad key settings" }

        val decoder = Base64.getDecoder()
        val salt = decodeOrThrow(decoder, envelope.salt)
        val iv = decodeOrThrow(decoder, envelope.iv)
        val sealed = decodeOrThrow(decoder, envelope.payload)

        val opened = try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(passkey, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.doFinal(sealed)
        } catch (_: BadPaddingException) {
            // AEADBadTagException (wrong key or altered data) is a BadPaddingException.
            throw WrongPasskeyException()
        } catch (e: GeneralSecurityException) {
            throw IllegalArgumentException("Damaged backup: ${e.message ?: "cannot decrypt"}", e)
        }

        val plainBytes = when (envelope.compression) {
            null, "", "none" -> opened
            COMPRESSION_GZIP -> gunzip(opened)
            else -> throw IllegalArgumentException("Unsupported compression: ${envelope.compression}")
        }
        return plainBytes.toString(Charsets.UTF_8)
    }

    private fun headNamesFormat(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val head = bytes.decodeToString(0, minOf(bytes.size, HEAD_PROBE_BYTES))
            .trimStart('﻿', ' ', '\t', '\r', '\n')
        return head.startsWith("{") && head.contains("\"format\"") && head.contains(FORMAT)
    }

    private fun deriveKey(passkey: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passkey.toCharArray(), salt, iterations, KEY_BITS)
        try {
            val keyBytes = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
            return SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun decodeOrThrow(decoder: Base64.Decoder, value: String?): ByteArray {
        if (value.isNullOrBlank()) throw IllegalArgumentException("Damaged backup: missing data")
        return try {
            decoder.decode(value.trim())
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Damaged backup: invalid encoding", e)
        }
    }

    private fun gzip(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(bytes) }
        return out.toByteArray()
    }

    private fun gunzip(bytes: ByteArray): ByteArray = try {
        GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
    } catch (e: java.io.IOException) {
        throw IllegalArgumentException("Damaged backup: ${e.message ?: "cannot decompress"}", e)
    }
}
