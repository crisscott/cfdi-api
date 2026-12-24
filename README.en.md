# cfdi-api

[![CI](https://github.com/crisscott/cfdi-api/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/crisscott/cfdi-api/actions/workflows/ci.yml)

*[Leer en español](README.md)*

An API that receives CFDI 4.0 invoices (Mexico's electronic invoices, defined by the tax authority, SAT), validates them and stores the result so you can look it up. Validation is done by [CFDI Assistant](https://github.com/crisscott/cfdi-assistant), with more than 250 rules.

Invoices arrive over HTTP, wait in Kafka and are validated in the background. If Kafka, the database or the application itself goes down, no invoice is lost or processed twice.

The code, the routes and the API messages are in Spanish. The words you will see most:

| Spanish | English |
| --- | --- |
| `factura`, `lote`, `folio` | Invoice, batch, invoice ID |
| `estado` | Status |
| `RECIBIDA`, `VALIDA`, `INVALIDA`, `ERROR` | Received, valid, invalid, could not be processed |
| `hallazgo` | Finding: a problem found in the invoice |
| `cliente`, `clave` | Client: a system that sends invoices. Its API key |
| `aviso` | Notice: the Kafka message that asks for a validation |

## Run it

You only need Docker:

```sh
docker compose up --build --wait
```

The first run takes a few minutes, because it builds the validator from source.

Create a key for your client. It is shown only once, and here it stays in your terminal session:

```sh
CLAVE=$(scripts/claves.sh crear mi-tienda)
```

Send one of the fictional invoices in [`ejemplos/`](ejemplos/):

```sh
curl -H "Authorization: Bearer $CLAVE" -H 'Content-Type: application/xml' --data-binary @ejemplos/factura-invalida.xml http://localhost:8080/facturas
```

```json
{"folio":"9cfe0b07-ecbb-483d-8f8e-57dd523c6929"}
```

Use that ID to get the result. If it still says `RECIBIDA`, ask again in a moment:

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

The message says that the invoice declares a withholding of 90.00, but its line items add up to 100.00.

To send several at once, repeat the `facturas` field:

```sh
curl -H "Authorization: Bearer $CLAVE" -F facturas=@ejemplos/factura-valida.xml -F facturas=@ejemplos/factura-invalida.xml http://localhost:8080/lotes
```

| Route | What it does |
| --- | --- |
| `POST /facturas` | Send an XML file of up to 2 MB. Returns 202 with an ID |
| `POST /lotes` | Send up to 100 XML files. Returns 202 with an ID for each one |
| `GET /facturas/{folio}` | Get the status and the findings |
| `GET /facturas?estado=INVALIDA` | List by status, with `pagina` (page) and `tamano` (page size) |

The details are in the [API contract](specs/002-recibir-facturas/contracts/api.md) (in Spanish). The XML is deleted once validation finishes: the status and the findings remain.

If an invoice can't be processed after three retries, it ends up in `ERROR`. Once the cause is fixed, `scripts/reintentar-errores.sh` processes those invoices again.

## Clients and keys

Each client sends its key in `Authorization: Bearer` and sees only its own invoices. Another client's invoice ID gets the same response as one that doesn't exist.

```sh
scripts/claves.sh crear mi-tienda   # creates a key, and the client if it doesn't exist
scripts/claves.sh listar            # lists the keys, without their value
scripts/claves.sh revocar 1         # the key stops working immediately
```

A client can have several keys, to switch from one to another without downtime. The database stores only their hash, so a lost key can't be recovered: revoke it and create another.

## Metrics

The dashboard is optional. With the system already running:

```sh
docker compose --profile metricas up --build --wait
```

Open it at <http://localhost:3000>. It shows, in Spanish, how many invoices arrive and are validated, how long they wait and how many ended up in error:

![Grafana dashboard with the invoices received, validated and waiting](docs/img/tablero.png)

To see it move, run the load test, which needs nothing installed:

```sh
scripts/prueba-de-carga.sh 5000
```

[How much it can take](docs/rendimiento.en.md) has the numbers it gave and a comparison with the version without Kafka.

## What it doesn't do

- It isn't ready for the internet: it lacks HTTPS and a request limit per client. That is why it only listens on your own computer.
- It doesn't stamp invoices or ask the SAT whether one is active or cancelled.
- It doesn't keep the invoices: the XML is deleted once validated.

## Development

You need Java 25 and Docker.

```sh
scripts/instalar-cfdi-core.sh   # once per validator version
./mvnw verify                   # builds and runs the tests
```

To run it outside Docker, start only PostgreSQL and Kafka with `docker compose up -d --wait postgres kafka` and use `./mvnw spring-boot:run`.

## Design

The API doesn't depend on the validator directly, but on its own interface:

```text
API ──> ValidadorFactura (interface) <── ValidadorCfdiCore (adapter) ──> cfdi-core
```

Only the adapter knows the library, and a test fails if any other class uses it. That way the version, or the whole validator, can change without touching the rest.

The API stores the invoice and responds. Then a Kafka message triggers its validation. [How Kafka works in this project](docs/kafka.en.md) explains the path and what happens when something goes down.

## Technologies

| Part | Choice |
| --- | --- |
| Language | Java 25 |
| Framework | Spring Boot 4.2 |
| Access | Spring Security |
| Messaging | Kafka 4.4 with Spring Kafka |
| Data | PostgreSQL 18, with Flyway |
| Metrics | Micrometer, Prometheus and Grafana |
| Tests | JUnit, AssertJ and Testcontainers |
| Environment | Docker Compose and GitHub Actions |

## Stages

The project follows [GitHub Spec Kit](https://github.com/github/spec-kit): each stage has its specification in [`specs/`](specs/), in Spanish.

1. **[Foundation](specs/001-base/spec.md):** project, Docker Compose, CI and the validator running inside Spring Boot.
2. **[API without Kafka](specs/002-recibir-facturas/spec.md):** send an invoice, validate it right away and store the result.
3. **[Kafka](specs/003-validar-con-kafka/spec.md):** validation moves to the background, without losing or repeating invoices.
4. **[Failures](specs/004-fallas-y-lotes/spec.md):** retries, dead letter topic and batches.
5. **[Presentation](specs/005-presentacion/spec.md):** documentation in Spanish and English, and examples.
6. **[Access control](specs/006-control-de-acceso/spec.md):** one key per client, and each one sees only its own invoices.
7. **[Metrics and load test](specs/007-metricas-y-carga/spec.md):** a dashboard, and measured numbers.

**Later improvement:** publish `cfdi-core` to Maven Central, to use it like any other library instead of building it from its tag.

## Privacy

The tests and examples use only fictional invoices.

## License

[MIT](LICENSE)
