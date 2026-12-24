package dev.crisscott.facturas.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.crisscott.facturas.ClienteDePrueba;
import dev.crisscott.facturas.Contenedores;
import dev.crisscott.facturas.ValidadorFalso;
import java.time.Duration;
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
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** La API con PostgreSQL y Kafka reales, y un validador falso. */
@SpringBootTest(properties = {"avisos.intervalo=50ms", "avisos.espera-reintento=200ms"})
@AutoConfigureMockMvc
@Import({Contenedores.class, ClienteDePrueba.class, ValidadorFalso.class})
@ExtendWith(OutputCaptureExtension.class)
class FacturasApiTest {

  @Autowired private MockMvcTester mvc;
  @Autowired private JdbcClient jdbc;

  @BeforeEach
  void vaciar() {
    jdbc.sql("truncate facturas, hallazgos, avisos_pendientes").update();
  }

  @Test
  void unaFacturaCorrectaQuedaValida() {
    MvcTestResult envio = enviar("<valida/>");
    String folio = folio(envio);

    assertThat(envio).hasStatus(202).hasHeader("Location", "/facturas/" + folio);
    esperarResultado(folio);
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
    assertThat(mvc.get().uri("/facturas/" + validada("<invalida/>")))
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
    assertThat(mvc.get().uri("/facturas/" + validada("<aviso/>")))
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
        "Ese Content-Type no se acepta aquí. Tipos aceptados: [application/xml, text/xml].");
    assertThat(guardadas()).isZero();
  }

  @Test
  void siNoSePuedeGuardarElAvisoTampocoQuedaLaFactura() {
    jdbc.sql("alter table avisos_pendientes rename to sin_avisos").update();
    try {
      problema(enviar("<valida/>"), 500, "Ocurrió un error inesperado. Intenta de nuevo.");
      assertThat(guardadas()).isZero();
    } finally {
      jdbc.sql("alter table sin_avisos rename to avisos_pendientes").update();
    }
  }

  @Test
  void siUnHallazgoNoSePuedeGuardarQuedaEnErrorYNoSeRegistranSusDatos(CapturedOutput salida) {
    String folio = validada("<imposible/>");

    assertThat(mvc.get().uri("/facturas/" + folio))
        .hasStatusOk()
        .bodyJson()
        .hasPathSatisfying("$.estado", v -> v.assertThat().isEqualTo("ERROR"))
        .hasPathSatisfying("$.hallazgos", v -> v.assertThat().asArray().isEmpty());
    assertThat(listar("?estado=ERROR")).containsExactly(folio);
    assertThat(jdbc.sql("select count(*) from hallazgos").query(Long.class).single()).isZero();
    // La causa sí se registra, pero sin los valores de la fila.
    assertThat(salida).contains("\"mensaje\"").doesNotContain("RFC-SECRETO");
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
    String primera = validada("<invalida/>");
    validada("<valida/>");
    String ultima = validada("<invalida/>");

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

  /** Envía una factura, espera a que se procese y devuelve su folio. */
  private String validada(String xml) {
    String folio = folio(enviar(xml));
    esperarResultado(folio);
    return folio;
  }

  private void esperarResultado(String folio) {
    await()
        .atMost(Duration.ofSeconds(30))
        .untilAsserted(() -> assertThat(estado(folio)).isNotEqualTo("RECIBIDA"));
  }

  private String estado(String folio) {
    return jdbc.sql("select estado from facturas where folio = ?")
        .param(UUID.fromString(folio))
        .query(String.class)
        .single();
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
