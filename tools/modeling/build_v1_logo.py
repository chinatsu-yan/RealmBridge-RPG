#!/usr/bin/env python3
"""
build_v1_logo.py — RealmBridge RPG V1.0.0 Cataclysm Pixel-Art Mod List Banner Logo

Generates src/main/resources/logo.png (512x256 RGBA):
  - Hand-crafted at 256x128 native crisp pixel art and nearest-neighbor upscaled 2x -> 512x256
    (ZERO smooth blur, ZERO anti-aliased fuzzy edges, strict Cataclysm discrete hue-shifted palettes!)
  - Deep Starwave midnight-navy ornate bevel frame:
      * Left side: Western Gothic antique-gold corner spires, rivets & ember accents
      * Right side: Eastern jade-cyan cloud-scroll (云雷纹) corners & verdigris-bronze filigree
  - Center emblem: Western Golden Paladin Greatsword crossed with Eastern Jade Taixu Lotus Jian
    in front of a glowing amethyst & antique-gold Starwave Astrolabe Ring
  - Razor-sharp custom pixel-art beveled title "REALMBRIDGE RPG" + subtitle "SWORD & SORCERY  ×  XUANHUAN"
"""

from __future__ import annotations

import math
import sys
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

import numpy as np
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))

from cataclysm_pixel_art import (
    BAYER2,
    CAT_AGED_BRONZE,
    CAT_ANTIQUE_GOLD,
    CAT_CINNABAR,
    CAT_DARK_STEEL,
    CAT_EMBER,
    CAT_JADE_EMIS,
    CAT_JADE_LAMELLAR,
    CAT_SAPPHIRE,
    CAT_SILVER_BLADE,
    CAT_VERDIGRIS_PATINA,
    fill_rect,
    new_rgba,
    palette_arr,
    set_px,
)

OUT_LOGO = REPO_ROOT / "src" / "main" / "resources" / "logo.png"

# Curated Starwave & Amethyst Discrete Palettes
STARWAVE_BG = palette_arr([
    "#0D101B",  # 0: deep midnight void
    "#131727",  # 1: dark Starwave navy
    "#1B2136",  # 2: Starwave midnight indigo
    "#262E4A",  # 3: lifted slate-indigo center glow
    "#353E62",  # 4: central cosmic highlight
])

AMETHYST_RING = palette_arr([
    "#27164E",  # 0: deep royal violet
    "#4B2A8F",  # 1: rich amethyst shadow
    "#7B4ED4",  # 2: vibrant Starwave amethyst
    "#AE84FA",  # 3: bright lavender glow
    "#E4D4FF",  # 4: luminous crystal edge
    "#FAF6FF",  # 5: pinpoint star glint
])

MOON_TEXT = palette_arr([
    "#6B7B94",
    "#A6B8CE",
    "#DCE8F6",
    "#F6FAFF",
])

OUTLINE_INDIGO = (12, 14, 24)


# =============================================================================
# Crisp 5x7 Pixel Font (Every Glyph Hand-Crafted, Zero Blurry TTF Antialiasing!)
# =============================================================================

FONT_5X7: Dict[str, List[str]] = {
    "A": ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    "B": ["11110", "10001", "10001", "11110", "10001", "10001", "11110"],
    "C": ["01111", "10000", "10000", "10000", "10000", "10000", "01111"],
    "D": ["11110", "10001", "10001", "10001", "10001", "10001", "11110"],
    "E": ["11111", "10000", "10000", "11110", "10000", "10000", "11111"],
    "F": ["11111", "10000", "10000", "11110", "10000", "10000", "10000"],
    "G": ["01111", "10000", "10000", "10111", "10001", "10001", "01110"],
    "H": ["10001", "10001", "10001", "11111", "10001", "10001", "10001"],
    "I": ["111", "010", "010", "010", "010", "010", "111"],
    "L": ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
    "M": ["10001", "11011", "10101", "10101", "10001", "10001", "10001"],
    "N": ["10001", "11001", "10101", "10011", "10001", "10001", "10001"],
    "O": ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    "P": ["11110", "10001", "10001", "11110", "10000", "10000", "10000"],
    "R": ["11110", "10001", "10001", "11110", "10100", "10010", "10001"],
    "S": ["01111", "10000", "10000", "01110", "00001", "00001", "11110"],
    "U": ["10001", "10001", "10001", "10001", "10001", "10001", "01110"],
    "W": ["10001", "10001", "10001", "10101", "10101", "11011", "10001"],
    "X": ["10001", "10001", "01010", "00100", "01010", "10001", "10001"],
    "Y": ["10001", "10001", "01010", "00100", "00100", "00100", "00100"],
    "&": ["01100", "10010", "10100", "01000", "10101", "10010", "01101"],
    "×": ["00000", "10001", "01010", "00100", "01010", "10001", "00000"],
    " ": ["000", "000", "000", "000", "000", "000", "000"],
}


