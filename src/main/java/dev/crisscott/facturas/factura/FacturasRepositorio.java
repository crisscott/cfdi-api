package dev.crisscott.facturas.factura;

import dev.crisscott.facturas.validacion.Hallazgo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class FacturasRepositorio {

  private final JdbcClient jdbc;
  private final JdbcTemplate lotes;

  FacturasRepositorio(JdbcClient jdbc, JdbcTemplate lotes) {
    this.jdbc = jdbc;
    this.lotes = lotes;
  }

  void guardarRecibida(UUID folio, UUID cliente, byte[] xml) {
    jdbc.sql(
            """
            insert into facturas (folio, cliente_id, estado, xml) values (?, ?, 'RECIBIDA', ?)
            """)
        .params(folio, cliente, xml)
        .update();
  }

  /** El XML de una factura que espera su validación, o vacío si no existe o ya se validó. */
  Optional<byte[]> xmlPorValidar(UUID folio) {
    return jdbc.sql("select xml from facturas where folio = ? and estado = 'RECIBIDA'")
        .param(folio)
        .query((fila, n) -> fila.getBytes("xml"))
        .optional();
  }

  /**
   * Guarda el resultado y borra el XML, solo si la factura sigue en espera.
   *
   * <p>Si dos avisos iguales llegan aquí a la vez, el segundo espera a que termine la transacción del
   * primero, encuentra otro estado y no guarda nada.
   *
   * @return {@code false} si la factura ya tenía resultado
   */
  @Transactional
  boolean guardarResultado(UUID folio, EstadoFactura estado, List<Hallazgo> hallazgos) {
    int cambiadas =
        jdbc.sql(
                """
                update facturas set estado = ?, xml = null
                where folio = ? and estado = 'RECIBIDA'
                """)
            .params(estado.name(), folio)
            .update();
    if (cambiadas == 0) {
      return false;
    }
    // JdbcClient no inserta en lote, y una factura puede traer miles de hallazgos.
    lotes.batchUpdate(
        """
        insert into hallazgos
          (folio, orden, codigo, severidad, ruta, mensaje, referencia, esperado, encontrado, detalle)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        IntStream.range(0, hallazgos.size())
            .mapToObj(orden -> fila(folio, orden, hallazgos.get(orden)))
            .toList());
    return true;
  }

  /** Conserva el XML, para poder reintentarla. No cambia una factura que ya tiene resultado. */
  void marcarError(UUID folio) {
    jdbc.sql("update facturas set estado = 'ERROR' where folio = ? and estado = 'RECIBIDA'")
        .param(folio)
        .update();
  }

  Optional<Factura> buscar(UUID cliente, UUID folio) {
    return jdbc.sql(
            "select folio, estado, recibida_en from facturas where folio = ? and cliente_id = ?")
        .params(folio, cliente)
        .query(ResumenFactura.class)
        .optional()
        .map(f -> new Factura(f.folio(), f.estado(), f.recibidaEn(), hallazgos(folio)));
  }

  /** Las del cliente, las más recientes primero. Con {@code estado} nulo, las de todos los estados. */
  PaginaFacturas listar(UUID cliente, EstadoFactura estado, int pagina, int tamano) {
    String filtro =
        " where cliente_id = :cliente" + (estado == null ? "" : " and estado = :estado");
    String nombre = estado == null ? null : estado.name();
    List<ResumenFactura> facturas =
        jdbc.sql(
                "select folio, estado, recibida_en from facturas"
                    + filtro
                    + " order by recibida_en desc, folio limit :tamano offset :salto")
            .param("cliente", cliente)
            .param("estado", nombre)
            .param("tamano", tamano)
            .param("salto", (long) pagina * tamano)
            .query(ResumenFactura.class)
            .list();
    long total =
        jdbc.sql("select count(*) from facturas" + filtro)
            .param("cliente", cliente)
            .param("estado", nombre)
            .query(Long.class)
            .single();
    return new PaginaFacturas(facturas, pagina, tamano, total);
  }

  private List<Hallazgo> hallazgos(UUID folio) {
    return jdbc.sql(
            """
            select codigo, severidad, ruta, mensaje, referencia, esperado, encontrado, detalle
            from hallazgos where folio = ? order by orden
            """)
        .param(folio)
        .query(Hallazgo.class)
        .list();
  }

  private static Object[] fila(UUID folio, int orden, Hallazgo h) {
    return new Object[] {
      folio,
      orden,
      h.codigo(),
      h.severidad().name(),
      h.ruta(),
      h.mensaje(),
      h.referencia(),
      h.esperado(),
      h.encontrado(),
      h.detalle()
    };
  }
}
