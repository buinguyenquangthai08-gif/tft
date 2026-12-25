#!/usr/bin/env python3
"""Generate and validate data/tft_meta_brain.json against data/tft_static.min.json.

All champion IDs, trait IDs, item IDs, and augment IDs are cross-verified strictly
against the generated Set 19 static file so zero orphaned IDs can ship to Android.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import sys
from pathlib import Path
from typing import Any

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

import meta_tables_19_2b as mt19  # noqa: E402
import hero_and_reroll_comps as hrc19  # noqa: E402

MIN_EXPECTED_COMPS = 30


def u(api_name: str, role: str, priority: int, swappable: bool = False) -> dict[str, Any]:
    return {
        "apiName": api_name,
        "role": role,
        "priority": priority,
        "swappable": swappable,
    }


def _guides(s2: str, s3: str, s4: str, s5: str, low_hp: str) -> dict[str, str]:
    return {
        "stage2": s2,
        "stage3": s3,
        "stage4": s4,
        "stage5": s5,
        "lowHpPivot": low_hp,
    }


def build_comps() -> list[dict[str, Any]]:
    return [
        # --- TRAIT LADDER / 13-TRAIT JAZZ ---
        {
            "id": "trait_ladder_13_jazz",
            "nameVi": "Thứ Hạng Tộc Hệ (13–14 Hệ · Jazz Smeech)",
            "playstyle": "FAST_9",
            "tier": "S+",
            "avgPlacement": 3.38,
            "top1Rate": 28.0,
            "targetLevel": 9,
            "level8Board": [
                "DA_Leona19", "DA_Neeko19", "DA_Lucian19", "DA_Ziggs19",
                "DA_Mel19", "DA_Alune19", "DA_Jax19", "DA_Vi19"
            ],
            "finalBoard": [
                u("DA_Leona19", "TANK", 10, False),
                u("DA_Vi19", "TANK", 9, False),
                u("DA_Jax19", "FIGHTER", 9, False),
                u("DA_Alune19", "SUPPORT", 10, False),
                u("DA_Neeko19", "SUPPORT", 9, False),
                u("DA_Lucian19", "SUPPORT", 9, False),
                u("DA_Mel19", "SUPPORT", 9, False),
                u("DA_Tristana19", "CARRY", 9, True),
                u("DA_Ziggs19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Jazz19", "DA_Heartsteel19", "DA_RnB19", "DA_Prodigy19", "DA_Manager19"],
            "emblemSynergies": {
                "DA_Jazz19": 32, "DA_Juggernaut19": 28, "DA_Hitmaker19": 26,
                "DA_GlitterBomb19": 26, "DA_Frontman19": 20, "DA_Mosher19": 18
            },
            "preferredAugmentTags": ["TRAIT_LADDER", "EMBLEM", "ECON", "LEVEL_UP"],
            "coreItemsByUnit": {
                "DA_Ziggs19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
                "DA_Lucian19": ["DA_Morellonomicon", "DA_VoidStaff", "DA_BlueBuff"],
            },
            "positioningTips": [
                "KHÔNG dừng ở mốc 10–12 hệ (đã xóa quà từ bản 19.1!). Cày thẳng 9 → 13/14 hệ lấy Găng Ánh Sáng + Máy Sao Chép.",
                "Đẩy Cấp 10 kẹp Smeech (giữ nguyên 14 hệ thường có cả Jazz + Smeech) hoặc xoay sang Exodia 5g sau khi nổ hũ 13.",
                "Ưu tiên nâng 2★ Neeko/Leona để kích K/DA bằng tổng cấp sao (3 sao) chỉ với 2 tướng."
            ],
            "stageGuides": _guides(
                "Nhận Ấn từ Thứ Hạng Tộc Hệ; bật nhanh các mốc 2→6 hệ giá rẻ (Lucian, Neeko, Lillia, Ziggs, Ezreal) ăn vàng & mảnh đồ.",
                "Lên 7 kẹp đúng 9 hệ thường (0 tướng khóa!) ăn ngay 2 tướng 5g + 10g + Rương Trang Bị May Mắn. Nếu chỉ có 1 Ấn, kẹp Sett·Kayn·Ezreal·K'Sante mở Alune!",
                "Lên 9 hoàn thiện bàn lấy quà 13/14 hệ (Alune · Leona · Neeko · Lucian · Ziggs · Mel · Jax · Vi + Tristana/Annie).",
                "Sau khi nổ quà 13/14, đẩy Cấp 10 thả Smeech hoặc xoay hẳn sang Exodia 5g (Zeri · Vladimir · Rell · Smeech).",
                "Máu <35? Chốt nổ quà mốc 9 hệ lấy tài nguyên rồi xoay ngay sang khung Jazz/Frontman/Zeri giữ Top 4!"
            ),
        },
        # --- FAST 9 / EXODIA ---
        {
            "id": "nine_at_the_disco",
            "nameVi": "Nine at the Disco (Zeri · Mundo · Nunu)",
            "playstyle": "FAST_9",
            "tier": "S+",
            "avgPlacement": 3.45,
            "top1Rate": 24.0,
            "targetLevel": 9,
            "level8Board": [
                "DA_Nunu19", "DA_Galio19", "DA_Bard19", "DA_Zeri19",
                "DA_Rell19", "DA_Mel19", "DA_DrMundo19", "DA_Lucian19"
            ],
            "finalBoard": [
                u("DA_Nunu19", "TANK", 10, False),
                u("DA_DrMundo19", "TANK", 9, False),
                u("DA_Rell19", "TANK", 9, False),
                u("DA_Galio19", "TANK", 7, True),
                u("DA_Smeech19", "FIGHTER", 10, False),
                u("DA_Mel19", "SUPPORT", 8, True),
                u("DA_Vladimir19", "CARRY", 9, False),
                u("DA_Bard19", "SUPPORT", 7, True),
                u("DA_Zeri19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Nunu19_UniqueTrait", "DA_Swiftstriker19", "DA_Jazz19", "DA_RnB19", "DA_Frontman19"],
            "emblemSynergies": {
                "DA_Jazz19": 20, "DA_Juggernaut19": 16, "DA_Mosher19": 16,
                "DA_Heartsteel19": 14, "DA_Frontman19": 12, "DA_Swiftstriker19": 12,
                "DA_Virtuosos19": 10
            },
            "preferredAugmentTags": ["ECON", "LEVEL_UP", "TRAIT:DA_Jazz19", "TRAIT:DA_Swiftstriker19", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Zeri19": ["DA_KrakensFury", "DA_Deathblade", "DA_InfinityEdge"],
                "DA_Vladimir19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Nunu19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Morellonomicon"],
            },
            "positioningTips": [
                "Nunu & Willump đứng hàng 1 giữa để tích 5 lần tung chiêu kích 125% AS từ Disco.",
                "Đặt Zeri góc an toàn, xếp Dr. Mundo tối ưu ô Hợp Đồng (Record Contract).",
                "Smeech đặt cánh yếu của địch để dọn tuyến sau sau khi Vladimir/Zeri rỉa máu."
            ],
            "stageGuides": _guides(
                "Giữ máu bằng Hát Chính / Tốc Kích (Elise, Sett, Yunara, Ziggs). Ghép sớm đồ tank/AD cầm hộ cho Zeri.",
                "Lên 6 ở 3-2 giữ chuỗi thắng, tiết kiệm >=40 vàng. Không roll sâu nếu máu >65.",
                "Lên 8 ở 4-2 tìm khung Frontman + Zeri/Mel/Rell giữ máu; mở Vladimir ở 4-5/4-7 nếu solo 1 tank 1 vòng.",
                "Lên 9 kẹp 9 hệ thường mở Smeech, hoàn thiện Zeri 2★ · Nunu 2★ · Mundo 2★ chốt Top 1.",
                "Máu <35 ở 4-2? Dừng mộng Fast 9: roll ổn định ngay Cấp 8 với Zeri + 4 Hát Chính giữ Top 4."
            ),
        },
        {
            "id": "blood_and_thunder",
            "nameVi": "Blood and Thunder (Rell · Vladimir · Zeri)",
            "playstyle": "FAST_9",
            "tier": "S+",
            "avgPlacement": 3.52,
            "top1Rate": 22.8,
            "targetLevel": 9,
            "level8Board": [
                "DA_Rell19", "DA_Thresh19", "DA_Nunu19", "DA_Galio19",
                "DA_Mel19", "DA_Vladimir19", "DA_Bard19", "DA_Zeri19"
            ],
            "finalBoard": [
                u("DA_Rell19", "TANK", 10, False),
                u("DA_Nunu19", "TANK", 9, True),
                u("DA_Thresh19", "TANK", 9, False),
                u("DA_Galio19", "TANK", 7, True),
                u("DA_Smeech19", "FIGHTER", 10, False),
                u("DA_Mel19", "SUPPORT", 9, False),
                u("DA_Bard19", "SUPPORT", 6, True),
                u("DA_Vladimir19", "CARRY", 10, False),
                u("DA_Zeri19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_RnB19", "DA_Virtuosos19", "DA_Arcanist19", "DA_Jazz19", "DA_Frontman19"],
            "emblemSynergies": {
                "DA_Virtuosos19": 18, "DA_Jazz19": 16, "DA_Mosher19": 14,
                "DA_Arcanist19": 12, "DA_Frontman19": 12, "DA_Swiftstriker19": 12,
                "DA_Juggernaut19": 10
            },
            "preferredAugmentTags": ["ECON", "LEVEL_UP", "TRAIT:DA_Virtuosos19", "TRAIT:DA_Jazz19"],
            "coreItemsByUnit": {
                "DA_Vladimir19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_StrikersFlail"],
                "DA_Zeri19": ["DA_KrakensFury", "DA_InfinityEdge", "DA_GiantSlayer"],
                "DA_Rell19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw"],
            },
            "positioningTips": [
                "Rell và Thresh bảo kê 2 đầu hàng 1 để Mel kích R&B buff Vladimir + Zeri.",
                "Vladimir đứng hàng 2–3 lệch giữa tránh bị sốc sát thương trước khi hồi máu.",
                "CẤM dồn Huyết Kiếm/Kiếm Súng cho Vladimir (tự có 30% Hút máu toàn phần)."
            ],
            "stageGuides": _guides(
                "Mở Cổ Điển sớm (Katarina, Nasus, Renata Glasc) để bắt đầu tích thời gian Mê Hoặc mở Thresh.",
                "Lên 6 ở 3-2 giữ chuỗi và cộng dồn Mê Hoặc; nhường đồ AP cho Renata/Ahri cầm hộ.",
                "Đạt Cấp 8: chọn 1 vòng solo tank 2 hàng đầu mở Vladimir, ghép cặp Rell + Mel.",
                "Lên 9 kẹp Smeech (9 hệ thường) và Zeri 2★ hoàn thiện song sát AP/AD.",
                "Máu <35? Bỏ ý định lên 9 tìm Smeech: roll mạnh ở Cấp 8 giữ cặp Vladimir/Jhin + 4 Cổ Điển."
            ),
        },
        {
            "id": "frontman_rnb_disco",
            "nameVi": "4 Hát Chính · 2 R&B · Disco",
            "playstyle": "FAST_9",
            "tier": "S",
            "avgPlacement": 3.68,
            "top1Rate": 20.5,
            "targetLevel": 9,
            "level8Board": [
                "DA_Nunu19", "DA_Shyvana19", "DA_Galio19", "DA_Sett19",
                "DA_Rell19", "DA_Mel19", "DA_Vladimir19", "DA_Zeri19"
            ],
            "finalBoard": [
                u("DA_Nunu19", "TANK", 10, False),
                u("DA_Shyvana19", "TANK", 8, True),
                u("DA_Rell19", "TANK", 9, False),
                u("DA_DrMundo19", "TANK", 9, False),
                u("DA_Galio19", "TANK", 7, True),
                u("DA_Thresh19", "TANK", 8, True),
                u("DA_Mel19", "SUPPORT", 9, False),
                u("DA_Vladimir19", "CARRY", 9, False),
                u("DA_Zeri19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Frontman19", "DA_RnB19", "DA_Nunu19_UniqueTrait", "DA_Arcanist19"],
            "emblemSynergies": {
                "DA_Frontman19": 20, "DA_Jazz19": 14, "DA_Virtuosos19": 14,
                "DA_Arcanist19": 12, "DA_Juggernaut19": 12
            },
            "preferredAugmentTags": ["ECON", "LEVEL_UP", "TRAIT:DA_Frontman19", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Zeri19": ["DA_KrakensFury", "DA_Deathblade", "DA_StrikersFlail"],
                "DA_Vladimir19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Nunu19": ["DA_WarmogsArmor", "DA_SpiritVisage", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Dàn 4 Hát Chính tạo lá chắn tuyến đầu cực dày cho Zeri & Vladimir tích sát thương.",
                "Nunu cầm Giáp Vai Nguyệt Thần/Nỏ Sét giúp bỏ qua kháng thay vì Zeri cầm Cung Xanh."
            ],
            "stageGuides": _guides(
                "Khởi đầu Elise + Sett + Illaoi/Renekton giữ 2–4 Hát Chính đè máu sớm.",
                "Lên 6 ở 3-2 giữ chuỗi, kẹp thêm Pháp Sư/Tốc Kích cầm đồ hộ.",
                "Lên 8 ở 4-2: ổn định khung Nunu + Shyvana + Rell + Mel; làm quest solo tank mở Vladimir.",
                "Lên 9 thêm Dr. Mundo & 2★ toàn bộ 5 vàng chốt Top 1.",
                "Máu <35? Chốt ngay 4 Hát Chính + 2 R&B ở Cấp 8, thay Mundo bằng Sett/Swain."
            ),
        },
        {
            "id": "smeech_operator",
            "nameVi": "Smeech Operator (9 Hệ Exodia)",
            "playstyle": "FAST_9",
            "tier": "S",
            "avgPlacement": 3.58,
            "top1Rate": 23.0,
            "targetLevel": 9,
            "level8Board": [
                "DA_Galio19", "DA_Bard19", "DA_Lucian19", "DA_Rell19",
                "DA_Mel19", "DA_Zeri19", "DA_Nunu19", "DA_DrMundo19"
            ],
            "finalBoard": [
                u("DA_Nunu19", "TANK", 9, False),
                u("DA_DrMundo19", "TANK", 9, False),
                u("DA_Rell19", "TANK", 9, False),
                u("DA_Galio19", "TANK", 7, True),
                u("DA_Smeech19", "FIGHTER", 10, False),
                u("DA_Yone19", "FIGHTER", 7, True),
                u("DA_Lucian19", "SUPPORT", 6, True),
                u("DA_Bard19", "SUPPORT", 7, True),
                u("DA_Zeri19", "CARRY", 9, False),
            ],
            "coreTraits": ["DA_Jazz19", "DA_Mosher19", "DA_Frontman19", "DA_Swiftstriker19"],
            "emblemSynergies": {
                "DA_Jazz19": 22, "DA_Mosher19": 18, "DA_Heartsteel19": 16,
                "DA_Juggernaut19": 14, "DA_Encore19": 10
            },
            "preferredAugmentTags": ["ECON", "LEVEL_UP", "TRAIT:DA_Jazz19", "EMBLEM"],
            "coreItemsByUnit": {
                "DA_Smeech19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_SteraksGage"],
                "DA_Zeri19": ["DA_KrakensFury", "DA_InfinityEdge", "DA_Deathblade"],
                "DA_DrMundo19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_ProtectorsVow"],
            },
            "positioningTips": [
                "Mở Smeech ngay tại Cấp 9 bằng cách xếp 9 hệ thường kích hoạt 1 vòng quái/giao tranh.",
                "Smeech đứng hàng 2 lệch cánh không có tank cứng để quét sạch carry địch."
            ],
            "stageGuides": _guides(
                "Tích vàng tối đa, ưu tiên Lõi Kinh Tế và chuỗi thắng/thua sạch sẽ.",
                "Lên 6/7 bằng Jazz (Lucian, Bard, Galio) + 2–3 hệ lẻ kẹp máu cực rẻ.",
                "Lên 8 giữ máu và để dành vàng; gom sẵn cặp tướng kích thêm hệ cho Cấp 9.",
                "Lên 9 bật đủ 9 hệ thường trong 1 vòng để mở khóa Smeech và roll 2★.",
                "Máu <35? Không thể lên 9 an toàn: chuyển ngay sang Jazz Cấp 7/8 hoặc Zeri Frontman."
            ),
        },
        {
            "id": "malzart_baron",
            "nameVi": "Malzart → Baron Nashor (7g Exodia)",
            "playstyle": "FAST_9",
            "tier": "A",
            "avgPlacement": 3.85,
            "top1Rate": 25.0,
            "targetLevel": 9,
            "level8Board": [
                "DA_Alune19", "DA_Leona19", "DA_Ekko19", "DA_Lux19",
                "DA_Neeko19", "DA_Malzahar19", "DA_Janna19", "DA_KSante19"
            ],
            "finalBoard": [
                u("DA_BaronNashor19", "TANK", 10, False),  # 2 slots!
                u("DA_Leona19", "TANK", 9, False),
                u("DA_Ekko19", "TANK", 7, True),
                u("DA_Alune19", "SUPPORT", 9, False),
                u("DA_Neeko19", "SUPPORT", 6, True),
                u("DA_Lux19", "SUPPORT", 6, True),
                u("DA_Janna19", "SUPPORT", 8, True),
                u("DA_Malzahar19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Prodigy19", "DA_BaronNashor19_UniqueTrait", "DA_Malzahar19_UniqueTrait", "DA_Manager19"],
            "emblemSynergies": {"DA_Prodigy19": 20, "DA_Heartsteel19": 12, "DA_Juggernaut19": 12},
            "preferredAugmentTags": ["ECON", "LEVEL_UP", "TRAIT:DA_Prodigy19", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Malzahar19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_VoidStaff"],
                "DA_BaronNashor19": ["DA_Bloodthirster", "DA_SteraksGage", "DA_TitansResolve"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_BrambleVest"],
            },
            "positioningTips": [
                "Baron Nashor chiếm đúng 2 SLOT đội hình (tổng 8 tướng = 9 slot ở Cấp 9).",
                "Malzahar đứng ô Quản Lý (Spotlight) tích sát thương mở khóa Baron từ Stage 3."
            ],
            "stageGuides": _guides(
                "Bắt sớm Neeko + Lux + Malzahar (Phi Thường) để tích Nhạc Cụ và sát thương sớm.",
                "Ghép sớm Shojin/Găng Bảo Thạch cho Malzahar ở Cấp 7 để đẩy nhanh mốc 60k dmg.",
                "Tìm Alune + Leona mở Quản Lý, đảm bảo giữ máu >=50 chờ đủ điều kiện Baron.",
                "Mở Baron Nashor (nhớ Baron chiếm 2 slot!) và bổ sung Janna hoàn thiện 5 Phi Thường.",
                "Máu <35 và chưa đủ 60k dmg? Chuyển hướng giữ Malzahar 3★ ở Cấp 7/8 cùng 4 Phi Thường."
            ),
        },
        # --- FAST 8 (4-COST & FLEX) ---
        {
            "id": "classical_jhin",
            "nameVi": "Cổ Điển Jhin · Thresh · Vladimir",
            "playstyle": "FAST_8",
            "tier": "S+",
            "avgPlacement": 3.62,
            "top1Rate": 19.5,
            "targetLevel": 8,
            "level8Board": [
                "DA_Thresh19", "DA_Nasus19", "DA_Leona19", "DA_Galio19",
                "DA_Mel19", "DA_Lucian19", "DA_Vladimir19", "DA_Jhin19"
            ],
            "finalBoard": [
                u("DA_Thresh19", "TANK", 10, False),
                u("DA_Nasus19", "TANK", 8, True),
                u("DA_Leona19", "TANK", 8, True),
                u("DA_Galio19", "TANK", 7, True),
                u("DA_Mel19", "SUPPORT", 9, False),
                u("DA_Lucian19", "SUPPORT", 6, True),
                u("DA_Vladimir19", "CARRY", 9, False),
                u("DA_Jhin19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Virtuosos19", "DA_Jazz19", "DA_Arcanist19", "DA_Bodyguard19", "DA_Encore19", "DA_Frontman19"],
            "emblemSynergies": {
                "DA_Virtuosos19": 22, "DA_Jazz19": 16, "DA_Frontman19": 14,
                "DA_Arcanist19": 14, "DA_Encore19": 12, "DA_Bodyguard19": 10
            },
            "preferredAugmentTags": ["TRAIT:DA_Virtuosos19", "COMBAT", "ECON", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Jhin19": ["DA_InfinityEdge", "DA_LastWhisper", "DA_Deathblade"],
                "DA_Vladimir19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Thresh19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw"],
            },
            "positioningTips": [
                "KHÔNG xếp 1 tank solo khi đã có Thresh (cần đứng cùng Nasus/Leona để Thresh nhận hồi máu).",
                "Chỉ solo 1 tank đúng 1 vòng duy nhất lúc cần mở khóa Vladimir ở Cấp 8.",
                "Lên Cấp 9 có thể kẹp thêm Smeech hoặc Rell kích R&B."
            ],
            "stageGuides": _guides(
                "Kích 2 Cổ Điển ngay từ Stage 2 (Katarina/Nasus/Renata) để tích thời gian Mê Hoặc mở Thresh.",
                "Duy trì chuỗi và cầm đồ AD/AP hộ Jhin & Vladimir trên Katarina/Renata.",
                "Lên 8 ở 4-2 xả tiền tìm Jhin 2★, Thresh 2★, Mel; làm 1 vòng solo tank mở Vladimir.",
                "Ổn định 4 Cổ Điển rồi đẩy 9 thêm Rell hoặc Smeech nâng trần Top 1.",
                "Chưa mở được Thresh ở 3-2? Tuyệt đối không ép bài này; chuyển sang Jazz/Heartsteel/Draven."
            ),
        },
        {
            "id": "classical_carnage",
            "nameVi": "Classical Carnage (6 Cổ Điển · Samira)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.88,
            "top1Rate": 17.5,
            "targetLevel": 8,
            "level8Board": [
                "DA_Thresh19", "DA_Nasus19", "DA_Katarina19", "DA_RenataGlasc19",
                "DA_Samira19", "DA_Mel19", "DA_Vladimir19", "DA_Jhin19"
            ],
            "finalBoard": [
                u("DA_Thresh19", "TANK", 10, False),
                u("DA_Nasus19", "TANK", 8, True),
                u("DA_Katarina19", "FIGHTER", 6, True),
                u("DA_RenataGlasc19", "SUPPORT", 6, True),
                u("DA_Mel19", "SUPPORT", 8, True),
                u("DA_Samira19", "CARRY", 7, True),
                u("DA_Vladimir19", "CARRY", 10, False),
                u("DA_Jhin19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Virtuosos19", "DA_Arcanist19"],
            "emblemSynergies": {"DA_Virtuosos19": 25, "DA_Arcanist19": 12, "DA_Frontman19": 10},
            "preferredAugmentTags": ["TRAIT:DA_Virtuosos19", "EMBLEM", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Jhin19": ["DA_InfinityEdge", "DA_LastWhisper", "DA_StrikersFlail"],
                "DA_Vladimir19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Thresh19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_SpiritVisage"],
            },
            "positioningTips": [
                "Đẩy mốc 6 Cổ Điển khuếch đại tối đa hiệu ứng Mê Hoặc cho toàn đội.",
                "Samira mở sớm với 2 trang bị trên tướng Cổ Điển/Ngoại Đạo/Xạ Thuật Sư."
            ],
            "stageGuides": _guides(
                "Đặt Katarina + Nasus + Renata giữ 2 Cổ Điển sớm, lắp 2 đồ lên Samira khi mở.",
                "Lên 6 ở 3-2 giữ chuỗi & tích thời gian Mê Hoặc mở Thresh.",
                "Lên 8 roll hoàn thiện 6 Cổ Điển + Mel, mở Vladimir bằng 1 vòng solo tank.",
                "Nếu có Ấn Cổ Điển ở Cấp 9 bỏ Katarina thay Rell/Smeech tối ưu chất lượng.",
                "Máu <35? Chốt cứng 6 Cổ Điển Cấp 8 với Jhin + Samira + Nasus giữ Top 4."
            ),
        },
        {
            "id": "heartsteel_aphelios",
            "nameVi": "Heartsteel Aphelios · Yone · Leona",
            "playstyle": "FAST_8",
            "tier": "S",
            "avgPlacement": 3.72,
            "top1Rate": 18.8,
            "targetLevel": 8,
            "level8Board": [
                "DA_KSante19", "DA_Leona19", "DA_Sett19", "DA_Yone19",
                "DA_Alune19", "DA_Ezreal19", "DA_Jhin19", "DA_Aphelios19"
            ],
            "finalBoard": [
                u("DA_KSante19", "TANK", 8, True),
                u("DA_Leona19", "TANK", 9, False),
                u("DA_Sett19", "TANK", 6, True),
                u("DA_Yone19", "FIGHTER", 9, False),
                u("DA_Alune19", "SUPPORT", 9, False),
                u("DA_Ezreal19", "SUPPORT", 6, True),
                u("DA_Jhin19", "CARRY", 7, True),
                u("DA_Aphelios19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Heartsteel19", "DA_Manager19", "DA_Bodyguard19", "DA_Encore19"],
            "emblemSynergies": {
                "DA_Heartsteel19": 25, "DA_Mosher19": 16, "DA_Juggernaut19": 14,
                "DA_Bodyguard19": 12, "DA_Encore19": 12
            },
            "preferredAugmentTags": ["TRAIT:DA_Heartsteel19", "COMBAT", "ECON", "EMBLEM"],
            "coreItemsByUnit": {
                "DA_Aphelios19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Yone19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_EdgeOfNight"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Đặt Aphelios vào ô Quản Lý (Spotlight) của Alune + Leona để bùng sát thương.",
                "Kích đủ mốc 3 hoặc 5 Heartsteel (Ấn Heartsteel cộng 3% Chống Chịu — tuyệt đối không để lẻ 2/3)."
            ],
            "stageGuides": _guides(
                "Mở 3 Heartsteel sớm (Kayn, Sett, Ezreal) tích Bias sớm; giữ đồ AD cho Yone/Aphelios.",
                "Lên 6/7 gom 4 tướng Heartsteel/Phi Thường để mở Alune ngay ở Cấp 7.",
                "Lên 8 lên 2★ Alune hoặc Yone để mở Aphelios ngay trong vòng kế tiếp.",
                "Đẩy 9 thêm Smeech/Rell hoặc 7 Heartsteel nếu có Ấn.",
                "Máu <35? Roll ở Cấp 8 ổn định Yone 2★ + Leona 2★ + Ezreal/Jhin giữ Top 4."
            ),
        },
        {
            "id": "heartsteel_yone_slayer",
            "nameVi": "Heartsteel Đồ Tể (Yone · Smeech · Ezreal)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.84,
            "top1Rate": 19.0,
            "targetLevel": 8,
            "level8Board": [
                "DA_KSante19", "DA_Sett19", "DA_Kayn19", "DA_Viego19",
                "DA_Yone19", "DA_Ezreal19", "DA_Alune19", "DA_Smeech19"
            ],
            "finalBoard": [
                u("DA_KSante19", "TANK", 8, True),
                u("DA_Sett19", "TANK", 6, True),
                u("DA_Kayn19", "FIGHTER", 6, True),
                u("DA_Viego19", "FIGHTER", 8, True),
                u("DA_Yone19", "FIGHTER", 10, False),
                u("DA_Alune19", "SUPPORT", 8, True),
                u("DA_Ezreal19", "CARRY", 7, True),
                u("DA_Smeech19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Heartsteel19", "DA_Mosher19"],
            "emblemSynergies": {
                "DA_Heartsteel19": 24, "DA_Mosher19": 24, "DA_Juggernaut19": 18,
                "DA_Jazz19": 14, "DA_Frontman19": 10
            },
            "preferredAugmentTags": ["TRAIT:DA_Heartsteel19", "TRAIT:DA_Mosher19", "EMBLEM", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Yone19": ["DA_TitansResolve", "DA_Bloodthirster", "DA_SteraksGage"],
                "DA_Smeech19": ["DA_InfinityEdge", "DA_Bloodthirster", "DA_EdgeOfNight"],
                "DA_KSante19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Bài này cực hợp khi sở hữu combo Ấn Heartsteel + Đồ Tể + Dũng Sĩ (dễ kích 4 Đồ Tể & 5 Heartsteel).",
                "Dàn Đồ Tể dồn 1 cánh xé hàng tank địch thật nhanh cho Yone càn quét."
            ],
            "stageGuides": _guides(
                "Đầu game Kayn + Sett + Ezreal (3 Heartsteel) + Camille/Katarina cầm đồ Yone.",
                "Lên 7 mở Alune và bổ sung Viego kích mốc Đồ Tể.",
                "Lên 8 roll Yone 2★ + K'Sante 2★ + Alune 2★ chốt cứng khung 5 Heartsteel.",
                "Lên 9 kẹp Smeech (hoặc Yasuo/Ekko nếu có Ấn Dũng Sĩ) chạm trần Top 1.",
                "Máu <35? Roll ngay Cấp 8 với Yasuo/Viego thay Smeech để giữ Top 4."
            ),
        },
        {
            "id": "vertical_7_heartsteel",
            "nameVi": "7 Heartsteel Fan Club (Aphelios · Yone)",
            "playstyle": "VERTICAL",
            "tier": "A",
            "avgPlacement": 3.76,
            "top1Rate": 21.0,
            "targetLevel": 9,
            "level8Board": [
                "DA_KSante19", "DA_Sett19", "DA_Kayn19", "DA_Yone19",
                "DA_Alune19", "DA_Ezreal19", "DA_Leona19", "DA_Aphelios19"
            ],
            "finalBoard": [
                u("DA_KSante19", "TANK", 8, False),
                u("DA_Leona19", "TANK", 9, False),
                u("DA_Sett19", "TANK", 6, False),
                u("DA_Kayn19", "FIGHTER", 6, True),
                u("DA_Yone19", "FIGHTER", 9, False),
                u("DA_Alune19", "SUPPORT", 9, False),
                u("DA_Ezreal19", "SUPPORT", 7, False),
                u("DA_Aphelios19", "CARRY", 10, False),
                u("DA_Smeech19", "FIGHTER", 9, True),
            ],
            "coreTraits": ["DA_Heartsteel19", "DA_Mosher19", "DA_Manager19", "DA_Bodyguard19"],
            "emblemSynergies": {"DA_Heartsteel19": 28, "DA_Mosher19": 18, "DA_Juggernaut19": 12},
            "preferredAugmentTags": ["TRAIT:DA_Heartsteel19", "EMBLEM", "ECON"],
            "coreItemsByUnit": {
                "DA_Aphelios19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_GiantSlayer"],
                "DA_Yone19": ["DA_TitansResolve", "DA_SteraksGage", "DA_Bloodthirster"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Ưu tiên chơi khi có Ấn Heartsteel hoặc Lõi Vương Miện Heartsteel để tránh bỏ slot yếu.",
                "Aphelios/Yone nhận cả 2 Bias ở mốc 5–7 tạo sức mạnh cuối trận áp đảo."
            ],
            "stageGuides": _guides(
                "3 Heartsteel sớm ngay Stage 2, tích thắng/thua thông minh giữ máu.",
                "Lên 7 gom 4 tướng kích Alune để mở đường tới Aphelios.",
                "Lên 8 roll Alune/Yone 2★ mở Aphelios và ổn định 5 Heartsteel.",
                "Lên 9 chốt mốc 7 Heartsteel kèm Smeech/Ấn Heartsteel.",
                "Máu <35? Chốt cứng 5 Heartsteel ở Cấp 8 với Leona 2★, bỏ mộng 7 Heartsteel."
            ),
        },
        {
            "id": "true_damage_fast8",
            "nameVi": "True Damage (Akali TD · Senna · Ekko)",
            "playstyle": "FAST_8",
            "tier": "S",
            "avgPlacement": 3.74,
            "top1Rate": 19.8,
            "targetLevel": 8,
            "level8Board": [
                "DA_Ekko19", "DA_Kennen19", "DA_Yasuo19", "DA_Qiyana19",
                "DA_Senna19", "DA_Akali_TrueDamage19", "DA_Vi19", "DA_MissFortune19"
            ],
            "finalBoard": [
                u("DA_Ekko19", "TANK", 9, False),
                u("DA_Vi19", "TANK", 9, False),
                u("DA_Kennen19", "TANK", 6, True),
                u("DA_Yasuo19", "FIGHTER", 8, True),
                u("DA_Qiyana19", "FIGHTER", 6, True),
                u("DA_Akali_TrueDamage19", "CARRY", 10, False),
                u("DA_Senna19", "CARRY", 9, False),
                u("DA_MissFortune19", "CARRY", 8, True),
            ],
            "coreTraits": ["DA_TrueDamage19", "DA_Hitmaker19", "DA_Juggernaut19"],
            "emblemSynergies": {"DA_TrueDamage19": 25, "DA_Mosher19": 14, "DA_Juggernaut19": 14, "DA_Hitmaker19": 12},
            "preferredAugmentTags": ["TRAIT:DA_TrueDamage19", "COMBAT", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Akali_TrueDamage19": ["DA_EdgeOfNight", "DA_HandOfJustice", "DA_InfinityEdge"],
                "DA_Senna19": ["DA_SpearOfShojin", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Ekko19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "A-Side (Thắng) và B-Side (Thua) đổi thưởng — theo dõi chuỗi để tích 320 Bling mở Akali (TD).",
                "Akali (TD) đứng hàng 1 cánh yếu lao thẳng tuyến sau."
            ],
            "stageGuides": _guides(
                "3 True Damage sớm (Kennen, Qiyana, Ekko/Senna) tích điểm Bling từ đầu trận.",
                "Lên 7 đủ 7 cấp sao TD/Slayer mở Yasuo ngay, giữ máu quanh 40 vàng.",
                "Đạt 320 Bling mở Akali (TD) -> chốt 5 True Damage kèm Vi + Miss Fortune.",
                "Lên 9 thêm Smeech hoặc Rell tăng tuyến đầu.",
                "Chưa tích Bling ở 3-2? Không ép Akali (TD); đổi sang Senna Reroll hoặc K/DA."
            ),
        },
        {
            "id": "deadly_duet_xayah_lee",
            "nameVi": "Deadly Duet (Xayah · Lee Sin · Wukong)",
            "playstyle": "FAST_8",
            "tier": "S+",
            "avgPlacement": 3.55,
            "top1Rate": 21.5,
            "targetLevel": 8,
            "level8Board": [
                "DA_Wukong19", "DA_Leona19", "DA_LeeSin19", "DA_Janna19",
                "DA_Alune19", "DA_Xayah19", "DA_MissFortune19", "DA_Rell19"
            ],
            "finalBoard": [
                u("DA_Wukong19", "TANK", 10, False),
                u("DA_Leona19", "TANK", 8, True),
                u("DA_Rell19", "TANK", 8, True),
                u("DA_LeeSin19", "FIGHTER", 10, False),
                u("DA_Alune19", "SUPPORT", 8, True),
                u("DA_Janna19", "SUPPORT", 9, False),
                u("DA_MissFortune19", "CARRY", 8, True),
                u("DA_Xayah19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Heavenscale19", "DA_Hitmaker19", "DA_Manager19", "DA_Prodigy19"],
            "emblemSynergies": {"DA_Hitmaker19": 16, "DA_Prodigy19": 14, "DA_Bodyguard19": 12, "DA_Heartsteel19": 10},
            "preferredAugmentTags": ["ECON", "LEVEL_UP", "TRAIT:DA_Heavenscale19", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Xayah19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_LeeSin19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_EdgeOfNight"],
                "DA_Wukong19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_SpiritVisage"],
            },
            "positioningTips": [
                "Cả 3 quest Cổ Phong (Wukong, Janna, Lee Sin) chỉ tính khi có Xayah trên sân — lên cấp sớm!",
                "Lợi tức 25 vàng từ lúc có Xayah mở Janna, 40 sát thương người chơi mở Lee Sin."
            ],
            "stageGuides": _guides(
                "Tích vàng mạnh và chuỗi thắng để lên Cấp 7/8 sớm bắt Xayah đầu tiên.",
                "Ngay khi có Xayah trên sân: giữ >=50 vàng ăn lãi mở Janna + dồn đồ gây 25k dmg mở Wukong.",
                "Lên 8 hoàn thiện 4 Cổ Phong (Wukong + Janna + Lee Sin + Xayah) kẹp Hitmaker/Quản Lý.",
                "Cổ Phong cộng chỉ số theo cấp độ — ưu tiên đẩy Cấp 9 kẹp Zeri/Smeech.",
                "Máu <35 và chưa có Xayah? Rẽ ngay sang Hitmaker/Backline Bangers với Miss Fortune + Jinx."
            ),
        },
        {
            "id": "gu_feng_groove",
            "nameVi": "Gu Feng Groove (Xayah · Janna · Alune)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.82,
            "top1Rate": 18.2,
            "targetLevel": 8,
            "level8Board": [
                "DA_Wukong19", "DA_Leona19", "DA_Ekko19", "DA_LeeSin19",
                "DA_Janna19", "DA_Alune19", "DA_Malzahar19", "DA_Xayah19"
            ],
            "finalBoard": [
                u("DA_Wukong19", "TANK", 10, False),
                u("DA_Leona19", "TANK", 8, True),
                u("DA_Ekko19", "TANK", 7, True),
                u("DA_LeeSin19", "FIGHTER", 9, False),
                u("DA_Alune19", "SUPPORT", 9, False),
                u("DA_Malzahar19", "SUPPORT", 7, True),
                u("DA_Janna19", "SUPPORT", 9, False),
                u("DA_Xayah19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Heavenscale19", "DA_Prodigy19", "DA_Manager19"],
            "emblemSynergies": {"DA_Prodigy19": 20, "DA_Heartsteel19": 12, "DA_Hitmaker19": 12},
            "preferredAugmentTags": ["ECON", "LEVEL_UP", "TRAIT:DA_Heavenscale19", "TRAIT:DA_Prodigy19"],
            "coreItemsByUnit": {
                "DA_Xayah19": ["DA_InfinityEdge", "DA_Deathblade", "DA_GuinsoosRageblade"],
                "DA_Janna19": ["DA_SpearOfShojin", "DA_Morellonomicon", "DA_VoidStaff"],
                "DA_Wukong19": ["DA_WarmogsArmor", "DA_DragonsClaw", "DA_BrambleVest"],
            },
            "positioningTips": [
                "Janna buff Ân Phong cho Xayah & Lee Sin đứng gần; Malzahar/Alune bơm năng lượng qua 3 Phi Thường."
            ],
            "stageGuides": _guides(
                "Tích vàng nhanh với Phi Thường (Neeko/Lux/Malzahar).",
                "Lên 7 tìm sớm Xayah kích quest Cổ Phong.",
                "Ổn định Wukong + Xayah + Janna + Alune ở Cấp 8.",
                "Lên 9 bổ sung Miss Fortune hoặc Baron/Smeech.",
                "Chưa có Xayah/Janna ở 4-2? Xoay về Phi Thường + Quản Lý."
            ),
        },
        {
            "id": "wall_of_sound",
            "nameVi": "Wall of Sound (4 Hát Chính · Jhin/Zeri)",
            "playstyle": "FAST_8",
            "tier": "S",
            "avgPlacement": 3.70,
            "top1Rate": 17.8,
            "targetLevel": 8,
            "level8Board": [
                "DA_Nunu19", "DA_Shyvana19", "DA_Galio19", "DA_Sett19",
                "DA_Bard19", "DA_Lucian19", "DA_Zeri19", "DA_Jhin19"
            ],
            "finalBoard": [
                u("DA_Nunu19", "TANK", 10, False),
                u("DA_Shyvana19", "TANK", 9, False),
                u("DA_Galio19", "TANK", 8, True),
                u("DA_Sett19", "TANK", 6, True),
                u("DA_Bard19", "SUPPORT", 7, True),
                u("DA_Lucian19", "SUPPORT", 6, True),
                u("DA_Jhin19", "CARRY", 9, False),
                u("DA_Zeri19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Frontman19", "DA_Jazz19", "DA_Swiftstriker19", "DA_Encore19"],
            "emblemSynergies": {"DA_Frontman19": 22, "DA_Jazz19": 18, "DA_Swiftstriker19": 14, "DA_Virtuosos19": 12},
            "preferredAugmentTags": ["TRAIT:DA_Frontman19", "COMBAT", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Zeri19": ["DA_KrakensFury", "DA_InfinityEdge", "DA_Deathblade"],
                "DA_Jhin19": ["DA_SpearOfShojin", "DA_InfinityEdge", "DA_GiantSlayer"],
                "DA_Nunu19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Tuyến đầu 4 Hát Chính rất trâu, dễ cứu Top 4 ngay tại Cấp 8 mà không cần mở khóa khó.",
                "Dàn ngang 4 Hát Chính trước mặt Jhin + Zeri."
            ],
            "stageGuides": _guides(
                "Mở Elise + Sett + Renekton giữ máu cực khỏe đầu game.",
                "Nâng lên 4 Hát Chính + 2 Tốc Kích/Jazz ở 3-2.",
                "Roll ở Cấp 8 nâng Shyvana/Nunu/Jhin 2★ để chốt Top 4 cực an toàn.",
                "Nếu dư máu vàng đẩy 9 thêm Rell + Vladimir hoặc Smeech.",
                "Bài này chính là bến đỗ cứu Top 4 tốt nhất cho các ván ít máu từ Fast 9."
            ),
        },
        {
            "id": "backline_bangers",
            "nameVi": "Backline Bangers (4 Hitmaker · MF · Jinx)",
            "playstyle": "FAST_8",
            "tier": "S",
            "avgPlacement": 3.73,
            "top1Rate": 18.2,
            "targetLevel": 8,
            "level8Board": [
                "DA_Shyvana19", "DA_Leona19", "DA_Galio19", "DA_Amumu19",
                "DA_Lucian19", "DA_Xayah19", "DA_Jinx19", "DA_MissFortune19"
            ],
            "finalBoard": [
                u("DA_Amumu19", "TANK", 9, False),
                u("DA_Shyvana19", "TANK", 9, False),
                u("DA_Leona19", "TANK", 8, True),
                u("DA_Galio19", "TANK", 7, True),
                u("DA_Lucian19", "SUPPORT", 6, True),
                u("DA_Xayah19", "CARRY", 9, False),
                u("DA_Jinx19", "CARRY", 10, False),
                u("DA_MissFortune19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Hitmaker19", "DA_Jazz19", "DA_Frontman19", "DA_Amumu19_UniqueTrait"],
            "emblemSynergies": {"DA_Hitmaker19": 22, "DA_Jazz19": 16, "DA_Frontman19": 14, "DA_IonicSpark19": 12},
            "preferredAugmentTags": ["TRAIT:DA_Hitmaker19", "COMBAT", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Jinx19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_MissFortune19": ["DA_SpearOfShojin", "DA_InfinityEdge", "DA_GiantSlayer"],
                "DA_Amumu19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_BrambleVest"],
            },
            "positioningTips": [
                "Amumu (Emo) đứng tách riêng 1 mình ở hàng trước để tối đa sát thương/chống chịu nội tại.",
                "Mở Jinx ở Cấp 7 bằng cách lắp 3 trang bị lên 1 tướng Ionic Spark hoặc Hitmaker."
            ],
            "stageGuides": _guides(
                "Lucian + Tristana/Senna sớm kích 2 Hitmaker giữ chuỗi cực dễ.",
                "Lên 7 gắn 3 đồ lên Hitmaker/Ionic Spark mở khóa Jinx ngay vòng kế.",
                "Lên 8 hoàn thiện 4 Hitmaker (MF + Jinx + Xayah + Lucian) + dàn tank Amumu/Shyvana.",
                "Lên 9 kẹp thêm Zeri/Nunu/Rell tăng trần sát thương.",
                "Máu <35? Roll ngay Cấp 8 với Amumu 2★ + Jinx 2★ giữ Top 4 rất ổn định."
            ),
        },
        {
            "id": "ionic_icons_jinx",
            "nameVi": "Ionic Icons (7 Ionic Spark · Jinx · Shyvana)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.89,
            "top1Rate": 17.5,
            "targetLevel": 8,
            "level8Board": [
                "DA_Shyvana19", "DA_Tibbers19", "DA_Briar19", "DA_Annie19",
                "DA_Lux19", "DA_Aurora19", "DA_Jinx19", "DA_MissFortune19"
            ],
            "finalBoard": [
                u("DA_Shyvana19", "TANK", 10, False),
                u("DA_Tibbers19", "TANK", 9, False),
                u("DA_Briar19", "FIGHTER", 7, True),
                u("DA_Annie19", "SUPPORT", 6, True),
                u("DA_Lux19", "SUPPORT", 6, True),
                u("DA_Aurora19", "CARRY", 8, True),
                u("DA_Jinx19", "CARRY", 10, False),
                u("DA_MissFortune19", "CARRY", 8, True),
            ],
            "coreTraits": ["DA_IonicSpark19", "DA_Hitmaker19"],
            "emblemSynergies": {"DA_IonicSpark19": 25, "DA_Hitmaker19": 14, "DA_Frontman19": 12, "DA_Arcanist19": 10},
            "preferredAugmentTags": ["TRAIT:DA_IonicSpark19", "EMBLEM", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Jinx19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_Deathblade"],
                "DA_Aurora19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_Morellonomicon"],
                "DA_Shyvana19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw"],
            },
            "positioningTips": [
                "Lên Annie 2★ + 1 đồ mở Tibbers sớm; ở Cấp 7 gắn 3 đồ lên tướng Ionic Spark mở Jinx.",
                "Dùng Charm/Encore từ Ionic Spark để đẩy mốc lực chiến giữa trận."
            ],
            "stageGuides": _guides(
                "3 Ionic Spark từ Stage 2 (Elise, Yunara, Annie) tích cổ vũ Fan.",
                "Lên 6–7 mở Tibbers (Annie 2★ + 1 đồ) rồi mở Jinx (3 đồ).",
                "Hoàn thiện 7 Ionic Spark + Miss Fortune ở Cấp 8.",
                "Nếu tích đủ 250 Fan cheers mở Gwen thay Briar/Lux ở Cấp 8/9.",
                "Máu <35? Chốt cứng 5 Ionic Spark + 2 Hitmaker giữ Top 4."
            ),
        },
        {
            "id": "kda_rising_stars",
            "nameVi": "K/DA Rising Stars (7 K/DA · Ahri · Leona)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.86,
            "top1Rate": 17.0,
            "targetLevel": 8,
            "level8Board": [
                "DA_Leona19", "DA_Gragas19", "DA_Lillia19", "DA_Evelynn19",
                "DA_Neeko19", "DA_Kaisa19", "DA_19_Ahri", "DA_AkaliKDA19"
            ],
            "finalBoard": [
                u("DA_Leona19", "TANK", 10, False),
                u("DA_Gragas19", "TANK", 7, True),
                u("DA_Lillia19", "TANK", 6, True),
                u("DA_Evelynn19", "FIGHTER", 8, False),
                u("DA_Neeko19", "SUPPORT", 6, True),
                u("DA_Kaisa19", "CARRY", 9, False),
                u("DA_19_Ahri", "CARRY", 10, False),
                u("DA_AkaliKDA19", "CARRY", 9, True),
            ],
            "coreTraits": ["DA_KDA19"],
            "emblemSynergies": {"DA_KDA19": 25, "DA_Choreographer19": 12, "DA_Bodyguard19": 12, "DA_Juggernaut19": 10},
            "preferredAugmentTags": ["TRAIT:DA_KDA19", "EMBLEM", "COMBAT"],
            "coreItemsByUnit": {
                "DA_19_Ahri": ["DA_BlueBuff", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Kaisa19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "K/DA tính TỔNG CẤP SAO — ưu tiên bắt lên 2★ các tướng 1–3g để sớm mở Akali (K/DA).",
                "Tuyệt đối không mở/dùng Akali (TD) nếu đang muốn mở Akali (K/DA)."
            ],
            "stageGuides": _guides(
                "3 K/DA (Lillia, Neeko, Gragas) mở ngay Evelynn, lên 2★ để gom sao K/DA.",
                "Giữ 5 K/DA + Kai'Sa cầm đồ AD/AP phụ.",
                "Lên 8 hoàn thiện Ahri 2★ + Leona 2★, đạt 12 cấp sao duy nhất mở Akali (K/DA).",
                "Có Ấn K/DA đẩy mốc 10/13 sao vượt ngưỡng Top 1.",
                "Nếu chưa đủ sao mở Akali K/DA -> kẹp thêm Rell/Rakan hoặc Choreographer."
            ),
        },
        {
            "id": "ahris_groove",
            "nameVi": "Ahri's Groove (Biên Đạo · K/DA Ahri)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.83,
            "top1Rate": 16.8,
            "targetLevel": 8,
            "level8Board": [
                "DA_Garen19", "DA_Leona19", "DA_Viego19", "DA_Nidalee19",
                "DA_Syndra19", "DA_RenataGlasc19", "DA_19_Ahri", "DA_Rakan19"
            ],
            "finalBoard": [
                u("DA_Garen19", "TANK", 10, False),
                u("DA_Leona19", "TANK", 8, True),
                u("DA_Viego19", "FIGHTER", 7, True),
                u("DA_Nidalee19", "FIGHTER", 8, True),
                u("DA_Syndra19", "SUPPORT", 6, True),
                u("DA_RenataGlasc19", "SUPPORT", 6, True),
                u("DA_19_Ahri", "CARRY", 10, False),
                u("DA_Rakan19", "CARRY", 10, True),
            ],
            "coreTraits": ["DA_Choreographer19", "DA_Garen19_UniqueTrait"],
            "emblemSynergies": {"DA_Choreographer19": 22, "DA_KDA19": 14, "DA_Bodyguard19": 10},
            "preferredAugmentTags": ["TRAIT:DA_Choreographer19", "COMBAT", "ECON"],
            "coreItemsByUnit": {
                "DA_19_Ahri": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Garen19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_SpiritVisage"],
                "DA_Nidalee19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_HandOfJustice"],
            },
            "positioningTips": [
                "Tối ưu các ô Khiêu Vũ Biên Đạo cho Ahri & Garen.",
                "Nếu không đủ chuỗi mở Rakan, thay Rakan bằng Evelynn/Neeko kích 3 K/DA."
            ],
            "stageGuides": _guides(
                "Renata + Syndra + Lillia giữ máu và cầm đồ phép.",
                "Lên 6–7 chuyển dần sang 3–4 Biên Đạo.",
                "Lên 8 roll Ahri 2★ + Garen 2★ + Nidalee, kẹp Leona.",
                "Đẩy 9 thêm Rakan (nếu đã mở) hoàn thiện trần Top 1.",
                "Máu <35? Bỏ Rakan, kẹp ngay K/DA (Evelynn/Neeko) để chắc Top 4."
            ),
        },
        {
            "id": "mosh_pit_slayers",
            "nameVi": "Mosh Pit Mayhem (6 Đồ Tể · Yone · Smeech)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.87,
            "top1Rate": 18.0,
            "targetLevel": 8,
            "level8Board": [
                "DA_Briar19", "DA_Camille19", "DA_Katarina19", "DA_Kayn19",
                "DA_Viego19", "DA_Yasuo19", "DA_Yone19", "DA_Smeech19"
            ],
            "finalBoard": [
                u("DA_Yasuo19", "FIGHTER", 9, False),
                u("DA_Viego19", "FIGHTER", 9, False),
                u("DA_Yone19", "FIGHTER", 10, False),
                u("DA_Briar19", "FIGHTER", 7, True),
                u("DA_Camille19", "FIGHTER", 6, True),
                u("DA_Katarina19", "FIGHTER", 6, True),
                u("DA_Kayn19", "FIGHTER", 6, True),
                u("DA_Smeech19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Mosher19"],
            "emblemSynergies": {"DA_Mosher19": 28, "DA_Heartsteel19": 16, "DA_Pentakill19": 14, "DA_Jazz19": 12},
            "preferredAugmentTags": ["TRAIT:DA_Mosher19", "EMBLEM", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Yone19": ["DA_TitansResolve", "DA_EdgeOfNight", "DA_SteraksGage"],
                "DA_Smeech19": ["DA_InfinityEdge", "DA_EdgeOfNight", "DA_HandOfJustice"],
                "DA_Viego19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_Quicksilver"],
            },
            "positioningTips": [
                "6 Đồ Tể tự có Hút máu lớn → tránh dư Huyết Kiếm ở mọi tướng phụ, ưu tiên Giáp/Chống sốc (Áo Choàng Bóng Tối).",
                "Nếu có Ấn Đồ Tể, bỏ Katarina hoặc Kayn thay Tank cứng (Thresh/Leona/Zac)."
            ],
            "stageGuides": _guides(
                "Kayn + Katarina + Camille kích 2–4 Đồ Tể giữ nhịp giao tranh.",
                "Lên 7 gom 7 sao TD/Slayer mở Yasuo ngay, bổ sung Viego.",
                "Roll mạnh Cấp 8 chốt 6 Đồ Tể (Yone 2★ + Viego 2★ + Yasuo 2★).",
                "Lên 9 thêm Smeech hoặc Tank 5g (Rell/Nunu/Dr. Mundo).",
                "Chưa có Smeech? Giữ 4 Đồ Tể + 2/3 Tank (Heartsteel/Dũng Sĩ) an toàn Top 4."
            ),
        },
        {
            "id": "vertical_6_juggernaut",
            "nameVi": "6 Dũng Sĩ · Zeri · EDM",
            "playstyle": "VERTICAL",
            "tier": "A",
            "avgPlacement": 3.90,
            "top1Rate": 16.5,
            "targetLevel": 8,
            "level8Board": [
                "DA_Vi19", "DA_Yorick19", "DA_Zac19", "DA_Braum19",
                "DA_Ekko19", "DA_Gragas19", "DA_Jax19", "DA_Zeri19"
            ],
            "finalBoard": [
                u("DA_Vi19", "TANK", 10, False),
                u("DA_Yorick19", "TANK", 9, False),
                u("DA_Zac19", "TANK", 9, False),
                u("DA_Braum19", "TANK", 7, True),
                u("DA_Ekko19", "TANK", 7, True),
                u("DA_Gragas19", "TANK", 6, True),
                u("DA_Jax19", "FIGHTER", 7, True),
                u("DA_Zeri19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Juggernaut19", "DA_EDM19", "DA_Swiftstriker19"],
            "emblemSynergies": {"DA_Juggernaut19": 28, "DA_Swiftstriker19": 14, "DA_Heartsteel19": 12, "DA_Mosher19": 12},
            "preferredAugmentTags": ["TRAIT:DA_Juggernaut19", "EMBLEM", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Zeri19": ["DA_KrakensFury", "DA_Deathblade", "DA_InfinityEdge"],
                "DA_Vi19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_SteraksGage"],
                "DA_Zac19": ["DA_WarmogsArmor", "DA_Evenshroud", "DA_SpiritVisage"],
            },
            "positioningTips": [
                "Zac mở ở Cấp 7 bằng 5 cấp sao Beach Pop/Juggernaut duy nhất.",
                "6 Dũng Sĩ cực kỳ cứng trước sát thủ/sốc dmg; Zeri thoải mái xả sát thương tuyến sau."
            ],
            "stageGuides": _guides(
                "Olaf + Taric + Annie giữ 2–4 Dũng Sĩ cực rẻ ở đầu game.",
                "Lên 7 tìm 5 tướng Dũng Sĩ/Beach Pop mở Zac ngay.",
                "Lên 8 hoàn thiện 6 Dũng Sĩ + Jax (2 EDM) + Zeri (2 Tốc Kích).",
                "Có Ấn Dũng Sĩ bỏ Gragas thay Smeech hoặc Nunu.",
                "Bài cứu Top 4 tuyệt vời khi ra nhiều đồ tank + Ấn Dũng Sĩ."
            ),
        },
        {
            "id": "vertical_6_bodyguard",
            "nameVi": "6 Vệ Sĩ · Jhin · Alune",
            "playstyle": "VERTICAL",
            "tier": "A",
            "avgPlacement": 3.92,
            "top1Rate": 15.8,
            "targetLevel": 8,
            "level8Board": [
                "DA_Leona19", "DA_Tibbers19", "DA_KSante19", "DA_Nasus19",
                "DA_Jax19", "DA_Kennen19", "DA_Lillia19", "DA_Jhin19"
            ],
            "finalBoard": [
                u("DA_Leona19", "TANK", 10, False),
                u("DA_Tibbers19", "TANK", 9, False),
                u("DA_KSante19", "TANK", 8, True),
                u("DA_Nasus19", "TANK", 7, True),
                u("DA_Jax19", "FIGHTER", 6, True),
                u("DA_Kennen19", "TANK", 6, True),
                u("DA_Lillia19", "TANK", 6, True),
                u("DA_Jhin19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Bodyguard19"],
            "emblemSynergies": {"DA_Bodyguard19": 28, "DA_Virtuosos19": 12, "DA_KDA19": 10},
            "preferredAugmentTags": ["TRAIT:DA_Bodyguard19", "EMBLEM", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Jhin19": ["DA_InfinityEdge", "DA_LastWhisper", "DA_Deathblade"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_DragonsClaw", "DA_SunfireCape"],
                "DA_Tibbers19": ["DA_IonicSpark", "DA_GargoyleStoneplate", "DA_SpiritVisage"],
            },
            "positioningTips": [
                "Dàn 6 Vệ Sĩ khiêu khích toàn bộ sát thương cho Jhin tự do bắn hạ từng mục tiêu.",
                "Mở Tibbers bằng Annie 2★ + 1 đồ rồi bán Annie sau khi có đủ khung."
            ],
            "stageGuides": _guides(
                "Kennen + Lillia + Jax + Annie (2★ cầm 1 đồ) giữ máu và mở Tibbers.",
                "Lên 6/7 nâng 4 Vệ Sĩ + Jhin/Seraphine cầm đồ carry.",
                "Lên 8 hoàn thiện 6 Vệ Sĩ + Jhin 2★ chốt Top 4 cực chắc.",
                "Nếu lên 9 hoặc có Ấn Vệ Sĩ thêm Alune/Thresh/Vladimir.",
                "Rất dễ chơi khi máu thấp vì dàn tank rẻ tiền."
            ),
        },
        {
            "id": "vertical_7_pentakill",
            "nameVi": "7 Pentakill (Mordekaiser · Kayle · Zeri)",
            "playstyle": "VERTICAL",
            "tier": "A",
            "avgPlacement": 3.81,
            "top1Rate": 19.2,
            "targetLevel": 8,
            "level8Board": [
                "DA_Mordekaiser19", "DA_Yorick19", "DA_Viego19", "DA_Olaf19",
                "DA_Karthus19", "DA_Gnar19", "DA_Kayle19", "DA_Zeri19"
            ],
            "finalBoard": [
                u("DA_Mordekaiser19", "TANK", 10, False),
                u("DA_Yorick19", "TANK", 9, False),
                u("DA_Olaf19", "FIGHTER", 6, True),
                u("DA_Viego19", "FIGHTER", 9, False),
                u("DA_Karthus19", "SUPPORT", 7, True),
                u("DA_Gnar19", "SUPPORT", 6, True),
                u("DA_Kayle19", "CARRY", 9, False),
                u("DA_Zeri19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Pentakill19", "DA_Swiftstriker19"],
            "emblemSynergies": {"DA_Pentakill19": 28, "DA_Mosher19": 14, "DA_Swiftstriker19": 14, "DA_Juggernaut19": 12},
            "preferredAugmentTags": ["TRAIT:DA_Pentakill19", "EMBLEM", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Kayle19": ["DA_GuinsoosRageblade", "DA_JeweledGauntlet", "DA_GiantSlayer"],
                "DA_Zeri19": ["DA_KrakensFury", "DA_InfinityEdge", "DA_Deathblade"],
                "DA_Mordekaiser19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw"],
            },
            "positioningTips": [
                "Lên Cấp 7 đủ 4 tướng Pentakill/Swiftstriker mở Kayle; gom 10 tổng cấp sao Pentakill duy nhất mở Mordekaiser.",
                "Có Ấn Pentakill giúp thay Gnar/Olaf bằng Tank/Support 5 vàng mạnh hơn hẳn."
            ],
            "stageGuides": _guides(
                "3 Pentakill từ Stage 2 (Gnar, Olaf, Karthus) + bắt trùng lên 2★ tích sao.",
                "Lên 7 kích 4 Pentakill/Tốc Kích mở Kayle và gom Viego/Yorick.",
                "Đạt 10 sao Pentakill mở Mordekaiser -> hoàn thiện 7 Pentakill + Zeri ở Cấp 8.",
                "Lên 9 thêm Smeech kích Đồ Tể cùng Viego.",
                "Thiếu Mordekaiser khi máu thấp? Chốt 5 Pentakill + 2/4 Dũng Sĩ."
            ),
        },
        {
            "id": "greatest_tricks_tf",
            "nameVi": "Greatest Tricks (4 Xạ Thuật Sư · TF · Vayne)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.85,
            "top1Rate": 17.5,
            "targetLevel": 8,
            "level8Board": [
                "DA_Braum19", "DA_Illaoi19", "DA_Leona19", "DA_Locke19",
                "DA_Draven19", "DA_Kaisa19", "DA_Vayne19", "DA_TwistedFate19"
            ],
            "finalBoard": [
                u("DA_Braum19", "TANK", 9, True),
                u("DA_Illaoi19", "TANK", 7, True),
                u("DA_Leona19", "TANK", 9, False),
                u("DA_Locke19", "FIGHTER", 7, True),
                u("DA_Draven19", "CARRY", 8, True),
                u("DA_Kaisa19", "CARRY", 8, True),
                u("DA_Vayne19", "CARRY", 9, False),
                u("DA_TwistedFate19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Trickshot19", "DA_Illbeats19", "DA_TwistedFate19_UniqueTrait"],
            "emblemSynergies": {"DA_Illbeats19": 14, "DA_DemonVision19": 12, "DA_KDA19": 10},
            "preferredAugmentTags": ["COMBAT", "ITEMS", "ECON"],
            "coreItemsByUnit": {
                "DA_TwistedFate19": ["DA_GuinsoosRageblade", "DA_SpearOfShojin", "DA_JeweledGauntlet"],
                "DA_Vayne19": ["DA_InfinityEdge", "DA_LastWhisper", "DA_GiantSlayer"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Đặt Twisted Fate kề đồng minh Tango để kích thiêu đốt/vết thương sâu + 15% AS (CẤM ghép thừa Bùa Đỏ/Quỷ Thư).",
                "Vayne mở ở Cấp 7 bằng 5 cấp sao Rock/Trickshot duy nhất."
            ],
            "stageGuides": _guides(
                "Gnar + Draven/Kai'Sa + Illaoi giữ máu và cầm đồ tốc đánh.",
                "Lên 7 gom 5 cấp sao Rock/Xạ Thuật Sư mở Vayne.",
                "Lên 8 hoàn thiện 4 Xạ Thuật Sư kèm Twisted Fate + dàn tank Braum/Leona.",
                "Lên 9 thêm Zeri/Smeech/Rell tối ưu tuyến đầu.",
                "Ít máu? Giữ Draven 2★/Kai'Sa 2★ + Braum/Illaoi/Yuumi chốt Top 4."
            ),
        },
        {
            "id": "rock_we_will_rock_you",
            "nameVi": "We Will Rock You (Rock · Locke · Pyke)",
            "playstyle": "FAST_8",
            "tier": "B",
            "avgPlacement": 4.12,
            "top1Rate": 15.0,
            "targetLevel": 8,
            "level8Board": [
                "DA_Swain19", "DA_Olaf19", "DA_Camille19", "DA_Varus19",
                "DA_Locke19", "DA_Vayne19", "DA_Pyke19", "DA_TwistedFate19"
            ],
            "finalBoard": [
                u("DA_Swain19", "TANK", 9, False),
                u("DA_Olaf19", "FIGHTER", 6, True),
                u("DA_Camille19", "FIGHTER", 6, True),
                u("DA_Varus19", "SUPPORT", 6, True),
                u("DA_Locke19", "CARRY", 9, False),
                u("DA_Vayne19", "CARRY", 9, False),
                u("DA_Pyke19", "CARRY", 10, False),
                u("DA_TwistedFate19", "SUPPORT", 8, True),
            ],
            "coreTraits": ["DA_DemonVision19", "DA_Trickshot19"],
            "emblemSynergies": {"DA_DemonVision19": 28, "DA_Renegade19": 14, "DA_Mosher19": 12, "DA_Swiftstriker19": 10},
            "preferredAugmentTags": ["TRAIT:DA_DemonVision19", "EMBLEM", "ECON"],
            "coreItemsByUnit": {
                "DA_Pyke19": ["DA_EdgeOfNight", "DA_InfinityEdge", "DA_HandOfJustice"],
                "DA_Locke19": ["DA_GuinsoosRageblade", "DA_Bloodthirster", "DA_TitansResolve"],
                "DA_Swain19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Để mở Pyke cần đạt Cấp 7 và giữ >=85 vàng kết thúc giao tranh — chỉ phù hợp khi có Lõi Kinh Tế.",
                "Chơi tốt nhất khi có Ấn Rock."
            ],
            "stageGuides": _guides(
                "Olaf + Varus + Camille kích 3 Rock sớm, giữ chuỗi và kinh tế cao.",
                "Lên 7 giữ >=85 vàng đúng 1 vòng mở Pyke (chỉ nên làm khi máu khỏe >60).",
                "Hoàn thiện 7 Rock + Twisted Fate ở Cấp 8.",
                "Có Ấn Rock bỏ Varus/Olaf thay tướng 5 vàng mạnh.",
                "Máu <35? Bỏ qua Pyke, chốt 5 Rock + 2 Xạ Thuật Sư giữ Top 4."
            ),
        },
        {
            "id": "renegade_radio_pyke",
            "nameVi": "Renegade Radio (5 Ngoại Đạo · Pyke · Aurora)",
            "playstyle": "FAST_8",
            "tier": "B",
            "avgPlacement": 4.08,
            "top1Rate": 15.8,
            "targetLevel": 8,
            "level8Board": [
                "DA_Graves19", "DA_Pyke19", "DA_Evelynn19", "DA_Qiyana19",
                "DA_Samira19", "DA_Aurora19", "DA_Jhin19", "DA_Locke19"
            ],
            "finalBoard": [
                u("DA_Graves19", "FIGHTER", 9, False),
                u("DA_Qiyana19", "FIGHTER", 6, True),
                u("DA_Evelynn19", "FIGHTER", 8, True),
                u("DA_Locke19", "TANK", 8, True),
                u("DA_Samira19", "CARRY", 7, True),
                u("DA_Pyke19", "CARRY", 10, False),
                u("DA_Aurora19", "CARRY", 9, False),
                u("DA_Jhin19", "CARRY", 8, True),
            ],
            "coreTraits": ["DA_Renegade19", "DA_Virtuosos19", "DA_DemonVision19"],
            "emblemSynergies": {"DA_Renegade19": 26, "DA_DemonVision19": 14, "DA_Virtuosos19": 12},
            "preferredAugmentTags": ["TRAIT:DA_Renegade19", "ECON", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Pyke19": ["DA_EdgeOfNight", "DA_InfinityEdge", "DA_HandOfJustice"],
                "DA_Aurora19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_VoidStaff"],
                "DA_Graves19": ["DA_Bloodthirster", "DA_SteraksGage", "DA_TitansResolve"],
            },
            "positioningTips": [
                "Mở Evelynn bằng 3 K/DA hoặc Ngoại Đạo; mở Samira bằng 2 đồ lên Ngoại Đạo/Cổ Điển.",
                "Pyke & Evelynn xếp lệch 2 cánh để cắt đôi tuyến sau địch."
            ],
            "stageGuides": _guides(
                "Qiyana + 2 đồ mở Samira sớm, tích tiền nếu đánh chuỗi.",
                "Lên 7 cố gắng tích >=85g mở Pyke nếu có Lõi Kinh Tế.",
                "Lên 8 hoàn thiện 5 Ngoại Đạo (Pyke + Aurora + Graves + Samira + Evelynn).",
                "Có Ấn Ngoại Đạo bỏ Qiyana thay Thresh/Nunu bổ sung tank.",
                "Máu <35? Bỏ Pyke, kẹp 3 Ngoại Đạo + dàn tank mạnh giữ Top 4."
            ),
        },
        # --- REROLL 6 / 7 ---
        {
            "id": "draven_n_bass",
            "nameVi": "Draven n Bass (4 Illbeats · Viego · Braum)",
            "playstyle": "REROLL_7",
            "tier": "S+",
            "avgPlacement": 3.58,
            "top1Rate": 20.2,
            "targetLevel": 7,
            "level8Board": [
                "DA_Braum19", "DA_Illaoi19", "DA_Yorick19", "DA_Viego19",
                "DA_Draven19", "DA_Yuumi19", "DA_TwistedFate19", "DA_Jhin19"
            ],
            "finalBoard": [
                u("DA_Braum19", "TANK", 10, False),
                u("DA_Illaoi19", "TANK", 9, False),
                u("DA_Yorick19", "TANK", 8, True),
                u("DA_Viego19", "FIGHTER", 9, False),
                u("DA_Yuumi19", "SUPPORT", 8, True),
                u("DA_Draven19", "CARRY", 10, False),
                u("DA_TwistedFate19", "CARRY", 8, True),
            ],
            "coreTraits": ["DA_Illbeats19", "DA_Trickshot19", "DA_Juggernaut19"],
            "emblemSynergies": {"DA_Illbeats19": 26, "DA_Juggernaut19": 14, "DA_Mosher19": 12, "DA_Encore19": 10},
            "preferredAugmentTags": ["REROLL", "TRAIT:DA_Illbeats19", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Draven19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Viego19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_SteraksGage"],
                "DA_Braum19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Slow Roll ở Cấp 7 (giữ 50 vàng) bắt Draven 3★, Braum 3★, Viego 3★.",
                "Illaoi tích Danh Vọng từ vàng đang giữ → giữ 50+ vàng để đạt Đĩa Bạch Kim (15% Chống Chịu + in vàng)."
            ],
            "stageGuides": _guides(
                "Bắt sớm Illaoi + Braum + Draven, tích vàng >=50 nhanh nhất có thể.",
                "Lên 7 ở 3-5/4-1 và Slow Roll mỗi vòng tìm Draven 3★ · Braum 3★ · Viego 3★.",
                "Lắp đồ chuẩn Draven + Viego, đừng bỏ vàng xuống dưới 50 trừ khi máu <35.",
                "Sau khi Draven/Braum 3★ lên 8 kẹp Twisted Fate/Jhin kích Xạ Thuật Sư/Encore.",
                "Bài Reroll mạnh hàng đầu bản 19.2b khi máu thấp và ra sớm Draven/Braum!"
            ),
        },
        {
            "id": "jazz_slow_roll_lv7",
            "nameVi": "Jazz Slow Roll Cấp 7 (Bard · Galio · Lucian)",
            "playstyle": "REROLL_7",
            "tier": "S",
            "avgPlacement": 3.69,
            "top1Rate": 18.6,
            "targetLevel": 7,
            "level8Board": [
                "DA_Galio19", "DA_Braum19", "DA_Illaoi19", "DA_Ekko19",
                "DA_Lucian19", "DA_Ezreal19", "DA_Bard19", "DA_Zeri19"
            ],
            "finalBoard": [
                u("DA_Galio19", "TANK", 10, False),
                u("DA_Illaoi19", "TANK", 8, True),
                u("DA_Braum19", "TANK", 8, True),
                u("DA_Ekko19", "TANK", 7, True),
                u("DA_Lucian19", "SUPPORT", 9, False),
                u("DA_Ezreal19", "SUPPORT", 7, True),
                u("DA_Bard19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Jazz19", "DA_Frontman19", "DA_Illbeats19", "DA_Encore19"],
            "emblemSynergies": {"DA_Jazz19": 26, "DA_Frontman19": 14, "DA_Swiftstriker19": 14, "DA_Illbeats19": 12},
            "preferredAugmentTags": ["REROLL", "TRAIT:DA_Jazz19", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Bard19": ["DA_GuinsoosRageblade", "DA_SpearOfShojin", "DA_JeweledGauntlet"],
                "DA_Galio19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw"],
                "DA_Lucian19": ["DA_Morellonomicon", "DA_VoidStaff", "DA_BlueBuff"],
            },
            "positioningTips": [
                "Tối đa hóa số Hệ Thường đang kích (Jazz buff theo từng hệ thường — không tính hệ độc nhất!).",
                "Bard nhận Tù Và Lữ Khách khi đánh Jazz, đừng lãng phí ô đồ nếu đã có vật phẩm riêng."
            ],
            "stageGuides": _guides(
                "Bắt Lucian + Bard + Galio sớm, kẹp nhiều hệ 2 mốc rẻ tiền (Illbeats, Hát Chính, Encore).",
                "Lên 7 Slow Roll giữ 50 vàng bắt Bard 3★ và Galio 3★.",
                "Sau khi 3★ xong Bard/Galio đẩy thẳng Cấp 8 kẹp Zeri kích Tốc Kích.",
                "Dư vàng lên 9 kẹp Smeech kích 4 Jazz + 9 hệ thường.",
                "Cực mạnh để cứu Top 4 nếu đã có Bard/Galio 2★ từ Stage 3!"
            ),
        },
        {
            "id": "seraguards",
            "nameVi": "SeraGuards (Seraphine · 4 Vệ Sĩ)",
            "playstyle": "REROLL_6",
            "tier": "S+",
            "avgPlacement": 3.56,
            "top1Rate": 19.8,
            "targetLevel": 6,
            "level8Board": [
                "DA_Leona19", "DA_KSante19", "DA_Nasus19", "DA_Jax19",
                "DA_Lillia19", "DA_Seraphine19_Indie", "DA_Alune19", "DA_Jhin19"
            ],
            "finalBoard": [
                u("DA_Leona19", "TANK", 10, False),
                u("DA_KSante19", "TANK", 9, False),
                u("DA_Nasus19", "TANK", 8, True),
                u("DA_Jax19", "FIGHTER", 8, True),
                u("DA_Lillia19", "TANK", 7, True),
                u("DA_Seraphine19_Indie", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Bodyguard19", "DA_Seraphine19_IndieTrait"],
            "emblemSynergies": {"DA_Bodyguard19": 24, "DA_KDA19": 12, "DA_Virtuosos19": 10},
            "preferredAugmentTags": ["REROLL", "COMBAT", "TRAIT:DA_Bodyguard19"],
            "coreItemsByUnit": {
                "DA_Seraphine19_Indie": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw"],
                "DA_KSante19": ["DA_BrambleVest", "DA_Evenshroud", "DA_SpiritVisage"],
            },
            "positioningTips": [
                "BẮT BUỘC reroll 4 lần trước vòng đi chợ Stage 2 để mở khóa Seraphine (nếu bỏ lỡ thì KHÔNG chơi bài này).",
                "Lên Cấp 6 Slow Roll tìm Seraphine 3★ + Jax/Nasus/Lillia 3★."
            ],
            "stageGuides": _guides(
                "Điều kiện tiên quyết: reroll 4 lần trước vòng chọn chung Stage 2 để mở Seraphine.",
                "Lên 6 giữ 50 vàng Slow Roll tìm Seraphine 3★ (mở rộng Indie → Siêu Sao).",
                "Khi Seraphine 3★ hoàn tất, đẩy Cấp 7/8 hoàn thiện 4–6 Vệ Sĩ + Alune/Tibbers.",
                "Thêm 5 vàng hỗ trợ (Rell/Vladimir) nếu máu còn khỏe.",
                "Chưa mở Seraphine trước carousel Stage 2? Loại ngay bài này khỏi lựa chọn!"
            ),
        },
        {
            "id": "beach_party_ashe",
            "nameVi": "Beach Party (Ashe · Zac · 5 Beach Pop)",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.82,
            "top1Rate": 17.5,
            "targetLevel": 6,
            "level8Board": [
                "DA_Zac19", "DA_Taric19", "DA_Renekton19", "DA_Syndra19",
                "DA_Zoe19", "DA_Ashe19", "DA_Graves19", "DA_Taliyah19"
            ],
            "finalBoard": [
                u("DA_Taric19", "TANK", 9, False),
                u("DA_Renekton19", "TANK", 9, False),
                u("DA_Zac19", "TANK", 10, False),
                u("DA_Syndra19", "SUPPORT", 8, True),
                u("DA_Zoe19", "SUPPORT", 7, True),
                u("DA_Ashe19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_OceanSong19", "DA_Juggernaut19"],
            "emblemSynergies": {"DA_OceanSong19": 26, "DA_Juggernaut19": 18, "DA_Swiftstriker19": 12},
            "preferredAugmentTags": ["REROLL", "TRAIT:DA_OceanSong19", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Ashe19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Taric19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
                "DA_Syndra19": ["DA_SpearOfShojin", "DA_Morellonomicon", "DA_JeweledGauntlet"],
            },
            "positioningTips": [
                "Lắp 2 đồ lên tướng Beach Pop sớm để mở Ashe ngay Stage 2.",
                "Lên Cấp 6 Slow Roll tìm Ashe 3★ + Renekton/Taric 3★; lên 7–8 bổ sung Zac/Taliyah."
            ],
            "stageGuides": _guides(
                "Đặt Taric + Zoe + 2 đồ mở khóa Ashe ngay từ vòng 2-1/2-2.",
                "Slow Roll ở Cấp 6 (50 vàng) chốt Ashe 3★ + Taric/Renekton 3★.",
                "Lên 7 tìm 5 Beach Pop/Dũng Sĩ mở Zac, sau đó kẹp đủ mốc giá vào ô Beach Pop mở Taliyah.",
                "Lên 8 hoàn thiện 5–7 Beach Pop (Graves + Taliyah + Zac).",
                "Máu <35? Xả tiền ngay Cấp 6 lấy Ashe 2–3★ + 4 Dũng Sĩ."
            ),
        },
        {
            "id": "senna_td_reroll",
            "nameVi": "Senna True Damage Reroll (Cấp 7)",
            "playstyle": "REROLL_7",
            "tier": "A",
            "avgPlacement": 3.88,
            "top1Rate": 17.2,
            "targetLevel": 7,
            "level8Board": [
                "DA_Ekko19", "DA_Kennen19", "DA_Qiyana19", "DA_Yasuo19",
                "DA_Senna19", "DA_Jinx19", "DA_Illaoi19", "DA_Akali_TrueDamage19"
            ],
            "finalBoard": [
                u("DA_Ekko19", "TANK", 10, False),
                u("DA_Kennen19", "TANK", 8, True),
                u("DA_Illaoi19", "TANK", 8, True),
                u("DA_Yasuo19", "FIGHTER", 9, False),
                u("DA_Qiyana19", "FIGHTER", 7, True),
                u("DA_Senna19", "CARRY", 10, False),
                u("DA_Jinx19", "CARRY", 9, False),
            ],
            "coreTraits": ["DA_TrueDamage19", "DA_Hitmaker19"],
            "emblemSynergies": {"DA_TrueDamage19": 24, "DA_Hitmaker19": 14, "DA_Juggernaut19": 14},
            "preferredAugmentTags": ["REROLL", "TRAIT:DA_TrueDamage19", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Senna19": ["DA_SpearOfShojin", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Jinx19": ["DA_GuinsoosRageblade", "DA_GiantSlayer", "DA_Deathblade"],
                "DA_Ekko19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Slow Roll ở Cấp 7 tìm Senna 3★ + Ekko 3★ đồng thời gắn 3 đồ Hitmaker mở Jinx."
            ],
            "stageGuides": _guides(
                "Khởi đầu Kennen + Qiyana + Senna tích True Damage sớm.",
                "Lên 7 gom 7 sao TD/Đồ Tể mở Yasuo + gắn 3 đồ mở Jinx.",
                "Slow Roll tìm Senna 3★ + Ekko 3★ ở Cấp 7.",
                "Đủ 320 Bling đẩy 8 thay Illaoi/Qiyana bằng Akali (TD) + Vi.",
                "Cực kỳ hợp khi ra nhiều Senna/Ekko sớm."
            ),
        },
        {
            "id": "kda_neeko_reroll",
            "nameVi": "K/DA Neeko Reroll (Cấp 6)",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.94,
            "top1Rate": 16.5,
            "targetLevel": 6,
            "level8Board": [
                "DA_Lillia19", "DA_Gragas19", "DA_Neeko19", "DA_Evelynn19",
                "DA_Lux19", "DA_Ekko19", "DA_Kaisa19", "DA_19_Ahri"
            ],
            "finalBoard": [
                u("DA_Lillia19", "TANK", 10, False),
                u("DA_Gragas19", "TANK", 9, False),
                u("DA_Ekko19", "TANK", 8, True),
                u("DA_Evelynn19", "FIGHTER", 8, True),
                u("DA_Lux19", "SUPPORT", 7, True),
                u("DA_Neeko19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_KDA19", "DA_Prodigy19", "DA_Juggernaut19"],
            "emblemSynergies": {"DA_KDA19": 22, "DA_Prodigy19": 16, "DA_Juggernaut19": 12},
            "preferredAugmentTags": ["REROLL", "TRAIT:DA_KDA19", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Neeko19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Lillia19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw"],
                "DA_Gragas19": ["DA_SunfireCape", "DA_SpiritVisage", "DA_BrambleVest"],
            },
            "positioningTips": [
                "Tích 3★ tướng 1–2 vàng (Neeko/Lillia/Gragas) đẩy mốc sao K/DA cực nhanh."
            ],
            "stageGuides": _guides(
                "Bắt mọi bản sao Lillia, Neeko, Gragas; đừng lên cấp sớm.",
                "Slow Roll ở Cấp 5/6 chốt Neeko 3★ + Lillia 3★ + Gragas 3★.",
                "Đẩy 7/8 bổ sung Kai'Sa, Ahri, Leona và mở Akali (K/DA).",
                "Dùng 3★ kích mạnh hiệu ứng K/DA cộng dồn.",
                "Chỉ chơi khi có >=4 bản sao Neeko/Lillia đầu trận hoặc Lõi Reroll."
            ),
        },
        {
            "id": "pop_and_volley",
            "nameVi": "Pop and Volley (Ziggs · Ashe · Hyperpop)",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.88,
            "top1Rate": 16.5,
            "targetLevel": 6,
            "level8Board": [
                "DA_Kobuko19", "DA_Taric19", "DA_Annie19", "DA_Ziggs19",
                "DA_Lulu19", "DA_Ashe19", "DA_Tristana19", "DA_Teemo19"
            ],
            "finalBoard": [
                u("DA_Kobuko19", "TANK", 9, False),
                u("DA_Taric19", "TANK", 8, True),
                u("DA_Annie19", "TANK", 8, True),
                u("DA_Lulu19", "SUPPORT", 8, False),
                u("DA_Ashe19", "CARRY", 9, True),
                u("DA_Ziggs19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_GlitterBomb19", "DA_Swiftstriker19", "DA_Arcanist19"],
            "emblemSynergies": {"DA_Swiftstriker19": 16, "DA_Arcanist19": 14, "DA_OceanSong19": 12},
            "preferredAugmentTags": ["REROLL", "COMBAT", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Ziggs19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_NashorsTooth"],
                "DA_Ashe19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Kobuko19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_SpiritVisage"],
            },
            "positioningTips": [
                "Mở Kobuko bằng Ziggs 2★ + 1 đồ sớm để bắt đầu chuỗi Hyperpop 10 lần tung chiêu mở Lulu."
            ],
            "stageGuides": _guides(
                "Ziggs 2★ cầm 1 đồ mở ngay Kobuko; đặt Taric + Zoe mở Ashe.",
                "Slow Roll Cấp 5/6 tìm Ziggs 3★ + Kobuko 3★ + Annie 2★/3★.",
                "Mở Lulu → Tristana → gom Hype mở Teemo ở Stage 4/5.",
                "Đẩy 8 thêm Teemo + Tristana hoàn thiện 5 Hyperpop.",
                "Rất ổn định khi ra nhiều Ziggs đầu trận hoặc có reroll.exe."
            ),
        },
        {
            "id": "hype_train_hyperpop",
            "nameVi": "Hype Train (5 Hyperpop · Teemo · Tristana)",
            "playstyle": "REROLL_6",
            "tier": "B",
            "avgPlacement": 4.05,
            "top1Rate": 15.5,
            "targetLevel": 6,
            "level8Board": [
                "DA_Kobuko19", "DA_Annie19", "DA_Tibbers19", "DA_Ziggs19",
                "DA_Lulu19", "DA_Tristana19", "DA_Teemo19", "DA_Jinx19"
            ],
            "finalBoard": [
                u("DA_Kobuko19", "TANK", 10, False),
                u("DA_Annie19", "TANK", 8, True),
                u("DA_Ziggs19", "CARRY", 9, False),
                u("DA_Lulu19", "SUPPORT", 9, False),
                u("DA_Tristana19", "CARRY", 10, False),
                u("DA_Teemo19", "CARRY", 10, True),
            ],
            "coreTraits": ["DA_GlitterBomb19", "DA_Arcanist19"],
            "emblemSynergies": {"DA_Arcanist19": 14, "DA_Hitmaker19": 12, "DA_Frontman19": 12},
            "preferredAugmentTags": ["REROLL", "ECON", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Ziggs19": ["DA_BlueBuff", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Tristana19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Kobuko19": ["DA_WarmogsArmor", "DA_DragonsClaw", "DA_BrambleVest"],
            },
            "positioningTips": [
                "Ưu tiên chơi khi mở được Kobuko & Lulu cực sớm từ Stage 2 để kịp tích 900 Hype mở Teemo."
            ],
            "stageGuides": _guides(
                "Ziggs 2★ + 1 đồ mở Kobuko ngay 2-1/2-2, tung chiêu 10 lần mở Lulu.",
                "Tích 5 mạng hạ gục Hyperpop mở Tristana; Slow Roll 3★ Ziggs/Kobuko.",
                "Đẩy lên 7/8 kèm Tibbers + Jinx (Hitmaker) chờ 900 Hype mở Teemo.",
                "Chốt 5 Hyperpop + 2 Hitmaker.",
                "Bỏ ngay ý định nếu Stage 3 chưa mở nổi Lulu."
            ),
        },
        {
            "id": "ricochet_riffs_illbeats",
            "nameVi": "Ricochet Riffs (Draven · Yuumi · Kai'Sa)",
            "playstyle": "REROLL_7",
            "tier": "A",
            "avgPlacement": 3.84,
            "top1Rate": 17.0,
            "targetLevel": 7,
            "level8Board": [
                "DA_Braum19", "DA_Illaoi19", "DA_Leona19", "DA_Draven19",
                "DA_Kaisa19", "DA_Yuumi19", "DA_TwistedFate19", "DA_Jhin19"
            ],
            "finalBoard": [
                u("DA_Braum19", "TANK", 10, False),
                u("DA_Illaoi19", "TANK", 9, False),
                u("DA_Leona19", "TANK", 8, True),
                u("DA_Yuumi19", "SUPPORT", 9, False),
                u("DA_Draven19", "CARRY", 10, False),
                u("DA_Kaisa19", "CARRY", 9, False),
                u("DA_Jhin19", "CARRY", 8, True),
            ],
            "coreTraits": ["DA_Illbeats19", "DA_Trickshot19", "DA_Encore19"],
            "emblemSynergies": {"DA_Illbeats19": 24, "DA_Encore19": 14, "DA_KDA19": 12},
            "preferredAugmentTags": ["REROLL", "TRAIT:DA_Illbeats19", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Draven19": ["DA_GuinsoosRageblade", "DA_Deathblade", "DA_InfinityEdge"],
                "DA_Yuumi19": ["DA_SpearOfShojin", "DA_Morellonomicon", "DA_VoidStaff"],
                "DA_Braum19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Cặp Yuumi + Jhin kích Encore +Illbeats vừa buff tốc đánh vừa nảy sát thương khắp sân."
            ],
            "stageGuides": _guides(
                "Bắt sớm Braum + Illaoi + Draven/Kai'Sa giữ chuỗi.",
                "Slow Roll Cấp 7 bắt Draven 3★ + Kai'Sa 3★ + Braum 3★.",
                "Đẩy Cấp 8 thêm Jhin/Twisted Fate chốt sát thương cuối trận.",
                "Giữ 50+ vàng tối ưu Danh Vọng cho Illaoi.",
                "Chốt dễ dàng Top 4 nếu không có bài cạnh tranh Illbeats."
            ),
        },
        {
            "id": "slayin_alive_viego",
            "nameVi": "Slayin Alive (Viego · Yorick · Yasuo)",
            "playstyle": "REROLL_7",
            "tier": "B",
            "avgPlacement": 3.98,
            "top1Rate": 16.2,
            "targetLevel": 7,
            "level8Board": [
                "DA_Yorick19", "DA_Olaf19", "DA_Briar19", "DA_Viego19",
                "DA_Yasuo19", "DA_Karthus19", "DA_Kayle19", "DA_Mordekaiser19"
            ],
            "finalBoard": [
                u("DA_Yorick19", "TANK", 10, False),
                u("DA_Olaf19", "FIGHTER", 7, True),
                u("DA_Briar19", "FIGHTER", 8, True),
                u("DA_Viego19", "CARRY", 10, False),
                u("DA_Yasuo19", "FIGHTER", 9, False),
                u("DA_Karthus19", "SUPPORT", 7, True),
                u("DA_Kayle19", "CARRY", 8, True),
            ],
            "coreTraits": ["DA_Pentakill19", "DA_Mosher19"],
            "emblemSynergies": {"DA_Pentakill19": 22, "DA_Mosher19": 22, "DA_Juggernaut19": 12},
            "preferredAugmentTags": ["REROLL", "TRAIT:DA_Mosher19", "TRAIT:DA_Pentakill19"],
            "coreItemsByUnit": {
                "DA_Viego19": ["DA_TitansResolve", "DA_EdgeOfNight", "DA_HandOfJustice"],
                "DA_Yasuo19": ["DA_Bloodthirster", "DA_SteraksGage", "DA_Quicksilver"],
                "DA_Yorick19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Slow Roll Cấp 7 bắt Viego 3★ và đủ 7 sao TD/Đồ Tể mở Yasuo."
            ],
            "stageGuides": _guides(
                "Pentakill + Đồ Tể đầu trận (Olaf, Karthus, Briar/Kayn).",
                "Lên 7 Slow Roll Viego 3★ + mở Yasuo & Kayle.",
                "Lên 8 hoàn thiện 5 Pentakill + 4 Đồ Tể, mở Mordekaiser nếu đủ 10 sao.",
                "Có Ấn Đồ Tể hoặc Pentakill lên trần Top 1 rất mạnh.",
                "Phù hợp khi bị chia bài Draven/Jazz nhưng dư Viego."
            ),
        },
        {
            "id": "fox_in_the_spotlight",
            "nameVi": "EDM Dũng Sĩ (Vi · Jax · Zeri)",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.87,
            "top1Rate": 17.5,
            "targetLevel": 8,
            "level8Board": [
                "DA_Vi19", "DA_Jax19", "DA_Zac19", "DA_Braum19",
                "DA_Yorick19", "DA_Ekko19", "DA_Zeri19", "DA_Nunu19"
            ],
            "finalBoard": [
                u("DA_Vi19", "TANK", 10, False),
                u("DA_Nunu19", "TANK", 9, True),
                u("DA_Zac19", "TANK", 9, False),
                u("DA_Yorick19", "TANK", 8, True),
                u("DA_Braum19", "TANK", 7, True),
                u("DA_Ekko19", "TANK", 7, True),
                u("DA_Jax19", "FIGHTER", 9, False),
                u("DA_Zeri19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_EDM19", "DA_Juggernaut19", "DA_Swiftstriker19"],
            "emblemSynergies": {"DA_Juggernaut19": 26, "DA_Swiftstriker19": 16, "DA_Frontman19": 10},
            "preferredAugmentTags": ["TRAIT:DA_Juggernaut19", "COMBAT", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Zeri19": ["DA_KrakensFury", "DA_InfinityEdge", "DA_Deathblade"],
                "DA_Vi19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_SteraksGage"],
                "DA_Jax19": ["DA_HandOfJustice", "DA_Quicksilver", "DA_JeweledGauntlet"],
            },
            "positioningTips": [
                "Vi + Jax đồng bộ EDM liên tục; dàn 6 Dũng Sĩ (hoặc 4 Dũng Sĩ + Nunu Disco) tạo hàng chắn siêu khỏe."
            ],
            "stageGuides": _guides(
                "Jax + Taric + Olaf giữ máu đầu trận với đồ đấu sĩ/AD.",
                "Lên 7 gom Dũng Sĩ/Beach Pop mở Zac.",
                "Lên 8 chốt Vi + Jax + Zeri + 6 Dũng Sĩ (hoặc kẹp Nunu).",
                "Lên 9 thêm Smeech hoặc Rell tăng sát thương tổng.",
                "Bài xoay linh hoạt cực tốt khi ra sớm Vi."
            ),
        },
        {
            "id": "kda_world_tour_ez_yone",
            "nameVi": "Aphelionaire (Heartsteel · Alistar · Alune)",
            "playstyle": "FAST_8",
            "tier": "B",
            "avgPlacement": 4.02,
            "top1Rate": 16.5,
            "targetLevel": 8,
            "level8Board": [
                "DA_Alistar19", "DA_Leona19", "DA_KSante19", "DA_Sett19",
                "DA_Alune19", "DA_Yone19", "DA_Ezreal19", "DA_Aphelios19"
            ],
            "finalBoard": [
                u("DA_Alistar19", "TANK", 10, False),
                u("DA_Leona19", "TANK", 9, False),
                u("DA_KSante19", "TANK", 8, True),
                u("DA_Sett19", "TANK", 6, True),
                u("DA_Yone19", "FIGHTER", 9, False),
                u("DA_Alune19", "SUPPORT", 9, False),
                u("DA_Ezreal19", "SUPPORT", 6, True),
                u("DA_Aphelios19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Heartsteel19", "DA_Alistar19_UniqueTrait", "DA_Manager19"],
            "emblemSynergies": {"DA_Heartsteel19": 22, "DA_Mosher19": 12, "DA_Bodyguard19": 12},
            "preferredAugmentTags": ["TRAIT:DA_Heartsteel19", "COMBAT", "ITEMS"],
            "coreItemsByUnit": {
                "DA_Alistar19": ["DA_WarmogsArmor", "DA_BrambleVest", "DA_GargoyleStoneplate"],
                "DA_Aphelios19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Yone19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_EdgeOfNight"],
            },
            "positioningTips": [
                "Mở Alistar ở Cấp 7 bằng cách đặt Giáp Lưới lên 1 Pháp Sư/Xạ Thủ (không dùng Jhin!).",
                "Alistar Đồng Quê tăng mạnh khi có >500 Máu cộng thêm → ưu tiên Giáp Máu Warmog!"
            ],
            "stageGuides": _guides(
                "3 Heartsteel sớm tích điểm, giữ sẵn 1 Giáp Lưới.",
                "Đạt Cấp 7 lắp Giáp Lưới lên Ezreal/Lux 1 vòng mở ngay Alistar.",
                "Lên 8 hoàn thiện Alistar + Leona + Yone/Alune 2★ mở Aphelios.",
                "Lên 9 thêm Smeech hoặc Rell.",
                "Siêu trâu trước các bài sát thương vật lý nhờ Alistar Warmog + Leona."
            ),
        },
        {
            "id": "classical_encore_jhin_yuumi",
            "nameVi": "4 Encore · Jhin · Yuumi · Taliyah",
            "playstyle": "FAST_8",
            "tier": "A",
            "avgPlacement": 3.89,
            "top1Rate": 17.2,
            "targetLevel": 8,
            "level8Board": [
                "DA_Thresh19", "DA_Braum19", "DA_Illaoi19", "DA_Leona19",
                "DA_Ezreal19", "DA_Lucian19", "DA_Yuumi19", "DA_Jhin19"
            ],
            "finalBoard": [
                u("DA_Thresh19", "TANK", 9, True),
                u("DA_Braum19", "TANK", 8, True),
                u("DA_Illaoi19", "TANK", 8, True),
                u("DA_Leona19", "TANK", 9, False),
                u("DA_Ezreal19", "SUPPORT", 6, True),
                u("DA_Lucian19", "SUPPORT", 7, True),
                u("DA_Yuumi19", "CARRY", 9, False),
                u("DA_Jhin19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Encore19", "DA_Jazz19", "DA_Illbeats19", "DA_Frontman19"],
            "emblemSynergies": {"DA_Jazz19": 18, "DA_Encore19": 20, "DA_Virtuosos19": 16, "DA_Frontman19": 12},
            "preferredAugmentTags": ["COMBAT", "ECON", "TRAIT:DA_Jazz19"],
            "coreItemsByUnit": {
                "DA_Jhin19": ["DA_InfinityEdge", "DA_LastWhisper", "DA_Deathblade"],
                "DA_Yuumi19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_Morellonomicon"],
                "DA_Leona19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "4 Encore giúp cả Jhin và Yuumi tung chiêu liên hoàn; đẩy 9 kẹp Taliyah hoặc Vladimir."
            ],
            "stageGuides": _guides(
                "Neeko/Varus/Ezreal giữ 2 Encore từ Stage 2.",
                "Lên 6–7 kẹp Lucian + Galio/Illaoi giữ máu cực ổn.",
                "Lên 8 hoàn thiện 4 Encore (Jhin + Yuumi + Ezreal + Lucian) kèm tuyến đầu cứng.",
                "Lên 9 thêm Taliyah/Vladimir/Smeech.",
                "Dễ xoay linh hoạt nếu chưa mở Thresh: thay Thresh bằng Galio."
            ),
        },
    ]


def build_unlock_guide() -> list[dict[str, Any]]:
    return [
        {
            "apiName": "DA_Kobuko19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 3,
            "conditionVi": "Đặt Ziggs 2★ cầm ít nhất 1 trang bị trên sân.",
            "cheapestTrickVi": "Bắt sớm 3 Ziggs ở Stage 2 và gắn 1 mảnh đồ bất kỳ → shop kế mở ngay Kobuko.",
            "recommendedStage": "2-1 / 2-3",
        },
        {
            "apiName": "DA_Ashe19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 3,
            "conditionVi": "Kích hoạt Beach Pop và lắp 2 trang bị lên tướng Beach Pop.",
            "cheapestTrickVi": "Kẹp Taric + Zoe (hoặc 1 tướng cầm Ấn) + 2 mảnh đồ/đồ ghép ở vòng 2-1.",
            "recommendedStage": "2-1 / 2-5",
        },
        {
            "apiName": "DA_Samira19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 3,
            "conditionVi": "Lắp 2 trang bị lên tướng Cổ Điển / Ngoại Đạo / Xạ Thuật Sư.",
            "cheapestTrickVi": "Gắn 2 mảnh đồ tạm lên Katarina hoặc Gnar 1 vòng.",
            "recommendedStage": "2-1 / 2-5",
        },
        {
            "apiName": "DA_Lulu19",
            "unlockType": "EARLY_STACK",
            "minLevel": 4,
            "conditionVi": "Tướng Hyperpop tung chiêu đủ 10 lần khi tộc đang kích hoạt.",
            "cheapestTrickVi": "Mở Kobuko sớm từ Ziggs 2★ để kích 2 Hyperpop và gắn đồ Mana cho Ziggs.",
            "recommendedStage": "2-2 → 3-1",
        },
        {
            "apiName": "DA_Seraphine19_Indie",
            "unlockType": "EARLY_STACK",
            "minLevel": 3,
            "conditionVi": "Đổi Cửa Hàng (reroll) 4 lần trước vòng đi chợ Stage 2 (2-4).",
            "cheapestTrickVi": "Bắt buộc xả 8 vàng roll trước 2-4; quá vòng đi chợ sẽ mất cơ hội mở Seraphine.",
            "recommendedStage": "2-1 → 2-3",
        },
        {
            "apiName": "DA_Tristana19",
            "unlockType": "EARLY_STACK",
            "minLevel": 4,
            "conditionVi": "Tướng Hyperpop hạ gục đủ 5 mạng kẻ địch.",
            "cheapestTrickVi": "Ghép sớm đồ sát thương cho Ziggs khi đã có Kobuko + Lulu.",
            "recommendedStage": "2-5 → 3-5",
        },
        {
            "apiName": "DA_Evelynn19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 4,
            "conditionVi": "Sở hữu 3 tướng K/DA hoặc Ngoại Đạo khác nhau trên sân.",
            "cheapestTrickVi": "Kẹp Lillia + Neeko + Gragas (hoặc Qiyana + Samira) đúng 1 vòng giao tranh.",
            "recommendedStage": "2-5 / 3-2",
        },
        {
            "apiName": "DA_Tibbers19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 4,
            "conditionVi": "Đặt Annie 2★ cầm ít nhất 1 trang bị trên sân.",
            "cheapestTrickVi": "Lắp 1 mảnh đồ tạm lên Annie 2★ 1 vòng rồi tháo/bán sau khi mở Tibbers.",
            "recommendedStage": "3-1 / 3-2",
        },
        {
            "apiName": "DA_Alistar19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt Cấp 7 và đặt 1 tướng Pháp Sư/Xạ Thủ (trừ Jhin) cầm Giáp Lưới.",
            "cheapestTrickVi": "Nhét 1 mảnh Giáp Lưới tạm lên Lux/Ziggs/Ezreal trong vòng quái 3-7 hoặc 4-1.",
            "recommendedStage": "3-7 / 4-1",
        },
        {
            "apiName": "DA_Alune19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt Cấp 7 và đặt 4 tướng Heartsteel / Phi Thường khác nhau.",
            "cheapestTrickVi": "Kẹp tạm Kayn + Sett + Ezreal + K'Sante (hoặc Neeko + Lux + Ekko + Malzahar) 1 vòng.",
            "recommendedStage": "3-7 / 4-1",
        },
        {
            "apiName": "DA_Jinx19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt Cấp 7 và dồn 3 trang bị lên 1 tướng Ionic Spark hoặc Hitmaker.",
            "cheapestTrickVi": "Chuyển tạm 3 đồ từ carry khác sang Lucian/Senna/Annie đúng 1 vòng.",
            "recommendedStage": "3-7 / 4-1",
        },
        {
            "apiName": "DA_Kayle19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt Cấp 7 và đặt 4 tướng Pentakill / Tốc Kích khác nhau.",
            "cheapestTrickVi": "Kẹp Gnar + Olaf + Karthus + Viego (hoặc Yunara/Ziggs/Bard/Jax) 1 vòng.",
            "recommendedStage": "3-7 / 4-2",
        },
        {
            "apiName": "DA_Thresh19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Kẻ địch bị Mê Hoặc bởi tộc Cổ Điển tổng cộng 275 giây.",
            "cheapestTrickVi": "PHẢI bật 2 Cổ Điển từ Stage 2 (Katarina/Nasus/Renata); không thể mở gấp muộn ở Stage 4.",
            "recommendedStage": "2-1 → 4-2",
        },
        {
            "apiName": "DA_Vayne19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt Cấp 7 và sở hữu 5 cấp sao duy nhất từ tướng Rock / Xạ Thuật Sư.",
            "cheapestTrickVi": "Dùng cặp 2★ rẻ (Olaf + Varus + Gnar) để đủ 5 sao ngay trong 1 vòng.",
            "recommendedStage": "3-7 / 4-2",
        },
        {
            "apiName": "DA_Wukong19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Đội hình gây đủ 25.000 sát thương khi có Xayah trên sân.",
            "cheapestTrickVi": "Bắt Xayah sớm ở Cấp 7/8, ghép full đồ AD/AP để farm sát thương nhanh trong 2–3 vòng.",
            "recommendedStage": "4-1 → 4-5",
        },
        {
            "apiName": "DA_Yasuo19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt Cấp 7 và sở hữu 7 tổng cấp sao từ tướng True Damage / Đồ Tể.",
            "cheapestTrickVi": "Kẹp các tướng 1–2g 2★ (Kennen, Qiyana, Kayn, Katarina, Camille) trong 1 vòng quái.",
            "recommendedStage": "3-7 / 4-1",
        },
        {
            "apiName": "DA_Zac19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt Cấp 7 và sở hữu 5 tướng Beach Pop / Dũng Sĩ khác nhau.",
            "cheapestTrickVi": "Kẹp tạm Taric + Zoe + Olaf + Annie + Gragas/Braum 1 vòng giá siêu rẻ.",
            "recommendedStage": "3-7 / 4-1",
        },
        {
            "apiName": "DA_AkaliKDA19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Sở hữu 12 cấp sao duy nhất của K/DA (KHÔNG được dùng Akali True Damage).",
            "cheapestTrickVi": "Bắt 2★ Lillia/Neeko/Gragas sớm + thêm Evelynn/Kai'Sa/Leona để đủ 12 sao.",
            "recommendedStage": "3-2 → 4-5",
        },
        {
            "apiName": "DA_Akali_TrueDamage19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Tích đủ 320 điểm Bling của True Damage (KHÔNG được dùng Akali K/DA).",
            "cheapestTrickVi": "Kích 3 True Damage từ đầu game; không xoay muộn ở Stage 4.",
            "recommendedStage": "2-1 → 4-5",
        },
        {
            "apiName": "DA_Aphelios19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đưa Alune hoặc Yone lên 2★ trên sân.",
            "cheapestTrickVi": "Dễ nhất là roll Alune 2★ hoặc Yone 2★ ở Cấp 8 để Aphelios xuất hiện ngay shop kế.",
            "recommendedStage": "4-2 / 4-5",
        },
        {
            "apiName": "DA_Gwen19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Tích đủ 250 cổ vũ Fan từ tộc Ionic Spark.",
            "cheapestTrickVi": "Giữ 3–5 Ionic Spark liên tục từ Stage 2–3 mới kịp mở Gwen.",
            "recommendedStage": "2-1 → 5-1",
        },
        {
            "apiName": "DA_Janna19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Nhận đủ 25 vàng tiền lãi khi Xayah đang ở trên sân.",
            "cheapestTrickVi": "Ngay khi nhặt Xayah, ngồi yên trên >=50 vàng trong 5 vòng (hoặc dùng Quỹ Phòng Hộ).",
            "recommendedStage": "4-1 → 5-1",
        },
        {
            "apiName": "DA_LeeSin19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Gây đủ 40 sát thương lên người chơi địch khi có Xayah trên sân.",
            "cheapestTrickVi": "Giữ chuỗi thắng mạnh ngay khi có Xayah (mỗi trận thắng Stage 4 trừ 8–12 máu địch).",
            "recommendedStage": "4-1 → 5-1",
        },
        {
            "apiName": "DA_Mordekaiser19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt 10 tổng cấp sao duy nhất từ tướng Pentakill (9–10 sao tùy hotfix).",
            "cheapestTrickVi": "Kẹp Gnar/Olaf/Karthus 2★ + Viego/Yorick/Kayle trong 1 vòng để cán mốc 10 sao.",
            "recommendedStage": "4-2 / 4-5",
        },
        {
            "apiName": "DA_Pyke19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đạt Cấp 7 và kết thúc giao tranh với >=85 vàng trong túi.",
            "cheapestTrickVi": "Chỉ làm khi có Lõi Kinh Tế/bán bớt hàng chờ 1 vòng trước 4-7.",
            "recommendedStage": "4-2 / 4-7",
        },
        {
            "apiName": "DA_Taliyah19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 7,
            "conditionVi": "Đặt mỗi mức giá vàng (1g→5g) một tướng vào ô Beach Pop.",
            "cheapestTrickVi": "Chuẩn bị sẵn Taric(1g), Renekton(2g), Syndra(3g), Graves/Zac(4g) khi lên Cấp 8.",
            "recommendedStage": "4-5 / 5-1",
        },
        {
            "apiName": "DA_Teemo19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Tích đủ 900 Hype từ tộc Hyperpop.",
            "cheapestTrickVi": "Bắt buộc mở Kobuko + Lulu + Tristana sớm để cộng dồn Hype từ Stage 3.",
            "recommendedStage": "2-5 → 5-1",
        },
        {
            "apiName": "DA_Vladimir19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 8,
            "conditionVi": "Đạt Cấp 8 và chỉ đặt đúng 1 tướng ở 2 hàng trên cùng trong 1 vòng giao tranh.",
            "cheapestTrickVi": "Ở Cấp 8 (tốt nhất vòng quái 4-7), kéo hết tướng khác xuống 2 hàng sau, chỉ để 1 Tank cứng solo tuyến đầu → shop kế mở Vladimir!",
            "recommendedStage": "4-5 / 4-7",
        },
        {
            "apiName": "DA_BaronNashor19",
            "unlockType": "EARLY_STACK",
            "minLevel": 7,
            "conditionVi": "Tích đủ 5 Nhạc Cụ Huyền Bí và 60.000 sát thương từ Malzahar.",
            "cheapestTrickVi": "Đặt Malzahar cầm Shojin/AP sớm từ Stage 3 và nhớ Baron chiếm 2 slot đội hình!",
            "recommendedStage": "3-2 → 5-2",
        },
        {
            "apiName": "DA_Rakan19",
            "unlockType": "EARLY_STACK",
            "minLevel": 8,
            "conditionVi": "Đạt Cấp 8+ và hoàn thành cả chuỗi thắng 4 vòng lẫn chuỗi thua 3 vòng.",
            "cheapestTrickVi": "Thường thua nhẹ 3 vòng đầu rồi thắng 4 vòng giữa để mở Rakan đúng lúc lên Cấp 8.",
            "recommendedStage": "2-1 → 4-7",
        },
        {
            "apiName": "DA_Smeech19",
            "unlockType": "INSTANT_1_ROUND",
            "minLevel": 9,
            "conditionVi": "Đạt Cấp 9 và kích hoạt đồng thời >=9 tộc/hệ thường (non-unique).",
            "cheapestTrickVi": "Lên Cấp 9 ở 4-7 hoặc 5-1, kẹp tạm các cặp tướng 1–2g rẻ tiền (Mỗi con 2–3 hệ thường) đủ đúng 9 hệ thường 1 vòng → mở Smeech ngay shop kế!",
            "recommendedStage": "4-7 / 5-1",
        },
        {
            "apiName": "DA_Sona19",
            "unlockType": "EARLY_STACK",
            "minLevel": 10,
            "conditionVi": "Đạt Cấp 10 và tích 20 lượt truyền cảm hứng Collab.",
            "cheapestTrickVi": "Chỉ khả thi khi cầm Quỹ Phòng Hộ / Thăng Cấp! và máu >60.",
            "recommendedStage": "5-5+",
        },
    ]


def build_augment_ratings() -> list[dict[str, Any]]:
    def ar(aid: str, tier: str, s21: int, s32: int, s42: int, tags: list[str], reason: str) -> dict[str, Any]:
        return {
            "apiName": aid,
            "baseTier": tier,
            "scoresByStage": {"2-1": s21, "3-2": s32, "4-2": s42},
            "synergyTags": tags,
            "reasonVi": reason,
        }

    return [
        # Econ / Fast 9 Exodia
        ar("DA_LevelUp", "S+", 96, 84, 62, ["ECON", "LEVEL_UP"], "Đẩy Cấp 9/10 sớm nhất meta 19.2b, mở khóa Smeech và Exodia 5g/7g."),
        ar("DA_HedgeFund", "S+", 94, 80, 56, ["ECON", "LEVEL_UP"], "Siêu lợi tức mở đường thẳng tới Fast 9, Pyke hoặc Sona."),
        ar("DA_UpwardMobility", "S+", 95, 82, 60, ["ECON", "LEVEL_UP"], "Tặng XP và giảm giá lên cấp cực hợp Fast 8/9."),
        ar("DA_InvestedPlus", "S", 90, 82, 64, ["ECON", "LEVEL_UP"], "Lượng vàng lớn + lượt roll miễn phí ở Cấp 8/9."),
        ar("DA_InvestedPlusPlus", "S", 88, 84, 68, ["ECON", "LEVEL_UP"], "Phiên bản cuối trận mạnh để roll 5 vàng 2★."),
        ar("DA_BirthdayPresent", "S", 92, 74, 48, ["ECON", "LEVEL_UP"], "Nhận tướng 2★ miễn phí mỗi lần lên cấp giúp giữ máu Fast 9."),
        ar("DA_Epoch", "S", 88, 76, 52, ["ECON", "LEVEL_UP"], "Tặng XP + roll miễn phí mỗi Stage cực hợp mọi bài Fast 8/9."),
        ar("DA_EpochPlus", "S", 86, 80, 62, ["ECON", "LEVEL_UP"], "Giữ nhịp lên cấp 8/9 cực mượt."),
        ar("DA_ClearMind", "S", 87, 68, 42, ["ECON", "LEVEL_UP"], "Đẩy cấp siêu tốc nếu giữ hàng chờ trống đầu trận."),
        ar("DA_ClutteredMind", "S", 88, 72, 46, ["ECON", "LEVEL_UP"], "Giữ hàng chờ đầy tặng XP đều mỗi vòng."),
        ar("DA_PatientStudy", "A", 84, 66, 40, ["ECON", "LEVEL_UP"], "Thắng/thua đều cộng XP nhanh tới Cấp 8."),
        ar("DA_SilverSpoon", "A", 82, 62, 40, ["ECON", "LEVEL_UP"], "Tăng XP đầu trận dễ giữ chuỗi thắng."),
        ar("DA_Slammin", "S", 88, 74, 52, ["ECON", "ITEMS"], "Lắp hết đồ nhận XP mỗi vòng cực lợi khi khởi đầu đẹp."),
        ar("DA_SlamminPlus", "S", 86, 78, 58, ["ECON", "ITEMS"], "Bổ sung tempo giữa trận cho Fast 8."),
        ar("DA_GoldenEgg", "S", 85, 65, 35, ["ECON", "LEVEL_UP"], "Trứng vàng nở phần thưởng hủy diệt nếu máu còn >70."),
        ar("DA_CursedCrown", "S", 84, 86, 82, ["EMBLEM", "LEVEL_UP"], "+2 slot đội hình ngay lập tức, siêu hợp Smeech/Exodia."),
        ar("DA_19_PyramidScheme", "A", 80, 74, 66, ["ECON", "LEVEL_UP"], "Tăng sức mạnh & kinh tế theo bậc cấp độ."),
        # Reroll & Flex
        ar("DA_PrismaticTicket", "S+", 95, 86, 62, ["REROLL"], "Lõi Reroll mạnh nhất — tỷ lệ roll miễn phí cực cao cho Jazz/Draven/Seraphine."),
        ar("DA_TradeSector", "S", 88, 80, 62, ["REROLL"], "1 lượt roll miễn phí mỗi vòng, vàng ròng cho mọi bài Slow Roll."),
        ar("DA_TradeSectorPlus", "S", 86, 82, 68, ["REROLL"], "Thêm vàng tức thời + roll miễn phí."),
        ar("DA_BuildABud", "A", 86, 55, 30, ["REROLL"], "Cho sẵn 1 tướng 1g 3★ giúp thắng chuỗi dài Stage 2–3."),
        ar("DA_Glitterbomb19_RerollExe", "S", 90, 84, 60, ["REROLL", "TRAIT:DA_GlitterBomb19"], "Siêu lõi Hyperpop Reroll, bứt tốc mở Lulu/Ziggs 3★."),
        ar("DA_PandorasBench", "A", 82, 78, 66, ["REROLL"], "Hỗ trợ cực mạnh 3★ 3g/4g hoặc xoay khung flex."),
        ar("DA_18_WeightTheWorth", "A", 84, 68, 42, ["REROLL", "ECON"], "Trả thưởng lớn khi giữ nhịp kinh tế & reroll."),
        ar("DA_18_FOURcing", "S", 86, 84, 78, ["COMBAT", "ITEMS"], "Cho 1 tướng 4g + 120 máu toàn đội mỗi đồ gắn lên tướng đó (rất hợp Fast 8!)."),
        # Combat & Items
        ar("DA_LivingForge", "S", 88, 80, 64, ["ITEMS", "COMBAT"], "Cung cấp Tạo Tác đều đặn giúp gánh đội hình giữa/cuối trận."),
        ar("DA_LatentForge", "A", 80, 74, 62, ["ITEMS", "COMBAT"], "Gói Tạo Tác rẻ ở bậc Bạc."),
        ar("DA_LuckyGloves", "S", 86, 86, 84, ["ITEMS", "COMBAT"], "Găng Đạo Tặc luôn ra đồ chuẩn cho từng tướng — cực mạnh với 5 vàng."),
        ar("DA_LuckyGlovesPlus", "S", 84, 88, 86, ["ITEMS", "COMBAT"], "Tặng thêm Găng Đạo Tặc hoàn chỉnh cực khỏe ở 3-2/4-2."),
        ar("DA_BigGrabBag", "A", 80, 82, 78, ["ITEMS"], "3 mảnh đồ + vàng gỡ bí mảnh đồ hiệu quả."),
        ar("DA_HeroicGrabBag", "S", 84, 84, 80, ["REROLL", "ITEMS"], "2 Máy sao chép cỡ nhỏ + vàng cực mạnh cho Draven/Bard 3★."),
        ar("DA_JeweledLotus_II", "S", 76, 86, 88, ["COMBAT"], "Chí mạng kỹ năng toàn đội, bùng nổ mạnh ở Vladimir/Zeri/Jhin."),
        ar("DA_JeweledLotus_I", "A", 72, 80, 82, ["COMBAT"], "Chí mạng kỹ năng ổn định cho đội hình AP/AD hỗn hợp."),
        ar("DA_CyberneticImplants_Gold", "A", 78, 82, 80, ["COMBAT", "ITEMS"], "Lợi thế máu + SMCK sớm và về cuối trận."),
        ar("DA_CyberneticUplink_Gold", "A", 78, 82, 80, ["COMBAT", "ITEMS"], "Cộng máu + năng lượng cho đội hình nhiều đồ."),
        ar("DA_Ascension", "A", 72, 78, 84, ["COMBAT"], "Rất mạnh trong các bàn tank dày (4 Hát Chính / 6 Dũng Sĩ / 6 Vệ Sĩ)."),
        ar("DA_HealingOrbsII", "S", 84, 84, 80, ["COMBAT"], "Hồi phục liên tục cho đội hình đấu sĩ (Đồ Tể / Heartsteel / Jazz)."),
        ar("DA_HealingOrbsI", "A", 78, 76, 72, ["COMBAT"], "Bậc Bạc giữ máu tốt suốt trận."),
        ar("DA_BandOfThievesII", "S", 84, 86, 82, ["ITEMS"], "Thêm 2 Găng Đạo Tặc kéo trần sức mạnh cuối trận."),
        ar("DA_Kingslayer", "A", 82, 78, 70, ["ECON", "COMBAT"], "Hồi máu + thưởng vàng khi hạ người dẫn đầu."),
        # Set 19 Trait & Crown Augments
        ar("DA_19_VirtuososCrown", "S+", 92, 92, 88, ["EMBLEM", "TRAIT:DA_Virtuosos19"], "Đẩy thẳng 4/6 Cổ Điển + kích hoạt Thresh nhanh hơn hẳn."),
        ar("DA_19_VirtuososCirclet", "S", 88, 88, 82, ["EMBLEM", "TRAIT:DA_Virtuosos19"], "Bậc Bạc cho Ấn Cổ Điển siêu giá trị."),
        ar("DA_19_HeartsteelCrown", "S+", 94, 90, 82, ["EMBLEM", "TRAIT:DA_Heartsteel19"], "Vào ngay 3/5/7 Heartsteel và nhận +3% Chống Chịu."),
        ar("DA_19_HeartsteelCirclet", "S", 88, 86, 78, ["EMBLEM", "TRAIT:DA_Heartsteel19"], "Cực mượt để hoàn thiện mốc 3/5 Heartsteel."),
        ar("DA_19_JazzCrown", "S+", 94, 94, 90, ["EMBLEM", "TRAIT:DA_Jazz19"], "Đẩy mốc 3/4 Jazz cực khỏe cho cả Smeech Exodia lẫn Bard Reroll."),
        ar("DA_19_JazzCirclet", "S", 88, 90, 86, ["EMBLEM", "TRAIT:DA_Jazz19"], "Tăng trần toàn bộ đội hình nhiều hệ."),
        ar("DA_19_MosherCrown", "S", 88, 88, 84, ["EMBLEM", "TRAIT:DA_Mosher19"], "Đẩy 4/6 Đồ Tể mượt với Smeech/Yone."),
        ar("DA_19_MosherCirclet", "A", 84, 82, 78, ["EMBLEM", "TRAIT:DA_Mosher19"], "Rất dễ lấp mốc Đồ Tể cho bàn flex."),
        ar("DA_19_SwiftstrikerCrown", "S", 88, 88, 84, ["EMBLEM", "TRAIT:DA_Swiftstriker19"], "Tối ưu cho Zeri/Xayah/Kayle."),
        ar("DA_19_TrueDamageCrown", "S", 90, 88, 80, ["EMBLEM", "TRAIT:DA_TrueDamage19"], "Tích Bling thần tốc mở Akali (TD)."),
        ar("DA_19_KDACrown", "S", 88, 86, 78, ["EMBLEM", "TRAIT:DA_KDA19"], "Dễ đạt mốc K/DA cao và mở Akali (K/DA)."),
        ar("DA_19_PentakillCrown", "S", 88, 86, 80, ["EMBLEM", "TRAIT:DA_Pentakill19"], "Hoàn thiện 7 Pentakill + Mordekaiser."),
        ar("DA_19_IllBeatsCrown", "S", 88, 88, 84, ["EMBLEM", "TRAIT:DA_Illbeats19"], "Đẩy 4 Illbeats cho Draven n Bass."),
        ar("DA_19_OceanSongCrown", "A", 84, 82, 78, ["EMBLEM", "TRAIT:DA_OceanSong19"], "Kích sớm 5/7 Beach Pop cho Ashe/Zac."),
        ar("DA_19_IonicSparkCrown", "A", 84, 84, 80, ["EMBLEM", "TRAIT:DA_IonicSpark19"], "Tăng Fan cheers mở Gwen và đẩy 7 Ionic Spark."),
        ar("DA_19_ArcanistCrown", "A", 82, 84, 82, ["EMBLEM", "TRAIT:DA_Arcanist19"], "Buff sát thương phép Vladimir/Mel/Ahri."),
        ar("DA_19_HitmakerCrown", "S", 86, 88, 84, ["EMBLEM", "TRAIT:DA_Hitmaker19"], "Bứt tốc 4 Hitmaker cho Jinx/MF/Xayah."),
        ar("DA_19_DemonVisionCrown", "A", 82, 80, 76, ["EMBLEM", "TRAIT:DA_DemonVision19"], "Tối ưu cho bài 7 Rock."),
        ar("DA_19_RenegadeCrown", "A", 82, 82, 78, ["EMBLEM", "TRAIT:DA_Renegade19"], "Hoàn thiện 5 Ngoại Đạo cho Pyke/Aurora."),
        ar("DA_19_ChoreographerCrown", "A", 82, 82, 78, ["EMBLEM", "TRAIT:DA_Choreographer19"], "Mạnh cho Ahri's Groove."),
        # Set 19 Special Trait / Hero Augments
        ar("DA_Jazz19_DigOnThis", "S+", 92, 92, 88, ["TRAIT:DA_Jazz19", "COMBAT"], "Lõi đặc thù Jazz mạnh nhất — nâng cả Bard Reroll lẫn Smeech Exodia."),
        ar("DA_Classical19_CombatAugment", "S", 88, 90, 86, ["TRAIT:DA_Virtuosos19", "COMBAT"], "Lưu Danh Nhà Hát tăng trần Cổ Điển Jhin/Vladimir."),
        ar("DA_Oceansong19_EconAugment", "S", 90, 80, 62, ["TRAIT:DA_OceanSong19", "ECON"], "Kho Báu Được Khai Quật tạo rất nhiều vàng cho Beach Pop."),
        ar("DA_19_HundredPercentChanceOfSlay", "S", 90, 88, 82, ["TRAIT:DA_Mosher19", "COMBAT"], "Chốt mạnh bài Đồ Tể / Kai'Sa + Evelynn."),
        ar("DA_KDA19_StarPower", "S", 90, 82, 60, ["TRAIT:DA_KDA19", "REROLL"], "Tặng K/DA miễn phí mỗi lần 2★ — tăng tốc mở Akali K/DA."),
        ar("DA_Swiftstriker19_DeathByAThousandCuts", "S", 86, 88, 86, ["TRAIT:DA_Swiftstriker19", "COMBAT"], "Cực mạnh với Zeri/Xayah/Kayle."),
        ar("DA_TrueDamage19_PainIntoPassion", "A", 84, 84, 80, ["TRAIT:DA_TrueDamage19", "COMBAT"], "Hỗ trợ tốt Senna & Akali TD."),
        ar("DA_Heavenscale19_TheImmortalJourney", "S", 84, 88, 86, ["TRAIT:DA_Heavenscale19", "COMBAT"], "Nâng trần Deadly Duet Cổ Phong."),
        ar("DA_Augment19_Manager_ManagementTrack", "S", 90, 80, 60, ["ECON", "COMBAT"], "Lõi Quản Lý tăng nhịp Fast 8/9 với Mundo/Leona/Alune."),
        ar("DA_Augment19_Manager_StakeholderMeeting", "S", 88, 84, 72, ["ECON", "COMBAT"], "Tăng vàng/chỉ số cực hợp bài Manager + Zeri."),
        ar("DA_Augment19_Heartsteel_BigSolo", "A", 84, 82, 74, ["TRAIT:DA_Heartsteel19", "COMBAT"], "Tối ưu cho Yone/Aphelios Heartsteel."),
        ar("DA_Augment19_Heartsteel_SmallSquad", "A", 82, 80, 72, ["TRAIT:DA_Heartsteel19", "COMBAT"], "Giữ máu tốt Stage 2–3 khi đánh Heartsteel."),
        ar("DA_Annie19_HeroAugment", "A", 88, 70, 40, ["REROLL", "COMBAT"], "Lõi Anh Hùng Annie (mở Tibbers cực sớm)."),
        ar("DA_Renekton19_HeroAugment", "A", 86, 72, 42, ["REROLL", "TRAIT:DA_OceanSong19"], "Lifeguard on Duty Reroll Cấp 6."),
        ar("DA_Olaf19_HeroAugment", "B", 82, 65, 35, ["REROLL", "TRAIT:DA_Pentakill19"], "Axe Crescendo Reroll Cấp 5."),
        ar("DA_Sett19_HeroAugment", "B", 82, 65, 35, ["REROLL", "TRAIT:DA_Heartsteel19"], "Punch Line Reroll Cấp 5."),
        # Special Rule-Changing & Prismatic Tour Augments
        ar("DA_TraitLadder", "S+", 95, 86, 55, ["TRAIT_LADDER", "EMBLEM", "ECON"], "Lõi đổi luật leo mốc 2→9→13/14 hệ (lưu ý 10–12 KHÔNG có quà!). Cấp 1 Ấn + mở Alune phá tường Cấp 9."),
        ar("DA_DoubleTrouble", "S", 90, 82, 60, ["DOUBLE_TROUBLE", "REROLL"], "Triển khai 2 bản sao cùng tướng nhận +30% SMCK/SMPT/Giáp/MR — siêu hợp Slow Roll."),
        ar("DA_CapitalGainsI", "S", 88, 60, 30, ["ECON", "LEVEL_UP"], "Tăng Vốn: nhân đôi lợi tức tích trữ ở vòng 3-3 để đẩy thẳng Fast 8/9."),
        ar("DA_CapitalGainsII", "S+", 92, 64, 30, ["ECON", "LEVEL_UP"], "Tăng Vốn II: nhận 125% lợi tức tích trữ ở 3-3 — bứt tốc cực mạnh lên Cấp 9."),
        ar("DA_DuplicatorDeal", "A", 86, 84, 78, ["NO_3_STAR", "ECON", "LEVEL_UP"], "Ưu Đãi Nhân Bản: +3 Máy Sao Chép Tướng nhưng CẤM lên 3★ → bỏ hẳn Reroll, đánh thẳng Fast 8/9!"),
        ar("DA_19_HeartsteelPrismaticTour", "S+", 92, 84, 52, ["PRISMATIC_TOUR", "TRAIT:DA_Heartsteel19"], "Nhiệm vụ Kim Cương Heartsteel (125k STVL / 75k STP / 130k Chống chịu / 32k Hồi máu)."),
        ar("DA_19_HeartsteelPrismaticTourPlus", "S", 88, 86, 58, ["PRISMATIC_TOUR", "TRAIT:DA_Heartsteel19"], "Bản+ tặng thêm 3 mảnh đồ giúp dễ hoàn thành cả 4 thanh nhiệm vụ 7 Heartsteel."),
        ar("DA_19_IonicSparkPrismaticTour", "S", 88, 82, 50, ["PRISMATIC_TOUR", "TRAIT:DA_IonicSpark19"], "Nhiệm vụ 10 chữ ký 2★ ô fansign → triển khai 10 Ionic Spark."),
        ar("DA_19_IonicSparkPrismaticTourPlus", "S", 86, 84, 56, ["PRISMATIC_TOUR", "TRAIT:DA_IonicSpark19"], "Bản+ tặng thêm 2 mảnh + 10 vàng tăng tốc lên cấp 9/10."),
        ar("DA_19_KDAPrismaticTour", "S+", 94, 86, 58, ["PRISMATIC_TOUR", "TRAIT:DA_KDA19"], "Mục tiêu 21 cấp sao K/DA — hoàn tất thăng cấp tướng K/DA lên 4★ mỗi 2.5s!"),
        ar("DA_19_KDAPrismaticTourPlus", "S", 90, 88, 62, ["PRISMATIC_TOUR", "TRAIT:DA_KDA19"], "Bản+ tặng thêm 8 lượt roll miễn phí cực hợp cày 21 sao."),
        ar("DA_19_PentakillPrismaticTour", "S", 90, 82, 54, ["PRISMATIC_TOUR", "TRAIT:DA_Pentakill19"], "7 Pentakill Lightbringer → 55 hạ gục + Cấp 10."),
        ar("DA_19_PentakillPrismaticTourPlus", "S", 88, 84, 58, ["PRISMATIC_TOUR", "TRAIT:DA_Pentakill19"], "Bản+ tăng nhịp trang bị & kinh tế cho Pentakill 7."),
        ar("DA_19_TrueDamagePrismaticTour", "S", 90, 84, 52, ["PRISMATIC_TOUR", "TRAIT:DA_TrueDamage19"], "Hoàn thành chuỗi 7 vòng W/L ngẫu nhiên (LWLWWLW / LWWLWWL / WLLWLWW / WLWLWLW)."),
    ]


def build_unit_anti_overlap_rules() -> list[dict[str, Any]]:
    return [
        {
            "apiName": "DA_Zeri19",
            "tags": ["EXCESS_ATTACK_SPEED", "SELF_ARMOR_SHRED", "ZERO_MANA"],
            "forbiddenItems": ["DA_GuinsoosRageblade", "DA_LastWhisper", "DA_BlueBuff", "DA_SpearOfShojin"],
            "notesVi": "CẤM Cuồng Đao (3 Tốc Kích/Disco thừa tốc đánh); NÉ Cung Xanh (chiêu tự bỏ qua 35% Giáp); CẤM đồ Mana (0/0 Mana).",
        },
        {
            "apiName": "DA_Vladimir19",
            "tags": ["SELF_OMNIVAMP"],
            "forbiddenItems": ["DA_Bloodthirster", "DA_HextechGunblade"],
            "notesVi": "CẤM Huyết Kiếm / Kiếm Súng (Vladimir tự có 30% Hút máu toàn phần).",
        },
        {
            "apiName": "DA_DrMundo19",
            "tags": ["ZERO_MANA"],
            "forbiddenItems": ["DA_BlueBuff", "DA_SpearOfShojin"],
            "notesVi": "NÉ đồ Mana trên Dr. Mundo — ưu tiên Giáp Máu / Thú Tượng / Lời Thề.",
        },
        {
            "apiName": "DA_BaronNashor19",
            "tags": ["ZERO_MANA"],
            "forbiddenItems": ["DA_BlueBuff", "DA_SpearOfShojin"],
            "notesVi": "NÉ đồ Mana trên Baron Nashor — ưu tiên Huyết Kiếm / Quyền Năng / Móng Vuốt Sterak.",
        },
        {
            "apiName": "DA_Alistar19",
            "tags": ["HP_THRESHOLD_SCALING"],
            "forbiddenItems": [],
            "notesVi": "Ưu tiên Giáp Máu Warmog để vượt ngưỡng >500 Máu cộng thêm kích nội tại Đồng Quê.",
        },
        {
            "apiName": "DA_TwistedFate19",
            "tags": ["BUILT_IN_BURN"],
            "forbiddenItems": ["DA_Morellonomicon", "DA_RedBuff", "DA_SunfireCape"],
            "notesVi": "Tango đã cấp sẵn Thiêu Đốt/Vết Thương Sâu — NÉ dồn thêm Quỷ Thư/Bùa Đỏ/Giáp Lửa.",
        },
        {
            "apiName": "DA_Nunu19",
            "tags": ["EXCESS_ATTACK_SPEED", "SELF_HEAL"],
            "forbiddenItems": ["DA_GuinsoosRageblade", "DA_Bloodthirster"],
            "notesVi": "Disco đã tự hồi máu và cấp 125% AS sau 5 cast — ưu tiên đồ Tank (Warmog/Thú Tượng/Morello).",
        },
    ]


def build_trait_anti_overlap_rules() -> list[dict[str, Any]]:
    return [
        {
            "traitId": "DA_Swiftstriker19",
            "minCount": 3,
            "tags": ["EXCESS_ATTACK_SPEED"],
            "forbiddenItems": ["DA_GuinsoosRageblade"],
            "notesVi": "3+ Tốc Kích cấp rất nhiều Tốc đánh → ưu tiên SMCK/Chí mạng/KĐST thay vì Cuồng Đao.",
        },
        {
            "traitId": "DA_Mosher19",
            "minCount": 4,
            "tags": ["SELF_OMNIVAMP"],
            "forbiddenItems": ["DA_Bloodthirster"],
            "notesVi": "4+ Đồ Tể tự có Hút máu toàn phần → ưu tiên Áo Choàng Bóng Tối/Quyền Năng/Sterak.",
        },
        {
            "traitId": "DA_Prodigy19",
            "minCount": 4,
            "tags": ["EXCESS_MANA"],
            "forbiddenItems": ["DA_BlueBuff"],
            "notesVi": "4+ Phi Thường hồi rất nhiều Mana toàn đội → tránh dồn Bùa Xanh dư thừa.",
        },
    ]


def validate_meta_brain(brain: dict[str, Any], static_data: dict[str, Any]) -> None:
    champs = {c["apiName"]: c for c in static_data["champions"]}
    traits = {t["id"]: t for t in static_data["traits"]}
    items = {i["apiName"]: i for i in static_data["items"]}
    augments = {a["apiName"]: a for a in static_data["augments"]}

    comps = brain.get("comps", [])
    if len(comps) < MIN_EXPECTED_COMPS:
        raise ValueError(f"Cần tối thiểu {MIN_EXPECTED_COMPS} đội hình, hiện có {len(comps)}")

    seen_ids: set[str] = set()
    for comp in comps:
        cid = comp["id"]
        if cid in seen_ids:
            raise ValueError(f"Trùng comp id: {cid}")
        seen_ids.add(cid)
        slot_sum = 0
        for member in comp["finalBoard"]:
            aid = member["apiName"]
            if aid not in champs:
                raise ValueError(f"Comp {cid}: tướng không tồn tại trong tft_static.min.json: {aid}")
            slot_sum += int(champs[aid].get("teamSize", 1))
        if slot_sum != int(comp["targetLevel"]):
            raise ValueError(
                f"Comp {cid}: tổng teamSize={slot_sum} != targetLevel={comp['targetLevel']}"
            )
        for l8 in comp.get("level8Board", []):
            if l8 not in champs:
                raise ValueError(f"Comp {cid} level8Board: tướng không hợp lệ: {l8}")
        for tr in comp.get("coreTraits", []):
            if tr not in traits:
                raise ValueError(f"Comp {cid}: trait không hợp lệ: {tr}")
        for tr in comp.get("emblemSynergies", {}).keys():
            if tr not in traits:
                raise ValueError(f"Comp {cid} emblemSynergies: trait không hợp lệ: {tr}")
        for unit_id, unit_items in comp.get("coreItemsByUnit", {}).items():
            if unit_id not in champs:
                raise ValueError(f"Comp {cid} coreItemsByUnit: tướng không hợp lệ: {unit_id}")
            for it_id in unit_items:
                if it_id not in items:
                    raise ValueError(f"Comp {cid} coreItemsByUnit[{unit_id}]: item không hợp lệ: {it_id}")

    # Unlock guide covers ALL unlockable champions
    unlockables = {c["apiName"] for c in static_data["champions"] if c.get("unlockType") != "OPEN"}
    guide_ids = {g["apiName"] for g in brain.get("unlockGuide", [])}
    missing_guides = unlockables - guide_ids
    extra_guides = guide_ids - set(champs.keys())
    if missing_guides:
        raise ValueError(f"Thiếu unlockGuide cho: {sorted(missing_guides)}")
    if extra_guides:
        raise ValueError(f"unlockGuide có tướng không hợp lệ: {sorted(extra_guides)}")

    # Augment ratings
    for ar in brain.get("augmentRatings", []):
        if ar["apiName"] not in augments:
            raise ValueError(f"augmentRatings không khớp static augments: {ar['apiName']}")

    # Anti-overlap rules
    for r in brain.get("unitAntiOverlapRules", []):
        if r["apiName"] not in champs:
            raise ValueError(f"unitAntiOverlapRules sai champ: {r['apiName']}")
        for it_id in r.get("forbiddenItems", []):
            if it_id not in items:
                raise ValueError(f"unitAntiOverlapRules sai item: {it_id}")
    for r in brain.get("traitAntiOverlapRules", []):
        if r["traitId"] not in traits:
            raise ValueError(f"traitAntiOverlapRules sai trait: {r['traitId']}")
        for it_id in r.get("forbiddenItems", []):
            if it_id not in items:
                raise ValueError(f"traitAntiOverlapRules sai item: {it_id}")


    # Roll odds validation (every level 1..11 sums to 100%)
    odds_by_lv = brain.get("rollOddsTable", {}).get("oddsByLevel", {})
    for lv in range(1, 12):
        row = odds_by_lv.get(str(lv))
        if not row or len(row) != 5 or sum(row) != 100:
            raise ValueError(f"rollOddsTable level {lv} phải có đúng 5 mốc tổng=100, thực tế={row}")


def main() -> int:
    parser = argparse.ArgumentParser(description="Build & validate tft_meta_brain.json")
    parser.add_argument("--static", default="data/tft_static.min.json")
    parser.add_argument("--out", default="data/tft_meta_brain.json")
    parser.add_argument("--copy-asset", default="")
    args = parser.parse_args()

    static_data = json.loads(Path(args.static).read_text(encoding="utf-8"))
    brain = {
        "schemaVersion": 3,
        "patch": static_data["patch"],
        "setNumber": static_data["setNumber"],
        "updatedAt": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "comps": build_comps() + hrc19.build_hero_and_reroll_comps(),
        "unlockGuide": build_unlock_guide(),
        "augmentRatings": build_augment_ratings(),
        "unitAntiOverlapRules": build_unit_anti_overlap_rules(),
        "traitAntiOverlapRules": build_trait_anti_overlap_rules(),
        "openEncounters": mt19.build_open_encounters(),
        "traitLadderTable": mt19.build_trait_ladder_table(),
        "prismaticTourQuests": mt19.build_prismatic_tour_quests(),
        "cashoutTables": mt19.build_cashout_tables(),
        "rollOddsTable": mt19.build_roll_odds_table(),
    }

    validate_meta_brain(brain, static_data)
    encoded = json.dumps(brain, ensure_ascii=False, separators=(",", ":"))
    size = len(encoded.encode("utf-8"))

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(encoded + "\n", encoding="utf-8")

    if args.copy_asset:
        asset_path = Path(args.copy_asset)
        asset_path.parent.mkdir(parents=True, exist_ok=True)
        asset_path.write_text(encoded + "\n", encoding="utf-8")

    print(
        f"OK: {out_path} ({size/1024:.1f} KB) | {len(brain['comps'])} comps | "
        f"{len(brain['unlockGuide'])} unlock guides | {len(brain['augmentRatings'])} augment ratings | "
        f"{len(brain['openEncounters'])} encounters | {len(brain['prismaticTourQuests'])} prismatic quests"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
