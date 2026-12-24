# Constitución de cfdi-api

## Core Principles

### I. El validador queda aislado

- La API DEBE depender de su propia interfaz, `ValidadorFactura`, y de su propio resultado.
- Una sola clase, el adaptador, conoce `cfdi-core`. Una prueba DEBE fallar si otra clase lo usa.
- La API NO DEBE cambiar el veredicto ni los hallazgos: son los mismos que da el Asistente CFDI.
- La versión de `cfdi-core` está fija y se sube a propósito, en su propio PR.

Razón: así un cambio en el validador no rompe la API, la base de datos ni la mensajería.

### II. Ninguna factura se pierde ni se procesa dos veces

- Aceptar una factura y registrar su aviso pendiente DEBE ocurrir en la misma transacción.
- Procesar un aviso repetido NO DEBE cambiar un resultado ya guardado.
- Un aviso que falla siempre DEBE quedar apartado para revisarlo, sin detener a los demás.

Razón: es lo que justifica usar mensajería. Aplica desde la etapa que la introduce.

### III. Privacidad por defecto

- Ningún RFC, nombre, CFDI ni certificado real DEBE aparecer en el repo: solo datos ficticios.
- El mensaje de Kafka lleva solo el folio, NUNCA el XML ni datos del contribuyente.
- El XML se borra de la base al terminar la validación.
- Los registros NO DEBEN mostrar RFC, nombres ni montos.
- Toda ruta DEBE pedir la clave de un cliente, y un cliente NO DEBE obtener datos de otro. Solo se
  exceptúan la salud y las métricas, en un puerto aparte que no se abre fuera de Docker.
- Las métricas NO DEBEN llevar folios, clientes ni datos de la factura.
- De las claves se guarda solo su hash. NUNCA aparecen en los registros ni en el repo.
- Mientras no haya HTTPS ni límite de peticiones, los puertos se abren solo en `127.0.0.1`.
- NO DEBE usarse código, nombres internos ni datos de empleadores actuales o anteriores del autor.

Razón: los CFDI contienen datos fiscales sensibles.

### IV. Probado con piezas reales

- Lo que toca PostgreSQL o Kafka se prueba con contenedores reales, no con sustitutos en memoria.
- Las pruebas de la API y de Kafka usan un validador falso; el real se prueba en su adaptador y en
  el arranque de la aplicación.
- `./mvnw verify` (con `-Werror`) DEBE pasar antes de cada commit y el CI DEBE estar en verde antes
  de fusionar.

Razón: los errores de mensajería y transacciones no aparecen con sustitutos.

### V. Se levanta con un comando

- `docker compose up` DEBE levantar todo en una computadora que solo tenga Docker, y el CI lo
  comprueba.
- Cada etapa deja algo que funciona. No se agrega una pieza antes de la etapa que la usa.

Razón: un proyecto que nadie puede correr no se puede evaluar.

## Restricciones técnicas

- Java 25, Spring Boot 4.2, PostgreSQL, Kafka y Maven con wrapper (`./mvnw`).
- Las tecnologías acordadas están en el README. Agregar otra requiere aprobación del mantenedor.
- Solo versiones estables con 7 días o más de publicadas. Si Spring Boot administra una versión, no
  se fija otra.
- Licencia MIT.

## Flujo de desarrollo

- `main` es estable. Todo cambio entra por PR; NUNCA se hace commit ni push directo a `main`.
- Cada etapa sigue GitHub Spec Kit en `specs/NNN-<tema>/`, en el orden specify → clarify (opcional)
  → plan → tasks → analyze → implement. Las correcciones pequeñas van directo en su rama y PR.
- Commits con Conventional Commits, en español.
- Los commits NO llevan `Co-Authored-By` de agentes y los PR NO llevan líneas como "Generated with".
- Los nombres del dominio, los comentarios y los textos van en español de México.

## Governance

- Esta constitución manda sobre cualquier otra guía del proyecto, incluido `AGENTS.md`.
- Las enmiendas se proponen por PR, explican el motivo y las aprueba el mantenedor.
- Versionado semántico: MAJOR al quitar o redefinir un principio, MINOR al agregar o ampliar uno,
  PATCH para aclaraciones.
- Cada `plan.md` pasa el "Constitution Check" antes de implementar. Una excepción se justifica por
  escrito en el plan.

**Version**: 1.2.0 | **Ratified**: 2026-12-23 | **Last Amended**: 2026-12-24
