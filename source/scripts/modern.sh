#!/bin/bash
set -eu
P="$HOME/Library/Application Support/PrismLauncher"
export JAVA_HOME="$P/java/java-runtime-epsilon/jre.bundle/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
v=$1
d=modern/$v
J="$P/libraries/com/mojang/minecraft/26.3/minecraft-26.3-client.jar"
A="$P/instances/26.3/minecraft/.fabric/processedMods"
if [[ "$v" == 26.2 ]];then J=modern/client.jar; A=modern/META-INF/jars;fi
deps=$(find "$P/libraries" -name '*.jar' ! -path '*/com/mojang/minecraft/*' ! -path '*/net/fabricmc/intermediary/*' | paste -sd: -)
python3 port.py "$v"
mkdir -p "$d/classes"
auth="$P/libraries/com/mojang/authlib/10.0.77/authlib-10.0.77.jar"
if [[ "$v" == 26.2 ]];then auth=modern/authlib.jar;fi
javac -proc:none -cp "$J:modern/xaero$v.jar:$auth:$A/*:$deps" -d "$d/classes" "$d"/*.java
jar cf "$d/cruise.jar" -C "$d/classes" . -C "$d/resources" .
