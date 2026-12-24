# Tasks: Base del proyecto

**Input**: `specs/001-base/`

## Phase 1: Setup

- [X] T001 Proyecto Spring Boot con Maven y wrapper en `pom.xml`
- [X] T002 `scripts/instalar-cfdi-core.sh`, con el commit del tag fijo

## Phase 2: User Story 1 - El validador (P1)

- [X] T003 [US1] `ValidadorFactura`, `ResultadoValidacion`, `Hallazgo` y `Severidad` en `validacion/`
- [X] T004 [US1] Adaptador `ValidadorCfdiCore` y su prueba contra todas las facturas ficticias
- [X] T005 [US1] `DependenciaAisladaTest`

## Phase 3: User Story 2 - Un comando (P1)

- [X] T006 [US2] Conexión a PostgreSQL, `/actuator/health` y `CfdiApiApplicationTest`
- [X] T007 [US2] `Dockerfile` y `compose.yaml`

## Phase 4: User Story 3 - CI (P2)

- [X] T008 [US3] `.github/workflows/ci.yml` y `.github/dependabot.yml`

## Phase 5: Polish

- [X] T009 README, `AGENTS.md` y constitución
- [ ] T010 CI en verde en el PR
- [ ] T011 Correr `docker compose up --build --wait` en la computadora del mantenedor
