package dev.crisscott.facturas.validacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class DependenciaAisladaTest {

  private static final Path CODIGO = Path.of("src/main/java");

  /** Si otra clase usa cfdi-core, un cambio suyo podría romper toda la API. */
  @Test
  void soloElAdaptadorConoceCfdiCore() throws IOException {
    try (Stream<Path> archivos = Files.walk(CODIGO)) {
      assertThat(
              archivos
                  .filter(a -> a.toString().endsWith(".java"))
                  .filter(DependenciaAisladaTest::mencionaCfdiCore)
                  .map(a -> a.getFileName().toString()))
          .containsExactly("ValidadorCfdiCore.java");
    }
  }

  private static boolean mencionaCfdiCore(Path archivo) {
    try {
      return Files.readString(archivo).contains("dev.crisscott.cfdi.");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
