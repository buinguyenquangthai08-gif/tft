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
import java.net.UnknownHostException

/**
 * Client gọi trực tiếp Gemini REST API bằng `HttpURLConnection` + `org.json` (0 thư viện mạng ngoài).
 * Hỗ trợ: Vision JPEG inline_data, Google Search Grounding, System Instruction và nhớ ngữ cảnh text.
 */
class GeminiCoachClient {

    suspend fun askCoach(
        apiKey: String,
        model: String,
        useGrounding: Boolean,
        history: List<ChatTurn>,
        promptText: String,
        jpegBytes: ByteArray? = null
    ): CoachResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext CoachResult.Error("Chưa nhập Gemini API Key. Hãy mở app TFT Companion để cấu hình.")
        }
        val cleanModel = model.trim().ifEmpty { DEFAULT_MODEL }

        val payload = buildRequestJson(
            systemPrompt = TftCoachPrompt.SYSTEM_PROMPT,
            useGrounding = useGrounding,
            history = history,
            promptText = promptText,
            jpegBytes = jpegBytes
        )

        postGenerateContent(cleanKey, cleanModel, payload, useGrounding)
    }

    suspend fun testConnection(apiKey: String, model: String): CoachResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext CoachResult.Error("Vui lòng nhập Gemini API Key trước khi kiểm tra.")
        }
        val cleanModel = model.trim().ifEmpty { DEFAULT_MODEL }

        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", "Trả lời ngắn gọn: OK")))
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.0)
                    put("maxOutputTokens", 16)
                }
            )
        }
        postGenerateContent(cleanKey, cleanModel, body, useGrounding = false)
    }

    private fun buildRequestJson(
        systemPrompt: String,
        useGrounding: Boolean,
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
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.25)
                    put("maxOutputTokens", 2048)
                }
            )
        }
    }

    private fun postGenerateContent(
        apiKey: String,
        model: String,
        body: JSONObject,
        useGrounding: Boolean
    ): CoachResult {
        val endpoint = "$BASE_URL/$model:generateContent?key=$apiKey"
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 45_000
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
            } ?: ""

            if (code in 200..299) {
                val text = extractResponseText(rawResponse)
                if (text.isBlank()) {
                    CoachResult.Error("Gemini trả về nội dung trống. Hãy thử bấm gửi lại.", code)
                } else {
                    CoachResult.Success(text = text, model = model, usedGrounding = useGrounding)
                }
            } else {
                CoachResult.Error(formatHttpError(code, rawResponse), code)
            }
        } catch (_: SocketTimeoutException) {
            CoachResult.Error("Hết thời gian chờ (timeout 45s). Mạng yếu hoặc Google Search đang chậm, hãy thử lại.")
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
            400, 401, 403 -> "Sai API Key hoặc model không được phép (HTTP $code). ${apiMsg.take(120)}"
            404 -> "Không tìm thấy model đã chọn (HTTP 404). Hãy kiểm tra tên model."
            429 -> "Đã chạm giới hạn lượt gọi Gemini (HTTP 429). Chờ vài giây hoặc đổi model khác."
            else -> "Lỗi máy chủ Gemini (HTTP $code). ${apiMsg.take(120)}"
        }.trim()
    }

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val DEFAULT_MODEL = "gemini-2.5-flash"
    }
}
