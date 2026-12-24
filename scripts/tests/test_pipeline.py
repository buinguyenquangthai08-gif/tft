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

    def test_build_from_ddragon_handles_set19_and_changeme_emblem(self):
        ch_vi = {
            "DA_19_Ahri": {"name": "Ahri", "cost": 4},
            "DA_Thresh19": {"name": "Thresh", "cost": 4},
            "DA_LowCost19": {"name": "Dummy", "cost": 1},
        }
        ch_en = {
            "DA_19_Ahri": {"name": "Ahri", "cost": 4},
            "DA_Thresh19": {"name": "Thresh", "cost": 4},
            "DA_LowCost19": {"name": "Dummy", "cost": 1},
        }
        tr_vi = {
            "DA_Arcanist19": {"name": "Pháp Sư"},
            "DA_Prodigy19": {"name": "Phi Thường"},
        }
        tr_en = {
            "DA_Arcanist19": {"name": "Arcanist"},
            "DA_Prodigy19": {"name": "Prodigy"},
        }
        it_vi = {
            "DA_Arcanist19_Emblem": {"name": "Ấn Pháp Sư"},
            "TFT_Emblem_CHANGEME": {"name": "Ấn Phi Thường"},
            "TFT18_OldEmblem": {"name": "Ấn Cũ"},
            "DA_19_ItemNotEmblem": {"name": "Vô Cực Kiếm"},
        }
        it_en = {
            "DA_Arcanist19_Emblem": {"name": "Arcanist Emblem"},
            "TFT_Emblem_CHANGEME": {"name": "Prodigy Emblem"},
            "TFT18_OldEmblem": {"name": "Old Emblem"},
            "DA_19_ItemNotEmblem": {"name": "Infinity Edge"},
        }
        out = cc.build_from_ddragon("16.24.1", ch_vi, ch_en, it_vi, it_en, tr_vi, tr_en)
        self.assertEqual(out["setNumber"], 19)
        names = {e["nameVi"] for e in out["emblems"]}
        self.assertIn("Ấn Pháp Sư", names)
        self.assertIn("Ấn Phi Thường", names)
        self.assertNotIn("Ấn Cũ", names)
        self.assertTrue(len(out["unlockableChampions"]) >= 1)

    def test_generated_static_file_is_valid_set19_plus(self):
        path = ROOT / "data" / "tft_static.min.json"
        self.assertTrue(path.exists(), "data/tft_static.min.json phải tồn tại")
        payload = json.loads(path.read_text(encoding="utf-8"))
        cc.validate_static_payload(payload)
        self.assertGreaterEqual(payload["setNumber"], 19)
        self.assertGreaterEqual(len(payload["emblems"]), 15)
        self.assertGreaterEqual(len(payload["champions"]), 90)
        self.assertGreaterEqual(len(payload["traits"]), 45)
        self.assertGreaterEqual(len(payload["items"]), 80)
        self.assertGreaterEqual(len(payload["augments"]), 250)
        self.assertLessEqual(path.stat().st_size, cc.MAX_STATIC_BYTES)

        # Verify asset copy stays synced
        asset = ROOT / "app" / "src" / "main" / "assets" / "tft_static.min.json"
        self.assertTrue(asset.exists())
        self.assertEqual(asset.read_text(encoding="utf-8"), path.read_text(encoding="utf-8"))

    def test_generated_meta_brain_has_25_plus_comps_and_exact_ids(self):
        static_data = json.loads((ROOT / "data" / "tft_static.min.json").read_text(encoding="utf-8"))
        brain_path = ROOT / "data" / "tft_meta_brain.json"
        self.assertTrue(brain_path.exists(), "data/tft_meta_brain.json phải tồn tại")
        brain = json.loads(brain_path.read_text(encoding="utf-8"))
        bmb.validate_meta_brain(brain, static_data)
        self.assertGreaterEqual(len(brain["comps"]), 25)
        self.assertGreaterEqual(len(brain["unlockGuide"]), 30)
        self.assertGreaterEqual(len(brain["augmentRatings"]), 50)

        # Ensure required playstyles are represented
        styles = {c["playstyle"] for c in brain["comps"]}
        self.assertTrue({"FAST_9", "FAST_8", "REROLL_7", "REROLL_6", "VERTICAL"}.issubset(styles))

        # Verify asset copy stays synced
        asset = ROOT / "app" / "src" / "main" / "assets" / "tft_meta_brain.json"
        self.assertTrue(asset.exists())
        self.assertEqual(asset.read_text(encoding="utf-8"), brain_path.read_text(encoding="utf-8"))

    def test_meta_brain_validator_rejects_bad_champion_or_slot_mismatch(self):
        static_data = json.loads((ROOT / "data" / "tft_static.min.json").read_text(encoding="utf-8"))
        brain = json.loads((ROOT / "data" / "tft_meta_brain.json").read_text(encoding="utf-8"))
        broken = json.loads(json.dumps(brain))
        broken["comps"][0]["finalBoard"][0]["apiName"] = "DA_FakeChamp99"
        with self.assertRaises(ValueError):
            bmb.validate_meta_brain(broken, static_data)

        broken2 = json.loads(json.dumps(brain))
        broken2["comps"][0]["targetLevel"] = 12
        with self.assertRaises(ValueError):
            bmb.validate_meta_brain(broken2, static_data)


if __name__ == "__main__":
    unittest.main()
