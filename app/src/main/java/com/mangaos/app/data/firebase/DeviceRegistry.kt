package com.mangaos.app.data.firebase

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * One signed-in app session, as the account's devices screen reads it.
 *
 * This is deliberately separate from the FCM token documents (`users/{uid}/devices/{token}`):
 * a token is how a push reaches a phone, while a session is one installation's session with a
 * stable id the device itself can watch. Revoking a session is a write to [revoked], and the
 * device holding that session watches its own document.
 */
data class DeviceSession(
    val id: String,
    val name: String? = null,
    val model: String = "",
    val manufacturer: String = "",
    val osVersion: String = "",
    val isTablet: Boolean = false,
    val lastActiveAt: Long = 0L,
    val createdAt: Long = 0L,
    val revoked: Boolean = false,
) {
    /** The custom name wins; otherwise a readable "manufacturer model" is shown. */
    val title: String
        get() = name?.takeIf { it.isNotBlank() }
            ?: listOf(manufacturer, model)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { model.ifBlank { "Android" } }
}

/**
 * Registers this installation as a session and lets the devices screen manage every session of
 * the account. The session id is generated once per install and never changes; a rename only
 * touches the display name.
 */
class DeviceRegistry(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    /** Stable per-install identity of this app's session. */
    val sessionId: String by lazy { storedSessionId() }

    private fun storedSessionId(): String {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        preferences.getString(KEY_SESSION, null)?.let { return it }
        val created = UUID.randomUUID().toString()
        preferences.edit().putString(KEY_SESSION, created).apply()
        return created
    }

    private fun sessionsRef(uid: String) =
        db.collection(COLLECTION_USERS).document(uid).collection(COLLECTION_SESSIONS)

    /** Every live session of the account, newest activity first. */
    fun sessions(uid: String): Flow<List<DeviceSession>> = callbackFlow {
        val registration = sessionsRef(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val list = snapshot?.documents.orEmpty().mapNotNull { document ->
                document.toDeviceSession()
            }.filterNot { it.revoked }.sortedByDescending { it.lastActiveAt }
            trySend(list)
        }
        awaitClose { registration.remove() }
    }

    /** This installation's own session document, watched for a remote revocation. */
    fun session(uid: String, id: String): Flow<DeviceSession?> = callbackFlow {
        val registration = sessionsRef(uid).document(id).addSnapshotListener { snapshot, _ ->
            trySend(snapshot?.takeIf { it.exists() }?.toDeviceSession())
        }
        awaitClose { registration.remove() }
    }

    /**
     * Creates the session document the first time this install signs in and refreshes its
     * activity afterwards. It never overwrites the reader's custom name.
     */
    suspend fun register(uid: String) {
        val reference = sessionsRef(uid).document(sessionId)
        val existing = reference.get().awaitResult()
        val now = System.currentTimeMillis()
        val identity = mapOf(
            "sessionId" to sessionId,
            "model" to Build.MODEL.orEmpty().ifBlank { "Android" },
            "manufacturer" to Build.MANUFACTURER.orEmpty().ifBlank { "Android" },
            "osVersion" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "isTablet" to isTablet(),
            "platform" to "android",
            "revoked" to false,
        )
        if (existing != null && existing.exists()) {
            reference.set(identity + mapOf("lastActiveAt" to now), SetOptions.merge()).awaitUnit()
        } else {
            reference.set(identity + mapOf("lastActiveAt" to now, "createdAt" to now)).awaitUnit()
        }
    }

    /** A rename changes only the label; the session id and every other field stay as they are. */
    suspend fun rename(uid: String, id: String, name: String) {
        sessionsRef(uid).document(id)
            .set(mapOf("name" to name.trim().take(MAX_NAME)), SetOptions.merge())
            .awaitUnit()
    }

    /** Marks one session revoked. The device holding it signs itself out as soon as it reads it. */
    suspend fun revoke(uid: String, id: String) {
        sessionsRef(uid).document(id)
            .set(mapOf("revoked" to true, "revokedAt" to System.currentTimeMillis()), SetOptions.merge())
            .awaitUnit()
    }

    /** Revokes every session except the one making the request. */
    suspend fun revokeOthers(uid: String) {
        val snapshot = sessionsRef(uid).get().awaitResult() ?: return
        val batch = db.batch()
        var touched = false
        snapshot.documents.forEach { document ->
            if (document.id != sessionId && document.getBoolean("revoked") != true) {
                batch.set(
                    document.reference,
                    mapOf("revoked" to true, "revokedAt" to System.currentTimeMillis()),
                    SetOptions.merge(),
                )
                touched = true
            }
        }
        if (touched) batch.commit().awaitUnit()
    }

    private fun isTablet(): Boolean {
        val configuration = context.resources.configuration
        return configuration.smallestScreenWidthDp >= TABLET_MIN_WIDTH &&
            configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK >=
            Configuration.SCREENLAYOUT_SIZE_LARGE
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toDeviceSession(): DeviceSession? {
        val id = getString("sessionId") ?: return null
        if (getString("platform") != "android") return null
        return DeviceSession(
            id = id,
            name = getString("name"),
            model = getString("model").orEmpty(),
            manufacturer = getString("manufacturer").orEmpty(),
            osVersion = getString("osVersion").orEmpty(),
            isTablet = getBoolean("isTablet") == true,
            lastActiveAt = getLong("lastActiveAt") ?: 0L,
            createdAt = getLong("createdAt") ?: 0L,
            revoked = getBoolean("revoked") == true,
        )
    }

    private companion object {
        const val COLLECTION_USERS = "users"
        const val COLLECTION_SESSIONS = "sessions"
        const val PREFS = "mangaos_device_session"
        const val KEY_SESSION = "session_id"
        const val MAX_NAME = 40
        const val TABLET_MIN_WIDTH = 600
    }
}
