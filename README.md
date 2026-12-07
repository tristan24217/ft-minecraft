# ft_minecraft

Un monde en voxels généré procéduralement, en Java, avec rendu OpenGL fait main.

## Technologies

- **Java 17+** et **Maven**
- **LWJGL 3** : fenêtre (GLFW) et bindings OpenGL bruts, sans moteur
- **JOML** : matrices, vecteurs, quaternions
- **OpenAL** (son en 3D) et **stb_vorbis** (fichiers OGG), fournis par LWJGL
- Sons et musiques tirés de projets libres (Minetest Game, VoxeLibre) : auteurs et licences dans `CREDITS-SONS.md`

## Execution (Debian / WSL)

```sh
./run-windows.sh
```

Le script compile dans WSL mais lance le même jar avec le Java de Windows (JDK 17+ requis côté Windows). Les captures
d'écran et les sauvegardes sont alors dans `%LOCALAPPDATA%\ft_minecraft`.

## macOS

```sh
brew install --cask temurin
brew install maven
./run-mac.sh
```

Le jar contient les natives macOS : celui compilé sous WSL marche aussi,
avec `java -jar ft_minecraft.jar`. Le jeu se relance lui-même avec `-XstartOnFirstThread`, que GLFW
exige sur macOS.

## Multijoueur en réseau local

- Sur l'ordinateur qui accueille : `--host` (ou `--server` pour un serveur sans fenêtre). Le terminal
  affiche ses adresses sur le réseau, par exemple `192.168.1.23 (Wi-Fi)`.
- Sur les autres : `--connect=192.168.1.23 --name=Pseudo`.
- Windows : au premier `--host`, accepter la demande du pare-feu pour Java sur les **réseaux privés**,
  et vérifier que le Wi-Fi est en profil « Privé ». Sinon, dans un PowerShell administrateur :
  `New-NetFirewallRule -DisplayName "ft_minecraft" -Direction Inbound -Protocol TCP -LocalPort 25565 -Action Allow -Profile Private`
- Les réseaux d'école ou publics isolent souvent les appareils entre eux : un partage de connexion
  depuis un téléphone marche à tous les coups.

Serveur dédié : `say message` dans son terminal parle à tous les joueurs, `stop` l'arrête en sauvegardant.

## Options de lancement

| Option | Effet |
| --- | --- |
| `--host[=PORT]` | Jouer en accueillant d'autres joueurs (port 25565 par défaut) |
| `--connect=HÔTE[:PORT]` | Rejoindre une partie |
| `--server[=PORT]` | Serveur seul, sans fenêtre |
| `--name=PSEUDO` | Pseudo du joueur (et nom de sa sauvegarde) |
| `--seed=N` | Graine du monde |
| `--time=H` | Heure de départ, de 0 à 24 |
| `--pos=X,Z` ou `--pos=X,Y,Z` | Position de départ |
| `--look=LACET,TANGAGE` | Direction du regard au départ, en degrés |
| `--windowed` | Rester en fenêtre : sur un écran de 1080p ou moins, le jeu démarre sinon en plein écran |
| `--frames=N`, `--screenshot`, `--fly=V`, `--xray` | Tests : fermer après N images, capture finale, vol automatique, minerais seuls |

## Commandes

| Touche | Action |
| --- | --- |
| Z Q S D (W A S D en QWERTY) | Se déplacer |
| Espace | Sauter, nager vers le haut |
| Ctrl gauche | Sprint |
| F | Vol (Espace / Maj gauche pour monter / descendre) |
| Clic gauche | Capturer la souris, puis casser un bloc |
| Clic droit | Poser le bloc en main |
| 1 à 9, molette | Choisir le bloc en main |
| A (Q en QWERTY) | Jeter le bloc en main (Ctrl + A : toute la pile) |
| E | Inventaire : clic gauche prend ou pose une pile, clic droit en prend la moitié ou pose un bloc, Maj + clic l'envoie entre le sac et la barre rapide, 1 à 9 l'échange avec la barre rapide, A jette, clic hors de l'inventaire jette la pile tenue |
| Entrée | Chat |
| T maintenu | Accélérer le temps |
| Flèches | Regarder (secours si la souris ne marche pas) |
| Échap | Libérer la souris, puis quitter |
| O / K | Ombres / occlusion ambiante |
| V | Vsync |
| F1 | Masquer l'interface |
| F2 | Capture d'écran (dossier `screenshots/`) |
| F3 | Écran de debug |
| F11 | Plein écran |
| Tab (maintenu) | Liste des joueurs connectés |
| B, N, G | Tests : turbo en vol, traverser les blocs, biome suivant |

