use std::collections::{BTreeMap, HashSet};
use std::time::Instant;

use crate::craft_solver::solve_crafts;
use crate::json::{push_json_str, push_str_array};
use crate::max_trait_solver::{solve_smeech_unlock_board, solve_trait_ladder};
use crate::model::*;
use crate::trait_math::{active_breakpoint, calculate_traits_idx, next_breakpoint};

const ROLE_ORDER: &[(&str, u8)] = &[("TANK", 0), ("FIGHTER", 1), ("SUPPORT", 2), ("CARRY", 3)];
const TANK_EMBLEMS: &[&str] = &["DA_Juggernaut19", "DA_Bodyguard19", "DA_Frontman19", "DA_OceanSong19"];
const OFFENSIVE_EMBLEMS: &[&str] = &[
    "DA_Mosher19",
    "DA_Swiftstriker19",
    "DA_Arcanist19",
    "DA_Hitmaker19",
    "DA_Trickshot19",
    "DA_Renegade19",
    "DA_DemonVision19",
    "DA_TrueDamage19",
];

fn role_rank(r: &str) -> u8 {
    for &(k, v) in ROLE_ORDER {
        if k == r {
            return v;
        }
    }
    4
}

fn parse_stage_num(stage: &str) -> i32 {
    stage
        .split('-')
        .next()
        .and_then(|s| s.parse::<i32>().ok())
        .unwrap_or(2)
}

#[derive(Debug, Clone)]
pub struct EffectiveParams {
    pub emblems: Vec<EmblemEntry>,
    pub emblem_counts: [u8; MAX_TRAITS],
    pub owned_champs: BTreeMap<String, u8>,
    pub item_counts: BTreeMap<String, u8>,
    pub free_3star_champs: HashSet<String>,
    pub hero_augment_champs: HashSet<String>,
    pub prismatic_tour_traits: HashSet<String>,
    pub picked_5cost_champs: HashSet<String>,
    pub we_stick_together_as: bool,
    pub chosen_ladder_branch: Option<TraitLadderBranch>,
    pub hints_vi: Vec<String>,
    pub augment_tags: HashSet<String>,
    pub has_trait_ladder: bool,
    pub has_no_3star: bool,
}

fn expand_effective_params(state: &GameState, brain: &StaticBrain) -> EffectiveParams {
    let mut emblems = state.emblems.clone();
    let mut owned_champs = state.owned_champs.clone();
    let mut item_counts = state.item_counts.clone();
    let mut free_3star_champs = HashSet::new();
    let mut hero_augment_champs = HashSet::new();
    let mut prismatic_tour_traits = HashSet::new();
    let mut picked_5cost_champs = HashSet::new();
    let mut hints_vi = Vec::new();
    let mut augment_tags = HashSet::new();
    let mut we_stick_together_as = false;
    let mut chosen_ladder_branch = state.trait_ladder_branch;
    let mut has_trait_ladder = state.has_trait_ladder();

    let add_emblem = |embs: &mut Vec<EmblemEntry>, tid: &str| {
        if tid.is_empty() {
            return;
        }
        if let Some(e) = embs.iter_mut().find(|x| x.trait_id == tid && x.kind == EmblemKind::Loose) {
            e.count = e.count.saturating_add(1);
        } else {
            embs.push(EmblemEntry {
                trait_id: tid.to_string(),
                kind: EmblemKind::Loose,
                count: 1,
            });
        }
    };

    for sel in &state.augment_selections {
        let Some(aug) = brain.augment(&sel.api_name) else {
            continue;
        };
        for t in &aug.tags {
            augment_tags.insert(t.clone());
        }
        if let Some(r) = brain.aug_rating_by_id.get(&sel.api_name) {
            for t in &r.synergy_tags {
                augment_tags.insert(t.clone());
            }
        }

        match aug.param_type.as_str() {
            "PICK_CHAMPION_1COST" => {
                if !sel.param_champ_id.is_empty() {
                    free_3star_champs.insert(sel.param_champ_id.clone());
                    let cur = owned_champs.get(&sel.param_champ_id).copied().unwrap_or(0);
                    if cur < 3 {
                        owned_champs.insert(sel.param_champ_id.clone(), 3);
                    }
                    let cname = brain
                        .champ(&sel.param_champ_id)
                        .map(|c| c.name_vi.as_str())
                        .unwrap_or(&sel.param_champ_id);
                    if sel.param_champ_id == ZIGGS_ID {
                        hints_vi.push(
                            "⚡ Chờ Đợi Xứng Đáng (Ziggs): Mở khóa MIỄN PHÍ Kobuko ngay vòng 2-2/2-3 (Ziggs 2★ + 1 đồ)! Ưu tiên bài có Ziggs 3★/4★.".to_string(),
                        );
                    } else {
                        hints_vi.push(format!(
                            "⚡ {} ({}): Đánh dấu hướng tới 3★/4★ miễn phí — ưu tiên đội hình xoay quanh {} làm Carry/Tank chính!",
                            aug.name_vi, cname, cname
                        ));
                    }
                }
            }
            "PICK_CHAMPION_2COST" => {
                if !sel.param_champ_id.is_empty() {
                    free_3star_champs.insert(sel.param_champ_id.clone());
                    let cur = owned_champs.get(&sel.param_champ_id).copied().unwrap_or(0);
                    if cur < 3 {
                        owned_champs.insert(sel.param_champ_id.clone(), 3);
                    }
                    let cname = brain
                        .champ(&sel.param_champ_id)
                        .map(|c| c.name_vi.as_str())
                        .unwrap_or(&sel.param_champ_id);
                    if sel.param_champ_id == ANNIE_ID {
                        hints_vi.push(
                            "⚡ Chờ Đợi Xứng Đáng II (Annie): Tự động mở khóa MIỄN PHÍ Tibbers sớm! Đẩy bài Annie + Tibbers lên Top.".to_string(),
                        );
                    } else {
                        hints_vi.push(format!(
                            "⚡ {} ({}): Đánh dấu tướng 2 vàng 3★/4★ miễn phí — ưu tiên bài tận dụng {}!",
                            aug.name_vi, cname, cname
                        ));
                    }
                }
            }
            "PICK_CHAMPION_AND_EMBLEM" => {
                if !sel.param_champ_id.is_empty() {
                    free_3star_champs.insert(sel.param_champ_id.clone());
                    let cur = owned_champs.get(&sel.param_champ_id).copied().unwrap_or(0);
                    if cur < 3 {
                        owned_champs.insert(sel.param_champ_id.clone(), 3);
                    }
                    let cname = brain
                        .champ(&sel.param_champ_id)
                        .map(|c| c.name_vi.as_str())
                        .unwrap_or(&sel.param_champ_id);
                    hints_vi.push(format!(
                        "⭐ {}: Đã cộng {} (3★ miễn phí) & Ấn đi kèm vào bộ giải.",
                        aug.name_vi, cname
                    ));
                }
                for emb in &sel.param_emblems {
                    add_emblem(&mut emblems, emb);
                }
            }
            "TRAIT_LADDER" => {
                has_trait_ladder = true;
                augment_tags.insert("TRAIT_LADDER".to_string());
                for emb in &sel.param_emblems {
                    add_emblem(&mut emblems, emb);
                }
                if sel.trait_ladder_branch.is_some() {
                    chosen_ladder_branch = sel.trait_ladder_branch;
                }
                if (10..=12).contains(&sel.trait_ladder_rung) {
                    hints_vi.push(
                        "⛔ Cảnh báo Thứ Hạng Tộc Hệ: Mốc 10–12 KHÔNG CÓ QUÀ — bắt buộc đẩy thẳng 13 hệ (hoặc dừng chốt mốc 9 xoay Exodia)!".to_string(),
                    );
                }
            }
            "PICK_EMBLEMS" => {
                for emb in &sel.param_emblems {
                    add_emblem(&mut emblems, emb);
                }
                if sel.api_name == WE_STICK_TOGETHER_ID {
                    we_stick_together_as = true;
                    hints_vi.push(
                        "⚡ Kề Vai Sát Cánh (We Stick Together): Tộc nhận thêm +25% Tốc Đánh → hạ ưu tiên Cuồng Đao, ưu tiên đồ Chí Mạng / KĐST!".to_string(),
                    );
                }
            }
            "HERO_AUGMENT" => {
                let hid = if !aug.param_hero_id.is_empty() {
                    &aug.param_hero_id
                } else {
                    &sel.param_champ_id
                };
                if !hid.is_empty() {
                    hero_augment_champs.insert(hid.clone());
                    free_3star_champs.insert(hid.clone());
                    let cur = owned_champs.get(hid).copied().unwrap_or(0);
                    if cur < 2 {
                        owned_champs.insert(hid.clone(), 2);
                    }
                    let cname = brain.champ(hid).map(|c| c.name_vi.as_str()).unwrap_or(hid);
                    hints_vi.push(format!(
                        "🦸 Hero Augment ({}): Đã khóa đội hình Carry {} và GHI ĐÈ bảng đồ từ Tank sang đồ sát thương Carry!",
                        cname, cname
                    ));
                }
            }
            "PRISMATIC_TOUR_QUEST" => {
                for q in &brain.prismatic_quests {
                    if sel.api_name.starts_with(&q.augment_prefix) {
                        prismatic_tour_traits.insert(q.trait_id.clone());
                        hints_vi.push(format!("🌈 {}: {}", q.name_vi, q.requirements_vi));
                        break;
                    }
                }
            }
            "PICK_ARTIFACT" => {
                if !sel.param_artifact_id.is_empty() {
                    let cur = item_counts.get(&sel.param_artifact_id).copied().unwrap_or(0);
                    item_counts.insert(sel.param_artifact_id.clone(), cur.saturating_add(1).min(9));
                    let iname = brain
                        .item(&sel.param_artifact_id)
                        .map(|i| i.name_vi.as_str())
                        .unwrap_or(&sel.param_artifact_id);
                    hints_vi.push(format!("🏺 Đã tự đưa Tạo Tác [{}] vào kho đồ.", iname));
                }
            }
            "PICK_5COST_PAIR" => {
                for cid in [&sel.param_champ_id, &sel.param_champ2_id] {
                    if !cid.is_empty() {
                        picked_5cost_champs.insert(cid.clone());
                        owned_champs.entry(cid.clone()).or_insert(1);
                    }
                }
            }
            _ => {}
        }
    }

    let mut emblem_counts = [0u8; MAX_TRAITS];
    for e in &emblems {
        if let Some(&ti) = brain.trait_idx_by_id.get(&e.trait_id) {
            emblem_counts[ti] = emblem_counts[ti].saturating_add(e.count);
        }
    }

    EffectiveParams {
        emblems,
        emblem_counts,
        owned_champs,
        item_counts,
        free_3star_champs,
        hero_augment_champs,
        prismatic_tour_traits,
        picked_5cost_champs,
        we_stick_together_as,
        chosen_ladder_branch,
        hints_vi,
        augment_tags,
        has_trait_ladder,
        has_no_3star: state.has_no_3star(),
    }
}

