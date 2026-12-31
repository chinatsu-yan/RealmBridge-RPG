"""
build_v1_mobs.py — Local Python + Pillow + NumPy 32px/block Monster Archetype Modeling,
Geometric Soft-AO Baking, 24-Variant Texture/Emissive Generator, NeoForge 26.1.2
Hot-Reload Animation JSON & Java Model Exporter, and Z-Buffer Visual QA Pipeline.

Zero Colab GPU usage. Zero random pixel noise (100% deterministic 70/20/10 palettes).

4 Reusable Archetypes (1:1 world scale, 16u = 1 block, UV 128x128 -> PNG 256x256 = 32px/block):
  1. mob_agile_small        (Goblin Scout, Flame Imp Servant, Mountain Spirit)
  2. mob_quadruped_beast    (Corrupted Wolf, Demon Wolf, Twilight Alpha Wolf)
  3. mob_humanoid_fighter   (12 Western/Eastern/Hybrid warriors, knights, puppets & elites)
  4. mob_floating_construct (Arcane Golem, Talisman Wisp, Rift Void Construct + 3 prop fallbacks)
"""

from __future__ import annotations

import argparse
import json
import math
import os
import shutil
import sys
from dataclasses import dataclass, field
from typing import Callable, Dict, Iterable, List, Optional, Set, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mc_model_kit import AnimationClip, Bone, Cube, MCModel, euler_zyx
from cataclysm_pixel_art import (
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
    _name_seed,
    apply_subtle_ao_clamp,
    fill_rect as cat_fill_rect,
    hex_rgb,
    idx_to_rgba,
    new_rgba,
    paint_eastern_lamellar,
    paint_faceted_gem_1to1,
    paint_forged_blade_1to1,
    paint_forged_plate,
    paint_leather_wrap_1to1,
    paint_metallic_gold,
    paint_pleated_brocade,
    palette_arr,
    set_px as cat_set_px,
)

WORKSPACE_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
MOBS_MODEL_DIR = os.path.join(WORKSPACE_ROOT, "assets", "models", "mobs")
PREVIEWS_DIR = os.path.join(MOBS_MODEL_DIR, "previews")
TEX_OUT_DIR = os.path.join(
    WORKSPACE_ROOT, "src", "main", "resources", "assets", "realmbridge", "textures", "entity", "mob"
)
ANIM_BASE_DIR = os.path.join(
    WORKSPACE_ROOT, "src", "main", "resources", "assets", "realmbridge", "neoforge", "animations", "entity"
)
JAVA_OUT_DIR = os.path.join(
    WORKSPACE_ROOT, "src", "main", "java", "com", "realmbridge", "rpg", "client", "render", "mob"
)
DATAPACK_MOBS_DIR = os.path.join(
    WORKSPACE_ROOT, "src", "main", "resources", "data", "realmbridge", "rpg", "mobs", "entities"
)
BRAIN_OVERVIEW_PATH = (
    r"C:\Users\natsu\.gemini\antigravity\brain\3c84aa9d-1a69-46f9-9fb6-676c5644cf35\v1_mobs_overview.png"
)

# Optional toggleable feature bone prefixes that should NOT cast baked AO onto the core body
OPTIONAL_FEATURE_PREFIXES = (
    "feat_",
    "weapon_",
    "offhand_",
)

_BAYER2 = np.array([[-0.375, 0.125], [0.375, -0.125]], dtype=np.float32)


# =============================================================================
# 1. Color Ramp & Pixel Helpers (ZERO Random Noise, 70/20/10 Hue-Shifted LUTs)
# =============================================================================

def hex_rgb(h: str) -> Tuple[int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def build_smooth_lut(hex_stops: List[str], n_steps: int = 16) -> np.ndarray:
    anchors = np.array([hex_rgb(c) for c in hex_stops], dtype=np.float32)
    src_t = np.linspace(0.0, 1.0, len(anchors), dtype=np.float32)
    dst_t = np.linspace(0.0, 1.0, n_steps, dtype=np.float32)
    out = np.zeros((n_steps, 3), dtype=np.uint8)
    for ch in range(3):
        out[:, ch] = np.clip(np.round(np.interp(dst_t, src_t, anchors[:, ch])), 0, 255).astype(np.uint8)
    return out


def make_rgba(pw: int, ph: int, col=(0, 0, 0), alpha: int = 255) -> np.ndarray:
    arr = np.zeros((ph, pw, 4), dtype=np.uint8)
    arr[..., 0] = col[0]
    arr[..., 1] = col[1]
    arr[..., 2] = col[2]
    arr[..., 3] = alpha
    return arr


def set_px(arr: np.ndarray, x: int, y: int, col, alpha: int = 255) -> None:
    ph, pw = arr.shape[:2]
    if 0 <= x < pw and 0 <= y < ph:
        arr[y, x, 0] = col[0]
        arr[y, x, 1] = col[1]
        arr[y, x, 2] = col[2]
        arr[y, x, 3] = alpha


def blend_px(arr: np.ndarray, x: int, y: int, col, t: float, alpha: Optional[int] = None) -> None:
    ph, pw = arr.shape[:2]
    if 0 <= x < pw and 0 <= y < ph and t > 0.0:
        tt = min(1.0, max(0.0, t))
        cur = arr[y, x, :3].astype(np.float32)
        dst = np.array(col, dtype=np.float32)
        arr[y, x, :3] = np.clip(np.round(cur * (1.0 - tt) + dst * tt), 0, 255).astype(np.uint8)
        if alpha is not None:
            arr[y, x, 3] = max(int(arr[y, x, 3]), int(alpha))


def shift_px_tone(arr: np.ndarray, x: int, y: int, delta: Tuple[int, int, int]) -> None:
    ph, pw = arr.shape[:2]
    if 0 <= x < pw and 0 <= y < ph and arr[y, x, 3] > 0:
        for ch in range(3):
            v = int(arr[y, x, ch]) + delta[ch]
            arr[y, x, ch] = 0 if v < 0 else (255 if v > 255 else v)


def fill_rect(arr: np.ndarray, x0: int, y0: int, x1: int, y1: int, col, alpha: int = 255) -> None:
    ph, pw = arr.shape[:2]
    x0, x1 = max(0, min(pw, x0)), max(0, min(pw, x1))
    y0, y1 = max(0, min(ph, y0)), max(0, min(ph, y1))
    if x1 > x0 and y1 > y0:
        arr[y0:y1, x0:x1, :3] = col
        arr[y0:y1, x0:x1, 3] = alpha


def sample_ramp_smooth(val_01: np.ndarray, lut: np.ndarray, micro_dither: bool = True) -> np.ndarray:
    n_stops = len(lut)
    v = np.clip(val_01, 0.0, 1.0)
    if micro_dither and v.ndim == 2 and v.shape[0] >= 4 and v.shape[1] >= 4:
        ph, pw = v.shape
        yy = np.arange(ph)[:, None] & 1
        xx = np.arange(pw)[None, :] & 1
        dither = _BAYER2[yy, xx] * (0.45 / max(1.0, float(n_stops - 1)))
        v = np.clip(v + dither, 0.0, 1.0)
    idx = np.clip(np.round(v * (n_stops - 1)).astype(np.int32), 0, n_stops - 1)
    return lut[idx]


def smooth_patch_edge_safe(patch: np.ndarray, passes: int) -> np.ndarray:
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


# =============================================================================
# 2. Pure-NumPy Local Geometric Raytraced Soft-AO + Directional Keylight Baker
# =============================================================================

def _bone_is_optional(bone: Bone) -> bool:
    cur: Optional[Bone] = bone
    while cur is not None:
        if any(cur.name.startswith(p) for p in OPTIONAL_FEATURE_PREFIXES):
            return True
        cur = cur.parent
    return False


def _fibonacci_hemisphere(n_dirs: int = 16) -> np.ndarray:
    """Stratified local +Z hemisphere directions (z >= 0.18) for clean noise-free AO."""
    golden = math.pi * (3.0 - math.sqrt(5.0))
    dirs = []
    for i in range(n_dirs):
        z = 0.18 + 0.80 * ((i + 0.5) / n_dirs)
        r = math.sqrt(max(0.0, 1.0 - z * z))
        theta = golden * i
        dirs.append((r * math.cos(theta), r * math.sin(theta), z))
    arr = np.array(dirs, dtype=np.float32)
    arr /= np.linalg.norm(arr, axis=1, keepdims=True)
    return arr


_HEMI_DIRS = _fibonacci_hemisphere(16)


def bake_local_ao_and_keylight(model: MCModel) -> Dict[Tuple[str, str], Tuple[np.ndarray, np.ndarray]]:
    """
    Computes exact local geometric hemisphere raytraced Soft-AO + Directional Keylight
    per (cube.uuid, face_name) at 1x UV resolution, then bilinearly upsamples to tex_scale (2x)
    with edge-safe per-face smoothing. Zero cross-island bleed, zero noise, <0.4s per archetype!
    """
    transforms = model.evaluate_world_transforms(clip=None, t=0.0)

    # Collect core occluder boxes (exclude optional toggleable feature bones so hiding a
    # feature never leaves an orphaned black shadow on the main body!)
    occluders = []
    for bone, cube in model.all_cubes():
        if _bone_is_optional(bone):
            continue
        dx, dy, dz = cube.size
        if dx <= 0 or dy <= 0 or dz <= 0:
            continue
        R, P = transforms[bone.name]
        orig = np.array(bone.origin, dtype=np.float32)
        inf = float(cube.inflate)
        bmin = np.array([cube.frm[0] - inf, cube.frm[1] - inf, cube.frm[2] - inf], dtype=np.float32) - orig
        bmax = np.array([cube.to[0] + inf, cube.to[1] + inf, cube.to[2] + inf], dtype=np.float32) - orig
        center_local = 0.5 * (bmin + bmax)
        half_ext = 0.5 * (bmax - bmin)
        center_w = (R.astype(np.float32) @ center_local) + P.astype(np.float32)
        radius = float(np.linalg.norm(half_ext))
        occluders.append({
            "uuid": cube.uuid,
            "RT": R.T.astype(np.float32),
            "P": P.astype(np.float32),
            "bmin": bmin,
            "bmax": bmax,
            "center_w": center_w,
            "radius": radius,
        })

    key_dir = np.array([0.42, 0.78, -0.46], dtype=np.float32)
    key_dir /= np.linalg.norm(key_dir)
    fill_dir = np.array([-0.64, 0.36, -0.52], dtype=np.float32)
    fill_dir /= np.linalg.norm(fill_dir)
    rim_dir = np.array([-0.18, 0.45, 0.87], dtype=np.float32)
    rim_dir /= np.linalg.norm(rim_dir)

    # Height normalization range
    all_ys = []
    for bone, cube in model.all_cubes():
        R, P = transforms[bone.name]
        orig = np.array(bone.origin, dtype=np.float64)
        for yv in (cube.frm[1], cube.to[1]):
            pt = np.array([0.5 * (cube.frm[0] + cube.to[0]), yv, 0.5 * (cube.frm[2] + cube.to[2])]) - orig
            all_ys.append(float((R @ pt + P)[1]))
    min_model_y = min(all_ys) if all_ys else 0.0
    span_model_y = max(12.0, (max(all_ys) - min_model_y) if all_ys else 32.0)

    ao_max_dist = 9.5
    s = model.tex_scale
    baked: Dict[Tuple[str, str], Tuple[np.ndarray, np.ndarray]] = {}

    for bone, cube in model.all_cubes():
        R, P = transforms[bone.name]
        Rf = R.astype(np.float32)
        Pf = P.astype(np.float32)
        orig = np.array(bone.origin, dtype=np.float32)
        inf = float(cube.inflate)
        x0, y0, z0 = cube.frm[0] - inf, cube.frm[1] - inf, cube.frm[2] - inf
        x1, y1, z1 = cube.to[0] + inf, cube.to[1] + inf, cube.to[2] + inf
        rects = model.get_face_uv_rects(cube)

        # Face quad vertices (TL, TR, BR, BL) matching mc_model_kit UV layout
        face_defs = [
            ("north", (x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0), (0.0, 0.0, -1.0)),
            ("south", (x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1), (0.0, 0.0, 1.0)),
            ("east",  (x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1), (1.0, 0.0, 0.0)),
            ("west",  (x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0), (-1.0, 0.0, 0.0)),
            ("up",    (x1, y1, z1), (x0, y1, z1), (x0, y1, z0), (x1, y1, z0), (0.0, 1.0, 0.0)),
            ("down",  (x1, y0, z0), (x0, y0, z0), (x0, y0, z1), (x1, y0, z1), (0.0, -1.0, 0.0)),
        ]

        # Cube world bounding sphere for broad-phase occluder culling
        c_loc = np.array([0.5 * (x0 + x1), 0.5 * (y0 + y1), 0.5 * (z0 + z1)], dtype=np.float32) - orig
        c_w = (Rf @ c_loc) + Pf
        c_rad = float(np.linalg.norm([0.5 * (x1 - x0), 0.5 * (y1 - y0), 0.5 * (z1 - z0)]))

        near_occs = [
            o for o in occluders
            if o["uuid"] != cube.uuid
            and float(np.linalg.norm(o["center_w"] - c_w)) <= (c_rad + o["radius"] + ao_max_dist)
        ]

        for fname, tl, tr, br, bl, n_loc in face_defs:
            if fname not in rects:
                continue
            _, _, rw, rh = rects[fname]
            if rw <= 0 or rh <= 0:
                continue
            pw, ph = rw * s, rh * s

            p_tl = Rf @ (np.array(tl, dtype=np.float32) - orig) + Pf
            p_tr = Rf @ (np.array(tr, dtype=np.float32) - orig) + Pf
            p_bl = Rf @ (np.array(bl, dtype=np.float32) - orig) + Pf
            du = p_tr - p_tl
            dv = p_bl - p_tl

            nw = Rf @ np.array(n_loc, dtype=np.float32)
            n_len = float(np.linalg.norm(nw))
            if n_len > 1e-6:
                nw /= n_len

            # Build orthonormal tangent frame around nw
            ref = np.array([0.0, 1.0, 0.0], dtype=np.float32) if abs(float(nw[1])) < 0.9 else np.array([1.0, 0.0, 0.0], dtype=np.float32)
            t1 = np.cross(ref, nw)
            t1 /= max(1e-6, float(np.linalg.norm(t1)))
            t2 = np.cross(nw, t1)
            hemi_w = (_HEMI_DIRS[:, 0:1] * t1[None, :] + _HEMI_DIRS[:, 1:2] * t2[None, :] + _HEMI_DIRS[:, 2:3] * nw[None, :])
            # (R, 3)

            # Evaluate at 1x UV grid (rw, rh)
            us = (np.arange(rw, dtype=np.float32) + 0.5) / float(rw)
            vs = (np.arange(rh, dtype=np.float32) + 0.5) / float(rh)
            uu, vv = np.meshgrid(us, vs)  # (rh, rw)
            pts = (
                p_tl[None, None, :]
                + uu[..., None] * du[None, None, :]
                + vv[..., None] * dv[None, None, :]
                + nw[None, None, :] * 0.14
            ).reshape(-1, 3)  # (M, 3)
            M = pts.shape[0]
            R_cnt = hemi_w.shape[0]

            if near_occs:
                min_t = np.full((M, R_cnt), ao_max_dist, dtype=np.float32)
                for occ in near_occs:
                    # Transform ray origins & directions into occ's bone-local space
                    o_loc = (pts - occ["P"][None, :]) @ occ["RT"].T  # (M, 3)
                    d_loc = hemi_w @ occ["RT"].T  # (R, 3)
                    inv_d = np.where(np.abs(d_loc) > 1e-6, 1.0 / np.where(np.abs(d_loc) > 1e-6, d_loc, 1.0), 1e9)
                    # Slab intersection: shape (M, R, 3)
                    t0 = (occ["bmin"][None, None, :] - o_loc[:, None, :]) * inv_d[None, :, :]
                    t1_s = (occ["bmax"][None, None, :] - o_loc[:, None, :]) * inv_d[None, :, :]
                    tmin = np.minimum(t0, t1_s).max(axis=2)
                    tmax = np.maximum(t0, t1_s).min(axis=2)
                    hit = (tmax >= np.maximum(tmin, 0.05)) & (tmin < min_t)
                    hit_t = np.where(tmin > 0.05, tmin, 0.05)
                    min_t = np.where(hit, hit_t, min_t)
                # Soft distance-weighted occlusion (close crevices darken strongly, distant fade smoothly)
                occ_strength = np.where(min_t < ao_max_dist, (1.0 - min_t / ao_max_dist) ** 1.35, 0.0)
                ao_1x = np.clip(1.0 - 0.85 * occ_strength.mean(axis=1), 0.18, 1.0).reshape(rh, rw)
            else:
                ao_1x = np.ones((rh, rw), dtype=np.float32)

            # Ground contact bounce AO near y=0
            height_01 = np.clip((pts[:, 1] - min_model_y) / span_model_y, 0.0, 1.0).reshape(rh, rw)
            ground_ao = 0.82 + 0.18 * np.clip(pts[:, 1] / 6.0, 0.0, 1.0).reshape(rh, rw)
            ao_1x = np.clip(ao_1x * ground_ao, 0.20, 1.0)

            # Directional keylight + sky dome + rim + subtle vertical lift
            ndotl = max(0.0, float(np.dot(nw, key_dir)))
            ndotf = max(0.0, float(np.dot(nw, fill_dir)))
            ndotr = max(0.0, float(np.dot(nw, rim_dir)))
            sky = 0.5 + 0.5 * float(nw[1])
            key_base = 0.24 + 0.54 * ndotl + 0.14 * ndotf + 0.12 * sky + 0.08 * (ndotr ** 1.5)
            key_1x = np.clip(key_base * (0.86 + 0.18 * height_01), 0.08, 1.0)

            # Bilinear upsample 1x -> tex_scale (2x) cleanly within face boundary
            ao_pil = Image.fromarray(np.clip(ao_1x * 255.0, 0, 255).astype(np.uint8), mode="L")
            key_pil = Image.fromarray(np.clip(key_1x * 255.0, 0, 255).astype(np.uint8), mode="L")
            ao_2x = np.asarray(ao_pil.resize((pw, ph), Image.Resampling.BILINEAR), dtype=np.float32) / 255.0
            key_2x = np.asarray(key_pil.resize((pw, ph), Image.Resampling.BILINEAR), dtype=np.float32) / 255.0

            # Protect thin parts from dark erosion & smooth broad plates
            if min(pw, ph) <= 4 or cube.style.get("thin_protect", False):
                ao_2x = np.maximum(ao_2x, 0.54)
            else:
                ao_2x = smooth_patch_edge_safe(ao_2x, passes=2 if min(pw, ph) >= 8 else 1)
                key_2x = smooth_patch_edge_safe(key_2x, passes=1)

            baked[(cube.uuid, fname)] = (np.clip(ao_2x, 0.18, 1.0), np.clip(key_2x, 0.06, 1.0))

    return baked


# =============================================================================
# 3. Four High-Detail 32px/block Archetype Geometry + Animation Builders
# =============================================================================

def build_mob_agile_small() -> MCModel:
    """
    Archetype 1: mob_agile_small (~22u / 1.38 blocks tall, crouched agile silhouette).
    Supports Goblin Scout, Flame Imp Servant, Mountain Spirit.
    Optional feature bones: feat_hood, feat_horns, feat_mask, weapon_dagger, weapon_orb.
    """
    m = MCModel("mob_agile_small", uv_w=128, uv_h=128, tex_scale=2)
    root = m.root

    # Pelvis & Agile Bent Digitigrade Legs (Grounded cleanly at Y=0!)
    pelvis = root.add_bone("pelvis", origin=(0, 9.5, 1.0), color_idx=1)
    pelvis.add_cube("pelvis_core", (-3.5, 8.0, -2.0), (3.5, 11.0, 3.0), material="armor_under", color_idx=1)
    pelvis.add_cube("waist_belt", (-4.0, 9.0, -2.5), (4.0, 11.0, 3.5), material="trim_accent", style={"thin_protect": True}, color_idx=2)
    pelvis.add_cube("belt_buckle", (-1.0, 8.5, -3.2), (1.0, 10.5, -2.2), material="trim_accent", color_idx=2)
    pelvis.add_cube("loin_front", (-2.0, 4.5, -2.8), (2.0, 9.5, -1.8), material="cloth_cape", style={"tattered": True, "double_sided": True}, rot=(8, 0, 0), pivot=(0, 9.5, -2.3), color_idx=5)

    # Flowing rear waist sash / imp tail (tucked cleanly below cloak hem so ZERO clipping!)
    tail_sash = pelvis.add_bone("tail_sash", origin=(0, 7.5, 3.4), rotation=(-8, 0, 0), color_idx=5)
    tail_sash.add_cube("tail_sash_1", (-0.5, 6.5, 3.2), (0.5, 7.5, 8.2), material="armor_primary", style={"thin_protect": True}, color_idx=5)
    tail_sash.add_cube("tail_sash_2", (-1.0, 7.0, 8.0), (1.0, 9.0, 12.0), material="trim_accent", style={"emissive_tip": True, "thin_protect": True}, rot=(24, 0, 0), pivot=(0, 7.5, 8.2), color_idx=4)

    for side, sgn in (("right", +1), ("left", -1)):
        hx = 3.0 * sgn
        leg = pelvis.add_bone(f"{side}_leg", origin=(hx, 9.0, 0.8), rotation=(18, -8 * sgn, 5 * sgn), color_idx=1)
        lx0, lx1 = (1.5, 4.5) if sgn > 0 else (-4.5, -1.5)
        leg.add_cube(f"{side}_thigh", (lx0, 4.0, -1.2), (lx1, 9.0, 2.8), material="armor_primary", color_idx=0)
        leg.add_cube(f"{side}_thigh_wrap", (lx0, 4.8, -1.7), (lx1, 7.8, 2.3), material="armor_under", inflate=0.1, color_idx=1)

        shin = leg.add_bone(f"{side}_shin", origin=(hx, 4.5, 0.8), rotation=(-18, 0, -5 * sgn), color_idx=0)
        shin.add_cube(f"{side}_knee", (lx0 + 0.5, 3.5, -2.0), (lx1 - 0.5, 5.5, 0.0), material="trim_accent", rot=(-12, 0, 0), pivot=(hx, 4.5, -1.0), color_idx=2)
        shin.add_cube(f"{side}_calf", (lx0 + 0.5, 1.0, -0.5), (lx1 - 0.5, 5.0, 2.5), material="armor_under", color_idx=1)
        shin.add_cube(f"{side}_foot", (lx0, 0.0, -3.0), (lx1, 2.0, 2.0), material="armor_primary", color_idx=0)
        # Clawed toes
        shin.add_cube(f"{side}_toe", (lx0 + 0.5, 0.0, -4.5), (lx1 - 0.5, 1.0, -2.5), material="fang_horn", color_idx=3)

    # Hunched Agile Torso
    torso = pelvis.add_bone("torso", origin=(0, 10.5, 1.0), rotation=(-16, 0, 0), color_idx=0)
    torso.add_cube("chest_core", (-3.5, 10.5, -2.0), (3.5, 17.5, 3.0), material="armor_primary", style={"seams": 2}, color_idx=0)
    torso.add_cube("chest_harness", (-4.0, 12.5, -2.7), (4.0, 16.5, 3.3), material="armor_under", style={"chest_emblem": True}, color_idx=1)
    torso.add_cube("chest_core_gem", (-1.0, 13.5, -3.2), (1.0, 15.5, -2.2), material="core_emissive", color_idx=4)
    torso.add_cube("collar_scarf", (-4.0, 16.5, -3.0), (4.0, 18.5, 3.0), material="cloth_cape", style={"trim_lip": "top"}, color_idx=5)

    # Asymmetric sculpted shoulder pads
    torso.add_cube("pauldron_r", (3.2, 15.0, -2.8), (6.2, 18.0, 3.2), material="armor_primary", style={"trim_lip": "top"}, rot=(0, 0, -20), pivot=(3.5, 17.2, 0.2), color_idx=0)
    torso.add_cube("pauldron_l", (-6.2, 15.0, -2.8), (-3.2, 18.0, 3.2), material="armor_primary", style={"trim_lip": "top"}, rot=(0, 0, 20), pivot=(-3.5, 17.2, 0.2), color_idx=0)

    # 2-Segment Fluttering Scout Mantle / Leaf Cape (ends cleanly above tail_sash!)
    c1 = torso.add_bone("cape_1", origin=(0, 17.0, 3.4), rotation=(-22, 0, 0), color_idx=5)
    c1.add_cube("cape_seg1", (-4.0, 12.0, 3.2), (4.0, 17.0, 4.2), material="cloth_cape", style={"double_sided": True, "thin_protect": True}, color_idx=5)
    c2 = c1.add_bone("cape_2", origin=(0, 12.0, 3.4), rotation=(-14, 0, 0), color_idx=5)
    c2.add_cube("cape_seg2", (-4.5, 7.0, 3.2), (4.5, 12.0, 4.2), material="cloth_cape", style={"tattered": True, "double_sided": True, "thin_protect": True}, color_idx=5)

    # Expressive Predator Head (Zero blocky human face!)
    head = torso.add_bone("head", origin=(0, 17.5, -0.5), rotation=(12, 0, 0), color_idx=3)
    head.add_cube("head_cranium", (-3.5, 17.5, -4.5), (3.5, 23.5, 2.5), material="face_eyes", color_idx=3)
    head.add_cube("brow_ridge", (-4.0, 21.5, -5.2), (4.0, 23.5, -2.2), material="armor_primary", rot=(-10, 0, 0), pivot=(0, 22.5, -3.8), color_idx=0)
    head.add_cube("snout_chin", (-2.0, 17.5, -5.6), (2.0, 19.5, -3.6), material="armor_primary", rot=(8, 0, 0), pivot=(0, 18.5, -4.5), color_idx=0)

    # Swept-back Dynamic Long Ears (+rot_z tilts +X UP, -rot_y sweeps +X BACK toward +Z!)
    ear_r = head.add_bone("ear_right", origin=(3.2, 21.2, -1.0), rotation=(6, -28, 22), color_idx=3)
    ear_r.add_cube("ear_r_base", (3.2, 20.2, -2.0), (8.2, 22.2, 0.0), material="armor_primary", style={"thin_protect": True}, color_idx=3)
    ear_r.add_cube("ear_r_tip", (7.8, 20.7, -1.5), (10.8, 21.7, -0.5), material="trim_accent", style={"thin_protect": True}, rot=(0, -14, 14), pivot=(8.0, 21.2, -1.0), color_idx=2)

    ear_l = head.add_bone("ear_left", origin=(-3.2, 21.2, -1.0), rotation=(6, 28, -22), color_idx=3)
    ear_l.add_cube("ear_l_base", (-8.2, 20.2, -2.0), (-3.2, 22.2, 0.0), material="armor_primary", style={"thin_protect": True}, color_idx=3)
    ear_l.add_cube("ear_l_tip", (-10.8, 20.7, -1.5), (-7.8, 21.7, -0.5), material="trim_accent", style={"thin_protect": True}, rot=(0, 14, -14), pivot=(-8.0, 21.2, -1.0), color_idx=2)

    # Optional Head Feature 1: Jagged Scout Hood / Visor Crest (Goblin Scout)
    feat_hood = head.add_bone("feat_hood", origin=(0, 23.0, -1.0), color_idx=5)
    feat_hood.add_cube("hood_top", (-4.0, 22.5, -5.0), (4.0, 24.5, 3.0), material="cloth_cape", style={"trim_lip": "top"}, rot=(-8, 0, 0), pivot=(0, 23.5, -1.0), color_idx=5)
    feat_hood.add_cube("hood_tail", (-2.5, 20.5, 2.5), (2.5, 23.5, 6.5), material="cloth_cape", rot=(-24, 0, 0), pivot=(0, 22.5, 2.8), color_idx=5)

    # Optional Head Feature 2: Curved Demon Imp Horns (Flame Imp Servant)
    feat_horns = head.add_bone("feat_horns", origin=(0, 23.0, -1.5), color_idx=4)
    for sgn, sn in ((+1, "r"), (-1, "l")):
        hx0, hx1 = (2.2, 4.2) if sgn > 0 else (-4.2, -2.2)
        feat_horns.add_cube(f"imp_horn_{sn}1", (hx0, 22.5, -3.5), (hx1, 26.5, -1.5), material="fang_horn", style={"emissive_tip": True}, rot=(18, -12 * sgn, -28 * sgn), pivot=(3.2 * sgn, 23.0, -2.5), color_idx=4)
        tx0, tx1 = (3.8, 4.8) if sgn > 0 else (-4.8, -3.8)
        feat_horns.add_cube(f"imp_horn_{sn}2", (tx0, 25.5, -1.5), (tx1, 29.5, -0.5), material="core_emissive", style={"thin_protect": True}, rot=(34, 0, -16 * sgn), pivot=(4.3 * sgn, 26.0, -1.0), color_idx=4)

    # Optional Head Feature 3: Eastern Carved Spirit Mask & Moss Antlers (Mountain Spirit, cleanly clears snout!)
    feat_mask = head.add_bone("feat_mask", origin=(0, 20.5, -5.6), color_idx=2)
    feat_mask.add_cube("spirit_mask_plate", (-4.0, 17.2, -6.5), (4.0, 24.2, -5.5), material="face_eyes", style={"mask_mode": True, "thin_protect": True}, color_idx=2)
    feat_mask.add_cube("spirit_crest_c", (-1.0, 23.8, -6.2), (1.0, 26.8, -5.2), material="trim_accent", style={"thin_protect": True}, color_idx=2)
    feat_mask.add_cube("spirit_antler_r", (2.5, 23.5, -5.0), (3.5, 28.5, -4.0), material="fang_horn", style={"emissive_tip": True, "thin_protect": True}, rot=(10, 0, -28), pivot=(3.0, 24.0, -4.5), color_idx=4)
    feat_mask.add_cube("spirit_antler_l", (-3.5, 23.5, -5.0), (-2.5, 28.5, -4.0), material="fang_horn", style={"emissive_tip": True, "thin_protect": True}, rot=(10, 0, 28), pivot=(-3.0, 24.0, -4.5), color_idx=4)

    # Articulated Agile Arms + Toggleable Seamless Shortblade & Floating Focus Orb
    r_arm = torso.add_bone("right_arm", origin=(4.8, 16.5, 0.2), rotation=(-12, 0, 14), color_idx=0)
    r_arm.add_cube("r_upper_arm", (3.8, 11.5, -1.3), (6.8, 16.5, 1.7), material="armor_primary", color_idx=0)
    r_fore = r_arm.add_bone("right_forearm", origin=(5.3, 11.5, 0.2), rotation=(28, 0, -6), color_idx=0)
    r_fore.add_cube("r_forearm_box", (3.8, 6.5, -1.3), (6.8, 11.5, 1.7), material="armor_under", style={"trim_lip": "bot"}, color_idx=1)

    w_dag = r_fore.add_bone("weapon_dagger", origin=(5.3, 7.2, -0.5), rotation=(4, -10, 0), color_idx=2)
    w_dag.add_cube("dag_hilt", (4.8, 6.2, -3.0), (5.8, 8.2, 2.0), material="armor_under", color_idx=1)
    w_dag.add_cube("dag_guard", (4.3, 5.7, -4.0), (6.3, 8.7, -3.0), material="trim_accent", color_idx=2)
    w_dag.add_cube("dag_blade_1", (4.8, 6.2, -10.0), (5.8, 8.2, -4.0), material="weapon_blade", style={"thin_protect": True, "blade_continuous": True}, color_idx=2)
    w_dag.add_cube("dag_blade_tip", (4.8, 6.7, -14.0), (5.8, 7.7, -10.0), material="weapon_blade", style={"thin_protect": True, "blade_continuous": True}, color_idx=4)

    l_arm = torso.add_bone("left_arm", origin=(-4.8, 16.5, 0.2), rotation=(-8, 0, -14), color_idx=0)
    l_arm.add_cube("l_upper_arm", (-6.8, 11.5, -1.3), (-3.8, 16.5, 1.7), material="armor_primary", color_idx=0)
    l_fore = l_arm.add_bone("left_forearm", origin=(-5.3, 11.5, 0.2), rotation=(34, 0, 6), color_idx=0)
    l_fore.add_cube("l_forearm_box", (-6.8, 6.5, -1.3), (-3.8, 11.5, 1.7), material="armor_under", style={"trim_lip": "bot"}, color_idx=1)

    w_orb = l_fore.add_bone("weapon_orb", origin=(-5.3, 7.0, -3.5), rotation=(0, 0, 0), color_idx=4)
    w_orb.add_cube("orb_core", (-6.8, 5.5, -5.0), (-3.8, 8.5, -2.0), material="core_emissive", rot=(35, 45, 0), pivot=(-5.3, 7.0, -3.5), color_idx=4)
    w_orb.add_cube("orb_cage_1", (-7.3, 6.5, -4.0), (-3.3, 7.5, -3.0), material="trim_accent", style={"thin_protect": True}, rot=(0, 35, 25), pivot=(-5.3, 7.0, -3.5), color_idx=2)
    w_orb.add_cube("orb_cage_2", (-5.8, 5.0, -5.5), (-4.8, 9.0, -4.5), material="trim_accent", style={"thin_protect": True}, rot=(25, 0, -25), pivot=(-5.3, 7.0, -3.5), color_idx=2)

    # --- 5 Smooth Animations for mob_agile_small ---
    idle = m.add_animation("idle", 2.0, "loop")
    idle.add_pos("pelvis", [(0.0, (0, 0, 0)), (1.0, (0, -0.6, 0)), (2.0, (0, 0, 0))])
    idle.add_rot("torso", [(0.0, (0, 0, 0)), (1.0, (-4, 0, 0)), (2.0, (0, 0, 0))])
    idle.add_rot("head", [(0.0, (0, 0, 0)), (0.6, (3, 7, 2)), (1.4, (2, -6, -2)), (2.0, (0, 0, 0))])
    idle.add_rot("ear_right", [(0.0, (0, 0, 0)), (0.5, (0, -8, 6)), (1.0, (0, 4, -3)), (2.0, (0, 0, 0))])
    idle.add_rot("ear_left", [(0.0, (0, 0, 0)), (0.5, (0, 8, -6)), (1.0, (0, -4, 3)), (2.0, (0, 0, 0))])
    idle.add_rot("right_arm", [(0.0, (0, 0, 0)), (1.0, (6, 0, 4)), (2.0, (0, 0, 0))])
    idle.add_rot("left_arm", [(0.0, (0, 0, 0)), (1.0, (5, 0, -4)), (2.0, (0, 0, 0))])
    idle.add_rot("cape_1", [(0.0, (0, 0, 0)), (1.0, (-6, 0, 0)), (2.0, (0, 0, 0))])
    idle.add_rot("cape_2", [(0.0, (0, 0, 0)), (0.8, (-10, 0, 0)), (1.6, (4, 0, 0)), (2.0, (0, 0, 0))])
    idle.add_rot("tail_sash", [(0.0, (0, -6, 0)), (1.0, (4, 6, 0)), (2.0, (0, -6, 0))])

    walk = m.add_animation("walk", 0.65, "loop")
    walk.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.16, (0, 1.2, 0)), (0.32, (0, -0.5, 0)), (0.49, (0, 1.2, 0)), (0.65, (0, 0, 0))])
    walk.add_rot("torso", [(0.0, (-10, 8, 0)), (0.32, (-10, -8, 0)), (0.65, (-10, 8, 0))])
    walk.add_rot("right_leg", [(0.0, (34, 0, 0)), (0.32, (-30, 0, 0)), (0.65, (34, 0, 0))])
    walk.add_rot("right_shin", [(0.0, (-12, 0, 0)), (0.16, (-36, 0, 0)), (0.32, (-8, 0, 0)), (0.49, (-24, 0, 0)), (0.65, (-12, 0, 0))])
    walk.add_rot("left_leg", [(0.0, (-30, 0, 0)), (0.32, (34, 0, 0)), (0.65, (-30, 0, 0))])
    walk.add_rot("left_shin", [(0.0, (-8, 0, 0)), (0.16, (-24, 0, 0)), (0.32, (-12, 0, 0)), (0.49, (-36, 0, 0)), (0.65, (-8, 0, 0))])
    walk.add_rot("right_arm", [(0.0, (-28, 0, 6)), (0.32, (32, 0, 6)), (0.65, (-28, 0, 6))])
    walk.add_rot("left_arm", [(0.0, (32, 0, -6)), (0.32, (-28, 0, -6)), (0.65, (32, 0, -6))])
    walk.add_rot("cape_1", [(0.0, (-24, 0, 0)), (0.32, (-32, 0, 0)), (0.65, (-24, 0, 0))])
    walk.add_rot("cape_2", [(0.0, (-16, 0, 0)), (0.32, (-24, 0, 0)), (0.65, (-16, 0, 0))])

    atk = m.add_animation("attack", 0.75, "once")
    atk.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.22, (0, -1.5, 2.0)), (0.40, (0, 1.0, -3.5)), (0.58, (0, -0.5, -1.5)), (0.75, (0, 0, 0))])
    atk.add_rot("torso", [(0.0, (0, 0, 0)), (0.22, (12, -32, -8)), (0.40, (-24, 38, 10)), (0.58, (-12, 22, 4)), (0.75, (0, 0, 0))])
    atk.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.22, (105, -24, 38)), (0.40, (35, 42, -18)), (0.58, (18, 22, -6)), (0.75, (0, 0, 0))])
    atk.add_rot("right_forearm", [(0.0, (0, 0, 0)), (0.22, (28, 0, 0)), (0.40, (-18, 0, 0)), (0.75, (0, 0, 0))])
    atk.add_rot("weapon_dagger", [(0.0, (0, 0, 0)), (0.22, (24, 0, 0)), (0.40, (-42, 0, 0)), (0.75, (0, 0, 0))])
    atk.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.22, (-24, 18, -16)), (0.40, (68, -22, -8)), (0.75, (0, 0, 0))])
    atk.add_rot("cape_1", [(0.0, (0, 0, 0)), (0.22, (-14, 16, 0)), (0.40, (-34, -22, 0)), (0.75, (0, 0, 0))])

    hurt = m.add_animation("hurt", 0.45, "once")
    hurt.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.12, (0, -1.0, 2.2)), (0.45, (0, 0, 0))])
    hurt.add_rot("torso", [(0.0, (0, 0, 0)), (0.12, (26, -12, 8)), (0.45, (0, 0, 0))])
    hurt.add_rot("head", [(0.0, (0, 0, 0)), (0.12, (22, 12, -10)), (0.45, (0, 0, 0))])
    hurt.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.12, (35, 0, 40)), (0.45, (0, 0, 0))])
    hurt.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.12, (35, 0, -40)), (0.45, (0, 0, 0))])

    death = m.add_animation("death", 1.1, "hold")
    death.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.35, (0, -3.5, 1.0)), (0.80, (0, -7.8, -3.0)), (1.1, (0, -8.0, -3.5))])
    death.add_rot("pelvis", [(0.0, (0, 0, 0)), (0.35, (-22, 0, 12)), (0.80, (-82, 0, 24)), (1.1, (-86, 0, 26))])
    death.add_rot("torso", [(0.0, (0, 0, 0)), (0.35, (-16, 0, 0)), (1.1, (-8, 0, 0))])
    death.add_rot("head", [(0.0, (0, 0, 0)), (0.80, (18, 22, 0)), (1.1, (22, 26, 0))])
    death.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.80, (32, 0, 56)), (1.1, (36, 0, 62))])
    death.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.80, (24, 0, -52)), (1.1, (28, 0, -58))])
    death.add_rot("right_leg", [(0.0, (0, 0, 0)), (0.80, (-22, 0, 18)), (1.1, (-26, 0, 20))])
    death.add_rot("left_leg", [(0.0, (0, 0, 0)), (0.80, (-14, 0, -14)), (1.1, (-18, 0, -16))])

    return m


