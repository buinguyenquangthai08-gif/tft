# AGENTS.md — Ràng buộc bắt buộc cho dự án TFT Companion (100% Offline Challenger Engine)

## 1. An toàn & Tuân thủ 100% cơ chế thụ động
- Chỉ dùng **1 quyền lớp phủ `SYSTEM_ALERT_WINDOW`** (cùng `INTERNET` **duy nhất** khi người dùng chủ động bấm đồng bộ JSON bản vá ở `MainActivity`).
- Tuyệt đối KHÔNG dùng `MediaProjection`, chụp màn hình, API AI, đọc bộ nhớ game, inject/hook, Root/Shizuku, auto-tap hay `AccessibilityService`.

## 2. Công nghệ, Build & Ngân sách RAM (< 40 MB PSS chạy nền)
- Android Kotlin, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, **AGP 8.7.x** + **JDK 17**.
- Tên ứng dụng: `TFT Companion` | `applicationId`: `com.tftcompanion.overlay`.
- Thuần `View` / `Canvas` / XML nhẹ, `MiniJson` thuần Kotlin và Android SDK sẵn có. **KHÔNG** dùng Compose, AppCompat, Material, Retrofit, OkHttp, Gson, Moshi, Glide, Room, OpenCV hay ML Kit.
- **Zero-API, Zero-Screen-Capture**: `OverlayService` chỉ khai báo `foregroundServiceType="specialUse"` (kèm `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`). Không lưu ảnh, không lịch sử mạng.
- **Focus bàn phím `WindowManager`**: mặc định `CoachPanelView` luôn giữ `FLAG_NOT_FOCUSABLE`; chỉ tạm gỡ khi người dùng chạm ô tìm không dấu `EditText` và gắn lại ngay khi bấm Xong / Thu gọn / Đổi tab.

## 3. Offline Deterministic Engine (`OfflineTftSolver` & `BoardAuditor`)
- Tính tức thì `< 30ms` ngay trên máy, không gọi mạng trong trận.
- Bắt buộc thực thi đủ **6 cổng kiểm toán**:
  1. `Strict Unlock Whitelist` (`OPEN` / `INSTANT_1_ROUND` / `EARLY_STACK`).
  2. `Endgame Purity` (`finalBoard` vs `temporaryHolders`).
  3. `Slot Check` (`targetLevel + extraSlot`, tính đúng `Baron Nashor = 2 slot`).
  4. `Zero-Dead-Emblem Dynamic Swapper` + tối ưu tướng cầm Ấn Rời.
  5. `Trait Math Verification` tính lại từ board cuối + tách `regularTraits` / `uniqueTraits`.
  6. `Zero-Overlap Item Auditor` (tự sinh cảnh báo `CẤM/NÉ` theo tướng, tộc & toàn đội).

## 4. Pipeline dữ liệu (Set 19+ Live Patch)
- `scripts/compact_cdragon.py` đọc Riot Data Dragon TFT mới nhất và so sánh với CommunityDragon (`setData` `^TFTSet(\d+)$`), luôn chọn mùa cao nhất (`>= 19`, không hardcode).
- Xuất `data/tft_static.min.json` (< 250 KB: `traits`, `emblems`, `champions`, `unlockableChampions`, `items`, `augments`) và `data/tft_meta_brain.json` (>= 25 bài meta thực chiến, `unlockGuide`, `augmentRatings`, `unitAntiOverlapRules`, `traitAntiOverlapRules`), copy sẵn vào `app/src/main/assets/`.
- Kiểm thử Python bắt buộc FAIL nếu `setNumber < 19`, `len(emblems) < 15`, `len(comps) < 25` hoặc có bất kỳ ID tướng/tộc/đồ/lõi nào lệch giữa hai file.
- `.github/workflows/update-data.yml` chạy hàng ngày, auto-commit gắn `[skip ci]`.

## 5. CI/CD bắt buộc
- `.github/workflows/build-apk.yml` chạy trên `ubuntu-latest` + JDK 17: `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, upload artifact `app-debug.apk`.
