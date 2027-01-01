#!/bin/sh
# Rebuilds the game files inside the Android app after changing anything in game/.
# Needs Godot 4.7 with its Android export templates: GODOT=/path/to/godot sh tools/export-game.sh
set -e
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
"${GODOT:-godot}" --headless --path game --import
"${GODOT:-godot}" --headless --path game --export-debug Android "$tmp/game.apk"
unzip -q "$tmp/game.apk" 'assets/*' -d "$tmp"
rm -rf app/src/main/assets
cp -r "$tmp/assets" app/src/main/assets
rm -rf "$tmp"
