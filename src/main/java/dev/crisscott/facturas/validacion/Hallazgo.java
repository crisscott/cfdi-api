package dev.crisscott.facturas.validacion;

/**
 * Un problema encontrado en una factura.
 *
 * <p>Puede contener datos de la factura (RFC, montos), así que no se escribe en los registros.
 *
 * @param codigo identificador estable de la regla, por ejemplo {@code IMP-002}
 * @param ruta XPath del nodo afectado, o {@code null} si aplica a todo el documento
 * @param mensaje explicación para una persona
 * @param referencia de dónde sale la regla
 * @param esperado valor que pedía la regla, o {@code null}
 * @param encontrado valor que trae la factura, o {@code null}
 * @param detalle detalle técnico, o {@code null}
 */
public record Hallazgo(
    String codigo,
    Severidad severidad,
    String ruta,
    String mensaje,
    String referencia,
    String esperado,
    String encontrado,
    String detalle) {}
