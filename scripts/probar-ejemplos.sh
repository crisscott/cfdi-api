#!/usr/bin/env bash
# Envía las facturas de ejemplo a la API en marcha y comprueba el estado de cada una.
set -euo pipefail

API=${API:-http://localhost:8080}
cd "$(dirname "$0")/.."

# Imprime los folios de una respuesta, uno por línea.
folios() {
  grep -oE '"folio":"[^"]+"' | cut -d'"' -f4
}

comprobar() {
  local nombre=$1 folio=$2 esperado=$3 resultado
  # La validación ocurre en segundo plano: se consulta hasta 30 segundos.
  for _ in $(seq 60); do
    resultado=$(curl -fsS "$API/facturas/$folio")
    [[ "$resultado" == *'"estado":"RECIBIDA"'* ]] || break
    sleep 0.5
  done
  if [[ "$resultado" != *"\"estado\":\"$esperado\""* ]]; then
    echo "$nombre: se esperaba $esperado y se recibió $resultado" >&2
    exit 1
  fi
  echo "$nombre: $esperado"
}

probar() {
  local archivo=$1 esperado=$2 folio
  folio=$(curl -fsS -H 'Content-Type: application/xml' --data-binary "@$archivo" "$API/facturas" | folios)
  comprobar "$archivo" "$folio" "$esperado"
}

probar ejemplos/factura-valida.xml VALIDA
probar ejemplos/factura-invalida.xml INVALIDA

lote=$(curl -fsS -F facturas=@ejemplos/factura-valida.xml -F facturas=@ejemplos/factura-invalida.xml "$API/lotes" | folios)
comprobar "lote, factura 1" "$(sed -n 1p <<< "$lote")" VALIDA
comprobar "lote, factura 2" "$(sed -n 2p <<< "$lote")" INVALIDA
