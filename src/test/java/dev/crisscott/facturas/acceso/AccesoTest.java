package dev.crisscott.facturas.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.crisscott.facturas.ClienteDePrueba;
import dev.crisscott.facturas.Contenedores;
import dev.crisscott.facturas.ValidadorFalso;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Quién entra y qué ve, con dos clientes. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({Contenedores.class, ValidadorFalso.class})
@ExtendWith(OutputCaptureExtension.class)
class AccesoTest {

  private static final String CLAVE_A = "clave-del-cliente-a";
  private static final String CLAVE_B = "clave-del-cliente-b";
  private static final UUID CLIENTE_A = UUID.randomUUID();
  private static final UUID CLIENTE_B = UUID.randomUUID();

  @Autowired private MockMvcTester mvc;
  @Autowired private JdbcClient jdbc;

  @Autowired
  @Qualifier("requestMappingHandlerMapping")
  private RequestMappingHandlerMapping rutas;

  @BeforeEach
  void crearClientes() {
    jdbc.sql("truncate clientes, claves, facturas, hallazgos, avisos_pendientes").update();
    ClienteDePrueba.crear(jdbc, CLIENTE_A, CLAVE_A);
    ClienteDePrueba.crear(jdbc, CLIENTE_B, CLAVE_B);
  }

  @Test
  void ningunaRutaRespondeSinClave() {
    // Se leen de la aplicación para que una ruta nueva entre sola a esta prueba.
    List<String> propias =
        rutas.getHandlerMethods().entrySet().stream()
            .filter(r -> r.getValue().getBeanType().getName().startsWith("dev.crisscott"))
            .flatMap(
                r ->
                    r.getKey().getMethodsCondition().getMethods().stream()
                        .flatMap(
                            metodo ->
                                r.getKey().getPatternValues().stream()
                                    .map(ruta -> metodo + " " + ruta)))
            .toList();

    assertThat(propias)
        .containsExactlyInAnyOrder(
            "POST /facturas", "GET /facturas", "GET /facturas/{folio}", "POST /lotes")
        .allSatisfy(
            ruta -> {
              String[] partes = ruta.split(" ");
              rechazada(
                  mvc.method(HttpMethod.valueOf(partes[0]))
                      .uri(partes[1], UUID.randomUUID())
                      .exchange());
            });
    assertThat(facturas()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"/", "/no-existe", "/actuator", "/actuator/env", "/error"})
  void loDemasTampoco(String ruta) {
    rechazada(mvc.get().uri(ruta).exchange());
  }

