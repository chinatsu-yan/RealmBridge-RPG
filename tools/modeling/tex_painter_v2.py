"""
tex_painter_v2.py — Clean 70/20/10 Smooth AO-Driven 32px/block Pixel-Art Texture Engine (v2.1).

v2.1 Refinement Highlights (Cataclysm / Mowzie's Mobs Fallen-Cathedral Standard):
  - ZERO random pixel noise / static grain! (100% deterministic, zero RNG.)
  - Deepened Fallen Obsidian Cold-Iron master palette: cold indigo-black crevices ->
    deep quenched obsidian blue-iron main planes -> restrained cool steel cyan-grey lit facets,
    maximizing 3-tier contrast with Antique Cathedral Gold (20%) & Focused Black-Flame Embers (10%).
  - Anti-Posterization Per-Face AO + Keylight Compositing:
      * NO global atlas blur (eliminates cross-island dark bleed into thin parts!).
      * Edge-replicated per-face multi-pass smoothing + soft-curve AO/Key tone mapping.
      * 16-step smooth hue-shifted ramp LUTs + ultra-restrained 2x2 ordered micro-dither
        (amplitude <= 0.20 step) + crisp 1px hand-painted forged bevel catchlights.
      * Automatic thin-part AO floor protection (feathers, cape, crown thorns, halo, filigree).
  - Upgraded Back Cloak & Front War-Tabard: rich deep sanctuary crimson velvet pleats,
    weathered Gothic cathedral cross & fold-shaded antique-gold meander border embroidery,
    organic soot carbonization front, pinpoint glowing edge embers, and world-space aligned
    tattered cutouts (alpha=0 on tattered down face + height-matched side edges).
  - Naturalized 26 Ashen Seraph Feathers: razor-tapered silhouette with side/down cutout fix
    (eliminating detached floating edge slivers!), sculpted diagonal feather barbs, and 5-stage
    sharp V-tongued black-flame gradient:
    deep charred quill -> dark-violet scorched fringe -> dark-crimson ember -> blazing orange
    flame tongue -> razor-thin white-hot quill core.
  - Restrained Gothic Armor Relief (fluting, rivets, asymmetric battle nicks) & Seamless
    Greatsword Molten Fuller + Holy Flame Rune Pillar Inner Brazier Warm Ember Reflection.
"""

from __future__ import annotations

import math
import os
from typing import Optional, Tuple

import numpy as np
from PIL import Image

from mc_model_kit import Cube


# =============================================================================
# Curated Hue-Shifted Anchor Ramps & Smooth 16-Step LUT Builder (ZERO muddy greys!)
# =============================================================================

def _build_smooth_lut(anchors: np.ndarray, n_steps: int = 16) -> np.ndarray:
    """Piecewise-linear hue-shifted ramp interpolation into crisp discrete pixel-art LUT."""
    a = np.asarray(anchors, dtype=np.float32)
    src_t = np.linspace(0.0, 1.0, len(a), dtype=np.float32)
    dst_t = np.linspace(0.0, 1.0, n_steps, dtype=np.float32)
    out = np.zeros((n_steps, 3), dtype=np.uint8)
    for ch in range(3):
        out[:, ch] = np.clip(np.round(np.interp(dst_t, src_t, a[:, ch])), 0, 255).astype(np.uint8)
    return out


# 70% Primary Armor — Deep Fallen Blackened Obsidian Cold-Iron (cool blue-indigo shadow depth!)
OBSIDIAN_STEEL_ANCHORS = np.array([
    [9, 10, 19],     # 0.00 deep cold indigo-black crevice shadow
    [15, 17, 30],    # 0.20 shadowed abyssal cathedral iron
    [23, 27, 45],    # 0.40 deep quenched obsidian blue-iron
    [33, 39, 61],    # 0.60 primary blackened obsidian-steel plane
    [46, 55, 80],    # 0.80 lit forged dark cold-steel plane
    [64, 76, 105],   # 1.00 restrained cool steel cyan-grey high facet
], dtype=np.float32)
OBSIDIAN_STEEL_LUT = _build_smooth_lut(OBSIDIAN_STEEL_ANCHORS, 16)
OBSIDIAN_STEEL = OBSIDIAN_STEEL_ANCHORS.astype(np.uint8)  # 6-stop compat alias
OBSIDIAN_CREVICE = (9, 10, 19)
OBSIDIAN_BEVEL_HI = (84, 99, 134)       # Crisp 1px forged bevel catchlight (edges ONLY!)
OBSIDIAN_BEVEL_GLINT = (108, 126, 162)  # Pinpoint 1px corner specular accent

# Recessed Under-Armor, Joints & Waist Fluting
DARK_UNDER_ANCHORS = np.array([
    [7, 8, 15],      # deep indigo void
    [12, 14, 24],    # blackened chain/under-plate
    [18, 21, 35],    # main dark under-armor
    [26, 31, 48],    # lit under-steel
    [37, 44, 65],    # subtle edge lift
], dtype=np.float32)
DARK_UNDER_LUT = _build_smooth_lut(DARK_UNDER_ANCHORS, 14)
DARK_UNDER = DARK_UNDER_ANCHORS.astype(np.uint8)

# 20% Restrained Tarnished Antique Cathedral Gold
ANTIQUE_GOLD_ANCHORS = np.array([
    [48, 30, 12],    # 0.00 deep antique bronze crevice
    [88, 58, 20],    # 0.25 shadowed tarnished gold
    [142, 100, 36],  # 0.55 cathedral antique gold mid
    [194, 148, 60],  # 0.82 honed bright gold edge
    [236, 204, 118], # 1.00 warm gold catchlight
], dtype=np.float32)
ANTIQUE_GOLD_LUT = _build_smooth_lut(ANTIQUE_GOLD_ANCHORS, 14)
ANTIQUE_GOLD = ANTIQUE_GOLD_ANCHORS.astype(np.uint8)

# Deep Sanctuary Crimson Velvet (Cool wine-indigo folds -> rich blood-crimson crests, ZERO muddy brown!)
CRIMSON_VELVET_ANCHORS = np.array([
    [13, 6, 12],     # 0.00 deep wine-indigo shadow valley
    [30, 9, 18],     # 0.22 deep sanctuary burgundy shadow
    [52, 14, 25],    # 0.45 rich shadowed crimson velvet
    [76, 20, 32],    # 0.68 deep cathedral crimson mid
    [102, 28, 40],   # 0.88 lit velvet fold crest
    [126, 40, 50],   # 1.00 narrow crimson catchlight
], dtype=np.float32)
CRIMSON_VELVET_LUT = _build_smooth_lut(CRIMSON_VELVET_ANCHORS, 16)
CRIMSON_VELVET = CRIMSON_VELVET_ANCHORS.astype(np.uint8)

# Charred Soot / Obsidian Feathers / Carbonized Cloak Hem / Horns
CHARRED_ASH_ANCHORS = np.array([
    [9, 8, 15],      # deep soot-obsidian black
    [15, 14, 24],    # charred feather dark
    [23, 21, 35],    # ashen slate-violet mid
    [35, 33, 50],    # subtle cool feather sheen
], dtype=np.float32)
CHARRED_ASH_LUT = _build_smooth_lut(CHARRED_ASH_ANCHORS, 12)
CHARRED_ASH = CHARRED_ASH_ANCHORS.astype(np.uint8)

# Dark Leather (Sword Hilt Wrap & Shield Straps)
LEATHER_CLEAN_ANCHORS = np.array([
    [18, 12, 12],
    [32, 21, 18],
    [49, 33, 26],
    [68, 47, 36],
], dtype=np.float32)
LEATHER_CLEAN_LUT = _build_smooth_lut(LEATHER_CLEAN_ANCHORS, 12)
LEATHER_CLEAN = LEATHER_CLEAN_ANCHORS.astype(np.uint8)

# Holy Flame Rune Pillar — Harmonized Deep Cathedral Obsidian-Basalt
BASALT_CLEAN_ANCHORS = np.array([
    [11, 12, 20],    # deep carved basalt shadow
    [19, 21, 33],    # shadowed gothic basalt
    [29, 33, 49],    # primary dark basalt masonry
    [42, 48, 68],    # lit carved stone
    [58, 66, 90],    # crisp masonry bevel
], dtype=np.float32)
BASALT_CLEAN_LUT = _build_smooth_lut(BASALT_CLEAN_ANCHORS, 16)
BASALT_CLEAN = BASALT_CLEAN_ANCHORS.astype(np.uint8)

# 10% High-Purity Focused Black-Flame & Molten Core Palette (7 Curated Stops)
EMBER = [
    (36, 10, 50),    # 0 deep abyssal black-flame violet scorched fringe
    (72, 14, 62),    # 1 dark violet-crimson ignition border
    (138, 22, 14),   # 2 deep dark-red smoldering ember
    (206, 56, 14),   # 3 intense ember red-orange
    (252, 124, 22),  # 4 blazing molten orange flame tongue
    (255, 200, 74),  # 5 solar molten gold
    (255, 246, 212), # 6 pinpoint white-hot core filament
]

# Ultra-restrained 2x2 ordered Bayer matrix (amplitude ~0.18 step -> invisible as grain, breaks flat contour stairs)
_BAYER2 = np.array([[-0.375, 0.125], [0.375, -0.125]], dtype=np.float32)


# =============================================================================
# Core Pixel & Color Helpers (Zero Randomness!)
# =============================================================================

def _make_rgba(pw: int, ph: int, col=(0, 0, 0), alpha: int = 255) -> np.ndarray:
    arr = np.zeros((ph, pw, 4), dtype=np.uint8)
    arr[..., 0] = col[0]
    arr[..., 1] = col[1]
    arr[..., 2] = col[2]
    arr[..., 3] = alpha
    return arr


def _set_px(arr: np.ndarray, x: int, y: int, col, alpha: int = 255) -> None:
    ph, pw = arr.shape[:2]
    if 0 <= x < pw and 0 <= y < ph:
        arr[y, x, 0] = col[0]
        arr[y, x, 1] = col[1]
        arr[y, x, 2] = col[2]
        arr[y, x, 3] = alpha


def _blend_px(arr: np.ndarray, x: int, y: int, col, t: float, alpha: Optional[int] = None) -> None:
    ph, pw = arr.shape[:2]
    if 0 <= x < pw and 0 <= y < ph and t > 0.0:
        tt = min(1.0, max(0.0, t))
        cur = arr[y, x, :3].astype(np.float32)
        dst = np.array(col, dtype=np.float32)
        arr[y, x, :3] = np.clip(np.round(cur * (1.0 - tt) + dst * tt), 0, 255).astype(np.uint8)
        if alpha is not None:
            arr[y, x, 3] = max(int(arr[y, x, 3]), int(alpha))


def _shift_px_tone(arr: np.ndarray, x: int, y: int, delta_rgb: Tuple[int, int, int]) -> None:
    """Subtle deterministic tonal shift for recessed armor grooves/rivets/scratches."""
    ph, pw = arr.shape[:2]
    if 0 <= x < pw and 0 <= y < ph and arr[y, x, 3] > 0:
        for ch in range(3):
            v = int(arr[y, x, ch]) + delta_rgb[ch]
            arr[y, x, ch] = 0 if v < 0 else (255 if v > 255 else v)


