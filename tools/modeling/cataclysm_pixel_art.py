"""
cataclysm_pixel_art.py — True Cataclysm / Mowzie's Mobs / Jappa-Grade Minecraft Pixel-Art
Material & Surface Engine (100% Deterministic, ZERO Smooth Blur, ZERO Baked Directional Light,
ZERO White-Noise Static).

Core Visual Rules (Calibrated for Real Minecraft 26.1.2 Lambertian Face Lighting):
  1. Strictly 5-to-6 discrete hue-shifted palette stops per material (NEVER 16-step smooth airbrush).
     - Shadows shift COOL & SATURATED (indigo/plum/teal/umber), NEVER muddy neutral gray/black.
     - Dark armor midtones live in real MC Netherite/Blackstone luminance range (RGB 44..145),
       so details stay razor-crisp even on MC's 0.6x East/West shaded faces.
  2. ZERO baked directional key-light (Minecraft's engine shades cube faces naturally).
     Baked AO is used ONLY as a subtle crevice-clamp (-1 discrete palette stop in deep seams).
  3. Authentic hand-crafted pixel-art micro-materials via deterministic pixel clusters:
     - Forged Steel / Dark Plate: overlapping seams, 1px bright bevel directly under 1px dark seam,
       45-degree diagonal brushed-steel sheen bands, corner rivets (1px glint + 1px dark drop),
       subtle edge battle-nicks.
     - Antique Gold / Aged Bronze: high-contrast S-curve metallic specular banding (dark -> bright
       champagne -> deep reflection trough -> rich gold), optional tucked verdigris patina.
     - Eastern Lamellar Scale Armor (札甲): staggered 4x4 rounded jade/bronze scales with dark
       bottom crescent, specular dot, and tiny bronze lacing knots.
     - Pleated Cloth / Brocade: sharp vertical pleats with stepped 2x2 Bayer pixel transitions
       (zero blur), culture-accurate borders (Western gothic flame-fleur vs Eastern cloud-scroll
       & bamboo-jade seal — ZERO cross-cultural contamination!).
     - Barbed Ember Feathers: dark central quill shaft, crisp 2:1 pixel barbs, stepped V-flame tips.
     - 1:1 Square-Texel Forged Blades: razor-bright cutting edges, beveled facets, sweeping diagonal
       steel sheen, recessed fuller groove with catchlight rim, subtle forged nicks & runes.
"""

from __future__ import annotations

import math
from typing import Dict, List, Optional, Sequence, Tuple

import numpy as np

RGB = Tuple[int, int, int]


def hex_rgb(h: str) -> RGB:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def palette_arr(hex_stops: Sequence[str]) -> np.ndarray:
    return np.array([hex_rgb(c) for c in hex_stops], dtype=np.uint8)


# =============================================================================
# 1. Calibrated 5/6-Stop Hue-Shifted Minecraft Palettes (Real Daylight Tested!)
# =============================================================================

# Boss 1 Alkas — Brooding Forged Obsidian-Steel (Cataclysm Ignis sweet spot: dark & imposing, NEVER pitch black, NEVER pale blue!)
CAT_DARK_STEEL = palette_arr([
    "#131522",  # 0: deep midnight-indigo crevice / seam
    "#202438",  # 1: shadowed quenched iron
    "#323852",  # 2: primary brooding forged obsidian-steel body
    "#4A5476",  # 3: lit steel plate & subtle diagonal sheen
    "#6F7FA6",  # 4: restrained 1px forged bevel catchlight
    "#AEC0DF",  # 5: pinpoint corner/edge steel specular glint
])

# Recessed Under-Armor / Mail / Joints (Deep indigo-slate, never pure black void)
CAT_UNDER_IRON = palette_arr([
    "#121422",  # 0: deepest joint shadow
    "#1E2236",  # 1: dark chainmail shadow
    "#2E3550",  # 2: under-armor gunmetal body
    "#454F72",  # 3: chain link / rib highlight
    "#647298",  # 4: subtle catchlight
])

# High-Contrast S-Curve Antique Cathedral Gold (Western)
CAT_ANTIQUE_GOLD = palette_arr([
    "#3B2110",  # 0: deep burnt-umber crevice / metal reflection trough
    "#73441A",  # 1: shadowed burnished bronze-gold
    "#B37426",  # 2: rich antique cathedral gold midtone
    "#E3A639",  # 3: bright royal gold lit band
    "#F8D16B",  # 4: hot champagne specular catchlight
    "#FFF5C4",  # 5: razor 1px specular glint
])

# Sanctuary Crimson Velvet Cloak & Tabard (Cool wine shadow -> rich crimson crest)
CAT_CRIMSON_CLOTH = palette_arr([
    "#240A16",  # 0: deep wine-plum pleat valley
    "#4C1426",  # 1: shadowed crimson velvet
    "#7E2034",  # 2: rich cathedral crimson body
    "#B03445",  # 3: lit velvet ridge
    "#D85C64",  # 4: crisp warm edge catchlight
])

# Charred Ash / Feathers / Carbonized Hem (Cool charcoal-violet, visible barb structure)
CAT_CHARRED_ASH = palette_arr([
    "#141220",  # 0: deep soot quill shadow
    "#252236",  # 1: charred slate feather body
    "#3B3752",  # 2: mid ashen barb cluster
    "#575372",  # 3: cool violet-slate barb catchlight
    "#7D7A9C",  # 4: crisp feather rim glint
])

