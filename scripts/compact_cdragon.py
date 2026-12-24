#!/usr/bin/env python3
"""Rút gọn dữ liệu CommunityDragon TFT (vi_vn.json + en_us.json) và tính sẵn chữ ký icon.

Đầu ra:
1. data/tft_static.min.json (< 500 KB): tướng, tộc/hệ, mảnh đồ, Ấn, đồ ghép, Lõi nâng cấp (VI + EN).
2. data/icon_signatures.json: 64-bit dHash + 16-bin Color Histogram (center-crop bỏ viền 12%)
   cho Mảnh đồ, Ấn và Icon 2D Tướng (tileIcon) để app quét Kho Đồ & Bảng Sát Thương siêu nhẹ.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import datetime as dt
import io
import json
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

from PIL import Image

CDRAGON_BASE = "https://raw.communitydragon.org/latest"
METADATA_URL = f"{CDRAGON_BASE}/content-metadata.json"
VI_JSON_URL = f"{CDRAGON_BASE}/cdragon/tft/vi_vn.json"
EN_JSON_URL = f"{CDRAGON_BASE}/cdragon/tft/en_us.json"
GAME_ASSET_BASE = f"{CDRAGON_BASE}/game/"
USER_AGENT = "TFTCompanionDataBot/1.0 (+https://github.com/buinguyenquangthai08-gif/tft)"

CORE_COMPONENT_SUFFIXES = (
    "BFSword",
    "ChainVest",
    "GiantsBelt",
    "NeedlesslyLargeRod",
    "NegatronCloak",
    "RecurveBow",
    "SparringGloves",
    "TearOfTheGoddess",
    "Spatula",
    "FryingPan",
)

STANDARD_SET_MUTATOR_RE = re.compile(r"^TFTSet(\d+)$")
MAX_STATIC_BYTES = 500 * 1024
CENTER_CROP_MARGIN = 0.12
HIST_HUE_BINS = 12
HIST_LUMA_BINS = 4
HIST_TOTAL_BINS = HIST_HUE_BINS + HIST_LUMA_BINS


def http_get_bytes(url: str, timeout: int = 30, retries: int = 2) -> bytes:
    last_err: Exception | None = None
    for attempt in range(retries + 1):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return resp.read()
        except (urllib.error.URLError, TimeoutError, OSError) as exc:
            last_err = exc
            if attempt >= retries:
                break
    raise RuntimeError(f"GET thất bại sau {retries + 1} lần cho {url}: {last_err}")


def fetch_patch_version() -> str:
    try:
        raw = json.loads(http_get_bytes(METADATA_URL, timeout=15).decode("utf-8"))
        version = str(raw.get("version", "")).strip()
        if version:
            # VD: "16.24.8469498+branch.releases-16-24.content.release" -> "16.24"
            m = re.match(r"^(\d+\.\d+)", version)
            return m.group(1) if m else version
    except Exception as exc:
        print(f"[WARN] Không lấy được content-metadata.json: {exc}", file=sys.stderr)
    return "unknown"


def select_active_set(vi_data: dict[str, Any], en_data: dict[str, Any]) -> tuple[dict[str, Any], dict[str, Any]]:
    """Tự động chọn mùa chuẩn cao nhất trong setData (match ^TFTSet<N>$), không hardcode."""
    candidates: list[tuple[int, dict[str, Any]]] = []
    for sd in vi_data.get("setData", []):
        mutator = str(sd.get("mutator", ""))
        m = STANDARD_SET_MUTATOR_RE.match(mutator)
        if m and sd.get("champions"):
            candidates.append((int(m.group(1)), sd))

    if not candidates:
        raise ValueError("Không tìm thấy setData chuẩn khớp ^TFTSet(\\d+)$ trong vi_vn.json")

    candidates.sort(key=lambda pair: pair[0], reverse=True)
    _, vi_set = candidates[0]
    chosen_mutator = str(vi_set.get("mutator"))

    en_set = next(
        (sd for sd in en_data.get("setData", []) if str(sd.get("mutator")) == chosen_mutator),
        None,
    )
    if en_set is None:
        # Fallback theo số mùa nếu mutator EN lệch tên
        target_num = vi_set.get("number")
        en_set = next(
            (
                sd for sd in en_data.get("setData", [])
                if sd.get("number") == target_num and STANDARD_SET_MUTATOR_RE.match(str(sd.get("mutator", "")))
            ),
            vi_set,
        )
    return vi_set, en_set


def icon_url_from_tex(raw_path: str | None) -> str | None:
    if not raw_path or not isinstance(raw_path, str):
        return None
    p = raw_path.strip()
    if not p or p.startswith("{"):
        return None
    p = p.lower()
    if p.endswith(".tex") or p.endswith(".dds"):
        p = p.rsplit(".", 1)[0] + ".png"
    return GAME_ASSET_BASE + p.lstrip("/")


def compute_dhash_and_histogram(img: Image.Image, crop_margin: float = CENTER_CROP_MARGIN) -> tuple[str, list[int]]:
    """Tính 64-bit dHash (16 hex chars) + 16-bin Color Histogram (12 hue + 4 luma, tổng=255 mỗi phần).

    - Dán lên nền tối (15,23,42) trước khi tính để đồng nhất kênh alpha.
    - Center-crop bỏ viền [crop_margin] mỗi cạnh (mặc định 12%) để tránh nhiễu viền vàng/bạc/khung vật phẩm.
    """
    rgba = img.convert("RGBA")
    bg = Image.new("RGBA", rgba.size, (15, 23, 42, 255))
    composed = Image.alpha_composite(bg, rgba).convert("RGB")

    w, h = composed.size
    mx = int(w * crop_margin)
    my = int(h * crop_margin)
    if w - 2 * mx >= 8 and h - 2 * my >= 8:
        composed = composed.crop((mx, my, w - mx, h - my))

    # 1. 64-bit dHash (resize 9x8 grayscale)
    gray = composed.convert("L").resize((9, 8), Image.Resampling.BILINEAR)
    px = list(gray.get_flattened_data() if hasattr(gray, "get_flattened_data") else gray.getdata())
    bits = 0
    for row in range(8):
        base = row * 9
        for col in range(8):
            bits = (bits << 1) | (1 if px[base + col] > px[base + col + 1] else 0)
    dhash_hex = f"{bits:016x}"

    # 2. 16-bin Color Histogram (12 Hue bins weighted by saturation + 4 Luma bins)
    small = composed.resize((32, 32), Image.Resampling.BILINEAR)
    hsv = small.convert("HSV")
    hsv_px = list(hsv.get_flattened_data() if hasattr(hsv, "get_flattened_data") else hsv.getdata())
    hue_counts = [0.0] * HIST_HUE_BINS
    luma_counts = [0.0] * HIST_LUMA_BINS
    total_px = float(len(hsv_px)) or 1.0

    for h_val, s_val, v_val in hsv_px:
        if s_val >= 35 and v_val >= 30:
            hb = min(HIST_HUE_BINS - 1, int(h_val * HIST_HUE_BINS / 256))
            hue_counts[hb] += 1.0
        lb = min(HIST_LUMA_BINS - 1, int(v_val * HIST_LUMA_BINS / 256))
        luma_counts[lb] += 1.0

    hue_norm = [int(round(c * 255.0 / total_px)) for c in hue_counts]
    luma_norm = [int(round(c * 255.0 / total_px)) for c in luma_counts]
    return dhash_hex, hue_norm + luma_norm


def _index_items(data: dict[str, Any]) -> dict[str, dict[str, Any]]:
    return {
        str(it["apiName"]): it
        for it in data.get("items", [])
        if isinstance(it, dict) and it.get("apiName")
    }


def _clean_name(val: Any) -> str:
    if not isinstance(val, str):
        return ""
    return " ".join(val.split()).strip()


def _select_components(vi_items: dict[str, dict[str, Any]], set_item_ids: set[str]) -> list[str]:
    """Ưu tiên DA_Component_* (Set 18+ Unreal pipeline) nếu có, fallback TFT_Item_*."""
    da_prefix = [f"DA_Component_{s}" for s in CORE_COMPONENT_SUFFIXES if f"DA_Component_{s}" in vi_items]
    if len(da_prefix) >= 8:
        return da_prefix
    classic = [
        f"TFT_Item_{s}"
        for s in CORE_COMPONENT_SUFFIXES
        if f"TFT_Item_{s}" in vi_items and (not set_item_ids or f"TFT_Item_{s}" in set_item_ids)
    ]
    return classic


def _is_clean_emblem(api_name: str, item: dict[str, Any]) -> bool:
    low = api_name.lower()
    if "emblem" not in low:
        return False
    if low.endswith("augment") or "randomemblem" in low or "marketoffering" in low or "debug" in low:
        return False
    name = _clean_name(item.get("name"))
    return bool(name)


def _is_clean_craftable_or_artifact(api_name: str, item: dict[str, Any]) -> bool:
    low = api_name.lower()
    if any(skip in low for skip in ("debug", "blank", "marketoffering", "encounter", "radiant", "support", "augment", "emblem")):
        return False
    name = _clean_name(item.get("name"))
    if not name or name.startswith("tft_") or name == "MissingNo":
        return False
    comp = item.get("composition") or []
    is_artifact = "artifact" in low or "ornn" in low
    return len(comp) == 2 or is_artifact


def build_compact_data(
    vi_data: dict[str, Any],
    en_data: dict[str, Any],
    patch: str,
) -> tuple[dict[str, Any], list[tuple[str, str, str, str]]]:
    """Trả về (static_json, icon_jobs) với icon_jobs = [(category, api_name, name_vi, icon_url)]."""
    vi_set, en_set = select_active_set(vi_data, en_data)
    set_number = int(vi_set.get("number", 0))
    set_mutator = str(vi_set.get("mutator", ""))

    vi_items = _index_items(vi_data)
    en_items = _index_items(en_data)
    set_item_ids = {str(x) for x in vi_set.get("items", []) if isinstance(x, str)}

    en_traits_by_id = {str(t.get("apiName")): t for t in en_set.get("traits", []) if t.get("apiName")}
    en_champs_by_id = {str(c.get("apiName")): c for c in en_set.get("champions", []) if c.get("apiName")}

    icon_jobs: list[tuple[str, str, str, str]] = []

    # 1. Traits
    traits_out = []
    seen_traits: set[str] = set()
    for t in vi_set.get("traits", []):
        tid = str(t.get("apiName", ""))
        vi_name = _clean_name(t.get("name"))
        if not tid or not vi_name or tid in seen_traits:
            continue
        seen_traits.add(tid)
        en_name = _clean_name(en_traits_by_id.get(tid, {}).get("name")) or vi_name
        traits_out.append({"id": tid, "vi": vi_name, "en": en_name})
    traits_out.sort(key=lambda x: x["id"])

    # 2. Playable Champions (use tileIcon for crisp flat 2D square portrait matching TFT Mobile damage panel)
    champs_out = []
    seen_champs: set[str] = set()
    for c in vi_set.get("champions", []):
        cid = str(c.get("apiName", ""))
        vi_name = _clean_name(c.get("name"))
        cost = int(c.get("cost") or 0)
        traits = [str(tr) for tr in (c.get("traits") or []) if tr]
        if not cid or not vi_name or not traits or cost < 1 or cost > 9 or cid in seen_champs:
            continue
        seen_champs.add(cid)
        en_c = en_champs_by_id.get(cid, {})
        en_name = _clean_name(en_c.get("name")) or vi_name
        champs_out.append({
            "id": cid,
            "vi": vi_name,
            "en": en_name,
            "cost": cost,
            "traits": traits,
        })
        tile_url = icon_url_from_tex(c.get("tileIcon")) or icon_url_from_tex(c.get("squareIcon"))
        if tile_url:
            icon_jobs.append(("champions", cid, vi_name, tile_url))
    champs_out.sort(key=lambda x: (x["cost"], x["id"]))

    # 3. Core Components
    comp_ids = _select_components(vi_items, set_item_ids)
    components_out = []
    for iid in comp_ids:
        it = vi_items.get(iid)
        if not it:
            continue
        vi_name = _clean_name(it.get("name"))
        en_name = _clean_name(en_items.get(iid, {}).get("name")) or vi_name
        if not vi_name:
            continue
        components_out.append({"id": iid, "vi": vi_name, "en": en_name})
        u = icon_url_from_tex(it.get("icon"))
        if u:
            icon_jobs.append(("components", iid, vi_name, u))

    # 4. Emblems (deduplicated by name)
    emblems_out = []
    seen_emblem_names: set[str] = set()
    for iid in sorted(set_item_ids):
        it = vi_items.get(iid)
        if not it or not _is_clean_emblem(iid, it):
            continue
        vi_name = _clean_name(it.get("name"))
        if vi_name in seen_emblem_names:
            continue
        seen_emblem_names.add(vi_name)
        en_name = _clean_name(en_items.get(iid, {}).get("name")) or vi_name
        emblems_out.append({
            "id": iid,
            "vi": vi_name,
            "en": en_name,
            "comp": [str(x) for x in (it.get("composition") or [])],
        })
        u = icon_url_from_tex(it.get("icon"))
        if u:
            icon_jobs.append(("emblems", iid, vi_name, u))

    # 5. Completed items & Artifacts
    items_out = []
    seen_items: set[str] = set()
    for iid in sorted(set_item_ids):
        if iid in seen_items or iid in comp_ids:
            continue
        it = vi_items.get(iid)
        if not it or not _is_clean_craftable_or_artifact(iid, it):
            continue
        seen_items.add(iid)
        vi_name = _clean_name(it.get("name"))
        en_name = _clean_name(en_items.get(iid, {}).get("name")) or vi_name
        low = iid.lower()
        tag = "artifact" if ("artifact" in low or "ornn" in low) else "craft"
        items_out.append({
            "id": iid,
            "vi": vi_name,
            "en": en_name,
            "comp": [str(x) for x in (it.get("composition") or [])],
            "tag": tag,
        })

    # 6. Augments (resolved from setData.augments)
    augments_out = []
    seen_augs: set[str] = set()
    for aid in vi_set.get("augments", []):
        if not isinstance(aid, str) or aid in seen_augs:
            continue
        it = vi_items.get(aid)
        if not it:
            continue
        vi_name = _clean_name(it.get("name"))
        if not vi_name or vi_name.startswith("TFT_") or vi_name.startswith("DA_"):
            continue
        seen_augs.add(aid)
        en_name = _clean_name(en_items.get(aid, {}).get("name")) or vi_name
        augments_out.append({"id": aid, "vi": vi_name, "en": en_name})
    augments_out.sort(key=lambda x: x["id"])

    static_payload = {
        "schemaVersion": 1,
        "patch": patch,
        "setNumber": set_number,
        "setMutator": set_mutator,
        "generatedAt": dt.datetime.now(dt.timezone.utc).isoformat().replace("+00:00", "Z"),
        "champions": champs_out,
        "traits": traits_out,
        "components": components_out,
        "emblems": emblems_out,
        "items": items_out,
        "augments": augments_out,
    }
    return static_payload, icon_jobs


def _fetch_single_signature(job: tuple[str, str, str, str]) -> tuple[str, str, dict[str, Any]] | None:
    category, api_name, name_vi, url = job
    try:
        raw = http_get_bytes(url, timeout=15, retries=2)
        with Image.open(io.BytesIO(raw)) as img:
            dhash, hist = compute_dhash_and_histogram(img)
        return category, api_name, {"n": name_vi, "d": dhash, "h": hist}
    except Exception as exc:
        print(f"[WARN] Bỏ qua icon {category}/{api_name} ({url}): {exc}", file=sys.stderr)
        return None


def build_icon_signatures(
    icon_jobs: list[tuple[str, str, str, str]],
    patch: str,
    set_number: int,
    max_workers: int = 12,
) -> dict[str, Any]:
    buckets: dict[str, dict[str, Any]] = {
        "components": {},
        "emblems": {},
        "champions": {},
    }
    with concurrent.futures.ThreadPoolExecutor(max_workers=max_workers) as pool:
        for result in pool.map(_fetch_single_signature, icon_jobs):
            if result is None:
                continue
            category, api_name, entry = result
            buckets.setdefault(category, {})[api_name] = entry

    return {
        "schemaVersion": 1,
        "patch": patch,
        "setNumber": set_number,
        "cropMargin": CENTER_CROP_MARGIN,
        "histFormat": f"{HIST_HUE_BINS}h_{HIST_LUMA_BINS}v_u8",
        "generatedAt": dt.datetime.now(dt.timezone.utc).isoformat().replace("+00:00", "Z"),
        **buckets,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Rút gọn dữ liệu CommunityDragon TFT và tính chữ ký icon.")
    parser.add_argument("--vi-file", type=Path, help="Đường dẫn file vi_vn.json cục bộ (bỏ qua tải mạng)")
    parser.add_argument("--en-file", type=Path, help="Đường dẫn file en_us.json cục bộ (bỏ qua tải mạng)")
    parser.add_argument("--patch", type=str, default=None, help="Ghi đè phiên bản patch")
    parser.add_argument("--out-static", type=Path, default=Path("data/tft_static.min.json"))
    parser.add_argument("--out-icons", type=Path, default=Path("data/icon_signatures.json"))
    parser.add_argument("--skip-icons", action="store_true", help="Bỏ qua tải PNG tính chữ ký icon")
    parser.add_argument("--max-workers", type=int, default=12)
    args = parser.parse_args(argv)

    patch = args.patch or fetch_patch_version()
    if args.vi_file:
        vi_data = json.loads(args.vi_file.read_text(encoding="utf-8"))
    else:
        vi_data = json.loads(http_get_bytes(VI_JSON_URL, timeout=60).decode("utf-8"))

    if args.en_file:
        en_data = json.loads(args.en_file.read_text(encoding="utf-8"))
    else:
        en_data = json.loads(http_get_bytes(EN_JSON_URL, timeout=60).decode("utf-8"))

    static_payload, icon_jobs = build_compact_data(vi_data, en_data, patch=patch)
    static_bytes = json.dumps(static_payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    if len(static_bytes) >= MAX_STATIC_BYTES:
        raise RuntimeError(
            f"tft_static.min.json vượt giới hạn 500 KB: {len(static_bytes)} bytes"
        )

    args.out_static.parent.mkdir(parents=True, exist_ok=True)
    args.out_static.write_bytes(static_bytes)
    print(
        f"[OK] {args.out_static}: {len(static_bytes) / 1024:.1f} KB | "
        f"patch={patch} set={static_payload['setMutator']} | "
        f"champs={len(static_payload['champions'])} traits={len(static_payload['traits'])} "
        f"comps={len(static_payload['components'])} emblems={len(static_payload['emblems'])} "
        f"items={len(static_payload['items'])} augs={len(static_payload['augments'])}"
    )

    if not args.skip_icons:
        sig_payload = build_icon_signatures(
            icon_jobs=icon_jobs,
            patch=patch,
            set_number=static_payload["setNumber"],
            max_workers=args.max_workers,
        )
        sig_bytes = json.dumps(sig_payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        args.out_icons.parent.mkdir(parents=True, exist_ok=True)
        args.out_icons.write_bytes(sig_bytes)
        print(
            f"[OK] {args.out_icons}: {len(sig_bytes) / 1024:.1f} KB | "
            f"components={len(sig_payload['components'])} "
            f"emblems={len(sig_payload['emblems'])} "
            f"champions={len(sig_payload['champions'])}"
        )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
