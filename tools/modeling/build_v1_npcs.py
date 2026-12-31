#!/usr/bin/env python3
"""
build_v1_npcs.py — Wave 4 Cataclysm / Mowzie's Mobs Hand-Crafted 64x64 Dual-Layer NPC Skin Generator
& 3D Player-Model Preview Renderer for RealmBridge RPG (MC 26.1.2 / NeoForge 26.1.2).

Generates ALL 9 custom NPC skins directly to:
  src/main/resources/assets/realmbridge/textures/entity/npc/npc_*.png

Reads `data/realmbridge/rpg/npcs/profiles/*.json` to guarantee 100% exact filename & `slim_arms`
(wide 4px vs slim 3px arm UV) alignment with the datapack and `RpgNpcRenderer.java`.

Design rules:
  - Imports `cataclysm_pixel_art.py` discrete 5-6 stop hue-shifted palettes (ZERO smooth blur,
    ZERO crushed pure-black armor, ZERO baked smooth gradients).
  - Strict cultural purity: Western Gothic / Eastern Daoist-Bamboo / Dual-Realm Hybrid
    (ZERO Western crosses on Eastern or Hybrid NPCs!).
  - Full dual-layer 64x64 RGBA skins: opaque base body + crisp binary-alpha (0 / 255) 2nd-layer
    overlays (`hat`, `jacket`, `right_sleeve`, `left_sleeve`, `right_pants`, `left_pants`).
  - Renders a full 3D front+back Z-buffer showcase gallery (`assets/models/npcs/previews/v1_npcs_gallery.png`)
    modeling exact vanilla `ModelLayers.PLAYER` / `ModelLayers.PLAYER_SLIM` dimensions & overlay inflation.
"""

from __future__ import annotations

import json
import math
import pathlib
import shutil
import sys
from typing import Callable, Dict, List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFont

# Import shared Cataclysm pixel-art material engine (READ-ONLY shared library)
SCRIPT_DIR = pathlib.Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from cataclysm_pixel_art import (  # noqa: E402
    BAYER2,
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
    RGB,
    hex_rgb,
    palette_arr,
)

REPO_ROOT = SCRIPT_DIR.parent.parent
PROFILES_DIR = REPO_ROOT / "src/main/resources/data/realmbridge/rpg/npcs/profiles"
OUT_TEX_DIR = REPO_ROOT / "src/main/resources/assets/realmbridge/textures/entity/npc"
PREVIEW_DIR = REPO_ROOT / "assets/models/npcs/previews"
BRAIN_OVERVIEW_DST = pathlib.Path(
    r"C:\Users\natsu\.gemini\antigravity\brain\3c84aa9d-1a69-46f9-9fb6-676c5644cf35\v1_npcs_gallery.png"
)


# =============================================================================
# 1. Calibrated 5-6 Stop Hue-Shifted NPC Palettes (MC 26.1.2 Daylight Tested)
# =============================================================================

# Human Skin Tones (Warm peach -> cool rose-umber shadow, never muddy gray!)
SKIN_FAIR   = palette_arr(["#7C4B3E", "#A66A54", "#CE8E6F", "#E9B390", "#FBD0B0"])
SKIN_WARM   = palette_arr(["#6A3D2F", "#945A44", "#BC7C5D", "#DBA07C", "#F2BE9C"])
SKIN_TAN    = palette_arr(["#562F24", "#7C4735", "#A4644B", "#C58565", "#DFA482"])
SKIN_PALE   = palette_arr(["#6E5462", "#967682", "#BD9CA3", "#DFC2C4", "#F5E2E0"])

# Hair & Beard Palettes
HAIR_BLONDE = palette_arr(["#5C3B1E", "#8A5E2C", "#B88642", "#DFB364", "#F7DC94"])
HAIR_SILVER = palette_arr(["#3C4658", "#627088", "#90A0B8", "#C2D0E2", "#EAF2FA"])
HAIR_JADE_S = palette_arr(["#2B4648", "#4D7272", "#7AA29E", "#AED0C8", "#DFF2EC"])
HAIR_DARK   = palette_arr(["#161420", "#282436", "#3E3952", "#5A5472", "#7C7696"])
HAIR_BROWN  = palette_arr(["#241410", "#42241A", "#683C28", "#8E573C", "#B67C5A"])
HAIR_AUBURN = palette_arr(["#3A1414", "#68241E", "#963A2A", "#C25A3E", "#E68864"])
HAIR_SANDY  = palette_arr(["#442A1C", "#6E462A", "#98663E", "#BF8A58", "#DFB27E"])
HAIR_SALT   = palette_arr(["#242834", "#40485A", "#646F84", "#909CB0", "#C0CAD8"])

# Bespoke Outfit & Armor Palettes (strictly 5-6 discrete hue-shifted stops!)
PAL_PALADIN_STEEL   = palette_arr(["#1B2336", "#2C3956", "#44577E", "#647DA8", "#8FA8D0", "#C8DAF2"])
PAL_MOON_SILK       = palette_arr(["#344256", "#586B84", "#869CB2", "#BACBD9", "#E6EFF6", "#F8FCFF"])
PAL_MERCHANT_TEAL   = palette_arr(["#102B34", "#1B4854", "#2B6D78", "#44969E", "#72C4C4", "#B2EAE6"])
PAL_CREAM_BLOUSE    = palette_arr(["#6A5248", "#967A68", "#C2A68E", "#E2CCB4", "#F7EBD8"])
PAL_ROYAL_LILAC     = palette_arr(["#221438", "#3D2464", "#5E3B94", "#8862C2", "#B896EA", "#E2D0FF"])
PAL_HERALD_COAT     = palette_arr(["#241C18", "#3E2F26", "#5E4738", "#82644E", "#AC8A6C"])
PAL_HERALD_SLATE    = palette_arr(["#182230", "#2A3A50", "#425874", "#627C9A", "#8CA6C2"])
PAL_PATROL_GREEN    = palette_arr(["#10221A", "#1C3B2A", "#2C5A3E", "#447E56", "#6EA87A"])
PAL_BAMBOO_ROBE     = palette_arr(["#162A22", "#264838", "#3D6E52", "#5D9670", "#8AC096", "#C2E6C6"])
PAL_BAMBOO_HAT      = palette_arr(["#3C2814", "#664620", "#966B32", "#C4954A", "#E6C174", "#FAF0B2"])
PAL_MIST_SLEEVE     = palette_arr(["#284244", "#466C6C", "#6E9A96", "#9EC6BE", "#D4ECE4"])
PAL_OBSIDIAN_AMETH  = palette_arr(["#151126", "#261E44", "#3E316A", "#5E4C96", "#8876C2", "#BEB0EB"])
PAL_STARLIGHT_TRIM  = palette_arr(["#243E5C", "#3E6F9E", "#64A8D8", "#9CD8FA", "#E4F8FF"])
PAL_FORGE_SOOT      = palette_arr(["#181822", "#2B2C3A", "#434558", "#62657C", "#8A8EA6"])
PAL_PARCHMENT       = palette_arr(["#6A5234", "#98794E", "#C8A670", "#E8CE9A", "#FAF0CC"])


# =============================================================================
# 2. Exact Standard MC 64x64 Dual-Layer Skin UV Map Canvas
# =============================================================================

class SkinCanvas:
    """
    64x64 RGBA Minecraft Player Skin Canvas supporting both Wide (4px) and Slim (3px) arms.
    Provides exact Box-UV face accessors for all 12 boxes (6 base + 6 overlay) with strict
    bounds clamping and zero accidental bleed between adjacent UV regions!
    """

    def __init__(self, slim: bool = False):
        self.slim = slim
        self.arm_w = 3 if slim else 4
        self.img = np.zeros((64, 64, 4), dtype=np.uint8)

    def _box_rects(self, u: int, v: int, w: int, h: int, d: int) -> Dict[str, Tuple[int, int, int, int]]:
        """
        Standard MC Box-UV face rects (x0, y0, fw, fh):
          - right: -X face (character's right / viewer's left on front)
          - front: -Z face (facing viewer)
          - left : +X face (character's left / viewer's right on front)
          - back : +Z face (back)
          - top  : +Y face (y=0 back, y=d-1 front)
          - bot  : -Y face
        """
        return {
            "top":   (u + d,           v,     w, d),
            "bot":   (u + d + w,       v,     w, d),
            "right": (u,               v + d, d, h),
            "front": (u + d,           v + d, w, h),
            "left":  (u + d + w,       v + d, d, h),
            "back":  (u + 2 * d + w,   v + d, w, h),
        }

    def part_rects(self, part: str) -> Dict[str, Tuple[int, int, int, int]]:
        aw = self.arm_w
        table = {
            "head":         (0,  0,  8, 8,  8),
            "hat":          (32, 0,  8, 8,  8),
            "body":         (16, 16, 8, 12, 4),
            "jacket":       (16, 32, 8, 12, 4),
            "right_leg":    (0,  16, 4, 12, 4),
            "right_pants":  (0,  32, 4, 12, 4),
            "left_leg":     (16, 48, 4, 12, 4),
            "left_pants":   (0,  48, 4, 12, 4),
            "right_arm":    (40, 16, aw, 12, 4),
            "right_sleeve": (40, 32, aw, 12, 4),
            "left_arm":     (32, 48, aw, 12, 4),
            "left_sleeve":  (48, 48, aw, 12, 4),
        }
        u, v, w, h, d = table[part]
        return self._box_rects(u, v, w, h, d)

    def face_view(self, part: str, face: str) -> np.ndarray:
        x0, y0, fw, fh = self.part_rects(part)[face]
        return self.img[y0:y0 + fh, x0:x0 + fw]

    def set(self, part: str, face: str, x: int, y: int, col, alpha: int = 255) -> None:
        v = self.face_view(part, face)
        fh, fw = v.shape[:2]
        if 0 <= x < fw and 0 <= y < fh:
            v[y, x, 0] = int(col[0])
            v[y, x, 1] = int(col[1])
            v[y, x, 2] = int(col[2])
            v[y, x, 3] = int(alpha)

    def clear(self, part: str, face: str, x: int, y: int) -> None:
        v = self.face_view(part, face)
        fh, fw = v.shape[:2]
        if 0 <= x < fw and 0 <= y < fh:
            v[y, x] = (0, 0, 0, 0)

    def rect(self, part: str, face: str, x0: int, y0: int, x1: int, y1: int, col, alpha: int = 255) -> None:
        v = self.face_view(part, face)
        fh, fw = v.shape[:2]
        xa, xb = max(0, x0), min(fw, x1)
        ya, yb = max(0, y0), min(fh, y1)
        if xb > xa and yb > ya:
            v[ya:yb, xa:xb, 0] = int(col[0])
            v[ya:yb, xa:xb, 1] = int(col[1])
            v[ya:yb, xa:xb, 2] = int(col[2])
            v[ya:yb, xa:xb, 3] = int(alpha)

    def fill_face(self, part: str, face: str, col, alpha: int = 255) -> None:
        v = self.face_view(part, face)
        v[..., 0] = int(col[0])
        v[..., 1] = int(col[1])
        v[..., 2] = int(col[2])
        v[..., 3] = int(alpha)

    def fill_part(self, part: str, col, alpha: int = 255) -> None:
        for face in ("top", "bot", "right", "front", "left", "back"):
            self.fill_face(part, face, col, alpha)

    def band_wrap(
        self,
        part: str,
        y0: int,
        y1: int,
        col,
        *,
        faces: Sequence[str] = ("front", "right", "left", "back"),
        alpha: int = 255,
    ) -> None:
        for f in faces:
            v = self.face_view(part, f)
            fw = v.shape[1]
            self.rect(part, f, 0, y0, fw, y1, col, alpha)

    def to_image(self) -> Image.Image:
        return Image.fromarray(self.img, "RGBA")


# =============================================================================
# 3. Reusable Cataclysm Micro-Pixel Painters for 64x64 Skins (1px Precision!)
# =============================================================================

