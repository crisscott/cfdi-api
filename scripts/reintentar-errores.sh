#!/usr/bin/env bash
# Vuelve a procesar las facturas en ERROR. Úsalo después de corregir la causa.
set -euo pipefail

cd "$(dirname "$0")/.."
# Responde "INSERT 0 N", donde N es cuántas facturas se van a reintentar.
docker compose exec -T postgres psql -U facturas -v ON_ERROR_STOP=1 < scripts/reintentar-errores.sql
