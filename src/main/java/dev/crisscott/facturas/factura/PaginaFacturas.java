package dev.crisscott.facturas.factura;

import java.util.List;

/**
 * Una página de un listado.
 *
 * @param pagina número de página, desde 0
 * @param total facturas que cumplen el filtro en todas las páginas
 */
public record PaginaFacturas(List<ResumenFactura> facturas, int pagina, int tamano, long total) {}
