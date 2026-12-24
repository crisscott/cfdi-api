package dev.crisscott.facturas.factura;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.io.InputStreamSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FacturasServicio {

  private final FacturasRepositorio repositorio;
  private final AvisosPendientes avisos;

  FacturasServicio(FacturasRepositorio repositorio, AvisosPendientes avisos) {
    this.repositorio = repositorio;
    this.avisos = avisos;
  }

  /**
   * Guarda la factura para validarla después y devuelve su folio. Cada envío es una factura nueva.
   *
   * <p>La factura y su aviso se guardan juntos o no se guarda ninguno. No se publica aquí en Kafka
   * porque no participa en esta transacción: lo hace después {@code PublicadorAvisos}.
   */
  @Transactional
  public UUID recibir(byte[] xml) {
    UUID folio = UUID.randomUUID();
    repositorio.guardarRecibida(folio, xml);
    avisos.agregar(folio);
    return folio;
  }

  /**
   * Guarda todas las facturas de un lote, o ninguna.
   *
   * @return un folio por factura, en el mismo orden
   */
  @Transactional(rollbackFor = IOException.class)
  public List<UUID> recibirLote(List<? extends InputStreamSource> facturas) throws IOException {
    List<UUID> folios = new ArrayList<>();
    for (InputStreamSource factura : facturas) {
      // Una a la vez, para no tener el lote completo en memoria.
      try (InputStream xml = factura.getInputStream()) {
        folios.add(recibir(xml.readAllBytes()));
      }
    }
    return folios;
  }

  public Optional<Factura> buscar(UUID folio) {
    return repositorio.buscar(folio);
  }

  /** Las más recientes primero. Con {@code estado} nulo, las de todos los estados. */
  public PaginaFacturas listar(EstadoFactura estado, int pagina, int tamano) {
    return repositorio.listar(estado, pagina, tamano);
  }
}
