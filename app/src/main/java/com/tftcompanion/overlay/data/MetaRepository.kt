package com.tftcompanion.overlay.data

import android.content.Context
import android.util.JsonReader
import com.tftcompanion.overlay.overlay.TierRank
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class MetaSyncResult(
    val success: Boolean,
    val fromCache: Boolean,
    val patch: String,
    val source: String,
    val augmentCount: Int,
    val artifactCount: Int,
    val compCount: Int,
    val isSampleData: Boolean,
    val message: String
)

/**
 * Tải & cache riêng file `data/meta_stats.json` (tách khỏi dữ liệu tĩnh CDragon)
 * bằng `HttpURLConnection` + ETag + streaming `JsonReader` (0 dependency ngoài).
 */
class MetaRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val metaFile = File(appContext.filesDir, META_CACHE_FILE)

    suspend fun syncMeta(force: Boolean = false): MetaSyncResult = withContext(Dispatchers.IO) {
        var fromCache = false
        try {
            val conn = (URL(META_STATS_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TFTCompanionAndroid/0.2")
                if (!force && metaFile.exists()) {
                    prefs.getString(KEY_META_ETAG, null)?.let { setRequestProperty("If-None-Match", it) }
                }
            }
            try {
                when (conn.responseCode) {
                    HttpURLConnection.HTTP_NOT_MODIFIED -> fromCache = true
                    in 200..299 -> {
                        val tmp = File(metaFile.parentFile, "${metaFile.name}.tmp")
                        BufferedInputStream(conn.inputStream).use { input ->
                            FileOutputStream(tmp).use { output -> input.copyTo(output) }
                        }
                        if (!tmp.renameTo(metaFile)) {
                            tmp.copyTo(metaFile, overwrite = true)
                            tmp.delete()
                        }
                        conn.getHeaderField("ETag")?.let { etag ->
                            prefs.edit().putString(KEY_META_ETAG, etag).apply()
                        }
                    }

                    else -> fromCache = metaFile.exists()
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            fromCache = metaFile.exists()
        }

        val parsed = loadCachedMeta()
            ?: return@withContext MetaSyncResult(
                success = false,
                fromCache = false,
                patch = "",
                source = "none",
                augmentCount = 0,
                artifactCount = 0,
                compCount = 0,
                isSampleData = true,
                message = "Chưa tải được meta_stats.json"
            )

        MetaSyncResult(
            success = true,
            fromCache = fromCache,
            patch = parsed.patch,
            source = parsed.source,
            augmentCount = parsed.augments.size,
            artifactCount = parsed.artifacts.size,
            compCount = parsed.comps.size,
            isSampleData = parsed.isSampleData,
            message = if (fromCache) "Đang dùng cache meta" else "Đã cập nhật meta_stats.json"
        )
    }

    fun loadCachedMeta(): MetaStats? {
        if (!metaFile.exists()) return null
        return try {
            FileInputStream(metaFile).use { fis ->
                JsonReader(InputStreamReader(BufferedInputStream(fis), Charsets.UTF_8)).use { reader ->
                    parseMeta(reader)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseMeta(reader: JsonReader): MetaStats {
        var patch = ""
        var setNumber = 0
        var source = ""
        var updatedAt = ""
        var isSample = true
        val augments = HashMap<String, AugmentStat>()
        val artifacts = HashMap<String, ArtifactStat>()
        val comps = ArrayList<CompDef>()

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "patch" -> patch = reader.nextStringOrEmpty()
                "setNumber" -> setNumber = reader.nextIntOrDefault(0)
                "source" -> source = reader.nextStringOrEmpty()
                "updatedAt" -> updatedAt = reader.nextStringOrEmpty()
                "isSampleData" -> isSample = reader.nextBooleanOrDefault(true)
                "augments" -> {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        val id = reader.nextName()
                        augments[id] = readAugmentStat(reader)
                    }
                    reader.endObject()
                }

                "artifacts" -> {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        val id = reader.nextName()
                        artifacts[id] = readArtifactStat(reader)
                    }
                    reader.endObject()
                }

                "comps" -> readArray(reader) { comps.add(readCompDef(reader)) }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        return MetaStats(patch, setNumber, source, updatedAt, isSample, augments, artifacts, comps)
    }

    private fun readAugmentStat(reader: JsonReader): AugmentStat {
        var tier = TierRank.C
        var avp = 4.5f
        var top4 = 50f
        var pickRate = 0f
        var hint = ""
        val synergy = ArrayList<String>()
        val anti = ArrayList<String>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "tier" -> tier = TierRank.fromString(reader.nextStringOrEmpty())
                "avp" -> avp = reader.nextDoubleOrDefault(4.5).toFloat()
                "top4" -> top4 = reader.nextDoubleOrDefault(50.0).toFloat()
                "pickRate" -> pickRate = reader.nextDoubleOrDefault(0.0).toFloat()
                "hint" -> hint = reader.nextStringOrEmpty()
                "synergyTraits" -> readArray(reader) { synergy.add(reader.nextStringOrEmpty()) }
                "antiOverlapTags" -> readArray(reader) { anti.add(reader.nextStringOrEmpty()) }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return AugmentStat(tier, avp, top4, pickRate, hint, synergy, anti)
    }

    private fun readArtifactStat(reader: JsonReader): ArtifactStat {
        var tier = TierRank.C
        var avp = 4.5f
        var top4 = 50f
        var hint = ""
        val holders = ArrayList<String>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "tier" -> tier = TierRank.fromString(reader.nextStringOrEmpty())
                "avp" -> avp = reader.nextDoubleOrDefault(4.5).toFloat()
                "top4" -> top4 = reader.nextDoubleOrDefault(50.0).toFloat()
                "hint" -> hint = reader.nextStringOrEmpty()
                "bestHolders" -> readArray(reader) { holders.add(reader.nextStringOrEmpty()) }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return ArtifactStat(tier, avp, top4, hint, holders)
    }

    private fun readCompDef(reader: JsonReader): CompDef {
        var id = ""
        var name = ""
        var tier = TierRank.C
        var avp = 4.5f
        var top4 = 50f
        var playstyle = ""
        var hint = ""
        val core = ArrayList<String>()
        val flex = ArrayList<String>()
        val items = ArrayList<String>()
        val emblems = ArrayList<String>()
        val anti = ArrayList<String>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.nextStringOrEmpty()
                "name" -> name = reader.nextStringOrEmpty()
                "tier" -> tier = TierRank.fromString(reader.nextStringOrEmpty())
                "avp" -> avp = reader.nextDoubleOrDefault(4.5).toFloat()
                "top4" -> top4 = reader.nextDoubleOrDefault(50.0).toFloat()
                "playstyle" -> playstyle = reader.nextStringOrEmpty()
                "coreUnits" -> readArray(reader) { core.add(reader.nextStringOrEmpty()) }
                "flexUnits" -> readArray(reader) { flex.add(reader.nextStringOrEmpty()) }
                "keyItems" -> readArray(reader) { items.add(reader.nextStringOrEmpty()) }
                "emblemTraits" -> readArray(reader) { emblems.add(reader.nextStringOrEmpty()) }
                "antiOverlapTags" -> readArray(reader) { anti.add(reader.nextStringOrEmpty()) }
                "hint" -> hint = reader.nextStringOrEmpty()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return CompDef(id, name, tier, avp, top4, playstyle, core, flex, items, emblems, anti, hint)
    }

    companion object {
        private const val PREFS_NAME = "tft_data_prefs"
        private const val KEY_META_ETAG = "meta_etag"
        private const val META_CACHE_FILE = "meta_stats.json"

        const val META_STATS_URL =
            "https://raw.githubusercontent.com/buinguyenquangthai08-gif/tft/main/data/meta_stats.json"
    }
}
