package dev.crisscott.facturas;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.crisscott.facturas.validacion.Hallazgo;
import dev.crisscott.facturas.validacion.ValidadorFactura;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** La aplicación completa, con un PostgreSQL real y el validador real. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CfdiApiApplicationTest {

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

  @Autowired private MockMvc mvc;
  @Autowired private ValidadorFactura validador;

  @Test
  void estaSanaCuandoAlcanzaLaBaseDeDatos() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  void unaFacturaConErroresSeEnviaYSeConsultaConElMismoResultado() throws Exception {
    byte[] xml =
        new ClassPathResource("dev/crisscott/cfdi/fixtures/cfdi/imp-002/retencion.xml")
            .getContentAsByteArray();
    Hallazgo hallazgo = validador.validar(xml).hallazgos().getFirst();

    String ubicacion =
        mvc.perform(post("/facturas").contentType(MediaType.APPLICATION_XML).content(xml))
            .andExpect(status().isAccepted())
            .andReturn()
            .getResponse()
            .getHeader("Location");

    mvc.perform(get(ubicacion))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.estado").value("INVALIDA"))
        .andExpect(jsonPath("$.hallazgos.length()").value(1))
        .andExpect(jsonPath("$.hallazgos[0].codigo").value("IMP-002"))
        .andExpect(jsonPath("$.hallazgos[0].ruta").value(hallazgo.ruta()))
        .andExpect(jsonPath("$.hallazgos[0].mensaje").value(hallazgo.mensaje()))
        .andExpect(jsonPath("$.hallazgos[0].esperado").value("100.00"))
        .andExpect(jsonPath("$.hallazgos[0].encontrado").value("90.00"));
  }
}
