#!/usr/bin/env bash
# Compile dans WSL, puis lance le jeu avec le Java de Windows.
set -euo pipefail
cd "$(dirname "$0")"

if ! command -v java.exe >/dev/null 2>&1; then
    echo "java.exe introuvable : installe un JDK 17+ sous Windows, puis rouvre le terminal WSL." >&2
    exit 1
fi

mvn -q -DskipTests package

# Copie le jar côté Windows.
WIN_DATA="$(cd /mnt/c && cmd.exe /c "echo %LOCALAPPDATA%" 2>/dev/null | tr -d '\r')"
DEST="$(wslpath -u "$WIN_DATA")/ft_minecraft"
mkdir -p "$DEST"
# Copie seulement si le jar a changé
if ! cmp -s target/ft_minecraft.jar "$DEST/ft_minecraft.jar"; then
    cp target/ft_minecraft.jar "$DEST/"
fi
cd "$DEST"
echo "[run-windows] Lancement depuis $WIN_DATA\\ft_minecraft (captures d'écran et sauvegardes)"
exec java.exe -jar ft_minecraft.jar "$@"
