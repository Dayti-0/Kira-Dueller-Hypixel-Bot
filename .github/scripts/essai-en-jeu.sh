#!/usr/bin/env bash
# Lance un vrai Minecraft 1.8.9 avec Forge, Kira et le mod d'essai, puis vérifie les résultats.
# usage : essai-en-jeu.sh <Kira.jar> <kira-essai.jar> [partie]
# Sans partie, tout l'essai se joue à la suite. Leurs noms sont dans Scenario.kt.
# Le jeu tourne sur un écran virtuel, sans compte ni serveur : le mod d'essai remplace Hypixel.
set -euo pipefail

folder=$PWD/essai-en-jeu
mkdir -p "$folder/mods"
cp "$1" "$2" "$folder/mods/"

# Réglages légers : ici, c'est le processeur qui dessine. Et le jeu ne doit pas se mettre en pause tout seul.
# L'adversaire, lui, ne bouge que si le monde est chargé 32 blocs autour de lui : il faut voir assez loin
cat > "$folder/options.txt" <<'OPTIONS'
lang:fr_FR
renderDistance:6
fancyGraphics:false
renderClouds:false
ao:0
particles:2
mipmapLevels:0
maxFps:60
enableVsync:false
pauseOnLostFocus:false
snooperEnabled:false
soundCategory_master:0.0
OPTIONS

launcher=(
  portablemc start "forge::1.8.9-11.15.1.2318-1.8.9"
  --main-dir "${MINECRAFT_DIR:-$HOME/.minecraft}" --mc-dir "$folder"
  --username KiraTest --resolution 1280x720
  --jvm "$JAVA_HOME_8_X64/bin/java" --jvm-arg=-Xmx2G "--jvm-arg=-Dkira.essai=${3:-}"
)

export LIBGL_ALWAYS_SOFTWARE=1 folder
timeout --kill-after=30s 28m xvfb-run --auto-servernum --server-args="-screen 0 1600x1000x24" \
  bash -c 'openbox & "$@" > "$folder/lancement.log" 2>&1 || echo "Le jeu a rendu le code $?"' essai "${launcher[@]}" || true

results=$folder/essai/resultats.txt
[ -f "$results" ] && cat "$results" || echo "Le jeu n'est pas arrivé jusqu'à l'essai"

# De quoi comprendre un combat raté sans l'avoir vu. Les colonnes sont expliquées dans Trace.kt
for trace in "$folder"/essai/deroule-*.txt; do
  [ -f "$trace" ] || continue
  echo "::group::$(basename "$trace" .txt)"
  cat "$trace"
  echo "::endgroup::"
done

if ! grep -q '^TERMINE' "$results" 2>/dev/null; then
  echo "::error::L'essai s'est arrêté en route"
  echo "=== Fin du journal du jeu"
  tail -n 150 "$folder/lancement.log"
  for report in "$folder"/crash-reports/*.txt "$folder"/hs_err_pid*.log; do
    [ -f "$report" ] || continue
    echo "=== $(basename "$report")"
    head -n 80 "$report"
  done
  exit 1
fi
if grep -q '^ECHEC' "$results"; then
  grep '^ECHEC' "$results" | sed 's/^/::error::/'
  echo "=== Ce que Kira a noté"
  grep -F '[Kira' "$folder/lancement.log" | tail -n 100 || true
fi
grep -qE '^TERMINE : [0-9]+ reussites, 0 echecs$' "$results"
