"""
polish_benchmark_trio.py — Gold-Standard Cataclysm / Mowzie's Mobs Pixel-Art Overhaul
for the 3 Benchmark Assets:
  1. Boss 1: 烬羽领主 · 阿尔卡斯 (boss_alkas) — 512x512 crisp hand-crafted pixel-art diffuse + emissive
  2. 3D Weapon: 圣骑铁制巨剑 (weapon_paladin_iron_greatsword) — sculpted beveled diamond blade +
     128x128 1:1 square-texel hand-painted pixel-art UV atlas (ZERO stretched 16x16 tiles!)
  3. Elite Mob: 竹林妖将 (mob_bamboo_demon_general) — authentic Eastern lamellar jade-bronze armor,
     deep bamboo-indigo cloud-scroll brocade cape (ZERO Western cross, ZERO neon purple, ZERO blur!)

Generates high-res QA preview sheets (assets/models/benchmark_trio_qa/) AND deploys directly
into src/main/resources/assets/realmbridge/ for immediate live MC 26.1.2 runClient verification.
"""

from __future__ import annotations

import json
import math
import os
import shutil
import sys
from typing import Dict, List, Optional, Tuple

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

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
    fill_rect,
    new_rgba,
    paint_barbed_ember_feather,
    paint_eastern_lamellar,
    paint_faceted_gem_1to1,
    paint_forged_blade_1to1,
    paint_forged_plate,
    paint_leather_wrap_1to1,
    paint_metallic_gold,
    paint_pleated_brocade,
    set_px,
)
from mc_model_kit import Cube, MCModel, render_model_view
from build_boss_alkas_v2 import build_boss_alkas_v2
from build_v1_mobs import build_mob_humanoid_fighter, bake_local_ao_and_keylight

WORKSPACE = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES_ASSETS = os.path.join(WORKSPACE, "src", "main", "resources", "assets", "realmbridge")
QA_DIR = os.path.join(WORKSPACE, "assets", "models", "benchmark_trio_qa")
os.makedirs(QA_DIR, exist_ok=True)


# =============================================================================
# Helper: Crisp Discrete AO Crevice Sampler (NO Smooth Airbrush Blur!)
# =============================================================================

def sample_ao_patch_clean(
    ao_img: Optional[np.ndarray],
    px_x: int,
    px_y: int,
    pw: int,
    ph: int,
) -> Optional[np.ndarray]:
    if ao_img is None:
        return None
    H, W = ao_img.shape[:2]
    if px_x < 0 or px_y < 0 or px_x + pw > W or px_y + ph > H:
        return None
    return ao_img[px_y:px_y + ph, px_x:px_x + pw].astype(np.float32) / 255.0


# =============================================================================
# BENCHMARK 1: Boss 1「烬羽领主 · 阿尔卡斯」(Cataclysm Ignis-Tier Pixel Art)
# =============================================================================

