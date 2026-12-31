"""
tex_painter_mingyan.py — Wave 3 Cataclysm / Mowzie's Mobs Hand-Crafted 32px/block Pixel-Art
Texture Engine for Boss 2: Rift Sovereign Mingyan (裂界双相兽 · 溟炎魔尊).

Wave 3 Overhaul Highlights (Strictly Aligned with cataclysm_pixel_art.py Benchmark):
  - ZERO 16-step smooth LUT interpolation, ZERO Gaussian blur, ZERO baked directional key-light!
  - Strictly 5-to-6 discrete hue-shifted palette stops calibrated for real Minecraft 26.1.2
    Lambertian face shading (dark obsidian-steel stays razor-crisp even on 0.6x shaded faces!).
  - Cycles GPU baked AO map is used ONLY as a crisp discrete -1 stop crevice clamp in deep
    joint contact pockets (apply_subtle_ao_clamp), NEVER creating muddy gray clouds on plates.
  - Right (+X, Western Pyro-Demon):
      * CAT_DARK_STEEL hand-crafted forged plate (45-deg brushed diagonal sheen, overlapping
        plate seams with 1px bright lip, corner rivets, battle nicks) + focused magma fissures.
      * High-contrast S-curve CAT_ANTIQUE_GOLD trim & rugged ringed volcanic demon horn.
  - Left (-X, Eastern Yin-Specter):
      * Hand-crafted cracked warm-ivory bone (6-stop warm ivory crest -> cool slate-blue bone
        crevice + jagged bone fractures & joint notches — ZERO smooth gray plastic!).
      * S-curve CAT_AGED_BRONZE with oxidized CAT_VERDIGRIS_PATINA verdigris patina on the
        14-segment floating specter_ring, clavicle & wrist bangles.
      * Crisp Bayer-pleated Eastern bamboo-indigo silk talisman ribbons with cloud-scroll trim
        and sharp cinnabar / spectral-cyan Daoist runes.
  - Organic Jagged Rift Seam Interlock along X=0:
      * Breaks the rigid straight X=0 midline split on head, snout, jaw, neck, chest, back,
        abdomen, pelvis, and tail_1..4 with interlocking jagged pixel teeth where obsidian armor
        and cracked ivory bone physically encroach across the boundary, stitched by alternating
        molten-orange & spectral-cyan energy fractures!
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
    CAT_EAST_BROCADE,
    CAT_EMBER,
    CAT_VERDIGRIS_PATINA,
    apply_subtle_ao_clamp,
    fill_rect,
    idx_to_rgba,
    new_rgba,
    paint_faceted_gem_1to1,
    paint_forged_plate,
    paint_metallic_gold,
    paint_pleated_brocade,
    palette_arr,
    set_px,
)


# =============================================================================
# 1. Calibrated 5/6-Stop Hue-Shifted Boss 2 Dual-Phase Palettes (MC Daylight Ready)
# =============================================================================

# Right (+X) Charred Demon Sinew / Under-Muscle (Warm scorched plum-crimson, never dead black!)
MING_CHARRED_HIDE = palette_arr([
    "#1C0B12",  # 0: deep scorched crevice
    "#31131C",  # 1: shadowed charred sinew
    "#4C1E26",  # 2: primary smoked demon hide
    "#6D2E32",  # 3: lit muscle ridge
    "#96443F",  # 4: warm ember-kissed bevel
    "#C26754",  # 5: sharp sinew highlight
])

# Right (+X) Volcanic Demon Horn (Cool charcoal-umber horn rings, readable in daylight)
MING_DEMON_HORN = palette_arr([
    "#19131E",  # 0: deep horn ring groove
    "#2E2334",  # 1: shadowed obsidian horn
    "#49394F",  # 2: primary volcanic horn body
    "#6A556D",  # 3: lit horn ridge
    "#947F94",  # 4: crisp weathered horn catchlight
])

# Left (-X) Xuanmo Ink-Indigo Specter Hide (Lifted to MC readable Eastern slate-indigo range)
MING_XUANMO_HIDE = palette_arr([
    "#101A29",  # 0: deep Xuanmo ink crevice
    "#1B2D45",  # 1: shadowed midnight indigo
    "#2B4563",  # 2: primary Xuanmo specter hide
    "#42668A",  # 3: lit ink-indigo sinew crest
    "#668FB5",  # 4: moonlight indigo bevel catchlight
])

# Left (-X) Hand-Crafted Cracked Ancient Ivory Demon Bone (Warm Ivory Crest -> Cool Slate-Blue Crevice!)
MING_IVORY_BONE = palette_arr([
    "#334054",  # 0: deep cool slate-blue bone fracture / joint crevice
    "#536378",  # 1: shadowed ancient bone
    "#8893A0",  # 2: cool-neutral weathered bone transition
    "#C0B9AC",  # 3: warm ancient ivory body
    "#DFD7C4",  # 4: bright warm ivory bone face
    "#F6F0DF",  # 5: crisp ivory ridge & fracture catchlight
])

# Left (-X) Spectral Yin Cyan-Jade Energy (High-purity spirit flame — strictly isolated from Pyro!)
MING_YIN_EMIS = palette_arr([
    "#26185E",  # 0: restrained abyssal indigo-violet edge aura
    "#14617A",  # 1: deep spectral sea-cyan
    "#1BA6BF",  # 2: vibrant Yin spirit cyan
    "#46E3F0",  # 3: bright luminous cyan
    "#9EF9FF",  # 4: frost-cyan core
    "#EBFFFF",  # 5: incandescent pale-spirit filament
])


# =============================================================================
# 2. Deterministic Helpers & Discrete AO Sampler (ZERO Blur, ZERO Keylight!)
# =============================================================================

def _seed(name: str) -> int:
    h = 2166136261
    for ch in name:
        h = ((h ^ ord(ch)) * 16777619) & 0xFFFFFFFF
    return h


def _sample_ao_raw(
    ao_arr: Optional[np.ndarray], px_x: int, px_y: int, pw: int, ph: int
) -> Optional[np.ndarray]:
    if ao_arr is None:
        return None
    H, W = ao_arr.shape[:2]
    if px_x < 0 or px_y < 0 or px_x + pw > W or px_y + ph > H:
        return None
    return ao_arr[px_y : px_y + ph, px_x : px_x + pw].astype(np.float32) / 255.0


# =============================================================================
# 3. Hand-Crafted Specialized Boss 2 Pixel-Art Painters
# =============================================================================

def _paint_cracked_ivory_bone(
    pw: int,
    ph: int,
    ao: Optional[np.ndarray],
    *,
    face: str = "north",
    seams: int = 0,
    seed_name: str = "",
    yin_tip: str = "",
    glow_ratio: float = 0.42,
    inner_yin_glow: bool = False,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Hand-Crafted Ancient Cracked Ivory Demon Bone (Mowzie's Mobs / Cataclysm Bone Standard):
      - Warm ivory main faces (#C0B9AC / #DFD7C4) shifting into cool slate-blue crevices (#334054 / #536378).
      - Sculpted lengthwise bone ridge + joint end darkening + crisp jagged pixel bone fractures
        (1px Stop 0 crack + 1px Stop 5 ivory catchlight edge — ZERO smooth gray plastic!).
      - Stepped V-tongue spectral cyan spirit infusion on sharp bone tips when requested.
    """
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    sd = _seed(seed_name + ":" + face)

    base = 4 if face == "up" else (2 if face == "down" else 3)
    idx = np.full((ph, pw), base, dtype=np.int32)

    # Sculpted organic bone convexity (central bright ivory ridge + cool slate-blue side bevels)
    if pw >= 4 and ph >= 4:
        yy, xx = np.mgrid[0:ph, 0:pw]
        if ph >= pw:
            cx = (pw - 1) * 0.5
            dist_c = np.abs(xx - cx) / max(1.0, pw * 0.5)
            idx = np.where(dist_c < 0.36, np.minimum(4, idx + 1), idx)
            idx = np.where(dist_c > 0.78, np.maximum(1, idx - 1), idx)
            # Subtle weathered transverse bone growth lines (ordered Bayer step)
            band = ((yy + (sd % 5)) % 6 == 0) & (dist_c > 0.35)
            idx = np.where(band, np.maximum(2, idx - 1), idx)
        else:
            cy = (ph - 1) * 0.5
            dist_c = np.abs(yy - cy) / max(1.0, ph * 0.5)
            idx = np.where(dist_c < 0.36, np.minimum(4, idx + 1), idx)
            idx = np.where(dist_c > 0.78, np.maximum(1, idx - 1), idx)

    # Discrete joint-contact AO crevice clamp ONLY (preserves bright warm ivory planes!)
    if min(pw, ph) >= 5:
        idx = apply_subtle_ao_clamp(idx, ao, threshold=0.30, deep_threshold=0.14)

    # Crisp 1px bone rim catchlight & cool bottom shadow
    if pw >= 3 and ph >= 3:
        idx[0, :] = np.maximum(idx[0, :], 4)
        idx[0, 1 : pw - 1] = 5
        idx[ph - 1, :] = 1
        idx[:, pw - 1] = np.minimum(idx[:, pw - 1], 2)
    elif pw >= 2 and ph >= 2:
        idx[0, :] = 4
        idx[ph - 1, :] = 1

    # Bone segment notches (knuckles / ribs / vertebrate rings)
    if seams > 0 and ph >= 8:
        step = max(4, ph // (seams + 1))
        for sy in range(step, ph - 2, step):
            idx[sy, 1 : max(2, pw - 1)] = 0
            if sy + 1 < ph - 1:
                idx[sy + 1, 1 : max(2, pw - 1)] = 5

    # Hand-painted deterministic jagged bone crack + subtle fracture catchlight!
    if pw >= 6 and ph >= 6 and face in ("north", "south", "east", "west", "up"):
        # Primary hairline crack stepping cleanly across the bone plate
        start_from_top = (sd % 2 == 0)
        cx_k = 2 + (sd % max(1, pw - 4))
        crack_len = min(max(3, ph // 2), 8)
        cy_k = 1 if start_from_top else (ph - 2)
        dy_dir = 1 if start_from_top else -1
        for step_i in range(crack_len):
            kx = cx_k + ((step_i // 2) * (1 if (sd & 4) else -1))
            ky = cy_k + step_i * dy_dir
            if 1 <= kx < pw - 1 and 1 <= ky < ph - 1:
                idx[ky, kx] = 0
                if kx + 1 < pw - 1:
                    idx[ky, kx + 1] = max(int(idx[ky, kx + 1]), 5)
        # Small secondary Y-fork on wide bone plates
        if pw >= 10 and ph >= 10:
            fx = pw - 3 - ((sd >> 3) % max(1, pw // 3))
            fy = ph // 2
            for dx, dy in ((0, 0), (1, 1), (-1, 1), (0, -1)):
                if 1 <= fx + dx < pw - 1 and 1 <= fy + dy < ph - 1:
                    idx[fy + dy, fx + dx] = 0
            if 1 <= fx + 1 < pw - 1 and 1 <= fy < ph - 1:
                idx[fy, fx + 1] = 5

    diff = idx_to_rgba(idx, MING_IVORY_BONE, 255)

    # Stepped pixel-art spectral cyan tip infusion (V-tongue discrete steps, ZERO smooth fade!)
    if yin_tip in ("up", "down"):
        if (yin_tip == "up" and face == "up") or (yin_tip == "down" and face == "down"):
            fill_rect(diff, 0, 0, pw, ph, MING_YIN_EMIS[4])
            fill_rect(emis, 0, 0, pw, ph, MING_YIN_EMIS[4], 245)
        elif face in ("north", "south", "east", "west") and ph >= 4:
            gh = max(2, int(round(ph * glow_ratio)))
            cx_f = (pw - 1) * 0.5
            for idx_y in range(gh):
                y = idx_y if yin_tip == "up" else (ph - 1 - idx_y)
                for x in range(pw):
                    # Crisp V-tongue flame shape (longer along center spine, shorter at edges)
                    dx_n = abs(x - cx_f) / max(1.0, pw * 0.5)
                    t = 1.0 - (idx_y / max(1.0, float(gh))) - 0.22 * dx_n
                    if t <= 0.0:
                        continue
                    if t > 0.72:
                        c, a = MING_YIN_EMIS[5], 255
                    elif t > 0.48:
                        c, a = MING_YIN_EMIS[4], 240
                    elif t > 0.24:
                        c, a = MING_YIN_EMIS[3], 205
                    elif t > 0.10:
                        c, a = MING_YIN_EMIS[2], 145
                    else:
                        c, a = MING_YIN_EMIS[1], 75
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, a)

    # Restrained inner chest-rib cyan spirit glow kissing the Yin-Yang Core
    if inner_yin_glow and face in ("north", "east") and pw >= 4:
        gx = 0 if face == "north" else pw - 1
        for y in range(1, ph - 1):
            c = MING_YIN_EMIS[3] if (y % 2 == 0) else MING_YIN_EMIS[2]
            set_px(diff, gx, y, c)
            set_px(emis, gx, y, c, 195)

    return diff, emis


def _carve_pixel_lava_crack(
    diff: np.ndarray, emis: np.ndarray, pw: int, ph: int, seed_name: str
) -> None:
    """
    Hand-crafted jagged volcanic magma crack carved into CAT_DARK_STEEL plates:
    1px dark-indigo scorched fracture bevel -> blazing orange-gold interior filament.
    Strictly focused (<10% plate area) with crisp pixel corners!
    """
    if pw < 8 or ph < 8:
        return
    sd = _seed(seed_name + ":lava")
    cx = int(round(pw * (0.36 if (sd % 2 == 0) else 0.62)))
    y0 = max(2, int(ph * 0.20))
    y1 = min(ph - 3, int(ph * 0.80))
    cur_x = cx
    step_dir = 1 if (sd & 2) else -1
    for y in range(y0, y1 + 1):
        t = (y - y0) / max(1.0, float(y1 - y0))
        if (y - y0) % 3 == 1:
            cur_x += step_dir
        elif (y - y0) % 5 == 0:
            cur_x -= step_dir
        fx = max(2, min(pw - 3, cur_x))
        # Scorched dark lip framing the crack (makes lava pop cleanly against CAT_DARK_STEEL!)
        set_px(diff, fx - 1, y, CAT_DARK_STEEL[0])
        set_px(diff, fx + 1, y, CAT_EMBER[1] if 0.25 < t < 0.75 else CAT_DARK_STEEL[0])
        if 0.25 < t < 0.75:
            set_px(emis, fx + 1, y, CAT_EMBER[1], 80)
        # Stepped incandescent lava vein core
        if 0.36 <= t <= 0.64:
            c, a = CAT_EMBER[5], 255
        elif 0.18 <= t <= 0.82:
            c, a = CAT_EMBER[3], 225
        else:
            c, a = CAT_EMBER[2], 145
        set_px(diff, fx, y, c)
        set_px(emis, fx, y, c, a)
        # Small 2px jagged side branch mid-crack on wide armor plates
        if pw >= 12 and y == (y0 + y1) // 2:
            bx = fx + (2 * step_dir)
            if 2 <= bx < pw - 2:
                set_px(diff, fx + step_dir, y, CAT_EMBER[4])
                set_px(emis, fx + step_dir, y, CAT_EMBER[4], 215)
                set_px(diff, bx, y + 1, CAT_EMBER[2])
                set_px(emis, bx, y + 1, CAT_EMBER[2], 140)


def _paint_muscular_hide(
    pw: int, ph: int, pal: np.ndarray, ao: Optional[np.ndarray], *, face: str, seams: int, seed_name: str
) -> np.ndarray:
    """
    Clean Cataclysm / Mowzie's Mobs Beast Hide & Under-Scale Muscle Texture:
    Broad restful 5/6-stop planes with sculptural anatomical muscle bands & restrained
    scale/sinew clusters (ZERO noisy diagonal knit-grid patterns!).
    """
    n = len(pal)
    sd = _seed(seed_name + ":hide:" + face)
    base = 3 if face == "up" else (1 if face == "down" else 2)
    idx = np.full((ph, pw), base, dtype=np.int32)

    # Sculpted broad anatomical volume (vertical ridge relief + subtle upper catchlight plane)
    if pw >= 4 and ph >= 4:
        yy, xx = np.mgrid[0:ph, 0:pw]
        cx = (pw - 1) * 0.5
        dist_c = np.abs(xx - cx) / max(1.0, pw * 0.5)
        # Upper-center clean muscle highlight band, shaded edges
        idx = np.where((dist_c < 0.48) & (yy < ph * 0.55), np.minimum(n - 2, idx + 1), idx)
        idx = np.where(dist_c > 0.82, np.maximum(1, idx - 1), idx)

        # Restrained broad armored-hide rib/scale bands on large surfaces (every 5..6 px, NOT busy knit!)
        if pw >= 8 and ph >= 10 and face in ("north", "south", "east", "west"):
            band_step = 5
            for y in range(band_step, ph - 2, band_step):
                # Gently arched anatomical hide fold / dermal scale seam
                for x in range(1, pw - 1):
                    arch = 1 if (abs(x - cx) > pw * 0.30) else 0
                    yy_b = y + arch
                    if 1 <= yy_b < ph - 1:
                        idx[yy_b, x] = 0
                        if yy_b - 1 >= 1 and ((x + sd) % 4 != 0):
                            idx[yy_b - 1, x] = min(n - 2, base + 1)

    if min(pw, ph) >= 5:
        idx = apply_subtle_ao_clamp(idx, ao, threshold=0.32, deep_threshold=0.14)

    # Crisp restrained rim bevels
    if pw >= 3 and ph >= 3:
        idx[0, :] = np.maximum(idx[0, :], min(n - 2, 3))
        idx[ph - 1, :] = 0
        idx[:, pw - 1] = np.minimum(idx[:, pw - 1], 1)

    if seams > 0 and ph >= 8:
        step = max(5, ph // (seams + 1))
        for sy in range(step, ph - 2, step):
            idx[sy, 1 : max(2, pw - 1)] = 0
            if sy + 1 < ph - 1:
                idx[sy + 1, 1 : max(2, pw - 1)] = min(n - 1, 3)

    return idx_to_rgba(idx, pal, 255)


def _paint_demon_horn(
    pw: int, ph: int, ao: Optional[np.ndarray], *, face: str, fractured_tip: bool, seed_name: str
) -> Tuple[np.ndarray, np.ndarray]:
    """Rugged ringed Western volcanic demon horn with blazing fractured volcanic glass break!"""
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    idx = np.full((ph, pw), 2, dtype=np.int32)
    if pw >= 3 and ph >= 4 and face in ("north", "south", "east", "west"):
        for y in range(ph):
            ring = y % 4
            if ring == 0:
                idx[y, :] = 0  # Deep carved horn ridge valley
            elif ring == 1:
                idx[y, :] = 4  # Crisp weathered catchlight ridge
            elif ring == 2:
                idx[y, :] = 2
            else:
                idx[y, :] = 1
        # Longitudinal edge contrast
        idx[:, 0] = np.minimum(4, idx[:, 0] + 1)
        idx[:, pw - 1] = np.maximum(0, idx[:, pw - 1] - 1)
    diff = idx_to_rgba(idx, MING_DEMON_HORN, 255)

    if fractured_tip:
        if face == "up":
            # Faceted blazing fractured volcanic cross-section!
            diff, emis = paint_faceted_gem_1to1(pw, ph, CAT_EMBER[1:])
            emis[..., 3] = 250
        elif face in ("north", "south", "east", "west") and ph >= 4:
            gh = max(2, int(round(ph * 0.44)))
            for y in range(gh):
                for x in range(pw):
                    # Stepped jagged volcanic fracture line
                    jag = 1 if ((x + y) % 2 == 0) else 0
                    eff_y = y + jag * 0.45
                    t = 1.0 - (eff_y / max(1.0, float(gh)))
                    if t <= 0.0:
                        continue
                    if t > 0.72:
                        c, a = CAT_EMBER[6], 255
                    elif t > 0.48:
                        c, a = CAT_EMBER[4], 240
                    elif t > 0.24:
                        c, a = CAT_EMBER[3], 195
                    else:
                        c, a = CAT_EMBER[1], 115
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, a)
    return diff, emis


def _paint_magma_claw(
    pw: int, ph: int, ao: Optional[np.ndarray], *, face: str, style: dict, seed_name: str
) -> Tuple[np.ndarray, np.ndarray]:
    """CAT_DARK_STEEL forged volcanic claw tapering into stepped V-tongue molten cutting edge!"""
    diff = paint_forged_plate(
        pw, ph, CAT_DARK_STEEL, ao,
        face=face, rivets=False, diagonal_sheen=True, battle_nicks=False,
        seed_name=seed_name, thin_part=True,
    )
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    glow_dir = style.get("glow_dir", "down")
    glow_ratio = float(style.get("glow_ratio", 0.55))

    if (glow_dir == "down" and face == "down") or (glow_dir == "up" and face == "up"):
        fill_rect(diff, 0, 0, pw, ph, CAT_EMBER[5])
        fill_rect(emis, 0, 0, pw, ph, CAT_EMBER[5], 250)
        return diff, emis

    if face in ("north", "south", "east", "west") and ph >= 4:
        gh = max(2, int(round(ph * glow_ratio)))
        cx = (pw - 1) * 0.5
        for idx_y in range(gh):
            y = (ph - 1 - idx_y) if glow_dir == "down" else idx_y
            for x in range(pw):
                dx_n = abs(x - cx) / max(1.0, pw * 0.5)
                t = 1.0 - (idx_y / max(1.0, float(gh))) - 0.20 * dx_n
                if t <= 0.0:
                    continue
                if t > 0.74:
                    c, a = CAT_EMBER[6], 255
                elif t > 0.50:
                    c, a = CAT_EMBER[4], 240
                elif t > 0.26:
                    c, a = CAT_EMBER[3], 200
                elif t > 0.12:
                    c, a = CAT_EMBER[2], 135
                else:
                    c, a = CAT_EMBER[0], 55
                set_px(diff, x, y, c)
                set_px(emis, x, y, c, a)
    return diff, emis


def _paint_ancient_bronze_ring(
    pw: int, ph: int, ao: Optional[np.ndarray], *, face: str, ring_glow: bool, seed_name: str
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Eastern S-Curve Patinated Ancient Bronze (CAT_AGED_BRONZE + CAT_VERDIGRIS_PATINA):
    Rich oxidized bronze metal with crisp verdigris crevices and restrained spectral-cyan
    inner cloud-thunder inlay on the floating specter_ring!
    """
    diff = paint_metallic_gold(
        pw, ph, CAT_AGED_BRONZE, ao,
        face=face, verdigris=True, seed_name=seed_name,
    )
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    # Extra hand-placed verdigris patina flecks on bronze cuffs / ring edges so Eastern patina reads clearly!
    sd = _seed(seed_name + ":pat:" + face)
    if pw >= 4 and ph >= 4:
        for y in range(1, ph - 1):
            if (y + sd) % 4 == 1:
                set_px(diff, pw - 2, y, CAT_VERDIGRIS_PATINA)
        if pw >= 6:
            set_px(diff, 1, ph - 2, CAT_VERDIGRIS_PATINA)

    if ring_glow:
        if face in ("north", "south") and pw >= 2:
            inner_x = 0 if face == "north" else pw - 1
            for y in range(ph):
                # Crisp dotted cloud-thunder spirit inlay along the inner ring rim
                c = MING_YIN_EMIS[4] if (y % 4 == 1) else MING_YIN_EMIS[3]
                a = 235 if (y % 4 == 1) else 190
                set_px(diff, inner_x, y, c)
                set_px(emis, inner_x, y, c, a)
        elif face == "west" and pw >= 2:
            mx = pw // 2
            for y in range(ph):
                c = MING_YIN_EMIS[4] if (y % 3 == 0) else MING_YIN_EMIS[3]
                set_px(diff, mx, y, c)
                set_px(emis, mx, y, c, 220)
    return diff, emis


def _paint_talisman_ribbon(
    pw: int, ph: int, ao: Optional[np.ndarray], *, face: str, style: dict
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Crisp Bayer-Pleated Eastern Daoist Talisman Ribbon (ZERO Blur, ZERO Floating Cutouts!):
      - CAT_EAST_BROCADE dark bamboo-indigo silk with stepped pleats.
      - CAT_AGED_BRONZE / CAT_CINNABAR crisp key-fret borders.
      - Razor-sharp cinnabar vermilion or spectral-cyan vertical Daoist talisman runes!
    """
    tattered = bool(style.get("tattered", False))
    seal_mode = style.get("seal_mode", "cyan")

    def tear_cut_y(u_norm: float) -> int:
        if not tattered:
            return ph
        dip = 0.24 * math.sin(u_norm * math.pi * 2.0 + 0.4) + 0.14 * (u_norm - 0.5)
        cut_frac = max(0.56, min(0.95, 0.80 - dip))
        return int(round(ph * cut_frac))

    if tattered and face == "down":
        return new_rgba(pw, ph, (0, 0, 0), 0), new_rgba(pw, ph, (0, 0, 0), 0)

    diff, emis = paint_pleated_brocade(
        pw, ph, CAT_EAST_BROCADE, CAT_AGED_BRONZE, ao,
        face=face, style="eastern", heraldry=False, tattered=False,
    )

    if face in ("east", "west") and tattered:
        cut_e = tear_cut_y(0.0 if face == "east" else 1.0)
        if cut_e < ph:
            diff[cut_e:, :, 3] = 0
            emis[cut_e:, :, 3] = 0
        return diff, emis

    if face not in ("north", "south"):
        return diff, emis

    # Crisp Eastern key-fret vertical ribbon borders
    if pw >= 4:
        b_hi = CAT_AGED_BRONZE[4] if seal_mode == "cyan" else CAT_CINNABAR[3]
        b_md = CAT_AGED_BRONZE[2] if seal_mode == "cyan" else CAT_CINNABAR[1]
        for y in range(ph):
            c = b_hi if (y % 3 != 0) else b_md
            set_px(diff, 0, y, c)
            set_px(diff, pw - 1, y, c)

    # Sharp vertical Daoist calligraphy talisman sigils along centerline!
    cx = pw // 2
    sig_hi = MING_YIN_EMIS[4] if seal_mode == "cyan" else CAT_CINNABAR[4]
    sig_md = MING_YIN_EMIS[3] if seal_mode == "cyan" else CAT_CINNABAR[3]
    sig_dk = MING_YIN_EMIS[1] if seal_mode == "cyan" else CAT_CINNABAR[1]
    if pw >= 4 and ph >= 10:
        for gy in range(2, ph - 5, 7):
            # Clean Daoist seal glyph: top cap + cross-bar + spine + lower hook
            set_px(diff, cx, gy, sig_hi)
            set_px(emis, cx, gy, sig_hi, 235)
            for dx in (-1, 0, 1):
                if 1 <= cx + dx < pw - 1:
                    set_px(diff, cx + dx, gy + 1, sig_md)
                    set_px(emis, cx + dx, gy + 1, sig_md, 195)
            for dy in (2, 3, 4):
                if gy + dy < ph - 1:
                    c = sig_hi if dy == 3 else sig_md
                    set_px(diff, cx, gy + dy, c)
                    set_px(emis, cx, gy + dy, c, 230 if dy == 3 else 185)
            if gy + 3 < ph - 1:
                if cx - 1 >= 1:
                    set_px(diff, cx - 1, gy + 3, sig_dk)
                    set_px(emis, cx - 1, gy + 3, sig_md, 165)
                if cx + 1 < pw - 1:
                    set_px(diff, cx + 1, gy + 4, sig_dk)
                    set_px(emis, cx + 1, gy + 4, sig_md, 165)

    # World-aligned swallowtail tattered hem with crisp glowing spirit edge
    if tattered:
        for x in range(pw):
            u_norm = (x / max(1.0, pw - 1.0)) if face == "north" else (1.0 - x / max(1.0, pw - 1.0))
            cy_cut = tear_cut_y(u_norm)
            if cy_cut < ph:
                diff[cy_cut:, x, 3] = 0
                emis[cy_cut:, x, 3] = 0
            if 0 <= cy_cut - 1 < ph:
                set_px(diff, x, cy_cut - 1, MING_YIN_EMIS[3])
                set_px(emis, x, cy_cut - 1, MING_YIN_EMIS[3], 215)
            if 0 <= cy_cut - 2 < ph and (x % 2 == 0):
                set_px(diff, x, cy_cut - 2, MING_YIN_EMIS[2])
                set_px(emis, x, cy_cut - 2, MING_YIN_EMIS[2], 125)

    return diff, emis


def _paint_beast_skull_half(
    pw: int, ph: int, ao: Optional[np.ndarray], *, face: str, side: str, seed_name: str
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Predatory Asymmetric Beast Skull Halves (Cataclysm Hand-Crafted Pixel Art):
      - side == "pyro" (+X): CAT_DARK_STEEL forged obsidian helm-skull + slanting molten eye!
      - side == "yin"  (-X): MING_IVORY_BONE cracked ancient demon bone mask + slanting cyan eye + cinnabar war mark!
    """
    if side == "pyro":
        diff = paint_forged_plate(
            pw, ph, CAT_DARK_STEEL, ao,
            face=face, rivets=False, diagonal_sheen=True, battle_nicks=True, seed_name=seed_name,
        )
        emis = new_rgba(pw, ph, (0, 0, 0), 0)
    else:
        diff, emis = _paint_cracked_ivory_bone(pw, ph, ao, face=face, seed_name=seed_name)

    ey_base = max(2, int(ph * 0.34))

    # Side temple eye continuation (east for +X pyro, west for -X yin)
    if side == "pyro" and face == "east":
        for dx in range(4):
            x = pw - 1 - dx
            ey = ey_base - 1 - (dx // 2)
            for dy in (-1, 0, 1, 2):
                set_px(diff, x, ey + dy, CAT_DARK_STEEL[0])
            c = CAT_EMBER[5] if dx <= 1 else CAT_EMBER[3]
            set_px(diff, x, ey, c)
            set_px(emis, x, ey, c, 250 if dx <= 1 else 210)
            if dx <= 1:
                set_px(diff, x, ey + 1, CAT_EMBER[3])
                set_px(emis, x, ey + 1, CAT_EMBER[3], 225)
        return diff, emis

    if side == "yin" and face == "west":
        for dx in range(4):
            x = dx
            ey = ey_base - 1 - (dx // 2)
            for dy in (-1, 0, 1, 2):
                set_px(diff, x, ey + dy, MING_XUANMO_HIDE[0])
            c = MING_YIN_EMIS[4] if dx <= 1 else MING_YIN_EMIS[3]
            set_px(diff, x, ey, c)
            set_px(emis, x, ey, c, 250 if dx <= 1 else 210)
            if dx <= 1:
                set_px(diff, x, ey + 1, MING_YIN_EMIS[3])
                set_px(emis, x, ey + 1, MING_YIN_EMIS[3], 225)
        return diff, emis

    if face != "north":
        return diff, emis

    if side == "pyro":
        # Fierce slanted molten demon eye slit + crisp forged eyebrow ridge
        for x in range(0, pw - 1):
            t = 1.0 - (x / max(1.0, pw - 1.0))
            ey = int(round(ey_base - t * max(2.0, ph * 0.16)))
            for dy in (-1, 0, 1, 2):
                set_px(diff, x, ey + dy, CAT_DARK_STEEL[0])
            set_px(diff, x, ey - 2, CAT_DARK_STEEL[4])
            if t >= 0.12:
                c = CAT_EMBER[6] if 0.36 <= t <= 0.68 else (CAT_EMBER[4] if t > 0.22 else CAT_EMBER[3])
                set_px(diff, x, ey, c)
                set_px(emis, x, ey, c, 255)
                if 0.24 <= t <= 0.80:
                    set_px(diff, x, ey + 1, CAT_EMBER[3])
                    set_px(emis, x, ey + 1, CAT_EMBER[3], 240)
    else:
        # Fierce slanted spectral cyan oni/fox eye slit + subtle cinnabar cheek ritual stroke!
        for x in range(1, pw):
            t = x / max(1.0, pw - 1.0)
            ey = int(round(ey_base - t * max(2.0, ph * 0.16)))
            for dy in (-1, 0, 1, 2):
                set_px(diff, x, ey + dy, MING_XUANMO_HIDE[0])
            set_px(diff, x, ey - 2, MING_IVORY_BONE[5])
            if t >= 0.12:
                c = MING_YIN_EMIS[5] if 0.36 <= t <= 0.68 else (MING_YIN_EMIS[4] if t > 0.22 else MING_YIN_EMIS[3])
                set_px(diff, x, ey, c)
                set_px(emis, x, ey, c, 255)
                if 0.24 <= t <= 0.80:
                    set_px(diff, x, ey + 1, MING_YIN_EMIS[3])
                    set_px(emis, x, ey + 1, MING_YIN_EMIS[3], 240)
        # Subtle Eastern cinnabar demon-mask war marking beneath outer cheekbone
        if pw >= 8 and ph >= 10:
            for d in range(3):
                set_px(diff, pw - 2 - d, ey_base + 4 + (d // 2), CAT_CINNABAR[2 if d > 0 else 3])

    return diff, emis


def _paint_yin_yang_core(pw: int, ph: int, face: str, side: str) -> Tuple[np.ndarray, np.ndarray]:
    """Crisp faceted high-contrast Yin-Yang Dual Core (zero muddy blending!)."""
    diff = new_rgba(pw, ph, CAT_DARK_STEEL[0], 255)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    cx, cy = (pw - 1) * 0.5, (ph - 1) * 0.5

    if side == "orb":
        for y in range(ph):
            for x in range(pw):
                nx = (x - cx) / max(1.0, pw * 0.5)
                ny = (y - cy) / max(1.0, ph * 0.5)
                r = math.hypot(nx, ny)
                if r > 0.96:
                    set_px(diff, x, y, CAT_AGED_BRONZE[1])
                    continue
                s_curve = nx + 0.44 * math.sin(ny * math.pi)
                if face == "south":
                    s_curve = -s_curve
                if abs(s_curve) < 0.14:
                    set_px(diff, x, y, CAT_DARK_STEEL[0])
                    continue
                is_pyro = s_curve < 0.0
                d_top = math.hypot(nx, ny + 0.44)
                d_bot = math.hypot(nx, ny - 0.44)
                if d_top < 0.24:
                    c, a = MING_YIN_EMIS[5], 255
                elif d_bot < 0.24:
                    c, a = CAT_EMBER[6], 255
                elif is_pyro:
                    c, a = (CAT_EMBER[5], 255) if r < 0.62 else (CAT_EMBER[3], 220)
                else:
                    c, a = (MING_YIN_EMIS[4], 255) if r < 0.62 else (MING_YIN_EMIS[2], 220)
                set_px(diff, x, y, c)
                set_px(emis, x, y, c, a)
        return diff, emis

    gem_pal = CAT_EMBER[2:] if side == "pyro" else MING_YIN_EMIS[1:]
    diff, emis = paint_faceted_gem_1to1(pw, ph, gem_pal)
    # 1px dark forged containment bezel so Pyro-Yang & Yin-Specter arcs pop cleanly!
    rim = CAT_DARK_STEEL[0] if side == "pyro" else MING_XUANMO_HIDE[0]
    if pw >= 4 and ph >= 4:
        for x in range(pw):
            set_px(diff, x, 0, rim)
            set_px(diff, x, ph - 1, rim)
            set_px(emis, x, 0, (0, 0, 0), 0)
            set_px(emis, x, ph - 1, (0, 0, 0), 0)
        for y in range(ph):
            set_px(diff, 0, y, rim)
            set_px(diff, pw - 1, y, rim)
            set_px(emis, 0, y, (0, 0, 0), 0)
            set_px(emis, pw - 1, y, (0, 0, 0), 0)
    return diff, emis


def _paint_rift_energy_fin(
    pw: int, ph: int, ao: Optional[np.ndarray], *, face: str, phase: str, seed_name: str
) -> Tuple[np.ndarray, np.ndarray]:
    """Stepped hand-painted dual-phase tail / dorsal energy fin (zero blur!)."""
    base_pal = CAT_DARK_STEEL if phase == "pyro" else MING_XUANMO_HIDE
    glow_pal = CAT_EMBER if phase == "pyro" else MING_YIN_EMIS
    diff = paint_forged_plate(
        pw, ph, base_pal, ao, face=face, rivets=False, diagonal_sheen=False,
        battle_nicks=False, seed_name=seed_name, thin_part=True,
    )
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    if face == "up":
        fill_rect(diff, 0, 0, pw, ph, glow_pal[-2])
        fill_rect(emis, 0, 0, pw, ph, glow_pal[-2], 245)
        return diff, emis

    if face in ("north", "south", "east", "west") and ph >= 4:
        gh = max(2, int(round(ph * 0.56)))
        for y in range(gh):
            for x in range(pw):
                # Stepped jagged fin flame contour
                jag = ((x * 3 + y) % 3 == 0)
                t = 1.0 - ((y + (0.5 if jag else 0.0)) / max(1.0, float(gh)))
                if t <= 0.0:
                    continue
                if t > 0.72:
                    c, a = glow_pal[-1], 255
                elif t > 0.48:
                    c, a = glow_pal[-2], 235
                elif t > 0.24:
                    c, a = glow_pal[-3], 185
                else:
                    c, a = glow_pal[1], 95
                set_px(diff, x, y, c)
                set_px(emis, x, y, c, a)
    return diff, emis


# =============================================================================
# 4. Organic Jagged X=0 Rift Seam Interlock System (Breaks Straight Midline!)
# =============================================================================

# Cubes that abut X=0 on their right (+X) or left (-X) edge, or straddle X=0 directly!
_RIFT_RIGHT_CUBES = {
    "skull_pyro_r", "snout_pyro_r", "jaw_r", "neck_r",
    "thorax_back_r", "abdomen_r", "pelvis_core_r",
    "tail_1_r", "tail_2_r",
}
_RIFT_LEFT_CUBES = {
    "skull_yin_l", "snout_yin_l", "jaw_l", "neck_l",
    "thorax_back_l", "abdomen_l", "pelvis_core_l",
    "tail_1_l", "tail_2_l",
}
_RIFT_STRADDLE_CUBES = {
    "tail_3_core", "tail_4_core",
}


def _rift_tooth_wave(y: int, phase_offset: int, wide: bool = False) -> int:
    """
    Deterministic stepped jagged lightning-tooth displacement across X=0.
    Positive -> Pyro (+X) bites into Yin (-X) left half;
    Negative -> Yin (-X) bites into Pyro (+X) right half!
    """
    if wide:
        pattern = (3, 5, 4, 2, 1, -1, -3, -5, -4, -2, 0, 2, 4, 5, 3, 0, -2, -4, -3, -1, 1, 3)
    else:
        pattern = (2, 3, 2, 1, 0, -1, -2, -3, -2, -1, 0, 1, 2, 3, 1, -1, -2, -1, 0, 2)
    return pattern[(y + phase_offset) % len(pattern)]


def _apply_jagged_rift_seam(
    diff: np.ndarray,
    emis: np.ndarray,
    cube: Cube,
    face: str,
) -> None:
    """
    Breaks the straight X=0 midline cut on head, snout, jaw, neck, chest/back, abdomen,
    pelvis, and tail_1..4 by weaving organic jagged pixel teeth where Pyro (+X) obsidian/magma
    and Yin (-X) cracked-ivory/Xuanmo-spirit physically interlock across X=0, framed by
    alternating molten-orange & spectral-cyan rift energy cracks!
    """
    if face not in ("north", "south", "up", "down"):
        return
    name = cube.name
    ph, pw = diff.shape[:2]
    if pw < 6 or ph < 4:
        return

    # Shared vertical/longitudinal phase offset per anatomical pair so left & right teeth LOCK 1:1!
    pair_key = name.replace("_pyro_r", "").replace("_yin_l", "").replace("_r", "").replace("_l", "")
    phase_off = _seed(pair_key + ":" + face) % 20
    is_head_part = any(k in name for k in ("skull", "snout", "jaw"))
    is_muzzle = ("snout" in name) or ("jaw" in name)
    is_back_plate = ("thorax_back" in name) and (face == "south")
    max_bite = 2 if is_head_part else (6 if is_back_plate else 4)

    # Extra armor-carapace dorsal framing on the broad back plate so back view feels armored, not bare!
    if is_back_plate and pw >= 14 and ph >= 18:
        if name == "thorax_back_r":
            # Outer-right dark obsidian back carapace overlapping charred muscle
            for y in range(2, ph - 2):
                for x in range(pw - 7, pw - 1):
                    c = CAT_DARK_STEEL[3 if (y % 6 == 1) else (0 if (y % 6 == 0) else 2)]
                    set_px(diff, x, y, c)
        elif name == "thorax_back_l":
            # Outer-left cracked ivory scapular bone plates overlapping Xuanmo back hide
            for y in range(3, ph - 4):
                if (y % 6) in (1, 2, 3):
                    for x in range(2, 7):
                        c = MING_IVORY_BONE[4 if (y % 6 == 1) else (3 if (y % 6 == 2) else 1)]
                        set_px(diff, x, y, c)

    def encroach_col_for_yin(y: int, dist: int) -> Tuple[int, int, int]:
        if is_head_part or "tail" in name:
            return tuple(int(v) for v in MING_IVORY_BONE[4 if dist == 0 else 3])
        if is_back_plate:
            return tuple(int(v) for v in (MING_IVORY_BONE[3] if (dist == 1 and y % 3 == 0) else MING_XUANMO_HIDE[2]))
        return tuple(int(v) for v in (MING_IVORY_BONE[3] if (y % 4 == 0) else MING_XUANMO_HIDE[2]))

    def encroach_col_for_pyro(y: int, dist: int) -> Tuple[int, int, int]:
        if is_head_part or "tail" in name:
            return tuple(int(v) for v in CAT_DARK_STEEL[3 if dist == 0 else 2])
        return tuple(int(v) for v in (CAT_DARK_STEEL[2] if (y % 3 != 0) else MING_CHARRED_HIDE[2]))

    def rift_spark_for_row(y: int, is_pyro_bite: bool) -> Tuple[Tuple[int, int, int], int]:
        # Keep muzzle/snout midline restrained (dark scorched crack + pinpoint ember) so the eyes stay #1 focal point!
        if is_muzzle:
            if y % 3 == 0:
                col = CAT_EMBER[3] if is_pyro_bite else MING_YIN_EMIS[3]
                return tuple(int(v) for v in col), 165
            return tuple(int(v) for v in (CAT_DARK_STEEL[0] if is_pyro_bite else MING_IVORY_BONE[0])), 0
        # Dramatic alternating molten orange & spectral cyan rift energy along chest/back/abdomen/tail!
        if is_pyro_bite:
            col = CAT_EMBER[5] if (y % 3 == 0) else CAT_EMBER[3]
            return tuple(int(v) for v in col), (240 if (y % 3 == 0) else 200)
        col = MING_YIN_EMIS[4] if (y % 3 == 1) else MING_YIN_EMIS[3]
        return tuple(int(v) for v in col), (240 if (y % 3 == 1) else 200)

    # Case A: Cube lies on RIGHT (+X) abutting X=0
    if name in _RIFT_RIGHT_CUBES:
        seam_at_right = face in ("north", "up", "down")
        for y in range(ph):
            w = _rift_tooth_wave(y, phase_off, wide=is_back_plate)
            if w < 0:
                depth = min(max_bite, abs(w))
                for d in range(depth):
                    x = (pw - 1 - d) if seam_at_right else d
                    if d == depth - 1:
                        c, a = rift_spark_for_row(y, is_pyro_bite=False)
                        set_px(diff, x, y, c)
                        set_px(emis, x, y, c, a)
                        sx = (x - 1) if seam_at_right else (x + 1)
                        if 0 <= sx < pw:
                            set_px(diff, sx, y, CAT_DARK_STEEL[0])
                    else:
                        set_px(diff, x, y, encroach_col_for_yin(y, d))
                        set_px(emis, x, y, (0, 0, 0), 0)
            else:
                x_edge = (pw - 1) if seam_at_right else 0
                if w >= 2 or (y % 2 == 0):
                    c, a = rift_spark_for_row(y, is_pyro_bite=True)
                    set_px(diff, x_edge, y, c)
                    set_px(emis, x_edge, y, c, a)
                    sx = (x_edge - 1) if seam_at_right else (x_edge + 1)
                    if 0 <= sx < pw:
                        set_px(diff, sx, y, CAT_DARK_STEEL[0])

    # Case B: Cube lies on LEFT (-X) abutting X=0
    elif name in _RIFT_LEFT_CUBES:
        seam_at_left = face in ("north", "up", "down")
        for y in range(ph):
            w = _rift_tooth_wave(y, phase_off, wide=is_back_plate)
            if w > 0:
                depth = min(max_bite, w)
                for d in range(depth):
                    x = d if seam_at_left else (pw - 1 - d)
                    if d == depth - 1:
                        c, a = rift_spark_for_row(y, is_pyro_bite=True)
                        set_px(diff, x, y, c)
                        set_px(emis, x, y, c, a)
                        sx = (x + 1) if seam_at_left else (x - 1)
                        if 0 <= sx < pw:
                            set_px(diff, sx, y, MING_IVORY_BONE[0] if is_head_part else MING_XUANMO_HIDE[0])
                    else:
                        set_px(diff, x, y, encroach_col_for_pyro(y, d))
                        set_px(emis, x, y, (0, 0, 0), 0)
            else:
                x_edge = 0 if seam_at_left else (pw - 1)
                if abs(w) >= 2 or (y % 2 == 1):
                    c, a = rift_spark_for_row(y, is_pyro_bite=False)
                    set_px(diff, x_edge, y, c)
                    set_px(emis, x_edge, y, c, a)
                    sx = (x_edge + 1) if seam_at_left else (x_edge - 1)
                    if 0 <= sx < pw:
                        set_px(diff, sx, y, MING_IVORY_BONE[0] if is_head_part else MING_XUANMO_HIDE[0])

    # Case C: Cube straddles X=0 directly (tail_3_core, tail_4_core) -> organic jagged split down center!
    elif name in _RIFT_STRADDLE_CUBES:
        mid = pw // 2
        pyro_on_left_px = face in ("north", "up", "down")
        for y in range(ph):
            w = max(-2, min(2, _rift_tooth_wave(y, phase_off)))
            split_x = max(1, min(pw - 2, mid + (w if pyro_on_left_px else -w)))
            for x in range(pw):
                on_pyro = (x < split_x) if pyro_on_left_px else (x > split_x)
                if x == split_x:
                    c, a = rift_spark_for_row(y, is_pyro_bite=(w >= 0))
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, a)
                elif on_pyro:
                    col = CAT_DARK_STEEL[2 if ((x + y) % 3 != 0) else 3]
                    set_px(diff, x, y, col)
                else:
                    col = MING_XUANMO_HIDE[2 if ((x + y) % 3 != 0) else 3]
                    set_px(diff, x, y, col)


# =============================================================================
# 5. Master Wave 3 Boss 2 Face Painter Factory
# =============================================================================

def make_mingyan_face_painter(
    model,
    baked_ao_path: Optional[str] = None,
    baked_key_path: Optional[str] = None,  # Retained for API compatibility; IGNORED per Wave 3 rule!
):
    """
    Returns a Cataclysm / Mowzie's Mobs 32px/block hand-crafted face painter.
    Note: baked_key_path is intentionally ignored so Minecraft's native face shading
    never fights baked directional lighting. baked_ao_path is used ONLY as a crisp
    discrete -1 stop crevice clamp in deep joint pockets.
    """
    ao_arr = None
    if baked_ao_path and os.path.exists(baked_ao_path):
        ao_arr = np.asarray(Image.open(baked_ao_path).convert("L"), dtype=np.uint8)

    s = model.tex_scale

    def painter(cube: Cube, face: str, pw: int, ph: int) -> Tuple[Image.Image, Image.Image]:
        rects = model.get_face_uv_rects(cube)
        u0, v0, _, _ = rects[face]
        ao_p = _sample_ao_raw(ao_arr, u0 * s, v0 * s, pw, ph)

        mat = cube.material
        st = cube.style
        lname = cube.name.lower()

        thin_part = (
            mat in ("talisman_ribbon", "ancient_bronze_jade", "rift_energy_fin", "demon_horn", "magma_claw", "pale_demon_bone")
            or any(k in lname for k in ("ribbon", "ring", "fin", "claw", "fang", "spine", "horn", "spike", "talisman"))
            or min(pw, ph) <= 4
        )
        emis = new_rgba(pw, ph, (0, 0, 0), 0)

        if mat == "obsidian_lava_plate":
            tl = st.get("trim_lip", "")
            trim_pal = CAT_ANTIQUE_GOLD if "gold" in tl else (CAT_AGED_BRONZE if "jade" in tl else None)
            trim_dir = "top" if tl.endswith("top") else ("bot" if tl.endswith("bot") else "")
            diff = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face,
                seams=st.get("seams", 0),
                rivets=(pw >= 10 and ph >= 10),
                diagonal_sheen=True,
                battle_nicks=(pw >= 12 and ph >= 12),
                trim_pal=trim_pal,
                trim_lip=trim_dir,
                seed_name=cube.name,
                thin_part=thin_part,
            )
            vein_faces = st.get("lava_veins", "")
            if vein_faces:
                allowed = ("north", "east", "up", "south") if vein_faces == "all" else tuple(vein_faces.split(","))
                if face in allowed:
                    _carve_pixel_lava_crack(diff, emis, pw, ph, cube.name)
            if st.get("inner_pyro_glow", False) and face in ("north", "west") and pw >= 4:
                gx = pw - 1 if face == "north" else 0
                for y in range(1, ph - 1):
                    c = CAT_EMBER[4] if (y % 2 == 0) else CAT_EMBER[3]
                    set_px(diff, gx, y, c)
                    set_px(emis, gx, y, c, 200)

        elif mat == "charred_flesh_r":
            diff = _paint_muscular_hide(
                pw, ph, MING_CHARRED_HIDE, ao_p,
                face=face, seams=st.get("seams", 1), seed_name=cube.name,
            )
            if st.get("lava_veins", "") and face in ("north", "east", "south"):
                _carve_pixel_lava_crack(diff, emis, pw, ph, cube.name)

        elif mat == "demon_gold":
            diff = paint_metallic_gold(
                pw, ph, CAT_ANTIQUE_GOLD, ao_p,
                face=face, verdigris=False, seed_name=cube.name,
            )

        elif mat == "demon_horn":
            diff, emis = _paint_demon_horn(
                pw, ph, ao_p,
                face=face, fractured_tip=bool(st.get("fractured_tip", False)), seed_name=cube.name,
            )

        elif mat == "magma_claw":
            diff, emis = _paint_magma_claw(
                pw, ph, ao_p, face=face, style=st, seed_name=cube.name,
            )

        elif mat == "xuanmo_flesh":
            diff = _paint_muscular_hide(
                pw, ph, MING_XUANMO_HIDE, ao_p,
                face=face, seams=st.get("seams", 1), seed_name=cube.name,
            )

        elif mat == "pale_demon_bone":
            diff, emis = _paint_cracked_ivory_bone(
                pw, ph, ao_p,
                face=face,
                seams=st.get("seams", 0),
                seed_name=cube.name,
                yin_tip=st.get("yin_tip", ""),
                glow_ratio=float(st.get("glow_ratio", 0.42)),
                inner_yin_glow=bool(st.get("inner_yin_glow", False)),
            )

        elif mat == "ancient_bronze_jade":
            diff, emis = _paint_ancient_bronze_ring(
                pw, ph, ao_p,
                face=face, ring_glow=bool(st.get("ring_glow", False)), seed_name=cube.name,
            )

        elif mat == "talisman_ribbon":
            diff, emis = _paint_talisman_ribbon(pw, ph, ao_p, face=face, style=st)

        elif mat == "beast_eye_pyro":
            diff, emis = _paint_beast_skull_half(
                pw, ph, ao_p, face=face, side="pyro", seed_name=cube.name,
            )

        elif mat == "beast_eye_yin":
            diff, emis = _paint_beast_skull_half(
                pw, ph, ao_p, face=face, side="yin", seed_name=cube.name,
            )

        elif mat == "yin_yang_core_pyro":
            diff, emis = _paint_yin_yang_core(pw, ph, face, side="pyro")

        elif mat == "yin_yang_core_yin":
            diff, emis = _paint_yin_yang_core(pw, ph, face, side="yin")

        elif mat == "yin_yang_orb":
            diff, emis = _paint_yin_yang_core(pw, ph, face, side="orb")

        elif mat == "rift_energy_fin":
            diff, emis = _paint_rift_energy_fin(
                pw, ph, ao_p, face=face, phase=st.get("phase", "yin"), seed_name=cube.name,
            )

        else:
            diff = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face, seed_name=cube.name, thin_part=thin_part,
            )

        # Apply organic jagged X=0 Rift Seam Interlock to break rigid straight midline split!
        _apply_jagged_rift_seam(diff, emis, cube, face)

        return Image.fromarray(diff, mode="RGBA"), Image.fromarray(emis, mode="RGBA")

    return painter
