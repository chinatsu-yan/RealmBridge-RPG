"""
tex_painter_xuanxiao.py — Wave 3 Cataclysm / Mowzie's Mobs Hand-Painted Pixel-Art Engine
for Boss 3 「太虚镇岳剑灵 · 玄霄」 (boss_xuanxiao) & All 4 Companion Props/Projectiles:
  1. boss_xuanxiao (512x512 = 32px/block)
  2. prop_bagua_node (256x256 = 32px/block)
  3. prop_taixu_stele (256x256 = 32px/block)
  4. proj_flying_sword (128x128 = 32px/block)
  5. prop_holy_flame_pillar (256x256 = 32px/block — Boss 1 Sanctuary Pillar Wave 3 upgrade)

Strict Wave 3 Cataclysm Pixel-Art Standards (Zero Blur, Zero 16-Step Airbrush, Zero Directional Keylight):
  - Imports shared primitives from cataclysm_pixel_art.py (read-only).
  - Strictly 5-to-6 discrete hue-shifted color stops per material calibrated for real MC 26.1.2
    Lambertian face shading (no dead-black dark armor, no muddy gray clouds!).
  - Existing Cycles GPU AO maps are used STRICTLY as discrete -1 stop crevice clamps inside true
    joint contact seams (apply_subtle_ao_clamp), never smooth foggy shading on open planes.
  - Boss 3 Xuanxiao: 5-stop Moon-White & Xuan-Ink Bayer-pleated Daoist robes with Eastern
    cloud-scroll gold embroidery & crisp spirit-mist hem cutouts, high-contrast S-curve pale
    celadon-bronze cloud shoulders/crown/sword-box/Bagua halo with tucked verdigris patina,
    sharp porcelain-jade half-mask with piercing cyan eyes, and paint_forged_blade_1to1 Jian blades!
  - All 4 Props/Projectiles: hand-chiseled 5/6-stop bluestone & obsidian-basalt masonry, crisp
    faceted Taiji/Holy-Flame crystals, S-curve bronze/gold collars, cinnabar Daoist talisman,
    and 1:1 forged flying Jian projectile.
"""

from __future__ import annotations

import math
import os
from typing import Optional, Tuple

import numpy as np
from PIL import Image

from mc_model_kit import Cube
from cataclysm_pixel_art import (
    BAYER2,
    CAT_AGED_BRONZE,
    CAT_ANTIQUE_GOLD,
    CAT_CINNABAR,
    CAT_DARK_STEEL,
    CAT_EMBER,
    CAT_JADE_EMIS,
    CAT_JADE_LAMELLAR,
    CAT_SILVER_BLADE,
    CAT_UNDER_IRON,
    CAT_VERDIGRIS_PATINA,
    apply_subtle_ao_clamp,
    fill_rect,
    idx_to_rgba,
    new_rgba,
    paint_faceted_gem_1to1,
    paint_forged_blade_1to1,
    paint_forged_plate,
    paint_metallic_gold,
    paint_pleated_brocade,
    palette_arr,
    set_px,
)


# =============================================================================
# 1. Bespoke 5/6-Stop Hue-Shifted Palettes (MC 26.1.2 Real Daylight Calibrated!)
# =============================================================================

# Xuan-Paper Moon-White Silk (Cool celadon-blue shadow folds -> bright moon-silk crest)
XUAN_MOON_SILK = palette_arr([
    "#5E768C",  # 0: cool mountain-indigo silk fold shadow
    "#86A0B4",  # 1: shadowed moon-silk
    "#B4C9D8",  # 2: primary xuan-paper moon-white body
    "#DCE9F2",  # 3: lit silk pleat crest
    "#F5FCFF",  # 4: crisp 1px silk rim catchlight
])

# Deep Xuan-Ink / Ink-Cyan Daoist Outer Robe (MC-visible rich indigo-teal, NEVER dead black!)
XUAN_INK_SILK = palette_arr([
    "#131C2B",  # 0: deep midnight-ink fold valley
    "#203048",  # 1: shadowed xuan-ink silk
    "#304866",  # 2: primary rich ink-cyan robe body
    "#4A698A",  # 3: lit mountain-slate pleat ridge
    "#7296B8",  # 4: crisp moonlit ink-silk catchlight
])

# Swept Immortal Raven-Ink Hair (5 discrete stops with crisp stepped moonlit sheen)
XUAN_INK_HAIR = palette_arr([
    "#0F1522",  # 0: deep ink shadow
    "#1B263B",  # 1: shadowed raven hair
    "#2B3E5C",  # 2: primary dark ink hair
    "#456085",  # 3: combed strand sheen
    "#7494BA",  # 4: pinpoint moonlit hair glint
])

# Pale Aristocratic Antique Celadon-Gold Bronze (S-curve high-contrast metal!)
XUAN_CELADON_BRONZE = palette_arr([
    "#382917",  # 0: deep oxidized bronze reflection trough
    "#6B522C",  # 1: shadowed antique bronze
    "#A68346",  # 2: pale celadon-gold midtone (#C8A86B family)
    "#D4B268",  # 3: honed bright celadon-gold band
    "#F2DC9B",  # 4: pale champagne specular catchlight
    "#FFF9DC",  # 5: razor 1px specular metal glint
])

# Carved Translucent Ancient Celadon-Jade (6-stop polished jadeite)
XUAN_JADE = palette_arr([
    "#0D2D32",  # 0: deep carved jade crevice
    "#155658",  # 1: shadowed dark jadeite
    "#1D8E84",  # 2: rich celadon-teal body
    "#35C6B4",  # 3: luminous turquoise-jade (#14B8A6 lifted for MC)
    "#7EEDE0",  # 4: crisp polished jade bevel
    "#DCFFFA",  # 5: pinpoint jade specular sparkle
])

# Cold Sculpted Porcelain-Jade Half-Mask (5 crisp stops)
XUAN_JADE_MASK = palette_arr([
    "#5E7786",  # 0: sculpted cheek shadow
    "#8BA6B2",  # 1: cool celadon-slate plane
    "#BAD0D8",  # 2: smooth cold jade porcelain
    "#DEEEEE",  # 3: lit brow bevel
    "#F6FFFF",  # 4: crisp mask catchlight
])

# High-Purity Sword-Intent Cyan-White Glow (5 discrete emissive stops)
XUAN_SWORD_EMIS = palette_arr([
    "#0F4E52",  # 0: deep abyssal teal aura
    "#149894",  # 1: rich spirit teal
    "#2AD4CC",  # 2: vivid sword-intent cyan-teal
    "#78F0FF",  # 3: blazing ice-cyan core
    "#EBFFFF",  # 4: incandescent cyan-white filament
])

# Chiseled Ancient Mountain Bluestone (Bagua Node & Taixu Stele — 6 stops)
XUAN_BLUESTONE = palette_arr([
    "#16202E",  # 0: deep chiseled masonry crack
    "#25364A",  # 1: shadowed mountain slate
    "#395069",  # 2: primary ancient bluestone body
    "#53708C",  # 3: lit hammered stone facet
    "#7798B4",  # 4: crisp 1px chiseled bevel
    "#AAC8DC",  # 5: mineral edge glint
])

# Daoist Fu-Talisman Aged Parchment (4 discrete stops)
XUAN_TALISMAN = palette_arr([
    "#7A6642",  # 0: aged border shadow
    "#B49C6A",  # 1: weathered parchment fold
    "#DEC890",  # 2: warm talisman paper body
    "#F6E8BE",  # 3: crisp upper lip catchlight
])

# Holy Flame Rune Pillar — Chiseled Cathedral Obsidian-Basalt (6 stops, MC daylight visible!)
PILLAR_BASALT = palette_arr([
    "#131522",  # 0: deep masonry mortar & crack
    "#222538",  # 1: shadowed gothic basalt
    "#353A54",  # 2: primary carved dark basalt
    "#4E5678",  # 3: lit chiseled stone facet
    "#7480A6",  # 4: crisp 1px stone bevel
    "#A6B4D6",  # 5: pinpoint masonry glint
])


# =============================================================================
# 2. Deterministic Hash & Crisp AO Crevice Sampler (NO Blur, NO Directional Light!)
# =============================================================================

