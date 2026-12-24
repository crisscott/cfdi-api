# Implementation Plan: Validar en segundo plano con Kafka

**Branch**: `claude/project-thread-g65jth` | **Date**: 2026-12-23 | **Spec**: [spec.md](spec.md)

## Summary

El envío guarda la factura y un aviso pendiente. Un proceso publica los avisos en Kafka, y otro los lee, valida y guarda el resultado. La explicación de cada parte está en [docs/kafka.md](../../docs/kafka.md).

## Technical Context

Java 25, Spring Boot 4.2.0, Spring Kafka 4.2, Kafka 4.4. Dependencias nuevas: `spring-boot-starter-kafka` y `testcontainers-kafka`, ya acordadas en el README.

## Decisiones

- **Tabla de avisos pendientes (*transactional outbox*):** PostgreSQL y Kafka no comparten transacción. Publicar directo desde el envío podría dejar una factura sin aviso, o un aviso sin factura.
- **Publicar cada 500 ms leyendo la tabla:** es simple y basta. Se descartó leer el registro de cambios de PostgreSQL (Debezium), que agrega otro servicio.
- **`for update skip locked`:** si hay varias aplicaciones, cada una toma avisos distintos.
- **Idempotencia por estado:** el resultado solo se guarda si la factura sigue `RECIBIDA`. No hace falta una tabla de mensajes procesados.
- **La validación ocurre fuera de la transacción**, como en la etapa 2. Dos avisos iguales pueden validar a la vez, pero solo uno guarda.
- **Reintentos sin límite, cada 5 segundos:** Spring Kafka se rinde tras 10 intentos seguidos y salta el aviso, lo que perdería la factura. La etapa 4 pone el límite junto con la cola de errores.
- **Tres particiones y tres lectores:** permite validar tres facturas a la vez en una sola aplicación.
- **El XML se guarda solo mientras espera:** una restricción de la tabla impide que quede junto a un resultado.

## Modelo de datos

| Cambio | Detalle |
|---|---|
| `facturas.estado` | Acepta también `RECIBIDA` |
| `facturas.xml` | Existe solo si el estado es `RECIBIDA` |
| `avisos_pendientes` | `folio` (llave) y `creado_en` |

## Constitution Check

| Principio | Cumple | Cómo |
|---|---|---|
| I. Validador aislado | Sí | Kafka llama a `ValidacionServicio`, que usa `ValidadorFactura` |
| II. Sin pérdidas ni repetidos | Parcial | Falta apartar el aviso que falla siempre: etapa 4 |
| III. Privacidad | Sí | El aviso lleva solo el folio; el XML se borra al guardar el resultado |
| IV. Piezas reales | Sí | PostgreSQL y Kafka con Testcontainers |
| V. Un comando | Sí | Kafka entra en `compose.yaml` |

## Project Structure

```text
src/main/java/dev/crisscott/facturas/
├── factura/      FacturasServicio, ValidacionServicio, FacturasRepositorio, AvisosPendientes
└── mensajeria/   KafkaConfig, PublicadorAvisos, LectorAvisos
src/main/resources/db/migration/V2__avisos_pendientes.sql
docs/kafka.md
```

## Complexity Tracking

| Excepción | Por qué | Cuándo se resuelve |
|---|---|---|
| Un aviso que falla siempre detiene su partición | Es preferible a perder la factura | Etapa 4 |
