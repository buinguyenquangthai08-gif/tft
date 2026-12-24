# TFT Companion PRO (v3.0 — 100% Offline Challenger Suite)

Ứng dụng Android hỗ trợ **Đấu Trường Chân Lý (TFT Mobile Set 19 — Patch 19.2b+)** chạy **100% Offline**, **Zero-API**, **Zero-MediaProjection**, chỉ cần **1 quyền duy nhất `SYSTEM_ALERT_WINDOW`**, **RAM PSS < 45 MB**.

## Kiến trúc 4 Tab + Mini-HUD
- **`BubbleView` (~44dp):** Kéo thả hít mép, chỉ chạm 1 lần để mở/thu gọn bảng chính.
- **`MiniHudStripView` (Interactive Comp Tracker):** Bấm **`📌 Ghim`** ở Tab 3 để thu gọn thành thanh siêu mỏng sát mép trên, đồng bộ 2 chiều cấp sao tướng với Tab 2.
- **Tab 1 — `1. Đầu Trận & Lõi`:** Kỳ Ngộ đầu trận, So sánh 3 lựa chọn (`Lõi Nâng Cấp` / `Tạo Tác` / `Đồ Ánh Sáng`, **FULL mô tả không cắt cụt**, thứ 4 tự thay #3, nút `✅ Chốt`), Bộ chọn **3 nhánh Thứ Hạng Tộc Hệ** + Tiến độ **5 Nhiệm Vụ Kim Cương 19.2b**, và Whitelist 32 tướng mở khóa (khóa chéo `Akali K/DA ↔ TD`).
- **Tab 2 — `2. Ấn, Đồ & Sân`:** Bối cảnh `Stage / Cấp 4–11 / Máu / Chuỗi / Vàng / +1 Slot` + **Ấn, Trang bị (tối đa 9/món) & Tướng KHÔNG GIỚI HẠN** (chạm chip luôn `+1`, giảm/xóa ở hàng tag `−`/`×`).
- **Tab 3 — `3. Chốt Bài Top 1`:** Top 3 Max-EV + **6 lớp kiểm toán** (`TraitCalculator`, `DynamicEmblemSwapper`, bàn mở khóa động **Smeech / Trait Ladder / Vladimir**, `ComponentCraftSolver`, cảnh báo đỏ **CẤM/NÉ**).
- **Tab 4 — `4. Công Cụ VIP`:** `MatchupTracker` (chuẩn pool 8 nhà + reset khi có người bị loại), `RollOddsCalculator` (DP chính xác Cấp 1–11, 1g–7g), và **Bách Khoa Hũ Thưởng 19.2b** (Thứ Hạng 2–14, 5 Kim Cương, Bling, Hyperpop Hype, Collab, 8-Bit, TF Poker, Gu Feng Lv11, 32 Mở Khóa).

## Dữ liệu & Kiểm thử
- Nhúng sẵn trong `app/src/main/assets/`: **39 đội hình**, **94 tướng**, **50 tộc/hệ**, **20 Ấn**, **122 trang bị** (36 công thức ghép), **346 lõi nâng cấp FULL mô tả**, **8 Kỳ Ngộ**, **5 Nhiệm Vụ Kim Cương**, **6 bảng hũ thưởng**, bảng **Roll Odds Cấp 1–11**.
- Đã kiểm thử bằng `scripts/tests/test_pipeline.py` và **7 bộ Kotlin Unit Test**: `TraitLadderAndSpecialAugmentTest`, `DynamicUnlockBoardSolverTest`, `UnlimitedInputAndTabOrderTest`, `ComponentCraftAndOverlapTest`, `MatchupTrackerTest`, `RollOddsCalculatorTest`, `CoreAuditAndDataSchemaTest`.