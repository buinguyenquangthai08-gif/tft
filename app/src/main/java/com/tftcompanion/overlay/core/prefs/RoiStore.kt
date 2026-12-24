package com.tftcompanion.overlay.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.tftcompanion.overlay.core.model.NormalizedRect
import com.tftcompanion.overlay.core.model.RoiConfig
import com.tftcompanion.overlay.core.model.RoiPreset

/**
 * Lưu trữ cấu hình ROI tỷ lệ phần trăm (0.0..1.0) và tùy chọn debug trong SharedPreferences.
 * Tự động nâng cấp từ schema v1 (layout PC cũ) lên v2 (layout TFT Mobile) và mặc định ẨN 100% khung debug ROI.
 */
class RoiStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        val savedVersion = prefs.getInt(KEY_SCHEMA_VERSION, 1)
        if (savedVersion < RoiConfig.SCHEMA_VERSION) {
            val mobileDefault = RoiConfig.preset(RoiPreset.MOBILE_20_9)
            save(mobileDefault)
            prefs.edit()
                .putInt(KEY_SCHEMA_VERSION, RoiConfig.SCHEMA_VERSION)
                .putBoolean(KEY_SHOW_DEBUG_ROI_GUIDES, false)
                .apply()
        }
    }

    fun load(): RoiConfig {
        val d = RoiConfig.preset(RoiPreset.MOBILE_20_9)
        return RoiConfig(
            roundStage = NormalizedRect.deserialize(prefs.getString("round_stage", null)) ?: d.roundStage,
            gold = NormalizedRect.deserialize(prefs.getString("gold", null)) ?: d.gold,
            levelXp = NormalizedRect.deserialize(prefs.getString("level_xp", null)) ?: d.levelXp,
            items = NormalizedRect.deserialize(prefs.getString("items", null)) ?: d.items,
            traits = NormalizedRect.deserialize(prefs.getString("traits", null)) ?: d.traits,
            boardDamage = NormalizedRect.deserialize(prefs.getString("board_damage", null)) ?: d.boardDamage,
            shop = List(RoiConfig.SHOP_COUNT) { idx ->
                NormalizedRect.deserialize(prefs.getString("shop_$idx", null)) ?: d.shop[idx]
            },
            augments = List(RoiConfig.AUGMENT_COUNT) { idx ->
                NormalizedRect.deserialize(prefs.getString("augment_$idx", null)) ?: d.augments[idx]
            }
        )
    }

    fun save(config: RoiConfig) {
        prefs.edit().apply {
            putInt(KEY_SCHEMA_VERSION, RoiConfig.SCHEMA_VERSION)
            putString("round_stage", config.roundStage.normalized().serialize())
            putString("gold", config.gold.normalized().serialize())
            putString("level_xp", config.levelXp.normalized().serialize())
            putString("items", config.items.normalized().serialize())
            putString("traits", config.traits.normalized().serialize())
            putString("board_damage", config.boardDamage.normalized().serialize())
            config.shop.forEachIndexed { idx, rect ->
                putString("shop_$idx", rect.normalized().serialize())
            }
            config.augments.forEachIndexed { idx, rect ->
                putString("augment_$idx", rect.normalized().serialize())
            }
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

    /**
     * Mặc định LUÔN false (ẩn 100% khung nét đứt ROI khi chạy overlay trong game).
     * Chỉ bật khi người dùng gạt công tắc Debug thủ công trong Cài đặt.
     */
    var showDebugRoiGuides: Boolean
        get() = prefs.getBoolean(KEY_SHOW_DEBUG_ROI_GUIDES, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SHOW_DEBUG_ROI_GUIDES, value).apply()
        }

    companion object {
        private const val PREFS_NAME = "tft_companion_prefs"
        private const val KEY_SCHEMA_VERSION = "roi_schema_version"
        private const val KEY_INTERVAL_MS = "capture_interval_ms"
        private const val KEY_SHOW_DEBUG_ROI_GUIDES = "show_debug_roi_guides"

        // Tương ứng ~0.7 FPS (nằm gọn trong yêu cầu 0.5–1 FPS)
        const val DEFAULT_INTERVAL_MS = 1400L
        const val MIN_INTERVAL_MS = 1000L
        const val MAX_INTERVAL_MS = 2000L
    }
}