# Focused Black-Flame Ember Core (7 curated high-purity flame steps)
CAT_EMBER = palette_arr([
    "#42124D",  # 0: violet-black scorched edge
    "#821942",  # 1: crimson-violet ignition fringe
    "#C8281C",  # 2: hot smoldering ember red
    "#F05D1A",  # 3: blazing ember orange
    "#FF9E26",  # 4: molten solar amber
    "#FFD65C",  # 5: bright white-gold core
    "#FFF8D6",  # 6: incandescent white-hot filament
])

# Forged Bright Sword Steel (3D Paladin Greatsword & Alkas Blade)
CAT_SILVER_BLADE = palette_arr([
    "#24293D",  # 0: deep fuller recess / shadow bevel
    "#3F4863",  # 1: shadowed forged steel
    "#637090",  # 2: primary honed blade steel
    "#8E9DBB",  # 3: bright brushed steel sheen
    "#C3CFE4",  # 4: razor cutting-edge bevel
    "#F0F6FF",  # 5: pinpoint razor tip & edge glint
])

# Warm Stitched Leather (Sword Grip & Straps)
CAT_LEATHER = palette_arr([
    "#26140F",  # 0: deep cord groove
    "#44251A",  # 1: shadowed saddle leather
    "#693C28",  # 2: rich leather midtone
    "#91583C",  # 3: worn leather ridge
    "#BC7F5B",  # 4: crisp catchlight
])

# Faceted Sky-Sapphire / Arcane Crystal (Sword Pommel/Guard Gem)
CAT_SAPPHIRE = palette_arr([
    "#12244C",  # 0: deep bezel shadow
    "#1D488A",  # 1: deep sapphire body
    "#2E7AC6",  # 2: luminous azure facet
    "#58B4F2",  # 3: bright sky-blue sheen
    "#AEE6FF",  # 4: crystalline highlight
    "#F2FCFF",  # 5: pinpoint gem sparkle
])

# Eastern Benchmark (Bamboo Demon General) — Archaic Celadon-Jade Lamellar Armor
CAT_JADE_LAMELLAR = palette_arr([
    "#102428",  # 0: deep ink-teal scale shadow
    "#1C4042",  # 1: shadowed archaic jade
    "#2E645E",  # 2: primary celadon jade armor plate
    "#498B7D",  # 3: lit jade bevel / scale crest
    "#76B6A3",  # 4: crisp polished jade catchlight
    "#B6E6D4",  # 5: pinpoint jade specular glint
])

# Eastern Under-Garment — Ink-Slate Lacquer & Mail
CAT_EAST_UNDER = palette_arr([
    "#111824",  # 0: deep ink shadow
    "#1C283A",  # 1: dark lacquered iron
    "#2C3F56",  # 2: slate-indigo under-plate
    "#435D78",  # 3: subtle ridge
    "#64829E",  # 4: edge lift
])

# Eastern Antique Bronze (Warm tarnished bronze + verdigris corner patina!)
CAT_AGED_BRONZE = palette_arr([
    "#2B1D12",  # 0: dark oxidized crevice
    "#543A20",  # 1: tarnished bronze shadow
    "#876032",  # 2: antique bronze body
    "#BA8B47",  # 3: polished bronze sheen
    "#E2BC72",  # 4: bright bronze catchlight
    "#FAF0BC",  # 5: pinpoint metal glint
])
CAT_VERDIGRIS_PATINA = (62, 132, 118)

# Eastern Deep Bamboo-Indigo Brocade (Cape & Tabard — replaces plastic neon purple!)
CAT_EAST_BROCADE = palette_arr([
    "#101A26",  # 0: deep midnight-bamboo fold
    "#1B3042",  # 1: shadowed teal-indigo silk
    "#284A5E",  # 2: rich bamboo-indigo brocade body
    "#3E6D80",  # 3: lit silk pleat crest
    "#649AA8",  # 4: crisp silk catchlight
])

# Eastern Jade-Cyan Spirit Emissive (Eyes, Spirit Jian Fuller, Bamboo Seal)
CAT_JADE_EMIS = palette_arr([
    "#0D4B4E",  # 0: deep aura
    "#188884",  # 1: outer jade glow
    "#34C9B8",  # 2: vibrant spirit cyan-jade
    "#7EF2DF",  # 3: hot cyan-jade core
    "#E6FFF9",  # 4: white-hot spirit filament
])

# Eastern Cinnabar Seal Vermilion (Talisman / Forehead Mark / Sword Tassel)
CAT_CINNABAR = palette_arr([
    "#3E1016",
    "#781E24",
    "#B83230",
    "#E25848",
    "#FF987A",
])

# Clean 2x2 Ordered Pixel-Art Bayer Threshold Matrix (for crisp hand-dithered cloth transitions)
BAYER2 = np.array([[0.25, 0.75], [0.75, 0.25]], dtype=np.float32)


# =============================================================================
# 2. Core Pixel Buffers & Deterministic Micro-Hash (Zero White Noise!)
# =============================================================================

def new_rgba(pw: int, ph: int, col: RGB = (0, 0, 0), alpha: int = 255) -> np.ndarray:
    arr = np.zeros((ph, pw, 4), dtype=np.uint8)
    arr[..., 0] = col[0]
    arr[..., 1] = col[1]
    arr[..., 2] = col[2]
    arr[..., 3] = alpha
    return arr


def set_px(arr: np.ndarray, x: int, y: int, col, alpha: int = 255) -> None:
    ph, pw = arr.shape[:2]
    if 0 <= x < pw and 0 <= y < ph:
        arr[y, x, 0] = int(col[0])
        arr[y, x, 1] = int(col[1])
        arr[y, x, 2] = int(col[2])
        arr[y, x, 3] = int(alpha)


