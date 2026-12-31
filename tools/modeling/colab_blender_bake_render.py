"""
colab_blender_bake_render.py — Runs inside Headless Blender 4.2 (Cycles GPU) on Colab! (v2.1)

Two modes controlled by CLI args after `--`:
  1. `--mode bake --payload <json> --out_ao <png> --out_key <png>`
     Builds the exact flat-shaded Box-UV mesh in Blender with guaranteed outward normals
     and double-sided thin-plane separation, then bakes:
       - High-sample (128x16) smooth raytraced Ambient Occlusion via ShaderNodeAmbientOcclusion
         with dual reach (0.38m architectural crevices on solid armor; 0.20m + gentle floor lift
         on thin feathers/cape/crown/halo so delicate geometry never suffers black blocks or rims)
       - Soft, balanced 3-direction studio Key-Light + sky fill diffuse map (128 samples, margin=1px)
     onto the exact (tex_w x tex_h) Box-UV atlas for clean, zero-noise, zero-stairstep compositing.

  2. `--mode render --payload <json> --diffuse <png> --emissive <png> --out_dir <dir> --kind <alkas|pillar>`
     Loads the final quantized 32px/block diffuse & emissive PNGs with Nearest (Closest)
     filtering onto each pose mesh, sets up calibrated dark gothic cathedral 3-point + dual-rim
     Cycles GPU lighting, authentic dark sanctuary flagstone floor, and refined Compositor
     Glare (FOG_GLOW) optical bloom, rendering all cinematic QA inspection views!
"""

import argparse
import json
import math
import os
import sys

import bpy
from mathutils import Vector

# Parse args after '--'
argv = sys.argv
if "--" in argv:
    argv = argv[argv.index("--") + 1 :]
else:
    argv = []

parser = argparse.ArgumentParser()
parser.add_argument("--mode", choices=["bake", "render"], required=True)
parser.add_argument("--payload", required=True)
parser.add_argument("--out_ao", default="")
parser.add_argument("--out_key", default="")
parser.add_argument("--diffuse", default="")
parser.add_argument("--emissive", default="")
parser.add_argument("--out_dir", default="/content/renders")
parser.add_argument("--kind", choices=["alkas", "pillar"], default="alkas")
args = parser.parse_args(argv)

THIN_PART_KEYWORDS = (
    "feather",
    "wing",
    "cape",
    "cloak",
    "tabard",
    "ribbon",
    "tatter",
    "strip",
    "crown",
    "thorn",
    "spike",
    "halo",
    "tasset",
    "plume",
    "banner",
)


def configure_cycles_gpu(samples: int = 128, use_adaptive: bool = False, adaptive_threshold: float = 0.015):
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.samples = samples
    scene.cycles.use_adaptive_sampling = use_adaptive
    if use_adaptive:
        scene.cycles.adaptive_threshold = adaptive_threshold
    scene.cycles.use_denoising = False  # Keep crisp pixel-art edges when baking/rendering voxel textures!
    scene.cycles.max_bounces = 4
    scene.cycles.diffuse_bounces = 2
    scene.cycles.glossy_bounces = 2
    scene.cycles.transparent_max_bounces = 8
    scene.cycles.sample_clamp_indirect = 4.0

    # Try OPTIX / CUDA GPU on Colab
    prefs = bpy.context.preferences.addons["cycles"].preferences
    gpu_enabled = False
    for dev_type in ("OPTIX", "CUDA"):
        try:
            prefs.compute_device_type = dev_type
            prefs.get_devices()
            for d in prefs.devices:
                if d.type == dev_type:
                    d.use = True
                    gpu_enabled = True
            if gpu_enabled:
                scene.cycles.device = "GPU"
                print(f"[Blender] Enabled Cycles GPU via {dev_type} (samples={samples})")
                break
        except Exception:
            pass
    if not gpu_enabled:
        scene.cycles.device = "CPU"
        print(f"[Blender] Falling back to Cycles CPU (samples={samples})")


def clear_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def bb_to_blender(pt):
    """Proper det=+1 rotation: Blockbench (X right, Y up, Z back) -> Blender (-X, +Z_back -> +Y, +Y_up -> +Z), 16u = 1m."""
    return (-pt[0] / 16.0, pt[2] / 16.0, pt[1] / 16.0)


