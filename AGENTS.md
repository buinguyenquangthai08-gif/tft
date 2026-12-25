# AGENTS.md — Ràng buộc bắt buộc cho dự án TFT Companion (v4.0 — Rust Native Core + Zero-Rebuild UI)

## 1. An toàn & Tuân thủ 100% cơ chế thụ động
- Chỉ dùng **1 quyền lớp phủ `SYSTEM_ALERT_WINDOW`** (cùng `INTERNET` **duy nhất** khi người dùng chủ động bấm đồng bộ JSON bản vá ở `MainActivity`).
- Tuyệt đối KHÔNG dùng `MediaProjection`, chụp màn hình, API AI, đọc bộ nhớ game, inject/hook, Root/Shizuku, auto-tap hay `AccessibilityService`.

## 2. Công nghệ, Build & Ngân sách RAM (< 30–35 MB PSS chạy nền)
- **Lõi tính toán Rust (`rust_core/`)**: thuần Rust `std` (0 crate ngoài), bitmask `u64`/`u128` + mảng tĩnh trên stack, biên dịch release (`opt-level = "z"`, `lto = true`, `strip = true`, `panic = "abort"`) thành `app/src/main/jniLibs/arm64-v8a/libtft_core.so` (`< 1 MB`), kết nối Android qua JNI `jbyteArray` UTF-8 thô (`NativeTftCore.kt`, tránh lỗi Modified-UTF-8 emoji trên ART).
- **Vỏ Android Kotlin mỏng**: `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, **AGP 8.7.3** + **JDK 17**, `applicationId`: `com.tftcompanion.overlay`.
- Thuần `View` / `Canvas` / `GridLayout` nhẹ, `MiniJson` thuần Kotlin và Android SDK sẵn có. **KHÔNG** dùng Compose, AppCompat, Material, Retrofit, OkHttp, Gson, Moshi, Glide, Room, OpenCV hay ML Kit.
- **Zero-Rebuild Anti-Lag**: Toàn bộ lưới chip (20 Ấn, 122 Đồ, 94 Tướng, 32 Mở Khóa, 8 Kỳ Ngộ, Stage/Cấp/Máu) được khởi tạo 1 lần duy nhất; mỗi cú chạm chỉ cập nhật text/background tại chỗ (`< 16ms` Main Thread). Gọi Rust JNI trên 1 `ExecutorService` nền kèm debounce `30ms`.
- `OverlayService` chỉ khai báo `foregroundServiceType="specialUse"` (kèm `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`).
- **Focus bàn phím `WindowManager`**: mặc định `CoachPanelView` luôn giữ `FLAG_NOT_FOCUSABLE`; chỉ tạm gỡ khi chạm ô tìm không dấu `EditText` (kèm nút xóa nhanh `×`) và gắn lại ngay khi bấm Xong / Thu gọn / Đổi tab.

## 3. Giao diện 4 Tab + Mini-HUD & Luật Tương Tác Không Giới Hạn
- `BubbleView` (~44dp, **chỉ chạm 1 lần**), `MiniHudStripView` (Zero-Rebuild, ghim góc trên, đồng bộ 2 chiều với Tab 2).
- Thứ tự 4 Tab bắt buộc: `1. Đầu Trận & Lõi` → `2. Ấn, Đồ & Sân` → `3. Chốt Bài Top 1` → `4. Công Cụ VIP`.
- Sticky Bottom Bar trên cả Tab 1 & Tab 2; nút `🔄 Ván mới` xác nhận 2 bước (2.5s).
- **Parameterized Augment Engine (`paramType != NONE`)**: tự mở khung chọn tham số con ngay dưới thẻ lõi đã chốt ở Tab 1 (`PICK_CHAMPION_1COST`, `PICK_CHAMPION_2COST`, `PICK_CHAMPION_AND_EMBLEM`, `TRAIT_LADDER` 3 cụm tick, `PICK_EMBLEMS`, `HERO_AUGMENT`, `PRISMATIC_TOUR_QUEST`, `PICK_ARTIFACT`, `PICK_5COST_PAIR`) và truyền thẳng xuống Rust Core.
- **Zero-Limit**: Trang bị (tối đa 9/món, chạm chip luôn `+1`), Ấn (không giới hạn, chạm chip luôn `+1`), Tướng (`1★→2★→3★`, giữ nguyên `3★`), giảm/xóa tập trung ở hàng tag (`−`/`×`). Comparator 3 lựa chọn: món thứ 4 tự thay #3, có nút `✅ Chốt chọn` & FULL mô tả không cắt `...`.

## 4. Lõi Rust Deterministic Engine (`rust_core/src/`)
- `trait_math.rs`: bitmask `u64` (27 Hệ Thường vs 23 Hệ Độc Nhất; `K/DA` theo sao; `Baron Nashor = 2 slot`; `Sona` Producer).
- `max_trait_solver.rs`: Beam Search `Copy` stack nodes (`solve_smeech_unlock_board` và `solve_trait_ladder` 3 nhánh `A/B/C`).
- `craft_solver.rs`: giải túi mảnh đồ không giới hạn, tôn trọng `forbidden_items` & `We Stick Together` `+25% AS`.
- `solver.rs`: Style-Agnostic Max-EV + 6 cổng kiểm toán + Parameterized Augment Engine + khóa chéo `Akali K/DA ↔ TD` + gợi ý `Vladimir` đích danh Tank chính + `Hitmaker Big Shot`.
- `vip_tools.rs`: `predict_next_opponents` (4/3/2/1 + reset khi bị loại) & `calculate_roll_odds` (DP chính xác Cấp 1–11, 1g–7g).
- `jni_bridge.rs`: raw UTF-8 `jbyteArray` bridge (`initBrainNative`, `evaluateStateNative`, `calcRollOddsNative`, `predictMatchupsNative`).

## 5. Dữ liệu & Kiểm thử bắt buộc
- `scripts/compact_cdragon.py` + `scripts/build_meta_brain.py` + `scripts/hero_and_reroll_comps.py` (Set `>= 19`, 94 tướng, 32 mở khóa, `paramType` trên lõi, `schemaVersion = 3`, FULL mô tả, **51 comps** gồm 7 Hero Augment + 5 Worth the Wait rerolls, 8 encounters, 5 Prismatic Tour quests 19.2b, 6 cashout tables, roll odds 1–11 tổng = 100%).
- Bắt buộc PASS: Python schema tests + đủ **6 bộ Rust tests** (`test_worth_the_wait_parameterized`, `test_hero_augment_override`, `test_trait_ladder_full_branches`, `test_smeech_unlock_all_comps`, `test_unlimited_items_and_craft_solver`, `test_emblem_swapper_and_whitelist_and_vip`) + đủ **7 bộ Kotlin Unit Tests**.
- `.github/workflows/build-apk.yml`: chạy `cargo test --release`, cross-compile `aarch64-linux-android` → `app/src/main/jniLibs/arm64-v8a/libtft_core.so` (`< 1 MB`), chạy `./gradlew testDebugUnitTest assembleDebug` và xuất `app-debug.apk`.
