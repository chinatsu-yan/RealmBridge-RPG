# 09 · V1 数据包 JSON Schema 契约与权威 ID 注册表

> 本文档为 `data/realmbridge/rpg/**` 全量 V1 数据包的**权威结构契约**，供服务端 Java 加载器（`@m0-engine` `RpgDataManager`）与美术/特效资源（`@assets-pack`、`@boss-mingyan`、`@boss-xuanxiao`）1:1 对齐。  
> 校验脚本：`tools/validate_datapack.py`（所有数据文件须通过 0 错误校验）。

---

## 1. 全局强约束与编码规范

| 规范项 | 确定规则 |
| :--- | :--- |
| **Mod ID / 命名空间** | `realmbridge` |
| **数据包根路径** | `src/main/resources/data/realmbridge/rpg/`（共 15 个标准目录，严禁混放未定义目录） |
| **ID 命名规范** | 全部 `id` 与内部跨引用 ID 统一采用无命名空间的小写 `snake_case`（`^[a-z][a-z0-9_]*$`），且必须与对应 `.json` 文件名（去后缀）完全一致；Java 层自动补齐 `Identifier.fromNamespaceAndPath("realmbridge", id)`。 |
| **时间单位铁律** | **所有冷却、前摇、持续时间、无敌帧、预警、刷新、副本限时一律使用整数 Game Tick（`*_ticks`，`20 ticks = 1.0s`）**，严禁毫秒字段，保障单机 `Esc` 暂停零漂移。 |
| **本地化键铁律** | 所有面向玩家的文本字段统一以 `_key` 结尾（如 `name_key`、`desc_key`、`title_key`、`text_key`），所有键必须同时存在于 `assets/realmbridge/lang/zh_cn.json` 与 `en_us.json`。 |
| **数值比例规范** | 固定值属性（`max_hp`、`phys_atk`、`magic_atk`、`phys_def`、`magic_def`、`phys_pen`、`magic_pen`、`max_stamina`、`stamina_regen`）写原始数值；百分比/比率属性（`crit_rate`、`crit_dmg`、`haste`、`cdr`、`heal_received`、`heal_power`、`shield_power`、`stagger_power`、`move_speed`、`dmg_reduction`、`lifesteal`、`*_dmg`、`*_res`）统一写**小数比率**（如 `0.15` = `+15%`，基础 `crit_dmg` = `1.50`，`cdr` 硬上限 `0.45`）。 |

### 1.1 标准枚举常量

- **体系标签 `system`**：`"western"` | `"eastern"` | `"hybrid"` | `"universal"`
- **7 底层元素 `element`**（双语映射键见 `lang/*.json`）：
  `fire`（火焰 / 离火）、`ice`（寒冰 / 玄冰）、`lightning`（雷霆 / 天雷）、`nature`（剧毒 / 青木）、`light`（圣光 / 阳罡）、`dark`（暗影 / 阴煞）、`physical`（物理 / 刚劲）
- **5 档品质 `rarity`**：`"common"` | `"uncommon"` | `"rare"` | `"epic"` | `"legendary"`
- **10 装备槽位 `slot`**：`"helmet"` | `"chestplate"` | `"leggings"` | `"boots"` | `"mainhand"` | `"offhand"` | `"necklace"` | `"ring"`（装备到 `ring_left`/`ring_right`）| `"relic"` | `"none"`
- **护甲类型 `armor_weight`**：`"light"` | `"medium"` | `"heavy"` | `"none"`
- **标准属性 Key（`stat_key`）**：
  `max_hp`, `phys_def`, `magic_def`, `heal_received`, `heal_power`, `shield_power`, `phys_atk`, `magic_atk`, `crit_rate`, `crit_dmg`, `haste`, `cdr`, `phys_pen`, `magic_pen`, `stagger_power`, `move_speed`, `max_stamina`, `stamina_regen`, `dmg_reduction`, `lifesteal`, `fire_dmg`, `ice_dmg`, `lightning_dmg`, `nature_dmg`, `light_dmg`, `dark_dmg`, `physical_dmg`, `all_elem_dmg`, `fire_res`, `ice_res`, `lightning_res`, `nature_res`, `light_res`, `dark_res`, `physical_res`, `all_elem_res`

---

## 2. 15 个数据目录顶层字段契约（供 `RpgDataManager` 对齐）

