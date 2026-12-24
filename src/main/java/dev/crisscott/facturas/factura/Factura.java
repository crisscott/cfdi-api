package dev.crisscott.facturas.factura;

import dev.crisscott.facturas.validacion.Hallazgo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Una factura y, si ya se validó, sus hallazgos. */
public record Factura(
    UUID folio, EstadoFactura estado, OffsetDateTime recibidaEn, List<Hallazgo> hallazgos) {}