def _is_thin_cube(cube_dict, min_edge_len: float) -> bool:
    if cube_dict.get("double_sided", False):
        return True
    if min_edge_len <= 0.070:  # <= ~1.12 model units thick (1u = 0.0625m)
        return True
    combined = " ".join(
        str(cube_dict.get(k, "")).lower() for k in ("name", "bone", "material")
    )
    return any(kw in combined for kw in THIN_PART_KEYWORDS)


def build_mesh_from_pose(
    pose_cubes,
    name="ModelMesh",
    uv_inset_px=0.0,
    tex_w=512,
    tex_h=512,
    tag_thin_material_slot=False,
):
    """
    Build exact flat-shaded Box-UV mesh with GUARANTEED outward normals!
    Also separates coplanar double-sided zero-thickness planes slightly along their face
    normal to eliminate Cycles ray self-intersection / black patches during bake & render.
    """
    verts = []
    faces = []
    uv_loops = []
    mat_indices = []

    du_in = uv_inset_px / float(tex_w)
    dv_in = uv_inset_px / float(tex_h)

    thin_count = 0
    solid_count = 0

    for c in pose_cubes:
        all_pts = [Vector(bb_to_blender(v)) for f in c["faces"] for v in f["verts"]]
        if not all_pts:
            continue
        cube_center = sum(all_pts, Vector((0.0, 0.0, 0.0))) / len(all_pts)

        # Measure shortest edge length across cube faces (rotation-invariant thickness check)
        min_edge_len = 1e9
        for f in c["faces"]:
            pts = [Vector(bb_to_blender(v)) for v in f["verts"]]
            for i in range(len(pts)):
                elen = (pts[(i + 1) % len(pts)] - pts[i]).length
                if elen > 1e-6 and elen < min_edge_len:
                    min_edge_len = elen

        is_thin = _is_thin_cube(c, min_edge_len)
        mat_slot = 1 if (tag_thin_material_slot and is_thin) else 0
        if is_thin:
            thin_count += 1
        else:
            solid_count += 1

        for f in c["faces"]:
            base_idx = len(verts)
            bpts = [Vector(bb_to_blender(v)) for v in f["verts"]]

            u0, v0, u1, v1 = f["uv_rect"]
            bu0 = u0 + du_in
            bu1 = u1 - du_in
            bv_top = (1.0 - v0) - dv_in
            bv_bot = (1.0 - v1) + dv_in
            # Corner UVs corresponding to verts [0:TL, 1:TR, 2:BR, 3:BL]
            c_uvs = [(bu0, bv_top), (bu1, bv_top), (bu1, bv_bot), (bu0, bv_bot)]

            # Check normal of (0, 3, 2, 1) against (face_center - cube_center)
            fc = (bpts[0] + bpts[1] + bpts[2] + bpts[3]) * 0.25
            out_dir = fc - cube_center
            n_rev = (bpts[3] - bpts[0]).cross(bpts[2] - bpts[0])
            if out_dir.length > 1e-6 and n_rev.dot(out_dir) < 0.0:
                order = (0, 1, 2, 3)
                face_n = -n_rev
            else:
                order = (0, 3, 2, 1)
                face_n = n_rev

            # Prevent coplanar Z-fighting / self-shadowing on zero-thickness double-sided planes
            if out_dir.length <= 1e-6 and face_n.length > 1e-8:
                offset = face_n.normalized() * 0.0012
                bpts = [bp + offset for bp in bpts]

            for bp in bpts:
                verts.append((bp.x, bp.y, bp.z))

            faces.append(tuple(base_idx + k for k in order))
            mat_indices.append(mat_slot)
            for k in order:
                uv_loops.append(c_uvs[k])

    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(verts, [], faces)
    mesh.update()

    # Ensure crisp flat shading on every voxel polygon
    mesh.polygons.foreach_set("use_smooth", [False] * len(mesh.polygons))
    if tag_thin_material_slot and mat_indices:
        mesh.polygons.foreach_set("material_index", mat_indices)

    uv_layer = mesh.uv_layers.new(name="UVMap")
    for idx, uv in enumerate(uv_loops):
        uv_layer.data[idx].uv = uv

    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    if tag_thin_material_slot:
        print(f"[Mesh] {name}: {solid_count} solid cubes, {thin_count} thin/delicate pieces ({len(faces)} faces)")
    return obj


