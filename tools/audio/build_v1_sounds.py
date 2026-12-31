#!/usr/bin/env python3
"""
build_v1_sounds.py — RealmBridge RPG V1.0.0 Procedural ARPG OGG Vorbis Soundscapes

Synthesizes 16 rich, layered, non-harsh studio-mastered ARPG sound effects covering
ALL 10 events in RpgSoundEvents.java using NumPy + SciPy + SoundFile + FFmpeg libvorbis:
  - 44100 Hz, mono, peak normalized to -1.0 dBFS, zero clicks (cosine fade-in/out)
  - Encoded via E:\\ffmpeg\\bin\\ffmpeg.exe -c:a libvorbis -q:a 5
  - Validated via E:\\ffmpeg\\bin\\ffprobe.exe
  - Updates src/main/resources/assets/realmbridge/sounds.json preserving all 10 exact
    event keys and subtitle translation keys.
"""

from __future__ import annotations

import json
import math
import subprocess
import sys
import tempfile
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

import numpy as np
import soundfile as sf
from scipy import signal

REPO_ROOT = Path(__file__).resolve().parents[2]
RES_ROOT = REPO_ROOT / "src" / "main" / "resources" / "assets" / "realmbridge"
SOUNDS_DIR = RES_ROOT / "sounds"
SOUNDS_JSON_PATH = RES_ROOT / "sounds.json"

FFMPEG = Path(r"E:\ffmpeg\bin\ffmpeg.exe")
FFPROBE = Path(r"E:\ffmpeg\bin\ffprobe.exe")

SR = 44100
TARGET_PEAK = 10.0 ** (-1.0 / 20.0)  # -1.0 dBFS (~0.89125)


# =============================================================================
# Core Studio DSP Primitives (Deterministic, Zero Clicks, Warm Non-Harsh Shaping)
# =============================================================================

def time_axis(dur: float) -> np.ndarray:
    n = int(round(dur * SR))
    return np.arange(n, dtype=np.float64) / SR


def env_ad(t: np.ndarray, attack: float, decay_pow: float = 2.0) -> np.ndarray:
    """Smooth attack -> exponential-style power decay envelope."""
    dur = t[-1] if len(t) > 1 else 1.0
    a = np.clip(t / max(1e-4, attack), 0.0, 1.0)
    a = 0.5 - 0.5 * np.cos(a * math.pi)
    d = np.clip(1.0 - np.maximum(0.0, t - attack) / max(1e-4, dur - attack), 0.0, 1.0) ** decay_pow
    return np.where(t < attack, a, d)


def env_exp(t: np.ndarray, attack: float, tau: float, t0: float = 0.0) -> np.ndarray:
    """Smooth attack + natural exponential decay starting at t0."""
    dt = t - t0
    active = dt >= 0.0
    dt_p = np.maximum(0.0, dt)
    att = np.clip(dt_p / max(1e-4, attack), 0.0, 1.0)
    att = 0.5 - 0.5 * np.cos(att * math.pi)
    dec = np.exp(-dt_p / max(1e-4, tau))
    return np.where(active, att * dec, 0.0)


def sos_bandpass(x: np.ndarray, lo: float, hi: float, order: int = 3) -> np.ndarray:
    nyq = SR * 0.5
    lo_c = max(25.0, min(lo, nyq - 200.0))
    hi_c = max(lo_c + 40.0, min(hi, nyq - 100.0))
    sos = signal.butter(order, [lo_c / nyq, hi_c / nyq], btype="bandpass", output="sos")
    return signal.sosfilt(sos, x)


def sos_lowpass(x: np.ndarray, cutoff: float, order: int = 3) -> np.ndarray:
    nyq = SR * 0.5
    c = max(40.0, min(cutoff, nyq - 100.0))
    sos = signal.butter(order, c / nyq, btype="lowpass", output="sos")
    return signal.sosfilt(sos, x)


def sos_highpass(x: np.ndarray, cutoff: float, order: int = 2) -> np.ndarray:
    nyq = SR * 0.5
    c = max(20.0, min(cutoff, nyq - 200.0))
    sos = signal.butter(order, c / nyq, btype="highpass", output="sos")
    return signal.sosfilt(sos, x)


def sweeping_noise_whoosh(
    rng: np.random.Generator,
    t: np.ndarray,
    f_start: float,
    f_end: float,
    q_bw: float = 0.55,
    n_bands: int = 7,
) -> np.ndarray:
    """
    Smooth aerodynamic frequency-sweeping bandpass noise via crossfaded SOS filter bank.
    Produces organic steel/wind whooshes with zero metallic comb artifacts!
    """
    raw = rng.standard_normal(len(t))
    dur = max(1e-4, t[-1])
    u = t / dur
    # Instantaneous target center frequency (log sweep feels natural to human hearing)
    log_f = math.log(f_start) * (1.0 - u) + math.log(f_end) * u
    f_inst = np.exp(log_f)
    centers = np.geomspace(min(f_start, f_end), max(f_start, f_end), n_bands)
    out = np.zeros_like(t)
    log_c = np.log(centers)
    step = (log_c[-1] - log_c[0]) / max(1, n_bands - 1) if n_bands > 1 else 1.0
    for idx, fc in enumerate(centers):
        lo = fc * (1.0 - q_bw * 0.5)
        hi = fc * (1.0 + q_bw * 0.65)
        band = sos_bandpass(raw, lo, hi, order=3)
        # Gaussian weight in log-frequency space
        w = np.exp(-0.5 * ((log_f - log_c[idx]) / max(0.18, step * 0.85)) ** 2)
        out += band * w
    return out


