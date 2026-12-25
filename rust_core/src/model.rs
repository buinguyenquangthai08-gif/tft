use std::collections::{BTreeMap, HashMap};

pub const MAX_TRAITS: usize = 64;
pub const AKALI_KDA_ID: &str = "DA_AkaliKDA19";
pub const AKALI_TD_ID: &str = "DA_Akali_TrueDamage19";
pub const SMEECH_ID: &str = "DA_Smeech19";
pub const ALUNE_ID: &str = "DA_Alune19";
pub const TRISTANA_ID: &str = "DA_Tristana19";
pub const SONA_ID: &str = "DA_Sona19";
pub const BARON_ID: &str = "DA_BaronNashor19";
pub const VLADIMIR_ID: &str = "DA_Vladimir19";
pub const ZIGGS_ID: &str = "DA_Ziggs19";
pub const KOBUKO_ID: &str = "DA_Kobuko19";
pub const ANNIE_ID: &str = "DA_Annie19";
pub const TIBBERS_ID: &str = "DA_Tibbers19";
pub const XAYAH_ID: &str = "DA_Xayah19";
pub const HEARTSTEEL_ID: &str = "DA_Heartsteel19";
pub const RNB_ID: &str = "DA_RnB19";
pub const JAZZ_ID: &str = "DA_Jazz19";
pub const JUGGERNAUT_ID: &str = "DA_Juggernaut19";
pub const HITMAKER_ID: &str = "DA_Hitmaker19";
pub const WE_STICK_TOGETHER_ID: &str = "DA_WeStickTogether";
pub const TRAIT_LADDER_ID: &str = "DA_TraitLadder";
pub const DUPLICATOR_DEAL_ID: &str = "DA_DuplicatorDeal";

pub const BURN_ITEMS: &[&str] = &["DA_Morellonomicon", "DA_RedBuff", "DA_SunfireCape"];
pub const ARMOR_SHRED_ITEMS: &[&str] = &["DA_LastWhisper", "DA_Evenshroud"];
pub const MR_SHRED_ITEMS: &[&str] = &["DA_VoidStaff", "DA_IonicSpark"];

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum UnlockType {
    Open,
    Instant1Round,
    EarlyStack,
}

