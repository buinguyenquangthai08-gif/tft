use std::collections::HashSet;

use crate::model::*;
use crate::trait_math::{calculate_traits_idx, count_active_regular};

#[inline(always)]
fn mask_has(lo: u64, hi: u64, ci: usize) -> bool {
    if ci < 64 {
        (lo & (1u64 << ci)) != 0
    } else {
        (hi & (1u64 << (ci - 64))) != 0
    }
}

#[inline(always)]
fn mask_set(lo: &mut u64, hi: &mut u64, ci: usize) {
    if ci < 64 {
        *lo |= 1u64 << ci;
    } else {
        *hi |= 1u64 << (ci - 64);
    }
}

/// Fast zero-allocation fixed-size Beam Search node (Copy on stack!).
#[derive(Clone, Copy)]
struct BeamNode {
    ids: [u8; 12],
    len: u8,
    lo: u64,
    hi: u64,
    counts: [u8; 32], // compressed index into regular traits only (27 <= 32!)
    score: i32,
}

#[derive(Clone, Copy)]
struct RegTraitMeta {
    first_bp: u8,
    counts_by_star: bool,
}

/// Fast O(1)-clear open-addressing 128-bit bitmask set (zero SipHash, zero per-step memset!).
struct FastMaskSet {
    slots: Vec<(u128, u32)>,
    gen: u32,
    mask: usize,
}

impl FastMaskSet {
    fn new(expected: usize) -> Self {
        let cap = (expected.max(64) * 2).next_power_of_two();
        Self {
            slots: vec![(0u128, 0u32); cap],
            gen: 1,
            mask: cap - 1,
        }
    }

    #[inline(always)]
    fn clear(&mut self) {
        self.gen = self.gen.wrapping_add(1);
        if self.gen == 0 {
            self.slots.fill((0u128, 0u32));
            self.gen = 1;
        }
    }

    #[inline(always)]
    fn insert(&mut self, key: u128) -> bool {
        let k = if key == 0 { u128::MAX } else { key };
        let h = ((k as u64) ^ ((k >> 64) as u64)).wrapping_mul(0x9E37_79B9_7F4A_7C15);
        let mut idx = (h as usize) & self.mask;
        let g = self.gen;
        let mut probes = 0usize;
        loop {
            let (cur_k, cur_g) = self.slots[idx];
            if cur_g != g {
                self.slots[idx] = (k, g);
                return true;
            }
            if cur_k == k {
                return false;
            }
            probes += 1;
            if probes >= self.slots.len() {
                return true;
            }
            idx = (idx + 1) & self.mask;
        }
    }
}

