package com.tftcompanion.overlay.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.tftcompanion.overlay.coach.ThinkingLevel

/**
 * Lưu cấu hình Gemini API Coach trong SharedPreferences (0 dependency).
 * KHÔNG lưu consent token của MediaProjection tại đây.
 */
class CoachPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_API_KEY, value.trim()).apply()
        }

    var modelName: String
        get() = prefs.getString(KEY_MODEL, DEFAULT_MODEL)?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL
        set(value) {
            val cleaned = value.trim().removePrefix("models/").ifBlank { DEFAULT_MODEL }
            prefs.edit().putString(KEY_MODEL, cleaned).apply()
        }

    var thinkingLevel: ThinkingLevel
        get() = ThinkingLevel.fromStored(prefs.getString(KEY_THINKING_LEVEL, ThinkingLevel.MEDIUM.apiLevel))
        set(value) {
            prefs.edit().putString(KEY_THINKING_LEVEL, value.apiLevel).apply()
        }

    var cachedModels: List<String>
        get() {
            val raw = prefs.getString(KEY_CACHED_MODELS, null).orEmpty()
            val list = raw.split(MODEL_DELIM)
                .map { it.trim().removePrefix("models/") }
                .filter { it.isNotEmpty() }
            return if (list.isNotEmpty()) list else DEFAULT_MODELS
        }
        set(value) {
            val cleaned = value
                .map { it.trim().removePrefix("models/") }
                .filter { it.isNotEmpty() }
                .distinct()
            prefs.edit().putString(KEY_CACHED_MODELS, cleaned.joinToString(MODEL_DELIM)).apply()
        }

    var useGrounding: Boolean
        get() = prefs.getBoolean(KEY_USE_GROUNDING, true)
        set(value) {
            prefs.edit().putBoolean(KEY_USE_GROUNDING, value).apply()
        }

    var preEnableScreenCapture: Boolean
        get() = prefs.getBoolean(KEY_PRE_ENABLE_CAPTURE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_PRE_ENABLE_CAPTURE, value).apply()
        }

    companion object {
        private const val PREFS_NAME = "tft_coach_prefs"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_MODEL = "gemini_model"
        private const val KEY_THINKING_LEVEL = "thinking_level"
        private const val KEY_CACHED_MODELS = "cached_models_csv"
        private const val KEY_USE_GROUNDING = "use_google_search_grounding"
        private const val KEY_PRE_ENABLE_CAPTURE = "pre_enable_screen_capture"
        private const val MODEL_DELIM = "\n"

        const val HELIUM_MODEL = "gemini-helium"
        const val DEFAULT_MODEL = HELIUM_MODEL

        val DEFAULT_MODELS = listOf(
            "gemini-helium",
            "gemini-4-neon",
            "gemini-4-carbon",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-2.5-flash",
            "gemini-2.5-pro"
        )
    }
}
