"""Verified TFT Set 19 (Patch 19.2b) system tables, encounters, quests, and roll odds."""

from __future__ import annotations
from typing import Any


def build_open_encounters() -> list[dict[str, Any]]:
    return [
        {
            "id": "normal",
            "labelVi": "Bình Thường",
            "hintVi": "Trận chuẩn không biến đổi luật.",
            "tags": [],
        },
        {
            "id": "emblem_golem",
            "labelVi": "Người Đá / Cổng Ấn",
            "hintVi": "Khởi đầu nhiều Ấn Đá — ưu tiên bài ăn trọn Ấn & Thứ Hạng Tộc Hệ!",
            "tags": ["EMBLEM", "TRAIT_LADDER"],
        },
        {
            "id": "reroll_sub",
            "labelVi": "Roll Miễn Phí (Reroll Sub)",
            "hintVi": "Cảnh báo: Roll miễn phí đầu trận giúp mở khóa MIỄN PHÍ Seraphine trước 2-4!",
            "tags": ["REROLL", "FREE_SERAPHINE"],
        },
        {
            "id": "gold_econ",
            "labelVi": "Vàng / Kinh Tế",
            "hintVi": "Dư vàng sớm — tăng cơ hội Fast 9, Smeech và Nhiệm Vụ Kim Cương.",
            "tags": ["ECON", "LEVEL_UP"],
        },
        {
            "id": "items_anvil",
            "labelVi": "Mảnh Đồ / Gói Đồ",
            "hintVi": "Nhiều trang bị — ưu tiên bài 2-3 carry mạnh hoặc Hitmaker Big Shot.",
            "tags": ["ITEMS"],
        },
        {
            "id": "start_2_3_cost",
            "labelVi": "Khởi Đầu 2–3 Vàng",
            "hintVi": "Có tướng 2–3g sớm — dễ giữ chuỗi thắng hoặc tích tộc sớm (Thresh/Heartsteel).",
            "tags": ["TEMPO"],
        },
        {
            "id": "prismatic_2_1",
            "labelVi": "Lõi Kim Cương 2-1",
            "hintVi": "Sảnh Kim Cương — ưu tiên Thăng Cấp!, Thứ Hạng Tộc Hệ, Prismatic Tour.",
            "tags": ["PRISMATIC_LOBBY", "ECON"],
        },
        {
            "id": "crown_slot",
            "labelVi": "Vương Miện / +1 Slot",
            "hintVi": "Tự động +1 slot đội hình — cực mạnh cho Smeech, Thứ Hạng Tộc Hệ & 7 tộc!",
            "tags": ["EXTRA_SLOT", "EMBLEM"],
        },
    ]


def build_trait_ladder_table() -> list[dict[str, Any]]:
    return [
        {"traits": 2, "rewardVi": "1 Búa Rèn Hoàng Kim (Gold Reforger)", "isEmpty": False},
        {"traits": 3, "rewardVi": "3 vàng", "isEmpty": False},
        {"traits": 4, "rewardVi": "5 vàng", "isEmpty": False},
        {"traits": 5, "rewardVi": "1 mảnh trang bị ngẫu nhiên", "isEmpty": False},
        {"traits": 6, "rewardVi": "50% 7 vàng | 50% 2 tướng 3g ngẫu nhiên", "isEmpty": False},
        {"traits": 7, "rewardVi": "3 Lò rèn mảnh đồ + 2 vàng", "isEmpty": False},
        {"traits": 8, "rewardVi": "42.9% Lò rèn đồ hoàn chỉnh | 57.1% 2 mảnh đồ", "isEmpty": False},
        {"traits": 9, "rewardVi": "2 tướng 5g + 10 vàng + 1 Rương Trang Bị May Mắn", "isEmpty": False},
        {"traits": 10, "rewardVi": "KHÔNG CÓ QUÀ (đã bị xóa từ Patch 19.1 — KHÔNG dừng ở đây!)", "isEmpty": True},
        {"traits": 11, "rewardVi": "KHÔNG CÓ QUÀ (đã bị xóa từ Patch 19.1 — KHÔNG dừng ở đây!)", "isEmpty": True},
        {"traits": 12, "rewardVi": "KHÔNG CÓ QUÀ (đã bị xóa từ Patch 19.1 — KHÔNG dừng ở đây!)", "isEmpty": True},
        {"traits": 13, "rewardVi": "15 vàng + Găng Đạo Tặc Ánh Sáng + 1 Máy Sao Chép Tướng + 1 Nam Châm", "isEmpty": False},
        {"traits": 14, "rewardVi": "1 Nâng Cấp Tuyệt Phẩm + 10 vàng", "isEmpty": False},
    ]