fn is_emblem_awkward(trait_id: &str, count: u8, bps: &[u8]) -> bool {
    if count == 0 || bps.is_empty() {
        return false;
    }
    let active_bp = active_breakpoint(bps, count);
    if active_bp == 0 {
        return true;
    }
    trait_id == HEARTSTEEL_ID && count == 2 && bps.contains(&3)
}

fn guess_role(ch: &ChampionDef) -> &'static str {
    if ch.is_tank_like {
        "TANK"
    } else if ch.is_ap_like {
        "CARRY"
    } else if ch.cost >= 4 {
        "FIGHTER"
    } else {
        "SUPPORT"
    }
}

fn pick_optimal_holder<'a>(
    trait_id: &str,
    working: &[(usize, String, i32, bool, String)],
    used: &HashSet<usize>,
    brain: &'a StaticBrain,
) -> Option<&'a ChampionDef> {
    let mut best: Option<(&ChampionDef, i32)> = None;
    let is_tank_emb = TANK_EMBLEMS.contains(&trait_id);
    let is_off_emb = OFFENSIVE_EMBLEMS.contains(&trait_id);
    for (ci, role, _, _, _) in working {
        let ch = &brain.champs[*ci];
        if ch.trait_ids.iter().any(|t| t == trait_id) || used.contains(ci) {
            continue;
        }
        let mut sc = ch.cost as i32 * 2;
        if is_tank_emb && (role == "TANK" || role == "FIGHTER") {
            sc += 18;
        }
        if is_off_emb && (role == "CARRY" || role == "FIGHTER") {
            sc += 18;
        }
        if trait_id == HEARTSTEEL_ID && (role == "SUPPORT" || role == "TANK") {
            sc += 12;
        }
        if trait_id == JAZZ_ID && role == "SUPPORT" {
            sc += 10;
        }
        if ch.cost >= 5 {
            sc += 4;
        }
        if best.map_or(true, |(_, bs)| sc > bs) {
            best = Some((ch, sc));
        }
    }
    if best.is_none() {
        for (ci, _, _, _, _) in working {
            let ch = &brain.champs[*ci];
            if !ch.trait_ids.iter().any(|t| t == trait_id) {
                return Some(ch);
            }
        }
    }
    best.map(|(ch, _)| ch)
}