def _fill_rect(arr: np.ndarray, x0: int, y0: int, x1: int, y1: int, col, alpha: int = 255) -> None:
    ph, pw = arr.shape[:2]
    x0, x1 = max(0, min(pw, x0)), max(0, min(pw, x1))
    y0, y1 = max(0, min(ph, y0)), max(0, min(ph, y1))
    if x1 > x0 and y1 > y0:
        arr[y0:y1, x0:x1, :3] = col
        arr[y0:y1, x0:x1, 3] = alpha


# =============================================================================
# Anti-Posterization & Thin-Part-Safe Per-Face Bake Sampling & Shading
# =============================================================================

def _smooth_patch_edge_safe(patch: np.ndarray, passes: int) -> np.ndarray:
    """
    Separable [1, 2, 1]/4 blur strictly INSIDE a single UV face using edge replication.
    Eliminates Cycles Monte Carlo speckle & harsh AO cliff edges with ZERO cross-island bleed!
    """
    out = patch.astype(np.float32, copy=True)
    ph, pw = out.shape
    for _ in range(passes):
        if pw >= 3:
            p = np.pad(out, ((0, 0), (1, 1)), mode="edge")
            out = 0.25 * p[:, :-2] + 0.50 * p[:, 1:-1] + 0.25 * p[:, 2:]
        if ph >= 3:
            p = np.pad(out, ((1, 1), (0, 0)), mode="edge")
            out = 0.25 * p[:-2, :] + 0.50 * p[1:-1, :] + 0.25 * p[2:, :]
    return out


def _sample_bake_patch(
    bake_arr: Optional[np.ndarray],
    px_x: int,
    px_y: int,
    pw: int,
    ph: int,
    default_val: float,
    thin_protect: bool = False,
    is_ao: bool = True,
) -> np.ndarray:
    """
    Boundary-safe per-face AO/Key patch extractor:
      - NEVER blurs across UV island gaps!
      - Protects thin parts (feathers, cape, crown thorns, halo, <=4px faces) against dark-edge erosion.
      - Smooths broad armor planes internally to eradicate AO stair-step posterization.
    """
    if bake_arr is None:
        return np.full((ph, pw), default_val, dtype=np.float32)

    h, w = bake_arr.shape[:2]
    x0 = max(0, min(w - 1, px_x))
    y0 = max(0, min(h - 1, px_y))
    x1 = max(x0 + 1, min(w, px_x + pw))
    y1 = max(y0 + 1, min(h, px_y + ph))
    sub = bake_arr[y0:y1, x0:x1]
    if sub.ndim == 3:
        sub = sub[..., :3].mean(axis=2)
    sub_f = sub.astype(np.float32) / 255.0

    if sub_f.shape != (ph, pw):
        out = np.full((ph, pw), default_val, dtype=np.float32)
        out[: sub_f.shape[0], : sub_f.shape[1]] = sub_f
        sub_f = out

    # Auto-protect ultra-thin faces (<= 4px in either dimension) as well as explicit thin parts
    protect = thin_protect or (min(pw, ph) <= 4)
    if protect and sub_f.size > 0:
        ref_hi = float(np.percentile(sub_f, 75))
        if ref_hi > 0.25:
            # Lift anomalous crushed UV-margin black pixels without flattening real shading
            floor_val = max(0.44 if is_ao else 0.36, 0.56 * ref_hi)
            crushed = sub_f < (0.38 * ref_hi)
            if np.any(crushed):
                sub_f = np.where(crushed, np.maximum(sub_f, floor_val), sub_f)
        else:
            # Entire thin face was occluded at a seam: lift gently to safe baseline
            sub_f = np.maximum(sub_f, 0.48 if is_ao else 0.42)

    # Edge-safe internal smoothing: stronger on broad armor plates, gentle on small faces
    min_dim = min(pw, ph)
    if min_dim >= 10:
        passes = 3
    elif min_dim >= 5:
        passes = 2
    elif min_dim >= 3:
        passes = 1
    else:
        passes = 0

    if passes > 0:
        sub_f = _smooth_patch_edge_safe(sub_f, passes=passes)

    return np.clip(sub_f, 0.0, 1.0)


def _sample_ramp_smooth(val_01: np.ndarray, lut: np.ndarray, micro_dither: bool = True) -> np.ndarray:
    """
    Smooth 12..16-step hue-shifted ramp sampling with ultra-restrained deterministic
    2x2 ordered micro-dither (0.50 step bias max) — ZERO random noise, ZERO hard stair bands!
    """
    n_stops = len(lut)
    v = np.clip(val_01, 0.0, 1.0)
    if micro_dither and v.ndim == 2 and v.shape[0] >= 4 and v.shape[1] >= 4:
        ph, pw = v.shape
        yy = np.arange(ph)[:, None] & 1
        xx = np.arange(pw)[None, :] & 1
        dither = _BAYER2[yy, xx] * (0.55 / max(1.0, float(n_stops - 1)))
        v = np.clip(v + dither, 0.0, 1.0)
    idx = np.clip(np.round(v * (n_stops - 1)).astype(np.int32), 0, n_stops - 1)
    return lut[idx]


def _sample_scalar_lut(val_01: float, lut: np.ndarray) -> Tuple[int, int, int]:
    n_stops = len(lut)
    idx = int(max(0, min(n_stops - 1, round(max(0.0, min(1.0, val_01)) * (n_stops - 1)))))
    c = lut[idx]
    return (int(c[0]), int(c[1]), int(c[2]))


def _compute_smooth_lum(
    ao_patch: np.ndarray,
    key_patch: np.ndarray,
    ph: int,
    face: str,
    ao_strength: float = 0.74,
    key_weight: float = 0.36,
) -> np.ndarray:
    """
    Soft-curve AO + directional Keylight composition:
    Preserves deep velvety crevice occlusion while preventing abrupt mid-plate posterization cliffs.
    """
    ys = np.linspace(1.0, 0.0, max(1, ph), dtype=np.float32)[:, None]
    face_bias = {
        "up": 0.14,
        "north": 0.05,
        "east": 0.03,
        "west": -0.02,
        "south": -0.04,
        "down": -0.16,
    }.get(face, 0.0)

    ao_soft = (1.0 - ao_strength) + ao_strength * np.power(np.clip(ao_patch, 0.0, 1.0), 0.72)
    key_soft = np.power(np.clip(key_patch, 0.0, 1.0), 0.86)
    lum = ao_soft * (0.31 + key_weight * key_soft + 0.13 * ys + face_bias)
    return np.clip(lum, 0.02, 0.96)


