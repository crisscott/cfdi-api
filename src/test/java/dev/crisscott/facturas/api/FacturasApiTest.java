package dev.crisscott.facturas.api;

import static org.assertj.core.api.Assertions.assertThat;

import dev.crisscott.facturas.validacion.Hallazgo;
import dev.crisscott.facturas.validacion.ResultadoValidacion;
import dev.crisscott.facturas.validacion.Severidad;
import dev.crisscott.facturas.validacion.ValidadorFactura;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** La API con un PostgreSQL real y un validador falso, que responde según el contenido enviado. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class FacturasApiTest {

  private static final Hallazgo ERROR =
      new Hallazgo("X-002", Severidad.ERROR, "/a/@b", "No cuadra", "Anexo", "100", "90", null);
  private static final Hallazgo AVISO =
      new Hallazgo("X-001", Severidad.AVISO, null, "Revisa esto", "Anexo", null, null, "nota");

  /** La base exige un mensaje, así que este hallazgo no se puede guardar. */
  private static final Hallazgo IMPOSIBLE =
      new Hallazgo("X-003", Severidad.ERROR, null, null, "Anexo", null, "RFC-SECRETO", null);

  @TestConfiguration
  static class ValidadorFalso {
    @Bean
    @Primary
    ValidadorFactura validadorFalso() {
      return xml ->
          switch (new String(xml, StandardCharsets.UTF_8).strip()) {
            case "<invalida/>" -> new ResultadoValidacion(List.of(ERROR, AVISO));
            case "<aviso/>" -> new ResultadoValidacion(List.of(AVISO));
            case "<imposible/>" -> new ResultadoValidacion(List.of(ERROR, IMPOSIBLE));
            case "<falla/>" -> throw new IllegalStateException("falla de prueba");
            default -> new ResultadoValidacion(List.of());
          };
    }
  }

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

  @Autowired private MockMvcTester mvc;
  @Autowired private JdbcClient jdbc;

  @BeforeEach
  void vaciar() {
    jdbc.sql("truncate facturas, hallazgos").update();
  }

  @Test
  void unaFacturaCorrectaQuedaValida() {
    MvcTestResult envio = enviar("<valida/>");
    String folio = folio(envio);

    assertThat(envio).hasStatus(202).hasHeader("Location", "/facturas/" + folio);
    assertThat(mvc.get().uri("/facturas/" + folio))
        .hasStatusOk()
        .bodyJson()
        .hasPathSatisfying("$.folio", v -> v.assertThat().isEqualTo(folio))
        .hasPathSatisfying("$.estado", v -> v.assertThat().isEqualTo("VALIDA"))
        .hasPathSatisfying("$.recibidaEn", v -> v.assertThat().asString().endsWith("Z"))
        .hasPathSatisfying("$.hallazgos", v -> v.assertThat().asArray().isEmpty());
  }

  @Test
  void unaFacturaConErroresGuardaSusHallazgosEnOrdenYSinCamposVacios() {
    assertThat(mvc.get().uri("/facturas/" + folio(enviar("<invalida/>"))))
        .hasStatusOk()
        .bodyJson()
        .hasPathSatisfying("$.estado", v -> v.assertThat().isEqualTo("INVALIDA"))
        .extractingPath("$.hallazgos")
        .convertTo(String.class)
        .satisfies(
            json ->
                assertThat(json.replace("\\/", "/"))
                    .isEqualTo(
                        "[{\"codigo\":\"X-002\",\"severidad\":\"ERROR\",\"ruta\":\"/a/@b\","
                            + "\"mensaje\":\"No cuadra\",\"referencia\":\"Anexo\","
                            + "\"esperado\":\"100\",\"encontrado\":\"90\"},"
                            + "{\"codigo\":\"X-001\",\"severidad\":\"AVISO\","
                            + "\"mensaje\":\"Revisa esto\",\"referencia\":\"Anexo\","
                            + "\"detalle\":\"nota\"}]"));
  }

  @Test
  void losAvisosNoInvalidan() {
    assertThat(mvc.get().uri("/facturas/" + folio(enviar("<aviso/>"))))
        .bodyJson()
        .hasPathSatisfying("$.estado", v -> v.assertThat().isEqualTo("VALIDA"))
        .hasPathSatisfying("$.hallazgos.length()", v -> v.assertThat().isEqualTo(1));
  }

  @Test
  void laMismaFacturaEnviadaDosVecesTieneDosFolios() {
    assertThat(folio(enviar("<valida/>"))).isNotEqualTo(folio(enviar("<valida/>")));
    assertThat(guardadas()).isEqualTo(2);
  }

  @Test
  void aceptaHastaDosMegabytesYNiUnByteMas() {
    int maximo = 2 * 1024 * 1024;

    assertThat(enviar("x".repeat(maximo))).hasStatus(202);
    problema(enviar("x".repeat(maximo + 1)), 413, "La factura pasa del máximo de 2 MB.");
    assertThat(guardadas()).isEqualTo(1);
  }

  @Test
  void rechazaUnEnvioVacio() {
    problema(enviar(""), 400, "El envío está vacío.");
    assertThat(guardadas()).isZero();
  }

  @Test
  void rechazaLoQueNoDiceSerXml() {
    problema(
        mvc.post().uri("/facturas").contentType(MediaType.APPLICATION_JSON).content("{}").exchange(),
        415,
        "El envío debe ser XML: usa Content-Type: application/xml.");
    assertThat(guardadas()).isZero();
  }

  @Test
  void siElValidadorFallaNoGuardaNada() {
    problema(enviar("<falla/>"), 500, "Ocurrió un error inesperado. Intenta de nuevo.");
    assertThat(guardadas()).isZero();
  }

  @Test
  void siUnHallazgoNoSePuedeGuardarNoQuedaNadaNiSeRegistranSusDatos(CapturedOutput salida) {
    problema(enviar("<imposible/>"), 500, "Ocurrió un error inesperado. Intenta de nuevo.");

    assertThat(guardadas()).isZero();
    assertThat(jdbc.sql("select count(*) from hallazgos").query(Long.class).single()).isZero();
    // La causa sí se registra, pero sin los valores de la fila.
    assertThat(salida).contains("Error inesperado", "\"mensaje\"");
    assertThat(salida).doesNotContain("RFC-SECRETO");
  }

  @Test
  void unFolioDesconocidoNoExiste() {
    problema(
        mvc.get().uri("/facturas/" + UUID.randomUUID()).exchange(),
        404,
        "No existe una factura con ese folio.");
  }

  @Test
  void unFolioMalEscritoSeExplica() {
    problema(
        mvc.get().uri("/facturas/123").exchange(), 400, "El parámetro folio no acepta ese valor.");
  }

  @Test
  void listaPorEstadoConLasMasRecientesPrimero() {
    String primera = folio(enviar("<invalida/>"));
    enviar("<valida/>");
    String ultima = folio(enviar("<invalida/>"));

    assertThat(listar("?estado=INVALIDA")).containsExactly(ultima, primera);
    assertThat(listar("")).hasSize(3);
  }

  @Test
  void lasPaginasNoRepitenNiSaltanFacturas() {
    List<String> enviadas = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      enviadas.addFirst(folio(enviar("<valida/>")));
    }
    // Todas en el mismo instante: el orden debe seguir siendo estable.
    jdbc.sql("update facturas set recibida_en = now()").update();

    List<String> listadas = new ArrayList<>(listar("?tamano=2"));
    listadas.addAll(listar("?tamano=2&pagina=1"));
    listadas.addAll(listar("?tamano=2&pagina=2"));

    assertThat(listadas).containsExactlyInAnyOrderElementsOf(enviadas);
    assertThat(listar("?tamano=2&pagina=3")).isEmpty();
    assertThat(mvc.get().uri("/facturas?tamano=2&pagina=1"))
        .bodyJson()
        .hasPathSatisfying("$.total", v -> v.assertThat().isEqualTo(5))
        .hasPathSatisfying("$.pagina", v -> v.assertThat().isEqualTo(1))
        .hasPathSatisfying("$.tamano", v -> v.assertThat().isEqualTo(2));
  }

  @ParameterizedTest
  @ValueSource(strings = {"estado=OTRO", "pagina=-1", "pagina=x", "tamano=0", "tamano=101"})
  void rechazaParametrosInvalidos(String parametro) {
    assertThat(mvc.get().uri("/facturas?" + parametro))
        .hasStatus(400)
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
  }

  private MvcTestResult enviar(String xml) {
    return mvc.post()
        .uri("/facturas")
        .contentType(MediaType.APPLICATION_XML)
        .content(xml)
        .exchange();
  }

  private static String folio(MvcTestResult envio) {
    String ubicacion = envio.getResponse().getHeader("Location");
    assertThat(ubicacion).isNotNull();
    return ubicacion.substring("/facturas/".length());
  }

  private List<String> listar(String parametros) {
    List<String> folios = new ArrayList<>();
    assertThat(mvc.get().uri("/facturas" + parametros))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.facturas[*].folio")
        .asArray()
        .allSatisfy(folio -> folios.add((String) folio));
    return folios;
  }

  private long guardadas() {
    return jdbc.sql("select count(*) from facturas").query(Long.class).single();
  }

  private static void problema(MvcTestResult respuesta, int estado, String detalle) {
    assertThat(respuesta)
        .hasStatus(estado)
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath("$.detail")
        .isEqualTo(detalle);
  }
}
