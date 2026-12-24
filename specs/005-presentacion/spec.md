# Feature Specification: Presentación

**Feature Branch**: `claude/project-thread-g65jth`

**Created**: 2026-12-24

**Status**: Draft

**Input**: "Etapa 5, Presentación: documentación en español e inglés, y ejemplos."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Entender el proyecto sin instalarlo (Priority: P1)

Alguien abre el repositorio y, solo con el README, sabe qué hace la API, cómo está hecha y qué responde.

**Independent Test**: leer el README y encontrar qué hace, un ejemplo con su respuesta, el diseño y los límites.

**Acceptance Scenarios**:

1. **Given** el README, **When** se lee el ejemplo, **Then** muestra una petición y la respuesta que da la API de verdad.

---

### User Story 2 - Leerlo en inglés (Priority: P1)

Quien no lee español encuentra el mismo contenido en inglés, incluida la explicación de Kafka.

**Independent Test**: comparar las secciones de cada documento en los dos idiomas.

**Acceptance Scenarios**:

1. **Given** el README en español, **When** se busca la versión en inglés, **Then** está enlazada al inicio, y al revés.
2. **Given** los dos idiomas, **When** se comparan, **Then** tienen las mismas secciones y los mismos comandos.

### Edge Cases

- Los mensajes de la API están solo en español: la versión en inglés lo dice.

## Requirements *(mandatory)*

- **FR-001**: El README y la explicación de Kafka DEBEN existir en español y en inglés, enlazados entre sí.
- **FR-002**: Los ejemplos DEBEN usar solo las facturas ficticias de `ejemplos/` y mostrar respuestas reales de la API.
- **FR-003**: El README DEBE decir qué no hace el proyecto.
- **FR-004**: Un cambio en un idioma DEBE llevar el mismo cambio en el otro, en el mismo PR.

## Success Criteria *(mandatory)*

- **SC-001**: Los dos idiomas tienen las mismas secciones y los mismos comandos.
- **SC-002**: Todos los enlaces internos llevan a un archivo que existe.

## Assumptions

- Las specs, la constitución y el contrato de la API se quedan en español.
- La ficha del proyecto en crisscott.dev va en el repositorio de ese sitio, con su propio PR.