def _clean_plate_shading(
    pw: int,
    ph: int,
    face: str,
    lut: np.ndarray,
    ao_patch: np.ndarray,
    key_patch: np.ndarray,
    top_bevel: bool = True,
    seam_lines: int = 0,
    gold_lip: str = "",  # "", "top", "bot", "edge_l", "edge_r"
    thin_protect: bool = False,
    bevel_hi: Optional[Tuple[int, int, int]] = None,
    bevel_glint: Optional[Tuple[int, int, int]] = None,
    crevice_col: Optional[Tuple[int, int, int]] = None,
    ao_strength: float = 0.74,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Smooth painterly obsidian/gold/stone plane driven by per-face edge-safe Cycles AO + Keylight
    + crisp 1px hand-forged bevel highlights. Zero random noise, zero posterization stair-bands!
    """
    diff = _make_rgba(pw, ph, (0, 0, 0), 255)
    emis = _make_rgba(pw, ph, (0, 0, 0), 0)

    lum = _compute_smooth_lum(ao_patch, key_patch, ph, face, ao_strength=ao_strength)
    diff[..., :3] = _sample_ramp_smooth(lum, lut, micro_dither=True)

    hi_col = bevel_hi if bevel_hi is not None else tuple(int(v) for v in lut[-1])
    glint_col = bevel_glint if bevel_glint is not None else hi_col
    dark_col = crevice_col if crevice_col is not None else tuple(int(v) for v in lut[0])
    seam_lit = tuple(int(v) for v in lut[min(len(lut) - 1, int(len(lut) * 0.68))])

    # Subtle architectural armor panel grooves (clean 1px shadow + lit lip, never noisy)
    if seam_lines > 0 and ph >= 8:
        step = max(4, ph // (seam_lines + 1))
        for sy in range(step, ph - 2, step):
            diff[sy, :, :3] = dark_col
            if sy + 1 < ph:
                # Subtle catchlight lip modulated by AO so occluded grooves stay dark
                lit_mask = ao_patch[sy + 1, :] > 0.35
                diff[sy + 1, lit_mask, :3] = seam_lit

    # Crisp 1px hand-painted forged metallic bevel on exposed upper rim (NEVER erodes thin parts!)
    is_thin = thin_protect or (min(pw, ph) <= 4)
    if top_bevel and pw >= 3 and ph >= 3:
        top_mask = ao_patch[0, :] > (0.36 if is_thin else 0.44)
        diff[0, top_mask, :3] = hi_col
        # Pinpoint corner specular glint on wide exposed armor plates
        if pw >= 6 and ph >= 6:
            if top_mask[0]:
                _set_px(diff, 0, 0, glint_col)
            if top_mask[pw - 1]:
                _set_px(diff, pw - 1, 0, glint_col)
        # Subtle 1px lit chamfer highlight on upper vertical outer rim of broad front plates
        if not is_thin and face in ("north", "south") and pw >= 10 and ph >= 12:
            chamf_h = max(3, int(ph * 0.52))
            for y in range(1, chamf_h):
                fade = 1.0 - (y / float(chamf_h))
                if ao_patch[y, 0] > 0.52:
                    _blend_px(diff, 0, y, hi_col, 0.42 * fade)
                if ao_patch[y, pw - 1] > 0.52:
                    _blend_px(diff, pw - 1, y, hi_col, 0.42 * fade)
        # Soft underside crevice ONLY on thicker armor plates (prevents dark eating on thin trims!)
        if not is_thin and ph >= 6:
            for x in range(pw):
                _blend_px(diff, x, ph - 1, dark_col, 0.65)

    # Restrained antique-gold lip accent ONLY on explicitly tagged trim pieces
    if gold_lip == "top" and ph >= 3:
        diff[0, :, :3] = ANTIQUE_GOLD[3]
        if ph >= 4:
            diff[1, :, :3] = ANTIQUE_GOLD[1]
    elif gold_lip == "bot" and ph >= 3:
        diff[ph - 1, :, :3] = ANTIQUE_GOLD[1]
        diff[ph - 2, :, :3] = ANTIQUE_GOLD[3]
    elif gold_lip == "edge_l" and pw >= 3:
        diff[:, 0, :3] = ANTIQUE_GOLD[3]
    elif gold_lip == "edge_r" and pw >= 3:
        diff[:, pw - 1, :3] = ANTIQUE_GOLD[3]

    return diff, emis


# =============================================================================
# Restrained Gothic Armor Detailing (70% Clean Planes + Subtle Forged Relief!)
# =============================================================================

def _draw_rivet(diff: np.ndarray, x: int, y: int) -> None:
    """Crisp 1px recessed forged-iron rivet with subtle upper catchlight."""
    _shift_px_tone(diff, x, y, (-11, -12, -16))
    _shift_px_tone(diff, x, y - 1, (+10, +12, +16))


def _draw_battle_nick(diff: np.ndarray, x0: int, y0: int, dx_step: int, length: int) -> None:
    """Single restrained fine forged battle-scar scratch (dark nick + thin honed catchlight)."""
    for i in range(length):
        px = x0 + i * dx_step
        py = y0 + i
        _shift_px_tone(diff, px, py, (-13, -14, -18))
        _shift_px_tone(diff, px + dx_step, py, (+14, +17, +22))


def _apply_gothic_armor_detail(
    diff: np.ndarray,
    emis: np.ndarray,
    ao_p: np.ndarray,
    cube_name: str,
    face: str,
    style: dict,
) -> None:
    """
    Adds ultra-restrained tonal Gothic fluting grooves, forged rivets, and subtle battle nicks
    onto major cold-iron armor plates without cluttering the clean 70% dark obsidian silhouette.
    Supports explicit style["part_role"] from build_boss_alkas_v2.py plus name-based fallback.
    """
    ph, pw = diff.shape[:2]
    name = cube_name.lower()
    role = style.get("part_role", "")
    if not role:
        if "pectoral" in name:
            role = "cuirass"
        elif "reliquary" in name or "sternum_frame" in name or "chest_frame" in name:
            role = "reliquary_frame"
        elif "vambrace" in name or "forearm" in name:
            role = "vambrace"
        elif "couter" in name or "elbow" in name:
            role = "couter"
        elif "gauntlet" in name or "hand" in name or "knuckle" in name:
            role = "gauntlet"
        elif "pauldron_t2" in name:
            role = "pauldron"

    # 1) Sculpted V-beveled Cuirass Pectoral Plates & Stepped Gothic Rib Plackarts
    if role == "cuirass":
        if "pectoral" in name and face == "north" and pw >= 10 and ph >= 14:
            is_right = "right" in name
            # In Box-UV 'north', x=0 is +X (outer edge of right pectoral, inner edge of left pectoral)
            outer_x = 0 if is_right else (pw - 1)
            inward_dir = 1 if is_right else -1

            # Restrained recessed vertical Gothic perimeter groove inset 2px from outer shoulder rim
            # (harmonizes cleanly with horizontal plate seams without visual cross-clutter!)
            gx = outer_x + inward_dir * 2
            for y in range(2, ph - 3):
                if ao_p[y, gx] > 0.28:
                    _shift_px_tone(diff, gx, y, (-10, -11, -15))
                    _shift_px_tone(diff, gx + inward_dir, y, (+9, +11, +15))

            # 3 discreet forged-iron rivets tucked cleanly inside plate panel corners
            rx_out = outer_x + inward_dir * 3
            _draw_rivet(diff, rx_out, 2)
            _draw_rivet(diff, rx_out, ph - 4)
            _draw_rivet(diff, outer_x + inward_dir * (pw - 3), 2)

            # Crisp 1px honed bevel highlight along the inner sternum-framing vertical edge
            inner_x = (pw - 1) if is_right else 0
            for y in range(1, ph - 2):
                if ao_p[y, inner_x] > 0.34:
                    _blend_px(diff, inner_x, y, OBSIDIAN_BEVEL_HI, 0.58)

            # Single asymmetric fine diagonal battle scar on right pectoral lower-mid panel
            if is_right and pw >= 12 and ph >= 18:
                _draw_battle_nick(diff, 4, int(ph * 0.72), 1, 4)
        elif "plackart" in name and face == "north" and pw >= 6 and ph >= 3:
            # Stepped Gothic rib lame: crisp 1px honed upper ridge & dark recessed underside
            for x in range(pw):
                if ao_p[0, x] > 0.30:
                    _blend_px(diff, x, 0, OBSIDIAN_BEVEL_HI, 0.62)
            _draw_rivet(diff, 1, 1)
            _draw_rivet(diff, pw - 2, 1)

    # 2) Gothic Reliquary Shrine Frame bordering the glowing sternum fissure
    elif role == "reliquary_frame" and pw >= 2 and ph >= 2:
        is_sternum_rail = ("reliquary_rail" in name) or ("reliquary_bar" in name)
        if face == "north":
            # Crisp dark forged steel bevel framing the reliquary silhouette
            for y in range(ph):
                if ao_p[y, 0] > 0.28:
                    _blend_px(diff, 0, y, OBSIDIAN_BEVEL_HI, 0.48)
                if ao_p[y, pw - 1] > 0.28:
                    _blend_px(diff, pw - 1, y, OBSIDIAN_BEVEL_HI, 0.48)
            # Soft warm hearth bounce strictly on the vertical rails kissing the sternum fissure
            if "reliquary_rail" in name:
                inner_x = (pw - 1) if name.endswith("_r") else 0
                for y in range(1, ph - 1):
                    _blend_px(diff, inner_x, y, EMBER[3], 0.26)
                    _set_px(emis, inner_x, y, EMBER[2], 48)
            elif "reliquary_bar_upper" in name and ph >= 2:
                for x in range(pw):
                    _blend_px(diff, x, ph - 1, EMBER[3], 0.24)
            elif "reliquary_bar_lower" in name and ph >= 2:
                for x in range(pw):
                    _blend_px(diff, x, 0, EMBER[3], 0.24)
        elif is_sternum_rail and (
            (name.endswith("_r") and face == "west")
            or (name.endswith("_l") and face == "east")
        ):
            # Inner rail wall directly facing the sternum ember fissure catches warm hearth glow
            for y in range(1, ph - 1):
                for x in range(pw):
                    _blend_px(diff, x, y, EMBER[3], 0.30)
                    _set_px(emis, x, y, EMBER[2], 52)

    # 3) Forearm Vambraces — Vertical Gothic Fluting, Outer Blade Flange & Forged Rivets
    elif role == "vambrace" and face in ("north", "south", "east", "west"):
        if "flange" in name and ph >= 8:
            # Sleek vertical Gothic forearm fin: honed outer blade highlight!
            for y in range(1, ph - 1):
                if face in ("north", "south"):
                    _blend_px(diff, 0 if name.startswith("r_") else (pw - 1), y, OBSIDIAN_BEVEL_HI, 0.65)
                elif ao_p[y, 0] > 0.30:
                    _blend_px(diff, 0, y, OBSIDIAN_BEVEL_HI, 0.50)
        elif pw >= 6 and ph >= 8:
            cx = pw // 2
            # Clean vertical Gothic center-ridge flute
            for y in range(2, ph - 2):
                if ao_p[y, cx] > 0.25:
                    _shift_px_tone(diff, cx, y, (-11, -12, -16))
                    if cx + 1 < pw:
                        _shift_px_tone(diff, cx + 1, y, (+12, +14, +19))
            _draw_rivet(diff, 1, 2)
            _draw_rivet(diff, pw - 2, 2)
            if ph >= 14:
                cuff_y = ph - 4
                for x in range(pw):
                    _shift_px_tone(diff, x, cuff_y, (-12, -13, -17))
            # Single subtle parry scratch on right upper vambrace front face only
            if name.startswith("r_") and ("upper" in name or name == "r_vambrace") and face == "north" and pw >= 8:
                _draw_battle_nick(diff, 2, max(2, int(ph * 0.40)), 1, 3)

    # 4) Pointed Gothic Elbow Guard (Couter) — Razor Central Forged Keel
    elif role == "couter" and face in ("north", "south", "east", "west") and pw >= 4 and ph >= 4:
        cx = pw // 2
        for y in range(1, ph - 1):
            if ao_p[y, cx] > 0.30:
                _blend_px(diff, cx, y, OBSIDIAN_BEVEL_HI, 0.58)
            if cx - 1 >= 0:
                _shift_px_tone(diff, cx - 1, y, (-9, -10, -13))
        if ph >= 6:
            _draw_rivet(diff, 1, ph - 2)
            _draw_rivet(diff, pw - 2, ph - 2)

    # 5) Articulated Armored Gauntlet / Knuckle Plates
    elif role == "gauntlet" and pw >= 4 and ph >= 4:
        if face in ("north", "south", "east", "west"):
            for ry in range(2, ph - 1, 3):
                for x in range(pw):
                    _shift_px_tone(diff, x, ry, (-12, -13, -17))
                    if ry - 1 >= 0:
                        _blend_px(diff, x, ry - 1, OBSIDIAN_BEVEL_HI, 0.35)

    # 6) Main Pauldron Shell — Subtle Lower Border Flute & Twin Rivets
    elif role == "pauldron" and face in ("north", "south", "up") and pw >= 8 and ph >= 6:
        gy = ph - 3
        for x in range(1, pw - 1):
            if ao_p[gy, x] > 0.30:
                _shift_px_tone(diff, x, gy, (-11, -12, -15))
                if gy - 1 >= 1:
                    _shift_px_tone(diff, x, gy - 1, (+9, +11, +14))
        _draw_rivet(diff, 2, 2)
        _draw_rivet(diff, pw - 3, 2)


# =============================================================================
# Holy Flame Rune Pillar v2 — Inner Brazier Warm Orange Ember Reflection
# =============================================================================

def _apply_brazier_ember_bounce(
    diff: np.ndarray,
    emis: np.ndarray,
    cube_name: str,
    face: str,
) -> None:
    """
    Adds soft, painterly warm-orange ember reflection onto the inner brazier bowl ledge
    and crystal-facing inner faces/edges of the 4 Gothic brazier prongs so the Rune Pillar
    harmonizes seamlessly with deepened obsidian Alkas v2.1.
    """
    ph, pw = diff.shape[:2]
    name = cube_name.lower()

    # 1) Capital Bowl inner brazier ledge surrounding brazier_embers
    if name == "capital_bowl":
        if face == "up" and pw >= 12 and ph >= 12:
            # brazier_embers covers inner 9u x 9u centered in 13u x 13u (4px outer ledge at 2x scale)
            cx = (pw - 1) * 0.5
            cy = (ph - 1) * 0.5
            inner_half_x = pw * (9.0 / 26.0)  # ~9px half-width of ember core
            inner_half_y = ph * (9.0 / 26.0)
            for y in range(ph):
                for x in range(pw):
                    # Keep the outermost 1px outer brazier rim crisp dark iron/gold (light trapped inside!)
                    if x == 0 or x == pw - 1 or y == 0 or y == ph - 1:
                        continue
                    # Chebyshev distance outward from the hot brazier ember footprint
                    d_out = max(abs(x - cx) - inner_half_x, abs(y - cy) - inner_half_y)
                    if d_out <= 3.5:
                        glow = max(0.0, 1.0 - max(0.0, d_out) / 3.8)
                        warm_col = EMBER[4] if glow > 0.55 else EMBER[3]
                        _blend_px(diff, x, y, warm_col, 0.56 * glow)
                        e_alp = int(round(112 * (glow ** 1.35)))
                        if e_alp >= 18:
                            _set_px(emis, x, y, warm_col, e_alp)
        elif face in ("north", "south", "east", "west") and ph >= 3:
            # Soft warm firelight kiss along the upper outer lip
            for x in range(pw):
                _blend_px(diff, x, 0, EMBER[4], 0.22)
        return

    # 2) 4 Curved Gothic Brazier Prongs cradling the levitating Holy Flame Crystal
    if not name.startswith("prong_"):
        return

    # Exact inward crystal-facing face & side inner-edge coordinates (verified vs mc_model_kit.py!)
    inward_face_map = {
        "prong_n": "south",
        "prong_s": "north",
        "prong_e": "west",
        "prong_w": "east",
    }
    side_inner_x_map = {
        # For each prong prefix, maps side face -> inner x index (0 or pw-1) facing the crystal
        "prong_n": {"east": 0, "west": pw - 1},
        "prong_s": {"east": pw - 1, "west": 0},
        "prong_e": {"north": pw - 1, "south": 0},
        "prong_w": {"north": 0, "south": pw - 1},
    }

    prefix = name[:7]  # prong_n / prong_s / prong_e / prong_w
    if prefix not in inward_face_map:
        return
    is_tip = "tip" in name
    inward_face = inward_face_map[prefix]

    if face == inward_face:
        # Full inner brazier wall facing crystal & embers: smooth warm orange reflection!
        for y in range(ph):
            ty = y / max(1.0, ph - 1.0)  # 0=top, 1=bottom (closest to brazier bed)
            if is_tip:
                # Tip curves around upper crystal: strongest warm bounce along lower 70%
                v_glow = 0.28 + 0.52 * (ty ** 0.85)
            else:
                # Lower iron claw: intense warm hearth bounce at base + crystal glow mid-height
                base_glow = math.exp(-((1.0 - ty) * 2.4) ** 2) * 0.78
                cryst_glow = math.exp(-((ty - 0.25) * 2.6) ** 2) * 0.45
                v_glow = min(0.88, max(0.24, base_glow + cryst_glow))
            for x in range(pw):
                # Slightly softer at outer edges for natural curved cylindrical falloff
                nx = abs((x - (pw - 1) * 0.5) / max(1.0, pw * 0.5))
                g = v_glow * (1.0 - 0.28 * (nx ** 2))
                w_col = EMBER[4] if g > 0.52 else EMBER[3]
                _blend_px(diff, x, y, w_col, 0.52 * g)
                e_alp = int(round(108 * (g ** 1.3)))
                if e_alp >= 18:
                    _set_px(emis, x, y, w_col, e_alp)
    elif face in side_inner_x_map[prefix]:
        # Delicate 1..2px warm ember rimlight wrapping ONLY around the inner crystal-facing edge!
        ix = side_inner_x_map[prefix][face]
        step_dir = 1 if ix == 0 else -1
        for y in range(ph):
            ty = y / max(1.0, ph - 1.0)
            g = (0.30 + 0.45 * ty) * (0.75 if is_tip else 1.0)
            _blend_px(diff, ix, y, EMBER[4], 0.46 * g)
            e_alp = int(round(78 * g))
            if e_alp >= 16:
                _set_px(emis, ix, y, EMBER[3], e_alp)
            ix2 = ix + step_dir
            if 0 <= ix2 < pw:
                _blend_px(diff, ix2, y, EMBER[3], 0.20 * g)


# =============================================================================
# Specialized Hero Material Painters (v2.1)
# =============================================================================

def _paint_armet_face(pw: int, ph: int, face: str, ao_p: np.ndarray, key_p: np.ndarray) -> Tuple[np.ndarray, np.ndarray]:
    """
    Sleek Armet / Frog-mouth Gothic Knight Helmet face (v2.1):
    Deepened obsidian helm with pitch-black narrow visor slit and razor-sharp molten eyes.
    """
    diff, emis = _clean_plate_shading(
        pw, ph, face, OBSIDIAN_STEEL_LUT, ao_p, key_p,
        top_bevel=True, bevel_hi=OBSIDIAN_BEVEL_HI, bevel_glint=OBSIDIAN_BEVEL_GLINT,
        crevice_col=OBSIDIAN_CREVICE,
    )
    if face != "north":
        return diff, emis

    cx = pw // 2
    vy = max(2, int(ph * 0.24))
    vh = max(3, int(ph * 0.22))
    pad_x = max(1, pw // 8)
    _fill_rect(diff, pad_x, vy, pw - pad_x, vy + vh, (4, 3, 7))

    # Crisp honed steel bevel rim framing the narrow visor slit
    _fill_rect(diff, pad_x, vy - 1, pw - pad_x, vy, OBSIDIAN_BEVEL_HI)
    _fill_rect(diff, pad_x, vy + vh, pw - pad_x, vy + vh + 1, OBSIDIAN_STEEL[4])

    # Central narrow armored helm ridge dividing the two fiery eye slits
    _fill_rect(diff, cx - 1, vy - 1, cx + 1, ph - 1, OBSIDIAN_STEEL[3])
    _fill_rect(diff, cx, vy - 1, cx + 1, ph - 1, OBSIDIAN_BEVEL_HI)

    # Two razor-sharp predatory glowing molten eye slits
    ey = vy + (vh // 2)
    for side in (-1, 1):
        for dx in range(2, max(5, pw // 2 - 1)):
            px = cx + side * dx - (1 if side < 0 else 0)
            if not (pad_x + 1 <= px < pw - pad_x - 1):
                continue
            py = ey if dx <= 3 else max(vy, ey - 1)
            col = EMBER[6] if dx == 2 else (EMBER[5] if dx == 3 else EMBER[4])
            _set_px(diff, px, py, col)
            _set_px(emis, px, py, col, 255)
            if dx <= 3 and py + 1 < vy + vh:
                _set_px(diff, px, py + 1, EMBER[3])
                _set_px(emis, px, py + 1, EMBER[3], 195)

    return diff, emis


def _paint_sternum_fissure(pw: int, ph: int, face: str, ao_p: np.ndarray, key_p: np.ndarray) -> Tuple[np.ndarray, np.ndarray]:
    """Deeply recessed Black-Flame Sternum Core nestled between the V-angled chest plates."""
    diff = _make_rgba(pw, ph, (7, 4, 12), 255)
    emis = _make_rgba(pw, ph, (0, 0, 0), 0)
    if face != "north":
        return _clean_plate_shading(pw, ph, face, DARK_UNDER_LUT, ao_p, key_p, top_bevel=False)

    cx = (pw - 1) * 0.5
    cy = (ph - 1) * 0.5
    for y in range(ph):
        ny = (y - cy) / max(1.0, ph * 0.48)
        for x in range(pw):
            nx = (x - cx) / max(1.0, pw * 0.46)
            # Slender vertical diamond flame fissure (NOT a fat circle!)
            d = abs(nx) * 1.48 + abs(ny) * 0.88
            if d < 0.30:
                c = EMBER[6]
                _set_px(diff, x, y, c)
                _set_px(emis, x, y, c, 255)
            elif d < 0.56:
                c = EMBER[5]
                _set_px(diff, x, y, c)
                _set_px(emis, x, y, c, 255)
            elif d < 0.82:
                c = EMBER[4]
                _set_px(diff, x, y, c)
                _set_px(emis, x, y, c, 235)
            elif d < 1.04:
                c = EMBER[2]
                _set_px(diff, x, y, c)
                _set_px(emis, x, y, c, 155)
            elif d < 1.24:
                c = EMBER[1]
                _set_px(diff, x, y, c)
                _set_px(emis, x, y, c, 65)
            else:
                _set_px(diff, x, y, EMBER[0])

    # Subtle blackened obsidian rib-straps gripping the fissure vertically
    if pw >= 6 and ph >= 10:
        for ry in (ph // 3, (2 * ph) // 3):
            _fill_rect(diff, 0, ry, pw, ry + 1, DARK_UNDER[1])
            _fill_rect(emis, 0, ry, pw, ry + 1, (0, 0, 0), 0)
    return diff, emis


def _paint_sword_blade_v2(
    pw: int,
    ph: int,
    face: str,
    ao_p: np.ndarray,
    key_p: np.ndarray,
    cube_name: str = "",
    blade_seg: str = "",
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Seamless Colossal Gothic Black-Flame Greatsword Blade (v2.1):
      - Honors style["blade_seg"] ("base" | "mid" | "tip") so the molten fuller vein flows
        100% continuously across all blade segments with ZERO dark inter-segment breaks!
      - Deep quenched obsidian-iron blade body contrasted with razor-honed forged steel outer edges.
      - No per-segment vertical brightness reset (eliminates sawtooth seam bands between cubes).
    """
    seg = blade_seg
    if not seg:
        lname = cube_name.lower()
        if "blade_1" in lname or "base" in lname:
            seg = "base"
        elif "tip" in lname:
            seg = "tip"
        else:
            seg = "mid"

    # Subtle monotonic progression toward tip (zero per-cube sawtooth reset!)
    seg_lift = {"base": 0.0, "mid": 0.04, "tip": 0.08}.get(seg, 0.04)

    diff = _make_rgba(pw, ph, OBSIDIAN_STEEL[2], 255)
    emis = _make_rgba(pw, ph, (0, 0, 0), 0)
    cx = (pw - 1) * 0.5

    # In Box-UV, y=0 is TOP (+Y, toward tip) and y=ph-1 is BOTTOM (-Y, toward hilt/guard)
    y_fuller_min = max(1, int(round(ph * 0.34))) if seg == "tip" else 0
    y_fuller_max = (ph - 3) if seg == "base" else (ph - 1)
    y_trough_min = max(1, y_fuller_min - 1) if seg == "tip" else 0
    y_trough_max = (ph - 2) if seg == "base" else (ph - 1)

    if face in ("north", "south") and pw >= 2:
        for y in range(ph):
            # Only tip segment tapers its molten core cleanly toward the steel apex
            in_core_y = (y_fuller_min <= y <= y_fuller_max)
            in_trough_y = (y_trough_min <= y <= y_trough_max)
            for x in range(pw):
                dist_edge = min(x, pw - 1 - x)
                dist_mid = abs(x - cx)

                # Narrow tip (pw <= 3): honed steel outer edges + pinpoint molten spine at lower half
                if pw <= 3:
                    if seg == "tip" and y < y_fuller_min:
                        _set_px(diff, x, y, (124, 140, 172) if dist_edge == 0 else OBSIDIAN_BEVEL_HI)
                    elif dist_mid <= 0.55 and in_core_y:
                        c = EMBER[5] if y == y_fuller_min else EMBER[6]
                        _set_px(diff, x, y, c)
                        _set_px(emis, x, y, c, 250)
                    else:
                        _set_px(diff, x, y, (116, 132, 164))
                    continue

                if dist_edge == 0:
                    # Clean razor-sharp cold forged steel cutting edge (honed bright against deep obsidian!)
                    edge_c = (122, 138, 170) if (seg != "base" or y < ph - 3) else (98, 112, 142)
                    _set_px(diff, x, y, edge_c)
                elif dist_edge == 1 and pw >= 6:
                    # Secondary cold forged bevel plane
                    bev_v = 0.68 + 0.16 * ao_p[y, x] + seg_lift
                    _set_px(diff, x, y, _sample_scalar_lut(bev_v, OBSIDIAN_STEEL_LUT))
                    _blend_px(diff, x, y, OBSIDIAN_BEVEL_HI, 0.35)
                elif dist_mid <= 0.62 and in_core_y:
                    # Continuous pure slender molten-white/gold central fuller vein!
                    is_end_fade = (seg == "tip" and y <= y_fuller_min + 1) or (seg == "base" and y >= y_fuller_max - 1)
                    c = EMBER[5] if is_end_fade else EMBER[6]
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, c, 255)
                elif dist_mid <= 1.58 and in_trough_y:
                    # Controlled fiery orange-crimson recessed fuller channel flanking the white-gold vein
                    c = EMBER[4] if (dist_mid <= 1.20 and in_core_y) else EMBER[2]
                    alp = 205 if (dist_mid <= 1.20 and in_core_y) else 145
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, c, alp)
                else:
                    # Deep quenched obsidian blade flat: smooth horizontal bevel + AO/key (ZERO vertical resets!)
                    horiz_sheen = 0.16 * (1.0 - dist_edge / max(1.0, pw * 0.5))
                    v = 0.34 + 0.28 * (0.45 + 0.55 * ao_p[y, x]) * (0.55 + 0.45 * key_p[y, x]) + horiz_sheen + seg_lift
                    _set_px(diff, x, y, _sample_scalar_lut(v, OBSIDIAN_STEEL_LUT))
    elif face in ("east", "west"):
        # Razor forged steel cutting-edge side profile
        for y in range(ph):
            for x in range(pw):
                v = 0.72 + 0.18 * key_p[y, x]
                _set_px(diff, x, y, _sample_scalar_lut(v, OBSIDIAN_STEEL_LUT))
                _blend_px(diff, x, y, (118, 134, 166), 0.58)
    else:
        # Thin internal cap faces ("up"/"down"): dark forged iron so inter-segment overlaps stay invisible
        _fill_rect(diff, 0, 0, pw, ph, OBSIDIAN_STEEL[1])
    return diff, emis


