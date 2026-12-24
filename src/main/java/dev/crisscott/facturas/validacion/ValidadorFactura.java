package dev.crisscott.facturas.validacion;

/**
 * Lo que la API necesita de un validador de facturas.
 *
 * <p>El resto del código depende de esta interfaz y no de la librería que valida, para poder
 * cambiar de versión o de validador sin tocar la API, la base de datos ni la mensajería.
 */
public interface ValidadorFactura {

  /**
   * Valida un CFDI. Un XML ilegible o que no es un CFDI no lanza una excepción: es un resultado
   * inválido con su hallazgo.
   */
  ResultadoValidacion validar(byte[] xml);
}
