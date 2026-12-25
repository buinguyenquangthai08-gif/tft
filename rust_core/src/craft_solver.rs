use std::collections::{BTreeMap, HashSet};

use crate::model::*;

fn can_consume(bag: &BTreeMap<String, u8>, a: &str, b: &str) -> bool {
    if a == b {
        bag.get(a).copied().unwrap_or(0) >= 2
    } else {
        bag.get(a).copied().unwrap_or(0) >= 1 && bag.get(b).copied().unwrap_or(0) >= 1
    }
}

fn consume(bag: &mut BTreeMap<String, u8>, a: &str, b: &str) {
    if a == b {
        if let Some(v) = bag.get_mut(a) {
            *v = v.saturating_sub(2);
        }
    } else {
        if let Some(v) = bag.get_mut(a) {
            *v = v.saturating_sub(1);
        }
        if let Some(v) = bag.get_mut(b) {
            *v = v.saturating_sub(1);
        }
    }
}

/// Unlimited component craft solver (handles 5x Rod + 4x BF + 3x Chain Vest etc.)
/// Strictly respects unit forbidden items, burn anti-overlap, and We Stick Together +25% AS.
pub fn solve_crafts(
    comp: &CompSpec,
    final_board_ids: &HashSet<String>,
    effective_items: &BTreeMap<String, u8>,
    we_stick_together_as: bool,
    brain: &StaticBrain,
) -> CraftPlan {
    let mut bag: BTreeMap<String, u8> = BTreeMap::new();
    let mut owned_full: HashSet<String> = HashSet::new();

    for (id, &cnt) in effective_items {
        if cnt == 0 {
            continue;
        }
        if let Some(info) = brain.item(id) {
            if info.category == ItemCategory::Component {
                *bag.entry(id.clone()).or_insert(0) = bag.get(id).copied().unwrap_or(0).saturating_add(cnt);
            } else {
                owned_full.insert(id.clone());
            }
        }
    }

    let has_team_burn = owned_full.iter().any(|id| BURN_ITEMS.contains(&id.as_str()))
        || final_board_ids.iter().any(|uid| {
            brain
                .unit_rule_by_id
                .get(uid)
                .map_or(false, |r| r.tags.iter().any(|t| t == "BUILT_IN_BURN"))
        });
    let mut crafted_burn = has_team_burn;
    let mut suggestions = Vec::new();

    // Pass 1: BiS recommendations on comp.core_items_by_unit
    for (unit_id, rec_items) in &comp.core_items_by_unit {
        if !final_board_ids.contains(unit_id) && brain.champ(unit_id).is_none() {
            continue;
        }
        let forb: HashSet<&str> = brain
            .unit_rule_by_id
            .get(unit_id)
            .map(|r| r.forbidden_items.iter().map(|s| s.as_str()).collect())
            .unwrap_or_default();
        let unit_name = brain
            .champ(unit_id)
            .map(|c| c.name_vi.clone())
            .unwrap_or_else(|| unit_id.clone());

        for item_id in rec_items {
            if forb.contains(item_id.as_str()) || owned_full.contains(item_id) {
                continue;
            }
            if crafted_burn && BURN_ITEMS.contains(&item_id.as_str()) {
                continue;
            }
            if we_stick_together_as && item_id == "DA_GuinsoosRageblade" {
                continue;
            }
            let Some(info) = brain.item(item_id) else {
                continue;
            };
            if info.recipe.len() != 2 {
                continue;
            }
            let (a, b) = (&info.recipe[0], &info.recipe[1]);
            if can_consume(&bag, a, b) {
                consume(&mut bag, a, b);
                owned_full.insert(item_id.clone());
                if BURN_ITEMS.contains(&item_id.as_str()) {
                    crafted_burn = true;
                }
                suggestions.push(CraftSuggestion {
                    item_id: item_id.clone(),
                    item_name_vi: info.name_vi.clone(),
                    target_unit_id: unit_id.clone(),
                    target_unit_name_vi: unit_name.clone(),
                    comp_a_name_vi: brain.item(a).map(|x| x.name_vi.clone()).unwrap_or_else(|| a.clone()),
                    comp_b_name_vi: brain.item(b).map(|x| x.name_vi.clone()).unwrap_or_else(|| b.clone()),
                    is_bis: true,
                });
            }
        }
    }

    // Pass 2: Flexible non-forbidden crafts for remaining pairs
    let main_carry_id = comp.final_board.iter().find(|m| m.role == "CARRY").map(|m| m.api_name.as_str());
    let main_tank_id = comp.final_board.iter().find(|m| m.role == "TANK").map(|m| m.api_name.as_str());
    let carry_forb: HashSet<&str> = main_carry_id
        .and_then(|id| brain.unit_rule_by_id.get(id))
        .map(|r| r.forbidden_items.iter().map(|s| s.as_str()).collect())
        .unwrap_or_default();
    let tank_forb: HashSet<&str> = main_tank_id
        .and_then(|id| brain.unit_rule_by_id.get(id))
        .map(|r| r.forbidden_items.iter().map(|s| s.as_str()).collect())
        .unwrap_or_default();

    let safe_flex: &[&str] = &[
        "DA_WarmogsArmor",
        "DA_GargoyleStoneplate",
        "DA_DragonsClaw",
        "DA_BrambleVest",
        "DA_JeweledGauntlet",
        "DA_InfinityEdge",
        "DA_SpearOfShojin",
        "DA_GiantSlayer",
        "DA_RabadonsDeathcap",
        "DA_Deathblade",
        "DA_StrikersFlail",
        "DA_EdgeOfNight",
        "DA_SpiritVisage",
        "DA_ProtectorsVow",
        "DA_HandOfJustice",
        "DA_TitansResolve",
        "DA_KrakensFury",
        "DA_BlueBuff",
        "DA_Bloodthirster",
        "DA_HextechGunblade",
        "DA_Morellonomicon",
        "DA_SunfireCape",
        "DA_RedBuff",
        "DA_Evenshroud",
        "DA_IonicSpark",
    ];
    let tank_items: &[&str] = &[
        "DA_WarmogsArmor",
        "DA_GargoyleStoneplate",
        "DA_DragonsClaw",
        "DA_BrambleVest",
        "DA_SpiritVisage",
        "DA_ProtectorsVow",
        "DA_SunfireCape",
        "DA_Evenshroud",
        "DA_IonicSpark",
    ];

    loop {
        let mut crafted_any = false;
        for &iid in safe_flex {
            if we_stick_together_as && iid == "DA_GuinsoosRageblade" {
                continue;
            }
            let Some(info) = brain.item(iid) else {
                continue;
            };
            if info.recipe.len() != 2 {
                continue;
            }
            let (a, b) = (&info.recipe[0], &info.recipe[1]);
            if !can_consume(&bag, a, b) {
                continue;
            }
            if crafted_burn && BURN_ITEMS.contains(&iid) {
                continue;
            }
            let is_tank = tank_items.contains(&iid);
            let target_id = if is_tank { main_tank_id } else { main_carry_id };
            let forb = if is_tank { &tank_forb } else { &carry_forb };
            if forb.contains(iid) {
                continue;
            }
            consume(&mut bag, a, b);
            if BURN_ITEMS.contains(&iid) {
                crafted_burn = true;
            }
            suggestions.push(CraftSuggestion {
                item_id: info.api_name.clone(),
                item_name_vi: info.name_vi.clone(),
                target_unit_id: target_id.unwrap_or("").to_string(),
                target_unit_name_vi: target_id
                    .and_then(|id| brain.champ(id))
                    .map(|c| c.name_vi.clone())
                    .unwrap_or_else(|| "Đội hình".to_string()),
                comp_a_name_vi: brain.item(a).map(|x| x.name_vi.clone()).unwrap_or_else(|| a.clone()),
                comp_b_name_vi: brain.item(b).map(|x| x.name_vi.clone()).unwrap_or_else(|| b.clone()),
                is_bis: false,
            });
            crafted_any = true;
            break;
        }
        if !crafted_any {
            break;
        }
    }

    let leftovers: BTreeMap<String, u8> = bag.into_iter().filter(|&(_, v)| v > 0).collect();

    let mut needed: BTreeMap<String, i32> = BTreeMap::new();
    for (uid, rec_items) in &comp.core_items_by_unit {
        let forb: HashSet<&str> = brain
            .unit_rule_by_id
            .get(uid)
            .map(|r| r.forbidden_items.iter().map(|s| s.as_str()).collect())
            .unwrap_or_default();
        for iid in rec_items {
            if owned_full.contains(iid) || forb.contains(iid.as_str()) {
                continue;
            }
            if let Some(info) = brain.item(iid) {
                for cid in &info.recipe {
                    *needed.entry(cid.clone()).or_insert(0) += 1;
                }
            }
        }
    }

    let mut pick_list: Vec<(String, i32)> = needed
        .iter()
        .map(|(cid, &need)| {
            let left = leftovers.get(cid).copied().unwrap_or(0) as i32;
            (cid.clone(), need - left * 2)
        })
        .collect();
    pick_list.sort_by(|a, b| b.1.cmp(&a.1));
    let carousel_pick: Vec<String> = pick_list
        .into_iter()
        .take(3)
        .filter_map(|(cid, _)| brain.item(&cid).map(|i| i.name_vi.clone()))
        .collect();

    let mut avoid_list: Vec<String> = Vec::new();
    let mut left_sorted: Vec<(&String, &u8)> = leftovers.iter().filter(|&(_, &v)| v >= 2).collect();
    left_sorted.sort_by(|a, b| b.1.cmp(a.1));
    for (cid, _) in left_sorted {
        if let Some(info) = brain.item(cid) {
            if !avoid_list.contains(&info.name_vi) {
                avoid_list.push(info.name_vi.clone());
            }
        }
    }
    if avoid_list.is_empty() {
        if let Some((cid, &qty)) = leftovers.iter().max_by_key(|&(_, v)| *v) {
            if qty >= 1 && needed.get(cid).copied().unwrap_or(0) == 0 {
                if let Some(info) = brain.item(cid) {
                    avoid_list.push(info.name_vi.clone());
                }
            }
        }
    }
    avoid_list.truncate(3);

    CraftPlan {
        craft_now: suggestions,
        leftovers,
        carousel_pick,
        carousel_avoid: avoid_list,
    }
}
