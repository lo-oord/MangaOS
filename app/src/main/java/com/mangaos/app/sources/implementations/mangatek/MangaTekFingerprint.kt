package com.mangaos.app.sources.implementations.mangatek

import android.content.res.Resources
import android.os.Build
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The device fingerprint the site's reader reports, used as the `x-fp` and `x-device` headers of
 * the two reader endpoints that complete a chapter.
 *
 * Every value is measured on this device (screen size and density, language, time zone, cores,
 * memory, touch support) so the request is consistent with the mobile browser it claims to be.
 * A fingerprint is not a secret: it identifies the app as a normal phone, and the site needs it
 * to answer at all.
 */
class MangaTekFingerprint(userAgent: String) {

    val headers: Map<String, String>
    val fpc: JsonObject

    init {
        val metrics = Resources.getSystem().displayMetrics
        val dpr = metrics.density.toString().toDouble()
        val screen = "${(metrics.widthPixels / dpr).roundToInt()}x${(metrics.heightPixels / dpr).roundToInt()}"
        val mobile = "Android" in userAgent
        val platform = when {
            mobile -> "Linux armv8l"
            "Windows" in userAgent -> "Win32"
            "Macintosh" in userAgent -> "MacIntel"
            else -> "Linux x86_64"
        }
        val locale = Locale.getDefault()
        val lang = listOfNotNull(
            locale.toLanguageTag().takeIf { locale.country.isNotEmpty() },
            locale.language,
        ).joinToString(",")
        val cores = Runtime.getRuntime().availableProcessors()
        val mem = deviceMemory()
        val touch = if (mobile) 5 else 0
        val timeZone = TimeZone.getDefault()
        val tzOffset = -timeZone.getOffset(System.currentTimeMillis()) / 60_000
        val screenWithDepth = "${screen}x24"
        val canvas = Build.FINGERPRINT

        val signals = buildJsonObject {
            put("ua", userAgent)
            put("lang", lang)
            put("platform", platform)
            put("cores", cores)
            put("mem", mem)
            put("touch", touch)
            put("tz", timeZone.id)
            put("tzOffset", tzOffset)
            put("screen", screenWithDepth)
            put("avail", screen)
            put("dpr", dpr)
            put("canvas", canvas)
            put("webgl", "")
        }

        fpc = buildJsonObject {
            put("v", 1)
            put("ua", userAgent.take(300))
            put("lang", lang.take(60))
            put("platform", platform)
            put("cores", cores)
            put("mem", mem)
            put("touch", touch)
            put("tz", timeZone.id)
            put("tzOffset", tzOffset)
            put("screen", screenWithDepth)
            put("avail", screen)
            put("dpr", dpr)
            put("canvas", MangaTekCrypto.sha256Hex(canvas).take(16))
            put("webgl", "")
            put(
                "app",
                buildJsonObject {
                    put("webdriver", false)
                    put("vendor", "Google Inc.")
                    put("plugins", if (mobile) 0 else 5)
                    put("pdfViewer", !mobile)
                    put("chromeObj", "object")
                    put("androidBridge", false)
                    put("flutter", false)
                    put("reactNative", false)
                    put("webkitHandlers", false)
                    put("standalone", false)
                },
            )
        }

        val device = listOf(
            platform,
            screenWithDepth,
            timeZone.id,
            "cores:$cores",
            "mem:$mem",
            "touch:$touch",
            "dpr:${dpr.toString().removeSuffix(".0")}",
        ).joinToString(" | ").replace(NON_ASCII_REGEX, "").take(256)

        headers = mapOf(
            "x-fp" to MangaTekCrypto.sha256Hex(signals.toString()),
            "x-device" to device,
        )
    }

    /** `navigator.deviceMemory`: the power of two nearest the RAM in GB, at most 8. */
    private fun deviceMemory(): Int {
        val kilobytes = runCatching {
            java.io.File("/proc/meminfo").readLines()
                .firstOrNull { it.startsWith("MemTotal:") }
                ?.filter { it.isDigit() }
                ?.toLongOrNull()
        }.getOrNull() ?: 0L
        if (kilobytes <= 0L) return 4
        val gigabytes = kilobytes / 1_048_576.0
        return listOf(1, 2, 4, 8).minBy { abs(it - gigabytes) }
    }

    private companion object {
        private val NON_ASCII_REGEX = Regex("""[^\x20-\x7E]""")
    }
}
