package dev.crisscott.facturas.factura;

public enum EstadoFactura {
  /** Guardada y en espera de validarse. */
  RECIBIDA,
  VALIDA,
  INVALIDA,
  /** No se pudo procesar. No dice nada sobre si la factura es válida. */
  ERROR
}
