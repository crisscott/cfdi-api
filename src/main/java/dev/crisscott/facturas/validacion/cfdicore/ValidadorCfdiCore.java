package dev.crisscott.facturas.validacion.cfdicore;

import dev.crisscott.cfdi.CfdiValidator;
import dev.crisscott.cfdi.report.Finding;
import dev.crisscott.cfdi.report.Language;
import dev.crisscott.cfdi.report.Messages;
import dev.crisscott.cfdi.report.Severity;
import dev.crisscott.facturas.validacion.Hallazgo;
import dev.crisscott.facturas.validacion.ResultadoValidacion;
import dev.crisscott.facturas.validacion.Severidad;
import dev.crisscott.facturas.validacion.ValidadorFactura;
import org.springframework.stereotype.Component;

/**
 * Valida con {@code cfdi-core}, del Asistente CFDI, y traduce su reporte.
 *
 * <p>Es la única clase que conoce esa librería; {@code DependenciaAisladaTest} lo comprueba.
 */
@Component
class ValidadorCfdiCore implements ValidadorFactura {

  /** Inmutable y seguro entre hilos: basta uno para toda la aplicación. */
  private final CfdiValidator validator = new CfdiValidator();

  @Override
  public ResultadoValidacion validar(byte[] xml) {
    return new ResultadoValidacion(
        validator.validate(xml).findings().stream().map(ValidadorCfdiCore::traducir).toList());
  }

  private static Hallazgo traducir(Finding finding) {
    return new Hallazgo(
        finding.code().code(),
        traducir(finding.severity()),
        finding.path(),
        Messages.message(finding, Language.ES),
        Messages.reference(finding.code(), Language.ES),
        finding.expected(),
        finding.found(),
        finding.detail());
  }

  private static Severidad traducir(Severity severity) {
    return switch (severity) {
      case ERROR -> Severidad.ERROR;
      case WARNING -> Severidad.AVISO;
    };
  }
}
