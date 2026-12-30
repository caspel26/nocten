# Sounds

Measured, not heard. Nobody has listened to these sounds, and neither did the agent that wrote this page. The numbers
below come from `tools/measure_sounds.py`, which decodes samples with ffmpeg. They say how loud and how long a sound is.
They cannot say whether it is pleasant.

## What Nocten ships

**No audio files.** `fabric/common/resources/assets/nocten/` has `font`, `lang`, `pulse` and `textures`, nothing under
`sounds`, and there is no `sounds.json`. No generator script exists (`tools/` only makes sprites). Every interface sound is
a vanilla sound event played by `Fx.sound` (`fabric/common/client/java/dev/caspel/nocten/fabric/Fx.java`) at a low volume
and a raised pitch. Nocten therefore bundles no Mojang audio, and there was nothing of Nocten's own to normalise or
regenerate. The samples below belong to the game; they were only read from the local asset cache to be measured, and
nothing was copied into the repository.

## Events

| Fx.Sound | Where it is used (calls) | Vanilla event | Event volume | Pitch |
|---|---|---|---|---|
| HOVER | 5 | `ui.button.click` | 0.035 | 2.0 ± 0.04 |
| CLICK | 15 | `ui.button.click` | 0.14 | 1.55 ± 0.05 |
| ON | 3 | `ui.button.click` | 0.12 | 1.85 |
| OFF | 4 | `ui.button.click` | 0.12 | 1.45 |
| TICK | 7 | `block.note_block.hat` | 0.08 | 1.6 ± 0.05 |
| OPEN | 1 | `ui.toast.in` | 0.22 | 1.25 ± 0.03 |
| BACK | 4 | `ui.toast.out` | 0.18 | 1.35 ± 0.03 |
| APPLY | 5 | `block.amethyst_block.chime` + `block.note_block.chime` | 0.4 + 0.12 | 1.2, 1.5 |

HOVER is throttled to one per 45 ms and TICK to one per 35 ms.

## Measurements

Game assets index 26.4.1-36, from Loom's cache, mono, 44.1 kHz. Pitch is applied as a playback-rate change (shorter,
brighter), as the game does. "Gain applied" is event volume times the sample's own volume in the game's `sounds.json`
(0.4 for the toasts, 0.2 for the amethyst shimmer). "Played RMS" is the sample's RMS over its active part plus that gain.
It is a rough level, not LUFS: ITU gating needs 400 ms and discards these clips (the click reads as -70 LUFS
integrated), so RMS is used instead. True peak is of the unpitched sample. Silence means below -60 dBFS. The game's
distance and category gains are not included.

| Fx.Sound | Sample | Dur (ms) | Sample peak dBFS | True peak dBFS | RMS dBFS | Gain dB | Played RMS dBFS | Centroid Hz | DC | First / last sample dBFS | Lead / trail silence ms |
|---|---|---|---|---|---|---|---|---|---|---|---|
| HOVER | `random/click_stereo` | 149 | -2.4 | -0.3 | -24.7 | -29.1 | -53.8 | 7323 | +0.0001 | -57 / -120 | 0 / 79 |
| CLICK | `random/click_stereo` | 192 | -2.1 | -0.3 | -24.6 | -17.1 | -41.7 | 6404 | +0.0001 | -61 / -120 | 0 / 102 |
| ON | `random/click_stereo` | 161 | -2.1 | -0.3 | -24.7 | -18.4 | -43.1 | 7187 | +0.0001 | -60 / -120 | 0 / 86 |
| OFF | `random/click_stereo` | 205 | -2.2 | -0.3 | -24.6 | -18.4 | -43.0 | 6100 | +0.0001 | -61 / -120 | 0 / 109 |
| TICK | `note/hat` | 35 | -1.5 | -0.7 | -20.9 | -21.9 | -42.9 | 7848 | +0.0001 | -26 / -90 | 0 / 8 |
| OPEN | `ui/toast/in` | 1346 | -24.0 | -21.8 | -43.9 | -21.1 | -65.0 | 2337 | +0.0000 | -120 / -90 | 103 / 723 |
| BACK | `ui/toast/out` | 1253 | -27.0 | -24.4 | -44.8 | -22.9 | -67.6 | 1820 | -0.0000 | -90 / -90 | 10 / 647 |
| APPLY (chime) | `block/amethyst/shimmer` | 3921 | -29.5 | -29.5 | -49.0 | -21.9 | -71.0 | 8417 | -0.0000 | -120 / -120 | 15 / 1117 |
| APPLY (bell) | `note/icechime` | 800 | -15.7 | -15.7 | -32.3 | -18.4 | -50.7 | 5367 | -0.0001 | -59 / -120 | 0 / 95 |

Reproduce: `python3 tools/measure_sounds.py [assets_dir] [index_name]` (ffmpeg and python3, no numpy).

## What the numbers say

- **Nothing to fix in the files**: there are none of ours. DC offset is negligible everywhere. Starts and ends are
  near silence (at most -57 dBFS) except TICK, whose 35 ms hat starts at -26 dBFS. That is a percussive attack, probably
  intended, and not a click from a missing fade. Whether it is audible as a click is unknown.
- **Peaks**: the click and hat samples peak at -0.3 and -0.7 dBTP, over the -1 dBTP line, but they are vanilla samples
  and are played 17 to 29 dB down, so nothing near clipping reaches the output.
- **Balance, a concern but not changed**: the played RMS spans -41.7 (CLICK) to -71.0 dBFS (the amethyst shimmer), a
  spread of about 29 dB; the click family sits at -42 to -54, the toast pair at -65 and -68. On paper OPEN and BACK are
  22 to 25 dB below CLICK, and the APPLY chime is quieter still, though it is the "success" cue. The bell half of APPLY
  (-50.7) is probably what is heard. Ear loudness also depends on the spectrum and duration, so a spread in RMS is not
  proof of an imbalance, only a reason to listen. The fix would be a higher event volume for OPEN, BACK and the chime in
  `Fx.sound`. That is Java code, outside this pass, and it should be tuned by ear, so it was left alone. Written down in
  `docs/NEXT.md`.
- Pitch also shifts the sample: the amethyst shimmer at 1.2 lasts about 3.9 s with a 1.1 s silent tail, so APPLY rings
  long. Never listened to.

## Volume and the toggle (checked in code)

- **Master and category volume**: `HudBridge.uiSound` plays `SimpleSoundInstance.forUI(...)`. The 26.4.1 bytecode
  (`javap`) shows `forUI` creating the instance in `SoundSource.UI` with `Attenuation.NONE`, so the game's master
  volume and that category's volume apply to every Nocten sound. Not checked by ear, and not checked for 26.3 (the shim
  exists for a different signature, `SoundEvent` instead of `Holder`).
- **Toggle**: Settings > Accessibility > **Interface sounds** (`ClientPrefs.interfaceSounds`, on by default, stored per
  computer as `a11y.interfaceSounds`). `Fx.sound` returns first when it is off, and any playback failure is swallowed.
- The game test only asserts that the calls happen (docs/status.md).