fn find_best_swap_for_trait(
    broken_ti: usize,
    working: &[(usize, String, i32, bool, String)],
    emblem_counts: &[u8; MAX_TRAITS],
    state: &GameState,
    comp: &CompSpec,
    brain: &StaticBrain,
) -> Option<(usize, usize)> {
    let mut cur_ids = [0usize; 12];
    let n = working.len().min(12);
    let mut cur_lo = 0u64;
    let mut cur_hi = 0u64;
    for i in 0..n {
        let ci = working[i].0;
        cur_ids[i] = ci;
        if ci < 64 { cur_lo |= 1u64 << ci; } else { cur_hi |= 1u64 << (ci - 64); }
    }
    let cur_sum = calculate_traits_idx(&cur_ids[..n], emblem_counts, brain, None, false, None);
    let broken_t = &brain.traits[broken_ti];
    let cur_bp = active_breakpoint(&broken_t.breakpoints, cur_sum.counts[broken_ti]);

    let mut core_ti = [255usize; 8];
    let mut core_n = 0usize;
    for ct in &comp.core_traits {
        if core_n < 8 {
            if let Some(&cti) = brain.trait_idx_by_id.get(ct) {
                core_ti[core_n] = cti;
                core_n += 1;
            }
        }
    }

    let mut swappable_slots = [0usize; 12];
    let mut sw_n = 0usize;
    for i in 0..n {
        if working[i].3 || working[i].2 <= 6 {
            swappable_slots[sw_n] = i;
            sw_n += 1;
        }
    }
    swappable_slots[..sw_n].sort_unstable_by_key(|&i| (!working[i].3, working[i].2));

    let mut cands = [0usize; 32];
    let mut cand_n = 0usize;
    let broken_bit = 1u64 << broken_ti;
    for cand in &brain.champs {
        if (cand.all_trait_mask & broken_bit) == 0 {
            continue;
        }
        let in_cur = if cand.idx < 64 { (cur_lo & (1u64 << cand.idx)) != 0 } else { (cur_hi & (1u64 << (cand.idx - 64))) != 0 };
        if in_cur {
            continue;
        }
        if cand.unlock_type == UnlockType::EarlyStack && !state.unlocked_champs.contains(&cand.api_name) {
            continue;
        }
        if StaticBrain::is_mutually_excluded(&state.unlocked_champs, &cand.api_name) {
            continue;
        }
        if cand_n < 32 {
            cands[cand_n] = cand.idx;
            cand_n += 1;
        }
    }
    if cand_n == 0 || sw_n == 0 {
        return None;
    }

    let mut best: Option<(usize, usize, i32)> = None;
    let mut temp_ids = cur_ids;

    for &slot_idx in &swappable_slots[..sw_n] {
        let old_slot_sz = brain.champs[cur_ids[slot_idx]].slot_size;
        let orig_ci = temp_ids[slot_idx];
        let swap_pen = if working[slot_idx].3 { 0 } else { 15 };

        for &cand_idx in &cands[..cand_n] {
            let cand = &brain.champs[cand_idx];
            if cand.slot_size != old_slot_sz {
                continue;
            }
            temp_ids[slot_idx] = cand_idx;
            let new_sum = calculate_traits_idx(&temp_ids[..n], emblem_counts, brain, None, false, None);
            let new_bp = active_breakpoint(&broken_t.breakpoints, new_sum.counts[broken_ti]);
            if new_bp <= cur_bp {
                continue;
            }

            let mut core_kept = 0i32;
            for k in 0..core_n {
                let cti = core_ti[k];
                if active_breakpoint(&brain.traits[cti].breakpoints, new_sum.counts[cti]) > 0 {
                    core_kept += 12;
                }
            }
            let unlock_pen = if cand.unlock_type == UnlockType::Instant1Round
                && !state.unlocked_champs.contains(&cand.api_name)
            {
                -4
            } else {
                0
            };
            let score = (new_sum.active_regular_count() as i32) * 10
                + cand.cost as i32 * 3
                + core_kept
                + unlock_pen
                - swap_pen;

            if best.map_or(true, |(_, _, bs)| score > bs) {
                best = Some((slot_idx, cand_idx, score));
            }
        }
        temp_ids[slot_idx] = orig_ci;
    }
    best.map(|(s, c, _)| (s, c))
}

