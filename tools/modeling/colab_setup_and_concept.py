import os
import subprocess
import sys

print("=== [1/2] Starting Blender 4.2.3 LTS headless install in background ===")
bl_cmd = (
    "if [ ! -x /content/blender/blender ]; then "
    "wget -q https://download.blender.org/release/Blender4.2/blender-4.2.3-linux-x64.tar.xz -O /content/blender.tar.xz && "
    "mkdir -p /content/blender && "
    "tar -xf /content/blender.tar.xz --strip-components=1 -C /content/blender && "
    "rm -f /content/blender.tar.xz && echo BLENDER_OK; "
    "else echo BLENDER_CACHED; fi"
)
bl_proc = subprocess.Popen(["bash", "-c", bl_cmd], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)

print("=== [2/2] Running Boss 1 v2 concept generation on Colab GPU ===")
res = subprocess.run([sys.executable, "/content/colab_concept_gen.py"], check=False)
print("CONCEPT_RC:", res.returncode)

out, _ = bl_proc.communicate()
print(out)
subprocess.run(["/content/blender/blender", "--version"], check=False)
print("SETUP_AND_CONCEPT_DONE")