def paint_skin_plate(
    cv: SkinCanvas,
    part: str,
    face: str,
    pal: np.ndarray,
    *,
    y0: int = 0,
    y1: Optional[int] = None,
    x0: int = 0,
    x1: Optional[int] = None,
    rivets: bool = False,
    seams: Sequence[int] = (),
    sheen: bool = True,
    nicks: bool = False,
) -> None:
    """Discrete 5/6-stop Cataclysm forged armor plate with 45° diagonal sheen, crisp seams & rivets."""
    v = cv.face_view(part, face)
    fh, fw = v.shape[:2]
    xa = max(0, x0)
    xb = fw if x1 is None else min(fw, x1)
    ya = max(0, y0)
    yb = fh if y1 is None else min(fh, y1)
    pw, ph = xb - xa, yb - ya
    if pw <= 0 or ph <= 0:
        return
    n = len(pal)
    hi = min(n - 2, 4)
    lit = min(n - 2, 3)
    mid = min(n - 3, 2)
    for ly in range(ph):
        for lx in range(pw):
            idx = mid
            if sheen and pw >= 3 and ph >= 4:
                d = (lx + ly) / float(max(1, pw + ph - 2))
                if 0.18 <= d <= 0.42:
                    idx = lit
                elif d >= 0.78:
                    idx = 1
            if ly == 0:
                idx = hi if (pw >= 4 and 0 < lx < pw - 1) else lit
            elif ly == ph - 1:
                idx = 0
            elif lx == pw - 1 and pw >= 3:
                idx = min(idx, 1)
            cv.set(part, face, xa + lx, ya + ly, pal[min(n - 1, max(0, idx))])
    for sy in seams:
        if ya < sy < yb - 1:
            for x in range(xa, xb):
                cv.set(part, face, x, sy, pal[0])
                if sy + 1 < yb:
                    cv.set(part, face, x, sy + 1, pal[lit])
    if rivets and pw >= 6 and ph >= 6:
        for rx in (xa + 1, xb - 2):
            for ry in (ya + 1, yb - 3):
                cv.set(part, face, rx, ry, pal[n - 1])
                cv.set(part, face, rx, ry + 1, pal[0])
    if nicks and pw >= 6 and ph >= 6:
        cv.set(part, face, xa + pw // 3, ya + ph // 2, pal[0])
        cv.set(part, face, xa + pw // 3 + 1, ya + ph // 2, pal[hi])


def paint_gold_trim(
    cv: SkinCanvas,
    part: str,
    face: str,
    pal: np.ndarray,
    x0: int,
    y0: int,
    x1: int,
    y1: int,
    *,
    verdigris: bool = False,
) -> None:
    """High-contrast S-curve metallic antique gold / aged bronze band on 64x64 skin."""
    v = cv.face_view(part, face)
    fh, fw = v.shape[:2]
    xa, xb = max(0, x0), min(fw, x1)
    ya, yb = max(0, y0), min(fh, y1)
    n = len(pal)
    for y in range(ya, yb):
        for x in range(xa, xb):
            phase = (x * 2 + y) % 6
            if phase == 0:
                idx = 1
            elif phase in (1, 2):
                idx = min(n - 2, 3)
            elif phase == 3:
                idx = min(n - 1, 4)
            elif phase == 4:
                idx = min(n - 1, 5)
            else:
                idx = 2
            if yb - ya >= 2 and y == yb - 1:
                idx = min(idx, 1)
            cv.set(part, face, x, y, pal[idx])
    if verdigris and (xb - xa) >= 4 and (yb - ya) >= 2:
        cv.set(part, face, xa + 1, yb - 1, CAT_VERDIGRIS_PATINA)
        if xb - xa >= 6:
            cv.set(part, face, xb - 2, yb - 1, CAT_VERDIGRIS_PATINA)


def paint_bayer_cloth(
    cv: SkinCanvas,
    part: str,
    face: str,
    pal: np.ndarray,
    *,
    y0: int = 0,
    y1: Optional[int] = None,
    x0: int = 0,
    x1: Optional[int] = None,
    pleat_period: float = 3.0,
) -> None:
    """Crisp vertical Bayer-dithered cloth pleats (zero smooth blur!)."""
    v = cv.face_view(part, face)
    fh, fw = v.shape[:2]
    xa = max(0, x0)
    xb = fw if x1 is None else min(fw, x1)
    ya = max(0, y0)
    yb = fh if y1 is None else min(fh, y1)
    n = len(pal)
    ph = max(1, yb - ya)
    for y in range(ya, yb):
        grav = 0.14 * ((y - ya) / float(max(1, ph - 1)))
        for x in range(xa, xb):
            wave = 0.52 + 0.36 * math.sin((x - xa) * (math.pi / max(1.5, pleat_period)) + 0.5) - grav
            scaled = max(0.02, min(0.98, wave)) * (n - 1)
            bi = int(math.floor(scaled))
            frac = scaled - bi
            idx = min(n - 1, bi + (1 if frac > float(BAYER2[y & 1, x & 1]) else 0))
            cv.set(part, face, x, y, pal[idx])


def paint_bamboo_weave(
    cv: SkinCanvas,
    part: str,
    face: str,
    pal: np.ndarray,
    *,
    y0: int = 0,
    y1: Optional[int] = None,
    x0: int = 0,
    x1: Optional[int] = None,
) -> None:
    """Hand-crafted diagonal Eastern bamboo-weave texture (for Qinglan Hermit robe & hat!)."""
    v = cv.face_view(part, face)
    fh, fw = v.shape[:2]
    xa = max(0, x0)
    xb = fw if x1 is None else min(fw, x1)
    ya = max(0, y0)
    yb = fh if y1 is None else min(fh, y1)
    n = len(pal)
    for y in range(ya, yb):
        for x in range(xa, xb):
            p = (x + y * 2) % 4
            if p == 0:
                idx = 1
            elif p == 1:
                idx = 2
            elif p == 2:
                idx = min(n - 2, 3)
            else:
                idx = 2
            if y == ya:
                idx = min(n - 1, idx + 1)
            elif y == yb - 1:
                idx = max(0, idx - 1)
            cv.set(part, face, x, y, pal[idx])


def paint_stitched_leather(
    cv: SkinCanvas,
    part: str,
    face: str,
    pal: np.ndarray,
    *,
    y0: int = 0,
    y1: Optional[int] = None,
    x0: int = 0,
    x1: Optional[int] = None,
    stitch_col: Optional[RGB] = None,
) -> None:
    """Warm rugged hand-stitched leather with subtle edge stitching & depth."""
    v = cv.face_view(part, face)
    fh, fw = v.shape[:2]
    xa = max(0, x0)
    xb = fw if x1 is None else min(fw, x1)
    ya = max(0, y0)
    yb = fh if y1 is None else min(fh, y1)
    n = len(pal)
    for y in range(ya, yb):
        for x in range(xa, xb):
            idx = 2
            if y == ya:
                idx = min(n - 1, 3)
            elif y == yb - 1:
                idx = 0
            elif x == xa or x == xb - 1:
                idx = 1
            elif (x + y) % 5 == 0:
                idx = 3
            elif (x * 3 + y) % 7 == 0:
                idx = 1
            cv.set(part, face, x, y, pal[idx])
    if stitch_col is not None and (xb - xa) >= 4 and (yb - ya) >= 4:
        for y in range(ya + 1, yb - 1, 2):
            cv.set(part, face, xa, y, stitch_col)
            cv.set(part, face, xb - 1, y, stitch_col)


def paint_base_head_and_face(
    cv: SkinCanvas,
    skin: np.ndarray,
    hair: np.ndarray,
    eye_col: RGB,
    *,
    brow_col: Optional[RGB] = None,
    eye_hi: RGB = (242, 248, 255),
    mouth_col: Optional[RGB] = None,
    beard_style: str = "none",  # none | trimmed | full_sage | braided | stubble | hermit_wisps
    beard_pal: Optional[np.ndarray] = None,
    blush: bool = False,
    scar: bool = False,
    hair_fringe: str = "swept",  # swept | parted | cropped | daoist | hooded
    female_eyes: bool = False,
) -> None:
    """
    Paints an expressive, unmistakable Cataclysm RPG character head & face (8x8 base + hair back/sides).
    Zero flat single-color Steve faces: sculpted brow shadow, nose-bridge highlight, cheek volume,
    expressive eyes with crisp catchlight, and tailored hair/beard!
    """
    b_col = brow_col if brow_col is not None else tuple(int(c) for c in hair[1])
    b_pal = beard_pal if beard_pal is not None else hair

    # 1. Base skin volume on front face & neck/chin bottom
    cv.fill_face("head", "bot", skin[1])
    cv.rect("head", "bot", 1, 1, 7, 7, skin[2])
    for y in range(8):
        for x in range(8):
            idx = 3 if (2 <= x <= 5 and 2 <= y <= 5) else 2
            if y == 7:
                idx = 1
            elif x in (0, 7) and y >= 3:
                idx = 2
            elif (x, y) in ((3, 4), (4, 4), (3, 3), (4, 3)):
                idx = 4  # subtle nose-bridge / forehead catchlight
            cv.set("head", "front", x, y, skin[idx])

    # 2. Back, Top, and Side hair base (clean vertical hand-painted pixel-art hair strands — ZERO checkerboard!)
    for f in ("back", "right", "left"):
        for x in range(8):
            strand = (x * 3 + (1 if f == "right" else (2 if f == "left" else 0))) % 4
            col_base = 2 if strand in (0, 2) else (3 if strand == 1 else 1)
            for y in range(8):
                idx = col_base
                if y == 0:
                    idx = min(len(hair) - 1, col_base + 1)
                elif y in (1, 2) and strand in (1, 2):
                    idx = min(len(hair) - 1, col_base + 1)
                elif y == 6:
                    idx = max(0, col_base - 1)
                elif y == 7:
                    idx = 0 if (x % 3 == 0) else 1
                cv.set("head", f, x, y, hair[idx])
    # Top hair crown: smooth radial highlight (front-to-back hair parting!)
    for y in range(8):
        for x in range(8):
            dist = abs(x - 3.5) + abs(y - 3.5) * 0.6
            idx = 4 if (2 <= x <= 5 and 2 <= y <= 4 and (x + y) % 2 == 0) else (3 if dist < 3.2 else (2 if dist < 5.0 else 1))
            cv.set("head", "top", x, y, hair[min(len(hair) - 1, idx)])

    # Show ears & side-jaw skin on right/left faces
    for side_f, ear_x in (("right", 4), ("left", 3)):
        # Front half of cheek near face (x=5..7 on right face, x=0..2 on left face)
        if side_f == "right":
            cv.rect("head", side_f, 5, 3, 8, 8, skin[2])
            cv.rect("head", side_f, 6, 4, 8, 7, skin[3])
            cv.set("head", side_f, 5, 4, skin[1])  # ear recess
            cv.set("head", side_f, 5, 5, skin[3])  # ear lobe
        else:
            cv.rect("head", side_f, 0, 3, 3, 8, skin[2])
            cv.rect("head", side_f, 0, 4, 2, 7, skin[3])
            cv.set("head", side_f, 2, 4, skin[1])
            cv.set("head", side_f, 2, 5, skin[3])

    # 3. Front Hair Fringe
    if hair_fringe == "swept":
        for x in range(8):
            cv.set("head", "front", x, 0, hair[3 if x % 3 != 0 else 2])
            cv.set("head", "front", x, 1, hair[2 if x % 2 == 0 else 1])
        cv.set("head", "front", 0, 2, hair[1])
        cv.set("head", "front", 7, 2, hair[1])
        cv.set("head", "front", 1, 2, hair[2])
    elif hair_fringe == "parted":
        for x in range(8):
            cv.set("head", "front", x, 0, hair[3 if x in (2, 3, 5) else 2])
        for x in (0, 1, 2, 6, 7):
            cv.set("head", "front", x, 1, hair[2 if x in (1, 6) else 1])
        for y in (2, 3, 4):
            cv.set("head", "front", 0, y, hair[2 if y == 2 else 1])
            cv.set("head", "front", 7, y, hair[2 if y == 2 else 1])
    elif hair_fringe == "daoist":
        for x in range(8):
            cv.set("head", "front", x, 0, hair[3 if x in (3, 4) else 2])
            cv.set("head", "front", x, 1, hair[1 if x in (0, 7) else 2])
        cv.set("head", "front", 0, 2, hair[1])
        cv.set("head", "front", 7, 2, hair[1])
        cv.set("head", "front", 0, 3, hair[2])
        cv.set("head", "front", 7, 3, hair[2])
    elif hair_fringe == "cropped":
        for x in range(8):
            cv.set("head", "front", x, 0, hair[2 if x % 2 == 0 else 3])
            if x in (0, 1, 6, 7):
                cv.set("head", "front", x, 1, hair[1])
    elif hair_fringe == "hooded":
        for x in range(8):
            cv.set("head", "front", x, 0, hair[1])
            cv.set("head", "front", x, 1, hair[2 if 2 <= x <= 5 else 0])
        cv.set("head", "front", 0, 2, hair[0])
        cv.set("head", "front", 7, 2, hair[0])

    # 4. Expressive Eyes & Brows (Rows 3 & 4)
    cv.set("head", "front", 1, 3, b_col)
    cv.set("head", "front", 2, 3, b_col)
    cv.set("head", "front", 5, 3, b_col)
    cv.set("head", "front", 6, 3, b_col)

    if female_eyes:
        # Expressive 2-pixel-tall RPG eyes with bright sclera catchlight + dark lash corner
        cv.set("head", "front", 1, 4, eye_hi)
        cv.set("head", "front", 2, 4, eye_col)
        cv.set("head", "front", 5, 4, eye_col)
        cv.set("head", "front", 6, 4, eye_hi)
        cv.set("head", "front", 1, 3, tuple(max(0, int(c) - 25) for c in b_col))
        cv.set("head", "front", 6, 3, tuple(max(0, int(c) - 25) for c in b_col))
    else:
        cv.set("head", "front", 1, 4, eye_hi)
        cv.set("head", "front", 2, 4, eye_col)
        cv.set("head", "front", 5, 4, eye_col)
        cv.set("head", "front", 6, 4, eye_hi)

    if blush:
        cv.set("head", "front", 1, 5, (232, 148, 134))
        cv.set("head", "front", 6, 5, (232, 148, 134))

    # 5. Nose & Mouth
    cv.set("head", "front", 3, 5, skin[2])
    cv.set("head", "front", 4, 5, skin[2])
    m_col = mouth_col if mouth_col is not None else tuple(int(c) for c in skin[0])
    cv.set("head", "front", 3, 6, m_col)
    cv.set("head", "front", 4, 6, m_col)

    # 6. Battle Scar (Twilight Captain!)
    if scar:
        cv.set("head", "front", 1, 2, (158, 86, 78))
        cv.set("head", "front", 2, 5, (148, 76, 70))
        cv.set("head", "front", 1, 6, (168, 98, 88))

    # 7. Facial Hair / Beards
    if beard_style == "trimmed":
        for x in (1, 2, 5, 6):
            cv.set("head", "front", x, 7, b_pal[1])
        for x in (2, 3, 4, 5):
            cv.set("head", "front", x, 6, b_pal[2] if x in (2, 5) else m_col)
        cv.set("head", "front", 3, 7, b_pal[2])
        cv.set("head", "front", 4, 7, b_pal[2])
    elif beard_style == "stubble":
        for x in range(1, 7):
            cv.set("head", "front", x, 7, skin[1])
        cv.set("head", "front", 2, 6, skin[1])
        cv.set("head", "front", 5, 6, skin[1])
    elif beard_style == "full_sage":
        # Long flowing Daoist elder mustache + beard (continues on hat overlay & jacket!)
        for x in (1, 2, 5, 6):
            cv.set("head", "front", x, 5, b_pal[3])
        for x in range(1, 7):
            cv.set("head", "front", x, 6, b_pal[4 if x in (3, 4) else 2])
            cv.set("head", "front", x, 7, b_pal[3 if x in (2, 3, 4, 5) else 1])
    elif beard_style == "braided":
        # Sculpted veteran blacksmith mustache & braided beard (clean cheek breathing room at x=1,6!)
        for x in (2, 3, 4, 5):
            cv.set("head", "front", x, 5, b_pal[1 if x in (3, 4) else 2])
        cv.set("head", "front", 1, 6, b_pal[1])
        cv.set("head", "front", 2, 6, b_pal[2])
        cv.set("head", "front", 3, 6, m_col)
        cv.set("head", "front", 4, 6, m_col)
        cv.set("head", "front", 5, 6, b_pal[2])
        cv.set("head", "front", 6, 6, b_pal[1])
        for x in range(1, 7):
            cv.set("head", "front", x, 7, b_pal[2 if x in (2, 3, 4, 5) else 0])
    elif beard_style == "hermit_wisps":
        # Refined silver-jade sage beard wisps (Qinglan Hermit)
        for x in (2, 5):
            cv.set("head", "front", x, 6, b_pal[3])
        for x in (2, 3, 4, 5):
            cv.set("head", "front", x, 7, b_pal[4 if x in (3, 4) else 2])


def paint_boots(
    cv: SkinCanvas,
    leg_part: str,
    pants_part: str,
    boot_pal: np.ndarray,
    trim_pal: Optional[np.ndarray] = None,
    *,
    y_top: int = 8,
    metallic: bool = True,
    verdigris: bool = False,
) -> None:
    """Paints sturdy Cataclysm-grade boots on base leg + sculpted boot cuff on 2nd-layer pants."""
    for f in ("front", "back", "right", "left"):
        if metallic:
            paint_skin_plate(cv, leg_part, f, boot_pal, y0=y_top, y1=12, sheen=(f == "front"))
        else:
            paint_stitched_leather(cv, leg_part, f, boot_pal, y0=y_top, y1=12)
        # Toe cap highlight on front
        if f == "front":
            cv.rect(leg_part, f, 1, 10, 3, 11, boot_pal[min(len(boot_pal) - 1, 3)])
            cv.rect(leg_part, f, 0, 11, 4, 12, boot_pal[0])
        # 2nd-layer boot cuff rim
        if trim_pal is not None:
            paint_gold_trim(cv, pants_part, f, trim_pal, 0, y_top, 4, y_top + 1, verdigris=verdigris)
        else:
            cv.rect(pants_part, f, 0, y_top, 4, y_top + 1, boot_pal[min(len(boot_pal) - 1, 3)])
            cv.rect(pants_part, f, 0, y_top + 1, 4, y_top + 2, boot_pal[1])
    cv.fill_face(leg_part, "bot", boot_pal[0])


def paint_gloved_hand(
    cv: SkinCanvas,
    arm_part: str,
    sleeve_part: str,
    skin_pal: np.ndarray,
    glove_pal: Optional[np.ndarray],
    cuff_pal: Optional[np.ndarray],
    *,
    glove_start: int = 8,
    fingerless: bool = False,
    verdigris: bool = False,
) -> None:
    """Paints bare hands, armored gauntlets, or fingerless leather bracers with 2nd-layer cuff."""
    aw = cv.arm_w
    for f in ("front", "back", "right", "left"):
        fw = aw if f in ("front", "back") else 4
        if glove_pal is None:
            # Bare hand with shaded fingers
            cv.rect(arm_part, f, 0, glove_start, fw, 12, skin_pal[2])
            cv.rect(arm_part, f, 0, glove_start, fw, glove_start + 1, skin_pal[1])
            cv.rect(arm_part, f, 0, 11, fw, 12, skin_pal[1])
            if f == "front":
                cv.rect(arm_part, f, 1 if fw >= 4 else 0, glove_start + 1, fw - 1, 11, skin_pal[3])
        else:
            g_end = 10 if fingerless else 12
            paint_skin_plate(cv, arm_part, f, glove_pal, y0=glove_start, y1=g_end, sheen=(f == "front"))
            if fingerless:
                cv.rect(arm_part, f, 0, 10, fw, 12, skin_pal[2])
                if f == "front":
                    cv.rect(arm_part, f, 1 if fw >= 4 else 0, 10, fw - 1, 11, skin_pal[3])
        if cuff_pal is not None:
            paint_gold_trim(cv, sleeve_part, f, cuff_pal, 0, glove_start - 1, fw, glove_start + 1, verdigris=verdigris)
    cv.fill_face(arm_part, "bot", (glove_pal[1] if (glove_pal is not None and not fingerless) else skin_pal[1]))


# =============================================================================
# 4. All 9 Bespoke Cataclysm Pixel-Art NPC Skin Builders
# =============================================================================

def build_npc_western_mentor(slim: bool) -> Image.Image:
    """1. Grand Paladin Commander Roland — Slate-blue plate, antique gold trim, crimson tabard & cloak, crowned brow."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_FAIR, HAIR_BLONDE, eye_col=(48, 128, 212),
        beard_style="trimmed", hair_fringe="swept",
    )
    # 2nd-layer Hat: Paladin Antique-Gold Circlet Crown + Sapphire Center Gem + Sculpted Hair Locks
    for f in ("front", "right", "left", "back"):
        paint_gold_trim(cv, "hat", f, CAT_ANTIQUE_GOLD, 0, 1, 8, 2)
    # Crown peaked prongs on front & side temple guards
    for x in (1, 3, 4, 6):
        cv.set("hat", "front", x, 0, CAT_ANTIQUE_GOLD[5 if x in (3, 4) else 3])
    cv.set("hat", "front", 3, 1, CAT_SAPPHIRE[3])
    cv.set("hat", "front", 4, 1, CAT_SAPPHIRE[4])
    # Sculpted blonde bangs peeking cleanly beneath the golden crown!
    cv.set("hat", "front", 0, 2, HAIR_BLONDE[2])
    cv.set("hat", "front", 1, 2, HAIR_BLONDE[3])
    cv.set("hat", "front", 6, 2, HAIR_BLONDE[3])
    cv.set("hat", "front", 7, 2, HAIR_BLONDE[2])
    # Swept blonde hair volume on top/back/sides
    cv.rect("hat", "top", 1, 1, 7, 7, HAIR_BLONDE[3])
    cv.rect("hat", "top", 2, 2, 6, 6, HAIR_BLONDE[4])
    for x in range(1, 7):
        col_i = 3 if x % 2 == 0 else 2
        cv.set("hat", "back", x, 2, HAIR_BLONDE[col_i])
        cv.set("hat", "back", x, 3, HAIR_BLONDE[col_i])
        cv.set("hat", "back", x, 4, HAIR_BLONDE[2])
        cv.set("hat", "back", x, 5, HAIR_BLONDE[1])
    for sf in ("right", "left"):
        cv.rect("hat", sf, 2, 2, 6, 4, CAT_ANTIQUE_GOLD[2])
        cv.set("hat", sf, 3, 2, CAT_ANTIQUE_GOLD[4])

    # Base Body: Slate-Blue Forged Paladin Cuirass + Crimson Center Tabard + Gold Belt
    for f in ("front", "back", "right", "left"):
        paint_skin_plate(cv, "body", f, PAL_PALADIN_STEEL, rivets=(f == "front"), seams=(4, 8), nicks=(f == "back"))
    cv.fill_face("body", "top", PAL_PALADIN_STEEL[3])
    cv.fill_face("body", "bot", CAT_UNDER_IRON[1])
    # Gold gorget collar + crimson tabard front strip
    paint_gold_trim(cv, "body", "front", CAT_ANTIQUE_GOLD, 1, 0, 7, 2)
    paint_bayer_cloth(cv, "body", "front", CAT_CRIMSON_CLOTH, x0=2, x1=6, y0=2, y1=12, pleat_period=2.2)
    # Western Gothic gold sunburst cross-spear on chest tabard!
    for y in range(3, 8):
        cv.set("body", "front", 3, y, CAT_ANTIQUE_GOLD[4 if y == 4 else 3])
        cv.set("body", "front", 4, y, CAT_ANTIQUE_GOLD[5 if y == 4 else 3])
    cv.set("body", "front", 2, 4, CAT_ANTIQUE_GOLD[3])
    cv.set("body", "front", 5, 4, CAT_ANTIQUE_GOLD[3])
    # Gold Paladin Waist Belt
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_gold_trim(cv, "body", f, CAT_ANTIQUE_GOLD, 0, 9, fw, 11)
    cv.rect("body", "front", 3, 9, 5, 11, CAT_ANTIQUE_GOLD[5])
    cv.set("body", "front", 3, 10, CAT_SAPPHIRE[3])

    # 2nd-layer Jacket: Crimson Sanctuary Cloak Mantle (shoulders + full billowing back cape!) + Raised Belt Clasp
    for f in ("front", "right", "left"):
        fw = 8 if f == "front" else 4
        paint_bayer_cloth(cv, "jacket", f, CAT_CRIMSON_CLOTH, x0=0, x1=fw, y0=0, y1=3)
        paint_gold_trim(cv, "jacket", f, CAT_ANTIQUE_GOLD, 0, 2, fw, 3)
    # Clear front center opening so cuirass & sunburst shine cleanly!
    cv.rect("jacket", "front", 2, 0, 6, 3, (0, 0, 0), 0)
    cv.set("jacket", "front", 1, 1, CAT_ANTIQUE_GOLD[5])  # twin cape clasps
    cv.set("jacket", "front", 6, 1, CAT_ANTIQUE_GOLD[5])
    # Raised golden belt clasp & crimson tabard hem on jacket front
    paint_gold_trim(cv, "jacket", "front", CAT_ANTIQUE_GOLD, 2, 9, 6, 11)
    cv.rect("jacket", "front", 3, 11, 5, 12, CAT_CRIMSON_CLOTH[3])
    # Full pleated Crimson Paladin Cloak down the back with Gold Border & Gothic Spear Emblem!
    paint_bayer_cloth(cv, "jacket", "back", CAT_CRIMSON_CLOTH, x0=0, x1=8, y0=0, y1=12, pleat_period=2.5)
    paint_gold_trim(cv, "jacket", "back", CAT_ANTIQUE_GOLD, 0, 0, 1, 12)
    paint_gold_trim(cv, "jacket", "back", CAT_ANTIQUE_GOLD, 7, 0, 8, 12)
    paint_gold_trim(cv, "jacket", "back", CAT_ANTIQUE_GOLD, 0, 11, 8, 12)
    for y in range(2, 9):
        cv.set("jacket", "back", 3, y, CAT_ANTIQUE_GOLD[4 if y == 4 else 3])
        cv.set("jacket", "back", 4, y, CAT_ANTIQUE_GOLD[5 if y == 4 else 3])
    cv.set("jacket", "back", 2, 4, CAT_ANTIQUE_GOLD[4])
    cv.set("jacket", "back", 5, 4, CAT_ANTIQUE_GOLD[4])
    cv.fill_face("jacket", "top", CAT_CRIMSON_CLOTH[3])

    # Arms: Layered Slate-Blue Plate + Gold-Rimmed Sculpted Pauldrons on 2nd-layer Sleeves + Gauntlets
    for arm, slv in (("right_arm", "right_sleeve"), ("left_arm", "left_sleeve")):
        for f in ("front", "back", "right", "left"):
            paint_skin_plate(cv, arm, f, PAL_PALADIN_STEEL, y0=0, y1=8, seams=(4,))
        cv.fill_face(arm, "top", PAL_PALADIN_STEEL[4])
        paint_gloved_hand(cv, arm, slv, SKIN_FAIR, PAL_PALADIN_STEEL, CAT_ANTIQUE_GOLD, glove_start=8)
        # Sculpted Pauldron Cap on upper 2nd-layer sleeve
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            paint_skin_plate(cv, slv, f, PAL_PALADIN_STEEL, y0=0, y1=4)
            paint_gold_trim(cv, slv, f, CAT_ANTIQUE_GOLD, 0, 0, fw, 1)
            paint_gold_trim(cv, slv, f, CAT_ANTIQUE_GOLD, 0, 3, fw, 4)
        cv.fill_face(slv, "top", CAT_ANTIQUE_GOLD[4])

    # Legs: Dark Chain Under-Leggings + Crimson Cloak Back-Hem + Gilded Paladin Greaves & Boots
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_skin_plate(cv, leg, f, CAT_UNDER_IRON, y0=0, y1=8, seams=(4,))
            if f == "back":
                # Flowing crimson paladin cloak tail extending below waist!
                paint_bayer_cloth(cv, pnt, f, CAT_CRIMSON_CLOTH, y0=0, y1=5)
                paint_gold_trim(cv, pnt, f, CAT_ANTIQUE_GOLD, 0, 4, 4, 5)
            else:
                # Armored tasset thigh plates on upper 2nd-layer pants
                paint_skin_plate(cv, pnt, f, PAL_PALADIN_STEEL, y0=0, y1=4)
                paint_gold_trim(cv, pnt, f, CAT_ANTIQUE_GOLD, 0, 3, 4, 4)
        # Golden knee-guard on front 2nd layer
        paint_gold_trim(cv, pnt, "front", CAT_ANTIQUE_GOLD, 1, 5, 3, 7)
        paint_boots(cv, leg, pnt, PAL_PALADIN_STEEL, CAT_ANTIQUE_GOLD, y_top=7, metallic=True)
        cv.fill_face(leg, "top", CAT_UNDER_IRON[1])

    return cv.to_image()


def build_npc_eastern_mentor(slim: bool) -> Image.Image:
    """2. Taixu Daoist Sword Master Qingweizi — Moon-white & ink-indigo Bayer robe, jade sash, bronze Daoist crown (ZERO cross!)."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_FAIR, HAIR_SILVER, eye_col=(36, 138, 134),
        brow_col=tuple(int(c) for c in HAIR_SILVER[3]),
        beard_style="full_sage", beard_pal=HAIR_SILVER, hair_fringe="daoist",
    )
    # 2nd-layer Hat: Antique-Bronze Daoist Lotus Crown (道冠) + Horizontal Hairpin (玉簪) + Flowing Beard Layer
    paint_gold_trim(cv, "hat", "top", CAT_AGED_BRONZE, 2, 2, 6, 6, verdigris=True)
    cv.rect("hat", "top", 3, 3, 5, 5, CAT_JADE_EMIS[3])
    # Horizontal Daoist Hairpin sticking cleanly across top-front & sides!
    paint_gold_trim(cv, "hat", "front", CAT_AGED_BRONZE, 1, 0, 7, 2, verdigris=True)
    cv.rect("hat", "front", 3, 0, 5, 2, CAT_JADE_EMIS[2])
    cv.set("hat", "front", 3, 0, CAT_JADE_EMIS[4])
    for sf in ("right", "left"):
        paint_gold_trim(cv, "hat", sf, CAT_AGED_BRONZE, 2, 0, 6, 2, verdigris=True)
        cv.set("hat", sf, 4, 1, CAT_JADE_EMIS[3])
    paint_gold_trim(cv, "hat", "back", CAT_AGED_BRONZE, 2, 0, 6, 2, verdigris=True)
    # Flowing silver-white sage beard tuft & sideburns on hat overlay
    for x in (2, 3, 4, 5):
        cv.set("hat", "front", x, 6, HAIR_SILVER[4 if x in (3, 4) else 3])
        cv.set("hat", "front", x, 7, HAIR_SILVER[3 if x in (3, 4) else 2])
    cv.set("hat", "front", 0, 3, HAIR_SILVER[3])
    cv.set("hat", "front", 7, 3, HAIR_SILVER[3])

    # Base Body: Moon-White Bayer-Pleated Daoist Robe + Diagonal Cross-Collar (交领右衽) + Jade Belt Sash
    for f in ("front", "back", "right", "left"):
        paint_bayer_cloth(cv, "body", f, PAL_MOON_SILK, pleat_period=2.8)
    cv.fill_face("body", "top", PAL_MOON_SILK[4])
    cv.fill_face("body", "bot", CAT_EAST_BROCADE[1])
    # Diagonal Eastern Right-Over-Left Robe Lapel (交领右衽) in Ink-Indigo + Bronze Trim
    for step in range(6):
        lx = 1 + step
        ly = step
        if lx < 7 and ly < 8:
            cv.set("body", "front", lx, ly, CAT_EAST_BROCADE[2])
            if lx + 1 < 8:
                cv.set("body", "front", lx + 1, ly, CAT_AGED_BRONZE[3])
    for step in range(4):
        rx = 6 - step
        ry = step
        cv.set("body", "front", rx, ry, CAT_EAST_BROCADE[1])
    # Glowing Celadon-Jade Waist Sash + Antique-Bronze Cloud Clasp
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_skin_plate(cv, "body", f, CAT_JADE_LAMELLAR, y0=7, y1=9, sheen=(f == "front"))
        cv.rect( "body", f, 0, 9, fw, 10, CAT_EAST_BROCADE[1])
    paint_gold_trim(cv, "body", "front", CAT_AGED_BRONZE, 3, 7, 5, 9, verdigris=True)
    cv.set("body", "front", 4, 8, CAT_JADE_EMIS[3])

    # 2nd-layer Jacket: Flowing White Beard Tail + Ink-Indigo Cloud-Scroll Daoist Outer Stole & Back Taiji/Cloud Seal!
    # Sage beard tip resting on upper chest
    cv.rect("jacket", "front", 3, 0, 5, 2, HAIR_SILVER[4])
    cv.set("jacket", "front", 3, 2, HAIR_SILVER[3])
    cv.set("jacket", "front", 4, 2, HAIR_SILVER[3])
    # Twin ink-indigo stole lapels framing front robe + dangling jade tassel
    for y in range(0, 12):
        cv.set("jacket", "front", 0, y, CAT_EAST_BROCADE[2 if y % 3 != 0 else 3])
        cv.set("jacket", "front", 7, y, CAT_EAST_BROCADE[2 if y % 3 != 0 else 3])
        if y >= 2:
            cv.set("jacket", "front", 1, y, CAT_AGED_BRONZE[3 if y % 2 == 0 else 2])
            cv.set("jacket", "front", 6, y, CAT_AGED_BRONZE[3 if y % 2 == 0 else 2])
    # Dangling glowing jade belt pendant
    cv.set("jacket", "front", 3, 9, CAT_JADE_EMIS[3])
    cv.set("jacket", "front", 3, 10, CAT_JADE_EMIS[2])
    cv.set("jacket", "front", 3, 11, CAT_CINNABAR[3])
    # Back: Ink-Indigo Daoist Mantle with Eastern Cloud-Scroll Border + Glowing Jade Octagonal Bagua Seal (ZERO cross!)
    paint_bayer_cloth(cv, "jacket", "back", CAT_EAST_BROCADE, x0=0, x1=8, y0=0, y1=12, pleat_period=2.6)
    paint_gold_trim(cv, "jacket", "back", CAT_AGED_BRONZE, 0, 0, 1, 12, verdigris=True)
    paint_gold_trim(cv, "jacket", "back", CAT_AGED_BRONZE, 7, 0, 8, 12, verdigris=True)
    paint_gold_trim(cv, "jacket", "back", CAT_AGED_BRONZE, 0, 11, 8, 12, verdigris=True)
    # Octagonal Jade Cloud Ring on back
    for px, py in ((3, 2), (4, 2), (2, 3), (5, 3), (2, 4), (5, 4), (2, 5), (5, 5), (3, 6), (4, 6)):
        cv.set("jacket", "back", px, py, CAT_AGED_BRONZE[4])
    cv.set("jacket", "back", 3, 3, CAT_JADE_EMIS[4])
    cv.set("jacket", "back", 4, 3, CAT_JADE_EMIS[3])
    cv.set("jacket", "back", 3, 4, CAT_JADE_EMIS[2])
    cv.set("jacket", "back", 4, 4, PAL_MOON_SILK[5])
    cv.set("jacket", "back", 3, 5, PAL_MOON_SILK[4])
    cv.set("jacket", "back", 4, 5, CAT_JADE_EMIS[3])
    for sf in ("right", "left"):
        paint_bayer_cloth(cv, "jacket", sf, CAT_EAST_BROCADE, y0=0, y1=12)

    # Arms: Moon-White Robe Sleeves + Wide Cascading Ink-Indigo & Bronze Cloud Sleeves on 2nd Layer
    for arm, slv in (("right_arm", "right_sleeve"), ("left_arm", "left_sleeve")):
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            paint_bayer_cloth(cv, arm, f, PAL_MOON_SILK, y0=0, y1=9)
            # Wide flowing outer Daoist sleeve drape
            paint_bayer_cloth(cv, slv, f, CAT_EAST_BROCADE, y0=0, y1=3)
            paint_gold_trim(cv, slv, f, CAT_AGED_BRONZE, 0, 2, fw, 3, verdigris=True)
            paint_bayer_cloth(cv, slv, f, PAL_MOON_SILK, y0=5, y1=9)
            paint_gold_trim(cv, slv, f, CAT_AGED_BRONZE, 0, 8, fw, 9, verdigris=True)
            cv.rect(slv, f, 0, 7, fw, 8, CAT_JADE_LAMELLAR[3])
        cv.fill_face(arm, "top", PAL_MOON_SILK[4])
        cv.fill_face(slv, "top", CAT_EAST_BROCADE[3])
        paint_gloved_hand(cv, arm, slv, SKIN_FAIR, None, None, glove_start=9)

    # Legs: Flowing Moon-White & Ink-Indigo Layered Daoist Robe Skirts + Cloud-Toe Boots
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_bayer_cloth(cv, leg, f, PAL_MOON_SILK, y0=0, y1=9)
            paint_bayer_cloth(cv, pnt, f, CAT_EAST_BROCADE, y0=0, y1=8)
            paint_gold_trim(cv, pnt, f, CAT_AGED_BRONZE, 0, 7, 4, 8, verdigris=True)
        # Clear inner front split so moon-white inner robe pleats peek cleanly down the middle!
        inner_x0, inner_x1 = (2, 4) if leg == "right_leg" else (0, 2)
        cv.rect(pnt, "front", inner_x0, 0, inner_x1, 8, (0, 0, 0), 0)
        paint_boots(cv, leg, pnt, CAT_EAST_UNDER, CAT_AGED_BRONZE, y_top=9, metallic=False, verdigris=True)
        cv.fill_face(leg, "top", PAL_MOON_SILK[2])

    return cv.to_image()


def build_npc_forge_master(slim: bool) -> Image.Image:
    """3. Master Artificer Mohan — Heavy stitched leather forge apron w/ brass rivets, ember gauntlets, smith goggles & rugged beard."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_TAN, HAIR_DARK, eye_col=(224, 134, 42),
        beard_style="braided", beard_pal=HAIR_DARK, hair_fringe="cropped",
    )
    # 2nd-layer Hat: Brass-Rimmed Blacksmith Goggles on Forehead + Glowing Ember-Amber Lenses + Leather Strap
    for f in ("right", "left", "back"):
        paint_stitched_leather(cv, "hat", f, CAT_LEATHER, y0=1, y1=3)
    paint_gold_trim(cv, "hat", "back", CAT_ANTIQUE_GOLD, 3, 1, 5, 3)  # rear buckle
    # Twin brass goggle frames on front forehead (y=0..2)
    paint_gold_trim(cv, "hat", "front", CAT_ANTIQUE_GOLD, 0, 0, 8, 3)
    cv.rect("hat", "front", 3, 0, 5, 3, CAT_LEATHER[1])  # leather nose-bridge between lenses
    cv.set("hat", "front", 1, 1, CAT_EMBER[4])  # left amber glass lens
    cv.set("hat", "front", 2, 1, CAT_EMBER[5])
    cv.set("hat", "front", 5, 1, CAT_EMBER[4])  # right amber glass lens
    cv.set("hat", "front", 6, 1, CAT_EMBER[5])
    # Sculpted braided beard lower tip + brass beard-ring on bottom row of hat overlay (leaving mouth clean!)
    for x in (2, 3, 4, 5):
        cv.set("hat", "front", x, 7, HAIR_DARK[2 if x in (3, 4) else 1])
    cv.set("hat", "front", 3, 7, CAT_ANTIQUE_GOLD[4])  # gleaming brass beard-ring!

    # Base Body: Soot-Grey Forge Tunic + Crossed Leather Harness
    for f in ("front", "back", "right", "left"):
        paint_bayer_cloth(cv, "body", f, PAL_FORGE_SOOT, pleat_period=2.6)
    cv.fill_face("body", "top", PAL_FORGE_SOOT[3])
    cv.fill_face("body", "bot", CAT_LEATHER[0])
    # Open V-neck showing tanned forge chest
    cv.rect("body", "front", 3, 0, 5, 2, SKIN_TAN[2])
    cv.set("body", "front", 3, 0, SKIN_TAN[3])

    # 2nd-layer Jacket: Heavy Stitched Dark-Brown Leather Forge Apron + Brass Rivets + Tool Belt + Back Apron Straps
    paint_stitched_leather(cv, "jacket", "front", CAT_LEATHER, x0=1, x1=7, y0=1, y1=12, stitch_col=tuple(int(c) for c in CAT_LEATHER[4]))
    # Shoulder apron straps
    for sx in (1, 6):
        cv.set("jacket", "front", sx, 0, CAT_LEATHER[2])
        cv.set("jacket", "top", sx, 0, CAT_LEATHER[2])
        cv.set("jacket", "top", sx, 1, CAT_LEATHER[2])
        cv.set("jacket", "top", sx, 2, CAT_LEATHER[2])
        cv.set("jacket", "top", sx, 3, CAT_LEATHER[2])
    # Brass corner rivets + central Dual-Realm Forge Emblem (ember anvil diamond!)
    for rx, ry in ((1, 2), (6, 2), (1, 6), (6, 6)):
        cv.set("jacket", "front", rx, ry, CAT_ANTIQUE_GOLD[4])
    cv.set("jacket", "front", 3, 3, CAT_EMBER[4])
    cv.set("jacket", "front", 4, 3, CAT_EMBER[5])
    cv.set("jacket", "front", 3, 4, CAT_EMBER[3])
    cv.set("jacket", "front", 4, 4, CAT_EMBER[4])
    # Heavy Brass-Buckled Tool Belt wrapping around waist (y=7..9) with Forge Tongs & Rune Chisel!
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_stitched_leather(cv, "jacket", f, CAT_UNDER_IRON, y0=7, y1=9)
    paint_gold_trim(cv, "jacket", "front", CAT_ANTIQUE_GOLD, 3, 7, 5, 9)
    cv.set("jacket", "front", 1, 9, CAT_SILVER_BLADE[4])  # hanging forge chisel
    cv.set("jacket", "front", 1, 10, CAT_SILVER_BLADE[3])
    cv.set("jacket", "front", 6, 9, CAT_ANTIQUE_GOLD[3])  # bronze hammer-loop
    # Back X-straps of the leather forge apron
    for s in range(7):
        cv.set("jacket", "back", 1 + s, s, CAT_LEATHER[3 if s % 2 == 0 else 2])
        cv.set("jacket", "back", 6 - s, s, CAT_LEATHER[3 if s % 2 == 0 else 2])
    cv.rect("jacket", "back", 3, 3, 5, 5, CAT_ANTIQUE_GOLD[3])

    # Arms: Rolled-Up Soot Sleeves + Muscular Tanned Forearms + Ember-Glowing Obsidian Forge Gauntlets!
    for arm, slv in (("right_arm", "right_sleeve"), ("left_arm", "left_sleeve")):
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            # Rolled shirt sleeve at top
            paint_bayer_cloth(cv, arm, f, PAL_FORGE_SOOT, y0=0, y1=4)
            # Muscular tanned forearm
            cv.rect(arm, f, 0, 4, fw, 7, SKIN_TAN[2])
            if f == "front":
                cv.rect(arm, f, 1, 4, fw - 1, 7, SKIN_TAN[3])
            # Rolled sleeve cuff on 2nd-layer
            cv.rect(slv, f, 0, 3, fw, 4, PAL_FORGE_SOOT[4])
            # Heavy Forge Gauntlet on lower arm (y=7..12) with Glowing Molten Ember Veins!
            paint_skin_plate(cv, arm, f, CAT_DARK_STEEL, y0=7, y1=12, sheen=(f == "front"))
            paint_skin_plate(cv, slv, f, CAT_DARK_STEEL, y0=7, y1=10)
            paint_gold_trim(cv, slv, f, CAT_ANTIQUE_GOLD, 0, 7, fw, 8)
            # Heated molten ember glow seams on forge gauntlet knuckles & forearm plate!
            if f in ("front", "right", "left"):
                cv.set(slv, f, 1, 8, CAT_EMBER[4])
                cv.set(slv, f, 2 if fw >= 4 else 1, 9, CAT_EMBER[3])
                cv.set(arm, f, 1, 10, CAT_EMBER[5])
                if fw >= 4:
                    cv.set(arm, f, 2, 10, CAT_EMBER[4])
        cv.fill_face(arm, "top", PAL_FORGE_SOOT[3])
        cv.fill_face(arm, "bot", CAT_DARK_STEEL[1])

    # Legs: Heavy Apron Skirt Split on Front + Soot Work Trousers + Iron-Capped Blacksmith Boots
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_bayer_cloth(cv, leg, f, PAL_FORGE_SOOT, y0=0, y1=8)
            if f == "front":
                paint_stitched_leather(cv, pnt, f, CAT_LEATHER, y0=0, y1=5, stitch_col=tuple(int(c) for c in CAT_LEATHER[4]))
        paint_boots(cv, leg, pnt, CAT_LEATHER, CAT_ANTIQUE_GOLD, y_top=7, metallic=False)
        cv.fill_face(leg, "top", PAL_FORGE_SOOT[1])

    return cv.to_image()


def build_npc_supply_merchant(slim: bool) -> Image.Image:
    """4. Starwave Apothecary Su Liuli (SLIM 3px!) — Teal-gold vest, silk shawl, ruby potion & jade elixir belt, warm face."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_FAIR, HAIR_AUBURN, eye_col=(44, 152, 128),
        mouth_col=(196, 108, 102), blush=True, hair_fringe="parted", female_eyes=True,
    )
    # 2nd-layer Hat: Teal-Gold Velvet Merchant Beret / Hair-Ornaments + Framing Auburn Hair Locks
    for f in ("top", "back", "right", "left"):
        paint_bayer_cloth(cv, "hat", f, PAL_MERCHANT_TEAL, y0=0, y1=(8 if f == "top" else 3))
    paint_gold_trim(cv, "hat", "front", CAT_ANTIQUE_GOLD, 0, 0, 8, 2)
    paint_bayer_cloth(cv, "hat", "front", PAL_MERCHANT_TEAL, x0=1, x1=7, y0=0, y1=1)
    cv.set("hat", "front", 6, 1, CAT_CINNABAR[3])  # crimson hairpin blossom
    cv.set("hat", "front", 6, 0, CAT_ANTIQUE_GOLD[5])
    # Graceful framing auburn side-locks & clean vertical rear hair strands + golden hair ribbon
    for y in range(2, 7):
        cv.set("hat", "front", 0, y, HAIR_AUBURN[3 if y < 5 else 2])
        cv.set("hat", "front", 7, y, HAIR_AUBURN[3 if y < 5 else 2])
    for x in range(1, 7):
        col_i = 3 if x in (2, 3, 5) else 2
        for y in range(3, 8):
            cv.set("hat", "back", x, y, HAIR_AUBURN[max(1, col_i - (1 if y >= 6 else 0))])
    cv.rect("hat", "back", 3, 6, 5, 7, CAT_ANTIQUE_GOLD[4])  # hair tie ribbon

    # Base Body: Cream Silk Blouse + Tailored Teal-Jade & Gold Merchant Vest
    for f in ("front", "back", "right", "left"):
        paint_bayer_cloth(cv, "body", f, PAL_MERCHANT_TEAL, pleat_period=2.4)
    cv.fill_face("body", "top", PAL_CREAM_BLOUSE[4])
    cv.fill_face("body", "bot", PAL_MERCHANT_TEAL[1])
    # Cream V-neck blouse & golden buttons down front
    cv.rect("body", "front", 2, 0, 6, 4, PAL_CREAM_BLOUSE[3])
    cv.rect("body", "front", 3, 0, 5, 3, PAL_CREAM_BLOUSE[4])
    cv.set("body", "front", 3, 0, SKIN_FAIR[3])
    cv.set("body", "front", 4, 0, SKIN_FAIR[3])
    for y in (4, 6, 8):
        cv.set("body", "front", 3, y, CAT_ANTIQUE_GOLD[4])
        cv.set("body", "front", 4, y, CAT_ANTIQUE_GOLD[3])
    paint_gold_trim(cv, "body", "front", CAT_ANTIQUE_GOLD, 0, 9, 8, 10)

    # 2nd-layer Jacket: Draped Crimson-Gold Silk Shoulder Shawl + Apothecary Belt w/ Ruby Potion & Jade Elixir!
    for f in ("right", "left", "back"):
        fw = 8 if f == "back" else 4
        paint_bayer_cloth(cv, "jacket", f, CAT_CRIMSON_CLOTH, y0=0, y1=(7 if f == "back" else 4))
        paint_gold_trim(cv, "jacket", f, CAT_ANTIQUE_GOLD, 0, (6 if f == "back" else 3), fw, (7 if f == "back" else 4))
    # Front shawl drape framing the blouse with golden starwave brooch!
    paint_bayer_cloth(cv, "jacket", "front", CAT_CRIMSON_CLOTH, x0=0, x1=2, y0=0, y1=4)
    paint_bayer_cloth(cv, "jacket", "front", CAT_CRIMSON_CLOTH, x0=6, x1=8, y0=0, y1=4)
    paint_gold_trim(cv, "jacket", "front", CAT_ANTIQUE_GOLD, 1, 3, 7, 4)
    cv.rect("jacket", "front", 3, 3, 5, 5, CAT_ANTIQUE_GOLD[4])
    cv.set("jacket", "front", 3, 3, CAT_JADE_EMIS[3])  # starwave emerald clasp
    # Golden Starwave Compass Diamond on back shawl
    for px, py in ((3, 2), (4, 2), (2, 3), (5, 3), (3, 4), (4, 4)):
        cv.set("jacket", "back", px, py, CAT_ANTIQUE_GOLD[4])
    cv.set("jacket", "back", 3, 3, CAT_JADE_EMIS[4])
    cv.set("jacket", "back", 4, 3, CAT_JADE_EMIS[3])
    # Alchemist Belt (y=8..11) with Ruby Red Potion Vial (left) & Jade Qi Elixir Vial (right) + Coin Pouch!
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_stitched_leather(cv, "jacket", f, CAT_LEATHER, y0=8, y1=10)
    # Ruby HP Potion Bottle (x=1..2, y=9..11)
    cv.set("jacket", "front", 1, 8, PAL_PARCHMENT[3])     # cork
    cv.set("jacket", "front", 1, 9, CAT_CRIMSON_CLOTH[4])
    cv.set("jacket", "front", 1, 10, (236, 62, 74))       # bright ruby potion!
    cv.set("jacket", "front", 2, 10, (255, 134, 124))     # glass glint
    cv.set("jacket", "front", 1, 11, CAT_CRIMSON_CLOTH[3])
    # Gold Coin Buckle Center
    paint_gold_trim(cv, "jacket", "front", CAT_ANTIQUE_GOLD, 3, 8, 5, 10)
    # Jade Qi Elixir Bottle (x=6, y=9..11)
    cv.set("jacket", "front", 6, 8, PAL_PARCHMENT[3])     # cork
    cv.set("jacket", "front", 6, 9, CAT_JADE_EMIS[2])
    cv.set("jacket", "front", 6, 10, CAT_JADE_EMIS[3])    # bright jade elixir!
    cv.set("jacket", "front", 5, 10, CAT_JADE_EMIS[4])    # glass glint
    cv.set("jacket", "front", 6, 11, CAT_JADE_EMIS[1])

    # Slim 3px Arms: Cream Puffed Blouse Sleeves + Teal-Gold Embroidered Cuffs & Crimson Shawl Caps
    for arm, slv in (("right_arm", "right_sleeve"), ("left_arm", "left_sleeve")):
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            paint_bayer_cloth(cv, arm, f, PAL_CREAM_BLOUSE, y0=0, y1=9)
            paint_bayer_cloth(cv, slv, f, CAT_CRIMSON_CLOTH, y0=0, y1=3)
            paint_gold_trim(cv, slv, f, CAT_ANTIQUE_GOLD, 0, 2, fw, 3)
            paint_bayer_cloth(cv, slv, f, PAL_MERCHANT_TEAL, y0=6, y1=9)
            paint_gold_trim(cv, slv, f, CAT_ANTIQUE_GOLD, 0, 8, fw, 9)
        cv.fill_face(arm, "top", PAL_CREAM_BLOUSE[4])
        cv.fill_face(slv, "top", CAT_CRIMSON_CLOTH[3])
        paint_gloved_hand(cv, arm, slv, SKIN_FAIR, None, None, glove_start=9)

    # Legs: Teal-Gold Merchant Skirt Trim + Stitched Leather Knee-High Apothecary Boots
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_bayer_cloth(cv, leg, f, PAL_MERCHANT_TEAL, y0=0, y1=7)
            paint_bayer_cloth(cv, pnt, f, PAL_MERCHANT_TEAL, y0=0, y1=5)
            paint_gold_trim(cv, pnt, f, CAT_ANTIQUE_GOLD, 0, 4, 4, 5)
        paint_boots(cv, leg, pnt, CAT_LEATHER, CAT_ANTIQUE_GOLD, y_top=6, metallic=False)
        cv.fill_face(leg, "top", PAL_MERCHANT_TEAL[1])

    return cv.to_image()


