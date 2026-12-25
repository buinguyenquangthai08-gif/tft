use crate::model::{StaticBrain, MAX_TRAITS};

#[derive(Debug, Clone, Copy)]
pub struct TraitSummary {
    pub counts: [u8; MAX_TRAITS],
    pub active_regular_mask: u64,
    pub active_unique_mask: u64,
    pub total_slots_used: u8,
}

impl TraitSummary {
    #[inline(always)]
    pub fn active_regular_count(&self) -> u32 {
        self.active_regular_mask.count_ones()
    }

    pub fn active_regular_ids(&self, brain: &StaticBrain) -> Vec<String> {
        let mut out = Vec::with_capacity(self.active_regular_count() as usize);
        let mut m = self.active_regular_mask;
        while m != 0 {
            let i = m.trailing_zeros() as usize;
            m &= m - 1;
            if let Some(t) = brain.traits.get(i) {
                out.push(t.id.clone());
            }
        }
        out.sort();
        out
    }

    pub fn active_unique_ids(&self, brain: &StaticBrain) -> Vec<String> {
        let mut out = Vec::with_capacity(self.active_unique_mask.count_ones() as usize);
        let mut m = self.active_unique_mask;
        while m != 0 {
            let i = m.trailing_zeros() as usize;
            m &= m - 1;
            if let Some(t) = brain.traits.get(i) {
                out.push(t.id.clone());
            }
        }
        out.sort();
        out
    }
}

/// Pure stack-allocated bitmask trait calculator (0 heap allocations!).
/// - Strictly separates regular traits from unique traits (Jazz / Smeech / Trait Ladder).
/// - Computes K/DA by total star levels.
/// - Counts Baron Nashor as 2 slots.
/// - Supports Sona Producer (+1 chosen regular trait).
pub fn calculate_traits_idx(
    champ_indices: &[usize],
    emblem_counts: &[u8; MAX_TRAITS],
    brain: &StaticBrain,
    owned_stars_by_idx: Option<&[u8]>,
    assume_kda_two_star: bool,
    sona_extra_trait_idx: Option<usize>,
) -> TraitSummary {
    let mut counts = *emblem_counts;
    let mut seen_lo: u64 = 0;
    let mut seen_hi: u64 = 0;
    let mut slots: u8 = 0;
    let mut has_sona = false;

    for &ci in champ_indices {
        if ci < 64 {
            let bit = 1u64 << ci;
            if (seen_lo & bit) != 0 {
                continue;
            }
            seen_lo |= bit;
        } else {
            let bit = 1u64 << (ci - 64);
            if (seen_hi & bit) != 0 {
                continue;
            }
            seen_hi |= bit;
        }
        let ch = &brain.champs[ci];
        slots = slots.saturating_add(ch.slot_size);
        if ch.api_name == crate::model::SONA_ID {
            has_sona = true;
        }
        let stars = if let Some(arr) = owned_stars_by_idx {
            let s = arr.get(ci).copied().unwrap_or(0);
            if s > 0 {
                s
            } else if assume_kda_two_star {
                2
            } else {
                1
            }
        } else if assume_kda_two_star {
            2
        } else {
            1
        };

        for &ti in &ch.trait_indices {
            if ti < MAX_TRAITS {
                let add = if brain.traits[ti].counts_by_star_level {
                    stars
                } else {
                    1
                };
                counts[ti] = counts[ti].saturating_add(add);
            }
        }
    }

    if has_sona {
        if let Some(ti) = sona_extra_trait_idx {
            if ti < MAX_TRAITS && !brain.traits[ti].is_unique {
                counts[ti] = counts[ti].saturating_add(1);
            }
        }
    }

    let mut active_reg: u64 = 0;
    let mut active_uniq: u64 = 0;
    for t in &brain.traits {
        if t.idx < MAX_TRAITS && t.first_bp > 0 && counts[t.idx] >= t.first_bp {
            if t.is_unique {
                active_uniq |= 1u64 << t.idx;
            } else {
                active_reg |= 1u64 << t.idx;
            }
        }
    }

    TraitSummary {
        counts,
        active_regular_mask: active_reg,
        active_unique_mask: active_uniq,
        total_slots_used: slots,
    }
}

#[inline(always)]
pub fn active_breakpoint(bps: &[u8], count: u8) -> u8 {
    let mut best = 0u8;
    for &b in bps {
        if count >= b && b > best {
            best = b;
        }
    }
    best
}

#[inline(always)]
pub fn next_breakpoint(bps: &[u8], count: u8) -> Option<u8> {
    bps.iter().copied().filter(|&b| b > count).min()
}

/// Counts active regular traits from a stack count array without re-iterating champions.
#[inline(always)]
pub fn count_active_regular(counts: &[u8; MAX_TRAITS], brain: &StaticBrain) -> u32 {
    let mut reg_active: u64 = 0;
    for t in &brain.traits {
        if !t.is_unique && t.idx < MAX_TRAITS && t.first_bp > 0 && counts[t.idx] >= t.first_bp {
            reg_active |= 1u64 << t.idx;
        }
    }
    reg_active.count_ones()
}
