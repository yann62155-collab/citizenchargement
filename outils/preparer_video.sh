#!/usr/bin/env bash
# Convertit video/chargement.* (mp4, mov, webm...) au format lu par le mod.
set -euo pipefail
cd "$(dirname "$0")/.."
IPS=24
DUREE_MAX=60
POIDS_MAX=$((45 * 1024 * 1024))
sortie=src/main/resources/citizenchargement
source=$(find video -maxdepth 1 -type f -name 'chargement.*' | head -1)
[ -n "$source" ] || { echo "Aucune vidéo : ajouter video/chargement.mp4" >&2; exit 1; }
rm -f "$sortie"/video.mjpeg "$sortie"/son.ogg
# Taille et qualité baissent par paliers jusqu'à tenir dans le poids maximum.
for essai in 1280x720:5 1280x720:8 1024x576:7 1024x576:10 854x480:8 854x480:12 854x480:18; do
  dim=${essai%:*}
  ffmpeg -v error -y -i "$source" -t $DUREE_MAX -an \
    -vf "fps=$IPS,scale=$dim:force_original_aspect_ratio=increase:flags=lanczos,crop=${dim/x/:},format=yuvj420p" \
    -c:v mjpeg -q:v ${essai#*:} -f mjpeg "$sortie/video.mjpeg"
  [ "$(stat -c %s "$sortie/video.mjpeg")" -gt $POIDS_MAX ] || break
done
echo "Format retenu : $essai"
echo "ips=$IPS" > "$sortie/video.properties"
# video/musique.* passe avant le son de la vidéo et peut durer plus longtemps qu'elle.
musique=$(find video -maxdepth 1 -type f -name 'musique.*' | head -1)
if [ -n "$musique" ]; then
  ffmpeg -v error -y -i "$musique" -t 300 -vn -ac 2 -ar 44100 -c:a libvorbis -q:a 4 "$sortie/son.ogg"
elif [ -n "$(ffprobe -v error -select_streams a -show_entries stream=index -of csv=p=0 "$source")" ]; then
  ffmpeg -v error -y -i "$source" -t $DUREE_MAX -vn -ac 2 -ar 44100 -c:a libvorbis -q:a 4 "$sortie/son.ogg"
fi
ls -l "$sortie"
