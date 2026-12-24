# Implementation Plan: Fallas y lotes

**Branch**: `claude/project-thread-g65jth` | **Date**: 2026-12-24 | **Spec**: [spec.md](spec.md)

## Summary

El manejo de errores de Spring Kafka reintenta, publica en el tema `facturas-recibidas-dlt` y marca la factura. Los lotes entran por `POST /lotes` y reutilizan el envío de una factura.

## Technical Context

Java 25, Spring Boot 4.2.0, Spring Kafka 4.2. Sin dependencias nuevas.

## Decisiones

- **Dos tipos de falla:** si la base no responde, se reintenta sin límite. Cualquier otra falla se reintenta tres veces, cada 5 segundos.
- **Primero la cola de errores y después el estado:** si algo falla entre los dos pasos, el aviso se procesa otra vez. Puede quedar repetido en la cola de errores, pero no se pierde.
- **Sin mensaje ni traza en la cola de errores:** Spring Kafka los agrega en los encabezados, y podrían traer datos de la factura. Queda solo la clase de la excepción.
- **El XML se conserva en `ERROR`:** la validación no terminó, así que la constitución lo permite, y sin él no habría qué reintentar.
- **Reintentar es una instrucción de SQL:** regresa la factura a `RECIBIDA` y crea su aviso pendiente. De ahí sigue el camino normal.
- **Lotes con `multipart/form-data`:** funciona con cualquier cliente y no obliga a armar un ZIP. Los archivos van a disco temporal, no a memoria, y se leen uno por uno.
- **Un lote es una transacción:** un envío a medias obligaría al cliente a averiguar qué entró.

## Modelo de datos

`facturas.estado` acepta `ERROR`, y `facturas.xml` existe si el estado es `RECIBIDA` o `ERROR`.

## Constitution Check

| Principio | Cumple | Cómo |
|---|---|---|
| I. Validador aislado | Sí | Sin cambios |
| II. Sin pérdidas ni repetidos | Sí | Cola de errores; el aviso que falla ya no detiene a los demás |
| III. Privacidad | Sí | Cola de errores sin datos de la factura |
| IV. Piezas reales | Sí | PostgreSQL y Kafka con Testcontainers; lotes con un servidor real |
| V. Un comando | Sí | El CI también envía un lote |

## Project Structure

```text
src/main/java/dev/crisscott/facturas/
├── api/LotesController.java
├── factura/      FacturasServicio.recibirLote, ValidacionServicio.marcarError
└── mensajeria/KafkaConfig.java
src/main/resources/db/migration/V3__estado_error.sql
scripts/reintentar-errores.sh, scripts/reintentar-errores.sql
```

## Complexity Tracking

Sin violaciones. Se resuelve la excepción de la etapa 3.
