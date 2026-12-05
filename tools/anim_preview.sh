#!/usr/bin/env bash
# Renders the mod's animations outside the game (GIFs, frame sheets and value charts), running the mod's own
# animation code. Needs only a JDK (17+).
#
# Usage: tools/anim_preview.sh [output dir]   (default: build/anim-preview)
set -euo pipefail

cd "$(dirname "$0")/.."
OUTPUT="${1:-build/anim-preview}"
CLASSES="build/anim-preview-classes"

rm -rf "$CLASSES"
mkdir -p "$CLASSES" "$OUTPUT"

# The mod's pure animation code (no Minecraft classes) plus the preview tool itself.
javac -proc:none -encoding UTF-8 -d "$CLASSES" \
    src/main/java/com/example/bubblegun/client/anim/*.java \
    src/main/java/com/example/bubblegun/client/anim/motion/*.java \
    src/main/java/com/example/bubblegun/client/anim/motion/warrior/*.java \
    src/main/java/com/example/bubblegun/mop/MopAnimation.java \
    src/main/java/com/example/bubblegun/warrior/WarriorMove.java \
    src/main/java/com/example/bubblegun/warrior/WarriorWeaponSpec.java \
    src/main/java/com/example/bubblegun/warrior/weapon/WarriorSpecs.java \
    src/preview/stubs/org/jetbrains/annotations/Nullable.java \
    src/preview/java/com/example/bubblegun/preview/*.java

java -Djava.awt.headless=true -cp "$CLASSES" com.example.bubblegun.preview.AnimPreview src/main/resources "$OUTPUT"
echo "previews written to $OUTPUT"
