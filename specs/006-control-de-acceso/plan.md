# Implementation Plan: Control de acceso

**Branch**: `claude/project-thread-g65jth` | **Date**: 2026-12-24 | **Spec**: [spec.md](spec.md)

## Summary

Un filtro de Spring Security lee la clave de `Authorization: Bearer`, busca su *hash* en PostgreSQL y deja al cliente en la petición. Cada consulta de facturas filtra por ese cliente.

## Technical Context

Java 25, Spring Boot 4.2.0. Dependencia nueva, aprobada por el mantenedor: `spring-boot-starter-security`, con la versión que administra Spring Boot.

## Decisiones

- **Claves y no OAuth 2:** quien entra es un sistema, no una persona. Una clave basta y no obliga a levantar un servidor de identidad. El mantenedor eligió entre las dos.
- **Negar por omisión:** la configuración protege cualquier ruta y solo exceptúa `/actuator/health`. Una prueba recorre todas las rutas registradas.
- **SHA-256 y no bcrypt:** bcrypt protege contraseñas fáciles de adivinar. Estas claves tienen 244 bits al azar, así que no se pueden adivinar, y un *hash* rápido permite buscarlas por índice en cada petición.
- **La clave la genera PostgreSQL:** así nunca aparece en una línea de comandos ni en el texto de una instrucción de SQL, y no hace falta instalar nada más que Docker.
- **Sin caché:** se consulta la base en cada petición para que revocar sea inmediato.
- **El cliente es un parámetro de `FacturasServicio`:** quien llame al servicio tiene que decir de quién es la factura. El compilador no deja olvidarlo.
- **404 para una factura ajena:** un 403 confirmaría que el folio existe.

## Modelo de datos

- `clientes`: `id`, `nombre` único y `creado_en`.
- `claves`: `id`, `cliente_id`, `hash` único, `creada_en` y `revocada_en`.
- `facturas.cliente_id`: obligatorio. Los dos índices de listado empiezan por él.

La migración asigna las facturas que ya existan al cliente `anterior`. Si no hay ninguna, no lo crea.

## Constitution Check

| Principio | Cumple | Cómo |
|---|---|---|
| I. Validador aislado | Sí | Sin cambios |
| II. Sin pérdidas ni repetidos | Sí | Sin cambios en la mensajería. Revocar una clave no detiene facturas en espera |
| III. Privacidad | Sí | Se amplía: ver la enmienda |
| IV. Piezas reales | Sí | Las claves y la migración se prueban con PostgreSQL |
| V. Un comando | Sí | `docker compose up` sigue levantando todo. Crear la clave es un paso aparte, a propósito (FR-009) |

**Enmienda 1.1.0 a la constitución:** el principio III pedía puertos locales "mientras no haya control de acceso". Ahora exige el control de acceso y mantiene los puertos locales mientras no haya HTTPS ni límite de peticiones.

## Project Structure

```text
src/main/java/dev/crisscott/facturas/acceso/
├── Cliente.java
├── ClientesRepositorio.java
├── FiltroClave.java
└── SeguridadConfig.java
src/main/resources/db/migration/V4__clientes.sql
scripts/claves.sh
```

## Complexity Tracking

Sin violaciones.