### 2.1 `rpg/classes/*.json` — 三层职业体系
单目录统一加载，通过顶层 `layer` 区分三层节点（`archetype` / `branch` / `specialization`）：
```json
{
  "id": "paladin",
  "layer": "archetype | branch | specialization",
  "system": "western | eastern",
  "enabled_in_v1": true,
  "unlock_level": 10,
  "parent_id": "warrior",
  "name_key": "realmbridge.class.paladin.name",
  "desc_key": "realmbridge.class.paladin.desc",
  "icon": "class_paladin",
  "role": "tank | healer | melee_dps | ranged_dps | magic_dps | support",
  "primary_element": "light",
  "allowed_weapon_types": ["greatsword"],
  "allowed_offhand_types": ["shield"],
  "allowed_armor_weights": ["heavy"],
  "branch_ids": [],
  "specialization_ids": ["paladin_bulwark", "paladin_crusader"],
  "base_stats_lv1": { "max_hp": 260 },
  "growth_per_level": { "max_hp": 68 },
  "tier_milestone_bonuses": { "lv10": {}, "lv20": {}, "lv30": {} },
  "resource": {
    "id": "holy_power",
    "name_key": "realmbridge.resource.holy_power.name",
    "color_hex": "#F4D584",
    "max_value": 100,
    "initial_value": 0,
    "regen_per_sec_combat": 2.0,
    "regen_per_sec_idle": -3.0,
    "decay_delay_ticks": 100,
    "gain_on_basic_hit": [8, 10, 18],
    "gain_on_perfect_dodge": 20
  },
  "skills": {
    "basic_combo": ["paladin_basic_1", "paladin_basic_2", "paladin_basic_3"],
    "slot_z": "paladin_z_radiant_cleave",
    "slot_x": "paladin_x_aegis_bash",
    "slot_c": "paladin_c_consecration",
    "slot_v": "paladin_v_sanctuary_oath",
    "slot_r": "paladin_r_judgment_bastion"
  },
  "stat_bonuses": {},
  "solo_stance": {
    "enabled": true,
    "detect_radius_blocks": 48,
    "stat_conversions": [
      { "from_stat": "phys_def", "to_stat": "phys_atk", "ratio": 0.45 }
    ],
    "flat_bonuses": { "stagger_power": 0.15 },
    "taunt_aoe_damage_mult": 1.6,
    "heal_to_damage_ratio": 0.0,
    "perfect_dodge_stamina_bonus": 10,
    "perfect_dodge_resource_bonus": 10
  },
  "core_mechanic": null,
  "skill_overrides": [],
  "talents": []
}
```
> 注释：`archetype` 节点提供 `branch_ids`、`base_stats_lv1`、`growth_per_level`、`tier_milestone_bonuses`、`starter_weapon_id`、`starter_offhand_id`；`branch` 节点提供 `resource`、`skills`、`specialization_ids`、`solo_stance`；`specialization` 节点提供 `stat_bonuses`、`core_mechanic`、`skill_overrides`、`solo_stance`（可选覆写）与 `talents`。

### 2.2 `rpg/skills/*.json` — 玩家/通用/Boss 技能
```json
{
  "id": "paladin_z_radiant_cleave",
  "owner_type": "player | universal | boss | mob",
  "branch_id": "paladin",
  "slot_type": "basic_1 | basic_2 | basic_3 | active_z | active_x | active_c | active_v | ultimate_r | dodge | flask | utility | boss_skill | mob_skill",
  "unlock_level": 1,
  "name_key": "realmbridge.skill.paladin_z_radiant_cleave.name",
  "desc_key": "realmbridge.skill.paladin_z_radiant_cleave.desc",
  "icon": "skill_paladin_z",
  "system": "western",
  "element": "light",
  "damage_type": "physical | magical | heal | utility",
  "cast_type": "instant | windup | channel | charge",
  "windup_ticks": 6,
  "active_ticks": 6,
  "recovery_ticks": 8,
  "dodge_cancelable": true,
  "combo_window_ticks": 0,
  "cooldown_ticks": 100,
  "stamina_cost": 0,
  "resource_cost": 15,
  "resource_gain": 0,
  "damage_multiplier": 2.1,
  "heal_multiplier": 0.0,
  "hit_count": 1,
  "stagger_damage": 28.0,
  "grants_super_armor": false,
  "iframe_ticks": 0,
  "dash_distance": 0.0,
  "hitbox": {
    "shape": "cone | circle | line | ring | projectile | self | targeted_circle",
    "range": 4.2,
    "radius": 4.2,
    "inner_radius": 0.0,
    "width": 0.0,
    "angle_deg": 120.0,
    "projectile_speed": 0.0,
    "piercing": false,
    "max_targets": 8
  },
  "telegraph": null,
  "effects": [],
  "vfx_id": "vfx_paladin_radiant_cleave",
  "sound_id": "realmbridge:skill.holy_slash",
  "animation_id": "slash_cleave"
}
```
- `telegraph`（非空时）：`{ "shape": "circle|cone|line|ring|tracking_circle", "duration_ticks": 30, "lock_ticks_before_end": 0, "danger_level": "normal|high|lethal", "style": "western_rune|eastern_bagua|hybrid_rift" }`

