"""
build_boss_alkas_v2.py — Complete Ground-Up v2 Sculpt & Pipeline for:
  - Boss 1: 烬羽领主 · 阿尔卡斯 (Ashen Feather Lord, Alkas — v2 Cataclysm/Mowzie Standard)
  - Companion Prop: 圣火符文柱 (Holy Flame Rune Pillar — v2 Octagonal Gothic Basalt)

v2 Hard Spec Compliance (07-monster-modeling-spec.md §5 & 08-modeling-and-vfx-pipeline.md):
  1. Tall slender 1:6.9 heroic Gothic silhouette (66u / 4.125 blocks tall, 46% leg ratio!)
  2. Sharp inverted-triangle V-taper: 10u narrow waist -> 16u chest (18u V-prow) -> 32u triple pauldrons
  3. Pointed Armet / Frog-mouth helmet with twin narrow fiery eye slits (ZERO blocky pixel face!)
  4. Continuous 15-segment slender shattered double-ring antique-gold halo with radial thorns
  5. Sculpted forward-angled V-beveled cuirass with deeply recessed black-flame sternum fissure
  6. 92u (5.75-block!) 3-segment arched winged iron frame + 26 multi-angle 3D staggered layered feathers
  7. 5-segment curved asymmetrical dark-crimson-to-charcoal tattered cloak + asymmetric shoulder shawl
  8. 60u (3.75-block!) slender tapering black-flame greatsword with arched barbed Gothic quillons
  9. 30u V-angled 3D sculpted Gothic kite shield with extruded gold winged-cross relief
 10. Clean 70/20/10 palette driven by Colab Blender Cycles GPU AO + Keylight baking (ZERO random noise!)
 11. Full MC 26.1.2 / NeoForge 26.1.2 Java + RpgEmissiveLayer + NeoForge hot-reload Animation JSONs!
"""

from __future__ import annotations

import argparse
import math
import os
import sys
from typing import List, Optional, Tuple

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from mc_model_kit import MCModel, render_model_view
from tex_painter_v2 import make_v2_face_painter


WORKSPACE_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT_DIR = os.path.join(WORKSPACE_ROOT, "assets", "models", "boss_alkas")
BAKE_DIR = os.path.join(OUT_DIR, "blender_bakes")


# =============================================================================
# BOSS 1 v2: 烬羽领主 · 阿尔卡斯 (Tall 1:6.9 Slender V-Taper Gothic Fallen Paladin)
# =============================================================================

