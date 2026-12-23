# TFT Companion (Android Overlay)

Ứng dụng Android hỗ trợ Đấu Trường Chân Lý (TFT Mobile) siêu nhẹ RAM (**mục tiêu < 80 MB chạy nền**), hoạt động **100% thụ động an toàn** (chụp màn hình `MediaProjection` + cửa sổ nổi `SYSTEM_ALERT_WINDOW`).

> Đọc đầy đủ các ràng buộc kỹ thuật bắt buộc trong [AGENTS.md](AGENTS.md).

## Trạng thái hiện tại: Giai đoạn 1 (MVP)
- [x] `AGENTS.md` lưu toàn bộ ràng buộc an toàn, RAM, Android 14/15, ROI %, CI/CD.
- [x] Khung project Android Kotlin (`minSdk 26`, `compileSdk 35`, `targetSdk 35`, AGP `8.7.3`, JDK 17).
- [x] `CaptureService` Foreground Service `MediaProjection` chuẩn Android 14/15 (chụp 1 chạm hoặc auto ~0.7 FPS kèm `FrameDiffer` bỏ qua khung hình trùng không cấp phát `Bitmap`).
- [x] `OverlayCanvasView` xuyên chạm (`FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE`), `BubbleView` kéo thả + `MiniPanelView` hiển thị RAM PSS trực tiếp.
- [x] `CalibrationActivity` xoay ngang fullscreen, chọn ảnh chụp màn hình TFT thật từ Thư viện qua **System Photo Picker** làm nền để căn chỉnh 4 nhóm ROI (**3 thẻ Lõi**, **5 ô Shop**, **Kho Đồ**, **Vòng/Vàng**) theo tọa độ `0.0..1.0`.
- [x] Unit tests JVM (`RoiConfigTest`, `RoiCropperTest`, `FrameDifferTest`, `TextNormTest`).
- [x] GitHub Actions `.github/workflows/build-apk.yml` tự động test, build và xuất artifact `app-debug.apk`.

## Cách tải APK cài thử
1. Vào tab **Actions** trên GitHub repository này.
2. Chọn lần chạy **Build Android APK** mới nhất có dấu tích xanh.
3. Cuộn xuống mục **Artifacts** và tải `app-debug.apk`.
4. Cài đặt lên điện thoại Android (cho phép cài từ nguồn không xác định nếu được hỏi).

## Hướng dẫn sử dụng MVP
1. Mở **TFT Companion** -> **Cấp quyền hiển thị trên ứng dụng khác**.
2. Mở **Calibration vùng quét (xoay ngang)** -> bấm **Chọn ảnh** để nạp 1 ảnh chụp màn hình TFT của máy bạn -> kéo chỉnh **Lõi (3)**, **Shop (5)**, **Kho đồ**, **Vòng / Vàng** (hỗ trợ chế độ **Kéo nhóm** hoặc **Từng ô**) -> bấm **Lưu**.
3. Quay lại màn hình chính -> bấm **Bắt đầu bong bóng nổi** -> cấp quyền thông báo (Android 13+) và quyền chụp màn hình (`MediaProjection`).
4. Chạm bong bóng nổi để bật/tắt **Hiện khung ROI**, **Quét 1 chạm**, **Bật Auto (0.7 FPS)** và theo dõi chỉ số **RAM PSS**.

## Build cục bộ
```bash
./gradlew testDebugUnitTest assembleDebug
```
APK debug nằm tại `app/build/outputs/apk/debug/app-debug.apk`.