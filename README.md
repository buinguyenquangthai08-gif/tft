# TFT Companion (v2.0 — 100% Offline Challenger Engine)

Ứng dụng Android hỗ trợ **Đấu Trường Chân Lý (TFT Mobile)** hoạt động **100% ngoại tuyến** (**Zero-API • Zero-Screen-Capture • RAM PSS < 40 MB**). Chỉ cần **1 quyền duy nhất `SYSTEM_ALERT_WINDOW`** để hiển thị bong bóng nổi kéo thả và bảng chiến thuật 3 tab ngay trong trận.

## Tính năng chính
- **Bong bóng nổi 1 chạm (`BubbleView`):** ~46dp, kéo thả mượt & tự hít mép trái/phải. Chạm 1 lần để mở/thu gọn bảng chiến thuật (không chụp màn hình, không nhấn giữ quét).
- **Tab 1 — Tick Thế Trận (`BuilderTab`):** 5 khối thu gọn nhanh (Stage/Cấp/Máu, Ấn Đá vs Ấn Rời, Lõi đang có, Whitelist tướng mở khóa & Tướng đang có kèm sao, Trang bị đang có) + **thanh gợi ý Top 1 tức thì `< 20ms`** dính đáy.
- **Tab 2 — Chốt Bài Top 1 (`ResultTab`):** Xếp hạng Top 3 Max-EV kèm **Kiểm Toán 6 Lớp** (Strict Unlock Whitelist, Bàn Đích Sạch vs Tướng Đệm, Slot Check tính cả `Baron Nashor = 2 slot` & Vương Miện `+1`, `DynamicEmblemSwapper` 0 Ấn chết + chỉ định tướng cầm Ấn Rời, tính lại Hệ Thường/Hệ Độc Nhất, và cảnh báo **CẤM / NÉ** chống trùng chỉ số).
- **Tab 3 — So Sánh 3 Lõi & Bách Khoa Mở Khóa (`WikiTab`):** Chấm điểm bối cảnh 3 lõi đang hiện trong game (`S+/S/A/B/C`) + tra cứu cách mở khóa 32 tướng Mùa 19 đồng bộ trực tiếp sang Tab 1.
- **Dữ liệu Set 19 (Patch 19.2b+):** Nhúng sẵn **38 đội hình meta**, **94 tướng**, **50 tộc/hệ**, **20 Ấn**, **122 trang bị** và **346 lõi nâng cấp** trong `app/src/main/assets/` + nút đồng bộ ETag thủ công từ GitHub.

## Build & Kiểm thử
```bash
python3 -m unittest discover -s scripts/tests -v
./gradlew testDebugUnitTest assembleDebug
```

Tải file APK cài thử mới nhất từ tab **Actions → Build Android APK** (`app-debug.apk`).