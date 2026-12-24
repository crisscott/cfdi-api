# Cuánto aguanta

*[Read this in English](rendimiento.en.md)*

Números medidos con [`scripts/prueba-de-carga.sh`](../scripts/prueba-de-carga.sh), que envía muchas veces la factura válida de ejemplo y espera a que todas tengan resultado.

## Con Kafka y sin Kafka

La etapa 2 del proyecto validaba cada factura antes de responder, sin Kafka. Esa versión recibió la misma carga, 5,000 facturas:

| | Con Kafka | Sin Kafka |
| --- | --- | --- |
| Respuesta con 20 envíos a la vez, p50 y p95 | 9 y 25 ms | 16 y 37 ms |
| Respuesta con 100 envíos a la vez, p50 y p95 | 39 y 122 ms | 50 y 309 ms |
| Tiempo hasta tener los 5,000 resultados, con 20 a la vez | 6.9 s | 4.5 s |
| Facturas validadas por segundo | 723 | 1,104 |

El p50 es lo que tarda la mitad de los envíos, y el p95, lo que tardan 95 de cada 100.

**Kafka no hace más rápida la validación: la hace más lenta.** Cada factura da más vueltas y pasa dos veces por la base de datos. Lo que mejora es la respuesta a quien envía, sobre todo cuando llegan muchas a la vez.

Con esta factura la diferencia es pequeña, porque validarla toma unos 3 ms. Si solo hubiera que validar facturas así, la versión sin Kafka sería mejor por ser más simple. Kafka se justifica por lo demás:

- Una factura recibida no se pierde si la aplicación se cae antes de validarla.
- Un pico de facturas se acumula y se procesa después, en vez de saturar la API.
- Si validar tardara más, quien envía no lo notaría.

## Cómo se midió

- **Cuándo:** el 24 de diciembre de 2026.
- **Dónde:** una máquina virtual con 4 núcleos y 15 GB de memoria. En ella corría todo: la API, PostgreSQL, Kafka y el programa que envía.
- **Cómo:** con 20 envíos a la vez, la tabla muestra la tercera corrida seguida de 5,000 facturas. Java es más lento al arrancar: la primera dio 470 facturas validadas por segundo. Con 100 a la vez se corrió una sola vez.

## Qué no dicen estos números

- No son una garantía. En otra computadora serán distintos.
- Todas las facturas son iguales y pequeñas. Una con miles de conceptos tarda más.
- La versión sin Kafka tampoco tenía control de acceso ni métricas, que también cuestan algo.
- No se midió con varias copias de la aplicación. Hoy se validan hasta tres facturas a la vez, una por partición.

## Repetirlo

```sh
docker compose up --build --wait
scripts/prueba-de-carga.sh 5000       # 20 envíos a la vez
scripts/prueba-de-carga.sh 5000 100   # 100 envíos a la vez
```
