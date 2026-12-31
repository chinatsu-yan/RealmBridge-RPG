"""
build_boss_alkas.py — Builds Boss 1: 烬羽领主 · 阿尔卡斯 (Ashen Feather Lord, Alkas)
and its Phase 2 Arena Prop: 圣火符文柱 (Holy Flame Rune Pillar).

Outputs under assets/models/boss_alkas/:
  - boss_alkas.bbmodel (Blockbench 4.10, embedded 512x512 diffuse + emissive, 8 animations)
  - boss_alkas.png & boss_alkas_emissive.png (512x512 = 32px/block density)
  - prop_holy_flame_pillar.bbmodel + 128x128 diffuse & emissive PNGs (2 animations)
  - java/*.java (NeoForge 26.1.2 native EntityModel, Animations, RenderState, Renderer)
  - previews/*.png (Turntable, Multi-Pose Action Sheet, Detail Closeups, UV Atlas QA)
"""

from __future__ import annotations

import os
import sys
from typing import List, Tuple

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from mc_model_kit import Bone, MCModel, render_model_view
from tex_painter import paint_alkas_face


WORKSPACE_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT_DIR = os.path.join(WORKSPACE_ROOT, "assets", "models", "boss_alkas")


# =============================================================================
# BOSS 1: 烬羽领主 · 阿尔卡斯 (Ashen Feather Lord, Alkas)
# =============================================================================

