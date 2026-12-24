package dev.crisscott.facturas.validacion;

import java.util.List;

/** Los problemas encontrados en una factura, en el orden en que los produjo el validador. */
public record ResultadoValidacion(List<Hallazgo> hallazgos) {

  public ResultadoValidacion {
    hallazgos = List.copyOf(hallazgos);
  }

  /** Una factura es válida si no tiene errores. Los avisos no la invalidan. */
  public boolean esValida() {
    return hallazgos.stream().noneMatch(h -> h.severidad() == Severidad.ERROR);
  }
}