def paint_boss_alkas_cataclysm() -> Tuple[MCModel, Image.Image, Image.Image]:
    print("[1/3] Overhauling Boss 1 Alkas textures (Cataclysm 6-stop hand-crafted pixel art)...")
    model = build_boss_alkas_v2()
    model.pack_uvs()

    ao_path = os.path.join(WORKSPACE, "assets", "models", "boss_alkas", "blender_bakes", "alkas_ao.png")
    ao_arr = None
    if os.path.exists(ao_path):
        ao_arr = np.asarray(Image.open(ao_path).convert("L"), dtype=np.uint8)
        print(f"      Loaded Cycles crevice AO mask: {ao_arr.shape}")

    s = model.tex_scale

    def face_painter(cube: Cube, face: str, pw: int, ph: int) -> Tuple[Image.Image, Image.Image]:
        rects = model.get_face_uv_rects(cube)
        u0, v0, _, _ = rects[face]
        ao_p = sample_ao_patch_clean(ao_arr, u0 * s, v0 * s, pw, ph)

        mat = cube.material
        st = cube.style
        lname = cube.name.lower()
        thin_p = (
            mat in ("wing_feather_v2", "cape_v2", "halo_v2", "horn_v2")
            or any(k in lname for k in ("halo", "spire", "thorn", "fin", "tip", "keel", "cross"))
            or min(pw, ph) <= 4
        )
        emis = new_rgba(pw, ph, (0, 0, 0), 0)

        if mat == "obsidian_steel":
            diff = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face,
                seams=st.get("seams", 0),
                rivets=(pw >= 10 and ph >= 10),
                diagonal_sheen=True,
                battle_nicks=(pw >= 12 and ph >= 12),
                trim_pal=CAT_ANTIQUE_GOLD,
                trim_lip=st.get("gold_lip", ""),
                seed_name=cube.name,
                thin_part=thin_p,
            )
            # Crisp glowing ember seams / filigree on cuirass & pauldrons!
            if face == "north" and ("cuirass" in lname or "breast" in lname or "chest_plate" in lname) and pw >= 10 and ph >= 10:
                cx, cy = pw // 2, ph // 2
                # Gothic gold chevron trim on breastplates
                for d in range(min(4, pw // 2 - 2)):
                    set_px(diff, cx - d, 2 + d // 2, CAT_ANTIQUE_GOLD[4])
                    set_px(diff, cx + d, 2 + d // 2, CAT_ANTIQUE_GOLD[3])
                    if 3 + d // 2 < ph - 1:
                        set_px(diff, cx - d, 3 + d // 2, CAT_ANTIQUE_GOLD[0])
                        set_px(diff, cx + d, 3 + d // 2, CAT_ANTIQUE_GOLD[0])
                # Glowing furnace crack peeking along inner edge
                if "right" in lname or "left" in lname:
                    edge_x = 1 if "right" in lname else pw - 2
                    for y in range(max(2, cy - 3), min(ph - 2, cy + 4)):
                        c = CAT_EMBER[5] if abs(y - cy) <= 1 else CAT_EMBER[3]
                        set_px(diff, edge_x, y, c)
                        set_px(emis, edge_x, y, c, 235 if abs(y - cy) <= 1 else 165)

        elif mat == "dark_under":
            diff = paint_forged_plate(
                pw, ph, CAT_UNDER_IRON, ao_p,
                face=face,
                seams=max(1, st.get("seams", 1)),
                rivets=False,
                diagonal_sheen=False,
                battle_nicks=False,
                seed_name=cube.name,
                thin_part=thin_p,
            )
            # Subtle woven chainmail pixel-grid texture on recessed under-armor
            if pw >= 6 and ph >= 6:
                for y in range(1, ph - 1, 2):
                    for x in range(1 + (y // 2) % 2, pw - 1, 2):
                        set_px(diff, x, y, CAT_UNDER_IRON[3])

        elif mat in ("antique_gold", "halo_v2"):
            diff = paint_metallic_gold(
                pw, ph, CAT_ANTIQUE_GOLD, ao_p,
                face=face, verdigris=False, seed_name=cube.name,
            )
            if mat == "halo_v2":
                # Subtle holy-ember inner halo glow on central halo rim
                cy = ph // 2
                for x in range(pw):
                    if x % 3 != 0:
                        set_px(diff, x, cy, CAT_EMBER[5])
                        set_px(emis, x, cy, CAT_EMBER[5], 190)

        elif mat == "armet_visor":
            diff = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face, seams=0, rivets=False, diagonal_sheen=True,
                battle_nicks=False, seed_name=cube.name, thin_part=False,
            )
            if face == "north" and pw >= 8 and ph >= 8:
                cx = pw // 2
                ey = max(2, int(ph * 0.42))
                # Deep obsidian visor eye-slit recess framed by crisp steel brow & gold nose-keel
                fill_rect(diff, 1, ey - 1, pw - 1, ey + 2, CAT_DARK_STEEL[0])
                fill_rect(diff, 1, ey - 2, pw - 1, ey - 1, CAT_DARK_STEEL[4])
                # Raised vertical antique-gold nasal ridge
                fill_rect(diff, cx - 1, 1, cx + 1, ph - 1, CAT_ANTIQUE_GOLD[3])
                fill_rect(diff, cx, 1, cx + 1, ph - 1, CAT_ANTIQUE_GOLD[4])
                # Blazing fierce predator eye slits (angled slightly outward-up!)
                for side in (-1, 1):
                    for d in range(2, min(5, pw // 2 - 1)):
                        ex = cx + side * d - (1 if side < 0 else 0)
                        py = ey if d <= 3 else ey - 1
                        c = CAT_EMBER[6] if d == 2 else (CAT_EMBER[4] if d == 3 else CAT_EMBER[3])
                        set_px(diff, ex, py, c)
                        set_px(emis, ex, py, c, 255 if d <= 3 else 200)
                # Subtle Gothic breathing vents along lower visor jaw
                for vy in range(ey + 4, ph - 2, 2):
                    for vx in (2, 4, pw - 3, pw - 5):
                        if 1 <= vx < pw - 1 and abs(vx - cx) >= 2:
                            set_px(diff, vx, vy, CAT_DARK_STEEL[0])
                            if vx + 1 < pw - 1:
                                set_px(diff, vx + 1, vy, CAT_DARK_STEEL[4])

        elif mat == "sternum_fissure":
            diff = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face, seams=0, rivets=False, battle_nicks=False, seed_name=cube.name,
            )
            if face == "north" and pw >= 4 and ph >= 6:
                cx = pw // 2
                for y in range(1, ph - 1):
                    jagged = int(round(math.sin(y * 0.9) * 0.8))
                    # Scorched rim + blazing molten vertical chest fissure
                    for dx in (-2, -1, 0, 1, 2):
                        px = cx + dx + jagged
                        if 1 <= px < pw - 1:
                            adx = abs(dx)
                            if adx == 0:
                                c, a = CAT_EMBER[6], 255
                            elif adx == 1:
                                c, a = CAT_EMBER[4], 235
                            else:
                                c, a = CAT_EMBER[1], 110
                            set_px(diff, px, y, c)
                            set_px(emis, px, y, c, a)

        elif mat == "horn_v2":
            diff = paint_forged_plate(
                pw, ph, CAT_CHARRED_ASH, ao_p,
                face=face, seams=2, rivets=False, diagonal_sheen=False,
                battle_nicks=False, seed_name=cube.name, thin_part=True,
            )
            if st.get("tip_glow", False) and ph >= 4:
                gh = max(2, int(round(ph * 0.36)))
                for y in range(gh):
                    t = 1.0 - y / max(1.0, float(gh))
                    e_i = 5 if t > 0.72 else (4 if t > 0.42 else 2)
                    c = CAT_EMBER[e_i]
                    fill_rect(diff, 0, y, pw, y + 1, c)
                    fill_rect(emis, 0, y, pw, y + 1, c, 240 if e_i >= 4 else 150)

        elif mat == "leather_clean":
            diff = paint_leather_wrap_1to1(pw, ph, CAT_LEATHER)

        elif mat == "sword_blade_v2":
            diff, emis = paint_forged_blade_1to1(
                pw, ph, CAT_DARK_STEEL,
                glow_pal=CAT_EMBER,
                has_fuller=(pw >= 4),
                diagonal_sheen=True,
                edge_nicks=True,
                seed_name=cube.name,
            )
            # Lift Alkas's outer cutting edge to gleaming silver-steel contrast!
            if pw >= 3:
                for y in range(ph):
                    set_px(diff, 0, y, CAT_SILVER_BLADE[4] if (y % 4 != 0) else CAT_SILVER_BLADE[5])
                    set_px(diff, pw - 1, y, CAT_SILVER_BLADE[4] if (y % 4 != 2) else CAT_SILVER_BLADE[5])

        elif mat == "shield_v2":
            diff = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face, seams=1, rivets=True, diagonal_sheen=True,
                battle_nicks=True, seed_name=cube.name,
            )
            # Crisp gold-framed Gothic shield border + blazing central ember slit
            if face == "north" and pw >= 8 and ph >= 8:
                for x in range(pw):
                    set_px(diff, x, 0, CAT_ANTIQUE_GOLD[4])
                    set_px(diff, x, ph - 1, CAT_ANTIQUE_GOLD[1])
                for y in range(ph):
                    set_px(diff, 0, y, CAT_ANTIQUE_GOLD[3])
                    set_px(diff, pw - 1, y, CAT_ANTIQUE_GOLD[1])
                cx, cy = pw // 2, ph // 2
                for dy in range(-min(4, ph // 3), min(4, ph // 3) + 1):
                    c = CAT_EMBER[5] if abs(dy) <= 1 else CAT_EMBER[3]
                    set_px(diff, cx, cy + dy, c)
                    set_px(emis, cx, cy + dy, c, 235 if abs(dy) <= 1 else 160)

        elif mat == "wing_feather_v2":
            diff, emis = paint_barbed_ember_feather(
                pw, ph, CAT_CHARRED_ASH, CAT_EMBER,
                face=face, glow_ratio=st.get("glow_ratio", 0.36),
            )

        elif mat == "cape_v2":
            diff, emis = paint_pleated_brocade(
                pw, ph, CAT_CRIMSON_CLOTH, CAT_ANTIQUE_GOLD, ao_p,
                face=face,
                style="western",
                heraldry=st.get("heraldry", False),
                tattered=st.get("tattered", False),
                char_progress=st.get("char", 0.0),
                ember_pal=CAT_EMBER,
            )

        elif mat == "ember_crystal":
            diff, emis = paint_faceted_gem_1to1(pw, ph, CAT_EMBER[2:])
            emis[..., 3] = 255

        else:
            diff = paint_forged_plate(
                pw, ph, CAT_DARK_STEEL, ao_p,
                face=face, seed_name=cube.name, thin_part=thin_p,
            )

        return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

    diff_img, emis_img = model.build_textures(face_painter)

    # Deploy to both workspace source & assets archive
    for out_dir in (
        os.path.join(RES_ASSETS, "textures", "entity", "boss"),
        os.path.join(WORKSPACE, "assets", "models", "boss_alkas"),
    ):
        os.makedirs(out_dir, exist_ok=True)
        diff_img.save(os.path.join(out_dir, "boss_alkas.png"))
        emis_img.save(os.path.join(out_dir, "boss_alkas_emissive.png"))

    print("      Saved Boss 1 Cataclysm pixel-art textures (512x512).")
    return model, diff_img, emis_img


# =============================================================================
# BENCHMARK 2: 3D Paladin Iron Greatsword (Sculpted Beveled Blade + 1:1 128x128 UV)
# =============================================================================

class PixelAtlas128:
    """
    True 1:1 Square-Texel Row-Packed UV Atlas (128x128 pixels -> MC 0..16 UV space).
    Every face allocates its EXACT proportional pixel box (width*scale x height*scale),
    completely eliminating stretched 16x16 palette stripes!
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
        assert pw <= self.size - 2 * self.pad and ph <= self.size - 2 * self.pad, f"Patch {pw}x{ph} too big"
        if self.cx + pw + self.pad > self.size:
            self.cx = self.pad
            self.cy += self.row_h + self.pad
            self.row_h = 0
        assert self.cy + ph + self.pad <= self.size, f"Atlas 128x128 full at y={self.cy}, need h={ph}"
        x0, y0 = self.cx, self.cy
        self.img[y0:y0 + ph, x0:x0 + pw] = patch_rgba
        # 1px edge bleed clamping prevents mipmap seam lines!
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

        # Convert exact pixel rect to MC 0..16 UV coords
        s = 16.0 / float(self.size)
        return [
            round(x0 * s, 4),
            round(y0 * s, 4),
            round((x0 + pw) * s, 4),
            round((y0 + ph) * s, 4),
        ]

    def to_image(self) -> Image.Image:
        return Image.fromarray(self.img, "RGBA")


def _box_face_dims(frm: Tuple[float, float, float], to: Tuple[float, float, float], face: str, px_per_u: float = 2.0) -> Tuple[int, int]:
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


def build_benchmark_iron_greatsword() -> Tuple[Dict, Image.Image]:
    print("[2/3] Overhauling 3D Paladin Iron Greatsword (beveled diamond blade + 1:1 128x128 UV)...")
    atlas = PixelAtlas128(128, pad=1)
    elements: List[Dict] = []
    ov_boxes: List[Tuple[Tuple[float, float, float], Tuple[float, float, float], Optional[Dict]]] = []

    def add_part(
        name: str,
        frm: Tuple[float, float, float],
        to: Tuple[float, float, float],
        paint_fn,
        rot: Optional[Dict] = None,
        light_emission: int = 0,
        px_per_u: float = 2.0,
        mirror_ns: bool = True,
    ) -> None:
        f = [round(float(v), 3) for v in frm]
        t = [round(float(v), 3) for v in to]
        for i in range(3):
            assert -16.0 <= f[i] <= 32.0 and -16.0 <= t[i] <= 32.0, f"OOB {name}: {f}..{t}"

        faces = {}
        cached_uvs: Dict[str, List[float]] = {}
        for face in ("north", "south", "east", "west", "up", "down"):
            # Reuse identical UV for mirrored opposite faces (saves atlas space & guarantees symmetry!)
            if mirror_ns and face == "south" and "north" in cached_uvs:
                faces[face] = {"uv": list(cached_uvs["north"]), "texture": "#0"}
                continue
            if mirror_ns and face == "west" and "east" in cached_uvs:
                faces[face] = {"uv": list(cached_uvs["east"]), "texture": "#0"}
                continue
            if mirror_ns and face == "down" and "up" in cached_uvs:
                faces[face] = {"uv": list(cached_uvs["up"]), "texture": "#0"}
                continue

            pw, ph = _box_face_dims(frm, to, face, px_per_u=px_per_u)
            patch = paint_fn(face, pw, ph, name)
            uv = atlas.alloc_and_paint(patch)
            cached_uvs[face] = uv
            faces[face] = {"uv": uv, "texture": "#0"}

        el: Dict = {"from": f, "to": t, "faces": faces}
        if rot is not None:
            el["rotation"] = rot
        if light_emission > 0:
            el["light_emission"] = light_emission
            el["shade"] = False
        elements.append(el)

    # Painters for sword parts (all crisp 5/6-stop pixel art, ZERO smooth blur!)
    def p_steel(face, pw, ph, name):
        return paint_forged_plate(
            pw, ph, CAT_SILVER_BLADE, None,
            face=face, rivets=(pw >= 6 and ph >= 6), diagonal_sheen=True,
            battle_nicks=False, seed_name=name, thin_part=(min(pw, ph) <= 3),
        )

    def p_dark_steel(face, pw, ph, name):
        return paint_forged_plate(
            pw, ph, CAT_DARK_STEEL, None,
            face=face, rivets=(pw >= 6 and ph >= 6), diagonal_sheen=True,
            battle_nicks=False, seed_name=name, thin_part=(min(pw, ph) <= 3),
        )

    def p_gold(face, pw, ph, name):
        return paint_metallic_gold(pw, ph, CAT_ANTIQUE_GOLD, None, face=face, seed_name=name)

    def p_leather(face, pw, ph, name):
        return paint_leather_wrap_1to1(pw, ph, CAT_LEATHER)

    def p_gem(face, pw, ph, name):
        d, _ = paint_faceted_gem_1to1(pw, ph, CAT_SAPPHIRE)
        return d

    def p_blade_edge(face, pw, ph, name):
        if face in ("north", "south"):
            d, _ = paint_forged_blade_1to1(
                pw, ph, CAT_SILVER_BLADE, fuller_pal=CAT_DARK_STEEL,
                has_fuller=True, diagonal_sheen=True, edge_nicks=True, seed_name=name,
            )
            return d
        # Thin razor cutting side edge (gleaming silver-white!)
        arr = new_rgba(pw, ph, CAT_SILVER_BLADE[4], 255)
        for y in range(ph):
            c = CAT_SILVER_BLADE[5] if (y % 5 in (0, 1)) else CAT_SILVER_BLADE[4]
            fill_rect(arr, 0, y, pw, y + 1, c)
        return arr

    def p_blade_spine(face, pw, ph, name):
        if face in ("north", "south"):
            # Raised dark-steel beveled central spine + bright catchlight bevel + carved fuller groove
            d, _ = paint_forged_blade_1to1(
                pw, ph, CAT_DARK_STEEL, fuller_pal=CAT_UNDER_IRON,
                has_fuller=True, diagonal_sheen=True, edge_nicks=False, seed_name=name,
            )
            # Subtle antique-gold inlaid runes inside the central fuller!
            if pw >= 4 and ph >= 12:
                cx = pw // 2
                for ry in range(3, ph - 3, 5):
                    set_px(d, cx, ry, CAT_ANTIQUE_GOLD[4])
                    set_px(d, cx, ry + 1, CAT_ANTIQUE_GOLD[2])
            return d
        return paint_forged_plate(pw, ph, CAT_DARK_STEEL, None, face=face, rivets=False, seed_name=name, thin_part=True)

    # ---- 1. Sculpted Pommel & Leather-Wrapped Grip (centered on [8, 8, 8]) ----
    # Faceted diamond steel pommel + antique brass collar
    add_part("pommel_diamond", (7.05, 1.9, 7.25), (8.95, 3.8, 8.75), p_dark_steel,
             rot={"origin": [8.0, 2.85, 8.0], "z": 45.0})
    add_part("pommel_gem", (7.55, 2.4, 7.05), (8.45, 3.3, 8.95), p_gold,
             rot={"origin": [8.0, 2.85, 8.0], "z": 45.0})
    add_part("pommel_collar", (7.3, 3.6, 7.35), (8.7, 4.3, 8.65), p_gold)

    # Ergonomic tapered stitched leather grip
    add_part("grip_shaft", (7.45, 4.2, 7.5), (8.55, 10.3, 8.5), p_leather)
    add_part("grip_mid_ring", (7.25, 6.8, 7.3), (8.75, 7.5, 8.7), p_gold)

    # ---- 2. Sculpted Swept Gothic Wing Crossguard ----
    # Central faceted shield boss + inset faceted sky-sapphire jewel
    add_part("guard_boss", (6.5, 10.1, 7.1), (9.5, 12.3, 8.9), p_dark_steel)
    add_part("guard_boss_trim", (6.8, 10.4, 6.95), (9.2, 12.0, 9.05), p_gold)
    add_part("guard_sapphire", (7.35, 10.75, 6.82), (8.65, 11.75, 9.18), p_gem,
             rot={"origin": [8.0, 11.25, 8.0], "z": 45.0}, light_emission=6)

    # Twin angled swept steel quillons (flaring upward +-14 deg!)
    add_part("quillon_l", (2.6, 10.55, 7.35), (7.1, 11.75, 8.65), p_dark_steel,
             rot={"origin": [7.0, 11.15, 8.0], "z": -14.0})
    add_part("quillon_r", (8.9, 10.55, 7.35), (13.4, 11.75, 8.65), p_dark_steel,
             rot={"origin": [9.0, 11.15, 8.0], "z": 14.0})
    # S-curve brass ridge trim on quillons + upturned gothic finials
    add_part("quillon_finial_l", (1.85, 11.3, 7.45), (3.1, 12.85, 8.55), p_gold,
             rot={"origin": [2.7, 11.8, 8.0], "z": -28.0})
    add_part("quillon_finial_r", (12.9, 11.3, 7.45), (14.15, 12.85, 8.55), p_gold,
             rot={"origin": [13.3, 11.8, 8.0], "z": 28.0})

    # ---- 3. Riveted Ricasso Collar (护刃座) ----
    add_part("ricasso_plate", (6.35, 12.2, 7.42), (9.65, 14.2, 8.58), p_dark_steel)
    add_part("ricasso_brass", (6.2, 13.7, 7.35), (9.8, 14.35, 8.65), p_gold)

    # ---- 4. Razor-Thin Double-Bevel Diamond Blade (ZERO chunky cardboard look!) ----
    # Main wide thin razor cutting edge slab (ONLY 0.34u thick!! 1:1 square texels at 2.5px/u!)
    add_part("blade_main_edge", (6.25, 14.1, 7.83), (9.75, 25.0, 8.17), p_blade_edge, px_per_u=2.5)
    ov_boxes.append(((6.10, 14.2, 7.68), (9.90, 25.1, 8.32), None))

    # Raised beveled forged central spine (gives crisp diamond cross-section!)
    add_part("blade_main_spine", (7.10, 14.2, 7.62), (8.90, 26.2, 8.38), p_blade_spine, px_per_u=2.5)

    # 3-step smoothly tapering upper blade & razor needle tip (y = 24.9 .. 31.6)
    add_part("blade_taper_1", (6.60, 24.9, 7.84), (9.40, 27.6, 8.16), p_blade_edge, px_per_u=2.5)
    ov_boxes.append(((6.45, 24.9, 7.70), (9.55, 27.7, 8.30), None))
    add_part("blade_taper_spine", (7.35, 26.0, 7.68), (8.65, 28.4, 8.32), p_blade_spine, px_per_u=2.5)

    add_part("blade_taper_2", (7.05, 27.5, 7.86), (8.95, 29.6, 8.14), p_blade_edge, px_per_u=2.5)
    add_part("blade_tip_diamond", (7.22, 29.1, 7.87), (8.78, 30.66, 8.13), p_blade_edge,
             rot={"origin": [8.0, 29.88, 8.0], "z": 45.0}, px_per_u=2.5)
    ov_boxes.append(((7.08, 29.0, 7.73), (8.92, 30.80, 8.27), {"origin": [8.0, 29.88, 8.0], "z": 45.0}))

    # Refined hero display transforms (crisp heroic stance in first-person & third-person!)
    display = {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0, 2.5, 1.0], "scale": [1.28, 1.28, 1.28]},
        "thirdperson_lefthand":  {"rotation": [0, 90, 0],  "translation": [0, 2.5, 1.0], "scale": [1.28, 1.28, 1.28]},
        "firstperson_righthand": {"rotation": [-14, -76, 10], "translation": [2.4, -1.8, -1.5], "scale": [0.76, 0.76, 0.76]},
        "firstperson_lefthand":  {"rotation": [-14, 76, -10], "translation": [2.4, -1.8, -1.5], "scale": [0.76, 0.76, 0.76]},
        "ground": {"rotation": [0, 0, 45], "translation": [0, 4.0, 0], "scale": [0.55, 0.55, 0.55]},
        "gui":    {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [0.52, 0.52, 0.52]},
        "fixed":  {"rotation": [0, 0, 45], "translation": [0, 0, 0], "scale": [0.60, 0.60, 0.60]},
    }

    model_json = {
        "credit": "RealmBridge RPG V1 — Cataclysm Pixel-Art 1:1 Sculpted 3D Greatsword",
        "texture_size": [128, 128],
        "textures": {
            "0": "realmbridge:item_3d/weapon_paladin_iron_greatsword",
            "particle": "realmbridge:item_3d/weapon_paladin_iron_greatsword",
        },
        "elements": elements,
        "display": display,
    }

    tex_img = atlas.to_image()

    # Save model JSON + 128x128 1:1 texture + matching +5/+10/+15 overlays!
    model_path = os.path.join(RES_ASSETS, "models", "item", "3d", "weapon_paladin_iron_greatsword.json")
    tex_path = os.path.join(RES_ASSETS, "textures", "item_3d", "weapon_paladin_iron_greatsword.png")
    with open(model_path, "w", encoding="utf-8") as f:
        json.dump(model_json, f, indent=2)
    tex_img.save(tex_path)

    for lvl, em in ((5, 10), (10, 15), (15, 15)):
        ov_els = []
        for f_b, t_b, rot_b in ov_boxes:
            el = {
                "from": [round(v, 3) for v in f_b],
                "to": [round(v, 3) for v in t_b],
                "faces": {fc: {"uv": [0.0, 0.0, 16.0, 16.0], "texture": "#0"} for fc in ("north", "south", "east", "west", "up", "down")},
                "light_emission": em,
                "shade": False,
            }
            if rot_b:
                el["rotation"] = rot_b
            ov_els.append(el)
        ov_json = {
            "credit": "RealmBridge RPG V1 — Enhance Emissive Overlay",
            "texture_size": [16, 16],
            "textures": {
                "0": f"realmbridge:item_3d/overlay/enhance_west_{lvl}",
                "particle": f"realmbridge:item_3d/overlay/enhance_west_{lvl}",
            },
            "elements": ov_els,
            "display": display,
        }
        ov_path = os.path.join(RES_ASSETS, "models", "item", "3d", "overlay", f"weapon_paladin_iron_greatsword_p{lvl}.json")
        with open(ov_path, "w", encoding="utf-8") as f:
            json.dump(ov_json, f, indent=2)

    print(f"      Saved 3D Greatsword ({len(elements)} beveled cubes, 128x128 1:1 atlas used up to y={atlas.cy + atlas.row_h}px).")
    return model_json, tex_img


# =============================================================================
# BENCHMARK 3: Mob「竹林妖将」(mob_bamboo_demon_general — True Eastern Cataclysm Art!)
# =============================================================================

def paint_bamboo_demon_general_cataclysm() -> Tuple[MCModel, Image.Image, Image.Image]:
    print("[3/3] Overhauling Mob Bamboo Demon General (Eastern jade lamellar + bamboo-indigo brocade)...")
    model = build_mob_humanoid_fighter()
    model.pack_uvs()
    baked_ao_key = bake_local_ao_and_keylight(model)

    def face_painter(cube: Cube, face: str, pw: int, ph: int) -> Tuple[Image.Image, Image.Image]:
        ao_p, _ = baked_ao_key.get((cube.uuid, face), (None, None))
        mat = cube.material
        st = cube.style
        lname = cube.name.lower()
        thin_p = bool(st.get("thin_protect", False)) or min(pw, ph) <= 4
        emis = new_rgba(pw, ph, (0, 0, 0), 0)

        if mat == "armor_primary":
            # Authentic Eastern Overlapping Jade Lamellar Scale Armor (青铜玄玉札甲)!
            diff = paint_eastern_lamellar(
                pw, ph, CAT_JADE_LAMELLAR, CAT_AGED_BRONZE, ao_p,
                face=face, trim_lip=st.get("trim_lip", ""), seed_name=cube.name,
            )
            # Glowing jade spirit glyph on front pectorals & pauldrons (NO Western cross!)
            if face == "north" and ("pectoral" in lname or "pauldron_top" in lname) and pw >= 8 and ph >= 8:
                cx, cy = pw // 2, ph // 2
                # Stylized bamboo-diamond spirit sigil
                for dx, dy in ((0, -2), (0, -1), (0, 0), (0, 1), (0, 2), (-1, 0), (1, 0)):
                    px, py = cx + dx, cy + dy
                    if 1 <= px < pw - 1 and 1 <= py < ph - 1:
                        c = CAT_JADE_EMIS[4] if (dx == 0 and dy == 0) else (CAT_JADE_EMIS[3] if abs(dx) + abs(dy) <= 1 else CAT_JADE_EMIS[2])
                        set_px(diff, px, py, c)
                        set_px(emis, px, py, c, 230 if abs(dx) + abs(dy) <= 1 else 145)

        elif mat == "armor_under":
            diff = paint_forged_plate(
                pw, ph, CAT_EAST_UNDER, ao_p,
                face=face, seams=max(1, st.get("seams", 1)),
                rivets=False, diagonal_sheen=True, battle_nicks=False,
                seed_name=cube.name, thin_part=thin_p,
            )

        elif mat == "trim_accent":
            diff = paint_metallic_gold(
                pw, ph, CAT_AGED_BRONZE, ao_p,
                face=face, verdigris=True, seed_name=cube.name,
            )
            # Ornate cinnabar lacquer inlay on waist belt clasp & crown pin!
            if ("clasp" in lname or "belt" in lname) and face == "north" and pw >= 4 and ph >= 4:
                cx, cy = pw // 2, ph // 2
                set_px(diff, cx, cy, CAT_JADE_EMIS[3])
                set_px(emis, cx, cy, CAT_JADE_EMIS[3], 220)

        elif mat == "cloth_cape":
            # Deep Bamboo-Indigo Brocade with Eastern Cloud-Scroll Border & Bamboo Medallion!
            # ZERO neon purple, ZERO Western cross!
            if "tassel" in lname or "ribbon" in lname:
                # Vermilion cinnabar silk sword tassel & crown ribbons for crisp warm accent!
                diff, emis = paint_pleated_brocade(
                    pw, ph, CAT_CINNABAR, CAT_AGED_BRONZE, ao_p,
                    face=face, style="eastern", heraldry=False, tattered=False,
                )
            else:
                diff, emis = paint_pleated_brocade(
                    pw, ph, CAT_EAST_BROCADE, CAT_AGED_BRONZE, ao_p,
                    face=face,
                    style="eastern",
                    heraldry=bool(st.get("heraldry", False)),
                    tattered=bool(st.get("tattered", False)),
                    accent_emis=tuple(int(v) for v in CAT_JADE_EMIS[3]),
                )

        elif mat == "face_eyes":
            # Ornate Eastern Jade-Bronze Demon-General War Mask!
            diff = paint_forged_plate(
                pw, ph, CAT_JADE_LAMELLAR, ao_p,
                face=face, seams=0, rivets=False, diagonal_sheen=True,
                battle_nicks=False, seed_name=cube.name,
            )
            if face == "north" and pw >= 8 and ph >= 8:
                cx = pw // 2
                ey = max(2, int(ph * 0.42))
                # Bronze ornate war-mask rim & cheek plates
                for x in range(pw):
                    set_px(diff, x, 0, CAT_AGED_BRONZE[4])
                    set_px(diff, x, ph - 1, CAT_AGED_BRONZE[1])
                for y in range(ph):
                    set_px(diff, 0, y, CAT_AGED_BRONZE[3])
                    set_px(diff, pw - 1, y, CAT_AGED_BRONZE[1])
                # Cinnabar vermilion demon-general forehead sword-seal!
                set_px(diff, cx, 1, CAT_CINNABAR[3])
                set_px(diff, cx, 2, CAT_CINNABAR[4])
                set_px(diff, cx - 1, 2, CAT_CINNABAR[2])
                if cx + 1 < pw - 1:
                    set_px(diff, cx + 1, 2, CAT_CINNABAR[2])
                # Dark obsidian eye recess + sharp upturned emerald-jade glowing eyes
                fill_rect(diff, 1, ey - 1, pw - 1, ey + 2, CAT_EAST_UNDER[0])
                fill_rect(diff, cx - 1, ey - 1, cx + 1, ey + 3, CAT_AGED_BRONZE[3])
                for side in (-1, 1):
                    for d in range(2, min(5, pw // 2 - 1)):
                        ex = cx + side * d - (1 if side < 0 else 0)
                        py = ey if d <= 2 else ey - 1
                        c = CAT_JADE_EMIS[4] if d == 2 else (CAT_JADE_EMIS[3] if d == 3 else CAT_JADE_EMIS[2])
                        set_px(diff, ex, py, c)
                        set_px(emis, ex, py, c, 255 if d <= 3 else 190)
                # Sculpted fierce bronze lower-jaw oni fanged mouthplate
                my = ph - 3
                fill_rect(diff, 2, my, pw - 2, ph - 1, CAT_EAST_UNDER[0])
                for fx in (2, pw - 3):
                    set_px(diff, fx, my, CAT_AGED_BRONZE[5])
                    set_px(diff, fx, my + 1, CAT_AGED_BRONZE[3])
                for gx in range(4, pw - 4, 2):
                    set_px(diff, gx, my + 1, CAT_AGED_BRONZE[2])

        elif mat == "weapon_blade":
            # Gleaming Eastern Qingfeng Spirit Jian with luminous jade fuller!
            diff, emis = paint_forged_blade_1to1(
                pw, ph, CAT_SILVER_BLADE,
                glow_pal=CAT_JADE_EMIS,
                has_fuller=(min(pw, ph) >= 3),
                diagonal_sheen=True,
                edge_nicks=False,
                seed_name=cube.name,
            )

        elif mat == "core_emissive":
            diff, emis = paint_faceted_gem_1to1(pw, ph, CAT_JADE_EMIS)
            emis[..., 3] = 240

        elif mat == "talisman_paper":
            diff = new_rgba(pw, ph, (218, 198, 146), 255)
            # Crisp dark border + cinnabar Daoist talisman runes
            for x in range(pw):
                set_px(diff, x, 0, (142, 118, 76))
                set_px(diff, x, ph - 1, (110, 88, 54))
            cx = pw // 2
            for y in range(2, ph - 2, 2):
                set_px(diff, cx, y, CAT_CINNABAR[2])
                if cx - 1 >= 1:
                    set_px(diff, cx - 1, y, CAT_CINNABAR[3])
                set_px(emis, cx, y, CAT_CINNABAR[3], 150)

        else:
            diff = paint_forged_plate(
                pw, ph, CAT_JADE_LAMELLAR, ao_p,
                face=face, seed_name=cube.name, thin_part=thin_p,
            )

        return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

    diff_img, emis_img = model.build_textures(face_painter)

    out_dir = os.path.join(RES_ASSETS, "textures", "entity", "mob")
    os.makedirs(out_dir, exist_ok=True)
    diff_img.save(os.path.join(out_dir, "mob_bamboo_demon_general.png"))
    emis_img.save(os.path.join(out_dir, "mob_bamboo_demon_general_emissive.png"))
    print("      Saved Bamboo Demon General Cataclysm Eastern pixel-art textures (256x256).")
    return model, diff_img, emis_img


# =============================================================================
# High-Res Multi-Angle Visual QA Sheet Generator (Inspect BEFORE Launching MC!)
# =============================================================================

def render_item_3d_preview(model_json: Dict, tex_img: Image.Image, yaw_deg: float, pitch_deg: float, size: int = 512) -> Image.Image:
    """Fast deterministic software Z-buffer rasterizer for our 1:1 UV 3D greatsword."""
    arr = np.asarray(tex_img.convert("RGBA"), dtype=np.uint8)
    th, tw = arr.shape[:2]
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., 0], out[..., 1], out[..., 2], out[..., 3] = 20, 23, 34, 255
    zbuf = np.full((size, size), -1e9, dtype=np.float32)

    ry, rp = math.radians(yaw_deg), math.radians(pitch_deg)
    cy, sy = math.cos(ry), math.sin(ry)
    cp, sp = math.cos(rp), math.sin(rp)

    def rot_cam(v):
        x, y, z = v[0] - 8.0, v[1] - 16.0, v[2] - 8.0
        x1 = x * cy + z * sy
        z1 = -x * sy + z * cy
        y2 = y * cp - z1 * sp
        z2 = y * sp + z1 * cp
        return np.array([x1, y2, z2], dtype=np.float32)

    def apply_el_rot(pt, rot):
        if not rot:
            return pt
        ox, oy, oz = rot["origin"]
        p = np.array([pt[0] - ox, pt[1] - oy, pt[2] - oz], dtype=np.float32)
        for ax, idx in (("x", 0), ("y", 1), ("z", 2)):
            ang = rot.get(ax, 0.0)
            if abs(ang) > 1e-4:
                r = math.radians(ang)
                c, s = math.cos(r), math.sin(r)
                if ax == "x":
                    p = np.array([p[0], p[1] * c - p[2] * s, p[1] * s + p[2] * c])
                elif ax == "y":
                    p = np.array([p[0] * c + p[2] * s, p[1], -p[0] * s + p[2] * c])
                else:
                    p = np.array([p[0] * c - p[1] * s, p[0] * s + p[1] * c, p[2]])
        return p + np.array([ox, oy, oz], dtype=np.float32)

    scale = size / 34.0
    light_dir = np.array([0.4, 0.7, 0.6], dtype=np.float32)
    light_dir /= np.linalg.norm(light_dir)

    face_quads = {
        "north": lambda f, t: [(t[0], t[1], f[2]), (f[0], t[1], f[2]), (f[0], f[1], f[2]), (t[0], f[1], f[2])],
        "south": lambda f, t: [(f[0], t[1], t[2]), (t[0], t[1], t[2]), (t[0], f[1], t[2]), (f[0], f[1], t[2])],
        "west":  lambda f, t: [(f[0], t[1], f[2]), (f[0], t[1], t[2]), (f[0], f[1], t[2]), (f[0], f[1], f[2])],
        "east":  lambda f, t: [(t[0], t[1], t[2]), (t[0], t[1], f[2]), (t[0], f[1], f[2]), (t[0], f[1], t[2])],
        "up":    lambda f, t: [(f[0], t[1], f[2]), (t[0], t[1], f[2]), (t[0], t[1], t[2]), (f[0], t[1], t[2])],
        "down":  lambda f, t: [(f[0], f[1], t[2]), (t[0], f[1], t[2]), (t[0], f[1], f[2]), (f[0], f[1], f[2])],
    }

    for el in model_json["elements"]:
        f, t = el["from"], el["to"]
        rot = el.get("rotation")
        for fname, fdata in el["faces"].items():
            pts3 = [rot_cam(apply_el_rot(p, rot)) for p in face_quads[fname](f, t)]
            n = np.cross(pts3[1] - pts3[0], pts3[2] - pts3[0])
            nlen = np.linalg.norm(n)
            if nlen < 1e-6:
                continue
            n /= nlen
            if n[2] < 0:
                n = -n
            shade = 0.62 + 0.38 * max(0.0, float(np.dot(n, light_dir)))
            if el.get("light_emission", 0) > 0:
                shade = 1.0
            u0, v0, u1, v1 = fdata["uv"]
            uvs = [(u0 / 16.0, v0 / 16.0), (u1 / 16.0, v0 / 16.0), (u1 / 16.0, v1 / 16.0), (u0 / 16.0, v1 / 16.0)]
            for tri in ((0, 1, 2), (0, 2, 3)):
                p0, p1, p2 = pts3[tri[0]], pts3[tri[1]], pts3[tri[2]]
                q0, q1, q2 = uvs[tri[0]], uvs[tri[1]], uvs[tri[2]]
                sx0, sy0 = p0[0] * scale + size * 0.5, -p0[1] * scale + size * 0.5
                sx1, sy1 = p1[0] * scale + size * 0.5, -p1[1] * scale + size * 0.5
                sx2, sy2 = p2[0] * scale + size * 0.5, -p2[1] * scale + size * 0.5
                xmin = max(0, int(math.floor(min(sx0, sx1, sx2))))
                xmax = min(size - 1, int(math.ceil(max(sx0, sx1, sx2))))
                ymin = max(0, int(math.floor(min(sy0, sy1, sy2))))
                ymax = min(size - 1, int(math.ceil(max(sy0, sy1, sy2))))
                if xmax < xmin or ymax < ymin:
                    continue
                denom = (sy1 - sy2) * (sx0 - sx2) + (sx2 - sx1) * (sy0 - sy2)
                if abs(denom) < 1e-6:
                    continue
                yy, xx = np.mgrid[ymin:ymax + 1, xmin:xmax + 1]
                px = xx.astype(np.float32) + 0.5
                py = yy.astype(np.float32) + 0.5
                w0 = ((sy1 - sy2) * (px - sx2) + (sx2 - sx1) * (py - sy2)) / denom
                w1 = ((sy2 - sy0) * (px - sx2) + (sx0 - sx2) * (py - sy2)) / denom
                w2 = 1.0 - w0 - w1
                mask = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
                if not np.any(mask):
                    continue
                zz = w0 * p0[2] + w1 * p1[2] + w2 * p2[2]
                vis = mask & (zz > zbuf[ymin:ymax + 1, xmin:xmax + 1])
                if not np.any(vis):
                    continue
                uu = np.clip(np.floor((w0 * q0[0] + w1 * q1[0] + w2 * q2[0]) * tw).astype(np.int32), 0, tw - 1)
                vv = np.clip(np.floor((w0 * q0[1] + w1 * q1[1] + w2 * q2[1]) * th).astype(np.int32), 0, th - 1)
                rgba = arr[vv[vis], uu[vis]]
                valid_a = rgba[:, 3] > 128
                if not np.any(valid_a):
                    continue
                ys_v, xs_v = np.where(vis)
                ys_v, xs_v = ys_v[valid_a] + ymin, xs_v[valid_a] + xmin
                zbuf[ys_v, xs_v] = zz[vis][valid_a]
                rgb = np.clip(np.round(rgba[valid_a, :3].astype(np.float32) * shade), 0, 255).astype(np.uint8)
                out[ys_v, xs_v, :3] = rgb
                out[ys_v, xs_v, 3] = 255

    return Image.fromarray(out, "RGBA")


def build_qa_sheet(
    alkas_m, alkas_d, alkas_e,
    sword_json, sword_tex,
    mob_m, mob_d, mob_e,
) -> str:
    print("[QA] Rendering multi-angle Cataclysm Benchmark Trio preview sheet...")
    # Render Alkas front 3/4 + back 3/4
    alkas_front = render_model_view(
        alkas_m, alkas_d, alkas_e, width=520, height=520,
        cam_pos=(54.0, 44.0, -78.0), cam_target=(0.0, 33.0, 0.0), fov_deg=38.0,
    )
    alkas_back = render_model_view(
        alkas_m, alkas_d, alkas_e, width=520, height=520,
        cam_pos=(-48.0, 44.0, 78.0), cam_target=(0.0, 33.0, 0.0), fov_deg=38.0,
    )

    # Render Sword front + 3/4 + zoomed 128x128 1:1 texture atlas
    sword_front = render_item_3d_preview(sword_json, sword_tex, yaw_deg=18, pitch_deg=8, size=520)
    sword_34 = render_item_3d_preview(sword_json, sword_tex, yaw_deg=52, pitch_deg=14, size=520)
    sword_atlas_zoom = sword_tex.resize((512, 512), Image.Resampling.NEAREST)

    # Hide unused Western/other feature bones cleanly on mob_m copy before previewing Bamboo Demon General
    east_hidden = {"feat_helm_crest", "feat_talisman_seal", "weapon_greatsword", "weapon_staff_bow", "offhand_shield"}
    for b in mob_m.all_bones():
        if b.name in east_hidden:
            b.cubes.clear()
    mob_front = render_model_view(
        mob_m, mob_d, mob_e, width=520, height=520,
        cam_pos=(30.0, 26.0, -46.0), cam_target=(0.0, 19.0, 0.0), fov_deg=38.0,
    )
    mob_back = render_model_view(
        mob_m, mob_d, mob_e, width=520, height=520,
        cam_pos=(-28.0, 26.0, 46.0), cam_target=(0.0, 19.0, 0.0), fov_deg=38.0,
    )

    # Compose clean 3x2 + atlas sheet (1620 x 1120)
    sheet = Image.new("RGBA", (1620, 1120), (14, 16, 24, 255))
    draw = ImageDraw.Draw(sheet)

    panels = [
        (alkas_front,      20,  40, "1A. BOSS 1 ALKAS (FRONT 3/4) | Lifted Steel + S-Curve Gold"),
        (alkas_back,      550,  40, "1B. BOSS 1 ALKAS (BACK 3/4) | Barbed Feathers + Crimson Pleats"),
        (sword_front,    1080,  40, "2A. 3D IRON GREATSWORD | Beveled Diamond Blade (1:1 Texels)"),
        (mob_front,        20, 580, "3A. BAMBOO GENERAL (FRONT) | Jade Lamellar + Bronze Oni Mask"),
        (mob_back,        550, 580, "3B. BAMBOO GENERAL (BACK) | Bamboo-Indigo Cloud-Scroll Cape"),
        (sword_34,       1080, 580, "2B. 3D IRON GREATSWORD (ANGLE) | Thin Honed Edge + Sapphire"),
    ]
    for img, x, y, label in panels:
        sheet.paste(img, (x, y))
        draw.rectangle([x, y, x + 520, y + 520], outline=(196, 166, 102, 255), width=2)
        draw.rectangle([x + 4, y + 4, x + 516, y + 24], fill=(16, 18, 28, 220))
        draw.text((x + 10, y + 9), label, fill=(244, 213, 132, 255))

    draw.text((24, 12), "REALMBRIDGE RPG — CATACLYSM / MOWZIE PIXEL-ART BENCHMARK TRIO (ZERO BLUR, ZERO STRETCHED TILES)", fill=(244, 213, 132, 255))

    out_sheet = os.path.join(QA_DIR, "benchmark_trio_preview.png")
    sheet.save(out_sheet)
    sword_atlas_zoom.save(os.path.join(QA_DIR, "sword_atlas_1to1_zoom.png"))
    print(f"[QA] Saved preview sheets to {QA_DIR}")
    return out_sheet


def main() -> None:
    alkas_m, alkas_d, alkas_e = paint_boss_alkas_cataclysm()
    sword_json, sword_tex = build_benchmark_iron_greatsword()
    mob_m, mob_d, mob_e = paint_bamboo_demon_general_cataclysm()
    sheet_path = build_qa_sheet(alkas_m, alkas_d, alkas_e, sword_json, sword_tex, mob_m, mob_d, mob_e)
    print("DONE! Preview sheet:", sheet_path)


if __name__ == "__main__":
    main()