fn audit_comp(
    comp_idx: usize,
    state: &GameState,
    eff: &EffectiveParams,
    brain: &StaticBrain,
    include_dynamic_unlock: bool,
) -> SolvedComp {
    let comp = &brain.comps[comp_idx];
    let mut working: Vec<(usize, String, i32, bool, String)> = Vec::new();
    for m in &comp.final_board {
        if let Some(&ci) = brain.champ_idx_by_id.get(&m.api_name) {
            working.push((ci, m.role.clone(), m.priority, m.swappable, String::new()));
        }
    }

    let target_slots = comp.target_level.saturating_add(if state.extra_slot { 1 } else { 0 });
    let used_slots_fn = |w: &[(usize, String, i32, bool, String)]| -> u8 {
        w.iter().map(|x| brain.champs[x.0].slot_size).sum()
    };

    // Layer 3: Slot check (adds flexible units if extraSlot or short board)
    while used_slots_fn(&working) < target_slots {
        let cur_ids: Vec<usize> = working.iter().map(|w| w.0).collect();
        let cur_sum = calculate_traits_idx(&cur_ids, &eff.emblem_counts, brain, None, false, None);
        let used_set: HashSet<usize> = cur_ids.iter().copied().collect();
        let rem = target_slots - used_slots_fn(&working);

        let mut best_cand: Option<(usize, i32)> = None;
        for ch in &brain.champs {
            if used_set.contains(&ch.idx) || ch.slot_size > rem {
                continue;
            }
            if ch.unlock_type == UnlockType::EarlyStack && !state.unlocked_champs.contains(&ch.api_name) {
                continue;
            }
            if StaticBrain::is_mutually_excluded(&state.unlocked_champs, &ch.api_name) {
                continue;
            }
            let mut sc = ch.cost as i32 * 4;
            for &ti in &ch.trait_indices {
                let c = cur_sum.counts[ti];
                if eff.emblem_counts[ti] > 0 {
                    sc += 10;
                }
                if let Some(next_bp) = next_breakpoint(&brain.traits[ti].breakpoints, c) {
                    if next_bp == c + 1 {
                        sc += 16;
                    }
                }
            }
            if ch.unlock_type == UnlockType::Instant1Round && !state.unlocked_champs.contains(&ch.api_name) {
                sc -= 6;
            }
            if best_cand.map_or(true, |(_, bs)| sc > bs) {
                best_cand = Some((ch.idx, sc));
            }
        }
        let Some((bi, _)) = best_cand else { break };
        working.push((
            bi,
            guess_role(&brain.champs[bi]).to_string(),
            5,
            true,
            "EXTRA_SLOT".to_string(),
        ));
    }

    // Layer 4: Zero-Dead-Emblem Dynamic Swapper
    let mut swap_messages = Vec::new();
    let mut swapped_traits: HashSet<String> = HashSet::new();
    if eff.emblem_counts.iter().any(|&c| c > 0) {
        for _pass in 0..4 {
            let cur_ids: Vec<usize> = working.iter().map(|w| w.0).collect();
            let cur_sum = calculate_traits_idx(&cur_ids, &eff.emblem_counts, brain, None, false, None);
            let mut broken = Vec::new();
            for t in &brain.traits {
                if eff.emblem_counts[t.idx] > 0
                    && is_emblem_awkward(&t.id, cur_sum.counts[t.idx], &t.breakpoints)
                {
                    broken.push(t.idx);
                }
            }
            if broken.is_empty() {
                break;
            }
            let mut improved = false;
            for bi in broken {
                if let Some((slot_idx, cand_idx)) =
                    find_best_swap_for_trait(bi, &working, &eff.emblem_counts, state, comp, brain)
                {
                    let old_name = brain.champs[working[slot_idx].0].name_vi.clone();
                    let new_ch = &brain.champs[cand_idx];
                    let t_id = brain.traits[bi].id.clone();
                    let t_vi = brain.traits[bi].name_vi.clone();
                    working[slot_idx].0 = cand_idx;
                    working[slot_idx].2 = (new_ch.cost as i32 + 2).max(6);
                    working[slot_idx].3 = false;
                    working[slot_idx].4 = t_id.clone();
                    swapped_traits.insert(t_id);
                    swap_messages.push(format!(
                        "🔧 Đã tự tối ưu: thay {} → {} để ăn trọn Ấn {} (0 Ấn chết).",
                        old_name, new_ch.name_vi, t_vi
                    ));
                    improved = true;
                    break;
                }
            }
            if !improved {
                break;
            }
        }
    }

    // Build star array for owned champs (includes free 3★ from Worth the Wait!)
    let mut stars_by_idx = vec![0u8; brain.champs.len()];
    for (cid, &st) in &eff.owned_champs {
        if let Some(&ci) = brain.champ_idx_by_id.get(cid) {
            stars_by_idx[ci] = st;
        }
    }
    let sona_extra_idx = brain.trait_idx_by_id.get(&state.sona_extra_trait_id).copied();
    let final_ids_idx: Vec<usize> = working.iter().map(|w| w.0).collect();

    // Layer 5: Exact Trait Math Verification
    let trait_sum = calculate_traits_idx(
        &final_ids_idx,
        &eff.emblem_counts,
        brain,
        Some(&stars_by_idx),
        false,
        sona_extra_idx,
    );
    let mut regular_traits = Vec::new();
    let mut unique_traits = Vec::new();
    for t in &brain.traits {
        let count = trait_sum.counts[t.idx];
        if count == 0 {
            continue;
        }
        let status = TraitStatus {
            trait_id: t.id.clone(),
            name_vi: t.name_vi.clone(),
            is_unique: t.is_unique,
            counts_by_star_level: t.counts_by_star_level,
            count,
            active_bp: active_breakpoint(&t.breakpoints, count),
            next_bp: next_breakpoint(&t.breakpoints, count),
        };
        if t.is_unique {
            unique_traits.push(status);
        } else {
            regular_traits.push(status);
        }
    }
    regular_traits.sort_by(|a, b| {
        (b.active_bp > 0)
            .cmp(&(a.active_bp > 0))
            .then_with(|| b.active_bp.cmp(&a.active_bp))
            .then_with(|| b.count.cmp(&a.count))
            .then_with(|| a.name_vi.cmp(&b.name_vi))
    });
    unique_traits.sort_by(|a, b| a.name_vi.cmp(&b.name_vi));

    // Per-emblem audit & loose holders
    let mut emblem_audits = Vec::new();
    let mut loose_assignments = Vec::new();
    let mut active_emb = 0u32;
    let mut skipped_emb = 0u32;
    let mut used_holders: HashSet<usize> = HashSet::new();

    for emb in &eff.emblems {
        if emb.count == 0 {
            continue;
        }
        let Some(&ti) = brain.trait_idx_by_id.get(&emb.trait_id) else {
            continue;
        };
        let tdef = &brain.traits[ti];
        let total = trait_sum.counts[ti];
        let abp = active_breakpoint(&tdef.breakpoints, total);
        let nbp = next_breakpoint(&tdef.breakpoints, total);
        let awkward = is_emblem_awkward(&tdef.id, total, &tdef.breakpoints);
        let holder_name = if emb.kind == EmblemKind::Loose {
            pick_optimal_holder(&tdef.id, &working, &used_holders, brain)
                .map(|c| {
                    used_holders.insert(c.idx);
                    c.name_vi.clone()
                })
                .unwrap_or_default()
        } else {
            String::new()
        };

        let status = if awkward {
            skipped_emb += emb.count as u32;
            "SKIPPED_WITH_REASON"
        } else if swapped_traits.contains(&tdef.id) {
            active_emb += emb.count as u32;
            "SWAPPED_TO_FIT"
        } else {
            active_emb += emb.count as u32;
            "ACTIVE_OK"
        };

        let reason = if awkward {
            format!(
                "⚠️ Chủ động bỏ Ấn {}: giữ khung gốc mạnh hơn (hiện {}/{}, thiếu mảnh cầu nối không khóa).",
                tdef.name_vi,
                total,
                nbp.unwrap_or(total)
            )
        } else if emb.kind == EmblemKind::Loose && !holder_name.is_empty() {
            let line = format!("Ấn {} [Rời] → lắp {} (kích {}/{})", tdef.name_vi, holder_name, total, abp);
            loose_assignments.push(line.clone());
            line
        } else {
            format!("✅ Ấn {} [Đá] → kích mốc {} ({}/{})", tdef.name_vi, abp, total, abp)
        };

        emblem_audits.push(EmblemAuditEntry {
            trait_id: tdef.id.clone(),
            trait_name_vi: tdef.name_vi.clone(),
            kind: emb.kind,
            count: emb.count,
            total_with_board: total,
            active_bp: abp,
            next_bp: nbp,
            status,
            holder_name_vi: holder_name,
            reason_vi: reason,
        });
    }

    // Sort final board Tank -> Fighter -> Support -> Carry
    working.sort_by(|a, b| {
        role_rank(&a.1)
            .cmp(&role_rank(&b.1))
            .then_with(|| b.2.cmp(&a.2))
            .then_with(|| brain.champs[b.0].cost.cmp(&brain.champs[a.0].cost))
    });

    // Layer 1: Strict Unlock Whitelist + Akali mutex
    let is_early_21 = state.stage == "2-1";
    let mut blocked_unlock_names = Vec::new();
    let mut instant_unlock_ids = Vec::new();
    let mut final_board = Vec::with_capacity(working.len());
    let mut final_board_set: HashSet<String> = HashSet::new();

    for (ci, role, prio, _, swapped_for) in &working {
        let ch = &brain.champs[*ci];
        final_board_set.insert(ch.api_name.clone());
        let is_mutex_blocked = StaticBrain::is_mutually_excluded(&state.unlocked_champs, &ch.api_name);
        let is_unlocked = state.unlocked_champs.contains(&ch.api_name);
        let needs_early = ch.unlock_type == UnlockType::EarlyStack && !is_unlocked;
        let needs_instant = ch.unlock_type == UnlockType::Instant1Round && !is_unlocked;
        if is_mutex_blocked || (needs_early && !is_early_21) {
            blocked_unlock_names.push(ch.name_vi.clone());
        }
        if needs_instant || (needs_early && is_early_21) {
            instant_unlock_ids.push(ch.api_name.clone());
        }
        final_board.push(ResolvedUnit {
            api_name: ch.api_name.clone(),
            role: role.clone(),
            priority: *prio,
            owned_stars: eff.owned_champs.get(&ch.api_name).copied().unwrap_or(0),
            needs_instant_unlock: needs_instant,
            needs_early_stack: needs_early,
            swapped_in_for_trait_id: swapped_for.clone(),
        });
    }

    // Layer 2: Endgame Purity (separate temporary holders!)
    let mut temp_holders = Vec::new();
    for (cid, &stars) in &eff.owned_champs {
        if !final_board_set.contains(cid) {
            if let Some(ch) = brain.champ(cid) {
                let advice = if ch.cost <= 2 {
                    "Bước đệm giữ máu/cầm đồ → bán xả Cấp 7–8".to_string()
                } else {
                    "Tướng tạm giữ khung → thay khi ra tướng bàn đích".to_string()
                };
                temp_holders.push((cid.clone(), stars, advice));
            }
        }
    }

    // Layer 6: ComponentCraftSolver + Zero-Overlap warnings
    let craft_plan = solve_crafts(comp, &final_board_set, &eff.item_counts, eff.we_stick_together_as, brain);

    let owned_full: HashSet<&str> = eff
        .item_counts
        .iter()
        .filter(|&(_, &c)| c > 0)
        .map(|(k, _)| k.as_str())
        .collect();
    let craftable_ids: HashSet<&str> = craft_plan.craft_now.iter().map(|c| c.item_id.as_str()).collect();

    let mut unit_item_plans = Vec::new();
    let mut owned_item_hits = 0.0f64;
    let mut craftable_item_hits = 0.0f64;
    let mut forbidden_penalties = 0.0f64;
    let mut forbidden_warnings: Vec<String> = Vec::new();

    for (uid, rec_items) in &comp.core_items_by_unit {
        if let Some(ch) = brain.champ(uid) {
            let role = working
                .iter()
                .find(|w| w.0 == ch.idx)
                .map(|w| w.1.clone())
                .unwrap_or_else(|| "SUPPORT".to_string());
            let mut items_out = Vec::new();
            for iid in rec_items {
                let iname = brain.item(iid).map(|x| x.name_vi.clone()).unwrap_or_else(|| iid.clone());
                let is_owned = owned_full.contains(iid.as_str());
                let is_craft = !is_owned && craftable_ids.contains(iid.as_str());
                if is_owned {
                    owned_item_hits += 1.0;
                } else if is_craft {
                    craftable_item_hits += 1.0;
                }
                items_out.push((iid.clone(), iname, is_owned, is_craft));
            }
            unit_item_plans.push(UnitItemPlan {
                unit_api_name: uid.clone(),
                unit_name_vi: ch.name_vi.clone(),
                role,
                items: items_out,
            });
        }
    }

    // Zero-overlap checks per unit
    for uid in &final_board_set {
        if let Some(rule) = brain.unit_rule_by_id.get(uid) {
            let uname = brain.champ(uid).map(|c| c.name_vi.as_str()).unwrap_or(uid);
            forbidden_warnings.push(format!("🚫 {}: {}", uname, rule.notes_vi));
            for fi in &rule.forbidden_items {
                if owned_full.contains(fi.as_str()) {
                    forbidden_penalties += 8.0;
                }
            }
        }
        if eff.hero_augment_champs.contains(uid) {
            let uname = brain.champ(uid).map(|c| c.name_vi.as_str()).unwrap_or(uid);
            forbidden_warnings.push(format!(
                "🦸 Hero Augment {}: CẤM lắp đồ Tank thuần — ưu tiên đúng 3 món Carry sát thương!",
                uname
            ));
        }
    }
    for tr in &brain.trait_rules {
        if let Some(&ti) = brain.trait_idx_by_id.get(&tr.trait_id) {
            if trait_sum.counts[ti] >= tr.min_count {
                forbidden_warnings.push(format!("🚫 Tộc/Hệ: {}", tr.notes_vi));
            }
        }
    }
    if eff.we_stick_together_as {
        forbidden_warnings.push(
            "⚡ Kề Vai Sát Cánh (+25% Tốc Đánh): TRÁNH ghép thêm Cuồng Đao — ưu tiên Vô Cực / Găng Bảo Thạch / Cung Xanh!".to_string(),
        );
    }

    // Concrete dynamic unlock tips
    let vladimir_solo_tank_vi = if final_board_set.contains(VLADIMIR_ID) {
        let main_tank = final_board
            .iter()
            .find(|u| u.role == "TANK" && u.api_name != VLADIMIR_ID)
            .and_then(|u| brain.champ(&u.api_name))
            .map(|c| c.name_vi.as_str())
            .unwrap_or("Tank chính");
        format!(
            "🩸 Mở Vladimir (1 vòng): Chỉ xếp duy nhất {} đứng 1 mình ở 2 hàng trên trong 1 round.",
            main_tank
        )
    } else {
        String::new()
    };

    let gu_feng_xayah_hint_vi = if final_board_set.iter().any(|id| {
        id == "DA_Wukong19" || id == "DA_Janna19" || id == "DA_LeeSin19" || id == XAYAH_ID
    }) {
        "🌬️ Cổ Phong / Gu Feng: Giữ Xayah trên sân để mở khóa nhanh Wukong / Janna / Lee Sin!".to_string()
    } else {
        String::new()
    };

    let hitmaker_tip_vi = if brain
        .trait_idx_by_id
        .get(HITMAKER_ID)
        .map_or(false, |&hi| trait_sum.counts[hi] >= 2)
    {
        "🎤 Hitmaker (Big Shot): Tướng Hitmaker cầm NHIỀU đồ nhất được nhận thêm SMCK lớn — dồn đủ 3 món cho Carry Hitmaker!".to_string()
    } else {
        String::new()
    };

    let mut smeech_plan = None;
    let trait_ladder_plan = None;
    if include_dynamic_unlock {
        if final_board_set.contains(SMEECH_ID) && !state.unlocked_champs.contains(SMEECH_ID) {
            smeech_plan = Some(solve_smeech_unlock_board(
                &final_ids_idx,
                &eff.emblem_counts,
                &state.unlocked_champs,
                state.extra_slot,
                brain,
            ));
        }
    }

    // Score Breakdown (Style-Agnostic Max-EV!)
    let base_meta = match comp.tier.as_str() {
        "S+" => 46.0,
        "S" => 40.0,
        "A" => 32.0,
        _ => 24.0,
    } + (comp.top1_rate * 0.55)
        - (comp.avg_placement * 3.2);

    let mut emblem_score = (active_emb as f64) * 14.0 - (skipped_emb as f64) * 10.0;
    for emb in &eff.emblems {
        if let Some(&bonus) = comp.emblem_synergies.get(&emb.trait_id) {
            emblem_score += (bonus as f64) * (emb.count as f64) * 0.85;
        }
    }

    let item_match = owned_item_hits * 6.5 + craftable_item_hits * 3.0 - forbidden_penalties;

    let enc_tags: HashSet<&str> = brain
        .encounter_by_id
        .get(&state.encounter_id)
        .map(|e| e.tags.iter().map(|s| s.as_str()).collect())
        .unwrap_or_default();

    let mut aug_score = 0.0f64;
    for tag in &comp.preferred_augment_tags {
        if eff.augment_tags.contains(tag) {
            aug_score += 8.0;
        }
        if enc_tags.contains(tag.as_str()) {
            aug_score += 4.5;
        }
    }
    if eff.has_trait_ladder && comp.id == "trait_ladder_13_jazz" {
        aug_score += match eff.chosen_ladder_branch {
            Some(TraitLadderBranch::BranchB13JazzSmeech) => 42.0,
            Some(TraitLadderBranch::BranchA9Pivot) => 16.0,
            _ => 26.0,
        };
    }
    if eff.has_no_3star && matches!(comp.playstyle, Playstyle::Reroll6 | Playstyle::Reroll7) {
        aug_score -= 35.0; // Duplicator Deal forbids 3★!
    }
    // Parameterized Augment Boosts!
    for hid in &eff.hero_augment_champs {
        let hero_tag = format!("HERO:{}", hid);
        if comp.preferred_augment_tags.contains(&hero_tag) {
            aug_score += 120.0;
        }
    }
    for free_id in &eff.free_3star_champs {
        let is_primary = comp
            .final_board
            .first()
            .map_or(false, |m| m.api_name == *free_id)
            || comp
                .final_board
                .iter()
                .any(|m| m.api_name == *free_id && m.role == "CARRY" && m.priority >= 9);
        if is_primary {
            aug_score += 62.0;
        } else if final_board_set.contains(free_id) {
            aug_score += 36.0;
        }
    }
    for pt in &eff.prismatic_tour_traits {
        if comp.core_traits.contains(pt) {
            aug_score += 38.0;
        }
    }
    for c5 in &eff.picked_5cost_champs {
        if final_board_set.contains(c5) {
            aug_score += 18.0;
        }
    }

    // Board Tempo (do NOT blindly boost early holders not in final_board!)
    let stage_num = parse_stage_num(&state.stage);
    let mut board_tempo = 0.0f64;
    for u in &final_board {
        if u.owned_stars > 0 {
            board_tempo += match u.owned_stars {
                3.. => if matches!(comp.playstyle, Playstyle::Reroll6 | Playstyle::Reroll7) { 18.0 } else { 10.0 },
                2 => 8.5,
                _ => 3.5,
            };
        }
    }
    if stage_num >= 4 && comp.playstyle == Playstyle::Fast9 && state.level <= 6 {
        board_tempo -= 10.0;
    }

    // Health feasibility (Low HP < 35 rescue!)
    let health_score = match state.hp_status {
        HpStatus::Low => match comp.playstyle {
            Playstyle::Fast9 => -38.0,
            Playstyle::Reroll6 | Playstyle::Reroll7 => 22.0,
            Playstyle::Fast8 | Playstyle::Vertical => 16.0,
        },
        HpStatus::Healthy => {
            if state.econ_rich && comp.playstyle == Playstyle::Fast9 {
                12.0
            } else {
                0.0
            }
        }
        HpStatus::Ok => 0.0,
    };

    let unlock_penalty = if !blocked_unlock_names.is_empty() {
        -220.0
    } else if final_board.iter().any(|u| u.needs_early_stack) && is_early_21 {
        -6.0
    } else {
        0.0
    };

    let score = ScoreBreakdown {
        base_meta,
        emblem_synergy: emblem_score,
        item_match,
        augment_synergy: aug_score,
        board_tempo,
        health_feasibility: health_score,
        unlock_penalty,
    };
    let match_pct = (45.0 + score.total() * 0.45).round().clamp(15.0, 99.0) as i32;

    let reason_tag = if !eff.hero_augment_champs.is_empty()
        && comp
            .preferred_augment_tags
            .iter()
            .any(|t| t.starts_with("HERO:") && eff.hero_augment_champs.contains(&t[5..]))
    {
        "🦸 Hero Augment Carry".to_string()
    } else if !eff.free_3star_champs.is_empty()
        && eff.free_3star_champs.iter().any(|id| final_board_set.contains(id))
    {
        "⚡ Tướng 3★/4★ miễn phí".to_string()
    } else if state.hp_status == HpStatus::Low && comp.target_level <= 8 {
        "🛡️ Cứu Top 4 ngay".to_string()
    } else if !eff.emblems.is_empty() && skipped_emb == 0 {
        format!("Ăn trọn {}/{} Ấn", active_emb, active_emb)
    } else if owned_item_hits >= 2.0 {
        format!("Khớp {:.0} món đồ BIS", owned_item_hits)
    } else {
        format!("Meta {} • {}", comp.tier, comp.playstyle.label_vi())
    };

    let total_slots_used = used_slots_fn(&working);

    SolvedComp {
        comp_idx,
        final_board,
        total_slots_used,
        target_slots,
        regular_traits,
        unique_traits,
        emblem_audits,
        swap_messages,
        blocked_by_unlock: !blocked_unlock_names.is_empty(),
        blocked_unlock_names,
        instant_unlock_ids,
        temp_holders,
        unit_item_plans,
        forbidden_warnings,
        loose_emblem_assignments: loose_assignments,
        active_emblems_count: active_emb,
        skipped_emblems_count: skipped_emb,
        craft_plan,
        smeech_plan,
        trait_ladder_plan,
        vladimir_solo_tank_vi,
        gu_feng_xayah_hint_vi,
        hitmaker_tip_vi,
        score,
        match_percent: match_pct,
        reason_tag_vi: reason_tag,
    }
}

