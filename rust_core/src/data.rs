use std::collections::{BTreeMap, HashMap};
use std::sync::OnceLock;

use crate::json::{parse_json, Value};
use crate::model::*;

static GLOBAL_BRAIN: OnceLock<StaticBrain> = OnceLock::new();

pub fn init_global_brain(static_json: &str, meta_json: &str) -> Result<(), String> {
    if GLOBAL_BRAIN.get().is_some() {
        return Ok(());
    }
    let brain = parse_static_brain(static_json, meta_json)?;
    let _ = GLOBAL_BRAIN.set(brain);
    Ok(())
}

pub fn get_global_brain() -> Option<&'static StaticBrain> {
    GLOBAL_BRAIN.get()
}

pub fn parse_static_brain(static_json: &str, meta_json: &str) -> Result<StaticBrain, String> {
    let s_root = parse_json(static_json)?;
    let m_root = parse_json(meta_json)?;

    // 1. Traits
    let mut traits = Vec::new();
    let mut trait_idx_by_id = HashMap::new();
    let mut regular_trait_mask: u64 = 0;
    let mut unique_trait_mask: u64 = 0;
    let mut kda_trait_idx: Option<usize> = None;

    if let Some(arr) = s_root.get("traits").and_then(|v| v.as_arr()) {
        for (idx, el) in arr.iter().enumerate() {
            if idx >= MAX_TRAITS {
                break;
            }
            let id = el.get_str("id").to_string();
            let mut bps: Vec<u8> = el
                .get("breakpoints")
                .and_then(|v| v.as_arr())
                .map(|a| a.iter().filter_map(|x| x.as_i64().map(|n| n.max(0) as u8)).collect())
                .unwrap_or_default();
            bps.sort();
            let first_bp = bps.first().copied().unwrap_or(0);
            let is_unique = el.get_bool("isUnique", false);
            let counts_by_star_level = el.get_bool("countsByStarLevel", false);
            if is_unique {
                unique_trait_mask |= 1u64 << idx;
            } else {
                regular_trait_mask |= 1u64 << idx;
            }
            if id == "DA_KDA19" {
                kda_trait_idx = Some(idx);
            }
            trait_idx_by_id.insert(id.clone(), idx);
            traits.push(TraitDef {
                idx,
                id,
                name_vi: el.get_str("nameVi").to_string(),
                breakpoints: bps,
                first_bp,
                is_unique,
                counts_by_star_level,
            });
        }
    }

    // 2. Champions
    let mut champs = Vec::new();
    let mut champ_idx_by_id = HashMap::new();
    let hs_idx = trait_idx_by_id.get(HEARTSTEEL_ID).copied();
    let rnb_idx = trait_idx_by_id.get(RNB_ID).copied();

    if let Some(arr) = s_root.get("champions").and_then(|v| v.as_arr()) {
        for (idx, el) in arr.iter().enumerate() {
            let api_name = el.get_str("apiName").to_string();
            let trait_ids = el.get_str_vec("traitIds");
            let mut trait_indices = Vec::with_capacity(trait_ids.len());
            let mut reg_mask: u64 = 0;
            let mut all_mask: u64 = 0;
            for tid in &trait_ids {
                if let Some(&ti) = trait_idx_by_id.get(tid) {
                    trait_indices.push(ti);
                    all_mask |= 1u64 << ti;
                    if !traits[ti].is_unique {
                        reg_mask |= 1u64 << ti;
                    }
                }
            }
            let is_bridge = reg_mask.count_ones() >= 2
                || hs_idx.map_or(false, |i| trait_indices.contains(&i))
                || rnb_idx.map_or(false, |i| trait_indices.contains(&i));
            let slot_size = el
                .get("slotSize")
                .or_else(|| el.get("teamSize"))
                .and_then(|v| v.as_i64())
                .unwrap_or(1)
                .max(1) as u8;
            let is_tank_like = trait_ids.iter().any(|t| {
                t == JUGGERNAUT_ID || t == "DA_Bodyguard19" || t == "DA_Frontman19" || t == "DA_OceanSong19"
            });
            let is_ap_like = trait_ids.iter().any(|t| {
                t == "DA_Arcanist19" || t == "DA_Prodigy19" || t == "DA_IonicSpark19" || t == "DA_Encore19"
            });

            champ_idx_by_id.insert(api_name.clone(), idx);
            champs.push(ChampionDef {
                idx,
                api_name,
                name_vi: el.get_str("nameVi").to_string(),
                cost: el.get_i64("cost", 1).max(1) as u8,
                slot_size,
                trait_indices,
                trait_ids,
                regular_trait_mask: reg_mask,
                all_trait_mask: all_mask,
                is_bridge,
                mana: el.get_i64("mana", 0) as i32,
                unlock_type: UnlockType::from_str(el.get_str("unlockType")),
                is_tank_like,
                is_ap_like,
            });
        }
    }

    // 3. Items
    let mut items = Vec::new();
    let mut item_idx_by_id = HashMap::new();
    if let Some(arr) = s_root.get("items").and_then(|v| v.as_arr()) {
        for (idx, el) in arr.iter().enumerate() {
            let api_name = el.get_str("apiName").to_string();
            item_idx_by_id.insert(api_name.clone(), idx);
            items.push(ItemDef {
                api_name,
                name_vi: el.get_str("nameVi").to_string(),
                category: ItemCategory::from_str(el.get_str("category")),
                recipe: el.get_str_vec("recipe"),
            });
        }
    }

    // 4. Augments
    let mut augments = Vec::new();
    let mut aug_idx_by_id = HashMap::new();
    if let Some(arr) = s_root.get("augments").and_then(|v| v.as_arr()) {
        for (idx, el) in arr.iter().enumerate() {
            let api_name = el.get_str("apiName").to_string();
            let param_type = {
                let raw = el.get_str("paramType");
                if raw.is_empty() { "NONE" } else { raw }.to_string()
            };
            aug_idx_by_id.insert(api_name.clone(), idx);
            augments.push(AugmentDef {
                api_name,
                name_vi: el.get_str("nameVi").to_string(),
                tier: el.get_str("tier").to_string(),
                desc_full_vi: el.get_str("descShort").to_string(),
                tags: el.get_str_vec("tags"),
                param_type,
                param_count: el.get_i64("paramCount", 0).max(0) as usize,
                param_hero_id: el.get_str("paramHeroId").to_string(),
            });
        }
    }

    // 5. Meta Brain: Comps
    let mut comps = Vec::new();
    if let Some(arr) = m_root.get("comps").and_then(|v| v.as_arr()) {
        for el in arr {
            let mut emb_syn = BTreeMap::new();
            if let Some(obj) = el.get("emblemSynergies").and_then(|v| v.as_obj()) {
                for (k, v) in obj {
                    emb_syn.insert(k.clone(), v.as_i64().unwrap_or(0) as i32);
                }
            }
            let mut core_items = BTreeMap::new();
            if let Some(obj) = el.get("coreItemsByUnit").and_then(|v| v.as_obj()) {
                for (k, v) in obj {
                    let list = v
                        .as_arr()
                        .map(|a| a.iter().filter_map(|x| x.as_str().map(|s| s.to_string())).collect())
                        .unwrap_or_default();
                    core_items.insert(k.clone(), list);
                }
            }
            let mut final_board = Vec::new();
            if let Some(barr) = el.get("finalBoard").and_then(|v| v.as_arr()) {
                for u in barr {
                    final_board.push(BoardMemberSpec {
                        api_name: u.get_str("apiName").to_string(),
                        role: {
                            let r = u.get_str("role");
                            if r.is_empty() { "SUPPORT" } else { r }.to_string()
                        },
                        priority: u.get_i64("priority", 5) as i32,
                        swappable: u.get_bool("swappable", false),
                    });
                }
            }
            let sg = el.get("stageGuides");
            comps.push(CompSpec {
                id: el.get_str("id").to_string(),
                name_vi: el.get_str("nameVi").to_string(),
                playstyle: Playstyle::from_str(el.get_str("playstyle")),
                tier: el.get_str("tier").to_string(),
                avg_placement: el.get_f64("avgPlacement", 4.0),
                top1_rate: el.get_f64("top1Rate", 15.0),
                target_level: el.get_i64("targetLevel", 8).max(1) as u8,
                level8_board: el.get_str_vec("level8Board"),
                final_board,
                core_traits: el.get_str_vec("coreTraits"),
                emblem_synergies: emb_syn,
                preferred_augment_tags: el.get_str_vec("preferredAugmentTags"),
                core_items_by_unit: core_items,
                positioning_tips: el.get_str_vec("positioningTips"),
                stage_2: sg.map(|v| v.get_str("stage2")).unwrap_or("").to_string(),
                stage_3: sg.map(|v| v.get_str("stage3")).unwrap_or("").to_string(),
                stage_4: sg.map(|v| v.get_str("stage4")).unwrap_or("").to_string(),
                stage_5: sg.map(|v| v.get_str("stage5")).unwrap_or("").to_string(),
                low_hp_pivot: sg.map(|v| v.get_str("lowHpPivot")).unwrap_or("").to_string(),
            });
        }
    }

    // 6. Unlock guides
    let mut unlock_by_id = HashMap::new();
    if let Some(arr) = m_root.get("unlockGuide").and_then(|v| v.as_arr()) {
        for el in arr {
            let api_name = el.get_str("apiName").to_string();
            unlock_by_id.insert(
                api_name.clone(),
                UnlockGuide {
                    api_name,
                    unlock_type: UnlockType::from_str(el.get_str("unlockType")),
                    min_level: el.get_i64("minLevel", 7) as u8,
                    condition_vi: el.get_str("conditionVi").to_string(),
                    cheapest_trick_vi: el.get_str("cheapestTrickVi").to_string(),
                    recommended_stage: el.get_str("recommendedStage").to_string(),
                },
            );
        }
    }

    // 7. Augment ratings
    let mut aug_rating_by_id = HashMap::new();
    if let Some(arr) = m_root.get("augmentRatings").and_then(|v| v.as_arr()) {
        for el in arr {
            let api_name = el.get_str("apiName").to_string();
            let mut scores_by_stage = BTreeMap::new();
            if let Some(obj) = el.get("scoresByStage").and_then(|v| v.as_obj()) {
                for (k, v) in obj {
                    scores_by_stage.insert(k.clone(), v.as_i64().unwrap_or(75) as i32);
                }
            }
            aug_rating_by_id.insert(
                api_name.clone(),
                AugmentRating {
                    api_name,
                    scores_by_stage,
                    synergy_tags: el.get_str_vec("synergyTags"),
                    reason_vi: el.get_str("reasonVi").to_string(),
                },
            );
        }
    }

    // 8. Unit & Trait Anti-Overlap rules
    let mut unit_rule_by_id = HashMap::new();
    if let Some(arr) = m_root.get("unitAntiOverlapRules").and_then(|v| v.as_arr()) {
        for el in arr {
            let api_name = el.get_str("apiName").to_string();
            unit_rule_by_id.insert(
                api_name.clone(),
                UnitRule {
                    api_name,
                    tags: el.get_str_vec("tags"),
                    forbidden_items: el.get_str_vec("forbiddenItems"),
                    notes_vi: el.get_str("notesVi").to_string(),
                },
            );
        }
    }
    let mut trait_rules = Vec::new();
    if let Some(arr) = m_root.get("traitAntiOverlapRules").and_then(|v| v.as_arr()) {
        for el in arr {
            trait_rules.push(TraitRule {
                trait_id: el.get_str("traitId").to_string(),
                min_count: el.get_i64("minCount", 3).max(1) as u8,
                tags: el.get_str_vec("tags"),
                forbidden_items: el.get_str_vec("forbiddenItems"),
                notes_vi: el.get_str("notesVi").to_string(),
            });
        }
    }

    // 9. Encounters
    let mut encounter_by_id = HashMap::new();
    if let Some(arr) = m_root.get("openEncounters").and_then(|v| v.as_arr()) {
        for el in arr {
            let id = el.get_str("id").to_string();
            encounter_by_id.insert(
                id.clone(),
                EncounterDef {
                    id,
                    label_vi: el.get_str("labelVi").to_string(),
                    tags: el.get_str_vec("tags"),
                },
            );
        }
    }

    // 10. Prismatic Tour Quests
    let mut prismatic_quests = Vec::new();
    if let Some(arr) = m_root.get("prismaticTourQuests").and_then(|v| v.as_arr()) {
        for el in arr {
            prismatic_quests.push(PrismaticQuestDef {
                augment_prefix: el.get_str("augmentPrefix").to_string(),
                trait_id: el.get_str("traitId").to_string(),
                name_vi: el.get_str("nameVi").to_string(),
                requirements_vi: el.get_str("requirementsVi").to_string(),
                tip_vi: el.get_str("tipVi").to_string(),
            });
        }
    }

    // 11. Roll Odds Table
    let mut bag_sizes = BTreeMap::new();
    let mut champs_per_cost = BTreeMap::new();
    let mut odds_by_level = [
        [0u8; 5],
        [100, 0, 0, 0, 0],
        [100, 0, 0, 0, 0],
        [75, 25, 0, 0, 0],
        [55, 30, 15, 0, 0],
        [45, 33, 20, 2, 0],
        [30, 40, 25, 5, 0],
        [16, 30, 43, 10, 1],
        [15, 20, 32, 30, 3],
        [10, 17, 25, 33, 15],
        [5, 10, 20, 40, 25],
        [1, 2, 12, 50, 35],
    ];
    if let Some(ro) = m_root.get("rollOddsTable") {
        if let Some(obj) = ro.get("bagSizes").and_then(|v| v.as_obj()) {
            for (k, v) in obj {
                if let Ok(cost) = k.parse::<u8>() {
                    bag_sizes.insert(cost, v.as_i64().unwrap_or(9) as i32);
                }
            }
        }
        if let Some(obj) = ro.get("champsPerCost").and_then(|v| v.as_obj()) {
            for (k, v) in obj {
                if let Ok(cost) = k.parse::<u8>() {
                    champs_per_cost.insert(cost, v.as_i64().unwrap_or(15) as i32);
                }
            }
        }
        if let Some(obj) = ro.get("oddsByLevel").and_then(|v| v.as_obj()) {
            for (k, v) in obj {
                if let (Ok(lv), Some(arr)) = (k.parse::<usize>(), v.as_arr()) {
                    if (1..=11).contains(&lv) && arr.len() == 5 {
                        for i in 0..5 {
                            odds_by_level[lv][i] = arr[i].as_i64().unwrap_or(0) as u8;
                        }
                    }
                }
            }
        }
    }

    Ok(StaticBrain {
        traits,
        trait_idx_by_id,
        regular_trait_mask,
        unique_trait_mask,
        kda_trait_idx,
        champs,
        champ_idx_by_id,
        items,
        item_idx_by_id,
        augments,
        aug_idx_by_id,
        comps,
        unlock_by_id,
        aug_rating_by_id,
        unit_rule_by_id,
        trait_rules,
        encounter_by_id,
        prismatic_quests,
        roll_odds: RollOddsTable {
            bag_sizes,
            champs_per_cost,
            odds_by_level,
        },
    })
}

