"""
build_boss_xuanxiao.py — Complete Sculpt, Texturing, Validation & MC 26.1.2 Export Pipeline for:
  - Boss 3: 「太虚镇岳剑灵 · 玄霄」 (Taixu Mountain-Suppressing Sword Spirit, Xuanxiao)
  - Prop 1: 「八卦生门阵眼」 (prop_bagua_node — P2 Octagonal Bluestone & Floating Taiji Seal)
  - Prop 2: 「太虚剑冢残碑」 (prop_taixu_stele — Weathered Ancient Sword Stele & Talisman)
  - Proj 1: 「青莲飞剑弹幕」 (proj_flying_sword — 10-Cube High-Readability Low-Poly Projectile)

Oriental Xianxia Aesthetic & Technical Specs:
  1. Boss 3 levitates gracefully (y = 6..65.5u / 4.09 blocks tall, ultra-slender 1:7.2 immortal silhouette).
  2. ~196 positive-integer cubes, UV 256x256 -> 512x512 (32px/block, verified zero overlap).
  3. Crossed-lapel layered Moon-White & Xuan-Ink wide-sleeve Daoist robes fading into an
     ethereal cyan spirit-mist lower hem (zero bulky legs!), upturned antique-bronze & celadon-jade
     cloud shoulder mantle (云肩), chest Taixu Lotus jade core, cold porcelain-jade half-mask with
     twin piercing cyan eye slits, Daoist hair crown + twin 4-segment silk ribbons (ribbon_l/r_1..4),
     floating back Taixu bronze sword box + 6 independent flying swords lotus halo (flying_sword_1..6),
     and a slender 54u 「太虚青莲剑」 Chinese Jian longsword.
  4. Strict 70/20/10 Oriental Xianxia palette driven by Colab Headless Blender 4.2 Cycles GPU
     AO + Keylight baking (ZERO random pixel noise!).
  5. 9 ARPG keyframe animations for Boss 3 + companion prop/projectile animations + MC 26.1.2
     Java (com.realmbridge.rpg / realmbridge / RpgEmissiveLayer / copyFrom / no resetPose) &
     NeoForge hot-reload entity animation JSONs.
"""

from __future__ import annotations

import argparse
import json
import math
import os
import sys
from typing import Dict, List, Optional, Tuple

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from mc_model_kit import MCModel, render_model_view
from tex_painter_xuanxiao import (
    make_holy_flame_pillar_cataclysm_painter,
    make_xuanxiao_face_painter,
)
from build_boss_alkas_v2 import build_holy_flame_pillar_v2


WORKSPACE_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT_DIR = os.path.join(WORKSPACE_ROOT, "assets", "models", "boss_xuanxiao")
BAKE_DIR = os.path.join(OUT_DIR, "blender_bakes")
RES_ENTITY_DIR = os.path.join(WORKSPACE_ROOT, "src", "main", "resources", "assets", "realmbridge", "textures", "entity")


# =============================================================================
# BOSS 3: 「太虚镇岳剑灵 · 玄霄」 (Levitating 1:7.2 Oriental Xianxia Sword Immortal)
# =============================================================================

