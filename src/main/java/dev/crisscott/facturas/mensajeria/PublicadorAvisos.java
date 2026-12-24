package dev.crisscott.facturas.mensajeria;

import dev.crisscott.facturas.factura.AvisosPendientes;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** El productor: pasa los avisos pendientes de la base a Kafka. */
@Component
class PublicadorAvisos {

  private static final Logger LOG = LoggerFactory.getLogger(PublicadorAvisos.class);
  private static final int LOTE = 100;

  private final AvisosPendientes avisos;
  private final KafkaTemplate<String, String> kafka;
  private final TransactionTemplate transaccion;

  PublicadorAvisos(
      AvisosPendientes avisos,
      KafkaTemplate<String, String> kafka,
      TransactionTemplate transaccion) {
    this.avisos = avisos;
    this.kafka = kafka;
    this.transaccion = transaccion;
  }

  @Scheduled(fixedDelayString = "${avisos.intervalo}")
  void publicarPendientes() {
    try {
      while (publicarLote() == LOTE) {
        // Un lote lleno indica que puede haber más.
      }
    } catch (RuntimeException e) {
      LOG.warn(
          "No se pudieron publicar los avisos; siguen pendientes: {}",
          NestedExceptionUtils.getMostSpecificCause(e).toString());
    }
  }

  /**
   * Publica un lote y lo borra de los pendientes cuando Kafka confirma todos.
   *
   * <p>Si algo falla, la transacción se deshace y el lote se publica completo otra vez. Un aviso
   * puede salir repetido, pero nunca se pierde.
   */
  private int publicarLote() {
    return transaccion.execute(
        estado -> {
          List<UUID> folios = avisos.tomar(LOTE);
          if (!folios.isEmpty()) {
            CompletableFuture.allOf(
                    folios.stream().map(this::publicar).toArray(CompletableFuture[]::new))
                .join();
            avisos.borrar(folios);
          }
          return folios.size();
        });
  }

  /** El folio es la clave, que decide la partición, y también el contenido. */
  private CompletableFuture<?> publicar(UUID folio) {
    return kafka.send(KafkaConfig.TEMA, folio.toString(), folio.toString());
  }
}