def build_npc_dungeon_quartermaster(slim: bool) -> Image.Image:
    """5. Vanguard Rift Quartermaster Erwin — Dark steel brigandine, royal lilac & gold hybrid cloak/pauldrons, half-visor helm."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_WARM, HAIR_DARK, eye_col=(168, 128, 242),
        beard_style="stubble", hair_fringe="cropped",
    )
    # 2nd-layer Hat: Half-Visor Obsidian-Steel Vanguard Helm + Antique-Gold Brow Crest (eyes cleanly visible!)
    for f in ("top", "back", "right", "left"):
        paint_skin_plate(cv, "hat", f, CAT_DARK_STEEL, y0=0, y1=(8 if f in ("top", "back") else 6), sheen=True)
    paint_skin_plate(cv, "hat", "front", CAT_DARK_STEEL, y0=0, y1=3)
    paint_gold_trim(cv, "hat", "front", CAT_ANTIQUE_GOLD, 0, 2, 8, 3)
    paint_gold_trim(cv, "hat", "front", CAT_ANTIQUE_GOLD, 3, 0, 5, 4)  # nasal bar + brow crest
    # Side steel cheek guards framing lower face cleanly
    for y in range(3, 7):
        cv.set("hat", "front", 0, y, CAT_DARK_STEEL[3 if y == 3 else 2])
        cv.set("hat", "front", 7, y, CAT_DARK_STEEL[3 if y == 3 else 2])
    paint_gold_trim(cv, "hat", "top", CAT_ANTIQUE_GOLD, 3, 0, 5, 8)
    paint_gold_trim(cv, "hat", "back", CAT_ANTIQUE_GOLD, 0, 5, 8, 6)

    # Base Body: Riveted Obsidian-Steel Brigandine + Royal Lilac Sash & Dual-Realm Emblem
    for f in ("front", "back", "right", "left"):
        paint_skin_plate(cv, "body", f, CAT_DARK_STEEL, rivets=True, seams=(3, 6, 9))
    cv.fill_face("body", "top", CAT_DARK_STEEL[3])
    cv.fill_face("body", "bot", CAT_UNDER_IRON[1])
    # Gold brigandine studs on chest + glowing Rift Quartermaster Crest (geometric diamond — ZERO cross!)
    for rx in (1, 6):
        for ry in (2, 5, 8):
            cv.set("body", "front", rx, ry, CAT_ANTIQUE_GOLD[4])
    for px, py in ((3, 3), (4, 3), (2, 4), (5, 4), (3, 5), (4, 5)):
        cv.set("body", "front", px, py, CAT_ANTIQUE_GOLD[4])
    cv.set("body", "front", 3, 4, CAT_EMBER[4])      # Western ember polarity
    cv.set("body", "front", 4, 4, CAT_JADE_EMIS[3])  # Eastern jade polarity

    # 2nd-layer Jacket: Royal Lilac & Gold Hybrid Expedition Cloak + Dungeon Token Belt
    paint_bayer_cloth(cv, "jacket", "back", PAL_ROYAL_LILAC, x0=0, x1=8, y0=0, y1=12, pleat_period=2.4)
    paint_gold_trim(cv, "jacket", "back", CAT_ANTIQUE_GOLD, 0, 0, 1, 12)
    paint_gold_trim(cv, "jacket", "back", CAT_ANTIQUE_GOLD, 7, 0, 8, 12)
    paint_gold_trim(cv, "jacket", "back", CAT_ANTIQUE_GOLD, 0, 11, 8, 12)
    # Geometric Hexagon Rift Compass on Back Cloak (ZERO Western cross!)
    for px, py in ((3, 2), (4, 2), (2, 3), (5, 3), (2, 4), (5, 4), (3, 5), (4, 5)):
        cv.set("jacket", "back", px, py, CAT_ANTIQUE_GOLD[4])
    cv.set("jacket", "back", 3, 3, CAT_EMBER[4])
    cv.set("jacket", "back", 4, 4, CAT_JADE_EMIS[3])
    # Front shoulder clasp & vanguard token belt
    paint_bayer_cloth(cv, "jacket", "front", PAL_ROYAL_LILAC, x0=0, x1=2, y0=0, y1=3)
    paint_bayer_cloth(cv, "jacket", "front", PAL_ROYAL_LILAC, x0=6, x1=8, y0=0, y1=3)
    cv.set("jacket", "front", 1, 1, CAT_ANTIQUE_GOLD[5])
    cv.set("jacket", "front", 6, 1, CAT_ANTIQUE_GOLD[5])
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_gold_trim(cv, "jacket", f, CAT_ANTIQUE_GOLD, 0, 9, fw, 11)
    cv.set("jacket", "front", 2, 11, CAT_EMBER[4])      # Ashen Crest token
    cv.set("jacket", "front", 5, 11, CAT_JADE_EMIS[3])  # Taixu Token!
    cv.fill_face("jacket", "top", PAL_ROYAL_LILAC[3])

    # Arms: Dark Steel Vambraces + Layered Royal-Lilac & Gold Pauldrons on 2nd Layer
    for arm, slv in (("right_arm", "right_sleeve"), ("left_arm", "left_sleeve")):
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            paint_skin_plate(cv, arm, f, CAT_DARK_STEEL, y0=0, y1=8, seams=(4,))
            paint_bayer_cloth(cv, slv, f, PAL_ROYAL_LILAC, y0=0, y1=4)
            paint_gold_trim(cv, slv, f, CAT_ANTIQUE_GOLD, 0, 0, fw, 1)
            paint_gold_trim(cv, slv, f, CAT_ANTIQUE_GOLD, 0, 3, fw, 4)
        cv.fill_face(arm, "top", CAT_DARK_STEEL[3])
        cv.fill_face(slv, "top", PAL_ROYAL_LILAC[4])
        paint_gloved_hand(cv, arm, slv, SKIN_WARM, CAT_DARK_STEEL, CAT_ANTIQUE_GOLD, glove_start=8)

    # Legs: Dark Steel Legplates + Royal-Lilac Tasset Skirts + Armored Expedition Boots
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_skin_plate(cv, leg, f, CAT_UNDER_IRON, y0=0, y1=7, seams=(3,))
            paint_bayer_cloth(cv, pnt, f, PAL_ROYAL_LILAC, y0=0, y1=4)
            paint_gold_trim(cv, pnt, f, CAT_ANTIQUE_GOLD, 0, 3, 4, 4)
        paint_boots(cv, leg, pnt, CAT_DARK_STEEL, CAT_ANTIQUE_GOLD, y_top=7, metallic=True)
        cv.fill_face(leg, "top", CAT_UNDER_IRON[1])

    return cv.to_image()


def build_npc_bounty_board(slim: bool) -> Image.Image:
    """6. Dual-Realm Guild Herald — Weathered hooded adventurer cloak, golden guild sash, leather scroll pouch."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_WARM, HAIR_SANDY, eye_col=(186, 128, 42),
        beard_style="stubble", hair_fringe="hooded",
    )
    # 2nd-layer Hat: Weathered Hooded Adventurer Cowl (deep leather-umber hood + gold trim framing face cleanly!)
    for f in ("top", "back", "right", "left"):
        paint_bayer_cloth(cv, "hat", f, PAL_HERALD_COAT, y0=0, y1=8, pleat_period=2.5)
    # Front hood opening rim (top + sides only, leaving face unobstructed!)
    paint_bayer_cloth(cv, "hat", "front", PAL_HERALD_COAT, y0=0, y1=2)
    paint_gold_trim(cv, "hat", "front", CAT_ANTIQUE_GOLD, 0, 1, 8, 2)
    for y in range(2, 8):
        cv.set("hat", "front", 0, y, PAL_HERALD_COAT[2 if y < 6 else 1])
        cv.set("hat", "front", 7, y, PAL_HERALD_COAT[2 if y < 6 else 1])
    for sf in ("right", "left"):
        paint_gold_trim(cv, "hat", sf, CAT_ANTIQUE_GOLD, (6 if sf == "right" else 1), 1, (7 if sf == "right" else 2), 7)

    # Base Body: Quilted Slate-Blue Adventurer Jerkin + Russet Travel Coat
    for f in ("front", "back", "right", "left"):
        paint_bayer_cloth(cv, "body", f, PAL_HERALD_SLATE, pleat_period=2.6)
    cv.fill_face("body", "top", PAL_HERALD_COAT[3])
    cv.fill_face("body", "bot", CAT_LEATHER[1])
    # Quilted coat front seam & parchment collar
    cv.rect("body", "front", 3, 0, 5, 2, PAL_PARCHMENT[3])
    for y in range(2, 12, 2):
        cv.set("body", "front", 3, y, PAL_HERALD_SLATE[1])
        cv.set("body", "front", 4, y, PAL_HERALD_SLATE[3])

    # 2nd-layer Jacket: Diagonal Golden Guild Herald Sash + Weathered Back Cloak w/ Wax-Sealed Crest + Leather Scroll Pouch!
    # Diagonal Gold Guild Sash from top-right shoulder to bottom-left hip
    for step in range(8):
        sx = 7 - step
        sy = step
        paint_gold_trim(cv, "jacket", "front", CAT_ANTIQUE_GOLD, max(0, sx - 1), sy, min(8, sx + 1), min(12, sy + 2))
    # Gleaming Dual-Realm Guild Medallion on chest sash
    cv.rect("jacket", "front", 3, 3, 5, 5, CAT_ANTIQUE_GOLD[5])
    cv.set("jacket", "front", 3, 4, CAT_CINNABAR[3])  # wax seal accent
    # Stitched Belt + Leather Scroll Pouch with Rolled Parchment Bounty Scrolls peeking out!
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_stitched_leather(cv, "jacket", f, CAT_LEATHER, y0=8, y1=10)
    # Scroll pouch on right hip (viewer's left, x=0..3, y=9..12)
    paint_stitched_leather(cv, "jacket", "front", CAT_LEATHER, x0=0, x1=3, y0=9, y1=12)
    cv.set("jacket", "front", 0, 8, PAL_PARCHMENT[4])  # rolled scroll top!
    cv.set("jacket", "front", 1, 8, PAL_PARCHMENT[3])
    cv.set("jacket", "front", 2, 8, CAT_CINNABAR[3])   # red ribbon seal on scroll!
    # Back: Hooded Adventurer Travel Cloak + Symmetric Wax-Sealed Guild Bounty Crest
    paint_bayer_cloth(cv, "jacket", "back", PAL_HERALD_COAT, y0=0, y1=12, pleat_period=2.4)
    paint_gold_trim(cv, "jacket", "back", CAT_ANTIQUE_GOLD, 0, 11, 8, 12)
    cv.rect("jacket", "back", 2, 3, 6, 7, PAL_PARCHMENT[3])  # stitched bounty scroll patch
    cv.set("jacket", "back", 2, 3, CAT_ANTIQUE_GOLD[3])      # corner gold tacks
    cv.set("jacket", "back", 5, 3, CAT_ANTIQUE_GOLD[3])
    cv.set("jacket", "back", 2, 6, CAT_ANTIQUE_GOLD[3])
    cv.set("jacket", "back", 5, 6, CAT_ANTIQUE_GOLD[3])
    cv.rect("jacket", "back", 3, 4, 5, 6, CAT_CINNABAR[3])   # symmetric crimson wax seal
    cv.set("jacket", "back", 3, 4, CAT_CINNABAR[4])
    cv.set("jacket", "back", 4, 5, CAT_ANTIQUE_GOLD[5])
    cv.fill_face("jacket", "top", PAL_HERALD_COAT[3])

    # Arms: Weathered Coat Sleeves + Cowl Shoulder Mantle + Fingerless Leather Bracers
    for arm, slv in (("right_arm", "right_sleeve"), ("left_arm", "left_sleeve")):
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            paint_bayer_cloth(cv, arm, f, PAL_HERALD_SLATE, y0=0, y1=7)
            paint_bayer_cloth(cv, slv, f, PAL_HERALD_COAT, y0=0, y1=4)
            paint_gold_trim(cv, slv, f, CAT_ANTIQUE_GOLD, 0, 3, fw, 4)
        cv.fill_face(arm, "top", PAL_HERALD_COAT[3])
        cv.fill_face(slv, "top", PAL_HERALD_COAT[4])
        paint_gloved_hand(cv, arm, slv, SKIN_WARM, CAT_LEATHER, CAT_ANTIQUE_GOLD, glove_start=7, fingerless=True)

    # Legs: Travel Trousers + Stitched Leather Belt-Flaps + Sturdy Adventurer Boots
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_bayer_cloth(cv, leg, f, PAL_HERALD_COAT, y0=0, y1=7)
            paint_stitched_leather(cv, pnt, f, CAT_LEATHER, y0=0, y1=3)
        paint_boots(cv, leg, pnt, CAT_LEATHER, CAT_AGED_BRONZE, y_top=7, metallic=False)
        cv.fill_face(leg, "top", PAL_HERALD_COAT[1])

    return cv.to_image()


