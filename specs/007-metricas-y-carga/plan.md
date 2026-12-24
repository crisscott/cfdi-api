# Implementation Plan: Métricas y prueba de carga

**Branch**: `claude/project-thread-g65jth` | **Date**: 2026-12-24 | **Spec**: [spec.md](spec.md)

## Summary

Micrometer mide, Prometheus lee cada 5 segundos y Grafana lo muestra. La prueba de carga es un script con `curl`.

## Technical Context

Java 25, Spring Boot 4.2.0. Dependencias nuevas, aprobadas por el mantenedor: `micrometer-registry-prometheus`, con la versión que administra Spring Boot, y las imágenes `prom/prometheus:v3.17.0` y `grafana/grafana:13.3.3`.

## Decisiones

- **Otro puerto para la salud y las métricas:** el 8081 no se abre en la computadora, solo dentro de la red de Docker. Así las métricas no necesitan una clave ni quedan junto a la API.
- **En espera y en error se cuentan en la base:** un contador en memoria se perdería al reiniciar. Un índice parcial evita recorrer las facturas que ya tienen resultado.
- **La espera se mide en PostgreSQL:** la hora de recibida la pone su reloj, y restarle el de otra máquina daría errores.
- **Las recibidas se cuentan al confirmar la transacción:** un lote rechazado no suma.
- **Totales desde el arranque:** el tablero no usa `increase()` para ellos, porque Prometheus estima ese valor y no coincidiría con lo enviado (SC-001).
- **El tablero en un perfil de Compose:** quien solo quiere probar la API no descarga Grafana.
- **`curl` y no k6 ni Gatling:** basta para enviar en paralelo y medir cada respuesta, y no agrega otra herramienta.

## Constitution Check

| Principio | Cumple | Cómo |
|---|---|---|
| I. Validador aislado | Sí | Se mide la interfaz, no la librería |
| II. Sin pérdidas ni repetidos | Sí | Un aviso repetido no cuenta dos veces |
| III. Privacidad | Sí | Sin folios ni clientes. Ver la enmienda |
| IV. Piezas reales | Sí | Las métricas se leen por HTTP, con PostgreSQL y Kafka reales |
| V. Un comando | Sí | El CI levanta también el tablero |

**Enmienda 1.2.0 a la constitución:** el principio III exceptúa las métricas de pedir clave, a cambio de que su puerto no se abra fuera de Docker y de que no lleven datos de nadie.

## Project Structure

```text
src/main/java/dev/crisscott/facturas/factura/Metricas.java
src/main/resources/db/migration/V5__facturas_sin_resultado.sql
metricas/                    Prometheus y el tablero de Grafana
scripts/prueba-de-carga.sh
docs/rendimiento.md          los resultados
```

## Complexity Tracking

Sin violaciones.
