package dev.crisscott.facturas.metricas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import dev.crisscott.facturas.ClienteDePrueba;
import dev.crisscott.facturas.Contenedores;
import dev.crisscott.facturas.ValidadorFalso;
import dev.crisscott.facturas.factura.FacturasServicio;
import dev.crisscott.facturas.factura.ValidacionServicio;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamSource;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

/** Las métricas como las lee Prometheus, por su propio puerto. */
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {"avisos.intervalo=50ms", "avisos.espera-reintento=100ms"})
@Import({Contenedores.class, ValidadorFalso.class, ClienteDePrueba.class})
class MetricasTest {

  @LocalServerPort private int puertoApi;
  @LocalManagementPort private int puertoAdmin;
  @Autowired private FacturasServicio facturas;
  @Autowired private ValidacionServicio validacion;
  @Autowired private JdbcClient jdbc;

  @BeforeEach
  void vaciar() {
    jdbc.sql("truncate facturas, hallazgos, avisos_pendientes").update();
  }

  @Test
  void cuentaCadaFacturaUnaVezAunqueSuAvisoSeRepita() {
    double recibidas = metrica("facturas_recibidas_total");
    double validas = metrica("facturas_espera_seconds_count{estado=\"VALIDA\"}");
    double invalidas = metrica("facturas_espera_seconds_count{estado=\"INVALIDA\"}");

    UUID valida = enviar("<valida/>");
    enviar("<invalida/>");
    esperarValor("facturas_espera_seconds_count{estado=\"VALIDA\"}", validas + 1);
    esperarValor("facturas_espera_seconds_count{estado=\"INVALIDA\"}", invalidas + 1);
    validacion.validar(valida);

    assertThat(metrica("facturas_espera_seconds_count{estado=\"VALIDA\"}")).isEqualTo(validas + 1);
    assertThat(metrica("facturas_recibidas_total")).isEqualTo(recibidas + 2);
    assertThat(metrica("facturas_en_espera")).isZero();
    assertThat(metrica("facturas_validacion_seconds_count")).isPositive();
  }

  @Test
  void laEsperaVaDesdeQueSeRecibeHastaQueTieneResultado() {
    double antes = metrica("facturas_espera_seconds_sum{estado=\"VALIDA\"}");
    UUID folio = UUID.randomUUID();
    jdbc.sql(
            """
            insert into facturas (folio, cliente_id, estado, xml, recibida_en)
            values (?, ?, 'RECIBIDA', '<valida/>'::bytea, now() - interval '10 minutes')
            """)
        .params(folio, ClienteDePrueba.ID)
        .update();

    validacion.validar(folio);

    assertThat(metrica("facturas_espera_seconds_sum{estado=\"VALIDA\"}") - antes)
        .isBetween(600.0, 630.0);
  }

  @Test
  void unLoteQueSeRechazaNoCuentaComoRecibido() {
    double recibidas = metrica("facturas_recibidas_total");
    InputStreamSource buena = new ByteArrayResource("<valida/>".getBytes());
    InputStreamSource mala =
        () -> {
          throw new IOException("falla de prueba");
        };

    assertThatThrownBy(
            () -> facturas.recibirLote(ClienteDePrueba.ID, List.of(buena, mala)))
        .isInstanceOf(IOException.class);

    assertThat(metrica("facturas_recibidas_total")).isEqualTo(recibidas);
  }

  @Test
  void cuentaLasQueNoSePudieronProcesar() {
    enviar("<imposible/>");

    esperarValor("facturas_en_error", 1);
    assertThat(metrica("facturas_en_espera")).isZero();
  }

  @Test
  void noDicenDeQuienSonLasFacturas() {
    UUID folio = enviar("<invalida/>");
    pedir(puertoApi, "/facturas/" + folio, ClienteDePrueba.CLAVE);

    assertThat(metricas())
        .contains("uri=\"/facturas/{folio}\"")
        .contains("kafka_consumer_fetch_manager_records_lag")
        .doesNotContain(folio.toString(), ClienteDePrueba.ID.toString(), ClienteDePrueba.CLAVE);
  }

  @Test
  void laSaludNoPideClaveNiDaDetalles() {
    ResponseEntity<String> salud = pedir(puertoAdmin, "/actuator/health");

    assertThat(salud.getStatusCode().value()).isEqualTo(200);
    assertThat(salud.getBody()).contains("\"status\":\"UP\"").doesNotContain("components");
  }

  @Test
  void elPuertoDeLaApiNoLasTiene() {
    assertThat(pedir(puertoApi, "/actuator/prometheus").getStatusCode().value()).isEqualTo(404);
    assertThat(pedir(puertoApi, "/actuator/health").getStatusCode().value()).isEqualTo(404);
    assertThat(pedir(puertoAdmin, "/actuator/env").getStatusCode().value()).isEqualTo(401);
  }

  private UUID enviar(String xml) {
    return facturas.recibir(ClienteDePrueba.ID, xml.getBytes());
  }

  private void esperarValor(String nombre, double valor) {
    await()
        .atMost(Duration.ofSeconds(30))
        .untilAsserted(() -> assertThat(metrica(nombre)).isEqualTo(valor));
  }

  private double metrica(String nombre) {
    return metricas()
        .lines()
        .filter(linea -> linea.startsWith(nombre + " "))
        .mapToDouble(linea -> Double.parseDouble(linea.substring(nombre.length() + 1)))
        .findFirst()
        .orElseThrow(() -> new AssertionError("No está la métrica " + nombre));
  }

  private String metricas() {
    return pedir(puertoAdmin, "/actuator/prometheus").getBody();
  }

  private static ResponseEntity<String> pedir(int puerto, String ruta) {
    return pedir(puerto, ruta, "sin-clave");
  }

  private static ResponseEntity<String> pedir(int puerto, String ruta, String clave) {
    return RestClient.create("http://localhost:" + puerto)
        .get()
        .uri(ruta)
        .headers(h -> h.setBearerAuth(clave))
        .retrieve()
        .onStatus(estado -> true, (peticion, respuesta) -> {})
        .toEntity(String.class);
  }
}
