"""
build_boss_mingyan.py — Complete Ground-Up Sculpt, UV Packer, AO-Driven Texture Composer,
MC 26.1.2 Java/JSON Exporter & QA Pipeline for:
  Boss 2: 裂界双相兽 · 溟炎魔尊 (Rift Sovereign Mingyan — East/West Asymmetric Dual-Phase Beast)

Core Visual & Engineering Spec Compliance:
  1. Predatory semi-bipedal Rift Chimera stance (~69u / 4.3 blocks tall) with heavy
     counterbalancing 5-segment curved armored/skeletal tail (tail_1..5).
  2. ~190-235 strict integer cubes packed cleanly into 256x256 UV -> 512x512 PNG (32px/block, ZERO overlap).
  3. Extreme Left-Right Asymmetric Dual-Phase Silhouette (Single-model dual-phase support):
       - RIGHT (+X, Western Pyro-Demon): Charred obsidian volcanic armor shoulder ridge,
         fractured blazing curved demon horn, massive lava-cracked smasher claw arm.
       - LEFT (-X, Eastern Yin-Specter): Xuanmo ink & pale ancient demon bone shoulder spikes,
         floating 12-segment patinated bronze/jade spirit ring (specter_ring independent bone),
         tattered Taoist talisman ribbons, elongated spectral cyan bone claw arm.
       - CORE & HEAD: Cracked dual-phase ribcage housing rotating 3D Yin-Yang Dual Core
         (yin_yang_core), predatory sculpted beast head with split eyes (right orange / left cyan)
         and articulated lower jaw (ZERO blocky human face!).
       - NeoForge PartEntity Sockets: socket_head, socket_torso, socket_claw_r, socket_claw_l.
  4. 10 ARPG Keyframe Animations:
       idle, walk, flame_slam, magma_sweep, specter_ring, soul_barrage,
       phase_shift, rift_rampage, staggered, death.
  5. MC 26.1.2 / NeoForge 26.1.2 Runtime Exports:
       Package com.realmbridge.rpg, Mod ID realmbridge, RpgEmissiveLayer, no redundant resetPose(),
       explicit AnimationState#copyFrom, procedural yin_yang_core & specter_ring World-Tick spin,
       plus 10 hot-reloadable neoforge/animations/entity/boss_mingyan/*.json files.
"""

from __future__ import annotations

import argparse
import json
import math
import os
import sys
from typing import Dict, List, Tuple

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from mc_model_kit import MCModel, render_model_view
from tex_painter_mingyan import make_mingyan_face_painter


WORKSPACE_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT_DIR = os.path.join(WORKSPACE_ROOT, "assets", "models", "boss_mingyan")
BAKE_DIR = os.path.join(OUT_DIR, "blender_bakes")


# =============================================================================
# BOSS 2: 裂界双相兽 · 溟炎魔尊 (Asymmetric Dual-Phase Semi-Bipedal Rift Beast)
# =============================================================================

