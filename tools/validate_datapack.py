#!/usr/bin/env python3
"""
RealmBridge RPG — V1 Datapack Strict Schema & Cross-Reference Integrity Validator
Validates:
  1. JSON syntax validity across all data/realmbridge/rpg/** and assets/realmbridge/lang/*.json
  2. Strict directory layout (15 canonical folders per docs/06 §5.2 & docs/09)
  3. ID == filename (snake_case), zero millisecond fields, integer *_ticks enforcement
  4. Valid enum values (system, element, rarity, slot, armor_weight, stat keys, etc.)
  5. 100% cross-reference integrity (0 dangling IDs across all 15 categories)
  6. 100% bilingual localization coverage (every *_key exists & non-empty in zh_cn.json and en_us.json)
"""

import json
import re
import sys
from pathlib import Path
from typing import Any, Dict, List, Set, Tuple

REPO_ROOT = Path(__file__).resolve().parent.parent
RPG_ROOT = REPO_ROOT / "src" / "main" / "resources" / "data" / "realmbridge" / "rpg"
LANG_ROOT = REPO_ROOT / "src" / "main" / "resources" / "assets" / "realmbridge" / "lang"

ID_PATTERN = re.compile(r"^[a-z][a-z0-9_]*$")

CANONICAL_DIRS = [
    "classes",
    "skills",
    "items/templates",
    "items/affixes",
    "items/gems",
    "items/sets",
    "mobs/entities",
    "mobs/affixes",
    "mobs/bosses",
    "mobs/loot_tables",
    "dungeons",
    "regions",
    "npcs/profiles",
    "npcs/dialogues",
    "npcs/quests",
]

VALID_SYSTEMS = {"western", "eastern", "hybrid", "universal"}
VALID_ELEMENTS = {"fire", "ice", "lightning", "nature", "light", "dark", "physical"}
VALID_RARITIES = {"common", "uncommon", "rare", "epic", "legendary"}
VALID_SLOTS = {"helmet", "chestplate", "leggings", "boots", "mainhand", "offhand", "necklace", "ring", "relic", "none"}
VALID_ARMOR_WEIGHTS = {"light", "medium", "heavy", "none"}
VALID_STATS = {
    "max_hp", "phys_def", "magic_def", "heal_received", "heal_power", "shield_power",
    "phys_atk", "magic_atk", "crit_rate", "crit_dmg", "haste", "cdr",
    "phys_pen", "magic_pen", "stagger_power", "move_speed", "max_stamina",
    "stamina_regen", "dmg_reduction", "lifesteal",
    "fire_dmg", "ice_dmg", "lightning_dmg", "nature_dmg", "light_dmg", "dark_dmg", "physical_dmg", "all_elem_dmg",
    "fire_res", "ice_res", "lightning_res", "nature_res", "light_res", "dark_res", "physical_res", "all_elem_res",
    "toughness",
}
VALID_TUTORIAL_TARGETS = {
    "select_archetype", "basic_combo_3", "perfect_dodge", "use_flask",
    "enhance_item", "advance_branch", "unlock_specialization",
}
FORBIDDEN_MS_KEYS = re.compile(r"(?:^|_)(?:ms|millis|milliseconds)$", re.IGNORECASE)


