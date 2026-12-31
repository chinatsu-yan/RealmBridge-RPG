import os
import subprocess
import time

os.makedirs("/content/bakes", exist_ok=True)
bl = "/content/blender/blender"

if not os.path.exists(bl):
    print("=== Installing Headless Blender 4.2.3 LTS ===")
    t0 = time.time()
    install_cmd = (
        "wget -q --tries=3 --timeout=60 "
        "https://download.blender.org/release/Blender4.2/blender-4.2.3-linux-x64.tar.xz "
        "-O /content/blender.tar.xz && "
        "mkdir -p /content/blender && "
        "tar -xf /content/blender.tar.xz --strip-components=1 -C /content/blender && "
        "rm -f /content/blender.tar.xz"
    )
    subprocess.run(["bash", "-c", install_cmd], check=True)
    print(f"Blender installed in {time.time() - t0:.1f}s")

subprocess.run([bl, "--version"], check=True)

jobs = [
    ("Alkas v2.1", "/content/bakes/boss_alkas_blender.json", "/content/bakes/alkas_baked_ao.png", "/content/bakes/alkas_baked_key.png"),
    ("Pillar v2.1", "/content/bakes/prop_pillar_blender.json", "/content/bakes/pillar_baked_ao.png", "/content/bakes/pillar_baked_key.png"),
]

for label, payload, out_ao, out_key in jobs:
    print(f"=== Cycles GPU Baking {label} ===")
    t0 = time.time()
    cmd = [
        bl, "--background", "--python", "/content/colab_blender_bake_render.py",
        "--", "--mode", "bake",
        "--payload", payload,
        "--out_ao", out_ao,
        "--out_key", out_key,
    ]
    res = subprocess.run(cmd, capture_output=True, text=True)
    for line in res.stdout.splitlines()[-25:]:
        print(line)
    if res.returncode != 0:
        print("STDERR:", res.stderr[-2000:])
        raise RuntimeError(f"Blender bake failed for {label}")
    for p in (out_ao, out_key):
        if not os.path.exists(p) or os.path.getsize(p) < 512:
            raise RuntimeError(f"Missing or empty bake output: {p}")
        print(f"  Verified {p}: {os.path.getsize(p)} bytes")
    print(f"  Finished {label} in {time.time() - t0:.1f}s")

print("ALL_BAKES_COMPLETE")
