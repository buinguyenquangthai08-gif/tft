package com.tftcompanion.overlay.coach

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/**
 * Client gọi trực tiếp Gemini REST API bằng `HttpURLConnection` + `org.json` (0 thư viện mạng ngoài).
 * - Hỗ trợ lấy danh sách model động qua `GET /v1beta/models?key={apiKey}` (lọc `generateContent`,
 *   ưu tiên `gemini-helium`, `gemini-4.*`, `gemini-3.*`, `pro`, `flash` lên đầu).
 * - Hỗ trợ `thinkingConfig`:
 *   - `gemini-helium`, `gemini-4*`, `gemini-3*` -> `thinkingLevel` (`LOW` / `MEDIUM` / `HIGH`).
 *   - `gemini-2.5*` -> `thinkingBudget` (`1024` / `4096` / `8192`).
 *   - Nếu model trả HTTP `400` liên quan tới `thinkingConfig` / không hỗ trợ, tự động gọi lại
 *     KHÔNG kèm `thinkingConfig` để không bị crash.
 * - `maxOutputTokens = 4096` để không bị cụt đáp án khi bật Thinking mức Cao.
 * - Lọc bỏ part có `thought == true` để suy nghĩ nội bộ không rò rỉ ra UI.
 */
class GeminiCoachClient {