def measure_text_px(text: str, scale: int = 1, spacing: int = 1) -> int:
    w = 0
    for i, ch in enumerate(text):
        g = FONT_5X7[ch]
        w += len(g[0]) * scale + (spacing * scale if i < len(text) - 1 else 0)
    return w


def draw_pixel_text(
    arr: np.ndarray,
    text: str,
    x_center: int,
    y_top: int,
    scale: int,
    spacing: int,
    row_colors: Sequence[Tuple[int, int, int]],
    outline_col: Tuple[int, int, int] = OUTLINE_INDIGO,
    shadow_offset: Tuple[int, int] = (0, 2),
) -> None:
    """Render crisp beveled pixel-art lettering with dark indigo outline & grounded drop shadow."""
    total_w = measure_text_px(text, scale=scale, spacing=spacing)
    x0 = x_center - total_w // 2
    mask = np.zeros((arr.shape[0], arr.shape[1]), dtype=bool)
    color_idx = np.zeros((arr.shape[0], arr.shape[1]), dtype=np.int32)

    cx = x0
    for ch in text:
        g = FONT_5X7[ch]
        gh = len(g)
        gw = len(g[0])
        for ry in range(gh):
            for rx in range(gw):
                if g[ry][rx] == "1":
                    for sy in range(scale):
                        for sx in range(scale):
                            px = cx + rx * scale + sx
                            py = y_top + ry * scale + sy
                            if 0 <= px < arr.shape[1] and 0 <= py < arr.shape[0]:
                                mask[py, px] = True
                                # Vertical metallic bevel index mapped to row_colors
                                frac = (ry * scale + sy) / max(1.0, float(gh * scale - 1))
                                ci = min(len(row_colors) - 1, int(round(frac * (len(row_colors) - 1))))
                                color_idx[py, px] = ci
        cx += (gw + spacing) * scale

    H, W = arr.shape[:2]
    # 1. Grounded drop shadow
    sdx, sdy = shadow_offset
    for y in range(H):
        for x in range(W):
            if mask[y, x]:
                sx, sy = x + sdx, y + sdy
                if 0 <= sx < W and 0 <= sy < H:
                    arr[sy, sx, :3] = (8, 9, 16)
                    arr[sy, sx, 3] = 255
    # 2. Crisp 1px 8-connected outline around letters
    for y in range(H):
        for x in range(W):
            if mask[y, x]:
                for oy in (-1, 0, 1):
                    for ox in (-1, 0, 1):
                        if ox == 0 and oy == 0:
                            continue
                        nx, ny = x + ox, y + oy
                        if 0 <= nx < W and 0 <= ny < H and not mask[ny, nx]:
                            arr[ny, nx, :3] = outline_col
                            arr[ny, nx, 3] = 255
    # 3. Crisp metallic-shaded glyph fill + top 1px catchlight
    for y in range(H):
        for x in range(W):
            if mask[y, x]:
                c = row_colors[color_idx[y, x]]
                set_px(arr, x, y, c, 255)


# =============================================================================
# Pixel-Art Drawing Primitives for the Dual-Realm Banner
# =============================================================================