def build_boss_alkas_v2() -> MCModel:
    # UV space 256x256 -> 512x512 PNG (32px/block crisp pixel art!)
    m = MCModel("boss_alkas", uv_w=256, uv_h=256, tex_scale=2)
    root = m.root

    # -------------------------------------------------------------------------
    # 1. PELVIS & LONG SLENDER ARMORED LEGS (y = 0..31 -> 47% of 66u height!)
    # -------------------------------------------------------------------------
    pelvis = root.add_bone("pelvis", origin=(0, 30, 0), color_idx=1)
    # Narrow sculpted hips (10u waist width!)
    pelvis.add_cube("hips_core", (-5, 28, -3), (5, 32, 3), material="dark_under", color_idx=1)
    pelvis.add_cube("waist_girdle", (-5.5, 30, -3.5), (5.5, 32, 3.5), material="obsidian_steel", style={"gold_lip": "top"}, color_idx=0)
    # Sleek pointed Gothic antique-gold waist clasp + tiny recessed ember slit
    pelvis.add_cube("belt_clasp", (-1.5, 28.5, -4.5), (1.5, 32.5, -3.5), material="antique_gold", color_idx=2)
    pelvis.add_cube("belt_ember", (-0.5, 29.5, -5.0), (0.5, 31.5, -4.0), material="ember_crystal", color_idx=4)
    # Rear angled waist armor skirt
    pelvis.add_cube("rear_fauld", (-5, 23, 3), (5, 30, 4), material="obsidian_steel", style={"seams": 2}, rot=(-12, 0, 0), pivot=(0, 30, 3.5), color_idx=0)

    # Slender Asymmetric Sculpted Front War-Tabard (gracefully clear of legs)
    tab_u = pelvis.add_bone("front_tabard_upper", origin=(0, 29, -4), rotation=(8, 0, 0), color_idx=5)
    tab_u.add_cube("tabard_top", (-3, 19, -4.5), (3, 29, -3.5), material="cape_v2", style={"heraldry": True, "char": 0.15, "cape_role": "tabard", "double_sided": True}, color_idx=5)
    tab_l = tab_u.add_bone("front_tabard_lower", origin=(0, 19, -4), rotation=(5, 0, 0), color_idx=5)
    tab_l.add_cube("tabard_bot", (-2.5, 8, -4.5), (2.5, 19, -3.5), material="cape_v2", style={"tattered": True, "asym": 0.45, "char": 0.85, "cape_role": "tabard", "double_sided": True}, color_idx=5)

    # Dual-Layer Hinged Angled Gothic Thigh Tassets (narrow at waist -> flaring cleanly over hips!)
    for side, sgn in (("right", +1), ("left", -1)):
        tas = pelvis.add_bone(f"{side}_tasset", origin=(5.5 * sgn, 30, 0), rotation=(0, -6 * sgn, -16 * sgn), color_idx=0)
        x0, x1 = (5.5, 6.5) if sgn > 0 else (-6.5, -5.5)
        tas.add_cube(f"{side}_tasset_upper", (x0, 22, -3.5), (x1, 30, 3.5), material="obsidian_steel", style={"seams": 2}, color_idx=0)
        lx0, lx1 = (6.0, 7.0) if sgn > 0 else (-7.0, -6.0)
        tas.add_cube(f"{side}_tasset_lower", (lx0, 16, -3), (lx1, 23, 3), material="obsidian_steel", style={"gold_lip": "bot"}, rot=(0, 0, -6 * sgn), pivot=(6.5 * sgn, 23, 0), color_idx=0)

    # Long Slender Gothic Legs (Commanding A-stance! +rot_z splays right leg OUTWARD to +X!)
    def add_v2_leg(side: str, sgn: int):
        hip_x = 4.2 * sgn
        leg = pelvis.add_bone(f"{side}_leg", origin=(hip_x, 29, 0), rotation=(0, -9 * sgn, 5.5 * sgn), color_idx=1)
        # Slender armored thigh cuisse (4x13x5)
        tx0, tx1 = (2.2, 6.2) if sgn > 0 else (-6.2, -2.2)
        leg.add_cube(f"{side}_thigh", (tx0, 16, -2.5), (tx1, 29, 2.5), material="dark_under", style={"seams": 2}, color_idx=1)
        # Sculpted angled outer thigh plate
        ox0, ox1 = (5.7, 6.7) if sgn > 0 else (-6.7, -5.7)
        leg.add_cube(f"{side}_cuisse_plate", (ox0, 18, -2), (ox1, 27, 2), material="obsidian_steel", rot=(0, 0, -5 * sgn), pivot=(6.2 * sgn, 27, 0), color_idx=0)
        # Front thigh beveled armor plate
        fx0, fx1 = (2.7, 5.7) if sgn > 0 else (-5.7, -2.7)
        leg.add_cube(f"{side}_thigh_front", (fx0, 18, -3.5), (fx1, 27, -2.5), material="obsidian_steel", color_idx=0)

        # Articulated Knee & Flared Gothic Sabaton Greave (compensates hip splay so soles sit flat on stone!)
        shin = leg.add_bone(f"{side}_shin", origin=(hip_x, 16, 0), rotation=(0, 0, -5.5 * sgn), color_idx=0)
        # Pointed Gothic diamond knee poleyn (tilted forward!)
        shin.add_cube(f"{side}_knee_cop", (tx0, 14, -4), (tx1, 18, -2), material="obsidian_steel", rot=(-14, 0, 0), pivot=(hip_x, 16, -3), color_idx=0)
        kx0, kx1 = (3.7, 4.7) if sgn > 0 else (-4.7, -3.7)
        shin.add_cube(f"{side}_knee_ridge", (kx0, 14.5, -5), (kx1, 18.5, -4), material="antique_gold", rot=(-16, 0, 0), pivot=(hip_x, 16.5, -4.5), color_idx=2)

        # Upper narrow calf (4x7x4 -> slim ankle/calf contrast!)
        shin.add_cube(f"{side}_calf_upper", (tx0, 9, -2), (tx1, 16, 2), material="dark_under", color_idx=1)
        # Flared Gothic Lower Greave Bell (5x8x5 expanding cleanly toward sabaton!)
        gx0, gx1 = (1.7, 6.7) if sgn > 0 else (-6.7, -1.7)
        shin.add_cube(f"{side}_greave_bell", (gx0, 2, -2.5), (gx1, 10, 2.5), material="obsidian_steel", style={"seams": 2}, color_idx=0)
        # Sleek angled front shin-keel prow
        shin.add_cube(f"{side}_shin_keel", (kx0 - 0.5, 3, -3.8), (kx1 + 0.5, 14, -2.8), material="obsidian_steel", style={"gold_lip": "top"}, rot=(-6, 0, 0), pivot=(hip_x, 8.5, -3.3), color_idx=0)
        # Outer ankle wing-spur fin
        ax0, ax1 = (6.5, 7.5) if sgn > 0 else (-7.5, -6.5)
        shin.add_cube(f"{side}_ankle_fin", (ax0, 3, -1), (ax1, 8, 2), material="antique_gold", rot=(0, 0, -18 * sgn), pivot=(6.7 * sgn, 4, 0.5), color_idx=2)

        # Pointed Gothic Armored Sabaton Boot + Swept Toe Prow
        shin.add_cube(f"{side}_boot_sole", (gx0, 0, -4.5), (gx1, 2, 3.5), material="obsidian_steel", color_idx=0)
        px0, px1 = (2.7, 5.7) if sgn > 0 else (-5.7, -2.7)
        shin.add_cube(f"{side}_boot_prow", (px0, 0, -7.5), (px1, 2, -4.5), material="obsidian_steel", rot=(7, 0, 0), pivot=(hip_x, 0.5, -4.5), color_idx=0)
        shin.add_cube(f"{side}_boot_tip", (kx0, 0.5, -9.0), (kx1, 1.5, -7.0), material="antique_gold", rot=(12, 0, 0), pivot=(hip_x, 1.0, -7.5), color_idx=2)

    add_v2_leg("right", +1)
    add_v2_leg("left", -1)

    # -------------------------------------------------------------------------
    # 2. SLENDER V-TAPER TORSO & SCULPTED 3D V-BEVELED CUIRASS (y = 32..51)
    # -------------------------------------------------------------------------
    torso = pelvis.add_bone("torso", origin=(0, 32, 0), color_idx=0)

    # Narrow 10u Armored Waist & Fluted Ribcage (strict 10u narrow waist!)
    torso.add_cube("waist_core", (-5, 32, -3.5), (5, 38, 3.5), material="dark_under", style={"seams": 3}, color_idx=1)
    # Tucked side waist rib-plates preserving strict 10u narrow waist V-taper
    for side, sgn in (("r", +1), ("l", -1)):
        rx0, rx1 = (3.2, 5.2) if sgn > 0 else (-5.2, -3.2)
        torso.add_cube(f"rib_flank_{side}", (rx0, 33, -3.5), (rx1, 39, 2.5), material="obsidian_steel", style={"part_role": "cuirass"}, rot=(0, 20 * sgn, -10 * sgn), pivot=(4.2 * sgn, 36, -0.5), color_idx=0)
        # 3-tier stepped Gothic rib/plackart chevron lames tapering cleanly from chest into 10u waist
        p1x0, p1x1 = (1.0, 6.0) if sgn > 0 else (-6.0, -1.0)
        torso.add_cube(f"plackart_{side}1", (p1x0, 36.4, -5.7), (p1x1, 38.4, -4.7), material="obsidian_steel", style={"part_role": "cuirass"}, rot=(-8, -22 * sgn, -10 * sgn), pivot=(1.0 * sgn, 37.4, -5.2), color_idx=0)
        p2x0, p2x1 = (0.8, 4.8) if sgn > 0 else (-4.8, -0.8)
        torso.add_cube(f"plackart_{side}2", (p2x0, 34.4, -5.2), (p2x1, 36.4, -4.2), material="obsidian_steel", style={"part_role": "cuirass"}, rot=(-5, -20 * sgn, -10 * sgn), pivot=(0.8 * sgn, 35.4, -4.7), color_idx=0)
        p3x0, p3x1 = (0.6, 4.6) if sgn > 0 else (-4.6, -0.6)
        torso.add_cube(f"plackart_{side}3", (p3x0, 32.4, -4.7), (p3x1, 34.4, -3.7), material="obsidian_steel", style={"part_role": "cuirass"}, rot=(-2, -16 * sgn, -8 * sgn), pivot=(0.6 * sgn, 33.4, -4.2), color_idx=0)

    # Broad Upper Thoracic Core (16u chest widening smoothly from 10u waist!)
    torso.add_cube("chest_core", (-8, 38, -4), (8, 50, 4), material="obsidian_steel", style={"seams": 1, "part_role": "cuirass"}, color_idx=0)
    # Upper Clavicle Armor Bridge
    torso.add_cube("clavicle_yoke", (-8.5, 48.5, -4.5), (8.5, 50.5, 4.5), material="obsidian_steel", style={"gold_lip": "top", "part_role": "cuirass"}, color_idx=0)

    # *** TRUE 3D CONVEX V-BEVELED GOTHIC BREASTPLATE + 3D BLACK-IRON RELIQUARY FRAME ***
    torso.add_cube("sternum_fissure_core", (-2.5, 40, -5.8), (2.5, 47, -4.8), material="sternum_fissure", color_idx=4)
    torso.add_cube(
        "pectoral_right", (1.2, 38, -6.8), (8.2, 49, -4.8),
        material="obsidian_steel", style={"seams": 2, "part_role": "cuirass"},
        rot=(-7, -22, -6), pivot=(1.2, 43.5, -6.5), color_idx=0,
    )
    torso.add_cube(
        "pectoral_left", (-8.2, 38, -6.8), (-1.2, 49, -4.8),
        material="obsidian_steel", style={"seams": 2, "part_role": "cuirass"},
        rot=(-7, 22, 6), pivot=(-1.2, 43.5, -6.5), color_idx=0,
    )
    # Sculpted flush Gothic pectoral collar & lower edge bevel ribs (sharing exact pectoral pivot & angle)
    torso.add_cube(
        "pectoral_rib_r", (1.6, 47.2, -7.2), (7.6, 48.2, -6.2),
        material="obsidian_steel", inflate=-0.15, style={"part_role": "cuirass", "gold_lip": "top"},
        rot=(-7, -22, -6), pivot=(1.2, 43.5, -6.5), color_idx=0,
    )
    torso.add_cube(
        "pectoral_rib_l", (-7.6, 47.2, -7.2), (-1.6, 48.2, -6.2),
        material="obsidian_steel", inflate=-0.15, style={"part_role": "cuirass", "gold_lip": "top"},
        rot=(-7, 22, 6), pivot=(-1.2, 43.5, -6.5), color_idx=0,
    )
    torso.add_cube(
        "pectoral_rim_r", (1.5, 38.5, -7.1), (7.5, 39.5, -6.1),
        material="obsidian_steel", inflate=-0.18, style={"part_role": "reliquary_frame"},
        rot=(-7, -22, -6), pivot=(1.2, 43.5, -6.5), color_idx=0,
    )
    torso.add_cube(
        "pectoral_rim_l", (-7.5, 38.5, -7.1), (-1.5, 39.5, -6.1),
        material="obsidian_steel", inflate=-0.18, style={"part_role": "reliquary_frame"},
        rot=(-7, 22, 6), pivot=(-1.2, 43.5, -6.5), color_idx=0,
    )
    # Twin vertical black-iron reliquary bezel pillars & slender gothic iron cage crossbars over the sternum cleft
    torso.add_cube(
        "reliquary_rail_r", (1.0, 39.5, -6.7), (2.0, 47.5, -5.7),
        material="obsidian_steel", inflate=-0.12, style={"part_role": "reliquary_frame", "bevel": True},
        rot=(-7, -14, -3), pivot=(1.2, 43.5, -6.2), color_idx=0,
    )
    torso.add_cube(
        "reliquary_rail_l", (-2.0, 39.5, -6.7), (-1.0, 47.5, -5.7),
        material="obsidian_steel", inflate=-0.12, style={"part_role": "reliquary_frame", "bevel": True},
        rot=(-7, 14, 3), pivot=(-1.2, 43.5, -6.2), color_idx=0,
    )
    torso.add_cube(
        "reliquary_bar_upper", (-1.5, 44.8, -6.4), (1.5, 45.8, -5.4),
        material="obsidian_steel", inflate=-0.24, style={"part_role": "reliquary_frame"},
        rot=(-7, 0, 0), pivot=(0, 45.3, -5.9), color_idx=0,
    )
    torso.add_cube(
        "reliquary_bar_lower", (-1.5, 41.2, -6.4), (1.5, 42.2, -5.4),
        material="obsidian_steel", inflate=-0.24, style={"part_role": "reliquary_frame"},
        rot=(-7, 0, 0), pivot=(0, 41.7, -5.9), color_idx=0,
    )
    # Black-iron + restrained antique-gold reliquary keystone & chiseled V-keel finial
    torso.add_cube("sternum_collar_iron", (-3.0, 47.5, -6.3), (3.0, 49.5, -5.3), material="obsidian_steel", style={"part_role": "reliquary_frame", "gold_lip": "top"}, rot=(8, 0, 0), pivot=(0, 48.5, -5.8), color_idx=0)
    torso.add_cube("sternum_collar_gold", (-1.5, 47.2, -6.7), (1.5, 49.2, -5.7), material="antique_gold", inflate=-0.08, rot=(6, 0, 0), pivot=(0, 48.2, -6.2), color_idx=2)
    torso.add_cube("sternum_keel_iron", (-1.5, 34.5, -5.9), (1.5, 40.5, -4.9), material="obsidian_steel", style={"part_role": "reliquary_frame"}, rot=(-10, 0, 0), pivot=(0, 37.5, -5.4), color_idx=0)
    torso.add_cube("sternum_keel_gold", (-0.5, 34.0, -6.4), (0.5, 40.0, -5.4), material="antique_gold", inflate=-0.06, rot=(-10, 0, 0), pivot=(0, 37.0, -5.9), color_idx=2)

    # Dorsal Spine Armor Keel (sleek back ridge framing the wings)
    torso.add_cube("spine_keel", (-2, 34, 4), (2, 49, 6), material="obsidian_steel", style={"seams": 4}, color_idx=0)

    # High Swept Gothic Cathedral Gorget & Flared High Collar
    torso.add_cube("gorget_front", (-3.5, 49, -6), (3.5, 52, -4), material="obsidian_steel", style={"gold_lip": "top"}, rot=(-14, 0, 0), pivot=(0, 49.5, -5), color_idx=0)
    torso.add_cube("gorget_back", (-5, 50, 3.5), (5, 55, 4.5), material="obsidian_steel", style={"gold_lip": "top"}, rot=(18, 0, 0), pivot=(0, 50, 4), color_idx=0)
    torso.add_cube("gorget_r", (4, 50, -3), (5, 54, 4), material="obsidian_steel", style={"gold_lip": "top"}, rot=(0, 0, -18), pivot=(4.5, 50, 0.5), color_idx=0)
    torso.add_cube("gorget_l", (-5, 50, -3), (-4, 54, 4), material="obsidian_steel", style={"gold_lip": "top"}, rot=(0, 0, 18), pivot=(-4.5, 50, 0.5), color_idx=0)

    # -------------------------------------------------------------------------
    # 3. 3D MULTI-LAYERED TATTERED GOTHIC CLOAK (Main 5-Seg Spine + Stepped Hem + Flaring Side Ribbons)
    # (-rot_x billows cloak cleanly BACKWARD +Z; side drapes parented to cape_1 -> ZERO interpenetration!)
    # -------------------------------------------------------------------------
    c1 = torso.add_bone("cape_1", origin=(0, 49, 5), rotation=(-12, 0, 0), color_idx=5)
    c1.add_cube("cape_clasp_gold", (-3.5, 47.5, 5.6), (3.5, 49.5, 6.6), material="antique_gold", inflate=-0.15, style={"gold_role": "cuff_band"}, color_idx=2)
    c1.add_cube("cape_seg1", (-5.5, 40, 5.0), (5.5, 49, 6.0), material="cape_v2", style={"heraldry": True, "char": 0.05, "cape_role": "main", "double_sided": True}, color_idx=5)
    c2 = c1.add_bone("cape_2", origin=(0, 40, 5.0), rotation=(-6, 0, 0), color_idx=5)
    c2.add_cube("cape_seg2", (-6.5, 31, 5.0), (6.5, 40, 6.0), material="cape_v2", style={"char": 0.22, "cape_role": "main", "double_sided": True}, color_idx=5)
    c3 = c2.add_bone("cape_3", origin=(0, 31, 5.0), rotation=(-5, 0, 0), color_idx=5)
    c3.add_cube("cape_seg3", (-7.5, 22, 5.0), (7.5, 31, 6.0), material="cape_v2", style={"char": 0.45, "cape_role": "main", "double_sided": True}, color_idx=5)
    c4 = c3.add_bone("cape_4", origin=(0, 22, 5.0), rotation=(-4, 0, 0), color_idx=5)
    c4.add_cube("cape_seg4", (-8.5, 13, 5.0), (8.5, 22, 6.0), material="cape_v2", style={"char": 0.72, "cape_role": "main", "double_sided": True}, color_idx=5)
    c5 = c4.add_bone("cape_5", origin=(0, 13, 5.0), rotation=(3, 0, 0), color_idx=5)
    # 3-piece asymmetric stepped gothic tattered hem (real 3D stepped torn silhouette + subtle concave curve)
    c5.add_cube("cape_seg5", (-4.5, 3, 5.0), (4.5, 13, 6.0), material="cape_v2", style={"tattered": True, "asym": 0.35, "char": 1.0, "cape_role": "main", "double_sided": True}, color_idx=5)
    c5.add_cube("cape_hem_r", (4.5, 6, 5.0), (9.5, 13, 6.0), material="cape_v2", style={"tattered": True, "asym": 0.55, "char": 1.0, "cape_role": "main", "double_sided": True}, rot=(-4, 16, 6), pivot=(4.5, 13, 5.5), color_idx=5)
    c5.add_cube("cape_hem_l", (-9.5, 4, 5.0), (-4.5, 13, 6.0), material="cape_v2", style={"tattered": True, "asym": -0.60, "char": 1.0, "cape_role": "main", "double_sided": True}, rot=(-5, -16, -7), pivot=(-4.5, 13, 5.5), color_idx=5)

    # Independent Left & Right Outward-Flaring Tattered Side Ribbons (strictly outside main cloak, zero clipping!)
    flank_r1 = c1.add_bone("cape_flank_r_1", origin=(5.7, 46.0, 5.6), rotation=(-7, 24, 12), color_idx=5)
    flank_r1.add_cube("flank_r_seg1", (5.7, 32.0, 5.1), (8.7, 46.0, 6.1), material="cape_v2", style={"char": 0.30, "cape_role": "flank", "double_sided": True}, color_idx=5)
    flank_r2 = flank_r1.add_bone("cape_flank_r_2", origin=(7.2, 32.0, 5.6), rotation=(-6, 6, 4), color_idx=5)
    flank_r2.add_cube("flank_r_seg2", (5.7, 20.0, 5.1), (8.7, 32.0, 6.1), material="cape_v2", style={"tattered": True, "asym": 0.65, "char": 0.92, "cape_role": "flank", "double_sided": True}, color_idx=5)

    flank_l1 = c1.add_bone("cape_flank_l_1", origin=(-5.7, 46.5, 5.7), rotation=(-7, -24, -12), color_idx=5)
    flank_l1.add_cube("flank_l_seg1", (-9.7, 31.5, 5.2), (-5.7, 46.5, 6.2), material="cape_v2", style={"char": 0.25, "cape_role": "flank", "double_sided": True}, color_idx=5)
    flank_l2 = flank_l1.add_bone("cape_flank_l_2", origin=(-7.7, 31.5, 5.7), rotation=(-6, -6, -5), color_idx=5)
    flank_l2.add_cube("flank_l_seg2", (-9.7, 16.5, 5.2), (-5.7, 31.5, 6.2), material="cape_v2", style={"tattered": True, "asym": -0.75, "char": 0.95, "cape_role": "flank", "double_sided": True}, color_idx=5)

    # Asymmetric Upper-Left Layered Shoulder Capelet (drapes cleanly outside center cathedral cross, z >= 6.4!)
    mantle_l = c1.add_bone("cape_mantle_l", origin=(-5.8, 48.5, 6.5), rotation=(-5, 0, -10), color_idx=5)
    mantle_l.add_cube("mantle_l_drape", (-10.0, 40.5, 6.4), (-4.0, 48.5, 7.4), material="cape_v2", style={"tattered": True, "asym": -0.55, "char": 0.45, "cape_role": "flank", "double_sided": True}, color_idx=5)

    # -------------------------------------------------------------------------
    # 4. HEAD: SLEEK POINTED ARMET / FROG-MOUTH HELM + THORN CROWN + 3-SEG HORNS + CONTINUOUS BROKEN DOUBLE-RING HALO
    # -------------------------------------------------------------------------
    head = torso.add_bone("head", origin=(0, 51, 0), color_idx=3)
    head.add_cube("neck", (-2.5, 49, -2.5), (2.5, 52, 2.5), material="dark_under", color_idx=3)

    # Narrow elongated Gothic Armet cranium (7x8x8 — razor glowing eye slits at y=55.5..57.5!)
    head.add_cube("armet_skull", (-3.5, 51.5, -3.5), (3.5, 59.5, 4.5), material="armet_visor", color_idx=3)

    # Sculpted CONVEX V-Beaked Frog-Mouth Lower Visor (sits cleanly at y=51.5..55.5 BELOW the eye slits!)
    head.add_cube(
        "visor_beak_r", (0.0, 51.5, -5.8), (4.0, 55.5, -4.8),
        material="obsidian_steel", rot=(-10, -32, 0), pivot=(0.0, 53.5, -5.8), color_idx=3,
    )
    head.add_cube(
        "visor_beak_l", (-4.0, 51.5, -5.8), (0.0, 55.5, -4.8),
        material="obsidian_steel", rot=(-10, 32, 0), pivot=(0.0, 53.5, -5.8), color_idx=3,
    )
    # Sharp antique-gold central prow keel down the V-beak ridge
    head.add_cube("visor_beak_keel", (-0.5, 51.5, -6.2), (0.5, 55.5, -5.2), material="antique_gold", rot=(-10, 0, 0), pivot=(0.0, 53.5, -5.7), color_idx=2)
    # Sharp Forward-Swept Gothic Brow Hood casting lethal shadow right above the twin fiery eye slits!
    head.add_cube("armet_brow", (-3.5, 57.5, -5.5), (3.5, 59.5, -3.5), material="obsidian_steel", style={"gold_lip": "top"}, rot=(-14, 0, 0), pivot=(0, 58.5, -3.5), color_idx=3)
    # Sleek Dorsal Helm Fin sweeping backward
    head.add_cube("helm_crest_fin", (-0.5, 59.5, -3), (0.5, 61.5, 5), material="antique_gold", color_idx=2)

    # Sculpted Segmented Tapering Gothic Thorn Crown (5 radially fanned 3-tier razor spires, 8~14 deg outward splay!)
    head.add_cube("crown_band_front", (-3.5, 58.6, -4.4), (3.5, 59.6, -3.4), material="antique_gold", inflate=-0.08, style={"gold_role": "crown_thorn"}, rot=(-6, 0, 0), pivot=(0, 59.1, -3.9), color_idx=2)
    head.add_cube("crown_band_r", (3.1, 58.5, -3.6), (4.1, 59.5, 3.4), material="antique_gold", inflate=-0.06, style={"gold_role": "crown_thorn"}, color_idx=2)
    head.add_cube("crown_band_l", (-4.1, 58.5, -3.6), (-3.1, 59.5, 3.4), material="antique_gold", inflate=-0.06, style={"gold_role": "crown_thorn"}, color_idx=2)
    head.add_cube("crown_band_back", (-3.5, 58.5, 3.4), (3.5, 59.5, 4.4), material="obsidian_steel", style={"gold_lip": "top"}, color_idx=0)
    head.add_cube("crown_jewel_base", (-1.0, 58.5, -4.9), (1.0, 60.5, -3.9), material="obsidian_steel", inflate=-0.18, style={"part_role": "reliquary_frame"}, rot=(-8, 0, 0), pivot=(0, 59.5, -4.4), color_idx=0)

    # 5 Staggered Gothic Crown Spires: recessed beveled base (2xHx1) -> slender mid (1xHx1) -> razor needle point (1xHx1)
    crown_spire_specs = [
        # (name, cx, cz, rx, rz, base_h, mid_h, tip_h)  note: -rz tilts +X outward; +rz tilts -X outward
        ("crown_spire_c",   0.0, -4.3, -11.0,   0.0, 2, 3, 3),  # Sovereign center peak (~66.4u)
        ("crown_spire_l1", -2.0, -4.0,  -9.0,  +9.5, 2, 2, 3),  # Asymmetric taller inner-left thorn (+9.5 deg)
        ("crown_spire_r1", +2.0, -4.0,  -9.0,  -9.0, 2, 2, 2),  # Inner-right thorn (-9.0 deg)
        ("crown_spire_l2", -3.6, -2.7,  -4.0, +13.5, 2, 2, 2),  # Outer-left thorn (+13.5 deg, clear of left horn)
        ("crown_spire_r2", +3.6, -2.7,  -4.0, -13.0, 1, 2, 2),  # Outer-right thorn (-13.0 deg, asymmetric gothic arc)
    ]
    for sname, cx, cz, srx, srz, bh, mh, th in crown_spire_specs:
        sb = head.add_bone(sname, origin=(cx, 59.1, cz), rotation=(srx, 0.0, srz), color_idx=2)
        sb.add_cube(
            f"{sname}_base",
            (cx - 1.0, 58.6, cz - 0.5),
            (cx + 1.0, 58.6 + bh, cz + 0.5),
            material="antique_gold", inflate=-0.14, style={"gold_role": "crown_thorn"}, color_idx=2,
        )
        y_mid = 58.6 + bh - 0.45
        sb.add_cube(
            f"{sname}_mid",
            (cx - 0.5, y_mid, cz - 0.5),
            (cx + 0.5, y_mid + mh, cz + 0.5),
            material="antique_gold", inflate=-0.18, style={"gold_role": "crown_thorn"}, color_idx=2,
        )
        y_tip = y_mid + mh - 0.55
        sb.add_cube(
            f"{sname}_tip",
            (cx - 0.5, y_tip, cz - 0.5),
            (cx + 0.5, y_tip + th, cz + 0.5),
            material="antique_gold", inflate=-0.29, style={"gold_role": "crown_thorn"}, color_idx=2,
        )

    # 3-Segment Smoothly Swept Curved Obsidian Horns (sweeping outward -> upward -> gracefully back!)
    for side, sgn in (("right", +1), ("left", -1)):
        h1 = head.add_bone(f"{side}_horn_1", origin=(3.5 * sgn, 58, -0.5), rotation=(12, -16 * sgn, -46 * sgn), color_idx=4)
        hx0, hx1 = (3.0, 5.0) if sgn > 0 else (-5.0, -3.0)
        h1.add_cube(f"{side}_horn_s1", (hx0, 57, -1.5), (hx1, 62, 0.5), material="horn_v2", color_idx=4)
        h2 = h1.add_bone(f"{side}_horn_2", origin=(4.0 * sgn, 62, -0.5), rotation=(22, -8 * sgn, 24 * sgn), color_idx=4)
        h2.add_cube(f"{side}_horn_s2", (hx0, 61.5, -1.5), (hx1, 66.5, 0.5), material="horn_v2", color_idx=4)
        h3 = h2.add_bone(f"{side}_horn_3", origin=(4.0 * sgn, 66.5, -0.5), rotation=(26, 0, 22 * sgn), color_idx=4)
        tx0, tx1 = (3.5, 4.5) if sgn > 0 else (-4.5, -3.5)
        h3.add_cube(f"{side}_horn_s3", (tx0, 66.0, -1.0), (tx1, 71.0, 0.0), material="horn_v2", style={"tip_glow": True}, color_idx=4)

    # *** CONTINUOUS 15-SEGMENT SLENDER SHATTERED DOUBLE-RING HALO (NO clunky floating cubes!) ***
    halo = head.add_bone("halo", origin=(0, 59.5, 7.5), rotation=(10, 0, 0), color_idx=4)
    inner_r = 9.0
    # 12 tightly-joined slender curved arc segments (1x3x1 tangent chords!) with deliberate break at 115..165 deg
    inner_angles = [0, 24, 48, 72, 96, 174, 198, 222, 246, 270, 294, 318, 342]
    for idx_a, ang_deg in enumerate(inner_angles):
        rad = math.radians(ang_deg)
        px = inner_r * math.cos(rad)
        py = 59.5 + inner_r * math.sin(rad)
        # Tangent to circle: a vertical cube (1x4x1) rotated by ang_deg around Z stays strictly tangent!
        halo.add_cube(
            f"halo_arc_{idx_a}",
            (px - 0.5, py - 2.0, 7.0),
            (px + 0.5, py + 2.0, 8.0),
            material="halo_v2",
            rot=(0, 0, ang_deg),
            pivot=(px, py, 7.5),
            color_idx=4,
        )
    # Outer fractured concentric broken arc + 4 slender gothic sun-thorn spikes!
    outer_r = 11.4
    for idx_o, ang_deg in enumerate((18, 42, 66, 228, 252)):
        rad = math.radians(ang_deg)
        px = outer_r * math.cos(rad)
        py = 59.5 + outer_r * math.sin(rad)
        halo.add_cube(
            f"halo_outer_{idx_o}",
            (px - 0.5, py - 2.0, 7.2),
            (px + 0.5, py + 2.0, 8.2),
            material="antique_gold",
            rot=(0, 0, ang_deg),
            pivot=(px, py, 7.7),
            color_idx=2,
        )
    for idx_t, ang_deg in enumerate((30, 84, 210, 306)):
        rad = math.radians(ang_deg)
        px = (inner_r + 1.8) * math.cos(rad)
        py = 59.5 + (inner_r + 1.8) * math.sin(rad)
        # Radial outward spike (vertical cube rotated by ang_deg - 90 points strictly radially outward!)
        halo.add_cube(
            f"halo_thorn_{idx_t}",
            (px - 0.5, py - 1.5, 7.1),
            (px + 0.5, py + 1.5, 8.1),
            material="antique_gold",
            rot=(0, 0, ang_deg - 90.0),
            pivot=(px, py, 7.6),
            color_idx=2,
        )

    # -------------------------------------------------------------------------
    # 5. TRIPLE-LAYER ANGLED GOTHIC PAULDRONS (32u SPAN!) + ARTICULATED ARMS
    # -------------------------------------------------------------------------
    def add_triple_pauldron(arm_bone, side: str, sgn: int):
        # 3 distinct overlapping angled lamellar tiers flaring outward & upward to +/-16u (32u total width!)
        # Tier 1: High Gothic inner collar-shoulder guard (-14 deg Z)
        a0, a1 = (7.5, 13.5) if sgn > 0 else (-13.5, -7.5)
        arm_bone.add_cube(
            f"{side}_pauldron_t1", (a0, 46.5, -4.5), (a1, 49.5, 4.5),
            material="obsidian_steel", style={"gold_lip": "top"},
            rot=(0, 0, -14 * sgn), pivot=(8.0 * sgn, 48.0, 0), color_idx=0,
        )
        # Tier 2: Broad swept main Gothic shoulder shell (-26 deg Z) + antique-gold upward wing ridge
        b0, b1 = (9.5, 16.5) if sgn > 0 else (-16.5, -9.5)
        arm_bone.add_cube(
            f"{side}_pauldron_t2", (b0, 43.0, -5.0), (b1, 47.0, 5.0),
            material="obsidian_steel",
            rot=(0, 0, -26 * sgn), pivot=(10.0 * sgn, 46.0, 0), color_idx=0,
        )
        # Sleek gold shoulder ridge fin sweeping upward
        g0, g1 = (11.5, 16.5) if sgn > 0 else (-16.5, -11.5)
        arm_bone.add_cube(
            f"{side}_pauldron_fin", (g0, 47.0, -1.0), (g1, 50.0, 1.0),
            material="antique_gold",
            rot=(0, 0, -32 * sgn), pivot=(12.0 * sgn, 47.0, 0), color_idx=2,
        )
        # Tier 3: Lower overhanging lamellar armor skirt (-40 deg Z) draping cleanly over upper arm
        c0, c1 = (11.5, 16.5) if sgn > 0 else (-16.5, -11.5)
        arm_bone.add_cube(
            f"{side}_pauldron_t3", (c0, 39.0, -4.0), (c1, 43.0, 4.0),
            material="obsidian_steel", style={"gold_lip": "bot"},
            rot=(0, 0, -40 * sgn), pivot=(12.0 * sgn, 42.5, 0), color_idx=0,
        )

    def add_v2_forearm_armor(fore_bone, pfx: str, sgn: int):
        """Sculpted Gothic Elbow Couter + Segmented Tapered Vambrace + Gold Cuff Bands + Articulated Gauntlet."""
        cx = 11.5 * sgn
        # Slim under-sleeve core so outer Gothic plates read with crisp 3D relief
        fore_bone.add_cube(f"{pfx}_forearm_core", (cx - 2.0, 25.5, -2.0), (cx + 2.0, 35.5, 2.0), material="dark_under", style={"seams": 2}, color_idx=1)

        # 2-Piece Pointed Gothic Elbow Couter (Cup + Swept Outer Wing Fin + Gold Spine Ridge)
        fore_bone.add_cube(
            f"{pfx}_couter_shell", (cx - 2.0, 33.5, 1.5), (cx + 2.0, 37.5, 3.5),
            material="obsidian_steel", style={"part_role": "couter", "gold_lip": "top"},
            rot=(22, 0, -8 * sgn), pivot=(cx, 35.5, 2.2), color_idx=0,
        )
        fx0, fx1 = (cx + 1.5, cx + 2.5) if sgn > 0 else (cx - 2.5, cx - 1.5)
        fore_bone.add_cube(
            f"{pfx}_couter_fin", (fx0, 32.5, 0.5), (fx1, 37.5, 3.5),
            material="obsidian_steel", style={"part_role": "couter", "gold_lip": "top"},
            rot=(26, -16 * sgn, -16 * sgn), pivot=(cx + 2.0 * sgn, 35.5, 2.0), color_idx=0,
        )
        fore_bone.add_cube(
            f"{pfx}_couter_ridge", (cx - 0.5, 33.5, 3.2), (cx + 0.5, 37.5, 4.2),
            material="antique_gold", inflate=-0.12, style={"gold_role": "cuff_band"},
            rot=(22, 0, -8 * sgn), pivot=(cx, 35.5, 2.2), color_idx=2,
        )

        # Segmented Tapered Vambrace (Upper broad plate -> Lower tapered wrist plate + Outer Blade Flange)
        fore_bone.add_cube(
            f"{pfx}_vambrace_upper", (cx - 2.5, 30.5, -2.5), (cx + 2.5, 35.5, 2.5),
            material="obsidian_steel", style={"part_role": "vambrace", "seams": 1}, color_idx=0,
        )
        fore_bone.add_cube(
            f"{pfx}_vambrace_lower", (cx - 2.0, 26.0, -2.0), (cx + 2.0, 31.0, 2.0),
            material="obsidian_steel", inflate=0.22, style={"part_role": "vambrace", "seams": 1}, color_idx=0,
        )
        flx0, flx1 = (cx + 2.0, cx + 3.0) if sgn > 0 else (cx - 3.0, cx - 2.0)
        fore_bone.add_cube(
            f"{pfx}_vambrace_flange", (flx0, 26.5, -1.0), (flx1, 34.5, 1.0),
            material="obsidian_steel", inflate=-0.08, style={"part_role": "vambrace"},
            rot=(0, 0, -7 * sgn), pivot=(cx + 2.2 * sgn, 34.0, 0.0), color_idx=0,
        )
        # Antique-Gold Vambrace Binding Bands (mid-forearm & flared wrist cuff)
        fore_bone.add_cube(
            f"{pfx}_vambrace_band_mid", (cx - 2.5, 30.0, -2.5), (cx + 2.5, 31.0, 2.5),
            material="antique_gold", inflate=0.14, style={"gold_role": "cuff_band"}, color_idx=2,
        )
        fore_bone.add_cube(
            f"{pfx}_vambrace_band_wrist", (cx - 2.0, 25.5, -2.0), (cx + 2.0, 26.5, 2.0),
            material="antique_gold", inflate=0.34, style={"gold_role": "cuff_band"}, color_idx=2,
        )

        # Articulated Gothic Iron Gauntlet & Knuckle Structure
        fore_bone.add_cube(f"{pfx}_gauntlet_core", (cx - 2.0, 23.0, -2.0), (cx + 2.0, 26.0, 2.0), material="dark_under", color_idx=1)
        gx0, gx1 = (cx + 1.5, cx + 2.5) if sgn > 0 else (cx - 2.5, cx - 1.5)
        fore_bone.add_cube(
            f"{pfx}_gauntlet_back", (gx0, 23.2, -2.0), (gx1, 26.2, 2.0),
            material="obsidian_steel", style={"part_role": "gauntlet"},
            rot=(0, 0, -8 * sgn), pivot=(cx + 2.0 * sgn, 26.0, 0.0), color_idx=0,
        )
        kx0, kx1 = (cx + 1.7, cx + 2.7) if sgn > 0 else (cx - 2.7, cx - 1.7)
        fore_bone.add_cube(
            f"{pfx}_gauntlet_knuckle", (kx0, 23.2, -2.0), (kx1, 24.2, 2.0),
            material="antique_gold", inflate=0.06, style={"gold_role": "cuff_band"}, color_idx=2,
        )
        fore_bone.add_cube(
            f"{pfx}_gauntlet_fingers", (cx - 1.5, 21.5, -2.0), (cx + 1.5, 23.5, 1.0),
            material="obsidian_steel", style={"part_role": "gauntlet", "seams": 2},
            rot=(12, 0, 8 * sgn), pivot=(cx, 23.5, -0.5), color_idx=0,
        )
        tx0, tx1 = (cx - 2.2, cx - 0.2) if sgn > 0 else (cx + 0.2, cx + 2.2)
        fore_bone.add_cube(
            f"{pfx}_gauntlet_thumb", (tx0, 23.0, -2.6), (tx1, 25.0, -1.6),
            material="obsidian_steel", style={"part_role": "gauntlet"}, color_idx=0,
        )

    # --- RIGHT ARM (+X): COLOSSAL 60u (3.75-BLOCK) ASHEN BLACK-FLAME GREATSWORD ---
    r_arm = torso.add_bone("right_arm", origin=(9.5, 46.5, 0), rotation=(6, 0, -9), color_idx=0)
    add_triple_pauldron(r_arm, "right", +1)
    r_arm.add_cube("r_upper_arm", (9.0, 35.5, -2.5), (14.0, 45.5, 2.5), material="dark_under", style={"seams": 2}, color_idx=1)

    r_fore = r_arm.add_bone("right_forearm", origin=(11.5, 35.5, 0), rotation=(24, -8, 4), color_idx=0)
    add_v2_forearm_armor(r_fore, "r", +1)

    # 60u (3.75-block!) Seamless Nested-Taper Gothic Greatsword + Barbed Winged Crossguard
    sword = r_fore.add_bone("weapon_main", origin=(11.5, 25.5, -1.0), rotation=(-104, -26, -24), color_idx=4)
    # Pointed Gothic Pommel + Faceted Collar + Two-Handed Leather Grip with Center Ring
    sword.add_cube("sword_pommel_tip", (11.0, 9.5, -1.5), (12.0, 12.5, -0.5), material="antique_gold", inflate=-0.16, style={"gold_role": "crossguard"}, color_idx=2)
    sword.add_cube("sword_pommel", (10.5, 12.0, -2.0), (12.5, 15.0, 0.0), material="antique_gold", style={"gold_role": "crossguard"}, color_idx=2)
    sword.add_cube("sword_pommel_collar", (10.5, 14.5, -2.0), (12.5, 15.5, 0.0), material="obsidian_steel", inflate=0.12, rot=(0, 45, 0), pivot=(11.5, 15.0, -1.0), color_idx=0)
    sword.add_cube("sword_grip", (10.5, 15.0, -2.0), (12.5, 27.0, 0.0), material="leather_clean", inflate=-0.08, color_idx=1)
    sword.add_cube("sword_grip_ring", (10.5, 20.5, -2.0), (12.5, 21.5, 0.0), material="antique_gold", inflate=0.06, style={"gold_role": "crossguard"}, color_idx=2)

    # Layered 3D Swept Barbed Gothic Wing Crossguard (Dark-Iron Backing + Gold Wings + Counter-Barbs + Ember Eye)
    sword.add_cube("sword_guard_frame", (8.5, 27.0, -2.0), (14.5, 30.0, 0.0), material="obsidian_steel", color_idx=0)
    sword.add_cube("sword_guard_center", (9.5, 26.8, -2.5), (13.5, 30.8, 0.5), material="antique_gold", inflate=-0.10, style={"gold_role": "crossguard"}, color_idx=2)
    sword.add_cube("sword_guard_eye", (11.0, 27.8, -3.0), (12.0, 29.8, 1.0), material="ember_crystal", inflate=-0.12, color_idx=4)
    for side, sgn in (("r", +1), ("l", -1)):
        qx0, qx1 = (13.0, 18.0) if sgn > 0 else (5.0, 10.0)
        sword.add_cube(f"sword_wing1_{side}", (qx0, 27.5, -2.0), (qx1, 29.5, 0.0), material="antique_gold", style={"gold_role": "crossguard"}, rot=(0, 0, 24 * sgn), pivot=(11.5 + 1.5 * sgn, 28.5, -1.0), color_idx=2)
        sx0, sx1 = (13.5, 17.5) if sgn > 0 else (5.5, 9.5)
        sword.add_cube(f"sword_wing_spine_{side}", (sx0, 27.2, -1.5), (sx1, 28.2, -0.5), material="obsidian_steel", inflate=-0.05, rot=(0, 0, 24 * sgn), pivot=(11.5 + 1.5 * sgn, 28.5, -1.0), color_idx=0)
        tx0, tx1 = (16.5, 21.5) if sgn > 0 else (1.5, 6.5)
        sword.add_cube(f"sword_wing2_{side}", (tx0, 29.5, -1.5), (tx1, 31.5, -0.5), material="antique_gold", inflate=-0.06, style={"gold_role": "crossguard"}, rot=(0, 0, 56 * sgn), pivot=(11.5 + 5.5 * sgn, 30.0, -1.0), color_idx=2)
        bx0, bx1 = (15.5, 18.5) if sgn > 0 else (4.5, 7.5)
        sword.add_cube(f"sword_barb_{side}", (bx0, 27.0, -1.5), (bx1, 28.0, -0.5), material="antique_gold", inflate=-0.12, style={"gold_role": "crossguard"}, rot=(0, 0, -24 * sgn), pivot=(11.5 + 4.5 * sgn, 27.5, -1.0), color_idx=2)

    # Seamless 5-Tier Nested-Overlap Tapering Obsidian Blade (strictly nested Z & X -> ZERO gap, ZERO Z-fight!)
    sword.add_cube("sword_ricasso", (9.5, 30.0, -2.0), (13.5, 36.0, 0.0), material="obsidian_steel", inflate=-0.12, style={"seams": 1}, color_idx=0)
    sword.add_cube("sword_ricasso_collar", (9.5, 34.8, -2.0), (13.5, 35.8, 0.0), material="antique_gold", inflate=0.05, style={"gold_role": "crossguard"}, color_idx=2)
    # Twin hooked Gothic parrying spurs above ricasso
    sword.add_cube("sword_spur_r", (13.2, 34.0, -1.5), (15.2, 38.0, -0.5), material="obsidian_steel", inflate=-0.10, rot=(0, 0, -26), pivot=(13.2, 35.0, -1.0), color_idx=0)
    sword.add_cube("sword_spur_l", (7.8, 34.0, -1.5), (9.8, 38.0, -0.5), material="obsidian_steel", inflate=-0.10, rot=(0, 0, 26), pivot=(9.8, 35.0, -1.0), color_idx=0)
    sword.add_cube("sword_blade_1", (9.0, 35.0, -1.5), (14.0, 51.0, -0.5), material="sword_blade_v2", inflate=0.22, style={"blade_seg": "base"}, color_idx=4)
    sword.add_cube("sword_blade_2", (9.5, 50.0, -1.5), (13.5, 62.0, -0.5), material="sword_blade_v2", inflate=0.17, style={"blade_seg": "mid"}, color_idx=4)
    sword.add_cube("sword_blade_3", (10.0, 61.0, -1.5), (13.0, 69.0, -0.5), material="sword_blade_v2", inflate=0.11, style={"blade_seg": "mid"}, color_idx=4)
    sword.add_cube("sword_blade_4", (10.5, 68.5, -1.5), (12.5, 73.5, -0.5), material="sword_blade_v2", inflate=0.05, style={"blade_seg": "mid"}, color_idx=4)
    sword.add_cube("sword_blade_tip", (11.0, 72.5, -1.5), (12.0, 75.5, -0.5), material="sword_blade_v2", inflate=-0.04, style={"blade_seg": "tip"}, color_idx=4)

    # --- LEFT ARM (-X): V-ANGLED 3D SCULPTED GOTHIC KITE SHIELD (30u TALL!) ---
    l_arm = torso.add_bone("left_arm", origin=(-9.5, 46.5, 0), rotation=(8, 0, 9), color_idx=0)
    add_triple_pauldron(l_arm, "left", -1)
    l_arm.add_cube("l_upper_arm", (-14.0, 35.5, -2.5), (-9.0, 45.5, 2.5), material="dark_under", style={"seams": 2}, color_idx=1)

    l_fore = l_arm.add_bone("left_forearm", origin=(-11.5, 35.5, 0), rotation=(26, 14, -4), color_idx=0)
    add_v2_forearm_armor(l_fore, "l", -1)

    # V-Angled Sculpted Gothic Kite Shield (wide crowned top -> sharp tapering spear point at bottom!)
    shield = l_fore.add_bone("weapon_off", origin=(-14.5, 28.0, -1.0), rotation=(-12, 46, 0), color_idx=2)
    scx = -14.5
    # Forearm leather strap
    shield.add_cube("shield_grip", (scx - 1.5, 27.0, -3.0), (scx + 1.5, 30.0, -1.0), material="leather_clean", color_idx=1)
    # Central vertical armored V-prow spine
    shield.add_cube("shield_spine", (scx - 1.0, 15.0, -5.5), (scx + 1.0, 39.0, -3.5), material="obsidian_steel", color_idx=0)
    # Left & Right CONVEX V-angled main shield faces (-18 deg R, +18 deg L -> sharp forward Gothic V-prow!)
    shield.add_cube(
        "shield_face_r", (scx + 0.5, 21.0, -5.0), (scx + 6.5, 39.0, -4.0),
        material="shield_v2", style={"side_tag": "right"},
        rot=(0, -18, 0), pivot=(scx + 0.5, 30.0, -4.5), color_idx=0,
    )
    shield.add_cube(
        "shield_face_l", (scx - 6.5, 21.0, -5.0), (scx - 0.5, 39.0, -4.0),
        material="shield_v2", style={"side_tag": "left"},
        rot=(0, 18, 0), pivot=(scx - 0.5, 30.0, -4.5), color_idx=0,
    )
    # Upper Gothic Crown Wings (Convex V-angled) + central antique-gold peak finial
    shield.add_cube("shield_crown_r", (scx + 0.5, 39.0, -5.0), (scx + 5.5, 41.0, -4.0), material="obsidian_steel", style={"gold_lip": "top"}, rot=(0, -18, -8), pivot=(scx + 0.5, 39.0, -4.5), color_idx=0)
    shield.add_cube("shield_crown_l", (scx - 5.5, 39.0, -5.0), (scx - 0.5, 41.0, -4.0), material="obsidian_steel", style={"gold_lip": "top"}, rot=(0, 18, 8), pivot=(scx - 0.5, 39.0, -4.5), color_idx=0)
    shield.add_cube("shield_crown_tip", (scx - 1.0, 39.0, -5.5), (scx + 1.0, 42.0, -3.5), material="antique_gold", color_idx=2)

    # 3-Tier Sharp Tapering Kite-Shield Bottom + Ground-Slam Iron Spike!
    shield.add_cube("shield_taper1_r", (scx + 0.5, 17.0, -5.0), (scx + 5.5, 21.0, -4.0), material="obsidian_steel", rot=(0, -18, 0), pivot=(scx + 0.5, 19.0, -4.5), color_idx=0)
    shield.add_cube("shield_taper1_l", (scx - 5.5, 17.0, -5.0), (scx - 0.5, 21.0, -4.0), material="obsidian_steel", rot=(0, 18, 0), pivot=(scx - 0.5, 19.0, -4.5), color_idx=0)
    shield.add_cube("shield_taper2_r", (scx + 0.5, 13.0, -5.0), (scx + 3.5, 17.0, -4.0), material="obsidian_steel", rot=(0, -18, 0), pivot=(scx + 0.5, 15.0, -4.5), color_idx=0)
    shield.add_cube("shield_taper2_l", (scx - 3.5, 13.0, -5.0), (scx - 0.5, 17.0, -4.0), material="obsidian_steel", rot=(0, 18, 0), pivot=(scx - 0.5, 15.0, -4.5), color_idx=0)
    shield.add_cube("shield_spike_base", (scx - 1.0, 10.0, -5.5), (scx + 1.0, 15.0, -3.5), material="antique_gold", color_idx=2)
    shield.add_cube("shield_spike_tip", (scx - 0.5, 7.0, -5.0), (scx + 0.5, 10.0, -4.0), material="obsidian_steel", color_idx=0)

    # *** TRUE 3D EXTRUDED ANTIQUE-GOLD BROKEN WINGED-CROSS RELIEF + RECESSED EMBER CRACK CORE ***
    shield.add_cube("shield_emblem_core", (scx - 1.0, 29.0, -6.2), (scx + 1.0, 32.0, -5.2), material="ember_crystal", color_idx=4)
    shield.add_cube("shield_cross_up", (scx - 0.5, 32.0, -6.3), (scx + 0.5, 38.0, -5.3), material="antique_gold", color_idx=2)
    shield.add_cube("shield_cross_dn", (scx - 0.5, 18.0, -6.3), (scx + 0.5, 29.0, -5.3), material="antique_gold", color_idx=2)
    shield.add_cube("shield_wing_r", (scx + 1.0, 30.0, -5.8), (scx + 5.0, 32.0, -4.8), material="antique_gold", rot=(0, -18, 16), pivot=(scx + 1.0, 30.5, -5.3), color_idx=2)
    shield.add_cube("shield_wing_l", (scx - 5.0, 30.0, -5.8), (scx - 1.0, 32.0, -4.8), material="antique_gold", rot=(0, 18, -16), pivot=(scx - 1.0, 30.5, -5.3), color_idx=2)

    # -------------------------------------------------------------------------
    # 6. 「烬羽双翼」v2.1: 92u (5.75-BLOCK!) 3-SEGMENT ARCHED SHINGLED 3D WINGS
    # (14 overlapping monotonic-fan 3D feathers per side = 28 feathers total: 18 primaries + 10 coverts!)
    # -------------------------------------------------------------------------
    def add_v2_wing(side: str, sgn: int):
        # Segment 1: Inner Wing Arch sweeping steeply UP & BACK (+26*sgn Z arch, -24*sgn Y sweep)
        w1 = torso.add_bone(
            f"{side}_wing_inner",
            origin=(3.5 * sgn, 47.0, 5.0),
            rotation=(8, -24 * sgn, 26 * sgn),
            color_idx=4,
        )
        sx0, sx1 = (3.5, 17.5) if sgn > 0 else (-17.5, -3.5)
        w1.add_cube(f"{side}_spar_1", (sx0, 46.0, 4.5), (sx1, 48.0, 6.5), material="obsidian_steel", style={"gold_lip": "top"}, color_idx=0)
        # 2 Inner Upper Covert Feathers (consistent shingled camber ytw=+5*sgn, smooth monotonic fan!)
        for idx_c, (a, b, h, tilt, zoff) in enumerate((
            (4.5, 9.5, 12, -8, 6.3),
            (9.5, 15.5, 14, -1, 6.4),
        ), start=1):
            fx0, fx1 = (a, b) if sgn > 0 else (-b, -a)
            px = ((a + b) * 0.5) * sgn
            w1.add_cube(
                f"{side}_covert_in_{idx_c}", (fx0, 46.5 - h, zoff), (fx1, 46.5, zoff + 1.0),
                material="wing_feather_v2", style={"glow_ratio": 0.14, "feather_role": "covert", "double_sided": True},
                rot=(-9, 5 * sgn, tilt * sgn), pivot=(px, 46.5, zoff + 0.5), color_idx=0,
            )
        # 3 Inner Secondary Long Feathers (world Z fan: 16, 22, 29 deg; consistent +4*sgn shingle camber!)
        for idx_f, (a, b, h, splay, zoff, glow) in enumerate((
            (4.5, 9.5, 19, -10, 5.0, 0.26),
            (8.5, 13.5, 23, -4, 5.5, 0.31),
            (13.0, 18.0, 26, 3, 5.1, 0.35),
        ), start=1):
            fx0, fx1 = (a, b) if sgn > 0 else (-b, -a)
            px = ((a + b) * 0.5) * sgn
            w1.add_cube(
                f"{side}_feather_in_{idx_f}", (fx0, 46.5 - h, zoff), (fx1, 46.5, zoff + 1.0),
                material="wing_feather_v2", style={"glow_ratio": glow, "feather_role": "primary", "double_sided": True},
                rot=(4, 4 * sgn, splay * sgn), pivot=(px, 46.5, zoff + 0.5), color_idx=4,
            )

        # Segment 2: Mid Wing Arch (iconic high gothic knuckle talon + soaring arch!)
        w2 = w1.add_bone(
            f"{side}_wing_mid",
            origin=(17.5 * sgn, 47.0, 5.5),
            rotation=(0, -10 * sgn, -16 * sgn),
            color_idx=4,
        )
        mx0, mx1 = (17.5, 33.5) if sgn > 0 else (-33.5, -17.5)
        w2.add_cube(f"{side}_spar_2", (mx0, 46.0, 4.5), (mx1, 48.0, 6.5), material="obsidian_steel", style={"gold_lip": "top"}, color_idx=0)
        # Sculpted Antique-Gold Wing Knuckle Clasp + Connected 2-Bone Curved Gothic Raptor Talon
        kx0, kx1 = (16.5, 19.5) if sgn > 0 else (-19.5, -16.5)
        w2.add_cube(f"{side}_wing_knuckle", (kx0, 46.0, 4.0), (kx1, 49.0, 7.0), material="antique_gold", color_idx=2)
        tx0, tx1 = (17.5, 18.5) if sgn > 0 else (-18.5, -17.5)
        wt1 = w2.add_bone(f"{side}_wing_talon_1", origin=(18.0 * sgn, 48.8, 5.0), rotation=(16, 0, -16 * sgn), color_idx=4)
        wt1.add_cube(f"{side}_wing_talon_base", (tx0, 48.5, 4.5), (tx1, 51.5, 5.5), material="horn_v2", inflate=-0.06, color_idx=4)
        wt2 = wt1.add_bone(f"{side}_wing_talon_2", origin=(18.0 * sgn, 51.2, 5.0), rotation=(18, 0, -10 * sgn), color_idx=4)
        wt2.add_cube(f"{side}_wing_talon_tip", (tx0, 50.9, 4.5), (tx1, 53.9, 5.5), material="horn_v2", inflate=-0.22, style={"tip_glow": True}, color_idx=4)

        # 2 Mid Covert Plumes (world Z fan: 30, 38 deg)
        for idx_c, (a, b, h, tilt, zoff) in enumerate((
            (17.5, 23.5, 15, 20, 6.3),
            (23.5, 29.5, 14, 28, 6.5),
        ), start=1):
            fx0, fx1 = (a, b) if sgn > 0 else (-b, -a)
            px = ((a + b) * 0.5) * sgn
            w2.add_cube(
                f"{side}_covert_mid_{idx_c}", (fx0, 46.5 - h, zoff), (fx1, 46.5, zoff + 1.0),
                material="wing_feather_v2", style={"glow_ratio": 0.16, "feather_role": "covert", "double_sided": True},
                rot=(-9, 5 * sgn, tilt * sgn), pivot=(px, 46.5, zoff + 0.5), color_idx=0,
            )
        # 3 Sweeping Mid Primary Long Feathers (world Z fan: 30, 37, 45 deg; seamless continuation!)
        for idx_f, (a, b, h, splay, zoff, glow) in enumerate((
            (17.0, 22.0, 29, 20, 5.6, 0.37),
            (21.5, 26.5, 30, 27, 5.1, 0.40),
            (26.5, 31.5, 28, 35, 5.6, 0.43),
        ), start=1):
            fx0, fx1 = (a, b) if sgn > 0 else (-b, -a)
            px = ((a + b) * 0.5) * sgn
            w2.add_cube(
                f"{side}_feather_mid_{idx_f}", (fx0, 46.5 - h, zoff), (fx1, 46.5, zoff + 1.0),
                material="wing_feather_v2", style={"glow_ratio": glow, "feather_role": "primary", "double_sided": True},
                rot=(5, 4 * sgn, splay * sgn), pivot=(px, 46.5, zoff + 0.5), color_idx=4,
            )

        # Segment 3: Outer Wingtip Pinion (graceful sweeping downward arch -> 92u / 5.75b total span!)
        w3 = w2.add_bone(
            f"{side}_wing_outer",
            origin=(33.5 * sgn, 47.0, 5.5),
            rotation=(0, -14 * sgn, -22 * sgn),
            color_idx=4,
        )
        ox0, ox1 = (33.5, 47.5) if sgn > 0 else (-47.5, -33.5)
        w3.add_cube(f"{side}_spar_3", (ox0, 46.0, 5.0), (ox1, 48.0, 6.0), material="obsidian_steel", style={"gold_lip": "top"}, color_idx=0)
        # 1 Outer Pinion Covert Plume bridging dorsal plumage smoothly to outer wingtip
        cx0, cx1 = (33.0, 39.0) if sgn > 0 else (-39.0, -33.0)
        w3.add_cube(
            f"{side}_covert_out_1", (cx0, 46.8 - 12, 6.2), (cx1, 46.8, 7.2),
            material="wing_feather_v2", style={"glow_ratio": 0.22, "feather_role": "covert", "double_sided": True},
            rot=(-9, 5 * sgn, 55 * sgn), pivot=(36.0 * sgn, 46.8, 6.7), color_idx=0,
        )
        # 3 Long Sweeping Outer Wingtip Pinion Feathers (world Z fan: 46, 54, 62 deg -> razor continuous fan!)
        for idx_f, (a, b, h, splay, zoff, glow) in enumerate((
            (32.0, 37.0, 26, 58, 5.1, 0.45),
            (37.0, 42.0, 23, 66, 5.6, 0.49),
            (41.5, 46.5, 20, 74, 5.2, 0.53),
        ), start=1):
            fx0, fx1 = (a, b) if sgn > 0 else (-b, -a)
            px = ((a + b) * 0.5) * sgn
            w3.add_cube(
                f"{side}_feather_out_{idx_f}", (fx0, 47.0 - h, zoff), (fx1, 47.0, zoff + 1.0),
                material="wing_feather_v2", style={"glow_ratio": glow, "feather_role": "primary", "double_sided": True},
                rot=(5, 4 * sgn, splay * sgn), pivot=(px, 47.0, zoff + 0.5), color_idx=4,
            )

    add_v2_wing("right", +1)
    add_v2_wing("left", -1)

    # -------------------------------------------------------------------------
    # 7. EIGHT ARPG KEYFRAME ANIMATIONS (Exact Right-Handed Blockbench Parity!)
    # -------------------------------------------------------------------------

    # 1) idle (2.4s loop) — Regal ominous breathing, floating halo, fluid 3-segment wing & 5-segment cape sway
    a_idle = m.add_animation("idle", 2.4, "loop")
    a_idle.add_pos("pelvis", [(0.0, (0, 0, 0)), (1.2, (0, -0.7, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("torso", [(0.0, (0, 0, 0)), (1.2, (-2.2, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("head", [(0.0, (0, 0, 0)), (1.2, (2.2, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_pos("halo", [(0.0, (0, 0, 0)), (1.2, (0, 1.2, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("halo", [(0.0, (0, 0, 0)), (1.2, (0, 0, 10)), (2.4, (0, 0, 0))])
    a_idle.add_rot("right_arm", [(0.0, (0, 0, 0)), (1.2, (-3, 0, -2)), (2.4, (0, 0, 0))])
    a_idle.add_rot("left_arm", [(0.0, (0, 0, 0)), (1.2, (2.5, 2, 2)), (2.4, (0, 0, 0))])
    a_idle.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (1.2, (0, 5, 4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("right_wing_mid", [(0.0, (0, 0, 0)), (1.2, (0, 4, 3)), (2.4, (0, 0, 0))])
    a_idle.add_rot("right_wing_outer", [(0.0, (0, 0, 0)), (1.2, (0, 5, 4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (1.2, (0, -5, -4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("left_wing_mid", [(0.0, (0, 0, 0)), (1.2, (0, -4, -3)), (2.4, (0, 0, 0))])
    a_idle.add_rot("left_wing_outer", [(0.0, (0, 0, 0)), (1.2, (0, -5, -4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_1", [(0.0, (0, 0, 0)), (1.2, (-4, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_2", [(0.0, (0, 0, 0)), (1.0, (-3, 0, 0)), (2.0, (1, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_3", [(0.0, (0, 0, 0)), (0.9, (-6, 0, 0)), (1.8, (2, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_4", [(0.0, (-1, 0, 0)), (1.1, (-7, 0, 0)), (1.9, (2, 0, 0)), (2.4, (-1, 0, 0))])
    a_idle.add_rot("cape_5", [(0.0, (-2, 0, 0)), (1.0, (-9, 0, 0)), (1.9, (3, 0, 0)), (2.4, (-2, 0, 0))])
    a_idle.add_rot("cape_flank_r_1", [(0.0, (0, 0, 0)), (1.2, (-4, 0, 3)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_flank_r_2", [(0.0, (0, 0, 0)), (1.4, (-6, 0, 4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_flank_l_1", [(0.0, (0, 0, 0)), (1.2, (-4, 0, -3)), (2.4, (0, 0, 0))])
    a_idle.add_rot("cape_flank_l_2", [(0.0, (0, 0, 0)), (1.4, (-6, 0, -4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("front_tabard_lower", [(0.0, (0, 0, 0)), (1.2, (4, 0, 0)), (2.4, (0, 0, 0))])

    # 2) walk (1.2s loop) — Heavy stalking knight stride with true knee bend & cape wave
    a_walk = m.add_animation("walk", 1.2, "loop")
    a_walk.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.3, (0, 1.5, 0)), (0.6, (0, -0.6, 0)), (0.9, (0, 1.5, 0)), (1.2, (0, 0, 0))])
    a_walk.add_rot("torso", [(0.0, (-5, -5, 0)), (0.6, (-5, 5, 0)), (1.2, (-5, -5, 0))])
    a_walk.add_rot("right_leg", [(0.0, (24, 0, 0)), (0.3, (-4, 0, 0)), (0.6, (-22, 0, 0)), (0.9, (8, 0, 0)), (1.2, (24, 0, 0))])
    a_walk.add_rot("right_shin", [(0.0, (-8, 0, 0)), (0.3, (-28, 0, 0)), (0.6, (-6, 0, 0)), (0.9, (-24, 0, 0)), (1.2, (-8, 0, 0))])
    a_walk.add_rot("left_leg", [(0.0, (-22, 0, 0)), (0.3, (8, 0, 0)), (0.6, (24, 0, 0)), (0.9, (-4, 0, 0)), (1.2, (-22, 0, 0))])
    a_walk.add_rot("left_shin", [(0.0, (-6, 0, 0)), (0.3, (-24, 0, 0)), (0.6, (-8, 0, 0)), (0.9, (-28, 0, 0)), (1.2, (-6, 0, 0))])
    a_walk.add_rot("right_arm", [(0.0, (-12, 0, 0)), (0.6, (14, 0, 0)), (1.2, (-12, 0, 0))])
    a_walk.add_rot("left_arm", [(0.0, (10, 0, 0)), (0.6, (-8, 0, 0)), (1.2, (10, 0, 0))])
    a_walk.add_rot("cape_1", [(0.0, (-14, 0, 0)), (0.6, (-20, 0, 0)), (1.2, (-14, 0, 0))])
    a_walk.add_rot("cape_2", [(0.0, (-6, 0, 0)), (0.6, (-10, 0, 0)), (1.2, (-6, 0, 0))])
    a_walk.add_rot("cape_3", [(0.0, (-6, 0, 0)), (0.6, (-12, 0, 0)), (1.2, (-6, 0, 0))])
    a_walk.add_rot("cape_4", [(0.0, (-10, 0, 0)), (0.6, (-16, 0, 0)), (1.2, (-10, 0, 0))])
    a_walk.add_rot("cape_5", [(0.0, (-6, 0, 0)), (0.6, (-12, 0, 0)), (1.2, (-6, 0, 0))])
    a_walk.add_rot("cape_flank_r_1", [(0.0, (-8, 0, 4)), (0.6, (-14, 0, 8)), (1.2, (-8, 0, 4))])
    a_walk.add_rot("cape_flank_r_2", [(0.0, (-6, 0, 3)), (0.6, (-12, 0, 6)), (1.2, (-6, 0, 3))])
    a_walk.add_rot("cape_flank_l_1", [(0.0, (-12, 0, -6)), (0.6, (-6, 0, -3)), (1.2, (-12, 0, -6))])
    a_walk.add_rot("cape_flank_l_2", [(0.0, (-10, 0, -5)), (0.6, (-5, 0, -2)), (1.2, (-10, 0, -5))])

    # 3) slash_cleave (1.6s once) — P1「大剑扇形烈焰斩」high-over-shoulder windup + explosive 180-deg cleave!
    a_slash = m.add_animation("slash_cleave", 1.6, "once")
    a_slash.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.50, (0, -2.5, 2)), (0.78, (0, -4.0, -5)), (1.15, (0, -1.5, -2)), (1.6, (0, 0, 0))])
    a_slash.add_rot("torso", [(0.0, (0, 0, 0)), (0.50, (12, -48, -6)), (0.78, (-16, 54, 8)), (1.15, (-8, 34, 4)), (1.6, (0, 0, 0))])
    a_slash.add_rot("head", [(0.0, (0, 0, 0)), (0.50, (-4, 38, 0)), (0.78, (10, -38, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.50, (118, -32, -52)), (0.78, (76, 62, 26)), (1.15, (40, 34, 10)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_forearm", [(0.0, (0, 0, 0)), (0.50, (24, 0, -12)), (0.78, (-18, 0, 12)), (1.6, (0, 0, 0))])
    a_slash.add_rot("weapon_main", [(0.0, (0, 0, 0)), (0.50, (112, 24, -22)), (0.78, (20, 28, 36)), (1.6, (0, 0, 0))])
    a_slash.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.50, (24, 22, 14)), (0.78, (-24, -18, 22)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (0.50, (0, 18, 16)), (0.78, (0, -12, 6)), (1.6, (0, 0, 0))])
    a_slash.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (0.50, (0, -18, -16)), (0.78, (0, 10, -8)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_leg", [(0.0, (0, 0, 0)), (0.50, (-18, 0, 0)), (0.78, (30, 0, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("right_shin", [(0.0, (0, 0, 0)), (0.78, (-30, 0, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("left_leg", [(0.0, (0, 0, 0)), (0.50, (16, 0, 0)), (0.78, (-22, 0, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("cape_1", [(0.0, (0, 0, 0)), (0.50, (-16, 18, 0)), (0.78, (-24, -26, 0)), (1.15, (-14, -14, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("cape_2", [(0.0, (0, 0, 0)), (0.50, (-8, 8, 0)), (0.78, (-12, -12, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("cape_3", [(0.0, (0, 0, 0)), (0.50, (-6, 6, 0)), (0.78, (-12, -10, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("cape_4", [(0.0, (0, 0, 0)), (0.50, (-6, 0, 0)), (0.78, (-10, 0, 0)), (1.6, (0, 0, 0))])
    a_slash.add_rot("cape_flank_r_1", [(0.0, (0, 0, 0)), (0.50, (-10, 0, 8)), (0.78, (-16, 0, 14)), (1.6, (0, 0, 0))])
    a_slash.add_rot("cape_flank_l_1", [(0.0, (0, 0, 0)), (0.50, (-12, 0, -10)), (0.78, (-14, 0, -12)), (1.6, (0, 0, 0))])

    # 4) charge_rush (0.8s loop) — P1「冲锋直线预警」upright V-kite shield ram, 60u greatsword trailed back-right!
    a_charge = m.add_animation("charge_rush", 0.8, "loop")
    a_charge.add_pos("pelvis", [(0.0, (0, -4.5, -3)), (0.4, (0, -3.0, -3)), (0.8, (0, -4.5, -3))])
    a_charge.add_rot("torso", [(0.0, (-22, 24, 0)), (0.4, (-24, 28, 0)), (0.8, (-22, 24, 0))])
    a_charge.add_rot("head", [(0.0, (20, -20, 0)), (0.8, (20, -20, 0))])
    a_charge.add_rot("left_arm", [(0.0, (50, -30, -14)), (0.8, (50, -30, -14))])
    a_charge.add_rot("left_forearm", [(0.0, (14, 14, 0)), (0.8, (14, 14, 0))])
    a_charge.add_rot("weapon_off", [(0.0, (-48, -46, 0)), (0.8, (-48, -46, 0))])
    a_charge.add_rot("right_arm", [(0.0, (-34, -36, -34)), (0.8, (-34, -36, -34))])
    a_charge.add_rot("weapon_main", [(0.0, (16, -24, -18)), (0.8, (16, -24, -18))])
    a_charge.add_rot("right_wing_inner", [(0.0, (12, -26, -12)), (0.4, (12, -20, -8)), (0.8, (12, -26, -12))])
    a_charge.add_rot("left_wing_inner", [(0.0, (12, 26, 12)), (0.4, (12, 20, 8)), (0.8, (12, 26, 12))])
    a_charge.add_rot("right_leg", [(0.0, (34, 0, 0)), (0.4, (-30, 0, 0)), (0.8, (34, 0, 0))])
    a_charge.add_rot("right_shin", [(0.0, (-28, 0, 0)), (0.4, (-40, 0, 0)), (0.8, (-28, 0, 0))])
    a_charge.add_rot("left_leg", [(0.0, (-30, 0, 0)), (0.4, (34, 0, 0)), (0.8, (-30, 0, 0))])
    a_charge.add_rot("left_shin", [(0.0, (-40, 0, 0)), (0.4, (-28, 0, 0)), (0.8, (-40, 0, 0))])
    a_charge.add_rot("cape_1", [(0.0, (-30, 0, 0)), (0.4, (-36, 0, 0)), (0.8, (-30, 0, 0))])
    a_charge.add_rot("cape_2", [(0.0, (-12, 0, 0)), (0.4, (-16, 0, 0)), (0.8, (-12, 0, 0))])
    a_charge.add_rot("cape_3", [(0.0, (-10, 0, 0)), (0.4, (-16, 0, 0)), (0.8, (-10, 0, 0))])
    a_charge.add_rot("cape_4", [(0.0, (-8, 0, 0)), (0.4, (-14, 0, 0)), (0.8, (-8, 0, 0))])
    a_charge.add_rot("cape_5", [(0.0, (-6, 0, 0)), (0.4, (-12, 0, 0)), (0.8, (-6, 0, 0))])
    a_charge.add_rot("cape_flank_r_1", [(0.0, (-14, 0, 10)), (0.4, (-20, 0, 14)), (0.8, (-14, 0, 10))])
    a_charge.add_rot("cape_flank_r_2", [(0.0, (-12, 0, 6)), (0.4, (-18, 0, 10)), (0.8, (-12, 0, 6))])
    a_charge.add_rot("cape_flank_l_1", [(0.0, (-14, 0, -10)), (0.4, (-20, 0, -14)), (0.8, (-14, 0, -10))])
    a_charge.add_rot("cape_flank_l_2", [(0.0, (-12, 0, -6)), (0.4, (-18, 0, -10)), (0.8, (-12, 0, -6))])

    # 5) shield_slam (1.4s once) — P1「重盾震地」cataclysmic V-shield spike slam into cathedral stone!
    a_slam = m.add_animation("shield_slam", 1.4, "once")
    a_slam.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.48, (0, 2.5, 2)), (0.70, (0, -8.5, -4)), (1.0, (0, -8.0, -4)), (1.4, (0, 0, 0))])
    a_slam.add_rot("torso", [(0.0, (0, 0, 0)), (0.48, (16, 14, 0)), (0.70, (-28, -16, 0)), (1.0, (-26, -14, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.48, (124, 6, 12)), (0.70, (46, -16, -8)), (1.0, (44, -14, -8)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_forearm", [(0.0, (0, 0, 0)), (0.48, (16, 0, 0)), (0.70, (-10, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("weapon_off", [(0.0, (0, 0, 0)), (0.48, (18, -32, 0)), (0.70, (-18, -46, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.48, (-18, 0, -18)), (0.70, (-34, 0, -24)), (1.4, (0, 0, 0))])
    a_slam.add_rot("right_leg", [(0.0, (0, 0, 0)), (0.48, (-8, 0, 0)), (0.70, (44, 0, 0)), (1.0, (44, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("right_shin", [(0.0, (0, 0, 0)), (0.70, (-62, 0, 0)), (1.0, (-62, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_leg", [(0.0, (0, 0, 0)), (0.70, (-28, 0, 0)), (1.0, (-28, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_shin", [(0.0, (0, 0, 0)), (0.70, (-52, 0, 0)), (1.0, (-52, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (0.48, (0, 20, 18)), (0.70, (0, 12, -8)), (1.4, (0, 0, 0))])
    a_slam.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (0.48, (0, -20, -18)), (0.70, (0, -12, 8)), (1.4, (0, 0, 0))])
    a_slam.add_rot("cape_1", [(0.0, (0, 0, 0)), (0.48, (-18, 0, 0)), (0.70, (-26, 0, 0)), (1.0, (-22, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("cape_2", [(0.0, (0, 0, 0)), (0.70, (-10, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("cape_3", [(0.0, (0, 0, 0)), (0.70, (-8, 0, 0)), (1.4, (0, 0, 0))])
    a_slam.add_rot("cape_flank_r_1", [(0.0, (0, 0, 0)), (0.70, (-12, 0, 10)), (1.4, (0, 0, 0))])
    a_slam.add_rot("cape_flank_l_1", [(0.0, (0, 0, 0)), (0.70, (-12, 0, -10)), (1.4, (0, 0, 0))])

    # 6) phase2_ignite (2.2s once) — 55% HP「圣堂焚焰」full 5.75-block majestic seraph wingspan roar!
    a_p2 = m.add_animation("phase2_ignite", 2.2, "once")
    a_p2.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.50, (0, -5.0, 0)), (0.95, (0, 2.0, 0)), (1.55, (0, 1.5, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("torso", [(0.0, (0, 0, 0)), (0.50, (-22, 0, 0)), (0.95, (18, 0, 0)), (1.55, (14, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("head", [(0.0, (0, 0, 0)), (0.50, (-22, 0, 0)), (0.95, (28, 0, 0)), (1.55, (24, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_pos("halo", [(0.0, (0, 0, 0)), (0.50, (0, -1.5, 0)), (0.95, (0, 4.5, -1)), (1.55, (0, 4.0, -1)), (2.2, (0, 0, 0))])
    a_p2.add_rot("halo", [(0.0, (0, 0, 0)), (0.95, (0, 0, 180)), (2.2, (0, 0, 360))], interp="linear")
    a_p2.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.50, (30, 30, 14)), (0.95, (12, -24, -44)), (1.55, (10, -22, -40)), (2.2, (0, 0, 0))])
    a_p2.add_rot("weapon_main", [(0.0, (0, 0, 0)), (0.95, (56, 0, -10)), (1.55, (52, 0, -8)), (2.2, (0, 0, 0))])
    a_p2.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.50, (30, -28, -14)), (0.95, (10, 22, 40)), (1.55, (8, 20, 36)), (2.2, (0, 0, 0))])
    # MASSIVE FULL 3-SEGMENT WINGSPAN UNFURL (smooth monotonic feather fan across all 3 segments!)
    a_p2.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (0.50, (0, -28, -24)), (0.95, (-6, 22, 22)), (1.55, (-6, 20, 20)), (2.2, (0, 0, 0))])
    a_p2.add_rot("right_wing_mid", [(0.0, (0, 0, 0)), (0.50, (0, -24, -18)), (0.95, (0, 10, 10)), (1.55, (0, 10, 9)), (2.2, (0, 0, 0))])
    a_p2.add_rot("right_wing_outer", [(0.0, (0, 0, 0)), (0.50, (0, -28, -20)), (0.95, (0, 12, 8)), (1.55, (0, 12, 7)), (2.2, (0, 0, 0))])
    a_p2.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (0.50, (0, 28, 24)), (0.95, (-6, -22, -22)), (1.55, (-6, -20, -20)), (2.2, (0, 0, 0))])
    a_p2.add_rot("left_wing_mid", [(0.0, (0, 0, 0)), (0.50, (0, 24, 18)), (0.95, (0, -10, -10)), (1.55, (0, -10, -9)), (2.2, (0, 0, 0))])
    a_p2.add_rot("left_wing_outer", [(0.0, (0, 0, 0)), (0.50, (0, 28, 20)), (0.95, (0, -12, -8)), (1.55, (0, -12, -7)), (2.2, (0, 0, 0))])
    a_p2.add_rot("cape_1", [(0.0, (0, 0, 0)), (0.50, (-12, 0, 0)), (0.95, (-38, 0, 0)), (1.55, (-32, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("cape_2", [(0.0, (0, 0, 0)), (0.95, (-14, 0, 0)), (1.55, (-10, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("cape_3", [(0.0, (0, 0, 0)), (0.95, (-12, 0, 0)), (1.55, (-8, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("cape_4", [(0.0, (0, 0, 0)), (0.95, (-14, 0, 0)), (1.55, (-10, 0, 0)), (2.2, (0, 0, 0))])
    a_p2.add_rot("cape_flank_r_1", [(0.0, (0, 0, 0)), (0.95, (-14, 0, 14)), (1.55, (-10, 0, 12)), (2.2, (0, 0, 0))])
    a_p2.add_rot("cape_flank_l_1", [(0.0, (0, 0, 0)), (0.95, (-14, 0, -14)), (1.55, (-10, 0, -12)), (2.2, (0, 0, 0))])

    # 7) staggered (1.6s loop) — 韧性破防瘫痪: kneeling cleanly on left knee, right foot planted, greatsword planted!
    a_stag = m.add_animation("staggered", 1.6, "loop")
    a_stag.add_pos("pelvis", [(0.0, (0, -12.0, 0)), (0.8, (0, -12.8, 0)), (1.6, (0, -12.0, 0))])
    a_stag.add_rot("torso", [(0.0, (-30, 0, 0)), (0.8, (-34, 0, 0)), (1.6, (-30, 0, 0))])
    a_stag.add_rot("head", [(0.0, (-26, -6, 0)), (0.8, (-30, 6, 0)), (1.6, (-26, -6, 0))])
    a_stag.add_rot("right_leg", [(0.0, (68, 0, 0)), (1.6, (68, 0, 0))])
    a_stag.add_rot("right_shin", [(0.0, (-82, 0, 0)), (1.6, (-82, 0, 0))])
    a_stag.add_rot("left_leg", [(0.0, (-24, 0, 0)), (1.6, (-24, 0, 0))])
    a_stag.add_rot("left_shin", [(0.0, (-78, 0, 0)), (1.6, (-78, 0, 0))])
    a_stag.add_rot("right_arm", [(0.0, (24, 0, 10)), (0.8, (28, 0, 12)), (1.6, (24, 0, 10))])
    a_stag.add_rot("weapon_main", [(0.0, (-22, 16, 18)), (1.6, (-22, 16, 18))])
    a_stag.add_rot("left_arm", [(0.0, (16, 0, -10)), (0.8, (20, 0, -12)), (1.6, (16, 0, -10))])
    a_stag.add_rot("right_wing_inner", [(0.0, (10, -18, -32)), (0.8, (10, -20, -35)), (1.6, (10, -18, -32))])
    a_stag.add_rot("right_wing_mid", [(0.0, (0, -16, -22)), (1.6, (0, -16, -22))])
    a_stag.add_rot("left_wing_inner", [(0.0, (10, 18, 32)), (0.8, (10, 20, 35)), (1.6, (10, 18, 32))])
    a_stag.add_rot("left_wing_mid", [(0.0, (0, 16, 22)), (1.6, (0, 16, 22))])
    a_stag.add_rot("cape_1", [(0.0, (-4, 0, 0)), (0.8, (-6, 0, 0)), (1.6, (-4, 0, 0))])
    a_stag.add_rot("cape_2", [(0.0, (-2, 0, 0)), (1.6, (-2, 0, 0))])
    a_stag.add_rot("cape_3", [(0.0, (2, 0, 0)), (1.6, (2, 0, 0))])
    a_stag.add_rot("cape_4", [(0.0, (8, 0, 0)), (1.6, (8, 0, 0))])
    a_stag.add_rot("cape_5", [(0.0, (22, 0, 0)), (1.6, (22, 0, 0))])
    a_stag.add_rot("cape_flank_r_1", [(0.0, (4, 0, 6)), (1.6, (4, 0, 6))])
    a_stag.add_rot("cape_flank_r_2", [(0.0, (14, 0, 4)), (1.6, (14, 0, 4))])
    a_stag.add_rot("cape_flank_l_1", [(0.0, (4, 0, -6)), (1.6, (4, 0, -6))])
    a_stag.add_rot("cape_flank_l_2", [(0.0, (14, 0, -4)), (1.6, (14, 0, -4))])

    # 8) death (2.0s hold) — Collapses to knees then pitches forward onto cathedral floor
    a_die = m.add_animation("death", 2.0, "hold")
    a_die.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.65, (0, -12.0, 2)), (1.35, (0, -23.0, -10)), (2.0, (0, -24.0, -11))])
    a_die.add_rot("pelvis", [(0.0, (0, 0, 0)), (0.65, (-12, 0, 0)), (1.35, (-78, 0, 0)), (2.0, (-84, 0, 0))])
    a_die.add_rot("torso", [(0.0, (0, 0, 0)), (0.65, (-22, 0, 0)), (1.35, (-10, 0, 0)), (2.0, (-8, 0, 0))])
    a_die.add_rot("head", [(0.0, (0, 0, 0)), (0.65, (22, 0, 0)), (1.35, (-18, 12, 0)), (2.0, (-22, 14, 0))])
    a_die.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.65, (-14, 0, -20)), (1.35, (44, -22, -48)), (2.0, (48, -24, -52))])
    a_die.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.65, (-10, 0, 18)), (1.35, (38, 26, 44)), (2.0, (42, 28, 48))])
    a_die.add_rot("right_wing_inner", [(0.0, (0, 0, 0)), (0.65, (0, -16, -26)), (2.0, (0, -34, -38))])
    a_die.add_rot("left_wing_inner", [(0.0, (0, 0, 0)), (0.65, (0, 16, 26)), (2.0, (0, 34, 38))])
    a_die.add_rot("cape_1", [(0.0, (0, 0, 0)), (0.65, (-10, 0, 0)), (1.35, (6, 0, 0)), (2.0, (8, 0, 0))])
    a_die.add_rot("cape_2", [(0.0, (0, 0, 0)), (1.35, (2, 0, 0)), (2.0, (4, 0, 0))])
    a_die.add_rot("cape_3", [(0.0, (0, 0, 0)), (1.35, (2, 0, 0)), (2.0, (2, 0, 0))])
    a_die.add_pos("halo", [(0.0, (0, 0, 0)), (1.4, (0, -9, 6)), (2.0, (0, -11, 7))])

    return m


# =============================================================================
# COMPANION PROP v2: 圣火符文柱 (Octagonal Faceted Gothic Basalt Pillar)
# =============================================================================

def build_holy_flame_pillar_v2() -> MCModel:
    # UV space 128x128 -> 256x256 PNG (32px/block crisp pixel art!)
    m = MCModel("prop_holy_flame_pillar", uv_w=128, uv_h=128, tex_scale=2)
    root = m.root

    base = root.add_bone("base", origin=(0, 0, 0), color_idx=1)
    # Stepped octagonal-feel dark basalt plinth (dual 0/45 deg rotated plinth blocks!)
    base.add_cube("plinth_low", (-7, 0, -7), (7, 3, 7), material="pillar_stone_v2", color_idx=1)
    base.add_cube("plinth_oct", (-6, 0, -6), (6, 3, 6), material="pillar_stone_v2", rot=(0, 45, 0), pivot=(0, 1.5, 0), color_idx=1)
    base.add_cube("plinth_mid", (-6, 3, -6), (6, 6, 6), material="pillar_stone_v2", color_idx=1)
    # 4 corner angled iron buttress claws
    for idx_b, ang in enumerate((45, 135, 225, 315)):
        rad = math.radians(ang)
        bx, bz = 6.2 * math.cos(rad), 6.2 * math.sin(rad)
        base.add_cube(
            f"buttress_{idx_b}", (bx - 1, 2, bz - 1), (bx + 1, 10, bz + 1),
            material="obsidian_steel", style={"gold_lip": "top"},
            rot=(0, -ang, 0), pivot=(bx, 6, bz), color_idx=0,
        )

    shaft = base.add_bone("shaft", origin=(0, 6, 0), color_idx=0)
    # Main sculpted fluted basalt column with crisp glowing vertical Gothic runes (un-occluded on all 4 sides!)
    shaft.add_cube("rune_column", (-4.5, 6, -4.5), (4.5, 29, 4.5), material="pillar_stone_v2", style={"runes": True}, color_idx=0)
    # Recessed octagonal corner chamfer ribs (3x21x3 -> diagonal corner radius 4.24 < 4.5, never clips runes!)
    shaft.add_cube("column_chamfer_top", (-4.5, 27, -4.5), (4.5, 29, 4.5), material="dark_under", rot=(0, 45, 0), pivot=(0, 28, 0), color_idx=1)
    shaft.add_cube("column_chamfer_bot", (-4.5, 6, -4.5), (4.5, 8, 4.5), material="dark_under", rot=(0, 45, 0), pivot=(0, 7, 0), color_idx=1)
    # Mid antique-gold iron binding collar
    shaft.add_cube("mid_collar", (-5.5, 16.5, -5.5), (5.5, 18.5, 5.5), material="obsidian_steel", style={"gold_lip": "top"}, color_idx=0)
    shaft.add_cube("mid_collar_oct", (-5, 16.5, -5), (5, 18.5, 5), material="antique_gold", rot=(0, 45, 0), pivot=(0, 17.5, 0), color_idx=2)

    # Flared Gothic Brazier Capital
    shaft.add_cube("capital_neck", (-5.5, 29, -5.5), (5.5, 31, 5.5), material="obsidian_steel", style={"gold_lip": "bot"}, color_idx=0)
    shaft.add_cube("capital_bowl", (-6.5, 31, -6.5), (6.5, 34, 6.5), material="obsidian_steel", style={"gold_lip": "top"}, color_idx=0)
    shaft.add_cube("brazier_embers", (-4.5, 33, -4.5), (4.5, 35, 4.5), material="ember_crystal", color_idx=4)

    # 4 Articulated 2-Segment Curved Gothic Iron Brazier Prongs cradling the Holy Flame Crystal!
    prong_specs = [
        ("prong_n", (0, 33, -6), (-18, 0, 0), (-1.5, 33, -7.5), (1.5, 40, -5.5), (26, 0, 0), (-1, 39.5, -7.5), (1, 44.5, -6.5)),
        ("prong_s", (0, 33, 6), (18, 0, 0), (-1.5, 33, 5.5), (1.5, 40, 7.5), (-26, 0, 0), (-1, 39.5, 6.5), (1, 44.5, 7.5)),
        ("prong_e", (6, 33, 0), (0, 0, -18), (5.5, 33, -1.5), (7.5, 40, 1.5), (0, 0, 26), (6.5, 39.5, -1), (7.5, 44.5, 1)),
        ("prong_w", (-6, 33, 0), (0, 0, 18), (-7.5, 33, -1.5), (-5.5, 40, 1.5), (0, 0, -26), (-7.5, 39.5, -1), (-6.5, 44.5, 1)),
    ]
    for pname, orig, r1, f1, t1, r2, f2, t2 in prong_specs:
        pb = shaft.add_bone(pname, origin=orig, rotation=r1, color_idx=0)
        pb.add_cube(f"{pname}_low", f1, t1, material="obsidian_steel", color_idx=0)
        tip_piv = ((f2[0] + t2[0]) * 0.5, f2[1], (f2[2] + t2[2]) * 0.5)
        pb.add_cube(f"{pname}_tip", f2, t2, material="antique_gold", rot=r2, pivot=tip_piv, color_idx=2)

    # Levitating Rotating Faceted Holy Flame Crystal Core
    crystal = shaft.add_bone("crystal", origin=(0, 40, 0), color_idx=4)
    crystal.add_cube("crystal_core", (-2, 36.5, -2), (2, 43.5, 2), material="ember_crystal", color_idx=4)
    crystal.add_cube("crystal_oct", (-2.5, 37.5, -2.5), (2.5, 42.5, 2.5), material="ember_crystal", rot=(45, 45, 0), pivot=(0, 40, 0), color_idx=4)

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


def make_contact_sheet(images: List[Image.Image], cols: int, pad: int = 12, bg=(10, 10, 15)) -> Image.Image:
    rows = (len(images) + cols - 1) // cols
    w = max(im.width for im in images)
    h = max(im.height for im in images)
    sheet = Image.new("RGB", (cols * w + (cols + 1) * pad, rows * h + (rows + 1) * pad), bg)
    for idx, im in enumerate(images):
        r, c = divmod(idx, cols)
        sheet.paste(im, (pad + c * (w + pad), pad + r * (h + pad)))
    return sheet


def run_build(stage: str):
    os.makedirs(OUT_DIR, exist_ok=True)
    os.makedirs(BAKE_DIR, exist_ok=True)
    java_dir = os.path.join(OUT_DIR, "java")
    anim_json_root = os.path.join(OUT_DIR, "neoforge", "animations", "entity")
    prev_dir = os.path.join(OUT_DIR, "previews")
    os.makedirs(java_dir, exist_ok=True)
    os.makedirs(prev_dir, exist_ok=True)

    # 1. Build & pack both v2 models
    alkas = build_boss_alkas_v2()
    auw, auh = alkas.pack_uvs(pad=1)
    print(f"[Alkas v2] Bones: {len(alkas.all_bones())}, Cubes: {len(alkas.all_cubes())}, UV used: {auw}x{auh} / {alkas.uv_w}x{alkas.uv_h}")

    pillar = build_holy_flame_pillar_v2()
    puw, puh = pillar.pack_uvs(pad=1)
    print(f"[Pillar v2] Bones: {len(pillar.all_bones())}, Cubes: {len(pillar.all_cubes())}, UV used: {puw}x{puh} / {pillar.uv_w}x{pillar.uv_h}")

    # Export Headless Blender Cycles GPU payloads (geometry + exact UVs + all key poses!)
    alkas.export_blender_payload(
        os.path.join(BAKE_DIR, "boss_alkas_blender.json"),
        pose_samples=[
            ("idle", "idle", 0.4),
            ("phase2_ignite", "phase2_ignite", 1.1),
            ("slash_windup", "slash_cleave", 0.50),
            ("slash_cleave", "slash_cleave", 0.78),
            ("charge_rush", "charge_rush", 0.2),
            ("shield_slam", "shield_slam", 0.70),
            ("staggered", "staggered", 0.4),
        ],
    )
    pillar.export_blender_payload(
        os.path.join(BAKE_DIR, "prop_pillar_blender.json"),
        pose_samples=[
            ("active", "idle_active", 0.6),
            ("shatter", "shatter", 0.95),
        ],
    )

    # 2. Paint clean 70/20/10 textures (driven by Blender Cycles GPU AO & Keylight bakes when available!)
    a_ao = os.path.join(BAKE_DIR, "alkas_baked_ao.png")
    a_key = os.path.join(BAKE_DIR, "alkas_baked_key.png")
    p_ao = os.path.join(BAKE_DIR, "pillar_baked_ao.png")
    p_key = os.path.join(BAKE_DIR, "pillar_baked_key.png")
    has_bakes = os.path.exists(a_ao) and os.path.exists(a_key)
    print(f"[Textures] Using Blender Cycles GPU AO/Keylight Bakes: {has_bakes}")

    diff_a, emis_a = alkas.build_textures(make_v2_face_painter(alkas, a_ao if has_bakes else None, a_key if has_bakes else None))
    diff_a.save(os.path.join(OUT_DIR, "boss_alkas.png"))
    emis_a.save(os.path.join(OUT_DIR, "boss_alkas_emissive.png"))
    alkas.export_bbmodel(os.path.join(OUT_DIR, "boss_alkas.bbmodel"), diff_a, emis_a)

    diff_p, emis_p = pillar.build_textures(make_v2_face_painter(pillar, p_ao if os.path.exists(p_ao) else None, p_key if os.path.exists(p_key) else None))
    diff_p.save(os.path.join(OUT_DIR, "prop_holy_flame_pillar.png"))
    emis_p.save(os.path.join(OUT_DIR, "prop_holy_flame_pillar_emissive.png"))
    pillar.export_bbmodel(os.path.join(OUT_DIR, "prop_holy_flame_pillar.bbmodel"), diff_p, emis_p)

    # 3. Export strictly MC 26.1.2 / NeoForge 26.1.2 Java + RpgEmissiveLayer + Hot-Reload Animation JSONs!
    java_a = alkas.export_java_layer_code(
        package_name="com.mcplugins.rpg",
        class_prefix="BossAlkas",
        mod_id="rpgmod",
        render_state_class="BossAlkasRenderState",
        has_head_look=True,
        has_emissive=True,
        emit_shared_emissive_layer=True,
        shadow_radius=1.15,
    )
    for fn, src in java_a.items():
        with open(os.path.join(java_dir, fn), "w", encoding="utf-8") as f:
            f.write(src)

    java_p = pillar.export_java_layer_code(
        package_name="com.mcplugins.rpg",
        class_prefix="HolyFlamePillar",
        mod_id="rpgmod",
        render_state_class="HolyFlamePillarRenderState",
        has_head_look=False,
        has_emissive=True,
        emit_shared_emissive_layer=False,
        shadow_radius=0.75,
    )
    for fn, src in java_p.items():
        with open(os.path.join(java_dir, fn), "w", encoding="utf-8") as f:
            f.write(src)

    alkas.export_neoforge_animation_jsons(os.path.join(anim_json_root, "boss_alkas"))
    pillar.export_neoforge_animation_jsons(os.path.join(anim_json_root, "prop_holy_flame_pillar"))

    # 4. Atlas QA sheet (Diffuse + Baked AO + Emissive)
    def atlas_card(img: Image.Image, label: str) -> Image.Image:
        card = Image.new("RGB", (img.width + 20, img.height + 44), (16, 15, 22))
        bg = Image.new("RGBA", img.size, (22, 22, 30, 255))
        comp = Image.alpha_composite(bg, img.convert("RGBA")).convert("RGB")
        card.paste(comp, (10, 34))
        d = ImageDraw.Draw(card)
        d.text((14, 10), label, fill=(238, 220, 186))
        return card

    atlas_panels = [
        atlas_card(diff_a, "v2 CLEAN 70/20/10 DIFFUSE (512x512 = 32px/block)"),
        atlas_card(emis_a, "v2 FOCUSED EMISSIVE GLOW LAYER (512x512)"),
    ]
    if has_bakes:
        atlas_panels.insert(1, atlas_card(Image.open(a_ao).convert("RGBA"), "COLAB BLENDER CYCLES GPU BAKED AO"))
    make_contact_sheet(atlas_panels, cols=len(atlas_panels)).save(os.path.join(prev_dir, "alkas_texture_atlas.png"))

    # 5. Fast local silhouette sanity check preview (if prebake stage)
    if stage == "prebake":
        anim_map = {a.name: a for a in alkas.animations}
        print("Rendering quick local v2 silhouette sanity check...")
        quick_views = [
            render_model_view(alkas, diff_a, emis_a, 580, 680, (0, 38, -140), (0, 34, 0), 40, title="v2 FRONT SILHOUETTE CHECK"),
            render_model_view(alkas, diff_a, emis_a, 580, 680, (58, 44, -122), (-4, 34, 0), 40, clip=anim_map["idle"], anim_t=0.4, draw_player_ref=True, title="v2 3/4 HERO VS 2.0b PLAYER"),
            render_model_view(alkas, diff_a, emis_a, 580, 680, (24, 54, -66), (0, 48, -2), 38, title="v2 ARMET HELM, HALO & V-CHEST"),
            render_model_view(alkas, diff_a, emis_a, 580, 680, (26, 44, 134), (0, 34, 0), 40, title="v2 BACK WINGS & 5-SEG CLOAK"),
        ]
        make_contact_sheet(quick_views, cols=2).save(os.path.join(prev_dir, "alkas_v2_prebake_check.png"))

    print(f"Stage '{stage}' complete! Outputs in: {OUT_DIR}")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--stage", choices=["prebake", "final"], default="prebake")
    ns = ap.parse_args()
    run_build(ns.stage)