def _paint_shield_v2(
    pw: int,
    ph: int,
    face: str,
    ao_p: np.ndarray,
    key_p: np.ndarray,
    side_tag: str = "center",
    cube_name: str = "",
) -> Tuple[np.ndarray, np.ndarray]:
    """
    V-angled Gothic Kite Shield plate (v2.1):
      - Deepened smooth AO-shaded obsidian steel with restrained outer tarnished-gold rim.
      - Restrained Gothic recessed inner chamfer border + forged rivets + 1 asymmetric parry scar.
      - Delicate molten hairline ember cracks radiating from the inner fracture spine.
    """
    diff, emis = _clean_plate_shading(
        pw, ph, face, OBSIDIAN_STEEL_LUT, ao_p, key_p,
        top_bevel=True, bevel_hi=OBSIDIAN_BEVEL_HI, bevel_glint=OBSIDIAN_BEVEL_GLINT,
        crevice_col=OBSIDIAN_CREVICE,
    )
    if face != "north":
        return diff, emis

    # Restrained outer antique-gold rim strictly on the outer shield edge
    if side_tag == "right" and pw >= 4:
        _fill_rect(diff, 0, 0, 2, ph, ANTIQUE_GOLD[2])
        _fill_rect(diff, 0, 0, 1, ph, ANTIQUE_GOLD[3])
    elif side_tag == "left" and pw >= 4:
        _fill_rect(diff, pw - 2, 0, pw, ph, ANTIQUE_GOLD[2])
        _fill_rect(diff, pw - 1, 0, pw, ph, ANTIQUE_GOLD[3])
    _fill_rect(diff, 0, 0, pw, 1, ANTIQUE_GOLD[3])

    # Restrained recessed Gothic inner chamfer border + 2 discreet corner rivets
    if pw >= 8 and ph >= 14:
        inset_x = 3 if side_tag == "right" else (pw - 4 if side_tag == "left" else 2)
        inward_s = 1 if side_tag == "right" else -1
        for y in range(3, ph - 3):
            if ao_p[y, inset_x] > 0.25:
                _shift_px_tone(diff, inset_x, y, (-11, -12, -16))
                hx = inset_x + inward_s
                if 1 <= hx < pw - 1:
                    _shift_px_tone(diff, hx, y, (+8, +10, +13))
        _draw_rivet(diff, inset_x + inward_s, 3)
        _draw_rivet(diff, inset_x + inward_s, ph - 4)
        # Subtle asymmetric sword-deflection battle scratch on left shield plate upper-outer quadrant
        if side_tag == "left" and pw >= 10 and ph >= 24:
            _draw_battle_nick(diff, pw - 5, int(ph * 0.20), -1, 4)

    # Delicate focused molten hairline fracture radiating outward from the inner center edge!
    if pw >= 6 and ph >= 12:
        start_x = (pw - 1) if side_tag == "right" else (0 if side_tag == "left" else pw // 2)
        dir_x = -1 if side_tag == "right" else 1
        cy = int(ph * 0.42)
        for dy_s, slope in ((-1, -0.65), (2, 0.85)):
            for step in range(min(pw - 3, 6)):
                px = start_x + dir_x * step
                py = int(round(cy + dy_s + step * slope))
                if 2 <= px < pw - 2 and 3 <= py < ph - 3:
                    col = EMBER[5] if step < 2 else (EMBER[4] if step < 4 else EMBER[2])
                    alp = 245 if step < 2 else (200 if step < 4 else 145)
                    _set_px(diff, px, py, col)
                    _set_px(emis, px, py, col, alp)
                    # Subtle dark-violet scorch halo right beside crack root
                    if step < 3 and 2 <= py + 1 < ph - 2 and emis[py + 1, px, 3] == 0:
                        _blend_px(diff, px, py + 1, EMBER[0], 0.55)
    return diff, emis


def _feather_width_frac(t: float) -> float:
    """Shared aerodynamic lance-plume width profile used across front, back & side walls."""
    if t < 0.11:
        return 0.74 + 0.26 * (t / 0.11)
    if t < 0.44:
        return 1.0
    u = (t - 0.44) / 0.56
    return max(0.0, 1.0 - (u ** 1.22))


def _paint_wing_feather_v2(
    pw: int,
    ph: int,
    face: str,
    ao_p: np.ndarray,
    key_p: np.ndarray,
    glow_ratio: float = 0.34,
    feather_role: str = "",
    cube_name: str = "",
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Sculpted 3D Layered Ashen Black-Flame Seraph Feather (v2.1):
      - Fixes detached floating wingtip slivers 100%:
          * east/west side walls opaque ONLY along un-tapered upper shaft (0.12 <= t <= 0.44)
          * down face 100% transparent (alpha=0)
      - Sharp aerodynamic lance-plume silhouette with subtle feather-barb splits & chevron sheen.
      - Naturalized 5-stage razor V-tongued black-flame gradient (NO rectangular orange blocks!):
          1) Deep charred black feather body & dark steel quill
          2) Dark-violet abyssal scorched edge (EMBER[0..1])
          3) Dark crimson smoldering ember (EMBER[2..3])
          4) Blazing molten orange flame tongue (EMBER[4])
          5) Razor-thin white-hot quill core & pinpoint apex (EMBER[5..6])
    """
    diff = _make_rgba(pw, ph, (0, 0, 0), 0)
    emis = _make_rgba(pw, ph, (0, 0, 0), 0)

    is_covert = (feather_role == "covert") or ("covert" in cube_name.lower()) or (glow_ratio <= 0.20)

    if face == "down":
        # Feather tapers to a razor point -> bottom face MUST remain 100% transparent!
        return diff, emis

    if face == "up":
        # Quill root attached to wing spar
        _fill_rect(diff, 0, 0, pw, ph, CHARRED_ASH[0], 255)
        return diff, emis

    if face in ("east", "west"):
        # Strictly opaque ONLY where front/back feather vane reaches full width (zero floating strips!)
        for y in range(ph):
            t = y / max(1.0, ph - 1.0)
            if 0.12 <= t <= 0.44:
                c = CHARRED_ASH[0] if t > 0.34 else CHARRED_ASH[1]
                for x in range(pw):
                    _set_px(diff, x, y, c, 255)
        return diff, emis

    # Main broad faces ("north", "south")
    cx = (pw - 1) * 0.5
    # Flip notch X between north & south so 3D world-space feather silhouette aligns identically!
    flip_x = (face == "north")

    # Effective flame tongue length (coverts keep flame restrained strictly at razor tip)
    eff_glow = min(glow_ratio, 0.22) if is_covert else max(0.24, min(0.56, glow_ratio))

    for y in range(ph):
        t = y / max(1.0, ph - 1.0)
        width_frac = _feather_width_frac(t)
        half_w = (pw * 0.5) * width_frac
        if half_w < 0.35 and t > 0.96:
            continue

        # Two clean subtle diagonal feather-barb notches on opposite vane sides (organic plume!)
        notch_upper = (0.34 <= t <= 0.39)
        notch_lower = (0.63 <= t <= 0.68)

        for x in range(pw):
            # World-aligned signed horizontal coord so north & south notches line up in 3D!
            sx = (cx - x) if flip_x else (x - cx)
            dx = abs(sx)

            eff_hw = half_w
            if notch_upper and sx > 0 and half_w > 2.2:
                eff_hw -= 1.0
            elif notch_lower and sx < 0 and half_w > 1.8:
                eff_hw -= 1.0

            if dx > eff_hw + 0.08:
                continue  # Clean alpha cutout silhouette!

            nx = dx / max(0.55, eff_hw)  # 0 at central quill -> 1 at outer feather barb edge
            is_quill = dx <= max(0.60, pw * 0.10)

            # Sharp V-tongued flame lick profile (pulls sharply back along outer barbs -> ZERO orange rectangles!)
            tip_span = max(0.10, eff_glow * 1.18)
            tip_t = (t - (1.0 - tip_span)) / tip_span
            # Steep V-taper + subtle barb-following flame flicker
            barb_lick = 0.11 * math.sin(nx * math.pi * 2.8 - t * 4.2) * (1.0 - 0.30 * nx)
            vane_flame = tip_t - (nx ** 1.22) * 0.72 + barb_lick

            # Slender blazing quill spine extending delicately farther upward into dark feather body
            quill_span = max(0.12, eff_glow * (1.15 if is_covert else 1.48))
            quill_t = (t - (1.0 - quill_span)) / quill_span if (is_quill and t < 0.96) else -2.0
            flame_v = max(vane_flame, quill_t * (0.78 if is_covert else 0.94))

            if flame_v >= 0.76 and not is_covert:
                # Stage 5: Razor-thin white-hot quill core & pinpoint apex
                if dx <= 0.85 or t >= 0.90:
                    c = EMBER[6]
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, c, 255)
                else:
                    c = EMBER[5]
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, c, 232)
            elif flame_v >= 0.42:
                # Stage 4: Blazing molten orange flame tongue (sharp tapered inner lick, NOT a fat box!)
                if is_covert:
                    c = EMBER[3] if flame_v < 0.68 else EMBER[4]
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, c, 155 if flame_v < 0.68 else 195)
                else:
                    c = EMBER[5] if (is_quill and flame_v >= 0.60) else EMBER[4]
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, c, 228 if c == EMBER[5] else 200)
            elif flame_v >= 0.14:
                # Stage 3: Dark crimson-red smoldering ember
                c = EMBER[3] if flame_v >= 0.28 else EMBER[2]
                alp = 148 if flame_v >= 0.28 else 108
                _set_px(diff, x, y, c)
                _set_px(emis, x, y, c, alp)
            elif flame_v >= -0.14:
                # Stage 2: Deep dark-violet abyssal black-flame scorched fringe!
                c = EMBER[1] if flame_v >= 0.0 else EMBER[0]
                _set_px(diff, x, y, c)
                if flame_v >= -0.02:
                    _set_px(emis, x, y, EMBER[1], 52)
            else:
                # Stage 1: Deep darkened charred feather body with crisp sculpted diagonal barbs!
                ao_v = ao_p[y, x]
                key_v = key_p[y, x]
                if is_quill:
                    # Sculpted dark obsidian-steel feather shaft
                    qv = 0.28 + 0.42 * ao_v * (0.55 + 0.45 * key_v) * (1.0 - 0.28 * t)
                    c = _sample_scalar_lut(qv, OBSIDIAN_STEEL_LUT)
                else:
                    # Crisp chevron feather barb filaments curving downward-outward from quill
                    barb_wave = math.sin((y * 0.92 - dx * 1.48) * 1.15)
                    barb_ridge = 0.14 * barb_wave
                    # Subtle darkened outer feather vane contour
                    edge_shade = -0.10 * (nx ** 2)
                    # Slight deeper tone on coverts for layered wing silhouette contrast
                    covert_bias = -0.07 if is_covert else 0.0
                    v = np.clip(
                        0.21 + 0.48 * ao_v * (0.55 + 0.45 * key_v) + 0.14 * (1.0 - t)
                        + barb_ridge + edge_shade + covert_bias,
                        0.04, 0.92,
                    )
                    c = _sample_scalar_lut(float(v), CHARRED_ASH_LUT)
                _set_px(diff, x, y, c)

    return diff, emis


def _cape_cut_height(nx_world: float, ph: int, asym_bias: float) -> int:
    """Deterministic world-space aligned torn lower hem height for tattered capes/tabards/streamers."""
    asym = asym_bias * (nx_world - 0.5) * ph * 0.34
    rip = (math.sin(nx_world * 11.2 + 0.55) * 0.13 + math.sin(nx_world * 22.5 - 0.4) * 0.055) * ph
    return int(np.clip(round(ph * 0.85 + asym + rip), max(2, ph // 3), ph))


def _paint_cape_v2(
    pw: int,
    ph: int,
    face: str,
    ao_p: np.ndarray,
    key_p: np.ndarray,
    tattered: bool = False,
    asym_bias: float = 0.0,
    heraldry: bool = False,
    char_progress: float = 0.0,  # 0.0 top clean velvet -> 1.0 bottom charred hem
    cape_role: str = "",         # "main" | "flank" | "tabard"
    cube_name: str = "",
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Cathedral Mantle, Tattered Flank Streamers & Front War-Tabard (v2.1):
      - Rich deep sanctuary crimson velvet with smooth natural vertical drape pleats
        (reads with lush depth even where flat back AO/Key is uniform!).
      - Weathered tarnished antique-gold Gothic cathedral cross & vertical banner motif
        on main back cloak + tabard, shaded naturally into the cloth folds!
      - Restrained antique-gold Gothic meander/fretwork edge embroidery on main cloak & tabard.
      - Organic curved soot-carbonization transition + pinpoint blazing orange/gold hem embers
        synced to emissive layer.
      - World-space aligned front/back/side tattered cutouts + alpha=0 on tattered down face!
    """
    diff = _make_rgba(pw, ph, (0, 0, 0), 0)
    emis = _make_rgba(pw, ph, (0, 0, 0), 0)

    lname = cube_name.lower()
    role = cape_role
    if not role:
        if "tabard" in lname:
            role = "tabard"
        elif any(k in lname for k in ("shawl", "flank", "ribbon", "streamer", "side")):
            role = "flank"
        else:
            role = "main"

    # Bottom face on tattered hems MUST be 100% transparent so no flat bar hangs below torn rips!
    if face == "down":
        if tattered:
            return diff, emis
        c_bot = CHARRED_ASH[0] if char_progress >= 0.72 else CRIMSON_VELVET[1]
        _fill_rect(diff, 0, 0, pw, ph, c_bot, 255)
        return diff, emis

    if face == "up":
        c_top = CRIMSON_VELVET[1] if char_progress < 0.75 else CHARRED_ASH[1]
        _fill_rect(diff, 0, 0, pw, ph, c_top, 255)
        return diff, emis

    # Thin east/west edge faces: crop height to EXACT world-space torn edge height!
    if face in ("east", "west"):
        # east = +X (nx_world=1.0), west = -X (nx_world=0.0)
        edge_cut = _cape_cut_height(1.0 if face == "east" else 0.0, ph, asym_bias) if tattered else ph
        for y in range(edge_cut):
            ty = y / max(1.0, ph - 1.0)
            gchar = np.clip(char_progress * 0.65 + ty * 0.42, 0.0, 1.0)
            dist_bot = edge_cut - 1 - y
            if tattered and dist_bot == 0:
                _fill_rect(diff, 0, y, pw, y + 1, CHARRED_ASH[0], 255)
            elif gchar > 0.76:
                _fill_rect(diff, 0, y, pw, y + 1, CHARRED_ASH[1], 255)
            else:
                # Subtle dark-gold thread glint on outer rim of untorn cloak
                edge_col = ANTIQUE_GOLD[1] if (role in ("main", "tabard") and gchar < 0.52 and (y % 2 == 0)) else CRIMSON_VELVET[1]
                _fill_rect(diff, 0, y, pw, y + 1, edge_col, 255)
        return diff, emis

    # Broad faces ("north", "south")
    # Identify exterior visible decorative face vs darker inner lining
    is_exterior = (face == "north") if (role == "tabard") else (face == "south")

    # World-space aligned torn hem heights (north x=0 is +X -> nx_world=1; south x=0 is -X -> nx_world=0)
    col_cut = np.full(pw, ph, dtype=np.int32)
    if tattered and ph >= 6:
        for x in range(pw):
            nx = x / max(1.0, pw - 1.0)
            nx_world = (1.0 - nx) if face == "north" else nx
            col_cut[x] = _cape_cut_height(nx_world, ph, asym_bias)

    cx = (pw - 1) * 0.5

    for y in range(ph):
        ty = y / max(1.0, ph - 1.0)
        # Global vertical position along full cloak (approx 0 at shoulders -> 1 at tattered hem)
        y_global = float(np.clip(char_progress * 0.76 + ty * 0.28, 0.0, 1.0))

        for x in range(pw):
            if y >= col_cut[x]:
                continue
            nx = x / max(1.0, pw - 1.0)
            nx_world = (1.0 - nx) if face == "north" else nx
            dist_bot = int(col_cut[x] - 1 - y)
            dist_edge = min(x, pw - 1 - x)

            # 1) Rich Natural Vertical Drape Pleats (continuous across stacked cape segments!)
            # Slight downward flare makes folds fan organically as the cloak widens toward the ground
            nx_drape = (nx_world - 0.5) * (1.0 - 0.16 * y_global) + 0.5
            if role == "main":
                pleat = (
                    0.46 * math.cos(nx_drape * math.pi * 4.0)
                    + 0.30 * math.sin(nx_drape * math.pi * 6.0 + 0.65)
                    + 0.18 * math.cos(nx_drape * math.pi * 2.0 - 0.25)
                    + 0.06 * math.sin(y_global * math.pi * 2.5 + nx_drape * 5.0)
                )
            elif role == "flank":
                pleat = (
                    0.55 * math.sin(nx_drape * math.pi * 2.4 + 0.5)
                    + 0.25 * math.cos(nx_drape * math.pi * 4.5 - 0.3)
                )
            else:  # tabard
                pleat = (
                    0.42 * math.cos(nx_drape * math.pi * 2.0)
                    + 0.25 * math.sin(nx_drape * math.pi * 4.0 + 0.3)
                )

            # Normalize pleat into [0, 1] and modulate softly with edge-safe Blender AO & Keylight
            pleat_01 = float(np.clip(0.50 + 0.46 * pleat, 0.04, 0.96))
            ao_soft = 0.52 + 0.48 * float(ao_p[y, x])
            key_soft = 0.68 + 0.32 * float(key_p[y, x])
            lining_mult = 1.0 if is_exterior else 0.68
            cloth_v = float(np.clip((0.16 + 0.74 * pleat_01) * ao_soft * key_soft * lining_mult, 0.04, 0.96))

            # 2) Organic Bottom Charred Carbonization Wave-Front
            burn_wave = 0.11 * math.sin(nx_world * 9.4 + 0.6) + 0.06 * math.cos(nx_world * 18.2 - 0.7)
            burn_score = float(np.clip(char_progress * 0.68 + ty * 0.46 + burn_wave, 0.0, 1.25))
            is_heavily_charred = (burn_score > 0.86) or (tattered and dist_bot <= 3)

            # 3) Torn Edge & Carbonized Hem with Pinpoint Glowing Orange Embers
            if tattered and dist_bot == 0:
                # Deterministic sparse hot ember sparks along jagged burnt edge (zero random!)
                spark_hash = (x * 13 + y * 7 + (3 if role == "flank" else 0)) % 17
                if spark_hash == 0:
                    _set_px(diff, x, y, EMBER[5])
                    _set_px(emis, x, y, EMBER[5], 235)
                elif spark_hash in (4, 11):
                    _set_px(diff, x, y, EMBER[4])
                    _set_px(emis, x, y, EMBER[4], 205)
                elif spark_hash in (7, 14):
                    _set_px(diff, x, y, EMBER[2])
                    _set_px(emis, x, y, EMBER[2], 130)
                else:
                    _set_px(diff, x, y, CHARRED_ASH[0])
                continue
            elif tattered and dist_bot == 1:
                spark_hash = (x * 11 + y * 5) % 23
                if spark_hash == 2:
                    _set_px(diff, x, y, EMBER[4])
                    _set_px(emis, x, y, EMBER[4], 185)
                elif spark_hash in (9, 17):
                    _set_px(diff, x, y, EMBER[2])
                    _set_px(emis, x, y, EMBER[2], 110)
                else:
                    _set_px(diff, x, y, CHARRED_ASH[0])
                continue
            elif tattered and dist_bot <= 3:
                # Soot transition band with occasional faint glowing cinder pinhole
                if dist_bot == 2 and ((x * 19 + y * 3) % 29 == 5):
                    _set_px(diff, x, y, EMBER[3])
                    _set_px(emis, x, y, EMBER[3], 145)
                else:
                    _set_px(diff, x, y, _sample_scalar_lut(cloth_v * 0.42, CHARRED_ASH_LUT))
                continue

            # Base cloth color: smooth crimson velvet -> dark soot carbonization near lower hem
            if burn_score > 0.92:
                base_col = _sample_scalar_lut(cloth_v * 0.62, CHARRED_ASH_LUT)
            elif burn_score > 0.66:
                t_char = float(np.clip((burn_score - 0.66) / 0.26, 0.0, 1.0))
                c_vel = np.array(_sample_scalar_lut(cloth_v * (1.0 - 0.30 * t_char), CRIMSON_VELVET_LUT), dtype=np.float32)
                c_ash = np.array(_sample_scalar_lut(cloth_v * 0.58, CHARRED_ASH_LUT), dtype=np.float32)
                mix = np.round(c_vel * (1.0 - t_char) + c_ash * t_char).astype(np.uint8)
                base_col = (int(mix[0]), int(mix[1]), int(mix[2]))
                # Tiny sporadic smoldering ember micro-spark right on the scorch frontier
                if is_exterior and 0.45 < t_char < 0.78 and ((x * 17 + y * 13) % 61 == 7):
                    _set_px(diff, x, y, EMBER[4])
                    _set_px(emis, x, y, EMBER[4], 165)
                    continue
            else:
                base_col = _sample_scalar_lut(cloth_v, CRIMSON_VELVET_LUT)

            _set_px(diff, x, y, base_col)

            # 4) Restrained Weathered Antique-Gold Cathedral Embroidery (Fold-Shaded!)
            if not is_exterior or is_heavily_charred or burn_score > 0.80:
                continue

            # Deterministic subtle battle-wear erosion mask so embroidery feels ancient & frayed
            wear_gap = (burn_score > 0.62 and ((x * 7 + y * 11) % 5 == 0))
            if wear_gap:
                continue

            # Shade gold embroidery by local cloth pleat so gold dips into dark folds realistically!
            gold_lum = float(np.clip(0.24 + 0.56 * pleat_01 * ao_soft * (1.0 - 0.35 * burn_score), 0.14, 0.82))
            gold_col = _sample_scalar_lut(gold_lum, ANTIQUE_GOLD_LUT)
            gold_dim = _sample_scalar_lut(gold_lum * 0.68, ANTIQUE_GOLD_LUT)

            # A) Outer Vertical Edge Trim & Gothic Meander/Fretwork Embroidery (边缘暗金回纹刺绣)
            is_center_tail = ("cape_seg5" in lname)
            is_hem_r = ("cape_hem_r" in lname)
            is_hem_l = ("cape_hem_l" in lname)
            if role == "main" and (is_hem_r or is_hem_l) and pw >= 8:
                # Stepped outer bottom hem tails: embroidery ONLY on the true outer silhouette edge!
                outer_d = (pw - 1 - x) if (is_hem_r and face == "south") or (is_hem_l and face == "north") else x
                if outer_d == 1:
                    _set_px(diff, x, y, gold_col)
                elif outer_d == 2 and (y % 6 in (0, 3)):
                    _set_px(diff, x, y, gold_dim)
            elif role == "main" and (not is_center_tail) and pw >= 16:
                if dist_edge == 1:
                    # Clean outer tarnished-gold border rail
                    _set_px(diff, x, y, gold_col)
                elif dist_edge == 2:
                    # Subtle repeating Gothic stepped key / diamond meander motif every 6px
                    ym = y % 6
                    if ym in (0, 3):
                        _set_px(diff, x, y, gold_dim)
                elif dist_edge == 3:
                    ym = y % 6
                    if ym in (0, 1, 2, 4):
                        _set_px(diff, x, y, gold_dim if ym != 1 else gold_col)
                elif dist_edge == 4:
                    ym = y % 6
                    if ym in (1, 2):
                        _set_px(diff, x, y, gold_dim)
            elif role == "tabard" and pw >= 8:
                # Sleek double-line tarnished-gold border piping along front war-tabard edges
                if dist_edge == 1 and y >= 1:
                    _set_px(diff, x, y, gold_col if (y % 4 != 0) else gold_dim)
            elif role == "flank" and pw >= 6:
                # Sleek weathered tarnished-gold piping strictly along the OUTER silhouette edge only (NO center cross!)
                is_flank_r = ("_r_" in lname or lname.endswith("_r"))
                outer_d = (pw - 1 - x) if (is_flank_r and face == "south") or ((not is_flank_r) and face == "north") else x
                if outer_d == 1 and y < ph - 3:
                    _set_px(diff, x, y, gold_dim if (y % 5 == 0) else gold_col)

            # B) Ruined Old Cathedral Cross & Central Vertical Relic Banner (main cloak + tabard)
            dx_c = abs(x - cx)
            if role == "tabard" and heraldry and pw >= 8:
                # Regal flared Gothic cross on front war-tabard
                bar_y = max(3, int(ph * 0.32))
                arm_w = max(2.2, pw * 0.24)
                is_stem = (dx_c <= 0.65) and (2 <= y < col_cut[x] - 2)
                is_bar = (abs(y - bar_y) <= 0.6) and (dx_c <= arm_w)
                is_flared = (
                    (abs(y - 2) <= 0.5 and dx_c <= 1.6)
                    or (abs(dx_c - arm_w) <= 0.6 and abs(y - bar_y) <= 1.1)
                )
                if is_stem or is_bar or is_flared:
                    _set_px(diff, x, y, gold_col)
                elif (dx_c <= 1.5 and 2 <= y < col_cut[x] - 2) or (abs(y - bar_y) <= 1.5 and dx_c <= arm_w + 0.6):
                    # Subtle dark stitched drop shadow framing the embroidered cross
                    _shift_px_tone(diff, x, y, (-10, -4, -6))

            elif role == "main" and pw >= 16:
                # Continuous ruined cathedral cross / reliquary banner flowing down upper -> mid back cloak!
                if heraldry or char_progress <= 0.14:
                    # Upper back segment: noble Gothic cathedral cross with flared finials & slight left battle-tear
                    bar_y = max(3, int(ph * 0.38))
                    arm_w = max(3.5, min(6.5, pw * 0.22))
                    # Subtle battle-damaged chip on left arm tip
                    torn_arm = (x < cx - arm_w + 1.5) and (y == bar_y)
                    is_stem = (dx_c <= 0.75) and (2 <= y < ph)
                    is_bar = (abs(y - bar_y) <= 0.65) and (dx_c <= arm_w) and (not torn_arm)
                    is_diamond = (abs(dx_c) + abs(y - bar_y) <= 2.3)
                    is_finial = (abs(dx_c - arm_w) <= 0.7 and abs(y - bar_y) <= 1.3 and not torn_arm) or (y == 2 and dx_c <= 1.8)
                    if is_stem or is_bar or is_finial:
                        _set_px(diff, x, y, gold_col)
                    elif is_diamond:
                        _set_px(diff, x, y, gold_dim)
                elif char_progress <= 0.44:
                    # Upper-mid back segment: lower cross stem + hollow Gothic diamond reliquary lozenge!
                    cy_m = (ph - 1) * 0.50
                    md = abs(dx_c) * 0.85 + abs(y - cy_m) * 0.95
                    is_stem = (dx_c <= 0.75) and (0 <= y < ph) and not (2.4 < md < 4.2)
                    is_lozenge = (3.4 <= md <= 4.7) and not (x > cx + 2.0 and y > cy_m + 1.5)  # Asymmetric ruined break!
                    is_inner_pt = (1.0 <= md <= 2.0)
                    if is_stem or is_lozenge:
                        _set_px(diff, x, y, gold_col if is_stem else gold_dim)
                    elif is_inner_pt:
                        _set_px(diff, x, y, gold_dim)
                elif char_progress <= 0.68:
                    # Lower-mid back segment: tapering weathered vertical spear-finial fading into charred ash!
                    if y < int(ph * 0.72):
                        is_stem = (dx_c <= 0.70) and (y < int(ph * 0.62))
                        is_chevron = (abs(abs(dx_c) - (int(ph * 0.55) - y) * 0.65) <= 0.75) and (int(ph * 0.25) <= y <= int(ph * 0.55)) and (dx_c <= 3.8)
                        if is_stem or is_chevron:
                            _set_px(diff, x, y, gold_dim)

    return diff, emis