def build_npc_twilight_captain(slim: bool) -> Image.Image:
    """7. Twilight Outpost Captain Gareth — Battle-worn steel cuirass, forest-green patrol cloak, scarred veteran face."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_TAN, HAIR_SALT, eye_col=(118, 142, 168),
        beard_style="trimmed", beard_pal=HAIR_SALT, scar=True, hair_fringe="cropped",
    )
    # 2nd-layer Hat: Veteran Salt-and-Pepper Hair Tufts + Weathered Iron Ranger Brow-Band
    for f in ("front", "back", "right", "left"):
        paint_skin_plate(cv, "hat", f, CAT_DARK_STEEL, y0=1, y1=2)
    cv.set("hat", "front", 3, 1, CAT_AGED_BRONZE[4])  # battered bronze rank stud
    cv.set("hat", "front", 4, 1, CAT_AGED_BRONZE[3])
    for x in (1, 2, 4, 6):
        cv.set("hat", "front", x, 0, HAIR_SALT[3 if x % 2 == 0 else 2])
    cv.rect("hat", "top", 1, 1, 7, 7, HAIR_SALT[2])
    cv.rect("hat", "top", 2, 2, 6, 6, HAIR_SALT[3])
    for x in range(1, 7):
        col_i = 2 if x % 2 == 0 else 1
        for y in range(2, 6):
            cv.set("hat", "back", x, y, HAIR_SALT[col_i + (1 if (y == 2 and x in (2, 4, 5)) else 0)])

    # Base Body: Battle-Worn Scratched Steel Cuirass + Leather Cross-Strap
    for f in ("front", "back", "right", "left"):
        paint_skin_plate(cv, "body", f, CAT_DARK_STEEL, rivets=(f == "front"), seams=(4, 8), nicks=True)
    cv.fill_face("body", "top", CAT_DARK_STEEL[3])
    cv.fill_face("body", "bot", CAT_UNDER_IRON[1])
    # Diagonal worn leather sword-baldric across cuirass
    for s in range(8):
        cv.set("body", "front", s, 1 + s, CAT_LEATHER[3 if s % 2 == 0 else 2])
        if s + 1 < 8:
            cv.set("body", "front", s + 1, 1 + s, CAT_LEATHER[1])
    # Heavy bronze-buckled garrison belt
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_stitched_leather(cv, "body", f, CAT_LEATHER, y0=9, y1=11)
    paint_gold_trim(cv, "body", "front", CAT_AGED_BRONZE, 3, 9, 5, 11)

    # 2nd-layer Jacket: Forest-Green Patrol Cloak (Asymmetric Shoulder Drape + Full Back Cloak + Wolf-Fang Clasp!)
    paint_bayer_cloth(cv, "jacket", "back", PAL_PATROL_GREEN, y0=0, y1=12, pleat_period=2.4)
    paint_gold_trim(cv, "jacket", "back", CAT_AGED_BRONZE, 0, 11, 8, 12)
    # Subtle ranger oak-shield emblem on back cloak
    for px, py in ((3, 3), (4, 3), (2, 4), (5, 4), (3, 5), (4, 5), (3, 6), (4, 6)):
        cv.set("jacket", "back", px, py, PAL_PATROL_GREEN[4])
    cv.set("jacket", "back", 3, 4, CAT_AGED_BRONZE[4])
    cv.set("jacket", "back", 4, 4, CAT_AGED_BRONZE[3])
    # Asymmetric forest-green shoulder mantle sweeping over left shoulder (viewer's right, x=4..8) & bronze clasp!
    paint_bayer_cloth(cv, "jacket", "front", PAL_PATROL_GREEN, x0=0, x1=8, y0=0, y1=2)
    paint_bayer_cloth(cv, "jacket", "front", PAL_PATROL_GREEN, x0=5, x1=8, y0=2, y1=6)
    cv.set("jacket", "front", 5, 2, CAT_AGED_BRONZE[5])  # antique bronze wolf-clasp
    cv.set("jacket", "front", 6, 2, CAT_AGED_BRONZE[3])
    paint_bayer_cloth(cv, "jacket", "left", PAL_PATROL_GREEN, y0=0, y1=5)
    paint_bayer_cloth(cv, "jacket", "right", PAL_PATROL_GREEN, y0=0, y1=3)
    cv.fill_face("jacket", "top", PAL_PATROL_GREEN[3])

    # Arms: Asymmetric Veteran Armor (Steel Pauldron on Sword Right Arm, Patrol Cloak Shoulder on Left!)
    for arm, slv, is_right in (("right_arm", "right_sleeve", True), ("left_arm", "left_sleeve", False)):
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            paint_bayer_cloth(cv, arm, f, PAL_PATROL_GREEN, y0=0, y1=7)
            if is_right:
                paint_skin_plate(cv, slv, f, CAT_DARK_STEEL, y0=0, y1=4, nicks=True)
                paint_gold_trim(cv, slv, f, CAT_AGED_BRONZE, 0, 3, fw, 4)
            else:
                paint_bayer_cloth(cv, slv, f, PAL_PATROL_GREEN, y0=0, y1=5)
                cv.rect(slv, f, 0, 4, fw, 5, CAT_LEATHER[3])
        cv.fill_face(arm, "top", PAL_PATROL_GREEN[3])
        cv.fill_face(slv, "top", CAT_DARK_STEEL[3] if is_right else PAL_PATROL_GREEN[4])
        paint_gloved_hand(cv, arm, slv, SKIN_TAN, CAT_LEATHER, CAT_DARK_STEEL, glove_start=7)

    # Legs: Dark Patrol Breeches + Steel Knee Greaves + Rugged Frontier Boots
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_bayer_cloth(cv, leg, f, CAT_UNDER_IRON, y0=0, y1=7)
            paint_bayer_cloth(cv, pnt, f, PAL_PATROL_GREEN, y0=0, y1=3)
        paint_skin_plate(cv, pnt, "front", CAT_DARK_STEEL, x0=1, x1=3, y0=5, y1=7)
        paint_boots(cv, leg, pnt, CAT_DARK_STEEL, CAT_LEATHER, y_top=7, metallic=True)
        cv.fill_face(leg, "top", CAT_UNDER_IRON[1])

    return cv.to_image()


def build_npc_qinglan_hermit(slim: bool) -> Image.Image:
    """8. Qinglan Bamboo Hermit Baizhi (SLIM 3px!) — Sage-green bamboo-weave robe, conical bamboo hat brim, silver-jade beard & mist sleeves (ZERO cross!)."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_PALE, HAIR_JADE_S, eye_col=(52, 168, 138),
        brow_col=tuple(int(c) for c in HAIR_JADE_S[3]),
        beard_style="hermit_wisps", beard_pal=HAIR_JADE_S, hair_fringe="daoist",
    )
    # Shade upper forehead beneath the conical bamboo hat brim so zero bright hairline peeks out!
    cv.rect("head", "front", 0, 0, 8, 3, PAL_BAMBOO_HAT[0])
    cv.rect("head", "front", 1, 2, 7, 3, SKIN_PALE[1])
    # 2nd-layer Hat: Woven Conical Bamboo Hat Brim (斗笠) wrapping upper head + Jade Leaf Pin + Chin Cord + Silver-Jade Beard Wisps!
    paint_bamboo_weave(cv, "hat", "top", PAL_BAMBOO_HAT)
    # Conical peak dark-bronze crown center on top of bamboo hat
    cv.rect("hat", "top", 3, 3, 5, 5, CAT_AGED_BRONZE[3])
    cv.set("hat", "top", 3, 3, CAT_AGED_BRONZE[5])
    for f in ("front", "back", "right", "left"):
        paint_bamboo_weave(cv, "hat", f, PAL_BAMBOO_HAT, y0=0, y1=3)
        # Bold golden-straw woven brim lip along y=2 so the conical bamboo hat silhouette reads immediately!
        for x in range(8):
            cv.set("hat", f, x, 1, PAL_BAMBOO_HAT[4 if (x % 2 == 0) else 3])
            cv.set("hat", f, x, 2, PAL_BAMBOO_HAT[2 if (x % 2 == 0) else 1])
    # Jade bamboo-leaf tassel pinned to side of conical bamboo hat!
    cv.set("hat", "front", 6, 1, CAT_JADE_EMIS[3])
    cv.set("hat", "front", 7, 2, CAT_JADE_LAMELLAR[4])
    cv.set("hat", "left", 0, 2, CAT_JADE_LAMELLAR[4])
    cv.set("hat", "left", 1, 3, CAT_JADE_EMIS[3])
    # Thin chin-cord & silver-jade sage beard wisps on lower front hat
    cv.set("hat", "front", 0, 4, PAL_BAMBOO_HAT[2])
    cv.set("hat", "front", 7, 4, PAL_BAMBOO_HAT[2])
    cv.set("hat", "front", 1, 6, PAL_BAMBOO_HAT[2])
    cv.set("hat", "front", 6, 6, PAL_BAMBOO_HAT[2])
    cv.set("hat", "front", 3, 7, HAIR_JADE_S[4])
    cv.set("hat", "front", 4, 7, HAIR_JADE_S[3])
    # Clean vertical silver-jade hair cascading down back under bamboo hat
    for x in range(1, 7):
        col_i = 3 if x % 2 == 0 else 2
        for y in range(3, 8):
            cv.set("hat", "back", x, y, HAIR_JADE_S[max(1, col_i - (1 if y >= 6 else 0))])

    # Base Body: Sage-Green Bamboo-Weave Hermit Robe + Eastern Cross-Collar + Celadon Sash
    for f in ("front", "back", "right", "left"):
        paint_bamboo_weave(cv, "body", f, PAL_BAMBOO_ROBE)
    cv.fill_face("body", "top", PAL_BAMBOO_ROBE[4])
    cv.fill_face("body", "bot", PAL_BAMBOO_ROBE[1])
    # Mist-white Eastern diagonal inner cross-collar (交领右衽)
    for step in range(5):
        cv.set("body", "front", 1 + step, step, PAL_MIST_SLEEVE[4])
        if 2 + step < 8:
            cv.set("body", "front", 2 + step, step, CAT_AGED_BRONZE[3])
    # Woven jade-bronze waist sash + hanging medicine gourd!
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_bayer_cloth(cv, "body", f, PAL_MIST_SLEEVE, y0=7, y1=9)
    paint_gold_trim(cv, "body", "front", CAT_AGED_BRONZE, 3, 7, 5, 9, verdigris=True)

    # 2nd-layer Jacket: Bamboo-Leaf Shoulder Capelet + Hanging Spirit Herb Gourd + Back Bamboo-Stalk Seal (ZERO cross!)
    paint_bayer_cloth(cv, "jacket", "front", PAL_MIST_SLEEVE, x0=0, x1=2, y0=0, y1=4)
    paint_bayer_cloth(cv, "jacket", "front", PAL_MIST_SLEEVE, x0=6, x1=8, y0=0, y1=4)
    # Silver-jade hermit beard tip on collar
    cv.set("jacket", "front", 3, 0, HAIR_JADE_S[4])
    cv.set("jacket", "front", 4, 0, HAIR_JADE_S[3])
    # Hanging golden herb gourd (葫芦) on hip!
    cv.set("jacket", "front", 6, 8, CAT_CINNABAR[3])  # red gourd cord
    cv.set("jacket", "front", 6, 9, PAL_BAMBOO_HAT[4])
    cv.rect("jacket", "front", 5, 10, 7, 12, PAL_BAMBOO_HAT[3])
    cv.set("jacket", "front", 6, 10, PAL_BAMBOO_HAT[5])
    # Flowing emerald sash ribbon on left hip
    cv.set("jacket", "front", 2, 9, CAT_JADE_EMIS[3])
    cv.set("jacket", "front", 2, 10, CAT_JADE_EMIS[2])
    cv.set("jacket", "front", 2, 11, CAT_JADE_LAMELLAR[3])
    # Back: Bamboo-Weave Hermit Capelet with Stylized Vertical Bamboo Stalk & Leaves (ZERO Western cross!)
    paint_bamboo_weave(cv, "jacket", "back", PAL_BAMBOO_ROBE, y0=0, y1=11)
    paint_bayer_cloth(cv, "jacket", "back", PAL_MIST_SLEEVE, y0=9, y1=12)
    for y in range(2, 9):
        cv.set("jacket", "back", 4, y, CAT_JADE_EMIS[3 if y % 2 == 0 else 2])  # bamboo stalk nodes!
    for lx, ly in ((5, 3), (6, 2), (3, 5), (2, 4), (5, 7), (6, 6)):
        cv.set("jacket", "back", lx, ly, CAT_JADE_EMIS[4 if lx in (5, 3) else 3])  # angled bamboo leaves!
    cv.fill_face("jacket", "top", PAL_BAMBOO_ROBE[4])

    # Slim 3px Arms: Sage-Green Upper Sleeve + Flowing Mist-Celadon Wide Hermit Sleeves on 2nd Layer!
    for arm, slv in (("right_arm", "right_sleeve"), ("left_arm", "left_sleeve")):
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            paint_bamboo_weave(cv, arm, f, PAL_BAMBOO_ROBE, y0=0, y1=9)
            # Mist-fading cascading 2nd-layer sleeve!
            paint_bayer_cloth(cv, slv, f, PAL_MIST_SLEEVE, y0=4, y1=9, pleat_period=2.0)
            cv.rect(slv, f, 0, 8, fw, 9, PAL_MIST_SLEEVE[4])
            cv.rect(slv, f, 0, 0, fw, 2, PAL_BAMBOO_ROBE[4])
        cv.fill_face(arm, "top", PAL_BAMBOO_ROBE[4])
        cv.fill_face(slv, "top", PAL_BAMBOO_ROBE[5])
        paint_gloved_hand(cv, arm, slv, SKIN_PALE, None, None, glove_start=9)

    # Legs: Layered Sage-Green & Mist-White Bamboo Robe Skirts + Woven Jade-Straw Hermit Sandals
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_bayer_cloth(cv, leg, f, PAL_MIST_SLEEVE, y0=0, y1=9)
            paint_bamboo_weave(cv, pnt, f, PAL_BAMBOO_ROBE, y0=0, y1=8)
            cv.rect(pnt, f, 0, 7, 4, 8, CAT_JADE_EMIS[2])
        paint_boots(cv, leg, pnt, PAL_BAMBOO_HAT, CAT_AGED_BRONZE, y_top=9, metallic=False, verdigris=True)
        cv.fill_face(leg, "top", PAL_MIST_SLEEVE[2])

    return cv.to_image()