def _make_ao_bake_material(mat_name: str, ao_img, distance: float, ao_floor: float):
    """ShaderNodeAmbientOcclusion -> MapRange -> Emission so Cycles bakes ultra-smooth linear AO."""
    mat = bpy.data.materials.new(mat_name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out_node = nt.nodes.new("ShaderNodeOutputMaterial")
    emis = nt.nodes.new("ShaderNodeEmission")
    emis.inputs["Strength"].default_value = 1.0

    ao_node = nt.nodes.new("ShaderNodeAmbientOcclusion")
    ao_node.samples = 16
    ao_node.inside = False
    ao_node.only_local = False
    ao_node.inputs["Distance"].default_value = distance

    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.clamp = True
    mr.inputs["From Min"].default_value = 0.0
    mr.inputs["From Max"].default_value = 1.0
    mr.inputs["To Min"].default_value = ao_floor
    mr.inputs["To Max"].default_value = 1.0

    nt.links.new(ao_node.outputs["AO"], mr.inputs["Value"])
    nt.links.new(mr.outputs["Result"], emis.inputs["Color"])
    nt.links.new(emis.outputs["Emission"], out_node.inputs["Surface"])

    tex_node = nt.nodes.new("ShaderNodeTexImage")
    tex_node.image = ao_img
    nt.nodes.active = tex_node
    return mat


def _make_diffuse_bake_material(mat_name: str, key_img):
    """Clean white matte Principled BSDF for smooth directional studio key-light baking."""
    mat = bpy.data.materials.new(mat_name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out_node = nt.nodes.new("ShaderNodeOutputMaterial")
    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Base Color"].default_value = (1.0, 1.0, 1.0, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.96
    if "Specular IOR Level" in bsdf.inputs:
        bsdf.inputs["Specular IOR Level"].default_value = 0.0
    nt.links.new(bsdf.outputs["BSDF"], out_node.inputs["Surface"])

    tex_node = nt.nodes.new("ShaderNodeTexImage")
    tex_node.image = key_img
    nt.nodes.active = tex_node
    return mat


def run_bake(payload):
    clear_scene()
    configure_cycles_gpu(samples=128, use_adaptive=False)
    scene = bpy.context.scene
    scene.view_settings.view_transform = "Standard"
    scene.view_settings.look = "None"
    scene.view_settings.exposure = 0.0

    tex_w = payload["tex_w"]
    tex_h = payload["tex_h"]
    # uv_inset_px=0.04 keeps even 2px-wide (1u) faces safely centered inside their own texels
    obj = build_mesh_from_pose(
        payload["poses"]["rest"],
        name=payload["name"],
        uv_inset_px=0.04,
        tex_w=tex_w,
        tex_h=tex_h,
        tag_thin_material_slot=True,
    )

    bpy.ops.object.select_all(action="DESELECT")
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj

    # UV islands have 1 UV unit (2px at 2x scale) gutter; margin=1 extends cleanly with zero cross-island bleed
    scene.render.bake.margin = 1
    scene.render.bake.margin_type = "EXTEND"
    scene.render.bake.use_clear = True

    # 1) Bake ULTRA-SMOOTH Raytraced Ambient Occlusion (128 x 16 = 2048 rays/texel!)
    #    Slot 0 (solid armor/stone): 0.38m reach, floor 0.08 -> rich architectural crevices, zero noisy steps
    #    Slot 1 (thin feathers/cape/crown/halo): 0.20m reach, floor 0.32 -> clean depth, zero black blocks/rims
    ao_img = bpy.data.images.new("BakedAO", width=tex_w, height=tex_h, alpha=False, float_buffer=False)
    ao_img.colorspace_settings.name = "Non-Color"

    mat_ao_solid = _make_ao_bake_material("BakeAOSolid", ao_img, distance=0.38, ao_floor=0.08)
    mat_ao_thin = _make_ao_bake_material("BakeAOThin", ao_img, distance=0.20, ao_floor=0.32)
    obj.data.materials.clear()
    obj.data.materials.append(mat_ao_solid)
    obj.data.materials.append(mat_ao_thin)

    bpy.ops.object.bake(type="EMIT")
    ao_img.filepath_raw = args.out_ao
    ao_img.file_format = "PNG"
    ao_img.save()
    print("Saved Baked AO:", args.out_ao)

    # 2) Bake Soft Balanced Directional Studio Key-Light + Sky Fill (128 samples, clean front & back!)
    world = bpy.data.worlds.new("BakeWorld")
    scene.world = world
    world.use_nodes = True
    w_nt = world.node_tree
    bg = next(n for n in w_nt.nodes if n.type == "BACKGROUND")
    bg.inputs[0].default_value = (0.48, 0.52, 0.62, 1.0)
    bg.inputs[1].default_value = 0.78

    def add_sun(name, rot_deg, energy, color, angle_deg):
        ldata = bpy.data.lights.new(name, type="SUN")
        ldata.energy = energy
        ldata.color = color
        ldata.angle = math.radians(angle_deg)
        lobj = bpy.data.objects.new(name, ldata)
        lobj.rotation_euler = tuple(math.radians(a) for a in rot_deg)
        bpy.context.collection.objects.link(lobj)

    # Broad soft studio suns so plane values separate cleanly without harsh shadow bands on front OR back
    add_sun("KeySun", (38, 16, -30), 1.65, (1.0, 0.96, 0.90), 42.0)
    add_sun("FillSun", (50, -34, 42), 0.85, (0.76, 0.85, 1.0), 58.0)
    add_sun("BackRimSun", (48, 12, 160), 0.95, (0.94, 0.86, 0.80), 55.0)

    key_img = bpy.data.images.new("BakedKey", width=tex_w, height=tex_h, alpha=False, float_buffer=False)
    mat_key_solid = _make_diffuse_bake_material("BakeKeySolid", key_img)
    mat_key_thin = _make_diffuse_bake_material("BakeKeyThin", key_img)
    obj.data.materials.clear()
    obj.data.materials.append(mat_key_solid)
    obj.data.materials.append(mat_key_thin)

    scene.render.bake.use_pass_direct = True
    scene.render.bake.use_pass_indirect = True
    scene.render.bake.use_pass_color = False
    bpy.ops.object.bake(type="DIFFUSE")
    key_img.filepath_raw = args.out_key
    key_img.file_format = "PNG"
    key_img.save()
    print("Saved Baked Keylight:", args.out_key)


def setup_render_material(diff_path: str, emis_path: str):
    mat = bpy.data.materials.new("VoxelBossMat")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()

    out = nt.nodes.new("ShaderNodeOutputMaterial")
    mix_alpha = nt.nodes.new("ShaderNodeMixShader")
    transp = nt.nodes.new("ShaderNodeBsdfTransparent")
    add_emis = nt.nodes.new("ShaderNodeAddShader")

    bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Roughness"].default_value = 0.52
    bsdf.inputs["Metallic"].default_value = 0.20
    if "Specular IOR Level" in bsdf.inputs:
        bsdf.inputs["Specular IOR Level"].default_value = 0.38

    tex_d = nt.nodes.new("ShaderNodeTexImage")
    img_d = bpy.data.images.load(diff_path)
    tex_d.image = img_d
    tex_d.interpolation = "Closest"  # Crisp Minecraft nearest-neighbor pixels!

    # Crisp alpha cutout threshold (> 0.5)
    math_cut = nt.nodes.new("ShaderNodeMath")
    math_cut.operation = "GREATER_THAN"
    math_cut.inputs[1].default_value = 0.5
    nt.links.new(tex_d.outputs["Alpha"], math_cut.inputs[0])

    nt.links.new(tex_d.outputs["Color"], bsdf.inputs["Base Color"])

    if emis_path and os.path.exists(emis_path):
        tex_e = nt.nodes.new("ShaderNodeTexImage")
        img_e = bpy.data.images.load(emis_path)
        tex_e.image = img_e
        tex_e.interpolation = "Closest"

        emis_shader = nt.nodes.new("ShaderNodeEmission")
        # Multiply emission strength by emissive alpha so transparent parts emit ZERO!
        mult_e = nt.nodes.new("ShaderNodeMath")
        mult_e.operation = "MULTIPLY"
        mult_e.inputs[1].default_value = 3.3
        nt.links.new(tex_e.outputs["Alpha"], mult_e.inputs[0])
        nt.links.new(tex_e.outputs["Color"], emis_shader.inputs["Color"])
        nt.links.new(mult_e.outputs["Value"], emis_shader.inputs["Strength"])

        nt.links.new(bsdf.outputs["BSDF"], add_emis.inputs[0])
        nt.links.new(emis_shader.outputs["Emission"], add_emis.inputs[1])
        surface_socket = add_emis.outputs["Shader"]
    else:
        surface_socket = bsdf.outputs["BSDF"]

    nt.links.new(math_cut.outputs["Value"], mix_alpha.inputs["Fac"])
    nt.links.new(transp.outputs["BSDF"], mix_alpha.inputs[1])
    nt.links.new(surface_socket, mix_alpha.inputs[2])
    nt.links.new(mix_alpha.outputs["Shader"], out.inputs["Surface"])
    return mat


def setup_studio_scene():
    scene = bpy.context.scene
    scene.view_settings.view_transform = "AgX"
    try:
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        scene.view_settings.look = "None"
    # Calibrated for darkened deep obsidian cold-iron: rich, weighty, never washed-out or dead black!
    scene.view_settings.exposure = 0.25

    # Atmospheric dark gothic cathedral backdrop with subtle horizon mist lift so dark silhouettes pop cleanly
    world = bpy.data.worlds.new("CathedralWorld")
    scene.world = world
    world.use_nodes = True
    nt = world.node_tree
    nt.nodes.clear()
    w_out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    bg.inputs["Strength"].default_value = 1.05
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.clamp = True
    mr.inputs["From Min"].default_value = -0.05
    mr.inputs["From Max"].default_value = 0.50
    mr.inputs["To Min"].default_value = 0.0
    mr.inputs["To Max"].default_value = 1.0
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position = 0.0
    ramp.color_ramp.elements[0].color = (0.025, 0.028, 0.048, 1.0)
    ramp.color_ramp.elements[1].position = 1.0
    ramp.color_ramp.elements[1].color = (0.009, 0.011, 0.020, 1.0)
    nt.links.new(tc.outputs["Generated"], sep.inputs["Vector"])
    nt.links.new(sep.outputs["Z"], mr.inputs["Value"])
    nt.links.new(mr.outputs["Result"], ramp.inputs["Fac"])
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    nt.links.new(bg.outputs["Background"], w_out.inputs["Surface"])

    # Authentic dark sanctuary stone flagstone floor (1-block staggered tiles + subtle stone roughness variation)
    bpy.ops.mesh.primitive_cylinder_add(vertices=96, radius=9.0, depth=0.04, location=(0, 0, -0.02))
    floor = bpy.context.active_object
    floor.name = "CathedralFloor"
    fmat = bpy.data.materials.new("FloorMat")
    fmat.use_nodes = True
    fnt = fmat.node_tree
    fbsdf = next(n for n in fnt.nodes if n.type == "BSDF_PRINCIPLED")
    tex_coord = fnt.nodes.new("ShaderNodeTexCoord")

    brick = fnt.nodes.new("ShaderNodeTexBrick")
    brick.offset = 0.5
    brick.inputs["Scale"].default_value = 1.0
    brick.inputs["Brick Width"].default_value = 1.0
    brick.inputs["Row Height"].default_value = 1.0
    brick.inputs["Mortar Size"].default_value = 0.024
    brick.inputs["Mortar Smooth"].default_value = 0.12
    brick.inputs["Color1"].default_value = (0.013, 0.014, 0.021, 1.0)
    brick.inputs["Color2"].default_value = (0.020, 0.021, 0.031, 1.0)
    brick.inputs["Mortar"].default_value = (0.040, 0.039, 0.054, 1.0)

    noise = fnt.nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 3.2
    noise.inputs["Detail"].default_value = 4.0
    noise.inputs["Roughness"].default_value = 0.6

    rough_map = fnt.nodes.new("ShaderNodeMapRange")
    rough_map.clamp = True
    rough_map.inputs["From Min"].default_value = 0.2
    rough_map.inputs["From Max"].default_value = 0.8
    rough_map.inputs["To Min"].default_value = 0.48
    rough_map.inputs["To Max"].default_value = 0.68

    bump = fnt.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.07
    bump.inputs["Distance"].default_value = 0.01

    fnt.links.new(tex_coord.outputs["Object"], brick.inputs["Vector"])
    fnt.links.new(tex_coord.outputs["Object"], noise.inputs["Vector"])
    fnt.links.new(brick.outputs["Color"], fbsdf.inputs["Base Color"])
    fnt.links.new(noise.outputs["Fac"], rough_map.inputs["Value"])
    fnt.links.new(rough_map.outputs["Result"], fbsdf.inputs["Roughness"])
    fnt.links.new(brick.outputs["Fac"], bump.inputs["Height"])
    fnt.links.new(bump.outputs["Normal"], fbsdf.inputs["Normal"])
    floor.data.materials.append(fmat)

    # Calibrated warm/cool 3-point + dual back-rim cathedral studio lights for deep obsidian-steel readability
    def add_area(name, loc, target, energy, color, size):
        ld = bpy.data.lights.new(name, type="AREA")
        ld.energy = energy
        ld.color = color
        ld.size = size
        lo = bpy.data.objects.new(name, ld)
        lo.location = loc
        direction = Vector(target) - Vector(loc)
        lo.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()
        bpy.context.collection.objects.link(lo)

    add_area("WarmKey", (-4.8, -5.6, 6.2), (0, 0, 2.2), 410.0, (1.0, 0.94, 0.86), 3.4)
    add_area("CoolFill", (5.6, -3.6, 4.2), (0, 0, 2.2), 220.0, (0.58, 0.75, 1.0), 4.4)
    add_area("WarmEmberRim", (-2.4, 5.4, 4.8), (0, 0, 2.4), 320.0, (1.0, 0.58, 0.30), 2.8)
    add_area("CoolBackKey", (3.2, 5.4, 4.6), (0, 0, 2.2), 260.0, (0.74, 0.84, 1.0), 3.6)
    add_area("SubtleFrontBounce", (0.0, -6.2, 1.6), (0, 0, 2.1), 95.0, (0.84, 0.90, 1.0), 3.4)

    # True Blender Compositor refined optical Bloom (Glare FOG_GLOW) for blazing embers!
    scene.use_nodes = True
    cnt = scene.node_tree
    cnt.nodes.clear()
    rl = cnt.nodes.new("CompositorNodeRLayers")
    glare = cnt.nodes.new("CompositorNodeGlare")
    glare.glare_type = "FOG_GLOW"
    glare.quality = "HIGH"
    glare.threshold = 1.20
    glare.size = 7
    glare.mix = -0.22
    comp = cnt.nodes.new("CompositorNodeComposite")
    cnt.links.new(rl.outputs["Image"], glare.inputs["Image"])
    cnt.links.new(glare.outputs["Image"], comp.inputs["Image"])

    # Camera
    cam_data = bpy.data.cameras.new("Cam")
    cam_data.lens = 50.0
    cam_obj = bpy.data.objects.new("Cam", cam_data)
    bpy.context.collection.objects.link(cam_obj)
    scene.camera = cam_obj
    return cam_obj


def add_player_reference():
    """Adds a clean matte-slate 2.0-block Minecraft player silhouette at x=+2.35m for true Boss scale comparison."""
    mat = bpy.data.materials.new("PlayerRefMat")
    mat.use_nodes = True
    bsdf = next(n for n in mat.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    bsdf.inputs["Base Color"].default_value = (0.28, 0.36, 0.48, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.78

    rx = 2.35  # Stands on Alkas's left (-X_bb -> +X_bl) so shield side + player scale compare cleanly!
    boxes = [
        ((rx - 0.125, 0, 0.375), (0.25, 0.25, 0.75)),
        ((rx + 0.125, 0, 0.375), (0.25, 0.25, 0.75)),
        ((rx, 0, 1.125), (0.50, 0.25, 0.75)),
        ((rx - 0.375, 0, 1.125), (0.25, 0.25, 0.75)),
        ((rx + 0.375, 0, 1.125), (0.25, 0.25, 0.75)),
        ((rx, 0, 1.75), (0.50, 0.50, 0.50)),
    ]
    objs = []
    for idx, (loc, dim) in enumerate(boxes):
        bpy.ops.mesh.primitive_cube_add(size=1.0, location=loc)
        o = bpy.context.active_object
        o.name = f"PlayerRef_{idx}"
        o.scale = dim
        o.data.materials.append(mat)
        objs.append(o)
    return objs


def aim_camera(cam_obj, bb_eye, bb_target, lens=50.0):
    eye = Vector(bb_to_blender(bb_eye))
    tgt = Vector(bb_to_blender(bb_target))
    cam_obj.location = eye
    cam_obj.data.lens = lens
    direction = tgt - eye
    cam_obj.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()


def run_render(payload):
    os.makedirs(args.out_dir, exist_ok=True)
    clear_scene()
    configure_cycles_gpu(samples=72, use_adaptive=True, adaptive_threshold=0.015)
    cam = setup_studio_scene()
    mat = setup_render_material(args.diffuse, args.emissive)
    scene = bpy.context.scene
    scene.render.image_settings.file_format = "PNG"

    tex_w, tex_h = payload["tex_w"], payload["tex_h"]
    active_obj = None

    def set_pose(pose_name):
        nonlocal active_obj
        if active_obj is not None:
            mesh_old = active_obj.data
            bpy.data.objects.remove(active_obj, do_unlink=True)
            bpy.data.meshes.remove(mesh_old)
        active_obj = build_mesh_from_pose(
            payload["poses"][pose_name],
            name=f"Pose_{pose_name}",
            uv_inset_px=0.02,
            tex_w=tex_w,
            tex_h=tex_h,
            tag_thin_material_slot=False,
        )
        active_obj.data.materials.append(mat)

    def shoot(filename, bb_eye, bb_tgt, w, h, lens=48.0):
        scene.render.resolution_x = w
        scene.render.resolution_y = h
        aim_camera(cam, bb_eye, bb_tgt, lens=lens)
        scene.render.filepath = os.path.join(args.out_dir, filename)
        bpy.ops.render.render(write_still=True)
        print("Rendered:", filename)

    if args.kind == "alkas":
        # 1) Hero 3/4 with 2.0-block Player scale reference (full wingspan + player cleanly framed)
        set_pose("idle")
        pref_objs = add_player_reference()
        shoot("hero_scale.png", (66, 46, -142), (-4, 34, 0), 1024, 1024, lens=44.0)
        for o in pref_objs:
            bpy.data.objects.remove(o, do_unlink=True)

        # 2) 4-View Studio Turntable (Front, 3/4 Shield, Full Right Sword Profile, Back Wings/Cloak)
        set_pose("rest")
        shoot("turn_front.png", (0, 38, -152), (0, 34, 0), 680, 760, lens=45.0)
        shoot("turn_shield34.png", (-90, 44, -118), (0, 34, 0), 680, 760, lens=45.0)
        shoot("turn_right.png", (148, 40, -34), (0, 33, -12), 680, 760, lens=42.0)
        shoot("turn_back.png", (24, 43, 150), (0, 34, 0), 680, 760, lens=45.0)

        # 3) High-res Head / Thorny Crown / Halo / V-Chest Reliquary / Gauntlet / Wingtip Closeup
        shoot("closeup.png", (28, 56, -78), (0, 49, -2), 960, 880, lens=46.0)

        # 4) 6-Pose ARPG Combat Action Sheet
        pose_shots = [
            ("pose_phase2.png", "phase2_ignite", (20, 48, -174), (0, 36, 0), 42.0),
            ("pose_windup.png", "slash_windup", (58, 46, -138), (0, 34, 0), 44.0),
            ("pose_cleave.png", "slash_cleave", (58, 46, -148), (0, 34, 0), 42.0),
            ("pose_charge.png", "charge_rush", (-78, 40, -120), (0, 30, 0), 44.0),
            ("pose_slam.png", "shield_slam", (-66, 40, -124), (0, 28, 0), 44.0),
            ("pose_staggered.png", "staggered", (62, 36, -114), (0, 24, 0), 44.0),
        ]
        for fn, pname, eye, tgt, fl in pose_shots:
            if pname in payload["poses"]:
                set_pose(pname)
                shoot(fn, eye, tgt, 640, 680, lens=fl)
    else:
        # Holy Flame Rune Pillar: Active vs Shattered
        set_pose("active")
        shoot("pillar_active.png", (44, 34, -78), (0, 22, 0), 620, 740, lens=46.0)
        set_pose("shatter")
        shoot("pillar_shatter.png", (44, 34, -78), (0, 22, 0), 620, 740, lens=46.0)


with open(args.payload, "r", encoding="utf-8") as f:
    payload_data = json.load(f)

if args.mode == "bake":
    run_bake(payload_data)
else:
    run_render(payload_data)
