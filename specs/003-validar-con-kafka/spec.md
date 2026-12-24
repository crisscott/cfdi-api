# Feature Specification: Validar en segundo plano con Kafka

**Feature Branch**: `claude/project-thread-g65jth`

**Created**: 2026-12-23

**Status**: Draft

**Input**: "Etapa 3, Kafka: la validación pasa a segundo plano, con avisos pendientes e idempotencia."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Enviar sin esperar la validación (Priority: P1)

Un sistema envía muchas facturas seguidas. Recibe cada folio de inmediato y consulta el resultado después.

**Why this priority**: es lo que permite recibir muchas facturas juntas sin que el envío dependa de cuánto tarda la validación.

**Independent Test**: enviar 100 facturas y esperar 100 resultados.

**Acceptance Scenarios**:

1. **Given** una factura recién enviada, **When** se consulta antes de validarse, **Then** su estado es `RECIBIDA` y no tiene hallazgos.
2. **Given** 100 facturas enviadas, **When** termina la validación, **Then** hay 100 resultados, sin repetidos.
3. **Given** una factura ya validada, **When** se revisa lo guardado, **Then** su XML ya no está.

---

### User Story 2 - No perder facturas cuando algo se cae (Priority: P1)

Si Kafka o el validador dejan de funcionar un rato, las facturas esperan y se validan cuando vuelven.

**Why this priority**: una factura aceptada con folio no se puede perder.

**Independent Test**: detener Kafka, enviar facturas, reanudarlo y ver sus resultados.

**Acceptance Scenarios**:

1. **Given** Kafka caído, **When** se envía una factura, **Then** se recibe su folio, y se valida cuando Kafka vuelve.
2. **Given** el validador detenido con facturas en espera, **When** vuelve, **Then** las valida todas.
3. **Given** que no se pudo guardar el aviso, **When** falla el envío, **Then** tampoco queda guardada la factura.

---

### User Story 3 - Avisos repetidos (Priority: P1)

Si el mismo aviso llega más de una vez, el resultado no cambia.

**Why this priority**: Kafka garantiza que un aviso llega al menos una vez, no exactamente una.

**Independent Test**: publicar dos veces el mismo aviso.

**Acceptance Scenarios**:

1. **Given** una factura ya validada, **When** llega otra vez su aviso, **Then** se ignora sin validar de nuevo.
2. **Given** dos avisos iguales que se procesan al mismo tiempo, **When** ambos terminan, **Then** se guarda un solo resultado.

### Edge Cases

- La base falla mientras se guarda un resultado: el aviso se reintenta y la factura no se pierde.
- El aviso es de una factura que no existe: se ignora.

## Requirements *(mandatory)*

- **FR-001**: El sistema DEBE guardar la factura y su aviso pendiente en la misma transacción, y responder sin validar.
- **FR-002**: El sistema DEBE publicar los avisos pendientes y borrarlos solo cuando Kafka confirme que los recibió.
- **FR-003**: El aviso DEBE llevar solo el folio.
- **FR-004**: El sistema DEBE validar cada factura al leer su aviso y guardar un solo resultado, aunque el aviso se repita.
- **FR-005**: El XML DEBE borrarse en la misma transacción que guarda el resultado.
- **FR-006**: Un aviso DEBE darse por leído solo después de procesarse.
- **FR-007**: Recibir y consultar facturas NO DEBE depender de que Kafka funcione.
- **FR-008**: El envío DEBE responder igual que en la etapa 2.

### Key Entities

- **Factura**: ahora puede estar `RECIBIDA`, y solo entonces conserva su XML.
- **Aviso pendiente**: el folio de una factura que falta anunciar en Kafka.

## Success Criteria *(mandatory)*

- **SC-001**: 100 facturas enviadas dan 100 resultados, sin repetidos.
- **SC-002**: Ninguna factura se pierde si la aplicación se mata a la mitad y vuelve a arrancar.
- **SC-003**: Con Kafka caído, el envío sigue respondiendo con el folio.

## Assumptions

- Un aviso que falla se reintenta sin límite y detiene a los que siguen en su partición. Apartarlo en una cola de errores, con el estado `ERROR`, es la etapa 4.
- La API y el validador corren en la misma aplicación. Se puede levantar más de una para repartir el trabajo.
