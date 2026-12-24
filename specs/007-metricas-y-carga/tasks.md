# Tasks: Métricas y prueba de carga

**Input**: `specs/007-metricas-y-carga/`

## Phase 1: User Story 1 - Ver cómo va el sistema (P1)

- [X] T001 [US1] `Metricas`, `V5__facturas_sin_resultado.sql` y el puerto 8081 (FR-001, FR-002, FR-003)
- [X] T002 [US1] `MetricasTest`: conteos, espera, lotes rechazados y privacidad
- [X] T003 [US1] Prometheus y el tablero de Grafana en `compose.yaml` (FR-004, FR-005)

## Phase 2: User Story 2 - Saber cuánto aguanta (P1)

- [X] T004 [US2] `scripts/prueba-de-carga.sh` (FR-006, SC-003)
- [X] T005 [US2] Medir, comparar con la etapa 2 y publicar en `docs/rendimiento.md` (FR-007)

## Phase 3: Polish

- [X] T006 README en los dos idiomas, `AGENTS.md`, constitución y CI (SC-001, SC-002)
- [X] T007 `./mvnw verify` y revisión del diff
- [ ] T008 CI en verde en el PR
