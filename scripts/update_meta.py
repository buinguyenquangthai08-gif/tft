#!/usr/bin/env python3
"""Cập nhật data/meta_stats.json theo kiến trúc module (dễ cắm RIOT_API_KEY qua GitHub Secrets).

Thứ tự chọn provider:
1. Nếu có biến môi trường RIOT_API_KEY (và chọn --provider auto hoặc riot): gọi RiotApiProvider.
   (Chưa cấu hình khóa hoặc Riot API bị giới hạn -> fallback an toàn sang SampleMetaProvider).
2. SampleMetaProvider: đọc trực tiếp data/tft_static.min.json của mùa mới nhất để sinh
   bộ dữ liệu mẫu hợp schema (Tier S+/S/A/B/C, AVP, Top4%, hint, antiOverlapTags).
"""

from __future__ import annotations

import abc
import argparse
import datetime as dt
import hashlib
import json
import os
import sys
from pathlib import Path
from typing import Any

VALID_TIERS = ("S+", "S", "A", "B", "C")


class MetaProvider(abc.ABC):
    name: str

    @abc.abstractmethod
    def build_meta(self, static_data: dict[str, Any]) -> dict[str, Any]:
        raise NotImplementedError


class RiotApiProvider(MetaProvider):
    """Điểm mở rộng sẵn cho RIOT_API_KEY (GitHub Secrets) mà không cần sửa code Android.

    Khi có khóa hợp lệ và endpoint trận đấu (tft/league/v1, tft/match/v1),
    cài đặt logic gom tỷ lệ Top 4 / AVP tại đây.
    """

    name = "riot_api"

    def __init__(self, api_key: str, region: str = "vn2", routing: str = "sea") -> None:
        self.api_key = api_key
        self.region = region
        self.routing = routing

    def build_meta(self, static_data: dict[str, Any]) -> dict[str, Any]:
        raise NotImplementedError(
            "RiotApiProvider đã sẵn khung cấu hình (region=%s, routing=%s) "
            "nhưng chưa kích hoạt collector trận đấu." % (self.region, self.routing)
        )


