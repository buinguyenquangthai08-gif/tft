# AGENTS.md — Ràng buộc bắt buộc cho dự án TFT Companion

Tệp này lưu toàn bộ nguyên tắc kỹ thuật và bảo mật **bắt buộc** cho ứng dụng Android **TFT Companion** (`com.tftcompanion.overlay`). Mọi thay đổi mã nguồn ở cả 4 giai đoạn phải tuân thủ nghiêm ngặt.

## 1. An toàn & Tuân thủ 100% cơ chế thụ động
- **Chỉ dùng cơ chế thụ động**: chụp màn hình theo sự kiện (`MediaProjection` 1 chạm hoặc chu kỳ `0.5–1 FPS` có skip khung hình trùng) + cửa sổ nổi (`SYSTEM_ALERT_WINDOW`).
- **Tuyệt đối KHÔNG**:
  - Đọc/can thiệp bộ nhớ tiến trình game.
  - Inject code, hook API game, dùng Root/Shizuku để đọc dữ liệu game.
  - Auto-tap, tự động mua tướng, dùng `AccessibilityService` để điều khiển thao tác chạm.

## 2. Công nghệ, Build & Hiệu năng siêu nhẹ (< 80 MB RAM chạy nền)
- Ngôn ngữ & SDK: Android Kotlin, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`.
- Build stack ổn định cho `ubuntu-latest` CI: **AGP 8.x** + **JDK 17** (`sourceCompatibility/targetCompatibility = 17`, `jvmTarget = "17"`).
- Tên ứng dụng: `TFT Companion` | `applicationId`: `com.tftcompanion.overlay`.
- **UI/Overlay siêu nhẹ**: ưu tiên thuần `View` / `Canvas` và Android SDK sẵn có. **KHÔNG** dùng Jetpack Compose, AppCompat, Material Components, Retrofit, OkHttp, Gson, Moshi, Glide, Room hay OpenCV.
- **Quản lý bộ nhớ ảnh chặt chẽ**:
  - `ImageReader` dùng `maxImages = 2`, luôn gọi `image.close()` trong `finally`.
  - Mọi thao tác frame-diff / dHash / Histogram ưu tiên đọc trực tiếp `ByteBuffer` của `Image.Plane[0]` (tính cả `rowStride` và `pixelStride`) để tránh cấp phát `Bitmap`.
  - Mọi `Bitmap` tạm sinh ra để crop/OCR **bắt buộc** gọi `bitmap.recycle()` ngay sau khi xử lý xong (trong `try/finally`).
  - Nạp ảnh nền Calibration bằng `inSampleSize` + `RGB_565` (giảm 50% RAM).
- **Lớp phủ xuyên chạm**:
  - `OverlayCanvasView` (nơi vẽ badge điểm Lõi & khung đánh dấu Shop) **bắt buộc** gắn `WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE`.
  - Chỉ `BubbleView` và `MiniPanelView` được phép nhận sự kiện chạm (và luôn giữ `FLAG_NOT_FOCUSABLE` để không chiếm focus bàn phím/nút Back của game).

## 3. Ràng buộc MediaProjection (Android 14 / 15 — targetSdk 35)
- Khai báo `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS`, `android:foregroundServiceType="mediaProjection"`.
- Bắt buộc gọi `startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)` **trước** khi gọi `getMediaProjection()`.
- Bắt buộc đăng ký `MediaProjection.Callback` **trước** khi gọi `createVirtualDisplay()`.
- Xử lý `onCapturedContentResize(width, height)` bằng `virtualDisplay.resize(...)` + `setSurface(...)` (không gọi `createVirtualDisplay()` lần thứ hai).
- Consent token của `MediaProjection` trên Android 14+ là **dùng 1 lần**: KHÔNG lưu cache qua restart, KHÔNG khởi động từ `BOOT_COMPLETED`.

## 4. Tọa độ ROI & Calibration
- Mọi vùng quét ROI (**3 thẻ Lõi Nâng Cấp**, **5 ô Shop**, **Kho Đồ**, **Thanh Vòng/Vàng**) bắt buộc lưu dưới dạng tọa độ tỷ lệ phần trăm chuẩn hóa `0.0f..1.0f` để tương thích mọi tỷ lệ màn hình.
- `CalibrationActivity` bắt buộc chạy xoay ngang (`sensorLandscape`) và có nút chọn ảnh chụp màn hình từ Thư viện qua **System Photo Picker** (`ACTION_PICK_IMAGES` / fallback `ACTION_OPEN_DOCUMENT`, không xin quyền đọc toàn bộ bộ nhớ ảnh) làm ảnh nền để người dùng kéo căn chỉnh 4 nhóm ROI trùng khít giao diện TFT thật.
- Hỗ trợ chuẩn hóa display cutout (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`).

## 5. Pipeline dữ liệu (Giai đoạn 2) & Vision (Giai đoạn 3)
- **CommunityDragon**: GitHub Actions (`scripts/compact_cdragon.py`) tải `vi_vn.json` + `en_us.json`, lọc gọn thành `tft_static.min.json` (**< 500 KB**), **tính sẵn chữ ký `dHash + Color Histogram`** của icon mảnh đồ & Ấn vào file JSON rút gọn (app không tải hàng trăm PNG lẻ). Trên điện thoại có fallback streaming `android.util.JsonReader` (không nạp toàn bộ file ~23.7 MB vào DOM heap).
- **Thống kê meta**: tách riêng `data/meta_stats.json` theo schema chuẩn trong `data/schema/meta_stats.schema.json`. Script `scripts/update_meta.py` thiết kế dạng module (dễ cắm `RIOT_API_KEY` qua GitHub Secrets hoặc nguồn khác mà không sửa code Android).
- **ML Kit OCR**: dùng bản **unbundled** (`com.google.android.gms:play-services-mlkit-text-recognition`), chuẩn hóa bỏ dấu tiếng Việt (NFD + `đ -> d`) kèm fuzzy matching cả `vi_vn` và `en_us`.

## 6. CI/CD bắt buộc
- Duy trì `.github/workflows/build-apk.yml` chạy trên `ubuntu-latest` với JDK 17.
- Mỗi lần push code: chạy unit test JVM (`./gradlew testDebugUnitTest`), biên dịch debug APK (`./gradlew assembleDebug`), và upload artifact tên `app-debug.apk`.
- Trước khi push các thay đổi Android, chạy kiểm tra Gradle test và `assembleDebug` cục bộ pass.

## 7. Lộ trình 4 giai đoạn
1. **GĐ 1 (MVP)**: `AGENTS.md`, khung Kotlin AGP 8.x, `CaptureService` MediaProjection Android 14/15, `FrameDiffer`, `BubbleView` + `MiniPanelView` + `OverlayCanvasView` xuyên chạm, `CalibrationActivity` có System Photo Picker, unit test, workflow `build-apk.yml`.
2. **GĐ 2 (Data Pipeline)**: schema `meta_stats.json`, `scripts/update_meta.py` dạng module, `scripts/compact_cdragon.py` (kèm `dHash + Histogram` icon), workflow `update-data.yml`, `CDragonRepository` (fallback `JsonReader`) + `MetaRepository`.
3. **GĐ 3 (On-Device Vision)**: ML Kit OCR unbundled, `TextNorm` + `FuzzyMatcher` VI/EN, `IconMatcher` dHash + Color Histogram thuần Kotlin.
4. **GĐ 4 (Tính năng VIP)**: chấm điểm Lõi/Tạo Tác đè lên thẻ, tìm bài theo Đồ/Ấn (phạt trùng chỉ số), ghim đội hình mini tự đánh dấu Shop, Matchup Tracker.
