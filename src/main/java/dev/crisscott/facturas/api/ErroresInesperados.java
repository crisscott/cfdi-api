package dev.crisscott.facturas.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MultipartException;

/**
 * Da a los errores inesperados el mismo formato que a los demás.
 *
 * <p>Los errores conocidos los atiende antes Spring ({@code spring.mvc.problemdetails}).
 */
@RestControllerAdvice
class ErroresInesperados {

  private static final Logger LOG = LoggerFactory.getLogger(ErroresInesperados.class);

  @ExceptionHandler
  ProblemDetail multipartIncorrecto(MultipartException e) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.BAD_REQUEST,
        "No se pudo leer el lote. Envía de 1 a 100 archivos como multipart/form-data.");
  }

  @ExceptionHandler
  ProblemDetail inesperado(Exception e) {
    LOG.error("Error inesperado", e);
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error inesperado. Intenta de nuevo.");
  }
}
