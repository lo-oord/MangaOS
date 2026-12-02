package com.mangaos.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.mangaos.app.BuildConfig
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** One published release, reduced to what the update dialog needs. */
data class UpdateRelease(
    val tag: String,
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val sizeBytes: Long,
) {
    val isReady: Boolean get() = apkUrl.isNotBlank()
}

/**
 * The in-app updater.
 *
 * It reads the repository's published release for this app (`releases/latest`), picks the APK built
 * for this device's CPU, downloads it into the app's own external files directory and hands it to
 * the system installer through a FileProvider URI. Nothing is installed silently: Android always
 * shows its own confirmation, and "install unknown apps" is requested only when the reader taps
 * install, never at launch.
 */
class UpdateChecker(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val currentVersion: String = BuildConfig.VERSION_NAME
    val currentVersionCode: Int = BuildConfig.VERSION_CODE

    /** The newest release, or null when there is none, the call failed, or it is not newer. */
    suspend fun latest(): UpdateRelease? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(RELEASES_LATEST)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                parse(JSONObject(body))
            }
        }.getOrNull()
    }

    /** A release is offered only when its version is newer than the installed one. */
    fun isNewer(remote: UpdateRelease): Boolean = compareVersions(remote.version, currentVersion) > 0

    /**
     * Downloads the APK for this device. Progress is the share of bytes written, so a slow
     * connection still shows honest movement.
     */
    suspend fun download(
        release: UpdateRelease,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val directory = File(context.getExternalFilesDir(null) ?: context.cacheDir, DIRECTORY)
        if (!directory.exists()) directory.mkdirs()
        // One file per release: a retry replaces it, and the directory never grows.
        directory.listFiles()?.forEach { old -> if (old.name != release.apkName) old.delete() }
        val target = File(directory, release.apkName)
        val request = Request.Builder()
            .url(release.apkUrl)
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body ?: error("empty body")
            val total = body.contentLength().takeIf { it > 0 } ?: release.sizeBytes
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    var lastReport = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        } else if (written - lastReport > 512 * 1024) {
                            lastReport = written
                            onProgress(0f)
                        }
                    }
                    output.flush()
                }
            }
        }
        if (target.length() <= 0L) error("empty download")
        onProgress(1f)
        target
    }

    /** Android 8+ gates side-loaded installs behind a per-app permission. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(): Intent =
        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The system installer, with read access to exactly this one file. */
    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun parse(json: JSONObject): UpdateRelease? {
        val tag = json.optString("tag_name").trim()
        if (tag.isBlank() || json.optBoolean("draft") || json.optBoolean("prerelease")) return null
        val assets = json.optJSONArray("assets") ?: JSONArray()
        val apk = pickAsset(assets) ?: return null
        return UpdateRelease(
            tag = tag,
            version = tag.removePrefix("v").removePrefix("V"),
            notes = json.optString("body").trim(),
            apkUrl = apk.optString("browser_download_url"),
            apkName = apk.optString("name").ifBlank { "MangaOS-${tag.removePrefix("v")}.apk" },
            sizeBytes = apk.optLong("size"),
        )
    }

    /**
     * The asset built for this device. A release may also carry a universal APK; the ABI-specific
     * file always wins, so the reader installs the smaller, correct build.
     */
    private fun pickAsset(assets: JSONArray): JSONObject? {
        val names = (0 until assets.length()).mapNotNull { index -> assets.optJSONObject(index) }
        val supportedAbis = Build.SUPPORTED_ABIS.toList()
        for (abi in supportedAbis) {
            val match = names.firstOrNull { asset ->
                val name = asset.optString("name").lowercase()
                name.endsWith(".apk") && name.contains(abi.lowercase())
            }
            if (match != null) return match
        }
        return names.firstOrNull { asset ->
            val name = asset.optString("name").lowercase()
            name.endsWith(".apk") && (name.contains("universal") || name.contains("all"))
        }
    }

    companion object {
        const val RELEASES_LATEST = "https://api.github.com/repos/lo-oord/MangaOS/releases/latest"
        const val APK_MIME = "application/vnd.android.package-archive"
        private const val DIRECTORY = "updates"
        private const val USER_AGENT = "MangaOS-Updater"

        /**
         * A plain version comparison: `1.0.0` is newer than `0.3.0`, and a build metadata suffix
         * after `-` is ignored. Missing segments count as zero.
         */
        fun compareVersions(left: String, right: String): Int {
            fun segments(value: String): List<Int> = value
                .substringBefore('-')
                .substringBefore('+')
                .split('.')
                .map { part -> part.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val a = segments(left)
            val b = segments(right)
            val size = maxOf(a.size, b.size)
            for (index in 0 until size) {
                val diff = (a.getOrElse(index) { 0 }) - (b.getOrElse(index) { 0 })
                if (diff != 0) return diff
            }
            return 0
        }
    }
}
