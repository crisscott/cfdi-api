package dev.crisscott.facturas.factura;

import dev.crisscott.facturas.validacion.ResultadoValidacion;
import dev.crisscott.facturas.validacion.ValidadorFactura;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class FacturasServicio {

  private final ValidadorFactura validador;
  private final FacturasRepositorio repositorio;

  FacturasServicio(ValidadorFactura validador, FacturasRepositorio repositorio) {
    this.validador = validador;
    this.repositorio = repositorio;
  }

  /** Valida la factura, guarda el resultado y devuelve su folio. Cada envío es una factura nueva. */
  public UUID recibir(byte[] xml) {
    // Fuera de la transacción, para no ocupar una conexión mientras se valida.
    ResultadoValidacion resultado = validador.validar(xml);
    UUID folio = UUID.randomUUID();
    repositorio.guardar(
        folio,
        resultado.esValida() ? EstadoFactura.VALIDA : EstadoFactura.INVALIDA,
        resultado.hallazgos());
    return folio;
  }

  public Optional<Factura> buscar(UUID folio) {
    return repositorio.buscar(folio);
  }

  /** Las más recientes primero. Con {@code estado} nulo, las de todos los estados. */
  public PaginaFacturas listar(EstadoFactura estado, int pagina, int tamano) {
    return repositorio.listar(estado, pagina, tamano);
  }
}
