package dev.crisscott.facturas.validacion.cfdicore;

import static org.assertj.core.api.Assertions.assertThat;

import dev.crisscott.cfdi.CfdiValidator;
import dev.crisscott.cfdi.report.Language;
import dev.crisscott.cfdi.report.ReportJson;
import dev.crisscott.facturas.validacion.Hallazgo;
import dev.crisscott.facturas.validacion.ResultadoValidacion;
import dev.crisscott.facturas.validacion.Severidad;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.JsonNode;

class ValidadorCfdiCoreTest {

  private static final String FACTURAS = "facturas/";

  private final ValidadorCfdiCore validador = new ValidadorCfdiCore();

  /**
   * Facturas ficticias copiadas del Asistente CFDI, por ejemplo {@code imp-002/retencion.xml}: una
   * correcta, avisos, errores y los complementos. Las reglas se prueban allá; aquí, la traducción.
   */
  static Stream<String> facturas() throws IOException {
    Resource[] archivos =
        new PathMatchingResourcePatternResolver()
            .getResources("classpath*:" + FACTURAS + "*/*.xml");
    assertThat(archivos).as("facturas ficticias de prueba").hasSizeGreaterThan(10);
    return Stream.of(archivos).map(ValidadorCfdiCoreTest::nombre).sorted();
  }

  /** El reporte JSON es el que imprime la CLI, así que ambos deben decir lo mismo. */
  @ParameterizedTest
  @MethodSource("facturas")
  void daElMismoResultadoQueElReporteDelAsistente(String factura) throws IOException {
    byte[] xml = leer(factura);
    JsonNode reporte = ReportJson.toTree(new CfdiValidator().validate(xml), Language.ES);

    ResultadoValidacion resultado = validador.validar(xml);

    assertThat(resultado.esValida()).isEqualTo(reporte.get("valido").asBoolean());
    assertThat(resultado.hallazgos()).isEqualTo(hallazgos(reporte));
  }

  @Test
  void unaFacturaCorrectaNoTieneHallazgos() throws IOException {
    ResultadoValidacion resultado = validador.validar(leer("valid/ingreso.xml"));

    assertThat(resultado.esValida()).isTrue();
    assertThat(resultado.hallazgos()).isEmpty();
  }

  @Test
  void unaRetencionMalSumadaSeExplicaConSusValores() throws IOException {
    ResultadoValidacion resultado = validador.validar(leer("imp-002/retencion.xml"));

    assertThat(resultado.esValida()).isFalse();
    assertThat(resultado.hallazgos())
        .singleElement()
        .satisfies(
            h -> {
              assertThat(h.codigo()).isEqualTo("IMP-002");
              assertThat(h.severidad()).isEqualTo(Severidad.ERROR);
              assertThat(h.ruta()).endsWith("/cfdi:Retencion/@Importe");
              assertThat(h.esperado()).isEqualTo("100.00");
              assertThat(h.encontrado()).isEqualTo("90.00");
              assertThat(h.mensaje()).contains("90.00", "100.00");
              assertThat(h.referencia()).contains("Anexo 20");
            });
  }

  @Test
  void unTextoQueNoEsXmlEsUnResultadoInvalidoYNoUnaExcepcion() {
    ResultadoValidacion resultado = validador.validar("hola".getBytes(StandardCharsets.UTF_8));

    assertThat(resultado.esValida()).isFalse();
    assertThat(resultado.hallazgos()).singleElement().extracting(Hallazgo::codigo).asString()
        .startsWith("XML-");
  }

  private static List<Hallazgo> hallazgos(JsonNode reporte) {
    List<Hallazgo> hallazgos = new ArrayList<>();
    for (JsonNode nodo : reporte.get("hallazgos")) {
      hallazgos.add(
          new Hallazgo(
              texto(nodo, "codigo"),
              Severidad.valueOf(texto(nodo, "severidad").toUpperCase(Locale.ROOT)),
              texto(nodo, "ruta"),
              texto(nodo, "mensaje"),
              texto(nodo, "referencia"),
              texto(nodo, "esperado"),
              texto(nodo, "encontrado"),
              texto(nodo, "detalle")));
    }
    return hallazgos;
  }

  private static String texto(JsonNode nodo, String campo) {
    return nodo.has(campo) ? nodo.get(campo).asString() : null;
  }

  private static String nombre(Resource archivo) {
    try {
      String url = archivo.getURL().toString();
      return url.substring(url.indexOf(FACTURAS) + FACTURAS.length());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static byte[] leer(String factura) throws IOException {
    try (var entrada =
        ValidadorCfdiCoreTest.class.getClassLoader().getResourceAsStream(FACTURAS + factura)) {
      assertThat(entrada).as(factura).isNotNull();
      return entrada.readAllBytes();
    }
  }
}