def build_mob_quadruped_beast() -> MCModel:
    """
    Archetype 2: mob_quadruped_beast (length ~33u, height ~22u, grounded Y=0).
    Supports Corrupted Wolf, Demon Wolf, Twilight Alpha Wolf.
    Optional feature bones: feat_beast_horns, feat_alpha_crest.
    """
    m = MCModel("mob_quadruped_beast", uv_w=128, uv_h=128, tex_scale=2)
    root = m.root

    body = root.add_bone("body", origin=(0, 12.0, 0.0), color_idx=0)
    # Deep predatory chest (front) tapering cleanly into muscular waist & haunch (back)
    body.add_cube("chest_thorax", (-5.0, 9.0, -9.0), (5.0, 17.0, 0.0), material="armor_primary", style={"seams": 2, "fur_flow": True}, color_idx=0)
    body.add_cube("belly_flank", (-3.5, 10.0, 0.0), (3.5, 16.0, 8.0), material="armor_under", style={"fur_flow": True}, color_idx=1)
    body.add_cube("haunch_rump", (-4.5, 10.0, 6.0), (4.5, 16.0, 11.0), material="armor_primary", color_idx=0)
    # Sculpted layered shoulder ruff / wolf mane collar
    body.add_cube("mane_upper", (-5.5, 14.0, -10.0), (5.5, 19.0, -3.0), material="cloth_cape", style={"fur_flow": True}, rot=(-12, 0, 0), pivot=(0, 16.5, -6.5), color_idx=5)
    body.add_cube("mane_chest", (-4.5, 8.0, -10.5), (4.5, 14.0, -7.5), material="cloth_cape", style={"fur_flow": True}, rot=(14, 0, 0), pivot=(0, 11.5, -9.0), color_idx=5)
    # Standard swept dorsal fur/bone spine tufts along back
    for idx_s, (sz, sh) in enumerate(((-6.0, 3), (-1.5, 3), (3.0, 2))):
        body.add_cube(f"dorsal_tuft_{idx_s}", (-1.0, 16.0, sz), (1.0, 16.0 + sh, sz + 3.0), material="fang_horn", style={"emissive_tip": True, "thin_protect": True}, rot=(-28, 0, 0), pivot=(0, 16.0, sz + 1.5), color_idx=4)

    # Optional Elite Alpha Crystal/Bone Crest & Sleek Swept Shoulder Fins (Twilight Alpha Wolf)
    alpha_crest = body.add_bone("feat_alpha_crest", origin=(0, 16.5, -3.0), color_idx=4)
    for idx_c, (cz, ch, tilt) in enumerate(((-7.0, 5, -26), (-2.0, 6, -32), (3.5, 5, -38))):
        alpha_crest.add_cube(f"alpha_spine_{idx_c}", (-0.5, 16.0, cz), (0.5, 16.0 + ch, cz + 2.0), material="core_emissive", style={"thin_protect": True}, rot=(tilt, 0, 0), pivot=(0, 16.0, cz + 1.0), color_idx=4)
    for sgn, sn in ((+1, "r"), (-1, "l")):
        sx0, sx1 = (4.8, 5.8) if sgn > 0 else (-5.8, -4.8)
        alpha_crest.add_cube(f"alpha_shoulder_{sn}", (sx0, 14.5, -8.0), (sx1, 19.5, -5.0), material="fang_horn", style={"emissive_tip": True, "thin_protect": True}, rot=(-24, 0, -28 * sgn), pivot=(5.2 * sgn, 15.5, -6.5), color_idx=4)

    # Muscular Neck + Angular Wolf Head (Eyes sit ABOVE tapered snout for unmistakable predatory glare!)
    neck = body.add_bone("neck", origin=(0, 14.0, -8.5), rotation=(-22, 0, 0), color_idx=0)
    neck.add_cube("neck_core", (-3.5, 12.0, -13.0), (3.5, 18.0, -8.0), material="armor_primary", style={"fur_flow": True}, color_idx=0)
    neck.add_cube("neck_collar", (-4.0, 13.0, -12.0), (4.0, 17.0, -10.0), material="trim_accent", color_idx=2)

    head = neck.add_bone("head", origin=(0, 16.5, -12.0), rotation=(22, 0, 0), color_idx=3)
    head.add_cube("skull_cranium", (-4.0, 14.5, -17.5), (4.0, 20.5, -11.5), material="face_eyes", style={"wolf_eyes": True}, color_idx=3)
    head.add_cube("brow_crest", (-4.5, 19.6, -18.0), (4.5, 21.6, -14.0), material="armor_primary", rot=(-8, 0, 0), pivot=(0, 20.5, -16.0), color_idx=0)
    head.add_cube("cheek_ruff_r", (3.5, 14.5, -15.5), (5.5, 18.5, -11.5), material="cloth_cape", rot=(0, -16, -12), pivot=(4.0, 16.5, -13.5), color_idx=5)
    head.add_cube("cheek_ruff_l", (-5.5, 14.5, -15.5), (-3.5, 18.5, -11.5), material="cloth_cape", rot=(0, 16, 12), pivot=(-4.0, 16.5, -13.5), color_idx=5)
    # Sleek lower tapered wolf muzzle (y = 15.2..17.2 so glowing eyes at y = 18.0..19.5 shine unobstructed!)
    head.add_cube("snout_upper", (-2.0, 15.2, -22.5), (2.0, 17.2, -17.5), material="armor_primary", color_idx=0)
    head.add_cube("nose_tip", (-1.0, 16.0, -23.2), (1.0, 17.0, -22.2), material="armor_under", color_idx=1)
    head.add_cube("upper_fang_r", (0.8, 13.8, -21.8), (1.8, 15.8, -20.8), material="fang_horn", style={"thin_protect": True}, color_idx=3)
    head.add_cube("upper_fang_l", (-1.8, 13.8, -21.8), (-0.8, 15.8, -20.8), material="fang_horn", style={"thin_protect": True}, color_idx=3)

    # Articulated Hinged Lower Jaw + Lower Fangs
    jaw = head.add_bone("jaw", origin=(0, 14.8, -17.0), rotation=(6, 0, 0), color_idx=1)
    jaw.add_cube("lower_jaw", (-1.5, 13.4, -22.0), (1.5, 14.4, -17.0), material="armor_under", color_idx=1)
    jaw.add_cube("lower_fang_r", (0.5, 14.2, -21.3), (1.5, 15.2, -20.3), material="fang_horn", style={"thin_protect": True}, color_idx=3)
    jaw.add_cube("lower_fang_l", (-1.5, 14.2, -21.3), (-0.5, 15.2, -20.3), material="fang_horn", style={"thin_protect": True}, color_idx=3)

    # Tall Swept-Back Wolf Ears (cleanly angled outward & backward!)
    ear_r = head.add_bone("ear_right", origin=(3.0, 20.2, -13.5), rotation=(-14, -14, -16), color_idx=3)
    ear_r.add_cube("wolf_ear_r", (2.0, 20.2, -14.5), (4.0, 24.2, -12.5), material="armor_primary", style={"thin_protect": True}, color_idx=0)
    ear_l = head.add_bone("ear_left", origin=(-3.0, 20.2, -13.5), rotation=(-14, 14, 16), color_idx=3)
    ear_l.add_cube("wolf_ear_l", (-4.0, 20.2, -14.5), (-2.0, 24.2, -12.5), material="armor_primary", style={"thin_protect": True}, color_idx=0)

    # Optional Beast Horns (Demon Wolf & Twilight Alpha Wolf)
    b_horns = head.add_bone("feat_beast_horns", origin=(0, 20.2, -14.0), color_idx=4)
    for sgn, sn in ((+1, "r"), (-1, "l")):
        bx0, bx1 = (2.5, 4.5) if sgn > 0 else (-4.5, -2.5)
        b_horns.add_cube(f"bhorn_{sn}1", (bx0, 19.5, -15.0), (bx1, 23.5, -13.0), material="fang_horn", style={"emissive_tip": True}, rot=(36, -12 * sgn, -26 * sgn), pivot=(3.5 * sgn, 20.0, -14.0), color_idx=4)
        tx0, tx1 = (4.0, 5.0) if sgn > 0 else (-5.0, -4.0)
        b_horns.add_cube(f"bhorn_{sn}2", (tx0, 22.0, -12.0), (tx1, 26.0, -11.0), material="core_emissive", style={"thin_protect": True}, rot=(48, 0, -16 * sgn), pivot=(4.5 * sgn, 22.5, -11.5), color_idx=4)

    # 4 Articulated 2-Segment Predator Legs (Paws grounded flat at Y = 0.0!)
    for side, sgn in (("right", +1), ("left", -1)):
        fx = 4.2 * sgn
        f_leg = body.add_bone(f"front_{side}_leg", origin=(fx, 11.5, -6.5), rotation=(-6, 0, 3 * sgn), color_idx=0)
        fx0, fx1 = (2.7, 5.7) if sgn > 0 else (-5.7, -2.7)
        f_leg.add_cube(f"fl_upper_{side}", (fx0, 5.5, -8.0), (fx1, 12.5, -5.0), material="armor_primary", color_idx=0)
        f_shin = f_leg.add_bone(f"front_{side}_shin", origin=(fx, 5.5, -6.5), rotation=(6, 0, -3 * sgn), color_idx=1)
        f_shin.add_cube(f"fl_lower_{side}", (fx0 + 0.5, 1.5, -7.5), (fx1 - 0.5, 6.5, -5.5), material="armor_under", color_idx=1)
        f_shin.add_cube(f"fl_paw_{side}", (fx0, 0.0, -9.5), (fx1, 2.0, -5.5), material="armor_primary", color_idx=0)
        f_shin.add_cube(f"fl_claw_{side}", (fx0 + 0.5, 0.0, -10.5), (fx1 - 0.5, 1.0, -9.5), material="fang_horn", style={"thin_protect": True}, color_idx=3)

        # Digitigrade muscular rear leg (thigh angled forward, hock sweeps cleanly back -> paw at Y=0!)
        bx = 4.2 * sgn
        b_leg = body.add_bone(f"back_{side}_leg", origin=(bx, 12.0, 8.0), rotation=(14, 0, 3 * sgn), color_idx=0)
        b_leg.add_cube(f"bl_thigh_{side}", (fx0, 5.5, 6.0), (fx1, 13.5, 10.0), material="armor_primary", color_idx=0)
        b_shin = b_leg.add_bone(f"back_{side}_shin", origin=(bx, 5.5, 8.0), rotation=(-14, 0, -3 * sgn), color_idx=1)
        b_shin.add_cube(f"bl_hock_{side}", (fx0 + 0.5, 1.5, 7.5), (fx1 - 0.5, 6.5, 9.5), material="armor_under", color_idx=1)
        b_shin.add_cube(f"bl_paw_{side}", (fx0, 0.0, 5.5), (fx1, 2.0, 9.5), material="armor_primary", color_idx=0)
        b_shin.add_cube(f"bl_claw_{side}", (fx0 + 0.5, 0.0, 4.5), (fx1 - 0.5, 1.0, 5.5), material="fang_horn", style={"thin_protect": True}, color_idx=3)

    # 3-Segment Sweeping Predatory Long Tail
    t1 = body.add_bone("tail_1", origin=(0, 14.0, 10.8), rotation=(18, 0, 0), color_idx=5)
    t1.add_cube("tail_seg1", (-2.0, 12.5, 10.5), (2.0, 15.5, 16.5), material="cloth_cape", style={"fur_flow": True}, color_idx=5)
    t2 = t1.add_bone("tail_2", origin=(0, 14.0, 16.2), rotation=(-14, 0, 0), color_idx=5)
    t2.add_cube("tail_seg2", (-2.0, 12.5, 16.0), (2.0, 15.5, 22.0), material="armor_primary", style={"fur_flow": True}, color_idx=0)
    t3 = t2.add_bone("tail_3", origin=(0, 14.0, 21.8), rotation=(-18, 0, 0), color_idx=4)
    t3.add_cube("tail_seg3", (-1.5, 13.0, 21.5), (1.5, 15.0, 27.5), material="fang_horn", style={"emissive_tip": True, "thin_protect": True}, color_idx=4)

    # --- 5 Smooth Animations for mob_quadruped_beast ---
    idle = m.add_animation("idle", 2.2, "loop")
    idle.add_pos("body", [(0.0, (0, 0, 0)), (1.1, (0, -0.5, 0)), (2.2, (0, 0, 0))])
    idle.add_rot("neck", [(0.0, (0, 0, 0)), (1.1, (-4, 0, 0)), (2.2, (0, 0, 0))])
    idle.add_rot("head", [(0.0, (0, 0, 0)), (0.7, (3, 5, 0)), (1.5, (2, -5, 0)), (2.2, (0, 0, 0))])
    idle.add_rot("jaw", [(0.0, (0, 0, 0)), (1.1, (-8, 0, 0)), (2.2, (0, 0, 0))])
    idle.add_rot("tail_1", [(0.0, (0, -10, 0)), (1.1, (4, 10, 0)), (2.2, (0, -10, 0))])
    idle.add_rot("tail_2", [(0.0, (0, -12, 0)), (0.6, (0, 0, 0)), (1.1, (0, 12, 0)), (1.7, (0, 0, 0)), (2.2, (0, -12, 0))])
    idle.add_rot("tail_3", [(0.0, (0, -14, 0)), (1.1, (0, 14, 0)), (2.2, (0, -14, 0))])

    walk = m.add_animation("walk", 0.72, "loop")
    walk.add_pos("body", [(0.0, (0, 0.8, 0)), (0.18, (0, -0.6, 0)), (0.36, (0, 0.8, 0)), (0.54, (0, -0.6, 0)), (0.72, (0, 0.8, 0))])
    walk.add_rot("body", [(0.0, (-4, 0, 0)), (0.36, (4, 0, 0)), (0.72, (-4, 0, 0))])
    walk.add_rot("front_right_leg", [(0.0, (32, 0, 0)), (0.36, (-28, 0, 0)), (0.72, (32, 0, 0))])
    walk.add_rot("front_right_shin", [(0.0, (-12, 0, 0)), (0.18, (-34, 0, 0)), (0.36, (-6, 0, 0)), (0.72, (-12, 0, 0))])
    walk.add_rot("back_left_leg", [(0.0, (28, 0, 0)), (0.36, (-30, 0, 0)), (0.72, (28, 0, 0))])
    walk.add_rot("front_left_leg", [(0.0, (-28, 0, 0)), (0.36, (32, 0, 0)), (0.72, (-28, 0, 0))])
    walk.add_rot("front_left_shin", [(0.0, (-6, 0, 0)), (0.36, (-12, 0, 0)), (0.54, (-34, 0, 0)), (0.72, (-6, 0, 0))])
    walk.add_rot("back_right_leg", [(0.0, (-30, 0, 0)), (0.36, (28, 0, 0)), (0.72, (-30, 0, 0))])
    walk.add_rot("neck", [(0.0, (-8, 0, 0)), (0.36, (-2, 0, 0)), (0.72, (-8, 0, 0))])
    walk.add_rot("tail_1", [(0.0, (-12, 6, 0)), (0.36, (-6, -6, 0)), (0.72, (-12, 6, 0))])

    atk = m.add_animation("attack", 0.85, "once")
    atk.add_pos("body", [(0.0, (0, 0, 0)), (0.24, (0, -2.2, 3.0)), (0.44, (0, 2.5, -5.0)), (0.64, (0, -0.5, -2.0)), (0.85, (0, 0, 0))])
    atk.add_rot("body", [(0.0, (0, 0, 0)), (0.24, (14, 0, 0)), (0.44, (-16, 0, 0)), (0.85, (0, 0, 0))])
    atk.add_rot("neck", [(0.0, (0, 0, 0)), (0.24, (16, 0, 0)), (0.44, (-26, 0, 0)), (0.85, (0, 0, 0))])
    atk.add_rot("head", [(0.0, (0, 0, 0)), (0.24, (-12, 0, 0)), (0.44, (14, 0, 0)), (0.85, (0, 0, 0))])
    atk.add_rot("jaw", [(0.0, (0, 0, 0)), (0.26, (-36, 0, 0)), (0.44, (4, 0, 0)), (0.62, (-12, 0, 0)), (0.85, (0, 0, 0))])
    atk.add_rot("front_right_leg", [(0.0, (0, 0, 0)), (0.24, (36, 0, 0)), (0.44, (64, 0, 12)), (0.85, (0, 0, 0))])
    atk.add_rot("front_left_leg", [(0.0, (0, 0, 0)), (0.24, (32, 0, 0)), (0.44, (54, 0, -12)), (0.85, (0, 0, 0))])
    atk.add_rot("tail_1", [(0.0, (0, 0, 0)), (0.24, (22, 0, 0)), (0.44, (-22, 0, 0)), (0.85, (0, 0, 0))])

    hurt = m.add_animation("hurt", 0.45, "once")
    hurt.add_pos("body", [(0.0, (0, 0, 0)), (0.12, (0, -1.2, 2.5)), (0.45, (0, 0, 0))])
    hurt.add_rot("neck", [(0.0, (0, 0, 0)), (0.12, (24, 10, 0)), (0.45, (0, 0, 0))])
    hurt.add_rot("jaw", [(0.0, (0, 0, 0)), (0.12, (-26, 0, 0)), (0.45, (0, 0, 0))])
    hurt.add_rot("ear_right", [(0.0, (0, 0, 0)), (0.12, (-28, 0, 16)), (0.45, (0, 0, 0))])
    hurt.add_rot("ear_left", [(0.0, (0, 0, 0)), (0.12, (-28, 0, -16)), (0.45, (0, 0, 0))])

    death = m.add_animation("death", 1.15, "hold")
    death.add_pos("body", [(0.0, (0, 0, 0)), (0.35, (0, -3.5, 0.5)), (0.82, (0, -7.8, 0.0)), (1.15, (0, -8.0, 0.0))])
    death.add_rot("body", [(0.0, (0, 0, 0)), (0.35, (-8, 0, 22)), (0.82, (-6, 0, 86)), (1.15, (-6, 0, 90))])
    death.add_rot("neck", [(0.0, (0, 0, 0)), (0.82, (16, -12, 0)), (1.15, (18, -14, 0))])
    death.add_rot("jaw", [(0.0, (0, 0, 0)), (0.82, (-18, 0, 0)), (1.15, (-22, 0, 0))])
    death.add_rot("front_right_leg", [(0.0, (0, 0, 0)), (0.82, (28, 0, 14)), (1.15, (32, 0, 16))])
    death.add_rot("back_right_leg", [(0.0, (0, 0, 0)), (0.82, (-26, 0, 12)), (1.15, (-30, 0, 14))])
    death.add_rot("tail_1", [(0.0, (0, 0, 0)), (0.82, (-24, 18, 0)), (1.15, (-28, 22, 0))])

    return m


