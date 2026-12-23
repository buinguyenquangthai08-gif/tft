package com.tftcompanion.overlay.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.tftcompanion.overlay.core.model.NormalizedRect
import com.tftcompanion.overlay.core.model.RoiConfig
import com.tftcompanion.overlay.core.model.RoiPreset

/**
 * Lưu trữ cấu hình ROI tỷ lệ phần trăm (0.0..1.0) trong SharedPreferences (0 dependency).
 */
class RoiStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): RoiConfig {
        val defaultCfg = RoiConfig.preset(RoiPreset.RATIO_20_9)
        val augments = List(RoiConfig.AUGMENT_COUNT) { idx ->
            NormalizedRect.deserialize(prefs.getString("augment_$idx", null))
                ?: defaultCfg.augments[idx]
        }
        val shop = List(RoiConfig.SHOP_COUNT) { idx ->
            NormalizedRect.deserialize(prefs.getString("shop_$idx", null))
                ?: defaultCfg.shop[idx]
        }
        val items = NormalizedRect.deserialize(prefs.getString("items", null)) ?: defaultCfg.items
        val roundGold = NormalizedRect.deserialize(prefs.getString("round_gold", null)) ?: defaultCfg.roundGold
        return RoiConfig(augments, shop, items, roundGold)
    }

    fun save(config: RoiConfig) {
        prefs.edit().apply {
            config.augments.forEachIndexed { idx, rect ->
                putString("augment_$idx", rect.normalized().serialize())
            }
            config.shop.forEachIndexed { idx, rect ->
                putString("shop_$idx", rect.normalized().serialize())
            }
            putString("items", config.items.normalized().serialize())
            putString("round_gold", config.roundGold.normalized().serialize())
            apply()
        }
    }

    fun reset(preset: RoiPreset): RoiConfig {
        val cfg = RoiConfig.preset(preset)
        save(cfg)
        return cfg
    }

    var captureIntervalMs: Long
        get() = prefs.getLong(KEY_INTERVAL_MS, DEFAULT_INTERVAL_MS)
            .coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        set(value) {
            prefs.edit().putLong(KEY_INTERVAL_MS, value.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)).apply()
        }

    var showRoiGuides: Boolean
        get() = prefs.getBoolean(KEY_SHOW_ROI_GUIDES, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_ROI_GUIDES, value).apply()
        }

    companion object {
        private const val PREFS_NAME = "tft_companion_prefs"
        private const val KEY_INTERVAL_MS = "capture_interval_ms"
        private const val KEY_SHOW_ROI_GUIDES = "show_roi_guides"

        // Tương ứng ~0.7 FPS (nằm gọn trong yêu cầu 0.5–1 FPS)
        const val DEFAULT_INTERVAL_MS = 1400L
        const val MIN_INTERVAL_MS = 1000L
        const val MAX_INTERVAL_MS = 2000L
    }
}
