# ft_minecraft

Un jeu de type Minecraft écrit en **Java**, avec un rendu **OpenGL** fait main : pas de moteur de jeu, seulement
LWJGL pour la fenêtre, OpenGL et le son. Projet personnel inspiré du sujet "ft_minecraft" de 42.

- Monde infini généré à la volée : 8 biomes aux frontières douces, rivières, lacs, grottes, filons de minerais,
  arbres et plantes.
- Lumière du soleil, ombres, occlusion ambiante, eau transparente, brouillard, nuages en 3D, cycle jour / nuit.
- On peut marcher, sauter, nager et voler, casser et poser des blocs.
- Des zombies sortent la nuit, nous poursuivent et brûlent au soleil.
- Multijoueur en réseau local, avec chat.
- Sons en 3D, écho dans les grottes, son étouffé sous l'eau, musique selon le biome.

Le détail de tout ce qui a été fait, étape par étape, est dans [RAPPORT.md](RAPPORT.md).

## Prérequis

- **Java 17 ou plus récent** (JDK) et **Maven**.
- Une connexion Internet à la première compilation : Maven télécharge LWJGL et JOML.

Le même fichier `target/ft_minecraft.jar` tourne sous Linux, Windows et macOS (Intel et Apple Silicon) : il
contient les bibliothèques natives des trois systèmes.

## Installation et lancement

### Linux (Debian, Ubuntu)

```sh
./setup.sh     # une seule fois : JDK, Maven et bibliothèques OpenGL / X11 (demande le mot de passe sudo)
./run.sh       # compile et lance le jeu
```

Sur une autre distribution, installe un JDK 17+ et Maven avec ton gestionnaire de paquets, puis lance
`./run.sh`. Par exemple `sudo dnf install java-21-openjdk-devel maven` (Fedora) ou
`sudo pacman -S jdk21-openjdk maven` (Arch).

### Windows avec WSL

On compile dans WSL et on lance le jeu avec le Java de Windows : la carte graphique et la souris
fonctionnent alors comme dans n'importe quel jeu Windows.

1. Dans WSL (Debian ou Ubuntu) : `./setup.sh`, une seule fois.
2. Sous Windows, installe un JDK 17+, par exemple dans un PowerShell :
   `winget install EclipseAdoptium.Temurin.21.JDK`. Ferme puis rouvre le terminal WSL.
3. Dans WSL : `./run-windows.sh`.

Les sauvegardes et les captures d'écran sont alors dans `%LOCALAPPDATA%\ft_minecraft`.

On peut aussi tout lancer dans WSL avec `./run.sh` (affichage par WSLg, sous Windows 11), mais la souris et
les performances y sont souvent moins bonnes.

### Windows sans WSL

1. Installe un JDK 17+ : `winget install EclipseAdoptium.Temurin.21.JDK`.
2. Installe Maven : avec [Scoop](https://scoop.sh), `scoop install maven` ; sinon, télécharge l'archive sur
   <https://maven.apache.org/download.cgi>, décompresse-la et ajoute son dossier `bin` au `PATH`.
3. Dans le dossier du projet : `run.bat` (double-clic, ou depuis un terminal pour lui passer des options).

### macOS

```sh
brew install --cask temurin   # JDK
brew install maven
./run-mac.sh
```

Le jeu a besoin de l'option `-XstartOnFirstThread` sur macOS : `run-mac.sh` la donne, et le jeu se relance
tout seul avec si on l'oublie (`java -jar target/ft_minecraft.jar`).

## Jouer

| Touche | Action |
| --- | --- |
| Z Q S D (W A S D en QWERTY) | Se déplacer |
| Espace | Sauter, nager vers le haut |
| Ctrl gauche | Sprint |
| F | Voler (Espace / Maj gauche pour monter / descendre) |
| Clic gauche / clic droit | Casser / poser un bloc (le premier clic capture la souris) |
| 1 à 9, molette | Choisir le bloc en main |
| E | Inventaire |
| A (Q en QWERTY) | Jeter le bloc en main (avec Ctrl : toute la pile) |
| Entrée | Chat |
| Tab (maintenu) | Joueurs connectés |
| F3 | Écran de debug (FPS, triangles, chunks...) |
| F11 | Plein écran |
| Échap | Libérer la souris, puis quitter |

Dans le chat, `/musique` coupe ou remet la musique, et `/musique 0` à `/musique 100` règle son volume. La liste
complète des touches et des options de lancement est dans le rapport.

## Multijoueur en réseau local

- L'ordinateur qui accueille lance le jeu avec `--host`, par exemple `./run.sh --host`. Le terminal affiche
  ses adresses sur le réseau, par exemple `192.168.1.23 (Wi-Fi)`.
- Les autres le rejoignent avec `--connect=192.168.1.23 --name=Pseudo`.
- `--server` lance un serveur seul, sans fenêtre. Dans son terminal, `say message` parle à tous les joueurs,
  et `stop` l'arrête en sauvegardant.

Sous Windows, au premier `--host`, accepte la demande du pare-feu pour Java sur les **réseaux privés**. Les
réseaux d'école ou publics isolent souvent les appareils entre eux : un partage de connexion depuis un
téléphone marche à tous les coups.

## Crédits

Les sons et les musiques viennent de projets libres, Minetest Game et VoxeLibre. Leurs auteurs et leurs
licences sont listés dans [CREDITS-SONS.md](CREDITS-SONS.md).
