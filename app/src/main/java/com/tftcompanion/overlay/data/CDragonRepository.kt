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
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class StaticSyncResult(
    val success: Boolean,
    val fromCache: Boolean,
    val source: String,
    val patch: String,
    val setNumber: Int,
    val championCount: Int,
    val augmentCount: Int,
    val iconCount: Int,
    val message: String
)

/**
 * Tải & cache dữ liệu tĩnh TFT siêu nhẹ (0 thư viện mạng/JSON ngoài):
 * 1. Ưu tiên gói rút gọn GitHub (`tft_static.min.json` < 500 KB + `icon_signatures.json`) có kiểm tra ETag.
 * 2. Fallback streaming `android.util.JsonReader` trực tiếp từ CommunityDragon `vi_vn.json`
 *    (không nạp file ~24 MB vào DOM/String heap -> giữ RAM nền < 80 MB).
 */
class CDragonRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val staticFile = File(appContext.filesDir, STATIC_CACHE_FILE)
    private val iconsFile = File(appContext.filesDir, ICONS_CACHE_FILE)
    private val fallbackFile = File(appContext.filesDir, FALLBACK_STREAM_FILE)

    suspend fun syncStaticAndIcons(force: Boolean = false): StaticSyncResult = withContext(Dispatchers.IO) {
        val staticFetch = fetchWithEtag(
            url = COMPACT_STATIC_URL,
            targetFile = staticFile,
            etagKey = KEY_STATIC_ETAG,
            force = force
        )
        val iconFetch = fetchWithEtag(
            url = ICON_SIGNATURES_URL,
            targetFile = iconsFile,
            etagKey = KEY_ICONS_ETAG,
            force = force
        )

        if (staticFile.exists()) {
            val staticData = loadCachedStatic()
            val iconBank = loadCachedIconSignatures()
            if (staticData != null && staticData.champions.isNotEmpty()) {
                val fromCache = staticFetch == FetchOutcome.NOT_MODIFIED && iconFetch != FetchOutcome.UPDATED
                return@withContext StaticSyncResult(
                    success = true,
                    fromCache = fromCache,
                    source = "github_compact",
                    patch = staticData.patch,
                    setNumber = staticData.setNumber,
                    championCount = staticData.champions.size,
                    augmentCount = staticData.augments.size,
                    iconCount = iconBank?.totalCount ?: 0,
                    message = if (fromCache) "Đang dùng bản cache mới nhất" else "Đã cập nhật dữ liệu tĩnh"
                )
            }
        }

        // Fallback streaming JsonReader từ CommunityDragon gốc (không đọc cả 24MB vào RAM)
        return@withContext try {
            val streamed = streamFromCommunityDragon()
            if (streamed != null && streamed.champions.isNotEmpty()) {
                StaticSyncResult(
                    success = true,
                    fromCache = false,
                    source = "cdragon_streaming_fallback",
                    patch = streamed.patch,
                    setNumber = streamed.setNumber,
                    championCount = streamed.champions.size,
                    augmentCount = streamed.augments.size,
                    iconCount = loadCachedIconSignatures()?.totalCount ?: 0,
                    message = "Fallback streaming CDragon thành công"
                )
            } else {
                StaticSyncResult(false, true, "none", "", 0, 0, 0, 0, "Không tải được dữ liệu TFT")
            }
        } catch (e: Exception) {
            StaticSyncResult(false, staticFile.exists(), "error", "", 0, 0, 0, 0, "Lỗi đồng bộ: ${e.message}")
        }
    }

    fun loadCachedStatic(): StaticGameData? {
        if (!staticFile.exists()) return null
        return try {
            FileInputStream(staticFile).use { fis ->
                JsonReader(InputStreamReader(BufferedInputStream(fis), Charsets.UTF_8)).use { reader ->
                    parseCompactStatic(reader)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun loadCachedIconSignatures(): IconSignatureBank? {
        if (!iconsFile.exists()) return null
        return try {
            FileInputStream(iconsFile).use { fis ->
                JsonReader(InputStreamReader(BufferedInputStream(fis), Charsets.UTF_8)).use { reader ->
                    parseIconSignatures(reader)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Streaming parse `vi_vn.json` trực tiếp qua `JsonReader` -> chọn mùa chuẩn cao nhất
     * và bỏ qua mọi trường nặng (desc/effects/ability/VFX) để RAM cực thấp.
     */
    private fun streamFromCommunityDragon(): StaticGameData? {
        val conn = openConnection(CDRAGON_VI_URL)
        try {
            if (conn.responseCode !in 200..299) return null
            // Ghi stream thẳng ra file tạm để parse an toàn nhiều lượt nếu cần, không giữ String 24MB trên heap
            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(fallbackFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        return try {
            val data = FileInputStream(fallbackFile).use { fis ->
                JsonReader(InputStreamReader(BufferedInputStream(fis), Charsets.UTF_8)).use { reader ->
                    streamParseRawCDragon(reader)
                }
            }
            data
        } finally {
            if (fallbackFile.exists()) fallbackFile.delete()
        }
    }

    private fun streamParseRawCDragon(reader: JsonReader): StaticGameData {
        var bestSetNum = -1
        var bestMutator = ""
        var bestChamps: List<ChampDef> = emptyList()
        var bestTraits: List<TraitDef> = emptyList()
        var bestAugIds: Set<String> = emptySet()
        val itemNames = HashMap<String, String>(2048)

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "items" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var id = ""
                        var name = ""
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "apiName" -> id = reader.nextStringOrEmpty()
                                "name" -> name = reader.nextStringOrEmpty()
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        if (id.isNotEmpty() && name.isNotEmpty()) {
                            itemNames[id] = name
                        }
                    }
                    reader.endArray()
                }

                "setData" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var mutator = ""
                        var setNum = -1
                        val champs = ArrayList<ChampDef>()
                        val traits = ArrayList<TraitDef>()
                        val augIds = HashSet<String>()

                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "mutator" -> mutator = reader.nextStringOrEmpty()
                                "number" -> setNum = reader.nextIntOrDefault(-1)
                                "champions" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        readRawChamp(reader)?.let { champs.add(it) }
                                    }
                                    reader.endArray()
                                }

                                "traits" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        readRawTrait(reader)?.let { traits.add(it) }
                                    }
                                    reader.endArray()
                                }

                                "augments" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        val a = reader.nextStringOrEmpty()
                                        if (a.isNotEmpty()) augIds.add(a)
                                    }
                                    reader.endArray()
                                }

                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()

                        val m = STANDARD_SET_REGEX.matchEntire(mutator)
                        if (m != null && champs.isNotEmpty()) {
                            val parsedNum = m.groupValues[1].toIntOrNull() ?: setNum
                            if (parsedNum > bestSetNum) {
                                bestSetNum = parsedNum
                                bestMutator = mutator
                                bestChamps = champs
                                bestTraits = traits
                                bestAugIds = augIds
                            }
                        }
                    }
                    reader.endArray()
                }

                else -> reader.skipValue()
            }
        }
        reader.endObject()

        val augDefs = bestAugIds.mapNotNull { aid ->
            val viName = itemNames[aid] ?: return@mapNotNull null
            AugmentDef(id = aid, vi = viName, en = viName)
        }
        return StaticGameData(
            patch = "live-stream",
            setNumber = bestSetNum.coerceAtLeast(0),
            setMutator = bestMutator,
            champions = bestChamps,
            traits = bestTraits,
            augments = augDefs
        )
    }

    private fun readRawChamp(reader: JsonReader): ChampDef? {
        var id = ""
        var name = ""
        var cost = 0
        val traits = ArrayList<String>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "apiName" -> id = reader.nextStringOrEmpty()
                "name" -> name = reader.nextStringOrEmpty()
                "cost" -> cost = reader.nextIntOrDefault(0)
                "traits" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        val tr = reader.nextStringOrEmpty()
                        if (tr.isNotEmpty()) traits.add(tr)
                    }
                    reader.endArray()
                }

                else -> reader.skipValue()
            }
        }
        reader.endObject()
        if (id.isEmpty() || name.isEmpty() || traits.isEmpty() || cost !in 1..9) return null
        return ChampDef(id = id, vi = name, en = name, cost = cost, traits = traits)
    }

    private fun readRawTrait(reader: JsonReader): TraitDef? {
        var id = ""
        var name = ""
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "apiName" -> id = reader.nextStringOrEmpty()
                "name" -> name = reader.nextStringOrEmpty()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        if (id.isEmpty() || name.isEmpty()) return null
        return TraitDef(id = id, vi = name, en = name)
    }

    private fun parseCompactStatic(reader: JsonReader): StaticGameData {
        var patch = ""
        var setNumber = 0
        var setMutator = ""
        val champions = ArrayList<ChampDef>()
        val traits = ArrayList<TraitDef>()
        val components = ArrayList<ItemDef>()
        val emblems = ArrayList<ItemDef>()
        val items = ArrayList<ItemDef>()
        val augments = ArrayList<AugmentDef>()

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "patch" -> patch = reader.nextStringOrEmpty()
                "setNumber" -> setNumber = reader.nextIntOrDefault(0)
                "setMutator" -> setMutator = reader.nextStringOrEmpty()
                "champions" -> readArray(reader) { champions.add(readCompactChamp(reader)) }
                "traits" -> readArray(reader) { traits.add(readCompactTrait(reader)) }
                "components" -> readArray(reader) { components.add(readCompactItem(reader)) }
                "emblems" -> readArray(reader) { emblems.add(readCompactItem(reader)) }
                "items" -> readArray(reader) { items.add(readCompactItem(reader)) }
                "augments" -> readArray(reader) { augments.add(readCompactAugment(reader)) }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        return StaticGameData(patch, setNumber, setMutator, champions, traits, components, emblems, items, augments)
    }

    private fun parseIconSignatures(reader: JsonReader): IconSignatureBank {
        var patch = ""
        var setNumber = 0
        var cropMargin = 0.12f
        val components = ArrayList<IconSignature>()
        val emblems = ArrayList<IconSignature>()
        val champions = ArrayList<IconSignature>()

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "patch" -> patch = reader.nextStringOrEmpty()
                "setNumber" -> setNumber = reader.nextIntOrDefault(0)
                "cropMargin" -> cropMargin = reader.nextDoubleOrDefault(0.12).toFloat()
                "components" -> readSignatureBucket(reader, components)
                "emblems" -> readSignatureBucket(reader, emblems)
                "champions" -> readSignatureBucket(reader, champions)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return IconSignatureBank(patch, setNumber, cropMargin, components, emblems, champions)
    }

    private fun readSignatureBucket(reader: JsonReader, out: MutableList<IconSignature>) {
        reader.beginObject()
        while (reader.hasNext()) {
            val id = reader.nextName()
            var nameVi = ""
            var dHash = ""
            val hist = ArrayList<Int>(16)
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "n" -> nameVi = reader.nextStringOrEmpty()
                    "d" -> dHash = reader.nextStringOrEmpty()
                    "h" -> readArray(reader) { hist.add(reader.nextIntOrDefault(0)) }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            if (dHash.length == 16 && hist.size == 16) {
                out.add(IconSignature(id, nameVi, dHash, hist.toIntArray()))
            }
        }
        reader.endObject()
    }

    private fun readCompactChamp(reader: JsonReader): ChampDef {
        var id = ""
        var vi = ""
        var en = ""
        var cost = 1
        val traits = ArrayList<String>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.nextStringOrEmpty()
                "vi" -> vi = reader.nextStringOrEmpty()
                "en" -> en = reader.nextStringOrEmpty()
                "cost" -> cost = reader.nextIntOrDefault(1)
                "traits" -> readArray(reader) { traits.add(reader.nextStringOrEmpty()) }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return ChampDef(id, vi, en, cost, traits)
    }

    private fun readCompactTrait(reader: JsonReader): TraitDef {
        var id = ""
        var vi = ""
        var en = ""
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.nextStringOrEmpty()
                "vi" -> vi = reader.nextStringOrEmpty()
                "en" -> en = reader.nextStringOrEmpty()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return TraitDef(id, vi, en)
    }

    private fun readCompactItem(reader: JsonReader): ItemDef {
        var id = ""
        var vi = ""
        var en = ""
        var tag = "craft"
        val comp = ArrayList<String>()
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.nextStringOrEmpty()
                "vi" -> vi = reader.nextStringOrEmpty()
                "en" -> en = reader.nextStringOrEmpty()
                "tag" -> tag = reader.nextStringOrEmpty()
                "comp" -> readArray(reader) { comp.add(reader.nextStringOrEmpty()) }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return ItemDef(id, vi, en, comp, tag)
    }

    private fun readCompactAugment(reader: JsonReader): AugmentDef {
        var id = ""
        var vi = ""
        var en = ""
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.nextStringOrEmpty()
                "vi" -> vi = reader.nextStringOrEmpty()
                "en" -> en = reader.nextStringOrEmpty()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return AugmentDef(id, vi, en)
    }

    private fun fetchWithEtag(url: String, targetFile: File, etagKey: String, force: Boolean): FetchOutcome {
        return try {
            val conn = openConnection(url)
            try {
                if (!force && targetFile.exists()) {
                    prefs.getString(etagKey, null)?.let { etag ->
                        conn.setRequestProperty("If-None-Match", etag)
                    }
                }
                when (val code = conn.responseCode) {
                    HttpURLConnection.HTTP_NOT_MODIFIED -> FetchOutcome.NOT_MODIFIED
                    in 200..299 -> {
                        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
                        BufferedInputStream(conn.inputStream).use { input ->
                            FileOutputStream(tmpFile).use { output -> input.copyTo(output) }
                        }
                        if (!tmpFile.renameTo(targetFile)) {
                            tmpFile.copyTo(targetFile, overwrite = true)
                            tmpFile.delete()
                        }
                        conn.getHeaderField("ETag")?.let { etag ->
                            prefs.edit().putString(etagKey, etag).apply()
                        }
                        FetchOutcome.UPDATED
                    }

                    else -> {
                        if (code >= 400) FetchOutcome.FAILED else FetchOutcome.FAILED
                    }
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            FetchOutcome.FAILED
        }
    }

    private fun openConnection(urlString: String): HttpURLConnection =
        (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 25_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TFTCompanionAndroid/0.2")
        }

    private enum class FetchOutcome { UPDATED, NOT_MODIFIED, FAILED }

    companion object {
        private const val PREFS_NAME = "tft_data_prefs"
        private const val KEY_STATIC_ETAG = "static_etag"
        private const val KEY_ICONS_ETAG = "icons_etag"
        private const val STATIC_CACHE_FILE = "tft_static.min.json"
        private const val ICONS_CACHE_FILE = "icon_signatures.json"
        private const val FALLBACK_STREAM_FILE = "cdragon_stream.tmp"
        private val STANDARD_SET_REGEX = Regex("^TFTSet(\\d+)$")

        const val COMPACT_STATIC_URL =
            "https://raw.githubusercontent.com/buinguyenquangthai08-gif/tft/main/data/tft_static.min.json"
        const val ICON_SIGNATURES_URL =
            "https://raw.githubusercontent.com/buinguyenquangthai08-gif/tft/main/data/icon_signatures.json"
        const val CDRAGON_VI_URL =
            "https://raw.communitydragon.org/latest/cdragon/tft/vi_vn.json"
    }
}

internal inline fun readArray(reader: JsonReader, onElement: () -> Unit) {
    reader.beginArray()
    while (reader.hasNext()) {
        onElement()
    }
    reader.endArray()
}

internal fun JsonReader.nextStringOrEmpty(): String =
    when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            ""
        }

        else -> nextString()
    }

internal fun JsonReader.nextIntOrDefault(default: Int): Int =
    when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            default
        }

        else -> try {
            nextInt()
        } catch (_: Exception) {
            nextString().toIntOrNull() ?: default
        }
    }

internal fun JsonReader.nextDoubleOrDefault(default: Double): Double =
    when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            default
        }

        else -> try {
            nextDouble()
        } catch (_: Exception) {
            nextString().toDoubleOrNull() ?: default
        }
    }

internal fun JsonReader.nextBooleanOrDefault(default: Boolean): Boolean =
    when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            default
        }

        else -> nextBoolean()
    }