def build_npc_rift_observer(slim: bool) -> Image.Image:
    """9. Rift Wasteland Arcanist Observer Xuanqiong — Obsidian-amethyst robes, glowing cyan rune visor/monocle, starlight trim (ZERO cross!)."""
    cv = SkinCanvas(slim=slim)
    paint_base_head_and_face(
        cv, SKIN_PALE, HAIR_SILVER, eye_col=(148, 108, 246),
        hair_fringe="parted",
    )
    # 2nd-layer Hat: Starlight Circlet + Glowing Cyan Arcane Rune Visor/Monocle over Right Eye + Flowing Midnight-Silver Hair!
    paint_gold_trim(cv, "hat", "front", PAL_STARLIGHT_TRIM, 0, 1, 8, 2)
    paint_gold_trim(cv, "hat", "right", PAL_STARLIGHT_TRIM, 0, 1, 8, 2)
    paint_gold_trim(cv, "hat", "left", PAL_STARLIGHT_TRIM, 0, 1, 8, 2)
    paint_gold_trim(cv, "hat", "back", PAL_STARLIGHT_TRIM, 0, 1, 8, 2)
    cv.set("hat", "front", 3, 1, CAT_JADE_EMIS[4])
    cv.set("hat", "front", 4, 1, PAL_STARLIGHT_TRIM[4])
    # Glowing Cyan Arcane Visor / Monocle Frame over viewer's left eye (razor-crisp brass-obsidian rim + glowing cyan reticle!)
    cv.set("hat", "front", 1, 3, PAL_OBSIDIAN_AMETH[2])
    cv.set("hat", "front", 2, 3, CAT_ANTIQUE_GOLD[4])
    cv.set("hat", "front", 0, 4, CAT_ANTIQUE_GOLD[4])   # filigree temple arm
    cv.set("hat", "front", 1, 4, (52, 224, 248))        # luminous cyan arcane lens!
    cv.set("hat", "front", 2, 4, (192, 252, 255))       # pinpoint reticle gleam!
    cv.set("hat", "front", 3, 4, PAL_OBSIDIAN_AMETH[2]) # dark bridge rim
    cv.set("hat", "front", 1, 5, PAL_STARLIGHT_TRIM[1])
    cv.set("hat", "front", 2, 5, CAT_ANTIQUE_GOLD[3])
    # Temple strap wrapping cleanly to right ear
    cv.rect("hat", "right", 4, 4, 8, 5, PAL_STARLIGHT_TRIM[2])
    cv.set("hat", "right", 5, 4, (84, 244, 255))
    # Clean vertical flowing silver-midnight scholar hair on back (zero checkerboard!)
    for x in range(1, 7):
        col_i = 3 if x % 2 == 0 else 2
        for y in range(2, 8):
            cv.set("hat", "back", x, y, HAIR_SILVER[max(1, col_i - (1 if y >= 6 else 0))])

    # Base Body: Obsidian-Amethyst Bayer-Pleated Arcanist Scholar Robe + Starlight Trim + Twin Rift Runes
    for f in ("front", "back", "right", "left"):
        paint_bayer_cloth(cv, "body", f, PAL_OBSIDIAN_AMETH, pleat_period=2.4)
    cv.fill_face("body", "top", PAL_OBSIDIAN_AMETH[4])
    cv.fill_face("body", "bot", PAL_OBSIDIAN_AMETH[1])
    # Crisp Starlight-Silver Vertical Lapel & Glowing Cyan-Amethyst Rift Geometry on Chest (ZERO cross!)
    paint_gold_trim(cv, "body", "front", PAL_STARLIGHT_TRIM, 2, 0, 3, 12)
    paint_gold_trim(cv, "body", "front", PAL_STARLIGHT_TRIM, 5, 0, 6, 12)
    cv.rect("body", "front", 3, 0, 5, 12, PAL_OBSIDIAN_AMETH[1])
    # Twin glowing astral diamond nodes down center strip
    for ry in (2, 5, 8):
        cv.set("body", "front", 3, ry, (84, 244, 255))
        cv.set("body", "front", 4, ry, PAL_ROYAL_LILAC[4])
        cv.set("body", "front", 3, ry + 1, PAL_ROYAL_LILAC[3])
        cv.set("body", "front", 4, ry + 1, (84, 244, 255))

    # 2nd-layer Jacket: High-Collared Astral Observer Mantle + Astrolabe Sash + Glowing Back Rift Hexagon!
    # High scholarly collar framing neck & shoulders
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_skin_plate(cv, "jacket", f, PAL_OBSIDIAN_AMETH, y0=0, y1=3)
        paint_gold_trim(cv, "jacket", f, PAL_STARLIGHT_TRIM, 0, 0, fw, 1)
    cv.rect("jacket", "front", 2, 0, 6, 3, (0, 0, 0), 0)  # open front V-collar!
    # Starlight Astrolabe Belt & Hanging Rune Pendant
    for f in ("front", "back", "right", "left"):
        fw = 8 if f in ("front", "back") else 4
        paint_gold_trim(cv, "jacket", f, PAL_STARLIGHT_TRIM, 0, 8, fw, 10)
    cv.set("jacket", "front", 3, 8, (84, 244, 255))
    cv.set("jacket", "front", 4, 9, PAL_ROYAL_LILAC[5])
    cv.set("jacket", "front", 3, 10, (84, 244, 255))
    cv.set("jacket", "front", 4, 11, PAL_STARLIGHT_TRIM[4])
    # Back: Astral Observer Mantle with Geometric Rift Hexagon & Starlight Constellations (ZERO cross!)
    paint_bayer_cloth(cv, "jacket", "back", PAL_OBSIDIAN_AMETH, y0=2, y1=12, pleat_period=2.4)
    paint_gold_trim(cv, "jacket", "back", PAL_STARLIGHT_TRIM, 0, 11, 8, 12)
    for px, py in ((3, 3), (4, 3), (2, 4), (5, 4), (2, 5), (5, 5), (3, 6), (4, 6)):
        cv.set("jacket", "back", px, py, PAL_STARLIGHT_TRIM[4])
    cv.set("jacket", "back", 3, 4, (84, 244, 255))
    cv.set("jacket", "back", 4, 4, (192, 252, 255))
    cv.set("jacket", "back", 3, 5, PAL_ROYAL_LILAC[4])
    cv.set("jacket", "back", 4, 5, PAL_ROYAL_LILAC[5])
    # Tiny twinkling starlight pins near hem
    for sx, sy in ((1, 8), (6, 9), (2, 10)):
        cv.set("jacket", "back", sx, sy, PAL_STARLIGHT_TRIM[4])
    cv.fill_face("jacket", "top", PAL_OBSIDIAN_AMETH[4])

    # Arms: Obsidian-Amethyst Scholar Sleeves + Glowing Cyan Rune Cuffs & Starlight Shoulder Caps
    for arm, slv in (("right_arm", "right_sleeve"), ("left_arm", "left_sleeve")):
        for f in ("front", "back", "right", "left"):
            fw = cv.arm_w if f in ("front", "back") else 4
            paint_bayer_cloth(cv, arm, f, PAL_OBSIDIAN_AMETH, y0=0, y1=9)
            paint_skin_plate(cv, slv, f, PAL_OBSIDIAN_AMETH, y0=0, y1=3)
            paint_gold_trim(cv, slv, f, PAL_STARLIGHT_TRIM, 0, 2, fw, 3)
            # Glowing cyan arcane rune band on forearm cuff!
            paint_gold_trim(cv, slv, f, PAL_STARLIGHT_TRIM, 0, 7, fw, 9)
            cv.set(slv, f, 1, 7, (84, 244, 255))
            if fw >= 4:
                cv.set(slv, f, 2, 8, PAL_ROYAL_LILAC[4])
        cv.fill_face(arm, "top", PAL_OBSIDIAN_AMETH[4])
        cv.fill_face(slv, "top", PAL_STARLIGHT_TRIM[3])
        paint_gloved_hand(cv, arm, slv, SKIN_PALE, None, None, glove_start=9)

    # Legs: Pleated Obsidian-Amethyst Robe Skirts + Starlight Trim + Obsidian Scholar Boots
    for leg, pnt in (("right_leg", "right_pants"), ("left_leg", "left_pants")):
        for f in ("front", "back", "right", "left"):
            paint_bayer_cloth(cv, leg, f, PAL_OBSIDIAN_AMETH, y0=0, y1=8)
            paint_bayer_cloth(cv, pnt, f, PAL_OBSIDIAN_AMETH, y0=0, y1=7)
            paint_gold_trim(cv, pnt, f, PAL_STARLIGHT_TRIM, 0, 6, 4, 7)
            cv.set(pnt, f, 2, 5, (84, 244, 255))
        paint_boots(cv, leg, pnt, CAT_DARK_STEEL, PAL_STARLIGHT_TRIM, y_top=8, metallic=True)
        cv.fill_face(leg, "top", PAL_OBSIDIAN_AMETH[1])

    return cv.to_image()


