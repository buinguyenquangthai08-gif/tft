package com.tftcompanion.overlay.core.prefs

import android.content.Context
import android.content.SharedPreferences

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
            val cleaned = value.trim().ifBlank { DEFAULT_MODEL }
            prefs.edit().putString(KEY_MODEL, cleaned).apply()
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
        private const val KEY_USE_GROUNDING = "use_google_search_grounding"
        private const val KEY_PRE_ENABLE_CAPTURE = "pre_enable_screen_capture"

        const val DEFAULT_MODEL = "gemini-2.5-flash"
        const val PRO_MODEL = "gemini-2.5-pro"
    }
}
