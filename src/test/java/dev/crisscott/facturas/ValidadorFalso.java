package dev.crisscott.facturas;

import dev.crisscott.facturas.validacion.Hallazgo;
import dev.crisscott.facturas.validacion.ResultadoValidacion;
import dev.crisscott.facturas.validacion.Severidad;
import dev.crisscott.facturas.validacion.ValidadorFactura;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Primary;

/** Responde según el contenido enviado, sin conocer las reglas del SAT. */
@Primary
public class ValidadorFalso implements ValidadorFactura {

  public static final Hallazgo ERROR =
      new Hallazgo("X-002", Severidad.ERROR, "/a/@b", "No cuadra", "Anexo", "100", "90", null);
  public static final Hallazgo AVISO =
      new Hallazgo("X-001", Severidad.AVISO, null, "Revisa esto", "Anexo", null, null, "nota");

  /** La base exige un mensaje, así que este hallazgo no se puede guardar. */
  private static final Hallazgo IMPOSIBLE =
      new Hallazgo("X-003", Severidad.ERROR, null, null, "Anexo", null, "RFC-SECRETO", null);

  /** Cuántas veces se validó algo. */
  public final AtomicInteger validaciones = new AtomicInteger();

  /** Cuántas de las próximas validaciones van a fallar. */
  public final AtomicInteger fallas = new AtomicInteger();

  /** Lo que ocurre durante una validación, para provocar carreras. */
  public volatile Runnable durante = () -> {};

  public void reiniciar() {
    validaciones.set(0);
    fallas.set(0);
    durante = () -> {};
  }

  @Override
  public ResultadoValidacion validar(byte[] xml) {
    validaciones.incrementAndGet();
    durante.run();
    if (fallas.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
      throw new IllegalStateException("falla de prueba");
    }
    return new ResultadoValidacion(
        switch (new String(xml, StandardCharsets.UTF_8).strip()) {
          case "<invalida/>" -> List.of(ERROR, AVISO);
          case "<aviso/>" -> List.of(AVISO);
          case "<imposible/>" -> List.of(ERROR, IMPOSIBLE);
          default -> List.<Hallazgo>of();
        });
  }
}