def build_boss_alkas() -> MCModel:
    # UV space 256x256 -> PNG 512x512 (32px/block crisp pixel art!)
    m = MCModel("boss_alkas", uv_w=256, uv_h=256, tex_scale=2)
    root = m.root

    # -------------------------------------------------------------------------
    # 1. PELVIS & LOWER BODY (y = 0..27)
    # -------------------------------------------------------------------------
    pelvis = root.add_bone("pelvis", origin=(0, 23, 0), color_idx=1)
    pelvis.add_cube("hips_core", (-7, 21, -4), (7, 26, 4), material="dark_iron", color_idx=1)
    pelvis.add_cube("war_belt", (-8, 24, -5), (8, 27, 5), material="armor_gold", style={"gold_top": True, "gold_bot": True}, color_idx=2)
    pelvis.add_cube("belt_buckle", (-3, 23, -6), (3, 28, -5), material="gold", color_idx=2)
    pelvis.add_cube("belt_gem", (-1, 24, -7), (1, 27, -6), material="ember_core", color_idx=4)
    pelvis.add_cube("rear_fauld", (-7, 17, 4), (7, 25, 5), material="dark_steel", style={"gold_bot": True, "h_bands": 2}, color_idx=1)

    # Articulated Front Sanctuary Tabard (+rot_x swings bottom gently forward clear of knees)
    tabard_u = pelvis.add_bone("front_tabard_upper", origin=(0, 24, -5), rotation=(6, 0, 0), color_idx=5)
    tabard_u.add_cube("tabard_top", (-4, 15, -6), (4, 24, -5), material="cape", style={"heraldry": True, "double_sided": True}, color_idx=5)
    tabard_l = tabard_u.add_bone("front_tabard_lower", origin=(0, 15, -5), rotation=(4, 0, 0), color_idx=5)
    tabard_l.add_cube("tabard_bot", (-4, 6, -6), (4, 15, -5), material="cape", style={"tattered": True, "double_sided": True}, color_idx=5)

    # Hinged Side Thigh Tassets (Right +X, Left -X)
    r_tasset = pelvis.add_bone("right_tasset", origin=(8, 25, 0), rotation=(0, 0, -10), color_idx=2)
    r_tasset.add_cube("r_tasset_plate", (8, 16, -4), (10, 25, 4), material="armor_gold", style={"h_bands": 3, "ember_cracks": True}, color_idx=2)
    r_tasset.add_cube("r_tasset_lip", (8, 14, -3), (10, 16, 3), material="gold", color_idx=2)

    l_tasset = pelvis.add_bone("left_tasset", origin=(-8, 25, 0), rotation=(0, 0, 10), color_idx=2)
    l_tasset.add_cube("l_tasset_plate", (-10, 16, -4), (-8, 25, 4), material="armor_gold", style={"h_bands": 3, "ember_cracks": True}, color_idx=2)
    l_tasset.add_cube("l_tasset_lip", (-10, 14, -3), (-8, 16, 3), material="gold", color_idx=2)

    # Articulated Legs (Two-segment legs with knee joints!)
    def add_leg(side: str, sgn: int):
        # sgn = +1 for Right (+X), -1 for Left (-X)
        hip_x = 5 * sgn
        leg = pelvis.add_bone(f"{side}_leg", origin=(hip_x, 22, 0), rotation=(0, -5 * sgn, -2 * sgn), color_idx=1)
        x0, x1 = (2, 8) if sgn > 0 else (-8, -2)
        leg.add_cube(f"{side}_thigh", (x0, 12, -3), (x1, 22, 3), material="dark_steel", style={"h_bands": 2, "gold_top": True}, color_idx=1)
        # Outer armored thigh flange
        ox0, ox1 = (8, 9) if sgn > 0 else (-9, -8)
        leg.add_cube(f"{side}_thigh_guard", (ox0, 14, -2), (ox1, 21, 2), material="armor_gold", style={"gold_trim": True}, color_idx=2)

        shin = leg.add_bone(f"{side}_shin", origin=(hip_x, 12, 0), rotation=(0, 0, 2 * sgn), color_idx=1)
        # Sculpted Gothic knee cop (poleyn) + gold crest
        shin.add_cube(f"{side}_knee", (x0, 10, -5), (x1, 14, -3), material="armor_gold", style={"gold_trim": True}, color_idx=2)
        kx0, kx1 = (4, 6) if sgn > 0 else (-6, -4)
        shin.add_cube(f"{side}_knee_spike", (kx0, 11, -6), (kx1, 14, -5), material="gold", color_idx=2)
        # Armored greave
        shin.add_cube(f"{side}_greave", (x0, 3, -3), (x1, 12, 3), material="dark_steel", style={"gold_bot": True, "h_bands": 2}, color_idx=1)
        shin.add_cube(f"{side}_shin_ridge", (kx0, 4, -4), (kx1, 10, -3), material="gold", color_idx=2)
        # Heavy sabaton armored boot + armored toe claw
        shin.add_cube(f"{side}_boot", (x0, 0, -5), (x1, 3, 4), material="dark_iron", style={"gold_top": True}, color_idx=1)
        tx0, tx1 = (3, 7) if sgn > 0 else (-7, -3)
        shin.add_cube(f"{side}_boot_toe", (tx0, 0, -7), (tx1, 2, -5), material="dark_steel", style={"gold_top": True}, color_idx=1)

    add_leg("right", +1)
    add_leg("left", -1)

    # -------------------------------------------------------------------------
    # 2. UPPER TORSO & BLACK-FLAME RELIQUARY CUIRASS (y = 26..48)
    # -------------------------------------------------------------------------
    torso = pelvis.add_bone("torso", origin=(0, 26, 0), color_idx=0)
    # V-taper armored waist/abdomen
    torso.add_cube("abdomen", (-7, 26, -4), (7, 33, 4), material="dark_iron", style={"h_bands": 3}, color_idx=0)
    torso.add_cube("abdomen_plastron", (-5, 27, -5), (5, 33, -4), material="armor_gold", style={"h_bands": 2, "gold_trim": False, "gold_bot": True}, color_idx=2)

    # Broad heroic upper cuirass
    torso.add_cube("chest_main", (-9, 33, -5), (9, 45, 5), material="dark_steel", style={"gold_trim": True, "h_bands": 2}, color_idx=0)
    # Sculpted breastplate with Black-Flame Reliquary Core imprisoned behind iron bars!
    torso.add_cube("chest_reliquary", (-7, 34, -7), (7, 44, -5), material="chest_core", color_idx=4)
    # Collarbone heavy mantle yoke
    torso.add_cube("shoulder_yoke", (-10, 44, -6), (10, 46, 6), material="armor_gold", style={"gold_trim": True}, color_idx=2)
    # Dorsal armored spine ridge with glowing molten fissures
    torso.add_cube("spine_ridge", (-3, 29, 5), (3, 44, 7), material="dark_iron", style={"ember_cracks": True, "h_bands": 4}, color_idx=0)

    # Raised Gothic Gorget / High Collar framing the Greathelm
    torso.add_cube("gorget_back", (-6, 45, 4), (6, 50, 6), material="armor_gold", style={"gold_top": True}, color_idx=2)
    torso.add_cube("gorget_right", (5, 45, -4), (7, 49, 4), material="armor_gold", style={"gold_top": True}, color_idx=2)
    torso.add_cube("gorget_left", (-7, 45, -4), (-5, 49, 4), material="armor_gold", style={"gold_top": True}, color_idx=2)
    torso.add_cube("gorget_front", (-5, 44, -7), (5, 47, -5), material="gold", color_idx=2)

    # 3-Segment Tattered Sanctuary Cloak (-rot_x billows hanging cloak cleanly BACKWARD +Z!)
    cape_u = torso.add_bone("cape_upper", origin=(0, 44, 6), rotation=(-12, 0, 0), color_idx=5)
    cape_u.add_cube("cape_seg1", (-8, 32, 6), (8, 44, 7), material="cape", style={"heraldry": True, "double_sided": True}, color_idx=5)
    cape_m = cape_u.add_bone("cape_mid", origin=(0, 32, 6), rotation=(-7, 0, 0), color_idx=5)
    cape_m.add_cube("cape_seg2", (-9, 20, 6), (9, 32, 7), material="cape", style={"double_sided": True}, color_idx=5)
    cape_l = cape_m.add_bone("cape_lower", origin=(0, 20, 6), rotation=(-6, 0, 0), color_idx=5)
    cape_l.add_cube("cape_seg3", (-10, 7, 6), (10, 20, 7), material="cape", style={"tattered": True, "double_sided": True}, color_idx=5)

    # -------------------------------------------------------------------------
    # 3. HEAD: FALLEN PALADIN GREATHELM, CROWN, HORNS & SHATTERED HALO
    # -------------------------------------------------------------------------
    head = torso.add_bone("head", origin=(0, 46, 0), color_idx=3)
    head.add_cube("neck", (-3, 45, -3), (3, 48, 3), material="dark_iron", color_idx=3)
    # Main Greathelm (front face has deep recessed glowing eyes + grille!)
    head.add_cube("greathelm", (-5, 47, -5), (5, 57, 5), material="helm", color_idx=3)
    # Armored brow overhang casting menace over glowing eye slits
    head.add_cube("helm_brow", (-5, 54, -6), (5, 56, -5), material="gold", color_idx=2)
    # Pointed Gothic lower jaw-beak / chin guard (sits cleanly below eye slits!)
    head.add_cube("helm_chin", (-3, 47, -6), (3, 50, -5), material="dark_steel", style={"gold_bot": True}, color_idx=3)
    # Central dorsal helmet crest ridge
    head.add_cube("helm_crest", (-1, 57, -4), (1, 60, 5), material="gold", color_idx=2)

    # Iron Crown of Embers (5 jagged cathedral spires around brow)
    head.add_cube("crown_center", (-1, 56, -6), (1, 62, -4), material="gold", color_idx=2)
    head.add_cube("crown_r1", (2, 56, -6), (4, 60, -4), material="armor_gold", style={"gold_top": True}, color_idx=2)
    head.add_cube("crown_l1", (-4, 56, -6), (-2, 60, -4), material="armor_gold", style={"gold_top": True}, color_idx=2)
    head.add_cube("crown_r2", (5, 55, -2), (6, 59, 1), material="dark_steel", style={"gold_top": True}, color_idx=2)
    head.add_cube("crown_l2", (-6, 55, -2), (-5, 59, 1), material="dark_steel", style={"gold_top": True}, color_idx=2)

    # Twin Swept Curved Obsidian-Ember Horns
    r_horn1 = head.add_bone("right_horn_base", origin=(5, 55, -1), rotation=(16, -10, -28), color_idx=4)
    r_horn1.add_cube("r_horn_seg1", (4, 54, -2), (7, 60, 1), material="horn", color_idx=4)
    r_horn2 = r_horn1.add_bone("right_horn_tip", origin=(6, 60, 0), rotation=(20, 0, 18), color_idx=4)
    r_horn2.add_cube("r_horn_seg2", (5, 59, -1), (7, 65, 1), material="horn", style={"tip_glow": True}, color_idx=4)

    l_horn1 = head.add_bone("left_horn_base", origin=(-5, 55, -1), rotation=(16, 10, 28), color_idx=4)
    l_horn1.add_cube("l_horn_seg1", (-7, 54, -2), (-4, 60, 1), material="horn", color_idx=4)
    l_horn2 = l_horn1.add_bone("left_horn_tip", origin=(-6, 60, 0), rotation=(20, 0, -18), color_idx=4)
    l_horn2.add_cube("l_horn_seg2", (-7, 59, -1), (-5, 65, 1), material="horn", style={"tip_glow": True}, color_idx=4)

    # Levitating Shattered Antique-Gold & Ember Half-Halo behind Greathelm (sleek 1u profile!)
    halo = head.add_bone("halo", origin=(0, 57, 8), rotation=(10, 0, 0), color_idx=4)
    halo.add_cube("halo_top_r", (0, 65, 8), (6, 66, 9), material="halo", color_idx=4)
    halo.add_cube("halo_r_up", (6, 61, 8), (8, 65, 9), material="halo", rot=(0, 0, -28), pivot=(6, 65, 8.5), color_idx=4)
    halo.add_cube("halo_r_mid", (8, 55, 8), (9, 61, 9), material="halo", color_idx=4)
    halo.add_cube("halo_r_bot", (6, 51, 8), (8, 55, 9), material="halo", rot=(0, 0, 28), pivot=(8, 55, 8.5), color_idx=4)
    halo.add_cube("halo_bot", (-4, 50, 8), (5, 51, 9), material="halo", color_idx=4)
    halo.add_cube("halo_l_bot", (-7, 51, 8), (-5, 55, 9), material="halo", rot=(0, 0, -28), pivot=(-5, 51, 8.5), color_idx=4)
    # Floating fractured shard hovering across the broken left gap
    halo.add_cube("halo_l_shard", (-9, 58, 8), (-8, 62, 9), material="halo", rot=(0, 0, 22), pivot=(-8.5, 60, 8.5), color_idx=4)

    # -------------------------------------------------------------------------
    # 4. RIGHT ARM (+X) + 「烬灭黑炎大剑」ASHEN BLACK-FLAME GREATSWORD
    # -------------------------------------------------------------------------
    r_arm = torso.add_bone("right_arm", origin=(11, 42, 0), rotation=(8, 0, -10), color_idx=0)
    # Colossal Layered Gothic Pauldron
    r_arm.add_cube("r_pauldron_main", (9, 38, -5), (18, 46, 5), material="armor_gold", style={"h_bands": 2, "ember_cracks": True}, color_idx=2)
    r_arm.add_cube("r_pauldron_crest", (10, 46, -4), (16, 49, 4), material="armor_gold", rot=(0, 0, -14), pivot=(11, 46, 0), color_idx=2)
    r_arm.add_cube("r_pauldron_wing", (17, 41, -3), (20, 47, 3), material="gold", rot=(0, 0, -24), pivot=(18, 42, 0), color_idx=2)
    # Upper arm rerebrace
    r_arm.add_cube("r_upper_arm", (10, 31, -3), (16, 40, 3), material="dark_steel", style={"h_bands": 2}, color_idx=0)

    # Natural forward elbow flexion (+24 deg X!)
    r_forearm = r_arm.add_bone("right_forearm", origin=(13, 31, 0), rotation=(24, -6, 4), color_idx=0)
    r_forearm.add_cube("r_elbow_couter", (11, 29, 2), (15, 33, 5), material="armor_gold", color_idx=2)
    r_forearm.add_cube("r_vambrace", (10, 20, -3), (16, 31, 3), material="armor_gold", style={"gold_bot": True, "h_bands": 2}, color_idx=2)

    # Greatsword child of right_forearm — held in iconic Dark-Fantasy diagonal outward-forward guard!
    # (-108 deg X tilts blade forward-downward; -24 deg Y & -22 deg Z sweep it proudly outward clear of legs!)
    sword = r_forearm.add_bone("weapon_main", origin=(13, 21, -1), rotation=(-108, -24, -22), color_idx=4)
    sword.add_cube("sword_pommel_orb", (12, 10, -2), (14, 12, 0), material="ember_core", color_idx=4)
    sword.add_cube("sword_pommel", (11, 12, -3), (15, 15, 1), material="gold", color_idx=2)
    sword.add_cube("sword_grip", (12, 15, -2), (14, 25, 0), material="leather", color_idx=1)
    # Swept Winged Gothic Crossguard + Blazing Ember Socket
    sword.add_cube("sword_guard_core", (9, 25, -3), (17, 28, 1), material="gold", color_idx=2)
    sword.add_cube("sword_guard_gem", (12, 25, -4), (14, 28, 2), material="ember_core", color_idx=4)
    sword.add_cube("sword_quillon_r", (17, 25, -2), (22, 28, 0), material="gold", rot=(0, 0, 22), pivot=(17, 26, -1), color_idx=2)
    sword.add_cube("sword_quillon_l", (4, 25, -2), (9, 28, 0), material="gold", rot=(0, 0, -22), pivot=(9, 26, -1), color_idx=2)
    # Colossal Fullered Black-Flame Greatsword Blade (tapered multi-tier integer segments!)
    sword.add_cube("sword_blade_base", (10, 28, -2), (16, 44, 0), material="sword_blade", color_idx=4)
    sword.add_cube("sword_spur_r", (16, 31, -2), (18, 35, 0), material="dark_steel", rot=(0, 0, -18), pivot=(16, 32, -1), color_idx=0)
    sword.add_cube("sword_spur_l", (8, 31, -2), (10, 35, 0), material="dark_steel", rot=(0, 0, 18), pivot=(10, 32, -1), color_idx=0)
    sword.add_cube("sword_blade_mid", (11, 44, -2), (15, 53, 0), material="sword_blade", color_idx=4)
    sword.add_cube("sword_blade_tip", (12, 53, -1), (14, 58, 0), material="sword_blade", color_idx=4)

    # -------------------------------------------------------------------------
    # 5. LEFT ARM (-X) + 「残辉黑铁重盾」FALLEN SANCTUM TOWER SHIELD
    # -------------------------------------------------------------------------
    l_arm = torso.add_bone("left_arm", origin=(-11, 42, 0), rotation=(10, 0, 10), color_idx=0)
    l_arm.add_cube("l_pauldron_main", (-18, 38, -5), (-9, 46, 5), material="armor_gold", style={"h_bands": 2, "ember_cracks": True}, color_idx=2)
    l_arm.add_cube("l_pauldron_crest", (-16, 46, -4), (-10, 49, 4), material="armor_gold", rot=(0, 0, 14), pivot=(-11, 46, 0), color_idx=2)
    l_arm.add_cube("l_pauldron_wing", (-20, 41, -3), (-17, 47, 3), material="gold", rot=(0, 0, 24), pivot=(-18, 42, 0), color_idx=2)
    l_arm.add_cube("l_upper_arm", (-16, 31, -3), (-10, 40, 3), material="dark_steel", style={"h_bands": 2}, color_idx=0)

    # Natural forward elbow guard flexion (+26 deg X!)
    l_forearm = l_arm.add_bone("left_forearm", origin=(-13, 31, 0), rotation=(26, 14, -4), color_idx=0)
    l_forearm.add_cube("l_elbow_couter", (-15, 29, 2), (-11, 33, 5), material="armor_gold", color_idx=2)
    l_forearm.add_cube("l_vambrace", (-16, 20, -3), (-10, 31, 3), material="armor_gold", style={"gold_bot": True, "h_bands": 2}, color_idx=2)

    # Heavy Gothic Tower Shield mounted on left forearm, angled forward-left (+42 deg Y)
    shield = l_forearm.add_bone("weapon_off", origin=(-16, 25, -1), rotation=(-14, 42, 0), color_idx=2)
    shield.add_cube("shield_grip", (-18, 24, -3), (-14, 27, -1), material="leather", color_idx=1)
    shield.add_cube("shield_body", (-23, 17, -5), (-9, 36, -3), material="shield", color_idx=2)
    shield.add_cube("shield_crown", (-21, 36, -5), (-11, 39, -3), material="armor_gold", style={"gold_top": True}, color_idx=2)
    shield.add_cube("shield_crest", (-18, 39, -5), (-14, 41, -3), material="gold", color_idx=2)
    shield.add_cube("shield_lower", (-21, 13, -5), (-11, 17, -3), material="armor_gold", style={"gold_bot": True}, color_idx=2)
    shield.add_cube("shield_spike", (-18, 9, -5), (-14, 13, -3), material="dark_steel", style={"gold_bot": True}, color_idx=0)
    shield.add_cube("shield_tip", (-17, 7, -4), (-15, 9, -3), material="gold", color_idx=2)

    # -------------------------------------------------------------------------
    # 6. 「烬羽双翼」CHARRED EMBER SERAPH WINGS (2-joint articulated, 7 feathers/side!)
    # -------------------------------------------------------------------------
    def add_wing(side: str, sgn: int):
        # sgn = +1 for Right (+X), -1 for Left (-X)
        # Inner wing swept back ~26 deg (-26*sgn on Y) and lifted upward (+14*sgn on Z)
        w_in = torso.add_bone(
            f"{side}_wing_inner",
            origin=(4 * sgn, 42, 6),
            rotation=(8, -26 * sgn, 14 * sgn),
            color_idx=4,
        )
        # Armored wing spar + sculpted upper covert armor plates (layered feather depth!)
        sx0, sx1 = (4, 20) if sgn > 0 else (-20, -4)
        w_in.add_cube(f"{side}_wing_spar_in", (sx0, 41, 6), (sx1, 44, 8), material="dark_iron", style={"gold_top": True}, color_idx=0)
        cx0, cx1 = (6, 18) if sgn > 0 else (-18, -6)
        w_in.add_cube(f"{side}_wing_covert_in", (cx0, 36, 8), (cx1, 42, 9), material="armor_gold", style={"h_bands": 2}, color_idx=2)
        kx0, kx1 = (18, 22) if sgn > 0 else (-22, -18)
        w_in.add_cube(f"{side}_wing_knuckle", (kx0, 43, 5), (kx1, 48, 8), material="gold", color_idx=2)
        # Upper wing bone talon claw
        tx0, tx1 = (19, 21) if sgn > 0 else (-21, -19)
        w_in.add_cube(f"{side}_wing_talon", (tx0, 48, 5), (tx1, 52, 7), material="horn", style={"tip_glow": True}, rot=(18, 0, -16 * sgn), pivot=(20 * sgn, 48, 6), color_idx=4)

        # 3 Inner Secondary Feathers (splaying cleanly outward via +rot_z for Right, -rot_z for Left!)
        in_feathers = [
            (6, 11, 25, 42, 6, 0.36),
            (11, 16, 21, 42, 11, 0.42),
            (16, 21, 17, 42, 16, 0.46),
        ]
        for idx, (a, b, y0, y1, splay, glow) in enumerate(in_feathers, start=1):
            fx0, fx1 = (a, b) if sgn > 0 else (-b, -a)
            px = ((a + b) * 0.5) * sgn
            w_in.add_cube(
                f"{side}_feather_in_{idx}",
                (fx0, y0, 7),
                (fx1, y1, 8),
                material="wing_feather",
                style={"glow_ratio": glow, "double_sided": True},
                rot=(0, 0, splay * sgn),
                pivot=(px, y1, 7.5),
                color_idx=4,
            )

        # Outer Wing Pinion (articulated fold/spread joint!)
        w_out = w_in.add_bone(
            f"{side}_wing_outer",
            origin=(20 * sgn, 43, 7),
            rotation=(0, -16 * sgn, -16 * sgn),
            color_idx=4,
        )
        ox0, ox1 = (20, 38) if sgn > 0 else (-38, -20)
        w_out.add_cube(f"{side}_wing_spar_out", (ox0, 42, 6), (ox1, 44, 8), material="dark_iron", style={"gold_top": True}, color_idx=0)
        ocx0, ocx1 = (21, 33) if sgn > 0 else (-33, -21)
        w_out.add_cube(f"{side}_wing_covert_out", (ocx0, 37, 8), (ocx1, 42, 9), material="dark_steel", style={"gold_bot": True}, color_idx=0)

        # 4 Sweeping Primary Pinion Ember Feathers fanning into an archangel silhouette!
        out_feathers = [
            (20, 25, 15, 43, 18, 0.48),
            (25, 30, 17, 43, 27, 0.54),
            (30, 35, 21, 43, 38, 0.58),
            (34, 39, 26, 44, 52, 0.65),
        ]
        for idx, (a, b, y0, y1, splay, glow) in enumerate(out_feathers, start=1):
            fx0, fx1 = (a, b) if sgn > 0 else (-b, -a)
            px = ((a + b) * 0.5) * sgn
            w_out.add_cube(
                f"{side}_feather_out_{idx}",
                (fx0, y0, 7),
                (fx1, y1, 8),
                material="wing_feather",
                style={"glow_ratio": glow, "double_sided": True},
                rot=(0, 0, splay * sgn),
                pivot=(px, y1, 7.5),
                color_idx=4,
            )

    add_wing("right", +1)
    add_wing("left", -1)

    # -------------------------------------------------------------------------
    # 7. EIGHT ARPG KEYFRAME ANIMATIONS (Exact Right-Handed Blockbench Signs!)
    # Hanging limbs (arms/legs/shins/cape/tabard): +rot_x = FORWARD (-Z), -rot_x = BACKWARD (+Z)
    # Rising parts (torso/head/sword blade):       -rot_x = FORWARD (-Z), +rot_x = BACKWARD (+Z)
    # -------------------------------------------------------------------------

    # 1) idle (2.4s loop) — Regal ominous breathing, floating halo, gentle ember wing & cape sway
    a_idle = m.add_animation("idle", 2.4, "loop")
    a_idle.add_pos("pelvis", [(0.0, (0, 0, 0)), (1.2, (0, -0.8, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("torso", [(0.0, (0, 0, 0)), (1.2, (-2.5, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("head", [(0.0, (0, 0, 0)), (1.2, (2.5, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_pos("halo", [(0.0, (0, 0, 0)), (1.2, (0, 1.3, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("halo", [(0.0, (0, 0, 0)), (1.2, (0, 0, 7)), (2.4, (0, 0, 0))])
    a_idle.add_rot("right_arm", [(0.0, (0, 0, 0)), (1.2, (-3, 0, -2)), (2.4, (0, 0, 0))])
    a_idle.add_rot("left_arm", [(0.0, (0, 0, 0)), (1.2, (3, 2, 2)), (2.4, (0, 0, 0))])
    a_idle.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (1.2, (0, 5, 4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("right_wing_outer", [(0.0, (0, 0, 0)), (1.2, (0, 4, 3)), (2.4, (0, 0, 0))])
    a_idle.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (1.2, (0, -5, -4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("left_wing_outer", [(0.0, (0, 0, 0)), (1.2, (0, -4, -3)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_upper", [(0.0, (0, 0, 0)), (1.2, (-5, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_lower", [(0.0, (-2, 0, 0)), (0.8, (-8, 0, 0)), (1.8, (2, 0, 0)), (2.4, (-2, 0, 0))])
    a_idle.add_rot("front_tabard_lower", [(0.0, (0, 0, 0)), (1.2, (4, 0, 0)), (2.4, (0, 0, 0))])

    # 2) walk (1.2s loop) — Heavy armored paladin stride with anatomically correct knee flexion (-rot_x)
    a_walk = m.add_animation("walk", 1.2, "loop")
    a_walk.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.3, (0, 1.4, 0)), (0.6, (0, -0.6, 0)), (0.9, (0, 1.4, 0)), (1.2, (0, 0, 0))])
    a_walk.add_rot("torso", [(0.0, (-4, -5, 0)), (0.6, (-4, 5, 0)), (1.2, (-4, -5, 0))])
    a_walk.add_rot("right_leg", [(0.0, (24, 0, 0)), (0.3, (-4, 0, 0)), (0.6, (-22, 0, 0)), (0.9, (8, 0, 0)), (1.2, (24, 0, 0))])
    a_walk.add_rot("right_shin", [(0.0, (-8, 0, 0)), (0.3, (-28, 0, 0)), (0.6, (-6, 0, 0)), (0.9, (-24, 0, 0)), (1.2, (-8, 0, 0))])
    a_walk.add_rot("left_leg", [(0.0, (-22, 0, 0)), (0.3, (8, 0, 0)), (0.6, (24, 0, 0)), (0.9, (-4, 0, 0)), (1.2, (-22, 0, 0))])
    a_walk.add_rot("left_shin", [(0.0, (-6, 0, 0)), (0.3, (-24, 0, 0)), (0.6, (-8, 0, 0)), (0.9, (-28, 0, 0)), (1.2, (-6, 0, 0))])
    a_walk.add_rot("right_arm", [(0.0, (-12, 0, 0)), (0.6, (14, 0, 0)), (1.2, (-12, 0, 0))])
    a_walk.add_rot("left_arm", [(0.0, (10, 0, 0)), (0.6, (-8, 0, 0)), (1.2, (10, 0, 0))])
    a_walk.add_rot("cape_upper", [(0.0, (-14, 0, 0)), (0.6, (-20, 0, 0)), (1.2, (-14, 0, 0))])
    a_walk.add_rot("cape_lower", [(0.0, (-10, 0, 0)), (0.6, (-16, 0, 0)), (1.2, (-10, 0, 0))])

    # 3) slash_cleave (1.6s once) — P1「大剑扇形烈焰斩」high overhead-right windup + 180-deg sweeping cleave!
    a_slash = m.add_animation("slash_cleave", 1.6, "once")
    a_slash.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.50, (0, -2.5, 2)), (0.78, (0, -3.5, -5)), (1.15, (0, -1.5, -2)), (1.6, (0, 0, 0))])
    a_slash.add_rot("torso", [(0.0, (0, 0, 0)), (0.50, (10, -48, -6)), (0.78, (-16, 54, 8)), (1.15, (-8, 34, 4)), (1.6, (0, 0, 0))])
    a_slash.add_rot("head", [(0.0, (0, 0, 0)), (0.50, (-4, 38, 0)), (0.78, (10, -38, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.50, (82, -46, -54)), (0.78, (76, 62, 26)), (1.15, (40, 34, 10)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_forearm", [(0.0, (0, 0, 0)), (0.50, (22, 0, -10)), (0.78, (-16, 0, 12)), (1.6, (0, 0, 0))])
    a_slash.add_rot("weapon_main", [(0.0, (0, 0, 0)), (0.50, (96, 18, -18)), (0.78, (22, 26, 36)), (1.6, (0, 0, 0))])
    a_slash.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.50, (24, 22, 14)), (0.78, (-24, -18, 22)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (0.50, (0, 22, 18)), (0.78, (0, -12, 6)), (1.6, (0, 0, 0))])
    a_slash.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (0.50, (0, -22, -18)), (0.78, (0, 10, -8)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_leg", [(0.0, (0, 0, 0)), (0.50, (-18, 0, 0)), (0.78, (28, 0, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_shin", [(0.0, (0, 0, 0)), (0.78, (-28, 0, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("left_leg", [(0.0, (0, 0, 0)), (0.50, (16, 0, 0)), (0.78, (-22, 0, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("cape_upper", [(0.0, (0, 0, 0)), (0.50, (-10, 18, 0)), (0.78, (-22, -24, 0)), (1.6, (0, 0, 0))])

    # 4) charge_rush (0.8s loop) — P1「冲锋直线预警」upright shield battering-ram + sword trailed back-right!
    a_charge = m.add_animation("charge_rush", 0.8, "loop")
    a_charge.add_pos("pelvis", [(0.0, (0, -4, -3)), (0.4, (0, -2.5, -3)), (0.8, (0, -4, -3))])
    a_charge.add_rot("torso", [(0.0, (-22, 24, 0)), (0.4, (-24, 28, 0)), (0.8, (-22, 24, 0))])
    a_charge.add_rot("head", [(0.0, (20, -20, 0)), (0.8, (20, -20, 0))])
    a_charge.add_rot("left_arm", [(0.0, (50, -30, -14)), (0.8, (50, -30, -14))])
    a_charge.add_rot("left_forearm", [(0.0, (14, 14, 0)), (0.8, (14, 14, 0))])
    a_charge.add_rot("weapon_off", [(0.0, (-48, -42, 0)), (0.8, (-48, -42, 0))])
    a_charge.add_rot("right_arm", [(0.0, (-34, -36, -34)), (0.8, (-34, -36, -34))])
    a_charge.add_rot("weapon_main", [(0.0, (16, -24, -18)), (0.8, (16, -24, -18))])
    a_charge.add_rot("right_wing_inner", [(0.0, (12, -28, -8)), (0.4, (12, -22, -4)), (0.8, (12, -28, -8))])
    a_charge.add_rot("left_wing_inner", [(0.0, (12, 28, 8)), (0.4, (12, 22, 4)), (0.8, (12, 28, 8))])
    a_charge.add_rot("right_leg", [(0.0, (34, 0, 0)), (0.4, (-30, 0, 0)), (0.8, (34, 0, 0))])
    a_charge.add_rot("right_shin", [(0.0, (-26, 0, 0)), (0.4, (-38, 0, 0)), (0.8, (-26, 0, 0))])
    a_charge.add_rot("left_leg", [(0.0, (-30, 0, 0)), (0.4, (34, 0, 0)), (0.8, (-30, 0, 0))])
    a_charge.add_rot("left_shin", [(0.0, (-38, 0, 0)), (0.4, (-26, 0, 0)), (0.8, (-38, 0, 0))])
    a_charge.add_rot("cape_upper", [(0.0, (-38, 0, 0)), (0.4, (-46, 0, 0)), (0.8, (-38, 0, 0))])
    a_charge.add_rot("cape_lower", [(0.0, (-18, 0, 0)), (0.4, (-26, 0, 0)), (0.8, (-18, 0, 0))])

    # 5) shield_slam (1.4s once) — P1「重盾震地」high hoist + earth-shattering ground smash!
    a_slam = m.add_animation("shield_slam", 1.4, "once")
    a_slam.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.48, (0, 2.5, 2)), (0.70, (0, -7.5, -4)), (1.0, (0, -7.0, -4)), (1.4, (0, 0, 0))])
    a_slam.add_rot("torso", [(0.0, (0, 0, 0)), (0.48, (16, 14, 0)), (0.70, (-28, -16, 0)), (1.0, (-26, -14, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.48, (124, 6, 12)), (0.70, (46, -16, -8)), (1.0, (44, -14, -8)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_forearm", [(0.0, (0, 0, 0)), (0.48, (16, 0, 0)), (0.70, (-10, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("weapon_off", [(0.0, (0, 0, 0)), (0.48, (18, -32, 0)), (0.70, (-16, -42, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.48, (-18, 0, -18)), (0.70, (-34, 0, -24)), (1.4, (0, 0, 0))])
    a_slam.add_rot("right_leg", [(0.0, (0, 0, 0)), (0.48, (-8, 0, 0)), (0.70, (42, 0, 0)), (1.0, (42, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("right_shin", [(0.0, (0, 0, 0)), (0.70, (-58, 0, 0)), (1.0, (-58, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_leg", [(0.0, (0, 0, 0)), (0.70, (-26, 0, 0)), (1.0, (-26, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_shin", [(0.0, (0, 0, 0)), (0.70, (-48, 0, 0)), (1.0, (-48, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (0.48, (0, 24, 22)), (0.70, (0, 14, -6)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (0.48, (0, -24, -22)), (0.70, (0, -14, 6)), (1.4, (0, 0, 0))])
    a_slam.add_rot("cape_upper", [(0.0, (0, 0, 0)), (0.70, (-28, 0, 0)), (1.4, (0, 0, 0))])

    # 6) phase2_ignite (2.2s once) — 55% HP「圣堂焚焰」cataclysmic full-wingspan seraph roar!
    a_p2 = m.add_animation("phase2_ignite", 2.2, "once")
    a_p2.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.50, (0, -4.5, 0)), (0.95, (0, 2.0, 0)), (1.55, (0, 1.5, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("torso", [(0.0, (0, 0, 0)), (0.50, (-22, 0, 0)), (0.95, (18, 0, 0)), (1.55, (14, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("head", [(0.0, (0, 0, 0)), (0.50, (-24, 0, 0)), (0.95, (28, 0, 0)), (1.55, (24, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_pos("halo", [(0.0, (0, 0, 0)), (0.50, (0, -1.5, 0)), (0.95, (0, 4.5, -1)), (1.55, (0, 4.0, -1)), (2.2, (0, 0, 0))])
    a_p2.add_rot("halo", [(0.0, (0, 0, 0)), (0.95, (0, 0, 180)), (2.2, (0, 0, 360))], interp="linear")
    a_p2.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.50, (32, 34, 16)), (0.95, (14, -24, -46)), (1.55, (12, -22, -42)), (2.2, (0, 0, 0))])
    a_p2.add_rot("weapon_main", [(0.0, (0, 0, 0)), (0.95, (62, 0, -12)), (1.55, (58, 0, -10)), (2.2, (0, 0, 0))])
    a_p2.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.50, (32, -30, -16)), (0.95, (12, 22, 42)), (1.55, (10, 20, 38)), (2.2, (0, 0, 0))])
    # MASSIVE FULL WINGSPAN UNFURL (from folded -> sweeping 4.75-block archangel span!)
    a_p2.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (0.50, (0, -28, -22)), (0.95, (-6, 24, 22)), (1.55, (-6, 22, 20)), (2.2, (0, 0, 0))])
    a_p2.add_rot("right_wing_outer", [(0.0, (0, 0, 0)), (0.50, (0, -32, -24)), (0.95, (0, 16, 20)), (1.55, (0, 16, 18)), (2.2, (0, 0, 0))])
    a_p2.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (0.50, (0, 28, 22)), (0.95, (-6, -24, -22)), (1.55, (-6, -22, -20)), (2.2, (0, 0, 0))])
    a_p2.add_rot("left_wing_outer", [(0.0, (0, 0, 0)), (0.50, (0, 32, 24)), (0.95, (0, -16, -20)), (1.55, (0, -16, -18)), (2.2, (0, 0, 0))])
    # Cloak billows violently BACKWARD (-34 deg X!) during fiery shockwave!
    a_p2.add_rot("cape_upper", [(0.0, (0, 0, 0)), (0.95, (-34, 0, 0)), (1.55, (-28, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("cape_lower", [(0.0, (0, 0, 0)), (0.95, (-22, 0, 0)), (1.55, (-16, 0, 0)), (2.2, (0, 0, 0))])

    # 7) staggered (1.6s loop) — 韧性破防瘫痪: kneeling cleanly on left knee, right foot planted, head hung low!
    a_stag = m.add_animation("staggered", 1.6, "loop")
    a_stag.add_pos("pelvis", [(0.0, (0, -9.5, 0)), (0.8, (0, -10.2, 0)), (1.6, (0, -9.5, 0))])
    a_stag.add_rot("torso", [(0.0, (-30, 0, 0)), (0.8, (-34, 0, 0)), (1.6, (-30, 0, 0))])
    a_stag.add_rot("head", [(0.0, (-26, -6, 0)), (0.8, (-30, 6, 0)), (1.6, (-26, -6, 0))])
    a_stag.add_rot("right_leg", [(0.0, (66, 0, 0)), (1.6, (66, 0, 0))])
    a_stag.add_rot("right_shin", [(0.0, (-78, 0, 0)), (1.6, (-78, 0, 0))])
    a_stag.add_rot("left_leg", [(0.0, (-24, 0, 0)), (1.6, (-24, 0, 0))])
    a_stag.add_rot("left_shin", [(0.0, (-74, 0, 0)), (1.6, (-74, 0, 0))])
    a_stag.add_rot("right_arm", [(0.0, (22, 0, 10)), (0.8, (26, 0, 12)), (1.6, (22, 0, 10))])
    a_stag.add_rot("weapon_main", [(0.0, (-26, 0, 14)), (1.6, (-26, 0, 14))])
    a_stag.add_rot("left_arm", [(0.0, (16, 0, -10)), (0.8, (20, 0, -12)), (1.6, (16, 0, -10))])
    a_stag.add_rot("right_wing_inner", [(0.0, (10, -18, -30)), (0.8, (10, -20, -33)), (1.6, (10, -18, -30))])
    a_stag.add_rot("right_wing_outer", [(0.0, (0, -20, -24)), (1.6, (0, -20, -24))])
    a_stag.add_rot("left_wing_inner", [(0.0, (10, 18, 30)), (0.8, (10, 20, 33)), (1.6, (10, 18, 30))])
    a_stag.add_rot("left_wing_outer", [(0.0, (0, 20, 24)), (1.6, (0, 20, 24))])
    a_stag.add_rot("cape_upper", [(0.0, (-12, 0, 0)), (1.6, (-12, 0, 0))])

    # 8) death (2.0s hold) — Collapses to knees then pitches heavily forward onto cathedral floor
    a_die = m.add_animation("death", 2.0, "hold")
    a_die.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.65, (0, -9.5, 2)), (1.35, (0, -18.5, -10)), (2.0, (0, -19.0, -11))])
    a_die.add_rot("pelvis", [(0.0, (0, 0, 0)), (0.65, (-12, 0, 0)), (1.35, (-78, 0, 0)), (2.0, (-84, 0, 0))])
    a_die.add_rot("torso", [(0.0, (0, 0, 0)), (0.65, (-22, 0, 0)), (1.35, (-10, 0, 0)), (2.0, (-8, 0, 0))])
    a_die.add_rot("head", [(0.0, (0, 0, 0)), (0.65, (22, 0, 0)), (1.35, (-18, 12, 0)), (2.0, (-22, 14, 0))])
    a_die.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.65, (-14, 0, -20)), (1.35, (44, -22, -48)), (2.0, (48, -24, -52))])
    a_die.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.65, (-10, 0, 18)), (1.35, (38, 26, 44)), (2.0, (42, 28, 48))])
    a_die.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (0.65, (0, -16, -26)), (2.0, (0, -34, -38))])
    a_die.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (0.65, (0, 16, 26)), (2.0, (0, 34, 38))])
    a_die.add_pos("halo", [(0.0, (0, 0, 0)), (1.4, (0, -8, 6)), (2.0, (0, -10, 7))])

    return m


# =============================================================================
# COMPANION PROP: 圣火符文柱 (Holy Flame Rune Pillar — Boss 1 Phase 2 Mechanic)
# =============================================================================

def build_holy_flame_pillar() -> MCModel:
    # UV space 128x128 -> PNG 256x256 (32px/block density!)
    m = MCModel("prop_holy_flame_pillar", uv_w=128, uv_h=128, tex_scale=2)
    root = m.root

    base = root.add_bone("base", origin=(0, 0, 0), color_idx=1)
    base.add_cube("plinth_low", (-8, 0, -8), (8, 3, 8), material="pillar_stone", color_idx=1)
    base.add_cube("plinth_mid", (-7, 3, -7), (7, 6, 7), material="pillar_stone", color_idx=1)
    # 4 corner iron anchor claws
    for cx, cz in ((-7, -7), (5, -7), (-7, 5), (5, 5)):
        base.add_cube(f"claw_{cx}_{cz}", (cx, 3, cz), (cx + 2, 9, cz + 2), material="dark_iron", style={"gold_top": True}, color_idx=0)

    shaft = base.add_bone("shaft", origin=(0, 6, 0), color_idx=0)
    # Main carved volcanic basalt shaft with glowing vertical Gothic flame runes on all 4 sides!
    shaft.add_cube("rune_column", (-5, 6, -5), (5, 28, 5), material="pillar_stone", style={"runes": True}, color_idx=0)
    shaft.add_cube("mid_ring", (-6, 16, -6), (6, 18, 6), material="armor_gold", style={"gold_top": True, "gold_bot": True}, color_idx=2)
    # Flared Gothic brazier capital
    shaft.add_cube("capital_low", (-6, 28, -6), (6, 30, 6), material="armor_gold", color_idx=2)
    shaft.add_cube("capital_bowl", (-7, 30, -7), (7, 33, 7), material="dark_iron", style={"gold_top": True}, color_idx=0)
    shaft.add_cube("brazier_coals", (-5, 32, -5), (5, 34, 5), material="ember_core", color_idx=4)

    # 4 Articulated Gothic Spiked Iron Prongs cradling the Holy Flame Crystal
    prong_specs = [
        ("prong_n", (0, 32, -6), (-14, 0, 0), (-2, 32, -8), (2, 41, -6)),
        ("prong_s", (0, 32, 6), (14, 0, 0), (-2, 32, 6), (2, 41, 8)),
        ("prong_e", (6, 32, 0), (0, 0, -14), (6, 32, -2), (8, 41, 2)),
        ("prong_w", (-6, 32, 0), (0, 0, 14), (-8, 32, -2), (-6, 41, 2)),
    ]
    for pname, orig, rot, frm, to in prong_specs:
        pb = shaft.add_bone(pname, origin=orig, rotation=rot, color_idx=2)
        pb.add_cube(f"{pname}_mesh", frm, to, material="armor_gold", style={"gold_top": True}, color_idx=2)
        # Sculpted gold finial tip on each brazier prong
        fx0, fy0, fz0 = frm
        fx1, fy1, fz1 = to
        cx = (fx0 + fx1) * 0.5
        cz = (fz0 + fz1) * 0.5
        pb.add_cube(f"{pname}_tip", (cx - 1, fy1, cz - 1), (cx + 1, fy1 + 2, cz + 1), material="gold", color_idx=2)

    # Levitating Rotating Holy Flame Crystal Core
    crystal = shaft.add_bone("crystal", origin=(0, 39, 0), color_idx=4)
    crystal.add_cube("crystal_core", (-2, 36, -2), (2, 42, 2), material="ember_core", color_idx=4)
    crystal.add_cube("crystal_oct", (-3, 37, -3), (3, 41, 3), material="ember_core", rot=(45, 45, 0), pivot=(0, 39, 0), color_idx=4)

    # Animations
    a_idle = m.add_animation("idle_active", 2.4, "loop")
    a_idle.add_pos("crystal", [(0.0, (0, 0, 0)), (1.2, (0, 2.2, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("crystal", [(0.0, (0, 0, 0)), (1.2, (0, 180, 0)), (2.4, (0, 360, 0))], interp="linear")
    a_idle.add_rot("prong_n", [(0.0, (0, 0, 0)), (1.2, (-5, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("prong_s", [(0.0, (0, 0, 0)), (1.2, (5, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("prong_e", [(0.0, (0, 0, 0)), (1.2, (0, 0, -5)), (2.4, (0, 0, 0))])
    a_idle.add_rot("prong_w", [(0.0, (0, 0, 0)), (1.2, (0, 0, 5)), (2.4, (0, 0, 0))])

    a_shatter = m.add_animation("shatter", 1.0, "hold")
    a_shatter.add_scale("crystal", [(0.0, (1, 1, 1)), (0.25, (1.4, 1.4, 1.4)), (0.6, (0.05, 0.05, 0.05)), (1.0, (0.01, 0.01, 0.01))])
    a_shatter.add_pos("crystal", [(0.0, (0, 0, 0)), (0.6, (0, -6, 0)), (1.0, (0, -6, 0))])
    a_shatter.add_rot("prong_n", [(0.0, (0, 0, 0)), (0.5, (-68, 0, 0)), (1.0, (-72, 0, 0))])
    a_shatter.add_rot("prong_s", [(0.0, (0, 0, 0)), (0.5, (68, 0, 0)), (1.0, (72, 0, 0))])
    a_shatter.add_rot("prong_e", [(0.0, (0, 0, 0)), (0.5, (0, 0, -68)), (1.0, (0, 0, -72))])
    a_shatter.add_rot("prong_w", [(0.0, (0, 0, 0)), (0.5, (0, 0, 68)), (1.0, (0, 0, 72))])
    a_shatter.add_rot("shaft", [(0.0, (0, 0, 0)), (0.4, (8, 0, 4)), (1.0, (14, 0, 8))])

    return m


# =============================================================================
# Build, Export & Render Preview Sheets
# =============================================================================

def make_contact_sheet(images: List[Image.Image], cols: int, pad: int = 12, bg=(12, 10, 16)) -> Image.Image:
    rows = (len(images) + cols - 1) // cols
    w = max(im.width for im in images)
    h = max(im.height for im in images)
    sheet = Image.new("RGB", (cols * w + (cols + 1) * pad, rows * h + (rows + 1) * pad), bg)
    for idx, im in enumerate(images):
        r, c = divmod(idx, cols)
        sheet.paste(im, (pad + c * (w + pad), pad + r * (h + pad)))
    return sheet


def build_all():
    os.makedirs(OUT_DIR, exist_ok=True)
    java_dir = os.path.join(OUT_DIR, "java")
    prev_dir = os.path.join(OUT_DIR, "previews")
    os.makedirs(java_dir, exist_ok=True)
    os.makedirs(prev_dir, exist_ok=True)

    # ---- 1. Build Boss 1: Alkas ----
    alkas = build_boss_alkas()
    used_w, used_h = alkas.pack_uvs(pad=1)
    n_bones = len(alkas.all_bones())
    n_cubes = len(alkas.all_cubes())
    print(f"[Alkas] Bones: {n_bones}, Cubes: {n_cubes}, UV used: {used_w}x{used_h} / {alkas.uv_w}x{alkas.uv_h}")

    diff_alkas, emis_alkas = alkas.build_textures(paint_alkas_face)
    diff_alkas.save(os.path.join(OUT_DIR, "boss_alkas.png"))
    emis_alkas.save(os.path.join(OUT_DIR, "boss_alkas_emissive.png"))
    alkas.export_bbmodel(os.path.join(OUT_DIR, "boss_alkas.bbmodel"), diff_alkas, emis_alkas)

    java_files = alkas.export_java_layer_code(
        package_name="com.mcplugins.rpg",
        class_prefix="BossAlkas",
        mod_id="rpgmod",
        render_state_class="BossAlkasRenderState",
        has_head_look=True,
        has_emissive=True,
    )
    for fname, src in java_files.items():
        with open(os.path.join(java_dir, fname), "w", encoding="utf-8") as f:
            f.write(src)

    # ---- 2. Build Companion Prop: Holy Flame Rune Pillar ----
    pillar = build_holy_flame_pillar()
    puw, puh = pillar.pack_uvs(pad=1)
    print(f"[Pillar] Bones: {len(pillar.all_bones())}, Cubes: {len(pillar.all_cubes())}, UV used: {puw}x{puh} / {pillar.uv_w}x{pillar.uv_h}")

    diff_p, emis_p = pillar.build_textures(paint_alkas_face)
    diff_p.save(os.path.join(OUT_DIR, "prop_holy_flame_pillar.png"))
    emis_p.save(os.path.join(OUT_DIR, "prop_holy_flame_pillar_emissive.png"))
    pillar.export_bbmodel(os.path.join(OUT_DIR, "prop_holy_flame_pillar.bbmodel"), diff_p, emis_p)

    p_java = pillar.export_java_layer_code(
        package_name="com.mcplugins.rpg",
        class_prefix="HolyFlamePillar",
        mod_id="rpgmod",
        render_state_class="HolyFlamePillarRenderState",
        has_head_look=False,
        has_emissive=True,
    )
    for fname, src in p_java.items():
        with open(os.path.join(java_dir, fname), "w", encoding="utf-8") as f:
            f.write(src)

    # ---- 3. Render Multi-Angle Previews & Pose Sheets ----
    anim_map = {a.name: a for a in alkas.animations}

    print("Rendering Alkas hero & turntable views...")
    # High-res Hero 3/4 with player scale reference (full wings & sword framed!)
    hero_img = render_model_view(
        alkas, diff_alkas, emis_alkas,
        width=960, height=960,
        cam_pos=(58, 44, -108), cam_target=(-2, 32, 0), fov_deg=40,
        clip=anim_map["idle"], anim_t=0.4,
        draw_player_ref=True,
        title="BOSS 1: ASHEN FEATHER LORD ALKAS (3.88b Tall vs 2.0b Player)",
    )
    hero_img.save(os.path.join(prev_dir, "alkas_hero_scale.png"))

    # 4-view Turntable (Front, 3/4 Left-Shield, Right-Sword Profile, Back Wings)
    views = [
        render_model_view(alkas, diff_alkas, emis_alkas, 600, 680, (0, 36, -124), (0, 32, 0), 40, title="FRONT VIEW (-Z)"),
        render_model_view(alkas, diff_alkas, emis_alkas, 600, 680, (-74, 42, -94), (0, 32, 0), 40, title="3/4 SHIELD SIDE"),
        render_model_view(alkas, diff_alkas, emis_alkas, 600, 680, (112, 38, -28), (0, 31, -4), 40, title="RIGHT SWORD PROFILE"),
        render_model_view(alkas, diff_alkas, emis_alkas, 600, 680, (24, 42, 118), (0, 32, 0), 40, title="BACK VIEW (WINGS & CLOAK)"),
    ]
    make_contact_sheet(views, cols=2).save(os.path.join(prev_dir, "alkas_turntable.png"))

    # Upper-body & Helmet / Chest / Sword / Shield Closeup
    closeup = render_model_view(
        alkas, diff_alkas, emis_alkas,
        width=820, height=760,
        cam_pos=(26, 49, -62), cam_target=(0, 42, -2), fov_deg=38,
        title="CLOSEUP: GREATHELM, CROWN, RELIQUARY CORE & SHIELD",
    )
    closeup.save(os.path.join(prev_dir, "alkas_closeup.png"))

    # Action Pose Sheet (Phase 2 Full Wingspan, Cleave Slash, Charge Rush, Shield Slam, Staggered)
    print("Rendering Alkas ARPG action pose sheet...")
    poses = [
        render_model_view(
            alkas, diff_alkas, emis_alkas, 600, 640, (18, 44, -138), (0, 34, 0), 42,
            clip=anim_map["phase2_ignite"], anim_t=1.1,
            title="PHASE 2 IGNITE (FULL 4.75b WINGSPAN)",
        ),
        render_model_view(
            alkas, diff_alkas, emis_alkas, 600, 640, (48, 44, -112), (0, 31, 0), 42,
            clip=anim_map["slash_cleave"], anim_t=0.52,
            title="SLASH CLEAVE - WINDUP TELEGRAPH",
        ),
        render_model_view(
            alkas, diff_alkas, emis_alkas, 600, 640, (48, 44, -112), (0, 31, 0), 42,
            clip=anim_map["slash_cleave"], anim_t=0.78,
            title="SLASH CLEAVE - 180 DEG SWEEP",
        ),
        render_model_view(
            alkas, diff_alkas, emis_alkas, 600, 640, (-68, 38, -98), (0, 29, 0), 42,
            clip=anim_map["charge_rush"], anim_t=0.2,
            title="CHARGE RUSH (SHIELD BULL-RUSH)",
        ),
        render_model_view(
            alkas, diff_alkas, emis_alkas, 600, 640, (-56, 38, -104), (0, 27, 0), 42,
            clip=anim_map["shield_slam"], anim_t=0.70,
            title="SHIELD SLAM (GROUND IMPACT)",
        ),
        render_model_view(
            alkas, diff_alkas, emis_alkas, 600, 640, (54, 34, -92), (0, 23, 0), 42,
            clip=anim_map["staggered"], anim_t=0.4,
            title="STAGGERED (STAGGER BREAK KNEEL)",
        ),
    ]
    make_contact_sheet(poses, cols=3).save(os.path.join(prev_dir, "alkas_poses.png"))

    # Pillar Preview (Active vs Shattered — generously framed!)
    print("Rendering Holy Flame Rune Pillar previews...")
    p_anims = {a.name: a for a in pillar.animations}
    p_views = [
        render_model_view(
            pillar, diff_p, emis_p, 540, 680, (42, 34, -72), (0, 22, 0), 38,
            clip=p_anims["idle_active"], anim_t=0.6,
            title="HOLY FLAME RUNE PILLAR (ACTIVE)",
        ),
        render_model_view(
            pillar, diff_p, emis_p, 540, 680, (42, 34, -72), (0, 22, 0), 38,
            clip=p_anims["shatter"], anim_t=0.95,
            title="HOLY FLAME RUNE PILLAR (SHATTERED)",
        ),
    ]
    make_contact_sheet(p_views, cols=2).save(os.path.join(prev_dir, "prop_pillar_preview.png"))

    # Texture Atlas QA preview (Diffuse + Emissive side by side on dark checker)
    def atlas_card(img: Image.Image, label: str) -> Image.Image:
        card = Image.new("RGB", (img.width + 20, img.height + 44), (18, 16, 24))
        bg = Image.new("RGBA", img.size, (28, 24, 34, 255))
        comp = Image.alpha_composite(bg, img).convert("RGB")
        card.paste(comp, (10, 34))
        d = ImageDraw.Draw(card)
        d.text((14, 10), label, fill=(240, 220, 185))
        return card

    make_contact_sheet(
        [
            atlas_card(diff_alkas, "DIFFUSE ATLAS (512x512 = 32px/block)"),
            atlas_card(emis_alkas, "EMISSIVE GLOW LAYER (512x512)"),
        ],
        cols=2,
    ).save(os.path.join(prev_dir, "alkas_texture_atlas.png"))

    print("ALL DONE! Outputs saved to:", OUT_DIR)


if __name__ == "__main__":
    build_all()