def build_boss_mingyan() -> MCModel:
    # UV space 256x256 -> 512x512 PNG (32px/block crisp pixel art, zero overlap!)
    m = MCModel("boss_mingyan", uv_w=256, uv_h=256, tex_scale=2)
    root = m.root

    # -------------------------------------------------------------------------
    # 1. PELVIS & DIGITIGRADE PREDATORY BEAST LEGS (y = 0..29u, Grounded at Y=0!)
    # -------------------------------------------------------------------------
    # Pelvis grounded so digitigrade soles sit flush at Y = 0.0!
    pelvis = root.add_bone("pelvis", origin=(0, 25.2, 4), color_idx=1)

    # Split Dual-Phase Pelvic Core (Right charred obsidian / Left Xuanmo hide + pale ilium crest)
    pelvis.add_cube("pelvis_core_r", (0, 22.2, 0), (6, 28.2, 8), material="charred_flesh_r", style={"seams": 1}, color_idx=4)
    pelvis.add_cube("pelvis_core_l", (-6, 22.2, 0), (0, 28.2, 8), material="xuanmo_flesh", style={"seams": 1}, color_idx=3)
    # Right (+X) heavy volcanic hip guard & dark gold belt plate
    pelvis.add_cube("hip_plate_r", (5, 21.2, -1), (8, 28.2, 8), material="obsidian_lava_plate", style={"trim_lip": "gold_top"}, rot=(0, -8, -12), pivot=(6, 27.2, 3.5), color_idx=4)
    pelvis.add_cube("hip_fauld_r", (0.5, 20.2, -2), (6.5, 25.2, 0), material="obsidian_lava_plate", style={"trim_lip": "gold_bot"}, rot=(12, -10, 0), pivot=(3.5, 25.2, -1), color_idx=4)
    # Left (-X) pale demon bone ilium ridge + ancient bronze-jade waist clasp
    pelvis.add_cube("hip_bone_l", (-8, 22.2, -1), (-5, 29.2, 8), material="pale_demon_bone", rot=(0, 10, 14), pivot=(-6, 27.2, 3.5), color_idx=3)
    pelvis.add_cube("hip_clasp_l", (-5.5, 22.7, -2), (-0.5, 25.7, 0), material="ancient_bronze_jade", rot=(8, 10, 0), pivot=(-3, 24.2, -1), color_idx=2)
    # Central Rift Belt Keystone
    pelvis.add_cube("pelvis_keystone", (-1, 22.2, -2.5), (1, 26.2, -0.5), material="demon_gold", color_idx=2)

    # Flowing Front-Left Talisman Loin Banner (hangs cleanly between legs & left hip, clear of thighs!)
    loin_1 = pelvis.add_bone("loin_ribbon_1", origin=(-3.0, 22.7, -2.2), rotation=(12, 8, 4), color_idx=5)
    loin_1.add_cube("loin_seg1", (-5.0, 13.7, -2.7), (-1.0, 22.7, -1.7), material="talisman_ribbon", style={"seal_mode": "vermilion", "double_sided": True}, color_idx=5)
    loin_2 = loin_1.add_bone("loin_ribbon_2", origin=(-3.0, 13.7, -2.2), rotation=(8, 0, 2), color_idx=5)
    loin_2.add_cube("loin_seg2", (-5.0, 4.7, -2.7), (-1.0, 13.7, -1.7), material="talisman_ribbon", style={"seal_mode": "vermilion", "tattered": True, "double_sided": True}, color_idx=5)

    # --- RIGHT LEG (+X · PYRO-DEMON DIGITIGRADE BEAST LEG, GROUNDED Y=0.0!) ---
    r_leg = pelvis.add_bone("right_leg", origin=(8.0, 23.7, 4.0), rotation=(26, -6, 6), color_idx=4)
    r_leg.add_cube("r_thigh_core", (5.5, 11.2, 0.5), (11.5, 24.2, 7.5), material="charred_flesh_r", style={"seams": 2}, color_idx=4)
    r_leg.add_cube("r_thigh_armor", (6.5, 13.2, -0.5), (12.5, 24.2, 6.5), material="obsidian_lava_plate", style={"lava_veins": "north", "trim_lip": "gold_top"}, rot=(0, -6, -6), pivot=(9.5, 23.2, 3.0), color_idx=4)
    r_leg.add_cube("r_thigh_spike", (11.5, 19.2, 2.0), (13.5, 25.2, 4.0), material="obsidian_lava_plate", rot=(0, 0, -28), pivot=(12.0, 20.2, 3.0), color_idx=4)

    r_shin = r_leg.add_bone("right_shin", origin=(8.5, 11.2, 4.0), rotation=(-50, 0, -4), color_idx=4)
    r_shin.add_cube("r_knee_plate", (6.0, 9.7, 0.0), (11.0, 14.7, 4.0), material="obsidian_lava_plate", style={"trim_lip": "gold_top"}, rot=(22, 0, 0), pivot=(8.5, 11.7, 2.0), color_idx=4)
    r_shin.add_cube("r_knee_spike", (7.5, 12.2, -2.0), (9.5, 16.2, 1.0), material="magma_claw", style={"glow_dir": "up", "glow_ratio": 0.30}, rot=(36, 0, 0), pivot=(8.5, 12.7, 0.0), color_idx=4)
    r_shin.add_cube("r_shin_core", (6.0, -0.3, 1.5), (11.0, 11.7, 6.5), material="obsidian_lava_plate", style={"seams": 2}, color_idx=4)
    r_shin.add_cube("r_calf_spur", (7.5, 3.2, 6.0), (9.5, 9.2, 8.0), material="demon_gold", rot=(-24, 0, 0), pivot=(8.5, 5.2, 6.5), color_idx=2)

    r_foot = r_shin.add_bone("right_foot", origin=(8.5, 0.2, 4.0), rotation=(24, 0, -2), color_idx=4)
    r_foot.add_cube("r_foot_pad", (5.5, -2.3, -1.5), (11.5, 1.7, 6.5), material="obsidian_lava_plate", color_idx=4)
    for idx_t, (tx, tyaw) in enumerate(((5.5, 14), (8.0, 0), (10.5, -14))):
        r_foot.add_cube(f"r_toe_{idx_t}", (tx - 0.5, -2.3, -6.5), (tx + 1.5, 0.7, -1.5), material="magma_claw", style={"glow_dir": "down", "glow_ratio": 0.24}, rot=(4, tyaw, 0), pivot=(tx + 0.5, -0.8, -1.5), color_idx=4)
    r_foot.add_cube("r_heel_claw", (7.5, -1.3, 6.0), (9.5, 0.7, 9.0), material="obsidian_lava_plate", rot=(-14, 0, 0), pivot=(8.5, -0.3, 6.5), color_idx=4)

    # --- LEFT LEG (-X · YIN-SPECTER DIGITIGRADE BEAST LEG, GROUNDED Y=0.0!) ---
    l_leg = pelvis.add_bone("left_leg", origin=(-8.0, 23.7, 4.0), rotation=(26, 6, -6), color_idx=3)
    l_leg.add_cube("l_thigh_core", (-11.5, 11.2, 0.5), (-5.5, 24.2, 7.5), material="xuanmo_flesh", style={"seams": 2}, color_idx=3)
    l_leg.add_cube("l_thigh_bone", (-12.5, 13.2, 0.5), (-8.5, 24.2, 5.5), material="pale_demon_bone", rot=(0, 8, 6), pivot=(-9.5, 23.2, 3.0), color_idx=3)
    l_leg.add_cube("l_thigh_spine", (-13.5, 18.2, 2.5), (-11.5, 25.2, 4.5), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.26}, rot=(0, 0, 26), pivot=(-12.0, 20.2, 3.5), color_idx=3)

    l_shin = l_leg.add_bone("left_shin", origin=(-8.5, 11.2, 4.0), rotation=(-50, 0, 4), color_idx=3)
    l_shin.add_cube("l_knee_bone", (-11.0, 9.7, 0.0), (-6.0, 14.7, 4.0), material="pale_demon_bone", rot=(20, 0, 0), pivot=(-8.5, 11.7, 2.0), color_idx=3)
    l_shin.add_cube("l_knee_horn", (-9.5, 12.2, -2.5), (-7.5, 17.2, 0.5), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.28}, rot=(34, 0, 0), pivot=(-8.5, 12.7, 0.0), color_idx=3)
    l_shin.add_cube("l_shin_core", (-10.5, -0.3, 2.0), (-6.5, 11.7, 6.0), material="xuanmo_flesh", style={"seams": 2}, color_idx=3)
    l_shin.add_cube("l_shin_bone_front", (-10.0, 1.2, 0.5), (-7.0, 11.2, 2.5), material="pale_demon_bone", color_idx=3)
    l_shin.add_cube("l_ankle_jade", (-11.5, 0.7, 1.0), (-5.5, 2.7, 7.0), material="ancient_bronze_jade", style={"ring_glow": False}, color_idx=2)

    l_foot = l_shin.add_bone("left_foot", origin=(-8.5, 0.2, 4.0), rotation=(24, 0, 2), color_idx=3)
    l_foot.add_cube("l_foot_pad", (-11.0, -2.3, -1.5), (-6.0, 1.7, 6.5), material="xuanmo_flesh", color_idx=3)
    for idx_t, (tx, tyaw) in enumerate(((-11.5, 14), (-9.0, 0), (-6.5, -14))):
        l_foot.add_cube(f"l_toe_{idx_t}", (tx - 0.5, -2.3, -7.5), (tx + 1.5, 0.7, -1.5), material="pale_demon_bone", style={"yin_tip": "down", "glow_ratio": 0.22}, rot=(4, tyaw, 0), pivot=(tx + 0.5, -0.8, -1.5), color_idx=3)
    l_foot.add_cube("l_heel_bone", (-9.5, -1.3, 6.0), (-7.5, 0.7, 9.0), material="pale_demon_bone", rot=(-14, 0, 0), pivot=(-8.5, -0.3, 6.5), color_idx=3)

    # -------------------------------------------------------------------------
    # 2. 5-SEGMENT CURVED DUAL-PHASE COUNTERBALANCING RIFT TAIL (tail_1..5)
    # -------------------------------------------------------------------------
    # Sweeps gracefully down then curves upward & outward into a twin-pronged Rift Tail!
    t1 = pelvis.add_bone("tail_1", origin=(0, 24.5, 8.0), rotation=(24, 0, 0), color_idx=1)
    t1.add_cube("tail_1_r", (0, 20.5, 8.0), (5.0, 27.5, 18.0), material="obsidian_lava_plate", style={"lava_veins": "up,east"}, color_idx=4)
    t1.add_cube("tail_1_l", (-5.0, 20.5, 8.0), (0, 27.5, 18.0), material="xuanmo_flesh", color_idx=3)
    t1.add_cube("tail_1_bone_l", (-5.5, 22.5, 9.0), (-3.5, 28.5, 17.0), material="pale_demon_bone", rot=(0, 0, 12), pivot=(-4.5, 25.5, 13.0), color_idx=3)
    t1.add_cube("tail_1_spine_r", (1.0, 27.0, 10.0), (3.0, 32.0, 14.0), material="obsidian_lava_plate", rot=(-22, 0, -14), pivot=(2.0, 27.0, 12.0), color_idx=4)
    t1.add_cube("tail_1_spine_l", (-3.0, 27.0, 11.0), (-1.0, 33.0, 15.0), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.45}, rot=(-26, 0, 14), pivot=(-2.0, 27.0, 13.0), color_idx=3)

    t2 = t1.add_bone("tail_2", origin=(0, 24.0, 17.5), rotation=(10, 4, 0), color_idx=1)
    t2.add_cube("tail_2_r", (0, 21.0, 17.5), (4.0, 27.0, 27.5), material="obsidian_lava_plate", style={"seams": 2}, color_idx=4)
    t2.add_cube("tail_2_l", (-4.0, 21.0, 17.5), (0, 27.0, 27.5), material="xuanmo_flesh", color_idx=3)
    t2.add_cube("tail_2_bone_l", (-4.5, 22.5, 18.5), (-2.5, 27.5, 26.5), material="pale_demon_bone", color_idx=3)
    t2.add_cube("tail_2_spine_r", (0.5, 26.5, 20.0), (2.5, 31.5, 23.0), material="magma_claw", style={"glow_dir": "up", "glow_ratio": 0.45}, rot=(-24, 0, -16), pivot=(1.5, 26.5, 21.5), color_idx=4)
    t2.add_cube("tail_2_spine_l", (-2.5, 26.5, 21.0), (-0.5, 32.5, 24.0), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.50}, rot=(-28, 0, 16), pivot=(-1.5, 26.5, 22.5), color_idx=3)

    t3 = t2.add_bone("tail_3", origin=(0, 24.0, 27.0), rotation=(-22, 6, 0), color_idx=1)
    t3.add_cube("tail_3_core", (-2.5, 21.5, 27.0), (2.5, 26.5, 37.0), material="xuanmo_flesh", color_idx=1)
    t3.add_cube("tail_3_plate_r", (0.5, 22.5, 27.5), (3.5, 26.5, 36.5), material="obsidian_lava_plate", style={"lava_veins": "east"}, color_idx=4)
    t3.add_cube("tail_3_fin_r", (0.5, 26.0, 29.0), (1.5, 32.0, 35.0), material="rift_energy_fin", style={"phase": "pyro", "double_sided": True}, rot=(-16, 0, -18), pivot=(1.0, 26.0, 32.0), color_idx=4)
    t3.add_cube("tail_3_fin_l", (-1.5, 26.0, 29.0), (-0.5, 33.0, 35.0), material="rift_energy_fin", style={"phase": "yin", "double_sided": True}, rot=(-18, 0, 18), pivot=(-1.0, 26.0, 32.0), color_idx=3)

    t4 = t3.add_bone("tail_4", origin=(0, 24.0, 36.5), rotation=(-24, -6, 0), color_idx=1)
    t4.add_cube("tail_4_core", (-2.0, 22.0, 36.5), (2.0, 26.0, 45.5), material="obsidian_lava_plate", color_idx=1)
    t4.add_cube("tail_4_bone_l", (-2.5, 22.5, 37.0), (-0.5, 25.5, 45.0), material="pale_demon_bone", color_idx=3)
    t4.add_cube("tail_4_fin_r", (0.5, 25.5, 38.0), (1.5, 32.5, 44.0), material="rift_energy_fin", style={"phase": "pyro", "double_sided": True}, rot=(-14, 0, -20), pivot=(1.0, 25.5, 41.0), color_idx=4)
    t4.add_cube("tail_4_fin_l", (-1.5, 25.5, 38.0), (-0.5, 33.5, 44.0), material="rift_energy_fin", style={"phase": "yin", "double_sided": True}, rot=(-16, 0, 20), pivot=(-1.0, 25.5, 41.0), color_idx=3)

    t5 = t4.add_bone("tail_5", origin=(0, 24.0, 45.0), rotation=(-18, -8, 0), color_idx=4)
    t5.add_cube("tail_5_stem", (-1.5, 22.5, 45.0), (1.5, 25.5, 51.0), material="ancient_bronze_jade", color_idx=2)
    # Twin Forked Rift Tail Blades (Right Pyro Hook + Left Yin Spirit Scythe!)
    t5.add_cube("tail_tip_pyro", (1.0, 23.0, 49.0), (3.0, 26.0, 58.0), material="magma_claw", style={"glow_dir": "up", "glow_ratio": 0.65}, rot=(8, -20, 0), pivot=(1.5, 24.5, 49.5), color_idx=4)
    t5.add_cube("tail_tip_yin", (-3.0, 23.0, 49.0), (-1.0, 26.0, 59.0), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.65}, rot=(8, 22, 0), pivot=(-1.5, 24.5, 49.5), color_idx=3)
    t5.add_cube("tail_fin_center", (-0.5, 25.0, 46.0), (0.5, 32.0, 54.0), material="rift_energy_fin", style={"phase": "yin", "double_sided": True}, rot=(-22, 0, 0), pivot=(0.0, 25.0, 50.0), color_idx=3)

    # -------------------------------------------------------------------------
    # 3. HUNCHING PREDATORY DUAL-PHASE TORSO + YIN-YANG CORE + SOCKET_TORSO
    # -------------------------------------------------------------------------
    # Forward predatory hunch (-rot_x tilts upper torso forward toward -Z!)
    torso = pelvis.add_bone("torso", origin=(0, 28, 4), rotation=(-18, 0, 0), color_idx=0)
    # NeoForge PartEntity socket bone for torso hitbox / VFX anchor
    torso.add_bone("socket_torso", origin=(0, 41, 1.0), color_idx=2)

    # Tapered Predatory Beast Waist / Abdomen (12u narrow waist expanding into massive 22u chest!)
    torso.add_cube("abdomen_r", (0, 28, 0.5), (6, 36, 7.5), material="charred_flesh_r", style={"seams": 2, "lava_veins": "east"}, color_idx=4)
    torso.add_cube("abdomen_l", (-6, 28, 0.5), (0, 36, 7.5), material="xuanmo_flesh", style={"seams": 2}, color_idx=3)
    # Stepped abdominal ribs: Right volcanic carapace lames vs Left pale demon bone ribs!
    for idx_ab, y_ab in enumerate((29.5, 32.5)):
        torso.add_cube(f"ab_plate_r_{idx_ab}", (1.0, y_ab, -1.2), (6.0, y_ab + 2.0, 0.8), material="obsidian_lava_plate", rot=(-6, -18, -8), pivot=(1.0, y_ab + 1.0, -0.2), color_idx=4)
        torso.add_cube(f"ab_rib_l_{idx_ab}", (-6.0, y_ab, -1.2), (-1.0, y_ab + 2.0, 0.8), material="pale_demon_bone", rot=(-6, 18, 8), pivot=(-1.0, y_ab + 1.0, -0.2), color_idx=3)

    # Massive Broad Upper Rift Chest Backing (20u wide inner thorax housing the recessed Yin-Yang Core!)
    torso.add_cube("thorax_back_r", (0, 36, 1.0), (10, 51, 9.0), material="charred_flesh_r", style={"seams": 1}, color_idx=4)
    torso.add_cube("thorax_back_l", (-10, 36, 1.0), (0, 51, 9.0), material="xuanmo_flesh", style={"seams": 1}, color_idx=3)

    # RIGHT (+X) CRACKED OBSIDIAN-LAVA CHEST CARAPACE (frames right side of Yin-Yang Core!)
    torso.add_cube(
        "chest_carapace_r1", (3.5, 38.0, -4.0), (11.5, 50.0, 1.0),
        material="obsidian_lava_plate", style={"lava_veins": "north", "inner_pyro_glow": True, "seams": 2},
        rot=(-8, -22, -6), pivot=(3.5, 44.0, -1.5), color_idx=4,
    )
    torso.add_cube(
        "chest_carapace_r2", (4.0, 48.0, -3.5), (12.0, 52.0, 2.5),
        material="obsidian_lava_plate", style={"trim_lip": "gold_top"},
        rot=(10, -16, -12), pivot=(4.5, 50.0, -0.5), color_idx=4,
    )
    # 2 Curved Obsidian Volcanic Rib-Claws gripping the right edge of the Yin-Yang Core
    torso.add_cube("core_claw_r_up", (2.0, 44.5, -5.2), (6.0, 46.5, -3.2), material="obsidian_lava_plate", style={"trim_lip": "gold_top"}, rot=(0, -28, 16), pivot=(4.5, 45.5, -4.2), color_idx=4)
    torso.add_cube("core_claw_r_dn", (2.0, 38.5, -5.2), (6.0, 40.5, -3.2), material="obsidian_lava_plate", style={"trim_lip": "gold_bot"}, rot=(0, -28, -16), pivot=(4.5, 39.5, -4.2), color_idx=4)

    # LEFT (-X) EASTERN PALE DEMON BONE RIBCAGE & BRONZE-JADE BINDINGS (frames left side of Yin-Yang Core!)
    torso.add_cube(
        "chest_flank_l", (-11.0, 38.0, -2.5), (-4.0, 50.0, 2.5),
        material="xuanmo_flesh", style={"seams": 2},
        rot=(-6, 20, 6), pivot=(-4.0, 44.0, 0.0), color_idx=3,
    )
    # 4 Sculpted Pale Demon Bone Rib Arches curving around the left chest!
    for idx_r, (ry, rz_tilt, rx_len) in enumerate(((47.5, 16, 7), (44.0, 10, 8), (40.5, 4, 8), (37.0, -6, 6))):
        torso.add_cube(
            f"chest_rib_l_{idx_r}", (-3.5 - rx_len, ry, -4.8), (-3.5, ry + 2.0, -2.8),
            material="pale_demon_bone", style={"inner_yin_glow": idx_r in (1, 2)},
            rot=(0, 24, rz_tilt), pivot=(-3.5, ry + 1.0, -3.8), color_idx=3,
        )
    # Ancient patinated bronze clavicle lock on left chest top
    torso.add_cube("clavicle_jade_l", (-10.5, 48.5, -3.0), (-2.5, 51.5, 2.0), material="ancient_bronze_jade", rot=(8, 16, 12), pivot=(-3.5, 50.0, -0.5), color_idx=2)

    # *** ROTATING 3D 「阴阳双生核」 (yin_yang_core) EMBEDDED DEEP IN THE RIFT CHEST ***
    core = torso.add_bone("yin_yang_core", origin=(0.0, 42.5, -3.0), rotation=(0, 0, 0), color_idx=2)
    # Central Split Taiji Jewel (Crisp red-orange vs cyan split!)
    core.add_cube("core_taiji_orb", (-2.0, 40.5, -4.8), (2.0, 44.5, -2.8), material="yin_yang_orb", color_idx=2)
    # Swirling 3D Interlocking Pyro-Yang (+X/top) & Yin-Specter (-X/bot) Spiral Crescent Halves (clean dark gap!)
    core.add_cube("core_yang_arc1", (2.2, 42.0, -4.4), (4.2, 46.0, -3.4), material="yin_yang_core_pyro", rot=(0, 0, 24), pivot=(3.2, 44.0, -3.9), color_idx=4)
    core.add_cube("core_yang_arc2", (-0.5, 45.0, -4.4), (3.5, 47.0, -3.4), material="yin_yang_core_pyro", rot=(0, 0, -16), pivot=(1.5, 46.0, -3.9), color_idx=4)
    core.add_cube("core_yin_arc1", (-4.2, 39.0, -4.4), (-2.2, 43.0, -3.4), material="yin_yang_core_yin", rot=(0, 0, 24), pivot=(-3.2, 41.0, -3.9), color_idx=3)
    core.add_cube("core_yin_arc2", (-3.5, 38.0, -4.4), (0.5, 40.0, -3.4), material="yin_yang_core_yin", rot=(0, 0, -16), pivot=(-1.5, 39.0, -3.9), color_idx=3)
    # Sculpted Outer Octagonal Bronze-Jade Containment Frame rotating with the core
    for idx_c, ang in enumerate((0, 90, 180, 270)):
        rad = math.radians(ang)
        cx_r = 4.6 * math.cos(rad)
        cy_r = 42.5 + 4.6 * math.sin(rad)
        core.add_cube(
            f"core_ring_seg_{idx_c}",
            (cx_r - 0.5, cy_r - 2.0, -4.1),
            (cx_r + 0.5, cy_r + 2.0, -3.1),
            material="ancient_bronze_jade", inflate=-0.10,
            rot=(0, 0, ang), pivot=(cx_r, cy_r, -3.6), color_idx=2,
        )

    # ASYMMETRIC DORSAL BACK RIDGES (Right Volcanic Obsidian Spikes vs Left Pale Crescent Bone Spines!)
    for idx_s, (sy, sz, h_s, pitch) in enumerate(((49.0, 8.5, 8, -28), (43.5, 9.0, 7, -38), (38.0, 8.5, 6, -46))):
        torso.add_cube(
            f"dorsal_pyro_spine_{idx_s}", (2.5, sy, sz - 1.5), (5.5, sy + h_s, sz + 1.5),
            material="obsidian_lava_plate",
            rot=(pitch, 0, -16), pivot=(4.0, sy, sz), color_idx=4,
        )
        torso.add_cube(
            f"dorsal_pyro_tip_{idx_s}", (3.0, sy + h_s - 1.0, sz - 1.0), (5.0, sy + h_s + 2.0, sz + 1.0),
            material="magma_claw", style={"glow_dir": "up", "glow_ratio": 0.45},
            rot=(pitch - 6, 0, -18), pivot=(4.0, sy, sz), color_idx=4,
        )
    for idx_s, (sy, sz, h_s, pitch) in enumerate(((50.0, 8.5, 9, -24), (44.5, 9.0, 8, -34), (39.0, 8.5, 7, -44), (34.0, 8.0, 6, -52))):
        torso.add_cube(
            f"dorsal_yin_bone_{idx_s}", (-4.5, sy, sz - 1.0), (-2.5, sy + h_s, sz + 1.0),
            material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.28},
            rot=(pitch, 0, 18), pivot=(-3.5, sy, sz), color_idx=3,
        )

    # ASYMMETRIC SHOULDER RIDGES (Right Tapered Volcanic Fortress vs Left Tapered Curved Pale Demon Bone Spires!)
    # Right (+X) Towering Volcanic Obsidian Shoulder Fortress
    torso.add_cube("r_shoulder_fort_1", (8.5, 48.0, -3.0), (17.5, 53.0, 7.0), material="obsidian_lava_plate", style={"lava_veins": "north,east", "trim_lip": "gold_top"}, rot=(0, -8, -16), pivot=(10.0, 50.0, 2.0), color_idx=4)
    torso.add_cube("r_shoulder_fort_2", (12.0, 51.0, -2.0), (20.0, 55.0, 6.0), material="obsidian_lava_plate", style={"trim_lip": "gold_top"}, rot=(4, -12, -26), pivot=(13.0, 52.0, 2.0), color_idx=4)
    # Tapered 3-tier jagged volcanic shoulder horn (3x5x3 -> 2x4x2 -> 1x4x1 sharp!)
    rsh1 = torso.add_bone("r_shoulder_horn_b", origin=(16.0, 54.5, 2.0), rotation=(-12, 0, -28), color_idx=4)
    rsh1.add_cube("r_shoulder_horn_base", (14.5, 54.0, 0.5), (17.5, 59.0, 3.5), material="obsidian_lava_plate", color_idx=4)
    rsh1.add_cube("r_shoulder_horn_mid", (15.0, 58.5, 1.0), (17.0, 62.5, 3.0), material="obsidian_lava_plate", rot=(-8, 0, 10), pivot=(16.0, 58.5, 2.0), color_idx=4)
    rsh1.add_cube("r_shoulder_horn_tip", (15.5, 62.0, 1.5), (16.5, 66.0, 2.5), material="magma_claw", style={"glow_dir": "up", "glow_ratio": 0.52}, rot=(-14, 0, 16), pivot=(16.0, 62.0, 2.0), color_idx=4)
    torso.add_cube("r_shoulder_horn_2", (11.5, 53.0, 4.0), (13.5, 59.0, 6.0), material="obsidian_lava_plate", rot=(-24, 0, -18), pivot=(12.5, 53.5, 5.0), color_idx=4)

    # Left (-X) Ancient Pale Demon Bone Shoulder Ridge (3 Tapered Curved Razor Bone Spires — ZERO fat tubes!)
    torso.add_cube("l_shoulder_base", (-16.5, 48.0, -2.0), (-8.5, 52.0, 6.0), material="xuanmo_flesh", rot=(0, 8, 14), pivot=(-10.0, 50.0, 2.0), color_idx=3)
    torso.add_cube("l_shoulder_jade", (-14.5, 49.0, -2.5), (-9.5, 52.0, 5.5), material="ancient_bronze_jade", rot=(0, 8, 16), pivot=(-10.0, 50.0, 2.0), color_idx=2)
    for b_idx, (bx, by, bz, rx0, ry0, rz0, h_base, h_tip) in enumerate((
        (-15.0, 51.0, 0.5, -8, 10, 30, 5, 5),
        (-12.5, 52.0, 4.0, -22, 8, 22, 5, 6),
        (-16.5, 48.5, 2.5, -14, 16, 52, 4, 5),
    ), start=1):
        lb = torso.add_bone(f"l_shoulder_bone_b{b_idx}", origin=(bx, by, bz), rotation=(rx0, ry0, rz0), color_idx=3)
        lb.add_cube(f"l_sbone_{b_idx}_base", (bx - 1.0, by, bz - 1.0), (bx + 1.0, by + h_base, bz + 1.0), material="pale_demon_bone", color_idx=3)
        lb.add_cube(
            f"l_sbone_{b_idx}_tip", (bx - 0.5, by + h_base - 0.5, bz - 0.5), (bx + 0.5, by + h_base - 0.5 + h_tip, bz + 0.5),
            material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.42},
            rot=(-14, 0, -12), pivot=(bx, by + h_base, bz), color_idx=3,
        )

    # *** FLOATING EASTERN ANCIENT BRONZE / DARK JADE RING (specter_ring — 14-Seg Continuous Relic Wheel!) ***
    s_ring = torso.add_bone("specter_ring", origin=(-17.5, 58.0, 9.5), rotation=(-6, 16, 12), color_idx=2)
    ring_r = 11.2
    for idx_a in range(14):
        ang = idx_a * (360.0 / 14.0)
        # Deliberate mystical Eastern crescent break near top-inner slot (idx_a == 3)
        if idx_a == 3:
            continue
        rad = math.radians(ang)
        px = -17.5 + ring_r * math.cos(rad)
        py = 58.0 + ring_r * math.sin(rad)
        s_ring.add_cube(
            f"specter_ring_arc_{idx_a}",
            (px - 0.5, py - 2.5, 8.5),
            (px + 0.5, py + 2.5, 10.5),
            material="ancient_bronze_jade", style={"ring_glow": True},
            rot=(0, 0, ang), pivot=(px, py, 9.5), color_idx=2,
        )
    # 4 Outward Ancient Jade Cloud-Thunder Spoke Finials
    for idx_k, ang in enumerate((0, 90, 180, 270)):
        rad = math.radians(ang)
        px = -17.5 + (ring_r + 2.0) * math.cos(rad)
        py = 58.0 + (ring_r + 2.0) * math.sin(rad)
        s_ring.add_cube(
            f"specter_ring_finial_{idx_k}",
            (px - 0.5, py - 1.5, 9.0),
            (px + 0.5, py + 1.5, 10.0),
            material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.35},
            rot=(0, 0, ang - 90.0), pivot=(px, py, 9.5), color_idx=3,
        )

    # *** FLOWING EASTERN TATTERED TAOIST TALISMAN RIBBONS (Sweeping outward clear of tail & visible from front!) ***
    rib1 = torso.add_bone("talisman_ribbon_1", origin=(-16.0, 49.0, 5.5), rotation=(-10, 26, -24), color_idx=5)
    rib1.add_cube("talisman_s1", (-18.0, 38.0, 5.0), (-14.0, 49.0, 6.0), material="talisman_ribbon", style={"seal_mode": "cyan", "double_sided": True}, color_idx=5)
    rib2 = rib1.add_bone("talisman_ribbon_2", origin=(-16.0, 38.0, 5.5), rotation=(-8, 8, -10), color_idx=5)
    rib2.add_cube("talisman_s2", (-18.0, 27.0, 5.0), (-14.0, 38.0, 6.0), material="talisman_ribbon", style={"seal_mode": "cyan", "double_sided": True}, color_idx=5)
    rib3 = rib2.add_bone("talisman_ribbon_3", origin=(-16.0, 27.0, 5.5), rotation=(-8, -4, -6), color_idx=5)
    rib3.add_cube("talisman_s3", (-18.0, 16.0, 5.0), (-14.0, 27.0, 6.0), material="talisman_ribbon", style={"seal_mode": "vermilion", "double_sided": True}, color_idx=5)
    rib4 = rib3.add_bone("talisman_ribbon_4", origin=(-16.0, 16.0, 5.5), rotation=(6, 0, -4), color_idx=5)
    rib4.add_cube("talisman_s4", (-18.0, 6.0, 5.0), (-14.0, 16.0, 6.0), material="talisman_ribbon", style={"seal_mode": "cyan", "tattered": True, "double_sided": True}, color_idx=5)

    # Secondary Shorter Vermilion Talisman Streaming Outward from Left Shoulder Outer Bone
    srib1 = torso.add_bone("talisman_outer_1", origin=(-18.5, 47.0, 2.0), rotation=(-8, 22, -24), color_idx=5)
    srib1.add_cube("talisman_out_s1", (-20.0, 36.0, 1.5), (-17.0, 47.0, 2.5), material="talisman_ribbon", style={"seal_mode": "vermilion", "double_sided": True}, color_idx=5)
    srib2 = srib1.add_bone("talisman_outer_2", origin=(-18.5, 36.0, 2.0), rotation=(-12, 6, -10), color_idx=5)
    srib2.add_cube("talisman_out_s2", (-20.0, 25.0, 1.5), (-17.0, 36.0, 2.5), material="talisman_ribbon", style={"seal_mode": "vermilion", "tattered": True, "double_sided": True}, color_idx=5)

    # -------------------------------------------------------------------------
    # 4. NECK, PREDATORY ASYMMETRIC BEAST HEAD, ARTICULATED JAW, HORNS & SOCKET_HEAD
    # -------------------------------------------------------------------------
    neck = torso.add_bone("neck", origin=(0, 50.5, 2.5), rotation=(-14, 0, 0), color_idx=3)
    neck.add_cube("neck_r", (0, 50.0, -1.5), (5.0, 57.0, 6.5), material="charred_flesh_r", style={"seams": 2}, color_idx=4)
    neck.add_cube("neck_l", (-5.0, 50.0, -1.5), (0, 57.0, 6.5), material="xuanmo_flesh", style={"seams": 2}, color_idx=3)
    neck.add_cube("neck_plate_r", (1.5, 51.0, 4.5), (5.5, 57.0, 7.5), material="obsidian_lava_plate", rot=(-16, 0, -12), pivot=(3.5, 54.0, 6.0), color_idx=4)
    neck.add_cube("neck_bone_l", (-4.0, 52.0, 5.5), (-2.0, 59.0, 7.5), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.40}, rot=(-26, 0, 14), pivot=(-3.0, 53.0, 6.5), color_idx=3)

    # Head counters torso(-18) + neck(-14) = -32 with +30 deg pitch -> predatory forward gaze!
    head = neck.add_bone("head", origin=(0, 56.5, 1.5), rotation=(30, 0, 0), color_idx=3)
    # NeoForge PartEntity head weakpoint socket
    head.add_bone("socket_head", origin=(0, 58.0, -4.5), color_idx=2)

    # Split Asymmetric Sculpted Beast Cranium (100% UNOBSTRUCTED predatory eyes above snout!)
    head.add_cube("skull_pyro_r", (0.0, 56.0, -5.5), (5.0, 63.0, 3.5), material="beast_eye_pyro", color_idx=4)
    head.add_cube("skull_yin_l", (-5.0, 56.0, -5.5), (0.0, 63.0, 3.5), material="beast_eye_yin", color_idx=3)

    # Fierce High-Angled Brow Ridges framing (NEVER blocking!) the glowing split eyes!
    head.add_cube("brow_ridge_r", (0.5, 62.0, -6.8), (6.5, 64.0, -3.8), material="obsidian_lava_plate", style={"trim_lip": "gold_top"}, rot=(-8, -16, -16), pivot=(1.0, 62.5, -5.5), color_idx=4)
    head.add_cube("brow_ridge_l", (-6.5, 62.0, -6.8), (-0.5, 64.0, -3.8), material="pale_demon_bone", rot=(-8, 16, 18), pivot=(-1.0, 62.5, -5.5), color_idx=3)
    head.add_cube("cheek_plate_r", (4.5, 55.5, -4.5), (6.5, 59.5, 1.5), material="obsidian_lava_plate", rot=(0, -14, -10), pivot=(5.0, 57.5, -1.5), color_idx=4)
    head.add_cube("cheek_bone_l", (-6.5, 55.5, -4.5), (-4.5, 59.5, 1.5), material="pale_demon_bone", rot=(0, 14, 12), pivot=(-5.0, 57.5, -1.5), color_idx=3)
    head.add_cube("forehead_crest", (-1.0, 62.5, -5.8), (1.0, 65.5, 2.2), material="ancient_bronze_jade", rot=(-10, 0, 0), pivot=(0, 63.5, -2.0), color_idx=2)

    # Protruding Lower-Profile Predatory Beast Snout (y=56..59 strictly below eye line y=60.5!) + Upper Fangs
    head.add_cube("snout_pyro_r", (0.0, 56.0, -10.5), (4.0, 59.0, -4.5), material="obsidian_lava_plate", rot=(-4, -8, 0), pivot=(0.0, 57.5, -5.5), color_idx=4)
    head.add_cube("snout_yin_l", (-4.0, 56.0, -10.5), (0.0, 59.0, -4.5), material="pale_demon_bone", rot=(-4, 8, 0), pivot=(0.0, 57.5, -5.5), color_idx=3)
    # 4 Razor Upper Predatory Fangs
    head.add_cube("fang_up_r1", (2.5, 53.5, -10.0), (3.5, 56.5, -9.0), material="demon_gold", rot=(10, 0, -6), pivot=(3.0, 56.0, -9.5), color_idx=2)
    head.add_cube("fang_up_r2", (1.0, 54.0, -10.5), (2.0, 56.0, -9.5), material="demon_gold", color_idx=2)
    head.add_cube("fang_up_l1", (-3.5, 53.5, -10.0), (-2.5, 56.5, -9.0), material="pale_demon_bone", rot=(10, 0, 6), pivot=(-3.0, 56.0, -9.5), color_idx=3)
    head.add_cube("fang_up_l2", (-2.0, 54.0, -10.5), (-1.0, 56.0, -9.5), material="pale_demon_bone", color_idx=3)

    # Articulated Predatory Lower Jaw (rot_x < 0 drops jaw OPEN to roar!)
    jaw = head.add_bone("jaw", origin=(0, 55.5, -3.5), rotation=(-8, 0, 0), color_idx=1)
    jaw.add_cube("jaw_r", (0.0, 53.5, -10.0), (4.0, 56.5, -3.0), material="obsidian_lava_plate", color_idx=4)
    jaw.add_cube("jaw_l", (-4.0, 53.5, -10.0), (0.0, 56.5, -3.0), material="pale_demon_bone", color_idx=3)
    jaw.add_cube("jaw_chin_spike", (-1.0, 52.0, -11.0), (1.0, 54.0, -8.0), material="obsidian_lava_plate", rot=(-18, 0, 0), pivot=(0.0, 53.5, -9.5), color_idx=4)
    jaw.add_cube("fang_dn_r", (2.0, 55.5, -9.5), (3.0, 57.5, -8.5), material="demon_gold", color_idx=2)
    jaw.add_cube("fang_dn_l", (-3.0, 55.5, -9.5), (-2.0, 57.5, -8.5), material="pale_demon_bone", color_idx=3)
    # Recessed Glowing Throat Maw Core (visible when roaring!)
    jaw.add_cube("maw_glow_r", (0.0, 55.0, -7.5), (2.0, 56.0, -4.5), material="yin_yang_core_pyro", color_idx=4)
    jaw.add_cube("maw_glow_l", (-2.0, 55.0, -7.5), (0.0, 56.0, -4.5), material="yin_yang_core_yin", color_idx=3)

    # *** RIGHT (+X): MASSIVE FRACTURED CURVED WESTERN DEMON HORN (Blazing Molten Break!) ***
    rh1 = head.add_bone("horn_pyro_1", origin=(4.2, 61.5, -1.0), rotation=(-14, -18, -50), color_idx=4)
    rh1.add_cube("horn_pyro_s1", (3.2, 61.0, -2.5), (6.2, 67.0, 0.5), material="demon_horn", color_idx=4)
    rh2 = rh1.add_bone("horn_pyro_2", origin=(4.7, 66.5, -1.0), rotation=(-22, -8, 28), color_idx=4)
    rh2.add_cube("horn_pyro_s2", (3.2, 66.0, -2.5), (6.2, 72.0, 0.5), material="demon_horn", color_idx=4)
    # Jagged Fractured Molten Horn Tip (shorter, brutal broken silhouette glowing fiercely!)
    rh3 = rh2.add_bone("horn_pyro_3", origin=(4.7, 71.5, -1.0), rotation=(-16, 0, 22), color_idx=4)
    rh3.add_cube("horn_pyro_break", (3.7, 71.0, -2.0), (5.7, 75.0, 0.0), material="demon_horn", style={"fractured_tip": True}, color_idx=4)

    # *** LEFT (-X): LONG SWEPT EASTERN PALE DEMON BONE HORN (Intact Sovereign Antler/Oni Arc!) ***
    lh1 = head.add_bone("horn_yin_1", origin=(-4.2, 61.5, -0.5), rotation=(18, 16, 42), color_idx=3)
    lh1.add_cube("horn_yin_s1", (-5.7, 61.0, -1.5), (-3.7, 67.0, 0.5), material="pale_demon_bone", color_idx=3)
    lh1.add_cube("horn_yin_ring", (-6.2, 63.0, -2.0), (-3.2, 64.0, 1.0), material="ancient_bronze_jade", color_idx=2)
    lh2 = lh1.add_bone("horn_yin_2", origin=(-4.7, 66.5, -0.5), rotation=(22, 8, -22), color_idx=3)
    lh2.add_cube("horn_yin_s2", (-5.7, 66.0, -1.5), (-3.7, 73.0, 0.5), material="pale_demon_bone", color_idx=3)
    # Elegant forked antler tine + soaring luminous cyan tip!
    lh2.add_cube("horn_yin_tine", (-6.2, 68.5, -1.5), (-5.2, 73.5, -0.5), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.45}, rot=(-26, 0, 32), pivot=(-5.2, 69.0, -1.0), color_idx=3)
    lh3 = lh2.add_bone("horn_yin_3", origin=(-4.7, 72.5, -0.5), rotation=(18, 0, -18), color_idx=3)
    lh3.add_cube("horn_yin_s3", (-5.2, 72.0, -1.0), (-4.2, 79.0, 0.0), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.55}, color_idx=3)

    # -------------------------------------------------------------------------
    # 5. RIGHT ARM (+X · MASSIVE PYRO-DEMON MOLTEN SMASHER CLAW ARM + SOCKET_CLAW_R)
    # Note right-hand rule for downward (-Y) limbs: +rot_z abducts RIGHT arm outward (+X)!
    # -------------------------------------------------------------------------
    r_arm = torso.add_bone("right_arm", origin=(12.5, 48.0, 1.5), rotation=(14, -8, 12), color_idx=4)
    r_arm.add_cube("r_upper_arm_core", (11.5, 34.0, -2.5), (18.5, 48.0, 4.5), material="charred_flesh_r", style={"seams": 2}, color_idx=4)
    r_arm.add_cube("r_bicep_armor", (14.5, 36.0, -3.5), (19.5, 47.0, 4.5), material="obsidian_lava_plate", style={"trim_lip": "gold_bot"}, rot=(0, 0, -8), pivot=(17.0, 46.0, 0.5), color_idx=4)

    r_fore = r_arm.add_bone("right_forearm", origin=(15.5, 34.5, 1.0), rotation=(40, -6, -6), color_idx=4)
    r_fore.add_cube("r_forearm_core", (11.5, 19.5, -3.0), (19.5, 34.5, 5.0), material="obsidian_lava_plate", style={"lava_veins": "north,east", "seams": 2}, color_idx=4)
    r_fore.add_cube("r_elbow_spur", (14.5, 31.5, 4.5), (17.5, 38.5, 7.5), material="obsidian_lava_plate", rot=(-26, 0, -14), pivot=(16.0, 33.5, 5.5), color_idx=4)
    r_fore.add_cube("r_elbow_spur_tip", (15.0, 37.5, 5.0), (17.0, 41.5, 7.0), material="magma_claw", style={"glow_dir": "up", "glow_ratio": 0.48}, rot=(-26, 0, -14), pivot=(16.0, 33.5, 5.5), color_idx=4)
    r_fore.add_cube("r_bracer_outer", (18.0, 20.5, -2.5), (21.0, 33.5, 4.5), material="obsidian_lava_plate", style={"trim_lip": "gold_top"}, rot=(0, 0, -8), pivot=(19.0, 32.0, 1.0), color_idx=4)
    r_fore.add_cube("r_wrist_gold", (11.0, 19.5, -3.5), (20.0, 21.5, 5.5), material="demon_gold", color_idx=2)

    # Massive Volcanic Smasher Claw Hand + 2-Segment Articulated Tapering Curved Molten Claws!
    r_claw = r_fore.add_bone("right_claw", origin=(15.5, 19.5, 0.5), rotation=(10, 0, -4), color_idx=4)
    r_claw.add_bone("socket_claw_r", origin=(15.5, 14.0, -1.0), color_idx=2)
    r_claw.add_cube("r_palm", (11.5, 13.5, -3.5), (19.5, 19.5, 3.5), material="obsidian_lava_plate", color_idx=4)
    r_claw.add_cube("r_knuckle_gold", (12.0, 13.0, -4.0), (20.0, 15.0, 3.0), material="demon_gold", color_idx=2)
    for idx_c, (cz, l1, l2, spread) in enumerate(((-2.6, 5, 5, -14), (0.0, 5, 6, 0), (2.6, 5, 5, 14))):
        cf = r_claw.add_bone(f"r_claw_f{idx_c}_b", origin=(18.0, 14.0, cz), rotation=(spread, 0, -14), color_idx=4)
        cf.add_cube(f"r_claw_f{idx_c}_base", (17.0, 14.0 - l1, cz - 1.0), (19.0, 14.0, cz + 1.0), material="obsidian_lava_plate", color_idx=4)
        cf.add_cube(
            f"r_claw_f{idx_c}_tip", (17.5, 14.0 - l1 - l2 + 0.5, cz - 0.5), (18.5, 14.0 - l1 + 0.5, cz + 0.5),
            material="magma_claw", style={"glow_dir": "down", "glow_ratio": 0.65},
            rot=(0, 0, -28), pivot=(18.0, 14.0 - l1, cz), color_idx=4,
        )
    r_thumb = r_claw.add_bone("r_claw_thumb_b", origin=(12.0, 15.0, -3.5), rotation=(18, 18, 22), color_idx=4)
    r_thumb.add_cube("r_claw_thumb_base", (11.0, 11.0, -4.5), (13.0, 15.0, -2.5), material="obsidian_lava_plate", color_idx=4)
    r_thumb.add_cube("r_claw_thumb_tip", (11.5, 7.0, -4.0), (12.5, 11.0, -3.0), material="magma_claw", style={"glow_dir": "down", "glow_ratio": 0.65}, rot=(0, 0, 26), pivot=(12.0, 11.0, -3.5), color_idx=4)

    # -------------------------------------------------------------------------
    # 6. LEFT ARM (-X · SLENDER EASTERN YIN-SPECTER BONE CLAW ARM + SOCKET_CLAW_L)
    # Note right-hand rule: -rot_z abducts LEFT arm outward (-X)!
    # -------------------------------------------------------------------------
    l_arm = torso.add_bone("left_arm", origin=(-12.0, 48.0, 1.5), rotation=(18, 10, -14), color_idx=3)
    l_arm.add_cube("l_upper_arm_core", (-16.5, 34.0, -1.5), (-11.5, 48.0, 3.5), material="xuanmo_flesh", style={"seams": 2}, color_idx=3)
    l_arm.add_cube("l_bicep_bone", (-17.5, 36.0, -1.0), (-15.5, 47.0, 3.0), material="pale_demon_bone", rot=(0, 0, 8), pivot=(-16.0, 46.0, 1.0), color_idx=3)

    l_fore = l_arm.add_bone("left_forearm", origin=(-14.5, 34.5, 1.0), rotation=(44, 10, 6), color_idx=3)
    l_fore.add_cube("l_forearm_core", (-17.0, 19.5, -1.5), (-12.0, 34.5, 3.5), material="xuanmo_flesh", style={"seams": 2}, color_idx=3)
    l_fore.add_cube("l_elbow_bone", (-16.0, 31.5, 3.0), (-14.0, 39.5, 5.0), material="pale_demon_bone", style={"yin_tip": "up", "glow_ratio": 0.35}, rot=(-28, 0, 14), pivot=(-15.0, 33.5, 4.0), color_idx=3)
    l_fore.add_cube("l_forearm_bone_blade", (-18.5, 20.5, -0.5), (-16.5, 33.5, 2.5), material="pale_demon_bone", style={"yin_tip": "down", "glow_ratio": 0.25}, rot=(0, 0, 8), pivot=(-17.5, 32.0, 1.0), color_idx=3)
    l_fore.add_cube("l_jade_cuff_1", (-17.5, 25.0, -2.0), (-11.5, 27.0, 4.0), material="ancient_bronze_jade", color_idx=2)
    l_fore.add_cube("l_jade_cuff_2", (-17.5, 20.0, -2.0), (-11.5, 22.0, 4.0), material="ancient_bronze_jade", style={"ring_glow": True}, color_idx=2)

    arib1 = l_fore.add_bone("talisman_arm_1", origin=(-17.5, 21.0, 2.0), rotation=(-22, 16, -20), color_idx=5)
    arib1.add_cube("talisman_arm_s1", (-19.0, 12.0, 1.5), (-16.0, 21.0, 2.5), material="talisman_ribbon", style={"seal_mode": "cyan", "double_sided": True}, color_idx=5)
    arib2 = arib1.add_bone("talisman_arm_2", origin=(-17.5, 12.0, 2.0), rotation=(-14, 0, -10), color_idx=5)
    arib2.add_cube("talisman_arm_s2", (-19.0, 4.0, 1.5), (-16.0, 12.0, 2.5), material="talisman_ribbon", style={"seal_mode": "cyan", "tattered": True, "double_sided": True}, color_idx=5)

    # Elongated Spectral Bone Claw Hand + 2-Segment Needle-Tapered Curved Bone Claws!
    l_claw = l_fore.add_bone("left_claw", origin=(-14.5, 19.5, 0.5), rotation=(14, 0, 6), color_idx=3)
    l_claw.add_bone("socket_claw_l", origin=(-14.5, 13.0, -1.0), color_idx=2)
    l_claw.add_cube("l_palm", (-17.5, 13.5, -2.0), (-12.5, 19.5, 3.0), material="pale_demon_bone", color_idx=3)
    l_claw.add_cube("l_palm_sigil", (-13.0, 15.0, -1.0), (-12.0, 18.0, 2.0), material="yin_yang_core_yin", color_idx=3)
    for idx_c, (cz, l1, l2, spread) in enumerate(((-2.2, 5, 6, -12), (0.0, 6, 6, 0), (2.2, 5, 6, 12))):
        lf = l_claw.add_bone(f"l_claw_f{idx_c}_b", origin=(-16.5, 14.0, cz), rotation=(spread, 0, 16), color_idx=3)
        lf.add_cube(f"l_claw_f{idx_c}_base", (-17.5, 14.0 - l1, cz - 0.5), (-15.5, 14.0, cz + 0.5), material="pale_demon_bone", color_idx=3)
        lf.add_cube(
            f"l_claw_f{idx_c}_tip", (-17.0, 14.0 - l1 - l2 + 0.5, cz - 0.5), (-16.0, 14.0 - l1 + 0.5, cz + 0.5),
            material="pale_demon_bone", style={"yin_tip": "down", "glow_ratio": 0.65},
            rot=(0, 0, 26), pivot=(-16.5, 14.0 - l1, cz), color_idx=3,
        )
    l_thumb = l_claw.add_bone("l_claw_thumb_b", origin=(-12.5, 15.0, -3.0), rotation=(18, -16, -24), color_idx=3)
    l_thumb.add_cube("l_claw_thumb_base", (-13.5, 11.0, -3.5), (-11.5, 15.0, -2.5), material="pale_demon_bone", color_idx=3)
    l_thumb.add_cube("l_claw_thumb_tip", (-13.0, 7.0, -3.5), (-12.0, 11.0, -2.5), material="pale_demon_bone", style={"yin_tip": "down", "glow_ratio": 0.65}, rot=(0, 0, -24), pivot=(-12.5, 11.0, -3.0), color_idx=3)

    # -------------------------------------------------------------------------
    # 7. TEN ARPG KEYFRAME ANIMATIONS (All 10 Spec Clips Included!)
    # -------------------------------------------------------------------------

    # 1) idle (2.4s loop) — Predatory beast breathing, floating specter ring, rotating core, serpentine tail sway!
    a_idle = m.add_animation("idle", 2.4, "loop")
    a_idle.add_pos("pelvis", [(0.0, (0, 0, 0)), (1.2, (0, -1.0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("torso", [(0.0, (0, 0, 0)), (1.2, (-3.5, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("head", [(0.0, (0, 0, 0)), (1.2, (4.0, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("jaw", [(0.0, (0, 0, 0)), (1.2, (-5.5, 0, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("yin_yang_core", [(0.0, (0, 0, 0)), (1.2, (0, 0, 180)), (2.4, (0, 0, 360))], interp="linear")
    a_idle.add_pos("specter_ring", [(0.0, (0, 0, 0)), (1.2, (0, 1.4, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("specter_ring", [(0.0, (0, 0, 0)), (1.2, (0, 0, -24)), (2.4, (0, 0, 0))])
    a_idle.add_rot("right_arm", [(0.0, (0, 0, 0)), (1.2, (-4, 0, -3)), (2.4, (0, 0, 0))])
    a_idle.add_rot("left_arm", [(0.0, (0, 0, 0)), (1.2, (5, 3, 4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("tail_1", [(0.0, (0, -6, 0)), (1.2, (3, 6, 0)), (2.4, (0, -6, 0))])
    a_idle.add_rot("tail_2", [(0.0, (0, -8, 0)), (1.2, (2, 8, 0)), (2.4, (0, -8, 0))])
    a_idle.add_rot("tail_3", [(0.0, (4, -10, 0)), (1.2, (-4, 10, 0)), (2.4, (4, -10, 0))])
    a_idle.add_rot("tail_4", [(0.0, (4, -12, 0)), (1.2, (-5, 12, 0)), (2.4, (4, -12, 0))])
    a_idle.add_rot("tail_5", [(0.0, (0, -10, 0)), (1.2, (-4, 10, 0)), (2.4, (0, -10, 0))])
    a_idle.add_rot("talisman_ribbon_1", [(0.0, (0, 0, 0)), (1.2, (-6, 0, 4)), (2.4, (0, 0, 0))])
    a_idle.add_rot("talisman_ribbon_2", [(0.0, (0, 0, 0)), (1.0, (-8, 0, 6)), (2.0, (2, 0, -2)), (2.4, (0, 0, 0))])
    a_idle.add_rot("talisman_ribbon_3", [(0.0, (0, 0, 0)), (1.1, (-10, 0, 5)), (2.4, (0, 0, 0))])
    a_idle.add_rot("talisman_arm_1", [(0.0, (0, 0, 0)), (1.2, (-8, 0, 5)), (2.4, (0, 0, 0))])

    # 2) walk (1.2s loop) — Heavy stalking digitigrade apex-predator stride with tail counterbalance!
    a_walk = m.add_animation("walk", 1.2, "loop")
    a_walk.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.3, (0, 1.8, 0)), (0.6, (0, -1.0, 0)), (0.9, (0, 1.8, 0)), (1.2, (0, 0, 0))])
    a_walk.add_rot("torso", [(0.0, (-6, -7, 0)), (0.6, (-6, 7, 0)), (1.2, (-6, -7, 0))])
    a_walk.add_rot("head", [(0.0, (5, 5, 0)), (0.6, (5, -5, 0)), (1.2, (5, 5, 0))])
    a_walk.add_rot("right_leg", [(0.0, (22, 0, 0)), (0.3, (-4, 0, 0)), (0.6, (-22, 0, 0)), (0.9, (8, 0, 0)), (1.2, (22, 0, 0))])
    a_walk.add_rot("right_shin", [(0.0, (-14, 0, 0)), (0.3, (-22, 0, 0)), (0.6, (10, 0, 0)), (0.9, (-18, 0, 0)), (1.2, (-14, 0, 0))])
    a_walk.add_rot("right_foot", [(0.0, (-8, 0, 0)), (0.6, (12, 0, 0)), (1.2, (-8, 0, 0))])
    a_walk.add_rot("left_leg", [(0.0, (-22, 0, 0)), (0.3, (8, 0, 0)), (0.6, (22, 0, 0)), (0.9, (-4, 0, 0)), (1.2, (-22, 0, 0))])
    a_walk.add_rot("left_shin", [(0.0, (10, 0, 0)), (0.3, (-18, 0, 0)), (0.6, (-14, 0, 0)), (0.9, (-22, 0, 0)), (1.2, (10, 0, 0))])
    a_walk.add_rot("left_foot", [(0.0, (12, 0, 0)), (0.6, (-8, 0, 0)), (1.2, (12, 0, 0))])
    a_walk.add_rot("right_arm", [(0.0, (-14, 0, 0)), (0.6, (16, 0, 0)), (1.2, (-14, 0, 0))])
    a_walk.add_rot("left_arm", [(0.0, (14, 0, 0)), (0.6, (-12, 0, 0)), (1.2, (14, 0, 0))])
    a_walk.add_rot("tail_1", [(0.0, (0, 12, 0)), (0.6, (0, -12, 0)), (1.2, (0, 12, 0))])
    a_walk.add_rot("tail_2", [(0.0, (0, 14, 0)), (0.6, (0, -14, 0)), (1.2, (0, 14, 0))])
    a_walk.add_rot("tail_3", [(0.0, (0, 12, 0)), (0.6, (0, -12, 0)), (1.2, (0, 12, 0))])
    a_walk.add_rot("talisman_ribbon_1", [(0.0, (-14, 0, 6)), (0.6, (-20, 0, 10)), (1.2, (-14, 0, 6))])
    a_walk.add_rot("talisman_ribbon_2", [(0.0, (-10, 0, 4)), (0.6, (-16, 0, 8)), (1.2, (-10, 0, 4))])

    # 3) flame_slam (1.6s once) — 炽魔相近身火浪拍击: rears high raising magma claw -> cataclysmic ground smash!
    a_slam = m.add_animation("flame_slam", 1.6, "once")
    a_slam.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.50, (0, 3.0, 2)), (0.76, (0, -8.5, -5)), (1.10, (0, -7.5, -4)), (1.6, (0, 0, 0))])
    a_slam.add_rot("torso", [(0.0, (0, 0, 0)), (0.50, (24, -18, -6)), (0.76, (-30, 16, 6)), (1.10, (-26, 14, 5)), (1.6, (0, 0, 0))])
    a_slam.add_rot("head", [(0.0, (0, 0, 0)), (0.50, (16, 12, 0)), (0.76, (10, -10, 0)), (1.6, (0, 0, 0))])
    a_slam.add_rot("jaw", [(0.0, (0, 0, 0)), (0.50, (-28, 0, 0)), (0.76, (-18, 0, 0)), (1.6, (0, 0, 0))])
    a_slam.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.50, (128, -14, 24)), (0.76, (44, 16, -8)), (1.10, (42, 14, -8)), (1.6, (0, 0, 0))])
    a_slam.add_rot("right_forearm", [(0.0, (0, 0, 0)), (0.50, (16, 0, 0)), (0.76, (-22, 0, 0)), (1.6, (0, 0, 0))])
    a_slam.add_rot("right_claw", [(0.0, (0, 0, 0)), (0.50, (-24, 0, 12)), (0.76, (26, 0, -10)), (1.6, (0, 0, 0))])
    a_slam.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.50, (-18, 16, -24)), (0.76, (-34, -12, -32)), (1.6, (0, 0, 0))])
    a_slam.add_rot("right_leg", [(0.0, (0, 0, 0)), (0.76, (28, 0, 0)), (1.10, (26, 0, 0)), (1.6, (0, 0, 0))])
    a_slam.add_rot("right_shin", [(0.0, (0, 0, 0)), (0.76, (-36, 0, 0)), (1.10, (-34, 0, 0)), (1.6, (0, 0, 0))])
    a_slam.add_rot("left_leg", [(0.0, (0, 0, 0)), (0.76, (-14, 0, 0)), (1.10, (-12, 0, 0)), (1.6, (0, 0, 0))])
    a_slam.add_rot("tail_1", [(0.0, (0, 0, 0)), (0.50, (12, 0, 0)), (0.76, (-28, 0, 0)), (1.6, (0, 0, 0))])
    a_slam.add_rot("tail_3", [(0.0, (0, 0, 0)), (0.76, (-22, 0, 0)), (1.6, (0, 0, 0))])

    # 4) magma_sweep (1.5s once) — 炽魔相熔岩横扫: coils far right -> ferocious 160-deg lava claw cleave!
    a_sweep = m.add_animation("magma_sweep", 1.5, "once")
    a_sweep.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.45, (2, -2.5, 2)), (0.75, (-2, -4.0, -5)), (1.10, (-1, -2.0, -2)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("torso", [(0.0, (0, 0, 0)), (0.45, (8, -46, -8)), (0.75, (-16, 52, 8)), (1.10, (-8, 34, 4)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("head", [(0.0, (0, 0, 0)), (0.45, (4, 34, 0)), (0.75, (10, -38, 0)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("jaw", [(0.0, (0, 0, 0)), (0.45, (-18, 0, 0)), (0.75, (-30, 0, 0)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.45, (58, -54, 52)), (0.75, (64, 68, -16)), (1.10, (36, 36, -8)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("right_forearm", [(0.0, (0, 0, 0)), (0.45, (-16, 0, 14)), (0.75, (-28, 0, -10)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.45, (24, 24, -18)), (0.75, (-28, -22, -32)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("tail_1", [(0.0, (0, 0, 0)), (0.45, (0, 26, 0)), (0.75, (-12, -32, 0)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("tail_2", [(0.0, (0, 0, 0)), (0.45, (0, 22, 0)), (0.75, (0, -28, 0)), (1.5, (0, 0, 0))])
    a_sweep.add_rot("tail_3", [(0.0, (0, 0, 0)), (0.75, (-12, -24, 0)), (1.5, (0, 0, 0))])

    # 5) specter_ring (1.8s once) — 幽煞相扩散阴煞灵环: specter_ring ascends, expands & spins as left bone claw casts ring!
    a_ring = m.add_animation("specter_ring", 1.8, "once")
    a_ring.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.55, (0, -2.0, 1)), (0.95, (0, 2.5, -2)), (1.35, (0, 1.5, -1)), (1.8, (0, 0, 0))])
    a_ring.add_rot("torso", [(0.0, (0, 0, 0)), (0.55, (-8, 22, 6)), (0.95, (14, -14, -6)), (1.35, (10, -10, -4)), (1.8, (0, 0, 0))])
    a_ring.add_rot("head", [(0.0, (0, 0, 0)), (0.55, (8, -16, 0)), (0.95, (16, 10, 0)), (1.8, (0, 0, 0))])
    a_ring.add_rot("jaw", [(0.0, (0, 0, 0)), (0.95, (-24, 0, 0)), (1.8, (0, 0, 0))])
    a_ring.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.55, (52, -26, 12)), (0.95, (88, 36, -48)), (1.35, (74, 30, -40)), (1.8, (0, 0, 0))])
    a_ring.add_rot("left_forearm", [(0.0, (0, 0, 0)), (0.55, (28, 0, 0)), (0.95, (-24, 0, -14)), (1.8, (0, 0, 0))])
    a_ring.add_rot("left_claw", [(0.0, (0, 0, 0)), (0.95, (-22, 0, 18)), (1.8, (0, 0, 0))])
    a_ring.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.95, (-20, -16, 26)), (1.8, (0, 0, 0))])
    a_ring.add_pos("specter_ring", [(0.0, (0, 0, 0)), (0.55, (-2, 3, -2)), (0.95, (-5, 7, -5)), (1.35, (-4, 6, -4)), (1.8, (0, 0, 0))])
    a_ring.add_rot("specter_ring", [(0.0, (0, 0, 0)), (0.95, (0, -24, -220)), (1.8, (0, 0, -360))], interp="linear")
    a_ring.add_scale("specter_ring", [(0.0, (1, 1, 1)), (0.55, (1.15, 1.15, 1.15)), (0.95, (1.42, 1.42, 1.42)), (1.35, (1.30, 1.30, 1.30)), (1.8, (1, 1, 1))])
    a_ring.add_rot("talisman_ribbon_1", [(0.0, (0, 0, 0)), (0.95, (-28, 12, -24)), (1.8, (0, 0, 0))])
    a_ring.add_rot("talisman_ribbon_2", [(0.0, (0, 0, 0)), (0.95, (-18, 8, -16)), (1.8, (0, 0, 0))])
    a_ring.add_rot("talisman_arm_1", [(0.0, (0, 0, 0)), (0.95, (-34, 0, -22)), (1.8, (0, 0, 0))])

    # 6) soul_barrage (1.6s once) — 追踪魂箭: sweeps left bone claw forward firing volleys of homing soul bolts!
    a_barrage = m.add_animation("soul_barrage", 1.6, "once")
    a_barrage.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.45, (0, -1.5, 2)), (0.85, (0, 0.5, -2)), (1.6, (0, 0, 0))])
    a_barrage.add_rot("torso", [(0.0, (0, 0, 0)), (0.45, (14, 24, 4)), (0.85, (-4, -18, -4)), (1.15, (-4, -10, -2)), (1.6, (0, 0, 0))])
    a_barrage.add_rot("head", [(0.0, (0, 0, 0)), (0.45, (-4, -18, 0)), (0.85, (8, 14, 0)), (1.6, (0, 0, 0))])
    a_barrage.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.45, (84, 22, -30)), (0.85, (72, -16, -16)), (1.15, (80, 10, -24)), (1.6, (0, 0, 0))])
    a_barrage.add_rot("left_forearm", [(0.0, (0, 0, 0)), (0.45, (12, 0, 0)), (0.85, (-30, 0, 0)), (1.15, (-24, 0, 0)), (1.6, (0, 0, 0))])
    a_barrage.add_rot("left_claw", [(0.0, (0, 0, 0)), (0.85, (-28, 0, 14)), (1.6, (0, 0, 0))])
    a_barrage.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.85, (-26, -18, 22)), (1.6, (0, 0, 0))])
    a_barrage.add_rot("specter_ring", [(0.0, (0, 0, 0)), (0.85, (12, -32, -180)), (1.6, (0, 0, -360))], interp="linear")
    a_barrage.add_rot("talisman_arm_1", [(0.0, (0, 0, 0)), (0.85, (-28, 0, -18)), (1.6, (0, 0, 0))])
    a_barrage.add_rot("tail_1", [(0.0, (0, 0, 0)), (0.85, (-14, 18, 0)), (1.6, (0, 0, 0))])

    # 7) phase_shift (1.8s once) — 双相切换: compresses inward then explodes outward spinning Yin-Yang Core!
    a_shift = m.add_animation("phase_shift", 1.8, "once")
    a_shift.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.55, (0, -5.5, 1)), (1.05, (0, 2.5, -1)), (1.8, (0, 0, 0))])
    a_shift.add_rot("torso", [(0.0, (0, 0, 0)), (0.55, (-24, 0, 0)), (1.05, (20, 0, 0)), (1.8, (0, 0, 0))])
    a_shift.add_rot("head", [(0.0, (0, 0, 0)), (0.55, (-20, 0, 0)), (1.05, (28, 0, 0)), (1.8, (0, 0, 0))])
    a_shift.add_rot("jaw", [(0.0, (0, 0, 0)), (0.55, (-6, 0, 0)), (1.05, (-34, 0, 0)), (1.8, (0, 0, 0))])
    a_shift.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.55, (48, 34, -24)), (1.05, (24, -30, 54)), (1.8, (0, 0, 0))])
    a_shift.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.55, (48, -34, 24)), (1.05, (24, 30, -54)), (1.8, (0, 0, 0))])
    a_shift.add_rot("yin_yang_core", [(0.0, (0, 0, 0)), (0.55, (0, 0, 180)), (1.05, (0, 0, 540)), (1.8, (0, 0, 720))], interp="linear")
    a_shift.add_scale("yin_yang_core", [(0.0, (1, 1, 1)), (0.55, (0.85, 0.85, 0.85)), (1.05, (1.42, 1.42, 1.42)), (1.8, (1, 1, 1))])
    a_shift.add_rot("specter_ring", [(0.0, (0, 0, 0)), (1.05, (0, 0, -360)), (1.8, (0, 0, -540))], interp="linear")

    # 8) rift_rampage (2.4s once) — 50% 裂界暴走: arms flung WIDE open (+rz R / -rz L), roaring to the sky!
    a_ramp = m.add_animation("rift_rampage", 2.4, "once")
    a_ramp.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.55, (0, -6.5, 2)), (1.05, (0, 3.0, -2)), (1.65, (0, 2.5, -2)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("torso", [(0.0, (0, 0, 0)), (0.55, (-26, 0, 0)), (1.05, (22, 0, 0)), (1.65, (18, 0, 0)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("head", [(0.0, (0, 0, 0)), (0.55, (-18, 0, 0)), (1.05, (30, 0, 0)), (1.65, (26, 0, 0)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("jaw", [(0.0, (0, 0, 0)), (0.55, (-10, 0, 0)), (1.05, (-40, 0, 0)), (1.65, (-36, 0, 0)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.55, (44, 28, -18)), (1.05, (32, -32, 68)), (1.65, (28, -28, 62)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("right_forearm", [(0.0, (0, 0, 0)), (1.05, (-26, 0, 14)), (1.65, (-22, 0, 12)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.55, (44, -28, 18)), (1.05, (32, 32, -68)), (1.65, (28, 28, -62)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("left_forearm", [(0.0, (0, 0, 0)), (1.05, (-26, 0, -14)), (1.65, (-22, 0, -12)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("yin_yang_core", [(0.0, (0, 0, 0)), (1.05, (0, 0, 540)), (2.4, (0, 0, 1080))], interp="linear")
    a_ramp.add_scale("yin_yang_core", [(0.0, (1, 1, 1)), (1.05, (1.45, 1.45, 1.45)), (1.65, (1.38, 1.38, 1.38)), (2.4, (1, 1, 1))])
    a_ramp.add_pos("specter_ring", [(0.0, (0, 0, 0)), (1.05, (-4, 6, -3)), (1.65, (-4, 5, -3)), (2.4, (0, 0, 0))])
    a_ramp.add_scale("specter_ring", [(0.0, (1, 1, 1)), (1.05, (1.38, 1.38, 1.38)), (1.65, (1.32, 1.32, 1.32)), (2.4, (1, 1, 1))])
    a_ramp.add_rot("specter_ring", [(0.0, (0, 0, 0)), (1.2, (0, 0, -360)), (2.4, (0, 0, -720))], interp="linear")
    a_ramp.add_rot("tail_1", [(0.0, (0, 0, 0)), (1.05, (-26, 10, 0)), (1.65, (-22, -10, 0)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("tail_3", [(0.0, (0, 0, 0)), (1.05, (-22, 16, 0)), (1.65, (-18, -16, 0)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("talisman_ribbon_1", [(0.0, (0, 0, 0)), (1.05, (-34, 16, -28)), (1.65, (-30, 14, -24)), (2.4, (0, 0, 0))])
    a_ramp.add_rot("talisman_ribbon_2", [(0.0, (0, 0, 0)), (1.05, (-20, 8, -16)), (2.4, (0, 0, 0))])

    # 9) staggered (1.6s loop) — 韧性破防瘫痪: heavy crouch with magma claw planted cleanly ON floor (zero floor clipping!)
    a_stag = m.add_animation("staggered", 1.6, "loop")
    a_stag.add_pos("pelvis", [(0.0, (0, -7.2, 0)), (0.8, (0, -8.0, 0)), (1.6, (0, -7.2, 0))])
    a_stag.add_rot("torso", [(0.0, (-24, 0, 0)), (0.8, (-28, 0, 0)), (1.6, (-24, 0, 0))])
    a_stag.add_rot("head", [(0.0, (-18, -8, 0)), (0.8, (-22, 8, 0)), (1.6, (-18, -8, 0))])
    a_stag.add_rot("jaw", [(0.0, (-16, 0, 0)), (0.8, (-22, 0, 0)), (1.6, (-16, 0, 0))])
    a_stag.add_rot("right_leg", [(0.0, (28, 0, 0)), (1.6, (28, 0, 0))])
    a_stag.add_rot("right_shin", [(0.0, (-38, 0, 0)), (1.6, (-38, 0, 0))])
    a_stag.add_rot("right_foot", [(0.0, (10, 0, 0)), (1.6, (10, 0, 0))])
    a_stag.add_rot("left_leg", [(0.0, (24, 0, 0)), (1.6, (24, 0, 0))])
    a_stag.add_rot("left_shin", [(0.0, (-34, 0, 0)), (1.6, (-34, 0, 0))])
    a_stag.add_rot("left_foot", [(0.0, (10, 0, 0)), (1.6, (10, 0, 0))])
    a_stag.add_rot("right_arm", [(0.0, (26, 0, 10)), (0.8, (29, 0, 12)), (1.6, (26, 0, 10))])
    a_stag.add_rot("right_forearm", [(0.0, (-10, 0, 0)), (1.6, (-10, 0, 0))])
    a_stag.add_rot("left_arm", [(0.0, (18, 0, -14)), (0.8, (22, 0, -16)), (1.6, (18, 0, -14))])
    a_stag.add_pos("specter_ring", [(0.0, (0, -4, 1)), (0.8, (0, -5, 1)), (1.6, (0, -4, 1))])
    a_stag.add_rot("tail_1", [(0.0, (18, 0, 0)), (1.6, (18, 0, 0))])
    a_stag.add_rot("tail_3", [(0.0, (24, 0, 0)), (1.6, (24, 0, 0))])

    # 10) death (2.2s hold) — Rift Sovereign collapses heavily forward onto the arena floor!
    a_die = m.add_animation("death", 2.2, "hold")
    a_die.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.70, (0, -10.0, 2)), (1.50, (0, -19.0, -8)), (2.2, (0, -20.0, -9))])
    a_die.add_rot("pelvis", [(0.0, (0, 0, 0)), (0.70, (-14, 0, 0)), (1.50, (-72, 0, 10)), (2.2, (-78, 0, 12))])
    a_die.add_rot("torso", [(0.0, (0, 0, 0)), (0.70, (-22, 0, 0)), (1.50, (-8, 0, 0)), (2.2, (-6, 0, 0))])
    a_die.add_rot("head", [(0.0, (0, 0, 0)), (0.70, (22, 0, 0)), (1.50, (-20, 14, 0)), (2.2, (-24, 16, 0))])
    a_die.add_rot("jaw", [(0.0, (0, 0, 0)), (0.70, (-34, 0, 0)), (2.2, (-18, 0, 0))])
    a_die.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.70, (-12, 0, 22)), (1.50, (48, -24, 46)), (2.2, (54, -26, 50))])
    a_die.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.70, (-10, 0, -22)), (1.50, (42, 26, -46)), (2.2, (46, 28, -50))])
    a_die.add_scale("yin_yang_core", [(0.0, (1, 1, 1)), (1.0, (1.2, 1.2, 1.2)), (1.8, (0.2, 0.2, 0.2)), (2.2, (0.1, 0.1, 0.1))])
    a_die.add_pos("specter_ring", [(0.0, (0, 0, 0)), (1.5, (-4, -10, 6)), (2.2, (-5, -12, 8))])
    a_die.add_rot("specter_ring", [(0.0, (0, 0, 0)), (1.5, (42, 22, -45)), (2.2, (52, 28, -50))])
    a_die.add_rot("tail_1", [(0.0, (0, 0, 0)), (1.5, (28, 12, 0)), (2.2, (32, 14, 0))])
    a_die.add_rot("tail_3", [(0.0, (0, 0, 0)), (1.5, (22, 14, 0)), (2.2, (26, 16, 0))])

    return m


# =============================================================================
# Geometry & Grounding Sanity Auditor
# =============================================================================

def audit_model_geometry(model: MCModel) -> Dict[str, float]:
    """Computes exact world-space bounding box in rest pose, grounding accuracy, and bone parity."""
    transforms = model.evaluate_world_transforms(clip=None, t=0.0)
    min_xyz = np.array([1e9, 1e9, 1e9], dtype=np.float64)
    max_xyz = np.array([-1e9, -1e9, -1e9], dtype=np.float64)
    foot_min_y = 1e9
    head_max_y = -1e9

    for bone, cube in model.all_cubes():
        dx, dy, dz = cube.size
        assert dx >= 0 and dy >= 0 and dz >= 0
        R, P = transforms[bone.name]
        orig = np.array(bone.origin, dtype=np.float64)
        x0, y0, z0 = cube.frm
        x1, y1, z1 = cube.to
        corners = np.array([
            [x, y, z] for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)
        ], dtype=np.float64)
        w = (corners - orig[None, :]) @ R.T + P[None, :]
        min_xyz = np.minimum(min_xyz, w.min(axis=0))
        max_xyz = np.maximum(max_xyz, w.max(axis=0))
        if "foot" in bone.name or "toe" in cube.name:
            foot_min_y = min(foot_min_y, float(w[:, 1].min()))
        if "head" in bone.name or "horn" in bone.name:
            head_max_y = max(head_max_y, float(w[:, 1].max()))

    # Verify required NeoForge PartEntity sockets & dual-phase bones exist
    bmap = model.bone_map()
    required_bones = [
        "yin_yang_core", "specter_ring", "jaw",
        "tail_1", "tail_2", "tail_3", "tail_4", "tail_5",
        "socket_head", "socket_torso", "socket_claw_r", "socket_claw_l",
    ]
    for rb in required_bones:
        assert rb in bmap, f"Missing required bone: {rb}"

    # Verify every animation clip references only valid bones
    for clip in model.animations:
        for bname in clip.tracks.keys():
            assert bname in bmap, f"Animation '{clip.name}' references unknown bone '{bname}'"

    stats = {
        "bones": len(model.all_bones()),
        "cubes": len(model.all_cubes()),
        "animations": len(model.animations),
        "min_x": round(float(min_xyz[0]), 2),
        "max_x": round(float(max_xyz[0]), 2),
        "min_y": round(float(min_xyz[1]), 2),
        "max_y": round(float(max_xyz[1]), 2),
        "min_z": round(float(min_xyz[2]), 2),
        "max_z": round(float(max_xyz[2]), 2),
        "foot_min_y": round(float(foot_min_y), 2),
        "head_max_y": round(float(head_max_y), 2),
    }
    return stats


# =============================================================================
# Custom MC 26.1.2 / NeoForge 26.1.2 Java Generator (com.realmbridge.rpg / realmbridge)
# =============================================================================

def export_mingyan_java_26_1_2(model: MCModel, java_dir: str) -> None:
    """
    Exports strictly MC 26.1.2 / NeoForge 26.1.2 compliant Java sources for Boss 2 Mingyan:
      - Package: com.realmbridge.rpg, Mod ID: realmbridge
      - Adds procedural World-Tick spin for yin_yang_core & specter_ring
      - Exposes socket_head / socket_torso / socket_claw_r / socket_claw_l for PartEntity binding
      - Supports 3-mode dual-phase tinting (0=Pyro-Demon, 1=Yin-Specter, 2=Rift Rampage)
      - ZERO redundant resetPose(), full AnimationState#copyFrom, RpgEmissiveLayer!
    """
    os.makedirs(java_dir, exist_ok=True)
    base_files = model.export_java_layer_code(
        package_name="com.realmbridge.rpg",
        class_prefix="BossMingyan",
        mod_id="realmbridge",
        render_state_class="BossMingyanRenderState",
        has_head_look=True,
        has_emissive=True,
        emit_shared_emissive_layer=True,
        shadow_radius=1.45,
    )

    # Upgrade BossMingyanModel.java with yin_yang_core, specter_ring & PartEntity sockets
    model_src = base_files["BossMingyanModel.java"]
    bmap = model.bone_map()

    def lookup_expr(bname: str) -> str:
        chain = []
        cur = bmap[bname]
        while cur is not None:
            chain.append(cur.name)
            cur = cur.parent
        chain.reverse()
        return "root" + "".join(f'.getChild("{n}")' for n in chain)

    extra_fields = """    private final ModelPart yinYangCore;
    private final ModelPart specterRing;
    private final ModelPart socketHead;
    private final ModelPart socketTorso;
    private final ModelPart socketClawR;
    private final ModelPart socketClawL;"""

    extra_lookups = f"""        this.yinYangCore = {lookup_expr("yin_yang_core")};
        this.specterRing = {lookup_expr("specter_ring")};
        this.socketHead = {lookup_expr("socket_head")};
        this.socketTorso = {lookup_expr("socket_torso")};
        this.socketClawR = {lookup_expr("socket_claw_r")};
        this.socketClawL = {lookup_expr("socket_claw_l")};"""

    extra_anim = """        // World-Tick procedural dual-phase spin (pauses cleanly in singleplayer Esc pause!)
        float coreSpeed = state.phaseMode == 2 ? 0.14F : 0.045F;
        float ringSpeed = state.phaseMode == 1 ? -0.075F : (state.phaseMode == 2 ? -0.11F : -0.022F);
        this.yinYangCore.zRot += state.ageInTicks * coreSpeed;
        this.specterRing.zRot += state.ageInTicks * ringSpeed;
        float ringScale = state.phaseMode == 0 ? 0.78F : (state.phaseMode == 2 ? 1.18F : 1.05F);
        this.specterRing.xScale *= ringScale;
        this.specterRing.yScale *= ringScale;
        this.specterRing.zScale *= ringScale;"""

    socket_getters = """
    public ModelPart getSocketHead() { return this.socketHead; }
    public ModelPart getSocketTorso() { return this.socketTorso; }
    public ModelPart getSocketClawR() { return this.socketClawR; }
    public ModelPart getSocketClawL() { return this.socketClawL; }
    public ModelPart getYinYangCore() { return this.yinYangCore; }
    public ModelPart getSpecterRing() { return this.specterRing; }
}"""

    model_src = model_src.replace(
        "    private final ModelPart head;",
        "    private final ModelPart head;\n" + extra_fields,
        1,
    )
    model_src = model_src.replace(
        '        this.head = ' + lookup_expr("head") + ';',
        '        this.head = ' + lookup_expr("head") + ';\n' + extra_lookups,
        1,
    )
    model_src = model_src.replace(
        "        this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;",
        "        this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;\n" + extra_anim,
        1,
    )
    model_src = model_src.rstrip()
    assert model_src.endswith("}")
    model_src = model_src[:-1] + socket_getters + "\n"
    base_files["BossMingyanModel.java"] = model_src

    # Upgrade BossMingyanRenderState.java with dual-phase phaseMode (0=Pyro, 1=Yin, 2=Rift Rampage)
    state_src = base_files["BossMingyanRenderState.java"].replace(
        "    public boolean phaseTwoActive;",
        "    /** 0 = Pyro-Demon (+X), 1 = Yin-Specter (-X), 2 = 50% Rift Rampage (Dual Full Power). */\n"
        "    public int phaseMode = 2;\n"
        "    public boolean phaseTwoActive;",
        1,
    )
    base_files["BossMingyanRenderState.java"] = state_src

    # Upgrade BossMingyanRenderer.java with dual-phase StateProvider + phase-aware ARGB emissive tint
    ren_src = base_files["BossMingyanRenderer.java"]
    ren_src = ren_src.replace(
        "        boolean isPhaseTwoActive();",
        "        int getPhaseMode();\n        boolean isPhaseTwoActive();",
        1,
    )
    ren_src = ren_src.replace(
        "            state.phaseTwoActive = provider.isPhaseTwoActive();",
        "            state.phaseMode = provider.getPhaseMode();\n            state.phaseTwoActive = provider.isPhaseTwoActive();",
        1,
    )
    ren_src = ren_src.replace(
        'Identifier.fromNamespaceAndPath("realmbridge", "textures/entity/boss_mingyan.png")',
        'Identifier.fromNamespaceAndPath("realmbridge", "textures/entity/boss/boss_mingyan.png")',
    )
    ren_src = ren_src.replace(
        'Identifier.fromNamespaceAndPath("realmbridge", "textures/entity/boss_mingyan_emissive.png")',
        'Identifier.fromNamespaceAndPath("realmbridge", "textures/entity/boss/boss_mingyan_emissive.png")',
    )
    ren_src = ren_src.replace(
        "        state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);",
        "        int r = state.phaseMode == 1 ? 185 : 255;\n"
        "        int g = state.phaseMode == 0 ? 225 : 255;\n"
        "        int b = state.phaseMode == 0 ? 185 : 255;\n"
        "        state.emissiveArgbTint = ARGB.color(alpha, r, g, b);",
        1,
    )
    base_files["BossMingyanRenderer.java"] = ren_src

    # Upgrade RpgEmissiveLayer.java to MC 26.1.2 real-compiler verified LightCoordsUtil.FULL_BRIGHT & render.layer package
    emissive_src = base_files["RpgEmissiveLayer.java"]
    emissive_src = emissive_src.replace(
        "package com.realmbridge.rpg.client.renderer.layer;",
        "package com.realmbridge.rpg.client.render.layer;",
    )
    emissive_src = emissive_src.replace(
        "import net.minecraft.client.renderer.LightTexture;",
        "import net.minecraft.util.LightCoordsUtil;",
    )
    emissive_src = emissive_src.replace(
        "LightTexture.FULL_BRIGHT",
        "LightCoordsUtil.FULL_BRIGHT",
    )
    base_files["RpgEmissiveLayer.java"] = emissive_src

    # Align all packages with compiled M0 project layout: com.realmbridge.rpg.client.render.*
    pkg_map = {
        "package com.realmbridge.rpg.client.model;": "package com.realmbridge.rpg.client.render.model;",
        "package com.realmbridge.rpg.client.animation;": "package com.realmbridge.rpg.client.render.animation;",
        "package com.realmbridge.rpg.client.renderer.state;": "package com.realmbridge.rpg.client.render.state;",
        "package com.realmbridge.rpg.client.renderer;": "package com.realmbridge.rpg.client.render.entity;",
        "import com.realmbridge.rpg.client.model.": "import com.realmbridge.rpg.client.render.model.",
        "import com.realmbridge.rpg.client.animation.": "import com.realmbridge.rpg.client.render.animation.",
        "import com.realmbridge.rpg.client.renderer.state.": "import com.realmbridge.rpg.client.render.state.",
        "import com.realmbridge.rpg.client.renderer.layer.": "import com.realmbridge.rpg.client.render.layer.",
    }
    for fn in list(base_files.keys()):
        src = base_files[fn]
        for old, new in pkg_map.items():
            src = src.replace(old, new)
        base_files[fn] = src

    for fn, src in base_files.items():
        with open(os.path.join(java_dir, fn), "w", encoding="utf-8") as f:
            f.write(src)


def make_contact_sheet(images: List[Image.Image], cols: int, pad: int = 12, bg=(10, 10, 15)) -> Image.Image:
    rows = (len(images) + cols - 1) // cols
    w = max(im.width for im in images)
    h = max(im.height for im in images)
    sheet = Image.new("RGB", (cols * w + (cols + 1) * pad, rows * h + (rows + 1) * pad), bg)
    for idx, im in enumerate(images):
        r, c = divmod(idx, cols)
        sheet.paste(im, (pad + c * (w + pad), pad + r * (h + pad)))
    return sheet


def run_build(stage: str) -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    os.makedirs(BAKE_DIR, exist_ok=True)
    java_dir = os.path.join(OUT_DIR, "java")
    anim_json_dir = os.path.join(OUT_DIR, "neoforge", "animations", "entity", "boss_mingyan")
    prev_dir = os.path.join(OUT_DIR, "previews")
    os.makedirs(java_dir, exist_ok=True)
    os.makedirs(anim_json_dir, exist_ok=True)
    os.makedirs(prev_dir, exist_ok=True)

    # 1. Build, pack UV (zero overlap), and audit geometry
    mingyan = build_boss_mingyan()
    uw, uh = mingyan.pack_uvs(pad=1)
    stats = audit_model_geometry(mingyan)
    print(f"[Mingyan] Bones: {stats['bones']}, Cubes: {stats['cubes']}, Anims: {stats['animations']}, UV: {uw}x{uh} / {mingyan.uv_w}x{mingyan.uv_h}")
    print(
        f"[Mingyan Bounds] X=[{stats['min_x']}, {stats['max_x']}], "
        f"Y=[{stats['min_y']}, {stats['max_y']}] (foot_y={stats['foot_min_y']}, head_top={stats['head_max_y']}), "
        f"Z=[{stats['min_z']}, {stats['max_z']}]"
    )

    # 2. Export Headless Blender Cycles GPU Payload (Rest + Idle + 6 Showcase Combat Poses)
    mingyan.export_blender_payload(
        os.path.join(BAKE_DIR, "boss_mingyan_blender.json"),
        pose_samples=[
            ("idle", "idle", 0.4),
            ("flame_slam", "flame_slam", 0.76),
            ("magma_sweep", "magma_sweep", 0.75),
            ("specter_ring", "specter_ring", 0.95),
            ("soul_barrage", "soul_barrage", 0.85),
            ("rift_rampage", "rift_rampage", 1.15),
            ("staggered", "staggered", 0.4),
        ],
    )

    # 3. Paint Wave 3 Cataclysm Hand-Crafted 5/6-Stop Pixel-Art Textures
    #    (Cycles baked AO is used strictly as a crisp discrete -1 stop crevice clamp; NO baked keylight!)
    ao_path = os.path.join(BAKE_DIR, "mingyan_baked_ao.png")
    has_ao = os.path.exists(ao_path)
    print(f"[Textures] Wave 3 Cataclysm Hand-Crafted Pixel Art | Discrete Crevice AO Mask: {has_ao}")

    diff_img, emis_img = mingyan.build_textures(
        make_mingyan_face_painter(mingyan, ao_path if has_ao else None, None)
    )
    diff_img.save(os.path.join(OUT_DIR, "boss_mingyan.png"))
    emis_img.save(os.path.join(OUT_DIR, "boss_mingyan_emissive.png"))
    mingyan.export_bbmodel(os.path.join(OUT_DIR, "boss_mingyan.bbmodel"), diff_img, emis_img)

    # Deploy directly into MC 26.1.2 mod resource pack directory (textures only; UV & Java untouched!)
    mod_boss_tex_dir = os.path.join(
        WORKSPACE_ROOT, "src", "main", "resources", "assets", "realmbridge", "textures", "entity", "boss"
    )
    os.makedirs(mod_boss_tex_dir, exist_ok=True)
    diff_img.save(os.path.join(mod_boss_tex_dir, "boss_mingyan.png"))
    emis_img.save(os.path.join(mod_boss_tex_dir, "boss_mingyan_emissive.png"))
    print(f"[Deploy] Synced 512x512 diffuse & emissive to {mod_boss_tex_dir}")

    # 4. Export MC 26.1.2 / NeoForge 26.1.2 Java + 10 Hot-Reloadable Animation JSONs
    export_mingyan_java_26_1_2(mingyan, java_dir)
    written_jsons = mingyan.export_neoforge_animation_jsons(anim_json_dir)
    print(f"[NeoForge JSONs] Exported {len(written_jsons)} animation clips to {anim_json_dir}")

    # 5. UV / Discrete AO / Emissive Triptych QA Sheet
    def atlas_card(img: Image.Image, label: str) -> Image.Image:
        card = Image.new("RGB", (img.width + 20, img.height + 44), (14, 14, 21))
        bg = Image.new("RGBA", img.size, (20, 22, 30, 255))
        comp = Image.alpha_composite(bg, img.convert("RGBA")).convert("RGB")
        card.paste(comp, (10, 34))
        d = ImageDraw.Draw(card)
        d.text((14, 10), label, fill=(238, 224, 196))
        return card

    atlas_panels = [
        atlas_card(diff_img, "WAVE 3 CATACLYSM PIXEL-ART DIFFUSE (512x512 = 32px/block)"),
        atlas_card(emis_img, "WAVE 3 ISOLATED DUAL-PHASE + RIFT-SEAM EMISSIVE (512x512)"),
    ]
    if has_ao:
        atlas_panels.insert(1, atlas_card(Image.open(ao_path).convert("RGBA"), "CREVICE-CLAMP ONLY AO MASK (ZERO KEYLIGHT)"))
    make_contact_sheet(atlas_panels, cols=len(atlas_panels)).save(
        os.path.join(prev_dir, "mingyan_texture_atlas.png")
    )

    # 6. High-Res Local Multi-Angle Cataclysm Pixel-Art QA Renders (Zero Colab GPU!)
    anim_map = {a.name: a for a in mingyan.animations}
    print("[QA] Rendering local Z-Buffer multi-angle Cataclysm Wave 3 preview sheets...")
    qa_views = [
        render_model_view(mingyan, diff_img, emis_img, 620, 680, (58, 46, -142), (-6, 34, 2), draw_player_ref=True, title="1. HERO 3/4 + 2.0b PLAYER | CATACLYSM WAVE 3"),
        render_model_view(mingyan, diff_img, emis_img, 620, 680, (14, 56, -74), (-1, 48, -4), title="2. HEAD / CORE / JAGGED RIFT SEAM CLOSEUP"),
        render_model_view(mingyan, diff_img, emis_img, 620, 680, (0, 42, -146), (0, 35, 0), title="3. FRONT (-Z) | DARK STEEL vs CRACKED IVORY BONE"),
        render_model_view(mingyan, diff_img, emis_img, 620, 680, (124, 44, -70), (0, 34, 6), title="4. RIGHT 3/4 (+X) | BRUSHED STEEL, GOLD & MAGMA"),
        render_model_view(mingyan, diff_img, emis_img, 620, 680, (-124, 44, -70), (0, 34, 6), title="5. LEFT 3/4 (-X) | IVORY BONE, BRONZE PATINA & RING"),
        render_model_view(mingyan, diff_img, emis_img, 620, 680, (-22, 46, 152), (0, 35, 8), title="6. BACK VIEW | ORGANIC JAGGED RIFT SPINE & TAIL"),
    ]
    qa_path = os.path.join(prev_dir, "mingyan_wave3_cataclysm_qa.png")
    make_contact_sheet(qa_views, cols=3).save(qa_path)
    print("[QA] Saved:", qa_path)

    pose_views = [
        render_model_view(mingyan, diff_img, emis_img, 540, 600, (66, 44, -140), (0, 30, -4), clip=anim_map["flame_slam"], anim_t=0.76, title="POSE: FLAME SLAM"),
        render_model_view(mingyan, diff_img, emis_img, 540, 600, (-68, 46, -146), (0, 36, 0), clip=anim_map["specter_ring"], anim_t=0.95, title="POSE: SPECTER RING"),
        render_model_view(mingyan, diff_img, emis_img, 540, 600, (14, 48, -168), (0, 38, 0), clip=anim_map["rift_rampage"], anim_t=1.15, title="POSE: 50% RIFT RAMPAGE"),
        render_model_view(mingyan, diff_img, emis_img, 540, 600, (56, 36, -124), (0, 24, -4), clip=anim_map["staggered"], anim_t=0.40, title="POSE: STAGGERED"),
    ]
    poses_qa_path = os.path.join(prev_dir, "mingyan_wave3_poses_qa.png")
    make_contact_sheet(pose_views, cols=2).save(poses_qa_path)
    print("[QA] Saved:", poses_qa_path)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--stage", choices=["prebake", "final", "wave3"], default="wave3")
    args = parser.parse_args()
    run_build(args.stage)
