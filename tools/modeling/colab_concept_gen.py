"""
colab_concept_gen.py — Concise <75-token CLIP-optimal SDXL concept sheet generator
on Colab GPU (uses cached Lykon/dreamshaper-xl-v2-turbo with correct DPMSolverSinglestepScheduler).
"""
import os
import torch
from diffusers import AutoPipelineForText2Image, DPMSolverSinglestepScheduler

OUT_DIR = "/content/alkas_v2_concepts"
os.makedirs(OUT_DIR, exist_ok=True)

pipe = AutoPipelineForText2Image.from_pretrained(
    "Lykon/dreamshaper-xl-v2-turbo",
    torch_dtype=torch.float16,
    variant="fp16",
    use_safetensors=True,
)
pipe.scheduler = DPMSolverSinglestepScheduler.from_config(
    pipe.scheduler.config, use_karras_sigmas=True
)
pipe.enable_model_cpu_offload()
pipe.vae.enable_slicing()

neg = (
    "grey pencil sketch, monochrome, washed out, blurry, chibi, short legs, boxy fat body, "
    "square face, noisy, messy background, landscape only, tiny figure, watermark, text"
)

# Concise <= 70 CLIP tokens so every single color, weapon, wing & helmet cue hits full strength!
p_3view = (
    "colored game concept art character turnaround sheet, front view and back view, "
    "tall slender dark-fantasy fallen paladin boss knight, 1:7 heroic narrow waist broad angled pauldrons, "
    "dark obsidian-steel Gothic armor, restrained antique gold trim, pointed armet visor helmet with glowing orange eyes, "
    "thorn crown, curved horns, thin broken golden halo, blazing charred-feather seraph wings, "
    "tattered dark crimson cloak, long black-flame greatsword, gothic kite shield, clean studio dark slate background"
)

p_hero = (
    "full body colored game boss concept art, towering slender dark-fantasy fallen paladin knight, "
    "pointed gothic armet helmet with narrow glowing amber eyes, asymmetric thorn iron crown, thin broken golden halo, "
    "V-angled dark obsidian-steel breastplate with glowing orange chest crack, broad triple pauldrons, narrow waist, "
    "unfurling huge arched dark charred-feather seraph wings with glowing orange ember tips, "
    "long black-flame greatsword, gothic kite shield, tattered crimson cape, dramatic dark cathedral rim lighting"
)

for fname, prompt, seed in (
    ("alkas_v2_orthographic_3view.png", p_3view, 77421),
    ("alkas_v2_hero_wingspread.png", p_hero, 77429),
):
    gen = torch.Generator("cuda").manual_seed(seed)
    img = pipe(
        prompt=prompt,
        negative_prompt=neg,
        width=1280,
        height=768,
        num_inference_steps=10,
        guidance_scale=2.5,
        generator=gen,
    ).images[0]
    out_p = os.path.join(OUT_DIR, fname)
    img.save(out_p)
    print("Saved:", out_p)