    suspend fun fetchAvailableModels(apiKey: String): ModelListResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext ModelListResult(false, emptyList(), "Vui lòng nhập Gemini API Key trước khi tải danh sách model.")
        }

        val collected = LinkedHashSet<String>()
        var pageToken: String? = null
        var pageCount = 0

        try {
            while (pageCount < MAX_MODEL_PAGES) {
                pageCount++
                val tokenParam = if (!pageToken.isNullOrBlank()) {
                    "&pageToken=${URLEncoder.encode(pageToken, "UTF-8")}"
                } else {
                    ""
                }
                val endpoint = "$BASE_URL?key=${URLEncoder.encode(cleanKey, "UTF-8")}&pageSize=100$tokenParam"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                }
                try {
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val raw = stream?.let { s ->
                        BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
                    }.orEmpty()
                    if (code !in 200..299) {
                        return@withContext ModelListResult(false, emptyList(), formatHttpError(code, raw))
                    }
                    val (pageModels, nextToken) = parseGenerateContentModels(raw)
                    collected.addAll(pageModels)
                    pageToken = nextToken
                    if (pageToken.isNullOrBlank()) break
                } finally {
                    conn.disconnect()
                }
            }
        } catch (_: SocketTimeoutException) {
            return@withContext ModelListResult(false, emptyList(), "Hết thời gian chờ khi tải danh sách model.")
        } catch (_: UnknownHostException) {
            return@withContext ModelListResult(false, emptyList(), "Không có kết nối Internet.")
        } catch (e: Exception) {
            return@withContext ModelListResult(false, emptyList(), "Lỗi tải danh sách model: ${e.message ?: "không xác định"}")
        }

        val sorted = sortModelsByPriority(collected.toList())
        if (sorted.isEmpty()) {
            ModelListResult(false, emptyList(), "API không trả về model nào hỗ trợ generateContent.")
        } else {
            ModelListResult(true, sorted, "Đã tải ${sorted.size} model hỗ trợ generateContent")
        }
    }

    suspend fun askCoach(
        apiKey: String,
        model: String,
        useGrounding: Boolean,
        thinkingLevel: ThinkingLevel = ThinkingLevel.MEDIUM,
        history: List<ChatTurn>,
        promptText: String,
        jpegBytes: ByteArray? = null
    ): CoachResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext CoachResult.Error("Chưa nhập Gemini API Key. Hãy mở app TFT Companion để cấu hình.")
        }
        val cleanModel = model.trim().removePrefix("models/").ifEmpty { DEFAULT_MODEL }

        val withThinking = buildRequestJson(
            model = cleanModel,
            systemPrompt = TftCoachPrompt.SYSTEM_PROMPT,
            useGrounding = useGrounding,
            thinkingLevel = thinkingLevel,
            history = history,
            promptText = promptText,
            jpegBytes = jpegBytes
        )

        val firstAttempt = postGenerateContent(cleanKey, cleanModel, withThinking, useGrounding, thinkingLevel, fallback = false)
        if (firstAttempt is CoachResult.Error && firstAttempt.httpCode == 400 && isThinkingUnsupportedError(firstAttempt.messageVi)) {
            val withoutThinking = buildRequestJson(
                model = cleanModel,
                systemPrompt = TftCoachPrompt.SYSTEM_PROMPT,
                useGrounding = useGrounding,
                thinkingLevel = null,
                history = history,
                promptText = promptText,
                jpegBytes = jpegBytes
            )
            return@withContext postGenerateContent(cleanKey, cleanModel, withoutThinking, useGrounding, thinkingLevel, fallback = true)
        }
        firstAttempt
    }

    suspend fun testConnection(
        apiKey: String,
        model: String,
        thinkingLevel: ThinkingLevel = ThinkingLevel.LOW
    ): CoachResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext CoachResult.Error("Vui lòng nhập Gemini API Key trước khi kiểm tra.")
        }
        val cleanModel = model.trim().removePrefix("models/").ifEmpty { DEFAULT_MODEL }

        fun pingBody(level: ThinkingLevel?): JSONObject = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", "Trả lời ngắn gọn: OK")))
                    }
                )
            )
            put("generationConfig", buildGenerationConfig(cleanModel, maxOutputTokens = 128, thinkingLevel = level))
        }

        val first = postGenerateContent(cleanKey, cleanModel, pingBody(thinkingLevel), useGrounding = false, thinkingLevel = thinkingLevel, fallback = false)
        if (first is CoachResult.Error && first.httpCode == 400 && isThinkingUnsupportedError(first.messageVi)) {
            return@withContext postGenerateContent(cleanKey, cleanModel, pingBody(null), useGrounding = false, thinkingLevel = thinkingLevel, fallback = true)
        }
        first
    }

    internal fun buildRequestJson(
        model: String,
        systemPrompt: String,
        useGrounding: Boolean,
        thinkingLevel: ThinkingLevel?,
        history: List<ChatTurn>,
        promptText: String,
        jpegBytes: ByteArray?
    ): JSONObject {
        val contents = JSONArray()
        for (turn in history) {
            contents.put(
                JSONObject().apply {
                    put("role", if (turn.role == "model") "model" else "user")
                    put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                }
            )
        }

        val currentParts = JSONArray().apply {
            put(JSONObject().put("text", promptText))
            if (jpegBytes != null && jpegBytes.isNotEmpty()) {
                val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().apply {
                            put("mime_type", "image/jpeg")
                            put("data", b64)
                        }
                    )
                )
            }
        }
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", currentParts)
            }
        )

        return JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            if (useGrounding) {
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
            }
            put("contents", contents)
            put("generationConfig", buildGenerationConfig(model, MAX_OUTPUT_TOKENS, thinkingLevel))
        }
    }

    internal fun buildGenerationConfig(
        model: String,
        maxOutputTokens: Int,
        thinkingLevel: ThinkingLevel?
    ): JSONObject {
        val config = JSONObject().apply {
            put("maxOutputTokens", maxOutputTokens)
        }
        val low = model.lowercase()
        val usesModernThinkingLevel = isModernThinkingLevelModel(low)
        // Các model đời mới (Helium / Gemini 3+ / Gemini 4) bỏ qua temperature và khuyên không truyền custom temperature
        if (!usesModernThinkingLevel) {
            config.put("temperature", 0.25)
        }
        if (thinkingLevel != null) {
            val thinkingObj = JSONObject()
            if (usesModernThinkingLevel) {
                thinkingObj.put("thinkingLevel", thinkingLevel.apiLevel)
            } else if (low.contains("2.5")) {
                thinkingObj.put("thinkingBudget", thinkingLevel.legacyBudget)
            } else {
                // Model tùy chỉnh chưa rõ thế hệ -> thử thinkingLevel trước, nếu 400 sẽ tự fallback bỏ thinkingConfig
                thinkingObj.put("thinkingLevel", thinkingLevel.apiLevel)
            }
            config.put("thinkingConfig", thinkingObj)
        }
        return config
    }

    private fun isModernThinkingLevelModel(lowerModel: String): Boolean {
        return lowerModel.contains("helium") ||
            lowerModel.contains("neon") ||
            lowerModel.contains("carbon") ||
            lowerModel.contains("hydrogen") ||
            lowerModel.contains("gemini-4") ||
            lowerModel.contains("gemini-3")
    }

    internal fun isThinkingUnsupportedError(errorMessage: String): Boolean {
        val low = errorMessage.lowercase()
        return low.contains("thinking") ||
            low.contains("thinkinglevel") ||
            low.contains("thinking_level") ||
            low.contains("thinkingbudget") ||
            low.contains("thinking_budget") ||
            low.contains("unknown name") ||
            low.contains("invalid argument")
    }

    internal fun parseGenerateContentModels(rawJson: String): Pair<List<String>, String?> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("models") ?: return emptyList<String>() to null
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
            var supportsGen = false
            for (j in 0 until methods.length()) {
                if (methods.optString(j) == "generateContent") {
                    supportsGen = true
                    break
                }
            }
            if (!supportsGen) continue
            val rawName = obj.optString("name", "").trim()
            if (rawName.isEmpty()) continue
            val cleanId = rawName.removePrefix("models/")
            if (cleanId.contains("embedding", ignoreCase = true)) continue
            list.add(cleanId)
        }
        val nextPageToken = root.optString("nextPageToken", "").takeIf { it.isNotBlank() }
        return list to nextPageToken
    }

    internal fun sortModelsByPriority(models: List<String>): List<String> {
        return models.distinct().sortedWith(
            compareByDescending<String> { modelPriorityScore(it) }
                .thenBy { it.lowercase() }
        )
    }

    private fun modelPriorityScore(modelId: String): Int {
        val m = modelId.lowercase()
        var score = 0
        // Ưu tiên cao nhất cho gemini-helium và các model thế hệ mới (không cộng dồn trùng tier)
        score += when {
            m == "gemini-helium" -> 12_000
            m.contains("helium") -> 11_000
            m.contains("gemini-4") || m.contains("neon") || m.contains("carbon") || m.contains("hydrogen") -> 9_000
            m.contains("gemini-3") -> 7_000
            else -> 0
        }
        val verMatch = VERSION_REGEX.find(m)
        if (verMatch != null) {
            val major = verMatch.groupValues[1].toIntOrNull() ?: 0
            val minor = verMatch.groupValues[2].toIntOrNull() ?: 0
            score += major * 500 + minor * 40
        }
        if (m.contains("pro")) score += 25
        if (m.contains("flash") && !m.contains("lite")) score += 20
        if (m.contains("flash-lite")) score += 10
        if (m.contains("latest")) score += 15
        if (m.contains("preview") || m.contains("exp")) score -= 8
        if (m.contains("tts") || m.contains("image") || m.contains("audio") || m.contains("robotics")) score -= 5_000
        return score
    }

    private fun postGenerateContent(
        apiKey: String,
        model: String,
        body: JSONObject,
        useGrounding: Boolean,
        thinkingLevel: ThinkingLevel,
        fallback: Boolean
    ): CoachResult {
        val encodedModel = URLEncoder.encode(model, "UTF-8")
        val endpoint = "$BASE_URL/$encodedModel:generateContent?key=${URLEncoder.encode(apiKey, "UTF-8")}"
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val rawResponse = stream?.let { s ->
                BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()

            if (code in 200..299) {
                val text = extractResponseText(rawResponse)
                if (text.isBlank()) {
                    CoachResult.Error("Gemini trả về nội dung trống (có thể hết maxOutputTokens khi Thinking cao). Hãy thử mức Trung bình hoặc gửi lại.", code)
                } else {
                    CoachResult.Success(
                        text = text,
                        model = model,
                        usedGrounding = useGrounding,
                        thinkingLevel = thinkingLevel,
                        fallbackNoThinking = fallback
                    )
                }
            } else {
                CoachResult.Error(formatHttpError(code, rawResponse), code)
            }
        } catch (_: SocketTimeoutException) {
            CoachResult.Error("Hết thời gian chờ (timeout 60s). Thử hạ mức suy luận xuống Nhanh/Cân bằng rồi gửi lại.")
        } catch (_: UnknownHostException) {
            CoachResult.Error("Không có kết nối Internet. Vui lòng kiểm tra Wi-Fi/4G.")
        } catch (e: Exception) {
            CoachResult.Error("Lỗi kết nối AI: ${e.message ?: "không xác định"}")
        } finally {
            conn?.disconnect()
        }
    }

    internal fun extractResponseText(rawJson: String): String {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val content = first.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            // Bỏ qua suy nghĩ nội bộ (part.thought == true) để không rò rỉ lên UI
            if (part.optBoolean("thought", false)) continue
            val t = part.optString("text", "")
            if (t.isNotEmpty()) {
                if (sb.isNotEmpty()) sb.append("\n")
                sb.append(t)
            }
        }
        return sb.toString().trim()
    }

    private fun formatHttpError(code: Int, rawBody: String): String {
        val apiMsg = try {
            JSONObject(rawBody).optJSONObject("error")?.optString("message", "").orEmpty()
        } catch (_: Exception) {
            ""
        }
        return when (code) {
            400, 401, 403 -> "Sai API Key hoặc tham số/model không hợp lệ (HTTP $code). ${apiMsg.take(160)}"
            404 -> "Không tìm thấy model đã chọn (HTTP 404). Hãy bấm 'Tải danh sách Model từ API'."
            429 -> "Đã chạm giới hạn lượt gọi Gemini (HTTP 429). Chờ vài giây hoặc đổi model khác."
            else -> "Lỗi máy chủ Gemini (HTTP $code). ${apiMsg.take(160)}"
        }.trim()
    }

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val DEFAULT_MODEL = "gemini-helium"
        const val MAX_OUTPUT_TOKENS = 4096
        private const val MAX_MODEL_PAGES = 3
        private val VERSION_REGEX = Regex("gemini-(\\d+)(?:\\.(\\d+))?")
    }
}