NPC_SPECS: List[Tuple[str, str, str, str, Callable[[bool], Image.Image]]] = [
    ("npc_western_mentor",        "1. Grand Paladin Roland",        "WESTERN | WIDE", build_npc_western_mentor),
    ("npc_eastern_mentor",        "2. Taixu Master Qingweizi",      "EASTERN | WIDE", build_npc_eastern_mentor),
    ("npc_forge_master",          "3. Master Artificer Mohan",      "HYBRID  | WIDE", build_npc_forge_master),
    ("npc_supply_merchant",       "4. Apothecary Su Liuli",         "HYBRID  | SLIM", build_npc_supply_merchant),
    ("npc_dungeon_quartermaster", "5. Quartermaster Erwin",         "HYBRID  | WIDE", build_npc_dungeon_quartermaster),
    ("npc_bounty_board",          "6. Dual-Realm Guild Herald",     "HYBRID  | WIDE", build_npc_bounty_board),
    ("npc_twilight_captain",      "7. Outpost Captain Gareth",      "WESTERN | WIDE", build_npc_twilight_captain),
    ("npc_qinglan_hermit",        "8. Qinglan Hermit Baizhi",       "EASTERN | SLIM", build_npc_qinglan_hermit),
    ("npc_rift_observer",         "9. Rift Observer Xuanqiong",     "HYBRID  | WIDE", build_npc_rift_observer),
]