pub fn solve(state: &GameState, brain: &StaticBrain) -> (Vec<SolvedComp>, EffectiveParams) {
    let eff = expand_effective_params(state, brain);
    let mut cands: Vec<SolvedComp> = (0..brain.comps.len())
        .map(|ci| audit_comp(ci, state, &eff, brain, false))
        .collect();

    let legal_count = cands.iter().filter(|c| !c.blocked_by_unlock).count();
    if legal_count >= state.limit {
        cands.retain(|c| !c.blocked_by_unlock);
    }
    cands.sort_by(|a, b| {
        b.score
            .total()
            .partial_cmp(&a.score.total())
            .unwrap_or(std::cmp::Ordering::Equal)
    });
    cands.truncate(state.limit);

    let shared_ladder = if eff.has_trait_ladder
        || cands.iter().any(|c| brain.comps[c.comp_idx].id == "trait_ladder_13_jazz")
    {
        Some(solve_trait_ladder(
            &eff.emblem_counts,
            &state.unlocked_champs,
            state.hp_status,
            state.extra_slot,
            eff.chosen_ladder_branch,
            brain,
        ))
    } else {
        None
    };

    // Phase 2: attach full dynamic Beam Search unlock boards (Smeech / shared Trait Ladder) only to Top 3
    let top: Vec<SolvedComp> = cands
        .into_iter()
        .map(|c| {
            let mut full = audit_comp(c.comp_idx, state, &eff, brain, true);
            if eff.has_trait_ladder || brain.comps[c.comp_idx].id == "trait_ladder_13_jazz" {
                full.trait_ladder_plan = shared_ladder.clone();
            }
            full
        })
        .collect();
    (top, eff)
}

