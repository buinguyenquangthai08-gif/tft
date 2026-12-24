import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import compact_cdragon as cc  # noqa: E402


class StaticPipelineTests(unittest.TestCase):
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
        self.assertEqual(len(out["unlockableChampions"]), 2)

    def test_generated_data_file_is_valid_set19_plus(self):
        path = ROOT / "data" / "tft_static.min.json"
        self.assertTrue(path.exists(), "data/tft_static.min.json phải tồn tại")
        payload = json.loads(path.read_text(encoding="utf-8"))
        cc.validate_static_payload(payload)
        self.assertGreaterEqual(payload["setNumber"], 19)
        self.assertGreaterEqual(len(payload["emblems"]), 15)


if __name__ == "__main__":
    unittest.main()
