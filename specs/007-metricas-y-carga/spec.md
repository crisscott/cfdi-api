# Feature Specification: Métricas y prueba de carga

**Feature Branch**: `claude/project-thread-g65jth`

**Created**: 2026-12-24

**Status**: Draft

**Input**: "Métricas y prueba de carga: un tablero muestra facturas por minuto, espera y errores, y se mide cuántas aguanta."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Ver cómo va el sistema (Priority: P1)

Quien opera el sistema abre un tablero y sabe si las facturas fluyen, cuánto esperan y si algo se está quedando atrás.

**Why this priority**: la validación ocurre en segundo plano. Si se detiene, la API sigue respondiendo bien y nadie se entera.

**Independent Test**: enviar facturas, abrir el tablero y ver que los números coinciden con lo enviado.

**Acceptance Scenarios**:

1. **Given** facturas que se envían y se validan, **When** se abre el tablero, **Then** muestra cuántas se reciben y se validan por segundo, y cuánto esperan.
2. **Given** la validación detenida, **When** siguen llegando facturas, **Then** el tablero muestra que crece el número de facturas en espera.
3. **Given** una factura que no se pudo procesar, **When** queda en `ERROR`, **Then** el tablero la cuenta.

---

### User Story 2 - Saber cuánto aguanta (Priority: P1)

Quien evalúa el proyecto encuentra números medidos, sabe cómo se obtuvieron y puede repetir la medición.

**Independent Test**: correr la prueba de carga en otra computadora y obtener el mismo tipo de resultado.

**Acceptance Scenarios**:

1. **Given** el sistema levantado, **When** se corre la prueba con un comando, **Then** muestra cuántas facturas por segundo se reciben y se validan, y cuánto tarda la respuesta.
2. **Given** los números publicados, **When** se leen, **Then** dicen en qué equipo se midieron, cuándo y qué no prueban.

### Edge Cases

- La base no responde: el resto de las métricas se sigue viendo.
- Un lote se rechaza completo: ninguna de sus facturas cuenta como recibida.
- Un aviso repetido: la factura cuenta una sola vez.

## Requirements *(mandatory)*

- **FR-001**: El sistema DEBE medir las facturas recibidas, las validadas por resultado, la espera de principio a fin, la duración de la validación, y cuántas están en espera o en `ERROR`.
- **FR-002**: Las métricas NO DEBEN llevar folios, clientes, RFC ni montos.
- **FR-003**: Las métricas NO DEBEN poder leerse por el puerto de la API ni desde fuera de la computadora.
- **FR-004**: El tablero DEBE venir ya configurado y abrirse sin cuenta, solo para leer.
- **FR-005**: El tablero DEBE ser opcional: la API se levanta igual sin él.
- **FR-006**: La prueba de carga DEBE correr con un comando, sin instalar nada más, y usar solo facturas ficticias.
- **FR-007**: Los resultados publicados DEBEN decir el equipo, la fecha y los límites de la medición.

## Success Criteria *(mandatory)*

- **SC-001**: Tras enviar un número conocido de facturas, el tablero muestra ese mismo número.
- **SC-002**: Un segundo comando basta para tener el tablero funcionando.
- **SC-003**: La prueba de carga termina con todas las facturas validadas y ninguna perdida.

## Fuera de alcance

- Alertas que avisen a alguien.
- Métricas por cliente.
- Medir en varios servidores.

## Assumptions

- Los números sirven para entender cómo se comporta el sistema, no como garantía de rendimiento.