# =============================================================================
# 5. Exact 3D MC Player-Model Software Z-Buffer Renderer (Base + 2nd-Layer Overlays!)
# =============================================================================

def render_player_skin_3d(
    skin_img: Image.Image,
    *,
    slim: bool = False,
    width: int = 230,
    height: int = 300,
    cam_pos: Tuple[float, float, float] = (19.0, 20.0, -44.0),
    cam_target: Tuple[float, float, float] = (0.0, 16.0, 0.0),
    fov_deg: float = 34.0,
    bg_top: Tuple[int, int, int] = (16, 18, 28),
    bg_bot: Tuple[int, int, int] = (28, 26, 38),
) -> Image.Image:
    """
    Renders a 64x64 MC Player skin on exact vanilla ModelLayers.PLAYER / PLAYER_SLIM geometry:
      - Base boxes (y = 0..32u): legs 4x12x4, body 8x12x4, arms (4 or 3)x12x4, head 8x8x8
      - Inflated 2nd-layer overlays: hat (+0.50u), jacket/sleeves/pants (+0.25u)
      - Subtle heroic stance (slight arm sway & head tilt) with exact Box-UV mapping!
    """
    tex = np.asarray(skin_img.convert("RGBA"), dtype=np.float32)
    cv_helper = SkinCanvas(slim=slim)
    aw = 3 if slim else 4

    yy = np.linspace(0.0, 1.0, height, dtype=np.float32)[:, None, None]
    bg = np.array(bg_top, dtype=np.float32)[None, None, :] * (1.0 - yy) + np.array(bg_bot, dtype=np.float32)[None, None, :] * yy
    color_buf = np.broadcast_to(bg, (height, width, 3)).copy()
    z_buf = np.full((height, width), 1e9, dtype=np.float32)

    eye = np.array(cam_pos, dtype=np.float64)
    tgt = np.array(cam_target, dtype=np.float64)
    fwd = tgt - eye
    fwd /= np.linalg.norm(fwd)
    right = np.cross(fwd, np.array([0.0, 1.0, 0.0], dtype=np.float64))
    right /= np.linalg.norm(right)
    up = np.cross(right, fwd)

    f_len = (0.5 * height) / math.tan(math.radians(fov_deg * 0.5))
    cx, cy = width * 0.5, height * 0.5

    # Subtle studio floor disc & shadow
    px_g, py_g = np.meshgrid(np.arange(width, dtype=np.float32), np.arange(height, dtype=np.float32))
    dx_r = (px_g - cx) / f_len
    dy_r = (cy - py_g) / f_len
    ray_y = fwd[1] + dx_r * right[1] + dy_r * up[1]
    valid = ray_y < -1e-4
    t_hit = np.where(valid, -eye[1] / np.where(valid, ray_y, -1.0), 1e9)
    valid &= (t_hit > 0.5) & (t_hit < 200.0)
    if np.any(valid):
        wx = eye[0] + t_hit * (fwd[0] + dx_r * right[0] + dy_r * up[0])
        wz = eye[2] + t_hit * (fwd[2] + dx_r * right[2] + dy_r * up[2])
        d2 = wx * wx + wz * wz
        disk = valid & (d2 < 14.0 * 14.0)
        if np.any(disk):
            fade = np.clip(1.0 - np.sqrt(d2) / 14.0, 0.0, 1.0)
            shad = np.exp(-d2 / (6.5 * 6.5)) * 0.55
            fc = np.zeros((height, width, 3), dtype=np.float32)
            fc[..., 0], fc[..., 1], fc[..., 2] = 28.0, 31.0, 42.0
            fc *= (1.0 - shad[..., None])
            af = (fade * 0.85)[disk, None]
            color_buf[disk] = color_buf[disk] * (1.0 - af) + fc[disk] * af
            z_buf[disk] = (t_hit * (fwd[0] * (fwd[0] + dx_r * right[0] + dy_r * up[0])
                                    + fwd[1] * ray_y
                                    + fwd[2] * (fwd[2] + dx_r * right[2] + dy_r * up[2])))[disk]

    # Calibrated MC-like 3-point daylight studio lighting
    key_dir = np.array([0.45, 0.78, -0.43], dtype=np.float64)
    key_dir /= np.linalg.norm(key_dir)
    fill_dir = np.array([-0.62, 0.42, -0.66], dtype=np.float64)
    fill_dir /= np.linalg.norm(fill_dir)
    rim_dir = np.array([-0.30, 0.50, 0.81], dtype=np.float64)
    rim_dir /= np.linalg.norm(rim_dir)

    def rot_mat(rx_deg: float, ry_deg: float, rz_deg: float) -> np.ndarray:
        rx, ry, rz = map(math.radians, (rx_deg, ry_deg, rz_deg))
        cx_, sx_ = math.cos(rx), math.sin(rx)
        cy_, sy_ = math.cos(ry), math.sin(ry)
        cz_, sz_ = math.cos(rz), math.sin(rz)
        Rx = np.array([[1, 0, 0], [0, cx_, -sx_], [0, sx_, cx_]], dtype=np.float64)
        Ry = np.array([[cy_, 0, sy_], [0, 1, 0], [-sy_, 0, cy_]], dtype=np.float64)
        Rz = np.array([[cz_, -sz_, 0], [sz_, cz_, 0], [0, 0, 1]], dtype=np.float64)
        return Rz @ Ry @ Rx

    def project(pts: np.ndarray):
        rel = pts - eye[None, :]
        cz = rel @ fwd
        cp = rel @ right
        up_p = rel @ up
        inv_z = 1.0 / np.maximum(cz, 0.5)
        return cx + cp * f_len * inv_z, cy - up_p * f_len * inv_z, cz

    # Exact MC Player Model box list:
    # Note: In our world coords, +X is viewer's LEFT when looking from -Z? Wait:
    # Let's check: cam_pos=(+19, 20, -44) -> tgt=(0,16,0) => fwd=(-0.4, -0.08, +0.91).
    # right = cross(fwd, +Y) = (-fwd_z, 0, fwd_x) = (-0.91, 0, -0.4)!
    # So -X is viewer's RIGHT (character's LEFT), and +X is viewer's LEFT (character's RIGHT)!
    # Let's match exact MC Box-UV strip alignment:
    #   On Front face (-Z), UV x=0 is viewer's LEFT (+X, character's RIGHT), UV x=W is viewer's RIGHT (-X, character's LEFT)!
    #   Therefore:
    #     - Right Arm (character's right) sits at +X: x in [+4, +4+aw]
    #     - Left Arm  (character's left)  sits at -X: x in [-4-aw, -4]
    #     - Right Leg (character's right) sits at +X: x in [0, +4]
    #     - Left Leg  (character's left)  sits at -X: x in [-4, 0]
    parts = [
        # (part_name, frm(x0,y0,z0), to(x1,y1,z1), inflate, pivot, rot_deg, double_sided)
        ("right_leg",    (0.0,     0.0,  -2.0), (4.0,     12.0, 2.0), 0.00, (2.0, 12.0, 0.0), (2.0, 0.0, 0.0),  False),
        ("right_pants",  (0.0,     0.0,  -2.0), (4.0,     12.0, 2.0), 0.25, (2.0, 12.0, 0.0), (2.0, 0.0, 0.0),  True),
        ("left_leg",     (-4.0,    0.0,  -2.0), (0.0,     12.0, 2.0), 0.00, (-2.0, 12.0, 0.0), (-2.0, 0.0, 0.0), False),
        ("left_pants",   (-4.0,    0.0,  -2.0), (0.0,     12.0, 2.0), 0.25, (-2.0, 12.0, 0.0), (-2.0, 0.0, 0.0), True),
        ("body",         (-4.0,    12.0, -2.0), (4.0,     24.0, 2.0), 0.00, (0.0, 24.0, 0.0), (0.0, 0.0, 0.0),  False),
        ("jacket",       (-4.0,    12.0, -2.0), (4.0,     24.0, 2.0), 0.25, (0.0, 24.0, 0.0), (0.0, 0.0, 0.0),  True),
        ("right_arm",    (4.0,     12.0, -2.0), (4.0+aw,  24.0, 2.0), 0.00, (4.0+aw*0.5, 22.0, 0.0), (-5.0, 0.0, -4.0), False),
        ("right_sleeve", (4.0,     12.0, -2.0), (4.0+aw,  24.0, 2.0), 0.25, (4.0+aw*0.5, 22.0, 0.0), (-5.0, 0.0, -4.0), True),
        ("left_arm",     (-4.0-aw, 12.0, -2.0), (-4.0,    24.0, 2.0), 0.00, (-4.0-aw*0.5, 22.0, 0.0), (5.0, 0.0, 4.0),  False),
        ("left_sleeve",  (-4.0-aw, 12.0, -2.0), (-4.0,    24.0, 2.0), 0.25, (-4.0-aw*0.5, 22.0, 0.0), (5.0, 0.0, 4.0),  True),
        ("head",         (-4.0,    24.0, -4.0), (4.0,     32.0, 4.0), 0.00, (0.0, 24.0, 0.0), (0.0, -5.0, 0.0), False),
        ("hat",          (-4.0,    24.0, -4.0), (4.0,     32.0, 4.0), 0.50, (0.0, 24.0, 0.0), (0.0, -5.0, 0.0), True),
    ]

    for part_name, frm, to, inf, piv, rdeg, dbl in parts:
        rects = cv_helper.part_rects(part_name)
        R = rot_mat(*rdeg)
        P = np.array(piv, dtype=np.float64)
        x0, y0, z0 = frm[0] - inf, frm[1] - inf, frm[2] - inf
        x1, y1, z1 = to[0] + inf, to[1] + inf, to[2] + inf

        def to_w(pts):
            a = np.array(pts, dtype=np.float64) - P[None, :]
            return (a @ R.T) + P[None, :]

        # Quad vertices ordered [TL, TR, BR, BL] in UV space so u0..u1, v0..v1 align 1:1 with Minecraft!
        # +X = character's right (viewer's left on Front); -X = character's left (viewer's right on Front)
        faces = [
            ("front", [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)], (0.0, 0.0, -1.0)),
            ("back",  [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)], (0.0, 0.0, 1.0)),
            ("right", [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)], (1.0, 0.0, 0.0)),
            ("left",  [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)], (-1.0, 0.0, 0.0)),
            ("top",   [(x1, y1, z1), (x0, y1, z1), (x0, y1, z0), (x1, y1, z0)], (0.0, 1.0, 0.0)),
            ("bot",   [(x1, y0, z0), (x0, y0, z0), (x0, y0, z1), (x1, y0, z1)], (0.0, -1.0, 0.0)),
        ]
        for fname, corners, nloc in faces:
            u0, v0, fw, fh = rects[fname]
            vw = to_w(corners)
            nw = R @ np.array(nloc, dtype=np.float64)
            fc = vw.mean(axis=0)
            ndotv = float(np.dot(nw, eye - fc))
            if ndotv < 0.0:
                if not dbl:
                    continue
                neff = -nw
            else:
                neff = nw

            sx, sy, cz = project(vw)
            if np.any(cz <= 1.0):
                continue

            ndotl = max(0.0, float(np.dot(neff, key_dir)))
            ndotf = max(0.0, float(np.dot(neff, fill_dir)))
            ndotr = max(0.0, float(np.dot(neff, rim_dir)))
            light = (
                np.array([0.46, 0.48, 0.54], dtype=np.float32)
                + np.array([0.68, 0.66, 0.62], dtype=np.float32) * ndotl
                + np.array([0.24, 0.27, 0.34], dtype=np.float32) * ndotf
                + np.array([0.24, 0.20, 0.18], dtype=np.float32) * (ndotr ** 1.3)
            )

            uvs = np.array([[u0, v0], [u0 + fw, v0], [u0 + fw, v0 + fh], [u0, v0 + fh]], dtype=np.float32)
            inv_z = (1.0 / cz).astype(np.float32)
            uz = uvs[:, 0] * inv_z
            vz = uvs[:, 1] * inv_z

            for i0, i1, i2 in ((0, 1, 2), (0, 2, 3)):
                xa_, ya_ = sx[i0], sy[i0]
                xb_, yb_ = sx[i1], sy[i1]
                xc_, yc_ = sx[i2], sy[i2]
                mnx = max(0, int(math.floor(min(xa_, xb_, xc_))))
                mxx = min(width - 1, int(math.ceil(max(xa_, xb_, xc_))))
                mny = max(0, int(math.floor(min(ya_, yb_, yc_))))
                mxy = min(height - 1, int(math.ceil(max(ya_, yb_, yc_))))
                if mnx > mxx or mny > mxy:
                    continue
                area = (xb_ - xa_) * (yc_ - ya_) - (yb_ - ya_) * (xc_ - xa_)
                if abs(area) < 1e-4:
                    continue
                inv_a = 1.0 / area
                xs = np.arange(mnx, mxx + 1, dtype=np.float32)[None, :] + 0.5
                ys = np.arange(mny, mxy + 1, dtype=np.float32)[:, None] + 0.5
                w0 = ((xb_ - xs) * (yc_ - ys) - (yb_ - ys) * (xc_ - xs)) * inv_a
                w1 = ((xc_ - xs) * (ya_ - ys) - (yc_ - ys) * (xa_ - xs)) * inv_a
                w2 = 1.0 - w0 - w1
                mask = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
                if not np.any(mask):
                    continue
                iz = w0 * inv_z[i0] + w1 * inv_z[i1] + w2 * inv_z[i2]
                z = 1.0 / np.maximum(iz, 1e-6)
                sub_z = z_buf[mny:mxy + 1, mnx:mxx + 1]
                dok = mask & (z < sub_z)
                if not np.any(dok):
                    continue
                upx = (w0 * uz[i0] + w1 * uz[i1] + w2 * uz[i2]) * z
                vpx = (w0 * vz[i0] + w1 * vz[i1] + w2 * vz[i2]) * z
                iu = np.clip(np.floor(upx).astype(np.int32), u0, u0 + fw - 1)
                iv = np.clip(np.floor(vpx).astype(np.int32), v0, v0 + fh - 1)
                samp = tex[iv, iu]
                aok = dok & (samp[..., 3] >= 128.0)
                if not np.any(aok):
                    continue
                lit = np.clip(samp[..., :3] * light[None, None, :], 0.0, 255.0)
                sub_c = color_buf[mny:mxy + 1, mnx:mxx + 1]
                sub_c[aok] = lit[aok]
                sub_z[aok] = z[aok]

    return Image.fromarray(np.clip(color_buf, 0, 255).astype(np.uint8), "RGB")


