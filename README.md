# Citizen Chargement

Vidéo de démarrage du serveur Citizen, à la place de l'écran NeoForge et du logo Mojang.
NeoForge 21.1.215, Minecraft 1.21.1, côté joueur uniquement.

## Changer la vidéo
Remplacer `video/chargement.mp4` : le `.jar` est refait automatiquement.
La vidéo tourne en boucle, 60 secondes au maximum, avec le son si elle en a un.
`video/musique.mp3` (facultatif) remplace ce son par un morceau plus long, joué en boucle.

## Réglages
`src/main/resources/citizenchargement/reglages.properties` : volume, titre, barre.

## Volume
Le joueur règle la musique en bas à droite de l'écran de chargement : clic ou glisser sur le curseur,
clic sur le haut-parleur pour couper le son. Son choix est gardé dans `config/citizenchargement.properties`.
