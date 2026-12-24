# AGENTS.md — Ràng buộc bắt buộc cho dự án TFT Companion PRO (v3.0 — 100% Offline Challenger Suite)

## 1. An toàn & Tuân thủ 100% cơ chế thụ động
- Chỉ dùng **1 quyền lớp phủ `SYSTEM_ALERT_WINDOW`** (cùng `INTERNET` **duy nhất** khi người dùng chủ động bấm đồng bộ JSON bản vá ở `MainActivity`).
- Tuyệt đối KHÔNG dùng `MediaProjection`, chụp màn hình, API AI, đọc bộ nhớ game, inject/hook, Root/Shizuku, auto-tap hay `AccessibilityService`.

## 2. Công nghệ, Build & Ngân sách RAM (< 45 MB PSS chạy nền)
- Android Kotlin, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, **AGP 8.7.x** + **JDK 17**.
- Tên ứng dụng: `TFT Companion` | `applicationId`: `com.tftcompanion.overlay`.
- Thuần `View` / `Canvas` / XML nhẹ, `MiniJson` thuần Kotlin và Android SDK sẵn có. **KHÔNG** dùng Compose, AppCompat, Material, Retrofit, OkHttp, Gson, Moshi, Glide, Room, OpenCV hay ML Kit.
- **Zero-API, Zero-Screen-Capture**: `OverlayService` chỉ khai báo `foregroundServiceType="specialUse"` (kèm `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`).
- **Focus bàn phím `WindowManager`**: mặc định `CoachPanelView` luôn giữ `FLAG_NOT_FOCUSABLE`; chỉ tạm gỡ khi chạm ô tìm không dấu `EditText` (kèm nút xóa nhanh `×`) và gắn lại ngay khi bấm Xong / Thu gọn / Đổi tab.

## 3. Giao diện 4 Tab + Mini-HUD & Luật Tương Tác Không Giới Hạn
- `BubbleView` (~44dp, **chỉ chạm 1 lần**), `MiniHudStripView` (ghim góc trên, đồng bộ 2 chiều với Tab 2).
- Thứ tự 4 Tab bắt buộc: `1. Đầu Trận & Lõi` → `2. Ấn, Đồ & Sân` → `3. Chốt Bài Top 1` → `4. Công Cụ VIP`.
- Sticky Bottom Bar trên cả Tab 1 & Tab 2; nút `🔄 Ván mới` xác nhận 2 bước (2.5s).
- **Zero-Limit**: Trang bị (tối đa 9/món, chạm chip luôn `+1`), Ấn (không giới hạn, chạm chip luôn `+1`), Tướng (`1★→2★→3★`, giữ nguyên `3★`), giảm/xóa tập trung ở hàng tag (`−`/`×`). Comparator 3 lựa chọn: món thứ 4 tự thay #3, có nút `✅ Chốt chọn` & FULL mô tả không cắt `...`.

## 4. Offline Deterministic Engine (`< 30ms`)
- `TraitCalculator` (14 Tộc + 14 Hệ không độc nhất; loại trừ 19+ Hệ Độc Nhất; `K/DA` theo sao; `Baron Nashor = 2 slot`; `Sona` Producer).
- `MaxTraitBoardSolver` (Beam Search thật cho `solveSmeechUnlockBoard` và `solveTraitLadderPlan` 3 nhánh `A/B/C`).
- `ComponentCraftSolver` (giải túi mảnh đồ không giới hạn, tôn trọng `forbiddenItems`, xuất ghép ngay + mảnh dư + Đi chợ).
- `OfflineTftSolver` & `BoardAuditor` (đủ 6 cổng kiểm toán + khóa chéo `Akali K/DA ↔ TD` + gợi ý `Vladimir` đích danh Tank chính + `Hitmaker Big Shot`).
- `MatchupTracker` (loại trừ `4/3/2/1` + reset khi bị loại) & `RollOddsCalculator` (DP chính xác Cấp 1–11, 1g–7g).

## 5. Dữ liệu & Kiểm thử bắt buộc
- `scripts/compact_cdragon.py` + `scripts/build_meta_brain.py` (Set `>= 19`, 94 tướng, 32 mở khóa, `schemaVersion = 3`, FULL mô tả lõi không cắt cụt, 39 comps, 8 encounters, 5 Prismatic Tour quests 19.2b, 6 cashout tables, roll odds 1–11 tổng = 100%).
- Bắt buộc PASS Python schema tests + đủ **7 bộ Kotlin Unit Test**: `TraitLadderAndSpecialAugmentTest`, `DynamicUnlockBoardSolverTest`, `UnlimitedInputAndTabOrderTest`, `ComponentCraftAndOverlapTest`, `MatchupTrackerTest`, `RollOddsCalculatorTest`, `CoreAuditAndDataSchemaTest`.
- `.github/workflows/build-apk.yml` xuất `app-debug.apk`; `.github/workflows/update-data.yml` cập nhật JSON gắn `[skip ci]`.
