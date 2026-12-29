#!/bin/sh
# Builds docs/assets/readme/reel.apng (and reel.png, the still for reduced motion) from real client game test captures:
# the opening frames (motion-intro-*) followed by a lap round the theme cards (reel-theme-*, onboarding).
# usage: tools/readme_reel.sh <screenshots-with-intro-frames> <screenshots-with-reel-frames>
set -e
A="$1"; B="$2"; OUT=docs/assets/readme; L=$(mktemp)
for ms in 0000 0120 0240 0360 0480 0600 0720 0860 1000 1200 1500 1900; do
  f=$(ls "$A"/*_motion-intro-$ms.png | tail -1)
  echo "file '$f'" >> "$L"; echo "duration 0.14" >> "$L"
done
for f in "$B"/*_onboarding.png "$B"/*_reel-theme-[1-5].png; do echo "file '$f'" >> "$L"; echo "duration 1.1" >> "$L"; done
echo "file '$f'" >> "$L"
ffmpeg -y -loglevel error -f concat -safe 0 -i "$L" -vf "scale=880:-2:flags=lanczos,fps=25" -plays 0 -f apng "$OUT/reel.apng"
cp "$(ls "$B"/*_reel-theme-2.png | tail -1)" /tmp/_still.png
magick /tmp/_still.png -resize 880x -quality 90 "$OUT/reel.jpg"
ls -la "$OUT"/reel.*
