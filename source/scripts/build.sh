#!/bin/bash
set -eu
P="$HOME/Library/Application Support/PrismLauncher"; I="$P/instances/Fabric 1.21.4"; G="$I/MetalMC/.gradle-user-home"; M="$I/minecraft"; export JAVA_HOME="$P/java/java-runtime-delta/jre.bundle/Contents/Home"; export PATH="$JAVA_HOME/bin:$PATH"; X=$(echo "$M"/mods/xaerominimap*.jar); N=$(find "$G/caches/fabric-loom/minecraftMaven" -name 'minecraft-merged-1*.jar' | head -1); 
D="$G/caches/modules-2/files-2.1"
deps=$(find "$I/MetalMC/.gradle/loom-cache/remapped_mods" "$D" -name '*.jar' ! -name '*sources*' ! -name '*natives*' | paste -sd: -)
mkdir -p classes
javac -proc:none --release 21 -cp "$N:$X:$deps" -d classes src/cruise/*.java
jar cf raw.jar -C classes . -C resources .
java -cp "$deps" net.fabricmc.tinyremapper.Main raw.jar cruise.jar "$G"/caches/fabric-loom/1.21.4/net*/mappings.tiny named intermediary "$N"
javac -cp classes -d tests Test.java
java -ea -cp classes:tests cruise.Test