fn fill_to_slots_beam(
    seed: &[usize],
    target_slots: usize,
    pool: &[usize],
    emblem_counts: &[u8; MAX_TRAITS],
    brain: &StaticBrain,
    beam_width: usize,
    assume_kda_two_star: bool,
) -> Vec<usize> {
    let target = target_slots.min(12);

    // Compress regular traits (27) into dense 0..32 slots
    let mut reg_map = [255u8; MAX_TRAITS];
    let mut reg_meta = [RegTraitMeta {
        first_bp: 255,
        counts_by_star: false,
    }; 32];
    let mut num_reg = 0usize;
    let mut jazz_dense: Option<usize> = None;

    for t in &brain.traits {
        if !t.is_unique && t.first_bp > 0 && t.idx < MAX_TRAITS && num_reg < 32 {
            reg_map[t.idx] = num_reg as u8;
            reg_meta[num_reg] = RegTraitMeta {
                first_bp: t.first_bp,
                counts_by_star: t.counts_by_star_level,
            };
            if t.id == JAZZ_ID {
                jazz_dense = Some(num_reg);
            }
            num_reg += 1;
        }
    }

    // Precompute dense trait list per candidate in pool (sorted by trait richness) for tight inner loop
    let mut pool_traits: Vec<(usize, [u8; 4], u8, i32)> = pool
        .iter()
        .map(|&ci| {
            let ch = &brain.champs[ci];
            let mut arr = [255u8; 4];
            let mut n = 0u8;
            for &ti in &ch.trait_indices {
                let d = reg_map[ti];
                if d != 255 && (n as usize) < 4 {
                    arr[n as usize] = d;
                    n += 1;
                }
            }
            (ci, arr, n, (ch.regular_trait_mask.count_ones() as i32) * 3)
        })
        .collect();
    pool_traits.sort_unstable_by(|a, b| b.2.cmp(&a.2).then_with(|| b.3.cmp(&a.3)));

    let mut base = BeamNode {
        ids: [0u8; 12],
        len: 0,
        lo: 0,
        hi: 0,
        counts: [0u8; 32],
        score: 0,
    };
    for t in &brain.traits {
        let d = reg_map[t.idx];
        if d != 255 {
            base.counts[d as usize] = emblem_counts[t.idx];
        }
    }

    for &ci in seed {
        if (base.len as usize) >= target || mask_has(base.lo, base.hi, ci) {
            continue;
        }
        mask_set(&mut base.lo, &mut base.hi, ci);
        base.ids[base.len as usize] = ci as u8;
        base.len += 1;
        let ch = &brain.champs[ci];
        for &ti in &ch.trait_indices {
            let d = reg_map[ti];
            if d != 255 {
                let add = if reg_meta[d as usize].counts_by_star && assume_kda_two_star {
                    2
                } else {
                    1
                };
                base.counts[d as usize] = base.counts[d as usize].saturating_add(add);
            }
        }
    }

    if (base.len as usize) >= target {
        return base.ids[..base.len as usize].iter().map(|&x| x as usize).collect();
    }

    let mut beam: Vec<BeamNode> = Vec::with_capacity(beam_width);
    beam.push(base);
    let mut next: Vec<BeamNode> = Vec::with_capacity(beam_width * 24);
    let max_expected = (beam_width * pool_traits.len()).min(beam_width * 64);
    let mut seen = FastMaskSet::new(max_expected);
    let steps = target - base.len as usize;

    for _step in 0..steps {
        next.clear();
        seen.clear();

        for node in &beam {
            // Compute base active/potential once per parent node
            let mut base_active = 0i32;
            let mut base_pot = 0i32;
            for r in 0..num_reg {
                let c = node.counts[r];
                let bp = reg_meta[r].first_bp;
                if c >= bp {
                    base_active += 1;
                } else if c > 0 && bp - c == 1 {
                    base_pot += 1;
                }
            }
            let base_jazz = jazz_dense
                .filter(|&ji| node.counts[ji] >= reg_meta[ji].first_bp)
                .map_or(0, |_| 12);

            // Prefer candidates that actually advance at least 1 trait, keeping all >=2-trait bridges
            for &(ci, t_arr, t_len, reg_bonus) in &pool_traits {
                if mask_has(node.lo, node.hi, ci) {
                    continue;
                }
                if t_len == 0 {
                    continue;
                }
                let mut nlo = node.lo;
                let mut nhi = node.hi;
                mask_set(&mut nlo, &mut nhi, ci);
                let key = ((nhi as u128) << 64) | (nlo as u128);
                if !seen.insert(key) {
                    continue;
                }

                let mut ncounts = node.counts;
                let mut act = base_active;
                let mut pot = base_pot;
                let mut jazz = base_jazz;

                for k in 0..t_len as usize {
                    let r = t_arr[k] as usize;
                    let bp = reg_meta[r].first_bp;
                    let old_c = ncounts[r];
                    let add = if reg_meta[r].counts_by_star && assume_kda_two_star {
                        2
                    } else {
                        1
                    };
                    let new_c = old_c.saturating_add(add);
                    ncounts[r] = new_c;

                    if old_c < bp && new_c >= bp {
                        act += 1;
                        if old_c > 0 && bp - old_c == 1 {
                            pot -= 1;
                        }
                        if jazz_dense == Some(r) {
                            jazz = 12;
                        }
                    } else if new_c < bp && bp - new_c == 1 && (old_c == 0 || bp - old_c > 1) {
                        pot += 1;
                    }
                }

                let mut nids = node.ids;
                nids[node.len as usize] = ci as u8;
                let score = act * 100 + pot * 18 + jazz + reg_bonus;
                next.push(BeamNode {
                    ids: nids,
                    len: node.len + 1,
                    lo: nlo,
                    hi: nhi,
                    counts: ncounts,
                    score,
                });
            }
        }

        if next.is_empty() {
            break;
        }
        if next.len() > beam_width {
            next.select_nth_unstable_by(beam_width, |a, b| b.score.cmp(&a.score));
            next.truncate(beam_width);
        }
        beam.clear();
        beam.extend_from_slice(&next);
    }

    let best = beam
        .into_iter()
        .max_by_key(|n| {
            let mut full_c = [0u8; MAX_TRAITS];
            for t in &brain.traits {
                let d = reg_map[t.idx];
                if d != 255 {
                    full_c[t.idx] = n.counts[d as usize];
                }
            }
            let act = count_active_regular(&full_c, brain) as i32;
            let jazz = jazz_dense
                .filter(|&ji| n.counts[ji] >= reg_meta[ji].first_bp)
                .map_or(0, |_| 1);
            (act, jazz, n.score)
        });

    match best {
        Some(n) => n.ids[..n.len as usize].iter().map(|&x| x as usize).collect(),
        None => Vec::new(),
    }
}

