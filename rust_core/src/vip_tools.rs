use crate::model::{RollOddsResult, RollOddsTable};

/// Exact Dynamic Programming hypergeometric Roll Odds Calculator (Lv 1–11, 1g–7g).
/// 7-cost champions share the 5-cost shop odds slot per Set 19 rules.
pub fn calculate_roll_odds(
    level: u8,
    cost: u8,
    target_copies: u8,
    owned_copies: i32,
    contested_copies: i32,
    gold_to_roll: i32,
    table: &RollOddsTable,
) -> RollOddsResult {
    let lv = level.clamp(1, 11);
    let c = if cost == 7 { 7 } else { cost.clamp(1, 5) };
    let bag_size = table
        .bag_sizes
        .get(&c)
        .copied()
        .unwrap_or(match c {
            1 => 30,
            2 => 25,
            3 => 18,
            4 => 10,
            _ => 9,
        });
    let remaining = (bag_size - owned_copies - contested_copies).max(0);
    let need = target_copies.max(1) as usize;

    let row = table.odds_by_level[lv as usize];
    let slot_col = if c == 7 { 4 } else { (c - 1) as usize };
    let tier_odd_pct = row[slot_col];

    if (remaining as usize) < need || tier_odd_pct == 0 {
        return RollOddsResult {
            level: lv,
            cost: c,
            chance_percent: 0.0,
            gold_for_50: -1,
            gold_for_80: -1,
            remaining_in_bag: remaining,
            cost_slot_odd_percent: tier_odd_pct,
        };
    }

    let default_per_cost = |cc: u8| match cc {
        1 => 15,
        2 => 18,
        3 => 16,
        4 => 22,
        5 => 19,
        _ => 4,
    };
    let num_champs = if c == 7 {
        table.champs_per_cost.get(&5).copied().unwrap_or(default_per_cost(5))
            + table.champs_per_cost.get(&7).copied().unwrap_or(default_per_cost(7))
    } else {
        table.champs_per_cost.get(&c).copied().unwrap_or(default_per_cost(c))
    };
    let total_tier_pool = (num_champs * bag_size - owned_copies - contested_copies).max(remaining);

    let max_rolls = (gold_to_roll / 2).max(0) as usize;
    let max_search_rolls = max_rolls.max(250);
    let max_slots = max_search_rolls * 5;
    let tier_prob = (tier_odd_pct as f64) / 100.0;

    let mut dp = vec![0.0f64; need + 1];
    let mut next = vec![0.0f64; need + 1];
    dp[0] = 1.0;

    let mut chance_at_budget = 0.0f64;
    let mut gold_50 = -1i32;
    let mut gold_80 = -1i32;

    for slot in 1..=max_slots {
        next.fill(0.0);
        next[need] = dp[need];
        for k in 0..need {
            if dp[k] <= 0.0 {
                continue;
            }
            let rem_target = (remaining - k as i32).max(0) as f64;
            let rem_total = (total_tier_pool - k as i32).max(1) as f64;
            let p_hit = tier_prob * (rem_target / rem_total);
            next[k] += dp[k] * (1.0 - p_hit);
            next[(k + 1).min(need)] += dp[k] * p_hit;
        }
        std::mem::swap(&mut dp, &mut next);

        if slot % 5 == 0 {
            let roll_num = slot / 5;
            let p_success = dp[need];
            if roll_num == max_rolls {
                chance_at_budget = p_success * 100.0;
            }
            if gold_50 < 0 && p_success >= 0.50 {
                gold_50 = (roll_num * 2) as i32;
            }
            if gold_80 < 0 && p_success >= 0.80 {
                gold_80 = (roll_num * 2) as i32;
            }
            if roll_num >= max_rolls && gold_50 >= 0 && gold_80 >= 0 {
                break;
            }
        }
    }

    RollOddsResult {
        level: lv,
        cost: c,
        chance_percent: chance_at_budget.clamp(0.0, 100.0),
        gold_for_50: gold_50,
        gold_for_80: gold_80,
        remaining_in_bag: remaining,
        cost_slot_odd_percent: tier_odd_pct,
    }
}

/// Predicts likely next opponents using official TFT 4/3/2/1 matchmaking exclusion rules.
/// Resets pool window after an elimination event (handled by passing `recent_faced_since_elim`).
pub fn predict_next_opponents(
    alive_ids: &[i32],
    recent_faced_since_elim: &[i32],
) -> Vec<i32> {
    let total_players = alive_ids.len() + 1; // + self
    let exclude_count = match total_players {
        8.. => 4,
        7 => 3,
        6 => 2,
        5 => 1,
        _ => 0,
    };
    let mut blocked: Vec<i32> = recent_faced_since_elim
        .iter()
        .rev()
        .copied()
        .filter(|id| alive_ids.contains(id))
        .take(exclude_count)
        .collect();
    let candidates: Vec<i32> = alive_ids
        .iter()
        .copied()
        .filter(|id| !blocked.contains(id))
        .collect();
    if candidates.is_empty() {
        blocked.clear();
        return alive_ids.to_vec();
    }
    candidates
}
