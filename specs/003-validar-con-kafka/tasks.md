# Tasks: Validar en segundo plano con Kafka

**Input**: `specs/003-validar-con-kafka/`

## Phase 1: Setup

- [ ] T001 Agregar Kafka en `pom.xml` y `compose.yaml`
- [ ] T002 `V2__avisos_pendientes.sql` y el estado `RECIBIDA`

## Phase 2: User Story 1 - Segundo plano (P1)

- [ ] T003 [US1] `FacturasServicio` guarda la factura y su aviso en una transacción (FR-001, FR-008)
- [ ] T004 [US1] `PublicadorAvisos` publica y borra los avisos (FR-002, FR-003)
- [ ] T005 [US1] `LectorAvisos` y `ValidacionServicio` validan y guardan el resultado (FR-004, FR-005, FR-006)
- [ ] T006 [US1] Prueba de 100 facturas (SC-001) y ajuste de las pruebas de la etapa 2

## Phase 3: User Story 2 - Caídas (P1)

- [ ] T007 [US2] Pruebas con Kafka en pausa, lector detenido y falla al guardar (FR-007, SC-003)
- [ ] T008 [US2] Matar la aplicación a la mitad y volver a arrancarla, a mano (SC-002)

## Phase 4: User Story 3 - Repetidos (P1)

- [ ] T009 [US3] Pruebas de aviso repetido y de avisos simultáneos

## Phase 5: Polish

- [ ] T010 `docs/kafka.md`, README y contrato de la API
- [ ] T011 `./mvnw verify`, arranque con Docker y revisión del diff
- [ ] T012 CI en verde en el PR