pub fn solve_smeech_unlock_board(
    current_board_ids: &[usize],
    emblem_counts: &[u8; MAX_TRAITS],
    unlocked: &HashSet<String>,
    extra_slot: bool,
    brain: &StaticBrain,
) -> SmeechUnlockPlan {
    use std::collections::HashMap;
    use std::sync::{Mutex, OnceLock};

    static SMEECH_CACHE: OnceLock<Mutex<HashMap<String, SmeechUnlockPlan>>> = OnceLock::new();
    let mut b_key = String::new();
    for &ci in current_board_ids {
        b_key.push_str(&format!("{},", ci));
    }
    let mut e_key = String::new();
    for (i, &c) in emblem_counts.iter().enumerate() {
        if c > 0 {
            e_key.push_str(&format!("{}:{},", i, c));
        }
    }
    let mut u_vec: Vec<&str> = unlocked.iter().map(|s| s.as_str()).collect();
    u_vec.sort_unstable();
    let cache_key = format!("{}|{}|{}|{}", b_key, e_key, extra_slot, u_vec.join(","));
    let cache = SMEECH_CACHE.get_or_init(|| Mutex::new(HashMap::new()));
    if let Ok(guard) = cache.lock() {
        if let Some(hit) = guard.get(&cache_key) {
            return hit.clone();
        }
    }

    let target_slots = 9 + if extra_slot { 1 } else { 0 };
    let smeech_idx = brain.champ_idx_by_id.get(SMEECH_ID).copied();

    // Keep ALL multi-trait bridge champs (never truncate to 36!)
    let mut bridge_pool: Vec<usize> = brain
        .champs
        .iter()
        .filter(|ch| {
            ch.slot_size == 1
                && Some(ch.idx) != smeech_idx
                && (ch.unlock_type == UnlockType::Open || unlocked.contains(&ch.api_name))
                && !StaticBrain::is_mutually_excluded(unlocked, &ch.api_name)
                && ch.is_bridge
        })
        .map(|ch| ch.idx)
        .collect();

    if bridge_pool.len() < target_slots {
        bridge_pool = brain
            .champs
            .iter()
            .filter(|ch| {
                ch.slot_size == 1
                    && Some(ch.idx) != smeech_idx
                    && (ch.unlock_type == UnlockType::Open || unlocked.contains(&ch.api_name))
                    && !StaticBrain::is_mutually_excluded(unlocked, &ch.api_name)
            })
            .map(|ch| ch.idx)
            .collect();
    }

    let mut base_open: Vec<usize> = Vec::new();
    for &ci in current_board_ids {
        let ch = &brain.champs[ci];
        if ch.slot_size == 1
            && Some(ci) != smeech_idx
            && (ch.unlock_type == UnlockType::Open || unlocked.contains(&ch.api_name))
            && !StaticBrain::is_mutually_excluded(unlocked, &ch.api_name)
            && !base_open.contains(&ci)
        {
            base_open.push(ci);
        }
    }

    let mut keep_attempts: Vec<Vec<usize>> = Vec::new();
    keep_attempts.push(base_open.iter().copied().take(target_slots).collect());
    if base_open.len() >= target_slots.saturating_sub(1) {
        for drop in 0..base_open.len() {
            keep_attempts.push(
                base_open
                    .iter()
                    .enumerate()
                    .filter(|&(i, _)| i != drop)
                    .map(|(_, &ci)| ci)
                    .take(target_slots)
                    .collect(),
            );
        }
    }
    if base_open.len() >= 6 {
        let mut sorted_by_reg = base_open.clone();
        sorted_by_reg.sort_by_key(|&ci| std::cmp::Reverse(brain.champs[ci].regular_trait_mask.count_ones()));
        if sorted_by_reg.len() > 2 {
            keep_attempts.push(sorted_by_reg.iter().copied().take(target_slots.saturating_sub(2)).collect());
        }
    }
    keep_attempts.push(Vec::new());

    let mut best_board: Vec<usize> = Vec::new();
    let mut best_reg: u32 = 0;
    let mut best_kept: usize = 0;
    let mut best_traits: Vec<String> = Vec::new();

    for seed in keep_attempts {
        let built = fill_to_slots_beam(&seed, target_slots, &bridge_pool, emblem_counts, brain, 24, true);
        let summary = calculate_traits_idx(&built, emblem_counts, brain, None, true, None);
        let reg = summary.active_regular_count();
        let kept = built.iter().filter(|ci| base_open.contains(ci)).count();

        let is_better = if reg >= 9 && best_reg < 9 {
            true
        } else if reg >= 9 && best_reg >= 9 {
            kept > best_kept || (kept == best_kept && reg > best_reg)
        } else if best_reg < 9 {
            reg > best_reg || (reg == best_reg && kept > best_kept)
        } else {
            false
        };

        if is_better {
            best_board = built;
            best_reg = reg;
            best_kept = kept;
            best_traits = summary.active_regular_ids(brain);
        }
        if best_reg >= 9 && best_kept >= base_open.len().min(target_slots).saturating_sub(1) {
            break;
        }
    }

    let bench_names_vi: Vec<String> = current_board_ids
        .iter()
        .filter(|&&ci| Some(ci) != smeech_idx && !best_board.contains(&ci))
        .map(|&ci| brain.champs[ci].name_vi.clone())
        .collect();
    let bait_names_vi: Vec<String> = best_board
        .iter()
        .filter(|&&ci| !base_open.contains(&ci))
        .map(|&ci| brain.champs[ci].name_vi.clone())
        .collect();
    let board_ids: Vec<String> = best_board.iter().map(|&ci| brain.champs[ci].api_name.clone()).collect();
    let total_slots: u8 = best_board.iter().map(|&ci| brain.champs[ci].slot_size).sum();

    let bench_msg = if bench_names_vi.is_empty() {
        "Giữ nguyên toàn bộ khung hiện có".to_string()
    } else {
        format!("Tạm cất: {}", bench_names_vi.join(", "))
    };
    let bait_msg = if bait_names_vi.is_empty() {
        String::new()
    } else {
        format!(" • Thả mồi 1 vòng: {}", bait_names_vi.join(", "))
    };

    let plan = SmeechUnlockPlan {
        board_ids,
        active_regular_trait_ids: best_traits,
        bench_names_vi,
        bait_names_vi,
        total_slots,
        note_vi: format!(
            "{}{} → Đạt {} Hệ Thường (mở Smeech ngay shop kế!).",
            bench_msg, bait_msg, best_reg
        ),
    };
    if let Ok(mut guard) = cache.lock() {
        if guard.len() >= 48 {
            guard.clear();
        }
        guard.insert(cache_key, plan.clone());
    }
    plan
}

