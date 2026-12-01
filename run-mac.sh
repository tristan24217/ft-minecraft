#!/usr/bin/env bash
# Compile puis lance ft_minecraft sur macOS.
set -euo pipefail
cd "$(dirname "$0")"

if command -v mvn >/dev/null 2>&1; then
    mvn -q -DskipTests package
elif [ ! -f target/ft_minecraft.jar ]; then
    echo "Maven introuvable et pas de target/ft_minecraft.jar : installe Maven (brew install maven)" >&2
    echo "ou copie le jar compilé sur un autre ordinateur dans target/." >&2
    exit 1
fi

exec java -XstartOnFirstThread -jar target/ft_minecraft.jar "$@"
