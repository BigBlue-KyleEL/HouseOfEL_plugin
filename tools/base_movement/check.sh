#!/bin/bash
# The movement port and the weapon legs against Kyle's numbers, without the game:
#   bash check.sh "<MC 3D Assets/Player Base Movement folder>" [more clip jsons]
H=$(cd "$(dirname "$0")" && pwd -W 2>/dev/null || pwd); J=${JAVA_HOME:-"C:/Program Files/Eclipse Adoptium/jdk-25.0.4.7-hotspot"}; O=$(cygpath -m "$(mktemp -d)")
G=$O; for n in gson-2 joml-1 netty-buffer-4 netty-common-4 log4j-api-2 log4j-core-2 log4j-slf4j2 slf4j-api-2 guava-3 fastutil-8; do j=$(find ~/.gradle/caches/modules-2 -name "$n*.jar" ! -name '*sources*' | head -1); [ -n "$j" ] && G="$G;$(cygpath -m "$j")"; done
for j in "$H"/../../fabric/libs/*.jar; do G="$G;$j"; done
F="$H/../../fabric/src/client"; R="$F/resources/assets/houseofel"; P=$1; shift
"$J/bin/javac" -nowarn -proc:none -d "$O" -cp "$G" "$F"/java/com/houseofel/fabric/base/{BaseTables,Body,Mover,ClipLegs}.java "$H"/Check*.java || exit 1
B="$R/base_movement.bin"; C=com.houseofel.fabric.base
"$J/bin/java" -cp "$G" $C.Check "$B" "$P" >"$O/1" 2>&1 & p1=$!
"$J/bin/java" -Dmore="$H/weapon-legs-more.json" -cp "$G" $C.CheckClips "$B" "$P" "$R"/player_animations/*.json "$@" >"$O/2" 2>&1 & p2=$!
"$J/bin/java" -cp "$G" $C.CheckGaits "$B" "$P" "$R/hadal_clips.bin" "$R"/player_animations/*.json "$@" >"$O/3" 2>&1 & p3=$!
bad=0; for p in $p1 $p2 $p3; do wait $p || bad=1; done
cat "$O"/[123]; rm -r "$O"; exit $bad
