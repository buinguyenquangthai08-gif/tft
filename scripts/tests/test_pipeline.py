import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import build_meta_brain as bmb  # noqa: E402
import compact_cdragon as cc  # noqa: E402


class StaticAndMetaBrainPipelineTests(unittest.TestCase):
    def test_validation_rejects_old_set_or_few_emblems(self):
        with self.assertRaises(ValueError):
            cc.validate_static_payload({
                "setNumber": 18,
                "emblems": [{"apiName": f"e{i}"} for i in range(20)],
                "unlockableChampions": [{"apiName": f"c{i}"} for i in range(30)],
            })
        with self.assertRaises(ValueError):
            cc.validate_static_payload({
                "setNumber": 19,
                "emblems": [{"apiName": f"e{i}"} for i in range(10)],
                "unlockableChampions": [{"apiName": f"c{i}"} for i in range(30)],
            })

    def test_generated_static_file_is_valid_set19_plus_with_full_descriptions(self):
        path = ROOT / "data" / "tft_static.min.json"
        payload = json.loads(path.read_text(encoding="utf-8"))
        cc.validate_static_payload(payload)
        self.assertGreaterEqual(payload["setNumber"], 19)
        self.assertEqual(payload["schemaVersion"], 3)
        self.assertEqual(len(payload["champions"]), 94)
        self.assertEqual(len(payload["unlockableChampions"]), 32)
        self.assertGreaterEqual(len(payload["emblems"]), 15)
        self.assertLessEqual(path.stat().st_size, cc.MAX_STATIC_BYTES)

        # Ensure ZERO truncated augment descriptions
        truncated = [a["apiName"] for a in payload["augments"] if a["descShort"].endswith("…") or a["descShort"].endswith("...")]
        self.assertEqual(truncated, [], f"Không được cắt cụt mô tả lõi: {truncated}")

        # Verify K/DA countsByStarLevel and Baron slotSize=2
        kda = next(t for t in payload["traits"] if t["id"] == "DA_KDA19")
        self.assertTrue(kda["countsByStarLevel"])
        baron = next(c for c in payload["champions"] if c["apiName"] == "DA_BaronNashor19")
        self.assertEqual(baron["slotSize"], 2)

        asset = ROOT / "app" / "src" / "main" / "assets" / "tft_static.min.json"
        self.assertEqual(asset.read_text(encoding="utf-8"), path.read_text(encoding="utf-8"))

        # Verify parameterized augment coverage
        by_id = {a["apiName"]: a for a in payload["augments"]}
        self.assertEqual(by_id["DA_WorththeWait"]["paramType"], "PICK_CHAMPION_1COST")
        self.assertEqual(by_id["DA_WorththeWaitII"]["paramType"], "PICK_CHAMPION_2COST")
        self.assertEqual(by_id["DA_TraitLadder"]["paramType"], "TRAIT_LADDER")
        self.assertEqual(by_id["DA_TheTraitTree"]["paramType"], "PICK_EMBLEMS")
        self.assertEqual(by_id["DA_Olaf19_HeroAugment"]["paramType"], "HERO_AUGMENT")
        self.assertEqual(by_id["DA_Olaf19_HeroAugment"]["paramHeroId"], "DA_Olaf19")
        hero_augs = [a for a in payload["augments"] if a.get("paramType") == "HERO_AUGMENT"]
        self.assertEqual(len(hero_augs), 7)

    def test_generated_meta_brain_v3_tables_and_ids(self):
        static_data = json.loads((ROOT / "data" / "tft_static.min.json").read_text(encoding="utf-8"))
        brain_path = ROOT / "data" / "tft_meta_brain.json"
        brain = json.loads(brain_path.read_text(encoding="utf-8"))
        bmb.validate_meta_brain(brain, static_data)
        self.assertEqual(brain["schemaVersion"], 3)
        self.assertGreaterEqual(len(brain["comps"]), 45)
        self.assertEqual(len(brain["unlockGuide"]), 32)
        self.assertEqual(len(brain["openEncounters"]), 8)
        self.assertEqual(len(brain["prismaticTourQuests"]), 5)
        self.assertEqual(len(brain["traitLadderTable"]), 13)
        self.assertEqual(len(brain["cashoutTables"]), 6)
        comp_ids = {c["id"] for c in brain["comps"]}
        self.assertIn("hero_olaf_axe_crescendo", comp_ids)
        self.assertIn("reroll_katarina_classical_slayer", comp_ids)
        self.assertIn("reroll_qiyana_td_renegade", comp_ids)

        odds = brain["rollOddsTable"]["oddsByLevel"]
        for lv in range(1, 12):
            self.assertEqual(sum(odds[str(lv)]), 100, f"Lv{lv} odds must sum to 100")

        asset = ROOT / "app" / "src" / "main" / "assets" / "tft_meta_brain.json"
        self.assertEqual(asset.read_text(encoding="utf-8"), brain_path.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
