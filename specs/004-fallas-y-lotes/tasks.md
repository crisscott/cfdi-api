# Tasks: Fallas y lotes

**Input**: `specs/004-fallas-y-lotes/`

## Phase 1: Setup

- [X] T001 `V3__estado_error.sql` y el estado `ERROR` (FR-002, FR-006)

## Phase 2: User Stories 1 y 2 - Fallas (P1)

- [X] T002 [US1] Tres reintentos, cola de errores y estado `ERROR` en `KafkaConfig` (FR-001, FR-004, FR-005)
- [X] T003 [US2] Reintentos sin límite si la base no responde (FR-003)
- [X] T004 [US1] Pruebas: falla permanente, falla que se resuelve, aviso sin folio y contenido de la cola de errores
- [X] T005 [US2] Detener la base con facturas en espera, a mano (SC-002)

## Phase 3: User Story 3 - Reintentar (P2)

- [X] T006 [US3] `scripts/reintentar-errores.sh` y su prueba (FR-007)

## Phase 4: User Story 4 - Lotes (P2)

- [X] T007 [US4] `POST /lotes` y `FacturasServicio.recibirLote` (FR-008)
- [X] T008 [US4] `LotesApiTest`, con un servidor real, incluidos los límites (SC-003)

## Phase 5: Polish

- [X] T009 README, contrato, `docs/kafka.md` y lote de ejemplo en el CI
- [X] T010 `./mvnw verify` y revisión del diff
- [X] T011 CI en verde en el PR
