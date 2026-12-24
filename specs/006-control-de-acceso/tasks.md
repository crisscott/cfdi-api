# Tasks: Control de acceso

**Input**: `specs/006-control-de-acceso/`

## Phase 1: Setup

- [X] T001 `spring-boot-starter-security` y `V4__clientes.sql`, con prueba de la migración sobre datos existentes (FR-003, FR-006)

## Phase 2: User Story 1 - Sin clave no se entra (P1)

- [X] T002 [US1] `FiltroClave` y `SeguridadConfig` (FR-001, FR-002, FR-007)
- [X] T003 [US1] Pruebas: todas las rutas sin clave, clave inventada, revocada y mal escrita (SC-001, SC-003)

## Phase 3: User Story 2 - Cada cliente ve solo lo suyo (P1)

- [X] T004 [US2] El cliente en `FacturasServicio`, `FacturasRepositorio` y los controladores (FR-003, FR-004, FR-005)
- [X] T005 [US2] Pruebas con dos clientes en todas las rutas (SC-002)

## Phase 4: User Story 3 - Dar y quitar claves (P2)

- [X] T006 [US3] `scripts/claves.sh`: crear, listar y revocar (FR-008, FR-009)
- [X] T007 [US3] `probar-ejemplos.sh` crea su clave, la usa y la revoca, también en el CI

## Phase 5: Polish

- [X] T008 README y Kafka en los dos idiomas, contrato, `AGENTS.md` y constitución
- [X] T009 `./mvnw verify` y revisión del diff
- [ ] T010 CI en verde en el PR