pub fn recommend_trait_ladder_branch(
    emblem_counts: &[u8; MAX_TRAITS],
    hp_status: HpStatus,
    unlocked: &HashSet<String>,
    brain: &StaticBrain,
) -> TraitLadderBranch {
    let total_emb: u32 = emblem_counts.iter().map(|&x| x as u32).sum();
    let has_jazz = brain
        .trait_idx_by_id
        .get(JAZZ_ID)
        .map_or(false, |&i| emblem_counts[i] > 0);
    let has_jugg = brain
        .trait_idx_by_id
        .get(JUGGERNAUT_ID)
        .map_or(false, |&i| emblem_counts[i] > 0);
    if hp_status == HpStatus::Low {
        TraitLadderBranch::BranchA9Pivot
    } else if (has_jazz && has_jugg) || (total_emb >= 2 && has_jazz) {
        TraitLadderBranch::BranchB13JazzSmeech
    } else if total_emb >= 2 || unlocked.contains(ALUNE_ID) {
        TraitLadderBranch::BranchCCashout13Pivot
    } else {
        TraitLadderBranch::BranchA9Pivot
    }
}

pub fn solve_trait_ladder(
    emblem_counts: &[u8; MAX_TRAITS],
    unlocked: &HashSet<String>,
    hp_status: HpStatus,
    extra_slot: bool,
    chosen_branch: Option<TraitLadderBranch>,
    brain: &StaticBrain,
) -> TraitLadderPlan {
    use std::collections::HashMap;
    use std::sync::{Mutex, OnceLock};

    static LADDER_CACHE: OnceLock<Mutex<HashMap<String, TraitLadderPlan>>> = OnceLock::new();
    let recommended = recommend_trait_ladder_branch(emblem_counts, hp_status, unlocked, brain);
    let branch = chosen_branch.unwrap_or(recommended);
    let mut emb_key = String::new();
    for (i, &c) in emblem_counts.iter().enumerate() {
        if c > 0 {
            emb_key.push_str(&format!("{}:{},", i, c));
        }
    }
    let has_alune = unlocked.contains(ALUNE_ID);
    let total_emb: u32 = emblem_counts.iter().map(|&x| x as u32).sum();
    let mut unl_vec: Vec<&str> = unlocked.iter().map(|s| s.as_str()).collect();
    unl_vec.sort_unstable();
    let cache_key = format!("{}|{}|{}|{}|{}", branch.as_str(), recommended.as_str(), extra_slot, emb_key, unl_vec.join(","));
    let cache = LADDER_CACHE.get_or_init(|| Mutex::new(HashMap::new()));
    if let Ok(guard) = cache.lock() {
        if let Some(hit) = guard.get(&cache_key) {
            return hit.clone();
        }
    }

    let extra = if extra_slot { 1usize } else { 0usize };

    let mut eff_emblems = *emblem_counts;
    if total_emb == 0 {
        if let Some(&hi) = brain.trait_idx_by_id.get(HITMAKER_ID) {
            eff_emblems[hi] = 1;
        }
    }

    let open_bridge_pool: Vec<usize> = brain
        .champs
        .iter()
        .filter(|ch| {
            ch.slot_size == 1
                && ch.unlock_type == UnlockType::Open
                && !StaticBrain::is_mutually_excluded(unlocked, &ch.api_name)
                && ch.is_bridge
        })
        .map(|ch| ch.idx)
        .collect();

    let unlocked_plus_pool: Vec<usize> = brain
        .champs
        .iter()
        .filter(|ch| {
            ch.slot_size == 1
                && (ch.unlock_type == UnlockType::Open
                    || unlocked.contains(&ch.api_name)
                    || (ch.api_name == TRISTANA_ID && total_emb >= 2))
                && !StaticBrain::is_mutually_excluded(unlocked, &ch.api_name)
                && ch.is_bridge
        })
        .map(|ch| ch.idx)
        .collect();

    let lv7_idx = fill_to_slots_beam(&[], 7 + extra, &open_bridge_pool, &eff_emblems, brain, 32, true);
    let lv7_sum = calculate_traits_idx(&lv7_idx, &eff_emblems, brain, None, true, None);
    let lv7 = LadderStagePlan {
        level: (7 + extra) as u8,
        board_ids: lv7_idx.iter().map(|&i| brain.champs[i].api_name.clone()).collect(),
        active_regular_trait_ids: lv7_sum.active_regular_ids(brain),
        note_vi: format!(
            "Mốc {} hệ (0 tướng khóa!) → nhận 2 tướng 5g + 10 vàng + Rương Trang Bị May Mắn.",
            lv7_sum.active_regular_count()
        ),
    };

    let needs_alune_warning = !has_alune && total_emb <= 1;
    let alune_hint_vi = if needs_alune_warning {
        format!(
            "⚠️ Chỉ có {} Ấn: BẮT BUỘC mở khóa Alune (kẹp 4 Heartsteel rẻ nhất: Sett · Kayn · Ezreal · K'Sante ở Cấp 7) mới phá được trần 13 hệ ở Cấp 9!",
            total_emb
        )
    } else {
        String::new()
    };

    let lv9_pool = if has_alune || total_emb >= 2 {
        &unlocked_plus_pool
    } else {
        &open_bridge_pool
    };
    let lv9_idx = fill_to_slots_beam(&[], 9 + extra, lv9_pool, &eff_emblems, brain, 48, true);
    let lv9_sum = calculate_traits_idx(&lv9_idx, &eff_emblems, brain, None, true, None);
    let lv9_note = match branch {
        TraitLadderBranch::BranchA9Pivot => format!(
            "Nhánh A: Đạt {} hệ thường → mở Smeech rồi bán tướng cầu nối, xoay sang Exodia 5g!",
            lv9_sum.active_regular_count()
        ),
        TraitLadderBranch::BranchB13JazzSmeech => {
            if lv9_sum.active_regular_count() >= 13 {
                format!(
                    "Nhánh B (Bàn lấy quà Lv9): Đạt {} hệ thường CÓ JAZZ (mở Smeech + nổ quà 13/14!). Sau đó lên Cấp 10 kẹp Smeech.",
                    lv9_sum.active_regular_count()
                )
            } else {
                format!(
                    "Nhánh B: Đạt {} hệ thường ở Lv9 — cần mở Alune hoặc thêm 1 Ấn để nổ hũ 13 rồi thả Smeech.",
                    lv9_sum.active_regular_count()
                )
            }
        }
        TraitLadderBranch::BranchCCashout13Pivot => format!(
            "Nhánh C (Bàn Lấy Quà): Cán mốc {} hệ lấy 15g + Găng Đạo Tặc Ánh Sáng + Máy Sao Chép → xoay hẳn 5g/7g!",
            lv9_sum.active_regular_count()
        ),
    };
    let lv9 = LadderStagePlan {
        level: (9 + extra) as u8,
        board_ids: lv9_idx.iter().map(|&i| brain.champs[i].api_name.clone()).collect(),
        active_regular_trait_ids: lv9_sum.active_regular_ids(brain),
        note_vi: lv9_note,
    };

    let mut lv10_pool = unlocked_plus_pool.clone();
    for special in [ALUNE_ID, TRISTANA_ID, SMEECH_ID] {
        if let Some(&i) = brain.champ_idx_by_id.get(special) {
            if !lv10_pool.contains(&i) {
                lv10_pool.push(i);
            }
        }
    }

    let lv10_idx: Vec<usize> = match branch {
        TraitLadderBranch::BranchA9Pivot => {
            let exodia = [
                "DA_Nunu19", "DA_DrMundo19", "DA_Rell19", "DA_Galio19", SMEECH_ID,
                "DA_Mel19", VLADIMIR_ID, "DA_Bard19", "DA_Zeri19", "DA_Thresh19",
            ];
            exodia
                .iter()
                .filter_map(|id| brain.champ_idx_by_id.get(*id).copied())
                .take(10 + extra)
                .collect()
        }
        TraitLadderBranch::BranchB13JazzSmeech => {
            let mut seed = lv9_idx.clone();
            if let Some(&si) = brain.champ_idx_by_id.get(SMEECH_ID) {
                if !seed.contains(&si) {
                    seed.push(si);
                }
            }
            fill_to_slots_beam(&seed, 10 + extra, &lv10_pool, &eff_emblems, brain, 40, true)
        }
        TraitLadderBranch::BranchCCashout13Pivot => {
            let cashout_pivot = [
                "DA_DrMundo19", "DA_Nunu19", "DA_Rell19", "DA_Thresh19", "DA_Zeri19",
                "DA_Mel19", VLADIMIR_ID, SMEECH_ID, "DA_Bard19", SONA_ID,
            ];
            cashout_pivot
                .iter()
                .filter_map(|id| brain.champ_idx_by_id.get(*id).copied())
                .take(10 + extra)
                .collect()
        }
    };
    let lv10_sum = calculate_traits_idx(&lv10_idx, &eff_emblems, brain, None, true, None);
    let lv10_note = match branch {
        TraitLadderBranch::BranchA9Pivot => "Bàn Xoay Cuối Exodia 5g/7g sau khi lấy quà mốc 9 hệ.",
        TraitLadderBranch::BranchB13JazzSmeech => "Đánh Thẳng Jazz Smeech: giữ 13–14 hệ thường + Smeech Carry cuối trận!",
        TraitLadderBranch::BranchCCashout13Pivot => "Bàn Xoay Sau Nổ Hũ 13 (dùng Găng AS + Máy Sao Chép chốt 5g/7g 2★).",
    };
    let lv10 = LadderStagePlan {
        level: (10 + extra) as u8,
        board_ids: lv10_idx.iter().map(|&i| brain.champs[i].api_name.clone()).collect(),
        active_regular_trait_ids: lv10_sum.active_regular_ids(brain),
        note_vi: lv10_note.to_string(),
    };

    let branch_action_vi = match branch {
        TraitLadderBranch::BranchA9Pivot => "Nhánh A: Chốt mốc 9 ở Lv7/8 → mở Smeech → xả cầu nối xoay Exodia.".to_string(),
        TraitLadderBranch::BranchB13JazzSmeech => "Nhánh B: KHÔNG dừng ở 10–12 hệ! Đẩy thẳng Lv9 (13–14 hệ có Jazz) → Lv10 kẹp Smeech.".to_string(),
        TraitLadderBranch::BranchCCashout13Pivot => "Nhánh C: Chạm mốc 13 nhận Găng Đạo Tặc Ánh Sáng + Máy Sao Chép → xoay 5g/7g ngay!".to_string(),
    };

    let plan = TraitLadderPlan {
        branch,
        recommended_branch: recommended,
        lv7,
        lv9,
        lv10,
        needs_alune_warning,
        alune_hint_vi,
        no_reward_10_to_12_vi: "⛔ CẤM dừng lửng ở 10–12 hệ (KHÔNG CÓ PHẦN THƯỞNG!).".to_string(),
        branch_action_vi,
    };
    if let Ok(mut guard) = cache.lock() {
        if guard.len() >= 32 {
            guard.clear();
        }
        guard.insert(cache_key, plan.clone());
    }
    plan
}
