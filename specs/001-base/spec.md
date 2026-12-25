# Feature Specification: Base del proyecto

**Feature Branch**: `claude/project-thread-g65jth`

**Created**: 2026-12-23

**Status**: Draft

**Input**: "Proyecto Spring Boot, Docker Compose, CI y prueba de que `cfdi-core` funciona dentro."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - El validador funciona dentro de la API (Priority: P1)

Quien desarrolla la API valida una factura desde Spring Boot y obtiene lo mismo que con el Asistente CFDI.

**Why this priority**: es el mayor riesgo del proyecto. `cfdi-core` se compila con otra versión de Jackson que la de Spring Boot; si chocan, cambia el diseño.

**Independent Test**: comparar el resultado del adaptador con el reporte del Asistente CFDI en todas sus facturas ficticias.

**Acceptance Scenarios**:

1. **Given** una factura ficticia correcta, **When** se valida, **Then** el resultado es válido y no tiene hallazgos.
2. **Given** una factura con un error conocido, **When** se valida, **Then** trae el mismo código, ruta, mensaje y valores que el reporte del Asistente CFDI.
3. **Given** un texto que no es XML, **When** se valida, **Then** el resultado es inválido y no se lanza una excepción.

---

### User Story 2 - Levantar todo con un comando (Priority: P1)

Una persona que solo tiene Docker clona el repositorio y deja la API corriendo con su base de datos.

**Why this priority**: es la forma de probar cada etapa siguiente.

**Independent Test**: correr `docker compose up --build --wait` y consultar `/actuator/health`.

**Acceptance Scenarios**:

1. **Given** una computadora con Docker y sin Java, **When** corre el comando, **Then** la API responde `UP`.
2. **Given** la API corriendo, **When** otra computadora de la red intenta entrar, **Then** no puede, porque los puertos solo se abren en `127.0.0.1`.

---

### User Story 3 - Cada cambio se comprueba solo (Priority: P2)

Al abrir un PR, el CI compila, corre las pruebas y levanta todo con Docker.

**Independent Test**: abrir un PR y ver los dos trabajos en verde.

**Acceptance Scenarios**:

1. **Given** un PR que usa `cfdi-core` fuera del adaptador, **When** corre el CI, **Then** falla.

### Edge Cases

- El tag de `cfdi-core` cambia de commit: la instalación se detiene.
- PostgreSQL tarda en arrancar: la API espera a que esté sano.

## Requirements *(mandatory)*

- **FR-001**: La API DEBE definir su propia interfaz de validación y su propio resultado.
- **FR-002**: Una sola clase DEBE conocer `cfdi-core`, y una prueba DEBE comprobarlo.
- **FR-003**: `cfdi-core` v0.10.0 DEBE obtenerse de su tag y verificarse contra un commit fijo. Desde v0.11.0 se descarga de Maven Central, con versión fija.
- **FR-004**: `docker compose up` DEBE levantar la API y PostgreSQL.
- **FR-005**: La API DEBE informar si está sana, incluida su conexión a la base.
- **FR-006**: El CI DEBE correr las pruebas y el arranque con Docker en cada PR.

## Success Criteria *(mandatory)*

- **SC-001**: Todas las facturas ficticias del Asistente CFDI dan el mismo resultado en la API.
- **SC-002**: La API queda sana con un solo comando.

## Assumptions

- Recibir facturas, las tablas y Kafka quedan para las etapas 2 y 3.