def build_prismatic_tour_quests() -> list[dict[str, Any]]:
    return [
        {
            "augmentPrefix": "DA_19_HeartsteelPrismaticTour",
            "traitId": "DA_Heartsteel19",
            "nameVi": "Heartsteel Nhạc Hội Muôn Màu (7 Heartsteel)",
            "requirementsVi": "Kích 7 Heartsteel và hoàn thành đồng thời 4 mục tiêu: 125.000 ST vật lý, 75.000 ST phép, 130.000 ST chống chịu, 32.000 hồi máu.",
            "tipVi": "Mở sớm Alune → Aphelios; gắn đủ đồ chống chịu cho Leona/K'Sante và đồ hồi máu/Warmog để hoàn tất cả 4 thanh cùng lúc.",
        },
        {
            "augmentPrefix": "DA_19_IonicSparkPrismaticTour",
            "traitId": "DA_IonicSpark19",
            "nameVi": "Ionic Spark Nhạc Hội Muôn Màu (7 Ionic Spark)",
            "requirementsVi": "Bước 1: Thu thập 10 chữ ký duy nhất từ tướng 2★ đứng ô fansign (7 IS). Bước 2: Triển khai 10 Ionic Spark.",
            "tipVi": "Ưu tiên Annie 2★ → Tibbers sớm + tìm Ấn Ionic Spark và đẩy cấp 9/10 để kịp triển khai mốc 10.",
        },
        {
            "augmentPrefix": "DA_19_KDAPrismaticTour",
            "traitId": "DA_KDA19",
            "nameVi": "K/DA Nhạc Hội Muôn Màu (21 cấp sao)",
            "requirementsVi": "Đạt tổng cộng 21 cấp sao K/DA. Hoàn thành: tướng K/DA thăng cấp 4★ mỗi 2.5 giây trong giao tranh!",
            "tipVi": "Giữ toàn bộ 1–3g K/DA lên 3★ (Lillia, Neeko, Gragas, Evelynn, Kai'Sa) + 2 Máy Sao Chép Tí Hon từ lõi để chạm 21 sao thật nhanh.",
        },
        {
            "augmentPrefix": "DA_19_PentakillPrismaticTour",
            "traitId": "DA_Pentakill19",
            "nameVi": "Pentakill Nhạc Hội Muôn Màu (7 Pentakill)",
            "requirementsVi": "Kích 7 Pentakill: Tướng đầu tiên đạt Pentakill (5 mạng hạ gục liên hoàn) thành Lightbringer → tích 55 hạ gục + đạt Cấp 10.",
            "tipVi": "Dồn đồ carry mạnh nhất vào Viego/Kayle/Mordekaiser để ăn chuỗi 5 mạng sớm, đồng thời giữ vàng lên Cấp 10.",
        },
        {
            "augmentPrefix": "DA_19_TrueDamagePrismaticTour",
            "traitId": "DA_TrueDamage19",
            "nameVi": "True Damage Nhạc Hội Muôn Màu (5 True Damage)",
            "requirementsVi": "Kích 5 True Damage và hoàn thành đúng chuỗi 7 trận Thắng/Thua ngẫu nhiên: LWLWWLW, LWWLWWL, WLLWLWW hoặc WLWLWLW.",
            "tipVi": "Đọc kỹ chuỗi mục tiêu ở góc tộc; chủ động yếu bàn/mạnh bàn đúng vòng Thắng/Thua — đổi mặt A/B không mất chuỗi Bling!",
        },
    ]