def pitch_sweep_sine(t: np.ndarray, f_start: float, f_end: float, curve: float = 1.0, t0: float = 0.0) -> np.ndarray:
    """Clean continuous-phase exponential/curved frequency sweep oscillator."""
    dur = max(1e-4, t[-1] - t0)
    u = np.clip((t - t0) / dur, 0.0, 1.0) ** curve
    freq = f_start * ((f_end / max(1.0, f_start)) ** u)
    phase = 2.0 * math.pi * np.cumsum(freq) / SR
    return np.sin(phase)


def add_studio_reverb(x: np.ndarray, rng: np.random.Generator, decay: float = 0.24, wet: float = 0.22) -> np.ndarray:
    """Clean diffused velvet-noise early-reflection + smooth decay studio room tail."""
    ir_len = int(round(min(0.65, decay * 2.8) * SR))
    if ir_len < 64:
        return x
    ir = np.zeros(ir_len, dtype=np.float64)
    ir[0] = 1.0
    t_ir = np.arange(ir_len, dtype=np.float64) / SR
    # Sparse diffused reflections (no metallic ringing)
    n_taps = min(900, max(120, ir_len // 18))
    tap_idx = rng.integers(int(0.006 * SR), ir_len, size=n_taps)
    tap_sign = rng.choice([-1.0, 1.0], size=n_taps)
    ir[tap_idx] += tap_sign * np.exp(-t_ir[tap_idx] / max(0.03, decay)) * (1.0 / math.sqrt(n_taps)) * 1.9
    ir = sos_lowpass(ir, 7200.0, order=2)
    conv = signal.fftconvolve(x, ir, mode="full")[:len(x)]
    return (1.0 - wet) * x + wet * conv


def master_clip(x: np.ndarray, fade_in_ms: float = 4.0, fade_out_ms: float = 22.0) -> np.ndarray:
    """DC-block, gentle warmth soft-clip, peak normalize to -1.0 dBFS, zero-click cosine fades."""
    y = sos_highpass(x.astype(np.float64), 28.0, order=2)
    # Remove any tiny DC offset
    y = y - np.mean(y)
    # Gentle musical soft-knee saturation for punch without harshness
    peak_raw = float(np.max(np.abs(y)))
    if peak_raw > 1e-9:
        y = y / peak_raw
        y = np.tanh(y * 1.22) / math.tanh(1.22)
    # Crisp cosine fade-in & fade-out -> strictly 0.0 at endpoints (zero clicks!)
    n_in = min(len(y) // 4, max(16, int(round(fade_in_ms * 0.001 * SR))))
    n_out = min(len(y) // 3, max(32, int(round(fade_out_ms * 0.001 * SR))))
    y[:n_in] *= 0.5 - 0.5 * np.cos(np.linspace(0.0, math.pi, n_in))
    y[-n_out:] *= 0.5 + 0.5 * np.cos(np.linspace(0.0, math.pi, n_out))
    # Final peak normalize to exactly -1.0 dBFS
    peak_final = float(np.max(np.abs(y)))
    if peak_final > 1e-9:
        y = y * (TARGET_PEAK / peak_final)
    y[0] = 0.0
    y[-1] = 0.0
    return y.astype(np.float32)


# =============================================================================
# 16 Custom Layered ARPG Sound Synthesizers (All 10 RpgSoundEvents)
# =============================================================================

def synth_basic_swing(variant: int) -> np.ndarray:
    """1. combat.basic_swing (3 variations, ~0.24s): crisp steel-air whoosh + faint blade shimmer."""
    rng = np.random.default_rng(1001 + variant * 37)
    dur = [0.23, 0.24, 0.26][variant]
    pitch_scale = [1.06, 0.96, 0.88][variant]
    t = time_axis(dur)

    # Aerodynamic sweeping blade slice
    whoosh = sweeping_noise_whoosh(rng, t, 2400.0 * pitch_scale, 460.0 * pitch_scale, q_bw=0.58)
    whoosh *= env_ad(t, attack=0.048, decay_pow=2.1) * 1.15

    # Crisp leading edge air-cut (high-passed transient whisper)
    air_cut = sos_bandpass(rng.standard_normal(len(t)), 2800.0 * pitch_scale, 6200.0 * pitch_scale, order=2)
    air_cut *= env_exp(t, attack=0.015, tau=0.042, t0=0.020) * 0.34

    # Faint resonant steel blade shimmer (clean non-harsh FM glint)
    f0 = 1620.0 * pitch_scale
    mod = np.sin(2.0 * math.pi * (f0 * 2.74) * t) * 0.45 * np.exp(-t / 0.06)
    steel = (
        0.55 * np.sin(2.0 * math.pi * f0 * t + mod)
        + 0.35 * np.sin(2.0 * math.pi * (f0 * 1.92) * t)
        + 0.15 * np.sin(2.0 * math.pi * (f0 * 3.18) * t)
    ) * env_exp(t, attack=0.012, tau=0.055, t0=0.022) * 0.22

    # Warm low-mid swing momentum body
    body = pitch_sweep_sine(t, 220.0 * pitch_scale, 86.0 * pitch_scale, curve=0.8)
    body *= env_exp(t, attack=0.022, tau=0.058, t0=0.010) * 0.36

    mix = whoosh + air_cut + steel + body
    mix = add_studio_reverb(mix, rng, decay=0.09, wet=0.12)
    return master_clip(mix, fade_in_ms=4.0, fade_out_ms=20.0)


def synth_dodge(variant: int) -> np.ndarray:
    """2. combat.dodge (2 variations, ~0.28s): swift aerodynamic dash whoosh + soft cloth rush."""
    rng = np.random.default_rng(2001 + variant * 53)
    dur = [0.27, 0.29][variant]
    ps = [1.05, 0.94][variant]
    t = time_axis(dur)

    # Rising-then-falling velocity wind rush
    half = dur * 0.34
    rise = sweeping_noise_whoosh(rng, t, 320.0 * ps, 1550.0 * ps, q_bw=0.65)
    rise *= np.exp(-((t - half * 0.7) / 0.055) ** 2) * 0.85
    tail = sweeping_noise_whoosh(rng, t, 1400.0 * ps, 280.0 * ps, q_bw=0.62)
    tail *= env_exp(t, attack=0.035, tau=0.085, t0=0.045) * 1.05

    # Soft cloth/cloak whip flutter
    cloth = sos_bandpass(rng.standard_normal(len(t)), 900.0 * ps, 2600.0 * ps, order=2)
    cloth *= (0.7 + 0.3 * np.sin(2.0 * math.pi * 24.0 * t)) * env_exp(t, attack=0.020, tau=0.065, t0=0.035) * 0.26

    # Ground foot-push sub puff
    thump = pitch_sweep_sine(t, 135.0 * ps, 52.0 * ps, curve=0.7) * env_exp(t, attack=0.008, tau=0.045) * 0.42

    mix = rise + tail + cloth + thump
    mix = add_studio_reverb(mix, rng, decay=0.10, wet=0.14)
    return master_clip(mix, fade_in_ms=4.0, fade_out_ms=25.0)


def synth_perfect_dodge() -> np.ndarray:
    """3. combat.perfect_dodge (~0.55s): crystalline dual-realm harmonic chime + quick time-warp sub-sweep."""
    rng = np.random.default_rng(3001)
    dur = 0.56
    t = time_axis(dur)

    # Quick inward time-warp sub-sweep (signature ARPG bullet-time pulse!)
    warp = pitch_sweep_sine(t, 190.0, 44.0, curve=0.55) * env_exp(t, attack=0.008, tau=0.13) * 0.55
    # Crisp air-vacuum snap at t=0.035s
    snap = sweeping_noise_whoosh(rng, t, 650.0, 4400.0, q_bw=0.45) * np.exp(-((t - 0.045) / 0.035) ** 2) * 0.35

    # Dual-realm crystalline bell + jade chime chord (D5, A5, D6, E6, F#6)
    notes = [
        (587.33, 0.010, 0.24, 0.32),   # D5 warm anchor
        (880.00, 0.018, 0.28, 0.42),   # A5 fifth
        (1174.66, 0.028, 0.30, 0.38),  # D6 octave sparkle
        (1318.51, 0.045, 0.26, 0.24),  # E6 jade ninth
        (1760.00, 0.060, 0.22, 0.18),  # A6 crystal shimmer
    ]
    chime = np.zeros_like(t)
    for freq, t0, tau, amp in notes:
        fm = np.sin(2.0 * math.pi * (freq * 2.002) * t) * 0.28 * np.exp(-np.maximum(0.0, t - t0) / 0.07)
        chime += (
            np.sin(2.0 * math.pi * freq * t + fm)
            + 0.24 * np.sin(2.0 * math.pi * (freq * 2.995) * t) * np.exp(-np.maximum(0.0, t - t0) / 0.08)
        ) * env_exp(t, attack=0.004, tau=tau, t0=t0) * amp

    mix = warp + snap + chime
    mix = add_studio_reverb(mix, rng, decay=0.26, wet=0.28)
    return master_clip(mix, fade_in_ms=3.0, fade_out_ms=35.0)


def synth_stagger_break() -> np.ndarray:
    """4. combat.stagger_break (~0.85s): visceral heavy guard/crystal shatter + resonant deep shockwave thud."""
    rng = np.random.default_rng(4001)
    dur = 0.86
    t = time_axis(dur)

    # Massive sub-bass shockwave thud (145 Hz -> 34 Hz)
    boom = (
        pitch_sweep_sine(t, 148.0, 34.0, curve=0.45) * env_exp(t, attack=0.004, tau=0.26) * 0.95
        + pitch_sweep_sine(t, 76.0, 28.0, curve=0.7) * env_exp(t, attack=0.010, tau=0.34) * 0.50
    )

    # Heavy bronze/armor guard fracture clang
    clang = np.zeros_like(t)
    for ratio, amp, tau in ((1.0, 0.35, 0.32), (1.58, 0.28, 0.22), (2.41, 0.22, 0.16), (3.87, 0.16, 0.10)):
        f = 290.0 * ratio
        clang += np.sin(2.0 * math.pi * f * t + 0.6 * np.sin(2.0 * math.pi * f * 1.41 * t) * np.exp(-t / 0.06)) * env_exp(t, 0.003, tau) * amp

    # Visceral crisp crystal-guard shatter bursts (staggered micro-shards!)
    shatter = sos_bandpass(rng.standard_normal(len(t)), 1800.0, 8200.0, order=3) * env_exp(t, 0.002, 0.075) * 0.65
    for k in range(7):
        tk = 0.015 + k * 0.045 + rng.uniform(0.0, 0.018)
        fk = rng.uniform(2100.0, 5600.0)
        shatter += (
            np.sin(2.0 * math.pi * fk * t)
            + 0.45 * np.sin(2.0 * math.pi * (fk * 1.63) * t)
        ) * env_exp(t, 0.002, rng.uniform(0.045, 0.11), t0=tk) * (0.20 * (1.0 - k * 0.09))

    # Expanding shockwave air blast
    blast = sweeping_noise_whoosh(rng, t, 1400.0, 180.0, q_bw=0.75) * env_exp(t, 0.006, 0.24) * 0.55

    mix = boom + clang + shatter + blast
    mix = add_studio_reverb(mix, rng, decay=0.30, wet=0.26)
    return master_clip(mix, fade_in_ms=2.5, fade_out_ms=45.0)


def synth_flask_use() -> np.ndarray:
    """5. combat.flask_use (~0.70s): warm liquid sparkle + ascending restorative pentatonic chord."""
    rng = np.random.default_rng(5001)
    dur = 0.72
    t = time_axis(dur)

    # Warm liquid gulp & rising sparkle droplets (4 quick upward pitch blips)
    liquid = np.zeros_like(t)
    for k, (tk, f0, f1) in enumerate([(0.015, 360, 740), (0.065, 480, 960), (0.115, 620, 1180), (0.170, 760, 1420)]):
        liquid += pitch_sweep_sine(t, f0, f1, curve=0.7, t0=tk) * env_exp(t, 0.006, 0.032, t0=tk) * 0.28
    # Soft effervescent fizz air
    fizz = sos_bandpass(rng.standard_normal(len(t)), 2400.0, 6200.0, order=2) * env_exp(t, 0.030, 0.14, t0=0.02) * 0.14

    # Ascending warm restorative pentatonic chord (D5 -> E5 -> F#5 -> A5 -> D6)
    chord = np.zeros_like(t)
    for freq, t0, amp in [
        (587.33, 0.07, 0.34),   # D5
        (659.25, 0.13, 0.26),   # E5
        (739.99, 0.19, 0.34),   # F#5
        (880.00, 0.25, 0.38),   # A5
        (1174.66, 0.31, 0.34),  # D6
    ]:
        # Gentle warm harp/celesta timbre (fundamental + soft octave + subtle shimmer)
        chord += (
            np.sin(2.0 * math.pi * freq * t)
            + 0.28 * np.sin(2.0 * math.pi * (freq * 2.0) * t) * np.exp(-np.maximum(0.0, t - t0) / 0.12)
            + 0.09 * np.sin(2.0 * math.pi * (freq * 3.0) * t) * np.exp(-np.maximum(0.0, t - t0) / 0.08)
        ) * env_exp(t, attack=0.010, tau=0.22, t0=t0) * amp

    # Soft warm sub-pad cushion
    pad = np.sin(2.0 * math.pi * 293.66 * t) * env_exp(t, attack=0.08, tau=0.28, t0=0.06) * 0.22

    mix = liquid + fizz + chord + pad
    mix = add_studio_reverb(mix, rng, decay=0.28, wet=0.28)
    return master_clip(mix, fade_in_ms=5.0, fade_out_ms=40.0)


def synth_holy_slash(variant: int) -> np.ndarray:
    """6. skill.holy_slash (2 variations, ~0.48s): heavy broadsword cleave + bright golden metallic chord."""
    rng = np.random.default_rng(6001 + variant * 41)
    dur = [0.48, 0.50][variant]
    ps = [1.0, 0.93][variant]
    t = time_axis(dur)

    # Heavy broadsword air-cleave + visceral weight punch
    cleave = sweeping_noise_whoosh(rng, t, 1750.0 * ps, 260.0 * ps, q_bw=0.68) * env_ad(t, 0.055, 2.3) * 0.92
    punch = pitch_sweep_sine(t, 175.0 * ps, 50.0 * ps, curve=0.55) * env_exp(t, 0.008, 0.11, t0=0.025) * 0.72

    # Bright sanctuary golden metallic major chord (D4 + A4 + D5 + F#5 + A5)
    chord = np.zeros_like(t)
    for freq, amp, tau in [
        (293.66 * ps, 0.28, 0.26),
        (440.00 * ps, 0.34, 0.25),
        (587.33 * ps, 0.38, 0.24),
        (739.99 * ps, 0.30, 0.20),
        (880.00 * ps, 0.24, 0.18),
        (1760.0 * ps, 0.12, 0.12),
    ]:
        fm = np.sin(2.0 * math.pi * (freq * 2.0) * t) * 0.42 * np.exp(-np.maximum(0.0, t - 0.03) / 0.08)
        chord += np.sin(2.0 * math.pi * freq * t + fm) * env_exp(t, 0.014, tau, t0=0.032) * amp

    mix = cleave + punch + chord
    mix = add_studio_reverb(mix, rng, decay=0.26, wet=0.25)
    return master_clip(mix, fade_in_ms=4.0, fade_out_ms=35.0)


def synth_arcane_cast(variant: int) -> np.ndarray:
    """7. skill.arcane_cast (2 variations, ~0.55s): ethereal crystalline starwave shimmer + arcane mana surge."""
    rng = np.random.default_rng(7001 + variant * 47)
    dur = [0.54, 0.58][variant]
    ps = [1.0, 1.06][variant]
    t = time_axis(dur)

    # Soft mana pulse foundation (warm arcane swell, zero cartoonish glissando)
    pulse = pitch_sweep_sine(t, 165.0 * ps, 78.0 * ps, curve=0.75) * env_exp(t, 0.012, 0.14) * 0.34
    # Ethereal Starwave harmonic pad chord (E5 + B5 + F#6 with subtle shimmering detune)
    pad = np.zeros_like(t)
    for freq, amp in ((659.25, 0.24), (662.5, 0.14), (987.77, 0.20), (1479.98, 0.14)):
        pad += np.sin(2.0 * math.pi * (freq * ps) * t) * env_ad(t, attack=0.11, decay_pow=2.1) * amp

    # Airy magical mana-wind whoosh swell (smooth rising silk air)
    air = sweeping_noise_whoosh(rng, t, 520.0 * ps, 3400.0 * ps, q_bw=0.62) * env_ad(t, attack=0.13, decay_pow=2.2) * 0.48

    # Crystalline Starwave sparkle arpeggio (crisp glass/starlight bells)
    sparkle = np.zeros_like(t)
    crystal_freqs = [987.77, 1318.51, 1479.98, 1975.53, 2489.02, 2637.02]
    for i, f0 in enumerate(crystal_freqs):
        ti = 0.025 + i * 0.044
        f = f0 * ps
        fm = 0.32 * np.sin(2.0 * math.pi * (f * 2.002) * t) * np.exp(-np.maximum(0.0, t - ti) / 0.06)
        sparkle += (
            np.sin(2.0 * math.pi * f * t + fm)
            + 0.22 * np.sin(2.0 * math.pi * (f * 2.996) * t) * np.exp(-np.maximum(0.0, t - ti) / 0.07)
        ) * env_exp(t, 0.004, 0.17, t0=ti) * (0.24 - i * 0.015)

    mix = pulse + pad + air + sparkle
    mix = sos_lowpass(mix, 9200.0, order=2)
    mix = add_studio_reverb(mix, rng, decay=0.32, wet=0.34)
    return master_clip(mix, fade_in_ms=5.0, fade_out_ms=38.0)


def synth_sword_qi(variant: int) -> np.ndarray:
    """8. skill.sword_qi (2 variations, ~0.52s): sleek Eastern dragon-hum Jian sing (龙吟剑鸣) + slicing qi wind."""
    rng = np.random.default_rng(8001 + variant * 61)
    dur = [0.51, 0.54][variant]
    ps = [1.0, 0.92][variant]
    t = time_axis(dur)

    # High-velocity silky qi-blade wind slice
    wind = sweeping_noise_whoosh(rng, t, 2450.0 * ps, 460.0 * ps, q_bw=0.65) * env_ad(t, 0.036, 2.2) * 0.90

    # Iconic Eastern Dragon-Hum Jian Sing (龙吟剑鸣): richer warm singing steel without piercing screech!
    f_base = 523.25 * ps  # C5 / B4 rich singing blade resonance
    glide = 1.0 + 0.065 * np.exp(-t / 0.060) + 0.006 * np.sin(2.0 * math.pi * 10.0 * t)
    f_inst = f_base * glide
    ph1 = 2.0 * math.pi * np.cumsum(f_inst) / SR
    jian = (
        0.52 * np.sin(ph1 + 0.35 * np.sin(ph1 * 2.0) * np.exp(-t / 0.10)) * env_exp(t, 0.010, 0.25)
        + 0.32 * np.sin(ph1 * 2.002) * env_exp(t, 0.008, 0.19)
        + 0.16 * np.sin(ph1 * 2.996) * env_exp(t, 0.006, 0.12)
        + 0.08 * np.sin(ph1 * 4.015) * env_exp(t, 0.005, 0.07)
    )

    # Clean unsheathe steel-draw sheen transient at t=0.01s
    ting = (
        np.sin(2.0 * math.pi * (2093.0 * ps) * t) * 0.22
        + np.sin(2.0 * math.pi * (3136.0 * ps) * t) * 0.10
    ) * env_exp(t, 0.003, 0.055, t0=0.008)

    # Aerodynamic qi-wave body punch
    sub = pitch_sweep_sine(t, 230.0 * ps, 78.0 * ps, curve=0.65) * env_exp(t, 0.008, 0.095) * 0.44

    mix = wind + jian + ting + sub
    mix = sos_lowpass(mix, 7200.0, order=2)
    mix = add_studio_reverb(mix, rng, decay=0.28, wet=0.26)
    return master_clip(mix, fade_in_ms=3.0, fade_out_ms=35.0)


def synth_alkas_ignite() -> np.ndarray:
    """9. boss.alkas_ignite (~1.25s): deep volcanic bass swell + roaring ember ignition crackle."""
    rng = np.random.default_rng(9001)
    dur = 1.26
    t = time_axis(dur)

    # Deep volcanic sub-bass buildup -> explosive ignition bloom at t=0.24s
    pre_rumble = sos_lowpass(rng.standard_normal(len(t)), 140.0, order=3) * env_ad(np.minimum(t, 0.32), 0.18, 1.5) * 0.65
    ignite_sub = (
        pitch_sweep_sine(t, 125.0, 32.0, curve=0.45, t0=0.20) * env_exp(t, 0.018, 0.42, t0=0.20) * 1.10
        + np.sin(2.0 * math.pi * 48.0 * t + 0.8 * np.sin(2.0 * math.pi * 96.0 * t)) * env_exp(t, 0.06, 0.50, t0=0.22) * 0.42
    )

    # Roaring multi-band black-flame torrent
    roar_lo = sweeping_noise_whoosh(rng, t, 220.0, 960.0, q_bw=0.80) * env_exp(t, 0.055, 0.44, t0=0.19) * 0.85
    roar_hi = sweeping_noise_whoosh(rng, t, 2800.0, 620.0, q_bw=0.72) * env_exp(t, 0.030, 0.34, t0=0.22) * 0.72

    # Crisp ember crackle pops dancing across ignition tail (0.22s .. 1.10s)
    crackle = np.zeros_like(t)
    for _ in range(38):
        tk = rng.uniform(0.22, 1.08)
        idx = int(tk * SR)
        plen = min(len(t) - idx, int(rng.uniform(0.004, 0.014) * SR))
        if plen > 12:
            burst = rng.standard_normal(plen) * np.exp(-np.arange(plen) / (plen * 0.28))
            burst = sos_bandpass(burst, rng.uniform(2200, 4800), rng.uniform(5500, 9200), order=2)
            crackle[idx:idx + plen] += burst * rng.uniform(0.18, 0.42) * math.exp(-(tk - 0.22) / 0.55)

    # Dark cathedral brass-like ominous resonance
    brass = (
        np.sin(2.0 * math.pi * 110.0 * t + 1.1 * np.sin(2.0 * math.pi * 110.0 * t) * np.exp(-np.maximum(0, t - 0.22) / 0.35))
        * env_exp(t, 0.05, 0.45, t0=0.22) * 0.30
    )

    mix = pre_rumble + ignite_sub + roar_lo + roar_hi + crackle + brass
    mix = add_studio_reverb(mix, rng, decay=0.38, wet=0.28)
    return master_clip(mix, fade_in_ms=8.0, fade_out_ms=65.0)


def synth_pillar_shatter() -> np.ndarray:
    """10. boss.pillar_shatter (~1.05s): heavy basalt stone crack + crystalline collapse boom."""
    rng = np.random.default_rng(10001)
    dur = 1.06
    t = time_axis(dur)

    # Heavy seismic basalt impact + rumble
    impact = (
        pitch_sweep_sine(t, 160.0, 36.0, curve=0.45) * env_exp(t, 0.004, 0.32) * 1.00
        + sos_bandpass(rng.standard_normal(len(t)), 75.0, 380.0, order=3) * env_exp(t, 0.006, 0.36) * 0.85
    )

    # Sharp initial stone fracture crack + falling masonry debris thuds
    crack = sos_bandpass(rng.standard_normal(len(t)), 650.0, 3400.0, order=2) * env_exp(t, 0.002, 0.065) * 0.72
    debris = np.zeros_like(t)
    for k in range(10):
        tk = 0.09 + k * 0.072 + rng.uniform(0.0, 0.03)
        debris += (
            sos_bandpass(rng.standard_normal(len(t)), 140.0, 720.0, order=2)
            * env_exp(t, 0.004, rng.uniform(0.04, 0.09), t0=tk)
            * (0.36 * math.exp(-k * 0.16))
        )

    # Cascading crystalline holy-flame core shatter shards!
    crystals = np.zeros_like(t)
    for k in range(14):
        tk = 0.015 + k * 0.052 + rng.uniform(0.0, 0.025)
        f = rng.uniform(1650.0, 5400.0)
        crystals += (
            np.sin(2.0 * math.pi * f * t)
            + 0.40 * np.sin(2.0 * math.pi * (f * 1.72) * t)
        ) * env_exp(t, 0.002, rng.uniform(0.05, 0.14), t0=tk) * (0.22 * math.exp(-k * 0.12))

    mix = impact + crack + debris + crystals
    mix = add_studio_reverb(mix, rng, decay=0.36, wet=0.28)
    return master_clip(mix, fade_in_ms=3.0, fade_out_ms=55.0)


# =============================================================================
# Encoding, ffprobe Validation & sounds.json Generation
# =============================================================================

SOUND_CLIPS: List[Tuple[str, callable]] = [
    ("combat/basic_swing_1", lambda: synth_basic_swing(0)),
    ("combat/basic_swing_2", lambda: synth_basic_swing(1)),
    ("combat/basic_swing_3", lambda: synth_basic_swing(2)),
    ("combat/dodge_1",       lambda: synth_dodge(0)),
    ("combat/dodge_2",       lambda: synth_dodge(1)),
    ("combat/perfect_dodge", synth_perfect_dodge),
    ("combat/stagger_break", synth_stagger_break),
    ("combat/flask_use",     synth_flask_use),
    ("skill/holy_slash_1",   lambda: synth_holy_slash(0)),
    ("skill/holy_slash_2",   lambda: synth_holy_slash(1)),
    ("skill/arcane_cast_1",  lambda: synth_arcane_cast(0)),
    ("skill/arcane_cast_2",  lambda: synth_arcane_cast(1)),
    ("skill/sword_qi_1",     lambda: synth_sword_qi(0)),
    ("skill/sword_qi_2",     lambda: synth_sword_qi(1)),
    ("boss/alkas_ignite",    synth_alkas_ignite),
    ("boss/pillar_shatter",  synth_pillar_shatter),
]

SOUNDS_JSON_DATA: Dict[str, dict] = {
    "combat.basic_swing": {
        "subtitle": "subtitles.realmbridge.combat.basic_swing",
        "sounds": [
            {"name": "realmbridge:combat/basic_swing_1", "volume": 0.85, "pitch": 1.0},
            {"name": "realmbridge:combat/basic_swing_2", "volume": 0.85, "pitch": 1.0},
            {"name": "realmbridge:combat/basic_swing_3", "volume": 0.85, "pitch": 1.0},
        ],
    },
    "combat.dodge": {
        "subtitle": "subtitles.realmbridge.combat.dodge",
        "sounds": [
            {"name": "realmbridge:combat/dodge_1", "volume": 0.78, "pitch": 1.0},
            {"name": "realmbridge:combat/dodge_2", "volume": 0.78, "pitch": 1.0},
        ],
    },
    "combat.perfect_dodge": {
        "subtitle": "subtitles.realmbridge.combat.perfect_dodge",
        "sounds": [
            {"name": "realmbridge:combat/perfect_dodge", "volume": 0.95, "pitch": 1.0},
        ],
    },
    "combat.stagger_break": {
        "subtitle": "subtitles.realmbridge.combat.stagger_break",
        "sounds": [
            {"name": "realmbridge:combat/stagger_break", "volume": 1.0, "pitch": 1.0},
        ],
    },
    "combat.flask_use": {
        "subtitle": "subtitles.realmbridge.combat.flask_use",
        "sounds": [
            {"name": "realmbridge:combat/flask_use", "volume": 0.9, "pitch": 1.0},
        ],
    },
    "skill.holy_slash": {
        "subtitle": "subtitles.realmbridge.skill.holy_slash",
        "sounds": [
            {"name": "realmbridge:skill/holy_slash_1", "volume": 0.92, "pitch": 1.0},
            {"name": "realmbridge:skill/holy_slash_2", "volume": 0.92, "pitch": 1.0},
        ],
    },
    "skill.arcane_cast": {
        "subtitle": "subtitles.realmbridge.skill.arcane_cast",
        "sounds": [
            {"name": "realmbridge:skill/arcane_cast_1", "volume": 0.88, "pitch": 1.0},
            {"name": "realmbridge:skill/arcane_cast_2", "volume": 0.88, "pitch": 1.0},
        ],
    },
    "skill.sword_qi": {
        "subtitle": "subtitles.realmbridge.skill.sword_qi",
        "sounds": [
            {"name": "realmbridge:skill/sword_qi_1", "volume": 0.92, "pitch": 1.0},
            {"name": "realmbridge:skill/sword_qi_2", "volume": 0.92, "pitch": 1.0},
        ],
    },
    "boss.alkas_ignite": {
        "subtitle": "subtitles.realmbridge.boss.alkas_ignite",
        "sounds": [
            {"name": "realmbridge:boss/alkas_ignite", "volume": 1.0, "pitch": 1.0},
        ],
    },
    "boss.pillar_shatter": {
        "subtitle": "subtitles.realmbridge.boss.pillar_shatter",
        "sounds": [
            {"name": "realmbridge:boss/pillar_shatter", "volume": 1.0, "pitch": 1.0},
        ],
    },
}


def encode_and_probe(rel_path: str, samples: np.ndarray) -> dict:
    ogg_path = SOUNDS_DIR / f"{rel_path}.ogg"
    ogg_path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        wav_path = Path(td) / "clip.wav"
        sf.write(str(wav_path), samples, SR, subtype="PCM_24")
        cmd = [
            str(FFMPEG), "-y", "-hide_banner", "-loglevel", "error",
            "-i", str(wav_path),
            "-ac", "1", "-ar", str(SR),
            "-c:a", "libvorbis", "-q:a", "5",
            str(ogg_path),
        ]
        res = subprocess.run(cmd, capture_output=True, text=True)
        if res.returncode != 0:
            raise RuntimeError(f"ffmpeg failed for {rel_path}: {res.stderr}")

    probe_cmd = [
        str(FFPROBE), "-v", "error", "-select_streams", "a:0",
        "-show_entries", "stream=codec_name,channels,sample_rate,duration",
        "-of", "json", str(ogg_path),
    ]
    pres = subprocess.run(probe_cmd, capture_output=True, text=True)
    if pres.returncode != 0:
        raise RuntimeError(f"ffprobe failed for {rel_path}: {pres.stderr}")
    info = json.loads(pres.stdout)["streams"][0]
    assert info["codec_name"] == "vorbis", f"{rel_path}: bad codec {info['codec_name']}"
    assert int(info["channels"]) == 1, f"{rel_path}: expected mono, got {info['channels']}"
    assert int(info["sample_rate"]) == SR, f"{rel_path}: expected {SR}, got {info['sample_rate']}"
    dur = float(info["duration"])
    assert dur >= 0.15, f"{rel_path}: unexpectedly short duration {dur}s"
    return {
        "file": str(ogg_path.relative_to(REPO_ROOT)),
        "size_bytes": ogg_path.stat().st_size,
        "duration_s": round(dur, 3),
        "peak_dbfs": round(20.0 * math.log10(max(1e-9, float(np.max(np.abs(samples))))), 2),
    }


def validate_sounds_json() -> None:
    doc = json.loads(SOUNDS_JSON_PATH.read_text(encoding="utf-8"))
    assert len(doc) == 10, f"Expected 10 sound events, got {len(doc)}"
    for ev_key, body in doc.items():
        assert body.get("subtitle") == f"subtitles.realmbridge.{ev_key}", f"Bad subtitle for {ev_key}"
        entries = body.get("sounds", [])
        assert entries, f"Empty sounds list for {ev_key}"
        for ent in entries:
            assert "type" not in ent, f"{ev_key}: must NOT use type=event, got {ent}"
            name = ent["name"]
            assert name.startswith("realmbridge:"), f"Unexpected namespace in {name}"
            rel = name.split(":", 1)[1]
            p = SOUNDS_DIR / f"{rel}.ogg"
            assert p.exists() and p.stat().st_size > 1000, f"Missing/corrupt OGG: {p}"


def main() -> int:
    assert FFMPEG.exists() and FFPROBE.exists(), "FFmpeg/FFprobe missing at E:\\ffmpeg\\bin"
    print(f"[Audio] Synthesizing {len(SOUND_CLIPS)} procedural ARPG OGG Vorbis sound effects...")
    reports = []
    for rel, fn in SOUND_CLIPS:
        samples = fn()
        rep = encode_and_probe(rel, samples)
        reports.append(rep)
        print(f"  OK  {rel:22s} | {rep['duration_s']:.3f}s | {rep['size_bytes']:6d} B | peak {rep['peak_dbfs']:.2f} dBFS")

    SOUNDS_JSON_PATH.parent.mkdir(parents=True, exist_ok=True)
    with open(SOUNDS_JSON_PATH, "w", encoding="utf-8", newline="\n") as f:
        json.dump(SOUNDS_JSON_DATA, f, indent=2, ensure_ascii=False)
        f.write("\n")

    validate_sounds_json()
    print(f"[PASS] All {len(reports)} OGG Vorbis files encoded & ffprobe-verified; sounds.json 10/10 events validated!")
    return 0


if __name__ == "__main__":
    sys.exit(main())