fn grade_of(score: i32) -> &'static str {
    match score {
        92.. => "S+",
        84..=91 => "S",
        74..=83 => "A",
        62..=73 => "B",
        _ => "C",
    }
}

pub fn evaluate_state_to_json(state: &GameState, brain: &StaticBrain) -> String {
    let t0 = Instant::now();
    let (top, eff) = solve(state, brain);
    let elapsed_us = t0.elapsed().as_micros();

    let mut out = String::with_capacity(8192);
    out.push_str("{\"evalTimeUs\":");
    out.push_str(&elapsed_us.to_string());

    out.push_str(",\"paramHints\":");
    push_str_array(&mut out, &eff.hints_vi);

    out.push_str(",\"effectiveEmblems\":[");
    for (i, e) in eff.emblems.iter().enumerate() {
        if i > 0 {
            out.push(',');
        }
        out.push_str("{\"traitId\":");
        push_json_str(&mut out, &e.trait_id);
        out.push_str(",\"kind\":");
        push_json_str(&mut out, e.kind.as_str());
        out.push_str(&format!(",\"count\":{}}}", e.count));
    }
    out.push(']');

    out.push_str(",\"topComps\":[");
    for (idx, sc) in top.iter().enumerate() {
        if idx > 0 {
            out.push(',');
        }
        let comp = &brain.comps[sc.comp_idx];
        out.push_str("{\"id\":");
        push_json_str(&mut out, &comp.id);
        out.push_str(",\"nameVi\":");
        push_json_str(&mut out, &comp.name_vi);
        out.push_str(",\"playstyle\":");
        push_json_str(&mut out, comp.playstyle.label_vi());
        out.push_str(",\"tier\":");
        push_json_str(&mut out, &comp.tier);
        out.push_str(&format!(
            ",\"avgPlacement\":{:.2},\"top1Rate\":{:.1},\"targetLevel\":{},\"totalSlotsUsed\":{},\"targetSlots\":{},\"matchPercent\":{},\"scoreTotal\":{:.1},\"blockedByUnlock\":{},\"activeEmblemsCount\":{},\"skippedEmblemsCount\":{},\"reasonTagVi\":",
            comp.avg_placement,
            comp.top1_rate,
            comp.target_level,
            sc.total_slots_used,
            sc.target_slots,
            sc.match_percent,
            sc.score.total(),
            sc.blocked_by_unlock,
            sc.active_emblems_count,
            sc.skipped_emblems_count
        ));
        push_json_str(&mut out, &sc.reason_tag_vi);

        out.push_str(",\"blockedUnlockNames\":");
        push_str_array(&mut out, &sc.blocked_unlock_names);
        out.push_str(",\"instantUnlockIds\":");
        push_str_array(&mut out, &sc.instant_unlock_ids);
        out.push_str(",\"swapMessages\":");
        push_str_array(&mut out, &sc.swap_messages);
        out.push_str(",\"forbiddenWarnings\":");
        push_str_array(&mut out, &sc.forbidden_warnings);
        out.push_str(",\"looseEmblemAssignments\":");
        push_str_array(&mut out, &sc.loose_emblem_assignments);
        out.push_str(",\"level8Board\":");
        push_str_array(&mut out, &comp.level8_board);
        out.push_str(",\"positioningTips\":");
        push_str_array(&mut out, &comp.positioning_tips);

        out.push_str(",\"vladimirSoloTankVi\":");
        push_json_str(&mut out, &sc.vladimir_solo_tank_vi);
        out.push_str(",\"guFengXayahHintVi\":");
        push_json_str(&mut out, &sc.gu_feng_xayah_hint_vi);
        out.push_str(",\"hitmakerTipVi\":");
        push_json_str(&mut out, &sc.hitmaker_tip_vi);

        out.push_str(",\"stageGuides\":{\"s2\":");
        push_json_str(&mut out, &comp.stage_2);
        out.push_str(",\"s3\":");
        push_json_str(&mut out, &comp.stage_3);
        out.push_str(",\"s4\":");
        push_json_str(&mut out, &comp.stage_4);
        out.push_str(",\"s5\":");
        push_json_str(&mut out, &comp.stage_5);
        out.push_str(",\"low\":");
        push_json_str(&mut out, &comp.low_hp_pivot);
        out.push('}');

        // Final Board
        out.push_str(",\"finalBoard\":[");
        for (i, u) in sc.final_board.iter().enumerate() {
            if i > 0 {
                out.push(',');
            }
            out.push_str("{\"apiName\":");
            push_json_str(&mut out, &u.api_name);
            out.push_str(",\"role\":");
            push_json_str(&mut out, &u.role);
            out.push_str(&format!(
                ",\"ownedStars\":{},\"needsInstantUnlock\":{},\"needsEarlyStack\":{},\"swappedInFor\":",
                u.owned_stars, u.needs_instant_unlock, u.needs_early_stack
            ));
            push_json_str(&mut out, &u.swapped_in_for_trait_id);
            out.push('}');
        }
        out.push(']');

        // Regular & Unique traits
        let write_traits = |o: &mut String, list: &[TraitStatus]| {
            o.push('[');
            for (i, t) in list.iter().enumerate() {
                if i > 0 {
                    o.push(',');
                }
                o.push_str("{\"traitId\":");
                push_json_str(o, &t.trait_id);
                o.push_str(",\"nameVi\":");
                push_json_str(o, &t.name_vi);
                o.push_str(&format!(
                    ",\"count\":{},\"activeBp\":{},\"nextBp\":{},\"byStar\":{}}}",
                    t.count,
                    t.active_bp,
                    t.next_bp.unwrap_or(0),
                    t.counts_by_star_level
                ));
            }
            o.push(']');
        };
        out.push_str(",\"regularTraits\":");
        write_traits(&mut out, &sc.regular_traits);
        out.push_str(",\"uniqueTraits\":");
        write_traits(&mut out, &sc.unique_traits);

        // Emblem audits
        out.push_str(",\"emblemAudits\":[");
        for (i, ea) in sc.emblem_audits.iter().enumerate() {
            if i > 0 {
                out.push(',');
            }
            out.push_str("{\"traitNameVi\":");
            push_json_str(&mut out, &ea.trait_name_vi);
            out.push_str(",\"status\":");
            push_json_str(&mut out, ea.status);
            out.push_str(",\"reasonVi\":");
            push_json_str(&mut out, &ea.reason_vi);
            out.push('}');
        }
        out.push(']');

        // Temp holders
        out.push_str(",\"tempHolders\":[");
        for (i, (cid, st, adv)) in sc.temp_holders.iter().enumerate() {
            if i > 0 {
                out.push(',');
            }
            out.push_str("{\"apiName\":");
            push_json_str(&mut out, cid);
            out.push_str(&format!(",\"stars\":{},\"adviceVi\":", st));
            push_json_str(&mut out, adv);
            out.push('}');
        }
        out.push(']');

        // Unit item plans
        out.push_str(",\"unitItemPlans\":[");
        for (i, up) in sc.unit_item_plans.iter().enumerate() {
            if i > 0 {
                out.push(',');
            }
            out.push_str("{\"unitNameVi\":");
            push_json_str(&mut out, &up.unit_name_vi);
            out.push_str(",\"role\":");
            push_json_str(&mut out, &up.role);
            out.push_str(",\"items\":[");
            for (j, (_, iname, owned, craft)) in up.items.iter().enumerate() {
                if j > 0 {
                    out.push(',');
                }
                out.push_str("{\"nameVi\":");
                push_json_str(&mut out, iname);
                out.push_str(&format!(",\"owned\":{},\"craftable\":{}}}", owned, craft));
            }
            out.push_str("]}");
        }
        out.push(']');

        // Craft plan
        out.push_str(",\"craftPlan\":{\"craftNow\":[");
        for (i, cs) in sc.craft_plan.craft_now.iter().enumerate() {
            if i > 0 {
                out.push(',');
            }
            out.push_str("{\"itemNameVi\":");
            push_json_str(&mut out, &cs.item_name_vi);
            out.push_str(",\"targetNameVi\":");
            push_json_str(&mut out, &cs.target_unit_name_vi);
            out.push_str(",\"compA\":");
            push_json_str(&mut out, &cs.comp_a_name_vi);
            out.push_str(",\"compB\":");
            push_json_str(&mut out, &cs.comp_b_name_vi);
            out.push_str(&format!(",\"isBis\":{}}}", cs.is_bis));
        }
        out.push_str("],\"leftovers\":{");
        for (i, (k, v)) in sc.craft_plan.leftovers.iter().enumerate() {
            if i > 0 {
                out.push(',');
            }
            push_json_str(&mut out, brain.item(k).map(|x| x.name_vi.as_str()).unwrap_or(k));
            out.push_str(&format!(":{}", v));
        }
        out.push_str("},\"carouselPick\":");
        push_str_array(&mut out, &sc.craft_plan.carousel_pick);
        out.push_str(",\"carouselAvoid\":");
        push_str_array(&mut out, &sc.craft_plan.carousel_avoid);
        out.push('}');

        // Smeech plan
        out.push_str(",\"smeechPlan\":");
        if let Some(sp) = &sc.smeech_plan {
            out.push_str("{\"boardIds\":");
            push_str_array(&mut out, &sp.board_ids);
            out.push_str(",\"activeTraits\":");
            push_str_array(&mut out, &sp.active_regular_trait_ids);
            out.push_str(&format!(",\"totalSlots\":{},\"noteVi\":", sp.total_slots));
            push_json_str(&mut out, &sp.note_vi);
            out.push('}');
        } else {
            out.push_str("null");
        }

        // Trait Ladder plan
        out.push_str(",\"traitLadderPlan\":");
        if let Some(tp) = &sc.trait_ladder_plan {
            let write_stage = |o: &mut String, st: &LadderStagePlan| {
                o.push_str(&format!("{{\"level\":{},\"boardIds\":", st.level));
                push_str_array(o, &st.board_ids);
                o.push_str(",\"activeCount\":");
                o.push_str(&st.active_regular_trait_ids.len().to_string());
                o.push_str(",\"noteVi\":");
                push_json_str(o, &st.note_vi);
                o.push('}');
            };
            out.push_str("{\"branch\":");
            push_json_str(&mut out, tp.branch.as_str());
            out.push_str(",\"recommended\":");
            push_json_str(&mut out, tp.recommended_branch.as_str());
            out.push_str(",\"lv7\":");
            write_stage(&mut out, &tp.lv7);
            out.push_str(",\"lv9\":");
            write_stage(&mut out, &tp.lv9);
            out.push_str(",\"lv10\":");
            write_stage(&mut out, &tp.lv10);
            out.push_str(&format!(",\"needsAlune\":{},\"aluneHintVi\":", tp.needs_alune_warning));
            push_json_str(&mut out, &tp.alune_hint_vi);
            out.push_str(",\"noRewardVi\":");
            push_json_str(&mut out, &tp.no_reward_10_to_12_vi);
            out.push_str(",\"actionVi\":");
            push_json_str(&mut out, &tp.branch_action_vi);
            out.push('}');
        } else {
            out.push_str("null");
        }

        out.push('}');
    }
    out.push(']');

    // Augment Comparator (FULL untruncated descriptions!)
    out.push_str(",\"compareAugments\":[");
    let stage_key = if state.stage.starts_with("2-") {
        "2-1"
    } else if state.stage.starts_with("3-") {
        "3-2"
    } else {
        "4-2"
    };
    let emb_traits: HashSet<&str> = eff.emblems.iter().map(|e| e.trait_id.as_str()).collect();
    let enc_tags: HashSet<&str> = brain
        .encounter_by_id
        .get(&state.encounter_id)
        .map(|e| e.tags.iter().map(|s| s.as_str()).collect())
        .unwrap_or_default();

    let mut aug_results: Vec<(i32, &AugmentDef, i32, i32, String)> = Vec::new();
    let mut seen_a = HashSet::new();
    for aid in &state.compare_augment_ids {
        if !seen_a.insert(aid.as_str()) {
            continue;
        }
        let Some(info) = brain.augment(aid) else {
            continue;
        };
        let rating = brain.aug_rating_by_id.get(aid);
        let base = rating
            .and_then(|r| r.scores_by_stage.get(stage_key).copied())
            .unwrap_or(match info.tier.as_str() {
                "PRISMATIC" => 84,
                "SILVER" => 72,
                _ => 78,
            });
        let mut bonus = 0i32;
        let mut reasons = Vec::new();
        let mut tags: HashSet<&str> = info.tags.iter().map(|s| s.as_str()).collect();
        if let Some(r) = rating {
            for t in &r.synergy_tags {
                tags.insert(t.as_str());
            }
        }
        if enc_tags.contains("EMBLEM") && (tags.contains("TRAIT_LADDER") || tags.contains("EMBLEM")) {
            bonus += 8;
            reasons.push("cộng hưởng Kỳ Ngộ Cổng Ấn");
        }
        for t in &tags {
            if let Some(tid) = t.strip_prefix("TRAIT:") {
                if emb_traits.contains(tid) {
                    bonus += 12;
                    reasons.push("khớp Ấn đang có");
                    break;
                }
            }
        }
        if state.hp_status == HpStatus::Low {
            if tags.contains("COMBAT") || tags.contains("REROLL") {
                bonus += 7;
                reasons.push("cứu Top 4 ngay");
            }
            if tags.contains("ECON") && !tags.contains("COMBAT") {
                bonus -= if stage_key == "4-2" { 22 } else { 12 };
                reasons.push("quá tham khi máu <35");
            }
        } else if state.hp_status == HpStatus::Healthy && stage_key == "2-1" && tags.contains("ECON") {
            bonus += 4;
        }
        let final_sc = (base + bonus).clamp(35, 100);
        let base_reason = rating
            .map(|r| r.reason_vi.as_str())
            .unwrap_or("Chấm theo bậc lõi & nhịp vòng đấu.");
        let full_reason = if reasons.is_empty() {
            base_reason.to_string()
        } else {
            format!("{} • {}", reasons.join(" • "), base_reason)
        };
        aug_results.push((final_sc, info, base, bonus, full_reason));
    }
    aug_results.sort_by(|a, b| b.0.cmp(&a.0));
    for (i, (sc, info, base, bonus, reason)) in aug_results.iter().enumerate() {
        if i > 0 {
            out.push(',');
        }
        out.push_str("{\"apiName\":");
        push_json_str(&mut out, &info.api_name);
        out.push_str(",\"nameVi\":");
        push_json_str(&mut out, &info.name_vi);
        out.push_str(",\"grade\":");
        push_json_str(&mut out, grade_of(*sc));
        out.push_str(&format!(
            ",\"baseScore\":{},\"contextBonus\":{},\"score\":{},\"descFullVi\":",
            base, bonus, sc
        ));
        push_json_str(&mut out, &info.desc_full_vi);
        out.push_str(",\"reasonVi\":");
        push_json_str(&mut out, reason);
        out.push('}');
    }
    out.push(']');

    out.push('}');
    out
}