### 2.3 `rpg/items/templates/*.json` — 10 槽装备、法宝、耗材与任务物品
顶层字段：`id`, `category` (`weapon|offhand|armor|accessory|relic|consumable|material|token|blueprint|quest_item`), `slot`, `system`, `name_key`, `desc_key`, `item_model`（对应 `assets/realmbridge/items/<item_model>.json`）, `weapon_type`, `offhand_type`, `armor_weight`, `required_level`, `item_level`, `required_branch`, `base_rarity`, `bind_type` (`none|bind_on_pickup|bind_on_equip`), `base_stats`, `affix_pool_tags`, `set_id`, `unique_effect`, `sell_price_gold`, `salvage_outputs`, `stack_size`。

### 2.4 `rpg/items/affixes/*.json` — T1~T5 随机副词条池
顶层字段：`id`, `name_key`, `stat_key`, `operation` (`flat|percent_add`), `allowed_slots`, `slot_weights`, `tiers`（含 5 项 `{ "tier": 1..5, "min_ilvl", "max_ilvl", "weight", "min_value", "max_value" }`）。

### 2.5 `rpg/items/gems/*.json` — 4 阶 × 7 元素魔晶宝石与五行灵石（56 份）
顶层字段：`id`, `name_key`, `desc_key`, `item_model`, `system` (`western|eastern`), `element`, `tier` (`1..4`), `rarity`, `stats`, `upgrade_cost_count` (`3` 或 `null`), `upgrade_cost_gold`, `upgrade_result_id`, `unsocket_cost_gold`。

### 2.6 `rpg/items/sets/*.json` — 2/4 件套效果
顶层字段：`id`, `name_key`, `desc_key`, `system`, `piece_template_ids`, `bonuses`（每项 `{ "required_pieces": 2|4, "desc_key", "stats", "proc_effect" }`）。

### 2.7 `rpg/mobs/entities/*.json` — 常规怪 / 强化怪 / 精英怪 / 副本机关
顶层字段：`id`, `name_key`, `system`, `tier` (`normal|veteran|elite|prop`), `model_archetype` (`small_agile|quadruped|humanoid|floating_construct|prop`), `entity_model_id`, `element`, `base_level`, `base_stats`（含 `toughness`）, `level_scaling`, `ai_profile`, `aggro_radius`, `leash_radius`, `fixed_affixes`, `random_affix_count` (`{min, max}`), `skill_ids`, `xp_reward`, `loot_table_id`。

### 2.8 `rpg/mobs/affixes/*.json` — 8 条随机精英词缀
顶层字段：`id`, `name_key`, `desc_key`, `flavor`, `element`, `color_hex`, `trigger_type` (`periodic|on_hit|hp_threshold|ramp_over_time`), `interval_ticks`, `hp_threshold`, `telegraph`, `vfx_id`, `params`。

### 2.9 `rpg/mobs/bosses/*.json` — 3 大核心机制 Boss
顶层字段：`id`, `name_key`, `title_key`, `system`, `entity_model_id`, `emissive_texture`, `hitbox_width`, `hitbox_height`, `uses_part_entities`, `part_sockets`（字符串列表，如 `["socket_head", ...]`）, `part_socket_configs`（挂点倍率与半径明细）, `encounter_type` (`dungeon_boss|world_boss`), `dynamic_participant_scaling`, `difficulties`（含 `level`, `base_stats`, `stagger_duration_ticks`, `stagger_damage_mult`, `loot_table_id`）, `party_scaling`（`"1".."4"` 对应 `hp_mult`, `atk_mult`, `toughness_mult`）, `element_affinities`, `animations`, `phases`（含 `phase_id`, `trigger_hp_pct`, `hard_only`, `transition_skill_id`, `skill_rotation`, `mechanic`）, `xp_reward`。

