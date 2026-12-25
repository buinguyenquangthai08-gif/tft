#!/usr/bin/env python3
"""Đồng bộ dữ liệu tĩnh TFT mùa mới nhất (Set 19+) thành file gọn data/tft_static.min.json.

Chiến lược đa nguồn tự động (không hardcode số mùa để tự chạy sang Mùa 20, 21...):
1. Đọc Riot Data Dragon TFT mới nhất (`/api/versions.json` -> `tft-champion.json`,
   `tft-item.json`, `tft-trait.json`, `tft-augments.json` bản `vi_VN` + `en_US`).
2. So sánh/fallback với CommunityDragon (`/latest/cdragon/tft/vi_vn.json` + `en_us.json`,
   quét toàn bộ `setData` lấy `mutator` chuẩn `^TFTSet(\\d+)$` có số mùa lớn nhất).
3. Xuất `data/tft_static.min.json` (< 320 KB, giữ FULL mô tả Lõi không cắt cụt `...`):
   - `schemaVersion` (3), `patch`, `setNumber`, `setName`, `updatedAt`
   - `traits`: id, nameVi, nameEn, breakpoints, isUnique, countsByStarLevel
   - `emblems`: 100% Ấn của mùa hiện tại
   - `champions`: toàn bộ tướng (94) kèm cost, teamSize/slotSize, traitIds, traitsVi, mana, unlockType
   - `unlockableChampions`: danh sách 32 tướng mở khóa
   - `items`: COMPONENT, CRAFTED (kèm `recipe` 2 mảnh), ARTIFACT, RADIANT
   - `augments`: toàn bộ Lõi nâng cấp (tier, descFull KHÔNG cắt cụt, tags)
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

import set19_metadata as s19  # noqa: E402

USER_AGENT = "TFTCompanionDataBot/3.1 (+https://github.com/buinguyenquangthai08-gif/tft)"

DDRAGON_VERSIONS_URL = "https://ddragon.leagueoflegends.com/api/versions.json"
DDRAGON_CDN_BASE = "https://ddragon.leagueoflegends.com/cdn"
CDRAGON_BASE = "https://raw.communitydragon.org/latest"
CDRAGON_META_URL = f"{CDRAGON_BASE}/content-metadata.json"
CDRAGON_VI_URL = f"{CDRAGON_BASE}/cdragon/tft/vi_vn.json"
CDRAGON_EN_URL = f"{CDRAGON_BASE}/cdragon/tft/en_us.json"

MAX_STATIC_BYTES = 320 * 1024
MIN_SUPPORTED_SET = 19
MIN_EXPECTED_EMBLEMS = 15

ID_SET_NUMBER_RE = re.compile(r"(?:^DA_(\d{2})_|^DA_[A-Za-z_]+?(\d{2})(?:_|$)|^TFT(\d{2})_)")
STANDARD_SET_MUTATOR_RE = re.compile(r"^TFTSet(\d+)$")
HTML_TAG_RE = re.compile(r"<[^>]+>")


def http_get_json(url: str, timeout: int = 30, retries: int = 2) -> Any:
    last_err: Exception | None = None
    for attempt in range(retries + 1):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, TimeoutError, OSError, json.JSONDecodeError) as exc:
            last_err = exc
            if attempt >= retries:
                break
    raise RuntimeError(f"GET JSON thất bại sau {retries + 1} lần cho {url}: {last_err}")


def _clean(value: Any) -> str:
    if not isinstance(value, str):
        return ""
    stripped = HTML_TAG_RE.sub("", value).replace("\xa0", " ")
    return " ".join(stripped.split()).strip()


def _strip_emblem_prefix(name_vi: str, name_en: str) -> tuple[str, str]:
    trait_vi = re.sub(r"^Ấn\s+", "", name_vi, flags=re.IGNORECASE).strip() or name_vi
    trait_en = re.sub(r"\s+Emblem$", "", name_en, flags=re.IGNORECASE).strip() or name_en
    return trait_vi, trait_en


def _extract_set_number_from_ids(ids: list[str]) -> int:
    counts: dict[int, int] = {}
    for raw_id in ids:
        m = ID_SET_NUMBER_RE.match(raw_id)
        if not m:
            continue
        num_str = next((g for g in m.groups() if g), None)
        if num_str:
            num = int(num_str)
            if 10 <= num <= 99:
                counts[num] = counts.get(num, 0) + 1
    if not counts:
        return 0
    return max(counts.items(), key=lambda kv: (kv[1], kv[0]))[0]


def _is_valid_emblem(api_name: str, name_vi: str, name_en: str) -> bool:
    if not api_name or not name_vi:
        return False
    low_id = api_name.lower()
    low_vi = name_vi.lower()
    low_en = name_en.lower()
    if "emblem" not in low_id and not low_vi.startswith("ấn ") and "emblem" not in low_en:
        return False
    if any(skip in low_id for skip in ("armory", "dummy", "augment", "consumable", "carousel", "radiant")):
        return False
    if low_id.startswith("tft") and not low_id.startswith("tft_emblem_changeme"):
        m = re.match(r"^tft(\d+)_", low_id)
        if m and int(m.group(1)) < MIN_SUPPORTED_SET:
            return False
    return True


def _categorize_item(api_name: str) -> str | None:
    if api_name.startswith("DA_Component_"):
        return "COMPONENT"
    if api_name.startswith("DA_Artifact_") or api_name == "DA_Item_Artifact_TalismanOfAscension":
        return "ARTIFACT"
    if "Emblem" in api_name:
        return None
    if "Radiant" in api_name:
        return "RADIANT"
    skip_tokens = (
        "Consumable",
        "PrismaticQuest",
        "LuckyItemChest",
        "MasterworkUpgrade",
        "Reforger",
        "ScissorSalvager",
        "Encore",
        "Charm",
        "Large",
        "UniqueItem",
        "Scroll",
        "Heavenscale19_",
    )
    if any(tok in api_name for tok in skip_tokens):
        return None
    if api_name in {"DA_TacticiansCape", "DA_TacticiansShield", "DA_TacticiansCrown"}:
        return "CRAFTED"
    if api_name.startswith("DA_") and not api_name.startswith("TFT_"):
        return "CRAFTED"
    return None


def _infer_augment_tier(api_name: str, name_en: str) -> str:
    if api_name in s19.AUGMENT_TIER_OVERRIDES:
        return s19.AUGMENT_TIER_OVERRIDES[api_name]
    low_id = api_name.lower()
    low_en = name_en.lower()
    if any(k in low_id for k in ("prismatic", "crown", "iii")):
        return "PRISMATIC"
    if any(k in low_en for k in ("prismatic", "crown", " iii")):
        return "PRISMATIC"
    if any(k in low_id for k in ("silver", "circlet", "_i", "minus")):
        if "ii" not in low_id and "iii" not in low_id:
            return "SILVER"
    if any(k in low_en for k in ("silver", "circlet")):
        return "SILVER"
    return "GOLD"


def _infer_augment_tags(api_name: str, name_en: str, desc_vi: str, traits_by_id: dict[str, dict[str, Any]]) -> list[str]:
    tags: set[str] = set()
    low_en = name_en.lower()
    low_id = api_name.lower()
    low_desc = desc_vi.lower()

    if any(k in low_id or k in low_desc for k in ("gold", "vàng", "xp", "lãi", "kinh nghiệm", "interest", "hedge", "epoch", "spoon", "levelup", "capital")):
        tags.add("ECON")
    if any(k in low_id or k in low_en for k in ("levelup", "upward", "patient", "clearmind", "cluttered", "epoch", "birthday", "spoon", "invested")):
        tags.add("LEVEL_UP")
    if any(k in low_id or k in low_desc for k in ("reroll", "đổi cửa hàng", "trade", "ticket", "pandorasbench", "buildabud", "worth", "doubletrouble")):
        tags.add("REROLL")
    if any(k in low_id or k in low_desc for k in ("ấn ", "emblem", "crown", "circlet", "crest", "traitladder", "traittree")):
        tags.add("EMBLEM")
    if any(k in low_id or k in low_desc for k in ("trang bị", "mảnh", "component", "item", "forge", "grabbag", "artifact", "tạo tác", "radiant", "ánh sáng")):
        tags.add("ITEMS")
    if any(k in low_id or k in low_desc for k in ("máu", "giáp", "sát thương", "chí mạng", "hồi máu", "tốc độ đánh", "chống chịu", "lotus", "cyber", "ascension", "glass")):
        tags.add("COMBAT")
    if "fourcing" in low_id or "ép bốn" in low_desc:
        tags.add("FOURCING")
    if "traitladder" in low_id:
        tags.add("TRAIT_LADDER")
    if "prismatictour" in low_id:
        tags.add("PRISMATIC_TOUR")
    if "duplicatordeal" in low_id:
        tags.add("NO_3_STAR")
    if "doubletrouble" in low_id:
        tags.add("DOUBLE_TROUBLE")
    if "crown" in low_id or "circlet" in low_id or "prismatictour" in low_id:
        tags.add("TRAIT")

    for tid, tinfo in traits_by_id.items():
        if tinfo.get("isUnique"):
            continue
        base_token = tid.replace("DA_", "").replace("19", "").lower()
        tname_en = tinfo["nameEn"].lower()
        tname_vi = tinfo["nameVi"].lower()
        if (len(base_token) >= 4 and base_token in low_id) or (len(tname_en) >= 3 and tname_en in low_en) or (len(tname_vi) >= 3 and tname_vi in low_desc):
            tags.add(f"TRAIT:{tid}")

    if not tags:
        tags.add("COMBAT")
    return sorted(tags)


def _resolve_trait_id(api_name: str, trait_en: str, traits_by_en: dict[str, str]) -> str:
    if api_name in s19.EMBLEM_TRAIT_MAP:
        return s19.EMBLEM_TRAIT_MAP[api_name]
    key = trait_en.lower().strip()
    return traits_by_en.get(key, "")


def build_from_ddragon(
    version: str,
    ch_vi: dict[str, Any],
    ch_en: dict[str, Any],
    it_vi: dict[str, Any],
    it_en: dict[str, Any],
    tr_vi: dict[str, Any],
    tr_en: dict[str, Any],
    au_vi: dict[str, Any] | None = None,
    au_en: dict[str, Any] | None = None,
    updated_at: str | None = None,
) -> dict[str, Any]:
    all_ids = list(ch_vi.keys()) + list(tr_vi.keys()) + list(it_vi.keys())
    set_number = _extract_set_number_from_ids(all_ids)
    patch_str = f"{s19.PATCH_LABEL} (DD {version})" if set_number == 19 else f"DD {version}"

    traits: list[dict[str, Any]] = []
    traits_by_id: dict[str, dict[str, Any]] = {}
    traits_by_en: dict[str, str] = {}
    for tid in sorted(tr_vi.keys()):
        name_vi = _clean(tr_vi[tid].get("name")) or tid
        name_en = _clean(tr_en.get(tid, {}).get("name")) or name_vi
        breakpoints, is_unique = s19.TRAIT_META.get(tid, ([2, 4], "UniqueTrait" in tid))
        counts_by_star = tid in s19.STAR_LEVEL_TRAITS
        row = {
            "id": tid,
            "nameVi": name_vi,
            "nameEn": name_en,
            "breakpoints": breakpoints,
            "isUnique": is_unique,
            "countsByStarLevel": counts_by_star,
        }
        traits.append(row)
        traits_by_id[tid] = row
        traits_by_en[name_en.lower()] = tid

    emblems: list[dict[str, Any]] = []
    seen_emblem_names: set[str] = set()
    for api_name in sorted(it_vi.keys()):
        vi_obj = it_vi.get(api_name, {})
        en_obj = it_en.get(api_name, {})
        name_vi = _clean(vi_obj.get("name"))
        name_en = _clean(en_obj.get("name")) or name_vi
        if not _is_valid_emblem(api_name, name_vi, name_en):
            continue
        trait_vi, trait_en = _strip_emblem_prefix(name_vi, name_en)
        dedupe_key = trait_vi.lower()
        if dedupe_key in seen_emblem_names:
            continue
        seen_emblem_names.add(dedupe_key)
        trait_id = _resolve_trait_id(api_name, trait_en, traits_by_en)
        if trait_id and trait_id in traits_by_id:
            trait_vi = traits_by_id[trait_id]["nameVi"]
            trait_en = traits_by_id[trait_id]["nameEn"]
        emblems.append({
            "apiName": api_name,
            "nameVi": name_vi,
            "nameEn": name_en,
            "traitId": trait_id,
            "traitNameVi": trait_vi,
            "traitNameEn": trait_en,
        })
    emblems.sort(key=lambda e: e["nameVi"].lower())

    champions: list[dict[str, Any]] = []
    unlockable_champions: list[dict[str, Any]] = []
    for api_name in sorted(ch_vi.keys()):
        vi_obj = ch_vi.get(api_name, {})
        en_obj = ch_en.get(api_name, {})
        name_vi = _clean(vi_obj.get("name"))
        name_en = _clean(en_obj.get("name")) or name_vi
        if api_name in s19.NAME_OVERRIDES:
            name_vi, name_en = s19.NAME_OVERRIDES[api_name]
        if not name_vi or "dummy" in api_name.lower() or "target" in name_en.lower():
            continue
        raw_cost = vi_obj.get("cost") if vi_obj.get("cost") is not None else vi_obj.get("tier", 1)
        try:
            cost = int(raw_cost)
        except (TypeError, ValueError):
            cost = 1
        cost = s19.COST_OVERRIDES.get(api_name, cost)
        team_size = s19.TEAM_SIZE_OVERRIDES.get(api_name, 1)
        trait_ids = list(s19.CHAMPION_TRAITS.get(api_name, []))
        traits_vi = [traits_by_id[t]["nameVi"] for t in trait_ids if t in traits_by_id]
        mana = s19.CHAMPION_MANA_HINTS.get(api_name, 0)
        unlock_type = s19.UNLOCK_TYPES.get(api_name, "OPEN")

        champ = {
            "apiName": api_name,
            "nameVi": name_vi,
            "nameEn": name_en,
            "cost": cost,
            "teamSize": team_size,
            "slotSize": team_size,
            "traitIds": trait_ids,
            "traitsVi": traits_vi,
            "mana": mana,
            "unlockType": unlock_type,
        }
        champions.append(champ)
        if unlock_type != "OPEN" or (set_number != 19 and cost >= 2):
            unlockable_champions.append({
                "apiName": api_name,
                "nameVi": name_vi,
                "nameEn": name_en,
                "cost": cost,
                "unlockType": unlock_type,
                "traitsVi": traits_vi,
            })

    if set_number == 19 and not unlockable_champions:
        unlockable_champions = [
            {
                "apiName": c["apiName"],
                "nameVi": c["nameVi"],
                "nameEn": c["nameEn"],
                "cost": c["cost"],
                "unlockType": c["unlockType"],
                "traitsVi": c["traitsVi"],
            }
            for c in champions
            if c["cost"] >= 2
        ]

    champions.sort(key=lambda c: (c["cost"], c["nameVi"].lower()))
    unlockable_champions.sort(key=lambda c: (c["cost"], c["nameVi"].lower()))

    items: list[dict[str, Any]] = []
    for api_name in sorted(it_vi.keys()):
        category = _categorize_item(api_name)
        if not category:
            continue
        name_vi = _clean(it_vi[api_name].get("name"))
        name_en = _clean(it_en.get(api_name, {}).get("name")) or name_vi
        if not name_vi:
            continue
        entry: dict[str, Any] = {
            "apiName": api_name,
            "nameVi": name_vi,
            "nameEn": name_en,
            "category": category,
        }
        if api_name in s19.COMPONENT_RECIPES:
            entry["recipe"] = list(s19.COMPONENT_RECIPES[api_name])
        items.append(entry)
    cat_order = {"COMPONENT": 0, "CRAFTED": 1, "ARTIFACT": 2, "RADIANT": 3}
    items.sort(key=lambda i: (cat_order.get(i["category"], 9), i["nameVi"].lower()))

    augments: list[dict[str, Any]] = []
    au_vi = au_vi or {}
    au_en = au_en or {}
    for api_name in sorted(au_vi.keys()):
        name_vi = _clean(au_vi[api_name].get("name"))
        name_en = _clean(au_en.get(api_name, {}).get("name")) or name_vi
        if not name_vi:
            continue
        # Giữ FULL mô tả tiếng Việt — TUYỆT ĐỐI KHÔNG cắt cụt bằng '...'
        desc_vi = _clean(au_vi[api_name].get("description"))
        tier = _infer_augment_tier(api_name, name_en)
        tags = _infer_augment_tags(api_name, name_en, desc_vi, traits_by_id)
        p_type, p_count, p_hero = s19.AUGMENT_PARAM_META.get(api_name, ("NONE", 0, ""))
        augments.append({
            "apiName": api_name,
            "nameVi": name_vi,
            "nameEn": name_en,
            "tier": tier,
            "descShort": desc_vi,
            "tags": tags,
            "paramType": p_type,
            "paramCount": p_count,
            "paramHeroId": p_hero,
        })
    augments.sort(key=lambda a: (a["tier"], a["nameVi"].lower()))

    set_name = s19.SET_NAME_FALLBACK if set_number == 19 else f"Set {set_number}"
    return {
        "schemaVersion": 3,
        "patch": patch_str,
        "setNumber": set_number,
        "setName": set_name,
        "updatedAt": updated_at or dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "traits": traits,
        "emblems": emblems,
        "champions": champions,
        "unlockableChampions": unlockable_champions,
        "items": items,
        "augments": augments,
    }


def _select_latest_set(set_data: list[dict[str, Any]]) -> tuple[int, dict[str, Any]]:
    candidates: list[tuple[int, dict[str, Any]]] = []
    for entry in set_data:
        mutator = _clean(entry.get("mutator"))
        m = STANDARD_SET_MUTATOR_RE.match(mutator)
        if m:
            candidates.append((int(m.group(1)), entry))
    if not candidates:
        raise RuntimeError("Không tìm thấy TFTSet<N> hợp lệ trong CommunityDragon setData.")
    return max(candidates, key=lambda x: x[0])


def build_from_cdragon(vi_raw: dict[str, Any], en_raw: dict[str, Any], patch_hint: str = "") -> dict[str, Any]:
    set_number, vi_set = _select_latest_set(vi_raw.get("setData", []))
    _, en_set = _select_latest_set(en_raw.get("setData", []))
    vi_items = {it.get("apiName"): it for it in vi_raw.get("items", []) if isinstance(it, dict)}
    en_items = {it.get("apiName"): it for it in en_raw.get("items", []) if isinstance(it, dict)}
    ch_vi = {ch["apiName"]: ch for ch in vi_set.get("champions", []) if ch.get("apiName")}
    ch_en = {ch["apiName"]: ch for ch in en_set.get("champions", []) if ch.get("apiName")}
    tr_vi = {tr["apiName"]: tr for tr in vi_set.get("traits", []) if tr.get("apiName")}
    tr_en = {tr["apiName"]: tr for tr in en_set.get("traits", []) if tr.get("apiName")}
    it_vi = {k: v for k, v in vi_items.items() if k}
    it_en = {k: en_items.get(k, v) for k, v in it_vi.items()}
    return build_from_ddragon(patch_hint or f"{set_number}.x", ch_vi, ch_en, it_vi, it_en, tr_vi, tr_en)


def validate_static_payload(payload: dict[str, Any]) -> None:
    set_number = int(payload.get("setNumber", 0))
    emblems = payload.get("emblems", [])
    unlockables = payload.get("unlockableChampions", [])
    if set_number < MIN_SUPPORTED_SET:
        raise ValueError(f"setNumber={set_number} < {MIN_SUPPORTED_SET} (dữ liệu mùa cũ không hợp lệ!)")
    if len(emblems) < MIN_EXPECTED_EMBLEMS:
        raise ValueError(f"Số lượng Ấn quá ít: len(emblems)={len(emblems)} < {MIN_EXPECTED_EMBLEMS}")
    if len(unlockables) < 1:
        raise ValueError("Danh sách unlockableChampions rỗng!")


def _load_local_dd_bundle(dd_dir: Path) -> dict[str, Any]:
    def load_pair(kind: str) -> tuple[dict[str, Any], dict[str, Any]]:
        obj = json.loads((dd_dir / f"dd_{kind}.json").read_text(encoding="utf-8"))
        return obj["vi"], obj["en"]

    ch_vi, ch_en = load_pair("tft-champion")
    tr_vi, tr_en = load_pair("tft-trait")
    it_vi, it_en = load_pair("tft-item")
    au_vi, au_en = load_pair("tft-augments")
    return build_from_ddragon("16.24.1", ch_vi, ch_en, it_vi, it_en, tr_vi, tr_en, au_vi, au_en)


def fetch_latest_static() -> dict[str, Any]:
    best: dict[str, Any] | None = None
    errors: list[str] = []
    try:
        versions = http_get_json(DDRAGON_VERSIONS_URL)
        latest_ver = versions[0]
        base_vi = f"{DDRAGON_CDN_BASE}/{latest_ver}/data/vi_VN"
        base_en = f"{DDRAGON_CDN_BASE}/{latest_ver}/data/en_US"
        ch_vi = http_get_json(f"{base_vi}/tft-champion.json")["data"]
        ch_en = http_get_json(f"{base_en}/tft-champion.json")["data"]
        it_vi = http_get_json(f"{base_vi}/tft-item.json")["data"]
        it_en = http_get_json(f"{base_en}/tft-item.json")["data"]
        tr_vi = http_get_json(f"{base_vi}/tft-trait.json")["data"]
        tr_en = http_get_json(f"{base_en}/tft-trait.json")["data"]
        au_vi = http_get_json(f"{base_vi}/tft-augments.json")["data"]
        au_en = http_get_json(f"{base_en}/tft-augments.json")["data"]
        best = build_from_ddragon(latest_ver, ch_vi, ch_en, it_vi, it_en, tr_vi, tr_en, au_vi, au_en)
    except Exception as exc:  # noqa: BLE001
        errors.append(f"DataDragon: {exc}")

    try:
        meta = http_get_json(CDRAGON_META_URL, timeout=15)
        patch_hint = _clean(meta.get("version", ""))
        vi_raw = http_get_json(CDRAGON_VI_URL, timeout=45)
        en_raw = http_get_json(CDRAGON_EN_URL, timeout=45)
        cd = build_from_cdragon(vi_raw, en_raw, patch_hint=patch_hint)
        if best is None or cd["setNumber"] > best["setNumber"]:
            best = cd
    except Exception as exc:  # noqa: BLE001
        errors.append(f"CDragon: {exc}")

    if best is None:
        raise RuntimeError("Không lấy được dữ liệu TFT từ nguồn nào: " + " | ".join(errors))
    return best


def main() -> int:
    parser = argparse.ArgumentParser(description="Build compact Set 19+ static JSON")
    parser.add_argument("--out", default="data/tft_static.min.json")
    parser.add_argument("--copy-asset", default="")
    parser.add_argument("--from-tmp-dd", default="")
    args = parser.parse_args()

    payload = _load_local_dd_bundle(Path(args.from_tmp_dd)) if args.from_tmp_dd else fetch_latest_static()
    validate_static_payload(payload)

    encoded = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    size = len(encoded.encode("utf-8"))
    if size > MAX_STATIC_BYTES:
        raise RuntimeError(f"tft_static.min.json quá lớn: {size} bytes > {MAX_STATIC_BYTES}")

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(encoded + "\n", encoding="utf-8")

    if args.copy_asset:
        asset_path = Path(args.copy_asset)
        asset_path.parent.mkdir(parents=True, exist_ok=True)
        asset_path.write_text(encoded + "\n", encoding="utf-8")

    print(
        f"OK: {out_path} ({size/1024:.1f} KB) | Set {payload['setNumber']} ({payload['patch']}) | "
        f"{len(payload['traits'])} traits | {len(payload['emblems'])} emblems | "
        f"{len(payload['champions'])} champs ({len(payload['unlockableChampions'])} unlockables) | "
        f"{len(payload['items'])} items | {len(payload['augments'])} augments (FULL desc)"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