def fill_rect(arr: np.ndarray, x0: int, y0: int, x1: int, y1: int, col, alpha: int = 255) -> None:
    ph, pw = arr.shape[:2]
    x0, x1 = max(0, min(pw, x0)), max(0, min(pw, x1))
    y0, y1 = max(0, min(ph, y0)), max(0, min(ph, y1))
    if x1 > x0 and y1 > y0:
        arr[y0:y1, x0:x1, 0] = int(col[0])
        arr[y0:y1, x0:x1, 1] = int(col[1])
        arr[y0:y1, x0:x1, 2] = int(col[2])
        arr[y0:y1, x0:x1, 3] = int(alpha)


def _name_seed(name: str) -> int:
    h = 2166136261
    for ch in name:
        h = ((h ^ ord(ch)) * 16777619) & 0xFFFFFFFF
    return h


def idx_to_rgba(idx_map: np.ndarray, pal: np.ndarray, alpha: int = 255) -> np.ndarray:
    """Strictly snaps an integer palette-index grid to crisp discrete RGB colors (ZERO interpolation!)."""
    ph, pw = idx_map.shape
    clamped = np.clip(idx_map, 0, len(pal) - 1)
    out = np.empty((ph, pw, 4), dtype=np.uint8)
    out[..., :3] = pal[clamped]
    out[..., 3] = alpha
    return out


def apply_subtle_ao_clamp(idx_map: np.ndarray, ao: Optional[np.ndarray], threshold: float = 0.36, deep_threshold: float = 0.16) -> np.ndarray:
    """
    Applies baked AO STRICTLY as a crisp discrete crevice step-down in true joint contact pockets,
    NEVER as smooth cloudy gray gradients across open armor plates!
    """
    if ao is None:
        return idx_map
    out = idx_map.copy()
    if ao.shape == idx_map.shape:
        out = np.where(ao < threshold, np.maximum(0, out - 1), out)
        out = np.where(ao < deep_threshold, np.maximum(0, out - 1), out)
    return out


# =============================================================================
# 3. Hand-Crafted Cataclysm Pixel-Art Material Painters
# =============================================================================

