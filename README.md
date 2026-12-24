# TFT Companion (Android Overlay)

Ứng dụng Android hỗ trợ **TFT Mobile (landscape)** siêu nhẹ RAM (**mục tiêu < 80 MB chạy nền**), hoạt động **100% thụ động an toàn** (chụp màn hình `MediaProjection` + cửa sổ nổi xuyên chạm `SYSTEM_ALERT_WINDOW`).

> Đọc đầy đủ các ràng buộc kỹ thuật bắt buộc trong [AGENTS.md](AGENTS.md).

## Trạng thái hiện tại: Fix GĐ 1 (TFT Mobile) + Hoàn thành GĐ 2 (Data Pipeline)
- [x] **Mặc định ẨN 100% khung nét đứt ROI** khi chạy overlay trong game (chỉ bật nếu gạt công tắc Debug thủ công trong `MainActivity`).
- [x] **Bố cục chuẩn TFT Mobile (landscape)**: `Vòng` (thanh giữa trên cùng, tách riêng), `Vàng` (góc dưới phải), `Cấp/XP` (góc dưới trái), `Kho đồ` (cột dọc sát mép trái, hỗ trợ 2 cột), `Tộc/Hệ` (cột dọc bên trái), `Bảng ST` (bảng sát thương bên phải chứa icon 2D + số sao), `Shop (5 ô)` ở **dải ngang trên/giữa màn hình** khi mở Shop, `Lõi (dự phòng)`.
- [x] **`OverlayCanvasView` VIP ready** (vẫn gắn bắt buộc `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE`): hỗ trợ vẽ thẻ Gợi Ý Tier Lõi (`S+/S/A/B/C`, `AVP`, `Top 4%`, gợi ý ngắn) đè trên `boundingBox` OCR và viền sáng `"MUA"` trên Shop; tự ẩn ngay khi đóng màn hình.
- [x] **Data Pipeline (GĐ 2)**:
  - `scripts/compact_cdragon.py`: tự lấy mùa chuẩn cao nhất trong `setData` (`TFTSet18`, patch `16.24`), xuất `data/tft_static.min.json` (**~81 KB** < 500 KB) và `data/icon_signatures.json` (**~11 KB**, chữ ký `64-bit dHash + 16-bin Color Histogram`, center-crop bỏ viền 12% cho Mảnh đồ, Ấn & Icon 2D Tướng từ `tileIcon`).
  - `data/schema/meta_stats.schema.json` + `scripts/update_meta.py` (dạng module hỗ trợ `RIOT_API_KEY` qua GitHub Secrets, fallback dữ liệu mẫu hợp schema `data/meta_stats.json`).
  - `CDragonRepository` (kiểm tra `ETag` + fallback streaming `android.util.JsonReader`) & `MetaRepository`.
  - `.github/workflows/update-data.yml` (có `[skip ci]`) & nâng cấp toàn bộ actions lên bản Node 24.

## Tải APK cài thử
1. Vào tab **Actions** → chọn run **Build Android APK** xanh mới nhất.
2. Mục **Artifacts** → tải **`app-debug.apk`**.

## Kiểm thử & Build cục bộ
```bash
python3 -m unittest discover -s scripts/tests -v
./gradlew testDebugUnitTest assembleDebug
```