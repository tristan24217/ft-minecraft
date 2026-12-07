#!/usr/bin/env bash
# Installe les dépendances système sous Debian / WSL.
set -euo pipefail

sudo apt-get update
sudo apt-get install -y \
    default-jdk maven \
    libgl1 libgl1-mesa-dri libglx-mesa0 mesa-utils \
    libx11-6 libxrandr2 libxinerama1 libxcursor1 libxi6 libxext6 libxxf86vm1

echo
echo "--- Versions installées ---"
java -version 2>&1 | head -n 1
mvn -version 2>&1 | head -n 1
echo
echo "--- Pilote OpenGL vu par WSL ---"
glxinfo -B 2>/dev/null | grep -E "OpenGL renderer|OpenGL core profile version|Accelerated" \
    || echo "glxinfo n'a rien renvoyé : WSLg (affichage graphique) ne semble pas actif."
