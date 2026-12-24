package dev.crisscott.facturas.mensajeria;

import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ProducerListener;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
class KafkaConfig {

  private static final Logger LOG = LoggerFactory.getLogger(KafkaConfig.class);

  static final String TEMA = "facturas-recibidas";

  /** Tres particiones: hasta tres facturas validándose a la vez. */
  private static final int PARTICIONES = 3;

  @Bean
  NewTopic temaFacturasRecibidas() {
    return TopicBuilder.name(TEMA).partitions(PARTICIONES).replicas(1).build();
  }

  /**
   * Reintenta sin límite. El comportamiento normal de Spring Kafka es rendirse tras 10 intentos y
   * saltarse el aviso, y la factura se quedaría esperando para siempre.
   */
  @Bean
  DefaultErrorHandler reintentos(@Value("${avisos.espera-reintento}") Duration espera) {
    var reintentos =
        new DefaultErrorHandler(
            new FixedBackOff(espera.toMillis(), FixedBackOff.UNLIMITED_ATTEMPTS));
    // Spring Kafka solo registra la falla al rendirse, y aquí nunca se rinde.
    reintentos.setRetryListeners(
        (aviso, falla, intento) ->
            LOG.warn(
                "Falló la factura {} en el intento {}; se reintenta: {}",
                aviso.key(),
                intento,
                NestedExceptionUtils.getMostSpecificCause(falla).toString()));
    return reintentos;
  }

  /**
   * Apaga el registro de Spring Kafka, que escribe un error completo por cada aviso no enviado. De
   * eso ya informa {@link PublicadorAvisos}, una vez por lote.
   */
  @Bean
  ProducerListener<Object, Object> sinRegistroPorAviso() {
    return new ProducerListener<>() {};
  }
}
