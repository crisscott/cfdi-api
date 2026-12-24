package dev.crisscott.facturas.factura;

import dev.crisscott.facturas.validacion.Hallazgo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Una factura recibida y el resultado de validarla. El XML no se conserva. */
public record Factura(
    UUID folio, EstadoFactura estado, OffsetDateTime recibidaEn, List<Hallazgo> hallazgos) {}