class SampleMetaProvider(MetaProvider):
    """Sinh dữ liệu meta mẫu ổn định (deterministic) bám sát danh sách tướng/Lõi thật của mùa hiện tại."""

    name = "sample_seeded"

    def _stable_score(self, key: str) -> float:
        digest = hashlib.sha256(key.encode("utf-8")).digest()
        return int.from_bytes(digest[:4], "big") / float(0xFFFFFFFF)

    def _tier_from_avp(self, avp: float) -> str:
        if avp <= 3.90:
            return "S+"
        if avp <= 4.18:
            return "S"
        if avp <= 4.48:
            return "A"
        if avp <= 4.78:
            return "B"
        return "C"

    def _hint_for_tier(self, tier: str, trait_hint: str | None = None) -> str:
        if tier == "S+":
            return "Chốt ngay" if not trait_hint else f"Chốt ngay ({trait_hint})"
        if tier == "S":
            return "Rất mạnh" if not trait_hint else f"Hợp {trait_hint}"
        if tier == "A":
            return "Ổn định, giữ nhịp"
        if tier == "B":
            return "Tình huống"
        return "Hạn chế lấy"

    def build_meta(self, static_data: dict[str, Any]) -> dict[str, Any]:
        patch = str(static_data.get("patch", "unknown"))
        set_number = int(static_data.get("setNumber", 0) or 1)
        traits = static_data.get("traits", [])
        trait_name_by_id = {t["id"]: t["vi"] for t in traits if "id" in t and "vi" in t}
        champs = static_data.get("champions", [])
        items = static_data.get("items", [])
        augs = static_data.get("augments", [])
        emblems = static_data.get("emblems", [])

        # Augments
        augments_out: dict[str, dict[str, Any]] = {}
        anti_pool = ["excess_as", "excess_mana", "shred_dup", "burn_dup", "econ_heavy"]
        for aug in augs:
            aid = aug["id"]
            r = self._stable_score(f"{patch}:{aid}")
            avp = round(3.62 + r * 1.48, 2)
            top4 = round(max(32.0, min(72.0, 96.0 - avp * 10.2)), 1)
            pick = round(1.5 + self._stable_score(f"pick:{aid}") * 14.0, 1)
            tier = self._tier_from_avp(avp)
            low_id = aid.lower()
            matched_traits = [
                tid for tid in trait_name_by_id
                if tid.lower().split("_")[-1] in low_id
            ][:2]
            trait_label = trait_name_by_id[matched_traits[0]] if matched_traits else None
            tags = [anti_pool[int(r * 100) % len(anti_pool)]] if ("item" in low_id or "econ" in low_id or "gold" in low_id) else []
            augments_out[aid] = {
                "tier": tier,
                "avp": avp,
                "top4": top4,
                "pickRate": pick,
                "hint": self._hint_for_tier(tier, trait_label),
                "synergyTraits": matched_traits,
                "antiOverlapTags": tags,
            }

        # Artifacts
        artifacts_out: dict[str, dict[str, Any]] = {}
        high_cost_champs = [c["id"] for c in champs if int(c.get("cost", 1)) >= 3][:8]
        for it in items:
            if it.get("tag") != "artifact":
                continue
            iid = it["id"]
            r = self._stable_score(f"art:{patch}:{iid}")
            avp = round(3.75 + r * 1.25, 2)
            top4 = round(max(36.0, min(68.0, 94.0 - avp * 9.8)), 1)
            tier = self._tier_from_avp(avp)
            holders = high_cost_champs[:2] if high_cost_champs else []
            artifacts_out[iid] = {
                "tier": tier,
                "avp": avp,
                "top4": top4,
                "hint": self._hint_for_tier(tier),
                "bestHolders": holders,
            }

        # Build 6 realistic sample meta comps grouped by top traits from real static data
        champs_by_trait: dict[str, list[dict[str, Any]]] = {}
        for c in champs:
            for tid in c.get("traits", []):
                champs_by_trait.setdefault(tid, []).append(c)

        top_traits = sorted(
            champs_by_trait.items(),
            key=lambda kv: len(kv[1]),
            reverse=True,
        )[:6]

        craft_ids = [it["id"] for it in items if it.get("tag") == "craft"]
        playstyles = ["Fast 8", "Reroll Lv6", "Reroll Lv7", "Fast 9", "Standard 8", "Flex AP/AD"]
        overlap_sets = [
            ["excess_as", "shred_dup"],
            ["excess_mana", "burn_dup"],
            ["unique_item", "anti_heal_dup"],
            ["excess_ad", "shred_dup"],
            ["excess_tank", "burn_dup"],
            ["excess_mana", "crit_dup"],
        ]

        comps_out = []
        for idx, (tid, group_champs) in enumerate(top_traits):
            sorted_group = sorted(group_champs, key=lambda c: int(c.get("cost", 1)))
            core_units = [c["id"] for c in sorted_group[:6]]
            flex_units = [c["id"] for c in sorted_group[6:8]]
            tname = trait_name_by_id.get(tid, tid)
            r = self._stable_score(f"comp:{patch}:{tid}")
            avp = round(3.82 + idx * 0.14 + r * 0.12, 2)
            top4 = round(max(44.0, min(68.0, 96.0 - avp * 9.8)), 1)
            tier = self._tier_from_avp(avp)
            key_items = craft_ids[idx * 3 : idx * 3 + 3] if len(craft_ids) >= idx * 3 + 3 else craft_ids[:3]
            emb_matches = [e["id"] for e in emblems if tid.split("_")[-1].lower() in e["id"].lower()][:1]
            import re as _re
            import unicodedata as _ud
            slug = _ud.normalize("NFD", tname.lower().replace("đ", "d"))
            slug = "".join(ch for ch in slug if _ud.category(ch) != "Mn")
            slug = _re.sub(r"[^a-z0-9]+", "_", slug).strip("_") or f"trait_{idx + 1}"
            comps_out.append({
                "id": f"comp_{idx + 1}_{slug}",
                "name": f"{tname} {playstyles[idx % len(playstyles)]}",
                "tier": tier,
                "avp": avp,
                "top4": top4,
                "playstyle": playstyles[idx % len(playstyles)],
                "coreUnits": core_units,
                "flexUnits": flex_units,
                "keyItems": key_items,
                "emblemTraits": emb_matches or [tid],
                "antiOverlapTags": overlap_sets[idx % len(overlap_sets)],
                "hint": f"Ưu tiên giữ máu đầu trận, kẹp {tname}",
            })

        return {
            "schemaVersion": 1,
            "patch": patch,
            "setNumber": set_number,
            "source": self.name,
            "updatedAt": dt.datetime.now(dt.timezone.utc).isoformat().replace("+00:00", "Z"),
            "isSampleData": True,
            "augments": augments_out,
            "artifacts": artifacts_out,
            "comps": comps_out,
        }


