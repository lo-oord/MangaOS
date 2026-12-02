package com.mangaos.app.data.security

import android.content.Context
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import com.mangaos.app.data.firebase.awaitResult
import com.mangaos.app.data.firebase.awaitUnit
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The account's second factor: a six-digit PIN that must be entered before the signed-in app
 * opens.
 *
 * Only a salted PBKDF2 hash of the PIN is ever stored, never the PIN itself, and it lives in
 * `users/{uid}/security/pin`, which only the owner can read or write. Five wrong entries lock
 * the prompt for a short time, and the unlock is kept in memory only, so a cold start asks again.
 *
 * This is a real gate on this installation: it keeps a person who picks up an unlocked phone out
 * of the account. It cannot revoke Firebase sessions or stop a modified client, which needs a
 * server-side verifier — the app never pretends otherwise.
 */
class AppLock(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * The account this process is unlocked for, or null. It is memory only, so a restart locks
     * again, and switching to another account cannot inherit an unlocked app.
     */
    @Volatile
    private var unlockedUid: String? = null

    fun isUnlocked(uid: String): Boolean = unlockedUid == uid

    fun markUnlocked(uid: String) {
        unlockedUid = uid
    }

    fun lockNow() {
        unlockedUid = null
    }

    private fun pinDoc(uid: String) = db.collection(COLLECTION_USERS).document(uid)
        .collection(COLLECTION_SECURITY).document(DOC_PIN)

    /** Whether this account has a PIN. A read failure is treated as "off" so a network blip never traps the reader. */
    suspend fun isEnabled(uid: String): Boolean = runCatching {
        pinDoc(uid).get().awaitResult()?.getBoolean("enabled") == true
    }.getOrDefault(false)

    suspend fun setPin(uid: String, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hash(pin, salt)
        pinDoc(uid).set(
            mapOf(
                "salt" to encode(salt),
                "hash" to encode(hash),
                "enabled" to true,
                "algorithm" to ALGORITHM,
                "iterations" to ITERATIONS,
                "updatedAt" to System.currentTimeMillis(),
            ),
        ).awaitUnit()
        clearFailures()
    }

    suspend fun removePin(uid: String) {
        pinDoc(uid).delete().awaitUnit()
        clearFailures()
    }

    suspend fun verify(uid: String, pin: String): Boolean {
        val snapshot = pinDoc(uid).get().awaitResult() ?: return false
        if (snapshot.getBoolean("enabled") != true) return true
        val salt = snapshot.getString("salt")?.let(::decode) ?: return false
        val expected = snapshot.getString("hash")?.let(::decode) ?: return false
        return MessageDigest.isEqual(expected, hash(pin, salt))
    }

    fun lockedUntil(): Long = prefs.getLong(KEY_LOCKED_UNTIL, 0L)

    fun remainingLockMillis(now: Long = System.currentTimeMillis()): Long =
        (lockedUntil() - now).coerceAtLeast(0L)

    /** Records a wrong entry and returns the lock time still in force (0 when there is none). */
    fun registerFailure(now: Long = System.currentTimeMillis()): Long {
        val attempts = prefs.getInt(KEY_ATTEMPTS, 0) + 1
        if (attempts >= MAX_ATTEMPTS) {
            prefs.edit()
                .putInt(KEY_ATTEMPTS, 0)
                .putLong(KEY_LOCKED_UNTIL, now + LOCK_MILLIS)
                .apply()
            return LOCK_MILLIS
        }
        prefs.edit().putInt(KEY_ATTEMPTS, attempts).apply()
        return 0L
    }

    fun clearFailures() {
        prefs.edit().remove(KEY_ATTEMPTS).remove(KEY_LOCKED_UNTIL).apply()
    }

    fun attemptsLeft(): Int = (MAX_ATTEMPTS - prefs.getInt(KEY_ATTEMPTS, 0)).coerceAtLeast(0)

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decode(value: String): ByteArray? = runCatching {
        Base64.decode(value, Base64.NO_WRAP)
    }.getOrNull()

    companion object {
        const val PIN_LENGTH = 6
        private const val MAX_ATTEMPTS = 5
        private const val LOCK_MILLIS = 30_000L
        private const val ITERATIONS = 120_000
        private const val KEY_LENGTH = 256
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val COLLECTION_USERS = "users"
        private const val COLLECTION_SECURITY = "security"
        private const val DOC_PIN = "pin"
        private const val PREFS = "mangaos_app_lock"
        private const val KEY_ATTEMPTS = "attempts"
        private const val KEY_LOCKED_UNTIL = "locked_until"
    }
}
