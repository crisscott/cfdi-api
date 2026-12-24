package dev.crisscott.facturas.mensajeria;

import dev.crisscott.facturas.factura.ValidacionServicio;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerAwareRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer.HeaderNames.HeadersToAdd;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ProducerListener;
import org.springframework.transaction.TransactionException;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
class KafkaConfig {

  private static final Logger LOG = LoggerFactory.getLogger(KafkaConfig.class);

  static final String TEMA = "facturas-recibidas";

  /** La cola de errores (<i>dead letter topic</i>). */
  static final String TEMA_ERRORES = TEMA + "-dlt";

  private static final int REINTENTOS = 3;

  /** Tres particiones: hasta tres facturas validándose a la vez. */
  private static final int PARTICIONES = 3;

  @Bean
  NewTopic temaFacturasRecibidas() {
    return TopicBuilder.name(TEMA).partitions(PARTICIONES).replicas(1).build();
  }

  @Bean
  NewTopic temaErrores() {
    // DeadLetterPublishingRecoverer usa la misma partición del aviso original.
    return TopicBuilder.name(TEMA_ERRORES).partitions(PARTICIONES).replicas(1).build();
  }

  /**
   * Qué hacer cuando falla un aviso: reintentar y, si no se resuelve, apartarlo.
   *
   * <p>El aviso se da por leído solo si se pudo apartar. Si no, todo empieza de nuevo.
   */
  @Bean
  DefaultErrorHandler manejoDeFallas(
      KafkaTemplate<String, String> kafka,
      ValidacionServicio validacion,
      @Value("${avisos.espera-reintento}") Duration espera) {
    var colaDeErrores =
        new DeadLetterPublishingRecoverer(
            kafka, (aviso, falla) -> new TopicPartition(TEMA_ERRORES, aviso.partition()));
    // El mensaje y la traza de una excepción podrían traer datos de la factura.
    colaDeErrores.excludeHeader(HeadersToAdd.EX_MSG, HeadersToAdd.EX_STACKTRACE);

    ConsumerAwareRecordRecoverer apartar =
        (aviso, consumidor, falla) -> {
          colaDeErrores.accept(aviso, consumidor, falla);
          folio(aviso).ifPresent(validacion::marcarError);
          LOG.error("Aviso apartado en {}: {}", TEMA_ERRORES, causa(falla));
        };

    var manejo =
        new DefaultErrorHandler(apartar, new FixedBackOff(espera.toMillis(), REINTENTOS));
    var sinLimite = new FixedBackOff(espera.toMillis(), FixedBackOff.UNLIMITED_ATTEMPTS);
    // Devolver null deja el límite normal.
    manejo.setBackOffFunction((aviso, falla) -> laBaseNoResponde(falla) ? sinLimite : null);
    // Spring Kafka solo registra la falla al rendirse.
    manejo.setRetryListeners(
        (aviso, falla, intento) ->
            LOG.warn(
                "Falló la factura {} en el intento {}: {}", aviso.key(), intento, causa(falla)));
    return manejo;
  }

  /** Si falla la base y no la factura, no hay que apartar nada: hay que esperar. */
  static boolean laBaseNoResponde(Throwable falla) {
    for (Throwable t = falla; t != null; t = t.getCause()) {
      if (t instanceof DataAccessResourceFailureException
          || t instanceof TransientDataAccessException
          || t instanceof RecoverableDataAccessException
          || t instanceof TransactionException) {
        return true;
      }
    }
    return false;
  }

  /** Vacío si el aviso no trae un folio: se aparta, pero no hay factura que marcar. */
  private static Optional<UUID> folio(ConsumerRecord<?, ?> aviso) {
    try {
      return Optional.of(UUID.fromString(String.valueOf(aviso.value())));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  /**
   * Qué falló y en qué línea. Sin el mensaje, que podría traer datos de la factura; el de PostgreSQL
   * sí se incluye, porque {@code logServerErrorDetail=false} ya se los quita.
   */
  static String causa(Exception falla) {
    Throwable causa = NestedExceptionUtils.getMostSpecificCause(falla);
    if (causa instanceof SQLException) {
      return causa.toString();
    }
    StackTraceElement[] traza = causa.getStackTrace();
    return causa.getClass().getName() + (traza.length == 0 ? "" : " en " + traza[0]);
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