def validate_meta_stats(payload: dict[str, Any], schema_path: Path | None = None) -> None:
    """Kiểm tra schema bằng jsonschema (nếu có) và luôn chạy kiểm tra stdlib chặt chẽ."""
    required = ("schemaVersion", "patch", "setNumber", "source", "updatedAt", "isSampleData", "augments", "artifacts", "comps")
    for field in required:
        if field not in payload:
            raise ValueError(f"Thiếu trường bắt buộc: {field}")

    if not isinstance(payload["schemaVersion"], int) or payload["schemaVersion"] < 1:
        raise ValueError("schemaVersion phải >= 1")
    if not isinstance(payload["setNumber"], int) or payload["setNumber"] < 1:
        raise ValueError("setNumber phải >= 1")
    if not isinstance(payload["augments"], dict):
        raise ValueError("augments phải là object")
    if not isinstance(payload["artifacts"], dict):
        raise ValueError("artifacts phải là object")
    if not isinstance(payload["comps"], list):
        raise ValueError("comps phải là array")

    for aid, st in payload["augments"].items():
        _check_stat_entry(f"augments.{aid}", st)
    for iid, st in payload["artifacts"].items():
        _check_stat_entry(f"artifacts.{iid}", st)
    for idx, comp in enumerate(payload["comps"]):
        if comp.get("tier") not in VALID_TIERS:
            raise ValueError(f"comps[{idx}].tier không hợp lệ: {comp.get('tier')}")
        if not (1.0 <= float(comp.get("avp", 0)) <= 8.0):
            raise ValueError(f"comps[{idx}].avp ngoài [1..8]")
        if not (0.0 <= float(comp.get("top4", -1)) <= 100.0):
            raise ValueError(f"comps[{idx}].top4 ngoài [0..100]")
        if not comp.get("coreUnits"):
            raise ValueError(f"comps[{idx}].coreUnits rỗng")
        if not isinstance(comp.get("antiOverlapTags"), list):
            raise ValueError(f"comps[{idx}].antiOverlapTags phải là list")

    if schema_path and schema_path.exists():
        try:
            import jsonschema  # type: ignore

            schema = json.loads(schema_path.read_text(encoding="utf-8"))
            jsonschema.validate(instance=payload, schema=schema)
        except ModuleNotFoundError:
            pass


def _check_stat_entry(label: str, entry: dict[str, Any]) -> None:
    if entry.get("tier") not in VALID_TIERS:
        raise ValueError(f"{label}.tier không hợp lệ: {entry.get('tier')}")
    avp = float(entry.get("avp", 0))
    top4 = float(entry.get("top4", -1))
    if not (1.0 <= avp <= 8.0):
        raise ValueError(f"{label}.avp ngoài [1.0..8.0]: {avp}")
    if not (0.0 <= top4 <= 100.0):
        raise ValueError(f"{label}.top4 ngoài [0..100]: {top4}")
    if not isinstance(entry.get("hint"), str):
        raise ValueError(f"{label}.hint phải là chuỗi")


def select_provider(provider_name: str) -> MetaProvider:
    api_key = os.environ.get("RIOT_API_KEY", "").strip()
    if provider_name == "riot":
        if not api_key:
            raise RuntimeError("Thiếu biến môi trường RIOT_API_KEY")
        return RiotApiProvider(api_key=api_key)
    if provider_name == "auto" and api_key:
        return RiotApiProvider(api_key=api_key)
    return SampleMetaProvider()


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Cập nhật data/meta_stats.json theo schema chuẩn.")
    parser.add_argument("--static", type=Path, default=Path("data/tft_static.min.json"))
    parser.add_argument("--schema", type=Path, default=Path("data/schema/meta_stats.schema.json"))
    parser.add_argument("--out", type=Path, default=Path("data/meta_stats.json"))
    parser.add_argument("--provider", choices=("auto", "sample", "riot"), default="auto")
    args = parser.parse_args(argv)

    static_data = json.loads(args.static.read_text(encoding="utf-8"))
    provider = select_provider(args.provider)
    try:
        payload = provider.build_meta(static_data)
    except NotImplementedError as exc:
        if args.provider == "auto":
            print(f"[INFO] {exc} -> fallback sang SampleMetaProvider", file=sys.stderr)
            payload = SampleMetaProvider().build_meta(static_data)
        else:
            raise

    validate_meta_stats(payload, schema_path=args.schema)
    encoded = json.dumps(payload, ensure_ascii=False, indent=2).encode("utf-8")
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_bytes(encoded + b"\n")
    print(
        f"[OK] {args.out}: {len(encoded) / 1024:.1f} KB | source={payload['source']} "
        f"patch={payload['patch']} augs={len(payload['augments'])} "
        f"artifacts={len(payload['artifacts'])} comps={len(payload['comps'])}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