def paint_forged_plate(
    pw: int,
    ph: int,
    pal: np.ndarray,
    ao: Optional[np.ndarray] = None,
    *,
    face: str = "north",
    seams: int = 0,
    rivets: bool = True,
    diagonal_sheen: bool = True,
    battle_nicks: bool = True,
    trim_pal: Optional[np.ndarray] = None,
    trim_lip: str = "",
    seed_name: str = "",
    thin_part: bool = False,
) -> np.ndarray:
    """
    Cataclysm / Mowzie's Mobs Hand-Crafted Forged Armor Plate:
      - Discrete 5/6-stop hue-shifted palette (zero smooth airbrush!).
      - Crisp 1px bright top/left bevel & 1px dark bottom/right recessed edge.
      - Subtle 45-degree stepped diagonal brushed-steel metallic sheen band (cluster-based).
      - Overlapping armor plate seams (1px Stop 0 seam + 1px Stop 4 bright lip directly underneath).
      - Corner forged rivets (1px Stop 5 glint + 1px Stop 0 drop shadow).
      - Restrained deterministic battle nicks on large plates.
    """
    n = len(pal)
    hi_edge = min(n - 2, 4)
    glint = n - 1
    body = min(2, n - 2)
    lit = min(3, n - 2)
    seed = _name_seed(seed_name + ":" + face)

    # Start with crisp midtone body (slightly brighter on top faces, slightly deeper on down faces)
    base_idx = lit if face == "up" else (1 if face == "down" else body)
    idx = np.full((ph, pw), base_idx, dtype=np.int32)

    # 1. Stepped diagonal metallic brushed-steel sheen band (the signature Cataclysm metal read!)
    if diagonal_sheen and pw >= 5 and ph >= 5 and not thin_part:
        yy, xx = np.mgrid[0:ph, 0:pw]
        # Clean diagonal band across upper-left-to-center third of the plate
        diag = (xx + yy * 1.15) / float(max(1, pw + ph))
        band_center = 0.28 + ((seed % 7) * 0.03)
        band_w = 0.14
        in_sheen = np.abs(diag - band_center) < band_w
        # Stepped diagonal pixel cluster break so it reads as forged metal, not a laser ruler
        cluster_step = ((xx + yy) % 2 == 0) | (np.abs(diag - band_center) < band_w * 0.62)
        idx = np.where(in_sheen & cluster_step, np.minimum(lit, idx + 1), idx)

        # Secondary faint cool shadow reflection near lower-right corner
        in_cool = diag > 0.78
        idx = np.where(in_cool, np.maximum(1, idx - 1), idx)

    # 2. Subtle vertical subtle relief on tall narrow plates (greaves / vambraces / thighs)
    elif diagonal_sheen and pw >= 4 and ph >= 6:
        cx = pw // 2
        idx[:, max(0, cx - 1):min(pw, cx + 1)] = np.minimum(lit, idx[:, max(0, cx - 1):min(pw, cx + 1)] + 1)
        idx[:, 0] = np.maximum(1, idx[:, 0] - 1)
        idx[:, -1] = np.maximum(1, idx[:, -1] - 1)

    # 3. Subtle baked AO crevice clamp ONLY in real deep joint seams
    if not thin_part:
        idx = apply_subtle_ao_clamp(idx, ao, threshold=0.34, deep_threshold=0.14)

    # 4. Crisp restrained 1px Minecraft pixel-art bevels (top edge catchlight, bottom recessed shadow — ZERO boxy neon frames!)
    if pw >= 3 and ph >= 3:
        idx[0, :] = np.maximum(idx[0, :], lit)
        if pw >= 5:
            idx[0, 1:pw - 1] = hi_edge
        idx[ph - 1, :] = 0
        idx[:, pw - 1] = np.minimum(idx[:, pw - 1], 1)
        idx[0, 0] = lit
        if pw >= 8 and ph >= 8:
            idx[0, 1] = glint
    elif pw >= 2 and ph >= 2:
        idx[0, :] = lit
        idx[ph - 1, :] = 1

    # 5. Overlapping armor plate seam lines (1px dark groove + restrained 1px lit bevel immediately beneath!)
    if seams > 0 and ph >= 8:
        step = max(5, ph // (seams + 1))
        for sy in range(step, ph - 2, step):
            idx[sy, 1:max(2, pw - 1)] = 0
            if sy + 1 < ph - 1:
                idx[sy + 1, 1:max(2, pw - 1)] = lit

    # 6. Restrained forged corner rivets on large armor plates only
    if rivets and pw >= 12 and ph >= 12 and not thin_part:
        for rx in (2, pw - 3):
            for ry in (2, ph - 4):
                if 1 <= rx < pw - 1 and 1 <= ry < ph - 2:
                    idx[ry, rx] = hi_edge
                    idx[ry + 1, rx] = 0

    # 7. Restrained battle-worn edge nicks (1px dark notch paired with 1px bright highlight)
    if battle_nicks and pw >= 12 and ph >= 12 and not thin_part and face in ("north", "south", "east", "west"):
        nx = 3 + (seed % max(1, pw - 6))
        ny = 3 + ((seed >> 5) % max(1, ph - 6))
        if 2 <= nx < pw - 3 and 2 <= ny < ph - 3:
            idx[ny, nx] = 0
            idx[ny + 1, nx + 1] = 0
            idx[ny, nx + 1] = hi_edge
            if nx + 2 < pw - 1:
                idx[ny + 1, nx + 2] = lit

    diff = idx_to_rgba(idx, pal, 255)

    # 8. Optional S-curve gold/bronze trim lip along top or bottom edge
    if trim_pal is not None and trim_lip and ph >= 4:
        t_hi = trim_pal[min(len(trim_pal) - 2, 4)]
        t_md = trim_pal[min(len(trim_pal) - 3, 2)]
        t_dk = trim_pal[0]
        if trim_lip == "top":
            for x in range(pw):
                col = t_hi if ((x + seed) % 5 != 0) else trim_pal[-1]
                set_px(diff, x, 0, col)
                set_px(diff, x, 1, t_md)
                if ph >= 5:
                    set_px(diff, x, 2, t_dk)
        elif trim_lip == "bot":
            for x in range(pw):
                set_px(diff, x, ph - 1, t_dk)
                set_px(diff, x, ph - 2, t_hi if ((x + seed) % 4 != 0) else trim_pal[-1])
                if ph >= 5:
                    set_px(diff, x, ph - 3, t_md)

    return diff


def paint_metallic_gold(
    pw: int,
    ph: int,
    pal: np.ndarray,
    ao: Optional[np.ndarray] = None,
    *,
    face: str = "north",
    verdigris: bool = False,
    seed_name: str = "",
) -> np.ndarray:
    """
    High-contrast S-Curve Metallic Gold / Antique Bronze Painter:
    Uses alternating dark-reflection trough + bright champagne specular band so gold reads
    unmistakably as POLISHED METAL in Minecraft (never flat matte yellow paint!).
    """
    n = len(pal)
    seed = _name_seed(seed_name + ":gold:" + face)
    yy, xx = np.mgrid[0:ph, 0:pw]

    # Sleek, wide single-sweep metallic reflection (avoids noisy zebra-striping on small parts!)
    if pw >= ph:
        t = (xx * 0.72 + yy * 0.35 + (seed % 3)) / max(8.0, float(pw) * 1.15)
    else:
        t = (yy * 0.72 + xx * 0.35 + (seed % 3)) / max(8.0, float(ph) * 1.15)

    phase = np.mod(t, 1.0)
    idx = np.full((ph, pw), 2, dtype=np.int32)
    idx = np.where(phase < 0.20, 1, idx)
    idx = np.where((phase >= 0.20) & (phase < 0.50), 3, idx)
    idx = np.where((phase >= 0.50) & (phase < 0.68), 4, idx)
    idx = np.where((phase >= 0.68) & (phase < 0.76), min(n - 1, 5), idx)
    idx = np.where((phase >= 0.76) & (phase < 0.90), 2, idx)
    idx = np.where(phase >= 0.90, 1, idx)

    if pw >= 3 and ph >= 3:
        idx[0, :] = np.maximum(idx[0, :], 3)
        idx[ph - 1, :] = 0
        idx[:, pw - 1] = np.minimum(idx[:, pw - 1], 1)
    elif ph >= 2:
        idx[0, :] = 3
        idx[ph - 1, :] = 1

    if min(pw, ph) >= 5:
        idx = apply_subtle_ao_clamp(idx, ao, threshold=0.30, deep_threshold=0.12)

    diff = idx_to_rgba(idx, pal, 255)

    # Optional oxidized verdigris patina tucked strictly inside bottom/corner crevices (Eastern bronze!)
    if verdigris and pw >= 5 and ph >= 5:
        for x in range(1, pw - 1):
            if (x + seed) % 4 == 0:
                set_px(diff, x, ph - 2, CAT_VERDIGRIS_PATINA)
        set_px(diff, 1, ph - 2, CAT_VERDIGRIS_PATINA)

    return diff


def paint_eastern_lamellar(
    pw: int,
    ph: int,
    pal: np.ndarray,
    bronze_pal: np.ndarray,
    ao: Optional[np.ndarray] = None,
    *,
    face: str = "north",
    trim_lip: str = "",
    seed_name: str = "",
) -> np.ndarray:
    """
    Authentic Hand-Crafted Eastern Lamellar Scale Armor (青铜玄玉札甲 / 鱼鳞甲):
    Staggered 4x4 rounded armor lamellae with dark bottom crescent, jade midtone,
    crisp top-left catchlight pixel, and antique-bronze lacing cords — transforms flat
    box armor into intricate Cataclysm-tier Eastern warrior craft!
    """
    n = len(pal)
    idx = np.full((ph, pw), 2, dtype=np.int32)

    if pw >= 6 and ph >= 6 and face in ("north", "south", "east", "west"):
        # Restful, high-craft Eastern lamellar plates (clean jade body + subtle dark scale arcs, ZERO noisy polka-dots!)
        tile_w = 4
        tile_h = 3
        for y in range(ph):
            row_id = y // tile_h
            ly = y % tile_h
            x_shift = (tile_w // 2) if (row_id % 2 == 1) else 0
            # Gentle top-to-bottom plate value lift so upper armor catches sky light cleanly
            top_lift = 1 if (y < ph // 3) else 0
            for x in range(pw):
                lx = (x + x_shift) % tile_w
                if ly == 2:
                    # Crisp dark bottom scale seam arc
                    idx[y, x] = 0 if lx in (1, 2) else 1
                elif lx == 0:
                    idx[y, x] = 1
                elif ly == 0:
                    idx[y, x] = min(3, 2 + top_lift) if lx in (1, 2) else 2
                else:  # ly == 1
                    idx[y, x] = min(4, 3 + top_lift) if lx == 1 else (2 + top_lift if lx == 2 else 1)

        idx = apply_subtle_ao_clamp(idx, ao, threshold=0.30, deep_threshold=0.14)
        # Reserve bright Stop 4 catchlight strictly for top armor rim!
        idx[0, :] = np.maximum(idx[0, :], 4)
        idx[ph - 1, :] = 0
        diff = idx_to_rgba(idx, pal, 255)
    else:
        diff = paint_forged_plate(
            pw, ph, pal, ao,
            face=face, rivets=False, battle_nicks=False,
            seed_name=seed_name, thin_part=(min(pw, ph) <= 4),
        )

    # Ornate bronze trim band along top/bottom lip
    if trim_lip and ph >= 4:
        b_hi = bronze_pal[4]
        b_md = bronze_pal[2]
        b_dk = bronze_pal[0]
        if trim_lip == "top":
            for x in range(pw):
                set_px(diff, x, 0, bronze_pal[5] if x % 4 == 1 else b_hi)
                set_px(diff, x, 1, b_md)
                if ph >= 5:
                    set_px(diff, x, 2, b_dk)
        elif trim_lip == "bot":
            for x in range(pw):
                set_px(diff, x, ph - 1, b_dk)
                set_px(diff, x, ph - 2, bronze_pal[5] if x % 4 == 2 else b_hi)
                if ph >= 5:
                    set_px(diff, x, ph - 3, b_md)

    return diff


def paint_pleated_brocade(
    pw: int,
    ph: int,
    cloth_pal: np.ndarray,
    gold_pal: np.ndarray,
    ao: Optional[np.ndarray] = None,
    *,
    face: str = "north",
    style: str = "western",
    heraldry: bool = False,
    tattered: bool = False,
    char_progress: float = 0.0,
    ember_pal: Optional[np.ndarray] = None,
    accent_emis: Optional[RGB] = None,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Crisp Stepped-Pleat Pixel-Art Cloak / Cape / Tabard (ZERO Blur, Culture-Accurate Motifs!):
      - Sharp vertical drapery pleats with clean 2x2 Bayer pixel-art transitions.
      - style='western': Gothic diamond & flame-spear cathedral border + emblem.
      - style='eastern': Authentic Eastern cloud-scroll (云雷纹) border + bamboo-jade medallion
        (ZERO Western Christian crosses on Eastern warriors!).
    """
    n = len(cloth_pal)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    yy, xx = np.mgrid[0:ph, 0:pw]
    if pw >= 4 and face in ("north", "south", "east", "west"):
        # Clean crisp vertical pleat waves quantized through ordered 2x2 Bayer dithering
        freq = max(2.0, pw / 4.5)
        wave = 0.50 + 0.42 * np.sin((xx / max(1.0, float(pw - 1))) * math.pi * freq + 0.4)
        # Subtle top-to-bottom cloth gravity darkening
        wave = wave - 0.14 * (yy / max(1.0, float(ph - 1)))
        # Crisp 2x2 Bayer threshold quantization -> hand-dithered pixel-art cloth texture!
        scaled = np.clip(wave, 0.02, 0.98) * (n - 1)
        base_i = np.floor(scaled).astype(np.int32)
        frac = scaled - base_i
        bayer = BAYER2[yy & 1, xx & 1]
        idx = np.clip(base_i + (frac > bayer).astype(np.int32), 0, n - 1)
    else:
        idx = np.full((ph, pw), 2, dtype=np.int32)

    idx = apply_subtle_ao_clamp(idx, ao, threshold=0.28, deep_threshold=0.12)
    diff = idx_to_rgba(idx, cloth_pal, 255)

    # Culture-accurate embroidered border & central emblem (only on front/back faces)
    if face in ("north", "south") and pw >= 8 and ph >= 8:
        g_hi = gold_pal[4]
        g_md = gold_pal[2]
        g_dk = gold_pal[0]

        if style == "eastern":
            # Authentic Eastern Cloud-Scroll / Key-Fret (云雷回纹) Vertical Border!
            for y in range(1, ph - 2):
                step = y % 4
                # Outer gold line
                set_px(diff, 1, y, g_hi if step in (0, 2) else g_md)
                set_px(diff, pw - 2, y, g_hi if step in (0, 2) else g_md)
                # Inner cloud-fret hooks (回字纹齿)
                if pw >= 12 and step in (0, 1):
                    set_px(diff, 2, y, g_md if step == 0 else g_dk)
                    set_px(diff, pw - 3, y, g_md if step == 0 else g_dk)
            # Authentic Eastern Bamboo-Node & Cloud Medallion (竹节云纹印 — ZERO Western Cross!)
            if heraldry and pw >= 12 and ph >= 10:
                cx, cy = pw // 2, ph // 2
                # Octagonal/diamond cloud medallion ring
                ring_pts = [
                    (0, -3), (1, -3), (-1, -3),
                    (2, -2), (-2, -2), (3, -1), (-3, -1),
                    (3, 0), (-3, 0), (3, 1), (-3, 1),
                    (2, 2), (-2, 2), (0, 3), (1, 3), (-1, 3),
                ]
                for dx, dy in ring_pts:
                    px, py = cx + dx, cy + dy
                    if 2 <= px < pw - 2 and 1 <= py < ph - 2:
                        set_px(diff, px, py, g_hi if dy <= 0 else g_md)
                # Inside medallion: stylized vertical bamboo stalk + 2 angled bamboo leaves!
                for dy in (-2, -1, 0, 1, 2):
                    if 1 <= cy + dy < ph - 2:
                        c = accent_emis if (accent_emis and dy == 0) else g_hi
                        set_px(diff, cx, cy + dy, c)
                        if accent_emis and abs(dy) <= 1:
                            set_px(emis, cx, cy + dy, accent_emis, 210 if dy == 0 else 135)
                # Angled bamboo leaf twigs
                for lx, ly in ((cx + 1, cy - 1), (cx + 2, cy - 2), (cx - 1, cy + 1), (cx - 2, cy)):
                    if 2 <= lx < pw - 2 and 1 <= ly < ph - 2:
                        c = accent_emis if accent_emis else g_hi
                        set_px(diff, lx, ly, c)
                        if accent_emis:
                            set_px(emis, lx, ly, accent_emis, 160)
        else:
            # Western Gothic Cathedral Meander Border + Spear-Diamond Flame Emblem (Alkas)
            for y in range(1, ph - 2):
                set_px(diff, 1, y, g_hi if (y % 3 != 0) else g_md)
                set_px(diff, pw - 2, y, g_hi if (y % 3 != 0) else g_md)
                if pw >= 12 and (y % 4 == 0):
                    set_px(diff, 2, y, g_md)
                    set_px(diff, pw - 3, y, g_md)
            if heraldry and pw >= 10 and ph >= 10:
                cx, cy = pw // 2, ph // 2
                # Gothic diamond sunburst spearhead
                for dy in range(-4, 5):
                    if 1 <= cy + dy < ph - 2:
                        set_px(diff, cx, cy + dy, g_hi if abs(dy) <= 2 else g_md)
                for dx in range(-2, 3):
                    if 2 <= cx + dx < pw - 2:
                        set_px(diff, cx + dx, cy - 1, g_hi)
                for dx, dy in ((-1, -2), (1, -2), (-1, 0), (1, 0)):
                    if 2 <= cx + dx < pw - 2 and 1 <= cy + dy < ph - 2:
                        set_px(diff, cx + dx, cy + dy, g_md)
                if ember_pal is not None:
                    set_px(diff, cx, cy - 1, ember_pal[5])
                    set_px(emis, cx, cy - 1, ember_pal[5], 225)

    # Organic carbonized soot darkening near scorched lower hem (Alkas)
    if char_progress > 0.05 and ph >= 6 and face in ("north", "south", "east", "west"):
        char_start = int(ph * (1.0 - min(0.75, char_progress * 0.65)))
        for y in range(char_start, ph):
            t_char = (y - char_start) / max(1.0, float(ph - char_start))
            for x in range(pw):
                if t_char > BAYER2[y & 1, x & 1] * 0.85:
                    col = CAT_CHARRED_ASH[0] if t_char > 0.65 else CAT_CHARRED_ASH[1]
                    set_px(diff, x, y, col)

    # Crisp tattered / swallowtail cutout hem (zero floating edge slivers!)
    if tattered and ph >= 8:
        if face == "down":
            diff[..., 3] = 0
            emis[..., 3] = 0
        elif face in ("north", "south"):
            for x in range(pw):
                nx = x / max(1.0, float(pw - 1))
                if style == "eastern":
                    # Graceful swallowtail / jagged wind-torn banner notches
                    cut = int(round((ph * 0.24) * (0.25 + 0.75 * abs(math.sin(nx * math.pi * 2.5 + 0.3)))))
                else:
                    cut = int(round((ph * 0.26) * (0.35 + 0.65 * (math.sin(nx * math.pi * 3.5 + 0.5) ** 2))))
                if cut > 0:
                    diff[ph - cut:, x, 3] = 0
                    emis[ph - cut:, x, 3] = 0
                    lip_y = ph - cut - 1
                    if 0 <= lip_y < ph:
                        if ember_pal is not None and char_progress > 0.35 and (x % 3 == 1):
                            c = ember_pal[4] if (x % 6 == 1) else ember_pal[3]
                            set_px(diff, x, lip_y, c)
                            set_px(emis, x, lip_y, c, 215)
                        elif style == "eastern" and accent_emis is not None and (x % 4 == 2):
                            set_px(diff, x, lip_y, gold_pal[3])
                        else:
                            set_px(diff, x, lip_y, cloth_pal[0])
        elif face in ("east", "west"):
            cut_e = int(round(ph * 0.18))
            if cut_e > 0:
                diff[ph - cut_e:, :, 3] = 0
                emis[ph - cut_e:, :, 3] = 0

    return diff, emis


def paint_barbed_ember_feather(
    pw: int,
    ph: int,
    ash_pal: np.ndarray,
    ember_pal: np.ndarray,
    *,
    face: str = "north",
    glow_ratio: float = 0.36,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Cataclysm Ignis-Tier Barbed Seraph Feather:
      - Tapered silhouette with zero detached pixels.
      - Crisp central dark quill shaft (rachis) + angled 2:1 diagonal pixel-art feather barbs.
      - Stepped V-tongue molten orange -> solar gold -> white-hot quill tip glow!
    """
    diff = new_rgba(pw, ph, (0, 0, 0), 0)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    if face == "down":
        return diff, emis
    if face in ("east", "west", "up"):
        # Clean slim side rim matching tapered feather tip
        cut_end = max(1, int(ph * 0.78)) if face in ("east", "west") else ph
        for y in range(cut_end):
            t_y = y / max(1.0, float(ph - 1))
            if t_y > 1.0 - glow_ratio:
                gt = (t_y - (1.0 - glow_ratio)) / max(0.05, glow_ratio)
                e_i = min(len(ember_pal) - 1, 2 + int(gt * 4))
                c = ember_pal[e_i]
                for x in range(pw):
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, 235)
            else:
                c = ash_pal[2] if (y % 3 == 0) else ash_pal[1]
                for x in range(pw):
                    set_px(diff, x, y, c)
        return diff, emis

    cx = (pw - 1) * 0.5
    half_w = max(1.0, pw * 0.5)
    for y in range(ph):
        t_y = y / max(1.0, float(ph - 1))
        # Tapered feather profile: full width at upper 55%, tapering cleanly to sharp point at bottom
        if t_y < 0.12:
            w_frac = 0.65 + 0.35 * (t_y / 0.12)
        elif t_y < 0.55:
            w_frac = 1.0
        else:
            w_frac = max(0.18, 1.0 - ((t_y - 0.55) / 0.45) ** 1.15)
        max_dx = half_w * w_frac
        for x in range(pw):
            dx = abs(x - cx)
            if dx > max_dx:
                continue
            # Occasional 1px natural barb notch on outer rim (never detaches!)
            if dx > max_dx - 0.85 and (y % 5 == 2) and t_y > 0.20 and t_y < 0.82 and pw >= 5:
                continue

            # V-tongue glow distance: flames lick deeper along the outer barbs & white-hot down the quill tip
            v_flame_t = t_y + 0.14 * (dx / max(1.0, half_w))
            if v_flame_t > (1.0 - glow_ratio):
                gt = (v_flame_t - (1.0 - glow_ratio)) / max(0.08, glow_ratio)
                if dx < 0.85 and t_y > (1.0 - glow_ratio * 0.68):
                    c = ember_pal[6]  # White-hot molten quill filament!
                    a = 255
                elif gt > 0.72:
                    c = ember_pal[5]
                    a = 250
                elif gt > 0.48:
                    c = ember_pal[4]
                    a = 235
                elif gt > 0.25:
                    c = ember_pal[3]
                    a = 200
                elif gt > 0.10:
                    c = ember_pal[2]
                    a = 140
                else:
                    c = ember_pal[0]
                    a = 45
                set_px(diff, x, y, c)
                if a > 0:
                    set_px(emis, x, y, c, a)
            else:
                # Crisp hand-painted pixel-art barbs radiating down-outward from dark central quill
                if dx < 0.85:
                    c = ash_pal[0]  # Dark quill shaft
                else:
                    barb_phase = int(round(y - dx * 1.4)) % 3
                    if dx > max_dx - 1.1:
                        c = ash_pal[3]  # Crisp silver-slate feather rim catchlight
                    elif barb_phase == 0:
                        c = ash_pal[2]
                    elif barb_phase == 1:
                        c = ash_pal[1]
                    else:
                        c = ash_pal[3] if (t_y < 0.45 and dx < max_dx * 0.6) else ash_pal[1]
                set_px(diff, x, y, c)

    return diff, emis


def paint_forged_blade_1to1(
    pw: int,
    ph: int,
    blade_pal: np.ndarray,
    *,
    fuller_pal: Optional[np.ndarray] = None,
    glow_pal: Optional[np.ndarray] = None,
    has_fuller: bool = True,
    diagonal_sheen: bool = True,
    edge_nicks: bool = True,
    seed_name: str = "blade",
) -> Tuple[np.ndarray, np.ndarray]:
    """
    True 1:1 Square-Texel Hand-Crafted Sword Blade Painter (NO Stretched Stripes!):
      - Razor-bright honed cutting edge (Stop 4-5) along left & right outer rims.
      - Distinct double-bevel plane contrast (left facet brighter, right facet cooler shadow!).
      - Sweeping 45-degree forged steel sheen bands across the blade length.
      - Recessed dark fuller groove down the center with optional glowing rune/ember vein.
      - Subtle deterministic forged battle nicks along the cutting edge.
    """
    # Auto-handle horizontal blades (e.g., mob_humanoid_fighter weapon_jian lying along Z where pw > ph)
    transposed = False
    if pw > ph and ph >= 3 and pw >= 8:
        pw, ph = ph, pw
        transposed = True

    n = len(blade_pal)
    diff = new_rgba(pw, ph, blade_pal[2], 255)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    seed = _name_seed(seed_name)

    cx = (pw - 1) * 0.5
    half_w = max(1.0, pw * 0.5)

    for y in range(ph):
        ty = y / max(1.0, float(ph - 1))  # 0=tip, 1=guard
        for x in range(pw):
            dx = x - cx
            adx = abs(dx)
            nx = adx / half_w  # 0=center, 1=outer edge

            # Single clean sweeping diagonal steel glint band (no polka-dot repeats on short tapers!)
            sheen_boost = 0
            if diagonal_sheen and ph >= 10:
                s_val = ty + (x / max(1.0, float(pw))) * 0.28
                if 0.34 < s_val < 0.48 or 0.78 < s_val < 0.88:
                    sheen_boost = 1

            # 1. Razor outer cutting edges
            if nx >= 0.78 or x == 0 or x == pw - 1:
                idx = min(n - 1, 4 + (1 if (ty < 0.22 or sheen_boost > 0) else 0))
                set_px(diff, x, y, blade_pal[idx])
            # 2. Central fuller groove / glowing core vein
            elif has_fuller and pw >= 5 and adx <= max(0.6, pw * 0.16) and 1 <= y < ph - 1:
                if glow_pal is not None:
                    g_i = min(len(glow_pal) - 1, (len(glow_pal) - 1) if (adx < 0.45 and ty < 0.45) else (len(glow_pal) - 2))
                    if y % 5 == 0 and adx > 0.35:
                        g_i = max(1, g_i - 2)
                    c = glow_pal[g_i]
                    set_px(diff, x, y, c)
                    set_px(emis, x, y, c, 245)
                elif fuller_pal is not None:
                    f_i = 1 if dx <= 0 else 2
                    set_px(diff, x, y, fuller_pal[min(len(fuller_pal) - 1, f_i)])
                else:
                    set_px(diff, x, y, blade_pal[1])
            # 3. Double-bevel steel main faces (left bevel catches light, right bevel cool shadow)
            else:
                base = 3 if dx < 0 else 2
                if ty < 0.20:
                    base = min(n - 2, base + 1)
                idx = min(n - 1, base + sheen_boost)
                if has_fuller and pw >= 6 and abs(adx - pw * 0.24) < 0.85 and dx > 0:
                    idx = min(n - 1, 4)
                set_px(diff, x, y, blade_pal[idx])

    # Crisp tip glint
    if ph >= 4:
        set_px(diff, pw // 2, 0, blade_pal[-1])
        if pw >= 4:
            set_px(diff, max(0, pw // 2 - 1), 0, blade_pal[-2])

    # Subtle forged edge battle nicks (1px dark notch + 1px glint)
    if edge_nicks and pw >= 6 and ph >= 14:
        nick_y1 = int(ph * 0.32) + (seed % 3)
        nick_y2 = int(ph * 0.68) + ((seed >> 3) % 3)
        if 2 <= nick_y1 < ph - 2:
            set_px(diff, 0, nick_y1, blade_pal[0])
            set_px(diff, 1, nick_y1, blade_pal[1])
            set_px(diff, 0, nick_y1 - 1, blade_pal[-1])
        if 2 <= nick_y2 < ph - 2:
            set_px(diff, pw - 1, nick_y2, blade_pal[0])
            set_px(diff, pw - 2, nick_y2, blade_pal[1])
            set_px(diff, pw - 1, nick_y2 + 1, blade_pal[-1])

    if transposed:
        diff = np.transpose(diff, (1, 0, 2)).copy()
        emis = np.transpose(emis, (1, 0, 2)).copy()

    return diff, emis


def paint_leather_wrap_1to1(pw: int, ph: int, leather_pal: np.ndarray) -> np.ndarray:
    """Crisp 1:1 diagonal stitched leather grip wrapping (zero blur!)."""
    diff = new_rgba(pw, ph, leather_pal[2], 255)
    for y in range(ph):
        for x in range(pw):
            band = (x + y * 2) % 5
            if band == 0:
                idx = 0  # deep wrap seam
            elif band == 1:
                idx = 3  # raised leather edge highlight
            elif band == 2:
                idx = 2  # leather body
            elif band == 3:
                idx = 2 if (x > 0 and x < pw - 1) else 1
            else:
                idx = 1  # tucked wrap shadow
            # Subtle cylindrical cross-wrap darkening at outer edges
            if pw >= 4 and (x == 0 or x == pw - 1):
                idx = max(0, idx - 1)
            set_px(diff, x, y, leather_pal[min(len(leather_pal) - 1, idx)])
    return diff


def paint_faceted_gem_1to1(pw: int, ph: int, gem_pal: np.ndarray) -> Tuple[np.ndarray, np.ndarray]:
    """Crisp diamond-faceted jewel with razor specular sparkle."""
    n = len(gem_pal)
    diff = new_rgba(pw, ph, gem_pal[2], 255)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    cx, cy = (pw - 1) * 0.5, (ph - 1) * 0.5
    for y in range(ph):
        for x in range(pw):
            dx = (x - cx) / max(1.0, pw * 0.5)
            dy = (y - cy) / max(1.0, ph * 0.5)
            d = abs(dx) + abs(dy)
            if d > 1.15:
                idx = 0
            elif dx <= 0 and dy <= 0 and d < 0.65:
                idx = n - 1  # bright top-left specular facet!
            elif d < 0.55:
                idx = n - 2
            elif dx < 0 or dy < 0:
                idx = max(1, n - 3)
            else:
                idx = 1
            c = gem_pal[idx]
            set_px(diff, x, y, c)
            if idx >= n - 2:
                set_px(emis, x, y, c, 210 if idx == n - 1 else 130)
    return diff, emis