def build_mob_humanoid_fighter() -> MCModel:
    """
    Archetype 3: mob_humanoid_fighter (height ~36u / 2.25 blocks, Cataclysm V-taper armor!).
    Supports ALL 12 Western/Eastern/Hybrid humanoid mobs & elites!
    Optional feature bones:
      Head: feat_helm_crest, feat_daoist_crown, feat_talisman_seal
      Mainhand: weapon_greatsword, weapon_jian, weapon_staff_bow
      Offhand: offhand_shield, offhand_focus
    """
    m = MCModel("mob_humanoid_fighter", uv_w=128, uv_h=128, tex_scale=2)
    root = m.root

    # 1. Pelvis, War-Tabard, Tassets & Long Armored Legs (y = 0..18u, Grounded Y=0!)
    pelvis = root.add_bone("pelvis", origin=(0, 17.0, 0.0), color_idx=1)
    pelvis.add_cube("pelvis_core", (-4.0, 15.5, -2.5), (4.0, 18.5, 2.5), material="armor_under", color_idx=1)
    pelvis.add_cube("waist_belt", (-4.5, 16.5, -3.0), (4.5, 18.5, 3.0), material="trim_accent", style={"thin_protect": True}, color_idx=2)
    pelvis.add_cube("belt_clasp", (-1.0, 16.0, -3.6), (1.0, 19.0, -2.6), material="trim_accent", color_idx=2)

    tab = pelvis.add_bone("front_tabard", origin=(0, 16.5, -3.2), rotation=(8, 0, 0), color_idx=5)
    tab.add_cube("tabard_cloth", (-2.0, 7.5, -3.7), (2.0, 16.5, -2.7), material="cloth_cape", style={"heraldry": True, "tattered": True, "double_sided": True, "thin_protect": True}, color_idx=5)

    for side, sgn in (("right", +1), ("left", -1)):
        tas = pelvis.add_bone(f"{side}_tasset", origin=(4.4 * sgn, 17.0, 0.0), rotation=(0, -6 * sgn, -16 * sgn), color_idx=0)
        tx0, tx1 = (4.2, 5.2) if sgn > 0 else (-5.2, -4.2)
        tas.add_cube(f"{side}_tasset_plate", (tx0, 11.0, -2.5), (tx1, 17.0, 2.5), material="armor_primary", style={"trim_lip": "bot", "side_tag": side}, color_idx=0)

        hx = 2.6 * sgn
        leg = pelvis.add_bone(f"{side}_leg", origin=(hx, 16.5, 0.0), rotation=(0, -6 * sgn, 4 * sgn), color_idx=1)
        lx0, lx1 = (1.1, 4.1) if sgn > 0 else (-4.1, -1.1)
        leg.add_cube(f"{side}_thigh", (lx0, 8.5, -2.0), (lx1, 16.5, 2.0), material="armor_under", style={"side_tag": side}, color_idx=1)
        leg.add_cube(f"{side}_cuisse", (lx0, 10.0, -2.6), (lx1, 15.0, -1.6), material="armor_primary", style={"side_tag": side}, color_idx=0)

        shin = leg.add_bone(f"{side}_shin", origin=(hx, 8.5, 0.0), rotation=(0, 0, -4 * sgn), color_idx=0)
        shin.add_cube(f"{side}_knee", (lx0, 7.5, -3.2), (lx1, 10.5, -1.2), material="trim_accent", style={"side_tag": side}, rot=(-14, 0, 0), pivot=(hx, 9.0, -2.2), color_idx=2)
        gx0, gx1 = (0.6, 4.6) if sgn > 0 else (-4.6, -0.6)
        shin.add_cube(f"{side}_greave", (gx0, 1.5, -2.0), (gx1, 8.5, 2.0), material="armor_primary", style={"seams": 2, "side_tag": side}, color_idx=0)
        shin.add_cube(f"{side}_boot", (gx0, 0.0, -3.5), (gx1, 2.0, 2.5), material="armor_primary", style={"trim_lip": "top", "side_tag": side}, color_idx=0)

    # 2. V-Taper Armored Torso + 3-Seg Billowing Cape + Layered Pauldrons
    torso = pelvis.add_bone("torso", origin=(0, 18.0, 0.0), color_idx=0)
    torso.add_cube("waist_core", (-4.0, 18.0, -2.5), (4.0, 22.0, 2.5), material="armor_under", style={"seams": 2}, color_idx=1)
    torso.add_cube("chest_core", (-5.5, 22.0, -3.0), (5.5, 29.0, 3.0), material="armor_primary", style={"seams": 1}, color_idx=0)
    # 3D V-Beveled Breastplates framing recessed central Core/Rune Seal!
    torso.add_cube("chest_core_seal", (-1.5, 23.0, -4.2), (1.5, 27.0, -3.2), material="core_emissive", color_idx=4)
    torso.add_cube("pectoral_r", (0.8, 22.2, -4.5), (5.8, 28.2, -2.5), material="armor_primary", style={"trim_lip": "top", "side_tag": "right"}, rot=(-6, -18, -5), pivot=(0.8, 25.2, -3.5), color_idx=0)
    torso.add_cube("pectoral_l", (-5.8, 22.2, -4.5), (-0.8, 28.2, -2.5), material="armor_primary", style={"trim_lip": "top", "side_tag": "left"}, rot=(-6, 18, 5), pivot=(-0.8, 25.2, -3.5), color_idx=0)
    torso.add_cube("gorget_collar", (-4.0, 28.5, -3.4), (4.0, 30.5, 3.6), material="trim_accent", style={"thin_protect": True}, rot=(8, 0, 0), pivot=(0, 29.0, 0.0), color_idx=2)
    torso.add_cube("dorsal_keel", (-1.5, 20.5, 2.8), (1.5, 28.5, 3.8), material="trim_accent", color_idx=2)

    # 2-Tier Slanted Layered Pauldrons (creates bold 18u V-taper shoulder span!)
    for side, sgn in (("right", +1), ("left", -1)):
        pa = torso.add_bone(f"{side}_pauldron", origin=(5.5 * sgn, 28.5, 0.0), rotation=(0, 0, -18 * sgn), color_idx=0)
        px0, px1 = (4.8, 9.8) if sgn > 0 else (-9.8, -4.8)
        pa.add_cube(f"{side}_pauldron_top", (px0, 26.5, -3.5), (px1, 29.5, 3.5), material="armor_primary", style={"trim_lip": "top", "side_tag": side}, color_idx=0)
        lx0, lx1 = (5.8, 9.8) if sgn > 0 else (-9.8, -5.8)
        pa.add_cube(f"{side}_pauldron_low", (lx0, 24.0, -3.0), (lx1, 27.0, 3.0), material="trim_accent", style={"side_tag": side}, rot=(0, 0, -12 * sgn), pivot=(6.5 * sgn, 26.8, 0.0), color_idx=2)

    # 3-Segment Angled Flowing Cloak / Robe Mantle (Clear of legs!)
    c1 = torso.add_bone("cape_1", origin=(0, 28.5, 3.4), rotation=(-12, 0, 0), color_idx=5)
    c1.add_cube("cape_seg1", (-4.5, 21.5, 3.2), (4.5, 28.5, 4.2), material="cloth_cape", style={"heraldry": True, "double_sided": True, "thin_protect": True}, color_idx=5)
    c2 = c1.add_bone("cape_2", origin=(0, 21.5, 3.4), rotation=(-6, 0, 0), color_idx=5)
    c2.add_cube("cape_seg2", (-5.5, 13.5, 3.2), (5.5, 21.5, 4.2), material="cloth_cape", style={"double_sided": True, "thin_protect": True}, color_idx=5)
    c3 = c2.add_bone("cape_3", origin=(0, 13.5, 3.4), rotation=(-5, 0, 0), color_idx=5)
    c3.add_cube("cape_seg3", (-6.0, 5.5, 3.2), (6.0, 13.5, 4.2), material="cloth_cape", style={"tattered": True, "double_sided": True, "thin_protect": True}, color_idx=5)

    # 3. Sculpted Heroic Head (Sleek 6x6x6 proportion!) + 3 Toggleable Cultural Headgears
    head = torso.add_bone("head", origin=(0, 29.5, 0.0), color_idx=3)
    head.add_cube("neck_guard", (-2.0, 28.5, -2.0), (2.0, 30.5, 2.0), material="armor_under", color_idx=1)
    head.add_cube("head_core", (-3.0, 30.0, -3.0), (3.0, 36.0, 3.0), material="face_eyes", color_idx=3)

    # Optional Headgear A: Western Gothic V-Beveled Armet Visor + Crown Crest + Twin Swept Horns
    h_west = head.add_bone("feat_helm_crest", origin=(0, 33.0, 0.0), color_idx=0)
    h_west.add_cube("helm_brow", (-3.5, 34.5, -4.0), (3.5, 36.5, -1.0), material="armor_primary", style={"trim_lip": "top"}, rot=(-12, 0, 0), pivot=(0, 35.5, -2.8), color_idx=0)
    # True V-angled pointed Armet cheek plates meeting at crisp central keel!
    h_west.add_cube("helm_beak_r", (0.0, 30.2, -4.3), (3.0, 33.2, -3.3), material="armor_primary", style={"side_tag": "right", "thin_protect": True}, rot=(8, -28, 0), pivot=(0.0, 31.7, -4.3), color_idx=0)
    h_west.add_cube("helm_beak_l", (-3.0, 30.2, -4.3), (0.0, 33.2, -3.3), material="armor_primary", style={"side_tag": "left", "thin_protect": True}, rot=(8, 28, 0), pivot=(0.0, 31.7, -4.3), color_idx=0)
    h_west.add_cube("helm_ridge", (-0.5, 35.5, -3.0), (0.5, 38.5, 3.0), material="trim_accent", style={"thin_protect": True}, color_idx=2)
    for sgn, sn in ((+1, "r"), (-1, "l")):
        hx0, hx1 = (2.6, 3.6) if sgn > 0 else (-3.6, -2.6)
        h_west.add_cube(f"helm_horn_{sn}", (hx0, 34.5, -1.0), (hx1, 40.5, 0.0), material="fang_horn", style={"emissive_tip": True, "thin_protect": True, "side_tag": "right" if sgn > 0 else "left"}, rot=(24, 0, -28 * sgn), pivot=(3.1 * sgn, 35.0, -0.5), color_idx=4)

    # Optional Headgear B: Eastern Tiered Lotus-Jade Topknot Crown + Swept Wing Pins + Twin Silk Ribbons
    h_east = head.add_bone("feat_daoist_crown", origin=(0, 35.5, 0.0), color_idx=2)
    h_east.add_cube("crown_base", (-3.5, 35.2, -3.5), (3.5, 36.2, 3.5), material="trim_accent", style={"thin_protect": True}, color_idx=2)
    h_east.add_cube("crown_topknot", (-1.5, 36.0, -1.5), (1.5, 39.0, 1.5), material="armor_primary", style={"trim_lip": "top"}, color_idx=0)
    h_east.add_cube("crown_finial", (-0.5, 38.8, -0.5), (0.5, 40.8, 0.5), material="core_emissive", style={"thin_protect": True}, color_idx=4)
    h_east.add_cube("crown_pin", (-5.0, 37.2, -0.5), (5.0, 38.2, 0.5), material="trim_accent", style={"thin_protect": True}, color_idx=2)
    h_east.add_cube("crown_ribbon_r", (2.2, 29.0, 2.2), (3.2, 36.0, 3.2), material="cloth_cape", style={"double_sided": True, "thin_protect": True}, rot=(-18, 0, -14), pivot=(2.7, 35.5, 2.7), color_idx=5)
    h_east.add_cube("crown_ribbon_l", (-3.2, 29.0, 2.2), (-2.2, 36.0, 3.2), material="cloth_cape", style={"double_sided": True, "thin_protect": True}, rot=(-18, 0, 14), pivot=(-2.7, 35.5, 2.7), color_idx=5)

    # Optional Headgear C: Taoist Puppet Forehead Talisman Strip + Back Bronze Array Halo
    h_seal = head.add_bone("feat_talisman_seal", origin=(0, 35.5, -3.4), color_idx=4)
    h_seal.add_cube("seal_hat_band", (-3.5, 35.0, -3.5), (3.5, 37.0, 3.5), material="trim_accent", color_idx=2)
    h_seal.add_cube("forehead_talisman", (-1.0, 29.5, -4.4), (1.0, 35.5, -3.4), material="talisman_paper", style={"double_sided": True, "thin_protect": True}, rot=(8, 0, 0), pivot=(0, 35.5, -3.9), color_idx=4)
    h_seal.add_cube("puppet_halo_top", (-4.0, 37.5, 3.8), (4.0, 38.5, 4.8), material="trim_accent", style={"thin_protect": True}, color_idx=2)
    h_seal.add_cube("puppet_halo_r", (3.5, 31.5, 3.8), (4.5, 38.5, 4.8), material="trim_accent", style={"thin_protect": True}, color_idx=2)
    h_seal.add_cube("puppet_halo_l", (-4.5, 31.5, 3.8), (-3.5, 38.5, 4.8), material="trim_accent", style={"thin_protect": True}, color_idx=2)

    # 4. Articulated 2-Segment Arms + Toggleable Seamless Mainhand & Offhand Weapons
    r_arm = torso.add_bone("right_arm", origin=(6.5, 27.5, 0.0), rotation=(-8, 0, 10), color_idx=0)
    r_arm.add_cube("r_bicep", (5.0, 21.5, -1.5), (8.0, 27.5, 1.5), material="armor_under", style={"side_tag": "right"}, color_idx=1)
    r_fore = r_arm.add_bone("right_forearm", origin=(6.5, 21.5, 0.0), rotation=(24, 0, -4), color_idx=0)
    r_fore.add_cube("r_vambrace", (5.0, 15.0, -2.0), (8.0, 22.0, 2.0), material="armor_primary", inflate=0.2, style={"trim_lip": "bot", "side_tag": "right"}, color_idx=0)

    w_main = r_fore.add_bone("weapon_main", origin=(6.5, 16.0, -1.0), rotation=(-12, -10, 0), color_idx=2)
    # Mainhand A: Western Heavy Seamless Runic Greatsword
    w_gs = w_main.add_bone("weapon_greatsword", origin=(6.5, 16.0, -1.0), color_idx=2)
    w_gs.add_cube("gs_hilt", (6.0, 15.0, -4.0), (7.0, 17.0, 3.0), material="armor_under", color_idx=1)
    w_gs.add_cube("gs_pommel", (5.5, 14.5, 3.0), (7.5, 17.5, 5.0), material="trim_accent", color_idx=2)
    w_gs.add_cube("gs_guard", (5.5, 13.0, -5.5), (7.5, 19.0, -3.5), material="trim_accent", color_idx=2)
    w_gs.add_cube("gs_blade_1", (6.0, 14.5, -19.5), (7.0, 17.5, -5.5), material="weapon_blade", style={"thin_protect": True, "blade_continuous": True}, color_idx=2)
    w_gs.add_cube("gs_blade_tip", (6.0, 15.0, -24.5), (7.0, 17.0, -19.5), material="weapon_blade", style={"thin_protect": True, "blade_continuous": True}, color_idx=4)

    # Mainhand B: Eastern Slender Seamless Qingfeng Spirit Jian
    w_jn = w_main.add_bone("weapon_jian", origin=(6.5, 16.0, -1.0), color_idx=2)
    w_jn.add_cube("jn_hilt", (6.0, 15.5, -3.5), (7.0, 16.5, 2.5), material="armor_under", color_idx=1)
    w_jn.add_cube("jn_tassel", (6.0, 12.5, 2.5), (7.0, 16.5, 3.5), material="cloth_cape", style={"double_sided": True, "thin_protect": True}, rot=(-14, 0, 0), pivot=(6.5, 16.0, 3.0), color_idx=5)
    w_jn.add_cube("jn_guard", (5.5, 14.0, -4.5), (7.5, 18.0, -3.5), material="trim_accent", color_idx=2)
    w_jn.add_cube("jn_blade_1", (6.0, 15.0, -18.5), (7.0, 17.0, -4.5), material="weapon_blade", style={"thin_protect": True, "blade_continuous": True}, color_idx=2)
    w_jn.add_cube("jn_blade_tip", (6.0, 15.5, -24.5), (7.0, 16.5, -18.5), material="weapon_blade", style={"thin_protect": True, "blade_continuous": True}, color_idx=4)

    # Mainhand C: Forward-Angled Curved Ranger Bow / Talisman Ritual Staff
    w_sb = w_main.add_bone("weapon_staff_bow", origin=(6.5, 16.0, -1.0), rotation=(-28, 0, 0), color_idx=2)
    w_sb.add_cube("sb_shaft", (6.0, 7.0, -3.5), (7.0, 25.0, -2.5), material="armor_under", style={"thin_protect": True}, color_idx=1)
    w_sb.add_cube("sb_limb_up", (6.0, 24.0, -4.0), (7.0, 31.0, -3.0), material="trim_accent", style={"thin_protect": True}, rot=(-26, 0, 0), pivot=(6.5, 24.5, -3.0), color_idx=2)
    w_sb.add_cube("sb_limb_dn", (6.0, 1.0, -4.0), (7.0, 8.0, -3.0), material="trim_accent", style={"thin_protect": True}, rot=(26, 0, 0), pivot=(6.5, 7.5, -3.0), color_idx=2)
    w_sb.add_cube("sb_crown_gem", (5.5, 28.5, -6.8), (7.5, 31.5, -4.8), material="core_emissive", color_idx=4)

    # Left Arm & Toggleable Offhands (Gothic Kite Shield / Floating Focus Ward)
    l_arm = torso.add_bone("left_arm", origin=(-6.5, 27.5, 0.0), rotation=(-6, 0, -10), color_idx=0)
    l_arm.add_cube("l_bicep", (-8.0, 21.5, -1.5), (-5.0, 27.5, 1.5), material="armor_under", style={"side_tag": "left"}, color_idx=1)
    l_fore = l_arm.add_bone("left_forearm", origin=(-6.5, 21.5, 0.0), rotation=(26, 0, 6), color_idx=0)
    l_fore.add_cube("l_vambrace", (-8.0, 15.0, -2.0), (-5.0, 22.0, 2.0), material="armor_primary", inflate=0.2, style={"trim_lip": "bot", "side_tag": "left"}, color_idx=0)

    w_off = l_fore.add_bone("weapon_off", origin=(-7.5, 16.5, -1.5), color_idx=2)
    # Offhand A: V-Angled Sculpted Gothic Kite Shield
    o_sh = w_off.add_bone("offhand_shield", origin=(-8.2, 16.5, -1.5), rotation=(0, -16, 0), color_idx=0)
    o_sh.add_cube("shield_main", (-9.4, 11.5, -6.5), (-8.4, 22.5, 3.5), material="shield_plate", style={"thin_protect": True}, color_idx=0)
    o_sh.add_cube("shield_tip", (-9.4, 7.5, -4.5), (-8.4, 11.5, 1.5), material="shield_plate", style={"thin_protect": True}, color_idx=0)
    o_sh.add_cube("shield_boss", (-10.0, 15.5, -3.0), (-9.0, 18.5, 0.0), material="trim_accent", color_idx=2)

    # Offhand B: Floating Reliquary / Bagua Array Focus + Dangling Talisman
    o_fc = w_off.add_bone("offhand_focus", origin=(-7.0, 16.0, -4.5), color_idx=4)
    o_fc.add_cube("focus_core", (-8.5, 14.5, -6.0), (-5.5, 17.5, -3.0), material="core_emissive", rot=(35, 45, 0), pivot=(-7.0, 16.0, -4.5), color_idx=4)
    o_fc.add_cube("focus_ring", (-9.0, 15.5, -6.5), (-5.0, 16.5, -2.5), material="trim_accent", style={"thin_protect": True}, rot=(24, 0, 18), pivot=(-7.0, 16.0, -4.5), color_idx=2)
    o_fc.add_cube("focus_talisman", (-7.5, 9.5, -5.0), (-6.5, 14.5, -4.0), material="talisman_paper", style={"double_sided": True, "thin_protect": True}, color_idx=4)

    # --- 5 Smooth Animations for mob_humanoid_fighter ---
    idle = m.add_animation("idle", 2.4, "loop")
    idle.add_pos("pelvis", [(0.0, (0, 0, 0)), (1.2, (0, -0.5, 0)), (2.4, (0, 0, 0))])
    idle.add_rot("torso", [(0.0, (0, 0, 0)), (1.2, (-2.5, 0, 0)), (2.4, (0, 0, 0))])
    idle.add_rot("head", [(0.0, (0, 0, 0)), (1.2, (2.5, 0, 0)), (2.4, (0, 0, 0))])
    idle.add_rot("right_arm", [(0.0, (0, 0, 0)), (1.2, (-4, 0, 3)), (2.4, (0, 0, 0))])
    idle.add_rot("left_arm", [(0.0, (0, 0, 0)), (1.2, (3, 0, -3)), (2.4, (0, 0, 0))])
    idle.add_rot("cape_1", [(0.0, (0, 0, 0)), (1.2, (-4, 0, 0)), (2.4, (0, 0, 0))])
    idle.add_rot("cape_2", [(0.0, (0, 0, 0)), (0.9, (-6, 0, 0)), (1.8, (2, 0, 0)), (2.4, (0, 0, 0))])
    idle.add_rot("cape_3", [(0.0, (0, 0, 0)), (1.1, (-8, 0, 0)), (2.0, (3, 0, 0)), (2.4, (0, 0, 0))])
    idle.add_rot("front_tabard", [(0.0, (0, 0, 0)), (1.2, (4, 0, 0)), (2.4, (0, 0, 0))])

    walk = m.add_animation("walk", 0.96, "loop")
    walk.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.24, (0, 1.1, 0)), (0.48, (0, -0.4, 0)), (0.72, (0, 1.1, 0)), (0.96, (0, 0, 0))])
    walk.add_rot("torso", [(0.0, (-6, 6, 0)), (0.48, (-6, -6, 0)), (0.96, (-6, 6, 0))])
    walk.add_rot("right_leg", [(0.0, (28, 0, 0)), (0.24, (-4, 0, 0)), (0.48, (-26, 0, 0)), (0.72, (10, 0, 0)), (0.96, (28, 0, 0))])
    walk.add_rot("right_shin", [(0.0, (-8, 0, 0)), (0.24, (-30, 0, 0)), (0.48, (-6, 0, 0)), (0.72, (-22, 0, 0)), (0.96, (-8, 0, 0))])
    walk.add_rot("left_leg", [(0.0, (-26, 0, 0)), (0.24, (10, 0, 0)), (0.48, (28, 0, 0)), (0.72, (-4, 0, 0)), (0.96, (-26, 0, 0))])
    walk.add_rot("left_shin", [(0.0, (-6, 0, 0)), (0.24, (-22, 0, 0)), (0.48, (-8, 0, 0)), (0.72, (-30, 0, 0)), (0.96, (-6, 0, 0))])
    walk.add_rot("right_arm", [(0.0, (-18, 0, 0)), (0.48, (20, 0, 0)), (0.96, (-18, 0, 0))])
    walk.add_rot("left_arm", [(0.0, (16, 0, 0)), (0.48, (-16, 0, 0)), (0.96, (16, 0, 0))])
    walk.add_rot("cape_1", [(0.0, (-16, 0, 0)), (0.48, (-22, 0, 0)), (0.96, (-16, 0, 0))])
    walk.add_rot("cape_2", [(0.0, (-10, 0, 0)), (0.48, (-16, 0, 0)), (0.96, (-10, 0, 0))])
    walk.add_rot("cape_3", [(0.0, (-8, 0, 0)), (0.48, (-14, 0, 0)), (0.96, (-8, 0, 0))])

    atk = m.add_animation("attack", 0.95, "once")
    atk.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.30, (0, -1.5, 1.5)), (0.50, (0, -2.5, -3.0)), (0.72, (0, -1.0, -1.0)), (0.95, (0, 0, 0))])
    atk.add_rot("torso", [(0.0, (0, 0, 0)), (0.30, (12, -38, -6)), (0.50, (-18, 42, 8)), (0.72, (-8, 22, 3)), (0.95, (0, 0, 0))])
    atk.add_rot("head", [(0.0, (0, 0, 0)), (0.30, (-4, 30, 0)), (0.50, (8, -32, 0)), (0.95, (0, 0, 0))])
    atk.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.30, (118, -28, 42)), (0.50, (56, 48, -22)), (0.72, (28, 24, -8)), (0.95, (0, 0, 0))])
    atk.add_rot("right_forearm", [(0.0, (0, 0, 0)), (0.30, (24, 0, 0)), (0.50, (-16, 0, 0)), (0.95, (0, 0, 0))])
    atk.add_rot("weapon_main", [(0.0, (0, 0, 0)), (0.30, (48, 12, 16)), (0.50, (-34, 18, -24)), (0.95, (0, 0, 0))])
    atk.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.30, (24, 20, -14)), (0.50, (-22, -18, -20)), (0.95, (0, 0, 0))])
    atk.add_rot("right_leg", [(0.0, (0, 0, 0)), (0.30, (-14, 0, 0)), (0.50, (26, 0, 0)), (0.95, (0, 0, 0))])
    atk.add_rot("right_shin", [(0.0, (0, 0, 0)), (0.50, (-26, 0, 0)), (0.95, (0, 0, 0))])
    atk.add_rot("cape_1", [(0.0, (0, 0, 0)), (0.30, (-16, 18, 0)), (0.50, (-28, -24, 0)), (0.95, (0, 0, 0))])

    hurt = m.add_animation("hurt", 0.45, "once")
    hurt.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.12, (0, -1.0, 2.0)), (0.45, (0, 0, 0))])
    hurt.add_rot("torso", [(0.0, (0, 0, 0)), (0.12, (20, -10, 6)), (0.45, (0, 0, 0))])
    hurt.add_rot("head", [(0.0, (0, 0, 0)), (0.12, (16, 10, -6)), (0.45, (0, 0, 0))])
    hurt.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.12, (22, 0, 28)), (0.45, (0, 0, 0))])
    hurt.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.12, (28, 12, -16)), (0.45, (0, 0, 0))])

    death = m.add_animation("death", 1.35, "hold")
    death.add_pos("pelvis", [(0.0, (0, 0, 0)), (0.45, (0, -6.5, 1.5)), (0.95, (0, -13.5, -5.5)), (1.35, (0, -14.2, -6.0))])
    death.add_rot("pelvis", [(0.0, (0, 0, 0)), (0.45, (-14, 0, 0)), (0.95, (-80, 0, 0)), (1.35, (-86, 0, 0))])
    death.add_rot("torso", [(0.0, (0, 0, 0)), (0.45, (-18, 0, 0)), (1.35, (-6, 0, 0))])
    death.add_rot("head", [(0.0, (0, 0, 0)), (0.95, (-18, 14, 0)), (1.35, (-22, 16, 0))])
    death.add_rot("right_arm", [(0.0, (0, 0, 0)), (0.95, (38, -22, 46)), (1.35, (42, -24, 52))])
    death.add_rot("left_arm", [(0.0, (0, 0, 0)), (0.95, (32, 20, -44)), (1.35, (36, 22, -48))])
    death.add_rot("cape_1", [(0.0, (0, 0, 0)), (0.95, (8, 0, 0)), (1.35, (10, 0, 0))])

    return m


