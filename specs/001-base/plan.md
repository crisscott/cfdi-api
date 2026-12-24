# Implementation Plan: Base del proyecto

**Branch**: `claude/project-thread-g65jth` | **Date**: 2026-12-23 | **Spec**: [spec.md](spec.md)

## Summary

Aplicación Spring Boot con un adaptador sobre `cfdi-core`, PostgreSQL en Docker Compose y CI.

## Technical Context

Java 25, Spring Boot 4.2.0, PostgreSQL 18, Testcontainers, `cfdi-core` 0.10.0.

## Decisiones

- **Jackson:** `cfdi-core` pide 3.3.0 y Spring Boot administra 3.1.8. Se queda la de Spring Boot. `cfdi-core` solo usa Jackson para escribir su reporte JSON, que el adaptador no necesita. Aun así, la prueba del adaptador lo escribe con 3.1.8 en todas las facturas ficticias, así que un choque se notaría.
- **`cfdi-core` sin Maven Central:** `scripts/instalar-cfdi-core.sh` lo compila desde su tag, tanto en el CI como en la imagen de Docker. Se descartó copiar el jar al repositorio.
- **Facturas de prueba:** se usan las del `test-jar` de `cfdi-core`, para no copiarlas.
- **Aislamiento:** lo comprueba una prueba que lee el código fuente. No hace falta otra dependencia.
- **Spring Boot 4.2.0 y no 4.2.1:** la 4.2.1 salió el 17 de diciembre y no cumple los 7 días.
- **Flyway y Kafka** entran con la etapa que los usa.

## Constitution Check

| Principio | Cumple | Cómo |
|---|---|---|
| I. Validador aislado | Sí | `ValidadorCfdiCore` y `DependenciaAisladaTest` |
| II. Sin pérdidas ni repetidos | No aplica | Entra con la etapa 3 |
| III. Privacidad | Sí | Facturas ficticias; puertos en `127.0.0.1` |
| IV. Piezas reales | Sí | PostgreSQL con Testcontainers |
| V. Un comando | Sí | `compose.yaml`, probado en el CI |

## Project Structure

```text
src/main/java/dev/crisscott/facturas/
├── CfdiApiApplication.java
└── validacion/            interfaz y resultado propios
    └── cfdicore/          el adaptador, única clase que conoce cfdi-core
scripts/instalar-cfdi-core.sh
Dockerfile, compose.yaml, .github/
```

## Complexity Tracking

Sin violaciones.