### 2.10 `rpg/mobs/loot_tables/*.json` — 个人独立拾取掉落表
顶层字段：`id`, `personal_loot` (`true`), `smart_weapon_class_bias` (`0.70`), `gold` (`{min, max}`), `guaranteed_drops`, `rolls`（加权池，支持 `item_id` 或 `weapon_smart_pool`）, `pity_token`。

### 2.11 `rpg/dungeons/*.json` — 双副本配置
顶层字段：`id`, `name_key`, `desc_key`, `system`, `structure_template`, `slot_size`（整数水平边长 `256`）, `slot_dimensions`（三维 `[256, 128, 256]`）, `slot_stride`, `entry_region_id`, `target_duration_ticks`, `time_limit_ticks`, `party_size`, `party_scaling`, `difficulties`（`normal` / `hard`）, `solo_revive_rules`, `checkpoints`, `rooms`（含 `waves`、`mechanics`、`boss_spawn`）, `grading_thresholds`。

### 2.12 `rpg/regions/*.json` — 主城、3 野外区与开发样板区
顶层字段：`id`, `name_key`, `desc_key`, `system`, `region_type` (`safe_city|wild_zone|dev_sandbox`), `dimension`, `level_range` (`{min, max}`), `bounds`, `rules`, `waystones`, `dungeon_portals`, `spawner_zones`, `world_boss_altar`。

### 2.13 `rpg/npcs/profiles/*.json` — NPC 档案与商店表
顶层字段：`id`, `name_key`, `title_key`, `system`, `role`, `region_id`, `pos`, `yaw`, `appearance`, `dialogue_id`, `services`, `shop_items`（每项含 `offer_id`, `item_id`, `count`, `currency_type`, `price`, `required_level`, `daily_limit`）。

### 2.14 `rpg/npcs/dialogues/*.json` — 树状分支对话
顶层字段：`id`, `npc_id`, `entry_node_id`, `nodes`（键值映射，`speaker_key`, `text_key`, `options` 列表含 `option_id`, `text_key`, `option_type`, `conditions`, `action`）。

### 2.15 `rpg/npcs/quests/*.json` — 主线 / 支线 / 每日悬赏
顶层字段：`id`, `quest_type` (`main|side|daily_bounty`), `chapter`, `name_key`, `desc_key`, `summary_key`, `region_id`, `giver_npc_id`, `turn_in_npc_id`, `required_level`, `max_level`, `prereq_quest_ids`, `repeatable`, `solo_completable` (`true`), `objectives`（`type`: `KILL_ENTITY|COLLECT_ITEM|TALK_NPC|REACH_ZONE|COMPLETE_DUNGEON|ACTION_TUTORIAL`）, `rewards`（`xp`, `gold`, `items`, `unlock_flask_charge`）。

---

## 3. 权威跨成员 ID 对齐表（`@assets-pack` / `@m0-engine` / Boss 组必读）

