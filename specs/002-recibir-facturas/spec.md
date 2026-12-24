# Feature Specification: Recibir y consultar facturas

**Feature Branch**: `claude/project-thread-g65jth`

**Created**: 2026-12-23

**Status**: Draft

**Input**: "Etapa 2, API sin Kafka: enviar una factura CFDI en XML, validarla al momento, guardar el resultado en PostgreSQL y consultarlo por folio o por estado."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Enviar una factura y ver su resultado (Priority: P1)

Un sistema envía el XML de una factura, recibe un folio y con él consulta si es válida y qué problemas tiene.

**Why this priority**: es la razón de ser de la API.

**Independent Test**: enviar una factura ficticia con un error conocido y consultar su folio.

**Acceptance Scenarios**:

1. **Given** una factura correcta, **When** se envía, **Then** se recibe un folio, y al consultarlo el estado es `VALIDA` y no hay hallazgos.
2. **Given** una factura con un error, **When** se envía y se consulta, **Then** el estado es `INVALIDA` y cada hallazgo trae su código, ruta, mensaje, referencia y valores, en el orden del validador.
3. **Given** una factura solo con avisos, **When** se consulta, **Then** el estado es `VALIDA` y los avisos aparecen.
4. **Given** un folio que no existe, **When** se consulta, **Then** la respuesta dice que no existe.

---

### User Story 2 - Listar facturas por estado (Priority: P2)

Una persona pide las facturas inválidas para revisarlas, de la más reciente a la más antigua y por páginas.

**Why this priority**: con muchas facturas, consultar folio por folio no alcanza.

**Independent Test**: enviar varias facturas y listar solo las inválidas.

**Acceptance Scenarios**:

1. **Given** facturas válidas e inválidas, **When** se listan las `INVALIDA`, **Then** solo salen esas, con el total.
2. **Given** más facturas que el tamaño de página, **When** se pide la segunda página, **Then** salen las que siguen, sin repetir.
3. **Given** un estado que no existe, **When** se lista, **Then** la respuesta explica el error.

### Edge Cases

- El XML pasa de 2 MB, aunque el envío no declare su tamaño: se rechaza y no se guarda nada.
- El envío llega vacío o no dice ser XML: se rechaza y no se guarda nada.
- El contenido no es un CFDI o es XML mal formado: se guarda como `INVALIDA` con su hallazgo.
- El validador falla de forma inesperada: la respuesta es un error y no se guarda nada.
- La misma factura se envía dos veces: son dos envíos, cada uno con su folio.

## Requirements *(mandatory)*

- **FR-001**: El sistema DEBE aceptar una factura en XML de hasta 2 MB y responder con un folio único.
- **FR-002**: El sistema DEBE guardar el estado y todos los hallazgos, completos o nada.
- **FR-003**: El sistema NO DEBE guardar el XML. La validación termina durante el envío.
- **FR-004**: El sistema DEBE permitir consultar una factura por su folio.
- **FR-005**: El sistema DEBE listar facturas por estado y por páginas de hasta 100, con las más recientes primero.
- **FR-006**: Los errores DEBEN explicarse en español y con un formato estándar.
- **FR-007**: Los registros NO DEBEN contener datos de la factura, tampoco cuando algo falla.
- **FR-008**: La respuesta al envío NO DEBE cambiar cuando la validación pase a segundo plano (etapa 3).

### Key Entities

- **Factura**: folio, estado y fecha en que se recibió.
- **Hallazgo**: un problema de una factura, con su posición en el reporte.

## Success Criteria *(mandatory)*

- **SC-001**: El resultado consultado es igual al del Asistente CFDI para la misma factura.
- **SC-002**: Una persona envía una factura de ejemplo y ve su resultado con dos comandos del README.
- **SC-003**: Los envíos rechazados no dejan nada guardado.

## Assumptions

- Los estados `RECIBIDA` y `ERROR` y los lotes entran con las etapas que los usan.
- El listado no incluye los hallazgos; para eso se consulta cada folio.
- No hay control de acceso ni borrado de resultados.
