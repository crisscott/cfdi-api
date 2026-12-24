package dev.crisscott.facturas.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.crisscott.facturas.ClienteDePrueba;
import dev.crisscott.facturas.Contenedores;
import dev.crisscott.facturas.ValidadorFalso;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Con un servidor real, porque los límites de los archivos los aplica Tomcat y no Spring. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "avisos.intervalo=50ms")
@Import({Contenedores.class, ClienteDePrueba.class, ValidadorFalso.class})
class LotesApiTest {

  private static final int MAXIMO = 2 * 1024 * 1024;

  @LocalServerPort private int puerto;
  @Autowired private JdbcClient jdbc;

  @BeforeEach
  void vaciar() {
    jdbc.sql("truncate facturas, hallazgos, avisos_pendientes").update();
  }

  @Test
  void cienFacturasDanCienFoliosYCienResultados() {
    ResponseEntity<JsonNode> respuesta = enviar(Collections.nCopies(100, "<invalida/>"));

    assertThat(respuesta.getStatusCode().value()).isEqualTo(202);
    assertThat(respuesta.getBody().get("facturas")).hasSize(100);
    await()
        .atMost(Duration.ofSeconds(60))
        .untilAsserted(() -> assertThat(contar("INVALIDA")).isEqualTo(100));
    assertThat(jdbc.sql("select count(*) from hallazgos").query(Long.class).single())
        .isEqualTo(200);
  }

  @Test
  void cadaFolioCorrespondeASuArchivo() {
    JsonNode facturas =
        enviar(List.of("<valida/>", "<invalida/>", "<valida/>")).getBody().get("facturas");

    await()
        .atMost(Duration.ofSeconds(60))
        .untilAsserted(() -> assertThat(contar("RECIBIDA")).isZero());
    assertThat(facturas).extracting(f -> f.get("archivo").asString())
        .containsExactly("factura-0.xml", "factura-1.xml", "factura-2.xml");
    assertThat(facturas).extracting(f -> estado(f.get("folio").asString()))
        .containsExactly("VALIDA", "INVALIDA", "VALIDA");
  }

  @Test
  void aceptaArchivosDeHastaDosMegabytes() {
    assertThat(enviar(List.of("x".repeat(MAXIMO))).getStatusCode().value()).isEqualTo(202);
  }

  @Test
  void unArchivoMuyGrandeRechazaTodoElLote() {
    problema(
        enviar(List.of("<valida/>", "x".repeat(MAXIMO + 1))),
        413,
        "El lote pasa del límite: 100 facturas de hasta 2 MB cada una.");
  }

  @Test
  void unArchivoVacioRechazaTodoElLote() {
    problema(enviar(List.of("<valida/>", "")), 400, "El archivo 2 del lote está vacío.");
  }

  @Test
  void rechazaMasDeCienFacturas() {
    problema(
        enviar(Collections.nCopies(101, "<valida/>")),
        400,
        "Un lote lleva como máximo 100 facturas.");
    // Aquí ya no contesta el controlador: Tomcat deja de leer.
    problema(
        enviar(Collections.nCopies(150, "<valida/>")),
        413,
        "El lote pasa del límite: 100 facturas de hasta 2 MB cada una.");
  }

  @Test
  void rechazaUnLoteMalFormado() {
    problema(
        enviar("esto no trae partes", MediaType.MULTIPART_FORM_DATA),
        400,
        "No se pudo leer el lote. Envía de 1 a 100 archivos como multipart/form-data.");
  }

  @Test
  void rechazaUnLoteSinFacturas() {
    var partes = new LinkedMultiValueMap<String, Object>();
    partes.add("otro", "algo");
    problema(enviar(partes, MediaType.MULTIPART_FORM_DATA), 400, "Falta el campo facturas.");
  }

  @Test
  void rechazaLoQueNoEsUnLote() {
    problema(
        enviar("<valida/>", MediaType.APPLICATION_XML),
        415,
        "Ese Content-Type no se acepta aquí. Tipos aceptados: [multipart/form-data].");
  }

  private ResponseEntity<JsonNode> enviar(List<String> facturas) {
    var partes = new LinkedMultiValueMap<String, Object>();
    IntStream.range(0, facturas.size())
        .forEach(i -> partes.add("facturas", archivo("factura-" + i + ".xml", facturas.get(i))));
    return enviar(partes, MediaType.MULTIPART_FORM_DATA);
  }

  private ResponseEntity<JsonNode> enviar(Object cuerpo, MediaType tipo) {
    return RestClient.create("http://localhost:" + puerto)
        .post()
        .uri("/lotes")
        .headers(h -> h.setBearerAuth(ClienteDePrueba.CLAVE))
        .contentType(tipo)
        .body(cuerpo)
        .retrieve()
        .onStatus(estado -> true, (peticion, respuesta) -> {})
        .toEntity(JsonNode.class);
  }

  private static ByteArrayResource archivo(String nombre, String contenido) {
    return new ByteArrayResource(contenido.getBytes(StandardCharsets.UTF_8)) {
      @Override
      public String getFilename() {
        return nombre;
      }
    };
  }

  /** Además del error, comprueba que no se guardó nada. */
  private void problema(ResponseEntity<JsonNode> respuesta, int estado, String detalle) {
    assertThat(respuesta.getBody().get("detail").asString()).isEqualTo(detalle);
    assertThat(respuesta.getStatusCode().value()).isEqualTo(estado);
    assertThat(jdbc.sql("select count(*) from facturas").query(Long.class).single()).isZero();
  }

  private long contar(String estado) {
    return jdbc.sql("select count(*) from facturas where estado = ?")
        .param(estado)
        .query(Long.class)
        .single();
  }

  private String estado(String folio) {
    return jdbc.sql("select estado from facturas where folio = ?")
        .param(UUID.fromString(folio))
        .query(String.class)
        .single();
  }
}
