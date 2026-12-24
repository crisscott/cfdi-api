package dev.crisscott.facturas.factura;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Una factura en un listado, sin sus hallazgos. */
public record ResumenFactura(UUID folio, EstadoFactura estado, OffsetDateTime recibidaEn) {}
