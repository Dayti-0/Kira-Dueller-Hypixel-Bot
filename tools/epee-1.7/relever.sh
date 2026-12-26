#!/usr/bin/env bash
# Lance un vrai Minecraft 1.7.10 et relève où l'épée y est dessinée, pendant un coup et pendant une parade.
# usage : relever.sh
# Il faut Java 8 (JAVA_HOME_8_X64), xvfb, openbox et portablemc. Résultats dans releve-1.7/releve :
# - epee-1.7.10.txt, à copier dans src/gameTest/resources : l'essai en jeu de Kira s'y compare (SwordSteps.kt) ;
# - une image par position ;
# - releve.txt, le rythme de l'épée quand on pare en tenant le clic gauche face au sol, tick par tick.
set -euo pipefail

forge=1.7.10-10.13.4.1614-1.7.10
source=$(cd "$(dirname "$0")" && pwd)/Reference.java
folder=$PWD/releve-1.7
mkdir -p "$folder/mods" "$folder/compilation"

cd "$folder/compilation"
curl -fsSL --retry 3 -o forge.jar "https://maven.minecraftforge.net/net/minecraftforge/forge/$forge/forge-$forge-universal.jar"
for name in lwjgl lwjgl_util; do
  curl -fsSL --retry 3 -o "$name.jar" "https://repo1.maven.org/maven2/org/lwjgl/lwjgl/$name/2.9.1/$name-2.9.1.jar"
done
mkdir -p classes
"$JAVA_HOME_8_X64/bin/javac" -encoding UTF-8 -cp forge.jar:lwjgl.jar:lwjgl_util.jar -d classes "$source"
"$JAVA_HOME_8_X64/bin/jar" cf "$folder/mods/epee17.jar" -C classes .
cd "$folder"

cat > options.txt <<'OPTIONS'
lang:fr_FR
renderDistance:4
fancyGraphics:false
clouds:false
ao:0
particles:2
mipmapLevels:0
maxFps:60
enableVsync:false
pauseOnLostFocus:false
snooperEnabled:false
bobView:false
soundCategory_master:0.0
OPTIONS

launcher=(
  portablemc start "forge::$forge"
  --main-dir "${MINECRAFT_DIR:-$HOME/.minecraft}" --mc-dir "$folder"
  --username KiraTest --resolution 1280x720
  --jvm "$JAVA_HOME_8_X64/bin/java" --jvm-arg=-Xmx2G
)
export LIBGL_ALWAYS_SOFTWARE=1 folder
timeout --kill-after=30s 10m xvfb-run --auto-servernum --server-args="-screen 0 1600x1000x24" \
  bash -c 'openbox & "$@" > "$folder/lancement.log" 2>&1 || echo "Le jeu a rendu le code $?"' releve "${launcher[@]}" || true

if ! grep -q '^TERMINE' releve/releve.txt 2>/dev/null; then
  echo "Le relevé s'est arrêté en route"
  cat releve/releve.txt 2>/dev/null || true
  tail -n 200 lancement.log
  for report in crash-reports/*.txt hs_err_pid*.log; do
    [ -f "$report" ] && head -n 80 "$report"
  done
  exit 1
fi
cat releve/epee-1.7.10.txt releve/releve.txt
