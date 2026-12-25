package com.tftcompanion.overlay.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class SyncResult(
    val updated: Boolean,
    val messageVi: String,
    val bundle: TftBundle
)

/**
 * Quản lý nạp dữ liệu offline 100% từ assets/ và đồng bộ thủ công ETag từ GitHub về filesDir/.
 * Không dùng bất kỳ thư viện mạng hay JSON bên ngoài nào.
 */
object TftDataRepository {
    private const val PREFS = "tft_data_prefs"
    private const val STATIC_FILE = "tft_static.min.json"
    private const val BRAIN_FILE = "tft_meta_brain.json"
    private const val STATIC_URL =
        "https://raw.githubusercontent.com/buinguyenquangthai08-gif/tft/main/data/tft_static.min.json"
    private const val BRAIN_URL =
        "https://raw.githubusercontent.com/buinguyenquangthai08-gif/tft/main/data/tft_meta_brain.json"

    @Volatile
    private var cachedBundle: TftBundle? = null
    @Volatile
    var rawStaticJson: String = ""
        private set
    @Volatile
    var rawMetaJson: String = ""
        private set

    fun loadSync(context: Context): TftBundle {
        cachedBundle?.let { return it }
        val appCtx = context.applicationContext
        val staticRaw = readLocalOrAsset(appCtx, STATIC_FILE)
        val brainRaw = readLocalOrAsset(appCtx, BRAIN_FILE)
        val bundle = try {
            rawStaticJson = staticRaw
            rawMetaJson = brainRaw
            TftBundle(
                staticData = TftJsonParser.parseStatic(staticRaw),
                metaBrain = TftJsonParser.parseMetaBrain(brainRaw)
            )
        } catch (_: Throwable) {
            // Fallback tuyệt đối về assets nếu file cache hỏng
            val aStatic = readAsset(appCtx, STATIC_FILE)
            val aBrain = readAsset(appCtx, BRAIN_FILE)
            rawStaticJson = aStatic
            rawMetaJson = aBrain
            TftBundle(
                staticData = TftJsonParser.parseStatic(aStatic),
                metaBrain = TftJsonParser.parseMetaBrain(aBrain)
            )
        }
        cachedBundle = bundle
        return bundle
    }

    suspend fun syncFromGitHub(context: Context): SyncResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var anyUpdated = false
        val notes = mutableListOf<String>()

        try {
            val sChanged = fetchWithEtag(appCtx, STATIC_URL, STATIC_FILE, "etag_static", prefs) { raw ->
                TftJsonParser.parseStatic(raw).setNumber >= 19
            }
            if (sChanged) anyUpdated = true
        } catch (e: Exception) {
            notes.add("Static: ${e.message}")
        }

        try {
            val bChanged = fetchWithEtag(appCtx, BRAIN_URL, BRAIN_FILE, "etag_brain", prefs) { raw ->
                TftJsonParser.parseMetaBrain(raw).comps.isNotEmpty()
            }
            if (bChanged) anyUpdated = true
        } catch (e: Exception) {
            notes.add("Meta: ${e.message}")
        }

        if (anyUpdated) cachedBundle = null
        val bundle = loadSync(appCtx)
        val msg = when {
            anyUpdated -> "Đã cập nhật bản vá mới: Mùa ${bundle.staticData.setNumber} • ${bundle.metaBrain.comps.size} bài meta!"
            notes.isNotEmpty() -> "Đang dùng bản offline (${notes.joinToString("; ")})"
            else -> "Dữ liệu đã là bản mới nhất trên GitHub."
        }
        SyncResult(updated = anyUpdated, messageVi = msg, bundle = bundle)
    }

    private fun fetchWithEtag(
        ctx: Context,
        urlStr: String,
        fileName: String,
        etagKey: String,
        prefs: android.content.SharedPreferences,
        validator: (String) -> Boolean
    ): Boolean {
        val localFile = File(ctx.filesDir, fileName)
        val prevEtag = if (localFile.exists()) prefs.getString(etagKey, null) else null
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "TFTCompanionAndroid/2.0")
            if (!prevEtag.isNullOrBlank()) {
                setRequestProperty("If-None-Match", prevEtag)
            }
        }
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                false
            } else if (code in 200..299) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                if (!validator(body)) {
                    throw IllegalStateException("Schema JSON không hợp lệ")
                }
                localFile.writeText(body, Charsets.UTF_8)
                conn.getHeaderField("ETag")?.let { etag ->
                    prefs.edit().putString(etagKey, etag).apply()
                }
                true
            } else {
                throw IllegalStateException("HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readLocalOrAsset(ctx: Context, fileName: String): String {
        val file = File(ctx.filesDir, fileName)
        if (file.exists() && file.length() > 100) {
            return file.readText(Charsets.UTF_8)
        }
        return readAsset(ctx, fileName)
    }

    private fun readAsset(ctx: Context, fileName: String): String =
        ctx.assets.open(fileName).bufferedReader(Charsets.UTF_8).use { it.readText() }
}
