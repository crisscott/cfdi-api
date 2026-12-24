package dev.crisscott.facturas.mensajeria;

import dev.crisscott.facturas.factura.ValidacionServicio;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El consumidor: valida la factura de cada aviso.
 *
 * <p>Kafka da el aviso por leído después de que este método termina. Si la aplicación se cae antes,
 * el aviso llega de nuevo, y por eso la validación es idempotente.
 */
@Component
class LectorAvisos {

  private final ValidacionServicio validacion;

  LectorAvisos(ValidacionServicio validacion) {
    this.validacion = validacion;
  }

  @KafkaListener(id = "lector-avisos", idIsGroup = false, topics = KafkaConfig.TEMA)
  void leer(String folio) {
    validacion.validar(UUID.fromString(folio));
  }
}
