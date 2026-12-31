"""
tex_painter.py — Crisp 32px/block (2x density) Pixel-Art Material & Motif Painter
for Boss 1 (Ashen Feather Lord Alkas) and the Holy Flame Rune Pillar.

Every face is painted in local pixel space (pw x ph) and returns (diffuse_RGBA, emissive_RGBA).
Uses hue-shifted dark-fantasy palettes, forged bevels, baked crevice AO, gold filigree,
alpha-cutout ragged fringes/feathers, and high-contrast emissive runes/embers.
"""

from __future__ import annotations

import math
from typing import Dict, Tuple

import numpy as np
from PIL import Image

from mc_model_kit import Cube


# =============================================================================
# Curated Hue-Shifted Dark-Fantasy Palettes (RGB tuples)
# =============================================================================

STEEL = [
    (18, 19, 26),    # 0 deep crevice AO
    (28, 30, 40),    # 1 shadow obsidian steel
    (43, 46, 60),    # 2 mid dark armor
    (64, 69, 88),    # 3 lit forged plate
    (94, 102, 126),  # 4 crisp edge highlight
    (138, 148, 174), # 5 honed specular glint
]

DARK_IRON = [
    (14, 13, 18),
    (22, 22, 29),
    (34, 34, 44),
    (50, 52, 66),
    (74, 78, 96),
]

GOLD = [
    (58, 38, 14),    # 0 deep antique bronze shadow
    (102, 70, 24),   # 1 tarnished gold dark
    (156, 112, 38),  # 2 cathedral gold mid
    (208, 160, 66),  # 3 bright gold highlight
    (246, 214, 122), # 4 gold specular glint
]

CRIMSON_CLOTH = [
    (22, 10, 14),    # 0 deep burnt wine fold
    (46, 15, 20),    # 1 dark sanctuary crimson
    (78, 24, 30),    # 2 mid velvet crimson
    (112, 36, 40),   # 3 lit cloth ridge
    (18, 15, 20),    # 4 scorched ash soot
]

LEATHER = [
    (24, 16, 14),
    (42, 28, 22),
    (64, 44, 34),
    (88, 62, 46),
]

BASALT = [
    (18, 18, 22),
    (30, 31, 37),
    (46, 48, 56),
    (66, 68, 78),
    (88, 92, 104),
]

# Black-flame & Molten Ember ramp
EMBER = [
    (36, 12, 42),    # 0 black-flame violet-char edge
    (124, 24, 14),   # 1 deep crimson magma
    (208, 56, 16),   # 2 scorching orange-red
    (255, 118, 24),  # 3 blazing ember orange
    (255, 204, 72),  # 4 solar gold core
    (255, 246, 204), # 5 incandescent white-hot
]


def _hash2d(x: np.ndarray, y: np.ndarray, seed: int) -> np.ndarray:
    h = (x.astype(np.int64) * 374761393 + y.astype(np.int64) * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF).astype(np.float32) / 65535.0


def _seed_for(name: str, face: str) -> int:
    s = 2166136261
    for ch in f"{name}:{face}":
        s = ((s ^ ord(ch)) * 16777619) & 0xFFFFFFFF
    return s


def _make_canvas(pw: int, ph: int, rgba=(0, 0, 0, 255)) -> np.ndarray:
    arr = np.zeros((ph, pw, 4), dtype=np.uint8)
    arr[..., 0] = rgba[0]
    arr[..., 1] = rgba[1]
    arr[..., 2] = rgba[2]
    arr[..., 3] = rgba[3]
    return arr


def _set_px(arr: np.ndarray, x: int, y: int, col: Tuple[int, ...], alpha: int = 255):
    ph, pw = arr.shape[:2]
    if 0 <= x < pw and 0 <= y < ph:
        arr[y, x, 0] = col[0]
        arr[y, x, 1] = col[1]
        arr[y, x, 2] = col[2]
        arr[y, x, 3] = alpha


def _fill_rect(arr: np.ndarray, x0: int, y0: int, x1: int, y1: int, col: Tuple[int, int, int], alpha: int = 255):
    ph, pw = arr.shape[:2]
    x0 = max(0, min(pw, x0))
    x1 = max(0, min(pw, x1))
    y0 = max(0, min(ph, y0))
    y1 = max(0, min(ph, y1))
    if x1 > x0 and y1 > y0:
        arr[y0:y1, x0:x1, :3] = col
        arr[y0:y1, x0:x1, 3] = alpha


