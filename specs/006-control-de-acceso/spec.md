# Feature Specification: Control de acceso

**Feature Branch**: `claude/project-thread-g65jth`

**Created**: 2026-12-24

**Status**: Draft

**Input**: "Control de acceso: cada cliente entra con su credencial y solo ve sus facturas."

Un **cliente** es el sistema de una empresa que envía facturas, no una persona. Se identifica con una **clave** que manda en cada petición.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Sin clave no se entra (Priority: P1)

Un sistema con una clave válida usa la API como hasta ahora. Sin clave, o con una que no sirve, no puede enviar ni consultar nada.

**Why this priority**: hoy cualquiera que alcance la API puede leer todas las facturas.

**Independent Test**: hacer la misma petición con una clave válida, sin clave y con una inventada.

**Acceptance Scenarios**:

1. **Given** una clave válida, **When** se envía o consulta una factura, **Then** la API responde igual que antes.
2. **Given** una petición sin clave o con una que no existe, **When** llega a cualquier ruta de facturas o lotes, **Then** se rechaza con 401 y no se guarda nada.

---

### User Story 2 - Cada cliente ve solo lo suyo (Priority: P1)

Una factura pertenece al cliente que la envió. Los demás no la ven ni se enteran de que existe.

**Why this priority**: sin esto, una clave cualquiera daría acceso a los datos fiscales de todos.

**Independent Test**: enviar facturas con dos clientes y consultar con cada uno las del otro.

**Acceptance Scenarios**:

1. **Given** una factura de un cliente, **When** otro la consulta por su folio, **Then** recibe la misma respuesta que con un folio que no existe.
2. **Given** facturas de dos clientes, **When** uno lista las suyas, **Then** ni la lista ni el total incluyen las del otro.
3. **Given** un lote, **When** se acepta, **Then** todas sus facturas pertenecen a quien lo envió.

---

### User Story 3 - Dar y quitar claves (Priority: P2)

Quien opera el sistema crea una clave para un cliente y la revoca cuando ya no debe usarse.

**Independent Test**: crear una clave, usarla, revocarla y volver a usarla.

**Acceptance Scenarios**:

1. **Given** un cliente nuevo, **When** se crea su clave, **Then** se muestra una sola vez y ya funciona.
2. **Given** una clave revocada, **When** se usa, **Then** se rechaza desde la siguiente petición.
3. **Given** un cliente con una clave en uso, **When** se crea otra, **Then** sirven las dos hasta revocar la anterior. Así cambia de clave sin dejar de operar.

### Edge Cases

- Se revoca la clave con facturas en espera: se validan de todos modos, y se consultan con otra clave del mismo cliente.
- Hay facturas de antes de esta etapa: se conservan a nombre de un cliente llamado `anterior`, que no tiene clave hasta que se le cree una.
- La petición tiene otro error además de la clave, como un archivo de más de 2 MB: se responde por la clave.
- La revisión de salud que usa Docker funciona sin clave y no muestra datos.

## Requirements *(mandatory)*

- **FR-001**: Toda ruta DEBE pedir una clave válida, salvo la revisión de salud. Una ruta nueva DEBE quedar protegida sin tener que acordarse.
- **FR-002**: Una clave ausente, inventada o revocada DEBE dar la misma respuesta 401, con el formato de error de la API.
- **FR-003**: Cada factura DEBE pertenecer a un solo cliente, el de la clave con la que se envió.
- **FR-004**: Consultar una factura ajena DEBE responder 404, igual que un folio que no existe.
- **FR-005**: Los listados y sus totales DEBEN incluir solo las facturas del cliente.
- **FR-006**: El sistema NO DEBE guardar las claves, sino un resumen (*hash*) con el que no se pueden recuperar.
- **FR-007**: Una clave se DEBE mostrar solo al crearla, y NO DEBE aparecer en los registros.
- **FR-008**: El sistema DEBE ofrecer una forma de crear y de revocar claves, y un cliente DEBE poder tener más de una.
- **FR-009**: El repositorio NO DEBE traer una clave ya creada, ni siquiera de ejemplo.
- **FR-010**: El mensaje de Kafka DEBE seguir llevando solo el folio.

## Success Criteria *(mandatory)*

- **SC-001**: Todas las rutas, salvo la de salud, rechazan una petición sin clave.
- **SC-002**: Con dos clientes, ninguno obtiene un dato del otro por ninguna ruta.
- **SC-003**: Una clave revocada deja de servir desde la siguiente petición.
- **SC-004**: Desde cero, con Docker, se envía la primera factura con tres comandos: levantar, crear la clave y enviar.

## Fuera de alcance

- **Publicar la API en internet.** Todavía harían falta HTTPS y un límite de peticiones por cliente, así que los puertos siguen abiertos solo en la propia computadora.
- Usuarios con contraseña, pantallas y permisos distintos dentro de un mismo cliente.
- Claves con fecha de vencimiento.

## Assumptions

- Las claves se crean y revocan con un script, como los reintentos, y no con una ruta de la API. Así no hace falta un administrador con su propio acceso.
- Una clave identifica al sistema que la usa. Si se filtra, se revoca y se crea otra.
