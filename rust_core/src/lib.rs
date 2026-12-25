pub mod craft_solver;
pub mod data;
pub mod jni_bridge;
pub mod json;
pub mod max_trait_solver;
pub mod model;
pub mod solver;
pub mod trait_math;
pub mod vip_tools;

#[cfg(test)]
mod tests {
    use std::collections::{BTreeMap, HashSet};
    use std::time::Instant;

    use crate::craft_solver::solve_crafts;
    use crate::data::load_embedded_for_tests;
    use crate::max_trait_solver::{solve_smeech_unlock_board, solve_trait_ladder};
    use crate::model::*;
    use crate::solver::{evaluate_state_to_json, solve};
    use crate::trait_math::calculate_traits_idx;
    use crate::vip_tools::{calculate_roll_odds, predict_next_opponents};

    fn emb_array(brain: &StaticBrain, pairs: &[(&str, u8)]) -> [u8; MAX_TRAITS] {
        let mut arr = [0u8; MAX_TRAITS];
        for &(tid, cnt) in pairs {
            if let Some(&ti) = brain.trait_idx_by_id.get(tid) {
                arr[ti] = arr[ti].saturating_add(cnt);
            }
        }
        arr
    }

    #[test]
    fn test_worth_the_wait_parameterized() {
        let brain = load_embedded_for_tests();

        // 1. Worth the Wait + Ziggs -> suggests Kobuko + boosts Ziggs 3★/4★ comp
        let mut st_ziggs = GameState::default();
        st_ziggs.stage = "2-1".to_string();
        st_ziggs.augment_selections.push(AugmentSelection {
            api_name: "DA_WorththeWait".to_string(),
            param_champ_id: ZIGGS_ID.to_string(),
            ..Default::default()
        });
        let (top_ziggs, eff_z) = solve(&st_ziggs, &brain);
        let z_comp = &brain.comps[top_ziggs[0].comp_idx];
        assert!(
            eff_z.hints_vi.iter().any(|h| h.contains("Kobuko")),
            "Ziggs Worth the Wait must suggest free Kobuko unlock! Got: {:?}",
            eff_z.hints_vi
        );
        assert!(
            top_ziggs[0].final_board.iter().any(|u| u.api_name == ZIGGS_ID),
            "Top 1 comp for Ziggs must contain Ziggs, got {}",
            z_comp.id
        );

        // 2. Worth the Wait + Katarina -> pushes Katarina Classical/Slayer comp to #1 (distinct from Ziggs!)
        let mut st_kat = GameState::default();
        st_kat.stage = "2-1".to_string();
        st_kat.augment_selections.push(AugmentSelection {
            api_name: "DA_WorththeWait".to_string(),
            param_champ_id: "DA_Katarina19".to_string(),
            ..Default::default()
        });
        let (top_kat, _) = solve(&st_kat, &brain);
        let kat_comp = &brain.comps[top_kat[0].comp_idx];
        assert_ne!(
            kat_comp.id, z_comp.id,
            "Katarina and Ziggs Worth the Wait must produce distinct #1 comps!"
        );
        assert_eq!(
            kat_comp.id, "reroll_katarina_classical_slayer",
            "Katarina Worth the Wait should rank Katarina reroll #1, got {}",
            kat_comp.id
        );

        // 3. Worth the Wait II + Qiyana -> pushes Qiyana Reroll to #1
        let mut st_qiyana = GameState::default();
        st_qiyana.stage = "2-1".to_string();
        st_qiyana.augment_selections.push(AugmentSelection {
            api_name: "DA_WorththeWaitII".to_string(),
            param_champ_id: "DA_Qiyana19".to_string(),
            ..Default::default()
        });
        let (top_q, _) = solve(&st_qiyana, &brain);
        assert_eq!(
            brain.comps[top_q[0].comp_idx].id, "reroll_qiyana_td_renegade",
            "Qiyana Worth the Wait II should rank Qiyana reroll #1, got {}",
            brain.comps[top_q[0].comp_idx].id
        );
    }

    #[test]
    fn test_hero_augment_override() {
        let brain = load_embedded_for_tests();
        let mut st = GameState::default();
        st.stage = "2-1".to_string();
        st.augment_selections.push(AugmentSelection {
            api_name: "DA_Olaf19_HeroAugment".to_string(),
            param_champ_id: "DA_Olaf19".to_string(),
            ..Default::default()
        });
        let (top, _) = solve(&st, &brain);
        let comp = &brain.comps[top[0].comp_idx];
        assert_eq!(comp.id, "hero_olaf_axe_crescendo", "Hero Olaf must lock #1");
        let olaf_items = comp
            .core_items_by_unit
            .get("DA_Olaf19")
            .expect("Olaf BIS must exist");
        let pure_tank = ["DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_BrambleVest", "DA_DragonsClaw"];
        assert!(
            olaf_items.iter().all(|i| !pure_tank.contains(&i.as_str())),
            "Olaf Hero Augment BIS must be damage carry items, not pure tank: {:?}",
            olaf_items
        );
        assert!(
            top[0].forbidden_warnings.iter().any(|w| w.contains("Hero Augment") && w.contains("Olaf")),
            "Must emit Hero Augment damage override warning"
        );
    }

