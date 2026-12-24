#!/usr/bin/env bash
# Compila cfdi-core desde su tag en cfdi-assistant y lo instala en el repositorio local de Maven.
# Hace falta una sola vez por versión, porque cfdi-core todavía no está en Maven Central.
#
# Para subir de versión: cambia VERSION y COMMIT aquí, y cfdi-core.version en pom.xml.
set -euo pipefail

VERSION=0.10.0
# El commit al que apunta el tag. Si alguien mueve el tag, la instalación se detiene.
COMMIT=40e36e4ada26459443f7567d99063682880443db
REPO=https://github.com/crisscott/cfdi-assistant.git

trabajo=$(mktemp -d)
trap 'rm -rf "$trabajo"' EXIT

git -c advice.detachedHead=false clone --quiet --depth 1 --branch "v$VERSION" "$REPO" "$trabajo"
actual=$(git -C "$trabajo" rev-parse HEAD)
if [[ "$actual" != "$COMMIT" ]]; then
  echo "El tag v$VERSION apunta a $actual y se esperaba $COMMIT." >&2
  exit 1
fi

cd "$trabajo"
scripts/set-release-version.sh "v$VERSION" > /dev/null
# -DskipTests no corre las pruebas, pero sí empaqueta sus facturas ficticias (test-jar).
./mvnw -B -ntp -q -pl cfdi-core -am -DskipTests install
echo "cfdi-core $VERSION instalado."
