#!/usr/bin/env python3
"""Measures the vanilla samples behind Nocten's interface sounds (Fx.Sound). Nothing is copied or shipped.

Nocten has no audio files of its own: every interface sound is a vanilla sound event at a lowered volume and a raised
pitch. This reads the game's asset cache (default: Loom's, ~/.gradle/caches/fabric-loom/assets, index 26.4.1-36),
decodes each sample with ffmpeg and prints a Markdown table. Needs ffmpeg and python3 only (no numpy).
Usage: tools/measure_sounds.py [assets_dir] [index_name]
"""
import array, cmath, json, math, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1] if len(sys.argv) > 1 else Path.home() / ".gradle/caches/fabric-loom/assets")
index = sys.argv[2] if len(sys.argv) > 2 else "26.4.1-36"
objs = json.load(open(root / "indexes" / f"{index}.json"))["objects"]

def blob(name):
    h = objs[f"minecraft/sounds/{name}.ogg"]["hash"]
    return root / "objects" / h[:2] / h

# Fx.Sound -> (event, sample, sounds.json per-sample volume). Event volume and pitch are copied from Fx.sound().
SAMPLES = [
    ("HOVER", "ui.button.click", "random/click_stereo", 1.0, 0.035, 2.0),
    ("CLICK", "ui.button.click", "random/click_stereo", 1.0, 0.14, 1.55),
    ("ON", "ui.button.click", "random/click_stereo", 1.0, 0.12, 1.85),
    ("OFF", "ui.button.click", "random/click_stereo", 1.0, 0.12, 1.45),
    ("TICK", "block.note_block.hat", "note/hat", 1.0, 0.08, 1.6),
    ("OPEN", "ui.toast.in", "ui/toast/in", 0.4, 0.22, 1.25),
    ("BACK", "ui.toast.out", "ui/toast/out", 0.4, 0.18, 1.35),
    ("APPLY a", "block.amethyst_block.chime", "block/amethyst/shimmer", 0.2, 0.4, 1.2),
    ("APPLY b", "block.note_block.chime", "note/icechime", 1.0, 0.12, 1.5),
]

def decode(path, pitch):
    # Pitch is a playback-rate change in Minecraft: resample, so duration shrinks and the spectrum shifts up.
    cmd = ["ffmpeg", "-v", "error", "-f", "ogg", "-i", str(path), "-ac", "1", "-ar", "44100",
           "-af", f"asetrate=44100*{pitch},aresample=44100", "-f", "s16le", "-"]
    a = array.array("h"); a.frombytes(subprocess.run(cmd, capture_output=True, check=True).stdout)
    return [x / 32768 for x in a]

def true_peak_db(path):
    out = subprocess.run(["ffmpeg", "-nostats", "-f", "ogg", "-i", str(path), "-af", "ebur128=peak=true", "-f", "null", "-"],
                         capture_output=True, text=True).stderr
    return float(out.split("True peak:")[1].split("Peak:")[1].split("dBFS")[0])

def fft(x):
    n = len(x)
    if n == 1: return x
    e, o = fft(x[0::2]), fft(x[1::2])
    t = [cmath.exp(-2j * math.pi * k / n) * o[k] for k in range(n // 2)]
    return [e[k] + t[k] for k in range(n // 2)] + [e[k] - t[k] for k in range(n // 2)]

def centroid(x):
    n = 1
    while n < min(len(x), 8192): n *= 2
    seg = x[:n] + [0.0] * (n - len(x[:n]))
    spec = fft([s * (0.5 - 0.5 * math.cos(2 * math.pi * i / n)) for i, s in enumerate(seg)])
    mags = [abs(c) for c in spec[: n // 2]]
    tot = sum(mags)
    return sum(m * k * 44100 / n for k, m in enumerate(mags)) / tot if tot else 0

def db(v): return 20 * math.log10(v) if v > 0 else -120.0

print("| Fx.Sound | Event | Sample | Dur (ms) | Sample peak dBFS | True peak dBFS | RMS dBFS (active) | Gain applied dB | Played RMS dBFS | Centroid Hz | DC | First/last sample dBFS | Lead/trail silence ms |")
print("|---|---|---|---|---|---|---|---|---|---|---|---|---|")
for name, ev, sample, sv, vol, pitch in SAMPLES:
    p = blob(sample)
    x = decode(p, pitch)
    pk = max(abs(s) for s in x)
    thr = 10 ** (-60 / 20)
    act = [i for i, s in enumerate(x) if abs(s) > thr]
    a, b = (act[0], act[-1]) if act else (0, 0)
    seg = x[a:b + 1] or [0.0]
    rms = math.sqrt(sum(s * s for s in seg) / len(seg))
    gain = db(sv * vol)
    print(f"| {name} | `{ev}` | `{sample}` | {len(x) / 44.1:.0f} | {db(pk):.1f} | {true_peak_db(p):.1f} | {db(rms):.1f} | {gain:.1f} | {db(rms) + gain:.1f} | "
          f"{centroid(x):.0f} | {sum(x) / len(x):+.4f} | {db(abs(x[0])):.0f} / {db(abs(x[-1])):.0f} | {a / 44.1:.0f} / {(len(x) - 1 - b) / 44.1:.0f} |")
