# Cómo funciona Kafka en este proyecto

Kafka es un registro de mensajes: un programa los agrega al final y otros los leen a su ritmo. A diferencia de una cola tradicional, leer un mensaje no lo borra.

## El recorrido de una factura

```text
POST /facturas
   │  una sola transacción en PostgreSQL
   ├─> facturas            (RECIBIDA, con su XML)
   └─> avisos_pendientes   (el folio)
              │
              │  PublicadorAvisos, cada 500 ms
              v
   Kafka: tema facturas-recibidas, 3 particiones
              │
              │  LectorAvisos, grupo "validador"
              v
        ValidacionServicio ──> facturas (VALIDA o INVALIDA, sin XML) y hallazgos
```

La API responde al terminar el primer paso. Lo demás ocurre después.

## Por qué hace falta

Para validar una sola factura no hace falta. Sirve cuando llegan muchas juntas: recibirlas es rápido, y validarlas puede tomar el tiempo que necesite sin que nadie espere con la conexión abierta. También permite agregar otra aplicación que ayude a validar, sin cambiar la que recibe.

El costo es que el resultado ya no está listo al responder y que hay más piezas que pueden fallar. El resto de este documento trata de esas fallas.

## Las palabras de Kafka y dónde están

| Concepto | Qué es | Aquí |
| --- | --- | --- |
| Tema (*topic*) | El canal donde se publican los mensajes | `facturas-recibidas`, en [`KafkaConfig`](../src/main/java/dev/crisscott/facturas/mensajeria/KafkaConfig.java) |
| Partición | Una parte del tema. El orden solo se respeta dentro de cada una | 3 |
| Clave | Decide a qué partición va el mensaje. La misma clave va siempre a la misma | El folio |
| Productor | Quien publica | [`PublicadorAvisos`](../src/main/java/dev/crisscott/facturas/mensajeria/PublicadorAvisos.java) |
| Consumidor | Quien lee | [`LectorAvisos`](../src/main/java/dev/crisscott/facturas/mensajeria/LectorAvisos.java) |
| Grupo de consumidores | Consumidores que se reparten las particiones. Cada partición la lee uno solo del grupo | `validador`, con 3 lectores |
| *Offset* | La posición de un mensaje en su partición. El grupo guarda hasta dónde leyó | Lo administra Spring Kafka |

Con 3 particiones, un cuarto lector del mismo grupo se quedaría sin trabajo: el número de particiones es el máximo de lectores útiles.

## Los tres problemas

### 1. La factura se guardó, pero el aviso no salió

PostgreSQL y Kafka no comparten transacción. Si la API guardara la factura y luego publicara, una caída entre los dos pasos dejaría una factura que nadie valida. Al revés, quedaría un aviso de una factura que no existe.

**Solución: *transactional outbox*.** El aviso se guarda en la tabla `avisos_pendientes`, en la misma transacción que la factura ([`FacturasServicio.recibir`](../src/main/java/dev/crisscott/facturas/factura/FacturasServicio.java)). `PublicadorAvisos` los pasa a Kafka después, y los borra solo cuando Kafka confirma.

Por eso la API sigue recibiendo facturas con Kafka caído: los avisos se acumulan en la tabla y salen cuando vuelve.

Si hay varias aplicaciones publicando, `for update skip locked` hace que cada una tome avisos distintos.

### 2. El mismo aviso llega dos veces

Kafka entrega cada mensaje **al menos una vez**. Hay dos formas de que se repita:

- `PublicadorAvisos` publica, y la aplicación se cae antes de borrar el pendiente.
- `LectorAvisos` valida, y la aplicación se cae antes de que Kafka anote que ya se leyó.

Se podría anotar la lectura antes de validar, pero entonces una caída perdería el aviso. Es mejor repetir que perder.

**Solución: idempotencia.** Procesar dos veces deja lo mismo que procesar una. El resultado se guarda con esta condición:

```sql
update facturas set estado = ?, xml = null
where folio = ? and estado = 'RECIBIDA'
```

Si la factura ya tiene resultado, no cambia ninguna fila y el aviso se ignora. Si dos avisos iguales llegan al mismo tiempo, PostgreSQL hace esperar al segundo; cuando le toca, el estado ya es otro.

### 3. Un aviso falla siempre

Hoy se reintenta cada 5 segundos, sin límite. La factura no se pierde, pero los avisos que siguen en su partición esperan detrás.

La etapa 4 lo resuelve con una **cola de errores** (*dead letter topic*): tras unos intentos, el aviso se aparta y los demás avanzan.

## Lo que lleva el mensaje

Solo el folio. Kafka conserva los mensajes una semana aunque ya se hayan leído, así que el XML dejaría datos fiscales guardados ahí. Quien lee el aviso busca la factura en la base.

## Verlo funcionar

Levanta todo y envía las facturas de ejemplo:

```sh
docker compose up --build --wait
scripts/probar-ejemplos.sh
```

**Los mensajes del tema.** Siguen ahí aunque ya se leyeron. Se sale con `Ctrl+C`:

```sh
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic facturas-recibidas --from-beginning
```

**Las particiones y hasta dónde leyó el grupo.** `LAG` es cuántos avisos faltan por leer:

```sh
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 --describe --group validador
```

**Una caída de Kafka.** Detenlo y envía una factura: recibes su folio, pero se queda en `RECIBIDA`.

```sh
docker compose stop kafka
curl -H 'Content-Type: application/xml' --data-binary @ejemplos/factura-valida.xml http://localhost:8080/facturas
docker compose exec postgres psql -U facturas -c 'select * from avisos_pendientes'
docker compose start kafka
```

Al volver Kafka, el aviso sale y la factura cambia de estado sola.

## Qué prueba cada cosa

[`MensajeriaTest`](../src/test/java/dev/crisscott/facturas/mensajeria/MensajeriaTest.java) usa PostgreSQL y Kafka reales. El nombre de cada prueba dice qué garantiza: cien facturas dan cien resultados, un aviso repetido se ignora, y si Kafka se cae se siguen recibiendo facturas.