def build_cashout_tables() -> list[dict[str, Any]]:
    return [
        {
            "id": "true_damage_bling",
            "titleVi": "True Damage Bling (Mặt A / Mặt B)",
            "summaryVi": "Thắng kích Mặt A, Thua kích Mặt B. Đổi mặt KHÔNG làm mất chuỗi Bling! Hũ Bling tự nổ mỗi 4 vòng (mở Akali TD tại 320 Bling).",
            "rows": [
                "Mặt A (Thắng): Tăng ST & vàng thưởng theo chuỗi thắng.",
                "Mặt B (Thua): Tích Bling nhanh hơn để mở Akali (TD) sớm.",
                "Lưu ý: Không bị mất tiến độ khi luân phiên thắng/thua — hãy điều chỉnh bàn để canh chuỗi 7 vòng nếu cầm Prismatic Tour.",
            ],
        },
        {
            "id": "hyperpop_hype",
            "titleVi": "Hyperpop Hype (21 mốc • 900 mở Teemo)",
            "summaryVi": "Mỗi tướng Hyperpop cộng 3/6/12/40 Hype cơ bản + 1 Hype/mạng hạ gục; hệ số x1.5 / x2.5 / x3 ở mốc 3 / 4 / 5 Hyperpop.",
            "rows": [
                "Mở khóa: Lulu (10 lần tung chiêu) → Tristana (5 hạ gục) → Teemo (900 Hype).",
                "Mốc quà nhỏ: 50 / 100 / 150 Hype (vàng & tướng Hyperpop).",
                "Mốc quà lớn: 200 (mảnh đồ/vàng) • 450 (đồ hoàn chỉnh) • 600 (tướng 4g/vàng).",
                "Mốc Siêu Hũ: 2.500 (Tạo Tác/Ánh Sáng) • 2.900 (Sao Chép + Vàng lớn) • 4.100 (Jackpot tối đa!).",
            ],
        },
        {
            "id": "collab_sona",
            "titleVi": "Collab (Sona 7g)",
            "summaryVi": "Mỗi ván chọn ngẫu nhiên 1 nhóm tướng chia sẻ tộc Collab. Tướng nhận/gây ST 8 lần → 1 Truyền Cảm Hứng.",
            "rows": [
                "7 Truyền Cảm Hứng trong giao tranh: Tặng 1 bản sao tướng Collab.",
                "20 Truyền Cảm Hứng + Cấp 10: Mở khóa Sona (7g — Nhà Sản Xuất được chọn thêm 1 Tộc Thường tự do!).",
            ],
        },
        {
            "id": "8bit_mf",
            "titleVi": "8-Bit High Score (Miss Fortune x3 ST)",
            "summaryVi": "Tính tổng sát thương của Miss Fortune (nhân x3 tiến độ cho riêng MF): 50k → 275k → 1M.",
            "rows": [
                "Mốc 1 (50.000 điểm): Thưởng vàng & mảnh đồ sớm.",
                "Mốc 2 (275.000 điểm): Gói đồ hoàn chỉnh + vàng lớn.",
                "Mốc 3 (1.000.000 điểm): Nổ hũ 8-Bit Jackpot (Vương Miện / Trang bị Ánh Sáng / Vàng cực đại!).",
            ],
        },
        {
            "id": "tf_poker",
            "titleVi": "Twisted Fate Poker Hands",
            "summaryVi": "Mỗi lần đổi Cửa Hàng (roll), TF rút bài từ shop để ghép bộ Poker (Cù lũ, Tứ quý, Thùng phá sảnh).",
            "rows": [
                "Đôi / Sám cô: Thưởng vàng nhỏ giữ eco.",
                "Tứ quý (4-of-a-kind, Patch 19.1+): 1 tướng 4g + 1 tướng 3g + 6 vàng.",
                "Lưu ý Tango: Đặt TF cạnh 1 Đối Tác Tango để kích Thiêu Đốt/Vết Thương Sâu + 15% AS (CẤM ghép thừa Bùa Đỏ/Quỷ Thư).",
            ],
        },
        {
            "id": "gufeng_scroll",
            "titleVi": "Gu Feng (4) — Cuộn Giấy Cấp 11",
            "summaryVi": "Mở Xayah sớm để bắt đầu 3 quest: Wukong (25k ST), Janna (25g lãi), Lee Sin (40 ST người chơi).",
            "rows": [
                "4 Cổ Phong: Tăng chỉ số theo Cấp độ người chơi và mở Cuộn Thỉnh Nguyện / Cuộn Quái Thú.",
                "Mốc đặc biệt: Cho phép nâng vượt trần lên Cấp 11 (tỉ lệ shop 5g/7g lên 35%, 4g lên 50%!).",
            ],
        },
    ]


def build_roll_odds_table() -> dict[str, Any]:
    # Verified Set 19 Patch 19.2b shop odds (every row sums to EXACTLY 100%)
    return {
        "bagSizes": {
            "1": 30,
            "2": 25,
            "3": 18,
            "4": 10,
            "5": 9,
            "7": 9,  # 7-cost shares 5-cost slot column
        },
        "champsPerCost": {
            "1": 15,
            "2": 18,
            "3": 16,
            "4": 22,
            "5": 19,
            "7": 4,
        },
        "oddsByLevel": {
            "1": [100, 0, 0, 0, 0],
            "2": [100, 0, 0, 0, 0],
            "3": [75, 25, 0, 0, 0],
            "4": [55, 30, 15, 0, 0],
            "5": [45, 33, 20, 2, 0],
            "6": [30, 40, 25, 5, 0],
            "7": [16, 30, 43, 10, 1],
            "8": [15, 20, 32, 30, 3],
            "9": [10, 17, 25, 33, 15],
            "10": [5, 10, 20, 40, 25],
            "11": [1, 2, 12, 50, 35],
        },
    }
