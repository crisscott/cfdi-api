# cfdi-api

[![CI](https://github.com/crisscott/cfdi-api/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/crisscott/cfdi-api/actions/workflows/ci.yml)

*[Read this in English](README.en.md)*

API que recibe facturas CFDI 4.0 (las facturas electrónicas del SAT de México), las valida y guarda el resultado para consultarlo. La validación la hace [Asistente CFDI](https://github.com/crisscott/cfdi-assistant), con más de 250 reglas.

Las facturas entran por HTTP, esperan en Kafka y se validan en segundo plano. Si Kafka, la base de datos o la propia aplicación se caen, ninguna se pierde ni se procesa dos veces.

## Correrla

Solo necesitas Docker:

```sh
docker compose up --build --wait
```

La primera vez tarda unos minutos, porque compila el validador desde su código.

Crea una clave para tu cliente. Se muestra una sola vez, y aquí queda guardada en la terminal:

```sh
CLAVE=$(scripts/claves.sh crear mi-tienda)
```

Envía una de las facturas ficticias de [`ejemplos/`](ejemplos/):

```sh
curl -H "Authorization: Bearer $CLAVE" -H 'Content-Type: application/xml' --data-binary @ejemplos/factura-invalida.xml http://localhost:8080/facturas
```

```json
{"folio":"9cfe0b07-ecbb-483d-8f8e-57dd523c6929"}
```

Con ese folio, consulta el resultado. Si todavía dice `RECIBIDA`, vuelve a consultar en un momento:

```sh
curl -H "Authorization: Bearer $CLAVE" http://localhost:8080/facturas/9cfe0b07-ecbb-483d-8f8e-57dd523c6929
```

```json
{
  "folio": "9cfe0b07-ecbb-483d-8f8e-57dd523c6929",
  "estado": "INVALIDA",
  "recibidaEn": "2026-12-24T07:51:22.866855Z",
  "hallazgos": [
    {
      "codigo": "IMP-002",
      "severidad": "ERROR",
      "ruta": "/cfdi:Comprobante/…/cfdi:Retencion/@Importe",
      "mensaje": "La retención del comprobante en … (90.00) no es igual a la suma redondeada de las retenciones de los conceptos con el mismo impuesto (100.00).",
      "referencia": "Anexo 20, nodo Comprobante/Impuestos/Retenciones/Retencion",
      "esperado": "100.00",
      "encontrado": "90.00"
    }
  ]
}
```

Para enviar varias a la vez, repite el campo `facturas`:

```sh
curl -H "Authorization: Bearer $CLAVE" -F facturas=@ejemplos/factura-valida.xml -F facturas=@ejemplos/factura-invalida.xml http://localhost:8080/lotes
```

| Ruta | Para qué sirve |
| --- | --- |
| `POST /facturas` | Enviar un XML de hasta 2 MB. Responde 202 con un folio |
| `POST /lotes` | Enviar hasta 100 XML. Responde 202 con el folio de cada uno |
| `GET /facturas/{folio}` | Consultar el estado y los hallazgos |
| `GET /facturas?estado=INVALIDA` | Listar por estado, con `pagina` y `tamano` |

El detalle está en el [contrato de la API](specs/002-recibir-facturas/contracts/api.md). El XML se borra al terminar la validación: quedan el estado y los hallazgos.

Si una factura no se puede procesar tras tres reintentos, queda en `ERROR`. Después de corregir la causa, `scripts/reintentar-errores.sh` las procesa otra vez.

## Clientes y claves

Cada cliente manda su clave en `Authorization: Bearer` y solo ve sus facturas. El folio de otro cliente responde igual que uno que no existe.

```sh
scripts/claves.sh crear mi-tienda   # crea una clave, y el cliente si no existe
scripts/claves.sh listar            # muestra las claves, sin su valor
scripts/claves.sh revocar 1         # la clave deja de servir de inmediato
```

Un cliente puede tener varias claves, para cambiar de una a otra sin dejar de operar. La base guarda solo su *hash*, así que una clave perdida no se puede recuperar: se revoca y se crea otra.

## Métricas

El tablero es opcional. Con el sistema ya levantado:

```sh
docker compose --profile metricas up --build --wait
```

Ábrelo en <http://localhost:3000>. Muestra cuántas facturas entran y se validan, cuánto esperan y cuántas quedaron en error:

![Tablero de Grafana con las facturas recibidas, validadas y en espera](docs/img/tablero.png)

Para verlo moverse, corre la prueba de carga, que no necesita instalar nada:

```sh
scripts/prueba-de-carga.sh 5000
```

En [Cuánto aguanta](docs/rendimiento.md) están los números que dio y la comparación con la versión sin Kafka.

## Qué no hace

- No está lista para internet: le faltan HTTPS y un límite de peticiones por cliente. Por eso solo escucha en tu propia computadora.
- No timbra ni consulta al SAT si una factura está vigente o cancelada.
- No conserva las facturas: el XML se borra al validarlas.

## Desarrollo

Necesitas Java 25 y Docker.

```sh
scripts/instalar-cfdi-core.sh   # una vez por versión del validador
./mvnw verify                   # compila y corre las pruebas
```

Para correrla fuera de Docker, levanta solo PostgreSQL y Kafka con `docker compose up -d --wait postgres kafka` y usa `./mvnw spring-boot:run`.

## Diseño

La API no depende directamente del validador, sino de una interfaz propia:

```text
API ──> ValidadorFactura (interfaz) <── ValidadorCfdiCore (adaptador) ──> cfdi-core
```

Solo el adaptador conoce la librería, y una prueba falla si otra clase la usa. Así se puede cambiar de versión o de validador sin tocar el resto.

La API guarda la factura y responde. Después, un aviso en Kafka hace que se valide. [Cómo funciona Kafka en este proyecto](docs/kafka.md) explica el recorrido y qué pasa cuando algo se cae.

## Tecnologías

| Pieza | Elección |
| --- | --- |
| Lenguaje | Java 25 |
| Base | Spring Boot 4.2 |
| Acceso | Spring Security |
| Mensajería | Kafka 4.4 con Spring Kafka |
| Datos | PostgreSQL 18, con Flyway |
| Métricas | Micrometer, Prometheus y Grafana |
| Pruebas | JUnit, AssertJ y Testcontainers |
| Entorno | Docker Compose y GitHub Actions |

## Etapas

El proyecto sigue [GitHub Spec Kit](https://github.com/github/spec-kit): cada etapa tiene su especificación en [`specs/`](specs/).

1. **[Base](specs/001-base/spec.md):** proyecto, Docker Compose, CI y el validador funcionando dentro de Spring Boot.
2. **[API sin Kafka](specs/002-recibir-facturas/spec.md):** enviar una factura, validarla al momento y guardar el resultado.
3. **[Kafka](specs/003-validar-con-kafka/spec.md):** la validación pasa a segundo plano, sin perder ni repetir facturas.
4. **[Fallas](specs/004-fallas-y-lotes/spec.md):** reintentos, cola de errores y lotes.
5. **[Presentación](specs/005-presentacion/spec.md):** documentación en español e inglés, y ejemplos.
6. **[Control de acceso](specs/006-control-de-acceso/spec.md):** una clave por cliente, y cada uno ve solo sus facturas.
7. **[Métricas y prueba de carga](specs/007-metricas-y-carga/spec.md):** un tablero, y números medidos.

**Mejora posterior:** publicar `cfdi-core` en Maven Central, para usarlo como cualquier otra librería en vez de compilarlo desde su tag.

## Privacidad

Las pruebas y los ejemplos usan solo facturas ficticias.

## Licencia

[MIT](LICENSE)
