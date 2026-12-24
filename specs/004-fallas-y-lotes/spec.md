# Feature Specification: Fallas y lotes

**Feature Branch**: `claude/project-thread-g65jth`

**Created**: 2026-12-24

**Status**: Draft

**Input**: "Etapa 4, Fallas: reintentos, cola de errores y lotes."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Una factura que falla no detiene a las demás (Priority: P1)

Si una factura no se puede procesar, se reintenta tres veces y se aparta. Las demás siguen su camino, y quien la envió ve que quedó en error.

**Why this priority**: hoy una sola factura con un problema detiene a todas las que esperan detrás.

**Independent Test**: provocar una falla permanente en una factura y ver que las siguientes se validan.

**Acceptance Scenarios**:

1. **Given** una factura cuyo procesamiento falla siempre, **When** se agotan tres reintentos, **Then** su estado es `ERROR` y su aviso queda en la cola de errores.
2. **Given** esa factura, **When** hay otras detrás, **Then** se validan.
3. **Given** una falla que se resuelve antes del tercer reintento, **When** se reintenta, **Then** la factura obtiene su resultado normal.

---

### User Story 2 - Una caída de la base no manda facturas a error (Priority: P1)

Si lo que falla es la base de datos, el problema no es de la factura. El sistema espera a que vuelva.

**Why this priority**: sin esta distinción, una caída de un minuto dejaría en error facturas que no tienen nada malo.

**Independent Test**: detener la base más tiempo que el que toman tres reintentos y reanudarla.

**Acceptance Scenarios**:

1. **Given** facturas en espera y la base caída, **When** la base vuelve, **Then** todas obtienen su resultado y ninguna queda en `ERROR`.

---

### User Story 3 - Reintentar lo que quedó en error (Priority: P2)

Quien opera el sistema corrige la causa y vuelve a procesar las facturas en `ERROR`, sin pedirlas otra vez.

**Independent Test**: dejar una factura en `ERROR`, quitar la causa y reintentar.

**Acceptance Scenarios**:

1. **Given** facturas en `ERROR` y la causa resuelta, **When** se pide reintentar, **Then** obtienen su resultado.

---

### User Story 4 - Enviar un lote (Priority: P2)

Un sistema envía hasta 100 facturas en una sola petición y recibe el folio de cada una.

**Independent Test**: enviar 100 facturas en un lote y obtener 100 resultados.

**Acceptance Scenarios**:

1. **Given** 100 archivos, **When** se envían juntos, **Then** se recibe el nombre y el folio de cada uno, en el mismo orden, y cada uno obtiene su resultado.
2. **Given** un lote con un archivo vacío o de más de 2 MB, **When** se envía, **Then** se rechaza completo y la respuesta explica por qué.
3. **Given** más de 100 archivos o ninguno, **When** se envía, **Then** se rechaza y no se guarda nada.

### Edge Cases

- El aviso no trae un folio válido: se aparta sin detener a los demás.
- La cola de errores no está disponible: el aviso no se da por leído y se vuelve a intentar.
- Un archivo del lote no es un CFDI: el lote se acepta y esa factura queda `INVALIDA`.
- Llega un aviso repetido de una factura en `ERROR`: se ignora.

## Requirements *(mandatory)*

- **FR-001**: El sistema DEBE reintentar tres veces un aviso que falla y después apartarlo en una cola de errores.
- **FR-002**: Una factura apartada DEBE quedar en estado `ERROR`, y se DEBE poder consultar y listar.
- **FR-003**: Mientras la base no responda, el sistema DEBE reintentar sin límite y sin marcar `ERROR`.
- **FR-004**: Un aviso DEBE darse por leído solo cuando ya está en la cola de errores y su factura en `ERROR`.
- **FR-005**: La cola de errores DEBE llevar el folio y el tipo de falla, y NO DEBE llevar datos de la factura.
- **FR-006**: El sistema DEBE conservar el XML de una factura en `ERROR` para poder reintentarla.
- **FR-007**: El sistema DEBE ofrecer una forma de reintentar las facturas en `ERROR`.
- **FR-008**: El sistema DEBE aceptar lotes de 1 a 100 archivos de hasta 2 MB cada uno, completos o nada.

## Success Criteria *(mandatory)*

- **SC-001**: Con una factura que falla siempre, todas las demás obtienen su resultado.
- **SC-002**: Tras una caída de la base, ninguna factura queda en `ERROR`.
- **SC-003**: Un lote de 100 facturas da 100 resultados, sin repetidos.

## Assumptions

- Reintentar es tarea de quien opera el sistema y se hace con un script, no con una ruta de la API, que no tiene control de acceso.
- La consulta no dice por qué falló una factura. El tipo de falla está en los registros y en la cola de errores.