La musique joue de temps en temps, selon le biome, la nuit ou sous terre. Dans le chat : `/musique`
la coupe ou la remet, `/musique suivante` lance un autre morceau, `/musique 0` à `/musique 100` règle
son volume (30 par défaut).

## Organisation du code

```
src/main/java/ftminecraft/
  Main.java, MacLauncher.java   point d'entrée, options, relance sur macOS
  engine/        Window, Input, ShaderProgram
  world/         blocs, chunks, monde, lancer de rayon, modifications des joueurs (WorldEdits)
  world/gen/     bruit, biomes, terrain, grottes, minerais, végétation
  entity/        joueur, inventaire, sauvegarde du joueur, objets au sol
  net/           messages, encodage, liaisons locale et TCP
  server/        serveur qui fait autorité : joueurs, modifications, objets au sol, heure
  client/        Game (boucle), caméra, chargement des chunks, chat, HUD, autres joueurs
  client/audio/  bruitages en 3D (OpenAL), pas et sons des autres, musique en streaming
  client/render/ maillage, monde, ciel, ombres, occlusion ambiante, nuages, eau, texte, objets, joueurs
src/main/resources/shaders/   shaders GLSL
```

Le solo lance un serveur intégré dans le même processus : le jeu passe toujours par un serveur,
que la partie soit locale ou en réseau.

## Feuille de route

Chaque étape se termine par quelque chose de testable.

| # | Étape | Ce qu'on teste à la fin | État |
| --- | --- | --- | --- |
| 0 | Socle : fenêtre, boucle, caméra libre, diagnostic GPU | Une scène en cubes où l'on vole ; le GPU s'affiche dans le terminal | fait |
| 1 | Chunks : stockage des blocs, maillage sans faces cachées, textures, génération en threads, chargement à la demande, frustum culling | Monde infini simple, distance de rendu 260, FPS stables en vol rapide | fait |
| 2 | Terrain et biomes : bruit maison, 5 biomes ou plus, transitions douces | Montagne, désert, canyon, marais, forêt... sans falaise artificielle aux frontières | fait |
| 3 | Eau et sous-sol : lacs, rivières, grottes en tunnels avec entrées en surface, filons de minerais | Rivières qui serpentent, grottes explorables, minerais en grappes | fait |
| 4 | Végétation : arbres procéduraux uniques, plantes, fleurs, champignons | Forêts variées selon le biome | fait |
| 5 | Joueur : gravité, collisions, saut, sprint, vol, nage ; casser, ramasser et poser des blocs | On marche, on nage, on creuse et on construit | fait |
| 6 | Persistance des modifications sur disque | Un chunk modifié est retrouvé intact après rechargement et redémarrage | fait |
| 7 | Rendu avancé : lumière directionnelle, ombres, SSAO, eau transparente, brouillard, ciel, nuages 3D, rendu sous l'eau | Comparaison avant/après, 25 FPS minimum en 1080p | fait |
| 8 | Interface : overlay (FPS, triangles, cubes, chunks), barre d'inventaire | Overlays affichés avec une touche | fait |
| 9 | Multijoueur : serveur dédié, 4 joueurs ou plus, synchronisation des blocs et des objets, chat, macOS | Deux clients se voient et construisent ensemble | fait |
| 10 | Monstres : apparition, poursuite, combat, synchronisation, animations | Un zombie nous poursuit et peut nous tuer, visible par tous les joueurs | fait |
| 11 | Sons : musique par biome avec fondu, sons d'actions, atténuation avec la distance | Ambiance qui change en passant d'un biome à l'autre | fait |
| 12 | Finitions, optimisation, bonus : écran d'inventaire, objets en piles, inventaire lâché à la mort... | Passage complet du sujet | en cours |