    #[test]
    fn test_trait_ladder_full_branches() {
        let brain = load_embedded_for_tests();
        let one_emb = emb_array(&brain, &[(HITMAKER_ID, 1)]);
        let no_unlock = HashSet::new();

        // 1 emblem, NO Alune -> Lv7 >= 9 regular traits + Alune warning naming 4 Heartsteel
        let plan_no_alune = solve_trait_ladder(&one_emb, &no_unlock, HpStatus::Healthy, false, None, &brain);
        assert!(
            plan_no_alune.lv7.active_regular_trait_ids.len() >= 9,
            "Lv7 1-emblem OPEN must hit >=9 regular traits, got {}",
            plan_no_alune.lv7.active_regular_trait_ids.len()
        );
        assert!(plan_no_alune.needs_alune_warning);
        assert!(
            plan_no_alune.alune_hint_vi.contains("Sett")
                && plan_no_alune.alune_hint_vi.contains("Kayn")
                && plan_no_alune.alune_hint_vi.contains("Ezreal")
                && plan_no_alune.alune_hint_vi.contains("K'Sante"),
            "Alune warning must name cheapest 4 Heartsteel: {}",
            plan_no_alune.alune_hint_vi
        );

        // Verify ALL 3 branches produce distinct valid plans with Alune unlocked!
        let mut with_alune = HashSet::new();
        with_alune.insert(ALUNE_ID.to_string());
        let pa = solve_trait_ladder(
            &one_emb,
            &with_alune,
            HpStatus::Healthy,
            false,
            Some(TraitLadderBranch::BranchA9Pivot),
            &brain,
        );
        let pb = solve_trait_ladder(
            &one_emb,
            &with_alune,
            HpStatus::Healthy,
            false,
            Some(TraitLadderBranch::BranchB13JazzSmeech),
            &brain,
        );
        let pc = solve_trait_ladder(
            &one_emb,
            &with_alune,
            HpStatus::Healthy,
            false,
            Some(TraitLadderBranch::BranchCCashout13Pivot),
            &brain,
        );
        assert!(
            pb.lv9.active_regular_trait_ids.len() >= 13,
            "With Alune + 1 Hitmaker emblem, Lv9 must reach >=13 regular traits, got {} ({:?})",
            pb.lv9.active_regular_trait_ids.len(),
            pb.lv9.active_regular_trait_ids
        );
        // Ensure zero unique traits leaked into regular count
        for tid in &pb.lv9.active_regular_trait_ids {
            assert!(!brain.trait_def(tid).unwrap().is_unique, "Unique trait leaked: {}", tid);
        }
        assert_ne!(pa.lv10.board_ids, pb.lv10.board_ids);
        assert_ne!(pb.lv10.board_ids, pc.lv10.board_ids);

        // Verify K/DA star-level calculation
        let kda_champs: Vec<usize> = ["DA_Kaisa19", "DA_Ahri19", "DA_SeraphineKDA19"]
            .iter()
            .filter_map(|id| brain.champ_idx_by_id.get(*id).copied())
            .collect();
        let zero_emb = [0u8; MAX_TRAITS];
        let mut star_arr = vec![1u8; brain.champs.len()];
        for &ci in &kda_champs {
            star_arr[ci] = 2;
        }
        let sum_kda = calculate_traits_idx(&kda_champs, &zero_emb, &brain, Some(&star_arr), false, None);
        if let Some(ki) = brain.kda_trait_idx {
            assert_eq!(sum_kda.counts[ki] as usize, kda_champs.len() * 2, "K/DA must count by star levels");
        }
    }

