#!/usr/bin/env bash
# Crea, lista y revoca las claves con las que cada cliente entra a la API.
set -euo pipefail

cd "$(dirname "$0")/.."

uso() {
  cat >&2 <<'FIN'
Uso:
  scripts/claves.sh crear CLIENTE   crea una clave, y el cliente si no existe
  scripts/claves.sh listar          muestra las claves de todos, sin su valor
  scripts/claves.sh revocar NUMERO  la clave deja de servir de inmediato
FIN
  exit 2
}

# Lee la instrucción de la entrada. Los valores van en variables de psql, que los escapa.
sql() {
  docker compose exec -T postgres psql -U facturas -q -v ON_ERROR_STOP=1 "$@"
}

case "${1:-} $#" in
  "crear 2")
    [[ -n "$2" ]] || uso
    # La clave se genera dentro de PostgreSQL y solo sale en esta respuesta. Se guarda su hash.
    respuesta=$(sql -At -F ' ' -v "nombre=$2" <<'FIN'
insert into clientes (nombre) values (:'nombre') on conflict do nothing;
with nueva as materialized (
  select 'cfdi_' || replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '') as clave
), guardada as (
  insert into claves (cliente_id, hash)
  select id, sha256(convert_to(clave, 'UTF8')) from clientes, nueva where nombre = :'nombre'
  returning id
)
select id, clave from guardada, nueva;
FIN
    )
    # La explicación va aparte para poder guardar la clave con CLAVE=$(scripts/claves.sh crear …).
    echo "Clave ${respuesta% *} de $2. Guárdala: no se vuelve a mostrar." >&2
    echo "${respuesta#* }"
    ;;
  "listar 1")
    sql <<'FIN'
select k.id as numero, c.nombre as cliente, k.creada_en, k.revocada_en
from claves k join clientes c on c.id = k.cliente_id order by k.id;
FIN
    ;;
  "revocar 2")
    [[ "$2" =~ ^[0-9]{1,9}$ ]] || uso
    revocada=$(sql -At -v "numero=$2" <<'FIN'
update claves set revocada_en = now() where id = :numero and revocada_en is null returning id;
FIN
    )
    if [[ -z "$revocada" ]]; then
      echo "No hay una clave activa con el número $2." >&2
      exit 1
    fi
    echo "Clave $2 revocada." >&2
    ;;
  *) uso ;;
esac
