"""
mc_model_kit.py — Reusable Minecraft 26.1.2 / NeoForge 26.1.2 & Blockbench (.bbmodel) Modeling Kit (v2).

Coordinate convention (Blockbench modded_entity):
  - Entity faces -Z (North).
  - +Y is UP; ground is Y = 0.
  - +X is entity's RIGHT side (sword hand); -X is entity's LEFT side (shield hand).
  - 16 model units = 1 Minecraft block (1:1 world scale).
  - Texture resolution multiplier (default 2x) maps UV space (W, H) -> PNG (2*W, 2*H) = 32px/block!

Transform to Minecraft EntityModel (LayerDefinition / PartPose):
  T(x, y, z) = (-x, 24 - y, +z), det = +1 (proper 180-deg rotation around Z).
  Rotation Euler ZYX mapping: (rx_mc, ry_mc, rz_mc) = (-rx_bb, -ry_bb, +rz_bb).

v2 Upgrades:
  - Full MC 26.1.2 / NeoForge 26.1.2 API parity:
    * net.minecraft.resources.Identifier
    * net.minecraft.client.renderer.rendertype.RenderType & RenderTypes.entityTranslucentEmissive
    * RpgEmissiveLayer using SubmitNodeCollector#order(1).submitModel(...) with dynamic ARGB pulse
    * No redundant manual resetPose() in setupAnim() (built into super.setupAnim in 26.1.2)
    * Explicit state.xxxState.copyFrom(...) contract in extractRenderState()
    * Native NeoForge entity animation JSON exporter (neoforge/animations/entity/<id>/<clip>.json)
  - Headless Blender Cycles GPU payload exporter for true AO/Keylight UV baking & cinematic renders!
"""

from __future__ import annotations

import base64
import io
import json
import math
import os
import uuid
from dataclasses import dataclass, field
from typing import Callable, Dict, List, Optional, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter


def make_uuid(seed_str: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"mcplugins.rpg.v2.{seed_str}"))


def rot_x(deg: float) -> np.ndarray:
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return np.array([[1.0, 0.0, 0.0], [0.0, c, -s], [0.0, s, c]], dtype=np.float64)


def rot_y(deg: float) -> np.ndarray:
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return np.array([[c, 0.0, s], [0.0, 1.0, 0.0], [-s, 0.0, c]], dtype=np.float64)


def rot_z(deg: float) -> np.ndarray:
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return np.array([[c, -s, 0.0], [s, c, 0.0], [0.0, 0.0, 1.0]], dtype=np.float64)


def euler_zyx(rx: float, ry: float, rz: float) -> np.ndarray:
    return rot_z(rz) @ rot_y(ry) @ rot_x(rx)


@dataclass
class Cube:
    name: str
    frm: Tuple[float, float, float]
    to: Tuple[float, float, float]
    inflate: float = 0.0
    material: str = "obsidian_steel"
    style: Dict = field(default_factory=dict)
    color_idx: int = 0
    uv_offset: Tuple[int, int] = (0, 0)
    uuid: str = ""

    @property
    def size(self) -> Tuple[int, int, int]:
        dx = int(round(self.to[0] - self.frm[0]))
        dy = int(round(self.to[1] - self.frm[1]))
        dz = int(round(self.to[2] - self.frm[2]))
        return (dx, dy, dz)

    def uv_box_dims(self) -> Tuple[int, int]:
        dx, dy, dz = self.size
        w = max(1, 2 * dz + 2 * dx)
        h = max(1, dz + dy)
        return (w, h)


@dataclass
class Bone:
    name: str
    origin: Tuple[float, float, float] = (0.0, 0.0, 0.0)
    rotation: Tuple[float, float, float] = (0.0, 0.0, 0.0)
    color_idx: int = 0
    cubes: List[Cube] = field(default_factory=list)
    children: List["Bone"] = field(default_factory=list)
    parent: Optional["Bone"] = field(default=None, repr=False)
    uuid: str = ""

    def add_bone(
        self,
        name: str,
        origin: Tuple[float, float, float],
        rotation: Tuple[float, float, float] = (0.0, 0.0, 0.0),
        color_idx: int = 0,
    ) -> "Bone":
        child = Bone(
            name=name,
            origin=tuple(float(v) for v in origin),
            rotation=tuple(float(v) for v in rotation),
            color_idx=color_idx,
            parent=self,
            uuid=make_uuid(f"bone.{self.uuid}.{name}"),
        )
        self.children.append(child)
        return child

    def add_cube(
        self,
        name: str,
        frm: Tuple[float, float, float],
        to: Tuple[float, float, float],
        material: str = "obsidian_steel",
        inflate: float = 0.0,
        style: Optional[Dict] = None,
        color_idx: int = 0,
        rot: Optional[Tuple[float, float, float]] = None,
        pivot: Optional[Tuple[float, float, float]] = None,
    ) -> Cube:
        dx = to[0] - frm[0]
        dy = to[1] - frm[1]
        dz = to[2] - frm[2]
        assert dx >= 0 and dy >= 0 and dz >= 0, f"Invalid cube {name}: from={frm}, to={to}"
        assert (
            abs(dx - round(dx)) < 1e-5
            and abs(dy - round(dy)) < 1e-5
            and abs(dz - round(dz)) < 1e-5
        ), f"Cube {name} must have integer dimensions for exact Box-UV, got ({dx}, {dy}, {dz})"

        if rot is not None and (abs(rot[0]) > 1e-5 or abs(rot[1]) > 1e-5 or abs(rot[2]) > 1e-5):
            piv = pivot if pivot is not None else (
                (frm[0] + to[0]) * 0.5,
                (frm[1] + to[1]) * 0.5,
                (frm[2] + to[2]) * 0.5,
            )
            sub = self.add_bone(f"{name}_part", origin=piv, rotation=rot, color_idx=color_idx)
            return sub.add_cube(
                name=name,
                frm=frm,
                to=to,
                material=material,
                inflate=inflate,
                style=style,
                color_idx=color_idx,
            )

        cube = Cube(
            name=name,
            frm=tuple(float(v) for v in frm),
            to=tuple(float(v) for v in to),
            inflate=float(inflate),
            material=material,
            style=dict(style) if style else {},
            color_idx=color_idx,
            uuid=make_uuid(f"cube.{self.uuid}.{name}.{len(self.cubes)}"),
        )
        self.cubes.append(cube)
        return cube


@dataclass
class Keyframe:
    time: float
    vec: Tuple[float, float, float]
    interpolation: str = "catmullrom"  # "linear" or "catmullrom"