def draw_thick_line(arr: np.ndarray, x0: float, y0: float, x1: float, y1: float, r: float, col) -> None:
    dist = max(1, int(math.ceil(math.hypot(x1 - x0, y1 - y0) * 2.0)))
    for i in range(dist + 1):
        t = i / dist
        cx, cy = x0 + (x1 - x0) * t, y0 + (y1 - y0) * t
        for py in range(int(math.floor(cy - r)), int(math.ceil(cy + r)) + 1):
            for px in range(int(math.floor(cx - r)), int(math.ceil(cx + r)) + 1):
                if (px - cx) ** 2 + (py - cy) ** 2 <= (r + 0.25) ** 2:
                    set_px(arr, px, py, col, 255)


def draw_star_sparkle(arr: np.ndarray, cx: int, cy: int, rad: int, col_core, col_arm) -> None:
    set_px(arr, cx, cy, col_core)
    for d in range(1, rad + 1):
        c = col_core if d == 1 else col_arm
        set_px(arr, cx - d, cy, c)
        set_px(arr, cx + d, cy, c)
        set_px(arr, cx, cy - d, c)
        set_px(arr, cx, cy + d, c)


def draw_crossed_sword_and_jian(arr: np.ndarray, cx: int, cy: int) -> None:
    """
    Centerpiece Dual-Realm Crossed Weapons (aligned with Left=West / Right=East!):
      - Eastern Jade Taixu Lotus Jian: bottom-left -> top-right (blade gleams in Eastern jade half!)
      - Western Golden Paladin Greatsword: bottom-right -> top-left (blade gleams in Western gold half!)
    Painted with crisp 1px dark indigo outlines & Cataclysm 5/6-stop metallic shading!
    """
    W, H = arr.shape[1], arr.shape[0]
    layer = np.zeros((H, W, 4), dtype=np.uint8)

    # --- A. Eastern Jade Taixu Lotus Jian (drawn behind at crossing: bottom-left -> top-right, blade on EAST!) ---
    jx0, jy0 = float(cx - 26), float(cy + 25)
    jx1, jy1 = float(cx + 35), float(cy - 36)
    jdx, jdy = jx1 - jx0, jy1 - jy0
    jlen = math.hypot(jdx, jdy)
    ux, uy = jdx / jlen, jdy / jlen      # along blade toward tip (top-right)
    px, py = -uy, ux                      # perpendicular

    # Slender jade-steel blade body (t = 0.24 .. 1.0)
    steps = int(jlen * 2.5)
    for i in range(steps + 1):
        t = i / steps
        if t < 0.24:
            continue
        bx = jx0 + jdx * t
        by = jy0 + jdy * t
        hw = 2.7 if t < 0.84 else max(0.4, 2.7 * (1.0 - (t - 0.84) / 0.16))
        for off_i in range(-5, 6):
            off = off_i * 0.62
            if abs(off) <= hw:
                sx, sy = int(round(bx + px * off)), int(round(by + py * off))
                if abs(off) < 0.78 and t < 0.88:
                    c = CAT_JADE_EMIS[4] if (int(t * 24) % 4 == 0) else CAT_JADE_EMIS[3]
                elif abs(off) > hw - 0.88:
                    c = CAT_SILVER_BLADE[5] if off < 0 else CAT_SILVER_BLADE[4]
                else:
                    c = CAT_JADE_LAMELLAR[3] if off < 0 else CAT_JADE_LAMELLAR[2]
                set_px(layer, sx, sy, c)

    # Eastern Lotus Bronze/Gold Guard at t=0.24 (graceful upturned petals!)
    gx, gy = jx0 + jdx * 0.24, jy0 + jdy * 0.24
    for s in (-1, 1):
        for k in range(1, 10):
            wx = gx + px * (s * k * 0.82) + ux * (k * k * 0.045)
            wy = gy + py * (s * k * 0.82) + uy * (k * k * 0.045)
            c = CAT_AGED_BRONZE[4] if k < 6 else CAT_ANTIQUE_GOLD[4]
            draw_thick_line(layer, wx, wy, wx, wy, 0.9 if k < 7 else 0.55, c)
    draw_thick_line(layer, gx, gy, gx, gy, 2.2, CAT_JADE_EMIS[3])
    set_px(layer, int(round(gx)), int(round(gy)), CAT_JADE_EMIS[4])

    # Jian Hilt (t = 0.04 .. 0.22) + Flowing Cinnabar Silk Sword Tassel
    for i in range(int(jlen * 0.45)):
        t = 0.05 + (i / (jlen * 0.45)) * 0.18
        hx, hy = jx0 + jdx * t, jy0 + jdy * t
        c = CAT_DARK_STEEL[2] if (i % 3 != 0) else CAT_AGED_BRONZE[3]
        draw_thick_line(layer, hx, hy, hx, hy, 1.0, c)
    pom_x, pom_y = jx0 + jdx * 0.04, jy0 + jdy * 0.04
    draw_thick_line(layer, pom_x, pom_y, pom_x, pom_y, 1.8, CAT_AGED_BRONZE[4])
    draw_thick_line(layer, pom_x - 1, pom_y + 1, pom_x - 7, pom_y + 5, 0.8, CAT_CINNABAR[3])
    draw_thick_line(layer, pom_x - 7, pom_y + 5, pom_x - 10, pom_y + 2, 0.5, CAT_CINNABAR[4])

    # --- B. Western Golden Paladin Greatsword (bottom-right -> top-left, blade gleaming on WEST, IN FRONT!) ---
    sx0, sy0 = float(cx + 26), float(cy + 25)
    sx1, sy1 = float(cx - 35), float(cy - 36)
    sdx, sdy = sx1 - sx0, sy1 - sy0
    slen = math.hypot(sdx, sdy)
    sux, suy = sdx / slen, sdy / slen
    spx, spy = -suy, sux

    # Broad double-bevel Paladin Greatsword blade (t = 0.24 .. 1.0)
    for i in range(steps + 1):
        t = i / steps
        if t < 0.24:
            continue
        bx = sx0 + sdx * t
        by = sy0 + sdy * t
        hw = 3.9 if t < 0.80 else max(0.5, 3.9 * (1.0 - (t - 0.80) / 0.20))
        for off_i in range(-6, 7):
            off = off_i * 0.65
            if abs(off) <= hw:
                px_i, py_i = int(round(bx + spx * off)), int(round(by + spy * off))
                if abs(off) < 1.0 and t < 0.82:
                    # Radiant antique-gold solar fuller channel!
                    c = CAT_ANTIQUE_GOLD[5] if (int(t * 20) % 4 == 0) else CAT_ANTIQUE_GOLD[3]
                elif abs(off) > hw - 0.9:
                    c = CAT_SILVER_BLADE[5] if off > 0 else CAT_SILVER_BLADE[4]
                else:
                    c = CAT_SILVER_BLADE[3] if off > 0 else CAT_SILVER_BLADE[2]
                set_px(layer, px_i, py_i, c)

    # Swept Winged Cathedral Gold Crossguard at t = 0.24 + Sapphire Jewel Boss!
    cgx, cgy = sx0 + sdx * 0.24, sy0 + sdy * 0.24
    for s in (-1, 1):
        for k in range(1, 12):
            wx = cgx + spx * (s * k * 0.88) + sux * (k * k * 0.035)
            wy = cgy + spy * (s * k * 0.88) + suy * (k * k * 0.035)
            c = CAT_ANTIQUE_GOLD[4] if (k % 3 != 0) else CAT_ANTIQUE_GOLD[2]
            draw_thick_line(layer, wx, wy, wx, wy, 1.3 if k < 8 else 0.9, c)
    draw_thick_line(layer, cgx, cgy, cgx, cgy, 2.7, CAT_ANTIQUE_GOLD[3])
    draw_thick_line(layer, cgx, cgy, cgx, cgy, 1.6, CAT_SAPPHIRE[3])
    set_px(layer, int(round(cgx)) - 1, int(round(cgy)) - 1, CAT_SAPPHIRE[5])

    # Stitched Crimson-Leather Grip & Diamond Gold Pommel
    for i in range(int(slen * 0.45)):
        t = 0.05 + (i / (slen * 0.45)) * 0.18
        hx, hy = sx0 + sdx * t, sy0 + sdy * t
        c = CAT_CINNABAR[1] if (i % 3 != 0) else CAT_ANTIQUE_GOLD[3]
        draw_thick_line(layer, hx, hy, hx, hy, 1.25, c)
    spom_x, spom_y = sx0 + sdx * 0.035, sy0 + sdy * 0.035
    draw_thick_line(layer, spom_x, spom_y, spom_x, spom_y, 2.2, CAT_ANTIQUE_GOLD[4])
    set_px(layer, int(round(spom_x)), int(round(spom_y)), CAT_SAPPHIRE[4])

    # Add crisp 1px dark indigo silhouette outline strictly around weapon layer & composite!
    mask = layer[..., 3] > 20
    for y in range(H):
        for x in range(W):
            if not mask[y, x]:
                for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nx, ny = x + ox, y + oy
                    if 0 <= nx < W and 0 <= ny < H and mask[ny, nx]:
                        set_px(arr, x, y, OUTLINE_INDIGO, 255)
                        break
    for y in range(H):
        for x in range(W):
            if mask[y, x]:
                arr[y, x] = layer[y, x]


