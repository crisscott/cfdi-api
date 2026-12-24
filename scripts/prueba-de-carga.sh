#!/usr/bin/env bash
# Envía muchas facturas a la API en marcha y mide cuánto tarda en recibirlas y en validarlas.
# Uso: scripts/prueba-de-carga.sh [facturas, 1000 si se omite] [envíos a la vez, 20 si se omite]
set -euo pipefail

API=${API:-http://localhost:8080}
TOTAL=${1:-1000}
A_LA_VEZ=${2:-20}
cd "$(dirname "$0")/.."

if [[ ! "$TOTAL" =~ ^[1-9][0-9]{0,5}$ || ! "$A_LA_VEZ" =~ ^[1-9][0-9]{0,2}$ ]]; then
  sed -n 3p "$0" >&2
  exit 2
fi

# Un cliente nuevo cada vez, para que el total en espera sea solo el de esta prueba.
cliente="carga-$(date +%s)-$$"
CLAVE=$(scripts/claves.sh crear "$cliente" 2> /dev/null)
numero=$(scripts/claves.sh listar | awk -v c="$cliente" '$3 == c { print $1 }')
tiempos=$(mktemp)
trap 'rm -f "$tiempos"; scripts/claves.sh revocar "$numero" 2> /dev/null' EXIT

# Segundos con decimales. La fecha de macOS no los da.
ahora() {
  perl -MTime::HiRes=time -e 'printf "%.3f", time'
}

contar() {
  curl -fsS -H "Authorization: Bearer $CLAVE" "$API/facturas?tamano=1$1" | grep -oE '"total":[0-9]+' | cut -d: -f2
}

echo "Enviando $TOTAL facturas, $A_LA_VEZ a la vez…"
inicio=$(ahora)
# La API ignora "n": solo sirve para que curl repita el envío con las mismas conexiones.
curl -sS --parallel --parallel-immediate --parallel-max "$A_LA_VEZ" \
  -H "Authorization: Bearer $CLAVE" -H 'Content-Type: application/xml' \
  --data-binary @ejemplos/factura-valida.xml \
  -o /dev/null -w '%{http_code} %{time_total}\n' "$API/facturas?n=[1-$TOTAL]" > "$tiempos"
recibidas=$(ahora)

aceptadas=$(grep -c '^202 ' "$tiempos" || true)
if [[ "$aceptadas" != "$TOTAL" ]]; then
  echo "Solo se aceptaron $aceptadas de $TOTAL. Respuestas por código:" >&2
  cut -d' ' -f1 "$tiempos" | sort | uniq -c >&2
  exit 1
fi

pendientes=$(contar '&estado=RECIBIDA')
echo "Al terminar de enviar quedaban $pendientes en espera."
while [[ "$pendientes" != 0 ]]; do
  if (( $(date +%s) - ${recibidas%.*} > 600 )); then
    echo "Tras 10 minutos siguen $pendientes en espera." >&2
    exit 1
  fi
  sleep 0.2
  pendientes=$(contar '&estado=RECIBIDA')
done
fin=$(ahora)

validas=$(contar '&estado=VALIDA')
cut -d' ' -f2 "$tiempos" | LC_ALL=C sort -n | LC_ALL=C awk \
  -v total="$TOTAL" -v validas="$validas" -v inicio="$inicio" -v recibidas="$recibidas" -v fin="$fin" '
  { t[NR] = $1 * 1000 }
  function percentil(p,  i) { i = int(NR * p); if (i < NR * p) i++; return t[i] }
  END {
    printf "Recibidas: %d en %.1f s, %.0f por segundo\n", total, recibidas - inicio, total / (recibidas - inicio)
    printf "Respuesta: p50 %.0f ms, p95 %.0f ms, máxima %.0f ms\n", percentil(0.5), percentil(0.95), t[NR]
    printf "Validadas: %d en %.1f s, %.0f por segundo\n", validas, fin - inicio, validas / (fin - inicio)
  }'

if [[ "$validas" != "$TOTAL" ]]; then
  echo "Se esperaban $TOTAL válidas y hay $validas." >&2
  exit 1
fi