def build_mob_floating_construct() -> MCModel:
    """
    Archetype 4: mob_floating_construct (hovering y = 6..36u / 2.25 blocks).
    Supports Arcane Golem Minor, Talisman Wisp, Rift Void Construct + 3 Prop fallbacks.
    Optional feature bones: feat_talisman_streamers, feat_arcane_cannons.
    """
    m = MCModel("mob_floating_construct", uv_w=128, uv_h=128, tex_scale=2)
    root = m.root

    chassis = root.add_bone("chassis", origin=(0, 21.0, 0.0), color_idx=0)

    # Rotating Multi-Faceted Octahedral Energy Core Crystal
    core = chassis.add_bone("core_crystal", origin=(0, 21.0, 0.0), color_idx=4)
    core.add_cube("core_diamond_a", (-3.0, 18.0, -3.0), (3.0, 24.0, 3.0), material="core_emissive", rot=(35, 45, 0), pivot=(0, 21.0, 0), color_idx=4)
    core.add_cube("core_diamond_b", (-2.0, 16.0, -2.0), (2.0, 26.0, 2.0), material="core_emissive", rot=(0, 45, 0), pivot=(0, 21.0, 0), color_idx=4)
    core.add_cube("core_collar", (-3.5, 20.0, -3.5), (3.5, 22.0, 3.5), material="trim_accent", rot=(0, 45, 0), pivot=(0, 21.0, 0), color_idx=2)

    # Sculpted Floating Upper Rune Crown / Visor Mantle (hovering cleanly above core)
    m_up = chassis.add_bone("mantle_upper", origin=(0, 27.5, 0.0), color_idx=0)
    m_up.add_cube("crown_visor", (-4.5, 26.5, -4.5), (4.5, 31.5, 4.5), material="face_eyes", style={"construct_visor": True}, color_idx=0)
    m_up.add_cube("crown_cap", (-3.5, 31.5, -3.5), (3.5, 34.5, 3.5), material="armor_primary", style={"trim_lip": "top"}, color_idx=0)
    m_up.add_cube("crown_spire", (-1.5, 34.0, -1.5), (1.5, 37.0, 1.5), material="trim_accent", style={"emissive_tip": True}, color_idx=2)
    m_up.add_cube("crown_fin_r", (4.0, 28.0, -1.5), (7.0, 33.0, 1.5), material="armor_primary", style={"trim_lip": "top"}, rot=(0, 0, -24), pivot=(4.5, 29.0, 0), color_idx=0)
    m_up.add_cube("crown_fin_l", (-7.0, 28.0, -1.5), (-4.0, 33.0, 1.5), material="armor_primary", style={"trim_lip": "top"}, rot=(0, 0, 24), pivot=(-4.5, 29.0, 0), color_idx=0)

    # Tapered Lower Floating Pendulum Keel
    m_dn = chassis.add_bone("mantle_lower", origin=(0, 14.0, 0.0), color_idx=0)
    m_dn.add_cube("keel_upper", (-3.5, 12.0, -3.5), (3.5, 15.0, 3.5), material="armor_primary", style={"trim_lip": "bot"}, color_idx=0)
    m_dn.add_cube("keel_mid", (-2.0, 8.5, -2.0), (2.0, 12.5, 2.0), material="armor_under", color_idx=1)
    m_dn.add_cube("keel_tip", (-1.0, 5.5, -1.0), (1.0, 8.5, 1.0), material="core_emissive", style={"thin_protect": True}, color_idx=4)

    # Inner Orbiting 4-Arc Rune Ring (sleek astrolabe arcs framing the crystal core!)
    r_in = chassis.add_bone("ring_inner", origin=(0, 21.0, 0.0), rotation=(22, 0, 16), color_idx=2)
    for idx_i, ang in enumerate((0, 90, 180, 270)):
        rad = math.radians(ang)
        rx = 7.0 * math.cos(rad)
        rz = 7.0 * math.sin(rad)
        r_in.add_cube(
            f"in_arc_{idx_i}", (rx - 0.5, 20.5, rz - 2.0), (rx + 0.5, 21.5, rz + 2.0),
            material="trim_accent", style={"rune_band": True, "thin_protect": True},
            rot=(0, -ang, 0), pivot=(rx, 21.0, rz), color_idx=2,
        )

    # Outer Orbiting 8-Segment Tilted Astrolabe / Bagua Halo Ring
    r_out = chassis.add_bone("ring_outer", origin=(0, 21.0, 0.0), rotation=(-18, 0, -14), color_idx=2)
    for idx_o in range(8):
        ang = idx_o * 45.0
        rad = math.radians(ang)
        rx = 10.2 * math.cos(rad)
        rz = 10.2 * math.sin(rad)
        r_out.add_cube(
            f"out_arc_{idx_o}", (rx - 0.5, 20.0, rz - 2.0), (rx + 0.5, 22.0, rz + 2.0),
            material="armor_primary" if idx_o % 2 == 0 else "trim_accent",
            style={"rune_band": True, "thin_protect": True},
            rot=(0, -ang, 0), pivot=(rx, 21.0, rz), color_idx=0 if idx_o % 2 == 0 else 2,
        )

    # Symmetrical Articulated Floating Rune Plates & Seamless Double-Ended Sword-Wings
    for side, sgn in (("right", +1), ("left", -1)):
        wg = chassis.add_bone(f"wing_{side}", origin=(9.5 * sgn, 23.0, 2.5), rotation=(0, -24 * sgn, -10 * sgn), color_idx=0)
        wx0, wx1 = (8.5, 13.5) if sgn > 0 else (-13.5, -8.5)
        wg.add_cube(f"wing_plate_{side}", (wx0, 17.5, 1.5), (wx1, 29.5, 3.5), material="shield_plate", style={"trim_lip": "top", "side_tag": side}, color_idx=0)
        wg.add_cube(f"wing_rune_bar_{side}", (wx0 + 1.0, 19.5, 0.8), (wx1 - 1.0, 27.5, 1.8), material="core_emissive", style={"thin_protect": True, "side_tag": side}, color_idx=4)

        w_bl = wg.add_bone(f"wing_{side}_blade", origin=(13.5 * sgn, 24.0, 2.5), rotation=(0, -14 * sgn, -18 * sgn), color_idx=2)
        bx0, bx1 = (13.0, 16.0) if sgn > 0 else (-16.0, -13.0)
        w_bl.add_cube(f"wing_sword_up_{side}", (bx0, 22.0, 2.0), (bx1, 35.0, 3.0), material="weapon_blade", style={"thin_protect": True, "blade_continuous": True, "side_tag": side}, color_idx=2)
        w_bl.add_cube(f"wing_sword_dn_{side}", (bx0 + 0.5, 11.0, 2.0), (bx1 - 0.5, 22.0, 3.0), material="weapon_blade", style={"thin_protect": True, "blade_continuous": True, "side_tag": side}, color_idx=4)

    # Optional Feature A: Eastern Hanging Talisman Streamers (Talisman Wisp & Bagua Node)
    f_str = chassis.add_bone("feat_talisman_streamers", origin=(0, 16.0, 1.0), color_idx=4)
    for sgn, sn in ((+1, "r"), (-1, "l")):
        tx0, tx1 = (6.5, 8.5) if sgn > 0 else (-8.5, -6.5)
        f_str.add_cube(f"streamer_{sn}", (tx0, 6.0, 0.5), (tx1, 16.0, 1.5), material="talisman_paper", style={"double_sided": True, "thin_protect": True}, rot=(-8, -12 * sgn, -6 * sgn), pivot=(7.5 * sgn, 16.0, 1.0), color_idx=4)

    # Optional Feature B: Western Arcane Floating Cannon Prisms (Arcane Golem & Rift Void Construct)
    f_can = chassis.add_bone("feat_arcane_cannons", origin=(0, 21.0, -4.5), color_idx=2)
    for sgn, sn in ((+1, "r"), (-1, "l")):
        cx0, cx1 = (6.5, 9.5) if sgn > 0 else (-9.5, -6.5)
        f_can.add_cube(f"cannon_body_{sn}", (cx0, 19.5, -8.5), (cx1, 22.5, -1.5), material="armor_primary", style={"trim_lip": "top"}, rot=(0, -6 * sgn, 0), pivot=(8.0 * sgn, 21.0, -4.5), color_idx=0)
        f_can.add_cube(f"cannon_muzzle_{sn}", (cx0 + 0.5, 20.0, -10.5), (cx1 - 0.5, 22.0, -8.5), material="core_emissive", color_idx=4)

    # --- 5 Smooth Animations for mob_floating_construct ---
    idle = m.add_animation("idle", 2.4, "loop")
    idle.add_pos("chassis", [(0.0, (0, 0, 0)), (1.2, (0, 2.2, 0)), (2.4, (0, 0, 0))])
    idle.add_rot("core_crystal", [(0.0, (0, 0, 0)), (1.2, (0, 180, 0)), (2.4, (0, 360, 0))], interp="linear")
    idle.add_rot("ring_inner", [(0.0, (0, 0, 0)), (1.2, (12, -180, 0)), (2.4, (0, -360, 0))], interp="linear")
    idle.add_rot("ring_outer", [(0.0, (0, 0, 0)), (1.2, (-10, 180, 0)), (2.4, (0, 360, 0))], interp="linear")
    idle.add_rot("wing_right", [(0.0, (0, 0, 0)), (1.2, (0, -10, -6)), (2.4, (0, 0, 0))])
    idle.add_rot("wing_left", [(0.0, (0, 0, 0)), (1.2, (0, 10, 6)), (2.4, (0, 0, 0))])
    idle.add_pos("mantle_upper", [(0.0, (0, 0, 0)), (1.2, (0, 0.8, 0)), (2.4, (0, 0, 0))])
    idle.add_pos("mantle_lower", [(0.0, (0, 0, 0)), (1.2, (0, -0.6, 0)), (2.4, (0, 0, 0))])

    walk = m.add_animation("walk", 1.0, "loop")
    walk.add_pos("chassis", [(0.0, (0, 0.5, 0)), (0.5, (0, 2.0, 0)), (1.0, (0, 0.5, 0))])
    walk.add_rot("chassis", [(0.0, (-14, 0, 0)), (0.5, (-18, 0, 0)), (1.0, (-14, 0, 0))])
    walk.add_rot("wing_right", [(0.0, (0, -24, -10)), (0.5, (0, -32, -14)), (1.0, (0, -24, -10))])
    walk.add_rot("wing_left", [(0.0, (0, 24, 10)), (0.5, (0, 32, 14)), (1.0, (0, 24, 10))])
    walk.add_rot("ring_outer", [(0.0, (12, 0, 0)), (0.5, (16, 180, 0)), (1.0, (12, 360, 0))], interp="linear")

    atk = m.add_animation("attack", 0.95, "once")
    atk.add_pos("chassis", [(0.0, (0, 0, 0)), (0.30, (0, 2.5, 2.0)), (0.52, (0, 1.0, -3.5)), (0.95, (0, 0, 0))])
    atk.add_rot("wing_right", [(0.0, (0, 0, 0)), (0.30, (0, -30, -18)), (0.52, (0, 42, 12)), (0.95, (0, 0, 0))])
    atk.add_rot("wing_left", [(0.0, (0, 0, 0)), (0.30, (0, 30, 18)), (0.52, (0, -42, -12)), (0.95, (0, 0, 0))])
    atk.add_rot("wing_right_blade", [(0.0, (0, 0, 0)), (0.30, (-16, 0, -14)), (0.52, (28, 0, 22)), (0.95, (0, 0, 0))])
    atk.add_rot("wing_left_blade", [(0.0, (0, 0, 0)), (0.30, (-16, 0, 14)), (0.52, (28, 0, -22)), (0.95, (0, 0, 0))])
    atk.add_rot("ring_inner", [(0.0, (0, 0, 0)), (0.52, (40, -360, 0)), (0.95, (0, -540, 0))], interp="linear")
    atk.add_rot("core_crystal", [(0.0, (0, 0, 0)), (0.52, (0, 360, 0)), (0.95, (0, 540, 0))], interp="linear")

    hurt = m.add_animation("hurt", 0.45, "once")
    hurt.add_pos("chassis", [(0.0, (0, 0, 0)), (0.14, (0, -1.8, 2.5)), (0.45, (0, 0, 0))])
    hurt.add_rot("chassis", [(0.0, (0, 0, 0)), (0.14, (22, 0, 14)), (0.45, (0, 0, 0))])
    hurt.add_rot("wing_right", [(0.0, (0, 0, 0)), (0.14, (0, -28, 18)), (0.45, (0, 0, 0))])
    hurt.add_rot("wing_left", [(0.0, (0, 0, 0)), (0.14, (0, 18, -22)), (0.45, (0, 0, 0))])

    death = m.add_animation("death", 1.2, "hold")
    death.add_pos("chassis", [(0.0, (0, 0, 0)), (0.40, (0, -7.0, 0)), (0.85, (0, -16.5, 0)), (1.2, (0, -17.0, 0))])
    death.add_rot("chassis", [(0.0, (0, 0, 0)), (0.40, (18, 0, 16)), (0.85, (68, 0, 26)), (1.2, (74, 0, 28))])
    death.add_rot("wing_right", [(0.0, (0, 0, 0)), (0.85, (28, -46, -54)), (1.2, (32, -50, -58))])
    death.add_rot("wing_left", [(0.0, (0, 0, 0)), (0.85, (24, 42, 52)), (1.2, (28, 46, 56))])
    death.add_rot("ring_outer", [(0.0, (0, 0, 0)), (0.85, (52, 40, -34)), (1.2, (58, 46, -38))])

    return m


# =============================================================================
# 4. Wave 3 Cataclysm 5/6-Stop Discrete Palettes & Custom Surface Painters
#    (ZERO 16-step smooth LUTs, ZERO baked keylight, ZERO plastic neon, ZERO cross-culture mixing!)
# =============================================================================

@dataclass
class VariantSpec:
    mob_id: str
    zh_name: str
    archetype: str               # canonical archetype name (mob_*)
    system: str                  # western / eastern / hybrid
    tier: str                    # normal / veteran / elite / prop
    element: str                 # fire / lightning / dark / nature / light / physical
    surface: str                 # western_plate | eastern_lamellar | wolf_fur | hide | imp_hide | moss_bark | cedar_wood | bone | cloth_armor | hybrid_plate | stone
    primary: np.ndarray          # 5-6 discrete hue-shifted stops (dark -> light)
    under: np.ndarray            # 5 discrete stops for joints / under-armor
    trim: np.ndarray             # 5-6 discrete metallic S-curve stops
    cloth: np.ndarray            # 5 discrete cloth / mane / brocade stops
    fang: np.ndarray             # 5-6 discrete ivory / bone / crystal horn stops
    emissive: np.ndarray         # 5-7 discrete focused emissive stops
    features: Dict[str, bool] = field(default_factory=dict)
    verdigris_trim: bool = False
    skeleton_ribs: bool = False
    dual_phase_split: bool = False
    primary_left: Optional[np.ndarray] = None
    emissive_left: Optional[np.ndarray] = None
    ribbon_pal: Optional[np.ndarray] = None
    talisman_bg: Tuple[int, int, int] = (218, 198, 146)
    talisman_ink: Tuple[int, int, int] = (184, 50, 48)
    blade_metal: Optional[np.ndarray] = None
    oni_mask: bool = False
    char_cape: float = 0.0


# --- Calibrated 5/6-Stop Discrete Minecraft Palettes (Real Daylight Tested!) ---
PAL_VOLCANIC_IRON = palette_arr(["#1A1118", "#2E1D24", "#492D34", "#6D464A", "#986B6B", "#CFA39A"])
PAL_XUANMO_PLATE  = palette_arr(["#121A26", "#202E44", "#344A68", "#507094", "#7AA0C2", "#B8D6EC"])
PAL_SLATE_STONE   = palette_arr(["#191E2C", "#2B3348", "#434F6C", "#637396", "#8FA2C4", "#C4D4EE"])
PAL_GRANITE_STELE = palette_arr(["#1C2228", "#303A44", "#4B5966", "#6F8190", "#9CB2C0", "#D0E2EC"])
PAL_RIFT_VOID     = palette_arr(["#171326", "#292242", "#423766", "#645692", "#9082BE", "#C6BCE8"])
PAL_IRON_TRIM     = palette_arr(["#1E2330", "#384258", "#5A6886", "#8698B8", "#B8C8E2", "#E8F2FF"])
PAL_VIOLET_METAL  = palette_arr(["#221636", "#3E2A62", "#624694", "#8D6EC2", "#BCA4E6", "#E8DCFF"])
PAL_JADE_TRIM     = palette_arr(["#123434", "#205C58", "#349086", "#5CC2B4", "#98E4D8", "#DCFAF4"])

PAL_GOBLIN_HIDE   = palette_arr(["#1A2216", "#2F3F23", "#4B6235", "#6E8B4E", "#9CB874"])
PAL_IMP_HIDE      = palette_arr(["#220E14", "#441A22", "#70292F", "#A04240", "#D26E5E"])
PAL_MOSS_BARK     = palette_arr(["#182018", "#2B3C26", "#425E38", "#628650", "#8DB276", "#C2E0AC"])
PAL_CEDAR_WOOD    = palette_arr(["#241410", "#42241A", "#683B28", "#91573B", "#BE805C", "#E4B28C"])
PAL_BANDIT_TUNIC  = palette_arr(["#171C28", "#283348", "#3F506E", "#5F7598", "#8DA4C2"])
PAL_CRACKED_BONE  = palette_arr(["#292428", "#504749", "#847970", "#BCB1A1", "#E6DEC9", "#FAF6EC"])

# Quadruped Wolf 5-Stop Fur Palettes (Rich moody dusk/timber/Xuanmo — ZERO neon plastic purple!)
PAL_WOLF_CORRUPT  = palette_arr(["#181A26", "#2C3044", "#464D66", "#687290", "#95A0BE"])
PAL_WOLF_DEMON    = palette_arr(["#121C2A", "#22364E", "#385574", "#597FA0", "#8CB3CE"])
PAL_WOLF_TWILIGHT = palette_arr(["#181526", "#2C2644", "#463D68", "#6A5E94", "#968ABE"])
PAL_TWILIGHT_MANE = palette_arr(["#141122", "#261F3E", "#3E3362", "#5F4F8A", "#8A7AB4"])
PAL_WOLF_SOOT     = palette_arr(["#161520", "#292838", "#424156", "#64637C", "#908FA8"])

PAL_AMETHYST_GEM  = palette_arr(["#1E1038", "#422274", "#7240B2", "#A872E6", "#DFBEFF", "#FBF2FF"])
PAL_JADE_CRYSTAL  = palette_arr(["#0E2E30", "#1C5A58", "#2E928A", "#5ACBBF", "#9EF0E6", "#E8FFFC"])

PAL_PINE_SILK     = palette_arr(["#101E18", "#1C382A", "#2D5840", "#467E5C", "#70AC84"])
PAL_MOON_SILK     = palette_arr(["#1C2432", "#313F54", "#4E627C", "#768EA8", "#A9C0D6"])
PAL_ABYSS_CLOTH   = palette_arr(["#141124", "#262040", "#3D3462", "#5C508A", "#867AB2"])
PAL_UNDER_WARM    = palette_arr(["#1B1310", "#32221B", "#4F362B", "#725140", "#9A745E"])

EMIS_THUNDER      = palette_arr(["#122658", "#245EC4", "#44AAFF", "#9CE6FF", "#F0FFFF"])
EMIS_TWILIGHT     = palette_arr(["#2A124A", "#6026A2", "#9A4CE2", "#D498FF", "#F8ECFF"])
EMIS_ICE_WRAITH   = palette_arr(["#0E2844", "#1E5D8E", "#3EA8E2", "#92E2FF", "#EEFCFF"])
EMIS_CRIMSON_QI   = palette_arr(["#3C0C18", "#92182C", "#DE2E42", "#FF7C88", "#FFE8EA"])
EMIS_HOLY_SUN     = palette_arr(["#52320E", "#AD7218", "#EEB234", "#FFE276", "#FFFBE0"])
EMIS_AMBER_EYE    = palette_arr(["#4A240C", "#A25214", "#E89022", "#FFD05C", "#FFF6D2"])

BLADE_JADE_STEEL  = palette_arr(["#182E32", "#2C5458", "#4A8486", "#7CB8B4", "#BAE6E0", "#ECFFFC"])


# --- Custom Wave 3 Hand-Crafted Cataclysm Pixel-Art Painters ---