  @Test
  void laSaludSeConsultaSinClaveYNoDaDetalles() {
    assertThat(mvc.get().uri("/actuator/health"))
        .hasStatusOk()
        .bodyText()
        .contains("\"status\":\"UP\"")
        .doesNotContain("components", "PostgreSQL");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Bearer inventada",
        "Bearer ",
        "Bearer",
        "Basic " + CLAVE_A,
        CLAVE_A,
        "Bearer " + CLAVE_A + "x",
        "Bearer " + CLAVE_A + " " + CLAVE_B
      })
  void rechazaLoQueNoEsUnaClave(String autorizacion) {
    rechazada(
        mvc.get().uri("/facturas").header(HttpHeaders.AUTHORIZATION, autorizacion).exchange());
  }

  @Test
  void elEsquemaNoDistingueMayusculas() {
    assertThat(mvc.get().uri("/facturas").header(HttpHeaders.AUTHORIZATION, "bearer " + CLAVE_A))
        .hasStatusOk();
  }

  @Test
  void laClaveSeRevisaAntesQueElContenido() {
    rechazada(mvc.post().uri("/facturas").contentType(MediaType.APPLICATION_JSON).exchange());
  }

  @Test
  void unaClaveRevocadaDejaDeServirYLaOtraDelMismoClienteSigue() {
    String folio = enviar(CLAVE_A);
    ClienteDePrueba.crear(jdbc, CLIENTE_A, "segunda");
    assertThat(consultar(CLAVE_A, folio)).hasStatusOk();

    jdbc.sql("update claves set revocada_en = now() where hash = sha256(?::bytea)")
        .param(CLAVE_A)
        .update();

    rechazada(consultar(CLAVE_A, folio));
    assertThat(consultar("segunda", folio)).hasStatusOk();
  }

  @Test
  void unaFacturaAjenaRespondeIgualQueUnaQueNoExiste() {
    String ajena = enviar(CLAVE_B);
    assertThat(consultar(CLAVE_B, ajena)).hasStatusOk();

    assertThat(cuerpo(consultar(CLAVE_A, ajena)).replace(ajena, ""))
        .isEqualTo(cuerpo(consultar(CLAVE_A, inexistente())).replace(inexistente(), ""));
    assertThat(consultar(CLAVE_A, ajena)).hasStatus(404);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "?estado=RECIBIDA", "?estado=VALIDA", "?tamano=1"})
  void losListadosYSuTotalSonSoloDelCliente(String parametros) {
    String propia = enviar(CLAVE_A);
    enviar(CLAVE_B);
    enviar(CLAVE_B);
    // Se espera a que terminen todas para que nada cambie el estado que se fija aquí.
    await()
        .atMost(Duration.ofSeconds(30))
        .untilAsserted(
            () ->
                assertThat(
                        jdbc.sql("select distinct estado from facturas").query(String.class).list())
                    .containsExactly("VALIDA"));
    String estado = parametros.contains("RECIBIDA") ? "RECIBIDA" : "VALIDA";
    jdbc.sql(
            """
            update facturas set estado = :estado,
              xml = case when :estado = 'RECIBIDA' then ''::bytea end
            """)
        .param("estado", estado)
        .update();

    assertThat(conClave(CLAVE_A, "/facturas" + parametros))
        .hasStatusOk()
        .bodyJson()
        .hasPathSatisfying("$.total", v -> v.assertThat().isEqualTo(1))
        .extractingPath("$.facturas[*].folio")
        .asArray()
        .containsExactly(propia);
  }

  @Test
  void lasFacturasDeUnLoteSonDeQuienLoEnvia() {
    assertThat(
            mvc.post()
                .uri("/lotes")
                .multipart()
                .file(new MockMultipartFile("facturas", "a.xml", null, "<valida/>".getBytes()))
                .file(new MockMultipartFile("facturas", "b.xml", null, "<valida/>".getBytes()))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + CLAVE_A))
        .hasStatus(202);

    assertThat(total(CLAVE_A)).isEqualTo(2);
    assertThat(total(CLAVE_B)).isZero();
  }

  @Test
  void siLaBaseFallaAlRevisarLaClaveNoEntraYNoSeRegistra(CapturedOutput salida) {
    jdbc.sql("alter table claves rename to sin_claves").update();
    try {
      assertThat(conClave(CLAVE_A, "/facturas"))
          .hasStatus(500)
          .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
          .bodyJson()
          .extractingPath("$.detail")
          .isEqualTo("Ocurrió un error inesperado. Intenta de nuevo.");
    } finally {
      jdbc.sql("alter table sin_claves rename to claves").update();
    }
    assertThat(salida).contains("Error inesperado").doesNotContain(CLAVE_A);
  }

  private void rechazada(MvcTestResult respuesta) {
    assertThat(respuesta)
        .hasStatus(401)
        .hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
        .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath("$.detail")
        .isEqualTo("Falta una clave válida. Envíala como Authorization: Bearer CLAVE.");
  }

  private String enviar(String clave) {
    MvcTestResult envio =
        mvc.post()
            .uri("/facturas")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + clave)
            .contentType(MediaType.APPLICATION_XML)
            .content("<valida/>")
            .exchange();
    assertThat(envio).hasStatus(202);
    return envio.getResponse().getHeader("Location").substring("/facturas/".length());
  }

  private MvcTestResult consultar(String clave, String folio) {
    return conClave(clave, "/facturas/" + folio);
  }

  private MvcTestResult conClave(String clave, String ruta) {
    return mvc.get().uri(ruta).header(HttpHeaders.AUTHORIZATION, "Bearer " + clave).exchange();
  }

  private static String inexistente() {
    return "11111111-1111-1111-1111-111111111111";
  }

  private static String cuerpo(MvcTestResult respuesta) {
    try {
      return respuesta.getResponse().getContentAsString();
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  private long total(String clave) {
    return jdbc.sql(
            """
            select count(*) from facturas f join claves k using (cliente_id)
            where k.hash = sha256(?::bytea)
            """)
        .param(clave)
        .query(Long.class)
        .single();
  }

  private long facturas() {
    return jdbc.sql("select count(*) from facturas").query(Long.class).single();
  }
}
