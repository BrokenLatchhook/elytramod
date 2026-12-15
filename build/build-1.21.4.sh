#!/bin/bash
# Builds the 1.21.4 jar from source/ into build/ (same steps as source/scripts/build.sh, with explicit paths).
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/source"; OUT="$ROOT/build"
P="$HOME/Library/Application Support/PrismLauncher"; I="$P/instances/Fabric 1.21.4"; G="$I/MetalMC/.gradle-user-home"; M="$I/minecraft"
export JAVA_HOME="$P/java/java-runtime-delta/jre.bundle/Contents/Home"; export PATH="$JAVA_HOME/bin:$PATH"
X=$(echo "$M"/mods/xaerominimap*.jar)
N=$(find "$G/caches/fabric-loom/minecraftMaven" -name 'minecraft-merged-1*.jar' | head -1)
D="$G/caches/modules-2/files-2.1"
deps=$(find "$I/MetalMC/.gradle/loom-cache/remapped_mods" "$D" -name '*.jar' ! -name '*sources*' ! -name '*natives*' | paste -sd: -)
rm -rf "$OUT/classes" "$OUT/raw.jar" "$OUT/cruise.jar"; mkdir -p "$OUT/classes"
javac -proc:none --release 21 -Xlint:-deprecation -cp "$N:$X:$deps" -d "$OUT/classes" "$SRC"/src/cruise/*.java
jar cf "$OUT/raw.jar" -C "$OUT/classes" . -C "$SRC/resources" .
java -cp "$deps" net.fabricmc.tinyremapper.Main "$OUT/raw.jar" "$OUT/cruise.jar" "$G"/caches/fabric-loom/1.21.4/net*/mappings.tiny named intermediary "$N"
echo "built $OUT/cruise.jar"