class Validator:
    def __init__(self):
        self.errors: List[str] = []
        self.data: Dict[str, Dict[str, Dict[str, Any]]] = {d: {} for d in CANONICAL_DIRS}
        self.used_lang_keys: Set[Tuple[str, str]] = set()
        self.zh_lang: Dict[str, str] = {}
        self.en_lang: Dict[str, str] = {}

    def err(self, msg: str):
        self.errors.append(msg)

    def load_all(self):
        if not RPG_ROOT.exists():
            self.err(f"RPG datapack root missing: {RPG_ROOT}")
            return

        # Check no stray json files outside canonical dirs
        all_files = sorted(RPG_ROOT.rglob("*.json"))
        canonical_set = set(CANONICAL_DIRS)
        for fp in all_files:
            rel_parent = fp.parent.relative_to(RPG_ROOT).as_posix()
            if rel_parent not in canonical_set:
                self.err(f"Unexpected directory for JSON file: {fp.relative_to(REPO_ROOT)}")
                continue
            try:
                with open(fp, "r", encoding="utf-8") as f:
                    obj = json.load(f)
            except Exception as e:
                self.err(f"Invalid JSON syntax in {fp.relative_to(REPO_ROOT)}: {e}")
                continue
            if not isinstance(obj, dict):
                self.err(f"Top-level JSON must be object in {fp.relative_to(REPO_ROOT)}")
                continue
            stem = fp.stem
            oid = obj.get("id")
            if not isinstance(oid, str) or not ID_PATTERN.match(oid):
                self.err(f"Invalid or missing snake_case 'id' in {fp.relative_to(REPO_ROOT)}: {oid!r}")
                continue
            if oid != stem:
                self.err(f"ID mismatch in {fp.relative_to(REPO_ROOT)}: filename='{stem}' != id='{oid}'")
            self.data[rel_parent][oid] = obj
            self._audit_generic(f"{rel_parent}/{oid}.json", obj)

        # Load lang files
        for fname, attr in [("zh_cn.json", "zh_lang"), ("en_us.json", "en_lang")]:
            lp = LANG_ROOT / fname
            if not lp.exists():
                self.err(f"Missing localization file: {lp.relative_to(REPO_ROOT)}")
                continue
            try:
                with open(lp, "r", encoding="utf-8") as f:
                    loaded = json.load(f)
                if not isinstance(loaded, dict):
                    self.err(f"Lang file must be a JSON object: {fname}")
                else:
                    setattr(self, attr, loaded)
            except Exception as e:
                self.err(f"Invalid JSON in lang/{fname}: {e}")

    def _audit_generic(self, loc: str, node: Any, path: str = ""):
        if isinstance(node, dict):
            for k, v in node.items():
                sub = f"{path}.{k}" if path else k
                if FORBIDDEN_MS_KEYS.search(k):
                    self.err(f"[{loc}] Forbidden millisecond key '{sub}' (must use integer *_ticks)")
                if k.endswith("_ticks") or k == "cooldown_ticks":
                    if not isinstance(v, int) or isinstance(v, bool) or v < 0:
                        self.err(f"[{loc}] Field '{sub}' must be non-negative int ticks, got {v!r}")
                if k.endswith("_ticks_delta"):
                    if not isinstance(v, int) or isinstance(v, bool):
                        self.err(f"[{loc}] Field '{sub}' must be int ticks delta, got {v!r}")
                if k.endswith("_key") and k != "stat_key" and v is not None:
                    if not isinstance(v, str) or not v.strip():
                        self.err(f"[{loc}] Empty translation key at '{sub}'")
                    else:
                        self.used_lang_keys.add((loc, v))
                self._audit_generic(loc, v, sub)
        elif isinstance(node, list):
            for idx, item in enumerate(node):
                self._audit_generic(loc, item, f"{path}[{idx}]")

    def _check_stat_map(self, loc: str, smap: Any, field: str):
        if smap is None:
            return
        if not isinstance(smap, dict):
            self.err(f"[{loc}] '{field}' must be object")
            return
        for sk, val in smap.items():
            if sk not in VALID_STATS:
                self.err(f"[{loc}] Unknown stat key '{sk}' in '{field}'")
            if not isinstance(val, (int, float)) or isinstance(val, bool):
                self.err(f"[{loc}] Non-numeric stat value for '{sk}' in '{field}': {val!r}")

    def validate_all(self):
        classes = self.data["classes"]
        skills = self.data["skills"]
        templates = self.data["items/templates"]
        affixes = self.data["items/affixes"]
        gems = self.data["items/gems"]
        sets = self.data["items/sets"]
        mobs = self.data["mobs/entities"]
        mob_affixes = self.data["mobs/affixes"]
        bosses = self.data["mobs/bosses"]
        loot_tables = self.data["mobs/loot_tables"]
        dungeons = self.data["dungeons"]
        regions = self.data["regions"]
        npcs = self.data["npcs/profiles"]
        dialogues = self.data["npcs/dialogues"]
        quests = self.data["npcs/quests"]

        all_items: Set[str] = set(templates.keys()) | set(gems.keys())
        all_combat_entities: Set[str] = set(mobs.keys()) | set(bosses.keys())

        # 1. Classes (+ V1 6-branch completeness check)
        v1_required_branches = {"paladin", "elementalist", "marksman", "blade_duelist", "spear_martial", "alchemy_spirit"}
        for req_b in sorted(v1_required_branches):
            if req_b not in classes or not classes[req_b].get("enabled_in_v1"):
                self.err(f"[classes] Required V1 branch '{req_b}' missing or not enabled_in_v1")

        for cid, c in classes.items():
            loc = f"classes/{cid}.json"
            layer = c.get("layer")
            if layer not in {"archetype", "branch", "specialization"}:
                self.err(f"[{loc}] Invalid layer: {layer!r}")
            if c.get("system") not in VALID_SYSTEMS:
                self.err(f"[{loc}] Invalid system: {c.get('system')!r}")
            pid = c.get("parent_id")
            if layer == "archetype":
                if pid is not None:
                    self.err(f"[{loc}] Archetype parent_id must be null")
                for bid in c.get("branch_ids", []):
                    if bid not in classes or classes[bid].get("layer") != "branch":
                        self.err(f"[{loc}] Dangling branch_id '{bid}'")
                for fk in ("starter_weapon_id", "starter_offhand_id"):
                    tid = c.get(fk)
                    if tid not in templates:
                        self.err(f"[{loc}] Dangling {fk} '{tid}'")
                self._check_stat_map(loc, c.get("base_stats_lv1"), "base_stats_lv1")
                base_lv1 = c.get("base_stats_lv1") or {}
                for mult_stat in ("stagger_power", "heal_power", "heal_received", "shield_power", "move_speed", "crit_dmg"):
                    if mult_stat in base_lv1 and base_lv1[mult_stat] < 1.0:
                        self.err(f"[{loc}] base_stats_lv1.{mult_stat} must be >= 1.0 (replaces RpgStatKey defaultBase), got {base_lv1[mult_stat]}")
                self._check_stat_map(loc, c.get("growth_per_level"), "growth_per_level")
                for mk, mv in c.get("tier_milestone_bonuses", {}).items():
                    self._check_stat_map(loc, mv, f"tier_milestone_bonuses.{mk}")
            elif layer == "branch":
                if pid not in classes or classes[pid].get("layer") != "archetype":
                    self.err(f"[{loc}] Dangling parent archetype '{pid}'")
                if c.get("primary_element") not in VALID_ELEMENTS:
                    self.err(f"[{loc}] Invalid primary_element: {c.get('primary_element')!r}")
                for sid in c.get("specialization_ids", []):
                    if sid not in classes or classes[sid].get("layer") != "specialization":
                        self.err(f"[{loc}] Dangling specialization_id '{sid}'")
                self._check_stat_map(loc, c.get("stat_bonuses"), "stat_bonuses")
                if c.get("enabled_in_v1"):
                    sk_map = c.get("skills") or {}
                    if len(sk_map.get("basic_combo", [])) != 3:
                        self.err(f"[{loc}] Enabled V1 branch must have 3 basic_combo skills")
                    for sk_id in sk_map.get("basic_combo", []):
                        if sk_id not in skills:
                            self.err(f"[{loc}] Dangling basic_combo skill '{sk_id}'")
                        elif skills[sk_id].get("branch_id") != cid:
                            self.err(f"[{loc}] Skill '{sk_id}' branch_id mismatch (expected '{cid}')")
                    for slot_k in ("slot_z", "slot_x", "slot_c", "slot_v", "slot_r"):
                        sk_id = sk_map.get(slot_k)
                        if sk_id not in skills:
                            self.err(f"[{loc}] Dangling {slot_k} skill '{sk_id}'")
                        elif skills[sk_id].get("branch_id") != cid:
                            self.err(f"[{loc}] Skill '{sk_id}' branch_id mismatch (expected '{cid}')")
                    if not (c.get("solo_stance") or {}).get("enabled"):
                        self.err(f"[{loc}] Enabled V1 branch missing enabled solo_stance config")
                    if len(c.get("specialization_ids", [])) != 2:
                        self.err(f"[{loc}] Enabled V1 branch must define 2 specializations")
            elif layer == "specialization":
                if pid not in classes or classes[pid].get("layer") != "branch":
                    self.err(f"[{loc}] Dangling parent branch '{pid}'")
                self._check_stat_map(loc, c.get("stat_bonuses"), "stat_bonuses")
                for ov in c.get("skill_overrides", []):
                    if ov.get("skill_id") not in skills:
                        self.err(f"[{loc}] Dangling skill_override '{ov.get('skill_id')}'")
                for t in c.get("talents", []):
                    self._check_stat_map(loc, t.get("stats"), f"talents.{t.get('id')}.stats")

        # 2. Skills
        for sid, s in skills.items():
            loc = f"skills/{sid}.json"
            if s.get("owner_type") not in {"player", "universal", "boss", "mob"}:
                self.err(f"[{loc}] Invalid owner_type: {s.get('owner_type')!r}")
            if s.get("system") not in VALID_SYSTEMS:
                self.err(f"[{loc}] Invalid system: {s.get('system')!r}")
            if s.get("element") not in VALID_ELEMENTS:
                self.err(f"[{loc}] Invalid element: {s.get('element')!r}")
            bid = s.get("branch_id")
            if bid is not None and (bid not in classes or classes[bid].get("layer") != "branch"):
                self.err(f"[{loc}] Dangling branch_id '{bid}'")
            if not s.get("vfx_id"):
                self.err(f"[{loc}] Missing vfx_id")
            hb = s.get("hitbox")
            if not isinstance(hb, dict) or hb.get("shape") not in {"cone", "circle", "line", "ring", "projectile", "self", "targeted_circle"}:
                self.err(f"[{loc}] Invalid hitbox shape: {hb!r}")

        # 3. Item Templates
        for tid, it in templates.items():
            loc = f"items/templates/{tid}.json"
            if it.get("system") not in VALID_SYSTEMS:
                self.err(f"[{loc}] Invalid system")
            if it.get("slot") not in VALID_SLOTS:
                self.err(f"[{loc}] Invalid slot: {it.get('slot')!r}")
            if it.get("armor_weight") not in VALID_ARMOR_WEIGHTS:
                self.err(f"[{loc}] Invalid armor_weight")
            if it.get("base_rarity") not in VALID_RARITIES:
                self.err(f"[{loc}] Invalid base_rarity")
            rbr = it.get("required_branch")
            if rbr is not None:
                if rbr not in classes:
                    self.err(f"[{loc}] Dangling required_branch '{rbr}'")
                else:
                    br_obj = classes[rbr]
                    wt = it.get("weapon_type")
                    oht = it.get("offhand_type")
                    if wt is not None and wt not in br_obj.get("allowed_weapon_types", []):
                        self.err(f"[{loc}] weapon_type '{wt}' not allowed for branch '{rbr}'")
                    if oht is not None and oht not in br_obj.get("allowed_offhand_types", []):
                        self.err(f"[{loc}] offhand_type '{oht}' not allowed for branch '{rbr}'")
            sid = it.get("set_id")
            if sid is not None:
                if sid not in sets:
                    self.err(f"[{loc}] Dangling set_id '{sid}'")
                elif tid not in sets[sid].get("piece_template_ids", []):
                    self.err(f"[{loc}] Set '{sid}' does not list piece '{tid}'")
            self._check_stat_map(loc, it.get("base_stats"), "base_stats")
            for sv in it.get("salvage_outputs", []):
                if sv.get("item_id") not in all_items:
                    self.err(f"[{loc}] Dangling salvage item_id '{sv.get('item_id')}'")

        # 4. Affixes
        for aid, af in affixes.items():
            loc = f"items/affixes/{aid}.json"
            if af.get("stat_key") not in VALID_STATS:
                self.err(f"[{loc}] Invalid stat_key '{af.get('stat_key')}'")
            if len(af.get("tiers", [])) != 5:
                self.err(f"[{loc}] Affix must define exactly 5 tiers (T1-T5)")
            for sl in af.get("allowed_slots", []):
                if sl not in VALID_SLOTS:
                    self.err(f"[{loc}] Invalid allowed_slot '{sl}'")

        # 5. Gems
        for gid, g in gems.items():
            loc = f"items/gems/{gid}.json"
            if g.get("element") not in VALID_ELEMENTS:
                self.err(f"[{loc}] Invalid element")
            if g.get("rarity") not in VALID_RARITIES:
                self.err(f"[{loc}] Invalid rarity")
            self._check_stat_map(loc, g.get("stats"), "stats")
            nxt = g.get("upgrade_result_id")
            if nxt is not None and nxt not in gems:
                self.err(f"[{loc}] Dangling upgrade_result_id '{nxt}'")

        # 6. Sets
        for sid, st in sets.items():
            loc = f"items/sets/{sid}.json"
            for pid in st.get("piece_template_ids", []):
                if pid not in templates:
                    self.err(f"[{loc}] Dangling piece_template_id '{pid}'")
                elif templates[pid].get("set_id") != sid:
                    self.err(f"[{loc}] Template '{pid}' set_id mismatch (expected '{sid}')")
            for b in st.get("bonuses", []):
                self._check_stat_map(loc, b.get("stats"), f"bonus_{b.get('required_pieces')}.stats")

        # 7. Mob Affixes
        for maid, ma in mob_affixes.items():
            loc = f"mobs/affixes/{maid}.json"
            if ma.get("element") not in VALID_ELEMENTS:
                self.err(f"[{loc}] Invalid element")
            if not ma.get("vfx_id"):
                self.err(f"[{loc}] Missing vfx_id")

        # 8. Mob Entities
        for mid, m in mobs.items():
            loc = f"mobs/entities/{mid}.json"
            if m.get("element") not in VALID_ELEMENTS:
                self.err(f"[{loc}] Invalid element")
            self._check_stat_map(loc, m.get("base_stats"), "base_stats")
            for fa in m.get("fixed_affixes", []):
                if fa not in mob_affixes:
                    self.err(f"[{loc}] Dangling fixed_affix '{fa}'")
            for sk in m.get("skill_ids", []):
                if sk not in skills:
                    self.err(f"[{loc}] Dangling skill_id '{sk}'")
            lt = m.get("loot_table_id")
            if lt not in loot_tables:
                self.err(f"[{loc}] Dangling loot_table_id '{lt}'")

        # 9. Bosses
        for bid, b in bosses.items():
            loc = f"mobs/bosses/{bid}.json"
            for ps in b.get("part_sockets", []):
                if not isinstance(ps, str):
                    self.err(f"[{loc}] part_sockets entries must be string socket names (for RpgWorldModels.BossData), got {ps!r}")
            for dk, dv in b.get("difficulties", {}).items():
                self._check_stat_map(loc, dv.get("base_stats"), f"difficulties.{dk}.base_stats")
                lt = dv.get("loot_table_id")
                if lt not in loot_tables:
                    self.err(f"[{loc}] Dangling difficulties.{dk}.loot_table_id '{lt}'")
            boss_anim_vals = set((b.get("animations") or {}).values())
            for ph in b.get("phases", []):
                ts = ph.get("transition_skill_id")
                if ts is not None:
                    if ts not in skills:
                        self.err(f"[{loc}] Dangling transition_skill_id '{ts}'")
                    elif skills[ts].get("animation_id") not in boss_anim_vals:
                        self.err(f"[{loc}] transition skill '{ts}' animation_id '{skills[ts].get('animation_id')}' missing from boss animations")
                for rot in ph.get("skill_rotation", []):
                    rsk = rot.get("skill_id")
                    if rsk not in skills:
                        self.err(f"[{loc}] Dangling rotation skill_id '{rsk}'")
                    elif skills[rsk].get("animation_id") not in boss_anim_vals:
                        self.err(f"[{loc}] rotation skill '{rsk}' animation_id '{skills[rsk].get('animation_id')}' missing from boss animations")
                mech = ph.get("mechanic")
                if isinstance(mech, dict):
                    prop_id = mech.get("prop_entity_id")
                    if prop_id is not None and prop_id not in mobs:
                        self.err(f"[{loc}] Dangling mechanic prop_entity_id '{prop_id}'")
                    for sk_field in ("shift_skill_id", "fail_skill_id"):
                        sv = mech.get(sk_field)
                        if sv is not None and sv not in skills:
                            self.err(f"[{loc}] Dangling mechanic {sk_field} '{sv}'")

        # 10. Loot Tables
        for lid, lt in loot_tables.items():
            loc = f"mobs/loot_tables/{lid}.json"
            if lt.get("personal_loot") is not True:
                self.err(f"[{loc}] personal_loot must be true")
            if lt.get("smart_weapon_class_bias") != 0.70:
                self.err(f"[{loc}] smart_weapon_class_bias must be 0.70, got {lt.get('smart_weapon_class_bias')!r}")
            for gd in lt.get("guaranteed_drops", []):
                if gd.get("item_id") not in all_items:
                    self.err(f"[{loc}] Dangling guaranteed item_id '{gd.get('item_id')}'")
                qref = gd.get("quest_id")
                if qref is not None and qref not in quests:
                    self.err(f"[{loc}] Dangling guaranteed quest_id '{qref}'")
            for pool in lt.get("rolls", []):
                for ent in pool.get("entries", []):
                    if ent.get("item_id") not in all_items:
                        self.err(f"[{loc}] Dangling pool entry item_id '{ent.get('item_id')}'")
            pity = lt.get("pity_token")
            if isinstance(pity, dict) and pity.get("item_id") not in all_items:
                self.err(f"[{loc}] Dangling pity_token item_id '{pity.get('item_id')}'")

        # 11. Dungeons
        for did, d in dungeons.items():
            loc = f"dungeons/{did}.json"
            if not isinstance(d.get("slot_size"), int) or isinstance(d.get("slot_size"), bool):
                self.err(f"[{loc}] slot_size must be integer (for RpgWorldModels.DungeonData), got {d.get('slot_size')!r}")
            if d.get("entry_region_id") not in regions:
                self.err(f"[{loc}] Dangling entry_region_id '{d.get('entry_region_id')}'")
            for dk, dv in d.get("difficulties", {}).items():
                if dv.get("boss_id") not in bosses:
                    self.err(f"[{loc}] Dangling difficulties.{dk}.boss_id '{dv.get('boss_id')}'")
                for lfk in ("completion_loot_table_id", "daily_bonus_loot_table_id"):
                    if dv.get(lfk) not in loot_tables:
                        self.err(f"[{loc}] Dangling difficulties.{dk}.{lfk} '{dv.get(lfk)}'")
            room_ids = {rm["room_id"] for rm in d.get("rooms", [])}
            for cp in d.get("checkpoints", []):
                u = cp.get("unlock_after_room_id")
                if u is not None and u not in room_ids:
                    self.err(f"[{loc}] Dangling checkpoint unlock_after_room_id '{u}'")
            for rm in d.get("rooms", []):
                for wv in rm.get("waves", []):
                    for sp in wv.get("spawns", []):
                        if sp.get("mob_id") not in mobs:
                            self.err(f"[{loc}] Dangling room spawn mob_id '{sp.get('mob_id')}'")
                bs = rm.get("boss_spawn")
                if isinstance(bs, dict) and bs.get("boss_id") not in bosses:
                    self.err(f"[{loc}] Dangling room boss_spawn '{bs.get('boss_id')}'")
                for mc in rm.get("mechanics", []):
                    pe = mc.get("prop_entity_id")
                    if pe is not None and pe not in mobs:
                        self.err(f"[{loc}] Dangling room mechanic prop_entity_id '{pe}'")

        # 12. Regions
        for rid, r in regions.items():
            loc = f"regions/{rid}.json"
            for dp in r.get("dungeon_portals", []):
                if dp.get("dungeon_id") not in dungeons:
                    self.err(f"[{loc}] Dangling dungeon_portal '{dp.get('dungeon_id')}'")
            for sz in r.get("spawner_zones", []):
                for ent in sz.get("entries", []):
                    if ent.get("mob_id") not in mobs:
                        self.err(f"[{loc}] Dangling spawner mob_id '{ent.get('mob_id')}'")
            wba = r.get("world_boss_altar")
            if isinstance(wba, dict):
                if wba.get("boss_id") not in bosses:
                    self.err(f"[{loc}] Dangling world_boss_altar boss_id '{wba.get('boss_id')}'")
                si = wba.get("summon_item_id")
                if si is not None and si not in all_items:
                    self.err(f"[{loc}] Dangling world_boss_altar summon_item_id '{si}'")

        # 13. NPC Profiles
        for nid, n in npcs.items():
            loc = f"npcs/profiles/{nid}.json"
            if n.get("region_id") not in regions:
                self.err(f"[{loc}] Dangling region_id '{n.get('region_id')}'")
            if n.get("dialogue_id") not in dialogues:
                self.err(f"[{loc}] Dangling dialogue_id '{n.get('dialogue_id')}'")
            hi = (n.get("appearance") or {}).get("held_item_id")
            if hi is not None and hi not in all_items:
                self.err(f"[{loc}] Dangling held_item_id '{hi}'")
            for off in n.get("shop_items", []):
                if off.get("item_id") not in all_items:
                    self.err(f"[{loc}] Dangling shop item_id '{off.get('item_id')}'")
                ct = off.get("currency_type")
                if ct != "gold" and ct not in all_items:
                    self.err(f"[{loc}] Dangling shop currency_type '{ct}'")

        # 14. Dialogues
        for did, dlg in dialogues.items():
            loc = f"npcs/dialogues/{did}.json"
            if dlg.get("npc_id") not in npcs:
                self.err(f"[{loc}] Dangling npc_id '{dlg.get('npc_id')}'")
            nodes = dlg.get("nodes", {})
            if dlg.get("entry_node_id") not in nodes:
                self.err(f"[{loc}] Missing entry_node_id '{dlg.get('entry_node_id')}'")
            for node_id, node in nodes.items():
                for opt in node.get("options", []):
                    for cond in opt.get("conditions", []):
                        qid = cond.get("quest_id")
                        if qid is not None and qid not in quests:
                            self.err(f"[{loc}] Node '{node_id}' condition dangling quest_id '{qid}'")
                    act = opt.get("action", {})
                    atype, atarget = act.get("type"), act.get("target")
                    if atype == "goto" and atarget not in nodes:
                        self.err(f"[{loc}] Node '{node_id}' goto dangling node '{atarget}'")
                    elif atype in {"accept_quest", "complete_quest"} and atarget not in quests:
                        self.err(f"[{loc}] Node '{node_id}' {atype} dangling quest '{atarget}'")

        # 15. Quests (+ DAG cycle check & solo_completable check)
        for qid, q in quests.items():
            loc = f"npcs/quests/{qid}.json"
            if q.get("solo_completable") is not True:
                self.err(f"[{loc}] All V1 quests must have solo_completable=true")
            if q.get("region_id") not in regions:
                self.err(f"[{loc}] Dangling region_id '{q.get('region_id')}'")
            for nfk in ("giver_npc_id", "turn_in_npc_id"):
                if q.get(nfk) not in npcs:
                    self.err(f"[{loc}] Dangling {nfk} '{q.get(nfk)}'")
            for pq in q.get("prereq_quest_ids", []):
                if pq not in quests:
                    self.err(f"[{loc}] Dangling prereq_quest_id '{pq}'")
            # Cycle detection via DFS
            visited: Set[str] = set()
            stack = list(q.get("prereq_quest_ids", []))
            while stack:
                cur = stack.pop()
                if cur == qid:
                    self.err(f"[{loc}] Cycle detected in prereq_quest_ids involving '{qid}'")
                    break
                if cur in visited or cur not in quests:
                    continue
                visited.add(cur)
                stack.extend(quests[cur].get("prereq_quest_ids", []))
            for o in q.get("objectives", []):
                ot, tid = o.get("type"), o.get("target_id")
                if ot == "KILL_ENTITY" and tid not in all_combat_entities:
                    self.err(f"[{loc}] KILL_ENTITY dangling target_id '{tid}'")
                elif ot == "COLLECT_ITEM" and tid not in all_items:
                    self.err(f"[{loc}] COLLECT_ITEM dangling target_id '{tid}'")
                elif ot == "TALK_NPC" and tid not in npcs:
                    self.err(f"[{loc}] TALK_NPC dangling target_id '{tid}'")
                elif ot == "REACH_ZONE" and tid not in regions:
                    self.err(f"[{loc}] REACH_ZONE dangling target_id '{tid}'")
                elif ot == "COMPLETE_DUNGEON" and tid not in dungeons:
                    self.err(f"[{loc}] COMPLETE_DUNGEON dangling target_id '{tid}'")
                elif ot == "ACTION_TUTORIAL" and tid not in VALID_TUTORIAL_TARGETS:
                    self.err(f"[{loc}] ACTION_TUTORIAL unknown target_id '{tid}'")
                elif ot not in {"KILL_ENTITY", "COLLECT_ITEM", "TALK_NPC", "REACH_ZONE", "COMPLETE_DUNGEON", "ACTION_TUTORIAL"}:
                    self.err(f"[{loc}] Unknown objective type '{ot}'")
            for rw_item in (q.get("rewards") or {}).get("items", []):
                if rw_item.get("item_id") not in all_items:
                    self.err(f"[{loc}] Dangling reward item_id '{rw_item.get('item_id')}'")

        # 16. Localization Coverage (zh_cn & en_us)
        for loc, key in sorted(self.used_lang_keys):
            if key not in self.zh_lang or not str(self.zh_lang[key]).strip():
                self.err(f"[lang/zh_cn.json] Missing or empty translation key '{key}' (used by {loc})")
            if key not in self.en_lang or not str(self.en_lang[key]).strip():
                self.err(f"[lang/en_us.json] Missing or empty translation key '{key}' (used by {loc})")

        zh_keys = set(self.zh_lang.keys())
        en_keys = set(self.en_lang.keys())
        for k in sorted(zh_keys - en_keys):
            self.err(f"[lang] Key present in zh_cn.json but missing in en_us.json: '{k}'")
        for k in sorted(en_keys - zh_keys):
            self.err(f"[lang] Key present in en_us.json but missing in zh_cn.json: '{k}'")

        # Verify 7-element dual-flavor mapping exists in both langs
        for elem in sorted(VALID_ELEMENTS):
            for suffix in ("western", "eastern", "desc"):
                ek = f"realmbridge.element.{elem}.{suffix}"
                if ek not in self.zh_lang or ek not in self.en_lang:
                    self.err(f"[lang] Missing required dual-flavor element key '{ek}'")

        # 17. Cross-pack asset verification (when assets/realmbridge/{items,vfx} exist)
        asset_items_dir = REPO_ROOT / "src" / "main" / "resources" / "assets" / "realmbridge" / "items"
        asset_vfx_dir = REPO_ROOT / "src" / "main" / "resources" / "assets" / "realmbridge" / "vfx"
        self.asset_items_matched = 0
        self.asset_vfx_matched = 0
        if asset_items_dir.exists():
            asset_item_ids = {p.stem for p in asset_items_dir.glob("*.json")}
            if asset_item_ids:
                for iid in sorted(all_items):
                    model_id = (templates[iid].get("item_model") if iid in templates else gems[iid].get("item_model")) or iid
                    if model_id not in asset_item_ids:
                        self.err(f"[assets/items] Missing client item model definition for '{model_id}'")
                    else:
                        self.asset_items_matched += 1
        if asset_vfx_dir.exists():
            asset_vfx_ids = {p.stem for p in asset_vfx_dir.glob("*.json")}
            if asset_vfx_ids:
                used_vfx = {s.get("vfx_id") for s in skills.values() if s.get("vfx_id")} | {
                    m.get("vfx_id") for m in mob_affixes.values() if m.get("vfx_id")
                }
                for vid in sorted(used_vfx):
                    if vid not in asset_vfx_ids:
                        self.err(f"[assets/vfx] Missing client VFX definition for '{vid}'")
                    else:
                        self.asset_vfx_matched += 1

    def print_report(self) -> int:
        print("=" * 64)
        print("RealmBridge V1 Datapack Validation Summary")
        print("=" * 64)
        total = 0
        for d in CANONICAL_DIRS:
            cnt = len(self.data[d])
            total += cnt
            print(f"  {d:<22}: {cnt:>4} JSON files")
        print("-" * 64)
        print(f"  {'TOTAL DATAPACK JSON':<22}: {total:>4} files")
        print(f"  {'zh_cn.json keys':<22}: {len(self.zh_lang):>4} keys")
        print(f"  {'en_us.json keys':<22}: {len(self.en_lang):>4} keys")
        print(f"  {'Referenced *_key':<22}: {len({k for _, k in self.used_lang_keys}):>4} unique keys")
        if self.asset_items_matched or self.asset_vfx_matched:
            print(f"  {'Asset items matched':<22}: {self.asset_items_matched:>4} / {len(self.data['items/templates']) + len(self.data['items/gems'])}")
            print(f"  {'Asset VFX matched':<22}: {self.asset_vfx_matched:>4} unique vfx_id")
        print("=" * 64)
        if self.errors:
            print(f"FAILED with {len(self.errors)} error(s):")
            for e in self.errors[:80]:
                print(f"  [ERROR] {e}")
            if len(self.errors) > 80:
                print(f"  ... and {len(self.errors) - 80} more error(s).")
            return 1
        print("PASSED: 0 errors! JSON syntax, schema, cross-refs, and bilingual lang 100% valid.")
        return 0


def main() -> int:
    v = Validator()
    v.load_all()
    v.validate_all()
    return v.print_report()


if __name__ == "__main__":
    sys.exit(main())