@dataclass
class AnimationClip:
    name: str
    length: float
    loop: str = "loop"  # "loop", "once", "hold"
    snapping: int = 24
    tracks: Dict[str, Dict[str, List[Keyframe]]] = field(default_factory=dict)

    def add_key(
        self,
        bone: str,
        channel: str,
        time: float,
        vec: Tuple[float, float, float],
        interp: str = "catmullrom",
    ) -> "AnimationClip":
        self.tracks.setdefault(bone, {}).setdefault(channel, []).append(
            Keyframe(time=float(time), vec=tuple(float(v) for v in vec), interpolation=interp)
        )
        return self

    def add_rot(self, bone: str, keys: List[Tuple[float, Tuple[float, float, float]]], interp: str = "catmullrom"):
        for t, v in keys:
            self.add_key(bone, "rotation", t, v, interp)
        return self

    def add_pos(self, bone: str, keys: List[Tuple[float, Tuple[float, float, float]]], interp: str = "catmullrom"):
        for t, v in keys:
            self.add_key(bone, "position", t, v, interp)
        return self

    def add_scale(self, bone: str, keys: List[Tuple[float, Tuple[float, float, float]]], interp: str = "catmullrom"):
        for t, v in keys:
            self.add_key(bone, "scale", t, v, interp)
        return self

    def eval_channel(self, bone: str, channel: str, t: float) -> Tuple[float, float, float]:
        default = (1.0, 1.0, 1.0) if channel == "scale" else (0.0, 0.0, 0.0)
        b_tracks = self.tracks.get(bone)
        if not b_tracks or channel not in b_tracks:
            return default
        kfs = sorted(b_tracks[channel], key=lambda k: k.time)
        if not kfs:
            return default
        if self.loop == "loop" and self.length > 0:
            t = t % self.length
        else:
            t = max(0.0, min(self.length, t))
        if t <= kfs[0].time:
            return kfs[0].vec
        if t >= kfs[-1].time:
            return kfs[-1].vec

        idx = 0
        for i in range(len(kfs) - 1):
            if kfs[i].time <= t <= kfs[i + 1].time:
                idx = i
                break
        k1 = kfs[idx]
        k2 = kfs[idx + 1]
        span = max(1e-6, k2.time - k1.time)
        u = (t - k1.time) / span

        if k1.interpolation == "catmullrom" and len(kfs) >= 2:
            k0 = kfs[max(0, idx - 1)]
            k3 = kfs[min(len(kfs) - 1, idx + 2)]
            p0 = np.array(k0.vec, dtype=np.float64)
            p1 = np.array(k1.vec, dtype=np.float64)
            p2 = np.array(k2.vec, dtype=np.float64)
            p3 = np.array(k3.vec, dtype=np.float64)
            u2 = u * u
            u3 = u2 * u
            val = 0.5 * (
                (2.0 * p1)
                + (-p0 + p2) * u
                + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * u2
                + (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * u3
            )
            return (float(val[0]), float(val[1]), float(val[2]))
        else:
            p1 = np.array(k1.vec, dtype=np.float64)
            p2 = np.array(k2.vec, dtype=np.float64)
            val = p1 * (1.0 - u) + p2 * u
            return (float(val[0]), float(val[1]), float(val[2]))


class MCModel:
    def __init__(self, name: str, uv_w: int = 256, uv_h: int = 256, tex_scale: int = 2):
        self.name = name
        self.uv_w = uv_w
        self.uv_h = uv_h
        self.tex_scale = tex_scale  # 2 -> 32px/block (2x texture density)
        self.root = Bone(name="root", origin=(0.0, 0.0, 0.0), uuid=make_uuid(f"model.{name}.root"))
        self.animations: List[AnimationClip] = []

    def all_bones(self) -> List[Bone]:
        out: List[Bone] = []
        def visit(b: Bone):
            out.append(b)
            for c in b.children:
                visit(c)
        visit(self.root)
        return out

    def bone_map(self) -> Dict[str, Bone]:
        m = {}
        for b in self.all_bones():
            assert b.name not in m, f"Duplicate bone name: {b.name}"
            m[b.name] = b
        return m

    def all_cubes(self) -> List[Tuple[Bone, Cube]]:
        out: List[Tuple[Bone, Cube]] = []
        for b in self.all_bones():
            for c in b.cubes:
                out.append((b, c))
        return out

    def add_animation(self, name: str, length: float, loop: str = "loop") -> AnimationClip:
        clip = AnimationClip(name=name, length=length, loop=loop)
        self.animations.append(clip)
        return clip

    def pack_uvs(self, pad: int = 1) -> Tuple[int, int]:
        """Shelf Box-UV auto-packer with strict zero-overlap verification."""
        items = [(c, c.uv_box_dims()) for _, c in self.all_cubes()]
        items.sort(key=lambda x: (-x[1][1], -x[1][0], x[0].name))

        x, y, row_h = pad, pad, 0
        used_rects: List[Tuple[int, int, int, int, str]] = []
        max_x, max_y = 0, 0

        for cube, (w, h) in items:
            if x + w + pad > self.uv_w:
                x = pad
                y += row_h + pad
                row_h = 0
            if y + h + pad > self.uv_h:
                raise ValueError(
                    f"UV atlas overflow in {self.name}: needed y={y + h + pad} > uv_h={self.uv_h}."
                )
            cube.uv_offset = (x, y)
            used_rects.append((x, y, x + w, y + h, cube.name))
            max_x = max(max_x, x + w)
            max_y = max(max_y, y + h)
            x += w + pad
            row_h = max(row_h, h)

        for i in range(len(used_rects)):
            ax0, ay0, ax1, ay1, an = used_rects[i]
            for j in range(i + 1, len(used_rects)):
                bx0, by0, bx1, by1, bn = used_rects[j]
                if ax0 < bx1 and ax1 > bx0 and ay0 < by1 and ay1 > by0:
                    raise AssertionError(f"UV overlap between {an} and {bn}!")

        return (max_x, max_y)

    def get_face_uv_rects(self, cube: Cube) -> Dict[str, Tuple[int, int, int, int]]:
        u, v = cube.uv_offset
        dx, dy, dz = cube.size
        rects: Dict[str, Tuple[int, int, int, int]] = {}
        if dz > 0 and dy > 0:
            rects["east"] = (u, v + dz, dz, dy)
            rects["west"] = (u + dz + dx, v + dz, dz, dy)
        if dx > 0 and dy > 0:
            rects["north"] = (u + dz, v + dz, dx, dy)
            rects["south"] = (u + 2 * dz + dx, v + dz, dx, dy)
        if dx > 0 and dz > 0:
            rects["up"] = (u + dz, v, dx, dz)
            rects["down"] = (u + dz + dx, v, dx, dz)
        return rects

    def build_textures(
        self,
        face_painter: Callable[[Cube, str, int, int], Tuple[Image.Image, Image.Image]],
    ) -> Tuple[Image.Image, Image.Image]:
        s = self.tex_scale
        diff_img = Image.new("RGBA", (self.uv_w * s, self.uv_h * s), (0, 0, 0, 0))
        emis_img = Image.new("RGBA", (self.uv_w * s, self.uv_h * s), (0, 0, 0, 0))

        for _, cube in self.all_cubes():
            rects = self.get_face_uv_rects(cube)
            for face_name, (u0, v0, rw, rh) in rects.items():
                if rw <= 0 or rh <= 0:
                    continue
                pw, ph = rw * s, rh * s
                d_patch, e_patch = face_painter(cube, face_name, pw, ph)
                assert d_patch.size == (pw, ph), f"Diffuse patch mismatch on {cube.name}.{face_name}"
                assert e_patch.size == (pw, ph), f"Emissive patch mismatch on {cube.name}.{face_name}"
                diff_img.paste(d_patch, (u0 * s, v0 * s))
                emis_img.paste(e_patch, (u0 * s, v0 * s))

        return diff_img, emis_img

    # -------------------------------------------------------------------------
    # Headless Blender Cycles GPU Payload Exporter (Geometry + UVs + Poses)
    # -------------------------------------------------------------------------
    def export_blender_payload(
        self,
        out_json_path: str,
        pose_samples: Optional[List[Tuple[str, Optional[str], float]]] = None,
    ) -> None:
        """
        Exports exact evaluated geometry + Box-UV coordinates for rest pose AND requested
        animation poses so Colab Headless Blender 4.x Cycles GPU can:
          1) Build the exact Box-UV mesh & bake clean AO + directional key-light maps onto (uv_w*s, uv_h*s)
          2) Render cinematic dark-cathedral 3-point + Compositor Glare/Bloom inspection images!
        """
        anim_map = {a.name: a for a in self.animations}

        def build_pose_cubes(clip_name: Optional[str], t: float) -> List[Dict]:
            clip = anim_map[clip_name] if clip_name else None
            transforms = self.evaluate_world_transforms(clip=clip, t=t)
            out_cubes = []
            for bone, cube in self.all_cubes():
                R, P = transforms[bone.name]
                orig = np.array(bone.origin, dtype=np.float64)
                inf = cube.inflate
                x0, y0, z0 = cube.frm[0] - inf, cube.frm[1] - inf, cube.frm[2] - inf
                x1, y1, z1 = cube.to[0] + inf, cube.to[1] + inf, cube.to[2] + inf
                rects = self.get_face_uv_rects(cube)
                dx, dy, dz = cube.size
                is_plane = (dx == 0) or (dy == 0) or (dz == 0)

                def to_w(pts):
                    arr = np.array(pts, dtype=np.float64) - orig[None, :]
                    w = (arr @ R.T) + P[None, :]
                    return [[round(float(v), 5) for v in row] for row in w]

                face_defs = [
                    ("north", [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)]),
                    ("south", [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)]),
                    ("east",  [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)]),
                    ("west",  [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)]),
                    ("up",    [(x1, y1, z1), (x0, y1, z1), (x0, y1, z0), (x1, y1, z0)]),
                    ("down",  [(x1, y0, z0), (x0, y0, z0), (x0, y0, z1), (x1, y0, z1)]),
                ]
                faces_out = []
                for fname, corners in face_defs:
                    if fname not in rects:
                        continue
                    u0, v0, rw, rh = rects[fname]
                    if rw <= 0 or rh <= 0:
                        continue
                    faces_out.append({
                        "face": fname,
                        "verts": to_w(corners),
                        # Normalized UV top-left -> bottom-right in PIL image space (v=0 at top!)
                        "uv_rect": [u0 / self.uv_w, v0 / self.uv_h, (u0 + rw) / self.uv_w, (v0 + rh) / self.uv_h],
                        "px_rect": [u0 * self.tex_scale, v0 * self.tex_scale, rw * self.tex_scale, rh * self.tex_scale],
                    })
                out_cubes.append({
                    "name": cube.name,
                    "bone": bone.name,
                    "material": cube.material,
                    "double_sided": is_plane or bool(cube.style.get("double_sided", False)),
                    "faces": faces_out,
                })
            return out_cubes

        poses_dict = {"rest": build_pose_cubes(None, 0.0)}
        if pose_samples:
            for label, cname, ct in pose_samples:
                poses_dict[label] = build_pose_cubes(cname, ct)

        payload = {
            "name": self.name,
            "uv_w": self.uv_w,
            "uv_h": self.uv_h,
            "tex_scale": self.tex_scale,
            "tex_w": self.uv_w * self.tex_scale,
            "tex_h": self.uv_h * self.tex_scale,
            "poses": poses_dict,
        }
        os.makedirs(os.path.dirname(out_json_path), exist_ok=True)
        with open(out_json_path, "w", encoding="utf-8") as f:
            json.dump(payload, f)

    def export_bbmodel(
        self,
        out_path: str,
        diffuse_img: Image.Image,
        emissive_img: Optional[Image.Image] = None,
    ) -> None:
        """Export a complete Blockbench v4.10 .bbmodel file (modded_entity, box_uv=True)."""
        def encode_png(img: Image.Image) -> str:
            buf = io.BytesIO()
            img.save(buf, format="PNG")
            return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")

        elements = []
        for bone, cube in self.all_cubes():
            u, v = cube.uv_offset
            dx, dy, dz = cube.size
            faces = {
                "north": {"uv": [u + dz, v + dz, u + dz + dx, v + dz + dy], "texture": 0},
                "east": {"uv": [u, v + dz, u + dz, v + dz + dy], "texture": 0},
                "south": {"uv": [u + 2 * dz + dx, v + dz, u + 2 * dz + 2 * dx, v + dz + dy], "texture": 0},
                "west": {"uv": [u + dz + dx, v + dz, u + 2 * dz + dx, v + dz + dy], "texture": 0},
                "up": {"uv": [u + dz + dx, v + dz, u + dz, v], "texture": 0},
                "down": {"uv": [u + dz + 2 * dx, v, u + dz + dx, v + dz], "texture": 0},
            }
            elements.append(
                {
                    "name": cube.name,
                    "box_uv": True,
                    "rescale": False,
                    "locked": False,
                    "light_emission": 0,
                    "render_order": "default",
                    "allow_mirror_modeling": True,
                    "from": [round(c, 4) for c in cube.frm],
                    "to": [round(c, 4) for c in cube.to],
                    "autouv": 0,
                    "color": cube.color_idx,
                    "inflate": round(cube.inflate, 4),
                    "origin": [round(c, 4) for c in bone.origin],
                    "uv_offset": [u, v],
                    "faces": faces,
                    "type": "cube",
                    "uuid": cube.uuid,
                }
            )

        def build_outliner(b: Bone) -> Dict:
            node = {
                "name": b.name,
                "origin": [round(c, 4) for c in b.origin],
                "color": b.color_idx,
                "uuid": b.uuid,
                "export": True,
                "mirror_uv": False,
                "isOpen": True,
                "locked": False,
                "visibility": True,
                "autouv": 0,
                "children": [c.uuid for c in b.cubes] + [build_outliner(ch) for ch in b.children],
            }
            if any(abs(r) > 1e-5 for r in b.rotation):
                node["rotation"] = [round(r, 4) for r in b.rotation]
            return node

        bmap = self.bone_map()
        anims_json = []
        for clip in self.animations:
            animators = {}
            for bname, channels in clip.tracks.items():
                if bname not in bmap:
                    raise KeyError(f"Animation '{clip.name}' references unknown bone '{bname}'")
                buuid = bmap[bname].uuid
                kf_list = []
                for ch_name, kfs in channels.items():
                    for idx, kf in enumerate(sorted(kfs, key=lambda k: k.time)):
                        kf_list.append(
                            {
                                "channel": ch_name,
                                "data_points": [
                                    {
                                        "x": str(round(kf.vec[0], 4)),
                                        "y": str(round(kf.vec[1], 4)),
                                        "z": str(round(kf.vec[2], 4)),
                                    }
                                ],
                                "uuid": make_uuid(f"kf.{clip.name}.{bname}.{ch_name}.{idx}.{kf.time}"),
                                "time": round(kf.time, 4),
                                "color": -1,
                                "interpolation": kf.interpolation,
                            }
                        )
                animators[buuid] = {
                    "name": bname,
                    "type": "bone",
                    "keyframes": kf_list,
                }
            anims_json.append(
                {
                    "uuid": make_uuid(f"anim.{self.name}.{clip.name}"),
                    "name": clip.name,
                    "loop": clip.loop,
                    "override": False,
                    "length": round(clip.length, 4),
                    "snapping": clip.snapping,
                    "selected": False,
                    "saved": True,
                    "path": "",
                    "anim_time_update": "",
                    "blend_weight": "",
                    "start_delay": "",
                    "loop_delay": "",
                    "animators": animators,
                }
            )

        textures = [
            {
                "path": f"{self.name}.png",
                "name": f"{self.name}.png",
                "folder": "entity",
                "namespace": "rpgmod",
                "id": "0",
                "width": diffuse_img.width,
                "height": diffuse_img.height,
                "uv_width": self.uv_w,
                "uv_height": self.uv_h,
                "particle": False,
                "use_as_default": True,
                "layers_enabled": False,
                "sync_to_project": "",
                "render_mode": "default",
                "render_sides": "auto",
                "frame_time": 1,
                "frame_order_type": "loop",
                "frame_order": "",
                "frame_interpolate": False,
                "visible": True,
                "internal": True,
                "saved": True,
                "uuid": make_uuid(f"tex.{self.name}.diffuse"),
                "source": encode_png(diffuse_img),
            }
        ]
        if emissive_img is not None:
            textures.append(
                {
                    "path": f"{self.name}_emissive.png",
                    "name": f"{self.name}_emissive.png",
                    "folder": "entity",
                    "namespace": "rpgmod",
                    "id": "1",
                    "width": emissive_img.width,
                    "height": emissive_img.height,
                    "uv_width": self.uv_w,
                    "uv_height": self.uv_h,
                    "particle": False,
                    "use_as_default": False,
                    "layers_enabled": False,
                    "sync_to_project": "",
                    "render_mode": "emissive",
                    "render_sides": "auto",
                    "frame_time": 1,
                    "frame_order_type": "loop",
                    "frame_order": "",
                    "frame_interpolate": False,
                    "visible": False,
                    "internal": True,
                    "saved": True,
                    "uuid": make_uuid(f"tex.{self.name}.emissive"),
                    "source": encode_png(emissive_img),
                }
            )

        bb = {
            "meta": {
                "format_version": "4.10",
                "model_format": "modded_entity",
                "box_uv": True,
            },
            "name": self.name,
            "model_identifier": self.name,
            "visible_box": [4, 5, 0],
            "variable_placeholders": "",
            "variable_placeholder_buttons": [],
            "timeline_setups": [],
            "unhandled_root_fields": {},
            "resolution": {"width": self.uv_w, "height": self.uv_h},
            "elements": elements,
            "outliner": [build_outliner(self.root)],
            "textures": textures,
            "animations": anims_json,
        }

        os.makedirs(os.path.dirname(out_path), exist_ok=True)
        with open(out_path, "w", encoding="utf-8") as f:
            json.dump(bb, f, indent=2, ensure_ascii=False)

    # -------------------------------------------------------------------------
    # NeoForge 26.1.2 Native Entity Animation JSON Exporter (F3+T Hot-Reload)
    # -------------------------------------------------------------------------
    def export_neoforge_animation_jsons(self, out_dir: str) -> List[str]:
        """
        Exports each animation clip to NeoForge's official JSON schema:
        assets/<modid>/neoforge/animations/entity/<model_name>/<clip>.json
        """
        os.makedirs(out_dir, exist_ok=True)
        bmap = self.bone_map()
        written: List[str] = []

        for clip in self.animations:
            anim_entries = []
            for bname, channels in clip.tracks.items():
                assert bname in bmap, f"Animation '{clip.name}' references unknown bone '{bname}'"
                for ch_name, kfs in channels.items():
                    target_id = {
                        "rotation": "minecraft:rotation",
                        "position": "minecraft:position",
                        "scale": "minecraft:scale",
                    }[ch_name]
                    kf_out = []
                    for kf in sorted(kfs, key=lambda k: k.time):
                        interp_id = (
                            "minecraft:catmullrom"
                            if kf.interpolation == "catmullrom"
                            else "minecraft:linear"
                        )
                        if ch_name == "rotation":
                            # Exact Blockbench -> MC rotation parity: (-rx, -ry, +rz) in degrees
                            vec = [round(-kf.vec[0], 4), round(-kf.vec[1], 4), round(kf.vec[2], 4)]
                        elif ch_name == "position":
                            # MC posVec negates Y relative to Blockbench (+Y up -> -Y down), and X is negated
                            vec = [round(-kf.vec[0], 4), round(kf.vec[1], 4), round(kf.vec[2], 4)]
                        else:
                            vec = [round(kf.vec[0], 4), round(kf.vec[1], 4), round(kf.vec[2], 4)]
                        kf_out.append({
                            "timestamp": round(kf.time, 4),
                            "target": vec,
                            "interpolation": interp_id,
                        })
                    anim_entries.append({
                        "bone": bname,
                        "target": target_id,
                        "keyframes": kf_out,
                    })

            payload = {
                "length": round(clip.length, 4),
                "loop": clip.loop == "loop",
                "animations": anim_entries,
            }
            path = os.path.join(out_dir, f"{clip.name}.json")
            with open(path, "w", encoding="utf-8") as f:
                json.dump(payload, f, indent=2)
            written.append(path)

        return written

    # -------------------------------------------------------------------------
    # World Transform Evaluation
    # -------------------------------------------------------------------------
    def evaluate_world_transforms(
        self, clip: Optional[AnimationClip] = None, t: float = 0.0
    ) -> Dict[str, Tuple[np.ndarray, np.ndarray]]:
        transforms: Dict[str, Tuple[np.ndarray, np.ndarray]] = {}

        def visit(bone: Bone, parent_R: np.ndarray, parent_P: np.ndarray, parent_orig: np.ndarray):
            orig = np.array(bone.origin, dtype=np.float64)
            rel = orig - parent_orig
            anim_pos = np.array(clip.eval_channel(bone.name, "position", t) if clip else (0.0, 0.0, 0.0), dtype=np.float64)
            anim_rot = np.array(clip.eval_channel(bone.name, "rotation", t) if clip else (0.0, 0.0, 0.0), dtype=np.float64)
            anim_scl = np.array(clip.eval_channel(bone.name, "scale", t) if clip else (1.0, 1.0, 1.0), dtype=np.float64)

            world_P = parent_P + parent_R @ (rel + anim_pos)
            total_rot = np.array(bone.rotation, dtype=np.float64) + anim_rot
            local_R = euler_zyx(total_rot[0], total_rot[1], total_rot[2]) @ np.diag(anim_scl)
            world_R = parent_R @ local_R
            transforms[bone.name] = (world_R, world_P)

            for ch in bone.children:
                visit(ch, world_R, world_P, orig)

        visit(self.root, np.eye(3, dtype=np.float64), np.zeros(3, dtype=np.float64), np.zeros(3, dtype=np.float64))
        return transforms

    # -------------------------------------------------------------------------
    # NeoForge 26.1.2 Native Java Exporter (Full 26.1.2 API Compliance!)
    # -------------------------------------------------------------------------
    def export_java_layer_code(
        self,
        package_name: str,
        class_prefix: str,
        mod_id: str,
        render_state_class: str,
        has_head_look: bool = True,
        has_emissive: bool = True,
        emit_shared_emissive_layer: bool = False,
        shadow_radius: float = 1.15,
    ) -> Dict[str, str]:
        """
        Generates strictly MC 26.1.2 / NeoForge 26.1.2 (Java 25) compliant source files:
          - {class_prefix}Model.java (no redundant resetPose(), baked KeyframeAnimations)
          - {class_prefix}Animations.java (exact Blockbench -> MC axis/sign parity)
          - {class_prefix}RenderState.java (LivingEntityRenderState + AnimationStates + emissiveTint)
          - {class_prefix}Renderer.java (RenderTypes + RpgEmissiveLayer + explicit copyFrom hooks)
          - RpgEmissiveLayer.java (optional shared deferred SubmitNodeCollector emissive layer)
        """
        def f32(v: float) -> str:
            if abs(v) < 1e-6:
                v = 0.0
            s = f"{v:.4f}".rstrip("0").rstrip(".")
            if "." not in s:
                s += ".0"
            return s + "F"

        def to_camel(snake: str) -> str:
            parts = snake.split("_")
            return parts[0] + "".join(p.capitalize() for p in parts[1:])

        def deg2rad_str(deg: float) -> str:
            if abs(deg) < 1e-5:
                return "0.0F"
            return f32(math.radians(deg))

        lines_body: List[str] = []

        def emit_bone(bone: Bone, parent_var: str, parent_orig: Tuple[float, float, float]):
            var = bone.name
            ox, oy, oz = bone.origin
            px, py, pz = parent_orig

            if bone.parent is None:
                mc_ox = -ox
                mc_oy = 24.0 - oy
                mc_oz = oz
            else:
                mc_ox = -(ox - px)
                mc_oy = -(oy - py)
                mc_oz = oz - pz

            rx_mc = -bone.rotation[0]
            ry_mc = -bone.rotation[1]
            rz_mc = bone.rotation[2]

            lines_body.append(f"        PartDefinition {var} = {parent_var}.addOrReplaceChild(")
            lines_body.append(f'            "{bone.name}",')
            lines_body.append("            CubeListBuilder.create()")
            for c in bone.cubes:
                u, v = c.uv_offset
                dx, dy, dz = c.size
                lx = ox - c.to[0]
                ly = oy - c.to[1]
                lz = c.frm[2] - oz
                if abs(c.inflate) > 1e-5:
                    lines_body.append(
                        f"                .texOffs({u}, {v}).addBox({f32(lx)}, {f32(ly)}, {f32(lz)}, "
                        f"{f32(dx)}, {f32(dy)}, {f32(dz)}, new CubeDeformation({f32(c.inflate)}))"
                    )
                else:
                    lines_body.append(
                        f"                .texOffs({u}, {v}).addBox({f32(lx)}, {f32(ly)}, {f32(lz)}, "
                        f"{f32(dx)}, {f32(dy)}, {f32(dz)})"
                    )

            if any(abs(r) > 1e-5 for r in (rx_mc, ry_mc, rz_mc)):
                lines_body.append(
                    f"            , PartPose.offsetAndRotation({f32(mc_ox)}, {f32(mc_oy)}, {f32(mc_oz)}, "
                    f"{deg2rad_str(rx_mc)}, {deg2rad_str(ry_mc)}, {deg2rad_str(rz_mc)})"
                )
            else:
                lines_body.append(
                    f"            , PartPose.offset({f32(mc_ox)}, {f32(mc_oy)}, {f32(mc_oz)})"
                )
            lines_body.append("        );")
            lines_body.append("")

            for ch in bone.children:
                emit_bone(ch, var, bone.origin)

        emit_bone(self.root, "partDefinition", (0.0, 0.0, 0.0))

        anim_fields = []
        anim_bakes = []
        anim_apply_lines = []
        state_fields = []
        copy_from_lines = []
        provider_methods = []

        for clip in self.animations:
            const_name = clip.name.upper()
            camel = to_camel(clip.name)
            field_name = f"{camel}Animation"
            anim_fields.append(f"    private final KeyframeAnimation {field_name};")
            anim_bakes.append(f"        this.{field_name} = {class_prefix}Animations.{const_name}.bake(root);")
            if clip.name == "walk":
                anim_apply_lines.append(
                    f"        this.{field_name}.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 1.5F, 2.5F);"
                )
            elif clip.name == "idle":
                state_fields.append("    public final AnimationState idleState = new AnimationState();")
                anim_apply_lines.append(
                    f"        this.{field_name}.apply(state.idleState, state.ageInTicks);"
                )
                copy_from_lines.append("            state.idleState.copyFrom(provider.idleAnimationState());")
                provider_methods.append("        AnimationState idleAnimationState();")
            else:
                state_fields.append(f"    public final AnimationState {camel}State = new AnimationState();")
                anim_apply_lines.append(
                    f"        this.{field_name}.apply(state.{camel}State, state.ageInTicks);"
                )
                copy_from_lines.append(f"            state.{camel}State.copyFrom(provider.{camel}AnimationState());")
                provider_methods.append(f"        AnimationState {camel}AnimationState();")

        bmap = self.bone_map()
        head_lookup_code = ""
        head_field = ""
        head_apply = ""
        if has_head_look and "head" in bmap:
            chain = []
            cur = bmap["head"]
            while cur is not None:
                chain.append(cur.name)
                cur = cur.parent
            chain.reverse()
            lookup = "root" + "".join(f'.getChild("{n}")' for n in chain)
            head_field = "    private final ModelPart head;"
            head_lookup_code = f"        this.head = {lookup};"
            head_apply = (
                "        this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.50F;\n"
                "        this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;"
            )

        # Halo spin overlay if halo bone exists
        halo_field = ""
        halo_lookup = ""
        halo_apply = ""
        if "halo" in bmap:
            chain = []
            cur = bmap["halo"]
            while cur is not None:
                chain.append(cur.name)
                cur = cur.parent
            chain.reverse()
            lookup = "root" + "".join(f'.getChild("{n}")' for n in chain)
            halo_field = "    private final ModelPart halo;"
            halo_lookup = f"        this.halo = {lookup};"
            halo_apply = (
                "        // Subtle procedural halo levitation spin (World-Tick driven for pause parity)\n"
                "        this.halo.zRot += state.ageInTicks * (state.phaseTwoActive ? 0.045F : 0.014F);"
            )

        model_java = f"""package {package_name}.client.model;

import {package_name}.client.animation.{class_prefix}Animations;
import {package_name}.client.renderer.state.{render_state_class};
import net.minecraft.client.animation.KeyframeAnimation;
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
 * Native MC 26.1.2 / NeoForge 26.1.2 EntityModel for {self.name} (v2).
 * UV Space: {self.uv_w}x{self.uv_h} mapped to {self.uv_w * self.tex_scale}x{self.uv_h * self.tex_scale} PNG ({16 * self.tex_scale}px/block).
 * Note: super.setupAnim(state) in MC 26.1.2 resets all ModelPart poses automatically.
 */
public class {class_prefix}Model extends EntityModel<{render_state_class}> {{
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath("{mod_id}", "{self.name}"), "main"
    );

    private final ModelPart root;
{head_field}
{halo_field}
{chr(10).join(anim_fields)}

    public {class_prefix}Model(ModelPart root) {{
        super(root);
        this.root = root.getChild("root");
{head_lookup_code}
{halo_lookup}
{chr(10).join(anim_bakes)}
    }}

    public static LayerDefinition createBodyLayer() {{
        MeshDefinition meshDefinition = new MeshDefinition();
        PartDefinition partDefinition = meshDefinition.getRoot();

{chr(10).join(lines_body)}
        return LayerDefinition.create(meshDefinition, {self.uv_w}, {self.uv_h});
    }}

    @Override
    public void setupAnim({render_state_class} state) {{
        super.setupAnim(state);
{chr(10).join(anim_apply_lines)}
{head_apply}
{halo_apply}
    }}
}}
"""

        anim_blocks = []
        for clip in self.animations:
            const_name = clip.name.upper()
            b_lines = [f"    public static final AnimationDefinition {const_name} = AnimationDefinition.Builder.withLength({f32(clip.length)})"]
            if clip.loop == "loop":
                b_lines.append("        .looping()")
            for bname, channels in clip.tracks.items():
                for ch_name, kfs in channels.items():
                    target_const = {
                        "rotation": "AnimationChannel.Targets.ROTATION",
                        "position": "AnimationChannel.Targets.POSITION",
                        "scale": "AnimationChannel.Targets.SCALE",
                    }[ch_name]
                    b_lines.append(f'        .addAnimation("{bname}", new AnimationChannel({target_const},')
                    sorted_kfs = sorted(kfs, key=lambda k: k.time)
                    for idx, kf in enumerate(sorted_kfs):
                        interp_const = (
                            "AnimationChannel.Interpolations.CATMULLROM"
                            if kf.interpolation == "catmullrom"
                            else "AnimationChannel.Interpolations.LINEAR"
                        )
                        if ch_name == "rotation":
                            vec_expr = f"KeyframeAnimations.degreeVec({f32(-kf.vec[0])}, {f32(-kf.vec[1])}, {f32(kf.vec[2])})"
                        elif ch_name == "position":
                            vec_expr = f"KeyframeAnimations.posVec({f32(-kf.vec[0])}, {f32(kf.vec[1])}, {f32(kf.vec[2])})"
                        else:
                            vec_expr = f"KeyframeAnimations.scaleVec({f32(kf.vec[0])}, {f32(kf.vec[1])}, {f32(kf.vec[2])})"
                        comma = "," if idx < len(sorted_kfs) - 1 else ""
                        b_lines.append(f"            new Keyframe({f32(kf.time)}, {vec_expr}, {interp_const}){comma}")
                    b_lines.append("        ))")
            b_lines.append("        .build();")
            anim_blocks.append("\n".join(b_lines))

        anims_java = f"""package {package_name}.client.animation;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Keyframe AnimationDefinitions for {self.name}.
 * Hot-reloadable JSON mirrors are also exported to neoforge/animations/entity/{self.name}/*.json.
 */
public final class {class_prefix}Animations {{
    private {class_prefix}Animations() {{}}

{chr(10).join(anim_blocks)}
}}
"""

        state_java = f"""package {package_name}.client.renderer.state;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/**
 * Decoupled client RenderState for {self.name} (MC 26.1.2).
 */
public class {render_state_class} extends LivingEntityRenderState {{
    public boolean phaseTwoActive;
    public boolean staggered;
    public float emissivePulse = 1.0F;
    public int emissiveArgbTint = 0xFFFFFFFF;
{chr(10).join(state_fields)}
}}
"""

        emissive_import = ""
        emissive_layer_block = ""
        if has_emissive:
            emissive_import = f"import {package_name}.client.renderer.layer.RpgEmissiveLayer;\n"
            emissive_layer_block = f"""
        this.addLayer(new RpgEmissiveLayer<>(
            this,
            Identifier.fromNamespaceAndPath("{mod_id}", "textures/entity/{self.name}_emissive.png"),
            state -> state.emissiveArgbTint
        ));"""

        renderer_java = f"""package {package_name}.client.renderer;

import {package_name}.client.model.{class_prefix}Model;
{emissive_import}import {package_name}.client.renderer.state.{render_state_class};
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Mob;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Renderer for {self.name} (v2).
 * Zero external skeletal libraries; uses deferred SubmitNodeCollector + RpgEmissiveLayer.
 */
public class {class_prefix}Renderer<T extends Mob> extends LivingEntityRenderer<T, {render_state_class}, {class_prefix}Model> {{
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        "{mod_id}", "textures/entity/{self.name}.png"
    );

    /**
     * Implement on the concrete Boss/Prop entity class to wire zero-allocation AnimationState copying.
     */
    public interface StateProvider {{
        boolean isPhaseTwoActive();
        boolean isStaggered();
{chr(10).join(provider_methods)}
    }}

    public {class_prefix}Renderer(EntityRendererProvider.Context context) {{
        super(context, new {class_prefix}Model(context.bakeLayer({class_prefix}Model.LAYER_LOCATION)), {f32(shadow_radius)});{emissive_layer_block}
    }}

    @Override
    public {render_state_class} createRenderState() {{
        return new {render_state_class}();
    }}

    @Override
    public void extractRenderState(T entity, {render_state_class} state, float partialTick) {{
        super.extractRenderState(entity, state, partialTick);

        if (entity instanceof StateProvider provider) {{
            state.phaseTwoActive = provider.isPhaseTwoActive();
            state.staggered = provider.isStaggered();
{chr(10).join(copy_from_lines)}
        }}

        // World-Tick driven pulse (pauses cleanly in singleplayer Esc pause!)
        float tickAge = entity.tickCount + partialTick;
        float base = state.staggered ? 0.35F : (state.phaseTwoActive ? 0.92F : 0.78F);
        float amp = state.staggered ? 0.08F : (state.phaseTwoActive ? 0.08F : 0.16F);
        float speed = state.phaseTwoActive ? 0.18F : 0.10F;
        state.emissivePulse = Mth.clamp(base + amp * Mth.sin(tickAge * speed), 0.15F, 1.0F);
        int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
        state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);
    }}

    @Override
    public Identifier getTextureLocation({render_state_class} state) {{
        return TEXTURE;
    }}
}}
"""

        out = {
            f"{class_prefix}Model.java": model_java,
            f"{class_prefix}Animations.java": anims_java,
            f"{render_state_class}.java": state_java,
            f"{class_prefix}Renderer.java": renderer_java,
        }

        if emit_shared_emissive_layer:
            out["RpgEmissiveLayer.java"] = f"""package {package_name}.client.renderer.layer;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.ToIntFunction;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Reusable MC 26.1.2 / NeoForge 26.1.2 deferred Emissive RenderLayer.
 * Uses RenderTypes.entityTranslucentEmissive(...) + SubmitNodeCollector#order(1) for
 * dynamic ARGB breathing pulse, Boss phase dimming/brightening, and full Iris/Sodium compatibility.
 */
public class RpgEmissiveLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {{
    private final RenderType emissiveRenderType;
    private final ToIntFunction<S> argbTintSupplier;

    public RpgEmissiveLayer(
        RenderLayerParent<S, M> parent,
        Identifier emissiveTexture,
        ToIntFunction<S> argbTintSupplier
    ) {{
        super(parent);
        this.emissiveRenderType = RenderTypes.entityTranslucentEmissive(emissiveTexture);
        this.argbTintSupplier = argbTintSupplier;
    }}

    public RpgEmissiveLayer(RenderLayerParent<S, M> parent, Identifier emissiveTexture) {{
        this(parent, emissiveTexture, state -> 0xFFFFFFFF);
    }}

    @Override
    public void submit(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        int packedLight,
        S state,
        float yRot,
        float xRot
    ) {{
        if (state.isInvisible) {{
            return;
        }}
        int argbTint = this.argbTintSupplier.applyAsInt(state);
        if ((argbTint >>> 24) == 0) {{
            return;
        }}
        collector.order(1).submitModel(
            this.getParentModel(),
            state,
            poseStack,
            this.emissiveRenderType,
            LightTexture.FULL_BRIGHT,
            OverlayTexture.NO_OVERLAY,
            argbTint,
            null,
            state.outlineColor,
            null
        );
    }}
}}
"""
        return out