    #[test]
    fn test_smeech_unlock_all_comps() {
        let brain = load_embedded_for_tests();
        let smeech_comps: Vec<&CompSpec> = brain
            .comps
            .iter()
            .filter(|c| c.final_board.iter().any(|u| u.api_name == SMEECH_ID))
            .collect();
        assert!(!smeech_comps.is_empty(), "Must have comps containing Smeech");

        let zero = [0u8; MAX_TRAITS];
        let three_emb = emb_array(&brain, &[(HEARTSTEEL_ID, 1), (JUGGERNAUT_ID, 1), ("DA_Mosher19", 1)]);
        let unlocked = HashSet::new();

        for comp in smeech_comps {
            let cur_idx: Vec<usize> = comp
                .final_board
                .iter()
                .filter_map(|u| brain.champ_idx_by_id.get(&u.api_name).copied())
                .collect();
            for (emb, extra) in [(&zero, false), (&three_emb, false), (&three_emb, true)] {
                let plan = solve_smeech_unlock_board(&cur_idx, emb, &unlocked, extra, &brain);
                let expected_slots = 9 + if extra { 1 } else { 0 };
                assert_eq!(
                    plan.total_slots as usize, expected_slots,
                    "Comp {} extra={}: expected {} slots, got {}",
                    comp.id, extra, expected_slots, plan.total_slots
                );
                assert!(
                    plan.active_regular_trait_ids.len() >= 9,
                    "Comp {} extra={}: expected >=9 regular traits, got {}",
                    comp.id,
                    extra,
                    plan.active_regular_trait_ids.len()
                );
                for bid in &plan.board_ids {
                    let ch = brain.champ(bid).unwrap();
                    assert_eq!(
                        ch.unlock_type,
                        UnlockType::Open,
                        "Un-unlocked champ {} leaked into Smeech board for {}",
                        bid,
                        comp.id
                    );
                }
            }
        }
    }

    #[test]
    fn test_unlimited_items_and_craft_solver() {
        let brain = load_embedded_for_tests();
        let mut items = BTreeMap::new();
        items.insert("DA_Component_NeedlesslyLargeRod".to_string(), 5);
        items.insert("DA_Component_BFSword".to_string(), 4);
        items.insert("DA_Component_ChainVest".to_string(), 3);
        items.insert("DA_JeweledGauntlet".to_string(), 1);
        items.insert("DA_WarmogsArmor".to_string(), 1);
        items.insert("DA_GargoyleStoneplate".to_string(), 1);
        items.insert("DA_InfinityEdge".to_string(), 1);

        let comp = brain.comps.iter().find(|c| c.id == "nine_at_the_disco").unwrap();
        let fb: HashSet<String> = comp.final_board.iter().map(|u| u.api_name.clone()).collect();
        let plan = solve_crafts(comp, &fb, &items, false, &brain);
        assert!(
            plan.craft_now.len() >= 4,
            "With 12 components (5 Rod + 4 BF + 3 Vest), must craft >=4 items! Got {}",
            plan.craft_now.len()
        );
        // Verify Zeri forbidden Guinsoo / Last Whisper not crafted for Zeri
        let zeri_forb = &brain.unit_rule_by_id["DA_Zeri19"].forbidden_items;
        for c in &plan.craft_now {
            if c.target_unit_id == "DA_Zeri19" {
                assert!(!zeri_forb.contains(&c.item_id), "Crafted forbidden item {} on Zeri!", c.item_id);
            }
        }
        // Check exact total consumed + leftover == 12
        let leftover_total: u8 = plan.leftovers.values().sum();
        assert_eq!(plan.craft_now.len() * 2 + leftover_total as usize, 12);

        // We Stick Together suppresses Guinsoo
        let wst_plan = solve_crafts(comp, &fb, &items, true, &brain);
        assert!(wst_plan.craft_now.iter().all(|c| c.item_id != "DA_GuinsoosRageblade"));
    }

