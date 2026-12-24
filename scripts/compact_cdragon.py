#!/usr/bin/env python3
"""Đồng bộ dữ liệu tĩnh TFT mùa mới nhất (Set 19+) thành 1 file siêu gọn data/tft_static.min.json.

Chiến lược đa nguồn tự động (không hardcode số mùa để tự chạy sang Mùa 20, 21...):
1. Đọc Riot Data Dragon TFT Unreal mới nhất (`/api/versions.json` -> `tft-champion.json`,
   `tft-item.json`, `tft-trait.json` bản `vi_VN` + `en_US`).
2. So sánh/fallback với CommunityDragon (`/latest/cdragon/tft/vi_vn.json` + `en_us.json`,
   quét toàn bộ `setData` lấy `mutator` chuẩn `^TFTSet(\\d+)$` có số mùa lớn nhất).
3. Luôn chọn nguồn có `setNumber` cao nhất và xuất đúng 4 nhóm thông tin gọn (< 250 KB):
   - `patch`, `setNumber`, `setName`
   - `emblems`: 100% Ấn của mùa hiện tại (`apiName`, `nameVi`, `nameEn`, `traitNameVi`, `traitNameEn`)
   - `unlockableChampions`: toàn bộ tướng 2–7 vàng để tick nhanh tướng mở khóa
   - `updatedAt`: thời điểm đồng bộ UTC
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

USER_AGENT = "TFTCompanionDataBot/2.0 (+https://github.com/buinguyenquangthai08-gif/tft)"

DDRAGON_VERSIONS_URL = "https://ddragon.leagueoflegends.com/api/versions.json"
DDRAGON_CDN_BASE = "https://ddragon.leagueoflegends.com/cdn"
CDRAGON_BASE = "https://raw.communitydragon.org/latest"
CDRAGON_META_URL = f"{CDRAGON_BASE}/content-metadata.json"
CDRAGON_VI_URL = f"{CDRAGON_BASE}/cdragon/tft/vi_vn.json"
CDRAGON_EN_URL = f"{CDRAGON_BASE}/cdragon/tft/en_us.json"

MAX_STATIC_BYTES = 250 * 1024
MIN_SUPPORTED_SET = 19
MIN_EXPECTED_EMBLEMS = 15

# Trích số mùa từ mã item/champ (VD: DA_19_Ahri, DA_Arcanist19_Emblem, TFT19_Ahri, TFTSet20)
ID_SET_NUMBER_RE = re.compile(r"(?:^DA_(\d{2})_|^DA_[A-Za-z_]+?(\d{2})(?:_|$)|^TFT(\d{2})_)")
STANDARD_SET_MUTATOR_RE = re.compile(r"^TFTSet(\d+)$")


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
    return " ".join(value.split()).strip()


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
    low = api_name.lower()
    if "emblem" not in low:
        return False
    skip_tokens = ("augment", "randomemblem", "marketoffering", "debug", "radiant", "support", "elusive")
    if any(tok in low for tok in skip_tokens):
        return False
    if name_vi.startswith("TFT_") or name_vi.startswith("DA_"):
        return False
    # Phải có tên thực sự của Ấn (tránh placeholder rỗng)
    if not name_vi.lower().startswith("ấn") and "emblem" not in name_en.lower():
        return False
    return True


def build_from_ddragon(
    version: str,
    ch_vi: dict[str, Any],
    ch_en: dict[str, Any],
    it_vi: dict[str, Any],
    it_en: dict[str, Any],
    tr_vi: dict[str, Any],
    tr_en: dict[str, Any],
) -> dict[str, Any]:
    set_number = _extract_set_number_from_ids(list(ch_vi.keys()) + list(tr_vi.keys()))

    # Tra cứu tên tộc/hệ để đối chiếu traitNameVi / traitNameEn cho từng Ấn (kể cả ID đặc biệt như TFT_Emblem_CHANGEME)
    trait_by_norm_vi: dict[str, tuple[str, str]] = {}
    trait_by_norm_en: dict[str, tuple[str, str]] = {}
    for tid, tdata in tr_vi.items():
        t_vi = _clean(tdata.get("name"))
        t_en = _clean(tr_en.get(tid, {}).get("name")) or t_vi
        if t_vi:
            trait_by_norm_vi[t_vi.lower()] = (t_vi, t_en)
        if t_en:
            trait_by_norm_en[t_en.lower()] = (t_vi, t_en)

    # Emblems (lọc bỏ trùng tên tiếng Việt, giữ ID của đúng mùa hiện tại nếu trùng)
    emblems_by_trait: dict[str, dict[str, str]] = {}
    for api_name in sorted(it_vi.keys()):
        vi_obj = it_vi[api_name]
        en_obj = it_en.get(api_name, {})
        name_vi = _clean(vi_obj.get("name"))
        name_en = _clean(en_obj.get("name")) or name_vi
        if not _is_valid_emblem(api_name, name_vi, name_en):
            continue

        guess_vi, guess_en = _strip_emblem_prefix(name_vi, name_en)
        matched = trait_by_norm_vi.get(guess_vi.lower()) or trait_by_norm_en.get(guess_en.lower())
        trait_vi, trait_en = matched if matched else (guess_vi, guess_en)

        # Kiểm tra Ấn thuộc mùa hiện tại (trùng tên tộc/hệ của mùa hoặc chứa số mùa)
        in_current_traits = matched is not None
        has_current_set_tag = str(set_number) in api_name
        if not in_current_traits and not has_current_set_tag:
            continue

        key = trait_vi.lower()
        existing = emblems_by_trait.get(key)
        entry = {
            "apiName": api_name,
            "nameVi": name_vi,
            "nameEn": name_en,
            "traitNameVi": trait_vi,
            "traitNameEn": trait_en,
        }
        if existing is None or (has_current_set_tag and str(set_number) not in existing["apiName"]):
            emblems_by_trait[key] = entry

    emblems_out = sorted(emblems_by_trait.values(), key=lambda x: x["traitNameVi"].lower())

    # Tướng 2-7 vàng để người dùng tick nhanh các tướng mở khóa đặc biệt
    champs_out: list[dict[str, Any]] = []
    seen_champ_keys: set[str] = set()
    for cid, cobj in sorted(ch_vi.items()):
        name_vi = _clean(cobj.get("name"))
        name_en = _clean(ch_en.get(cid, {}).get("name")) or name_vi
        cost = int(cobj.get("cost") or cobj.get("tier") or 0)
        if not name_vi or cost < 2 or cost > 7:
            continue
        if cid in seen_champ_keys:
            continue
        seen_champ_keys.add(cid)
        raw_traits = cobj.get("traits") or []
        traits_vi = [str(t).strip() for t in raw_traits if isinstance(t, str) and str(t).strip()]
        champs_out.append({
            "apiName": cid,
            "nameVi": name_vi,
            "nameEn": name_en,
            "cost": cost,
            "traitsVi": traits_vi,
        })
    # Phân biệt tên trùng (VD: Akali K/DA vs Akali True Damage) để dễ nhìn trên lưới chip
    counts_by_name: dict[str, int] = {}
    for ch in champs_out:
        k = ch["nameVi"].lower()
        counts_by_name[k] = counts_by_name.get(k, 0) + 1
    for ch in champs_out:
        if counts_by_name.get(ch["nameVi"].lower(), 0) > 1:
            aid_low = ch["apiName"].lower()
            if "kda" in aid_low:
                tag = "K/DA"
            elif "truedamage" in aid_low:
                tag = "True Damage"
            else:
                tag = re.sub(r"(?:^DA_|^TFT\d*_|\d+$)", "", ch["apiName"], flags=re.IGNORECASE).strip("_")
            if tag and tag.lower() not in ch["nameVi"].lower():
                ch["nameVi"] = f"{ch['nameVi']} ({tag})"
                ch["nameEn"] = f"{ch['nameEn']} ({tag})"

    champs_out.sort(key=lambda x: (-x["cost"], x["nameVi"].lower()))

    return {
        "patch": f"{set_number}.x (DD {version})",
        "setNumber": set_number,
        "setName": f"Mùa {set_number}",
        "emblems": emblems_out,
        "unlockableChampions": champs_out,
        "updatedAt": dt.datetime.now(dt.timezone.utc).isoformat().replace("+00:00", "Z"),
    }


def build_from_cdragon(vi_data: dict[str, Any], en_data: dict[str, Any], patch_hint: str) -> dict[str, Any]:
    candidates: list[tuple[int, dict[str, Any]]] = []
    for sd in vi_data.get("setData", []):
        mut = str(sd.get("mutator", ""))
        m = STANDARD_SET_MUTATOR_RE.match(mut)
        if m and sd.get("champions"):
            candidates.append((int(m.group(1)), sd))
    if not candidates:
        raise ValueError("Không tìm thấy setData chuẩn trong CommunityDragon")
    candidates.sort(key=lambda kv: kv[0], reverse=True)
    set_number, vi_set = candidates[0]
    mutator = str(vi_set.get("mutator"))
    en_set = next((sd for sd in en_data.get("setData", []) if str(sd.get("mutator")) == mutator), vi_set)

    vi_items = {str(it["apiName"]): it for it in vi_data.get("items", []) if isinstance(it, dict) and it.get("apiName")}
    en_items = {str(it["apiName"]): it for it in en_data.get("items", []) if isinstance(it, dict) and it.get("apiName")}
    en_champs = {str(c["apiName"]): c for c in en_set.get("champions", []) if c.get("apiName")}

    emblems_by_trait: dict[str, dict[str, str]] = {}
    for iid in sorted({str(x) for x in vi_set.get("items", []) if isinstance(x, str)}):
        vi_it = vi_items.get(iid)
        if not vi_it:
            continue
        name_vi = _clean(vi_it.get("name"))
        name_en = _clean(en_items.get(iid, {}).get("name")) or name_vi
        if not _is_valid_emblem(iid, name_vi, name_en):
            continue
        trait_vi, trait_en = _strip_emblem_prefix(name_vi, name_en)
        emblems_by_trait.setdefault(trait_vi.lower(), {
            "apiName": iid,
            "nameVi": name_vi,
            "nameEn": name_en,
            "traitNameVi": trait_vi,
            "traitNameEn": trait_en,
        })

    champs_out = []
    seen: set[str] = set()
    for c in vi_set.get("champions", []):
        cid = str(c.get("apiName", ""))
        name_vi = _clean(c.get("name"))
        cost = int(c.get("cost") or 0)
        traits_vi = [str(t).strip() for t in (c.get("traits") or []) if str(t).strip()]
        if not cid or not name_vi or cost < 2 or cost > 7 or not traits_vi or cid in seen:
            continue
        seen.add(cid)
        name_en = _clean(en_champs.get(cid, {}).get("name")) or name_vi
        champs_out.append({
            "apiName": cid,
            "nameVi": name_vi,
            "nameEn": name_en,
            "cost": cost,
            "traitsVi": traits_vi,
        })
    champs_out.sort(key=lambda x: (-x["cost"], x["nameVi"].lower()))

    return {
        "patch": f"{set_number}.x (CD {patch_hint})",
        "setNumber": set_number,
        "setName": f"Mùa {set_number}",
        "emblems": sorted(emblems_by_trait.values(), key=lambda x: x["traitNameVi"].lower()),
        "unlockableChampions": champs_out,
        "updatedAt": dt.datetime.now(dt.timezone.utc).isoformat().replace("+00:00", "Z"),
    }


def validate_static_payload(payload: dict[str, Any]) -> None:
    set_num = int(payload.get("setNumber") or 0)
    emblems = payload.get("emblems") or []
    champs = payload.get("unlockableChampions") or []
    if set_num < MIN_SUPPORTED_SET:
        raise ValueError(f"Sai mùa dữ liệu! setNumber={set_num} < {MIN_SUPPORTED_SET}")
    if not isinstance(emblems, list) or len(emblems) < MIN_EXPECTED_EMBLEMS:
        raise ValueError(f"Danh sách Ấn quá ít: {len(emblems)} < {MIN_EXPECTED_EMBLEMS}")
    if not isinstance(champs, list) or len(champs) < 20:
        raise ValueError(f"Danh sách tướng quá ít: {len(champs)}")
    raw_len = len(json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
    if raw_len >= MAX_STATIC_BYTES:
        raise ValueError(f"tft_static.min.json vượt 250 KB: {raw_len} bytes")


def fetch_latest_payload() -> dict[str, Any]:
    candidates: list[dict[str, Any]] = []

    # 1. Riot Data Dragon TFT Unreal (nguồn chính có Set 19+)
    try:
        versions = http_get_json(DDRAGON_VERSIONS_URL, timeout=15)
        if isinstance(versions, list) and versions:
            latest_ver = str(versions[0])
            base_vi = f"{DDRAGON_CDN_BASE}/{latest_ver}/data/vi_VN"
            base_en = f"{DDRAGON_CDN_BASE}/{latest_ver}/data/en_US"
            dd_payload = build_from_ddragon(
                version=latest_ver,
                ch_vi=http_get_json(f"{base_vi}/tft-champion.json")["data"],
                ch_en=http_get_json(f"{base_en}/tft-champion.json")["data"],
                it_vi=http_get_json(f"{base_vi}/tft-item.json")["data"],
                it_en=http_get_json(f"{base_en}/tft-item.json")["data"],
                tr_vi=http_get_json(f"{base_vi}/tft-trait.json")["data"],
                tr_en=http_get_json(f"{base_en}/tft-trait.json")["data"],
            )
            candidates.append(dd_payload)
            print(f"[INFO] DataDragon {latest_ver}: set={dd_payload['setNumber']} emblems={len(dd_payload['emblems'])} champs={len(dd_payload['unlockableChampions'])}")
    except Exception as exc:
        print(f"[WARN] Không lấy được DataDragon: {exc}", file=sys.stderr)

    # 2. CommunityDragon (dự phòng/so sánh nếu CDragon cập nhật mùa mới hơn)
    try:
        meta = http_get_json(CDRAGON_META_URL, timeout=15)
        patch_hint = str(meta.get("version", "latest")).split("+")[0]
        vi_data = http_get_json(CDRAGON_VI_URL, timeout=45)
        en_data = http_get_json(CDRAGON_EN_URL, timeout=45)
        cd_payload = build_from_cdragon(vi_data, en_data, patch_hint=patch_hint)
        candidates.append(cd_payload)
        print(f"[INFO] CommunityDragon {patch_hint}: set={cd_payload['setNumber']} emblems={len(cd_payload['emblems'])} champs={len(cd_payload['unlockableChampions'])}")
    except Exception as exc:
        print(f"[WARN] Không lấy được CommunityDragon: {exc}", file=sys.stderr)

    if not candidates:
        raise RuntimeError("Không tải được dữ liệu TFT từ cả DataDragon lẫn CommunityDragon")

    # Luôn chọn nguồn có setNumber lớn nhất (ưu tiên số Ấn nhiều hơn nếu bằng mùa)
    candidates.sort(key=lambda p: (int(p["setNumber"]), len(p["emblems"])), reverse=True)
    chosen = candidates[0]
    validate_static_payload(chosen)
    return chosen


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Đồng bộ data/tft_static.min.json cho TFT mùa mới nhất (Set 19+).")
    parser.add_argument("--out", type=Path, default=Path("data/tft_static.min.json"))
    parser.add_argument("--copy-asset", type=Path, default=None, help="Copy thêm 1 bản vào Android assets")
    args = parser.parse_args(argv)

    payload = fetch_latest_payload()
    encoded = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_bytes(encoded)
    print(
        f"[OK] {args.out}: {len(encoded) / 1024:.1f} KB | "
        f"{payload['setName']} | patch={payload['patch']} | "
        f"emblems={len(payload['emblems'])} | champs={len(payload['unlockableChampions'])}"
    )
    if args.copy_asset:
        args.copy_asset.parent.mkdir(parents=True, exist_ok=True)
        args.copy_asset.write_bytes(encoded)
        print(f"[OK] Copied asset -> {args.copy_asset}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
