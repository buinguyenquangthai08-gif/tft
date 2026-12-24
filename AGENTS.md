# AGENTS.md — Ràng buộc bắt buộc cho dự án TFT Companion (1-Tap AI Vision & Emblem Coach)

## 1. An toàn & Tuân thủ 100% cơ chế thụ động
- Chỉ dùng cơ chế thụ động: chụp màn hình theo sự kiện (`MediaProjection` on-demand 1 frame) + cửa sổ nổi (`SYSTEM_ALERT_WINDOW`).
- Tuyệt đối KHÔNG đọc bộ nhớ game, inject/hook API, dùng Root/Shizuku, auto-tap hay `AccessibilityService`.

## 2. Công nghệ, Build & Ngân sách RAM (< 60 MB PSS chạy nền)
- Android Kotlin, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, **AGP 8.x** + **JDK 17**.
- Tên ứng dụng: `TFT Companion` | `applicationId`: `com.tftcompanion.overlay`.
- Thuần `View` / `Canvas` / XML nhẹ và Android SDK sẵn có. **KHÔNG** dùng Compose, AppCompat, Material, Retrofit, OkHttp, Gson, Moshi, Glide, Room, OpenCV hay ML Kit.
- **On-Demand Capture Zero-Leak**: `ImageReader(maxImages = 2)`, scale cạnh dài `<= 1280px`, nén JPEG `quality = 80`, luôn `image.close()`, `bitmap.recycle()` và giải phóng `ByteArray` ngay trong `finally`.
- **`MatchSessionMemory`**: chỉ lưu tối đa 6 lượt **TEXT** gần nhất trong RAM; TUYỆT ĐỐI không lưu ảnh JPEG cũ.
- **Focus bàn phím `WindowManager`**: mặc định `CoachPanelView` luôn giữ `FLAG_NOT_FOCUSABLE`; chỉ tạm gỡ khi người dùng chạm `EditText` và gắn lại ngay khi Gửi / Xong / Thu gọn / Đổi tab.

## 3. Ràng buộc MediaProjection (Android 14 / 15 — targetSdk 35)
- `CaptureService` khai báo `foregroundServiceType="specialUse|mediaProjection"` (kèm `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`).
- Cho phép mở Bong Bóng Nổi (`specialUse`) trước khi cấp quyền chụp màn hình.
- Khi nâng cấp sang `mediaProjection`, bắt buộc gọi `startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)` **trước** `getMediaProjection()`, và đăng ký `MediaProjection.Callback` **trước** `createVirtualDisplay()`.
- Token `MediaProjection` là dùng 1 lần — KHÔNG lưu cache qua restart, KHÔNG khởi động từ `BOOT_COMPLETED`.

## 4. Pipeline dữ liệu (Set 19+ Live Patch)
- `scripts/compact_cdragon.py` tự động đọc Riot Data Dragon TFT Unreal mới nhất và so sánh với CommunityDragon (`setData` `^TFTSet(\d+)$`), luôn chọn mùa cao nhất (`>= 19`, không hardcode).
- Xuất duy nhất `data/tft_static.min.json` (< 250 KB, copy bản sẵn vào `app/src/main/assets/tft_static.min.json`): `patch`, `setNumber`, `setName`, `emblems`, `unlockableChampions`, `updatedAt`.
- Kiểm thử Python bắt buộc FAIL nếu `setNumber < 19` hoặc `len(emblems) < 15`.
- `.github/workflows/update-data.yml` chạy hàng ngày, auto-commit gắn `[skip ci]`.

## 5. AI Coach Engine
- `TftCoachPrompt.kt` giữ nguyên văn 100% TFT Challenger Engine (Live Patch Grounding, Strict Unlock Whitelist, 6 cổng kiểm toán, Toán học trang bị Zero-Overlap).
- `GeminiCoachClient.kt` thuần `HttpURLConnection` + `org.json`: mặc định `gemini-helium` + Google Search Grounding BẬT, tải danh sách model động qua `GET /v1beta/models`, hỗ trợ `thinkingConfig` (`Low` / `Medium` / `High` kèm tự fallback bỏ `thinkingConfig` khi HTTP 400), lọc bỏ part `thought == true`, `maxOutputTokens = 4096`.

## 6. CI/CD bắt buộc
- `.github/workflows/build-apk.yml` chạy trên `ubuntu-latest` + JDK 17: `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, upload artifact `app-debug.apk`.
