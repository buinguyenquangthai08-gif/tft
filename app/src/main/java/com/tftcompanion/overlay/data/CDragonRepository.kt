package com.tftcompanion.overlay.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class StaticSyncResult(
    val success: Boolean,
    val fromCache: Boolean,
    val data: StaticGameData?,
    val message: String
)

/**
 * Nạp & đồng bộ duy nhất `tft_static.min.json` (< 250 KB) bằng `HttpURLConnection` + `ETag` + `JsonReader`.
 * - Vừa cài app là đọc ngay bản nhúng sẵn trong `assets/tft_static.min.json` (đủ Ấn Mùa 19).
 * - Khi bấm đồng bộ, tải bản mới nhất từ raw GitHub vào `filesDir/tft_static.min.json`.
 */
class CDragonRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cacheFile = File(appContext.filesDir, STATIC_FILENAME)

    fun loadBestAvailable(): StaticGameData {
        // Ưu tiên bản đồng bộ mới hơn ở filesDir nếu setNumber >= bản asset nhúng sẵn
        val cached = if (cacheFile.exists()) parseFile(cacheFile) else null
        val bundled = parseAsset(STATIC_FILENAME)
        return when {
            cached != null && bundled != null -> if (cached.setNumber >= bundled.setNumber) cached else bundled
            cached != null -> cached
            bundled != null -> bundled
            else -> StaticGameData(patch = "unavailable", setNumber = 0, setName = "Chưa có dữ liệu")
        }
    }

    suspend fun syncLatest(force: Boolean = false): StaticSyncResult = withContext(Dispatchers.IO) {
        var notModified = false
        var updated = false
        var errorMsg: String? = null

        try {
            val conn = (URL(STATIC_REMOTE_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TFTCompanionAndroid/1.0")
                if (!force && cacheFile.exists()) {
                    prefs.getString(KEY_ETAG, null)?.let { setRequestProperty("If-None-Match", it) }
                }
            }
            try {
                when (val code = conn.responseCode) {
                    HttpURLConnection.HTTP_NOT_MODIFIED -> notModified = true
                    in 200..299 -> {
                        val tmp = File(cacheFile.parentFile, "$STATIC_FILENAME.tmp")
                        BufferedInputStream(conn.inputStream).use { input ->
                            FileOutputStream(tmp).use { output -> input.copyTo(output) }
                        }
                        val validated = parseFile(tmp)
                        if (validated != null && validated.setNumber >= MIN_VALID_SET && validated.emblems.size >= 15) {
                            if (!tmp.renameTo(cacheFile)) {
                                tmp.copyTo(cacheFile, overwrite = true)
                                tmp.delete()
                            }
                            conn.getHeaderField("ETag")?.let { prefs.edit().putString(KEY_ETAG, it).apply() }
                            updated = true
                        } else {
                            tmp.delete()
                            errorMsg = "File tải về không hợp lệ (sai mùa hoặc thiếu Ấn)"
                        }
                    }

                    else -> errorMsg = "HTTP $code từ GitHub"
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            errorMsg = e.message ?: "Lỗi mạng"
        }

        val current = loadBestAvailable()
        when {
            updated -> StaticSyncResult(
                true, false, current,
                "Đã đồng bộ ${current.setName} (${current.emblems.size} Ấn, ${current.unlockableChampions.size} tướng)"
            )
            notModified -> StaticSyncResult(
                true, true, current,
                "Đang dùng bản mới nhất (${current.setName}, ${current.emblems.size} Ấn)"
            )
            current.emblems.isNotEmpty() -> StaticSyncResult(
                false, true, current,
                "Không kết nối được ($errorMsg) — giữ bản ${current.setName} sẵn có"
            )
            else -> StaticSyncResult(false, false, null, "Lỗi đồng bộ: $errorMsg")
        }
    }

    private fun parseFile(file: File): StaticGameData? = try {
        FileInputStream(file).use { parseStream(it) }
    } catch (_: Exception) {
        null
    }

    private fun parseAsset(name: String): StaticGameData? = try {
        appContext.assets.open(name).use { parseStream(it) }
    } catch (_: Exception) {
        null
    }

    private fun parseStream(stream: InputStream): StaticGameData {
        var patch = ""
        var setNumber = 0
        var setName = ""
        var updatedAt = ""
        val emblems = ArrayList<EmblemDef>()
        val champs = ArrayList<UnlockableChampion>()

        JsonReader(InputStreamReader(BufferedInputStream(stream), Charsets.UTF_8)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "patch" -> patch = reader.nextStringSafe()
                    "setNumber" -> setNumber = reader.nextIntSafe()
                    "setName" -> setName = reader.nextStringSafe()
                    "updatedAt" -> updatedAt = reader.nextStringSafe()
                    "emblems" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            emblems.add(readEmblem(reader))
                        }
                        reader.endArray()
                    }
                    "unlockableChampions" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            champs.add(readChampion(reader))
                        }
                        reader.endArray()
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }

        return StaticGameData(patch, setNumber, setName, emblems, champs, updatedAt)
    }

    private fun readEmblem(reader: JsonReader): EmblemDef {
        var apiName = ""
        var nameVi = ""
        var nameEn = ""
        var traitVi = ""
        var traitEn = ""
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "apiName" -> apiName = reader.nextStringSafe()
                "nameVi" -> nameVi = reader.nextStringSafe()
                "nameEn" -> nameEn = reader.nextStringSafe()
                "traitNameVi" -> traitVi = reader.nextStringSafe()
                "traitNameEn" -> traitEn = reader.nextStringSafe()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return EmblemDef(apiName, nameVi, nameEn, traitVi, traitEn)
    }

    private fun readChampion(reader: JsonReader): UnlockableChampion {
        var apiName = ""
        var nameVi = ""
        var nameEn = ""
        var cost = 2
        val traits = ArrayList<String>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "apiName" -> apiName = reader.nextStringSafe()
                "nameVi" -> nameVi = reader.nextStringSafe()
                "nameEn" -> nameEn = reader.nextStringSafe()
                "cost" -> cost = reader.nextIntSafe(2)
                "traitsVi" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        val t = reader.nextStringSafe()
                        if (t.isNotEmpty()) traits.add(t)
                    }
                    reader.endArray()
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return UnlockableChampion(apiName, nameVi, nameEn, cost, traits)
    }

    private fun JsonReader.nextStringSafe(): String =
        if (peek() == JsonToken.NULL) {
            nextNull()
            ""
        } else {
            nextString()
        }

    private fun JsonReader.nextIntSafe(default: Int = 0): Int =
        if (peek() == JsonToken.NULL) {
            nextNull()
            default
        } else {
            try {
                nextInt()
            } catch (_: Exception) {
                nextString().toIntOrNull() ?: default
            }
        }

    companion object {
        private const val PREFS_NAME = "tft_static_prefs"
        private const val KEY_ETAG = "static_etag"
        private const val STATIC_FILENAME = "tft_static.min.json"
        private const val MIN_VALID_SET = 19

        const val STATIC_REMOTE_URL =
            "https://raw.githubusercontent.com/buinguyenquangthai08-gif/tft/main/data/tft_static.min.json"
    }
}
