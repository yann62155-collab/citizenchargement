#!/usr/bin/env bash
# Clique sur le curseur de volume pendant l'essai en jeu et vérifie la valeur enregistrée.
jeu=$1
choix=$jeu/config/citizenchargement.properties
journal=$jeu/logs/latest.log

# Position du curseur : mêmes proportions que Volume.Zone.
cliquer() {
  local id geo
  id=$(xdotool search --name '.' 2>/dev/null | while read -r w; do
    xdotool getwindowgeometry --shell "$w" 2>/dev/null | grep -q '^WIDTH=[4-9][0-9][0-9]' && echo "$w"
  done | tail -1)
  [ -n "$id" ] || return
  eval "$(xdotool getwindowgeometry --shell "$id")"
  read -r px py < <(awk -v l="$WIDTH" -v h="$HEIGHT" -v v="$1" 'BEGIN {
    t = h * 0.045; d = l * 0.775 + t * 1.45; f = l * 0.975 - h * 0.075 - t * 0.45
    b = h * 0.016; if (b < 8) b = 8
    printf "%d %d\n", d + (f - d) * v / 100 + 0.5, h * 0.895 + b / 2 + 0.5 }')
  xdotool mousemove $((X + px)) $((Y + py)) mousedown 1
  sleep 0.12
  xdotool mouseup 1
}

attendre() { # valeur, étape, condition
  for _ in $(seq 1500); do
    if eval "$3"; then
      cliquer "$1"
      sleep 0.15
      v=$(sed -n 's/^volume=//p' "$choix" 2>/dev/null)
      if [ -n "$v" ] && [ $((v - $1)) -le 3 ] && [ $(($1 - v)) -le 3 ]; then
        echo "OK $2 : $v %"
        return
      fi
    fi
    sleep 0.1
  done
  echo "ECHEC $2 : ${v:-rien}"
}

attendre 25 "pendant le chargement des mods" 'grep -q "de chargement pr" "$journal" 2>/dev/null'
attendre 80 "pendant le chargement de Minecraft" 'grep -q "Reloading ResourceManager" "$journal" 2>/dev/null'
