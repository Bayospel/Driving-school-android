#!/bin/sh
# Rebuilds the game files inside the Android app from game/. GitHub runs this on every build,
# so models uploaded to game/models/custom are included without any other step.
# Needs only the Godot 4.7 editor: GODOT=/path/to/godot sh tools/export-game.sh
set -e
cd "$(dirname "$0")/.."
godot="${GODOT:-godot}"
tmp=$(mktemp -d)
"$godot" --headless --path game --import || true
"$godot" --headless --path game --export-pack Android "$tmp/game.zip"
mkdir "$tmp/assets"
unzip -q "$tmp/game.zip" -d "$tmp/assets"
test -f "$tmp/assets/project.binary"
cp tools/_cl_ "$tmp/assets/_cl_"
rm -rf app/src/main/assets
cp -r "$tmp/assets" app/src/main/assets
rm -rf "$tmp"