def paint_wolf_fur_tufts(
    pw: int,
    ph: int,
    pal: np.ndarray,
    ao: Optional[np.ndarray],
    *,
    face: str = "north",
    seed_name: str = "",
    is_mane: bool = False,
    scar_emis: Optional[np.ndarray] = None,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Hand-Painted V-Shape / Teardrop Overlapping Fur Tuft Pixel Texture for Wolves & Beasts:
    5 discrete hue-shifted fur stops — cohesive sleek mid-coat (~65-70% Stop 2) punctuated by
    larger staggered V-shape/teardrop shaggy tufts (Stop 3/4 tips + Stop 1 subtle tuck shadow).
    NEVER puts Stop 0 inside open coat cells (reserves Stop 0 strictly for bottom hem & AO crevices),
    ZERO chainmail stippling, ZERO smooth gradients, ZERO plastic neon glow!
    """
    n = len(pal)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    seed = _name_seed(seed_name + ":fur:" + face)
    base_idx = 3 if face == "up" else (1 if face == "down" else 2)
    idx = np.full((ph, pw), base_idx, dtype=np.int32)

    if pw >= 4 and ph >= 4:
        # Larger staggered V-tuft / teardrop locks so fur reads cohesive & shaggy, never noisy!
        tw = 5 if is_mane else 6
        th = 5 if is_mane else 5
        for y in range(ph):
            row = y // th
            ly = y % th
            shift = (tw // 2) if (row % 2 == 1) else 0
            # Natural dorsal highlight near spine & subtle underside shading near belly
            dorsal = (y < max(2, ph // 4) and face != "down")
            belly = (y >= (ph * 4) // 5)
            for x in range(pw):
                lx = (x + shift + (seed & 3)) % tw
                if is_mane:
                    # Bold shaggy 5x5 cascading ruff V-tufts (Stop 3/4 crown tapering to V-tip + Stop 1 valley)
                    if ly == 0:
                        val = 4 if (lx == 2 and dorsal) else (3 if lx in (1, 2, 3) else 2)
                    elif ly == 1:
                        val = 3 if lx in (1, 2, 3) else 2
                    elif ly == 2:
                        val = 3 if lx == 2 else (2 if lx in (1, 3) else 1)
                    elif ly == 3:
                        val = 2 if lx == 2 else 1
                    else:
                        val = 1 if lx in (1, 2, 3) else 2
                else:
                    # Sleek timber/dire-wolf 6x5 teardrop coat tufts (cohesive Stop 2 body + crisp Stop 3 tips)
                    if ly == 0:
                        val = 3 if lx in (1, 2, 3) else 2
                    elif ly == 1:
                        val = 3 if lx in (2, 3) else 2
                    elif ly == 2:
                        val = 3 if lx == 2 else 2
                    elif ly == 3:
                        val = 1 if lx in (1, 3) else 2
                    else:
                        val = 1 if lx == 2 else 2
                if dorsal and val >= 3 and lx == 2 and ly == 0:
                    val = min(n - 1, val + 1)
                elif belly and val > 1:
                    val -= 1
                idx[y, x] = max(1, min(n - 1, val))
        # Crisp shaggy tuft highlight on upper crest & dark underside tuck strictly on bottom hem
        if face != "down":
            for x in range(pw):
                if (x + seed) % 3 != 0:
                    idx[0, x] = max(idx[0, x], min(n - 1, 3 if not is_mane else 4))
        for x in range(pw):
            idx[ph - 1, x] = 0 if ((x + seed) % 2 == 0) else 1
    else:
        idx[0, :] = min(n - 1, 3)
        idx[ph - 1, :] = 1

    idx = apply_subtle_ao_clamp(idx, ao, threshold=0.30, deep_threshold=0.13)
    diff = idx_to_rgba(idx, pal, 255)

    # Optional restrained corrupted/spirit vein scar along chest flanks
    if scar_emis is not None and face in ("east", "west") and pw >= 10 and ph >= 8:
        cy = ph // 2
        for x in range(2, pw - 2):
            sy = cy + (1 if ((x + seed) % 5 in (1, 2)) else 0)
            if 1 <= sy < ph - 1 and (x % 3 != 0):
                c = scar_emis[3] if (x % 4 == 1) else scar_emis[2]
                cat_set_px(diff, x, sy, c)
                cat_set_px(emis, x, sy, c, 195 if (x % 4 == 1) else 120)

    return diff, emis


def paint_luminous_faceted_core(
    pw: int,
    ph: int,
    pal: np.ndarray,
    *,
    is_thin_crystal: bool = False,
    full_glow: bool = True,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Vibrant Hand-Painted Faceted Crystal / Energy Core / Thin Crystal Spine Painter.
    NEVER uses near-black pal[0] on glowing cores or thin crystal rods!
    Uses luminous discrete stops pal[1:] with crisp top-left faceted bevels & hot nucleus gleams.
    """
    n = len(pal)
    lo = pal[max(1, n - 4)]
    mid = pal[max(1, n - 3)]
    hi = pal[max(1, n - 2)]
    spec = pal[n - 1]
    base_dk = pal[1] if n >= 5 else lo

    diff = new_rgba(pw, ph, mid, 255)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    if is_thin_crystal or min(pw, ph) <= 4 or (max(pw, ph) / max(1, min(pw, ph)) >= 2.1):
        # Razor-sharp longitudinal crystal horn / dorsal spine / floating wing rune bar!
        vertical = (ph >= pw)
        if vertical:
            cx = pw // 2
            for y in range(ph):
                t = y / max(1, ph - 1)  # 0 at tip/top -> 1 at base/bottom
                for x in range(pw):
                    # Crisp crystal bevel facets: saturated crystal body + razor spec gleam strictly at tip!
                    if t < 0.16 and abs(x - cx) <= 1:
                        c, a = spec, 245
                    elif x < cx:
                        c, a = (hi if t < 0.52 else mid), (225 if t < 0.52 else 190)
                    elif x == cx:
                        c, a = (spec if t < 0.22 else (hi if t < 0.68 else mid)), (245 if t < 0.22 else 220)
                    else:
                        c, a = (mid if t < 0.68 else lo), (195 if t < 0.68 else 165)
                    if y == ph - 1:
                        c, a = base_dk, 145
                    cat_set_px(diff, x, y, c)
                    if full_glow:
                        cat_set_px(emis, x, y, c, a)
        else:
            cy = ph // 2
            for y in range(ph):
                for x in range(pw):
                    t = abs(x - (pw - 1) * 0.5) / max(1.0, pw * 0.5)
                    if y < cy:
                        c, a = (spec if t < 0.35 else hi), 245
                    elif y == cy:
                        c, a = (spec if t < 0.5 else hi), 255
                    else:
                        c, a = (mid if t < 0.7 else lo), 205
                    cat_set_px(diff, x, y, c)
                    if full_glow:
                        cat_set_px(emis, x, y, c, a)
        return diff, emis

    # Multi-faceted octahedral crystal gem / construct energy core (zero black borders!)
    cx = (pw - 1) * 0.5
    cy = (ph - 1) * 0.5
    rx = max(1.0, pw * 0.5)
    ry = max(1.0, ph * 0.5)
    for y in range(ph):
        ny = (y - cy) / ry
        for x in range(pw):
            nx = (x - cx) / rx
            man = abs(nx) + abs(ny)
            if man <= 0.48:
                # Hot crystalline nucleus
                c = spec if (nx <= 0.15 and ny <= 0.15) else hi
                a = 255
            elif man <= 0.96:
                # Crisp diagonal diamond facets (top-left bright, bottom-right rich deep crystal)
                if nx + ny < -0.12:
                    c, a = hi, 245
                elif nx + ny > 0.32:
                    c, a = lo, 210
                else:
                    c, a = mid, 230
            else:
                # Outer faceted rim stays vibrant crystal color (NEVER pitch black!)
                if nx + ny < 0.0:
                    c, a = mid, 215
                else:
                    c, a = lo, 195
            # Crisp specular pinprick in upper-left facet
            if pw >= 6 and ph >= 6 and x == max(1, pw // 3) and y == max(1, ph // 3):
                c, a = spec, 255
            cat_set_px(diff, x, y, c)
            if full_glow:
                cat_set_px(emis, x, y, c, a)
    return diff, emis


def paint_cracked_bone(
    pw: int,
    ph: int,
    pal: np.ndarray,
    ao: Optional[np.ndarray],
    *,
    face: str = "north",
    seed_name: str = "",
    ribcage: bool = False,
) -> np.ndarray:
    """5-stop weathered hand-painted ivory bone with hairline fractures & optional exposed ribcage."""
    n = len(pal)
    seed = _name_seed(seed_name + ":bone:" + face)
    idx = np.full((ph, pw), 3 if face == "up" else (1 if face == "down" else 2), dtype=np.int32)

    if pw >= 4 and ph >= 4:
        # Subtle curved cylindrical bone highlight down center-left
        cx = max(1, pw // 2 - 1)
        idx[:, cx:min(pw, cx + 2)] = np.minimum(n - 2, idx[:, cx:min(pw, cx + 2)] + 1)
        idx[:, 0] = np.maximum(1, idx[:, 0] - 1)
        idx[:, pw - 1] = np.maximum(0, idx[:, pw - 1] - 1)
        idx[0, :] = np.minimum(n - 1, idx[0, :] + 1)
        idx[ph - 1, :] = 0
        # Deterministic stepped hairline bone crack
        if pw >= 6 and ph >= 8:
            kx = 2 + (seed % max(1, pw - 4))
            ky = 2 + ((seed >> 4) % max(1, ph - 5))
            for step in range(3):
                px = kx + (step // 2)
                py = ky + step
                if 1 <= px < pw - 1 and 1 <= py < ph - 1:
                    idx[py, px] = 0
                    if px + 1 < pw - 1:
                        idx[py, px + 1] = min(n - 1, 4)

    idx = apply_subtle_ao_clamp(idx, ao, threshold=0.34, deep_threshold=0.14)
    diff = idx_to_rgba(idx, pal, 255)

    # Exposed recessed dark-hollow skeleton ribcage on chest_core!
    if ribcage and face in ("north", "south") and pw >= 10 and ph >= 10:
        cat_fill_rect(diff, 2, 2, pw - 2, ph - 2, (16, 15, 22))
        cx = pw // 2
        # Central sternum bone column
        cat_fill_rect(diff, cx - 1, 2, cx + 1, ph - 2, pal[3])
        cat_fill_rect(diff, cx, 2, cx + 1, ph - 2, pal[4])
        # Articulated arched ribs
        for ry in range(3, ph - 2, 3):
            cat_fill_rect(diff, 2, ry, pw - 2, ry + 1, pal[4])
            cat_fill_rect(diff, 2, ry + 1, pw - 2, ry + 2, pal[2])
            cat_set_px(diff, 2, ry, pal[3])
            cat_set_px(diff, pw - 3, ry, pal[3])

    return diff


def paint_chiseled_stone(
    pw: int,
    ph: int,
    pal: np.ndarray,
    trim_pal: np.ndarray,
    emis_pal: np.ndarray,
    ao: Optional[np.ndarray],
    *,
    face: str = "north",
    culture: str = "western",
    trim_lip: str = "",
    seed_name: str = "",
) -> Tuple[np.ndarray, np.ndarray]:
    """5/6-stop chiseled dungeon basalt / archaic jade-stone / void-monolith / sword-stele granite."""
    n = len(pal)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    seed = _name_seed(seed_name + ":stone:" + face)
    idx = np.full((ph, pw), 3 if face == "up" else (1 if face == "down" else 2), dtype=np.int32)

    if pw >= 5 and ph >= 5:
        # Chiseled stepped stone masonry block seams & bevel facets (zero muddy noise!)
        mid_y = ph // 2
        idx[mid_y, 1:pw - 1] = 0
        if mid_y + 1 < ph - 1:
            idx[mid_y + 1, 1:pw - 1] = min(n - 2, 3)
        vx = max(2, min(pw - 3, pw // 2 + ((seed % 3) - 1)))
        idx[1:mid_y, vx] = 1
        if vx + 1 < pw - 1:
            idx[1:mid_y, vx + 1] = min(n - 2, 3)
        # Diagonal chiseled bevel fracture
        if pw >= 8 and ph >= 8:
            fx = 2 + (seed % max(1, pw - 5))
            fy = 2
            for s in range(min(4, ph - 4)):
                if 1 <= fx + s < pw - 1 and 1 <= fy + s < ph - 1:
                    idx[fy + s, fx + s] = 0
                    if fx + s + 1 < pw - 1:
                        idx[fy + s, fx + s + 1] = min(n - 2, 4)

    if pw >= 3 and ph >= 3:
        idx[0, :] = np.maximum(idx[0, :], min(n - 2, 4))
        idx[ph - 1, :] = 0
        idx[:, pw - 1] = np.minimum(idx[:, pw - 1], 1)

    idx = apply_subtle_ao_clamp(idx, ao, threshold=0.32, deep_threshold=0.14)
    diff = idx_to_rgba(idx, pal, 255)

    # Culture-authentic carved glowing rune channel on larger construct stone faces
    if face in ("north", "south") and pw >= 10 and ph >= 8:
        cx, cy = pw // 2, ph // 2
        if culture == "eastern":
            # Crisp Eastern Bagua / horizontal trigram bars (ZERO cross!)
            for dy in (-2, 0, 2):
                if 1 <= cy + dy < ph - 1:
                    cat_fill_rect(diff, cx - 3, cy + dy, cx + 4, cy + dy + 1, emis_pal[2])
                    cat_fill_rect(emis, cx - 3, cy + dy, cx + 4, cy + dy + 1, emis_pal[2], 160)
                    if dy == 0:
                        # Yin broken center bar!
                        cat_set_px(diff, cx, cy, pal[0])
                        cat_set_px(emis, cx, cy, (0, 0, 0), 0)
        elif culture == "hybrid":
            # Geometric arcane diamond-hex crystal crack
            for dx, dy in ((0, -2), (1, -1), (-1, -1), (2, 0), (-2, 0), (1, 1), (-1, 1), (0, 2)):
                px, py = cx + dx, cy + dy
                if 1 <= px < pw - 1 and 1 <= py < ph - 1:
                    cat_set_px(diff, px, py, emis_pal[3])
                    cat_set_px(emis, px, py, emis_pal[3], 185)
        else:
            # Western angular arcane rune diamond
            for dx, dy in ((0, -2), (1, -1), (-1, -1), (0, 0), (1, 1), (-1, 1), (0, 2)):
                px, py = cx + dx, cy + dy
                if 1 <= px < pw - 1 and 1 <= py < ph - 1:
                    c = emis_pal[4] if (dx == 0 and dy == 0) else emis_pal[3]
                    cat_set_px(diff, px, py, c)
                    cat_set_px(emis, px, py, c, 200 if (dx == 0 and dy == 0) else 145)

    # Metallic trim lip
    if trim_lip and ph >= 4:
        if trim_lip == "top":
            for x in range(pw):
                cat_set_px(diff, x, 0, trim_pal[4 if x % 4 != 0 else min(len(trim_pal) - 1, 5)])
                cat_set_px(diff, x, 1, trim_pal[2])
        elif trim_lip == "bot":
            for x in range(pw):
                cat_set_px(diff, x, ph - 1, trim_pal[0])
                cat_set_px(diff, x, ph - 2, trim_pal[4 if x % 4 != 1 else min(len(trim_pal) - 1, 5)])

    return diff, emis


def paint_wood_bark(
    pw: int,
    ph: int,
    pal: np.ndarray,
    ao: Optional[np.ndarray],
    *,
    face: str = "north",
    is_mossy: bool = False,
    trim_pal: Optional[np.ndarray] = None,
    trim_lip: str = "",
    seed_name: str = "",
) -> np.ndarray:
    """Hand-crafted 5-stop vertical wood grain / lacquered cedar puppet / mossy pine bark."""
    n = len(pal)
    seed = _name_seed(seed_name + ":wood:" + face)
    idx = np.full((ph, pw), 2, dtype=np.int32)

    if pw >= 4 and ph >= 4:
        for x in range(pw):
            col_band = (x + seed) % 4
            for y in range(ph):
                # Vertical stepped wood bark / cedar plank grain ridges
                wobble = 1 if ((y + x * 2) % 7 == 0) else 0
                v = 1 if col_band == 0 else (3 if col_band == 2 else 2)
                if y == 0:
                    v = min(n - 1, v + 1)
                elif y == ph - 1:
                    v = 0
                idx[y, x] = max(0, min(n - 1, v + (wobble if col_band == 2 else -wobble)))
        if not is_mossy and ph >= 8:
            # Carved puppet articulation joint seam + brass pins
            sy = ph // 2
            idx[sy, 1:pw - 1] = 0
            if sy + 1 < ph - 1:
                idx[sy + 1, 1:pw - 1] = min(n - 1, 3)

    idx = apply_subtle_ao_clamp(idx, ao, threshold=0.32, deep_threshold=0.14)
    diff = idx_to_rgba(idx, pal, 255)

    if is_mossy and pw >= 5 and ph >= 5:
        # Crisp top-clinging celadon-moss pixel clusters (Mountain Spirit!)
        for x in range(1, pw - 1):
            drop = 1 + ((x * 3 + seed) % 3)
            for y in range(min(drop, ph - 2)):
                cat_set_px(diff, x, y, CAT_JADE_LAMELLAR[3 if y == 0 else 2])
    elif not is_mossy and trim_pal is not None and pw >= 8 and ph >= 8:
        # Tiny verdigris-bronze puppet joinery rivets
        for rx in (2, pw - 3):
            cat_set_px(diff, rx, 2, trim_pal[4])
            cat_set_px(diff, rx, 3, trim_pal[0])

    if trim_pal is not None and trim_lip and ph >= 4:
        if trim_lip == "top":
            for x in range(pw):
                cat_set_px(diff, x, 0, trim_pal[4])
                cat_set_px(diff, x, 1, trim_pal[2])
        elif trim_lip == "bot":
            for x in range(pw):
                cat_set_px(diff, x, ph - 1, trim_pal[0])
                cat_set_px(diff, x, ph - 2, trim_pal[4])

    return diff


def paint_creature_hide(
    pw: int,
    ph: int,
    pal: np.ndarray,
    ao: Optional[np.ndarray],
    *,
    face: str = "north",
    is_imp: bool = False,
    emis_pal: Optional[np.ndarray] = None,
    trim_pal: Optional[np.ndarray] = None,
    trim_lip: str = "",
    seed_name: str = "",
) -> Tuple[np.ndarray, np.ndarray]:
    """5-stop organic goblin hide or volcanic fissure imp hide (crisp stepped contours, zero blur)."""
    n = len(pal)
    emis = new_rgba(pw, ph, (0, 0, 0), 0)
    seed = _name_seed(seed_name + ":hide:" + face)
    idx = np.full((ph, pw), 3 if face == "up" else (1 if face == "down" else 2), dtype=np.int32)

    if pw >= 4 and ph >= 4:
        yy, xx = np.mgrid[0:ph, 0:pw]
        # Organic stepped muscle/ridge contours
        ridge = ((xx - pw * 0.45) ** 2) / max(1.0, (pw * 0.55) ** 2) + ((yy - ph * 0.35) ** 2) / max(1.0, (ph * 0.55) ** 2)
        idx = np.where(ridge < 0.42, 3, idx)
        idx = np.where(ridge > 1.15, 1, idx)
        idx[0, :] = np.maximum(idx[0, :], 3)
        idx[ph - 1, :] = 0
        # Stepped Bayer transition along muscle contour
        edge_zone = (ridge >= 0.38) & (ridge <= 0.52)
        idx = np.where(edge_zone & (BAYER2[yy & 1, xx & 1] > 0.5), 2, idx)

    idx = apply_subtle_ao_clamp(idx, ao, threshold=0.34, deep_threshold=0.14)
    diff = idx_to_rgba(idx, pal, 255)

    # Volcanic jagged magma cracks on Flame Imp chest/limbs
    if is_imp and emis_pal is not None and face in ("north", "south") and pw >= 8 and ph >= 8:
        cx = pw // 2
        for y in range(2, ph - 2):
            jx = cx + (1 if ((y + seed) % 4 in (1, 2)) else -1)
            if 1 <= jx < pw - 1 and (y % 2 == 0 or abs(y - ph // 2) <= 2):
                c = emis_pal[4] if abs(y - ph // 2) <= 1 else emis_pal[3]
                cat_set_px(diff, jx, y, c)
                cat_set_px(emis, jx, y, c, 230 if abs(y - ph // 2) <= 1 else 155)

    if trim_pal is not None and trim_lip and ph >= 4:
        if trim_lip == "top":
            for x in range(pw):
                cat_set_px(diff, x, 0, trim_pal[4])
                cat_set_px(diff, x, 1, trim_pal[2])
        elif trim_lip == "bot":
            for x in range(pw):
                cat_set_px(diff, x, ph - 1, trim_pal[0])
                cat_set_px(diff, x, ph - 2, trim_pal[4])

    return diff, emis


def apply_jagged_rift_split(
    diff_r: np.ndarray,
    emis_r: np.ndarray,
    diff_l: np.ndarray,
    emis_l: np.ndarray,
    emis_r_pal: np.ndarray,
    emis_l_pal: np.ndarray,
    *,
    face: str = "north",
    seed_name: str = "",
    subtle_seam: bool = True,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Replaces harsh X=0 straight-line cut with an organic jagged pixel Rift-Fracture seam
    where Western Pyro-Orange / Twilight and Eastern Yin-Cyan interlock cleanly!
    """
    ph, pw = diff_r.shape[:2]
    diff = diff_r.copy()
    emis = emis_r.copy()
    if pw < 4:
        return diff, emis
    seed = _name_seed(seed_name + ":rift:" + face)
    cx = pw // 2
    for y in range(ph):
        # Deterministic jagged lightning zigzag (-1, 0, +1)
        zig = ((y * 3 + seed) % 5) - 2
        zig = max(-1, min(1, zig))
        sx = max(1, min(pw - 2, cx + zig))
        if face == "north":
            # In north UV, x < sx is +X (Right/Western), x >= sx is -X (Left/Eastern)
            diff[y, sx:, :] = diff_l[y, sx:, :]
            emis[y, sx:, :] = emis_l[y, sx:, :]
        else:
            diff[y, :sx, :] = diff_l[y, :sx, :]
            emis[y, :sx, :] = emis_l[y, :sx, :]
        # Restrained dark fissure crack with focused twin-polarity sparks (never washes out visors!)
        if ph >= 6:
            if subtle_seam:
                if y % 3 == 1:
                    r_col = emis_r_pal[max(1, len(emis_r_pal) - 3)]
                    l_col = emis_l_pal[max(1, len(emis_l_pal) - 3)]
                    cat_set_px(diff, max(0, sx - 1), y, r_col)
                    cat_set_px(emis, max(0, sx - 1), y, r_col, 165)
                    cat_set_px(diff, min(pw - 1, sx), y, l_col)
                    cat_set_px(emis, min(pw - 1, sx), y, l_col, 165)
                else:
                    cat_set_px(diff, max(0, sx - 1), y, (18, 15, 28))
            elif y % 2 == 0:
                r_col = emis_r_pal[-2]
                l_col = emis_l_pal[-2]
                cat_set_px(diff, max(0, sx - 1), y, r_col)
                cat_set_px(emis, max(0, sx - 1), y, r_col, 235)
                cat_set_px(diff, min(pw - 1, sx), y, l_col)
                cat_set_px(emis, min(pw - 1, sx), y, l_col, 235)
    return diff, emis


def paint_shield_or_wing_plate(
    pw: int,
    ph: int,
    pri_pal: np.ndarray,
    trim_pal: np.ndarray,
    emis_pal: np.ndarray,
    ao: Optional[np.ndarray],
    *,
    face: str = "north",
    culture: str = "western",
    verdigris: bool = False,
    seed_name: str = "",
    split_pri_l: Optional[np.ndarray] = None,
    split_emis_l: Optional[np.ndarray] = None,
    is_stele: bool = False,
) -> Tuple[np.ndarray, np.ndarray]:
    """
    Strictly Culture-Isolated Shield & Construct Wing-Plate Painter:
      - western: Riveted dark steel + S-curve gold rim + Gothic diamond flame-spear crest.
      - eastern: Jade lamellar / chiseled jade-stone + verdigris aged bronze rim + Eastern
                 Bagua octagonal / cloud-scroll / sword-scar seal (ZERO Western cross!).
      - hybrid : Jagged dual-phase rift armor + geometric hexagonal arcane rune & faceted
                 twin-polarity crystal emblem (ZERO Western cross!).
    """
    emis = new_rgba(pw, ph, (0, 0, 0), 0)

    if culture == "eastern":
        diff = paint_eastern_lamellar(pw, ph, pri_pal, trim_pal, ao, face=face, seed_name=seed_name)
    elif culture == "hybrid" and split_pri_l is not None and split_emis_l is not None:
        d_r = paint_forged_plate(pw, ph, pri_pal, ao, face=face, rivets=True, diagonal_sheen=True, seed_name=seed_name + "_r")
        d_l = paint_eastern_lamellar(pw, ph, split_pri_l, trim_pal, ao, face=face, seed_name=seed_name + "_l")
        diff, emis = apply_jagged_rift_split(d_r, emis, d_l, new_rgba(pw, ph, (0, 0, 0), 0), emis_pal, split_emis_l, face=face, seed_name=seed_name)
    else:
        diff = paint_forged_plate(pw, ph, pri_pal, ao, face=face, rivets=True, diagonal_sheen=True, battle_nicks=True, seed_name=seed_name)

    if pw < 6 or ph < 6:
        return diff, emis

    # S-curve metallic perimeter rim
    t_hi = trim_pal[min(len(trim_pal) - 2, 4)]
    t_gl = trim_pal[-1]
    t_md = trim_pal[2]
    t_dk = trim_pal[0]
    for x in range(pw):
        cat_set_px(diff, x, 0, t_gl if (x % 5 == 1) else t_hi)
        cat_set_px(diff, x, ph - 1, t_dk)
    for y in range(ph):
        cat_set_px(diff, 0, y, t_hi if (y % 4 != 0) else t_md)
        cat_set_px(diff, pw - 1, y, t_dk if (y % 3 == 0) else t_md)
    if verdigris and pw >= 8 and ph >= 8:
        cat_set_px(diff, 1, ph - 2, CAT_VERDIGRIS_PATINA)
        cat_set_px(diff, pw - 2, ph - 2, CAT_VERDIGRIS_PATINA)

    cx, cy = pw // 2, ph // 2
    if culture == "eastern":
        if is_stele:
            # Diagonal luminous ancient sword-scar carved across the stele wing plate!
            span = min(pw - 4, ph - 4) // 2
            for s in range(-span, span + 1):
                px, py = cx + s // 2, cy + s
                if 2 <= px < pw - 2 and 2 <= py < ph - 2:
                    c = emis_pal[-1] if abs(s) <= 1 else emis_pal[-2]
                    cat_set_px(diff, px, py, c)
                    cat_set_px(emis, px, py, c, 240 if abs(s) <= 1 else 175)
                    if px + 1 < pw - 2:
                        cat_set_px(diff, px + 1, py, pri_pal[0])
        else:
            # Eastern Bagua Octagonal Ring + Yin-Yang / Trigram Core (ZERO Western Cross!)
            oct_pts = [
                (0, -3), (1, -3), (-1, -3),
                (2, -2), (-2, -2), (3, -1), (-3, -1),
                (3, 0), (-3, 0), (3, 1), (-3, 1),
                (2, 2), (-2, 2), (0, 3), (1, 3), (-1, 3),
            ]
            for dx, dy in oct_pts:
                px, py = cx + dx, cy + dy
                if 2 <= px < pw - 2 and 2 <= py < ph - 2:
                    cat_set_px(diff, px, py, t_hi if dy <= 0 else t_md)
            # Glowing Taiji / jade diamond heart inside octagon
            for dx, dy in ((0, -1), (-1, 0), (0, 0), (1, 0), (0, 1)):
                px, py = cx + dx, cy + dy
                if 2 <= px < pw - 2 and 2 <= py < ph - 2:
                    c = emis_pal[-1] if (dx == 0 and dy == 0) else emis_pal[-2]
                    cat_set_px(diff, px, py, c)
                    cat_set_px(emis, px, py, c, 240 if (dx == 0 and dy == 0) else 175)
    elif culture == "hybrid":
        # Geometric Arcane Hexagon Seal & Faceted Twin-Polarity Crystal Core (ZERO Western Cross!)
        hex_pts = [
            (0, -3), (1, -3), (-1, -3),
            (2, -2), (-2, -2), (2, -1), (-2, -1),
            (3, 0), (-3, 0),
            (2, 1), (-2, 1), (2, 2), (-2, 2),
            (0, 3), (1, 3), (-1, 3),
        ]
        for dx, dy in hex_pts:
            px, py = cx + dx, cy + dy
            if 2 <= px < pw - 2 and 2 <= py < ph - 2:
                ep = emis_pal if dx <= 0 else (split_emis_l if split_emis_l is not None else emis_pal)
                cat_set_px(diff, px, py, ep[-2])
                cat_set_px(emis, px, py, ep[-2], 195)
        # Inner faceted crystal diamond core (split polarity!)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                if abs(dx) + abs(dy) <= 1:
                    px, py = cx + dx, cy + dy
                    if 2 <= px < pw - 2 and 2 <= py < ph - 2:
                        ep = emis_pal if dx <= 0 else (split_emis_l if split_emis_l is not None else emis_pal)
                        c = ep[-1] if (dx == 0 and dy == 0) else ep[-2]
                        cat_set_px(diff, px, py, c)
                        cat_set_px(emis, px, py, c, 245)
    else:
        # Western Gothic Spear-Diamond Flame Crest (matching Boss 1 Alkas!)
        for dy in range(-min(4, ph // 3), min(4, ph // 3) + 1):
            py = cy + dy
            if 2 <= py < ph - 2:
                c = emis_pal[-1] if abs(dy) <= 1 else emis_pal[-2]
                cat_set_px(diff, cx, py, c)
                cat_set_px(emis, cx, py, c, 235 if abs(dy) <= 1 else 165)
        for dx, dy in ((-1, -1), (1, -1), (-2, 0), (2, 0), (-1, 1), (1, 1)):
            px, py = cx + dx, cy + dy
            if 2 <= px < pw - 2 and 2 <= py < ph - 2:
                cat_set_px(diff, px, py, t_hi if dy <= 0 else t_md)

    return diff, emis


VARIANTS: List[VariantSpec] = [
    # --- Archetype 1: mob_agile_small (3 datapack mobs) ---
    VariantSpec(
        "mob_goblin_scout", "哥布林斥候", "mob_agile_small", "western", "normal", "physical",
        surface="hide", primary=PAL_GOBLIN_HIDE, under=CAT_LEATHER, trim=PAL_IRON_TRIM,
        cloth=CAT_CRIMSON_CLOTH, fang=PAL_CRACKED_BONE, emissive=EMIS_AMBER_EYE,
        blade_metal=CAT_SILVER_BLADE,
        features={"feat_hood": True, "feat_horns": False, "feat_mask": False, "weapon_dagger": True, "weapon_orb": False},
    ),
    VariantSpec(
        "mob_flame_imp_servant", "火焰魔仆", "mob_agile_small", "western", "normal", "fire",
        surface="imp_hide", primary=PAL_IMP_HIDE, under=CAT_UNDER_IRON, trim=CAT_ANTIQUE_GOLD,
        cloth=CAT_CHARRED_ASH, fang=CAT_CHARRED_ASH, emissive=CAT_EMBER,
        blade_metal=CAT_DARK_STEEL, char_cape=0.55,
        features={"feat_hood": False, "feat_horns": True, "feat_mask": False, "weapon_dagger": False, "weapon_orb": True},
    ),
    VariantSpec(
        "mob_mountain_spirit", "青岚山精", "mob_agile_small", "eastern", "normal", "nature",
        surface="moss_bark", primary=PAL_MOSS_BARK, under=CAT_EAST_UNDER, trim=PAL_JADE_TRIM,
        cloth=PAL_PINE_SILK, fang=PAL_JADE_CRYSTAL, emissive=CAT_JADE_EMIS,
        blade_metal=BLADE_JADE_STEEL, verdigris_trim=True,
        features={"feat_hood": False, "feat_horns": False, "feat_mask": True, "weapon_dagger": True, "weapon_orb": True},
    ),

    # --- Archetype 2: mob_quadruped_beast (3 datapack mobs — Hand-Painted V-Tuft Fur!) ---
    VariantSpec(
        "mob_corrupted_wolf", "腐化野狼", "mob_quadruped_beast", "western", "normal", "dark",
        surface="wolf_fur", primary=PAL_WOLF_CORRUPT, under=CAT_UNDER_IRON, trim=PAL_IRON_TRIM,
        cloth=PAL_WOLF_SOOT, fang=PAL_CRACKED_BONE, emissive=EMIS_TWILIGHT,
        features={"feat_beast_horns": False, "feat_alpha_crest": False},
    ),
    VariantSpec(
        "mob_demon_wolf", "幽林妖狼", "mob_quadruped_beast", "eastern", "normal", "dark",
        surface="wolf_fur", primary=PAL_WOLF_DEMON, under=CAT_EAST_UNDER, trim=CAT_AGED_BRONZE,
        cloth=CAT_EAST_BROCADE, fang=PAL_JADE_CRYSTAL, emissive=CAT_JADE_EMIS, verdigris_trim=True,
        features={"feat_beast_horns": True, "feat_alpha_crest": False},
    ),
    VariantSpec(
        "mob_twilight_alpha_wolf", "暮光腐化狼王", "mob_quadruped_beast", "western", "elite", "dark",
        surface="wolf_fur", primary=PAL_WOLF_TWILIGHT, under=CAT_UNDER_IRON, trim=CAT_ANTIQUE_GOLD,
        cloth=PAL_TWILIGHT_MANE, fang=PAL_AMETHYST_GEM, emissive=EMIS_TWILIGHT,
        features={"feat_beast_horns": True, "feat_alpha_crest": True},
    ),

    # --- Archetype 3: mob_humanoid_fighter (12 datapack mobs) ---
    VariantSpec(
        "mob_ruin_skeleton", "遗迹骸骨兵", "mob_humanoid_fighter", "western", "normal", "dark",
        surface="bone", primary=PAL_CRACKED_BONE, under=CAT_UNDER_IRON, trim=PAL_IRON_TRIM,
        cloth=CAT_CHARRED_ASH, fang=PAL_CRACKED_BONE, emissive=EMIS_ICE_WRAITH,
        blade_metal=CAT_SILVER_BLADE, skeleton_ribs=True,
        features={
            "feat_helm_crest": False, "feat_daoist_crown": False, "feat_talisman_seal": False,
            "weapon_greatsword": True, "weapon_jian": False, "weapon_staff_bow": False,
            "offhand_shield": True, "offhand_focus": False,
        },
    ),
    VariantSpec(
        "mob_wandering_bandit", "流亡游侠", "mob_humanoid_fighter", "eastern", "normal", "physical",
        surface="cloth_armor", primary=PAL_BANDIT_TUNIC, under=PAL_UNDER_WARM, trim=CAT_AGED_BRONZE,
        cloth=CAT_CRIMSON_CLOTH, fang=PAL_CRACKED_BONE, emissive=EMIS_AMBER_EYE,
        blade_metal=CAT_SILVER_BLADE, verdigris_trim=True, ribbon_pal=CAT_CINNABAR,
        features={
            "feat_helm_crest": False, "feat_daoist_crown": True, "feat_talisman_seal": False,
            "weapon_greatsword": False, "weapon_jian": False, "weapon_staff_bow": True,
            "offhand_shield": False, "offhand_focus": False,
        },
    ),
    VariantSpec(
        "mob_ashen_fallen_knight", "堕落黑炎骑士", "mob_humanoid_fighter", "western", "veteran", "fire",
        surface="western_plate", primary=CAT_DARK_STEEL, under=CAT_UNDER_IRON, trim=CAT_AGED_BRONZE,
        cloth=CAT_CRIMSON_CLOTH, fang=CAT_CHARRED_ASH, emissive=CAT_EMBER,
        blade_metal=CAT_SILVER_BLADE, char_cape=0.45,
        features={
            "feat_helm_crest": True, "feat_daoist_crown": False, "feat_talisman_seal": False,
            "weapon_greatsword": True, "weapon_jian": False, "weapon_staff_bow": False,
            "offhand_shield": True, "offhand_focus": False,
        },
    ),
    VariantSpec(
        "mob_blackflame_inquisitor", "黑炎审判官", "mob_humanoid_fighter", "western", "elite", "fire",
        surface="western_plate", primary=CAT_DARK_STEEL, under=CAT_UNDER_IRON, trim=CAT_ANTIQUE_GOLD,
        cloth=CAT_CRIMSON_CLOTH, fang=CAT_CHARRED_ASH, emissive=CAT_EMBER,
        blade_metal=CAT_SILVER_BLADE, char_cape=0.65,
        features={
            "feat_helm_crest": True, "feat_daoist_crown": False, "feat_talisman_seal": False,
            "weapon_greatsword": True, "weapon_jian": False, "weapon_staff_bow": False,
            "offhand_shield": False, "offhand_focus": True,
        },
    ),
    VariantSpec(
        "mob_rogue_talisman_puppet", "失控符傀", "mob_humanoid_fighter", "eastern", "veteran", "lightning",
        surface="cedar_wood", primary=PAL_CEDAR_WOOD, under=PAL_UNDER_WARM, trim=CAT_AGED_BRONZE,
        cloth=CAT_EAST_BROCADE, fang=PAL_CRACKED_BONE, emissive=EMIS_THUNDER,
        blade_metal=CAT_SILVER_BLADE, verdigris_trim=True,
        talisman_bg=(226, 202, 134), talisman_ink=(36, 136, 232),
        features={
            "feat_helm_crest": False, "feat_daoist_crown": False, "feat_talisman_seal": True,
            "weapon_greatsword": False, "weapon_jian": False, "weapon_staff_bow": True,
            "offhand_shield": False, "offhand_focus": True,
        },
    ),
    VariantSpec(
        "mob_fallen_cultivator", "堕落散修", "mob_humanoid_fighter", "eastern", "veteran", "physical",
        surface="eastern_lamellar", primary=PAL_XUANMO_PLATE, under=CAT_EAST_UNDER, trim=CAT_AGED_BRONZE,
        cloth=PAL_MOON_SILK, fang=PAL_CRACKED_BONE, emissive=EMIS_CRIMSON_QI,
        blade_metal=CAT_SILVER_BLADE, verdigris_trim=True, ribbon_pal=CAT_CINNABAR,
        features={
            "feat_helm_crest": False, "feat_daoist_crown": True, "feat_talisman_seal": False,
            "weapon_greatsword": False, "weapon_jian": True, "weapon_staff_bow": False,
            "offhand_shield": False, "offhand_focus": False,
        },
    ),
    VariantSpec(
        "mob_bamboo_demon_general", "雾隐妖将", "mob_humanoid_fighter", "eastern", "elite", "dark",
        surface="eastern_lamellar", primary=CAT_JADE_LAMELLAR, under=CAT_EAST_UNDER, trim=CAT_AGED_BRONZE,
        cloth=CAT_EAST_BROCADE, fang=PAL_JADE_CRYSTAL, emissive=CAT_JADE_EMIS,
        blade_metal=CAT_SILVER_BLADE, verdigris_trim=True, ribbon_pal=CAT_CINNABAR, oni_mask=True,
        features={
            "feat_helm_crest": False, "feat_daoist_crown": True, "feat_talisman_seal": False,
            "weapon_greatsword": False, "weapon_jian": True, "weapon_staff_bow": False,
            "offhand_shield": False, "offhand_focus": True,
        },
    ),
    VariantSpec(
        "mob_hellflame_knight", "魔焰骑士", "mob_humanoid_fighter", "western", "veteran", "fire",
        surface="western_plate", primary=PAL_VOLCANIC_IRON, under=CAT_UNDER_IRON, trim=CAT_ANTIQUE_GOLD,
        cloth=CAT_CHARRED_ASH, fang=CAT_CHARRED_ASH, emissive=CAT_EMBER,
        blade_metal=CAT_DARK_STEEL, char_cape=0.70,
        features={
            "feat_helm_crest": True, "feat_daoist_crown": False, "feat_talisman_seal": False,
            "weapon_greatsword": True, "weapon_jian": False, "weapon_staff_bow": False,
            "offhand_shield": True, "offhand_focus": False,
        },
    ),
    VariantSpec(
        "mob_yin_sword_wraith", "阴煞剑鬼", "mob_humanoid_fighter", "eastern", "veteran", "dark",
        surface="eastern_lamellar", primary=PAL_XUANMO_PLATE, under=CAT_EAST_UNDER, trim=PAL_IRON_TRIM,
        cloth=CAT_EAST_BROCADE, fang=PAL_CRACKED_BONE, emissive=EMIS_ICE_WRAITH,
        blade_metal=BLADE_JADE_STEEL, ribbon_pal=PAL_MOON_SILK,
        features={
            "feat_helm_crest": False, "feat_daoist_crown": True, "feat_talisman_seal": False,
            "weapon_greatsword": False, "weapon_jian": True, "weapon_staff_bow": False,
            "offhand_shield": False, "offhand_focus": False,
        },
    ),
    VariantSpec(
        "mob_sword_puppet", "古剑傀儡", "mob_humanoid_fighter", "eastern", "veteran", "physical",
        surface="eastern_lamellar", primary=CAT_JADE_LAMELLAR, under=CAT_EAST_UNDER, trim=CAT_AGED_BRONZE,
        cloth=PAL_MOON_SILK, fang=PAL_JADE_CRYSTAL, emissive=CAT_JADE_EMIS,
        blade_metal=CAT_SILVER_BLADE, verdigris_trim=True, ribbon_pal=CAT_EAST_BROCADE,
        features={
            "feat_helm_crest": False, "feat_daoist_crown": True, "feat_talisman_seal": False,
            "weapon_greatsword": False, "weapon_jian": True, "weapon_staff_bow": False,
            "offhand_shield": False, "offhand_focus": False,
        },
    ),
    VariantSpec(
        "mob_array_guardian_puppet", "护阵玄傀", "mob_humanoid_fighter", "eastern", "elite", "lightning",
        surface="eastern_lamellar", primary=PAL_XUANMO_PLATE, under=CAT_EAST_UNDER, trim=CAT_ANTIQUE_GOLD,
        cloth=CAT_EAST_BROCADE, fang=PAL_JADE_CRYSTAL, emissive=EMIS_THUNDER,
        blade_metal=BLADE_JADE_STEEL, verdigris_trim=True,
        talisman_bg=(232, 206, 134), talisman_ink=(38, 162, 248),
        features={
            "feat_helm_crest": False, "feat_daoist_crown": False, "feat_talisman_seal": True,
            "weapon_greatsword": False, "weapon_jian": True, "weapon_staff_bow": False,
            "offhand_shield": False, "offhand_focus": True,
        },
    ),
    VariantSpec(
        "mob_rift_dual_warden", "灵魔双相卫士", "mob_humanoid_fighter", "hybrid", "elite", "dark",
        surface="hybrid_plate", primary=PAL_VOLCANIC_IRON, primary_left=PAL_XUANMO_PLATE,
        under=CAT_UNDER_IRON, trim=CAT_ANTIQUE_GOLD, cloth=PAL_ABYSS_CLOTH,
        fang=PAL_AMETHYST_GEM, emissive=CAT_EMBER, emissive_left=EMIS_ICE_WRAITH,
        blade_metal=CAT_SILVER_BLADE, dual_phase_split=True,
        features={
            "feat_helm_crest": True, "feat_daoist_crown": False, "feat_talisman_seal": False,
            "weapon_greatsword": True, "weapon_jian": False, "weapon_staff_bow": False,
            "offhand_shield": True, "offhand_focus": False,
        },
    ),

    # --- Archetype 4: mob_floating_construct (3 combat mobs + 3 prop fallbacks) ---
    VariantSpec(
        "mob_arcane_golem_minor", "初阶魔法傀儡", "mob_floating_construct", "western", "veteran", "fire",
        surface="stone", primary=PAL_SLATE_STONE, under=CAT_UNDER_IRON, trim=CAT_ANTIQUE_GOLD,
        cloth=CAT_CRIMSON_CLOTH, fang=CAT_CHARRED_ASH, emissive=CAT_EMBER,
        blade_metal=CAT_SILVER_BLADE,
        features={"feat_talisman_streamers": False, "feat_arcane_cannons": True},
    ),
    VariantSpec(
        "mob_talisman_wisp", "太虚符灵", "mob_floating_construct", "eastern", "normal", "lightning",
        surface="stone", primary=CAT_JADE_LAMELLAR, under=CAT_EAST_UNDER, trim=CAT_AGED_BRONZE,
        cloth=CAT_EAST_BROCADE, fang=PAL_JADE_CRYSTAL, emissive=EMIS_THUNDER,
        blade_metal=BLADE_JADE_STEEL, verdigris_trim=True,
        talisman_bg=(228, 204, 136), talisman_ink=(36, 146, 240),
        features={"feat_talisman_streamers": True, "feat_arcane_cannons": False},
    ),
    VariantSpec(
        "mob_rift_void_construct", "裂界构造体", "mob_floating_construct", "hybrid", "veteran", "lightning",
        surface="stone", primary=PAL_RIFT_VOID, primary_left=PAL_XUANMO_PLATE,
        under=CAT_UNDER_IRON, trim=PAL_VIOLET_METAL, cloth=PAL_ABYSS_CLOTH,
        fang=PAL_AMETHYST_GEM, emissive=EMIS_TWILIGHT, emissive_left=EMIS_THUNDER,
        blade_metal=CAT_SILVER_BLADE, dual_phase_split=True,
        talisman_bg=(48, 38, 72), talisman_ink=(184, 114, 248),
        features={"feat_talisman_streamers": True, "feat_arcane_cannons": True},
    ),
    VariantSpec(
        "prop_bagua_node", "八卦生门阵眼", "mob_floating_construct", "eastern", "prop", "light",
        surface="stone", primary=CAT_JADE_LAMELLAR, under=CAT_EAST_UNDER, trim=CAT_AGED_BRONZE,
        cloth=CAT_EAST_BROCADE, fang=PAL_JADE_CRYSTAL, emissive=EMIS_HOLY_SUN,
        blade_metal=BLADE_JADE_STEEL, verdigris_trim=True,
        talisman_bg=(232, 208, 138), talisman_ink=(196, 46, 38),
        features={"feat_talisman_streamers": True, "feat_arcane_cannons": False},
    ),
    VariantSpec(
        "prop_holy_flame_pillar", "圣火符文柱", "mob_floating_construct", "western", "prop", "fire",
        surface="stone", primary=CAT_DARK_STEEL, under=CAT_UNDER_IRON, trim=CAT_ANTIQUE_GOLD,
        cloth=CAT_CRIMSON_CLOTH, fang=CAT_CHARRED_ASH, emissive=CAT_EMBER,
        blade_metal=CAT_SILVER_BLADE,
        features={"feat_talisman_streamers": False, "feat_arcane_cannons": False},
    ),
    VariantSpec(
        "prop_taixu_stele", "剑冢残碑", "mob_floating_construct", "eastern", "prop", "physical",
        surface="stone", primary=PAL_GRANITE_STELE, under=CAT_EAST_UNDER, trim=CAT_AGED_BRONZE,
        cloth=CAT_EAST_BROCADE, fang=PAL_CRACKED_BONE, emissive=EMIS_ICE_WRAITH,
        blade_metal=CAT_SILVER_BLADE, verdigris_trim=True,
        features={"feat_talisman_streamers": False, "feat_arcane_cannons": False},
    ),
]

# Archetype default fallback variants (ensure base archetype texture IDs always exist too!)
BASE_ARCHETYPE_DEFAULTS = {
    "mob_agile_small": "mob_goblin_scout",
    "mob_quadruped_beast": "mob_corrupted_wolf",
    "mob_humanoid_fighter": "mob_ashen_fallen_knight",
    "mob_floating_construct": "mob_arcane_golem_minor",
}


# =============================================================================
# 5. Wave 3 Cataclysm Hand-Crafted 32px/block Painter Engine
#    (5-6 Discrete Hue-Shifted Stops, Zero Blur, Zero Baked Keylight, Zero Cross-Culture!)
# =============================================================================

def make_variant_painter(
    spec: VariantSpec,
    baked_ao_key: Dict[Tuple[str, str], Tuple[np.ndarray, np.ndarray]],
) -> Callable[[Cube, str, int, int], Tuple[Image.Image, Image.Image]]:
    pri = spec.primary
    pri_l = spec.primary_left if spec.primary_left is not None else pri
    und = spec.under
    trm = spec.trim
    clt = spec.cloth
    fng = spec.fang
    bld = spec.blade_metal if spec.blade_metal is not None else CAT_SILVER_BLADE
    emis_p = spec.emissive
    emis_pl = spec.emissive_left if spec.emissive_left is not None else emis_p
    is_elite = (spec.tier == "elite")
    is_stele = ("stele" in spec.mob_id)

    def _paint_primary_surface(
        pw: int, ph: int, face: str, pal: np.ndarray, e_pal: np.ndarray, ao: Optional[np.ndarray],
        cube: Cube, use_left: bool = False,
    ) -> Tuple[np.ndarray, np.ndarray]:
        st = cube.style
        lname = cube.name.lower()
        thin_p = bool(st.get("thin_protect", False)) or min(pw, ph) <= 4
        trim_lip = st.get("trim_lip", "")
        seams = st.get("seams", 0)
        emis = new_rgba(pw, ph, (0, 0, 0), 0)

        surf = spec.surface
        if surf == "hybrid_plate":
            surf = "eastern_lamellar" if use_left else "western_plate"

        if surf == "wolf_fur":
            scar = e_pal if ("corrupted" in spec.mob_id or is_elite) and "chest" in lname else None
            return paint_wolf_fur_tufts(pw, ph, pal, ao, face=face, seed_name=cube.name, is_mane=False, scar_emis=scar)

        elif surf == "eastern_lamellar":
            diff = paint_eastern_lamellar(
                pw, ph, pal, trm, ao, face=face, trim_lip=trim_lip, seed_name=cube.name,
            )
            return diff, emis

        elif surf == "bone":
            diff = paint_cracked_bone(
                pw, ph, pal, ao, face=face, seed_name=cube.name,
                ribcage=(spec.skeleton_ribs and lname == "chest_core"),
            )
            if trim_lip and ph >= 4:
                if trim_lip == "top":
                    for x in range(pw):
                        cat_set_px(diff, x, 0, trm[4])
                        cat_set_px(diff, x, 1, trm[2])
                elif trim_lip == "bot":
                    for x in range(pw):
                        cat_set_px(diff, x, ph - 1, trm[0])
                        cat_set_px(diff, x, ph - 2, trm[4])
            return diff, emis

        elif surf == "stone":
            return paint_chiseled_stone(
                pw, ph, pal, trm, e_pal, ao,
                face=face, culture=spec.system, trim_lip=trim_lip, seed_name=cube.name,
            )

        elif surf == "moss_bark":
            diff = paint_wood_bark(
                pw, ph, pal, ao, face=face, is_mossy=True,
                trim_pal=trm, trim_lip=trim_lip, seed_name=cube.name,
            )
            return diff, emis

        elif surf == "cedar_wood":
            diff = paint_wood_bark(
                pw, ph, pal, ao, face=face, is_mossy=False,
                trim_pal=trm, trim_lip=trim_lip, seed_name=cube.name,
            )
            return diff, emis

        elif surf == "hide":
            return paint_creature_hide(
                pw, ph, pal, ao, face=face, is_imp=False,
                trim_pal=trm, trim_lip=trim_lip, seed_name=cube.name,
            )

        elif surf == "imp_hide":
            return paint_creature_hide(
                pw, ph, pal, ao, face=face, is_imp=True,
                emis_pal=e_pal, trim_pal=trm, trim_lip=trim_lip, seed_name=cube.name,
            )

        elif surf == "cloth_armor":
            # Eastern wandering bandit quilted indigo tunic + subtle cloth stitch seams
            diff = paint_forged_plate(
                pw, ph, pal, ao, face=face, seams=max(1, seams), rivets=False,
                diagonal_sheen=False, battle_nicks=False, trim_pal=trm, trim_lip=trim_lip,
                seed_name=cube.name, thin_part=thin_p,
            )
            return diff, emis

        else:
            # Western forged steel / volcanic plate (Boss 1 Cataclysm standard!)
            diff = paint_forged_plate(
                pw, ph, pal, ao, face=face, seams=seams, rivets=(pw >= 8 and ph >= 8),
                diagonal_sheen=True, battle_nicks=(pw >= 10 and ph >= 10),
                trim_pal=trm, trim_lip=trim_lip, seed_name=cube.name, thin_part=thin_p,
            )
            # Volcanic lava seam crack on Hellflame Knight plates
            if "hellflame" in spec.mob_id and face in ("north", "east", "west") and pw >= 8 and ph >= 8 and ("pectoral" in lname or "pauldron_top" in lname or "greave" in lname):
                cy = ph // 2
                for x in range(2, pw - 2):
                    if x % 3 != 0:
                        c = e_pal[4] if x == pw // 2 else e_pal[3]
                        cat_set_px(diff, x, cy, c)
                        cat_set_px(emis, x, cy, c, 215 if x == pw // 2 else 145)
            return diff, emis

    def paint_face(cube: Cube, face: str, pw: int, ph: int) -> Tuple[Image.Image, Image.Image]:
        ao_pair = baked_ao_key.get((cube.uuid, face))
        ao = ao_pair[0] if ao_pair is not None else None

        mat = cube.material
        st = cube.style
        lname = cube.name.lower()
        side_tag = st.get("side_tag", "")
        thin_p = bool(st.get("thin_protect", False)) or min(pw, ph) <= 4

        use_left = False
        if spec.dual_phase_split:
            if side_tag == "left" or lname.startswith("l_") or "_l" in lname or "left" in lname:
                use_left = True
        active_pri = pri_l if use_left else pri
        active_emis = emis_pl if use_left else emis_p
        e_hi = active_emis[-1]
        e_md = active_emis[-2]
        e_lo = active_emis[max(1, len(active_emis) - 3)]

        # ---------------------------------------------------------------------
        # 1. PRIMARY ARMOR / SKIN / FUR / STONE
        # ---------------------------------------------------------------------
        if mat == "armor_primary":
            is_center_split = spec.dual_phase_split and side_tag == "" and not use_left and any(
                k in lname for k in ("chest_core", "helm_brow", "crown_cap", "keel_upper")
            )
            if is_center_split and face in ("north", "south", "up") and pw >= 6:
                d_r, e_r = _paint_primary_surface(pw, ph, face, pri, emis_p, ao, cube, use_left=False)
                d_l, e_l = _paint_primary_surface(pw, ph, face, pri_l, emis_pl, ao, cube, use_left=True)
                diff, emis = apply_jagged_rift_split(d_r, e_r, d_l, e_l, emis_p, emis_pl, face=face, seed_name=cube.name)
            else:
                diff, emis = _paint_primary_surface(pw, ph, face, active_pri, active_emis, ao, cube, use_left=use_left)

            # Culture-accurate Elite glowing sigils on front breastplates & pauldrons (ZERO cross on Eastern/Hybrid!)
            if is_elite and face == "north" and ("pectoral" in lname or "pauldron_top" in lname) and pw >= 8 and ph >= 8:
                cx, cy = pw // 2, ph // 2
                if spec.system == "eastern":
                    if "array_guardian" in spec.mob_id:
                        # Crisp Eastern Bagua Trigram ☲ bars (3 horizontal bars, ZERO Western cross!)
                        for dy in (-2, 0, 2):
                            py = cy + dy
                            if 1 <= py < ph - 1:
                                for dx in (-2, -1, 0, 1, 2):
                                    if dy == 0 and dx == 0:
                                        continue  # Broken Yin center bar!
                                    px = cx + dx
                                    if 1 <= px < pw - 1:
                                        c = e_hi if abs(dx) <= 1 and dy != 0 else e_md
                                        cat_set_px(diff, px, py, c)
                                        cat_set_px(emis, px, py, c, 225 if dy == 0 else 190)
                    else:
                        # Crisp Eastern Hollow Jade Rhombus Seal ◇ (ZERO Western cross!)
                        for dx, dy in ((0, -2), (-1, -1), (1, -1), (-2, 0), (2, 0), (-1, 1), (1, 1), (0, 2)):
                            px, py = cx + dx, cy + dy
                            if 1 <= px < pw - 1 and 1 <= py < ph - 1:
                                c = e_hi if (dx == 0 or dy == 0) else e_md
                                cat_set_px(diff, px, py, c)
                                cat_set_px(emis, px, py, c, 230 if (dx == 0 or dy == 0) else 175)
                elif spec.system == "hybrid":
                    # Diagonal arcane rift shard glyph (NO cross!)
                    for s in (-2, -1, 0, 1, 2):
                        px, py = cx + (s if not use_left else -s) // 2, cy + s
                        if 1 <= px < pw - 1 and 1 <= py < ph - 1:
                            c = e_hi if s == 0 else e_md
                            cat_set_px(diff, px, py, c)
                            cat_set_px(emis, px, py, c, 235 if abs(s) <= 1 else 160)
                else:
                    # Western gothic spear-flame crest
                    for dy in (-2, -1, 0, 1, 2):
                        py = cy + dy
                        if 1 <= py < ph - 1:
                            c = e_hi if dy == 0 else (e_md if abs(dy) == 1 else e_lo)
                            cat_set_px(diff, cx, py, c)
                            cat_set_px(emis, cx, py, c, 235 if abs(dy) <= 1 else 155)
                    for dx in (-1, 1):
                        if 1 <= cx + dx < pw - 1:
                            cat_set_px(diff, cx + dx, cy - 1, e_lo)
                            cat_set_px(emis, cx + dx, cy - 1, e_lo, 145)

            if st.get("rune_band") and ph >= 3 and pw >= 4:
                cy = ph // 2
                for x in range(1, pw - 1, 2):
                    cat_set_px(diff, x, cy, e_md)
                    cat_set_px(emis, x, cy, e_md, 215)

            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 2. RECESSED UNDER-ARMOR / LEATHER STRAPS / WOLF BELLY
        # ---------------------------------------------------------------------
        elif mat == "armor_under":
            emis = new_rgba(pw, ph, (0, 0, 0), 0)
            if spec.surface == "wolf_fur":
                diff, emis = paint_wolf_fur_tufts(pw, ph, und, ao, face=face, seed_name=cube.name, is_mane=False)
            elif "hilt" in lname or "shaft" in lname:
                diff = paint_leather_wrap_1to1(pw, ph, CAT_LEATHER if spec.surface != "cedar_wood" else PAL_UNDER_WARM)
            elif spec.surface == "hide":
                # Rugged hand-stitched goblin leather bracers & harness (clean, zero zebra stripes!)
                l_pal = PAL_UNDER_WARM
                diff = paint_forged_plate(
                    pw, ph, l_pal, ao, face=face, seams=1, rivets=False,
                    diagonal_sheen=False, battle_nicks=False,
                    trim_pal=trm, trim_lip=st.get("trim_lip", ""), seed_name=cube.name, thin_part=thin_p,
                )
                if pw >= 5 and ph >= 6:
                    for y in range(2, ph - 2, 3):
                        for x in range(1, pw - 1):
                            cat_set_px(diff, x, y, l_pal[1])
                            if x % 3 == 1 and y + 1 < ph - 1:
                                cat_set_px(diff, x, y + 1, l_pal[3])
            else:
                diff = paint_forged_plate(
                    pw, ph, und, ao, face=face, seams=max(1, st.get("seams", 1)),
                    rivets=False, diagonal_sheen=False, battle_nicks=False,
                    trim_pal=trm, trim_lip=st.get("trim_lip", ""), seed_name=cube.name, thin_part=thin_p,
                )
                # Subtle woven chainmail pixel pattern on recessed torso/thigh under-armor
                if pw >= 6 and ph >= 6 and spec.surface in ("western_plate", "hybrid_plate", "bone"):
                    for y in range(1, ph - 1, 2):
                        for x in range(1 + (y // 2) % 2, pw - 1, 2):
                            cat_set_px(diff, x, y, und[min(len(und) - 1, 3)])

            if st.get("chest_emblem") and face == "north" and pw >= 10 and ph >= 6:
                cx, cy = pw // 2, ph // 2
                cat_fill_rect(diff, 1, cy, pw - 1, cy + 1, trm[3])
                cat_set_px(diff, cx, cy, e_md)
                cat_set_px(emis, cx, cy, e_md, 210)
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 3. METALLIC S-CURVE TRIM (ANTIQUE GOLD / VERDIGRIS AGED BRONZE / IRON)
        # ---------------------------------------------------------------------
        elif mat == "trim_accent":
            emis = new_rgba(pw, ph, (0, 0, 0), 0)
            diff = paint_metallic_gold(
                pw, ph, trm, ao, face=face,
                verdigris=(spec.verdigris_trim or (spec.dual_phase_split and use_left)),
                seed_name=cube.name,
            )
            if ("clasp" in lname or "belt" in lname) and face == "north" and pw >= 4 and ph >= 4 and is_elite:
                cx, cy = pw // 2, ph // 2
                cat_set_px(diff, cx, cy, e_md)
                cat_set_px(emis, cx, cy, e_md, 220)
            if st.get("emissive_tip") and ph >= 4:
                tip_h = max(2, ph // 3)
                for y in range(tip_h):
                    c = e_hi if y < max(1, tip_h // 2) else e_md
                    cat_fill_rect(diff, 0, y, pw, y + 1, c)
                    cat_fill_rect(emis, 0, y, pw, y + 1, c, 235 if y < max(1, tip_h // 2) else 175)
            if st.get("rune_band") and ph >= 3 and pw >= 4:
                cy = ph // 2
                for x in range(1, pw - 1, 2):
                    cat_set_px(diff, x, cy, e_md)
                    cat_set_px(emis, x, cy, e_md, 220)
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 4. PLEATED BROCADE CAPE / WOLF MANE / EASTERN SILK RIBBONS
        # ---------------------------------------------------------------------
        elif mat == "cloth_cape":
            if spec.surface == "wolf_fur":
                # Shaggy layered wolf ruff / cheek fur / bushy tail!
                diff, emis = paint_wolf_fur_tufts(pw, ph, clt, ao, face=face, seed_name=cube.name, is_mane=True)
                return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

            if ("tassel" in lname or "ribbon" in lname) and spec.ribbon_pal is not None:
                diff, emis = paint_pleated_brocade(
                    pw, ph, spec.ribbon_pal, trm, ao,
                    face=face, style="eastern", heraldry=False, tattered=False,
                )
                return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

            # Strict Cultural Style Routing: Eastern & Hybrid NEVER draw Western cathedral cross!
            cape_style = "western" if spec.system == "western" else "eastern"
            if spec.system == "hybrid":
                # Hybrid uses geometric rift brocade (clean Bayer pleats + split border, NO cross, NO bamboo!)
                diff, emis = paint_pleated_brocade(
                    pw, ph, clt, trm, ao,
                    face=face, style="eastern", heraldry=False, tattered=bool(st.get("tattered", False)),
                )
                if bool(st.get("heraldry", False)) and face in ("north", "south") and pw >= 10 and ph >= 10:
                    cx, cy = pw // 2, ph // 2
                    for dx, dy in ((0, -3), (1, -2), (-1, -2), (2, -1), (-2, -1), (2, 0), (-2, 0), (1, 1), (-1, 1), (0, 2)):
                        px, py = cx + dx, cy + dy
                        if 2 <= px < pw - 2 and 1 <= py < ph - 2:
                            ep = emis_p if dx <= 0 else emis_pl
                            cat_set_px(diff, px, py, ep[-2])
                            cat_set_px(emis, px, py, ep[-2], 200)
                return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

            diff, emis = paint_pleated_brocade(
                pw, ph, clt, trm, ao,
                face=face,
                style=cape_style,
                heraldry=bool(st.get("heraldry", False)),
                tattered=bool(st.get("tattered", False)),
                char_progress=spec.char_cape,
                ember_pal=(emis_p if spec.system == "western" and spec.element == "fire" else None),
                accent_emis=(tuple(int(v) for v in e_md) if (is_elite or spec.system == "eastern") else None),
            )
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 5. FACE / HELM VISOR / EASTERN ONI WAR-MASK / WOLF PREDATOR EYES
        # ---------------------------------------------------------------------
        elif mat == "face_eyes":
            emis = new_rgba(pw, ph, (0, 0, 0), 0)
            if spec.dual_phase_split and face in ("north", "south", "up") and pw >= 6:
                d_r, e_r = _paint_primary_surface(pw, ph, face, pri, emis_p, ao, cube, use_left=False)
                d_l, e_l = _paint_primary_surface(pw, ph, face, pri_l, emis_pl, ao, cube, use_left=True)
                diff, emis = apply_jagged_rift_split(d_r, e_r, d_l, e_l, emis_p, emis_pl, face=face, seed_name=cube.name)
            elif spec.surface == "wolf_fur":
                diff, emis = paint_wolf_fur_tufts(pw, ph, active_pri, ao, face=face, seed_name=cube.name, is_mane=False)
            elif spec.surface == "bone":
                diff = paint_cracked_bone(pw, ph, active_pri, ao, face=face, seed_name=cube.name)
            elif spec.surface == "stone":
                diff, emis = paint_chiseled_stone(pw, ph, active_pri, trm, active_emis, ao, face=face, culture=spec.system, seed_name=cube.name)
            elif spec.surface in ("hide", "imp_hide"):
                diff, emis = paint_creature_hide(pw, ph, active_pri, ao, face=face, is_imp=(spec.surface == "imp_hide"), emis_pal=active_emis, seed_name=cube.name)
            elif spec.surface in ("moss_bark", "cedar_wood"):
                diff = paint_wood_bark(pw, ph, active_pri, ao, face=face, is_mossy=(spec.surface == "moss_bark"), seed_name=cube.name)
            else:
                diff = paint_forged_plate(pw, ph, active_pri, ao, face=face, rivets=False, diagonal_sheen=True, battle_nicks=False, seed_name=cube.name)

            if face == "north" and pw >= 8 and ph >= 6:
                cx = pw // 2
                if st.get("construct_visor"):
                    vy = ph // 2 - 1
                    cat_fill_rect(diff, 2, vy, pw - 2, vy + 3, (12, 13, 22))
                    cat_fill_rect(diff, 2, vy - 1, pw - 2, vy, trm[4])
                    cat_fill_rect(diff, 2, vy + 3, pw - 2, vy + 4, trm[1])
                    for dx in range(-3, 4):
                        ex = cx + dx
                        if 3 <= ex < pw - 3:
                            ep = emis_p if dx < 0 else emis_pl
                            c = ep[-1] if abs(dx) <= 1 else (ep[-2] if abs(dx) == 2 else ep[max(1, len(ep) - 3)])
                            cat_set_px(diff, ex, vy + 1, c)
                            cat_set_px(emis, ex, vy + 1, c, 255 if abs(dx) <= 2 else 185)
                elif st.get("mask_mode"):
                    # Eastern carved wooden/jade spirit mask (Mountain Spirit — cinnabar brow mark!)
                    diff = paint_wood_bark(pw, ph, CAT_JADE_LAMELLAR, ao, face=face, is_mossy=False, seed_name=cube.name)
                    for x in range(pw):
                        cat_set_px(diff, x, 0, CAT_AGED_BRONZE[4])
                        cat_set_px(diff, x, ph - 1, CAT_AGED_BRONZE[1])
                    for y in range(ph):
                        cat_set_px(diff, 0, y, CAT_AGED_BRONZE[3])
                        cat_set_px(diff, pw - 1, y, CAT_AGED_BRONZE[1])
                    # Cinnabar spirit forehead seal
                    cat_set_px(diff, cx, 2, CAT_CINNABAR[3])
                    cat_set_px(diff, cx, 3, CAT_CINNABAR[4])
                    if cx - 1 >= 2:
                        cat_set_px(diff, cx - 1, 3, CAT_CINNABAR[2])
                    if cx + 1 < pw - 2:
                        cat_set_px(diff, cx + 1, 3, CAT_CINNABAR[2])
                    ey = ph // 2
                    for side in (-1, 1):
                        for d in range(2, min(5, pw // 2 - 1)):
                            px = cx + side * d - (1 if side < 0 else 0)
                            py = ey if d <= 3 else ey - 1
                            cat_set_px(diff, px, py - 1, CAT_EAST_UNDER[0])
                            cat_set_px(diff, px, py + 1, CAT_EAST_UNDER[0])
                            c = e_hi if d == 2 else e_md
                            cat_set_px(diff, px, py, c)
                            cat_set_px(emis, px, py, c, 255)
                elif spec.oni_mask:
                    # Exact Approved Eastern Benchmark: Jade-Bronze Oni Demon-General War Mask!
                    ey = max(2, int(ph * 0.42))
                    for x in range(pw):
                        cat_set_px(diff, x, 0, CAT_AGED_BRONZE[4])
                        cat_set_px(diff, x, ph - 1, CAT_AGED_BRONZE[1])
                    for y in range(ph):
                        cat_set_px(diff, 0, y, CAT_AGED_BRONZE[3])
                        cat_set_px(diff, pw - 1, y, CAT_AGED_BRONZE[1])
                    cat_set_px(diff, cx, 1, CAT_CINNABAR[3])
                    cat_set_px(diff, cx, 2, CAT_CINNABAR[4])
                    cat_set_px(diff, cx - 1, 2, CAT_CINNABAR[2])
                    if cx + 1 < pw - 1:
                        cat_set_px(diff, cx + 1, 2, CAT_CINNABAR[2])
                    cat_fill_rect(diff, 1, ey - 1, pw - 1, ey + 2, CAT_EAST_UNDER[0])
                    cat_fill_rect(diff, cx - 1, ey - 1, cx + 1, ey + 3, CAT_AGED_BRONZE[3])
                    for side in (-1, 1):
                        for d in range(2, min(5, pw // 2 - 1)):
                            ex = cx + side * d - (1 if side < 0 else 0)
                            py = ey if d <= 2 else ey - 1
                            c = e_hi if d == 2 else (e_md if d == 3 else e_lo)
                            cat_set_px(diff, ex, py, c)
                            cat_set_px(emis, ex, py, c, 255 if d <= 3 else 190)
                    my = ph - 3
                    cat_fill_rect(diff, 2, my, pw - 2, ph - 1, CAT_EAST_UNDER[0])
                    for fx in (2, pw - 3):
                        cat_set_px(diff, fx, my, CAT_AGED_BRONZE[5])
                        cat_set_px(diff, fx, my + 1, CAT_AGED_BRONZE[3])
                    for gx in range(4, pw - 4, 2):
                        cat_set_px(diff, gx, my + 1, CAT_AGED_BRONZE[2])
                elif st.get("wolf_eyes"):
                    # Fierce predator wolf eyes positioned HIGH on skull above tapered snout!
                    vy = max(1, int(ph * 0.14))
                    vh = max(3, int(ph * 0.28))
                    pad = max(1, pw // 8)
                    ey = vy + vh // 2
                    for side in (-1, 1):
                        ep = emis_p if side < 0 else emis_pl
                        sx0 = cx + 2 if side > 0 else pad
                        sx1 = pw - pad if side > 0 else cx - 2
                        cat_fill_rect(diff, sx0, vy, sx1, vy + vh, (12, 10, 18))
                        for d in range(2, max(4, pw // 2 - pad)):
                            px = cx + side * d - (1 if side < 0 else 0)
                            if pad <= px < pw - pad:
                                py = ey if d <= 3 else max(vy, ey - 1)
                                c = ep[-1] if d == 2 else (ep[-2] if d == 3 else ep[max(1, len(ep) - 3)])
                                cat_set_px(diff, px, py, c)
                                cat_set_px(emis, px, py, c, 255)
                                if d == 2 and py + 1 < vy + vh:
                                    cat_set_px(diff, px, py + 1, ep[-2])
                                    cat_set_px(emis, px, py + 1, ep[-2], 220)
                else:
                    # Crisp recessed visor / eye socket + glowing narrow predator slits
                    vy = max(2, int(ph * 0.36))
                    vh = max(2, int(ph * 0.24))
                    pad = max(1, pw // 7)
                    cat_fill_rect(diff, pad, vy, pw - pad, vy + vh, (12, 11, 20))
                    cat_fill_rect(diff, pad, vy - 1, pw - pad, vy, active_pri[min(len(active_pri) - 1, 4)])
                    # Raised metallic/nasal bridge separating twin eyes
                    bridge_col = trm[3] if (spec.system == "western" and spec.surface == "western_plate") else active_pri[2]
                    cat_fill_rect(diff, cx - 1, vy, cx + 1, vy + vh, bridge_col)
                    ey = vy + vh // 2
                    for side in (-1, 1):
                        ep = emis_p if side < 0 else emis_pl
                        for d in range(1, max(3, pw // 2 - pad)):
                            px = cx + side * d - (1 if side < 0 else 0)
                            if pad + 1 <= px < pw - pad - 1:
                                py = ey if d <= 2 else max(vy, ey - 1)
                                c = ep[-1] if d == 1 else (ep[-2] if d == 2 else ep[max(1, len(ep) - 3)])
                                cat_set_px(diff, px, py, c)
                                cat_set_px(emis, px, py, c, 255)
                    if spec.skeleton_ribs and ph >= 10:
                        my = ph - 3
                        cat_fill_rect(diff, pad + 1, my, pw - pad - 1, ph - 1, (14, 13, 20))
                        for tx in range(pad + 2, pw - pad - 1, 2):
                            cat_set_px(diff, tx, my, fng[-1])
                            cat_set_px(diff, tx, my + 1, fng[-2])
                    elif spec.system == "eastern" and spec.surface in ("eastern_lamellar", "cedar_wood") and ph >= 10:
                        # Subtle Eastern bronze cheek/forehead trim accent
                        cat_set_px(diff, cx, 1, CAT_CINNABAR[3] if "cultivator" in spec.mob_id else trm[4])
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 6. FORGED 1:1 WEAPON BLADE (Double-Bevel Honed Steel + Glowing Fuller)
        # ---------------------------------------------------------------------
        elif mat == "weapon_blade":
            diff, emis = paint_forged_blade_1to1(
                pw, ph, bld,
                glow_pal=active_emis,
                has_fuller=(min(pw, ph) >= 3),
                diagonal_sheen=True,
                edge_nicks=(spec.system == "western"),
                seed_name=cube.name,
            )
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 7. SHIELD & CONSTRUCT WING-PLATES (STRICTLY CULTURE-ISOLATED!)
        # ---------------------------------------------------------------------
        elif mat == "shield_plate":
            diff, emis = paint_shield_or_wing_plate(
                pw, ph, active_pri, trm, active_emis, ao,
                face=face, culture=spec.system, verdigris=spec.verdigris_trim,
                seed_name=cube.name,
                split_pri_l=(pri_l if spec.dual_phase_split else None),
                split_emis_l=(emis_pl if spec.dual_phase_split else None),
                is_stele=is_stele,
            )
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 8. FACETED GEM / CRYSTAL CORE / DUAL-POLARITY RIFT CORE
        # ---------------------------------------------------------------------
        elif mat == "core_emissive":
            is_thin_rod = thin_p or any(k in lname for k in ("rune_bar", "spine", "horn", "keel_tip", "finial"))
            if spec.dual_phase_split and face in ("north", "south") and pw >= 4 and not use_left and side_tag == "":
                d_r, e_r = paint_luminous_faceted_core(pw, ph, emis_p, is_thin_crystal=is_thin_rod, full_glow=True)
                d_l, e_l = paint_luminous_faceted_core(pw, ph, emis_pl, is_thin_crystal=is_thin_rod, full_glow=True)
                diff, emis = apply_jagged_rift_split(
                    d_r, e_r, d_l, e_l, emis_p, emis_pl, face=face, seed_name=cube.name, subtle_seam=False,
                )
            else:
                diff, emis = paint_luminous_faceted_core(pw, ph, active_emis, is_thin_crystal=is_thin_rod, full_glow=True)
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 9. CARVED FANGS / CLAWS / HORNS / CRYSTAL DORSAL SPINES
        # ---------------------------------------------------------------------
        elif mat == "fang_horn":
            emis = new_rgba(pw, ph, (0, 0, 0), 0)
            is_claw_or_fang = any(k in lname for k in ("fang", "claw", "toe"))
            if spec.surface == "wolf_fur" and "tail_seg3" in lname:
                # Smoothly continue shaggy wolf tail fur into a glowing +Z tip cap!
                diff, emis = paint_wolf_fur_tufts(pw, ph, pri, ao, face=face, seed_name=cube.name, is_mane=True)
                if st.get("emissive_tip"):
                    if face == "south":
                        diff, emis = paint_luminous_faceted_core(pw, ph, active_emis, is_thin_crystal=False, full_glow=True)
                    elif face == "up" and ph >= 4:
                        tip = max(2, ph // 3)
                        for y in range(tip):
                            c = e_hi if y < max(1, tip // 2) else e_md
                            cat_fill_rect(diff, 0, y, pw, y + 1, c)
                            cat_fill_rect(emis, 0, y, pw, y + 1, c, 230 if y < max(1, tip // 2) else 170)
                    elif face == "down" and ph >= 4:
                        tip = max(2, ph // 3)
                        for y in range(ph - tip, ph):
                            c = e_hi if y >= ph - max(1, tip // 2) else e_md
                            cat_fill_rect(diff, 0, y, pw, y + 1, c)
                            cat_fill_rect(emis, 0, y, pw, y + 1, c, 230 if y >= ph - max(1, tip // 2) else 170)
                    elif face == "east" and pw >= 4:
                        tip = max(2, pw // 3)
                        for x in range(tip):
                            c = e_hi if x < max(1, tip // 2) else e_md
                            cat_fill_rect(diff, x, 0, x + 1, ph, c)
                            cat_fill_rect(emis, x, 0, x + 1, ph, c, 230 if x < max(1, tip // 2) else 170)
                    elif face == "west" and pw >= 4:
                        tip = max(2, pw // 3)
                        for x in range(pw - tip, pw):
                            c = e_hi if x >= pw - max(1, tip // 2) else e_md
                            cat_fill_rect(diff, x, 0, x + 1, ph, c)
                            cat_fill_rect(emis, x, 0, x + 1, ph, c, 230 if x >= pw - max(1, tip // 2) else 170)
            elif is_claw_or_fang:
                # ALWAYS carved ivory bone for claws, toes, and fangs (never neon purple paws!)
                diff = paint_cracked_bone(pw, ph, PAL_CRACKED_BONE, ao, face=face, seed_name=cube.name)
            elif any(k in spec.mob_id for k in ("alpha_wolf", "dual_warden", "demon_wolf", "mountain_spirit")):
                # Razor-sharp luminous faceted amethyst/jade crystal horns, antlers & dorsal spines!
                diff, emis = paint_luminous_faceted_core(
                    pw, ph, fng, is_thin_crystal=True, full_glow=bool(st.get("emissive_tip", False)),
                )
            else:
                diff = paint_cracked_bone(pw, ph, fng, ao, face=face, seed_name=cube.name)
                if st.get("emissive_tip") and ph >= 4:
                    tip_h = max(2, ph // 3)
                    for y in range(tip_h):
                        c = e_hi if y < max(1, tip_h // 2) else e_md
                        cat_fill_rect(diff, 0, y, pw, y + 1, c)
                        cat_fill_rect(emis, 0, y, pw, y + 1, c, 235 if y < max(1, tip_h // 2) else 165)
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        # ---------------------------------------------------------------------
        # 10. EASTERN DAOIST TALISMAN PAPER (Parchment + Crisp Brushstroke Runes)
        # ---------------------------------------------------------------------
        elif mat == "talisman_paper":
            bg = spec.talisman_bg
            ink = spec.talisman_ink
            diff = new_rgba(pw, ph, bg, 255)
            emis = new_rgba(pw, ph, (0, 0, 0), 0)
            dk = tuple(max(0, c - 58) for c in bg)
            hi = tuple(min(255, c + 18) for c in bg)
            cat_fill_rect(diff, 0, 0, pw, 1, dk)
            cat_fill_rect(diff, 0, ph - 1, pw, ph, dk)
            if pw >= 4:
                cat_fill_rect(diff, 0, 0, 1, ph, hi)
                cat_fill_rect(diff, pw - 1, 0, pw, ph, dk)
            if face in ("north", "south") and pw >= 2 and ph >= 6:
                cx = pw // 2
                for y in range(2, ph - 2):
                    if y % 3 != 0:
                        cat_set_px(diff, cx, y, ink)
                        cat_set_px(emis, cx, y, e_md, 215)
                    if pw >= 4 and (y % 4 == 1):
                        cat_set_px(diff, max(1, cx - 1), y, ink)
                        cat_set_px(diff, min(pw - 2, cx + 1), y, ink)
                        cat_set_px(emis, max(1, cx - 1), y, e_lo, 165)
                        cat_set_px(emis, min(pw - 2, cx + 1), y, e_lo, 165)
            return Image.fromarray(diff, "RGBA"), Image.fromarray(emis, "RGBA")

        diff = paint_forged_plate(pw, ph, active_pri, ao, face=face, seed_name=cube.name, thin_part=thin_p)
        return Image.fromarray(diff, "RGBA"), Image.fromarray(new_rgba(pw, ph, (0, 0, 0), 0), "RGBA")

    return paint_face


# =============================================================================
# 6. Variant-Aware Local Z-Buffer 3D Preview Renderer (Supports Feature Visibility!)
# =============================================================================

def render_variant_view(
    model: MCModel,
    diffuse_img: Image.Image,
    emissive_img: Optional[Image.Image],
    hidden_bones: Optional[Set[str]] = None,
    width: int = 520,
    height: int = 580,
    cam_pos: Tuple[float, float, float] = (34.0, 24.0, -48.0),
    cam_target: Tuple[float, float, float] = (0.0, 17.0, 0.0),
    fov_deg: float = 36.0,
    clip: Optional[AnimationClip] = None,
    anim_t: float = 0.0,
    bg_top: Tuple[int, int, int] = (14, 16, 24),
    bg_bot: Tuple[int, int, int] = (26, 24, 34),
    draw_grid: bool = True,
    draw_player_ref: bool = False,
    silhouette_mode: bool = False,
    title: str = "",
    badge: str = "",
    badge_color: Tuple[int, int, int] = (180, 138, 66),
) -> Image.Image:
    hidden = hidden_bones or set()

    def is_hidden(b: Bone) -> bool:
        cur: Optional[Bone] = b
        while cur is not None:
            if cur.name in hidden:
                return True
            cur = cur.parent
        return False

    diff_arr = np.asarray(diffuse_img.convert("RGBA"), dtype=np.float32)
    emis_arr = (
        np.asarray(emissive_img.convert("RGBA"), dtype=np.float32)
        if emissive_img is not None
        else np.zeros_like(diff_arr)
    )
    tex_h, tex_w, _ = diff_arr.shape
    s = model.tex_scale

    if silhouette_mode:
        color_buf = np.full((height, width, 3), (228, 224, 214), dtype=np.float32)
    else:
        yy = np.linspace(0.0, 1.0, height, dtype=np.float32)[:, None, None]
        bg = np.array(bg_top, dtype=np.float32)[None, None, :] * (1.0 - yy) + np.array(bg_bot, dtype=np.float32)[None, None, :] * yy
        color_buf = np.broadcast_to(bg, (height, width, 3)).copy()
    emis_buf = np.zeros((height, width, 3), dtype=np.float32)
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

    def project_pts(pts: np.ndarray):
        rel = pts - eye[None, :]
        cz = rel @ fwd
        cx_p = rel @ right
        cy_p = rel @ up
        inv_z = 1.0 / np.maximum(cz, 0.5)
        return cx + cx_p * f_len * inv_z, cy - cy_p * f_len * inv_z, cz

    if draw_grid and not silhouette_mode:
        px_grid, py_grid = np.meshgrid(np.arange(width, dtype=np.float32), np.arange(height, dtype=np.float32))
        dx_r = (px_grid - cx) / f_len
        dy_r = (cy - py_grid) / f_len
        ray_y = fwd[1] + dx_r * right[1] + dy_r * up[1]
        valid = ray_y < -1e-4
        t_hit = np.where(valid, -eye[1] / np.where(valid, ray_y, -1.0), 1e9)
        valid &= (t_hit > 0.5) & (t_hit < 300.0)
        if np.any(valid):
            ray_x = fwd[0] + dx_r * right[0] + dy_r * up[0]
            ray_z = fwd[2] + dx_r * right[2] + dy_r * up[2]
            wx = eye[0] + t_hit * ray_x
            wz = eye[2] + t_hit * ray_z
            dist2 = wx * wx + wz * wz
            disk = valid & (dist2 < 46.0 * 46.0)
            if np.any(disk):
                fade = np.clip(1.0 - np.sqrt(dist2) / 46.0, 0.0, 1.0)
                gx = np.abs(((wx + 8.0) % 16.0) - 8.0)
                gz = np.abs(((wz + 8.0) % 16.0) - 8.0)
                line = (gx < 0.35) | (gz < 0.35)
                floor_col = np.zeros((height, width, 3), dtype=np.float32)
                floor_col[..., 0] = 24.0
                floor_col[..., 1] = 26.0
                floor_col[..., 2] = 35.0
                shadow = np.exp(-dist2 / (14.0 * 14.0)) * 0.62
                floor_col *= (1.0 - shadow[..., None])
                floor_col[line] += np.array([16.0, 18.0, 24.0], dtype=np.float32)
                alpha_f = (fade * 0.85)[disk, None]
                color_buf[disk] = color_buf[disk] * (1.0 - alpha_f) + floor_col[disk] * alpha_f
                z_buf[disk] = (t_hit * (fwd[0] * ray_x + fwd[1] * ray_y + fwd[2] * ray_z))[disk]

    key_dir = np.array([0.42, 0.76, -0.49], dtype=np.float64)
    key_dir /= np.linalg.norm(key_dir)
    fill_dir = np.array([-0.68, 0.35, -0.45], dtype=np.float64)
    fill_dir /= np.linalg.norm(fill_dir)
    rim_dir = np.array([-0.22, 0.48, 0.84], dtype=np.float64)
    rim_dir /= np.linalg.norm(rim_dir)

    transforms = model.evaluate_world_transforms(clip=clip, t=anim_t)

    def rasterize_quad(verts_w, normal_w, u0_px, v0_px, pw, ph, double_sided=False, flat_color=None):
        sx, sy, cz = project_pts(verts_w)
        if np.any(cz <= 1.0):
            return
        face_center = verts_w.mean(axis=0)
        ndotv = float(np.dot(normal_w, eye - face_center))
        if ndotv < 0.0:
            if not double_sided:
                return
            normal_eff = -normal_w
        else:
            normal_eff = normal_w

        ndotl = max(0.0, float(np.dot(normal_eff, key_dir)))
        ndotf = max(0.0, float(np.dot(normal_eff, fill_dir)))
        ndotr = max(0.0, float(np.dot(normal_eff, rim_dir)))
        h_ao = 0.88 + 0.12 * np.clip(face_center[1] / 36.0, 0.0, 1.0)
        light_rgb = (
            np.array([0.40, 0.42, 0.50], dtype=np.float32) * h_ao
            + np.array([0.78, 0.75, 0.70], dtype=np.float32) * ndotl
            + np.array([0.24, 0.28, 0.38], dtype=np.float32) * ndotf
            + np.array([0.32, 0.22, 0.18], dtype=np.float32) * (ndotr ** 1.4)
        )

        uvs = np.array([[u0_px, v0_px], [u0_px + pw, v0_px], [u0_px + pw, v0_px + ph], [u0_px, v0_px + ph]], dtype=np.float32)
        inv_z = (1.0 / cz).astype(np.float32)
        u_over_z = uvs[:, 0] * inv_z
        v_over_z = uvs[:, 1] * inv_z

        for i0, i1, i2 in ((0, 1, 2), (0, 2, 3)):
            x0, y0 = sx[i0], sy[i0]
            x1, y1 = sx[i1], sy[i1]
            x2, y2 = sx[i2], sy[i2]
            min_x = max(0, int(math.floor(min(x0, x1, x2))))
            max_x = min(width - 1, int(math.ceil(max(x0, x1, x2))))
            min_y = max(0, int(math.floor(min(y0, y1, y2))))
            max_y = min(height - 1, int(math.ceil(max(y0, y1, y2))))
            if min_x > max_x or min_y > max_y:
                continue
            area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
            if abs(area) < 1e-4:
                continue
            inv_area = 1.0 / area
            xs = np.arange(min_x, max_x + 1, dtype=np.float32)[None, :] + 0.5
            ys = np.arange(min_y, max_y + 1, dtype=np.float32)[:, None] + 0.5
            w0 = ((x1 - xs) * (y2 - ys) - (y1 - ys) * (x2 - xs)) * inv_area
            w1 = ((x2 - xs) * (y0 - ys) - (y2 - ys) * (x0 - xs)) * inv_area
            w2 = 1.0 - w0 - w1
            mask = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
            if not np.any(mask):
                continue
            iz = w0 * inv_z[i0] + w1 * inv_z[i1] + w2 * inv_z[i2]
            z = 1.0 / np.maximum(iz, 1e-6)
            sub_z = z_buf[min_y : max_y + 1, min_x : max_x + 1]
            depth_ok = mask & (z < sub_z)
            if not np.any(depth_ok):
                continue
            if flat_color is not None:
                lit = np.array(flat_color, dtype=np.float32) * (1.0 if silhouette_mode else light_rgb)
                sub_col = color_buf[min_y : max_y + 1, min_x : max_x + 1]
                sub_col[depth_ok] = np.clip(lit, 0.0, 255.0)
                sub_z[depth_ok] = z[depth_ok]
                continue
            u_px = (w0 * u_over_z[i0] + w1 * u_over_z[i1] + w2 * u_over_z[i2]) * z
            v_px = (w0 * v_over_z[i0] + w1 * v_over_z[i1] + w2 * v_over_z[i2]) * z
            iu = np.clip(np.floor(u_px).astype(np.int32), int(u0_px), max(int(u0_px), int(u0_px + pw) - 1))
            iv = np.clip(np.floor(v_px).astype(np.int32), int(v0_px), max(int(v0_px), int(v0_px + ph) - 1))
            iu = np.clip(iu, 0, tex_w - 1)
            iv = np.clip(iv, 0, tex_h - 1)
            sampled_d = diff_arr[iv, iu]
            alpha_ok = depth_ok & (sampled_d[..., 3] >= 128.0)
            if not np.any(alpha_ok):
                continue
            sub_col = color_buf[min_y : max_y + 1, min_x : max_x + 1]
            if silhouette_mode:
                sub_col[alpha_ok] = np.array([22.0, 24.0, 34.0], dtype=np.float32)
                sub_z[alpha_ok] = z[alpha_ok]
                continue
            sampled_e = emis_arr[iv, iu]
            e_alpha = sampled_e[..., 3:4] / 255.0
            lit_rgb = sampled_d[..., :3] * light_rgb[None, None, :]
            final_rgb = lit_rgb * (1.0 - e_alpha) + sampled_e[..., :3] * e_alpha
            sub_emi = emis_buf[min_y : max_y + 1, min_x : max_x + 1]
            sub_col[alpha_ok] = np.clip(final_rgb[alpha_ok], 0.0, 255.0)
            sub_emi[alpha_ok] = (sampled_e[..., :3] * e_alpha)[alpha_ok]
            sub_z[alpha_ok] = z[alpha_ok]

    for bone, cube in model.all_cubes():
        if is_hidden(bone):
            continue
        R, P = transforms[bone.name]
        orig = np.array(bone.origin, dtype=np.float64)
        inf = cube.inflate
        x0, y0, z0 = cube.frm[0] - inf, cube.frm[1] - inf, cube.frm[2] - inf
        x1, y1, z1 = cube.to[0] + inf, cube.to[1] + inf, cube.to[2] + inf
        dx, dy, dz = cube.size
        rects = model.get_face_uv_rects(cube)
        is_plane = (dx == 0) or (dy == 0) or (dz == 0)

        def to_world(pts_local):
            arr = np.array(pts_local, dtype=np.float64) - orig[None, :]
            return (arr @ R.T) + P[None, :]

        face_defs = [
            ("north", [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)], (0.0, 0.0, -1.0)),
            ("south", [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)], (0.0, 0.0, 1.0)),
            ("east",  [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)], (1.0, 0.0, 0.0)),
            ("west",  [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)], (-1.0, 0.0, 0.0)),
            ("up",    [(x1, y1, z1), (x0, y1, z1), (x0, y1, z0), (x1, y1, z0)], (0.0, 1.0, 0.0)),
            ("down",  [(x1, y0, z0), (x0, y0, z0), (x0, y0, z1), (x1, y0, z1)], (0.0, -1.0, 0.0)),
        ]
        for fname, corners, n_local in face_defs:
            if fname not in rects:
                continue
            u0, v0, rw, rh = rects[fname]
            if rw <= 0 or rh <= 0:
                continue
            vw = to_world(corners)
            nw = R @ np.array(n_local, dtype=np.float64)
            n_norm = np.linalg.norm(nw)
            if n_norm > 1e-6:
                nw /= n_norm
            rasterize_quad(vw, nw, u0 * s, v0 * s, rw * s, rh * s, double_sided=is_plane or cube.style.get("double_sided", False))

    if draw_player_ref:
        ref_x = -22.0
        ref_boxes = [
            ((ref_x - 4, 0, -2), (ref_x, 12, 2)),
            ((ref_x, 0, -2), (ref_x + 4, 12, 2)),
            ((ref_x - 4, 12, -2), (ref_x + 4, 24, 2)),
            ((ref_x - 8, 12, -2), (ref_x - 4, 24, 2)),
            ((ref_x + 4, 12, -2), (ref_x + 8, 24, 2)),
            ((ref_x - 4, 24, -4), (ref_x + 4, 32, 4)),
        ]
        ref_col = (140.0, 148.0, 162.0) if silhouette_mode else (92.0, 114.0, 144.0)
        for (bx0, by0, bz0), (bx1, by1, bz1) in ref_boxes:
            for corners, n_l in (
                ([(bx1, by1, bz0), (bx0, by1, bz0), (bx0, by0, bz0), (bx1, by0, bz0)], (0, 0, -1)),
                ([(bx0, by1, bz1), (bx1, by1, bz1), (bx1, by0, bz1), (bx0, by0, bz1)], (0, 0, 1)),
                ([(bx1, by1, bz1), (bx1, by1, bz0), (bx1, by0, bz0), (bx1, by0, bz1)], (1, 0, 0)),
                ([(bx0, by1, bz0), (bx0, by1, bz1), (bx0, by0, bz1), (bx0, by0, bz0)], (-1, 0, 0)),
                ([(bx1, by1, bz1), (bx0, by1, bz1), (bx0, by1, bz0), (bx1, by1, bz0)], (0, 1, 0)),
            ):
                rasterize_quad(np.array(corners, dtype=np.float64), np.array(n_l, dtype=np.float64), 0, 0, 1, 1, flat_color=ref_col)

    if not silhouette_mode and np.any(emis_buf > 1.0):
        e_pil = Image.fromarray(np.clip(emis_buf, 0, 255).astype(np.uint8), mode="RGB")
        bloom1 = np.asarray(e_pil.filter(ImageFilter.GaussianBlur(radius=2.8)), dtype=np.float32)
        bloom2 = np.asarray(e_pil.filter(ImageFilter.GaussianBlur(radius=7.5)), dtype=np.float32)
        color_buf = np.clip(color_buf + bloom1 * 0.55 + bloom2 * 0.28, 0.0, 255.0)

    out_img = Image.fromarray(color_buf.astype(np.uint8), mode="RGB")
    draw = ImageDraw.Draw(out_img)
    if title:
        w_box = min(width - 16, 16 + len(title) * 7 + 16)
        draw.rectangle([(10, 10), (w_box, 32)], fill=(12, 13, 20))
        draw.rectangle([(10, 10), (w_box, 32)], outline=(146, 114, 58), width=1)
        draw.text((18, 15), title, fill=(240, 230, 205))
    if badge:
        bw = len(badge) * 7 + 14
        bx0 = max(10, width - bw - 10)
        draw.rectangle([(bx0, 10), (width - 10, 30)], fill=(18, 16, 26))
        draw.rectangle([(bx0, 10), (width - 10, 30)], outline=badge_color, width=1)
        draw.text((bx0 + 7, 14), badge, fill=badge_color)
    return out_img


# =============================================================================
# 7. Java Code Generators (RpgMobArchetypeAnimations.java & RpgMobArchetypeModels.java)
# =============================================================================

def _f32(v: float) -> str:
    if abs(v) < 1e-6:
        v = 0.0
    s = f"{v:.4f}".rstrip("0").rstrip(".")
    if "." not in s:
        s += ".0"
    return s + "F"


def _deg2rad(deg: float) -> str:
    if abs(deg) < 1e-5:
        return "0.0F"
    return _f32(math.radians(deg))


def generate_animations_java(models: Dict[str, MCModel]) -> str:
    blocks: List[str] = []
    for arch_name, model in models.items():
        prefix = arch_name.replace("mob_", "").upper()
        for clip in model.animations:
            const_name = f"{prefix}_{clip.name.upper()}"
            lines = [f"    public static final AnimationDefinition {const_name} = AnimationDefinition.Builder.withLength({_f32(clip.length)})"]
            if clip.loop == "loop":
                lines.append("        .looping()")
            for bname, channels in clip.tracks.items():
                for ch_name, kfs in channels.items():
                    t_const = {
                        "rotation": "AnimationChannel.Targets.ROTATION",
                        "position": "AnimationChannel.Targets.POSITION",
                        "scale": "AnimationChannel.Targets.SCALE",
                    }[ch_name]
                    lines.append(f'        .addAnimation("{bname}", new AnimationChannel({t_const},')
                    skfs = sorted(kfs, key=lambda k: k.time)
                    for idx, kf in enumerate(skfs):
                        ic = (
                            "AnimationChannel.Interpolations.CATMULLROM"
                            if kf.interpolation == "catmullrom"
                            else "AnimationChannel.Interpolations.LINEAR"
                        )
                        if ch_name == "rotation":
                            ve = f"KeyframeAnimations.degreeVec({_f32(-kf.vec[0])}, {_f32(-kf.vec[1])}, {_f32(kf.vec[2])})"
                        elif ch_name == "position":
                            ve = f"KeyframeAnimations.posVec({_f32(-kf.vec[0])}, {_f32(kf.vec[1])}, {_f32(kf.vec[2])})"
                        else:
                            ve = f"KeyframeAnimations.scaleVec({_f32(kf.vec[0])}, {_f32(kf.vec[1])}, {_f32(kf.vec[2])})"
                        comma = "," if idx < len(skfs) - 1 else ""
                        lines.append(f"            new Keyframe({_f32(kf.time)}, {ve}, {ic}){comma}")
                    lines.append("        ))")
            lines.append("        .build();")
            blocks.append("\n".join(lines))

    return f"""package com.realmbridge.rpg.client.render.mob;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.entity.animation.json.AnimationHolder;
import net.neoforged.neoforge.client.entity.animation.json.AnimationLoader;

/**
 * Generated MC 26.1.2 / NeoForge 26.1.2 Keyframe AnimationDefinitions & F3+T Hot-Reloadable
 * JSON clip bindings for all 4 V1 Mob Archetypes (20 clips total).
 * Hot-reloadable JSON mirrors live at assets/realmbridge/neoforge/animations/entity/mob_&lt;archetype&gt;/&lt;clip&gt;.json.
 */
public final class RpgMobArchetypeAnimations {{
    private RpgMobArchetypeAnimations() {{}}

    /**
     * Resolves a NeoForge hot-reloadable JSON animation clip with seamless fallback to the
     * compiled {{@link AnimationDefinition}}. Automatically re-bakes once when F3+T reloads JSONs.
     */
    public static final class HotReloadableClip {{
        private final ModelPart root;
        private final AnimationHolder holder;
        private final AnimationDefinition fallbackDef;
        private final KeyframeAnimation fallbackBaked;
        private AnimationDefinition cachedDef;
        private KeyframeAnimation cachedBaked;

        public HotReloadableClip(ModelPart root, String archetypeId, String clipName, AnimationDefinition fallbackDef) {{
            this.root = root;
            this.holder = AnimationLoader.INSTANCE.getAnimationHolder(
                Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, archetypeId + "/" + clipName)
            );
            this.fallbackDef = fallbackDef;
            this.fallbackBaked = fallbackDef.bake(root);
        }}

        public KeyframeAnimation resolve() {{
            AnimationDefinition live = this.holder.getOrNull();
            if (live == null) {{
                return this.fallbackBaked;
            }}
            if (live != this.cachedDef) {{
                try {{
                    this.cachedBaked = live.bake(this.root);
                    this.cachedDef = live;
                }} catch (IllegalArgumentException ignored) {{
                    return this.fallbackBaked;
                }}
            }}
            return this.cachedBaked != null ? this.cachedBaked : this.fallbackBaked;
        }}

        public float lengthInSeconds() {{
            AnimationDefinition live = this.holder.getOrNull();
            return live != null ? live.lengthInSeconds() : this.fallbackDef.lengthInSeconds();
        }}
    }}

{chr(10).join(blocks)}
}}
"""


def _emit_layer_body(model: MCModel) -> str:
    lines: List[str] = []

    def visit(bone: Bone, parent_var: str, parent_orig: Tuple[float, float, float]):
        var = bone.name
        ox, oy, oz = bone.origin
        px, py, pz = parent_orig
        if bone.parent is None:
            mc_ox, mc_oy, mc_oz = -ox, 24.0 - oy, oz
        else:
            mc_ox, mc_oy, mc_oz = -(ox - px), -(oy - py), oz - pz
        rx_mc, ry_mc, rz_mc = -bone.rotation[0], -bone.rotation[1], bone.rotation[2]

        lines.append(f"            PartDefinition {var} = {parent_var}.addOrReplaceChild(")
        lines.append(f'                "{bone.name}",')
        lines.append("                CubeListBuilder.create()")
        for c in bone.cubes:
            u, v = c.uv_offset
            dx, dy, dz = c.size
            lx = ox - c.to[0]
            ly = oy - c.to[1]
            lz = c.frm[2] - oz
            if abs(c.inflate) > 1e-5:
                lines.append(
                    f"                    .texOffs({u}, {v}).addBox({_f32(lx)}, {_f32(ly)}, {_f32(lz)}, "
                    f"{_f32(dx)}, {_f32(dy)}, {_f32(dz)}, new CubeDeformation({_f32(c.inflate)}))"
                )
            else:
                lines.append(
                    f"                    .texOffs({u}, {v}).addBox({_f32(lx)}, {_f32(ly)}, {_f32(lz)}, "
                    f"{_f32(dx)}, {_f32(dy)}, {_f32(dz)})"
                )
        if any(abs(r) > 1e-5 for r in (rx_mc, ry_mc, rz_mc)):
            lines.append(
                f"                , PartPose.offsetAndRotation({_f32(mc_ox)}, {_f32(mc_oy)}, {_f32(mc_oz)}, "
                f"{_deg2rad(rx_mc)}, {_deg2rad(ry_mc)}, {_deg2rad(rz_mc)})"
            )
        else:
            lines.append(
                f"                , PartPose.offset({_f32(mc_ox)}, {_f32(mc_oy)}, {_f32(mc_oz)})"
            )
        lines.append("            );")
        for ch in bone.children:
            visit(ch, var, bone.origin)

    visit(model.root, "partDefinition", (0.0, 0.0, 0.0))
    return "\n".join(lines)


def _bone_lookup_expr(model: MCModel, bone_name: str) -> str:
    bmap = model.bone_map()
    chain = []
    cur: Optional[Bone] = bmap[bone_name]
    while cur is not None:
        chain.append(cur.name)
        cur = cur.parent
    chain.reverse()
    return "root" + "".join(f'.getChild("{n}")' for n in chain)


def generate_models_java(models: Dict[str, MCModel]) -> str:
    m_agile = models["mob_agile_small"]
    m_quad = models["mob_quadruped_beast"]
    m_hum = models["mob_humanoid_fighter"]
    m_flt = models["mob_floating_construct"]

    return f"""package com.realmbridge.rpg.client.render.mob;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeAnimations.HotReloadableClip;
import java.util.Locale;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Generated MC 26.1.2 / NeoForge 26.1.2 V1 Reusable Mob Archetype EntityModels (4 Archetypes).
 * All 4 skeletons use 128x128 UV -> 256x256 PNG (32px/block density) and support per-mob
 * toggleable feature bone silhouettes, NeoForge JSON hot-reload animations, and stagger droop.
 * Note: super.setupAnim(state) in MC 26.1.2 automatically resets all ModelPart poses.
 */
public final class RpgMobArchetypeModels {{
    private RpgMobArchetypeModels() {{}}

    public enum Archetype {{
        MOB_AGILE_SMALL("mob_agile_small", 0.42F),
        MOB_QUADRUPED_BEAST("mob_quadruped_beast", 0.62F),
        MOB_HUMANOID_FIGHTER("mob_humanoid_fighter", 0.58F),
        MOB_FLOATING_CONSTRUCT("mob_floating_construct", 0.56F);

        private final String canonicalId;
        private final float shadowRadius;

        Archetype(String canonicalId, float shadowRadius) {{
            this.canonicalId = canonicalId;
            this.shadowRadius = shadowRadius;
        }}

        public String canonicalId() {{
            return this.canonicalId;
        }}

        public float shadowRadius() {{
            return this.shadowRadius;
        }}

        public Identifier defaultTexture() {{
            return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "textures/entity/mob/" + this.canonicalId + ".png");
        }}

        public Identifier defaultEmissiveTexture() {{
            return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "textures/entity/mob/" + this.canonicalId + "_emissive.png");
        }}

        /**
         * Resolves both datapack short IDs ("small_agile", "quadruped", "humanoid", "floating_construct", "prop")
         * and canonical model IDs ("mob_agile_small", "mob_quadruped_beast", "mob_humanoid_fighter", "mob_floating_construct").
         */
        public static Archetype fromId(String id) {{
            if (id == null || id.isBlank()) {{
                return MOB_HUMANOID_FIGHTER;
            }}
            return switch (id.trim().toLowerCase(Locale.ROOT)) {{
                case "small_agile", "agile_small", "mob_agile_small" -> MOB_AGILE_SMALL;
                case "quadruped", "quadruped_beast", "mob_quadruped_beast" -> MOB_QUADRUPED_BEAST;
                case "floating_construct", "construct", "mob_floating_construct", "prop" -> MOB_FLOATING_CONSTRUCT;
                default -> MOB_HUMANOID_FIGHTER;
            }};
        }}
    }}

    public abstract static class ArchetypeModel extends EntityModel<RpgMobArchetypeRenderState> {{
        protected final HotReloadableClip idleClip;
        protected final HotReloadableClip walkClip;
        protected final HotReloadableClip attackClip;
        protected final HotReloadableClip hurtClip;
        protected final HotReloadableClip deathClip;

        protected ArchetypeModel(
            ModelPart root,
            String archetypeId,
            net.minecraft.client.animation.AnimationDefinition idleDef,
            net.minecraft.client.animation.AnimationDefinition walkDef,
            net.minecraft.client.animation.AnimationDefinition attackDef,
            net.minecraft.client.animation.AnimationDefinition hurtDef,
            net.minecraft.client.animation.AnimationDefinition deathDef
        ) {{
            super(root);
            this.idleClip = new HotReloadableClip(root, archetypeId, "idle", idleDef);
            this.walkClip = new HotReloadableClip(root, archetypeId, "walk", walkDef);
            this.attackClip = new HotReloadableClip(root, archetypeId, "attack", attackDef);
            this.hurtClip = new HotReloadableClip(root, archetypeId, "hurt", hurtDef);
            this.deathClip = new HotReloadableClip(root, archetypeId, "death", deathDef);
        }}

        protected void applyStandardLifecycleAnimations(RpgMobArchetypeRenderState state) {{
            if (state.deathState.isStarted()) {{
                this.deathClip.resolve().apply(state.deathState, state.ageInTicks);
                return;
            }}
            if (state.deathTime > 0.0F) {{
                float progress = Mth.clamp(state.deathTime / 20.0F, 0.0F, 1.0F);
                long ms = (long) (progress * this.deathClip.lengthInSeconds() * 1000.0F);
                this.deathClip.resolve().apply(ms, 1.0F);
                return;
            }}

            float idleWeight = Mth.clamp(1.0F - state.walkAnimationSpeed * 1.25F, 0.25F, 1.0F);
            if (state.idleState.isStarted()) {{
                this.idleClip.resolve().apply(state.idleState, state.ageInTicks);
            }} else {{
                this.idleClip.resolve().apply((long) (state.ageInTicks * 50.0F), idleWeight);
            }}

            if (state.walkAnimationSpeed > 0.01F) {{
                this.walkClip.resolve().applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 1.75F, 2.4F);
            }}

            if (state.attackState.isStarted()) {{
                this.attackClip.resolve().apply(state.attackState, state.ageInTicks);
            }} else if (state.attackAnimProgress > 0.001F) {{
                long ms = (long) (Mth.clamp(state.attackAnimProgress, 0.0F, 1.0F) * this.attackClip.lengthInSeconds() * 1000.0F);
                this.attackClip.resolve().apply(ms, 1.0F);
            }}

            if (state.hurtState.isStarted()) {{
                this.hurtClip.resolve().apply(state.hurtState, state.ageInTicks);
            }} else if (state.hurtAnimProgress > 0.001F) {{
                long ms = (long) (Mth.clamp(state.hurtAnimProgress, 0.0F, 1.0F) * this.hurtClip.lengthInSeconds() * 1000.0F);
                this.hurtClip.resolve().apply(ms, 1.0F);
            }}
        }}
    }}

    // =========================================================================
    // 1. MOB_AGILE_SMALL (Goblin Scout / Flame Imp Servant / Mountain Spirit)
    // =========================================================================
    public static final class AgileSmallModel extends ArchetypeModel {{
        public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "mob_agile_small"), "main"
        );

        private final ModelPart torso;
        private final ModelPart head;
        private final ModelPart featHood;
        private final ModelPart featHorns;
        private final ModelPart featMask;
        private final ModelPart weaponDagger;
        private final ModelPart weaponOrb;

        public AgileSmallModel(ModelPart root) {{
            super(
                root,
                "mob_agile_small",
                RpgMobArchetypeAnimations.AGILE_SMALL_IDLE,
                RpgMobArchetypeAnimations.AGILE_SMALL_WALK,
                RpgMobArchetypeAnimations.AGILE_SMALL_ATTACK,
                RpgMobArchetypeAnimations.AGILE_SMALL_HURT,
                RpgMobArchetypeAnimations.AGILE_SMALL_DEATH
            );
            this.torso = {_bone_lookup_expr(m_agile, "torso")};
            this.head = {_bone_lookup_expr(m_agile, "head")};
            this.featHood = {_bone_lookup_expr(m_agile, "feat_hood")};
            this.featHorns = {_bone_lookup_expr(m_agile, "feat_horns")};
            this.featMask = {_bone_lookup_expr(m_agile, "feat_mask")};
            this.weaponDagger = {_bone_lookup_expr(m_agile, "weapon_dagger")};
            this.weaponOrb = {_bone_lookup_expr(m_agile, "weapon_orb")};
        }}

        public static LayerDefinition createBodyLayer() {{
            MeshDefinition meshDefinition = new MeshDefinition();
            PartDefinition partDefinition = meshDefinition.getRoot();
{_emit_layer_body(m_agile)}
            return LayerDefinition.create(meshDefinition, 128, 128);
        }}

        @Override
        public void setupAnim(RpgMobArchetypeRenderState state) {{
            super.setupAnim(state);
            this.applyStandardLifecycleAnimations(state);

            String id = state.mobId != null ? state.mobId : "";
            boolean isImp = id.contains("imp");
            boolean isSpirit = id.contains("mountain_spirit") || id.contains("spirit");
            this.featHood.visible = !isImp && !isSpirit;
            this.featHorns.visible = isImp;
            this.featMask.visible = isSpirit;
            this.weaponDagger.visible = !isImp;
            this.weaponOrb.visible = isImp || isSpirit;

            if (state.deathTime <= 0.0F) {{
                this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.55F;
                this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.45F;
                if (state.staggered) {{
                    this.torso.xRot += 0.32F;
                    this.head.xRot += 0.28F;
                    this.torso.zRot += Mth.sin(state.ageInTicks * 0.22F) * 0.09F;
                }}
            }}
        }}
    }}

    // =========================================================================
    // 2. MOB_QUADRUPED_BEAST (Corrupted Wolf / Demon Wolf / Twilight Alpha Wolf)
    // =========================================================================
    public static final class QuadrupedBeastModel extends ArchetypeModel {{
        public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "mob_quadruped_beast"), "main"
        );

        private final ModelPart neck;
        private final ModelPart head;
        private final ModelPart featBeastHorns;
        private final ModelPart featAlphaCrest;

        public QuadrupedBeastModel(ModelPart root) {{
            super(
                root,
                "mob_quadruped_beast",
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_IDLE,
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_WALK,
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_ATTACK,
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_HURT,
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_DEATH
            );
            this.neck = {_bone_lookup_expr(m_quad, "neck")};
            this.head = {_bone_lookup_expr(m_quad, "head")};
            this.featBeastHorns = {_bone_lookup_expr(m_quad, "feat_beast_horns")};
            this.featAlphaCrest = {_bone_lookup_expr(m_quad, "feat_alpha_crest")};
        }}

        public static LayerDefinition createBodyLayer() {{
            MeshDefinition meshDefinition = new MeshDefinition();
            PartDefinition partDefinition = meshDefinition.getRoot();
{_emit_layer_body(m_quad)}
            return LayerDefinition.create(meshDefinition, 128, 128);
        }}

        @Override
        public void setupAnim(RpgMobArchetypeRenderState state) {{
            super.setupAnim(state);
            this.applyStandardLifecycleAnimations(state);

            String id = state.mobId != null ? state.mobId : "";
            boolean isAlpha = state.eliteTier >= 2 || id.contains("alpha");
            boolean hasHorns = isAlpha || id.contains("demon_wolf");
            this.featAlphaCrest.visible = isAlpha;
            this.featBeastHorns.visible = hasHorns;

            if (state.deathTime <= 0.0F) {{
                this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.55F;
                this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;
                if (state.staggered) {{
                    this.neck.xRot += 0.34F;
                    this.head.zRot += Mth.sin(state.ageInTicks * 0.24F) * 0.11F;
                }}
            }}
        }}
    }}

    // =========================================================================
    // 3. MOB_HUMANOID_FIGHTER (12 Western / Eastern / Hybrid Warriors & Elites)
    // =========================================================================
    public static final class HumanoidFighterModel extends ArchetypeModel {{
        public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "mob_humanoid_fighter"), "main"
        );

        private final ModelPart torso;
        private final ModelPart head;
        private final ModelPart featHelmCrest;
        private final ModelPart featDaoistCrown;
        private final ModelPart featTalismanSeal;
        private final ModelPart weaponGreatsword;
        private final ModelPart weaponJian;
        private final ModelPart weaponStaffBow;
        private final ModelPart offhandShield;
        private final ModelPart offhandFocus;

        public HumanoidFighterModel(ModelPart root) {{
            super(
                root,
                "mob_humanoid_fighter",
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_IDLE,
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_WALK,
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_ATTACK,
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_HURT,
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_DEATH
            );
            this.torso = {_bone_lookup_expr(m_hum, "torso")};
            this.head = {_bone_lookup_expr(m_hum, "head")};
            this.featHelmCrest = {_bone_lookup_expr(m_hum, "feat_helm_crest")};
            this.featDaoistCrown = {_bone_lookup_expr(m_hum, "feat_daoist_crown")};
            this.featTalismanSeal = {_bone_lookup_expr(m_hum, "feat_talisman_seal")};
            this.weaponGreatsword = {_bone_lookup_expr(m_hum, "weapon_greatsword")};
            this.weaponJian = {_bone_lookup_expr(m_hum, "weapon_jian")};
            this.weaponStaffBow = {_bone_lookup_expr(m_hum, "weapon_staff_bow")};
            this.offhandShield = {_bone_lookup_expr(m_hum, "offhand_shield")};
            this.offhandFocus = {_bone_lookup_expr(m_hum, "offhand_focus")};
        }}

        public static LayerDefinition createBodyLayer() {{
            MeshDefinition meshDefinition = new MeshDefinition();
            PartDefinition partDefinition = meshDefinition.getRoot();
{_emit_layer_body(m_hum)}
            return LayerDefinition.create(meshDefinition, 128, 128);
        }}

        @Override
        public void setupAnim(RpgMobArchetypeRenderState state) {{
            super.setupAnim(state);
            this.applyStandardLifecycleAnimations(state);

            String id = state.mobId != null ? state.mobId : "";
            boolean isSkeleton = id.contains("skeleton");
            boolean isBandit = id.contains("bandit");
            boolean isTalismanPuppet = id.contains("talisman_puppet");
            boolean isArrayGuardian = id.contains("array_guardian");
            boolean isInquisitor = id.contains("inquisitor");
            boolean isBambooGeneral = id.contains("bamboo_demon");
            boolean isEasternBlade = id.contains("cultivator") || id.contains("sword_wraith") || id.contains("sword_puppet") || isBambooGeneral || isArrayGuardian;
            boolean isWesternKnight = id.contains("knight") || isInquisitor || id.contains("dual_warden");

            this.featHelmCrest.visible = isWesternKnight;
            this.featTalismanSeal.visible = isTalismanPuppet || isArrayGuardian;
            this.featDaoistCrown.visible = !isWesternKnight && !isSkeleton && !this.featTalismanSeal.visible;

            this.weaponStaffBow.visible = isBandit || isTalismanPuppet;
            this.weaponJian.visible = isEasternBlade && !this.weaponStaffBow.visible;
            this.weaponGreatsword.visible = !this.weaponJian.visible && !this.weaponStaffBow.visible;

            this.offhandFocus.visible = isInquisitor || isTalismanPuppet || isArrayGuardian || isBambooGeneral;
            this.offhandShield.visible = isSkeleton || (isWesternKnight && !isInquisitor);

            if (state.deathTime <= 0.0F) {{
                this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.50F;
                this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;
                if (state.staggered) {{
                    this.torso.xRot += 0.36F;
                    this.head.xRot += 0.30F;
                    this.torso.zRot += Mth.sin(state.ageInTicks * 0.20F) * 0.08F;
                }}
            }}
        }}
    }}

    // =========================================================================
    // 4. MOB_FLOATING_CONSTRUCT (Arcane Golem / Talisman Wisp / Rift Construct)
    // =========================================================================
    public static final class FloatingConstructModel extends ArchetypeModel {{
        public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "mob_floating_construct"), "main"
        );

        private final ModelPart chassis;
        private final ModelPart coreCrystal;
        private final ModelPart ringInner;
        private final ModelPart ringOuter;
        private final ModelPart featTalismanStreamers;
        private final ModelPart featArcaneCannons;

        public FloatingConstructModel(ModelPart root) {{
            super(
                root,
                "mob_floating_construct",
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_IDLE,
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_WALK,
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_ATTACK,
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_HURT,
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_DEATH
            );
            this.chassis = {_bone_lookup_expr(m_flt, "chassis")};
            this.coreCrystal = {_bone_lookup_expr(m_flt, "core_crystal")};
            this.ringInner = {_bone_lookup_expr(m_flt, "ring_inner")};
            this.ringOuter = {_bone_lookup_expr(m_flt, "ring_outer")};
            this.featTalismanStreamers = {_bone_lookup_expr(m_flt, "feat_talisman_streamers")};
            this.featArcaneCannons = {_bone_lookup_expr(m_flt, "feat_arcane_cannons")};
        }}

        public static LayerDefinition createBodyLayer() {{
            MeshDefinition meshDefinition = new MeshDefinition();
            PartDefinition partDefinition = meshDefinition.getRoot();
{_emit_layer_body(m_flt)}
            return LayerDefinition.create(meshDefinition, 128, 128);
        }}

        @Override
        public void setupAnim(RpgMobArchetypeRenderState state) {{
            super.setupAnim(state);
            this.applyStandardLifecycleAnimations(state);

            String id = state.mobId != null ? state.mobId : "";
            boolean isWisp = id.contains("talisman_wisp") || id.contains("bagua");
            boolean isVoid = id.contains("rift_void");
            boolean isArcane = id.contains("arcane_golem");
            this.featTalismanStreamers.visible = isWisp || isVoid;
            this.featArcaneCannons.visible = isArcane || isVoid;

            if (state.deathTime <= 0.0F) {{
                // Smooth World-Tick driven procedural spin (pauses cleanly in singleplayer Esc!)
                float speedMul = state.staggered ? 0.20F : (state.attackAnimProgress > 0.05F ? 2.4F : 1.0F);
                this.coreCrystal.yRot += state.ageInTicks * 0.055F * speedMul;
                this.ringInner.yRot -= state.ageInTicks * 0.038F * speedMul;
                this.ringOuter.yRot += state.ageInTicks * 0.022F * speedMul;
                if (state.staggered) {{
                    this.chassis.y += 4.5F;
                    this.chassis.zRot += Mth.sin(state.ageInTicks * 0.25F) * 0.22F;
                }}
            }}
        }}
    }}
}}
"""


# =============================================================================
# 8. Validation, Build Pipeline & High-Res Preview Sheet Assembly
# =============================================================================

def verify_model_integrity(model: MCModel, expect_grounded: bool = True) -> Dict:
    bmap = model.bone_map()
    for clip in model.animations:
        for bname in clip.tracks:
            assert bname in bmap, f"[{model.name}] Animation '{clip.name}' references missing bone '{bname}'"

    transforms = model.evaluate_world_transforms(clip=None, t=0.0)
    min_y, max_y = 1e9, -1e9
    for bone, cube in model.all_cubes():
        R, P = transforms[bone.name]
        orig = np.array(bone.origin, dtype=np.float64)
        for x in (cube.frm[0], cube.to[0]):
            for y in (cube.frm[1], cube.to[1]):
                for z in (cube.frm[2], cube.to[2]):
                    w = R @ (np.array([x, y, z]) - orig) + P
                    min_y = min(min_y, float(w[1]))
                    max_y = max(max_y, float(w[1]))

    if expect_grounded:
        assert abs(min_y) <= 0.65, f"[{model.name}] Not properly grounded: min_y={min_y:.3f}"

    return {
        "bones": len(bmap),
        "cubes": len(model.all_cubes()),
        "min_y": round(min_y, 2),
        "max_y": round(max_y, 2),
        "height_blocks": round((max_y - max(0.0, min_y)) / 16.0, 2),
        "animations": [a.name for a in model.animations],
    }


def hidden_bones_for_variant(spec: VariantSpec) -> Set[str]:
    return {bname for bname, visible in spec.features.items() if not visible}


def compose_grid(tiles: List[Image.Image], cols: int, pad: int = 12, bg=(10, 11, 16), header_text: str = "") -> Image.Image:
    assert tiles, "Empty tile grid"
    tw, th = tiles[0].size
    rows = math.ceil(len(tiles) / cols)
    top_h = 46 if header_text else 0
    W = cols * tw + (cols + 1) * pad
    H = top_h + rows * th + (rows + 1) * pad
    canvas = Image.new("RGB", (W, H), bg)
    draw = ImageDraw.Draw(canvas)
    if header_text:
        draw.rectangle([(0, 0), (W, top_h)], fill=(14, 16, 24))
        draw.line([(0, top_h - 1), (W, top_h - 1)], fill=(176, 134, 62), width=2)
        draw.text((18, 15), header_text, fill=(242, 232, 206))
    for i, tile in enumerate(tiles):
        r, c = divmod(i, cols)
        x = pad + c * (tw + pad)
        y = top_h + pad + r * (th + pad)
        canvas.paste(tile, (x, y))
        draw.rectangle([(x - 1, y - 1), (x + tw, y + th)], outline=(54, 58, 76), width=1)
    return canvas


def main() -> None:
    parser = argparse.ArgumentParser(description="RealmBridge V1 Mob Archetype Builder (Wave 3 Cataclysm Pixel Art)")
    parser.add_argument("--export-code", action="store_true", help="Also regenerate Java models and NeoForge animation JSONs")
    args = parser.parse_args()

    os.makedirs(MOBS_MODEL_DIR, exist_ok=True)
    os.makedirs(PREVIEWS_DIR, exist_ok=True)
    os.makedirs(TEX_OUT_DIR, exist_ok=True)

    # 1. Verify all 24 datapack entity JSONs are represented 1:1
    dp_ids = sorted(
        os.path.splitext(fn)[0]
        for fn in os.listdir(DATAPACK_MOBS_DIR)
        if fn.endswith(".json")
    )
    spec_by_id = {v.mob_id: v for v in VARIANTS}
    missing = [mid for mid in dp_ids if mid not in spec_by_id]
    assert not missing, f"Missing VariantSpec for datapack entities: {missing}"
    print(f"[check] Verified 100% 1:1 match with {len(dp_ids)}/{len(dp_ids)} datapack entity JSONs.")

    # 2. Build all 4 Archetype models (UVs & bones 100% frozen!), bake crevice-only local geometric AO
    models: Dict[str, MCModel] = {
        "mob_agile_small": build_mob_agile_small(),
        "mob_quadruped_beast": build_mob_quadruped_beast(),
        "mob_humanoid_fighter": build_mob_humanoid_fighter(),
        "mob_floating_construct": build_mob_floating_construct(),
    }

    stats: Dict[str, Dict] = {}
    baked_maps: Dict[str, Dict] = {}

    for arch_name, model in models.items():
        uv_max = model.pack_uvs(pad=1)
        st = verify_model_integrity(model, expect_grounded=(arch_name != "mob_floating_construct"))
        st["uv_used"] = f"{uv_max[0]}x{uv_max[1]} / {model.uv_w}x{model.uv_h}"
        stats[arch_name] = st
        print(
            f"[model] {arch_name:24s} | bones={st['bones']:2d} | cubes={st['cubes']:2d} | "
            f"y=[{st['min_y']:.2f}..{st['max_y']:.2f}] ({st['height_blocks']:.2f}b) | UV={st['uv_used']}"
        )
        baked_maps[arch_name] = bake_local_ao_and_keylight(model)

        if args.export_code:
            anim_dir = os.path.join(ANIM_BASE_DIR, arch_name)
            written_anims = model.export_neoforge_animation_jsons(anim_dir)
            print(f"[anim ] {arch_name:24s} -> exported {len(written_anims)} NeoForge JSON clips to {anim_dir}")

    # 3. Generate ALL 24 variant diffuse + emissive 32px/block Cataclysm pixel-art PNGs (+ 4 base fallbacks = 56 PNGs!)
    generated_tex: Dict[str, Tuple[Image.Image, Image.Image]] = {}
    for spec in VARIANTS:
        model = models[spec.archetype]
        painter = make_variant_painter(spec, baked_maps[spec.archetype])
        diff_img, emis_img = model.build_textures(painter)
        generated_tex[spec.mob_id] = (diff_img, emis_img)

        d_path = os.path.join(TEX_OUT_DIR, f"{spec.mob_id}.png")
        e_path = os.path.join(TEX_OUT_DIR, f"{spec.mob_id}_emissive.png")
        diff_img.save(d_path, "PNG")
        emis_img.save(e_path, "PNG")

        e_arr = np.asarray(emis_img)
        glow_px = int((e_arr[..., 3] > 0).sum())
        assert glow_px > 0, f"Variant {spec.mob_id} produced 0 emissive pixels!"

    print(f"[tex  ] Generated {len(VARIANTS)} Cataclysm pixel-art variant pairs ({len(VARIANTS) * 2} PNGs) -> {TEX_OUT_DIR}")

    # Export 4 base archetype fallback PNG pairs AND refresh embedded textures in the 4 .bbmodel files
    for arch_name, default_mob_id in BASE_ARCHETYPE_DEFAULTS.items():
        diff_img, emis_img = generated_tex[default_mob_id]
        diff_img.save(os.path.join(TEX_OUT_DIR, f"{arch_name}.png"), "PNG")
        emis_img.save(os.path.join(TEX_OUT_DIR, f"{arch_name}_emissive.png"), "PNG")
        bb_path = os.path.join(MOBS_MODEL_DIR, f"{arch_name}.bbmodel")
        models[arch_name].export_bbmodel(bb_path, diff_img, emis_img)
        diff_img.save(os.path.join(MOBS_MODEL_DIR, f"{arch_name}.png"), "PNG")
        emis_img.save(os.path.join(MOBS_MODEL_DIR, f"{arch_name}_emissive.png"), "PNG")
    print(f"[bbmod] Updated 4 standard v4.10 .bbmodel files + base fallback PNGs -> {MOBS_MODEL_DIR}")

    # 4. Optional Java regeneration (skipped in Wave 3 texture-only overhaul so Java files stay 100% untouched!)
    if args.export_code:
        os.makedirs(JAVA_OUT_DIR, exist_ok=True)
        anims_java = generate_animations_java(models)
        models_java = generate_models_java(models)
        with open(os.path.join(JAVA_OUT_DIR, "RpgMobArchetypeAnimations.java"), "w", encoding="utf-8") as f:
            f.write(anims_java)
        with open(os.path.join(JAVA_OUT_DIR, "RpgMobArchetypeModels.java"), "w", encoding="utf-8") as f:
            f.write(models_java)
        print(f"[java ] Regenerated RpgMobArchetypeAnimations.java & RpgMobArchetypeModels.java -> {JAVA_OUT_DIR}")

    # 5. Render High-Res Local Z-Buffer Multi-Angle Previews for Visual QA!
    tier_badge_colors = {
        "normal": (180, 190, 210),
        "veteran": (106, 178, 255),
        "elite": (244, 202, 88),
        "prop": (118, 224, 186),
    }

    cam_presets = {
        "mob_agile_small": {
            "front": ((0.0, 15.0, -48.0), (0.0, 13.5, 0.0)),
            "34":    ((32.0, 21.0, -41.0), (0.0, 13.5, 0.0)),
            "back":  ((-26.0, 20.0, 42.0), (0.0, 13.5, 0.0)),
            "scale": ((36.0, 21.0, -54.0), (-8.0, 15.0, 0.0)),
        },
        "mob_quadruped_beast": {
            "front": ((0.0, 15.0, -58.0), (0.0, 12.5, -3.0)),
            "34":    ((50.0, 26.0, -58.0), (0.0, 12.0, -3.0)),
            "back":  ((-40.0, 24.0, 54.0), (0.0, 12.5, 2.0)),
            "scale": ((52.0, 25.0, -64.0), (-8.0, 14.5, -2.0)),
        },
        "mob_humanoid_fighter": {
            "front": ((0.0, 23.0, -70.0), (0.0, 20.5, 0.0)),
            "34":    ((45.0, 29.0, -58.0), (0.0, 20.5, 0.0)),
            "back":  ((-36.0, 27.0, 62.0), (0.0, 20.5, 0.0)),
            "scale": ((48.0, 27.0, -72.0), (-8.0, 20.0, 0.0)),
        },
        "mob_floating_construct": {
            "front": ((0.0, 23.0, -68.0), (0.0, 21.5, 0.0)),
            "34":    ((49.0, 29.0, -64.0), (0.0, 21.5, 0.0)),
            "back":  ((-40.0, 28.0, 64.0), (0.0, 21.5, 0.0)),
            "scale": ((52.0, 27.0, -74.0), (-8.0, 20.5, 0.0)),
        },
    }

    # Per-archetype 6-panel inspection sheets (Front / 45deg / Back / Silhouette+Scale / Variant 2 / Variant 3)
    archetype_sheet_defs = [
        ("archetype_01_agile_small.png", "mob_agile_small", "mob_goblin_scout", ["mob_flame_imp_servant", "mob_mountain_spirit"]),
        ("archetype_02_quadruped_beast.png", "mob_quadruped_beast", "mob_twilight_alpha_wolf", ["mob_corrupted_wolf", "mob_demon_wolf"]),
        ("archetype_03_humanoid_fighter.png", "mob_humanoid_fighter", "mob_blackflame_inquisitor", ["mob_bamboo_demon_general", "mob_rift_dual_warden"]),
        ("archetype_04_floating_construct.png", "mob_floating_construct", "mob_arcane_golem_minor", ["mob_talisman_wisp", "mob_rift_void_construct"]),
    ]

    for fname, arch_name, hero_id, alt_ids in archetype_sheet_defs:
        model = models[arch_name]
        cp = cam_presets[arch_name]
        hero_spec = spec_by_id[hero_id]
        h_diff, h_emis = generated_tex[hero_id]
        h_hid = hidden_bones_for_variant(hero_spec)
        atk_clip = next(a for a in model.animations if a.name == "attack")

        tiles = [
            render_variant_view(model, h_diff, h_emis, h_hid, 440, 480, *cp["front"], title=f"{hero_id} | FRONT"),
            render_variant_view(model, h_diff, h_emis, h_hid, 440, 480, *cp["34"], title=f"{hero_id} | 45-DEG"),
            render_variant_view(model, h_diff, h_emis, h_hid, 440, 480, *cp["back"], title=f"{hero_id} | BACK"),
            render_variant_view(model, h_diff, h_emis, h_hid, 440, 480, *cp["scale"], draw_player_ref=True, silhouette_mode=True, title="SILHOUETTE vs 2.0b PLAYER"),
            render_variant_view(model, h_diff, h_emis, h_hid, 440, 480, *cp["34"], clip=atk_clip, anim_t=atk_clip.length * 0.50, title=f"{hero_id} | ATTACK POSE"),
        ]
        for aid in alt_ids:
            aspec = spec_by_id[aid]
            ad, ae = generated_tex[aid]
            tiles.append(
                render_variant_view(
                    model, ad, ae, hidden_bones_for_variant(aspec), 440, 480, *cp["34"],
                    title=f"{aid}", badge=f"{aspec.system.upper()} | {aspec.tier.upper()}",
                    badge_color=tier_badge_colors[aspec.tier],
                )
            )
        # Keep 6 clean tiles (3x2) or add scale comparison if 7
        if len(tiles) == 7:
            tiles.append(
                render_variant_view(
                    model, h_diff, h_emis, h_hid, 440, 480, *cp["scale"], draw_player_ref=True,
                    title=f"{hero_id} | SCALE vs PLAYER",
                )
            )
        sheet = compose_grid(
            tiles, cols=4,
            header_text=f"V1 ARCHETYPE QA: {arch_name} | {stats[arch_name]['bones']} bones / {stats[arch_name]['cubes']} cubes | 32px/block ({stats[arch_name]['uv_used']})",
        )
        sheet.save(os.path.join(PREVIEWS_DIR, fname), "PNG")

    # Complete 24-Variant Gallery (6 columns x 4 rows)
    gallery_tiles = []
    for spec in VARIANTS:
        model = models[spec.archetype]
        cp = cam_presets[spec.archetype]
        d_img, e_img = generated_tex[spec.mob_id]
        tile = render_variant_view(
            model, d_img, e_img, hidden_bones_for_variant(spec),
            width=360, height=390,
            cam_pos=cp["34"][0], cam_target=cp["34"][1],
            title=spec.mob_id.replace("mob_", ""),
            badge=f"{spec.tier[:3].upper()}|{spec.element[:4].upper()}",
            badge_color=tier_badge_colors[spec.tier],
        )
        gallery_tiles.append(tile)
    gallery = compose_grid(
        gallery_tiles, cols=6, pad=10,
        header_text="REALMBRIDGE V1 WAVE 3 | ALL 24 CATACLYSM PIXEL-ART MOB & PROP VARIANTS (5/6-STOP DISCRETE, ZERO BLUR)",
    )
    gallery.save(os.path.join(PREVIEWS_DIR, "all_24_variants_gallery.png"), "PNG")

    # Master Overview Sheet (4 Archetype Heroes + Scale Silhouette + Featured Elites/Eastern/Western/Hybrid)
    overview_picks = [
        ("mob_goblin_scout", "34", False, False, "1. AGILE SMALL | Goblin Scout"),
        ("mob_flame_imp_servant", "34", False, False, "1B. AGILE SMALL | Flame Imp"),
        ("mob_mountain_spirit", "34", False, False, "1C. AGILE SMALL | Mountain Spirit"),
        ("mob_twilight_alpha_wolf", "34", False, False, "2. QUADRUPED | Twilight Alpha [ELITE]"),
        ("mob_demon_wolf", "34", False, False, "2B. QUADRUPED | Demon Wolf [EAST]"),
        ("mob_blackflame_inquisitor", "34", False, False, "3. HUMANOID | Blackflame Inquisitor [ELITE]"),
        ("mob_bamboo_demon_general", "34", False, False, "3B. HUMANOID | Bamboo General [ELITE]"),
        ("mob_rift_dual_warden", "34", False, False, "3C. HUMANOID | Rift Dual Warden [HYBRID]"),
        ("mob_array_guardian_puppet", "34", False, False, "3D. HUMANOID | Array Guardian [ELITE]"),
        ("mob_arcane_golem_minor", "34", False, False, "4. CONSTRUCT | Arcane Golem [WEST]"),
        ("mob_talisman_wisp", "34", False, False, "4B. CONSTRUCT | Talisman Wisp [EAST]"),
        ("mob_rift_void_construct", "34", False, False, "4C. CONSTRUCT | Rift Void [HYBRID]"),
    ]
    ov_tiles = []
    for mid, ckey, pref, sil, label in overview_picks:
        spec = spec_by_id[mid]
        model = models[spec.archetype]
        cp = cam_presets[spec.archetype]
        d_img, e_img = generated_tex[mid]
        ov_tiles.append(
            render_variant_view(
                model, d_img, e_img, hidden_bones_for_variant(spec),
                width=420, height=450,
                cam_pos=cp[ckey][0], cam_target=cp[ckey][1],
                draw_player_ref=pref, silhouette_mode=sil,
                title=label,
                badge=f"{spec.system.upper()}",
                badge_color=tier_badge_colors[spec.tier],
            )
        )
    overview = compose_grid(
        ov_tiles, cols=4, pad=12,
        header_text="REALMBRIDGE RPG V1 WAVE 3 | 4 REUSABLE ARCHETYPES & 24 CATACLYSM PIXEL-ART VARIANTS (5/6-STOP, CULTURE-PURE)",
    )
    ov_local_path = os.path.join(PREVIEWS_DIR, "v1_mobs_overview.png")
    overview.save(ov_local_path, "PNG")
    os.makedirs(os.path.dirname(BRAIN_OVERVIEW_PATH), exist_ok=True)
    shutil.copy2(ov_local_path, BRAIN_OVERVIEW_PATH)
    print(f"[prev ] Saved all QA previews to {PREVIEWS_DIR} and copied overview -> {BRAIN_OVERVIEW_PATH}")

    # Write build summary JSON for audit
    summary_path = os.path.join(MOBS_MODEL_DIR, "v1_mobs_manifest.json")
    with open(summary_path, "w", encoding="utf-8") as f:
        json.dump(
            {
                "archetypes": stats,
                "variant_count": len(VARIANTS),
                "variants": [
                    {
                        "id": v.mob_id,
                        "zh_name": v.zh_name,
                        "archetype": v.archetype,
                        "system": v.system,
                        "tier": v.tier,
                        "element": v.element,
                        "diffuse": f"textures/entity/mob/{v.mob_id}.png",
                        "emissive": f"textures/entity/mob/{v.mob_id}_emissive.png",
                        "features": v.features,
                    }
                    for v in VARIANTS
                ],
            },
            f,
            indent=2,
            ensure_ascii=False,
        )
    print(f"[done ] Manifest written to {summary_path}")


if __name__ == "__main__":
    main()
