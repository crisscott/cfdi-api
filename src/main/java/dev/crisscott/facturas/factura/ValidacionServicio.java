package dev.crisscott.facturas.factura;

import dev.crisscott.facturas.validacion.ResultadoValidacion;
import dev.crisscott.facturas.validacion.ValidadorFactura;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ValidacionServicio {

  private static final Logger LOG = LoggerFactory.getLogger(ValidacionServicio.class);

  private final ValidadorFactura validador;
  private final FacturasRepositorio repositorio;
  private final Metricas metricas;

  ValidacionServicio(
      ValidadorFactura validador, FacturasRepositorio repositorio, Metricas metricas) {
    this.validador = validador;
    this.repositorio = repositorio;
    this.metricas = metricas;
  }

  /** Valida una factura en espera. Es idempotente: llamarlo otra vez con el mismo folio no cambia nada. */
  public void validar(UUID folio) {
    Optional<byte[]> xml = repositorio.xmlPorValidar(folio);
    if (xml.isEmpty()) {
      LOG.info("Aviso ignorado: la factura {} no está en espera", folio);
      return;
    }
    // Fuera de la transacción, para no ocupar una conexión mientras se valida.
    ResultadoValidacion resultado = metricas.medir(() -> validador.validar(xml.get()));
    EstadoFactura estado = resultado.esValida() ? EstadoFactura.VALIDA : EstadoFactura.INVALIDA;
    repositorio
        .guardarResultado(folio, estado, resultado.hallazgos())
        .ifPresentOrElse(
            espera -> metricas.conResultado(estado, espera),
            () -> LOG.info("Resultado descartado: otro aviso ya validó la factura {}", folio));
  }

  /** Aparta una factura que no se pudo procesar. */
  public void marcarError(UUID folio) {
    repositorio.marcarError(folio);
  }
}
