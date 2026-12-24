# TFT Companion — 1-Tap AI Vision & Emblem Coach

Ứng dụng Android hỗ trợ **TFT Mobile** siêu nhẹ (**mục tiêu RAM PSS < 60 MB**), **100% thụ động**, kết hợp **Bộ Tick Ấn & Tướng Mở Khóa Siêu Nhanh** ngay trên lớp phủ trong game với bộ não chiến thuật **TFT Challenger Engine (Live Patch)** chạy qua **Gemini API + Google Search Grounding**.

> Xem đầy đủ các ràng buộc kỹ thuật bắt buộc trong [AGENTS.md](AGENTS.md).

## Tính năng chính (`v1.1.0-dynamic-models`)
- **Dữ liệu sống Mùa 19+ (`tft_static.min.json`, ~9.5 KB)**: nhúng sẵn `app/src/main/assets/tft_static.min.json` (đủ **20 Ấn Mùa 19** + **79 tướng 2–5g** lấy từ Riot Data Dragon TFT Unreal `16.24.1`, so sánh tự động với CommunityDragon để luôn lấy mùa cao nhất).
- **MainActivity siêu tối giản (4 thẻ)**: cấu hình Gemini API Key (ẩn/hiện/dán), **Tải danh sách Model từ API** (lọc `generateContent`, ưu tiên `gemini-helium` / `4.x` / `3.x` / `pro` / `flash` + cache cục bộ + dropdown + ô nhập tay `Model ID tùy chỉnh` + nút chọn nhanh **Helium**), cụm chọn **Mức suy luận (`Low` / `Medium` / `High`)** kèm `maxOutputTokens = 4096` và tự fallback khi model không hỗ trợ `thinkingConfig`, bật/tắt Google Search Grounding, Test API, đồng bộ Ấn, và nút **Bắt đầu Bong Bóng Nổi** (mở được ngay cả khi chưa cấp quyền chụp màn hình).
- **Bong Bóng Nổi (`46dp`)**:
  - **Chạm 1 lần**: mở/thu gọn **CoachPanelView 2 Tab**.
  - **Nhấn giữ `0.4s`**: **Quét Màn Hình Tức Thì (1-Tap Quick Scan)** — tự ẩn tạm overlay ~120ms, chụp 1 khung hình (`<= 1280px`, JPEG `q=80`), gửi kèm Ấn & Tướng đã tick lên AI và tự bung Tab 2 khi có kết quả.
- **Tab 1 (`Chọn Ấn & Quét`)**: đổi nhanh **`Ấn Người Đá / Hình Nhân`** vs **`Ấn Rời`**, tìm không dấu tiếng Việt, chạm `x1 -> x2 -> bỏ`, lưới tick tướng khóa đã mở (`Strict Unlock Whitelist`), chip vòng đấu/tình thế, ghi chú 1 dòng, và 2 nút **`⚡ Chốt Bài Từ Ấn`** / **`📸 Quét Màn Hình + Ấn`**.
- **Tab 2 (`Chiến Thuật Top 1`)**: parser Markdown thuần `SpannableStringBuilder` (tiêu đề vàng kim, badge màu `S+/S/A/B/C`, `CẤM`, `NÉ`, `Top 1`, `Cấp 8/9`), nhớ tối đa **6 lượt text** trong cùng 1 ván (`MatchSessionMemory`, không lưu JPEG cũ), và thanh hỏi tiếp / quét lại (xử lý động `FLAG_NOT_FOCUSABLE` cho bàn phím).

## Tải APK cài thử
1. Vào tab **Actions** → chọn run **Build Android APK** xanh mới nhất.
2. Mục **Artifacts** → tải **`app-debug.apk`**.

## Kiểm thử & Build cục bộ
```bash
python3 -m unittest discover -s scripts/tests -v
./gradlew testDebugUnitTest assembleDebug
```