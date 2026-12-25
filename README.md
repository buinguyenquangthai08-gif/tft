# TFT Companion (v4.0 — Rust Native Core + Zero-Rebuild UI)

Ứng dụng Android hỗ trợ **Đấu Trường Chân Lý (TFT Mobile Set 19 — Patch 19.2b+)** với **lõi tính toán Rust Native (`libtft_core.so` qua JNI)** và **vỏ Android Kotlin siêu mỏng (Zero-Rebuild View Pooling)**, chạy **100% Offline**, **Zero-API**, **Zero-MediaProjection**, chỉ **1 quyền lớp phủ `SYSTEM_ALERT_WINDOW`**, mục tiêu **RAM PSS < 30–35 MB**.

## Kiến trúc nổi bật v4.0
- **Lõi Rust (`rust_core/`):** 0 crate ngoài (`std` thuần + bitmask `u64`/`u128` + Beam Search `Copy` stack nodes), biên dịch release stripped ARM64 (`< 1 MB`), cầu nối JNI `jbyteArray` UTF-8 thô (`NativeTftCore.kt`).
- **Zero-Rebuild Anti-Lag UI:** Toàn bộ lưới chip (20 Ấn, 122 Đồ, 94 Tướng, 32 Mở Khóa, 8 Kỳ Ngộ, Stage/Cấp/Máu) được tạo 1 lần duy nhất; chạm nút chỉ đổi text/background tại chỗ (`< 16ms`). Mọi lời gọi Rust JNI chạy trên 1 luồng nền `ExecutorService` (`30ms` debounce).
- **Parameterized Augment Engine (`paramType != NONE`):** Khi chốt lõi có tham số con, Tab 1 tự mở khung cấu hình ngay dưới thẻ lõi và truyền thẳng xuống Rust:
  - `PICK_CHAMPION_1COST` (`Chờ Đợi Xứng Đáng`, `Tự Lập Đội` — 14 tướng 1g mở sẵn; chọn `Ziggs` tự gợi ý mở `Kobuko`!).
  - `PICK_CHAMPION_2COST` (`Chờ Đợi Xứng Đáng II` — 13 tướng 2g mở sẵn; chọn `Annie` tự gợi ý mở `Tibbers`!).
  - `PICK_CHAMPION_AND_EMBLEM`, `TRAIT_LADDER` (3 cụm: Ấn + Mốc `2..14` + Nhánh A/B/C), `PICK_EMBLEMS` (`We Stick Together` `+25% AS`), **7 `HERO_AUGMENT`** (ghi đè đồ Tank → đồ Carry!), `PRISMATIC_TOUR_QUEST`, `PICK_ARTIFACT`, `PICK_5COST_PAIR`.
- **4 Tab + Mini-HUD:** `1. Đầu Trận & Lõi` → `2. Ấn, Đồ & Sân` → `3. Chốt Bài Top 1` → `4. Công Cụ VIP` (Matchup Tracker `4/3/2/1`, Roll Odds DP Cấp 1–11, Bách Khoa Hũ Thưởng 19.2b & 32 Mở Khóa).

## Dữ liệu & Kiểm thử
- **51 đội hình** (gồm đủ 7 Hero Augment + 5 Worth the Wait rerolls), **94 tướng**, **50 tộc/hệ** (27 thường / 23 độc nhất), **20 Ấn**, **122 trang bị**, **346 lõi nâng cấp FULL mô tả**, **8 Kỳ Ngộ**, **5 Nhiệm Vụ Kim Cương 19.2b**, **6 bảng hũ thưởng**, bảng **Roll Odds Cấp 1–11**.
- Kiểm thử bắt buộc:
  - Python: `scripts/tests/test_pipeline.py` (3/3)
  - Rust: **6 bộ test** (`test_worth_the_wait_parameterized`, `test_hero_augment_override`, `test_trait_ladder_full_branches`, `test_smeech_unlock_all_comps`, `test_unlimited_items_and_craft_solver`, `test_emblem_swapper_and_whitelist_and_vip`)
  - Kotlin: **7 bộ test JVM** + CI GitHub Actions cross-compile `aarch64-linux-android` → `app-debug.apk`.