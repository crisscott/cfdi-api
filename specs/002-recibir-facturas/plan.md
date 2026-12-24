# Implementation Plan: Recibir y consultar facturas

**Branch**: `claude/project-thread-g65jth` | **Date**: 2026-12-23 | **Spec**: [spec.md](spec.md)

## Summary

Un controlador REST, un servicio que valida y guarda, y un repositorio con SQL sobre dos tablas creadas con Flyway. Contrato: [contracts/api.md](contracts/api.md).

## Technical Context

Java 25, Spring Boot 4.2.0, PostgreSQL 18. Dependencia nueva: Flyway, ya acordada en el README.

## Decisiones

- **`JdbcClient` y no JPA:** son dos tablas que se insertan una vez y no se modifican. El SQL queda a la vista y no se agrega otra dependencia.
- **Hallazgos en su propia tabla y no en JSON:** la base garantiza sus campos obligatorios y su orden.
- **La validación ocurre fuera de la transacción:** no ocupa una conexión mientras calcula.
- **El tamaño se mide al leer:** se leen como máximo 2 MB y un byte, así que el límite vale aunque no llegue `Content-Length`.
- **Registros:** `logServerErrorDetail=false` evita que un error de PostgreSQL copie los valores de la fila en los registros.
- **El XML no se guarda:** la constitución pide borrarlo al terminar de validar, y aquí termina antes de guardar. La etapa 3 tendrá que guardarlo mientras espera.

## Modelo de datos

| Tabla | Columnas |
|---|---|
| `facturas` | `folio` (UUID, llave), `estado`, `recibida_en` |
| `hallazgos` | `folio` y `orden` (llave), `codigo`, `severidad`, `ruta`, `mensaje`, `referencia`, `esperado`, `encontrado`, `detalle` |

## Constitution Check

| Principio | Cumple | Cómo |
|---|---|---|
| I. Validador aislado | Sí | El servicio usa `ValidadorFactura` |
| II. Sin pérdidas ni repetidos | Parcial | Factura y hallazgos se guardan en una transacción; los avisos entran en la etapa 3 |
| III. Privacidad | Sí | No se guarda el XML; registros sin datos; ejemplos ficticios |
| IV. Piezas reales | Sí | PostgreSQL con Testcontainers y validador falso en las pruebas de la API |
| V. Un comando | Sí | El CI envía una factura a la API levantada con Docker |

## Project Structure

```text
src/main/java/dev/crisscott/facturas/
├── api/FacturasController.java
└── factura/   EstadoFactura, Factura, ResumenFactura, PaginaFacturas, FacturasRepositorio, FacturasServicio
src/main/resources/db/migration/V1__facturas.sql
src/main/resources/messages.properties
ejemplos/
```

## Complexity Tracking

Sin violaciones.
