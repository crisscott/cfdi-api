#!/usr/bin/env bash
# Envía las facturas de ejemplo a la API en marcha y comprueba el estado de cada una.
set -euo pipefail

API=${API:-http://localhost:8080}
cd "$(dirname "$0")/.."

probar() {
  local archivo=$1 esperado=$2 folio resultado
  folio=$(curl -fsS -H 'Content-Type: application/xml' --data-binary "@$archivo" "$API/facturas" \
    | sed -E 's/.*"folio":"([^"]+)".*/\1/')
  resultado=$(curl -fsS "$API/facturas/$folio")
  if [[ "$resultado" != *"\"estado\":\"$esperado\""* ]]; then
    echo "$archivo: se esperaba $esperado y se recibió $resultado" >&2
    exit 1
  fi
  echo "$archivo: $esperado"
}

probar ejemplos/factura-valida.xml VALIDA
probar ejemplos/factura-invalida.xml INVALIDA
