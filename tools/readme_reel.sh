#!/bin/sh
# Builds the README images from real client game test captures:
#   docs/assets/readme/reel.apng  the opening frames (motion-intro-*), then a lap round the theme cards (onboarding,
#                                 reel-theme-*); reel.jpg is its still for reduced motion;
#   docs/assets/readme/hero.jpg   the README lockup (lockup-dark.svg) over the bottom of a HUD capture: the settled slot
#                                 change (motion-lines-0700: the vanilla diamond sword with its vanilla enchantment).
# usage: tools/readme_reel.sh <screenshots-with-intro-frames> <screenshots-with-reel-frames>
#   (both are usually fabric/v26_4/build/run/clientGameTest/screenshots of the motion and onboarding runs)
set -e
A="$1"; B="$2"; OUT=docs/assets/readme
TMP="${CLAUDE_JOB_DIR:-${TMPDIR:-/tmp}}/nocten-reel.$$"; mkdir -p "$TMP"; L="$TMP/list"
trap 'rm -rf "$TMP"' EXIT
for ms in 0000 0060 0120 0180 0240 0340 0460 0560 0700; do
  f=$(ls "$A"/*_motion-intro-$ms.png | tail -1)
  echo "file '$f'" >> "$L"; echo "duration 0.1" >> "$L"
done
for f in "$B"/*_onboarding.png "$B"/*_reel-theme-[1-5].png; do echo "file '$f'" >> "$L"; echo "duration 1.1" >> "$L"; done
echo "file '$f'" >> "$L"
ffmpeg -y -loglevel error -f concat -safe 0 -i "$L" -vf "scale=880:-2:flags=lanczos,fps=25" -plays 0 -f apng "$OUT/reel.apng"
magick "$(ls "$B"/*_reel-theme-2.png | tail -1)" -resize 880x -quality 90 "$OUT/reel.jpg"
# hero: 1920 x 490, the lockup 96 px tall, centred in the upper part of the crop
rsvg-convert -h 96 -o "$TMP/lockup.png" "$OUT/lockup-dark.svg"
# a night-coloured scrim behind the lockup keeps it legible over a bright day scene (the HUD below is untouched)
magick -size 1920x260 gradient:'rgba(13,13,16,0.72)-rgba(13,13,16,0)' "$TMP/scrim.png"
magick "$(ls "$A"/*_motion-lines-0700.png | tail -1)" -gravity south -crop 1920x490+0+0 +repage \
  "$TMP/scrim.png" -gravity north -composite \
  "$TMP/lockup.png" -gravity north -geometry +0+44 -composite -quality 90 "$OUT/hero.jpg"
ls -la "$OUT"/reel.* "$OUT"/hero.jpg