def build_logo_256x128() -> Image.Image:
    W, H = 256, 128
    arr = new_rgba(W, H, (0, 0, 0), 0)
    cx, cy = W // 2, H // 2 - 4  # center of astrolabe & crossed blades

    # 1. Deep Starwave Midnight-Navy Backdrop (Ordered 2x2 Bayer Pixel Dither — ZERO smooth blur!)
    yy, xx = np.mgrid[0:H, 0:W]
    rad_n = np.hypot((xx - cx) / 118.0, (yy - cy) / 60.0)
    # Subtle warm ember aura far-left & spectral jade aura far-right inside the Starwave navy!
    bg_v = np.clip(1.0 - rad_n * 0.85, 0.0, 1.0) * (len(STARWAVE_BG) - 1)
    bi = np.floor(bg_v).astype(np.int32)
    bf = bg_v - bi
    b_idx = np.clip(bi + (bf > BAYER2[yy & 1, xx & 1]).astype(np.int32), 0, len(STARWAVE_BG) - 1)
    arr[..., :3] = STARWAVE_BG[b_idx]
    arr[..., 3] = 255

    # Subtle dual-realm horizon pixel accents (warm amber-crimson left, cool cyan-jade right)
    for y in range(6, H - 6):
        for x in range(6, W - 6):
            # Faint Bayer-dithered dual-realm mist glow on outer flanks
            if x < 92:
                d_l = math.hypot((x - 36.0) / 52.0, (y - 64.0) / 46.0)
                if d_l < 0.85 and (1.0 - d_l) * 0.55 > BAYER2[y & 1, x & 1]:
                    set_px(arr, x, y, (38, 22, 34))
            elif x > W - 92:
                d_r = math.hypot((x - (W - 36.0)) / 52.0, (y - 64.0) / 46.0)
                if d_r < 0.85 and (1.0 - d_r) * 0.55 > BAYER2[y & 1, x & 1]:
                    set_px(arr, x, y, (18, 42, 48))

    # Crisp pixel starlight sparkles across Starwave sky
    stars = [
        (24, 22, 2), (48, 34, 1), (66, 18, 2), (32, 96, 1), (58, 102, 2),
        (190, 20, 2), (212, 36, 1), (232, 24, 2), (202, 100, 2), (226, 94, 1),
        (96, 16, 1), (162, 18, 1), (86, 108, 1), (172, 106, 1),
    ]
    for sx, sy, sr in stars:
        is_east = sx > cx
        c_core = CAT_JADE_EMIS[4] if is_east else CAT_ANTIQUE_GOLD[5]
        c_arm = CAT_JADE_EMIS[2] if is_east else AMETHYST_RING[3]
        draw_star_sparkle(arr, sx, sy, sr, c_core, c_arm)

    # 2. Glowing Amethyst & Antique-Gold Starwave Astrolabe Ring behind the Crossed Weapons!
    r_outer = 44.0
    r_mid = 36.0
    r_inner = 27.0
    for y in range(H):
        for x in range(W):
            dx, dy = x - cx, y - cy
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            # Soft Bayer amethyst aura halo around ring
            if abs(r - 36.0) < 9.5:
                glow = (1.0 - abs(r - 36.0) / 9.5) * 0.65
                if glow > BAYER2[y & 1, x & 1]:
                    set_px(arr, x, y, AMETHYST_RING[1] if glow > 0.35 else AMETHYST_RING[0])
            # Crisp glowing amethyst outer ring + antique-gold inner astrolabe ring
            if abs(r - r_outer) <= 1.25:
                # Left half gold-tinted, right half jade-tinted transition via amethyst!
                seg = int(((ang + math.pi) / (2.0 * math.pi)) * 24) % 2
                col = AMETHYST_RING[4] if seg == 0 else AMETHYST_RING[2]
                set_px(arr, x, y, col)
            elif abs(r - r_mid) <= 1.55:
                col = CAT_ANTIQUE_GOLD[4] if (y < cy) else CAT_ANTIQUE_GOLD[2]
                if abs(r - r_mid) < 0.65:
                    col = CAT_ANTIQUE_GOLD[5] if (x + y) % 5 == 0 else CAT_ANTIQUE_GOLD[3]
                set_px(arr, x, y, col)
            elif abs(r - r_inner) <= 0.95:
                col = CAT_JADE_EMIS[3] if dx > 0 else CAT_EMBER[4]
                set_px(arr, x, y, col)

    # 8 Cardinal & Diagonal Astrolabe Compass Spikes (Gold & Amethyst)
    for k in range(8):
        th = k * (math.pi / 4.0)
        r0 = r_inner + 1.0
        r1 = r_outer + (5.5 if k % 2 == 0 else 2.5)
        col = CAT_ANTIQUE_GOLD[4] if k % 2 == 0 else AMETHYST_RING[3]
        draw_thick_line(arr, cx + r0 * math.cos(th), cy + r0 * math.sin(th),
                        cx + r1 * math.cos(th), cy + r1 * math.sin(th), 0.55, col)

    # 3. Crossed Paladin Dawnbreaker Greatsword & Taixu Azure-Lotus Jian!
    draw_crossed_sword_and_jian(arr, cx, cy)

    # 4. Ornate Dual-Realm Starwave Frame (Beveled Steel + Western Gold Left / Eastern Jade-Cloud Right!)
    for y in range(H):
        for x in range(W):
            d = min(x, y, W - 1 - x, H - 1 - y)
            corner_d = min(x, W - 1 - x) + min(y, H - 1 - y)
            if corner_d <= 2:
                arr[y, x] = (0, 0, 0, 0)  # Clean 2px chamfered banner corners!
                continue
            is_east = x >= cx
            if d == 0:
                set_px(arr, x, y, OUTLINE_INDIGO)
            elif d == 1:
                if is_east:
                    c = CAT_JADE_EMIS[3] if (y == 1 or x == W - 2) else CAT_AGED_BRONZE[3]
                else:
                    c = CAT_ANTIQUE_GOLD[4] if (y == 1 or x == 1) else CAT_ANTIQUE_GOLD[2]
                set_px(arr, x, y, c)
            elif d == 2:
                set_px(arr, x, y, CAT_DARK_STEEL[2] if (y == 2 or x == 2) else CAT_DARK_STEEL[0])
            elif d == 3:
                if is_east:
                    set_px(arr, x, y, CAT_AGED_BRONZE[2] if (x + y) % 4 != 0 else CAT_JADE_EMIS[2])
                else:
                    set_px(arr, x, y, CAT_ANTIQUE_GOLD[2] if (x + y) % 4 != 0 else CAT_ANTIQUE_GOLD[4])
            elif d == 4:
                set_px(arr, x, y, OUTLINE_INDIGO)

    # Left Western Gothic Gold Corner Spires, Filigree & Ember Rivets (Top-Left & Bottom-Left)
    for oy_sign, by in ((1, 5), (-1, H - 6)):
        for k in range(20):
            set_px(arr, 5 + k, by, CAT_ANTIQUE_GOLD[4 if k % 3 != 0 else 5])
            set_px(arr, 5 + k, by + oy_sign, CAT_ANTIQUE_GOLD[1])
        for k in range(15):
            set_px(arr, 5, by + oy_sign * k, CAT_ANTIQUE_GOLD[4 if k % 3 != 0 else 5])
            set_px(arr, 6, by + oy_sign * k, CAT_ANTIQUE_GOLD[1])
        # Gothic stepped gold filigree crest & glowing ember jewel
        filigree = [(2, 2), (3, 2), (4, 2), (5, 2), (2, 3), (2, 4), (2, 5), (5, 3), (3, 5), (4, 4), (5, 5), (6, 4), (4, 6)]
        for fx, fy in filigree:
            set_px(arr, 6 + fx, by + oy_sign * fy, CAT_ANTIQUE_GOLD[4] if (fx + fy) % 2 == 0 else CAT_ANTIQUE_GOLD[2])
        set_px(arr, 9, by + oy_sign * 3, CAT_EMBER[4])
        set_px(arr, 10, by + oy_sign * 3, CAT_EMBER[3])
        set_px(arr, 9, by + oy_sign * 4, CAT_EMBER[3])

    # Right Eastern Jade-Cyan Cloud-Scroll (云雷纹) Corners (Top-Right & Bottom-Right)
    for oy_sign, by in ((1, 5), (-1, H - 6)):
        for k in range(20):
            set_px(arr, W - 6 - k, by, CAT_JADE_EMIS[3 if k % 4 != 0 else 4])
            set_px(arr, W - 6 - k, by + oy_sign, CAT_AGED_BRONZE[2])
        for k in range(15):
            set_px(arr, W - 6, by + oy_sign * k, CAT_JADE_EMIS[3 if k % 4 != 0 else 4])
            set_px(arr, W - 7, by + oy_sign * k, CAT_AGED_BRONZE[2])
        # Authentic Eastern Cloud-Key-Fret Spiral (回字纹) tucked neatly in right corners!
        spiral = [(2, 2), (3, 2), (4, 2), (5, 2), (6, 2), (6, 3), (6, 4), (6, 5), (5, 5), (4, 5), (4, 4), (2, 4), (2, 5), (2, 6)]
        for sx, sy in spiral:
            set_px(arr, W - 7 - sx, by + oy_sign * sy, CAT_JADE_EMIS[3] if (sx + sy) % 2 == 0 else CAT_VERDIGRIS_PATINA)

    # 5. Sleek Feathered Tapered Dark Ribbon Behind Title & Subtitle (Zero Hard Box Edges!)
    # Main title ribbon (y = 43..67) + narrower subtitle ribbon (y = 77..90)
    for y in range(42, 69):
        vy = 1.0 - abs(y - 55.0) / 14.5
        for x in range(22, W - 22):
            vx = min(x - 22, (W - 23) - x) / 28.0
            strength = max(0.0, min(1.0, vx)) * max(0.0, min(1.0, vy * 1.45))
            if strength > BAYER2[y & 1, x & 1] * 0.90:
                factor = 0.36 + 0.34 * (1.0 - strength)
                cur = arr[y, x, :3].astype(np.float32) * factor
                arr[y, x, :3] = np.clip(np.round(cur), 8, 255).astype(np.uint8)
    for y in range(76, 92):
        vy = 1.0 - abs(y - 83.5) / 8.5
        for x in range(38, W - 38):
            vx = min(x - 38, (W - 39) - x) / 24.0
            strength = max(0.0, min(1.0, vx)) * max(0.0, min(1.0, vy * 1.5))
            if strength > BAYER2[y & 1, x & 1] * 0.88:
                factor = 0.34 + 0.36 * (1.0 - strength)
                cur = arr[y, x, :3].astype(np.float32) * factor
                arr[y, x, :3] = np.clip(np.round(cur), 8, 255).astype(np.uint8)

    # Thin horizontal antique-gold / cyan-jade split divider line below main title!
    div_y = 71
    for x in range(34, W - 34):
        c = CAT_ANTIQUE_GOLD[4] if x < cx else CAT_JADE_EMIS[3]
        if abs(x - cx) <= 3:
            c = CAT_ANTIQUE_GOLD[5]
        set_px(arr, x, div_y, c)
        set_px(arr, x, div_y + 1, OUTLINE_INDIGO)
    # Center divider diamond with amethyst star core
    for dy, dx_r in ((-2, 0), (-1, 1), (0, 2), (1, 1), (2, 0)):
        for dx in range(-dx_r, dx_r + 1):
            set_px(arr, cx + dx, div_y + dy, AMETHYST_RING[4] if (dx == 0 and dy == 0) else CAT_ANTIQUE_GOLD[4])

    # 6. Razor-Sharp Beveled Pixel Title & Dual-Realm Tinted Subtitle!
    # Main Title: "REALMBRIDGE RPG" at scale=2 (10x14 crisp metallic antique-gold beveled pixel letters!)
    gold_title_grad = [
        CAT_ANTIQUE_GOLD[5],
        CAT_ANTIQUE_GOLD[5],
        CAT_ANTIQUE_GOLD[4],
        CAT_ANTIQUE_GOLD[3],
        CAT_ANTIQUE_GOLD[2],
        CAT_ANTIQUE_GOLD[1],
    ]
    draw_pixel_text(arr, "REALMBRIDGE RPG", cx, 48, scale=2, spacing=1, row_colors=gold_title_grad, shadow_offset=(0, 2))

    # Subtitle: "SWORD & SORCERY × XUANHUAN" with subtle Western ivory-gold / Amethyst × / Eastern jade-moon tint!
    sub_full = "SWORD & SORCERY × XUANHUAN"
    sub_left = "SWORD & SORCERY"
    sub_mid = " × "
    sub_right = "XUANHUAN"
    total_sub_w = measure_text_px(sub_full, scale=1, spacing=1)
    left_w = measure_text_px(sub_left, scale=1, spacing=1)
    mid_w = measure_text_px(sub_mid, scale=1, spacing=1)
    right_w = measure_text_px(sub_right, scale=1, spacing=1)
    sub_x0 = cx - total_sub_w // 2
    sub_y = 80
    west_sub_grad = [(252, 244, 218), (242, 224, 174), (218, 192, 134), (176, 146, 94)]
    mid_sub_grad = [AMETHYST_RING[5], AMETHYST_RING[4], AMETHYST_RING[3], AMETHYST_RING[2]]
    east_sub_grad = [(232, 255, 252), (186, 246, 240), (132, 218, 214), (86, 172, 176)]
    draw_pixel_text(arr, sub_left, sub_x0 + left_w // 2, sub_y, scale=1, spacing=1, row_colors=west_sub_grad, shadow_offset=(0, 1))
    draw_pixel_text(arr, "×", sub_x0 + left_w + 1 + mid_w // 2, sub_y, scale=1, spacing=1, row_colors=mid_sub_grad, shadow_offset=(0, 1))
    draw_pixel_text(arr, sub_right, sub_x0 + total_sub_w - right_w // 2, sub_y, scale=1, spacing=1, row_colors=east_sub_grad, shadow_offset=(0, 1))

    # Crisp 2x exact integer nearest-neighbor upscale -> 512x256 RGBA!
    img_256 = Image.fromarray(arr, mode="RGBA")
    return img_256.resize((512, 256), Image.NEAREST)


def main() -> int:
    print("[Logo] Painting 256x128 Cataclysm pixel-art dual-realm banner -> 512x256 RGBA...")
    img = build_logo_256x128()
    OUT_LOGO.parent.mkdir(parents=True, exist_ok=True)
    img.save(OUT_LOGO, format="PNG", optimize=True)
    assert img.size == (512, 256) and img.mode == "RGBA"
    print(f"[PASS] Saved {OUT_LOGO} ({img.size[0]}x{img.size[1]} {img.mode}, {OUT_LOGO.stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
