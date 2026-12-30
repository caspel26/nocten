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
| CLICK | 15 | `ui.button.click` | 0.10 (was 0.14) | 1.55 ± 0.05 |
| ON | 3 | `ui.button.click` | 0.09 (was 0.12) | 1.85 |
| OFF | 4 | `ui.button.click` | 0.09 (was 0.12) | 1.45 |
| TICK | 7 | `block.note_block.hat` | 0.06 (was 0.08) | 1.6 ± 0.05 |
| OPEN | 1 | `ui.toast.in` | 1.0 (was 0.22) | 1.25 ± 0.03 |
| BACK | 4 | `ui.toast.out` | 1.0 (was 0.18) | 1.35 ± 0.03 |
| APPLY | 5 | `block.amethyst_block.chime` + `block.note_block.chime` | 1.0 (was 0.4) + 0.12 | 1.2, 1.5 |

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
| CLICK | `random/click_stereo` | 192 | -2.1 | -0.3 | -24.6 | -20.0 | -44.6 | 6404 | +0.0001 | -61 / -120 | 0 / 102 |
| ON | `random/click_stereo` | 161 | -2.1 | -0.3 | -24.7 | -20.9 | -45.6 | 7187 | +0.0001 | -60 / -120 | 0 / 86 |
| OFF | `random/click_stereo` | 205 | -2.2 | -0.3 | -24.6 | -20.9 | -45.5 | 6100 | +0.0001 | -61 / -120 | 0 / 109 |
| TICK | `note/hat` | 35 | -1.5 | -0.7 | -20.9 | -24.4 | -45.4 | 7848 | +0.0001 | -26 / -90 | 0 / 8 |
| OPEN | `ui/toast/in` | 1346 | -24.0 | -21.8 | -43.9 | -8.0 | -51.9 | 2337 | +0.0000 | -120 / -90 | 103 / 723 |
| BACK | `ui/toast/out` | 1253 | -27.0 | -24.4 | -44.8 | -8.0 | -52.7 | 1820 | -0.0000 | -90 / -90 | 10 / 647 |
| APPLY (chime) | `block/amethyst/shimmer` | 3921 | -29.5 | -29.5 | -49.0 | -14.0 | -63.0 | 8417 | -0.0000 | -120 / -120 | 15 / 1117 |
| APPLY (bell) | `note/icechime` | 800 | -15.7 | -15.7 | -32.3 | -18.4 | -50.7 | 5367 | -0.0001 | -59 / -120 | 0 / 95 |

Before the 2026-12-30 balance pass the same table read: CLICK -41.7, ON -43.1, OFF -43.0, TICK -42.9, OPEN -65.0,
BACK -67.6, APPLY chime -71.0 (HOVER and the bell unchanged): a 29 dB spread.

Reproduce: `python3 tools/measure_sounds.py [assets_dir] [index_name]` (ffmpeg and python3, no numpy).

## What the numbers say

- **Nothing to fix in the files**: there are none of ours. DC offset is negligible everywhere. Starts and ends are
  near silence (at most -57 dBFS) except TICK, whose 35 ms hat starts at -26 dBFS. That is a percussive attack, probably
  intended, and not a click from a missing fade. Whether it is audible as a click is unknown.
- **Peaks**: the click and hat samples peak at -0.3 and -0.7 dBTP, over the -1 dBTP line, but they are vanilla samples
  and are played 17 to 29 dB down, so nothing near clipping reaches the output.
- **Balance (changed 2026-12-30, from these numbers)**: the played RMS used to span -41.7 (CLICK) to -71.0 dBFS (the
  amethyst shimmer), 29 dB, with OPEN and BACK 22 to 25 dB under CLICK. The event volumes in `Fx.sound` were set so the
  numbers line up instead: the pointer family (HOVER, CLICK, ON, OFF, TICK) now plays at -44.6 to -53.8 (9.2 dB, HOVER
  softest on purpose), the navigation pair (OPEN, BACK) at -51.9 and -52.7, 7 to 8 dB under CLICK instead of 23 to 26,
  and the APPLY bell at -50.7 with its shimmer layer at -63.0 (12.3 dB under the bell; it is a tail, the bell carries
  the cue). Every sound is between -44.6 and -53.8 dBFS; the loudest is 2.9 dB quieter than before, so the set as a
  whole got quieter. The toasts and the shimmer could only come up to full event volume (1.0): the game's
  `sounds.json` already takes them to 0.4 and 0.2, and Nocten keeps event volumes at or below 1. RMS is not loudness
  (spectrum and duration matter: the toasts are long and dark, the click short and bright), so this is computed
  balance, not heard balance. Still nobody has listened.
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