impl UnlockType {
    pub fn from_str(s: &str) -> Self {
        match s.to_ascii_uppercase().as_str() {
            "INSTANT_1_ROUND" => UnlockType::Instant1Round,
            "EARLY_STACK" => UnlockType::EarlyStack,
            _ => UnlockType::Open,
        }
    }
    pub fn as_str(&self) -> &'static str {
        match self {
            UnlockType::Open => "OPEN",
            UnlockType::Instant1Round => "INSTANT_1_ROUND",
            UnlockType::EarlyStack => "EARLY_STACK",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ItemCategory {
    Component,
    Crafted,
    Artifact,
    Radiant,
}

impl ItemCategory {
    pub fn from_str(s: &str) -> Self {
        match s.to_ascii_uppercase().as_str() {
            "COMPONENT" => ItemCategory::Component,
            "ARTIFACT" => ItemCategory::Artifact,
            "RADIANT" => ItemCategory::Radiant,
            _ => ItemCategory::Crafted,
        }
    }
    pub fn as_str(&self) -> &'static str {
        match self {
            ItemCategory::Component => "COMPONENT",
            ItemCategory::Crafted => "CRAFTED",
            ItemCategory::Artifact => "ARTIFACT",
            ItemCategory::Radiant => "RADIANT",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Playstyle {
    Fast9,
    Fast8,
    Reroll7,
    Reroll6,
    Vertical,
}

impl Playstyle {
    pub fn from_str(s: &str) -> Self {
        match s.to_ascii_uppercase().as_str() {
            "FAST_9" => Playstyle::Fast9,
            "REROLL_7" => Playstyle::Reroll7,
            "REROLL_6" => Playstyle::Reroll6,
            "VERTICAL" => Playstyle::Vertical,
            _ => Playstyle::Fast8,
        }
    }
    pub fn label_vi(&self) -> &'static str {
        match self {
            Playstyle::Fast9 => "Fast 9",
            Playstyle::Fast8 => "Fast 8",
            Playstyle::Reroll7 => "Slow Roll 7",
            Playstyle::Reroll6 => "Slow Roll 6",
            Playstyle::Vertical => "Tộc Dọc",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum HpStatus {
    Healthy,
    Ok,
    Low,
}

impl HpStatus {
    pub fn from_str(s: &str) -> Self {
        match s.to_ascii_uppercase().as_str() {
            "LOW" => HpStatus::Low,
            "OK" => HpStatus::Ok,
            _ => HpStatus::Healthy,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum EmblemKind {
    Dummy,
    Loose,
}

impl EmblemKind {
    pub fn from_str(s: &str) -> Self {
        match s.to_ascii_uppercase().as_str() {
            "LOOSE" => EmblemKind::Loose,
            _ => EmblemKind::Dummy,
        }
    }
    pub fn as_str(&self) -> &'static str {
        match self {
            EmblemKind::Dummy => "DUMMY",
            EmblemKind::Loose => "LOOSE",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TraitLadderBranch {
    BranchA9Pivot,
    BranchB13JazzSmeech,
    BranchCCashout13Pivot,
}

impl TraitLadderBranch {
    pub fn from_str(s: &str) -> Option<Self> {
        match s.to_ascii_uppercase().as_str() {
            "BRANCH_A_9_PIVOT" | "A" => Some(TraitLadderBranch::BranchA9Pivot),
            "BRANCH_B_13_JAZZ_SMEECH" | "B" => Some(TraitLadderBranch::BranchB13JazzSmeech),
            "BRANCH_C_CASHOUT_13_PIVOT" | "C" => Some(TraitLadderBranch::BranchCCashout13Pivot),
            _ => None,
        }
    }
    pub fn as_str(&self) -> &'static str {
        match self {
            TraitLadderBranch::BranchA9Pivot => "BRANCH_A_9_PIVOT",
            TraitLadderBranch::BranchB13JazzSmeech => "BRANCH_B_13_JAZZ_SMEECH",
            TraitLadderBranch::BranchCCashout13Pivot => "BRANCH_C_CASHOUT_13_PIVOT",
        }
    }
    pub fn title_vi(&self) -> &'static str {
        match self {
            TraitLadderBranch::BranchA9Pivot => "Leo 9 Tộc/Hệ + Mở Smeech → Xoay Exodia",
            TraitLadderBranch::BranchB13JazzSmeech => "Cày 13–14 Tộc/Hệ + Đánh Thẳng Jazz Smeech",
            TraitLadderBranch::BranchCCashout13Pivot => "Nổ Hũ 13 Tộc/Hệ (Găng AS + Sao Chép) → Xoay 5g",
        }
    }
}

#[derive(Debug, Clone)]
pub struct TraitDef {
    pub idx: usize,
    pub id: String,
    pub name_vi: String,
    pub breakpoints: Vec<u8>,
    pub first_bp: u8,
    pub is_unique: bool,
    pub counts_by_star_level: bool,
}

#[derive(Debug, Clone)]
pub struct ChampionDef {
    pub idx: usize,
    pub api_name: String,
    pub name_vi: String,
    pub cost: u8,
    pub slot_size: u8,
    pub trait_indices: Vec<usize>,
    pub trait_ids: Vec<String>,
    pub regular_trait_mask: u64,
    pub all_trait_mask: u64,
    pub is_bridge: bool,
    pub mana: i32,
    pub unlock_type: UnlockType,
    pub is_tank_like: bool,
    pub is_ap_like: bool,
}

#[derive(Debug, Clone)]
pub struct ItemDef {
    pub api_name: String,
    pub name_vi: String,
    pub category: ItemCategory,
    pub recipe: Vec<String>,
}

#[derive(Debug, Clone)]
pub struct AugmentDef {
    pub api_name: String,
    pub name_vi: String,
    pub tier: String,
    pub desc_full_vi: String,
    pub tags: Vec<String>,
    pub param_type: String,
    pub param_count: usize,
    pub param_hero_id: String,
}

#[derive(Debug, Clone)]
pub struct BoardMemberSpec {
    pub api_name: String,
    pub role: String,
    pub priority: i32,
    pub swappable: bool,
}

#[derive(Debug, Clone)]
pub struct CompSpec {
    pub id: String,
    pub name_vi: String,
    pub playstyle: Playstyle,
    pub tier: String,
    pub avg_placement: f64,
    pub top1_rate: f64,
    pub target_level: u8,
    pub level8_board: Vec<String>,
    pub final_board: Vec<BoardMemberSpec>,
    pub core_traits: Vec<String>,
    pub emblem_synergies: BTreeMap<String, i32>,
    pub preferred_augment_tags: Vec<String>,
    pub core_items_by_unit: BTreeMap<String, Vec<String>>,
    pub positioning_tips: Vec<String>,
    pub stage_2: String,
    pub stage_3: String,
    pub stage_4: String,
    pub stage_5: String,
    pub low_hp_pivot: String,
}

#[derive(Debug, Clone)]
pub struct UnlockGuide {
    pub api_name: String,
    pub unlock_type: UnlockType,
    pub min_level: u8,
    pub condition_vi: String,
    pub cheapest_trick_vi: String,
    pub recommended_stage: String,
}

#[derive(Debug, Clone)]
pub struct AugmentRating {
    pub api_name: String,
    pub scores_by_stage: BTreeMap<String, i32>,
    pub synergy_tags: Vec<String>,
    pub reason_vi: String,
}

#[derive(Debug, Clone)]
pub struct UnitRule {
    pub api_name: String,
    pub tags: Vec<String>,
    pub forbidden_items: Vec<String>,
    pub notes_vi: String,
}

#[derive(Debug, Clone)]
pub struct TraitRule {
    pub trait_id: String,
    pub min_count: u8,
    pub tags: Vec<String>,
    pub forbidden_items: Vec<String>,
    pub notes_vi: String,
}

#[derive(Debug, Clone)]
pub struct EncounterDef {
    pub id: String,
    pub label_vi: String,
    pub tags: Vec<String>,
}

#[derive(Debug, Clone)]
pub struct PrismaticQuestDef {
    pub augment_prefix: String,
    pub trait_id: String,
    pub name_vi: String,
    pub requirements_vi: String,
    pub tip_vi: String,
}

#[derive(Debug, Clone)]
pub struct RollOddsTable {
    pub bag_sizes: BTreeMap<u8, i32>,
    pub champs_per_cost: BTreeMap<u8, i32>,
    pub odds_by_level: [[u8; 5]; 12], // index 1..=11
}

pub struct StaticBrain {
    pub traits: Vec<TraitDef>,
    pub trait_idx_by_id: HashMap<String, usize>,
    pub regular_trait_mask: u64,
    pub unique_trait_mask: u64,
    pub kda_trait_idx: Option<usize>,
    pub champs: Vec<ChampionDef>,
    pub champ_idx_by_id: HashMap<String, usize>,
    pub items: Vec<ItemDef>,
    pub item_idx_by_id: HashMap<String, usize>,
    pub augments: Vec<AugmentDef>,
    pub aug_idx_by_id: HashMap<String, usize>,
    pub comps: Vec<CompSpec>,
    pub unlock_by_id: HashMap<String, UnlockGuide>,
    pub aug_rating_by_id: HashMap<String, AugmentRating>,
    pub unit_rule_by_id: HashMap<String, UnitRule>,
    pub trait_rules: Vec<TraitRule>,
    pub encounter_by_id: HashMap<String, EncounterDef>,
    pub prismatic_quests: Vec<PrismaticQuestDef>,
    pub roll_odds: RollOddsTable,
}

impl StaticBrain {
    pub fn champ(&self, id: &str) -> Option<&ChampionDef> {
        self.champ_idx_by_id.get(id).map(|&i| &self.champs[i])
    }
    pub fn trait_def(&self, id: &str) -> Option<&TraitDef> {
        self.trait_idx_by_id.get(id).map(|&i| &self.traits[i])
    }
    pub fn item(&self, id: &str) -> Option<&ItemDef> {
        self.item_idx_by_id.get(id).map(|&i| &self.items[i])
    }
    pub fn augment(&self, id: &str) -> Option<&AugmentDef> {
        self.aug_idx_by_id.get(id).map(|&i| &self.augments[i])
    }
    pub fn is_mutually_excluded(unlocked: &std::collections::HashSet<String>, champ_id: &str) -> bool {
        (champ_id == AKALI_KDA_ID && unlocked.contains(AKALI_TD_ID))
            || (champ_id == AKALI_TD_ID && unlocked.contains(AKALI_KDA_ID))
    }
}

#[derive(Debug, Clone)]
pub struct EmblemEntry {
    pub trait_id: String,
    pub kind: EmblemKind,
    pub count: u8,
}

#[derive(Debug, Clone, Default)]
pub struct AugmentSelection {
    pub api_name: String,
    pub param_champ_id: String,
    pub param_champ2_id: String,
    pub param_emblems: Vec<String>,
    pub param_artifact_id: String,
    pub trait_ladder_branch: Option<TraitLadderBranch>,
    pub trait_ladder_rung: i32,
}

#[derive(Debug, Clone)]
pub struct GameState {
    pub stage: String,
    pub level: u8,
    pub hp_status: HpStatus,
    pub streak: String,
    pub gold_bucket: String,
    pub extra_slot: bool,
    pub econ_rich: bool,
    pub encounter_id: String,
    pub trait_ladder_branch: Option<TraitLadderBranch>,
    pub sona_extra_trait_id: String,
    pub emblems: Vec<EmblemEntry>,
    pub augment_selections: Vec<AugmentSelection>,
    pub unlocked_champs: std::collections::HashSet<String>,
    pub owned_champs: BTreeMap<String, u8>,
    pub item_counts: BTreeMap<String, u8>,
    pub compare_augment_ids: Vec<String>,
    pub compare_artifact_ids: Vec<String>,
    pub compare_radiant_ids: Vec<String>,
    pub limit: usize,
}

impl Default for GameState {
    fn default() -> Self {
        Self {
            stage: "2-1".to_string(),
            level: 4,
            hp_status: HpStatus::Healthy,
            streak: "NONE".to_string(),
            gold_bucket: "MID_20_50".to_string(),
            extra_slot: false,
            econ_rich: false,
            encounter_id: "normal".to_string(),
            trait_ladder_branch: None,
            sona_extra_trait_id: String::new(),
            emblems: Vec::new(),
            augment_selections: Vec::new(),
            unlocked_champs: std::collections::HashSet::new(),
            owned_champs: BTreeMap::new(),
            item_counts: BTreeMap::new(),
            compare_augment_ids: Vec::new(),
            compare_artifact_ids: Vec::new(),
            compare_radiant_ids: Vec::new(),
            limit: 3,
        }
    }
}

impl GameState {
    pub fn has_augment(&self, id: &str) -> bool {
        self.augment_selections.iter().any(|a| a.api_name == id)
    }
    pub fn has_trait_ladder(&self) -> bool {
        self.has_augment(TRAIT_LADDER_ID)
    }
    pub fn has_no_3star(&self) -> bool {
        self.has_augment(DUPLICATOR_DEAL_ID)
    }
}

#[derive(Debug, Clone)]
pub struct TraitStatus {
    pub trait_id: String,
    pub name_vi: String,
    pub is_unique: bool,
    pub counts_by_star_level: bool,
    pub count: u8,
    pub active_bp: u8,
    pub next_bp: Option<u8>,
}

#[derive(Debug, Clone)]
pub struct EmblemAuditEntry {
    pub trait_id: String,
    pub trait_name_vi: String,
    pub kind: EmblemKind,
    pub count: u8,
    pub total_with_board: u8,
    pub active_bp: u8,
    pub next_bp: Option<u8>,
    pub status: &'static str, // ACTIVE_OK, SWAPPED_TO_FIT, SKIPPED_WITH_REASON
    pub holder_name_vi: String,
    pub reason_vi: String,
}

#[derive(Debug, Clone)]
pub struct CraftSuggestion {
    pub item_id: String,
    pub item_name_vi: String,
    pub target_unit_id: String,
    pub target_unit_name_vi: String,
    pub comp_a_name_vi: String,
    pub comp_b_name_vi: String,
    pub is_bis: bool,
}

#[derive(Debug, Clone)]
pub struct CraftPlan {
    pub craft_now: Vec<CraftSuggestion>,
    pub leftovers: BTreeMap<String, u8>,
    pub carousel_pick: Vec<String>,
    pub carousel_avoid: Vec<String>,
}

#[derive(Debug, Clone)]
pub struct SmeechUnlockPlan {
    pub board_ids: Vec<String>,
    pub active_regular_trait_ids: Vec<String>,
    pub bench_names_vi: Vec<String>,
    pub bait_names_vi: Vec<String>,
    pub total_slots: u8,
    pub note_vi: String,
}

#[derive(Debug, Clone)]
pub struct LadderStagePlan {
    pub level: u8,
    pub board_ids: Vec<String>,
    pub active_regular_trait_ids: Vec<String>,
    pub note_vi: String,
}

#[derive(Debug, Clone)]
pub struct TraitLadderPlan {
    pub branch: TraitLadderBranch,
    pub recommended_branch: TraitLadderBranch,
    pub lv7: LadderStagePlan,
    pub lv9: LadderStagePlan,
    pub lv10: LadderStagePlan,
    pub needs_alune_warning: bool,
    pub alune_hint_vi: String,
    pub no_reward_10_to_12_vi: String,
    pub branch_action_vi: String,
}

#[derive(Debug, Clone)]
pub struct ResolvedUnit {
    pub api_name: String,
    pub role: String,
    pub priority: i32,
    pub owned_stars: u8,
    pub needs_instant_unlock: bool,
    pub needs_early_stack: bool,
    pub swapped_in_for_trait_id: String,
}

#[derive(Debug, Clone)]
pub struct UnitItemPlan {
    pub unit_api_name: String,
    pub unit_name_vi: String,
    pub role: String,
    pub items: Vec<(String, String, bool, bool)>, // (apiName, nameVi, owned, craftable)
}

#[derive(Debug, Clone)]
pub struct ScoreBreakdown {
    pub base_meta: f64,
    pub emblem_synergy: f64,
    pub item_match: f64,
    pub augment_synergy: f64,
    pub board_tempo: f64,
    pub health_feasibility: f64,
    pub unlock_penalty: f64,
}

impl ScoreBreakdown {
    pub fn total(&self) -> f64 {
        self.base_meta
            + self.emblem_synergy
            + self.item_match
            + self.augment_synergy
            + self.board_tempo
            + self.health_feasibility
            + self.unlock_penalty
    }
}

#[derive(Debug, Clone)]
pub struct SolvedComp {
    pub comp_idx: usize,
    pub final_board: Vec<ResolvedUnit>,
    pub total_slots_used: u8,
    pub target_slots: u8,
    pub regular_traits: Vec<TraitStatus>,
    pub unique_traits: Vec<TraitStatus>,
    pub emblem_audits: Vec<EmblemAuditEntry>,
    pub swap_messages: Vec<String>,
    pub blocked_by_unlock: bool,
    pub blocked_unlock_names: Vec<String>,
    pub instant_unlock_ids: Vec<String>,
    pub temp_holders: Vec<(String, u8, String)>, // (apiName, stars, advice)
    pub unit_item_plans: Vec<UnitItemPlan>,
    pub forbidden_warnings: Vec<String>,
    pub loose_emblem_assignments: Vec<String>,
    pub active_emblems_count: u32,
    pub skipped_emblems_count: u32,
    pub craft_plan: CraftPlan,
    pub smeech_plan: Option<SmeechUnlockPlan>,
    pub trait_ladder_plan: Option<TraitLadderPlan>,
    pub vladimir_solo_tank_vi: String,
    pub gu_feng_xayah_hint_vi: String,
    pub hitmaker_tip_vi: String,
    pub score: ScoreBreakdown,
    pub match_percent: i32,
    pub reason_tag_vi: String,
}

#[derive(Debug, Clone)]
pub struct RollOddsResult {
    pub level: u8,
    pub cost: u8,
    pub chance_percent: f64,
    pub gold_for_50: i32,
    pub gold_for_80: i32,
    pub remaining_in_bag: i32,
    pub cost_slot_odd_percent: u8,
}