def _name_hash(s: str) -> int:
    h = 2166136261
    for ch in s:
        h = ((h ^ ord(ch)) * 16777619) & 0xFFFFFFFF
    return h


def _sample_ao_clean(
    ao_img: Optional[np.ndarray],
    px_x: int,
    px_y: int,
    pw: int,
    ph: int,
) -> Optional[np.ndarray]:
    """Raw pixel-exact Cycles AO crop strictly for discrete joint-seam clamping (ZERO blur!)."""
    if ao_img is None:
        return None
    H, W = ao_img.shape[:2]
    if px_x < 0 or px_y < 0 or px_x + pw > W or px_y + ph > H:
        return None
    return ao_img[px_y:px_y + ph, px_x:px_x + pw].astype(np.float32) / 255.0


# =============================================================================
# 3. Hand-Chiseled Stone Masonry Painter (Bluestone & Gothic Basalt)
# =============================================================================

def paint_chiseled_stone(
    pw: int,
    ph: int,
    stone_pal: np.ndarray,
    ao: Optional[np.ndarray] = None,
    *,
    face: str = "north",
    coursed_blocks: bool = True,
    cracks: bool = True,
    trim_pal: Optional[np.ndarray] = None,
    trim_edge: str = "",
    seed_name: str = "stone",
) -> np.ndarray:
    """
    Cataclysm-Tier Hand-Chiseled Stone Masonry (5/6 discrete stops, ZERO airbrush clouding!):
      - Hammered pixel stone facets (stepped 2x2 / 3x2 subtle value variations).
      - Crisp coursed masonry seams or monolithic chiseling.
      - 1px dark fracture cracks paired with 1px lit bevel lip.
      - Discrete AO joint clamping ONLY in deep crevices.
    """
    n = len(stone_pal)
    seed = _name_hash(seed_name + ":" + face)
    base_i = 3 if face == "up" else (1 if face == "down" else 2)
    idx = np.full((ph, pw), base_i, dtype=np.int32)

    # 1. Hand-hammered stepped chisel facets (clean pixel clusters, ZERO random white noise!)
    if pw >= 4 and ph >= 4:
        for y in range(ph):
            for x in range(pw):
                # Deterministic 3x3 stepped chisel cluster pattern
                bx = (x + ((seed >> 2) & 7)) // 3
                by = (y + ((seed >> 5) & 7)) // 2
                ch = ((bx * 37 + by * 17 + seed) >> 3) & 7
                if ch == 0:
                    idx[y, x] = min(n - 3, base_i + 1)
                elif ch == 1 and (x + y) % 2 == 0:
                    idx[y, x] = max(1, base_i - 1)

    # 2. Optional subtle coursed stonework mortar joints (for plinths / pedestals / pillar shafts)
    if coursed_blocks and pw >= 8 and ph >= 8 and face in ("north", "south", "east", "west"):
        row_h = 6 if ph >= 18 else 4
        for y in range(row_h, ph - 2, row_h):
            idx[y, 1:pw - 1] = 0
            if y + 1 < ph - 1:
                idx[y + 1, 1:pw - 1] = min(n - 2, base_i + 1)
            # Staggered vertical stone joint inside each course
            row_id = y // row_h
            vx = (pw // 2) + ((row_id % 2) * 3 - 1)
            if 2 <= vx < pw - 2:
                y0 = max(1, y - row_h + 1)
                idx[y0:y, vx] = 0
                if vx + 1 < pw - 1:
                    idx[y0:y, vx + 1] = min(n - 2, base_i + 1)

    # 3. Crisp deterministic diagonal weathering crack (1px Stop 0 + 1px Stop 4 lip!)
    if cracks and pw >= 8 and ph >= 10 and face in ("north", "south", "east", "west"):
        cx0 = 2 + (seed % max(1, pw - 5))
        cy0 = 2 + ((seed >> 4) % max(1, ph - 6))
        step_x = 1 if (seed & 1) == 0 else -1
        for k in range(min(5, ph - cy0 - 2)):
            px = cx0 + (k // 2) * step_x
            py = cy0 + k
            if 1 <= px < pw - 1 and 1 <= py < ph - 1:
                idx[py, px] = 0
                if 1 <= px + 1 < pw - 1:
                    idx[py, px + 1] = min(n - 2, 4)

    # 4. Subtle AO joint seam clamp ONLY
    if min(pw, ph) >= 5:
        idx = apply_subtle_ao_clamp(idx, ao, threshold=0.32, deep_threshold=0.14)

    # 5. Crisp 1px hammered stone rim bevels
    if pw >= 3 and ph >= 3:
        idx[0, :] = np.maximum(idx[0, :], min(n - 2, 4))
        idx[ph - 1, :] = 0
        idx[:, pw - 1] = np.minimum(idx[:, pw - 1], 1)
        if pw >= 6:
            idx[0, 1] = n - 1  # Pinpoint mineral corner glint

    diff = idx_to_rgba(idx, stone_pal, 255)

    # 6. Optional S-curve bronze/gold trim lip along top or bottom edge
    if trim_pal is not None and trim_edge and ph >= 3:
        if trim_edge in ("top_bronze", "top_gold"):
            for x in range(pw):
                c_top = trim_pal[-1] if (x + seed) % 5 == 1 else trim_pal[min(len(trim_pal) - 2, 4)]
                set_px(diff, x, 0, c_top)
                set_px(diff, x, 1, trim_pal[2])
                if ph >= 4:
                    set_px(diff, x, 2, trim_pal[0])
        elif trim_edge in ("bot_bronze", "bot_gold"):
            for x in range(pw):
                set_px(diff, x, ph - 1, trim_pal[0])
                set_px(diff, x, ph - 2, trim_pal[min(len(trim_pal) - 2, 4)])
                if ph >= 4:
                    set_px(diff, x, ph - 3, trim_pal[2])

    return diff


# =============================================================================
# 4. Boss 3 「太虚镇岳剑灵 · 玄霄」 Specialized Cataclysm Pixel-Art Painters
# =============================================================================

def _paint_ink_hair_cat(pw: int, ph: int, face: str, ao_p: Optional[np.ndarray], seed_name: str) -> Tuple[np.ndarray, np.ndarray]:
    """Crisp 5-stop combed raven-ink hair with natural grouped locks & stepped moonlit crown sheen."""
    idx = np.full((ph, pw), 1, dtype=np.int32)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    sheen_y = max(1, int(ph * 0.30))

    for y in range(ph):
        in_sheen = abs(y - sheen_y) <= max(0, ph // 12)
        for x in range(pw):
            # Grouped 4px hair locks (1 dark parting + 3px rich dark-ink lock -> zero barcode striping!)
            lx = x % 4
            val = 0 if lx == 0 else (2 if lx == 2 else 1)
            if in_sheen and lx in (1, 2):
                val = min(3, val + 1)
                if lx == 2 and y == sheen_y:
                    val = 4
            if y == ph - 1 and ph >= 4:
                val = 0
            idx[y, x] = val

    if min(pw, ph) >= 5:
        idx = apply_subtle_ao_clamp(idx, ao_p, threshold=0.30, deep_threshold=0.14)
    return idx_to_rgba(idx, XUAN_INK_HAIR, 255), emis


def _paint_immortal_mask_cat(
    pw: int,
    ph: int,
    face: str,
    ao_p: Optional[np.ndarray],
    seed_name: str,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Cold Immortal Sword Sovereign Porcelain-Jade Half-Mask (Cataclysm Crisp 5-Stop Pixel Art):
      - Sharp dark-ink bangs framing upper brow & slendering outer cheeks.
      - Arched S-curve antique-bronze brow wing + deep ink-black narrow eye aperture.
      - Piercing angled icy cyan-white eyes (#2AD4CC -> #78F0FF -> #EBFFFF) + slender glowing
        vertical forehead Sword-Intent Seal (剑印).
      - Crisp porcelain-jade V-beveled lower half-mask & tapered aristocratic chin (ZERO cartoon mouth!).
    """
    if face in ("south", "up"):
        return _paint_ink_hair_cat(pw, ph, face, ao_p, seed_name)
    if face == "down":
        return idx_to_rgba(np.full((ph, pw), 1, dtype=np.int32), XUAN_INK_SILK, 255), new_rgba(pw, ph, (0, 0, 0), 0)

    if face in ("east", "west"):
        diff, emis = _paint_ink_hair_cat(pw, ph, face, ao_p, seed_name)
        fw = max(2, pw // 3)
        fx0, fx1 = (pw - fw, pw) if face == "east" else (0, fw)
        y_top = max(2, ph // 5)
        y_mid = int(ph * 0.56)
        for y in range(y_top, ph - 1):
            for x in range(fx0, fx1):
                if y == y_top:
                    set_px(diff, x, y, XUAN_CELADON_BRONZE[4])
                elif y < y_mid:
                    set_px(diff, x, y, XUAN_JADE_MASK[3 if x == fx0 else 2])
                elif y == y_mid:
                    set_px(diff, x, y, XUAN_CELADON_BRONZE[2])
                else:
                    set_px(diff, x, y, XUAN_INK_HAIR[1])
        return diff, emis

    # Front face ('north'): sculpted porcelain-jade half-mask & razor cyan sword-intent eyes!
    diff = paint_forged_plate(
        pw, ph, XUAN_JADE_MASK, ao_p,
        face=face, seams=0, rivets=False, diagonal_sheen=False,
        battle_nicks=False, seed_name=seed_name, thin_part=False,
    )
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    cx = (pw - 1) * 0.5
    ix_c = pw // 2

    # Crisp dark raven-ink swept bangs & temple sideburns sculpting an oval immortal visage
    hair_top = max(2, int(ph * 0.22))
    for y in range(hair_top):
        for x in range(pw):
            set_px(diff, x, y, XUAN_INK_HAIR[2 if (x % 3 == 1 and y == hair_top - 1) else 1])
    for y in range(ph):
        ty = y / max(1.0, float(ph - 1))
        if ty < 0.86:
            set_px(diff, 0, y, XUAN_INK_HAIR[0])
            set_px(diff, pw - 1, y, XUAN_INK_HAIR[0])
        if ty < 0.52 and pw >= 10:
            set_px(diff, 1, y, XUAN_INK_HAIR[1])
            set_px(diff, pw - 2, y, XUAN_INK_HAIR[1])

    mask_y0 = hair_top
    eye_y0 = max(mask_y0 + 2, int(ph * 0.36))
    eye_h = max(2, int(ph * 0.16))
    eye_y1 = min(ph - 4, eye_y0 + eye_h)
    pad_x = max(1, pw // 6)

    # S-curve antique-bronze arched brow crest
    for x in range(pad_x, pw - pad_x):
        c_br = XUAN_CELADON_BRONZE[5] if abs(x - cx) < 2.2 else XUAN_CELADON_BRONZE[3]
        set_px(diff, x, mask_y0, c_br)
    fill_rect(diff, pad_x, mask_y0 + 1, pw - pad_x, eye_y0, XUAN_JADE_MASK[3])

    # Deep pitch-indigo narrow ocular slit
    fill_rect(diff, pad_x, eye_y0, pw - pad_x, eye_y1, XUAN_INK_HAIR[0])

    # Sculpted porcelain-jade V-beveled lower half-mask rimmed in crisp celadon-bronze
    for x in range(pad_x, pw - pad_x):
        dx_c = abs(x - cx)
        mask_bot = int(round(eye_y1 + 2.6 - dx_c * 0.42))
        for y in range(eye_y1, min(ph - 2, mask_bot + 1)):
            if y == mask_bot:
                set_px(diff, x, y, XUAN_CELADON_BRONZE[4 if dx_c < 2.5 else 2])
            else:
                set_px(diff, x, y, XUAN_JADE_MASK[3 if dx_c < 2.5 else 2])

    # Slender vertical S-curve bronze nose-bridge keel
    fill_rect(diff, ix_c - 1, eye_y0 - 1, ix_c + 1, min(ph - 2, eye_y1 + 3), XUAN_CELADON_BRONZE[2])
    fill_rect(diff, ix_c, eye_y0 - 1, ix_c + 1, min(ph - 2, eye_y1 + 3), XUAN_CELADON_BRONZE[4])

    # Twin razor-sharp upturned icy cyan-white sword-intent eyes!
    ey_mid = eye_y0 + (eye_h // 2)
    for side in (-1, 1):
        for dx in range(1, max(3, pw // 2 - pad_x)):
            px = ix_c + side * dx - (1 if side < 0 else 0)
            if not (pad_x <= px < pw - pad_x):
                continue
            py = ey_mid if dx <= 2 else max(eye_y0, ey_mid - 1)
            c = XUAN_SWORD_EMIS[4] if dx == 1 else (XUAN_SWORD_EMIS[3] if dx == 2 else XUAN_SWORD_EMIS[2])
            alp = 255 if dx <= 2 else 210
            set_px(diff, px, py, c)
            set_px(emis, px, py, c, alp)

    # Slender glowing cyan Sword-Intent Forehead Mark (剑印)
    for fy in range(max(1, mask_y0 - 1), eye_y0):
        c = XUAN_SWORD_EMIS[4] if fy == mask_y0 else XUAN_SWORD_EMIS[3]
        set_px(diff, ix_c, fy, c)
        set_px(emis, ix_c, fy, c, 245)
        if pw % 2 == 0 and ix_c - 1 >= 0:
            set_px(diff, ix_c - 1, fy, c)
            set_px(emis, ix_c - 1, fy, c, 245)

    # Crisp dark jawline shadow framing a narrow immortal chin (NO boxy corners!)
    for y in range(eye_y1 + 2, ph):
        ty_j = (y - (eye_y1 + 2)) / max(1.0, float(ph - eye_y1 - 2))
        for x in range(pw):
            dx_n = abs(x - cx) / max(1.0, pw * 0.5)
            if dx_n > (0.76 - 0.34 * ty_j):
                set_px(diff, x, y, XUAN_INK_HAIR[0])
            elif y == ph - 1:
                set_px(diff, x, y, XUAN_JADE_MASK[0])

    return diff, emis


def _paint_daoist_robe_cat(
    pw: int,
    ph: int,
    face: str,
    ao_p: Optional[np.ndarray],
    style: dict,
    cube_name: str,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Cataclysm Hand-Crafted Layered Oriental Daoist Robes (交领宽袖古道袍 / 虚化灵体下摆):
      - Powered by 5-stop Moon-White (XUAN_MOON_SILK) & Xuan-Ink (XUAN_INK_SILK) with crisp 2x2
        Bayer stepped drapery pleats (via paint_pleated_brocade style="eastern"!).
      - ZERO horizontal zebra stripes on wide sleeves/side skirts, ZERO blurry airbrush gradients!
      - Stepped Bayer ink-wash transition (moon-white -> ink-cyan -> deep ink -> ethereal glowing
        cyan spirit-mist swallowtail hem cutouts, world-aligned across front/back/side faces!).
      - Authentic Eastern Cloud-Scroll / Key-Fret (云雷回纹) gold borders & diagonal crossed lapels.
    """
    theme = style.get("robe_theme", "xuan_ink")
    ink_stage = float(style.get("ink_stage", 0.0))
    wisp_hem = bool(style.get("wisp_hem", False))
    asym_bias = float(style.get("asym", 0.0))
    lapel = style.get("lapel", "")
    cloud_trim = bool(style.get("cloud_trim", False))
    gold_border = bool(style.get("gold_border", False))
    sleeve_cuff = bool(style.get("sleeve_cuff", False))

    diff = new_rgba(pw, ph, (0, 0, 0), 0)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    def _wisp_cut_h(nx_w: float) -> int:
        asym = asym_bias * (nx_w - 0.5) * ph * 0.28
        wave = (math.sin(nx_w * 9.5 + 0.4) * 0.14 + math.cos(nx_w * 18.0 - 0.5) * 0.06) * ph
        return int(np.clip(round(ph * 0.84 + asym + wave), max(2, ph // 3), ph))

    if face == "down":
        if wisp_hem:
            return diff, emis
        c_bot = XUAN_INK_SILK[0] if (theme == "xuan_ink" or ink_stage > 0.52) else XUAN_MOON_SILK[1]
        fill_rect(diff, 0, 0, pw, ph, c_bot, 255)
        return diff, emis

    if face == "up":
        c_top = XUAN_MOON_SILK[3] if (theme == "moon_white" or ink_stage < 0.28) else XUAN_INK_SILK[2]
        fill_rect(diff, 0, 0, pw, ph, c_top, 255)
        return diff, emis

    # Thin vertical edge sliver ONLY when pw <= 4px (broad east/west wide sleeves & side skirts get full pleats!)
    if face in ("north", "south", "east", "west") and pw <= 4:
        edge_nx = 1.0 if face in ("east", "north") else 0.0
        ecut = _wisp_cut_h(edge_nx) if wisp_hem else ph
        for y in range(ecut):
            ty = y / max(1.0, float(ph - 1))
            dist_b = ecut - 1 - y
            if wisp_hem and dist_b <= 1:
                col = XUAN_SWORD_EMIS[3] if dist_b == 0 else XUAN_SWORD_EMIS[2]
                fill_rect(diff, 0, y, pw, y + 1, col, 255)
                fill_rect(emis, 0, y, pw, y + 1, col, 230 if dist_b == 0 else 150)
            else:
                g = ink_stage * 0.65 + ty * 0.40
                col = XUAN_MOON_SILK[2] if (theme == "moon_white" or (theme == "ethereal_hem" and g < 0.40)) else XUAN_INK_SILK[1 if g > 0.72 else 2]
                fill_rect(diff, 0, y, pw, y + 1, col, 255)
        return diff, emis

    # Broad faces (works identically on north/south AND broad east/west wide sleeves & side skirts!)
    # Use paint_pleated_brocade's crisp 2x2 Bayer stepped pleat fabric WITHOUT jarring white-vs-navy checkerboards!
    is_back_train = ("back_robe_seg1" in cube_name or "back_robe_seg2" in cube_name)
    # Only paint outer vertical gold borders on clean panels (never double-border crossed lapels!)
    use_border = gold_border and (not lapel) and (pw >= 8)

    def _pure_pleated(pal: np.ndarray, do_heraldry: bool = False) -> Tuple[np.ndarray, np.ndarray]:
        d_raw, e_raw = paint_pleated_brocade(
            pw, ph, pal, XUAN_CELADON_BRONZE, ao_p,
            face="north" if (use_border or do_heraldry) else "east",
            style="eastern",
            heraldry=do_heraldry,
            tattered=False,
            accent_emis=tuple(int(v) for v in XUAN_SWORD_EMIS[3]),
        )
        return d_raw, e_raw

    if theme == "moon_white":
        diff, emis = _pure_pleated(XUAN_MOON_SILK, do_heraldry=False)
    elif theme == "xuan_ink":
        diff, emis = _pure_pleated(XUAN_INK_SILK, do_heraldry=(is_back_train and pw >= 14 and ph >= 14))
    else:
        # "ethereal_hem": Layered Silk Color-Blocking (ZERO white-vs-navy checkerboard!)
        #   - Upper pieces (ink_stage <= 0.30): Crisp Moon-White silk with stepped dark-ink cloud hem sash!
        #   - Mid/Lower pieces (ink_stage > 0.30): Rich Xuan-Ink silk pleats with luminous cyan-mist cutout hem!
        if ink_stage <= 0.30:
            diff, emis = _pure_pleated(XUAN_MOON_SILK, do_heraldry=False)
            # Crisp cloud-wave silk hem sash at lower 22% of upper robe/sash (framed by 1px bronze seam!)
            if ph >= 12 and not wisp_hem:
                ink_d, _ = _pure_pleated(XUAN_INK_SILK, do_heraldry=False)
                for x in range(pw):
                    nx = x / max(1.0, float(pw - 1))
                    seam_y = int(round(ph * 0.78 + math.sin(nx * math.pi * 3.0) * 1.2))
                    if 2 <= seam_y < ph - 1:
                        set_px(diff, x, seam_y - 1, XUAN_CELADON_BRONZE[3])
                        diff[seam_y:, x] = ink_d[seam_y:, x]
        else:
            diff, emis = _pure_pleated(XUAN_INK_SILK, do_heraldry=(is_back_train and pw >= 14 and ph >= 14))
            # Wide Daoist upper-sleeve moon-white silk lining fold along the top 25% seam!
            if sleeve_cuff and ph >= 12:
                moon_d, _ = _pure_pleated(XUAN_MOON_SILK, do_heraldry=False)
                band_h = max(3, ph // 4)
                diff[0:band_h, :] = moon_d[0:band_h, :]
                fill_rect(diff, 0, band_h, pw, band_h + 1, XUAN_CELADON_BRONZE[4])
                if band_h + 1 < ph:
                    fill_rect(diff, 0, band_h + 1, pw, band_h + 2, XUAN_CELADON_BRONZE[0])

    # Restrained Eastern Cloud-Scroll (云雷回纹) gold borders on wide train/side panels only
    if use_border and cloud_trim and pw >= 12:
        g_hi = XUAN_CELADON_BRONZE[4]
        g_md = XUAN_CELADON_BRONZE[2]
        g_dk = XUAN_CELADON_BRONZE[0]
        y_lim = int(ph * 0.80) if wisp_hem else (ph - 1)
        for y in range(1, max(1, y_lim)):
            st4 = y % 4
            set_px(diff, 1, y, g_hi if st4 in (0, 2) else g_md)
            set_px(diff, pw - 2, y, g_hi if st4 in (0, 2) else g_md)
            if st4 in (0, 1):
                set_px(diff, 2, y, g_md if st4 == 0 else g_dk)
                set_px(diff, pw - 3, y, g_md if st4 == 0 else g_dk)
            elif st4 == 2:
                set_px(diff, 2, y, XUAN_JADE[3])
                set_px(diff, pw - 3, y, XUAN_JADE[3])

    # Clean Diagonal Crossed Daoist Lapels (交领右衽) on torso front — ZERO intersecting border clutter!
    if lapel and face == "north" and pw >= 8 and ph >= 8:
        for y in range(ph):
            ty = y / max(1.0, float(ph - 1))
            for x in range(pw):
                nx = x / max(1.0, float(pw - 1))
                diag = (nx - ty) if lapel == "right_over" else ((1.0 - nx) - ty)
                if abs(diag) < 0.09:
                    set_px(diff, x, y, XUAN_MOON_SILK[4 if (y % 4 != 0) else 3])
                elif 0.09 <= abs(diag) < 0.16:
                    set_px(diff, x, y, XUAN_CELADON_BRONZE[4 if diag > 0 else 2])
                elif 0.16 <= abs(diag) < 0.21 and diag > 0:
                    set_px(diff, x, y, XUAN_JADE[3])
                elif abs(diag + 0.18) < 0.04:
                    set_px(diff, x, y, XUAN_INK_SILK[0])

    # Wide Daoist Sleeve Cuff Trim (clean moon-white + S-curve bronze + jade dot band!)
    if sleeve_cuff and not wisp_hem and ph >= 8:
        for x in range(pw):
            set_px(diff, x, ph - 1, XUAN_CELADON_BRONZE[1])
            set_px(diff, x, ph - 2, XUAN_CELADON_BRONZE[4 if (x % 4 != 0) else 5])
            set_px(diff, x, ph - 3, XUAN_MOON_SILK[4 if (x % 3 != 0) else 3])
            if x % 4 in (1, 2):
                set_px(diff, x, ph - 4, XUAN_JADE[3])
                set_px(emis, x, ph - 4, XUAN_SWORD_EMIS[2], 145)

    # Crisp World-Aligned Ethereal Spirit-Mist Swallowtail Cutout Hem!
    if wisp_hem and ph >= 6:
        for x in range(pw):
            nx = x / max(1.0, float(pw - 1))
            nx_w = (1.0 - nx) if face in ("north", "west") else nx
            cut_y = _wisp_cut_h(nx_w)
            if cut_y < ph:
                diff[cut_y:, x, 3] = 0
                emis[cut_y:, x, 3] = 0
            # Crisp 3px stepped luminous spirit-mist border right along the flowing cutout edge!
            for d_up in range(min(4, cut_y)):
                py = cut_y - 1 - d_up
                if d_up == 0:
                    c = XUAN_SWORD_EMIS[4] if ((x * 5 + py * 3) % 4 == 0) else XUAN_SWORD_EMIS[3]
                    set_px(diff, x, py, c)
                    set_px(emis, x, py, c, 240)
                elif d_up == 1:
                    c = XUAN_SWORD_EMIS[2] if ((x + py) % 3 != 0) else XUAN_SWORD_EMIS[3]
                    set_px(diff, x, py, c)
                    set_px(emis, x, py, c, 185)
                elif d_up == 2:
                    if (x + py) % 2 == 0:
                        set_px(diff, x, py, XUAN_SWORD_EMIS[1])
                        set_px(emis, x, py, XUAN_SWORD_EMIS[1], 105)
                    else:
                        set_px(diff, x, py, XUAN_INK_SILK[0])
                elif d_up == 3 and (x % 3 == 0):
                    set_px(diff, x, py, XUAN_SWORD_EMIS[0])

    return diff, emis


def _paint_xuan_ribbon_cat(
    pw: int,
    ph: int,
    face: str,
    ao_p: Optional[np.ndarray],
    seg_idx: int = 1,
) -> Tuple[np.ndarray, np.ndarray]:
    """Crisp 5-stop flowing Moon-White -> Spirit-Cyan Bayer-dithered Crown Silk Ribbons (1..4)."""
    diff = new_rgba(pw, ph, (0, 0, 0), 0)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    is_tip = (seg_idx >= 4)

    if face == "down" and is_tip:
        return diff, emis
    if face in ("up", "down"):
        fill_rect(diff, 0, 0, pw, ph, XUAN_MOON_SILK[3] if seg_idx <= 2 else XUAN_JADE[3], 255)
        return diff, emis

    cx = (pw - 1) * 0.5
    for y in range(ph):
        ty = y / max(1.0, float(ph - 1))
        prog = float(np.clip((seg_idx - 1 + ty) / 4.0, 0.0, 1.0))
        keep_hw = (max(0.5, (pw * 0.5) * (1.0 - 0.78 * ((ty - 0.45) / 0.55)))
                   if (is_tip and face in ("north", "south") and ty > 0.45)
                   else (pw * 0.5 + 1.0))
        for x in range(pw):
            if abs(x - cx) > keep_hw:
                continue
            if is_tip and face in ("east", "west") and ty > 0.78:
                continue

            # Crisp stepped vertical silk fold & Bayer mist transition
            fold_hi = ((y // 3 + seg_idx) % 3 == 0)
            if prog < 0.54:
                if face in ("north", "south") and pw >= 4 and (x == 0 or x == pw - 1):
                    set_px(diff, x, y, XUAN_CELADON_BRONZE[4 if (y % 3 != 0) else 2])
                else:
                    set_px(diff, x, y, XUAN_MOON_SILK[4 if fold_hi else (3 if abs(x - cx) < 0.8 else 2)])
            elif prog < 0.82:
                t_m = (prog - 0.54) / 0.28
                if t_m > BAYER2[y & 1, x & 1]:
                    set_px(diff, x, y, XUAN_JADE[4 if fold_hi else 3])
                    set_px(emis, x, y, XUAN_SWORD_EMIS[2], 145)
                else:
                    set_px(diff, x, y, XUAN_MOON_SILK[3 if fold_hi else 2])
            else:
                c = XUAN_SWORD_EMIS[4] if prog > 0.91 else XUAN_SWORD_EMIS[3]
                set_px(diff, x, y, c)
                set_px(emis, x, y, c, 245 if prog > 0.91 else 200)

    return diff, emis


def _paint_celadon_bronze_cat(
    pw: int,
    ph: int,
    face: str,
    ao_p: Optional[np.ndarray],
    style: dict,
    cube_name: str,
) -> Tuple[np.ndarray, np.ndarray]:
    """S-Curve Pale Celadon-Gold Bronze for Cloud Shoulders, Hair Crown, Sword Box & Bagua Ring."""
    role = style.get("bronze_role", "")
    diff = paint_metallic_gold(
        pw, ph, XUAN_CELADON_BRONZE, ao_p,
        face=face, verdigris=(role in ("cloud_pauldron", "sword_box", "trim")),
        seed_name=cube_name,
    )
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    # Cloud Shoulder Mantle (云肩): crisp dark-bronze recess inlaid with turquoise-jade cloud meander!
    if role == "cloud_pauldron" and face in ("up", "north", "south") and pw >= 6 and ph >= 4:
        fill_rect(diff, 1, 1, pw - 1, 2, XUAN_CELADON_BRONZE[0])
        if ph >= 5:
            cy = ph // 2
            for x in range(2, pw - 2):
                wy = cy + (0 if ((x // 2) % 2 == 0) else -1)
                if 1 <= wy < ph - 1:
                    set_px(diff, x, wy, XUAN_JADE[4 if x % 3 == 0 else 3])
                    if x % 3 == 0:
                        set_px(emis, x, wy, XUAN_SWORD_EMIS[2], 140)
        for x in range(pw):
            set_px(diff, x, ph - 1, XUAN_CELADON_BRONZE[4 if x % 4 != 0 else 5])

    # Taixu Sword Box (太虚剑匣): lacquered xuan-ink core + S-curve riveted bronze frame + spirit seal!
    elif role == "sword_box" and face in ("south", "north", "east", "west") and pw >= 6 and ph >= 12:
        inner = paint_forged_plate(
            pw - 4, ph - 4, XUAN_INK_SILK, None,
            face=face, seams=2, rivets=False, diagonal_sheen=True,
            battle_nicks=False, seed_name=cube_name + "_lacquer",
        )
        diff[2:ph - 2, 2:pw - 2] = inner
        # Crisp S-curve double bronze frame + corner rivets
        fill_rect(diff, 1, 1, pw - 1, 2, XUAN_CELADON_BRONZE[4])
        fill_rect(diff, 1, ph - 2, pw - 1, ph - 1, XUAN_CELADON_BRONZE[1])
        fill_rect(diff, 1, 1, 2, ph - 1, XUAN_CELADON_BRONZE[3])
        fill_rect(diff, pw - 2, 1, pw - 1, ph - 1, XUAN_CELADON_BRONZE[2])
        for rx in (1, pw - 2):
            for ry in (1, ph - 2):
                set_px(diff, rx, ry, XUAN_CELADON_BRONZE[5])

        if face == "south" and pw >= 10:
            cx, cy = pw // 2, ph // 2
            for y in range(4, ph - 4):
                c = XUAN_SWORD_EMIS[4] if abs(y - cy) <= 2 else XUAN_SWORD_EMIS[3]
                set_px(diff, cx, y, c)
                set_px(emis, cx, y, c, 240)
                if pw % 2 == 0 and cx - 1 >= 2:
                    set_px(diff, cx - 1, y, c)
                    set_px(emis, cx - 1, y, c, 240)
            r_d = min(4, pw // 2 - 2)
            for dy in range(-r_d, r_d + 1):
                for dx in range(-r_d, r_d + 1):
                    d = abs(dx) + abs(dy)
                    px, py = cx + dx, cy + dy
                    if 2 <= px < pw - 2 and 2 <= py < ph - 2:
                        if d == r_d:
                            set_px(diff, px, py, XUAN_CELADON_BRONZE[5 if dy <= 0 else 3])
                        elif d < r_d - 1:
                            c = XUAN_SWORD_EMIS[4] if d <= 1 else XUAN_SWORD_EMIS[3]
                            set_px(diff, px, py, c)
                            set_px(emis, px, py, c, 250)
        elif face in ("east", "west") and ph >= 14:
            cx = pw // 2
            for y in range(5, ph - 5, 4):
                set_px(diff, cx, y, XUAN_SWORD_EMIS[3])
                set_px(emis, cx, y, XUAN_SWORD_EMIS[3], 220)
                if y + 1 < ph - 4:
                    set_px(diff, cx, y + 1, XUAN_SWORD_EMIS[2])
                    set_px(emis, cx, y + 1, XUAN_SWORD_EMIS[2], 150)

    return diff, emis


def _paint_jian_blade_cat(
    pw: int,
    ph: int,
    face: str,
    style: dict,
    cube_name: str,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    1:1 Cataclysm Forged Chinese Jian Blade (powered directly by paint_forged_blade_1to1!):
      - Supports both vertical Jian (axis='y': Boss 54.5u sword + 6 back flying swords)
        and horizontal projectile Jian (axis='z': proj_flying_sword pointing -Z!).
      - Double-bevel silver-steel cutting edges + sweeping diagonal sheen + continuous glowing
        cyan-white spirit fuller vein flowing seamlessly across base/mid/tip!
    """
    seg = style.get("blade_seg", "mid")
    axis = style.get("axis", "y")
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    broad_faces = ("up", "down") if axis == "z" else ("north", "south")
    if face in broad_faces and pw >= 2:
        # Use paint_forged_blade_1to1 with deeper celadon-steel body + gleaming silver edges + cyan fuller!
        diff, emis = paint_forged_blade_1to1(
            pw, ph, CAT_DARK_STEEL,
            glow_pal=XUAN_SWORD_EMIS,
            has_fuller=(pw >= 3),
            diagonal_sheen=True,
            edge_nicks=(seg == "base" and pw >= 6),
            seed_name=cube_name,
        )
        # Lift outer cutting edges to razor frost-silver & guarantee continuous cyan fuller across segments!
        cx = (pw - 1) * 0.5
        y_min = max(1, int(round(ph * 0.28))) if seg == "tip" else 0
        y_max = (ph - 2) if seg == "base" else (ph - 1)
        for y in range(ph):
            in_core = (y_min <= y <= y_max)
            # Gleaming frost-silver honed cutting edges
            if pw >= 4:
                set_px(diff, 0, y, CAT_SILVER_BLADE[5 if (y % 5 == 0) else 4])
                set_px(diff, pw - 1, y, CAT_SILVER_BLADE[4 if (y % 5 == 2) else 3])
            for x in range(pw):
                adx = abs(x - cx)
                if in_core and adx <= (0.55 if pw <= 4 else 0.65):
                    c = XUAN_SWORD_EMIS[4] if (seg != "tip" or y > y_min) else XUAN_SWORD_EMIS[3]
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, 250)
                elif pw <= 3 and (not in_core):
                    set_px(diff, x, y, CAT_SILVER_BLADE[5 if x == pw // 2 else 4])
                    set_px(emis, x, y, (0, 0, 0), 0)
        return diff, emis

    if face in ("east", "west"):
        # Beveled forged cutting side edge (bright upper edge + deep steel lower bevel!)
        diff = new_rgba(pw, ph, CAT_DARK_STEEL[3], 255)
        if axis == "z" and ph >= 2:
            # Horizontal blade edge: top row gleaming silver, bottom row deep quenched steel
            for x in range(pw):
                set_px(diff, x, 0, CAT_SILVER_BLADE[5 if (x % 5 in (0, 1)) else 4])
                set_px(diff, x, ph - 1, CAT_DARK_STEEL[2])
        else:
            for y in range(ph):
                c = CAT_SILVER_BLADE[5] if (y % 5 in (0, 1)) else CAT_SILVER_BLADE[4]
                fill_rect(diff, 0, y, pw, y + 1, c)
        return diff, emis

    # Internal cap faces ("up"/"down" for vertical, "north"/"south" for horizontal)
    return new_rgba(pw, ph, CAT_SILVER_BLADE[1], 255), emis


def _paint_spirit_core_cat(pw: int, ph: int, face: str, style: dict) -> Tuple[np.ndarray, np.ndarray]:
    """Crisp Faceted Cyan-White Spirit Crystal or Octagonal Bronze-Jade Taiji Seal."""
    if style.get("taiji", False) and face in ("up", "down", "north", "south") and pw >= 8:
        diff = new_rgba(pw, ph, XUAN_CELADON_BRONZE[2], 255)
        emis = new_rgba(pw, ph, (0, 0, 0), 0)
        cx, cy = (pw - 1) * 0.5, (ph - 1) * 0.5
        for y in range(ph):
            for x in range(pw):
                nx = (x - cx) / max(1.0, pw * 0.5)
                ny = (y - cy) / max(1.0, ph * 0.5)
                r = math.hypot(nx, ny)
                if r > 0.96:
                    set_px(diff, x, y, XUAN_CELADON_BRONZE[1])
                elif r > 0.78:
                    set_px(diff, x, y, XUAN_CELADON_BRONZE[5 if (x + y) % 3 == 0 else 3])
                else:
                    s_div = 0.28 * math.sin(ny * math.pi)
                    dot_hi = math.hypot(nx, ny + 0.36) < 0.17
                    dot_lo = math.hypot(nx, ny - 0.36) < 0.17
                    is_yang = (nx > s_div)
                    if dot_hi:
                        is_yang = False
                    elif dot_lo:
                        is_yang = True
                    if is_yang:
                        c = XUAN_SWORD_EMIS[4] if r < 0.52 else XUAN_SWORD_EMIS[3]
                        set_px(diff, x, y, c)
                        set_px(emis, x, y, c, 255)
                    else:
                        c = XUAN_SWORD_EMIS[1] if r < 0.65 else XUAN_SWORD_EMIS[0]
                        set_px(diff, x, y, c)
                        set_px(emis, x, y, XUAN_SWORD_EMIS[2], 150)
        return diff, emis

    diff, emis = paint_faceted_gem_1to1(pw, ph, XUAN_SWORD_EMIS)
    # CRITICAL: copy full faceted jewel RGB into emissive layer so outer facets glow rich teal/cyan (NEVER black!)
    peak_mask = (emis[..., 3] > 0)
    emis[..., :3] = diff[..., :3]
    emis[..., 3] = np.where(peak_mask, 255, 195).astype(np.uint8)
    return diff, emis


def _paint_bagua_stone_cat(
    pw: int,
    ph: int,
    face: str,
    ao_p: Optional[np.ndarray],
    style: dict,
    cube_name: str,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Hand-Chiseled 6-Stop Ancient Oriental Bluestone for prop_bagua_node & prop_taixu_stele:
      - Zero airbrush fog; crisp hammered stone facets, weathering cracks & S-curve bronze lips.
      - bagua_top=True: razor octagonal S-curve bronze ring + 8 crisp glowing Bagua trigrams!
      - stele_front=True: monolithic chiseled bluestone cleft by a jagged glowing cyan sword scar
        & carved ancient vertical bronze/cyan seal-script glyphs!
    """
    is_stele_face = bool(style.get("stele_front", False))
    diff = paint_chiseled_stone(
        pw, ph, XUAN_BLUESTONE, ao_p,
        face=face,
        coursed_blocks=(not is_stele_face),
        cracks=True,
        trim_pal=XUAN_CELADON_BRONZE,
        trim_edge=style.get("trim_edge", ""),
        seed_name=cube_name,
    )
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    # 1) Bagua Node Top Surface: Octagonal Bronze Inlay + Crisp Glowing 8-Trigram Channels
    if style.get("bagua_top", False) and face == "up" and pw >= 16 and ph >= 16:
        cx, cy = (pw - 1) * 0.5, (ph - 1) * 0.5
        rad_max = min(pw, ph) * 0.48
        for y in range(ph):
            for x in range(pw):
                dx, dy = x - cx, y - cy
                r = math.hypot(dx, dy) / max(1.0, rad_max)
                ang = (math.degrees(math.atan2(dy, dx)) + 360.0) % 360.0
                sector = int((ang + 22.5) // 45.0) % 8
                local_a = abs(((ang + 22.5) % 45.0) - 22.5)

                if 0.85 <= r <= 0.94:
                    c_b = XUAN_CELADON_BRONZE[5 if (x + y) % 5 == 0 else (3 if r < 0.90 else 1)]
                    set_px(diff, x, y, c_b)
                elif 0.36 <= r <= 0.43:
                    is_core_ring = (0.38 <= r <= 0.41)
                    c = XUAN_SWORD_EMIS[3] if is_core_ring else XUAN_SWORD_EMIS[2]
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, 240 if is_core_ring else 165)
                elif local_a < 11.5 and (0.52 <= r <= 0.80):
                    ring_idx = 0 if r < 0.61 else (1 if r < 0.71 else 2)
                    is_solid = bool((sector >> ring_idx) & 1)
                    in_bar = (0.54 <= r <= 0.58) or (0.64 <= r <= 0.68) or (0.74 <= r <= 0.78)
                    if in_bar and (is_solid or local_a > 3.2):
                        c = XUAN_SWORD_EMIS[4] if ring_idx == 0 else XUAN_SWORD_EMIS[3]
                        set_px(diff, x, y, c)
                        set_px(emis, x, y, c, 245)
                elif abs(local_a - 22.5) < 2.2 and 0.44 <= r <= 0.85:
                    set_px(diff, x, y, XUAN_BLUESTONE[0])

    # 2) Taixu Stele Monolith Front/Back: Jagged Glowing Cyan Sword-Scar Cleave + Carved Seal Glyphs!
    if is_stele_face and face in ("north", "south") and pw >= 10 and ph >= 24:
        cx = (pw - 1) * 0.5
        # Crisp chiseled monolith border bevels (1px dark channel + 1px lit stone lip)
        fill_rect(diff, 1, 2, 2, ph - 2, XUAN_BLUESTONE[0])
        fill_rect(diff, pw - 2, 2, pw - 1, ph - 2, XUAN_BLUESTONE[0])
        fill_rect(diff, 2, 2, 3, ph - 2, XUAN_BLUESTONE[4])
        fill_rect(diff, pw - 3, 2, pw - 2, ph - 2, XUAN_BLUESTONE[4])

        # Razor jagged ancient sword-cleave scar slicing through the monolith
        for y in range(3, ph - 3):
            ty = (y - 3) / max(1.0, float(ph - 7))
            crack_jog = 0.9 if (0.32 < ty < 0.48) else (-0.8 if (0.66 < ty < 0.80) else 0.0)
            sx = cx + (0.5 - ty) * (pw * 0.22) + crack_jog
            ix = int(round(sx))
            # Crisp stepped dark-teal scorched rock lip (NO soft alpha blur!)
            for ox in (-2, 2):
                px = ix + ox
                if 2 <= px < pw - 2:
                    set_px(diff, px, y, XUAN_BLUESTONE[0])
            for ox in (-1, 1):
                px = ix + ox
                if 2 <= px < pw - 2:
                    set_px(diff, px, y, XUAN_SWORD_EMIS[1 if (y % 2 == 0) else 2])
                    set_px(emis, px, y, XUAN_SWORD_EMIS[2], 160)
            if 2 <= ix < pw - 2:
                c = XUAN_SWORD_EMIS[4] if (0.12 < ty < 0.88) else XUAN_SWORD_EMIS[3]
                set_px(diff, ix, y, c)
                set_px(emis, ix, y, c, 255)
            # Crisp diagonal branching splinter crack
            if abs(ty - 0.52) < 0.12:
                bx = ix + int(round((ty - 0.40) * 14.0))
                if 3 <= bx < pw - 3 and emis[y, bx, 3] == 0:
                    set_px(diff, bx, y, XUAN_SWORD_EMIS[2])
                    set_px(emis, bx, y, XUAN_SWORD_EMIS[2], 195)

        # Flanking carved ancient vertical seal-script glyphs on north face
        if face == "north" and pw >= 14:
            for gy in range(7, ph - 7, 6):
                for sx_g in (4, pw - 5):
                    if emis[gy, sx_g, 3] == 0:
                        set_px(diff, sx_g, gy, XUAN_SWORD_EMIS[3])
                        set_px(emis, sx_g, gy, XUAN_SWORD_EMIS[3], 200)
                        set_px(diff, sx_g, gy + 1, XUAN_SWORD_EMIS[2])
                        set_px(emis, sx_g, gy + 1, XUAN_SWORD_EMIS[2], 140)
                        if sx_g + 1 < pw - 3 and emis[gy, sx_g + 1, 3] == 0:
                            set_px(diff, sx_g + 1, gy, XUAN_CELADON_BRONZE[3])

    return diff, emis


def _paint_talisman_cat(pw: int, ph: int, face: str) -> Tuple[np.ndarray, np.ndarray]:
    """Weathered Daoist Sealing Talisman (镇剑灵符) with authentic vermilion cinnabar seal strokes!"""
    diff = idx_to_rgba(np.full((ph, pw), 2, dtype=np.int32), XUAN_TALISMAN, 255)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    if ph >= 3:
        fill_rect(diff, 0, 0, pw, 1, XUAN_TALISMAN[3])
        fill_rect(diff, 0, ph - 1, pw, ph, XUAN_TALISMAN[0])
    if face in ("north", "south") and pw >= 4 and ph >= 8:
        fill_rect(diff, 0, 0, 1, ph, XUAN_TALISMAN[1])
        fill_rect(diff, pw - 1, 0, pw, ph, XUAN_TALISMAN[0])
        cx = pw // 2
        # Crisp vermilion cinnabar Daoist fu-script strokes (zero Western motif!)
        for y in range(2, ph - 2):
            if y % 3 != 0:
                c = CAT_CINNABAR[3] if y % 2 == 0 else CAT_CINNABAR[2]
                set_px(diff, cx, y, c)
                set_px(emis, cx, y, CAT_CINNABAR[3], 180)
            if y % 4 == 1 and cx - 1 >= 1 and cx + 1 < pw - 1:
                set_px(diff, cx - 1, y, CAT_CINNABAR[2])
                set_px(diff, cx + 1, y, CAT_CINNABAR[3])
                set_px(emis, cx + 1, y, CAT_CINNABAR[3], 145)
    return diff, emis


# =============================================================================
# 5. Master Wave 3 Face Painter for Boss 3 Xuanxiao & 3 Taixu Props/Projectiles
# =============================================================================

def make_xuanxiao_face_painter(
    model,
    baked_ao_path: Optional[str] = None,
    baked_key_path: Optional[str] = None,  # Ignored in Wave 3: MC shades faces naturally!
):
    """
    Returns Cataclysm 5/6-stop hand-painted face_painter(cube, face, pw, ph).
    baked_ao_path (if provided) is used STRICTLY as discrete -1 stop crevice clamping.
    """
    ao_arr = None
    if baked_ao_path and os.path.exists(baked_ao_path):
        ao_arr = np.asarray(Image.open(baked_ao_path).convert("L"), dtype=np.uint8)

    s = model.tex_scale

    def painter(cube: Cube, face: str, pw: int, ph: int) -> Tuple[Image.Image, Image.Image]:
        rects = model.get_face_uv_rects(cube)
        u0, v0, _, _ = rects[face]
        ao_p = _sample_ao_clean(ao_arr, u0 * s, v0 * s, pw, ph)

        mat = cube.material
        st = cube.style
        lname = cube.name.lower()
        thin_p = (
            mat in ("xuan_ribbon", "daoist_robe", "jian_blade", "talisman_paper")
            or any(k in lname for k in ("ribbon", "sleeve", "skirt", "hem", "hairpin", "crown", "blade", "talisman"))
            or min(pw, ph) <= 4
        )

        if mat == "immortal_mask":
            d, e = _paint_immortal_mask_cat(pw, ph, face, ao_p, cube.name)
        elif mat == "ink_hair":
            d, e = _paint_ink_hair_cat(pw, ph, face, ao_p, cube.name)
        elif mat == "daoist_robe":
            d, e = _paint_daoist_robe_cat(pw, ph, face, ao_p, st, cube.name)
        elif mat == "xuan_ribbon":
            d, e = _paint_xuan_ribbon_cat(pw, ph, face, ao_p, seg_idx=int(st.get("seg", 1)))
        elif mat == "celadon_bronze":
            d, e = _paint_celadon_bronze_cat(pw, ph, face, ao_p, st, cube.name)
        elif mat == "celadon_jade":
            if st.get("lotus_glow", False) and face in ("north", "south", "up"):
                d, e = paint_faceted_gem_1to1(pw, ph, XUAN_JADE)
                # Subtle luminous jade-heart glow on brightest facets
                hi_mask = (e[..., 3] > 0)
                e[hi_mask, :3] = XUAN_SWORD_EMIS[3]
                e[hi_mask, 3] = 225
            else:
                d = paint_forged_plate(
                    pw, ph, XUAN_JADE, ao_p,
                    face=face, rivets=False, diagonal_sheen=True, battle_nicks=False,
                    seed_name=cube.name, thin_part=thin_p,
                )
                e = new_rgba(pw, ph, (0, 0, 0), 0)
        elif mat == "jian_blade":
            d, e = _paint_jian_blade_cat(pw, ph, face, st, cube.name)
        elif mat == "spirit_core":
            d, e = _paint_spirit_core_cat(pw, ph, face, st)
        elif mat == "bagua_stone":
            d, e = _paint_bagua_stone_cat(pw, ph, face, ao_p, st, cube.name)
        elif mat == "talisman_paper":
            d, e = _paint_talisman_cat(pw, ph, face)
        elif mat == "moon_white":
            d = paint_forged_plate(
                pw, ph, XUAN_MOON_SILK, ao_p,
                face=face, seams=st.get("seams", 0), rivets=False, diagonal_sheen=False,
                battle_nicks=False, trim_pal=XUAN_CELADON_BRONZE,
                trim_lip=("top" if st.get("trim_edge") == "top_bronze" else ""),
                seed_name=cube.name, thin_part=thin_p,
            )
            e = new_rgba(pw, ph, (0, 0, 0), 0)
        else:
            d = paint_forged_plate(
                pw, ph, XUAN_INK_SILK, ao_p,
                face=face, seams=st.get("seams", 0), rivets=False, diagonal_sheen=True,
                battle_nicks=False, seed_name=cube.name, thin_part=thin_p,
            )
            e = new_rgba(pw, ph, (0, 0, 0), 0)

        return Image.fromarray(d, mode="RGBA"), Image.fromarray(e, mode="RGBA")

    return painter


# =============================================================================
# 6. Companion Boss 1 Prop Upgrade: 「圣火符文柱」 (prop_holy_flame_pillar, 256x256)
# =============================================================================

def _apply_pillar_brazier_bounce_cat(diff: np.ndarray, emis: np.ndarray, cube_name: str, face: str) -> None:
    """Crisp stepped warm molten ember bounce strictly inside brazier bowl & crystal-facing prongs."""
    ph, pw = diff.shape[:2]
    name = cube_name.lower()

    if name == "capital_bowl" and face == "up" and pw >= 12 and ph >= 12:
        cx, cy = (pw - 1) * 0.5, (ph - 1) * 0.5
        ihx, ihy = pw * (9.0 / 26.0), ph * (9.0 / 26.0)
        for y in range(1, ph - 1):
            for x in range(1, pw - 1):
                d_out = max(abs(x - cx) - ihx, abs(y - cy) - ihy)
                if d_out <= 2.2:
                    c = CAT_EMBER[4] if d_out <= 1.0 else CAT_EMBER[3]
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, 190 if d_out <= 1.0 else 120)
        return

    if not name.startswith("prong_"):
        return
    inward_map = {"prong_n": "south", "prong_s": "north", "prong_e": "west", "prong_w": "east"}
    pfx = name[:7]
    if pfx in inward_map and face == inward_map[pfx]:
        for y in range(ph):
            for x in range(pw):
                if (x + y) % 2 == 0 or y >= ph // 2:
                    c = CAT_EMBER[4] if y >= int(ph * 0.65) else CAT_EMBER[3]
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, 155 if y >= int(ph * 0.65) else 95)


def make_holy_flame_pillar_cataclysm_painter(model, baked_ao_path: Optional[str] = None):
    """
    Wave 3 Cataclysm Hand-Crafted Pixel-Art Painter for Boss 1's 「圣火符文柱」 (prop_holy_flame_pillar):
      - 6-stop hand-chiseled obsidian-basalt masonry (MC-visible, zero plastic grey fog!).
      - Crisp fluted Gothic rune channels with blazing molten sigils (CAT_EMBER).
      - Riveted forged dark-steel brazier + high-contrast S-curve antique gold collar & prong tips.
      - Faceted incandescent Holy Flame Crystal core (paint_faceted_gem_1to1).
    """
    ao_arr = None
    if baked_ao_path and os.path.exists(baked_ao_path):
        ao_arr = np.asarray(Image.open(baked_ao_path).convert("L"), dtype=np.uint8)

    s = model.tex_scale

    def painter(cube: Cube, face: str, pw: int, ph: int) -> Tuple[Image.Image, Image.Image]:
        rects = model.get_face_uv_rects(cube)
        u0, v0, _, _ = rects[face]
        ao_p = _sample_ao_clean(ao_arr, u0 * s, v0 * s, pw, ph)

        mat = cube.material
        st = cube.style
        thin_p = (min(pw, ph) <= 4)
        e = new_rgba(pw, ph, (0, 0, 0), 0)

        if mat == "pillar_stone_v2":
            has_runes = bool(st.get("runes", False))
            d = paint_chiseled_stone(
                pw, ph, PILLAR_BASALT, ao_p,
                face=face,
                coursed_blocks=True,
                cracks=True,
                seed_name=cube.name,
            )
            if has_runes and face in ("north", "south", "east", "west") and pw >= 12 and ph >= 20:
                cx = pw // 2
                # Crisp fluted vertical stone recesses flanking the Gothic rune channel
                fill_rect(d, 2, 1, 3, ph - 1, PILLAR_BASALT[0])
                fill_rect(d, pw - 3, 1, pw - 2, ph - 1, PILLAR_BASALT[0])
                fill_rect(d, 3, 1, 4, ph - 1, PILLAR_BASALT[4])
                fill_rect(d, pw - 4, 1, pw - 3, ph - 1, PILLAR_BASALT[4])
                # Crisp Gothic glowing flame runes (stepped 1px ember channel + white-gold core!)
                glyphs = [
                    ["..#..", ".###.", "##.##", ".###.", "..#.."],
                    ["..#..", "..#..", "#####", "..#..", "..#.."],
                    ["#...#", ".#.#.", "..#..", ".#.#.", "..#.."],
                ]
                y_cur = 6
                for pat in glyphs:
                    if y_cur + 6 >= ph - 4:
                        break
                    for ry, row in enumerate(pat):
                        for rx, ch in enumerate(row):
                            if ch == "#":
                                px, py = cx - 2 + rx, y_cur + ry
                                for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                                    if 3 < px + ox < pw - 4 and 1 <= py + oy < ph - 1:
                                        set_px(d, px + ox, py + oy, CAT_EMBER[2])
                                        set_px(e, px + ox, py + oy, CAT_EMBER[2], 125)
                    for ry, row in enumerate(pat):
                        for rx, ch in enumerate(row):
                            if ch == "#":
                                px, py = cx - 2 + rx, y_cur + ry
                                c = CAT_EMBER[6] if (rx == 2 and ry == 2) else (CAT_EMBER[5] if rx == 2 else CAT_EMBER[4])
                                set_px(d, px, py, c)
                                set_px(e, px, py, c, 250)
                    y_cur += 10

        elif mat == "obsidian_steel":
            d = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face, seams=st.get("seams", 0), rivets=(pw >= 8 and ph >= 8),
                diagonal_sheen=True, battle_nicks=(pw >= 10),
                trim_pal=CAT_ANTIQUE_GOLD, trim_lip=st.get("gold_lip", ""),
                seed_name=cube.name, thin_part=thin_p,
            )
            _apply_pillar_brazier_bounce_cat(d, e, cube.name, face)

        elif mat == "dark_under":
            d = paint_forged_plate(
                pw, ph, CAT_UNDER_IRON, ao_p,
                face=face, seams=1, rivets=False, diagonal_sheen=False,
                battle_nicks=False, seed_name=cube.name, thin_part=thin_p,
            )

        elif mat == "antique_gold":
            d = paint_metallic_gold(
                pw, ph, CAT_ANTIQUE_GOLD, ao_p,
                face=face, verdigris=False, seed_name=cube.name,
            )
            _apply_pillar_brazier_bounce_cat(d, e, cube.name, face)

        elif mat == "ember_crystal":
            d, e = paint_faceted_gem_1to1(pw, ph, CAT_EMBER[2:])
            # CRITICAL: copy full faceted jewel RGB into emissive so every facet blazes molten orange->white-gold (NEVER black!)
            peak_m = (e[..., 3] > 0)
            e[..., :3] = d[..., :3]
            e[..., 3] = np.where(peak_m, 255, 215).astype(np.uint8)

        else:
            d = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face, seed_name=cube.name, thin_part=thin_p,
            )

        return Image.fromarray(d, mode="RGBA"), Image.fromarray(e, mode="RGBA")

    return painter
