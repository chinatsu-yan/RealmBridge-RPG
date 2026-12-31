#!/usr/bin/env python3
"""
build_v1_weapons_vfx.py — RealmBridge RPG V1 Complete Asset Production Pipeline
(MC 26.1.2 / NeoForge 26.1.2 Compliant — Local Python + Pillow + NumPy, Zero GPU Contention)

Produces & Validates:
  1. V1 6-Branch 3D Weapons, Offhands, 3-Stage Bow Pulls, 4 Representative 3D Relics,
     +5/+10/+15 Light-Emissive Enhancement Overlays (light_emission 10/15 + animated .mcmeta),
     and MC 26.1.2 Item Model Definitions (assets/realmbridge/items/*.json using
     minecraft:select(minecraft:display_context) + range_dispatch(realmbridge:enhance_level)).
  2. Unified 32x32 Hand-Crafted 2D Icon Pack (28x28 safe zone, zero baked rarity frames,
     zero random pixel noise): 6-branch weapons/offhands (3 tiers), light/medium/heavy &
     4 signature set armors, accessories/artifacts, 4 tiers x 7 elements Western Magic Gems
     & Eastern Five-Element Spirit Stones (56 icons), chargeable flasks, materials, and
     40 skill/combat HUD icons.
  3. Star-Mist Dark Stone (#1B1E28 + #C8A86B gold trim) HUD / GUI Nine-Slice Sprites,
     5 Dynamic Rarity Frames (common..legendary), HP/Shield/Stamina/6 Class Resource/Boss
     Stagger Bars, Slot Watermarks & .png.mcmeta nine-slice descriptors.
  4. Action Combat VFX Pack: 128x128 grayscale tintable Western Gothic/Rune & Eastern Bagua
     Ground Telegraphs, 256x64 Western serrated & Eastern sumi-e ink-jade Slash Arcs,
     Beam/Shield/Stagger utilities, 11 x 8-frame Animated Particle Sequences (particles/*.json),
     and 50+ data-driven client VFX recipes (vfx/*.json).
  5. High-Resolution Visual QA Contact Sheets (including true Z-buffered 3D renders of every
     weapon/offhand model!) + 100% Strict JSON/Reference Integrity Validator.
"""

from __future__ import annotations

import json
import math
import os
import sys
from pathlib import Path
from typing import Any, Callable, Dict, Iterable, List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).resolve().parent))
from cataclysm_pixel_art import (
    CAT_AGED_BRONZE,
    CAT_ANTIQUE_GOLD,
    CAT_CHARRED_ASH,
    CAT_CINNABAR,
    CAT_CRIMSON_CLOTH,
    CAT_DARK_STEEL,
    CAT_EAST_BROCADE,
    CAT_EAST_UNDER,
    CAT_EMBER,
    CAT_JADE_EMIS,
    CAT_JADE_LAMELLAR,
    CAT_LEATHER,
    CAT_SAPPHIRE,
    CAT_SILVER_BLADE,
    CAT_UNDER_IRON,
    CAT_VERDIGRIS_PATINA,
    fill_rect,
    idx_to_rgba,
    new_rgba,
    palette_arr,
    paint_eastern_lamellar,
    paint_faceted_gem_1to1,
    paint_forged_blade_1to1,
    paint_forged_plate,
    paint_leather_wrap_1to1,
    paint_metallic_gold,
    paint_pleated_brocade,
    set_px,
)

# =============================================================================
# Paths & Constants
# =============================================================================

REPO_ROOT = Path(__file__).resolve().parents[2]
MODID = "realmbridge"
RES_ROOT = REPO_ROOT / "src" / "main" / "resources" / "assets" / MODID
WORK_ROOT = REPO_ROOT / "assets" / "models" / "weapons"
PREVIEW_DIR = WORK_ROOT / "previews"

ITEMS_DIR = RES_ROOT / "items"
MODELS_ICON_DIR = RES_ROOT / "models" / "item" / "icon"
MODELS_3D_DIR = RES_ROOT / "models" / "item" / "3d"
MODELS_OVERLAY_DIR = MODELS_3D_DIR / "overlay"
TEX_ITEM_DIR = RES_ROOT / "textures" / "item"
TEX_ITEM3D_DIR = RES_ROOT / "textures" / "item_3d"
TEX_GUI_DIR = RES_ROOT / "textures" / "gui" / "sprites"
TEX_VFX_DIR = RES_ROOT / "textures" / "vfx"
TEX_PARTICLE_DIR = RES_ROOT / "textures" / "particle"
PARTICLES_DIR = RES_ROOT / "particles"
VFX_DIR = RES_ROOT / "vfx"

# =============================================================================
# Curated Hue-Shifted Master Palettes (Zero Pure #000 Outlines, Zero Muddy Greys)
# =============================================================================

OUTLINE = (22, 24, 33, 255)         # #161821 cold indigo-black universal outline
OUTLINE_SOFT = (34, 38, 54, 255)    # #222636 soft indigo interior contour
OUTLINE_WARM = (38, 24, 22, 255)    # warm dark umber outline for bronze/gold/wood
OUTLINE_JADE = (14, 38, 42, 255)    # deep teal-ink outline for Eastern jade/qi

# Hue-shifted 5-stop material ramps (dark shadow -> mid shadow -> base -> lit -> specular)
RAMPS: Dict[str, List[Tuple[int, int, int]]] = {
    # Neutral / Western Metals
    "iron":       [(32, 37, 50),  (58, 67, 86),  (98, 111, 136), (148, 164, 190), (206, 220, 240)],
    "silver":     [(48, 58, 78),  (88, 102, 128),(142, 159, 188),(198, 214, 236), (242, 248, 255)],
    "obsidian":   [(14, 16, 28),  (25, 29, 48),  (41, 48, 74),   (64, 76, 110),   (106, 124, 164)],
    "gold":       [(74, 46, 16),  (124, 82, 26), (186, 136, 48), (234, 196, 98),  (255, 242, 186)],
    "antique_gold":[(62, 42, 20), (108, 78, 38), (164, 128, 72), (208, 174, 110), (244, 222, 168)],
    "bronze":     [(48, 30, 18),  (86, 56, 32),  (136, 92, 52),  (184, 136, 82),  (228, 190, 136)],
    "leather":    [(36, 22, 18),  (64, 40, 30),  (98, 64, 44),   (138, 94, 64),   (178, 132, 92)],
    "wood":       [(44, 28, 18),  (76, 48, 30),  (114, 76, 46),  (154, 108, 66),  (192, 146, 100)],
    "ebony":      [(20, 18, 28),  (36, 32, 48),  (56, 50, 72),   (84, 76, 104),   (122, 114, 146)],
    "parchment":  [(110, 92, 68), (156, 136, 104),(204, 186, 148),(236, 222, 188),(252, 246, 226)],
    # Western Energies & Fabrics
    "ember":      [(52, 14, 58),  (132, 24, 18), (208, 58, 16),  (255, 132, 28),  (255, 232, 136)],
    "crimson":    [(46, 12, 22),  (94, 20, 34),  (154, 34, 46),  (214, 64, 66),   (248, 136, 122)],
    "holy":       [(104, 74, 24), (168, 126, 44),(228, 188, 86), (250, 226, 146), (255, 252, 226)],
    "frost":      [(18, 42, 84),  (30, 88, 158), (56, 164, 232), (132, 214, 252), (226, 248, 255)],
    "arcane":     [(38, 28, 92),  (68, 54, 164), (112, 98, 224), (164, 156, 252), (226, 224, 255)],
    "ranger":     [(18, 56, 36),  (28, 96, 56),  (44, 148, 82),  (92, 198, 124),  (176, 240, 192)],
    "shadow":     [(24, 14, 44),  (58, 26, 102), (108, 46, 168), (166, 98, 228),  (226, 186, 255)],
    # Eastern Xuanhuan Materials & Energies
    "xuan_iron":  [(16, 24, 36),  (28, 42, 58),  (48, 68, 88),   (82, 108, 132),  (138, 166, 190)],
    "moon_white": [(76, 92, 110), (118, 138, 156),(168, 188, 204),(214, 228, 238),(246, 250, 255)],
    "cyan_jade":  [(14, 58, 62),  (18, 108, 108),(24, 174, 164), (94, 228, 234),  (214, 255, 255)],
    "celadon":    [(14, 64, 52),  (22, 116, 88), (44, 178, 132), (116, 228, 184), (212, 252, 234)],
    "bamboo":     [(28, 54, 26),  (54, 96, 44),  (88, 142, 66),  (138, 188, 102), (196, 228, 156)],
    "cinnabar":   [(68, 14, 18),  (132, 24, 26), (206, 42, 36),  (244, 118, 42),  (254, 212, 118)],
    "ink":        [(14, 18, 28),  (24, 32, 46),  (42, 54, 72),   (76, 94, 116),   (128, 148, 170)],
    "purple_gold":[(42, 22, 68),  (84, 42, 126), (138, 76, 184), (208, 158, 96),  (252, 232, 164)],
}

# 7 Unified Elements (02-stats-and-equipment.md §1.2)
ELEMENTS = ["fire", "ice", "lightning", "nature", "light", "dark", "physical"]
ELEMENT_RAMPS: Dict[str, List[Tuple[int, int, int]]] = {
    "fire":      [(86, 18, 16),  (164, 38, 18), (236, 88, 22),  (255, 166, 48),  (255, 240, 174)],
    "ice":       [(18, 46, 88),  (32, 102, 172),(64, 178, 242), (146, 224, 255), (232, 250, 255)],
    "lightning": [(36, 26, 98),  (74, 58, 184), (124, 112, 246),(184, 182, 255), (240, 242, 255)],
    "nature":    [(14, 58, 34),  (26, 118, 62), (48, 186, 98),  (118, 234, 152), (218, 255, 226)],
    "light":     [(102, 72, 22), (168, 128, 42),(234, 196, 84), (255, 234, 152), (255, 254, 232)],
    "dark":      [(28, 14, 52),  (68, 28, 120), (122, 54, 188), (182, 112, 242), (236, 202, 255)],
    "physical":  [(48, 54, 68),  (88, 98, 118), (144, 156, 178),(198, 210, 228), (244, 248, 255)],
}
# Eastern Spirit Stones lean subtly more jade/cinnabar/xuan-ink while preserving unmistakable element hue
EAST_ELEMENT_RAMPS: Dict[str, List[Tuple[int, int, int]]] = {
    "fire":      [(76, 16, 22),  (152, 32, 28), (224, 68, 34),  (252, 144, 48),  (255, 228, 152)],
    "ice":       [(14, 52, 74),  (24, 108, 136),(46, 178, 198), (124, 230, 240), (222, 254, 255)],
    "lightning": [(44, 22, 86),  (92, 46, 164), (154, 88, 228), (210, 152, 255), (246, 228, 255)],
    "nature":    [(12, 62, 50),  (20, 120, 88), (40, 186, 134), (110, 236, 188), (214, 255, 238)],
    "light":     [(96, 66, 24),  (160, 118, 44),(224, 182, 84), (252, 224, 144), (255, 250, 218)],
    "dark":      [(20, 20, 44),  (42, 44, 96),  (78, 82, 156),  (138, 144, 214), (214, 218, 252)],
    "physical":  [(34, 48, 58),  (66, 92, 106), (118, 154, 168),(178, 210, 220), (234, 248, 252)],
}


def sample_ramp(ramp: Sequence[Tuple[int, int, int]], t: float) -> Tuple[int, int, int]:
    """Smoothly sample a 5-stop hue-shifted color ramp at t in [0, 1]."""
    t = max(0.0, min(1.0, float(t)))
    n = len(ramp) - 1
    pos = t * n
    i0 = int(math.floor(pos))
    i1 = min(n, i0 + 1)
    f = pos - i0
    c0, c1 = ramp[i0], ramp[i1]
    return (
        int(round(c0[0] + (c1[0] - c0[0]) * f)),
        int(round(c0[1] + (c1[1] - c0[1]) * f)),
        int(round(c0[2] + (c1[2] - c0[2]) * f)),
    )


def quantize_ramp(ramp: Sequence[Tuple[int, int, int]], t: float, steps: int = 5) -> Tuple[int, int, int]:
    """Clean pixel-art stepped sampling (zero muddy intermediate blur)."""
    t = max(0.0, min(1.0, float(t)))
    q = round(t * (steps - 1)) / max(1, steps - 1)
    return sample_ramp(ramp, q)


def ensure_dir(path: Path) -> None:
    path.mkdir(parents=True, exist_ok=True)


def save_json(path: Path, data: Any) -> None:
    ensure_dir(path.parent)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def save_png(path: Path, img: Image.Image) -> None:
    ensure_dir(path.parent)
    img.save(path, format="PNG", optimize=True)


# =============================================================================
# Crisp 32x32 Pixel-Art Canvas & Primitives (Zero Noise, Clean Anti-Alias-Free Edges)
# =============================================================================

class PixelCanvas:
    """Deterministic RGBA pixel-art canvas with crisp shading, outline & specular tools."""

    def __init__(self, w: int = 32, h: int = 32):
        self.w = w
        self.h = h
        self.arr = np.zeros((h, w, 4), dtype=np.uint8)

    def copy(self) -> "PixelCanvas":
        c = PixelCanvas(self.w, self.h)
        c.arr = self.arr.copy()
        return c

    def px(self, x: int, y: int, col: Tuple[int, ...], alpha: Optional[int] = None) -> None:
        if 0 <= x < self.w and 0 <= y < self.h:
            a = col[3] if (len(col) == 4 and alpha is None) else (255 if alpha is None else alpha)
            if a <= 0:
                return
            if a == 255 or self.arr[y, x, 3] == 0:
                self.arr[y, x] = (col[0], col[1], col[2], a)
            else:
                # Porter-Duff source-over
                sa = a / 255.0
                da = self.arr[y, x, 3] / 255.0
                oa = sa + da * (1.0 - sa)
                if oa > 0:
                    for ch in range(3):
                        self.arr[y, x, ch] = int(round(
                            (col[ch] * sa + self.arr[y, x, ch] * da * (1.0 - sa)) / oa
                        ))
                    self.arr[y, x, 3] = int(round(oa * 255.0))

    def erase(self, x: int, y: int) -> None:
        if 0 <= x < self.w and 0 <= y < self.h:
            self.arr[y, x] = (0, 0, 0, 0)

    def rect(self, x0: int, y0: int, x1: int, y1: int, col: Tuple[int, ...], alpha: int = 255) -> None:
        for y in range(max(0, y0), min(self.h, y1 + 1)):
            for x in range(max(0, x0), min(self.w, x1 + 1)):
                self.px(x, y, col, alpha)

    def line(self, x0: float, y0: float, x1: float, y1: float, col: Tuple[int, ...],
             thickness: float = 1.0, alpha: int = 255) -> None:
        dx, dy = x1 - x0, y1 - y0
        dist = max(1, int(math.ceil(math.hypot(dx, dy) * 2.0)))
        r = max(0.0, (thickness - 1.0) * 0.5)
        for i in range(dist + 1):
            t = i / dist
            cx, cy = x0 + dx * t, y0 + dy * t
            if r <= 0.15:
                self.px(int(round(cx)), int(round(cy)), col, alpha)
            else:
                ix0, ix1 = int(math.floor(cx - r)), int(math.ceil(cx + r))
                iy0, iy1 = int(math.floor(cy - r)), int(math.ceil(cy + r))
                for y in range(iy0, iy1 + 1):
                    for x in range(ix0, ix1 + 1):
                        if (x - cx) ** 2 + (y - cy) ** 2 <= (r + 0.35) ** 2:
                            self.px(x, y, col, alpha)

    def fill_sdf(
        self,
        sdf_fn: Callable[[float, float], float],
        ramp: Sequence[Tuple[int, int, int]],
        light_dir: Tuple[float, float] = (-0.65, -0.76),
        steps: int = 5,
        bevel: float = 1.8,
        glow_core: bool = False,
        alpha: int = 255,
    ) -> None:
        """Rasterize a signed-distance shape (sdf <= 0 is inside) with directional pixel shading."""
        lx, ly = light_dir
        ln = math.hypot(lx, ly) or 1.0
        lx, ly = lx / ln, ly / ln
        for y in range(self.h):
            for x in range(self.w):
                d = sdf_fn(x + 0.5, y + 0.5)
                if d <= 0.0:
                    # Estimate gradient for directional lighting
                    gx = sdf_fn(x + 1.0, y + 0.5) - sdf_fn(x, y + 0.5)
                    gy = sdf_fn(x + 0.5, y + 1.0) - sdf_fn(x + 0.5, y)
                    gn = math.hypot(gx, gy) or 1.0
                    nx, ny = gx / gn, gy / gn
                    # Depth from edge gives domed height profile
                    depth = min(1.0, -d / max(0.5, bevel))
                    ndotl = -(nx * lx + ny * ly) * 0.5 + 0.5  # 0..1 (top-left bright)
                    if glow_core:
                        shade = 0.25 + 0.55 * depth + 0.22 * ndotl
                    else:
                        shade = 0.14 + 0.42 * depth + 0.44 * ndotl
                    col = quantize_ramp(ramp, shade, steps=steps)
                    self.px(x, y, col, alpha)

    def fill_polygon(
        self,
        pts: Sequence[Tuple[float, float]],
        ramp: Sequence[Tuple[int, int, int]],
        light_dir: Tuple[float, float] = (-0.65, -0.76),
        steps: int = 5,
        bevel: float = 2.0,
        glow_core: bool = False,
    ) -> None:
        """Fill an arbitrary polygon with clean directional pixel-art shading."""
        n = len(pts)
        if n < 3:
            return
        xs = [p[0] for p in pts]
        ys = [p[1] for p in pts]
        x_min, x_max = max(0, int(math.floor(min(xs))) - 1), min(self.w - 1, int(math.ceil(max(xs))) + 1)
        y_min, y_max = max(0, int(math.floor(min(ys))) - 1), min(self.h - 1, int(math.ceil(max(ys))) + 1)
        cx = sum(xs) / n
        cy = sum(ys) / n
        lx, ly = light_dir
        ln = math.hypot(lx, ly) or 1.0
        lx, ly = lx / ln, ly / ln

        def point_in_poly(px: float, py: float) -> bool:
            inside = False
            j = n - 1
            for i in range(n):
                xi, yi = pts[i]
                xj, yj = pts[j]
                if ((yi > py) != (yj > py)) and (px < (xj - xi) * (py - yi) / ((yj - yi) or 1e-9) + xi):
                    inside = not inside
                j = i
            return inside

        def edge_dist(px: float, py: float) -> float:
            best = 1e9
            for i in range(n):
                ax, ay = pts[i]
                bx, by = pts[(i + 1) % n]
                abx, aby = bx - ax, by - ay
                ab2 = abx * abx + aby * aby
                t = 0.0 if ab2 < 1e-9 else max(0.0, min(1.0, ((px - ax) * abx + (py - ay) * aby) / ab2))
                dx, dy = px - (ax + abx * t), py - (ay + aby * t)
                d = math.hypot(dx, dy)
                if d < best:
                    best = d
            return best

        rad = max(1.0, max(math.hypot(p[0] - cx, p[1] - cy) for p in pts))
        for y in range(y_min, y_max + 1):
            for x in range(x_min, x_max + 1):
                px, py = x + 0.5, y + 0.5
                if point_in_poly(px, py):
                    ed = min(1.0, edge_dist(px, py) / max(0.6, bevel))
                    dir_t = ((px - cx) * lx + (py - cy) * ly) / rad  # negative toward light
                    lit = max(0.0, min(1.0, 0.52 - 0.48 * dir_t))
                    shade = (0.30 + 0.52 * ed + 0.22 * lit) if glow_core else (0.14 + 0.36 * ed + 0.50 * lit)
                    self.px(x, y, quantize_ramp(ramp, shade, steps=steps))

    def add_outline(self, col: Tuple[int, ...] = OUTLINE, corners: bool = False) -> None:
        """Add clean 1px pixel-art outline strictly outside existing opaque pixels (4-conn by default)."""
        mask = self.arr[..., 3] > 20
        out = self.arr.copy()
        nbrs = [(-1, 0), (1, 0), (0, -1), (0, 1)]
        if corners:
            nbrs += [(-1, -1), (1, -1), (-1, 1), (1, 1)]
        for y in range(self.h):
            for x in range(self.w):
                if not mask[y, x]:
                    for dx, dy in nbrs:
                        nx, ny = x + dx, y + dy
                        if 0 <= nx < self.w and 0 <= ny < self.h and mask[ny, nx]:
                            out[y, x] = (col[0], col[1], col[2], col[3] if len(col) == 4 else 255)
                            break
        self.arr = out

    def add_soft_glow(self, col: Tuple[int, int, int], radius: float = 2.5, strength: float = 0.45) -> None:
        """Add subtle outer aura strictly on transparent pixels (for legendary/skill icons)."""
        mask = (self.arr[..., 3] > 128).astype(np.float32)
        if not mask.any():
            return
        yy, xx = np.mgrid[0:self.h, 0:self.w]
        ys, xs = np.where(mask > 0.5)
        dist2 = np.full((self.h, self.w), 1e9, dtype=np.float32)
        for y0, x0 in zip(ys, xs):
            d2 = (yy - y0) ** 2 + (xx - x0) ** 2
            dist2 = np.minimum(dist2, d2)
        dist = np.sqrt(dist2)
        glow = np.clip(1.0 - dist / max(0.5, radius), 0.0, 1.0) ** 1.7 * strength
        for y in range(self.h):
            for x in range(self.w):
                if self.arr[y, x, 3] == 0 and glow[y, x] > 0.04:
                    a = int(round(glow[y, x] * 255))
                    self.arr[y, x] = (col[0], col[1], col[2], min(180, a))

    def enforce_safe_margin(self, margin: int = 2) -> None:
        """Ensure 28x28 safe zone inside 32x32 icon canvas (clear outer margin)."""
        if margin <= 0:
            return
        self.arr[:margin, :, :] = 0
        self.arr[self.h - margin:, :, :] = 0
        self.arr[:, :margin, :] = 0
        self.arr[:, self.w - margin:, :] = 0

    def to_image(self) -> Image.Image:
        return Image.fromarray(self.arr, mode="RGBA")


# =============================================================================
# 3D Block/Item Model Builder (MC 26.1.2 Native Multi-Axis Rotation + Light Emission)
# =============================================================================
# Cataclysm / Mowzie 1:1 Square-Texel 128x128 3D Weapon Atlas & Material Engine
# (Zero Stretched 16x16 Tiles, Zero Smooth Blur, 5/6-Stop Hue-Shifted Palettes)
# =============================================================================

CAT_ASHWOOD = palette_arr([
    "#24140D", "#472919", "#734529", "#A1663D", "#CA8E5B", "#E9BC89",
])
CAT_EBONY_WOOD = palette_arr([
    "#14121E", "#242134", "#39344E", "#544D70", "#797198", "#A8A0C4",
])
CAT_BAMBOO = palette_arr([
    "#142616", "#244524", "#3D6E35", "#609A4C", "#93C66F", "#CCE9A4",
])
CAT_MOON_WHITE = palette_arr([
    "#344456", "#586E82", "#8AA2B6", "#C0D4E2", "#E4F0F8", "#F8FCFF",
])
CAT_ARCANE_GEM = palette_arr([
    "#1E1448", "#3B2886", "#664BC4", "#9A80F4", "#CCBFFE", "#F2EEFF",
])
CAT_HOLY_GEM = palette_arr([
    "#5C3B10", "#9E681A", "#DBA032", "#FAD165", "#FFF1A8", "#FFFDF0",
])
CAT_RANGER_GREEN = palette_arr([
    "#102B1C", "#1B5232", "#2C824B", "#4FB86E", "#8EE29C", "#D4FCE0",
])
CAT_PARCHMENT = palette_arr([
    "#5C4932", "#8A7150", "#BA9E74", "#DEC79A", "#F4E6C6", "#FFF9E8",
])
CAT_CRIMSON_GEM = palette_arr([
    "#380914", "#751424", "#B82234", "#EB4A4C", "#FF9684", "#FFE4DC",
])


class PixelAtlas128:
    """
    True 1:1 Square-Texel Row-Packed UV Atlas (128x128 pixels -> MC 0..16 UV space).
    Every face allocates its exact proportional pixel patch with 1px edge bleed clamping
    (zero mipmap seams, zero stretched 16x16 palette stripes!).
    """

    def __init__(self, size: int = 128, pad: int = 1):
        self.size = size
        self.pad = pad
        self.img = np.zeros((size, size, 4), dtype=np.uint8)
        self.cx = pad
        self.cy = pad
        self.row_h = 0

    def alloc_and_paint(self, patch_rgba: np.ndarray) -> List[float]:
        ph, pw = patch_rgba.shape[:2]
        assert pw <= self.size - 2 * self.pad and ph <= self.size - 2 * self.pad, (
            f"Patch {pw}x{ph} exceeds atlas {self.size}x{self.size}"
        )
        if self.cx + pw + self.pad > self.size:
            self.cx = self.pad
            self.cy += self.row_h + self.pad
            self.row_h = 0
        assert self.cy + ph + self.pad <= self.size, (
            f"Atlas {self.size}x{self.size} full at y={self.cy}, need h={ph}"
        )
        x0, y0 = self.cx, self.cy
        self.img[y0:y0 + ph, x0:x0 + pw] = patch_rgba
        # 1px edge bleed clamping prevents mipmap seam bleeding in MC
        if x0 > 0:
            self.img[y0:y0 + ph, x0 - 1] = patch_rgba[:, 0]
        if x0 + pw < self.size:
            self.img[y0:y0 + ph, x0 + pw] = patch_rgba[:, -1]
        if y0 > 0:
            self.img[y0 - 1, x0:x0 + pw] = patch_rgba[0, :]
        if y0 + ph < self.size:
            self.img[y0 + ph, x0:x0 + pw] = patch_rgba[-1, :]
        self.cx += pw + self.pad
        self.row_h = max(self.row_h, ph)
        s = 16.0 / float(self.size)
        return [
            round(x0 * s, 4),
            round(y0 * s, 4),
            round((x0 + pw) * s, 4),
            round((y0 + ph) * s, 4),
        ]

    def to_image(self) -> Image.Image:
        return Image.fromarray(self.img, mode="RGBA")


def _det_seed(name: str) -> int:
    h = 2166136261
    for ch in name:
        h = ((h ^ ord(ch)) * 16777619) & 0xFFFFFFFF
    return h


def paint_wood_grain_1to1(
    pw: int, ph: int, pal: np.ndarray, *, bamboo_nodes: bool = False, seed_name: str = "wood"
) -> np.ndarray:
    """Crisp 1:1 hand-pixelated wood grain or segmented Eastern bamboo internodes."""
    n = len(pal)
    seed = _det_seed(seed_name)
    idx = np.full((ph, pw), 2, dtype=np.int32)
    for y in range(ph):
        for x in range(pw):
            # Subtle cylindrical highlight left-center, shadow right edge
            if pw >= 4:
                if x == 0:
                    v = 3
                elif x == pw - 1:
                    v = 0
                elif x == 1:
                    v = 3 if (y + seed) % 3 != 0 else 4
                else:
                    v = 2 if (y + x + seed) % 4 != 0 else 1
            else:
                v = 3 if x == 0 else (1 if x == pw - 1 else 2)
            # Subtle elongated wood-grain streaks
            if not bamboo_nodes and ph >= 6 and (x * 7 + (y // 3) * 3 + seed) % 9 == 0:
                v = max(0, v - 1)
            idx[y, x] = v
    if bamboo_nodes and ph >= 6:
        step = max(5, min(9, ph // 3))
        for ny in range(step, ph - 1, step):
            idx[ny, :] = 0
            if ny - 1 >= 0:
                idx[ny - 1, :] = np.minimum(n - 1, idx[ny - 1, :] + 2)
            if ny + 1 < ph:
                idx[ny + 1, :] = np.maximum(1, idx[ny + 1, :] - 1)
    return idx_to_rgba(idx, pal, 255)


def paint_silk_tassel_1to1(pw: int, ph: int, pal: np.ndarray, tie_pal: Optional[np.ndarray] = None) -> np.ndarray:
    """Crisp 1:1 braided vertical silk strands with deep shadow folds and gold knot band."""
    n = len(pal)
    idx = np.full((ph, pw), 2, dtype=np.int32)
    for y in range(ph):
        for x in range(pw):
            strand = x % 3
            if strand == 0:
                v = 1 if y > ph // 2 else 2
            elif strand == 1:
                v = 4 if (y < ph // 3) else 3
            else:
                v = 0 if (y % 4 == 3) else 1
            if y == ph - 1 and x % 2 == 0:
                v = 0
            idx[y, x] = min(n - 1, v)
    diff = idx_to_rgba(idx, pal, 255)
    if tie_pal is not None and ph >= 4:
        for x in range(pw):
            set_px(diff, x, 0, tie_pal[min(len(tie_pal) - 1, 4 if x % 3 != 0 else 5)])
            set_px(diff, x, 1, tie_pal[min(len(tie_pal) - 1, 2)])
    return diff


def paint_grimoire_page_1to1(pw: int, ph: int, rune_col: Tuple[int, int, int], face: str = "up") -> np.ndarray:
    """1:1 open grimoire parchment (scribed calligraphy on top page, layered leaf striations on sides)."""
    if face in ("east", "west", "north", "south"):
        # Stacked parchment paper pages (alternating warm ivory & sepia leaf lines!)
        idx = np.full((ph, pw), 3, dtype=np.int32)
        for y in range(ph):
            if y % 2 == 1:
                idx[y, :] = 1
            elif y == 0:
                idx[y, :] = 4
        return idx_to_rgba(idx, CAT_PARCHMENT, 255)

    # Top open page face: aged parchment border, antique-gold margin, crisp pixel rune lines & sigil!
    diff = new_rgba(pw, ph, CAT_PARCHMENT[4], 255)
    for y in range(ph):
        for x in range(pw):
            edge = min(x, y, pw - 1 - x, ph - 1 - y)
            if edge == 0:
                set_px(diff, x, y, CAT_PARCHMENT[1])
            elif edge == 1:
                set_px(diff, x, y, CAT_PARCHMENT[2])
            elif x <= 1 or x >= pw - 2:
                set_px(diff, x, y, CAT_PARCHMENT[3])
            else:
                set_px(diff, x, y, CAT_PARCHMENT[4] if (x + y) % 5 != 0 else CAT_PARCHMENT[3])
    # Crisp antique-gold inner rule & scribed pixel rune lines
    if pw >= 6 and ph >= 8:
        for x in range(2, pw - 2):
            set_px(diff, x, 2, CAT_ANTIQUE_GOLD[3])
            set_px(diff, x, ph - 3, CAT_ANTIQUE_GOLD[2])
        for ry in range(4, ph - 4, 2):
            for rx in range(2, pw - 2):
                if (rx * 3 + ry) % 4 != 0:
                    set_px(diff, rx, ry, rune_col)
        # Small geometric arcane diamond sigil in center-upper page
        cx, cy = pw // 2, ph // 2
        for dx, dy in ((0, -2), (0, 2), (-2, 0), (2, 0), (-1, -1), (1, -1), (-1, 1), (1, 1)):
            if 2 <= cx + dx < pw - 2 and 2 <= cy + dy < ph - 2:
                set_px(diff, cx + dx, cy + dy, CAT_ANTIQUE_GOLD[4])
        set_px(diff, cx, cy, rune_col)
    return diff


def paint_shield_front_1to1(
    pw: int, ph: int, plate_pal: np.ndarray, trim_pal: np.ndarray,
    emblem_pal: np.ndarray, tier: int, seed_name: str = "shield"
) -> np.ndarray:
    """1:1 sculpted Western Gothic shield face: brushed plate, rivets, S-curve gold rim & cathedral relief."""
    diff = paint_forged_plate(
        pw, ph, plate_pal, None,
        face="north", seams=1 if tier == 1 else 0, rivets=True,
        diagonal_sheen=True, battle_nicks=(tier >= 2), seed_name=seed_name,
    )
    if pw < 6 or ph < 6:
        return diff
    # Crisp 2px S-curve metallic perimeter border
    for x in range(pw):
        set_px(diff, x, 0, trim_pal[4 if x % 4 != 0 else 5])
        set_px(diff, x, 1, trim_pal[2])
        set_px(diff, x, ph - 1, trim_pal[0])
        set_px(diff, x, ph - 2, trim_pal[2])
    for y in range(ph):
        set_px(diff, 0, y, trim_pal[4 if y % 4 != 1 else 3])
        set_px(diff, 1, y, trim_pal[2])
        set_px(diff, pw - 1, y, trim_pal[0])
        set_px(diff, pw - 2, y, trim_pal[1])
    # Raised central Western sanctuary cross / flame-spear heraldry
    cx, cy = pw // 2, int(ph * 0.44)
    for y in range(3, ph - 3):
        set_px(diff, cx, y, trim_pal[4])
        if cx - 1 >= 2:
            set_px(diff, cx - 1, y, trim_pal[3])
        if cx + 1 < pw - 2:
            set_px(diff, cx + 1, y, trim_pal[0])
    for x in range(3, pw - 3):
        set_px(diff, x, cy, trim_pal[4])
        if cy + 1 < ph - 2:
            set_px(diff, x, cy + 1, trim_pal[0])
    # Corner rivets & filigree
    for rx, ry in ((3, 3), (pw - 4, 3), (3, ph - 4), (pw - 4, ph - 4)):
        if 2 <= rx < pw - 2 and 2 <= ry < ph - 2:
            set_px(diff, rx, ry, trim_pal[5])
            set_px(diff, rx, ry + 1, trim_pal[0])
    # Glowing/polished inner heraldic diamond
    for dx in range(-2, 3):
        for dy in range(-2, 3):
            if abs(dx) + abs(dy) <= 2 and 2 <= cx + dx < pw - 2 and 2 <= cy + dy < ph - 2:
                ei = min(len(emblem_pal) - 1, 4 if (dx == 0 and dy == 0) else (3 if abs(dx) + abs(dy) == 1 else 1))
                set_px(diff, cx + dx, cy + dy, emblem_pal[ei])
    return diff


def paint_shield_back_1to1(pw: int, ph: int, back_pal: np.ndarray, strap_pal: np.ndarray, wood: bool = True) -> np.ndarray:
    """1:1 shield reverse: oak planks or riveted dark iron backing with cross steel brace & leather strap."""
    if wood:
        diff = paint_wood_grain_1to1(pw, ph, back_pal, seed_name="shield_back")
    else:
        diff = paint_forged_plate(pw, ph, back_pal, None, face="south", seams=2, rivets=True, seed_name="shield_back")
    if pw >= 6 and ph >= 6:
        for y in (ph // 3, (ph * 2) // 3):
            for x in range(1, pw - 1):
                set_px(diff, x, y, strap_pal[3])
                if y + 1 < ph - 1:
                    set_px(diff, x, y + 1, strap_pal[0])
    return diff


def paint_eastern_casket_1to1(
    pw: int, ph: int, base_pal: np.ndarray, trim_pal: np.ndarray,
    seal_pal: np.ndarray, *, bamboo: bool = False, face: str = "north", seed_name: str = "casket"
) -> np.ndarray:
    """1:1 Eastern sword casket wall with authentic cloud-scroll (云雷纹) bronze trim & jade Bagua seal."""
    if bamboo:
        diff = paint_wood_grain_1to1(pw, ph, base_pal, bamboo_nodes=True, seed_name=seed_name)
    else:
        diff = paint_forged_plate(pw, ph, base_pal, None, face=face, seams=1, rivets=False, diagonal_sheen=True, seed_name=seed_name)
    if face in ("north", "south") and pw >= 8 and ph >= 12:
        # Authentic Eastern cloud-fret vertical edge trim (ZERO Western crosses!)
        for y in range(1, ph - 1):
            step = y % 4
            set_px(diff, 0, y, trim_pal[4 if step in (0, 2) else 2])
            set_px(diff, pw - 1, y, trim_pal[3 if step in (0, 2) else 1])
            if step in (0, 1):
                set_px(diff, 1, y, trim_pal[2 if step == 0 else 0])
                set_px(diff, pw - 2, y, trim_pal[2 if step == 0 else 0])
        # Subtle carved central jade cloud-lozenge medallion
        cx, cy = pw // 2, ph // 2
        for dy in range(-3, 4):
            for dx in range(-2, 3):
                ad = abs(dx) + abs(dy)
                if ad == 3 and 2 <= cx + dx < pw - 2 and 2 <= cy + dy < ph - 2:
                    set_px(diff, cx + dx, cy + dy, trim_pal[4])
                elif ad <= 2 and 2 <= cx + dx < pw - 2 and 2 <= cy + dy < ph - 2:
                    si = min(len(seal_pal) - 1, 4 if ad == 0 else (3 if ad == 1 else 1))
                    set_px(diff, cx + dx, cy + dy, seal_pal[si])
    return diff


def paint_censer_wall_1to1(
    pw: int, ph: int, body_pal: np.ndarray, trim_pal: np.ndarray,
    glow_pal: np.ndarray, tier: int, face: str = "north", seed_name: str = "censer"
) -> np.ndarray:
    """1:1 Alchemy tripod furnace wall: oxidized bronze/jade lamellar + cloud-fret rim + glowing fire vent."""
    if tier == 1:
        diff = paint_metallic_gold(pw, ph, body_pal, None, face=face, verdigris=True, seed_name=seed_name)
    elif tier == 2:
        diff = paint_eastern_lamellar(pw, ph, body_pal, trim_pal, None, face=face, trim_lip="top", seed_name=seed_name)
    else:
        diff = paint_forged_plate(pw, ph, body_pal, None, face=face, seams=0, rivets=False, trim_pal=trim_pal, trim_lip="top", seed_name=seed_name)
    if face in ("north", "south", "east", "west") and pw >= 8 and ph >= 8:
        # Cloud-fret lower band
        for x in range(pw):
            set_px(diff, x, ph - 1, trim_pal[0])
            set_px(diff, x, ph - 2, trim_pal[4 if x % 3 != 0 else 2])
        # Glowing elixir vent / Bagua rune aperture in center!
        cx, cy = pw // 2, ph // 2
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                if abs(dx) + abs(dy) <= 1 and 1 <= cx + dx < pw - 1 and 1 <= cy + dy < ph - 1:
                    gi = min(len(glow_pal) - 1, 4 if (dx == 0 and dy == 0) else 2)
                    set_px(diff, cx + dx, cy + dy, glow_pal[gi])
    return diff


def paint_bagua_mirror_face_1to1(pw: int, ph: int, rim_pal: np.ndarray, glass_pal: np.ndarray) -> np.ndarray:
    """1:1 Taixu Immortal Mirror face: antique-bronze Bagua 8-trigram border + glowing beveled cyan-jade glass."""
    diff = paint_metallic_gold(pw, ph, rim_pal, None, face="north", verdigris=True, seed_name="taixu_mirror")
    cx, cy = (pw - 1) * 0.5, (ph - 1) * 0.5
    rad = min(pw, ph) * 0.48
    for y in range(ph):
        for x in range(pw):
            dx, dy = x - cx, y - cy
            d = math.hypot(dx, dy) / max(1.0, rad)
            if d <= 0.68:
                # Luminous beveled cyan-jade mirror glass with sharp diagonal reflection streak!
                streak = abs((dx + dy) / max(1.0, rad) + 0.25)
                if streak < 0.16:
                    gi = len(glass_pal) - 1
                elif d < 0.35:
                    gi = len(glass_pal) - 2
                elif d < 0.56:
                    gi = max(1, len(glass_pal) - 3)
                else:
                    gi = 1
                set_px(diff, x, y, glass_pal[gi])
            elif d <= 0.78:
                set_px(diff, x, y, rim_pal[0])
            elif d <= 0.94:
                # 8-trigram carved notches around the octagonal bronze rim
                ang = math.atan2(dy, dx)
                seg = int(((ang + math.pi) / (2.0 * math.pi)) * 16.0) % 2
                if seg == 0:
                    set_px(diff, x, y, rim_pal[4])
    return diff


def paint_yinyang_face_1to1(pw: int, ph: int, yang_pal: np.ndarray, yin_pal: np.ndarray, rim_pal: np.ndarray) -> np.ndarray:
    """1:1 Fusion Yin-Yang Twin Core Taiji face: vivid molten crimson-orange vs cyan-jade with high-contrast S-curve!"""
    diff = paint_metallic_gold(pw, ph, rim_pal, None, face="north", seed_name="yinyang")
    cx, cy = (pw - 1) * 0.5, (ph - 1) * 0.5
    rad = min(pw, ph) * 0.46
    for y in range(ph):
        for x in range(pw):
            dx, dy = (x - cx) / max(1.0, rad), (y - cy) / max(1.0, rad)
            r = math.hypot(dx, dy)
            if r <= 0.88:
                is_yang = dx < 0.0
                if math.hypot(dx, dy + 0.44) <= 0.44:
                    is_yang = True
                if math.hypot(dx, dy - 0.44) <= 0.44:
                    is_yang = False
                is_eye = False
                if math.hypot(dx, dy + 0.44) <= 0.19:
                    is_yang = False
                    is_eye = True
                elif math.hypot(dx, dy - 0.44) <= 0.19:
                    is_yang = True
                    is_eye = True
                if is_yang:
                    # Rich molten crimson -> fiery orange -> hot amber (avoid washed-out white!)
                    if is_eye:
                        col = CAT_EMBER[5]
                    else:
                        idx_c = 4 if r < 0.30 else (3 if r < 0.62 else 2)
                        col = CAT_EMBER[idx_c]
                else:
                    # Deep spectral teal -> vibrant spirit cyan-jade
                    if is_eye:
                        col = CAT_JADE_EMIS[4]
                    else:
                        idx_c = 3 if r < 0.35 else (2 if r < 0.68 else 1)
                        col = CAT_JADE_EMIS[idx_c]
                set_px(diff, x, y, col)
            elif r <= 0.98:
                set_px(diff, x, y, rim_pal[0])
    return diff


def paint_feather_fletch_1to1(pw: int, ph: int, pal: np.ndarray) -> np.ndarray:
    """1:1 diagonal barbed arrow fletching feathers."""
    n = len(pal)
    idx = np.full((ph, pw), 2, dtype=np.int32)
    for y in range(ph):
        for x in range(pw):
            barb = (x + y * 2) % 3
            idx[y, x] = min(n - 1, 4 if barb == 0 else (2 if barb == 1 else 1))
            if x == 0 or y == 0:
                idx[y, x] = min(n - 1, 4)
    return idx_to_rgba(idx, pal, 255)


def paint_quiver_body_1to1(pw: int, ph: int, body_pal: np.ndarray, stitch_pal: np.ndarray, is_metal: bool = False) -> np.ndarray:
    """1:1 stitched leather/ranger or gilded-obsidian quiver body with vertical lacing seam."""
    if is_metal:
        diff = paint_forged_plate(pw, ph, body_pal, None, face="north", seams=2, rivets=True, diagonal_sheen=True, seed_name="quiver")
    else:
        diff = paint_leather_wrap_1to1(pw, ph, body_pal)
    if pw >= 5 and ph >= 8:
        cx = pw // 2
        for y in range(2, ph - 2, 2):
            set_px(diff, cx, y, stitch_pal[4])
            if cx - 1 >= 1:
                set_px(diff, cx - 1, y, stitch_pal[0])
    return diff


def paint_flame_crystal_1to1(pw: int, ph: int, pal: np.ndarray) -> np.ndarray:
    """1:1 stepped incandescent flame / spirit elixir tongue."""
    n = len(pal)
    diff = new_rgba(pw, ph, pal[min(2, n - 1)], 255)
    cx = (pw - 1) * 0.5
    for y in range(ph):
        ty = y / max(1.0, float(ph - 1))  # 0=tip, 1=base
        for x in range(pw):
            nx = abs(x - cx) / max(1.0, pw * 0.5)
            heat = (1.0 - nx * 0.72) * (0.45 + 0.55 * ty)
            idx = min(n - 1, max(0, int(round(heat * (n - 1)))))
            set_px(diff, x, y, pal[idx])
    return diff


def _box_face_dims(
    frm: Tuple[float, float, float],
    to: Tuple[float, float, float],
    face: str,
    px_per_u: float = 2.0,
) -> Tuple[int, int]:
    dx = abs(to[0] - frm[0])
    dy = abs(to[1] - frm[1])
    dz = abs(to[2] - frm[2])
    if face in ("north", "south"):
        w, h = dx, dy
    elif face in ("east", "west"):
        w, h = dz, dy
    else:
        w, h = dx, dz
    return max(2, int(round(w * px_per_u))), max(2, int(round(h * px_per_u)))


class SculptedModel3D:
    """
    MC 26.1.2 Native Sculpted 3D Item Builder backed by true 1:1 128x128 PixelAtlas128.
    Guarantees:
      - Strict [-16, 32] coordinate bounds and [0, 16] UV bounds.
      - MC 1.21.11+ multi-axis Euler rotation (X -> Y -> Z).
      - Both "0" and "particle" keys in textures.
      - Exact proportional 1:1 face texels with optional symmetrical opposite-face UV sharing.
    """

    def __init__(self, name: str, texture_ref: str, display: Optional[Dict[str, Any]] = None, atlas_size: int = 128):
        self.name = name
        self.texture_ref = texture_ref
        self.display = display or {}
        self.atlas = PixelAtlas128(atlas_size, pad=1)
        self.elements: List[Dict[str, Any]] = []

    def add_part(
        self,
        part_name: str,
        frm: Tuple[float, float, float],
        to: Tuple[float, float, float],
        paint_fn: Callable[[str, int, int, str], np.ndarray],
        rot: Optional[Dict[str, Any]] = None,
        light_emission: int = 0,
        px_per_u: float = 2.0,
        mirror_ns: bool = True,
        mirror_ew: bool = True,
        mirror_ud: bool = True,
        shade: bool = True,
    ) -> None:
        f = [round(float(v), 3) for v in frm]
        t = [round(float(v), 3) for v in to]
        for i in range(3):
            if f[i] > t[i]:
                f[i], t[i] = t[i], f[i]
            assert -16.0 <= f[i] <= 32.0 and -16.0 <= t[i] <= 32.0, (
                f"[{self.name}/{part_name}] Out of [-16, 32] bounds: from={f}, to={t}"
            )
        faces: Dict[str, Any] = {}
        cached: Dict[str, List[float]] = {}
        for face in ("north", "south", "east", "west", "up", "down"):
            if mirror_ns and face == "south" and "north" in cached:
                faces[face] = {"uv": list(cached["north"]), "texture": "#0"}
                continue
            if mirror_ew and face == "west" and "east" in cached:
                faces[face] = {"uv": list(cached["east"]), "texture": "#0"}
                continue
            if mirror_ud and face == "down" and "up" in cached:
                faces[face] = {"uv": list(cached["up"]), "texture": "#0"}
                continue
            pw, ph = _box_face_dims((f[0], f[1], f[2]), (t[0], t[1], t[2]), face, px_per_u=px_per_u)
            patch = paint_fn(face, pw, ph, f"{self.name}_{part_name}")
            uv = self.atlas.alloc_and_paint(patch)
            cached[face] = uv
            faces[face] = {"uv": uv, "texture": "#0"}

        el: Dict[str, Any] = {"from": f, "to": t, "faces": faces}
        if rot is not None:
            r_clean: Dict[str, Any] = {"origin": [round(float(v), 3) for v in rot["origin"]]}
            if "axis" in rot and "angle" in rot:
                r_clean["axis"] = rot["axis"]
                r_clean["angle"] = round(float(rot["angle"]), 3)
            else:
                for ax in ("x", "y", "z"):
                    if ax in rot and abs(float(rot[ax])) > 1e-4:
                        r_clean[ax] = round(float(rot[ax]), 3)
            if rot.get("rescale"):
                r_clean["rescale"] = True
            if ("axis" in r_clean and "angle" in r_clean) or any(ax in r_clean for ax in ("x", "y", "z")):
                el["rotation"] = r_clean
        if light_emission > 0:
            el["light_emission"] = int(max(0, min(15, light_emission)))
            el["shade"] = False
        elif not shade:
            el["shade"] = False
        self.elements.append(el)

    def to_json(self) -> Dict[str, Any]:
        doc: Dict[str, Any] = {
            "credit": "RealmBridge RPG V1 — Cataclysm 1:1 Sculpted 3D Item Model (MC 26.1.2)",
            "texture_size": [self.atlas.size, self.atlas.size],
            "textures": {
                "0": self.texture_ref,
                "particle": self.texture_ref,
            },
            "elements": self.elements,
        }
        if self.display:
            doc["display"] = self.display
        return doc


# Reusable 1:1 Cataclysm part-painter factories
def _pf_plate(pal: np.ndarray, *, rivets: bool = True, seams: int = 0, nicks: bool = False,
              trim_pal: Optional[np.ndarray] = None, trim_lip: str = ""):
    def _fn(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        return paint_forged_plate(
            pw, ph, pal, None,
            face=face, seams=seams, rivets=(rivets and pw >= 6 and ph >= 6),
            diagonal_sheen=True, battle_nicks=(nicks and pw >= 8 and ph >= 8),
            trim_pal=trim_pal, trim_lip=trim_lip, seed_name=name, thin_part=(min(pw, ph) <= 3),
        )
    return _fn


def _pf_gold(pal: np.ndarray, *, verdigris: bool = False):
    def _fn(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        return paint_metallic_gold(pw, ph, pal, None, face=face, verdigris=verdigris, seed_name=name)
    return _fn


def _pf_leather(pal: np.ndarray):
    def _fn(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        return paint_leather_wrap_1to1(pw, ph, pal)
    return _fn


def _pf_wood(pal: np.ndarray, *, bamboo_nodes: bool = False):
    def _fn(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        return paint_wood_grain_1to1(pw, ph, pal, bamboo_nodes=bamboo_nodes, seed_name=name)
    return _fn


def _pf_gem(pal: np.ndarray):
    def _fn(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        d, _ = paint_faceted_gem_1to1(pw, ph, pal)
        return d
    return _fn


def _pf_tassel(pal: np.ndarray, tie_pal: Optional[np.ndarray] = None):
    def _fn(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        return paint_silk_tassel_1to1(pw, ph, pal, tie_pal=tie_pal)
    return _fn


def _pf_blade_edge(blade_pal: np.ndarray, fuller_pal: Optional[np.ndarray] = None,
                   glow_pal: Optional[np.ndarray] = None, edge_rim_pal: Optional[np.ndarray] = None,
                   nicks: bool = True):
    def _fn(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        if face in ("north", "south"):
            d, _ = paint_forged_blade_1to1(
                pw, ph, blade_pal, fuller_pal=fuller_pal, glow_pal=glow_pal,
                has_fuller=(pw >= 5), diagonal_sheen=True, edge_nicks=nicks, seed_name=name,
            )
            if edge_rim_pal is not None and pw >= 3:
                for y in range(ph):
                    c = edge_rim_pal[5] if (y % 4 == 0) else edge_rim_pal[4]
                    set_px(d, 0, y, c)
                    set_px(d, pw - 1, y, c)
            return d
        rim = edge_rim_pal if edge_rim_pal is not None else blade_pal
        arr = new_rgba(pw, ph, rim[4], 255)
        for y in range(ph):
            c = rim[5] if (y % 5 in (0, 1)) else rim[4]
            fill_rect(arr, 0, y, pw, y + 1, c)
        return arr
    return _fn


def _pf_blade_spine(spine_pal: np.ndarray, fuller_pal: Optional[np.ndarray] = None,
                    glow_pal: Optional[np.ndarray] = None, inlay_pal: Optional[np.ndarray] = None):
    def _fn(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        if face in ("north", "south"):
            d, _ = paint_forged_blade_1to1(
                pw, ph, spine_pal, fuller_pal=fuller_pal, glow_pal=glow_pal,
                has_fuller=(pw >= 3), diagonal_sheen=True, edge_nicks=False, seed_name=name,
            )
            if inlay_pal is not None and glow_pal is None and pw >= 4 and ph >= 10:
                cx = pw // 2
                for ry in range(3, ph - 3, 5):
                    set_px(d, cx, ry, inlay_pal[min(len(inlay_pal) - 1, 4)])
                    set_px(d, cx, ry + 1, inlay_pal[min(len(inlay_pal) - 1, 2)])
            return d
        return paint_forged_plate(pw, ph, spine_pal, None, face=face, rivets=False, seed_name=name, thin_part=True)
    return _fn


# =============================================================================
# Software 3D Z-Buffered Cuboid Renderer (For Visual QA of Every 3D JSON Model!)
# =============================================================================

def _rot_matrix_euler_xyz(rx_deg: float, ry_deg: float, rz_deg: float) -> np.ndarray:
    rx, ry, rz = math.radians(rx_deg), math.radians(ry_deg), math.radians(rz_deg)
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    mx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]], dtype=np.float32)
    my = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]], dtype=np.float32)
    mz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]], dtype=np.float32)
    return mz @ my @ mx  # X -> Y -> Z order matching MC 1.21.11+


def render_item_model_3d_preview(
    model_json: Dict[str, Any],
    tex_img: Image.Image,
    overlay_json: Optional[Dict[str, Any]] = None,
    overlay_img: Optional[Image.Image] = None,
    size: int = 180,
    yaw_deg: float = -38.0,
    pitch_deg: float = 20.0,
    bg_rgb: Tuple[int, int, int] = (24, 27, 38),
) -> Image.Image:
    """True painter/z-buffer orthographic 3D preview renderer for MC item JSON models."""
    tex_arr = np.asarray(tex_img.convert("RGBA"), dtype=np.uint8)
    th, tw = tex_arr.shape[:2]

    # Collect all transformed quads across base + optional overlay
    layers: List[Tuple[Dict[str, Any], np.ndarray, bool]] = [(model_json, tex_arr, False)]
    if overlay_json is not None and overlay_img is not None:
        ov_arr = np.asarray(overlay_img.convert("RGBA"), dtype=np.uint8)
        # If animated strip (height > width), take first frame (top square)
        if ov_arr.shape[0] > ov_arr.shape[1]:
            ov_arr = ov_arr[:ov_arr.shape[1], :, :]
        layers.append((overlay_json, ov_arr, True))

    # Camera rotation: view from front-right-up; camera-space key light matches real MC daylight on BOTH front & rear views!
    cam_r = _rot_matrix_euler_xyz(pitch_deg, yaw_deg, 0.0)
    cam_light = np.array([0.32, 0.62, 0.72], dtype=np.float32)
    cam_light /= np.linalg.norm(cam_light)

    # First pass: collect all vertices to auto-fit framing cleanly
    quads: List[Tuple[np.ndarray, np.ndarray, np.ndarray, np.ndarray, int, bool]] = []
    all_pts = []

    face_defs = {
        "north": ((0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0), (0, 0, -1)),
        "south": ((1, 0, 1), (0, 0, 1), (0, 1, 1), (1, 1, 1), (0, 0, 1)),
        "west":  ((0, 0, 1), (0, 0, 0), (0, 1, 0), (0, 1, 1), (-1, 0, 0)),
        "east":  ((1, 0, 0), (1, 0, 1), (1, 1, 1), (1, 1, 0), (1, 0, 0)),
        "up":    ((0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1), (0, 1, 0)),
        "down":  ((0, 0, 1), (1, 0, 1), (1, 0, 0), (0, 0, 0), (0, -1, 0)),
    }

    for mdoc, t_arr, is_ov in layers:
        for el in mdoc.get("elements", []):
            fx, fy, fz = el["from"]
            tx, ty, tz = el["to"]
            em = int(el.get("light_emission", 0))
            rot = el.get("rotation")
            if rot:
                ox, oy, oz = rot.get("origin", [8.0, 8.0, 8.0])
                origin = np.array([ox, oy, oz], dtype=np.float32)
                if "axis" in rot and "angle" in rot:
                    ax, ang = rot["axis"], float(rot["angle"])
                    rx = ang if ax == "x" else 0.0
                    ry = ang if ax == "y" else 0.0
                    rz = ang if ax == "z" else 0.0
                    rmat = _rot_matrix_euler_xyz(rx, ry, rz)
                else:
                    rmat = _rot_matrix_euler_xyz(
                        float(rot.get("x", 0.0)),
                        float(rot.get("y", 0.0)),
                        float(rot.get("z", 0.0)),
                    )
            else:
                origin = np.array([8.0, 8.0, 8.0], dtype=np.float32)
                rmat = np.eye(3, dtype=np.float32)

            for fname, fdata in el.get("faces", {}).items():
                if fname not in face_defs:
                    continue
                c0, c1, c2, c3, nrm = face_defs[fname]
                pts = []
                for cx, cy, cz in (c0, c1, c2, c3):
                    p = np.array([
                        fx if cx == 0 else tx,
                        fy if cy == 0 else ty,
                        fz if cz == 0 else tz,
                    ], dtype=np.float32)
                    p = (rmat @ (p - origin)) + origin
                    p_cam = cam_r @ (p - np.array([8.0, 8.0, 8.0], dtype=np.float32))
                    pts.append(p_cam)
                pts_arr = np.stack(pts, axis=0)
                n_world = rmat @ np.array(nrm, dtype=np.float32)
                n_cam = cam_r @ n_world
                if n_cam[2] < -0.02 and not is_ov:
                    # Back-face cull for opaque base boxes (camera looks down -Z, +Z toward viewer)
                    pass
                uv = fdata.get("uv", [0.0, 0.0, 16.0, 16.0])
                quads.append((pts_arr, n_cam, np.array(uv, dtype=np.float32), t_arr, em, is_ov))
                all_pts.append(pts_arr)

    canvas = np.zeros((size, size, 4), dtype=np.uint8)
    canvas[..., :3] = bg_rgb
    canvas[..., 3] = 255
    # Subtle radial vignette background
    yy, xx = np.mgrid[0:size, 0:size]
    rad = np.sqrt(((xx - size * 0.5) / (size * 0.5)) ** 2 + ((yy - size * 0.5) / (size * 0.5)) ** 2)
    vig = np.clip(1.08 - rad * 0.28, 0.72, 1.08)
    for ch in range(3):
        canvas[..., ch] = np.clip(canvas[..., ch].astype(np.float32) * vig, 0, 255).astype(np.uint8)

    if not all_pts:
        return Image.fromarray(canvas, mode="RGBA")

    pts_cat = np.concatenate(all_pts, axis=0)
    xmin, ymin = pts_cat[:, 0].min(), pts_cat[:, 1].min()
    xmax, ymax = pts_cat[:, 0].max(), pts_cat[:, 1].max()
    cx_b, cy_b = (xmin + xmax) * 0.5, (ymin + ymax) * 0.5
    span = max(xmax - xmin, ymax - ymin, 12.0)
    scale = (size * 0.78) / span

    zbuf = np.full((size, size), -1e9, dtype=np.float32)

    # Sort overlays after opaque base
    quads_opaque = [q for q in quads if not q[5]]
    quads_ov = [q for q in quads if q[5]]

    def raster_quad(pts3: np.ndarray, n_world: np.ndarray, uv: np.ndarray,
                    t_arr: np.ndarray, em: int, is_ov: bool) -> None:
        # Project to screen
        sx = (pts3[:, 0] - cx_b) * scale + size * 0.5
        sy = -(pts3[:, 1] - cy_b) * scale + size * 0.5
        sz = pts3[:, 2]

        # Camera-space MC-faithful lighting (preserves crisp discrete pixel shading on every orientation!)
        if em >= 10:
            shade = 1.06 if em >= 14 else 0.98
        else:
            n_u = n_world / (np.linalg.norm(n_world) or 1.0)
            ndotl = abs(float(np.dot(n_u, cam_light)))
            shade = 0.68 + 0.34 * ndotl

        th_l, tw_l = t_arr.shape[:2]
        u0, v0, u1, v1 = uv / 16.0
        uv_tri = [
            ((0, 1, 2), ((u0, v1), (u1, v1), (u1, v0))),
            ((0, 2, 3), ((u0, v1), (u1, v0), (u0, v0))),
        ]
        for (i0, i1, i2), (t0, t1, t2) in uv_tri:
            x0, y0, z0 = sx[i0], sy[i0], sz[i0]
            x1, y1, z1 = sx[i1], sy[i1], sz[i1]
            x2, y2, z2 = sx[i2], sy[i2], sz[i2]
            bx0 = max(0, int(math.floor(min(x0, x1, x2))))
            bx1 = min(size - 1, int(math.ceil(max(x0, x1, x2))))
            by0 = max(0, int(math.floor(min(y0, y1, y2))))
            by1 = min(size - 1, int(math.ceil(max(y0, y1, y2))))
            if bx1 < bx0 or by1 < by0:
                continue
            denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
            if abs(denom) < 1e-4:
                continue
            gx = np.arange(bx0, bx1 + 1, dtype=np.float32) + 0.5
            gy = np.arange(by0, by1 + 1, dtype=np.float32) + 0.5
            px, py = np.meshgrid(gx, gy)
            w0 = ((y1 - y2) * (px - x2) + (x2 - x1) * (py - y2)) / denom
            w1 = ((y2 - y0) * (px - x2) + (x0 - x2) * (py - y2)) / denom
            w2 = 1.0 - w0 - w1
            inside = (w0 >= -0.001) & (w1 >= -0.001) & (w2 >= -0.001)
            if not inside.any():
                continue
            zz = w0 * z0 + w1 * z1 + w2 * z2
            sub_z = zbuf[by0:by1 + 1, bx0:bx1 + 1]
            vis = inside & (zz > (sub_z - (0.05 if is_ov else 0.0)))
            if not vis.any():
                continue
            uu = np.clip(np.floor((w0 * t0[0] + w1 * t1[0] + w2 * t2[0]) * tw_l), 0, tw_l - 1).astype(np.int32)
            vv = np.clip(np.floor((w0 * t0[1] + w1 * t1[1] + w2 * t2[1]) * th_l), 0, th_l - 1).astype(np.int32)
            sampled = t_arr[vv, uu]
            alpha = sampled[..., 3]
            vis = vis & (alpha > 15)
            if not vis.any():
                continue
            ys_v, xs_v = np.where(vis)
            cy_v, cx_v = ys_v + by0, xs_v + bx0
            src_rgb = np.clip(sampled[ys_v, xs_v, :3].astype(np.float32) * shade, 0, 255)
            if not is_ov and (alpha[ys_v, xs_v] >= 250).all():
                canvas[cy_v, cx_v, :3] = src_rgb.astype(np.uint8)
                zbuf[cy_v, cx_v] = zz[ys_v, xs_v]
            else:
                a_f = (alpha[ys_v, xs_v].astype(np.float32) / 255.0)[:, None]
                dst_rgb = canvas[cy_v, cx_v, :3].astype(np.float32)
                if is_ov and em >= 10:
                    # Additive-tinted luminous enhancement overlay!
                    blended = np.clip(dst_rgb * (1.0 - a_f * 0.45) + src_rgb * (a_f * 1.15), 0, 255)
                else:
                    blended = dst_rgb * (1.0 - a_f) + src_rgb * a_f
                canvas[cy_v, cx_v, :3] = blended.astype(np.uint8)
                if not is_ov:
                    zbuf[cy_v, cx_v] = zz[ys_v, xs_v]

    for q in quads_opaque:
        raster_quad(*q)
    for q in quads_ov:
        raster_quad(*q)

    return Image.fromarray(canvas, mode="RGBA")


# =============================================================================
# PART 2: 3D Weapons, Offhands, Bow Pull Frames, 3D Relics, Overlays & items/*.json
# =============================================================================

# Carefully tuned MC 26.1.2 Display Transforms (grip centered at [8, 8, 8]):
# - Third-person: 1.25x (greatsword/staff/jian) to 1.45x (long spear) heroic ARPG presence
# - First-person: 0.75x ~ 0.90x shifted slightly right/down so weapon covers <20% of viewport
# - Back-mounted offhands (quiver/sword_case/tassel): invisible/tucked in firstperson_lefthand!

DISPLAY_PRESETS: Dict[str, Dict[str, Any]] = {
    "greatsword": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0, 2.5, 1.0], "scale": [1.28, 1.28, 1.28]},
        "thirdperson_lefthand":  {"rotation": [0, 90, 0],  "translation": [0, 2.5, 1.0], "scale": [1.28, 1.28, 1.28]},
        "firstperson_righthand": {"rotation": [-12, -82, 8], "translation": [2.2, -1.6, -1.2], "scale": [0.80, 0.80, 0.80]},
        "firstperson_lefthand":  {"rotation": [-12, 82, -8], "translation": [2.2, -1.6, -1.2], "scale": [0.80, 0.80, 0.80]},
        "ground": {"rotation": [0, 0, 45], "translation": [0, 4.0, 0], "scale": [0.55, 0.55, 0.55]},
        "gui":    {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [0.52, 0.52, 0.52]},
        "fixed":  {"rotation": [0, 0, 45], "translation": [0, 0, 0], "scale": [0.60, 0.60, 0.60]},
    },
    "shield": {
        "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [1.5, -1.0, 1.5], "scale": [1.12, 1.12, 1.12]},
        "thirdperson_lefthand":  {"rotation": [0, -90, 0], "translation": [1.5, -1.0, 1.5], "scale": [1.12, 1.12, 1.12]},
        "firstperson_righthand": {"rotation": [6, 108, -4], "translation": [2.5, -3.5, -1.5], "scale": [0.76, 0.76, 0.76]},
        "firstperson_lefthand":  {"rotation": [6, -108, 4], "translation": [2.5, -3.5, -1.5], "scale": [0.76, 0.76, 0.76]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3.0, 0], "scale": [0.55, 0.55, 0.55]},
        "gui":    {"rotation": [12, 155, 0], "translation": [0, -0.5, 0], "scale": [0.65, 0.65, 0.65]},
        "fixed":  {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.68, 0.68, 0.68]},
    },
    "staff": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0, 2.0, 1.0], "scale": [1.26, 1.26, 1.26]},
        "thirdperson_lefthand":  {"rotation": [0, 90, 0],  "translation": [0, 2.0, 1.0], "scale": [1.26, 1.26, 1.26]},
        "firstperson_righthand": {"rotation": [-14, -85, 6], "translation": [2.0, -2.0, -1.0], "scale": [0.82, 0.82, 0.82]},
        "firstperson_lefthand":  {"rotation": [-14, 85, -6], "translation": [2.0, -2.0, -1.0], "scale": [0.82, 0.82, 0.82]},
        "ground": {"rotation": [0, 0, 45], "translation": [0, 4.0, 0], "scale": [0.52, 0.52, 0.52]},
        "gui":    {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [0.50, 0.50, 0.50]},
        "fixed":  {"rotation": [0, 0, 45], "translation": [0, 0, 0], "scale": [0.56, 0.56, 0.56]},
    },
    "grimoire": {
        "thirdperson_righthand": {"rotation": [28, -20, 0], "translation": [0, 1.5, 2.5], "scale": [0.95, 0.95, 0.95]},
        "thirdperson_lefthand":  {"rotation": [28, 20, 0],  "translation": [0, 1.5, 2.5], "scale": [0.95, 0.95, 0.95]},
        "firstperson_righthand": {"rotation": [18, -32, 6], "translation": [2.2, -2.4, -0.8], "scale": [0.75, 0.75, 0.75]},
        "firstperson_lefthand":  {"rotation": [18, 32, -6], "translation": [2.2, -2.4, -0.8], "scale": [0.75, 0.75, 0.75]},
        "ground": {"rotation": [25, 0, 0], "translation": [0, 3.0, 0], "scale": [0.60, 0.60, 0.60]},
        "gui":    {"rotation": [32, -30, 8], "translation": [0, 0, 0], "scale": [0.78, 0.78, 0.78]},
        "fixed":  {"rotation": [25, 0, 0], "translation": [0, 0, 0], "scale": [0.75, 0.75, 0.75]},
    },
    "bow": {
        "thirdperson_righthand": {"rotation": [-80, 260, -40], "translation": [-1.0, -2.0, 2.5], "scale": [1.18, 1.18, 1.18]},
        "thirdperson_lefthand":  {"rotation": [-80, -280, 40], "translation": [-1.0, -2.0, 2.5], "scale": [1.18, 1.18, 1.18]},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.5, -1.2, 0.5], "scale": [0.85, 0.85, 0.85]},
        "firstperson_lefthand":  {"rotation": [0, 90, -25], "translation": [1.5, -1.2, 0.5], "scale": [0.85, 0.85, 0.85]},
        "ground": {"rotation": [0, 0, 45], "translation": [0, 3.5, 0], "scale": [0.55, 0.55, 0.55]},
        "gui":    {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [0.58, 0.58, 0.58]},
        "fixed":  {"rotation": [0, 0, 45], "translation": [0, 0, 0], "scale": [0.62, 0.62, 0.62]},
    },
    "back_offhand": {
        # Designed for back-mounted quiver / sword box / martial waist tassel:
        # Clean thirdperson showcase; ultra-minimized in firstperson_lefthand so left hand never blocks FPS view!
        "thirdperson_righthand": {"rotation": [12, 0, -24], "translation": [0.0, 1.5, 2.0], "scale": [0.95, 0.95, 0.95]},
        "thirdperson_lefthand":  {"rotation": [12, 0, 24],  "translation": [0.0, 1.5, 2.0], "scale": [0.95, 0.95, 0.95]},
        "firstperson_righthand": {"rotation": [10, -25, 0], "translation": [2.0, -3.5, -1.5], "scale": [0.65, 0.65, 0.65]},
        "firstperson_lefthand":  {"rotation": [0, 0, 0],    "translation": [0.0, -14.0, 0.0], "scale": [0.001, 0.001, 0.001]},
        "ground": {"rotation": [0, 0, 22], "translation": [0, 3.0, 0], "scale": [0.58, 0.58, 0.58]},
        "gui":    {"rotation": [18, -32, -16], "translation": [0, 0, 0], "scale": [0.66, 0.66, 0.66]},
        "fixed":  {"rotation": [0, 0, -18], "translation": [0, 0, 0], "scale": [0.68, 0.68, 0.68]},
    },
    "jian": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0, 2.2, 1.0], "scale": [1.25, 1.25, 1.25]},
        "thirdperson_lefthand":  {"rotation": [0, 90, 0],  "translation": [0, 2.2, 1.0], "scale": [1.25, 1.25, 1.25]},
        "firstperson_righthand": {"rotation": [-14, -84, 10], "translation": [2.2, -1.4, -1.0], "scale": [0.84, 0.84, 0.84]},
        "firstperson_lefthand":  {"rotation": [-14, 84, -10], "translation": [2.2, -1.4, -1.0], "scale": [0.84, 0.84, 0.84]},
        "ground": {"rotation": [0, 0, 45], "translation": [0, 4.0, 0], "scale": [0.55, 0.55, 0.55]},
        "gui":    {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [0.52, 0.52, 0.52]},
        "fixed":  {"rotation": [0, 0, 45], "translation": [0, 0, 0], "scale": [0.58, 0.58, 0.58]},
    },
    "spear": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0, 3.0, 1.2], "scale": [1.45, 1.45, 1.45]},
        "thirdperson_lefthand":  {"rotation": [0, 90, 0],  "translation": [0, 3.0, 1.2], "scale": [1.45, 1.45, 1.45]},
        "firstperson_righthand": {"rotation": [-18, -86, 8], "translation": [2.4, -2.5, -1.4], "scale": [0.78, 0.78, 0.78]},
        "firstperson_lefthand":  {"rotation": [-18, 86, -8], "translation": [2.4, -2.5, -1.4], "scale": [0.78, 0.78, 0.78]},
        "ground": {"rotation": [0, 0, 45], "translation": [0, 4.0, 0], "scale": [0.48, 0.48, 0.48]},
        "gui":    {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [0.44, 0.44, 0.44]},
        "fixed":  {"rotation": [0, 0, 45], "translation": [0, 0, 0], "scale": [0.52, 0.52, 0.52]},
    },
    "flute": {
        "thirdperson_righthand": {"rotation": [8, -90, 18], "translation": [0, 1.5, 1.0], "scale": [1.18, 1.18, 1.18]},
        "thirdperson_lefthand":  {"rotation": [8, 90, -18], "translation": [0, 1.5, 1.0], "scale": [1.18, 1.18, 1.18]},
        "firstperson_righthand": {"rotation": [-8, -76, 22], "translation": [1.8, -1.2, -0.6], "scale": [0.88, 0.88, 0.88]},
        "firstperson_lefthand":  {"rotation": [-8, 76, -22], "translation": [1.8, -1.2, -0.6], "scale": [0.88, 0.88, 0.88]},
        "ground": {"rotation": [0, 0, 45], "translation": [0, 3.0, 0], "scale": [0.60, 0.60, 0.60]},
        "gui":    {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [0.64, 0.64, 0.64]},
        "fixed":  {"rotation": [0, 0, 45], "translation": [0, 0, 0], "scale": [0.66, 0.66, 0.66]},
    },
    "furnace": {
        "thirdperson_righthand": {"rotation": [8, -25, 0], "translation": [0, 2.2, 1.8], "scale": [0.95, 0.95, 0.95]},
        "thirdperson_lefthand":  {"rotation": [8, 25, 0],  "translation": [0, 2.2, 1.8], "scale": [0.95, 0.95, 0.95]},
        "firstperson_righthand": {"rotation": [6, -22, 0], "translation": [2.2, -2.0, -1.0], "scale": [0.75, 0.75, 0.75]},
        "firstperson_lefthand":  {"rotation": [6, 22, 0],  "translation": [2.2, -2.0, -1.0], "scale": [0.75, 0.75, 0.75]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3.0, 0], "scale": [0.60, 0.60, 0.60]},
        "gui":    {"rotation": [22, -32, 0], "translation": [0, 0, 0], "scale": [0.78, 0.78, 0.78]},
        "fixed":  {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.76, 0.76, 0.76]},
    },
    "relic": {
        "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 2.5, 1.5], "scale": [0.85, 0.85, 0.85]},
        "thirdperson_lefthand":  {"rotation": [0, 0, 0], "translation": [0, 2.5, 1.5], "scale": [0.85, 0.85, 0.85]},
        "firstperson_righthand": {"rotation": [0, -25, 0], "translation": [2.0, -2.0, -1.0], "scale": [0.72, 0.72, 0.72]},
        "firstperson_lefthand":  {"rotation": [0, 25, 0],  "translation": [2.0, -2.0, -1.0], "scale": [0.72, 0.72, 0.72]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3.5, 0], "scale": [0.65, 0.65, 0.65]},
        "gui":    {"rotation": [18, -28, 0], "translation": [0, 0, 0], "scale": [0.85, 0.85, 0.85]},
        "fixed":  {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.82, 0.82, 0.82]},
    },
}


# -----------------------------------------------------------------------------
# Enhancement Overlay Animated Textures (+5 / +10 / +15, Western & Eastern)
# -----------------------------------------------------------------------------

def generate_enhancement_overlay_textures() -> Dict[str, Image.Image]:
    """Generate crisp flowing +5/+10/+15 overlay textures & .png.mcmeta animation descriptors."""
    out: Dict[str, Image.Image] = {}
    specs = [
        # (filename_stem, primary_rgb, highlight_rgb, tier, frames)
        ("enhance_west_5",  (228, 184, 84),  (255, 240, 178), 5,  4),
        ("enhance_west_10", (255, 126, 28),  (255, 232, 138), 10, 8),
        ("enhance_west_15", (255, 86, 24),   (255, 250, 214), 15, 8),
        ("enhance_east_5",  (42, 198, 188),  (192, 255, 252), 5,  4),
        ("enhance_east_10", (26, 216, 212),  (234, 255, 255), 10, 8),
        ("enhance_east_15", (102, 244, 248), (255, 244, 188), 15, 8),
    ]
    size = 32
    for stem, c_pri, c_hi, tier, n_frames in specs:
        strip = np.zeros((size * n_frames, size, 4), dtype=np.uint8)
        for f in range(n_frames):
            phase = (f / n_frames) * size
            frame = np.zeros((size, size, 4), dtype=np.uint8)
            for y in range(size):
                for x in range(size):
                    edge = min(x, y, size - 1 - x, size - 1 - y)
                    # Subtle luminous edge rim for +5, diagonal arcane/qi veins for +10 & +15
                    a = 0
                    col = c_pri
                    if edge == 0:
                        a = 120 if tier == 5 else (165 if tier == 10 else 210)
                        col = c_hi if (x + y + int(phase)) % 6 < 2 else c_pri
                    elif edge == 1 and tier >= 10:
                        a = 95 if tier == 10 else 135
                    if tier >= 10:
                        # Flowing upward chevron / qi ribbon wave
                        wave_y = (y + phase) % size
                        diag = abs(((x - 16) * 0.75 + wave_y) % 10.0 - 5.0)
                        diag2 = abs((-(x - 16) * 0.75 + wave_y) % 10.0 - 5.0)
                        d = min(diag, diag2)
                        if d < (0.85 if tier == 10 else 1.25):
                            a = max(a, 195 if tier == 10 else 235)
                            col = c_hi if d < 0.45 else c_pri
                    elif tier == 5:
                        # Clean corner rune sparkles scrolling gently
                        if (x in (2, 3, size - 3, size - 4)) and ((y + int(phase)) % 8 < 2):
                            a = max(a, 150)
                            col = c_hi
                    if a > 0:
                        frame[y, x] = (col[0], col[1], col[2], a)
            strip[f * size:(f + 1) * size, :, :] = frame
        img = Image.fromarray(strip, mode="RGBA")
        png_path = TEX_ITEM3D_DIR / "overlay" / f"{stem}.png"
        save_png(png_path, img)
        mcmeta = {
            "animation": {
                "frametime": 3 if tier == 5 else 2,
                "interpolate": True,
            }
        }
        save_json(Path(str(png_path) + ".mcmeta"), mcmeta)
        out[stem] = img
    return out


# -----------------------------------------------------------------------------
# 3D Model Builders per Weapon / Offhand / Relic Archetype (Grip ALWAYS at [8,8,8])
# -----------------------------------------------------------------------------

# =============================================================================
# Wave 3 Cataclysm 1:1 Sculpted 3D Weapon, Offhand, Bow & Relic Builders
# (True 128x128 1:1 UV Atlas, Razor-Thin 0.28~0.38u Beveled Blades, Grip [8,8,8])
# =============================================================================

OvBoxList = List[Tuple[Tuple[float, float, float], Tuple[float, float, float], Optional[Dict[str, Any]]]]


def _build_greatsword_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """
    Paladin Greatsword (T1 Iron Benchmark / T2 Ashen Ember / T3 Dawnbreaker Seraph).
    Razor-thin 0.34~0.38u double-bevel cutting blade + raised diamond fuller spine +
    riveted ricasso + swept Gothic/Seraph quillons + faceted gem + stitched grip!
    """
    disp = dict(DISPLAY_PRESETS["greatsword"])
    disp["firstperson_righthand"] = {"rotation": [-14, -76, 10], "translation": [2.4, -1.8, -1.5], "scale": [0.76, 0.76, 0.76]}
    disp["firstperson_lefthand"]  = {"rotation": [-14, 76, -10], "translation": [2.4, -1.8, -1.5], "scale": [0.76, 0.76, 0.76]}
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", disp, atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_guard = _pf_plate(CAT_DARK_STEEL, rivets=True)
        p_trim  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_grip  = _pf_leather(CAT_LEATHER)
        p_gem   = _pf_gem(CAT_SAPPHIRE)
        p_edge  = _pf_blade_edge(CAT_SILVER_BLADE, fuller_pal=CAT_DARK_STEEL, nicks=True)
        p_spine = _pf_blade_spine(CAT_DARK_STEEL, fuller_pal=CAT_UNDER_IRON, inlay_pal=CAT_ANTIQUE_GOLD)
        gem_em, spine_em = 6, 0
    elif tier == 2:
        p_guard = _pf_plate(CAT_DARK_STEEL, rivets=True)
        p_trim  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_grip  = _pf_leather(CAT_CRIMSON_CLOTH)
        p_gem   = _pf_gem(CAT_EMBER[1:])
        p_edge  = _pf_blade_edge(CAT_DARK_STEEL, fuller_pal=CAT_UNDER_IRON, edge_rim_pal=CAT_SILVER_BLADE, nicks=True)
        def p_ashen_spine(face: str, pw: int, ph: int, name: str) -> np.ndarray:
            if face in ("north", "south"):
                arr = paint_forged_plate(pw, ph, CAT_DARK_STEEL, None, face=face, rivets=False, seed_name=name, thin_part=True)
                cx = pw // 2
                for y in range(1, max(2, ph - 1)):
                    set_px(arr, cx, y, CAT_EMBER[5] if y % 4 != 0 else CAT_EMBER[6])
                    if cx - 1 >= 0:
                        set_px(arr, cx - 1, y, CAT_EMBER[3])
                    if cx + 1 < pw:
                        set_px(arr, cx + 1, y, CAT_EMBER[2])
                return arr
            return paint_forged_plate(pw, ph, CAT_DARK_STEEL, None, face=face, rivets=False, seed_name=name, thin_part=True)
        p_spine = p_ashen_spine
        gem_em, spine_em = 13, 13
    else:
        p_guard = _pf_plate(CAT_DARK_STEEL, rivets=True)
        p_trim  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_grip  = _pf_leather(CAT_DARK_STEEL)
        p_gem   = _pf_gem(CAT_HOLY_GEM)
        p_edge  = _pf_blade_edge(CAT_SILVER_BLADE, fuller_pal=CAT_DARK_STEEL, edge_rim_pal=CAT_HOLY_GEM, nicks=False)
        p_spine = _pf_blade_spine(CAT_ANTIQUE_GOLD, glow_pal=CAT_HOLY_GEM)
        gem_em, spine_em = 15, 14

    # 1. Faceted Diamond Pommel & Stitched Leather Grip centered on [8, 8, 8]
    m.add_part("pommel_diamond", (7.05, 1.9, 7.25), (8.95, 3.8, 8.75), p_guard,
               rot={"origin": [8.0, 2.85, 8.0], "z": 45.0})
    m.add_part("pommel_inlay", (7.55, 2.4, 7.05), (8.45, 3.3, 8.95), p_gem if tier >= 2 else p_trim,
               rot={"origin": [8.0, 2.85, 8.0], "z": 45.0}, light_emission=gem_em if tier >= 2 else 0)
    m.add_part("pommel_collar", (7.3, 3.6, 7.35), (8.7, 4.3, 8.65), p_trim)
    m.add_part("grip_shaft", (7.45, 4.2, 7.5), (8.55, 10.3, 8.5), p_grip)
    m.add_part("grip_mid_ring", (7.25, 6.8, 7.3), (8.75, 7.5, 8.7), p_trim)

    # 2. Swept Gothic / Seraph Wing Crossguard + Faceted Jewel Boss
    m.add_part("guard_boss", (6.5, 10.1, 7.1), (9.5, 12.3, 8.9), p_guard)
    m.add_part("guard_boss_trim", (6.8, 10.4, 6.95), (9.2, 12.0, 9.05), p_trim)
    m.add_part("guard_gem", (7.35, 10.75, 6.82), (8.65, 11.75, 9.18), p_gem,
               rot={"origin": [8.0, 11.25, 8.0], "z": 45.0}, light_emission=gem_em)

    if tier == 1:
        m.add_part("quillon_l", (2.6, 10.55, 7.35), (7.1, 11.75, 8.65), p_guard,
                   rot={"origin": [7.0, 11.15, 8.0], "z": -14.0})
        m.add_part("quillon_r", (8.9, 10.55, 7.35), (13.4, 11.75, 8.65), p_guard,
                   rot={"origin": [9.0, 11.15, 8.0], "z": 14.0})
        m.add_part("finial_l", (1.85, 11.3, 7.45), (3.1, 12.85, 8.55), p_trim,
                   rot={"origin": [2.7, 11.8, 8.0], "z": -28.0})
        m.add_part("finial_r", (12.9, 11.3, 7.45), (14.15, 12.85, 8.55), p_trim,
                   rot={"origin": [13.3, 11.8, 8.0], "z": 28.0})
    elif tier == 2:
        # Swept Ashen Flame-Wing Quillons
        m.add_part("quillon_l", (2.0, 10.45, 7.3), (7.1, 11.85, 8.7), p_trim,
                   rot={"origin": [7.0, 11.15, 8.0], "z": -18.0})
        m.add_part("quillon_r", (8.9, 10.45, 7.3), (14.0, 11.85, 8.7), p_trim,
                   rot={"origin": [9.0, 11.15, 8.0], "z": 18.0})
        m.add_part("finial_l", (1.3, 11.8, 7.45), (3.1, 14.2, 8.55), p_guard,
                   rot={"origin": [2.3, 12.4, 8.0], "z": 22.0})
        m.add_part("finial_r", (12.9, 11.8, 7.45), (14.7, 14.2, 8.55), p_guard,
                   rot={"origin": [13.7, 12.4, 8.0], "z": -22.0})
    else:
        # Dawnbreaker Seraph Dual-Tier Winged Cathedral Guard
        m.add_part("wing_lo_l", (1.5, 10.55, 7.32), (7.2, 11.95, 8.68), p_trim,
                   rot={"origin": [7.0, 11.2, 8.0], "z": -22.0})
        m.add_part("wing_lo_r", (8.8, 10.55, 7.32), (14.5, 11.95, 8.68), p_trim,
                   rot={"origin": [9.0, 11.2, 8.0], "z": 22.0})
        m.add_part("wing_hi_l", (0.7, 12.2, 7.52), (4.2, 14.4, 8.48), p_trim,
                   rot={"origin": [2.8, 12.8, 8.0], "z": -34.0})
        m.add_part("wing_hi_r", (11.8, 12.2, 7.52), (15.3, 14.4, 8.48), p_trim,
                   rot={"origin": [13.2, 12.8, 8.0], "z": 34.0})

    # 3. Riveted Ricasso Collar (护刃座)
    rw = 1.65 if tier == 1 else (1.80 if tier == 2 else 1.95)
    m.add_part("ricasso_plate", (8.0 - rw, 12.2, 7.42), (8.0 + rw, 14.2, 8.58), p_guard)
    m.add_part("ricasso_trim", (8.0 - rw - 0.15, 13.7, 7.35), (8.0 + rw + 0.15, 14.35, 8.65), p_trim)

    # 4. Razor-Thin Double-Bevel Diamond Blade (0.34~0.38u edge + raised central spine + 3-step needle taper!)
    bw = 1.75 if tier == 1 else (1.92 if tier == 2 else 2.05)
    et = 0.17 if tier == 1 else 0.18  # total thickness 0.34u ~ 0.36u!
    m.add_part("blade_edge", (8.0 - bw, 14.1, 8.0 - et), (8.0 + bw, 25.0, 8.0 + et), p_edge, px_per_u=2.4)
    ov_boxes.append(((8.0 - bw - 0.15, 14.2, 8.0 - et - 0.15), (8.0 + bw + 0.15, 25.1, 8.0 + et + 0.15), None))
    m.add_part("blade_spine", (8.0 - bw * 0.50, 14.2, 7.62), (8.0 + bw * 0.50, 26.2, 8.38),
               p_spine, light_emission=spine_em, px_per_u=2.4)

    m.add_part("taper_1", (8.0 - bw * 0.80, 24.9, 8.0 - et + 0.01), (8.0 + bw * 0.80, 27.6, 8.0 + et - 0.01), p_edge, px_per_u=2.4)
    ov_boxes.append(((8.0 - bw * 0.80 - 0.14, 24.9, 7.70), (8.0 + bw * 0.80 + 0.14, 27.7, 8.30), None))
    m.add_part("taper_spine", (8.0 - bw * 0.36, 26.0, 7.68), (8.0 + bw * 0.36, 28.4, 8.32),
               p_spine, light_emission=spine_em, px_per_u=2.4)

    m.add_part("taper_2", (8.0 - bw * 0.54, 27.5, 7.86), (8.0 + bw * 0.54, 29.6, 8.14), p_edge, px_per_u=2.4)
    m.add_part("tip_diamond", (7.22, 29.1, 7.87), (8.78, 30.66, 8.13), p_edge,
               rot={"origin": [8.0, 29.88, 8.0], "z": 45.0}, px_per_u=2.4)
    ov_boxes.append(((7.08, 29.0, 7.73), (8.92, 30.80, 8.27), {"origin": [8.0, 29.88, 8.0], "z": 45.0}))

    if tier == 3:
        # Swept thin golden cathedral edge spurs flanking mid-blade
        m.add_part("spur_l", (5.15, 16.4, 7.80), (6.05, 19.6, 8.20), p_trim, rot={"origin": [5.8, 18.0, 8.0], "z": 16.0})
        m.add_part("spur_r", (9.95, 16.4, 7.80), (10.85, 19.6, 8.20), p_trim, rot={"origin": [10.2, 18.0, 8.0], "z": -16.0})

    return m, m.atlas, ov_boxes


def _build_shield_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Paladin Kite / Radiant Aegis / Ember Bulwark Shield (True 1:1 Sculpted Front & Strapped Back!)."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["shield"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        plate_pal, trim_pal, emb_pal, back_pal, wood_back = CAT_DARK_STEEL, CAT_AGED_BRONZE, CAT_SILVER_BLADE, CAT_ASHWOOD, True
        boss_em = 0
    elif tier == 2:
        plate_pal, trim_pal, emb_pal, back_pal, wood_back = CAT_SILVER_BLADE, CAT_ANTIQUE_GOLD, CAT_HOLY_GEM, CAT_DARK_STEEL, False
        boss_em = 11
    else:
        plate_pal, trim_pal, emb_pal, back_pal, wood_back = CAT_DARK_STEEL, CAT_ANTIQUE_GOLD, CAT_EMBER, CAT_UNDER_IRON, False
        boss_em = 15

    p_trim = _pf_gold(trim_pal)
    p_gem  = _pf_gem(emb_pal[1:] if len(emb_pal) > 6 else emb_pal)
    p_grip = _pf_leather(CAT_LEATHER)

    def p_body(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        if face == "north":
            return paint_shield_front_1to1(pw, ph, plate_pal, trim_pal, emb_pal, tier, seed_name=name)
        if face == "south":
            return paint_shield_back_1to1(pw, ph, back_pal, CAT_DARK_STEEL if wood_back else trim_pal, wood=wood_back)
        return paint_metallic_gold(pw, ph, trim_pal, None, face=face, seed_name=name)

    def p_lower(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        if face == "north":
            return paint_forged_plate(pw, ph, plate_pal, None, face="north", rivets=True, trim_pal=trim_pal, trim_lip="bot", seed_name=name)
        if face == "south":
            return paint_shield_back_1to1(pw, ph, back_pal, CAT_DARK_STEEL, wood=wood_back)
        return paint_metallic_gold(pw, ph, trim_pal, None, face=face, seed_name=name)

    # Back handle centered at [8, 8, 8] + rear arm strap
    m.add_part("handle", (7.45, 6.2, 7.2), (8.55, 9.8, 9.1), p_grip)
    m.add_part("arm_strap", (5.8, 11.4, 7.1), (10.2, 12.6, 8.2), p_grip)

    # Sculpted slim kite/tower shield main plate (0.85u thick!)
    hw = 4.9 if tier == 1 else (5.5 if tier == 2 else 6.0)
    m.add_part("main_plate", (8.0 - hw, 4.2, 6.05), (8.0 + hw, 15.8, 6.95), p_body, px_per_u=2.0, mirror_ns=False)
    ov_boxes.append(((8.0 - hw - 0.16, 4.1, 5.86), (8.0 + hw + 0.16, 15.9, 7.12), None))
    # Tapered lower kite chevron + diamond steel point
    m.add_part("lower_kite", (8.0 - hw * 0.68, 1.5, 6.10), (8.0 + hw * 0.68, 4.3, 6.90), p_lower, px_per_u=2.0, mirror_ns=False)
    m.add_part("kite_point", (6.5, -0.2, 6.16), (9.5, 2.8, 6.84), p_trim, rot={"origin": [8.0, 1.3, 6.5], "z": 45.0})

    # Raised beveled S-curve metallic perimeter frame rails (slim, continuous down the kite bevel!)
    m.add_part("rim_l", (8.0 - hw - 0.35, 4.1, 5.82), (8.0 - hw + 0.45, 16.0, 7.10), p_trim)
    m.add_part("rim_r", (8.0 + hw - 0.45, 4.1, 5.82), (8.0 + hw + 0.35, 16.0, 7.10), p_trim)
    m.add_part("rim_t", (8.0 - hw - 0.20, 15.3, 5.80), (8.0 + hw + 0.20, 16.4, 7.12), p_trim)
    # Angled lower kite border rails seamlessly closing the bottom chevron into kite_point!
    m.add_part("rim_lo_l", (8.0 - hw * 0.96, 0.35, 5.88), (8.0 - hw * 0.78, 4.75, 7.04), p_trim,
               rot={"origin": [8.0 - hw * 0.92, 4.35, 6.46], "z": 36.0})
    m.add_part("rim_lo_r", (8.0 + hw * 0.78, 0.35, 5.88), (8.0 + hw * 0.96, 4.75, 7.04), p_trim,
               rot={"origin": [8.0 + hw * 0.92, 4.35, 6.46], "z": -36.0})

    # Raised Gothic central boss & faceted jewel
    m.add_part("boss_frame", (6.5, 8.3, 5.55), (9.5, 11.3, 6.12), p_trim, rot={"origin": [8.0, 9.8, 5.85], "z": 45.0})
    m.add_part("boss_gem", (7.15, 8.95, 5.32), (8.85, 10.65, 6.00), p_gem,
               rot={"origin": [8.0, 9.8, 5.66], "z": 45.0}, light_emission=boss_em)

    if tier >= 2:
        # Raised Gothic cathedral cross ribs & top crown crest
        m.add_part("cross_v", (7.55, 2.8, 5.78), (8.45, 16.8, 6.12), p_trim)
        m.add_part("cross_h", (8.0 - hw + 0.5, 9.35, 5.78), (8.0 + hw - 0.5, 10.25, 6.12), p_trim)
        m.add_part("crown_arch", (5.4, 16.2, 5.88), (10.6, 17.6, 6.95), p_trim)
    if tier == 3:
        # Swept thin seraph wing-flanges flanking upper shield!
        m.add_part("wing_l", (0.5, 11.6, 6.05), (2.3, 17.6, 6.65), p_trim, rot={"origin": [2.0, 14.2, 6.35], "z": 24.0})
        m.add_part("wing_r", (13.7, 11.6, 6.05), (15.5, 17.6, 6.65), p_trim, rot={"origin": [14.0, 14.2, 6.35], "z": -24.0})

    return m, m.atlas, ov_boxes


def _build_staff_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Elementalist Staff (T1 Apprentice Frost / T2 Cinder Spire / T3 Astral Archstaff)."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["staff"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_shaft  = _pf_wood(CAT_ASHWOOD)
        p_collar = _pf_gold(CAT_AGED_BRONZE)
        p_grip   = _pf_leather(CAT_LEATHER)
        p_gem    = _pf_gem(CAT_SAPPHIRE)
        em = 11
    elif tier == 2:
        p_shaft  = _pf_wood(CAT_EBONY_WOOD)
        p_collar = _pf_gold(CAT_ANTIQUE_GOLD)
        p_grip   = _pf_leather(CAT_CRIMSON_CLOTH)
        p_gem    = _pf_gem(CAT_EMBER[1:])
        em = 14
    else:
        p_shaft  = _pf_plate(CAT_DARK_STEEL, rivets=False, seams=3)
        p_collar = _pf_gold(CAT_ANTIQUE_GOLD)
        p_grip   = _pf_leather(CAT_ARCANE_GEM[:5])
        p_gem    = _pf_gem(CAT_ARCANE_GEM)
        em = 15

    # Sleek tapered shaft (-7.5 .. 21.5), stitched grip centered at [8,8,8]
    m.add_part("shaft_lo", (7.45, -7.2, 7.45), (8.55, 5.5, 8.55), p_shaft, px_per_u=2.0)
    m.add_part("grip", (7.30, 5.4, 7.30), (8.70, 11.2, 8.70), p_grip, px_per_u=2.0)
    m.add_part("shaft_hi", (7.40, 11.1, 7.40), (8.60, 21.4, 8.60), p_shaft, px_per_u=2.0)
    ov_boxes.append(((7.25, 13.8, 7.25), (8.75, 21.5, 8.75), None))

    # Endcap ferrule & decorative sculpted collar bands
    m.add_part("butt_cap", (7.20, -8.8, 7.20), (8.80, -7.0, 8.80), p_collar)
    m.add_part("butt_tip", (7.48, -9.6, 7.48), (8.52, -8.6, 8.52), p_collar, rot={"origin": [8, -9.1, 8], "z": 45})
    m.add_part("grip_ring_lo", (7.20, 5.1, 7.20), (8.80, 5.7, 8.80), p_collar)
    m.add_part("grip_ring_hi", (7.20, 10.9, 7.20), (8.80, 11.5, 8.80), p_collar)
    m.add_part("head_collar", (6.95, 20.6, 6.95), (9.05, 22.5, 9.05), p_collar)

    if tier == 1:
        # Carved bronze twin prongs cradling faceted frost crystal
        m.add_part("prong_l", (6.35, 22.2, 7.55), (7.10, 26.2, 8.45), p_collar, rot={"origin": [7.0, 22.6, 8], "z": 18})
        m.add_part("prong_r", (8.90, 22.2, 7.55), (9.65, 26.2, 8.45), p_collar, rot={"origin": [9.0, 22.6, 8], "z": -18})
        m.add_part("crystal_core", (6.85, 24.4, 6.85), (9.15, 27.6, 9.15), p_gem,
                   rot={"origin": [8, 26.0, 8], "y": 45}, light_emission=em)
        m.add_part("crystal_tip", (7.25, 26.8, 7.25), (8.75, 28.4, 8.75), p_gem,
                   rot={"origin": [8, 27.6, 8], "z": 45}, light_emission=em)
        ov_boxes.append(((6.6, 24.2, 6.6), (9.4, 28.2, 9.4), {"origin": [8, 26.0, 8], "y": 45}))
    elif tier == 2:
        # Sweeping Gothic twin spire claws + blazing ember prism
        m.add_part("prong_lo_l", (4.6, 22.1, 7.5), (5.7, 27.2, 8.5), p_collar, rot={"origin": [6.6, 22.4, 8], "z": 24})
        m.add_part("prong_lo_r", (10.3, 22.1, 7.5), (11.4, 27.2, 8.5), p_collar, rot={"origin": [9.4, 22.4, 8], "z": -24})
        m.add_part("prong_hi_l", (4.8, 26.6, 7.55), (5.8, 30.2, 8.45), p_collar, rot={"origin": [5.2, 27.2, 8], "z": -28})
        m.add_part("prong_hi_r", (10.2, 26.6, 7.55), (11.2, 30.2, 8.45), p_collar, rot={"origin": [10.8, 27.2, 8], "z": 28})
        m.add_part("crystal_core", (6.6, 25.0, 6.6), (9.4, 28.6, 9.4), p_gem,
                   rot={"origin": [8, 26.8, 8], "x": 18, "y": 45}, light_emission=em)
        ov_boxes.append(((6.3, 24.7, 6.3), (9.7, 28.9, 9.7), {"origin": [8, 26.8, 8], "x": 18, "y": 45}))
    else:
        # Astral Archstaff: sculpted golden crescent cradle + continuous tilted diamond astrolabe ring + star crystal!
        m.add_part("cradle_l", (3.8, 21.9, 7.55), (4.7, 27.6, 8.45), p_collar, rot={"origin": [6.3, 22.3, 8], "z": 26})
        m.add_part("cradle_r", (11.3, 21.9, 7.55), (12.2, 27.6, 8.45), p_collar, rot={"origin": [9.7, 22.3, 8], "z": -26})
        # Sleek continuous tilted golden astrolabe ring (4 connected frame bars around [8, 27.2, 8]!)
        ring_rot = {"origin": [8.0, 27.2, 8.0], "x": 26.0, "y": 18.0, "z": 45.0}
        m.add_part("astro_top", (4.7, 30.05, 7.72), (11.3, 30.55, 8.28), p_collar, rot=ring_rot)
        m.add_part("astro_bot", (4.7, 23.85, 7.72), (11.3, 24.35, 8.28), p_collar, rot=ring_rot)
        m.add_part("astro_l",   (4.7, 24.15, 7.72), (5.2, 30.25, 8.28),  p_collar, rot=ring_rot)
        m.add_part("astro_r",   (10.8, 24.15, 7.72), (11.3, 30.25, 8.28), p_collar, rot=ring_rot)
        m.add_part("star_core", (6.5, 25.7, 6.5), (9.5, 28.7, 9.5), p_gem,
                   rot={"origin": [8, 27.2, 8], "x": 35, "y": 45, "z": 20}, light_emission=em)
        ov_boxes.append(((6.1, 25.3, 6.1), (9.9, 29.1, 9.9), {"origin": [8, 27.2, 8], "x": 35, "y": 45, "z": 20}))

    return m, m.atlas, ov_boxes


def _build_grimoire_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Elementalist Open Floating Grimoire (1:1 Scribed Rune Pages + Gold Corner Clasps + Floating Prism)."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["grimoire"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_cover = _pf_leather(CAT_LEATHER)
        p_trim  = _pf_gold(CAT_AGED_BRONZE)
        p_gem   = _pf_gem(CAT_SAPPHIRE)
        rune_c  = (42, 72, 138)
    elif tier == 2:
        p_cover = _pf_plate(CAT_SAPPHIRE, rivets=False, trim_pal=CAT_ANTIQUE_GOLD, trim_lip="top")
        p_trim  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_gem   = _pf_gem(CAT_EMBER[1:])
        rune_c  = (34, 146, 224)
    else:
        p_cover = _pf_plate(CAT_DARK_STEEL, rivets=True, trim_pal=CAT_ANTIQUE_GOLD, trim_lip="top")
        p_trim  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_gem   = _pf_gem(CAT_ARCANE_GEM)
        rune_c  = (124, 96, 240)

    def p_page(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        return paint_grimoire_page_1to1(pw, ph, rune_c, face=face)

    # Sculpted gold-bound spine centered on [8, 8, 8]
    m.add_part("spine", (7.25, 6.25, 4.1), (8.75, 7.35, 11.9), p_trim)
    # Thin splayed book covers (0.45u thick!) + corner brass brackets
    m.add_part("cover_l", (1.9, 6.85, 4.0), (7.6, 7.32, 12.0), p_cover, rot={"origin": [7.6, 7.1, 8], "z": -18}, px_per_u=2.0)
    m.add_part("cover_r", (8.4, 6.85, 4.0), (14.1, 7.32, 12.0), p_cover, rot={"origin": [8.4, 7.1, 8], "z": 18}, px_per_u=2.0)
    # Gold corner clasps on outer edges
    for cz in (4.0, 10.8):
        m.add_part(f"clasp_l_{int(cz)}", (1.75, 6.78, cz), (3.1, 7.42, cz + 1.2), p_trim, rot={"origin": [7.6, 7.1, 8], "z": -18})
        m.add_part(f"clasp_r_{int(cz)}", (12.9, 6.78, cz), (14.25, 7.42, cz + 1.2), p_trim, rot={"origin": [8.4, 7.1, 8], "z": 18})

    # Layered open scribed parchment page stacks (1:1 rune calligraphy on top face!)
    m.add_part("pages_l", (2.4, 7.32, 4.45), (7.7, 8.38, 11.55), p_page, rot={"origin": [7.6, 7.1, 8], "z": -16}, px_per_u=2.2, mirror_ud=False)
    m.add_part("pages_r", (8.3, 7.32, 4.45), (13.6, 8.38, 11.55), p_page, rot={"origin": [8.4, 7.1, 8], "z": 16}, px_per_u=2.2, mirror_ud=False)
    ov_boxes.append(((2.3, 7.25, 4.35), (7.75, 8.52, 11.65), {"origin": [7.6, 7.1, 8], "z": -16}))
    ov_boxes.append(((8.25, 7.25, 4.35), (13.7, 8.52, 11.65), {"origin": [8.4, 7.1, 8], "z": 16}))

    if tier >= 2:
        # Crisp thin turning mid-air parchment page + silk ribbon bookmark!
        m.add_part("turn_page", (7.85, 8.35, 4.65), (12.4, 8.62, 11.35), p_page,
                   rot={"origin": [8.0, 8.35, 8], "z": 52}, px_per_u=2.0, mirror_ud=False)
        m.add_part("bookmark", (7.65, 3.6, 11.45), (8.35, 6.8, 11.95),
                   _pf_tassel(CAT_CINNABAR if tier == 2 else CAT_ARCANE_GEM[:5], CAT_ANTIQUE_GOLD),
                   rot={"origin": [8.0, 6.8, 11.7], "x": 14})
    if tier == 3:
        # Levitating radiant elemental diamond prism + miniature orbiting gold ring!
        m.add_part("lev_prism", (6.8, 11.4, 6.8), (9.2, 13.8, 9.2), p_gem,
                   rot={"origin": [8.0, 12.6, 8.0], "x": 35, "y": 45, "z": 15}, light_emission=15)
        m.add_part("lev_ring", (5.4, 12.35, 7.72), (10.6, 12.85, 8.28), p_trim,
                   rot={"origin": [8.0, 12.6, 8.0], "x": 24, "z": -22})
        ov_boxes.append(((6.5, 11.1, 6.5), (9.5, 14.1, 9.5), {"origin": [8.0, 12.6, 8.0], "x": 35, "y": 45, "z": 15}))

    return m, m.atlas, ov_boxes


def _build_bow_3d(model_id: str, tier: int, pull_stage: int = -1) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Marksman Recurve Longbow (Idle + 3 Pull Stages with Tapered Limbs, Anchored String & Thin Broadhead Arrow!)."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["bow"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_limb   = _pf_wood(CAT_ASHWOOD)
        p_grip   = _pf_leather(CAT_LEATHER)
        p_accent = _pf_plate(CAT_DARK_STEEL, rivets=False)
        p_string = _pf_wood(CAT_PARCHMENT)
        p_arrow  = _pf_blade_edge(CAT_SILVER_BLADE, nicks=False)
        p_shaft  = _pf_wood(CAT_ASHWOOD)
        p_fletch = lambda f, pw, ph, n: paint_feather_fletch_1to1(pw, ph, CAT_RANGER_GREEN)
        str_em = 0
    elif tier == 2:
        p_limb   = _pf_wood(CAT_EBONY_WOOD)
        p_grip   = _pf_leather(CAT_RANGER_GREEN)
        p_accent = _pf_plate(CAT_SILVER_BLADE, rivets=False)
        p_string = _pf_gem(CAT_SAPPHIRE)
        p_arrow  = _pf_blade_edge(CAT_SILVER_BLADE, glow_pal=CAT_JADE_EMIS, nicks=False)
        p_shaft  = _pf_plate(CAT_SILVER_BLADE, rivets=False)
        p_fletch = lambda f, pw, ph, n: paint_feather_fletch_1to1(pw, ph, CAT_SAPPHIRE)
        str_em = 6
    else:
        p_limb   = _pf_plate(CAT_DARK_STEEL, rivets=False, seams=2)
        p_grip   = _pf_leather(CAT_DARK_STEEL)
        p_accent = _pf_gold(CAT_ANTIQUE_GOLD)
        p_string = _pf_gem(CAT_HOLY_GEM)
        p_arrow  = _pf_gem(CAT_ARCANE_GEM)
        p_shaft  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_fletch = lambda f, pw, ph, n: paint_feather_fletch_1to1(pw, ph, CAT_HOLY_GEM)
        str_em = 12

    flex = [0.0, 0.35, 0.72, 1.0][pull_stage + 1]
    limb_bend = 16.0 + 10.0 * flex
    tip_bend = 34.0 + 12.0 * flex
    pull_z = 2.6 + 5.6 * flex

    # Sculpted riser grip centered on [8, 8, 8] + arrow rest flange
    m.add_part("riser_grip", (7.42, 5.3, 7.35), (8.58, 10.7, 8.65), p_grip)
    m.add_part("riser_cap_hi", (7.25, 10.2, 7.10), (8.75, 11.2, 8.90), p_accent)
    m.add_part("riser_cap_lo", (7.25, 4.8, 7.10), (8.75, 5.8, 8.90), p_accent)
    m.add_part("arrow_rest", (7.10, 7.45, 6.75), (8.90, 8.55, 7.45), p_accent)

    # Tapered sculpted upper & lower inner recurve limbs (sleeker 0.92u width!)
    m.add_part("limb_hi", (7.52, 10.8, 7.50), (8.48, 17.5, 8.52), p_limb, rot={"origin": [8, 10.8, 8], "x": limb_bend})
    m.add_part("limb_lo", (7.52, -1.5, 7.50), (8.48, 5.2, 8.52), p_limb, rot={"origin": [8, 5.2, 8], "x": -limb_bend})
    ov_boxes.append(((7.36, 11.0, 7.35), (8.64, 17.5, 8.68), {"origin": [8, 10.8, 8], "x": limb_bend}))
    ov_boxes.append(((7.36, -1.5, 7.35), (8.64, 5.0, 8.68), {"origin": [8, 5.2, 8], "x": -limb_bend}))

    # Tapered outer recurve limb tips + metallic nock collars
    r1_rad = math.radians(limb_bend)
    ty_hi = 10.8 + 6.5 * math.cos(r1_rad)
    tz_hi = 8.0 + 6.5 * math.sin(r1_rad)
    ty_lo = 5.2 - 6.5 * math.cos(r1_rad)

    m.add_part("tip_hi", (7.62, ty_hi, tz_hi - 0.38), (8.38, ty_hi + 5.6, tz_hi + 0.42),
               p_accent if tier >= 2 else p_limb, rot={"origin": [8, ty_hi, tz_hi], "x": tip_bend})
    m.add_part("tip_lo", (7.62, ty_lo - 5.6, tz_hi - 0.38), (8.38, ty_lo, tz_hi + 0.42),
               p_accent if tier >= 2 else p_limb, rot={"origin": [8, ty_lo, tz_hi], "x": -tip_bend})

    if tier == 3:
        # Faceted astral sight crystals flanking recurve bends!
        m.add_part("sight_hi", (7.40, ty_hi - 0.6, tz_hi - 1.15), (8.60, ty_hi + 0.8, tz_hi + 0.05),
                   p_arrow, rot={"origin": [8, ty_hi, tz_hi - 0.55], "x": 45}, light_emission=14)
        m.add_part("sight_lo", (7.40, ty_lo - 0.8, tz_hi - 1.15), (8.60, ty_lo + 0.6, tz_hi + 0.05),
                   p_arrow, rot={"origin": [8, ty_lo, tz_hi - 0.55], "x": 45}, light_emission=14)

    # Exact trigonometrically anchored bowstring from nock_lo to nock_hi!
    r2_rad = math.radians(tip_bend)
    nock_y_hi = ty_hi + 5.3 * math.cos(r2_rad)
    nock_z_hi = tz_hi + 5.3 * math.sin(r2_rad)
    nock_y_lo = ty_lo - 5.3 * math.cos(r2_rad)
    if pull_stage < 0:
        m.add_part("bowstring", (7.88, nock_y_lo, nock_z_hi - 0.14), (8.12, nock_y_hi, nock_z_hi + 0.14),
                   p_string, light_emission=str_em)
    else:
        nock_z = max(nock_z_hi + 1.4, 8.0 + pull_z)
        dz = nock_z - nock_z_hi
        half_span = max(1.0, nock_y_hi - 8.0)
        str_len = math.hypot(dz, half_span)
        ang = math.degrees(math.atan2(dz, half_span))
        m.add_part("str_hi", (7.88, 8.0, nock_z - 0.13), (8.12, 8.0 + str_len, nock_z + 0.13),
                   p_string, rot={"origin": [8, 8.0, nock_z], "x": -ang}, light_emission=str_em)
        m.add_part("str_lo", (7.88, 8.0 - str_len, nock_z - 0.13), (8.12, 8.0, nock_z + 0.13),
                   p_string, rot={"origin": [8, 8.0, nock_z], "x": ang}, light_emission=str_em)
        # Sleek drawn arrow with razor-thin broadhead & diagonal-barbed fletching!
        arr_em = 15 if (tier == 3 and pull_stage == 2) else (10 if tier >= 2 and pull_stage >= 1 else 0)
        m.add_part("arrow_shaft", (7.78, 7.78, nock_z - 14.5), (8.22, 8.22, nock_z + 0.3), p_shaft, light_emission=arr_em)
        m.add_part("broadhead", (7.25, 7.86, nock_z - 16.4), (8.75, 8.14, nock_z - 14.1), p_arrow,
                   rot={"origin": [8, 8, nock_z - 15.2], "y": 45}, light_emission=arr_em)
        m.add_part("fletch_h", (7.05, 7.90, nock_z - 2.8), (8.95, 8.10, nock_z - 0.2), p_fletch, light_emission=arr_em)
        m.add_part("fletch_v", (7.90, 7.05, nock_z - 2.8), (8.10, 8.95, nock_z - 0.2), p_fletch, light_emission=arr_em)

    return m, m.atlas, ov_boxes


def _build_quiver_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Marksman Back-Mounted Quiver (Octagonal Stitched Tube + Riveted Bands + Barbed Arrows)."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["back_offhand"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_body   = lambda f, pw, ph, n: paint_quiver_body_1to1(pw, ph, CAT_LEATHER, CAT_AGED_BRONZE, False)
        p_band   = _pf_gold(CAT_AGED_BRONZE)
        p_shaft  = _pf_wood(CAT_ASHWOOD)
        p_fletch = lambda f, pw, ph, n: paint_feather_fletch_1to1(pw, ph, CAT_RANGER_GREEN)
        em = 0
    elif tier == 2:
        p_body   = lambda f, pw, ph, n: paint_quiver_body_1to1(pw, ph, CAT_RANGER_GREEN, CAT_SILVER_BLADE, False)
        p_band   = _pf_plate(CAT_SILVER_BLADE, rivets=True)
        p_shaft  = _pf_plate(CAT_SILVER_BLADE, rivets=False)
        p_fletch = lambda f, pw, ph, n: paint_feather_fletch_1to1(pw, ph, CAT_SAPPHIRE)
        em = 0
    else:
        p_body   = lambda f, pw, ph, n: paint_quiver_body_1to1(pw, ph, CAT_DARK_STEEL, CAT_ANTIQUE_GOLD, True)
        p_band   = _pf_gold(CAT_ANTIQUE_GOLD)
        p_shaft  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_fletch = lambda f, pw, ph, n: paint_feather_fletch_1to1(pw, ph, CAT_ARCANE_GEM)
        em = 14

    # Octagonal beveled quiver cylinder centered at [8, 8, 8]
    m.add_part("tube_sq", (6.2, 1.5, 6.4), (9.8, 13.4, 9.6), p_body, px_per_u=2.0)
    m.add_part("tube_oct", (6.5, 1.6, 6.7), (9.5, 13.3, 9.3), p_body, rot={"origin": [8, 7.5, 8], "y": 45}, px_per_u=1.8)
    m.add_part("mouth_band", (5.85, 12.1, 6.05), (10.15, 13.7, 9.95), p_band)
    m.add_part("mid_band", (5.95, 5.4, 6.15), (10.05, 6.5, 9.85), p_band)
    m.add_part("base_cap", (6.40, 0.5, 6.60), (9.60, 1.7, 9.40), p_band)
    ov_boxes.append(((5.9, 1.4, 6.1), (10.1, 13.6, 9.9), None))

    # Emerging feathered arrows at natural angles
    arrow_offsets = [(-0.95, -0.55, 8), (0.90, -0.35, -7), (0.0, 0.75, 3)]
    if tier >= 2:
        arrow_offsets.append((-0.45, 0.55, -11))
    for i, (ox, oz, rz) in enumerate(arrow_offsets):
        m.add_part(f"ashaft_{i}", (7.78 + ox, 13.1, 7.78 + oz), (8.22 + ox, 18.2, 8.22 + oz),
                   p_shaft, rot={"origin": [8 + ox, 13.4, 8 + oz], "z": rz})
        m.add_part(f"afletch1_{i}", (7.15 + ox, 16.4, 7.90 + oz), (8.85 + ox, 18.8, 8.10 + oz),
                   p_fletch, rot={"origin": [8 + ox, 13.4, 8 + oz], "z": rz}, light_emission=em)
        m.add_part(f"afletch2_{i}", (7.90 + ox, 16.4, 7.15 + oz), (8.10 + ox, 18.8, 8.85 + oz),
                   p_fletch, rot={"origin": [8 + ox, 13.4, 8 + oz], "z": rz}, light_emission=em)

    return m, m.atlas, ov_boxes


def _build_jian_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """
    Blade Duelist Eastern Qingfeng / Liuguang / Taixu Azure-Lotus Jian.
    Ultra-slender 0.28u razor double-edged blade + raised tapered spine +
    authentic Eastern Ruyi/Lotus antique-bronze/gold guard (ZERO Western cross!) + flowing silk tassels!
    """
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["jian"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_edge   = _pf_blade_edge(CAT_MOON_WHITE, fuller_pal=CAT_EAST_UNDER, nicks=False)
        p_spine  = _pf_blade_spine(CAT_SILVER_BLADE, fuller_pal=CAT_EAST_UNDER)
        p_guard  = _pf_gold(CAT_AGED_BRONZE, verdigris=True)
        p_grip   = _pf_leather(CAT_EAST_BROCADE)
        p_tassel = _pf_tassel(CAT_CINNABAR, CAT_AGED_BRONZE)
        p_jade   = _pf_gem(CAT_JADE_LAMELLAR)
        em_j, em_s = 0, 0
    elif tier == 2:
        p_edge   = _pf_blade_edge(CAT_MOON_WHITE, glow_pal=CAT_JADE_EMIS, nicks=False)
        p_spine  = _pf_blade_spine(CAT_SILVER_BLADE, glow_pal=CAT_JADE_EMIS)
        p_guard  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_grip   = _pf_leather(CAT_EAST_UNDER)
        p_tassel = _pf_tassel(CAT_JADE_EMIS, CAT_ANTIQUE_GOLD)
        p_jade   = _pf_gem(CAT_JADE_EMIS)
        em_j, em_s = 10, 12
    else:
        p_edge   = _pf_blade_edge(CAT_EAST_UNDER, glow_pal=CAT_JADE_EMIS, edge_rim_pal=CAT_MOON_WHITE, nicks=False)
        p_spine  = _pf_blade_spine(CAT_JADE_LAMELLAR, glow_pal=CAT_JADE_EMIS)
        p_guard  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_grip   = _pf_leather(CAT_DARK_STEEL)
        p_tassel = _pf_tassel(CAT_JADE_EMIS, CAT_ANTIQUE_GOLD)
        p_jade   = _pf_gem(CAT_JADE_EMIS)
        em_j, em_s = 15, 15

    # Slim Eastern silk-cord hilt centered at [8, 8, 8] + lotus pommel + flowing silk tassels
    m.add_part("hilt", (7.55, 4.4, 7.58), (8.45, 10.6, 8.42), p_grip)
    m.add_part("pommel", (7.25, 3.2, 7.35), (8.75, 4.5, 8.65), p_guard)
    m.add_part("tassel_1", (7.62, -0.9, 7.72), (8.38, 3.3, 8.28), p_tassel, rot={"origin": [8, 3.2, 8], "z": 13})
    if tier >= 2:
        m.add_part("tassel_2", (7.66, -2.0, 7.74), (8.34, 2.2, 8.26), p_tassel, rot={"origin": [8, 2.6, 8], "z": -16})

    # Authentic curved Eastern Ruyi / Lotus Petal Guard (upturned graceful cloud-petals!)
    m.add_part("guard_core", (6.5, 10.45, 7.28), (9.5, 11.85, 8.72), p_guard)
    m.add_part("petal_l", (4.8, 11.1, 7.52), (6.9, 12.25, 8.48), p_guard, rot={"origin": [6.6, 11.4, 8], "z": 28})
    m.add_part("petal_r", (9.1, 11.1, 7.52), (11.2, 12.25, 8.48), p_guard, rot={"origin": [9.4, 11.4, 8], "z": -28})
    m.add_part("guard_jade", (7.38, 10.62, 7.10), (8.62, 11.82, 8.90), p_jade,
               rot={"origin": [8, 11.22, 8], "z": 45}, light_emission=em_j)

    # Ultra-slender razor-thin double-edged Jian blade (0.28u edge + 0.50u raised diamond spine!)
    m.add_part("blade_edge", (7.02, 11.7, 7.86), (8.98, 26.8, 8.14), p_edge, px_per_u=2.5)
    ov_boxes.append(((6.88, 11.8, 7.72), (9.12, 26.9, 8.28), None))
    m.add_part("blade_spine", (7.52, 11.9, 7.74), (8.48, 27.6, 8.26), p_spine, light_emission=em_s, px_per_u=2.5)

    # 3-step graceful needle taper to y=31.6
    m.add_part("taper_1", (7.22, 26.7, 7.87), (8.78, 29.0, 8.13), p_edge, px_per_u=2.5)
    m.add_part("taper_2", (7.45, 28.9, 7.88), (8.55, 30.5, 8.12), p_edge, px_per_u=2.5)
    m.add_part("needle_tip", (7.52, 30.0, 7.89), (8.48, 31.1, 8.11), p_edge,
               rot={"origin": [8, 30.55, 8], "z": 45}, px_per_u=2.5)
    ov_boxes.append(((7.10, 26.7, 7.73), (8.90, 31.2, 8.27), None))

    if tier == 3:
        # Floating razor-thin azure-lotus spirit shards orbiting lower blade!
        m.add_part("qi_shard_l", (4.7, 14.3, 7.78), (5.5, 16.9, 8.22), p_jade,
                   rot={"origin": [5.1, 15.6, 8], "z": 24}, light_emission=15)
        m.add_part("qi_shard_r", (10.5, 14.3, 7.78), (11.3, 16.9, 8.22), p_jade,
                   rot={"origin": [10.9, 15.6, 8], "z": -24}, light_emission=15)

    return m, m.atlas, ov_boxes


def _build_sword_case_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Blade Duelist Eastern Back-Mounted Sword Case (1:1 Cloud-Scroll Bronze & Bamboo/Xuan-Iron + Emerging Hilts)."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["back_offhand"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        base_p, trim_p, seal_p, is_bamb = CAT_BAMBOO, CAT_AGED_BRONZE, CAT_JADE_LAMELLAR, True
        p_hilt = _pf_leather(CAT_EAST_UNDER)
        em = 0
    elif tier == 2:
        base_p, trim_p, seal_p, is_bamb = CAT_EAST_UNDER, CAT_ANTIQUE_GOLD, CAT_JADE_EMIS, False
        p_hilt = _pf_plate(CAT_MOON_WHITE, rivets=False)
        em = 10
    else:
        base_p, trim_p, seal_p, is_bamb = CAT_DARK_STEEL, CAT_ANTIQUE_GOLD, CAT_JADE_EMIS, False
        p_hilt = _pf_gem(CAT_JADE_EMIS)
        em = 15

    p_trim = _pf_gold(trim_p, verdigris=(tier == 1))
    p_seal = _pf_gem(seal_p)

    def p_case(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        return paint_eastern_casket_1to1(pw, ph, base_p, trim_p, seal_p, bamboo=is_bamb, face=face, seed_name=name)

    # Sculpted slim Eastern rectangular sword casket centered at [8, 8, 8]
    m.add_part("casket_body", (5.3, -2.4, 6.6), (10.7, 16.4, 9.4), p_case, px_per_u=2.0)
    m.add_part("mouth_frame", (5.0, 15.2, 6.3), (11.0, 16.7, 9.7), p_trim)
    m.add_part("base_frame", (5.0, -2.7, 6.3), (11.0, -1.2, 9.7), p_trim)
    m.add_part("waist_band", (5.1, 6.45, 6.38), (10.9, 7.55, 9.62), p_trim)
    # Raised octagonal jade seal plaque on front face
    m.add_part("seal_rim", (6.7, 5.7, 6.08), (9.3, 8.3, 6.55), p_trim, rot={"origin": [8, 7.0, 6.3], "z": 45})
    m.add_part("seal_jade", (7.15, 6.15, 5.92), (8.85, 7.85, 6.40), p_seal,
               rot={"origin": [8, 7.0, 6.16], "z": 45}, light_emission=em)
    ov_boxes.append(((5.05, -2.5, 6.4), (10.95, 16.6, 9.6), None))

    # Emerging flying sword hilts & miniature curved guards (2 / 3 / 4 hilts)
    hilt_xs = [6.8, 9.2] if tier == 1 else ([6.2, 8.0, 9.8] if tier == 2 else [5.85, 7.30, 8.70, 10.15])
    for i, hx in enumerate(hilt_xs):
        h_top = 20.6 + (1.4 if i in (1, 2) and len(hilt_xs) >= 3 else 0.0)
        m.add_part(f"hilt_{i}", (hx - 0.32, 16.4, 7.68), (hx + 0.32, h_top, 8.32), p_hilt, light_emission=em if tier == 3 else 0)
        m.add_part(f"hguard_{i}", (hx - 0.78, 16.75, 7.55), (hx + 0.78, 17.35, 8.45), p_trim)
        m.add_part(f"hpom_{i}", (hx - 0.42, h_top - 0.45, 7.62), (hx + 0.42, h_top + 0.30, 8.38), p_trim)

    return m, m.atlas, ov_boxes


def _build_spear_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """
    Spear Martial Long Spear / Dragonfang / Overlord Fangtian Halberd ([-14.5, 31.6]).
    Razor-thin 0.32u beveled leaf spearhead + raised spine + swept crescent halberd wings + layered crimson tassel!
    """
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["spear"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_shaft  = _pf_wood(CAT_ASHWOOD)
        p_edge   = _pf_blade_edge(CAT_SILVER_BLADE, fuller_pal=CAT_DARK_STEEL, nicks=True)
        p_spine  = _pf_blade_spine(CAT_DARK_STEEL, fuller_pal=CAT_UNDER_IRON)
        p_collar = _pf_gold(CAT_AGED_BRONZE, verdigris=True)
        p_tassel = _pf_tassel(CAT_CRIMSON_CLOTH, CAT_AGED_BRONZE)
        p_gem    = _pf_gem(CAT_CINNABAR)
        sp_em = 0
    elif tier == 2:
        p_shaft  = _pf_wood(CAT_EBONY_WOOD)
        p_edge   = _pf_blade_edge(CAT_SILVER_BLADE, glow_pal=CAT_CINNABAR, nicks=False)
        p_spine  = _pf_blade_spine(CAT_DARK_STEEL, glow_pal=CAT_CINNABAR)
        p_collar = _pf_gold(CAT_ANTIQUE_GOLD)
        p_tassel = _pf_tassel(CAT_CINNABAR, CAT_ANTIQUE_GOLD)
        p_gem    = _pf_gem(CAT_CINNABAR)
        sp_em = 11
    else:
        p_shaft  = _pf_plate(CAT_EAST_UNDER, rivets=False, seams=4)
        p_edge   = _pf_blade_edge(CAT_DARK_STEEL, fuller_pal=CAT_UNDER_IRON, edge_rim_pal=CAT_SILVER_BLADE, nicks=False)
        def p_blood_spine(face: str, pw: int, ph: int, name: str) -> np.ndarray:
            if face in ("north", "south"):
                arr = paint_forged_plate(pw, ph, CAT_DARK_STEEL, None, face=face, rivets=False, seed_name=name, thin_part=True)
                cx = pw // 2
                for y in range(1, max(2, ph - 1)):
                    set_px(arr, cx, y, CAT_EMBER[4] if y % 3 != 0 else CAT_EMBER[5])
                    if cx - 1 >= 0:
                        set_px(arr, cx - 1, y, CAT_EMBER[2])
                    if cx + 1 < pw:
                        set_px(arr, cx + 1, y, CAT_EMBER[2])
                return arr
            return paint_forged_plate(pw, ph, CAT_DARK_STEEL, None, face=face, rivets=False, seed_name=name, thin_part=True)
        p_spine  = p_blood_spine
        p_collar = _pf_gold(CAT_ANTIQUE_GOLD)
        p_tassel = _pf_tassel(CAT_CINNABAR, CAT_ANTIQUE_GOLD)
        p_gem    = _pf_gem(CAT_EMBER[1:])
        sp_em = 14

    # Sleek long polearm shaft (-13.2 .. 21.0), grip around [8, 8, 8]
    m.add_part("shaft_lo", (7.48, -13.0, 7.48), (8.52, 5.4, 8.52), p_shaft, px_per_u=1.6)
    m.add_part("grip_wrap", (7.38, 5.3, 7.38), (8.62, 10.7, 8.62), _pf_leather(CAT_LEATHER if tier == 1 else CAT_CRIMSON_CLOTH))
    m.add_part("shaft_hi", (7.48, 10.6, 7.48), (8.52, 20.8, 8.52), p_shaft, px_per_u=1.6)
    # Pointed steel butt-cap & decorative dragon shaft rings
    m.add_part("butt_collar", (7.30, -14.4, 7.30), (8.70, -12.8, 8.70), p_collar)
    m.add_part("butt_spike", (7.55, -15.4, 7.55), (8.45, -14.2, 8.45), p_collar, rot={"origin": [8, -14.8, 8], "z": 45})
    m.add_part("ring_lo", (7.32, 5.0, 7.32), (8.68, 5.5, 8.68), p_collar)
    m.add_part("ring_hi", (7.32, 10.5, 7.32), (8.68, 11.0, 8.68), p_collar)

    # Dragon neck collar + layered billowing crimson horsehair tassel skirt!
    m.add_part("neck_collar", (6.95, 19.8, 7.05), (9.05, 21.7, 8.95), p_collar)
    m.add_part("tassel_core", (6.75, 16.0, 6.85), (9.25, 19.9, 9.15), p_tassel, rot={"origin": [8, 19.9, 8], "z": 6})
    m.add_part("tassel_flank", (6.95, 15.0, 7.05), (9.05, 18.8, 8.95), p_tassel, rot={"origin": [8, 19.9, 8], "z": -10})

    # Razor-thin beveled leaf spearhead (0.32u cutting edge + raised ridge + 3-step diamond tip!)
    m.add_part("head_edge", (6.65, 21.5, 7.84), (9.35, 27.6, 8.16), p_edge, px_per_u=2.4)
    m.add_part("head_spine", (7.42, 21.6, 7.66), (8.58, 28.4, 8.34), p_spine, light_emission=sp_em, px_per_u=2.4)
    m.add_part("head_taper", (7.05, 27.5, 7.86), (8.95, 29.8, 8.14), p_edge, px_per_u=2.4)
    m.add_part("head_tip", (7.28, 29.3, 7.87), (8.72, 30.8, 8.13), p_edge, rot={"origin": [8, 30.05, 8], "z": 45}, px_per_u=2.4)
    ov_boxes.append(((6.50, 21.4, 7.68), (9.50, 30.9, 8.32), None))

    if tier == 2:
        # Swept razor-thin dragon-fin side barbs (0.30u thin!)
        m.add_part("fin_l", (5.1, 22.0, 7.85), (6.8, 25.4, 8.15), p_edge, rot={"origin": [6.8, 22.8, 8], "z": 26})
        m.add_part("fin_r", (9.2, 22.0, 7.85), (10.9, 25.4, 8.15), p_edge, rot={"origin": [9.2, 22.8, 8], "z": -26})
    elif tier == 3:
        # Overlord Twin Crescent Fangtian Halberd Blades (双月戟刃, sleek continuous curved dark-steel & crimson blades!)
        m.add_part("halberd_mount_l", (5.0, 21.0, 7.62), (7.1, 22.3, 8.38), p_collar)
        m.add_part("halberd_mount_r", (8.9, 21.0, 7.62), (11.0, 22.3, 8.38), p_collar)
        m.add_part("crescent_l1", (3.6, 21.6, 7.85), (5.5, 25.4, 8.15), p_edge, rot={"origin": [5.5, 22.2, 8], "z": 24}, px_per_u=2.4)
        m.add_part("crescent_r1", (10.5, 21.6, 7.85), (12.4, 25.4, 8.15), p_edge, rot={"origin": [10.5, 22.2, 8], "z": -24}, px_per_u=2.4)
        m.add_part("crescent_l2", (3.4, 24.4, 7.86), (5.1, 28.4, 8.14), p_edge, rot={"origin": [4.3, 25.4, 8], "z": -18}, px_per_u=2.4)
        m.add_part("crescent_r2", (10.9, 24.4, 7.86), (12.6, 28.4, 8.14), p_edge, rot={"origin": [11.7, 25.4, 8], "z": 18}, px_per_u=2.4)
        m.add_part("crescent_gl_l", (4.5, 22.4, 7.78), (5.2, 26.8, 8.22), p_spine, rot={"origin": [5.0, 24.4, 8], "z": 4}, light_emission=12)
        m.add_part("crescent_gl_r", (10.8, 22.4, 7.78), (11.5, 26.8, 8.22), p_spine, rot={"origin": [11.0, 24.4, 8], "z": -4}, light_emission=12)
        m.add_part("dragon_eye", (7.35, 20.4, 6.85), (8.65, 21.6, 9.15), p_gem, rot={"origin": [8, 21.0, 8], "z": 45}, light_emission=15)
        ov_boxes.append(((3.3, 21.5, 7.68), (12.7, 28.0, 8.32), None))

    return m, m.atlas, ov_boxes


def _build_tassel_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Spear Martial Offhand: Sculpted Octagonal Martial Medallion & Multi-Strand Flowing War Tassel."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["back_offhand"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_med = _pf_gold(CAT_AGED_BRONZE, verdigris=True)
        p_tas = _pf_tassel(CAT_CRIMSON_CLOTH, CAT_AGED_BRONZE)
        p_gem = _pf_gem(CAT_CINNABAR)
        em = 0
    elif tier == 2:
        p_med = _pf_gold(CAT_ANTIQUE_GOLD)
        p_tas = _pf_tassel(CAT_CINNABAR, CAT_ANTIQUE_GOLD)
        p_gem = _pf_gem(CAT_HOLY_GEM)
        em = 9
    else:
        p_med = _pf_plate(CAT_DARK_STEEL, rivets=False, trim_pal=CAT_ANTIQUE_GOLD, trim_lip="top")
        p_tas = _pf_tassel(CAT_CINNABAR, CAT_ANTIQUE_GOLD)
        p_gem = _pf_gem(CAT_EMBER[1:])
        em = 15

    # Slim beveled octagonal war medallion centered near [8, 10.2, 8] + top knot loop
    m.add_part("med_sq", (6.2, 8.4, 7.55), (9.8, 12.0, 8.45), p_med)
    m.add_part("med_dia", (6.2, 8.4, 7.60), (9.8, 12.0, 8.40), p_med, rot={"origin": [8, 10.2, 8], "z": 45})
    m.add_part("med_gem", (7.15, 9.35, 7.35), (8.85, 11.05, 8.65), p_gem,
               rot={"origin": [8, 10.2, 8], "z": 45}, light_emission=em)
    m.add_part("top_knot", (7.45, 12.0, 7.65), (8.55, 13.5, 8.35), _pf_gold(CAT_ANTIQUE_GOLD))
    # Layered flowing cinnabar silk war tassel strands
    m.add_part("tassel_collar", (6.9, 7.2, 7.4), (9.1, 8.3, 8.6), _pf_gold(CAT_ANTIQUE_GOLD))
    m.add_part("tassel_c", (6.95, 1.8, 7.45), (9.05, 7.4, 8.55), p_tas)
    m.add_part("tassel_l", (6.25, 1.1, 7.60), (7.40, 6.8, 8.40), p_tas, rot={"origin": [7.2, 7.2, 8], "z": 16})
    m.add_part("tassel_r", (8.60, 1.1, 7.60), (9.75, 6.8, 8.40), p_tas, rot={"origin": [8.8, 7.2, 8], "z": -16})
    ov_boxes.append(((6.0, 8.2, 7.38), (10.0, 12.2, 8.62), {"origin": [8, 10.2, 8], "z": 45}))

    return m, m.atlas, ov_boxes


def _build_flute_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Alchemy Spirit Eastern Bamboo / Emerald-Jade / Spirit-Jade Flute (1:1 Segmented Jade Tube & Silk Knot)."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["flute"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        p_body   = _pf_wood(CAT_BAMBOO, bamboo_nodes=True)
        p_ring   = _pf_gold(CAT_AGED_BRONZE, verdigris=True)
        p_tassel = _pf_tassel(CAT_JADE_LAMELLAR, CAT_AGED_BRONZE)
        p_hole   = _pf_plate(CAT_EAST_UNDER, rivets=False)
        em = 0
    elif tier == 2:
        p_body   = _pf_wood(CAT_JADE_LAMELLAR, bamboo_nodes=True)
        p_ring   = _pf_gold(CAT_ANTIQUE_GOLD)
        p_tassel = _pf_tassel(CAT_CINNABAR, CAT_ANTIQUE_GOLD)
        p_hole   = _pf_gem(CAT_JADE_EMIS)
        em = 10
    else:
        p_body   = _pf_wood(CAT_MOON_WHITE, bamboo_nodes=True)
        p_ring   = _pf_gold(CAT_ANTIQUE_GOLD)
        p_tassel = _pf_tassel(CAT_JADE_EMIS, CAT_ANTIQUE_GOLD)
        p_hole   = _pf_gem(CAT_JADE_EMIS)
        em = 15

    # Slender jade flute body spanning y = -1.2 .. 21.8, grip centered at [8, 8, 8]
    m.add_part("flute_tube", (7.45, -1.0, 7.45), (8.55, 21.8, 8.55), p_body, px_per_u=2.2)
    ov_boxes.append(((7.30, -1.0, 7.30), (8.70, 21.9, 8.70), None))
    for i, ry in enumerate((-1.4, 5.1, 13.6, 21.1)):
        m.add_part(f"ring_{i}", (7.22, ry, 7.22), (8.78, ry + 0.85, 8.78), p_ring)
    # 6 crisp acoustic finger holes along front face
    for i, hy in enumerate((9.0, 11.1, 13.0, 15.6, 17.5, 19.3)):
        m.add_part(f"hole_{i}", (7.76, hy, 7.32), (8.24, hy + 0.55, 7.52), p_hole, light_emission=em)
    # Chinese knot & hanging silk tassel below lower endcap
    m.add_part("knot", (7.55, -2.3, 7.58), (8.45, -1.3, 8.42), p_ring, rot={"origin": [8, -1.8, 8], "z": 45})
    m.add_part("tassel", (7.60, -6.2, 7.68), (8.40, -2.1, 8.32), p_tassel, rot={"origin": [8, -2.1, 8], "z": 18})

    if tier == 3:
        # Floating golden musical lotus ring & luminous jade spirit finial!
        m.add_part("lotus_ring_a", (5.8, 22.0, 7.72), (10.2, 22.55, 8.28), p_ring,
                   rot={"origin": [8, 22.3, 8], "x": 34, "z": 18})
        m.add_part("lotus_ring_b", (7.72, 22.0, 5.8), (8.28, 22.55, 10.2), p_ring,
                   rot={"origin": [8, 22.3, 8], "x": 34, "z": 18})
        m.add_part("spirit_finial", (7.25, 22.4, 7.25), (8.75, 24.0, 8.75), p_hole,
                   rot={"origin": [8, 23.2, 8], "y": 45}, light_emission=15)

    return m, m.atlas, ov_boxes


def _build_furnace_3d(model_id: str, tier: int) -> Tuple[SculptedModel3D, PixelAtlas128, OvBoxList]:
    """Alchemy Spirit Levitating Pill Furnace / Bagua Censer (1:1 Oxidized Bronze / Jade Lamellar / Bagua Ring)."""
    m = SculptedModel3D(model_id, f"{MODID}:item_3d/{model_id}", DISPLAY_PRESETS["furnace"], atlas_size=128)
    ov_boxes: OvBoxList = []

    if tier == 1:
        body_p, trim_p, flame_p = CAT_AGED_BRONZE, CAT_AGED_BRONZE, CAT_EMBER[1:]
        em = 11
    elif tier == 2:
        body_p, trim_p, flame_p = CAT_JADE_LAMELLAR, CAT_ANTIQUE_GOLD, CAT_JADE_EMIS
        em = 14
    else:
        body_p, trim_p, flame_p = CAT_DARK_STEEL, CAT_ANTIQUE_GOLD, CAT_JADE_EMIS
        em = 15

    p_trim  = _pf_gold(trim_p, verdigris=(tier == 1))
    p_flame = lambda f, pw, ph, n: paint_flame_crystal_1to1(pw, ph, flame_p)

    def p_wall(face: str, pw: int, ph: int, name: str) -> np.ndarray:
        return paint_censer_wall_1to1(pw, ph, body_p, trim_p, flame_p, tier, face=face, seed_name=name)

    # Sculpted 8-sided beveled tripod censer belly centered around [8, 8, 8]
    m.add_part("belly_sq", (4.8, 5.4, 4.8), (11.2, 10.4, 11.2), p_wall, px_per_u=2.0)
    m.add_part("belly_oct", (5.2, 5.4, 5.2), (10.8, 10.4, 10.8), p_wall, rot={"origin": [8, 8, 8], "y": 45}, px_per_u=2.0)
    m.add_part("mouth_rim", (4.4, 10.1, 4.4), (11.6, 11.2, 11.6), p_trim)
    m.add_part("base_ring", (5.5, 4.3, 5.5), (10.5, 5.5, 10.5), p_trim)
    ov_boxes.append(((4.5, 5.2, 4.5), (11.5, 11.3, 11.5), None))

    # 3 gracefully splayed tripod legs
    for i, (lx, lz, rx, rz) in enumerate(((5.3, 5.3, -18, 18), (10.7, 5.3, -18, -18), (8.0, 10.9, 20, 0))):
        m.add_part(f"leg_{i}", (lx - 0.55, 1.9, lz - 0.55), (lx + 0.55, 5.0, lz + 0.55),
                   p_trim, rot={"origin": [lx, 5.0, lz], "x": rx, "z": rz})
    # Twin curved ceremonial ear handles
    m.add_part("ear_l", (3.1, 8.9, 7.45), (4.5, 12.8, 8.55), p_trim, rot={"origin": [4.3, 10.4, 8], "z": 14})
    m.add_part("ear_r", (11.5, 8.9, 7.45), (12.9, 12.8, 8.55), p_trim, rot={"origin": [11.7, 10.4, 8], "z": -14})

    # Multi-layered faceted rising elixir flame inside cauldron mouth!
    m.add_part("flame_base", (6.5, 11.0, 6.5), (9.5, 14.0, 9.5), p_flame,
               rot={"origin": [8, 12.5, 8], "y": 45}, light_emission=em)
    m.add_part("flame_tip", (7.15, 13.3, 7.15), (8.85, 15.8, 8.85), p_flame,
               rot={"origin": [8, 14.5, 8], "x": 10, "y": 22}, light_emission=em)

    if tier == 3:
        # Thin beveled orbiting golden Bagua ring segments around immortal furnace!
        for ang in (0, 45, 90, 135):
            m.add_part(f"bagua_a_{ang}", (2.4, 7.72, 7.65), (3.4, 8.28, 8.35), p_trim,
                       rot={"origin": [8, 8, 8], "x": 22, "y": ang, "z": 16})
            m.add_part(f"bagua_b_{ang}", (12.6, 7.72, 7.65), (13.6, 8.28, 8.35), p_trim,
                       rot={"origin": [8, 8, 8], "x": 22, "y": ang, "z": 16})

    return m, m.atlas, ov_boxes


def _build_relic_3d(relic_id: str) -> Tuple[SculptedModel3D, PixelAtlas128]:
    """Wave 3 Cataclysm 1:1 Sculpted 3D Floating Shoulder Relics (All 6 Relics -> 128x128 Atlas!)."""
    m = SculptedModel3D(relic_id, f"{MODID}:item_3d/{relic_id}", DISPLAY_PRESETS["relic"], atlas_size=128)

    if relic_id == "relic_ember_insignia":
        p_dark = _pf_plate(CAT_DARK_STEEL, rivets=True)
        p_gold = _pf_gold(CAT_ANTIQUE_GOLD)
        p_core = _pf_gem(CAT_EMBER[1:])
        m.add_part("lozenge_bg", (4.5, 4.5, 7.52), (11.5, 11.5, 8.48), p_dark, rot={"origin": [8, 8, 8], "z": 45})
        m.add_part("lozenge_rim", (5.2, 5.2, 7.26), (10.8, 10.8, 8.74), p_gold, rot={"origin": [8, 8, 8], "z": 45})
        m.add_part("ember_heart", (6.5, 6.5, 6.85), (9.5, 9.5, 9.15), p_core,
                   rot={"origin": [8, 8, 8], "x": 22, "y": 45}, light_emission=15)
        m.add_part("wing_l", (1.9, 7.0, 7.68), (4.9, 11.2, 8.32), p_gold, rot={"origin": [4.5, 8.5, 8], "z": 28})
        m.add_part("wing_r", (11.1, 7.0, 7.68), (14.1, 11.2, 8.32), p_gold, rot={"origin": [11.5, 8.5, 8], "z": -28})

    elif relic_id == "relic_yinyang_twin_core":
        p_gold = _pf_gold(CAT_ANTIQUE_GOLD)
        def p_taiji(face: str, pw: int, ph: int, name: str) -> np.ndarray:
            if face in ("north", "south"):
                return paint_yinyang_face_1to1(pw, ph, CAT_EMBER[1:], CAT_JADE_EMIS, CAT_ANTIQUE_GOLD)
            return paint_metallic_gold(pw, ph, CAT_ANTIQUE_GOLD, None, face=face, seed_name=name)
        # Sculpted glowing Taiji orb with vivid molten-vs-jade S-curve + continuous tilted celestial ring!
        m.add_part("taiji_disc", (4.5, 4.5, 7.10), (11.5, 11.5, 8.90), p_taiji, light_emission=13, px_per_u=3.0)
        m.add_part("taiji_rim", (4.9, 4.9, 7.28), (11.1, 11.1, 8.72), p_gold, rot={"origin": [8, 8, 8], "z": 45})
        # Sleek continuous tilted golden celestial orbit halo (4 connected bars, zero spiky stubs!)
        halo_rot = {"origin": [8.0, 8.0, 8.0], "x": 30.0, "y": 22.0, "z": 45.0}
        m.add_part("halo_top", (3.2, 12.2, 7.68), (12.8, 12.8, 8.32), p_gold, rot=halo_rot)
        m.add_part("halo_bot", (3.2, 3.2, 7.68),  (12.8, 3.8, 8.32),  p_gold, rot=halo_rot)
        m.add_part("halo_l",   (3.2, 3.6, 7.68),  (3.8, 12.4, 8.32),  p_gold, rot=halo_rot)
        m.add_part("halo_r",   (12.2, 3.6, 7.68), (12.8, 12.4, 8.32), p_gold, rot=halo_rot)

    elif relic_id == "relic_taixu_mirror":
        p_gold = _pf_gold(CAT_AGED_BRONZE, verdigris=True)
        p_tas  = _pf_tassel(CAT_JADE_EMIS, CAT_ANTIQUE_GOLD)
        def p_mirror_disc(face: str, pw: int, ph: int, name: str) -> np.ndarray:
            if face == "north":
                return paint_bagua_mirror_face_1to1(pw, ph, CAT_AGED_BRONZE, CAT_JADE_EMIS)
            if face == "south":
                return paint_eastern_casket_1to1(pw, ph, CAT_EAST_UNDER, CAT_AGED_BRONZE, CAT_JADE_EMIS, face="south", seed_name=name)
            return paint_metallic_gold(pw, ph, CAT_AGED_BRONZE, None, face=face, verdigris=True, seed_name=name)
        # Octagonal antique-bronze Bagua mirror + luminous beveled cyan-jade face + tassel handle!
        m.add_part("mirror_sq", (4.1, 4.6, 7.38), (11.9, 12.4, 8.62), p_mirror_disc, px_per_u=2.8, mirror_ns=False, light_emission=12)
        m.add_part("mirror_oct", (4.5, 5.0, 7.52), (11.5, 12.0, 8.48), p_gold, rot={"origin": [8, 8.5, 8], "z": 45})
        m.add_part("handle", (7.35, 1.5, 7.62), (8.65, 4.8, 8.38), p_gold)
        m.add_part("handle_tassel", (7.62, -1.2, 7.72), (8.38, 1.7, 8.28), p_tas, rot={"origin": [8, 1.6, 8], "z": 12})

    elif relic_id == "relic_spirit_gourd":
        p_body = _pf_gold(CAT_ANTIQUE_GOLD)
        p_jade = _pf_gem(CAT_JADE_EMIS)
        p_cord = _pf_tassel(CAT_CINNABAR, CAT_ANTIQUE_GOLD)
        # Smoothly 8-sided waist-cinched immortal golden gourd + cinnabar sash + luminous jade stopper!
        m.add_part("lo_sq", (5.1, 2.8, 5.1), (10.9, 8.1, 10.9), p_body)
        m.add_part("lo_oct", (5.5, 3.1, 5.5), (10.5, 7.8, 10.5), p_body, rot={"origin": [8, 5.45, 8], "y": 45})
        m.add_part("waist_cord", (6.1, 7.85, 6.1), (9.9, 9.05, 9.9), p_cord)
        m.add_part("waist_tassel", (9.4, 4.6, 7.65), (10.3, 8.2, 8.35), p_cord, rot={"origin": [9.8, 8.2, 8], "z": -22})
        m.add_part("hi_sq", (5.9, 8.9, 5.9), (10.1, 12.6, 10.1), p_body)
        m.add_part("hi_oct", (6.2, 9.1, 6.2), (9.8, 12.4, 9.8), p_body, rot={"origin": [8, 10.75, 8], "y": 45})
        m.add_part("stopper", (7.2, 12.5, 7.2), (8.8, 14.2, 8.8), p_jade, light_emission=14)

    elif relic_id == "relic_qinglian_sword_box":
        p_gold  = _pf_gold(CAT_ANTIQUE_GOLD)
        p_blade = _pf_blade_edge(CAT_JADE_LAMELLAR, glow_pal=CAT_JADE_EMIS, edge_rim_pal=CAT_MOON_WHITE, nicks=False)
        def p_mini_box(face: str, pw: int, ph: int, name: str) -> np.ndarray:
            return paint_eastern_casket_1to1(pw, ph, CAT_EAST_UNDER, CAT_ANTIQUE_GOLD, CAT_JADE_EMIS, face=face, seed_name=name)
        m.add_part("mini_box", (5.6, 2.8, 6.9), (10.4, 12.0, 9.1), p_mini_box, px_per_u=2.4)
        m.add_part("mini_rim", (5.3, 11.1, 6.6), (10.7, 12.3, 9.4), p_gold)
        m.add_part("mini_base", (5.3, 2.5, 6.6), (10.7, 3.6, 9.4), p_gold)
        for i, (hx, ang) in enumerate(((6.2, 14), (8.0, 0), (9.8, -14))):
            m.add_part(f"mini_sw_{i}", (hx - 0.42, 11.8, 7.86), (hx + 0.42, 16.0, 8.14),
                       p_blade, rot={"origin": [hx, 12.0, 8], "z": ang}, light_emission=12, px_per_u=2.8)

    else:  # relic_dragonheart_orb
        p_orb  = _pf_gem(CAT_CRIMSON_GEM)
        p_claw = _pf_gold(CAT_ANTIQUE_GOLD)
        m.add_part("orb_core", (5.3, 5.3, 5.3), (10.7, 10.7, 10.7), p_orb,
                   rot={"origin": [8, 8, 8], "x": 18, "y": 45}, light_emission=15, px_per_u=2.4)
        for ang in (0, 90, 180, 270):
            m.add_part(f"claw_lo_{ang}", (4.35, 4.2, 7.52), (5.25, 10.6, 8.48), p_claw,
                       rot={"origin": [8, 8, 8], "y": ang, "z": -22})
            m.add_part(f"claw_tip_{ang}", (4.85, 9.6, 7.62), (5.65, 11.8, 8.38), p_claw,
                       rot={"origin": [8, 8, 8], "y": ang, "z": 18})

    return m, m.atlas


def _make_overlay_model(
    base_name: str,
    tier_lvl: int,
    system: str,
    ov_boxes: OvBoxList,
    display: Dict[str, Any],
) -> Dict[str, Any]:
    """
    Generate +5 (light_emission=10), +10 (light_emission=15), +15 (light_emission=15) overlay model.
    Strictly includes BOTH "0" and "particle" keys in textures -> 0 missing texture warnings in MC 26.1.2!
    """
    tex_stem = f"enhance_{'west' if system == 'western' else 'east'}_{tier_lvl}"
    tex_ref = f"{MODID}:item_3d/overlay/{tex_stem}"
    em = 10 if tier_lvl == 5 else 15
    elements: List[Dict[str, Any]] = []
    for frm, to, rot in ov_boxes:
        f = [round(float(v), 3) for v in frm]
        t = [round(float(v), 3) for v in to]
        for i in range(3):
            if f[i] > t[i]:
                f[i], t[i] = t[i], f[i]
            assert -16.0 <= f[i] <= 32.0 and -16.0 <= t[i] <= 32.0, f"[overlay {base_name}] OOB: {f}..{t}"
        el: Dict[str, Any] = {
            "from": f,
            "to": t,
            "faces": {fc: {"uv": [0.0, 0.0, 16.0, 16.0], "texture": "#0"} for fc in ("north", "south", "east", "west", "up", "down")},
            "light_emission": em,
            "shade": False,
        }
        if rot is not None:
            r_clean: Dict[str, Any] = {"origin": [round(float(v), 3) for v in rot["origin"]]}
            if "axis" in rot and "angle" in rot:
                r_clean["axis"] = rot["axis"]
                r_clean["angle"] = round(float(rot["angle"]), 3)
            else:
                for ax in ("x", "y", "z"):
                    if ax in rot and abs(float(rot[ax])) > 1e-4:
                        r_clean[ax] = round(float(rot[ax]), 3)
            if ("axis" in r_clean and "angle" in r_clean) or any(ax in r_clean for ax in ("x", "y", "z")):
                el["rotation"] = r_clean
        elements.append(el)

    return {
        "credit": "RealmBridge RPG V1 — MC 26.1.2 Emissive Enhance Overlay",
        "texture_size": [32, 32],
        "textures": {
            "0": tex_ref,
            "particle": tex_ref,
        },
        "elements": elements,
        "display": display,
    }


def make_item_def_2d(item_id: str) -> Dict[str, Any]:
    """Standard MC 26.1.2 Item Model Definition for pure 2D items (armors, gems, accessories, mats)."""
    return {
        "model": {
            "type": "minecraft:model",
            "model": f"{MODID}:item/icon/{item_id}",
        }
    }


def make_item_def_3d_enhanced(item_id: str, is_bow: bool = False) -> Dict[str, Any]:
    """
    MC 26.1.2 Item Model Definition separating 2D GUI/fixed icons from 3D handheld models,
    with range_dispatch(realmbridge:enhance_level) for +5/+10/+15 emissive overlays
    and bow using_item + use_duration 3-stage pull frames!
    """
    def _hand_model(suffix: str = "") -> Dict[str, Any]:
        base = f"{MODID}:item/3d/{item_id}{suffix}"
        ov5  = f"{MODID}:item/3d/overlay/{item_id}{suffix}_p5"
        ov10 = f"{MODID}:item/3d/overlay/{item_id}{suffix}_p10"
        ov15 = f"{MODID}:item/3d/overlay/{item_id}{suffix}_p15"
        return {
            "type": "minecraft:range_dispatch",
            "property": f"{MODID}:enhance_level",
            "scale": 1.0,
            "fallback": {
                "type": "minecraft:model",
                "model": base,
            },
            "entries": [
                {
                    "threshold": 5.0,
                    "model": {
                        "type": "minecraft:composite",
                        "models": [
                            {"type": "minecraft:model", "model": base},
                            {"type": "minecraft:model", "model": ov5},
                        ],
                    },
                },
                {
                    "threshold": 10.0,
                    "model": {
                        "type": "minecraft:composite",
                        "models": [
                            {"type": "minecraft:model", "model": base},
                            {"type": "minecraft:model", "model": ov10},
                        ],
                    },
                },
                {
                    "threshold": 15.0,
                    "model": {
                        "type": "minecraft:composite",
                        "models": [
                            {"type": "minecraft:model", "model": base},
                            {"type": "minecraft:model", "model": ov15},
                        ],
                    },
                },
            ],
        }

    if not is_bow:
        world_model = _hand_model("")
    else:
        world_model = {
            "type": "minecraft:condition",
            "property": "minecraft:using_item",
            "on_false": _hand_model(""),
            "on_true": {
                "type": "minecraft:range_dispatch",
                "property": "minecraft:use_duration",
                "scale": 0.05,
                "fallback": _hand_model("_pulling_0"),
                "entries": [
                    {"threshold": 0.65, "model": _hand_model("_pulling_1")},
                    {"threshold": 0.90, "model": _hand_model("_pulling_2")},
                ],
            },
        }

    return {
        "model": {
            "type": "minecraft:select",
            "property": "minecraft:display_context",
            "cases": [
                {
                    "when": ["gui", "fixed"],
                    "model": {
                        "type": "minecraft:model",
                        "model": f"{MODID}:item/icon/{item_id}",
                    },
                }
            ],
            "fallback": world_model,
        }
    }


def make_item_def_relic_3d(item_id: str) -> Dict[str, Any]:
    """MC 26.1.2 Item Model Definition for iconic 3D relics (2D in GUI/fixed, 3D in world/shoulder)."""
    return {
        "model": {
            "type": "minecraft:select",
            "property": "minecraft:display_context",
            "cases": [
                {
                    "when": ["gui", "fixed"],
                    "model": {
                        "type": "minecraft:model",
                        "model": f"{MODID}:item/icon/{item_id}",
                    },
                }
            ],
            "fallback": {
                "type": "minecraft:model",
                "model": f"{MODID}:item/3d/{item_id}",
            },
        }
    }


# Authoritative 36 V1 Weapon & Offhand Catalog (1:1 synced with docs/09-datapack-schema.md §3.1!)
WEAPON_OFFHAND_CATALOG: List[Tuple[str, str, str, int, str]] = [
    # (item_id, branch, archetype, tier, system)
    ("weapon_paladin_iron_greatsword",        "paladin",       "greatsword", 1, "western"),
    ("weapon_paladin_ashen_greatsword",       "paladin",       "greatsword", 2, "western"),
    ("weapon_paladin_dawnbreaker_greatsword", "paladin",       "greatsword", 3, "western"),
    ("offhand_paladin_kite_shield",           "paladin",       "shield",     1, "western"),
    ("offhand_paladin_radiant_aegis",         "paladin",       "shield",     2, "western"),
    ("offhand_paladin_ember_bulwark",         "paladin",       "shield",     3, "western"),

    ("weapon_elementalist_apprentice_staff",  "elementalist",  "staff",      1, "western"),
    ("weapon_elementalist_cinder_staff",      "elementalist",  "staff",      2, "western"),
    ("weapon_elementalist_astral_archstaff",  "elementalist",  "staff",      3, "western"),
    ("offhand_elementalist_novice_grimoire",  "elementalist",  "grimoire",   1, "western"),
    ("offhand_elementalist_frostspark_codex", "elementalist",  "grimoire",   2, "western"),
    ("offhand_elementalist_primordial_tome",  "elementalist",  "grimoire",   3, "western"),

    ("weapon_marksman_hunter_longbow",        "marksman",      "bow",        1, "western"),
    ("weapon_marksman_gale_recurve",          "marksman",      "bow",        2, "western"),
    ("weapon_marksman_soulpiercer_bow",       "marksman",      "bow",        3, "western"),
    ("offhand_marksman_leather_quiver",       "marksman",      "quiver",     1, "western"),
    ("offhand_marksman_windfeather_quiver",   "marksman",      "quiver",     2, "western"),
    ("offhand_marksman_starfall_quiver",      "marksman",      "quiver",     3, "western"),

    ("weapon_blade_qingfeng_jian",            "blade_duelist", "jian",       1, "eastern"),
    ("weapon_blade_liuguang_jian",            "blade_duelist", "jian",       2, "eastern"),
    ("weapon_blade_taixu_lotus_jian",         "blade_duelist", "jian",       3, "eastern"),
    ("offhand_blade_bamboo_sword_case",       "blade_duelist", "sword_case", 1, "eastern"),
    ("offhand_blade_azure_sword_case",        "blade_duelist", "sword_case", 2, "eastern"),
    ("offhand_blade_celestial_sword_case",    "blade_duelist", "sword_case", 3, "eastern"),

    ("weapon_spear_ironwood_spear",           "spear_martial", "spear",      1, "eastern"),
    ("weapon_spear_dragonfang_spear",         "spear_martial", "spear",      2, "eastern"),
    ("weapon_spear_overlord_halberd",         "spear_martial", "spear",      3, "eastern"),
    ("offhand_spear_crimson_tassel",          "spear_martial", "tassel",     1, "eastern"),
    ("offhand_spear_gilded_tassel",           "spear_martial", "tassel",     2, "eastern"),
    ("offhand_spear_bloodflame_tassel",       "spear_martial", "tassel",     3, "eastern"),

    ("weapon_alchemy_bamboo_flute",           "alchemy_spirit","flute",      1, "eastern"),
    ("weapon_alchemy_emerald_flute",          "alchemy_spirit","flute",      2, "eastern"),
    ("weapon_alchemy_spirit_jade_flute",      "alchemy_spirit","flute",      3, "eastern"),
    ("offhand_alchemy_clay_censer",           "alchemy_spirit","furnace",    1, "eastern"),
    ("offhand_alchemy_jade_censer",           "alchemy_spirit","furnace",    2, "eastern"),
    ("offhand_alchemy_bagua_furnace",         "alchemy_spirit","furnace",    3, "eastern"),
]

RELIC_3D_IDS = [
    "relic_ember_insignia",
    "relic_yinyang_twin_core",
    "relic_taixu_mirror",
    "relic_qinglian_sword_box",
    "relic_spirit_gourd",
    "relic_dragonheart_orb",
]


def build_all_3d_weapons_and_items(write_items_json: bool = True) -> Tuple[Dict[str, Tuple[Dict[str, Any], Image.Image]], Dict[str, Image.Image]]:
    """Build all 51 3D models (128x128 1:1 Cataclysm pixel art), 135 +5/+10/+15 overlays & optional items/*.json."""
    ov_textures = generate_enhancement_overlay_textures()
    rendered_records: Dict[str, Tuple[Dict[str, Any], Image.Image]] = {}

    builders = {
        "greatsword": _build_greatsword_3d,
        "shield":     _build_shield_3d,
        "staff":      _build_staff_3d,
        "grimoire":   _build_grimoire_3d,
        "quiver":     _build_quiver_3d,
        "jian":       _build_jian_3d,
        "sword_case": _build_sword_case_3d,
        "spear":      _build_spear_3d,
        "tassel":     _build_tassel_3d,
        "flute":      _build_flute_3d,
        "furnace":    _build_furnace_3d,
    }

    for item_id, _branch, arch, tier, system in WEAPON_OFFHAND_CATALOG:
        if arch == "bow":
            for p_stage, suf in ((-1, ""), (0, "_pulling_0"), (1, "_pulling_1"), (2, "_pulling_2")):
                mid = f"{item_id}{suf}"
                m, atlas, ov_boxes = _build_bow_3d(mid, tier, p_stage)
                doc = m.to_json()
                tex_img = atlas.to_image()
                save_json(MODELS_3D_DIR / f"{mid}.json", doc)
                save_png(TEX_ITEM3D_DIR / f"{mid}.png", tex_img)
                save_json(WORK_ROOT / f"{mid}.json", doc)
                for lvl in (5, 10, 15):
                    ov_doc = _make_overlay_model(mid, lvl, system, ov_boxes, m.display)
                    save_json(MODELS_OVERLAY_DIR / f"{mid}_p{lvl}.json", ov_doc)
                if p_stage in (-1, 2):
                    rendered_records[mid] = (doc, tex_img)
            if write_items_json:
                save_json(ITEMS_DIR / f"{item_id}.json", make_item_def_3d_enhanced(item_id, is_bow=True))
        else:
            m, atlas, ov_boxes = builders[arch](item_id, tier)
            doc = m.to_json()
            tex_img = atlas.to_image()
            save_json(MODELS_3D_DIR / f"{item_id}.json", doc)
            save_png(TEX_ITEM3D_DIR / f"{item_id}.png", tex_img)
            save_json(WORK_ROOT / f"{item_id}.json", doc)
            for lvl in (5, 10, 15):
                ov_doc = _make_overlay_model(item_id, lvl, system, ov_boxes, m.display)
                save_json(MODELS_OVERLAY_DIR / f"{item_id}_p{lvl}.json", ov_doc)
            if write_items_json:
                save_json(ITEMS_DIR / f"{item_id}.json", make_item_def_3d_enhanced(item_id, is_bow=False))
            rendered_records[item_id] = (doc, tex_img)

    # 6 Iconic 3D Floating Relics
    for rid in RELIC_3D_IDS:
        m, atlas = _build_relic_3d(rid)
        doc = m.to_json()
        tex_img = atlas.to_image()
        save_json(MODELS_3D_DIR / f"{rid}.json", doc)
        save_png(TEX_ITEM3D_DIR / f"{rid}.png", tex_img)
        save_json(WORK_ROOT / f"{rid}.json", doc)
        if write_items_json:
            save_json(ITEMS_DIR / f"{rid}.json", make_item_def_relic_3d(rid))
        rendered_records[rid] = (doc, tex_img)

    return rendered_records, ov_textures


# =============================================================================
# PART 3: Unified 32x32 Hand-Crafted 2D Icon Pack (28x28 Safe Zone, Zero Baked Frames)
# =============================================================================

def _save_icon_and_models(item_id: str, subdir: str, img: Image.Image, write_item_def: bool = True) -> None:
    """Save 32x32 PNG icon, models/item/icon/<id>.json, and optional pure-2D items/<id>.json."""
    save_png(TEX_ITEM_DIR / subdir / f"{item_id}.png", img)
    icon_model = {
        "parent": "minecraft:item/generated",
        "textures": {
            "layer0": f"{MODID}:item/{subdir}/{item_id}",
        },
    }
    save_json(MODELS_ICON_DIR / f"{item_id}.json", icon_model)
    if write_item_def:
        save_json(ITEMS_DIR / f"{item_id}.json", make_item_def_2d(item_id))


# -----------------------------------------------------------------------------
# 3.1 Weapon & Offhand 32x32 Icons (Weapons strictly 45-deg top-right diagonal!)
# -----------------------------------------------------------------------------

def draw_weapon_icon_32(arch: str, tier: int) -> Image.Image:
    c = PixelCanvas(32, 32)
    if arch == "greatsword":
        blade_r = RAMPS["iron"] if tier == 1 else (RAMPS["obsidian"] if tier == 2 else RAMPS["silver"])
        guard_r = RAMPS["iron"] if tier == 1 else (RAMPS["antique_gold"] if tier == 2 else RAMPS["gold"])
        grip_r = RAMPS["leather"] if tier == 1 else (RAMPS["crimson"] if tier == 2 else RAMPS["obsidian"])
        glow_r = None if tier == 1 else (RAMPS["ember"] if tier == 2 else RAMPS["holy"])
        # Broad 45-deg blade from (10,21) -> (28,3)
        bw = 2.1 if tier == 1 else (2.6 if tier == 2 else 2.8)
        blade_pts = [
            (10 - bw * 0.6, 20 - bw * 0.6),
            (25 - bw * 0.55, 5 - bw * 0.55),
            (28.5, 3.5),
            (27 + bw * 0.55, 7 + bw * 0.55),
            (12 + bw * 0.6, 22 + bw * 0.6),
        ]
        c.fill_polygon(blade_pts, blade_r, bevel=1.6)
        # Bright steel edge catchlight on T2 obsidian blade so silhouette pops heroically
        if tier == 2:
            c.line(10.0, 18.8, 25.0, 3.8, RAMPS["silver"][2], thickness=1.0)
        # Central luminous fuller line
        if glow_r is not None:
            c.line(12.2, 19.8, 25.2, 6.8, glow_r[3], thickness=1.6 if tier == 2 else 1.2)
            c.line(13.2, 18.8, 24.2, 7.8, glow_r[4], thickness=1.0)
        else:
            c.line(13.0, 19.0, 24.5, 7.5, blade_r[1], thickness=1.0)
        # Grip & pommel bottom-left (4,27) -> (10,21)
        c.line(5.5, 26.5, 10.5, 21.5, grip_r[2], thickness=2.2)
        c.line(5.5, 26.5, 10.5, 21.5, grip_r[3], thickness=1.0)
        c.fill_sdf(lambda x, y: math.hypot(x - 5.2, y - 26.8) - 1.7, guard_r, bevel=1.2)
        # Crossguard (winged on T2/T3)
        if tier == 1:
            c.line(7.0, 17.5, 14.5, 25.0, guard_r[3], thickness=2.2)
        elif tier == 2:
            c.line(5.8, 16.5, 15.5, 26.2, guard_r[3], thickness=2.6)
            c.px(6, 15, guard_r[4]); c.px(16, 26, guard_r[2])
            c.fill_sdf(lambda x, y: math.hypot(x - 10.8, y - 21.2) - 1.5, glow_r, glow_core=True)
        else:
            c.fill_polygon([(5.2, 15.0), (11.5, 19.5), (17.0, 26.8), (13.8, 25.8), (9.8, 22.0), (6.2, 18.2)], guard_r)
            c.fill_sdf(lambda x, y: math.hypot(x - 11.0, y - 21.0) - 1.8, glow_r, glow_core=True)
            c.px(27, 4, (255, 255, 240))

    elif arch == "shield":
        plate_r = RAMPS["iron"] if tier == 1 else (RAMPS["silver"] if tier == 2 else RAMPS["obsidian"])
        trim_r = RAMPS["bronze"] if tier == 1 else RAMPS["gold"]
        gem_r = RAMPS["silver"] if tier == 1 else (RAMPS["holy"] if tier == 2 else RAMPS["ember"])
        # Classic heroic kite / tower shield silhouette
        outer = [(6.5, 5.5), (16.0, 3.8), (25.5, 5.5), (24.5, 17.5), (16.0, 28.2), (7.5, 17.5)]
        inner = [(8.5, 7.5), (16.0, 6.2), (23.5, 7.5), (22.6, 16.8), (16.0, 25.5), (9.4, 16.8)]
        c.fill_polygon(outer, trim_r, bevel=2.0)
        c.fill_polygon(inner, plate_r, bevel=2.2)
        # Sanctuary cross relief
        c.rect(15, 7, 16, 24, trim_r[3])
        c.rect(9, 13, 22, 14, trim_r[3])
        if tier >= 2:
            c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 13.8) - 3.0, gem_r, glow_core=True)
        if tier == 3:
            # Winged top shoulders
            c.fill_polygon([(3.2, 6.0), (7.2, 4.5), (7.5, 11.5), (4.5, 10.5)], trim_r)
            c.fill_polygon([(28.8, 6.0), (24.8, 4.5), (24.5, 11.5), (27.5, 10.5)], trim_r)

    elif arch == "staff":
        shaft_r = RAMPS["wood"] if tier == 1 else (RAMPS["ebony"] if tier == 2 else RAMPS["obsidian"])
        metal_r = RAMPS["bronze"] if tier == 1 else (RAMPS["antique_gold"] if tier == 2 else RAMPS["gold"])
        gem_r = RAMPS["frost"] if tier == 1 else (RAMPS["ember"] if tier == 2 else RAMPS["arcane"])
        # Diagonal staff shaft (5,27) -> (21,11)
        c.line(5.0, 27.0, 20.5, 11.5, shaft_r[2], thickness=2.4)
        c.line(5.0, 26.5, 20.0, 11.5, shaft_r[3], thickness=1.0)
        c.fill_sdf(lambda x, y: math.hypot(x - 5.0, y - 27.0) - 1.5, metal_r)
        # Head cradle
        c.fill_sdf(lambda x, y: math.hypot(x - 20.2, y - 11.8) - 2.2, metal_r)
        if tier == 1:
            c.line(19.5, 10.5, 22.0, 5.5, metal_r[3], thickness=1.4)
            c.line(21.5, 12.5, 26.5, 10.0, metal_r[3], thickness=1.4)
            c.fill_sdf(lambda x, y: abs(x - 24.5) + abs(y - 7.5) - 3.0, gem_r, glow_core=True)
        elif tier == 2:
            c.line(18.5, 11.0, 20.5, 4.5, metal_r[3], thickness=1.6)
            c.line(21.0, 13.5, 27.5, 11.5, metal_r[3], thickness=1.6)
            c.line(20.5, 4.5, 25.5, 4.0, metal_r[4], thickness=1.3)
            c.line(27.5, 11.5, 28.0, 6.5, metal_r[4], thickness=1.3)
            c.fill_sdf(lambda x, y: abs(x - 24.2) + abs(y - 7.8) - 3.6, gem_r, glow_core=True)
        else:
            # Tilted astral ring around glowing core
            c.fill_sdf(lambda x, y: abs(math.hypot((x - 23.5) * 1.0, (y - 8.5) * 1.0) - 4.7) - 0.85, metal_r)
            c.fill_sdf(lambda x, y: abs(x - 23.5) + abs(y - 8.5) - 3.3, gem_r, glow_core=True)
            c.px(23, 8, (255, 255, 255))

    elif arch == "grimoire":
        cover_r = RAMPS["leather"] if tier == 1 else (RAMPS["frost"] if tier == 2 else RAMPS["obsidian"])
        trim_r = RAMPS["bronze"] if tier == 1 else RAMPS["gold"]
        rune_r = RAMPS["frost"] if tier == 1 else (RAMPS["ember"] if tier == 2 else RAMPS["arcane"])
        # Open spread book viewed slightly from above
        c.fill_polygon([(3.5, 10.5), (15.5, 13.5), (15.5, 26.5), (4.5, 23.0)], cover_r, bevel=1.8)
        c.fill_polygon([(28.5, 10.5), (16.5, 13.5), (16.5, 26.5), (27.5, 23.0)], cover_r, bevel=1.8)
        c.fill_polygon([(5.2, 9.2), (15.5, 12.2), (15.5, 24.5), (6.0, 21.5)], RAMPS["parchment"], bevel=1.5)
        c.fill_polygon([(26.8, 9.2), (16.5, 12.2), (16.5, 24.5), (26.0, 21.5)], RAMPS["parchment"], bevel=1.5)
        c.rect(15, 12, 16, 26, trim_r[3])
        # Rune lines on open pages
        for ry in (14, 17, 20):
            c.line(7.5, ry - 1, 13.5, ry + 0.5, rune_r[2], thickness=1.0)
            c.line(18.5, ry + 0.5, 24.5, ry - 1, rune_r[2], thickness=1.0)
        if tier >= 2:
            # Floating glowing arcane sigil/diamond hovering above spine
            c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 7.5) - (2.6 if tier == 2 else 3.4), rune_r, glow_core=True)
            if tier == 3:
                c.px(16, 7, (255, 255, 255))
                c.px(12, 6, trim_r[4]); c.px(20, 6, trim_r[4])

    elif arch == "bow":
        limb_r = RAMPS["wood"] if tier == 1 else (RAMPS["ebony"] if tier == 2 else RAMPS["obsidian"])
        acc_r = RAMPS["iron"] if tier == 1 else (RAMPS["silver"] if tier == 2 else RAMPS["gold"])
        str_col = RAMPS["parchment"][3] if tier == 1 else (RAMPS["frost"][4] if tier == 2 else RAMPS["holy"][4])
        # Curved diagonal recurve bow arching top-left to bottom-right, facing top-right!
        pts_arc = []
        for i in range(25):
            t = i / 24.0
            ang = math.radians(-135 + 180 * t)
            r = 11.2 + (1.4 * math.sin(t * math.pi * 3) if tier >= 2 else 0.0)
            px = 12.0 + math.cos(ang) * r
            py = 20.0 + math.sin(ang) * r
            pts_arc.append((px, py))
        for i in range(len(pts_arc) - 1):
            x0, y0 = pts_arc[i]
            x1, y1 = pts_arc[i + 1]
            col = acc_r[3] if (i < 4 or i > 19 or 10 <= i <= 13) else limb_r[3]
            c.line(x0, y0, x1, y1, col, thickness=2.3 if tier == 3 else 2.0)
            c.line(x0 - 0.4, y0 - 0.4, x1 - 0.4, y1 - 0.4, limb_r[4] if 4 <= i <= 19 else acc_r[4], thickness=1.0)
        # Taut bowstring connecting endpoints
        c.line(pts_arc[0][0], pts_arc[0][1], pts_arc[-1][0], pts_arc[-1][1], str_col, thickness=1.0)
        # Knocked diagonal arrow pointing top-right (27, 5)
        arr_col = RAMPS["silver"][3] if tier < 3 else RAMPS["arcane"][4]
        c.line(8.5, 23.5, 26.5, 5.5, arr_col, thickness=1.3)
        c.fill_polygon([(24.0, 5.5), (28.0, 4.0), (26.5, 8.0)], acc_r if tier < 3 else RAMPS["holy"])
        fletch = RAMPS["ranger"][3] if tier == 1 else (RAMPS["frost"][3] if tier == 2 else RAMPS["holy"][4])
        c.line(7.0, 22.0, 10.0, 25.0, fletch, thickness=1.4)

    elif arch == "quiver":
        body_r = RAMPS["leather"] if tier == 1 else (RAMPS["ranger"] if tier == 2 else RAMPS["obsidian"])
        band_r = RAMPS["bronze"] if tier == 1 else (RAMPS["silver"] if tier == 2 else RAMPS["gold"])
        fletch_r = RAMPS["ranger"] if tier == 1 else (RAMPS["frost"] if tier == 2 else RAMPS["arcane"])
        # Diagonal quiver cylinder tilted top-right
        c.fill_polygon([(6.5, 23.0), (17.5, 11.5), (22.5, 16.5), (11.5, 27.5)], body_r, bevel=2.0)
        c.line(16.8, 11.2, 22.8, 17.2, band_r[3], thickness=2.2)
        c.line(12.2, 16.0, 17.8, 21.6, band_r[3], thickness=1.6)
        c.line(6.8, 22.8, 11.5, 27.4, band_r[2], thickness=1.8)
        # 3 fletched arrows protruding top-right
        for ox, oy in ((-1.0, -1.0), (1.0, 0.5), (2.8, 2.2)):
            c.line(18.5 + ox, 13.0 + oy, 24.5 + ox, 7.0 + oy, RAMPS["silver"][3], thickness=1.2)
            c.fill_sdf(lambda x, y, a=24.8 + ox, b=6.8 + oy: math.hypot(x - a, y - b) - 1.6, fletch_r, glow_core=(tier == 3))

    elif arch == "jian":
        # Eastern Qingfeng Jian: ultra-slender, refined lotus guard, trailing cyan silk tassel!
        blade_r = RAMPS["moon_white"] if tier < 3 else RAMPS["xuan_iron"]
        guard_r = RAMPS["bronze"] if tier == 1 else (RAMPS["antique_gold"] if tier == 2 else RAMPS["gold"])
        qi_r = RAMPS["celadon"] if tier == 1 else RAMPS["cyan_jade"]
        # Slender needle-tapered double-edged blade (11,21) -> (28.5, 3.5)
        blade_pts = [(10.8, 19.6), (26.2, 4.2), (28.8, 3.2), (27.8, 5.8), (12.4, 21.2)]
        c.fill_polygon(blade_pts, blade_r, bevel=1.3)
        if tier >= 2:
            c.line(12.5, 19.5, 26.5, 5.5, qi_r[3], thickness=1.1)
            if tier == 3:
                c.line(14.0, 18.0, 25.5, 6.5, qi_r[4], thickness=1.0)
        # Graceful curved Eastern Ruyi lotus guard
        c.fill_polygon([(8.2, 17.4), (11.2, 19.5), (14.6, 23.8), (12.8, 24.2), (10.0, 21.2), (7.8, 19.0)], guard_r)
        c.fill_sdf(lambda x, y: math.hypot(x - 11.4, y - 20.6) - 1.4, qi_r, glow_core=(tier >= 2))
        # Slim cord hilt & sweeping silk tassel!
        c.line(6.2, 25.8, 10.6, 21.4, RAMPS["ink"][2], thickness=1.8)
        c.fill_sdf(lambda x, y: math.hypot(x - 5.6, y - 26.4) - 1.2, guard_r)
        # Flowing curved cyan tassel trailing gracefully from pommel
        c.line(5.2, 26.8, 3.8, 23.5, qi_r[3], thickness=1.4)
        c.line(3.8, 23.5, 5.5, 21.0, qi_r[2], thickness=1.1)
        if tier == 3:
            # Connected lotus-petal jade wing flanges along lower blade (no detached specks!)
            c.fill_polygon([(11.5, 16.5), (15.0, 13.5), (14.5, 17.5)], qi_r, glow_core=True)
            c.fill_polygon([(14.5, 19.5), (18.5, 16.5), (15.5, 21.0)], qi_r, glow_core=True)

    elif arch == "sword_case":
        case_r = RAMPS["bamboo"] if tier == 1 else (RAMPS["xuan_iron"] if tier == 2 else RAMPS["ink"])
        trim_r = RAMPS["bronze"] if tier == 1 else (RAMPS["antique_gold"] if tier == 2 else RAMPS["gold"])
        qi_r = RAMPS["celadon"] if tier == 1 else RAMPS["cyan_jade"]
        # Sleek vertical-tilted ornate Eastern sword casket
        c.fill_polygon([(8.5, 9.0), (20.5, 9.0), (21.5, 27.5), (7.5, 27.5)], case_r, bevel=2.0)
        c.rect(7, 9, 21, 10, trim_r[3])
        c.rect(7, 26, 21, 27, trim_r[2])
        c.rect(8, 17, 20, 18, trim_r[3])
        # Center jade seal
        c.fill_sdf(lambda x, y: abs(x - 14.5) + abs(y - 17.8) - 2.6, qi_r, glow_core=(tier >= 2))
        # Emerging sword hilts above box (2 / 3 / 4)
        hxs = [11.5, 17.5] if tier == 1 else ([10.5, 14.5, 18.5] if tier == 2 else [9.5, 12.8, 16.2, 19.5])
        for i, hx in enumerate(hxs):
            top_y = 3.6 if (tier >= 2 and i in (1, 2)) else 5.2
            c.line(hx, 8.8, hx, top_y, qi_r[4] if tier == 3 else RAMPS["moon_white"][3], thickness=1.5)
            c.line(hx - 1.3, 7.6, hx + 1.3, 7.6, trim_r[4], thickness=1.2)

    elif arch == "spear":
        shaft_r = RAMPS["wood"] if tier == 1 else (RAMPS["ebony"] if tier == 2 else RAMPS["xuan_iron"])
        blade_r = RAMPS["iron"] if tier == 1 else (RAMPS["silver"] if tier == 2 else RAMPS["obsidian"])
        collar_r = RAMPS["bronze"] if tier == 1 else RAMPS["gold"]
        tassel_r = RAMPS["crimson"] if tier == 1 else RAMPS["cinnabar"]
        # Full corner-to-corner diagonal polearm shaft (4,28) -> (20,12)
        c.line(4.0, 28.0, 19.5, 12.5, shaft_r[2], thickness=2.0)
        c.line(4.0, 27.6, 19.2, 12.4, shaft_r[3], thickness=1.0)
        # Billowing crimson horsehair tassel beneath spearhead
        c.fill_polygon([(15.0, 13.0), (19.5, 12.0), (20.2, 16.8), (15.5, 19.5), (13.0, 16.5)], tassel_r, bevel=1.5)
        c.fill_sdf(lambda x, y: math.hypot(x - 19.4, y - 12.6) - 1.8, collar_r)
        # Sharp leaf spearhead (20,12) -> (28.5, 3.5)
        c.fill_polygon([(18.8, 10.6), (24.5, 5.0), (28.8, 3.2), (27.0, 7.5), (21.4, 13.2)], blade_r, bevel=1.4)
        if tier >= 2:
            # Sweeping curved Dragon-Fin / Overlord Crescent Halberd Wings (双月戟刃)!
            c.fill_polygon([(14.8, 8.2), (20.8, 5.4), (22.6, 8.6), (17.8, 10.6)], collar_r if tier == 2 else blade_r)
            c.fill_polygon([(21.4, 9.4), (24.6, 11.2), (23.8, 17.2), (20.4, 13.8)], collar_r if tier == 2 else blade_r)
            c.line(20.5, 11.5, 26.5, 5.5, RAMPS["cinnabar"][4], thickness=1.2)
            if tier == 3:
                c.line(15.2, 8.2, 20.6, 5.6, RAMPS["cinnabar"][4], thickness=1.0)
                c.line(23.6, 16.8, 24.4, 11.4, RAMPS["cinnabar"][4], thickness=1.0)
                c.px(27, 4, (255, 245, 190))

    elif arch == "tassel":
        med_r = RAMPS["bronze"] if tier == 1 else (RAMPS["gold"] if tier == 2 else RAMPS["obsidian"])
        tas_r = RAMPS["crimson"] if tier == 1 else RAMPS["cinnabar"]
        gem_r = RAMPS["cinnabar"] if tier == 1 else (RAMPS["holy"] if tier == 2 else RAMPS["ember"])
        # Ornate martial waist knot / medallion + flowing double silk tassel
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 10.5) - 5.5, med_r, bevel=1.8)
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 10.5) - 2.6, gem_r, glow_core=(tier >= 2))
        c.fill_polygon([(12.5, 15.5), (19.5, 15.5), (22.0, 27.5), (16.5, 25.0), (16.0, 28.0), (15.5, 25.0), (10.0, 27.5)], tas_r, bevel=1.6)
        c.rect(13, 15, 18, 16, RAMPS["gold"][3])

    elif arch == "flute":
        body_r = RAMPS["bamboo"] if tier == 1 else (RAMPS["celadon"] if tier == 2 else RAMPS["moon_white"])
        ring_r = RAMPS["bronze"] if tier == 1 else RAMPS["gold"]
        qi_r = RAMPS["celadon"] if tier == 1 else RAMPS["cyan_jade"]
        # Graceful diagonal jade flute (6,26) -> (26,6)
        c.line(6.5, 25.5, 26.0, 6.0, body_r[2], thickness=3.0)
        c.line(6.2, 25.0, 25.5, 5.7, body_r[4], thickness=1.1)
        for frac in (0.04, 0.34, 0.68, 0.96):
            rx = 6.5 + 19.5 * frac
            ry = 25.5 - 19.5 * frac
            c.line(rx - 1.3, ry - 1.3, rx + 1.3, ry + 1.3, ring_r[3], thickness=1.5)
        # Finger holes along tube
        for frac in (0.45, 0.56, 0.78, 0.87):
            hx = int(round(6.5 + 19.5 * frac))
            hy = int(round(25.5 - 19.5 * frac))
            c.px(hx, hy, qi_r[4] if tier >= 2 else OUTLINE[:3])
        # Hanging jade-knot silk tassel from bottom-left end
        c.line(8.2, 24.5, 6.2, 28.2, RAMPS["cinnabar"][3] if tier == 2 else qi_r[3], thickness=1.6)
        c.line(6.2, 28.2, 9.5, 28.0, RAMPS["cinnabar"][2] if tier == 2 else qi_r[2], thickness=1.2)
        if tier == 3:
            c.fill_sdf(lambda x, y: abs(math.hypot(x - 24.5, y - 7.5) - 3.6) - 0.6, ring_r)

    elif arch == "furnace":
        body_r = RAMPS["bronze"] if tier == 1 else (RAMPS["celadon"] if tier == 2 else RAMPS["obsidian"])
        trim_r = RAMPS["bronze"] if tier == 1 else RAMPS["gold"]
        flame_r = RAMPS["cinnabar"] if tier == 1 else (RAMPS["celadon"] if tier == 2 else RAMPS["cyan_jade"])
        # Rising luminous elixir flame above cauldron
        c.fill_polygon([(16.0, 3.5), (19.8, 9.5), (18.2, 13.5), (13.8, 13.5), (12.2, 9.5)], flame_r, glow_core=True)
        # Twin ear handles
        c.fill_sdf(lambda x, y: abs(math.hypot(x - 7.5, y - 14.5) - 2.6) - 0.8, trim_r)
        c.fill_sdf(lambda x, y: abs(math.hypot(x - 24.5, y - 14.5) - 2.6) - 0.8, trim_r)
        # Plump octagonal tripod censer bowl
        c.fill_sdf(lambda x, y: math.hypot((x - 16.0) * 0.92, (y - 18.8) * 1.15) - 7.2, body_r, bevel=2.5)
        c.rect(9, 12, 22, 14, trim_r[3])
        # 3 tripod legs
        c.line(11.0, 24.0, 9.0, 28.2, trim_r[2], thickness=2.2)
        c.line(21.0, 24.0, 23.0, 28.2, trim_r[2], thickness=2.2)
        c.line(16.0, 24.5, 16.0, 28.5, trim_r[3], thickness=2.0)
        if tier >= 2:
            # Glowing Bagua / elixir seal on belly
            c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 19.0) - 2.2, flame_r, glow_core=True)

    c.add_outline(OUTLINE)
    c.enforce_safe_margin(2)
    return c.to_image()


# -----------------------------------------------------------------------------
# 3.2 Armor 32x32 Icons (Light / Medium / Heavy + 4 Signature Sets + 2 Rift Sets)
# -----------------------------------------------------------------------------

ARMOR_FAMILY_SPECS: Dict[str, Tuple[str, Sequence[Tuple[int,int,int]], Sequence[Tuple[int,int,int]], Optional[Sequence[Tuple[int,int,int]]]]] = {
    # family_prefix: (weight, primary_ramp, trim_ramp, glow_ramp)
    "armor_novice_light":  ("light",  RAMPS["arcane"],     RAMPS["parchment"], None),
    "armor_novice_medium": ("medium", RAMPS["leather"],    RAMPS["ranger"],    None),
    "armor_novice_heavy":  ("heavy",  RAMPS["iron"],       RAMPS["bronze"],    None),
    "armor_radiant":       ("heavy",  RAMPS["silver"],     RAMPS["gold"],      RAMPS["holy"]),
    "armor_ashen":         ("medium", RAMPS["obsidian"],   RAMPS["antique_gold"], RAMPS["ember"]),
    "armor_taixu":         ("medium", RAMPS["moon_white"], RAMPS["antique_gold"], RAMPS["cyan_jade"]),
    "armor_yuxiao":        ("light",  RAMPS["xuan_iron"],  RAMPS["purple_gold"],  RAMPS["arcane"]),
    "armor_rift_heavy":    ("heavy",  RAMPS["obsidian"],   RAMPS["cinnabar"],  RAMPS["cyan_jade"]),
    "armor_rift_light":    ("light",  RAMPS["ink"],        RAMPS["gold"],      RAMPS["ember"]),
}


def draw_armor_icon_32(slot: str, weight: str, pri_r, trim_r, glow_r) -> Image.Image:
    c = PixelCanvas(32, 32)
    if slot == "helmet":
        if weight == "light":
            # Pointed arcane hood / Daoist cloud-crown cowl
            c.fill_polygon([(16.0, 4.0), (24.5, 11.5), (26.0, 24.5), (20.5, 26.5), (16.0, 24.0), (11.5, 26.5), (6.0, 24.5), (7.5, 11.5)], pri_r, bevel=2.4)
            c.fill_sdf(lambda x, y: math.hypot((x - 16.0) * 1.15, (y - 17.5) * 0.95) - 5.2, RAMPS["obsidian"])
            c.line(10.0, 12.0, 16.0, 8.5, trim_r[3], thickness=1.5)
            c.line(22.0, 12.0, 16.0, 8.5, trim_r[3], thickness=1.5)
        elif weight == "medium":
            # Sculpted ranger/cultivator winged brow-crown & cheek-guard helm
            c.fill_polygon([(8.0, 10.5), (16.0, 5.0), (24.0, 10.5), (25.5, 21.5), (20.8, 26.2), (18.8, 21.5), (16.0, 19.8), (13.2, 21.5), (11.2, 26.2), (6.5, 21.5)], pri_r, bevel=2.2)
            # Winged brow crest & forehead crown
            c.line(7.0, 11.0, 16.0, 8.2, trim_r[3], thickness=1.8)
            c.line(25.0, 11.0, 16.0, 8.2, trim_r[3], thickness=1.8)
            c.fill_polygon([(13.5, 3.8), (16.0, 6.2), (18.5, 3.8), (16.0, 10.2)], trim_r)
            c.fill_polygon([(11.5, 15.0), (20.5, 15.0), (19.0, 19.5), (13.0, 19.5)], RAMPS["obsidian"])
        else:
            # Heavy Gothic Greathelm / Crowned Knight Helm
            c.fill_polygon([(8.0, 9.5), (16.0, 4.8), (24.0, 9.5), (25.0, 23.0), (16.0, 27.2), (7.0, 23.0)], pri_r, bevel=2.5)
            c.rect(10, 15, 21, 17, OUTLINE[:3])  # T-visor horizontal slit
            c.rect(15, 16, 16, 23, OUTLINE[:3])  # T-visor vertical slit
            c.rect(15, 6, 16, 14, trim_r[3])     # Crest ridge
            c.line(8.5, 13.0, 23.5, 13.0, trim_r[3], thickness=1.4)
        if glow_r is not None:
            c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 10.5) - 2.0, glow_r, glow_core=True)

    elif slot == "chestplate":
        if weight == "light":
            # Flowing layered robe / Daoist wide-sleeve vestment
            c.fill_polygon([(9.5, 5.5), (22.5, 5.5), (28.0, 14.5), (24.0, 18.0), (21.5, 14.0), (23.0, 27.5), (9.0, 27.5), (10.5, 14.0), (8.0, 18.0), (4.0, 14.5)], pri_r, bevel=2.2)
            # Crossed lapel sash
            c.line(11.5, 6.0, 19.5, 18.0, trim_r[3], thickness=2.0)
            c.line(20.5, 6.0, 12.5, 18.0, trim_r[2], thickness=1.6)
            c.rect(10, 18, 21, 20, trim_r[3])
        elif weight == "medium":
            # Fitted brigandine / martial cloud-shoulder tunic
            c.fill_polygon([(6.0, 7.0), (12.0, 5.5), (16.0, 8.2), (20.0, 5.5), (26.0, 7.0), (27.5, 14.5), (22.5, 15.5), (21.5, 26.8), (10.5, 26.8), (9.5, 15.5), (4.5, 14.5)], pri_r, bevel=2.3)
            c.rect(10, 20, 21, 22, trim_r[3])
            c.line(6.0, 8.0, 12.0, 12.5, trim_r[3], thickness=1.8)
            c.line(26.0, 8.0, 20.0, 12.5, trim_r[3], thickness=1.8)
        else:
            # Heavy Broad-Pauldron Cuirass!
            c.fill_polygon([(4.5, 6.5), (11.8, 5.5), (16.0, 8.5), (20.2, 5.5), (27.5, 6.5), (28.0, 14.8), (22.5, 15.5), (21.5, 26.5), (16.0, 28.0), (10.5, 26.5), (9.5, 15.5), (4.0, 14.8)], pri_r, bevel=2.5)
            # Sculpted pauldron rims & belt
            c.line(4.5, 7.5, 10.5, 14.5, trim_r[3], thickness=1.8)
            c.line(27.5, 7.5, 21.5, 14.5, trim_r[3], thickness=1.8)
            c.rect(10, 21, 21, 23, trim_r[3])
            c.rect(15, 9, 16, 20, trim_r[2])
        if glow_r is not None:
            c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 13.5) - 2.6, glow_r, glow_core=True)

    elif slot == "leggings":
        # Waist belt + sculpted dual greave/trouser legs
        c.fill_polygon([(7.5, 5.5), (24.5, 5.5), (24.5, 11.5), (23.5, 27.5), (17.5, 27.5), (16.0, 15.0), (14.5, 27.5), (8.5, 27.5), (7.5, 11.5)], pri_r, bevel=2.2)
        c.rect(7, 6, 24, 9, trim_r[3])
        if weight == "heavy":
            # Articulated knee cops
            c.fill_sdf(lambda x, y: math.hypot(x - 11.2, y - 19.0) - 2.4, trim_r)
            c.fill_sdf(lambda x, y: math.hypot(x - 20.8, y - 19.0) - 2.4, trim_r)
        elif weight == "light":
            # Center hanging skirt sash
            c.rect(14, 9, 17, 23, trim_r[3])
        if glow_r is not None:
            c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 7.8) - 1.8, glow_r, glow_core=True)

    elif slot == "boots":
        # Paired heroic sabatons / martial boots
        for sx in (0, 1):
            ox = 5.5 if sx == 0 else 16.5
            pts = [(ox + 1.5, 7.5), (ox + 8.5, 7.5), (ox + 8.5, 20.5),
                   (ox + (10.5 if sx == 1 else 9.5), 25.8), (ox + (0.5 if sx == 0 else 1.0), 25.8),
                   (ox + 1.2, 20.5)]
            c.fill_polygon(pts, pri_r, bevel=1.8)
            c.rect(int(ox + 1), 8, int(ox + 8), 10, trim_r[3])
            c.rect(int(ox + 1), 24, int(ox + 9), 25, trim_r[2])
            if glow_r is not None:
                c.px(int(ox + 5), 15, glow_r[4])
                c.px(int(ox + 5), 16, glow_r[3])

    c.add_outline(OUTLINE)
    c.enforce_safe_margin(2)
    return c.to_image()


# -----------------------------------------------------------------------------
# 3.3 Accessories (10) & Relics / Artifacts (7)
# -----------------------------------------------------------------------------

def draw_accessory_icon_32(acc_id: str) -> Image.Image:
    c = PixelCanvas(32, 32)
    is_neck = "necklace" in acc_id or "pendant" in acc_id
    if is_neck:
        chain_r = RAMPS["silver"] if "starlight" in acc_id else (RAMPS["antique_gold"] if "ashen" in acc_id else RAMPS["gold"])
        gem_r = (RAMPS["frost"] if "starlight" in acc_id else
                 RAMPS["ember"] if "ashen" in acc_id else
                 RAMPS["cyan_jade"] if "taixu" in acc_id else RAMPS["arcane"])
        # Curved U-chain necklace
        for i in range(30):
            t = i / 29.0
            ang = math.radians(15 + 150 * t)
            px = 16.0 + math.cos(ang) * 9.2
            py = 8.0 + math.sin(ang) * 11.2
            c.px(int(round(px)), int(round(py)), chain_r[3 if i % 2 == 0 else 2])
            c.px(int(round(px)), int(round(py)) + 1, chain_r[1])
        # Sculpted pendant mount + gem
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 21.8) - 5.2, chain_r, bevel=1.8)
        if "yinyang" in acc_id:
            c.fill_sdf(lambda x, y: math.hypot(x - 14.5, y - 21.8) - 2.6, RAMPS["ember"], glow_core=True)
            c.fill_sdf(lambda x, y: math.hypot(x - 17.5, y - 21.8) - 2.6, RAMPS["cyan_jade"], glow_core=True)
        else:
            c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 21.8) - 3.0, gem_r, glow_core=True)
            c.px(15, 20, (255, 255, 255))
    else:
        # Elegant tilted signet / jade band ring
        band_r = (RAMPS["iron"] if "iron" in acc_id else
                  RAMPS["celadon"] if "jade" in acc_id else
                  RAMPS["obsidian"] if "ashen" in acc_id else
                  RAMPS["antique_gold"] if "rift" in acc_id else
                  RAMPS["gold"])
        gem_r = (RAMPS["silver"] if "iron" in acc_id else
                 RAMPS["celadon"] if "jade" in acc_id else
                 RAMPS["ember"] if "ashen" in acc_id else
                 RAMPS["cyan_jade"] if "taixu" in acc_id else
                 RAMPS["purple_gold"] if "yuxiao" in acc_id else RAMPS["arcane"])
        # Oval ring band (hollow torus)
        def ring_sdf(x: float, y: float) -> float:
            d = math.hypot((x - 16.0) * 0.92, (y - 18.2) * 1.15)
            return abs(d - 7.0) - 2.0
        c.fill_sdf(ring_sdf, band_r, bevel=1.6)
        # Top bezel gem setting
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 10.5) - 4.2, RAMPS["gold"] if band_r is not RAMPS["iron"] else RAMPS["silver"])
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 10.5) - 2.7, gem_r, glow_core=True)
        c.px(15, 9, (255, 255, 255))

    c.add_outline(OUTLINE)
    c.enforce_safe_margin(2)
    return c.to_image()


def draw_relic_icon_32(relic_id: str) -> Image.Image:
    c = PixelCanvas(32, 32)
    if relic_id == "relic_novice_talisman":
        # Yellow-parchment Daoist / Arcane hybrid ward charm
        c.fill_polygon([(10.0, 5.0), (22.0, 5.0), (22.0, 26.5), (16.0, 28.5), (10.0, 26.5)], RAMPS["parchment"], bevel=1.8)
        c.rect(10, 5, 21, 7, RAMPS["cinnabar"][2])
        c.line(16, 10, 16, 23, RAMPS["cinnabar"][2], thickness=1.5)
        c.line(12, 13, 20, 13, RAMPS["cinnabar"][2], thickness=1.4)
        c.line(13, 18, 19, 18, RAMPS["cinnabar"][2], thickness=1.4)
        c.px(16, 15, RAMPS["holy"][4])
    elif relic_id == "relic_ember_insignia":
        # Iconic Winged Black-Flame Sanctuary Crest (余烬徽章)
        c.fill_polygon([(3.5, 9.5), (11.5, 12.0), (10.5, 20.0), (5.0, 17.5)], RAMPS["gold"], bevel=1.5)
        c.fill_polygon([(28.5, 9.5), (20.5, 12.0), (21.5, 20.0), (27.0, 17.5)], RAMPS["gold"], bevel=1.5)
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 16.0) - 8.2, RAMPS["obsidian"], bevel=2.0)
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 16.0) - 6.6, RAMPS["gold"], bevel=1.5)
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 16.0) - 4.4, RAMPS["ember"], glow_core=True)
        c.px(16, 15, (255, 250, 218))
    elif relic_id == "relic_yinyang_twin_core":
        # Balanced 50/50 Fusion Twin-Phase Taiji Orb: Molten Orange vs Luminous Cyan-Jade!
        c.fill_sdf(lambda x, y: abs(math.hypot(x - 16.0, y - 16.0) - 10.5) - 1.2, RAMPS["gold"])
        for y in range(6, 26):
            for x in range(6, 26):
                dx, dy = x + 0.5 - 16.0, y + 0.5 - 16.0
                r = math.hypot(dx, dy)
                if r <= 8.8:
                    # True circular Yin-Yang geometry: upper half circle (0,-4.4) belongs to Yang, lower (0,+4.4) to Yin
                    is_yang = dx < 0.0
                    if math.hypot(dx, dy + 4.4) <= 4.4:
                        is_yang = True
                    if math.hypot(dx, dy - 4.4) <= 4.4:
                        is_yang = False
                    # Opposite-color eyes
                    if math.hypot(dx, dy + 4.4) <= 1.75:
                        is_yang = False
                    elif math.hypot(dx, dy - 4.4) <= 1.75:
                        is_yang = True
                    ramp = RAMPS["ember"] if is_yang else RAMPS["cyan_jade"]
                    shade = max(0.0, min(1.0, 0.92 - (r / 10.0) * 0.55))
                    c.px(x, y, quantize_ramp(ramp, shade, steps=5))
    elif relic_id == "relic_taixu_mirror":
        # Octagonal Immortal Bagua Mirror (太虚镜)
        def oct_sdf(x: float, y: float, r: float) -> float:
            ax, ay = abs(x - 16.0), abs(y - 14.2)
            return max(ax, ay, (ax + ay) * 0.7071) - r
        c.fill_sdf(lambda x, y: oct_sdf(x, y, 9.6), RAMPS["antique_gold"], bevel=2.0)
        c.fill_sdf(lambda x, y: oct_sdf(x, y, 6.8), RAMPS["cyan_jade"], glow_core=True)
        # Mirror handle & jade tassel
        c.rect(14, 23, 17, 28, RAMPS["antique_gold"][3])
        c.line(12.5, 11.5, 15.5, 8.5, (255, 255, 255), thickness=1.2)
    elif relic_id == "relic_qinglian_sword_box":
        # Miniature Azure-Lotus Immortal Sword Box Relic (青莲剑匣)
        c.fill_polygon([(10.0, 10.5), (22.0, 10.5), (22.5, 26.5), (9.5, 26.5)], RAMPS["xuan_iron"], bevel=2.0)
        c.rect(9, 10, 22, 12, RAMPS["gold"][3])
        c.rect(9, 25, 22, 26, RAMPS["gold"][2])
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 18.5) - 3.0, RAMPS["cyan_jade"], glow_core=True)
        for hx, top in ((11.5, 5.2), (16.0, 3.6), (20.5, 5.2)):
            c.line(hx, 10.5, hx, top, RAMPS["cyan_jade"][4], thickness=1.6)
    elif relic_id == "relic_spirit_gourd":
        # Waist-Cinched Golden-Jade Immortal Spirit Gourd (聚灵葫)
        c.fill_sdf(lambda x, y: math.hypot((x - 16.0) * 0.92, (y - 20.5) * 1.0) - 6.8, RAMPS["gold"], bevel=2.6)
        c.fill_sdf(lambda x, y: math.hypot((x - 16.0) * 1.0, (y - 11.2) * 1.05) - 4.6, RAMPS["gold"], bevel=2.2)
        # Cinnabar waist cord + knot
        c.rect(11, 14, 20, 15, RAMPS["cinnabar"][3])
        c.line(20.0, 15.0, 24.0, 19.0, RAMPS["cinnabar"][3], thickness=1.4)
        # Glowing jade stopper & spirit wisp
        c.rect(14, 5, 17, 7, RAMPS["celadon"][4])
        c.px(16, 4, RAMPS["cyan_jade"][4]); c.px(18, 4, RAMPS["celadon"][3])
    else:  # relic_dragonheart_orb
        c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 7.8, RAMPS["crimson"], glow_core=True)
        # 4 golden dragon claws gripping orb
        for pts in [
            [(7.0, 11.0), (10.5, 15.0), (9.5, 22.0), (6.5, 18.0)],
            [(25.0, 11.0), (21.5, 15.0), (22.5, 22.0), (25.5, 18.0)],
            [(11.0, 25.0), (16.0, 22.0), (21.0, 25.0), (16.0, 28.0)],
        ]:
            c.fill_polygon(pts, RAMPS["gold"], bevel=1.3)
        c.px(14, 13, (255, 245, 220))

    c.add_outline(OUTLINE)
    c.enforce_safe_margin(2)
    return c.to_image()


# -----------------------------------------------------------------------------
# 3.4 56 Gems & Spirit Stones (4 Tiers x 7 Elements x Western / Eastern)
# -----------------------------------------------------------------------------

def draw_gem_icon_32(system: str, element: str, tier: int) -> Image.Image:
    """Shared crisp silhouette per (system, tier), cleanly recolored across all 7 elements."""
    c = PixelCanvas(32, 32)
    ramp = ELEMENT_RAMPS[element] if system == "western" else EAST_ELEMENT_RAMPS[element]
    trim = RAMPS["gold"] if tier >= 3 else RAMPS["antique_gold"]

    if system == "western":
        if tier == 1:
            # T1: Rough angular crystal shard
            pts = [(16.0, 6.0), (22.5, 13.5), (20.5, 25.0), (13.0, 26.2), (9.8, 17.5)]
            c.fill_polygon(pts, ramp, bevel=2.4)
            c.line(15.5, 8.5, 15.0, 23.0, ramp[4], thickness=1.0)
        elif tier == 2:
            # T2: Clean brilliant octagonal-cut magic gem
            pts = [(12.0, 6.0), (20.0, 6.0), (25.5, 11.5), (25.5, 20.5), (20.0, 26.0), (12.0, 26.0), (6.5, 20.5), (6.5, 11.5)]
            c.fill_polygon(pts, ramp, bevel=2.8)
            inner = [(13.5, 10.0), (18.5, 10.0), (21.5, 13.5), (21.5, 18.5), (18.5, 22.0), (13.5, 22.0), (10.5, 18.5), (10.5, 13.5)]
            c.fill_polygon(inner, ramp, bevel=1.5, glow_core=True)
            c.px(13, 11, (255, 255, 255))
        elif tier == 3:
            # T3: Crowned marquise diamond prism with gold prong claws
            pts = [(16.0, 4.2), (24.5, 16.0), (16.0, 27.8), (7.5, 16.0)]
            c.fill_polygon(pts, ramp, bevel=3.2, glow_core=True)
            c.fill_polygon([(16.0, 9.0), (20.5, 16.0), (16.0, 23.0), (11.5, 16.0)], ramp, bevel=1.8, glow_core=True)
            # 4 gold setting claws
            for x0, y0, x1, y1 in ((7.5, 11.0, 11.5, 13.0), (24.5, 11.0, 20.5, 13.0),
                                   (7.5, 21.0, 11.5, 19.0), (24.5, 21.0, 20.5, 19.0)):
                c.line(x0, y0, x1, y1, trim[3], thickness=1.8)
            c.px(15, 11, (255, 255, 255))
        else:
            # T4: Sovereign Astral Star-Crystal with golden filigree halo
            c.fill_sdf(lambda x, y: abs(math.hypot(x - 16.0, y - 16.0) - 10.6) - 1.0, trim)
            # 8-pointed radiant gem star
            pts = []
            for i in range(16):
                ang = math.radians(i * 22.5 - 90)
                r = 11.2 if i % 4 == 0 else (8.6 if i % 2 == 0 else 5.8)
                pts.append((16.0 + math.cos(ang) * r, 16.0 + math.sin(ang) * r))
            c.fill_polygon(pts, ramp, bevel=3.0, glow_core=True)
            c.px(15, 13, (255, 255, 255)); c.px(16, 13, (255, 255, 255))
    else:
        # Eastern Five-Element Spirit Stones (五行灵石: smooth jade/orb/Bi-disc/immortal core!)
        if tier == 1:
            # T1: Smooth river-worn spirit jade pebble with subtle inner vein
            c.fill_sdf(lambda x, y: math.hypot((x - 16.0) * 0.95, (y - 16.5) * 1.12) - 7.8, ramp, bevel=3.0)
            c.line(12.5, 13.0, 18.5, 19.5, ramp[4], thickness=1.2)
            c.px(13, 12, (255, 255, 255))
        elif tier == 2:
            # T2: Polished round spirit bead with swirling qi band
            c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 8.6, ramp, bevel=3.2, glow_core=True)
            for i in range(18):
                t = i / 17.0
                px = 10.0 + 12.0 * t
                py = 16.0 + 3.2 * math.sin(t * math.pi * 2.0)
                c.px(int(round(px)), int(round(py)), ramp[4])
            c.px(13, 11, (255, 255, 255))
        elif tier == 3:
            # T3: Traditional Eastern Jade Bi-Disc (玉璧) with carved gold inner collar
            c.fill_sdf(lambda x, y: abs(math.hypot(x - 16.0, y - 16.0) - 7.2) - 3.6, ramp, bevel=2.4)
            c.fill_sdf(lambda x, y: abs(math.hypot(x - 16.0, y - 16.0) - 3.6) - 0.85, trim)
            c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 2.3, ramp, glow_core=True)
            c.px(13, 9, (255, 255, 255))
        else:
            # T4: Immortal Spirit Core orb embraced by golden cloud-crescent halo!
            c.fill_sdf(lambda x, y: abs(math.hypot(x - 16.0, y - 16.0) - 10.4) - 1.15, trim)
            # Cloud ear curls left/right
            c.fill_sdf(lambda x, y: math.hypot(x - 5.5, y - 16.0) - 2.0, trim)
            c.fill_sdf(lambda x, y: math.hypot(x - 26.5, y - 16.0) - 2.0, trim)
            c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 7.6, ramp, bevel=3.0, glow_core=True)
            c.px(14, 12, (255, 255, 255)); c.px(15, 12, (255, 255, 255))

    c.add_outline(OUTLINE)
    c.enforce_safe_margin(2)
    return c.to_image()


# -----------------------------------------------------------------------------
# 3.5 Consumables, Flasks, Materials, Tokens, Blueprints & Quest Items
# -----------------------------------------------------------------------------

def draw_misc_item_icon_32(item_id: str) -> Image.Image:
    c = PixelCanvas(32, 32)
    if item_id in ("consumable_healing_flask_west", "consumable_healing_flask_west_empty", "consumable_hp_potion_minor"):
        empty = "empty" in item_id
        minor = "minor" in item_id
        glass_r = RAMPS["silver"]
        liq_r = RAMPS["crimson"] if not empty else RAMPS["obsidian"]
        r_body = 6.2 if minor else 7.6
        # Faceted Western alchemist flask
        c.fill_sdf(lambda x, y: math.hypot((x - 16.0) * 0.96, (y - 19.5) * 1.0) - r_body, glass_r, bevel=2.0)
        if not empty:
            c.fill_sdf(lambda x, y: max(math.hypot((x - 16.0) * 0.96, (y - 19.5) * 1.0) - (r_body - 1.3), 16.5 - y), liq_r, glow_core=True)
        else:
            c.fill_sdf(lambda x, y: math.hypot((x - 16.0) * 0.96, (y - 19.5) * 1.0) - (r_body - 1.5), RAMPS["obsidian"])
        # Neck & gold stopper
        c.rect(13, 8, 18, 12, glass_r[3])
        c.rect(12, 5, 19, 8, RAMPS["gold"][3] if not minor else RAMPS["wood"][3])
        c.px(12, 18, (255, 255, 255)); c.px(13, 17, (255, 255, 255))

    elif item_id in ("consumable_healing_flask_east", "consumable_healing_flask_east_empty", "consumable_qi_elixir_minor"):
        empty = "empty" in item_id
        minor = "minor" in item_id
        if minor:
            # Glowing single turquoise qi elixir pill
            c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 7.0, RAMPS["celadon"], glow_core=True)
            c.px(13, 13, (255, 255, 255))
        else:
            # Eastern Celadon Jade Elixir Gourd (回春灵丹)
            body_r = RAMPS["celadon"] if not empty else RAMPS["xuan_iron"]
            c.fill_sdf(lambda x, y: math.hypot((x - 16.0) * 0.95, (y - 20.4) * 1.0) - 6.8, body_r, bevel=2.5, glow_core=(not empty))
            c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 11.4) - 4.4, body_r, bevel=2.0)
            c.rect(11, 14, 20, 15, RAMPS["cinnabar"][3] if not empty else RAMPS["bronze"][2])
            c.rect(14, 5, 17, 7, RAMPS["gold"][3])
            if not empty:
                c.px(13, 19, (255, 255, 255))

    elif "enhance_stone" in item_id:
        tier = int(item_id[-1])
        ramp = RAMPS["frost"] if tier == 1 else (RAMPS["arcane"] if tier == 2 else RAMPS["holy"])
        if tier == 1:
            # T1: Single raw faceted forge crystal
            c.fill_polygon([(16.0, 6.0), (22.5, 13.0), (20.5, 25.0), (11.5, 25.0), (9.5, 13.0)], ramp, bevel=2.4)
            c.line(15.5, 8.5, 15.5, 23.0, ramp[4], thickness=1.0)
        elif tier == 2:
            # T2: Twin clustered arcane forging shards bound by silver collar
            c.fill_polygon([(12.0, 7.5), (17.5, 13.5), (16.5, 25.5), (8.5, 24.5), (7.5, 14.5)], ramp, bevel=2.0)
            c.fill_polygon([(19.5, 4.5), (25.0, 11.5), (23.5, 25.5), (15.5, 25.5), (14.5, 12.5)], ramp, bevel=2.2, glow_core=True)
            c.rect(10, 20, 22, 22, RAMPS["silver"][3])
        else:
            # T3: Crowned radiant sovereign forge stone with golden halo & runes!
            c.fill_sdf(lambda x, y: abs(math.hypot(x - 16.0, y - 16.0) - 10.6) - 1.0, RAMPS["gold"])
            c.fill_polygon([(16.0, 4.0), (23.5, 12.0), (21.5, 25.0), (16.0, 27.8), (10.5, 25.0), (8.5, 12.0)], ramp, bevel=2.6, glow_core=True)
            c.rect(9, 15, 22, 17, RAMPS["gold"][3])
            c.px(16, 11, (255, 255, 255))

    elif item_id == "mat_reforge_stone":
        # Twin-swirl reforge prism (arcane blue + gold)
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 16.0) - 9.2, RAMPS["obsidian"], bevel=2.0)
        c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 5.2, RAMPS["arcane"], glow_core=True)
        c.fill_sdf(lambda x, y: abs(math.hypot(x - 16.0, y - 16.0) - 7.8) - 0.9, RAMPS["gold"])

    elif item_id == "mat_affix_lock_seal":
        # Golden Padlock / Gu-Yuan Seal Stamp (固元印)
        c.fill_sdf(lambda x, y: abs(math.hypot(x - 16.0, y - 11.0) - 4.8) - 1.4, RAMPS["gold"])
        c.fill_polygon([(8.0, 13.0), (24.0, 13.0), (24.0, 27.0), (8.0, 27.0)], RAMPS["antique_gold"], bevel=2.0)
        c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 20.0) - 2.6, RAMPS["cyan_jade"], glow_core=True)

    elif item_id in ("mat_inherit_scroll", "consumable_return_scroll", "blueprint_legendary_weapon", "quest_goblin_order"):
        is_bp = "blueprint" in item_id
        is_ret = "return" in item_id
        is_inh = "inherit" in item_id
        page_r = RAMPS["frost"] if is_bp else RAMPS["parchment"]
        seal_r = RAMPS["holy"] if is_bp else (RAMPS["cyan_jade"] if is_ret else (RAMPS["arcane"] if is_inh else RAMPS["cinnabar"]))
        # Rolled parchment scroll with wooden end-rods & glowing wax/jade seal
        c.fill_polygon([(7.0, 8.0), (25.0, 8.0), (25.0, 24.0), (7.0, 24.0)], page_r, bevel=2.0)
        c.rect(5, 6, 26, 9, RAMPS["gold"][3] if is_bp else RAMPS["wood"][3])
        c.rect(5, 23, 26, 26, RAMPS["gold"][2] if is_bp else RAMPS["wood"][2])
        c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 3.6, seal_r, glow_core=True)

    elif item_id == "mat_flask_upgrade_essence":
        # Glowing emerald-crimson life drop inside golden chalice ring
        c.fill_polygon([(16.0, 4.5), (23.5, 17.5), (21.0, 25.0), (16.0, 27.2), (11.0, 25.0), (8.5, 17.5)], RAMPS["celadon"], bevel=2.5, glow_core=True)
        c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 18.5) - 3.0, RAMPS["holy"], glow_core=True)

    elif item_id == "token_ashen_crest":
        # Western Ashen Sanctum Pity Crest Coin (灰烬徽记)
        c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 10.2, RAMPS["gold"], bevel=2.2)
        c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 7.5, RAMPS["obsidian"], bevel=1.5)
        c.fill_sdf(lambda x, y: abs(x - 16.0) + abs(y - 16.0) - 4.5, RAMPS["ember"], glow_core=True)

    elif item_id == "token_taixu_token":
        # Eastern Taixu Sword-Tomb Jade Command Tablet (太虚灵令)
        c.fill_polygon([(10.0, 5.0), (22.0, 5.0), (24.0, 10.0), (22.5, 27.0), (9.5, 27.0), (8.0, 10.0)], RAMPS["cyan_jade"], bevel=2.2)
        c.rect(10, 6, 21, 8, RAMPS["gold"][3])
        c.line(16.0, 11.0, 16.0, 23.0, RAMPS["gold"][4], thickness=1.8)
        c.line(12.5, 15.0, 19.5, 15.0, RAMPS["gold"][4], thickness=1.5)

    elif item_id == "quest_corrupted_wolf_fang":
        c.fill_polygon([(10.0, 6.0), (18.0, 8.0), (23.0, 18.0), (22.0, 27.0), (15.5, 22.0), (11.5, 14.0)], RAMPS["parchment"], bevel=2.0)
        c.line(16.0, 14.0, 21.5, 24.5, RAMPS["shadow"][3], thickness=1.5)

    elif item_id == "quest_bamboo_talisman_shard":
        c.fill_polygon([(9.0, 6.0), (20.0, 8.0), (23.0, 19.0), (15.0, 26.5), (9.5, 21.0)], RAMPS["bamboo"], bevel=2.0)
        c.line(14.0, 11.0, 17.5, 21.0, RAMPS["cinnabar"][3], thickness=1.6)

    elif item_id == "quest_sanctum_seal":
        c.fill_sdf(lambda x, y: math.hypot(x - 16.0, y - 16.0) - 9.4, RAMPS["crimson"], bevel=2.4)
        c.rect(15, 10, 16, 22, RAMPS["gold"][4])
        c.rect(11, 14, 20, 15, RAMPS["gold"][4])

    elif item_id == "quest_rift_crystal":
        c.fill_polygon([(16.0, 4.5), (24.0, 15.0), (16.0, 27.5), (8.0, 15.0)], RAMPS["obsidian"], bevel=2.0)
        c.fill_polygon([(16.0, 6.5), (16.0, 25.5), (9.5, 15.0)], RAMPS["ember"], glow_core=True)
        c.fill_polygon([(16.0, 6.5), (22.5, 15.0), (16.0, 25.5)], RAMPS["cyan_jade"], glow_core=True)

    else:  # quest_sword_soul_fragment
        c.fill_polygon([(11.0, 24.0), (24.0, 6.0), (26.5, 8.5), (16.5, 25.5)], RAMPS["cyan_jade"], bevel=2.0, glow_core=True)
        c.px(23, 8, (255, 255, 255))

    c.add_outline(OUTLINE)
    c.enforce_safe_margin(2)
    return c.to_image()


# -----------------------------------------------------------------------------
# 3.6 52 Skill Icons & 18 Class Emblem Icons (32x32 Crisp HUD Sprites)
# -----------------------------------------------------------------------------

def _make_skill_bg(ramp_bg: Sequence[Tuple[int, int, int]], system: str) -> PixelCanvas:
    """Crisp dark Star-Mist icon backdrop with subtle elemental radial glow (no rarity border)."""
    c = PixelCanvas(32, 32)
    for y in range(2, 30):
        for x in range(2, 30):
            dx = (x - 15.5) / 14.0
            dy = (y - 15.5) / 14.0
            r = math.hypot(dx, dy)
            # Subtle radial mood lighting inside dark indigo-slate tile
            t = max(0.0, 1.0 - r * 0.95)
            base_r, base_g, base_b = 22, 25, 36
            tint = sample_ramp(ramp_bg, 0.25)
            rr = int(base_r * (1.0 - t * 0.55) + tint[0] * (t * 0.55))
            gg = int(base_g * (1.0 - t * 0.55) + tint[1] * (t * 0.55))
            bb = int(base_b * (1.0 - t * 0.55) + tint[2] * (t * 0.55))
            c.arr[y, x] = (rr, gg, bb, 255)
    # Thin subtle 1px recessed inner frame (NOT a rarity frame!)
    edge_col = (56, 62, 82, 255) if system == "western" else (48, 72, 76, 255)
    for i in range(2, 30):
        c.arr[2, i] = edge_col; c.arr[29, i] = edge_col
        c.arr[i, 2] = edge_col; c.arr[i, 29] = edge_col
    return c


def draw_skill_icon_32(branch: str, slot: str) -> Image.Image:
    """Generate distinct, immediately readable 32x32 skill icons for all 52 skills."""
    branch_theme = {
        "paladin":        ("western", RAMPS["holy"],      RAMPS["gold"]),
        "elementalist":   ("western", RAMPS["ember"],     RAMPS["frost"]),
        "marksman":       ("western", RAMPS["ranger"],    RAMPS["holy"]),
        "blade_duelist":  ("eastern", RAMPS["cyan_jade"], RAMPS["moon_white"]),
        "spear_martial":  ("eastern", RAMPS["cinnabar"],  RAMPS["gold"]),
        "alchemy_spirit": ("eastern", RAMPS["celadon"],   RAMPS["cyan_jade"]),
        "common":         ("western", RAMPS["silver"],    RAMPS["gold"]),
    }
    system, r1, r2 = branch_theme[branch]
    # Slot-specific palette overrides for vivid distinction (e.g. Frost Nova blue vs Pyroblast orange!)
    if branch == "elementalist" and slot == "x":
        r1, r2 = RAMPS["frost"], RAMPS["silver"]
    elif branch == "elementalist" and slot in ("c", "v"):
        r1, r2 = RAMPS["arcane"], RAMPS["frost"]
    elif branch == "alchemy_spirit" and slot == "c":
        r1, r2 = RAMPS["shadow"], RAMPS["celadon"]
    elif branch == "alchemy_spirit" and slot == "x":
        r1, r2 = RAMPS["cinnabar"], RAMPS["gold"]

    bg = _make_skill_bg(r1, system)
    fg = PixelCanvas(32, 32)

    if branch == "common":
        if slot == "dodge":
            # Dynamic curved motion trails + leaning silhouette arrow
            fg.line(6, 22, 16, 12, RAMPS["frost"][3], thickness=2.0)
            fg.line(10, 24, 21, 13, RAMPS["frost"][4], thickness=2.4)
            fg.fill_polygon([(18, 8), (26, 9), (24, 17)], RAMPS["frost"], glow_core=True)
        elif slot == "flask":
            fg.fill_sdf(lambda x, y: math.hypot(x - 16, y - 19) - 6.2, RAMPS["crimson"], glow_core=True)
            fg.rect(14, 7, 17, 12, RAMPS["gold"][3])
        elif slot == "return_city":
            fg.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 16) - 8.5) - 1.3, RAMPS["cyan_jade"], glow_core=True)
            fg.fill_polygon([(16, 8), (22, 17), (18, 17), (18, 24), (14, 24), (14, 17), (10, 17)], RAMPS["holy"], glow_core=True)
        else:  # revive
            fg.fill_sdf(lambda x, y: abs(x - 16) + abs(y - 16) - 9.0, RAMPS["holy"], glow_core=True)
            fg.rect(15, 7, 16, 24, (255, 255, 240))
            fg.rect(7, 15, 24, 16, (255, 255, 240))
    else:
        if slot.startswith("basic_"):
            step = int(slot[-1])
            if branch == "paladin":
                # Broad holy sword slashes (1, 2, 3 heavy arcs)
                for k in range(step):
                    off = (k - (step - 1) * 0.5) * 4.5
                    fg.line(7 + off, 24 - off * 0.3, 25 + off * 0.2, 7 - off * 0.2, r1[3 if k < step - 1 else 4], thickness=2.6 if k == step - 1 else 1.8)
                if step == 3:
                    fg.fill_sdf(lambda x, y: abs(x - 21) + abs(y - 11) - 4.0, RAMPS["holy"], glow_core=True)
            elif branch == "elementalist":
                # 1 / 2 / 3 rising elemental bolts (fire/frost/arcane)
                orb_ramps = [RAMPS["ember"], RAMPS["frost"], RAMPS["arcane"]]
                pts_o = [(16, 16)] if step == 1 else ([(11, 19), (21, 13)] if step == 2 else [(10, 21), (16, 12), (22, 20)])
                for idx_o, (ox, oy) in enumerate(pts_o):
                    fg.fill_sdf(lambda x, y, a=ox, b=oy: math.hypot(x - a, y - b) - (4.2 if step == 1 else 3.2), orb_ramps[idx_o], glow_core=True)
            elif branch == "marksman":
                # 1 / 2 / 3 sleek diagonal flying arrows with fletching!
                for k in range(step):
                    off = (k - (step - 1) * 0.5) * 4.8
                    fg.line(7 + off, 23 + off * 0.2, 23 + off * 0.2, 7 + off * 0.2, RAMPS["silver"][3], thickness=1.5)
                    fg.fill_polygon([(20 + off * 0.2, 6 + off * 0.2), (25 + off * 0.2, 6 + off * 0.2), (24 + off * 0.2, 11 + off * 0.2)], r1, glow_core=(step == 3))
            elif branch == "blade_duelist":
                # Flowing Eastern cyan-jade curved crescent sword strokes
                for k in range(step):
                    rad_c = 7.5 + k * 2.2
                    for i in range(14):
                        t_a = i / 13.0
                        ang = math.radians(-135 + 145 * t_a)
                        px = 14.0 + math.cos(ang) * rad_c
                        py = 18.0 + math.sin(ang) * rad_c
                        fg.px(int(round(px)), int(round(py)), r1[4 if k == step - 1 else 3])
                        fg.px(int(round(px)) + 1, int(round(py)), r2[3])
            elif branch == "spear_martial":
                # 1 / 2 / 3 aggressive crimson lance thrusts!
                for k in range(step):
                    sy = 16 + (k - (step - 1) * 0.5) * 5.2
                    fg.line(6, sy, 23, sy, r1[3], thickness=1.8)
                    fg.fill_polygon([(20, sy - 2.6), (26.5, sy), (20, sy + 2.6)], r1 if k < step - 1 else r2, glow_core=(k == step - 1))
            else:  # alchemy_spirit
                # 1 / 2 / 3 floating emerald musical jade notes / spirit wisps
                pts_n = [(16, 16)] if step == 1 else ([(11, 18), (21, 13)] if step == 2 else [(10, 20), (16, 11), (22, 19)])
                for nx, ny in pts_n:
                    fg.fill_sdf(lambda x, y, a=nx, b=ny: math.hypot(x - a, y - b) - 2.8, r1, glow_core=True)
                    fg.line(nx + 2, ny, nx + 2, ny - 6, r2[4], thickness=1.3)

        elif slot == "z":
            if branch == "paladin":  # Radiant Cleave: sweeping golden wide arc
                for i in range(20):
                    t = i / 19.0
                    ang = math.radians(-125 + 175 * t)
                    px, py = 14.5 + math.cos(ang) * 9.5, 16.5 + math.sin(ang) * 9.5
                    fg.fill_sdf(lambda x, y, a=px, b=py, th=1.0 + 1.8 * math.sin(t * math.pi): math.hypot(x - a, y - b) - th, r1, glow_core=True)
            elif branch == "elementalist":  # Pyroblast: blazing fireball with comet tail
                fg.fill_polygon([(5, 25), (14, 10), (22, 18)], RAMPS["ember"])
                fg.fill_sdf(lambda x, y: math.hypot(x - 19, y - 13) - 6.5, RAMPS["ember"], glow_core=True)
                fg.px(20, 12, (255, 255, 230))
            elif branch == "marksman":  # Gale Volley: 3-arrow green wind spread!
                for dy_a in (-6, 0, 6):
                    fg.line(7, 16, 24, 16 + dy_a, r1[4], thickness=1.6)
                    fg.fill_polygon([(21, 14 + dy_a), (26, 16 + dy_a), (21, 18 + dy_a)], r2, glow_core=True)
            elif branch == "blade_duelist":  # Flash Step: twin cyan ink-dash blades
                fg.line(5, 22, 26, 10, r1[4], thickness=2.6)
                fg.line(6, 15, 22, 7, r2[4], thickness=1.5)
                fg.fill_polygon([(20, 7), (27, 9), (23, 15)], r1, glow_core=True)
            elif branch == "spear_martial":  # Dragon Charge: blazing spearhead lance
                fg.line(5, 25, 24, 8, r1[4], thickness=2.8)
                fg.fill_polygon([(17, 7), (26, 6), (25, 15)], r2, glow_core=True)
            else:  # Spring Bloom: radiant emerald healing lotus!
                for a in (0, 60, 120, 180, 240, 300):
                    rad = math.radians(a)
                    fg.fill_sdf(lambda x, y, a0=16 + 5.5 * math.cos(rad), b0=16 + 5.5 * math.sin(rad): math.hypot(x - a0, y - b0) - 3.2, r1, glow_core=True)
                fg.fill_sdf(lambda x, y: math.hypot(x - 16, y - 16) - 3.2, RAMPS["holy"], glow_core=True)

        elif slot == "x":
            if branch == "paladin":  # Aegis Bash: glowing tower shield with shockwave
                fg.fill_polygon([(9, 7), (16, 5), (23, 7), (22, 18), (16, 26), (10, 18)], r1, glow_core=True)
                fg.rect(15, 9, 16, 22, r2[4])
            elif branch == "elementalist":  # Frost Nova: 6-point crystal snowflake
                for a in (0, 60, 120):
                    rad = math.radians(a)
                    fg.line(16 - 9 * math.cos(rad), 16 - 9 * math.sin(rad), 16 + 9 * math.cos(rad), 16 + 9 * math.sin(rad), r1[4], thickness=2.0)
                fg.fill_sdf(lambda x, y: math.hypot(x - 16, y - 16) - 3.2, r2, glow_core=True)
            elif branch == "marksman":  # Piercing Snipe: sniper crosshair + piercing beam arrow
                fg.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 16) - 8.2) - 1.2, r2)
                fg.line(5, 16, 27, 16, r1[4], thickness=2.4)
                fg.fill_polygon([(22, 12), (27.5, 16), (22, 20)], r2, glow_core=True)
            elif branch == "blade_duelist":  # Crescent Draw: razor cyan moon wave
                for i in range(22):
                    t = i / 21.0
                    ang = math.radians(-115 + 210 * t)
                    px, py = 15.0 + math.cos(ang) * 9.2, 16.0 + math.sin(ang) * 9.2
                    fg.fill_sdf(lambda x, y, a=px, b=py, th=0.8 + 2.0 * math.sin(t * math.pi): math.hypot(x - a, y - b) - th, r1, glow_core=True)
            elif branch == "spear_martial":  # Whirl Sweep: fiery 360 spinning ring
                fg.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 16) - 8.6) - 2.0, r1, glow_core=True)
                fg.fill_polygon([(22, 7), (27, 12), (21, 13)], r2, glow_core=True)
            else:  # Danfire Shield: jade-gold protective flame dome
                fg.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 17) - 8.8) - 1.8, r1, glow_core=True)
                fg.fill_polygon([(16, 9), (20, 17), (16, 22), (12, 17)], RAMPS["holy"], glow_core=True)

        elif slot == "c":
            if branch == "paladin":  # Consecration: radiant sanctuary ground cross & ring
                fg.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 18) - 8.8) - 1.4, r1, glow_core=True)
                fg.rect(15, 7, 16, 24, r2[4]); fg.rect(9, 13, 22, 14, r2[4])
            elif branch == "elementalist":  # Chain Lightning: crackling jagged thunderbolt!
                fg.line(18, 5, 11, 16, r1[4], thickness=2.6)
                fg.line(11, 16, 20, 16, r2[4], thickness=2.2)
                fg.line(20, 16, 13, 27, r1[4], thickness=2.6)
            elif branch == "marksman":  # Vault Shot: agile leap arc + downward shot
                for i in range(16):
                    t = i / 15.0
                    fg.px(int(7 + 16 * t), int(22 - 12 * math.sin(t * math.pi)), r1[4])
                    fg.px(int(7 + 16 * t), int(21 - 12 * math.sin(t * math.pi)), r1[3])
                fg.line(19, 11, 11, 24, r2[4], thickness=2.0)
            elif branch == "blade_duelist":  # Mirror Parry: crossed glowing twin jians + glint!
                fg.line(8, 24, 24, 8, r1[4], thickness=2.2)
                fg.line(8, 8, 24, 24, r2[4], thickness=2.2)
                fg.fill_sdf(lambda x, y: abs(x - 16) + abs(y - 16) - 3.6, RAMPS["holy"], glow_core=True)
            elif branch == "spear_martial":  # Sky Vault: soaring meteor spear dive!
                fg.line(16, 6, 16, 23, r1[4], thickness=2.6)
                fg.fill_polygon([(10, 17), (16, 26), (22, 17)], r2, glow_core=True)
            else:  # Venom Hex: purple-green cursed Daoist hex talisman!
                fg.fill_polygon([(10, 6), (22, 6), (22, 25), (16, 27), (10, 25)], r1, glow_core=True)
                fg.line(12, 11, 20, 20, r2[4], thickness=1.8)
                fg.line(20, 11, 12, 20, r2[4], thickness=1.8)

        elif slot == "v":
            if branch == "paladin":  # Sanctuary Oath: angel wings embracing golden heart
                fg.fill_polygon([(4, 10), (13, 14), (11, 22), (5, 19)], r1, glow_core=True)
                fg.fill_polygon([(28, 10), (19, 14), (21, 22), (27, 19)], r1, glow_core=True)
                fg.fill_sdf(lambda x, y: abs(x - 16) + abs(y - 16) - 4.2, r2, glow_core=True)
            elif branch == "elementalist":  # Arcane Blink: split twin-portal teleport flash
                fg.fill_sdf(lambda x, y: math.hypot((x - 10) * 1.3, y - 16) - 4.2, r1, glow_core=True)
                fg.fill_sdf(lambda x, y: math.hypot((x - 22) * 1.3, y - 16) - 4.2, r2, glow_core=True)
                fg.line(12, 16, 20, 16, (255, 255, 255), thickness=1.5)
            elif branch == "marksman":  # Mark Trap: toothed hunter snare with bullseye
                fg.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 16) - 8.4) - 1.6, r1, glow_core=True)
                fg.fill_sdf(lambda x, y: abs(x - 16) + abs(y - 16) - 3.6, r2, glow_core=True)
            elif branch == "blade_duelist":  # Lotus Flurry: 5-petal swirling azure lotus
                for a in (0, 72, 144, 216, 288):
                    rad = math.radians(a - 90)
                    fg.fill_sdf(lambda x, y, a0=16 + 6 * math.cos(rad), b0=16 + 6 * math.sin(rad): math.hypot(x - a0, y - b0) - 3.2, r1, glow_core=True)
                fg.fill_sdf(lambda x, y: math.hypot(x - 16, y - 16) - 2.6, r2, glow_core=True)
            elif branch == "spear_martial":  # Bloodfire Aura: blazing flame crown crest!
                fg.fill_polygon([(16, 5), (21, 13), (25, 11), (22, 24), (10, 24), (7, 11), (11, 13)], r1, glow_core=True)
                fg.fill_polygon([(16, 11), (19, 21), (13, 21)], r2, glow_core=True)
            else:  # Purify Mist: twin swirling jade cleansing spiral drops
                fg.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 16) - 7.2) - 1.8, r1, glow_core=True)
                fg.fill_sdf(lambda x, y: math.hypot(x - 16, y - 16) - 3.5, r2, glow_core=True)

        else:  # slot == "r" Ultimate! Distinct high-impact emblems per branch!
            fg.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 16) - 10.6) - 1.2, r2, glow_core=True)
            if branch == "paladin":  # Judgment Bastion: descending celestial sword + solar starburst
                fg.line(16, 5, 16, 26, (255, 252, 225), thickness=2.6)
                fg.line(10, 11, 22, 11, r2[4], thickness=2.4)
                fg.fill_sdf(lambda x, y: abs(x - 16) + abs(y - 19) - 5.2, r1, glow_core=True)
            elif branch == "elementalist":  # Astral Cataclysm: meteor impact star!
                pts = []
                for i in range(16):
                    ang = math.radians(i * 22.5 - 90)
                    rad = 11.4 if i % 4 == 0 else (7.6 if i % 2 == 0 else 4.2)
                    pts.append((16.0 + math.cos(ang) * rad, 16.0 + math.sin(ang) * rad))
                fg.fill_polygon(pts, RAMPS["ember"], glow_core=True)
                fg.fill_sdf(lambda x, y: math.hypot(x - 16, y - 16) - 3.4, RAMPS["arcane"], glow_core=True)
            elif branch == "marksman":  # Starfall Rain: 3 falling radiant star-arrows!
                for ox in (-5.5, 0.0, 5.5):
                    fg.line(16 + ox + 2, 7, 16 + ox - 2, 23, r2[4], thickness=1.8)
                    fg.fill_polygon([(16 + ox - 4, 20), (16 + ox - 2, 25), (16 + ox + 1, 21)], r1, glow_core=True)
            elif branch == "blade_duelist":  # Taibai Sever: colossal horizontal luminous sword cleave!
                fg.fill_polygon([(4, 15), (16, 11), (28, 15), (28, 17), (16, 21), (4, 17)], r1, glow_core=True)
                fg.line(5, 16, 27, 16, (255, 255, 255), thickness=1.6)
            elif branch == "spear_martial":  # Overlord Breaker: blazing crossed halberd & shatter star
                fg.line(7, 24, 25, 7, r1[4], thickness=2.8)
                fg.fill_polygon([(18, 6), (26, 6), (26, 14)], r2, glow_core=True)
                fg.fill_sdf(lambda x, y: abs(x - 14) + abs(y - 18) - 5.2, r1, glow_core=True)
            else:  # Immortal Cauldron: levitating glowing elixir furnace with rays!
                fg.fill_sdf(lambda x, y: math.hypot(x - 16, y - 19) - 5.5, r1, glow_core=True)
                fg.fill_polygon([(16, 6), (20, 14), (12, 14)], RAMPS["holy"], glow_core=True)
                fg.rect(10, 14, 21, 15, RAMPS["gold"][4])

    fg.add_outline(OUTLINE)
    # Composite foreground onto dark skill backdrop
    out = bg.to_image()
    out.alpha_composite(fg.to_image())
    return out


CLASS_EMBLEM_SPECS: Dict[str, Tuple[str, Sequence[Tuple[int,int,int]], str]] = {
    # 6 Archetypes
    "warrior":          ("western", RAMPS["gold"],        "sword_shield"),
    "mage":             ("western", RAMPS["arcane"],      "star_staff"),
    "ranger":           ("western", RAMPS["ranger"],      "bow_arrow"),
    "sword_cultivator": ("eastern", RAMPS["cyan_jade"],   "twin_jian"),
    "body_cultivator":  ("eastern", RAMPS["cinnabar"],    "spear_fist"),
    "daoist":           ("eastern", RAMPS["celadon"],     "bagua_flute"),
    # 12 Branches
    "paladin":          ("western", RAMPS["holy"],        "shield_cross"),
    "berserker":        ("western", RAMPS["ember"],       "axe"),
    "elementalist":     ("western", RAMPS["ember"],       "elem_tri"),
    "cleric":           ("western", RAMPS["holy"],        "chalice"),
    "marksman":         ("western", RAMPS["ranger"],      "bow_arrow"),
    "assassin":         ("western", RAMPS["shadow"],      "twin_dagger"),
    "flying_sword":     ("eastern", RAMPS["cyan_jade"],   "twin_jian"),
    "blade_duelist":    ("eastern", RAMPS["cyan_jade"],   "crescent_jian"),
    "vajra":            ("eastern", RAMPS["gold"],        "lotus_bell"),
    "spear_martial":    ("eastern", RAMPS["cinnabar"],    "spear_fist"),
    "talisman_array":   ("eastern", RAMPS["purple_gold"], "bagua_flute"),
    "alchemy_spirit":   ("eastern", RAMPS["celadon"],     "gourd"),
    # 24 Specializations (Lv.20 — 100% synced with data/realmbridge/rpg/classes/*.json)
    "paladin_bulwark":            ("western", RAMPS["silver"],      "shield_cross"),
    "paladin_crusader":           ("western", RAMPS["holy"],        "sword_shield"),
    "berserker_earthshaker":      ("western", RAMPS["ember"],       "axe"),
    "berserker_bloodfrenzy":      ("western", RAMPS["crimson"],     "axe"),
    "elementalist_pyromancer":    ("western", RAMPS["ember"],       "star_staff"),
    "elementalist_stormfrost":    ("western", RAMPS["frost"],       "elem_tri"),
    "cleric_grace":               ("western", RAMPS["holy"],        "chalice"),
    "cleric_discipline":          ("western", RAMPS["gold"],        "shield_cross"),
    "marksman_windrunner":        ("western", RAMPS["ranger"],      "bow_arrow"),
    "marksman_sniper":            ("western", RAMPS["holy"],        "bow_arrow"),
    "assassin_nightblade":        ("western", RAMPS["shadow"],      "twin_dagger"),
    "assassin_venom":             ("western", RAMPS["celadon"],     "twin_dagger"),
    "flying_sword_myriad":        ("eastern", RAMPS["cyan_jade"],   "twin_jian"),
    "flying_sword_lotus_array":   ("eastern", RAMPS["celadon"],     "crescent_jian"),
    "blade_duelist_flash":        ("eastern", RAMPS["cyan_jade"],   "crescent_jian"),
    "blade_duelist_iaido":        ("eastern", RAMPS["moon_white"],  "twin_jian"),
    "vajra_xuanwu":               ("eastern", RAMPS["antique_gold"],"lotus_bell"),
    "vajra_arhat":                ("eastern", RAMPS["gold"],        "spear_fist"),
    "spear_martial_dragon":       ("eastern", RAMPS["gold"],        "spear_fist"),
    "spear_martial_bloodflame":   ("eastern", RAMPS["crimson"],     "spear_fist"),
    "talisman_array_thunder":     ("eastern", RAMPS["arcane"],      "bagua_flute"),
    "talisman_array_bagua":       ("eastern", RAMPS["purple_gold"], "bagua_flute"),
    "alchemy_spirit_apothecary":  ("eastern", RAMPS["celadon"],     "gourd"),
    "alchemy_spirit_hex":         ("eastern", RAMPS["shadow"],      "gourd"),
}


def draw_class_icon_32(cls_id: str) -> Image.Image:
    system, ramp, motif = CLASS_EMBLEM_SPECS[cls_id]
    c = PixelCanvas(32, 32)
    # Medallion crest plate
    if system == "western":
        c.fill_polygon([(6, 6), (16, 3.5), (26, 6), (25, 19), (16, 28.5), (7, 19)], RAMPS["obsidian"], bevel=2.0)
        c.line(6.5, 6.5, 16, 4.2, ramp[3], thickness=1.4)
        c.line(25.5, 6.5, 16, 4.2, ramp[3], thickness=1.4)
    else:
        c.fill_sdf(lambda x, y: math.hypot(x - 16, y - 16) - 11.5, RAMPS["ink"], bevel=2.0)
        c.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 16) - 10.6) - 0.9, ramp)

    # Bold center motif
    if motif in ("sword_shield", "shield_cross"):
        c.rect(15, 8, 16, 23, ramp[4])
        c.rect(10, 13, 21, 14, ramp[4])
    elif motif in ("star_staff", "elem_tri"):
        c.fill_sdf(lambda x, y: abs(x - 16) + abs(y - 16) - 6.8, ramp, glow_core=True)
    elif motif == "bow_arrow":
        c.line(9, 23, 23, 9, ramp[4], thickness=2.2)
        c.fill_polygon([(19, 8), (24, 8), (24, 13)], ramp, glow_core=True)
    elif motif in ("twin_jian", "crescent_jian"):
        c.line(9, 23, 23, 9, ramp[4], thickness=2.0)
        c.line(10, 11, 22, 23, ramp[3], thickness=1.5)
    elif motif == "spear_fist":
        c.line(8, 24, 23, 9, ramp[3], thickness=2.0)
        c.fill_polygon([(19, 7), (25, 7), (23, 13)], ramp, glow_core=True)
    elif motif == "gourd":
        c.fill_sdf(lambda x, y: math.hypot(x - 16, y - 19) - 5.2, ramp, glow_core=True)
        c.fill_sdf(lambda x, y: math.hypot(x - 16, y - 11) - 3.4, ramp, glow_core=True)
    else:
        c.fill_sdf(lambda x, y: abs(math.hypot(x - 16, y - 16) - 5.8) - 1.3, ramp, glow_core=True)
        c.fill_sdf(lambda x, y: math.hypot(x - 16, y - 16) - 2.6, ramp, glow_core=True)

    c.add_outline(OUTLINE)
    c.enforce_safe_margin(2)
    return c.to_image()


def build_all_2d_icons() -> Dict[str, List[Tuple[str, Image.Image]]]:
    """Generate every single 32x32 2D icon (items, armors, accessories, relics, 56 gems, mats, skills, classes)."""
    sheets: Dict[str, List[Tuple[str, Image.Image]]] = {
        "weapons_offhands": [],
        "armors": [],
        "accessories_relics": [],
        "gems_west": [],
        "gems_east": [],
        "consumables_mats": [],
        "skills": [],
        "classes": [],
    }

    # 1. 36 Weapons & Offhands (items/*.json already generated in Part 2 with 2D/3D select!)
    for item_id, _branch, arch, tier, _sys in WEAPON_OFFHAND_CATALOG:
        sub = "weapon" if item_id.startswith("weapon_") else "offhand"
        img = draw_weapon_icon_32(arch, tier)
        _save_icon_and_models(item_id, sub, img, write_item_def=False)
        sheets["weapons_offhands"].append((item_id, img))

    # 2. 36 Armors (9 families x 4 slots)
    for fam, (weight, pri_r, trim_r, glow_r) in ARMOR_FAMILY_SPECS.items():
        for slot in ("helmet", "chestplate", "leggings", "boots"):
            aid = f"{fam}_{slot}"
            img = draw_armor_icon_32(slot, weight, pri_r, trim_r, glow_r)
            _save_icon_and_models(aid, "armor", img, write_item_def=True)
            sheets["armors"].append((aid, img))

    # 3. 10 Accessories
    acc_ids = [
        "acc_starlight_necklace", "acc_iron_signet_ring", "acc_jade_band_ring",
        "acc_ashen_pendant", "acc_ashen_ring", "acc_rift_yinyang_necklace",
        "acc_rift_spirit_ring", "acc_taixu_jade_necklace", "acc_taixu_sword_ring",
        "acc_yuxiao_spirit_ring",
    ]
    for aid in acc_ids:
        img = draw_accessory_icon_32(aid)
        _save_icon_and_models(aid, "accessory", img, write_item_def=True)
        sheets["accessories_relics"].append((aid, img))

    # 4. 7 Relics / Artifacts (6 of them already have 3D items/*.json; novice_talisman is pure 2D)
    relic_ids = ["relic_novice_talisman"] + RELIC_3D_IDS
    for rid in relic_ids:
        img = draw_relic_icon_32(rid)
        _save_icon_and_models(rid, "relic", img, write_item_def=(rid not in RELIC_3D_IDS))
        sheets["accessories_relics"].append((rid, img))

    # 5. 56 Gems & Spirit Stones (gem_west_{el}_t{1..4} & gem_east_{el}_t{1..4})
    for sys_short, sys_full, bucket in (("west", "western", "gems_west"), ("east", "eastern", "gems_east")):
        for el in ELEMENTS:
            for tier in (1, 2, 3, 4):
                gid = f"gem_{sys_short}_{el}_t{tier}"
                img = draw_gem_icon_32(sys_full, el, tier)
                _save_icon_and_models(gid, "gem", img, write_item_def=True)
                sheets[bucket].append((gid, img))

    # 6. 23 Materials, Tokens, Blueprints, Consumables & Quest Items
    misc_catalog = [
        ("mat_enhance_stone_t1", "material"),
        ("mat_enhance_stone_t2", "material"),
        ("mat_enhance_stone_t3", "material"),
        ("mat_reforge_stone", "material"),
        ("mat_affix_lock_seal", "material"),
        ("mat_inherit_scroll", "material"),
        ("mat_flask_upgrade_essence", "material"),
        ("token_ashen_crest", "material"),
        ("token_taixu_token", "material"),
        ("blueprint_legendary_weapon", "material"),
        ("consumable_healing_flask_west", "consumable"),
        ("consumable_healing_flask_west_empty", "consumable"),
        ("consumable_healing_flask_east", "consumable"),
        ("consumable_healing_flask_east_empty", "consumable"),
        ("consumable_return_scroll", "consumable"),
        ("consumable_hp_potion_minor", "consumable"),
        ("consumable_qi_elixir_minor", "consumable"),
        ("quest_corrupted_wolf_fang", "quest"),
        ("quest_goblin_order", "quest"),
        ("quest_bamboo_talisman_shard", "quest"),
        ("quest_sanctum_seal", "quest"),
        ("quest_rift_crystal", "quest"),
        ("quest_sword_soul_fragment", "quest"),
    ]
    for mid, sub in misc_catalog:
        img = draw_misc_item_icon_32(mid)
        _save_icon_and_models(mid, sub, img, write_item_def=True)
        sheets["consumables_mats"].append((mid, img))

    # 7. 52 Skill Icons (textures/gui/sprites/skill/)
    branches = ["paladin", "elementalist", "marksman", "blade_duelist", "spear_martial", "alchemy_spirit"]
    slots = ["basic_1", "basic_2", "basic_3", "z", "x", "c", "v", "r"]
    for br in branches:
        for sl in slots:
            sid = f"skill_{br}_{sl}"
            img = draw_skill_icon_32(br, sl)
            save_png(TEX_GUI_DIR / "skill" / f"{sid}.png", img)
            sheets["skills"].append((sid, img))
    for sl in ("dodge", "flask", "return_city", "revive"):
        sid = f"skill_common_{sl}"
        img = draw_skill_icon_32("common", sl)
        save_png(TEX_GUI_DIR / "skill" / f"{sid}.png", img)
        sheets["skills"].append((sid, img))

    # 8. 18 Class Emblem Icons (textures/gui/sprites/class/)
    for cid in CLASS_EMBLEM_SPECS:
        img = draw_class_icon_32(cid)
        save_png(TEX_GUI_DIR / "class" / f"class_{cid}.png", img)
        sheets["classes"].append((f"class_{cid}", img))

    return sheets


# =============================================================================
# PART 4: HUD / GUI Nine-Slice Sprites & Action Combat VFX / Particles / vfx/*.json
# =============================================================================

def _write_nine_slice_mcmeta(png_path: Path, width: int, height: int, border: Any, stretch_inner: bool = True) -> None:
    mcmeta = {
        "gui": {
            "scaling": {
                "type": "nine_slice",
                "width": int(width),
                "height": int(height),
                "border": border,
                "stretch_inner": bool(stretch_inner),
            }
        }
    }
    save_json(Path(str(png_path) + ".mcmeta"), mcmeta)


def _write_stretch_mcmeta(png_path: Path) -> None:
    save_json(Path(str(png_path) + ".mcmeta"), {"gui": {"scaling": {"type": "stretch"}}})


def build_all_gui_sprites() -> Dict[str, Image.Image]:
    """Generate 5 rarity frames, Star-Mist dark stone panels, buttons, HUD/Boss bars & watermarks."""
    gui_imgs: Dict[str, Image.Image] = {}

    # 1. Five-Tier Dynamic Rarity Frames (36x36, border=5, strictly transparent 26x26 center!)
    rarity_specs = {
        # tier: (outer_dark, mid_rim, bright_bevel, corner_glint, inner_halo_alpha, ornate_lvl)
        "common":    ((58, 64, 78),   (156, 166, 182), (218, 224, 234), (242, 246, 252), 28,  0),
        "uncommon":  ((18, 68, 42),   (34, 164, 88),   (92, 228, 138),  (196, 255, 214), 48,  1),
        "rare":      ((18, 52, 108),  (42, 128, 232),  (92, 198, 255),  (212, 246, 255), 62,  1),
        "epic":      ((62, 24, 102),  (148, 58, 232),  (198, 132, 255), (242, 218, 255), 78,  2),
        "legendary": ((98, 46, 12),   (228, 142, 24),  (255, 212, 74),  (255, 252, 218), 104, 3),
    }
    for tier, (c_dk, c_md, c_hi, c_gl, halo_a, ornate) in rarity_specs.items():
        sz = 36
        arr = np.zeros((sz, sz, 4), dtype=np.uint8)
        for y in range(sz):
            for x in range(sz):
                d = min(x, y, sz - 1 - x, sz - 1 - y)
                corner = min(x, sz - 1 - x) + min(y, sz - 1 - y)
                if d == 0:
                    if corner == 0 and ornate >= 1:
                        continue  # Chamfered outer pixel for refined silhouette
                    arr[y, x] = (*c_dk, 255)
                elif d == 1:
                    col = c_hi if (x <= 1 or y <= 1 or corner <= 4) else c_md
                    arr[y, x] = (*col, 255)
                elif d == 2:
                    col = c_gl if corner <= 5 else (c_md if (x == 2 or y == 2) else c_dk)
                    arr[y, x] = (*col, 255)
                elif d == 3 and corner <= 5 and ornate >= 1:
                    arr[y, x] = (*c_hi, 255)
                elif d == 3:
                    arr[y, x] = (*c_md, halo_a)
                elif d == 4 and ornate >= 2:
                    if corner <= 6:
                        arr[y, x] = (*c_gl, 230)
                    else:
                        arr[y, x] = (*c_md, max(0, halo_a - 36))
                elif d == 5 and ornate >= 3 and corner <= 7:
                    arr[y, x] = (*c_hi, 190)
        # Legendary mid-edge crown diamonds
        if ornate >= 3:
            for cx, cy in ((sz // 2, 1), (sz // 2 - 1, 1), (sz // 2, sz - 2), (sz // 2 - 1, sz - 2),
                           (1, sz // 2), (1, sz // 2 - 1), (sz - 2, sz // 2), (sz - 2, sz // 2 - 1)):
                arr[cy, cx] = (*c_gl, 255)
        img = Image.fromarray(arr, mode="RGBA")
        p = TEX_GUI_DIR / "rarity" / f"frame_{tier}.png"
        save_png(p, img)
        _write_nine_slice_mcmeta(p, sz, sz, 6, stretch_inner=True)
        gui_imgs[f"rarity/frame_{tier}"] = img

    # 2. Star-Mist Dark Stone GUI Base Panels & Widgets (#1B1E28 + #C8A86B antique gold)
    def make_panel(w: int, h: int, bg_rgb: Tuple[int,int,int], bg_a: int,
                   gold_trim: bool, corner_ornament: bool, pressed: bool = False,
                   hover_glow: bool = False) -> Image.Image:
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        for y in range(h):
            for x in range(w):
                d = min(x, y, w - 1 - x, h - 1 - y)
                corner = min(x, w - 1 - x) + min(y, h - 1 - y)
                if d == 0:
                    if corner == 0:
                        continue
                    arr[y, x] = (14, 16, 24, 255)
                elif d == 1:
                    if gold_trim:
                        if hover_glow:
                            col = (244, 214, 134) if (y == 1 or x == 1) else (196, 158, 86)
                        elif pressed:
                            col = (128, 102, 58) if (y == 1 or x == 1) else (188, 158, 98)
                        else:
                            col = (218, 186, 122) if (y == 1 or x == 1) else (154, 126, 76)
                        arr[y, x] = (*col, 255)
                    else:
                        col = (56, 63, 84) if (y == 1 or x == 1) else (32, 36, 50)
                        arr[y, x] = (*col, 255)
                elif d == 2:
                    col = (20, 23, 32) if not pressed else (12, 14, 20)
                    arr[y, x] = (*col, 255)
                elif d == 3 and gold_trim and corner_ornament and corner <= 6:
                    arr[y, x] = (200, 168, 107, 255)
                else:
                    # Subtle vertical stone gradient for depth without noise
                    grad = 1.0 + 0.08 * (1.0 - y / max(1, h - 1)) - (0.08 if pressed else 0.0)
                    if hover_glow:
                        grad += 0.14
                    r = int(max(0, min(255, bg_rgb[0] * grad)))
                    g = int(max(0, min(255, bg_rgb[1] * grad)))
                    b = int(max(0, min(255, bg_rgb[2] * grad)))
                    arr[y, x] = (r, g, b, bg_a)
        if corner_ornament:
            for cx, cy in ((3, 3), (w - 4, 3), (3, h - 4), (w - 4, h - 4)):
                arr[cy, cx] = (238, 214, 156, 255)
            for cx, cy in ((5, 3), (3, 5), (w - 6, 3), (w - 4, 5), (5, h - 4), (3, h - 6), (w - 6, h - 4), (w - 4, h - 6)):
                arr[cy, cx] = (182, 150, 92, 220)
        return Image.fromarray(arr, mode="RGBA")

    widgets = [
        ("panel_main",      make_panel(48, 48, (27, 30, 40), 252, True,  True),  8),
        ("panel_inset",     make_panel(32, 32, (19, 22, 31), 245, False, False), 5),
        ("tooltip_bg",      make_panel(32, 32, (18, 20, 30), 238, True,  False), 6),
        ("slot_bg",         make_panel(24, 24, (18, 21, 30), 255, False, False, pressed=True), 3),
        ("button_normal",   make_panel(48, 24, (34, 39, 54), 255, True,  False), 5),
        ("button_hover",    make_panel(48, 24, (46, 52, 70), 255, True,  True,  hover_glow=True), 5),
        ("button_pressed",  make_panel(48, 24, (22, 25, 35), 255, True,  False, pressed=True), 5),
        ("button_disabled", make_panel(48, 24, (26, 28, 36), 210, False, False), 5),
        ("tab_active",      make_panel(36, 22, (34, 38, 52), 255, True,  False), 5),
        ("tab_inactive",    make_panel(36, 22, (21, 24, 34), 235, False, False), 5),
    ]
    for name, img, bdr in widgets:
        p = TEX_GUI_DIR / "widget" / f"{name}.png"
        save_png(p, img)
        _write_nine_slice_mcmeta(p, img.width, img.height, bdr, stretch_inner=True)
        gui_imgs[f"widget/{name}"] = img

    # Gold ornamental divider rule (64x5)
    div = np.zeros((5, 64, 4), dtype=np.uint8)
    for x in range(2, 62):
        fade = min(1.0, min(x - 1, 62 - x) / 8.0)
        a = int(225 * fade)
        div[2, x] = (200, 168, 107, a)
        div[3, x] = (86, 68, 38, int(a * 0.7))
    for dy, dx_r in ((-2, 0), (-1, 1), (0, 2), (1, 1), (2, 0)):
        for dx in range(-dx_r, dx_r + 1):
            div[2 + dy, 32 + dx] = (242, 218, 156, 255)
    div_img = Image.fromarray(div, mode="RGBA")
    p_div = TEX_GUI_DIR / "widget" / "divider_gold.png"
    save_png(p_div, div_img)
    _write_nine_slice_mcmeta(p_div, 64, 5, {"left": 12, "right": 12, "top": 0, "bottom": 0}, stretch_inner=True)
    gui_imgs["widget/divider_gold"] = div_img

    # 3. HUD Status Bars, Class Resource Bars & Boss Stagger Bars
    def make_bar_frame(w: int, h: int, boss: bool = False) -> Image.Image:
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        for y in range(h):
            for x in range(w):
                d = min(x, y, w - 1 - x, h - 1 - y)
                if d == 0:
                    if (x in (0, w - 1)) and (y in (0, h - 1)):
                        continue
                    arr[y, x] = (14, 16, 24, 255)
                elif d == 1:
                    col = (214, 180, 114) if (y == 1 or boss) else (142, 118, 72)
                    arr[y, x] = (*col, 255)
                elif d == 2 and boss:
                    arr[y, x] = (34, 38, 52, 255)
                else:
                    arr[y, x] = (15, 17, 25, 225)
        if boss:
            # Winged gold endcap diamonds
            for ex in (4, w - 5):
                for dy in range(-2, 3):
                    arr[h // 2 + dy, ex] = (244, 218, 148, 255)
        return Image.fromarray(arr, mode="RGBA")

    def make_bar_fill(w: int, h: int, ramp: Sequence[Tuple[int,int,int]], sheen: bool = False, alpha: int = 255) -> Image.Image:
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        for y in range(h):
            # Crisp glossy top highlight + rich body + deep bottom edge
            v = y / max(1, h - 1)
            if v < 0.22:
                t = 0.92
            elif v < 0.45:
                t = 0.72
            elif v < 0.80:
                t = 0.50
            else:
                t = 0.22
            for x in range(w):
                ts = t
                if sheen and ((x + y * 2) % 12 < 3):
                    ts = min(1.0, ts + 0.18)
                col = sample_ramp(ramp, ts)
                arr[y, x] = (*col, alpha)
        return Image.fromarray(arr, mode="RGBA")

    bar_specs = [
        ("bar_frame",            make_bar_frame(64, 14, False), {"left": 5, "right": 5, "top": 3, "bottom": 3}),
        ("boss_bar_frame",       make_bar_frame(128, 20, True), {"left": 10, "right": 10, "top": 4, "bottom": 4}),
        ("boss_stagger_frame",   make_bar_frame(120, 8, False), {"left": 4, "right": 4, "top": 2, "bottom": 2}),
    ]
    for name, img, bdr in bar_specs:
        p = TEX_GUI_DIR / "hud" / f"{name}.png"
        save_png(p, img)
        _write_nine_slice_mcmeta(p, img.width, img.height, bdr, stretch_inner=True)
        gui_imgs[f"hud/{name}"] = img

    fill_specs = [
        ("bar_hp_fill",             64, 10, RAMPS["crimson"],   False, 255),
        ("bar_shield_fill",         64, 10, RAMPS["holy"],      True,  215),
        ("bar_stamina_fill",        64, 8,  RAMPS["gold"],      False, 255),
        ("bar_res_holy_power",      64, 8,  RAMPS["holy"],      True,  255),
        ("bar_res_mana",            64, 8,  RAMPS["frost"],     True,  255),
        ("bar_res_focus",           64, 8,  RAMPS["ranger"],    False, 255),
        ("bar_res_sword_intent",    64, 8,  RAMPS["cyan_jade"], True,  255),
        ("bar_res_battle_spirit",   64, 8,  RAMPS["cinnabar"],  True,  255),
        ("bar_res_qi",              64, 8,  RAMPS["celadon"],   True,  255),
        ("boss_hp_fill",           120, 12, RAMPS["crimson"],   False, 255),
        ("boss_stagger_fill",      116, 6,  RAMPS["holy"],      True,  255),
        ("boss_stagger_broken",    116, 6,  RAMPS["cyan_jade"], True,  255),
    ]
    for name, w, h, ramp, sheen, alpha in fill_specs:
        img = make_bar_fill(w, h, ramp, sheen=sheen, alpha=alpha)
        p = TEX_GUI_DIR / "hud" / f"{name}.png"
        save_png(p, img)
        _write_stretch_mcmeta(p)
        gui_imgs[f"hud/{name}"] = img

    # Skill Action Bar Frames (Active Z/X/C/V, Ornate Ultimate R, Dodge Alt, Flask G)
    slot_frames = [
        ("skill_slot_frame",     make_panel(36, 36, (20, 23, 32), 235, True, False), 5),
        ("skill_slot_ult_frame", make_panel(44, 44, (24, 24, 36), 245, True, True, hover_glow=True), 7),
        ("dodge_slot_frame",     make_panel(28, 28, (18, 22, 32), 230, True, False), 4),
        ("flask_slot_frame",     make_panel(32, 32, (22, 20, 30), 235, True, True),  5),
    ]
    for name, img, bdr in slot_frames:
        p = TEX_GUI_DIR / "hud" / f"{name}.png"
        save_png(p, img)
        _write_nine_slice_mcmeta(p, img.width, img.height, bdr, stretch_inner=True)
        gui_imgs[f"hud/{name}"] = img

    # 4. 10-Slot Equipment Watermarks (24x24 subtle dark-slate icons inside empty RPG slots)
    wm_ramp = [(54, 62, 82), (66, 76, 98), (78, 90, 114), (92, 106, 134), (108, 124, 154)]
    for wm in ("weapon", "offhand", "helmet", "chestplate", "leggings", "boots", "necklace", "ring", "relic"):
        c = PixelCanvas(24, 24)
        if wm == "weapon":
            c.line(5, 19, 19, 5, wm_ramp[3], thickness=2.2)
            c.line(7, 13, 11, 17, wm_ramp[4], thickness=1.8)
        elif wm == "offhand":
            c.fill_polygon([(6, 5), (12, 4), (18, 5), (17, 14), (12, 20), (7, 14)], wm_ramp)
        elif wm == "helmet":
            c.fill_polygon([(6, 8), (12, 4), (18, 8), (18, 18), (6, 18)], wm_ramp)
            c.rect(8, 12, 15, 13, (22, 25, 34))
        elif wm == "chestplate":
            c.fill_polygon([(4, 6), (9, 5), (12, 7), (15, 5), (20, 6), (20, 12), (17, 13), (17, 20), (7, 20), (7, 13), (4, 12)], wm_ramp)
        elif wm == "leggings":
            c.fill_polygon([(6, 4), (18, 4), (18, 20), (13, 20), (12, 11), (11, 20), (6, 20)], wm_ramp)
        elif wm == "boots":
            c.fill_polygon([(4, 7), (10, 7), (10, 19), (3, 19)], wm_ramp)
            c.fill_polygon([(14, 7), (20, 7), (21, 19), (14, 19)], wm_ramp)
        elif wm == "necklace":
            c.fill_sdf(lambda x, y: abs(math.hypot(x - 12, y - 9) - 5.5) - 1.0, wm_ramp)
            c.fill_sdf(lambda x, y: abs(x - 12) + abs(y - 16.5) - 3.0, wm_ramp)
        elif wm == "ring":
            c.fill_sdf(lambda x, y: abs(math.hypot(x - 12, y - 13) - 5.2) - 1.6, wm_ramp)
            c.fill_sdf(lambda x, y: abs(x - 12) + abs(y - 7.5) - 2.2, wm_ramp)
        else:  # relic
            c.fill_sdf(lambda x, y: abs(x - 12) + abs(y - 12) - 6.8, wm_ramp)
            c.fill_sdf(lambda x, y: math.hypot(x - 12, y - 12) - 2.6, [(34, 38, 52)] * 5)
        # Apply subtle watermark alpha (~55%)
        c.arr[..., 3] = (c.arr[..., 3].astype(np.float32) * 0.55).astype(np.uint8)
        img = c.to_image()
        save_png(TEX_GUI_DIR / "slot" / f"watermark_{wm}.png", img)
        gui_imgs[f"slot/watermark_{wm}"] = img

    return gui_imgs


# =============================================================================
# 4.2 Ground Telegraph Textures (128x128 Grayscale-White Tintable Alpha!)
# =============================================================================

def _make_telegraph_canvas(size: int = 128) -> np.ndarray:
    """Float alpha accumulator [0..1] for crisp anti-aliased grayscale-white tintable telegraphs."""
    return np.zeros((size, size), dtype=np.float32)


def _alpha_to_white_rgba(alpha: np.ndarray, brightness: Optional[np.ndarray] = None) -> Image.Image:
    h, w = alpha.shape
    a = np.clip(alpha, 0.0, 1.0)
    v = np.ones((h, w), dtype=np.float32) if brightness is None else np.clip(brightness, 0.0, 1.0)
    rgba = np.zeros((h, w, 4), dtype=np.uint8)
    g = np.round(v * 255.0).astype(np.uint8)
    rgba[..., 0] = g
    rgba[..., 1] = g
    rgba[..., 2] = g
    rgba[..., 3] = np.round(a * 255.0).astype(np.uint8)
    return Image.fromarray(rgba, mode="RGBA")


def _draw_aa_segment(buf: np.ndarray, x0: float, y0: float, x1: float, y1: float, half_w: float, val: float = 1.0) -> None:
    h, w = buf.shape
    pad = int(math.ceil(half_w + 2.0))
    ix0 = max(0, int(math.floor(min(x0, x1))) - pad)
    ix1 = min(w - 1, int(math.ceil(max(x0, x1))) + pad)
    iy0 = max(0, int(math.floor(min(y0, y1))) - pad)
    iy1 = min(h - 1, int(math.ceil(max(y0, y1))) + pad)
    if ix1 < ix0 or iy1 < iy0:
        return
    gx = np.arange(ix0, ix1 + 1, dtype=np.float32) + 0.5
    gy = np.arange(iy0, iy1 + 1, dtype=np.float32) + 0.5
    px, py = np.meshgrid(gx, gy)
    abx, aby = x1 - x0, y1 - y0
    ab2 = abx * abx + aby * aby
    if ab2 < 1e-6:
        d = np.hypot(px - x0, py - y0)
    else:
        t = np.clip(((px - x0) * abx + (py - y0) * aby) / ab2, 0.0, 1.0)
        d = np.hypot(px - (x0 + abx * t), py - (y0 + aby * t))
    cov = np.clip(1.0 - (d - half_w) / 1.15, 0.0, 1.0) * val
    buf[iy0:iy1 + 1, ix0:ix1 + 1] = np.maximum(buf[iy0:iy1 + 1, ix0:ix1 + 1], cov)


def build_all_vfx_textures() -> Dict[str, Image.Image]:
    """Generate 13 Telegraphs (128x128), 7 Slash Arcs (256x64), and 6 Beam/Shield/Ring utilities."""
    vfx_imgs: Dict[str, Image.Image] = {}
    S = 128
    yy, xx = np.mgrid[0:S, 0:S].astype(np.float32) + 0.5
    cx, cy = S * 0.5, S * 0.5
    dx, dy = xx - cx, yy - cy
    rr = np.hypot(dx, dy)
    ang = np.arctan2(dy, dx)  # -pi..pi

    # --- A. Western Gothic / Rune Ground Telegraphs (128x128) ---
    # 1. Western Circle: concentric sharp rings + Gothic hexagram + 12 rune ticks + toothed rim
    a = _make_telegraph_canvas(S)
    a = np.maximum(a, np.clip(1.0 - np.abs(rr - 59.0) / 2.2, 0, 1) * 0.98)
    a = np.maximum(a, np.clip(1.0 - np.abs(rr - 51.5) / 1.4, 0, 1) * 0.85)
    a = np.maximum(a, np.clip(1.0 - np.abs(rr - 32.0) / 1.3, 0, 1) * 0.65)
    # Gothic pointed teeth around outer ring (24 spikes)
    teeth = 59.0 + 3.2 * np.maximum(0.0, np.cos(ang * 24.0))
    a = np.maximum(a, np.clip(1.0 - np.abs(rr - teeth) / 1.4, 0, 1) * 0.85)
    # Subtle soft radial fill
    a = np.maximum(a, np.where(rr < 59.0, 0.14 * (rr / 59.0) ** 1.5, 0.0))
    # Hexagram (two crisp equilateral triangles inscribed at r=51.5)
    for rot_off in (0.0, math.pi / 3.0):
        pts = [(cx + 51.0 * math.cos(rot_off + k * 2 * math.pi / 3),
                cy + 51.0 * math.sin(rot_off + k * 2 * math.pi / 3)) for k in range(3)]
        for k in range(3):
            _draw_aa_segment(a, pts[k][0], pts[k][1], pts[(k + 1) % 3][0], pts[(k + 1) % 3][1], 1.15, 0.88)
    # 12 outer rune tick marks between r=52 and r=58.5
    for k in range(12):
        th = k * math.pi / 6.0
        _draw_aa_segment(a, cx + 52.5 * math.cos(th), cy + 52.5 * math.sin(th),
                         cx + 58.2 * math.cos(th), cy + 58.2 * math.sin(th), 0.9, 0.9)
    vfx_imgs["telegraph/telegraph_west_circle"] = _alpha_to_white_rgba(a)

    # 2. Western Circle Expanding Fill (smooth pulsing progress wave)
    af = np.where(rr <= 61.0, (0.28 + 0.68 * (rr / 61.0) ** 2.4) * np.clip((61.0 - rr) / 2.2, 0, 1), 0.0)
    af = np.maximum(af, np.clip(1.0 - np.abs(rr - 59.5) / 2.2, 0, 1) * 0.95)
    vfx_imgs["telegraph/telegraph_west_circle_fill"] = _alpha_to_white_rgba(af)

    # 3. Western Cone (90-deg Gothic sector originating from bottom-center (64, 120) pointing up -Y)
    ac = _make_telegraph_canvas(S)
    cdx, cdy = xx - 64.0, 120.0 - yy
    cr = np.hypot(cdx, cdy)
    cang = np.abs(np.arctan2(cdx, cdy))  # 0 straight up, pi/4 = 45 deg
    in_cone = (cang <= math.radians(45.0)) & (cr <= 112.0) & (cr >= 6.0)
    ac = np.where(in_cone, 0.16 + 0.20 * (cr / 112.0), 0.0)
    # Outer toothed arc + inner rib arc
    ac = np.maximum(ac, np.where(cang <= math.radians(45.5), np.clip(1.0 - np.abs(cr - 110.5) / 2.2, 0, 1) * 0.98, 0.0))
    ac = np.maximum(ac, np.where(cang <= math.radians(45.0), np.clip(1.0 - np.abs(cr - 74.0) / 1.3, 0, 1) * 0.65, 0.0))
    # Side edges & Gothic center spear line
    for deg in (-45.0, 0.0, 45.0):
        rad = math.radians(deg)
        _draw_aa_segment(ac, 64.0, 120.0, 64.0 + 111.0 * math.sin(rad), 120.0 - 111.0 * math.cos(rad),
                         1.5 if abs(deg) > 1 else 0.9, 0.95 if abs(deg) > 1 else 0.6)
    vfx_imgs["telegraph/telegraph_west_cone"] = _alpha_to_white_rgba(ac)

    # 4. Western Line Corridor (vertical rectangular charge lane with Gothic chevron arrows)
    al = _make_telegraph_canvas(S)
    in_lane = (xx >= 14) & (xx <= 114) & (yy >= 4) & (yy <= 124)
    al = np.where(in_lane, 0.18, 0.0)
    for rx in (15.0, 21.0, 107.0, 113.0):
        _draw_aa_segment(al, rx, 5.0, rx, 123.0, 1.6 if rx in (15.0, 113.0) else 0.9, 0.95 if rx in (15.0, 113.0) else 0.65)
    _draw_aa_segment(al, 15.0, 6.0, 113.0, 6.0, 1.8, 0.95)
    _draw_aa_segment(al, 15.0, 122.0, 113.0, 122.0, 1.4, 0.85)
    # 3 sharp directional chevrons pointing UP (-Y)
    for cy_ch in (32.0, 64.0, 96.0):
        _draw_aa_segment(al, 32.0, cy_ch + 16.0, 64.0, cy_ch - 10.0, 1.7, 0.90)
        _draw_aa_segment(al, 96.0, cy_ch + 16.0, 64.0, cy_ch - 10.0, 1.7, 0.90)
    vfx_imgs["telegraph/telegraph_west_line"] = _alpha_to_white_rgba(al)

    # 5. Western Ring (donut hazard zone with safe center!)
    ar = _make_telegraph_canvas(S)
    in_donut = (rr >= 31.0) & (rr <= 60.0)
    ar = np.where(in_donut, 0.24, 0.0)
    ar = np.maximum(ar, np.clip(1.0 - np.abs(rr - 60.0) / 2.0, 0, 1) * 0.98)
    ar = np.maximum(ar, np.clip(1.0 - np.abs(rr - 31.0) / 2.0, 0, 1) * 0.98)
    for k in range(16):
        th = k * math.pi / 8.0
        _draw_aa_segment(ar, cx + 33.0 * math.cos(th), cy + 33.0 * math.sin(th),
                         cx + 58.0 * math.cos(th), cy + 58.0 * math.sin(th), 0.85, 0.60)
    vfx_imgs["telegraph/telegraph_west_ring"] = _alpha_to_white_rgba(ar)

    # 6. Western Tracking Crosshair Reticle
    at = _make_telegraph_canvas(S)
    at = np.maximum(at, np.clip(1.0 - np.abs(rr - 54.0) / 2.2, 0, 1) * 0.95)
    at = np.maximum(at, np.clip(1.0 - np.abs(rr - 24.0) / 1.4, 0, 1) * 0.82)
    at = np.maximum(at, np.where(rr <= 54.0, 0.14, 0.0))
    for k in range(4):
        th = k * math.pi / 2.0
        _draw_aa_segment(at, cx + 16.0 * math.cos(th), cy + 16.0 * math.sin(th),
                         cx + 61.0 * math.cos(th), cy + 61.0 * math.sin(th), 1.6, 0.98)
    # Center diamond target
    for k in range(4):
        th0, th1 = k * math.pi / 2.0, (k + 1) * math.pi / 2.0
        _draw_aa_segment(at, cx + 12 * math.cos(th0), cy + 12 * math.sin(th0),
                         cx + 12 * math.cos(th1), cy + 12 * math.sin(th1), 1.2, 0.95)
    vfx_imgs["telegraph/telegraph_west_track"] = _alpha_to_white_rgba(at)

    # --- B. Eastern Bagua / Cloud-Thunder Array Telegraphs (128x128) ---
    # Authentic 8 Bagua trigram encodings (3 bars: 1=Yang solid, 0=Yin broken)
    BAGUA_BITS = [(1,1,1), (0,1,1), (1,0,1), (0,0,1), (1,1,0), (0,1,0), (1,0,0), (0,0,0)]

    def draw_bagua_trigrams(buf: np.ndarray, r_inner: float = 38.0, r_step: float = 4.2, bar_half_len: float = 7.5) -> None:
        for idx, bits in enumerate(BAGUA_BITS):
            th = idx * (math.pi / 4.0) - math.pi / 2.0
            rx_v, ry_v = math.cos(th), math.sin(th)
            tx_v, ty_v = -ry_v, rx_v  # tangent
            for b_i, bit in enumerate(bits):
                r_bar = r_inner + b_i * r_step
                bx, by = cx + rx_v * r_bar, cy + ry_v * r_bar
                if bit == 1:
                    _draw_aa_segment(buf, bx - tx_v * bar_half_len, by - ty_v * bar_half_len,
                                     bx + tx_v * bar_half_len, by + ty_v * bar_half_len, 1.15, 0.95)
                else:
                    _draw_aa_segment(buf, bx - tx_v * bar_half_len, by - ty_v * bar_half_len,
                                     bx - tx_v * 2.0, by - ty_v * 2.0, 1.15, 0.95)
                    _draw_aa_segment(buf, bx + tx_v * 2.0, by + ty_v * 2.0,
                                     bx + tx_v * bar_half_len, by + ty_v * bar_half_len, 1.15, 0.95)

    # 7. Eastern Bagua Circle (Octagon + 8 authentic trigrams + 8 lotus outer petals + Taiji center!)
    ae = _make_telegraph_canvas(S)
    # Lotus outer wave perimeter
    lotus_r = 56.5 + 3.8 * np.abs(np.cos(ang * 4.0))
    ae = np.maximum(ae, np.clip(1.0 - np.abs(rr - lotus_r) / 1.9, 0, 1) * 0.96)
    ae = np.maximum(ae, np.clip(1.0 - np.abs(rr - 53.0) / 1.5, 0, 1) * 0.85)
    ae = np.maximum(ae, np.clip(1.0 - np.abs(rr - 32.5) / 1.4, 0, 1) * 0.82)
    ae = np.maximum(ae, np.clip(1.0 - np.abs(rr - 18.0) / 1.4, 0, 1) * 0.85)
    ae = np.maximum(ae, np.where(rr <= 57.0, 0.14 * (rr / 57.0), 0.0))
    # Octagon frame framing the Bagua trigrams
    for k in range(8):
        t0 = k * math.pi / 4.0 + math.pi / 8.0
        t1 = (k + 1) * math.pi / 4.0 + math.pi / 8.0
        _draw_aa_segment(ae, cx + 52.0 * math.cos(t0), cy + 52.0 * math.sin(t0),
                         cx + 52.0 * math.cos(t1), cy + 52.0 * math.sin(t1), 1.1, 0.78)
    draw_bagua_trigrams(ae, r_inner=37.0, r_step=4.4, bar_half_len=7.2)
    # Taiji S-curve & twin dots inside r=18
    for i in range(32):
        t = i / 31.0
        # Upper semicircle around (64, 55), lower around (64, 73)
        a0 = math.pi * t - math.pi / 2.0
        a1 = math.pi * (i + 1) / 31.0 - math.pi / 2.0
        if i < 31:
            _draw_aa_segment(ae, cx + 9.0 * math.cos(a0), cy - 9.0 + 9.0 * math.sin(a0),
                             cx + 9.0 * math.cos(a1), cy - 9.0 + 9.0 * math.sin(a1), 1.1, 0.90)
            _draw_aa_segment(ae, cx - 9.0 * math.cos(a0), cy + 9.0 + 9.0 * math.sin(a0),
                             cx - 9.0 * math.cos(a1), cy + 9.0 + 9.0 * math.sin(a1), 1.1, 0.90)
    ae = np.maximum(ae, np.clip(1.0 - np.hypot(xx - cx, yy - (cy - 9.0)) / 3.0, 0, 1) * 0.95)
    ae = np.maximum(ae, np.clip(1.0 - np.hypot(xx - cx, yy - (cy + 9.0)) / 3.0, 0, 1) * 0.95)
    vfx_imgs["telegraph/telegraph_east_circle"] = _alpha_to_white_rgba(ae)

    # 8. Eastern Circle Expanding Fill (lotus ripple wave)
    aef = np.where(rr <= 60.0, (0.24 + 0.62 * (rr / 60.0) ** 2.0 + 0.14 * np.cos(ang * 8.0) * (rr / 60.0)) * np.clip((60.0 - rr) / 2.5, 0, 1), 0.0)
    vfx_imgs["telegraph/telegraph_east_circle_fill"] = _alpha_to_white_rgba(aef)

    # 9. Eastern Folding-Fan / Sword-Wave Cone
    aec = _make_telegraph_canvas(S)
    in_efan = (cang <= math.radians(48.0)) & (cr <= 112.0) & (cr >= 10.0)
    aec = np.where(in_efan, 0.15 + 0.18 * (cr / 112.0), 0.0)
    # Lotus-scalloped outer rim
    efan_r = 108.0 + 3.2 * np.abs(np.cos(cang * 6.0))
    aec = np.maximum(aec, np.where(cang <= math.radians(48.5), np.clip(1.0 - np.abs(cr - efan_r) / 2.0, 0, 1) * 0.96, 0.0))
    aec = np.maximum(aec, np.where(cang <= math.radians(48.0), np.clip(1.0 - np.abs(cr - 96.0) / 1.3, 0, 1) * 0.72, 0.0))
    for deg in (-48.0, -24.0, 0.0, 24.0, 48.0):
        rad = math.radians(deg)
        _draw_aa_segment(aec, 64.0, 120.0, 64.0 + 109.0 * math.sin(rad), 120.0 - 109.0 * math.cos(rad),
                         1.5 if abs(deg) > 40 else 0.85, 0.95 if abs(deg) > 40 else 0.55)
    vfx_imgs["telegraph/telegraph_east_cone"] = _alpha_to_white_rgba(aec)

    # 10. Eastern Sword-Qi / Talisman Line Corridor (cloud-scroll rails & lotus lance tips)
    ael = _make_telegraph_canvas(S)
    ael = np.where((xx >= 18) & (xx <= 110) & (yy >= 4) & (yy <= 124), 0.16, 0.0)
    # Flowing sinusoidal cloud-thunder rails
    wave_l = 20.0 + 3.2 * np.sin(yy * 0.22)
    wave_r = 108.0 - 3.2 * np.sin(yy * 0.22)
    ael = np.maximum(ael, np.clip(1.0 - np.abs(xx - wave_l) / 1.8, 0, 1) * 0.95)
    ael = np.maximum(ael, np.clip(1.0 - np.abs(xx - wave_r) / 1.8, 0, 1) * 0.95)
    _draw_aa_segment(ael, 64.0, 8.0, 64.0, 120.0, 1.0, 0.55)
    for cy_ch in (28.0, 62.0, 96.0):
        _draw_aa_segment(ael, 38.0, cy_ch + 14.0, 64.0, cy_ch - 14.0, 1.4, 0.92)
        _draw_aa_segment(ael, 90.0, cy_ch + 14.0, 64.0, cy_ch - 14.0, 1.4, 0.92)
    vfx_imgs["telegraph/telegraph_east_line"] = _alpha_to_white_rgba(ael)

    # 11. Eastern Bagua Annular Ring (safe inner eye + Bagua trigrams in hazard donut!)
    aer = _make_telegraph_canvas(S)
    aer = np.where((rr >= 31.0) & (rr <= 59.0), 0.22, 0.0)
    aer = np.maximum(aer, np.clip(1.0 - np.abs(rr - lotus_r) / 1.9, 0, 1) * 0.96)
    aer = np.maximum(aer, np.clip(1.0 - np.abs(rr - 31.0) / 1.9, 0, 1) * 0.96)
    draw_bagua_trigrams(aer, r_inner=38.0, r_step=4.5, bar_half_len=7.0)
    vfx_imgs["telegraph/telegraph_east_ring"] = _alpha_to_white_rgba(aer)

    # 12. Eastern Talisman Lock-On Tracking Seal
    aet = _make_telegraph_canvas(S)
    aet = np.maximum(aet, np.clip(1.0 - np.abs(rr - 53.0) / 1.8, 0, 1) * 0.95)
    aet = np.maximum(aet, np.clip(1.0 - np.abs(rr - 26.0) / 1.3, 0, 1) * 0.78)
    aet = np.maximum(aet, np.where(rr <= 53.0, 0.14, 0.0))
    draw_bagua_trigrams(aet, r_inner=35.0, r_step=4.0, bar_half_len=5.2)
    for k in range(4):
        th = k * math.pi / 2.0 + math.pi / 4.0
        _draw_aa_segment(aet, cx + 10.0 * math.cos(th), cy + 10.0 * math.sin(th),
                         cx + 26.0 * math.cos(th), cy + 26.0 * math.sin(th), 1.4, 0.92)
    vfx_imgs["telegraph/telegraph_east_track"] = _alpha_to_white_rgba(aet)

    # 13. Fusion Boss 2 Rift Split Telegraph (Left Gothic toothed vs Right Bagua cloud + central jagged rift!)
    afus = np.where(xx < cx + 3.5 * np.sin(yy * 0.18), a, ae)
    rift_x = cx + 3.5 * np.sin(yy * 0.18)
    afus = np.maximum(afus, np.where(rr <= 60.0, np.clip(1.0 - np.abs(xx - rift_x) / 2.2, 0, 1), 0.0))
    vfx_imgs["telegraph/telegraph_fusion_rift"] = _alpha_to_white_rgba(afus)

    # --- C. Slash Arc Ribbons (256x64 — Dual-Layer Anti-Washout Backing + Bright Core!) ---
    SW, SH = 256, 64
    syy, sxx = np.mgrid[0:SH, 0:SW].astype(np.float32)
    u = sxx / (SW - 1.0)  # 0 (tail) -> 1 (leading tip)
    v = syy / (SH - 1.0)  # 0 (outer edge) -> 1 (inner trailing fade)

    def make_slash(style: str, dark_rgb, mid_rgb, bright_rgb, core_rgb) -> Image.Image:
        rgba = np.zeros((SH, SW, 4), dtype=np.uint8)
        # Taper envelope along arc u (clamped strictly >= 0 to guarantee zero NaN!)
        sin_u = np.maximum(0.0, np.sin(np.clip(u, 0.0, 1.0) * math.pi))
        env_u = (sin_u ** 0.72) * (0.25 + 0.75 * np.clip(u * 1.6, 0.0, 1.0))
        if style == "west":
            # Aggressive jagged flame/holy teeth on trailing edge, clean margin from top v=0.14
            jag = 0.11 * np.sin(u * 38.0) + 0.06 * np.cos(u * 74.0)
            outer_v = 0.14 + 0.12 * (1.0 - env_u)
            width = np.clip(0.62 * env_u + jag * env_u, 0.03, 0.78)
            dv = (v - outer_v) / np.maximum(0.02, width)
            mask = (v >= outer_v - 0.04) & (dv <= 1.0)
            base_fade = np.clip(1.0 - np.maximum(0.0, dv), 0.0, 1.0)
            top_soft = np.clip((v - (outer_v - 0.04)) / 0.05, 0.0, 1.0)
            alpha = np.where(mask, (base_fade ** 0.65) * top_soft * env_u, 0.0)
            core_t = np.exp(-((dv - 0.18) / 0.10) ** 2) * env_u
            bright_t = np.exp(-((dv - 0.28) / 0.22) ** 2) * env_u
            dark_rim = np.where((dv < 0.09) | (dv > 0.56), 1.0, 0.0)
        else:
            # Eastern calligraphic sumi-e crescent: slender, black-ink outer brush + luminous jade core!
            brush = 0.035 * np.sin(u * 22.0)
            outer_v = 0.18 + 0.18 * (1.0 - env_u) + brush * (1.0 - u)
            width = np.clip(0.44 * env_u, 0.03, 0.56)
            dv = (v - outer_v) / np.maximum(0.02, width)
            mask = (v >= outer_v - 0.05) & (dv <= 1.0)
            base_fade = np.clip(1.0 - np.maximum(0.0, dv), 0.0, 1.0)
            top_soft = np.clip((v - (outer_v - 0.05)) / 0.05, 0.0, 1.0)
            alpha = np.where(mask, (base_fade ** 0.78) * top_soft * (0.20 + 0.80 * env_u), 0.0)
            core_t = np.exp(-((dv - 0.24) / 0.08) ** 2) * env_u
            bright_t = np.exp(-((dv - 0.32) / 0.18) ** 2) * env_u
            dark_rim = np.where((dv < 0.16) | (dv > 0.62), 1.0, 0.0)
            # Trailing calligraphy ink droplets near tail
            for du, dv0, rad in ((0.12, 0.66, 0.042), (0.19, 0.74, 0.032), (0.26, 0.68, 0.036), (0.34, 0.78, 0.028)):
                d_drop = np.hypot((u - du) * 3.8, (v - dv0))
                drop_a = np.clip(1.0 - d_drop / rad, 0.0, 1.0) * 0.90
                alpha = np.maximum(alpha, drop_a)
                dark_rim = np.where(drop_a > 0.2, 1.0, dark_rim)

        for ch in range(3):
            col = (
                mid_rgb[ch] * (1.0 - dark_rim * 0.75) + dark_rgb[ch] * (dark_rim * 0.75)
            )
            col = col * (1.0 - bright_t) + bright_rgb[ch] * bright_t
            col = col * (1.0 - core_t) + core_rgb[ch] * core_t
            rgba[..., ch] = np.clip(np.round(col), 0, 255).astype(np.uint8)
        rgba[..., 3] = np.clip(np.round(alpha * 255.0), 0, 255).astype(np.uint8)
        return Image.fromarray(rgba, mode="RGBA")

    vfx_imgs["slash/slash_west_ember"]      = make_slash("west", (42, 13, 48),  (184, 40, 15), (255, 118, 26), (255, 244, 186))
    vfx_imgs["slash/slash_west_holy"]       = make_slash("west", (74, 48, 16),  (196, 148, 52),(244, 213, 132),(255, 253, 232))
    vfx_imgs["slash/slash_west_frost"]      = make_slash("west", (16, 36, 76),  (38, 128, 218),(118, 210, 255),(238, 252, 255))
    vfx_imgs["slash/slash_west_steel"]      = make_slash("west", (26, 32, 46),  (108, 124, 152),(194, 210, 232),(246, 250, 255))
    vfx_imgs["slash/slash_east_ink_jade"]   = make_slash("east", (14, 20, 30),  (18, 128, 124),(68, 224, 230), (234, 255, 255))
    vfx_imgs["slash/slash_east_bloodfire"]  = make_slash("east", (24, 12, 18),  (178, 32, 28), (248, 124, 36), (255, 236, 164))
    vfx_imgs["slash/slash_east_elixir"]     = make_slash("east", (12, 42, 34),  (28, 156, 108),(106, 232, 184),(232, 255, 242))

    # --- D. Beam, Trail, Shield & Stagger Ring Utilities ---
    # 1. Loot beam (32x128 vertical soft radiant column with rising starlight streaks)
    byy, bxx = np.mgrid[0:128, 0:32].astype(np.float32)
    bx_n = np.abs(bxx - 15.5) / 15.5
    core_b = np.exp(-(bx_n / 0.38) ** 2) * (0.72 + 0.28 * np.sin(byy * 0.14 + bx_n * 3.0))
    vfx_imgs["beam/loot_beam"] = _alpha_to_white_rgba(core_b)

    # 2. Holy Judgment Pillar (64x128)
    hyy, hxx = np.mgrid[0:128, 0:64].astype(np.float32)
    hx_n = np.abs(hxx - 31.5) / 31.5
    hb = np.exp(-(hx_n / 0.45) ** 2) * 0.85 + np.exp(-((hx_n - 0.65) / 0.08) ** 2) * 0.65
    vfx_imgs["beam/holy_beam"] = _alpha_to_white_rgba(hb)

    # 3. Sword-Qi / Arrow Ribbon Trail (128x32)
    tyy, txx = np.mgrid[0:32, 0:128].astype(np.float32)
    tu = txx / 127.0
    tv = np.abs(tyy - 15.5) / 15.5
    trail_a = (tu ** 0.7) * np.exp(-(tv / (0.28 + 0.32 * tu)) ** 2)
    vfx_imgs["beam/sword_qi_trail"] = _alpha_to_white_rgba(trail_a)

    # 4. Super-Armor Golden Energy Swirl (64x64 tileable diagonal wave for RenderTypes.energySwirl)
    eyy, exx = np.mgrid[0:64, 0:64].astype(np.float32)
    swirl = (0.5 + 0.5 * np.sin((exx + eyy) * (2.0 * math.pi / 16.0))) ** 3.0
    sw_rgba = np.zeros((64, 64, 4), dtype=np.uint8)
    for ch, col in enumerate((255, 214, 96)):
        sw_rgba[..., ch] = col
    sw_rgba[..., 3] = np.clip(np.round(swirl * 220.0), 0, 255).astype(np.uint8)
    vfx_imgs["shield/energy_swirl_gold"] = Image.fromarray(sw_rgba, mode="RGBA")

    # 5. Shield Hex Barrier (64x64 tileable subtle hex lattice for UV sphere shields)
    hx_a = np.zeros((64, 64), dtype=np.float32)
    for y in range(64):
        for x in range(64):
            # Tileable diamond-hex energy weave
            d1 = abs(((x + y) % 16) - 8)
            d2 = abs(((x - y) % 16) - 8)
            edge = min(d1, d2)
            hx_a[y, x] = 0.85 if edge <= 0.8 else 0.14
    vfx_imgs["shield/barrier_hex"] = _alpha_to_white_rgba(hx_a)

    # 6. Stagger Break Shockwave Ring (128x128)
    sr = np.clip(1.0 - np.abs(rr - 48.0) / 7.5, 0.0, 1.0) ** 1.4
    sr = np.maximum(sr, np.clip(1.0 - np.abs(rr - 53.0) / 2.2, 0.0, 1.0) * 0.98)
    vfx_imgs["shield/stagger_ring"] = _alpha_to_white_rgba(sr)

    for rel, img in vfx_imgs.items():
        save_png(TEX_VFX_DIR / f"{rel}.png", img)

    return vfx_imgs


# =============================================================================
# 4.3 11 x 8-Frame Animated Particle Sequences (particles/*.json + textures/particle/)
# =============================================================================

PARTICLE_IDS = [
    ("rpg_vfx",             16),
    ("black_flame_spark",   16),
    ("holy_starburst",      32),
    ("frost_shard",         16),
    ("lightning_arc",       32),
    ("ink_sword_drop",      16),
    ("azure_lotus_petal",   32),
    ("pillfire_mist",       32),
    ("blood_spear_spark",   16),
    ("perfect_dodge_flash", 32),
    ("talisman_seal",       32),
]


def draw_particle_frame(pid: str, size: int, frame_idx: int, n_frames: int = 8) -> Image.Image:
    t = frame_idx / float(n_frames - 1)  # 0.0 .. 1.0 lifecycle
    fade = math.sin(min(1.0, t * 1.15) * math.pi) if t > 0.15 else (0.55 + 0.45 * (t / 0.15))
    fade = max(0.18, min(1.0, fade * (1.0 - 0.55 * (t ** 2.2))))
    cx = cy = size * 0.5
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32) + 0.5
    dx, dy = xx - cx, yy - cy
    rr = np.hypot(dx, dy)
    ang = np.arctan2(dy, dx)
    rgba = np.zeros((size, size, 4), dtype=np.uint8)

    if pid == "rpg_vfx":
        rad = size * (0.28 + 0.14 * math.sin(t * math.pi))
        d = (np.abs(dx) + np.abs(dy)) / max(1.0, rad)
        a = np.clip(1.0 - d, 0.0, 1.0) * fade
        rgba[..., :3] = 255
        rgba[..., 3] = np.clip(np.round(a * 255), 0, 255).astype(np.uint8)

    elif pid == "black_flame_spark":
        # Rising black-flame ember: violet rim -> crimson -> orange -> white core, shrinking into ash
        wob = 1.4 * math.sin(t * math.pi * 2.0)
        scale = 1.0 - 0.52 * t
        d = np.hypot((dx - wob) * 1.25, (dy + 1.5 * t) * 0.85) / (5.8 * scale)
        a = np.clip(1.0 - d ** 1.3, 0.0, 1.0) * (1.0 - 0.45 * t)
        ramp = RAMPS["ember"]
        for y in range(size):
            for x in range(size):
                if a[y, x] > 0.06:
                    col = sample_ramp(ramp, max(0.0, min(1.0, 1.0 - d[y, x] * 1.05)))
                    rgba[y, x] = (*col, int(a[y, x] * 255))

    elif pid == "holy_starburst":
        # Expanding 4-point + 8-point radiant sanctuary gold starburst!
        rot = t * 0.35
        scale = 0.45 + 0.65 * math.sin(min(1.0, t * 1.15) * math.pi * 0.5)
        cosr, sinr = math.cos(rot), math.sin(rot)
        rx = dx * cosr - dy * sinr
        ry = dx * sinr + dy * cosr
        star4 = np.exp(-np.abs(rx) / (1.8 * scale)) * np.exp(-np.abs(ry) / (13.0 * scale)) + \
                np.exp(-np.abs(ry) / (1.8 * scale)) * np.exp(-np.abs(rx) / (13.0 * scale))
        core = np.exp(-rr / (4.5 * scale))
        ring = np.exp(-((rr - 10.5 * t - 3.0) / 1.4) ** 2) * 0.55
        inten = np.clip(star4 + core + ring, 0.0, 1.0) * fade
        for y in range(size):
            for x in range(size):
                if inten[y, x] > 0.05:
                    col = sample_ramp(RAMPS["holy"], min(1.0, inten[y, x] * 1.15))
                    rgba[y, x] = (*col, int(min(1.0, inten[y, x] * 1.2) * 255))

    elif pid == "frost_shard":
        # Rotating crisp crystalline diamond ice shard shattering at final frames
        rot = t * math.pi * 0.85
        cosr, sinr = math.cos(rot), math.sin(rot)
        rx = dx * cosr - dy * sinr
        ry = dx * sinr + dy * cosr
        scale = 1.0 - 0.35 * max(0.0, t - 0.5)
        d = (np.abs(rx) / (3.4 * scale) + np.abs(ry) / (6.4 * scale))
        a = np.where(d <= 1.0, np.clip((1.0 - d) * 1.8, 0.0, 1.0) * fade, 0.0)
        for y in range(size):
            for x in range(size):
                if a[y, x] > 0.08:
                    col = sample_ramp(RAMPS["frost"], min(1.0, 0.35 + (1.0 - d[y, x]) * 0.75))
                    rgba[y, x] = (*col, int(a[y, x] * 255))

    elif pid == "lightning_arc":
        # Crackling jagged forked electric bolt changing silhouette every frame!
        buf = np.zeros((size, size), dtype=np.float32)
        pts = [(4.0, 16.0)]
        for k in range(1, 6):
            px = 4.0 + k * 4.8
            py = 16.0 + math.sin(frame_idx * 2.3 + k * 1.9) * 7.5
            pts.append((px, py))
        pts.append((28.0, 16.0 + math.cos(frame_idx * 1.7) * 4.0))
        for k in range(len(pts) - 1):
            _draw_aa_segment(buf, pts[k][0], pts[k][1], pts[k + 1][0], pts[k + 1][1], 1.15, 1.0)
        # Side fork branch
        mid = pts[2]
        _draw_aa_segment(buf, mid[0], mid[1], mid[0] + 6.5, mid[1] + (6.5 if frame_idx % 2 == 0 else -6.5), 0.75, 0.85)
        for y in range(size):
            for x in range(size):
                v = buf[y, x] * max(0.35, fade)
                if v > 0.05:
                    col = sample_ramp(RAMPS["arcane"] if v < 0.62 else RAMPS["frost"], min(1.0, v * 1.25))
                    rgba[y, x] = (*col, int(min(1.0, v * 1.35) * 255))

    elif pid == "ink_sword_drop":
        # Eastern calligraphic ink-qi slash droplet: bright cyan-jade qi center + rich sumi-e ink brush tail!
        stretch = 1.0 + 0.55 * t
        d = np.hypot(dx * stretch, (dy - 1.2 * t) / stretch) / (5.8 * (1.0 - 0.30 * t))
        a = np.clip(1.0 - np.maximum(0.0, d) ** 1.5, 0.0, 1.0) * (1.0 - 0.35 * t)
        for y in range(size):
            for x in range(size):
                if a[y, x] > 0.06:
                    if d[y, x] < 0.38:
                        col = RAMPS["cyan_jade"][4]
                    elif d[y, x] < 0.64:
                        col = RAMPS["cyan_jade"][2]
                    else:
                        col = RAMPS["ink"][1]
                    rgba[y, x] = (*col, int(a[y, x] * 255))

    elif pid == "azure_lotus_petal":
        # Graceful curved celadon/cyan lotus petal fluttering & rotating
        rot = -0.6 + t * 2.1
        cosr, sinr = math.cos(rot), math.sin(rot)
        rx = dx * cosr - dy * sinr
        ry = dx * sinr + dy * cosr
        # Pointed oval lotus petal SDF
        petal_w = 5.5 * (1.0 - 0.55 * (ry / 11.0) ** 2)
        d = np.hypot(rx / np.maximum(1.2, petal_w), ry / 10.5)
        a = np.where(d <= 1.0, np.clip((1.0 - d) * 2.2, 0.0, 1.0) * fade, 0.0)
        for y in range(size):
            for x in range(size):
                if a[y, x] > 0.06:
                    vein = 0.25 if abs(rx[y, x]) < 0.9 else 0.0
                    col = sample_ramp(RAMPS["cyan_jade"], min(1.0, 0.35 + (1.0 - d[y, x]) * 0.55 + vein))
                    rgba[y, x] = (*col, int(a[y, x] * 255))

    elif pid == "pillfire_mist":
        # Swirling celadon-jade & warm gold alchemy elixir mist puff (clamped >= 0 -> zero NaN!)
        rad = 6.2 + 7.8 * t
        swirl = 1.6 * np.sin(ang * 3.0 + t * 4.5) * np.clip(rr / 4.0, 0.0, 1.0)
        d = np.maximum(0.0, (rr + swirl * 0.65) / rad)
        a = np.clip(1.0 - d ** 1.5, 0.0, 1.0) * (1.0 - 0.58 * t)
        for y in range(size):
            for x in range(size):
                if a[y, x] > 0.05:
                    ramp = RAMPS["celadon"] if (d[y, x] > 0.38) else RAMPS["holy"]
                    col = sample_ramp(ramp, min(1.0, 0.45 + (1.0 - d[y, x]) * 0.55))
                    rgba[y, x] = (*col, int(a[y, x] * 235))

    elif pid == "blood_spear_spark":
        # Sharp flying cinnabar-gold spear battle spark
        d = np.hypot(dx * 0.72, dy * 1.45) / (6.2 * (1.0 - 0.38 * t))
        a = np.clip(1.0 - d ** 1.4, 0.0, 1.0) * fade
        for y in range(size):
            for x in range(size):
                if a[y, x] > 0.06:
                    col = sample_ramp(RAMPS["cinnabar"], min(1.0, 1.0 - d[y, x] * 0.9))
                    rgba[y, x] = (*col, int(a[y, x] * 255))

    elif pid == "perfect_dodge_flash":
        # Razor-sharp silver-cyan horizontal+vertical cross glint for 8-tick Perfect Dodge!
        scale = 0.35 + 0.85 * math.sin(min(1.0, t * 1.2) * math.pi * 0.5)
        cross = np.exp(-np.abs(dx) / (1.3 * scale)) * np.exp(-np.abs(dy) / (14.5 * scale)) + \
                np.exp(-np.abs(dy) / (1.3 * scale)) * np.exp(-np.abs(dx) / (14.5 * scale))
        halo = np.exp(-((rr - 12.0 * t - 2.0) / 1.2) ** 2) * 0.7
        inten = np.clip(cross + halo, 0.0, 1.0) * fade
        for y in range(size):
            for x in range(size):
                if inten[y, x] > 0.05:
                    col = sample_ramp(RAMPS["cyan_jade"], min(1.0, 0.45 + inten[y, x] * 0.65))
                    rgba[y, x] = (*col, int(min(1.0, inten[y, x] * 1.3) * 255))

    else:  # talisman_seal
        # Glowing cinnabar-gold Eastern paper talisman seal expanding & rotating
        rot = t * 0.8
        cosr, sinr = math.cos(rot), math.sin(rot)
        rx = dx * cosr - dy * sinr
        ry = dx * sinr + dy * cosr
        scale = 0.75 + 0.35 * t
        in_rect = (np.abs(rx) <= 5.5 * scale) & (np.abs(ry) <= 10.5 * scale)
        border = in_rect & ((np.abs(rx) >= 4.0 * scale) | (np.abs(ry) >= 9.0 * scale))
        glyph = in_rect & ((np.abs(rx) < 1.1) | (np.abs(ry - 3.0) < 1.1) | (np.abs(ry + 3.0) < 1.1))
        for y in range(size):
            for x in range(size):
                if border[y, x] or glyph[y, x]:
                    col = RAMPS["cinnabar"][3] if glyph[y, x] else RAMPS["holy"][4]
                    rgba[y, x] = (*col, int(fade * 245))
                elif in_rect[y, x]:
                    rgba[y, x] = (*RAMPS["holy"][2], int(fade * 115))

    return Image.fromarray(rgba, mode="RGBA")


def build_all_particles() -> Dict[str, List[Image.Image]]:
    """Generate 11 particles/*.json + 88 PNG frame files in textures/particle/."""
    frames_map: Dict[str, List[Image.Image]] = {}
    for pid, sz in PARTICLE_IDS:
        tex_list = []
        imgs = []
        for f in range(8):
            img = draw_particle_frame(pid, sz, f, 8)
            frame_name = f"{pid}_{f}"
            save_png(TEX_PARTICLE_DIR / f"{frame_name}.png", img)
            tex_list.append(f"{MODID}:{frame_name}")
            imgs.append(img)
        save_json(PARTICLES_DIR / f"{pid}.json", {"textures": tex_list})
        frames_map[pid] = imgs
    return frames_map


# =============================================================================
# 4.4 69 Data-Driven Client VFX Recipes (assets/realmbridge/vfx/<vfx_id>.json)
#     100% 1:1 synced with docs/09-datapack-schema.md §3.3!
# =============================================================================

def _vfx_recipe(
    vfx_id: str,
    system: str,
    element: str,
    priority: int,
    duration_ticks: int,
    primary_color: str,
    secondary_color: str,
    particle_id: str,
    particle_count: int,
    emitter_shape: str = "burst",
    slash_tex: Optional[str] = None,
    telegraph_tex: Optional[str] = None,
    beam_tex: Optional[str] = None,
    shield_tex: Optional[str] = None,
    camera_shake: float = 0.0,
    afterimage: bool = False,
) -> Dict[str, Any]:
    doc: Dict[str, Any] = {
        "id": vfx_id,
        "system": system,
        "element": element,
        "priority": priority,
        "duration_ticks": duration_ticks,
        "palette": {
            "primary": primary_color,
            "secondary": secondary_color,
        },
        "render_layers": {
            "shader_safe_mode": "entity_translucent_emissive",
            "depth_write": False,
        },
        "emitters": [
            {
                "type": emitter_shape,
                "particle": f"{MODID}:{particle_id}",
                "count": particle_count,
                "speed": 0.22,
                "spread": 0.65,
                "lifetime_ticks": max(8, duration_ticks),
                "scale": 1.0,
                "full_bright": True,
            }
        ],
        "camera_shake": camera_shake,
    }
    if slash_tex:
        doc["slash_arc"] = {
            "texture": f"{MODID}:textures/vfx/slash/{slash_tex}.png",
            "dual_layer_anti_washout": True,
            "arc_degrees": 135.0,
            "radius": 3.2,
            "duration_ticks": max(6, min(14, duration_ticks)),
        }
    if telegraph_tex:
        doc["telegraph"] = {
            "outline_texture": f"{MODID}:textures/vfx/telegraph/{telegraph_tex}.png",
            "fill_texture": f"{MODID}:textures/vfx/telegraph/{'telegraph_west_circle_fill' if system == 'western' else 'telegraph_east_circle_fill'}.png",
            "y_offset_outline": 0.025,
            "y_offset_fill": 0.030,
            "pulse_threshold": 0.88,
        }
    if beam_tex:
        doc["beam"] = {
            "texture": f"{MODID}:textures/vfx/beam/{beam_tex}.png",
            "width": 0.85,
            "duration_ticks": duration_ticks,
        }
    if shield_tex:
        doc["shield"] = {
            "texture": f"{MODID}:textures/vfx/shield/{shield_tex}.png",
            "fresnel_power": 2.0,
            "duration_ticks": duration_ticks,
        }
    if afterimage:
        doc["afterimage"] = {
            "sample_interval_ticks": 2,
            "max_ghosts": 4,
            "start_alpha": 0.55,
            "tint": primary_color,
        }
    return doc


def build_all_vfx_recipes() -> List[str]:
    """Generate all 69 exact vfx/*.json recipes matching docs/09-datapack-schema.md §3.3."""
    recipes: List[Dict[str, Any]] = [
        # Universal (7)
        _vfx_recipe("vfx_dodge_afterimage",   "universal", "physical",  1, 10, "#94A3B8", "#E2E8F0", "rpg_vfx",             8,  "trail",  afterimage=True),
        _vfx_recipe("vfx_perfect_dodge_flash","universal", "light",     1, 10, "#67E8F9", "#FFFFFF", "perfect_dodge_flash", 10, "burst",  camera_shake=0.15, afterimage=True),
        _vfx_recipe("vfx_healing_flask_west", "western",   "light",     1, 18, "#EF4444", "#FDE047", "holy_starburst",      14, "spiral"),
        _vfx_recipe("vfx_healing_flask_east", "eastern",   "nature",    1, 18, "#10B981", "#67E8F9", "pillfire_mist",       16, "spiral"),
        _vfx_recipe("vfx_return_city_circle", "universal", "light",     2, 60, "#38BDF8", "#F4D584", "holy_starburst",      20, "ring",   telegraph_tex="telegraph_west_circle", beam_tex="loot_beam"),
        _vfx_recipe("vfx_revive_beacon",      "universal", "light",     1, 30, "#F4D584", "#FFFFFF", "holy_starburst",      24, "spiral", beam_tex="holy_beam"),
        _vfx_recipe("vfx_stagger_break",      "universal", "physical",  0, 18, "#67E8F9", "#FDE047", "perfect_dodge_flash", 22, "ring",   shield_tex="stagger_ring", camera_shake=0.40),

        # Paladin (6)
        _vfx_recipe("vfx_paladin_slash",           "western", "light", 1, 10, "#F4D584", "#FFF6D2", "holy_starburst", 8,  "cone",   slash_tex="slash_west_holy"),
        _vfx_recipe("vfx_paladin_radiant_cleave",  "western", "light", 1, 14, "#F4D584", "#FF6418", "holy_starburst", 18, "cone",   slash_tex="slash_west_holy", telegraph_tex="telegraph_west_cone", camera_shake=0.22),
        _vfx_recipe("vfx_paladin_aegis_bash",      "western", "light", 1, 14, "#F4D584", "#CBD8EC", "holy_starburst", 16, "burst",  shield_tex="stagger_ring", camera_shake=0.30),
        _vfx_recipe("vfx_paladin_consecration",    "western", "light", 1, 80, "#F4D584", "#D97706", "holy_starburst", 24, "ring",   telegraph_tex="telegraph_west_circle"),
        _vfx_recipe("vfx_paladin_sanctuary_oath",  "western", "light", 1, 30, "#F4D584", "#FEF08A", "holy_starburst", 20, "sphere", shield_tex="barrier_hex"),
        _vfx_recipe("vfx_paladin_judgment_bastion","western", "light", 1, 40, "#FDE047", "#FF6418", "holy_starburst", 36, "ring",   telegraph_tex="telegraph_west_circle", beam_tex="holy_beam", shield_tex="energy_swirl_gold", camera_shake=0.45),

        # Elementalist (6)
        _vfx_recipe("vfx_elementalist_bolt",            "western", "fire",      1, 12, "#FF6418", "#FFE27A", "black_flame_spark", 10, "trail",  beam_tex="sword_qi_trail"),
        _vfx_recipe("vfx_elementalist_pyroblast",       "western", "fire",      1, 20, "#FF6418", "#FFE27A", "black_flame_spark", 28, "sphere", slash_tex="slash_west_ember", telegraph_tex="telegraph_west_circle", camera_shake=0.32),
        _vfx_recipe("vfx_elementalist_frost_nova",      "western", "ice",       1, 22, "#38BDF8", "#E0F2FE", "frost_shard",       28, "ring",   slash_tex="slash_west_frost", telegraph_tex="telegraph_west_ring", camera_shake=0.20),
        _vfx_recipe("vfx_elementalist_chain_lightning", "western", "lightning", 1, 16, "#818CF8", "#E0E7FF", "lightning_arc",     20, "line",   beam_tex="sword_qi_trail", camera_shake=0.18),
        _vfx_recipe("vfx_elementalist_arcane_blink",    "western", "lightning", 1, 12, "#818CF8", "#38BDF8", "lightning_arc",     16, "burst",  afterimage=True),
        _vfx_recipe("vfx_elementalist_cataclysm",       "western", "fire",      1, 48, "#FF6418", "#818CF8", "black_flame_spark", 42, "ring",   telegraph_tex="telegraph_west_circle", beam_tex="holy_beam", camera_shake=0.50),

        # Marksman (6)
        _vfx_recipe("vfx_marksman_arrow",          "western", "physical", 1, 10, "#CBD8EC", "#4ADE80", "rpg_vfx",        6,  "trail", beam_tex="sword_qi_trail"),
        _vfx_recipe("vfx_marksman_gale_volley",    "western", "physical", 1, 16, "#4ADE80", "#E0F2FE", "rpg_vfx",        18, "cone",  slash_tex="slash_west_steel", beam_tex="sword_qi_trail"),
        _vfx_recipe("vfx_marksman_piercing_snipe", "western", "light",    1, 16, "#FDE047", "#38BDF8", "holy_starburst", 20, "line",  telegraph_tex="telegraph_west_line", beam_tex="sword_qi_trail", camera_shake=0.25),
        _vfx_recipe("vfx_marksman_vault_shot",     "western", "physical", 1, 12, "#4ADE80", "#BAE6FD", "rpg_vfx",        14, "burst", afterimage=True),
        _vfx_recipe("vfx_marksman_mark_trap",      "western", "nature",   1, 40, "#4ADE80", "#FDE047", "rpg_vfx",        16, "ring",  telegraph_tex="telegraph_west_track"),
        _vfx_recipe("vfx_marksman_starfall_rain",  "western", "light",    1, 44, "#818CF8", "#FDE047", "holy_starburst", 38, "ring",  telegraph_tex="telegraph_west_circle", beam_tex="loot_beam", camera_shake=0.35),

        # Blade Duelist (6)
        _vfx_recipe("vfx_blade_ink_slash",    "eastern", "physical", 1, 10, "#14B8A6", "#111827", "ink_sword_drop",    10, "cone",  slash_tex="slash_east_ink_jade"),
        _vfx_recipe("vfx_blade_flash_step",   "eastern", "physical", 1, 12, "#67E8F9", "#111827", "ink_sword_drop",    18, "line",  slash_tex="slash_east_ink_jade", beam_tex="sword_qi_trail", afterimage=True),
        _vfx_recipe("vfx_blade_crescent_draw","eastern", "ice",      1, 14, "#67E8F9", "#0F3D3E", "ink_sword_drop",    22, "cone",  slash_tex="slash_east_ink_jade", telegraph_tex="telegraph_east_cone", camera_shake=0.24),
        _vfx_recipe("vfx_blade_mirror_parry", "eastern", "light",    1, 14, "#67E8F9", "#E0FFFF", "perfect_dodge_flash",16,"ring",  shield_tex="stagger_ring"),
        _vfx_recipe("vfx_blade_lotus_flurry", "eastern", "ice",      1, 22, "#14B8A6", "#67E8F9", "azure_lotus_petal", 28, "spiral",slash_tex="slash_east_ink_jade", afterimage=True),
        _vfx_recipe("vfx_blade_taibai_sever", "eastern", "physical", 1, 28, "#67E8F9", "#111827", "azure_lotus_petal", 38, "line",  slash_tex="slash_east_ink_jade", telegraph_tex="telegraph_east_line", beam_tex="sword_qi_trail", camera_shake=0.45, afterimage=True),

        # Spear Martial (6)
        _vfx_recipe("vfx_spear_thrust",          "eastern", "physical", 1, 10, "#DC2626", "#F59E0B", "blood_spear_spark", 10, "line",  slash_tex="slash_east_bloodfire"),
        _vfx_recipe("vfx_spear_dragon_charge",   "eastern", "fire",     1, 16, "#DC2626", "#FDE68A", "blood_spear_spark", 22, "line",  slash_tex="slash_east_bloodfire", telegraph_tex="telegraph_east_line", beam_tex="sword_qi_trail", afterimage=True),
        _vfx_recipe("vfx_spear_whirl_sweep",     "eastern", "physical", 1, 16, "#DC2626", "#F59E0B", "blood_spear_spark", 24, "ring",  slash_tex="slash_east_bloodfire", telegraph_tex="telegraph_east_circle", camera_shake=0.22),
        _vfx_recipe("vfx_spear_sky_vault",       "eastern", "fire",     1, 18, "#F59E0B", "#DC2626", "blood_spear_spark", 22, "burst", telegraph_tex="telegraph_east_circle", shield_tex="stagger_ring", camera_shake=0.32),
        _vfx_recipe("vfx_spear_bloodflame_aura", "eastern", "fire",     1, 40, "#DC2626", "#F59E0B", "blood_spear_spark", 24, "spiral",shield_tex="energy_swirl_gold"),
        _vfx_recipe("vfx_spear_overlord_breaker","eastern", "fire",     1, 32, "#DC2626", "#FDE68A", "blood_spear_spark", 40, "ring",  slash_tex="slash_east_bloodfire", telegraph_tex="telegraph_east_cone", shield_tex="stagger_ring", camera_shake=0.50),

        # Alchemy Spirit (6)
        _vfx_recipe("vfx_alchemy_jade_note",         "eastern", "nature", 1, 12, "#10B981", "#67E8F9", "azure_lotus_petal", 10, "trail", slash_tex="slash_east_elixir", beam_tex="sword_qi_trail"),
        _vfx_recipe("vfx_alchemy_spring_bloom",      "eastern", "nature", 1, 36, "#10B981", "#D1FAE5", "azure_lotus_petal", 26, "ring",  telegraph_tex="telegraph_east_circle"),
        _vfx_recipe("vfx_alchemy_danfire_shield",    "eastern", "fire",   1, 30, "#10B981", "#F59E0B", "pillfire_mist",     22, "sphere",shield_tex="barrier_hex"),
        _vfx_recipe("vfx_alchemy_venom_hex",         "eastern", "dark",   1, 24, "#9333EA", "#10B981", "talisman_seal",     20, "ring",  telegraph_tex="telegraph_east_track"),
        _vfx_recipe("vfx_alchemy_purify_mist",       "eastern", "light",  1, 28, "#67E8F9", "#10B981", "pillfire_mist",     26, "ring",  telegraph_tex="telegraph_east_ring"),
        _vfx_recipe("vfx_alchemy_immortal_cauldron", "eastern", "nature", 1, 60, "#10B981", "#FDE047", "pillfire_mist",     42, "spiral",telegraph_tex="telegraph_east_circle", beam_tex="loot_beam", camera_shake=0.25),

        # Boss 1: Ashen Seraph Alkas (6, P0!)
        _vfx_recipe("vfx_boss_alkas_slash_cleave",  "western", "fire",  0, 24, "#FF6418", "#2A0D30", "black_flame_spark", 32, "cone",  slash_tex="slash_west_ember", telegraph_tex="telegraph_west_cone", camera_shake=0.38),
        _vfx_recipe("vfx_boss_alkas_charge_rush",   "western", "fire",  0, 26, "#FF6418", "#FFE27A", "black_flame_spark", 30, "line",  telegraph_tex="telegraph_west_line", afterimage=True, camera_shake=0.35),
        _vfx_recipe("vfx_boss_alkas_shield_slam",   "western", "fire",  0, 28, "#B8280F", "#F4D584", "black_flame_spark", 36, "ring",  telegraph_tex="telegraph_west_circle", shield_tex="stagger_ring", camera_shake=0.48),
        _vfx_recipe("vfx_boss_alkas_phase2_ignite", "western", "fire",  0, 48, "#FF6418", "#2A0D30", "black_flame_spark", 54, "ring",  telegraph_tex="telegraph_west_ring", shield_tex="energy_swirl_gold", camera_shake=0.55),
        _vfx_recipe("vfx_boss_alkas_meteor_rain",   "western", "fire",  0, 42, "#FF6418", "#FFE27A", "black_flame_spark", 44, "burst", telegraph_tex="telegraph_west_track", camera_shake=0.45),
        _vfx_recipe("vfx_boss_alkas_holy_judgment", "western", "light", 0, 40, "#F4D584", "#FF6418", "holy_starburst",    42, "ring",  telegraph_tex="telegraph_west_circle", beam_tex="holy_beam", camera_shake=0.50),

        # Boss 2: Rift-Dual Behemoth Mingyan (6, P0!)
        _vfx_recipe("vfx_boss_mingyan_flame_slam",   "western", "fire", 0, 26, "#FF6418", "#B8280F", "black_flame_spark", 36, "cone",  slash_tex="slash_west_ember", telegraph_tex="telegraph_west_circle", camera_shake=0.45),
        _vfx_recipe("vfx_boss_mingyan_magma_sweep",  "western", "fire", 0, 24, "#FF6418", "#FFE27A", "black_flame_spark", 34, "cone",  slash_tex="slash_west_ember", telegraph_tex="telegraph_west_cone", camera_shake=0.38),
        _vfx_recipe("vfx_boss_mingyan_specter_ring", "eastern", "dark", 0, 30, "#14B8A6", "#9333EA", "ink_sword_drop",    34, "ring",  telegraph_tex="telegraph_east_ring", camera_shake=0.32),
        _vfx_recipe("vfx_boss_mingyan_soul_barrage", "eastern", "dark", 0, 28, "#67E8F9", "#9333EA", "talisman_seal",     28, "trail", telegraph_tex="telegraph_east_track", beam_tex="sword_qi_trail"),
        _vfx_recipe("vfx_boss_mingyan_phase_shift",  "hybrid",  "dark", 0, 36, "#FF6418", "#14B8A6", "talisman_seal",     44, "ring",  telegraph_tex="telegraph_fusion_rift", shield_tex="stagger_ring", camera_shake=0.50),
        _vfx_recipe("vfx_boss_mingyan_rift_rampage", "hybrid",  "fire", 0, 54, "#FF6418", "#67E8F9", "black_flame_spark", 56, "ring",  telegraph_tex="telegraph_fusion_rift", beam_tex="holy_beam", camera_shake=0.60),

        # Boss 3: Taixu Immortal Sword-Spirit Xuanxiao (6, P0!)
        _vfx_recipe("vfx_boss_xuanxiao_sword_pierce", "eastern", "ice",      0, 22, "#67E8F9", "#0F3D3E", "ink_sword_drop",    30, "line",  slash_tex="slash_east_ink_jade", telegraph_tex="telegraph_east_line", beam_tex="sword_qi_trail", camera_shake=0.35),
        _vfx_recipe("vfx_boss_xuanxiao_triple_blink", "eastern", "physical", 0, 28, "#67E8F9", "#111827", "ink_sword_drop",    34, "line",  slash_tex="slash_east_ink_jade", telegraph_tex="telegraph_east_line", afterimage=True, camera_shake=0.30),
        _vfx_recipe("vfx_boss_xuanxiao_blade_storm",  "eastern", "ice",      0, 36, "#14B8A6", "#E0FFFF", "azure_lotus_petal", 40, "ring",  slash_tex="slash_east_ink_jade", telegraph_tex="telegraph_east_ring", camera_shake=0.38),
        _vfx_recipe("vfx_boss_xuanxiao_bagua_ascend", "eastern", "light",    0, 54, "#67E8F9", "#C8A86B", "talisman_seal",     46, "spiral",telegraph_tex="telegraph_east_circle", shield_tex="barrier_hex", camera_shake=0.45),
        _vfx_recipe("vfx_boss_xuanxiao_sword_rain",   "eastern", "ice",      0, 44, "#67E8F9", "#14B8A6", "azure_lotus_petal", 48, "ring",  telegraph_tex="telegraph_east_track", beam_tex="loot_beam", camera_shake=0.40),
        _vfx_recipe("vfx_boss_xuanxiao_wanjian",      "eastern", "light",    0, 64, "#67E8F9", "#FDE047", "azure_lotus_petal", 60, "ring",  slash_tex="slash_east_ink_jade", telegraph_tex="telegraph_east_circle", beam_tex="holy_beam", camera_shake=0.60),

        # 8 Random Elite Affixes (P2)
        _vfx_recipe("vfx_elite_blazing",      "western", "fire",      2, 32, "#FF6418", "#B8280F", "black_flame_spark", 20, "ring",   telegraph_tex="telegraph_west_circle"),
        _vfx_recipe("vfx_elite_frostpulse",   "eastern", "ice",       2, 24, "#38BDF8", "#67E8F9", "frost_shard",       20, "ring",   telegraph_tex="telegraph_east_circle"),
        _vfx_recipe("vfx_elite_thunder_ring", "western", "lightning", 2, 26, "#818CF8", "#38BDF8", "lightning_arc",     22, "ring",   telegraph_tex="telegraph_west_ring"),
        _vfx_recipe("vfx_elite_bastion",      "universal","light",    2, 40, "#F4D584", "#CBD8EC", "holy_starburst",    16, "sphere", shield_tex="energy_swirl_gold"),
        _vfx_recipe("vfx_elite_vampiric",     "western", "dark",      2, 20, "#DC2626", "#7E22CE", "blood_spear_spark", 18, "spiral"),
        _vfx_recipe("vfx_elite_mirage_clone", "eastern", "dark",      2, 24, "#67E8F9", "#1E293B", "ink_sword_drop",    22, "burst",  afterimage=True),
        _vfx_recipe("vfx_elite_frenzy",       "universal","fire",     2, 30, "#DC2626", "#F97316", "blood_spear_spark", 18, "spiral", shield_tex="energy_swirl_gold"),
        _vfx_recipe("vfx_elite_snare_curse",  "eastern", "dark",      2, 34, "#9333EA", "#DC2626", "talisman_seal",     20, "ring",   telegraph_tex="telegraph_east_track"),
    ]
    ids = []
    for rec in recipes:
        save_json(VFX_DIR / f"{rec['id']}.json", rec)
        ids.append(rec["id"])
    return ids


# =============================================================================
# PART 5: High-Resolution Visual QA Contact Sheets & 100% Strict Validator
# =============================================================================

def _get_font(size: int = 12) -> ImageFont.ImageFont:
    for cand in ("C:/Windows/Fonts/consola.ttf", "C:/Windows/Fonts/segoeui.ttf", "C:/Windows/Fonts/arial.ttf"):
        if os.path.exists(cand):
            try:
                return ImageFont.truetype(cand, size)
            except Exception:
                pass
    return ImageFont.load_default()


def _tint_grayscale_rgba(img: Image.Image, rgb: Tuple[int, int, int]) -> Image.Image:
    arr = np.asarray(img.convert("RGBA"), dtype=np.float32)
    out = np.zeros_like(arr, dtype=np.uint8)
    for ch in range(3):
        out[..., ch] = np.clip(arr[..., ch] * (rgb[ch] / 255.0), 0, 255).astype(np.uint8)
    out[..., 3] = arr[..., 3].astype(np.uint8)
    return Image.fromarray(out, mode="RGBA")


def build_weapons_3d_sheets(
    rendered_3d: Dict[str, Tuple[Dict[str, Any], Image.Image]],
    ov_textures: Dict[str, Image.Image],
) -> Dict[str, Path]:
    """Generate high-res 48-slot 3D overview sheet + 12-panel 340px Hero Close-up QA sheet."""
    ensure_dir(PREVIEW_DIR)
    font_title = _get_font(22)
    font_sec = _get_font(14)
    font_lbl = _get_font(11)
    paths: Dict[str, Path] = {}

    # 1. Full 48-Slot 3D Weapons / Offhands / Bow Pulls / Relics / Overlays Sheet (200px cells!)
    cell = 200
    cols = 6
    rows = 8
    pad = 12
    header_h = 48
    W1 = cols * (cell + pad) + pad
    H1 = header_h + rows * (cell + 24 + pad) + pad
    s1 = Image.new("RGBA", (W1, H1), (16, 19, 28, 255))
    d1 = ImageDraw.Draw(s1)
    d1.text(
        (pad, 11),
        "RealmBridge RPG Wave 3 — All 51 Cataclysm 1:1 (128x128) 3D Weapons, Offhands, Bow Pulls, Relics & +5/+15 Overlays",
        fill=(242, 214, 146, 255),
        font=font_title,
    )

    row_items: List[List[Tuple[str, Image.Image]]] = []
    for r_idx in range(6):
        r_list = []
        for c_idx in range(6):
            item_id, _br, arch, _t, _sys = WEAPON_OFFHAND_CATALOG[r_idx * 6 + c_idx]
            mdoc, timg = rendered_3d[item_id]
            yaw = 152.0 if arch == "shield" else (-62.0 if arch == "bow" else (-28.0 if arch in ("greatsword", "jian", "spear") else -34.0))
            pitch = 12.0 if arch in ("greatsword", "jian", "spear", "flute") else 18.0
            ren = render_item_model_3d_preview(mdoc, timg, size=cell, yaw_deg=yaw, pitch_deg=pitch)
            short = item_id.replace("weapon_", "W:").replace("offhand_", "O:")
            r_list.append((short, ren))
        row_items.append(r_list)

    r7 = []
    for bid in ("weapon_marksman_hunter_longbow", "weapon_marksman_gale_recurve", "weapon_marksman_soulpiercer_bow"):
        pid = f"{bid}_pulling_2"
        mdoc, timg = rendered_3d[pid]
        ren = render_item_model_3d_preview(mdoc, timg, size=cell, yaw_deg=-72.0, pitch_deg=10.0)
        r7.append((f"PULL2:{bid.split('_')[-2]}", ren))
    for rid in RELIC_3D_IDS[:3]:
        mdoc, timg = rendered_3d[rid]
        yaw = 154.0 if rid == "relic_taixu_mirror" else (162.0 if rid == "relic_yinyang_twin_core" else -28.0)
        r7.append((rid.replace("relic_", "R:"), render_item_model_3d_preview(mdoc, timg, size=cell, yaw_deg=yaw, pitch_deg=14.0)))
    row_items.append(r7)

    r8 = []
    for rid in RELIC_3D_IDS[3:]:
        mdoc, timg = rendered_3d[rid]
        r8.append((rid.replace("relic_", "R:"), render_item_model_3d_preview(mdoc, timg, size=cell, yaw_deg=-30.0, pitch_deg=16.0)))
    for base_id, lvl, sys_short, lbl in (
        ("weapon_paladin_dawnbreaker_greatsword", 5,  "west", "Dawnbreaker +5 (em10)"),
        ("weapon_paladin_dawnbreaker_greatsword", 15, "west", "Dawnbreaker +15 (em15)"),
        ("weapon_blade_taixu_lotus_jian",         15, "east", "Taixu Jian +15 (em15)"),
    ):
        mdoc, timg = rendered_3d[base_id]
        with open(MODELS_OVERLAY_DIR / f"{base_id}_p{lvl}.json", "r", encoding="utf-8") as f:
            ov_doc = json.load(f)
        ov_img = ov_textures[f"enhance_{sys_short}_{lvl}"]
        ren = render_item_model_3d_preview(mdoc, timg, overlay_json=ov_doc, overlay_img=ov_img, size=cell, yaw_deg=-28.0, pitch_deg=12.0)
        r8.append((lbl, ren))
    row_items.append(r8)

    for r_idx, r_list in enumerate(row_items):
        for c_idx, (lbl, ren) in enumerate(r_list):
            x = pad + c_idx * (cell + pad)
            y = header_h + r_idx * (cell + 24 + pad)
            s1.alpha_composite(ren, (x, y))
            d1.rectangle([x, y, x + cell - 1, y + cell - 1], outline=(82, 92, 118, 255))
            d1.text((x + 3, y + cell + 4), lbl[:28], fill=(214, 222, 236, 255), font=font_lbl)

    p1 = PREVIEW_DIR / "v1_weapons_3d_sheet.png"
    save_png(p1, s1)
    paths["weapons_3d"] = p1

    # 2. Dedicated 12-Panel 340px Hero Close-Up QA Sheet (Cataclysm 1:1 Texel Inspection!)
    hero_specs = [
        ("weapon_paladin_iron_greatsword",        "T1 Iron Greatsword (Benchmark)",  -22.0, 10.0),
        ("weapon_paladin_dawnbreaker_greatsword", "T3 Dawnbreaker Greatsword",       -24.0, 10.0),
        ("offhand_paladin_ember_bulwark",         "T3 Ember Bulwark Shield",         156.0, 14.0),
        ("weapon_elementalist_astral_archstaff",  "T3 Astral Archstaff",             -28.0, 12.0),
        ("offhand_elementalist_primordial_tome",  "T3 Primordial Tome (1:1 Runes)",  -34.0, 32.0),
        ("weapon_marksman_soulpiercer_bow_pulling_2", "T3 Soulpiercer Bow (Pull 2)", -72.0, 10.0),
        ("weapon_blade_taixu_lotus_jian",         "T3 Taixu Azure-Lotus Jian",       -22.0, 10.0),
        ("offhand_blade_celestial_sword_case",    "T3 Celestial Sword Case",         -28.0, 14.0),
        ("weapon_spear_overlord_halberd",         "T3 Overlord Crescent Halberd",    -20.0, 10.0),
        ("offhand_alchemy_bagua_furnace",         "T3 Bagua Immortal Furnace",       -32.0, 20.0),
        ("relic_yinyang_twin_core",               "Relic: Yin-Yang Twin Core",       162.0, 14.0),
        ("relic_taixu_mirror",                    "Relic: Taixu Bagua Mirror",       156.0, 14.0),
    ]
    hc = 340
    hcols, hrows = 4, 3
    hpad = 14
    Wh = hcols * (hc + hpad) + hpad
    Hh = 50 + hrows * (hc + 28 + hpad) + hpad
    sh = Image.new("RGBA", (Wh, Hh), (14, 17, 25, 255))
    dh = ImageDraw.Draw(sh)
    dh.text(
        (hpad, 12),
        "RealmBridge RPG Wave 3 — Cataclysm 1:1 Square-Texel 3D Hero Close-Ups (Zero Stretched Tiles, Thin Beveled Blades)",
        fill=(242, 214, 146, 255),
        font=font_title,
    )
    for idx, (mid, title, yaw, pitch) in enumerate(hero_specs):
        r_i, c_i = idx // hcols, idx % hcols
        x = hpad + c_i * (hc + hpad)
        y = 50 + r_i * (hc + 28 + hpad)
        mdoc, timg = rendered_3d[mid]
        ren = render_item_model_3d_preview(mdoc, timg, size=hc, yaw_deg=yaw, pitch_deg=pitch, bg_rgb=(20, 23, 34))
        sh.alpha_composite(ren, (x, y))
        dh.rectangle([x, y, x + hc - 1, y + hc - 1], outline=(164, 134, 78, 255))
        dh.text((x + 6, y + hc + 5), title, fill=(230, 236, 246, 255), font=font_sec)
    ph = PREVIEW_DIR / "v1_weapons_3d_hero_closeups.png"
    save_png(ph, sh)
    paths["hero_closeups"] = ph
    return paths


def build_contact_sheets(
    rendered_3d: Dict[str, Tuple[Dict[str, Any], Image.Image]],
    ov_textures: Dict[str, Image.Image],
    icon_sheets: Dict[str, List[Tuple[str, Image.Image]]],
    gui_imgs: Dict[str, Image.Image],
    vfx_imgs: Dict[str, Image.Image],
    particle_frames: Dict[str, List[Image.Image]],
) -> Dict[str, Path]:
    """Generate crisp, labeled QA contact sheets for human & read_file visual review."""
    ensure_dir(PREVIEW_DIR)
    font_title = _get_font(20)
    font_sec = _get_font(14)
    font_lbl = _get_font(10)
    paths: Dict[str, Path] = build_weapons_3d_sheets(rendered_3d, ov_textures)
    s1 = Image.open(paths["weapons_3d"]).convert("RGBA")

    # -------------------------------------------------------------------------
    # Sheet 2: 32x32 Item Icons (Weapons/Offhands, Armors, Accessories/Relics, Consumables/Mats)
    # -------------------------------------------------------------------------
    ic_scale = 3
    ic_px = 32 * ic_scale  # 96px
    ic_cols = 12
    sec_list = [
        ("6-Branch Weapons & Offhands (36)", icon_sheets["weapons_offhands"]),
        ("Light / Medium / Heavy & 4 Endgame Armor Sets (36)", icon_sheets["armors"]),
        ("Accessories & Relics (17) + Flasks, Materials & Quest Items (23)", icon_sheets["accessories_relics"] + icon_sheets["consumables_mats"]),
    ]
    total_rows_2 = sum(math.ceil(len(items) / ic_cols) for _, items in sec_list)
    W2 = ic_cols * (ic_px + 10) + 20
    H2 = 44 + len(sec_list) * 28 + total_rows_2 * (ic_px + 22) + 20
    s2 = Image.new("RGBA", (W2, H2), (20, 23, 33, 255))
    d2 = ImageDraw.Draw(s2)
    d2.text((12, 10), "RealmBridge RPG V1 — 32x32 Hand-Crafted 2D Item Icons (3x Nearest, 28x28 Safe Zone, Zero Baked Frames)", fill=(236, 212, 152, 255), font=font_title)
    cy = 44
    for title, items in sec_list:
        d2.text((12, cy + 4), title, fill=(142, 214, 224, 255), font=font_sec)
        cy += 26
        for idx, (iid, im) in enumerate(items):
            r, c_i = idx // ic_cols, idx % ic_cols
            x = 12 + c_i * (ic_px + 10)
            y = cy + r * (ic_px + 22)
            d2.rectangle([x, y, x + ic_px - 1, y + ic_px - 1], fill=(28, 32, 46, 255), outline=(54, 62, 82, 255))
            up = im.resize((ic_px, ic_px), Image.NEAREST)
            s2.alpha_composite(up, (x, y))
            short = iid.replace("weapon_", "").replace("offhand_", "").replace("armor_", "").replace("consumable_", "").replace("quest_", "q_")
            d2.text((x, y + ic_px + 2), short[:15], fill=(196, 204, 220, 255), font=font_lbl)
        cy += math.ceil(len(items) / ic_cols) * (ic_px + 22) + 4
    p2 = PREVIEW_DIR / "v1_icons_items_sheet.png"
    save_png(p2, s2)
    paths["icons_items"] = p2

    # -------------------------------------------------------------------------
    # Sheet 3: 56 Gems/Spirit Stones + 52 Skill Icons + 18 Class Emblems
    # -------------------------------------------------------------------------
    g_cols = 14  # 7 elements x 2 columns or 14 wide!
    g_px = 64    # 2x nearest
    sec3 = [
        ("Western Magic Gems (28: 7 Elements x 4 Tiers)", icon_sheets["gems_west"]),
        ("Eastern Five-Element Spirit Stones (28: 7 Elements x 4 Tiers)", icon_sheets["gems_east"]),
        ("6-Branch & Universal Skill Icons (52)", icon_sheets["skills"]),
        ("6 Archetype, 12 Branch & 24 Specialization Class Emblems (42)", icon_sheets["classes"]),
    ]
    total_rows_3 = sum(math.ceil(len(items) / g_cols) for _, items in sec3)
    W3 = g_cols * (g_px + 10) + 24
    H3 = 44 + len(sec3) * 28 + total_rows_3 * (g_px + 20) + 24
    s3 = Image.new("RGBA", (W3, H3), (20, 23, 33, 255))
    d3 = ImageDraw.Draw(s3)
    d3.text((12, 10), "RealmBridge RPG V1 — 56 Gems/Spirit Stones, 52 Skill Icons & 42 Class Emblems (32x32 @ 2x Nearest)", fill=(236, 212, 152, 255), font=font_title)
    cy = 44
    for title, items in sec3:
        d3.text((12, cy + 4), title, fill=(142, 214, 224, 255), font=font_sec)
        cy += 26
        for idx, (iid, im) in enumerate(items):
            r, c_i = idx // g_cols, idx % g_cols
            x = 12 + c_i * (g_px + 10)
            y = cy + r * (g_px + 20)
            d3.rectangle([x, y, x + g_px - 1, y + g_px - 1], fill=(26, 30, 42, 255), outline=(52, 58, 78, 255))
            s3.alpha_composite(im.resize((g_px, g_px), Image.NEAREST), (x, y))
            short = iid.replace("gem_west_", "W:").replace("gem_east_", "E:").replace("skill_", "").replace("class_", "")
            d3.text((x, y + g_px + 2), short[:11], fill=(196, 204, 220, 255), font=font_lbl)
        cy += math.ceil(len(items) / g_cols) * (g_px + 20) + 4
    p3 = PREVIEW_DIR / "v1_icons_gems_skills_sheet.png"
    save_png(p3, s3)
    paths["icons_gems_skills"] = p3

    # -------------------------------------------------------------------------
    # Sheet 4: HUD / GUI Nine-Slice Sprites & Live-Composited 5 Rarity Frames
    # -------------------------------------------------------------------------
    W4, H4 = 1080, 680
    s4 = Image.new("RGBA", (W4, H4), (15, 17, 25, 255))
    d4 = ImageDraw.Draw(s4)
    d4.text((16, 12), "RealmBridge RPG V1 — Star-Mist Dark Stone GUI Nine-Slice Sprites, 5 Rarity Frames & HUD Bars", fill=(236, 212, 152, 255), font=font_title)

    def render_nine_slice_preview(src: Image.Image, dst_w: int, dst_h: int, border: int, scale: int = 2) -> Image.Image:
        """True crisp Nine-Slice compositor for the GUI preview sheet."""
        b = border
        sw, sh = src.width, src.height
        lw, lh = max(b * 2 + 1, dst_w // scale), max(b * 2 + 1, dst_h // scale)
        out = Image.new("RGBA", (lw, lh), (0, 0, 0, 0))
        iw, ih = max(1, lw - 2 * b), max(1, lh - 2 * b)
        # Corners
        out.paste(src.crop((0, 0, b, b)), (0, 0))
        out.paste(src.crop((sw - b, 0, sw, b)), (lw - b, 0))
        out.paste(src.crop((0, sh - b, b, sh)), (0, lh - b))
        out.paste(src.crop((sw - b, sh - b, sw, sh)), (lw - b, lh - b))
        # Edges
        out.paste(src.crop((b, 0, sw - b, b)).resize((iw, b), Image.NEAREST), (b, 0))
        out.paste(src.crop((b, sh - b, sw - b, sh)).resize((iw, b), Image.NEAREST), (b, lh - b))
        out.paste(src.crop((0, b, b, sh - b)).resize((b, ih), Image.NEAREST), (0, b))
        out.paste(src.crop((sw - b, b, sw, sh - b)).resize((b, ih), Image.NEAREST), (lw - b, b))
        # Center
        out.paste(src.crop((b, b, sw - b, sh - b)).resize((iw, ih), Image.NEAREST), (b, b))
        return out.resize((dst_w, dst_h), Image.NEAREST)

    # Row A: 5 Rarity Frames (Empty + Live-Composited over 5 sample weapons/relics!)
    d4.text((16, 48), "5 Dynamic Rarity Frames (Empty + Live Icon Composite)", fill=(142, 214, 224, 255), font=font_sec)
    sample_icons = [
        icon_sheets["weapons_offhands"][0][1],   # Common iron greatsword
        icon_sheets["weapons_offhands"][18][1],  # Uncommon qingfeng jian
        icon_sheets["weapons_offhands"][7][1],   # Rare cinder staff
        icon_sheets["weapons_offhands"][25][1],  # Epic dragonfang spear
        icon_sheets["weapons_offhands"][2][1],   # Legendary dawnbreaker
    ]
    for i, tier in enumerate(("common", "uncommon", "rare", "epic", "legendary")):
        fr = gui_imgs[f"rarity/frame_{tier}"]
        x = 20 + i * 130
        # Empty frame 2x
        s4.alpha_composite(fr.resize((72, 72), Image.NEAREST), (x, 74))
        d4.text((x + 6, 150), tier.upper(), fill=(220, 226, 238, 255), font=font_lbl)
        # Live composite over recessed slot + 32x32 icon!
        slot_bg = gui_imgs["widget/slot_bg"].resize((72, 72), Image.NEAREST)
        comp = Image.new("RGBA", (72, 72), (0, 0, 0, 0))
        comp.alpha_composite(slot_bg)
        comp.alpha_composite(sample_icons[i].resize((64, 64), Image.NEAREST), (4, 4))
        comp.alpha_composite(fr.resize((72, 72), Image.NEAREST))
        s4.alpha_composite(comp, (x, 168))

    # Right side: True Nine-Slice Star-Mist Panel mockup + Buttons + Tabs
    d4.text((690, 48), "Star-Mist Panel, Buttons & Tabs (Nine-Slice)", fill=(142, 214, 224, 255), font=font_sec)
    s4.alpha_composite(render_nine_slice_preview(gui_imgs["widget/panel_main"], 164, 164, 8, 2), (690, 74))
    s4.alpha_composite(render_nine_slice_preview(gui_imgs["widget/panel_inset"], 124, 96, 5, 2), (710, 114))
    s4.alpha_composite(gui_imgs["widget/divider_gold"].resize((136, 10), Image.NEAREST), (704, 98))
    d4.text((718, 82), "FORGE / RELIC", fill=(238, 214, 156, 255), font=font_lbl)
    for idx, bname in enumerate(("button_normal", "button_hover", "button_pressed", "button_disabled")):
        by = 74 + idx * 42
        s4.alpha_composite(render_nine_slice_preview(gui_imgs[f"widget/{bname}"], 148, 34, 5, 2), (874, by))
        d4.text((892, by + 11), bname.replace("button_", "").upper(), fill=(232, 236, 245, 255), font=font_lbl)
    s4.alpha_composite(render_nine_slice_preview(gui_imgs["widget/tab_active"], 88, 36, 5, 2), (690, 248))
    s4.alpha_composite(render_nine_slice_preview(gui_imgs["widget/tab_inactive"], 88, 36, 5, 2), (784, 248))
    s4.alpha_composite(render_nine_slice_preview(gui_imgs["widget/tooltip_bg"], 148, 52, 6, 2), (874, 246))
    d4.text((886, 260), "Tooltip Nine-Slice", fill=(236, 212, 152, 255), font=font_lbl)

    # Row B: HUD Health, Shield, Stamina, 6 Class Resource Bars & Boss Stagger Bar!
    d4.text((16, 272), "HUD Status Bars, 6 Class Resource Bars & Top Boss HP / Stagger Bars", fill=(142, 214, 224, 255), font=font_sec)
    bar_rows = [
        ("HP + Shield",     "hud/bar_hp_fill",           "hud/bar_shield_fill"),
        ("Stamina",         "hud/bar_stamina_fill",      None),
        ("Holy Power",      "hud/bar_res_holy_power",    None),
        ("Mana",            "hud/bar_res_mana",          None),
        ("Focus",           "hud/bar_res_focus",         None),
        ("Sword Intent",    "hud/bar_res_sword_intent",  None),
        ("Battle Spirit",   "hud/bar_res_battle_spirit", None),
        ("Spirit Qi",       "hud/bar_res_qi",            None),
    ]
    for i, (lbl, fill_k, ov_k) in enumerate(bar_rows):
        col_i = i // 4
        row_i = i % 4
        bx = 20 + col_i * 330
        by = 302 + row_i * 42
        d4.text((bx, by + 4), lbl, fill=(210, 218, 232, 255), font=font_lbl)
        s4.alpha_composite(gui_imgs["hud/bar_frame"].resize((210, 26), Image.NEAREST), (bx + 92, by))
        s4.alpha_composite(gui_imgs[fill_k].resize((164, 18), Image.NEAREST), (bx + 96, by + 4))
        if ov_k:
            s4.alpha_composite(gui_imgs[ov_k].resize((52, 18), Image.NEAREST), (bx + 210, by + 4))

    # Boss Bar + Stagger Bar + Broken State
    s4.alpha_composite(gui_imgs["hud/boss_bar_frame"].resize((360, 42), Image.NEAREST), (690, 318))
    s4.alpha_composite(gui_imgs["hud/boss_hp_fill"].resize((280, 26), Image.NEAREST), (702, 326))
    d4.text((712, 333), "ASHEN SERAPH ALKAS  [PHASE 2]", fill=(255, 245, 224, 255), font=font_lbl)
    s4.alpha_composite(gui_imgs["hud/boss_stagger_frame"].resize((330, 18), Image.NEAREST), (705, 366))
    s4.alpha_composite(gui_imgs["hud/boss_stagger_fill"].resize((240, 12), Image.NEAREST), (710, 369))
    s4.alpha_composite(gui_imgs["hud/boss_stagger_frame"].resize((330, 18), Image.NEAREST), (705, 392))
    s4.alpha_composite(gui_imgs["hud/boss_stagger_broken"].resize((320, 12), Image.NEAREST), (710, 395))
    d4.text((712, 414), "Stagger Gauge (Normal / Broken Vulnerable)", fill=(180, 194, 214, 255), font=font_lbl)

    # Row C: Skill Action Bar + 10-Slot Equipment Watermarks
    d4.text((16, 482), "ARPG Skill Action Bar Frames (Z/X/C/V + R Ultimate + Alt Dodge + G Flask) & 10-Slot Equipment Watermarks", fill=(142, 214, 224, 255), font=font_sec)
    bar_x = 20
    for key_lbl, sk_idx in (("Z", 3), ("X", 4), ("C", 5), ("V", 6)):
        s4.alpha_composite(gui_imgs["hud/skill_slot_frame"].resize((68, 68), Image.NEAREST), (bar_x, 514))
        s4.alpha_composite(icon_sheets["skills"][sk_idx][1].resize((56, 56), Image.NEAREST), (bar_x + 6, 520))
        d4.text((bar_x + 6, 586), key_lbl, fill=(238, 214, 156, 255), font=font_sec)
        bar_x += 76
    # Ultimate R
    s4.alpha_composite(gui_imgs["hud/skill_slot_ult_frame"].resize((80, 80), Image.NEAREST), (bar_x, 506))
    s4.alpha_composite(icon_sheets["skills"][7][1].resize((60, 60), Image.NEAREST), (bar_x + 10, 516))
    d4.text((bar_x + 30, 590), "R", fill=(255, 224, 120, 255), font=font_sec)
    bar_x += 92
    # Dodge & Flask
    s4.alpha_composite(gui_imgs["hud/dodge_slot_frame"].resize((56, 56), Image.NEAREST), (bar_x, 522))
    s4.alpha_composite(icon_sheets["skills"][48][1].resize((44, 44), Image.NEAREST), (bar_x + 6, 528))
    d4.text((bar_x + 12, 584), "ALT", fill=(180, 218, 240, 255), font=font_lbl)
    bar_x += 66
    s4.alpha_composite(gui_imgs["hud/flask_slot_frame"].resize((64, 64), Image.NEAREST), (bar_x, 516))
    s4.alpha_composite(icon_sheets["consumables_mats"][10][1].resize((48, 48), Image.NEAREST), (bar_x + 8, 524))
    d4.text((bar_x + 24, 586), "G", fill=(248, 162, 162, 255), font=font_sec)

    # 9 Equipment Slot Watermarks on bottom right
    wm_names = ["weapon", "offhand", "helmet", "chestplate", "leggings", "boots", "necklace", "ring", "relic"]
    for i, wm in enumerate(wm_names):
        wx = 574 + (i % 5) * 96
        wy = 506 + (i // 5) * 80
        s4.alpha_composite(gui_imgs["widget/slot_bg"].resize((56, 56), Image.NEAREST), (wx, wy))
        s4.alpha_composite(gui_imgs[f"slot/watermark_{wm}"].resize((48, 48), Image.NEAREST), (wx + 4, wy + 4))
        d4.text((wx, wy + 58), wm[:9], fill=(166, 178, 200, 255), font=font_lbl)

    p4 = PREVIEW_DIR / "v1_gui_sprites_sheet.png"
    save_png(p4, s4)
    paths["gui"] = p4

    # -------------------------------------------------------------------------
    # Sheet 5: VFX Ground Telegraphs, Slash Arcs, Beams/Shields & 11x8 Particle Strips
    # -------------------------------------------------------------------------
    W5, H5 = 1280, 960
    s5 = Image.new("RGBA", (W5, H5), (14, 16, 24, 255))
    d5 = ImageDraw.Draw(s5)
    d5.text((16, 10), "RealmBridge RPG V1 — Combat VFX: Ground Telegraphs (West vs East), Slash Arcs & 11x8 Particle Sequences", fill=(236, 212, 152, 255), font=font_title)

    # Row 1: Western Gothic Telegraphs (tinted Crimson-Gold!)
    d5.text((16, 44), "Western Gothic / Rune Telegraphs (128x128 Grayscale -> Tinted Crimson/Gold Preview)", fill=(255, 164, 112, 255), font=font_sec)
    west_t = ["telegraph_west_circle", "telegraph_west_circle_fill", "telegraph_west_cone",
              "telegraph_west_line", "telegraph_west_ring", "telegraph_west_track", "telegraph_fusion_rift"]
    for i, tk in enumerate(west_t):
        tx = 16 + i * 144
        tint = (255, 96, 46) if tk != "telegraph_fusion_rift" else (245, 156, 78)
        d5.rectangle([tx, 68, tx + 128, 196], fill=(22, 20, 30, 255), outline=(64, 52, 74, 255))
        s5.alpha_composite(_tint_grayscale_rgba(vfx_imgs[f"telegraph/{tk}"], tint), (tx, 68))
        d5.text((tx, 200), tk.replace("telegraph_", ""), fill=(210, 216, 230, 255), font=font_lbl)

    # Row 2: Eastern Bagua / Cloud-Thunder Telegraphs (tinted Cyan-Jade / Cinnabar!)
    d5.text((16, 224), "Eastern Bagua / Cloud-Thunder Telegraphs (128x128 Grayscale -> Tinted Cyan-Jade / Cinnabar Preview)", fill=(108, 232, 236, 255), font=font_sec)
    east_t = ["telegraph_east_circle", "telegraph_east_circle_fill", "telegraph_east_cone",
              "telegraph_east_line", "telegraph_east_ring", "telegraph_east_track"]
    for i, tk in enumerate(east_t):
        tx = 16 + i * 144
        tint = (52, 228, 224) if i % 2 == 0 else (244, 108, 72)
        d5.rectangle([tx, 248, tx + 128, 376], fill=(16, 24, 30, 255), outline=(44, 78, 84, 255))
        s5.alpha_composite(_tint_grayscale_rgba(vfx_imgs[f"telegraph/{tk}"], tint), (tx, 248))
        d5.text((tx, 380), tk.replace("telegraph_", ""), fill=(210, 216, 230, 255), font=font_lbl)

    # Utility Beam/Shield/Stagger previews next to Row 2
    s5.alpha_composite(_tint_grayscale_rgba(vfx_imgs["shield/stagger_ring"], (108, 238, 250)), (910, 248))
    d5.text((924, 380), "stagger_ring", fill=(210, 216, 230, 255), font=font_lbl)
    s5.alpha_composite(vfx_imgs["shield/energy_swirl_gold"].resize((96, 96), Image.NEAREST), (1060, 264))
    d5.text((1060, 380), "energy_swirl_gold", fill=(210, 216, 230, 255), font=font_lbl)
    s5.alpha_composite(_tint_grayscale_rgba(vfx_imgs["shield/barrier_hex"], (120, 216, 255)).resize((96, 96), Image.NEAREST), (1170, 264))
    d5.text((1174, 380), "barrier_hex", fill=(210, 216, 230, 255), font=font_lbl)

    # Row 3: 7 Slash Arc Ribbons (256x64 — Dark Left Half + Light Daylight Right Half to prove anti-washout!)
    d5.text((16, 404), "Slash Arc Ribbons (256x64: West Serrated vs East Ink-Jade — Split Dark/Daylight Anti-Washout Test)", fill=(236, 212, 152, 255), font=font_sec)
    slash_keys = ["slash_west_ember", "slash_west_holy", "slash_west_frost", "slash_west_steel",
                  "slash_east_ink_jade", "slash_east_bloodfire", "slash_east_elixir"]
    for i, sk in enumerate(slash_keys):
        col_i = i % 4
        row_i = i // 4
        sx = 16 + col_i * 312
        sy = 430 + row_i * 84
        d5.rectangle([sx, sy, sx + 148, sy + 64], fill=(18, 20, 28, 255))
        d5.rectangle([sx + 148, sy, sx + 296, sy + 64], fill=(148, 174, 198, 255))
        s5.alpha_composite(vfx_imgs[f"slash/{sk}"].resize((296, 64), Image.NEAREST), (sx, sy))
        d5.text((sx + 2, sy + 66), sk, fill=(214, 222, 234, 255), font=font_lbl)

    # Row 4: All 11 x 8-Frame Animated Particle Sequences!
    d5.text((16, 608), "11 x 8-Frame Animated Particle Sequences (particles/*.json -> Frame 0..7)", fill=(142, 214, 224, 255), font=font_sec)
    for idx, (pid, _sz) in enumerate(PARTICLE_IDS):
        col_i = idx // 6
        row_i = idx % 6
        px = 16 + col_i * 630
        py = 636 + row_i * 52
        d5.text((px, py + 12), pid, fill=(224, 228, 240, 255), font=font_lbl)
        for f_i, fim in enumerate(particle_frames[pid]):
            fx = px + 148 + f_i * 54
            d5.rectangle([fx, py, fx + 44, py + 44], fill=(22, 25, 36, 255), outline=(48, 54, 72, 255))
            s5.alpha_composite(fim.resize((44, 44), Image.NEAREST), (fx, py))

    p5 = PREVIEW_DIR / "v1_vfx_particles_sheet.png"
    save_png(p5, s5)
    paths["vfx"] = p5

    # -------------------------------------------------------------------------
    # Sheet 6: Master 2x2 Showcase Collage (for Swarm Overview Screenshot)
    # -------------------------------------------------------------------------
    mw, mh = 1600, 1080
    master = Image.new("RGBA", (mw, mh), (14, 16, 24, 255))
    md = ImageDraw.Draw(master)
    md.text((18, 12), "RealmBridge RPG V1 — Weapons 3D, 32x32 Icons & Gems, Star-Mist GUI & Action VFX Overview (MC 26.1.2)", fill=(244, 218, 152, 255), font=font_title)
    panels = [
        (s1, (16, 48, 780, 500)),
        (s2, (804, 48, 780, 500)),
        (s4, (16, 564, 780, 500)),
        (s5, (804, 564, 780, 500)),
    ]
    for src, (px, py, pw, ph) in panels:
        src_r = src.copy()
        src_r.thumbnail((pw, ph), Image.LANCZOS)
        ox = px + (pw - src_r.width) // 2
        oy = py + (ph - src_r.height) // 2
        md.rectangle([px - 2, py - 2, px + pw + 1, py + ph + 1], fill=(18, 21, 30, 255), outline=(140, 118, 72, 255))
        master.alpha_composite(src_r, (ox, oy))
    p_master = PREVIEW_DIR / "v1_master_overview.png"
    save_png(p_master, master)
    paths["master"] = p_master
    return paths


# =============================================================================
# Strict 100% Automated JSON & Reference Integrity Validator
# =============================================================================

def validate_all_assets() -> Tuple[bool, Dict[str, int], List[str]]:
    errors: List[str] = []
    counts: Dict[str, int] = {
        "items_json": 0,
        "models_icon_json": 0,
        "models_3d_json": 0,
        "models_overlay_json": 0,
        "particles_json": 0,
        "vfx_json": 0,
        "mcmeta_json": 0,
        "textures_png": 0,
    }

    def resolve_tex(ref: str) -> Optional[Path]:
        if ref.startswith("minecraft:"):
            return None
        if ":" in ref:
            ns, rel = ref.split(":", 1)
            if ns != MODID:
                return None
        else:
            rel = ref
        if rel.startswith("textures/"):
            p = RES_ROOT / rel
        else:
            p = RES_ROOT / "textures" / f"{rel}.png"
        return p

    def resolve_model(ref: str) -> Optional[Path]:
        if ref.startswith("minecraft:"):
            return None
        ns, rel = ref.split(":", 1) if ":" in ref else (MODID, ref)
        if ns != MODID:
            return None
        return RES_ROOT / "models" / f"{rel}.json"

    def walk_item_model_node(node: Any, src_file: Path) -> None:
        if not isinstance(node, dict):
            return
        ntype = node.get("type")
        if ntype == "minecraft:model":
            mref = node.get("model")
            if not mref:
                errors.append(f"{src_file}: minecraft:model missing 'model'")
            else:
                mp = resolve_model(mref)
                if mp is not None and not mp.exists():
                    errors.append(f"{src_file}: missing model target '{mref}' -> {mp}")
        elif ntype == "minecraft:select":
            for case in node.get("cases", []):
                walk_item_model_node(case.get("model"), src_file)
            walk_item_model_node(node.get("fallback"), src_file)
        elif ntype == "minecraft:range_dispatch":
            for entry in node.get("entries", []):
                walk_item_model_node(entry.get("model"), src_file)
            walk_item_model_node(node.get("fallback"), src_file)
        elif ntype == "minecraft:condition":
            walk_item_model_node(node.get("on_true"), src_file)
            walk_item_model_node(node.get("on_false"), src_file)
        elif ntype == "minecraft:composite":
            for sub in node.get("models", []):
                walk_item_model_node(sub, src_file)

    # 1. Validate items/*.json
    for jf in sorted(ITEMS_DIR.rglob("*.json")):
        counts["items_json"] += 1
        try:
            doc = json.loads(jf.read_text(encoding="utf-8"))
            if "model" not in doc:
                errors.append(f"{jf}: missing top-level 'model'")
            else:
                walk_item_model_node(doc["model"], jf)
        except Exception as e:
            errors.append(f"{jf}: invalid JSON: {e}")

    # 2. Validate models/item/**/*.json (bounds [-16, 32], UV [0, 16], texture existence, "0" & "particle" on 3d/overlay!)
    for jf in sorted((RES_ROOT / "models" / "item").rglob("*.json")):
        is_overlay = "overlay" in jf.parts
        is_3d = "3d" in jf.parts
        if is_overlay:
            counts["models_overlay_json"] += 1
        elif is_3d:
            counts["models_3d_json"] += 1
        else:
            counts["models_icon_json"] += 1
        try:
            doc = json.loads(jf.read_text(encoding="utf-8"))
            tex_map = doc.get("textures", {})
            if is_3d:
                if "0" not in tex_map or "particle" not in tex_map:
                    errors.append(f"{jf}: 3D/overlay model MUST declare both '0' and 'particle' in textures!")
            for tk, tv in tex_map.items():
                if isinstance(tv, str) and not tv.startswith("#"):
                    tp = resolve_tex(tv)
                    if tp is not None and not tp.exists():
                        errors.append(f"{jf}: missing texture '{tv}' -> {tp}")
                    elif tp is not None and is_3d and not is_overlay and tk == "0":
                        with Image.open(tp) as im_chk:
                            if im_chk.size != (128, 128):
                                errors.append(f"{jf}: expected 128x128 1:1 atlas, got {im_chk.size} at {tp}")
            for idx, el in enumerate(doc.get("elements", [])):
                for key in ("from", "to"):
                    vec = el.get(key, [])
                    if len(vec) != 3 or any(not (-16.0 <= float(v) <= 32.0) for v in vec):
                        errors.append(f"{jf} el[{idx}].{key} out of [-16, 32]: {vec}")
                for fn, fd in el.get("faces", {}).items():
                    uv = fd.get("uv", [])
                    if uv and (len(uv) != 4 or any(not (0.0 <= float(v) <= 16.0) for v in uv)):
                        errors.append(f"{jf} el[{idx}].faces.{fn}.uv out of [0, 16]: {uv}")
        except Exception as e:
            errors.append(f"{jf}: invalid JSON: {e}")

    # 3. Validate particles/*.json
    for jf in sorted(PARTICLES_DIR.rglob("*.json")):
        counts["particles_json"] += 1
        try:
            doc = json.loads(jf.read_text(encoding="utf-8"))
            texs = doc.get("textures", [])
            if not texs:
                errors.append(f"{jf}: empty 'textures' list")
            for tref in texs:
                ns, rel = tref.split(":", 1) if ":" in tref else (MODID, tref)
                if ns == MODID:
                    tp = TEX_PARTICLE_DIR / f"{rel}.png"
                    if not tp.exists():
                        errors.append(f"{jf}: missing particle frame '{tref}' -> {tp}")
        except Exception as e:
            errors.append(f"{jf}: invalid JSON: {e}")

    # 4. Validate vfx/*.json
    for jf in sorted(VFX_DIR.rglob("*.json")):
        counts["vfx_json"] += 1
        try:
            doc = json.loads(jf.read_text(encoding="utf-8"))
            for em in doc.get("emitters", []):
                pref = em.get("particle", "")
                if pref.startswith(f"{MODID}:"):
                    pid = pref.split(":", 1)[1]
                    if not (PARTICLES_DIR / f"{pid}.json").exists():
                        errors.append(f"{jf}: missing particle definition '{pref}'")
            for block_k in ("slash_arc", "telegraph", "beam", "shield"):
                blk = doc.get(block_k)
                if isinstance(blk, dict):
                    for k, v in blk.items():
                        if k.endswith("texture") and isinstance(v, str) and v.startswith(f"{MODID}:"):
                            tp = resolve_tex(v)
                            if tp is not None and not tp.exists():
                                errors.append(f"{jf}: missing VFX texture '{v}' -> {tp}")
        except Exception as e:
            errors.append(f"{jf}: invalid JSON: {e}")

    # 5. Validate all .png.mcmeta files
    for mf in sorted(RES_ROOT.rglob("*.mcmeta")):
        counts["mcmeta_json"] += 1
        try:
            json.loads(mf.read_text(encoding="utf-8"))
        except Exception as e:
            errors.append(f"{mf}: invalid .mcmeta JSON: {e}")

    # 6. Count all PNGs owned by assets-pack
    for sub in (TEX_ITEM_DIR, TEX_ITEM3D_DIR, TEX_GUI_DIR, TEX_VFX_DIR, TEX_PARTICLE_DIR):
        if sub.exists():
            counts["textures_png"] += sum(1 for _ in sub.rglob("*.png"))

    # 7. Cross-check against datapack if @datapack-architect has already landed data/realmbridge/rpg/!
    dp_root = REPO_ROOT / "src" / "main" / "resources" / "data" / MODID / "rpg"
    if dp_root.exists():
        # Check items/templates & items/gems -> assets/realmbridge/items/<item_model>.json
        for sub_dir in (dp_root / "items" / "templates", dp_root / "items" / "gems"):
            if sub_dir.exists():
                for jf in sorted(sub_dir.glob("*.json")):
                    doc = json.loads(jf.read_text(encoding="utf-8"))
                    im = doc.get("item_model") or doc.get("id")
                    if im and not (ITEMS_DIR / f"{im}.json").exists():
                        errors.append(f"[DATAPACK SYNC] {jf.name}: missing assets/items/{im}.json")
        # Check skills & mob affixes -> vfx/<vfx_id>.json & skill icons
        sk_dir = dp_root / "skills"
        if sk_dir.exists():
            for jf in sorted(sk_dir.glob("*.json")):
                doc = json.loads(jf.read_text(encoding="utf-8"))
                vid = doc.get("vfx_id")
                if vid and not (VFX_DIR / f"{vid}.json").exists():
                    errors.append(f"[DATAPACK SYNC] {jf.name}: missing assets/vfx/{vid}.json")
                ico = doc.get("icon")
                if ico and ico.startswith("skill_") and not (TEX_GUI_DIR / "skill" / f"{ico}.png").exists():
                    errors.append(f"[DATAPACK SYNC] {jf.name}: missing gui/sprites/skill/{ico}.png")
        af_dir = dp_root / "mobs" / "affixes"
        if af_dir.exists():
            for jf in sorted(af_dir.glob("*.json")):
                doc = json.loads(jf.read_text(encoding="utf-8"))
                vid = doc.get("vfx_id")
                if vid and not (VFX_DIR / f"{vid}.json").exists():
                    errors.append(f"[DATAPACK SYNC] {jf.name}: missing assets/vfx/{vid}.json")
        cls_dir = dp_root / "classes"
        if cls_dir.exists():
            for jf in sorted(cls_dir.glob("*.json")):
                doc = json.loads(jf.read_text(encoding="utf-8"))
                ico = doc.get("icon")
                if ico and ico.startswith("class_") and not (TEX_GUI_DIR / "class" / f"{ico}.png").exists():
                    errors.append(f"[DATAPACK SYNC] {jf.name}: missing gui/sprites/class/{ico}.png")

    return (len(errors) == 0), counts, errors


def main() -> int:
    only_3d = "--only-3d" in sys.argv[1:]
    if only_3d:
        print("[Wave 3 --only-3d] Rebuilding all 51 3D Weapons/Offhands/Bow Pulls/Relics (128x128 1:1) & 135 Overlays ...")
        rendered_3d, ov_textures = build_all_3d_weapons_and_items(write_items_json=False)
        print(f"      -> 3D base/pull/relic models rebuilt: {len(rendered_3d)} (all 51 models + 135 overlays)")
        print("[Wave 3] Generating High-Res 3D Weapons Sheet & 12-Panel Hero Close-Up QA Sheet ...")
        sheet_paths = build_weapons_3d_sheets(rendered_3d, ov_textures)
        for k, p in sheet_paths.items():
            print(f"      -> {k}: {p}")
        print("[Wave 3] Running Strict 100% JSON, 128x128 Atlas, '0'+'particle' & Datapack Integrity Validation ...")
        ok, counts, errors = validate_all_assets()
        print("      Asset Counts:", json.dumps(counts, indent=2))
        if not ok:
            print(f"      [FAIL] Found {len(errors)} validation errors:")
            for e in errors[:40]:
                print("       -", e)
            return 1
        print("      [PASS] 0 validation errors! All 51 128x128 3D models & 135 overlays verified.")
        return 0

    print("[1/6] Building V1 3D Weapons, Offhands, 3-Stage Bow Pulls, Relics, Overlays & items/*.json ...")
    rendered_3d, ov_textures = build_all_3d_weapons_and_items(write_items_json=True)
    print(f"      -> 3D base/pull/relic renders ready: {len(rendered_3d)}")

    print("[2/6] Building Unified 32x32 Hand-Crafted 2D Icon Pack (Weapons, Armors, Accessories, Relics, 56 Gems, Mats, 52 Skills, 42 Classes) ...")
    icon_sheets = build_all_2d_icons()
    total_icons = sum(len(v) for v in icon_sheets.values())
    print(f"      -> 32x32 icons generated: {total_icons}")

    print("[3/6] Building Star-Mist GUI Nine-Slice Sprites, 5 Rarity Frames, HUD/Boss Bars & 10-Slot Watermarks ...")
    gui_imgs = build_all_gui_sprites()
    print(f"      -> GUI sprites generated: {len(gui_imgs)}")

    print("[4/6] Building Action Combat VFX Textures (13 Telegraphs, 7 Slash Arcs, 6 Beams/Shields), 11x8 Particles & 69 vfx/*.json ...")
    vfx_imgs = build_all_vfx_textures()
    particle_frames = build_all_particles()
    vfx_ids = build_all_vfx_recipes()
    print(f"      -> VFX textures: {len(vfx_imgs)}, Particle types: {len(particle_frames)} (88 frames), VFX recipes: {len(vfx_ids)}")

    print("[5/6] Generating High-Resolution Visual QA Contact Sheets ...")
    sheet_paths = build_contact_sheets(rendered_3d, ov_textures, icon_sheets, gui_imgs, vfx_imgs, particle_frames)
    for k, p in sheet_paths.items():
        print(f"      -> {k}: {p}")

    print("[6/6] Running Strict 100% JSON & Reference Integrity Validation ...")
    ok, counts, errors = validate_all_assets()
    print("      Asset Counts:", json.dumps(counts, indent=2))
    if not ok:
        print(f"      [FAIL] Found {len(errors)} validation errors:")
        for e in errors[:40]:
            print("       -", e)
        return 1
    print("      [PASS] 0 validation errors! All JSONs, bounds, UVs, textures, particles & VFX recipes verified.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
