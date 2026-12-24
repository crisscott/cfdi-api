package dev.crisscott.facturas.factura;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Los avisos que faltan publicar en Kafka (patrón <i>transactional outbox</i>).
 *
 * <p>Todos los métodos se llaman dentro de una transacción.
 */
@Repository
public class AvisosPendientes {

  private final JdbcClient jdbc;

  AvisosPendientes(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  void agregar(UUID folio) {
    jdbc.sql("insert into avisos_pendientes (folio) values (?)").param(folio).update();
  }

  /**
   * Toma los avisos más antiguos y los aparta hasta que termine la transacción. Si hay otra
   * aplicación publicando, {@code skip locked} hace que cada una tome avisos distintos.
   */
  public List<UUID> tomar(int maximo) {
    return jdbc.sql(
            """
            select folio from avisos_pendientes
            order by creado_en limit ? for update skip locked
            """)
        .param(maximo)
        .query(UUID.class)
        .list();
  }

  public void borrar(List<UUID> folios) {
    jdbc.sql("delete from avisos_pendientes where folio in (:folios)")
        .param("folios", folios)
        .update();
  }
}
