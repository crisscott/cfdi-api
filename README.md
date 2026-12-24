# cfdi-api

API que recibe facturas CFDI 4.0 (las facturas electrónicas del SAT de México), las valida y guarda el resultado para consultarlo. La validación la hace [Asistente CFDI](https://github.com/crisscott/cfdi-assistant), con más de 250 reglas.

> **En construcción.** Ya recibe facturas y las valida en segundo plano con Kafka. Falta la documentación en inglés.

## Correrla

Solo necesitas Docker:

```sh
docker compose up --build --wait
```

Envía una de las facturas ficticias de [`ejemplos/`](ejemplos/) y consulta el resultado con el folio que recibes. Si todavía dice `RECIBIDA`, vuelve a consultar en un momento:

```sh
curl -H 'Content-Type: application/xml' --data-binary @ejemplos/factura-invalida.xml http://localhost:8080/facturas
curl http://localhost:8080/facturas/FOLIO
```

Para enviar varias a la vez, repite el campo `facturas`:

```sh
curl -F facturas=@ejemplos/factura-valida.xml -F facturas=@ejemplos/factura-invalida.xml http://localhost:8080/lotes
```

La primera vez tarda unos minutos, porque compila el validador desde su código.

| Ruta | Para qué sirve |
| --- | --- |
| `POST /facturas` | Enviar un XML de hasta 2 MB. Responde 202 con un folio |
| `POST /lotes` | Enviar hasta 100 XML. Responde 202 con el folio de cada uno |
| `GET /facturas/{folio}` | Consultar el estado y los hallazgos |
| `GET /facturas?estado=INVALIDA` | Listar por estado, con `pagina` y `tamano` |

El detalle está en el [contrato de la API](specs/002-recibir-facturas/contracts/api.md). El XML se borra al terminar la validación: quedan el estado y los hallazgos.

Si una factura no se puede procesar tras tres reintentos, queda en `ERROR`. Después de corregir la causa, `scripts/reintentar-errores.sh` las procesa otra vez.

La API no tiene control de acceso, así que solo escucha en tu propia computadora. No la publiques en internet.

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
| Mensajería | Kafka 4.4 con Spring Kafka |
| Datos | PostgreSQL 18, con Flyway |
| Pruebas | JUnit, AssertJ y Testcontainers |
| Entorno | Docker Compose y GitHub Actions |

## Etapas

El proyecto sigue [GitHub Spec Kit](https://github.com/github/spec-kit): cada etapa tiene su especificación en [`specs/`](specs/).

1. **[Base](specs/001-base/spec.md):** proyecto, Docker Compose, CI y el validador funcionando dentro de Spring Boot.
2. **[API sin Kafka](specs/002-recibir-facturas/spec.md):** enviar una factura, validarla al momento y guardar el resultado.
3. **[Kafka](specs/003-validar-con-kafka/spec.md):** la validación pasa a segundo plano, sin perder ni repetir facturas.
4. **[Fallas](specs/004-fallas-y-lotes/spec.md):** reintentos, cola de errores y lotes.
5. **Presentación:** documentación en español e inglés, y ejemplos.

**Mejora posterior:** publicar `cfdi-core` en Maven Central, para usarlo como cualquier otra librería en vez de compilarlo desde su tag.

## Privacidad

Las pruebas y los ejemplos usan solo facturas ficticias.

## Licencia

[MIT](LICENSE)