# =============================================================================
# Fast Local Textured 3D Preview Renderer (Quick Local Sanity Check)
# =============================================================================

def render_model_view(
    model: MCModel,
    diffuse_img: Image.Image,
    emissive_img: Optional[Image.Image],
    width: int = 720,
    height: int = 860,
    cam_pos: Tuple[float, float, float] = (52.0, 38.0, -76.0),
    cam_target: Tuple[float, float, float] = (0.0, 32.0, 0.0),
    fov_deg: float = 36.0,
    clip: Optional[AnimationClip] = None,
    anim_t: float = 0.0,
    bg_top: Tuple[int, int, int] = (14, 15, 22),
    bg_bot: Tuple[int, int, int] = (28, 22, 28),
    draw_grid: bool = True,
    draw_player_ref: bool = False,
    title: str = "",
) -> Image.Image:
    diff_arr = np.asarray(diffuse_img.convert("RGBA"), dtype=np.float32)
    emis_arr = (
        np.asarray(emissive_img.convert("RGBA"), dtype=np.float32)
        if emissive_img is not None
        else np.zeros_like(diff_arr)
    )
    tex_h, tex_w, _ = diff_arr.shape
    s = model.tex_scale

    yy = np.linspace(0.0, 1.0, height, dtype=np.float32)[:, None, None]
    bg = np.array(bg_top, dtype=np.float32)[None, None, :] * (1.0 - yy) + np.array(bg_bot, dtype=np.float32)[None, None, :] * yy
    color_buf = np.broadcast_to(bg, (height, width, 3)).copy()
    emis_buf = np.zeros((height, width, 3), dtype=np.float32)
    z_buf = np.full((height, width), 1e9, dtype=np.float32)

    eye = np.array(cam_pos, dtype=np.float64)
    tgt = np.array(cam_target, dtype=np.float64)
    fwd = tgt - eye
    fwd /= np.linalg.norm(fwd)
    world_up = np.array([0.0, 1.0, 0.0], dtype=np.float64)
    right = np.cross(fwd, world_up)
    right /= np.linalg.norm(right)
    up = np.cross(right, fwd)

    f_len = (0.5 * height) / math.tan(math.radians(fov_deg * 0.5))
    cx, cy = width * 0.5, height * 0.5

    def project_pts(pts: np.ndarray) -> Tuple[np.ndarray, np.ndarray, np.ndarray]:
        rel = pts - eye[None, :]
        cz = rel @ fwd
        cx_p = rel @ right
        cy_p = rel @ up
        inv_z = 1.0 / np.maximum(cz, 0.5)
        sx = cx + cx_p * f_len * inv_z
        sy = cy - cy_p * f_len * inv_z
        return sx, sy, cz

    if draw_grid:
        px_grid, py_grid = np.meshgrid(
            np.arange(width, dtype=np.float32),
            np.arange(height, dtype=np.float32),
        )
        dx_r = (px_grid - cx) / f_len
        dy_r = (cy - py_grid) / f_len
        ray_y = fwd[1] + dx_r * right[1] + dy_r * up[1]
        valid = ray_y < -1e-4
        t_hit = np.where(valid, -eye[1] / np.where(valid, ray_y, -1.0), 1e9)
        valid &= (t_hit > 0.5) & (t_hit < 350.0)
        if np.any(valid):
            ray_x = fwd[0] + dx_r * right[0] + dy_r * up[0]
            ray_z = fwd[2] + dx_r * right[2] + dy_r * up[2]
            wx = eye[0] + t_hit * ray_x
            wz = eye[2] + t_hit * ray_z
            dist2 = wx * wx + wz * wz
            disk = valid & (dist2 < 84.0 * 84.0)
            if np.any(disk):
                fade = np.clip(1.0 - np.sqrt(dist2) / 84.0, 0.0, 1.0)
                gx = np.abs(((wx + 8.0) % 16.0) - 8.0)
                gz = np.abs(((wz + 8.0) % 16.0) - 8.0)
                line = (gx < 0.35) | (gz < 0.35)
                floor_col = np.zeros((height, width, 3), dtype=np.float32)
                floor_col[..., 0] = 24.0
                floor_col[..., 1] = 24.0
                floor_col[..., 2] = 32.0
                shadow = np.exp(-dist2 / (24.0 * 24.0)) * 0.65
                floor_col *= (1.0 - shadow[..., None])
                floor_col[line] += np.array([16.0, 16.0, 22.0], dtype=np.float32)
                m = disk
                alpha_f = (fade * 0.85)[m, None]
                color_buf[m] = color_buf[m] * (1.0 - alpha_f) + floor_col[m] * alpha_f
                z_hit = t_hit * (fwd[0] * ray_x + fwd[1] * ray_y + fwd[2] * ray_z)
                z_buf[m] = z_hit[m]

    key_dir = np.array([0.42, 0.74, -0.52], dtype=np.float64)
    key_dir /= np.linalg.norm(key_dir)
    fill_dir = np.array([-0.68, 0.35, -0.45], dtype=np.float64)
    fill_dir /= np.linalg.norm(fill_dir)
    rim_dir = np.array([-0.25, 0.52, 0.82], dtype=np.float64)
    rim_dir /= np.linalg.norm(rim_dir)

    transforms = model.evaluate_world_transforms(clip=clip, t=anim_t)

    def rasterize_quad(verts_w, normal_w, u0_px, v0_px, pw, ph, double_sided=False, flat_color=None):
        sx, sy, cz = project_pts(verts_w)
        if np.any(cz <= 1.0):
            return
        face_center = verts_w.mean(axis=0)
        view_dir = eye - face_center
        ndotv = float(np.dot(normal_w, view_dir))
        if ndotv < 0.0:
            if not double_sided:
                return
            normal_eff = -normal_w
        else:
            normal_eff = normal_w

        ndotl = max(0.0, float(np.dot(normal_eff, key_dir)))
        ndotf = max(0.0, float(np.dot(normal_eff, fill_dir)))
        ndotr = max(0.0, float(np.dot(normal_eff, rim_dir)))
        h_ao = 0.86 + 0.14 * np.clip(face_center[1] / 60.0, 0.0, 1.0)
        light_rgb = (
            np.array([0.36, 0.38, 0.48], dtype=np.float32) * h_ao
            + np.array([0.80, 0.76, 0.72], dtype=np.float32) * ndotl
            + np.array([0.24, 0.28, 0.40], dtype=np.float32) * ndotf
            + np.array([0.36, 0.20, 0.14], dtype=np.float32) * (ndotr ** 1.4)
        )

        uvs = np.array(
            [[u0_px, v0_px], [u0_px + pw, v0_px], [u0_px + pw, v0_px + ph], [u0_px, v0_px + ph]],
            dtype=np.float32,
        )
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
                lit = np.array(flat_color, dtype=np.float32) * light_rgb
                sub_col = color_buf[min_y : max_y + 1, min_x : max_x + 1]
                sub_col[depth_ok] = np.clip(lit, 0.0, 255.0)
                sub_z[depth_ok] = z[depth_ok]
                continue
            u_px = (w0 * u_over_z[i0] + w1 * u_over_z[i1] + w2 * u_over_z[i2]) * z
            v_px = (w0 * v_over_z[i0] + w1 * v_over_z[i1] + w2 * v_over_z[i2]) * z
            iu = np.clip(np.floor(u_px).astype(np.int32), int(u0_px), int(u0_px + pw) - 1)
            iv = np.clip(np.floor(v_px).astype(np.int32), int(v0_px), int(v0_px + ph) - 1)
            iu = np.clip(iu, 0, tex_w - 1)
            iv = np.clip(iv, 0, tex_h - 1)
            sampled_d = diff_arr[iv, iu]
            alpha_ok = depth_ok & (sampled_d[..., 3] >= 128.0)
            if not np.any(alpha_ok):
                continue
            sampled_e = emis_arr[iv, iu]
            e_alpha = sampled_e[..., 3:4] / 255.0
            lit_rgb = sampled_d[..., :3] * light_rgb[None, None, :]
            final_rgb = lit_rgb * (1.0 - e_alpha) + sampled_e[..., :3] * e_alpha
            sub_col = color_buf[min_y : max_y + 1, min_x : max_x + 1]
            sub_emi = emis_buf[min_y : max_y + 1, min_x : max_x + 1]
            sub_col[alpha_ok] = np.clip(final_rgb[alpha_ok], 0.0, 255.0)
            sub_emi[alpha_ok] = (sampled_e[..., :3] * e_alpha)[alpha_ok]
            sub_z[alpha_ok] = z[alpha_ok]

    for bone, cube in model.all_cubes():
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
            rasterize_quad(
                vw, nw, u0 * s, v0 * s, rw * s, rh * s,
                double_sided=is_plane or cube.style.get("double_sided", False),
            )

    if draw_player_ref:
        ref_x = -36.0
        ref_boxes = [
            ((ref_x - 4, 0, -2), (ref_x, 12, 2)),
            ((ref_x, 0, -2), (ref_x + 4, 12, 2)),
            ((ref_x - 4, 12, -2), (ref_x + 4, 24, 2)),
            ((ref_x - 8, 12, -2), (ref_x - 4, 24, 2)),
            ((ref_x + 4, 12, -2), (ref_x + 8, 24, 2)),
            ((ref_x - 4, 24, -4), (ref_x + 4, 32, 4)),
        ]
        ref_col = (98.0, 118.0, 148.0)
        for (bx0, by0, bz0), (bx1, by1, bz1) in ref_boxes:
            fdefs = [
                ([(bx1, by1, bz0), (bx0, by1, bz0), (bx0, by0, bz0), (bx1, by0, bz0)], (0, 0, -1)),
                ([(bx0, by1, bz1), (bx1, by1, bz1), (bx1, by0, bz1), (bx0, by0, bz1)], (0, 0, 1)),
                ([(bx1, by1, bz1), (bx1, by1, bz0), (bx1, by0, bz0), (bx1, by0, bz1)], (1, 0, 0)),
                ([(bx0, by1, bz0), (bx0, by1, bz1), (bx0, by0, bz1), (bx0, by0, bz0)], (-1, 0, 0)),
                ([(bx1, by1, bz1), (bx0, by1, bz1), (bx0, by1, bz0), (bx1, by1, bz0)], (0, 1, 0)),
            ]
            for corners, n_l in fdefs:
                rasterize_quad(
                    np.array(corners, dtype=np.float64),
                    np.array(n_l, dtype=np.float64),
                    0, 0, 1, 1, flat_color=ref_col,
                )

    if np.any(emis_buf > 1.0):
        e_pil = Image.fromarray(np.clip(emis_buf, 0, 255).astype(np.uint8), mode="RGB")
        bloom1 = np.asarray(e_pil.filter(ImageFilter.GaussianBlur(radius=3.5)), dtype=np.float32)
        bloom2 = np.asarray(e_pil.filter(ImageFilter.GaussianBlur(radius=10.0)), dtype=np.float32)
        color_buf = np.clip(color_buf + bloom1 * 0.55 + bloom2 * 0.30, 0.0, 255.0)

    out_img = Image.fromarray(color_buf.astype(np.uint8), mode="RGB")
    if title:
        draw = ImageDraw.Draw(out_img)
        w_box = min(width - 12, 20 + len(title) * 8 + 18)
        draw.rectangle([(12, 12), (w_box, 38)], fill=(10, 10, 16))
        draw.rectangle([(12, 12), (w_box, 38)], outline=(156, 112, 46), width=1)
        draw.text((22, 19), title, fill=(238, 224, 198))
    return out_img
