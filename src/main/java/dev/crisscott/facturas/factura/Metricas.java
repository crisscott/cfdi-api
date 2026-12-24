package dev.crisscott.facturas.factura;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Lo que se mide de las facturas. Ninguna métrica dice de quién son ni cuál es su folio. */
@Component
class Metricas {

  private final MeterRegistry registro;
  private final Counter recibidas;
  private final Timer validacion;

  Metricas(MeterRegistry registro, FacturasRepositorio repositorio) {
    this.registro = registro;
    this.recibidas =
        Counter.builder("facturas.recibidas").description("Facturas aceptadas").register(registro);
    this.validacion =
        Timer.builder("facturas.validacion")
            .description("Cuánto tarda el validador con una factura")
            .register(registro);
    // Las dos se leen de la base, así que cuentan bien aunque la aplicación se reinicie.
    sinResultado("facturas.en.espera", "Facturas sin validar", EstadoFactura.RECIBIDA, repositorio);
    sinResultado(
        "facturas.en.error", "Facturas que no se pudieron procesar", EstadoFactura.ERROR, repositorio);
    // Se crean desde el principio para que el tablero muestre cero y no un hueco.
    espera(EstadoFactura.VALIDA);
    espera(EstadoFactura.INVALIDA);
  }

  /** La cuenta cuando termina la transacción: un lote que se rechaza no suma. */
  void recibida() {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            recibidas.increment();
          }
        });
  }

  <T> T medir(Supplier<T> validar) {
    return validacion.record(validar);
  }

  void conResultado(EstadoFactura estado, Duration espera) {
    espera(estado).record(espera);
  }

  private Timer espera(EstadoFactura estado) {
    return Timer.builder("facturas.espera")
        .description("Tiempo desde que se recibe una factura hasta que tiene resultado")
        .tag("estado", estado.name())
        .register(registro);
  }

  private void sinResultado(
      String nombre, String descripcion, EstadoFactura estado, FacturasRepositorio repositorio) {
    Gauge.builder(nombre, repositorio, r -> r.contarSinResultado(estado))
        .description(descripcion)
        .register(registro);
  }
}
