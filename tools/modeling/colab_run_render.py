"""
colab_run_render.py — Runs Headless Blender 4.2 Cycles GPU dark-cathedral + optical Bloom
inspection renders on Colab T4 and stitches final high-res QA contact sheets!
"""
import os
import subprocess
from PIL import Image, ImageDraw

os.makedirs("/content/renders/alkas", exist_ok=True)
os.makedirs("/content/renders/pillar", exist_ok=True)
os.makedirs("/content/renders/final", exist_ok=True)

bl = "/content/blender/blender"

jobs = [
    (
        "alkas",
        "/content/bakes/boss_alkas_blender.json",
        "/content/bakes/boss_alkas.png",
        "/content/bakes/boss_alkas_emissive.png",
        "/content/renders/alkas",
    ),
    (
        "pillar",
        "/content/bakes/prop_pillar_blender.json",
        "/content/bakes/prop_holy_flame_pillar.png",
        "/content/bakes/prop_holy_flame_pillar_emissive.png",
        "/content/renders/pillar",
    ),
]

for kind, payload, diff_p, emis_p, out_d in jobs:
    print(f"=== Cycles GPU Cinematic Render: {kind} ===")
    cmd = [
        bl, "--background", "--python", "/content/colab_blender_bake_render.py",
        "--", "--mode", "render",
        "--kind", kind,
        "--payload", payload,
        "--diffuse", diff_p,
        "--emissive", emis_p,
        "--out_dir", out_d,
    ]
    res = subprocess.run(cmd, capture_output=True, text=True)
    for line in res.stdout.splitlines()[-25:]:
        print(line)
    if res.returncode != 0:
        print("STDERR:", res.stderr[-1500:])
        raise RuntimeError(f"Blender render failed for {kind}")


def add_label(img_path: str, title: str) -> Image.Image:
    im = Image.open(img_path).convert("RGB")
    d = ImageDraw.Draw(im)
    w_box = min(im.width - 16, 20 + len(title) * 8 + 18)
    d.rectangle([(12, 12), (w_box, 38)], fill=(10, 10, 16))
    d.rectangle([(12, 12), (w_box, 38)], outline=(176, 132, 54), width=1)
    d.text((22, 19), title, fill=(242, 228, 198))
    return im


def sheet(imgs, cols, pad=12, bg=(9, 9, 14)):
    rows = (len(imgs) + cols - 1) // cols
    w = max(i.width for i in imgs)
    h = max(i.height for i in imgs)
    out = Image.new("RGB", (cols * w + (cols + 1) * pad, rows * h + (rows + 1) * pad), bg)
    for idx, im in enumerate(imgs):
        r, c = divmod(idx, cols)
        out.paste(im, (pad + c * (w + pad), pad + r * (h + pad)))
    return out


# 1) Hero Scale Comparison
add_label(
    "/content/renders/alkas/hero_scale.png",
    "BOSS 1 v2.1: ASHEN FEATHER LORD ALKAS (4.125b Tall 1:6.9 vs 2.0b Player | Cycles GPU)",
).save("/content/renders/final/alkas_hero_scale.png")

# 2) Closeup
add_label(
    "/content/renders/alkas/closeup.png",
    "v2.1 CLOSEUP: THORNY CROWN, DOUBLE-RING HALO, RELIQUARY CUIRASS & GOTHIC GAUNTLETS",
).save("/content/renders/final/alkas_closeup.png")

# 3) 4-View Studio Turntable
sheet([
    add_label("/content/renders/alkas/turn_front.png", "FRONT VIEW (-Z) | DEEP OBSIDIAN V-TAPER & RELIQUARY"),
    add_label("/content/renders/alkas/turn_shield34.png", "3/4 SHIELD SIDE | V-ANGLED GOTHIC KITE SHIELD"),
    add_label("/content/renders/alkas/turn_right.png", "RIGHT PROFILE | SEAMLESS 60u BLACK-FLAME GREATSWORD"),
    add_label("/content/renders/alkas/turn_back.png", "BACK VIEW | LAYERED TATTERED GOTHIC CLOAK & WINGS"),
], cols=2).save("/content/renders/final/alkas_turntable.png")

# 4) 6-Pose ARPG Action Sheet
sheet([
    add_label("/content/renders/alkas/pose_phase2.png", "PHASE 2 IGNITE | 5.75-BLOCK FULL SERAPH WINGSPAN"),
    add_label("/content/renders/alkas/pose_windup.png", "SLASH CLEAVE | HIGH WINDUP TELEGRAPH"),
    add_label("/content/renders/alkas/pose_cleave.png", "SLASH CLEAVE | 180-DEGREE FLAME SWEEP"),
    add_label("/content/renders/alkas/pose_charge.png", "CHARGE RUSH | UPRIGHT V-SHIELD RAM"),
    add_label("/content/renders/alkas/pose_slam.png", "SHIELD SLAM | GROUND SPIKE IMPACT"),
    add_label("/content/renders/alkas/pose_staggered.png", "STAGGERED | STAGGER BREAK KNEEL"),
], cols=3).save("/content/renders/final/alkas_poses.png")

# 5) Holy Flame Rune Pillar v2.1
sheet([
    add_label("/content/renders/pillar/pillar_active.png", "HOLY FLAME RUNE PILLAR v2.1 (ACTIVE | AO BAKED)"),
    add_label("/content/renders/pillar/pillar_shatter.png", "HOLY FLAME RUNE PILLAR v2.1 (SHATTERED)"),
], cols=2).save("/content/renders/final/prop_pillar_preview.png")

for fn in (
    "alkas_hero_scale.png",
    "alkas_closeup.png",
    "alkas_turntable.png",
    "alkas_poses.png",
    "prop_pillar_preview.png",
):
    fp = os.path.join("/content/renders/final", fn)
    if not os.path.exists(fp) or os.path.getsize(fp) < 1024:
        raise RuntimeError(f"Missing or empty final render: {fp}")
    print(f"Verified {fp}: {os.path.getsize(fp)} bytes")

print("ALL_RENDERS_AND_SHEETS_COMPLETE")
