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
  private final Metricas metricas;

  FacturasServicio(
      FacturasRepositorio repositorio, AvisosPendientes avisos, Metricas metricas) {
    this.repositorio = repositorio;
    this.avisos = avisos;
    this.metricas = metricas;
  }

  /**
   * Guarda la factura para validarla después y devuelve su folio. Cada envío es una factura nueva.
   *
   * <p>La factura y su aviso se guardan juntos o no se guarda ninguno. No se publica aquí en Kafka
   * porque no participa en esta transacción: lo hace después {@code PublicadorAvisos}.
   */
  @Transactional
  public UUID recibir(UUID cliente, byte[] xml) {
    UUID folio = UUID.randomUUID();
    repositorio.guardarRecibida(folio, cliente, xml);
    avisos.agregar(folio);
    metricas.recibida();
    return folio;
  }

  /**
   * Guarda todas las facturas de un lote, o ninguna.
   *
   * @return un folio por factura, en el mismo orden
   */
  @Transactional(rollbackFor = IOException.class)
  public List<UUID> recibirLote(UUID cliente, List<? extends InputStreamSource> facturas)
      throws IOException {
    List<UUID> folios = new ArrayList<>();
    for (InputStreamSource factura : facturas) {
      // Una a la vez, para no tener el lote completo en memoria.
      try (InputStream xml = factura.getInputStream()) {
        folios.add(recibir(cliente, xml.readAllBytes()));
      }
    }
    return folios;
  }

  /** Vacío si el folio no existe o es de otro cliente. */
  public Optional<Factura> buscar(UUID cliente, UUID folio) {
    return repositorio.buscar(cliente, folio);
  }

  /** Las del cliente, las más recientes primero. Con {@code estado} nulo, las de todos los estados. */
  public PaginaFacturas listar(UUID cliente, EstadoFactura estado, int pagina, int tamano) {
    return repositorio.listar(cliente, estado, pagina, tamano);
  }
}