# =============================================================================
# 6. Main Generator, Datapack Sync Verification & Gallery Builder
# =============================================================================

def load_profile_map() -> Dict[str, dict]:
    profiles: Dict[str, dict] = {}
    for p in sorted(PROFILES_DIR.glob("*.json")):
        d = json.loads(p.read_text(encoding="utf-8"))
        profiles[d["id"]] = d
    return profiles


def validate_skin_image(npc_id: str, img: Image.Image, slim: bool) -> Tuple[int, int]:
    assert img.size == (64, 64) and img.mode == "RGBA", f"{npc_id}: expected 64x64 RGBA, got {img.size} {img.mode}"
    arr = np.asarray(img)
    cv_check = SkinCanvas(slim=slim)

    # 1. Verify EVERY base body part is 100% opaque (alpha == 255)!
    base_parts = ("head", "body", "right_leg", "left_leg", "right_arm", "left_arm")
    base_opaque = 0
    for bp in base_parts:
        for fn, (x0, y0, fw, fh) in cv_check.part_rects(bp).items():
            sub_a = arr[y0:y0 + fh, x0:x0 + fw, 3]
            assert int((sub_a == 255).all()), f"{npc_id}: base {bp}.{fn} has transparent pixels!"
            base_opaque += fw * fh

    # 2. Verify EVERY 2nd-layer overlay uses clean binary alpha (0 or 255, ZERO blurry semi-alpha!)
    ov_parts = ("hat", "jacket", "right_pants", "left_pants", "right_sleeve", "left_sleeve")
    ov_px = 0
    for op in ov_parts:
        for fn, (x0, y0, fw, fh) in cv_check.part_rects(op).items():
            sub_a = arr[y0:y0 + fh, x0:x0 + fw, 3]
            bad = (sub_a != 0) & (sub_a != 255)
            assert not bool(bad.any()), f"{npc_id}: overlay {op}.{fn} has semi-transparent blur pixels!"
            ov_px += int((sub_a == 255).sum())
    assert ov_px >= 60, f"{npc_id}: overlay has too few pixels ({ov_px})!"
    return base_opaque, ov_px


def build_gallery(entries: List[Tuple[str, str, str, bool, Image.Image]]) -> None:
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    cols, rows = 3, 3
    vw, vh = 230, 310
    card_w = vw * 2 + 12
    card_h = vh + 42
    pad = 14
    hdr_h = 54
    sheet_w = pad + cols * (card_w + pad)
    sheet_h = hdr_h + pad + rows * (card_h + pad)

    sheet = Image.new("RGB", (sheet_w, sheet_h), (11, 13, 20))
    draw = ImageDraw.Draw(sheet)
    try:
        font_hdr = ImageFont.truetype("arial.ttf", 20)
        font_lbl = ImageFont.truetype("arial.ttf", 14)
        font_sub = ImageFont.truetype("arial.ttf", 11)
    except Exception:
        font_hdr = ImageFont.load_default()
        font_lbl = ImageFont.load_default()
        font_sub = ImageFont.load_default()

    draw.rectangle([0, 0, sheet_w, hdr_h - 2], fill=(16, 19, 30))
    draw.rectangle([0, hdr_h - 2, sheet_w, hdr_h], fill=(208, 162, 72))
    draw.text(
        (18, 15),
        "REALMBRIDGE RPG WAVE 4 | 9 CATACLYSM PIXEL-ART NPC SKINS (64x64 DUAL-LAYER | FRONT + BACK 3D QA)",
        fill=(242, 232, 204),
        font=font_hdr,
    )

    for idx, (npc_id, label, badge, slim, img) in enumerate(entries):
        r, c = divmod(idx, cols)
        ox = pad + c * (card_w + pad)
        oy = hdr_h + pad + r * (card_h + pad)

        draw.rectangle([ox, oy, ox + card_w, oy + card_h], fill=(17, 20, 32), outline=(58, 66, 94), width=1)
        draw.rectangle([ox + 1, oy + 1, ox + card_w - 1, oy + 32], fill=(22, 26, 42))
        draw.text((ox + 10, oy + 8), label, fill=(242, 234, 212), font=font_lbl)

        b_col = (224, 174, 72) if "WESTERN" in badge else ((76, 206, 184) if "EASTERN" in badge else (178, 146, 242))
        draw.rectangle([ox + card_w - 118, oy + 6, ox + card_w - 8, oy + 26], fill=(14, 16, 26), outline=b_col, width=1)
        draw.text((ox + card_w - 111, oy + 10), badge, fill=b_col, font=font_sub)

        front_view = render_player_skin_3d(
            img, slim=slim, width=vw, height=vh,
            cam_pos=(19.5, 20.0, -54.0), cam_target=(0.0, 16.5, 0.0), fov_deg=35.0,
        )
        back_view = render_player_skin_3d(
            img, slim=slim, width=vw, height=vh,
            cam_pos=(-19.5, 20.0, 54.0), cam_target=(0.0, 16.5, 0.0), fov_deg=35.0,
        )
        sheet.paste(front_view, (ox + 4, oy + 36))
        sheet.paste(back_view, (ox + vw + 8, oy + 36))
        draw.text((ox + 12, oy + 42), "FRONT", fill=(176, 186, 210), font=font_sub)
        draw.text((ox + vw + 16, oy + 42), "BACK", fill=(176, 186, 210), font=font_sub)

    out_path = PREVIEW_DIR / "v1_npcs_gallery.png"
    sheet.save(out_path)
    if BRAIN_OVERVIEW_DST.parent.exists():
        shutil.copy2(out_path, BRAIN_OVERVIEW_DST)
    print(f"[prev ] Saved 9-NPC Front+Back 3D gallery -> {out_path}")


def main() -> None:
    profiles = load_profile_map()
    assert len(profiles) == 9, f"Expected 9 NPC profiles in {PROFILES_DIR}, found {len(profiles)}"
    OUT_TEX_DIR.mkdir(parents=True, exist_ok=True)

    rendered_entries: List[Tuple[str, str, str, bool, Image.Image]] = []
    for npc_id, label, badge, builder in NPC_SPECS:
        assert npc_id in profiles, f"NPC {npc_id} missing from {PROFILES_DIR}!"
        prof = profiles[npc_id]
        app = prof["appearance"]
        slim = bool(app.get("slim_arms", False))
        skin_rel = app["skin_texture"]
        out_file = REPO_ROOT / "src/main/resources/assets/realmbridge" / skin_rel
        assert out_file.parent == OUT_TEX_DIR, f"Unexpected path {out_file}"

        img = builder(slim)
        base_px, ov_px = validate_skin_image(npc_id, img, slim)
        img.save(out_file)
        arm_tag = "SLIM(3px)" if slim else "WIDE(4px)"
        print(f"[npc  ] {out_file.name:<32} | {arm_tag:<9} | base={base_px:4d}px | overlay={ov_px:4d}px | OK")
        rendered_entries.append((npc_id, label, badge, slim, img))

    build_gallery(rendered_entries)
    print(f"[done ] Generated & verified all 9/9 Wave 4 Cataclysm dual-layer 64x64 NPC skins!")


if __name__ == "__main__":
    main()
