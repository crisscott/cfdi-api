# cfdi-api

API que recibe facturas CFDI 4.0, las valida con [cfdi-assistant](https://github.com/crisscott/cfdi-assistant) y guarda el resultado. Proyecto de Cristopher Scott.

Habla con Cristopher en español. Los nombres del dominio (`ValidadorFactura`, `Hallazgo`), los comentarios y los textos van en español de México.

## Comandos

- `scripts/instalar-cfdi-core.sh`: instala `cfdi-core` en el repositorio local de Maven. Hace falta una vez por versión.
- `./mvnw verify`: compila (con `-Werror`) y corre las pruebas. Necesita Docker, por Testcontainers. Es la verificación mínima antes de cada commit.
- `docker compose up --build --wait`: levanta todo.

## Diseño

- **Una sola clase conoce `cfdi-core`:** `ValidadorCfdiCore`. El resto depende de la interfaz `ValidadorFactura`. `DependenciaAisladaTest` falla si otra clase usa la librería.
- Las pruebas de la API y de Kafka usan un validador falso. El real se prueba en su adaptador y en el arranque de la aplicación.
- La versión de `cfdi-core` está fija y se sube a propósito, en su propio PR.
- Kafka entrega cada aviso al menos una vez: todo lo que lo procesa es idempotente. Ver [docs/kafka.md](docs/kafka.md).

## Documentación

- `README.md`, `docs/kafka.md` y `docs/rendimiento.md` tienen versión en inglés, con el mismo nombre y `.en.md`. Los dos idiomas se cambian en el mismo PR.
- Las specs, la constitución y el contrato de la API van solo en español.

## Privacidad

- Solo facturas ficticias en pruebas y ejemplos. Ningún RFC, nombre, CFDI ni certificado real.
- Los registros no muestran RFC, nombres ni montos. Un `Hallazgo` puede contenerlos: no se registra.
- El mensaje de Kafka lleva solo el folio, nunca el XML.
- Toda ruta pide una clave, salvo la salud y las métricas, que están en el puerto 8081. Ese puerto no se abre en `compose.yaml`.
- Las métricas no llevan folios, clientes ni datos de la factura.
- Toda consulta de facturas de la API filtra por cliente.
- Las claves no se registran ni se guardan: en la base queda solo su hash. Ninguna va en el repo.
- Los puertos de `compose.yaml` se abren solo en `127.0.0.1`: faltan HTTPS y un límite de peticiones.

## Dependencias

- Pregunta antes de agregar una que no esté en la tabla de tecnologías del README.
- Solo versiones estables con 7 días o más de publicadas.
- Si Spring Boot administra la versión, no se fija otra en `pom.xml`.

## Flujo de trabajo

- El proyecto usa [GitHub Spec Kit](https://github.com/github/spec-kit) v1.4.7. La [constitución](.specify/memory/constitution.md) manda sobre este archivo.
- Cada etapa del README tiene su carpeta `specs/NNN-<tema>/` con `spec.md`, `plan.md` y `tasks.md`, en el orden `/speckit-specify` → `/speckit-plan` → `/speckit-tasks` → `/speckit-analyze` → `/speckit-implement`. Las correcciones pequeñas no necesitan spec.
- Cada etapa entra por su propio PR. Nunca hagas commit ni push directo a `main`.
- Commits con Conventional Commits, en español.
- Los commits no llevan `Co-Authored-By` de agentes, y los PR no llevan líneas como "Generated with".