    #[test]
    fn test_emblem_swapper_and_whitelist_and_vip() {
        let brain = load_embedded_for_tests();

        // 1. 3 Emblems Heartsteel + Juggernaut + Slayer -> 0 dead emblems on #1
        let mut st = GameState::default();
        st.stage = "3-2".to_string();
        st.level = 7;
        st.emblems = vec![
            EmblemEntry { trait_id: HEARTSTEEL_ID.to_string(), kind: EmblemKind::Dummy, count: 1 },
            EmblemEntry { trait_id: JUGGERNAUT_ID.to_string(), kind: EmblemKind::Dummy, count: 1 },
            EmblemEntry { trait_id: "DA_Mosher19".to_string(), kind: EmblemKind::Loose, count: 1 },
        ];
        let (top, _) = solve(&st, &brain);
        assert_eq!(
            top[0].skipped_emblems_count, 0,
            "Top 1 comp with 3 emblems must have 0 dead emblems! Got {} on {}",
            top[0].skipped_emblems_count,
            brain.comps[top[0].comp_idx].id
        );

        // 2. Akali K/DA <-> Akali TD mutual exclusion
        let mut unlocked_kda = HashSet::new();
        unlocked_kda.insert(AKALI_KDA_ID.to_string());
        assert!(StaticBrain::is_mutually_excluded(&unlocked_kda, AKALI_TD_ID));
        assert!(!StaticBrain::is_mutually_excluded(&unlocked_kda, AKALI_KDA_ID));

        // 3. Baron Nashor = 2 slots
        let baron = brain.champ(BARON_ID).unwrap();
        assert_eq!(baron.slot_size, 2);
        let sum_baron = calculate_traits_idx(&[baron.idx], &[0u8; MAX_TRAITS], &brain, None, false, None);
        assert_eq!(sum_baron.total_slots_used, 2);

        // 4. Low HP < 35 pushes Lv<=8 comp to #1
        let mut low_hp = GameState::default();
        low_hp.stage = "4-2".to_string();
        low_hp.level = 7;
        low_hp.hp_status = HpStatus::Low;
        let (top_low, _) = solve(&low_hp, &brain);
        assert!(
            brain.comps[top_low[0].comp_idx].target_level <= 8,
            "Low HP must prioritize Lv<=8 rescue comp, got Lv{}",
            brain.comps[top_low[0].comp_idx].target_level
        );

        // 5. Matchup Tracker 4/3/2/1 exclusion (8 players -> exclude 4 -> 3 next opponents!)
        let alive = vec![1, 2, 3, 4, 5, 6, 7];
        let recent = vec![1, 2, 3, 4];
        let next = predict_next_opponents(&alive, &recent);
        assert_eq!(next, vec![5, 6, 7]);
        // After 1 elimination (7 alive -> exclude 3)
        let alive6 = vec![1, 2, 3, 4, 5, 6];
        let next_reset = predict_next_opponents(&alive6, &[]);
        assert_eq!(next_reset.len(), 6);

        // 6. Roll Odds Lv 1..11 sum = 100%
        for lv in 1..=11 {
            let sum: u32 = brain.roll_odds.odds_by_level[lv].iter().map(|&x| x as u32).sum();
            assert_eq!(sum, 100, "Level {} odds must sum to 100", lv);
        }
        let odds9 = calculate_roll_odds(9, 5, 1, 0, 0, 30, &brain.roll_odds);
        println!("Lv9 5-cost 1 copy 30g: {:.2}% (50% @ {}g, 80% @ {}g)", odds9.chance_percent, odds9.gold_for_50, odds9.gold_for_80);
        assert!(
            odds9.chance_percent > 40.0
                && odds9.chance_percent < 50.0
                && odds9.gold_for_50 >= 32
                && odds9.gold_for_50 <= 40
                && odds9.cost_slot_odd_percent == 15,
            "Unexpected Lv9 5-cost odds: {:?}",
            odds9
        );

        // 7. Benchmark evaluate_state_to_json (< 10ms target!)
        let mut bench_state = st.clone();
        bench_state.augment_selections.push(AugmentSelection {
            api_name: TRAIT_LADDER_ID.to_string(),
            param_emblems: vec![JAZZ_ID.to_string()],
            trait_ladder_branch: Some(TraitLadderBranch::BranchB13JazzSmeech),
            ..Default::default()
        });
        let t0 = Instant::now();
        let (top_std, _) = solve(&st, &brain);
        let t_cold = t0.elapsed().as_secs_f64() * 1000.0;
        let t1 = Instant::now();
        let json_std = evaluate_state_to_json(&st, &brain);
        let t_warm = t1.elapsed().as_secs_f64() * 1000.0;
        let t2 = Instant::now();
        let json_out = evaluate_state_to_json(&bench_state, &brain);
        let elapsed_ms = t2.elapsed().as_secs_f64() * 1000.0;
        let t3 = Instant::now();
        let _ = evaluate_state_to_json(&bench_state, &brain);
        let ladder_warm_ms = t3.elapsed().as_secs_f64() * 1000.0;
        println!(
            "PROFILE: 3emb_cold={:.3}ms | 3emb_warm_json={:.3}ms | ladder_cold={:.3}ms | ladder_warm_json={:.3}ms | top0={} ({}B/{}B)",
            t_cold, t_warm, elapsed_ms, ladder_warm_ms, brain.comps[top_std[0].comp_idx].id, json_std.len(), json_out.len()
        );
        assert!(json_out.contains("\"topComps\""));
        assert!(
            t_warm < 10.0 && ladder_warm_ms < 10.0,
            "Warm Rust evaluation exceeded 10ms! std={:.2}ms ladder={:.2}ms",
            t_warm, ladder_warm_ms
        );
    }
}