### 3.1 V1 首批 6 分支武器与副手模板 ID（对应 `assets/realmbridge/items/<id>.json`）
| 分支 | Lv.1 新手主/副手 | Lv.15 进阶主/副手 | Lv.25–30 毕业主/副手 |
| :--- | :--- | :--- | :--- |
| `paladin` | `weapon_paladin_iron_greatsword` / `offhand_paladin_kite_shield` | `weapon_paladin_ashen_greatsword` / `offhand_paladin_radiant_aegis` | `weapon_paladin_dawnbreaker_greatsword` / `offhand_paladin_ember_bulwark` |
| `elementalist` | `weapon_elementalist_apprentice_staff` / `offhand_elementalist_novice_grimoire` | `weapon_elementalist_cinder_staff` / `offhand_elementalist_frostspark_codex` | `weapon_elementalist_astral_archstaff` / `offhand_elementalist_primordial_tome` |
| `marksman` | `weapon_marksman_hunter_longbow` / `offhand_marksman_leather_quiver` | `weapon_marksman_gale_recurve` / `offhand_marksman_windfeather_quiver` | `weapon_marksman_soulpiercer_bow` / `offhand_marksman_starfall_quiver` |
| `blade_duelist` | `weapon_blade_qingfeng_jian` / `offhand_blade_bamboo_sword_case` | `weapon_blade_liuguang_jian` / `offhand_blade_azure_sword_case` | `weapon_blade_taixu_lotus_jian` / `offhand_blade_celestial_sword_case` |
| `spear_martial` | `weapon_spear_ironwood_spear` / `offhand_spear_crimson_tassel` | `weapon_spear_dragonfang_spear` / `offhand_spear_gilded_tassel` | `weapon_spear_overlord_halberd` / `offhand_spear_bloodflame_tassel` |
| `alchemy_spirit` | `weapon_alchemy_bamboo_flute` / `offhand_alchemy_clay_censer` | `weapon_alchemy_emerald_flute` / `offhand_alchemy_jade_censer` | `weapon_alchemy_spirit_jade_flute` / `offhand_alchemy_bagua_furnace` |

### 3.2 防具、饰品、法宝圣物、宝石与核心材料 ID
- **防具**（均带 `_helmet` / `_chestplate` / `_leggings` / `_boots` 后缀）：
  - 新手散件：`armor_novice_light_*`, `armor_novice_medium_*`, `armor_novice_heavy_*`
  - 套装：`armor_radiant_*`（圣辉重甲）、`armor_ashen_*`（烬羽中甲）、`armor_taixu_*`（太虚中甲）、`armor_yuxiao_*`（御霄轻甲）
  - 裂界过渡史诗：`armor_rift_heavy_*`, `armor_rift_light_*`
- **饰品**：`acc_starlight_necklace`, `acc_iron_signet_ring`, `acc_jade_band_ring`, `acc_ashen_pendant`, `acc_ashen_ring`, `acc_rift_yinyang_necklace`, `acc_rift_spirit_ring`, `acc_taixu_jade_necklace`, `acc_taixu_sword_ring`, `acc_yuxiao_spirit_ring`
- **法宝 / 圣物**：`relic_novice_talisman`, `relic_ember_insignia`（余烬徽章）, `relic_yinyang_twin_core`（阴阳双生核）, `relic_taixu_mirror`（太虚镜）, `relic_qinglian_sword_box`（青莲剑匣）, `relic_spirit_gourd`（聚灵葫）, `relic_dragonheart_orb`（龙心宝珠）
- **56 颗宝石/灵石**：`gem_west_{fire,ice,lightning,nature,light,dark,physical}_t{1,2,3,4}` 与 `gem_east_{fire,ice,lightning,nature,light,dark,physical}_t{1,2,3,4}`
- **材料、恢复药瓶与徽记**：`mat_enhance_stone_t1`, `mat_enhance_stone_t2`, `mat_enhance_stone_t3`, `mat_reforge_stone`, `mat_affix_lock_seal`, `mat_inherit_scroll`, `mat_flask_upgrade_essence`, `token_ashen_crest`, `token_taixu_token`, `blueprint_legendary_weapon`, `consumable_healing_flask_west`（生命秘药）, `consumable_healing_flask_east`（回春灵丹）, `consumable_return_scroll`, `consumable_hp_potion_minor`, `consumable_qi_elixir_minor`
- **任务道具**：`quest_corrupted_wolf_fang`, `quest_goblin_order`, `quest_bamboo_talisman_shard`, `quest_sanctum_seal`, `quest_rift_crystal`, `quest_sword_soul_fragment`

### 3.3 核心 `vfx_id` 与技能图标名注册表（对应 `assets/realmbridge/vfx/<vfx_id>.json`）
- **技能图标名规范（`skills/*.json` 的 `icon` 字段）**：
  - 6 分支技能图标：`skill_<branch>_<slot>`，其中 `<branch>` ∈ `{paladin, elementalist, marksman, blade_duelist, spear_martial, alchemy_spirit}`，`<slot>` ∈ `{basic_1, basic_2, basic_3, z, x, c, v, r}`（共 48 枚，可同分支普攻 3 段复用或区分）
  - 通用技能图标：`skill_common_dodge`, `skill_common_flask`, `skill_common_return_city`, `skill_common_revive`
  - 职业图标：`class_<id>`（6 大类 + 12 分支）