def _paint_halo_v2(pw: int, ph: int, face: str, ao_p: np.ndarray, key_p: np.ndarray) -> Tuple[np.ndarray, np.ndarray]:
    """
    Continuous Sleek Shattered Antique-Gold Relic Halo (v2.1):
    Protected against thin-part AO darkening + continuous glowing molten inner filament!
    """
    diff, emis = _clean_plate_shading(
        pw, ph, face, ANTIQUE_GOLD_LUT, ao_p, key_p,
        top_bevel=False, thin_protect=True, ao_strength=0.45,
    )
    if face in ("north", "south") and pw >= 2:
        inner_x = pw - 1 if face == "north" else 0
        _fill_rect(diff, inner_x, 0, inner_x + 1, ph, EMBER[5])
        _fill_rect(emis, inner_x, 0, inner_x + 1, ph, EMBER[4], 230)
    elif face == "west":
        _fill_rect(diff, 0, 0, pw, ph, EMBER[5])
        _fill_rect(emis, 0, 0, pw, ph, EMBER[4], 225)
    return diff, emis


def _paint_antique_gold_v2(
    pw: int,
    ph: int,
    face: str,
    ao_p: np.ndarray,
    key_p: np.ndarray,
    gold_role: str = "",
    cube_name: str = "",
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Tarnished Antique Cathedral Gold Painter (v2.1):
    Honors style["gold_role"] ("crown_thorn" | "cuff_band" | "crossguard") with thin-part protection.
    """
    lname = cube_name.lower()
    role = gold_role
    if not role:
        if "spire" in lname or "crown" in lname or "thorn" in lname:
            role = "crown_thorn"
        elif "cuff" in lname or "band" in lname:
            role = "cuff_band"
        elif "guard" in lname or "wing" in lname or "quillon" in lname:
            role = "crossguard"

    is_thin_gold = (
        role in ("crown_thorn", "cuff_band")
        or any(k in lname for k in ("halo", "spire", "fin", "tip", "keel", "cross"))
        or min(pw, ph) <= 4
    )

    diff, emis = _clean_plate_shading(
        pw, ph, face, ANTIQUE_GOLD_LUT, ao_p, key_p,
        top_bevel=True,
        thin_protect=is_thin_gold,
        bevel_hi=tuple(int(v) for v in ANTIQUE_GOLD[4]),
        bevel_glint=(248, 224, 152),
        crevice_col=tuple(int(v) for v in ANTIQUE_GOLD[0]),
        ao_strength=0.48 if is_thin_gold else 0.68,
    )

    # Specialized finishing touches per gold role (seamless across multi-segment crown thorns!)
    if role == "crown_thorn" and face in ("north", "south", "east", "west"):
        if "band" in lname:
            # Regal antique-gold crown circlet band: clean bright top edge, deep bronze base
            if ph >= 2:
                _fill_rect(diff, 0, 0, pw, 1, ANTIQUE_GOLD[3])
                _fill_rect(diff, 0, ph - 1, pw, ph, ANTIQUE_GOLD[1])
        elif ph >= 2:
            # Continuous gradient across segmented thorn (_base -> _mid -> _tip) with NO candy-cane stripes!
            if "_base" in lname:
                lo_g, hi_g = 0.24, 0.50
            elif "_mid" in lname:
                lo_g, hi_g = 0.50, 0.78
            elif "_tip" in lname:
                lo_g, hi_g = 0.76, 1.00
            else:
                lo_g, hi_g = 0.30, 0.94
            for y in range(ph):
                t_up = 1.0 - (y / max(1.0, ph - 1.0))
                g_col = _sample_scalar_lut(lo_g + (hi_g - lo_g) * t_up, ANTIQUE_GOLD_LUT)
                for x in range(pw):
                    _blend_px(diff, x, y, g_col, 0.62)
            if "_tip" in lname or (not any(s in lname for s in ("_base", "_mid"))):
                _fill_rect(diff, 0, 0, pw, 1, ANTIQUE_GOLD[4])
    elif role == "cuff_band" and face in ("north", "south", "east", "west") and ph >= 2:
        # Clean forged antique-gold wrist/arm binding hoop with bright center ridge
        cy = ph // 2
        _fill_rect(diff, 0, cy, pw, cy + 1, ANTIQUE_GOLD[3])
        if ph >= 3:
            _fill_rect(diff, 0, ph - 1, pw, ph, ANTIQUE_GOLD[0])
    elif role == "crossguard" and face in ("north", "south") and pw >= 6 and ph >= 4:
        # Subtle recessed bronze bevel line down the sculpted winged crossguard
        cy = ph // 2
        for x in range(1, pw - 1):
            _blend_px(diff, x, cy, ANTIQUE_GOLD[0], 0.45)
            if cy - 1 >= 0:
                _blend_px(diff, x, cy - 1, ANTIQUE_GOLD[4], 0.40)

    return diff, emis


def _paint_pillar_stone_v2(
    pw: int,
    ph: int,
    face: str,
    ao_p: np.ndarray,
    key_p: np.ndarray,
    has_runes: bool = False,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Deepened Gothic Carved Obsidian-Basalt Masonry for Holy Flame Rune Pillar v2.1:
    Smooth anti-posterized AO shading + crisp vertical fluted channels + glowing runes with
    subtle warm ember bounce onto the surrounding carved basalt recess!
    """
    diff, emis = _clean_plate_shading(
        pw, ph, face, BASALT_CLEAN_LUT, ao_p, key_p,
        top_bevel=True,
        seam_lines=3 if ph >= 24 else 0,
        bevel_hi=(74, 84, 112),
        crevice_col=(11, 12, 20),
        ao_strength=0.72,
    )
    if has_runes and face in ("north", "south", "east", "west") and pw >= 12 and ph >= 20:
        cx = pw // 2
        # Clean fluted architectural vertical recesses flanking the rune channel
        _fill_rect(diff, 2, 1, 3, ph - 1, BASALT_CLEAN[0])
        _fill_rect(diff, pw - 3, 1, pw - 2, ph - 1, BASALT_CLEAN[0])
        _fill_rect(diff, 3, 1, 4, ph - 1, BASALT_CLEAN[3])
        _fill_rect(diff, pw - 4, 1, pw - 3, ph - 1, BASALT_CLEAN[3])

        # Faint warm downward brazier spill kissing the upper 3px of the basalt shaft
        for y in range(min(4, ph)):
            spill = 0.22 * (1.0 - y / 4.0)
            for x in range(3, pw - 3):
                _blend_px(diff, x, y, EMBER[3], spill)

        # Clean slender glowing vertical Gothic flame sigils + soft 1px warm stone bounce
        glyphs = [
            ["..#..", ".###.", "##.##", ".###.", "..#.."],
            ["..#..", "..#..", "#####", "..#..", "..#.."],
            ["#...#", ".#.#.", "..#..", ".#.#.", "..#.."],
        ]
        y_cur = 6
        for pat in glyphs:
            if y_cur + 6 >= ph - 4:
                break
            # First pass: soft warm 1px stone reflection halo around carved rune channels
            for ry, row in enumerate(pat):
                for rx, ch in enumerate(row):
                    if ch == "#":
                        px = cx - 2 + rx
                        py = y_cur + ry
                        for oy in (-1, 0, 1):
                            for ox in (-1, 0, 1):
                                if ox != 0 or oy != 0:
                                    _blend_px(diff, px + ox, py + oy, EMBER[2], 0.24)
            # Second pass: razor-crisp glowing molten sigil core
            for ry, row in enumerate(pat):
                for rx, ch in enumerate(row):
                    if ch == "#":
                        px = cx - 2 + rx
                        py = y_cur + ry
                        c = EMBER[6] if (rx == 2 and ry == 2) else (EMBER[5] if rx == 2 else EMBER[4])
                        _set_px(diff, px, py, c)
                        _set_px(emis, px, py, c, 250)
            y_cur += 10
    return diff, emis


def _paint_ember_crystal_v2(pw: int, ph: int, face: str, ao_p: np.ndarray, key_p: np.ndarray) -> Tuple[np.ndarray, np.ndarray]:
    """Clean faceted high-purity molten Holy Flame Crystal (zero static noise)."""
    diff = _make_rgba(pw, ph, EMBER[4], 255)
    emis = _make_rgba(pw, ph, EMBER[4], 255)
    cx, cy = (pw - 1) * 0.5, (ph - 1) * 0.5
    for y in range(ph):
        for x in range(pw):
            dx = abs(x - cx) / max(1.0, pw * 0.5)
            dy = abs(y - cy) / max(1.0, ph * 0.5)
            d = dx * 0.80 + dy * 0.80
            if d < 0.34:
                c = EMBER[6]
            elif d < 0.68:
                c = EMBER[5]
            elif d < 1.02:
                c = EMBER[4]
            else:
                c = EMBER[3]
            _set_px(diff, x, y, c)
            _set_px(emis, x, y, c, 255)
    return diff, emis


# =============================================================================
# Master v2.1 Texture Composer (Plugs Directly Into MCModel + Colab Blender Bakes!)
# =============================================================================

def make_v2_face_painter(
    model,
    baked_ao_path: Optional[str] = None,
    baked_key_path: Optional[str] = None,
):
    """
    Returns a face_painter(cube, face, pw, ph) bound to optional Colab Blender Cycles GPU
    baked AO & Keylight images for smooth anti-posterized 3D crevice shading and zero-noise plates!
    """
    ao_arr = None
    key_arr = None
    # Load raw baked maps WITHOUT global atlas blur -> zero dark bleed across UV island boundaries!
    if baked_ao_path and os.path.exists(baked_ao_path):
        ao_arr = np.asarray(Image.open(baked_ao_path).convert("L"), dtype=np.uint8)
    if baked_key_path and os.path.exists(baked_key_path):
        key_arr = np.asarray(Image.open(baked_key_path).convert("L"), dtype=np.uint8)

    s = model.tex_scale
    is_pillar_model = "pillar" in getattr(model, "name", "").lower()

    def painter(cube: Cube, face: str, pw: int, ph: int) -> Tuple[Image.Image, Image.Image]:
        rects = model.get_face_uv_rects(cube)
        u0, v0, _, _ = rects[face]
        px_x, px_y = u0 * s, v0 * s

        mat = cube.material
        st = cube.style
        lname = cube.name.lower()

        thin_mat = (
            mat in ("wing_feather_v2", "cape_v2", "halo_v2", "horn_v2")
            or (mat == "antique_gold" and (
                st.get("gold_role") in ("crown_thorn", "cuff_band")
                or any(k in lname for k in ("spire", "halo", "fin", "tip", "thorn"))
            ))
            or min(pw, ph) <= 4
        )

        ao_p = _sample_bake_patch(ao_arr, px_x, px_y, pw, ph, default_val=0.86, thin_protect=thin_mat, is_ao=True)
        key_p = _sample_bake_patch(key_arr, px_x, px_y, pw, ph, default_val=0.65, thin_protect=thin_mat, is_ao=False)

        if mat == "armet_visor":
            d, e = _paint_armet_face(pw, ph, face, ao_p, key_p)
        elif mat == "sternum_fissure":
            d, e = _paint_sternum_fissure(pw, ph, face, ao_p, key_p)
        elif mat == "obsidian_steel":
            d, e = _clean_plate_shading(
                pw, ph, face, OBSIDIAN_STEEL_LUT, ao_p, key_p,
                top_bevel=st.get("bevel", True),
                seam_lines=st.get("seams", 0),
                gold_lip=st.get("gold_lip", ""),
                thin_protect=thin_mat,
                bevel_hi=OBSIDIAN_BEVEL_HI,
                bevel_glint=OBSIDIAN_BEVEL_GLINT,
                crevice_col=OBSIDIAN_CREVICE,
            )
            _apply_gothic_armor_detail(d, e, ao_p, cube.name, face, st)
            if is_pillar_model or st.get("brazier_glow", False):
                _apply_brazier_ember_bounce(d, e, cube.name, face)
        elif mat == "dark_under":
            d, e = _clean_plate_shading(
                pw, ph, face, DARK_UNDER_LUT, ao_p, key_p,
                top_bevel=st.get("bevel", False),
                seam_lines=st.get("seams", 0),
                thin_protect=thin_mat,
                crevice_col=tuple(int(v) for v in DARK_UNDER[0]),
            )
        elif mat == "antique_gold":
            d, e = _paint_antique_gold_v2(
                pw, ph, face, ao_p, key_p,
                gold_role=st.get("gold_role", ""),
                cube_name=cube.name,
            )
            if is_pillar_model or st.get("brazier_glow", False):
                _apply_brazier_ember_bounce(d, e, cube.name, face)
        elif mat == "horn_v2":
            d, e = _clean_plate_shading(
                pw, ph, face, CHARRED_ASH_LUT, ao_p, key_p,
                top_bevel=False, seam_lines=2, thin_protect=True, ao_strength=0.55,
            )
            if st.get("tip_glow", False) and ph >= 4:
                # Smooth 4-stage restrained cinder glow on upper 34% of horn/talon tip
                glow_h = max(2, int(round(ph * 0.34)))
                for y in range(glow_h):
                    t = 1.0 - (y / max(1.0, float(glow_h)))
                    if t > 0.72:
                        c, alp = EMBER[5], 225
                    elif t > 0.45:
                        c, alp = EMBER[4], 195
                    elif t > 0.22:
                        c, alp = EMBER[2], 125
                    else:
                        c, alp = EMBER[0], 45
                    _fill_rect(d, 0, y, pw, y + 1, c)
                    if alp > 0:
                        _fill_rect(e, 0, y, pw, y + 1, c, alp)
        elif mat == "halo_v2":
            d, e = _paint_halo_v2(pw, ph, face, ao_p, key_p)
        elif mat == "leather_clean":
            d, e = _clean_plate_shading(
                pw, ph, face, LEATHER_CLEAN_LUT, ao_p, key_p,
                top_bevel=False, seam_lines=3, thin_protect=thin_mat,
            )
        elif mat == "sword_blade_v2":
            d, e = _paint_sword_blade_v2(
                pw, ph, face, ao_p, key_p,
                cube_name=cube.name,
                blade_seg=st.get("blade_seg", ""),
            )
        elif mat == "shield_v2":
            d, e = _paint_shield_v2(
                pw, ph, face, ao_p, key_p,
                side_tag=st.get("side_tag", "center"),
                cube_name=cube.name,
            )
        elif mat == "wing_feather_v2":
            d, e = _paint_wing_feather_v2(
                pw, ph, face, ao_p, key_p,
                glow_ratio=st.get("glow_ratio", 0.34),
                feather_role=st.get("feather_role", ""),
                cube_name=cube.name,
            )
        elif mat == "cape_v2":
            d, e = _paint_cape_v2(
                pw, ph, face, ao_p, key_p,
                tattered=st.get("tattered", False),
                asym_bias=st.get("asym", 0.0),
                heraldry=st.get("heraldry", False),
                char_progress=st.get("char", 0.0),
                cape_role=st.get("cape_role", ""),
                cube_name=cube.name,
            )
        elif mat == "ember_crystal":
            d, e = _paint_ember_crystal_v2(pw, ph, face, ao_p, key_p)
        elif mat == "pillar_stone_v2":
            d, e = _paint_pillar_stone_v2(pw, ph, face, ao_p, key_p, has_runes=st.get("runes", False))
        else:
            d, e = _clean_plate_shading(
                pw, ph, face, OBSIDIAN_STEEL_LUT, ao_p, key_p,
                thin_protect=thin_mat,
                bevel_hi=OBSIDIAN_BEVEL_HI,
                crevice_col=OBSIDIAN_CREVICE,
            )

        return Image.fromarray(d, mode="RGBA"), Image.fromarray(e, mode="RGBA")

    return painter
