# Tasks: Recibir y consultar facturas

**Input**: `specs/002-recibir-facturas/`

## Phase 1: Setup

- [ ] T001 Agregar Flyway en `pom.xml` y las tablas en `db/migration/V1__facturas.sql`

## Phase 2: User Story 1 - Enviar y consultar (P1)

- [ ] T002 [US1] `Factura`, `EstadoFactura`, `FacturasRepositorio` y `FacturasServicio` en `factura/` (FR-002, FR-003)
- [ ] T003 [US1] `POST /facturas` y `GET /facturas/{folio}` en `api/FacturasController.java` (FR-001, FR-004, FR-008)
- [ ] T004 [US1] Errores en español con `application/problem+json` (FR-006) y registros sin datos (FR-007)
- [ ] T005 [US1] `FacturasApiTest`, con PostgreSQL real y validador falso, incluidos los casos límite
- [ ] T006 [US1] Recorrido completo con el validador real en `CfdiApiApplicationTest` (SC-001)

## Phase 3: User Story 2 - Listar (P2)

- [ ] T007 [US2] `GET /facturas` con estado y páginas, y sus pruebas (FR-005)

## Phase 4: Polish

- [ ] T008 Facturas de ejemplo en `ejemplos/`, README y envío de una factura en el trabajo `compose` del CI (SC-002)
- [ ] T009 `./mvnw verify`, arranque con Docker y revisión del diff
- [ ] T010 CI en verde en el PR