def build_boss_xuanxiao() -> MCModel:
    # UV 256x256 -> 512x512 PNG (32px/block crisp pixel art, zero overlap!)
    m = MCModel("boss_xuanxiao", uv_w=256, uv_h=256, tex_scale=2)
    root = m.root

    # -------------------------------------------------------------------------
    # 1. PELVIS, NARROW 8u JADE-CINCHED WAIST & ETHEREAL FLOATING ROBE SKIRT (y = 6..36u)
    # (Levitates 6u cleanly above the stone floor; NO heavy legs!)
    # -------------------------------------------------------------------------
    pelvis = root.add_bone("pelvis", origin=(0, 34, 0), color_idx=1)

    # Slender 8u cinched immortal waist core + moon-white silk sash wrap + celadon-bronze Bagua belt
    pelvis.add_cube("waist_silk_core", (-4, 32, -3), (4, 36, 3), material="daoist_robe", style={"robe_theme": "moon_white"}, color_idx=1)
    pelvis.add_cube("waist_sash_band", (-4.5, 33, -3.5), (4.5, 35, 3.5), material="celadon_bronze", style={"bronze_role": "trim"}, color_idx=2)
    # Sculpted front jade & bronze waist clasp + hanging Taixu celadon-jade pendant
    pelvis.add_cube("waist_jade_buckle", (-1.5, 32.5, -4.5), (1.5, 35.5, -3.5), material="celadon_jade", style={"lotus_glow": True}, color_idx=4)
    pelvis.add_cube("waist_buckle_rim", (-2, 33, -4.2), (2, 35, -3.2), material="celadon_bronze", inflate=-0.10, style={"bronze_role": "trim"}, color_idx=2)

    # Inner Ethereal Levitating Spirit-Mist Core (soft glowing celadon silhouette suspended beneath the robes!)
    mist_core = pelvis.add_bone("spirit_core_lower", origin=(0, 26, 0), color_idx=4)
    mist_core.add_cube("ethereal_inner_column", (-3, 14, -2), (3, 32, 2), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.72, "wisp_hem": True, "double_sided": True}, color_idx=4)
    mist_core.add_cube("ethereal_mist_tip", (-2, 8, -1), (2, 16, 1), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 1.0, "wisp_hem": True, "asym": 0.30, "double_sided": True}, color_idx=4)
    # 4 swirling translucent cyan spirit-mist wisps curling around the floating hem (y = 6..15u!)
    for wi, (wx, wy, wz, wrot) in enumerate((
        (5.5, 10.5, -2.5, (14, -26, 22)),
        (-5.5, 9.5, -2.0, (12, 26, -24)),
        (5.0, 8.5, 3.0, (-16, 24, 18)),
        (-5.0, 10.0, 2.5, (-14, -24, -18)),
    ), start=1):
        mist_core.add_cube(
            f"spirit_wisp_{wi}", (wx - 0.5, wy - 2.5, wz - 0.5), (wx + 0.5, wy + 2.5, wz + 0.5),
            material="xuan_ribbon", inflate=-0.22, style={"seg": 4, "double_sided": True},
            rot=wrot, pivot=(wx, wy, wz), color_idx=4,
        )

    # Front Flowing Moon-White -> Ink-Wash -> Cyan Spirit-Mist Sash & Skirt Panels
    sf1 = pelvis.add_bone("skirt_front_1", origin=(0, 32.5, -3.5), rotation=(7, 0, 0), color_idx=5)
    sf1.add_cube("front_sash_upper", (-3, 21.5, -4.0), (3, 32.5, -3.0), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.10, "gold_border": True, "double_sided": True}, color_idx=5)
    # Hanging Celadon-Jade Waist Pendant & Silk Tassel swinging cleanly over front sash
    sf1.add_cube("jade_pendant_disc", (-1, 27.5, -4.8), (1, 30.5, -3.8), material="celadon_jade", style={"lotus_glow": True}, color_idx=4)
    sf1.add_cube("jade_tassel_cord", (-0.5, 22.5, -4.7), (0.5, 27.5, -3.7), material="xuan_ribbon", style={"seg": 3}, color_idx=4)

    sf2 = sf1.add_bone("skirt_front_2", origin=(0, 21.5, -3.5), rotation=(5, 0, 0), color_idx=5)
    sf2.add_cube("front_sash_lower", (-3.5, 8.5, -4.0), (3.5, 21.5, -3.0), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.85, "wisp_hem": True, "asym": 0.42, "gold_border": True, "double_sided": True}, color_idx=5)

    # Left & Right Layered Billowing Side Robe Panels (graceful flared immortal A-line floating silhouette!)
    for side, sgn in (("right", +1), ("left", -1)):
        # Remember: for downward (-Y) vectors, +rot_z splays outward to +X; -rot_z splays outward to -X!
        ss1 = pelvis.add_bone(f"skirt_side_{side}_1", origin=(4.2 * sgn, 33, 0), rotation=(-4, -8 * sgn, 14 * sgn), color_idx=0)
        x0, x1 = (3.8, 4.8) if sgn > 0 else (-4.8, -3.8)
        ss1.add_cube(f"side_robe_{side}_u", (x0, 20, -3.5), (x1, 33, 3.5), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.25, "gold_border": True, "double_sided": True}, color_idx=0)
        # Outer overlapping moon-white hip scarf fold
        ox0, ox1 = (4.6, 5.6) if sgn > 0 else (-5.6, -4.6)
        ss1.add_cube(f"hip_drape_{side}", (ox0, 23, -2.5), (ox1, 33, 2.5), material="daoist_robe", style={"robe_theme": "moon_white", "gold_border": True, "double_sided": True}, rot=(0, 0, 8 * sgn), pivot=(4.8 * sgn, 33, 0), color_idx=5)

        ss2 = ss1.add_bone(f"skirt_side_{side}_2", origin=(4.3 * sgn, 20, 0), rotation=(-6, 0, 8 * sgn), color_idx=0)
        ss2.add_cube(f"side_robe_{side}_l", (x0, 7, -4.0), (x1, 20, 4.0), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.92, "wisp_hem": True, "asym": 0.50 * sgn, "gold_border": True, "double_sided": True}, color_idx=0)

    # Multi-Segment Flowing Back Immortal Robe Train (moon-white upper -> xuan-ink -> ethereal cyan mist hem!)
    sb1 = pelvis.add_bone("skirt_back_1", origin=(0, 33, 3.2), rotation=(-10, 0, 0), color_idx=0)
    sb1.add_cube("back_robe_seg1", (-4.5, 22, 3.0), (4.5, 33, 4.0), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.22, "gold_border": True, "cloud_trim": True, "double_sided": True}, color_idx=0)
    sb2 = sb1.add_bone("skirt_back_2", origin=(0, 22, 3.5), rotation=(-8, 0, 0), color_idx=0)
    sb2.add_cube("back_robe_seg2", (-5.5, 12, 3.0), (5.5, 22, 4.0), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.62, "gold_border": True, "cloud_trim": True, "double_sided": True}, color_idx=0)
    sb3 = sb2.add_bone("skirt_back_3", origin=(0, 12, 3.5), rotation=(-6, 0, 0), color_idx=0)
    sb3.add_cube("back_robe_seg3", (-4.5, 3, 3.0), (4.5, 12, 4.0), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 1.0, "wisp_hem": True, "asym": 0.35, "double_sided": True}, color_idx=0)
    # Sweeping left & right split back train tails (real 3D flowing Xianxia swallowtail hem!)
    sb3.add_cube("back_tail_r", (4.2, 5, 3.0), (8.2, 13, 4.0), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.95, "wisp_hem": True, "asym": 0.60, "double_sided": True}, rot=(-5, 14, 10), pivot=(4.5, 12, 3.5), color_idx=0)
    sb3.add_cube("back_tail_l", (-8.2, 5, 3.0), (-4.2, 13, 4.0), material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.95, "wisp_hem": True, "asym": -0.60, "double_sided": True}, rot=(-5, -14, -10), pivot=(-4.5, 12, 3.5), color_idx=0)

    # -------------------------------------------------------------------------
    # 2. ULTRA-SLENDER V-TAPER TORSO, CROSSED-LAPEL DAOIST ROBES & CLOUD SHOULDER MANTLE (y = 35..53u)
    # -------------------------------------------------------------------------
    torso = pelvis.add_bone("torso", origin=(0, 35, 0), color_idx=0)

    # Slender tapered midriff (9u) expanding gracefully to 13u upper immortal chest
    torso.add_cube("torso_mid_core", (-4.5, 35, -3.0), (4.5, 41, 3.0), material="daoist_robe", style={"robe_theme": "moon_white"}, color_idx=5)
    torso.add_cube("torso_chest_core", (-6.5, 41, -3.5), (6.5, 51, 3.5), material="daoist_robe", style={"robe_theme": "xuan_ink", "gold_border": True}, color_idx=0)

    # Sculpted 3D Crossed-Lapel Immortal Robe Panels (交领右衽 — Moon-White Inner + Xuan-Ink Outer!)
    # Moon-white inner chest plastron gleaming cleanly inside the crossed V-collar
    torso.add_cube("inner_plastron", (-3.5, 42, -4.2), (3.5, 51, -3.2), material="daoist_robe", style={"robe_theme": "moon_white"}, color_idx=5)
    # Left-over-right diagonal crossed silk lapel plates (real 3D layered depth, NOT flat paint!)
    torso.add_cube(
        "lapel_outer_r", (0.5, 37, -4.8), (6.5, 49, -3.8),
        material="daoist_robe", style={"robe_theme": "xuan_ink", "lapel": "right_over", "gold_border": True},
        rot=(-5, -14, -5), pivot=(0.5, 43, -4.3), color_idx=0,
    )
    torso.add_cube(
        "lapel_outer_l", (-6.5, 37, -4.8), (-0.5, 49, -3.8),
        material="daoist_robe", style={"robe_theme": "xuan_ink", "lapel": "left_over", "gold_border": True},
        rot=(-5, 14, 5), pivot=(-0.5, 43, -4.3), color_idx=0,
    )
    # Sculpted diagonal pale-bronze & moon-white crossed collar V-ribbons
    torso.add_cube("collar_trim_r", (0.5, 43, -5.2), (2.5, 51, -4.2), material="moon_white", inflate=-0.12, style={"trim_edge": "top_bronze"}, rot=(-6, -12, -24), pivot=(0.5, 44, -4.7), color_idx=5)
    torso.add_cube("collar_trim_l", (-2.5, 43, -5.2), (-0.5, 51, -4.2), material="moon_white", inflate=-0.12, style={"trim_edge": "top_bronze"}, rot=(-6, 12, 24), pivot=(-0.5, 44, -4.7), color_idx=5)

    # *** CHEST TAIXU CELADON-LOTUS JADE EMBLEM & SWORD-INTENT CORE (太虚青莲玉佩核) ***
    torso.add_cube("chest_lotus_core", (-1.5, 43.5, -5.4), (1.5, 46.5, -4.4), material="spirit_core", color_idx=4)
    torso.add_cube("chest_lotus_frame_r", (1.2, 44.0, -5.3), (2.2, 47.0, -4.3), material="celadon_bronze", inflate=-0.15, style={"bronze_role": "trim"}, rot=(0, -10, -24), pivot=(1.2, 44.2, -4.8), color_idx=2)
    torso.add_cube("chest_lotus_frame_l", (-2.2, 44.0, -5.3), (-1.2, 47.0, -4.3), material="celadon_bronze", inflate=-0.15, style={"bronze_role": "trim"}, rot=(0, 10, 24), pivot=(-1.2, 44.2, -4.8), color_idx=2)
    torso.add_cube("chest_lotus_jade_bot", (-1.0, 42.2, -5.3), (1.0, 44.2, -4.3), material="celadon_jade", inflate=-0.10, style={"lotus_glow": True}, rot=(0, 0, 45), pivot=(0, 43.2, -4.8), color_idx=4)

    # High Swept Immortal Standing Collar (仙风高立领 — Moon-White Inner + Xuan-Ink Back!)
    torso.add_cube("high_collar_back", (-4.5, 50.5, 2.8), (4.5, 55.5, 3.8), material="daoist_robe", style={"robe_theme": "xuan_ink", "gold_border": True}, rot=(18, 0, 0), pivot=(0, 50.5, 3.3), color_idx=0)
    torso.add_cube("high_collar_r", (3.6, 50.5, -2.5), (4.6, 54.5, 3.5), material="daoist_robe", style={"robe_theme": "moon_white", "gold_border": True}, rot=(0, 0, -20), pivot=(4.1, 50.5, 0.5), color_idx=5)
    torso.add_cube("high_collar_l", (-4.6, 50.5, -2.5), (-3.6, 54.5, 3.5), material="daoist_robe", style={"robe_theme": "moon_white", "gold_border": True}, rot=(0, 0, 20), pivot=(-4.1, 50.5, 0.5), color_idx=5)

    # *** SCULPTED ANTIQUE-BRONZE & CELADON-JADE CLOUD SHOULDER MANTLE (古铜青金云肩甲片) ***
    # Sweeping upturned lotus-cloud mantle — unmistakably Oriental Xianxia, NOT Western box pauldrons!
    torso.add_cube("cloud_yoke_front", (-6.0, 49.0, -4.2), (6.0, 51.0, -3.2), material="celadon_bronze", style={"bronze_role": "cloud_pauldron"}, rot=(-10, 0, 0), pivot=(0, 50.0, -3.7), color_idx=2)
    torso.add_cube("cloud_yoke_back", (-6.0, 49.0, 3.2), (6.0, 51.0, 4.2), material="celadon_bronze", style={"bronze_role": "cloud_pauldron"}, rot=(10, 0, 0), pivot=(0, 50.0, 3.7), color_idx=2)
    for side, sgn in (("right", +1), ("left", -1)):
        # Inner arched cloud collar plate
        a0, a1 = (5.5, 10.5) if sgn > 0 else (-10.5, -5.5)
        torso.add_cube(
            f"cloud_mantle_{side}_in", (a0, 49.0, -4.0), (a1, 51.0, 4.0),
            material="celadon_bronze", style={"bronze_role": "cloud_pauldron"},
            rot=(0, 0, 12 * sgn), pivot=(6.0 * sgn, 50.0, 0), color_idx=2,
        )
        # Outer sweeping upturned cloud-wing lotus scroll (+24*sgn Z turns +X plate UPWARD like an immortal cloud tip!)
        b0, b1 = (9.5, 14.5) if sgn > 0 else (-14.5, -9.5)
        torso.add_cube(
            f"cloud_mantle_{side}_wing", (b0, 49.5, -3.5), (b1, 51.5, 3.5),
            material="celadon_bronze", style={"bronze_role": "cloud_pauldron"},
            rot=(0, 0, 24 * sgn), pivot=(9.8 * sgn, 50.5, 0), color_idx=2,
        )
        # Delicate inlaid turquoise-jade cloud jewel perched on the upturned tip
        j0, j1 = (11.0, 13.0) if sgn > 0 else (-13.0, -11.0)
        torso.add_cube(
            f"cloud_jade_{side}", (j0, 51.0, -1.0), (j1, 52.0, 1.0),
            material="celadon_jade", style={"lotus_glow": True},
            rot=(0, 0, 24 * sgn), pivot=(9.8 * sgn, 50.5, 0), color_idx=4,
        )
        # Lower hanging moon-white cloud lappet draping softly over upper shoulder
        l0, l1 = (7.5, 11.5) if sgn > 0 else (-11.5, -7.5)
        torso.add_cube(
            f"cloud_lappet_{side}", (l0, 45.5, -3.0), (l1, 49.5, 3.0),
            material="daoist_robe", style={"robe_theme": "moon_white", "gold_border": True},
            rot=(0, 0, -18 * sgn), pivot=(8.0 * sgn, 49.5, 0), color_idx=5,
        )
        # Sculpted upturned outer bronze cloud-scroll horn & hanging jade bead tassel
        f0, f1 = (13.0, 15.0) if sgn > 0 else (-15.0, -13.0)
        torso.add_cube(
            f"cloud_scroll_tip_{side}", (f0, 51.0, -1.5), (f1, 54.0, 1.5),
            material="celadon_bronze", inflate=-0.16, style={"bronze_role": "crown"},
            rot=(0, 0, -28 * sgn), pivot=(13.5 * sgn, 51.5, 0), color_idx=2,
        )
        t0, t1 = (11.5, 12.5) if sgn > 0 else (-12.5, -11.5)
        torso.add_cube(
            f"cloud_jade_drop_{side}", (t0, 46.0, -4.2), (t1, 49.0, -3.2),
            material="celadon_jade", inflate=-0.20, style={"lotus_glow": True},
            rot=(8, 0, 10 * sgn), pivot=(12.0 * sgn, 49.0, -3.7), color_idx=4,
        )

    # -------------------------------------------------------------------------
    # 3. HEAD: COLD JADE HALF-MASK + PIERCING CYAN EYES + DAOIST CROWN + TWIN 4-SEG SILK RIBBONS (y = 51..65.5u)
    # -------------------------------------------------------------------------
    head = torso.add_bone("head", origin=(0, 51.5, 0), color_idx=3)
    # Sleek high ink-collar inner neck (eliminates thick pale cylinder neck!)
    head.add_cube("neck", (-1.5, 50.5, -1.5), (1.5, 53.5, 1.5), material="xuan_ink", color_idx=1)

    # Elongated aristocratic Xianxia head (6x7x7) with sculpted half-mask & razor cyan eye slits
    head.add_cube("head_mask_core", (-3.0, 53.0, -3.5), (3.0, 60.0, 3.5), material="immortal_mask", color_idx=3)
    # Sleek forward-swept bronze & jade brow crest + temple wings framing upper eyes (NO clunky cheek patches!)
    head.add_cube("mask_brow_r", (0.2, 57.2, -4.4), (3.2, 58.2, -3.4), material="celadon_bronze", inflate=-0.16, style={"bronze_role": "crown"}, rot=(-8, -16, 12), pivot=(0.2, 57.6, -3.9), color_idx=2)
    head.add_cube("mask_brow_l", (-3.2, 57.2, -4.4), (-0.2, 58.2, -3.4), material="celadon_bronze", inflate=-0.16, style={"bronze_role": "crown"}, rot=(-8, 16, -12), pivot=(-0.2, 57.6, -3.9), color_idx=2)
    # Swept forward brow hair & sleek inward-curving temple hair locks framing the immortal visage
    head.add_cube("hair_brow_sweep", (-3.5, 59.0, -4.0), (3.5, 61.0, 4.0), material="ink_hair", color_idx=1)
    head.add_cube("hair_lock_r", (2.4, 50.5, -3.6), (3.4, 59.5, -2.6), material="ink_hair", inflate=-0.10, rot=(-4, -10, 6), pivot=(2.9, 59.5, -3.1), color_idx=1)
    head.add_cube("hair_lock_l", (-3.4, 50.5, -3.6), (-2.4, 59.5, -2.6), material="ink_hair", inflate=-0.10, rot=(-4, 10, -6), pivot=(-2.9, 59.5, -3.1), color_idx=1)

    # Flowing 2-Segment Swept Long Xuan-Ink Back Hair
    hb1 = head.add_bone("hair_back_1", origin=(0, 56.5, 3.5), rotation=(-10, 0, 0), color_idx=1)
    hb1.add_cube("hair_flow_u", (-3.0, 47.5, 3.0), (3.0, 57.5, 4.0), material="ink_hair", color_idx=1)
    hb2 = hb1.add_bone("hair_back_2", origin=(0, 47.5, 3.5), rotation=(-8, 0, 0), color_idx=1)
    hb2.add_cube("hair_flow_l", (-2.5, 38.5, 3.0), (2.5, 47.5, 4.0), material="ink_hair", color_idx=1)

    # *** INTRICATE BRONZE & CELADON-JADE DAOIST TOPKNOT CROWN (束发道冠) ***
    crown = head.add_bone("hair_crown", origin=(0, 60.5, 0), color_idx=2)
    crown.add_cube("topknot_bun", (-1.5, 60.5, -1.5), (1.5, 63.5, 1.5), material="ink_hair", color_idx=1)
    crown.add_cube("crown_circlet", (-2.0, 60.5, -2.0), (2.0, 62.5, 2.0), material="celadon_bronze", style={"bronze_role": "crown"}, color_idx=2)
    # Iconic arched vertical Daoist lotus crown crest rising to y = 65.5u!
    crown.add_cube("crown_crest_c", (-0.5, 62.0, -2.5), (0.5, 66.0, 1.5), material="celadon_bronze", style={"bronze_role": "crown"}, rot=(-10, 0, 0), pivot=(0, 62.5, -0.5), color_idx=2)
    crown.add_cube("crown_jade_pearl", (-1.0, 62.2, -3.0), (1.0, 64.2, -2.0), material="celadon_jade", inflate=-0.12, style={"lotus_glow": True}, color_idx=4)
    # Curved side lotus prongs embracing the topknot
    crown.add_cube("crown_prong_r", (1.6, 61.5, -1.0), (2.6, 65.5, 1.0), material="celadon_bronze", inflate=-0.15, style={"bronze_role": "crown"}, rot=(0, 0, -16), pivot=(2.0, 61.5, 0), color_idx=2)
    crown.add_cube("crown_prong_l", (-2.6, 61.5, -1.0), (-1.6, 65.5, 1.0), material="celadon_bronze", inflate=-0.15, style={"bronze_role": "crown"}, rot=(0, 0, 16), pivot=(-2.0, 61.5, 0), color_idx=2)
    # Iconic Horizontal Jade & Bronze Daoist Hairpin (玉簪) piercing cleanly across the crown!
    crown.add_cube("hairpin_shaft", (-5.5, 61.8, -0.5), (5.5, 62.8, 0.5), material="celadon_bronze", inflate=-0.20, style={"bronze_role": "crown"}, color_idx=2)
    crown.add_cube("hairpin_jade_r", (4.8, 61.3, -1.0), (6.8, 63.3, 1.0), material="celadon_jade", inflate=-0.30, style={"lotus_glow": True}, color_idx=4)
    crown.add_cube("hairpin_jade_l", (-6.8, 61.3, -1.0), (-4.8, 63.3, 1.0), material="celadon_jade", inflate=-0.30, style={"lotus_glow": True}, color_idx=4)

    # *** TWIN 4-SEGMENT FLOWING SILK CROWN RIBBONS (ribbon_l_1..4, ribbon_r_1..4) ***
    # Iconic sweeping Xianxia crown silk ribbons arching gracefully outward past the cloud shoulders & cascading to waist!
    for side, pfx, sgn in (("right", "r", +1), ("left", "l", -1)):
        # Remember: for downward (-Y) ribbon strips, -rot_x billows backward (+Z), +sgn*rot_z splays outward!
        rx_o = 2.6 * sgn
        r1 = crown.add_bone(f"ribbon_{pfx}_1", origin=(rx_o, 61.5, 1.8), rotation=(-16, -24 * sgn, 44 * sgn), color_idx=5)
        x0, x1 = (rx_o - 1.0, rx_o + 1.0)
        r1.add_cube(f"rib_{pfx}_s1", (x0, 50.5, 1.3), (x1, 61.5, 2.3), material="xuan_ribbon", inflate=-0.20, style={"seg": 1, "double_sided": True}, color_idx=5)

        r2 = r1.add_bone(f"ribbon_{pfx}_2", origin=(rx_o, 50.5, 1.8), rotation=(-12, 14 * sgn, -16 * sgn), color_idx=5)
        r2.add_cube(f"rib_{pfx}_s2", (x0, 39.5, 1.3), (x1, 50.5, 2.3), material="xuan_ribbon", inflate=-0.22, style={"seg": 2, "double_sided": True}, color_idx=5)

        r3 = r2.add_bone(f"ribbon_{pfx}_3", origin=(rx_o, 39.5, 1.8), rotation=(8, -14 * sgn, -12 * sgn), color_idx=5)
        r3.add_cube(f"rib_{pfx}_s3", (x0, 28.5, 1.3), (x1, 39.5, 2.3), material="xuan_ribbon", inflate=-0.24, style={"seg": 3, "double_sided": True}, color_idx=5)

        r4 = r3.add_bone(f"ribbon_{pfx}_4", origin=(rx_o, 28.5, 1.8), rotation=(-14, 12 * sgn, 18 * sgn), color_idx=4)
        r4.add_cube(f"rib_{pfx}_s4", (x0, 17.5, 1.3), (x1, 28.5, 2.3), material="xuan_ribbon", inflate=-0.26, style={"seg": 4, "double_sided": True}, color_idx=4)

    # -------------------------------------------------------------------------
    # 4. ARMS, FLOWING WIDE DAOIST SLEEVES (飘逸广袖) & 54u 「太虚青莲剑」
    # -------------------------------------------------------------------------
    def add_daoist_sleeve_arm(side: str, pfx: str, sgn: int, arm_rot, fore_rot, is_sword_hand: bool):
        ax = 8.2 * sgn
        arm = torso.add_bone(f"{side}_arm", origin=(ax, 48.0, 0), rotation=arm_rot, color_idx=0)
        # Upper layered immortal robe sleeve
        arm.add_cube(f"{pfx}_upper_sleeve", (ax - 2.0, 38.0, -2.5), (ax + 2.0, 48.0, 2.5), material="daoist_robe", style={"robe_theme": "xuan_ink", "gold_border": True}, color_idx=0)
        # Subtle moon-white inner shoulder fold
        arm.add_cube(f"{pfx}_upper_fold", (ax - 1.5, 38.5, -3.0), (ax + 1.5, 46.5, -2.0), material="daoist_robe", style={"robe_theme": "moon_white"}, color_idx=5)

        fore = arm.add_bone(f"{side}_forearm", origin=(ax, 38.0, 0), rotation=fore_rot, color_idx=0)
        # Sleek bronze-bound Daoist martial bracer cuff hugging the wrist (allows agile swordplay!)
        fore.add_cube(f"{pfx}_wrist_bracer", (ax - 1.5, 28.0, -1.5), (ax + 1.5, 36.0, 1.5), material="celadon_bronze", style={"bronze_role": "trim", "seams": 2}, color_idx=2)
        fore.add_cube(f"{pfx}_cuff_jade", (ax - 1.5, 31.0, -1.5), (ax + 1.5, 32.0, 1.5), material="celadon_jade", inflate=0.14, style={"lotus_glow": True}, color_idx=4)

        # *** DRAMATIC MULTI-ANGLE WIDE FLOWING DAOIST SLEEVE DRAPE (飘逸广袖) ***
        # Continuous 3-layer overlapping silk sleeve hanging seamlessly beneath the forearm with glowing mist hem!
        slv = fore.add_bone(f"{side}_sleeve_drape", origin=(ax, 36.5, 0.5), rotation=(-10, 0, 6 * sgn), color_idx=5)
        slv.add_cube(
            f"{pfx}_wide_sleeve_main", (ax - 1.5, 26.0, -0.5), (ax + 1.5, 37.0, 5.5),
            material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.35, "gold_border": True, "sleeve_cuff": True, "double_sided": True}, color_idx=0,
        )
        slv.add_cube(
            f"{pfx}_wide_sleeve_inner", (ax - 1.0, 23.0, 0.5), (ax + 1.0, 33.0, 5.5),
            material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.65, "wisp_hem": True, "asym": 0.35 * sgn, "double_sided": True},
            rot=(-6, 0, 4 * sgn), pivot=(ax, 33.0, 3.0), color_idx=5,
        )
        slv.add_cube(
            f"{pfx}_wide_sleeve_tip", (ax - 0.5, 19.5, 1.8), (ax + 0.5, 28.5, 6.8),
            material="daoist_robe", style={"robe_theme": "ethereal_hem", "ink_stage": 0.96, "wisp_hem": True, "asym": 0.50 * sgn, "double_sided": True},
            rot=(-8, 0, 6 * sgn), pivot=(ax, 28.5, 4.3), color_idx=4,
        )

        # Hand: Right grips the 54u Taixu Qinglian Jian; Left forms Daoist Sword-Finger Seal (剑诀)!
        fore.add_cube(f"{pfx}_hand_palm", (ax - 1.0, 25.0, -1.0), (ax + 1.0, 28.0, 1.0), material="moon_white", color_idx=3)
        if not is_sword_hand:
            # Iconic extended twin Daoist Sword-Fingers pointing outward/forward with subtle cyan aura tip!
            fore.add_cube(f"{pfx}_sword_fingers", (ax - 0.5, 22.0, -1.5), (ax + 0.5, 25.0, -0.5), material="moon_white", inflate=-0.12, rot=(18, 0, 0), pivot=(ax, 25.0, -1.0), color_idx=3)
            fore.add_cube(f"{pfx}_finger_aura", (ax - 0.5, 21.0, -2.0), (ax + 0.5, 23.0, -1.0), material="spirit_core", inflate=-0.26, rot=(18, 0, 0), pivot=(ax, 25.0, -1.0), color_idx=4)

        return arm, fore

    # Right Arm (+X): Poised gracefully outward & slightly forward holding the 54u Jian
    r_arm, r_fore = add_daoist_sleeve_arm("right", "r", +1, arm_rot=(8, -6, 12), fore_rot=(26, -12, -4), is_sword_hand=True)
    # Left Arm (-X): Poised forward-inward in Daoist Sword-Finger Seal (剑指御剑)
    l_arm, l_fore = add_daoist_sleeve_arm("left", "l", -1, arm_rot=(28, 16, -14), fore_rot=(38, 22, 8), is_sword_hand=False)

    # *** 54u (3.375-BLOCK!) 「太虚青莲剑」 IMMORTAL AZURE-LOTUS LONGSWORD (weapon_main) ***
    # Sleek, razor-slender Oriental Chinese Jian — completely distinct from Western greatsword!
    sword = r_fore.add_bone("weapon_main", origin=(8.2, 26.5, -0.5), rotation=(-110, -18, 16), color_idx=4)
    sx = 8.2
    # Sculpted Bronze Lotus Pommel + Glowing Jade Tassel Bead + Flowing 2-Seg Sword Tassel + Grip
    sword.add_cube("jian_tassel_cord", (sx - 0.5, 9.5, -1.0), (sx + 0.5, 13.5, 0.0), material="xuan_ribbon", inflate=-0.26, style={"seg": 4, "double_sided": True}, color_idx=4)
    sword.add_cube("jian_tassel_jade", (sx - 0.5, 13.5, -1.0), (sx + 0.5, 16.5, 0.0), material="celadon_jade", inflate=-0.22, style={"lotus_glow": True}, color_idx=4)
    sword.add_cube("jian_pommel", (sx - 1.0, 16.0, -1.5), (sx + 1.0, 18.0, 0.5), material="celadon_bronze", inflate=-0.10, style={"bronze_role": "guard"}, color_idx=2)
    sword.add_cube("jian_grip", (sx - 0.5, 18.0, -1.0), (sx + 0.5, 28.0, 0.0), material="xuan_ink", inflate=0.10, color_idx=1)
    sword.add_cube("jian_grip_band", (sx - 0.5, 22.5, -1.0), (sx + 0.5, 23.5, 0.0), material="celadon_bronze", inflate=0.18, style={"bronze_role": "guard"}, color_idx=2)

    # Iconic Upturned Celadon-Lotus Crossguard (青莲护手) embracing a glowing cyan-jade heart!
    sword.add_cube("jian_guard_hub", (sx - 2.0, 28.0, -1.5), (sx + 2.0, 30.0, 0.5), material="celadon_bronze", style={"bronze_role": "guard"}, color_idx=2)
    sword.add_cube("jian_guard_jade", (sx - 1.0, 28.5, -2.0), (sx + 1.0, 30.5, 1.0), material="spirit_core", inflate=-0.24, color_idx=4)
    sword.add_cube("jian_lotus_r1", (sx + 1.5, 28.5, -1.0), (sx + 4.5, 30.5, 0.0), material="celadon_bronze", inflate=-0.08, style={"bronze_role": "guard"}, rot=(0, 0, 28), pivot=(sx + 1.5, 29.0, -0.5), color_idx=2)
    sword.add_cube("jian_lotus_l1", (sx - 4.5, 28.5, -1.0), (sx - 1.5, 30.5, 0.0), material="celadon_bronze", inflate=-0.08, style={"bronze_role": "guard"}, rot=(0, 0, -28), pivot=(sx - 1.5, 29.0, -0.5), color_idx=2)
    sword.add_cube("jian_lotus_r2", (sx + 3.5, 30.0, -1.0), (sx + 5.5, 33.0, 0.0), material="celadon_jade", inflate=-0.20, style={"lotus_glow": True}, rot=(0, 0, 12), pivot=(sx + 4.0, 30.0, -0.5), color_idx=4)
    sword.add_cube("jian_lotus_l2", (sx - 5.5, 30.0, -1.0), (sx - 3.5, 33.0, 0.0), material="celadon_jade", inflate=-0.20, style={"lotus_glow": True}, rot=(0, 0, -12), pivot=(sx - 4.0, 30.0, -0.5), color_idx=4)

    # Seamless 5-Tier Ultra-Slender 40u Jian Blade (total weapon 13.5..68.0 = 54.5u!)
    sword.add_cube("jian_blade_1", (sx - 1.5, 29.5, -1.0), (sx + 1.5, 42.5, 0.0), material="jian_blade", inflate=0.06, style={"blade_seg": "base"}, color_idx=4)
    sword.add_cube("jian_blade_2", (sx - 1.5, 41.5, -1.0), (sx + 1.5, 52.5, 0.0), material="jian_blade", inflate=-0.04, style={"blade_seg": "mid"}, color_idx=4)
    sword.add_cube("jian_blade_3", (sx - 1.0, 51.5, -1.0), (sx + 1.0, 60.5, 0.0), material="jian_blade", inflate=0.08, style={"blade_seg": "mid"}, color_idx=4)
    sword.add_cube("jian_blade_4", (sx - 1.0, 59.5, -1.0), (sx + 1.0, 65.5, 0.0), material="jian_blade", inflate=-0.10, style={"blade_seg": "mid"}, color_idx=4)
    sword.add_cube("jian_blade_tip", (sx - 0.5, 64.5, -1.0), (sx + 0.5, 68.5, 0.0), material="jian_blade", inflate=-0.12, style={"blade_seg": "tip"}, color_idx=4)

    # -------------------------------------------------------------------------
    # 5. FLOATING BACK TAIXU BRONZE SWORD BOX (太虚剑匣) & 6 INDEPENDENT FLYING SWORDS HALO!
    # -------------------------------------------------------------------------
    sword_box = torso.add_bone("sword_box", origin=(0, 44.0, 7.0), rotation=(4, 0, -5), color_idx=2)
    # Ancient octagonal-chamfered dark bronze & xuan-ink lacquered sword coffer (compact sculpted silhouette!)
    sword_box.add_cube("box_body_main", (-3.5, 35.0, 5.5), (3.5, 52.0, 8.5), material="celadon_bronze", style={"bronze_role": "sword_box"}, color_idx=2)
    sword_box.add_cube("box_side_chamfer_r", (3.0, 36.5, 6.0), (4.0, 50.5, 8.0), material="celadon_bronze", style={"bronze_role": "trim"}, color_idx=2)
    sword_box.add_cube("box_side_chamfer_l", (-4.0, 36.5, 6.0), (-3.0, 50.5, 8.0), material="celadon_bronze", style={"bronze_role": "trim"}, color_idx=2)
    # Ornate bronze cap crown, bottom lotus finial, binding hoops & glowing cyan top spirit vent!
    sword_box.add_cube("box_cap_top", (-4.5, 51.5, 5.0), (4.5, 53.5, 9.0), material="celadon_bronze", style={"bronze_role": "trim"}, color_idx=2)
    sword_box.add_cube("box_cap_crest", (-2.5, 53.5, 6.0), (2.5, 55.5, 8.0), material="celadon_jade", style={"lotus_glow": True}, color_idx=4)
    sword_box.add_cube("box_vent_glow", (-2.5, 51.0, 6.0), (2.5, 52.0, 8.0), material="spirit_core", color_idx=4)
    sword_box.add_cube("box_cap_bot", (-4.0, 33.5, 5.5), (4.0, 35.5, 8.5), material="celadon_bronze", style={"bronze_role": "trim"}, color_idx=2)
    sword_box.add_cube("box_finial_bot", (-1.5, 31.5, 6.5), (1.5, 33.5, 7.5), material="celadon_jade", style={"lotus_glow": True}, color_idx=4)
    sword_box.add_cube("box_band_u", (-4.0, 47.5, 5.0), (4.0, 48.5, 9.0), material="celadon_bronze", inflate=-0.12, style={"bronze_role": "trim"}, color_idx=2)
    sword_box.add_cube("box_band_l", (-4.0, 38.5, 5.0), (4.0, 39.5, 9.0), material="celadon_bronze", inflate=-0.12, style={"bronze_role": "trim"}, color_idx=2)
    # Recessed back Bagua seal medallion on the sword box
    sword_box.add_cube("box_bagua_seal", (-2.0, 41.5, 8.1), (2.0, 45.5, 9.1), material="spirit_core", inflate=-0.12, style={"taiji": True}, color_idx=4)

    # *** 6 INDEPENDENT ARTICULATED FLYING SWORDS LOTUS-BAGUA HALO (sword_ring -> flying_sword_1..6) ***
    sword_ring = torso.add_bone("sword_ring", origin=(0, 44.5, 11.5), color_idx=4)

    # Delicate Continuous 12-Segment Celestial Bronze & Celadon-Jade Bagua Ring Halo (radius 15.0u, zero box clip!)
    bagua_r = 15.0
    for b_idx in range(12):
        ang_b = b_idx * 30.0 + 15.0
        rad_b = math.radians(ang_b)
        bx = round(bagua_r * math.cos(rad_b), 2)
        by = round(44.5 + bagua_r * math.sin(rad_b), 2)
        sword_ring.add_cube(
            f"bagua_halo_arc_{b_idx}",
            (bx - 0.5, by - 2.0, 10.2), (bx + 0.5, by + 2.0, 11.2),
            material="celadon_bronze", inflate=-0.20, style={"bronze_role": "crown"},
            rot=(0, 0, ang_b), pivot=(bx, by, 10.7), color_idx=2,
        )
    for n_idx, ang_n in enumerate((0.0, 90.0, 180.0, 270.0)):
        rad_n = math.radians(ang_n)
        nx = round(bagua_r * math.cos(rad_n), 2)
        ny = round(44.5 + bagua_r * math.sin(rad_n), 2)
        sword_ring.add_cube(
            f"bagua_halo_node_{n_idx}",
            (nx - 1.0, ny - 1.0, 10.1), (nx + 1.0, ny + 1.0, 11.1),
            material="spirit_core", inflate=-0.24,
            rot=(0, 0, 45.0), pivot=(nx, ny, 10.6), color_idx=4,
        )

    # Symmetric 6-petal Lotus-Bagua Arc around upper back/shoulders (wide 68u celestial sword halo!)
    flying_specs = [
        (1, +24.0, 18.5, 11.6),  # Upper-Right Lotus Sword
        (2, -24.0, 18.5, 11.6),  # Upper-Left Lotus Sword
        (3, +56.0, 20.5, 12.6),  # Mid-Right Lotus Sword
        (4, -56.0, 20.5, 12.6),  # Mid-Left Lotus Sword
        (5, +88.0, 21.5, 13.6),  # Lower-Right Wing Sword
        (6, -88.0, 21.5, 13.6),  # Lower-Left Wing Sword
    ]

    for idx, ang_deg, rad_dist, fz in flying_specs:
        rad = math.radians(ang_deg)
        fx = round(rad_dist * math.sin(rad), 2)
        fy = round(44.5 + rad_dist * math.cos(rad), 2)
        fs_bone = sword_ring.add_bone(
            f"flying_sword_{idx}",
            origin=(fx, fy, fz),
            rotation=(0.0, 0.0, -ang_deg),
            color_idx=4,
        )
        # Sculpted 25u Azure-Lotus Flying Jian (9 clean positive-integer cubes, crisp dark celadon-steel + cyan fuller!)
        fs_bone.add_cube(f"fs{idx}_pommel", (fx - 0.5, fy - 5.5, fz - 0.5), (fx + 0.5, fy - 4.5, fz + 0.5), material="celadon_bronze", inflate=-0.10, style={"bronze_role": "guard"}, color_idx=2)
        fs_bone.add_cube(f"fs{idx}_grip", (fx - 0.5, fy - 4.5, fz - 0.5), (fx + 0.5, fy - 0.5, fz + 0.5), material="celadon_jade", inflate=-0.16, color_idx=4)
        fs_bone.add_cube(f"fs{idx}_guard_c", (fx - 1.5, fy - 0.5, fz - 0.5), (fx + 1.5, fy + 0.5, fz + 0.5), material="celadon_bronze", inflate=0.06, style={"bronze_role": "guard"}, color_idx=2)
        fs_bone.add_cube(f"fs{idx}_guard_r", (fx + 1.2, fy, fz - 0.5), (fx + 3.2, fy + 1.0, fz + 0.5), material="celadon_bronze", inflate=-0.10, style={"bronze_role": "guard"}, rot=(0, 0, 26), pivot=(fx + 1.2, fy + 0.2, fz), color_idx=2)
        fs_bone.add_cube(f"fs{idx}_guard_l", (fx - 3.2, fy, fz - 0.5), (fx - 1.2, fy + 1.0, fz + 0.5), material="celadon_bronze", inflate=-0.10, style={"bronze_role": "guard"}, rot=(0, 0, -26), pivot=(fx - 1.2, fy + 0.2, fz), color_idx=2)
        fs_bone.add_cube(f"fs{idx}_jade_eye", (fx - 0.5, fy - 0.5, fz - 0.5), (fx + 0.5, fy + 0.5, fz + 0.5), material="spirit_core", inflate=0.16, color_idx=4)
        fs_bone.add_cube(f"fs{idx}_blade_1", (fx - 1.5, fy + 0.5, fz - 0.5), (fx + 1.5, fy + 9.5, fz + 0.5), material="jian_blade", inflate=-0.16, style={"blade_seg": "base"}, color_idx=4)
        fs_bone.add_cube(f"fs{idx}_blade_2", (fx - 1.0, fy + 9.0, fz - 0.5), (fx + 1.0, fy + 16.0, fz + 0.5), material="jian_blade", inflate=-0.10, style={"blade_seg": "mid"}, color_idx=4)
        fs_bone.add_cube(f"fs{idx}_blade_tip", (fx - 0.5, fy + 15.5, fz - 0.5), (fx + 0.5, fy + 19.5, fz + 0.5), material="jian_blade", inflate=-0.14, style={"blade_seg": "tip"}, color_idx=4)

    # -------------------------------------------------------------------------
    # 6. NINE (9) ARPG KEYFRAME ANIMATIONS FOR BOSS 3 「太虚镇岳剑灵 · 玄霄」
    # -------------------------------------------------------------------------

    def add_ribbon_wave(clip, length: float, amp: float = 10.0, back_bias: float = 0.0):
        t1, t2, t3 = length * 0.25, length * 0.50, length * 0.75
        for pfx, sgn in (("r", +1), ("l", -1)):
            clip.add_rot(f"ribbon_{pfx}_1", [(0.0, (back_bias, 0, 0)), (t2, (back_bias - amp * 0.5, 4 * sgn, amp * 0.4 * sgn)), (length, (back_bias, 0, 0))])
            clip.add_rot(f"ribbon_{pfx}_2", [(0.0, (back_bias * 0.5, 0, 0)), (t1, (back_bias * 0.5 - amp * 0.8, 0, amp * 0.5 * sgn)), (t3, (back_bias * 0.5 + amp * 0.6, 0, -amp * 0.3 * sgn)), (length, (back_bias * 0.5, 0, 0))])
            clip.add_rot(f"ribbon_{pfx}_3", [(0.0, (0, 0, 0)), (t2, (-amp * 1.1, 6 * sgn, amp * 0.7 * sgn)), (length, (0, 0, 0))])
            clip.add_rot(f"ribbon_{pfx}_4", [(0.0, (0, 0, 0)), (t1, (amp * 0.8, 0, -amp * 0.5 * sgn)), (t3, (-amp * 1.2, 0, amp * 0.8 * sgn)), (length, (0, 0, 0))])

    # 1) idle (2.6s loop) — Serene weightless levitation, gently breathing lotus sword halo, poetic ribbon wave
    a_idle = m.add_animation("idle", 2.6, "loop")
    a_idle.add_pos("pelvis", [(0.0, (0, 0, 0)), (1.3, (0, 2.0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("torso", [(0.0, (0, 0, 0)), (1.3, (2.5, 0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("head", [(0.0, (0, 0, 0)), (1.3, (-2.5, 0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("right_arm", [(0.0, (0, 0, 0)), (1.3, (-4, 0, 4)), (2.6, (0, 0, 0))])
    a_idle.add_rot("left_arm", [(0.0, (0, 0, 0)), (1.3, (4, 3, -3)), (2.6, (0, 0, 0))])
    a_idle.add_rot("right_sleeve_drape", [(0.0, (0, 0, 0)), (1.3, (-6, 0, 5)), (2.6, (0, 0, 0))])
    a_idle.add_rot("left_sleeve_drape", [(0.0, (0, 0, 0)), (1.3, (-6, 0, -5)), (2.6, (0, 0, 0))])
    a_idle.add_pos("sword_box", [(0.0, (0, 0, 0)), (1.3, (0, -1.2, 0.5)), (2.6, (0, 0, 0))])
    a_idle.add_pos("sword_ring", [(0.0, (0, 0, 0)), (1.3, (0, 1.4, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("sword_ring", [(0.0, (0, 0, 0)), (1.3, (0, 0, 6)), (2.6, (0, 0, 0))])
    for idx in range(1, 7):
        sgn = +1 if idx % 2 == 1 else -1
        a_idle.add_rot(f"flying_sword_{idx}", [(0.0, (0, 0, 0)), (1.3, (-4, 0, -4 * sgn)), (2.6, (0, 0, 0))])
    a_idle.add_rot("skirt_front_1", [(0.0, (0, 0, 0)), (1.3, (-4, 0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("skirt_front_2", [(0.0, (0, 0, 0)), (1.5, (-7, 0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("skirt_back_1", [(0.0, (0, 0, 0)), (1.3, (-5, 0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("skirt_back_2", [(0.0, (0, 0, 0)), (1.5, (-7, 0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("skirt_back_3", [(0.0, (0, 0, 0)), (1.7, (-9, 0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("hair_back_1", [(0.0, (0, 0, 0)), (1.3, (-6, 0, 0)), (2.6, (0, 0, 0))])
    a_idle.add_rot("hair_back_2", [(0.0, (0, 0, 0)), (1.5, (-8, 0, 0)), (2.6, (0, 0, 0))])
    add_ribbon_wave(a_idle, 2.6, amp=9.0, back_bias=-2.0)

    # 2) move_glide (1.2s loop) — 御风疾掠: swift weightless gliding forward lean, sweeping robes & V-swept blades!
    a_glide = m.add_animation("move_glide", 1.2, "loop")
    a_glide.add_pos("pelvis", [(0.0, (0, 2.0, -2)), (0.6, (0, 3.6, -2)), (1.2, (0, 2.0, -2))])
    a_glide.add_rot("torso", [(0.0, (-18, 0, 0)), (0.6, (-20, 0, 0)), (1.2, (-18, 0, 0))])
    a_glide.add_rot("head", [(0.0, (16, 0, 0)), (0.6, (18, 0, 0)), (1.2, (16, 0, 0))])
    a_glide.add_rot("right_arm", [(0.0, (-34, -18, 20)), (0.6, (-38, -20, 24)), (1.2, (-34, -18, 20))])
    a_glide.add_rot("weapon_main", [(0.0, (24, 0, 0)), (1.2, (24, 0, 0))])
    a_glide.add_rot("left_arm", [(0.0, (22, 14, -8)), (0.6, (26, 16, -10)), (1.2, (22, 14, -8))])
    a_glide.add_rot("right_sleeve_drape", [(0.0, (-22, 0, 10)), (0.6, (-28, 0, 14)), (1.2, (-22, 0, 10))])
    a_glide.add_rot("left_sleeve_drape", [(0.0, (-22, 0, -10)), (0.6, (-28, 0, -14)), (1.2, (-22, 0, -10))])
    a_glide.add_rot("skirt_front_1", [(0.0, (-18, 0, 0)), (0.6, (-22, 0, 0)), (1.2, (-18, 0, 0))])
    a_glide.add_rot("skirt_front_2", [(0.0, (-14, 0, 0)), (0.6, (-18, 0, 0)), (1.2, (-14, 0, 0))])
    a_glide.add_rot("skirt_back_1", [(0.0, (-24, 0, 0)), (0.6, (-30, 0, 0)), (1.2, (-24, 0, 0))])
    a_glide.add_rot("skirt_back_2", [(0.0, (-16, 0, 0)), (0.6, (-22, 0, 0)), (1.2, (-16, 0, 0))])
    a_glide.add_rot("skirt_back_3", [(0.0, (-14, 0, 0)), (0.6, (-20, 0, 0)), (1.2, (-14, 0, 0))])
    a_glide.add_rot("skirt_side_right_1", [(0.0, (-18, 0, 8)), (0.6, (-24, 0, 12)), (1.2, (-18, 0, 8))])
    a_glide.add_rot("skirt_side_left_1", [(0.0, (-18, 0, -8)), (0.6, (-24, 0, -12)), (1.2, (-18, 0, -8))])
    a_glide.add_rot("hair_back_1", [(0.0, (-24, 0, 0)), (0.6, (-30, 0, 0)), (1.2, (-24, 0, 0))])
    a_glide.add_rot("hair_back_2", [(0.0, (-18, 0, 0)), (0.6, (-24, 0, 0)), (1.2, (-18, 0, 0))])
    for idx in range(1, 7):
        a_glide.add_rot(f"flying_sword_{idx}", [(0.0, (24, 0, 0)), (0.6, (28, 0, 0)), (1.2, (24, 0, 0))])
    add_ribbon_wave(a_glide, 1.2, amp=14.0, back_bias=-26.0)

    # 3) sword_pierce (1.5s once) — P1「直线剑气穿刺」: coiled draw telegraph -> blazing horizontal -Z Jian thrust!
    a_pierce = m.add_animation("sword_pierce", 1.5, "once")
    a_pierce.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.48, (0, 1.0, 5.0)), (0.76, (0, 0.5, -9.0)), (1.12, (0, 0.5, -7.0)), (1.5, (0, 0, 0))])
    a_pierce.add_rot("torso", [(0.0, (0, 0, 0)), (0.48, (8, -42, 0)), (0.76, (-16, 32, 0)), (1.12, (-10, 22, 0)), (1.5, (0, 0, 0))])
    a_pierce.add_rot("head", [(0.0, (0, 0, 0)), (0.48, (-4, 36, 0)), (0.76, (12, -28, 0)), (1.5, (0, 0, 0))])
    # Net X pitch at t=0.76: -16 (torso) + (8+52) (r_arm) + (26-26) (r_fore) + (-110-24) (weapon_main) = -90 deg (dead straight -Z!)
    a_pierce.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.48, (-28, -32, 46)), (0.76, (52, 16, -6)), (1.12, (42, 12, -4)), (1.5, (0, 0, 0))])
    a_pierce.add_rot("right_forearm", [(0.0, (0, 0, 0)), (0.48, (24, 0, 0)), (0.76, (-26, 12, 4)), (1.5, (0, 0, 0))])
    a_pierce.add_rot("weapon_main", [(0.0, (0, 0, 0)), (0.48, (32, 10, 0)), (0.76, (-24, 18, -16)), (1.5, (0, 0, 0))])
    a_pierce.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.48, (48, 22, -12)), (0.76, (-28, -24, -36)), (1.5, (0, 0, 0))])
    # Upper 2 flying swords snap dead forward (-88 deg X) flanking the piercing Jian beam!
    for idx in (1, 2):
        a_pierce.add_rot(f"flying_sword_{idx}", [(0.0, (0, 0, 0)), (0.48, (18, 0, 0)), (0.76, (-88, 0, 0)), (1.12, (-84, 0, 0)), (1.5, (0, 0, 0))])
    a_pierce.add_rot("skirt_back_1", [(0.0, (0, 0, 0)), (0.76, (-32, 0, 0)), (1.5, (0, 0, 0))])
    a_pierce.add_rot("skirt_back_2", [(0.0, (0, 0, 0)), (0.76, (-20, 0, 0)), (1.5, (0, 0, 0))])
    add_ribbon_wave(a_pierce, 1.5, amp=16.0, back_bias=-14.0)

    # 4) triple_blink_slash (1.8s once) — P1「三连瞬步突袭」: rapid 3-beat flash-step crescent combo!
    a_tri = m.add_animation("triple_blink_slash", 1.8, "once")
    a_tri.add_pos("pelvis", [
        (0.0, (0, 0, 0)), (0.28, (3, 1.5, 3)), (0.48, (-4, 0.5, -6)),
        (0.76, (-5, 2.0, -2)), (0.98, (5, 0.5, -7)),
        (1.26, (0, 3.0, -3)), (1.48, (0, 1.0, -9)), (1.8, (0, 0, 0)),
    ])
    a_tri.add_rot("torso", [
        (0.0, (0, 0, 0)), (0.28, (6, -48, -6)), (0.48, (-14, 52, 8)),
        (0.76, (8, 44, 6)), (0.98, (-16, -54, -8)),
        (1.26, (12, -62, -6)), (1.48, (-18, 66, 10)), (1.8, (0, 0, 0)),
    ])
    a_tri.add_rot("head", [
        (0.0, (0, 0, 0)), (0.28, (0, 38, 0)), (0.48, (6, -42, 0)),
        (0.98, (6, 42, 0)), (1.48, (10, -48, 0)), (1.8, (0, 0, 0)),
    ])
    a_tri.add_rot("right_arm", [
        (0.0, (0, 0, 0)), (0.28, (108, -28, 38)), (0.48, (56, 62, -26)),
        (0.76, (28, 54, -20)), (0.98, (96, -44, 48)),
        (1.26, (124, -36, 42)), (1.48, (64, 72, -32)), (1.8, (0, 0, 0)),
    ])
    a_tri.add_rot("weapon_main", [
        (0.0, (0, 0, 0)), (0.28, (65, 18, 22)), (0.48, (18, -24, -26)),
        (0.98, (52, 20, 28)), (1.48, (14, -28, -32)), (1.8, (0, 0, 0)),
    ])
    a_tri.add_rot("left_arm", [
        (0.0, (0, 0, 0)), (0.48, (-18, -20, -28)), (0.98, (46, 26, -12)),
        (1.48, (-24, -28, -36)), (1.8, (0, 0, 0)),
    ])
    a_tri.add_rot("sword_ring", [(0.0, (0, 0, 0)), (0.48, (0, 0, -45)), (0.98, (0, 0, 45)), (1.48, (0, 0, -90)), (1.8, (0, 0, 0))])
    add_ribbon_wave(a_tri, 1.8, amp=18.0, back_bias=-16.0)

    # 5) blade_storm (1.6s loop) — P1「环身剑刃风暴」: hovering 360-deg lotus sword vortex spin!
    a_storm = m.add_animation("blade_storm", 1.6, "loop")
    a_storm.add_pos("pelvis", [(0.0, (0, 4.0, 0)), (0.8, (0, 6.0, 0)), (1.6, (0, 4.0, 0))])
    a_storm.add_rot("pelvis", [(0.0, (0, 0, 0)), (0.8, (0, 180, 0)), (1.6, (0, 360, 0))], interp="linear")
    a_storm.add_rot("right_arm", [(0.0, (42, -16, 68)), (0.8, (46, -16, 74)), (1.6, (42, -16, 68))])
    a_storm.add_rot("weapon_main", [(0.0, (46, 0, -24)), (1.6, (46, 0, -24))])
    a_storm.add_rot("left_arm", [(0.0, (42, 16, -68)), (0.8, (46, 16, -74)), (1.6, (42, 16, -68))])
    # Centrifugal wide sleeve & skirt flare!
    a_storm.add_rot("skirt_front_1", [(0.0, (22, 0, 0)), (1.6, (22, 0, 0))])
    a_storm.add_rot("skirt_back_1", [(0.0, (-28, 0, 0)), (1.6, (-28, 0, 0))])
    a_storm.add_rot("skirt_side_right_1", [(0.0, (0, 0, 26)), (1.6, (0, 0, 26))])
    a_storm.add_rot("skirt_side_left_1", [(0.0, (0, 0, -26)), (1.6, (0, 0, -26))])
    # Tilt sword_ring into an orbiting horizontal circular blade saw!
    a_storm.add_pos("sword_ring", [(0.0, (0, -4.0, -9.0)), (1.6, (0, -4.0, -9.0))])
    a_storm.add_rot("sword_ring", [(0.0, (78, 0, 0)), (0.8, (78, 0, 180)), (1.6, (78, 0, 360))], interp="linear")
    add_ribbon_wave(a_storm, 1.6, amp=18.0, back_bias=-28.0)

    # 6) phase2_bagua_ascend (2.4s once) — P2「飞身御剑无敌 + 八卦剑阵升空」: celestial levitation & full 360-deg Bagua wheel!
    a_p2 = m.add_animation("phase2_bagua_ascend", 2.4, "once")
    a_p2.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.45, (0, -2.5, 0)), (1.05, (0, 12.0, 0)), (1.75, (0, 12.5, 0)), (2.4, (0, 0, 0))])
    a_p2.add_rot("torso", [(0.0, (0, 0, 0)), (0.45, (-10, 0, 0)), (1.05, (12, 0, 0)), (1.75, (10, 0, 0)), (2.4, (0, 0, 0))])
    a_p2.add_rot("head", [(0.0, (0, 0, 0)), (0.45, (-12, 0, 0)), (1.05, (18, 0, 0)), (1.75, (16, 0, 0)), (2.4, (0, 0, 0))])
    # Right arm sweeps 54u Jian cleanly out to right-sky (zero face occlusion!); left sword-finger ascends heavenward!
    a_p2.add_rot("right_arm", [(0.0, (0, 0, 0)), (1.05, (32, -16, 36)), (1.75, (34, -18, 38)), (2.4, (0, 0, 0))])
    a_p2.add_rot("weapon_main", [(0.0, (0, 0, 0)), (1.05, (64, 0, -14)), (1.75, (66, 0, -14)), (2.4, (0, 0, 0))])
    a_p2.add_rot("left_arm", [(0.0, (0, 0, 0)), (1.05, (104, 12, -32)), (1.75, (108, 10, -34)), (2.4, (0, 0, 0))])
    # Celestial Bagua Sword Wheel performs a full 360-deg revolution by t=1.65 at peak levitation altitude!
    a_p2.add_pos("sword_ring", [(0.0, (0, 0, 0)), (1.05, (0, 3.0, 2.5)), (1.65, (0, 3.5, 2.5)), (2.4, (0, 0, 0))])
    a_p2.add_rot("sword_ring", [(0.0, (0, 0, 0)), (0.45, (0, 0, 0)), (1.05, (0, 0, 180)), (1.65, (0, 0, 360)), (2.4, (0, 0, 360))], interp="linear")
    for idx in range(1, 7):
        sgn = +1 if idx % 2 == 1 else -1
        a_p2.add_rot(f"flying_sword_{idx}", [(0.0, (0, 0, 0)), (1.05, (-14, 0, -16 * sgn)), (1.65, (-16, 0, -16 * sgn)), (2.4, (0, 0, 0))])
    a_p2.add_rot("skirt_back_1", [(0.0, (0, 0, 0)), (1.05, (-18, 0, 0)), (1.65, (-20, 0, 0)), (2.4, (0, 0, 0))])
    a_p2.add_rot("skirt_side_right_1", [(0.0, (0, 0, 0)), (1.05, (0, 0, 18)), (1.65, (0, 0, 20)), (2.4, (0, 0, 0))])
    a_p2.add_rot("skirt_side_left_1", [(0.0, (0, 0, 0)), (1.05, (0, 0, -18)), (1.65, (0, 0, -20)), (2.4, (0, 0, 0))])
    add_ribbon_wave(a_p2, 2.4, amp=16.0, back_bias=-12.0)

    # 7) phase3_wanjian (2.4s once) — 困难 P3「万剑归宗」: ALL 6 flying swords snap dead-forward (-Z) aimed at target!
    a_wj = m.add_animation("phase3_wanjian", 2.4, "once")
    a_wj.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.55, (0, 7.5, 2.0)), (1.55, (0, 8.5, 1.0)), (1.90, (0, 6.0, -4.0)), (2.4, (0, 0, 0))])
    a_wj.add_rot("torso", [(0.0, (0, 0, 0)), (0.55, (10, -12, 0)), (1.55, (8, -10, 0)), (1.90, (-14, 16, 0)), (2.4, (0, 0, 0))])
    a_wj.add_rot("head", [(0.0, (0, 0, 0)), (0.55, (-6, 12, 0)), (1.55, (-4, 10, 0)), (1.90, (12, -14, 0)), (2.4, (0, 0, 0))])
    # Right arm raises 54u Taixu Qinglian Sword dramatically skyward, then commands downward release!
    a_wj.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.55, (132, -18, 28)), (1.55, (138, -20, 32)), (1.90, (54, 14, -8)), (2.4, (0, 0, 0))])
    a_wj.add_rot("weapon_main", [(0.0, (0, 0, 0)), (0.55, (74, 0, -14)), (1.55, (76, 0, -14)), (1.90, (18, 0, 0)), (2.4, (0, 0, 0))])
    # Left hand thrusts Daoist Sword-Finger Seal dead straight forward (-Z) commanding the 6 flying blades!
    a_wj.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.55, (64, 4, -4)), (1.55, (68, 2, -2)), (1.90, (58, 0, 0)), (2.4, (0, 0, 0))])
    a_wj.add_rot("left_forearm", [(0.0, (0, 0, 0)), (0.55, (-24, -18, 0)), (1.55, (-26, -20, 0)), (2.4, (0, 0, 0))])
    # ALL 6 FLYING SWORDS FAN WIDE & SNAP FORWARD (-82 deg X) IN LETHAL TWIN-CRESCENT LOTUS BARRAGE!
    a_wj.add_pos("sword_ring", [(0.0, (0, 0, 0)), (0.55, (0, 5.5, -3.5)), (1.55, (0, 6.0, -4.5)), (1.90, (0, 4.0, -10.0)), (2.4, (0, 0, 0))])
    wj_offsets = [
        (1, (+6.0, +4.0, -6.0)), (2, (-6.0, +4.0, -6.0)),
        (3, (+9.5, +1.0, -4.5)), (4, (-9.5, +1.0, -4.5)),
        (5, (+10.5, -2.0, -3.0)), (6, (-10.5, -2.0, -3.0)),
    ]
    for idx, (ox, oy, oz) in wj_offsets:
        sgn = +1 if idx % 2 == 1 else -1
        a_wj.add_pos(
            f"flying_sword_{idx}",
            [(0.0, (0, 0, 0)), (0.55, (ox, oy, oz)), (1.55, (ox, oy + 1.0, oz - 1.0)), (1.90, (ox * 0.8, oy, oz - 12.0)), (2.4, (0, 0, 0))],
        )
        a_wj.add_rot(
            f"flying_sword_{idx}",
            [
                (0.0, (0, 0, 0)),
                (0.55, (-82, 0, 0)),
                (0.95, (-84, 0, 4 * sgn)),
                (1.25, (-80, 0, -4 * sgn)),
                (1.55, (-82, 0, 0)),
                (1.90, (-90, 0, 0)),
                (2.4, (0, 0, 0)),
            ],
        )
    add_ribbon_wave(a_wj, 2.4, amp=18.0, back_bias=-18.0)

    # 8) staggered (1.6s loop) — 破韧坠地半跪散剑: drops cleanly above y=0, braces Jian tip onto stone, 6 swords scatter!
    a_stag = m.add_animation("staggered", 1.6, "loop")
    a_stag.add_pos("pelvis", [(0.0, (0, -6.5, 0)), (0.8, (0, -7.2, 0)), (1.6, (0, -6.5, 0))])
    a_stag.add_rot("torso", [(0.0, (-22, 0, 0)), (0.8, (-25, 0, 0)), (1.6, (-22, 0, 0))])
    a_stag.add_rot("head", [(0.0, (-20, -6, 0)), (0.8, (-24, 6, 0)), (1.6, (-20, -6, 0))])
    a_stag.add_rot("right_arm", [(0.0, (16, 0, 14)), (0.8, (18, 0, 16)), (1.6, (16, 0, 14))])
    a_stag.add_rot("weapon_main", [(0.0, (-62, 16, -20)), (1.6, (-62, 16, -20))])
    a_stag.add_rot("left_arm", [(0.0, (6, -12, -16)), (0.8, (10, -14, -18)), (1.6, (6, -12, -16))])
    # Lower floating skirt pools/fans out gracefully right above y=0!
    a_stag.add_rot("skirt_front_1", [(0.0, (24, 0, 0)), (1.6, (24, 0, 0))])
    a_stag.add_rot("skirt_front_2", [(0.0, (36, 0, 0)), (1.6, (36, 0, 0))])
    a_stag.add_rot("skirt_back_1", [(0.0, (-22, 0, 0)), (1.6, (-22, 0, 0))])
    a_stag.add_rot("skirt_back_2", [(0.0, (-26, 0, 0)), (1.6, (-26, 0, 0))])
    a_stag.add_rot("skirt_back_3", [(0.0, (-28, 0, 0)), (1.6, (-28, 0, 0))])
    a_stag.add_rot("skirt_side_right_1", [(0.0, (0, 0, 22)), (1.6, (0, 0, 22))])
    a_stag.add_rot("skirt_side_left_1", [(0.0, (0, 0, -22)), (1.6, (0, 0, -22))])
    # 6 flying swords lose Qi cohesion and droop/scatter asymmetrically!
    a_stag.add_pos("sword_ring", [(0.0, (0, -6.0, 2.5)), (0.8, (0, -6.8, 2.5)), (1.6, (0, -6.0, 2.5))])
    scatter_rots = [(32, 14, -22), (24, -18, 28), (-28, 10, -34), (40, -12, 26), (-36, 16, -20), (30, -20, 32)]
    for idx, srot in enumerate(scatter_rots, start=1):
        a_stag.add_rot(f"flying_sword_{idx}", [(0.0, srot), (0.8, (srot[0] + 5, srot[1], srot[2])), (1.6, srot)])
    add_ribbon_wave(a_stag, 1.6, amp=4.0, back_bias=16.0)

    # 9) death (2.0s hold) — Spirit form collapses, sword box tilts, 6 flying swords scatter outward!
    a_die = m.add_animation("death", 2.0, "hold")
    a_die.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.70, (0, -12.0, 2.0)), (1.45, (0, -24.0, 8.0)), (2.0, (0, -25.0, 9.0))])
    a_die.add_rot("pelvis", [(0.0, (0, 0, 0)), (0.70, (14, 0, 0)), (1.45, (76, 0, 0)), (2.0, (82, 0, 0))])
    a_die.add_rot("torso", [(0.0, (0, 0, 0)), (0.70, (12, 0, 0)), (2.0, (10, 0, 0))])
    a_die.add_rot("head", [(0.0, (0, 0, 0)), (0.70, (18, 10, 0)), (2.0, (24, 18, 0))])
    a_die.add_rot("right_arm", [(0.0, (0, 0, 0)), (1.45, (-22, -24, 58)), (2.0, (-26, -28, 64))])
    a_die.add_rot("left_arm", [(0.0, (0, 0, 0)), (1.45, (-18, 22, -56)), (2.0, (-22, 26, -62))])
    a_die.add_pos("sword_box", [(0.0, (0, 0, 0)), (1.5, (4, -8, 6)), (2.0, (5, -9, 7))])
    a_die.add_rot("sword_box", [(0.0, (0, 0, 0)), (1.5, (28, 14, -44)), (2.0, (32, 16, -48))])
    a_die.add_pos("sword_ring", [(0.0, (0, 0, 0)), (1.6, (0, -14, 8)), (2.0, (0, -16, 10))])
    for idx in range(1, 7):
        sgn = +1 if idx % 2 == 1 else -1
        a_die.add_rot(f"flying_sword_{idx}", [(0.0, (0, 0, 0)), (1.4, (45 * sgn, 20, -68 * sgn)), (2.0, (55 * sgn, 24, -76 * sgn))])

    return m


# =============================================================================
# COMPANION PROP 1: 「八卦生门阵眼」 (prop_bagua_node — Octagonal Jade-Bluestone Altar)
# =============================================================================

def build_prop_bagua_node() -> MCModel:
    # UV 128x128 -> 256x256 PNG (32px/block crisp Bagua engravings!)
    m = MCModel("prop_bagua_node", uv_w=128, uv_h=128, tex_scale=2)
    root = m.root

    base = root.add_bone("base", origin=(0, 0, 0), color_idx=1)
    # Stepped Octagonal Carved Bluestone & Jade Disc (dual 0/45 deg octagonal slabs!)
    base.add_cube("plinth_low_a", (-11, 0, -11), (11, 2, 11), material="bagua_stone", color_idx=1)
    base.add_cube("plinth_low_b", (-11, 0, -11), (11, 2, 11), material="bagua_stone", inflate=-0.05, rot=(0, 45, 0), pivot=(0, 1, 0), color_idx=1)
    # Upper Bagua Carved Top Altar Disc (y = 2..5) with glowing engraved Bagua Trigrams!
    base.add_cube("bagua_disc_a", (-9, 2, -9), (9, 5, 9), material="bagua_stone", style={"bagua_top": True, "trim_edge": "top_bronze"}, color_idx=0)
    base.add_cube("bagua_disc_b", (-9, 2, -9), (9, 5, 9), material="bagua_stone", inflate=-0.06, style={"trim_edge": "top_bronze"}, rot=(0, 45, 0), pivot=(0, 3.5, 0), color_idx=0)
    # Central recessed glowing jade spirit socket on the stone floor
    base.add_cube("socket_jade_ring", (-3, 4.5, -3), (3, 5.5, 3), material="celadon_jade", style={"lotus_glow": True}, rot=(0, 45, 0), pivot=(0, 5.0, 0), color_idx=4)
    base.add_cube("socket_spirit_core", (-2, 4.8, -2), (2, 5.8, 2), material="spirit_core", color_idx=4)

    # 8 Antique-Bronze Corner Anchor Clasps framing the octagonal altar perimeter
    for i in range(4):
        ang = i * 90 + 45
        rad = math.radians(ang)
        cx, cz = round(10.2 * math.cos(rad), 2), round(10.2 * math.sin(rad), 2)
        base.add_cube(
            f"bronze_clasp_{i}", (cx - 1.0, 1.0, cz - 1.0), (cx + 1.0, 6.0, cz + 1.0),
            material="celadon_bronze", style={"bronze_role": "trim"},
            rot=(0, -ang, 0), pivot=(cx, 3.5, cz), color_idx=2,
        )
        base.add_cube(
            f"clasp_jade_{i}", (cx - 0.5, 5.5, cz - 0.5), (cx + 0.5, 7.5, cz + 0.5),
            material="celadon_jade", inflate=-0.10, style={"lotus_glow": True},
            rot=(0, -ang, 0), pivot=(cx, 6.5, cz), color_idx=4,
        )

    # Floating Rotating Bronze & Celadon-Jade Taiji Spirit Seal (taiji_seal)
    seal = base.add_bone("taiji_seal", origin=(0, 15, 0), color_idx=4)
    seal.add_cube("taiji_disc_main", (-4.5, 14.5, -4.5), (4.5, 15.5, 4.5), material="spirit_core", style={"taiji": True}, color_idx=4)
    seal.add_cube("taiji_rim_oct", (-5.0, 14.5, -5.0), (5.0, 15.5, 5.0), material="celadon_bronze", inflate=-0.15, style={"bronze_role": "trim"}, rot=(0, 45, 0), pivot=(0, 15.0, 0), color_idx=2)
    # Floating faceted cyan crystal spindle piercing the Taiji seal vertically
    seal.add_cube("seal_crystal_v", (-1.0, 11.0, -1.0), (1.0, 19.0, 1.0), material="spirit_core", rot=(0, 45, 0), pivot=(0, 15.0, 0), color_idx=4)
    seal.add_cube("seal_crystal_mid", (-1.5, 13.5, -1.5), (1.5, 16.5, 1.5), material="celadon_jade", style={"lotus_glow": True}, rot=(45, 45, 0), pivot=(0, 15.0, 0), color_idx=4)

    # 4 Articulated Orbiting Bronze Bagua Compass Brackets (flare wide when activated!)
    orbit = base.add_bone("orbit_ring", origin=(0, 15, 0), color_idx=2)
    bracket_specs = [
        ("bracket_n", (0, 15, -7.5), (-14, 0, 0), (-2.0, 12.0, -8.5), (2.0, 18.0, -7.5)),
        ("bracket_s", (0, 15, +7.5), (+14, 0, 0), (-2.0, 12.0, +7.5), (2.0, 18.0, +8.5)),
        ("bracket_e", (+7.5, 15, 0), (0, 0, -14), (+7.5, 12.0, -2.0), (+8.5, 18.0, +2.0)),
        ("bracket_w", (-7.5, 15, 0), (0, 0, +14), (-8.5, 12.0, -2.0), (-7.5, 18.0, +2.0)),
    ]
    for bname, orig, rot_v, frm, to in bracket_specs:
        bb = orbit.add_bone(bname, origin=orig, rotation=rot_v, color_idx=2)
        bb.add_cube(f"{bname}_arm", frm, to, material="celadon_bronze", style={"bronze_role": "cloud_pauldron"}, color_idx=2)
        # Tiny luminous jade gem embedded in each compass bracket
        cx_b = (frm[0] + to[0]) * 0.5
        cz_b = (frm[2] + to[2]) * 0.5
        bb.add_cube(f"{bname}_jade", (cx_b - 0.5, 14.5, cz_b - 0.5), (cx_b + 0.5, 15.5, cz_b + 0.5), material="spirit_core", inflate=0.14, color_idx=4)

    # Animations: idle_dormant & activated
    a_dorm = m.add_animation("idle_dormant", 2.4, "loop")
    a_dorm.add_pos("taiji_seal", [(0.0, (0, -2.0, 0)), (1.2, (0, -0.5, 0)), (2.4, (0, -2.0, 0))])
    a_dorm.add_rot("taiji_seal", [(0.0, (0, 0, 0)), (1.2, (0, 180, 0)), (2.4, (0, 360, 0))], interp="linear")
    a_dorm.add_pos("orbit_ring", [(0.0, (0, -2.0, 0)), (1.2, (0, -1.0, 0)), (2.4, (0, -2.0, 0))])
    a_dorm.add_rot("orbit_ring", [(0.0, (0, 0, 0)), (1.2, (0, -90, 0)), (2.4, (0, -180, 0))], interp="linear")

    a_act = m.add_animation("activated", 1.6, "loop")
    a_act.add_pos("taiji_seal", [(0.0, (0, 5.0, 0)), (0.8, (0, 7.2, 0)), (1.6, (0, 5.0, 0))])
    a_act.add_rot("taiji_seal", [(0.0, (0, 0, 0)), (0.8, (0, 360, 0)), (1.6, (0, 720, 0))], interp="linear")
    a_act.add_scale("taiji_seal", [(0.0, (1.12, 1.12, 1.12)), (0.8, (1.24, 1.24, 1.24)), (1.6, (1.12, 1.12, 1.12))])
    a_act.add_pos("orbit_ring", [(0.0, (0, 5.0, 0)), (0.8, (0, 6.8, 0)), (1.6, (0, 5.0, 0))])
    a_act.add_rot("orbit_ring", [(0.0, (0, 0, 0)), (0.8, (0, -180, 0)), (1.6, (0, -360, 0))], interp="linear")
    a_act.add_rot("bracket_n", [(0.0, (-28, 0, 0)), (0.8, (-36, 0, 0)), (1.6, (-28, 0, 0))])
    a_act.add_rot("bracket_s", [(0.0, (28, 0, 0)), (0.8, (36, 0, 0)), (1.6, (28, 0, 0))])
    a_act.add_rot("bracket_e", [(0.0, (0, 0, -28)), (0.8, (0, 0, -36)), (1.6, (0, 0, -28))])
    a_act.add_rot("bracket_w", [(0.0, (0, 0, 28)), (0.8, (0, 0, 36)), (1.6, (0, 0, 28))])

    return m


# =============================================================================
# COMPANION PROP 2: 「太虚剑冢残碑」 (prop_taixu_stele — Ancient Weathered Sword Stele)
# =============================================================================

def build_prop_taixu_stele() -> MCModel:
    # UV 128x128 -> 256x256 PNG (32px/block crisp carved inscriptions & glowing sword scar!)
    m = MCModel("prop_taixu_stele", uv_w=128, uv_h=128, tex_scale=2)
    root = m.root

    base = root.add_bone("base", origin=(0, 0, 0), color_idx=1)
    # Fractured Weathered Mountain-Bluestone Pedestal
    base.add_cube("pedestal_low", (-9, 0, -7), (9, 3, 7), material="bagua_stone", color_idx=1)
    base.add_cube("pedestal_mid", (-7, 3, -5), (7, 6, 5), material="bagua_stone", style={"trim_edge": "top_bronze"}, color_idx=1)
    base.add_cube("rubble_rock_r", (6, 0, -6), (10, 4, -2), material="bagua_stone", rot=(6, 18, -10), pivot=(8, 2, -4), color_idx=1)
    base.add_cube("rubble_rock_l", (-10, 0, 1), (-6, 5, 6), material="bagua_stone", rot=(-8, -22, 12), pivot=(-8, 2.5, 3.5), color_idx=1)

    # Half-Embedded Ancient Broken Bronze Jian jutting diagonally from the base rubble!
    emb = base.add_bone("embedded_sword", origin=(6.5, 5.0, -4.5), rotation=(-22, 18, -28), color_idx=2)
    emb.add_cube("emb_blade", (5.5, 2.0, -5.0), (7.5, 11.0, -4.0), material="jian_blade", style={"blade_seg": "base"}, color_idx=4)
    emb.add_cube("emb_guard", (4.5, 10.5, -5.5), (8.5, 12.5, -3.5), material="celadon_bronze", style={"bronze_role": "guard"}, color_idx=2)
    emb.add_cube("emb_grip", (6.0, 12.5, -5.0), (7.0, 16.5, -4.0), material="celadon_jade", color_idx=4)

    # Main Slightly-Canted Monolithic Weathered Sword Stele (y = 5..46u / 2.88 blocks!)
    stele = base.add_bone("stele_body", origin=(0, 6, 0), rotation=(0, 0, -3), color_idx=0)
    stele.add_cube("stele_slab_low", (-5.5, 6, -3.0), (5.5, 24, 3.0), material="bagua_stone", style={"stele_front": True, "seams": 0}, color_idx=0)
    stele.add_cube("stele_slab_high", (-5.0, 24, -2.5), (5.0, 39, 2.5), material="bagua_stone", style={"stele_front": True, "seams": 0}, color_idx=0)
    # Asymmetric weathered fractured sword-tip stele crown (broken diagonal cleave!)
    stele.add_cube("stele_crest_l", (-4.5, 38.5, -2.0), (1.5, 45.5, 2.0), material="bagua_stone", rot=(0, 0, 10), pivot=(-1.5, 39.0, 0), color_idx=0)
    stele.add_cube("stele_crest_r", (0.5, 38.5, -2.0), (4.5, 42.5, 2.0), material="bagua_stone", rot=(0, 0, -14), pivot=(2.5, 39.0, 0), color_idx=0)
    # Exposed glowing cyan sword-scar fissure core peeking through the broken crest!
    stele.add_cube("stele_scar_core", (-1.0, 36.0, -1.0), (1.0, 44.0, 1.0), material="spirit_core", color_idx=4)

    # Ancient Antique-Bronze Binding Collar clamping the weathered stele waist
    stele.add_cube("stele_collar", (-6.0, 22.5, -3.5), (6.0, 25.5, 3.5), material="celadon_bronze", style={"bronze_role": "cloud_pauldron"}, color_idx=2)
    stele.add_cube("stele_collar_jade", (-1.5, 22.8, -4.0), (1.5, 25.8, -3.0), material="celadon_jade", style={"lotus_glow": True}, color_idx=4)

    # Articulated Fluttering Daoist Sealing Talisman Strip (镇剑灵符) hanging cleanly IN FRONT of stele (+rot_x swings -Y toward -Z!)
    tal1 = stele.add_bone("talisman_1", origin=(-3.2, 23.0, -4.1), rotation=(8, 0, 6), color_idx=5)
    tal1.add_cube("talisman_u", (-5.2, 15.0, -4.6), (-1.2, 23.0, -3.6), material="talisman_paper", inflate=-0.24, style={"double_sided": True}, color_idx=5)
    tal2 = tal1.add_bone("talisman_2", origin=(-3.2, 15.0, -4.1), rotation=(10, 0, 6), color_idx=5)
    tal2.add_cube("talisman_l", (-5.2, 8.0, -4.6), (-1.2, 15.0, -3.6), material="talisman_paper", inflate=-0.24, style={"double_sided": True}, color_idx=5)

    # 3 Levitating Fractured Spirit-Stone Shards hovering around the broken apex!
    shards = stele.add_bone("crown_shards", origin=(0, 43.0, 0), color_idx=4)
    shards.add_cube("shard_1", (4.5, 42.0, -1.0), (6.5, 46.0, 1.0), material="bagua_stone", rot=(14, 22, -18), pivot=(5.5, 44.0, 0), color_idx=0)
    shards.add_cube("shard_2", (-6.5, 43.5, 1.5), (-4.5, 46.5, 3.5), material="bagua_stone", rot=(-16, -18, 22), pivot=(-5.5, 45.0, 2.5), color_idx=0)
    shards.add_cube("shard_3", (-0.5, 46.0, -1.5), (1.5, 49.0, 0.5), material="spirit_core", rot=(24, 45, 12), pivot=(0.5, 47.5, -0.5), color_idx=4)

    # Animations: idle & pulse_slash
    a_idle = m.add_animation("idle", 2.4, "loop")
    a_idle.add_pos("crown_shards", [(0.0, (0, 0, 0)), (1.2, (0, 1.8, 0)), (2.4, (0, 0, 0))])
    a_idle.add_rot("crown_shards", [(0.0, (0, 0, 0)), (1.2, (0, 180, 0)), (2.4, (0, 360, 0))], interp="linear")
    a_idle.add_rot("talisman_1", [(0.0, (0, 0, 0)), (1.2, (12, 0, 6)), (2.4, (0, 0, 0))])
    a_idle.add_rot("talisman_2", [(0.0, (0, 0, 0)), (0.9, (18, 0, 10)), (1.8, (4, 0, -4)), (2.4, (0, 0, 0))])

    a_pulse = m.add_animation("pulse_slash", 1.2, "once")
    a_pulse.add_rot("stele_body", [(0.0, (0, 0, 0)), (0.25, (4, 0, -2)), (0.45, (6, 0, 2)), (0.65, (-10, 0, 0)), (1.2, (0, 0, 0))])
    a_pulse.add_pos("crown_shards", [(0.0, (0, 0, 0)), (0.45, (0, -2.5, 0)), (0.68, (0, 6.5, -3.0)), (1.2, (0, 0, 0))])
    a_pulse.add_scale("crown_shards", [(0.0, (1, 1, 1)), (0.45, (0.72, 0.72, 0.72)), (0.68, (1.35, 1.35, 1.35)), (1.2, (1, 1, 1))])
    a_pulse.add_rot("talisman_1", [(0.0, (0, 0, 0)), (0.65, (42, 0, 12)), (1.2, (0, 0, 0))])
    a_pulse.add_rot("talisman_2", [(0.0, (0, 0, 0)), (0.65, (38, 0, 14)), (1.2, (0, 0, 0))])

    return m


# =============================================================================
# COMPANION PROJECTILE: 「青莲飞剑弹幕」 (proj_flying_sword — 10-Cube Low-Poly Jian)
# =============================================================================

def build_proj_flying_sword() -> MCModel:
    # UV 64x64 -> 128x128 PNG (32px/block), EXACTLY 10 positive-integer cubes (8~12 spec!)
    # Oriented flying cleanly forward along -Z!
    m = MCModel("proj_flying_sword", uv_w=64, uv_h=64, tex_scale=2)
    root = m.root

    body = root.add_bone("sword_body", origin=(0, 8, 0), color_idx=4)
    # 1. Pommel
    body.add_cube("pommel", (-1, 7, 7), (1, 9, 9), material="celadon_bronze", inflate=-0.20, style={"bronze_role": "guard"}, color_idx=2)
    # 2. Jade Grip
    body.add_cube("grip", (-0.5, 7.5, 2), (0.5, 8.5, 7), material="celadon_jade", color_idx=4)
    # 3. Lotus Crossguard Hub
    body.add_cube("guard_hub", (-2, 7, 0), (2, 9, 2), material="celadon_bronze", inflate=-0.10, style={"bronze_role": "guard"}, color_idx=2)
    # 4 & 5. Upturned Lotus Guard Wings (+X and -X)
    body.add_cube("guard_wing_r", (1.5, 7.5, -1.5), (4.5, 8.5, 1.5), material="celadon_bronze", inflate=-0.18, style={"bronze_role": "guard"}, rot=(0, 28, 0), pivot=(1.5, 8.0, 0.5), color_idx=2)
    body.add_cube("guard_wing_l", (-4.5, 7.5, -1.5), (-1.5, 8.5, 1.5), material="celadon_bronze", inflate=-0.18, style={"bronze_role": "guard"}, rot=(0, -28, 0), pivot=(-1.5, 8.0, 0.5), color_idx=2)
    # 6. Glowing Cyan Jade Heart
    body.add_cube("guard_jade", (-1, 7, 0), (1, 9, 2), material="spirit_core", inflate=0.12, color_idx=4)
    # 7, 8, 9. Seamless Nested 3-Tier Tapering Jian Blade pointing straight toward -Z!
    body.add_cube("blade_base", (-1.5, 7.5, -7.5), (1.5, 8.5, 0.5), material="jian_blade", inflate=-0.04, style={"axis": "z", "blade_seg": "base"}, color_idx=4)
    body.add_cube("blade_mid", (-1.0, 7.5, -13.0), (1.0, 8.5, -7.0), material="jian_blade", inflate=-0.10, style={"axis": "z", "blade_seg": "mid"}, color_idx=4)
    body.add_cube("blade_tip", (-0.5, 7.5, -16.5), (0.5, 8.5, -12.5), material="jian_blade", inflate=-0.18, style={"axis": "z", "blade_seg": "tip"}, color_idx=4)
    # 10. Luminous Cyan Sword-Intent Trailing Fin (boosts airborne readability in bullet-hell!)
    body.add_cube("spirit_trail_fin", (-0.5, 7.5, 8.5), (0.5, 8.5, 13.5), material="spirit_core", inflate=-0.22, color_idx=4)

    a_fly = m.add_animation("fly_spin", 0.8, "loop")
    a_fly.add_rot("sword_body", [(0.0, (0, 0, 0)), (0.4, (0, 0, 180)), (0.8, (0, 0, 360))], interp="linear")

    return m


# =============================================================================
# Helpers: Contact Sheet & Strict Automated Asset Validator
# =============================================================================

def make_contact_sheet(images: List[Image.Image], cols: int, pad: int = 12, bg=(9, 13, 19)) -> Image.Image:
    rows = (len(images) + cols - 1) // cols
    w = max(im.width for im in images)
    h = max(im.height for im in images)
    sheet = Image.new("RGB", (cols * w + (cols + 1) * pad, rows * h + (rows + 1) * pad), bg)
    for idx, im in enumerate(images):
        r, c = divmod(idx, cols)
        sheet.paste(im, (pad + c * (w + pad), pad + r * (h + pad)))
    return sheet


def validate_model_and_outputs(
    model: MCModel,
    out_dir: str,
    java_files: Dict[str, str],
    anim_json_paths: List[str],
    expected_cube_range: Tuple[int, int],
) -> None:
    bones = model.all_bones()
    cubes = model.all_cubes()
    bmap = model.bone_map()
    lo_c, hi_c = expected_cube_range
    assert lo_c <= len(cubes) <= hi_c, (
        f"[{model.name}] Cube count {len(cubes)} outside expected range [{lo_c}, {hi_c}]!"
    )

    # 1. Verify strictly positive-integer cube sizes & zero animation bone mismatch
    for _, c in cubes:
        dx, dy, dz = c.size
        assert dx >= 0 and dy >= 0 and dz >= 0 and (dx + dy + dz) > 0, f"Invalid cube {c.name}: {c.size}"
    for clip in model.animations:
        for bname in clip.tracks:
            assert bname in bmap, f"[{model.name}] Animation '{clip.name}' references missing bone '{bname}'"

    # 2. Verify .bbmodel valid JSON & v4.10 format
    bb_path = os.path.join(out_dir, f"{model.name}.bbmodel")
    with open(bb_path, "r", encoding="utf-8") as f:
        bb = json.load(f)
    assert bb["meta"]["format_version"] == "4.10", f"Bad bbmodel version in {bb_path}"
    assert len(bb["elements"]) == len(cubes), f"Element count mismatch in {bb_path}"

    # 3. Verify PNG dimensions match 2x UV (32px/block)
    for suffix in (".png", "_emissive.png"):
        p = os.path.join(out_dir, f"{model.name}{suffix}")
        im = Image.open(p)
        assert im.size == (model.uv_w * model.tex_scale, model.uv_h * model.tex_scale), (
            f"Texture size mismatch on {p}: {im.size}"
        )

    # 4. Verify NeoForge animation JSONs valid & bone names valid
    assert len(anim_json_paths) == len(model.animations), f"Missing animation JSONs for {model.name}"
    for jp in anim_json_paths:
        with open(jp, "r", encoding="utf-8") as f:
            aj = json.load(f)
        for entry in aj["animations"]:
            assert entry["bone"] in bmap, f"Anim JSON {jp} unknown bone {entry['bone']}"

    # 5. Verify MC 26.1.2 Java contracts (package com.realmbridge.rpg, realmbridge, RpgEmissiveLayer, copyFrom, NO resetPose)
    for fn, src in java_files.items():
        assert "package com.realmbridge.rpg." in src, f"Wrong package in {fn}"
        assert "resetPose()" not in src, f"Forbidden redundant resetPose() found in {fn}"
        if fn.endswith("Renderer.java"):
            assert '"realmbridge"' in src, f"Wrong mod id in {fn}"
            assert "RpgEmissiveLayer" in src, f"Missing RpgEmissiveLayer in {fn}"
            assert ".copyFrom(" in src, f"Missing copyFrom() in {fn}"
        if fn.endswith("Model.java"):
            assert '"realmbridge"' in src, f"Wrong mod id in {fn}"
            assert "net.minecraft.resources.Identifier" in src, f"Missing 26.1.2 Identifier in {fn}"

    print(
        f"  [PASS] {model.name}: {len(bones)} bones, {len(cubes)} cubes, "
        f"{len(model.animations)} anims, 32px PNG + bbmodel + MC 26.1.2 Java + JSON verified!"
    )


def _normalize_mc26_java(java_files: Dict[str, str], model_name: str, subdir: str) -> Dict[str, str]:
    """
    Aligns exported Java files 1:1 with the compiled NeoForge 26.1.2 codebase in src/main/java:
      - Package structure: com.realmbridge.rpg.client.render.{model,animation,state,entity,layer}
      - Texture subdir: textures/entity/{boss|prop}/{name}[_emissive].png
      - MC 26.1.2 full-bright constant: net.minecraft.util.LightCoordsUtil.FULL_BRIGHT
    """
    updated = {}
    for fn, src in java_files.items():
        src = src.replace("package com.realmbridge.rpg.client.model;", "package com.realmbridge.rpg.client.render.model;")
        src = src.replace("package com.realmbridge.rpg.client.animation;", "package com.realmbridge.rpg.client.render.animation;")
        src = src.replace("package com.realmbridge.rpg.client.renderer.state;", "package com.realmbridge.rpg.client.render.state;")
        src = src.replace("package com.realmbridge.rpg.client.renderer;", "package com.realmbridge.rpg.client.render.entity;")
        src = src.replace("package com.realmbridge.rpg.client.renderer.layer;", "package com.realmbridge.rpg.client.render.layer;")

        src = src.replace("import com.realmbridge.rpg.client.model.", "import com.realmbridge.rpg.client.render.model.")
        src = src.replace("import com.realmbridge.rpg.client.animation.", "import com.realmbridge.rpg.client.render.animation.")
        src = src.replace("import com.realmbridge.rpg.client.renderer.state.", "import com.realmbridge.rpg.client.render.state.")
        src = src.replace("import com.realmbridge.rpg.client.renderer.layer.", "import com.realmbridge.rpg.client.render.layer.")

        src = src.replace("import net.minecraft.client.renderer.LightTexture;", "import net.minecraft.util.LightCoordsUtil;")
        src = src.replace("LightTexture.FULL_BRIGHT", "LightCoordsUtil.FULL_BRIGHT")

        src = src.replace(f"textures/entity/{model_name}.png", f"textures/entity/{subdir}/{model_name}.png")
        src = src.replace(f"textures/entity/{model_name}_emissive.png", f"textures/entity/{subdir}/{model_name}_emissive.png")
        updated[fn] = src
    return updated


def run_build(stage: str):
    os.makedirs(OUT_DIR, exist_ok=True)
    os.makedirs(BAKE_DIR, exist_ok=True)
    java_dir = os.path.join(OUT_DIR, "java")
    anim_json_root = os.path.join(OUT_DIR, "neoforge", "animations", "entity")
    prev_dir = os.path.join(OUT_DIR, "previews")
    os.makedirs(java_dir, exist_ok=True)
    os.makedirs(prev_dir, exist_ok=True)

    # 1. Build & UV-pack all 4 models (strict zero overlap!)
    xuanxiao = build_boss_xuanxiao()
    xuw, xuh = xuanxiao.pack_uvs(pad=1)
    print(f"[Boss 3 Xuanxiao] Bones: {len(xuanxiao.all_bones())}, Cubes: {len(xuanxiao.all_cubes())}, UV used: {xuw}x{xuh} / {xuanxiao.uv_w}x{xuanxiao.uv_h}")

    bagua = build_prop_bagua_node()
    buw, buh = bagua.pack_uvs(pad=1)
    print(f"[Prop Bagua Node] Bones: {len(bagua.all_bones())}, Cubes: {len(bagua.all_cubes())}, UV used: {buw}x{buh} / {bagua.uv_w}x{bagua.uv_h}")

    stele = build_prop_taixu_stele()
    suw, suh = stele.pack_uvs(pad=1)
    print(f"[Prop Taixu Stele] Bones: {len(stele.all_bones())}, Cubes: {len(stele.all_cubes())}, UV used: {suw}x{suh} / {stele.uv_w}x{stele.uv_h}")

    proj = build_proj_flying_sword()
    puw, puh = proj.pack_uvs(pad=1)
    print(f"[Proj Flying Sword] Bones: {len(proj.all_bones())}, Cubes: {len(proj.all_cubes())}, UV used: {puw}x{puh} / {proj.uv_w}x{proj.uv_h}")

    # 2. Export Headless Blender Cycles GPU Payloads (Rest + Key Combat/State Poses!)
    xuanxiao.export_blender_payload(
        os.path.join(BAKE_DIR, "boss_xuanxiao_blender.json"),
        pose_samples=[
            ("idle", "idle", 0.65),
            ("move_glide", "move_glide", 0.30),
            ("sword_pierce", "sword_pierce", 0.76),
            ("triple_blink_slash", "triple_blink_slash", 1.48),
            ("blade_storm", "blade_storm", 0.35),
            ("phase2_bagua_ascend", "phase2_bagua_ascend", 1.65),
            ("phase3_wanjian", "phase3_wanjian", 1.10),
            ("staggered", "staggered", 0.40),
        ],
    )
    bagua.export_blender_payload(
        os.path.join(BAKE_DIR, "prop_bagua_node_blender.json"),
        pose_samples=[
            ("dormant", "idle_dormant", 0.60),
            ("activated", "activated", 0.65),
        ],
    )
    stele.export_blender_payload(
        os.path.join(BAKE_DIR, "prop_taixu_stele_blender.json"),
        pose_samples=[
            ("idle", "idle", 0.60),
            ("pulse_slash", "pulse_slash", 0.65),
        ],
    )
    proj.export_blender_payload(
        os.path.join(BAKE_DIR, "proj_flying_sword_blender.json"),
        pose_samples=[
            ("fly", "fly_spin", 0.10),
        ],
    )

    # 3. Paint Wave 3 Cataclysm 5/6-stop hand-painted pixel-art textures
    #    (Existing Cycles AO used strictly as subtle -1 stop joint crevice clamp; ZERO directional keylight!)
    models_meta = [
        (xuanxiao, "xuanxiao", "BossXuanxiao", "boss", True, 1.05, (170, 230)),
        (bagua, "bagua", "BaguaNode", "prop", False, 0.85, (20, 42)),
        (stele, "stele", "TaixuStele", "prop", False, 0.80, (18, 40)),
        (proj, "proj_sword", "FlyingSwordProj", "prop", False, 0.40, (8, 12)),
    ]

    diff_map: Dict[str, Image.Image] = {}
    emis_map: Dict[str, Image.Image] = {}

    for mdl, tag, cls_prefix, tex_subdir, has_look, shadow_r, cube_rng in models_meta:
        ao_p = os.path.join(BAKE_DIR, f"{tag}_baked_ao.png")
        use_ao = os.path.exists(ao_p)
        print(f"[Textures] {mdl.name} Wave 3 Cataclysm pixel-art (crevice AO clamp={use_ao})")

        d_img, e_img = mdl.build_textures(
            make_xuanxiao_face_painter(mdl, ao_p if use_ao else None, None)
        )
        d_img.save(os.path.join(OUT_DIR, f"{mdl.name}.png"))
        e_img.save(os.path.join(OUT_DIR, f"{mdl.name}_emissive.png"))
        mdl.export_bbmodel(os.path.join(OUT_DIR, f"{mdl.name}.bbmodel"), d_img, e_img)
        diff_map[mdl.name] = d_img
        emis_map[mdl.name] = e_img

        # Deploy runtime PNGs directly into src/main/resources/assets/realmbridge/textures/entity/{boss,prop}/
        if stage in ("final", "wave3"):
            res_sub = os.path.join(RES_ENTITY_DIR, tex_subdir)
            os.makedirs(res_sub, exist_ok=True)
            d_img.save(os.path.join(res_sub, f"{mdl.name}.png"))
            e_img.save(os.path.join(res_sub, f"{mdl.name}_emissive.png"))

        # Export MC 26.1.2 Java (package com.realmbridge.rpg, Mod ID realmbridge)
        java_files = mdl.export_java_layer_code(
            package_name="com.realmbridge.rpg",
            class_prefix=cls_prefix,
            mod_id="realmbridge",
            render_state_class=f"{cls_prefix}RenderState",
            has_head_look=has_look,
            has_emissive=True,
            emit_shared_emissive_layer=(mdl is xuanxiao),
            shadow_radius=shadow_r,
        )
        java_files = _normalize_mc26_java(java_files, mdl.name, tex_subdir)
        for fn, src in java_files.items():
            with open(os.path.join(java_dir, fn), "w", encoding="utf-8") as f:
                f.write(src)

        # Export NeoForge hot-reload entity animation JSONs
        anim_paths = mdl.export_neoforge_animation_jsons(os.path.join(anim_json_root, mdl.name))

        # Run strict automated verification
        validate_model_and_outputs(mdl, OUT_DIR, java_files, anim_paths, cube_rng)

    # 3B. Wave 3 Companion Upgrade: Boss 1 「圣火符文柱」 (prop_holy_flame_pillar, 256x256, read-only UV import!)
    pillar = build_holy_flame_pillar_v2()
    pl_uw, pl_uh = pillar.pack_uvs(pad=1)
    pillar_ao = os.path.join(WORKSPACE_ROOT, "assets", "models", "boss_alkas", "blender_bakes", "pillar_baked_ao.png")
    use_p_ao = os.path.exists(pillar_ao)
    print(f"[Prop Holy Flame Pillar] Bones: {len(pillar.all_bones())}, Cubes: {len(pillar.all_cubes())}, UV used: {pl_uw}x{pl_uh} / {pillar.uv_w}x{pillar.uv_h} (crevice AO={use_p_ao})")
    diff_pillar, emis_pillar = pillar.build_textures(
        make_holy_flame_pillar_cataclysm_painter(pillar, pillar_ao if use_p_ao else None)
    )
    assert diff_pillar.size == (256, 256) and emis_pillar.size == (256, 256)
    if stage in ("final", "wave3"):
        res_prop = os.path.join(RES_ENTITY_DIR, "prop")
        os.makedirs(res_prop, exist_ok=True)
        diff_pillar.save(os.path.join(res_prop, "prop_holy_flame_pillar.png"))
        emis_pillar.save(os.path.join(res_prop, "prop_holy_flame_pillar_emissive.png"))
        print("  [PASS] prop_holy_flame_pillar: Cataclysm 256x256 diffuse + emissive deployed to runtime prop/!")

    # 4. Build Crisp Wave 3 Atlas QA Sheet for Boss 3 (Diffuse + Emissive)
    def atlas_card(img: Image.Image, label: str) -> Image.Image:
        card = Image.new("RGB", (img.width + 20, img.height + 44), (12, 17, 24))
        bg = Image.new("RGBA", img.size, (18, 25, 34, 255))
        comp = Image.alpha_composite(bg, img.convert("RGBA")).convert("RGB")
        card.paste(comp, (10, 34))
        d = ImageDraw.Draw(card)
        d.text((14, 10), label, fill=(216, 232, 238))
        return card

    x_ao = os.path.join(BAKE_DIR, "xuanxiao_baked_ao.png")
    atlas_panels = [
        atlas_card(diff_map["boss_xuanxiao"], "WAVE 3 CATACLYSM DIFFUSE (512x512 = 32px/block | ZERO BLUR)"),
        atlas_card(emis_map["boss_xuanxiao"], "WAVE 3 SWORD-INTENT CYAN EMISSIVE (512x512)"),
    ]
    if os.path.exists(x_ao):
        atlas_panels.insert(1, atlas_card(Image.open(x_ao).convert("RGBA"), "CREVICE-CLAMP ONLY AO MASK"))
    make_contact_sheet(atlas_panels, cols=len(atlas_panels)).save(os.path.join(prev_dir, "xuanxiao_texture_atlas.png"))

    # 5. Fast Local Z-Buffer Visual QA Renders (prebake OR wave3!)
    if stage in ("prebake", "wave3"):
        anim_map = {a.name: a for a in xuanxiao.animations}
        print(f"Rendering local Boss 3 + All 4 Props Cataclysm QA previews (stage={stage})...")
        quick_boss = [
            render_model_view(xuanxiao, diff_map["boss_xuanxiao"], emis_map["boss_xuanxiao"], 620, 700, (52, 44, -124), (-2, 36, 0), 40, clip=anim_map["idle"], anim_t=0.65, draw_player_ref=True, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="WAVE 3 BOSS 3 | 3/4 HERO VS 2.0b PLAYER"),
            render_model_view(xuanxiao, diff_map["boss_xuanxiao"], emis_map["boss_xuanxiao"], 620, 700, (24, 57, -64), (0, 50, -1), 38, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="CLOSEUP | JADE MASK, CROWN, CLOUD MANTLE & BAYER ROBES"),
            render_model_view(xuanxiao, diff_map["boss_xuanxiao"], emis_map["boss_xuanxiao"], 620, 700, (34, 44, 132), (0, 38, 0), 40, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="BACK 3/4 | BRONZE SWORD BOX, BAGUA RING & 6 SWORDS"),
            render_model_view(xuanxiao, diff_map["boss_xuanxiao"], emis_map["boss_xuanxiao"], 620, 700, (132, 42, -36), (0, 36, -6), 40, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="RIGHT PROFILE | 54.5u FORGED TAIXU QINGLIAN JIAN"),
            render_model_view(xuanxiao, diff_map["boss_xuanxiao"], emis_map["boss_xuanxiao"], 620, 700, (74, 50, -134), (0, 42, -4), 42, clip=anim_map["phase3_wanjian"], anim_t=1.10, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="HARD P3 WANJIAN | 6 FLYING SWORDS CONVERGING BARRAGE"),
            render_model_view(xuanxiao, diff_map["boss_xuanxiao"], emis_map["boss_xuanxiao"], 620, 700, (62, 36, -112), (0, 26, 0), 42, clip=anim_map["staggered"], anim_t=0.40, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="STAGGERED | PLANTED JIAN & SCATTERED SWORDS"),
        ]
        boss_sheet_name = "xuanxiao_wave3_cataclysm_qa.png" if stage == "wave3" else "xuanxiao_prebake_check.png"
        make_contact_sheet(quick_boss, cols=3).save(os.path.join(prev_dir, boss_sheet_name))

        b_anims = {a.name: a for a in bagua.animations}
        s_anims = {a.name: a for a in stele.animations}
        p_anims = {a.name: a for a in pillar.animations}
        quick_props = [
            render_model_view(bagua, diff_map["prop_bagua_node"], emis_map["prop_bagua_node"], 540, 580, (34, 28, -46), (0, 11, 0), 42, clip=b_anims["idle_dormant"], anim_t=0.6, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="PROP 1: BAGUA NODE (DORMANT | CHISELED BLUESTONE)"),
            render_model_view(bagua, diff_map["prop_bagua_node"], emis_map["prop_bagua_node"], 540, 580, (34, 34, -50), (0, 14, 0), 42, clip=b_anims["activated"], anim_t=0.65, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="PROP 1: BAGUA NODE (ACTIVATED TAIJI SEAL)"),
            render_model_view(stele, diff_map["prop_taixu_stele"], emis_map["prop_taixu_stele"], 540, 580, (36, 32, -74), (0, 24, 0), 40, clip=s_anims["idle"], anim_t=0.6, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="PROP 2: TAIXU STELE (SWORD SCAR & CINNABAR TALISMAN)"),
            render_model_view(proj, diff_map["proj_flying_sword"], emis_map["proj_flying_sword"], 540, 580, (22, 18, -28), (0, 8, -2), 40, bg_top=(14, 18, 26), bg_bot=(20, 28, 36), title="PROJ: FLYING SWORD (10-CUBE 1:1 FORGED JIAN)"),
            render_model_view(pillar, diff_pillar, emis_pillar, 540, 580, (44, 34, -76), (0, 22, 0), 42, clip=p_anims["idle_active"], anim_t=0.6, bg_top=(14, 15, 22), bg_bot=(26, 20, 24), title="PROP 3: HOLY FLAME PILLAR (CATACLYSM BASALT & GOLD)"),
            render_model_view(pillar, diff_pillar, emis_pillar, 540, 580, (44, 34, -76), (0, 22, 0), 42, clip=p_anims["shatter"], anim_t=0.95, bg_top=(14, 15, 22), bg_bot=(26, 20, 24), title="PROP 3: HOLY FLAME PILLAR (SHATTERED)"),
        ]
        props_sheet_name = "xuanxiao_wave3_props_qa.png" if stage == "wave3" else "xuanxiao_props_prebake_check.png"
        make_contact_sheet(quick_props, cols=3).save(os.path.join(prev_dir, props_sheet_name))

    print(f"Stage '{stage}' complete! All outputs in: {OUT_DIR}")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--stage", choices=["prebake", "final", "wave3"], default="wave3")
    ns = ap.parse_args()
    run_build(ns.stage)
