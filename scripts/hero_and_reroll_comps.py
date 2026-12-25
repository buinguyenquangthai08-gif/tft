"""Hero Augment Carry (7) & 1g/2g Worth-the-Wait Reroll (5) comps for TFT Set 19 (19.2b)."""

from __future__ import annotations
from typing import Any


def _u(api_name: str, role: str, priority: int, swappable: bool = False) -> dict[str, Any]:
    return {"apiName": api_name, "role": role, "priority": priority, "swappable": swappable}


def _g(s2: str, s3: str, s4: str, s5: str, low_hp: str) -> dict[str, str]:
    return {"stage2": s2, "stage3": s3, "stage4": s4, "stage5": s5, "lowHpPivot": low_hp}


def build_hero_and_reroll_comps() -> list[dict[str, Any]]:
    return [
        # --- 7 HERO AUGMENT CARRY COMPS ---
        {
            "id": "hero_olaf_axe_crescendo",
            "nameVi": "Hero Olaf · Axe Crescendo (Xạ Thủ AD)",
            "playstyle": "REROLL_6",
            "tier": "S",
            "avgPlacement": 3.65,
            "top1Rate": 20.5,
            "targetLevel": 6,
            "level8Board": [
                "DA_Yorick19", "DA_Mordekaiser19", "DA_Viego19", "DA_Olaf19",
                "DA_Karthus19", "DA_Gnar19", "DA_Kayle19", "DA_Camille19"
            ],
            "finalBoard": [
                _u("DA_Yorick19", "TANK", 9, False),
                _u("DA_Braum19", "TANK", 8, True),
                _u("DA_Camille19", "FIGHTER", 7, True),
                _u("DA_Gnar19", "SUPPORT", 7, True),
                _u("DA_Karthus19", "SUPPORT", 7, True),
                _u("DA_Olaf19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_Pentakill19", "DA_DemonVision19", "DA_Juggernaut19"],
            "emblemSynergies": {"DA_Pentakill19": 26, "DA_Juggernaut19": 20, "DA_DemonVision19": 18},
            "preferredAugmentTags": ["HERO:DA_Olaf19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                # Hero Augment overrides Olaf from TANK -> ranged AD marksman carry!
                "DA_Olaf19": ["DA_GuinsoosRageblade", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Yorick19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
                "DA_Karthus19": ["DA_Morellonomicon", "DA_VoidStaff", "DA_SpearOfShojin"],
            },
            "positioningTips": [
                "Olaf Hero Augment biến thành XẠ THỦ ĐÁNH XA: xếp hàng 4 an toàn sau Yorick + Braum (tuyệt đối KHÔNG lắp đồ tank thuần!).",
                "Slow Roll Cấp 5 chốt Olaf 3★ càng sớm càng tốt."
            ],
            "stageGuides": _g(
                "Giữ nguyên Cấp 4–5 tích 50 vàng, bắt mọi Olaf + Gnar + Karthus + Taric.",
                "Slow Roll Cấp 5 chốt Olaf 3★ → lên 6 hoàn thiện 3 Pentakill + 2 Dũng Sĩ.",
                "Đẩy 7/8 kẹp Mordekaiser + Kayle (5–7 Pentakill) ăn Top 1.",
                "Lên 9 thêm Zeri/Swain nâng trần sát thương.",
                "Máu <35? All-in ở Cấp 5 ngay 3-2 chốt Olaf 3★ để giữ máu!"
            ),
        },
        {
            "id": "hero_sett_punch_line",
            "nameVi": "Hero Sett · Punch Line (Đấu Sĩ AD)",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.80,
            "top1Rate": 18.0,
            "targetLevel": 6,
            "level8Board": [
                "DA_Sett19", "DA_KSante19", "DA_Kayn19", "DA_Ezreal19",
                "DA_Alune19", "DA_Yone19", "DA_Nunu19", "DA_Galio19"
            ],
            "finalBoard": [
                _u("DA_KSante19", "TANK", 9, False),
                _u("DA_Galio19", "TANK", 8, True),
                _u("DA_Kayn19", "FIGHTER", 7, True),
                _u("DA_Sett19", "CARRY", 10, False),
                _u("DA_Ezreal19", "SUPPORT", 7, True),
                _u("DA_Illaoi19", "TANK", 7, True),
            ],
            "coreTraits": ["DA_Heartsteel19", "DA_Frontman19"],
            "emblemSynergies": {"DA_Heartsteel19": 26, "DA_Frontman19": 22, "DA_Mosher19": 14},
            "preferredAugmentTags": ["HERO:DA_Sett19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Sett19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_SteraksGage"],
                "DA_KSante19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Sett Hero Augment thành Đấu Sĩ Vật Lý hành quyết: xếp hàng 1 giữa để hất bay tank địch.",
                "Lắp Huyết Kiếm + Quyền Năng + Sterak thay vì đồ tank thuần."
            ],
            "stageGuides": _g(
                "Slow Roll Cấp 5 lấy Sett 3★ kèm Kayn + Ezreal (3 Heartsteel).",
                "Lên 6 kẹp 4 Hát Chính giữ chuỗi thắng.",
                "Lên 7/8 mở Alune → Yone → Aphelios nâng trần 5 Heartsteel.",
                "Đẩy 9 thêm Nunu Disco / Smeech.",
                "Máu thấp? Chốt Sett 3★ + 4 Hát Chính giữ Top 4 rất chắc."
            ),
        },
        {
            "id": "hero_elise_bite_marks",
            "nameVi": "Hero Elise · Bite Marks (Sát Thủ Phép)",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.78,
            "top1Rate": 18.8,
            "targetLevel": 6,
            "level8Board": [
                "DA_Elise19", "DA_Shyvana19", "DA_Tibbers19", "DA_Annie19",
                "DA_Galio19", "DA_Nunu19", "DA_Aurora19", "DA_Jinx19"
            ],
            "finalBoard": [
                _u("DA_Tibbers19", "TANK", 9, False),
                _u("DA_Galio19", "TANK", 8, True),
                _u("DA_Elise19", "CARRY", 10, False),
                _u("DA_Annie19", "SUPPORT", 8, True),
                _u("DA_Yunara19", "SUPPORT", 6, True),
                _u("DA_Illaoi19", "TANK", 7, True),
            ],
            "coreTraits": ["DA_IonicSpark19", "DA_Frontman19"],
            "emblemSynergies": {"DA_IonicSpark19": 26, "DA_Frontman19": 20, "DA_Arcanist19": 12},
            "preferredAugmentTags": ["HERO:DA_Elise19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Elise19": ["DA_JeweledGauntlet", "DA_HandOfJustice", "DA_EdgeOfNight"],
                "DA_Tibbers19": ["DA_WarmogsArmor", "DA_IonicSpark", "DA_GargoyleStoneplate"],
            },
            "positioningTips": [
                "Elise Hero Augment tái thi triển cú cắn khi hạ gục: ưu tiên Găng Bảo Thạch + Bàn Tay Công Lý + Áo Choàng Bóng Tối.",
                "Mở Tibbers sớm bằng Annie 2★ + 1 đồ."
            ],
            "stageGuides": _g(
                "Bắt mọi Elise + Annie ở Cấp 4–5.",
                "Slow Roll Cấp 5 chốt Elise 3★ và Annie 2★ mở Tibbers.",
                "Lên 7/8 nâng 5–7 Ionic Spark + 4 Hát Chính.",
                "Nếu đủ 250 cổ vũ mở Gwen chốt Top 1.",
                "Elise 3★ + Áo Choàng Bóng Tối cân cực tốt ở giữa trận."
            ),
        },
        {
            "id": "hero_kennen_electric",
            "nameVi": "Hero Kennen · He's Electric (Sát Thủ ST Chuẩn)",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.82,
            "top1Rate": 17.8,
            "targetLevel": 6,
            "level8Board": [
                "DA_Kennen19", "DA_Ekko19", "DA_Qiyana19", "DA_Senna19",
                "DA_Yasuo19", "DA_Leona19", "DA_Nasus19", "DA_Akali_TrueDamage19"
            ],
            "finalBoard": [
                _u("DA_Ekko19", "TANK", 9, False),
                _u("DA_Nasus19", "TANK", 8, True),
                _u("DA_Kennen19", "CARRY", 10, False),
                _u("DA_Qiyana19", "FIGHTER", 8, True),
                _u("DA_Senna19", "SUPPORT", 7, True),
                _u("DA_Jax19", "TANK", 7, True),
            ],
            "coreTraits": ["DA_TrueDamage19", "DA_Bodyguard19"],
            "emblemSynergies": {"DA_TrueDamage19": 28, "DA_Bodyguard19": 18},
            "preferredAugmentTags": ["HERO:DA_Kennen19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Kennen19": ["DA_JeweledGauntlet", "DA_HandOfJustice", "DA_EdgeOfNight"],
                "DA_Ekko19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_IonicSpark"],
            },
            "positioningTips": [
                "Kennen Hero Augment tích ST Chuẩn vĩnh viễn theo mạng hạ gục → ghép sớm đồ sát thương phép + Áo Choàng Bóng Tối để sống sót tích stack."
            ],
            "stageGuides": _g(
                "Slow Roll Cấp 5 bắt Kennen 3★ + Qiyana/Ekko (3 True Damage sớm).",
                "Lên 6/7 hoàn thiện 4 Vệ Sĩ hoặc 5 True Damage (mở Yasuo).",
                "Đủ 320 Bling kẹp Akali (TD) ở Cấp 8.",
                "Lên 9 thêm Vi / Miss Fortune.",
                "Rất dễ ăn mạng giữ Top 4 khi Kennen lên 3★ sớm."
            ),
        },
        {
            "id": "hero_lillia_dancin",
            "nameVi": "Hero Lillia · Dancin' n' Prancin' (Đấu Sĩ Phép)",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.84,
            "top1Rate": 17.6,
            "targetLevel": 6,
            "level8Board": [
                "DA_Lillia19", "DA_Leona19", "DA_Gragas19", "DA_Neeko19",
                "DA_Evelynn19", "DA_Kaisa19", "DA_19_Ahri", "DA_AkaliKDA19"
            ],
            "finalBoard": [
                _u("DA_Gragas19", "TANK", 9, False),
                _u("DA_Nasus19", "TANK", 8, True),
                _u("DA_Lillia19", "CARRY", 10, False),
                _u("DA_Evelynn19", "FIGHTER", 8, True),
                _u("DA_Neeko19", "SUPPORT", 8, True),
                _u("DA_Jax19", "TANK", 7, True),
            ],
            "coreTraits": ["DA_KDA19", "DA_Bodyguard19"],
            "emblemSynergies": {"DA_KDA19": 26, "DA_Bodyguard19": 20},
            "preferredAugmentTags": ["HERO:DA_Lillia19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Lillia19": ["DA_JeweledGauntlet", "DA_Bloodthirster", "DA_TitansResolve"],
                "DA_Gragas19": ["DA_WarmogsArmor", "DA_IonicSpark", "DA_GargoyleStoneplate"],
            },
            "positioningTips": [
                "Lillia Hero Augment trở thành Đấu Sĩ Phép càn quét — cần Huyết Kiếm + Quyền Năng + Găng Bảo Thạch (cùng Gragas cầm Nỏ Sét)."
            ],
            "stageGuides": _g(
                "Bắt mọi bản sao Lillia, Neeko, Gragas (tích sao K/DA cực nhanh!).",
                "Slow Roll Cấp 5 chốt Lillia 3★ + Neeko 3★.",
                "Lên 7/8 nâng Leona + Ahri và mở sớm Akali (K/DA) với 12 cấp sao.",
                "Lên 9 thêm Garen/Rakan nếu dư vàng.",
                "Lillia 3★ rất cứng và gánh máu rất khỏe."
            ),
        },
        {
            "id": "hero_annie_tibbers",
            "nameVi": "Hero Annie · Tibbers! (Thuật Sư Phép)",
            "playstyle": "REROLL_6",
            "tier": "S",
            "avgPlacement": 3.66,
            "top1Rate": 19.6,
            "targetLevel": 6,
            "level8Board": [
                "DA_Tibbers19", "DA_Shyvana19", "DA_Ziggs19", "DA_Annie19",
                "DA_Lux19", "DA_Swain19", "DA_Mel19", "DA_Vladimir19"
            ],
            "finalBoard": [
                _u("DA_Tibbers19", "TANK", 10, False),
                _u("DA_Swain19", "TANK", 8, True),
                _u("DA_Taric19", "TANK", 7, True),
                _u("DA_Lux19", "SUPPORT", 7, True),
                _u("DA_Ziggs19", "SUPPORT", 7, True),
                _u("DA_Annie19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_IonicSpark19", "DA_Arcanist19", "DA_Juggernaut19"],
            "emblemSynergies": {"DA_Arcanist19": 24, "DA_IonicSpark19": 24, "DA_Juggernaut19": 16},
            "preferredAugmentTags": ["HERO:DA_Annie19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Annie19": ["DA_SpearOfShojin", "DA_JeweledGauntlet", "DA_RabadonsDeathcap"],
                "DA_Tibbers19": ["DA_WarmogsArmor", "DA_IonicSpark", "DA_GargoyleStoneplate"],
            },
            "positioningTips": [
                "Annie tự nhảy lên đầu Tibbers khi bắt đầu giao tranh — dồn full đồ tank (đặc biệt Nỏ Sét) cho Tibbers, full đồ AP cho Annie."
            ],
            "stageGuides": _g(
                "Lõi tự mở khóa Tibbers ngay! Giữ 50 vàng ở Cấp 6.",
                "Slow Roll Cấp 6 chốt Annie 3★ + Tibbers 3★.",
                "Lên 8 hoàn thiện 4 Pháp Sư + 5 Ionic Spark (kẹp Mel/Shyvana).",
                "Mở Vladimir ở Cấp 8 nâng trần cực mạnh.",
                "Rất ổn định ngay cả khi máu thấp nhờ Tibbers siêu trâu."
            ),
        },
        {
            "id": "hero_renekton_lifeguard",
            "nameVi": "Hero Renekton · Lifeguard on Duty (Đấu Sĩ AD)",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.79,
            "top1Rate": 18.2,
            "targetLevel": 6,
            "level8Board": [
                "DA_Renekton19", "DA_Zac19", "DA_Taric19", "DA_Syndra19",
                "DA_Ashe19", "DA_Zoe19", "DA_Graves19", "DA_Taliyah19"
            ],
            "finalBoard": [
                _u("DA_Taric19", "TANK", 9, False),
                _u("DA_Renekton19", "CARRY", 10, False),
                _u("DA_Zac19", "TANK", 9, True),
                _u("DA_Syndra19", "SUPPORT", 8, True),
                _u("DA_Zoe19", "SUPPORT", 7, True),
                _u("DA_Ashe19", "CARRY", 8, True),
            ],
            "coreTraits": ["DA_OceanSong19", "DA_Frontman19", "DA_Juggernaut19"],
            "emblemSynergies": {"DA_OceanSong19": 26, "DA_Frontman19": 18, "DA_Juggernaut19": 16},
            "preferredAugmentTags": ["HERO:DA_Renekton19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Renekton19": ["DA_Bloodthirster", "DA_TitansResolve", "DA_SteraksGage"],
                "DA_Taric19": ["DA_WarmogsArmor", "DA_Evenshroud", "DA_GargoyleStoneplate"],
            },
            "positioningTips": [
                "Renekton Hero Augment tắm nắng tích sát thương rồi lao ra cứu đồng minh → ghép đủ bộ đấu sĩ AD (Huyết Kiếm + Quyền Năng + Sterak)."
            ],
            "stageGuides": _g(
                "Lắp 2 đồ Beach Pop mở sớm Ashe, tích 50 vàng ở Cấp 6.",
                "Slow Roll Cấp 6 chốt Renekton 3★ + Ashe 3★ + Taric 3★.",
                "Lên 7/8 thêm Zac + Graves/Taliyah chốt 5–7 Beach Pop.",
                "Đẩy 9 thêm Nunu Disco bổ sung Hát Chính.",
                "Máu thấp? Roll xả chốt Renekton 3★ + 5 Beach Pop."
            ),
        },
        # --- 5 DEDICATED 1g/2g WORTH-THE-WAIT REROLL COMPS ---
        {
            "id": "reroll_katarina_classical_slayer",
            "nameVi": "Katarina 3★/4★ Cổ Điển · Đồ Tể",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.75,
            "top1Rate": 19.2,
            "targetLevel": 6,
            "level8Board": [
                "DA_Katarina19", "DA_Nasus19", "DA_RenataGlasc19", "DA_Samira19",
                "DA_Camille19", "DA_Thresh19", "DA_Jhin19", "DA_Vladimir19"
            ],
            "finalBoard": [
                _u("DA_Nasus19", "TANK", 9, False),
                _u("DA_Camille19", "FIGHTER", 8, True),
                _u("DA_Katarina19", "CARRY", 10, False),
                _u("DA_RenataGlasc19", "SUPPORT", 8, True),
                _u("DA_Samira19", "CARRY", 8, True),
                _u("DA_Kayn19", "FIGHTER", 7, True),
            ],
            "coreTraits": ["DA_Virtuosos19", "DA_Mosher19"],
            "emblemSynergies": {"DA_Virtuosos19": 26, "DA_Mosher19": 24},
            "preferredAugmentTags": ["CHAMP:DA_Katarina19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Katarina19": ["DA_JeweledGauntlet", "DA_HandOfJustice", "DA_EdgeOfNight"],
                "DA_Nasus19": ["DA_WarmogsArmor", "DA_IonicSpark", "DA_GargoyleStoneplate"],
            },
            "positioningTips": [
                "Lý tưởng khi cầm Chờ Đợi Xứng Đáng / Tự Lập Đội chọn Katarina: lên thẳng 4★ miễn phí và giữ 4 Cổ Điển mở Thresh!"
            ],
            "stageGuides": _g(
                "Bắt đầu tích thời gian Mê Hoặc ngay từ 2-1 với Katarina + Nasus + Renata.",
                "Ghép sớm đồ phép + Áo Choàng Bóng Tối lên Katarina để lấy chuỗi thắng.",
                "Lên 7–8 kẹp Jhin + Thresh + Vladimir hoàn thiện 6 Cổ Điển.",
                "Đẩy 9 thêm Smeech kích Đồ Tể cực mạnh.",
                "Chờ Đợi Xứng Đáng Katarina gánh máu siêu khỏe Stage 2–4."
            ),
        },
        {
            "id": "reroll_qiyana_td_renegade",
            "nameVi": "Qiyana 3★/4★ True Damage · Ngoại Đạo",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.74,
            "top1Rate": 19.4,
            "targetLevel": 6,
            "level8Board": [
                "DA_Qiyana19", "DA_Ekko19", "DA_Kennen19", "DA_Senna19",
                "DA_Yasuo19", "DA_Samira19", "DA_Evelynn19", "DA_Akali_TrueDamage19"
            ],
            "finalBoard": [
                _u("DA_Ekko19", "TANK", 9, False),
                _u("DA_Kennen19", "TANK", 8, True),
                _u("DA_Qiyana19", "CARRY", 10, False),
                _u("DA_Samira19", "CARRY", 8, True),
                _u("DA_Evelynn19", "FIGHTER", 8, True),
                _u("DA_Senna19", "SUPPORT", 7, True),
            ],
            "coreTraits": ["DA_TrueDamage19", "DA_Renegade19"],
            "emblemSynergies": {"DA_Renegade19": 26, "DA_TrueDamage19": 26},
            "preferredAugmentTags": ["CHAMP:DA_Qiyana19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Qiyana19": ["DA_InfinityEdge", "DA_EdgeOfNight", "DA_HandOfJustice"],
                "DA_Ekko19": ["DA_WarmogsArmor", "DA_Evenshroud", "DA_GargoyleStoneplate"],
            },
            "positioningTips": [
                "Cực mạnh với Chờ Đợi Xứng Đáng II chọn Qiyana — mở khóa Samira/Evelynn cực dễ và tích Bling thần tốc!"
            ],
            "stageGuides": _g(
                "3 True Damage + 2 Ngoại Đạo (gắn 2 đồ mở Samira sớm).",
                "Slow Roll Cấp 6 chốt Qiyana 3★ (hoặc tự lên 4★ từ Worth the Wait II).",
                "Lên 7 mở Yasuo + kẹp Evelynn (3 Ngoại Đạo).",
                "Đủ 320 Bling đẩy 8 thêm Akali (TD) / Pyke.",
                "Giữ Top 4 cực chắc ở Cấp 6–7."
            ),
        },
        {
            "id": "reroll_jax_edm_bodyguard",
            "nameVi": "Jax 3★/4★ Vệ Sĩ · EDM",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.77,
            "top1Rate": 18.5,
            "targetLevel": 6,
            "level8Board": [
                "DA_Jax19", "DA_Vi19", "DA_Leona19", "DA_KSante19",
                "DA_Nasus19", "DA_Kennen19", "DA_Zeri19", "DA_Bard19"
            ],
            "finalBoard": [
                _u("DA_KSante19", "TANK", 9, False),
                _u("DA_Nasus19", "TANK", 8, True),
                _u("DA_Kennen19", "TANK", 7, True),
                _u("DA_Lillia19", "TANK", 7, True),
                _u("DA_Jax19", "CARRY", 10, False),
                _u("DA_Bard19", "SUPPORT", 7, True),
            ],
            "coreTraits": ["DA_Bodyguard19", "DA_Swiftstriker19"],
            "emblemSynergies": {"DA_Bodyguard19": 24, "DA_Juggernaut19": 20, "DA_Swiftstriker19": 18},
            "preferredAugmentTags": ["CHAMP:DA_Jax19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Jax19": ["DA_JeweledGauntlet", "DA_HandOfJustice", "DA_Quicksilver"],
                "DA_KSante19": ["DA_WarmogsArmor", "DA_IonicSpark", "DA_GargoyleStoneplate"],
            },
            "positioningTips": [
                "Chờ Đợi Xứng Đáng II chọn Jax: lên thẳng Jax 3★/4★, đẩy 8 kẹp Vi kích EDM + Zeri Tốc Kích!"
            ],
            "stageGuides": _g(
                "Khởi đầu Jax + 2 Vệ Sĩ + Yunara/Ziggs.",
                "Slow Roll Cấp 6 chốt Jax 3★ + Vệ Sĩ 2★/3★.",
                "Lên 8 thêm Vi (2 EDM) + Zeri (2 Tốc Kích) + Leona.",
                "Lên 9 thêm Nunu hoặc Smeech.",
                "Áo Choàng Thủy Ngân giúp Jax quẩy không bị khống chế."
            ),
        },
        {
            "id": "reroll_kayn_heartsteel_slayer",
            "nameVi": "Kayn 3★/4★ Heartsteel · Đồ Tể",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.82,
            "top1Rate": 18.2,
            "targetLevel": 6,
            "level8Board": [
                "DA_Kayn19", "DA_Yone19", "DA_KSante19", "DA_Sett19",
                "DA_Ezreal19", "DA_Alune19", "DA_Viego19", "DA_Smeech19"
            ],
            "finalBoard": [
                _u("DA_Sett19", "TANK", 8, True),
                _u("DA_KSante19", "TANK", 9, False),
                _u("DA_Kayn19", "CARRY", 10, False),
                _u("DA_Camille19", "FIGHTER", 7, True),
                _u("DA_Katarina19", "FIGHTER", 7, True),
                _u("DA_Ezreal19", "SUPPORT", 7, True),
            ],
            "coreTraits": ["DA_Heartsteel19", "DA_Mosher19"],
            "emblemSynergies": {"DA_Heartsteel19": 26, "DA_Mosher19": 26},
            "preferredAugmentTags": ["CHAMP:DA_Kayn19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Kayn19": ["DA_EdgeOfNight", "DA_TitansResolve", "DA_SteraksGage"],
                "DA_KSante19": ["DA_WarmogsArmor", "DA_Evenshroud", "DA_GargoyleStoneplate"],
            },
            "positioningTips": [
                "Hợp nhất khi cầm Chờ Đợi Xứng Đáng / Tự Lập Đội chọn Kayn: 3 Heartsteel + 4 Đồ Tể gánh giữa trận để đẩy lên Yone/Aphelios/Smeech!"
            ],
            "stageGuides": _g(
                "Đặt Kayn + Sett + Ezreal (3 Heartsteel) + Katarina/Camille.",
                "Chờ Kayn tự lên 3★/4★, giữ vàng đẩy cấp 7–8.",
                "Lên 8 hoàn thiện 5 Heartsteel + Alune/Yone.",
                "Lên 9 thêm Smeech chốt 4 Đồ Tể.",
                "Hút máu sẵn từ Đồ Tể nên ưu tiên Áo Choàng Bóng Tối/Sterak."
            ),
        },
        {
            "id": "reroll_varus_rock_encore",
            "nameVi": "Varus 3★/4★ Rock · Encore",
            "playstyle": "REROLL_6",
            "tier": "A",
            "avgPlacement": 3.85,
            "top1Rate": 17.5,
            "targetLevel": 6,
            "level8Board": [
                "DA_Varus19", "DA_Swain19", "DA_Olaf19", "DA_Camille19",
                "DA_Locke19", "DA_Jhin19", "DA_Lucian19", "DA_Vayne19"
            ],
            "finalBoard": [
                _u("DA_Swain19", "TANK", 9, False),
                _u("DA_Olaf19", "TANK", 8, True),
                _u("DA_Camille19", "FIGHTER", 7, True),
                _u("DA_Lucian19", "SUPPORT", 7, True),
                _u("DA_Ezreal19", "SUPPORT", 7, True),
                _u("DA_Varus19", "CARRY", 10, False),
            ],
            "coreTraits": ["DA_DemonVision19", "DA_Encore19"],
            "emblemSynergies": {"DA_DemonVision19": 26, "DA_Encore19": 20},
            "preferredAugmentTags": ["CHAMP:DA_Varus19", "REROLL", "COMBAT"],
            "coreItemsByUnit": {
                "DA_Varus19": ["DA_SpearOfShojin", "DA_InfinityEdge", "DA_LastWhisper"],
                "DA_Swain19": ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_Evenshroud"],
            },
            "positioningTips": [
                "Lý tưởng với Chờ Đợi Xứng Đáng chọn Varus: giữ Encore + Rock bắn xuyên hàng sau."
            ],
            "stageGuides": _g(
                "Đặt Olaf + Varus + Camille (3 Rock) + Ezreal/Neeko (2 Encore).",
                "Dùng Varus 3★/4★ giữ chuỗi thắng, đẩy thẳng Cấp 7–8.",
                "Lên 8 hoàn thiện 5 Rock + Jhin (Encore) / Vayne.",
                "Có Ấn Rock/Encore đẩy thẳng Cấp 9.",
                "Ghép sớm Shojin + Vô Cực cho Varus."
            ),
        },
    ]
