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

## 4. Bố cục TFT Mobile, Tọa độ ROI & Auto-Detect
- **Mặc định ẨN 100% khung nét đứt ROI** khi chạy overlay trong game. Chỉ vẽ giao diện VIP gọn đẹp (thẻ Gợi Ý Tier Lõi, viền sáng + badge "MUA" trên Shop) khi thực sự phát hiện đúng màn hình đó và **tự xóa ngay** khi đóng. Khung debug chỉ hiện khi bật thủ công trong Cài đặt.
- **Tự động nhận diện (không bắt kéo căn ROI Lõi/Shop thủ công)**:
  - **Lõi Nâng Cấp & Shop**: dùng ML Kit OCR lấy trực tiếp `boundingBox` (`Rect`) của dòng chữ, fuzzy match `vi_vn` + `en_us`, tự vẽ badge đè lên đúng vị trí thẻ/ô vừa quét.
  - **Board State siêu nhẹ (< 80 MB RAM)**: KHÔNG dùng model 3D nhận diện tướng đánh nhau. Quét icon 2D phẳng + số sao ở bảng **Sát Thương/Chống Chịu bên phải** (kết hợp cột **Tộc/Hệ bên trái**) bằng `dHash + Color Histogram`.
- Mọi vùng quét ROI phụ trợ/cố định lưu theo tọa độ tỷ lệ `0.0f..1.0f` đúng bố cục **TFT Mobile (landscape)**:
  - `Round/Stage` (thanh giữa trên cùng, tách riêng không gộp Vàng)
  - `Gold` (góc dưới phải)
  - `Level/XP` (góc dưới trái)
  - `Item Bench` (cột dọc sát mép trái từ trên xuống, hỗ trợ tối đa 2 cột dọc)
  - `Traits` (cột Tộc/Hệ bên trái)
  - `Board Damage` (bảng Sát thương/Chống chịu bên phải chứa icon 2D + số sao)
  - `Shop` (dải ngang **trên/giữa màn hình** khi mở Shop — không phải hàng chờ ở đáy!)
  - `Augments` (vùng tìm kiếm dự phòng ở giữa màn hình)
- `CalibrationActivity` bắt buộc chạy xoay ngang (`sensorLandscape`) và có nút chọn ảnh chụp màn hình từ Thư viện qua **System Photo Picker** (`ACTION_PICK_IMAGES` / fallback `ACTION_OPEN_DOCUMENT`, không xin quyền đọc toàn bộ bộ nhớ ảnh) làm ảnh nền.
- Hỗ trợ chuẩn hóa display cutout (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`).

## 5. Pipeline dữ liệu (Giai đoạn 2) & Vision (Giai đoạn 3)
- **CommunityDragon**: GitHub Actions (`scripts/compact_cdragon.py`) tự kiểm tra `setData` lấy mùa hiện tại cao nhất (không hardcode), tải `vi_vn.json` + `en_us.json`, xuất:
  - `data/tft_static.min.json` (**< 500 KB**): tướng, tộc/hệ, mảnh đồ, Ấn, trang bị ghép, Lõi nâng cấp (cả `vi` + `en`).
  - `data/icon_signatures.json`: chữ ký **`64-bit dHash + Color Histogram 16-bin`** (center-crop bỏ viền 12%) của cả **Mảnh đồ/Ấn** lẫn **Icon 2D Tướng** (từ `tileIcon`).
  - Trên điện thoại: `CDragonRepository` kiểm tra `ETag`, cache cục bộ và có fallback streaming `android.util.JsonReader` (không nạp toàn bộ file ~24 MB vào DOM heap).
- **Thống kê meta**: tách riêng `data/meta_stats.json` theo schema chuẩn trong `data/schema/meta_stats.schema.json` (có Tier `S+/S/A/B/C`, `avp`, `top4`, `hint`, `antiOverlapTags`). Script `scripts/update_meta.py` thiết kế dạng module (dễ cắm `RIOT_API_KEY` qua GitHub Secrets hoặc nguồn khác mà không sửa code Android).
- **ML Kit OCR**: dùng bản **unbundled** (`com.google.android.gms:play-services-mlkit-text-recognition`), chuẩn hóa bỏ dấu tiếng Việt (NFD + `đ -> d`) kèm fuzzy matching cả `vi_vn` và `en_us`.

## 6. CI/CD bắt buộc
- Duy trì `.github/workflows/build-apk.yml` chạy trên `ubuntu-latest` với JDK 17.
- Mỗi lần push code: chạy unit test JVM (`./gradlew testDebugUnitTest`), biên dịch debug APK (`./gradlew assembleDebug`), và upload artifact tên `app-debug.apk`.
- Duy trì `.github/workflows/update-data.yml` (có `[skip ci]` khi bot tự commit dữ liệu mới).
- Trước khi push các thay đổi Android, chạy kiểm tra Gradle test và `assembleDebug` cục bộ pass.

## 7. Lộ trình 4 giai đoạn
1. **GĐ 1 (MVP)**: `AGENTS.md`, khung Kotlin AGP 8.x, `CaptureService` MediaProjection Android 14/15, `FrameDiffer`, `BubbleView` + `MiniPanelView` + `OverlayCanvasView` xuyên chạm (mặc định ẩn khung debug ROI), `CalibrationActivity` bố cục TFT Mobile có System Photo Picker, unit test, workflow `build-apk.yml`.
2. **GĐ 2 (Data Pipeline)**: `scripts/compact_cdragon.py` xuất `tft_static.min.json` (< 500 KB) + `icon_signatures.json` (center-crop 12% `dHash + Histogram` cho Đồ/Ấn & Icon 2D Tướng), `data/schema/meta_stats.schema.json`, `scripts/update_meta.py` dạng module, workflow `update-data.yml`, `CDragonRepository` (ETag + fallback `JsonReader`) + `MetaRepository`.
3. **GĐ 3 (On-Device Vision)**: ML Kit OCR unbundled lấy `boundingBox` tự động nhận diện Lõi & Shop, `TextNorm` + `FuzzyMatcher` VI/EN, `IconMatcher` dHash + Color Histogram quét Kho Đồ & Bảng Sát Thương (tạo `BoardState`).
4. **GĐ 4 (Tính năng VIP)**: chấm điểm Lõi/Tạo Tác theo bối cảnh `BoardState` đè lên thẻ chọn, tìm bài theo Đồ/Ấn (phạt trùng chỉ số `antiOverlapTags`), ghim đội hình mini tự đánh dấu Shop (`MUA`), Matchup Tracker.
