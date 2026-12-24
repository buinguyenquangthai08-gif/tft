import json
import sys
import tempfile
import unittest
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import compact_cdragon as cc  # noqa: E402
import update_meta as um  # noqa: E402


class PipelineTests(unittest.TestCase):
    def test_select_active_set_picks_highest_standard_mutator(self):
        vi = {
            "setData": [
                {"number": 16, "mutator": "TFTSet16", "champions": [{"apiName": "C1"}]},
                {"number": 18, "mutator": "TFTSet18_PAIRS", "champions": [{"apiName": "C2"}]},
                {"number": 19, "mutator": "TFTSet19", "champions": [{"apiName": "C3"}]},
                {"number": 18, "mutator": "TFTSet18", "champions": [{"apiName": "C4"}]},
            ]
        }
        en = {
            "setData": [
                {"number": 19, "mutator": "TFTSet19", "champions": [{"apiName": "C3"}]},
            ]
        }
        vi_sel, en_sel = cc.select_active_set(vi, en)
        self.assertEqual(vi_sel["mutator"], "TFTSet19")
        self.assertEqual(en_sel["mutator"], "TFTSet19")

    def test_icon_url_converts_tex_and_ignores_hash(self):
        self.assertIsNone(cc.icon_url_from_tex("{f3b734c3102f71ed}"))
        self.assertEqual(
            cc.icon_url_from_tex("ASSETS/Characters/TFT18_Xayah/TFT18_Xayah_Square.TEX"),
            "https://raw.communitydragon.org/latest/game/assets/characters/tft18_xayah/tft18_xayah_square.png",
        )

    def test_dhash_histogram_ignores_outer_border_12_percent(self):
        def make_icon(border_color):
            img = Image.new("RGBA", (100, 100), border_color)
            draw = ImageDraw.Draw(img)
            draw.rectangle((12, 12, 88, 88), fill=(30, 144, 255, 255))
            draw.ellipse((28, 28, 72, 72), fill=(250, 204, 21, 255))
            return img

        h1, hist1 = cc.compute_dhash_and_histogram(make_icon((255, 0, 0, 255)))
        h2, hist2 = cc.compute_dhash_and_histogram(make_icon((0, 255, 0, 255)))
        self.assertEqual(len(h1), 16)
        self.assertEqual(len(hist1), 16)
        # Bỏ viền 12% khiến lõi ảnh bên trong giống hệt nhau
        self.assertEqual(h1, h2)
        self.assertEqual(hist1, hist2)

    def test_compact_and_update_meta_end_to_end(self):
        vi = {
            "items": [
                {"apiName": "DA_Component_BFSword", "name": "Kiếm B.F.", "icon": "assets/bf.tex", "composition": []},
                {"apiName": "TFT_Item_InfinityEdge", "name": "Vô Cực Kiếm", "icon": "assets/ie.tex", "composition": ["DA_Component_BFSword", "DA_Component_SparringGloves"]},
                {"apiName": "DA_18_EmblemElderwood", "name": "Ấn Thần Rừng", "icon": "assets/emb.tex", "composition": ["DA_Component_Spatula", "DA_Component_ChainVest"]},
                {"apiName": "DA_18_AugmentTest", "name": "Lõi Thử Nghiệm", "icon": "assets/aug.tex", "composition": []},
                {"apiName": "TFT_Item_Artifact_Test", "name": "Tạo Tác Test", "icon": "assets/art.tex", "composition": []},
            ],
            "setData": [
                {
                    "number": 18,
                    "mutator": "TFTSet18",
                    "traits": [{"apiName": "DA_18_Elderwood", "name": "Thần Rừng"}],
                    "champions": [
                        {
                            "apiName": "DA_18_Xayah",
                            "name": "Xayah",
                            "cost": 4,
                            "traits": ["DA_18_Elderwood"],
                            "tileIcon": "assets/xayah_square.tex",
                        }
                    ],
                    "augments": ["DA_18_AugmentTest"],
                    "items": [
                        "DA_Component_BFSword",
                        "TFT_Item_InfinityEdge",
                        "DA_18_EmblemElderwood",
                        "TFT_Item_Artifact_Test",
                    ],
                }
            ],
        }
        en = {
            "items": [
                {"apiName": "DA_Component_BFSword", "name": "B.F. Sword"},
                {"apiName": "TFT_Item_InfinityEdge", "name": "Infinity Edge"},
                {"apiName": "DA_18_EmblemElderwood", "name": "Elderwood Emblem"},
                {"apiName": "DA_18_AugmentTest", "name": "Test Augment"},
                {"apiName": "TFT_Item_Artifact_Test", "name": "Test Artifact"},
            ],
            "setData": [
                {
                    "number": 18,
                    "mutator": "TFTSet18",
                    "traits": [{"apiName": "DA_18_Elderwood", "name": "Elderwood"}],
                    "champions": [
                        {"apiName": "DA_18_Xayah", "name": "Xayah", "cost": 4, "traits": ["DA_18_Elderwood"]}
                    ],
                    "augments": ["DA_18_AugmentTest"],
                    "items": [],
                }
            ],
        }
        static_data, jobs = cc.build_compact_data(vi, en, patch="16.24")
        self.assertEqual(static_data["setNumber"], 18)
        self.assertEqual(len(static_data["champions"]), 1)
        self.assertEqual(len(static_data["augments"]), 1)
        self.assertTrue(any(j[0] == "champions" and j[1] == "DA_18_Xayah" for j in jobs))
        self.assertTrue(any(j[0] == "emblems" and j[1] == "DA_18_EmblemElderwood" for j in jobs))

        meta = um.SampleMetaProvider().build_meta(static_data)
        um.validate_meta_stats(meta, schema_path=ROOT / "data" / "schema" / "meta_stats.schema.json")
        self.assertIn("DA_18_AugmentTest", meta["augments"])
        self.assertIn("TFT_Item_Artifact_Test", meta["artifacts"])
        self.assertGreaterEqual(len(meta["comps"]), 1)


if __name__ == "__main__":
    unittest.main()
