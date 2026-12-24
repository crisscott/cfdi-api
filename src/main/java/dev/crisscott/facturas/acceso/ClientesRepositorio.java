package dev.crisscott.facturas.acceso;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Las claves se crean y se revocan con {@code scripts/claves.sh}. */
@Repository
class ClientesRepositorio {

  private final JdbcClient jdbc;

  ClientesRepositorio(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** El dueño de la clave, o vacío si no existe o está revocada. */
  Optional<Cliente> buscarPorClave(String clave) {
    return jdbc.sql(
            """
            select c.id, c.nombre from claves k join clientes c on c.id = k.cliente_id
            where k.hash = ? and k.revocada_en is null
            """)
        .param(sha256(clave))
        .query(Cliente.class)
        .optional();
  }

  /** Basta un hash rápido porque las claves son largas y al azar: no se pueden adivinar. */
  private static byte[] sha256(String clave) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