- **通用 VFX**：`vfx_dodge_afterimage`, `vfx_perfect_dodge_flash`, `vfx_healing_flask_west`, `vfx_healing_flask_east`, `vfx_return_city_circle`, `vfx_revive_beacon`, `vfx_stagger_break`
- **圣骑士**：`vfx_paladin_slash`, `vfx_paladin_radiant_cleave`, `vfx_paladin_aegis_bash`, `vfx_paladin_consecration`, `vfx_paladin_sanctuary_oath`, `vfx_paladin_judgment_bastion`
- **元素使**：`vfx_elementalist_bolt`, `vfx_elementalist_pyroblast`, `vfx_elementalist_frost_nova`, `vfx_elementalist_chain_lightning`, `vfx_elementalist_arcane_blink`, `vfx_elementalist_cataclysm`
- **神射手**：`vfx_marksman_arrow`, `vfx_marksman_gale_volley`, `vfx_marksman_piercing_snipe`, `vfx_marksman_vault_shot`, `vfx_marksman_mark_trap`, `vfx_marksman_starfall_rain`
- **问心剑客**：`vfx_blade_ink_slash`, `vfx_blade_flash_step`, `vfx_blade_crescent_draw`, `vfx_blade_mirror_parry`, `vfx_blade_lotus_flurry`, `vfx_blade_taibai_sever`
- **霸王枪修**：`vfx_spear_thrust`, `vfx_spear_dragon_charge`, `vfx_spear_whirl_sweep`, `vfx_spear_sky_vault`, `vfx_spear_bloodflame_aura`, `vfx_spear_overlord_breaker`
- **丹医灵修**：`vfx_alchemy_jade_note`, `vfx_alchemy_spring_bloom`, `vfx_alchemy_danfire_shield`, `vfx_alchemy_venom_hex`, `vfx_alchemy_purify_mist`, `vfx_alchemy_immortal_cauldron`
- **3 大 Boss 与精英预警**：
  - `vfx_boss_alkas_slash_cleave`, `vfx_boss_alkas_charge_rush`, `vfx_boss_alkas_shield_slam`, `vfx_boss_alkas_phase2_ignite`, `vfx_boss_alkas_meteor_rain`, `vfx_boss_alkas_holy_judgment`
  - `vfx_boss_mingyan_flame_slam`, `vfx_boss_mingyan_magma_sweep`, `vfx_boss_mingyan_specter_ring`, `vfx_boss_mingyan_soul_barrage`, `vfx_boss_mingyan_phase_shift`, `vfx_boss_mingyan_rift_rampage`
  - `vfx_boss_xuanxiao_sword_pierce`, `vfx_boss_xuanxiao_triple_blink`, `vfx_boss_xuanxiao_blade_storm`, `vfx_boss_xuanxiao_bagua_ascend`, `vfx_boss_xuanxiao_sword_rain`, `vfx_boss_xuanxiao_wanjian`
  - `vfx_elite_blazing`, `vfx_elite_frostpulse`, `vfx_elite_thunder_ring`, `vfx_elite_bastion`, `vfx_elite_vampiric`, `vfx_elite_mirage_clone`, `vfx_elite_frenzy`, `vfx_elite_snare_curse`

### 3.4 三大 Boss 与机关实体 ID 对齐
- `boss_alkas`（动画：`idle`, `walk`, `slash_cleave`, `charge_rush`, `shield_slam`, `phase2_ignite`, `staggered`, `death`）+ `prop_holy_flame_pillar`（`idle_active`, `shatter`）
- `boss_mingyan`（动画：`idle`, `walk`, `flame_slam`, `magma_sweep`, `specter_ring`, `soul_barrage`, `phase_shift`, `rift_rampage`, `staggered`, `death`；`PartEntity` 挂点：`socket_head`, `socket_torso`, `socket_claw_r`, `socket_claw_l`）
- `boss_xuanxiao`（动画：`idle`, `move_glide`, `sword_pierce`, `triple_blink_slash`, `blade_storm`, `phase2_bagua_ascend`, `phase3_wanjian`, `staggered`, `death`）+ `prop_bagua_node` + `prop_taixu_stele` + `proj_flying_sword`