pub fn parse_game_state(json: &str) -> Result<GameState, String> {
    let v: Value = parse_json(json)?;
    let mut emblems = Vec::new();
    if let Some(arr) = v.get("emblems").and_then(|x| x.as_arr()) {
        for el in arr {
            let tid = el.get_str("traitId").to_string();
            let cnt = el.get_i64("count", 1).max(0) as u8;
            if !tid.is_empty() && cnt > 0 {
                emblems.push(EmblemEntry {
                    trait_id: tid,
                    kind: EmblemKind::from_str(el.get_str("kind")),
                    count: cnt,
                });
            }
        }
    }

    let mut augment_selections = Vec::new();
    if let Some(arr) = v.get("augmentSelections").and_then(|x| x.as_arr()) {
        for el in arr {
            let api_name = el.get_str("apiName").to_string();
            if api_name.is_empty() {
                continue;
            }
            augment_selections.push(AugmentSelection {
                api_name,
                param_champ_id: el.get_str("paramChampId").to_string(),
                param_champ2_id: el.get_str("paramChamp2Id").to_string(),
                param_emblems: el.get_str_vec("paramEmblems"),
                param_artifact_id: el.get_str("paramArtifactId").to_string(),
                trait_ladder_branch: TraitLadderBranch::from_str(el.get_str("traitLadderBranch")),
                trait_ladder_rung: el.get_i64("traitLadderRung", 0) as i32,
            });
        }
    } else {
        for id in v.get_str_vec("augmentIds") {
            augment_selections.push(AugmentSelection {
                api_name: id,
                ..Default::default()
            });
        }
    }

    let unlocked_champs = v.get_str_vec("unlockedChampIds").into_iter().collect();
    let mut owned_champs = BTreeMap::new();
    if let Some(obj) = v.get("ownedChamps").and_then(|x| x.as_obj()) {
        for (k, val) in obj {
            let stars = val.as_i64().unwrap_or(0).clamp(0, 4) as u8;
            if stars > 0 {
                owned_champs.insert(k.clone(), stars);
            }
        }
    }
    let mut item_counts = BTreeMap::new();
    if let Some(obj) = v.get("itemCounts").and_then(|x| x.as_obj()) {
        for (k, val) in obj {
            let cnt = val.as_i64().unwrap_or(0).clamp(0, 99) as u8;
            if cnt > 0 {
                item_counts.insert(k.clone(), cnt);
            }
        }
    }

    Ok(GameState {
        stage: {
            let s = v.get_str("stage");
            if s.is_empty() { "2-1" } else { s }.to_string()
        },
        level: v.get_i64("level", 4).clamp(1, 11) as u8,
        hp_status: HpStatus::from_str(v.get_str("hpStatus")),
        streak: v.get_str("streak").to_string(),
        gold_bucket: v.get_str("goldBucket").to_string(),
        extra_slot: v.get_bool("extraSlot", false),
        econ_rich: v.get_bool("econRich", false),
        encounter_id: {
            let s = v.get_str("encounterId");
            if s.is_empty() { "normal" } else { s }.to_string()
        },
        trait_ladder_branch: TraitLadderBranch::from_str(v.get_str("traitLadderBranch")),
        sona_extra_trait_id: v.get_str("sonaExtraTraitId").to_string(),
        emblems,
        augment_selections,
        unlocked_champs,
        owned_champs,
        item_counts,
        compare_augment_ids: v.get_str_vec("compareAugmentIds"),
        compare_artifact_ids: v.get_str_vec("compareArtifactIds"),
        compare_radiant_ids: v.get_str_vec("compareRadiantIds"),
        limit: v.get_i64("limit", 3).clamp(1, 5) as usize,
    })
}

#[cfg(test)]
pub fn load_embedded_for_tests() -> StaticBrain {
    let s = include_str!("../../data/tft_static.min.json");
    let m = include_str!("../../data/tft_meta_brain.json");
    parse_static_brain(s, m).expect("embedded Set 19 data must parse cleanly")
}
