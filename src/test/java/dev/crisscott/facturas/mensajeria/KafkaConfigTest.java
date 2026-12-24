package dev.crisscott.facturas.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.transaction.CannotCreateTransactionException;

class KafkaConfigTest {

  @Test
  void reconoceCuandoLaBaseNoResponde() {
    assertThat(laBaseNoResponde(new DataAccessResourceFailureException("sin conexión"))).isTrue();
    assertThat(laBaseNoResponde(new CannotCreateTransactionException("sin conexión"))).isTrue();
    assertThat(laBaseNoResponde(new QueryTimeoutException("tardó"))).isTrue();
  }

  @Test
  void lasDemasFallasSonDeLaFactura() {
    assertThat(laBaseNoResponde(new IllegalStateException("validador"))).isFalse();
    assertThat(
            laBaseNoResponde(
                new DataIntegrityViolationException("restricción", new SQLException("x", "23502"))))
        .isFalse();
  }

  @Test
  void laCausaNoCopiaElMensajeDelValidador() {
    var falla =
        new ListenerExecutionFailedException("falló", new IllegalStateException("RFC-SECRETO"));

    assertThat(KafkaConfig.causa(falla))
        .contains("IllegalStateException", "KafkaConfigTest")
        .doesNotContain("RFC-SECRETO");
  }

  /** Spring Kafka envuelve la excepción original. */
  private static boolean laBaseNoResponde(Exception causa) {
    return KafkaConfig.laBaseNoResponde(new ListenerExecutionFailedException("falló", causa));
  }
}