def _paint_beveled_plate(
    pw: int,
    ph: int,
    palette,
    seed: int,
    gold_trim: bool = False,
    gold_top: bool = False,
    gold_bot: bool = False,
    rivets: bool = False,
    scratches: bool = True,
    vertical_bands: int = 0,
    horizontal_bands: int = 0,
    ember_cracks: bool = False,
) -> Tuple[np.ndarray, np.ndarray]:
    diff = _make_canvas(pw, ph, (*palette[2], 255))
    emis = _make_canvas(pw, ph, (0, 0, 0, 0))

    xs, ys = np.meshgrid(np.arange(pw), np.arange(ph))
    n = _hash2d(xs, ys, seed)

    # Forged subtle metallic texture + top-to-bottom vertical sheen
    v_grad = 1.0 - (ys / max(1.0, ph - 1.0))
    tone = 1.6 + v_grad * 1.15 + (n - 0.5) * 0.95
    idx = np.clip(np.round(tone).astype(np.int32), 1, min(3, len(palette) - 1))
    pal_arr = np.array(palette, dtype=np.uint8)
    diff[..., :3] = pal_arr[idx]

    # Subtle horizontal lamellar armor grooves
    if horizontal_bands > 0 and ph >= 6:
        step = max(3, ph // horizontal_bands)
        for y in range(step, ph - 1, step):
            diff[y, :, :3] = palette[0]
            if y + 1 < ph:
                diff[y + 1, :, :3] = palette[min(3, len(palette) - 1)]

    if vertical_bands > 0 and pw >= 6:
        step = max(3, pw // vertical_bands)
        for x in range(step, pw - 1, step):
            diff[:, x, :3] = palette[0]
            if x + 1 < pw:
                diff[:, x + 1, :3] = palette[min(3, len(palette) - 1)]

    # Crisp 1px directional bevels
    if pw >= 3 and ph >= 3:
        diff[0, :, :3] = palette[min(4, len(palette) - 1)]
        diff[:, 0, :3] = palette[min(3, len(palette) - 1)]
        diff[ph - 1, :, :3] = palette[0]
        diff[:, pw - 1, :3] = palette[0]
        if pw >= 6 and ph >= 6:
            diff[1, 1:-1, :3] = palette[min(3, len(palette) - 1)]
            diff[ph - 2, 1:-1, :3] = palette[1]

    # Optional gold filigree trim
    if gold_trim and pw >= 6 and ph >= 6:
        # Outer 1px dark iron lip, then 1-2px gold border
        for x in range(1, pw - 1):
            diff[1, x, :3] = GOLD[3] if (x % 2 == 0) else GOLD[2]
            diff[ph - 2, x, :3] = GOLD[1] if (x % 2 == 0) else GOLD[2]
        for y in range(1, ph - 1):
            diff[y, 1, :3] = GOLD[3] if (y % 2 == 0) else GOLD[2]
            diff[y, pw - 2, :3] = GOLD[1]
        # Corner glints
        _set_px(diff, 1, 1, GOLD[4])
        _set_px(diff, pw - 2, 1, GOLD[3])
        _set_px(diff, 1, ph - 2, GOLD[2])
        _set_px(diff, pw - 2, ph - 2, GOLD[0])
    else:
        if gold_top and ph >= 4:
            _fill_rect(diff, 0, 0, pw, min(2, ph), GOLD[3])
            if ph >= 3:
                _fill_rect(diff, 0, 2, pw, 3, palette[0])
        if gold_bot and ph >= 4:
            _fill_rect(diff, 0, ph - 2, pw, ph, GOLD[2])
            _fill_rect(diff, 0, ph - 1, pw, ph, GOLD[1])
            if ph >= 4:
                _fill_rect(diff, 0, ph - 3, pw, ph - 2, palette[0])

    # Rivets at corners
    if rivets and pw >= 8 and ph >= 8:
        pts = [(2, 2), (pw - 3, 2), (2, ph - 3), (pw - 3, ph - 3)]
        for rx, ry in pts:
            _set_px(diff, rx, ry, GOLD[4])
            _set_px(diff, rx + 1, ry + 1, palette[0])

    # Subtle battle scars
    if scratches and pw >= 10 and ph >= 10:
        r0 = int(n[0, 0] * 100)
        sx = 2 + (r0 % max(1, pw - 6))
        sy = 2 + ((r0 // 3) % max(1, ph - 6))
        for k in range(min(4, pw - sx - 1, ph - sy - 1)):
            _set_px(diff, sx + k, sy + k, palette[0])
            _set_px(diff, sx + k, sy + k - 1, palette[min(4, len(palette) - 1)])

    # Organic branching molten magma cracks in battle-worn armor
    if ember_cracks and pw >= 8 and ph >= 8:
        cx = pw // 2
        cy = ph // 2
        r0 = (seed % 7) - 3
        pts = [
            (cx - 3, cy - 2), (cx - 2, cy - 1), (cx - 1, cy - 1),
            (cx, cy), (cx + 1, cy + 1), (cx + 2, cy + 1), (cx + 3, cy + 2),
            (cx, cy - 1), (cx + 1, cy - 2), (cx - 1, cy + 1),
        ]
        for idx_p, (px, py) in enumerate(pts):
            px += (r0 // 3)
            if 2 <= px < pw - 2 and 2 <= py < ph - 2:
                # Dark scorched soot halo around crack
                for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    if 2 <= px + ox < pw - 2 and 2 <= py + oy < ph - 2:
                        _set_px(diff, px + ox, py + oy, EMBER[0])
                col = EMBER[4] if idx_p == 3 else (EMBER[3] if idx_p in (2, 4, 7) else EMBER[2])
                _set_px(diff, px, py, col)
                _set_px(emis, px, py, col, 245 if idx_p <= 4 else 185)

    return diff, emis


def _paint_helm_front(pw: int, ph: int, seed: int) -> Tuple[np.ndarray, np.ndarray]:
    """Menacing Gothic Fallen Paladin Greathelm front face with blazing slit eyes & iron grille."""
    diff, emis = _paint_beveled_plate(pw, ph, STEEL, seed, gold_top=True, gold_bot=False, scratches=False)

    # Central raised Gothic gold nasal ridge
    cx = pw // 2
    for y in range(2, ph - 2):
        _set_px(diff, cx - 1, y, GOLD[3])
        _set_px(diff, cx, y, GOLD[2])

    # Deep pitch-black T-visor recess
    eye_y = int(ph * 0.36)
    visor_h = max(3, int(ph * 0.16))
    margin_x = max(2, pw // 7)
    _fill_rect(diff, margin_x, eye_y, pw - margin_x, eye_y + visor_h, (6, 4, 10))
    # Gold brow overhang above visor
    _fill_rect(diff, margin_x - 1, eye_y - 1, pw - margin_x + 1, eye_y, GOLD[3])
    _fill_rect(diff, margin_x - 1, eye_y - 2, pw - margin_x + 1, eye_y - 1, GOLD[1])
    # Dark steel cheek guard frame under visor
    _fill_rect(diff, margin_x, eye_y + visor_h, pw - margin_x, eye_y + visor_h + 1, STEEL[4])

    # Fierce narrow slanted glowing molten-amber eyes (wide & predatory!)
    ey = eye_y + visor_h // 2
    for side in (-1, 1):
        for dx in range(1, max(4, pw // 4)):
            px = cx + side * dx - (1 if side < 0 else 0)
            if not (margin_x + 1 <= px < pw - margin_x - 1):
                continue
            # Sharp predatory V-brow slant upward toward outer corners
            py = ey + (0 if dx <= 2 else -1)
            col = EMBER[5] if dx == 2 else (EMBER[4] if dx in (1, 3) else EMBER[3])
            _set_px(diff, px, py, col)
            _set_px(emis, px, py, col, 255)
            if dx <= 3:
                _set_px(diff, px, py + 1, EMBER[2])
                _set_px(emis, px, py + 1, EMBER[2], 200)

    # Vertical nasal steel bridge separating the two eyes
    _fill_rect(diff, cx - 1, eye_y, cx + 1, eye_y + visor_h + 1, STEEL[2])
    _set_px(diff, cx - 1, eye_y, GOLD[3])
    _set_px(diff, cx, eye_y, GOLD[2])

    # Lower Gothic breather-grille slits
    grille_y0 = eye_y + visor_h + 2
    grille_y1 = ph - 2
    for gx in range(margin_x + 1, pw - margin_x - 1, 2):
        if abs(gx - cx) <= 1:
            continue
        _fill_rect(diff, gx, grille_y0, gx + 1, grille_y1, (8, 7, 12))
        if grille_y0 + 1 < grille_y1:
            # Subtle inner furnace glow inside the lowest breathing vents
            _set_px(diff, gx, grille_y0 + 1, EMBER[1])
            _set_px(emis, gx, grille_y0 + 1, EMBER[1], 140)

    return diff, emis


def _paint_chest_core(pw: int, ph: int, seed: int) -> Tuple[np.ndarray, np.ndarray]:
    """Fallen Paladin chest plastron with Black-Flame Reliquary Core imprisoned behind iron rib bars."""
    diff, emis = _paint_beveled_plate(pw, ph, STEEL, seed, gold_trim=True, rivets=True, scratches=False)

    cx = pw // 2
    cy = int(ph * 0.44)
    rx = max(3, int(pw * 0.24))
    ry = max(3, int(ph * 0.26))

    # Recessed Gothic diamond/oval furnace cage
    for y in range(cy - ry - 1, cy + ry + 2):
        for x in range(cx - rx - 1, cx + rx + 2):
            if not (0 <= x < pw and 0 <= y < ph):
                continue
            dx = abs(x - cx) / max(1.0, rx)
            dy = abs(y - cy) / max(1.0, ry)
            d = dx * 0.85 + dy * 0.85
            if d <= 1.0:
                if d < 0.30:
                    c = EMBER[5]
                elif d < 0.55:
                    c = EMBER[4]
                elif d < 0.80:
                    c = EMBER[3]
                else:
                    c = EMBER[1]
                _set_px(diff, x, y, c)
                _set_px(emis, x, y, c, 255)
            elif d <= 1.22:
                # Ornate gold cage frame
                _set_px(diff, x, y, GOLD[3] if y < cy else GOLD[1])

    # Crisp dark iron Gothic cathedral cage bars crisscrossing the imprisoned furnace heart!
    for bx in (-rx // 2 - 1, 0, rx // 2 + 1):
        for y in range(cy - ry, cy + ry + 1):
            px = cx + bx
            if 0 <= px < pw and 0 <= y < ph:
                dx = abs(px - cx) / max(1.0, rx)
                dy = abs(y - cy) / max(1.0, ry)
                if dx * 0.85 + dy * 0.85 <= 1.05:
                    if abs(y - cy) > 1 or bx != 0:
                        _set_px(diff, px, y, DARK_IRON[1])
                        _set_px(emis, px, y, (0, 0, 0), 0)
                        if bx == 0 and abs(y - cy) > 2:
                            _set_px(diff, px - 1, y, DARK_IRON[0])
                            _set_px(emis, px - 1, y, (0, 0, 0), 0)
    # Horizontal iron cage crossbar
    for x in range(cx - rx, cx + rx + 1):
        if abs(x - cx) >= 2 and 0 <= x < pw:
            _set_px(diff, x, cy, DARK_IRON[1])
            _set_px(emis, x, cy, (0, 0, 0), 0)

    # Diagonal golden Gothic chevron ribs below heart
    for k in range(2, min(pw // 2 - 2, ph - (cy + ry) - 2)):
        yy = cy + ry + 1 + k // 2
        if yy < ph - 2:
            _set_px(diff, cx - k - 1, yy, GOLD[2])
            _set_px(diff, cx + k, yy, GOLD[2])

    return diff, emis


def _paint_shield_front(pw: int, ph: int, seed: int) -> Tuple[np.ndarray, np.ndarray]:
    """Gothic Sanctum Tower Shield with thick gold border, rivets, and cracked glowing Winged-Cross emblem."""
    diff, emis = _paint_beveled_plate(pw, ph, DARK_IRON, seed, scratches=True)

    # Heavy 2px gilded Gothic frame + inner bevel
    for b in range(2):
        col_top = GOLD[4] if b == 0 else GOLD[2]
        col_bot = GOLD[1] if b == 0 else GOLD[0]
        _fill_rect(diff, b, b, pw - b, b + 1, col_top)
        _fill_rect(diff, b, ph - 1 - b, pw - b, ph - b, col_bot)
        _fill_rect(diff, b, b, b + 1, ph - b, GOLD[3] if b == 0 else GOLD[1])
        _fill_rect(diff, pw - 1 - b, b, pw - b, ph - b, GOLD[2] if b == 0 else GOLD[0])

    # Inner dark crease line
    _fill_rect(diff, 2, 2, pw - 2, 3, STEEL[0])
    _fill_rect(diff, 2, ph - 3, pw - 2, ph - 2, STEEL[0])
    _fill_rect(diff, 2, 2, 3, ph - 2, STEEL[0])
    _fill_rect(diff, pw - 3, 2, pw - 2, ph - 2, STEEL[0])

    # Perimeter rivets
    for ry in range(4, ph - 4, max(4, ph // 6)):
        _set_px(diff, 1, ry, GOLD[4])
        _set_px(diff, pw - 2, ry, GOLD[4])

    cx = pw // 2
    cy = int(ph * 0.42)

    # Embossed Gothic Winged-Cross Cathedral Emblem (gold + blazing lava cracks!)
    # Vertical shaft of cross
    _fill_rect(diff, cx - 2, 5, cx + 2, ph - 5, GOLD[2])
    _fill_rect(diff, cx - 1, 5, cx + 1, ph - 5, GOLD[3])
    # Horizontal crossbars
    bar_w = max(4, int(pw * 0.36))
    _fill_rect(diff, cx - bar_w, cy - 2, cx + bar_w, cy + 2, GOLD[2])
    _fill_rect(diff, cx - bar_w + 1, cy - 1, cx + bar_w - 1, cy + 1, GOLD[3])

    # Swept wing feathers flanking the cross upper half
    for w in range(1, max(3, int(pw * 0.34))):
        wy_top = cy - 4 - w // 2
        wy_bot = cy - 2 + w // 3
        for side in (-1, 1):
            px = cx + side * (2 + w)
            if 3 <= px < pw - 3:
                _fill_rect(diff, px, max(4, wy_top), px + 1, min(ph - 5, wy_bot), GOLD[3] if w % 2 else GOLD[2])

    # Central molten black-flame fissure bursting through the broken cross!
    for dy in range(-4, 5):
        for dx in range(-3, 4):
            dist = math.hypot(dx * 1.1, dy * 0.85)
            if dist <= 3.2:
                col = EMBER[5] if dist < 1.1 else (EMBER[4] if dist < 2.0 else EMBER[3])
                _set_px(diff, cx + dx, cy + dy, col)
                _set_px(emis, cx + dx, cy + dy, col, 255)

    # Radiating lava fractures cracking outward from the broken core
    cracks = [
        [(0, 0), (1, -3), (2, -5), (3, -7), (5, -9)],
        [(0, 0), (-2, -2), (-4, -4), (-5, -7)],
        [(0, 0), (2, 2), (4, 4), (5, 7), (6, 10)],
        [(0, 0), (-1, 3), (-3, 6), (-4, 9), (-5, 12)],
    ]
    for path in cracks:
        for i in range(len(path) - 1):
            x0, y0 = cx + path[i][0], cy + path[i][1]
            x1, y1 = cx + path[i + 1][0], cy + path[i + 1][1]
            steps = max(abs(x1 - x0), abs(y1 - y0), 1)
            for s_i in range(steps + 1):
                px = int(round(x0 + (x1 - x0) * s_i / steps))
                py = int(round(y0 + (y1 - y0) * s_i / steps))
                if 3 <= px < pw - 3 and 3 <= py < ph - 3:
                    col = EMBER[4] if i == 0 else (EMBER[3] if i <= 2 else EMBER[2])
                    _set_px(diff, px, py, col)
                    _set_px(emis, px, py, col, 240 if i <= 2 else 180)

    return diff, emis


def _paint_sword_blade(pw: int, ph: int, face: str, seed: int) -> Tuple[np.ndarray, np.ndarray]:
    """Ashen Black-Flame Greatsword blade: bright honed steel bevels + blazing molten central fuller."""
    diff = _make_canvas(pw, ph, (*STEEL[1], 255))
    emis = _make_canvas(pw, ph, (0, 0, 0, 0))
    xs, ys = np.meshgrid(np.arange(pw), np.arange(ph))
    n = _hash2d(xs, ys, seed)

    cx = (pw - 1) * 0.5
    if face in ("north", "south") and pw >= 4:
        for y in range(ph):
            # Subtle pulsing runic molten intensity down the blade
            pulse = 0.5 + 0.5 * math.sin(y * 0.55)
            for x in range(pw):
                dist_edge = min(x, pw - 1 - x)
                dist_mid = abs(x - cx)
                if dist_edge == 0:
                    # Razor honed silver-steel cutting edge with subtle flame notch
                    if (y % 7 == 3) and ph >= 10:
                        _set_px(diff, x, y, EMBER[3])
                        _set_px(emis, x, y, EMBER[3], 220)
                    else:
                        _set_px(diff, x, y, STEEL[5] if (y + x) % 3 else STEEL[4])
                elif dist_edge == 1 and pw >= 6:
                    _set_px(diff, x, y, STEEL[3] if n[y, x] > 0.35 else STEEL[2])
                elif dist_mid <= max(0.8, pw * 0.16):
                    # Blazing molten black-flame fuller vein right down the center!
                    if y >= 2 and y < ph - 1:
                        c = EMBER[5] if pulse > 0.72 else (EMBER[4] if pulse > 0.35 else EMBER[3])
                        _set_px(diff, x, y, c)
                        _set_px(emis, x, y, c, 255)
                    else:
                        _set_px(diff, x, y, EMBER[2])
                        _set_px(emis, x, y, EMBER[2], 220)
                elif dist_mid <= max(1.6, pw * 0.30):
                    # Abyssal scorched black-flame rim flanking the fuller
                    if (y % 5 == 0) and pulse > 0.5:
                        _set_px(diff, x, y, EMBER[2])
                        _set_px(emis, x, y, EMBER[2], 190)
                    else:
                        _set_px(diff, x, y, EMBER[0] if n[y, x] > 0.45 else DARK_IRON[1])
                else:
                    _set_px(diff, x, y, STEEL[2] if n[y, x] > 0.4 else STEEL[1])
    else:
        # Thin blade edges (east/west/up/down): bright steel bevel + subtle glowing seam
        for y in range(ph):
            for x in range(pw):
                if (y % 6 == 2) and ph >= 8:
                    _set_px(diff, x, y, EMBER[3])
                    _set_px(emis, x, y, EMBER[3], 210)
                else:
                    _set_px(diff, x, y, STEEL[4] if (x == 0) else STEEL[3])

    return diff, emis


def _paint_wing_feather(pw: int, ph: int, face: str, seed: int, glow_ratio: float = 0.42) -> Tuple[np.ndarray, np.ndarray]:
    """
    Charred Obsidian -> Glowing Incandescent Ember Seraph Feather blade.
    Supports alpha-cutout tapered tip & ragged feather barb notches on north/south faces!
    """
    diff = _make_canvas(pw, ph, (0, 0, 0, 0))
    emis = _make_canvas(pw, ph, (0, 0, 0, 0))
    xs, ys = np.meshgrid(np.arange(pw), np.arange(ph))
    n = _hash2d(xs, ys, seed)

    if face in ("north", "south"):
        cx = (pw - 1) * 0.5
        for y in range(ph):
            # y=0 is top (attached to wing spar), y=ph-1 is bottom/outer glowing cinder tip!
            t = y / max(1.0, ph - 1.0)
            # Taper feather silhouette toward pointed charred tip
            half_w = (pw * 0.5) * (1.0 - max(0.0, (t - 0.52) / 0.50) ** 1.25)
            # Feather barb notches on outer margins
            notch = 1.0 if ((y % 5 == 2) and t > 0.25 and t < 0.88) else 0.0
            for x in range(pw):
                dx = abs(x - cx)
                if dx > half_w - notch + 0.15:
                    continue  # transparent alpha cutout!

                # Central dark iron/obsidian rachis shaft
                is_shaft = dx < max(0.7, pw * 0.12) and t < 0.78
                # Determine ember progression (tips burn bright orange-gold, base is charred soot-obsidian)
                ember_t = (t - (1.0 - glow_ratio)) / max(0.05, glow_ratio)
                # Edge embers creep up the ragged edges
                edge_bonus = 0.22 if (dx > half_w - 1.5 and t > 0.35) else 0.0
                e_val = ember_t + edge_bonus + (n[y, x] - 0.5) * 0.22

                if is_shaft:
                    c = EMBER[2] if t > 0.72 else DARK_IRON[3]
                    _set_px(diff, x, y, c)
                    if t > 0.72:
                        _set_px(emis, x, y, c, 190)
                elif e_val >= 0.96:
                    _set_px(diff, x, y, EMBER[5])
                    _set_px(emis, x, y, EMBER[5], 245)
                elif e_val >= 0.64:
                    _set_px(diff, x, y, EMBER[4])
                    _set_px(emis, x, y, EMBER[4], 235)
                elif e_val >= 0.32:
                    _set_px(diff, x, y, EMBER[3])
                    _set_px(emis, x, y, EMBER[3], 230)
                elif e_val >= 0.10:
                    _set_px(diff, x, y, EMBER[1])
                    _set_px(emis, x, y, EMBER[1], 185)
                elif e_val >= -0.08:
                    _set_px(diff, x, y, EMBER[0])
                else:
                    # Organic V-chevron feathered barbs angling cleanly outward from central shaft!
                    vane_phase = int(round(y - dx * 1.4))
                    is_barb_ridge = (vane_phase % 4 == 0)
                    is_barb_gap = (vane_phase % 4 == 2)
                    if is_barb_ridge:
                        c = DARK_IRON[3]
                    elif is_barb_gap:
                        c = DARK_IRON[0]
                    else:
                        c = DARK_IRON[2] if n[y, x] > 0.35 else DARK_IRON[1]
                    _set_px(diff, x, y, c)
    else:
        # Solid thin edge faces of a 1-unit thick feather
        for y in range(ph):
            t = y / max(1.0, ph - 1.0)
            if t > 0.85:
                continue  # match pointed tip cutout
            for x in range(pw):
                if t > 1.0 - glow_ratio * 0.7:
                    c = EMBER[4] if t > 0.75 else EMBER[3]
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, c, 240)
                else:
                    _set_px(diff, x, y, DARK_IRON[2])

    return diff, emis


def _paint_cape_or_tabard(
    pw: int,
    ph: int,
    face: str,
    seed: int,
    tattered_bottom: bool = False,
    gold_heraldry: bool = False,
) -> Tuple[np.ndarray, np.ndarray]:
    """Scorched crimson sanctuary cloak/tabard with folds, gold trim, tattered burnt hem & sparks."""
    diff = _make_canvas(pw, ph, (0, 0, 0, 0))
    emis = _make_canvas(pw, ph, (0, 0, 0, 0))
    xs, ys = np.meshgrid(np.arange(pw), np.arange(ph))
    n = _hash2d(xs, ys, seed)

    # Precompute tattered bottom height per column
    col_cut = np.full(pw, ph, dtype=np.int32)
    if tattered_bottom and face in ("north", "south") and ph >= 6:
        for x in range(pw):
            wave = math.sin(x * 0.85 + seed * 0.01) * 1.8 + math.cos(x * 1.7) * 1.2
            cut = int(round(ph - 1.8 - abs(wave)))
            col_cut[x] = max(ph // 2, min(ph, cut))

    cx = pw // 2
    for y in range(ph):
        for x in range(pw):
            if y >= col_cut[x]:
                continue  # alpha cutout tattered fringe!

            dist_bot = col_cut[x] - 1 - y
            # Vertical fabric drape folds
            fold = math.sin(x * 0.75) * 0.5 + 0.5
            # Scorched ash edge creeps up from the ragged bottom
            if tattered_bottom and dist_bot == 0:
                if n[y, x] > 0.62:
                    _set_px(diff, x, y, EMBER[3])
                    _set_px(emis, x, y, EMBER[3], 240)
                else:
                    _set_px(diff, x, y, CRIMSON_CLOTH[4])
            elif tattered_bottom and dist_bot == 1:
                if n[y, x] > 0.78:
                    _set_px(diff, x, y, EMBER[2])
                    _set_px(emis, x, y, EMBER[2], 190)
                else:
                    _set_px(diff, x, y, CRIMSON_CLOTH[4])
            elif tattered_bottom and dist_bot == 2:
                _set_px(diff, x, y, CRIMSON_CLOTH[0])
            else:
                # Gold vertical edge trim on cloak/tabard sides
                if face in ("north", "south") and (x == 1 or x == pw - 2) and pw >= 6:
                    _set_px(diff, x, y, GOLD[2] if y % 2 == 0 else GOLD[1])
                elif gold_heraldry and face in ("north", "south") and pw >= 8 and abs(x - cx) <= 1 and y >= 2 and y < col_cut[x] - 4:
                    _set_px(diff, x, y, GOLD[3] if x == cx else GOLD[2])
                elif gold_heraldry and face in ("north", "south") and pw >= 8 and abs(y - ph // 3) <= 1 and abs(x - cx) <= pw // 4:
                    _set_px(diff, x, y, GOLD[3])
                else:
                    if fold > 0.68:
                        c = CRIMSON_CLOTH[3]
                    elif fold > 0.35:
                        c = CRIMSON_CLOTH[2]
                    elif fold > 0.15:
                        c = CRIMSON_CLOTH[1]
                    else:
                        c = CRIMSON_CLOTH[0]
                    _set_px(diff, x, y, c)

    return diff, emis


def _paint_ember_core(pw: int, ph: int, seed: int, palette_shift: str = "hot") -> Tuple[np.ndarray, np.ndarray]:
    """Incandescent blazing ember/holy-flame crystal or glowing halo material."""
    diff = _make_canvas(pw, ph, (*EMBER[3], 255))
    emis = _make_canvas(pw, ph, (*EMBER[3], 255))
    cx = (pw - 1) * 0.5
    cy = (ph - 1) * 0.5
    xs, ys = np.meshgrid(np.arange(pw), np.arange(ph))
    n = _hash2d(xs, ys, seed)

    for y in range(ph):
        for x in range(pw):
            dx = (x - cx) / max(1.0, pw * 0.5)
            dy = (y - cy) / max(1.0, ph * 0.5)
            d = math.hypot(dx, dy) + (n[y, x] - 0.5) * 0.25
            if palette_shift == "halo":
                # Refined antique tarnished-gold shattered relic ring with subtle molten glowing inner edge!
                if d < 0.38:
                    c = EMBER[4]
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, EMBER[3], 210)
                elif d < 0.72:
                    c = GOLD[3]
                    _set_px(diff, x, y, c)
                    _set_px(emis, x, y, EMBER[2], 125)
                else:
                    c = GOLD[1]
                    _set_px(diff, x, y, c)
            else:
                if d < 0.35:
                    c = EMBER[5]
                elif d < 0.65:
                    c = EMBER[4]
                elif d < 0.95:
                    c = EMBER[3]
                else:
                    c = EMBER[2]
                _set_px(diff, x, y, c)
                _set_px(emis, x, y, c, 255)
    return diff, emis


def _paint_rune_pillar_stone(pw: int, ph: int, face: str, seed: int, has_runes: bool = False) -> Tuple[np.ndarray, np.ndarray]:
    """Fluted Gothic volcanic basalt masonry with iron bands & carved glowing holy-flame runes."""
    diff, emis = _paint_beveled_plate(pw, ph, BASALT, seed, horizontal_bands=4 if ph >= 16 else 0, scratches=True)

    # Vertical carved masonry fluting
    if has_runes and face in ("north", "south", "east", "west") and pw >= 12 and ph >= 20:
        cx = pw // 2
        # Fluted vertical shadows flanking center rune channel
        _fill_rect(diff, 2, 1, 3, ph - 1, BASALT[0])
        _fill_rect(diff, pw - 3, 1, pw - 2, ph - 1, BASALT[0])
        _fill_rect(diff, 3, 1, 4, ph - 1, BASALT[3])
        _fill_rect(diff, pw - 4, 1, pw - 3, ph - 1, BASALT[3])

        # Iron clamping straps top & bottom
        for band_y in (3, ph - 5):
            _fill_rect(diff, 0, band_y, pw, band_y + 2, DARK_IRON[2])
            _fill_rect(diff, 0, band_y, pw, band_y + 1, GOLD[2])

        # Vertical stack of 3 crisp glowing Gothic flame runes down the center!
        rune_patterns = [
            # Glyph 1: Flame Diamond
            ["..#..", ".###.", "##.##", ".###.", "..#.."],
            # Glyph 2: Sanctum Cross
            ["..#..", ".###.", "..#..", ".###.", "..#.."],
            # Glyph 3: Ember Chevron
            ["#...#", ".#.#.", "..#..", ".#.#.", "..#.."],
        ]
        y_cursor = 7
        for r_idx, pat in enumerate(rune_patterns):
            if y_cursor + 6 >= ph - 5:
                break
            for ry, row in enumerate(pat):
                for rx, ch in enumerate(row):
                    if ch == "#":
                        px = cx - 2 + rx
                        py = y_cursor + ry
                        is_core = (rx == 2 and ry == 2)
                        c = EMBER[5] if is_core else (EMBER[4] if rx == 2 else EMBER[3])
                        _set_px(diff, px, py, c)
                        _set_px(emis, px, py, c, 255)
            y_cursor += 9

    return diff, emis


# =============================================================================
# Unified Cube Face Painter Dispatcher
# =============================================================================

def paint_alkas_face(cube: Cube, face: str, pw: int, ph: int) -> Tuple[Image.Image, Image.Image]:
    seed = _seed_for(cube.name, face)
    mat = cube.material
    st = cube.style

    if mat == "helm":
        if face == "north":
            d, e = _paint_helm_front(pw, ph, seed)
        else:
            d, e = _paint_beveled_plate(pw, ph, STEEL, seed, gold_top=True, gold_bot=True, horizontal_bands=2)
    elif mat == "chest_core":
        if face == "north":
            d, e = _paint_chest_core(pw, ph, seed)
        else:
            d, e = _paint_beveled_plate(pw, ph, STEEL, seed, gold_trim=True, horizontal_bands=2)
    elif mat == "armor_gold":
        d, e = _paint_beveled_plate(
            pw, ph, STEEL, seed,
            gold_trim=st.get("gold_trim", True),
            gold_top=st.get("gold_top", False),
            gold_bot=st.get("gold_bot", False),
            rivets=st.get("rivets", True),
            horizontal_bands=st.get("h_bands", 2),
            ember_cracks=st.get("ember_cracks", False),
        )
    elif mat == "dark_steel":
        d, e = _paint_beveled_plate(
            pw, ph, STEEL, seed,
            gold_trim=st.get("gold_trim", False),
            gold_top=st.get("gold_top", False),
            gold_bot=st.get("gold_bot", False),
            rivets=st.get("rivets", False),
            horizontal_bands=st.get("h_bands", 0),
            ember_cracks=st.get("ember_cracks", False),
        )
    elif mat == "dark_iron":
        d, e = _paint_beveled_plate(
            pw, ph, DARK_IRON, seed,
            gold_top=st.get("gold_top", False),
            gold_bot=st.get("gold_bot", False),
            ember_cracks=st.get("ember_cracks", False),
        )
    elif mat == "gold":
        d, e = _paint_beveled_plate(pw, ph, GOLD, seed, scratches=False)
    elif mat == "leather":
        d, e = _paint_beveled_plate(pw, ph, LEATHER, seed, horizontal_bands=3, scratches=False)
    elif mat == "horn":
        # Dark obsidian horn transitioning to glowing ember tip if style['tip_glow']
        d, e = _paint_beveled_plate(pw, ph, DARK_IRON, seed, horizontal_bands=3, scratches=False)
        if st.get("tip_glow", False):
            for y in range(min(ph, max(2, ph // 2))):
                t = 1.0 - y / max(1.0, ph * 0.5)
                c = EMBER[4] if t > 0.65 else (EMBER[3] if t > 0.3 else EMBER[1])
                _fill_rect(d, 0, y, pw, y + 1, c)
                _fill_rect(e, 0, y, pw, y + 1, c, 240 if t > 0.3 else 170)
    elif mat == "halo":
        d, e = _paint_ember_core(pw, ph, seed, palette_shift="halo")
    elif mat == "ember_core":
        d, e = _paint_ember_core(pw, ph, seed, palette_shift="hot")
    elif mat == "sword_blade":
        d, e = _paint_sword_blade(pw, ph, face, seed)
    elif mat == "shield":
        if face == "north":
            d, e = _paint_shield_front(pw, ph, seed)
        elif face == "south":
            d, e = _paint_beveled_plate(pw, ph, DARK_IRON, seed, gold_trim=True, horizontal_bands=3)
        else:
            d, e = _paint_beveled_plate(pw, ph, GOLD, seed, scratches=False)
    elif mat == "wing_feather":
        d, e = _paint_wing_feather(pw, ph, face, seed, glow_ratio=st.get("glow_ratio", 0.45))
    elif mat == "cape":
        d, e = _paint_cape_or_tabard(
            pw, ph, face, seed,
            tattered_bottom=st.get("tattered", False),
            gold_heraldry=st.get("heraldry", False),
        )
    elif mat == "pillar_stone":
        d, e = _paint_rune_pillar_stone(pw, ph, face, seed, has_runes=st.get("runes", False))
    else:
        d, e = _paint_beveled_plate(pw, ph, STEEL, seed)

    return Image.fromarray(d, mode="RGBA"), Image.fromarray(e, mode="RGBA")
